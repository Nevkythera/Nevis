package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule

/**
 * Hook 存活探针（运行在**每个作用域进程**内，与 App 侧的 [XposedRepo.probeAliveScopes] 配对）。
 *
 * ## 作用
 * App 每次打开时向各作用域进程发一次 [XposedRepo.ACTION_HOOK_PING] 定向广播；本接收器收到后
 * 立即回一帧 [XposedRepo.ACTION_HOOK_PONG]（带上同一 token 与自身 [scopeKey]）。此外，本探针
 * 注册成功后会主动发一次不带 token 的心跳 PONG。App 侧用常驻接收器把每个作用域的 PONG
 * 记成时间戳，只在"框架确认在运行但最近 6s 内无任何心跳"时判为未响应 —— 避免低性能设备上
 * 广播延迟造成的误报。供首页状态卡黄色提示。
 *
 * ## 为什么每个进程都要装
 * 作用域内进程各自独立，App 无法直接读它们的内存。广播是跨进程、不依赖 daemon binder 推送、
 * 也不受远程偏好只读实现影响的可靠通道（与 ConfigSyncHook 同一套思路）。system_server 进程
 * 同样要装：它有独立的接收器注册路径（currentApplication 失败时用 getSystemContext 兜底）。
 *
 * @param scopeKey 本进程对应的作用域条目名（见 [com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget.scopeKey]），
 *   回执时带给 App 侧用于区分是哪个作用域存活。
 */
object HookProbeHook {

    private const val TAG = "Nevis.Probe"

    /**
     * 心跳文件目录。所有作用域进程（含 system_server / systemui / 普通 app）与 App 进程
     * 都能读写 [PROBE_DIR]（`/data/local/tmp` 为 0777 的公共调试目录）。
     *
     * 这是 v297 起的**主探测通道**：广播 PONG 在目标 ROM 上收不到（配置单向广播通、
     * Hook→App 回执不可达），改用文件心跳 —— 进程内 Hook 只要活着就每 [BEAT_MS]
     * 刷新一次本作用域文件；App 打开时按文件时间戳新鲜度判定，完全不依赖广播。
     */
    private const val PROBE_DIR = "/data/local/tmp/nevis_probe"

    /** 心跳写入周期 10s；App 侧新鲜期 30s，容忍 3 个周期不刷新。 */
    private const val BEAT_MS = 10_000L

    /**
     * 在作用域进程内安装探针。onPackageReady / onSystemServerStarting 时机通常早于
     * Application attach（currentApplication() 返回 null），故主线程延迟重试直到拿到 Context。
     */
    fun install(module: YukiModule, scopeKey: String) {
        try {
            val main = Handler(Looper.getMainLooper())

            // ★ v297 主探测通道：文件心跳。不依赖 Context / 广播，install 一进来就启动，
            //   周期刷新本作用域时间戳文件。哪怕下面的 PING receiver 注册失败，只要本进程
            //   Hook 还活着，文件时间戳就持续新鲜 → App 判存活。这是绕开广播不可达的关键。
            startHeartbeat(module, scopeKey, main)

            var attempt = 0
            fun tryInstall() {
                val ctx = obtainContext()
                if (ctx == null) {
                    if (++attempt <= 20) {
                        main.postDelayed({ tryInstall() }, 500L)
                    } else {
                        module.log(Log.WARN, TAG, "event=probe_hook result=fail reason=no_context scope=$scopeKey")
                    }
                    return
                }
                register(module, ctx, scopeKey, attempt)
            }
            tryInstall()
        } catch (t: Throwable) {
            module.log(Log.WARN, TAG, "event=probe_hook result=fail scope=$scopeKey err=$t")
        }
    }

    /**
     * 启动文件心跳：立即写一次，之后每 [BEAT_MS] 刷新。用主线程 Handler 循环，
     * 写操作是极小文件同步写（<1KB），对主线程无实质影响。
     *
     * 时间戳用 [System.currentTimeMillis]（wall clock）—— App 侧读文件后与自身当前时间
     * 比较，跨进程无需时钟同步（同一设备共享系统时钟）。
     */
    private fun startHeartbeat(module: YukiModule, scopeKey: String, main: Handler) {
        fun beat() {
            runCatching {
                val dir = java.io.File(PROBE_DIR)
                if (!dir.exists()) dir.mkdirs()
                java.io.File(dir, scopeKey).writeText(System.currentTimeMillis().toString())
            }.onFailure {
                module.log(Log.DEBUG, TAG, "event=hb_write result=fail scope=$scopeKey err=$it")
            }
        }
        // 首次立即写，建立"从这一刻起本作用域存活"的基线。
        beat()
        val loop = object : Runnable {
            override fun run() {
                beat()
                main.postDelayed(this, BEAT_MS)
            }
        }
        main.postDelayed(loop, BEAT_MS)
    }

    /** 拿可用于注册广播的 Context：优先当前 Application，system_server 兜底 getSystemContext()。 */
    private fun obtainContext(): Context? {
        runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val m = at.getDeclaredMethod("currentApplication").apply { isAccessible = true }
            (m.invoke(null) as? Application)?.applicationContext?.let { return it }
        }
        runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val mt = at.getDeclaredMethod("currentActivityThread").apply { isAccessible = true }
            val ms = at.getDeclaredMethod("getSystemContext").apply { isAccessible = true }
            (ms.invoke(mt.invoke(null)) as? Context)?.let { return it }
        }
        return null
    }

    private fun register(module: YukiModule, ctx: Context, scopeKey: String, attempt: Int) {
        try {
            // 回执/心跳统一发送：token 可空（主动心跳不带 token，被动应答带回 PING 的 token）。
            fun sendPong(target: Context, token: String?) {
                val pong = Intent(XposedRepo.ACTION_HOOK_PONG)
                    .setPackage(XposedRepo.APP_PACKAGE)
                    .putExtra(XposedRepo.EXTRA_PROBE_SCOPE, scopeKey)
                if (token != null) pong.putExtra(XposedRepo.EXTRA_PROBE_TOKEN, token)
                target.sendBroadcast(pong)
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    try {
                        val token = intent.getStringExtra(XposedRepo.EXTRA_PROBE_TOKEN) ?: return
                        sendPong(context, token)
                    } catch (t: Throwable) {
                        module.log(Log.WARN, TAG, "event=probe_pong result=fail scope=$scopeKey err=$t")
                    }
                }
            }
            val filter = IntentFilter(XposedRepo.ACTION_HOOK_PING)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                ctx.registerReceiver(receiver, filter)
            }
            module.log(Log.INFO, TAG, "event=probe_hook result=installed scope=$scopeKey attempt=$attempt")

            // ★ 注册成功后主动报一次心跳：App 侧常驻接收器记下本作用域时间戳。
            //   这样即便某次 PING/PONG 广播因系统繁忙丢失/延迟，只要本次心跳在新鲜期内
            //   就不会误报"未响应"（与 App 侧 PROBE_FRESH_MS 判定配套）。
            runCatching { sendPong(ctx, null) }
                .onFailure { module.log(Log.WARN, TAG, "event=probe_heartbeat result=fail scope=$scopeKey err=$it") }
        } catch (t: Throwable) {
            module.log(Log.WARN, TAG, "event=probe_hook result=fail scope=$scopeKey err=$t")
        }
    }
}

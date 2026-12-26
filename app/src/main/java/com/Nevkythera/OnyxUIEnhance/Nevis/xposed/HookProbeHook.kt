package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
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
     * 在作用域进程内安装探针。onPackageReady / onSystemServerStarting 时机通常早于
     * AMS / Application attach 就绪，经 [SystemServerReady] 指数退避等待后再注册广播。
     *
     * 旧的 `/data/local/tmp/nevis_probe` 文件心跳通道自 v298 起 App 侧已废弃不读，
     * 且 system_server（uid 1000）对该目录 ENOENT/EACCES，已彻底移除。
     */
    fun install(module: YukiModule, scopeKey: String) {
        SystemServerReady.schedule(
            tag = TAG,
            label = "probe_hook",
            action = {
                val ctx = obtainContext()
                    ?: throw SystemServerReady.NotReadyException("no_context scope=$scopeKey")
                register(module, ctx, scopeKey)
            },
        )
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

    private fun register(module: YukiModule, ctx: Context, scopeKey: String) {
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
        module.log(Log.INFO, TAG, "event=probe_hook result=installed scope=$scopeKey")

        // ★ 注册成功后主动报一次心跳：App 侧常驻接收器记下本作用域时间戳。
        //   这样即便某次 PING/PONG 广播因系统繁忙丢失/延迟，只要本次心跳在新鲜期内
        //   就不会误报"未响应"（与 App 侧 PROBE_FRESH_MS 判定配套）。
        runCatching { sendPong(ctx, null) }
            .onFailure { module.log(Log.WARN, TAG, "event=probe_heartbeat result=fail scope=$scopeKey err=$it") }
    }
}

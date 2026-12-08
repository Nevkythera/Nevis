package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Application
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisSeedCache
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.ToastTestPlayer
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RomMonetBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 模块 Application —— 目前只做一件事：**兜住任何未捕获异常**。
 *
 * ## 为什么需要它
 *
 * 模块跑在 Android 11 OnyxUI 上，出问题时使用者在桌面只看到「已停止运行」，
 * 拿不到堆栈就没法定位。这里把未捕获异常**同时**做三件事：
 *
 *  1. `Log.e` 输出（方便 `adb logcat -s Nevis:E AndroidRuntime:E` 直接看）；
 *  2. 落盘到 `Android/data/<pkg>/files/crash/crash-<时间>.txt`
 *     （`getExternalFilesDir` 在 Android 11 上**不需要任何存储权限**，
 *      用任意文件管理器或 `adb pull` 就能取出来）；
 *  3. 交给系统默认处理器，保留原有「已停止运行」表现，不吞异常。
 *
 * ## 注意
 *
 * 这里只负责**记录**，不做 `Process.killProcess` 之类的自作主张，
 * 也不弹自定义崩溃对话框（模块界面崩了之后弹窗只会更难排查）。
 */
class NevisApp : Application() {

    /** 取色预取用的后台作用域（IO，随进程销毁）。 */
    private val seedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // 预取种子色：尽量在首个 Activity 绘制前解析好，使首帧即用正确配色，
        // 避免冷启动 / 跨 Activity 的默认蓝闪烁（[NevisSeedCache] 跨 Activity 共享）。
        prewarmSeed()

        // 「M3E Toast 测试」彩蛋状态按应用冷启动复位：EGG_DONE → NORMAL，
        // 使使用者下次启动应用后又能正常触发（进程内其余时间保持状态）。
        ToastTestPlayer.resetForNewLaunch()

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { record(throwable) }
                .onFailure { Log.w(TAG, "event=crash_record result=fail err=${it.message}") }
            // 交还给系统：保留默认的「已停止运行」对话框与 AMS 记录
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * 应用启动即预取种子色，写入 [NevisSeedCache]。
     *
     * 仅当尚无缓存时才取；结果在主线程回写以保证 Compose 快照正确触发重组。
     * 取色全程 runCatching 兜住，任何失败都不影响应用启动。
     */
    private fun prewarmSeed() {
        if (NevisSeedCache.resolved) return
        runCatching {
            val repo = XposedRepo.getInstance(this)
            val cfg = NevisConfig.fromPrefs(repo)
            seedScope.launch {
                val r = runCatching {
                    RomMonetBridge.resolveSeed(this@NevisApp, cfg.seedSource, cfg.customSeed)
                }.getOrDefault(
                    RomMonetBridge.SeedResult(NevisConfig.DEFAULT_SEED, RomMonetBridge.SeedOrigin.DEFAULT)
                )
                // 切回主线程写回：Compose 快照跨线程写入不可靠
                Handler(Looper.getMainLooper()).post { NevisSeedCache.update(r) }
            }
        }.onFailure {
            Log.w(TAG, "event=seed_prewarm result=fail err=${it.message}")
        }
    }

    /**
     * 落盘 + 打日志。
     *
     * 任何一步失败都不能再抛（否则会递归进 handler），所以整段 runCatching。
     */
    private fun record(throwable: Throwable) {
        val stack = Log.getStackTraceString(throwable)
        val header = buildString {
            appendLine("Nevis crash report")
            appendLine("time      = ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())}")
            appendLine("version   = ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("device    = ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("android   = ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("abi       = ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("thread    = ${Thread.currentThread().name}")
            appendLine()
        }
        val body = header + stack

        // ① logcat
        Log.e(TAG, "event=crash\n$body")

        // ② 落盘（不需要存储权限）
        runCatching {
            val dir = File(getExternalFilesDir(null), "crash").apply { mkdirs() }
            val file = File(dir, "crash-${System.currentTimeMillis()}.txt")
            file.writeText(body)
            Log.e(TAG, "event=crash_record result=ok file=${file.absolutePath}")
        }.onFailure {
            Log.w(TAG, "event=crash_record result=fail err=${it.message}")
        }
    }

    private companion object {
        const val TAG = "Nevis"
    }
}

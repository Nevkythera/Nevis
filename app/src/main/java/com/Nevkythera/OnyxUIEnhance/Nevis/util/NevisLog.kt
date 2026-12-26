package com.Nevkythera.OnyxUIEnhance.Nevis.util

import android.os.SystemClock
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkLogBridge
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule

/**
 * 日志包装：自动在每条日志末尾追加当前 APK 的 versionCode（v=NNN）。
 *
 * ## 为什么需要版本后缀
 *
 * 本模块的 system_server 钩子（Framework*Hooks）只在整机重启时由 LSPosed 重新加载，
 * 而 SystemUI 侧（onPackageReady）随应用进程重启即生效。两者版本可能不一致，导致
 * “一侧好、一侧死”。把 v= 印到每条日志上，运行时只要 grep v=197 即可确认设备上
 * 跑的到底是哪个构建，无需关心 TAG。
 *
 * ## 日志通道（v398 起单通道默认）
 *
 * 旧实现在 `module.log()` 已写一行 logcat 的基础上又自写一次 `Log.i/w/e/d`，
 * 而 `module.log()` 还额外写 LSPosed 模块日志（被 LogcatTracer 抓成
 * `LSPosedFramework` 行），同一条日志因此出现 3 行。现在恒只写一行 logcat；
 * 仅当「详细日志」开关打开（[FrameworkLogBridge.moduleLogEnabled]）时才额外
 * 写 LSPosed 模块日志，避免开机期 `LSPosedFramework` 行刷屏与重复。
 *
 * ## 返回值
 *
 * 各方法返回 int（透传 android.util.Log 的返回值），以兼容反编译源码里
 * Integer.valueOf(Log.i(...)) 这类写法。
 */
object NevisLog {
    private val V = " v=" + com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig.VERSION_CODE

    /** 兼容旧调用的绑定入口；日志通道由 [FrameworkLogBridge] 统一判断，不再经这里重复写 logcat。 */
    @Volatile private var boundModule: YukiModule? = null

    /** 绑定 LSPosed 模块实例。重复调用无害。 */
    @JvmStatic fun bind(module: YukiModule?) {
        boundModule = module
    }

    /** 开机 30 秒内不打印多行异常堆栈，避免放大 daemon 的 logd 通道崩溃。 */
    private const val BOOT_STACK_GUARD_MS = 30_000L

    /** 写一行 logcat；「详细日志」开启时附加写入 LSPosed 模块日志。 */
    private fun logOnce(priority: Int, tag: String, msg: String, tr: Throwable?): Int {
        val bootGuard = tr != null && SystemClock.elapsedRealtime() < BOOT_STACK_GUARD_MS
        val line = if (bootGuard) {
            msg + V + " | ${tr.javaClass.simpleName}:${tr.message}"
        } else {
            msg + V
        }
        val effectiveTr = if (bootGuard) null else tr
        val rc = if (effectiveTr == null) {
            Log.println(priority, tag, line)
        } else {
            when (priority) {
                Log.INFO -> Log.i(tag, line, effectiveTr)
                Log.WARN -> Log.w(tag, line, effectiveTr)
                Log.ERROR -> Log.e(tag, line, effectiveTr)
                Log.DEBUG -> Log.d(tag, line, effectiveTr)
                else -> Log.println(priority, tag, line)
            }
        }
        runCatching {
            // 模块日志通道（内部受「详细日志」开关门控，仅写 XposedInterface.log，不重复写 logcat）
            FrameworkLogBridge.log(
                priority, tag, if (effectiveTr == null) line else "$line | $effectiveTr",
            )
        }
        return rc
    }

    @JvmStatic fun i(tag: String, msg: String): Int = logOnce(Log.INFO, tag, msg, null)

    @JvmStatic fun w(tag: String, msg: String): Int = logOnce(Log.WARN, tag, msg, null)

    @JvmStatic fun e(tag: String, msg: String): Int = logOnce(Log.ERROR, tag, msg, null)

    @JvmStatic fun d(tag: String, msg: String): Int = logOnce(Log.DEBUG, tag, msg, null)

    @JvmStatic fun i(tag: String, msg: String, tr: Throwable): Int = logOnce(Log.INFO, tag, msg, tr)

    @JvmStatic fun w(tag: String, msg: String, tr: Throwable): Int = logOnce(Log.WARN, tag, msg, tr)

    @JvmStatic fun e(tag: String, msg: String, tr: Throwable): Int = logOnce(Log.ERROR, tag, msg, tr)

    @JvmStatic fun d(tag: String, msg: String, tr: Throwable): Int = logOnce(Log.DEBUG, tag, msg, tr)
}

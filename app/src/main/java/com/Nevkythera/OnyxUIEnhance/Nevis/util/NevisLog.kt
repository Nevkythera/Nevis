package com.Nevkythera.OnyxUIEnhance.Nevis.util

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
 * ## 双通道（198 起）
 *
 * 只写 android.util.Log 是不够的：logcat 是环形缓冲区，开机时段 system_server
 * 输出极其密集，模块在开机瞬间打的 install 日志几秒内就被 chatty 覆盖。因此
 * 同一行日志会同时写入 LSPosed 的模块日志文件：bind 之后经 [YukiModule.log]，
 * 未 bind（如 onInit 阶段）经 [FrameworkLogBridge] 直达 XposedInterface.log()。
 *
 * ## 返回值
 *
 * 各方法返回 int（透传 android.util.Log 的返回值），以兼容反编译源码里
 * Integer.valueOf(Log.i(...)) 这类写法。
 */
object NevisLog {
    private val V = " v=" + com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig.VERSION_CODE

    /** LSPosed 模块实例：用于把日志同时落到 LSPosed 文件日志。可能为 null（未绑定）。 */
    @Volatile private var boundModule: YukiModule? = null

    /** 绑定 LSPosed 模块实例，使后续日志同时写入 LSPosed 文件日志。重复调用无害。 */
    @JvmStatic fun bind(module: YukiModule?) {
        boundModule = module
    }

    /** 同时写 logcat 与 LSPosed 文件日志。 */
    private fun dualLog(priority: Int, tag: String, msg: String, tr: Throwable?) {
        val line = msg + V
        val full = if (tr == null) line else "$line | $tr"
        val module = boundModule
        if (module != null) {
            runCatching { module.log(priority, tag, full) }
        } else {
            FrameworkLogBridge.log(priority, tag, full)
        }
    }

    @JvmStatic fun i(tag: String, msg: String): Int {
        dualLog(Log.INFO, tag, msg, null)
        return Log.i(tag, msg + V)
    }

    @JvmStatic fun w(tag: String, msg: String): Int {
        dualLog(Log.WARN, tag, msg, null)
        return Log.w(tag, msg + V)
    }

    @JvmStatic fun e(tag: String, msg: String): Int {
        dualLog(Log.ERROR, tag, msg, null)
        return Log.e(tag, msg + V)
    }

    @JvmStatic fun d(tag: String, msg: String): Int {
        dualLog(Log.DEBUG, tag, msg, null)
        return Log.d(tag, msg + V)
    }

    @JvmStatic fun i(tag: String, msg: String, tr: Throwable): Int {
        dualLog(Log.INFO, tag, msg, tr)
        return Log.i(tag, msg + V, tr)
    }

    @JvmStatic fun w(tag: String, msg: String, tr: Throwable): Int {
        dualLog(Log.WARN, tag, msg, tr)
        return Log.w(tag, msg + V, tr)
    }

    @JvmStatic fun e(tag: String, msg: String, tr: Throwable): Int {
        dualLog(Log.ERROR, tag, msg, tr)
        return Log.e(tag, msg + V, tr)
    }

    @JvmStatic fun d(tag: String, msg: String, tr: Throwable): Int {
        dualLog(Log.DEBUG, tag, msg, tr)
        return Log.d(tag, msg + V, tr)
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig

/**
 * Hook 侧统一日志出口 —— 受「关于 / 应用配置 → 详细日志」开关控制。
 *
 * ## 规则（对应设计要求）
 *
 *  - **开关开启**：打印**全部**日志（含 `INFO` 级诊断）；
 *  - **开关关闭**：**仅保留警告与错误**（`WARN` / `ERROR`），`INFO` 诊断一律丢弃。
 *
 * 因此：
 *  - [i] / [d] —— 诊断级，受开关门控（关闭时不输出）；
 *  - [w] / [e] —— 警告 / 错误，**恒输出**（不受开关影响），保证异常永远可追溯。
 *
 * 开关 `verbose_log` **不在** [NevisConfig.SCOPE_TAGS] 里：它只影响日志、不影响行为，
 * 所以写完立即推远程偏好、无需重载任何作用域；Hook 侧每次输出时实时读取，改完即生效。
 *
 * 日志最终走 [YukiModule.log]，写入 LSPosed 模块日志，便于导出排查。
 */
object HookLog {

    private const val PREFS = NevisConfig.PREFS_NAME
    private const val KEY_VERBOSE = NevisConfig.KEY_VERBOSE_LOG
    private const val DEF_VERBOSE = false

    /**
     * 实时读取「详细日志」开关。
     *
     * ★ 优先走广播缓存 [HookConfigCache]：开关拨动后 App 经定向广播把
     * `verbose_log` 推到各作用域进程，Hook 侧**立即**命中，门控当下生效；
     * 远程偏好在某些进程是只读实现（读不到 / 读到的还是旧值），不依赖它。
     * 缓存里没有该键时（广播尚未到达的极短窗口）回落远程偏好兜底，读失败按关闭处理。
     */
    private fun verbose(module: YukiModule): Boolean {
        if (HookConfigCache.contains(KEY_VERBOSE)) {
            return HookConfigCache.getBoolean(KEY_VERBOSE, DEF_VERBOSE)
        }
        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
            ?: return DEF_VERBOSE
        return prefs.getBoolean(KEY_VERBOSE, DEF_VERBOSE)
    }

    /** 供诊断日志在构造字符串之前预判开关，避免关闭时无谓拼接。 */
    fun isVerbose(module: YukiModule): Boolean = verbose(module)

    /** INFO：诊断级，仅在「详细日志」开启时输出。 */
    /**
     * ★ 198：所有 HookLog 输出统一追加 ` v=<versionCode>`。
     *
     * 此前只有 framework 侧的 [com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog] 带版本后缀，
     * 走 LSPosed 文件日志的各 hook（SystemUI / Launcher / Settings 等全部经本类输出）
     * 一行都没有 v=，导致导出 modules 日志后**无法判断跑的是哪个构建**
     * （实测 197 的导出包里 SystemUI 侧 30+ 行日志全无 v=）。
     * 在这里统一补上，版本号直接读 BuildConfig，跟着 APK 走。
     */
    private val VERSION_SUFFIX = " v=" + com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig.VERSION_CODE

    fun i(module: YukiModule, tag: String, msg: String) {
        if (verbose(module)) module.log(Log.INFO, tag, msg + VERSION_SUFFIX)
    }

    /** DEBUG：诊断级，仅在「详细日志」开启时输出。 */
    fun d(module: YukiModule, tag: String, msg: String) {
        if (verbose(module)) module.log(Log.DEBUG, tag, msg + VERSION_SUFFIX)
    }

    /** WARN：警告，**恒输出**（不看开关）。 */
    fun w(module: YukiModule, tag: String, msg: String) {
        module.log(Log.WARN, tag, msg + VERSION_SUFFIX)
    }

    /** ERROR：错误，**恒输出**（不看开关）。 */
    fun e(module: YukiModule, tag: String, msg: String) {
        module.log(Log.ERROR, tag, msg + VERSION_SUFFIX)
    }
}

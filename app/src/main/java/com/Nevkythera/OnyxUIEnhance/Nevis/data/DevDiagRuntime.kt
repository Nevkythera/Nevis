package com.Nevkythera.OnyxUIEnhance.Nevis.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * 「开发人员选项」页用的进程级运行时状态 —— 供无共享组合的多个页面读写。
 *
 * ## 为什么要用进程级 object
 * 开发者选项是独立 Activity，与主页 [com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.MainScreen]
 * 不在同一组合里。原先散落在主页 `remember` 里的两个「撤销标记」状态必须提升到进程级，
 * 才能在开发者选项里被重置、并让主页即时重组感知。与 [BarLayoutRuntime] 同一套路。
 */
object DevDiagRuntime {

    // ---- 版本检测「不再提示」标记（原主页 onyxui_version 长按清除，现迁到开发者选项）----
    const val UI_PREFS_NAME = "nevis_ui"
    const val KEY_SUPPRESS_UNSUPPORTED = "suppress_onyxui_unsupported"
    const val KEY_SUPPRESS_UNKNOWN = "suppress_onyxui_unknown"

    /**
     * 「忽略本次未响应 / 需要重启作用域」标记。
     *
     * 置 true 后主页状态卡把黄色未响应态降级为正常态。原入口是状态卡长按，
     * 现已迁到开发者选项的「撤销标记」操作；探测刷新时主页会重置为 false。
     */
    val unresponsiveDismissed = mutableStateOf(false)

    /** 清除版本检测的两个「不再提示」标记，使下次启动重新检查 OnyxUI 版本。 */
    fun clearOnyxSuppress(context: Context) {
        context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SUPPRESS_UNSUPPORTED)
            .remove(KEY_SUPPRESS_UNKNOWN)
            .apply()
    }

    // ---- Hook 进程状态 ----
    // ★ 状态判定已迁到 XposedRepo.probeScopeStates()：走框架 runningTargets + 版本戳
    //   权威数据。原文件心跳通道 `/data/local/tmp/nevis_probe/` 在本机 ROM 上写失败/被清，
    //   v298 起废弃，读它只会「一直检测不到」，故此处不再保留相关常量与读取函数。
}

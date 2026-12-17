package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.os.SystemClock
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig

/**
 * 0.2.47「下拉时界面下沉」功能的跨进程共享状态。
 *
 * 两个 hook 进程通过它交换下拉进度：
 *   - com.android.systemui 侧采集 QS 下拉深度，用 ACTION_PROGRESS 广播发给 system_server；
 *   - system_server 侧读取 progress 计算窗口缩放并应用到 Surface leash。
 *
 * 关键：配置键必须指向 UI 侧的 NevisConfig。早期恢复桩写成 shade_sink_enabled /
 * shade_sink_factor，与界面写入的 qs_app_window_sink / qs_app_window_sink_factor 不一致，
 * 会导致拨动开关后 hook 永远读到默认值。此处按原包修正。
 */
object ShadeAppSinkState {
    /** SystemUI → system_server 的下拉进度广播。 */
    const val ACTION_PROGRESS: String = "com.nevkythera.nevis.action.SHADE_SINK_PROGRESS"
    /** 广播中携带的 float 进度字段名。 */
    const val EXTRA_PROGRESS: String = "shade_sink_progress"
    /** 广播目标包名（system_server 所在进程）。 */
    const val SYSTEM_SERVER_PACKAGE: String = "android"

    /** 下沉基准幅度，进度归一化后乘以此系数。 */
    const val BASE_SINK: Float = 0.08f
    /** 进度有效期：超过该毫秒数未收到新进度即视为已收起。 */
    const val PROGRESS_TIMEOUT_MS: Long = 400L

    @JvmField var lastProgressMs: Long = 0L
    @JvmField var progress: Float = 0f
    @JvmField var lastAppliedScale: Float = 1.0f

    // 与 UI 侧共用的偏好键（远端 SharedPreferences "nevis_prefs" 中的键名）。
    val KEY_ENABLED: String get() = NevisConfig.KEY_QS_APP_WINDOW_SINK
    val KEY_FACTOR: String get() = NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR

    /** 记录一次下拉进度：归一化到 [0,1] 并刷新时间戳。 */
    @JvmStatic fun noteProgress(progressValue: Float) {
        progress = maxOf(0.0f, minOf(1.0f, progressValue))
        lastProgressMs = SystemClock.elapsedRealtime()
    }
}

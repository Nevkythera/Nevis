package com.Nevkythera.OnyxUIEnhance.Nevis.xposed;

import android.os.SystemClock;
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig;

/**
 * 0.2.47「下拉时界面下沉」功能的跨进程共享状态。
 *
 * <p>本类按原包反编译结果 {@code NevisConfig.java / ShadeAppSinkState.java} 完整还原，
 * 不再使用中性占位。两个 hook 进程通过它交换下拉进度：
 * <ul>
 *   <li>{@code com.android.systemui} 侧采集 QS 下拉深度，用 {@link #ACTION_PROGRESS}
 *       广播把进度发给 system_server；</li>
 *   <li>{@code system_server} 侧读取 {@link #progress} 计算窗口缩放并应用到 Surface leash。</li>
 * </ul>
 *
 * <p><b>关键：配置键必须指向 UI 侧的 {@code NevisConfig}</b>。早期恢复桩曾写成
 * {@code "shade_sink_enabled"} / {@code "shade_sink_factor"}，与界面写入的
 * {@code "qs_app_window_sink"} / {@code "qs_app_window_sink_factor"} 不一致，
 * 会导致使用者拨动开关后 hook 永远读到默认值。此处已按原包修正。
 */
public final class ShadeAppSinkState {
    public static final ShadeAppSinkState INSTANCE = new ShadeAppSinkState();

    /** SystemUI → system_server 的下拉进度广播。 */
    public static final String ACTION_PROGRESS = "com.nevkythera.nevis.action.SHADE_SINK_PROGRESS";
    /** 广播中携带的 float 进度字段名。 */
    public static final String EXTRA_PROGRESS = "shade_sink_progress";
    /** 广播目标包名（system_server 所在进程）。 */
    public static final String SYSTEM_SERVER_PACKAGE = "android";

    /** 下沉基准幅度，进度归一化后乘以此系数。 */
    public static final float BASE_SINK = 0.08f;
    /** 进度有效期：超过该毫秒数未收到新进度即视为已收起。 */
    public static final long PROGRESS_TIMEOUT_MS = 400L;

    // ---------------------------------------------------------------- v205
    //
    // 回到原 0.2.47 的广播通道：SystemUI 采集下拉比例 → ACTION_PROGRESS 广播 →
    // system_server 的 FrameworkShadeSinkHooks 接收后逐帧 scheduleApply()。
    // v201~v204 曾尝试「窗口参数 / 改 WallpaperManager.setWallpaperZoomOut 入参」等
    // 旁路，实测会导致壁纸层严重错位、缩放范围扩大到所有窗口，已全部废弃。
    // 注册端改为优先 Application Context 并带延迟重试，规避开机早期 NPE。

    public static volatile long lastProgressMs;
    public static volatile float progress;
    public static volatile float lastAppliedScale = 1.0f;

    // 与 UI 侧共用的偏好键（远端 SharedPreferences "nevis_prefs" 中的键名）。
    private static final String KEY_ENABLED = NevisConfig.KEY_QS_APP_WINDOW_SINK;
    private static final String KEY_FACTOR = NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR;

    private ShadeAppSinkState() {
    }

    public final String getKEY_ENABLED() {
        return KEY_ENABLED;
    }

    public final String getKEY_FACTOR() {
        return KEY_FACTOR;
    }

    /** 记录一次下拉进度：归一化到 [0,1] 并刷新时间戳。 */
    public final void noteProgress(float progressValue) {
        progress = Math.max(0.0f, Math.min(1.0f, progressValue));
        lastProgressMs = SystemClock.elapsedRealtime();
    }
}

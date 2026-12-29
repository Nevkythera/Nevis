package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs

import android.os.Handler
import android.os.Looper
import android.view.Choreographer

/**
 * QS 面板逐帧 hook 的统一合帧器。
 *
 * 下拉/收起控制中心时，ROM 会在同一帧里连续调用多个 QS 展开入口
 * （`PanelViewController#setExpandedHeightInternal`、`NPC#setQsExpansion`、
 * `QSFragment#setQsExpansion`、`updateQsExpansion`、
 * `NotificationShadeDepthController#onPanelExpansionChanged`、
 * `WallpaperManager#setWallpaperZoomOut`、`ScrimView#setViewAlpha`）。
 * 每个模块各自 `postFrameCallback` 会造成同帧多次完整刷新；
 * 在 hook 内同步做重活则会在同帧重复执行取色、反射、广播与日志。
 *
 * 统一收口到本合帧器后：
 * - 同一帧内相同 [key] 只保留最后一次任务，按 key 首次注册顺序执行；
 * - FrameCallback 在 performTraversals 前运行，与 ROM 绘制同帧，视觉零延迟；
 * - 各模块仍保持各自的顺序与语义，只是「同帧只跑一次」。
 *
 * 所有 QS 面板 hook 均运行在主线程；非主线程调用时自动切回主线程，
 * 避免 `Choreographer.getInstance()` 抛线程异常。
 */
object QsFrameCoalescer {

    private val pending = LinkedHashMap<String, () -> Unit>()
    @Volatile private var framePosted = false

    private val frameCallback = Choreographer.FrameCallback { _ ->
        framePosted = false
        val tasks = synchronized(pending) {
            val copy = ArrayList(pending.values)
            pending.clear()
            copy
        }
        for (task in tasks) {
            runCatching { task() }
        }
    }

    /** 同帧同 key 合并；同帧不同 key 按注册先后执行。 */
    fun post(key: String, task: () -> Unit) {
        synchronized(pending) { pending[key] = task }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { post(key, task) }
            return
        }
        if (framePosted) return
        framePosted = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }
}

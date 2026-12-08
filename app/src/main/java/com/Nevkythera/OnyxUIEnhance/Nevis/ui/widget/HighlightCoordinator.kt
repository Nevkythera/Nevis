package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap

/**
 * 高光定位协调器：把"需要高光的配置键"先**滚动定位**到可视区、定位完成后再触发两下闪烁。
 *
 * 由 [com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage] 创建，
 * 并透过 [LocalHighlightCoordinator] 下发到页面内部的
 * [com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup] / FlashContainer：
 *  - 命中 [pendingKey] 的卡片会调用 [reportPosition] 上报自身根坐标，供页面计算滚动量；
 *  - 页面先把该卡片滚动到可视区（[flashKey] 仍为 null，不闪），
 *    滚动结束后才把 [flashKey] 置为同一键，卡片据此播放两下高光。
 *
 * 这样"定位"与"高光"彻底解耦：先滚动到位，再亮，避免卡片在可视区外就闪、使用者看不到。
 */
class HighlightCoordinator(
    /** 页面内容列的滚动状态（[NevisPage] 的 `verticalScroll`）。 */
    val scrollState: ScrollState,
    /**
     * 顶栏 + 吸顶区总高（px）。滚动定位时要把卡片顶到这块区域**之下**，
     * 否则会被大标题栏 / 搜索栏盖住。
     */
    val topInsetPx: () -> Float,
) {
    /** entry.key → 其在屏幕根坐标系的 y（positionInRoot，随滚动变化；本类只在校验/滚动前读取）。 */
    private val positions: SnapshotStateMap<String, Float> = mutableStateMapOf()

    /** 待高光的键（来自跳转 extra）；命中的卡片会据此上报自身位置。 */
    var pendingKey by mutableStateOf<String?>(null)

    /**
     * 已定位完成、允许闪烁的键。[SplicedColumnGroup] 据此决定哪张卡片播放两下高光；
     * null = 全部不闪（滚动定位尚未完成）。
     */
    var flashKey by mutableStateOf<String?>(null)

    /**
     * 卡片上报自身在根坐标系的 y。滚动完成（[flashKey] 已置位）后停止上报，避免无谓重排。
     *
     * ★ 只在坐标**真的变化**时写 [positions]：`onGloballyPositioned` 会在每次重组 /
     *   布局动画的每一帧回调，若无条件写 SnapshotStateMap，会形成
     *   「写 state → 触发重组 → 再次回调 → 再写」的自激循环，页面持续抖动、
     *   甚至让等待位置的 [snapshotFlow] 永远拿不到稳定值（表现为高光不触发）。
     */
    fun reportPosition(key: String, rootY: Float) {
        if (flashKey != null) return
        val old = positions[key]
        if (old == null || kotlin.math.abs(old - rootY) > 0.5f) positions[key] = rootY
    }

    /** 读取某键当前已上报的位置（未上报返回 null）。供页面计算滚动目标值。 */
    fun positionOf(key: String): Float? = positions[key]

    /** 重置（一般无需手动调用；页面重建时 coordinator 整体重建即可）。 */
    fun clear() {
        pendingKey = null
        flashKey = null
        positions.clear()
    }
}

/**
 * 把 [HighlightCoordinator] 下发到页面子树。
 * 无 coordinator（如首页 / 关于页）时取 null，[SplicedColumnGroup] 退化为"按 [highlightKey] 立即闪"。
 */
val LocalHighlightCoordinator = compositionLocalOf<HighlightCoordinator?> { null }

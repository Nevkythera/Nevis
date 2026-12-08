package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.SegmentedColumn

/**
 * 一组连续（连接式）设置卡片 —— 复刻 Amalor 的 `SegmentedColumn` 视觉：
 * 首/末条目 16dp 大圆角、相邻连接处 5dp 小圆角、卡片间无间隙、surfaceBright 底色，
 * 并对可见性变化播弹簧动画。
 *
 * 公开签名（`title` / `animateChanges` / `entries`）保持不变，调用方（各 screen）无需改动；
 * 内部实现从自研 `CapsuleShapes` 切换为 Amalor 的 `SegmentedColumn` + `LocalSegmentedItemShape`。
 *
 * 注：`animateChanges` 仅保留参数位以兼容调用方；可见性过渡动画由 `SegmentedColumn`
 * 统一接管（含首帧淡入，与 Amalor 一致）。
 */
@Composable
fun SplicedColumnGroup(
    modifier: Modifier = Modifier,
    title: String = "",
    animateChanges: Boolean = true,
    /**
     * 透传给 [SegmentedColumn.animateItems]：是否对每条目做进出场动画。
     * 搜索结果列表在外层已用 AnimatedContent 做整体淡入淡出，传 false 以关闭内层
     * 动画、避免「过渡动画嵌套」崩溃；其余页面保持默认 true。
     */
    animateItems: Boolean = true,
    /** 需要高光定位的配置键（来自跳转 extra）；命中 [StableEntry.key] 的卡片播放两下闪烁。 */
    highlightKey: String? = null,
    entries: List<StableEntry>
) {
    if (entries.isEmpty()) return

    // 高光定位协调器：命中 [pendingKey] 的卡片上报自身位置，待页面滚动到位后由 flashKey 触发闪烁。
    //
    // ★ 关键：coordinator 存在时**只认 flashKey**，绝不调整到 highlightKey。
    //   此前写成 `coordinator?.flashKey ?: highlightKey`，定位阶段 flashKey 为 null
    //   却调整成 highlightKey → 卡片在可视区外就先闪完；等滚动到位 flashKey 置位后，
    //   active 恒为 true 又不会重新触发 LaunchedEffect → 使用者看到「定位后不闪」。
    //   只有页面没下发 coordinator（退化场景）时才按 highlightKey 立即闪。
    val coordinator = LocalHighlightCoordinator.current
    val flashActiveKey = if (coordinator != null) coordinator.flashKey else highlightKey

    SegmentedColumn(
        modifier = modifier,
        title = title,
        // 手表屏：左右 8dp、组底 12dp（常规屏是 12 / 16）。
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 12.dp),
        animateItems = animateItems,
    ) {
        entries.forEach { entry ->
            item(key = entry.key, animatedVisibility = entry.visible) {
                // pendingKey 命中的卡片：把自身根坐标上报给 coordinator，供页面计算滚动量。
                val reportModifier = if (coordinator != null && coordinator.pendingKey == entry.key) {
                    Modifier.onGloballyPositioned { coords ->
                        // ★ 用 LayoutCoordinates.localToRoot(Offset.Zero) 取根坐标 y：
                        //   positionInRoot()/boundsInRoot() 在本版本需 opt-in 扩展，未声明时会报 unresolved，
                        //   localToRoot 是稳定的成员方法，等价 positionInRoot()。
                        coordinator.reportPosition(entry.key, coords.localToRoot(Offset.Zero).y)
                    }
                } else {
                    Modifier
                }
                Box(reportModifier) {
                    // active 由 coordinator.flashKey 决定：滚动定位完成前为 null → 不闪，
                    // 定位完成页面置位后才闪两下（无 coordinator 时退化成按 highlightKey 立即闪）。
                    FlashContainer(shape = it, active = entry.key == flashActiveKey) {
                        entry.content(it)
                    }
                }
            }
        }
    }
}


/**
 * [SplicedColumnGroup] 的 **builder 重载**：调用点可以直接写
 *
 * ```kotlin
 * SplicedColumnGroup(title = "...") {
 *     entry("key") { SwitchWidget(...) }
 * }
 * ```
 *
 * 而不是 `entries = buildList { ... }`。两个重载共存、互不冲突：
 * 尾随 lambda 只可能匹配本版本（另一个版本的末位参数是 `List`，不是函数类型）。
 */
@Composable
fun SplicedColumnGroup(
    title: String,
    modifier: Modifier = Modifier,
    animateChanges: Boolean = true,
    animateItems: Boolean = true,
    /** 需要高光定位的配置键（来自跳转 extra）；命中 [StableEntry.key] 的卡片播放两下闪烁。 */
    highlightKey: String? = null,
    build: MutableList<StableEntry>.() -> Unit
) {
    SplicedColumnGroup(
        modifier = modifier,
        title = title,
        animateChanges = animateChanges,
        animateItems = animateItems,
        highlightKey = highlightKey,
        entries = buildList(build)
    )
}

class StableEntry(
    val key: String,
    val visible: Boolean = true,
    val content: @Composable (Shape) -> Unit
)

/**
 * 构造 [StableEntry] 的便捷函数，让调用点读起来仍然像 `add { ... }`。
 *
 * ```kotlin
 * entries = buildList {
 *     entry("round") { SwitchWidget(...) }
 *     entry("blur", visible = shrink != 0) { SwitchWidget(...) }
 * }
 * ```
 */
fun MutableList<StableEntry>.entry(
    key: String,
    visible: Boolean = true,
    content: @Composable (Shape) -> Unit
) {
    add(StableEntry(key, visible, content))
}

/**
 * 命中高光的卡片外壳：在卡片之上叠一层 [MaterialTheme.colorScheme.primary] 半透明遮罩，
 * 进入时**闪烁两下**（亮→灭→亮→灭）后归零，用于「跳转过来后定位到这张卡片」。
 *
 * 遮罩画在内容**之上**，所以即使卡片自身底色不透明也能透出高光；动画结束 alpha 归零、
 * 遮罩移除，卡片恢复原样。
 */
@Composable
private fun FlashContainer(
    shape: Shape,
    active: Boolean,
    content: @Composable () -> Unit,
) {
    val flashAlpha = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            flashAlpha.snapTo(0f)
            flashAlpha.animateTo(0.55f, tween(160))
            flashAlpha.animateTo(0f, tween(160))
            flashAlpha.animateTo(0.55f, tween(160))
            flashAlpha.animateTo(0f, tween(220))
        }
    }
    // ★ 用 Layout 精确测量：遮罩（overlay）匹配 content 的真实尺寸，且不参与父布局测量，
    //   等价于 Compose 1.9 已移除的 matchParentSize（外层是 wrap-content 时 fillMaxSize
    //   会塌成 0 / Infinity，遮罩看不见）。不再引用 matchParentSize 符号。
    Layout(
        content = {
            content()
            Box(
                Modifier
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = flashAlpha.value))
            )
        }
    ) { measurables, constraints ->
        val contentPlaceable = measurables[0].measure(constraints)
        val overlayPlaceable = if (flashAlpha.value > 0.001f) {
            measurables[1].measure(
                Constraints.fixed(contentPlaceable.width, contentPlaceable.height)
            )
        } else {
            null
        }
        layout(contentPlaceable.width, contentPlaceable.height) {
            contentPlaceable.place(0, 0)
            overlayPlaceable?.place(0, 0)
        }
    }
}

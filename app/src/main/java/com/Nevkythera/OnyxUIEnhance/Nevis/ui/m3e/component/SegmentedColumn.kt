package com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Alignment
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.Painter
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.launch
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/** 连接式卡片：首/末条目外侧圆角（miuix CardDefaults.CornerRadius = 16dp）。 */
private val CornerRadius = 16.dp

/** 连接式卡片：相邻条目连接处圆角（复刻 Amalor 的 5dp）。 */
private val ConnectionRadius = 5.dp

/** 连接式卡片之间的呼吸缝。 */
private val SegmentedGap = 2.dp

/**
 * 卡片展开/收起动画 —— 与状态栏功能界面（StatusBarActivity 充电时长滑块）完全同款：
 * 直接用 Compose 标准 [expandVertically] + [fadeIn] / [shrinkVertically] + [fadeOut]。
 *
 * 设计要求：状态栏那个展开动画很好，把它推广到**所有卡片的展开与收起**。
 * 因此移除旧的 spring 欠阻尼回弹（CardRevealExpandSpec damping=0.84 会过冲）+ 独立 alpha 追踪，
 * 全站卡片统一为标准 fade+纵向展开（无回弹、高度与透明度同属一个 AnimatedVisibility Transition，
 * 快速打断时一起反向、不会失步）。
 */

/**
 * 点击圆角 morph 专用 spec：**无过冲 tween**。
 *
 * ★ 为什么不用 `MaterialTheme.motionScheme.defaultSpatialSpec()`：
 *   Nevis 全局用 MaterialExpressiveTheme + MotionScheme.expressive()，其 defaultSpatialSpec
 *   是 spring(damping=0.8, stiffness=380) **欠阻尼弹簧，会过冲**；而 CSE 用普通 MaterialTheme，
 *   同名 API 是无过冲 tween。卡片圆角 morph 到 16dp 一旦过冲，clip 轮廓会出现畸形帧
 *   （圆角超尺寸 / 负值）→ 表现为卡片显示异常。改用 tween + FastOutSlowInEasing（无过冲）
 *   即可根治，且不牺牲水波纹与圆角裁切。
 *
 * ★ 触发方式为「按下」瞬间（全站普通卡片统一）：手指按下即播放圆角平滑放大到 16dp
 *   再平滑回落到基础连接圆角的一整段动画。用 [Animatable] 驱动 0→1→0 的进度，
 *   [lerp] 出实时圆角。两段分别用各自的 tween（放大快、回落稍缓），全程无硬切。
 */
private val RadiusExpandSpec = tween<Float>(130, easing = FastOutSlowInEasing)
private val RadiusCollapseSpec = tween<Float>(220, easing = FastOutSlowInEasing)

/**
 * ★ 314：持续按住时的圆角放大 spec —— 0.6 秒平滑涨到 16dp 全圆角（无过冲）。
 * 与短脉冲 [RadiusExpandSpec] 叠加：脉冲给按下瞬间即时反馈，本 spec 负责按住期间
 * 持续变大到顶并保持，松手时统一用 [RadiusCollapseSpec] 回落。
 */
private val RadiusHoldExpandSpec = tween<Float>(600, easing = FastOutSlowInEasing)

/**
 * Canvas 绘制阶段裁剪到 [shape]（圆角）—— 用于替代 `Modifier.clip(shape)`。
 *
 * ★ 为什么必须换成它（Android 11 首/末卡消失的真正根因）：
 *   `Modifier.clip()` 底层设置 graphicsLayer 的 clip + shape，走 RenderNode 的
 *   `setClipPath` 持久裁剪状态。首/末卡静止 shape 是**非对称** RoundRect（上16下5 /
 *   上5下16），动画中每帧重建 outline path；Android 11 (API 30) 的 RenderNode 对
 *   "逐帧变化的非对称 clip path" 处理有缺陷，动画结束后偶发卡在空路径 → 整卡被裁掉、
 *   松手也不恢复。中间卡四角始终对称（走 setRoundRect 快速路径）故不受影响；
 *   Android 13+/17 修好了该路径，所以 CSE 正常。改动画曲线（spring/tween）无效，
 *   因为症结是裁剪轮廓类型而非插值。
 *
 *   本函数改用 `drawWithContent { clipPath(...) { drawContent() } }`：在**每次绘制回调里**
 *   即时对 Canvas 裁剪（标准 Canvas.clipPath，全版本稳定），不碰 RenderNode 持久状态。
 *   点击水波纹是 clickable 的 indication，与背景/内容都在同一段 drawContent 里绘制，
 *   因此**水波纹同样被圆角裁切**（保留水波纹圆角裁切）。
 */
internal fun Modifier.clipWithShape(shape: Shape): Modifier = drawWithContent {
    // 捕获外层 ContentDrawScope：clipPath 的尾 lambda receiver 只是 DrawScope，
    // 没有 drawContent()，必须显式用外层 receiver 调用。
    val content = this
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply {
        when (outline) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
    clipPath(path) { content.drawContent() }
}

val LocalSegmentedItemShape = compositionLocalOf<Shape> { RoundedCornerShape(0.dp) }

/**
 * 卡片【上侧】圆角、【下侧】圆角的基准值（由 [SegmentedColumn] 下发：首/末 16dp、连接处 5dp）。
 * [BaseWidget] 点击时把这两个值各自 lerp 到 [CornerRadius]（16dp 全圆角）再回落，
 * 复刻 Amalor `ListItemDefaults.shapes(pressedShape = RoundedCornerShape(16.dp))` 的 M3E 手感。
 * 独立使用时默认 16dp（点击无变化）。
 */
val LocalSegmentedItemTopRadius = compositionLocalOf { CornerRadius }
val LocalSegmentedItemBottomRadius = compositionLocalOf { CornerRadius }

/**
 * 卡片按下圆角脉冲（0→1→0 的完整脉冲，与点击触发口径一致）。
 *
 * ★ 为什么抽成共享 helper：脉冲原本只内置在 [BaseWidget] 里，而功能页 / 关于页 /
 *   二级设置页里有大量「普通卡片」用的是不继承 BaseWidget 的自定义控件
 *   （SliderWidget / SpringTuneWidget / CurveEditorWidget / SegmentedChoiceWidget），
 *   它们用固定 shape 裁剪，完全没有按下圆角变换 —— 表现就是「只有首页卡片有」。
 *   把这些控件与 BaseWidget 统一走本 helper，全页按下反馈才一致。
 *
 * @param shape 当前帧的裁剪圆角：由外层 [SegmentedColumn] 下发的基准圆角
 *   （连接处 5dp / 首末 16dp）平滑放大到全圆角 [CornerRadius] 再回落；
 *   交给 [clipWithShape] 在 Canvas 阶段裁剪，水波纹与背景同样被裁切。
 * @param trigger 点击时启动一次完整脉冲。
 */
data class PressRadiusPulse(
    val shape: Shape,
    val trigger: () -> Unit,
    /** 手指按下：启动「持续按住变大」（0→1，[RadiusHoldExpandSpec] 0.6s 到全圆角并保持）。 */
    val onPress: () -> Unit,
    /** 手指抬起：结束保持并平滑回落到基准圆角。 */
    val onRelease: () -> Unit,
)

@Composable
fun rememberPressRadiusPulse(): PressRadiusPulse {
    // pulse：一次性短脉冲（0→1→0），按下瞬间的即时反馈。
    val pulse = remember { Animatable(0f) }
    // hold：持续按住进度（按下 0→1 到全圆角并保持；松手 →0）。与 pulse 相互独立。
    val hold = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // 当前帧圆角进度取两者较大：短脉冲先冲上去给反馈，按住则由 hold 接力保持到顶。
    val progress = maxOf(pulse.value, hold.value)
    val top = lerp(LocalSegmentedItemTopRadius.current, CornerRadius, progress)
    val bottom = lerp(LocalSegmentedItemBottomRadius.current, CornerRadius, progress)
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    val trigger = remember(pulse, scope) {
        {
            scope.launch {
                pulse.animateTo(1f, RadiusExpandSpec)
                pulse.animateTo(0f, RadiusCollapseSpec)
            }
            Unit
        }
    }
    val onPress = remember(hold, scope) {
        {
            scope.launch {
                hold.animateTo(1f, RadiusHoldExpandSpec)
            }
            Unit
        }
    }
    val onRelease = remember(hold, scope) {
        {
            scope.launch {
                hold.animateTo(0f, RadiusCollapseSpec)
            }
            Unit
        }
    }
    return PressRadiusPulse(shape, trigger, onPress, onRelease)
}

/**
 * 卡片「按下瞬间」圆角脉冲触发器 —— 全站普通卡片统一用它，在手指 down 的一刻触发脉冲。
 *
 * ★ 与 [BaseWidget] 的 [combinedClickable] 叠加使用：本 helper **不消费任何指针事件**
 *   （awaitFirstDown 用 requireUnconsumed=false，全程不 consume），因此不与整卡点击 / 长按、
 *   水波纹（indication）、内部 Slider / ButtonGroup 手势冲突 —— 各手势照常工作，本 helper
 *   只在按下那一刻调用同一个 [PressRadiusPulse.trigger]，全站脉冲曲线完全相同。
 *
 * 之所以不直接放进 [BaseWidget] 的 onClick：onClick 是**抬手**回调，会出现"按下没反应、
 * 松开才变圆角"的割裂感；设计要求按下瞬间即可见圆角变动，故单独用 pointerInput 监听 down。
 */
fun Modifier.pressRadiusPulseTrigger(pulse: PressRadiusPulse): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            // requireUnconsumed=false：即便 down 随后被内部控件消费，这里仍能观察到按下。
            awaitFirstDown(requireUnconsumed = false)
            pulse.trigger()   // 一次性短脉冲（即时反馈）
            pulse.onPress()   // ★314：持续按住 → 圆角持续变大到全圆角并保持
            // 等待本次手势全部抬起；全程不 consume，不干扰内部滑块拖动 / 按钮切换。
            do {
                val event = awaitPointerEvent()
            } while (event.changes.any { it.pressed })
            pulse.onRelease() // ★314：松手 → 结束保持、平滑回落到基准圆角
        }
    }

@Immutable
internal data class SegmentedItem(
    val key: Any?,
    val visible: Boolean,
    val customTopPadding: Dp? = null,
    val forceFlatTop: Boolean = false,
    val forceFlatBottom: Boolean = false,
    val content: @Composable (Shape) -> Unit,
)

class SegmentedColumnScope internal constructor() {
    internal val items = mutableListOf<SegmentedItem>()

    fun item(
        key: Any? = null,
        animatedVisibility: Boolean = true,
        topPadding: Dp? = null,
        forceFlatTop: Boolean = false,
        forceFlatBottom: Boolean = false,
        content: @Composable (Shape) -> Unit,
    ) {
        items += SegmentedItem(
            key = key ?: items.size,
            visible = animatedVisibility,
            customTopPadding = topPadding,
            forceFlatTop = forceFlatTop,
            forceFlatBottom = forceFlatBottom,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedColumn(
    modifier: Modifier = Modifier,
    title: String = "",
    // 手表屏（410px 宽）：左右收到 8dp、组间距收到 10dp（官方口径是 16/8），
    // 把横向空间尽量让给卡片内容。
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
    /**
     * 每条目的进出场动画开关（默认开）。
     *
     * ★ 关掉时，条目只按 [SegmentedItem.visible] 直接显隐，不再叠加 [AnimatedVisibility]。
     *   用途：当本列外层已经包了一层进出场过渡（例如功能页搜索结果在外层套了
     *   [androidx.compose.animation.AnimatedContent] 做整体淡入淡出），内层再叠
     *   [AnimatedVisibility] 会构成「过渡动画嵌套」——同一棵子树在父/子两层同时做
     *   enter/exit，命中 Compose 已知的崩溃（measure / compose 时序冲突，表现为
     *   连续输入/首次出现结果时概率性崩）。搜索结果列表就传 false，仅由外层统一淡入淡出。
     */
    animateItems: Boolean = true,
    content: SegmentedColumnScope.() -> Unit,
) {
    val items = SegmentedColumnScope().apply(content).items
    if (items.isEmpty()) return

    Column(modifier.padding(contentPadding)) {
        if (title.isNotEmpty()) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 14.dp, bottom = 6.dp),
            )
        }

        val firstVisible = items.indexOfFirst { it.visible }
        val lastVisible = items.indexOfLast { it.visible }
        items.forEachIndexed { index, item ->
            key(item.key ?: index) {
                // 连接式卡片：首/末条目外侧 16dp、相邻连接处 5dp（静态值）。
                // 上/下圆角分别下发给 BaseWidget：未按压时用这里的值，按下时各自动画到 16dp。
                val topRadiusTarget =
                    if (item.forceFlatTop) 0.dp
                    else if (index == firstVisible) CornerRadius
                    else ConnectionRadius
                val bottomRadiusTarget =
                    if (item.forceFlatBottom) 0.dp
                    else if (index == lastVisible) CornerRadius
                    else ConnectionRadius
                val shape: Shape = RoundedCornerShape(
                    topRadiusTarget, topRadiusTarget, bottomRadiusTarget, bottomRadiusTarget
                )
                val topPadding by animateDpAsState(
                    item.customTopPadding ?: if (index == firstVisible) 0.dp else SegmentedGap,
                    MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "segmented_top_padding",
                )
                // 可见性：默认用 AnimatedVisibility（高度 + 透明度一起动画），隐藏条目不占布局空间。
                // 但当外层已包了一层进出场过渡（如搜索结果列表外的 AnimatedContent）时，内层再叠
                // AnimatedVisibility 会造成「过渡动画嵌套」——同一子树在父/子两层同时做 enter/exit，
                // 命中 Compose 已知崩溃（measure / compose 时序冲突）。此时 [animateItems] = false，
                // 直接按 [SegmentedItem.visible] 显隐，仅由外层统一做淡入淡出。
                val itemSlot: @Composable () -> Unit = {
                    Box(Modifier.padding(top = topPadding)) {
                        CompositionLocalProvider(
                            LocalSegmentedItemShape provides shape,
                            LocalSegmentedItemTopRadius provides topRadiusTarget,
                            LocalSegmentedItemBottomRadius provides bottomRadiusTarget,
                        ) {
                            item.content(shape)
                        }
                    }
                }
                if (animateItems) {
                    // ★ 全站卡片统一展开动画：与状态栏功能界面同款的标准 fade + 纵向展开
                    //   （无回弹），高度与透明度同属一个 AnimatedVisibility Transition，
                    //   快速打断时一起反向、不会失步。
                    AnimatedVisibility(
                        visible = item.visible,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        itemSlot()
                    }
                } else if (item.visible) {
                    itemSlot()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BaseWidget(
    modifier: Modifier = Modifier,
    title: String,
    description: String? = null,
    /**
     * 由外层 `SegmentedColumn` 下发的连接圆角（首/末 16dp、连接处 5dp）。
     *
     * 恒定值：裁剪与背景都用它，全程不随按压变化（不要动态圆角 —— 见下方说明）。
     */
    shape: Shape,
    icon: Painter? = null,
    iconVector: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    /** 长按回调（如长按版本卡片清除「不再提示」标记）；为 null 时不启用长按。 */
    onLongClick: (() -> Unit)? = null,
    onTrailingClick: (() -> Unit)? = null,
    trailingDivider: Boolean = false,
    foreContent: @Composable () -> Unit = {},
    enabled: Boolean = true,
    /** 卡片底色。默认 [ColorScheme.surfaceBright]（Amalor 的连续卡片底色）。 */
    containerColor: Color = MaterialTheme.colorScheme.surfaceBright,
    /** 卡片内容色（标题 / 图标 / 说明）。默认 [ColorScheme.onSurface]。 */
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    /** 左侧图标边长。默认 24dp（列表项常规尺寸）；品牌图标可调大。 */
    iconSize: Dp = 24.dp,
    /**
     * 左侧图标着色。默认 [ColorScheme.onSurfaceVariant]（M3 规范：图标用 onSurfaceVariant）。
     * 传 [Color.Unspecified] 表示**不染色**，用于彩色图标（如作者头像、品牌 Logo）。
     */
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** 左侧图标裁剪形状（如作者头像的圆角矩形）；null 表示不裁剪。 */
    iconShape: Shape? = null,
    /**
     * 大尺寸图标作为卡片根 Box 的**兄弟层**独立绘制，不参与 Row 的 leading 宽度测量；
     * Row 内只保留 [iconOverlaySlotSize] 宽的占位，使文案起点与其他卡片严格对齐。
     * 仅用于作者头像这类「比标准图标大、但不应挤压文案」的场景。
     */
    iconOverlayAligned: Boolean = false,
    /** [iconOverlayAligned] 时 Row 内的 leading 占位宽度，取标准图标槽宽（24dp）。 */
    iconOverlaySlotSize: Dp = 24.dp,
    /**
     * 无图标时是否**保留等宽的 leading 槽位**。
     *
     * `ListItem` 的正文起点是 `startPadding + leading 宽度`（见 material3 源码
     * `ListItem.place`），所以"有没有图标"会直接改变标题的左边缘：有图标时文字
     * 从 `16+图标宽` 起，无图标时从 `16dp` 起。同一列里两种卡片混排时标题就会
     * 左右参差 —— 即"图标/开关错位"。
     *
     * 置 true（**默认**）时无图标也占一个 [iconSize] 宽的空槽，让标题与同列
     * 有图标的卡片严格左对齐 —— 与旧版卡片（无图标时 `Spacer(24.dp)`）一致；
     * 置 false 时文字顶左，与 Amalor 的无图标卡片一致。
     */
    reserveLeadingSlot: Boolean = true,
    /**
     * 卡片内容区的四周内边距。**默认 16.dp（旧版卡片的 `padding(16.dp)`）**。
     *
     * 两行卡片（如拖拽条）的首行需要收紧上下边距（旧版为 top 12 / bottom 4，
     * 因为下方那一行自带 bottom 8），此时由调用方覆盖。
     */
    // 手表屏：横向 14dp、纵向 11dp（常规屏是 16dp）。单行卡片高度约 44dp。
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
    /**
     * 标题行右侧的槽位（与标题**垂直居中**同行渲染）。
     *
     * 用于数值指示器这类"跟着标题走"的小控件：放在这里只占标题行的右端，
     * 说明文字独占下方整行宽度，不会被右侧附件挤成窄列。整卡右侧附件
     * （开关 / 箭头）仍走 [trailingContent]。
     */
    trailingHeadline: (@Composable () -> Unit)? = null,
    trailingContent: @Composable ((MutableInteractionSource) -> Unit)? = null,
) {
    // ★ 统一触感入口：Compose 系统触感 + 忽略全局开关的 View 触感 + Vibrator 兜底，
    //   避免系统关掉「触感反馈」或 ROM 吞掉短振时「点开关完全没反应」。
    val tick = Haptic.rememberTick()
    val interactionSource = remember { MutableInteractionSource() }
    val trailingInteractionSource = remember { MutableInteractionSource() }
    // ★ 圆角 morph 由「按下瞬间」触发一次完整脉冲（0→1→0），不再由 isPressed 持续驱动，
    //   也不再挂在 onClick（抬手才动）—— 见下方 modifier 链上的 pressRadiusPulseTrigger。
    //   水波纹（LocalIndication）仍走 pressed 态不变；这里只控制圆角动画。
    //   抽成 rememberPressRadiusPulse 供全站所有普通卡片共用（见该函数说明）。
    val pressPulse = rememberPressRadiusPulse()
    val trailingContentInteractionSource = if (onTrailingClick != null || trailingDivider) {
        trailingInteractionSource
    } else {
        interactionSource
    }
    val alpha = if (enabled) 1f else 0.38f
    val descriptionColor = contentColor.copy(alpha = 0.7f)
    val clickableModifier = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = interactionSource,
            // 水波纹按压反馈（设计要求保留）；圆角 morph 走背景绘制，不靠 indication。
            indication = LocalIndication.current,
            // 圆角脉冲已改由 modifier 链的 pressRadiusPulseTrigger 在「按下瞬间」触发，
            // 这里只处理业务逻辑与触感；即便该卡片 onClick 为空，按下也有圆角反馈。
            onClick = { if (onClick != null) { tick(); onClick() } },
            onLongClick = onLongClick?.let { longClick ->
                { tick(); longClick() }
            },
        )
    } else {
        Modifier
    }
    // 手写 Row 而非 ListItem：material3 的 ListItem 把 leading/trailing 槽位对齐到
    // 首行文字，多行卡片里图标和开关会"顶"在标题一行上（视觉上不居中）。
    // Row + CenterVertically 让图标、开关、箭头相对整卡垂直居中。
    //
    // ★ 按下圆角：复刻 CSE / Amalor 全圆角 16dp 观感，触发源为「按下瞬间」。
    //   上、下两组圆角各自从"基础连接圆角"lerp 到 16dp 全圆角再回落 —— 按下整卡时
    //   radiusProgress 走一整段 0→1→0 的无过冲脉冲，圆角平滑放大再平滑收回，全程无硬切。
    //   pressShape 交给 clipWithShape() 走 Canvas 裁剪，同时裁背景和水波纹；
    //   Canvas 裁剪继续规避 Android 11 对"动画中非对称 shape 的 RenderNode clip"的缺陷。
    // pressShape 由共享 helper 提供：基准连接圆角 → 全圆角 16dp → 回落的按下脉冲。
    val pressShape = pressPulse.shape
    val trailing = trailingContent
    // 根容器用 Box：常规图标仍走 Row 的 leading 槽；iconOverlayAligned 时头像作为
    // Box 的兄弟层独立绘制，不参与 Row 宽度测量，避免挤压文案或被父槽 clamp。
    Box(
        // 水平居左、垂直居中：外部卡片若用 heightIn(min = ...) 钉高（如功能页四个作用域入口
        // 的 66dp），Box 会高于内容行；默认 TopStart 会让图标/文字/箭头贴顶，
        // CenterStart 使整行相对卡片垂直居中且文字仍从左侧起始。
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            // clipWithShape 走 Canvas 绘制阶段裁剪（非 Modifier.clip 的 RenderNode 裁剪），
            // 规避 Android 11 对"动画中非对称圆角 clip path"的缺陷 → 首/末卡不再消失。
            // pressShape 同时裁背景与点击水波纹（设计要求水波纹被裁剪），按压圆角放大动画保留。
            .clipWithShape(pressShape)
            .background(containerColor)
            // 圆角脉冲：手指按下瞬间触发（不消费事件，不影响 combinedClickable 的点击/长按、
            // 水波纹及 trailing 各类手势），与四类自定义卡片口径一致。
            .pressRadiusPulseTrigger(pressPulse)
            .then(clickableModifier)
            .then(if (enabled) Modifier else Modifier.semantics { disabled() }),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        when {
            iconOverlayAligned && icon != null -> {
                // 与其他卡片标准图标槽等宽的占位，保证文案起点严格对齐
                Spacer(Modifier.size(iconOverlaySlotSize))
            }
            icon != null -> Box(
                modifier = Modifier.size(iconSize),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    icon, null,
                    modifier = Modifier.alpha(alpha)
                        .then(iconShape?.let { Modifier.clipWithShape(it) } ?: Modifier),
                    tint = iconTint,
                )
            }
            iconVector != null -> Box(
                modifier = Modifier.size(iconSize),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    iconVector, null,
                    modifier = Modifier.alpha(alpha),
                    tint = iconTint,
                )
            }
            // 无图标但要求对齐：占一个等宽空槽，使标题左边缘与同列卡片一致。
            reserveLeadingSlot -> Spacer(Modifier.size(iconSize))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .alpha(alpha),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = contentColor)
                    if (enabled) foreContent()
                }
                trailingHeadline?.invoke()
            }
            // 说明文字与标题之间**不加额外间距**（旧版就是 Column 直接堆叠），
            // 纵向留白全部由 [contentPadding] 承担。
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = descriptionColor,
                    modifier = Modifier.alpha(alpha),
                )
            }
        }
        if (trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailingDivider) VerticalDivider(modifier = Modifier.height(32.dp))
                Box(
                    modifier = Modifier
                        .then(
                            if (onTrailingClick != null) {
                                Modifier.clickable(
                                    enabled = enabled,
                                    interactionSource = trailingInteractionSource,
                                    indication = LocalIndication.current,
                                    onClick = onTrailingClick,
                                )
                            } else Modifier,
                        )
                        .padding(start = if (trailingDivider) 16.dp else 0.dp),
                ) { trailing(trailingContentInteractionSource) }
            }
        }
        } // Row

        // ★ 兄弟层头像：与 Row 同级，不参与 Row 的水平测量。
        //   中心点对齐 Row 内标准图标槽中心（contentPadding.horizontal + slot/2），
        //   因此 40dp 头像左缘落在 contentPadding.horizontal - (iconSize - slot)/2，
        //   既不越出卡片边界，右缘也不碰文案，文案仍与其他卡片严格对齐。
        if (iconOverlayAligned && icon != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = contentPadding.calculateLeftPadding(LayoutDirection.Ltr))
                    .offset(x = -(iconSize - iconOverlaySlotSize) / 2)
                    .size(iconSize),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    icon, null,
                    modifier = Modifier.alpha(alpha)
                        .then(iconShape?.let { Modifier.clipWithShape(it) } ?: Modifier),
                    tint = iconTint,
                )
            }
        }
    }
}

@Composable
fun SwitchWidget(
    modifier: Modifier = Modifier,
    title: String,
    description: String? = null,
    shape: Shape,
    icon: Painter? = null,
    iconVector: ImageVector? = null,
    enabled: Boolean = true,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)? = null,
    trailingDivider: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surfaceBright,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    /** 见 [BaseWidget.reserveLeadingSlot]：无图标时保留等宽空槽以对齐标题。 */
    reserveLeadingSlot: Boolean = false,
    /** 内容区四周内边距。嵌入其它卡片内部时传 PaddingValues(0.dp) 避免「卡套卡」双倍缩进。 */
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
) {
    // ★ 触感分工（三通道见 util.Haptic）：
    //   - 点整卡（标题/说明区）→ BaseWidget 的 clickable 统一触发一次；
    //   - 点 Switch 本体 → Compose 会消费该点击、不冒泡到整卡，故在此单独触发。
    //   两条路径各恰好一次，避免「切换开关没震动」也避免双震。
    val tick = Haptic.rememberTick()
    val handleCheckedChange: (Boolean) -> Unit = { value ->
        tick()
        onCheckedChange(value)
    }
    BaseWidget(
        modifier = modifier,
        title = title,
        description = description,
        shape = shape,
        icon = icon,
        iconVector = iconVector,
        enabled = enabled,
        // 整卡点击：触感已由 BaseWidget 提供，这里只做状态切换，不再重复触发。
        onClick = onClick ?: { onCheckedChange(!checked) },
        trailingDivider = trailingDivider,
        containerColor = containerColor,
        contentColor = contentColor,
        reserveLeadingSlot = reserveLeadingSlot,
        contentPadding = contentPadding,
        trailingContent = { interactionSource ->
            Switch(
                enabled = enabled,
                checked = checked,
                onCheckedChange = handleCheckedChange,
                interactionSource = interactionSource,
                colors = SwitchDefaults.colors(
                    checkedIconColor = MaterialTheme.colorScheme.primary,
                    uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                thumbContent = {
                    androidx.compose.material3.Icon(
                        painter = painterResourceCompat(if (checked) R.drawable.check else R.drawable.close),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
    )
}

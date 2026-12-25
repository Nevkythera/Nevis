package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme

/**
 * 顶栏 / 底栏的**渐变不透明度底色** —— 替代 CSE 的 miuix 玻璃模糊 / COUI 的凝光模糊。
 *
 * ## 为什么是"渐变不透明度"而不是模糊，也不是纯色大色块
 *
 * 模糊（COUI 凝光 / CSE miuix）靠 RuntimeShader（AGSL），**最低 Android 13（API 33）**；
 * 本模块 minSdk=30（Android 11），没有 shader。
 *
 * COUI 官方在有 shader 时画的是「渐变模糊」= 渐变模糊半径 + 一张**垂直渐变底色**
 * （顶部浓、底部透明，融入下方内容，见 `TopAppBarGlow.kt` / `GradientBackgroundDrawable`）；
 * 无 shader 的**安全降级**会把模糊和渐变一起清掉，退化成 `background(baseColor)` 纯色大色块。
 *
 * ## 两主题分流（重要）
 * - **COUI**：在组件库官方 `TopAppBarGlow.kt` 的 `GradientBackgroundDrawable` 形态上
 *   **加大 alpha 与浓区范围**（官方原始 stops 遮罩极小、几乎全透明，实机形同虚设）；
 *   整体不透明度改由与栏体同源的 `displayedHeightOffset` 连续驱动
 *   （不用官方 `glowScrollOffsetPx`：它在 `heightOffset==0` 时切到 `contentOffset`，
 *   弹簧起停瞬间会跳变，表现为色块某一时刻突然显示/消失）。
 * - **M3E**：对齐官方 `LargeTopAppBar` 的 `containerColor → scrolledContainerColor`
 *   按 `collapsedFraction` 插值（等价于 `lerp(pageColor, barColor, collapsedFraction)`）。
 *
 * 边缘保持直角（COUI 官方 topbar 无圆角，topbar 边缘不要圆角）。
 */
object NevisBars {

    /**
     * 顶栏折叠后露出的底色颜色。
     *
     * 用 `surfaceContainer` 而非 `surface`：页面底色也是 surfaceContainer，
     * 折叠后色块要与页面底色**略微区分**开，所以用更高一阶的
     * `surfaceContainerHigh`（MD3 的 tonal elevation 语义）。
     */
    @Composable
    @ReadOnlyComposable
    fun topBarColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

    /** 底栏色块颜色（比页面底色高一阶，与顶栏同材质）。 */
    @Composable
    @ReadOnlyComposable
    fun bottomBarColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

    /** 页面底色（卡片浮在它上面）。 */
    @Composable
    @ReadOnlyComposable
    fun pageColor(): Color = MaterialTheme.colorScheme.surfaceContainer

    /** 底栏上沿分隔线：色块与内容之间的一条极淡描边，避免"糊成一片"。 */
    @Composable
    @ReadOnlyComposable
    fun dividerColor(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
}

/**
 * **COUI 专用**：顶栏渐变底色的 alpha stops —— 在 COUI 17 `GradientBackgroundDrawable`
 * 形态上**加大浓度与范围**（官方原始 stops 浅 `1→0.7→0` / 深 `0.4→0` 遮罩极小、
 * 几乎全透明，实机上色块形同虚设，故保留此前调好的自定义遮罩）：
 * - 深色：顶部 `0.78f`，中段 `0.45f→0.6f` 保持浓区，`0.82f→0.22f` 渐隐，`1f→0f` 收尾；
 * - 浅色：顶部 `1f`，浓区延伸到 `0.72f→0.88f`，再经 `0.9f→0.35f` 渐隐，`1f→0f` 收尾。
 *
 * Compose 的 `Brush.verticalGradient` 以 `0f` 为顶部、`1f` 为底部，与官方
 * `GradientBackgroundDrawable` 的 `LinearGradient(0, height, 0, 0)` 镜像一致
 * （顶部最浓、下沿渐隐到透明）。
 *
 * ★ 整体不透明度由 [alpha] 在绘制阶段直接乘进各 stop，与展开收起进度同源连续变化，
 *   不依赖 `graphicsLayer` 的 alpha 订阅时序（避免某一时刻突然显示/消失）。
 *   M3E 主题不使用本函数，见 [barSurfaceForStyle] 与 `NevisPage` ② 层的主题分流。
 *
 * 深浅档由 [color] 亮度判定（[color] 即 `surfaceContainerHigh`），与底色同源。
 */
fun topBarGradientStops(
    color: Color,
    alpha: Float = 1f,
): Array<Pair<Float, Color>> =
    if (color.luminance() < 0.5f) {
        arrayOf(
            0f to color.copy(alpha = 0.78f * alpha),
            0.45f to color.copy(alpha = 0.6f * alpha),
            0.82f to color.copy(alpha = 0.22f * alpha),
            1f to color.copy(alpha = 0f),
        )
    } else {
        arrayOf(
            0f to color.copy(alpha = 1f * alpha),
            0.72f to color.copy(alpha = 0.88f * alpha),
            0.9f to color.copy(alpha = 0.35f * alpha),
            1f to color.copy(alpha = 0f),
        )
    }

/**
 * 把节点变成一块**不透明色块**（栏体背景）。底栏等不需要渐变的场景仍用这个。
 *
 * @param color 通常来自 [NevisBars.bottomBarColor]。
 */
fun Modifier.barSurface(color: Color): Modifier = this.background(color)

/**
 * 顶栏折叠底色背景便捷版（直角、无圆角），按主题分流：
 * - **COUI**：渐变不透明度底色（[topBarGradientStops]），渐变按 Box 自身高度分布；
 * - **M3E**：对齐官方 `LargeTopAppBar` 的 `containerColor → scrolledContainerColor`
 *   按 `collapsedFraction` 插值（纯色 + 折叠进度 alpha）。
 *
 * 需要按可见高度裁渐变的场景（[NevisPage] 有 barArea 时）请在 DrawScope 里自行绘制。
 */
@Composable
fun Modifier.barSurfaceForStyle(color: Color, style: AppUiStyle): Modifier {
    return if (style == AppUiStyle.COUI) {
        this.background(brush = Brush.verticalGradient(*topBarGradientStops(color)))
    } else {
        this.background(color)
    }
}

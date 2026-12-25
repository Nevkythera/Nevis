package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.MaterialBlurDefaults
import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiMaterialBlur
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.effect.MaterialBackdropProvider
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider
import io.github.suqi8.coui.kmp.effect.MaterialBlurSpec
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 整个应用共享的 **overlay backdrop**（COUI Scaffold 宿主录制）。 —— 对齐 CSE 同源实现
 *
 * COUI 官方 `OverlayDialog` / `OverlayInputDialog` / `OverlayDropdownPopup` 的面板绘制在
 * Scaffold 的 popup host 中（与页面内容兄弟），因此它们可以安全地采样一个录制了整页
 * 内容的 backdrop —— 这正是"材质效果"的来源。AppTheme 创建并记录它，通过本 local
 * 传给各对话框调用点。
 */
val LocalCouiOverlayBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 给 COUI `OverlayDialog` / `OverlayInputDialog` 的 `backgroundModifier` 用的
 * 对话框级材质模糊（coui-blur `MaterialBlurDefaults.dialog`：200px + 明暗双套混色）。
 *
 * 面板 clip 已由 COUI 处理，这里保持 RectangleShape；不支持 runtime shader 时返回
 * Modifier（空），调用方需保留不透明底色兜底。
 */
@Composable
fun rememberCouiDialogBlur(backdrop: Backdrop?): Modifier {
    if (backdrop == null) return Modifier
    val isDark = COUITheme.colorScheme.isDark
    return remember(backdrop, isDark) {
        Modifier.couiMaterialBlur(
            backdrop = backdrop,
            style = MaterialBlurDefaults.dialog(isDark),
        )
    }
}

/** COUI 对话框底色：有材质模糊时透明（让模糊透出），否则保留官方实色。 */
@Composable
fun couiDialogBackgroundColor(hasBlur: Boolean): Color =
    if (hasBlur) Color.Transparent else COUITheme.colorScheme.surface

/**
 * COUI 17 **内部模糊**（coui-blur）桥接层。 —— 对齐 CSE 同源实现
 *
 * COUI 原生控件（FloatingNavigationBar / SegmentButton / SearchBar / Button / ListPopup /
 * Dialog）的 ColorOS 17 完整材质与动效，统一通过两个 CompositionLocal 取模糊能力：
 *  - `LocalMaterialBackdrop` —— 按钮、悬浮栏、分段按钮等；
 *  - `LocalPopupMaterialBlur` —— 弹窗菜单 / 下拉列表。
 *
 * coui-ui 自身不采集内容（纯 UI 库），默认这两个 provider 都是 null，于是控件全部退化为
 * 「不透明实色填充」。本文件录制页面内容、把 COUI 的 spec 翻译成 coui-blur 的 blur style
 * 并绘制。Android 11（无 runtime shader）下 [rememberCouiPageBackdrop] 返回 null，控件自动
 * 回退到不透明实色——安全降级。
 *
 * 铁律：记录端与采样端必须是兄弟。调用方把 `Modifier.layerBackdrop` 放在内容容器上，
 * 导航栏/弹窗等采样端放在它的兄弟节点。
 */

/**
 * 创建一页的 COUI backdrop（记录端）。
 *
 * 内部先垫一层不透明 [surfaceColor] 再录内容；返回 null 表示设备不支持 runtime shader。
 */
@Composable
fun rememberCouiPageBackdrop(surfaceColor: Color): Backdrop? {
    if (!isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
}

/** COUI 的 MaterialBackdropSpec → coui-blur 的 ViewBlurStyle（字段一一对应）。 */
private fun MaterialBackdropSpec.toViewBlurStyle(): ViewBlurStyle = ViewBlurStyle(
    blurRadiusPx = blurRadiusPx,
    layer1 = layer1,
    mode1 = mode1,
    layer2 = layer2,
    mode2 = mode2,
)

/** COUI effect 包的混合模式 → coui-blur 包的混合模式（枚举值一一对应）。 */
private fun MaterialBlurBlendMode.toBlurBlendMode(): MaterialBlendMode = when (this) {
    MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
    MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
    MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
    MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
}

/** COUI 的 MaterialBlurSpec → coui-blur 的 MaterialBlurStyle。 */
private fun MaterialBlurSpec.toMaterialBlurStyle(): MaterialBlurStyle = MaterialBlurStyle(
    blurRadiusPx = blurRadiusPx,
    mixColor = mixColor,
    blendColor = blendColor,
    blendMode = blendMode.toBlurBlendMode(),
)

/**
 * 构造 [MaterialBackdropProvider]：给按钮/悬浮栏/分段按钮等提供 COUI 17 背景模糊。
 * backdrop 为 null（不支持 shader）时返回 null，COUI 控件自动回退到不透明实色。
 */
fun couiMaterialBackdropProvider(backdrop: Backdrop?): MaterialBackdropProvider? {
    if (backdrop == null) return null
    return MaterialBackdropProvider { spec, shape ->
        Modifier.couiViewBlur(
            backdrop = backdrop,
            style = spec.toViewBlurStyle(),
            shape = shape,
        )
    }
}

/**
 * 构造 [MaterialBlurProvider]：给弹窗菜单/下拉列表提供 COUI 17 材质模糊。
 * 返回 Modifier?（null = 无法绘制 → COUI 保留不透明 fallback），与 COUI 接口约定一致。
 */
fun couiPopupMaterialBlurProvider(backdrop: Backdrop?): MaterialBlurProvider? {
    if (backdrop == null) return null
    return MaterialBlurProvider { spec, shape ->
        Modifier.couiMaterialBlur(
            backdrop = backdrop,
            style = spec.toMaterialBlurStyle(),
            shape = shape,
        )
    }
}

/** 把 [backdrop] 作为记录端加到内容容器上（coui-blur 版本）；null 时返回空 Modifier。 */
fun Modifier.couiLayerBackdrop(backdrop: Backdrop?): Modifier =
    if (backdrop is LayerBackdrop) this.layerBackdrop(backdrop)
    else this

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.suqi8.coui.kmp.basic.SwitchDefaults
import io.github.suqi8.coui.kmp.basic.SwitchColors
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * COUI 设置行图标染色。（对齐 CSE 同名函数）
 *
 * CSE 里此函数会在「COUI 主题 + 开启莫奈 + 有系统色」时把图标染成 `monet.primary`，
 * 否则回落到传入的 fallback。Nevis 的 [NevisTheme] 已经把种子色映射进 COUI 固定色板
 * （见 `toCouiColors` / `COUITheme(colors=...)`），因此 `COUITheme.colorScheme.primary`
 * 本身就是当前莫奈主色 —— 无需 CSE 那套额外的 local，直接返回 COUI 主色即可，
 * 关闭动态色时同样是安全的固定色板值。
 */
@Composable
fun cardIconTint(fallback: Color): Color {
    // 始终用 COUI 当前色板主色（已含莫奈/固定色），fallback 仅作极端兜底。
    val primary = COUITheme.colorScheme.primary
    return if (primary == Color.Unspecified) fallback else primary
}

/**
 * COUI 开关配色。（状态语义对齐 COUI 官方 `SwitchDefaults.switchColors`，跟随主题色）
 *
 * ## 官方语义（Switch.kt KDoc + switchColors 默认）
 * - **选中**：轨道 = `couiColorControls`/primary（主题色实心），滑块 = onPrimary；
 * - **未选中（可点击）**：轨道 = `couiColorControls` 弱化态，滑块 = labelOnColor；
 * - **禁用**：轨道 = `couiColorPressBackground`，滑块 = `coui_switch_thumb_disable_color`。
 *
 * ## 本实现的修正
 * 旧实现只覆盖 3 个选中态参数，未选中轨道走官方默认 `dragHandle` —— 而 Nevis 的
 * MonetMapping 把 `dragHandle` 映射成中性 `outlineVariant`，既不跟随主题色预设，
 * 深色下又与禁用态 `secondaryContainer` 同为半透明白、难以区分（"看起来不可打开"）。
 *
 * 现按官方语义显式指定全部 8 个状态色：
 * - 未选中轨道改用 [COUITheme.colorScheme].secondary（= couiColorSecondary，主题色 15%/25%，
 *   由 primary 派生 → **跟随主题色预设**），与选中态同色系、明显区别于禁用态；
 * - 禁用态保留官方 `disable` / `secondaryContainer` / `disabledSliderThumb` 角色，
 *   确保"禁用"与"可点击关闭"在深浅色下都拉得开。
 */
@Composable
fun couiSwitchColors(): SwitchColors {
    val scheme = COUITheme.colorScheme
    return SwitchDefaults.switchColors(
        checkedThumbColor = scheme.onPrimary,
        uncheckedThumbColor = scheme.labelOnColor,
        disabledCheckedThumbColor = scheme.disabledSliderThumb,
        disabledUncheckedThumbColor = scheme.disabledSliderThumb,
        checkedTrackColor = scheme.primary,
        uncheckedTrackColor = scheme.secondary,
        disabledCheckedTrackColor = scheme.disable,
        disabledUncheckedTrackColor = scheme.secondaryContainer,
    )
}

@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.Colors
import io.github.suqi8.coui.kmp.theme.MonetRoles
import io.github.suqi8.coui.kmp.theme.mapMd3RolesToCOUIColorsCommon

/**
 * 把 COUI 17 [io.github.suqi8.coui.kmp.theme.Colors] 色板桥接成 Material3 [ColorScheme]，
 * 让 Nevis 现有的 Material3 widget 在 COUI 主题下自动呈现 ColorOS 17 配色
 * （无需重写每个 widget）。字段口径与 CSE / ONextBox 同款。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun couiBridgedColorScheme(): ColorScheme {
    val c = COUITheme.colorScheme
    return expressiveLightColorScheme().copy(
        primary = c.primary,
        onPrimary = c.onPrimary,
        primaryContainer = c.containerTheme,
        onPrimaryContainer = c.labelPrimary,
        inversePrimary = c.primary,
        secondary = c.secondary,
        onSecondary = c.labelOnColor,
        secondaryContainer = c.secondaryContainer,
        onSecondaryContainer = c.labelSecondary,
        tertiary = c.additional,
        onTertiary = c.labelOnColor,
        tertiaryContainer = c.assist,
        onTertiaryContainer = c.labelOnColor,
        background = c.background,
        onBackground = c.labelPrimary,
        surface = c.surface,
        onSurface = c.labelPrimary,
        surfaceVariant = c.surfaceWithCard,
        onSurfaceVariant = c.labelSecondary,
        surfaceTint = c.primary,
        inverseSurface = c.labelPrimary,
        inverseOnSurface = c.background,
        error = c.error,
        onError = c.onError,
        errorContainer = c.errorTextBg,
        onErrorContainer = c.labelPrimary,
        outline = c.outline,
        outlineVariant = c.divider,
        scrim = c.mask,
        surfaceContainer = c.backgroundWithCard,
        surfaceContainerHigh = c.backgroundElevatedWithCard,
        surfaceContainerHighest = c.cardPressed,
        surfaceContainerLow = c.surfaceWithCard,
        surfaceContainerLowest = c.background,
        surfaceBright = c.card,
        surfaceDim = c.backgroundWithCard,
    )
}

/**
 * MD3 [ColorScheme] → COUI [Colors]（COUI 官方角色映射，CSE / ONextBox 同款）。
 *
 * 用 Nevis 现有种子色算出的 MD3 scheme 作为输入，映射进 COUI 固定色板，
 * 再通过 `COUITheme(colors=...)` 注入 —— 完全绕开 COUI 的 MonetSystem 代码路径
 * （该路径依赖旧 material-kolor，会在运行时 NoClassDefFoundError）。
 */
fun ColorScheme.toCouiColors(dark: Boolean): Colors = mapMd3RolesToCOUIColorsCommon(
    MonetRoles(
        primary = primary,
        onPrimary = onPrimary,
        primaryFixed = primaryFixed,
        onPrimaryFixed = onPrimaryFixed,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant,
        onSurfaceVariant = onSurfaceVariant,
    ),
    dark,
)

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig

/**
 * 应用统一的界面外壳：**显示大小（[NevisConfig.displayScale]）缩放 + 莫奈取色主题**。
 *
 * 把 MainScreen 里「覆写 LocalDensity + 套 NevisTheme」这段重复逻辑抽出来，
 * 供独立 Activity（四个作用域二级页）复用 —— 否则每个 Activity 都得手写一遍
 * 密度换算与深色判定，且两处口径很容易漂移。
 *
 * @param config 配置容器；显示大小与深浅色模式都从这里读。
 */
@Composable
fun NevisScaffold(
    config: ConfigStore,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (config.themeMode.value) {
        NevisConfig.THEME_DARK -> true
        NevisConfig.THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }

    // ★ 显示大小：dp 与 sp 一起缩放，只作用于本应用界面。放最外层，
    //   让 NevisTheme 里的排版样式也一并跟着变（与 MainScreen 同口径）。
    val displayScale = config.displayScale.value
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(displayScale, baseDensity) {
        Density(
            density = baseDensity.density * displayScale,
            fontScale = baseDensity.fontScale * displayScale,
        )
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        NevisTheme(darkTheme = darkTheme, config = config, content = content)
    }
}

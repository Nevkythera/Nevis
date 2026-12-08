package com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette

/**
 * 首页「已激活」高亮卡片 & 关于页双图形的 **M3E 几何图形取色**（移植自 CSE v515 交接包）。
 *
 * ## 直接读取 navigation bar 图标所在的背景色块
 * 底部导航栏选中图标背后的色块是：
 * ```kotlin
 * NavigationBarItemDefaults.colors(
 *     indicatorColor = MaterialTheme.colorScheme.secondaryContainer, ...)
 * ```
 * 本模块**直接读取这个角色色** `MaterialTheme.colorScheme.secondaryContainer` 作为图形色，
 * 不再用种子色重新派生。深 / 浅色模式天然满足：该角色色会随系统深浅主题自动切换
 * （浅色档 ≈ tone 90、深色档 ≈ tone 30），与导航栏那个色块完全一致。
 *
 * ## 与 [MaterialTheme] 同源、随主题重算
 * 因为读的是 `MaterialTheme.colorScheme`，主题（深/浅、动态取色）变化时图形色自动跟着变。
 *
 * ## 碰撞兜底（仅状态卡片需要）
 * 首页状态卡片的 M3E 图形画在彩色卡片之上，若该角色色与卡片底色**完全相同**（极端主题），
 * 用同色相、相邻 tone 档兜底推开，保证图形仍可见。关于页双图形是背景装饰，直接用
 * [navBarIconBlockColor] 即可。
 */

/** navigation bar 色块 secondary palette 的染色度（TonalSpot 固定 C=16），仅用于碰撞兜底换档。 */
private const val SECONDARY_CHROMA = 16.0

/**
 * 直接读取导航栏图标背景色块（secondaryContainer）。深/浅随主题自动切换，
 * 与导航栏那个色块完全一致。任何异常都用当前主题兜底返回，绝不崩溃。
 */
@Composable
fun navBarIconBlockColor(): Color = MaterialTheme.colorScheme.secondaryContainer

/**
 * 状态卡片 M3E 图形取色：以导航栏图标背景色块为基准；若该角色色与卡片底色完全相同，
 * 用同色相、相邻 tone 档兜底推开，保证图形仍可见。
 */
@Composable
fun m3eSeedTint(
    cardBackground: Color,
): Color {
    val base = navBarIconBlockColor()
    return base.distinctFrom(cardBackground)
}

/**
 * 碰撞兜底：若基准色与卡片底色完全相同，沿同色相把 tone 推到相邻档（±12），
 * 保证图形仍可见。其它情况原样返回。全链路 `runCatching` 兜底，异常则退回原色。
 */
private fun Color.distinctFrom(background: Color): Color {
    if (this != background) return this
    return runCatching {
        val hct = Hct.fromInt(this.toArgb())
        val palette = TonalPalette.fromHueAndChroma(hct.hue, SECONDARY_CHROMA)
        val shifted = (hct.tone + 12.0).coerceIn(1.0, 99.0)
        Color(palette.tone(shifted.toInt()))
    }.getOrNull() ?: this
}

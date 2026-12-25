package com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme

import androidx.annotation.StringRes
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 应用「主题色」预设（搬自 NevaX 的同名方案，与 [PaletteStyle] / [ThemeColorSpec] 正交）。
 *
 * 语义（对齐 NevaX，持久化用 ordinal）：
 * - [CouiBlue]：COUI 官方固定蓝主题族，不走莫奈。仅 COUI 主题下可见；
 *   M3E 主题下按用户要求**运行时降级为 [FollowSystem]**（不改配置、切回 COUI 自动恢复）。
 * - 具体莫奈色（[MonetBlue] / [Green] / ...）：以 [seedHex] 为种子走 Nevis 现有
 *   material-kolor 生成链（调色风格 / 色规范仍生效）；选中即强制开启莫奈。
 * - [FollowSystem]：走 Nevis 现有种子色来源（RomMonetBridge：ROM 取色器 / 壁纸 / 自定义），
 *   尊重「莫奈总开关」。这是 Nevis 默认值，保持既有观感。
 *
 * ## 与 NevaX 的差异
 * NevaX 的「跟随系统」依赖 COUI `platformDynamicColors`（需 A12）；Nevis 走
 * [com.Nevkythera.OnyxUIEnhance.Nevis.util.RomMonetBridge]，A11 上通过 ROM 移植取色器
 * 读系统 accent，故无需 minSdk 过滤，全部预设在任何版本都可选。
 */
enum class ThemeColorPreset(
    @StringRes val labelRes: Int,
    val isMonet: Boolean,
    val seedHex: Long?,
) {
    CouiBlue(R.string.theme_color_coui_blue, isMonet = false, seedHex = null),
    MonetBlue(R.string.theme_color_blue, isMonet = true, seedHex = 0xFF3482FFL),
    Green(R.string.theme_color_green, isMonet = true, seedHex = 0xFF36D167L),
    Purple(R.string.theme_color_purple, isMonet = true, seedHex = 0xFF7C4DFFL),
    Red(R.string.theme_color_red, isMonet = true, seedHex = 0xFFEB3B2FL),
    Orange(R.string.theme_color_orange, isMonet = true, seedHex = 0xFFFF5722L),
    Yellow(R.string.theme_color_yellow, isMonet = true, seedHex = 0xFFFFB21DL),
    Cyan(R.string.theme_color_cyan, isMonet = true, seedHex = 0xFF00BCD4L),
    FollowSystem(R.string.theme_color_follow_system, isMonet = true, seedHex = null),
    ;

    companion object {
        /** 默认预设：跟随系统（保持 Nevis 既有取色观感）。 */
        val DEFAULT: ThemeColorPreset = FollowSystem
        const val DEFAULT_INDEX: Int = 8

        /** 解析持久化下标，越界回退 [FollowSystem]。 */
        fun resolve(index: Int): ThemeColorPreset =
            entries.getOrNull(index) ?: FollowSystem
    }
}

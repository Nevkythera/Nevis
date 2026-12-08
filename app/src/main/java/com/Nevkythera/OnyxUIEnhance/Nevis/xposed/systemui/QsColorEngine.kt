package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot

internal object QsColorEngine {

    // 遮罩「染色目标」参数：色相取种子色 hue，chroma 控制“染得多浓”，
    // tone 取偏暗/偏亮避免压暗 QS。最终染色浓度由「染色浓度调节」滑块在 hook 侧控制。
    //
    // ★ 取值教训：曾用 chroma=14 + tone=8/94（近黑/近白），在极端 tone 处极低的
    //   chroma 根本感知不出来——肉眼看就是纯黑/纯白（“完全没有色调”）。
    //   改为「tone 适度偏暗/偏亮 + chroma 明显」，保证 100% 浓度时染色清晰可见。
    private const val SCRIM_DYE_CHROMA = 30.0
    private const val SCRIM_DYE_TONE_DARK = 16.0
    private const val SCRIM_DYE_TONE_LIGHT = 90.0

    // 与模块 UI 完全一致（`Theme.kt` → `ThemeExt.dynamicColorScheme`）：
    // 默认 PaletteStyle.TonalSpot + ThemeColorSpec.SPEC_2026，contrastLevel = 0.0。
    // 模块里「列表组」标题用的就是这套 scheme 的 `primary` 角色，QS 磁贴激活色直接
    // 复用它，观感与 App 自身统一，也彻底避开之前手定 (tone, chroma) 带来的过饱和/过黑。
    fun build(seed: Int, dark: Boolean): QsPalette {
        val hct = Hct.fromInt(seed)
        val scheme = SchemeTonalSpot(
            listOf(hct),
            dark,
            0.0,
            ColorSpec.SpecVersion.SPEC_2026,
            DynamicScheme.Platform.PHONE,
        )
        val mdc = MaterialDynamicColors()
        val primary = mdc.primary.getArgb(scheme)
        val onPrimary = mdc.onPrimary.getArgb(scheme)
        val onSurface = mdc.onSurface.getArgb(scheme)
        val surfaceContainer = mdc.surfaceContainer.getArgb(scheme)
        // 未激活磁贴 / 底部按钮背景：scheme 的中性容器色（浅色接近浅灰、深色接近深灰），
        // 与 QS 面板背景拉开层次，作为「色块」清晰可见，又不抢激活态的 primary 风头。
        val tileInactive = mdc.surfaceContainerHigh.getArgb(scheme)
        // M3E 亮度条（B2 样式）的「未激活轨道」：secondaryContainer。
        // 与 MDC `m3_comp_slider_inactive_track_color = ?attr/colorSecondaryContainer` 一致。
        // 激活轨道 / 手柄 / stop 指示点仍走 primary / onPrimary（见下方 QsPalette）。
        val trackM3e = mdc.secondaryContainer.getArgb(scheme)
        // M3E 开关（androidx.compose.material3.tokens.SwitchTokens）严格取色，全部出自
        // 同一 scheme：选中态 thumb 上的勾图标 onPrimaryContainer；未选中轨道
        // surfaceContainerHighest；未选中手柄 / 轨道描边 outline。
        val onPrimaryContainer = mdc.onPrimaryContainer.getArgb(scheme)
        val surfaceContainerHighest = mdc.surfaceContainerHighest.getArgb(scheme)
        val outline = mdc.outline.getArgb(scheme)
        // 遮罩「染色目标」：以种子色 hue 染出的近中性色（深色近黑 / 浅色近白，带轻微色相）。
        // 浓度 0% 退化为纯中性（黑/白），100% 完全呈现本色——浓度由「染色浓度调节」滑块控制，
        // 在 refreshScrim 里与纯中性做线性混合。不再固定用 surfaceContainerLowest（纯中性、不压暗，
        // 但也没法体现莫奈色调），改由浓度滑块决定染多少。
        val scrim = Hct.from(
            hct.hue,
            SCRIM_DYE_CHROMA,
            if (dark) SCRIM_DYE_TONE_DARK else SCRIM_DYE_TONE_LIGHT,
        ).toInt()
        return QsPalette(
            // 激活磁贴背景 / 图标圆 / 亮度条进度：统一走 primary
            tileActive = primary,
            iconActive = primary,
            brightnessProgress = primary,
            // 未激活磁贴 / 底部按钮背景：中性容器色
            tileInactive = tileInactive,
            // 亮度条底色：中性容器色（浅色接近白、深色接近黑）
            brightnessTrack = surfaceContainer,
            // M3E 亮度条（B2）未激活轨道：secondaryContainer
            brightnessTrackM3e = trackM3e,
            // 激活态文字：onPrimary（深色模式为暗色、浅色模式为亮色）
            labelActive = onPrimary,
            // 未激活态文字：onSurface（深色模式为亮色、浅色模式为暗色）
            labelInactive = onSurface,
            // 全屏遮罩：scheme 自带 scrim 角色（浅色为浅灰、深色为深灰）
            scrim = scrim,
            // M3E 开关（SwitchTokens）角色
            switchIconOn = onPrimaryContainer,
            switchTrackOff = surfaceContainerHighest,
            switchOutline = outline,
        )
    }

    data class QsPalette(
        val tileActive: Int,
        val iconActive: Int,
        val brightnessProgress: Int,
        val tileInactive: Int,
        val brightnessTrack: Int,
        val brightnessTrackM3e: Int,
        val labelActive: Int,
        val labelInactive: Int,
        val scrim: Int,
        /**
         * M3E 开关选中态 thumb 上的勾图标色：onPrimaryContainer。
         * v0.1.139 换回原生 Switch 后暂未使用，保留以备后续再启用自绘 M3E 开关。
         */
        val switchIconOn: Int,
        /** 开关未选中轨道色：surfaceContainerHighest（SwitchTokens.UnselectedTrackColor）。 */
        val switchTrackOff: Int,
        /** 开关未选中手柄色：outline（SwitchTokens.UnselectedHandleColor）。 */
        val switchOutline: Int,
    )
}

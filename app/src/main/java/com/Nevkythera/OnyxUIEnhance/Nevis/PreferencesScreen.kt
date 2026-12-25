package com.Nevkythera.OnyxUIEnhance.Nevis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.PaletteStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.ThemeColorPreset
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.ThemeColorSpec
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalThemeDepthSwitcher
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ChoiceWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import kotlin.math.roundToInt

/**
 * 「设定」页 —— 收纳**应用自身**的全部配置（与「功能」页那批 hook 作用域配置相对）。
 *
 * 从「关于」页整体迁入，并按「通用 / 显示 / 主题 / 调试」四个卡片组排版：
 *  - 通用：详细日志 / 应用语言
 *  - 显示：显示大小 / 紧凑布局 / 返回顶部 FAB
 *  - 主题：界面风格 / 主题模式 / 取色规范 / 调色风格 / 纯黑背景
 *  - 调试：开发人员选项
 * 另从主页顶栏与「设置」页迁入「界面风格（M3E/COUI）」切换（下拉菜单形态）。
 *
 * 这些都是本应用自身的显示偏好，改完立即生效、不重载任何 hook 作用域。
 * 供单 Activity Navigation3 的 [Route.Preferences] 复用（无独立兼容 Activity）。
 */
@Composable
fun PreferencesScreen(
    config: ConfigStore,
    highlightKey: String? = null,
    onBack: () -> Unit,
) {
    NevisScaffold(config = config) {
        PreferencesPage(config = config, highlightKey = highlightKey, onBack = onBack)
    }
}

@Composable
private fun PreferencesPage(
    config: ConfigStore,
    highlightKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // 主题切换景深过场宿主（CSE 同款）；无宿主时退化为直接执行。
    val depthSwitcher = LocalThemeDepthSwitcher.current
    var languageIndex by remember { mutableIntStateOf(LocaleManager.current(context)) }
    // 显示大小拖动草稿：只在松手时提交（避免拖动中每帧重排整棵 Compose 树）。
    var scaleDraft by remember { mutableFloatStateOf(config.displayScale.value) }

    val languageOptions = listOf(
        stringResource(R.string.option_follow_system),
        "简体中文",
        "English",
    )
    val themeOptions = listOf(
        stringResource(R.string.theme_follow_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark),
    )
    val paletteStyleOptions = PaletteStyle.entries.map { it.displayName }
    val colorSpecOptions = ThemeColorSpec.entries.map { it.displayName }
    // ★ COUI蓝预设仅 COUI 主题下可见：M3E 下隐藏该选项（ordinal 0）。
    //   保留 ordinal 映射，避免隐藏首项后下拉索引与 config 持久化的 ordinal 错位。
    val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI
    val visiblePresets = if (isCoui) {
        ThemeColorPreset.entries.toList()
    } else {
        ThemeColorPreset.entries.filter { it != ThemeColorPreset.CouiBlue }
    }
    val themeColorLabels = visiblePresets.map { stringResource(it.labelRes) }

    NevisPage(
        title = stringResource(R.string.entry_preferences),
        isBackAvailable = true,
        onBackClick = onBack,
        bottomSpacer = 0.dp,
    ) {
        // ── 通用 ──
        SplicedColumnGroup(
            title = stringResource(R.string.group_pref_general),
            highlightKey = highlightKey,
        ) {
            // ── 详细日志 ──
            entry(NevisConfig.KEY_VERBOSE_LOG) {
                SwitchWidget(
                    title = stringResource(R.string.verbose_log),
                    description = stringResource(R.string.verbose_log_desc),
                    checked = config.verboseLog.value,
                    onCheckedChange = config::setVerboseLog,
                    iconRes = R.drawable.log,
                )
            }
            // ── 应用语言 ──
            entry("language") {
                ChoiceWidget(
                    title = stringResource(R.string.setting_language),
                    selectedIndex = languageIndex,
                    options = languageOptions,
                    iconRes = R.drawable.language,
                    onSelect = { idx ->
                        if (idx != languageIndex) {
                            val applyChange = {
                                languageIndex = idx
                                LocaleManager.apply(context, idx) // 内部 recreate 全 App
                            }
                            if (depthSwitcher != null) {
                                depthSwitcher.switch(applyChange, recreateAfter = true)
                            } else {
                                applyChange()
                            }
                        }
                    },
                )
            }
        }

        // ── 显示 ──
        SplicedColumnGroup(
            title = stringResource(R.string.group_pref_display),
            highlightKey = highlightKey,
        ) {
            // ── 显示大小（不显示 desc）──
            entry(NevisConfig.KEY_DISPLAY_SCALE) {
                SliderWidget(
                    title = stringResource(R.string.setting_display_scale),
                    iconRes = R.drawable.search,
                    value = scaleDraft,
                    onValueChange = { scaleDraft = quantizeScale(it) },
                    onValueChangeFinished = { config.setDisplayScale(scaleDraft) },
                    valueRange = NevisConfig.DISPLAY_SCALE_MIN..NevisConfig.DISPLAY_SCALE_MAX,
                    valueText = "${(scaleDraft * 100).roundToInt()}%",
                )
            }
            // ── 紧凑布局（仅 M3E；COUI 恒标准档，隐藏该开关）──
            if (!isCoui) {
                entry(NevisConfig.KEY_COMPACT_LAYOUT) {
                    SwitchWidget(
                        title = stringResource(R.string.compact_layout),
                        checked = config.compactLayout.value,
                        onCheckedChange = config::setCompactLayout,
                        iconRes = R.drawable.dock_to_bottom_filled,
                    )
                }
            }
            // ── 返回顶部 FAB ──
            entry(NevisConfig.KEY_SHOW_BACK_TO_TOP_FAB) {
                SwitchWidget(
                    title = stringResource(R.string.show_back_to_top_fab),
                    checked = config.showBackToTopFab.value,
                    onCheckedChange = config::setShowBackToTopFab,
                    iconRes = R.drawable.arrow_forward_ios,
                )
            }
        }

        // ── 主题 ──
        SplicedColumnGroup(
            title = stringResource(R.string.group_pref_theme),
            highlightKey = highlightKey,
        ) {
            // ── 界面风格（从分段按钮改为真正的下拉菜单，不显示 desc）──
            entry(NevisConfig.KEY_UI_THEME) {
                ChoiceWidget(
                    title = stringResource(R.string.ui_theme),
                    iconRes = R.drawable.format_color_fill,
                    options = listOf(
                        stringResource(R.string.ui_theme_m3e),
                        stringResource(R.string.ui_theme_coui),
                    ),
                    selectedIndex = config.uiTheme.value,
                    onSelect = { idx ->
                        if (idx != config.uiTheme.value) {
                            val applyChange = {
                                config.setUiTheme(idx)
                                recreateAllForTheme()
                            }
                            if (depthSwitcher != null) {
                                depthSwitcher.switch(applyChange, recreateAfter = true)
                            } else {
                                applyChange()
                            }
                        }
                    },
                )
            }
            // ── 主题模式（深浅色）──
            entry(NevisConfig.KEY_THEME_MODE) {
                ChoiceWidget(
                    title = stringResource(R.string.setting_theme_mode),
                    selectedIndex = config.themeMode.value,
                    options = themeOptions,
                    iconRes = R.drawable.difference,
                    onSelect = { config.setThemeMode(it) },
                )
            }
            // ── 主题色（搬自 NevaX：COUI蓝 / 各莫奈色 / 跟随系统）──
            entry(NevisConfig.KEY_THEME_COLOR_PRESET) {
                // 持久化值是 ThemeColorPreset.ordinal；下拉显示的是过滤后的可见列表，
                // 需双向映射：当前 ordinal → 可见下标，选中可见下标 → ordinal。
                val currentOrdinal = config.themeColorPreset.value
                val currentPreset = ThemeColorPreset.resolve(currentOrdinal)
                // M3E 下 CouiBlue 运行时已降级为 FollowSystem（见 Theme.kt），
                // 下拉高亮也对齐到 FollowSystem，避免 CouiBlue 隐藏后错误高亮首项。
                val effectivePreset = if (!isCoui && currentPreset == ThemeColorPreset.CouiBlue) {
                    ThemeColorPreset.FollowSystem
                } else {
                    currentPreset
                }
                val selectedIndex = visiblePresets.indexOf(effectivePreset).coerceAtLeast(0)
                ChoiceWidget(
                    title = stringResource(R.string.theme_color),
                    selectedIndex = selectedIndex,
                    options = themeColorLabels,
                    iconRes = R.drawable.format_color_fill,
                    onSelect = { idx ->
                        val ordinal = visiblePresets[idx].ordinal
                        if (ordinal != currentOrdinal) {
                            val applyChange = { config.setThemeColorPreset(ordinal) }
                            // 主题色走共享状态即时同步、不 recreate → 原地往返过场。
                            if (depthSwitcher != null) {
                                depthSwitcher.switch(applyChange, recreateAfter = false)
                            } else {
                                applyChange()
                            }
                        }
                    },
                )
            }
            // ── 取色规范 ──
            entry(NevisConfig.KEY_COLOR_SPEC) {
                ChoiceWidget(
                    title = stringResource(R.string.setting_color_spec),
                    selectedIndex = config.colorSpec.value,
                    options = colorSpecOptions,
                    iconRes = R.drawable.check_circle,
                    onSelect = { config.setColorSpec(it) },
                )
            }
            // ── 调色风格 ──
            entry(NevisConfig.KEY_PALETTE_STYLE) {
                ChoiceWidget(
                    title = stringResource(R.string.setting_palette_style),
                    selectedIndex = config.paletteStyle.value,
                    options = paletteStyleOptions,
                    iconRes = R.drawable.blur_on,
                    onSelect = { config.setPaletteStyle(it) },
                )
            }
            // ── 纯黑背景（标题不带 AMOLED 提示）──
            entry(NevisConfig.KEY_FORCE_AMOLED) {
                SwitchWidget(
                    title = stringResource(R.string.setting_amoled),
                    description = stringResource(R.string.setting_amoled_desc),
                    checked = config.forceAmoled.value,
                    onCheckedChange = { config.setForceAmoled(it) },
                    iconRes = R.drawable.aod_tablet,
                )
            }
            // ── MD Ripple 按压动效（仅 COUI 主题显示；默认关=COUI 原生按压反馈）──
            entry(NevisConfig.KEY_COUI_MD_RIPPLE, visible = config.uiTheme.value == NevisConfig.UI_THEME_COUI) {
                SwitchWidget(
                    title = stringResource(R.string.coui_md_ripple),
                    description = stringResource(R.string.coui_md_ripple_desc),
                    checked = config.couiMdRipple.value,
                    onCheckedChange = config::setCouiMdRipple,
                    iconRes = R.drawable.animation,
                )
            }
        }

        // ── 调试 ──
        SplicedColumnGroup(
            title = stringResource(R.string.group_pref_debug),
            highlightKey = highlightKey,
        ) {
            // ── 开发人员选项（二级页入口）──
            entry("developer_options") {
                OptionWidget(
                    title = stringResource(R.string.entry_developer_options),
                    description = stringResource(R.string.entry_developer_options_desc),
                    iconRes = R.drawable.code,
                    onClick = { NevisNav.to(Route.DeveloperOptions) },
                )
            }
        }
    }
}

/** 显示大小滑条：量化到 1% 粒度。 */
private fun quantizeScale(v: Float): Float =
    ((v * 100f).roundToInt() / 100f).coerceIn(
        NevisConfig.DISPLAY_SCALE_MIN,
        NevisConfig.DISPLAY_SCALE_MAX
    )

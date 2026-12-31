package com.Nevkythera.OnyxUIEnhance.Nevis

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FixEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NoteText
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * OnyxUI 修复入口页。
 *
 * 集中承载系统界面内的全部修复开关，按「状态栏」「QS 面板」「其它」分组；
 * 每个开关独立控制对应 hook 门控（无总门控），默认关闭，经 pending 确认后生效。
 * 其中「其它」组的两项作用于 system_server，其余作用于 SystemUI。
 */
@Composable
fun OnyxUiFixesScreen(
    config: ConfigStore,
    highlightKey: String? = null,
    onBack: () -> Unit,
) {
    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SYSTEM_UI,
            titleRes = R.string.entry_onyxui_fixes,
            onBack = onBack,
            highlightKey = highlightKey,
            afterLeadingContent = {
                val groups = listOf(
                    Triple(
                        R.string.group_onyxui_status_bar,
                        "status_bar",
                        listOf(
                            FixEntry(
                                configKey = NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS,
                                labelRes = R.string.fix_fullscreen_collapse_bars,
                                descRes = R.string.fix_fullscreen_collapse_bars_desc,
                                checked = config.fixFullscreenCollapseBars.value,
                                onCheckedChange = config::setFixFullscreenCollapseBars,
                            ),
                            FixEntry(
                                configKey = NevisConfig.KEY_W527_STATUS_BAR_TAP_GUARD,
                                labelRes = R.string.w527_status_bar_tap_guard,
                                descRes = R.string.w527_status_bar_tap_guard_desc,
                                checked = config.w527StatusBarTapGuard.value,
                                onCheckedChange = config::setW527StatusBarTapGuard,
                            ),
                        ),
                    ),
                    Triple(
                        R.string.group_onyxui_qs_panel,
                        "qs_panel",
                        listOf(
                            FixEntry(
                                configKey = NevisConfig.KEY_FIX_QS_SWIPE_EXIT,
                                labelRes = R.string.fix_qs_swipe_exit,
                                descRes = R.string.fix_qs_swipe_exit_desc,
                                checked = config.fixQsSwipeExit.value,
                                onCheckedChange = config::setFixQsSwipeExit,
                            ),
                            FixEntry(
                                configKey = NevisConfig.KEY_W527_QS_BOUNCE,
                                labelRes = R.string.w527_qs_bounce,
                                descRes = R.string.w527_qs_bounce_desc,
                                checked = config.w527QsBounce.value,
                                onCheckedChange = config::setW527QsBounce,
                            ),
                            FixEntry(
                                configKey = NevisConfig.KEY_W527_QS_EDITOR,
                                labelRes = R.string.w527_qs_editor,
                                descRes = R.string.w527_qs_editor_desc,
                                checked = config.w527QsEditor.value,
                                onCheckedChange = config::setW527QsEditor,
                            ),
                        ),
                    ),
                    Triple(
                        R.string.group_onyxui_other,
                        "other",
                        listOf(
                            FixEntry(
                                configKey = NevisConfig.KEY_W527_COLOR_FADE,
                                labelRes = R.string.w527_color_fade,
                                descRes = R.string.w527_color_fade_desc,
                                checked = config.w527ColorFade.value,
                                onCheckedChange = config::setW527ColorFade,
                            ),
                            FixEntry(
                                configKey = NevisConfig.KEY_W527_RADIO_STATS,
                                labelRes = R.string.w527_radio_stats,
                                descRes = R.string.w527_radio_stats_desc,
                                checked = config.w527RadioStats.value,
                                onCheckedChange = config::setW527RadioStats,
                            ),
                        ),
                    ),
                )
                groups.forEach { (titleRes, groupTag, entries) ->
                    SplicedColumnGroup(
                        title = stringResource(titleRes),
                        highlightKey = highlightKey,
                    ) {
                        entries.forEach { item ->
                            entry(item.configKey ?: "${groupTag}_${item.labelRes}") {
                                SwitchWidget(
                                    title = stringResource(item.labelRes),
                                    description = item.descRes?.let { stringResource(it) },
                                    iconRes = item.iconRes,
                                    reserveIconSpace = false,
                                    checked = item.checked,
                                    onCheckedChange = item.onCheckedChange,
                                )
                            }
                        }
                    }
                }
                // 页面最底部：部分 hook 方法来源致谢小字。
                Spacer(Modifier.height(8.dp))
                NoteText(stringResource(R.string.onyxui_fixes_credit))
            },
        )
    }
}

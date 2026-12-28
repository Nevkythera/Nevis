package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FixEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchNavWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R


/** 控制中心页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun QuickSettingsScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    val nevisQsEnabled by config.nevisQsPanel
    val nevisQsDisabledHint = stringResource(R.string.nevis_qs_disabled_hint)
    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SYSTEM_UI,
            titleRes = R.string.entry_quick_settings,
            onBack = onBack,
            leadingCard = {
                SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                    entry(NevisConfig.KEY_MONET_QS_OPTIMIZE) {
                        SwitchNavWidget(
                            title = stringResource(R.string.monet_qs_optimize),
                            description = if (nevisQsEnabled) {
                                nevisQsDisabledHint
                            } else {
                                stringResource(R.string.monet_qs_optimize_desc)
                            },
                            checked = config.monetQsOptimize.value,
                            onCheckedChange = config::setMonetQsOptimize,
                            enabled = !nevisQsEnabled,
                            onClick = { com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.to(com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.MonetQs) },
                        )
                    }
                    entry(NevisConfig.KEY_QS_TILE_DETAIL_CARD) {
                        SwitchWidget(
                            title = stringResource(R.string.qs_tile_detail_card),
                            description = if (nevisQsEnabled) {
                                nevisQsDisabledHint
                            } else {
                                stringResource(R.string.qs_tile_detail_card_desc)
                            },
                            reserveIconSpace = false,
                            checked = config.qsTileDetailCard.value,
                            onCheckedChange = config::setQsTileDetailCard,
                            enabled = !nevisQsEnabled,
                        )
                    }
                    entry(NevisConfig.KEY_QS_APP_WINDOW_SINK) {
                        SwitchWidget(
                            title = stringResource(R.string.qs_app_window_sink),
                            description = stringResource(R.string.qs_app_window_sink_desc),
                            reserveIconSpace = false,
                            checked = config.qsAppWindowSink.value,
                            onCheckedChange = config::setQsAppWindowSink,
                        )
                    }
                    entry(
                        NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR,
                        visible = config.qsAppWindowSink.value,
                    ) {
                        SliderWidget(
                            title = stringResource(R.string.qs_app_window_sink_factor),
                            description = stringResource(R.string.qs_app_window_sink_factor_desc),
                            value = config.qsAppWindowSinkFactor.value.toFloat(),
                            valueRange = 50f..200f,
                            valueText = "${config.qsAppWindowSinkFactor.value}%",
                            onValueChange = { config.setQsAppWindowSinkFactor(it.toInt()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    entry(NevisConfig.KEY_STATUSBAR_CHARGING_INFO) {
                        SwitchWidget(
                            title = stringResource(R.string.statusbar_charging_info),
                            description = stringResource(R.string.statusbar_charging_info_desc),
                            reserveIconSpace = false,
                            checked = config.statusbarChargingInfo.value,
                            onCheckedChange = config::setStatusbarChargingInfo,
                        )
                    }
                }
            },
            leadingCardAsGroup = true,
            highlightKey = highlightKey,
            // 「Nevisss!」卡片组：置于「修复」卡片组上方，独立成组。
            afterLeadingContent = {
                SplicedColumnGroup(title = stringResource(R.string.group_nevisss), highlightKey = highlightKey) {
                    entry(NevisConfig.KEY_NEVIS_QS_PANEL) {
                        OptionWidget(
                            title = stringResource(R.string.nevis_qs_panel),
                            description = stringResource(R.string.nevis_qs_panel_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = {
                                com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.to(
                                    com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.NevisQsPanel,
                                )
                            },
                        )
                    }
                }
            },
            fixEntries = listOf(
                FixEntry(
                    configKey = NevisConfig.KEY_FIX_QS_SWIPE_EXIT,
                    labelRes = R.string.fix_qs_swipe_exit,
                    descRes = R.string.fix_qs_swipe_exit_desc,
                    checked = config.fixQsSwipeExit.value,
                    onCheckedChange = config::setFixQsSwipeExit,
                ),
                FixEntry(
                    configKey = NevisConfig.KEY_DISABLE_QS_BOUNCE,
                    labelRes = R.string.disable_qs_bounce,
                    descRes = R.string.disable_qs_bounce_desc,
                    checked = config.disableQsBounce.value,
                    onCheckedChange = config::setDisableQsBounce,
                ),
            )
        )
    }
}

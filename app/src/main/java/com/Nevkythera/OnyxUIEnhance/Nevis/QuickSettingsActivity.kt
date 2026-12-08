package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchNavWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 控制中心（Quick Settings）三级页：从「系统界面」二级页进入。
 *
 * 与其它作用域二级页同构：独立 Activity，自带大标题顶栏 + 重启作用域浮层，
 * 返回键 `finish()` 回到「系统界面」。配置改完需要重启 SystemUI 进程生效。
 */
class QuickSettingsActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        // 来自重启确认页「具体改动」清单的跳转：需要高光定位到对应卡片的配置键。
        val highlightKey = intent.getStringExtra(ChangeNav.EXTRA_HIGHLIGHT_KEY)

        setContent {
            NevisScaffold(config = config) {
                FeatureSubPage(
                    scope = ScopeTarget.SYSTEM_UI,
                    titleRes = R.string.entry_quick_settings,
                    onBack = { finish() },
                    // ★ 严格对齐原 0.2.47：四张卡片（莫奈取色 / QS 磁贴卡片 / 下拉下沉开关 /
                    // 下沉倍率滑块）全部放在【同一个】leadingCard 的 SplicedColumnGroup 内，
                    // 顺序与反编译证据 QuickSettingsActivity.java:142-145 完全一致。
                    // leadingCardAsGroup=true 让该组直接作为顶层组渲染，不再套外层 entry。
                    leadingCard = {
                        SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                            entry(NevisConfig.KEY_MONET_QS_OPTIMIZE) {
                                SwitchNavWidget(
                                    title = stringResource(R.string.monet_qs_optimize),
                                    description = stringResource(R.string.monet_qs_optimize_desc),
                                    checked = config.monetQsOptimize.value,
                                    onCheckedChange = config::setMonetQsOptimize,
                                    // build lambda 带 receiver（MutableList<StableEntry>），
                                    // 这里的 this 已不指向 Activity，必须显式限定。
                                    onClick = { MonetQsActivity.start(this@QuickSettingsActivity) },
                                )
                            }
                            entry(NevisConfig.KEY_QS_TILE_DETAIL_CARD) {
                                SwitchWidget(
                                    title = stringResource(R.string.qs_tile_detail_card),
                                    description = stringResource(R.string.qs_tile_detail_card_desc),
                                    // 无图标：文字顶左，与同页纯文字卡片视觉一致。
                                    reserveIconSpace = false,
                                    checked = config.qsTileDetailCard.value,
                                    onCheckedChange = config::setQsTileDetailCard,
                                )
                            }
                            // 0.2.47 新增：下拉时界面下沉开关。
                            entry(NevisConfig.KEY_QS_APP_WINDOW_SINK) {
                                SwitchWidget(
                                    title = stringResource(R.string.qs_app_window_sink),
                                    description = stringResource(R.string.qs_app_window_sink_desc),
                                    reserveIconSpace = false,
                                    checked = config.qsAppWindowSink.value,
                                    onCheckedChange = config::setQsAppWindowSink,
                                )
                            }
                            // ★ 原包 entry() 第三参数 visible = qsAppWindowSink 当前值：
                            // SplicedColumnGroup 内部用 item(animatedVisibility = entry.visible)，
                            // 因此开关关闭时滑块卡片会带动画收起，而非常驻显示。
                            // 倍率范围 50~200、默认 100，与原包 SliderWidget 一致。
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
                            // 充电信息：由旧「状态栏长按显示」迁移而来 —— 下拉通知中心时
                            // 在面板顶部显示电压/电流/功率（ROM 锁屏写法）。放在同一卡片组末尾。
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
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, QuickSettingsActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

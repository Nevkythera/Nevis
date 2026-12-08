package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.RestartMenu
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberRebootRunner
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

class MonetQsActivity : ComponentActivity() {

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
            val context = LocalContext.current
            var restartMenuVisible by remember { mutableStateOf(false) }
            val rebootRunner = rememberRebootRunner()

            NevisScaffold(config = config) {
                NevisPage(
                    title = stringResource(R.string.monet_qs_optimize),
                    isBackAvailable = true,
                    onBackClick = { finish() },
                    // ★ 顶栏最右侧重启菜单入口：点开后在浮层里选「热重载 / 重启作用域」。
                    isRestartAvailable = true,
                    restartEnabled = true,
                    onRestartClick = { restartMenuVisible = true },
                    // ★ 透传高光定位键：NevisPage 据此创建协调器，先滚动定位再触发卡片高光。
                    //   漏传会让本页所有卡片在新协调器逻辑下完全不闪（pendingKey 恒为 null）。
                    highlightKey = highlightKey,
                ) {
                    val opacity by config.qsScrimOpacity
                    val concentration by config.qsScrimConcentration
                    val m3e by config.monetM3eBrightness
                    CompositionLocalProvider(
                        LocalSegmentedItemShape provides RoundedCornerShape(16.dp)
                    ) {
                        SplicedColumnGroup(
                            title = stringResource(R.string.group_brightness_bar),
                            highlightKey = highlightKey,
                        ) {
                            entry(NevisConfig.KEY_MONET_M3E_BRIGHTNESS) {
                                SwitchWidget(
                                    title = stringResource(R.string.monet_m3e_brightness),
                                    description = stringResource(R.string.monet_m3e_brightness_desc),
                                    checked = m3e,
                                    onCheckedChange = { config.setMonetM3eBrightness(it) },
                                    reserveIconSpace = false,
                                )
                            }
                        }
                        SplicedColumnGroup(
                            title = stringResource(R.string.group_background_mask),
                            highlightKey = highlightKey,
                        ) {
                            entry(NevisConfig.KEY_QS_SCRIM_OPACITY) {
                                SliderWidget(
                                    title = stringResource(R.string.qs_scrim_opacity),
                                    description = stringResource(R.string.qs_scrim_opacity_desc),
                                    value = opacity.toFloat(),
                                    valueRange = 0f..100f,
                                    valueText = "$opacity%",
                                    onValueChange = { config.setQsScrimOpacity(it.toInt()) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            entry(NevisConfig.KEY_QS_SCRIM_CONCENTRATION) {
                                SliderWidget(
                                    title = stringResource(R.string.qs_scrim_concentration),
                                    description = stringResource(R.string.qs_scrim_concentration_desc),
                                    value = concentration.toFloat(),
                                    valueRange = 0f..100f,
                                    valueText = "$concentration%",
                                    onValueChange = { config.setQsScrimConcentration(it.toInt()) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                RestartMenu(
                    visible = restartMenuVisible,
                    onDismiss = { restartMenuVisible = false },
                    pendingCount = config.reactivePendingCount(),
                    onHotReload = {
                        PendingScopesActivity.start(context, hotReload = true)
                    },
                    onRestartScopes = {
                        PendingScopesActivity.start(context, hotReload = false)
                    },
                    onReboot = rebootRunner,
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, MonetQsActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

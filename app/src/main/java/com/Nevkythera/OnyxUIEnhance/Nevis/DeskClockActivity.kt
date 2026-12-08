package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 「闹钟」二级页（作用域 [ScopeTarget.DESKCLOCK] = `com.android.deskclock`）。
 *
 * 独立 Activity，配置改动经 su 杀闹钟进程后生效。
 */
class DeskClockActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        // 「具体改动」清单跳转过来时用于高光定位对应开关卡片。
        val highlightKey = intent.getStringExtra(
            com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav.EXTRA_HIGHLIGHT_KEY
        )

        setContent {
            NevisScaffold(config = config) {
                FeatureSubPage(
                    scope = ScopeTarget.DESKCLOCK,
                    titleRes = R.string.entry_deskclock,
                    onBack = { finish() },
                    highlightKey = highlightKey,
                    // ★ 严格对齐原 0.2.47：这张新增卡片是页面顶部的一个
                    // SplicedColumnGroup（leadingCard），不是「修复」列表里的 FixEntry。
                    // 反编译证据 DeskClockActivity.java:77 / 118。
                    leadingCardKey = NevisConfig.KEY_DESKCLOCK_COMPACT_UI,
                    leadingCard = {
                        SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                            entry(NevisConfig.KEY_DESKCLOCK_COMPACT_UI) {
                                SwitchWidget(
                                    title = stringResource(R.string.deskclock_compact_ui),
                                    description = stringResource(R.string.deskclock_compact_ui_desc),
                                    reserveIconSpace = false,
                                    checked = config.deskclockCompactUi.value,
                                    onCheckedChange = config::setDeskclockCompactUi,
                                )
                            }
                        }
                    },
                    leadingCardAsGroup = true,
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, DeskClockActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

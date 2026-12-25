package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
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


/** 设置页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun SettingsScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SETTINGS,
            titleRes = R.string.entry_settings,
            onBack = onBack,
            highlightKey = highlightKey,
            // ★ 严格对齐原 0.2.47：这两张新增卡片是页面顶部的一个
            // SplicedColumnGroup（leadingCard），不是「修复」列表里的 FixEntry。
            // 反编译证据 SettingsActivity.java:77 / 118-119。
            leadingCardKey = NevisConfig.KEY_APP_DETAIL_INFO,
            leadingCard = {
                SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                    // ★ 界面风格（M3E/COUI）已迁入「设定」页（Route.Preferences），设置页不再展示。
                    entry(NevisConfig.KEY_APP_DETAIL_INFO) {
                        SwitchWidget(
                            title = stringResource(R.string.app_detail_info),
                            description = stringResource(R.string.app_detail_info_desc),
                            reserveIconSpace = false,
                            checked = config.appDetailInfo.value,
                            onCheckedChange = config::setAppDetailInfo,
                        )
                    }
                    entry(NevisConfig.KEY_SHOW_NEVIS_SETTINGS_ENTRY) {
                        SwitchWidget(
                            title = stringResource(R.string.show_nevis_settings_entry),
                            description = stringResource(R.string.show_nevis_settings_entry_desc),
                            reserveIconSpace = false,
                            checked = config.showNevisSettingsEntry.value,
                            onCheckedChange = config::setShowNevisSettingsEntry,
                        )
                    }
                }
            },
            leadingCardAsGroup = true,
        )
    }
}

/** 切换主题后重建所有已登记 Activity，使新的主题入口立即生效。 */
fun recreateAllForTheme() {
    val main = Handler(Looper.getMainLooper())
    LocaleManager.ActivityTracker.activities().forEach { activity ->
        main.post {
            if (!activity.isFinishing && !activity.isDestroyed) {
                runCatching { activity.recreate() }
            }
        }
    }
}

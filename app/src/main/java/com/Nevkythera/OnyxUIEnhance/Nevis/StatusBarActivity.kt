package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FixEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R


/** 状态栏页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun StatusBarScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SYSTEM_UI,
            titleRes = R.string.entry_status_bar,
            onBack = onBack,
            highlightKey = highlightKey,
            featureEntries = listOf(
                FixEntry(
                    configKey = NevisConfig.KEY_STATUSBAR_BLACK_ON_LIGHT,
                    labelRes = R.string.statusbar_black_on_light,
                    descRes = R.string.statusbar_black_on_light_desc,
                    checked = config.statusbarBlackOnLight.value,
                    onCheckedChange = config::setStatusbarBlackOnLight,
                ),
                FixEntry(
                    configKey = NevisConfig.KEY_STATUSBAR_CENTER_ITEMS,
                    labelRes = R.string.statusbar_center_items,
                    descRes = R.string.statusbar_center_items_desc,
                    checked = config.statusbarCenterItems.value,
                    onCheckedChange = config::setStatusbarCenterItems,
                ),
            ),
            fixEntries = listOf(
                FixEntry(
                    configKey = NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS,
                    labelRes = R.string.fix_fullscreen_collapse_bars,
                    descRes = R.string.fix_fullscreen_collapse_bars_desc,
                    checked = config.fixFullscreenCollapseBars.value,
                    onCheckedChange = config::setFixFullscreenCollapseBars,
                ),
            ),
        )
    }
}

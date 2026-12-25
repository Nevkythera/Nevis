package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FixEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R


/** 系统界面页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun SystemUiScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    val nav = com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav
    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SYSTEM_UI,
            titleRes = R.string.feature_systemui,
            onBack = onBack,
            highlightKey = highlightKey,
            subEntries = listOf(
                FeatureSubEntry(R.string.entry_quick_settings) { nav.to(com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.QuickSettings) },
                FeatureSubEntry(R.string.entry_status_bar) { nav.to(com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.StatusBar) },
                FeatureSubEntry(R.string.entry_lock_screen) { nav.to(com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.LockScreen) },
                FeatureSubEntry(R.string.entry_animation) { nav.to(com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.Animation) },
            ),
            subEntryContentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
            miscEntries = listOf(
                FixEntry(
                    configKey = NevisConfig.KEY_FORCE_A14_BACK_INDICATOR,
                    labelRes = R.string.force_a14_back_indicator,
                    descRes = R.string.force_a14_back_indicator_desc,
                    checked = config.forceA14BackIndicator.value,
                    onCheckedChange = config::setForceA14BackIndicator,
                ),
                FixEntry(
                    configKey = NevisConfig.KEY_FORCE_A14_POWER_MENU,
                    labelRes = R.string.force_a14_power_menu,
                    descRes = R.string.force_a14_power_menu_desc,
                    checked = config.forceA14PowerMenu.value,
                    onCheckedChange = config::setForceA14PowerMenu,
                ),
                FixEntry(
                    configKey = NevisConfig.KEY_BRIGHTNESS_LINEAR,
                    labelRes = R.string.brightness_linear,
                    descRes = R.string.brightness_linear_desc,
                    checked = config.brightnessLinear.value,
                    onCheckedChange = config::setBrightnessLinear,
                ),
                FixEntry(
                    configKey = NevisConfig.KEY_DISABLE_FLAG_SECURE,
                    labelRes = R.string.disable_flag_secure,
                    descRes = R.string.disable_flag_secure_desc,
                    checked = config.disableFlagSecure.value,
                    onCheckedChange = config::setDisableFlagSecure,
                ),
            ),
        )
    }
}

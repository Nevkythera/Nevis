package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R


/** 系统框架页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun FrameworkScreen(
    config: ConfigStore,
    info: XposedRepo.FrameworkInfo?,
    highlightKey: String? = null,
    onBack: () -> Unit,
) {
    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SYSTEM_SERVER,
            titleRes = R.string.entry_framework,
            onBack = onBack,
            highlightKey = highlightKey,
            leadingCardAsGroup = true,
            leadingCard = {
                SplicedColumnGroup(
                    title = stringResource(R.string.group_framework_info),
                    highlightKey = highlightKey,
                ) {
                    entry("framework_name") {
                        OptionWidget(
                            title = stringResource(R.string.framework_name),
                            description = info?.name?.takeIf { it.isNotBlank() } ?: "LSPosed",
                            showArrow = false,
                            iconRes = R.drawable.architecture,
                            onClick = { },
                        )
                    }
                    entry("framework_version") {
                        OptionWidget(
                            title = stringResource(R.string.framework_version),
                            description = info?.version?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.unknown),
                            showArrow = false,
                            iconRes = R.drawable.architecture,
                            onClick = { },
                        )
                    }
                    entry("framework_api") {
                        OptionWidget(
                            title = stringResource(R.string.framework_api),
                            description = if (info != null && info.apiVersion > 0)
                                info.apiVersion.toString() else stringResource(R.string.unknown),
                            showArrow = false,
                            iconRes = R.drawable.architecture,
                            onClick = { },
                        )
                    }
                }
            },
        )
    }
}

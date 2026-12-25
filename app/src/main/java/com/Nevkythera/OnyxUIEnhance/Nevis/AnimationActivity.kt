package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager


/** 动画入口页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun AnimationScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    val nav = NevisNav

    NevisScaffold(config = config) {
        FeatureSubPage(
            scope = ScopeTarget.SYSTEM_SERVER,
            titleRes = R.string.entry_animation,
            onBack = onBack,
            highlightKey = highlightKey,
            // 下拉 / 收起动画卡片已移入「HyperOS样式QS面板」页；其余五个功能入口：
            // 各页总门控开关已挪到对应三级页「动画预览」下方的高亮开关。
            leadingCard = {
                SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                    // 1. 跨Activity过渡动画 —— 已实现，进入全维度参数调节页。
                    entry(NevisConfig.KEY_CUSTOM_ACTIVITY_TRANSITION) {
                        OptionWidget(
                            title = stringResource(R.string.custom_activity_transition),
                            description = stringResource(R.string.custom_activity_transition_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.ActivityTransitionAnim) },
                        )
                    }
                    // 1b. 跨Task过渡动画 —— 骨架，进入全维度参数调节页。
                    entry(NevisConfig.KEY_CUSTOM_TASK_TRANSITION) {
                        OptionWidget(
                            title = stringResource(R.string.custom_task_transition),
                            description = stringResource(R.string.custom_task_transition_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.TaskTransitionAnim) },
                        )
                    }
                    // 2. 旋转动画 —— 已实现，进入独立全维度调节页。
                    entry(NevisConfig.KEY_CUSTOM_ROTATION_ANIM) {
                        OptionWidget(
                            title = stringResource(R.string.entry_rotation_anim),
                            description = stringResource(R.string.entry_rotation_anim_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.RotationAnim) },
                        )
                    }
                    // 3. 息屏解锁进入应用界面动画。
                    entry("entry_aod_unlock_anim") {
                        OptionWidget(
                            title = stringResource(R.string.entry_aod_unlock_anim),
                            description = stringResource(R.string.entry_aod_unlock_anim_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.ScreenOffUnlockAnim) },
                        )
                    }
                    // 4. 亮屏解锁进入应用界面动画。
                    entry("entry_screen_on_unlock_anim") {
                        OptionWidget(
                            title = stringResource(R.string.entry_screen_on_unlock_anim),
                            description = stringResource(R.string.entry_screen_on_unlock_anim_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.ScreenOnUnlockAnim) },
                        )
                    }
                }
            },
            leadingCardAsGroup = true,
        )
    }
}

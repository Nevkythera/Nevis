package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.RestartMenu
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SegmentedChoiceWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberRebootRunner
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R


/** 锁屏页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun LockScreenScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    NevisScaffold(config = config) {
        LockScreenPage(config = config, highlightKey = highlightKey, onBack = onBack)
    }
}

@Composable
private fun LockScreenPage(
    config: ConfigStore,
    highlightKey: String? = null,
    onBack: () -> Unit,
) {
    var restartMenuVisible by remember { mutableStateOf(false) }
    val rebootRunner = rememberRebootRunner()
    val context = LocalContext.current
    val pageConfig = remember(context) {
        ConfigStore(XposedRepo.getInstance(context))
    }

    val doubleTap by config.lockDoubleTapClockSleep
    val pixelClock by config.pixelClock
    val pixelClockStyle by config.pixelClockStyle
    // 时钟淡出动画：开关 + 倍率（0~100 = 0x~1x，无「跟随系统」档）。
    val pixelClockFadeOut by config.pixelClockFadeOut
    val pixelClockFadeOutScale by config.pixelClockFadeOutScale
    // 0.2.47 新增：隐藏 PIN 密码盘下方的「紧急呼叫」按钮容器。
    val hideEmergencyCallButton by config.hideEmergencyCallButton
    val scrimOpacity by config.lockscreenScrimOpacity
    val opacityEnabled by config.unlockBgOpacityEnabled
    val opacity by config.unlockBgOpacity
    val blur by config.unlockBgBlur
    val blurRadius by config.unlockBgBlurRadius
    val bgMonetConcentration by config.unlockBgMonetConcentration

    NevisPage(
        title = stringResource(R.string.feature_lockscreen),
        // 二级菜单无悬浮底栏：不给额外底部留白，返回顶部 FAB 贴底显示（避免位置偏上）。
        bottomSpacer = 0.dp,
        isBackAvailable = true,
        onBackClick = onBack,
        isRestartAvailable = true,
        restartEnabled = true,
        onRestartClick = { restartMenuVisible = true },
        // ★ 透传高光定位键：本页卡片多、常需滚动，漏传会让定位与高光全部失效。
        highlightKey = highlightKey,
    ) {
        SplicedColumnGroup(
            title = stringResource(R.string.group_lockscreen),
            highlightKey = highlightKey,
        ) {
            entry("lock_double_tap_clock_sleep") {
                SwitchWidget(
                    title = stringResource(R.string.lock_double_tap_clock_sleep),
                    description = stringResource(R.string.lock_double_tap_clock_sleep_desc),
                    checked = doubleTap,
                    onCheckedChange = { config.setLockDoubleTapClockSleep(it) },
                    reserveIconSpace = false,
                )
            }
            // ★ 新卡片三处注册：Pixel 风格锁屏时钟入口，与双击时钟同属「时钟」组。
            entry(NevisConfig.KEY_PIXEL_CLOCK) {
                SwitchWidget(
                    title = stringResource(R.string.pixel_clock),
                    description = stringResource(R.string.pixel_clock_desc),
                    checked = pixelClock,
                    onCheckedChange = { config.setPixelClock(it) },
                    reserveIconSpace = false,
                )
            }
            // ★ 新卡片三处注册：两版视觉风格分段选择（仅时钟开关开启时显示）。
            entry(NevisConfig.KEY_PIXEL_CLOCK_STYLE, visible = pixelClock) {
                SegmentedChoiceWidget(
                    title = stringResource(R.string.pixel_clock_style),
                    description = stringResource(R.string.pixel_clock_style_desc),
                    options = listOf(
                        stringResource(R.string.pixel_clock_style_simple),
                        stringResource(R.string.pixel_clock_style_overlap),
                    ),
                    selectedIndex = pixelClockStyle,
                    onSelect = { config.setPixelClockStyle(it) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // ★ 时钟淡出动画：默认关闭，开启后展开倍率滑块（0x~1x，无「跟随系统」档）。
            entry(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT, visible = pixelClock) {
                SwitchWidget(
                    title = stringResource(R.string.pixel_clock_fade_out),
                    description = stringResource(R.string.pixel_clock_fade_out_desc),
                    checked = pixelClockFadeOut,
                    onCheckedChange = { config.setPixelClockFadeOut(it) },
                    reserveIconSpace = false,
                )
            }
            entry(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT_SCALE, visible = pixelClock && pixelClockFadeOut) {
                SliderWidget(
                    title = stringResource(R.string.pixel_clock_fade_out_scale),
                    description = stringResource(R.string.pixel_clock_fade_out_scale_desc),
                    value = pixelClockFadeOutScale.toFloat(),
                    valueRange = 0f..100f,
                    valueText = String.format(java.util.Locale.US, "%.2fx", pixelClockFadeOutScale / 100f),
                    onValueChange = { config.setPixelClockFadeOutScale(it.toInt()) },
                )
            }
            // ★ 原 0.2.47 的「隐藏紧急呼叫按钮」不在本组，见下方 group_unlock 首项。
            entry("lockscreen_scrim_opacity") {
                SliderWidget(
                    title = stringResource(R.string.lockscreen_scrim_opacity),
                    description = stringResource(R.string.lockscreen_scrim_opacity_desc),
                    value = scrimOpacity.toFloat(),
                    valueRange = -1f..100f,
                    // 最左（-1）= 跟随系统；其余为绝对不透明度（0~100%）。
                    valueText = if (scrimOpacity < 0) stringResource(R.string.follow_system)
                                else "$scrimOpacity%",
                    onValueChange = { config.setLockscreenScrimOpacity(it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        SplicedColumnGroup(
            title = stringResource(R.string.group_unlock),
            highlightKey = highlightKey,
        ) {
            // ★ 原 0.2.47：新增的「隐藏紧急呼叫按钮」是本组【首项】，
            // 位于「解锁背景不透明度」开关之前（LockScreenActivityKt.java:184）。
            entry(NevisConfig.KEY_HIDE_EMERGENCY_CALL_BUTTON) {
                SwitchWidget(
                    title = stringResource(R.string.hide_emergency_call_button),
                    description = stringResource(R.string.hide_emergency_call_button_desc),
                    checked = hideEmergencyCallButton,
                    onCheckedChange = { config.setHideEmergencyCallButton(it) },
                    reserveIconSpace = false,
                )
            }
            entry("unlock_bg_opacity_enabled") {
                SwitchWidget(
                    title = stringResource(R.string.unlock_bg_opacity_enabled),
                    checked = opacityEnabled,
                    onCheckedChange = { config.setUnlockBgOpacityEnabled(it) },
                    reserveIconSpace = false,
                )
            }
            entry("unlock_bg_opacity", visible = opacityEnabled) {
                SliderWidget(
                    title = stringResource(R.string.unlock_bg_opacity),
                    value = opacity.toFloat(),
                    valueRange = 0f..100f,
                    valueText = "$opacity%",
                    onValueChange = { config.setUnlockBgOpacity(it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry("unlock_bg_monet_concentration", visible = opacityEnabled) {
                SliderWidget(
                    title = stringResource(R.string.unlock_bg_monet_concentration),
                    value = bgMonetConcentration.toFloat(),
                    valueRange = 0f..100f,
                    valueText = "$bgMonetConcentration%",
                    onValueChange = { config.setUnlockBgMonetConcentration(it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry("unlock_bg_blur", visible = opacityEnabled) {
                SwitchWidget(
                    title = stringResource(R.string.unlock_bg_blur),
                    checked = blur,
                    onCheckedChange = { config.setUnlockBgBlur(it) },
                    reserveIconSpace = false,
                )
            }
            entry("unlock_bg_blur_radius", visible = opacityEnabled && blur) {
                SliderWidget(
                    title = stringResource(R.string.unlock_bg_blur_radius),
                    value = blurRadius.toFloat(),
                    valueRange = 0f..150f,
                    valueText = "$blurRadius px",
                    onValueChange = { config.setUnlockBgBlurRadius(it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    RestartMenu(
        visible = restartMenuVisible,
        onDismiss = { restartMenuVisible = false },
        pendingCount = pageConfig.reactivePendingCount(),
        onHotReload = { com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.startPendingScopes(context, hotReload = true) },
        onRestartScopes = { com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.startPendingScopes(context, hotReload = false) },
        onReboot = rebootRunner,
    )
}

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
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.BarMetrics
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

/**
 * 锁屏界面（Lock Screen）三级页：从「系统界面」二级页进入。
 *
 * 与其它作用域二级页同构：独立 Activity，自带大标题顶栏 + 重启作用域浮层，
 * 返回键 `finish()` 回到「系统界面」。配置改完需要重启 SystemUI 进程生效。
 *
 * 页面内容：
 *  - 双击时钟息屏：默认关，带注释。
 *  - 解锁界面背景不透明度：默认关；开启后下方出现「不透明度」拖拽条（默认 100%），
 *    并解锁「模糊壁纸」开关。
 *  - 模糊壁纸：受「解锁界面背景不透明度」门控；开启后下方出现「模糊半径」拖拽条，
 *    使用系统自带的跨窗口模糊渲染解锁界面后的壁纸（参考锁屏 QS 面板背景模糊层）。
 */
class LockScreenActivity : ComponentActivity() {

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
                LockScreenPage(
                    config = config,
                    highlightKey = highlightKey,
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, LockScreenActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

@Composable
private fun LockScreenPage(
    config: ConfigStore,
    highlightKey: String? = null,
    onBack: () -> Unit,
) {
    val bottomBarHeight = BarMetrics.bottomBarHeight
    var restartMenuVisible by remember { mutableStateOf(false) }
    val rebootRunner = rememberRebootRunner()
    val context = LocalContext.current
    val pageConfig = remember(context) {
        ConfigStore(XposedRepo.getInstance(context))
    }

    val doubleTap by config.lockDoubleTapClockSleep
    val pixelClock by config.pixelClock
    val pixelClockStyle by config.pixelClockStyle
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
        bottomSpacer = bottomBarHeight,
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
        onHotReload = { PendingScopesActivity.start(context, hotReload = true) },
        onRestartScopes = { PendingScopesActivity.start(context, hotReload = false) },
        onReboot = rebootRunner,
    )
}

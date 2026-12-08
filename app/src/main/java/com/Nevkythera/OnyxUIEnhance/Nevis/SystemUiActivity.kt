package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FixEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.LockScreenActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 「系统界面」二级页（作用域 [ScopeTarget.SYSTEM_UI] = `com.android.systemui`）。
 *
 * 与 CSE 的 `SystemUIActivity` 同构：独立 Activity，自带大标题顶栏 + 重启作用域浮层，
 * 返回键 `finish()` 回到主界面。配置改动经 su 杀 SystemUI 进程后生效。
 */
class SystemUiActivity : ComponentActivity() {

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
                    titleRes = R.string.feature_systemui,
                    onBack = { finish() },
                    highlightKey = highlightKey,
                    subEntries = listOf(
                        FeatureSubEntry(R.string.entry_quick_settings) {
                            QuickSettingsActivity.start(this)
                        },
                        FeatureSubEntry(R.string.entry_status_bar) {
                            StatusBarActivity.start(this)
                        },
                        FeatureSubEntry(R.string.entry_lock_screen) {
                            LockScreenActivity.start(this)
                        },
                        // ★ v287：锁屏下方新增「动画」入口（与前三个卡片同组、同格式），
                        //   进入 AnimationActivity，收纳系统级动画（首期：类 MIUI 跨 Activity 动画）。
                        FeatureSubEntry(R.string.entry_animation) {
                            AnimationActivity.start(this)
                        },
                    ),
                    // 加大每张卡片**内部**的上下内边距（文字相对卡片上下边缘），
                    // 而不是卡片之间的间距。
                    subEntryContentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    // 「杂项」列表组：放在列表最底部，含两个强制启用开关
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
                        // 亮度条线性调节：把 QS 亮度条的 gamma 非线性映射改成线性映射。
                        // 已登记进 SCOPE_TAGS / CONFIG_LABELS，改动走重启菜单统一应用。
                        FixEntry(
                            configKey = NevisConfig.KEY_BRIGHTNESS_LINEAR,
                            labelRes = R.string.brightness_linear,
                            descRes = R.string.brightness_linear_desc,
                            checked = config.brightnessLinear.value,
                            onCheckedChange = config::setBrightnessLinear,
                        ),
                        // 禁用 FLAG_SECURE：照搬 LSPosed/DisableFlagSecure 的 hook 实现，默认关闭。
                        // 不登记 SCOPE_TAGS，拨动后立即写远程偏好，hook 侧实时门控生效。
                        FixEntry(
                            configKey = NevisConfig.KEY_DISABLE_FLAG_SECURE,
                            labelRes = R.string.disable_flag_secure,
                            descRes = R.string.disable_flag_secure_desc,
                            checked = config.disableFlagSecure.value,
                            onCheckedChange = config::setDisableFlagSecure,
                        ),
                        // ★ v287：类 MIUI 跨 Activity 动画已迁移到「动画」三级页（AnimationActivity），
                        //   杂项组不再显示，避免两处重复。该开关 hook 仍在 system_server，不变。
                    ),
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, SystemUiActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

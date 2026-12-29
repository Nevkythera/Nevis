package com.Nevkythera.OnyxUIEnhance.Nevis.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.Nevkythera.OnyxUIEnhance.Nevis.ActivityTransitionAnimScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.AnimationScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.DeskClockScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.DeveloperOptionsScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.EasterEggRouteScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.FrameworkScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.PendingScopesRouteScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.PreferencesScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.executePendingScopes
import com.Nevkythera.OnyxUIEnhance.Nevis.LockScreenScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.LauncherAnimScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.LauncherScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.MonetQsScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.QuickSettingsScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.RotationAnimScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.ScreenOffUnlockAnimScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.ScreenOnUnlockAnimScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.SettingsScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.StatusBarScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.SystemUiScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.SwipeKillAppListScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.TaskTransitionAnimScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.OnyxUiFixesScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.MainScreen
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.ToastTestPlayer

/**
 * Navigation3 的 route → 页面内容分发中心。
 *
 * 纯单 Activity 架构：每个 [Route] 对应一个可组合页面（从原 Activity 的 setContent 提取的
 * top-level XxxScreen）。首页直接是 [MainScreen]；其余 20 个二级页已全部接入，
 * 原独立 Activity 类与 Manifest 声明均已移除，所有跳转统一走 Navigation3 backStack。
 *
 * @param route 当前导航目的地
 * @param highlightKey 要定位并高光的配置键（原 EXTRA_HIGHLIGHT_KEY）
 */
@Composable
fun NevisRouteContent(route: Route, highlightKey: String?) {
    when (route) {
        Route.Home -> MainScreen()
        Route.QuickSettings -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            QuickSettingsScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.MonetQs -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            MonetQsScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.NevisQsPanel -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            QSStyleScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.StatusBar -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            StatusBarScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.LockScreen -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            LockScreenScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.Animation -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            AnimationScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.SystemUi -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            SystemUiScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.Launcher -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            LauncherScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.Framework -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            val info = XposedRepo.getInstance(context).frameworkInfo()
            FrameworkScreen(config = config, info = info, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.DeskClock -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            DeskClockScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.Settings -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            SettingsScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.Preferences -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            PreferencesScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.DeveloperOptions -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            val versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
            // 退出「开发人员选项」时终止 toast 测试播放（替代原 Activity.onDestroy）。
            // stop() 不清除已显示的 toast —— 它们按各自时长自然消失。
            DisposableEffect(Unit) {
                onDispose { ToastTestPlayer.stop() }
            }
            DeveloperOptionsScreen(config = config, versionLabel = versionLabel, onBack = { NevisNav.back() })
        }
        Route.LauncherAnim -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            LauncherAnimScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.LauncherAppList -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            SwipeKillAppListScreen(config = config, onBack = { NevisNav.back() })
        }
        Route.RotationAnim -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            RotationAnimScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.ActivityTransitionAnim -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            ActivityTransitionAnimScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.TaskTransitionAnim -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            TaskTransitionAnimScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.ScreenOnUnlockAnim -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            ScreenOnUnlockAnimScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.ScreenOffUnlockAnim -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            ScreenOffUnlockAnimScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
        Route.EasterEgg -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            // 替代原 EasterEggActivity.attachBaseContext 中的语言判定：非中文语言时，
            // 主列表页弹一次「其他语言不可用」提示。中文（简/繁）不弹。
            // 彩蛋正文取自 assets 硬编码中文，仍强制中文，不受全局语言影响。
            val needsNotice = runCatching { com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager.resolveTag(context) }
                .getOrDefault("")
                .let { tag -> tag.isNotBlank() && !tag.startsWith("zh", ignoreCase = true) }
            EasterEggRouteScreen(
                config = config,
                initialNeedsNotice = needsNotice,
                onBack = { NevisNav.back() },
            )
        }
        Route.PendingScopes -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            val hot = NevisNav.pendingScopesHot
            PendingScopesRouteScreen(
                config = config,
                hotMode = hot,
                onBack = { NevisNav.back() },
                onConfirmed = { executePendingScopes(context, config, hot, onDone = { NevisNav.back() }) },
            )
        }
        Route.OnyxUiFixes -> {
            val context = LocalContext.current
            val config = ConfigStore(XposedRepo.getInstance(context))
            OnyxUiFixesScreen(config = config, highlightKey = highlightKey, onBack = { NevisNav.back() })
        }
    }
}

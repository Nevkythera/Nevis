package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplayTransitionEffects
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisRouteContent
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.GlobalNoticeOverlay
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.ThemeSwitchDepthHost
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.transition.RootNavDisplay
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager

/**
 * Nevis 单 Activity 宿主（Navigation3）。
 *
 * 22 个原独立 Activity 的页面内容已全部迁移到本 Activity 的 Navigation3 backStack，
 * 使页面转场拥有统一的 Compose 树与窗口。一般页面转场使用 RootNavDisplay（物理
 * offset + spring 的整页平移），对齐 NevaX/CSE，且对 M3E 与 COUI 双主题统一生效。
 * 21 个 route 全部接入；C17 共享元素飞入动画（SharedElementController）尚未接通。
 */
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!callbacksRegistered) {
            callbacksRegistered = true
            application.registerActivityLifecycleCallbacks(ActivityCallbacks)
        }
        LocaleManager.ActivityTracker.register(this)

        enableEdgeToEdge()
        setContent {
            // 主题由各页面内容自己的 NevisTheme 提供（MainScreen 内 / NevisScaffold 内），
            // 此处不再套 NevisTheme，避免 COUI 下 COUITheme 双重嵌套。
            // ★ 主题切换景深过场宿主（CSE 同款）：切换语言 / 主题色 / 应用UI 时整页缩小+模糊+压暗，
            //   位于主题层之外、只做绘制层变换，不影响测量与点击命中。
            ThemeSwitchDepthHost {
            run {
                val backStack = rememberNavBackStack(Route.Home)
                val provider = remember {
                    entryProvider<NavKey> {
                        entry<Route.Home> { NevisRouteContent(Route.Home, NevisNav.pendingHighlightKey) }
                        entry<Route.QuickSettings> { NevisRouteContent(Route.QuickSettings, NevisNav.pendingHighlightKey) }
                        entry<Route.MonetQs> { NevisRouteContent(Route.MonetQs, NevisNav.pendingHighlightKey) }
                        entry<Route.NevisQsPanel> { NevisRouteContent(Route.NevisQsPanel, NevisNav.pendingHighlightKey) }
                        entry<Route.SystemUi> { NevisRouteContent(Route.SystemUi, NevisNav.pendingHighlightKey) }
                        entry<Route.StatusBar> { NevisRouteContent(Route.StatusBar, NevisNav.pendingHighlightKey) }
                        entry<Route.LockScreen> { NevisRouteContent(Route.LockScreen, NevisNav.pendingHighlightKey) }
                        entry<Route.Launcher> { NevisRouteContent(Route.Launcher, NevisNav.pendingHighlightKey) }
                        entry<Route.LauncherAnim> { NevisRouteContent(Route.LauncherAnim, NevisNav.pendingHighlightKey) }
                        entry<Route.LauncherAppList> { NevisRouteContent(Route.LauncherAppList, NevisNav.pendingHighlightKey) }
                        entry<Route.DeskClock> { NevisRouteContent(Route.DeskClock, NevisNav.pendingHighlightKey) }
                        entry<Route.Settings> { NevisRouteContent(Route.Settings, NevisNav.pendingHighlightKey) }
                        entry<Route.Preferences> { NevisRouteContent(Route.Preferences, NevisNav.pendingHighlightKey) }
                        entry<Route.Framework> { NevisRouteContent(Route.Framework, NevisNav.pendingHighlightKey) }
                        entry<Route.ActivityTransitionAnim> { NevisRouteContent(Route.ActivityTransitionAnim, NevisNav.pendingHighlightKey) }
                        entry<Route.TaskTransitionAnim> { NevisRouteContent(Route.TaskTransitionAnim, NevisNav.pendingHighlightKey) }
                        entry<Route.RotationAnim> { NevisRouteContent(Route.RotationAnim, NevisNav.pendingHighlightKey) }
                        entry<Route.ScreenOnUnlockAnim> { NevisRouteContent(Route.ScreenOnUnlockAnim, NevisNav.pendingHighlightKey) }
                        entry<Route.ScreenOffUnlockAnim> { NevisRouteContent(Route.ScreenOffUnlockAnim, NevisNav.pendingHighlightKey) }
                        entry<Route.Animation> { NevisRouteContent(Route.Animation, NevisNav.pendingHighlightKey) }
                        entry<Route.DeveloperOptions> { NevisRouteContent(Route.DeveloperOptions, NevisNav.pendingHighlightKey) }
                        entry<Route.EasterEgg> { NevisRouteContent(Route.EasterEgg, NevisNav.pendingHighlightKey) }
                        entry<Route.PendingScopes> { NevisRouteContent(Route.PendingScopes, NevisNav.pendingHighlightKey) }
                        entry<Route.OnyxUiFixes> { NevisRouteContent(Route.OnyxUiFixes, NevisNav.pendingHighlightKey) }
                    }
                }
                // 把 NevisNav 桥接到真实 backStack。
                val onBack: () -> Unit = {
                    if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                }
                DisposableEffect(backStack) {
                    NevisNav.bind(
                        // ★ 去重入栈：目标 route 已在栈中时弹出其上所有页（复用已有 layer，
                        //   zIndex 最高在前方），而非重复 add 造成同 key 两份 →
                        //   RootNavDisplay 的 stackKeys.indexOf 取到栈底位置 → 新页落到后方。
                        onTo = { route -> NevisNav.pushUnique(backStack, route) },
                        onBack = onBack,
                    )
                    onDispose { NevisNav.unbind() }
                }
                // 一般页面转场：对齐 NevaX/CSE 的 RootNavDisplay —— 以物理 offset + spring
                // 承载整页跟手平移、覆盖页下沉与圆角裁剪，替代裸 NavDisplay 的淡入淡出。
                // 该宿主位于主题层之外，M3E 与 COUI 双主题统一生效。
                val entries = rememberDecoratedNavEntries(
                    backStack = backStack,
                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                    entryProvider = provider,
                )
                val transitionEffects = remember {
                    NavDisplayTransitionEffects(
                        enableCornerClip = true,
                        dimAmount = 0.5f,
                        blockInputDuringTransition = true,
                        popDirectionFollowsSwipeEdge = false,
                    )
                }
                RootNavDisplay(
                    entries = entries,
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    animate = true,
                    handleBack = true,
                    keepCoveredAlive = false,
                    // ★ 切换延迟优化：转场结束后保留被覆盖页的组合（不 dispose），返回时无需
                    //   整页重建 → 不再重跑 MainScreen 的 delay(500) 框架探测 / root su 探测等
                    //   一次性 LaunchedEffect。仅保活组合，不动下沉视差 / dim / input 拦截。
                    retainCoveredLayers = true,
                    // 一般页面转场不开 C17 workspace sink（下沉模糊属共享元素语言），
                    // 保留纯整页平移，避免普通设置页跳转出现多余的模糊下沉。
                    enableWorkspaceSink = false,
                    transitionEffects = transitionEffects,
                    onBack = onBack,
                )
                // 全局通知 overlay（两种主题统一走 M3E toast）：顶层单份，跨界面持续显示，
                // 位于页面栈之上、主题层之外，取色走 NoticeThemeRuntime 进程级镜像。
                GlobalNoticeOverlay()
            }
            } // ThemeSwitchDepthHost
        }
    }

    override fun onDestroy() {
        LocaleManager.ActivityTracker.unregister(this)
        super.onDestroy()
    }

    private companion object {
        var callbacksRegistered = false

        val ActivityCallbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                LocaleManager.ActivityTracker.register(activity)
            }

            override fun onActivityDestroyed(activity: Activity) {
                LocaleManager.ActivityTracker.unregister(activity)
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        }
    }
}

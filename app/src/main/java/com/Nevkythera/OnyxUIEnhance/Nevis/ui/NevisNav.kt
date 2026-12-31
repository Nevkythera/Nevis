package com.Nevkythera.OnyxUIEnhance.Nevis.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 单 Activity 导航桥。
 *
 * Nevis 从 22 个独立 Activity 迁移到单 Activity + Navigation3 后，各页面不再用
 * `startActivity` 互相跳转，而是调用 [to]/[back] 驱动 [MainActivity] 的 NavDisplay backStack。
 * 这里用一个全局单例承载 backStack 与回调，使旧页面代码能用最小改动接入（无需逐级透传 lambda）。
 *
 * [backStack] 首项恒为 [Route.Home]。
 */
object NevisNav {
    val backStack = mutableStateListOf<Route>(Route.Home)

    /** 当前要定位并高光的配置键（原 EXTRA_HIGHLIGHT_KEY）。 */
    var pendingHighlightKey: String? = null

    /**
     * PendingScopes 页的模式：true=热重载，false=重启作用域（原 EXTRA_MODE）。
     * ★ 必须是 Compose State：Route.PendingScopes 是无参单例，重复进入时 NavEntry
     *   会复用旧组合；若用普通 var，点「重启作用域」后不会触发重组，仍显示热重载界面。
     */
    var pendingScopesHot by mutableStateOf(true)

    /** 由 MainActivity 注入的真实导航实现（走共享元素转场）；未注入时退化为直接栈操作。 */
    private var driver: ((Route) -> Unit)? = null
    private var backDriver: (() -> Unit)? = null

    /** MainActivity 是否已绑定导航驱动（单 Activity 模式是否激活）。 */
    val isBound: Boolean get() = driver != null

    fun bind(onTo: (Route) -> Unit, onBack: () -> Unit) {
        driver = onTo
        backDriver = onBack
    }

    fun unbind() {
        driver = null
        backDriver = null
    }

    /**
     * 把 [route] 推到 [stack] 顶，且保证栈内**每个 key 唯一**。
     *
     * 关键：若目标已在栈中，不能重复 add —— 否则 [RootNavDisplay] 用
     * `stackKeys.indexOf(key)` 计算 layer.order / zIndex 时会取到**第一次**出现的位置（栈底），
     * 新页被排到最底层，表现为「当前页没消失、只是左移，跳转的页在后方」。正确做法是弹出
     * 目标之上的所有页，让目标成为栈顶（复用已有 layer，zIndex 最高、在前方）。
     *
     * 典型触发：热重载/重启作用域页里点「具体改动」→ [toKey] 映射到 Home 等已在栈中的 route。
     */
    fun <T> pushUnique(stack: MutableList<T>, route: T) {
        val existing = stack.indexOf(route)
        if (existing >= 0) {
            while (stack.size - 1 > existing) stack.removeAt(stack.lastIndex)
        } else {
            stack.add(route)
        }
    }

    /** 打开一个二级页。 */
    fun to(route: Route) {
        driver?.invoke(route) ?: run { pushUnique(backStack, route) }
    }

    /** 返回上一页。 */
    fun back() {
        backDriver?.invoke() ?: run {
            if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        }
    }

    /** 打开待应用改动确认页；hotReload=true 热重载，false 重启作用域。 */
    fun toPendingScopes(hotReload: Boolean) {
        pendingScopesHot = hotReload
        to(Route.PendingScopes)
    }

    /**
     * 打开待应用改动确认页。
     * 供各页面 RestartMenu 的 onHotReload / onRestartScopes 统一调用。
     * @param context 保留参数以兼容既有调用点，单 Activity 下不参与跳转。
     */
    fun startPendingScopes(context: android.content.Context, hotReload: Boolean) {
        toPendingScopes(hotReload)
    }

    /** 从配置键推断目标 route（供 ChangeNav / 搜索命中复用）。 */
    fun toKey(key: String) {
        pendingHighlightKey = key
        to(routeForKey(key))
    }

    private fun routeForKey(key: String): Route = when {
        // ★ 新卡片三处注册③：OnyxUI Home「其它」组的隐藏抽屉箭头指示器（需先于 launcher 等宽泛匹配）。
        key == NevisConfig.KEY_HIDE_DRAWER_ARROW_INDICATOR -> Route.Launcher
        // ★ 新卡片三处注册③：OnyxUI 修复键必须排在 qs_ / fullscreen 之前，
        //   否则 w527_qs_bounce / fix_qs_swipe_exit / fix_fullscreen_collapse_bars 会被截到原页面。
        key.startsWith("w527_") ||
            key == NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS ||
            key == NevisConfig.KEY_FIX_QS_SWIPE_EXIT -> Route.OnyxUiFixes
        // ★ 新卡片三处注册③：必须排在 qs_ 之前，否则 nevis_qs_panel / m3e_qs_tile_icon 会被截到 QuickSettings。
        key.contains("nevis_qs") || key == NevisConfig.KEY_M3E_QS_TILE_ICON -> Route.NevisQsPanel
        key.contains("qs_") || key.contains("charging") || key.contains("app_window_sink") -> Route.QuickSettings
        key.contains("monet_qs") || key.contains("scrim") || key.contains("m3e_brightness") -> Route.MonetQs
        key.contains("brightness") || key.contains("a14_") -> Route.SystemUi
        key.contains("statusbar") || key.contains("fullscreen") -> Route.StatusBar
        key.contains("pixel_clock") || key.contains("lock") || key.contains("unlock") ||
            key.contains("emergency") -> Route.LockScreen
        key.contains("launcher_icon") || key.contains("fill_legacy") || key.contains("icon_bg") ||
            key.contains("icon_exit") -> Route.LauncherAnim
        key.contains("launcher") || key.contains("exit_anim") || key.contains("swipe_kill") -> Route.Launcher
        key.contains("deskclock") -> Route.DeskClock
        // 下拉 / 收起动画 dropdown 卡片在「NevisQS面板」页内，改动清单与搜索跳转至该页
        key.contains("shade_collapse_anim") || key.contains("shade_anim") -> Route.NevisQsPanel
        key.contains("activity_transition") -> Route.ActivityTransitionAnim
        key.contains("task_transition") -> Route.TaskTransitionAnim
        key.contains("rotation") -> Route.RotationAnim
        key.contains("screen_on_unlock") -> Route.ScreenOnUnlockAnim
        key.contains("screen_off_unlock") -> Route.ScreenOffUnlockAnim
        key.contains("app_detail") || key.contains("nevis_settings_entry") -> Route.Settings
        // 「设定」页：语言 / 主题 / 取色 / 显示大小 / 界面风格等应用自身配置。
        key.contains("ui_theme") || key.contains("language") || key.contains("theme_mode") ||
            key.contains("display_scale") || key.contains("compact_layout") || key.contains("back_to_top") ||
            key.contains("palette_style") || key.contains("color_spec") || key.contains("amoled") ||
            key.contains("md_ripple") || key.contains("verbose_log") || key.contains("theme_color") -> Route.Preferences
        else -> Route.Home
    }
}

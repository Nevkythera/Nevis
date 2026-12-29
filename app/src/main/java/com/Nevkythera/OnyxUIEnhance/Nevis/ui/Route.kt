package com.Nevkythera.OnyxUIEnhance.Nevis.ui

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Nevis 全部导航目的地。迁移自原来的 21 个独立 Activity —— 单 Activity + Navigation3 后，
 * 每个页面成为一个 Route（NavKey），共享元素转场按 route 识别窗口会话。
 *
 * Route 是值类型（data object），保证回退栈身份稳定；@Serializable 便于配置化保存/恢复。
 * 原页面里通过 EXTRA_HIGHLIGHT_KEY 传的高亮键，迁移后由 navigate 参数携带。
 */
@Serializable
sealed interface Route : NavKey {

    /** 主页（原 MainActivity 的 MainScreen）。 */
    @Serializable
    data object Home : Route

    @Serializable data object QuickSettings : Route
    @Serializable data object MonetQs : Route
    /** NevisQS 面板（自绘控制中心）。 */
    @Serializable data object NevisQsPanel : Route
    @Serializable data object SystemUi : Route
    @Serializable data object StatusBar : Route
    @Serializable data object LockScreen : Route
    @Serializable data object Launcher : Route
    @Serializable data object LauncherAnim : Route
    @Serializable data object LauncherAppList : Route
    @Serializable data object DeskClock : Route
    @Serializable data object Settings : Route
    /** 设定页（应用自身配置：语言 / 主题 / 取色 / 显示大小 / 界面风格等，从关于页迁入）。 */
    @Serializable data object Preferences : Route
    @Serializable data object Framework : Route
    @Serializable data object ActivityTransitionAnim : Route
    @Serializable data object TaskTransitionAnim : Route
    @Serializable data object RotationAnim : Route
    @Serializable data object ScreenOnUnlockAnim : Route
    @Serializable data object ScreenOffUnlockAnim : Route
    @Serializable data object Animation : Route
    @Serializable data object DeveloperOptions : Route
    @Serializable data object EasterEgg : Route
    @Serializable data object PendingScopes : Route
    /** OnyxUI 修复入口（状态栏 / QS 面板 / 其它修复开关）。 */
    @Serializable data object OnyxUiFixes : Route
}

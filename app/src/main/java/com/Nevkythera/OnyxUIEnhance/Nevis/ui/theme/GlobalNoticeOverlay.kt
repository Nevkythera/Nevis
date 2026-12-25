package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.Composable

/**
 * 全局通知 overlay —— 挂在 MainActivity 顶层（各页面 NevisTheme 之外），进程内只此一份，
 * 因此单 Activity 多页保活时不会重复显示，切换界面时通知持续可见。
 *
 * ★ 两种主题统一走 [M3eToastOverlay] 自绘卡片：
 *   COUI 官方 Snackbar 在手表屏上「触摸范围 / 位置 / 堆叠」一直无法正确工作，用户要求
 *   COUI 也直接复用本自绘 toast（左右滑删除、触摸仅在卡片内、无条数上限、出屏自毁）。
 *   取色走 [NoticeThemeRuntime] 的 m3 镜像：M3E 分支写 MD3 容器色，COUI 分支写 COUI
 *   桥接色（coui 蓝下为官方蓝色板），故本 toast 在两种主题下都跟随当前主题色。
 */
@Composable
fun GlobalNoticeOverlay() {
    M3eToastOverlay()
}

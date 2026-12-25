package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * 应用当前 UI 风格（双主题框架）。
 *
 * 基础组件读取它决定内部走 Material 3 Expressive 还是 COUI 17 渲染。
 * 由 [NevisTheme] 在主题入口根据 ConfigStore.uiTheme 提供；默认 M3E 保证无主题环境不崩。
 */
enum class AppUiStyle { M3E, COUI }

val LocalAppUiStyle = compositionLocalOf { AppUiStyle.M3E }

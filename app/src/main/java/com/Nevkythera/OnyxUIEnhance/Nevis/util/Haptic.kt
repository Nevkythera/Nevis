package com.Nevkythera.OnyxUIEnhance.Nevis.util

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

/**
 * 开关 / 勾选 / 卡片点击的轻触感 —— **三通道组合**，任一生效即可。
 *
 * ## 为什么之前的方案「切换开关没震动」
 *
 * v0.1.107 用的是单一 `Vibrator.vibrate(12ms, DEFAULT_AMPLITUDE)`：
 *  - 12ms 低于不少 ROM vibrator HAL 的最短有效时长，被直接吞掉；
 *  - `DEFAULT_AMPLITUDE` 在部分实现里等价于「无幅度」。
 * 而 CSE 用的 `LocalHapticFeedback` / `View.performHapticFeedback` 走**系统触感**
 * 通道，一旦用户在系统设置里关掉「触感反馈」（HAPTIC_FEEDBACK_ENABLED=0），
 * 这两条都会静默 —— 单靠任何一条都不保险。
 *
 * ## 本实现
 *
 *  1. **Compose 系统触感**：[LocalHapticFeedback] + `VirtualKey`（标准手感，跟随 View 树）；
 *  2. **View 系统触感**：[View.performHapticFeedback] 带
 *     [HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING]，**忽略系统「触感反馈」
 *     总开关**，这是「开关关了也照样震」的关键；
 *  3. **Vibrator 兜底**：预定义 [VibrationEffect.EFFECT_TICK]（ROM 必须实现的轻触感），
 *     不再用 12ms 自定义短振；拿不到 vibrator / 没有马达时静默跳过。
 *
 * 全部包在 `runCatching` 里：任何一条抛异常（权限、ROM 空实现）都不影响点击业务。
 */
object Haptic {

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun tick(context: Context, view: View? = null) {
        // ② View 系统触感：带 FLAG_IGNORE_GLOBAL_SETTING 绕过系统总开关。
        runCatching {
            view?.performHapticFeedback(
                HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING,
            )
        }
        // ③ Vibrator 兜底：预定义 EFFECT_TICK，避免自定义 12ms 短振被 HAL 吞掉。
        runCatching { vibrate(context) }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun vibrate(context: Context) {
        // getSystemService(VIBRATOR_SERVICE) 在 API 31+ 仍可用（虽然被标 deprecated），
        // 用不着引入 VibratorManager，也避免低版本上的类解析风险。
        val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!vib.hasVibrator()) return
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                vib.vibrate(VibrationEffect.createOneShot(25L, 180))
            else -> vib.vibrate(25L)
        }
    }

    /**
     * Compose 侧统一入口：拿到当前 [LocalView] / [LocalContext] / [LocalHapticFeedback]，
     * 返回一个记忆化的 `() -> Unit`，所有开关、勾选框、整卡点击共用它。
     *
     * 用 `remember` 包住，避免每次重组都新建 lambda 导致控件反复重组。
     */
    @Composable
    fun rememberTick(): () -> Unit {
        val context = LocalContext.current
        val view = LocalView.current
        val haptic = LocalHapticFeedback.current
        return remember(context, view, haptic) {
            {
                // ① Compose 系统触感（标准手感）；
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.VirtualKey) }
                // ②③ 忽略全局开关的 View 触感 + Vibrator 兜底。
                tick(context, view)
            }
        }
    }
}

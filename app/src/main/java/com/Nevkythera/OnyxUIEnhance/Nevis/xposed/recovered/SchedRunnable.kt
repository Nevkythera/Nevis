package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkShadeSinkHooks

/**
 * 【0.2.47 真实分发还原】对应原包 R8 synthetic 类 {@code ...xposed.f}（implements Runnable）。
 *
 * f(int variant) 的 run() 按 variant 分发；本工程用到两个：
 *   case 0 → FrameworkShadeSinkHooks.scheduleResetWatchdog$lambda$1()  重置看门狗
 *   case 1 → FrameworkShadeSinkHooks.scheduleApply$lambda$0()          延迟应用下沉
 * 其余 case 未在本次还原范围内实例化。
 */
class SchedRunnable(private val variant: Int) : Runnable {
    override fun run() {
        when (variant) {
            0 -> FrameworkShadeSinkHooks.`scheduleResetWatchdog$lambda$1`()
            1 -> FrameworkShadeSinkHooks.`scheduleApply$lambda$0`()
            else -> Unit
        }
    }
}

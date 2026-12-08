package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkShadeSinkHooks;

/**
 * 【0.2.47 真实分发还原】对应原包 R8 synthetic 类
 * {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.f}（implements Runnable）。
 *
 * <p>{@code f(int variant)} 的 run() 按 variant 分发；本工程用到两个：
 * <pre>
 *   case 0 → FrameworkShadeSinkHooks.scheduleResetWatchdog$lambda$1()  重置看门狗
 *   case 1 → FrameworkShadeSinkHooks.scheduleApply$lambda$0()          延迟应用下沉
 * </pre>
 * 其余 case（SysUiConfigRefresh / Compose 全局重组）未在本次还原范围内实例化。
 * 此前版本为空 run() 占位，导致延迟 apply 与看门狗复位都不执行。
 */
public final class SchedRunnable implements Runnable {

    private final int variant;

    public SchedRunnable(int variant) {
        this.variant = variant;
    }

    @Override
    public void run() {
        switch (variant) {
            case 0:
                FrameworkShadeSinkHooks.scheduleResetWatchdog$lambda$1();
                return;
            case 1:
                FrameworkShadeSinkHooks.scheduleApply$lambda$0();
                return;
            default:
                return;
        }
    }
}

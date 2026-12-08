package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import android.content.res.Resources;
import android.view.View;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.DeskClockHooks;

/**
 * 【0.2.47 真实分发还原】对应原包 R8 synthetic 类
 * {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.d}（implements InvokeCallback）。
 *
 * <p>原包 {@code d(int, Object, Object)} 的 invoke(Object) 按 variant 分发，
 * 本工程只用到 case 0：
 * {@code DeskClockHooks.applyCompact$lambda$1((Resources) resources, (w) counter, (View) obj)}，
 * 即遍历 View 树、对命中的倒计时/秒表控件做小屏缩放，并累加命中计数 counter.f3792d。
 *
 * <p>其余 case（Compose SwitchWidget / Layout / 动画等）属于 UI 层回调，
 * 本次还原未实例化，保持中性返回。此前版本为 {@code return null} 占位，
 * 导致时钟小屏适配遍历不到任何控件。
 */
public final class WalkCallback implements InvokeCallback {

    private final int variant;
    private final Object resources;
    private final Object counter;

    public WalkCallback(int variant, Object resources, Object counter) {
        this.variant = variant;
        this.resources = resources;
        this.counter = counter;
    }

    @Override
    public Object invoke(Object obj) {
        if (variant == 0) {
            return DeskClockHooks.applyCompact$lambda$1(
                    (Resources) resources, (RetryCounter) counter, (View) obj);
        }
        return null;
    }
}

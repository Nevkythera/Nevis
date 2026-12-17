package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

import android.content.res.Resources
import android.view.View
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.DeskClockHooks

/**
 * 【0.2.47 真实分发还原】对应原包 R8 synthetic 类 {@code ...xposed.d}（implements InvokeCallback）。
 *
 * 原包 d(int, Object, Object) 的 invoke(Object) 按 variant 分发，本工程只用到 case 0：
 * {@code DeskClockHooks.applyCompact$lambda$1((Resources) resources, (RetryCounter) counter, (View) obj)}，
 * 即遍历 View 树、对命中的倒计时/秒表控件做小屏缩放，并累加命中计数 counter.f3792d。
 */
class WalkCallback(
    private val variant: Int,
    private val resources: Any?,
    private val counter: Any?,
) : InvokeCallback {
    override fun invoke(obj: Any?): Any? {
        if (variant == 0) {
            return DeskClockHooks.`applyCompact$lambda$1`(
                resources as Resources?, counter as RetryCounter?, obj as View?
            )
        }
        return null
    }
}

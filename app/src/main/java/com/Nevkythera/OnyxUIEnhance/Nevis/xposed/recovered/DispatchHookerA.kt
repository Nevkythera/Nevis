package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.AppDetailInfoHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.DeskClockHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkImmersiveHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.SettingsHomeEntryHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.FullscreenBarsHooks
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Method

/**
 * 【0.2.47 真实分发还原】对应原包两个 R8 synthetic 回调类：
 *   {@code ...xposed.a}（4 参构造）/ {@code ...xposed.systemui.a}（2 参构造）
 *
 * intercept() 内按 ctorKind/variant 做 switch，把调用转交给各 Hook 类的静态 lambda 方法。
 */
class DispatchHookerA : XposedInterface.Hooker {
    private val ctorKind: Int
    private val variant: Int
    private val module: YukiModule
    private val owner: Any?
    private val tag: Any?

    /** 原包 xposed/a.java: a(Object owner, YukiModule module, Object tag, int variant)。 */
    constructor(owner: Any?, module: YukiModule, tag: Any?, variant: Int) {
        this.ctorKind = 0
        this.owner = owner
        this.module = module
        this.tag = tag
        this.variant = variant
    }

    /** 原包 systemui/a.java: a(YukiModule module, int variant)。 */
    constructor(module: YukiModule, variant: Int) {
        this.ctorKind = 1
        this.owner = null
        this.module = module
        this.tag = null
        this.variant = variant
    }

    @Throws(Throwable::class)
    override fun intercept(chain: XposedInterface.Chain): Any? {
        if (ctorKind == 1) {
            return when (variant) {
                2 -> FullscreenBarsHooks.`install$lambda$4`(module, chain)
                3 -> FullscreenBarsHooks.`install$lambda$5`(module, chain)
                else -> null
            }
        }
        return when (variant) {
            0 -> AppDetailInfoHooks.`install$lambda$7$0$0`(owner as AppDetailInfoHooks, module, tag as String?, chain)
            1 -> DeskClockHooks.`install$lambda$2$0$0`(owner as DeskClockHooks, module, tag as String?, chain)
            2 -> FrameworkImmersiveHooks.`install$lambda$0$2`(owner as FrameworkImmersiveHooks, module, tag as Method?, chain)
            3 -> SettingsHomeEntryHooks.`install$lambda$4$0$0`(owner as SettingsHomeEntryHooks, module, tag as String?, chain)
            else -> null
        }
    }
}

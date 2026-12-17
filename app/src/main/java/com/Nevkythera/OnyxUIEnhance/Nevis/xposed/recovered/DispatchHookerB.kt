package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.AppDetailInfoHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkShadeSinkHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.KeyguardEmergencyHooks
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule

/**
 * 【0.2.47 真实分发还原】对应原包两个 R8 synthetic 回调类：
 *   {@code ...xposed.b}（2 参构造）/ {@code ...xposed.systemui.b}（3 参构造）
 *
 * ctorKind=0（variant, owner）→ 原 xposed/b.java
 *   case 0 → AppDetailInfoHooks.install$lambda$10$0；default → FrameworkShadeSinkHooks.installSessionHook$lambda$4$0
 * ctorKind=1（variant, owner, extra）→ 原 systemui/b.java
 *   case 0 → KeyguardEmergencyHooks.install$lambda$3$0
 */
class DispatchHookerB : XposedInterface.Hooker {
    private val ctorKind: Int
    private val variant: Int
    private val owner: Any?
    private val extra: Any?

    /** 原包 xposed/b.java: b(int variant, Object owner)。 */
    constructor(variant: Int, owner: Any?) {
        this.ctorKind = 0
        this.variant = variant
        this.owner = owner
        this.extra = null
    }

    /** 原包 systemui/b.java: b(int variant, Object owner, Object extra)。 */
    constructor(variant: Int, owner: Any?, extra: Any?) {
        this.ctorKind = 1
        this.variant = variant
        this.owner = owner
        this.extra = extra
    }

    @Throws(Throwable::class)
    override fun intercept(chain: XposedInterface.Chain): Any? {
        if (ctorKind == 1) {
            return when (variant) {
                0 -> KeyguardEmergencyHooks.`install$lambda$3$0`(owner as KeyguardEmergencyHooks, extra as YukiModule, chain)
                else -> null
            }
        }
        return when (variant) {
            0 -> AppDetailInfoHooks.`install$lambda$10$0`(owner as AppDetailInfoHooks, chain)
            else -> FrameworkShadeSinkHooks.`installSessionHook$lambda$4$0`(owner as FrameworkShadeSinkHooks, chain)
        }
    }
}

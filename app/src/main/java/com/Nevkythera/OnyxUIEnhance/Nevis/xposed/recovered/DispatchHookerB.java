package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.AppDetailInfoHooks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkShadeSinkHooks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.KeyguardEmergencyHooks;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 【0.2.47 真实分发还原】对应原包两个 R8 synthetic 回调类：
 *   {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.b}        （2 参构造）
 *   {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.b}（3 参构造）
 *
 * <pre>
 *  ctorKind=0（variant, owner）→ 原 xposed/b.java
 *      case 0    → AppDetailInfoHooks.install$lambda$10$0（设置页 Preference 点击/绑定）
 *      default   → FrameworkShadeSinkHooks.installSessionHook$lambda$4$0
 *  ctorKind=1（variant, owner, extra）→ 原 systemui/b.java
 *      case 0    → KeyguardEmergencyHooks.install$lambda$3$0（隐藏紧急呼叫按钮）
 *                  owner = KeyguardEmergencyHooks 实例，extra = XposedModule
 * </pre>
 *
 * <p>原包 systemui/b.java 的其余 case 属于 LockScreen / MonetQS / QsTileDetailCard，
 * 本次还原未实例化，保持中性返回。此前版本为 {@code return null} 占位。
 */
public final class DispatchHookerB implements XposedInterface.Hooker {

    private final int ctorKind;
    private final int variant;
    private final Object owner;
    private final Object extra;

    /** 原包 xposed/b.java 的构造：b(int variant, Object owner)。 */
    public DispatchHookerB(int variant, Object owner) {
        this.ctorKind = 0;
        this.variant = variant;
        this.owner = owner;
        this.extra = null;
    }

    /** 原包 systemui/b.java 的构造：b(int variant, Object owner, Object extra)。 */
    public DispatchHookerB(int variant, Object owner, Object extra) {
        this.ctorKind = 1;
        this.variant = variant;
        this.owner = owner;
        this.extra = extra;
    }

    @Override
    public Object intercept(XposedInterface.Chain chain) throws Throwable {
        if (ctorKind == 1) {
            switch (variant) {
                case 0:
                    return KeyguardEmergencyHooks.install$lambda$3$0(
                            (KeyguardEmergencyHooks) owner, (XposedModule) extra, chain);
                default:
                    return null;
            }
        }
        switch (variant) {
            case 0:
                return AppDetailInfoHooks.install$lambda$10$0(
                        (AppDetailInfoHooks) owner, chain);
            default:
                return FrameworkShadeSinkHooks.installSessionHook$lambda$4$0(
                        (FrameworkShadeSinkHooks) owner, chain);
        }
    }
}

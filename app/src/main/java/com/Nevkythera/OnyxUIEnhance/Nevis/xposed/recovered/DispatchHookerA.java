package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.AppDetailInfoHooks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.DeskClockHooks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkImmersiveHooks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.SettingsHomeEntryHooks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.FullscreenBarsHooks;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;

/**
 * 【0.2.47 真实分发还原】对应原包两个 R8 synthetic 回调类：
 *   {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.a}        （4 参构造）
 *   {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.a}（2 参构造）
 *
 * <p>两者都实现 {@link XposedInterface.Hooker}，intercept() 内部按 variant 做 switch，
 * 把调用转交给各 Hook 类的静态 lambda 方法。R8 把不同模块的回调合并进了同一个短类名，
 * 恢复时用两个构造签名区分，避免简单名冲突：
 *
 * <pre>
 *  ctorKind=0（owner, module, tag, variant）→ 原 xposed/a.java
 *      case 0 → AppDetailInfoHooks.install$lambda$7$0$0
 *      case 1 → DeskClockHooks.install$lambda$2$0$0
 *      case 2 → FrameworkImmersiveHooks.install$lambda$0$2（tag 为 Method）
 *      case 3 → SettingsHomeEntryHooks.install$lambda$4$0$0
 *  ctorKind=1（module, variant）→ 原 systemui/a.java
 *      case 2 → FullscreenBarsHooks.install$lambda$4（setWindowState）
 *      case 3 → FullscreenBarsHooks.install$lambda$5（setPanelExpanded）
 * </pre>
 *
 * <p>此前版本是 {@code return null} 的中性占位，导致所有 hook 的回调被吞掉、
 * 界面开关拨了也不生效；此处按原包逐条还原。未被本工程实例化的 variant 保留中性返回。
 */
public final class DispatchHookerA implements XposedInterface.Hooker {

    private final int ctorKind;
    private final int variant;
    private final XposedModule module;
    private final Object owner;
    private final Object tag;

    /** 原包 xposed/a.java 的构造：a(Object owner, XposedModule module, Object tag, int variant)。 */
    public DispatchHookerA(Object owner, XposedModule module, Object tag, int variant) {
        this.ctorKind = 0;
        this.owner = owner;
        this.module = module;
        this.tag = tag;
        this.variant = variant;
    }

    /** 原包 systemui/a.java 的构造：a(XposedModule module, int variant)。 */
    public DispatchHookerA(XposedModule module, int variant) {
        this.ctorKind = 1;
        this.owner = null;
        this.module = module;
        this.tag = null;
        this.variant = variant;
    }

    @Override
    public Object intercept(XposedInterface.Chain chain) throws Throwable {
        if (ctorKind == 1) {
            // systemui/a.java：本工程只实例化了 case 2 / 3（状态栏全屏收起）。
            switch (variant) {
                case 2:
                    return FullscreenBarsHooks.install$lambda$4(module, chain);
                case 3:
                    return FullscreenBarsHooks.install$lambda$5(module, chain);
                default:
                    // 其余 case 属于 BrightnessLinear / LockScreen / MonetQS / QsTileDetailCard，
                    // 这些模块未在本次还原范围内实例化，保持中性。
                    return null;
            }
        }
        // xposed/a.java：应用详情、时钟、沉浸、设置首页入口。
        switch (variant) {
            case 0:
                return AppDetailInfoHooks.install$lambda$7$0$0(
                        (AppDetailInfoHooks) owner, module, (String) tag, chain);
            case 1:
                return DeskClockHooks.install$lambda$2$0$0(
                        (DeskClockHooks) owner, module, (String) tag, chain);
            case 2:
                return FrameworkImmersiveHooks.install$lambda$0$2(
                        (FrameworkImmersiveHooks) owner, module, (Method) tag, chain);
            case 3:
                return SettingsHomeEntryHooks.install$lambda$4$0$0(
                        (SettingsHomeEntryHooks) owner, module, (String) tag, chain);
            default:
                return null;
        }
    }
}

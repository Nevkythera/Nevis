package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui;

import android.view.View;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ArrayCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerB;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】隐藏 PIN 密码盘下方的「紧急呼叫」按钮。
 *
 * 作用域：{@code com.android.systemui}；配置键：{@code hide_emergency_call_button}（与 UI 侧 NevisConfig 一致）。
 *
 * <p>来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * <p><b>还原程度：编译级</b> —— jadx 未能反编译的方法仍是占位实现，R8 synthetic
 * lambda 回调由 {@code DispatchHookerA/B} 等编译期桩替代，运行期不会执行原回调逻辑。
 * 按要求许可，变量名（{@code k6}/{@code th2} 等 jadx 生成名）不做全局重命名：同一短名在
 * 不同方法含义不同，机械替换易破坏编译；仅在关键方法内做语义化重命名并补充注释。
 */
public final class KeyguardEmergencyHooks {
    public static final int $stable = 0;
    private static final int BOTTOM_PAD_DP = 32;
    private static final String CLS_BUTTON = "com.android.keyguard.EmergencyButton";
    private static final String CLS_ECA = "com.android.keyguard.EmergencyCarrierArea";
    private static final String KEY_HIDE = "hide_emergency_call_button";
    private static final String KEY_MASTER = "master_switch";
    private static final String PREFS = "nevis_prefs";
    private static final String TAG = "Nevis.KeyguardEmergency";
    public static final KeyguardEmergencyHooks INSTANCE = new KeyguardEmergencyHooks();
    private static final Set<String> TARGET_ROOTS = kotlin.collections.SetsKt.setOf("com.android.keyguard.KeyguardPINView", "com.android.keyguard.KeyguardPasswordView", "com.android.keyguard.KeyguardPatternView");
    private static final Set<String> SKIP_ROOTS = kotlin.collections.SetsKt.setOf("com.android.keyguard.KeyguardSimPinView", "com.android.keyguard.KeyguardSimPukView");
    private static final Map<View, Boolean> hidden = Collections.synchronizedMap(new WeakHashMap());
    private static final Map<View, Integer> padOfParent = Collections.synchronizedMap(new WeakHashMap());

    private KeyguardEmergencyHooks() {
    }

    private final void applyBottomPad(View view, int i6) {
        int i7 = (int) ((i6 * view.getContext().getResources().getDisplayMetrics().density) + 0.5f);
        padOfParent.putIfAbsent(view, Integer.valueOf(view.getPaddingBottom()));
        view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), i7);
    }

    private final void clearBottomPad(View view) {
        Integer remove = padOfParent.remove(view);
        if (remove != null) {
            view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), remove.intValue());
        }
    }

    private final void enforceHide(XposedModule xposedModule, View view) {
        View view2;
        Object parent = view.getParent();
        View view3 = null;
        boolean z4 = false;
        for (int i6 = 0; i6 < 24; i6++) {
            View view4 = parent instanceof View ? (View) parent : null;
            if (view4 == null) {
                break;
            }
            String name = view4.getClass().getName();
            if (SKIP_ROOTS.contains(name)) {
                return;
            }
            if (TARGET_ROOTS.contains(name)) {
                z4 = true;
            } else if (name.equals(CLS_ECA) && view3 == null) {
                view3 = view4;
            }
            parent = view4.getParent();
        }
        if (view3 == null) {
            return;
        }
        if (!switchOn(xposedModule) || !z4) {
            if (Checks.b(hidden.remove(view3), Boolean.TRUE)) {
                try {
                    view3.setVisibility(0);
                } catch (Throwable th) {
                    kotlin.ResultKt.createFailure(th);
                }
                try {
                    Object parent2 = view3.getParent();
                    view2 = parent2 instanceof View ? (View) parent2 : null;
                    if (view2 != null) {
                        clearBottomPad(view2);
                    }
                } catch (Throwable th2) {
                    kotlin.ResultKt.createFailure(th2);
                }
                HookLog.INSTANCE.i(xposedModule, TAG, "event=kg_emergency_restore visibility=VISIBLE");
                return;
            }
            return;
        }
        Object parent3 = view3.getParent();
        view2 = parent3 instanceof View ? (View) parent3 : null;
        if (view2 == null) {
            return;
        }
        try {
            if (view3.getVisibility() != 8) {
                view3.setVisibility(8);
                HookLog.INSTANCE.i(xposedModule, TAG, "event=kg_emergency_hide container=com.android.keyguard.EmergencyCarrierArea visibility=GONE");
            }
            applyBottomPad(view2, BOTTOM_PAD_DP);
            Map<View, Boolean> hidden2 = hidden;
            Checks.e(hidden2, "hidden");
            hidden2.put(view3, Boolean.TRUE);
        } catch (Throwable th3) {
            kotlin.ResultKt.createFailure(th3);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$3$0(KeyguardEmergencyHooks keyguardEmergencyHooks, XposedModule xposedModule, XposedInterface.Chain chain) throws Throwable {
        Checks.f(chain, "chain");
        Object proceed = chain.proceed();
        Object thisObject = chain.getThisObject();
        View view = thisObject instanceof View ? (View) thisObject : null;
        if (view != null) {
            try {
                keyguardEmergencyHooks.enforceHide(xposedModule, view);
                return proceed;
            } catch (Throwable th) {
                kotlin.ResultKt.createFailure(th);
            }
        }
        return proceed;
    }

    private final boolean switchOn(XposedModule xposedModule) {
        Object k6;
        boolean booleanValue;
        Object k7;
        HookConfigCache hookConfigCache = HookConfigCache.INSTANCE;
        if (hookConfigCache.contains("master_switch")) {
            booleanValue = hookConfigCache.getBoolean("master_switch", true);
        } else {
            try {
                k6 = Boolean.valueOf(xposedModule.getRemotePreferences("nevis_prefs").getBoolean("master_switch", true));
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
            Object obj = Boolean.TRUE;
            if (k6 instanceof kotlin.Result.Failure) {
                k6 = obj;
            }
            booleanValue = ((Boolean) k6).booleanValue();
        }
        if (!booleanValue) {
            return false;
        }
        HookConfigCache hookConfigCache2 = HookConfigCache.INSTANCE;
        if (hookConfigCache2.contains("hide_emergency_call_button")) {
            return hookConfigCache2.getBoolean("hide_emergency_call_button", false);
        }
        try {
            k7 = Boolean.valueOf(xposedModule.getRemotePreferences("nevis_prefs").getBoolean("hide_emergency_call_button", false));
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        Object obj2 = Boolean.FALSE;
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = obj2;
        }
        return ((Boolean) k7).booleanValue();
    }

    public final void install(XposedModule module, ClassLoader cl) {
        Object k6;
        Object obj;
        Object k7;
        Checks.f(module, "module");
        Checks.f(cl, "cl");
        try {
            k6 = cl.loadClass(CLS_BUTTON);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        Class cls = (Class) k6;
        if (cls == null) {
            HookLog.INSTANCE.w(module, TAG, "event=kg_emergency_install result=skip reason=class_not_found cls=com.android.keyguard.EmergencyButton");
            return;
        }
        List<String> z4 = ArrayCompat.z(new String[]{"onFinishInflate", "onAttachedToWindow", "updateEmergencyCallButton"});
        int i6 = 0;
        for (String str : z4) {
            try {
                Method declaredMethod = cls.getDeclaredMethod(str, null);
                declaredMethod.setAccessible(true);
                obj = declaredMethod;
            } catch (Throwable th2) {
                obj = kotlin.ResultKt.createFailure(th2);
            }
            boolean z5 = obj instanceof kotlin.Result.Failure;
            Object obj2 = obj;
            if (z5) {
                obj2 = null;
            }
            Method method = (Method) obj2;
            if (method != null) {
                try {
                    module.hook(method).setId("sysui_kg_emergency_" + str).setPriority(50).setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(new DispatchHookerB(0, this, module));
                    k7 = Boolean.TRUE;
                } catch (Throwable th3) {
                    k7 = kotlin.ResultKt.createFailure(th3);
                }
                Object obj3 = Boolean.FALSE;
                if (k7 instanceof kotlin.Result.Failure) {
                    k7 = obj3;
                }
                if (((Boolean) k7).booleanValue()) {
                    i6++;
                }
            }
        }
        HookLog.INSTANCE.w(module, TAG, "event=kg_emergency_install result=ok hooked=" + i6 + "/" + z4.size() + " key=hide_emergency_call_button enabled=" + switchOn(module) + " targets=" + TARGET_ROOTS.size() + " skip=" + SKIP_ROOTS.size());
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Results;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】全屏沉浸：hook ActivityThread forcesImmersive。
 *
 * 作用域：{@code system_server}；配置键：{@code fix_fullscreen_collapse_bars（与 FullscreenBarsHooks 共用）}（与 UI 侧 NevisConfig 一致）。
 *
 * <p>来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * <p><b>还原程度：编译级</b> —— jadx 未能反编译的方法仍是占位实现，R8 synthetic
 * lambda 回调由 {@code DispatchHookerA/B} 等编译期桩替代，运行期不会执行原回调逻辑。
 * 按要求许可，变量名（{@code k6}/{@code th2} 等 jadx 生成名）不做全局重命名：同一短名在
 * 不同方法含义不同，机械替换易破坏编译；仅在关键方法内做语义化重命名并补充注释。
 */
public final class FrameworkImmersiveHooks {
    public static final int $stable = 0;
    private static final String CLS_INSETS_POLICY = "com.android.server.wm.InsetsPolicy";
    private static final String KEY_FIX = "fix_fullscreen_collapse_bars";
    private static final String KEY_MASTER = "master_switch";
    private static final long LOG_THROTTLE_MS = 3000;
    private static final String M_FORCES = "forcesImmersive";
    private static final String M_FORCES_LANDSCAPE = "forcesLandscapeImmersive";
    private static final String PREFS = "nevis_prefs";
    private static final String TAG = "Nevis.FrameworkImmersive";
    private static final int TYPE_STATUS_BAR = 0;
    private static volatile boolean installed;
    private static volatile boolean lastEnabled;
    private static volatile long lastHitLogMs;
    private static volatile XposedModule moduleRef;
    private static volatile boolean receiverInstalled;
    private static volatile SharedPreferences remotePrefs;
    public static final FrameworkImmersiveHooks INSTANCE = new FrameworkImmersiveHooks();
    private static final String[] FORCES_CALLERS = {"getNavControlTarget", "getStatusControlTarget", "hidesBarFromApp", "getFakeControlTarget"};

    private FrameworkImmersiveHooks() {
    }

    private final void diagW(String str) {
        Log.w(TAG, str);
        XposedModule xposedModule = moduleRef;
        if (xposedModule != null) {
            HookLog.INSTANCE.w(xposedModule, TAG, str);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$0$2(FrameworkImmersiveHooks frameworkImmersiveHooks, XposedModule xposedModule, Method method, XposedInterface.Chain chain) throws Throwable {
        Object k6;
        Checks.f(chain, "chain");
        if (!frameworkImmersiveHooks.switchOn(xposedModule)) {
            return chain.proceed();
        }
        Object obj = chain.getArgs().get(0);
        Integer num = obj instanceof Integer ? (Integer) obj : null;
        if ((num != null ? num.intValue() : 0) != 0) {
            return chain.proceed();
        }
        Object obj2 = chain.getArgs().get(1);
        if (obj2 == null) {
            return chain.proceed();
        }
        try {
            Object invoke = method.invoke(chain.getThisObject(), obj2);
            Boolean bool = invoke instanceof Boolean ? (Boolean) invoke : null;
            k6 = Boolean.valueOf(bool != null ? bool.booleanValue() : false);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Object obj3 = Boolean.FALSE;
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = obj3;
        }
        if (!((Boolean) k6).booleanValue()) {
            return chain.proceed();
        }
        frameworkImmersiveHooks.logHit("src=forcesImmersive type=0->false (landscape fullscreen)");
        return obj3;
    }

    private final void installConfigReceiver(XposedModule xposedModule) {
        Object k6;
        Class<?> cls = null;
        Object invoke = null;
        if (receiverInstalled) {
            return;
        }
        receiverInstalled = true;
        try {
            cls = Class.forName("android.app.ActivityThread");
            Method declaredMethod = cls.getDeclaredMethod("currentActivityThread", null);
            declaredMethod.setAccessible(true);
            invoke = declaredMethod.invoke(null, null);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (invoke == null) {
            throw new IllegalStateException("no_current_activity_thread");
        }
        Method declaredMethod2;
        Object invoke2;
        try {
            declaredMethod2 = cls.getDeclaredMethod("getSystemContext", null);
            declaredMethod2.setAccessible(true);
            invoke2 = declaredMethod2.invoke(invoke, null);
        } catch (Throwable th2) {
            throw new IllegalStateException("no_system_context", th2);
        }
        Context context = invoke2 instanceof Context ? (Context) invoke2 : null;
        if (context == null) {
            throw new IllegalStateException("no_system_context");
        }
        context.registerReceiver(new BroadcastReceiver() { // from class: com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkImmersiveHooks$installConfigReceiver$1$1
            @Override // android.content.BroadcastReceiver
            public void onReceive(Context c2, Intent intent) {
                Checks.f(c2, "c");
                Checks.f(intent, "intent");
                Bundle bundleExtra = intent.getBundleExtra(XposedRepo.EXTRA_KV);
                if (bundleExtra == null || bundleExtra.isEmpty()) {
                    return;
                }
                HookConfigCache.INSTANCE.apply(bundleExtra);
            }
        }, new IntentFilter(XposedRepo.ACTION_SYNC_CONFIG));
        context.sendBroadcast(new Intent(XposedRepo.ACTION_SYNC_REQUEST).setPackage("com.Nevkythera.OnyxUIEnhance.Nevis"));
        diagW("event=fw_immersive_sync result=installed");
        k6 = kotlin.Unit.INSTANCE;
        Throwable a2 = Results.exceptionOrNull(k6);
        if (a2 != null) {
            INSTANCE.diagW("event=fw_immersive_sync result=fail err=" + a2.getClass().getSimpleName() + ":" + a2.getMessage() + " fallback=remote_prefs");
        }
    }

    private final void logHit(String str) {
        long elapsedRealtime = SystemClock.elapsedRealtime();
        if (elapsedRealtime - lastHitLogMs < LOG_THROTTLE_MS) {
            return;
        }
        lastHitLogMs = elapsedRealtime;
        diagW("event=fw_immersive_hit " + str + " enabled=true");
    }

    /* JADX WARN: Multi-variable type inference failed */
    private final SharedPreferences prefs(XposedModule xposedModule) {
        Object hVar;
        SharedPreferences sharedPreferences = remotePrefs;
        if (sharedPreferences != null) {
            return sharedPreferences;
        }
        try {
            SharedPreferences remotePreferences = xposedModule.getRemotePreferences("nevis_prefs");
            remotePrefs = remotePreferences;
            hVar = remotePreferences;
        } catch (Throwable th) {
            hVar = kotlin.ResultKt.createFailure(th);
        }
        boolean z4 = hVar instanceof kotlin.Result.Failure;
        Object obj = hVar;
        if (z4) {
            obj = null;
        }
        return (SharedPreferences) obj;
    }

    private final boolean switchOn(XposedModule xposedModule) {
        SharedPreferences prefs = prefs(xposedModule);
        if (prefs == null && !HookConfigCache.INSTANCE.contains("fix_fullscreen_collapse_bars")) {
            return lastEnabled;
        }
        HookConfigCache hookConfigCache = HookConfigCache.INSTANCE;
        boolean z4 = (hookConfigCache.contains("master_switch") ? hookConfigCache.getBoolean("master_switch", true) : prefs != null ? prefs.getBoolean("master_switch", true) : true) && (hookConfigCache.contains("fix_fullscreen_collapse_bars") ? hookConfigCache.getBoolean("fix_fullscreen_collapse_bars", false) : prefs != null ? prefs.getBoolean("fix_fullscreen_collapse_bars", false) : false);
        lastEnabled = z4;
        return z4;
    }

    /* JADX WARN: Removed duplicated region for block: B:71:0x0178  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /**
     * 【0.2.47 主入口还原】全屏沉浸 hook（system_server 作用域）。
     *
     * <p>依据原包 badcode 产物与 smali：hook {@code com.android.server.wm.InsetsPolicy}
     * 的 {@code forcesImmersive(int, WindowState):boolean}，让横屏全屏时强制返回 false；
     * 另对 {@link #FORCES_CALLERS} 里的调用者做 deoptimize，确保内联不绕过 hook。
     * 回调统一交给 {@code DispatchHookerA} 的 variant 2 分发到
     * {@link #install$lambda$0$2}。
     *
     * <p>原 jadx 输出为 "Method not decompiled"（458 指令），此处按可见语义重写，
     * 并加了失败保护：任何一步反射失败都只记日志，不向外抛异常。
     */
    public final void install(XposedModule module, ClassLoader classLoader) {
        if (installed) return;
        installed = true;
        moduleRef = module;
        try { installConfigReceiver(module); } catch (Throwable t) {
            diagW("event=fw_immersive_receiver result=fail err=" + t);
        }
        prefs(module);

        boolean hookInstalled = false;
        int deoptimized = 0;
        try {
            Class<?> insetsPolicy = classLoader.loadClass(CLS_INSETS_POLICY);
            Method forcesImmersive = null;
            Method forcesLandscape = null;
            for (Method candidate : insetsPolicy.getDeclaredMethods()) {
                String n = candidate.getName();
                Class<?>[] params = candidate.getParameterTypes();
                if (Checks.b(n, M_FORCES) && params.length == 2
                        && params[0].getName().equals("int")
                        && params[1].getName().equals("com.android.server.wm.WindowState")
                        && candidate.getReturnType().getName().equals("boolean")) {
                    forcesImmersive = candidate;
                } else if (Checks.b(n, M_FORCES_LANDSCAPE) && params.length == 1
                        && params[0].getName().equals("com.android.server.wm.WindowState")
                        && candidate.getReturnType().getName().equals("boolean")) {
                    forcesLandscape = candidate;
                }
            }
            if (forcesImmersive == null || forcesLandscape == null) {
                diagW("event=fw_immersive_hook result=skip target=forcesImmersive reason=not_target11"
                        + " forcesImmersive=" + (forcesImmersive != null)
                        + " forcesLandscapeImmersive=" + (forcesLandscape != null));
            } else {
                forcesImmersive.setAccessible(true);
                forcesLandscape.setAccessible(true);
                module.hook(forcesImmersive)
                        .setId("fw_immersive_forces")
                        .setPriority(50)
                        .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                        .intercept(new DispatchHookerA(this, module, forcesLandscape, 2));
                hookInstalled = true;
                for (String callerName : FORCES_CALLERS) {
                    for (Method caller : insetsPolicy.getDeclaredMethods()) {
                        if (Checks.b(caller.getName(), callerName)) {
                            try {
                                if (module.deoptimize(caller)) deoptimized++;
                            } catch (Throwable ignored) {
                                // 单个调用者 deoptimize 失败不影响整体。
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            diagW("event=fw_immersive_hook result=fail target=forcesImmersive err="
                    + t.getClass().getSimpleName() + ":" + t.getMessage());
        }
        diagW("event=fw_immersive_install result=ok hookForces=" + hookInstalled
                + " deoptimized=" + deoptimized + " enabled=" + switchOn(module)
                + " key=" + KEY_FIX);
    }
}

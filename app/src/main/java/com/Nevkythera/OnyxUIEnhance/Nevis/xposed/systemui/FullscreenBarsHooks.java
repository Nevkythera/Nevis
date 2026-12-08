package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.PrefixCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Results;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】全屏模式下收起状态栏（横屏）。
 *
 * 作用域：{@code com.android.systemui}；配置键：{@code fix_fullscreen_collapse_bars}（与 UI 侧 NevisConfig 一致）。
 *
 * <p>来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * <p><b>还原程度：编译级</b> —— jadx 未能反编译的方法仍是占位实现，R8 synthetic
 * lambda 回调由 {@code DispatchHookerA/B} 等编译期桩替代，运行期不会执行原回调逻辑。
 * 按要求许可，变量名（{@code k6}/{@code th2} 等 jadx 生成名）不做全局重命名：同一短名在
 * 不同方法含义不同，机械替换易破坏编译；仅在关键方法内做语义化重命名并补充注释。
 */
public final class FullscreenBarsHooks {
    public static final int $stable = 0;
    private static final String CLS_STATUS_BAR = "com.android.systemui.statusbar.phone.StatusBar";
    public static final FullscreenBarsHooks INSTANCE = new FullscreenBarsHooks();
    private static final String KEY_FIX = "fix_fullscreen_collapse_bars";
    private static final String KEY_MASTER = "master_switch";
    private static final String KEY_POLICY_CONTROL = "policy_control";
    private static final long LOG_THROTTLE_MS = 2000;
    private static final int ORIENTATION_LANDSCAPE = 2;
    private static final int ORIENTATION_PORTRAIT = 1;
    private static final String POLICY_BACKUP_KEY = "original_policy_control";
    private static final String POLICY_BACKUP_PREFS = "nevis_fs_bars_policy_backup";
    private static final String PREFS = "nevis_prefs";
    private static final String TAG = "Nevis.FullscreenBars";
    private static final int WINDOW_STATE_SHOWING = 0;
    private static volatile Drawable baselineBackground;
    private static volatile boolean baselineCaptured;
    private static volatile boolean cleanupDone;
    private static volatile boolean diagLogged;
    private static Field fPanelExpanded;
    private static Field fState;
    private static Field fStatusBarContent;
    private static Field fStatusBarView;
    private static Field fWindowHidden;
    private static Field fWindowState;
    private static volatile long lastLogMs;
    private static volatile String lastWsKey;

    private FullscreenBarsHooks() {
    }

    private final float applyOnyx19Chrome(Object obj) {
        View viewOf = viewOf(obj, fStatusBarView);
        if (viewOf == null) {
            return -1.0f;
        }
        float f6 = intOf(obj, fWindowState, 0) == 0 ? 1.0f : 0.0f;
        try {
            viewOf.setAlpha(f6);
            View viewOf2 = viewOf(obj, fStatusBarContent);
            if (viewOf2 != null) {
                viewOf2.setAlpha(1.0f);
            }
            viewOf.setBackground(baselineBackground);
            return f6;
        } catch (Throwable th) {
            kotlin.ResultKt.createFailure(th);
            return f6;
        }
    }

    private final boolean boolOf(Object obj, Field field, boolean z4) {
        boolean z5 = false;
        Object k6;
        if (field != null) {
            try {
                z5 = field.getBoolean(obj);
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
        } else {
            z5 = z4;
        }
        k6 = Boolean.valueOf(z5);
        Object valueOf = Boolean.valueOf(z4);
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = valueOf;
        }
        return ((Boolean) k6).booleanValue();
    }

    public static /* synthetic */ boolean boolOf$default(FullscreenBarsHooks fullscreenBarsHooks, Object obj, Field field, boolean z4, int i6, Object obj2) {
        if ((i6 & 4) != 0) {
            z4 = false;
        }
        return fullscreenBarsHooks.boolOf(obj, field, z4);
    }

    private final void cleanupPolicyBackup(XposedModule xposedModule, Context context) {
        Object k6;
        Object k7;
        if (cleanupDone || context == null) {
            return;
        }
        cleanupDone = true;
        try {
            try {
                k7 = context.createDeviceProtectedStorageContext();
            } catch (Throwable th) {
                k7 = kotlin.ResultKt.createFailure(th);
            }
            if (k7 instanceof kotlin.Result.Failure) {
                k7 = context;
            }
            SharedPreferences sharedPreferences = ((Context) k7).getSharedPreferences(POLICY_BACKUP_PREFS, 0);
            String string = sharedPreferences.getString(POLICY_BACKUP_KEY, null);
            String string2 = Settings.Global.getString(context.getContentResolver(), KEY_POLICY_CONTROL);
            if (string != null) {
                Settings.Global.putString(context.getContentResolver(), KEY_POLICY_CONTROL, string);
                sharedPreferences.edit().remove(POLICY_BACKUP_KEY).apply();
                diagW(xposedModule, "event=fs_bars_policy result=backup_restored from='" + string2 + "' to='" + string + "'");
            } else {
                diagW(xposedModule, "event=fs_bars_policy result=readonly value='" + string2 + "' immersive_mode=" + ((string2 == null || !PrefixCompat.j0(string2, "immersive.", false)) ? "OFF" : "ON"));
            }
            k6 = kotlin.Unit.INSTANCE;
        } catch (Throwable th2) {
            k6 = kotlin.ResultKt.createFailure(th2);
        }
        Throwable a2 = Results.exceptionOrNull(k6);
        if (a2 != null) {
            INSTANCE.diagW(xposedModule, "event=fs_bars_policy result=error msg=" + a2.getClass().getSimpleName() + ":" + a2.getMessage());
        }
    }

    private final void diagW(XposedModule xposedModule, String str) {
        Log.w(TAG, str);
        HookLog.INSTANCE.w(xposedModule, TAG, str);
    }

    private final void ensureBaseline(View view) {
        if (baselineCaptured) {
            return;
        }
        baselineCaptured = true;
        baselineBackground = view.getBackground();
    }

    /* JADX WARN: Code restructure failed: missing block: B:21:0x0029, code lost:
    
        return null;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /** 沿继承链查找声明字段并 setAccessible(true)（原包 smali 还原）。 */
    private final Field findField(Class<?> startClass, String fieldName) {
        Class<?> cursor = startClass;
        while (cursor != null && !cursor.equals(Object.class)) {
            try {
                Field found = cursor.getDeclaredField(fieldName);
                found.setAccessible(true);
                return found;
            } catch (Throwable ignored) {
                // 继续向父类查找。
            }
            cursor = cursor.getSuperclass();
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$4(XposedModule xposedModule, XposedInterface.Chain chain) throws Throwable {
        String str;
        Object k6;
        Checks.f(chain, "chain");
        Object thisObject = chain.getThisObject();
        View viewOf = thisObject != null ? INSTANCE.viewOf(thisObject, fStatusBarView) : null;
        if (viewOf != null) {
            FullscreenBarsHooks fullscreenBarsHooks = INSTANCE;
            try {
                k6 = viewOf.getContext();
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
            fullscreenBarsHooks.cleanupPolicyBackup(xposedModule, (Context) (k6 instanceof kotlin.Result.Failure ? null : k6));
        }
        List args = chain.getArgs();
        Checks.e(args, "getArgs(...)");
        Object n02 = ListCompat.n0(args, 0);
        Object n03 = ListCompat.n0(args, 1);
        Object n04 = ListCompat.n0(args, 2);
        if (viewOf != null) {
            FullscreenBarsHooks fullscreenBarsHooks2 = INSTANCE;
            str = fullscreenBarsHooks2.orientationName(fullscreenBarsHooks2.orientationOf(viewOf));
        } else {
            str = "unknown";
        }
        String str2 = str;
        boolean boolOf$default = thisObject != null ? boolOf$default(INSTANCE, thisObject, fWindowHidden, false, 4, null) : false;
        int intOf = thisObject != null ? INSTANCE.intOf(thisObject, fWindowState, 0) : -1;
        boolean z4 = boolOf$default;
        FullscreenBarsHooks fullscreenBarsHooks3 = INSTANCE;
        boolean switchOn = fullscreenBarsHooks3.switchOn(xposedModule);
        String str3 = n02 + "|" + n03 + "|" + n04 + "|" + str2 + "|" + z4 + "|" + intOf + "|" + switchOn;
        if (!Checks.b(str3, lastWsKey)) {
            lastWsKey = str3;
            fullscreenBarsHooks3.diagW(xposedModule, "event=fs_bars_ws display=" + n02 + " window=" + n03 + " state=" + n04 + " orient=" + str2 + " hiddenBefore=" + z4 + " windowStateBefore=" + intOf + " enabled=" + switchOn);
        }
        if (!switchOn || thisObject == null || viewOf == null) {
            return chain.proceed();
        }
        fullscreenBarsHooks3.ensureBaseline(viewOf);
        fullscreenBarsHooks3.logDiagOnce(xposedModule, thisObject, viewOf);
        Object proceed = chain.proceed();
        float applyOnyx19Chrome = fullscreenBarsHooks3.applyOnyx19Chrome(thisObject);
        fullscreenBarsHooks3.logThrottled(xposedModule, "event=fs_bars_apply src=setWindowState windowState=" + intOf$default(fullscreenBarsHooks3, thisObject, fWindowState, 0, 4, null) + " hidden=" + boolOf$default(fullscreenBarsHooks3, thisObject, fWindowHidden, false, 4, null) + " expanded=" + boolOf$default(fullscreenBarsHooks3, thisObject, fPanelExpanded, false, 4, null) + " state=" + intOf$default(fullscreenBarsHooks3, thisObject, fState, 0, 4, null) + " orient=" + str2 + " alpha=" + applyOnyx19Chrome);
        return proceed;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$5(XposedModule xposedModule, XposedInterface.Chain chain) throws Throwable {
        Object k6;
        Checks.f(chain, "chain");
        FullscreenBarsHooks fullscreenBarsHooks = INSTANCE;
        if (!fullscreenBarsHooks.switchOn(xposedModule)) {
            return chain.proceed();
        }
        Object thisObject = chain.getThisObject();
        if (thisObject == null) {
            return chain.proceed();
        }
        View viewOf = fullscreenBarsHooks.viewOf(thisObject, fStatusBarView);
        if (viewOf == null) {
            return chain.proceed();
        }
        try {
            k6 = viewOf.getContext();
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        fullscreenBarsHooks.cleanupPolicyBackup(xposedModule, (Context) k6);
        FullscreenBarsHooks fullscreenBarsHooks2 = INSTANCE;
        fullscreenBarsHooks2.ensureBaseline(viewOf);
        fullscreenBarsHooks2.logDiagOnce(xposedModule, thisObject, viewOf);
        List args = chain.getArgs();
        Checks.e(args, "getArgs(...)");
        Object n02 = ListCompat.n0(args, 0);
        Object proceed = chain.proceed();
        float applyOnyx19Chrome = fullscreenBarsHooks2.applyOnyx19Chrome(thisObject);
        fullscreenBarsHooks2.logThrottled(xposedModule, "event=fs_bars_panel expanded=" + n02 + " windowState=" + intOf$default(fullscreenBarsHooks2, thisObject, fWindowState, 0, 4, null) + " hidden=" + boolOf$default(fullscreenBarsHooks2, thisObject, fWindowHidden, false, 4, null) + " orient=" + fullscreenBarsHooks2.orientationName(fullscreenBarsHooks2.orientationOf(viewOf)) + " alpha=" + applyOnyx19Chrome);
        return proceed;
    }

    private final int intOf(Object obj, Field field, int i6) {
        int i7 = 0;
        Object k6;
        if (field != null) {
            try {
                i7 = field.getInt(obj);
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
        } else {
            i7 = i6;
        }
        k6 = Integer.valueOf(i7);
        Object valueOf = Integer.valueOf(i6);
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = valueOf;
        }
        return ((Number) k6).intValue();
    }

    public static /* synthetic */ int intOf$default(FullscreenBarsHooks fullscreenBarsHooks, Object obj, Field field, int i6, int i7, Object obj2) {
        if ((i7 & 4) != 0) {
            i6 = 0;
        }
        return fullscreenBarsHooks.intOf(obj, field, i6);
    }

    private final void logDiagOnce(XposedModule xposedModule, Object obj, View view) {
        if (diagLogged) {
            return;
        }
        diagLogged = true;
        diagW(xposedModule, "event=fs_bars_diag enabled=" + switchOn(xposedModule) + " orient=" + orientationName(orientationOf(view)) + " windowState=" + intOf$default(this, obj, fWindowState, 0, 4, null) + " hidden=" + boolOf$default(this, obj, fWindowHidden, false, 4, null) + " panelExpanded=" + boolOf$default(this, obj, fPanelExpanded, false, 4, null) + " state=" + intOf$default(this, obj, fState, 0, 4, null));
    }

    private final void logThrottled(XposedModule xposedModule, String str) {
        long elapsedRealtime = SystemClock.elapsedRealtime();
        if (elapsedRealtime - lastLogMs < LOG_THROTTLE_MS) {
            return;
        }
        lastLogMs = elapsedRealtime;
        HookLog.INSTANCE.i(xposedModule, TAG, str);
    }

    private final String orientationName(int i6) {
        if (i6 == 1) {
            return "portrait";
        }
        if (i6 == 2) {
            return "landscape";
        }
        return "unknown(" + i6 + ")";
    }

    private final int orientationOf(View view) {
        Object k6;
        try {
            k6 = Integer.valueOf(view.getResources().getConfiguration().orientation);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = 0;
        }
        return ((Number) k6).intValue();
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
        if (hookConfigCache2.contains("fix_fullscreen_collapse_bars")) {
            return hookConfigCache2.getBoolean("fix_fullscreen_collapse_bars", false);
        }
        try {
            k7 = Boolean.valueOf(xposedModule.getRemotePreferences("nevis_prefs").getBoolean("fix_fullscreen_collapse_bars", false));
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        Object obj2 = Boolean.FALSE;
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = obj2;
        }
        return ((Boolean) k7).booleanValue();
    }

    private final Context systemUiContext() {
        Object k6;
        try {
            Object invoke = Class.forName("android.app.ActivityThread").getMethod("currentApplication", null).invoke(null, null);
            k6 = invoke instanceof Context ? (Context) invoke : null;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        return (Context) (k6 instanceof kotlin.Result.Failure ? null : k6);
    }

    private final View viewOf(Object obj, Field field) {
        Object k6;
        if (field == null) {
            return null;
        }
        try {
            Object obj2 = field.get(obj);
            k6 = obj2 instanceof View ? (View) obj2 : null;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        return (View) (k6 instanceof kotlin.Result.Failure ? null : k6);
    }

    public final void install(XposedModule module, ClassLoader cl) {
        Object k6;
        Object k7;
        Object k8;
        Checks.f(module, "module");
        Checks.f(cl, "cl");
        try {
            k6 = cl.loadClass(CLS_STATUS_BAR);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        Class<?> cls = (Class) k6;
        if (cls == null) {
            diagW(module, "event=fs_bars_install result=skip reason=class_not_found cls=com.android.systemui.statusbar.phone.StatusBar");
            return;
        }
        fStatusBarView = findField(cls, "mStatusBarView");
        fStatusBarContent = findField(cls, "mStatusBarContent");
        fWindowState = findField(cls, "mStatusBarWindowState");
        fWindowHidden = findField(cls, "mStatusBarWindowHidden");
        fPanelExpanded = findField(cls, "mPanelExpanded");
        fState = findField(cls, "mState");
        Field field = fStatusBarView;
        if (field == null || fWindowState == null) {
            diagW(module, "event=fs_bars_install result=skip reason=field_not_found view=" + (field != null) + " state=" + (fWindowState != null) + " content=" + (fStatusBarContent != null));
            return;
        }
        try {
            Class cls2 = Integer.TYPE;
            Checks.c(cls2);
            k7 = cls.getDeclaredMethod("setWindowState", cls2, cls2, cls2);
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = null;
        }
        Method method = (Method) k7;
        try {
            Class cls3 = Boolean.TYPE;
            Checks.c(cls3);
            k8 = cls.getDeclaredMethod("setPanelExpanded", cls3);
        } catch (Throwable th3) {
            k8 = kotlin.ResultKt.createFailure(th3);
        }
        Method method2 = (Method) (k8 instanceof kotlin.Result.Failure ? null : k8);
        if (method == null || method2 == null) {
            diagW(module, "event=fs_bars_install result=skip reason=method_not_found setWindowState=" + (method != null) + " setPanelExpanded=" + (method2 != null));
            return;
        }
        method.setAccessible(true);
        method2.setAccessible(true);
        XposedInterface.HookBuilder priority = module.hook(method).setId("sysui_fs_bars_window_state").setPriority(50);
        XposedInterface.ExceptionMode exceptionMode = XposedInterface.ExceptionMode.DEFAULT;
        priority.setExceptionMode(exceptionMode).intercept(new DispatchHookerA(module, 2));
        module.hook(method2).setId("sysui_fs_bars_panel_expanded").setPriority(50).setExceptionMode(exceptionMode).intercept(new DispatchHookerA(module, 3));
        cleanupPolicyBackup(module, systemUiContext());
        diagW(module, "event=fs_bars_install result=ok targets=setWindowState,setPanelExpanded key=fix_fullscreen_collapse_bars enabled=" + switchOn(module) + " fields(view=" + (fStatusBarView != null) + ",state=" + (fWindowState != null) + ",content=" + (fStatusBarContent != null) + ",hidden=" + (fWindowHidden != null) + ",expanded=" + (fPanelExpanded != null) + ",state2=" + (fState != null) + ")");
    }
}

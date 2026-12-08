package com.Nevkythera.OnyxUIEnhance.Nevis.xposed;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog;
import androidx.compose.runtime.ComposerKt;
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.PrefixCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.LeashListSingleton;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerB;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.FieldRef;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.HashCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.MathCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Results;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.SchedRunnable;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
public final class FrameworkShadeSinkHooks {
    public static final int $stable = 0;
    private static final long BROADCAST_FRESH_MS = 350;
    private static final String CLS_APP_TRANSITION = "com.android.server.wm.AppTransition";
    private static final String CLS_AR = "com.android.server.wm.ActivityRecord";
    private static final String CLS_CONFIG = "com.android.server.wm.ConfigurationContainer";
    private static final String CLS_CONSUMER = "java.util.function.Consumer";
    private static final String CLS_DC = "com.android.server.wm.DisplayContent";
    private static final String CLS_SC = "android.view.SurfaceControl";
    private static final String CLS_SESSION = "com.android.server.wm.Session";
    private static final String CLS_TX = "android.view.SurfaceControl$Transaction";
    private static final String CLS_WC = "com.android.server.wm.WindowContainer";
    private static final String CLS_WMS = "com.android.server.wm.WindowManagerService";
    private static final String CLS_WS = "com.android.server.wm.WindowState";
    private static final long CONFIG_CACHE_MS = 500;
    private static final long DISPLAY_CACHE_MS = 3000;
    public static final FrameworkShadeSinkHooks INSTANCE = new FrameworkShadeSinkHooks();
    private static final long LEASH_CACHE_MS = 500;
    private static final long LOG_THROTTLE_MS = 3000;
    private static final float MIN_SCALE = 0.7f;
    private static final long RESET_WATCHDOG_MS = 520;
    private static final String TAG = "Nevis.ShadeSink.Fw";
    private static final AtomicBoolean applyPending;
    private static volatile long configMs;
    private static volatile float displayH;
    private static volatile long displayMs;
    private static volatile float displayW;
    private static volatile boolean enabledCache;
    private static volatile boolean everBroadcast;
    private static Field fAppTransition;
    private static Field fRecentsAnim;
    private static Field fWindowMap;
    private static volatile int factorCache;
    private static volatile boolean installed;
    private static volatile long lastBroadcastMs;
    private static volatile List<Leash> lastLeashes;
    private static volatile long lastLogMs;
    /** 206：广播接收日志独立节流器，避免与 applySink 的 yield/applied 抢同一个 3s 窗口。 */
    private static volatile long lastRecvLogMs;
    private static volatile List<Leash> leashCache;
    private static volatile long leashCacheMs;
    private static Method mAppTransitionRunning;
    private static Method mApply;
    private static Method mForAllActivities;
    private static Method mGetBounds;
    private static Method mGetDefaultDisplay;
    private static Method mGetOwningPackage;
    private static Method mGetSurfaceControl;
    private static Method mGetTask;
    private static Method mIsVisible;
    private static Method mSetMatrix;
    private static Method mSetPosition;
    private static volatile Handler mainHandler;
    private static volatile XposedModule moduleRef;
    private static volatile boolean pkgFilterAvailable;
    private static volatile SharedPreferences prefsCache;
    private static volatile boolean receiverInstalled;
    /** 广播注册重试次数：开机早期 Application/AMS 未就绪，需要延迟重试。 */
    private static volatile int receiverAttempts;
    private static final AtomicBoolean resetPending;
    private static final ConcurrentHashMap<Object, Boolean> tokenOwner;
    private static Constructor<?> txCtor;
    private static volatile Object wmsRef;
    private static volatile boolean yielding;
    /** 动画标志连续为真的起始时刻；为 0 表示上一次判定为「未动画」。 */
    private static volatile long animatingSinceMs;
    /** 本次连续为真期间是否已经打过「忽略卡死标志」的日志，避免刷屏。 */
    private static volatile boolean animStuckLogged;
    /** 最近一次判定为「在动画」的来源，仅用于日志定位（recents / app_transition）。 */
    private static volatile String animReason;
    /**
     * 动画标志连续为真的上限。真实窗口过渡通常 < 1s；超过该值仍为真，
     * 说明是 ROM 把标志位卡住了（本项目实测：用过一次最近任务后永久为真），
     * 此时必须忽略它继续下沉，否则缩放一次都不会下发。
     */
    private static final long ANIM_STUCK_RELEASE_MS = 2000;

    /* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
    public static final class Leash {

        /* renamed from: h, reason: collision with root package name */
        private final int f1821h;
        private final Object sc;

        /* renamed from: w, reason: collision with root package name */
        private final int f1822w;

        public Leash(Object sc, int i6, int i7) {
            Checks.f(sc, "sc");
            this.sc = sc;
            this.f1822w = i6;
            this.f1821h = i7;
        }

        public static /* synthetic */ Leash copy$default(Leash leash, Object obj, int i6, int i7, int i8, Object obj2) {
            if ((i8 & 1) != 0) {
                obj = leash.sc;
            }
            if ((i8 & 2) != 0) {
                i6 = leash.f1822w;
            }
            if ((i8 & 4) != 0) {
                i7 = leash.f1821h;
            }
            return leash.copy(obj, i6, i7);
        }

        public final Object component1() {
            return this.sc;
        }

        public final int component2() {
            return this.f1822w;
        }

        public final int component3() {
            return this.f1821h;
        }

        public final Leash copy(Object sc, int i6, int i7) {
            Checks.f(sc, "sc");
            return new Leash(sc, i6, i7);
        }

        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Leash)) {
                return false;
            }
            Leash leash = (Leash) obj;
            return Checks.b(this.sc, leash.sc) && this.f1822w == leash.f1822w && this.f1821h == leash.f1821h;
        }

        public final int getH() {
            return this.f1821h;
        }

        public final Object getSc() {
            return this.sc;
        }

        public final int getW() {
            return this.f1822w;
        }

        public int hashCode() {
            return Integer.hashCode(this.f1821h) + HashCompat.b(this.f1822w, this.sc.hashCode() * 31, 31);
        }

        public String toString() {
            return "Leash(sc=" + this.sc + ", w=" + this.f1822w + ", h=" + this.f1821h + ")";
        }
    }

    static {
        LeashListSingleton sVar = LeashListSingleton.f8836d;
        lastLeashes = sVar;
        factorCache = 100;
        leashCache = sVar;
        tokenOwner = new ConcurrentHashMap<>();
        applyPending = new AtomicBoolean(false);
        resetPending = new AtomicBoolean(false);
    }

    private FrameworkShadeSinkHooks() {
    }

    /**
     * 判断这次 zoom token 是否该由本模块处理（返回 true 表示接受）。
     *
     * <p>语义：
     * <ul>
     *   <li>包名过滤不可用、或 token 为空 → 一律接受；</li>
     *   <li>token 已有缓存结论 → 直接用缓存；</li>
     *   <li>否则用 mWindowMap 反查该 token 所属窗口的包名，若属于桌面
     *       （launcher / quickstep）则拒绝（桌面本身的缩放交给系统做），
     *       结果写进 tokenOwner 缓存（超过 64 条清空重来）。</li>
     * </ul>
     *
     * <p><b>修复（197）</b>：原反编译产物此处是 {@code throw UnsupportedOperationException}
     * 的桩，导致 {@link #onSessionCall} 每次调用都抛异常（被外层 catch 吞掉），
     * 缩放永远不会执行。此处按 smali 逐条还原为可执行实现。
     */
    private final boolean acceptZoomToken(Object wms, Object token) {
        // pkgFilterAvailable 为 false 或 token 为 null：不做过��，直接接受。
        if (!pkgFilterAvailable || token == null) {
            return true;
        }
        Boolean cached = tokenOwner.get(token);
        if (cached != null) {
            return cached.booleanValue();
        }
        String pkg = null;
        try {
            Object windowMap = fWindowMap != null ? fWindowMap.get(wms) : null;
            if (windowMap instanceof java.util.Map) {
                Object windowState = ((java.util.Map<?, ?>) windowMap).get(token);
                if (windowState != null && mGetOwningPackage != null) {
                    Object name = mGetOwningPackage.invoke(windowState, (Object[]) null);
                    if (name instanceof String) {
                        pkg = (String) name;
                    }
                }
            }
        } catch (Throwable ignored) {
            // 反查失败按“接受”处理，不阻断下沉。
        }
        boolean accept = pkg == null || !isLauncherOwner(pkg);
        if (tokenOwner.size() > 64) {
            tokenOwner.clear();
        }
        tokenOwner.put(token, Boolean.valueOf(accept));
        return accept;
    }

    private final void applySink() {
        Object obj;
        List<Leash> list;
        Object k6;
        Object k7;
        LeashListSingleton sVar = LeashListSingleton.f8836d;
        Iterator<Leash> it = null;
        Leash leash = null;
        LeashListSingleton sVar2 = LeashListSingleton.f8836d;
        Float valueOf = Float.valueOf(0.0f);
        long elapsedRealtime = SystemClock.elapsedRealtime();
        refreshConfig(elapsedRealtime);
        boolean z4 = enabledCache;
        float w5 = elapsedRealtime - ShadeAppSinkState.lastProgressMs > 400 ? 0.0f : MathCompat.w(ShadeAppSinkState.progress, 0.0f, 1.0f);
        if ((ShadeAppSinkState.lastAppliedScale != 1.0f || !lastLeashes.isEmpty() || yielding || (z4 && w5 != 0.0f)) && (obj = wmsRef) != null) {
            if (isSystemAnimating(obj)) {
                long nowMs = SystemClock.elapsedRealtime();
                if (animatingSinceMs == 0L) {
                    animatingSinceMs = nowMs;
                }
                long animMs = nowMs - animatingSinceMs;
                if (animMs < ANIM_STUCK_RELEASE_MS) {
                    if (!yielding) {
                        resetToIdentity(lastLeashes);
                        throttledLog("event=shade_sink_fw result=yield reason=window_animation src=" + animReason + " ms=" + animMs);
                    }
                    yielding = true;
                    ShadeAppSinkState.progress = 0.0f;
                    ShadeAppSinkState.lastAppliedScale = 1.0f;
                    lastLeashes = sVar2;
                    invalidateLeashCache();
                    return;
                }
                // 超过阈值仍为真 → ROM 把动画标志卡住了，忽略它继续下沉。
                if (!animStuckLogged) {
                    animStuckLogged = true;
                    NevisLog.w(TAG, "event=shade_sink_fw result=override reason=animation_stuck src=" + animReason + " ms=" + animMs);
                }
            } else {
                animatingSinceMs = 0L;
                animStuckLogged = false;
            }
            boolean z5 = yielding;
            yielding = false;
            if (z5) {
                displayMs = 0L;
            }
            if (!z4 && ShadeAppSinkState.lastAppliedScale == 1.0f && lastLeashes.isEmpty()) {
                return;
            }
            // 倍率百分比约束在 [50, 200]。原反编译产物把字面量 200 误关联成
            // ComposerKt.invocationKey（其值恰为 200），语义无误，此处直接写字面量。
            float x3 = MathCompat.x(factorCache, 50, 200) / 100.0f;
            float w6 = (!z4 || w5 <= 0.0f) ? 1.0f : MathCompat.w(1.0f - ((0.08f * w5) * x3), 0.7f, 1.0f);
            if (w6 != ShadeAppSinkState.lastAppliedScale || z5) {
                if (w6 < 1.0f) {
                    list = collectLeashesCached(obj, elapsedRealtime, z5);
                } else {
                    invalidateLeashCache();
                    list = sVar2;
                }
                List<Leash> merge = merge(list, lastLeashes);
                if (merge.isEmpty()) {
                    // 缩放目标为空：说明没遍历到任何应用窗口 leash（桌面/无活动窗口/
                    // 或被 pkg 过滤掉）。此前是静默 return，导致「有 yield 无 applied」之外
                    // 的第二种无声失败，这里补一条节流日志。
                    throttledLog("event=shade_sink_fw result=skip reason=no_leash scale=" + w6 + " wms=" + (obj != null));
                    ShadeAppSinkState.lastAppliedScale = w6;
                    lastLeashes = sVar2;
                    return;
                }
                try {
                    Constructor<?> constructor = txCtor;
                    k6 = constructor != null ? constructor.newInstance(null) : null;
                } catch (Throwable th) {
                    k6 = kotlin.ResultKt.createFailure(th);
                }
                Object obj2 = k6 instanceof kotlin.Result.Failure ? null : k6;
                if (obj2 == null) {
                    return;
                }
                ensureDisplayMetrics(obj, elapsedRealtime, merge);
                float f6 = displayW / 2.0f;
                float f7 = displayH / 2.0f;
                Iterator<Leash> it2 = merge.iterator();
                while (it2.hasNext()) {
                    Leash next = it2.next();
                    Throwable th;
                    try {
                        Method method = mSetMatrix;
                        if (method != null) {
                            leash = next;
                            sVar = sVar2;
                            try {
                                it = it2;
                                try {
                                    method.invoke(obj2, leash.getSc(), Float.valueOf(w6), valueOf, valueOf, Float.valueOf(w6));
                                } catch (Throwable th2) {
                                    th = th2;
                                    kotlin.ResultKt.createFailure(th);
                                    sVar2 = sVar;
                                    it2 = it;
                                }
                            } catch (Throwable th3) {
                                th = th3;
                                it = it2;
                                kotlin.ResultKt.createFailure(th);
                                sVar2 = sVar;
                                it2 = it;
                            }
                        } else {
                            leash = next;
                            sVar = sVar2;
                            it = it2;
                        }
                        Method method2 = mSetPosition;
                        if (method2 != null) {
                            float f8 = 1.0f - w6;
                            method2.invoke(obj2, leash.getSc(), Float.valueOf(f8 * f6), Float.valueOf(f8 * f7));
                        }
                    } catch (Throwable th4) {
                        th = th4;
                        sVar = sVar2;
                    }
                    sVar2 = sVar;
                    it2 = it;
                }
                LeashListSingleton sVar3 = sVar2;
                try {
                    Method method3 = mApply;
                    k7 = method3 != null ? method3.invoke(obj2, null) : null;
                } catch (Throwable th5) {
                    k7 = kotlin.ResultKt.createFailure(th5);
                }
                Throwable a2 = Results.exceptionOrNull(k7);
                if (a2 != null) {
                    NevisLog.w(TAG, "event=shade_sink_fw_apply result=fail err=" + a2.getClass().getSimpleName() + ":" + a2.getMessage());
                }
                ShadeAppSinkState.lastAppliedScale = w6;
                lastLeashes = w6 < 1.0f ? merge : sVar3;
                if (w6 < 1.0f) {
                    scheduleResetWatchdog();
                }
                throttledLog("event=shade_sink_fw result=applied p=" + w5 + " scale=" + w6 + " factor=" + x3 + " leashes=" + merge.size() + " enabled=" + z4 + " broadcast=" + everBroadcast + " yield_release=" + z5 + " center=" + f6 + "x" + f7);
            }
        }
    }

    private final List<Leash> collectLeashes(Object obj) {
        Object k6;
        Object field = getField(obj, "mRoot");
        if (field != null) {
            final ArrayList arrayList = new ArrayList(8);
            final IdentityHashMap identityHashMap = new IdentityHashMap();
            ClassLoader classLoader = Consumer.class.getClassLoader();
            if (classLoader == null) {
                classLoader = ClassLoader.getSystemClassLoader();
            }
            Object newProxyInstance = Proxy.newProxyInstance(classLoader, new Class[]{Consumer.class}, new InvocationHandler() { // from class: com.Nevkythera.OnyxUIEnhance.Nevis.xposed.g
                @Override // java.lang.reflect.InvocationHandler
                public final Object invoke(Object obj2, Method method, Object[] objArr) {
                    Object collectLeashes$lambda$0;
                    collectLeashes$lambda$0 = FrameworkShadeSinkHooks.collectLeashes$lambda$0(arrayList, identityHashMap, obj2, method, objArr);
                    return collectLeashes$lambda$0;
                }
            });
            Method method = mForAllActivities;
            if (method != null) {
                try {
                    k6 = method.invoke(field, newProxyInstance);
                } catch (Throwable th) {
                    k6 = kotlin.ResultKt.createFailure(th);
                }
                Throwable a2 = Results.exceptionOrNull(k6);
                if (a2 != null) {
                    NevisLog.w(TAG, "event=shade_sink_fw_traverse result=fail err=" + a2.getClass().getSimpleName() + ":" + a2.getMessage());
                }
                return arrayList;
            }
        }
        return LeashListSingleton.f8836d;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object collectLeashes$lambda$0(ArrayList arrayList, IdentityHashMap identityHashMap, Object obj, Method method, Object[] objArr) {
        if (!Checks.b(method.getName(), "accept") || objArr == null || objArr.length == 0) {
            return null;
        }
        try {
            INSTANCE.collectOne(objArr[0], arrayList, identityHashMap);
            return null;
        } catch (Throwable th) {
            kotlin.ResultKt.createFailure(th);
            return null;
        }
    }

    private final List<Leash> collectLeashesCached(Object obj, long j, boolean z4) {
        if (!z4 && !leashCache.isEmpty() && j - leashCacheMs < 500) {
            return leashCache;
        }
        List<Leash> collectLeashes = collectLeashes(obj);
        leashCache = collectLeashes;
        leashCacheMs = j;
        return collectLeashes;
    }

    private final void collectOne(Object obj, List<Leash> list, IdentityHashMap<Object, Boolean> identityHashMap) {
        Object k6;
        Object k7;
        Object k8;
        Object k9;
        if (obj == null || !obj.getClass().getName().equals(CLS_AR)) {
            return;
        }
        try {
            Method method = mIsVisible;
            Object invoke = method != null ? method.invoke(obj, null) : null;
            Boolean bool = invoke instanceof Boolean ? (Boolean) invoke : null;
            k6 = Boolean.valueOf(bool != null ? bool.booleanValue() : true);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Object obj2 = Boolean.TRUE;
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = obj2;
        }
        if (((Boolean) k6).booleanValue()) {
            try {
                Method method2 = mGetTask;
                k7 = method2 != null ? method2.invoke(obj, null) : null;
            } catch (Throwable th2) {
                k7 = kotlin.ResultKt.createFailure(th2);
            }
            if (k7 instanceof kotlin.Result.Failure) {
                k7 = null;
            }
            if (k7 != null) {
                obj = k7;
            }
            try {
                Method method3 = mGetSurfaceControl;
                k8 = method3 != null ? method3.invoke(obj, null) : null;
            } catch (Throwable th3) {
                k8 = kotlin.ResultKt.createFailure(th3);
            }
            if (k8 instanceof kotlin.Result.Failure) {
                k8 = null;
            }
            if (k8 != null && identityHashMap.put(k8, Boolean.TRUE) == null) {
                try {
                    Method method4 = mGetBounds;
                    Object invoke2 = method4 != null ? method4.invoke(obj, null) : null;
                    k9 = invoke2 instanceof Rect ? (Rect) invoke2 : null;
                } catch (Throwable th4) {
                    k9 = kotlin.ResultKt.createFailure(th4);
                }
                Rect rect = (Rect) (k9 instanceof kotlin.Result.Failure ? null : k9);
                list.add(new Leash(k8, rect != null ? rect.width() : 0, rect != null ? rect.height() : 0));
            }
        }
    }

    private final void ensureDisplayMetrics(Object obj, long j, List<Leash> list) {
        Object k6;
        Object k7;
        Integer valueOf;
        if (displayW <= 0.0f || j - displayMs >= 3000) {
            Integer num = null;
            try {
                Method method = mGetDefaultDisplay;
                Object invoke = method != null ? method.invoke(obj, null) : null;
                Method method2 = mGetBounds;
                Object invoke2 = method2 != null ? method2.invoke(invoke, null) : null;
                Rect rect = invoke2 instanceof Rect ? (Rect) invoke2 : null;
                k6 = (rect == null || rect.width() <= 0 || rect.height() <= 0) ? null : new FieldRef(Float.valueOf(rect.width()), Float.valueOf(rect.height()));
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
            if (k6 instanceof kotlin.Result.Failure) {
                k6 = null;
            }
            FieldRef fVar = (FieldRef) k6;
            if (fVar != null) {
                displayW = ((Number) fVar.f8781d).floatValue();
                displayH = ((Number) fVar.f8782e).floatValue();
                displayMs = j;
                return;
            }
            try {
                k7 = Resources.getSystem().getDisplayMetrics();
            } catch (Throwable th2) {
                k7 = kotlin.ResultKt.createFailure(th2);
            }
            if (k7 instanceof kotlin.Result.Failure) {
                k7 = null;
            }
            DisplayMetrics displayMetrics = (DisplayMetrics) k7;
            float f6 = displayMetrics != null ? displayMetrics.widthPixels : 0.0f;
            float f7 = displayMetrics != null ? displayMetrics.heightPixels : 0.0f;
            Iterator<?> it = list.iterator();
            if (it.hasNext()) {
                valueOf = Integer.valueOf(((Leash) it.next()).getW());
                while (it.hasNext()) {
                    Integer valueOf2 = Integer.valueOf(((Leash) it.next()).getW());
                    if (valueOf.compareTo(valueOf2) < 0) {
                        valueOf = valueOf2;
                    }
                }
            } else {
                valueOf = null;
            }
            float intValue = valueOf != null ? valueOf.intValue() : 0.0f;
            Iterator<?> it2 = list.iterator();
            if (it2.hasNext()) {
                num = Integer.valueOf(((Leash) it2.next()).getH());
                while (it2.hasNext()) {
                    Integer valueOf3 = Integer.valueOf(((Leash) it2.next()).getH());
                    if (num.compareTo(valueOf3) < 0) {
                        num = valueOf3;
                    }
                }
            }
            float intValue2 = num != null ? num.intValue() : 0.0f;
            if (f6 <= 0.0f) {
                f6 = intValue;
            }
            displayW = f6;
            if (f7 <= 0.0f) {
                f7 = intValue2;
            }
            displayH = f7;
            displayMs = j;
        }
    }

    private final void ensureWms(Object obj) {
        Object field = getField(obj, "mService");
        if (field == null) {
            return;
        }
        wmsRef = field;
        Object field2 = getField(field, "mH");
        mainHandler = field2 instanceof Handler ? (Handler) field2 : null;
        NevisLog.i(TAG, "event=shade_sink_fw_wms result=ok handler=" + (mainHandler != null));
    }

    private final int factorInt() {
        HookConfigCache hookConfigCache = HookConfigCache.INSTANCE;
        ShadeAppSinkState shadeAppSinkState = ShadeAppSinkState.INSTANCE;
        if (hookConfigCache.contains(shadeAppSinkState.getKEY_FACTOR())) {
            return hookConfigCache.getInt(shadeAppSinkState.getKEY_FACTOR(), 100);
        }
        SharedPreferences remotePrefs = remotePrefs();
        if (remotePrefs != null) {
            return remotePrefs.getInt(shadeAppSinkState.getKEY_FACTOR(), 100);
        }
        return 100;
    }

    /* JADX WARN: Code restructure failed: missing block: B:20:0x0025, code lost:
    
        return null;
     */
    /**
     * 沿继承链查找字段，找不到返回 null（不抛异常）。
     *
     * <p><b>修复（197）</b>：原反编译产物此处是 {@code throw UnsupportedOperationException}
     * 的桩。而 {@link #prepareReflection} 会连续调用本方法 3 次
     * （mRecentsAnimationController / mAppTransition / mWindowMap），
     * 第一次调用即抛异常并跳出整个 try 块，导致后续
     * {@code mGetDefaultDisplay}（屏幕尺寸）、{@code mAppTransitionRunning}、
     * {@code pkgFilterAvailable} 全部未被赋值——这三者正是缩放计算与
     * 动画避让（yield）的前提。此处按 smali 还原为正常实现。
     */
    private final Field findField(Class<?> cls, String name) {
        while (cls != null && !cls.equals(Object.class)) {
            try {
                return cls.getDeclaredField(name);
            } catch (Throwable ignored) {
                // 当前类没有该字段，继续向父类找。
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private final Method findMethod(Class<?> cls, String str, Class<?>... clsArr) {
        Object k6;
        while (true) {
            if (cls == null || cls.equals(Object.class)) {
                break;
            }
            try {
                k6 = cls.getDeclaredMethod(str, (Class[]) Arrays.copyOf(clsArr, clsArr.length));
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
            Method method = (Method) (k6 instanceof kotlin.Result.Failure ? null : k6);
            if (method != null) {
                return method;
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private final Object getField(Object obj, String str) {
        Object k6;
        Object k7;
        for (Class<?> cls = obj.getClass(); cls != null && !cls.equals(Object.class); cls = cls.getSuperclass()) {
            try {
                k6 = cls.getDeclaredField(str);
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
            if (k6 instanceof kotlin.Result.Failure) {
                k6 = null;
            }
            Field field = (Field) k6;
            if (field != null) {
                field.setAccessible(true);
                try {
                    k7 = field.get(obj);
                } catch (Throwable th2) {
                    k7 = kotlin.ResultKt.createFailure(th2);
                }
                if (k7 instanceof kotlin.Result.Failure) {
                    return null;
                }
                return k7;
            }
        }
        return null;
    }

    private final void installReceiver(XposedModule xposedModule) {
        if (receiverInstalled) {
            return;
        }
        // 205：成功注册后才置 true，失败/无 Context 时安排延迟重试，
        // 避免开机早期 Application 尚未就绪导致广播通道永久失效。
        receiverAttempts++;
        // 本机 ROM 上 ActivityThread.getSystemContext() 返回的 Context 其 IActivityManager 代理为
        // null，调用 registerReceiver 会 NPE（见 FrameworkImmersive 的 fw_immersive_receiver fail）。
        // 因此优先用 Application Context（system_server 的 Application 持有有效 AMS 引用），
        // 失败再退回 system context。
        Context ctx = null;
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            try {
                Method mApp = at.getDeclaredMethod("currentApplication", (Class[]) null);
                mApp.setAccessible(true);
                Object app = mApp.invoke(null, (Object[]) null);
                if (app instanceof Context) {
                    ctx = ((Context) app).getApplicationContext();
                }
            } catch (Throwable th) {
                NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=app_ctx_lookup", th);
            }
            if (ctx == null) {
                Method mSys = at.getDeclaredMethod("getSystemContext", (Class[]) null);
                mSys.setAccessible(true);
                Object atInst = at.getDeclaredMethod("currentActivityThread", (Class[]) null).invoke(null, (Object[]) null);
                Object sc = mSys.invoke(atInst, (Object[]) null);
                if (sc instanceof Context) {
                    ctx = (Context) sc;
                }
            }
        } catch (Throwable th) {
            NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=ctx_lookup", th);
        }
        if (ctx == null) {
            NevisLog.w(TAG, "event=shade_sink_fw_recv result=retry reason=no_context attempt=" + receiverAttempts);
            retryReceiver(xposedModule);
            return;
        }
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(XposedRepo.ACTION_SYNC_CONFIG);
        intentFilter.addAction(ShadeAppSinkState.ACTION_PROGRESS);
        BroadcastReceiver recv = new BroadcastReceiver() { // from class: com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkShadeSinkHooks$installReceiver$1$1
            @Override // android.content.BroadcastReceiver
            public void onReceive(Context c2, Intent intent) {
                Object k7;
                Bundle bundleExtra;
                Checks.f(c2, "c");
                Checks.f(intent, "intent");
                FrameworkShadeSinkHooks frameworkShadeSinkHooks = FrameworkShadeSinkHooks.this;
                try {
                    String action = intent.getAction();
                    if (action != null) {
                        int hashCode = action.hashCode();
                        if (hashCode != 122204258) {
                            if (hashCode == 1387469089 && action.equals(XposedRepo.ACTION_SYNC_CONFIG) && (bundleExtra = intent.getBundleExtra(XposedRepo.EXTRA_KV)) != null && !bundleExtra.isEmpty()) {
                                HookConfigCache.INSTANCE.apply(bundleExtra);
                                FrameworkShadeSinkHooks.configMs = 0L;
                            }
                        } else if (action.equals(ShadeAppSinkState.ACTION_PROGRESS)) {
                            FrameworkShadeSinkHooks.everBroadcast = true;
                            FrameworkShadeSinkHooks.lastBroadcastMs = SystemClock.elapsedRealtime();
                            float p = intent.getFloatExtra(ShadeAppSinkState.EXTRA_PROGRESS, 0.0f);
                            ShadeAppSinkState.INSTANCE.noteProgress(p);
                            frameworkShadeSinkHooks.scheduleApply();
                            // 【206】接收端可见性：205 完全无接收日志，无法区分「广播没发出」
                            // 与「广播收到但被 yield 吞掉」。用独立节流器打，不与 applySink 抢窗口。
                            FrameworkShadeSinkHooks.INSTANCE.throttledRecvLog(
                                    "event=shade_sink_fw_receive result=ok p=" + p
                                            + " enabled=" + FrameworkShadeSinkHooks.enabledCache);
                        }
                    }
                    k7 = kotlin.Unit.INSTANCE;
                } catch (Throwable th2) {
                    k7 = kotlin.ResultKt.createFailure(th2);
                }
                Throwable a2 = Results.exceptionOrNull(k7);
                if (a2 != null) {
                    NevisLog.w("Nevis.ShadeSink.Fw", "event=shade_sink_fw_receive result=fail err=".concat(a2.getClass().getSimpleName()));
                }
            }
        };
        try {
            ctx.registerReceiver(recv, intentFilter);
            receiverInstalled = true;
            ctx.sendBroadcast(new Intent(XposedRepo.ACTION_SYNC_REQUEST).setPackage("com.Nevkythera.OnyxUIEnhance.Nevis"));
            NevisLog.i(TAG, "event=shade_sink_fw_sync result=installed src=application attempt=" + receiverAttempts);
        } catch (Throwable th) {
            NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=register_primary attempt=" + receiverAttempts, th);
            // 【206 / 按原 0.2.47 收敛】fallback 改回原包的
            // ActivityThread.currentActivityThread().getSystemContext() 路径。
            // 205 的 fallback 仍取 currentApplication()，与 primary 是同一个 Context，
            // 必然一起 NPE —— 132939 日志里 register_primary / register_fallback 双双报
            // 「IActivityManager.registerReceiverWithFeature on a null object reference」即此。
            // 双路径互斥后，注册失败立即试 system context，仍失败才交给 500ms 延迟重试
            // （205 的 attempt=2 已证明开机稍晚 AMS 就绪后能注册成功）。
            Context sys = null;
            try {
                Class<?> at = Class.forName("android.app.ActivityThread");
                Method mThread = at.getDeclaredMethod("currentActivityThread", (Class[]) null);
                mThread.setAccessible(true);
                Object thread = mThread.invoke(null, (Object[]) null);
                Method mCtx = at.getDeclaredMethod("getSystemContext", (Class[]) null);
                mCtx.setAccessible(true);
                Object sc = mCtx.invoke(thread, (Object[]) null);
                if (sc instanceof Context) {
                    sys = (Context) sc;
                }
            } catch (Throwable ignored) {
                sys = null;
            }
            if (sys == null) {
                retryReceiver(xposedModule);
                return;
            }
            try {
                sys.registerReceiver(recv, intentFilter);
                receiverInstalled = true;
                sys.sendBroadcast(new Intent(XposedRepo.ACTION_SYNC_REQUEST).setPackage("com.Nevkythera.OnyxUIEnhance.Nevis"));
                NevisLog.i(TAG, "event=shade_sink_fw_sync result=installed src=system_context attempt=" + receiverAttempts);
            } catch (Throwable th2) {
                NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=register_system attempt=" + receiverAttempts, th2);
                retryReceiver(xposedModule);
            }
        }
    }

    /** 开机早期注册失败的延迟重试（最多 20 次 / 10 秒），成功后不再重试。 */
    private void retryReceiver(final XposedModule module) {
        if (receiverInstalled || receiverAttempts >= 20) {
            if (!receiverInstalled) {
                NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=retries_exhausted attempt=" + receiverAttempts);
            }
            return;
        }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!receiverInstalled) {
                    INSTANCE.installReceiver(module);
                }
            }
        }, 500L);
    }

    /* JADX WARN: Multi-variable type inference failed */
    private final void installSessionHook(XposedModule xposedModule, ClassLoader classLoader) {
        Object k6;
        Object k7;
        Object k8;
        try {
            k6 = classLoader.loadClass(CLS_SESSION);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        Class cls = (Class) k6;
        if (cls == null) {
            NevisLog.w(TAG, "event=shade_sink_fw_hook result=skip reason=session_class_missing");
            return;
        }
        Class[] clsArr = new Class[2];
        try {
            k7 = classLoader.loadClass("android.os.IBinder");
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = IBinder.class;
        }
        Checks.e(k7, "getOrDefault(...)");
        clsArr[0] = (Class) k7;
        Class TYPE = Float.TYPE;
        Checks.e(TYPE, "TYPE");
        clsArr[1] = TYPE;
        Method findMethod = findMethod(cls, "setWallpaperZoomOut", clsArr);
        if (findMethod == null) {
            NevisLog.w(TAG, "event=shade_sink_fw_hook result=skip reason=method_not_found");
            return;
        }
        findMethod.setAccessible(true);
        try {
            xposedModule.hook(findMethod).setId("shade_sink_session_zoom").setPriority(50).setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH).intercept(new DispatchHookerB(1, this));
            k8 = Integer.valueOf(NevisLog.i(TAG, "event=shade_sink_fw_hook result=ok target=Session#setWallpaperZoomOut"));
        } catch (Throwable th3) {
            k8 = kotlin.ResultKt.createFailure(th3);
        }
        Throwable a2 = Results.exceptionOrNull(k8);
        if (a2 != null) {
            NevisLog.w(TAG, "event=shade_sink_fw_hook result=fail err=" + a2.getClass().getSimpleName() + ":" + a2.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object installSessionHook$lambda$4$0(FrameworkShadeSinkHooks frameworkShadeSinkHooks, XposedInterface.Chain chain) {
        Checks.f(chain, "chain");
        List args = chain.getArgs();
        Checks.e(args, "getArgs(...)");
        Object n02 = ListCompat.n0(args, 0);
        List args2 = chain.getArgs();
        Checks.e(args2, "getArgs(...)");
        Object n03 = ListCompat.n0(args2, 1);
        Float f6 = n03 instanceof Float ? (Float) n03 : null;
        float floatValue = f6 != null ? f6.floatValue() : 0.0f;
        Object proceed;
        try {
            proceed = chain.proceed();
        } catch (Throwable th) {
            proceed = null;
        }
        try {
            frameworkShadeSinkHooks.onSessionCall(chain.getThisObject(), n02, floatValue);
            return proceed;
        } catch (Throwable th) {
            kotlin.ResultKt.createFailure(th);
            return proceed;
        }
    }

    /**
     * ★ v239：消除「非保护广播」日志风暴，同时保留广播进度通道。
     *
     * <p>AMS.checkBroadcastFromSystem() 对系统进程发出的、不在 protected-broadcasts
     * 白名单里的广播，会 Slog.w 并 new Throwable() 抓栈。SystemUI 下拉时每帧一条
     * ACTION_PROGRESS（约 60 次/秒），栈回溯 + logcat 写入正是 0.2.96「极大卡顿 +
     * 日志刷屏」（Sending non-protected broadcast ... SHADE_SINK_PROGRESS）的根因。
     *
     * <p>按名字遍历重载 hook 该方法（兼容不同 ROM 的参数签名）：仅当本次检查的
     * action 是 ACTION_PROGRESS 时跳过原实现 —— 它本就只打日志、不改变广播投递；
     * 其余全部 chain.proceed()。找不到方法 / hook 失败时静默降级：进度通道与下沉
     * 功能完全不受影响，只是日志仍在，可据实机日志再迭代。
     */
    private final void installBroadcastCheckHook(XposedModule module, ClassLoader cl) {
        try {
            Class<?> ams = cl.loadClass("com.android.server.am.ActivityManagerService");
            Method target = null;
            for (Method m : ams.getDeclaredMethods()) {
                if ("checkBroadcastFromSystem".equals(m.getName())) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                NevisLog.w(TAG, "event=shade_sink_fw_ams_hook result=skip reason=method_not_found");
                return;
            }
            target.setAccessible(true);
            module.hook(target)
                    .setId("shade_sink_skip_ams_broadcast_check")
                    .setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            try {
                                List<Object> args = chain.getArgs();
                                // 不同 ROM 签名可能是 (Intent, int, String) 或 (String, int, ...)，
                                // 因此遍历全部参数匹配 action，而不是只认 args[0]。
                                for (Object a : args) {
                                    if (a instanceof Intent
                                            && ShadeAppSinkState.ACTION_PROGRESS.equals(((Intent) a).getAction())) {
                                        return null;
                                    }
                                    if (a instanceof String
                                            && ShadeAppSinkState.ACTION_PROGRESS.equals(a)) {
                                        return null;
                                    }
                                }
                            } catch (Throwable ignored) {
                                // 判断失败一律走原路径，绝不吞掉 AMS 对其他广播的正常检查
                            }
                            return chain.proceed();
                        }
                    });
            NevisLog.i(TAG, "event=shade_sink_fw_ams_hook result=ok target="
                    + target.getName() + " sig=" + Arrays.toString(target.getParameterTypes()));
        } catch (Throwable t) {
            NevisLog.w(TAG, "event=shade_sink_fw_ams_hook result=fail err="
                    + t.getClass().getSimpleName() + ":" + t.getMessage());
        }
    }

    private final void invalidateLeashCache() {
        leashCache = LeashListSingleton.f8836d;
        leashCacheMs = 0L;
    }

    private final boolean isLauncherOwner(String str) {
        return PrefixCompat.j0(str, "launcher", true) || PrefixCompat.j0(str, "quickstep", true);
    }

    /**
     * 系统是否正在做「会接管窗口合成」的动画——此类动画期间必须放弃我们的缩放，
     * 否则会和系统动画抢同一个 SurfaceControl 事务，导致跳帧或画面撕裂。
     *
     * <p><b>修复（198）</b>：原实现把 {@code mRecentsAnimationController != null}
     * 直接判为「正在动画」。这是错的：该字段在最近任务控制器**存活期间始终非 null**
     * （WMS 只在动画结束回调里才置空，部分 ROM 甚至长期驻留），于是一旦系统跑过一次
     * 最近任务动画，本方法就永远返回 true，{@code applySink} 每次都在 yield 分支返回，
     * 缩放**一次都不会下发**。实测日志即为此形：只有
     * {@code result=yield reason=window_animation}，从无 {@code applied}。
     *
     * <p>改为读取控制器自身的动画状态：先试 {@code isAnimating()}，再退到
     * {@code mCanceled == false && mPendingStart == false} 的组合判断；
     * 两者都拿不到时**按未动画处理**（宁可尝试缩放，也不永久放弃）。
     */
    private final boolean isSystemAnimating(Object wms) {
        // 判据 1：最近任务动画是否真的在播。
        Object controller = null;
        try {
            controller = fRecentsAnim != null ? fRecentsAnim.get(wms) : null;
        } catch (Throwable ignored) {
            controller = null;
        }
        if (controller != null && recentsControllerAnimating(controller)) {
            animReason = "recents";
            return true;
        }
        // 【206 修复 / 按原 0.2.47 收敛】不再把 AppTransition.isRunning() 当作让位判据。
        //
        // 205 实机日志（LSPosed_20261112_132939）铁证：
        //   event=shade_sink_fw result=yield reason=window_animation src=app_transition ms=0
        // 且整段日志零 result=applied。QS 下拉时通知阴影窗口自身的出现/位移会让
        // AppTransition 处于非 IDLE，isRunning() 恒为 true；把「桌面动画 > 缩放动画」
        // 实现成这个宽判据，等于把「QS 下拉自己」也判成桌面动画，于是每一帧进度都被
        // yield 分支拦截并清零 progress，缩放一次都下发不出去。
        //
        // 原包 smali 里虽也读 isRunning()，但其让位主要用于最近任务/手势动画；
        // 设计要求的「桌面动画」语义由上面的 RecentsAnimationController 精确覆盖。
        // 这里删掉宽判据，保留 2 秒卡死保险，避免 QS 自触发的过渡误伤。
        animReason = "none";
        return false;
    }

    /**
     * 判断 RecentsAnimationController 是否**正在动画**（而非仅仅存在）。
     *
     * <p>优先调用 {@code isAnimating()}（AOSP 有该方法）；没有则退化为
     * 「未取消且已启动」——{@code mPendingStart=true} 表示还在等首帧、尚未接管合成，
     * {@code mCanceled=true} 表示正在收尾，这两种都不该阻塞我们的缩放。
     * 全部取不到时返回 false（不阻塞）。
     */
    private final boolean recentsControllerAnimating(Object controller) {
        try {
            Method m = findMethod(controller.getClass(), "isAnimating", new Class[0]);
            if (m != null) {
                m.setAccessible(true);
                Object r = m.invoke(controller, (Object[]) null);
                if (r instanceof Boolean) {
                    return ((Boolean) r).booleanValue();
                }
            }
        } catch (Throwable ignored) {
            // 回退到字段判断。
        }
        try {
            Field fCanceled = findField(controller.getClass(), "mCanceled");
            Field fPendingStart = findField(controller.getClass(), "mPendingStart");
            if (fCanceled == null && fPendingStart == null) {
                return false;
            }
            boolean canceled = false;
            if (fCanceled != null) {
                fCanceled.setAccessible(true);
                Object v = fCanceled.get(controller);
                canceled = v instanceof Boolean && ((Boolean) v).booleanValue();
            }
            if (canceled) {
                return false;
            }
            if (fPendingStart != null) {
                fPendingStart.setAccessible(true);
                Object v = fPendingStart.get(controller);
                // mPendingStart=true 表示动画已排期未启动 → 仍算在动画。
                // mPendingStart=false 时动画可能已经开始、也可能早已结束；控制器对象在
                // 部分 ROM 上会长期驻留不复位，取不到 isAnimating() 时若按「在动画」
                // 处理会永久放弃缩放（本项目 197 的实机日志即此现象）。这里按未动画处理。
                return v instanceof Boolean && ((Boolean) v).booleanValue();
            }
            // 既没有 isAnimating() 也没有 mPendingStart：无法判断，按未动画处理。
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private final List<Leash> merge(List<Leash> list, List<Leash> list2) {
        if (list2.isEmpty()) {
            return list;
        }
        ArrayList arrayList = new ArrayList(list2.size() + list.size());
        IdentityHashMap identityHashMap = new IdentityHashMap();
        for (Leash leash : list) {
            if (identityHashMap.put(leash.getSc(), Boolean.TRUE) == null) {
                arrayList.add(leash);
            }
        }
        for (Leash leash2 : list2) {
            if (identityHashMap.put(leash2.getSc(), Boolean.TRUE) == null) {
                arrayList.add(leash2);
            }
        }
        return arrayList;
    }

    private final void onSessionCall(Object obj, Object obj2, float f6) {
        if (obj != null && (wmsRef == null || mainHandler == null)) {
            ensureWms(obj);
        }
        Object obj3 = wmsRef;
        long elapsedRealtime = SystemClock.elapsedRealtime();
        // ★ v239 回归修复：恢复 0.2.47 的 everBroadcast 门控语义 —— 广播主导进度，
        //   Session#setWallpaperZoomOut 的进程内 hook 仅在「广播过期」时兜底续期。
        //   v238 曾把 Session hook 当成唯一权威来源并整体删除广播，结果在
        //   blurZoomSeen=false 的 ROM（未启用 shade blur，走 QS/shade 展开状态机）上
        //   framework 侧拿不到任何进度，QS 下拉下沉完全不生效。
        //   广播仍然每帧发送（进度通道不可省）；卡顿由 installBroadcastCheckHook()
        //   短路 AMS 的 new Throwable() 抓栈来消除，而不是砍掉通道本身。
        if ((!everBroadcast || elapsedRealtime - lastBroadcastMs >= BROADCAST_FRESH_MS)
                && !yielding && obj3 != null && acceptZoomToken(obj3, obj2)) {
            ShadeAppSinkState.INSTANCE.noteProgress(MathCompat.w(f6, 0.0f, 1.0f));
            scheduleApply();
        } else {
            if (ShadeAppSinkState.lastAppliedScale == 1.0f && lastLeashes.isEmpty() && !yielding) {
                return;
            }
            scheduleApply();
        }
    }

    private final void prepareReflection(ClassLoader classLoader) {
        Object k6;
        Object k7;
        Method method = null;
        try {
            Class<?> loadClass = classLoader.loadClass(CLS_WC);
            Class<?> loadClass2 = classLoader.loadClass(CLS_CONFIG);
            Class<?> loadClass3 = classLoader.loadClass(CLS_AR);
            Class<?> loadClass4 = classLoader.loadClass(CLS_SC);
            Class<?> loadClass5 = classLoader.loadClass(CLS_TX);
            Method findMethod = findMethod(loadClass, "getSurfaceControl", new Class[0]);
            if (findMethod != null) {
                findMethod.setAccessible(true);
            } else {
                findMethod = null;
            }
            mGetSurfaceControl = findMethod;
            Method findMethod2 = findMethod(loadClass2, "getBounds", new Class[0]);
            if (findMethod2 != null) {
                findMethod2.setAccessible(true);
            } else {
                findMethod2 = null;
            }
            mGetBounds = findMethod2;
            Method findMethod3 = findMethod(loadClass, "isVisible", new Class[0]);
            if (findMethod3 != null) {
                findMethod3.setAccessible(true);
            } else {
                findMethod3 = null;
            }
            mIsVisible = findMethod3;
            Method findMethod4 = findMethod(loadClass3, "getTask", new Class[0]);
            if (findMethod4 != null) {
                findMethod4.setAccessible(true);
            } else {
                findMethod4 = null;
            }
            mGetTask = findMethod4;
            Method findMethod5 = findMethod(loadClass, "forAllActivities", Consumer.class);
            if (findMethod5 != null) {
                findMethod5.setAccessible(true);
            } else {
                findMethod5 = null;
            }
            mForAllActivities = findMethod5;
            Constructor<?> declaredConstructor = loadClass5.getDeclaredConstructor(null);
            declaredConstructor.setAccessible(true);
            txCtor = declaredConstructor;
            Class cls = Float.TYPE;
            Method declaredMethod = loadClass5.getDeclaredMethod("setMatrix", loadClass4, cls, cls, cls, cls);
            declaredMethod.setAccessible(true);
            mSetMatrix = declaredMethod;
            Method declaredMethod2 = loadClass5.getDeclaredMethod("setPosition", loadClass4, cls, cls);
            declaredMethod2.setAccessible(true);
            mSetPosition = declaredMethod2;
            Method declaredMethod3 = loadClass5.getDeclaredMethod("apply", null);
            declaredMethod3.setAccessible(true);
            mApply = declaredMethod3;
            k6 = Integer.valueOf(NevisLog.i(TAG, "event=shade_sink_fw_reflect result=ok"));
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Throwable a2 = Results.exceptionOrNull(k6);
        if (a2 != null) {
            NevisLog.w(TAG, "event=shade_sink_fw_reflect result=fail err=" + a2.getClass().getSimpleName() + ":" + a2.getMessage());
        }
        try {
            Class<?> loadClass6 = classLoader.loadClass(CLS_WMS);
            Class<?> loadClass7 = classLoader.loadClass(CLS_WS);
            Class<?> loadClass8 = classLoader.loadClass(CLS_DC);
            Class<?> loadClass9 = classLoader.loadClass(CLS_APP_TRANSITION);
            Field findField = findField(loadClass6, "mRecentsAnimationController");
            if (findField != null) {
                findField.setAccessible(true);
            } else {
                findField = null;
            }
            fRecentsAnim = findField;
            Field findField2 = findField(loadClass8, "mAppTransition");
            if (findField2 != null) {
                findField2.setAccessible(true);
            } else {
                findField2 = null;
            }
            fAppTransition = findField2;
            Field findField3 = findField(loadClass6, "mWindowMap");
            if (findField3 != null) {
                findField3.setAccessible(true);
            } else {
                findField3 = null;
            }
            fWindowMap = findField3;
            Method findMethod6 = findMethod(loadClass7, "getOwningPackage", new Class[0]);
            if (findMethod6 != null) {
                findMethod6.setAccessible(true);
            } else {
                findMethod6 = null;
            }
            mGetOwningPackage = findMethod6;
            Method findMethod7 = findMethod(loadClass6, "getDefaultDisplayContentLocked", new Class[0]);
            if (findMethod7 != null) {
                findMethod7.setAccessible(true);
            } else {
                findMethod7 = null;
            }
            mGetDefaultDisplay = findMethod7;
            Method findMethod8 = findMethod(loadClass9, "isRunning", new Class[0]);
            if (findMethod8 != null) {
                findMethod8.setAccessible(true);
                method = findMethod8;
            }
            mAppTransitionRunning = method;
            pkgFilterAvailable = (fWindowMap == null || mGetOwningPackage == null) ? false : true;
            boolean z4 = mGetDefaultDisplay != null;
            boolean z5 = mAppTransitionRunning != null;
            boolean z6 = fWindowMap != null;
            boolean z7 = mGetOwningPackage != null;
            k7 = Integer.valueOf(NevisLog.i(TAG, "event=shade_sink_fw_yield_reflect result=ok display=" + z4 + " running=" + z5 + " windowMap=" + z6 + " owningPkg=" + z7 + " pkg_filter=" + pkgFilterAvailable));
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        Throwable a6 = Results.exceptionOrNull(k7);
        if (a6 != null) {
            NevisLog.w(TAG, "event=shade_sink_fw_yield_reflect result=fail err=".concat(a6.getClass().getSimpleName()));
        }
    }

    private final void refreshConfig(long j) {
        if (configMs == 0 || j - configMs >= 500) {
            configMs = j;
            enabledCache = switchOn();
            factorCache = factorInt();
        }
    }

    private final SharedPreferences remotePrefs() {
        Object k6;
        SharedPreferences sharedPreferences = prefsCache;
        if (sharedPreferences != null) {
            return sharedPreferences;
        }
        try {
            XposedModule xposedModule = moduleRef;
            k6 = xposedModule != null ? xposedModule.getRemotePreferences("nevis_prefs") : null;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        SharedPreferences sharedPreferences2 = (SharedPreferences) (k6 instanceof kotlin.Result.Failure ? null : k6);
        if (sharedPreferences2 != null) {
            prefsCache = sharedPreferences2;
        }
        return sharedPreferences2;
    }

    private final void resetToIdentity(List<Leash> list) {
        Object k6;
        Float valueOf = Float.valueOf(1.0f);
        Float valueOf2 = Float.valueOf(0.0f);
        if (list.isEmpty()) {
            return;
        }
        Object obj = null;
        try {
            Constructor<?> constructor = txCtor;
            k6 = constructor != null ? constructor.newInstance(null) : null;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        if (k6 == null) {
            return;
        }
        for (Leash leash : list) {
            try {
                Method method = mSetMatrix;
                if (method != null) {
                    method.invoke(k6, leash.getSc(), valueOf, valueOf2, valueOf2, valueOf);
                }
                Method method2 = mSetPosition;
                if (method2 != null) {
                    method2.invoke(k6, leash.getSc(), valueOf2, valueOf2);
                }
            } catch (Throwable th2) {
                kotlin.ResultKt.createFailure(th2);
            }
        }
        try {
            Method method3 = mApply;
            if (method3 != null) {
                obj = method3.invoke(k6, null);
            }
        } catch (Throwable th3) {
            obj = kotlin.ResultKt.createFailure(th3);
        }
        Throwable a2 = Results.exceptionOrNull(obj);
        if (a2 != null) {
            NevisLog.w(TAG, "event=shade_sink_fw_yield_reset result=fail err=".concat(a2.getClass().getSimpleName()));
        }
        throttledLog("event=shade_sink_fw result=yield_reset leashes=" + list.size());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public final void scheduleApply() {
        AtomicBoolean atomicBoolean = applyPending;
        if (atomicBoolean.compareAndSet(false, true)) {
            SchedRunnable fVar = new SchedRunnable(1);
            Handler handler = mainHandler;
            if (handler == null) {
                atomicBoolean.set(false);
                try {
                    applySink();
                    return;
                } catch (Throwable th) {
                    kotlin.ResultKt.createFailure(th);
                    return;
                }
            }
            if (handler.post(fVar)) {
                return;
            }
            atomicBoolean.set(false);
            try {
                applySink();
            } catch (Throwable th2) {
                kotlin.ResultKt.createFailure(th2);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final void scheduleApply$lambda$0() {
        Object k6;
        applyPending.set(false);
        try {
            INSTANCE.applySink();
            k6 = kotlin.Unit.INSTANCE;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Throwable a2 = Results.exceptionOrNull(k6);
        if (a2 != null) {
            NevisLog.w(TAG, "event=shade_sink_fw_apply result=crash err=" + a2.getClass().getSimpleName() + ":" + a2.getMessage());
        }
    }

    private final void scheduleResetWatchdog() {
        AtomicBoolean atomicBoolean = resetPending;
        if (atomicBoolean.compareAndSet(false, true)) {
            Handler handler = mainHandler;
            if (handler == null) {
                atomicBoolean.set(false);
            } else {
                if (handler.postDelayed(new SchedRunnable(0), RESET_WATCHDOG_MS)) {
                    return;
                }
                atomicBoolean.set(false);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final void scheduleResetWatchdog$lambda$1() {
        resetPending.set(false);
        if (ShadeAppSinkState.lastAppliedScale == 1.0f && lastLeashes.isEmpty()) {
            return;
        }
        try {
            INSTANCE.applySink();
        } catch (Throwable th) {
            kotlin.ResultKt.createFailure(th);
        }
    }

    private final boolean switchOn() {
        boolean z4;
        HookConfigCache hookConfigCache = HookConfigCache.INSTANCE;
        ShadeAppSinkState shadeAppSinkState = ShadeAppSinkState.INSTANCE;
        if (hookConfigCache.contains(shadeAppSinkState.getKEY_ENABLED())) {
            z4 = hookConfigCache.getBoolean(shadeAppSinkState.getKEY_ENABLED(), false);
        } else {
            SharedPreferences remotePrefs = remotePrefs();
            z4 = remotePrefs != null ? remotePrefs.getBoolean(shadeAppSinkState.getKEY_ENABLED(), false) : false;
        }
        if (!z4) {
            return false;
        }
        if (hookConfigCache.contains("master_switch")) {
            return hookConfigCache.getBoolean("master_switch", true);
        }
        SharedPreferences remotePrefs2 = remotePrefs();
        if (remotePrefs2 != null) {
            return remotePrefs2.getBoolean("master_switch", true);
        }
        return true;
    }

    private final void throttledLog(String str) {
        long elapsedRealtime = SystemClock.elapsedRealtime();
        if (elapsedRealtime - lastLogMs < 3000) {
            return;
        }
        lastLogMs = elapsedRealtime;
        NevisLog.i(TAG, str);
    }

    /**
     * 206：接收端专用节流日志。必须与 {@link #throttledLog} 分开计时，否则
     * 每帧广播会先占满 3 秒窗口，把 {@code result=applied} / {@code result=yield}
     * 这些真正决定成败的日志全吞掉（205 就是「零 applied」却无从判断是否收到进度）。
     */
    private final void throttledRecvLog(String str) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastRecvLogMs < 3000) {
            return;
        }
        lastRecvLogMs = now;
        NevisLog.i(TAG, str);
    }

    public final void install(XposedModule module, ClassLoader cl) {
        Checks.f(module, "module");
        Checks.f(cl, "cl");
        if (installed) {
            return;
        }
        installed = true;
        moduleRef = module;
        // 198：把日志同时接到 LSPosed 文件日志。开机阶段 logcat 会被 chatty 迅速覆盖，
        // 只写 logcat 等于没写——这是前几轮“framework 侧零日志”误判的根源。
        NevisLog.bind(module);
        NevisLog.i(TAG, "event=shade_sink_fw_install enter");
        prepareReflection(cl);
        installReceiver(module);
        installSessionHook(module, cl);
        // v239：短路 AMS 对本功能广播的 new Throwable() 抓栈，保留高频广播但不复现卡顿。
        // 自带 try/catch 降级，失败不影响上面任何进度 / 渲染链路。
        installBroadcastCheckHook(module, cl);
    }
}

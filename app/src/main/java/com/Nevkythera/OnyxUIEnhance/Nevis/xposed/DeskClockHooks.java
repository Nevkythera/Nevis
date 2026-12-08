package com.Nevkythera.OnyxUIEnhance.Nevis.xposed;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListFactory;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.AccumulatorList;

import android.content.res.Resources;
import android.os.Bundle;
import android.util.SparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.RetryCounter;
import org.xmlpull.v1.XmlPullParser;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListIteratorStub;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.FieldRef;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.InvokeCallback;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.WalkCallback;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】时钟小屏适配（缩小倒计时与秒表控件）。
 *
 * 作用域：{@code com.android.deskclock}；配置键：{@code deskclock_compact_ui}（与 UI 侧 NevisConfig 一致）。
 *
 * <p>来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * <p><b>还原程度：编译级</b> —— jadx 未能反编译的方法仍是占位实现，R8 synthetic
 * lambda 回调由 {@code DispatchHookerA/B} 等编译期桩替代，运行期不会执行原回调逻辑。
 * 按要求许可，变量名（{@code k6}/{@code th2} 等 jadx 生成名）不做全局重命名：同一短名在
 * 不同方法含义不同，机械替换易破坏编译；仅在关键方法内做语义化重命名并补充注释。
 */
public final class DeskClockHooks {
    public static final int $stable = 0;
    private static final int CL_PARENT_ID = 0;
    private static final int CL_UNSET = -1;
    private static final float DIGIT_MARGIN_DP = 2.0f;
    private static final String KEY_COMPACT = "deskclock_compact_ui";
    private static final String KEY_MASTER = "master_switch";
    private static final float LAPS_TOP_GAP_DP = 4.0f;
    private static final float MAX_TIMER_CIRCLE_DP = 160.0f;
    private static final String PREFS = "nevis_prefs";
    private static final float SIDE_CIRCLE_DP = 88.0f;
    private static final float SIDE_DIGITS_WIDTH_DP = 96.0f;
    private static final float SIDE_EDGE_DP = 8.0f;
    private static final float SIDE_HUNDREDTHS_SP = 12.0f;
    private static final float SIDE_MAIN_SP = 20.0f;
    private static final float SIDE_ROW_HEIGHT_DP = 104.0f;
    private static final float SMALL_PAD_DP = 4.0f;
    private static final String TAG = "Nevis.DeskClock";
    private static final float TIMER_ITEM_SP = 28.0f;
    private static final float TIME_SETUP_SP = 40.0f;
    public static final DeskClockHooks INSTANCE = new DeskClockHooks();
    private static final Set<String> DIGIT_IDS = kotlin.collections.SetsKt.setOf("timer_setup_digit_0", "timer_setup_digit_00", "timer_setup_digit_1", "timer_setup_digit_2", "timer_setup_digit_3", "timer_setup_digit_4", "timer_setup_digit_5", "timer_setup_digit_6", "timer_setup_digit_7", "timer_setup_digit_8", "timer_setup_digit_9", "timer_setup_delete");
    private static final Map<View, Boolean> handled = Collections.synchronizedMap(new WeakHashMap());
    private static final SparseArray<String> idNames = new SparseArray<>();

    private DeskClockHooks() {
    }

    private final void applyCompact(XposedModule xposedModule, View view) {
        Map<View, Boolean> handled2 = handled;
        Checks.e(handled2, "handled");
        synchronized (handled2) {
            if (handled2.containsKey(view)) {
                return;
            }
            handled2.put(view, Boolean.TRUE);
            Resources resources = view.getResources();
            RetryCounter wVar = new RetryCounter();
            walk(view, new WalkCallback(0, resources, wVar));
            int i6 = wVar.f3792d;
            if (i6 > 0) {
                HookLog.INSTANCE.i(xposedModule, TAG, "event=compact result=ok hits=" + i6 + " root=" + view.getClass().getSimpleName());
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final kotlin.Unit applyCompact$lambda$1(Resources resources, RetryCounter wVar, View v6) {
        Object k6;
        int i6;
        int i7;
        Float valueOf = Float.valueOf(0.5f);
        Float valueOf2 = Float.valueOf(0.0f);
        Integer valueOf3 = Integer.valueOf(CL_UNSET);
        Checks.f(v6, "v");
        DeskClockHooks deskClockHooks = INSTANCE;
        Checks.c(resources);
        String nameOf = deskClockHooks.nameOf(resources, v6.getId());
        kotlin.Unit mVar = kotlin.Unit.INSTANCE;
        if (nameOf == null) {
            return mVar;
        }
        if (nameOf.equals("timer_setup_time")) {
            TextView textView = v6 instanceof TextView ? (TextView) v6 : null;
            if (textView != null) {
                textView.setTextSize(2, TIME_SETUP_SP);
            }
            int dp = deskClockHooks.dp(v6, 4.0f);
            v6.setPaddingRelative(deskClockHooks.dp(v6, SIDE_EDGE_DP), dp, deskClockHooks.dp(v6, SIDE_EDGE_DP), dp);
            v6.setMinimumHeight(deskClockHooks.dp(v6, 48.0f));
            wVar.f3792d++;
            return mVar;
        }
        if (nameOf.equals("timer_setup_digits")) {
            deskClockHooks.relaxRatio(v6);
            smallPadding$default(deskClockHooks, v6, 0.0f, 2, null);
            ViewGroup.LayoutParams layoutParams = v6.getLayoutParams();
            if (layoutParams instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) layoutParams).bottomMargin = deskClockHooks.dp(v6, 4.0f);
                v6.setLayoutParams(layoutParams);
            }
            Object parent = v6.getParent();
            while (parent instanceof View) {
                View view = (View) parent;
                int paddingBottom = view.getPaddingBottom();
                DeskClockHooks deskClockHooks2 = INSTANCE;
                if (paddingBottom >= deskClockHooks2.dp(view, 80.0f)) {
                    view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), deskClockHooks2.dp(view, SIDE_EDGE_DP));
                    wVar.f3792d++;
                }
                parent = view.getParent();
            }
            wVar.f3792d++;
            return mVar;
        }
        if (DIGIT_IDS.contains(nameOf)) {
            deskClockHooks.relaxRatio(v6);
            ViewGroup.LayoutParams layoutParams2 = v6.getLayoutParams();
            if (layoutParams2 instanceof ViewGroup.MarginLayoutParams) {
                int dp2 = deskClockHooks.dp(v6, DIGIT_MARGIN_DP);
                ((ViewGroup.MarginLayoutParams) layoutParams2).setMargins(dp2, dp2, dp2, dp2);
                v6.setLayoutParams(layoutParams2);
            }
            wVar.f3792d++;
            return mVar;
        }
        if (nameOf.equals("stopwatch_time_wrapper")) {
            ViewGroup.LayoutParams layoutParams3 = v6.getLayoutParams();
            layoutParams3.height = deskClockHooks.dp(v6, SIDE_ROW_HEIGHT_DP);
            v6.setLayoutParams(layoutParams3);
            deskClockHooks.setLpField(v6, "dimensionRatio", null);
            deskClockHooks.setLpField(v6, "matchConstraintMaxWidth", 0);
            deskClockHooks.setLpField(v6, "matchConstraintMaxHeight", 0);
            deskClockHooks.setLpField(v6, "startToStart", 0);
            deskClockHooks.setLpField(v6, "endToEnd", 0);
            deskClockHooks.setLpField(v6, "startToEnd", valueOf3);
            deskClockHooks.setLpField(v6, "endToStart", valueOf3);
            deskClockHooks.setLpField(v6, "leftToLeft", 0);
            deskClockHooks.setLpField(v6, "rightToRight", 0);
            deskClockHooks.setLpField(v6, "horizontalBias", valueOf);
            deskClockHooks.setLpField(v6, "topToTop", 0);
            deskClockHooks.setLpField(v6, "topToBottom", valueOf3);
            deskClockHooks.setLpField(v6, "bottomToTop", valueOf3);
            deskClockHooks.setLpField(v6, "bottomToBottom", valueOf3);
            deskClockHooks.setLpField(v6, "verticalBias", valueOf2);
            ViewGroup.LayoutParams layoutParams4 = v6.getLayoutParams();
            if (layoutParams4 instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) layoutParams4;
                marginLayoutParams.leftMargin = deskClockHooks.dp(v6, SIDE_EDGE_DP);
                marginLayoutParams.rightMargin = deskClockHooks.dp(v6, SIDE_EDGE_DP);
                marginLayoutParams.topMargin = deskClockHooks.dp(v6, SIDE_EDGE_DP);
                i7 = 0;
                marginLayoutParams.bottomMargin = 0;
                v6.setLayoutParams(layoutParams4);
            } else {
                i7 = 0;
            }
            v6.setPadding(i7, i7, i7, i7);
            wVar.f3792d++;
            return mVar;
        }
        if (nameOf.equals("stopwatch_circle")) {
            int dp3 = deskClockHooks.dp(v6, SIDE_CIRCLE_DP);
            ViewGroup.LayoutParams layoutParams5 = v6.getLayoutParams();
            layoutParams5.width = dp3;
            layoutParams5.height = dp3;
            v6.setLayoutParams(layoutParams5);
            deskClockHooks.setLpField(v6, "dimensionRatio", null);
            deskClockHooks.setLpField(v6, "matchConstraintMaxWidth", 0);
            deskClockHooks.setLpField(v6, "matchConstraintMaxHeight", 0);
            deskClockHooks.setLpField(v6, "horizontalBias", valueOf2);
            deskClockHooks.setLpField(v6, "verticalBias", valueOf);
            wVar.f3792d++;
            return mVar;
        }
        if (nameOf.equals("stopwatch_time_text")) {
            TextView textView2 = v6 instanceof TextView ? (TextView) v6 : null;
            if (textView2 != null) {
                textView2.setTextSize(2, SIDE_MAIN_SP);
            }
            v6.setPadding(0, 0, 0, 0);
            deskClockHooks.stackStopwatchTime(v6);
            wVar.f3792d++;
            return mVar;
        }
        if (nameOf.equals("stopwatch_hundredths_text")) {
            TextView textView3 = v6 instanceof TextView ? (TextView) v6 : null;
            if (textView3 != null) {
                textView3.setTextSize(2, SIDE_HUNDREDTHS_SP);
            }
            v6.setPadding(0, 0, 0, 0);
            deskClockHooks.stackStopwatchTime(v6);
            wVar.f3792d++;
            return mVar;
        }
        if (!nameOf.equals("laps_list")) {
            if (nameOf.equals("circle_container")) {
                deskClockHooks.setLpField(v6, "matchConstraintMaxHeight", Integer.valueOf(deskClockHooks.dp(v6, MAX_TIMER_CIRCLE_DP)));
                wVar.f3792d++;
                return mVar;
            }
            if (!nameOf.equals("timer_time_text")) {
                return mVar;
            }
            TextView textView4 = v6 instanceof TextView ? (TextView) v6 : null;
            if (textView4 != null) {
                textView4.setTextSize(2, TIMER_ITEM_SP);
            }
            deskClockHooks.smallPadding(v6, SIDE_EDGE_DP);
            wVar.f3792d++;
            return mVar;
        }
        try {
            v6.getLayoutParams().getClass().getField("topToBottom");
            k6 = Boolean.TRUE;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Object obj = Boolean.FALSE;
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = obj;
        }
        if (((Boolean) k6).booleanValue()) {
            DeskClockHooks deskClockHooks3 = INSTANCE;
            int siblingId = deskClockHooks3.siblingId(v6, resources, "stopwatch_time_wrapper");
            ViewGroup.LayoutParams layoutParams6 = v6.getLayoutParams();
            layoutParams6.height = 0;
            v6.setLayoutParams(layoutParams6);
            deskClockHooks3.setLpField(v6, "matchConstraintMaxHeight", 0);
            deskClockHooks3.setLpField(v6, "topToTop", valueOf3);
            deskClockHooks3.setLpField(v6, "bottomToTop", valueOf3);
            deskClockHooks3.setLpField(v6, "bottomToBottom", 0);
            deskClockHooks3.setLpField(v6, "verticalBias", valueOf2);
            if (siblingId != CL_UNSET && siblingId != CL_UNSET) {
                deskClockHooks3.setLpField(v6, "topToBottom", Integer.valueOf(siblingId));
            }
            ViewGroup.LayoutParams layoutParams7 = v6.getLayoutParams();
            if (layoutParams7 instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams marginLayoutParams2 = (ViewGroup.MarginLayoutParams) layoutParams7;
                marginLayoutParams2.topMargin = deskClockHooks3.dp(v6, 4.0f);
                i6 = 0;
                marginLayoutParams2.bottomMargin = 0;
                v6.setLayoutParams(layoutParams7);
                int paddingLeft = v6.getPaddingLeft();
                int paddingRight = v6.getPaddingRight();
                DeskClockHooks deskClockHooks4 = INSTANCE;
                v6.setPadding(paddingLeft, i6, paddingRight, deskClockHooks4.dp(v6, SIDE_EDGE_DP));
                deskClockHooks4.guardRootBottomPadding(v6);
                wVar.f3792d++;
                return mVar;
            }
        }
        i6 = 0;
        int paddingLeft2 = v6.getPaddingLeft();
        int paddingRight2 = v6.getPaddingRight();
        DeskClockHooks deskClockHooks42 = INSTANCE;
        v6.setPadding(paddingLeft2, i6, paddingRight2, deskClockHooks42.dp(v6, SIDE_EDGE_DP));
        deskClockHooks42.guardRootBottomPadding(v6);
        wVar.f3792d++;
        return mVar;
    }

    private final int dp(View view, float f6) {
        return (int) ((f6 * view.getResources().getDisplayMetrics().density) + 0.5f);
    }

    private final void guardRootBottomPadding(View view) {
        ViewParent parent = view.getParent();
        final ViewGroup viewGroup = parent instanceof ViewGroup ? (ViewGroup) parent : null;
        if (viewGroup == null) {
            return;
        }
        final int dp = dp(viewGroup, 80.0f);
        final int dp2 = dp(viewGroup, SIDE_EDGE_DP);
        guardRootBottomPadding$trim(viewGroup, dp, dp2);
        try {
            viewGroup.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { // from class: com.Nevkythera.OnyxUIEnhance.Nevis.xposed.e
                @Override // android.view.ViewTreeObserver.OnPreDrawListener
                public final boolean onPreDraw() {
                    boolean guardRootBottomPadding$lambda$0$0;
                    guardRootBottomPadding$lambda$0$0 = DeskClockHooks.guardRootBottomPadding$lambda$0$0(viewGroup, dp, dp2);
                    return guardRootBottomPadding$lambda$0$0;
                }
            });
        } catch (Throwable th) {
            kotlin.ResultKt.createFailure(th);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final boolean guardRootBottomPadding$lambda$0$0(ViewGroup viewGroup, int i6, int i7) {
        guardRootBottomPadding$trim(viewGroup, i6, i7);
        return true;
    }

    private static final void guardRootBottomPadding$trim(ViewGroup viewGroup, int i6, int i7) {
        if (viewGroup.getPaddingBottom() > i6) {
            viewGroup.setPadding(viewGroup.getPaddingLeft(), viewGroup.getPaddingTop(), viewGroup.getPaddingRight(), i7);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$2$0$0(DeskClockHooks deskClockHooks, XposedModule xposedModule, String str, XposedInterface.Chain chain) throws Throwable {
        Checks.f(chain, "chain");
        Object proceed = chain.proceed();
        try {
            if (deskClockHooks.switchOn(xposedModule)) {
                View view = null;
                if (Checks.b(str, "fragment_on_view_created")) {
                    List args = chain.getArgs();
                    Checks.e(args, "getArgs(...)");
                    Object m02 = ListCompat.m0(args);
                    if (m02 instanceof View) {
                        view = (View) m02;
                    }
                } else if (proceed instanceof View) {
                    view = (View) proceed;
                }
                if (view != null) {
                    deskClockHooks.applyCompact(xposedModule, view);
                }
            }
            return proceed;
        } catch (Throwable th) {
            HookLog.INSTANCE.e(xposedModule, TAG, "event=compact_hook id=" + str + " result=fail msg=" + th.getMessage());
            return proceed;
        }
    }

    private final String nameOf(Resources resources, int i6) {
        Object k6;
        if (i6 == CL_UNSET) {
            return null;
        }
        String str = idNames.get(i6);
        if (str != null) {
            return str;
        }
        try {
            k6 = resources.getResourceEntryName(i6);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        String str2 = (String) (k6 instanceof kotlin.Result.Failure ? null : k6);
        if (str2 != null) {
            idNames.put(i6, str2);
        }
        return str2;
    }

    private final void relaxRatio(View view) {
        setLpField(view, "dimensionRatio", null);
        setLpField(view, "matchConstraintMaxWidth", 0);
        setLpField(view, "matchConstraintMaxHeight", 0);
    }

    private final void setLpField(View view, String str, Object obj) {
        ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
        if (layoutParams == null) {
            return;
        }
        try {
            Field field = layoutParams.getClass().getField(str);
            if (obj instanceof Integer) {
                field.setInt(layoutParams, ((Number) obj).intValue());
            } else if (obj instanceof Float) {
                field.setFloat(layoutParams, ((Number) obj).floatValue());
            } else {
                field.set(layoutParams, obj);
            }
            view.setLayoutParams(layoutParams);
        } catch (Throwable th) {
            kotlin.ResultKt.createFailure(th);
        }
    }

    private final int siblingId(View view, Resources resources, String str) {
        ViewParent parent = view.getParent();
        ViewGroup viewGroup = parent instanceof ViewGroup ? (ViewGroup) parent : null;
        if (viewGroup == null) {
            return CL_UNSET;
        }
        int childCount = viewGroup.getChildCount();
        for (int i6 = 0; i6 < childCount; i6++) {
            View childAt = viewGroup.getChildAt(i6);
            if (childAt != null && childAt != view && Checks.b(nameOf(resources, childAt.getId()), str)) {
                return childAt.getId();
            }
        }
        return CL_UNSET;
    }

    private final void smallPadding(View view, float f6) {
        int dp = dp(view, f6);
        view.setPaddingRelative(dp, view.getPaddingTop(), dp, view.getPaddingBottom());
    }

    public static /* synthetic */ void smallPadding$default(DeskClockHooks deskClockHooks, View view, float f6, int i6, Object obj) {
        if ((i6 & 2) != 0) {
            f6 = 4.0f;
        }
        deskClockHooks.smallPadding(view, f6);
    }

    private final void stackStopwatchTime(View view) {
        ViewParent parent = view.getParent();
        LinearLayout linearLayout = parent instanceof LinearLayout ? (LinearLayout) parent : null;
        if (linearLayout == null) {
            return;
        }
        if (linearLayout.getOrientation() != 1) {
            linearLayout.setOrientation(1);
            linearLayout.setGravity(17);
        }
        ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
        if (layoutParams instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams layoutParams2 = (LinearLayout.LayoutParams) layoutParams;
            layoutParams2.width = -2;
            layoutParams2.height = -2;
            layoutParams2.weight = 0.0f;
            view.setLayoutParams(layoutParams);
        }
        ViewGroup.LayoutParams layoutParams3 = linearLayout.getLayoutParams();
        layoutParams3.width = dp(linearLayout, SIDE_DIGITS_WIDTH_DP);
        layoutParams3.height = -2;
        linearLayout.setLayoutParams(layoutParams3);
        setLpField(linearLayout, "dimensionRatio", null);
        setLpField(linearLayout, "matchConstraintMaxWidth", 0);
        setLpField(linearLayout, "matchConstraintMaxHeight", 0);
        setLpField(linearLayout, "horizontalBias", Float.valueOf(1.0f));
        setLpField(linearLayout, "verticalBias", Float.valueOf(0.5f));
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
        if (hookConfigCache2.contains("deskclock_compact_ui")) {
            return hookConfigCache2.getBoolean("deskclock_compact_ui", false);
        }
        try {
            k7 = Boolean.valueOf(xposedModule.getRemotePreferences("nevis_prefs").getBoolean("deskclock_compact_ui", false));
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        Object obj2 = Boolean.FALSE;
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = obj2;
        }
        return ((Boolean) k7).booleanValue();
    }

    private final void walk(View view, InvokeCallback cVar) {
        cVar.invoke(view);
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            int childCount = viewGroup.getChildCount();
            for (int i6 = 0; i6 < childCount; i6++) {
                View childAt = viewGroup.getChildAt(i6);
                if (childAt != null) {
                    walk(childAt, cVar);
                }
            }
        }
    }

    public final void install(XposedModule module, ClassLoader cl) {
        Object k6;
        Object k7;
        Object k8;
        Object k9;
        Object k10;
        Object k11;
        Checks.f(module, "module");
        Checks.f(cl, "cl");
        try {
            k6 = cl.loadClass("android.view.LayoutInflater");
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        Class cls = (Class) k6;
        if (cls == null) {
            HookLog.INSTANCE.w(module, TAG, "event=install result=skip reason=inflater_not_found");
            return;
        }
        Class cls2 = Boolean.TYPE;
        AccumulatorList l6 = ListFactory.l();
        try {
            k7 = cls.getMethod("inflate", Integer.TYPE, ViewGroup.class, cls2);
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = null;
        }
        Method method = (Method) k7;
        if (method != null) {
            l6.add(new FieldRef("inflate_int", method));
        }
        try {
            k8 = cls.getMethod("inflate", XmlPullParser.class, ViewGroup.class, cls2);
        } catch (Throwable th3) {
            k8 = kotlin.ResultKt.createFailure(th3);
        }
        if (k8 instanceof kotlin.Result.Failure) {
            k8 = null;
        }
        Method method2 = (Method) k8;
        if (method2 != null) {
            l6.add(new FieldRef("inflate_parser", method2));
        }
        try {
            k9 = cl.loadClass("androidx.fragment.app.Fragment");
        } catch (Throwable th4) {
            k9 = kotlin.ResultKt.createFailure(th4);
        }
        if (k9 instanceof kotlin.Result.Failure) {
            k9 = null;
        }
        Class cls3 = (Class) k9;
        if (cls3 != null) {
            try {
                k10 = cls3.getMethod("onViewCreated", View.class, Bundle.class);
            } catch (Throwable th5) {
                k10 = kotlin.ResultKt.createFailure(th5);
            }
            Method method3 = (Method) (k10 instanceof kotlin.Result.Failure ? null : k10);
            if (method3 != null) {
                l6.add(new FieldRef("fragment_on_view_created", method3));
            }
        }
        AccumulatorList e6 = ListFactory.e(l6);
        if (e6.isEmpty()) {
            HookLog.INSTANCE.w(module, TAG, "event=install result=skip reason=no_hook_target");
            return;
        }
        // 【实机修复】原 jadx 输出把 ArrayList 的 ListItr 强转成 ListIteratorStub 占位调整器
        // （hasNext() 恒 false、next() 抛异常）：运行期要么 ClassCastException，
        // 要么循环零次执行，结果一个 hook 都挂不上 —— 时钟小屏适配完全失效。
        // 改为标准 Iterator 遍历，并把注册失败记进日志而非静默吞掉。
        java.util.Iterator<?> iterator = e6.iterator();
        while (iterator.hasNext()) {
            FieldRef descriptor = (FieldRef) iterator.next();
            String hookLabel = (String) descriptor.f8781d;
            Method hookTarget = (Method) descriptor.f8782e;
            hookTarget.setAccessible(true);
            boolean hooked;
            try {
                module.hook(hookTarget)
                        .setId("deskclock_compact_" + hookLabel)
                        .setPriority(50)
                        .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                        .intercept(new DispatchHookerA(INSTANCE, module, hookLabel, 1));
                hooked = true;
            } catch (Throwable t) {
                hooked = false;
                HookLog.INSTANCE.w(module, TAG, "event=install id=" + hookLabel
                        + " result=fail err=" + t.getClass().getSimpleName() + ":" + t.getMessage());
            }
            HookLog.INSTANCE.i(module, TAG, "event=install id=" + hookLabel
                    + " result=" + (hooked ? "ok" : "fail")
                    + " enabled=" + INSTANCE.switchOn(module));
        }
    }
}

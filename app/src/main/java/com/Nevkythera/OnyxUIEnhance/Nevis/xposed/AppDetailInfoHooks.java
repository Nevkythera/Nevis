package com.Nevkythera.OnyxUIEnhance.Nevis.xposed;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListFactory;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.StringCompat;

import android.content.Context;
import android.view.View;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.LeashListSingleton;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerB;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.FieldRef;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】应用详情页显示包信息。
 *
 * 作用域：{@code com.android.settings}；配置键：{@code app_detail_info}（与 UI 侧 NevisConfig 一致）。
 *
 * <p>来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * <p><b>还原程度：编译级</b> —— jadx 未能反编译的方法仍是占位实现，R8 synthetic
 * lambda 回调由 {@code DispatchHookerA/B} 等编译期桩替代，运行期不会执行原回调逻辑。
 * 按要求许可，变量名（{@code k6}/{@code th2} 等 jadx 生成名）不做全局重命名：同一短名在
 * 不同方法含义不同，机械替换易破坏编译；仅在关键方法内做语义化重命名并补充注释。
 */
public final class AppDetailInfoHooks {
    public static final int $stable = 0;
    private static final String CLS_CONTROLLER = "com.android.settings.applications.appinfo.AppPackageNamePreferenceController";
    private static final String KEY_INFO = "app_detail_info";
    private static final String KEY_MASTER = "master_switch";
    private static final String PKG_PREF_KEY = "app_package_name";
    private static final String PREFIX = "nevis_app_detail_";
    private static final String PREFS = "nevis_prefs";
    private static final String TAG = "Nevis.AppDetailInfo";
    public static final AppDetailInfoHooks INSTANCE = new AppDetailInfoHooks();
    private static final List<FieldRef> FIELDS = ListFactory.G(new FieldRef("version_name", "版本名"), new FieldRef("version_code", "版本号"), new FieldRef("min_sdk", "minSdk"), new FieldRef("target_sdk", "targetSdk"));

    private AppDetailInfoHooks() {
    }

    private final Object call(Object obj, String str, Object... objArr) {
        Object k6;
        try {
            ArrayList arrayList = new ArrayList(objArr.length);
            int length = objArr.length;
            for (int i6 = 0; i6 < length; i6++) {
                Object obj2 = objArr[i6];
                arrayList.add(obj2 != null ? obj2.getClass() : Object.class);
            }
            Class[] clsArr = (Class[]) arrayList.toArray(new Class[0]);
            k6 = obj.getClass().getMethod(str, (Class[]) Arrays.copyOf(clsArr, clsArr.length)).invoke(obj, Arrays.copyOf(objArr, objArr.length));
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            return null;
        }
        return k6;
    }

    private final String extract(String str, Object obj) {
        String stringField;
        Object k6;
        Object k7;
        if (obj == null) {
            return "—";
        }
        Long l6 = null;
        switch (str.hashCode()) {
            case -102985484:
                if (!str.equals("version_code")) {
                    return "—";
                }
                Long longMethod = getLongMethod(obj, "getLongVersionCode");
                if (longMethod == null) {
                    if (getIntField(obj, "versionCode") != null) {
                        l6 = Long.valueOf(getIntField(obj, "versionCode").intValue());
                    }
                } else {
                    l6 = longMethod;
                }
                return String.valueOf(l6 != null ? l6.longValue() : 0L);
            case -102670958:
                if (!str.equals("version_name") || (stringField = getStringField(obj, "versionName")) == null) {
                    return "—";
                }
                String str2 = StringCompat.s0(stringField) ? null : stringField;
                return str2 == null ? "—" : str2;
            case 486943884:
                if (!str.equals("target_sdk")) {
                    return "—";
                }
                try {
                    k6 = obj.getClass().getField("applicationInfo").get(obj);
                } catch (Throwable th) {
                    k6 = kotlin.ResultKt.createFailure(th);
                }
                Integer intField = getIntField(k6 instanceof kotlin.Result.Failure ? null : k6, "targetSdkVersion");
                return String.valueOf(intField != null ? intField.intValue() : 0);
            case 1064245453:
                if (!str.equals("min_sdk")) {
                    return "—";
                }
                try {
                    k7 = obj.getClass().getField("applicationInfo").get(obj);
                } catch (Throwable th2) {
                    k7 = kotlin.ResultKt.createFailure(th2);
                }
                Integer intField2 = getIntField(k7 instanceof kotlin.Result.Failure ? null : k7, "minSdkVersion");
                return String.valueOf(intField2 != null ? intField2.intValue() : 0);
            default:
                return "—";
        }
    }

    private final Object field(Object obj, String str) {
        Object k6;
        if (obj == null) {
            return null;
        }
        try {
            Field findField = findField(obj.getClass(), str);
            k6 = findField != null ? findField.get(obj) : null;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            return null;
        }
        return k6;
    }

    /* JADX WARN: Code restructure failed: missing block: B:21:0x0029, code lost:
    
        return null;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /**
     * 沿继承链查找声明字段（原包 smali 还原）。
     * 对找到的字段 setAccessible(true)；到达 Object 或链顶仍未找到则返回 null。
     */
    private final Field findField(Class<?> startClass, String fieldName) {
        Class<?> cursor = startClass;
        while (cursor != null && !cursor.equals(Object.class)) {
            try {
                Field found = cursor.getDeclaredField(fieldName);
                found.setAccessible(true);
                return found;
            } catch (Throwable ignored) {
                // 当前类没有该字段（或反射失败），继续向父类查找。
            }
            cursor = cursor.getSuperclass();
        }
        return null;
    }

    /* JADX WARN: Removed duplicated region for block: B:17:0x001c  */
    /* JADX WARN: Removed duplicated region for block: B:6:0x0019 A[Catch: all -> 0x0012, TRY_LEAVE, TryCatch #0 {all -> 0x0012, blocks: (B:19:0x0003, B:21:0x000d, B:4:0x0015, B:6:0x0019), top: B:18:0x0003 }] */
    /* JADX WARN: Removed duplicated region for block: B:9:0x0027  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /** 读取公开整型字段；取不到或类型不符返回 null（原包 smali 还原）。 */
    private final Integer getIntField(Object target, String fieldName) {
        if (target == null) return null;
        try {
            Field f = target.getClass().getField(fieldName);
            Object value = f != null ? f.get(target) : null;
            return value instanceof Integer ? (Integer) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:17:0x001c  */
    /* JADX WARN: Removed duplicated region for block: B:6:0x0019 A[Catch: all -> 0x0012, TRY_LEAVE, TryCatch #0 {all -> 0x0012, blocks: (B:19:0x0003, B:21:0x000d, B:4:0x0015, B:6:0x0019), top: B:18:0x0003 }] */
    /* JADX WARN: Removed duplicated region for block: B:9:0x0027  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /** 调用无参方法并取 Long 结果；失败或类型不符返回 null（原包 smali 还原）。 */
    private final Long getLongMethod(Object target, String methodName) {
        if (target == null) return null;
        try {
            Method m = target.getClass().getMethod(methodName, (Class<?>[]) null);
            Object value = m != null ? m.invoke(target, (Object[]) null) : null;
            return value instanceof Long ? (Long) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private final Object getPackageInfo(Object obj) {
        Object k6;
        Object field = field(obj, "mParent");
        if (field == null) {
            return null;
        }
        try {
            k6 = field.getClass().getMethod("getPackageInfo", null).invoke(field, null);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Object obj2 = k6 instanceof kotlin.Result.Failure ? null : k6;
        return obj2 != null ? obj2 : field(field, "mPackageInfo");
    }

    /* JADX WARN: Removed duplicated region for block: B:17:0x001c  */
    /* JADX WARN: Removed duplicated region for block: B:6:0x0019 A[Catch: all -> 0x0012, TRY_LEAVE, TryCatch #0 {all -> 0x0012, blocks: (B:19:0x0003, B:21:0x000d, B:4:0x0015, B:6:0x0019), top: B:18:0x0003 }] */
    /* JADX WARN: Removed duplicated region for block: B:9:0x0027  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /** 读取公开字符串字段；取不到或类型不符返回 null（原包 smali 还原）。 */
    private final String getStringField(Object target, String fieldName) {
        if (target == null) return null;
        try {
            Field f = target.getClass().getField(fieldName);
            Object value = f != null ? f.get(target) : null;
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$10$0(AppDetailInfoHooks appDetailInfoHooks, XposedInterface.Chain chain) throws Throwable {
        Checks.f(chain, "chain");
        Object proceed = chain.proceed();
        try {
            Object thisObject = chain.getThisObject();
            Checks.c(thisObject);
            Object call = appDetailInfoHooks.call(thisObject, "getKey", new Object[0]);
            View view = null;
            String obj = call != null ? call.toString() : null;
            if (obj != null && StringCompat.D0(obj, PREFIX)) {
                List args = chain.getArgs();
                Checks.e(args, "getArgs(...)");
                Object m02 = ListCompat.m0(args);
                Class<?> cls = m02 != null ? m02.getClass() : null;
                if (cls != null) {
                    Field findField = appDetailInfoHooks.findField(cls, "itemView");
                    Object obj2 = findField != null ? findField.get(m02) : null;
                    if (obj2 instanceof View) {
                        view = (View) obj2;
                    }
                }
                if (view != null) {
                    int i6 = (int) ((view.getResources().getDisplayMetrics().density * 1.0f) + 0.5f);
                    view.setPadding(view.getPaddingLeft(), i6, view.getPaddingRight(), i6);
                    view.setMinimumHeight(0);
                }
            }
        } catch (Throwable unused) {
        }
        return proceed;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$7$0$0(AppDetailInfoHooks appDetailInfoHooks, XposedModule xposedModule, String str, XposedInterface.Chain chain) throws Throwable {
        Checks.f(chain, "chain");
        Object proceed = chain.proceed();
        try {
            Object thisObject = chain.getThisObject();
            if (thisObject == null || !thisObject.getClass().getName().equals(CLS_CONTROLLER)) {
                return proceed;
            }
            appDetailInfoHooks.sync(xposedModule, thisObject);
            return proceed;
        } catch (Throwable th) {
            HookLog.INSTANCE.e(xposedModule, TAG, "event=app_detail_hook_error method=" + str + " msg=" + th.getMessage());
            return proceed;
        }
    }

    private final String keyOf(String str) {
        return PREFIX + str;
    }

    private final Object makePreference(ClassLoader classLoader, Context context, String str, String str2, int i6) {
        Object k6;
        try {
            Class<?> prefClass = prefClass(classLoader);
            if (prefClass == null) {
                k6 = null;
            } else {
                k6 = prefClass.getConstructor(Context.class).newInstance(context);
                prefClass.getMethod("setKey", String.class).invoke(k6, str);
                prefClass.getMethod("setSummary", CharSequence.class).invoke(k6, str2);
                Class cls = Boolean.TYPE;
                Method method = prefClass.getMethod("setSelectable", cls);
                Boolean bool = Boolean.FALSE;
                method.invoke(k6, bool);
                prefClass.getMethod("setPersistent", cls).invoke(k6, bool);
                prefClass.getMethod("setOrder", Integer.TYPE).invoke(k6, Integer.valueOf(i6));
                try {
                    Field findField = findField(prefClass, "mCopyingEnabled");
                    if (findField != null) {
                        findField.setBoolean(k6, true);
                    }
                } catch (Throwable th) {
                    kotlin.ResultKt.createFailure(th);
                }
            }
        } catch (Throwable th2) {
            k6 = kotlin.ResultKt.createFailure(th2);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            return null;
        }
        return k6;
    }

    private final Class<?> prefClass(ClassLoader classLoader) {
        Object k6;
        try {
            k6 = classLoader.loadClass("androidx.preference.Preference");
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        return (Class) k6;
    }

    private final Class<?> prefGroupClass(ClassLoader classLoader) {
        Object k6;
        try {
            k6 = classLoader.loadClass("androidx.preference.PreferenceGroup");
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        return (Class) k6;
    }

    private final Class<?> screenClass(ClassLoader classLoader) {
        Object k6;
        try {
            k6 = classLoader.loadClass("androidx.preference.PreferenceScreen");
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        return (Class) k6;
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
        if (hookConfigCache2.contains("app_detail_info")) {
            return hookConfigCache2.getBoolean("app_detail_info", false);
        }
        try {
            k7 = Boolean.valueOf(xposedModule.getRemotePreferences("nevis_prefs").getBoolean("app_detail_info", false));
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        Object obj2 = Boolean.FALSE;
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = obj2;
        }
        return ((Boolean) k7).booleanValue();
    }

    /* JADX WARN: Removed duplicated region for block: B:87:0x01b5  */
    /* JADX WARN: Removed duplicated region for block: B:89:0x01d4 A[SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /**
     * 【0.2.47 主入口还原】在「应用详情」页的「应用包名」Preference 后插入版本信息行。
     *
     * <p>依据原包 badcode 产物与 smali（547 指令）：开关开启时按 {@link #FIELDS}
     * 创建/更新 4 行（版本名、版本号、minSdk、targetSdk，长按可复制）；关闭时移除。
     * 全部通过反射调用 androidx.preference 的 findPreference / addPreference / removePreference。
     *
     * <p>原 jadx 输出为 "Method not decompiled"，此处按可见语义重写，
     * 并对每一步反射做失败保护，避免整页设置崩溃。
     */
    private final void sync(XposedModule xposedModule, Object controller) {
        ClassLoader classLoader = controller.getClass().getClassLoader();
        if (classLoader == null) {
            HookLog.INSTANCE.w(xposedModule, TAG, "event=app_detail_sync result=skip reason=cl_null");
            return;
        }
        Object preference = field(controller, "mPreference");
        if (preference == null) {
            HookLog.INSTANCE.w(xposedModule, TAG, "event=app_detail_sync result=skip reason=pref_null");
            return;
        }
        Object key = call(preference, "getKey", new Object[0]);
        if (key == null || !Checks.b(key.toString(), PKG_PREF_KEY)) return;

        Class<?> groupClass = prefGroupClass(classLoader);
        Class<?> prefClass = prefClass(classLoader);
        if (groupClass == null || prefClass == null) return;

        Method findPreference = safeMethod(groupClass, "findPreference", CharSequence.class);
        Method addPreference = safeMethod(groupClass, "addPreference", prefClass);
        Method removePreference = safeMethod(groupClass, "removePreference", prefClass);
        if (findPreference == null || addPreference == null || removePreference == null) {
            HookLog.INSTANCE.w(xposedModule, TAG,
                    "event=app_detail_sync result=skip reason=add_or_remove_null");
            return;
        }

        Object ctxObj = call(preference, "getContext", new Object[0]);
        Context context = ctxObj instanceof Context ? (Context) ctxObj : null;
        Object parent = call(preference, "getParent", new Object[0]);
        Object orderObj = call(preference, "getOrder", new Object[0]);
        int baseOrder = orderObj instanceof Integer ? ((Integer) orderObj).intValue() : 9999;
        if (context == null || parent == null) {
            HookLog.INSTANCE.w(xposedModule, TAG,
                    "event=app_detail_sync result=skip reason=ctx_or_parent_null");
            return;
        }

        boolean enabled = switchOn(xposedModule);
        Object packageInfo = getPackageInfo(controller);
        int touched = 0;
        int index = 0;
        for (FieldRef descriptor : FIELDS) {
            String fieldKey = (String) descriptor.f8781d;
            String label = (String) descriptor.f8782e;
            String rowKey = keyOf(fieldKey);
            Object existing = safeInvoke(findPreference, parent, rowKey);
            int rowIndex = index++;
            if (enabled) {
                String summary = label + "：" + extract(fieldKey, packageInfo);
                if (existing != null) {
                    call(existing, "setSummary", summary);
                    touched++;
                } else {
                    Object row = makePreference(classLoader, context, rowKey,
                            summary, baseOrder + 1 + rowIndex);
                    if (row != null) {
                        try {
                            addPreference.invoke(parent, row);
                            touched++;
                        } catch (Throwable t) {
                            HookLog.INSTANCE.e(xposedModule, TAG,
                                    "event=app_detail_add row=" + fieldKey
                                            + " result=fail msg=" + t.getMessage());
                        }
                    }
                }
            } else if (existing != null) {
                safeInvoke(removePreference, parent, existing);
                touched++;
            }
        }
        HookLog.INSTANCE.i(xposedModule, TAG, "event=app_detail_sync on=" + enabled
                + " touched=" + touched + " info=" + (packageInfo != null));
    }

    /** 反射取方法，失败返回 null（对应原包 runCatching）。 */
    private static Method safeMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getMethod(name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 反射调用，失败返回 null（对应原包 runCatching）。 */
    private static Object safeInvoke(Method method, Object target, Object... args) {
        if (method == null) return null;
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public final void install(XposedModule module, ClassLoader cl) {
        Object k6;
        Object k7;
        Object k8;
        Object k9;
        String str;
        Object k10;
        Object k11;
        Object k12;
        Object k13;
        Checks.f(module, "module");
        Checks.f(cl, "cl");
        try {
            k6 = cl.loadClass(CLS_CONTROLLER);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        Class cls = (Class) k6;
        if (cls == null) {
            HookLog.INSTANCE.w(module, TAG, "event=app_detail_install result=skip reason=class_not_found cls=com.android.settings.applications.appinfo.AppPackageNamePreferenceController");
            return;
        }
        Class<?> screenClass = screenClass(cl);
        ArrayList arrayList = new ArrayList();
        if (screenClass != null) {
            try {
                k7 = cls.getMethod("displayPreference", screenClass);
            } catch (Throwable th2) {
                k7 = kotlin.ResultKt.createFailure(th2);
            }
            if (k7 instanceof kotlin.Result.Failure) {
                k7 = null;
            }
            if (((Method) k7) != null) {
                arrayList.add(new FieldRef("displayPreference", ListFactory.F(screenClass)));
            }
        }
        try {
            k8 = cls.getMethod("refreshUi", null);
        } catch (Throwable th3) {
            k8 = kotlin.ResultKt.createFailure(th3);
        }
        if (k8 instanceof kotlin.Result.Failure) {
            k8 = null;
        }
        Method method = (Method) k8;
        LeashListSingleton sVar = LeashListSingleton.f8836d;
        if (method != null) {
            arrayList.add(new FieldRef("refreshUi", sVar));
        }
        try {
            k9 = cls.getMethod("getSummary", null);
        } catch (Throwable th4) {
            k9 = kotlin.ResultKt.createFailure(th4);
        }
        if (k9 instanceof kotlin.Result.Failure) {
            k9 = null;
        }
        if (((Method) k9) != null) {
            arrayList.add(new FieldRef("getSummary", sVar));
        }
        if (arrayList.isEmpty()) {
            HookLog.INSTANCE.w(module, TAG, "event=app_detail_install result=skip reason=method_not_found");
            return;
        }
        int size = arrayList.size();
        int i6 = 0;
        int i7 = 0;
        while (true) {
            str = "fail";
            if (i7 >= size) {
                break;
            }
            int i8 = i7 + 1;
            FieldRef fVar = (FieldRef) arrayList.get(i7);
            String str2 = (String) fVar.f8781d;
            Class[] clsArr = (Class[]) ((List) fVar.f8782e).toArray(new Class[i6]);
            Method method2;
            try {
                method2 = cls.getMethod(str2, (Class[]) Arrays.copyOf(clsArr, clsArr.length));
            } catch (Throwable thGet) {
                HookLog.INSTANCE.w(module, TAG, "event=app_detail_install result=skip reason=no_such_method method=" + str2);
                i7 = i8;
                i6 = 0;
                continue;
            }
            method2.setAccessible(true);
            AppDetailInfoHooks appDetailInfoHooks = INSTANCE;
            try {
                module.hook(method2).setId("settings_app_detail_" + str2).setPriority(50).setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(new DispatchHookerA(appDetailInfoHooks, module, str2, 0));
                k13 = Boolean.TRUE;
            } catch (Throwable th5) {
                k13 = kotlin.ResultKt.createFailure(th5);
            }
            Object obj = Boolean.FALSE;
            if (k13 instanceof kotlin.Result.Failure) {
                k13 = obj;
            }
            boolean booleanValue = ((Boolean) k13).booleanValue();
            HookLog hookLog = HookLog.INSTANCE;
            if (booleanValue) {
                str = "ok";
            }
            hookLog.i(module, TAG, "event=app_detail_install method=" + str2 + " result=" + str + " key=app_detail_info enabled=" + INSTANCE.switchOn(module));
            i7 = i8;
            i6 = 0;
        }
        Class<?> prefClass = prefClass(cl);
        try {
            k10 = cl.loadClass("androidx.preference.PreferenceViewHolder");
        } catch (Throwable th6) {
            k10 = kotlin.ResultKt.createFailure(th6);
        }
        if (k10 instanceof kotlin.Result.Failure) {
            k10 = null;
        }
        Class cls2 = (Class) k10;
        if (prefClass == null || cls2 == null) {
            return;
        }
        try {
            k11 = prefClass.getMethod("onBindViewHolder", cls2);
        } catch (Throwable th7) {
            k11 = kotlin.ResultKt.createFailure(th7);
        }
        Method method3 = (Method) (k11 instanceof kotlin.Result.Failure ? null : k11);
        if (method3 != null) {
            method3.setAccessible(true);
            try {
                module.hook(method3).setId("settings_app_detail_compact").setPriority(50).setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(new DispatchHookerB(0, this));
                k12 = Boolean.TRUE;
            } catch (Throwable th8) {
                k12 = kotlin.ResultKt.createFailure(th8);
            }
            Object obj2 = Boolean.FALSE;
            if (k12 instanceof kotlin.Result.Failure) {
                k12 = obj2;
            }
            HookLog.INSTANCE.i(module, TAG, "event=app_detail_compact result=".concat(((Boolean) k12).booleanValue() ? "ok" : "fail"));
        }
    }
}

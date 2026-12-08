package com.Nevkythera.OnyxUIEnhance.Nevis.xposed;

import android.content.Context;
import android.content.Intent;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.PrefixCompat;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.HookTarget;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Results;

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复 / 244 补双语】设置首页添加「Nevis 设置 / Nevis Settings」入口，
 * 副标题「Dream goes on」（中英一致）。
 *
 * 作用域：{@code com.android.settings}；配置键：{@code show_nevis_settings_entry（默认开启）}（与 UI 侧 NevisConfig 一致）。
 *
 * <p>来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * <p><b>还原程度：编译级</b> —— jadx 未能反编译的方法仍是占位实现，R8 synthetic
 * lambda 回调由 {@code DispatchHookerA/B} 等编译期桩替代，运行期不会执行原回调逻辑。
 * 按要求许可，变量名（{@code k6}/{@code th2} 等 jadx 生成名）不做全局重命名：同一短名在
 * 不同方法含义不同，机械替换易破坏编译；仅在关键方法内做语义化重命名并补充注释。
 */
public final class SettingsHomeEntryHooks {
    public static final int $stable = 0;
    private static final String CLS_GROUP = "androidx.preference.PreferenceGroup";
    private static final String CLS_LISTENER = "androidx.preference.Preference$OnPreferenceClickListener";
    private static final String CLS_PREF = "androidx.preference.Preference";
    private static final String CLS_TOPLEVEL = "com.android.settings.homepage.TopLevelSettings";
    private static final String ENTRY_KEY = "nevis_settings_entry";
    /**
     * ★ v287：回到 247 的「紧跟 OnyxUI 设置（Onyx 磁贴）」位置 —— 复刻原实现。
     * androidx.preference 按 order 升序排列；Onyx 磁贴的 order 约为 -1xxx，
     * 本入口用 -1000 排在它之后（下方）。250 曾改 Integer.MAX_VALUE 置底，
     * 287 按设计要求改回 -1000，入口回到 OnyxUI 设置卡片下方。
     * 父容器仍固定 PreferenceScreen 根部（247 的「错显示在 Android版本」修复不变）。
     */
    private static final int ENTRY_ORDER = -1000;
    private static final String KEY_ENTRY = "show_nevis_settings_entry";
    private static final String KEY_MASTER = "master_switch";
    private static final String NEVIS_MAIN = "com.Nevkythera.OnyxUIEnhance.Nevis.MainActivity";
    private static final String NEVIS_PKG = "com.Nevkythera.OnyxUIEnhance.Nevis";
    /** 244：设置首页入口文案（中文 / 英文）。副标题中英一致，均为 "Dream goes on"。 */
    private static final String NEVIS_TITLE_ZH = "Nevis 设置";
    private static final String NEVIS_TITLE_EN = "Nevis Settings";
    private static final String NEVIS_SUMMARY = "Dream goes on";
    private static final String PREFS = "nevis_prefs";
    private static final String TAG = "Nevis.SettingsHomeEntry";
    /**
     * ★ v286：设置首页 Fragment 类缓存，供 sync() 做运行时类型守卫。
     * 原因：install 里从 TopLevelSettings 反射拿到的 onResume / onCategoriesChanged，
     * 其 Method 声明类都是父类 DashboardFragment（TopLevelSettings 未重写），
     * libxposed 按声明类 hook ⇒ 所有设置子页面（分级界面）都会回调 sync()，
     * 导致「Nevis 设置」入口被注入到每个子页面。必须在 sync() 里用本类做 isInstance 守卫。
     */
    private static volatile Class<?> sTopLevelClass;
    public static final SettingsHomeEntryHooks INSTANCE = new SettingsHomeEntryHooks();
    private static final String[] ICON_NAMES = {"ic_settings_24dp", "ic_settings_main", "ic_settings_system_dashboard_white"};

    private SettingsHomeEntryHooks() {
    }

    /**
     * 【244】入口标题：zh「Nevis 设置」/ en「Nevis Settings」；副标题中英一致
     * 「Dream goes on」。本 hook 运行在 com.android.settings 进程，无法直接引用模块
     * 的 R.string，因此优先用 createPackageContext 按资源名从模块包取（自动跟随系统
     * 语言），取不到时按 Locale 调整到内置常量，保证任何 ROM 上都有正确文案。
     */
    private static final String entryTitle(Context context) {
        String s = moduleString(context, "nevis_settings_entry_title");
        if (s != null) return s;
        return "zh".equals(java.util.Locale.getDefault().getLanguage())
                ? NEVIS_TITLE_ZH : NEVIS_TITLE_EN;
    }

    private static final String entrySummary(Context context) {
        String s = moduleString(context, "nevis_settings_entry_summary");
        return s != null ? s : NEVIS_SUMMARY;
    }

    private static final String moduleString(Context context, String name) {
        try {
            Context mod = context.createPackageContext(NEVIS_PKG, 0);
            int id = mod.getResources().getIdentifier(name, "string", NEVIS_PKG);
            if (id != 0) return mod.getResources().getString(id);
        } catch (Throwable ignored) {
            // 模块未安装 / 分包资源不可见：调整到内置常量。
        }
        return null;
    }

    private final Object childAt(Object obj, int i6) {
        Object k6;
        try {
            k6 = obj.getClass().getMethod("getPreference", Integer.TYPE).invoke(obj, Integer.valueOf(i6));
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            return null;
        }
        return k6;
    }

    private final void collect(Object obj, Class<?> cls, List<Object> list, int i6) {
        if (i6 > 4) {
            return;
        }
        Object noArg = noArg(obj, "getPreferenceCount");
        Integer num = noArg instanceof Integer ? (Integer) noArg : null;
        if (num != null) {
            int intValue = num.intValue();
            for (int i7 = 0; i7 < intValue; i7++) {
                Object childAt = childAt(obj, i7);
                if (childAt != null) {
                    list.add(childAt);
                    if (cls != null && cls.isInstance(childAt)) {
                        collect(childAt, cls, list, i6 + 1);
                    }
                }
            }
        }
    }

    private final Object findOnyxTile(XposedModule xposedModule, Object obj, Class<?> cls) {
        String str;
        String obj2;
        ArrayList arrayList = new ArrayList();
        int i6 = 0;
        collect(obj, cls, arrayList, 0);
        StringBuilder sb = new StringBuilder();
        int size = arrayList.size();
        Object obj3 = null;
        while (i6 < size) {
            Object obj4 = arrayList.get(i6);
            i6++;
            Object noArg = noArg(obj4, "getKey");
            String str2 = "";
            if (noArg == null || (str = noArg.toString()) == null) {
                str = "";
            }
            Object noArg2 = noArg(obj4, "getTitle");
            if (noArg2 != null && (obj2 = noArg2.toString()) != null) {
                str2 = obj2;
            }
            if (sb.length() < 900) {
                sb.append(str);
                sb.append('|');
                sb.append(str2);
                sb.append(',');
            }
            if (obj3 == null) {
                boolean j02 = PrefixCompat.j0(str, "crdroid", true);
                boolean j03 = PrefixCompat.j0(str2, "onyxui", true);
                if (j02 || j03) {
                    obj3 = obj4;
                }
            }
        }
        HookLog hookLog = HookLog.INSTANCE;
        hookLog.i(xposedModule, TAG, "event=nevis_scan count=" + arrayList.size() + " list=" + ((Object) sb));
        if (obj3 == null) {
            hookLog.w(xposedModule, TAG, "event=nevis_tile result=not_found");
            return obj3;
        }
        hookLog.i(xposedModule, TAG, "event=nevis_tile result=found key=" + noArg(obj3, "getKey") + " title=" + noArg(obj3, "getTitle"));
        return obj3;
    }

    private final int iconResId(Context context) {
        Object k6;
        Object k7;
        for (String str : ICON_NAMES) {
            try {
                k6 = Integer.valueOf(context.getResources().getIdentifier(str, "drawable", "com.android.settings"));
            } catch (Throwable th) {
                k6 = kotlin.ResultKt.createFailure(th);
            }
            if (k6 instanceof kotlin.Result.Failure) {
                k6 = 0;
            }
            int intValue = ((Number) k6).intValue();
            if (intValue != 0) {
                return intValue;
            }
            try {
                k7 = Integer.valueOf(context.getClassLoader().loadClass("com.android.settings.R$drawable").getField(str).getInt(null));
            } catch (Throwable th2) {
                k7 = kotlin.ResultKt.createFailure(th2);
            }
            if (k7 instanceof kotlin.Result.Failure) {
                k7 = 0;
            }
            int intValue2 = ((Number) k7).intValue();
            if (intValue2 != 0) {
                return intValue2;
            }
        }
        return 0;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$4$0$0(SettingsHomeEntryHooks settingsHomeEntryHooks, XposedModule xposedModule, String str, XposedInterface.Chain chain) throws Throwable {
        Checks.f(chain, "chain");
        Object proceed = chain.proceed();
        try {
            Object thisObject = chain.getThisObject();
            Checks.e(thisObject, "getThisObject(...)");
            settingsHomeEntryHooks.sync(xposedModule, thisObject);
            return proceed;
        } catch (Throwable th) {
            HookLog.INSTANCE.e(xposedModule, TAG, "event=nevis_hook_error id=" + str + " msg=" + th.getMessage());
            return proceed;
        }
    }

    private final void launchMain(XposedModule xposedModule, Context context) {
        Object k6;
        if (context == null) {
            return;
        }
        try {
            Intent intent = new Intent();
            intent.setClassName("com.Nevkythera.OnyxUIEnhance.Nevis", NEVIS_MAIN);
            intent.addFlags(268435456);
            context.startActivity(intent);
            k6 = kotlin.Unit.INSTANCE;
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        Throwable a2 = Results.exceptionOrNull(k6);
        if (a2 != null) {
            HookLog.INSTANCE.e(xposedModule, TAG, "event=nevis_launch result=fail msg=" + a2.getMessage());
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:6:0x001e  */
    /* JADX WARN: Removed duplicated region for block: B:9:? A[RETURN, SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /**
     * 调用目标对象的无参方法并返回结果；对象为空、方法不存在或抛异常时返回 null。
     * 原包用 Kotlin runCatching 包裹（w4.h 为 Result.Failure），此处按 smali 等价还原。
     */
    private final Object noArg(Object target, String methodName) {
        if (target == null) return null;
        try {
            Method m = target.getClass().getMethod(methodName, (Class<?>[]) null);
            return m != null ? m.invoke(target, (Object[]) null) : null;
        } catch (Throwable ignored) {
            return null;
        }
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
        if (hookConfigCache2.contains("show_nevis_settings_entry")) {
            return hookConfigCache2.getBoolean("show_nevis_settings_entry", true);
        }
        try {
            k7 = Boolean.valueOf(xposedModule.getRemotePreferences("nevis_prefs").getBoolean("show_nevis_settings_entry", true));
        } catch (Throwable th2) {
            k7 = kotlin.ResultKt.createFailure(th2);
        }
        Object obj2 = Boolean.TRUE;
        if (k7 instanceof kotlin.Result.Failure) {
            k7 = obj2;
        }
        return ((Boolean) k7).booleanValue();
    }

    /* JADX WARN: Removed duplicated region for block: B:91:0x020f  */
    /* JADX WARN: Removed duplicated region for block: B:94:0x022a  */
    /* JADX WARN: Removed duplicated region for block: B:96:0x022d A[ORIG_RETURN, RETURN] */
    /* JADX WARN: Removed duplicated region for block: B:97:0x022e A[EXC_TOP_SPLITTER, SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    /**
     * 【0.2.47 主入口还原】在「设置」首页的 Onyx 磁贴后插入「Nevis 设置」入口。
     *
     * <p>依据原包 badcode 产物与 smali（732 指令）：新建一个 Preference（标题「Nevis 设置」/
     * 「Nevis Settings」、摘要「Dream goes on」、可点击），并通过动态代理挂上 OnPreferenceClickListener，
     * <p>★ 247：入口固定挂在 PreferenceScreen 根部，不再跟随任何锚点分组。246 曾用
     * Onyx 磁贴的 parent 作为父容器，本机 ROM 上那是「Android版本」所在分组，导致入口错位。
     * Onyx 磁贴现在只用来取 Context，找不到时退回 PreferenceScreen 自身。
     * ★ 250：order 由 -1000（247 置顶）改为 Integer.MAX_VALUE（置底），设计要求
     * 「Nevis 设置」卡片放在设置首页最底部。
     * 点击时由 {@link #sync$lambda$9$0} 拉起模块 MainActivity。开关关闭则移除该入口。
     *
     * <p>原 jadx 输出为 "Method not decompiled"，此处按可见语义重写；
     * 所有反射调用均包 try/catch，失败只记日志，不影响设置首页本身。
     */
    /**
     * ★ v286：运行时类型守卫——仅当 fragment 是设置首页 TopLevelSettings 的实例才返回 true。
     * 之所以需要它：hook 的 onResume/onCategoriesChanged 方法声明在 DashboardFragment，
     * 所有设置子页面都继承并会触发 sync()；单靠「hook 哪个类」无法区分首页与子页，
     * 必须在回调发生时按 fragment 的真实类型过滤，杜绝入口出现在分级界面。
     */
    private final boolean isSettingsHome(final XposedModule xposedModule, Object fragment) {
        if (fragment == null) return false;
        Class<?> top = sTopLevelClass;
        if (top == null) {
            ClassLoader cl = fragment.getClass().getClassLoader();
            if (cl == null) return false;
            try {
                top = cl.loadClass(CLS_TOPLEVEL);
                sTopLevelClass = top;
            } catch (Throwable t) {
                HookLog.INSTANCE.e(xposedModule, TAG,
                        "event=nevis_guard result=fail reason=class_load " + t.getMessage());
                return false;
            }
        }
        boolean home = top.isInstance(fragment);
        HookLog.INSTANCE.i(xposedModule, TAG, "event=nevis_guard result="
                + (home ? "home" : "skip") + " fragment=" + fragment.getClass().getName());
        return home;
    }

    private final void sync(final XposedModule xposedModule, Object fragment) {
        // ★ v286：先做类型守卫，非设置首页（分级/子页面）一律不注入入口。
        if (!isSettingsHome(xposedModule, fragment)) return;
        Object screen = noArg(fragment, "getPreferenceScreen");
        ClassLoader classLoader = fragment.getClass().getClassLoader();
        if (screen == null || classLoader == null) return;

        Class<?> prefClass;
        Class<?> groupClass;
        Class<?> listenerClass;
        try {
            prefClass = classLoader.loadClass(CLS_PREF);
            groupClass = classLoader.loadClass(CLS_GROUP);
            listenerClass = classLoader.loadClass(CLS_LISTENER);
        } catch (Throwable t) {
            HookLog.INSTANCE.e(xposedModule, TAG,
                    "event=nevis_sync result=skip reason=pref_class_null");
            return;
        }
        if (prefClass == null) {
            HookLog.INSTANCE.e(xposedModule, TAG,
                    "event=nevis_sync result=skip reason=pref_class_null");
            return;
        }
        Class<?> lookupClass = groupClass != null ? groupClass : screen.getClass();
        Method findPreference = safeMethod(lookupClass, "findPreference", CharSequence.class);
        Method addPreference = safeMethod(lookupClass, "addPreference", prefClass);
        Method removePreference = safeMethod(lookupClass, "removePreference", prefClass);
        if (findPreference == null || addPreference == null || removePreference == null) {
            HookLog.INSTANCE.e(xposedModule, TAG, "event=nevis_methods result=fail find="
                    + (findPreference != null) + " add=" + (addPreference != null)
                    + " remove=" + (removePreference != null));
            return;
        }

        Object anchorTile = findOnyxTile(xposedModule, screen, groupClass);
        // ★ 247：锚点仅用来取 Context，不再决定入口的父容器。
        //   246 用 anchorTile.getParent() 作为父容器，本机 ROM 上那个分组恰好是
        //   「Android版本」所在分组，于是「Nevis 设置」被错误显示在那里。
        //   现在统一挂到 PreferenceScreen 根部。
        // ★ v287：order 改为「Onyx 磁贴 order + 1」，让入口紧跟在 OnyxUI 设置卡片**下方**。
        //   动态读取而非固定值：247 用 -1000 只是碰巧在本机置顶，250 用 MAX 置底，
        //   两者都不能保证「紧随磁贴」。找不到磁贴时调整 ENTRY_ORDER（-1000，247 行为）。
        final int entryOrder = resolveEntryOrder(anchorTile);
        Object contextSource = anchorTile != null ? anchorTile : screen;
        Object ctxObj = noArg(contextSource, "getContext");
        final Context context = ctxObj instanceof Context ? (Context) ctxObj : null;
        if (context == null) {
            HookLog.INSTANCE.e(xposedModule, TAG,
                    "event=nevis_sync result=skip reason=ctx_null");
            return;
        }

        Object existing = safeInvoke(findPreference, screen, ENTRY_KEY);
        boolean enabled = switchOn(xposedModule);
        if (!enabled) {
            if (existing != null) safeInvoke(removePreference, screen, existing);
            HookLog.INSTANCE.i(xposedModule, TAG,
                    "event=nevis_sync on=false removed=" + (existing != null));
            return;
        }
        if (existing != null) {
            Object oldParent = noArg(existing, "getParent");
            if (oldParent == null || oldParent == screen) {
                // 已在根部：只把 order 校正为「Onyx 磁贴下方」，避免重复添加。
                try {
                    prefClass.getMethod("setOrder", Integer.TYPE).invoke(existing,
                            Integer.valueOf(entryOrder));
                } catch (Throwable ignored) { }
                return;
            }
            // 旧版本把它加进了子分组（如「Android版本」）：先摘掉，下面重新挂到根部。
            safeInvoke(removePreference, oldParent, existing);
        }
        int iconResId = iconResId(context);

        Object entry = null;
        try {
            entry = prefClass.getConstructor(Context.class).newInstance(context);
            prefClass.getMethod("setKey", String.class).invoke(entry, ENTRY_KEY);
            prefClass.getMethod("setTitle", CharSequence.class).invoke(entry, entryTitle(context));
            prefClass.getMethod("setSummary", CharSequence.class).invoke(entry, entrySummary(context));
            prefClass.getMethod("setSelectable", Boolean.TYPE).invoke(entry, Boolean.TRUE);
            prefClass.getMethod("setOrder", Integer.TYPE).invoke(entry,
                    Integer.valueOf(entryOrder));
            if (iconResId != 0) {
                prefClass.getMethod("setIcon", Integer.TYPE).invoke(entry,
                        Integer.valueOf(iconResId));
            }
            final Object entryRef = entry;
            prefClass.getMethod("setOnPreferenceClickListener", listenerClass).invoke(entry,
                    java.lang.reflect.Proxy.newProxyInstance(classLoader, new Class[]{listenerClass},
                            new java.lang.reflect.InvocationHandler() {
                                @Override
                                public Object invoke(Object proxy, Method method,
                                                     Object[] args) throws Throwable {
                                    return SettingsHomeEntryHooks.sync$lambda$9$0(
                                            SettingsHomeEntryHooks.this, xposedModule,
                                            context, entryRef, proxy, method, args);
                                }
                            }));
        } catch (Throwable t) {
            HookLog.INSTANCE.e(xposedModule, TAG,
                    "event=nevis_create result=fail msg=" + t.getMessage());
            entry = null;
        }
        if (entry == null) return;

        boolean added;
        try {
            addPreference.invoke(screen, entry);
            added = true;
        } catch (Throwable t) {
            HookLog.INSTANCE.e(xposedModule, TAG,
                    "event=nevis_add result=fail msg=" + t.getMessage());
            added = false;
        }
        HookLog.INSTANCE.i(xposedModule, TAG, "event=nevis_add result="
                + (added ? "ok" : "fail") + " on=" + true + " icon=" + iconResId
                + " parent=" + screen.getClass().getSimpleName()
                + " order=" + entryOrder);
    }

    /**
     * ★ v287：解析入口 order —— Onyx 磁贴 order + 1（紧跟其下方）。
     * 找不到磁贴 / order 异常时调整 [ENTRY_ORDER]（-1000，247 的置顶行为）。
     */
    private final int resolveEntryOrder(Object anchorTile) {
        if (anchorTile == null) return ENTRY_ORDER;
        Object order = noArg(anchorTile, "getOrder");
        if (order instanceof Number) {
            int o = ((Number) order).intValue();
            // 避免 MAX 溢出：磁贴已是最大值时无法再 +1，退回它自身的 order（同 order 按添加顺序，
            // 我们最后 add ⇒ 仍在磁贴下方）。
            return o == Integer.MAX_VALUE ? o : o + 1;
        }
        return ENTRY_ORDER;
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

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object sync$lambda$9$0(SettingsHomeEntryHooks settingsHomeEntryHooks, XposedModule xposedModule, Context context, Object obj, Object obj2, Method method, Object[] objArr) throws Throwable {
        if (Checks.b(method.getName(), "onPreferenceClick")) {
            settingsHomeEntryHooks.launchMain(xposedModule, context);
            return Boolean.TRUE;
        }
        if (objArr == null) {
            objArr = new Object[0];
        }
        return method.invoke(obj, Arrays.copyOf(objArr, objArr.length));
    }

    public final void install(XposedModule module, ClassLoader cl) {
        Object k6;
        Object k7;
        Object k11;
        Checks.f(module, "module");
        Checks.f(cl, "cl");
        ArrayList arrayList = new ArrayList();
        try {
            k6 = cl.loadClass(CLS_TOPLEVEL);
        } catch (Throwable th) {
            k6 = kotlin.ResultKt.createFailure(th);
        }
        if (k6 instanceof kotlin.Result.Failure) {
            k6 = null;
        }
        Class cls = (Class) k6;
        if (cls != null) {
            try {
                k7 = cls.getMethod("onResume", null);
            } catch (Throwable th2) {
                k7 = kotlin.ResultKt.createFailure(th2);
            }
            if (k7 instanceof kotlin.Result.Failure) {
                k7 = null;
            }
            Method method = (Method) k7;
            if (method != null) {
                arrayList.add(new HookTarget(cls, method, "toplevel_onResume"));
            }
            // ★ v284：首页 PreferenceScreen 异步填充，onResume 时可能尚未加载完，
            //   onCategoriesChanged（继承自 DashboardFragment）会在分类就绪后再次同步，
            //   保证入口稳定挂在首页根部。仅对 TopLevelSettings 钩，不污染子页面。
            Method categoriesChanged = safeMethod(cls, "onCategoriesChanged", Set.class);
            if (categoriesChanged != null) {
                arrayList.add(new HookTarget(cls, categoriesChanged, "toplevel_onCategoriesChanged"));
            }
        }
        // ★★ v284：移除 DashboardFragment 的 onResume / onCategoriesChanged hook。
        //   原因：所有设置子页面都继承 DashboardFragment，钩它会导致「Nevis 设置」入口
        //   被注入到每一个子页面的 PreferenceScreen。
        //   Android 设置是单 Activity（com.android.settings.Settings）多 Fragment 架构，
        //   无法用 Activity 类名区分首页与子页，只能靠 Fragment 类区分：
        //   TopLevelSettings 是设置首页专属 Fragment，仅保留它的 onResume 即可只在首页显示。
        if (arrayList.isEmpty()) {
            HookLog.INSTANCE.w(module, TAG, "event=nevis_install result=skip reason=no_target");
            return;
        }
        int size = arrayList.size();
        int i6 = 0;
        while (i6 < size) {
            Object obj = arrayList.get(i6);
            i6++;
            HookTarget kVar = (HookTarget) obj;
            Class cls3 = (Class) kVar.f8788d;
            Method method4 = (Method) kVar.f8789e;
            String str = (String) kVar.f8790f;
            method4.setAccessible(true);
            SettingsHomeEntryHooks settingsHomeEntryHooks = INSTANCE;
            try {
                module.hook(method4).setId("settings_home_entry_" + str).setPriority(50).setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(new DispatchHookerA(settingsHomeEntryHooks, module, str, 3));
                k11 = Boolean.TRUE;
            } catch (Throwable th6) {
                k11 = kotlin.ResultKt.createFailure(th6);
            }
            Throwable a2 = Results.exceptionOrNull(k11);
            if (a2 != null) {
                HookLog.INSTANCE.e(module, TAG, "event=nevis_hook result=fail id=" + str + " msg=" + a2.getMessage());
                k11 = Boolean.FALSE;
            }
            boolean booleanValue = ((Boolean) k11).booleanValue();
            HookLog hookLog = HookLog.INSTANCE;
            String simpleName = cls3.getSimpleName();
            String str2 = booleanValue ? "ok" : "fail";
            hookLog.i(module, TAG, "event=nevis_install id=" + str + " cls=" + simpleName + " result=" + str2 + " enabled=" + INSTANCE.switchOn(module));
        }
    }
}

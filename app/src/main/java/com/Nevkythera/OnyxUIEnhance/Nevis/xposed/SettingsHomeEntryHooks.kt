package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.Context
import android.content.Intent
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.HookTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.PrefixCompat
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.Locale

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复 / 244 补双语】设置首页添加「Nevis 设置 / Nevis Settings」入口，
 * 副标题「Dream goes on」（中英一致）。
 *
 * 作用域：com.android.settings；配置键：show_nevis_settings_entry（默认开启）。
 * 还原程度：编译级 —— jadx 的 Result.Failure 冗余模式清理为 runCatching 等价写法；
 * R8 synthetic lambda 回调由 DispatchHookerA 桩替代，静态签名保持与 Java 版一致。
 */
class SettingsHomeEntryHooks private constructor() {
    private fun childAt(obj: Any, index: Int): Any? =
        runCatching { obj.javaClass.getMethod("getPreference", Int::class.javaPrimitiveType).invoke(obj, index) }.getOrNull()

    private fun collect(obj: Any, cls: Class<*>?, out: MutableList<Any>, depth: Int) {
        if (depth > 4) return
        val num = noArg(obj, "getPreferenceCount") as? Int ?: return
        for (i in 0 until num) {
            val child = childAt(obj, i) ?: continue
            out.add(child)
            if (cls != null && cls.isInstance(child)) collect(child, cls, out, depth + 1)
        }
    }

    private fun findOnyxTile(module: XposedModule, obj: Any, cls: Class<*>?): Any? {
        val collected = ArrayList<Any>()
        collect(obj, cls, collected, 0)
        val sb = StringBuilder()
        var found: Any? = null
        for (item in collected) {
            val key = noArg(item, "getKey")?.toString() ?: ""
            val title = noArg(item, "getTitle")?.toString() ?: ""
            if (sb.length < 900) sb.append(key).append('|').append(title).append(',')
            if (found == null && (PrefixCompat.j0(key, "crdroid", true) || PrefixCompat.j0(title, "onyxui", true))) {
                found = item
            }
        }
        HookLog.i(module, TAG, "event=nevis_scan count=${collected.size} list=$sb")
        if (found == null) {
            HookLog.w(module, TAG, "event=nevis_tile result=not_found")
            return null
        }
        HookLog.i(module, TAG, "event=nevis_tile result=found key=${noArg(found, "getKey")} title=${noArg(found, "getTitle")}")
        return found
    }

    private fun iconResId(context: Context): Int {
        for (name in ICON_NAMES) {
            val byIdentifier = runCatching {
                context.resources.getIdentifier(name, "drawable", "com.android.settings")
            }.getOrDefault(0)
            if (byIdentifier != 0) return byIdentifier
            val byField = runCatching {
                context.classLoader.loadClass("com.android.settings.R\$drawable").getField(name).getInt(null)
            }.getOrDefault(0)
            if (byField != 0) return byField
        }
        return 0
    }

    private fun launchMain(module: XposedModule, context: Context?) {
        if (context == null) return
        runCatching {
            val intent = Intent()
            intent.setClassName(NEVIS_PKG, NEVIS_MAIN)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure { HookLog.e(module, TAG, "event=nevis_launch result=fail msg=${it.message}") }
    }

    /** 调用目标对象的无参方法并返回结果；失败返回 null。 */
    private fun noArg(target: Any?, methodName: String): Any? {
        if (target == null) return null
        return runCatching { target.javaClass.getMethod(methodName).invoke(target) }.getOrNull()
    }

    private fun switchOn(module: XposedModule): Boolean {
        val master = if (HookConfigCache.contains(KEY_MASTER)) {
            HookConfigCache.getBoolean(KEY_MASTER, true)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_MASTER, true) }.getOrDefault(true)
        }
        if (!master) return false
        return if (HookConfigCache.contains(KEY_ENTRY)) {
            HookConfigCache.getBoolean(KEY_ENTRY, true)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_ENTRY, true) }.getOrDefault(true)
        }
    }

    /** v286：仅当 fragment 是设置首页 TopLevelSettings 的实例才返回 true。 */
    private fun isSettingsHome(module: XposedModule, fragment: Any?): Boolean {
        if (fragment == null) return false
        var top = sTopLevelClass
        if (top == null) {
            val cl = fragment.javaClass.classLoader ?: return false
            top = runCatching { cl.loadClass(CLS_TOPLEVEL) }.getOrElse {
                HookLog.e(module, TAG, "event=nevis_guard result=fail reason=class_load ${it.message}")
                return false
            }
            sTopLevelClass = top
        }
        val home = top.isInstance(fragment)
        HookLog.i(module, TAG, "event=nevis_guard result=${if (home) "home" else "skip"} fragment=${fragment.javaClass.name}")
        return home
    }

    private fun sync(module: XposedModule, fragment: Any?) {
        if (!isSettingsHome(module, fragment)) return
        val screen = noArg(fragment, "getPreferenceScreen") ?: return
        val classLoader = fragment!!.javaClass.classLoader ?: return

        val prefClass: Class<*>
        val groupClass: Class<*>?
        val listenerClass: Class<*>
        try {
            prefClass = classLoader.loadClass(CLS_PREF)
            groupClass = runCatching { classLoader.loadClass(CLS_GROUP) }.getOrNull()
            listenerClass = classLoader.loadClass(CLS_LISTENER)
        } catch (t: Throwable) {
            HookLog.e(module, TAG, "event=nevis_sync result=skip reason=pref_class_null")
            return
        }
        val lookupClass = groupClass ?: screen.javaClass
        val findPreference = safeMethod(lookupClass, "findPreference", CharSequence::class.java)
        val addPreference = safeMethod(lookupClass, "addPreference", prefClass)
        val removePreference = safeMethod(lookupClass, "removePreference", prefClass)
        if (findPreference == null || addPreference == null || removePreference == null) {
            HookLog.e(
                module, TAG,
                "event=nevis_methods result=fail find=${findPreference != null} add=${addPreference != null} remove=${removePreference != null}"
            )
            return
        }

        val anchorTile = findOnyxTile(module, screen, groupClass)
        val entryOrder = resolveEntryOrder(anchorTile)
        val contextSource = anchorTile ?: screen
        val context = noArg(contextSource, "getContext") as? Context ?: run {
            HookLog.e(module, TAG, "event=nevis_sync result=skip reason=ctx_null")
            return
        }

        val existing = safeInvoke(findPreference, screen, ENTRY_KEY)
        val enabled = switchOn(module)
        if (!enabled) {
            if (existing != null) safeInvoke(removePreference, screen, existing)
            HookLog.i(module, TAG, "event=nevis_sync on=false removed=${existing != null}")
            return
        }
        if (existing != null) {
            val oldParent = noArg(existing, "getParent")
            if (oldParent == null || oldParent === screen) {
                runCatching { prefClass.getMethod("setOrder", Int::class.javaPrimitiveType).invoke(existing, entryOrder) }
                return
            }
            safeInvoke(removePreference, oldParent, existing)
        }
        val iconRes = iconResId(context)

        var entry: Any? = null
        try {
            entry = prefClass.getConstructor(Context::class.java).newInstance(context)
            prefClass.getMethod("setKey", String::class.java).invoke(entry, ENTRY_KEY)
            prefClass.getMethod("setTitle", CharSequence::class.java).invoke(entry, entryTitle(context))
            prefClass.getMethod("setSummary", CharSequence::class.java).invoke(entry, entrySummary(context))
            prefClass.getMethod("setSelectable", Boolean::class.javaPrimitiveType).invoke(entry, true)
            prefClass.getMethod("setOrder", Int::class.javaPrimitiveType).invoke(entry, entryOrder)
            if (iconRes != 0) prefClass.getMethod("setIcon", Int::class.javaPrimitiveType).invoke(entry, iconRes)
            val entryRef = entry
            prefClass.getMethod("setOnPreferenceClickListener", listenerClass).invoke(
                entry,
                Proxy.newProxyInstance(classLoader, arrayOf(listenerClass)) { proxy, method, args ->
                    `sync$lambda$9$0`(this, module, context, entryRef, proxy, method, args)
                }
            )
        } catch (t: Throwable) {
            HookLog.e(module, TAG, "event=nevis_create result=fail msg=${t.message}")
            entry = null
        }
        entry ?: return

        var addedOk = true
        runCatching { addPreference.invoke(screen, entry) }
            .onFailure {
                HookLog.e(module, TAG, "event=nevis_add result=fail msg=${it.message}")
                addedOk = false
            }
        HookLog.i(
            module, TAG,
            "event=nevis_add result=${if (addedOk) "ok" else "fail"} on=true icon=$iconRes" +
                " parent=${screen.javaClass.simpleName} order=$entryOrder"
        )
    }

    /** ★ v287：入口 order = Onyx 磁贴 order + 1（紧跟下方）；找不到磁贴用 ENTRY_ORDER。 */
    private fun resolveEntryOrder(anchorTile: Any?): Int {
        if (anchorTile == null) return ENTRY_ORDER
        val order = noArg(anchorTile, "getOrder") as? Number ?: return ENTRY_ORDER
        val o = order.toInt()
        return if (o == Int.MAX_VALUE) o else o + 1
    }

    private fun entryTitle(context: Context): String {
        moduleString(context, "nevis_settings_entry_title")?.let { return it }
        return if ("zh" == Locale.getDefault().language) NEVIS_TITLE_ZH else NEVIS_TITLE_EN
    }

    private fun entrySummary(context: Context): String =
        moduleString(context, "nevis_settings_entry_summary") ?: NEVIS_SUMMARY

    private fun moduleString(context: Context, name: String): String? = runCatching {
        val mod = context.createPackageContext(NEVIS_PKG, 0)
        val id = mod.resources.getIdentifier(name, "string", NEVIS_PKG)
        if (id != 0) mod.resources.getString(id) else null
    }.getOrNull()

    private fun safeMethod(cls: Class<*>, name: String, vararg params: Class<*>): Method? =
        runCatching { cls.getMethod(name, *params) }.getOrNull()

    private fun safeInvoke(method: Method?, target: Any?, vararg args: Any?): Any? {
        if (method == null) return null
        return runCatching { method.invoke(target, *args) }.getOrNull()
    }

    fun install(module: XposedModule, cl: ClassLoader) {
        Checks.f(module, "module")
        Checks.f(cl, "cl")
        val targets = ArrayList<HookTarget>()
        val topCls = runCatching { cl.loadClass(CLS_TOPLEVEL) }.getOrNull()
        if (topCls != null) {
            val onResume = runCatching { topCls.getMethod("onResume") }.getOrNull()
            if (onResume != null) targets.add(HookTarget(topCls, onResume, "toplevel_onResume"))
            val categoriesChanged = safeMethod(topCls, "onCategoriesChanged", Set::class.java)
            if (categoriesChanged != null) targets.add(HookTarget(topCls, categoriesChanged, "toplevel_onCategoriesChanged"))
        }
        if (targets.isEmpty()) {
            HookLog.w(module, TAG, "event=nevis_install result=skip reason=no_target")
            return
        }
        for (target in targets) {
            val cls = target.f8788d as? Class<*> ?: continue
            val method = target.f8789e as? Method ?: continue
            val tag = target.f8790f as? String ?: continue
            method.isAccessible = true
            val ok = runCatching {
                module.hook(method).setId("settings_home_entry_$tag").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept(DispatchHookerA(INSTANCE, module, tag, 3))
                true
            }.getOrDefault(false)
            HookLog.i(module, TAG, "event=nevis_install id=$tag cls=${cls.simpleName} result=${if (ok) "ok" else "fail"} enabled=${switchOn(module)}")
        }
    }

    companion object {
        @JvmField val INSTANCE = SettingsHomeEntryHooks()

        private const val CLS_GROUP = "androidx.preference.PreferenceGroup"
        private const val CLS_LISTENER = "androidx.preference.Preference\$OnPreferenceClickListener"
        private const val CLS_PREF = "androidx.preference.Preference"
        private const val CLS_TOPLEVEL = "com.android.settings.homepage.TopLevelSettings"
        private const val ENTRY_KEY = "nevis_settings_entry"
        private const val ENTRY_ORDER = -1000
        private const val KEY_ENTRY = "show_nevis_settings_entry"
        private const val KEY_MASTER = "master_switch"
        private const val NEVIS_MAIN = "com.Nevkythera.OnyxUIEnhance.Nevis.MainActivity"
        private const val NEVIS_PKG = "com.Nevkythera.OnyxUIEnhance.Nevis"
        private const val NEVIS_TITLE_ZH = "Nevis 设置"
        private const val NEVIS_TITLE_EN = "Nevis Settings"
        private const val NEVIS_SUMMARY = "Dream goes on"
        private const val PREFS = "nevis_prefs"
        private const val TAG = "Nevis.SettingsHomeEntry"

        @Volatile private var sTopLevelClass: Class<*>? = null

        private val ICON_NAMES = arrayOf("ic_settings_24dp", "ic_settings_main", "ic_settings_system_dashboard_white")

        /** DispatchHookerA(variant=3) 转发入口。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$4$0$0`(
            self: SettingsHomeEntryHooks,
            module: XposedModule,
            id: String?,
            chain: XposedInterface.Chain,
        ): Any? {
            Checks.f(chain, "chain")
            val proceed = chain.proceed()
            try {
                val thisObject = chain.thisObject
                Checks.e(thisObject, "getThisObject(...)")
                self.sync(module, thisObject)
                return proceed
            } catch (t: Throwable) {
                HookLog.e(module, TAG, "event=nevis_hook_error id=$id msg=${t.message}")
                return proceed
            }
        }

        /** OnPreferenceClickListener 动态代理回调（sync 内 newProxyInstance 使用）。 */
        @JvmStatic
        @Throws(Throwable::class)
        @Suppress("UNUSED_PARAMETER")
        fun `sync$lambda$9$0`(
            self: SettingsHomeEntryHooks,
            module: XposedModule,
            context: Context,
            entry: Any?,
            proxy: Any?,
            method: Method,
            args: Array<Any?>?,
        ): Any? {
            if (Checks.b(method.name, "onPreferenceClick")) {
                self.launchMain(module, context)
                return java.lang.Boolean.TRUE
            }
            // 原 jadx 回调对第 4 参（entry）invoke；proxy 为 synthetic 额外参，未参与调用。
            return method.invoke(entry, *(args ?: emptyArray()))
        }
    }
}

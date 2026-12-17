package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.Context
import android.view.View
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerB
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.FieldRef
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.LeashListSingleton
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListFactory
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.StringCompat
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Field
import java.lang.reflect.Method

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】应用详情页显示包信息。
 *
 * 作用域：com.android.settings；配置键：app_detail_info（与 UI 侧 NevisConfig 一致）。
 * 还原程度：编译级 —— jadx 的 Result.Failure 冗余模式清理为 runCatching 等价写法；
 * R8 synthetic lambda 回调由 DispatchHookerA/B 桩替代，静态签名保持与 Java 版一致。
 */
class AppDetailInfoHooks private constructor() {
    /** 反射调用无参/带参方法，失败返回 null（对应原包 runCatching）。 */
    private fun call(obj: Any?, name: String, vararg args: Any?): Any? {
        if (obj == null) return null
        return runCatching {
            val classes = args.map { it?.javaClass ?: Any::class.java }.toTypedArray<Class<*>>()
            obj.javaClass.getMethod(name, *classes).invoke(obj, *args)
        }.getOrNull()
    }

    private fun extract(key: String, obj: Any?): String {
        if (obj == null) return "—"
        return when (key) {
            "version_code" -> {
                val longMethod = getLongMethod(obj, "getLongVersionCode")
                val value = longMethod ?: getIntField(obj, "versionCode")?.let { it.toLong() }
                (value ?: 0L).toString()
            }
            "version_name" -> {
                val stringField = getStringField(obj, "versionName") ?: return "—"
                if (StringCompat.s0(stringField)) stringField else "—"
            }
            "target_sdk" -> {
                val appInfo = runCatching { obj.javaClass.getField("applicationInfo").get(obj) }.getOrNull()
                (getIntField(appInfo, "targetSdkVersion") ?: 0).toString()
            }
            "min_sdk" -> {
                val appInfo = runCatching { obj.javaClass.getField("applicationInfo").get(obj) }.getOrNull()
                (getIntField(appInfo, "minSdkVersion") ?: 0).toString()
            }
            else -> "—"
        }
    }

    private fun field(obj: Any?, name: String): Any? {
        if (obj == null) return null
        return runCatching {
            val f = findField(obj.javaClass, name)
            f?.get(obj)
        }.getOrNull()
    }

    /** 沿继承链查找声明字段并 setAccessible(true)；到 Object 或链顶未找到返回 null。 */
    private fun findField(startClass: Class<*>, fieldName: String): Field? {
        var cursor: Class<*>? = startClass
        while (cursor != null && cursor != Any::class.java) {
            try {
                val found = cursor.getDeclaredField(fieldName)
                found.isAccessible = true
                return found
            } catch (ignored: Throwable) {
                // 当前类没有该字段（或反射失败），继续向父类查找。
            }
            cursor = cursor.superclass
        }
        return null
    }

    /** 读取公开整型字段；取不到或类型不符返回 null。 */
    private fun getIntField(target: Any?, fieldName: String): Int? {
        if (target == null) return null
        return runCatching {
            val value = target.javaClass.getField(fieldName).get(target)
            value as? Int
        }.getOrNull()
    }

    /** 调用无参方法并取 Long 结果；失败或类型不符返回 null。 */
    private fun getLongMethod(target: Any?, methodName: String): Long? {
        if (target == null) return null
        return runCatching {
            val value = target.javaClass.getMethod(methodName).invoke(target)
            value as? Long
        }.getOrNull()
    }

    private fun getPackageInfo(obj: Any?): Any? {
        val parent = field(obj, "mParent") ?: return null
        val viaMethod = runCatching { parent.javaClass.getMethod("getPackageInfo").invoke(parent) }.getOrNull()
        return viaMethod ?: field(parent, "mPackageInfo")
    }

    /** 读取公开字符串字段；取不到或类型不符返回 null。 */
    private fun getStringField(target: Any?, fieldName: String): String? {
        if (target == null) return null
        return runCatching {
            val value = target.javaClass.getField(fieldName).get(target)
            value as? String
        }.getOrNull()
    }

    private fun keyOf(key: String): String = PREFIX + key

    private fun makePreference(classLoader: ClassLoader, context: Context, key: String, summary: String, order: Int): Any? {
        return runCatching {
            val prefClass = prefClass(classLoader) ?: return@runCatching null
            val instance = prefClass.getConstructor(Context::class.java).newInstance(context)
            prefClass.getMethod("setKey", String::class.java).invoke(instance, key)
            prefClass.getMethod("setSummary", CharSequence::class.java).invoke(instance, summary)
            prefClass.getMethod("setSelectable", Boolean::class.javaPrimitiveType).invoke(instance, false)
            prefClass.getMethod("setPersistent", Boolean::class.javaPrimitiveType).invoke(instance, false)
            prefClass.getMethod("setOrder", Int::class.javaPrimitiveType).invoke(instance, order)
            runCatching {
                findField(prefClass, "mCopyingEnabled")?.setBoolean(instance, true)
            }
            instance
        }.getOrNull()
    }

    private fun prefClass(classLoader: ClassLoader): Class<*>? =
        runCatching { classLoader.loadClass("androidx.preference.Preference") }.getOrNull()

    private fun prefGroupClass(classLoader: ClassLoader): Class<*>? =
        runCatching { classLoader.loadClass("androidx.preference.PreferenceGroup") }.getOrNull()

    private fun screenClass(classLoader: ClassLoader): Class<*>? =
        runCatching { classLoader.loadClass("androidx.preference.PreferenceScreen") }.getOrNull()

    private fun switchOn(module: YukiModule): Boolean {
        val master = if (HookConfigCache.contains(KEY_MASTER)) {
            HookConfigCache.getBoolean(KEY_MASTER, true)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_MASTER, true) }.getOrDefault(true)
        }
        if (!master) return false
        return if (HookConfigCache.contains(KEY_INFO)) {
            HookConfigCache.getBoolean(KEY_INFO, false)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_INFO, false) }.getOrDefault(false)
        }
    }

    /**
     * 【0.2.47 主入口还原】在「应用详情」页的「应用包名」Preference 后插入版本信息行。
     * 开关开启时按 FIELDS 创建/更新 4 行（版本名、版本号、minSdk、targetSdk，长按可复制）；关闭时移除。
     * 全部通过反射调用 androidx.preference 的 findPreference / addPreference / removePreference。
     */
    private fun sync(module: YukiModule, controller: Any) {
        val classLoader = controller.javaClass.classLoader ?: run {
            HookLog.w(module, TAG, "event=app_detail_sync result=skip reason=cl_null")
            return
        }
        val preference = field(controller, "mPreference") ?: run {
            HookLog.w(module, TAG, "event=app_detail_sync result=skip reason=pref_null")
            return
        }
        val key = call(preference, "getKey")
        if (key == null || !Checks.b(key.toString(), PKG_PREF_KEY)) return

        val groupClass = prefGroupClass(classLoader)
        val prefCls = prefClass(classLoader)
        if (groupClass == null || prefCls == null) return

        val findPreference = safeMethod(groupClass, "findPreference", CharSequence::class.java)
        val addPreference = safeMethod(groupClass, "addPreference", prefCls)
        val removePreference = safeMethod(groupClass, "removePreference", prefCls)
        if (findPreference == null || addPreference == null || removePreference == null) {
            HookLog.w(module, TAG, "event=app_detail_sync result=skip reason=add_or_remove_null")
            return
        }

        val context = call(preference, "getContext") as? Context
        val parent = call(preference, "getParent")
        val baseOrder = (call(preference, "getOrder") as? Int) ?: 9999
        if (context == null || parent == null) {
            HookLog.w(module, TAG, "event=app_detail_sync result=skip reason=ctx_or_parent_null")
            return
        }

        val enabled = switchOn(module)
        val packageInfo = getPackageInfo(controller)
        var touched = 0
        var index = 0
        for (descriptor in FIELDS) {
            val fieldKey = descriptor.f8781d as? String ?: continue
            val label = descriptor.f8782e as? String ?: continue
            val rowKey = keyOf(fieldKey)
            val existing = safeInvoke(findPreference, parent, rowKey)
            val rowIndex = index++
            if (enabled) {
                val summary = "$label：${extract(fieldKey, packageInfo)}"
                if (existing != null) {
                    call(existing, "setSummary", summary)
                    touched++
                } else {
                    val row = makePreference(classLoader, context, rowKey, summary, baseOrder + 1 + rowIndex)
                    if (row != null) {
                        runCatching {
                            addPreference.invoke(parent, row)
                            touched++
                        }.onFailure { t ->
                            HookLog.e(module, TAG, "event=app_detail_add row=$fieldKey result=fail msg=${t.message}")
                        }
                    }
                }
            } else if (existing != null) {
                safeInvoke(removePreference, parent, existing)
                touched++
            }
        }
        HookLog.i(module, TAG, "event=app_detail_sync on=$enabled touched=$touched info=${packageInfo != null}")
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        Checks.f(module, "module")
        Checks.f(cl, "cl")
        val cls = runCatching { cl.loadClass(CLS_CONTROLLER) }.getOrNull()
        if (cls == null) {
            HookLog.w(module, TAG, "event=app_detail_install result=skip reason=class_not_found cls=$CLS_CONTROLLER")
            return
        }
        val screenCls = screenClass(cl)
        val targets = ArrayList<FieldRef>()
        if (screenCls != null) {
            val displayPreference = runCatching { cls.getMethod("displayPreference", screenCls) }.getOrNull()
            if (displayPreference != null) {
                targets.add(FieldRef("displayPreference", ListFactory.F(screenCls)))
            }
        }
        val refreshUi = runCatching { cls.getMethod("refreshUi") }.getOrNull()
        val sVar = LeashListSingleton.f8836d
        if (refreshUi != null) targets.add(FieldRef("refreshUi", sVar))
        val getSummary = runCatching { cls.getMethod("getSummary") }.getOrNull()
        if (getSummary != null) targets.add(FieldRef("getSummary", sVar))
        if (targets.isEmpty()) {
            HookLog.w(module, TAG, "event=app_detail_install result=skip reason=method_not_found")
            return
        }
        for (descriptor in targets) {
            val name = descriptor.f8781d as? String ?: continue
            @Suppress("UNCHECKED_CAST")
            val params = (descriptor.f8782e as? List<Class<*>>)?.toTypedArray() ?: emptyArray()
            val method = runCatching { cls.getMethod(name, *params) }.getOrNull()
            if (method == null) {
                HookLog.w(module, TAG, "event=app_detail_install result=skip reason=no_such_method method=$name")
                continue
            }
            method.isAccessible = true
            val ok = runCatching {
                module.hook(method).setId("settings_app_detail_$name").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept(DispatchHookerA(INSTANCE, module, name, 0))
                true
            }.getOrDefault(false)
            HookLog.i(module, TAG, "event=app_detail_install method=$name result=${if (ok) "ok" else "fail"} key=$KEY_INFO enabled=${switchOn(module)}")
        }
        val prefCls = prefClass(cl)
        val viewHolderCls = runCatching { cl.loadClass("androidx.preference.PreferenceViewHolder") }.getOrNull()
        if (prefCls == null || viewHolderCls == null) return
        val onBind = runCatching { prefCls.getMethod("onBindViewHolder", viewHolderCls) }.getOrNull()
        if (onBind != null) {
            onBind.isAccessible = true
            val ok = runCatching {
                module.hook(onBind).setId("settings_app_detail_compact").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept(DispatchHookerB(0, this))
                true
            }.getOrDefault(false)
            HookLog.i(module, TAG, "event=app_detail_compact result=${if (ok) "ok" else "fail"}")
        }
    }

    companion object {
        @JvmField val INSTANCE = AppDetailInfoHooks()

        private const val CLS_CONTROLLER = "com.android.settings.applications.appinfo.AppPackageNamePreferenceController"
        private const val KEY_INFO = "app_detail_info"
        private const val KEY_MASTER = "master_switch"
        private const val PKG_PREF_KEY = "app_package_name"
        private const val PREFIX = "nevis_app_detail_"
        private const val PREFS = "nevis_prefs"
        private const val TAG = "Nevis.AppDetailInfo"

        @JvmField val FIELDS: List<FieldRef> = ListFactory.G(
            FieldRef("version_name", "版本名"),
            FieldRef("version_code", "版本号"),
            FieldRef("min_sdk", "minSdk"),
            FieldRef("target_sdk", "targetSdk"),
        )

        /** 反射取方法，失败返回 null。 */
        @JvmStatic
        private fun safeMethod(cls: Class<*>, name: String, vararg params: Class<*>): Method? =
            runCatching { cls.getMethod(name, *params) }.getOrNull()

        /** 反射调用，失败返回 null。 */
        @JvmStatic
        private fun safeInvoke(method: Method?, target: Any?, vararg args: Any?): Any? {
            if (method == null) return null
            return runCatching { method.invoke(target, *args) }.getOrNull()
        }

        /** DispatchHookerB(variant=0) 转发入口。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$10$0`(self: AppDetailInfoHooks, chain: XposedInterface.Chain): Any? {
            Checks.f(chain, "chain")
            val proceed = chain.proceed()
            runCatching {
                val thisObject = chain.thisObject
                Checks.c(thisObject)
                val call = self.call(thisObject, "getKey")
                val obj = call?.toString()
                if (obj != null && StringCompat.D0(obj, PREFIX)) {
                    val args = chain.args
                    Checks.e(args, "getArgs(...)")
                    val holder = ListCompat.m0(args)
                    val cls = holder?.javaClass
                    var view: View? = null
                    if (cls != null) {
                        val itemViewField = self.findField(cls, "itemView")
                        val v = itemViewField?.get(holder)
                        if (v is View) view = v
                    }
                    if (view != null) {
                        val density = view.resources.displayMetrics.density
                        val pad = (density + 0.5f).toInt()
                        view.setPadding(view.paddingLeft, pad, view.paddingRight, pad)
                        view.minimumHeight = 0
                    }
                }
            }
            return proceed
        }

        /** DispatchHookerA(variant=0) 转发入口。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$7$0$0`(
            self: AppDetailInfoHooks,
            module: YukiModule,
            methodName: String?,
            chain: XposedInterface.Chain,
        ): Any? {
            Checks.f(chain, "chain")
            val proceed = chain.proceed()
            try {
                val thisObject = chain.thisObject
                if (thisObject == null || thisObject.javaClass.name != CLS_CONTROLLER) return proceed
                self.sync(module, thisObject)
                return proceed
            } catch (t: Throwable) {
                HookLog.e(module, TAG, "event=app_detail_hook_error method=$methodName msg=${t.message}")
                return proceed
            }
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.SharedPreferences
import android.util.Log
import com.highcapable.yukihookapi.hook.core.api.priority.YukiHookPriority
import com.highcapable.yukihookapi.hook.param.HookChain
import com.highcapable.yukihookapi.hook.param.PackageParam
import com.highcapable.yukihookapi.hook.xposed.preference.YukiHookPreferences
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable

/**
 * libxposed → YukiHook 兼容适配层。
 *
 * 让既有 ~[120 个 Hook、约 24826 行] 业务代码在不改动一行的前提下，
 * 真正运行在 YukiHook 1.5.2（libxposed 底座）之上。
 *
 * 现有 Hook 文件统一以 `install(module: YukiModule, cl)` 为入口，通过
 * `module.hook(m).setId().setPriority().setExceptionMode().intercept { chain -> }`
 * 注册 Hook、通过 `module.getRemotePreferences(name)` 读配置、`module.deoptimize(m)`
 * 解除内联、`module.log()` 写日志。本层把 YukiHook 的 [PackageParam] 包装成
 * 旧的 `XposedModule`-like 形状，业务逻辑保持不变。
 *
 * 关键点：[YukiChain] 直接实现 libxposed 的 [XposedInterface.Chain] 接口，
 * 因此所有以 `XposedInterface.Chain` 为参数的既有辅助函数无需改动即可接收。
 */
class YukiModule(val param: PackageParam) {

    /** 宿主 ClassLoader —— 替代旧代码的 `cl: ClassLoader` 参数来源。 */
    val classLoader: ClassLoader get() = param.hostClassLoader!!

    /**
     * 读偏好。底层经 YukiHook 的 remote SharedPreferences（libxposed 底座），
     * 与 App 侧 `XposedService.getRemotePreferences` 写的是同一份存储。
     * 反射取 YukiHookPreferences 内部的 SharedPreferences（Kotlin internal），
     * 保持返回非空 [SharedPreferences]（与旧 libxposed API 一致，避免 ?. 连锁改动）。
     */
    fun getRemotePreferences(name: String): SharedPreferences =
        runCatching {
            val prefs: YukiHookPreferences = param.preferences(name)
            val method = YukiHookPreferences::class.java.getDeclaredMethod("getCurrent\$yukihook_core")
            method.isAccessible = true
            method.invoke(prefs) as? SharedPreferences
        }.getOrNull() ?: EmptySharedPreferences(name)

    /** 解除 ART 内联：在 PackageParam 作用域内调用 Member 扩展。 */
    fun deoptimize(executable: Executable): Boolean = with(param) { executable.deoptimize() }

    /** 日志：走 logcat（LSPosed 模块日志同样捕获）。 */
    fun log(priority: Int, tag: String, msg: String): Int = Log.println(priority, tag, msg)

    /** 注册 Hook，返回 Builder 以兼容旧的链式 `.setId().setPriority().setExceptionMode().intercept{}`。 */
    fun hook(executable: Executable): YukiHookBuilder = YukiHookBuilder(param, executable)
}

/**
 * 模仿 libxposed `XposedInterface.HookBuilder` 的链式 API。
 * [setId] / [setExceptionMode] 在 YukiHook 无直接对应，保留为 no-op；
 * [setPriority] 按符号映射到 [YukiHookPriority]。
 */
class YukiHookBuilder(
    private val param: PackageParam,
    private val executable: Executable,
) {
    private var priority: YukiHookPriority = YukiHookPriority.DEFAULT

    fun setId(id: String): YukiHookBuilder = this

    fun setPriority(p: Int): YukiHookBuilder = apply {
        priority = when {
            p > 0 -> YukiHookPriority.HIGHEST
            p < 0 -> YukiHookPriority.LOWEST
            else -> YukiHookPriority.DEFAULT
        }
    }

    fun setExceptionMode(mode: XposedInterface.ExceptionMode?): YukiHookBuilder = this

    /**
     * 链式拦截（lambda 形式）：把 libxposed 的 `{ chain -> ... }` 包装成 YukiHook 的
     * receiver 形式 lambda，并把 [HookChain] 包装成 [YukiChain]（实现了 libxposed Chain）。
     */
    fun intercept(hooker: (XposedInterface.Chain) -> Any?) {
        with(param) {
            executable.intercept(priority) { hooker(YukiChain(this)) }
        }
    }

    /**
     * 链式拦截（Hooker 对象形式）：兼容 `DispatchHookerA/B` 及匿名 `Hooker` 对象。
     * 把 libxposed [XposedInterface.Hooker] 适配成 lambda 调用。
     */
    fun intercept(hooker: XposedInterface.Hooker) {
        intercept { chain -> hooker.intercept(chain) }
    }
}

/**
 * 包装 YukiHook [HookChain]，直接实现 libxposed [XposedInterface.Chain]。
 * 这样既有以 `XposedInterface.Chain` 为参数的辅助函数零改动即可接收；
 * Kotlin 侧 `chain.thisObject` / `chain.args` / `chain.executable` 由 Java getter 合成属性自动解析。
 */
class YukiChain(private val hc: HookChain) : XposedInterface.Chain {
    override fun getExecutable(): Executable = hc.member as Executable
    override fun getThisObject(): Any? = hc.instanceOrNull
    override fun getArgs(): List<Any?> = hc.args
    override fun getArg(index: Int): Any? = hc.arg(index)
    override fun proceed(): Any? = hc.proceed()
    override fun proceed(args: Array<Any?>): Any? = hc.proceed(args)
    override fun proceedWith(obj: Any): Any? = hc.proceedWith(obj)
    override fun proceedWith(obj: Any, args: Array<Any?>): Any? = hc.proceedWith(obj, args)
}

/** 偏好读取失败时的空实现（只读、写入 no-op），保证 getRemotePreferences 非空。 */
private class EmptySharedPreferences(private val name: String) : SharedPreferences {
    override fun getAll(): MutableMap<String, Any?> = mutableMapOf()
    override fun getString(key: String, defValue: String?): String? = defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String, defValue: Int): Int = defValue
    override fun getLong(key: String, defValue: Long): Long = defValue
    override fun getFloat(key: String, defValue: Float): Float = defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = defValue
    override fun contains(key: String): Boolean = false
    override fun edit(): SharedPreferences.Editor = EmptyEditor()
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {}

    private inner class EmptyEditor : SharedPreferences.Editor {
        override fun putString(key: String, value: String?) = this
        override fun putStringSet(key: String, values: MutableSet<String>?) = this
        override fun putInt(key: String, value: Int) = this
        override fun putLong(key: String, value: Long) = this
        override fun putFloat(key: String, value: Float) = this
        override fun putBoolean(key: String, value: Boolean) = this
        override fun remove(key: String) = this
        override fun clear() = this
        override fun commit(): Boolean = true
        override fun apply() {}
    }
}

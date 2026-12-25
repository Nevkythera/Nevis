package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import com.highcapable.yukihookapi.hook.core.api.priority.YukiHookPriority
import com.highcapable.yukihookapi.hook.param.HookChain
import com.highcapable.yukihookapi.hook.param.PackageParam
import com.highcapable.yukihookapi.hook.xposed.preference.YukiHookPreferences
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.util.concurrent.ConcurrentHashMap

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

    /**
     * 日志：经 [FrameworkLogBridge] → `XposedInterface.log()` 写入 LSPosed 模块日志文件
     * （管理器「模块日志」页可见），同时保留一份 logcat，便于 logcat 直接抓取。
     *
     * 迁移到 YukiHook 1.5.2 / libxposed 底座时曾误写为单纯 `Log.println`，
     * 导致 LSPosed 管理器看不到本模块任何日志；此处恢复模块日志通道。
     */
    fun log(priority: Int, tag: String, msg: String): Int {
        FrameworkLogBridge.log(priority, tag, msg)
        return Log.println(priority, tag, msg)
    }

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

/**
 * LSPosed 模块日志桥：反射调用 YukiHook 1.5.2 的 `YukiHookBridge.log(int, String, String, Throwable)`。
 *
 * 该类在运行时库里是 Kotlin `internal object`，跨 AAR 模块不可直接引用；
 * 其底层转发到 `io.github.libxposed.api.XposedInterface.log()`，
 * 由 LSPosed 写入模块日志文件（管理器「模块日志」页可见）。
 * 反射失败时静默降级，不影响 logcat 输出。
 */
internal object FrameworkLogBridge {
    private val cls = runCatching {
        Class.forName("com.highcapable.yukihookapi.runtime.YukiHookBridge")
    }.getOrNull()
    private val instance = runCatching { cls?.getField("INSTANCE")?.get(null) }.getOrNull()
    private val logMethod = runCatching {
        cls?.getMethod(
            "log",
            Int::class.javaPrimitiveType,
            String::class.java,
            String::class.java,
            Throwable::class.java,
        )
    }.getOrNull()

    private val EVENT = Regex("event=([A-Za-z0-9_]+)")
    private val lastEmit = ConcurrentHashMap<String, Long>()

    /**
     * 模块日志限频：只裁剪 LSPosed 管理器里高频重复的 INFO/DEBUG 行，
     * logcat 仍由 [YukiModule.log] / `NevisLog` 全量输出，不丢诊断。
     *
     * - WARN / ERROR 恒放行，保证异常可追溯；
     * - 其余按 `(tag, priority, event)` 在 1s 窗口内只出首条；
     *   `hb_write` 心跳类固定 60s 窗口，避免探针目录缺失时每 10s 刷屏。
     */
    private fun throttled(priority: Int, tag: String, msg: String): Boolean {
        if (priority >= Log.WARN) return false
        val event = EVENT.find(msg)?.groupValues?.get(1) ?: msg.take(120)
        val key = "$tag|$priority|$event"
        val window = if (event == "hb_write") 60_000L else 1_000L
        val now = SystemClock.uptimeMillis()
        val prev = lastEmit[key]
        if (prev != null && now - prev < window) return true
        if (lastEmit.size > 512) {
            lastEmit.entries.removeIf { now - it.value > 60_000L }
        }
        lastEmit[key] = now
        return false
    }

    fun log(priority: Int, tag: String, msg: String) {
        if (throttled(priority, tag, msg)) return
        val target = instance ?: return
        val method = logMethod ?: return
        runCatching { method.invoke(target, priority, tag, msg, null) }
    }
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

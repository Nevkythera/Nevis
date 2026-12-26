package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.SharedPreferences
import android.os.DeadObjectException
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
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
     * 日志：默认单通道（仅 `android.util.Log`，等价 YukiHook `EnvType.LOGD`）。
     *
     * 旧实现同时写 `FrameworkLogBridge`（LSPosed 模块日志，会被 LogcatTracer 额外抓成
     * `LSPosedFramework` 行）和 `Log.println`，而 `NevisLog` 又自写一次 logcat，
     * 导致同一条日志在 logcat 出现 3 行（1 行 LSPosedFramework + 2 行同 tag）。
     * 现在只在「详细日志」开关打开时才额外写 LSPosed 模块日志，由 [FrameworkLogBridge]
     * 统一去重；logcat 恒只写一行。
     */
    fun log(priority: Int, tag: String, msg: String): Int {
        val rc = Log.println(priority, tag, msg)
        if (FrameworkLogBridge.moduleLogEnabled()) {
            FrameworkLogBridge.log(priority, tag, msg)
        }
        return rc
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
     *
     * 统一兜底拦截回调异常：YukiHook 默认会把回调异常连同堆栈经 XposedInterface.log
     * 上报到 LSPosed daemon 的日志通道；在 logd 通道不稳定的 ROM 上，这类异常上报会
     * 放大 daemon 的 `__vfprintf` / `SplitByLogdChunks` native 崩溃。这里在宿主进程内
     * 吸收异常，只写一行限频 logcat，不向 daemon 上报堆栈。
     */
    fun intercept(hooker: (XposedInterface.Chain) -> Any?) {
        with(param) {
            executable.intercept(priority) {
                try {
                    hooker(YukiChain(this))
                } catch (t: Throwable) {
                    HookErrorSink.report(executable, t)
                    null
                }
            }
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
 * Hook 回调异常吸收器：按 member 限频写单行 logcat，绝不携带 Throwable 堆栈，
 * 也不走 [FrameworkLogBridge]，从源头减少灌入 LSPosed daemon 日志通道的异常上报。
 */
private object HookErrorSink {
    private const val WINDOW_MS = 3_000L
    private val lastReport = ConcurrentHashMap<String, Long>()

    fun report(member: Executable, t: Throwable) {
        val now = SystemClock.uptimeMillis()
        val key = member.declaringClass.name + "#" + member.name
        val prev = lastReport[key]
        if (prev != null && now - prev < WINDOW_MS) return
        if (lastReport.size > 256) {
            lastReport.entries.removeIf { now - it.value > 60_000L }
        }
        lastReport[key] = now
        Log.w(
            "Nevis.HookGuard",
            "event=hook_throw result=caught member=$key err=${t.javaClass.simpleName}:${t.message}",
        )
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
     * LSPosed 模块日志通道开关（默认关闭，等价 `EnvType.LOGD`）。
     * 由「详细日志」开关控制：打开后才把日志额外写入 LSPosed 模块日志；
     * 广播缓存 [HookConfigCache] 实时生效，未收到广播时回落启动时读取的偏好值。
     */
    @Volatile private var verboseOverride = false

    fun setVerboseLogEnabled(enabled: Boolean) {
        verboseOverride = enabled
    }

    fun moduleLogEnabled(): Boolean =
        if (HookConfigCache.contains(NevisConfig.KEY_VERBOSE_LOG)) {
            HookConfigCache.getBoolean(NevisConfig.KEY_VERBOSE_LOG, verboseOverride)
        } else {
            verboseOverride
        }

    /**
     * 模块日志限频：按 `(tag, priority, event)` 去重，避免周期性诊断刷爆模块日志。
     *
     * - 含异常堆栈的 WARN/ERROR 恒放行，保证崩溃可追溯；
     * - 不带异常的高频 WARN（如 `wsink cfg result=disabled_pending`）3s 窗口；
     * - 其余 INFO/DEBUG 1s 窗口。
     */
    private fun throttled(priority: Int, tag: String, msg: String): Boolean {
        val event = EVENT.find(msg)?.groupValues?.get(1) ?: msg.take(120)
        if (priority >= Log.WARN && msg.contains("Exception", ignoreCase = true)) return false
        val key = "$tag|$priority|$event"
        val window = when {
            event == "hb_write" -> 60_000L
            priority >= Log.WARN -> 3_000L
            else -> 1_000L
        }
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
        if (!moduleLogEnabled()) return
        if (throttled(priority, tag, msg)) return
        val target = instance ?: return
        val method = logMethod ?: return
        runCatching { method.invoke(target, priority, tag, msg, null) }
    }
}

/**
 * system_server 启动期 AMS 就绪守卫（反馈问题 1 的统一修复）。
 *
 * `loadSystem` 阶段 `ActivityManagerService.mActivityManager` 尚未装配，
 * 此时 `Context.registerReceiver()` / `sendBroadcast()` 会经
 * `IActivityManager.registerReceiverWithFeature` 抛 NPE。三处 system_server 接收器
 * （FrameworkImmersive / FrameworkWindowSink / HookProbe）统一经本对象调度：
 *  - 先检查 `ActivityManager.getService()` 非 null（精确对应上述 NPE 的空对象）；
 *  - 未就绪时不调用广播 API，按指数退避在主线程重试，不产生 NPE 堆栈与连续 WARN；
 *  - 注册成功后置 [amsReady]，各模块用它标记动态广播通道已就绪。
 */
internal object SystemServerReady {
    private const val MAX_ATTEMPTS = 12
    private const val BASE_DELAY_MS = 500L
    private const val MAX_DELAY_MS = 8_000L
    private val main = Handler(Looper.getMainLooper())

    @Volatile var amsReady = false
        private set

    /** `ActivityManager.getService()` 即 ContextImpl.registerReceiver 内部取用的 IActivityManager。 */
    fun isAmsReady(): Boolean {
        if (amsReady) return true
        val ok = runCatching {
            val cls = Class.forName("android.app.ActivityManager")
            val m = cls.getDeclaredMethod("getService").apply { isAccessible = true }
            m.invoke(null) != null
        }.getOrDefault(false)
        if (ok) amsReady = true
        return ok
    }

    /** 启动期 Context / ActivityThread 尚未 attach 的可重试异常。 */
    class NotReadyException(message: String) : IllegalStateException(message)

    /** 判定异常是否属于「AMS 尚未装配完成 / 远端已死」，而非业务错误。 */
    fun isAmsNotReady(t: Throwable): Boolean {
        if (t is NotReadyException || t is DeadObjectException) return true
        if (t !is NullPointerException) return false
        val s = t.message.orEmpty()
        return s.contains("IActivityManager", ignoreCase = true) ||
            s.contains("registerReceiverWithFeature", ignoreCase = true) ||
            s.contains("ActivityManager", ignoreCase = true)
    }

    private fun delayOf(attempt: Int): Long =
        (BASE_DELAY_MS shl minOf(attempt - 1, 4)).coerceAtMost(MAX_DELAY_MS)

    /**
     * 在 AMS 就绪后执行 [action]；未就绪或动作再次命中 AMS NPE 时指数退避重试。
     * 仅在首次等待与最终失败时打一行诊断，不刷屏。
     */
    fun schedule(tag: String, label: String, action: () -> Unit, onGiveUp: (() -> Unit)? = null) {
        var attempt = 0
        fun step() {
            attempt++
            val ready = isAmsReady()
            val err = if (ready) runCatching(action).exceptionOrNull() else null
            if (ready && err == null) {
                amsReady = true
                return
            }
            val amsMissing = !ready || isAmsNotReady(err!!)
            if (amsMissing && attempt < MAX_ATTEMPTS) {
                if (ready) amsReady = false
                if (attempt == 1) {
                    Log.d(tag, "event=$label result=wait reason=ams_not_ready attempt=$attempt")
                }
                main.postDelayed({ step() }, delayOf(attempt))
                return
            }
            if (amsMissing) {
                Log.w(tag, "event=$label result=fail reason=ams_not_ready_timeout attempt=$attempt")
            } else {
                Log.w(tag, "event=$label result=fail attempt=$attempt err=${err.javaClass.simpleName}:${err.message}")
            }
            onGiveUp?.invoke()
        }
        main.post { step() }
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

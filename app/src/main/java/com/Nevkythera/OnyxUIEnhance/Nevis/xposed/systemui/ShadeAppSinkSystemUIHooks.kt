package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ShadeAppSinkState
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.RetryCounter
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.RetryRunnable
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QsFrameCoalescer
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * 【按原 0.2.47 还原】采集 QS 下拉深度，用广播把线性进度送进 system_server。
 *
 * 作用域：com.android.systemui；配置键：qs_app_window_sink。
 * 主进度源：WallpaperManager.setWallpaperZoomOut(IBinder,float) 的 float 入参
 * （ROM 全局 shade 模糊半径归一化值）；三个 QS/shade 展开 hook 作兜底。
 * 广播通道是唯一可靠的跨进程进度通道，绝不篡改 args（否则壁纸层错位）。
 *
 * 还原程度：编译级 —— jadx 的 Result.Failure 冗余模式清理为 runCatching 等价写法；
 * R8 synthetic lambda 回调静态签名保持与 Java 版一致（被 RetryRunnable 等桩引用）。
 */
class ShadeAppSinkSystemUIHooks private constructor() {
    // ------------------------------------------------------------ 进度发布

    /** 记录并发送一次进度。 */
    fun emit(module: YukiModule, value: Float) = emit(module, value, "callback")

    /** 215：带来源标记，心跳与回调在日志里可区分。 */
    private fun emit(module: YukiModule, value: Float, origin: String) {
        lastSentMs = SystemClock.elapsedRealtime()
        lastSentValue = value
        emitOrigin = origin
        send(module, value)
    }

    /**
     * QS 面板逐帧 hook 统一合帧发布：
     * `onPanelExpansionChanged` / `NPC#setQsExpansion` / `QSFragment#setQsExpansion` /
     * `WallpaperManager#setWallpaperZoomOut` 同帧都会更新进度状态，
     * 只在帧末按最新状态计算并广播一次，避免同帧多次 `sendBroadcast` 与偏好读取。
     */
    private fun schedulePublish(module: YukiModule) {
        QsFrameCoalescer.post("shade_sink_publish") { publish(module) }
    }

    /** 按原包节流策略发布当前下拉比例；到 0 或 1 时立即发一次。 */
    private fun publish(module: YukiModule) {
        if (!masterOn() || !switchOn()) {
            // ★ 215：这里绝不 emit(0)，真关闭由心跳统一发一次明确的 0。
            wasEnabled = false
            return
        }
        wasEnabled = true
        val value = computeValue()
        if (value == lastSentValue) return
        val now = SystemClock.elapsedRealtime()
        if ((value != 0.0f || lastSentValue == 0.0f) && (value != 1.0f || lastSentValue == 1.0f)) {
            if (now - lastSentMs < MIN_SEND_INTERVAL_MS) return
            if (value > 0.0f && kotlin.math.abs(value - lastSentValue) < MIN_DELTA) return
        }
        emit(module, value)
    }

    /**
     * ★★ 215：进度合成 —— 持久状态机。
     * 229：blurZoomSeen 时直接返回权威模糊半径；否则走 215 的 QS/shade 状态机兜底。
     */
    private fun computeValue(): Float {
        if (blurZoomSeen) {
            valueSrc = "blur_radius"
            return clamp(blurZoom, 0.0f, 1.0f)
        }
        val qs = clamp(qsExpansion, 0.0f, 1.0f)
        val shade = clamp(shadeExpansion, 0.0f, 1.0f)
        if (qs > 0.001f) {
            qsCollapseLatch = false
            qsSession = true
            valueSrc = "qs"
            return qs
        }
        if (qsCollapseLatch) {
            if (shade <= 0.001f) qsCollapseLatch = false
            valueSrc = "qs_collapse_hold"
            return 0.0f
        }
        if (qsSession) {
            qsSession = false
            qsCollapseLatch = true
            valueSrc = "qs_collapse_hold"
            return 0.0f
        }
        valueSrc = "shade"
        return shade
    }

    /** 213 兜底：把 NPVC#setQsExpansion 的像素高度换算成 0..1。 */
    private fun readQsFraction(panel: Any?): Float {
        if (panel == null) return -1.0f
        runCatching {
            if (qsFractionMethod == null) {
                var c: Class<*>? = panel.javaClass
                while (c != null && c != Any::class.java) {
                    val found = runCatching { c.getDeclaredMethod("getQsExpansionFraction") }.getOrNull()
                    if (found != null) {
                        qsFractionMethod = found
                        break
                    }
                    c = c.superclass
                }
                qsFractionMethod?.isAccessible = true
            }
            qsFractionMethod?.let { m ->
                val v = m.invoke(panel)
                if (v is Number) return clamp(v.toFloat(), 0.0f, 1.0f)
            }
        }
        runCatching {
            val fh = findField(panel.javaClass, "mQsExpansionHeight")
            val flo = findField(panel.javaClass, "mQsMinExpansionHeight")
            val fhi = findField(panel.javaClass, "mQsMaxExpansionHeight")
            if (fh != null && flo != null && fhi != null) {
                val h = (fh.get(panel) as Number).toFloat()
                val lo = (flo.get(panel) as Number).toFloat()
                val hi = (fhi.get(panel) as Number).toFloat()
                if (hi > lo) return clamp((h - lo) / (hi - lo), 0.0f, 1.0f)
            }
        }
        return -1.0f
    }

    private fun findField(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            try {
                val f = c.getDeclaredField(name)
                f.isAccessible = true
                return f
            } catch (ignored: Throwable) {
                c = c.superclass
            }
        }
        return null
    }

    private fun send(module: YukiModule, value: Float) {
        // 开机早期若 system_server 的 AMS 诊断短路 hook 还未装上，每帧广播会让
        // AMS 打 Slog.wtf + new Throwable() 抓栈，进而刷爆 LSPosed 日志桥接；
        // 前 30 秒将中间进度限到 5Hz，0/1 端点与 hook 就绪后的正常频率不受影响。
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs < BOOT_WTF_GUARD_MS &&
            value != 0.0f && value != 1.0f &&
            nowMs - lastBootThrottleSendMs < BOOT_THROTTLE_MS
        ) return
        lastBootThrottleSendMs = nowMs
        val ctx = ctxRef
        if (ctx == null) {
            val n = SystemClock.elapsedRealtime()
            if (n - lastSendLogMs >= 3000L) {
                lastSendLogMs = n
                HookLog.w(module, TAG, "event=shade_sink_sysui result=send_fail reason=no_context p=$value")
            }
            return
        }
        runCatching {
            ctx.sendBroadcast(
                Intent(ShadeAppSinkState.ACTION_PROGRESS)
                    .setPackage(ShadeAppSinkState.SYSTEM_SERVER_PACKAGE)
                    .putExtra(ShadeAppSinkState.EXTRA_PROGRESS, value)
            )
            val n = SystemClock.elapsedRealtime()
            val changed = value != lastSendLogValue
            if (changed || n - lastSendLogMs >= 1000L) {
                lastSendLogMs = n
                lastSendLogValue = value
                HookLog.i(
                    module, TAG,
                    "event=shade_sink_sysui result=send p=$value src=$valueSrc origin=$emitOrigin" +
                        " blur=$blurZoom zoomSeen=$blurZoomSeen qs=$qsExpansion shade=$shadeExpansion target=android"
                )
            }
        }.onFailure {
            HookLog.w(module, TAG, "event=shade_sink_sysui result=send_fail err=${it.javaClass.simpleName}")
        }
    }

    /** ★★ 215：心跳 —— 每拍重算当前权威状态，finally 无条件重排。 */
    private fun startHeartbeat() {
        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed(object : Runnable {
            override fun run() {
                try {
                    moduleRef?.let { module ->
                        val on = masterOn() && switchOn()
                        val value = if (on) computeValue() else 0.0f
                        val changed = value != lastSentValue
                        if (changed || value > 0.0f) emit(module, value, "heartbeat")
                        if (changed && !on) {
                            val n = SystemClock.elapsedRealtime()
                            if (n - lastBeatLogMs >= 3000L) {
                                lastBeatLogMs = n
                                HookLog.i(module, TAG, "event=shade_sink_sysui result=disabled_emit0 qs=$qsExpansion shade=$shadeExpansion")
                            }
                        }
                    }
                } catch (t: Throwable) {
                    val n = SystemClock.elapsedRealtime()
                    if (n - lastBeatLogMs >= 3000L) {
                        lastBeatLogMs = n
                        moduleRef?.let { HookLog.w(it, TAG, "event=shade_sink_sysui result=beat_err err=${t.javaClass.simpleName}") }
                    }
                } finally {
                    handler.postDelayed(this, HEARTBEAT_MS)
                }
            }
        }, HEARTBEAT_MS)
    }

    // ------------------------------------------------------------ 配置 / Context

    /** 214：粘性读取；HookConfigCache 优先，remote prefs 只在成功返回时更新缓存。 */
    fun masterOn(): Boolean {
        if (HookConfigCache.contains(KEY_MASTER)) {
            masterCache = HookConfigCache.getBoolean(KEY_MASTER, masterCache)
            return masterCache
        }
        val prefs = remotePrefs()
        if (prefs != null) {
            val v = prefs.getBoolean(KEY_MASTER, masterCache)
            if (v) {
                masterCache = true
                masterFalseStreak = 0
            } else if (++masterFalseStreak >= 3) {
                masterCache = false
            }
        }
        return masterCache
    }

    fun switchOn(): Boolean {
        if (HookConfigCache.contains(ShadeAppSinkState.KEY_ENABLED)) {
            enabledCache = HookConfigCache.getBoolean(ShadeAppSinkState.KEY_ENABLED, enabledCache)
            return enabledCache
        }
        val prefs = remotePrefs()
        if (prefs != null) {
            val v = prefs.getBoolean(ShadeAppSinkState.KEY_ENABLED, enabledCache)
            if (v) {
                enabledCache = true
                enabledFalseStreak = 0
            } else if (++enabledFalseStreak >= 3) {
                enabledCache = false
            }
        }
        return enabledCache
    }

    /**
     * 远程偏好对象带 1s TTL 缓存：QS 逐帧 hook 每帧都会读开关，
     * 不再每帧走一次 `getRemotePreferences`（Binder / 跨进程文件读取）。
     * `HookConfigCache` 仍是实时优先通道，广播变更不受 TTL 影响。
     */
    private fun remotePrefs(): SharedPreferences? {
        val now = SystemClock.uptimeMillis()
        val cached = cachedPrefs
        if (cached != null && now - cachedPrefsMs < PREFS_TTL_MS) return cached
        val p = runCatching { moduleRef?.getRemotePreferences(PREFS) }.getOrNull()
        if (p != null) {
            cachedPrefs = p
            cachedPrefsMs = now
        }
        return p ?: cached
    }

    private fun resolveContext(module: YukiModule) {
        // 共享桩：RetryRunnable 会回调 resolveContext$tryResolve，签名必须保持。
        `resolveContext$tryResolve`(module, RetryCounter(), Handler(Looper.getMainLooper()))
    }

    /** 229：记录 ROM 模糊半径归一化值并触发一次发布。 */
    private fun noteBlurZoom(module: YukiModule, zoom: Float) {
        blurZoom = zoom
        blurZoomSeen = true
        lastZoomMs = SystemClock.elapsedRealtime()
        schedulePublish(module)
    }

    private fun findMethod(cls: Class<*>, name: String, vararg params: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val found = runCatching {
                val m = c.getDeclaredMethod(name, *params)
                m.isAccessible = true
                m
            }.getOrNull()
            if (found != null) return found
            c = c.superclass
        }
        return null
    }

    /** 229：装载 WallpaperManager.setWallpaperZoomOut 只读 hook（主进度源）。 */
    private fun installZoomHook(module: YukiModule, cl: ClassLoader): Boolean = runCatching {
        val wm = cl.loadClass(CLS_WALLPAPER_MANAGER)
        val m = findMethod(wm, "setWallpaperZoomOut", IBinder::class.java, java.lang.Float.TYPE)
        if (m == null) {
            HookLog.w(module, TAG, "event=shade_sink_sysui result=zoom_hook_skip reason=method_not_found")
            false
        } else {
            module.hook(m).setId("shade_sink_blur_radius").setPriority(50)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain -> `install$lambda$4$0`(this, module, chain) }
            zoomHooked = true
            HookLog.i(module, TAG, "event=shade_sink_sysui result=zoom_hook_ok target=WallpaperManager#setWallpaperZoomOut purpose=read_blur_radius_only no_arg_mutation")
            true
        }
    }.getOrElse {
        HookLog.w(module, TAG, "event=shade_sink_sysui result=zoom_hook_fail err=${it.javaClass.simpleName}")
        false
    }

    /** 229：模糊半径只读 hook + 三个 QS/shade 展开 hook（兜底）+ 广播心跳。 */
    fun install(module: YukiModule, classLoader: ClassLoader) {
        if (installed) return
        installed = true
        moduleRef = module
        var hooked = 0

        runCatching {
            val depthController = classLoader.loadClass(CLS_DEPTH)
            val onExpansion = findMethod(depthController, "onPanelExpansionChanged", java.lang.Float.TYPE, java.lang.Boolean.TYPE)
            if (onExpansion == null) {
                HookLog.w(module, TAG, "event=shade_sink_sysui result=skip reason=depth_method_not_found")
            } else {
                module.hook(onExpansion).setId("shade_sink_depth_expansion").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(object : XposedInterface.Hooker {
                        override fun intercept(chain: XposedInterface.Chain): Any? =
                            `install$lambda$0$0`(this@ShadeAppSinkSystemUIHooks, module, chain)
                    })
                hooked++
            }
        }.onFailure { HookLog.w(module, TAG, "event=shade_sink_sysui result=depth_fail err=${it.javaClass.simpleName}") }

        runCatching {
            val panelController = classLoader.loadClass(CLS_PANEL)
            val setQsExpansion = findMethod(panelController, "setQsExpansion", java.lang.Float.TYPE)
            if (setQsExpansion == null) {
                HookLog.w(module, TAG, "event=shade_sink_sysui result=skip reason=qs_method_not_found")
            } else {
                module.hook(setQsExpansion).setId("shade_sink_qs_expansion").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(object : XposedInterface.Hooker {
                        override fun intercept(chain: XposedInterface.Chain): Any? =
                            `install$lambda$2$0`(this@ShadeAppSinkSystemUIHooks, module, chain)
                    })
                hooked++
            }
        }.onFailure { HookLog.w(module, TAG, "event=shade_sink_sysui result=qs_fail err=${it.javaClass.simpleName}") }

        runCatching {
            val qsFragment = classLoader.loadClass(CLS_QS_FRAGMENT)
            val setQsExpansion2 = findMethod(qsFragment, "setQsExpansion", java.lang.Float.TYPE, java.lang.Float.TYPE)
            if (setQsExpansion2 == null) {
                HookLog.w(module, TAG, "event=shade_sink_sysui result=skip reason=qs_fragment_method_not_found")
            } else {
                module.hook(setQsExpansion2).setId("shade_sink_qs_fraction").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(object : XposedInterface.Hooker {
                        override fun intercept(chain: XposedInterface.Chain): Any? =
                            `install$lambda$3$0`(this@ShadeAppSinkSystemUIHooks, module, chain)
                    })
                qsFragmentHooked = true
                hooked++
            }
        }.onFailure { HookLog.w(module, TAG, "event=shade_sink_sysui result=qs_fragment_fail err=${it.javaClass.simpleName}") }

        if (installZoomHook(module, classLoader)) hooked++

        resolveContext(module)
        startHeartbeat()

        HookLog.i(
            module, TAG,
            "event=shade_sink_sysui_install result=ok hooked=$hooked qs_fragment=$qsFragmentHooked" +
                " blur_zoom=$zoomHooked enabled=${switchOn()} mode=blur_radius"
        )
    }

    companion object {
        @JvmField val INSTANCE = ShadeAppSinkSystemUIHooks()

        private const val CLS_DEPTH = "com.android.systemui.statusbar.NotificationShadeDepthController"
        private const val CLS_PANEL = "com.android.systemui.statusbar.phone.NotificationPanelViewController"
        private const val CLS_QS_FRAGMENT = "com.android.systemui.qs.QSFragment"
        private const val CLS_WALLPAPER_MANAGER = "android.app.WallpaperManager"
        private const val HEARTBEAT_MS = 120L
        private const val KEY_MASTER = "master_switch"
        private const val MIN_DELTA = 0.003f
        private const val MIN_SEND_INTERVAL_MS = 16L
        private const val PREFS_TTL_MS = 1000L
        /** 开机早期 AMS 广播诊断短路 hook 可能尚未就绪，此窗口内限制进度广播频率兜底。 */
        private const val BOOT_WTF_GUARD_MS = 30_000L
        private const val BOOT_THROTTLE_MS = 200L
        private const val PREFS = "nevis_prefs"
        private const val TAG = "Nevis.ShadeSink.SysUI"

        @Volatile private var cachedPrefs: SharedPreferences? = null
        @Volatile private var cachedPrefsMs = 0L
        @Volatile private var blurZoom = 0.0f
        @Volatile private var blurZoomSeen = false
        @Volatile private var ctxRef: Context? = null
        @Volatile private var emitOrigin = "callback"
        @Volatile private var enabledCache = false
        @Volatile private var enabledFalseStreak = 0
        @Volatile private var installed = false
        @Volatile private var lastBeatLogMs = 0L
        @Volatile private var lastBootThrottleSendMs = 0L
        @Volatile private var lastQsMs = 0L
        @Volatile private var lastSendLogMs = 0L
        @Volatile private var lastSendLogValue = -1.0f
        @Volatile private var lastSentMs = 0L
        @Volatile private var lastSentValue = -1.0f
        @Volatile private var lastShadeMs = 0L
        @Volatile private var lastZoomMs = 0L
        @Volatile private var masterCache = true
        @Volatile private var masterFalseStreak = 0
        @Volatile private var moduleRef: YukiModule? = null
        @Volatile private var qsCollapseLatch = false
        @Volatile private var qsExpansion = 0.0f
        @Volatile private var qsFragmentHooked = false
        @Volatile private var qsFractionMethod: Method? = null
        @Volatile private var qsSession = false
        @Volatile private var shadeExpansion = 0.0f
        @Volatile private var valueSrc = "shade"
        @Volatile private var wasEnabled = false
        @Volatile private var zoomHooked = false

        @JvmStatic
        private fun clamp(v: Float, lo: Float, hi: Float): Float = maxOf(lo, minOf(hi, v))

        /**
         * SystemUI 启动时拿不到 Application 的 500ms 重试链（RetryRunnable 回调入口）。
         */
        @JvmStatic
        fun `resolveContext$tryResolve`(module: YukiModule, counter: RetryCounter, handler: Handler) {
            var app: Application? = null
            runCatching {
                val o = Class.forName("android.app.ActivityThread")
                    .getDeclaredMethod("currentApplication")
                    .invoke(null)
                if (o is Application) app = o
            }
            if (app != null) {
                ctxRef = app.applicationContext
                HookLog.i(module, TAG, "event=shade_sink_sysui result=context_ok attempt=${counter.f3792d}")
                return
            }
            val attempt = ++counter.f3792d
            if (attempt <= 20) {
                handler.postDelayed(RetryRunnable(module, counter, handler), 500L)
            } else {
                HookLog.w(module, TAG, "event=shade_sink_sysui result=fail reason=no_application")
            }
        }

        /** NotificationShadeDepthController#onPanelExpansionChanged：读 shade。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$0$0`(self: ShadeAppSinkSystemUIHooks, module: YukiModule, chain: XposedInterface.Chain): Any? {
            val args = chain.args
            val a0 = args.firstOrNull()
            if (a0 is Number) {
                shadeExpansion = clamp(a0.toFloat(), 0.0f, 1.0f)
                lastShadeMs = SystemClock.elapsedRealtime()
            }
            self.schedulePublish(module)
            return chain.proceed()
        }

        /** NPVC#setQsExpansion：先 proceed 再反射读 QS 分数（兜底）。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$2$0`(self: ShadeAppSinkSystemUIHooks, module: YukiModule, chain: XposedInterface.Chain): Any? {
            val ret = chain.proceed()
            if (!qsFragmentHooked) {
                val q = self.readQsFraction(chain.thisObject)
                if (q >= 0.0f) {
                    qsExpansion = q
                    lastQsMs = SystemClock.elapsedRealtime()
                }
            }
            self.schedulePublish(module)
            return ret
        }

        /** QSFragment#setQsExpansion(float,float)：归一化 QS 进度主采集点（兜底路径）。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$3$0`(self: ShadeAppSinkSystemUIHooks, module: YukiModule, chain: XposedInterface.Chain): Any? {
            val args = chain.args
            val a0 = args.firstOrNull()
            if (a0 is Number) {
                qsExpansion = clamp(a0.toFloat(), 0.0f, 1.0f)
                lastQsMs = SystemClock.elapsedRealtime()
            }
            self.schedulePublish(module)
            return chain.proceed()
        }

        /** WallpaperManager#setWallpaperZoomOut：权威模糊半径只读采集点。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$4$0`(self: ShadeAppSinkSystemUIHooks, module: YukiModule, chain: XposedInterface.Chain): Any? {
            var zoom: Float? = null
            runCatching {
                val args = chain.args
                val a1 = if (args.size > 1) args[1] else null
                if (a1 is Number) zoom = clamp(a1.toFloat(), 0.0f, 1.0f)
            }
            val ret = chain.proceed()
            zoom?.let { runCatching { self.noteBlurZoom(module, it) } }
            return ret
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.content.SharedPreferences
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerB
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.FieldRef
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.HashCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.LeashListSingleton
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.MathCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.PrefixCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.SchedRunnable
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.Arrays
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】framework 侧窗口下沉（system_server）。
 *
 * ★ 207 起 NevisModule 不再安装本类，仅保留作还原对照；但 DispatchHookerB /
 * SchedRunnable 仍引用其静态 lambda 入口，必须保留这些签名以编译通过。
 * 还原程度：编译级 —— jadx 的 Result.Failure 冗余模式清理为 runCatching 等价写法。
 */
class FrameworkShadeSinkHooks private constructor() {
    /** 窗口 leash 描述：SurfaceControl + 宽 + 高。 */
    class Leash(@JvmField val sc: Any, @JvmField val w: Int, @JvmField val h: Int) {
        fun component1(): Any = sc
        fun component2(): Int = w
        fun component3(): Int = h
        fun copy(sc: Any, w: Int, h: Int): Leash {
            Checks.f(sc, "sc")
            return Leash(sc, w, h)
        }
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Leash) return false
            return sc == other.sc && w == other.w && h == other.h
        }
        override fun hashCode(): Int {
            var result = sc.hashCode()
            result = 31 * result + w
            result = 31 * result + h
            return result
        }
    }

    // ------------------------------------------------------------ 反射遍历

    private fun acceptZoomToken(wms: Any?, token: Any?): Boolean {
        if (wms == null || token == null) return true
        val cached = tokenOwner[token]
        if (cached != null) return cached
        val accept = runCatching {
            (wms.javaClass.getMethod("acceptZoomToken", token.javaClass).invoke(wms, token) as? Boolean) ?: true
        }.getOrDefault(true)
        if (tokenOwner.size > 256) tokenOwner.clear()
        tokenOwner[token] = accept
        return accept
    }

    private fun applySink() {
        refreshConfig(SystemClock.elapsedRealtime())
        val enabled = enabledCache
        val progress = if (SystemClock.elapsedRealtime() - ShadeAppSinkState.lastProgressMs > BROADCAST_FRESH_MS) {
            0.0f
        } else {
            MathCompat.w(ShadeAppSinkState.progress, 0.0f, 1.0f)
        }
        val wms = wmsRef ?: return
        if (isSystemAnimating(wms)) {
            val now = SystemClock.elapsedRealtime()
            if (animatingSinceMs == 0L) animatingSinceMs = now
            val animMs = now - animatingSinceMs
            if (animMs < ANIM_STUCK_RELEASE_MS) {
                if (!yielding) {
                    resetToIdentity(lastLeashes)
                    throttledLog("event=shade_sink_fw result=yield reason=window_animation src=$animReason ms=$animMs")
                }
                yielding = true
                ShadeAppSinkState.progress = 0.0f
                ShadeAppSinkState.lastAppliedScale = 1.0f
                lastLeashes = emptyLeashes()
                invalidateLeashCache()
                return
            }
            if (!animStuckLogged) {
                animStuckLogged = true
                NevisLog.w(TAG, "event=shade_sink_fw result=override reason=animation_stuck src=$animReason ms=$animMs")
            }
        } else {
            animatingSinceMs = 0L
            animStuckLogged = false
        }
        val wasYielding = yielding
        yielding = false
        if (wasYielding) displayMs = 0L
        if (!enabled && ShadeAppSinkState.lastAppliedScale == 1.0f && lastLeashes.isEmpty()) return

        val factor = MathCompat.x(factorCache, 50, 200) / 100.0f
        val scale = if (!enabled || progress <= 0.0f) 1.0f
                    else MathCompat.w(1.0f - (0.08f * progress * factor), MIN_SCALE, 1.0f)
        if (scale == ShadeAppSinkState.lastAppliedScale && !wasYielding) return

        val merge: List<Leash> = if (scale < 1.0f) {
            merge(collectLeashesCached(wms, SystemClock.elapsedRealtime(), wasYielding), lastLeashes)
        } else {
            invalidateLeashCache()
            merge(emptyLeashes(), lastLeashes)
        }
        if (merge.isEmpty()) {
            throttledLog("event=shade_sink_fw result=skip reason=no_leash scale=$scale wms=true")
            ShadeAppSinkState.lastAppliedScale = scale
            lastLeashes = emptyLeashes()
            return
        }
        val tx = runCatching { txCtor?.newInstance() }.getOrNull() ?: return
        ensureDisplayMetrics(wms, merge)
        val cx = displayW / 2.0f
        val cy = displayH / 2.0f
        for (leash in merge) {
            runCatching {
                mSetMatrix?.invoke(tx, leash.sc, scale, 0.0f, 0.0f, scale)
                mSetPosition?.let { m ->
                    val d = 1.0f - scale
                    m.invoke(tx, leash.sc, d * cx, d * cy)
                }
            }
        }
        runCatching { mApply?.invoke(tx) }.onFailure {
            NevisLog.w(TAG, "event=shade_sink_fw_apply result=fail err=${it.javaClass.simpleName}:${it.message}")
        }
        ShadeAppSinkState.lastAppliedScale = scale
        lastLeashes = if (scale < 1.0f) merge else emptyLeashes()
        if (scale < 1.0f) scheduleResetWatchdog()
        throttledLog(
            "event=shade_sink_fw result=applied p=$progress scale=$scale factor=$factor" +
                " leashes=${merge.size} enabled=$enabled broadcast=$everBroadcast yield_release=$wasYielding center=${cx}x$cy"
        )
    }

    private fun collectLeashes(obj: Any?): List<Leash> {
        val root = getField(obj ?: return emptyLeashes(), "mRoot") ?: return emptyLeashes()
        val out = ArrayList<Leash>(8)
        val seen = IdentityHashMap<Any, Boolean>()
        val cl = Consumer::class.java.classLoader ?: ClassLoader.getSystemClassLoader()
        val proxy = Proxy.newProxyInstance(cl, arrayOf(Consumer::class.java), object : InvocationHandler {
            override fun invoke(p: Any?, m: Method, a: Array<out Any?>?): Any? =
                `collectLeashes$lambda$0`(out, seen, p, m, a)
        })
        runCatching { mForAllActivities?.invoke(root, proxy) }.onFailure {
            NevisLog.w(TAG, "event=shade_sink_fw_traverse result=fail err=${it.javaClass.simpleName}:${it.message}")
        }
        return out
    }

    private fun collectLeashesCached(obj: Any?, now: Long, force: Boolean): List<Leash> {
        if (!force && leashCache.isNotEmpty() && now - leashCacheMs < LEASH_CACHE_MS) return leashCache
        val collected = collectLeashes(obj)
        leashCache = collected
        leashCacheMs = now
        return collected
    }

    private fun collectOne(obj: Any?, out: MutableList<Leash>, seen: IdentityHashMap<Any, Boolean>) {
        if (obj == null || obj.javaClass.name != CLS_AR) return
        val visible = runCatching {
            val r = mIsVisible?.invoke(obj)
            (r as? Boolean) ?: true
        }.getOrDefault(true)
        if (!visible) return
        var target = runCatching { mGetTask?.invoke(obj) }.getOrNull() ?: obj
        val sc = runCatching { mGetSurfaceControl?.invoke(target) }.getOrNull() ?: return
        if (seen.put(sc, true) != null) return
        val rect = runCatching { mGetBounds?.invoke(target) as? Rect }.getOrNull()
        out.add(Leash(sc, rect?.width() ?: 0, rect?.height() ?: 0))
    }

    private fun ensureDisplayMetrics(obj: Any?, leashes: List<Leash>) {
        val now = SystemClock.elapsedRealtime()
        if (displayW > 0.0f && now - displayMs < DISPLAY_CACHE_MS) return
        val pair = runCatching {
            val display = mGetDefaultDisplay?.invoke(obj)
            val rect = mGetBounds?.invoke(display) as? Rect
            if (rect != null && rect.width() > 0 && rect.height() > 0) {
                Pair(rect.width().toFloat(), rect.height().toFloat())
            } else null
        }.getOrNull()
        if (pair != null) {
            displayW = pair.first
            displayH = pair.second
            displayMs = now
            return
        }
        val dm = runCatching { Resources.getSystem().displayMetrics }.getOrNull()
        var w = dm?.widthPixels?.toFloat() ?: 0.0f
        var h = dm?.heightPixels?.toFloat() ?: 0.0f
        val maxW = leashes.maxOfOrNull { it.w }?.toFloat() ?: 0.0f
        val maxH = leashes.maxOfOrNull { it.h }?.toFloat() ?: 0.0f
        if (w <= 0.0f) w = maxW
        if (h <= 0.0f) h = maxH
        displayW = w
        displayH = h
        displayMs = now
    }

    private fun ensureWms(obj: Any?) {
        val service = getField(obj ?: return, "mService") ?: return
        wmsRef = service
        val handler = getField(service, "mH")
        mainHandler = handler as? Handler
        NevisLog.i(TAG, "event=shade_sink_fw_wms result=ok handler=${mainHandler != null}")
    }

    private fun factorInt(): Int {
        if (HookConfigCache.contains(ShadeAppSinkState.KEY_FACTOR)) {
            return HookConfigCache.getInt(ShadeAppSinkState.KEY_FACTOR, 100)
        }
        return remotePrefs()?.getInt(ShadeAppSinkState.KEY_FACTOR, 100) ?: 100
    }

    /** 沿继承链查找字段，找不到返回 null。 */
    private fun findField(cls: Class<*>?, name: String): Field? {
        var c = cls
        while (c != null && c != Any::class.java) {
            try { return c.getDeclaredField(name) } catch (ignored: Throwable) { /* 继续向父类 */ }
            c = c.superclass
        }
        return null
    }

    private fun findMethod(cls: Class<*>?, name: String, vararg params: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val m = runCatching { c.getDeclaredMethod(name, *params) }.getOrNull()
            if (m != null) return m
            c = c.superclass
        }
        return null
    }

    private fun getField(obj: Any?, name: String): Any? {
        var c: Class<*>? = obj?.javaClass ?: return null
        while (c != null && c != Any::class.java) {
            val field = runCatching { c.getDeclaredField(name) }.getOrNull()
            if (field != null) {
                field.isAccessible = true
                return runCatching { field.get(obj) }.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    private fun installReceiver(module: YukiModule) {
        if (receiverInstalled) return
        receiverAttempts++
        var ctx: Context? = null
        runCatching {
            val at = Class.forName("android.app.ActivityThread")
            runCatching {
                val mApp = at.getDeclaredMethod("currentApplication")
                mApp.isAccessible = true
                val app = mApp.invoke(null)
                if (app is Context) ctx = app.applicationContext
            }.onFailure { NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=app_ctx_lookup", it) }
            if (ctx == null) {
                val mSys = at.getDeclaredMethod("getSystemContext")
                mSys.isAccessible = true
                val atInst = at.getDeclaredMethod("currentActivityThread").invoke(null)
                val sc = mSys.invoke(atInst)
                if (sc is Context) ctx = sc
            }
        }.onFailure { NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=ctx_lookup", it) }
        if (ctx == null) {
            NevisLog.w(TAG, "event=shade_sink_fw_recv result=retry reason=no_context attempt=$receiverAttempts")
            retryReceiver(module)
            return
        }
        val filter = IntentFilter().apply {
            addAction(XposedRepo.ACTION_SYNC_CONFIG)
            addAction(ShadeAppSinkState.ACTION_PROGRESS)
        }
        val recv = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                Checks.f(c, "c")
                Checks.f(intent, "intent")
                runCatching {
                    when (intent?.action) {
                        XposedRepo.ACTION_SYNC_CONFIG -> {
                            val bundle = intent.getBundleExtra(XposedRepo.EXTRA_KV)
                            if (bundle != null && !bundle.isEmpty) {
                                HookConfigCache.apply(bundle)
                                configMs = 0L
                            }
                        }
                        ShadeAppSinkState.ACTION_PROGRESS -> {
                            everBroadcast = true
                            lastBroadcastMs = SystemClock.elapsedRealtime()
                            val p = intent.getFloatExtra(ShadeAppSinkState.EXTRA_PROGRESS, 0.0f)
                            ShadeAppSinkState.noteProgress(p)
                            scheduleApply()
                            throttledRecvLog("event=shade_sink_fw_receive result=ok p=$p enabled=$enabledCache")
                        }
                    }
                }.onFailure {
                    NevisLog.w("Nevis.ShadeSink.Fw", "event=shade_sink_fw_receive result=fail err=${it.javaClass.simpleName}")
                }
            }
        }
        runCatching {
            ctx.registerReceiver(recv, filter)
            receiverInstalled = true
            ctx.sendBroadcast(Intent(XposedRepo.ACTION_SYNC_REQUEST).setPackage(NEVIS_PKG))
            NevisLog.i(TAG, "event=shade_sink_fw_sync result=installed src=application attempt=$receiverAttempts")
        }.onFailure { primaryFail ->
            NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=register_primary attempt=$receiverAttempts", primaryFail)
            val sys = runCatching {
                val at = Class.forName("android.app.ActivityThread")
                val thread = at.getDeclaredMethod("currentActivityThread").invoke(null)
                val sc = at.getDeclaredMethod("getSystemContext").invoke(thread)
                sc as? Context
            }.getOrNull()
            if (sys == null) {
                retryReceiver(module)
                return
            }
            runCatching {
                sys.registerReceiver(recv, filter)
                receiverInstalled = true
                sys.sendBroadcast(Intent(XposedRepo.ACTION_SYNC_REQUEST).setPackage(NEVIS_PKG))
                NevisLog.i(TAG, "event=shade_sink_fw_sync result=installed src=system_context attempt=$receiverAttempts")
            }.onFailure {
                NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=register_system attempt=$receiverAttempts", it)
                retryReceiver(module)
            }
        }
    }

    private fun retryReceiver(module: YukiModule) {
        if (receiverInstalled || receiverAttempts >= 20) {
            if (!receiverInstalled) NevisLog.w(TAG, "event=shade_sink_fw_recv result=fail reason=retries_exhausted attempt=$receiverAttempts")
            return
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (!receiverInstalled) INSTANCE.installReceiver(module)
        }, 500L)
    }

    private fun installSessionHook(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_SESSION) }.getOrNull()
        if (cls == null) {
            NevisLog.w(TAG, "event=shade_sink_fw_hook result=skip reason=session_class_missing")
            return
        }
        val binderCls = runCatching { cl.loadClass("android.os.IBinder") }.getOrDefault(IBinder::class.java)
        val findMethod = findMethod(cls, "setWallpaperZoomOut", binderCls, Float::class.javaPrimitiveType!!)
        if (findMethod == null) {
            NevisLog.w(TAG, "event=shade_sink_fw_hook result=skip reason=method_not_found")
            return
        }
        findMethod.isAccessible = true
        runCatching {
            module.hook(findMethod).setId("shade_sink_session_zoom").setPriority(50)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept(DispatchHookerB(1, this))
            NevisLog.i(TAG, "event=shade_sink_fw_hook result=ok target=Session#setWallpaperZoomOut")
        }.onFailure {
            NevisLog.w(TAG, "event=shade_sink_fw_hook result=fail err=${it.javaClass.simpleName}:${it.message}")
        }
    }

    /** v239：短路 AMS 对 ACTION_PROGRESS 广播的 new Throwable() 抓栈。 */
    private fun installBroadcastCheckHook(module: YukiModule, cl: ClassLoader) {
        runCatching {
            val ams = cl.loadClass("com.android.server.am.ActivityManagerService")
            val target = ams.declaredMethods.firstOrNull { it.name == "checkBroadcastFromSystem" }
            if (target == null) {
                NevisLog.w(TAG, "event=shade_sink_fw_ams_hook result=skip reason=method_not_found")
                return
            }
            target.isAccessible = true
            module.hook(target).setId("shade_sink_skip_ams_broadcast_check").setPriority(50)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val shouldSkip = runCatching {
                        chain.args.any { a ->
                            (a is Intent && ShadeAppSinkState.ACTION_PROGRESS == a.action) ||
                                (a is String && ShadeAppSinkState.ACTION_PROGRESS == a)
                        }
                    }.getOrDefault(false)
                    if (shouldSkip) null else chain.proceed()
                }
            NevisLog.i(TAG, "event=shade_sink_fw_ams_hook result=ok target=${target.name} sig=${Arrays.toString(target.parameterTypes)}".replace("}", ""))
        }.onFailure {
            NevisLog.w(TAG, "event=shade_sink_fw_ams_hook result=fail err=${it.javaClass.simpleName}:${it.message}")
        }
    }

    private fun invalidateLeashCache() {
        leashCache = emptyLeashes()
        leashCacheMs = 0L
    }

    private fun isLauncherOwner(pkg: String): Boolean =
        PrefixCompat.j0(pkg, "launcher", true) || PrefixCompat.j0(pkg, "quickstep", true)

    private fun isSystemAnimating(wms: Any?): Boolean {
        val controller = runCatching { fRecentsAnim?.get(wms) }.getOrNull()
        if (controller != null && recentsControllerAnimating(controller)) {
            animReason = "recents"
            return true
        }
        // 206：不再把 AppTransition.isRunning() 当让位判据（QS 自身过渡会误伤）。
        animReason = "none"
        return false
    }

    private fun recentsControllerAnimating(controller: Any): Boolean {
        runCatching {
            val m = findMethod(controller.javaClass, "isAnimating")
            if (m != null) {
                m.isAccessible = true
                val r = m.invoke(controller)
                if (r is Boolean) return r
            }
        }
        runCatching {
            val fCanceled = findField(controller.javaClass, "mCanceled")
            val fPending = findField(controller.javaClass, "mPendingStart")
            if (fCanceled == null && fPending == null) return false
            var canceled = false
            if (fCanceled != null) {
                fCanceled.isAccessible = true
                val v = fCanceled.get(controller)
                canceled = v is Boolean && v
            }
            if (canceled) return false
            if (fPending != null) {
                fPending.isAccessible = true
                val v = fPending.get(controller)
                return v is Boolean && v
            }
            return false
        }.onFailure { return false }
        return false
    }

    private fun merge(a: List<Leash>, b: List<Leash>): List<Leash> {
        if (b.isEmpty()) return a
        val out = ArrayList<Leash>(b.size + a.size)
        val seen = IdentityHashMap<Any, Boolean>()
        for (leash in a) if (seen.put(leash.sc, true) == null) out.add(leash)
        for (leash in b) if (seen.put(leash.sc, true) == null) out.add(leash)
        return out
    }

    private fun onSessionCall(session: Any?, token: Any?, zoom: Float) {
        if (session != null && (wmsRef == null || mainHandler == null)) ensureWms(session)
        val wms = wmsRef
        val now = SystemClock.elapsedRealtime()
        if ((!everBroadcast || now - lastBroadcastMs >= BROADCAST_FRESH_MS) && !yielding && wms != null && acceptZoomToken(wms, token)) {
            ShadeAppSinkState.noteProgress(MathCompat.w(zoom, 0.0f, 1.0f))
            scheduleApply()
        } else {
            if (ShadeAppSinkState.lastAppliedScale == 1.0f && lastLeashes.isEmpty() && !yielding) return
            scheduleApply()
        }
    }

    private fun prepareReflection(cl: ClassLoader) {
        runCatching {
            val wc = cl.loadClass(CLS_WC)
            val config = cl.loadClass(CLS_CONFIG)
            val ar = cl.loadClass(CLS_AR)
            val sc = cl.loadClass(CLS_SC)
            val tx = cl.loadClass(CLS_TX)
            mGetSurfaceControl = findMethod(wc, "getSurfaceControl")?.also { it.isAccessible = true }
            mGetBounds = findMethod(config, "getBounds")?.also { it.isAccessible = true }
            mIsVisible = findMethod(wc, "isVisible")?.also { it.isAccessible = true }
            mGetTask = findMethod(ar, "getTask")?.also { it.isAccessible = true }
            mForAllActivities = findMethod(wc, "forAllActivities", Consumer::class.java)?.also { it.isAccessible = true }
            txCtor = tx.getDeclaredConstructor().also { it.isAccessible = true }
            val f = Float::class.javaPrimitiveType!!
            mSetMatrix = tx.getDeclaredMethod("setMatrix", sc, f, f, f, f).also { it.isAccessible = true }
            mSetPosition = tx.getDeclaredMethod("setPosition", sc, f, f).also { it.isAccessible = true }
            mApply = tx.getDeclaredMethod("apply").also { it.isAccessible = true }
            NevisLog.i(TAG, "event=shade_sink_fw_reflect result=ok")
        }.onFailure {
            NevisLog.w(TAG, "event=shade_sink_fw_reflect result=fail err=${it.javaClass.simpleName}:${it.message}")
        }
        runCatching {
            val wms = cl.loadClass(CLS_WMS)
            val ws = cl.loadClass(CLS_WS)
            val dc = cl.loadClass(CLS_DC)
            val at = cl.loadClass(CLS_APP_TRANSITION)
            fRecentsAnim = findField(wms, "mRecentsAnimationController")?.also { it.isAccessible = true }
            fAppTransition = findField(dc, "mAppTransition")?.also { it.isAccessible = true }
            fWindowMap = findField(wms, "mWindowMap")?.also { it.isAccessible = true }
            mGetOwningPackage = findMethod(ws, "getOwningPackage")?.also { it.isAccessible = true }
            mGetDefaultDisplay = findMethod(wms, "getDefaultDisplayContentLocked")?.also { it.isAccessible = true }
            mAppTransitionRunning = findMethod(at, "isRunning")?.also { it.isAccessible = true }
            pkgFilterAvailable = fWindowMap != null && mGetOwningPackage != null
            NevisLog.i(
                TAG,
                "event=shade_sink_fw_yield_reflect result=ok display=${mGetDefaultDisplay != null}" +
                    " running=${mAppTransitionRunning != null} windowMap=${fWindowMap != null}" +
                    " owningPkg=${mGetOwningPackage != null} pkg_filter=$pkgFilterAvailable"
            )
        }.onFailure { NevisLog.w(TAG, "event=shade_sink_fw_yield_reflect result=fail err=${it.javaClass.simpleName}") }
    }

    private fun refreshConfig(now: Long) {
        if (configMs != 0L && now - configMs < CONFIG_CACHE_MS) return
        enabledCache = switchOn()
        factorCache = factorInt()
        configMs = now
    }

    private fun resetToIdentity(leashes: List<Leash>) {
        val tx = runCatching { txCtor?.newInstance() }.getOrNull() ?: return
        for (leash in leashes) {
            runCatching { mSetMatrix?.invoke(tx, leash.sc, 1.0f, 0.0f, 0.0f, 1.0f) }
        }
        runCatching { mApply?.invoke(tx) }
    }

    private fun scheduleApply() {
        if (!applyPending.compareAndSet(false, true)) return
        val handler = mainHandler
        if (handler == null) {
            applyPending.set(false)
            runCatching { applySink() }
            return
        }
        if (!handler.post(SchedRunnable(1))) {
            applyPending.set(false)
            runCatching { applySink() }
        }
    }

    private fun scheduleResetWatchdog() {
        if (!resetPending.compareAndSet(false, true)) return
        val handler = mainHandler
        if (handler == null) {
            resetPending.set(false)
            return
        }
        if (!handler.postDelayed(SchedRunnable(0), RESET_WATCHDOG_MS)) resetPending.set(false)
    }

    private fun switchOn(): Boolean {
        val enabled = if (HookConfigCache.contains(ShadeAppSinkState.KEY_ENABLED)) {
            HookConfigCache.getBoolean(ShadeAppSinkState.KEY_ENABLED, false)
        } else {
            remotePrefs()?.getBoolean(ShadeAppSinkState.KEY_ENABLED, false) ?: false
        }
        if (!enabled) return false
        return if (HookConfigCache.contains("master_switch")) {
            HookConfigCache.getBoolean("master_switch", true)
        } else {
            remotePrefs()?.getBoolean("master_switch", true) ?: true
        }
    }

    private fun throttledLog(msg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLogMs < LOG_THROTTLE_MS) return
        lastLogMs = now
        NevisLog.i(TAG, msg)
    }

    private fun throttledRecvLog(msg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRecvLogMs < LOG_THROTTLE_MS) return
        lastRecvLogMs = now
        NevisLog.i(TAG, msg)
    }

    private fun remotePrefs(): SharedPreferences? = runCatching { moduleRef?.getRemotePreferences(PREFS) }.getOrNull()

    fun install(module: YukiModule, cl: ClassLoader) {
        Checks.f(module, "module")
        Checks.f(cl, "cl")
        if (installed) return
        installed = true
        moduleRef = module
        NevisLog.bind(module)
        NevisLog.i(TAG, "event=shade_sink_fw_install enter")
        prepareReflection(cl)
        installReceiver(module)
        installSessionHook(module, cl)
        installBroadcastCheckHook(module, cl)
    }

    companion object {
        @JvmField val INSTANCE = FrameworkShadeSinkHooks()

        /** 反编译桩单例（ArrayList<Any?>）在编译期视为空 List<Leash>；运行期内容始终为空。 */
        @Suppress("UNCHECKED_CAST")
        private fun emptyLeashes(): List<Leash> = LeashListSingleton.f8836d as List<Leash>

        private const val BROADCAST_FRESH_MS = 350L
        private const val CLS_APP_TRANSITION = "com.android.server.wm.AppTransition"
        private const val CLS_AR = "com.android.server.wm.ActivityRecord"
        private const val CLS_CONFIG = "com.android.server.wm.ConfigurationContainer"
        private const val CLS_DC = "com.android.server.wm.DisplayContent"
        private const val CLS_SC = "android.view.SurfaceControl"
        private const val CLS_SESSION = "com.android.server.wm.Session"
        private const val CLS_TX = "android.view.SurfaceControl\$Transaction"
        private const val CLS_WC = "com.android.server.wm.WindowContainer"
        private const val CLS_WMS = "com.android.server.wm.WindowManagerService"
        private const val CLS_WS = "com.android.server.wm.WindowState"
        private const val CONFIG_CACHE_MS = 500L
        private const val DISPLAY_CACHE_MS = 3000L
        private const val LEASH_CACHE_MS = 500L
        private const val LOG_THROTTLE_MS = 3000L
        private const val MIN_SCALE = 0.7f
        private const val NEVIS_PKG = "com.Nevkythera.OnyxUIEnhance.Nevis"
        private const val PREFS = "nevis_prefs"
        private const val RESET_WATCHDOG_MS = 520L
        private const val TAG = "Nevis.ShadeSink.Fw"
        private const val ANIM_STUCK_RELEASE_MS = 2000L

        private val applyPending = AtomicBoolean(false)
        private val resetPending = AtomicBoolean(false)
        private val tokenOwner = ConcurrentHashMap<Any, Boolean>()

        @Volatile private var animatingSinceMs = 0L
        @Volatile private var animReason: String? = null
        @Volatile private var animStuckLogged = false
        @Volatile private var configMs = 0L
        @Volatile private var displayH = 0.0f
        @Volatile private var displayMs = 0L
        @Volatile private var displayW = 0.0f
        @Volatile private var enabledCache = false
        @Volatile private var everBroadcast = false
        @Volatile private var fAppTransition: Field? = null
        @Volatile private var fRecentsAnim: Field? = null
        @Volatile private var fWindowMap: Field? = null
        @Volatile private var factorCache = 100
        @Volatile private var installed = false
        @Volatile private var lastBroadcastMs = 0L
        @Volatile private var lastLeashes: List<Leash> = emptyLeashes()
        @Volatile private var lastLogMs = 0L
        @Volatile private var lastRecvLogMs = 0L
        @Volatile private var leashCache: List<Leash> = emptyLeashes()
        @Volatile private var leashCacheMs = 0L
        @Volatile private var mAppTransitionRunning: Method? = null
        @Volatile private var mApply: Method? = null
        @Volatile private var mForAllActivities: Method? = null
        @Volatile private var mGetBounds: Method? = null
        @Volatile private var mGetDefaultDisplay: Method? = null
        @Volatile private var mGetOwningPackage: Method? = null
        @Volatile private var mGetSurfaceControl: Method? = null
        @Volatile private var mGetTask: Method? = null
        @Volatile private var mIsVisible: Method? = null
        @Volatile private var mSetMatrix: Method? = null
        @Volatile private var mSetPosition: Method? = null
        @Volatile private var mainHandler: Handler? = null
        @Volatile private var moduleRef: YukiModule? = null
        @Volatile private var pkgFilterAvailable = false
        @Volatile private var receiverAttempts = 0
        @Volatile private var receiverInstalled = false
        @Volatile private var txCtor: Constructor<*>? = null
        @Volatile private var wmsRef: Any? = null
        @Volatile private var yielding = false

        /** Consumer.accept 动态代理回调：收集一个 Activity 的 leash。 */
        @JvmStatic
        fun `collectLeashes$lambda$0`(
            out: ArrayList<Leash>, seen: IdentityHashMap<Any, Boolean>, proxy: Any?, method: Method, args: Array<out Any?>?,
        ): Any? {
            if (method.name != "accept" || args.isNullOrEmpty()) return null
            runCatching { INSTANCE.collectOne(args[0], out, seen) }
            return null
        }

        /** DispatchHookerB(variant=1) 转发入口：Session#setWallpaperZoomOut。 */
        @JvmStatic
        fun `installSessionHook$lambda$4$0`(self: FrameworkShadeSinkHooks, chain: XposedInterface.Chain): Any? {
            Checks.f(chain, "chain")
            val args = chain.args
            Checks.e(args, "getArgs(...)")
            val token = ListCompat.n0(args, 0)
            val args2 = chain.args
            Checks.e(args2, "getArgs(...)")
            val raw = ListCompat.n0(args2, 1)
            val zoom = (raw as? Float) ?: 0.0f
            val proceed = runCatching { chain.proceed() }.getOrNull()
            runCatching { self.onSessionCall(chain.thisObject, token, zoom) }
            return proceed
        }

        /** SchedRunnable(variant=1)：延迟应用下沉。 */
        @JvmStatic
        fun `scheduleApply$lambda$0`() {
            applyPending.set(false)
            runCatching { INSTANCE.applySink() }
                .onFailure { NevisLog.w(TAG, "event=shade_sink_fw_apply result=crash err=${it.javaClass.simpleName}:${it.message}") }
        }

        /** SchedRunnable(variant=0)：看门狗到期后复位。 */
        @JvmStatic
        fun `scheduleResetWatchdog$lambda$1`() {
            resetPending.set(false)
            if (ShadeAppSinkState.lastAppliedScale == 1.0f && lastLeashes.isEmpty()) return
            runCatching { INSTANCE.applySink() }
        }
    }
}

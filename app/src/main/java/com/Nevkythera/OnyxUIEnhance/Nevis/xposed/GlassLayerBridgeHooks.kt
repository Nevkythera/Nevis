package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Parcelable
import android.util.Log
import android.view.View
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import java.lang.ref.WeakReference
import java.lang.reflect.Array
import java.lang.reflect.Modifier
import java.util.function.Consumer

/**
 * 液态玻璃「Shade 后方显示内容」实时采样桥接。
 *
 * Android 11 的 `SurfaceControl.screenshot` 已无 minLayer/maxLayer 参数，
 * 全屏抓屏会把 QS 面板本体抓进纹理，只能靠 suppressDraw + sleep 等待
 * 隐藏生效，既卡顿又无法做实时采样。
 *
 * 本机 ROM 提供隐藏 API `SurfaceControl.captureLayersExcluding(...)`，可在
 * SurfaceFlinger 合成截图时直接排除指定 layer 及其整棵子树：
 *  - system_server 侧读出 `DisplayContent.getSurfaceControl()` 以及 WMS 中所有
 *    存活的 SystemUI 窗口 SC（包括 Shade 窗口），经 Parcelable 广播交给 SystemUI；
 *  - SystemUI 侧同时从 Compose 所在 View 的 `ViewRootImpl.getSurfaceControl()`
 *    动态取 Shade 窗口 SC，两份并集作为 exclude；
 *  - 每次采样调用 `captureLayersExcluding(displaySc, crop, frameScale,
 *    RGBA_8888, excludes)`，直接得到不含 Shade 的背景帧，零 suppressDraw、
 *    零 sleep、零自反馈，可高频实时采样。
 *
 * 关键坑：AOSP 11 的 `android_view_SurfaceControl.cpp#nativeCaptureLayers`
 * 对 exclude 数组逐项把 jlong 转成 C++ `SurfaceControl*`，若指针为 null
 * 则抛 `NullPointerException("Exclude layer is null")`。`ViewRootImpl`
 * 构造时的 `new SurfaceControl()` 以及 `destroySurface()` 调用 `release()`
 * 之后，对象的 `mNativeObject` 都是 0。因此所有 SC 在使用前必须校验
 * `mNativeObject != 0`，且本地 Shade SC 不得永久缓存空壳。
 */
object GlassLayerBridgeHooks {

    private const val TAG = "Nevis.GlassBridge"
    const val ACTION_REQUEST_DISPLAY_SC = "com.nevkythera.nevis.action.GLASS_REQUEST_DISPLAY_SC"
    const val ACTION_REPLY_DISPLAY_SC = "com.nevkythera.nevis.action.GLASS_REPLY_DISPLAY_SC"
    const val EXTRA_DISPLAY_SC = "nevis_glass_display_sc"
    const val EXTRA_EXCLUDE_SCS = "nevis_glass_exclude_scs"
    const val SYSTEM_SERVER_PACKAGE = "android"
    const val SYSTEMUI_PACKAGE = "com.android.systemui"

    /** SystemUI 侧：system_server 传来的 DisplayContent SurfaceControl。 */
    @Volatile
    var displaySurfaceControl: Any? = null
        private set

    /** SystemUI 侧：本地解析到的 Shade 窗口 SurfaceControl（可动态刷新）。 */
    @Volatile
    var shadeSurfaceControl: Any? = null
        private set

    /** SystemUI 侧：system_server 从 WMS 枚举出的 SystemUI 窗口 SC（可靠备用源）。 */
    @Volatile
    private var wmsExcludeSurfaceControls: List<Any> = emptyList()

    private var shadeViewRef: WeakReference<View>? = null
    @Volatile private var uiContext: Context? = null
    private val lastRefreshAt = java.util.concurrent.atomic.AtomicLong(0L)
    private var exemptionsApplied = false
    private var lastShadeState = ""
    private var lastCaptureFail = ""
    private var diagNoExcludeDone = false

    // ── 反射句柄一次性缓存 ──────────────────────────────────────────────
    // 实时采样下 captureBehindShade 每帧都会调用：旧实现每帧重复 getDeclaredField
    // （WMS 排除列表可能十余个 SC，每个都要反射读 mNativeObject）、getDeclaredMethod，
    // 甚至扫描 Bitmap.declaredMethods 全表寻找 wrapHardwareBuffer，都是纯浪费。
    private val scCls: Class<*> by lazy { Class.forName("android.view.SurfaceControl") }
    private val scArrayCls: Class<*> by lazy { Array.newInstance(scCls, 0).javaClass }
    private val nativeField: java.lang.reflect.Field by lazy {
        scCls.getDeclaredField("mNativeObject").apply { isAccessible = true }
    }
    private val nameField: java.lang.reflect.Field by lazy {
        scCls.getDeclaredField("mName").apply { isAccessible = true }
    }
    private val captureExcludingMethod: java.lang.reflect.Method by lazy {
        scCls.getDeclaredMethod(
            "captureLayersExcluding",
            scCls, Rect::class.java, Float::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, scArrayCls,
        )
    }
    /** ScreenshotGraphicBuffer 的类与取值方法缓存（按类变化刷新）。 */
    @Volatile private var cachedSgbCls: Class<*>? = null
    @Volatile private var getGraphicBufferMethod: java.lang.reflect.Method? = null
    @Volatile private var getColorSpaceMethod: java.lang.reflect.Method? = null
    /** Bitmap.wrapHardwareBuffer 重载缓存（真机实参为 GraphicBuffer）。 */
    @Volatile private var cachedGbCls: Class<*>? = null
    @Volatile private var wrapHardwareBufferMethod: java.lang.reflect.Method? = null

    /**
     * Android 11 上 `captureLayersExcluding` / `ViewRootImpl.getSurfaceControl`
     * 属于 blacklist 非 SDK API；注入模块 dex 需显式豁免才能反射调用。
     */
    private fun ensureHiddenApiExemptions() {
        if (exemptionsApplied) return
        exemptionsApplied = true
        runCatching {
            val vm = Class.forName("dalvik.system.VMRuntime")
            val rt = vm.getDeclaredMethod("getRuntime").invoke(null)
            vm.getDeclaredMethod("setHiddenApiExemptions", kotlin.Array<String>::class.java)
                .invoke(rt, arrayOf("L"))
        }
    }

    private fun obtainContext(): Context? {
        runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val m = at.getDeclaredMethod("currentApplication").apply { isAccessible = true }
            (m.invoke(null) as? Application)?.applicationContext?.let { return it }
        }
        runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val mt = at.getDeclaredMethod("currentActivityThread").apply { isAccessible = true }
            val ms = at.getDeclaredMethod("getSystemContext").apply { isAccessible = true }
            (ms.invoke(mt.invoke(null)) as? Context)?.let { return it }
        }
        return null
    }

    /** 沿类层次查找任意可见性的方法（system_server 侧多数为 package-private）。 */
    private fun findMethod(
        clazz: Class<*>,
        name: String,
        vararg params: Class<*>,
    ): java.lang.reflect.Method? {
        var c: Class<*>? = clazz
        while (c != null) {
            c.declaredMethods.firstOrNull { m ->
                m.name == name && m.parameterTypes.contentEquals(params)
            }?.let { m ->
                m.isAccessible = true
                return m
            }
            c = c.superclass
        }
        return null
    }

    private fun nativeOf(sc: Any): Long = runCatching { nativeField.getLong(sc) }.getOrDefault(0L)

    private fun nameOf(sc: Any): String? = runCatching { nameField.get(sc) as? String }.getOrNull()

    /** system_server 侧：响应 SystemUI 请求，回传 DisplayContent SC 与全部 SystemUI 窗口 SC。 */
    fun installSystemServer(module: YukiModule) {
        ensureHiddenApiExemptions()
        SystemServerReady.schedule(
            tag = TAG,
            label = "glass_bridge_server",
            action = {
                val ctx = obtainContext()
                    ?: throw SystemServerReady.NotReadyException("no_system_context")
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.action != ACTION_REQUEST_DISPLAY_SC) return
                        runCatching {
                            val root = resolveWindowRoot()
                            val sc = resolveDisplaySurfaceControl(root)
                            val excludes = runCatching { resolveSystemUiWindowSurfaceControls(root) }
                                .onFailure {
                                    module.log(
                                        Log.WARN, TAG,
                                        "event=glass_bridge_wms_excludes result=fail err=${describe(it)}",
                                    )
                                }.getOrDefault(emptyList())
                            val reply = Intent(ACTION_REPLY_DISPLAY_SC)
                                .setPackage(SYSTEMUI_PACKAGE)
                            if (sc != null) reply.putExtra(EXTRA_DISPLAY_SC, sc as Parcelable)
                            if (excludes.isNotEmpty()) {
                                val list = ArrayList<Parcelable>(excludes.size)
                                for (e in excludes) (e as? Parcelable)?.let { list.add(it) }
                                reply.putParcelableArrayListExtra(EXTRA_EXCLUDE_SCS, list)
                            }
                            context.sendBroadcast(reply)
                            module.log(
                                Log.INFO, TAG,
                                "event=glass_bridge_reply result=${if (sc != null) "ok" else "null"} excludes=${excludes.size}",
                            )
                        }.onFailure {
                            module.log(Log.WARN, TAG, "event=glass_bridge_reply result=fail err=$it")
                        }
                    }
                }
                ctx.registerReceiver(
                    receiver,
                    IntentFilter(ACTION_REQUEST_DISPLAY_SC),
                    null,
                    android.os.Handler(android.os.Looper.getMainLooper()),
                )
                module.log(Log.INFO, TAG, "event=glass_bridge_install result=ok where=system_server")
            },
        )
    }

    /** 反射 ServiceManager.getService("window") → WMS.mRoot。 */
    private fun resolveWindowRoot(): Any {
        val sm = Class.forName("android.os.ServiceManager")
        val getService = findMethod(sm, "getService", String::class.java)
            ?: error("no ServiceManager.getService")
        val wms = getService.invoke(null, "window") ?: error("no window service")
        return wms.javaClass.getDeclaredField("mRoot").apply { isAccessible = true }.get(wms)
            ?: error("no WMS.mRoot")
    }

    /** 反射 RootWindowContainer.getDisplayContent(0).getSurfaceControl()。 */
    private fun resolveDisplaySurfaceControl(root: Any): Any? {
        val getDc = findMethod(root.javaClass, "getDisplayContent", Int::class.javaPrimitiveType!!)
            ?: error("no RootWindowContainer.getDisplayContent")
        val dc = getDc.invoke(root, 0) ?: error("no DisplayContent(0)")
        val getSc = findMethod(dc.javaClass, "getSurfaceControl")
            ?: error("no DisplayContent.getSurfaceControl")
        return getSc.invoke(dc)?.takeIf { nativeOf(it) != 0L }
            ?: error("no valid DisplayContent SurfaceControl")
    }

    /**
     * 反射 RootWindowContainer.forAllWindows(Consumer, boolean) 枚举所有
     * packageName=com.android.systemui 的 WindowState，收集其存活的 SC。
     * 这些 SC 来自 WMS，native handle 必然与 DisplayContent SC 同属 SurfaceFlinger
     * 当前存活的 layer，可绕过 SystemUI 侧 ViewRootImpl.mSurfaceControl 为空壳的问题。
     */
    private fun resolveSystemUiWindowSurfaceControls(root: Any): List<Any> {
        val out = ArrayList<Any>()
        val forAll = findMethod(
            root.javaClass,
            "forAllWindows",
            Consumer::class.java,
            Boolean::class.javaPrimitiveType!!,
        ) ?: error("no RootWindowContainer.forAllWindows")
        forAll.invoke(
            root,
            Consumer<Any> { ws ->
                runCatching {
                    val attrs = ws.javaClass.getDeclaredField("mAttrs")
                        .apply { isAccessible = true }.get(ws) ?: return@Consumer
                    val pkg = attrs.javaClass.getDeclaredField("packageName")
                        .apply { isAccessible = true }.get(attrs)
                    if (SYSTEMUI_PACKAGE != pkg) return@Consumer
                    val sc = findMethod(ws.javaClass, "getSurfaceControl")?.invoke(ws)
                        ?: return@Consumer
                    if (nativeOf(sc) != 0L) out.add(sc)
                }
            },
            true,
        )
        return out
    }

    /** SystemUI 侧：接收 DisplayContent SC 与 WMS 排除层列表，并主动发起一次请求。 */
    fun installSystemUi(module: YukiModule) {
        ensureHiddenApiExemptions()
        SystemServerReady.schedule(
            tag = TAG,
            label = "glass_bridge_systemui",
            action = {
                val ctx = obtainContext()
                    ?: throw SystemServerReady.NotReadyException("no_application")
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.action != ACTION_REPLY_DISPLAY_SC) return
                        runCatching {
                            val sc = intent.getParcelableExtra<Parcelable>(EXTRA_DISPLAY_SC)
                            val list = intent.getParcelableArrayListExtra<Parcelable>(EXTRA_EXCLUDE_SCS)
                            if (sc != null && nativeOf(sc) != 0L) {
                                displaySurfaceControl = sc
                                module.log(Log.INFO, TAG, "event=glass_bridge_got_display_sc result=ok")
                            } else {
                                module.log(Log.WARN, TAG, "event=glass_bridge_got_display_sc result=null_or_released")
                            }
                            wmsExcludeSurfaceControls = list.orEmpty().filter { nativeOf(it) != 0L }
                            module.log(
                                Log.INFO, TAG,
                                "event=glass_bridge_got_wms_excludes count=${wmsExcludeSurfaceControls.size}",
                            )
                        }.onFailure {
                            module.log(Log.WARN, TAG, "event=glass_bridge_got_display_sc result=fail err=$it")
                        }
                    }
                }
                ctx.registerReceiver(receiver, IntentFilter(ACTION_REPLY_DISPLAY_SC))
                uiContext = ctx
                ctx.sendBroadcast(Intent(ACTION_REQUEST_DISPLAY_SC).setPackage(SYSTEM_SERVER_PACKAGE))
                module.log(Log.INFO, TAG, "event=glass_bridge_install result=ok where=systemui")
            },
        )
    }

    /** 从 QS 面板内的 View 取所属窗口（Shade 窗口）的 SurfaceControl；仅接受非零 native handle。 */
    private fun resolveLocalShade(view: View): Any? {
        val vr = View::class.java.getDeclaredMethod("getViewRootImpl").apply { isAccessible = true }
            .invoke(view) ?: return null
        val sc = findMethod(vr.javaClass, "getSurfaceControl")?.invoke(vr) ?: return null
        return sc.takeIf { nativeOf(it) != 0L }
    }

    fun rememberShade(view: View?) {
        if (view == null) return
        // 实时采样每帧都会调用：同一 View 不重复分配 WeakReference
        if (shadeViewRef?.get() !== view) shadeViewRef = WeakReference(view)
        ensureHiddenApiExemptions()
        val cached = shadeSurfaceControl
        if (cached != null && nativeOf(cached) != 0L) return
        val result = runCatching { resolveLocalShade(view) }
        val sc = result.getOrNull()
        shadeSurfaceControl = sc
        val sig = if (sc != null) {
            "ok native=${nativeOf(sc)} name=${nameOf(sc)}"
        } else {
            "null_or_released err=${result.exceptionOrNull()?.let { describe(it) }.orEmpty()}"
        }
        if (sig != lastShadeState) {
            lastShadeState = sig
            // 本地 ViewRootImpl.mSurfaceControl 为空壳/release 属预期情况，
            // 由 system_server 下发的 WMS 窗口 SC 接管排除，不作为故障告警
            NevisLog.i(TAG, "event=glass_bridge_got_shade_sc result=$sig")
        }
    }

    /** 展开异常链，避免 InvocationTargetException 把真正的 native / hidden-api 原因吞掉。 */
    private fun describe(err: Throwable): String {
        val sb = StringBuilder()
        var t: Throwable? = err
        var i = 0
        while (t != null && i < 4) {
            if (i > 0) sb.append(" <- ")
            sb.append(t.javaClass.simpleName)
            t.message?.let { sb.append(':').append(it) }
            t = t.cause
            i++
        }
        return sb.toString()
    }

    /**
     * 排除 Shade 子树抓取其后方显示内容，直接输出目标分辨率位图。
     * 失败返回 null，由调用方回退原 `SurfaceControl.screenshot` 路径。
     */
    fun captureBehindShade(crop: Rect, outW: Int, outH: Int): Bitmap? {
        val displaySc = displaySurfaceControl?.takeIf { nativeOf(it) != 0L }
        if (displaySc == null || crop.width() <= 0 || crop.height() <= 0) return null
        ensureHiddenApiExemptions()
        // 本地 Shade SC 可能为构造空壳或已被 ViewRootImpl#destroySurface 释放，每次抓帧前复核
        shadeViewRef?.get()?.let { rememberShade(it) }
        val localShade = shadeSurfaceControl?.takeIf { nativeOf(it) != 0L }
        val wmsExcludes = wmsExcludeSurfaceControls.filter { nativeOf(it) != 0L }
        val excludes = ArrayList<Any>(wmsExcludes.size + 1)
        if (localShade != null) excludes.add(localShade)
        excludes.addAll(wmsExcludes)
        if (excludes.isEmpty()) return null

        var stage = "init"
        val frameScale = outW.toFloat() / crop.width().toFloat()
        fun invokeCapture(exclude: Any): Any? {
            stage = "capture"
            return captureExcludingMethod.invoke(
                null, displaySc, Rect(crop), frameScale, PixelFormat.RGBA_8888, exclude,
            )
        }
        fun toBitmap(sgb: Any): Bitmap {
            stage = "buffer"
            val sgbCls = sgb.javaClass
            var getGb = getGraphicBufferMethod
            if (getGb == null || cachedSgbCls !== sgbCls) {
                getGb = sgbCls.getMethod("getGraphicBuffer").apply { isAccessible = true }
                getGraphicBufferMethod = getGb
                getColorSpaceMethod = runCatching {
                    sgbCls.getMethod("getColorSpace").apply { isAccessible = true }
                }.getOrNull()
                cachedSgbCls = sgbCls
            }
            val gb = getGb.invoke(sgb) ?: throw IllegalStateException("getGraphicBuffer=null")
            val cs = runCatching { getColorSpaceMethod?.invoke(sgb) as? ColorSpace }.getOrNull()
            // 真机 Android 11：getGraphicBuffer() 返回 android.graphics.GraphicBuffer（hide），
            // Bitmap.wrapHardwareBuffer 有 (GraphicBuffer, ColorSpace) 与
            // (HardwareBuffer, ColorSpace) 两个重载；按运行时实参类型匹配并缓存。
            stage = "wrap_gb"
            var wrapErr: Throwable? = null
            val gbCls = gb.javaClass
            var wrap = wrapHardwareBufferMethod
            if (wrap == null || cachedGbCls !== gbCls) {
                wrap = Bitmap::class.java.declaredMethods.firstOrNull { m ->
                    m.name == "wrapHardwareBuffer" &&
                        Modifier.isStatic(m.modifiers) &&
                        m.parameterTypes.size == 2 &&
                        m.parameterTypes[0].isAssignableFrom(gbCls) &&
                        ColorSpace::class.java.isAssignableFrom(m.parameterTypes[1])
                }?.apply { isAccessible = true }
                wrapHardwareBufferMethod = wrap
                cachedGbCls = gbCls
            }
            if (wrap != null) {
                runCatching { wrap.invoke(null, gb, cs) as? Bitmap }
                    .fold(onSuccess = { if (it != null) return it }, onFailure = { wrapErr = it })
            }
            // 降级：GraphicBuffer → HardwareBuffer.createFromGraphicBuffer → wrapHardwareBuffer
            stage = "wrap_hb"
            val hbCls = Class.forName("android.hardware.HardwareBuffer")
            val create = hbCls.getDeclaredMethod("createFromGraphicBuffer", gbCls)
                .apply { isAccessible = true }
            val hb = create.invoke(null, gb)
                ?: throw IllegalStateException("createFromGraphicBuffer=null ${wrapErr?.let { describe(it) }.orEmpty()}")
            try {
                val wrapHb = Bitmap::class.java.getDeclaredMethod(
                    "wrapHardwareBuffer", hbCls, ColorSpace::class.java,
                ).apply { isAccessible = true }
                return wrapHb.invoke(null, hb, cs) as? Bitmap
                    ?: throw IllegalStateException("wrapHardwareBuffer=null ${wrapErr?.let { describe(it) }.orEmpty()}")
            } finally {
                runCatching { hbCls.getMethod("close").invoke(hb) }
            }
        }
        var stageAtFail = "init"
        val primary = runCatching {
            val exclude = Array.newInstance(scCls, excludes.size)
            for (i in excludes.indices) Array.set(exclude, i, excludes[i])
            val sgb = invokeCapture(exclude)
                ?: throw IllegalStateException("captureLayersExcluding=null")
            val hw = toBitmap(sgb)
            stage = "copy"
            val out = hw.copy(Bitmap.Config.ARGB_8888, false)
            if (out == null || out.width < 2 || out.height < 2) {
                throw IllegalStateException("copy invalid ${out?.width}x${out?.height}")
            }
            lastCaptureFail = ""
            out
        }.onFailure {
            stageAtFail = stage
            val extra = if (!diagNoExcludeDone) {
                diagNoExcludeDone = true
                val empty = Array.newInstance(scCls, 0)
                val d = runCatching { invokeCapture(empty) != null }
                    .fold(onSuccess = { "ok=$it" }, onFailure = { "err=${describe(it)}" })
                " diag_no_exclude=$d"
            } else ""
            val line = "event=glass_bridge_capture result=fail stage=$stage excludes=${excludes.size}" +
                " local=${localShade != null} wms=${wmsExcludes.size} err=${describe(it)}$extra"
            if (line != lastCaptureFail) {
                lastCaptureFail = line
                NevisLog.w(TAG, line)
            }
        }.getOrNull()
        if (primary != null) return primary

        // 抓帧失败补救：capture 阶段失败几乎都是 excludes 里混入了刚在窗口重建/折叠瞬间
        // 被释放的 SurfaceControl（Java 字段仍非 0，但 SurfaceFlinger 侧已失效），
        // 导致 native 返回 null 或抛 "Exclude layer is null"。此时：
        // 1) 用更小的排除候选集再试（仅本地 Shade SC / 仅 WMS 列表），排除掉坏项；
        // 2) 无论重试结果如何都触发一次节流刷新，重新向 system_server 拉取最新窗口 SC 列表。
        if (stageAtFail == "capture") {
            val retries = ArrayList<List<Any>>(2)
            if (localShade != null && wmsExcludes.isNotEmpty()) {
                // 两套来源都有时才有「换一套」的意义；只剩一套还失败说明该套本身失效，直接刷新
                retries.add(listOf(localShade))
                retries.add(wmsExcludes)
            }
            for (subset in retries) {
                val r = runCatching {
                    val arr = Array.newInstance(scCls, subset.size)
                    for (i in subset.indices) Array.set(arr, i, subset[i])
                    val sgb = invokeCapture(arr)
                        ?: throw IllegalStateException("captureLayersExcluding=null")
                    val hw = toBitmap(sgb)
                    stage = "copy"
                    val out = hw.copy(Bitmap.Config.ARGB_8888, false)
                    if (out == null || out.width < 2 || out.height < 2) {
                        throw IllegalStateException("copy invalid ${out?.width}x${out?.height}")
                    }
                    out
                }.getOrNull()
                if (r != null) {
                    lastCaptureFail = ""
                    return r
                }
            }
        }
        refreshExcludes()
        return null
    }

    /**
     * 重新解析本地 Shade SC 并节流地请求 system_server 重新下发 DisplayContent / WMS 窗口 SC。
     * 窗口折叠、解锁导致的 SurfaceControl 重建会让旧排除集失效，下一帧靠这次刷新恢复抓帧。
     */
    fun refreshExcludes(throttleMs: Long = 300L) {
        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastRefreshAt.get()
        if (now - prev < throttleMs) return
        if (!lastRefreshAt.compareAndSet(prev, now)) return
        resetShade()
        runCatching {
            uiContext?.sendBroadcast(
                Intent(ACTION_REQUEST_DISPLAY_SC).setPackage(SYSTEM_SERVER_PACKAGE),
            )
        }
    }

    /** Shade 层重建（窗口 recreate）时清空缓存，下一次抓帧重新解析。 */
    fun resetShade() {
        shadeSurfaceControl = null
        shadeViewRef = null
        lastShadeState = ""
    }
}

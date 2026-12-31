package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.Context
import android.graphics.Rect
import android.net.wifi.WifiManager
import android.os.ResultReceiver
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.WeakHashMap

/**
 * 从 W527「状态栏与系统修复」v1.5 移植的五项修复（仅搬 hook 方法，去掉机型硬门禁）。
 *
 * 全部默认关闭，由五个独立开关分别直接控制各自 hook 门控（无总门控）；
 * 开关关闭时每个 hook 直接透传原方法，零副作用。
 *
 * 作用域分配（与 Nevis 现有 `system` 作用域一致，无需新增 LSPosed 条目）：
 * - [installSystemUi] → SystemUI 进程，三项：状态栏防误触、QS 编辑器轻量与拖拽批量提交、
 *   QS 分页对齐与回弹裁切修复；
 * - [installSystemServer] → system_server（`android` 包）进程，两项：熄屏纯色层修复、
 *   无线/电池统计回退修复。
 *
 * 合成类（`$$ExternalSyntheticLambda5` / `TileAdapter$5` / 字段 `f$0` / `this$0`）
 * 沿用原 ROM 实证名称，逐组 try/catch 隔离，任一缺失只记日志不影响其它修复。
 */
object OnyxUIFixesHooks {

    private const val TAG = "Nevis.OnyxUI Fix"

    private const val CLS_PANEL_BAR = "com.android.systemui.statusbar.phone.PanelBar"
    private const val CLS_PHONE_STATUS_BAR = "com.android.systemui.statusbar.phone.PhoneStatusBarView"
    private const val CLS_QS_PANEL = "com.android.systemui.qs.QSPanel"
    private const val CLS_PAGED_TILE_LAYOUT = "com.android.systemui.qs.PagedTileLayout"
    private const val CLS_CUSTOMIZE_TILE = "com.android.systemui.qs.customize.CustomizeTileView"
    private const val CLS_TILE_BASE = "com.android.systemui.qs.tileimpl.QSTileBaseView"
    private const val CLS_TILE_ADAPTER = "com.android.systemui.qs.customize.TileAdapter"
    private const val CLS_QS_CUSTOMIZER = "com.android.systemui.qs.customize.QSCustomizer"
    private const val CLS_QS_TILE_HOST = "com.android.systemui.qs.QSTileHost"
    private const val CLS_TUNER_SERVICE = "com.android.systemui.tuner.TunerServiceImpl"
    private const val CLS_TUNABLE = "com.android.systemui.tuner.TunerService\$Tunable"
    private const val CLS_COLOR_FADE = "com.android.server.display.ColorFade"
    private const val CLS_BATTERY_WORKER = "com.android.server.am.BatteryExternalStatsWorker"
    private const val CLS_SYNC_RESULT_RECEIVER = "android.os.SynchronousResultReceiver"
    private const val CLS_MODEM_INFO = "android.telephony.ModemActivityInfo"
    private const val CLS_BATTERY_STATS = "com.android.internal.os.BatteryStatsImpl"

    private const val ACTION_STATE_DRAG = 2

    /** 连续 3 次无效 modem 计数后的冷却时长（15 分钟）。 */
    private const val RADIO_RETRY_COOLDOWN_MS = 900_000L

    private var cachedPrefs: android.content.SharedPreferences? = null
    private var prefsReadAt = 0L

    // ---- framework 侧无线统计回退状态 ----
    private val currentSample = ThreadLocal<Sample>()
    private var misses = 0
    @Volatile private var retryAt = 0L

    private class Sample {
        var skipped: Any? = null
        var fallback = false
    }

    private class Drag(
        val adapterRef: WeakReference<Any>,
        val hostRef: WeakReference<Any>,
        val user: Int,
        val original: List<*>,
    ) {
        var latest: List<*> = original
        var moving = false
    }

    private fun pref(module: YukiModule): android.content.SharedPreferences? {
        val now = SystemClock.elapsedRealtime()
        cachedPrefs?.let { if (now - prefsReadAt < 1000L) return it }
        prefsReadAt = now
        cachedPrefs = runCatching { module.getRemotePreferences(NevisConfig.PREFS_NAME) }.getOrNull()
        return cachedPrefs
    }

    private fun readBool(module: YukiModule, key: String): Boolean {
        val cached = if (HookConfigCache.contains(key)) HookConfigCache.getBoolean(key, false) else false
        val remote = pref(module)?.getBoolean(key, false) ?: false
        // 双通道取 OR：广播丢失时 HookConfigCache 可能滞留旧 false，原本的
        // 「缓存优先」会压过已提交的远程 true，导致开关确认并重启后仍不生效；
        // 反过来 daemon 失效时远程偏好不可用，缓存里的 true 仍能兜底。
        return cached || remote
    }

    /** 单项开关直接控制对应 hook 门控。 */
    private fun enabled(module: YukiModule, key: String): Boolean =
        readBool(module, key)

    private fun field(type: Class<*>, name: String): Field {
        var c: Class<*>? = type
        while (c != null) {
            runCatching { return c.getDeclaredField(name).apply { isAccessible = true } }
            c = c.superclass
        }
        error("field_not_found: ${type.name}#$name")
    }

    /** 沿 superclass 查找方法：ROM 的 PagedTileLayout#onLayout 声明在父类上。 */
    private fun method(type: Class<*>, name: String, vararg params: Class<*>): Method {
        var c: Class<*>? = type
        while (c != null) {
            runCatching { return c.getDeclaredMethod(name, *params).apply { isAccessible = true } }
            c = c.superclass
        }
        error("method_not_found: ${type.name}#$name")
    }

    // =====================================================================
    // SystemUI 侧三项
    // =====================================================================

    fun installSystemUi(module: YukiModule, cl: ClassLoader) {
        runCatching { installStatusBarTapGuard(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=w527_install result=fail part=tap_guard err=$it") }
        runCatching { installQsEditorAndTileDrag(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=w527_install result=fail part=qs_editor err=$it") }
        runCatching { installQsBounceAndPageAlignment(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=w527_install result=fail part=qs_bounce err=$it") }
    }

    /** 修复 1：状态栏全收起态下单点轻触防误触；下滑超过 scaledTouchSlop 或多指时回放原 DOWN。 */
    private fun installStatusBarTapGuard(module: YukiModule, cl: ClassLoader) {
        val bar = cl.loadClass(CLS_PANEL_BAR)
        val statusBar = cl.loadClass(CLS_PHONE_STATUS_BAR)
        val panelField = field(bar, "mPanel")
        val collapsed = method(panelField.type, "isFullyCollapsed")
        val onTouch = method(bar, "onTouchEvent", MotionEvent::class.java)
        val pending = WeakHashMap<View, MotionEvent>()

        module.hook(onTouch)
            .setId("w527_status_bar_tap_guard")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_STATUS_BAR_TAP_GUARD)) {
                    return@intercept chain.proceed()
                }
                val self = chain.thisObject ?: return@intercept chain.proceed()
                if (!statusBar.isInstance(self)) return@intercept chain.proceed()
                val view = self as View
                val event = chain.args[0] as? MotionEvent ?: return@intercept chain.proceed()
                val action = event.actionMasked
                if (action == MotionEvent.ACTION_DOWN) {
                    synchronized(pending) { pending.remove(view)?.recycle() }
                    val controller = runCatching { panelField.get(view) }.getOrNull() ?: return@intercept chain.proceed()
                    val isCollapsed = runCatching { collapsed.invoke(controller) as Boolean }.getOrDefault(false)
                    if (!isCollapsed || event.pointerCount != 1 || event.y < 0f || event.y >= view.height) {
                        return@intercept chain.proceed()
                    }
                    synchronized(pending) { pending[view] = MotionEvent.obtain(event) }
                    // onTouchEvent 返回 boolean：拦截必须返回 true（等价于原版 call.setResult(true)）
                    return@intercept true
                }
                val down = synchronized(pending) { pending[view] }
                if (down == null) return@intercept chain.proceed()
                val multi = action == MotionEvent.ACTION_POINTER_DOWN
                val drag = action == MotionEvent.ACTION_MOVE &&
                    event.rawY - down.rawY > ViewConfiguration.get(view.context).scaledTouchSlop
                if (!drag && !multi) {
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        synchronized(pending) { pending.remove(view) }
                        down.recycle()
                    }
                    return@intercept true
                }
                synchronized(pending) { pending.remove(view) }
                try {
                    chain.proceed(arrayOf<Any?>(down))
                } finally {
                    down.recycle()
                }
            }
        HookLog.w(module, TAG, "event=w527_install result=ok target=PanelBar#onTouchEvent")
    }

    /** 修复 2：QS 编辑器预览轻量 + 拖拽排序批量提交，消除原 ROM 编辑态卡顿。 */
    private fun installQsEditorAndTileDrag(module: YukiModule, cl: ClassLoader) {
        val preview = cl.loadClass(CLS_CUSTOMIZE_TILE)
        val base = cl.loadClass(CLS_TILE_BASE)
        val updateTileSettings = method(base, "updateQsTileSettings")

        module.hook(updateTileSettings)
            .setId("w527_qs_editor_preview")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) {
                    HookLog.d(
                        module, TAG,
                        "event=w527_qs_editor hit=update_qs_tile_settings action=gate_off " +
                            "item=${readBool(module, NevisConfig.KEY_W527_QS_EDITOR)}",
                    )
                    return@intercept chain.proceed()
                }
                if (preview.isInstance(chain.thisObject)) {
                    HookLog.d(module, TAG, "event=w527_qs_editor hit=update_qs_tile_settings action=skip_preview")
                    return@intercept null
                }
                chain.proceed()
            }

        // 摘掉预览磁贴的 TunerService 订阅，避免编辑偏好变化时所有预览重算
        val callback = cl.loadClass("$CLS_TILE_BASE\$\$ExternalSyntheticLambda5")
        val owner = field(callback, "f\$0")
        if (owner.type == base) {
            val tuner = cl.loadClass(CLS_TUNER_SERVICE)
            val tunable = cl.loadClass(CLS_TUNABLE)
            val addTunable = method(tuner, "addTunable", tunable, Array<String>::class.java)
            module.hook(addTunable)
                .setId("w527_qs_editor_tunable")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    if (!enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) return@intercept chain.proceed()
                    val listener = chain.args.getOrNull(0) ?: return@intercept chain.proceed()
                    if (callback.isInstance(listener) && preview.isInstance(runCatching { owner.get(listener) }.getOrNull())) {
                        HookLog.d(module, TAG, "event=w527_qs_editor hit=add_tunable action=skip_preview")
                        return@intercept null
                    }
                    chain.proceed()
                }
        }

        // ---- TileDrag：拖拽期间拦截逐格 changeTiles，结束时一次性提交 ----
        val adapter = cl.loadClass(CLS_TILE_ADAPTER)
        val callback5 = cl.loadClass("$CLS_TILE_ADAPTER\$5")
        val editor = cl.loadClass(CLS_QS_CUSTOMIZER)
        val recycler = cl.loadClass("androidx.recyclerview.widget.RecyclerView")
        val holder = cl.loadClass("${recycler.name}\$ViewHolder")
        val this0 = field(callback5, "this\$0")
        val editorAdapter = field(editor, "mTileAdapter")
        val hostField = field(adapter, "mHost")
        val specsField = field(adapter, "mCurrentSpecs")
        val tileHost = cl.loadClass(CLS_QS_TILE_HOST)
        val userField = field(tileHost, "mCurrentUser")
        val changeTiles = method(tileHost, "changeTiles", List::class.java, List::class.java)
        val active = ThreadLocal<Drag>()

        fun finish(source: Any?) {
            val drag = active.get() ?: return
            if (source == null || drag.adapterRef.get() !== source) return
            active.remove()
            val target = drag.hostRef.get() ?: return
            val sameHost = runCatching { hostField.get(source) === target }.getOrDefault(false)
            val sameUser = runCatching { userField.getInt(target) == drag.user }.getOrDefault(false)
            val sameSpecs = runCatching { specsField.get(source) === drag.latest }.getOrDefault(false)
            if (sameHost && sameUser && sameSpecs && drag.original != drag.latest) {
                runCatching { changeTiles.invoke(target, drag.original, drag.latest) }
            }
        }

        module.hook(method(callback5, "onSelectedChanged", holder, java.lang.Integer.TYPE))
            .setId("w527_qs_drag_selected")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val ret = chain.proceed()
                if (!enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) return@intercept ret
                val source = runCatching { this0.get(chain.thisObject ?: return@intercept ret) }.getOrNull()
                finish(source)
                val targetHolder = chain.args.getOrNull(0)
                val action = chain.args.getOrNull(1) as? Int ?: return@intercept ret
                if (targetHolder == null || action != ACTION_STATE_DRAG || source == null) return@intercept ret
                val target = runCatching { hostField.get(source) }.getOrNull() ?: return@intercept ret
                val specs = runCatching { specsField.get(source) as? List<*> }.getOrNull() ?: return@intercept ret
                val user = runCatching { userField.getInt(target) }.getOrDefault(0)
                active.set(Drag(WeakReference(source), WeakReference(target), user, specs))
                ret
            }

        val close = { chain: XposedInterface.Chain ->
            val ret = chain.proceed()
            if (enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) {
                finish(runCatching { editorAdapter.get(chain.thisObject) }.getOrNull())
            }
            ret
        }
        module.hook(method(editor, "hide"))
            .setId("w527_qs_drag_hide")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept(close)
        module.hook(method(editor, "onDetachedFromWindow"))
            .setId("w527_qs_drag_detach_editor")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept(close)
        module.hook(method(adapter, "onDetachedFromRecyclerView", recycler))
            .setId("w527_qs_drag_detach_adapter")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) finish(chain.thisObject)
                chain.proceed()
            }

        module.hook(method(callback5, "onMove", recycler, holder, holder))
            .setId("w527_qs_drag_move")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) return@intercept chain.proceed()
                val drag = active.get()
                val source = runCatching { this0.get(chain.thisObject ?: return@intercept chain.proceed()) }.getOrNull()
                val isOwner = drag != null && source != null && drag.adapterRef.get() === source
                if (isOwner) drag.moving = true
                val ret = chain.proceed()
                if (isOwner) drag.moving = false
                ret
            }

        module.hook(changeTiles)
            .setId("w527_qs_drag_batch")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_QS_EDITOR)) return@intercept chain.proceed()
                val drag = active.get() ?: return@intercept chain.proceed()
                val self = chain.thisObject
                if (drag.hostRef.get() !== self || chain.args.getOrNull(0) !== drag.latest) {
                    active.remove()
                    return@intercept chain.proceed()
                }
                val source = drag.adapterRef.get()
                val target = drag.hostRef.get()
                if (source == null || target == null ||
                    !runCatching { hostField.get(source) === target }.getOrDefault(false) ||
                    !runCatching { userField.getInt(target) == drag.user }.getOrDefault(false) ||
                    !runCatching { specsField.get(source) === drag.latest }.getOrDefault(false)
                ) {
                    active.remove()
                    return@intercept chain.proceed()
                }
                val newSpecs = chain.args.getOrNull(1) as? List<*> ?: return@intercept chain.proceed()
                if (!drag.moving) {
                    active.remove()
                    return@intercept chain.proceed(arrayOf<Any?>(drag.original, newSpecs))
                }
                drag.latest = newSpecs
                null
            }
        HookLog.w(module, TAG, "event=w527_install result=ok target=QS_editor+TileDrag")
    }

    /** 修复 3：QS 状态行与分页回弹不裁切 + 分页对齐。 */
    private fun installQsBounceAndPageAlignment(module: YukiModule, cl: ClassLoader) {
        val panel = cl.loadClass(CLS_QS_PANEL)
        val statusInfo = field(panel, "mQsStatusInfo")
        val pager = cl.loadClass(CLS_PAGED_TILE_LAYOUT)
        val addViewsAboveTiles = method(panel, "addViewsAboveTiles")
        val onLayout = method(pager, "onLayout", java.lang.Boolean.TYPE,
            java.lang.Integer.TYPE, java.lang.Integer.TYPE, java.lang.Integer.TYPE, java.lang.Integer.TYPE)
        val updatePageTranslations = method(pager, "updatePageTranslations")
        val bounceClips = WeakHashMap<ViewGroup, Rect>()

        fun allowBounce(view: ViewGroup) {
            if (!view.isHardwareAccelerated || view.width <= 0 || view.height <= 0 ||
                view.parent !is ViewGroup
            ) return
            val parent = view.parent as ViewGroup
            if (!CLS_QS_PANEL.equals(parent.javaClass.name) ||
                parent.height < view.bottom || view.top < 0
            ) return
            val current = view.clipBounds
            var bounds = synchronized(bounceClips) { bounceClips[view] }
            if (current != null && current != bounds) return
            if (bounds == null) {
                bounds = Rect()
                synchronized(bounceClips) { bounceClips[view] = bounds }
            }
            bounds.set(0, -view.top, view.width, parent.height - view.top)
            if (bounds != current) view.clipBounds = bounds
            view.clipChildren = false
            view.clipToPadding = false
            parent.clipChildren = false
        }

        module.hook(addViewsAboveTiles)
            .setId("w527_qs_status_bounce")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val ret = chain.proceed()
                if (!enabled(module, NevisConfig.KEY_W527_QS_BOUNCE)) return@intercept ret
                val self = chain.thisObject ?: return@intercept ret
                if (self.javaClass != panel) return@intercept ret
                val status = runCatching { statusInfo.get(self) as? ViewGroup }.getOrNull() ?: return@intercept ret
                if (status.parent !== self) return@intercept ret
                status.clipChildren = false
                status.clipToPadding = false
                ret
            }

        module.hook(onLayout)
            .setId("w527_qs_page_alignment")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val ret = chain.proceed()
                if (!enabled(module, NevisConfig.KEY_W527_QS_BOUNCE)) return@intercept ret
                val self = chain.thisObject
                if (!pager.isInstance(self)) return@intercept ret
                runCatching { updatePageTranslations.invoke(self) }
                allowBounce(self as ViewGroup)
                ret
            }
        HookLog.w(module, TAG, "event=w527_install result=ok target=QSPanel+PagedTileLayout")
    }

    // =====================================================================
    // system_server（android）侧两项
    // =====================================================================

    fun installSystemServer(module: YukiModule, cl: ClassLoader) {
        runCatching { installColorFadeSolidLayer(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=w527_install result=fail part=color_fade err=$it") }
        runCatching { installRadioStatsFallback(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=w527_install result=fail part=radio_stats err=$it") }
    }

    /** 修复 4：ColorFade SOLID 熄屏纯色层按 DisplayInfo natural 宽高与 layerStack 重建。 */
    private fun installColorFadeSolidLayer(module: YukiModule, cl: ClassLoader) {
        val fade = cl.loadClass(CLS_COLOR_FADE)
        val displayManager = field(fade, "mDisplayManagerInternal")
        val displayId = field(fade, "mDisplayId")
        val mode = field(fade, "mMode")
        val stack = field(fade, "mDisplayLayerStack")
        val width = field(fade, "mDisplayWidth")
        val height = field(fade, "mDisplayHeight")
        val prepared = field(fade, "mPrepared")
        val resources = field(fade, "mCreatedResources")
        val control = field(fade, "mSurfaceControl")
        val displayInfo = displayManager.type.getMethod("getDisplayInfo", java.lang.Integer.TYPE)
        val info = displayInfo.returnType
        val layerStack = field(info, "layerStack")
        val naturalWidth = info.getMethod("getNaturalWidth")
        val naturalHeight = info.getMethod("getNaturalHeight")
        val create = method(fade, "createSurface")
        val destroy = method(fade, "destroySurface")
        val prepare = method(fade, "prepare", Context::class.java, java.lang.Integer.TYPE)

        fun pathPrepare(target: Any): Boolean? {
            if (resources.getBoolean(target)) return null
            if (control.get(target) != null && mode.getInt(target) != 2) return null
            val infoObj = runCatching { displayInfo.invoke(displayManager.get(target), displayId.getInt(target)) }.getOrNull()
                ?: return false
            mode.setInt(target, 2)
            stack.setInt(target, layerStack.getInt(infoObj))
            width.setInt(target, naturalWidth.invoke(infoObj) as Int)
            height.setInt(target, naturalHeight.invoke(infoObj) as Int)
            var success = false
            try {
                success = create.invoke(target) as Boolean
                return success
            } finally {
                prepared.setBoolean(target, success)
                if (!success && control.get(target) != null) destroy.invoke(target)
            }
        }

        module.hook(prepare)
            .setId("w527_color_fade_solid")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_COLOR_FADE)) return@intercept chain.proceed()
                if ((chain.args.getOrNull(1) as? Int) != 2) return@intercept chain.proceed()
                val target = chain.thisObject ?: return@intercept chain.proceed()
                val result = runCatching { pathPrepare(target) }.getOrNull()
                if (result != null) result else chain.proceed()
            }
        HookLog.w(module, TAG, "event=w527_install result=ok target=ColorFade#prepare")
    }

    /** 修复 5：modem 计数无效时跳过同步等待并回退电池统计到网络统计，Wi-Fi 关闭态禁用增强上报。 */
    private fun installRadioStatsFallback(module: YukiModule, cl: ClassLoader) {
        val worker = cl.loadClass(CLS_BATTERY_WORKER)
        val receiver = cl.loadClass(CLS_SYNC_RESULT_RECEIVER)
        val modem = cl.loadClass(CLS_MODEM_INFO)
        val stats = cl.loadClass(CLS_BATTERY_STATS)
        val update = method(stats, "updateMobileRadioState", modem)
        val mStats = field(worker, "mStats")
        val getName = method(receiver, "getName")
        val isValid = method(modem, "isValid")

        module.hook(method(worker, "awaitControllerInfo", receiver))
            .setId("w527_await_controller_info")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_RADIO_STATS)) return@intercept chain.proceed()
                val sample = currentSample.get()
                val skipped = sample?.skipped
                if (skipped != null && chain.args.getOrNull(0) === skipped) {
                    sample.fallback = true
                    return@intercept null
                }
                val ret = chain.proceed()
                if (sample == null || !modem.isInstance(ret)) return@intercept ret
                val valid = runCatching { isValid.invoke(ret) as Boolean }.getOrDefault(false)
                if (valid) {
                    synchronized(this) {
                        misses = 0
                        retryAt = 0L
                    }
                    return@intercept ret
                }
                sample.fallback = true
                val cooled = synchronized(this) {
                    misses++
                    if (misses >= 3) retryAt = SystemClock.elapsedRealtime() + RADIO_RETRY_COOLDOWN_MS
                    misses == 3
                }
                if (cooled) HookLog.w(module, TAG, "event=w527_radio result=fallback reason=modem_invalid")
                null
            }

        module.hook(method(android.telephony.TelephonyManager::class.java, "requestModemActivityInfo", ResultReceiver::class.java))
            .setId("w527_request_modem_activity")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_RADIO_STATS)) return@intercept chain.proceed()
                val sample = currentSample.get()
                val arg = chain.args.getOrNull(0)
                if (sample != null && receiver.isInstance(arg) &&
                    SystemClock.elapsedRealtime() < retryAt &&
                    runCatching { getName.invoke(arg) as String }.getOrDefault("") == "telephony"
                ) {
                    sample.skipped = arg
                    return@intercept null
                }
                chain.proceed()
            }

        module.hook(method(WifiManager::class.java, "isEnhancedPowerReportingSupported"))
            .setId("w527_wifi_enhanced_reporting")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_RADIO_STATS)) return@intercept chain.proceed()
                if (currentSample.get() == null) return@intercept chain.proceed()
                val wifi = chain.thisObject as? WifiManager ?: return@intercept chain.proceed()
                if (wifi.wifiState == WifiManager.WIFI_STATE_DISABLED && !wifi.isScanAlwaysAvailable &&
                    !runCatching { wifi.javaClass.getDeclaredMethod("isWifiApEnabled").invoke(wifi) as Boolean }
                        .getOrDefault(false)
                ) return@intercept false
                chain.proceed()
            }

        module.hook(method(worker, "updateExternalStatsLocked",
            String::class.java, java.lang.Integer.TYPE,
            java.lang.Boolean.TYPE, java.lang.Boolean.TYPE, java.lang.Boolean.TYPE))
            .setId("w527_update_external_stats")
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                if (!enabled(module, NevisConfig.KEY_W527_RADIO_STATS)) return@intercept chain.proceed()
                val sample = Sample()
                currentSample.set(sample)
                val ret = try {
                    chain.proceed()
                } finally {
                    currentSample.remove()
                }
                if (sample.fallback) {
                    runCatching {
                        // 注意：不能写 invoke(obj, arrayOf<Any?>(null)) —— Kotlin 会把整个
                        // 数组当成单个 vararg 实参，反射收到的是 Object[]{null} 而不是 null，
                        // 与形参 ModemActivityInfo 类型不匹配 → IllegalArgumentException。
                        update.invoke(mStats.get(chain.thisObject), *arrayOf<Any?>(null))
                    }.onFailure { HookLog.w(module, TAG, "event=w527_radio result=stats_fallback_fail err=$it") }
                }
                ret
            }
        HookLog.w(module, TAG, "event=w527_install result=ok target=RadioStats")
    }
}

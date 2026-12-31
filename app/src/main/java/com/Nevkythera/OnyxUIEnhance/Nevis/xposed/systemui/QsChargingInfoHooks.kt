package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QsFrameCoalescer
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Locale
import kotlin.math.abs

/**
 * 「下拉通知中心时，在界面最顶部显示充电信息」（由旧「状态栏长按显示电池详情」迁移而来）。
 *
 * ## 交互
 * - 开关开启 + 正在充电 + 下拉通知中心（仅通知模式）→ 在底部 FAB 正下方显示信息条：
 *   单行英文缩写 `%.1fW %dmV %dmA · XhYm until full`（功率/电压/电流/充满剩余时间）。
 * - 文字不透明度跟随下拉程度：展开比例 frac 从 [0.06, 0.55] 线性映射到 alpha [0,1]，
 *   刚下拉时淡入、下拉越深越清晰；仅改 paint.alpha 自绘重绘，不触发布局。
 * - 收起面板、断开电源、息屏、关闭开关 → 信息条隐藏；充电中每秒刷新一次数值。
 *
 * ## 挂载点与显示时机（用户指定：跟随 FAB，但不受系统设置开关影响）
 * - **时机 = FAB 显隐方法**：hook `StatusBar#updateDismissAllVisibility(boolean)`。
 *   这是 FAB「清除所有通知」的权威显隐时机——通知中心展开/收起逐帧（来自
 *   `NPC#updateNotificationTranslucency()`）、锁屏状态切换（`onStateChanged()`）、
 *   设置项变化（TunerService）、启动通知（`setLaunchingNotification(false)`）全部汇入此处，
 *   与 FAB 完全同步。改为此处后，信息条时机与 FAB 一致，且不再依赖通用逐帧漏斗。
 * - **不读取系统设置开关**：ROM 内部用 `mShowDimissButton`（设置里"显示清除按钮"开关）
 *   决定 FAB 是否显示；本模块**绝不读取该开关**——设置关掉 FAB 时信息条照常显示。
 *   仅复用 ROM 语义中代表"通知中心出来"的三个量：`p1` + `isIsNotifOnlyMode()` + 展开比例。
 * - **挂载锚点 = FAB 本身**：信息条挂到 `StatusBar.mDismissAllButton`（FAB）的父容器，
 *   并以 FAB 引用为锚计算 bottomMargin；不再走 NPC 的 `mQsFrame.parent`。这样避开
 *   信息条与通知中心 QS 父容器（qs_frame 所在容器）重建的相互影响。
 * - **面板运动期间同样刷新**（用户要求数值实时）。为避免 `TextView.setText()` 的
 *   requestLayout 冒泡打断通知栈松手回落动画，信息条改用自绘 [ChargingInfoView]：
 *   更新文字只调 `invalidate()` 重绘，**不触发 measure/layout**，从根源杜绝布局冒泡。
 *
 * ## 反编译依据（/tmp/nevis_decompiled_refs/systemui_dec）
 * - FAB `@id/clear_notifications` = `StatusBar.mDismissAllButton`，55×55dp、bottomMargin 35dp、
 *   `layout_gravity=bottom|center`；与 `qs_frame` / `notification_stack_scroller` 同父容器
 *   （`NotificationsQuickSettingsContainer`，status_bar_expanded.xml）。
 * - FAB 显隐条件（StatusBar#updateDismissAllVisibility）：
 *   `mShowDimissButton && mClearableNotifications && mState != 1 && p1 && isIsNotifOnlyMode()`。
 *   本模块排除 `mShowDimissButton` / `mClearableNotifications`，仅用 `p1` + 状态 + 通知模式 + 展开比例。
 * - 分离式控制中心：`NPC.isIsNotifOnlyMode()` 区分「仅通知中心」与「QS 控制面板」，
 *   信息条只在仅通知模式显示。展开比例：基类 `getExpandedFraction()`，0 收起 → 1 全展开。
 *
 * ## 数值来源（照搬 ROM 锁屏 KeyguardIndicationController，反编译实证）
 * - 电流：`BatteryManager.getProperty(BATTERY_PROPERTY_CURRENT_NOW)`（µA，带符号），
 *   经 `BatteryHealth.normalizeCurrentToUa(uA, isCharging)` 归一（反射调 ROM 隐藏类，
 *   失败则 fallback 直接取值）；显示取绝对值 / 1000 = mA。
 * - 电压：`ACTION_BATTERY_CHANGED` sticky 的 `EXTRA_VOLTAGE`（mV）。
 * - 功率：`|电流µA| × 电压mV / 1e9`（W）——与 ROM `keyguard_indication_charging_details` 同款。
 * - 充满剩余时间：`BatteryManager.computeChargeTimeRemaining()`（API 26+，内部即
 *   IBatteryStats，与 ROM KeyguardIndicationController 949 行同源），毫秒；格式
 *   "XhYm until full"（对齐 ROM `keyguard_indication_charging_time` 的 until full 语义）。
 * - 格式：单行 `%.1fW %dmV %dmA · XhYm until full`——旧版两行格式因容器高度仅
 *   FAB bottomMargin 且 padding 按单行算，第二行被裁，真机只显示功率，故改单行。
 */
object QsChargingInfoHooks {

    private const val TAG = "Nevis.QsCharge"
    private const val PREFS = NevisConfig.PREFS_NAME
    /** FAB 显隐时机挂载类。 */
    private const val CLS_STATUS_BAR = "com.android.systemui.statusbar.phone.StatusBar"
    /** 通知面板控制器类（提供 isIsNotifOnlyMode / getExpandedFraction）。 */
    private const val CLS_NPC = "com.android.systemui.statusbar.phone.NotificationPanelViewController"

    /** 展开比例阈值：超过即视为「下拉通知中心已展开」。 */
    private const val MIN_FRACTION = 0.06f
    /**
     * ★ 下拉进度→文字不透明度★
     * 展开比例 frac 从 [MIN_FRACTION, ALPHA_FULL_FRACTION] 线性映射到 [0f, 1f]：
     * 刚开始下拉（frac≈MIN）文字几乎透明，下拉越深越不透明，到 ALPHA_FULL_FRACTION
     * 时完全不透明。位移/透明度全程无量纲比例，不依赖 dpi。
     */
    private const val ALPHA_FULL_FRACTION = 0.55f
    /** 不透明度变化阈值：帧间差异小于此值不重绘，避免静止/微动时无谓 invalidate。 */
    private const val ALPHA_EPSILON = 0.02f
    /** 数值刷新间隔。 */
    private const val REFRESH_MS = 1000L
    /** 配置读取 TTL（跨进程 RemotePreferences，避免下拉动画期间高频 Binder 掉帧）。 */
    private const val CONFIG_TTL_MS = 1000L
    /** 热重载安全：用字符串 tag 标记本模块插入的信息条。 */
    private const val VIEW_TAG = "nevis_qs_charging_info_bar"

    private val handler = Handler(Looper.getMainLooper())

    /**
     * 深色模式判定：优先读 SystemUI 自身 context 的 configuration（与通知中心实际主题同源），
     * 取不到时回退系统资源。true = 深色模式（深底白字）；false = 浅色模式（浅底深字反色）。
     */
    private fun isNightMode(context: Context? = null): Boolean {
        val uiMode = context?.resources?.configuration?.uiMode
            ?: android.content.res.Resources.getSystem().configuration.uiMode
        return (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    /** 浅色模式反色后的深色文字（Material 浅色 onSurface，保证浅底可读）。 */
    private fun textColorFor(darkBackground: Boolean): Int =
        if (darkBackground) Color.WHITE else Color.rgb(0x1C, 0x1B, 0x1F)

    /** 仅用于诊断的当前模块引用（日志探针用）。 */
    @Volatile private var moduleRef: YukiModule? = null

    /**
     * 应用深浅色，并在状态真正变化时输出一条诊断日志（受详细日志门控）：
     * `event=qs_charge_theme dark=... night=... sysNight=...`
     */
    private fun applyTheme(module: YukiModule?, view: ChargingInfoView) {
        val dark = isNightMode(view.context)
        val changed = view.setDarkBackground(dark)
        if (!changed && view.themeLogged) return
        view.themeLogged = true
        module?.let { m ->
            val cfgNight = view.context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK
            val sysNight = isNightMode(null)
            HookLog.i(m, TAG,
                "event=qs_charge_theme dark=$dark night=$cfgNight sysNight=$sysNight")
        }
    }

    /**
     * 自绘充电信息 View：更新文字只 `invalidate()`（重绘），**不触发 requestLayout**，
     * 从根源上避免 setText 的布局冒泡打断通知栈松手回落动画。宽高由外层
     * FrameLayout.LayoutParams 精确指定，本 View 不参与父容器的 measure 决策变化。
     */
    private class ChargingInfoView(context: Context) : View(context) {
        init {
            // 防 ROM 主题给裸 View 套默认深色背景，保证充电信息只有自绘文字
            setBackgroundColor(Color.TRANSPARENT)
        }
        @Suppress("DEPRECATION")
        private val scaledDensity = context.resources.displayMetrics.scaledDensity
        /** 通知中心背景是否为深色：深色用白字，浅色反色为深字。 */
        private var darkBackground = QsChargingInfoHooks.isNightMode(context)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = QsChargingInfoHooks.textColorFor(darkBackground)
            textSize = 10f * scaledDensity
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            // 彻底去掉文字阴影：旧值在白字下方渲染成黑色叠层，现只保留纯色文字。
        }
        private var infoText = ""
        /** 当前文字不透明度 [0,1]，由下拉进度逐帧驱动；默认 1（全不透明）。 */
        private var contentAlpha = 1f
        /** 首次主题日志是否已输出（日志探针去重，避免每帧刷屏）。 */
        internal var themeLogged = false

        /**
         * 按系统深浅色切换文字颜色：深色背景白字，浅色背景深字。
         * 返回是否发生了实际变化（供日志探针去重）。
         */
        fun setDarkBackground(dark: Boolean): Boolean {
            if (dark == darkBackground) return false
            darkBackground = dark
            paint.color = QsChargingInfoHooks.textColorFor(dark)
            paint.alpha = (255f * contentAlpha).toInt().coerceIn(0, 255)
            invalidate()
            return true
        }

        fun setInfoText(t: String) {
            if (t == infoText) return
            infoText = t
            invalidate() // 只重绘，绝不 requestLayout
        }

        /**
         * 设置不透明度 [0,1]：写进 paint.alpha，文字淡入淡出，观感自然。
         * 纯自绘层操作——只 invalidate，不改 View.alpha（避免触发硬件层/父布局副作用），
         * 与"不打断通知栈回落动画"的核心约束一致。帧间差异小于阈值则跳过重绘。
         */
        fun setContentAlpha(a: Float) {
            val na = a.coerceIn(0f, 1f)
            if (abs(na - contentAlpha) < ALPHA_EPSILON) return
            contentAlpha = na
            paint.alpha = (255 * na).toInt()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (infoText.isEmpty() || width <= 0 || height <= 0) return
            val fm = paint.fontMetrics
            // 基线使文本视觉中心落在容器高度中点（FontMetrics 推导，无绝对像素猜测）。
            val baseline = height / 2f - (fm.ascent + fm.descent) / 2f
            val cx = width / 2f
            val textWidth = paint.measureText(infoText)
            if (textWidth <= width.toFloat()) {
                canvas.drawText(infoText, cx, baseline, paint)
            } else {
                // 文本超宽：按实测宽度比例横向压缩，保证单行完整落在容器内（无量纲比例）。
                val sx = width.toFloat() / textWidth
                canvas.save()
                canvas.scale(sx, 1f, cx, baseline)
                canvas.drawText(infoText, cx, baseline, paint)
                canvas.restore()
            }
        }
    }

    /**
     * 反射句柄：全部挂在 FAB 链路上。
     * - fFab：StatusBar.mDismissAllButton（FAB 真身，作为挂载锚点）。
     * - fNpc：StatusBar.mNotificationPanelViewController（通知面板控制器）。
     * - mFrac：getExpandedFraction（展开比例）。
     * - mNotifOnly：isIsNotifOnlyMode（仅通知模式判定）。
     */
    @Volatile private var fFab: Field? = null
    @Volatile private var fNpc: Field? = null
    @Volatile private var mFrac: Method? = null
    @Volatile private var mNotifOnly: Method? = null

    /** ROM `BatteryHealth.normalizeCurrentToUa(long, boolean)` 反射句柄。 */
    @Volatile private var normalizeCurrent: Method? = null

    @Volatile private var charging = false
    @Volatile private var screenOn = true
    @Volatile private var cachedMaster = true
    @Volatile private var cachedEnabled = false
    @Volatile private var lastSync = 0L
    @Volatile private var receiverRegistered = false

    private var infoRef: WeakReference<ChargingInfoView>? = null
    @Volatile private var refreshing = false
    /** 上次写入的文字：内容未变则不重绘，避免无谓 invalidate。 */
    @Volatile private var lastInfoText: String? = null

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!refreshing) return
            val view = infoRef?.get()
            if (view == null) {
                refreshing = false
                return
            }
            // 面板运动期间同样刷新（用户要求数值实时）。updateText 内做文字去重，
            // 内容未变不 invalidate；自绘 View 只重绘不触发布局，不会打断回落动画。
            // 每秒顺带校准深浅色（展开态切换系统深浅色也能及时反色，变化才 invalidate）。
            applyTheme(moduleRef, view)
            updateText(view)
            // 低频校准充电态（替代原先每帧 registerReceiver(null, ...) 的 Binder 调用）
            runCatching {
                val sticky = view.context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (sticky != null) charging = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        moduleRef = module
        // 解析 BatteryHealth.normalizeCurrentToUa 反射句柄（ROM 私有类，失败则 fallback）。
        runCatching {
            val bh = cl.loadClass("com.android.internal.util.crdroid.BatteryHealth")
            normalizeCurrent = bh.getMethod(
                "normalizeCurrentToUa", Long::class.javaPrimitiveType, Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }
        }

        val sb = runCatching { cl.loadClass(CLS_STATUS_BAR) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_charge_install result=fail reason=statusbar_not_found")
            return
        }
        // ★ 挂载点改到 FAB 链路 ★：mDismissAllButton 是 FAB 真身；mNotificationPanelViewController
        // 提供 isIsNotifOnlyMode / getExpandedFraction（ROM 语义，替代被排除的系统设置开关）。
        fFab = findFieldDeep(sb, "mDismissAllButton")?.also { it.isAccessible = true }
        fNpc = findFieldDeep(sb, "mNotificationPanelViewController")?.also { it.isAccessible = true }

        val npcCls = runCatching { cl.loadClass(CLS_NPC) }.getOrNull()
        mFrac = npcCls?.let { findMethodDeep(it, "getExpandedFraction") }
        // 分离式控制中心：isIsNotifOnlyMode() 无参、返回 boolean，取不到则退化为「始终视为通知模式」。
        mNotifOnly = npcCls?.let { findMethodDeep(it, "isIsNotifOnlyMode") }
        if (fFab == null || fNpc == null || mFrac == null) {
            HookLog.w(module, TAG, "event=qs_charge_install result=fail reason=no_anchor " +
                "fab=${fFab != null} npc=${fNpc != null} frac=${mFrac != null}")
            return
        }

        // ★ 显示时机改到 FAB 显隐方法 ★：StatusBar#updateDismissAllVisibility(boolean)。
        // 这是 FAB 的权威时机信号——通知中心展开/收起、状态切换、设置变化全部汇入此处，
        // 与 FAB 同步。我们不读取它内部算出的 FAB 可见性（那受 mShowDimissButton 设置开关
        // 与 mClearableNotifications 影响），而是复用这个时机信号自己按 ROM 语义判断显隐。
        val mUpdate = findMethodDeep(sb, "updateDismissAllVisibility", java.lang.Boolean.TYPE)
        if (mUpdate == null) {
            HookLog.w(module, TAG, "event=qs_charge_install result=fail reason=no_updateDismissAllVisibility")
            return
        }
        runCatching { module.deoptimize(mUpdate) }
        runCatching {
            module.hook(mUpdate)
                .setId("qs_charging_info_frame")
                .setPriority(0x31)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    val self = chain.thisObject
                    // p1：ROM 传入的"参与透明度更新"标志，常规展开路径为 true；
                    // 取不到时按 true 兼容，真正门槛交给展开比例判定。
                    val p1 = (chain.args.getOrNull(0) as? Boolean) ?: true
                    if (self != null) {
                        // 统一合帧：updateDismissAllVisibility 在面板展开期间由
                        // updateNotificationTranslucency 逐帧触发，与其余 QS 面板 hook
                        // 共用一帧回调，避免同帧重复反射 / 配置读取。
                        QsFrameCoalescer.post("qs_charging_info_frame") {
                            runCatching { onFrame(module, self, p1) }
                                .onFailure { HookLog.w(module, TAG, "event=qs_charge_frame result=fail err=$it") }
                        }
                    }
                    null
                }
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_charge_hook result=fail err=${it.javaClass.simpleName}")
        }

        // 不再在 install 时用 ActivityThread.currentApplication 取 Context（此时常为 null，
        // 日志实证 qs_charge_receiver result=fail reason=no_context，导致接收器从未注册、
        // charging 恒 false、信息条永不显示）。改为在 onFrame 里用 FAB / NPC 的 context 延迟注册。
        HookLog.i(module, TAG, "event=qs_charge_install result=ok")
    }

    /** FAB 显隐时机回调：据 p1 + 分离式模式 + 展开比例决定信息条显隐，并刷新数值。 */
    private fun onFrame(module: YukiModule, statusBar: Any, p1: Boolean) {
        val npc = runCatching { fNpc?.get(statusBar) }.getOrNull()
        val fab = runCatching { fFab?.get(statusBar) as? View }.getOrNull()

        // ★ 用 FAB / NPC 的 context 注册广播（install 阶段拿不到 Application，这里一定拿得到）。
        ensureReceiver(module, fab, npc)
        syncConfig(module)

        val frac = runCatching { (mFrac?.invoke(npc) as? Float) ?: 0f }.getOrDefault(0f)

        // 分离式控制中心：FAB 只在「仅通知中心」模式出现，信息条同步；取不到该状态则放行（兼容）。
        val notifOnly = runCatching {
            val mo = mNotifOnly
            if (mo == null || npc == null) true
            else (mo.invoke(npc) as? Boolean) ?: true
        }.getOrDefault(true)

        // ★ 不读取 mShowDimissButton / mClearableNotifications ★：设置关掉 FAB、或无可清除
        // 通知时，ROM 仍会逐帧调用本方法（来自 translucency），我们照常按"通知中心出来"显示。
        val show = cachedMaster && cachedEnabled && charging && screenOn &&
            p1 && notifOnly && frac >= MIN_FRACTION
        if (!show || fab == null) {
            hide()
            return
        }
        val view = ensureView(module, fab) ?: return
        // 通知中心深浅色反色：浅色背景用深字，深色背景用白字。
        applyTheme(module, view)
        // 显示/隐藏只改 paint.alpha + invalidate，绝不写 visibility / layoutParams：
        // 后者会触发 NotificationsQuickSettingsContainer 的 requestLayout，重置通知中心动画。
        // 仅在首次挂载时写一次文字（此刻面板已静止在展开态）；稳态刷新交给 refreshRunnable。
        if (lastInfoText == null) updateText(view)
        // ★ 不透明度跟随下拉程度★：frac 从 [MIN_FRACTION, ALPHA_FULL_FRACTION] 线性映射到
        // [0,1]。本 onFrame 由 updateNotificationTranslucency 逐帧触发，frac 为当帧最新值，
        // 故文字随下拉平滑淡入。setContentAlpha 内做阈值去重，静止时零重绘。
        val alpha = ((frac - MIN_FRACTION) / (ALPHA_FULL_FRACTION - MIN_FRACTION))
            .coerceIn(0f, 1f)
        view.setContentAlpha(alpha)
        if (!refreshing) {
            refreshing = true
            handler.postDelayed(refreshRunnable, REFRESH_MS)
        }
    }

    /**
     * 找到或创建信息条，锚定到 FAB「清除所有通知」正下方：
     * 容器左右居中、顶部紧贴 FAB 底边、高度取 FAB 的 bottomMargin（其下方可用条带）。
     * 挂载锚点用 FAB 引用本身（而非 qs_frame），避开通知中心 QS 父容器重建影响；
     * FAB 不可见时仍占位，信息条位置稳定不跳动。
     */
    private fun ensureView(module: YukiModule, fab: View): ChargingInfoView? {
        val parent = fab.parent as? ViewGroup ?: return null
        val existing = infoRef?.get()
        if (existing != null && existing.parent === parent) {
            // 锚定只在 view 首次创建时做一次；旋屏/配置变化时父容器会变，走下方重建分支重新锚定。
            return existing
        }

        // 热重载安全：清掉本模块此前的残留信息条，保证全局唯一。
        for (i in parent.childCount - 1 downTo 0) {
            val ch = parent.getChildAt(i)
            if (ch.tag == VIEW_TAG) runCatching { parent.removeView(ch) }
        }

        val ctx = fab.context
        val view = ChargingInfoView(ctx).apply {
            tag = VIEW_TAG
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        // 通知栈正在动画/布局时 addView 会触发父容器 requestLayout，重置通知中心动画；
        // 跳过本帧，等面板静止后再一次性挂载。
        if (parent.isLayoutRequested || parent.isInLayout) return null
        val density = view.context.resources.displayMetrics.density
        // 默认贴底居中，D 取 ROM dismiss_all_button_margin_bottom（反编译 = 35dp）；
        // 直接用 FAB 引用的 layoutParams.bottomMargin，不再 findViewById。
        var bottomGapPx = (35f * density).toInt()
        val flp = fab.layoutParams as? FrameLayout.LayoutParams
        if (flp != null && flp.bottomMargin > 0) bottomGapPx = flp.bottomMargin
        // 容器高度 = FAB 距底距离；bottomMargin=0 → 顶部贴 FAB 底边。
        // 一次性把最终 LayoutParams 交给 addView，避免二次写 view.layoutParams 触发布局。
        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            bottomGapPx.coerceIn((24f * density).toInt(), (72f * density).toInt()),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply { bottomMargin = 0 }
        runCatching { parent.addView(view, lp) }.onFailure {
            HookLog.w(module, TAG, "event=qs_charge_view result=fail err=$it")
            return null
        }
        infoRef = WeakReference(view)
        HookLog.i(module, TAG, "event=qs_charge_view result=attached anchored=fab")
        return view
    }

    /** 写入数值文本（单行英文缩写格式）。内容未变则不重绘，避免无谓 invalidate。 */
    private fun updateText(view: ChargingInfoView) {
        val text = runCatching { readBatteryInfo(view.context) }.getOrNull().orEmpty()
        if (text.isEmpty() || text == lastInfoText) return
        lastInfoText = text
        view.setInfoText(text)
    }

    /** 隐藏信息条并停止数值刷新：只降 paint.alpha，绝不改 visibility（避免 requestLayout 打断通知动画）。 */
    private fun hide() {
        infoRef?.get()?.setContentAlpha(0f)
        lastInfoText = null
        if (refreshing) {
            refreshing = false
            handler.removeCallbacks(refreshRunnable)
        }
    }

    /**
     * ★ 用 FAB（View）/ NPC 的 context 注册广播 ★。
     * 旧版在 install 时用 ActivityThread.currentApplication 取 Context，hook 时机过早常为 null
     * （日志实证 reason=no_context），接收器从未注册 → charging 恒 false → 信息条永不显示。
     * 这里在 FAB 显隐回调（面板已展开、View 已就绪）里拿到 context，可靠；并立即读
     * BATTERY_CHANGED sticky 初始化 charging，这样即使错过 POWER_CONNECTED 广播也能立刻显示。
     */
    private fun ensureReceiver(module: YukiModule, fab: View?, npc: Any?) {
        // 优先用 FAB 的 context（FAB 是 View，一定拿得到）；退而求其次从 NPC 取。
        val ctx = fab?.context
            ?: runCatching {
                val f = findFieldDeep(npc!!.javaClass, "mContext")
                f?.isAccessible = true
                f?.get(npc) as? Context
            }.getOrNull()
            ?: runCatching {
                val f = findFieldDeep(npc!!.javaClass, "mView")
                f?.isAccessible = true
                (f?.get(npc) as? View)?.context
            }.getOrNull()
            ?: runCatching { (npc as? View)?.context }.getOrNull()
        if (ctx == null) {
            // 仍取不到时不再刷屏，仅低频提示一次，等待下一帧 View 就绪。
            if (!receiverRegistered) {
                HookLog.w(module, TAG, "event=qs_charge_receiver result=wait_context")
            }
            return
        }
        if (!receiverRegistered) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    when (intent?.action) {
                        Intent.ACTION_POWER_CONNECTED -> charging = true
                        Intent.ACTION_POWER_DISCONNECTED -> {
                            charging = false
                            hide()
                        }
                        Intent.ACTION_SCREEN_OFF -> {
                            screenOn = false
                            hide()
                        }
                        Intent.ACTION_SCREEN_ON -> screenOn = true
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            runCatching { ctx.registerReceiver(receiver, filter) }.onFailure {
                HookLog.w(module, TAG, "event=qs_charge_receiver result=fail err=${it.javaClass.simpleName}")
                return@onFailure
            }
            receiverRegistered = true
            // 仅首次注册时读 sticky 校准 charging；此后由 refreshRunnable 每秒低频校准，
            // 不再在逐帧路径上做 Binder 调用（下拉动画期间每帧 Binder 会造成掉帧/硬切）。
            runCatching {
                val sticky = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (sticky != null) {
                    charging = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                }
            }
            HookLog.i(module, TAG, "event=qs_charge_receiver result=ok")
        }
    }

    /**
     * 读取功率/电压/电流/充满剩余时间，单行英文缩写显示。
     * 格式：`%.1fW %dmV %dmA · XhYm until full`（全部塞进一行，节约空间）。
     * 充满时间语义对齐 ROM `keyguard_indication_charging_time` = "%1$s until full"
     * —— 用 "until full" 而非 "to full"。
     */
    private fun readBatteryInfo(context: Context): String? {
        val bm = context.getSystemService(BatteryManager::class.java) ?: return null
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null
        val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        if (!plugged && status != BatteryManager.BATTERY_STATUS_CHARGING) return null

        val voltageMv = sticky.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        if (voltageMv <= 0) return null

        val rawCurrent = readCurrentUA(bm)
        val currentUa = normalizeCurrent(rawCurrent, true)
        val currentMa = abs(currentUa) / 1000L
        val watts = abs(currentUa).toFloat() * voltageMv.toFloat() / 1_000_000_000f

        // 单行的前三段：功率 / 电压 / 电流。
        val head = String.format(Locale.US, "%.1fW %dmV %dmA", watts, voltageMv, currentMa)
        // 第四段：充满剩余时间。仅当有有效正值时才追加，避免显示 "0m until full"。
        val time = formatChargeTimeRemaining(bm)
        return if (time.isNullOrEmpty()) head else "$head · $time"
    }

    /**
     * 充满剩余时间（英文缩写），对齐 ROM 语义 "%1$s until full"。
     *
     * 数据源与 ROM 完全一致：`BatteryManager.computeChargeTimeRemaining()`（API 26+，
     * 内部即 IBatteryStats.computeChargeTimeRemaining()，与 KeyguardIndicationController
     * 反编译 949 行同源）。返回毫秒，-1 表示系统暂无法估算。
     *
     * 格式化为紧凑英文缩写：
     *  - ≥60 分钟 → "XhYm until full"（整小时省略 m，如 "2h until full"）；
     *  - <60 分钟 → "Xm until full"；
     *  - 无有效值 → null（不追加该段）。
     * 绝不显示超过 24h 的异常估值（系统偶发返回极大值）。
     */
    private fun formatChargeTimeRemaining(bm: BatteryManager): String? {
        val remainingMs = runCatching {
            BatteryManager::class.java
                .getMethod("computeChargeTimeRemaining")
                .invoke(bm) as? Long
        }.getOrDefault(-1L) ?: -1L
        if (remainingMs <= 0 || remainingMs > 24L * 60 * 60 * 1000) return null
        val totalMin = (remainingMs / 60_000L).toInt().coerceAtLeast(1)
        val hours = totalMin / 60
        val mins = totalMin % 60
        val dur = if (hours > 0) {
            if (mins > 0) "${hours}h${mins}m" else "${hours}h"
        } else {
            "${mins}m"
        }
        return "$dur until full"
    }

    /** 反射读 BATTERY_PROPERTY_CURRENT_NOW（µA）：优先 getLongProperty，调整 getProperty。 */
    private fun readCurrentUA(bm: BatteryManager): Long {
        runCatching {
            BatteryManager::class.java
                .getMethod("getLongProperty", Int::class.javaPrimitiveType)
                .invoke(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) as? Long
        }.getOrNull()?.let { return it }
        runCatching {
            BatteryManager::class.java
                .getMethod("getProperty", Int::class.javaPrimitiveType)
                .invoke(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) as? Int
        }.getOrNull()?.let { return it.toLong() }
        return 0L
    }

    private fun normalizeCurrent(raw: Long, isCharging: Boolean): Long {
        val m = normalizeCurrent ?: return raw
        return runCatching { m.invoke(null, raw, isCharging) as Long }.getOrDefault(raw)
    }

    private fun syncConfig(module: YukiModule) {
        val now = SystemClock.uptimeMillis()
        if (lastSync != 0L && now - lastSync < CONFIG_TTL_MS) return
        lastSync = now

        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull() ?: return
        cachedMaster = runCatching {
            prefs.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true)
        }.getOrDefault(cachedMaster)
        cachedEnabled = runCatching {
            prefs.getBoolean(NevisConfig.KEY_STATUSBAR_CHARGING_INFO, false)
        }.getOrDefault(cachedEnabled)

        if ((!cachedMaster || !cachedEnabled) && refreshing) hide()
    }

    // ---- 反射工具：沿类继承链按名字/参数查找（含 private）----
    private fun findFieldDeep(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching { c.getDeclaredField(name) }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }

    private fun findMethodDeep(cls: Class<*>, name: String, vararg params: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching { c.getDeclaredMethod(name, *params) }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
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
 *   功率 `%.1fW` / 电压 `dmV` / 电流 `dmA`（与 ROM 锁屏写法同款）。
 * - 收起面板、断开电源、息屏、关闭开关 → 信息条隐藏；充电中每秒刷新一次数值。
 *
 * ## 落点（反编译 A11 OnyxUI SystemUI + 工程内 MonetQSHooks 实证）
 * - **逐帧唯一漏斗**：`PanelViewController.setExpandedHeightInternal(F)`。
 *   拖拽（TouchHandler）与惯性收起动画（ValueAnimator 回调）都直调它，hook 一处即覆盖
 *   下拉展开 + 惯性收起全部逐帧路径；`setExpandedHeight` 收起动画根本不经过。
 * - **容器**：NPC 的 `mQsFrame` 父容器 = `NotificationsQuickSettingsContainer`
 *   （`@id/notification_container_parent`），也就是 FAB「清除所有通知」所在容器。
 *   信息条以 `Gravity.BOTTOM|CENTER_HORIZONTAL` 插到 FAB 正下方，容器顶部贴 FAB 底部，
 *   高度取 FAB 的 bottomMargin（其下方可用条带），文字在容器内按上下边距垂直居中。
 * - **FAB 真身（反编译）**：`@id/clear_notifications` ImageButton = `StatusBar.mDismissAllButton`，
 *   55×55dp、bottomMargin 35dp、`layout_gravity=bottom|center`；由
 *   `StatusBar.updateDismissAllVisibility(Z)` 控制显隐。
 * - **分离式控制中心（反编译）**：`NPC.isIsNotifOnlyMode()` / `mIsNotifOnlyMode` 区分
 *   「仅通知中心」与「QS 控制面板」，FAB 只在仅通知模式出现，信息条同步只在该模式显示。
 * - **展开比例**：基类 `getExpandedFraction()`，0 收起 → 1 全展开。
 *
 * ## 数值来源（照搬 ROM 锁屏 KeyguardIndicationController，反编译实证）
 * - 电流：`BatteryManager.getProperty(BATTERY_PROPERTY_CURRENT_NOW)`（µA，带符号），
 *   经 `BatteryHealth.normalizeCurrentToUa(uA, isCharging)` 归一（反射调 ROM 隐藏类，
 *   失败则 fallback 直接取值）；显示取绝对值 / 1000 = mA。
 * - 电压：`ACTION_BATTERY_CHANGED` sticky 的 `EXTRA_VOLTAGE`（mV）。
 * - 功率：`|电流µA| × 电压mV / 1e9`（W）——与 ROM `keyguard_indication_charging_details` 同款。
 * - 格式：`%.1fW\n%dmV · %dmA` —— 与 ROM `..._no_temp` 字符串逐字一致（两行）。
 */
object QsChargingInfoHooks {

    private const val TAG = "Nevis.QsCharge"
    private const val PREFS = NevisConfig.PREFS_NAME
    private const val CLS_NPC = "com.android.systemui.statusbar.phone.NotificationPanelViewController"
    private const val CLS_PVC = "com.android.systemui.statusbar.phone.PanelViewController"
    /** FAB「清除所有通知」资源名（通知面板底部正中间，反编译实证）。 */
    private const val ID_DISMISS_ALL = "clear_notifications"
    /** SystemUI 包名，用于 getIdentifier 查 FAB id。 */
    private const val SYSUI_PKG = "com.android.systemui"

    /** 展开比例阈值：超过即视为「下拉通知中心已展开」。 */
    private const val MIN_FRACTION = 0.06f
    /** 数值刷新间隔。 */
    private const val REFRESH_MS = 1000L
    /** 配置读取 TTL。 */
    private const val CONFIG_TTL_MS = 200L
    /** 热重载安全：用字符串 tag 标记本模块插入的信息条。 */
    private const val VIEW_TAG = "nevis_qs_charging_info_bar"

    private val handler = Handler(Looper.getMainLooper())

    /** 反射句柄：mQsFrame（容器锚点）、getExpandedFraction（展开比例）、isIsNotifOnlyMode（分离式判定）。 */
    @Volatile private var fQsFrame: Field? = null
    @Volatile private var mFrac: Method? = null
    @Volatile private var mNotifOnly: Method? = null
    /** FAB（@id/clear_notifications）id，install 时解析一次。 */
    @Volatile private var dismissAllId = 0

    /** ROM `BatteryHealth.normalizeCurrentToUa(long, boolean)` 反射句柄。 */
    @Volatile private var normalizeCurrent: Method? = null

    @Volatile private var charging = false
    @Volatile private var screenOn = true
    @Volatile private var cachedMaster = true
    @Volatile private var cachedEnabled = false
    @Volatile private var lastSync = 0L
    @Volatile private var receiverRegistered = false

    private var infoRef: WeakReference<TextView>? = null
    @Volatile private var refreshing = false

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!refreshing) return
            val tv = infoRef?.get()
            if (tv == null) {
                refreshing = false
                return
            }
            updateText(tv)
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    fun install(module: XposedModule, cl: ClassLoader) {
        // 解析 BatteryHealth.normalizeCurrentToUa 反射句柄（ROM 私有类，失败则 fallback）。
        runCatching {
            val bh = cl.loadClass("com.android.internal.util.crdroid.BatteryHealth")
            normalizeCurrent = bh.getMethod(
                "normalizeCurrentToUa", Long::class.javaPrimitiveType, Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }
        }

        val npc = runCatching { cl.loadClass(CLS_NPC) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_charge_install result=fail reason=npc_not_found")
            return
        }
        fQsFrame = findFieldDeep(npc, "mQsFrame")?.also { it.isAccessible = true }
        mFrac = findMethodDeep(npc, "getExpandedFraction")
        // 分离式控制中心：isIsNotifOnlyMode() 无参、返回 boolean，取不到则退化为「始终视为通知模式」。
        mNotifOnly = findMethodDeep(npc, "isIsNotifOnlyMode")
        if (fQsFrame == null || mFrac == null) {
            HookLog.w(module, TAG, "event=qs_charge_install result=fail reason=no_anchor " +
                "qsFrame=${fQsFrame != null} frac=${mFrac != null}")
            return
        }
        // FAB 资源 id 在 applyAnchorParams 里用 SystemUI context 的 resources 懒解析
        // （Resources.getSystem() 只含 framework 资源，拿不到 SystemUI 私有 id）。

        // hook PanelViewController 基类的逐帧漏斗；NPC 继承它，thisObject 即 NPC 实例。
        val pvc = runCatching { cl.loadClass(CLS_PVC) }.getOrNull()
        val mSetH = pvc?.let { findMethodDeep(it, "setExpandedHeightInternal", java.lang.Float.TYPE) }
        if (mSetH == null) {
            HookLog.w(module, TAG, "event=qs_charge_install result=fail reason=no_setExpandedHeightInternal")
            return
        }
        runCatching { module.deoptimize(mSetH) }
        runCatching {
            module.hook(mSetH)
                .setId("qs_charging_info_frame")
                // 低于 MonetQSHooks(0x32) 的优先级：先让遮罩完成绘制，再叠加信息条。
                .setPriority(0x31)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    val self = chain.thisObject
                    if (self != null && self.javaClass.name == CLS_NPC) {
                        runCatching { onFrame(module, self) }
                            .onFailure { HookLog.w(module, TAG, "event=qs_charge_frame result=fail err=$it") }
                    }
                    null
                }
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_charge_hook result=fail err=${it.javaClass.simpleName}")
        }

        registerReceiver(module, cl)
        HookLog.i(module, TAG, "event=qs_charge_install result=ok")
    }

    /** 逐帧回调：据展开比例 + 分离式模式决定信息条显示/隐藏，并刷新数值。 */
    private fun onFrame(module: XposedModule, npc: Any) {
        syncConfig(module)
        val frac = runCatching { (mFrac?.invoke(npc) as? Float) ?: 0f }.getOrDefault(0f)
        // 分离式控制中心：FAB 只在「仅通知中心」模式出现，信息条同步；取不到该状态则放行（兼容）。
        val notifOnly = runCatching {
            (mNotifOnly?.invoke(npc) as? Boolean) ?: true
        }.getOrDefault(true)
        val show = cachedMaster && cachedEnabled && charging && screenOn &&
            frac >= MIN_FRACTION && notifOnly
        if (!show) {
            hide()
            return
        }
        val tv = ensureView(module, npc) ?: return
        if (tv.visibility != View.VISIBLE) tv.visibility = View.VISIBLE
        updateText(tv)
        if (!refreshing) {
            refreshing = true
            handler.postDelayed(refreshRunnable, REFRESH_MS)
        }
    }

    /**
     * 找到或创建信息条，锚定到 FAB「清除所有通知」正下方：
     * 容器左右居中、顶部紧贴 FAB 底边、高度取 FAB 的 bottomMargin（其下方可用条带），
     * 容器内文字按上下边距动态垂直居中。FAB 取不到时退化为贴底居中（不拦截触摸）。
     */
    private fun ensureView(module: XposedModule, npc: Any): TextView? {
        val qsFrame = runCatching { fQsFrame?.get(npc) }.getOrNull() as? View ?: return null
        val parent = qsFrame.parent as? ViewGroup ?: return null
        val existing = infoRef?.get()
        if (existing != null && existing.parent === parent) {
            // FAB 位置可能随屏幕/旋屏变化，每次确保布局参数仍正确。
            applyAnchorParams(existing, parent)
            return existing
        }

        // 热重载安全：清掉本模块此前的残留信息条，保证全局唯一。
        for (i in parent.childCount - 1 downTo 0) {
            val ch = parent.getChildAt(i)
            if (ch is TextView && ch.tag == VIEW_TAG) runCatching { parent.removeView(ch) }
        }

        val ctx = qsFrame.context
        val tv = TextView(ctx).apply {
            tag = VIEW_TAG
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            textSize = 11f
            setShadowLayer(3f, 0f, 1f, Color.argb(200, 0, 0, 0))
            includeFontPadding = false
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        )
        runCatching { parent.addView(tv, lp) }.onFailure {
            HookLog.w(module, TAG, "event=qs_charge_view result=fail err=$it")
            return null
        }
        infoRef = WeakReference(tv)
        applyAnchorParams(tv, parent)
        HookLog.i(module, TAG, "event=qs_charge_view result=attached anchored=fab")
        return tv
    }

    /**
     * 计算 FAB 底边到父容器底部的距离 D（dp）：FAB 的 bottomMargin。
     * 信息条容器放 FAB 正下方 → bottomMargin = 0、容器高度 = D，顶部正好贴 FAB 底边。
     * 文字上下边距 = (D - 行高)/2，随 D 动态居中；FAB 不可见（无 cleared 通知）时仍占位，
     * 信息条位置保持稳定不跳动。
     */
    private fun applyAnchorParams(tv: TextView, parent: ViewGroup) {
        val ctx = tv.context
        val density = ctx.resources.displayMetrics.density
        val lp = tv.layoutParams as? FrameLayout.LayoutParams ?: return

        // 默认：贴底居中，D 取 ROM dismiss_all_button_margin_bottom（反编译 = 35dp）。
        var bottomGapPx = (35f * density).toInt()
        // 用 SystemUI context 的 resources 解析 FAB id（Resources.getSystem 拿不到 SystemUI 私有 id）。
        if (dismissAllId == 0) {
            dismissAllId = runCatching {
                ctx.resources.getIdentifier(ID_DISMISS_ALL, "id", SYSUI_PKG)
            }.getOrDefault(0)
        }
        val fab = if (dismissAllId != 0) {
            runCatching { parent.findViewById<View>(dismissAllId) }.getOrNull()
        } else null
        if (fab != null) {
            val flp = fab.layoutParams as? FrameLayout.LayoutParams
            if (flp != null && flp.bottomMargin > 0) bottomGapPx = flp.bottomMargin
        }
        // 容器高度 = FAB 距底距离；信息条 bottomMargin=0 → 顶部贴 FAB 底边。
        lp.height = bottomGapPx.coerceIn((24f * density).toInt(), (72f * density).toInt())
        lp.width = FrameLayout.LayoutParams.MATCH_PARENT
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.bottomMargin = 0
        runCatching { tv.layoutParams = lp }

        // 容器内文字按上下边距动态居中：行高约 textSize*1.25，剩余空间上下均分。
        val lineH = (11f * 1.3f * density).toInt()
        val vPad = ((lp.height - lineH) / 2).coerceAtLeast(0)
        tv.setPadding(tv.paddingLeft, vPad, tv.paddingRight, vPad)
    }

    /** 写入数值文本（ROM 锁屏两行格式）。 */
    private fun updateText(tv: TextView) {
        val text = runCatching { readBatteryInfo(tv.context) }.getOrNull().orEmpty()
        if (text.isNotEmpty()) tv.text = text
    }

    /** 隐藏信息条并停止数值刷新。 */
    private fun hide() {
        infoRef?.get()?.let { tv ->
            if (tv.visibility != View.GONE) tv.visibility = View.GONE
        }
        if (refreshing) {
            refreshing = false
            handler.removeCallbacks(refreshRunnable)
        }
    }

    private fun registerReceiver(module: XposedModule, cl: ClassLoader) {
        if (receiverRegistered) return
        val ctx = runCatching {
            val at = cl.loadClass("android.app.ActivityThread")
            at.getMethod("currentApplication").invoke(null) as? Context
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_charge_receiver result=fail reason=no_context")
            return
        }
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
        }
        receiverRegistered = true
        runCatching {
            val sticky = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            charging = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
    }

    /** 读取电压/电流/功率（照搬 ROM 锁屏算法与格式）。 */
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

        // 与 ROM keyguard_indication_charging_details_no_temp 同款：功率一行、电压·电流一行。
        return String.format(Locale.US, "%.1fW\n%dmV · %dmA", watts, voltageMv, currentMa)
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

    private fun syncConfig(module: XposedModule) {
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

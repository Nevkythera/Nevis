package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.pixelclock

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Pixel 风格时钟注入（类原生 OnyxUI / AOSP ClockPlugin 体系）。
 *
 * ## 为什么单 View 形变
 * Android 11 的 KeyguardClockSwitch 有大小两个容器：
 *  - getView()        → mSmallClockFrame（wrap_content 小条）
 *  - getBigClockView()→ mBigClockContainer（全屏 fill_parent）
 * 且 setHasVisibleNotifications 会把大钟容器淡出（alpha→darkAmount），本质是「显隐切换」，
 * 并非位移。用户要求的是 COE 式「田字格大钟 → 左上单行小钟」的**形变位移**，
 * Android 11 没有这套原生机制，故完全由 [PixelClockView] 单 View 自己实现：
 *  - [PixelClockView] 挂全屏容器（getBigClockView），有足够尺寸画田字格；
 *  - hook updateBigClockAlpha 在开关开启时吞掉系统淡出，让形变 View 始终可见；
 *  - setHasVisibleNotifications 只作为「触发信号」，驱动形变动画，不参与显隐。
 *
 * ## hook 落点
 * 1. 主落点 KeyguardClockSwitch#setClockPlugin：把参数换成我们的动态代理。
 * 2. 备落点 ClockManager$AvailableClocks#getClockPlugin：插件被问询时也返回代理。
 * 3. updateBigClockAlpha：吞掉系统淡出（开关开启时），保证形变 View 常驻可见。
 * 4. setHasVisibleNotifications：驱动形变（田字格 ↔ 左上小钟）。
 *
 * 只有开关（[NevisConfig.KEY_PIXEL_CLOCK] + 总开关）打开时才替换，否则一律放行系统原时钟。
 * 两版视觉风格由 [NevisConfig.KEY_PIXEL_CLOCK_STYLE] 决定（见 [PixelClockView.Style]）。
 */
object PixelClockHooks {

    private const val TAG = "Nevis.PixelClock"

    /** 系统默认钟命中区相对自身矩形宽/高的容错比例（无量纲，覆盖数字周围留白）。 */
    private const val NATIVE_CLOCK_HIT_PAD_RATIO = 0.2f

    private const val CLS_AVAILABLE_CLOCKS = "com.android.keyguard.clock.ClockManager\$AvailableClocks"
    private const val CLS_CLOCK_PLUGIN = "com.android.systemui.plugins.ClockPlugin"
    private const val CLS_CLOCK_SWITCH = "com.android.keyguard.KeyguardClockSwitch"
    private const val METHOD_SET_CLOCK_PLUGIN = "setClockPlugin"
    /** 通知可见性变化：COE 据此在 LARGE（田字格）/ COMPACT（左上单行）场景间形变。 */
    private const val METHOD_SET_HAS_NOTIFICATIONS = "setHasVisibleNotifications"
    /** 系统淡出大钟容器的方法；开关开启时吞掉，改为由形变 View 自己控制。 */
    private const val METHOD_UPDATE_BIG_CLOCK_ALPHA = "updateBigClockAlpha"
    /** 状态切换权威回调：onStateChanged→access$100→本方法。状态一变即校正容器显隐，杜绝透出。 */
    private const val METHOD_UPDATE_BIG_CLOCK_VISIBILITY = "updateBigClockVisibility"

    /** ROM 日期控件（showSlice 把实际日期文字 setText 到 mTitle）。 */
    private const val CLS_SLICE_VIEW = "com.android.keyguard.KeyguardSliceView"
    private const val METHOD_SHOW_SLICE = "showSlice"
    /** ROM 日期文字权威来源：返回格式化好的日期字符串（跨天/语言变化都会重算）。 */
    private const val CLS_SLICE_PROVIDER = "com.android.systemui.keyguard.KeyguardSliceProvider"
    private const val METHOD_FORMATTED_DATE = "getFormattedDateLocked"
    /** 通知位置重算入口：形变每帧反射调用，让通知栈 padding 跟随容器占位收缩/恢复。 */
    private const val CLS_PANEL_CONTROLLER =
        "com.android.systemui.statusbar.phone.NotificationPanelViewController"
    private const val METHOD_POSITION_CLOCK = "positionClockAndNotifications"
    /**
     * 通知栈 padding 最终落点：AOSP 11 的通知起点由此方法的值决定（算法里 stackScrollerPadding
     * 经此写入 AmbientState）。在此拦截并用形变进度相对压缩，绕开 KeyguardClockPositionAlgorithm
     * 内部 estimateKeyguardStackPadding 覆盖分支——这是"只调 preferredY 占位无效"的根因。
     */
    private const val CLS_STACK_SCROLLER =
        "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout"
    private const val METHOD_SET_INTRINSIC_PADDING = "setIntrinsicPadding"
    /**
     * ★ 真正的通知起点落点（本轮 smali 定位）★：
     * 锁屏 KEYGUARD 态 NotificationStackScrollLayout.getTopPadding() 返回 mTopPadding
     * （而非 mIntrinsicPadding，见 smali 4695）。mTopPadding ← setTopPadding(int) ←
     * updateTopPadding(float,boolean)，其值来自 calculateQsTopPadding() →
     * getKeyguardNotificationStaticPadding() → mClockPositionResult.stackScrollerPaddingExpanded。
     * 这条链路与 setIntrinsicPadding（线A，stackScrollerPadding）彼此独立，
     * 这正是"只压 intrinsicPadding 日志显示 488→253、视觉却纹丝不动"的根因。
     */
    private const val METHOD_UPDATE_TOP_PADDING = "updateTopPadding"

    /**
     * AOD 通知图标位置对齐（用户选「只挪原生图标位置」）：
     * 目标 ROM(AOSP11) 的 AOD 通知图标由 KeyguardStatusView.mNotificationIcons
     * （R.id.clock_notification_icon_container, com.android.systemui.statusbar.phone.NotificationIconContainer）
     * 承载，挂在 GridLayout 上、位置由 MarginLayoutParams.topMargin 控制。
     * setDarkAmount(float) 是 AOD 明暗入口（写 mDarkAmount → mClockView.setDarkAmount → updateDark），
     * 在此 hook 拿到状态视图，AOD 态用 translationX/Y 把图标容器平移到自绘日期行下方、左端对齐。
     */
    private const val CLS_STATUS_VIEW = "com.android.keyguard.KeyguardStatusView"
    private const val METHOD_SET_DARK_AMOUNT = "setDarkAmount"
    /** 原生 AOD 通知图标容器字段（声明在 KeyguardStatusView）。 */
    private const val FIELD_NOTIFICATION_ICONS = "mNotificationIcons"

    /**
     * ★ AOD 图标权威控制者（本轮根因修复）★
     * 目标 ROM 中 clock_notification_icon_container 的【可见性 + 出场动画】由
     * NotificationIconAreaController 独立掌管，与 KeyguardStatusView.setDarkAmount 不是同一条链：
     *  - updateAodIconsVisibility(boolean)：show=(bypass||notificationsFullyHidden)&&state==KEYGUARD
     *    &&!pulseExpanding；show=false 时直接 setVisibility(INVISIBLE)+setTranslationY(0)，
     *    show=true 时走 appearAodIcons()/animate().translationY(0) 的 200ms 出场动画。
     *  - updateAodNotificationIcons()：填充图标 child（两条息屏路径都会调用）。
     * 上一版只 hook setDarkAmount 并用 translationY 平移，会被上面这条链的
     * setTranslationY(0)/出场动画覆盖，且锁屏息屏路径 show=false 时容器直接 INVISIBLE —— 图标不显示。
     * 故改为 hook 这两个公开方法，在其放行后用 post 断言「强制 VISIBLE + 取消 ROM 动画 + 幂等平移」。
     */
    private const val CLS_ICON_AREA_CONTROLLER =
        "com.android.systemui.statusbar.phone.NotificationIconAreaController"
    private const val METHOD_ON_FULLY_HIDDEN_CHANGED = "onFullyHiddenChanged"
    private const val METHOD_UPDATE_AOD_NOTIFICATION_ICONS = "updateAodNotificationIcons"
    private const val FIELD_AOD_ICONS = "mAodIcons"

    /**
     * ★ AOD 充电信息 title 防烧屏位移★
     * ROM 状态区「正在充电 / 电量」文字由 KeyguardIndicationTextView 承载
     * （KeyguardIndicationController.mTextView）。COE 的 batteryView 与时钟共用 burnInX/Y，
     * 故这里缓存该 TextView，把时钟每分钟轮换的防烧屏偏移同步施加到它——仅 pixel 时钟开启时生效。
     * switchIndication(CharSequence) 是其文字更新必经入口（每次显示充电信息都会调用）。
     */
    private const val CLS_INDICATION_TEXT_VIEW =
        "com.android.systemui.statusbar.phone.KeyguardIndicationTextView"
    private const val METHOD_SWITCH_INDICATION = "switchIndication"

    /**
     * AOD→锁屏 通知图标向下出场：位移量 = 图标容器自身高度 × 该比例（零绝对 dp）。
     * 时长与 ROM 的 appearAodIcons() 200ms 出场对齐，保证进出方向一致、节奏连贯。
     */
    private const val AOD_ICON_EXIT_DOWN_RATIO = 0.9f
    private const val AOD_ICON_EXIT_DOWN_MS = 200L

    // ★ 时钟淡出动画：hook StatusBarKeyguardViewManager 在解锁消亡前给全体锁屏控件叠加 alpha 淡出。
    private const val CLS_SKVM =
        "com.android.systemui.statusbar.phone.StatusBarKeyguardViewManager"
    private const val METHOD_REGISTER_STATUS_BAR = "registerStatusBar"
    private const val METHOD_HIDE = "hide"
    private const val METHOD_SHOW = "show"
    /** ROM 退出动画基准时长兜底（ms）：实测 @android:anim/lock_screen_behind_enter=300ms。 */
    private const val FADE_BASE_MS_FALLBACK = 300L

    /** 每个进程缓存一份代理（含形变 View），避免重复创建。 */
    @Volatile private var cachedProxy: Any? = null
    /**
     * ClockPlugin 接口 Class（install 时缓存）。热重载后 View 需要重建时，
     * 用它在宿主 KeyguardClockSwitch 上反射重调 setClockPlugin 完成自愈注入。
     */
    @Volatile private var cachedPluginInterface: Class<*>? = null
    /**
     * 系统默认 ClockPlugin 实例（首次 setClockPlugin 进入、用我们代理替换【之前】缓存）。
     * 可能为 null——null 就是 AOSP 原生默认钟（mClockView/mClockViewBold TextClock）的状态，
     * 关闭时必须据此恢复，否则系统钟维持 GONE → 屏幕空白。
     */
    @Volatile private var originalPlugin: Any? = null
    /** 是否已捕获过系统原始 plugin：区分"从未捕获"与"捕获到的值恰好是 null"。 */
    @Volatile private var originalPluginCaptured = false
    /** 自愈注入重入保护：反射调 setClockPlugin 会再次进入 hook，避免递归。 */
    @Volatile private var selfHealing = false
    /** 当前已注入的形变 View（存活引用），供通知/风格切换时驱动，无需重启 SystemUI。 */
    @Volatile private var liveClock: PixelClockView? = null
    /** 当前 KeyguardClockSwitch 实例，供 showSlice hook 判断锁屏态（避开通知中心误隐藏日期）。 */
    @Volatile private var liveClockSwitch: Any? = null
    /** 通知面板控制器实例（由 positionClockAndNotifications hook 缓存），供形变帧请求重算。 */
    @Volatile private var livePanelController: Any? = null
    /** 通知栈实例（由 setIntrinsicPadding hook 缓存），供形变帧直接写回压缩后的 padding。 */
    @Volatile private var liveStackScroller: Any? = null
    /** 系统算出的原始 intrinsicPadding（未经压缩），压缩以此相对缩放，避免累积误差。 */
    @Volatile private var rawIntrinsicPadding: Int = -1
    /** 系统算出的原始 qs topPadding（updateTopPadding 的 float 入参，未经压缩）。 */
    @Volatile private var rawQsTopPadding: Float = -1f
    @Volatile private var lastPadLogAt = 0L
    @Volatile private var lastQsPadLogAt = 0L
    /** 避免 Hook 内自行写回 padding 时再次被拦截造成二次压缩/递归。 */
    @Volatile private var selfWriting = false
    /** 形变帧 padding 直写节流：上次写入时的 scale + 时间，避免每帧两次反射（卡顿）。 */
    @Volatile private var lastWrittenScale = -1f
    @Volatile private var lastPaddingWriteAtMs = 0L
    /** 供无参形变帧回调写诊断日志（lambda 内拿不到 module 参数）。 */
    @Volatile private var hookModule: YukiModule? = null
    /** 当前生效的风格值，仅用于日志诊断。 */
    @Volatile private var currentStyle: Int = 0
    /** 当前通知可见性，仅用于日志诊断（占位改由 PixelClockView.preferredYRatio 提供）。 */
    @Volatile private var liveHasNotifications: Boolean = false
    /**
     * ROM 日期文字缓存：showSlice / getFormattedDateLocked 先于自绘 View 创建，
     * 故必须先缓存到这里，等 proxyFor 创建 View 时回填——解决「原日期被隐藏、自绘却为空」
     * 的时序 bug（用户实测「完全看不到日期」）。
     */
    @Volatile private var cachedDateText: String = ""
    /** KeyguardStatusView 实例（由 setDarkAmount hook 缓存），供 AOD 通知图标对齐兜底。 */
    @Volatile private var liveStatusView: Any? = null
    /**
     * 锁屏根容器（StatusBarKeyguardViewManager.registerStatusBar 的 p2，全体锁屏控件之父）。
     * 时钟淡出动画对它整体做 alpha 淡出，覆盖自绘时钟与原生控件；销毁时机仍交 ROM。
     */
    @Volatile private var keyguardRoot: java.lang.ref.WeakReference<View>? = null
    /**
     * AOD 图标权威控制器实例（由 NotificationIconAreaController hook 缓存）。
     * mAodIcons 与 KeyguardStatusView.mNotificationIcons 是【同一个 View】（都由
     * findViewById(clock_notification_icon_container) 得到），故统一用一份缓存即可。
     */
    @Volatile private var liveIconController: Any? = null
    /** 原生 AOD 通知图标容器实例与其初始 translation，退出 AOD 时恢复原位。 */
    @Volatile private var aodIcons: View? = null
    /**
     * aodIcons 容器当前归属对象（controller 或 statusView）。
     * ★ 本轮修正★：两字段指向同一 View，owner 仅用于「实例被系统重建时重新解析」，
     * 不再是"双息屏路径"的假想区分（那是上一版的错误归因）。
     */
    @Volatile private var aodIconsOwner: Any? = null
    @Volatile private var aodIconsOrigTx = 0f
    @Volatile private var aodIconsOrigTy = 0f
    /** 是否已经把容器原生 translation/visibility 记录为基线（避免把平移后的值当基线）。 */
    @Volatile private var aodIconsBaselineCaptured = false
    /** 原生容器可见性基线，退出 AOD 时还原（AOD 期强制 VISIBLE）。 */
    @Volatile private var aodIconsOrigVisibility = android.view.View.INVISIBLE
    /** post 去重：setDarkAmount 过渡期每帧调用，只保留一个待执行 Runnable，避免堆叠。 */
    @Volatile private var aodIconAlignPosted = false
    /** 对齐节流：过渡期约 750ms，限制为 ~80ms 一次，避免每帧 getLocationOnScreen 遍历父链。 */
    @Volatile private var lastAodAlignAtMs = 0L
    /** 记录上一次的 AOD 判定，进入/退出 AOD 那一刻强制对齐一次（不受节流限制）。 */
    @Volatile private var lastAodAmountHigh = false
    /**
     * ROM 权威 AOD 信号：来自 NotificationIconAreaController#onFullyHiddenChanged(boolean)，
     * 参数即 notificationsFullyHidden（AOD 时为 true）。比 setDarkAmount 更可靠——
     * 从锁屏界面进 AOD 时 setDarkAmount 可能不走到 >0.5，但本回调必定触发。
     */
    @Volatile private var romFullyHidden = false
    /** 上次日志输出的 translation，仅在真正移动时打日志，避免过渡期每帧日志 IO。 */
    @Volatile private var aodIconLoggedTx = Float.NaN
    @Volatile private var aodIconLoggedTy = Float.NaN
    /**
     * ★ AOD→锁屏 向下出场动画（本轮修复方向反转）★
     * 退出 AOD 前（图标仍在日期下方的 AOD 位置）捕获的 translationY，作为向下动画起点。
     * 必须在 proceed 之前记录——ROM 的 updateAodIconsVisibility(false) 会 setTranslationY(0)
     * 把它清零往上拉。动画期间 exitAnimating=true，阻止 setDarkAmount/proceed 复位打断。
     */
    @Volatile private var aodIconExitStartY = 0f
    @Volatile private var aodIconExitAnimating = false
    /**
     * ★ 退出 AOD 抽搐修复★：退出边沿后的短时间内，ROM 的 setDarkAmount 尾帧仍会在
     * 0.5 阈值附近抖动。旧判定 `isHigh || romFullyHidden` 只看 amount，会把已退出的图标
     * 反复在「AOD 位置可见」与「隐藏」间切换 → 抽搐。此窗口内以 ROM 权威信号
     * [romFullyHidden] 为准忽略残留 isHigh；真正重新进 AOD 时 romFullyHidden=true 自动绕过。
     */
    @Volatile private var aodExitLockUntilMs = 0L
    /**
     * ROM 状态区充电信息 title（KeyguardIndicationTextView）实例弱引用。
     * 由 switchIndication hook 缓存，AOD 防烧屏位移回调里对其施加与时钟同步的平移。
     */
    @Volatile private var chargeTitleRef: java.lang.ref.WeakReference<View>? = null
    /** 充电 title 原生 translation 基线（进入防烧屏前），退出 AOD 时还原。 */
    @Volatile private var chargeTitleOrigTx = 0f
    @Volatile private var chargeTitleOrigTy = 0f
    @Volatile private var chargeTitleBaselineCaptured = false
    /**
     * 当前已施加给充电 title 的防烧屏偏移（相对 [chargeTitleOrigTx]/[chargeTitleOrigTy] 原生基线），仅用于幂等。
     * 与原生 translation 严格分离：orig 存基线、current 存 offset，避免语义混用导致同步被误跳过或还原出错。
     */
    @Volatile private var chargeTitleCurrentOffsetX = 0f
    @Volatile private var chargeTitleCurrentOffsetY = 0f
    @Volatile private var installed = false
    /**
     * 开关变化广播到达时宿主引用（liveClockSwitch）暂缺（热重载后静态字段被重置）——
     * 置位等待高频宿主 hook 再次拿到实例时立即强制执行一次状态对齐，避免关闭后
     * 长时间没人触发撤出、默认钟一直不恢复。
     */
    @Volatile private var pendingRestore = false
    /**
     * ★ 热重载状态补采★：ROM 日期 provider（getFormattedDateLocked 的宿主）实例。
     * 静止锁屏不会再触发 getFormattedDateLocked/showSlice，热重载后 cachedDateText 被清空，
     * 故须缓存 provider 以便注入新 View 后主动 pull 一次当前日期。
     */
    @Volatile private var liveSliceProvider: Any? = null
    /** 全量状态补采节流：避免高频宿主 hook（no_fade/visibility）反复触发 View 树遍历。 */
    @Volatile private var lastResyncAtMs = 0L

    fun install(module: YukiModule, cl: ClassLoader) {
        if (installed) return
        installed = true
        hookModule = module

        val pluginInterface = runCatching { cl.loadClass(CLS_CLOCK_PLUGIN) }.getOrNull()
        if (pluginInterface == null || !pluginInterface.isInterface) {
            HookLog.w(module, TAG,
                "event=pixel_clock_install result=skip reason=interface_not_found cls=$CLS_CLOCK_PLUGIN"
            )
            return
        }
        cachedPluginInterface = pluginInterface

        val clockSwitch = runCatching { cl.loadClass(CLS_CLOCK_SWITCH) }.getOrNull()

        // ---- 主落点：hook KeyguardClockSwitch#setClockPlugin，直接替换参数为代理 ----
        if (clockSwitch != null) {
            val setMethod = clockSwitch.declaredMethods.firstOrNull {
                it.name == METHOD_SET_CLOCK_PLUGIN &&
                    it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == pluginInterface
            }
            if (setMethod != null) {
                setMethod.isAccessible = true
                module.hook(setMethod)
                    .setId("pixel_clock_set_plugin")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        // 无论开关是否打开都缓存 KeyguardClockSwitch 实例：日期 hook 需要据其
                        // mStatusBarState 判断当前是否锁屏态，避免在通知中心误隐藏 ROM 日期。
                        liveClockSwitch = chain.thisObject
                        val ctx = appContext(module)
                        val on = switchOn(module)
                        // ★ 关闭恢复的关键★：在任何替换【之前】缓存系统传入的原始 plugin。
                        // 旧代码只在 !on 时缓存——开机即开时首次 setClockPlugin(on=true)直接被
                        // 我们替换，原始 plugin（常为 null=TextClock 默认钟）从未记录，导致关闭时
                        // 无值可恢复、系统钟维持 GONE → 屏幕空白。selfHealing 重入不再覆盖缓存。
                        if (!selfHealing && !originalPluginCaptured) {
                            originalPlugin = chain.args.getOrNull(0)
                            originalPluginCaptured = true
                            HookLog.d(module, TAG,
                                "event=pixel_clock_set result=capture_original " +
                                    "null=${originalPlugin == null}")
                        }
                        if (!on || ctx == null) {
                            HookLog.d(module, TAG,
                                "event=pixel_clock_set result=pass switch=$on ctx=${ctx != null}"
                            )
                            return@intercept chain.proceed()
                        }
                        try {
                            val proxy = proxyFor(ctx, pluginInterface, module)
                            val newArgs = chain.args.toTypedArray()
                            newArgs[0] = proxy
                            HookLog.i(module, TAG, "event=pixel_clock_set result=replace style=$currentStyle")
                            chain.proceed(newArgs)
                        } catch (t: Throwable) {
                            HookLog.e(module, TAG,
                                "event=pixel_clock_set result=fail err=${t.javaClass.simpleName}:${t.message}")
                            chain.proceed()
                        }
                    }
                HookLog.i(module, TAG,
                    "event=pixel_clock_install result=ok target=$CLS_CLOCK_SWITCH#$METHOD_SET_CLOCK_PLUGIN")
            } else {
                HookLog.w(module, TAG,
                    "event=pixel_clock_install result=skip reason=setClockPlugin_not_found cls=$CLS_CLOCK_SWITCH")
            }
        }

        // ---- 吞掉系统对大钟容器的淡出：开关开启时让形变 View 常驻可见 ----
        // AOSP setHasVisibleNotifications 会把 mBigClockContainer alpha→darkAmount（有通知=0），
        // 这是显隐切换而非位移。我们吞掉它，由 PixelClockView 自己形变到左上小钟。
        // 开关关闭时放行原逻辑，不影响系统默认时钟。
        if (clockSwitch != null) {
            val alphaMethod = clockSwitch.declaredMethods.firstOrNull {
                it.name == METHOD_UPDATE_BIG_CLOCK_ALPHA && it.parameterTypes.isEmpty()
            }
            if (alphaMethod != null) {
                alphaMethod.isAccessible = true
                module.hook(alphaMethod)
                    .setId("pixel_clock_no_fade")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        // ★ 热重载自愈★：开关变更后热重载不杀进程、setClockPlugin 不再被调，
                        // 依赖本方法在锁屏/AOD 切换时的高频调用补一次注入/撤出。
                        if (!selfHealing) ensureInjected(module, chain.thisObject, "no_fade")
                        if (switchOn(module) && liveClock != null) {
                            val state = statusBarState(chain.thisObject)
                            if (state == 1 || state == 2) {
                                // 锁屏态(KEYGUARD=1 / SHADE=2)：吞掉淡出并强制不透明，
                                // 让形变 View 常驻可见。
                                setBigClockContainerVisible(chain.thisObject, true)
                                HookLog.d(module, TAG,
                                    "event=pixel_clock_no_fade result=suppress state=$state")
                                null
                            } else if (state == 0) {
                                // ★ 解锁后的通知中心(NORMAL=0)★：必须强制 GONE。
                                // 不能放行原生：smali updateBigClockAlpha 在
                                // mHasVisibleNotifications=true 时 alpha=mDarkAmount，通知中心展开
                                // darkAmount>0 → 原生会把已 GONE 的容器重新 setVisibility(VISIBLE)，
                                // 于是形变时钟以半透明"透出"到通知中心（用户反馈 bug）。
                                // 这里吞掉原生并强制隐藏，容器里只有我们的形变 View，隐藏无误伤。
                                setBigClockContainerVisible(chain.thisObject, false)
                                HookLog.d(module, TAG,
                                    "event=pixel_clock_no_fade result=hide_in_shade state=$state")
                                null
                            } else {
                                // state 取不到(-1)：保守放行原逻辑，避免误伤其它 ROM 状态。
                                HookLog.d(module, TAG,
                                    "event=pixel_clock_no_fade result=pass state=$state")
                                chain.proceed()
                            }
                        } else {
                            chain.proceed()
                        }
                    }
                HookLog.i(module, TAG,
                    "event=pixel_clock_install result=ok target=$CLS_CLOCK_SWITCH#$METHOD_UPDATE_BIG_CLOCK_ALPHA")
            } else {
                HookLog.w(module, TAG,
                    "event=pixel_clock_install result=skip reason=updateBigClockAlpha_not_found")
            }

            // ---- ★ 透出修复第二道保险：hook updateBigClockVisibility()★ ----
            // 状态切换的权威入口：onStateChanged(int)→access$002 写 mStatusBarState →
            // access$100→updateBigClockVisibility()。解锁瞬间 state 变 0 必经过此法。
            // 放行原生后立即按【最新】state 校正容器：锁屏态(1/2)显示，通知中心(0)隐藏。
            // 与 post 校正互为保险，彻底杜绝解锁过渡期时钟透出到通知中心。
            val visMethod = clockSwitch.declaredMethods.firstOrNull {
                it.name == METHOD_UPDATE_BIG_CLOCK_VISIBILITY && it.parameterTypes.isEmpty()
            }
            if (visMethod != null) {
                visMethod.isAccessible = true
                module.hook(visMethod)
                    .setId("pixel_clock_visibility")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        chain.proceed()
                        if (!selfHealing) ensureInjected(module, chain.thisObject, "visibility")
                        if (switchOn(module) && liveClock != null) {
                            val s = statusBarState(chain.thisObject)
                            setBigClockContainerVisible(chain.thisObject, s == 1 || s == 2)
                        }
                        null
                    }
                HookLog.i(module, TAG,
                    "event=pixel_clock_install result=ok target=$CLS_CLOCK_SWITCH#$METHOD_UPDATE_BIG_CLOCK_VISIBILITY")
            }
        }

        // ---- 通知驱动：hook setHasVisibleNotifications(boolean) ----
        // 只作为形变触发信号：无通知=LARGE 田字格，有通知=COMPACT 左上单行。
        if (clockSwitch != null) {
            val notifyMethod = clockSwitch.declaredMethods.firstOrNull {
                it.name == METHOD_SET_HAS_NOTIFICATIONS &&
                    it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == java.lang.Boolean.TYPE
            }
            if (notifyMethod != null) {
                notifyMethod.isAccessible = true
                module.hook(notifyMethod)
                    .setId("pixel_clock_notify_scene")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        val has = (chain.args.getOrNull(0) as? Boolean) ?: false
                        if (has) HookLog.d(module, TAG, "event=pixel_clock_notify result=apply has=true")
                        if (!selfHealing) ensureInjected(module, chain.thisObject, "notify_scene")
                        try {
                            onSceneChanged(module, has, chain.thisObject)
                        } catch (t: Throwable) {
                            HookLog.e(module, TAG,
                                "event=pixel_clock_notify result=fail err=${t.javaClass.simpleName}:${t.message}")
                        }
                        chain.proceed()
                    }
                HookLog.i(module, TAG,
                    "event=pixel_clock_install result=ok target=$CLS_CLOCK_SWITCH#$METHOD_SET_HAS_NOTIFICATIONS")
            } else {
                HookLog.w(module, TAG,
                    "event=pixel_clock_install result=skip reason=setHasVisibleNotifications_not_found")
            }
        }

        // ---- 备落点：hook ClockManager$AvailableClocks#getClockPlugin ----
        val availableCls = runCatching { cl.loadClass(CLS_AVAILABLE_CLOCKS) }.getOrNull()
        val getClockPlugin = availableCls?.let { c ->
            runCatching { c.getDeclaredMethod("getClockPlugin") }.getOrNull()
        }
        if (getClockPlugin != null) {
            getClockPlugin.isAccessible = true
            module.hook(getClockPlugin)
                .setId("pixel_clock_plugin_inject")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val original = chain.proceed()
                    val ctx = appContext(module)
                    if (!switchOn(module) || ctx == null) {
                        return@intercept original
                    }
                    try {
                        val proxy = proxyFor(ctx, pluginInterface, module)
                        HookLog.i(module, TAG, "event=pixel_clock_inject result=ok style=$currentStyle")
                        proxy
                    } catch (t: Throwable) {
                        HookLog.e(module, TAG,
                            "event=pixel_clock_inject result=fail err=${t.javaClass.simpleName}:${t.message}")
                        original
                    }
                }
            HookLog.i(module, TAG,
                "event=pixel_clock_install result=ok target=$CLS_AVAILABLE_CLOCKS#getClockPlugin")
        } else {
            HookLog.w(module, TAG,
                "event=pixel_clock_install result=skip reason=getClockPlugin_not_found cls=$CLS_AVAILABLE_CLOCKS")
        }

        installRepositionHook(module, cl)
        installIntrinsicPaddingHook(module, cl)
        installUpdateTopPaddingHook(module, cl)
        installDateHook(module, cl)
        installDateSourceHook(module, cl)
        installIconAreaControllerHook(module, cl)
        installAodIconPositionHook(module, cl)
        installChargeTitleHook(module, cl)
        // ★ 时钟淡出动画：解锁消亡时给全体锁屏控件叠加 alpha 淡出（默认关闭）。
        installFadeOutHook(module, cl)

        // ★ 热重载最终兜底★：若热重载重建了本类，静态字段全清，且开关是在热重载【之前】
        // 关闭的（广播已发过、热重载后不会再有），则 onSwitchChanged 不会触发、高频 hook
        // 又可能因无锁屏交互而永不进来。这里在 hook 重装后主动延迟定位宿主并对齐一次：
        // 开→补注入，关→无条件恢复默认钟。延迟给锁屏 View 树建立留出时间。
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val csw = liveClockSwitch ?: locateClockSwitch()
            if (csw != null) {
                liveClockSwitch = csw
                ensureInjected(module, csw, "install_align")
            } else {
                HookLog.d(module, TAG, "event=pixel_clock_install_align result=wait_no_host")
            }
        }, 800L)
    }

    /**
     * ★ 时钟淡出动画★：指纹解锁消亡时，在 ROM 硬切销毁之前给全体锁屏控件叠加一段 alpha 淡出。
     *
     * 落点（均来自本机 ROM SystemUI 反编译实证）：
     *  - registerStatusBar(StatusBar, ViewGroup keyguardRoot, ...)：缓存全体锁屏控件根容器；
     *    若 hook 晚于它安装（或热重载清了静态字段），hide/show 会从宿主 mContainer 字段兜底回填；
     *  - hide(J startUp, J duration)：解锁消亡开始，duration 即 ROM 退出动画时长（≈300ms），
     *    在这里按倍率对 keyguardRoot 启动 alpha 淡出；0x 时立即置 0；
     *  - show(Bundle)：重新上锁/亮屏时取消动画并恢复 alpha=1，避免下次残留透明。
     *
     * 只改 alpha，绝不 setVisibility/removeView —— 控件的销毁时机完全交 ROM 官方逻辑。
     */
    private fun installFadeOutHook(module: YukiModule, cl: ClassLoader) {
        val skvm = runCatching { cl.loadClass(CLS_SKVM) }.getOrNull()
        if (skvm == null) {
            HookLog.w(module, TAG,
                "event=fade_out_install result=skip reason=class_not_found cls=$CLS_SKVM")
            return
        }

        // ① 缓存 keyguard 根容器（全体锁屏控件之父）。
        runCatching {
            skvm.declaredMethods.firstOrNull {
                it.name == METHOD_REGISTER_STATUS_BAR && it.parameterTypes.size >= 2 &&
                    ViewGroup::class.java.isAssignableFrom(it.parameterTypes[1])
            }
        }.getOrNull()?.let { m ->
            m.isAccessible = true
            module.hook(m)
                .setId("pixel_fade_register")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    (chain.args.getOrNull(1) as? View)?.let {
                        keyguardRoot = java.lang.ref.WeakReference(it)
                    }
                    chain.proceed()
                }
        }

        // ② hide(JJ)：解锁消亡时按倍率淡出。
        runCatching {
            skvm.declaredMethods.firstOrNull {
                it.name == METHOD_HIDE && it.parameterTypes.size == 2 &&
                    it.parameterTypes[0] == java.lang.Long.TYPE &&
                    it.parameterTypes[1] == java.lang.Long.TYPE
            }
        }.getOrNull()?.let { m ->
            m.isAccessible = true
            module.hook(m)
                .setId("pixel_fade_hide")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    chain.proceed()
                    try {
                        if (!fadeOutOn(module)) return@intercept null
                        val root = resolveKeyguardRoot(chain.thisObject) ?: return@intercept null
                        val scale = fadeOutScale(module)
                        // 基准时长取 ROM 传入的 fade duration（p2），<=0 回退兜底值。
                        val romDuration = (chain.args.getOrNull(1) as? Number)?.toLong() ?: 0L
                        val base = if (romDuration > 0L) romDuration else FADE_BASE_MS_FALLBACK
                        root.animate().cancel()
                        if (scale <= 0) {
                            root.alpha = 0f
                        } else {
                            val ms = (base * scale / 100L).coerceAtLeast(1L)
                            root.animate()
                                .alpha(0f)
                                .setDuration(ms)
                                .setInterpolator(android.view.animation.LinearInterpolator())
                                .start()
                        }
                        HookLog.d(module, TAG,
                            "event=pixel_fade_out result=ok scale=$scale base=$base")
                    } catch (t: Throwable) {
                        HookLog.e(module, TAG,
                            "event=pixel_fade_out result=fail err=${t.javaClass.simpleName}:${t.message}")
                    }
                    null
                }
        }

        // ③ show(Bundle)：恢复 alpha，避免下次亮屏残留透明。
        runCatching {
            skvm.declaredMethods.firstOrNull {
                it.name == METHOD_SHOW && it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == android.os.Bundle::class.java
            }
        }.getOrNull()?.let { m ->
            m.isAccessible = true
            module.hook(m)
                .setId("pixel_fade_show")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    chain.proceed()
                    try {
                        val root = resolveKeyguardRoot(chain.thisObject) ?: return@intercept null
                        root.animate().cancel()
                        if (root.alpha != 1f) root.alpha = 1f
                    } catch (_: Throwable) {
                    }
                    null
                }
        }

        HookLog.i(module, TAG, "event=fade_out_install result=ok cls=$CLS_SKVM")
    }

    /**
     * 缓存通知位置重算入口实例，并在形变帧被 [requestNotificationReposition] 调用。
     * 反射调用 positionClockAndNotifications() 让系统用新的 getPreferredY 重算通知栈 padding，
     * 从而实现「时钟容器收缩→通知平滑上移、清空后恢复」，全程不 hook 通知横幅本身。
     */
    private fun installRepositionHook(module: YukiModule, cl: ClassLoader) {
        val panelCls = runCatching { cl.loadClass(CLS_PANEL_CONTROLLER) }.getOrNull() ?: return
        val method = runCatching {
            panelCls.getDeclaredMethod(METHOD_POSITION_CLOCK)
        }.getOrNull() ?: return
        method.isAccessible = true
        module.hook(method)
            .setId("pixel_clock_reposition")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                // 系统每次重算位置时缓存实例（锁屏初始化必经过此处）。
                livePanelController = chain.thisObject
                chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=pixel_clock_install result=ok target=$CLS_PANEL_CONTROLLER#$METHOD_POSITION_CLOCK")
    }

    /**
     * 通知占位修复的最终落点：hook NotificationStackScrollLayout#setIntrinsicPadding(int)。
     *
     * AOSP 11 通知起点 = 本方法写入的值。算法 KeyguardClockPositionAlgorithm.run() 算出
     * stackScrollerPadding 后，还可能在 estimateKeyguardStackPadding() 分支被抬高——这会把
     * 我们此前仅靠 getPreferredY 调小的占位重新顶回去，正是"占位怎么调都不生效"的根因。
     *
     * 本 hook 在系统原值写入前按形变进度做相对压缩：
     *  - LARGE（无通知）scale=1.0 → 完全放行，原生布局零改动；
     *  - COMPACT（有通知）scale≈0.52 → 通知起点压到左下单行小钟下方；
     *  - 形变中间帧线性插值，平滑无跳变。
     * 仅锁屏/下拉态（state 1/2）生效；解锁后通知中心(NORMAL)一律放行原值。
     * 零绝对值：只乘系统算出的 raw 值，无固定 dp/px。
     */
    private fun installIntrinsicPaddingHook(module: YukiModule, cl: ClassLoader) {
        val scrollerCls = runCatching { cl.loadClass(CLS_STACK_SCROLLER) }.getOrNull()
        val method = scrollerCls?.let { c ->
            runCatching { c.getDeclaredMethod(METHOD_SET_INTRINSIC_PADDING, Int::class.javaPrimitiveType) }.getOrNull()
        }
        if (method == null) {
            HookLog.w(module, TAG,
                "event=pixel_clock_install result=skip reason=setIntrinsicPadding_not_found")
            return
        }
        method.isAccessible = true
        module.hook(method)
            .setId("pixel_clock_padding")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val raw = (chain.args.getOrNull(0) as? Int) ?: -1
                liveStackScroller = chain.thisObject
                // ★ 抽搐/顶端根因修复 ★：形变帧写回的 compressed 值若被当作「系统原始基准」
                // 缓存，会形成指数衰减正反馈（raw→raw*scale→再乘scale→…→0），表现为通知
                // 弹出时抽搐、动画结束后跑到屏幕顶端。selfWriting 时必须先短路，绝不更新基准。
                if (selfWriting) return@intercept chain.proceed()
                if (raw >= 0) rawIntrinsicPadding = raw
                if (!switchOn(module) || liveClock == null || raw < 0) {
                    return@intercept chain.proceed()
                }
                // 只在锁屏/下拉态压缩；通知中心(NORMAL=0)放行系统原值。
                val state = statusBarState(liveClockSwitch)
                if (state != 1 && state != 2 && state != -1) {
                    return@intercept chain.proceed()
                }
                val scale = liveClock!!.notificationPaddingScale()
                val adjusted = (raw * scale).toInt().coerceAtLeast(0)
                val now = System.currentTimeMillis()
                if (now - lastPadLogAt > 800L) {
                    lastPadLogAt = now
                    HookLog.d(module, TAG,
                        "event=pixel_clock_padding raw=$raw scale=${"%.2f".format(scale)} " +
                            "adjusted=$adjusted state=$state")
                }
                val args = chain.args.toTypedArray()
                args[0] = adjusted
                chain.proceed(args)
            }
        HookLog.i(module, TAG,
            "event=pixel_clock_install result=ok target=$CLS_STACK_SCROLLER#$METHOD_SET_INTRINSIC_PADDING")
    }

    /**
     * ★ 通知占位真正生效的落点（本轮新增）★：hook NotificationStackScrollLayout#updateTopPadding(float,boolean)。
     *
     * smali 实证链路（锁屏 KEYGUARD / bypass 关闭）：
     *   requestScrollerTopPaddingUpdate() → calculateQsTopPadding()
     *     → getKeyguardNotificationStaticPadding()
     *       → mClockPositionResult.stackScrollerPaddingExpanded
     *   → updateTopPadding(qsHeight, animate) → setTopPadding(int) → mTopPadding
     *   → AmbientState.setTopPadding()
     * 而 getTopPadding()/通知布局在锁屏面板(isLockscreenPanel)时取 mTopPadding（非 mIntrinsicPadding）。
     * 因此只压 setIntrinsicPadding（线A）对通知像素位置无效——上一版日志 488→253 已证实写入成功
     * 却视觉不变。本 hook 在真正源头按形变进度压缩 qsHeight：
     *  - LARGE scale=1.0 放行；COMPACT scale≈0.52 压紧；中间帧线性插值。
     * 与线A 双保险，确保通知起点真正上移、清空后平滑恢复。零绝对值：只乘系统算出的 raw。
     */
    private fun installUpdateTopPaddingHook(module: YukiModule, cl: ClassLoader) {
        val scrollerCls = runCatching { cl.loadClass(CLS_STACK_SCROLLER) }.getOrNull()
        val method = scrollerCls?.let { c ->
            runCatching {
                c.getDeclaredMethod(
                    METHOD_UPDATE_TOP_PADDING,
                    Float::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                )
            }.getOrNull()
        }
        if (method == null) {
            HookLog.w(module, TAG,
                "event=pixel_clock_install result=skip reason=updateTopPadding_not_found")
            return
        }
        method.isAccessible = true
        module.hook(method)
            .setId("pixel_clock_qs_top_padding")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val raw = (chain.args.getOrNull(0) as? Float) ?: -1f
                liveStackScroller = chain.thisObject
                // ★ 抽搐/顶端根因修复 ★：同 setIntrinsicPadding——形变帧写回的 compressed 值
                // 绝不能被当作系统原始基准缓存，否则每帧再乘 scale 指数衰减到 0，通知抽搐并
                // 在动画结束后跑到屏幕顶端。selfWriting 短路必须早于基准缓存。
                if (selfWriting) return@intercept chain.proceed()
                if (raw >= 0f) rawQsTopPadding = raw
                if (!switchOn(module) || liveClock == null || raw < 0f) {
                    return@intercept chain.proceed()
                }
                val state = statusBarState(liveClockSwitch)
                if (state != 1 && state != 2 && state != -1) {
                    return@intercept chain.proceed()
                }
                val scale = liveClock!!.notificationPaddingScale()
                val adjusted = raw * scale
                val now = System.currentTimeMillis()
                if (now - lastQsPadLogAt > 800L) {
                    lastQsPadLogAt = now
                    HookLog.d(module, TAG,
                        "event=pixel_clock_qs_padding raw=${"%.0f".format(raw)} " +
                            "scale=${"%.2f".format(scale)} adjusted=${"%.0f".format(adjusted)} state=$state")
                }
                val args = chain.args.toTypedArray()
                args[0] = adjusted
                chain.proceed(args)
            }
        HookLog.i(module, TAG,
            "event=pixel_clock_install result=ok target=$CLS_STACK_SCROLLER#$METHOD_UPDATE_TOP_PADDING")
    }

    /**
     * 日期自绘：hook KeyguardSliceView#showSlice()，在系统 setText(mTitle) 之后读取 ROM
     * 实际日期文字，喂给自绘 View，并隐藏原 mTitle（保留 mRow 天气/充电等不受影响）。
     * 仅在开关开启 + 锁屏/下拉态（state=1/2）时隐藏，解锁后的通知中心(NORMAL)放行 ROM 日期。
     */
    private fun installDateHook(module: YukiModule, cl: ClassLoader) {
        val sliceCls = runCatching { cl.loadClass(CLS_SLICE_VIEW) }.getOrNull() ?: return
        val method = runCatching {
            sliceCls.getDeclaredMethod(METHOD_SHOW_SLICE)
        }.getOrNull() ?: return
        method.isAccessible = true
        module.hook(method)
            .setId("pixel_clock_date")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                chain.proceed()
                try {
                    if (!switchOn(module)) return@intercept null
                    // 仅锁屏/下拉态处理；通知中心(NORMAL=0)一律放行 ROM 原生显示。
                    val state = statusBarState(liveClockSwitch)
                    if (state != 1 && state != 2 && state != -1) return@intercept null
                    val self = chain.thisObject ?: return@intercept null
                    val titleField = self.javaClass.getDeclaredField("mTitle")
                    titleField.isAccessible = true
                    val title = titleField.get(self) as? android.widget.TextView ?: return@intercept null

                    // ★ 关键修正：mTitle 在有媒体时是【歌曲名】、无媒体时才是日期，
                    //   绝不能当作日期源（上一版就是抓它导致自绘行显示歌名）。
                    //   日期只认 getFormattedDateLocked()（见 installDateSourceHook）。
                    // 用户已要求删除「显示歌曲信息」开关并默认不显示：ROM 的 mTitle 行
                    // 一律隐藏（我们的自绘行已画纯日期，且绝不能出现歌曲名）。
                    hideRomTitleRow(title)
                } catch (t: Throwable) {
                    HookLog.e(module, TAG,
                        "event=pixel_clock_date result=fail err=${t.javaClass.simpleName}:${t.message}")
                }
                null
            }
        HookLog.i(module, TAG,
            "event=pixel_clock_install result=ok target=$CLS_SLICE_VIEW#$METHOD_SHOW_SLICE")
    }

    /**
     * 日期权威来源 hook：getFormattedDateLocked() 返回 ROM 格式化好的日期字符串。
     * 相比 showSlice 读 mTitle，本方法：① 调用时机早且独立；② 跨天/语言变化必触发；
     * ③ 不依赖 mTitle 是否 VISIBLE。这里只读取返回值、不改变系统行为，把日期写入缓存
     * 并喂给存活 View。即使 showSlice hook 因 ROM 差异未命中，本 hook 也能兜底提供日期。
     */
    private fun installDateSourceHook(module: YukiModule, cl: ClassLoader) {
        val providerCls = runCatching { cl.loadClass(CLS_SLICE_PROVIDER) }.getOrNull() ?: return
        val method = runCatching {
            providerCls.getDeclaredMethod(METHOD_FORMATTED_DATE)
        }.getOrNull() ?: return
        method.isAccessible = true
        module.hook(method)
            .setId("pixel_clock_date_source")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val result = chain.proceed()
                try {
                    // ★ 热重载补采★：缓存 provider 实例，供注入新 View 后主动 pull 日期。
                    liveSliceProvider = chain.thisObject
                    if (!switchOn(module)) return@intercept result
                    val text = result as? CharSequence
                    if (!text.isNullOrEmpty()) publishDateText(text, module)
                } catch (t: Throwable) {
                    HookLog.e(module, TAG,
                        "event=pixel_clock_date_source result=fail err=${t.javaClass.simpleName}:${t.message}")
                }
                result
            }
        HookLog.i(module, TAG,
            "event=pixel_clock_install result=ok target=$CLS_SLICE_PROVIDER#$METHOD_FORMATTED_DATE")
    }

    /**
     * ★ AOD 图标权威 Hook（本轮根因修复）★
     *
     * 目标 ROM 中通知图标容器由 NotificationIconAreaController 掌管其【可见性】与【出场动画】：
     *  - onFullyHiddenChanged(boolean)：notificationsFullyHidden 变化时 → updateAodIconsVisibility(true)
     *    → show 判定；show=false 直接 setVisibility(INVISIBLE)+setTranslationY(0)，
     *      show=true 走 appearAodIcons()（setTranslationY(-d) + animate→0，200ms）。
     *  - updateAodNotificationIcons()：填充图标 child（解锁息屏/锁屏息屏两条路径都会调用）。
     *
     * 上一版只 hook KeyguardStatusView.setDarkAmount 并用 translationY 平移，存在两个致命缺陷：
     *  1) 从锁屏界面进 AOD 时 show=false → 容器被设 INVISIBLE，平移 translationY 完全无效（图标不显示）；
     *  2) show=true 时 ROM 的出场动画在 200ms 内把 translationY 拉回 0，覆盖我们的平移。
     * 这也解释了"解锁后息屏显示、锁屏界面息屏不显示"的时序差异。
     *
     * 修复：hook 这两个权威方法，放行 ROM 后用 post 断言「强制 VISIBLE + 取消 ROM 残留动画 +
     * 幂等平移」。仅当本功能开启且处于 AOD（lastAodAmountHigh）时介入，非 AOD 时把可见性交还 ROM。
     */
    private fun installIconAreaControllerHook(module: YukiModule, cl: ClassLoader) {
        val ctrlCls = runCatching { cl.loadClass(CLS_ICON_AREA_CONTROLLER) }.getOrNull()
        if (ctrlCls == null) {
            HookLog.w(module, TAG,
                "event=pixel_clock_icon_ctrl result=skip reason=controller_class_not_found")
            return
        }
        val hooked = arrayOf(false, false)
        // 可见性权威入口：每条息屏路径都会触发
        runCatching {
            val m = ctrlCls.getDeclaredMethod(METHOD_ON_FULLY_HIDDEN_CHANGED, java.lang.Boolean.TYPE)
            m.isAccessible = true
            module.hook(m)
                .setId("pixel_clock_aod_icon_visibility")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    liveIconController = chain.thisObject
                    // 参数即 notificationsFullyHidden：AOD 权威信号，先于 proceed 记录。
                    val newHidden = (chain.args.getOrNull(0) as? Boolean) ?: false
                    val wasHidden = romFullyHidden
                    // ★ AOD→锁屏 向下出场★：捕获"退出 AOD"边沿，必须在 proceed 之前记录图标
                    // 当前 AOD 位置（日期下方）。ROM 的 updateAodIconsVisibility(false) 随后会
                    // setTranslationY(0) 把它往上拉——原代码正是这里产生"错误地往上位移"。
                    // ★ 本轮修复★：去掉 `liveClock != null` 这个过苛门槛。热重载后 liveClock
                    //   companion 字段会被清空，导致捕获失败、守卫 aodIconExitAnimating 不设，
                    //   setDarkAmount 过渡帧的 restoreAodIcons() 就把仍 VISIBLE 的图标从 AOD
                    //   低位直接拉回原生高位 —— 正是"异常上移"。出场动画只依赖图标容器本身，
                    //   不依赖时钟 View，故不再拿 liveClock 当门槛。
                    var exitCaptured = false
                    if (wasHidden && !newHidden && switchOn(module)) {
                        // ★ 抽搐修复★：退出 AOD 时开启锁定窗口，覆盖 setDarkAmount 尾帧
                        // 的抖动期；窗口内 setDarkAmount 只认 romFullyHidden，不再被残留
                        // isHigh 触发反复定位/复位。时长取出场动画 200ms + 一段余量。
                        aodExitLockUntilMs = android.os.SystemClock.uptimeMillis() +
                            AOD_ICON_EXIT_DOWN_MS + 400L
                        val v = aodIcons
                        if (v != null && aodIconsBaselineCaptured) {
                            aodIconExitStartY = v.translationY
                            // 守卫先设：挡住同帧 setDarkAmount / burnIn 回调的 restore，
                            // 避免它们在 proceed 前把图标拉回原位。
                            aodIconExitAnimating = true
                            exitCaptured = true
                        }
                    }
                    // 快速重新息屏（AOD→锁屏→AOD）：出场动画可能未完成 endAction，主动取消并清标志，
                    // 否则 onAodIconsRomUpdated 的守卫会把这次进入 AOD 的对齐一起跳过。
                    if (!exitCaptured && !wasHidden && newHidden && aodIconExitAnimating) {
                        aodIcons?.animate()?.cancel()
                        aodIconExitAnimating = false
                        // 重新进 AOD：立即解除退出锁定，恢复正常定位。
                        aodExitLockUntilMs = 0L
                    }
                    romFullyHidden = newHidden
                    // 通知恢复可见（退出 AOD）时同步清掉 setDarkAmount 的旧高位，
                    // 避免 fallback 让残留的 lastAodAmountHigh 覆盖 ROM 的最新权威值。
                    if (!newHidden) lastAodAmountHigh = false
                    val original = chain.proceed()
                    if (exitCaptured) {
                        // ★ 本轮修复★：ROM 在 proceed 里同步 setTranslationY(0)+INVISIBLE，
                        // 原代码要等 animateAodIconsExitDown 的 post 下一帧才设回 startY，
                        // 中间有一帧图标停在原生高位（=向上跳变）。这里 proceed 后立即同步
                        // 把图标放回捕获到的 AOD 位置并设 VISIBLE，消除该闪烁帧，再让出场
                        // 动画从正确起点向下播放；动画内部再设一次 startY 是幂等的。
                        val v = aodIcons
                        if (v != null) {
                            v.animate().cancel()
                            v.alpha = 1f
                            if (v.visibility != android.view.View.VISIBLE) {
                                v.visibility = android.view.View.VISIBLE
                            }
                            v.translationY = aodIconExitStartY
                        }
                        // 退出 AOD：从 AOD 位置向下出场（下滑 + 淡出），不再 restore 往上跳。
                        animateAodIconsExitDown(module)
                    } else {
                        onAodIconsRomUpdated(module)
                    }
                    original
                }
            hooked[0] = true
        }.onFailure {
            HookLog.w(module, TAG,
                "event=pixel_clock_icon_ctrl result=skip method=$METHOD_ON_FULLY_HIDDEN_CHANGED " +
                    "err=${it.javaClass.simpleName}:${it.message}")
        }
        // 图标内容落点：图标 child 就位后再断言一次位置（baseX 依赖 child 布局完成）
        runCatching {
            val m = ctrlCls.getDeclaredMethod(METHOD_UPDATE_AOD_NOTIFICATION_ICONS)
            m.isAccessible = true
            module.hook(m)
                .setId("pixel_clock_aod_icon_content")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    liveIconController = chain.thisObject
                    val original = chain.proceed()
                    onAodIconsRomUpdated(module)
                    original
                }
            hooked[1] = true
        }.onFailure {
            HookLog.w(module, TAG,
                "event=pixel_clock_icon_ctrl result=skip method=$METHOD_UPDATE_AOD_NOTIFICATION_ICONS " +
                    "err=${it.javaClass.simpleName}:${it.message}")
        }
        HookLog.i(module, TAG,
            "event=pixel_clock_icon_ctrl result=ok visibility=${hooked[0]} content=${hooked[1]}")
    }

    /**
     * ROM 更新完 AOD 图标可见性/内容后调用：AOD 态强制可见并重新对齐位置；
     * 非 AOD 态把可见性与位置交还 ROM（仅还原我们施加过的平移）。
     * 用 post 延后到 ROM 的 200ms 出场动画启动之后执行，先取消残留动画再设位，避免被拉回 0。
     */
    private fun onAodIconsRomUpdated(module: YukiModule) {
        // ★ 出场动画期间不介入★：updateAodNotificationIcons / setDarkAmount 会在退出 AOD
        // 的同帧再次回调，若走 restoreAodIcons 会把向下出场动画拦腰往上拉回，方向反转。
        if (aodIconExitAnimating) return
        if (!switchOn(module) || liveClock == null) {
            restoreAodIcons()
            return
        }
        // AOD 判定：优先用 ROM 权威的 notificationsFullyHidden（覆盖锁屏息屏路径），
        // fallback 到 setDarkAmount 的 amount>0.5（覆盖过渡期逐帧）。
        val inAod = romFullyHidden || lastAodAmountHigh
        if (inAod) {
            applyAodIconPosition(module)
        } else {
            restoreAodIcons()
        }
    }

    /**
     * AOD 通知图标位置对齐（用户诉求：AOD 界面上由通知横幅变成的几个通知图标，
     * 位置对齐 COE）。用户已明确选择「只挪原生图标位置」——不自绘图标、不 suppress 原生容器，
     * 仅用 translationX/Y 平移原生 mNotificationIcons。
     *
     * 目标 ROM(AOSP11) 链路：KeyguardStatusView.setDarkAmount(float) 是 AOD 明暗入口，
     * 每次 doze 进度变化都会调用；在此缓存状态视图并在 AOD 态（amount>0.5）把
     * mNotificationIcons 平移到「自绘日期行下方、左端对齐日期行起点」——正是 COE
     * applyAodContentTarget 的图标行语义。两容器父级不同，统一走屏幕坐标换算。
     *
     * ★ 零绝对 dp：gap 取图标自身高度的相对比例；X 直接对齐日期锚点，不写死任何 px/dp。
     * ★ 非 AOD（amount<=0.5）恢复原生 translation，避免污染亮屏锁屏/通知中心。
     */
    private fun installAodIconPositionHook(module: YukiModule, cl: ClassLoader) {
        val statusCls = runCatching { cl.loadClass(CLS_STATUS_VIEW) }.getOrNull()
        val method = statusCls?.let { c ->
            runCatching {
                c.getDeclaredMethod(METHOD_SET_DARK_AMOUNT, Float::class.javaPrimitiveType)
            }.getOrNull()
        }
        if (method == null) {
            HookLog.w(module, TAG,
                "event=pixel_clock_aod_icons result=skip reason=setDarkAmount_not_found")
            return
        }
        method.isAccessible = true
        module.hook(method)
            .setId("pixel_clock_aod_icons")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
            .intercept { chain ->
                val amount = (chain.args.getOrNull(0) as? Float) ?: 0f
                liveStatusView = chain.thisObject
                // 先放行原生（写 mDarkAmount → mClockView.setDarkAmount → updateDark），
                // 保证 mNotificationIcons 的显隐/布局由 ROM 自己处理，我们只改位置。
                chain.proceed()
                try {
                    if (!switchOn(module) || liveClock == null) {
                        // 开关关闭：若曾被本功能平移过，恢复原位，避免误伤系统默认时钟。
                        restoreAodIcons()
                        return@intercept null
                    }
                    val isHigh = amount > 0.5f
                    val now = android.os.SystemClock.uptimeMillis()
                    // ★ 抽搐修复★：退出 AOD 锁定窗口内，只认 ROM 权威信号 romFullyHidden，
                    // 忽略在 0.5 阈值附近抖动的 setDarkAmount 尾帧（否则会反复
                    // applyAodIconPosition ↔ restoreAodIcons → 图标抽搐）。
                    // 重新进 AOD 时 onFullyHiddenChanged(true) 走新分支会把窗口清零。
                    val inExitLock = now < aodExitLockUntilMs && !romFullyHidden
                    val wantAod = if (inExitLock) false else (isHigh || romFullyHidden)
                    if (wantAod) {
                        // 进入 AOD 那一刻强制对齐；之后过渡期节流 ~80ms 一次。
                        // romFullyHidden 兜底：amount 尚在 0~0.5 过渡但 ROM 已判定完全隐藏时仍保持定位。
                        val entered = !lastAodAmountHigh
                        if (entered || now - lastAodAlignAtMs >= 80L) {
                            lastAodAlignAtMs = now
                            applyAodIconPosition(module)
                        }
                    } else {
                        restoreAodIcons()
                    }
                    lastAodAmountHigh = isHigh && !inExitLock
                } catch (t: Throwable) {
                    HookLog.e(module, TAG,
                        "event=pixel_clock_aod_icons result=fail err=${t.javaClass.simpleName}:${t.message}")
                }
                null
            }
        HookLog.i(module, TAG,
            "event=pixel_clock_install result=ok target=$CLS_STATUS_VIEW#$METHOD_SET_DARK_AMOUNT")
    }

    /**
     * 反射取（并缓存）AOD 通知图标容器。
     *
     * ★ 本轮根因修正★：KeyguardStatusView.mNotificationIcons 与
     * NotificationIconAreaController.mAodIcons 是【同一个 View】（都由
     * findViewById(clock_notification_icon_container) 得到）。上一版误判为"两条息屏路径
     * 落在不同实例 → 按 statusView 绑定 owner"是错误的归因，换实例对同一容器无意义。
     * 现在优先从权威 controller 的 mAodIcons 取（更能确保拿到当前活实例），
     * 失败再回退到 KeyguardStatusView.mNotificationIcons。仅在容器对象真正被系统重建时
     * 才重新解析基线，避免把 AOD 期强制设的 VISIBLE / 平移误记为原生基线。
     */
    private fun obtainAodIcons(statusView: Any?): View? = runCatching {
        // 已缓存且调用方owner一致 → 复用（含原生基线）。
        val preferredOwner = liveIconController ?: statusView
        if (aodIcons != null && aodIconsOwner === preferredOwner) {
            return@runCatching aodIcons
        }
        // 尝试从 controller 拿权威 mAodIcons。
        var v: View? = null
        var owner = preferredOwner
        val controller = liveIconController
        if (controller != null) {
            v = findFieldUpChain(controller, FIELD_AOD_ICONS)?.get(controller) as? View
        }
        // 回退：从 KeyguardStatusView.mNotificationIcons 取。
        if (v == null && statusView != null) {
            v = findFieldUpChain(statusView, FIELD_NOTIFICATION_ICONS)?.get(statusView) as? View
            owner = statusView
        }
        if (v != null) {
            // 容器对象真的变了（系统重建）：先还原旧容器再重记基线。
            if (aodIcons != null && aodIcons !== v) restoreAodIcons()
            aodIcons = v
            aodIconsOwner = owner
            aodIconsOrigTx = v.translationX
            aodIconsOrigTy = v.translationY
            aodIconsOrigVisibility = v.visibility
            aodIconsBaselineCaptured = true
            aodIconLoggedTx = Float.NaN
            aodIconLoggedTy = Float.NaN
        }
        v
    }.getOrNull()

    /** 沿类继承链向上找字段（兼容 ROM 子类覆盖），找不到返回 null。 */
    private fun findFieldUpChain(obj: Any, name: String): java.lang.reflect.Field? {
        var c: Class<*>? = obj.javaClass
        while (c != null) {
            val f = runCatching { c.getDeclaredField(name) }.getOrNull()
            if (f != null) {
                f.isAccessible = true
                return f
            }
            c = c.superclass
        }
        return null
    }

    /**
     * AOD 态：把原生通知图标容器平移到自绘日期行下方、左端对齐。
     * 用 post 延后到布局稳定后执行（setDarkAmount 可能早于 mNotificationIcons 完成布局/可见性更新）。
     */
    private fun applyAodIconPosition(module: YukiModule) {
        // ★ 出场动画期间不重定位★：退出 AOD 的 setDarkAmount 过渡帧仍可能以 isHigh=true
        // 走到这里，若此刻重新对齐到 AOD 位置会覆盖向下出场动画、方向再次反转。
        if (aodIconExitAnimating) return
        val view = obtainAodIcons(liveStatusView) ?: return
        // ★ 性能：post 去重 ★ setDarkAmount 过渡期每帧调用，同帧只保留一个待执行 Runnable，
        // 避免每次都 post 一个 getLocationOnScreen + 坐标计算任务堆叠到主线程队列。
        if (aodIconAlignPosted) return
        aodIconAlignPosted = true
        // 日期行锚点由 drawDate 每帧更新；AOD 首次进入可能尚未绘制，post 让出当前帧。
        view.post {
            aodIconAlignPosted = false
            // ★ 本轮核心修复★：先取消 ROM 残留的出场动画（appearAodIcons /
            // animateInAodIconTranslation 会在 200ms 内把 translationY 拉回 0），
            // 再强制容器可见（锁屏息屏路径 ROM show=false 会设 INVISIBLE，平移无效的根因）。
            // 注意：取消动画/设可见只在本功能开启且 AOD 态（onAodIconsRomUpdated 已判定）执行。
            view.animate().cancel()
            if (view.visibility != android.view.View.VISIBLE) {
                view.visibility = android.view.View.VISIBLE
            }
            if (view.alpha != 1f) view.alpha = 1f
            val clock = liveClock ?: return@post
            val anchor = clock.dateAnchorOnScreen() ?: return@post
            try {
                val loc = IntArray(2)
                view.getLocationOnScreen(loc)
                // ★ 幂等关键 ★：getLocationOnScreen 返回的位置【已含当前 translation】。
                // setDarkAmount 在 AOD 期间被连续调用多帧；若直接用 loc 反推平移量，
                // 第二次起 loc 已带上一次的 translation，会把图标推回原位、来回跳变，
                // 最终停在屏幕外 → 表现为"图标没显示/错位"。
                // 先减掉当前 translation 还原"无平移的固有屏幕位置"，再据此算目标平移，
                // 每帧基于同一基准，结果与调用次数无关（幂等）。
                val baseY = loc[1] - view.translationY
                // ★ 幂等基础：getLocationOnScreen 含容器当前 translationX，先减掉还原基准，
                // 每帧基于同一原点，结果与调用次数无关。
                // ★ 关键修复：X 基准取「第一个可见图标 child 的真实屏幕左端」，不是容器左端。
                // 目标 ROM 的 mNotificationIcons 是全宽(fill_parent)容器，ROM 通过 child.translationX
                // 把图标错开/居中排布；旧代码只把「容器左上角」对齐日期锚点，图标实际会落在
                // 「日期X + 容器内居中偏移」≈ 屏幕中间偏右 —— 正是用户看到的现象。
                // 以图标 child 左端为基准，才能让图标本身左端对齐日期行（COE 图标行 START 语义）。
                var baseX = loc[0].toFloat() - view.translationX // 无可见 child 时退化为容器左端
                val group = view as? android.view.ViewGroup
                if (group != null) for (i in 0 until group.childCount) {
                    val child = group.getChildAt(i)
                    if (child.visibility == android.view.View.VISIBLE) {
                        val cl = IntArray(2)
                        child.getLocationOnScreen(cl)
                        // cl[0] 含容器当前 translationX，减掉还原「容器无平移」时的图标基准；
                        // child 自身 translationX（ROM 的图标排布）保留，不破坏系统布局。
                        baseX = cl[0].toFloat() - view.translationX
                        break
                    }
                }
                // 目标左端 X = 日期行左端；目标顶部 Y = 日期行 ink 底部 + gap。
                // gap 由图标自身高度推导（COE 图标行位于信息行下方一小段），纯相对无绝对 dp。
                val gap = (view.height * 0.12f).coerceAtLeast(1f)
                val targetLeftX = anchor[0].toFloat()
                val targetTopY = anchor[1] + gap.toInt()
                val tx = targetLeftX - baseX
                val ty = targetTopY - baseY
                if (view.translationX != tx || view.translationY != ty) {
                    view.translationX = tx
                    view.translationY = ty
                }
                // 仅在位置真正变化时打日志：过渡期每帧日志字符串拼接 + IO 也是可观的开销。
                if (view.translationX != aodIconLoggedTx || view.translationY != aodIconLoggedTy) {
                    aodIconLoggedTx = view.translationX
                    aodIconLoggedTy = view.translationY
                    HookLog.d(module, TAG,
                        "event=pixel_clock_aod_icons result=align anchor=(${anchor[0]},${anchor[1]}) " +
                            "tx=${view.translationX} ty=${view.translationY}")
                }
            } catch (t: Throwable) {
                HookLog.e(module, TAG,
                    "event=pixel_clock_aod_icons result=align_fail err=${t.javaClass.simpleName}:${t.message}")
            }
        }
    }

    /** 退出 AOD / 开关关闭：把原生通知图标容器的可见性与平移还原到 ROM 基线。 */
    private fun restoreAodIcons() {
        // ★ 出场动画期间禁止复位★：退出 AOD 瞬间 setDarkAmount 会连续多帧走 else 分支调用
        // 本函数，若此刻复位会把向下出场动画打断/拉回。复位统一由动画 endAction 完成。
        if (aodIconExitAnimating) return
        restoreAodIconsNow()
    }

    /** 真正执行复位（不含动画守卫），供出场动画 endAction 直接调用。 */
    private fun restoreAodIconsNow() {
        val v = aodIcons ?: return
        if (!aodIconsBaselineCaptured) return
        v.animate().cancel()
        if (v.translationX == aodIconsOrigTx && v.translationY == aodIconsOrigTy &&
            v.alpha == 1f && v.visibility == aodIconsOrigVisibility
        ) return
        v.post {
            v.translationX = aodIconsOrigTx
            v.translationY = aodIconsOrigTy
            v.alpha = 1f
            // 可见性交还 ROM：还原到 AOD 前记录的原生态（多为 INVISIBLE）。
            if (v.visibility != aodIconsOrigVisibility) v.visibility = aodIconsOrigVisibility
        }
    }

    /**
     * ★ AOD→锁屏 通知图标向下出场动画（本轮方向修复）★
     *
     * 用户现象：从 AOD 点亮到锁屏时，通知图标"原本要往下位移，却错误地往上位移"。
     * 根因：AOD 态图标被平移到日期行下方（translationY 为大正值，靠屏幕下部）。退出 AOD 时
     * 原生 updateAodIconsVisibility(false) 走 cond_7 → setTranslationY(0)+setVisibility(INVISIBLE)，
     * 加上我们的 restoreAodIcons() 复位到 origTy(≈0)——两者都把图标从"下方"拉回"顶部"，方向反转。
     *
     * 修复：退出 AOD 边沿处（proceed 之前）捕获图标当前 AOD 位置 [aodIconExitStartY]，
     * 放行 ROM 后用属性动画让图标从该位置【向下】继续位移一小段并淡出——即"往下位移"的出场语义，
     * 与 AOD 出现时"从上往下滑入"（appearAodIcons: -translation→0）方向一致、连贯。
     *
     * 全程零绝对 dp：出场位移量 = 图标容器自身高度的相对比例；动画结束复位到 ROM 基线。
     * 位移 / 时长仅用无量纲比例与 View 实测高度推导。
     */
    private fun animateAodIconsExitDown(module: YukiModule) {
        val v = aodIcons
        if (v == null || !aodIconsBaselineCaptured) {
            aodIconExitAnimating = false
            return
        }
        val startY = aodIconExitStartY
        v.post {
            try {
                // 取消 ROM 在 proceed 里施加的 setTranslationY(0) 瞬时值与残留出场动画，
                // 把图标重新放回捕获到的 AOD 位置作为起点。
                v.animate().cancel()
                v.alpha = 1f
                if (v.visibility != android.view.View.VISIBLE) {
                    v.visibility = android.view.View.VISIBLE
                }
                v.translationY = startY

                // 向下位移：相对图标自身高度取一小段（COE 里图标向下滑出让位给通知横幅）。
                val downDelta = (v.height.toFloat() * AOD_ICON_EXIT_DOWN_RATIO)
                    .coerceAtLeast(1f)
                val targetY = startY + downDelta
                v.animate()
                    .translationY(targetY)
                    .alpha(0f)
                    .setDuration(AOD_ICON_EXIT_DOWN_MS)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .withEndAction {
                        // 若此刻又重新进入 AOD（快速息屏），清标志交给 applyAodIconPosition 重新对齐。
                        if (romFullyHidden || lastAodAmountHigh) {
                            aodIconExitAnimating = false
                        } else {
                            // ★ 本轮修复★：出场完成后保持隐藏，绝不调用 restoreAodIconsNow()。
                            // 后者会把图标复位到原生高位（≈屏幕上部）+ 强制 alpha=1；若原生基线
                            // visibility 恰为 VISIBLE（AOD 态捕获基线时可能被污染），图标会在
                            // 动画结束瞬间于屏幕上部重新显现 —— 正是用户看到的"上移"终点。
                            // AOD 图标容器在亮屏锁屏态本就应隐藏；translation 在 alpha=0/
                            // INVISIBLE 下静默复位到基线（用户看不到跳变），供下次进 AOD 用
                            // 干净起点。下次进入 AOD 时 applyAodIconPosition 会重新设 VISIBLE。
                            v.alpha = 0f
                            v.visibility = android.view.View.INVISIBLE
                            v.translationX = aodIconsOrigTx
                            v.translationY = aodIconsOrigTy
                            aodIconExitAnimating = false
                            HookLog.d(module, TAG,
                                "event=pixel_clock_aod_icon_exit result=hidden reason=exit_done")
                        }
                    }
                    .start()
                HookLog.d(module, TAG,
                    "event=pixel_clock_aod_icon_exit result=down startY=$startY targetY=$targetY " +
                        "h=${v.height}")
            } catch (t: Throwable) {
                aodIconExitAnimating = false
                HookLog.w(module, TAG,
                    "event=pixel_clock_aod_icon_exit result=fail err=${t.javaClass.simpleName}:${t.message}")
            }
        }
    }

    /**
     * AOD 充电信息 title 的防烧屏位移：hook KeyguardIndicationTextView#switchIndication，
     * 在文字更新时缓存 TextView 实例（WeakReference 避免泄漏），并立即施加当前位移。
     * 与 COE 一致：充电 title 与时钟共用同一份 burnIn 偏移。仅在 pixel 时钟开启时生效。
     */
    private fun installChargeTitleHook(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_INDICATION_TEXT_VIEW) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=pixel_clock_charge_title result=skip reason=class_not_found cls=$CLS_INDICATION_TEXT_VIEW")
            return
        }
        var installed = false
        for (m in cls.declaredMethods) {
            if (m.name != METHOD_SWITCH_INDICATION || m.parameterTypes.size != 1) continue
            if (m.parameterTypes[0] != CharSequence::class.java) continue
            runCatching {
                m.isAccessible = true
                module.hook(m)
                    .setId("pixel_clock_charge_title")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        val view = chain.thisObject as? View
                        if (view != null) {
                            val changed = chargeTitleRef?.get() !== view
                            chargeTitleRef = java.lang.ref.WeakReference(view)
                            if (changed) {
                                // 新实例：重新记录原生 translation 基线。
                                chargeTitleOrigTx = view.translationX
                                chargeTitleOrigTy = view.translationY
                                chargeTitleBaselineCaptured = true
                                // 新实例尚未被我们施加偏移：offset 归零，勿把原生 translation 当成 offset
                                chargeTitleCurrentOffsetX = 0f
                                chargeTitleCurrentOffsetY = 0f
                            }
                            // 仅 pixel 时钟开启时施加同步位移；关闭则确保还原。
                            if (switchOn(module)) {
                                val clock = liveClock
                                if (clock != null) {
                                    applyChargeTitleBurnIn(
                                        clock.currentBurnInX(), clock.currentBurnInY()
                                    )
                                }
                            } else {
                                restoreChargeTitle()
                            }
                        }
                        chain.proceed()
                    }
                installed = true
            }.onFailure {
                HookLog.w(module, TAG,
                    "event=pixel_clock_charge_title result=fail err=${it.javaClass.simpleName}:${it.message}")
            }
        }
        HookLog.i(module, TAG, "event=pixel_clock_charge_title result=ok hooked=$installed")
    }

    /**
     * 把防烧屏偏移施加到 ROM 充电信息 title（与时钟同源的像素偏移）。
     * 由 PixelClockView.setBurnInOffsetListener 回调驱动（UI 线程），也在 switchIndication 时补一次。
     * 幂等：偏移未变则不 post；位移基于记录的原生基线，避免累积。
     */
    private fun applyChargeTitleBurnIn(dx: Float, dy: Float) {
        val view = chargeTitleRef?.get() ?: return
        if (!chargeTitleBaselineCaptured) return
        if (dx == chargeTitleCurrentOffsetX && dy == chargeTitleCurrentOffsetY) return
        chargeTitleCurrentOffsetX = dx
        chargeTitleCurrentOffsetY = dy
        view.post {
            view.translationX = chargeTitleOrigTx + dx
            view.translationY = chargeTitleOrigTy + dy
        }
    }

    /** pixel 时钟关闭 / 退出 AOD：把充电 title translation 还原到 ROM 基线。 */
    private fun restoreChargeTitle() {
        val view = chargeTitleRef?.get() ?: return
        if (!chargeTitleBaselineCaptured) return
        if (chargeTitleCurrentOffsetX == 0f && chargeTitleCurrentOffsetY == 0f) return
        chargeTitleCurrentOffsetX = 0f
        chargeTitleCurrentOffsetY = 0f
        view.post {
            view.translationX = chargeTitleOrigTx
            view.translationY = chargeTitleOrigTy
        }
    }

    /**
     * 发布 ROM 日期：先写静态缓存（供 View 创建时回填），再喂给当前存活 View。
     * 注意仅更新文字、不在这里隐藏控件（隐藏由 showSlice hook 负责）。
     */
    private fun publishDateText(text: CharSequence, module: YukiModule) {
        val s = text.toString()
        if (s == cachedDateText && liveClock?.currentDateText() == s) return
        cachedDateText = s
        liveClock?.post { liveClock?.setDateText(s) }
        HookLog.d(module, TAG, "event=pixel_clock_date result=publish text=$s")
    }

    /**
     * ROM mTitle 行（有媒体时为歌曲名）默认不显示。
     *
     * 用户已删除「显示歌曲信息」开关：无论有无媒体，这行一律 GONE 并清除位移。
     * 理由：① 我们的自绘行已画纯日期，ROM 这行留着会重复；
     *      ② 它有媒体时是歌曲名，用户明确要求不显示。
     * 清 translationY 是为抹掉旧版本开启媒体时可能残留的位移，避免污染系统默认布局。
     */
    private fun hideRomTitleRow(title: android.widget.TextView) {
        title.visibility = View.GONE
        title.translationY = 0f
    }

    /**
     * 形变帧回调：让通知 padding 跟随时钟收缩平滑变化（不触碰通知横幅本身）。
     *
     * 双保险：
     *  ① 触发系统重算 positionClockAndNotifications → 产生新 raw padding → 经
     *     [installIntrinsicPaddingHook] 按当前形变进度压缩；
     *  ② 若系统实例暂不可用，直接用缓存 raw × 当前 scale 主动写回 setIntrinsicPadding。
     * selfWriting 标志确保主动写回不再被 hook 二次压缩。
     */
    private fun requestNotificationReposition() {
        val clock = liveClock ?: return
        // ★ 卡顿 + 收起重置滚动 双重根因修复 ★
        // 此前形变动画每一帧都反射调用 positionClockAndNotifications()，它是通知面板的
        // 【完整位置重排入口】——每帧触发整棵通知栈 measure/layout（过渡期 ~33 帧）
        // 是严重卡顿主因；更致命的是：从通知中心上滑收起、手指松开时若形变仍在进行，
        // 该重排会重置滚动容器的 fling/scroll 状态 → 面板被重新展开（用户实测新 bug）。
        // padding 压缩已由 installIntrinsicPaddingHook / installUpdateTopPaddingHook
        // 在系统自身重排链路中按当前形变进度拦截写入，此处【不再主动触发完整重排】，
        // 只做轻量的 padding 直写（下面），既保留通知跟随，又不碰滚动容器状态。
        val scroller = liveStackScroller ?: return
        val scale = clock.notificationPaddingScale()
        // ★ 卡顿优化：形变帧 padding 直写节流 ★
        // sceneAnimator 每帧（~33 帧）都会回调；但两次反射写 padding + 触发通知栈布局
        // 是主线程开销。仅当 scale 变化 ≥0.01 且与上次写入间隔 ≥16ms 才真正写，
        // 稳态（scale 不再变）零写入。形变动画结束后 onAnimationEnd 仍会再调一次确保收敛。
        val nowMs = android.os.SystemClock.uptimeMillis()
        if (kotlin.math.abs(scale - lastWrittenScale) < 0.01f &&
            nowMs - lastPaddingWriteAtMs < 32L) return
        lastWrittenScale = scale
        lastPaddingWriteAtMs = nowMs
        // 线A：intrinsicPadding（影响内容高度/动画起点等，保留原有双保险）。
        val rawIntrinsic = rawIntrinsicPadding
        if (rawIntrinsic >= 0) {
            val adjusted = (rawIntrinsic * scale).toInt().coerceAtLeast(0)
            runCatching {
                val m = scroller.javaClass.getDeclaredMethod(
                    METHOD_SET_INTRINSIC_PADDING, Int::class.javaPrimitiveType)
                m.isAccessible = true
                selfWriting = true
                try {
                    m.invoke(scroller, adjusted)
                } finally {
                    selfWriting = false
                }
            }.onFailure {
                hookModule?.let { m -> HookLog.d(m, TAG,
                    "event=pixel_clock_padding_self result=fail err=${it.javaClass.simpleName}") }
            }
        }
        // 线B：qs topPadding → mTopPadding → AmbientState（★ 通知真正起点 ★）。
        val rawQs = rawQsTopPadding
        if (rawQs >= 0f) {
            runCatching {
                val m = scroller.javaClass.getDeclaredMethod(
                    METHOD_UPDATE_TOP_PADDING,
                    Float::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                )
                m.isAccessible = true
                selfWriting = true
                try {
                    m.invoke(scroller, rawQs * scale, false)
                } finally {
                    selfWriting = false
                }
            }.onFailure {
                hookModule?.let { m -> HookLog.d(m, TAG,
                    "event=pixel_clock_qs_padding_self result=fail err=${it.javaClass.simpleName}") }
            }
        }
    }

    /** 缓存优先（含广播推送）、远程偏好兜底地读取布尔配置（与其余 SystemUI hook 同口径）。 */
    private fun readBool(module: YukiModule, key: String, def: Boolean): Boolean {
        if (HookConfigCache.contains(key)) return HookConfigCache.getBoolean(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getBoolean(key, def)
        }.getOrDefault(def)
    }

    private fun readInt(module: YukiModule, key: String, def: Int): Int {
        if (HookConfigCache.contains(key)) return HookConfigCache.getInt(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getInt(key, def)
        }.getOrDefault(def)
    }

    private fun switchOn(module: YukiModule): Boolean =
        readBool(module, NevisConfig.KEY_MASTER_SWITCH, true) &&
            readBool(module, NevisConfig.KEY_PIXEL_CLOCK, false)

    /** 时钟淡出动画是否生效：总开关 + Pixel 时钟 + 淡出开关三者同时打开。 */
    private fun fadeOutOn(module: YukiModule): Boolean =
        switchOn(module) && readBool(module, NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT, false)

    /** 淡出倍率（0~100，100=1.00x）。0 表示立即消失。 */
    private fun fadeOutScale(module: YukiModule): Int =
        readInt(module, NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT_SCALE, 100).coerceIn(0, 100)

    /**
     * 解析全体锁屏控件根容器（StatusBarKeyguardViewManager.mContainer，ViewGroup）。
     *  ① 优先复用 registerStatusBar 缓存的弱引用；
     *  ② 缓存为空（hook 安装晚于 registerStatusBar / 热重载清了静态字段）时，
     *     直接从当前宿主实例反射 mContainer 并回填缓存，避免功能静默失效。
     */
    private fun resolveKeyguardRoot(host: Any?): View? {
        keyguardRoot?.get()?.let { return it }
        if (host == null) return null
        var cls: Class<*>? = host.javaClass
        while (cls != null) {
            val field = runCatching { cls.getDeclaredField("mContainer") }.getOrNull()
            if (field != null) {
                field.isAccessible = true
                val v = runCatching { field.get(host) as? View }.getOrNull()
                if (v != null) {
                    keyguardRoot = java.lang.ref.WeakReference(v)
                    return v
                }
            }
            cls = cls.superclass
        }
        return null
    }

    private fun appContext(module: YukiModule): Context? = runCatching {
        Class.forName("android.app.ActivityThread")
            .getDeclaredMethod("currentApplication").invoke(null) as? Application
    }.getOrNull()

    /**
     * 反射读取 KeyguardClockSwitch.mStatusBarState：
     *  0=NORMAL(解锁后通知中心)、1=KEYGUARD(锁屏)、2=SHADE(锁屏下拉)。
     * 用于判断形变 View 是否该显示——NORMAL 绝不能显示，否则泄漏到通知中心。
     */
    private fun statusBarState(clockSwitch: Any?): Int = runCatching {
        val f = clockSwitch?.javaClass?.getDeclaredField("mStatusBarState")
        f?.isAccessible = true
        f?.get(clockSwitch) as? Int ?: -1
    }.getOrDefault(-1)

    /**
     * 取（或首次创建）代理。代理与形变 View 只创建一次：
     * setClockPlugin() 在锁屏初始化时仅调用一次，重建代理也不会被重新装进容器；
     * 风格/场景切换走 [onStyleChanged] / [onSceneChanged] 让存活 View 直接更新，无需重启 SystemUI。
     */
    @Synchronized
    private fun proxyFor(ctx: Context, pluginInterface: Class<*>, module: YukiModule): Any {
        cachedProxy?.let { return it }
        val style = readInt(module, NevisConfig.KEY_PIXEL_CLOCK_STYLE, 0).coerceIn(0, 1)
        val pxStyle = PixelClockView.styleOf(style)
        val clock = PixelClockView.create(ctx, pxStyle)
        // ★ 取色链路对齐 QS「莫奈取色优化」：注入种子源配置，让 View 按 QS 同款口径解析
        //   （ROM 读系统已生效的 system_accent1_600，避免直接读壁纸导致取色慢一拍）。
        clock.setSeedSource(
            readInt(module, NevisConfig.KEY_SEED_SOURCE, NevisConfig.SEED_SOURCE_ROM),
            readInt(module, NevisConfig.KEY_CUSTOM_SEED, NevisConfig.DEFAULT_SEED),
        )
        // ★ AOD 防烧屏同步★：时钟每分钟轮换位移时，把同一偏移施加到 ROM 状态区
        // 充电信息 title（KeyguardIndicationTextView）——COE 的 batteryView 正是与时钟
        // 共用 burnInX/Y。回调运行在主线程（timeTick/setDarkAmount 均在 UI 线程）。
        clock.setBurnInOffsetListener { dx, dy ->
            applyChargeTitleBurnIn(dx, dy)
            // ★ AOD 防烧屏：通知图标也跟随同一位移★
            // 日期锚点（dateAnchorOnScreen）已含 burnInX/Y，图标对齐就是对齐到该锚点。
            // 但锚点要等本帧重绘（timeTick 末尾 invalidate）后才刷新，故这里双重 post 把
            // 对齐推到重绘之后，确保图标拿到新锚点、与日期一起做「上下左右」四向位移。
            // onAodIconsRomUpdated 内部判定 AOD 态：亮屏归零回调会走 restoreAodIcons，无害。
            aodIcons?.post { aodIcons?.post { onAodIconsRomUpdated(module) } }
        }
        // 壁纸变化常伴随系统主题色重算：挂载监听仅作「触发重读系统 accent」的信号，
        // 取色本身跟随系统主题色（resolveSeed 读 accent1_600），绝不读壁纸色。
        clock.attachWallpaperListener()
        // ★ 色调同步链路与 QS 完全同构：不再用定时器补读。种子重读挂在时钟 onDraw 的
        //   syncSeedLikeQs（事件驱动 + 2s TTL + 变更检测，对齐 QS 的 paletteForGate），
        //   只要时钟在绘制，系统色一生效（动态壁纸 Monet 跑完）就自动追上。
        // 形变每帧请求系统重算通知位置：容器占位随 sceneProgress 收缩/恢复，
        // 下方通知容器平滑上移/复位（用户诉求：不 hook 通知横幅本身）。
        clock.setSceneProgressListener {
            requestNotificationReposition()
            // ★ AOD 形变帧同步重定位通知图标★
            // AOD 稳态下通知到来会触发 LARGE→COMPACT 形变（550ms），形变期间日期锚点逐帧变化；
            // 此前形变帧只重算通知 padding，AOD 图标停留在旧（展开态 LARGE）锚点，
            // 视觉上被展开态大钟顶在下方且不对位——正是"来通知时图标没位移到正确位置"。
            // 这里在 AOD 态逐帧重新对齐，让图标跟随形变平滑移到 COMPACT 小钟下方正确位置。
            // 出场动画期间 applyAodIconPosition 内部有 aodIconExitAnimating 守卫，不会干扰退场。
            if (romFullyHidden || lastAodAmountHigh) applyAodIconPosition(module)
        }
        // 回填已缓存的 ROM 日期（showSlice/日期源 hook 早于 View 创建）：修复时序导致的空日期。
        if (cachedDateText.isNotEmpty()) clock.setDateText(cachedDateText)
        val handler = ClockPluginHandler(pluginInterface.classLoader ?: ctx.classLoader, clock, ctx)
        val proxy = Proxy.newProxyInstance(pluginInterface.classLoader, arrayOf(pluginInterface), handler)
        cachedProxy = proxy
        liveClock = clock
        currentStyle = style
        HookLog.i(module, TAG, "event=pixel_clock_proxy result=created style=$style")
        return proxy
    }

    /**
     * ★ 热重载 / 开关即时自愈★
     *
     * 背景：本 hook 是「初始化期注入型」——形变 View 只在锁屏初始化时 setClockPlugin 被调
     * 才创建并挂进 mBigClockContainer。开关从关→开后再热重载，框架只重装 hook 代码、不杀
     * SystemUI 进程，setClockPlugin 不会再被系统调一次，导致 proxyFor 永不执行、View 永不
     * 注入；必须重启作用域（杀进程重新初始化锁屏）才生效。
     *
     * 本方法由宿主 KeyguardClockSwitch 的高频方法（状态/AOD/通知切换）回调触发：
     *  - 开关开、View 缺失 → 反射重调 setClockPlugin(proxy)，让系统走原生 addBigClock 流程
     *    把形变 View 挂进容器（含 preferredY / getView 占位等完整链路），无需重启进程；
     *  - 开关关、View 仍在 → 反射重调 setClockPlugin(originalPlugin) 让系统恢复默认钟。
     * selfHealing 标志防止反射调用重入这三个 hook 造成递归。
     */
    private fun ensureInjected(module: YukiModule, clockSwitch: Any?, reason: String) {
        if (clockSwitch == null || selfHealing) return
        // ★ 热重载自愈①：热重载会重建模块类、清空所有 companion 静态字段（含
        //   liveClockSwitch），但 SystemUI 进程与 View 树不重建。任何宿主 hook 进来
        //   都重新捕获宿主，否则 onSwitchChanged / onStyleChanged 因 liveClockSwitch==null
        //   直接放弃，关闭开关后永远不去恢复默认钟。
        liveClockSwitch = clockSwitch
        val on = switchOn(module)
        // ★ 热重载自愈②：不能只看静态字段判断"是否已注入"。热重载后 liveClock/cachedProxy
        //   被重置为 null，但上一次注入的形变 View 仍挂在 mBigClockContainer 里。
        //   旧代码 hasLive 只看静态字段 → 关时误判"无注入"而早退（默认钟保持 GONE→屏幕空白），
        //   开时误判"无注入"却又不认领容器里的旧 View（旧 View 属旧 ClassLoader，新代码驱动不了）。
        //   故改为实测容器：ownedLive=新代码持有的活 View，containerHasOurs=容器里残留的形变 View。
        val ownedLive = liveClock != null && cachedProxy != null
        val containerHasOurs = findInjectedView(clockSwitch) != null
        val hasLive = ownedLive || containerHasOurs
        // pendingRestore：开关变化广播到达时宿主暂缺，强制走一次对齐（跳过下面两条早退）。
        val force = pendingRestore
        if (!force) {
            if (on && ownedLive) return   // 开且新代码持有活 View：状态一致
            if (!on && !hasLive) return   // 关且确实从无注入：无需恢复
        }
        // 前置条件就绪、确实要执行对齐了才清强制标志，避免接口未就绪时丢失这次机会。
        if (force) pendingRestore = false

        // ★ 实时推导 plugin 接口 Class★：热重载后 companion 缓存可能被清空，
        // 改从宿主 setClockPlugin 的方法签名推导并回写缓存，稳定可靠。
        var pif = cachedPluginInterface
        if (pif == null) {
            pif = runCatching {
                clockSwitch.javaClass.declaredMethods.firstOrNull {
                    it.name == METHOD_SET_CLOCK_PLUGIN && it.parameterTypes.size == 1
                }?.parameterTypes?.get(0)
            }.getOrNull()
            if (pif != null) cachedPluginInterface = pif
        }

        if (!on) {
            // ★ 关闭：自包含恢复默认钟★。setClockPlugin(original) 是最佳努力（原生会走
            // cond_4 把 mClockView/mClockViewBold 恢复 VISIBLE），但热重载后这条链路可能因
            // pif / method / original 缺失而整条失效。故再加两个不依赖原生链路的保底：
            // clearInjectedViews 摘掉残留形变钟 + forceNativeClockVisible 直接把系统默认钟
            // View 强制设回 VISIBLE。三步任一成功都能避免"关闭后屏幕空白"。
            selfHealing = true
            try {
                if (pif != null) {
                    runCatching {
                        val setMethod = clockSwitch.javaClass.getDeclaredMethod(METHOD_SET_CLOCK_PLUGIN, pif)
                        setMethod.isAccessible = true
                        val args = arrayOfNulls<Any>(1)
                        args[0] = originalPlugin
                        setMethod.invoke(clockSwitch, *args)
                    }.onFailure {
                        HookLog.d(module, TAG,
                            "event=pixel_clock_selfheal restore_fallback reason=$reason err=${it.javaClass.simpleName}")
                    }
                }
                clearInjectedViews(clockSwitch)
                forceNativeClockVisible(clockSwitch)
                liveClock?.detachFromParent()
                liveClock = null
                cachedProxy = null
                // 允许下次开→关周期重新捕获系统原始 plugin（防止系统换了 plugin 实例）。
                originalPluginCaptured = false
                // 让原生按当前 state 归位大钟容器显隐，消除我们之前强制的残留状态。
                runCatching {
                    val vis = clockSwitch.javaClass.getDeclaredMethod(
                        METHOD_UPDATE_BIG_CLOCK_VISIBILITY)
                    vis.isAccessible = true
                    vis.invoke(clockSwitch)
                }
            } catch (t: Throwable) {
                HookLog.w(module, TAG,
                    "event=pixel_clock_selfheal result=fail reason=$reason err=${t.javaClass.simpleName}:${t.message}")
            } finally {
                selfHealing = false
            }
            HookLog.i(module, TAG,
                "event=pixel_clock_selfheal result=restore reason=$reason null=${originalPlugin == null}")
            return
        }

        // 开启：走原生 setClockPlugin(proxy) 完整链路挂上形变 View，无需重启进程。
        val usePif = pif ?: return
        val ctx = appContext(module) ?: return
        val setMethod = runCatching {
            clockSwitch.javaClass.getDeclaredMethod(METHOD_SET_CLOCK_PLUGIN, usePif)
        }.getOrNull() ?: return
        selfHealing = true
        try {
            setMethod.isAccessible = true
            // ★先清残留★：热重载可能留下旧 ClassLoader 的形变 View，新代码无法驱动它，
            // 留着会与即将注入的新 View 重叠。
            clearInjectedViews(clockSwitch)
            val proxy = proxyFor(ctx, usePif, module)
            setMethod.invoke(clockSwitch, proxy)
            // 注入后立即让容器可见并按当前状态校正（onSceneChanged 依赖通知可见性）。
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val s = statusBarState(clockSwitch)
                setBigClockContainerVisible(clockSwitch, s == 1 || s == 2)
                if (liveHasNotifications) onSceneChanged(module, true, clockSwitch)
                // ★ 热重载状态补采★：新 View 注入后主动 pull 日期/形变/mTitle 三项状态，
                // 修复"时钟显示了但日期、容器位移、mTitle 没更新"。延迟到下一帧消息，
                // 给 system_server 完成 setClockPlugin 后的 View 树挂载留出时间。
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    resyncLiveState(module, clockSwitch)
                }
            }
            HookLog.i(module, TAG,
                "event=pixel_clock_selfheal result=inject reason=$reason state=${statusBarState(clockSwitch)}")
        } catch (t: Throwable) {
            HookLog.w(module, TAG,
                "event=pixel_clock_selfheal result=fail reason=$reason err=${t.javaClass.simpleName}:${t.message}")
        } finally {
            selfHealing = false
        }
    }

    /**
     * 通知可见性变化回调：驱动形变 View 在 LARGE 田字格 / COMPACT 左上单行之间形变。
     *
     * 注意：AOSP setHasVisibleNotifications(true) 内部会 beginDelayedTransition(Fade) +
     * updateBigClockAlpha() 把 mBigClockContainer 淡出甚至 setVisibility(GONE)。我们的形变
     * View 就挂在这个容器里，一旦 GONE 就整个消失。故这里 post 一个任务强制把容器恢复为
     * VISIBLE / alpha=1（此时系统的 Fade 动画已排程，post 到队尾在其后执行）。
     */
    fun onSceneChanged(module: YukiModule, hasNotifications: Boolean, clockSwitch: Any? = null) {
        liveHasNotifications = hasNotifications
        val clock = liveClock ?: return
        // ★ 透出回归修复★：state 必须在 post【执行时】读取，不能在调度时读。
        // 解锁过渡期 mStatusBarState 会由 1/2 变为 0；旧代码在调度时读到 1/2、并把
        // keepVisible 缓存下来，post 延迟执行时 state 早已变 0，仍旧把容器设回 VISIBLE
        // → 时钟透出到通知中心。改为 post 内重读最新 state，严格只锁屏态显示。
        // state 读不到(-1)时保守隐藏，宁可短暂不显示也绝不透出到通知中心。
        clock.post {
            clock.setHasNotifications(hasNotifications)
            if (clockSwitch == null) return@post
            val stateNow = statusBarState(clockSwitch)
            setBigClockContainerVisible(clockSwitch, stateNow == 1 || stateNow == 2)
        }
        if (hasNotifications) HookLog.i(module, TAG, "event=pixel_clock_scene result=ok has=true")
    }

    /**
     * ★★ 热重载状态补采（本轮核心修复）★★
     *
     * YukiHook MANUAL 热重载只重建 Hook 类（清空本 object 全部 @Volatile 静态缓存），
     * 不重启 SystemUI、不重建 View 树。原实现里有三项状态靠【低频系统回调喂入】，
     * 热重载后这些回调在静止锁屏上不再发生，导致新注入的形变 View 缺状态：
     *  ① 日期        ← getFormattedDateLocked / showSlice（跨天、语言变化才触发）
     *  ② 形变场景    ← setHasVisibleNotifications（通知可见性变化才触发）
     *  ③ ROM mTitle  ← showSlice（slice 刷新才触发，负责隐藏原生歌曲名/日期行）
     * 时钟数字因 View 按 currentTimeMillis 自绘 + 每分钟 onTimeTick 才得以正常显示。
     *
     * 修复：注入新 View 后主动从【存活的 ROM 实例】pull 这些状态回填，不再干等回调。
     * 全部反射读取 + try 包裹，任何 ROM 差异都不会影响已注入的时钟本体。
     *
     * ★ 本轮扩展★：新增通知位置链路（④）与日期源（①增强）的补采。热重载清空
     * liveStackScroller / rawIntrinsicPadding / rawQsTopPadding / liveSliceProvider，
     * 而 setIntrinsicPadding / updateTopPadding / getFormattedDateLocked 都是低频 hook，
     * 静止锁屏不再触发 → 形变帧写不回 padding、日期源 pull 不到，表现为
     * 「时钟样式恢复了，但通知横幅和日期与时钟不同步」。
     */
    private fun resyncLiveState(module: YukiModule, clockSwitch: Any?) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastResyncAtMs < 500L) return
        lastResyncAtMs = now
        val clock = liveClock ?: return
        if (!switchOn(module)) return

        val state = statusBarState(clockSwitch)
        var dateOk = false
        var sceneOk = false
        var titleOk = false
        var padOk = false

        // ★④ 通知位置链路状态补采（本轮核心）★
        // 热重载清空 liveStackScroller / rawIntrinsicPadding / rawQsTopPadding，
        // 而这三个值只由低频 hook（setIntrinsicPadding / updateTopPadding）在通知布局
        // 变化时写入，静止锁屏上根本不会再触发 → 形变帧 requestNotificationReposition
        // 里 `liveStackScroller ?: return` 直接早退，通知横幅停在旧位置，与时钟形变不同步。
        // 这里从存活 View 树重新定位通知栈实例，并主动请求系统重算一次 padding，
        // 让 installIntrinsicPaddingHook / installUpdateTopPaddingHook 补采到正确的 raw 基准。
        runCatching {
            if (liveStackScroller == null) {
                findViewByClassName("NotificationStackScrollLayout")?.let {
                    liveStackScroller = it
                }
            }
            val scroller = liveStackScroller
            if (scroller != null) {
                // 触发系统按当前形变进度重算一次：hook 拦截 setIntrinsicPadding /
                // updateTopPadding 时会刷新 raw 基准并写入压缩值，通知横幅随之归位。
                val recompute = runCatching {
                    scroller.javaClass.getDeclaredMethod("requestScrollerTopPaddingUpdate")
                }.getOrNull()
                recompute?.isAccessible = true
                recompute?.invoke(scroller)
                // 兜底：只要 raw 基准仍无效（ROM 无上述方法、或重算链路没经过 padding hook）
                // 就从当前 padding 反推原始基准。当前值可能已被热重载前的形变压缩过
                // （COMPACT 态），必须除以当前 scale 还原，否则把压缩值当 raw 再乘 scale
                // 会指数衰减到 0（通知抽搐并跑到屏幕顶端）。hook 已刷新为正值时跳过，避免覆盖。
                if (rawIntrinsicPadding < 0 || rawQsTopPadding < 0f) {
                    val scale = clock.notificationPaddingScale().coerceAtLeast(0.01f)
                    val intrinsic = findFieldUpChain(scroller, "mIntrinsicPadding")?.get(scroller) as? Int
                    if (intrinsic != null && intrinsic >= 0) rawIntrinsicPadding = (intrinsic / scale).toInt()
                    val top = findFieldUpChain(scroller, "mTopPadding")?.get(scroller) as? Int
                    if (top != null && top >= 0) rawQsTopPadding = top / scale
                    // 反推完基准再主动写回一次，让通知横幅立即归位。
                    requestNotificationReposition()
                }
                padOk = true
            }
        }.onFailure {
            HookLog.d(module, TAG, "event=pixel_clock_resync padding result=fail err=${it.javaClass.simpleName}")
        }

        // ① 日期：优先从缓存的 provider 主动 pull；provider 丢失则从 View 树找 SliceView 的 mTitle。
        //    注意 mTitle 有媒体时是歌曲名——仅当它看起来是日期（非空）时兜底，且用户已要求
        //    隐藏歌曲行，故 mTitle 兜底只作最后手段；权威源始终是 getFormattedDateLocked。
        runCatching {
            // ★ 热重载补采★：liveSliceProvider 被清空，且 getFormattedDateLocked 是低频
            // hook（跨天/语言变化才触发），静止锁屏不会再喂入。从存活的 KeyguardSliceView
            // 反射定位 provider 实例并回填缓存，恢复权威日期 pull 通道。
            if (liveSliceProvider == null) {
                findViewByClassName("KeyguardSliceView")?.let { sv ->
                    locateSliceProvider(sv)?.let { liveSliceProvider = it }
                }
            }
            var txt: CharSequence? = null
            val provider = liveSliceProvider
            if (provider != null) {
                val m = provider.javaClass.getDeclaredMethod(METHOD_FORMATTED_DATE)
                m.isAccessible = true
                txt = m.invoke(provider) as? CharSequence
            }
            if (txt.isNullOrEmpty()) {
                findViewByClassName("KeyguardSliceView")?.let { sv ->
                    val f = findFieldUpChain(sv, "mTitle")
                    f?.isAccessible = true
                    val tv = f?.get(sv) as? android.widget.TextView
                    val t = tv?.text
                    // 排除明显的歌曲名/媒体态：mTitle 兜底仅接受非空文本，交给 publishDateText 去重。
                    if (!t.isNullOrEmpty()) txt = t
                }
            }
            txt?.let { nonNullTxt ->
                if (nonNullTxt.isNotEmpty()) {
                    publishDateText(nonNullTxt, module)
                    dateOk = true
                }
            }
        }.onFailure {
            HookLog.d(module, TAG, "event=pixel_clock_resync date result=fail err=${it.javaClass.simpleName}")
        }

        // ② 形变场景：从 clockSwitch 读 mHasVisibleNotifications 实时值，驱动 LARGE↔COMPACT 形变。
        //    这同时连带动效帧回调 requestNotificationReposition → padding 重新压缩。
        runCatching {
            if (clockSwitch != null) {
                val f = findFieldUpChain(clockSwitch, "mHasVisibleNotifications")
                f?.isAccessible = true
                val has = f?.get(clockSwitch) as? Boolean
                if (has != null) {
                    liveHasNotifications = has
                    onSceneChanged(module, has, clockSwitch)
                    sceneOk = true
                }
            }
        }.onFailure {
            HookLog.d(module, TAG, "event=pixel_clock_resync scene result=fail err=${it.javaClass.simpleName}")
        }

        // ③ ROM mTitle 行：仅在锁屏/下拉态重新隐藏（与 showSlice hook 判定一致），
        //    解锁后的通知中心放行原生显示。
        if (state == 1 || state == 2 || state == -1) {
            runCatching {
                findViewByClassName("KeyguardSliceView")?.let { sv ->
                    val f = findFieldUpChain(sv, "mTitle")
                    f?.isAccessible = true
                    val tv = f?.get(sv) as? android.widget.TextView
                    if (tv != null) {
                        hideRomTitleRow(tv)
                        titleOk = true
                    }
                }
            }.onFailure {
                HookLog.d(module, TAG, "event=pixel_clock_resync title result=fail err=${it.javaClass.simpleName}")
            }
        }

        HookLog.i(module, TAG,
            "event=pixel_clock_resync result=ok state=$state date=$dateOk scene=$sceneOk title=$titleOk pad=$padOk")
    }

    /**
     * 从系统窗口根 View 树按类名查找存活 View（热重载后重新定位 ROM 实例用）。
     */
    private fun findViewByClassName(simpleOrFullName: String): View? {
        val wmg = runCatching { Class.forName("android.view.WindowManagerGlobal") }.getOrNull() ?: return null
        val inst = runCatching {
            val m = wmg.getDeclaredMethod("getInstance"); m.isAccessible = true; m.invoke(null)
        }.getOrNull() ?: return null
        val rawViews = runCatching {
            val f = wmg.getDeclaredField("mViews"); f.isAccessible = true; f.get(inst)
        }.getOrNull() ?: return null
        // 逐元素取，避免 unchecked cast 警告；mViews 元素类型即 View。
        if (rawViews !is List<*>) return null
        for (item in rawViews) {
            val root = item as? View ?: continue
            findViewInTree(root, simpleOrFullName)?.let { return it }
        }
        return null
    }

    private fun findViewInTree(v: View, name: String): View? {
        if (v.javaClass.name.contains(name)) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                findViewInTree(v.getChildAt(i), name)?.let { return it }
            }
        }
        return null
    }

    /**
     * ★ 热重载日期源补采★：从存活的 KeyguardSliceView 对象图里定位 ROM 日期 provider
     * （getFormattedDateLocked 的宿主）。热重载清空 liveSliceProvider 后，该低频 hook
     * 在静止锁屏不会再触发，只有先定位到 provider 实例才能主动 pull 当前日期。
     *
     * 用受控 BFS：深度 ≤3、IdentityHashMap 环检测，且只跟踪类名含 keyguard / slice /
     * statusbar 的引用字段，避免顺着 mContext 扫进整个 app 对象图造成卡顿。找不到时
     * 返回 null，调用方回退到 mTitle 兜底（原逻辑），不会让日期比补采前更差。
     */
    private fun locateSliceProvider(sliceView: Any): Any? {
        data class Node(val obj: Any, val depth: Int)
        val visited = java.util.IdentityHashMap<Any, Boolean>()
        val queue = ArrayDeque<Node>()
        queue.add(Node(sliceView, 0))
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.depth > 3) continue
            val cn = node.obj.javaClass.name
            if (cn.contains("SliceProvider") && node.depth > 0) return node.obj
            var c: Class<*>? = node.obj.javaClass
            while (c != null && c != Any::class.java) {
                for (f in c.declaredFields) {
                    if (f.type.isPrimitive) continue
                    val v = runCatching {
                        f.isAccessible = true
                        f.get(node.obj)
                    }.getOrNull() ?: continue
                    if (v is CharSequence || v is Class<*> || v is Number || v is Boolean) continue
                    if (visited.put(v, true) != null) continue
                    val vcn = v.javaClass.name
                    // 只跟踪与 keyguard/slice/statusbar 相关的引用，避开 Context/App 大图。
                    if (cn.contains("keyguard") || cn.contains("slice") || cn.contains("statusbar") ||
                        vcn.contains("keyguard") || vcn.contains("slice") || vcn.contains("statusbar")
                    ) {
                        queue.addLast(Node(v, node.depth + 1))
                    }
                }
                c = c.superclass
            }
        }
        return null
    }

    /**
     * 反射设置 KeyguardClockSwitch.mBigClockContainer 显隐（形变 View 的宿主容器）。
     * show=true → alpha=1 / VISIBLE（锁屏形变常驻）；show=false → alpha=0 / GONE
     * （解锁后通知中心彻底隐藏，杜绝时钟透出）。零参数依赖，供 alpha hook / 场景回调复用。
     */
    private fun setBigClockContainerVisible(clockSwitch: Any?, show: Boolean) {
        runCatching {
            val f = clockSwitch?.javaClass?.getDeclaredField("mBigClockContainer")
            f?.isAccessible = true
            val container = f?.get(clockSwitch) as? View ?: return
            if (show) {
                container.alpha = 1f
                container.visibility = View.VISIBLE
            } else {
                container.alpha = 0f
                container.visibility = View.GONE
            }
        }
    }

    /**
     * ★ 热重载状态自愈★：实测 mBigClockContainer 里是否还挂着形变时钟 View。
     *
     * 不能只看 companion 的 liveClock/cachedProxy —— 配置热重载/模块热重载后这些静态
     * 字段可能与真实 View 树脱节：View 还在容器里，却被误判成"未注入"。这里按类名
     * 识别我们的 PixelClockView（含旧 ClassLoader 残留的实例，故不比对具体 Class）。
     */
    private fun findInjectedView(clockSwitch: Any?): View? = runCatching {
        val f = clockSwitch?.javaClass?.getDeclaredField("mBigClockContainer")
        f?.isAccessible = true
        val container = f?.get(clockSwitch) as? android.view.ViewGroup ?: return@runCatching null
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child.javaClass.name.contains("PixelClockView")) return@runCatching child
        }
        null
    }.getOrNull()

    /**
     * 从容器移除所有残留的形变 View（含热重载遗留、旧 ClassLoader 的实例）。
     * 关闭开关撤出时兜底调用：即使 setClockPlugin(原有 plugin) 链路没清干净，
     * 也绝不让旧形变 View 留在容器里遮挡恢复出来的系统默认钟。
     */
    private fun clearInjectedViews(clockSwitch: Any?) {
        runCatching {
            val f = clockSwitch?.javaClass?.getDeclaredField("mBigClockContainer")
            f?.isAccessible = true
            val container = f?.get(clockSwitch) as? android.view.ViewGroup ?: return
            val stale = mutableListOf<View>()
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i)
                if (child.javaClass.name.contains("PixelClockView")) stale.add(child)
            }
            stale.forEach { container.removeView(it) }
        }
    }

    /**
     * ★ 热重载宿主重定位★：从系统窗口根视图里找到 KeyguardClockSwitch 实例。
     *
     * 热重载会重建模块类、清空 companion 静态字段（含 liveClockSwitch），但 SystemUI
     * 进程与 View 树不重建。上一版 onSwitchChanged 在 liveClockSwitch==null 时只置
     * pendingRestore、寄希望于后续高频宿主 hook 触发撤出——但用户关开关后往往没有任何
     * 锁屏交互，no_fade/visibility/notify 永不触发，pendingRestore 无人消费 → 默认钟
     * 一直不恢复（这正是"之前的没修好"的根因）。
     *
     * 这里改为广播到达即主动遍历 WindowManagerGlobal.mViews（SystemUI 的 StatusBar /
     * Keyguard 窗口根都在其中），按类名找到 KeyguardClockSwitch（它本身是 FrameLayout），
     * 拿到实例后立即同步执行撤出，不再等待任何后续事件。
     */
    private fun locateClockSwitch(): Any? = runCatching {
        val wmg = Class.forName("android.view.WindowManagerGlobal")
        val getInstance = wmg.getDeclaredMethod("getInstance")
        getInstance.isAccessible = true
        val wmgInst = getInstance.invoke(null)
        val viewsField = wmg.getDeclaredField("mViews")
        viewsField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val roots = viewsField.get(wmgInst) as? List<View> ?: return@runCatching null
        for (root in roots) {
            findClockSwitchIn(root)?.let { return@runCatching it }
        }
        null
    }.getOrNull()

    /** 深度优先遍历 View 树，找 className 含 KeyguardClockSwitch 的节点。 */
    private fun findClockSwitchIn(v: View): Any? {
        if (v.javaClass.name.contains("KeyguardClockSwitch")) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                findClockSwitchIn(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /**
     * ★ 直接恢复系统默认钟可见★：绕过 setClockPlugin 原生链路的保底手段。
     *
     * 默认钟（AOSP TextClock）是 KeyguardClockSwitch 的 mClockView / mClockViewBold
     * 两个真实 View。注入自绘钟时被系统置为 GONE，恢复时只要把它们设回 VISIBLE +
     * alpha=1 即可显示——不依赖 setClockPlugin 反射是否成功、不依赖 plugin 接口 Class
     * 是否匹配、不依赖 companion 缓存是否还活着。热重载后即便原生链路整条失效，
     * 这一步也能保证"关闭即恢复默认钟"，杜绝屏幕空白。
     *
     * 该操作幂等：setClockPlugin(original) 正常恢复时系统已把它们设为 VISIBLE，
     * 这里再设一次无害。只在锁屏钟容器范围操作，不动解锁后的通知中心逻辑。
     */
    private fun forceNativeClockVisible(clockSwitch: Any?) {
        runCatching {
            for (name in arrayOf("mClockView", "mClockViewBold")) {
                val f = clockSwitch?.javaClass?.getDeclaredField(name) ?: continue
                f.isAccessible = true
                val v = f.get(clockSwitch) as? View ?: continue
                v.alpha = 1f
                v.visibility = View.VISIBLE
            }
        }
    }

    /**
     * 双击时钟息屏命中判定入口（供 LockScreenHooks 调用）。
     *
     * PixelClock 开启且有存活 View 时，用真实时钟数字绘制区判定点击是否落在时钟上；
     * 返回 null 表示该 View 尚未绘制过（无命中区），调用方应按「非时钟」处理，不可放行。
     * PixelClock 关闭（liveClock=null）时同样返回 null，交还调用方走原生时钟回退路径。
     */
    fun isTapInsideLiveClock(rawX: Float, rawY: Float): Boolean? =
        liveClock?.isTapInsideClockArea(rawX, rawY)

    /**
     * 系统默认时钟（AOSP/ROM 自带 TextClock）命中判定入口，供双击息屏在 PixelClock
     * 未接管时使用——用户要求「系统默认自带的时钟也要包括在内」。
     *
     * 默认钟在 PixelClock 开启时被 setVisibility(GONE)、关闭时恢复 VISIBLE，故这里只认
     * 当前 isShown 的那个 TextClock。命中区取其真实布局矩形 + 相对容错（覆盖数字周围留白，
     * 对应「点击时钟容器那块、而非只有字体笔画」），且由实测矩形 + 无量纲比例推导，零绝对 dp。
     *
     * @return 拿到可见默认钟并判定了命中 → true/false；无 switch 实例 / 两个钟都不可见 /
     *         矩形无效 → null（表示无从判定，调用方应继续别的命中路径而非直接放行）。
     */
    fun isTapInsideNativeClock(rawX: Float, rawY: Float): Boolean? {
        val sw = liveClockSwitch ?: return null
        // 默认钟字段：常规态 mClockView，显示 header 时用 mClockViewBold，二者只会一个可见。
        for (fieldName in arrayOf("mClockView", "mClockViewBold")) {
            val clock = runCatching {
                val f = sw.javaClass.getDeclaredField(fieldName)
                f.isAccessible = true
                f.get(sw) as? View
            }.getOrNull() ?: continue
            if (!clock.isShown || clock.visibility != View.VISIBLE) continue
            val rect = android.graphics.Rect()
            if (!clock.getGlobalVisibleRect(rect)) continue
            if (rect.width() <= 0 || rect.height() <= 0) continue
            val padX = rect.width() * NATIVE_CLOCK_HIT_PAD_RATIO
            val padY = rect.height() * NATIVE_CLOCK_HIT_PAD_RATIO
            return rawX >= rect.left - padX && rawX <= rect.right + padX &&
                rawY >= rect.top - padY && rawY <= rect.bottom + padY
        }
        return null
    }

    /** 风格切换回调（ConfigSyncHook 收到 pixel_clock_style 广播时调用）。 */
    fun onStyleChanged(module: YukiModule) {
        val style = readInt(module, NevisConfig.KEY_PIXEL_CLOCK_STYLE, 0).coerceIn(0, 1)
        currentStyle = style
        val clock = liveClock
        if (clock == null) {
            // ★ 热重载兜底★：活 View 缺失（热重载后静态字段被重置）时不直接放弃，
            // 置位让下一次宿主 hook 进来走 ensureInjected 重建；proxyFor 会读 currentStyle
            // 创建正确风格的新 View，等效于样式即时生效。
            pendingRestore = true
            HookLog.d(module, TAG, "event=pixel_clock_style_changed result=defer_rebuild style=$style")
            return
        }
        val pxStyle = PixelClockView.styleOf(style)
        clock.post { clock.applyStyle(pxStyle) }
        HookLog.i(module, TAG, "event=pixel_clock_style_changed result=ok style=$style")
    }

    /**
     * 开关变化回调（ConfigSyncHook 收到 pixel_clock 开关键广播时调用）：
     * 配置已由广播写入 HookConfigCache，这里立刻用缓存的宿主触发一次自愈注入/撤出，
     * 让「改开关」无需重启作用域即时生效（热重载后同样靠这条 + 高频 hook 兜底）。
     */
    fun onSwitchChanged(module: YukiModule) {
        var csw = liveClockSwitch
        if (csw == null) {
            // ★ 热重载核心修复★：热重载清空 companion 静态字段后，宿主引用丢失。
            // 上一版只置 pendingRestore 等后续 hook 触发，但用户关开关后往往没有任何
            // 锁屏交互 → no_fade/visibility/notify 永不触发 → 默认钟一直不恢复。
            // 这里主动从系统窗口 View 树定位 KeyguardClockSwitch，拿到就立即同步撤出。
            csw = locateClockSwitch()
            if (csw != null) {
                liveClockSwitch = csw
                HookLog.i(module, TAG, "event=pixel_clock_switch result=relocated_host")
            }
        }
        if (csw == null) {
            // 极端情况仍拿不到宿主（锁屏尚未创建）：置位等高频 hook 兜底。
            pendingRestore = true
            HookLog.d(module, TAG, "event=pixel_clock_switch result=wait_no_host pending=1")
            return
        }
        pendingRestore = false
        ensureInjected(module, csw, "switch_broadcast")
    }

    /** ClockPlugin 接口的动态代理处理器：精确按方法名分派。 */
    private class ClockPluginHandler(
        private val loader: ClassLoader,
        private val clock: PixelClockView,
        private val ctx: Context
    ) : InvocationHandler {

        /** 透明占位 View：交给 mSmallClockFrame，让系统隐藏默认 TextClock，但不显示内容。 */
        @Volatile private var placeholder: View? = null

        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? = when (method.name) {
            // 小钟容器给透明占位，避免与全屏形变 View 重影；同时触发系统隐藏默认钟。
            // reload/reInflateViews 会用同一代理再次 addView，先解除旧 parent，避免闪退。
            "getView" -> (placeholder ?: View(ctx).apply {
                visibility = View.INVISIBLE
                layoutParams = android.view.ViewGroup.LayoutParams(1, 1)
            }.also { placeholder = it }).apply {
                (parent as? android.view.ViewGroup)?.removeView(this)
            }
            // 形变主 View 挂全屏容器，有足够尺寸画田字格大钟与左上小钟。
            "getBigClockView" -> { clock.detachFromParent(); clock }
            "getName" -> "Nevis Pixel"
            "getTitle" -> "Pixel"
            // AOSP KeyguardClockSwitch#setClockPlugin 实证（smali v0=0/v1=8）：
            //   shouldShowStatusArea()==true  → mKeyguardStatusArea.setVisibility(0)=VISIBLE；
            //   ==false → setVisibility(8)=GONE。
            // 状态区含底部「正在充电」等文本，我们不自绘，必须返回 true 让系统显示。
            // （上一版误判语义返回 false，导致充电信息在锁屏/通知中心消失。）
            "shouldShowStatusArea" -> true
            "getPreferredY" -> {
                // AOSP 11 实证链路（KeyguardClockPositionAlgorithm.getExpandedClockPosition / run）：
                // 自定义时钟时 preferredY 被直接当作「时钟占位顶部 Y」，通知栈 padding =
                // preferredY + mKeyguardStatusHeight + mClockNotificationsMargin。
                // 用户纠正的根因：不是通知横幅自身，而是时钟容器占位太大把通知顶到屏底。
                //
                // ★ 纯相对、零绝对值、连续插值 ★：占位比例由 PixelClockView 依据当前形变进度
                // sceneProgress 在 LARGE(0.18) ↔ COMPACT(0.02) 间平滑插值得到——
                // 无通知=LARGE 田字格大钟→占位基准；有通知=COMPACT 左上单行→占位收缩，
                // 下方通知容器随之上移；通知清空后形变回 LARGE，占位自动恢复。
                // 形变每帧由 setSceneProgressListener 触发系统重算本方法，保证占位与形变同步、
                // 通知位置不跳变（布尔突变方案已被用户否决）。
                val totalHeight = (args?.getOrNull(0) as? Int) ?: 0
                val ratio = clock.preferredYRatio()
                (totalHeight * ratio).toInt().coerceAtMost(totalHeight).coerceAtLeast(0)
            }
            "setDarkAmount" -> {
                val f = (args?.getOrNull(0) as? Float) ?: 0f
                clock.setDarkAmount(f)
                null
            }
            "setTextColor" -> {
                val c = (args?.getOrNull(0) as? Int) ?: Color.WHITE
                clock.setClockTextColor(c)
                null
            }
            "setColorPalette" -> {
                // AOSP 传入的 palette 来自 SysuiColorExtractor.getColors(TYPE_KEYGUARD)
                // 的 GradientColors.getColorPalette()——即从壁纸提取的莫奈色板（多色深浅）。
                // 之前只取 palette[0] 再混 WHITE → 中性灰白；现把整个色板交给 View
                // 做 COE 式「深浅错落染色」（firstColor/secondColor 交替）。
                val supportsDarkText = (args?.getOrNull(0) as? Boolean) ?: false
                val palette = args?.getOrNull(1) as? IntArray
                if (palette != null && palette.isNotEmpty()) {
                    // 传原始壁纸色板：View 内部按色相派生深浅字色（勿在此混白/黑，
                    // 否则饱和莫奈色会被提前冲淡成中性灰）。
                    clock.setClockPalette(palette, supportsDarkText)
                } else {
                    val fallback = if (supportsDarkText) Color.BLACK else Color.WHITE
                    clock.setClockPalette(intArrayOf(fallback), supportsDarkText)
                }
                null
            }
            "setStyle" -> { clock.setClockStyle(Paint.Style.FILL); null }
            "onTimeTick" -> { clock.timeTick(); null }
            "onTimeZoneChanged" -> { clock.onTimeZoneChanged(); null }
            "onDestroyView" -> { clock.destroy(); null }
            "getPreview", "getThumbnail" -> {
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            }
            "toString" -> "NevisPixelClockPlugin"
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.getOrNull(0)
            else -> defaultValue(method.returnType)
        }

        private fun defaultValue(type: Class<*>): Any? = when (type) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Float::class.javaPrimitiveType -> 0f
            Long::class.javaPrimitiveType -> 0L
            Double::class.javaPrimitiveType -> 0.0
            Void::class.javaPrimitiveType -> null
            else -> null
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.FrameLayout
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.pixelclock.PixelClockHooks
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * 锁屏界面（Lock Screen）相关强制定制 —— 作用于 SystemUI。
 *
 * ## 功能
 *
 *  1. **双击时钟息屏**：hook 顶层窗口 `NotificationShadeWindowView`【自己重写】的
 *     `dispatchTouchEvent(MotionEvent)`——这是所有锁屏触摸的唯一必经入口。★ 关键★：目标 ROM
 *     的该方法先交 `handleDispatchTouchEvent`，返回非 null 就直接 return 不走 super，故旧实现
 *     hook「继承的 ViewGroup.dispatchTouchEvent」会漏掉被顶层消费的时钟点击（双击时钟无效、
 *     只有状态栏/通知中心生效的根因）。用**全局单例**双击检测 + 事件去重，双击即
 *     `PowerManager.goToSleep()`。
 *     ★ 命中判定改用 PixelClock 每帧真实字形 ink 包围盒（[PixelClockHooks.isTapInsideLiveClock]，
 *       屏幕坐标）——真正的时钟 View 挂在全屏兄弟容器 `big_clock_container`，与
 *       `keyguard_status_view` / `KeyguardClockSwitch` 子树无包含关系；旧实现用「接收分发事件的
 *       ViewGroup 的 getGlobalVisibleRect」判定，会把真正时钟错误排除、反让状态栏 / 通知中心误通过。
 *       PixelClock 未接管 / 尚未绘制时回退到容器矩形判定（原生时钟兜底）。
 *     **仅锁屏首页生效**，四类场景排除：息屏显示（AOD，广播追踪 dozing 状态，
 *     ROM 的息屏显示下 isInteractive 可能为 true，必须以 dozing 为准）、系统休眠
 *     （isInteractive=false）、密码输入界面（Bouncer 展开度 <0.9）、QS 面板展开（>0.5）；
 *     另排除下拉通知中心与输入法。
 *
 *  2. **解锁界面背景不透明度**：bouncer 显示时 ROM 用 ScrimController 的**两块原生遮罩**
 *     （`scrim_behind` + `scrim_in_front`，BOUNCER 态都提到 1.0——纯黑）。本功能在
 *     `ScrimState.prepare` 源头把两块原生遮罩的 alpha **强制置 0**（彻底接管压暗），
 *     改由本模块在 bouncer 的 `mRoot` 内**自建一个遮罩层**承载「背景不透明度」：
 *     alpha = 不透明度/100（100% = 完全压暗，0% = 透出壁纸），并乘以上滑进度
 *     (1 - expansion) 跟随手指滑动渐变（无硬切）；开「背景遮罩莫奈取色」时底色用莫奈淡色调。
 *
 *  3. **模糊壁纸（跟随上滑）**：bouncer 根视图背景透明，模糊开启时把背景换成
 *     系统自带跨窗口模糊 Drawable（`ViewRootImpl.createBackgroundBlurDrawable`，
 *     与锁屏 QS 面板背景模糊同一机制）：
 *     - hook `KeyguardBouncer.setExpansion(F)`：展开度 1=完全隐藏、0=完全展开，
 *       模糊半径 = 目标值 × (1 - expansion) —— **跟随手指上滑程度从 0 渐进到目标值**。
 *     - hook `KeyguardBouncer.hide(Z)`：返回锁屏界面时把模糊 Drawable 转移到本模块自建的
 *       覆盖层（挂在 mRoot 同一父容器上），用 [BLUR_RELEASE_DURATION_MS] 的 [ValueAnimator]
 *       把半径渐进降到 0（淡出），结束后销毁覆盖层与模糊 Drawable。覆盖层受本模块完全掌控，
 *       避免 mRoot 在 hide 后被置为不可见导致模糊「硬切消失」。
 *     模糊依赖的 FLAG_SECURE 剔除见下条；模糊失败自动放弃（还原透明背景）。
 *
 *  4. **密码界面模糊黑屏修复（剔除 FLAG_SECURE）**：该 ROM 在
 *     `NotificationShadeWindowController.applyKeyguardFlags` 里，bouncer 显示且非
 *     debuggable 时给 shade 窗口加 `FLAG_SECURE(0x2000)`。系统 blur 走截图模糊，
 *     隐私窗口截不到内容 → 模糊层输出纯黑。**仅模糊开启时**在 flags 计算后清除该标志。
 *
 * ## 250 修复：屏幕超时息屏且「未锁定」时 AOD 的 scrim 不显示
 *
 * 本机 `ScrimState` 枚举实测（smali）：
 * `AOD / BOUNCER / BOUNCER_SCRIMMED / BRIGHTNESS_MIRROR / BUBBLE_EXPANDED /
 * KEYGUARD / OFF / PULSING / UNINITIALIZED / UNLOCKED`。
 *
 * 旧实现的接管门控是**枚举白名单** [scrimManagedStates]（KEYGUARD + AOD +
 * PULSING + dozing 关键字兜底）。当设备设为「息屏后不立即锁定」
 * （延时锁定 / 息屏不锁屏）时，屏幕超时后 `KeyguardStateController.isShowing()`
 * 仍为 false，`ScrimController` 停在 `OFF` / `UNLOCKED` 而不切到 `AOD`；
 * AOD 画面由 `DozeMachine` 单独绘制。这两个枚举恰好不在白名单里，于是 behind
 * 遮罩被交还 ROM（dozing 下 ROM 常把 behind 置 0、靠 front 黑遮盖屏），
 * 表现为「AOD 的 scrim 不显示」；锁定后切回 KEYGUARD 才恢复。
 *
 * 本版在枚举白名单之外叠加 **dozing 兜底** [isScrimTakeoverState]：只要设备
 * 确实处于息屏（非交互），无论当前 `ScrimState` 是什么枚举都维持配置指定的
 * 绝对不透明度。dozing 信号来自 [isDozing]：
 *  - 由 ACTION_SCREEN_OFF / SCREEN_ON / USER_PRESENT 维护；
 *  - 原来只在「双击时钟息屏」路径里懒注册，本功能开启而双击功能关闭时根本没注册，
 *    故 250 在 install() 与 applyExpansionToAlpha 回调里主动注册
 *    （[ensureScrimInteractiveReceiver]）；
 *  - 注册瞬间用 `PowerManager.isInteractive` 同步一次当前态，避免「接收器注册
 *    晚于本次 ACTION_SCREEN_OFF」漏掉首个 dozing；
 *  - 亮屏 / 解锁后 isDozing=false，接管自动交还 ROM，不误伤其它界面。
 *
 * 配套修掉一个既有残留：`installWallpaperScrimBase` 会改写 `mDefaultScrimAlpha`
 * （ROM 只设一次的 lerp 基准），旧代码从不还原，退出锁屏后基准一直是配置值。
 * 250 在首次回调、任何写入前缓存 ROM 原值，非接管态还原它。
 *
 * ## 252 修复：上游改的 alpha 全被 `updateScrims()` 冲掉（250 无效的真因）
 *
 * 反编译本机 `ScrimController.smali`，`mBehindAlpha` 一共有 6 处写入，250 只
 * 介入了其中两处，而且都不是最终出口：
 *
 * | 位置 | 行为 |
 * |---|---|
 * | `transitionTo()` | `mBehindAlpha = state.getBehindAlpha()` ← 250 的 hook 在这里生效 |
 * | `applyExpansionToAlpha()` | 仅 **KEYGUARD / PULSING** 调 `getBehindAlpha()`；**UNLOCKED / BUBBLE_EXPANDED 走 `pow(fraction,0.8) × mDefaultScrimAlpha`（fraction=0 ⇒ 恒 0）**；AOD / OFF / BOUNCER 直接跳过计算 |
 * | `updateScrims()` | 在最终 `setScrimAlpha(mScrimBehind, mBehindAlpha)` 之前，条件满足时**强制 `mBehindAlpha = 1.0f`** |
 *
 * 也就是说：设备「息屏不立即锁定」时 ScrimController 停在 `OFF` / `UNLOCKED`，
 * `applyExpansionToAlpha()` 把 behind 写成 0，`updateScrims()` 又可能写成 1.0；
 * 250 在 `getBehindAlpha()` 里加的 dozing 兜底**根本不在最终应用链上**，值随后
 * 必被冲掉 —— 这就是「锁屏 scrim 还是没修好」的原因，不是枚举白名单
 * 漏了状态，而是**落点层级错了**。
 *
 * 252 新增 [installWallpaperScrimFinal]，两层落点配合，缺一不可：
 *
 * (1) **前置钩** `ScrimController#setScrimAlpha(ScrimView,F)`（正解，治动画）：
 *     `startScrimAnimation()` 的动画终点 `TAG_END_ALPHA` 取自
 *     `getCurrentScrimAlpha(view)`，而它读的是**字段 `mBehindAlpha`**，不是入参。
 *     `updateScrims()` 先强制 `mBehindAlpha=1.0` 再调本方法，所以仅在
 *     `updateScrims()` 后置写 `setViewAlpha` 会被 ValueAnimator 逐帧拉回 1.0。
 *     前置钩在 `proceed()` 之前同时改**字段**与**入参**为配置值，于是动画终点、
 *     `updateScrimColor` 直写、`dispatchScrimState` 三者全部收敛到目标值，
 *     完全不与 ROM 动画抢写，也不会每帧硬切。只对 `mScrimBehind` 那一次
 *     调用生效，inFront / bubble 原样放行。
 *
 * (2) **后置钩** `ScrimController#updateScrims()`：在 `proceed()` 之后同步
 *     `mBehindAlpha` 字段并反射调 `ScrimView#setViewAlpha(F)`，兜住
 *     `mBlankScreen` 等不经过 `setScrimAlpha` 的分支，也让下一轮
 *     `transitionTo()` / `getCurrentScrimAlpha()` 读到一致的目标值。
 *
 *  - 无论上游是 KEYGUARD / AOD / PULSING，还是 OFF / UNLOCKED + dozing，都生效；
 *  - 只改 behind，不碰 `mInFrontAlpha`，AOD 原生黑遮 / 密码界面遮罩不受影响；
 *  - 非接管态一律不写，亮屏 / 解锁后完整交还 ROM，无残留。
 *
 * 同时用 `PowerManager.isInteractive` 校准 [isDozing]（只在明确非交互时置
 * true，清理由 SCREEN_ON / USER_PRESENT 负责），兜住「接收器注册晚于首个
 * ACTION_SCREEN_OFF」与个别 ROM 不发该广播的情况。
 *
 * ## 253 真因：252 的落点没错，是被本模块另一个 hook 截断了
 *
 * 针对「scrim 遮罩还是没修复」重新全局排查，发现项目里存在**两套**
 * 都作用于 `ScrimView.setViewAlpha(F)` 的 hook：
 *
 * | 模块 | 行为 |
 * |---|---|
 * | 本文件（250/252） | 把 `scrim_behind` 的 alpha 钉到配置指定的绝对不透明度 |
 * | `MonetQSHooks.installScrimBehindHide` | 非 KEYGUARD 时把 `scrim_behind` 的 `setViewAlpha` 入参**强制改成 `0f`**；`refreshScrim` 还有第二道「每帧主动写 0」（`forcingBehindAlpha` 绕过 hook） |
 *
 * `MonetQSHooks.install()` 在 `NevisModule.onPackageReady("com.android.systemui")`
 * 里**无条件调用**，这两个钩子不看任何配置开关。场景「屏幕超时息屏、
 * 设备没有锁定」⇒ NPC.mBarState != 1 ⇒ `isKeyguardNow() == false` ⇒ 走压 0 分支；
 * 而本文件 252 的后置兜底 `applyBehindViewAlpha()` 正是反射调 `setViewAlpha`，
 * 同样经过那个 hook，值被改成 0f。前置钩改字段 / 入参后 ROM 的
 * `setScrimAlpha → updateScrim → setViewAlpha` 也一样被截断。
 *
 * 于是 250（改上游）、252（改最终出口 + 动画终点）无论怎么换落点都无效；
 * 已锁定（KEYGUARD）时 Monet 放行，所以只有「未锁定息屏」坏 —— 与实测精确吻合。
 *
 * 253 的修复在 **MonetQSHooks 侧**：屏幕非交互（Dozing / Asleep）时它完全不接管
 * `scrim_behind`，两处压 0 都跳过，本文件 252 的落点才真正生效。本文件侧只补两点：
 *  1. [isScrimTakeoverState] 增加 [isScreenOff] 正交信号，门控不再单依赖
 *     `ACTION_SCREEN_OFF` 广播（广播漏发时仍能接管）；
 *  2. [calibrateDozing] 复用 [isScreenOff]，去掉重复的反射代码。
 *
 * ## 实现要点
 *
 *  - 配置经 `nevis_prefs` 远程偏好实时读取；改动按既有流程（待应用 → 重启作用域）生效。
 *  - **安装期门控**：install() 时读取一次配置，总开关关闭的功能**根本不安装对应钩子**
 *    （前置开关关闭时附属钩子一并跳过）；运行期回调内再做一次同口径校验兜底。
 *  - 全部防御式 try/catch、类缺失 skip；隐藏 API（goToSleep / ViewRootImpl /
 *    BackgroundBlurDrawable / View.getViewRootImpl）一律反射。
 */
object LockScreenHooks {

    private const val TAG = "Nevis.LockScreen"

    private const val CLS_CLOCK_SWITCH =
        "com.android.keyguard.KeyguardClockSwitch"
    /**
     * ★ 双击息屏的唯一可靠触摸入口★：目标 ROM 的顶层通知栏窗口 View。
     * 它【重写】了 dispatchTouchEvent（先交给 handleDispatchTouchEvent，返回非 null 就直接
     * return、不走 super），因此 hook 继承的 ViewGroup.dispatchTouchEvent 会漏掉被顶层 handler
     * 消费的时钟区域点击——正是「双击时钟不生效、双击状态栏/通知中心生效」的根因。
     * 直接 hook 这个重写方法，则任何触摸（无论 handler 是否消费）都必经此处。
     */
    private const val CLS_SHADE_WINDOW_VIEW =
        "com.android.systemui.statusbar.phone.NotificationShadeWindowView"
    private const val CLS_BOUNCER =
        "com.android.systemui.statusbar.phone.KeyguardBouncer"
    private const val CLS_SHADE_WINDOW_CTRL =
        "com.android.systemui.statusbar.phone.NotificationShadeWindowController"
    private const val CLS_PANEL_VIEW_CTRL =
        "com.android.systemui.statusbar.phone.NotificationPanelViewController"
    /** setExpandedHeight 声明在父类 PanelViewController 上。 */
    private const val CLS_PANEL_VIEW_BASE =
        "com.android.systemui.statusbar.phone.PanelViewController"
    private const val CLS_STATE_CTRL =
        "com.android.systemui.statusbar.StatusBarStateControllerImpl"
    private const val CLS_SCRIM_CTRL =
        "com.android.systemui.statusbar.phone.ScrimController"
    private const val CLS_SCRIM_STATE =
        "com.android.systemui.statusbar.phone.ScrimState"
    private const val CLS_SCRIM_STATE_BOUNCER =
        "com.android.systemui.statusbar.phone.ScrimState\$3"          // BOUNCER
    private const val CLS_SCRIM_STATE_SCRIMMED =
        "com.android.systemui.statusbar.phone.ScrimState\$4"          // BOUNCER_SCRIMMED
    private const val CLS_SCRIM_STATE_KEYGUARD =
        "com.android.systemui.statusbar.phone.ScrimState\$2"          // KEYGUARD
    private const val CLS_BLUR_DRAWABLE =
        "com.android.internal.graphics.drawable.BackgroundBlurDrawable"

    // ---- 时钟淡出动画（从 PixelClockHooks 迁入，锁屏淡出状态机归本文件统一维护） ----
    private const val CLS_SKVM =
        "com.android.systemui.statusbar.phone.StatusBarKeyguardViewManager"
    /** ROM 自身的全体锁屏控件淡出入口：排除通知容器，只淡出锁屏控件，且自带 reset 恢复。 */
    private const val CLS_FADE_HELPER =
        "com.android.systemui.statusbar.notification.ViewGroupFadeHelper"
    private const val METHOD_FADE_OUT_CHILDREN = "fadeOutAllChildrenExcept"
    private const val METHOD_HIDE = "hide"
    private const val METHOD_SHOW = "show"
    private const val METHOD_ON_KEYGUARD_FADED_AWAY = "onKeyguardFadedAway"
    private const val METHOD_NEEDS_BYPASS_FADING = "needsBypassFading"
    /** ROM 退出动画基准时长兜底（ms）：实测 @android:anim/lock_screen_behind_enter=300ms。 */
    private const val FADE_BASE_MS_FALLBACK = 300L
    /**
     * 锁屏控件容器资源名白名单（NotificationPanelView 的直接子 View）。
     * ★ 绝不包含 notification_container_parent（QS + 通知栈），更不包含 NotificationShadeWindowView。
     */
    private val FADE_TARGET_NAMES = setOf(
        "big_clock_container",
        "keyguard_status_view",
        "keyguard_bottom_area",
        "lights_container",
    )

    private const val FLD_M_ROOT = "mRoot"
    private const val FLD_M_LP_CHANGED = "mLpChanged"
    private const val CLS_KEYGUARD_STATE_LS =
        "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl"

    /** ScrimState 的 alpha / tint 字段（bouncer 遮罩的目标值在 prepare 里写入）。 */
    private const val FLD_FRONT_ALPHA = "mFrontAlpha"
    private const val FLD_BEHIND_ALPHA = "mBehindAlpha"
    private const val FLD_FRONT_TINT = "mFrontTint"
    private const val FLD_BEHIND_TINT = "mBehindTint"

    /** WindowManager.LayoutParams.FLAG_SECURE（密码界面的"隐私标识"）。 */
    private const val FLAG_SECURE = 0x2000

    /**
     * 系统侧「双击锁屏时钟息屏」开关键（[android.provider.Settings.System] 命名空间）。
     * ★ 设计要求：本模块的双击息屏不得比 ROM 自己的设置更激进 —— 该键不等于 1
     *   时，即使模块开关开启也不生效。每次双击实时读取。
     */
    private const val SETTING_DOUBLE_TAP_SLEEP_LOCKSCREEN = "double_tap_sleep_lockscreen"

    /** hide() 收尾动画时长（ms）：模糊半径 + 自建遮罩一起渐变到 0（淡出 0.4s）。 */
    private const val BLUR_RELEASE_DURATION_MS = 400L

    private const val PREFS = NevisConfig.PREFS_NAME

    // ---- 反射句柄缓存 ----

    private var viewRootImplCls: Class<*>? = null
    private var blurDrawableCls: Class<*>? = null
    private var createBlurMethod: Method? = null
    private var setBlurRadius: Method? = null
    private var setBlurColor: Method? = null
    private var blurSetVisible: Method? = null
    private var reflectReady = false

    private var bouncerRootField: Field? = null
    private var shadeLpField: Field? = null

    /** bouncer 界面上下文（取色 / 深色检测用），inflateView / show 时捕获。 */
    @Volatile private var bouncerCtx: Context? = null

    /** AOD（息屏显示）状态：`StatusBarStateControllerImpl.setIsDozing` 钩子维护。
     *  ROM 的息屏显示下 isInteractive 可能为 true，必须以 dozing 为准。 */
    @Volatile private var isDozing: Boolean = false

    /** Bouncer 展开度缓存（1=完全隐藏/锁屏首页，0=完全展开/密码输入界面）。 */
    @Volatile private var bouncerExpansion: Float = 1f

    /**
     * Bouncer 是否正在显示。由 `KeyguardBouncer.show(..)` / `hide(Z)` 钩子维护。
     * ★ 不能只依赖 [bouncerExpansion]：show 传入的 expansion 值与回调注册存在时序竞态
     * （首次弹出时 expansion 回调可能尚未建立，setExpansion 不被调用，缓存滞留 1 →
     * 前置遮罩缩放整段失效——「不透明度/模糊有几率完全不生效」的根因之一）。
     */
    @Volatile private var bouncerVisible: Boolean = false

    /** QS 面板展开度缓存（0=收起，1=完全展开）。 */
    @Volatile private var qsExpansion: Float = 0f

    /**
     * 通知面板展开度缓存（0=锁屏首页，>0=下拉通知中心）。由
     * `NotificationPanelViewController.setExpandedHeight(F)` 追踪。
     * 修复「下拉通知中心（未展开 QS）时点击背景误触双击息屏」—— qsExpansion 在只看
     * 通知栏不拉 QS 时始终为 0，必须靠本字段才能挡住。
     */
    @Volatile private var panelExpansionPx: Float = 0f

    /**
     * 全局单例双击探测器。
     * ★ 为什么不再按 View 分：hook 实际落在 `ViewGroup.dispatchTouchEvent`（KeyguardClockSwitch
     *   未重写该方法），同一次物理点击会沿父→子多个 ViewGroup 重复分发。旧的
     *   `detectors[view]` 会把 DOWN/UP 拆散到不同探测器，导致「双击真正时钟不生效、双击
     *   状态栏/通知中心反而生效」。改为单一 detector + [feedDoubleTap] 里的事件去重。
     */
    @Volatile private var doubleTapDetector: GestureDetector? = null

    /**
     * 事件去重：同一 MotionEvent 会被多个 ViewGroup 的 dispatchTouchEvent 重复分发，
     * 用 (downTime, actionMasked, eventTime) 三元组去重，同一事件只喂 detector 一次。
     * 真实的连续两次点击 downTime 不同，不会被误判为重复。
     */
    private var lastFedDownTime = -1L
    private var lastFedAction = -1
    private var lastFedEventTime = -1L

    /** 最近一次通过去重分发的 View（单例 detector 的 listener 内取 context / 门控用）。 */
    @Volatile private var lastDoubleTapView: View? = null

    /** 每个 `mRoot` 实例首帧捕获的原始背景（还原用）；View 重建即换实例。 */
    private val originalBg = mutableMapOf<View, Drawable?>()

    /** 每个 `mRoot` 实例当前持有的模糊 Drawable（复用同实例仅重设半径）。 */
    private val blurDrawables = mutableMapOf<View, Drawable>()

    /** 每个 `mRoot` 实例上次设置的模糊半径；未变化就不走反射，降低滑动开销。 */
    private val lastRadius = mutableMapOf<View, Int>()

    /** hide() 收尾动画，key 为 mRoot，避免重复启动 / 旧动画干扰。 */
    private val releaseAnimators = mutableMapOf<View, ValueAnimator>()

    /**
     * 自建背景遮罩层：key 为 bouncer 的 `mRoot`，value 为挂在 mRoot 第一个子位（内容之下、
     * 模糊背景之上）的 View。当「解锁界面背景不透明度」开启时，ROM 的两块原生遮罩被强制隐藏
     * （见 [applyBouncerScrimState]），改由本层承载压暗——alpha = (100 - 不透明度)/100，
     * 100% 时 alpha=0（完全透出壁纸），越低越暗。背景遮罩莫奈取色已**强制开启**，底色为莫奈
     * 淡色调，浓度由「染色浓度」调节（见 [pastelScrimColor]），不再有纯黑分支。
     */
    private val maskViews = mutableMapOf<View, View>()

    /**
     * 锁屏壁纸遮罩（scrim_behind）托管：直接从 `ScrimState.getBehindAlpha()` 源头把
     * **锁屏相关状态**的不透明度替换为配置指定的绝对不透明度（见
     * [installWallpaperScrimTakeover]）。不创建 overlay、不每帧覆盖 setViewAlpha、
     * 不把原生层置 0——密码界面 / 解锁后等其它界面的原生遮罩保持原样。
     * ★ 252：因 `updateScrims()` 会强制 `mBehindAlpha=1.0`，最终值另由
     *   [installWallpaperScrimFinal] 的 setScrimAlpha 前置钩 + updateScrims 后置钩兜底；
     *   仍不逐帧抢写，只是把 ROM 动画的目标值改成配置值。
     *
     * ★ 纳入的状态不只是 KEYGUARD：屏幕超时会先进入 AOD / PULSING（dozing），约 5 秒后
     *   才锁定为 KEYGUARD。旧实现只管 KEYGUARD，AOD 阶段 behind 遮罩交还 ROM，出现
     *   「息屏后 scrim 消失、露出壁纸，锁定后才恢复」。现把 AOD / PULSING 一并纳入
     *   [scrimManagedStates]，让整个息屏→锁定过程 behind 遮罩始终维持配置值。
     */
    /** `ScrimState.KEYGUARD` 枚举实例（锁屏时钟界面状态）：精确门控用，不依赖合成类名。 */
    private var keyguardStateInstance: Any? = null

    /**
     * 需要由本模块接管壁纸遮罩（scrim_behind）的 ScrimState 枚举实例集合：
     * `KEYGUARD`（锁屏时钟界面）+ `PULSING` / `AOD` / `DOZING` 等息屏显示状态。
     * 由 [collectManagedScrimStates] 在 hook 安装期一次性收集；`@Volatile` + 整体替换引用，
     * 保证 intercept 回调读到的永远是完整快照而非 clear 中的中间态。
     *
     * ★ BOUNCER / BOUNCER_SCRIMMED / UNLOCKED(OFF) / BRIGHTNESS_MIRROR 等**不纳入**
     *   本「枚举白名单」，这些界面仍由 ROM 原生遮罩 / 本模块自建 bouncer 遮罩层承载，
     *   避免误伤。★ 250 注意：白名单不是唯一门控 —— 未锁定息屏时 ScrimState 停在
     *   OFF / UNLOCKED，另由 [isScrimTakeoverState] 的 dozing 兜底接管。
     */
    @Volatile
    private var scrimManagedStates: Set<Any> = emptySet()

    /** `ScrimController.mState` 字段句柄：用于同步锁屏静止态壁纸压暗基准。 */
    private var fScrimMState: Field? = null

    /** 252：`ScrimController.mScrimBehind` 字段句柄（最终 behind 遮罩 View）。 */
    private var fScrimBehind: Field? = null

    /** 252：`ScrimView.setViewAlpha(F)` 反射句柄，首次拿到实例后懒解析并缓存。 */
    @Volatile private var mSetBehindViewAlpha: Method? = null

    /** 253：缓存的 PowerManager（[isScreenOff] 用，避免每次门控都反射 currentApplication）。 */
    @Volatile private var cachedPowerManager: PowerManager? = null

    /**
     * 250：ROM 原始的 `mDefaultScrimAlpha`（首次 `applyExpansionToAlpha` 回调、
     * 任何写入之前捕获）。退出接管态时把基准还原回去，避免配置指定的绝对
     * 不透明度残留到解锁后的 QS 下拉等界面。
     */
    @Volatile private var romDefaultScrimAlpha: Float? = null

    /** Keyguard 是否正在显示（由 KeyguardStateControllerImpl.isShowing() 维护）。
     *  用于「锁屏壁纸遮罩」与锁屏时钟同口径的显示/隐藏门控——只在真正的锁屏首页
     *  接管 scrim_behind，其它界面（含在其它 App 里下拉 QS）一律交还 ROM，杜绝误出现。 */
    @Volatile private var keyguardShowingLs: Boolean = false

    /** 展开度追踪钩子的去重守卫（install() 在进程内只装一次，重启后随进程回收）。 */
    private var qsTrackerInstalled = false
    private var panelExpTrackerInstalled = false
    private var bouncerExpInstalled = false
    private var dozeTrackInstalled = false
    private var keyguardTrackInstalled = false
    /** 屏幕交互态广播接收器是否已注册（dozing 代理信号源）。 */
    private var interactiveReceiverInstalled = false


    // ---- 配置实时读取（与 MiscHooks 同口径：总开关 + 具体开关均开启才生效）----
    // bouncer 展开度回调是逐帧路径（模糊跟随上滑），远程偏好读取统一带 1s TTL 缓存：
    // SystemUI 侧配置受「重启作用域」门控（进程内不会中途变化），热重载 / 进程重启
    // 会重建本实例，缓存随之失效，不会错过真实变更。
    private val intPrefCache = HashMap<String, Pair<Long, Int>>()
    private val boolPrefCache = HashMap<String, Pair<Long, Boolean>>()
    private val PREF_TTL_MS = 1000L

    private fun enabled(module: YukiModule, key: String, def: Boolean): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        boolPrefCache[key]?.let { (t, v) -> if (now - t < PREF_TTL_MS) return v }
        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
        val master = prefs?.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true) ?: true
        val v = master && (prefs?.getBoolean(key, def) ?: def)
        boolPrefCache[key] = now to v
        return v
    }

    private fun intOf(module: YukiModule, key: String, def: Int): Int {
        val now = android.os.SystemClock.uptimeMillis()
        intPrefCache[key]?.let { (t, v) -> if (now - t < PREF_TTL_MS) return v }
        val v = runCatching {
            module.getRemotePreferences(PREFS).getInt(key, def)
        }.getOrDefault(def)
        intPrefCache[key] = now to v
        return v
    }

    /** 沿继承链找字段（ScrimController 的 mScrimInFront 等私有字段）。 */
    private fun findFieldDeep(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching { c.getDeclaredField(name) }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }

    // ---- 安装入口 ----

    /**
     * 安装期门控：install() 时读取一次配置。总开关关闭的功能**根本不装钩子**——
     * 前置开关（背景不透明度）关闭时，附属开关（模糊壁纸 / FLAG_SECURE 剔除）
     * 的钩子一并跳过，绝不空转。改配置走「待应用 → 重启作用域」，进程重启后
     * install() 重跑、按新配置重新门控。
     */
    fun install(module: YukiModule, cl: ClassLoader) {
        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
        val master = prefs?.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true) ?: true
        val doubleTap = master &&
            (prefs?.getBoolean(NevisConfig.KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP, false) == true)
        val opacityOn = master &&
            (prefs?.getBoolean(NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, false) == true)
        val blurOn = opacityOn &&
            (prefs.getBoolean(NevisConfig.KEY_UNLOCK_BG_BLUR, false) == true)
        val scrimOpacityPref = runCatching {
            prefs?.getInt(NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY, -1) ?: -1
        }.getOrDefault(-1)
        // 按 schema 归一：新语义 -1=跟随系统、0~100=绝对值；旧语义 0=跟随系统、1~100=绝对值。
        val schema = readSchema(module)
        val scrimValue = if (schema >= NevisConfig.SCHEMA_VERSION_CURRENT) {
            scrimOpacityPref.coerceIn(-1, 100)
        } else {
            scrimOpacityPref.coerceIn(0, 100)
        }
        HookLog.i(module, TAG,
            "event=lockscreen_install gates master=$master double_tap=$doubleTap " +
                "opacity=$opacityOn scrim_op=$scrimValue schema=$schema blur=$blurOn"
        )

        if (doubleTap) {
            installDoubleTapClockSleep(module, cl)
            installQsExpansionTracker(module, cl)
            installPanelExpansionTracker(module, cl)
            installDozingTracker(module, cl)
        }
        if (opacityOn) {
            // 内部 blur 分支再看模糊开关；不透明度本体走 ScrimState.prepare 源头缩放
            // （见 installBouncerScrimState）。
            installUnlockBackground(module, cl)
            installBouncerScrimState(module, cl)
        }
        // FLAG_SECURE 剔除只有「模糊」需要（截图模糊被隐私标志挡住才会黑）。
        if (blurOn) installSecureFlagStrip(module, cl)
        // 锁屏壁纸遮罩不透明度：滑块最左 = 跟随系统（不装钩子）；其余 = 绝对不透明度。
        // 门控与滑块合一：无独立开关，滑块值即门控。
        // 新语义 -1=跟随系统（>=0 即装钩子）；旧语义 0=跟随系统（>0 即装钩子）。
        val scrimEnabled = if (schema >= NevisConfig.SCHEMA_VERSION_CURRENT) scrimValue >= 0 else scrimValue > 0
        val scrimOpacity = master && scrimEnabled
        if (scrimOpacity) {
            installKeyguardStateLs(module, cl)
            // ★ 250：主动注册屏幕交互广播，维护 isDozing —— 未锁定息屏时
            //   ScrimState 停在 OFF / UNLOCKED，必须靠 dozing 兜底才接管得到。
            ensureScrimInteractiveReceiver()
            // ★ 先一次性收集需要接管的 ScrimState（KEYGUARD + AOD/PULSING/dozing），
            //   两个 scrim hook 共用同一集合作为门控，保证息屏→锁定全程 behind 遮罩不消失。
            scrimManagedStates = collectManagedScrimStates(module, cl)
            installWallpaperScrimTakeover(module, cl)
            installWallpaperScrimBase(module, cl)
            // ★ 252：最终出口兜底 —— 上游改的 mBehindAlpha 会被 updateScrims() 冲掉，
            //   必须在 ROM 应用完 alpha 之后再钉一次，AOD / UNLOCKED 才真正生效。
            installWallpaperScrimFinal(module, cl)
        }
        // 时钟淡出动画：开关经广播即时生效、不重装 hook，故无条件安装、运行期门控。
        installClockFadeOut(module, cl)
    }

    // ---- 1. 双击时钟息屏 ----

    private fun installDoubleTapClockSleep(module: YukiModule, cl: ClassLoader) {
        // ★ 落点选择（本次真修复）★：
        //   优先 hook 顶层窗口 NotificationShadeWindowView 自己【重写】的 dispatchTouchEvent。
        //   目标 ROM 的该方法先调 handleDispatchTouchEvent(ev)，返回非 null 就直接 return、不调
        //   super；旧实现 hook 的是 KeyguardClockSwitch 继承来的 ViewGroup.dispatchTouchEvent，
        //   被顶层 handler 消费的时钟区域点击根本走不到 super → hook 永远看不到 → 双击时钟无效，
        //   而状态栏/通知中心事件 handler 多返回 null、走 super → hook 命中 → 误表现为「只有那两处生效」。
        //   顶层重写方法是所有锁屏触摸的唯一必经入口，无论 handler 是否消费都会经过。
        //   每个事件在此只分发一次，手势序列完整，天然规避多层 ViewGroup 重复分发/拆散问题。
        data class Target(val cls: String, val method: Method, val declared: Boolean)
        val target = runCatching {
            val top = cl.loadClass(CLS_SHADE_WINDOW_VIEW)
            val m = top.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java)
            Target(CLS_SHADE_WINDOW_VIEW, m, true)
        }.getOrNull() ?: runCatching {
            // 兜底：ROM 无该类时退回 KeyguardClockSwitch 的继承方法（旧行为）。
            val c = cl.loadClass(CLS_CLOCK_SWITCH)
            val m = c.getMethod("dispatchTouchEvent", MotionEvent::class.java)
            Target(CLS_CLOCK_SWITCH, m, false)
        }.getOrNull()

        if (target == null) {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=no_dispatch_target " +
                    "label=double_tap_clock_sleep"
            )
            return
        }

        module.hook(target.method)
            .setId("lockscreen_double_tap_clock_sleep")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val ev = chain.args.getOrNull(0) as? MotionEvent
                val self = chain.thisObject as? View
                // ★ 先喂探测器再 proceed★：顶层 handler 可能消费事件并改变后续分发路径，
                //   GestureDetector 只需要原始 MotionEvent 序列，入口处喂入最可靠、时序最稳。
                if (ev != null && self != null &&
                    enabled(module, NevisConfig.KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP, false)
                ) {
                    runCatching { feedDoubleTap(module, self, ev) }
                }
                chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_double_tap_clock_sleep " +
                "target=${target.cls}#dispatchTouchEvent declared=${target.declared}"
        )
    }

    /**
     * 把事件喂给全局单例手势探测器。
     *
     * hook 已上移到顶层 `NotificationShadeWindowView.dispatchTouchEvent`（唯一入口），
     * 同一 MotionEvent 正常只经过一次；但保留 (downTime, actionMasked, eventTime) 三元组去重，
     * 作为「兜底落点=继承的 ViewGroup 方法」路径下防多 ViewGroup 重复喂入的幂等保护。
     * 单例探测器确保双击两次点击进同一 GestureDetector；listener 内通过 [lastDoubleTapView]
     * 取最近一次分发的 View（仅用于 context / 门控）。
     */
    private fun feedDoubleTap(module: YukiModule, view: View, ev: MotionEvent) {
        ensureInteractiveReceiver(view.context)

        // (1) 事件去重：同一 MotionEvent 的多 ViewGroup 分发副本只处理一次。
        val dt = ev.downTime
        val ac = ev.actionMasked
        val et = ev.eventTime
        if (dt == lastFedDownTime && ac == lastFedAction && et == lastFedEventTime) return
        lastFedDownTime = dt
        lastFedAction = ac
        lastFedEventTime = et

        lastDoubleTapView = view
        val detector = doubleTapDetector ?: GestureDetector(
            view.context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    val v = lastDoubleTapView
                    val allowed = v != null && canSleepOnClockTap(v, e)
                    // ★ 恒输出诊断（WARN 级）：证明「顶层 hook 是否真的收到双击」。
                    //   下一轮据此一眼定位：日志里完全没有本行 = 事件没进检测器（hook 落点仍被绕过）；
                    //   有本行 allowed=false = 门控/命中判定问题；allowed=true = 已执行息屏。
                    HookLog.w(module, TAG,
                        "event=double_tap_clock_sleep result=${if (allowed) "ok" else "skip"} " +
                            "raw=(${e.rawX.toInt()},${e.rawY.toInt()}) " +
                            "sysEnable=${v?.let { systemDoubleTapSleepEnabled(it.context) }} " +
                            "dozing=$isDozing interactive=${v?.let { isInteractive(it) }} " +
                            "bouncer=$bouncerExpansion qs=$qsExpansion " +
                            "panelPx=$panelExpansionPx ime=${v?.let { isInputMethodShowing(it) }} " +
                            "inClock=${v?.let { isTapInsideClock(it, e) }} " +
                            "liveClock=${PixelClockHooks.isTapInsideLiveClock(e.rawX, e.rawY)} " +
                            "nativeClock=${PixelClockHooks.isTapInsideNativeClock(e.rawX, e.rawY)}"
                    )
                    if (allowed) goToSleep(v)
                    return true
                }
            }
        ).also { doubleTapDetector = it }
        detector.onTouchEvent(ev)
    }

    /**
     * 仅在**锁屏首页的时钟区域**才允许双击时钟息屏。必须排除的场景：
     *  - **系统设置未开启**：`Settings.System.double_tap_sleep_lockscreen != 1`；
     *  - 息屏显示（AOD）：`isDozing`（ROM 息屏下 isInteractive 可能为 true，仅作辅助）；
     *  - 系统休眠：`PowerManager.isInteractive == false`；
     *  - 密码输入界面：Bouncer 展开度 < 0.9（0=完全展开）；
     *  - QS 面板展开：QS 展开度 > 0.5；
     *  - **输入法全屏（误触修复）**：IMF 正在接受文本 / 输入法窗口可见时禁止——
     *    全屏输入下点击键盘区域会被误判成双击时钟；
     *  - **点击点不在时钟容器上（核心防误触）**：rawX/rawY 必须落在「自绘钟块 ∪ 系统默认钟块」
     *    之一内（[isTapInsideClock]）：PixelClock 开启用其数字∪日期 ink 块，关闭用 ROM 自带
     *    TextClock 布局矩形。两套都无从判定时不命中，绝不用全屏 view 矩形兜底。
     *
     * ★ 关于「通知中心下拉误触」（★ 真机日志修正★）★：
     *   曾额外用 `panelExpansionPx > 24dp*3` 判断通知中心下拉并拦截，但该 ROM 的
     *   `PanelViewController.setExpandedHeight` 在**锁屏首页常驻就传 592~662px**，
     *   远超旧阈值（约 198px），导致双击正常锁屏时钟被恒真误杀（真机日志实证：
     *   bouncer=1.0 / qs=0 / inClock=true / liveClock=true 却 result=skip，唯一坏值
     *   panelPx=592~662）。故移除该绝对 px 门控——防误触改由上面的「真实字形命中」
     *   承担：通知中心下拉后点击落在通知背景时，坐标不在时钟字形 ink 区内，天然放行不了。
     *   panelExpansionPx 仍追踪并写入诊断日志，仅供排查，不再参与放行判定。
     */
    private fun canSleepOnClockTap(view: View, ev: MotionEvent): Boolean =
        systemDoubleTapSleepEnabled(view.context) &&
            !isDozing &&
            isInteractive(view) &&
            bouncerExpansion >= 0.9f &&
            qsExpansion <= 0.5f &&
            !isInputMethodShowing(view) &&
            isTapInsideClock(view, ev)

    /**
     * 输入法（IMF）是否处于显示 / 接受文本状态。两条判据任一成立即为 true：
     *  - `InputMethodManager.isAcceptingText()`：有输入框持有 InputConnection；
     *  - 反射 `mInputMethodWindowVisible`：AOSP 输入法窗口可见标志（isAcceptingText
     *    在全屏输入刚起、尚未建连时可能仍为 false，用此兜底；反射失败保守返回 false）。
     */
    private fun isInputMethodShowing(view: View): Boolean {
        val imm = runCatching {
            view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        }.getOrNull() ?: return false
        if (runCatching { imm.isAcceptingText }.getOrDefault(false)) return true
        return runCatching {
            val f = InputMethodManager::class.java.getDeclaredField("mInputMethodWindowVisible")
            f.isAccessible = true
            f.get(imm) as? Boolean ?: false
        }.getOrDefault(false)
    }

    /**
     * 双击落点是否落在**时钟容器**上——两套时钟取并集，任一命中即放行：
     *  ① PixelClock 自绘钟（[PixelClockHooks.isTapInsideLiveClock]：数字 ∪ 日期 ink + 相对容错）；
     *  ② 系统默认钟（[PixelClockHooks.isTapInsideNativeClock]：ROM 自带 TextClock 布局矩形 + 容错），
     *     满足用户「系统默认自带的时钟也要包括在内」。
     *
     * 命中区都对应「点击后不弹『向上滑动即可打开』提示的时钟那块」，而非只有字体笔画，
     * 且全部由实测矩形 + 无量纲比例推导，零绝对 dp/px。
     *
     * ★ 绝不再用事件接收 `view`（顶层全屏 `NotificationShadeWindowView`）的矩形兜底★：
     *   它等于整屏，会让点击任意壁纸区也息屏；两套时钟都无从判定时一律不命中。
     *   PixelClock 的 View 挂在全屏 `big_clock_container`，与该 `view` 无包含关系——这也正是
     *   早期「拿 view 矩形导致只有状态栏/通知中心命中」误判的根因，已彻底摒弃。
     */
    private fun isTapInsideClock(view: View, ev: MotionEvent): Boolean {
        // ① PixelClock 自绘时钟（数字 ∪ 日期块，含相对容错）——PixelClock 开启时生效。
        val live = runCatching {
            PixelClockHooks.isTapInsideLiveClock(ev.rawX, ev.rawY)
        }.getOrNull()
        if (live != null) return live

        // ② 系统默认时钟（ROM 自带 TextClock 布局矩形 + 相对容错）——PixelClock 未接管时生效。
        //    用户要求「系统默认自带的时钟也要包括在内」。
        val native = runCatching {
            PixelClockHooks.isTapInsideNativeClock(ev.rawX, ev.rawY)
        }.getOrNull()
        if (native != null) return native

        // ★ 不再用事件接收 View（顶层全屏 NotificationShadeWindowView）的矩形兜底★：
        //   那等于整个屏幕，会导致点击任意壁纸区也息屏。两套时钟都无从判定时一律不命中。
        return false
    }

    /**
     * 系统侧门控（设计要求）：只有 [android.provider.Settings.System] 里的
     * `double_tap_sleep_lockscreen == 1` 才允许本模块的双击息屏生效。
     *
     * 模块开关开启但该键缺失 / 为 0 时一律不生效，避免模块比 ROM 自己的
     * 「双击息屏」设置更激进。读取失败（权限、键不存在）保守按未开启处理。
     * 不缓存：该值可能随时在 ROM 设置里切换，双击时才读一次，开销可忽略。
     */
    private fun systemDoubleTapSleepEnabled(ctx: Context): Boolean = runCatching {
        android.provider.Settings.System.getInt(
            ctx.contentResolver, SETTING_DOUBLE_TAP_SLEEP_LOCKSCREEN, 0
        ) == 1
    }.getOrDefault(false)

    private fun isInteractive(view: View): Boolean = runCatching {
        val pm = view.context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isInteractive ?: false
    }.getOrDefault(false)

    /**
     * 让设备休眠。`PowerManager.goToSleep(long)` 是隐藏 API，反射调用；
     * 需要 `android.permission.DEVICE_POWER`，SystemUI 进程持有该权限。
     */
    private fun goToSleep(view: View) {
        runCatching {
            val pm = view.context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return
            PowerManager::class.java
                .getMethod("goToSleep", Long::class.javaPrimitiveType)
                .invoke(pm, SystemClock.uptimeMillis())
        }
    }

    /** AOD（息屏显示）追踪。
     *  ★ 不挂 `StatusBarStateControllerImpl#setIsDozing(boolean)`：本机（OnyxUI 等 ROM）该方法经
     *  libxposed 反射回放原生实现时会抛 ClassCastException（n4.l cannot be cast to Boolean），
     *  且异常发生在原生方法体内，导致 SystemUI 反复崩溃 → 框架进入安全模式。故改为「屏幕交互态广播」
     *  推断 dozing：AOD/息屏下设备非交互（isInteractive=false）即视为 dozing，与锁屏时钟门控口径一致，
     *  且对 ROM 原生 dozing 流程零侵入、零崩溃风险。广播接收器在首次拿到 systemui Context 时懒注册一次。 */
    private fun installDozingTracker(module: YukiModule, cl: ClassLoader) {
        if (dozeTrackInstalled) return
        dozeTrackInstalled = true
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_doze_tracker_proxy " +
                "target=screen_interactive_broadcast"
        )
    }

    /** 首次拿到 Context 时懒注册屏幕交互态广播，维护 [isDozing]（AOD/息屏下非交互 → dozing=true）。 */
    private fun ensureInteractiveReceiver(ctx: Context?) {
        if (interactiveReceiverInstalled) return
        val appCtx = ctx?.applicationContext ?: return
        interactiveReceiverInstalled = true
        // ★ 250：注册前先同步一次当前交互态。ACTION_SCREEN_OFF 是瞬时广播，
        //   若接收器注册晚于本次息屏（SystemUI 启动晚 / install 时机靠后），
        //   会永远漏掉这次 dozing，导致「息屏后 AOD scrim 不显示」。
        runCatching {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null) isDozing = !pm.isInteractive
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val br = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> isDozing = false
                    Intent.ACTION_SCREEN_OFF -> isDozing = true
                }
            }
        }
        runCatching { appCtx.registerReceiver(br, filter) }
    }

    /**
     * 250：锁屏壁纸遮罩功能自己也要可靠拿到 dozing 信号。
     *
     * [isDozing] 原只由「双击时钟息屏」路径懒注册广播（feedDoubleTap →
     * [ensureInteractiveReceiver]）；本功能开启而双击功能关闭时，广播根本没注册，
     * isDozing 恒为 false。这里用 `ActivityThread.currentApplication()` 主动注册一次，
     * 并在 [installWallpaperScrimBase] 的回调里再兜底一次（运行时 Application 必定就绪）。
     * 幂等：[ensureInteractiveReceiver] 自带 `interactiveReceiverInstalled` 守卫。
     */
    private fun ensureScrimInteractiveReceiver() {
        if (interactiveReceiverInstalled) return
        val ctx = runCatching {
            Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null) as? Context
        }.getOrNull()
        if (ctx != null) ensureInteractiveReceiver(ctx)
    }

    /** Keyguard 显示状态追踪：hook `KeyguardStateControllerImpl.isShowing()`。
     *  这是「是否真正处于锁屏」最可靠的信号——在其它 App 里（keyguard 已解除）为 false，
     *  拉起密码盘 / QS 时仍为 true（keyguard 还在）。配合 dozing，即得到与锁屏时钟完全一致的
     *  显示/隐藏门控（见 [isLockscreen]）。 */
    private fun installKeyguardStateLs(module: YukiModule, cl: ClassLoader) {
        if (keyguardTrackInstalled) return
        keyguardTrackInstalled = true
        val cls = runCatching { cl.loadClass(CLS_KEYGUARD_STATE_LS) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found " +
                    "cls=$CLS_KEYGUARD_STATE_LS label=keyguard_tracker")
            return
        }
        val m = runCatching { cls.getDeclaredMethod("isShowing") }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=method_not_found " +
                    "cls=$CLS_KEYGUARD_STATE_LS#isShowing label=keyguard_tracker")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("lockscreen_keyguard_tracker")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            // 兜底：与 doze 同理，任何异常都不外泄（避免 SystemUI 反复崩溃进入安全模式）。
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
            .intercept { chain ->
                val showing = runCatching { chain.proceed() as? Boolean }
                    .getOrNull() ?: keyguardShowingLs
                keyguardShowingLs = showing
                showing
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_keyguard_tracker " +
                "target=$CLS_KEYGUARD_STATE_LS#isShowing")
    }

    // ---- 2. 解锁界面背景：模糊壁纸（跟随上滑）----

    private fun installUnlockBackground(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_BOUNCER) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found cls=$CLS_BOUNCER label=unlock_bg"
            )
            return
        }
        bouncerRootField = runCatching {
            cls.getDeclaredField(FLD_M_ROOT).apply { isAccessible = true }
        }.getOrNull()

        val inflateView = runCatching { cls.getDeclaredMethod("inflateView") }.getOrNull()
        if (inflateView != null) {
            module.hook(inflateView)
                .setId("lockscreen_unlock_bg_inflate")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    val root = bouncerRootField?.get(chain.thisObject) as? View
                    if (root != null) {
                        bouncerCtx = root.context
                        // 首帧后再应用：此时已挂到 Window，跨窗口模糊 Drawable 才能创建。
                        root.post { runCatching { ensureBackgroundDecor(module, root) } }
                    }
                    null
                }
            HookLog.i(module, TAG,
                "event=lockscreen_install result=ok id=lockscreen_unlock_bg_inflate " +
                    "target=$CLS_BOUNCER#inflateView"
            )
        }

        val setExpansion = runCatching {
            cls.getDeclaredMethod("setExpansion", Float::class.javaPrimitiveType)
        }.getOrNull()
        if (setExpansion != null) {
            module.hook(setExpansion)
                .setId("lockscreen_unlock_bg_expansion")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    val fraction = (chain.args.getOrNull(0) as? Float) ?: 1f
                    bouncerExpansion = fraction.coerceIn(0f, 1f)
                    runCatching {
                        onBouncerExpansion(module, chain.thisObject, fraction)
                    }
                    null
                }
            HookLog.i(module, TAG,
                "event=lockscreen_install result=ok id=lockscreen_unlock_bg_expansion " +
                    "target=$CLS_BOUNCER#setExpansion"
            )
        }

        val hide = runCatching {
            cls.getDeclaredMethod("hide", Boolean::class.javaPrimitiveType)
        }.getOrNull()
        if (hide != null) {
            module.hook(hide)
                .setId("lockscreen_unlock_bg_hide")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    // stayOnScreen=true：退回锁屏界面（a11 密码盘按返回键）；false：拉起解锁。
                    val stay = (chain.args.getOrNull(0) as? Boolean) ?: false
                    chain.proceed()
                    bouncerVisible = false
                    runCatching { onBouncerHide(module, chain.thisObject, stay) }
                    null
                }
            HookLog.i(module, TAG,
                "event=lockscreen_install result=ok id=lockscreen_unlock_bg_hide " +
                "target=$CLS_BOUNCER#hide"
            )
        }

        // ★ show(Z) / show(ZZ)：维护 bouncerVisible（不依赖 expansion 回调时序），
        //   并在 show 后补试模糊接管——inflateView 时 mRoot 可能尚未 attach 到窗口，
        //   跨窗口模糊 Drawable 创建不出来（ViewRootImpl 为 null）。「每次进入有几率
        //   完全不生效」的另一根因，这里逐次重试直到接管成功。
        val showHooks = listOf(
            runCatching { cls.getDeclaredMethod("show", Boolean::class.javaPrimitiveType) }.getOrNull(),
            runCatching { cls.getDeclaredMethod("show", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType) }.getOrNull(),
        ).filterNotNull()
        showHooks.forEach { m ->
            module.hook(m)
                .setId("lockscreen_unlock_bg_show")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    bouncerVisible = true
                    runCatching {
                        val root = bouncerRootField?.get(chain.thisObject) as? View
                        if (root != null) {
                            bouncerCtx = root.context
                            if (!blurDrawables.containsKey(root)) {
                                // show 路径里 ensureView 已跑完；再 post 一帧等 attach 稳定。
                                root.post { runCatching { ensureBackgroundDecor(module, root) } }
                            }
                        }
                    }
                    null
                }
        }
        if (showHooks.isNotEmpty()) {
            HookLog.i(module, TAG,
                "event=lockscreen_install result=ok id=lockscreen_unlock_bg_show " +
                    "targets=${showHooks.size}"
            )
        }
    }

    /**
     * `inflateView` / `show` / 展开度回调后统一接管 `mRoot` 的背景装饰：
     *  - **模糊壁纸**（子开关开启时）：把 mRoot 背景换成系统跨窗口模糊 Drawable，初始半径 0，
     *    随上滑进度增长（见 [onBouncerExpansion]）。创建失败则放弃模糊、保留透明背景。
     *  - **背景遮罩**（总开关开启时）：在 mRoot 第一个子位插入本模块自建的压暗层
     *    （见 [ensureMask]）。原生两块遮罩已由 [applyBouncerScrimState] 强制隐藏，
     *    压暗完全由本层承载，alpha = (100 - 不透明度)/100，因此 100% 完全透出壁纸、越低越暗，
     *    且开「背景遮罩莫奈取色」时底色是莫奈淡色调。
     *
     * 调用时机：inflateView 首帧、show 补试、每帧展开度回调（模糊未接管时逐帧重试直到成功）。
     */
    private fun ensureBackgroundDecor(module: YukiModule, root: View) {
        if (!enabled(module, NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, false)) {
            // 总开关关闭：任何先前接管都要还原（模糊背景 + 自建遮罩）。
            if (blurDrawables.containsKey(root)) restoreRoot(root)
            removeMask(root)
            return
        }

        // ---- 模糊壁纸（子开关）----
        if (enabled(module, NevisConfig.KEY_UNLOCK_BG_BLUR, false)) {
            if (!blurDrawables.containsKey(root)) {
                val blur = getBlurDrawable(root, 0)   // 初始半径 0，随上滑进度增长
                if (blur == null) {
                    HookLog.w(module, TAG,
                        "event=unlock_bg result=fallback reason=blur_unavailable")
                } else {
                    originalBg[root] = root.background
                    root.background = blur
                    lastRadius[root] = 0
                    HookLog.i(module, TAG, "event=unlock_bg result=ok mode=blur_track")
                }
            }
        } else if (blurDrawables.containsKey(root)) {
            restoreRoot(root)   // 模糊子开关被关：还原背景、撤掉模糊
        }

        // ---- 自建背景遮罩（总开关）----
        ensureMask(module, root)
    }

    /**
     * 展开度回调：expansion 1=完全隐藏、0=完全展开。
     *  - **模糊半径** = 目标值 × (1 - expansion)：跟随手指上滑程度渐增到目标值。
     *  - **自建遮罩 alpha** = 基础不透明度 × (1 - expansion)：同样跟随滑动从 0 渐进到目标，
     *    不复用固定淡入（固定淡入不会跟着手指走，体感是"硬切"）。
     *  两者解耦：遮罩跟随滑动**与模糊子开关无关**（模糊关、仅遮罩开时也要跟着滑动）。
     */
    private fun onBouncerExpansion(module: YukiModule, bouncer: Any?, expansion: Float) {
        if (!enabled(module, NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, false)) return
        val root = bouncerRootField?.get(bouncer) as? View ?: return
        val progress = (1f - expansion).coerceIn(0f, 1f)

        // 遮罩始终跟随滑动（无论模糊是否开启）。
        if (maskViews.containsKey(root)) {
            maskViews[root]?.alpha = maskBaseAlpha(module) * progress
        } else {
            // 遮罩尚未创建（inflateView 早于首帧展开回调）：先补建，alpha 按当前进度定值。
            runCatching { ensureBackgroundDecor(module, root) }
        }

        // 模糊壁纸（子开关）：未接管时逐帧重试直到 attach 成功，再按进度设半径。
        if (enabled(module, NevisConfig.KEY_UNLOCK_BG_BLUR, false)) {
            if (!blurDrawables.containsKey(root)) {
                // 尚未接管：inflateView 时大概率还没 attach（跨窗口模糊创建失败被放弃）。
                runCatching { ensureBackgroundDecor(module, root) }
                if (!blurDrawables.containsKey(root)) return
            }
            // 收尾动画在跑时以动画为准，不叠加滑动更新。
            if (releaseAnimators.containsKey(root)) return
            val target = intOf(module, NevisConfig.KEY_UNLOCK_BG_BLUR_RADIUS, 25).coerceIn(0, 150)
            val radius = (target * progress).toInt()
            if (lastRadius[root] == radius) return
            getBlurDrawable(root, radius) ?: return
            lastRadius[root] = radius
            HookLog.d(module, TAG, "event=unlock_blur_track radius=$radius progress=$progress")
        }
    }

    /**
     * bouncer 隐藏。
     *  - `stay == true`（退回锁屏界面，a11 密码盘按返回键）：把模糊 Drawable 与自建遮罩层
     *    从 `mRoot` 转移到本模块自建、挂在 `mRoot` 同一父容器上的覆盖层，再在覆盖层上把模糊半径
     *    与遮罩 alpha 一起渐变到 0（[BLUR_RELEASE_DURATION_MS] = 400ms 淡出），结束后销毁。
     *    —— 为什么转移见下方旧注释；转移后动画期间覆盖层持续可见，渐变才看得到。
     *  - `stay == false`（拉起解锁）：不渐变、直接还原（屏幕本就切走，硬切无意义），与旧行为一致。
     *
     * bouncer 的 `mRoot` 在 `hide()` 之后会被系统立刻置为 INVISIBLE 并从窗口移除，
     * 模糊若仍画在 `mRoot.background` 上，半径动画期间视图不再重绘 → 视觉「硬切消失」；
     * 覆盖层由本模块完全掌控生命周期可避免。
     */
    private fun onBouncerHide(module: YukiModule, bouncer: Any?, stay: Boolean) {
        val root = bouncerRootField?.get(bouncer) as? View ?: return
        val blur = blurDrawables[root]
        val mask = maskViews[root]
        if (blur == null && mask == null) return   // 模糊与遮罩都未接管，无需还原

        releaseAnimators.remove(root)?.cancel()

        // 拉起解锁：直接还原，不做渐变（避免遮挡切换动画）。
        if (!stay) {
            restoreRoot(root)
            removeMask(root)
            HookLog.d(module, TAG, "event=unlock_blur_release result=instant reason=unlock")
            return
        }

        val parent = root.parent as? ViewGroup
        if (parent == null) {
            // 极端：父容器已不在，直接隐藏并销毁模糊、还原原始背景、移除遮罩。
            runCatching { blur?.let { blurSetVisible?.invoke(it, false, false) } }
            restoreRoot(root)
            removeMask(root)
            return
        }

        // 移交所有权：mRoot 不再持有模糊 / 遮罩，覆盖层接管（避免一个 Drawable 同时挂两个 View）。
        blurDrawables.remove(root)
        lastRadius.remove(root)
        originalBg.remove(root)
        maskViews.remove(root)
        runCatching { root.background = null }
        runCatching { (mask?.parent as? ViewGroup)?.removeView(mask) }

        val from = lastRadius[root] ?: 0
        val maskFrom = mask?.alpha ?: 0f
        val overlay = FrameLayout(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        if (blur != null) overlay.background = blur
        if (mask != null) overlay.addView(mask, 0)   // 遮罩置于模糊背景之上
        // 插到 mRoot 所在位置，使其覆盖 bouncer 区域（mRoot 若已移除则追加到父容器末尾）。
        val idx = parent.indexOfChild(root)
        if (idx >= 0) parent.addView(overlay, idx) else parent.addView(overlay)

        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = BLUR_RELEASE_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                val p = (a.animatedValue as? Float) ?: 1f
                if (blur != null) runCatching { setBlurRadius?.invoke(blur, ((1f - p) * from).toInt()) }
                if (mask != null) mask.alpha = maskFrom * (1f - p)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) =
                    finishBlurRelease(module, parent, overlay, blur, mask, root)
                override fun onAnimationCancel(animation: Animator) =
                    finishBlurRelease(module, parent, overlay, blur, mask, root)
            })
        }
        releaseAnimators[root] = anim
        anim.start()
        HookLog.d(module, TAG,
            "event=unlock_blur_release from=$from mask_from=$maskFrom " +
            "duration=$BLUR_RELEASE_DURATION_MS overlay=true")
    }

    /** 收尾：隐藏并移除覆盖层、销毁模糊 Drawable、清本模块按实例缓存。 */
    private fun finishBlurRelease(
        module: YukiModule,
        parent: ViewGroup,
        overlay: View,
        blur: Drawable?,
        mask: View?,
        root: View,
    ) {
        runCatching { blur?.let { blurSetVisible?.invoke(it, false, false) } }
        runCatching { parent.removeView(overlay) }
        blurDrawables.remove(root)
        lastRadius.remove(root)
        releaseAnimators.remove(root)
        HookLog.d(module, TAG, "event=unlock_blur_release result=done")
    }

    /** 还原 mRoot 原始背景并清理所有按实例缓存的接管状态。 */
    private fun restoreRoot(root: View) {
        originalBg.remove(root)?.let { runCatching { root.background = it } }
        blurDrawables.remove(root)
        lastRadius.remove(root)
    }

    /**
     * 确保 bouncer 的 `mRoot` 下挂有本模块自建的压暗层（遮罩）：
     *  - 在 mRoot 第一个子位插入（内容之下、模糊背景之上），MATCH_PARENT 铺满。
     *  - 底色：开「背景遮罩莫奈取色」→ 莫奈淡色调；否则纯黑。
     *  - alpha = 不透明度/100（100% = 完全压暗，0% = 透出壁纸），并**乘以上滑进度**
     *    (1 - expansion) —— 跟随手指滑动从 0 渐进到目标值，不复用固定淡入（避免硬切感）。
     *  - 总开关关闭时调用方负责移除（见 [ensureBackgroundDecor] / [removeMask]）。
     */
    private fun ensureMask(module: YukiModule, root: View) {
        val vg = root as? ViewGroup ?: return
        var mask = maskViews[root]
        val needCreate = mask == null || mask.parent !== vg
        if (needCreate) {
            mask?.let { (it.parent as? ViewGroup)?.removeView(it) }
            mask = View(vg.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
            vg.addView(mask, 0)   // 内容之下、模糊背景之上
            maskViews[root] = mask
            HookLog.i(module, TAG, "event=unlock_mask result=created")
        }
        // 底色：背景遮罩莫奈取色已**强制开启**，浓度由「染色浓度」调节
        // （0% = 纯中性黑/白，100% = 完全莫奈染色），不再有纯黑分支（避免关闭取色后全黑）。
        val color = pastelScrimColor(module, vg.context, monetConcentration(module))
        mask.setBackgroundColor(color)
        // alpha 跟随上滑进度：100% 不透明度 → 目标 alpha=1（完全压暗），0% → 透出壁纸。
        mask.alpha = maskBaseAlpha(module) * (1f - bouncerExpansion).coerceIn(0f, 1f)
    }

    /** 解锁界面背景遮罩染色浓度（0~100，默认 50，受上层「不透明度」门控）。 */
    private fun monetConcentration(module: YukiModule): Int {
        val p = runCatching { module.getRemotePreferences(PREFS) }.getOrNull() ?: return 50
        return runCatching { p.getInt(NevisConfig.KEY_UNLOCK_BG_MONET_CONCENTRATION, 50) }
            .getOrDefault(50).coerceIn(0, 100)
    }

    /** 遮罩基础不透明度 = 配置「不透明度」/100（100% = 完全压暗，0% = 透出壁纸）。 */
    private fun maskBaseAlpha(module: YukiModule): Float {
        val op = intOf(module, NevisConfig.KEY_UNLOCK_BG_OPACITY, 100).coerceIn(0, 100)
        return (op / 100f).coerceIn(0f, 1f)
    }

    /** 移除并销毁某个 mRoot 下的自建遮罩层（总开关关闭 / 解锁时清理）。 */
    private fun removeMask(root: View) {
        maskViews.remove(root)?.let { runCatching { (it.parent as? ViewGroup)?.removeView(it) } }
    }

    // ---- 3. 解锁界面背景不透明度（缩放 ROM 前置遮罩）----

    /**
     * bouncer 背景不透明度 —— **在 ScrimState 源头强制隐藏两块原生遮罩**。
     *
     * 反编译实证：bouncer 显示时 `ScrimController.transitionTo(BOUNCER / BOUNCER_SCRIMMED)`，
     * 两个状态的 `prepare` 把遮罩目标 alpha 写到 `mFrontAlpha` / `mBehindAlpha`
     * （scrimmed 态 front=1.0，普通态 behind=front=1.0，tint 是 ROM 的纯黑色）。
     * 在 `prepare` 后把两块**都强制置 0**，ROM 原生压暗即被完全接管。
     *
     * 真正的「背景不透明度」与「莫奈取色」改由本模块**自建遮罩层**承载（见 [ensureMask]）：
     * 它挂在 bouncer 的 `mRoot` 内（内容之下、模糊背景之上），alpha = (100 - 不透明度)/100，
     * 开「背景遮罩莫奈取色」时底色是莫奈淡色调。这样 100% 完全透出壁纸（无黑遮罩），
     * 越低越暗，且淡入淡出无硬切。原生两块遮罩被强制隐藏后绝不会残留黑色。
     *
     * `$3`(BOUNCER) / `$4`(BOUNCER_SCRIMMED) 都是 bouncer 专属状态，QS / 通知不会进入，
     * 不会误伤其它界面。AOD / 锁屏首页（KEYGUARD `$2`）不受影响。
     * 总开关关闭时不接管（运行期 [applyBouncerScrimState] 直接交还 ROM）。
     */
    private fun installBouncerScrimState(module: YukiModule, cl: ClassLoader) {
        val base = runCatching { cl.loadClass(CLS_SCRIM_STATE) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found " +
                    "cls=$CLS_SCRIM_STATE label=bouncer_scrim_state"
            )
            return
        }
        val fFrontAlpha = runCatching { base.getDeclaredField(FLD_FRONT_ALPHA) }
            .getOrNull()?.apply { isAccessible = true }
        val fBehindAlpha = runCatching { base.getDeclaredField(FLD_BEHIND_ALPHA) }
            .getOrNull()?.apply { isAccessible = true }
        if (fFrontAlpha == null || fBehindAlpha == null) {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=field_not_found " +
                    "cls=$CLS_SCRIM_STATE#mFrontAlpha/mBehindAlpha label=bouncer_scrim_state"
            )
            return
        }

        val targets = listOf(CLS_SCRIM_STATE_BOUNCER, CLS_SCRIM_STATE_SCRIMMED)
            .mapNotNull { name -> runCatching { cl.loadClass(name) }.getOrNull() }
        var installed = 0
        for (stateCls in targets) {
            val prepare = runCatching {
                stateCls.getDeclaredMethod("prepare", base)
            }.getOrNull() ?: continue
            prepare.isAccessible = true
            module.hook(prepare)
                .setId("lockscreen_bouncer_scrim_state_$installed")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    runCatching {
                        applyBouncerScrimState(module, chain.thisObject, fFrontAlpha, fBehindAlpha)
                    }
                    null
                }
            installed++
        }
        if (installed == 0) {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=prepare_not_found " +
                    "label=bouncer_scrim_state"
            )
            return
        }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_bouncer_scrim_state " +
                "targets=$installed"
        )
    }

    /**
     * prepare 后处理：**强制隐藏 bouncer 的两块原生遮罩**（front + behind 都置 0）。
     *
     * ROM 原生压暗（纯黑）全部交还本模块自建遮罩层（见 [ensureMask]）承载——
     * 它的 alpha = (100 - 不透明度)/100，开「背景遮罩莫奈取色」时底色是莫奈淡色调。
     * 这样不再依赖还原/缩放 ROM 的遮罩，绝不会残留黑色遮罩，且淡入淡出无硬切。
     *
     * 总开关关闭时不接管，直接交还 ROM 原生遮罩（不修改任何 alpha）。
     */
    private fun applyBouncerScrimState(
        module: YukiModule,
        state: Any?,
        fFrontAlpha: Field,
        fBehindAlpha: Field,
    ) {
        if (state == null) return
        if (!enabled(module, NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, false)) return
        // 强制隐藏两块原生遮罩，改由自建层承载压暗（解锁界面背景不透明度特性）。
        // 注意：此处 behind 一律置 0，绝不使用「锁屏壁纸遮罩优化」的不透明度——
        // 锁屏壁纸遮罩只作用于 KEYGUARD / AOD 等锁屏相关状态，密码输入界面由本特性自建层承载，
        // 二者互不影响，避免锁屏遮罩误改密码界面背景。
        fFrontAlpha.setFloat(state, 0f)
        fBehindAlpha.setFloat(state, 0f)
    }

    /**
     * 锁屏壁纸遮罩（scrim_behind）不透明度接管。
     *
     * 方案（基于系统界面 11 反编译，非 oplus / los24）：
     * `ScrimController` 锁屏壁纸遮罩的唯一不透明度来源是 `ScrimState.getBehindAlpha()`——
     * `applyExpansionToAlpha` 以 `state.getBehindAlpha()` 作为 behind alpha 基准，
     * 静止态 / 展开插值 / 状态切换三条路径都用它。因此从这里介入：把 [scrimManagedStates]
     * 内的状态（`KEYGUARD` + 息屏显示 `AOD` / `PULSING` 等）的 `getBehindAlpha()` 返回值
     * 直接换成配置指定的**绝对不透明度**（不透明度 / 100），其余状态（BOUNCER 密码界面 /
     * 亮屏后的 UNLOCKED 等）一律返回 ROM 原值。★ 250：门控用
     * [isScrimTakeoverState]（枚举白名单 + dozing 兜底），未锁定息屏也纳入。
     *
     * 这样做的好处：
     *   · 滑块是「绝对值」：100% = 完全压暗(alpha 1.0)，0% = 不压暗，不再相对默认不透明度
     *     （旧实现 `不透明度×(1−qsExpansion)` 在 100% 时等于系统默认，正是问题所在）；
     *   · 平滑无硬切：ROM 自身的状态机与动画（transitionTo / applyExpansionToAlpha 的插值）继续
     *     驱动过渡，我们只是改了「目标值」，不每帧覆盖 setViewAlpha，所以不会出现硬切；
     *   · 不被 blur 顶掉：不再与 ROM 的模糊层 / 每帧 setViewAlpha 抢着写 alpha，互不冲突；
     *   · 密码界面 / 解锁后遮罩完整交还 ROM，无泄漏、无丢失。
     *
     * ★ 252 注：以上三点仍是本**上游** hook 的行为，但单靠它不足以保证最终值 ——
     *   `updateScrims()` 会把 `mBehindAlpha` 强制改成 1.0。最终落点由
     *   [installWallpaperScrimFinal] 的前置（改字段 + 入参，让 ROM 动画终点正确）
     *   与后置（字段同步 + setViewAlpha 兜底）共同负责，两者同为「改目标值」而非
     *   逐帧抢写，因此上面「无硬切 / 不抢写」的结论依然成立。
     *
     * ★ 把 AOD / PULSING 一并纳入接管的原因：屏幕超时后 SystemUI 先进入 dozing
     *   （AOD / PULSING），约 5 秒后才真正锁定切回 KEYGUARD。旧实现只认 KEYGUARD，
     *   AOD 阶段 behind 遮罩交还 ROM（dozing 下 ROM 常把 behind 置 0、靠 front 黑遮盖屏），
     *   于是「息屏后 scrim 消失、壁纸露出来，锁定后才恢复」。纳入后整个息屏→锁定过程
     *   behind 遮罩始终维持配置值；只改 behind / lerp 基准，不碰 front alpha，
     *   AOD 原生黑遮不受影响。
     */
    private fun installWallpaperScrimTakeover(module: YukiModule, cl: ClassLoader) {
        // 锁定 ScrimState 类与 KEYGUARD 枚举实例（唯一身份，不依赖合成类名）。
        val stateCls = runCatching { cl.loadClass(CLS_SCRIM_STATE) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found " +
                    "cls=$CLS_SCRIM_STATE label=wallpaper_scrim")
            return
        }
        keyguardStateInstance = runCatching { stateCls.getField("KEYGUARD").get(null) }.getOrNull()
        val getBehindAlpha = runCatching { stateCls.getDeclaredMethod("getBehindAlpha") }
            .getOrNull()?.also { it.isAccessible = true } ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=getBehindAlpha_not_found label=wallpaper_scrim")
            return
        }
        module.hook(getBehindAlpha)
            .setId("lockscreen_wallpaper_scrim_alpha")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val orig = (chain.proceed() as? Float) ?: 0f
                // ★ 门控从「仅 KEYGUARD」放宽为「KEYGUARD + AOD/PULSING 等锁屏相关状态」：
                //   息屏(AOD) 与锁定(KEYGUARD) 全程用同一绝对不透明度压暗壁纸，scrim 不再消失。
                // ★ 250：再叠加 dozing 兜底 —— 未锁定息屏时状态是 OFF / UNLOCKED，
                //   也要接管，否则 AOD 的 scrim 消失（见 isScrimTakeoverState）。
                //   BOUNCER / BOUNCER_SCRIMMED 等仍不接管，原样返回 ROM 值。
                if (isScrimTakeoverState(chain.thisObject)) {
                    val op = lockscreenScrimOpacity(module)
                    if (op > 0) return@intercept (op / 100f)
                }
                orig
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_wallpaper_scrim_alpha method=ScrimState#getBehindAlpha")
    }

    /**
     * 锁屏静止态壁纸压暗基准同步（与 [installWallpaperScrimTakeover] 配套）。
     *
     * 系统界面 11 反编译实证：`ScrimController.applyExpansionToAlpha()` 里
     *   `mBehindAlpha = lerp(mDefaultScrimAlpha, state.getBehindAlpha(), fraction)`
     * 即「静止态(fraction=0)的壁纸遮罩 alpha = mDefaultScrimAlpha（系统默认 0.5/0.85）」，
     * 而 `getBehindAlpha()` 仅在完全展开(fraction=1)那一端生效。所以只 hook `getBehindAlpha()`
     * 时，锁屏静止态压暗恒为系统默认——表现为「滑块相对/无效/硬切」。
     *
     * 本 hook 在 `applyExpansionToAlpha` 执行前，把 `ScrimController.mDefaultScrimAlpha` 这个
     * lerp 基准同步成配置指定的**绝对不透明度**（[scrimManagedStates] 内的状态，与
     * [installWallpaperScrimTakeover] 完全同口径，否则 AOD 静止态仍会用系统默认值而露出壁纸）。这样：
     *   · 静止态：mBehindAlpha = lerp(我们的alpha, getBehindAlpha(), 0) = 我们的 alpha（绝对、受滑块控制）；
     *   · 下拉 QS 展开：随 fraction 平滑过渡到 getBehindAlpha()（同样被我们接管为绝对 alpha），无硬切；
     *   · 因只改「源头基准值」、不每帧覆写 setViewAlpha，所以与 ROM 模糊层/动画互不冲突、不被顶掉。
     * `mDefaultScrimAlpha` 是 final 只设一次，故每帧在 applyExpansionToAlpha 里同步，保证滑块实时生效。
     * ★ 252 注：本 hook 只负责 UNLOCKED / BUBBLE 分支的 lerp 基准，最终值仍由
     *   [installWallpaperScrimFinal] 兜底（见 252 章节）；两者都是改目标值，不逐帧抢写。
     */
    private fun installWallpaperScrimBase(module: YukiModule, cl: ClassLoader) {
        val ctrlCls = runCatching { cl.loadClass(CLS_SCRIM_CTRL) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found cls=$CLS_SCRIM_CTRL label=wallpaper_scrim_base")
            return
        }
        val fDefault = runCatching { ctrlCls.getDeclaredField("mDefaultScrimAlpha") }.getOrNull()
            ?.also { it.isAccessible = true }
            ?: run {
                HookLog.w(module, TAG,
                    "event=lockscreen_install result=skip reason=field_not_found " +
                        "cls=$CLS_SCRIM_CTRL#mDefaultScrimAlpha label=wallpaper_scrim_base")
                return
            }
        fScrimMState = runCatching { ctrlCls.getDeclaredField("mState") }.getOrNull()?.also { it.isAccessible = true }
        val m = runCatching { ctrlCls.getDeclaredMethod("applyExpansionToAlpha") }.getOrNull()
            ?.also { it.isAccessible = true }
            ?: run {
                HookLog.w(module, TAG,
                    "event=lockscreen_install result=skip reason=applyExpansionToAlpha_not_found label=wallpaper_scrim_base")
                return
            }
        module.hook(m)
            .setId("lockscreen_wallpaper_scrim_base")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val self = chain.thisObject
                // ★ 250：运行时兜底注册屏幕交互广播（此时 SystemUI Application 必定就绪），
                //   保证 install() 期拿不到 Application 时 dozing 信号也不缺。
                ensureScrimInteractiveReceiver()
                // ★ 250：首次回调、任何写入之前记录 ROM 原始 lerp 基准。
                //   mDefaultScrimAlpha 是 ROM 只设一次的字段，我们改过之后必须
                //   在非接管态还原，否则解锁后的界面会残留配置值。
                if (romDefaultScrimAlpha == null) {
                    runCatching { romDefaultScrimAlpha = fDefault.getFloat(self) }
                }
                if (fScrimMState != null) {
                    val state = runCatching { fScrimMState!!.get(self) }.getOrNull()
                    // ★ 与 getBehindAlpha 完全同门控：KEYGUARD + AOD/PULSING +
                    //   dozing 兜底都同步 lerp 基准，AOD 静止态也维持配置绝对
                    //   不透明度，scrim 不会在息屏瞬间消失。
                    if (isScrimTakeoverState(state)) {
                        // 滑块最左（0 / -1）= 跟随系统，不同步基准。
                        val op = lockscreenScrimOpacity(module)
                        if (op > 0) runCatching {
                            fDefault.setFloat(self, op / 100f)
                        }
                    } else {
                        // ★ 250：退出接管态（亮屏 / 解锁 / OFF）还原 ROM 基准，
                        //   修掉旧实现「改写后从不还原」的残留。
                        romDefaultScrimAlpha?.let {
                            runCatching { fDefault.setFloat(self, it) }
                        }
                    }
                }
                chain.proceed()
                null
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_wallpaper_scrim_base method=ScrimController#applyExpansionToAlpha")
    }

    /**
     * 252：锁屏壁纸遮罩的**最终出口**接管。
     *
     * `ScrimController#updateScrims()` 是 behind alpha 唯一落到 View 上的地方：
     * `setScrimAlpha(mScrimInFront, …)` → `setScrimAlpha(mScrimBehind, mBehindAlpha)`
     * → `setScrimAlpha(mScrimForBubble, …)`，且在此之前可能强制 `mBehindAlpha=1.0f`。
     * `transitionTo()` / `applyExpansionToAlpha()` 里 250 改过的值都会被这里覆盖，
     * 所以必须在 `proceed()` **之后**再钉一次，OFF / UNLOCKED + dozing 才真正生效。
     *
     * 只改 behind（字段 + View alpha），不碰 `mInFrontAlpha`：AOD 原生黑遮、
     * bouncer 自建遮罩层、解锁后的界面全部保持 ROM 原样。
     */
    private fun installWallpaperScrimFinal(module: YukiModule, cl: ClassLoader) {
        val ctrlCls = runCatching { cl.loadClass(CLS_SCRIM_CTRL) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found " +
                    "cls=$CLS_SCRIM_CTRL label=wallpaper_scrim_final")
            return
        }
        val updateScrims = runCatching {
            ctrlCls.getDeclaredMethod("updateScrims").apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=updateScrims_not_found " +
                    "label=wallpaper_scrim_final")
            return
        }
        fScrimBehind = runCatching {
            ctrlCls.getDeclaredField("mScrimBehind").apply { isAccessible = true }
        }.getOrNull()
        val fBehindAlpha = runCatching {
            ctrlCls.getDeclaredField("mBehindAlpha").apply { isAccessible = true }
        }.getOrNull()
        if (fScrimMState == null) {
            fScrimMState = runCatching {
                ctrlCls.getDeclaredField("mState").apply { isAccessible = true }
            }.getOrNull()
        }

        module.hook(updateScrims)
            .setId("lockscreen_wallpaper_scrim_final")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                // ROM 已在本次 updateScrims() 内跑完三个 setScrimAlpha。
                chain.proceed()
                // dozing 信号双兜底：补注册 + 用真实交互态校准（覆盖漏首个 SCREEN_OFF）。
                ensureScrimInteractiveReceiver()
                calibrateDozing()
                val self = chain.thisObject
                val state = runCatching { fScrimMState?.get(self) }.getOrNull()
                val op = lockscreenScrimOpacity(module)
                if (op > 0 && isScrimTakeoverState(state)) {
                    val alpha = op / 100f
                    // 同步字段：ROM 后续若启动 alpha 动画，目标值也是配置值。
                    runCatching { fBehindAlpha?.setFloat(self, alpha) }
                    applyBehindViewAlpha(self, alpha)
                }
                null
            }
        // ★ 252 关键补充：ROM 的 startScrimAnimation() 动画终点取自字段 mBehindAlpha
        //   （getCurrentScrimAlpha(mScrimBehind) 直接读该字段），并不是 setScrimAlpha
        //   的入参。updateScrims() 内部先强制 mBehindAlpha=1.0 再调 setScrimAlpha，
        //   若只做后置 setViewAlpha，ValueAnimator 会在后续帧把 alpha 逐帧拉回 1.0。
        //   故在 setScrimAlpha「前置」同时修正字段与入参：动画终点（TAG_END_ALPHA）、
        //   直写路径 updateScrimColor、dispatchScrimState 三者全部收敛到配置值，
        //   完全不与 ROM 动画抢写，也不会出现每帧硬切。
        val scrimViewCls = runCatching { fScrimBehind?.type }.getOrNull()
        val setScrimAlpha = if (scrimViewCls != null) runCatching {
            ctrlCls.getDeclaredMethod(
                "setScrimAlpha", scrimViewCls, Float::class.javaPrimitiveType!!
            ).apply { isAccessible = true }
        }.getOrNull() else null
        if (setScrimAlpha == null) {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=setScrimAlpha_not_found " +
                    "label=wallpaper_scrim_final")
        } else {
            // private 小方法可能被 ART 内联进 updateScrims()，内联后 hook 不生效
            // （只剩会被 ValueAnimator 拉回的后置兜底）。先反优化，强制走解释器。
            runCatching { module.deoptimize(setScrimAlpha) }
            module.hook(setScrimAlpha)
                .setId("lockscreen_wallpaper_scrim_set_alpha")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val self = chain.thisObject
                    val behind = runCatching { fScrimBehind?.get(self) }.getOrNull()
                    // 只接管 behind 这一次调用；inFront / bubble 一律原样放行。
                    if (behind != null && chain.getArg(0) === behind) {
                        calibrateDozing()
                        val state = runCatching { fScrimMState?.get(self) }.getOrNull()
                        val op = lockscreenScrimOpacity(module)
                        if (op > 0 && isScrimTakeoverState(state)) {
                            val alpha = op / 100f
                            runCatching { fBehindAlpha?.setFloat(self, alpha) }
                            val newArgs = chain.args.toTypedArray()
                            newArgs[1] = alpha
                            return@intercept chain.proceed(newArgs)
                        }
                    }
                    chain.proceed()
                    null
                }
            HookLog.i(module, TAG,
                "event=lockscreen_install result=ok " +
                    "id=lockscreen_wallpaper_scrim_set_alpha " +
                    "method=ScrimController#setScrimAlpha")
        }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_wallpaper_scrim_final " +
                "method=ScrimController#updateScrims")
    }

    /** 252：反射调 `ScrimView.setViewAlpha(F)`，把 behind 遮罩钉在目标不透明度。 */
    private fun applyBehindViewAlpha(self: Any, alpha: Float) {
        val behind = runCatching { fScrimBehind?.get(self) }.getOrNull() ?: return
        val m = mSetBehindViewAlpha ?: runCatching {
            behind.javaClass.getMethod("setViewAlpha", Float::class.javaPrimitiveType)
                .also { mSetBehindViewAlpha = it }
        }.getOrNull() ?: return
        runCatching { m.invoke(behind, alpha) }
    }

    /**
     * 252：用真实交互态校准 [isDozing]。只在明确非交互时置 true ——
     * AOD 下个别 ROM 的 `isInteractive` 可能为 true，亮屏清理由
     * ACTION_SCREEN_ON / USER_PRESENT 负责，避免在这里误清。
     */
    private fun calibrateDozing() {
        if (isScreenOff()) isDozing = true
    }

    /**
     * 253：屏幕非交互（Dozing / Asleep，`PowerManager.isInteractive == false`）兜底信号。
     *
     * [isDozing] 依赖 `ACTION_SCREEN_OFF` 广播；若接收器注册晚于首个息屏事件、
     * 个别 ROM 不发该广播，或 SystemUI 进程在息屏期间被重建，接管门控会一直是
     * false。这里直接读系统交互态，作为与广播正交的第二信号：屏幕确实灭了就接管，
     * 亮屏立刻交还 ROM，与 253 在 MonetQSHooks 侧的门控口径完全一致。
     *
     * 判定失败（拿不到 Application / PowerManager）返回 false，交回原门控，
     * 不误接管。PowerManager 实例缓存，避免每次门控都做一次反射。
     */
    private fun isScreenOff(): Boolean {
        val pm = cachedPowerManager ?: run {
            val ctx = runCatching {
                Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null) as? Context
            }.getOrNull() ?: return false
            val p = runCatching {
                ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            }.getOrNull() ?: return false
            cachedPowerManager = p
            p
        }
        return runCatching { !pm.isInteractive }.getOrDefault(false)
    }

    /**
     * 收集需要由本模块接管壁纸遮罩（scrim_behind）的 `ScrimState` 枚举实例。
     *
     * 白名单策略：
     *  - 必纳 `KEYGUARD`（锁屏时钟界面，保底，反射失败也不丢原有功能）；
     *  - 尝试纳入常见 dozing 状态常量名 `PULSING` / `AOD` / `DOZING` / `DOZE` / `DREAM`；
     *  - 再扫描所有静态枚举常量字段做关键字兜底，覆盖不同 ROM / 系统版本的命名差异。
     * 其余状态（BOUNCER / BOUNCER_SCRIMMED / OFF / UNLOCKED / BRIGHTNESS_MIRROR …）
     * 不纳入枚举白名单；★ 250 起 OFF / UNLOCKED 在「确实息屏」时由
     * [isScrimTakeoverState] 的 dozing 兜底另行接管，不依赖本集合。
     *
     * 只在 [install] 期调用一次，结果整体写入 [scrimManagedStates]，运行期只读。
     * 用「按名反射 + 字段扫描」而非硬编码合成类名（`ScrimState$2` 等），避免 ROM 差异导致漏纳。
     */
    private fun collectManagedScrimStates(module: YukiModule, cl: ClassLoader): Set<Any> {
        val stateCls = runCatching { cl.loadClass(CLS_SCRIM_STATE) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found " +
                    "cls=$CLS_SCRIM_STATE label=scrim_states_collect")
            return emptySet()
        }
        val managed = HashSet<Any>()
        val names = mutableListOf<String>()

        fun addByName(fieldName: String) {
            val inst = runCatching { stateCls.getField(fieldName).get(null) }.getOrNull() ?: return
            if (managed.add(inst)) names.add(fieldName)
        }
        // KEYGUARD 必纳
        addByName("KEYGUARD")
        // dozing / AOD 相关（不同 ROM 命名不一，逐个尝试）
        for (n in arrayOf("PULSING", "AOD", "DOZING", "DOZE", "DREAM")) addByName(n)
        // 关键字兜底：扫描全部静态枚举常量字段，覆盖上述未列举的命名
        runCatching {
            stateCls.fields.forEach { f ->
                if (!java.lang.reflect.Modifier.isStatic(f.modifiers)) return@forEach
                val n = f.name
                if (n == "KEYGUARD" || n.contains("PULSING") || n.contains("AOD") ||
                    n.contains("DOZ") || n.contains("DREAM")) {
                    val inst = runCatching { f.get(null) }.getOrNull()
                    if (inst != null && managed.add(inst)) names.add(n)
                }
            }
        }

        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=scrim_states_collect " +
                "count=${managed.size} states=$names")
        return managed
    }

    /**
     * 该 `ScrimState` 实例是否需要由本模块接管 behind 遮罩。
     * 集合收集成功（至少含 KEYGUARD）时用集合判断；若收集失败（空集，反射不到枚举），
     * 调整到旧的 `keyguardStateInstance` 单一判断，保证原有锁屏遮罩功能不丢。
     */
    private fun isManagedScrimState(state: Any?): Boolean {
        if (state == null) return false
        val managed = scrimManagedStates
        return if (managed.isNotEmpty()) managed.contains(state) else state === keyguardStateInstance
    }

    /**
     * 250：是否需要接管 scrim_behind —— 枚举白名单 **+ dozing 兜底**。
     *
     * 本机 `ScrimState` 还有 `OFF` / `UNLOCKED` 两个枚举。设备设为「息屏后不立即
     * 锁定」时，屏幕超时后 keyguard 未 showing，ScrimController 停在这两个状态
     * 而非切到 AOD（AOD 画面由 DozeMachine 单独画），恰好落在旧白名单之外 →
     * 「AOD 的 scrim 不显示」。因此只要设备确实息屏（[isDozing] = 非交互），
     * 无论当前枚举是什么都维持配置指定的绝对不透明度。
     *
     * [isDozing] 由屏幕交互广播维护（见 [ensureScrimInteractiveReceiver] /
     * [ensureInteractiveReceiver]），亮屏 / 解锁即置 false，接管自动交还 ROM，
     * 不会误伤桌面、下拉 QS、密码界面等。
     */
    private fun isScrimTakeoverState(state: Any?): Boolean =
        isManagedScrimState(state) || isDozing || isScreenOff()

    /** 锁屏壁纸遮罩不透明度：-1=跟随系统，0~100 绝对值（越高越暗）。 */
    private fun lockscreenScrimOpacity(module: YukiModule): Int {
        val schema = readSchema(module)
        val p = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
            ?: return if (schema >= NevisConfig.SCHEMA_VERSION_CURRENT) -1 else 0
        val raw = runCatching { p.getInt(NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY, -1) }.getOrDefault(-1)
        // 返回归一后的 raw：消费方 `if (op > 0)` 对 -1 与 0 都判为「不接管」，两版语义一致。
        return if (schema >= NevisConfig.SCHEMA_VERSION_CURRENT) raw.coerceIn(-1, 100)
               else raw.coerceIn(0, 100)
    }

    /**
     * 配置 schema 版本（App 升级迁移后写入 nevis_prefs）。默认 0 = 旧版
     * （「跟随系统」哨兵为 0）；= [NevisConfig.SCHEMA_VERSION_CURRENT] 表示已统一为 -1。
     * 用于 Hook 侧在升级过渡期按旧/新两套语义解释同一个 raw 值，防止数值错位。
     */
    private fun readSchema(module: YukiModule): Int {
        val v = if (HookConfigCache.contains(NevisConfig.PREFS_SCHEMA_VERSION)) {
            HookConfigCache.getInt(NevisConfig.PREFS_SCHEMA_VERSION, 0)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getInt(NevisConfig.PREFS_SCHEMA_VERSION, 0) }
                .getOrDefault(0)
        }
        return v
    }

    /**
     * 莫奈淡色遮罩色：中性色（浅色白 / 深色黑）与莫奈 `dyeTarget` 按浓度混合。
     * [concentration] 0% = 纯中性（黑/白），100% = 完全呈现带种子色相的莫奈染色目标。
     * 默认 50%（系统平衡档）：既保留莫奈色调，又不至于过艳。取色器不可用（深色/浅色兜底）。
     */
    private fun pastelScrimColor(module: YukiModule, ctx: Context, concentration: Int): Int {
        val dark = isDark(ctx)
        val pal = runCatching { QsColorEngine.build(resolveSeed(module, ctx), dark) }.getOrNull()
            ?: return if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        val neutral = if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        val blend = (concentration.coerceIn(0, 100) / 100f).coerceIn(0f, 1f)
        // 用未减淡的 secondaryContainer 作为染色目标，避免受 QS 背景淡染改动影响
        return blendArgb(neutral, pal.dyeTarget, blend)
    }

    /** 种子解析（与 MonetQSHooks 同口径）：自定义源优先，否则取 ROM 当前 accent1_600。 */
    private fun resolveSeed(module: YukiModule, ctx: Context): Int {
        val p = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
        if (p != null &&
            p.getInt(NevisConfig.KEY_SEED_SOURCE, NevisConfig.SEED_SOURCE_ROM) ==
            NevisConfig.SEED_SOURCE_CUSTOM
        ) {
            val c = p.getInt(NevisConfig.KEY_CUSTOM_SEED, 0)
            if (c != 0) return c
        }
        runCatching {
            val id = ctx.resources.getIdentifier("system_accent1_600", "color", "android")
            if (id != 0) return ctx.getColor(id)
        }
        return NevisConfig.DEFAULT_SEED
    }

    /** 深色检测：UiModeManager（与 MonetQSHooks 同口径，不读易过期的 context config）。 */
    private fun isDark(ctx: Context): Boolean = runCatching {
        val um = ctx.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        um?.nightMode != android.app.UiModeManager.MODE_NIGHT_NO
    }.getOrDefault(false)

    /** 两个 ARGB 颜色按 t∈[0,1] 线性混合（忽略 alpha）。 */
    private fun blendArgb(a: Int, b: Int, t: Float): Int {
        val ar = android.graphics.Color.red(a).toFloat()
        val ag = android.graphics.Color.green(a).toFloat()
        val ab = android.graphics.Color.blue(a).toFloat()
        val br = android.graphics.Color.red(b).toFloat()
        val bg = android.graphics.Color.green(b).toFloat()
        val bb = android.graphics.Color.blue(b).toFloat()
        return android.graphics.Color.rgb(
            (ar + (br - ar) * t).toInt().coerceIn(0, 255),
            (ag + (bg - ag) * t).toInt().coerceIn(0, 255),
            (ab + (bb - ab) * t).toInt().coerceIn(0, 255),
        )
    }

    // ---- 4. 密码界面模糊黑屏修复（剔除 FLAG_SECURE 隐私标识）----

    /**
     * 黑屏根因：该 ROM 在 `NotificationShadeWindowController.applyKeyguardFlags(State)`
     * 里，`mBouncerShowing && !isDebuggable()` 时给 shade 窗口
     * `mLpChanged.flags |= FLAG_SECURE(0x2000)`。系统 blur 走截图模糊，
     * 隐私窗口截不到内容 → 解锁界面背景的模糊层输出纯黑。
     *
     * 修复：proceed 之后（flags 已按状态算完），若**模糊壁纸开启**，
     * 从 `mLpChanged.flags` 清除 FLAG_SECURE。仅模糊需要它，其它情况不动窗口隐私标志。
     */
    private fun installSecureFlagStrip(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_SHADE_WINDOW_CTRL) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=class_not_found " +
                    "cls=$CLS_SHADE_WINDOW_CTRL label=secure_flag_strip"
            )
            return
        }
        // State 参数类型（内部类 NotificationShadeWindowController$State）
        val stateCls: Class<*>? = cls.classes.firstOrNull {
            it.name.startsWith(cls.name + "\$State")
        }
        val applyKeyguardFlags = stateCls?.let { sc ->
            runCatching { cls.getDeclaredMethod("applyKeyguardFlags", sc) }.getOrNull()
        } ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=method_not_found " +
                    "cls=$CLS_SHADE_WINDOW_CTRL#applyKeyguardFlags label=secure_flag_strip"
            )
            return
        }
        shadeLpField = runCatching {
            cls.getDeclaredField(FLD_M_LP_CHANGED).apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=field_not_found " +
                    "cls=$CLS_SHADE_WINDOW_CTRL#$FLD_M_LP_CHANGED label=secure_flag_strip"
            )
            return
        }
        applyKeyguardFlags.isAccessible = true
        module.hook(applyKeyguardFlags)
            .setId("lockscreen_secure_flag_strip")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                if (enabled(module, NevisConfig.KEY_UNLOCK_BG_BLUR, false)) {
                    val lp = shadeLpField?.get(chain.thisObject)
                        as? android.view.WindowManager.LayoutParams
                    if (lp != null && (lp.flags and FLAG_SECURE) != 0) {
                        lp.flags = lp.flags and FLAG_SECURE.inv()
                        HookLog.i(module, TAG, "event=secure_flag_strip result=ok flag_removed")
                    }
                }
                null
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_secure_flag_strip " +
                "target=$CLS_SHADE_WINDOW_CTRL#applyKeyguardFlags"
        )
    }

    /**
     * QS 展开度追踪：hook `NotificationPanelViewController.setQsExpansion(F)`
     * 维护 [qsExpansion]，供「双击时钟息屏」判定 QS 面板是否展开。
     * 类/方法缺失只 skip，不影响其他功能。
     */
    private fun installQsExpansionTracker(module: YukiModule, cl: ClassLoader) {
        if (qsTrackerInstalled) return
        qsTrackerInstalled = true
        val cls = runCatching { cl.loadClass(CLS_PANEL_VIEW_CTRL) }.getOrNull() ?: return
        val m = runCatching {
            cls.getDeclaredMethod("setQsExpansion", Float::class.javaPrimitiveType)
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=method_not_found " +
                    "cls=$CLS_PANEL_VIEW_CTRL#setQsExpansion label=qs_expansion_tracker"
            )
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("lockscreen_qs_expansion_tracker")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val f = (chain.args.getOrNull(0) as? Float) ?: 0f
                val next = f.coerceIn(0f, 1f)
                if (qsExpansion != next) qsExpansion = next
                chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_qs_expansion_tracker " +
                "target=$CLS_PANEL_VIEW_CTRL#setQsExpansion"
        )
    }

    /**
     * 通知面板展开高度追踪：hook `PanelViewController.setExpandedHeight(F)` 维护
     * [panelExpansionPx]，供「双击时钟息屏」判定通知中心是否被下拉。
     *
     * ★ 误触修复的关键补位：只看通知不拉 QS 时 qsExpansion 恒为 0、bouncer 也不变，
     *   原有门控全部放行——点击通知中心背景就会误触息屏。setExpandedHeight 在锁屏
     *   首页只到状态栏高度，下拉通知后远超阈值，据此可靠区分。
     * 类/方法缺失只 skip，不影响其他功能。
     */
    private fun installPanelExpansionTracker(module: YukiModule, cl: ClassLoader) {
        if (panelExpTrackerInstalled) return
        panelExpTrackerInstalled = true
        val cls = runCatching { cl.loadClass(CLS_PANEL_VIEW_BASE) }.getOrNull()
            ?: runCatching { cl.loadClass(CLS_PANEL_VIEW_CTRL) }.getOrNull()
            ?: return
        val m = runCatching {
            cls.getDeclaredMethod("setExpandedHeight", Float::class.javaPrimitiveType)
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=method_not_found " +
                    "cls=${cls.name}#setExpandedHeight label=panel_expansion_tracker"
            )
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("lockscreen_panel_expansion_tracker")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val f = (chain.args.getOrNull(0) as? Float) ?: 0f
                val next = f.coerceAtLeast(0f)
                if (panelExpansionPx != next) panelExpansionPx = next
                chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_panel_expansion_tracker " +
                "target=${cls.name}#setExpandedHeight"
        )
    }

    /**
     * bouncer 展开度独立追踪器：仅维护 [bouncerExpansion] 并驱动壁纸遮罩淡入淡出。
     * 与 `installUnlockBackground` 内的展开度钩子解耦——即使「解锁界面背景不透明度」总开关
     * 关闭，只要锁屏壁纸遮罩优化开启，本钩子也保证展开度被追踪，壁纸遮罩才能跟随上滑淡出。
     */
    private fun installBouncerExpansionTracker(module: YukiModule, cl: ClassLoader) {
        if (bouncerExpInstalled) return
        bouncerExpInstalled = true
        val cls = runCatching { cl.loadClass(CLS_BOUNCER) }.getOrNull() ?: return
        val setExpansion = runCatching {
            cls.getDeclaredMethod("setExpansion", Float::class.javaPrimitiveType)
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=lockscreen_install result=skip reason=method_not_found " +
                    "cls=$CLS_BOUNCER#setExpansion label=bouncer_expansion_tracker"
            )
            return
        }
        setExpansion.isAccessible = true
        module.hook(setExpansion)
            .setId("lockscreen_bouncer_expansion_tracker")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val f = (chain.args.getOrNull(0) as? Float) ?: 1f
                val next = f.coerceIn(0f, 1f)
                if (bouncerExpansion != next) bouncerExpansion = next
                chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=lockscreen_install result=ok id=lockscreen_bouncer_expansion_tracker " +
                "target=$CLS_BOUNCER#setExpansion"
        )
    }

    // ---- 系统模糊 Drawable（与 QsViewBlur 同一机制）----

    private fun ensureBlurReflect() {
        if (reflectReady) return
        // ViewRootImpl 是隐藏类，编译期不可见，运行时按名字加载。
        viewRootImplCls = runCatching { Class.forName("android.view.ViewRootImpl") }.getOrNull()
        blurDrawableCls = runCatching { Class.forName(CLS_BLUR_DRAWABLE) }.getOrNull()
        // createBackgroundBlurDrawable 在部分 ROM 上可能是 hidden（public）或 private，两种都试。
        createBlurMethod = viewRootImplCls?.let { cls ->
            runCatching { cls.getMethod("createBackgroundBlurDrawable") }.getOrNull()
                ?: runCatching { cls.getDeclaredMethod("createBackgroundBlurDrawable") }
                    .also { it.getOrNull()?.isAccessible = true }.getOrNull()
        }
        runCatching {
            setBlurRadius = blurDrawableCls?.getMethod("setBlurRadius", Int::class.javaPrimitiveType)
            setBlurColor = blurDrawableCls?.getMethod("setColor", Int::class.javaPrimitiveType)
            blurSetVisible = blurDrawableCls?.getMethod(
                "setVisible", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType
            )
        }
        reflectReady = true
    }

    /** 反射取 View 的 ViewRootImpl（`getViewRootImpl()` 也是隐藏 API）。 */
    private fun getViewRootImpl(view: View): Any? = runCatching {
        View::class.java.getMethod("getViewRootImpl").let { m ->
            m.isAccessible = true
            m.invoke(view)
        }
    }.getOrNull() ?: runCatching {
        View::class.java.getDeclaredMethod("getViewRootImpl").let { m ->
            m.isAccessible = true
            m.invoke(view)
        }
    }.getOrNull()

    /**
     * 取（或复用）一个绑定到 [view] 所在 ViewRootImpl 的模糊 Drawable；
     * [radius] 变化时原地重设（反射调 setBlurRadius）。
     */
    private fun getBlurDrawable(view: View, radius: Int): Drawable? {
        ensureBlurReflect()
        val existing = blurDrawables[view]
        if (existing != null) {
            runCatching { setBlurRadius?.invoke(existing, radius) }
            return existing
        }
        val vri = getViewRootImpl(view) ?: return null
        val drawable = runCatching {
            createBlurMethod?.invoke(vri) as? Drawable
        }.getOrNull() ?: return null
        runCatching { setBlurColor?.invoke(drawable, 0) }   // 0=不额外着色，纯模糊
        runCatching { setBlurRadius?.invoke(drawable, radius) }
        blurDrawables[view] = drawable
        return drawable
    }

    // ==================== 时钟淡出动画 ====================

    @Volatile private var fadeModule: YukiModule? = null
    /**
     * StatusBarKeyguardViewManager.mContainer（= NotificationShadeWindowView，整个面板窗口根）。
     * ★ 仅用于修复旧版本误把它淡到 0 的残留，淡出逻辑绝不触碰它★。
     */
    @Volatile private var keyguardRoot: java.lang.ref.WeakReference<View>? = null
    /** 时钟淡出动画进行中：期间暂缓把大钟容器 GONE，避免动画被硬切吞掉。 */
    @Volatile private var fadeOutRunning = false
    /** 自绘淡出动画句柄，供 show / 上锁时取消。 */
    @Volatile private var fadeAnimator: ValueAnimator? = null
    /** 淡出结束后需要执行的延迟隐藏大钟容器回调（由 PixelClockHooks 注册）。 */
    @Volatile private var pendingHideClock: (() -> Unit)? = null
    /** 已被我们改过 alpha 的锁屏控件，恢复时逐个还原，绝不留透明残留。 */
    private val fadingViews = java.util.Collections.synchronizedList(
        mutableListOf<java.lang.ref.WeakReference<View>>()
    )
    /** ROM 淡出路径的收尾 Runnable（用于复位 fadeOutRunning 与执行延迟隐藏）。 */
    @Volatile private var finishFadeRunnable: Runnable? = null
    /** ViewGroupFadeHelper.fadeOutAllChildrenExcept hook 是否成功安装。 */
    @Volatile private var romFadeHookInstalled = false

    /** 供 PixelClockHooks.setBigClockContainerVisible 查询淡出是否进行中。 */
    fun isClockFadeOutRunning(): Boolean = fadeOutRunning

    /** 供 PixelClockHooks 在淡出期间暂缓隐藏大钟容器；非淡出期立即执行。 */
    fun deferBigClockHide(action: () -> Unit) {
        if (fadeOutRunning) pendingHideClock = action else action()
    }

    /**
     * ★ 时钟淡出动画★：指纹解锁消亡时，给「全体锁屏控件」叠加一段可控 alpha 淡出。
     *
     * 根因修正（AOSP 11 真机 smali 实证）：
     *  - StatusBarKeyguardViewManager.mContainer ← StatusBar.getBouncerContainer()
     *    ← mNotificationShadeWindowView（整个 Shade 窗口根，包含 QS / panel 内容）。
     *    旧版对它做 alpha 淡出且解锁后不恢复 → 下拉 shade 面板全透明。
     *  - 正确目标为 NotificationPanelView 下的锁屏控件（big_clock_container、
     *    keyguard_status_view、keyguard_bottom_area、lights_container），
     *    绝不触碰 notification_container_parent（QS + 通知栈）与窗口根。
     *  - 解锁瞬间 updateBigClockVisibility 会把大钟容器直接 GONE，因此淡出期间
     *    由 PixelClockHooks.setBigClockContainerVisible 暂缓隐藏，等淡出完成再执行。
     *
     * 两条 ROM 路径互斥处理：
     *  ① needsBypassFading()=true：ROM 调 ViewGroupFadeHelper.fadeOutAllChildrenExcept
     *     淡出全部锁屏控件（67/240ms），本模块 hook 该方法按倍率改写 duration，
     *     完全复用 ROM 的 View 集合与 reset 恢复机制；
     *  ② needsBypassFading()=false：ROM 硬切，由本模块对白名单锁屏控件启动同口径淡出。
     */
    private fun installClockFadeOut(module: YukiModule, cl: ClassLoader) {
        fadeModule = module
        val skvm = runCatching { cl.loadClass(CLS_SKVM) }.getOrNull()
        if (skvm == null) {
            HookLog.w(module, TAG,
                "event=fade_out_install result=skip reason=class_not_found cls=$CLS_SKVM")
            return
        }

        // 旧版残留补救：mContainer（整个 Shade 窗口）曾被淡到 0，安装后主动恢复一次。
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            restoreShadeWindowAlpha(null)
        }, 800L)

        // ① hide(JJ)：在 ROM 状态切换/硬切之前启动淡出并置位保护，避免大钟容器被立即 GONE。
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
                    try {
                        if (fadeOutOn(module)) {
                            val romDuration = (chain.args.getOrNull(1) as? Number)?.toLong() ?: 0L
                            beginFadeOut(module, chain.thisObject, romDuration)
                        }
                    } catch (t: Throwable) {
                        HookLog.e(module, TAG,
                            "event=pixel_fade_out result=fail err=${t.javaClass.simpleName}:${t.message}")
                    }
                    chain.proceed()
                }
        }

        // ② ROM 淡出路径：按倍率改写 ViewGroupFadeHelper.fadeOutAllChildrenExcept 的时长。
        val fadeHelper = runCatching { cl.loadClass(CLS_FADE_HELPER) }.getOrNull()
        val fadeMethod = fadeHelper?.let { c ->
            runCatching {
                c.getDeclaredMethod(
                    METHOD_FADE_OUT_CHILDREN,
                    ViewGroup::class.java,
                    View::class.java,
                    java.lang.Long.TYPE,
                    Runnable::class.java,
                )
            }.getOrNull()
        }
        if (fadeMethod != null) {
            fadeMethod.isAccessible = true
            romFadeHookInstalled = true
            module.hook(fadeMethod)
                .setId("pixel_fade_duration")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val orig = (chain.args.getOrNull(2) as? Number)?.toLong() ?: 0L
                    if (!fadeOutRunning || !fadeOutOn(module)) {
                        return@intercept chain.proceed()
                    }
                    val scale = fadeOutScale(module)
                    val base = if (orig > 0L) orig else FADE_BASE_MS_FALLBACK
                    val ms = (base * scale / 100L).coerceAtLeast(1L)
                    val args = chain.args.toTypedArray()
                    args[2] = ms
                    scheduleFinishFade(ms)
                    HookLog.d(module, TAG,
                        "event=pixel_fade_out result=ok path=rom scale=$scale base=$base ms=$ms")
                    chain.proceed(args)
                }
        } else {
            HookLog.w(module, TAG,
                "event=fade_out_install result=skip reason=fade_helper_not_found cls=$CLS_FADE_HELPER")
        }

        // ③ show(Bundle)：重新上锁/亮屏，无条件取消动画、恢复所有被改过 alpha 的锁屏控件。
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
                    // 先解除淡出保护并恢复 alpha，再让 ROM 的 show 流程把容器设回 VISIBLE
                    restoreFadeOut(chain.thisObject)
                    chain.proceed()
                    restoreShadeWindowAlpha(chain.thisObject)
                    null
                }
        }

        // ④ onKeyguardFadedAway()：ROM 清理淡出的权威点，再兜底恢复一次。
        runCatching {
            skvm.declaredMethods.firstOrNull {
                it.name == METHOD_ON_KEYGUARD_FADED_AWAY && it.parameterTypes.isEmpty()
            }
        }.getOrNull()?.let { m ->
            m.isAccessible = true
            module.hook(m)
                .setId("pixel_fade_faded_away")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    chain.proceed()
                    restoreFadeOut(chain.thisObject)
                    null
                }
        }

        HookLog.i(module, TAG, "event=fade_out_install result=ok cls=$CLS_SKVM")
    }

    /** 解锁淡出总入口：在 ROM 状态切换前置位保护，并按 ROM 是否自带淡出分派。 */
    private fun beginFadeOut(module: YukiModule, host: Any?, romDuration: Long) {
        // 修复旧版可能残留的 Shade 窗口透明
        restoreShadeWindowAlpha(host)
        cancelFadeOut()

        val scale = fadeOutScale(module)
        val base = if (romDuration > 0L) romDuration else FADE_BASE_MS_FALLBACK
        val ms = (base * scale / 100L).coerceAtLeast(1L)
        fadeOutRunning = true

        if (romFadeHookInstalled && romWillFadeOut(host)) {
            // ROM 将调用 ViewGroupFadeHelper 淡出全体锁屏控件；时长由 pixel_fade_duration 改写。
            HookLog.d(module, TAG,
                "event=pixel_fade_out result=arm path=rom scale=$scale base=$base")
            return
        }

        val panel = resolveLockScreenPanel(host)
        val targets = if (panel != null) collectFadeTargets(panel) else emptyList()
        if (targets.isEmpty()) {
            fadeOutRunning = false
            HookLog.w(module, TAG, "event=pixel_fade_out result=skip reason=no_targets")
            return
        }
        synchronized(fadingViews) {
            fadingViews.clear()
            targets.forEach { fadingViews.add(java.lang.ref.WeakReference(it)) }
        }
        if (scale <= 0) {
            targets.forEach { it.alpha = 0f }
            scheduleFinishFade(0L)
            HookLog.d(module, TAG, "event=pixel_fade_out result=ok path=self scale=0")
            return
        }
        val anim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = ms
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                val v = a.animatedValue as Float
                synchronized(fadingViews) {
                    for (ref in fadingViews) ref.get()?.alpha = v
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    finishFadeOut(commitHide = true)
                }
                override fun onAnimationCancel(animation: Animator) {
                    // 仅由 cancelFadeOut 触发，不在这里提交隐藏
                }
            })
            start()
        }
        fadeAnimator = anim
        HookLog.d(module, TAG,
            "event=pixel_fade_out result=ok path=self scale=$scale base=$base ms=$ms targets=${targets.size}")
    }

    /** 定时收尾（ROM 淡出路径与 0x 即时路径）：复位保护标志并执行延迟隐藏大钟容器。 */
    private fun scheduleFinishFade(delayMs: Long) {
        finishFadeRunnable?.let {
            android.os.Handler(android.os.Looper.getMainLooper()).removeCallbacks(it)
        }
        val r = Runnable { finishFadeOut(commitHide = true) }
        finishFadeRunnable = r
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r, delayMs + 30L)
    }

    private fun finishFadeOut(commitHide: Boolean) {
        fadeOutRunning = false
        fadeAnimator = null
        finishFadeRunnable = null
        if (commitHide) {
            val hide = pendingHideClock
            pendingHideClock = null
            hide?.invoke()
        }
    }

    /** 取消进行中的淡出并恢复所有被改过 alpha 的锁屏控件。 */
    private fun cancelFadeOut() {
        finishFadeRunnable?.let {
            android.os.Handler(android.os.Looper.getMainLooper()).removeCallbacks(it)
        }
        finishFadeRunnable = null
        fadeAnimator?.cancel()
        fadeAnimator = null
        fadeOutRunning = false
        pendingHideClock = null
        synchronized(fadingViews) {
            for (ref in fadingViews) {
                ref.get()?.let { if (it.alpha != 1f) it.alpha = 1f }
            }
            fadingViews.clear()
        }
    }

    private fun restoreFadeOut(host: Any?) {
        cancelFadeOut()
        restoreShadeWindowAlpha(host)
        PixelClockHooks.restoreBigClockContainer()
    }

    /** 仅用于修复旧版误把整个 Shade 窗口根淡到 0 的残留；不参与淡出。 */
    private fun restoreShadeWindowAlpha(host: Any?) {
        val root = resolveKeyguardRoot(host) ?: return
        if (root.alpha != 1f) {
            root.animate().cancel()
            root.alpha = 1f
            fadeModule?.let { HookLog.d(it, TAG, "event=pixel_fade_out result=restore_shade_alpha") }
        }
    }

    /** 判断 ROM 本次 hide 是否自带 ViewGroupFadeHelper 淡出（needsBypassFading）。 */
    private fun romWillFadeOut(host: Any?): Boolean = runCatching {
        val m = host?.javaClass?.getDeclaredMethod(METHOD_NEEDS_BYPASS_FADING)
        m?.isAccessible = true
        m?.invoke(host) as? Boolean ?: false
    }.getOrDefault(false)

    /** 从 SKVM 取 NotificationPanelView（NotificationPanelViewController.getView()）。 */
    private fun resolveLockScreenPanel(host: Any?): ViewGroup? = runCatching {
        if (host == null) return@runCatching null
        var panelCtrl = fieldOf(host.javaClass, host, "mNotificationPanelViewController")
        if (panelCtrl == null) {
            val statusBar = fieldOf(host.javaClass, host, "mStatusBar")
            if (statusBar != null) {
                panelCtrl = fieldOf(statusBar.javaClass, statusBar, "mNotificationPanelViewController")
            }
        }
        val getView = panelCtrl?.javaClass?.getMethod("getView")
        getView?.invoke(panelCtrl) as? ViewGroup
    }.getOrNull()

    private fun fieldOf(start: Class<*>?, instance: Any?, name: String): Any? {
        var cls = start
        while (cls != null) {
            val f = runCatching { cls.getDeclaredField(name) }.getOrNull()
            if (f != null) {
                f.isAccessible = true
                return runCatching { f.get(instance) }.getOrNull()
            }
            cls = cls.superclass
        }
        return null
    }

    /** 只收集 NotificationPanelView 的直接子 View 中属于锁屏控件的容器。 */
    private fun collectFadeTargets(panel: ViewGroup): List<View> {
        val out = ArrayList<View>(4)
        for (i in 0 until panel.childCount) {
            val child = panel.getChildAt(i) ?: continue
            val name = runCatching {
                if (child.id != View.NO_ID) panel.resources.getResourceEntryName(child.id) else ""
            }.getOrDefault("")
            if (name in FADE_TARGET_NAMES ||
                child.javaClass.name.endsWith("KeyguardStatusView")
            ) {
                out.add(child)
            }
        }
        return out
    }

    /** 时钟淡出动画是否生效：总开关 + Pixel 时钟 + 淡出开关三者同时打开。 */
    private fun fadeOutOn(module: YukiModule): Boolean =
        readBool(module, NevisConfig.KEY_MASTER_SWITCH, true) &&
            readBool(module, NevisConfig.KEY_PIXEL_CLOCK, false) &&
            readBool(module, NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT, false)

    /** 淡出倍率（0~100，100=1.00x）。0 表示立即消失。 */
    private fun fadeOutScale(module: YukiModule): Int =
        readInt(module, NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT_SCALE, 100).coerceIn(0, 100)

    private fun readBool(module: YukiModule, key: String, def: Boolean): Boolean {
        if (HookConfigCache.contains(key)) return HookConfigCache.getBoolean(key, def)
        return runCatching {
            module.getRemotePreferences(PREFS).getBoolean(key, def)
        }.getOrDefault(def)
    }

    private fun readInt(module: YukiModule, key: String, def: Int): Int {
        if (HookConfigCache.contains(key)) return HookConfigCache.getInt(key, def)
        return runCatching {
            module.getRemotePreferences(PREFS).getInt(key, def)
        }.getOrDefault(def)
    }

    /**
     * 解析 StatusBarKeyguardViewManager.mContainer（= NotificationShadeWindowView，整个 Shade 窗口根）。
     * ★ 仅用于恢复旧版误把它 alpha 淡到 0 的残留，淡出逻辑绝不触碰它★。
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
}

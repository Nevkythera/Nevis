package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.provider.Settings
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.Choreographer
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewParent
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.OverScroller
import android.widget.RelativeLayout
import android.widget.ScrollView
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color as CColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.Nevkythera.OnyxUIEnhance.Nevis.HyperOsShadeAnim
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleColors
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleMediaData
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStylePanel
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleStatusBar
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleStatusIcon
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleStrings
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleTileData
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.MonetQSHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.QsTileDetailCardHooks
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.WeakHashMap

/**
 * 自绘 QS 样式面板的 SystemUI 宿主接入（第一版：HyperOS 样式布局）。
 *
 * 挂载结构（最小可用性验证，覆盖整个下拉 shade）：
 * ```
 * NotificationPanelViewController.mQsFrame.parent   ← ROM 魔改分离式 shade 根容器
 *   ├─ (ROM 原生内容，保持原样参与 measure/layout，保住下拉手势与展开高度)
 *   └─ QsStyleHost（我们插入的全屏 FrameLayout，MATCH_PARENT）
 *        └─ ScrollView（我们的滚动容器，全展开后才接管触摸）
 *             └─ ComposeView（QSStylePanel，4 列网格）
 * ```
 *
 * 要点：
 *  - **不 hook ROM 自带 QSPanel / QSScrollView**：只借用 `mQsFrame.parent` 作为全屏锚点，
 *    原生 View 树不动，避免分离式 shade 复杂布局与双层测量卡顿。
 *  - **原生展开 + 全展开后自滚**：`PanelViewController#setExpandedHeightInternal` 是逐帧唯一漏斗；
 *    展开/收起阶段 host 不分发触摸（放行给原生），全展开后由 ScrollView 接管滚动。
 *  - **下拉展开几何**：在 host 的 View 层做 alpha / translationY（按动画 type 分支），
 *    HyperOS 样式由 [revealState] 驱动各磁贴独立位移 + 1/2 尺寸缩放 + 渐显（展开与收起
 *    均先快后慢），容器与行不动、View 层关闭裁剪；读取下推到 graphicsLayer 绘制阶段，
 *    不触发 Compose 重组。
 *  - **背景遮罩与配色**：取「莫奈取色优化」同源 QsPalette，host 背景即莫奈 scrim 混合色，
 *    盖住下层原生内容且不画宿主默认浅色白底。
 */
object QSStyleHooks {

    private const val TAG = "Nevis.QSStyle"
    /** 与「莫奈取色优化」ACCENT_TTL_MS 对齐的惰性取色 TTL（兜住换壁纸 / 切主题）。 */
    private const val COLOR_TTL_MS = 2000L
    private const val CLS_QS_PANEL = "com.android.systemui.qs.QSPanel"
    private const val CLS_PANEL_CTRL = "com.android.systemui.statusbar.phone.NotificationPanelViewController"
    private const val CLS_PVC = "com.android.systemui.statusbar.phone.PanelViewController"
    private const val CLS_QS_FRAGMENT = "com.android.systemui.qs.QSFragment"

    /**
     * SystemUI 宿主没有 Activity 的 ViewTreeLifecycleOwner / SavedStateRegistryOwner，
     * 但 Compose 1.9 的 AndroidComposeView.onAttachedToWindow 会强制校验两者非空。
     */
    private class HostOwners : LifecycleOwner, SavedStateRegistryOwner {
        override val lifecycle = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

        init {
            // controller.create(this) 注册的 Recreator 会在 ON_CREATE 时立刻
            // consumeRestoredStateForKey，要求 isRestored == true；而 performRestore
            // 要求 lifecycle >= STARTED，所以先 performAttach + 反射置位 isRestored，
            // 再推进 RESUMED。
            controller.performAttach()
            val err = forceRestored(controller.savedStateRegistry)
            if (err != null) throw IllegalStateException("saved_state_restore_fail: $err")
            lifecycle.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            lifecycle.currentState = Lifecycle.State.DESTROYED
        }
    }

    /**
     * 全屏容器：展开阶段完全不分发触摸，把下拉手势放行给下层原生 shade。
     * 垂直线性布局：状态栏固定在上、滚动容器在下，两者不重叠。
     */
    private class QsStyleHost(context: Context, var interactive: Boolean) : LinearLayout(context) {
        init {
            orientation = VERTICAL
            // HyperOS 逐层磁贴位移起始态在容器外（右上角），允许子层绘制超出边界
            clipChildren = false
            clipToPadding = false
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (!interactive) return false
            return super.dispatchTouchEvent(ev)
        }
    }

    /**
     * 顶部裁切容器：自身不滚动，裁切坐标系固定在状态栏底边（y=0），
     * 裁掉滚动容器及逐磁贴动画向上溢出到状态栏区域的内容；
     * 左右与向下仍放行，保留 HyperOS 逐层动画的越界绘制。
     * 不能把裁切放在 QsStyleScrollView.dispatchDraw 里——其子 View 绘制时
     * canvas 已随 scrollY 平移，滚动后裁切上边界会跟着上移而失效。
     */
    private class TopClipContainer(context: Context) : FrameLayout(context) {
        init {
            clipChildren = false
            clipToPadding = false
        }

        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            val w = width
            val h = height
            if (w <= 0 || h <= 0) {
                super.dispatchDraw(canvas)
                return
            }
            canvas.save()
            // 与父级裁剪求交，避免 REPLACE 放行父容器外的绘制区域
            canvas.clipRect(
                -w.toFloat(), 0f, w * 2f, h * 2f,
                android.graphics.Region.Op.INTERSECT,
            )
            super.dispatchDraw(canvas)
            canvas.restore()
        }
    }

    /**
     * 自绘滚动容器：全展开后由自己独占触摸（DOWN 即向上申请 disallow，阻止 ROM
     * NotificationPanelView.TouchHandler 拦截垂直滑动）；内容可滚时正常滚动。
     *
     * 贴底上滑分两步：
     *   - 本次手势是**滑到**底部（DOWN 时还能滚、或手势中发生过内容滚动）：
     *     不接管收起，交给 COUI 弹簧超限（overscroll）动画消化；
     *   - 本次手势开始时**已经在底部**且未滚动内容：上滑超过 touchSlop 才接管
     *     上滑退出链路，按手指位移驱动整个 shade 高度。
     *
     * ★ 必须走标准 `dispatchTouchEvent → onInterceptTouchEvent → onTouchEvent` 链路：
     *   - 旧实现在接管时直接 `return true` 绕过 `super.dispatchTouchEvent`，导致
     *     Compose 子 View 的 `combinedClickable` 从未收到 ACTION_CANCEL，长按计时器
     *     超时后误触发磁贴详细菜单；现在由 ViewGroup 拦截时自动派发 CANCEL 取消。
     *   - 抬手与取消（改高度触发 ROM 布局重排常把当前手势中断成 CANCEL）都要收尾，
     *     否则 shade 停在半路既可回收起也不回弹。
     */
    private class QsStyleScrollView(
        context: Context,
        private val onCollapseDrag: (dyPx: Float) -> Unit,
        private val onCollapseEnd: (velocity: Float) -> Unit,
    ) : ScrollView(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var lastY = 0f
        private var lastMoveMs = 0L
        private var velocity = 0f
        private var upDrag = 0f
        private var collapseMode = false
        private var collapseStarted = false
        /** DOWN 时滚动容器是否已贴底。 */
        private var startedAtBottom = false
        /** 本次手势内是否发生过内容滚动（一旦滚过，本手势只走默认超限，不接管收起）。 */
        private var scrolledDuringGesture = false
        private var initialScrollY = 0
        /** 本手势是否已被本容器拦截为「滚动 / 超限」仲裁（不依赖 ScrollView 内部 mLastMotionY）。 */
        private var interceptDrag = false
        private var downY = 0f
        /** 自驱动滚动的小数累积，避免 dy.toInt() 截断造成基线漂移。 */
        private var pendingScrollDy = 0f
        /** 自驱动内容滚动后绕开了 ScrollView 内部 mLastMotionY / VelocityTracker，抬手惯性由本类接管。 */
        private val velocityTracker = VelocityTracker.obtain()
        private val flingScroller = OverScroller(context)
        private var flinging = false

        // ---- COUI 弹簧超限（COUIPhysicalAnimationUtil / SpringOverScroller 同源参数）----
        /** 超限位移：正=顶部下拉、负=底部上滑，直接作用于内容 View 的 translationY。 */
        private var overscroll = 0f
        private var lastOverscrollY = 0f
        private var overscrollFrame: Choreographer.FrameCallback? = null
        /**
         * 按下时 COUI 弹簧回弹尚在播放：先冻结位移（不跳变），
         * 若随后确认为收起则把残留位移转成首帧 shade 位移；若抬手未收起则继续回弹。
         */
        private var overscrollInterrupted = false

        /** 亮度/音量轨道矩形（窗口坐标，Compose boundsInWindow），由 Compose 上报，本类唯一仲裁触摸。 */
        @Volatile private var sliderZones: List<androidx.compose.ui.geometry.Rect> = emptyList()
        private var downInSliderZone = false
        private var downRawY = 0f
        private var downEventTime = 0L
        private val density = context.resources.displayMetrics.density

        fun setSliderZones(zones: List<androidx.compose.ui.geometry.Rect>) {
            sliderZones = zones
        }

        init {
            // 关闭系统默认 glow，改由 COUI 弹簧超限接管
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            // 磁贴逐层位移起始态可超出滚动容器，关闭 View 层裁剪
            clipChildren = false
            clipToPadding = false
        }

        private fun applyOverscroll() {
            getChildAt(0)?.translationY = overscroll
        }

        /** COUI 拖拽阻尼：0.4 × (1 − |offset| / height)，回拉归零后交回内容滚动。 */
        private fun advanceOverscroll(dy: Float) {
            val range = height.coerceAtLeast(1).toFloat()
            val factor = (0.4f * (1f - minOf(abs(overscroll) / range, 1f)))
                .coerceAtLeast(0.12f)
            overscroll = if (overscroll != 0f && dy * overscroll < 0f) {
                val next = overscroll + dy * factor
                if (next * overscroll <= 0f) 0f else next
            } else {
                (overscroll + dy * factor).coerceIn(-range, range)
            }
            scrolledDuringGesture = true
            applyOverscroll()
        }

        private fun abortOverscrollSpring() {
            overscrollFrame?.let { Choreographer.getInstance().removeFrameCallback(it) }
            overscrollFrame = null
        }

        fun cancelOverscroll() {
            abortOverscrollSpring()
            flingScroller.abortAnimation()
            flinging = false
            overscroll = 0f
            applyOverscroll()
        }

        /**
         * COUI `SpringOverScroller` RK4 回弹：
         * origami friction 12.19 → 37.57，tension 16 × 2.15 (=34.4) → 209.928。
         */
        private fun springBackOverscroll() {
            abortOverscrollSpring()
            var pos = overscroll.toDouble()
            var vel = 0.0
            var lastNs = -1L
            val tension = 209.928
            val friction = 37.57
            val weight = 0.16699999570846558
            val cb = object : Choreographer.FrameCallback {
                override fun doFrame(now: Long) {
                    val dt = if (lastNs < 0L) 0.008f else (now - lastNs) / 1_000_000_000.0f
                    lastNs = now
                    val h = maxOf(0.008f, dt).toDouble()
                    // 标准 RK4：本步所有斜率都以当前步起点 pos/vel 为基准
                    val a1 = -pos * tension - friction * vel
                    val x2 = vel * h / 2.0 + pos
                    val v2 = vel + a1 * h / 2.0
                    val a2 = -x2 * tension - friction * v2
                    val x3 = pos + v2 * h / 2.0
                    val v3 = vel + a2 * h / 2.0
                    val a3 = -x3 * tension - friction * v3
                    val x4 = pos + v3 * h
                    val v4 = vel + a3 * h
                    val a4 = -x4 * tension - friction * v4
                    val dxdt = (vel + (v2 + v3) * 2.0 + v4) * weight
                    val dvdt = (a1 + (a2 + a3) * 2.0 + a4) * weight
                    pos += dxdt * h
                    vel += h * dvdt
                    overscroll = pos.toFloat()
                    applyOverscroll()
                    if (abs(pos) > 0.05 || abs(vel) > 20.0) {
                        Choreographer.getInstance().postFrameCallback(this)
                    } else {
                        overscroll = 0f
                        applyOverscroll()
                        overscrollFrame = null
                    }
                }
            }
            overscrollFrame = cb
            Choreographer.getInstance().postFrameCallback(cb)
        }

        private fun setParentsDisallow(allow: Boolean) {
            var p: ViewParent? = parent
            while (p != null) {
                runCatching { p.requestDisallowInterceptTouchEvent(allow) }
                p = p.parent
            }
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                velocityTracker.clear()
                flingScroller.abortAnimation()
                flinging = false
            }
            velocityTracker.addMovement(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastY = ev.y
                    collapseMode = false
                    collapseStarted = false
                    upDrag = 0f
                    velocity = 0f
                    lastMoveMs = android.os.SystemClock.elapsedRealtime()
                    initialScrollY = scrollY
                    startedAtBottom = !canScrollVertically(1)
                    scrolledDuringGesture = false
                    interceptDrag = false
                    downY = ev.y
                    pendingScrollDy = 0f
                    lastOverscrollY = ev.y
                    // COUI：按下时冻结正在回弹的弹簧（保留当前偏移，不跳变），
                    // 并记录「本次手势打断了回弹」，避免残留 overscroll 阻断收起链路。
                    abortOverscrollSpring()
                    overscrollInterrupted = overscroll != 0f
                    downRawY = ev.rawY
                    downEventTime = ev.eventTime
                    // 统一到窗口坐标系与 Compose boundsInWindow() 比较（随滚动自动更新）
                    val screenLoc = IntArray(2)
                    val windowLoc = IntArray(2)
                    getLocationOnScreen(screenLoc)
                    getLocationInWindow(windowLoc)
                    val pad = 12f * density
                    val wx = ev.rawX - (screenLoc[0] - windowLoc[0])
                    val wy = ev.rawY - (screenLoc[1] - windowLoc[1])
                    downInSliderZone = sliderZones.any { r ->
                        wx >= r.left - pad && wx <= r.right + pad &&
                            wy >= r.top - pad && wy <= r.bottom + pad
                    }
                    // 全展开阶段父级 shade 的 TouchHandler 会拦截垂直滑动；
                    // 主动申请 disallow，保证磁贴过多时容器能正常上下滚动。
                    setParentsDisallow(true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    setParentsDisallow(false)
                    if (!collapseMode && !collapseStarted && overscrollInterrupted) {
                        overscrollInterrupted = false
                        // 未进入收起链路：恢复被打断的 COUI 弹簧回弹，避免内容卡在超限偏移
                        if (overscroll != 0f) springBackOverscroll()
                    } else {
                        overscrollInterrupted = false
                    }
                }
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    super.onInterceptTouchEvent(ev)
                    lastY = ev.y
                    downY = ev.y
                    lastOverscrollY = ev.y
                    upDrag = 0f
                    collapseMode = false
                    collapseStarted = false
                    interceptDrag = false
                    pendingScrollDy = 0f
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.y - lastY
                    lastY = ev.y
                    // 每帧同步超限基准：拦截发生的那一帧事件不会进入 onTouchEvent，
                    // 若此处不更新，onTouchEvent 首帧 dy 会包含拦截前所有 MOVE 的累计位移。
                    lastOverscrollY = ev.y
                    // 唯一仲裁：DOWN 落在亮度/音量轨道内时，由本类决定是否交给 Compose 滑块。
                    // 慢速拖动全程不拦截（滑块稳定消费）；大幅快速甩动则转为滚动，不再碰滑块。
                    if (downInSliderZone) {
                        val totalDy = ev.rawY - downRawY
                        val elapsed = (ev.eventTime - downEventTime).coerceAtLeast(1L)
                        if (kotlin.math.abs(totalDy) > 24f * density &&
                            kotlin.math.abs(totalDy) / elapsed > 1.2f
                        ) {
                            downInSliderZone = false
                        } else {
                            return false
                        }
                    }
                    // overscroll 是上一次手势残留的弹簧偏移，不属于本手势的内容滚动；
                    // 否则回弹途中再次上滑会被误判为「已滚动」而永远进不了收起链路。
                    if (scrollY != initialScrollY) scrolledDuringGesture = true
                    // 只有「手势起点已在底部」且本手势未滚动内容，上滑超过 touchSlop 才接管；
                    // 本次手势才滑到底的情况不接管，交给 COUI 弹簧超限动画。
                    val canTakeCollapse = startedAtBottom && !scrolledDuringGesture
                    if (!collapseMode && canTakeCollapse && !canScrollVertically(1)) {
                        upDrag = if (dy < 0f) upDrag - dy else 0f
                        if (upDrag >= touchSlop) {
                            collapseMode = true
                            collapseStarted = true
                            velocity = 0f
                            lastMoveMs = android.os.SystemClock.elapsedRealtime()
                            overscrollInterrupted = false
                            // 把被冻结的残留超限位移转成首帧 shade 位移，
                            // 内容不再额外平移，视觉上从弹簧位置无缝接续收起。
                            if (overscroll != 0f) {
                                val residual = overscroll
                                cancelOverscroll()
                                onCollapseDrag(residual)
                            }
                            return true
                        }
                    } else {
                        upDrag = 0f
                    }
                    // 已在底部上滑、尚未达到收起阈值时先压住，不让 ScrollView
                    // 提前产生 overscroll glow；达到 slop 即拦截转收起并给子 View 发 CANCEL。
                    if (canTakeCollapse && dy < 0f && !collapseMode && upDrag < touchSlop) {
                        return false
                    }
                    // 内容滚动 / 边界超限：自己按 touchSlop 判定拦截，向子 View 派发 CANCEL。
                    // 不再交给 super.onInterceptTouchEvent，避免 ScrollView 内部 mLastMotionY
                    // 与我们的 lastOverscrollY 脱节（那是滚到底后 leftover 被吞、直接停顿的根因）。
                    if (!interceptDrag) {
                        if (kotlin.math.abs(ev.y - downY) >= touchSlop) interceptDrag = true
                        else return false
                    }
                    return true
                }
            }
            return super.onInterceptTouchEvent(ev)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (collapseMode || collapseStarted) {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_MOVE -> {
                        val dy = ev.y - lastY
                        lastY = ev.y
                        val now = android.os.SystemClock.elapsedRealtime()
                        val dt = (now - lastMoveMs).coerceAtLeast(1L)
                        lastMoveMs = now
                        velocity = dy * 1000f / dt
                        onCollapseDrag(dy)
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        collapseMode = false
                        collapseStarted = false
                        // UP 与 CANCEL 都收尾：改 shade 高度会触发 ROM 布局重排，
                        // 常把当前手势中断成 CANCEL；只在 UP 收尾就会卡在半路。
                        onCollapseEnd(velocity)
                        return true
                    }
                }
            }
            // COUI 弹簧超限：内容到边后继续拖拽，按 0.4*(1-|offset|/height) 阻尼平移内容，
            // 松手由 SpringOverScroller RK4 回弹；不触发系统 glow / fling。
            // 自己驱动 scrollBy 与 leftover 计算，彻底与 ScrollView 内部 mLastMotionY 解耦。
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastOverscrollY = ev.y
                    pendingScrollDy = 0f
                    abortOverscrollSpring()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.y - lastOverscrollY
                    lastOverscrollY = ev.y
                    if (overscroll != 0f) {
                        // 已在超限态：继续累积或回拉（归零后下一帧交回内容滚动）
                        advanceOverscroll(dy)
                        return true
                    }
                    val atTop = !canScrollVertically(-1)
                    val atBottom = !canScrollVertically(1)
                    if ((atTop && dy > 0f) || (atBottom && dy < 0f)) {
                        advanceOverscroll(dy)
                        return true
                    }
                    // 自驱动内容滚动：手指上滑 dy<0 → scrollY 增大；scrollBy 内部按
                    // OVER_SCROLL_NEVER clamp 到 [0, scrollRange]，不产生系统 glow。
                    pendingScrollDy += -dy
                    val step = pendingScrollDy.toInt()
                    pendingScrollDy -= step
                    val beforeScrollY = scrollY
                    if (step != 0) scrollBy(0, step)
                    val consumed = scrollY - beforeScrollY
                    // 本帧未被内容滚动消费的越界部分（手指多滑出的量）立即转入 COUI 超限，
                    // 否则滚到底的那一帧越界量会被 clamp 吞掉，表现为「到边直接停顿」。
                    val leftover = dy + consumed
                    val nowAtTop = !canScrollVertically(-1)
                    val nowAtBottom = !canScrollVertically(1)
                    if ((nowAtTop && leftover > 0f) || (nowAtBottom && leftover < 0f)) {
                        advanceOverscroll(leftover)
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pendingScrollDy = 0f
                    if (ev.actionMasked == MotionEvent.ACTION_UP && interceptDrag && overscroll == 0f) {
                        val vc = ViewConfiguration.get(context)
                        velocityTracker.computeCurrentVelocity(
                            1000, vc.scaledMaximumFlingVelocity.toFloat(),
                        )
                        val vy = velocityTracker.yVelocity
                        val range = scrollRangeY()
                        if (range > 0 && kotlin.math.abs(vy) >= vc.scaledMinimumFlingVelocity) {
                            // 手指上滑 vy<0 → 内容继续向下滚（scrollY 增大），与原生 ScrollView 同手感
                            flingScroller.fling(0, scrollY, 0, -vy.toInt(), 0, 0, 0, range)
                            flinging = true
                            postInvalidateOnAnimation()
                            return true
                        }
                    }
                    if (overscroll != 0f) {
                        springBackOverscroll()
                        return true
                    }
                }
            }
            return super.onTouchEvent(ev)
        }

        /** 与 AOSP ScrollView.computeScrollRange() 同源，公开 API 无隐藏依赖。 */
        private fun scrollRangeY(): Int {
            val child = getChildAt(0) ?: return 0
            return (child.bottom - paddingTop - paddingBottom).coerceAtLeast(0)
        }

        override fun computeScroll() {
            if (flingScroller.computeScrollOffset()) {
                val target = flingScroller.currY.coerceIn(0, scrollRangeY())
                if (target != scrollY) scrollTo(0, target)
                postInvalidateOnAnimation()
                return
            }
            if (flinging) flinging = false
            super.computeScroll()
        }
    }

    private data class NativeState(
        val view: View,
        val visibility: Int,
        val clickable: Boolean,
        val focusable: Boolean,
        val enabled: Boolean,
    )

    private class ShadeOverlay(
        val root: QsStyleHost,
        val scroller: ScrollView,
        val composeView: ComposeView,
        val recomposer: Recomposer,
        val recomposerJob: Job,
        val owners: HostOwners,
        /** 顶部固定状态栏（滚动容器之外，不随滚动）；独立 Recomposer 与主面板隔离。 */
        val statusBarView: ComposeView? = null,
        val statusBarOwners: HostOwners? = null,
        val statusBarRecomposer: Recomposer? = null,
        val statusBarRecomposerJob: Job? = null,
        /** ROM 原生 QS 根节点（mQsFrame）与媒体播放器（MediaHeaderView）原状态，撤出/锁屏时精确还原。 */
        val nativeQs: List<NativeState>,
        /** 正在跟手收起：期间保持触摸可用，避免 p 刚降一点就被 interactive 门控掐断手势。 */
        var collapsing: Boolean = false,
        /** 上次处于完全收起态：下拉重新展开时把内部滚动容器复位到顶部。 */
        var wasCollapsed: Boolean = true,
    )

    private val overlays = WeakHashMap<ViewGroup, ShadeOverlay>()
    private var lastNpcRef: WeakReference<Any>? = null
    private var lastQsPanelRef: WeakReference<Any>? = null

    // ---- 跨热重载持久化 QSPanel ----
    // 热重载重建模块 ClassLoader 与所有 object 单例，systemTiles / tileCallbacks /
    // lastQsPanelRef 全部清空；但 SystemUI 进程不重启，ROM 的 QSPanel / QSTileHost /
    // QSTile 实例仍存活。SystemProperties 属 Bootstrap ClassLoader，可跨 ClassLoader 保存弱引用。
    private const val PROP_QS_PANEL = "nevis.qs_style.qs_panel_ref"

    private fun persistQsPanel(panel: Any?) {
        if (panel == null) return
        runCatching { System.getProperties().put(PROP_QS_PANEL, WeakReference(panel)) }
    }

    private fun persistedQsPanel(): Any? = runCatching {
        (System.getProperties().get(PROP_QS_PANEL) as? WeakReference<*>)?.get()
    }.getOrNull()

    /** 系统 QSTileHost 的 spec → QSTile 实例映射（只读系统，绝不写回系统排序）。 */
    private val systemTiles = LinkedHashMap<String, Any>()
    /** 经 QSTileHost#createTile 探测出的「ROM 支持但未加入 QSPanel」的磁贴缓存。 */
    private val probedTiles = LinkedHashMap<String, Any>()
    /** 第三方 TileService 在 ROM 原生 TileQueryHelper 链路中的图标 / 标签兜底。 */
    private val probedIconOverrides = LinkedHashMap<String, android.graphics.drawable.Drawable>()
    private val probedLabelOverrides = LinkedHashMap<String, String>()
    private val probeListeningKey = Any()
    /** 自绘面板持有的第三方 TileService 监听 key；固定字符串可跨热重载复用并正确清理旧 key。 */
    private const val PANEL_LISTENING_KEY = "nevis.qs_style.panel_listening"
    private val customListeningSpecs = mutableSetOf<String>()
    private var customReleaseTask: Runnable? = null
    private val tileCallbacks = mutableMapOf<String, Any>()
    /** 自绘磁贴屏幕矩形（spec → Rect），供详细卡片从原位展开/收起。 */
    private val tileBounds = mutableMapOf<String, android.graphics.Rect>()
    private var tileContext: Context? = null

    /** QS 归一化展开进度（分离式控制中心单独唤出 QS 时的补充来源）。 */
    /** 仅作为「宿主模式」判空标记传给 Compose；逐帧进度不写 Snapshot State，避免无谓重组开销。 */
    private val expansionState = mutableStateOf(0f)
    @Volatile private var expansionFallback = 0f
    /** 下拉 / 收起动画类型标记（与 App dropdown 共用 NevisConfig.ShadeAnimTypes）。 */
    @Volatile private var shadeAnimType: String = NevisConfig.ShadeAnimTypes.DEFAULT
    // ---- HyperOS 动画参数（曲线/时长/逐层参数见 HyperOsShadeAnim） ----
    private const val HYPEROS_EXPAND_THRESHOLD = 0.5f
    /** 方向判定的最小进度差，过滤同帧抖动。 */
    private const val HYPEROS_DIR_EPS = 0.001f
    /** 0=收起态，1=展开中，2=展开态，3=收起中；触发式状态机避免逐帧重复起动画。 */
    @Volatile private var revealPhase = 0
    private var lastHyperosP = 0f
    /** 最近一次有效手指方向：+1 下滑 / -1 上滑 / 0 未定。 */
    private var gestureDir = 0
    /** 上一次触发的动画方向与目标，同方向持续移动不重复起动画。 */
    private var lastTriggerDir = 0
    private var lastTriggerTarget = 0
    /** null=不启用逐层控制（默认 type）；0..1=HyperOS 展开进度。 */
    private val revealState = mutableStateOf<Float?>(null)
    /** 当前动画方向：true=展开（线性时间 + 逐层 ease-out），false=收起（原链路）。 */
    private val revealExpanding = mutableStateOf(true)
    private var revealAnimator: ValueAnimator? = null
    private val layoutState = mutableStateOf(NevisConfig.DEFAULT_HYPEROS_QS_TILE_LAYOUT)
    private val tileStyleState = mutableStateOf(NevisConfig.QS_TILE_STYLE_BLOCK)
    private val statusBarAlignState = mutableStateOf(NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT)
    private val statusBarOffsetState = mutableStateOf(0)
    private val statusBarScaleState = mutableStateOf(1f)
    private val tileStates = mutableStateOf<List<QSStyleTileData>>(emptyList())
    private val stringsState = mutableStateOf<QSStyleStrings?>(null)
    private val colorsState = mutableStateOf<QSStyleColors?>(null)
    private val brightnessState = mutableStateOf(0.62f)
    private val volumeState = mutableStateOf(0.5f)
    private val mediaState = mutableStateOf<QSStyleMediaData?>(null)

    // ---- 亮度/音量拖动节流：本地乐观更新每帧跟手，系统 Binder 写入 ≤ ~42Hz ----
    private const val SLIDER_WRITE_INTERVAL_MS = 24L
    private val sliderWriteHandler = Handler(Looper.getMainLooper())
    private var lastBrightnessWriteMs = 0L
    private var lastVolumeWriteMs = 0L
    private var pendingBrightness: Float? = null
    private var pendingVolume: Float? = null
    private var brightnessWriteTask: Runnable? = null
    private var volumeWriteTask: Runnable? = null
    private var cachedAudioManager: AudioManager? = null
    private var cachedVolumeMax = -1
    private var lastSliderFailLogMs = 0L

    private var brightnessObserver: ContentObserver? = null
    private var volumeObserver: ContentObserver? = null
    private var volumeReceiver: android.content.BroadcastReceiver? = null
    private var mediaController: MediaController? = null
    private var mediaCallback: MediaController.Callback? = null
    private var mediaSessionManager: MediaSessionManager? = null
    private var mediaSessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private const val PROP_BRIGHTNESS_OBSERVER = "nevis.qs_style.brightness_observer"
    private const val PROP_VOLUME_OBSERVER = "nevis.qs_style.volume_observer"
    private const val PROP_VOLUME_RECEIVER = "nevis.qs_style.volume_receiver"
    @Volatile private var lastModule: YukiModule? = null
    /** 原生 flingToHeight 不可用/失败时的抬手兜底动画。 */
    private var fallbackAnimator: ValueAnimator? = null
    /** 系统状态栏图标快照：顺序/可见性跟随 StatusIconContainer，图标由 overlay 提供。 */
    private val statusIconsState = mutableStateOf<List<QSStyleStatusIcon>>(emptyList())
    @Volatile private var overlayRes: android.content.res.Resources? = null
    @Volatile private var statusIconContainerRef: WeakReference<ViewGroup>? = null

    /** 旧模块布局 id → OnyxUI 反编译实证的系统 tile spec 兼容映射（配置仍只保存在模块内）。 */
    private val SPEC_ALIASES = mapOf(
        "mobile" to "cell",
        "cell_data" to "cell",
        "bluetooth" to "bt",
        "battery_saver" to "battery",
        "screenshot" to "screenrecord",
        "silent" to "sound",
        "dark_mode" to "dark",
        "eye_comfort" to "night",
        "zen" to "dnd",
        "airplane_mode" to "airplane",
        "volume" to "volume_panel",
        "night_display" to "night",
    )

    @Volatile private var installed = false
    @Volatile private var lastHostFailMs = 0L
    @Volatile private var mQsFrac: Method? = null
    /** 整个 shade 高度（系统侧 scrim / 通知栏 / 状态栏跟着动的驱动量）。 */
    @Volatile private var mGetExpandedHeight: Method? = null
    @Volatile private var mSetExpandedHeight: Method? = null
    @Volatile private var mGetMaxPanelHeight: Method? = null
    /** 分离式控制中心 QS 跟手进度的真实入口（NPC#setQsExpansion(F)，private）。 */
    @Volatile private var mSetQsExpansion: Method? = null
    @Volatile private var mFlingSettings: Method? = null
    @Volatile private var mCollapsePanel: Method? = null
    @Volatile private var mFlingToHeight: Method? = null
    @Volatile private var fExpandedHeight: Field? = null
    @Volatile private var fQsExpansionHeight: Field? = null
    @Volatile private var fQsMinHeight: Field? = null
    @Volatile private var fQsMaxHeight: Field? = null
    @Volatile private var fQsFrame: Field? = null
    @Volatile private var fStackScroller: Field? = null
    @Volatile private var fBarState: Field? = null
    @Volatile private var fKeyguard: Field? = null

    // ------------------------------------------------------------ 反射 / SavedState

    private fun findMethod(cls: Class<*>, name: String, vararg params: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val found = runCatching {
                c.getDeclaredMethod(name, *params).apply { isAccessible = true }
            }.getOrNull()
            if (found != null) return found
            c = c.superclass
        }
        return null
    }

    private fun findFieldDeep(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val found = runCatching {
                c.getDeclaredField(name).apply { isAccessible = true }
            }.getOrNull()
            if (found != null) return found
            c = c.superclass
        }
        return null
    }

    /**
     * 无状态可恢复时把 SavedStateRegistry 直接置为 restored 态（等价于 performRestore(null)）。
     * 不依赖字段名：遍历 impl 的 boolean 字段并用公开的 registry.isRestored 逐个验证。
     */
    private fun forceRestored(registry: SavedStateRegistry): String? {
        if (runCatching { registry.isRestored }.getOrDefault(false)) return null
        return runCatching {
            var impl: Any = registry
            var fields = impl.javaClass.declaredFields.filter { it.type == java.lang.Boolean.TYPE }
            if (fields.isEmpty()) {
                val implField = impl.javaClass.declaredFields.firstOrNull {
                    it.type.name.contains("SavedStateRegistryImpl")
                } ?: error("impl_field_not_found")
                implField.isAccessible = true
                impl = implField.get(impl) ?: error("impl_null")
                fields = impl.javaClass.declaredFields.filter { it.type == java.lang.Boolean.TYPE }
            }
            var hitName: String? = null
            for (f in fields) {
                f.isAccessible = true
                val old = f.getBoolean(impl)
                runCatching {
                    f.setBoolean(impl, true)
                    if (registry.isRestored) hitName = f.name
                    else f.setBoolean(impl, old)
                }.onFailure { runCatching { f.setBoolean(impl, old) } }
                if (hitName != null) break
            }
            if (hitName == null) error("restored_field_not_found fields=${fields.map { it.name }}")
            registry.consumeRestoredStateForKey("__qs_style_probe")
            "ok field=$hitName"
        }.exceptionOrNull()?.toString()
    }

    private fun restoreRegistry(registry: SavedStateRegistry): String? {
        val probe = runCatching { registry.consumeRestoredStateForKey("__qs_style_probe") }.exceptionOrNull()
            ?: return null
        return "probe=$probe fix=${forceRestored(registry)} registry=${registry.javaClass.name}"
    }

    private fun ensureSavedStateRestored(view: View, owners: HostOwners): String {
        val viewTreeOwner = runCatching {
            Class.forName("androidx.savedstate.ViewTreeSavedStateRegistryOwner")
                .getDeclaredMethod("get", View::class.java)
                .invoke(null, view) as? SavedStateRegistryOwner
        }.getOrNull()
        val sameOwner = viewTreeOwner === owners
        val diag = "sameOwner=$sameOwner viewTree=${viewTreeOwner?.javaClass?.name} " +
            "lifecycle=${viewTreeOwner?.lifecycle?.currentState}"
        val target = viewTreeOwner ?: owners
        val fix = restoreRegistry(target.savedStateRegistry)
        return "saved_state_diag ${fix ?: "already_restored"} $diag"
    }

    private fun attachViewTreeOwners(view: View, owners: HostOwners): String? {
        val targets = listOf(
            "androidx.lifecycle.ViewTreeLifecycleOwner" to (owners as LifecycleOwner),
            "androidx.savedstate.ViewTreeSavedStateRegistryOwner" to (owners as SavedStateRegistryOwner),
        )
        for ((className, owner) in targets) {
            val err = runCatching {
                val cls = Class.forName(className)
                val setter = cls.methods.firstOrNull { m ->
                    m.name == "set" &&
                        java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                        m.parameterTypes.size == 2 &&
                        m.parameterTypes[0] == View::class.java &&
                        m.parameterTypes[1].isInstance(owner)
                } ?: error("setter_not_found")
                setter.invoke(null, view, owner)
            }.exceptionOrNull()
            if (err != null) return "$className: $err"
        }
        return null
    }

    private fun matchParentParams(parent: ViewGroup): ViewGroup.LayoutParams = when (parent) {
        is LinearLayout -> LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        is FrameLayout -> FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        is RelativeLayout -> RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        else -> ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    // ------------------------------------------------------------ 门控 / 配置

    fun isActive(module: YukiModule): Boolean =
        readBool(module, NevisConfig.KEY_MASTER_SWITCH, true) &&
            readBool(module, NevisConfig.KEY_HYPEROS_QS_PANEL, false)

    private fun readBool(module: YukiModule, key: String, def: Boolean): Boolean {
        if (HookConfigCache.contains(key)) return HookConfigCache.getBoolean(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getBoolean(key, def)
        }.getOrDefault(def)
    }

    private fun readString(module: YukiModule, key: String, def: String): String {
        if (HookConfigCache.contains(key)) return HookConfigCache.getString(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getString(key, def) ?: def
        }.getOrDefault(def)
    }

    private fun readInt(module: YukiModule, key: String, def: Int): Int {
        if (HookConfigCache.contains(key)) return HookConfigCache.getInt(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getInt(key, def)
        }.getOrDefault(def)
    }

    private fun readFloat(module: YukiModule, key: String, def: Float): Float {
        if (HookConfigCache.contains(key)) return HookConfigCache.getFloat(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getFloat(key, def)
        }.getOrDefault(def)
    }

    private val ZH_TILE_LABELS = mapOf(
        "wifi" to "Wi-Fi", "cell" to "移动数据", "bt" to "蓝牙", "flashlight" to "手电筒",
        "sound" to "声音模式", "dnd" to "勿扰", "rotation" to "自动旋转", "airplane" to "飞行模式",
        "hotspot" to "个人热点", "battery" to "省电模式", "screenrecord" to "屏幕录制", "cast" to "投屏",
        "location" to "位置信息", "nfc" to "NFC", "dark" to "深色模式", "night" to "护眼模式",
        "reading_mode" to "阅读模式", "livedisplay" to "显示模式", "anti_flicker" to "防闪烁",
        "aod" to "息屏显示", "ambient_display" to "环境显示", "heads_up" to "悬浮通知",
        "caffeine" to "屏幕常亮", "saver" to "流量节省", "vpn" to "VPN", "sync" to "同步",
        "work" to "工作模式", "gaming" to "游戏模式", "profiles" to "情景模式", "mono" to "单声道",
        "volume_panel" to "音量面板", "soundsearch" to "声音搜索", "powermenu" to "电源菜单",
        "reboot" to "重启", "user" to "用户切换", "weather" to "天气", "locale" to "语言切换",
        "dpi" to "显示密度", "edge_retraction" to "边缘收缩", "inversion" to "颜色反转",
        "bg_auto_clear" to "后台自动清理", "dataswitch" to "数据切换", "cpuinfo" to "CPU 信息",
        "fpsinfo" to "FPS 信息", "compass" to "指南针", "smartpixels" to "智能像素",
        "powershare" to "反向充电", "onthego" to "OTG", "usb_tether" to "USB 共享",
        // 旧模块 id 兼容
        "mobile" to "移动数据", "bluetooth" to "蓝牙", "battery_saver" to "省电模式",
        "screenshot" to "截屏", "silent" to "静音", "dark_mode" to "深色模式",
        "eye_comfort" to "护眼模式", "auto_brightness" to "自动亮度",
    )

    private val EN_TILE_LABELS = mapOf(
        "wifi" to "Wi-Fi", "cell" to "Mobile data", "bt" to "Bluetooth", "flashlight" to "Flashlight",
        "sound" to "Sound", "dnd" to "Do Not Disturb", "rotation" to "Auto-rotate",
        "airplane" to "Airplane mode", "hotspot" to "Hotspot", "battery" to "Battery saver",
        "screenrecord" to "Screen record", "cast" to "Cast", "location" to "Location",
        "nfc" to "NFC", "dark" to "Dark mode", "night" to "Night display",
        "reading_mode" to "Reading mode", "livedisplay" to "Live display",
        "anti_flicker" to "Anti-flicker", "aod" to "AOD", "ambient_display" to "Ambient display",
        "heads_up" to "Heads up", "caffeine" to "Caffeine", "saver" to "Data saver",
        "vpn" to "VPN", "sync" to "Sync", "work" to "Work mode", "gaming" to "Gaming mode",
        "profiles" to "Profiles", "mono" to "Mono audio", "volume_panel" to "Volume",
        "soundsearch" to "Sound search", "powermenu" to "Power menu", "reboot" to "Reboot",
        "user" to "User", "weather" to "Weather", "locale" to "Locale", "dpi" to "Density",
        "edge_retraction" to "Edge retraction", "inversion" to "Color inversion",
        "bg_auto_clear" to "Background clear", "dataswitch" to "Data switch",
        "cpuinfo" to "CPU info", "fpsinfo" to "FPS info", "compass" to "Compass",
        "smartpixels" to "Smart pixels", "powershare" to "Power share",
        "onthego" to "On-the-go", "usb_tether" to "USB tether",
        "mobile" to "Mobile data", "bluetooth" to "Bluetooth", "battery_saver" to "Battery saver",
        "screenshot" to "Screenshot", "silent" to "Silent", "dark_mode" to "Dark mode",
        "eye_comfort" to "Eye comfort", "auto_brightness" to "Auto brightness",
    )

    private fun systemStrings(context: Context): QSStyleStrings {
        val lang = runCatching {
            @Suppress("DEPRECATION")
            context.resources.configuration.locale.language
        }.getOrDefault("en")
        val zh = lang.equals("zh", ignoreCase = true)
        return QSStyleStrings(
            progressLabel = if (zh) "展开进度" else "Expansion",
            brightnessLabel = if (zh) "亮度" else "Brightness",
            volumeLabel = if (zh) "音量" else "Volume",
            notPlayingLabel = if (zh) "未在播放" else "Not playing",
            playDescription = if (zh) "播放展开/收起" else "Play expand / collapse",
            addTilesLabel = if (zh) "添加磁贴" else "Add tiles",
            tileLabels = if (zh) ZH_TILE_LABELS else EN_TILE_LABELS,
        )
    }

    /**
     * 磁贴配色取自「莫奈取色优化」同源 QsPalette；
     * container=null 表示 host 不画背景，由莫奈全屏 scrim 单独提供背景遮罩。
     */
    private fun systemColors(module: YukiModule, context: Context): QSStyleColors {
        val pal = MonetQSHooks.paletteForScrim(module, context)
        return if (pal != null) {
            QSStyleColors(
                container = null,
                primary = CColor(pal.tileActive),
                onPrimary = CColor(pal.labelActive),
                secondary = CColor(pal.tileInactive),
                onSecondary = CColor(pal.labelInactive),
                outline = CColor(pal.switchOutline),
                iconTint = CColor(pal.labelInactive),
                // 亮度/音量竖条未激活轨：与莫奈取色优化 M3E 亮度条同源
                sliderTrack = CColor(pal.brightnessTrackM3e),
            )
        } else {
            // 深浅色双套兜底：莫奈调色板不可用时，浅色模式不能沿用白色前景
            if (isSystemDark()) {
                QSStyleColors(
                    container = null,
                    primary = CColor(0xFF6750A4),
                    onPrimary = CColor.White,
                    secondary = CColor(0x33FFFFFF),
                    onSecondary = CColor.White,
                    outline = CColor(0x66FFFFFF),
                    iconTint = CColor(0xCCFFFFFF),
                    sliderTrack = CColor(0xFF49454F),
                )
            } else {
                QSStyleColors(
                    container = null,
                    primary = CColor(0xFF6750A4),
                    onPrimary = CColor.White,
                    secondary = CColor(0x1A000000),
                    onSecondary = CColor(0xFF1C1B1F),
                    outline = CColor(0x33000000),
                    iconTint = CColor(0xC01C1B1F),
                    sliderTrack = CColor(0xFFE8DEF8),
                )
            }
        }
    }

    /** 系统级 uiMode 判定深浅色（Resources.getSystem() 是系统 config，始终实时准确）。 */
    private var lastColorDark: Boolean? = null
    private var lastColorCheckMs = 0L
    private fun isSystemDark(): Boolean =
        (android.content.res.Resources.getSystem().configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /**
     * 与「莫奈取色优化」同源的惰性刷新：只在深浅色变化或 2s TTL 到期时才重新解析
     * 调色板；颜色未变不写 State，不触发 Compose 重组。底层 paletteForScrim 自身
     * 也按 (dark, seed) 命中缓存，这里再加一层 State 写入门控。
     */
    private fun lazyRefreshColors(module: YukiModule, context: Context) {
        val dark = isSystemDark()
        val now = android.os.SystemClock.uptimeMillis()
        if (dark == lastColorDark && now - lastColorCheckMs < COLOR_TTL_MS) return
        lastColorCheckMs = now
        lastColorDark = dark
        val next = systemColors(module, context)
        if (next != colorsState.value) colorsState.value = next
    }

    private fun ensureHostState(module: YukiModule, context: Context) {
        layoutState.value = readString(module, NevisConfig.KEY_HYPEROS_QS_TILE_LAYOUT, NevisConfig.DEFAULT_HYPEROS_QS_TILE_LAYOUT)
        tileStyleState.value = readString(module, NevisConfig.KEY_HYPEROS_QS_TILE_STYLE, NevisConfig.QS_TILE_STYLE_BLOCK)
        statusBarAlignState.value = readString(module, NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT)
        statusBarOffsetState.value = readInt(module, NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_OFFSET, 0).coerceIn(0, 100)
        statusBarScaleState.value = readFloat(module, NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_SCALE, 1f).coerceIn(0.5f, 2f)
        if (stringsState.value == null) stringsState.value = systemStrings(context)
        lastColorDark = isSystemDark()
        lastColorCheckMs = android.os.SystemClock.uptimeMillis()
        colorsState.value = systemColors(module, context)
        tileContext = context
        val prevAnimType = shadeAnimType
        shadeAnimType = readShadeAnimType(module)
        if (shadeAnimType != prevAnimType) {
            resetHyperosReveal()
            lastSyncOverlay = null
        }
        refreshTileStates(module)
        initSystemSources(module, context)
    }

    private fun readShadeAnimType(module: YukiModule): String =
        NevisConfig.ShadeAnimTypes.normalize(
            readString(
                module, NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE,
                NevisConfig.ShadeAnimTypes.DEFAULT,
            )
        )

    // ------------------------------------------------------------ 真实亮度 / 媒体会话数据源

    /**
     * 与 ROM BrightnessController$4 同源：screen_brightness_float 是亮度条权威值，
     * screen_brightness 整数由 BrightnessSynchronizer 同步，可能滞后；优先 float。
     */
    private fun readSystemBrightness(ctx: Context): Float =
        runCatching {
            val cr = ctx.contentResolver
            val float = Settings.System.getFloat(cr, "screen_brightness_float", -1f)
            if (float >= 0f && !float.isNaN()) float.coerceIn(0f, 1f)
            else Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
        }.getOrDefault(0.5f).coerceIn(0.02f, 1f)

    private fun writeBrightnessNow(module: YukiModule, ctx: Context, value: Float) {
        val cr = ctx.contentResolver
        val linear = value.coerceIn(0.02f, 1f)
        runCatching {
            // 自动亮度模式下直接写亮度会被系统忽略，先切手动
            if (Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            ) {
                Settings.System.putInt(
                    cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                )
            }
            Settings.System.putFloat(cr, "screen_brightness_float", linear)
            Settings.System.putInt(
                cr, Settings.System.SCREEN_BRIGHTNESS,
                (linear * 255f).toInt().coerceIn(1, 255),
            )
        }.onFailure {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastSliderFailLogMs >= 1000L) {
                lastSliderFailLogMs = now
                HookLog.w(module, TAG, "event=qs_style result=brightness_set_fail err=$it")
            }
        }
        // 不调用 DisplayManager.setTemporaryBrightness：临时亮度会持续覆盖系统
        // DisplayPowerController 的亮度状态，使屏幕超时的逐渐变暗（dim 动画）退化为瞬间降低。
        // 仅写 Settings.System，由 ROM 原生亮度同步链路接管，交还系统渐变控制。
    }

    /**
     * 亮度拖动优化：本地 State 每帧乐观更新（Canvas Draw 阶段直接读，零重组、零 Binder 等待），
     * 真正的 Settings.System 写入节流到 ~42Hz 并带 trailing 补写，保证最终值精确落盘。
     */
    private fun setSystemBrightness(module: YukiModule, ctx: Context, value: Float) {
        val clamped = value.coerceIn(0.02f, 1f)
        brightnessState.value = clamped
        val now = android.os.SystemClock.uptimeMillis()
        val elapsed = now - lastBrightnessWriteMs
        if (elapsed >= SLIDER_WRITE_INTERVAL_MS) {
            brightnessWriteTask?.let { sliderWriteHandler.removeCallbacks(it) }
            brightnessWriteTask = null
            pendingBrightness = null
            lastBrightnessWriteMs = now
            writeBrightnessNow(module, ctx, clamped)
            return
        }
        pendingBrightness = clamped
        if (brightnessWriteTask == null) {
            val task = Runnable {
                brightnessWriteTask = null
                val latest = pendingBrightness ?: return@Runnable
                pendingBrightness = null
                lastBrightnessWriteMs = android.os.SystemClock.uptimeMillis()
                writeBrightnessNow(module, ctx, latest)
            }
            brightnessWriteTask = task
            sliderWriteHandler.postDelayed(task, SLIDER_WRITE_INTERVAL_MS - elapsed)
        }
    }

    /** 媒体播放器惰性刷新：仅标题 / 歌手 / 播放态真正变化时才写 State 并重组播放器。 */
    private var lastMediaKey: String? = null
    private fun refreshMedia(module: YukiModule, controller: MediaController) {
        val md = controller.metadata
        val st = controller.playbackState
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val playing = st?.state == PlaybackState.STATE_PLAYING
        if (title.isBlank() && artist.isBlank()) {
            if (lastMediaKey != null) {
                lastMediaKey = null
                mediaState.value = null
            }
            return
        }
        val key = "$title\u0000$artist\u0000$playing"
        if (key == lastMediaKey) return
        lastMediaKey = key
        // 2×2 播放器不展示专辑封面，不再每次回调都取 Bitmap
        mediaState.value = QSStyleMediaData(
            title = title.ifBlank { artist },
            artist = artist,
            albumArt = null,
            playing = playing,
        )
        HookLog.d(module, TAG, "event=qs_style result=media_sync title=$title playing=${st?.state}")
    }

    private fun readSystemVolume(ctx: Context): Float {
        val am = cachedAudioManager ?: (ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
            ?.also { cachedAudioManager = it } ?: return 0.5f
        val max = volumeMax(am)
        val cur = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(max / 2)
        return if (max > 0) (cur.toFloat() / max).coerceIn(0f, 1f) else 0.5f
    }

    private fun volumeMax(am: AudioManager): Int {
        if (cachedVolumeMax <= 0) {
            cachedVolumeMax = runCatching {
                am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            }.getOrDefault(15)
        }
        return cachedVolumeMax
    }

    private fun writeVolumeNow(module: YukiModule, am: AudioManager, value: Float) {
        val max = volumeMax(am)
        val target = (value * max).toInt().coerceIn(0, max)
        runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }.onFailure {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastSliderFailLogMs >= 1000L) {
                lastSliderFailLogMs = now
                HookLog.w(module, TAG, "event=qs_style result=volume_set_fail err=$it")
            }
        }
    }

    /** 音量拖动同亮度：本地乐观更新每帧跟手，AudioManager 写入节流到 ~42Hz + trailing 补写。 */
    private fun setSystemVolume(module: YukiModule, ctx: Context, value: Float) {
        val am = cachedAudioManager ?: (ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
            ?.also { cachedAudioManager = it } ?: return
        val max = volumeMax(am).coerceAtLeast(1)
        val clamped = (value * max).toInt().coerceIn(0, max).toFloat() / max
        volumeState.value = clamped
        val now = android.os.SystemClock.uptimeMillis()
        val elapsed = now - lastVolumeWriteMs
        if (elapsed >= SLIDER_WRITE_INTERVAL_MS) {
            volumeWriteTask?.let { sliderWriteHandler.removeCallbacks(it) }
            volumeWriteTask = null
            pendingVolume = null
            lastVolumeWriteMs = now
            writeVolumeNow(module, am, clamped)
            return
        }
        pendingVolume = clamped
        if (volumeWriteTask == null) {
            val task = Runnable {
                volumeWriteTask = null
                val latest = pendingVolume ?: return@Runnable
                pendingVolume = null
                lastVolumeWriteMs = android.os.SystemClock.uptimeMillis()
                writeVolumeNow(module, am, latest)
            }
            volumeWriteTask = task
            sliderWriteHandler.postDelayed(task, SLIDER_WRITE_INTERVAL_MS - elapsed)
        }
    }

    private const val PROP_MEDIA_SESSIONS_LISTENER = "nevis.qs_style.media_sessions_listener"

    /** 亮度 / 音量各自独立观察者，实时跟随系统值变化；热重载后注销旧 ClassLoader 实例并重建。 */
    private fun ensureSliderObservers(module: YukiModule?, ctx: Context) {
        val appCtx = ctx.applicationContext ?: ctx
        val props = System.getProperties()
        if (brightnessObserver == null || volumeObserver == null) {
            runCatching {
                (props.get(PROP_BRIGHTNESS_OBSERVER) as? ContentObserver)?.let {
                    appCtx.contentResolver.unregisterContentObserver(it)
                }
                (props.get(PROP_VOLUME_OBSERVER) as? ContentObserver)?.let {
                    appCtx.contentResolver.unregisterContentObserver(it)
                }
                props.remove(PROP_BRIGHTNESS_OBSERVER)
                props.remove(PROP_VOLUME_OBSERVER)
            }
            val handler = Handler(Looper.getMainLooper())
            val bObs = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = refreshBrightnessValue(appCtx)
            }
            val vObs = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = refreshVolumeValue(appCtx)
            }
            // 监听 Settings.System 全子树：覆盖 screen_brightness_float / screen_brightness /
            // screen_brightness_for_vr_float / screen_brightness_mode / volume_music 等 ROM 写入。
            runCatching {
                appCtx.contentResolver.registerContentObserver(
                    Settings.System.CONTENT_URI, true, bObs,
                )
                appCtx.contentResolver.registerContentObserver(
                    Settings.System.CONTENT_URI, true, vObs,
                )
                props.put(PROP_BRIGHTNESS_OBSERVER, bObs)
                props.put(PROP_VOLUME_OBSERVER, vObs)
                brightnessObserver = bObs
                volumeObserver = vObs
            }.onFailure {
                if (module != null) {
                    HookLog.w(module, TAG, "event=qs_style result=slider_observer_fail err=$it")
                }
            }
        }
        // 物理音量键 / 第三方 App 调音量的广播兜底。
        // 每次重建必须注销 props 中旧 ClassLoader 的接收器，否则它只会写旧单例的 State。
        if (volumeReceiver == null) {
            runCatching {
                (props.get(PROP_VOLUME_RECEIVER) as? android.content.BroadcastReceiver)?.let {
                    appCtx.unregisterReceiver(it)
                }
                props.remove(PROP_VOLUME_RECEIVER)
            }
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    refreshVolumeValue(context)
                }
            }
            runCatching {
                appCtx.registerReceiver(receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
                props.put(PROP_VOLUME_RECEIVER, receiver)
                volumeReceiver = receiver
            }.onFailure {
                if (module != null) {
                    HookLog.w(module, TAG, "event=qs_style result=volume_receiver_fail err=$it")
                }
            }
        }
    }

    private fun initSystemSources(module: YukiModule, ctx: Context) {
        val appCtx = ctx.applicationContext ?: ctx
        val props = System.getProperties()
        if (cachedAudioManager == null) {
            cachedAudioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }
        ensureSliderObservers(module, appCtx)
        if (mediaSessionsListener == null) {
            val msm = appCtx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            mediaSessionManager = msm
            if (msm != null) {
                runCatching {
                    (props.get(PROP_MEDIA_SESSIONS_LISTENER) as? MediaSessionManager.OnActiveSessionsChangedListener)
                        ?.let { msm.removeOnActiveSessionsChangedListener(it) }
                    props.remove(PROP_MEDIA_SESSIONS_LISTENER)
                }
                val listener = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
                    if (sessions != null) syncMediaController(appCtx, sessions)
                }
                val registered = runCatching {
                    msm.addOnActiveSessionsChangedListener(listener, null)
                    true
                }.getOrElse {
                    // 部分 ROM 要求显式 UserHandle + Handler 重载
                    runCatching {
                        val m = findMethod(
                            MediaSessionManager::class.java,
                            "addOnActiveSessionsChangedListener",
                            MediaSessionManager.OnActiveSessionsChangedListener::class.java,
                            android.content.ComponentName::class.java,
                            android.os.UserHandle::class.java,
                            Handler::class.java,
                        )
                        m?.invoke(
                            msm, listener, null,
                            android.os.Process.myUserHandle(), Handler(Looper.getMainLooper()),
                        )
                        m != null
                    }.getOrDefault(false)
                }
                if (registered) {
                    mediaSessionsListener = listener
                    props.put(PROP_MEDIA_SESSIONS_LISTENER, listener)
                }
            }
        }
        refreshLiveStates(appCtx)
    }

    /** 每次下拉重新展开时主动对齐系统真实状态，并在监听缺失时补注册。 */
    private fun refreshLiveStates(ctx: Context) {
        ensureSliderObservers(lastModule, ctx)
        refreshSliderValues(ctx)
        val msm = mediaSessionManager
            ?: (ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
                ?.also { mediaSessionManager = it }
        val sessions = runCatching { msm?.getActiveSessions(null) }.getOrNull().orEmpty()
        syncMediaController(ctx, sessions)
    }

    private fun refreshSliderValues(ctx: Context) {
        refreshBrightnessValue(ctx)
        refreshVolumeValue(ctx)
    }

    private fun refreshBrightnessValue(ctx: Context) {
        val b = readSystemBrightness(ctx)
        if (abs(b - brightnessState.value) > 0.004f) brightnessState.value = b
    }

    private fun refreshVolumeValue(ctx: Context) {
        val v = readSystemVolume(ctx)
        if (abs(v - volumeState.value) > 0.004f) volumeState.value = v
    }

    /** 媒体会话新增 / 切换 / 消失时重绑 controller 回调，并立即同步标题、歌手与播放态。 */
    private fun syncMediaController(ctx: Context, sessions: List<MediaController>) {
        val module = lastModule ?: return
        val controller = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.metadata != null }
            ?: sessions.firstOrNull()
        if (controller == null) {
            mediaCallback?.let { cb -> runCatching { mediaController?.unregisterCallback(cb) } }
            mediaController = null
            mediaCallback = null
            if (lastMediaKey != null || mediaState.value != null) {
                lastMediaKey = null
                mediaState.value = null
            }
            return
        }
        if (controller !== mediaController) {
            mediaCallback?.let { cb -> runCatching { mediaController?.unregisterCallback(cb) } }
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) =
                    refreshMedia(module, controller)

                override fun onPlaybackStateChanged(state: PlaybackState?) =
                    refreshMedia(module, controller)
            }
            runCatching { controller.registerCallback(cb) }
                .onFailure { HookLog.w(module, TAG, "event=qs_style result=media_callback_fail err=$it") }
            mediaController = controller
            mediaCallback = cb
            lastMediaKey = null
        }
        refreshMedia(module, controller)
    }

    private fun onMediaAction(module: YukiModule, action: String) {
        val tc = mediaController?.transportControls ?: return
        runCatching {
            when (action) {
                "play" -> tc.play()
                "pause" -> tc.pause()
                "next" -> tc.skipToNext()
                "prev" -> tc.skipToPrevious()
            }
        }.onFailure { HookLog.w(module, TAG, "event=qs_style result=media_action_fail action=$action err=$it") }
    }

    // ------------------------------------------------------------ 系统 QSTile 链路（数据源 / 状态 / 点击）

    /** 沿类与接口继承链找 QSTile$Callback 接口，用于动态代理监听系统状态变化。 */
    private fun findCallbackClass(tile: Any): Class<*>? {
        val visited = mutableSetOf<Class<*>>()
        fun scan(c: Class<*>?): Class<*>? {
            if (c == null || c == Any::class.java || !visited.add(c)) return null
            c.declaredClasses.firstOrNull { it.isInterface && it.name.contains("Callback") }?.let { return it }
            for (i in c.interfaces) scan(i)?.let { return it }
            return scan(c.superclass)
        }
        return scan(tile.javaClass)
    }

    /** 反射查找缓存：避免每次 syncSystemTiles / readTileState 重复遍历继承链。 */
    private val tileSpecCache = java.util.IdentityHashMap<Any, String>()
    private val tileMethodCache = HashMap<String, Method?>()
    private val tileFieldCache = HashMap<String, Field?>()

    private fun cachedFindMethod(cls: Class<*>, name: String, vararg params: Class<*>): Method? {
        val key = cls.name + "#" + name + params.joinToString(",") { it.name }
        return tileMethodCache.getOrPut(key) { findMethod(cls, name, *params) }
    }

    private fun cachedFindField(cls: Class<*>, name: String): Field? =
        tileFieldCache.getOrPut(cls.name + "#" + name) { findFieldDeep(cls, name) }

    private fun readTileSpec(tile: Any): String? {
        tileSpecCache[tile]?.let { return it }
        val m = cachedFindMethod(tile.javaClass, "getTileSpec") ?: return null
        return runCatching { m.invoke(tile) as? String }.getOrNull()?.also { tileSpecCache[tile] = it }
    }

    /**
     * 把 QSTile.State.icon / iconSupplier.get() 的结果解包成 Drawable。
     * ROM 里两者都不是 Drawable 本身，而是 QSTile.Icon 包装
     * （QSTileImpl$DrawableIcon / ResourceIcon，需调用 getDrawable(Context)）。
     */
    private fun resolveIconDrawable(obj: Any?, ctx: Context): android.graphics.drawable.Drawable? {
        if (obj == null) return null
        if (obj is android.graphics.drawable.Drawable) return obj
        return runCatching {
            cachedFindMethod(obj.javaClass, "getDrawable", Context::class.java)
                ?.invoke(obj, ctx) as? android.graphics.drawable.Drawable
        }.getOrNull() ?: runCatching {
            cachedFindMethod(obj.javaClass, "getDrawable")?.invoke(obj)
                as? android.graphics.drawable.Drawable
        }.getOrNull()
    }

    /** 从 QSTile.getState() 读取真实 label / 激活态 / 图标；不修改系统状态。 */
    private fun readTileState(tile: Any, spec: String, ctx: Context): QSStyleTileData? {
        val state = runCatching { cachedFindMethod(tile.javaClass, "getState")?.invoke(tile) }.getOrNull() ?: return null
        val st = runCatching { cachedFindField(state.javaClass, "state")?.get(state) as? Int }.getOrDefault(1)
        val label = runCatching {
            cachedFindField(state.javaClass, "label")?.get(state) as? CharSequence
        }.getOrNull()?.toString()?.takeIf { it.isNotEmpty() }
            ?: probedLabelOverrides[spec]
            ?: stringsState.value?.tileLabels?.get(spec)
            ?: spec
        // ① 原生 state.icon（DrawableIcon / ResourceIcon / framework Icon 包装）
        val iconObj = runCatching { cachedFindField(state.javaClass, "icon")?.get(state) }.getOrNull()
        var drawable = resolveIconDrawable(iconObj, ctx)
        // ② ROM CustomTile.handleUpdateState 实证：第三方 TileService 图标放在
        //    QSTile.State.iconSupplier (Supplier<QSTile.Icon>)，state.icon 恒为 null。
        //    CustomTile$$ExternalSyntheticLambda1.get() 返回 QSTileImpl$DrawableIcon，
        //    必须再解一层 getDrawable(Context) 才能拿到 TileService 提供的真实图标。
        if (drawable == null) {
            val supplier = runCatching {
                cachedFindField(state.javaClass, "iconSupplier")?.get(state)
            }.getOrNull()
            val supplied = runCatching {
                when (supplier) {
                    is java.util.function.Supplier<*> -> supplier.get()
                    else -> supplier?.let { cachedFindMethod(it.javaClass, "get")?.invoke(it) }
                }
            }.getOrNull()
            drawable = resolveIconDrawable(supplied, ctx)
        }
        // ③ 兜底：probeAllTiles 从 ServiceInfo 读取的第三方应用图标
        drawable = drawable ?: probedIconOverrides[spec]
        return QSStyleTileData(
            spec = spec,
            label = label,
            active = st == 2,
            disabled = st == 0,
            icon = drawable,
        )
    }

    /**
     * 实机渲染严格以 SystemUI 入口为准：systemTiles 来自 QSPanel#setTiles /
     * QSTileHost#getTiles() 返回的真实 QSTile 列表。模块布局配置只决定优先顺序与显示子集；
     * 配置中系统不存在的 spec 自动忽略，不足时从系统实际可用 spec 补齐。
     * 静态 49 项目录仅用于 App 内预览/编辑候选，不参与实机渲染。
     */
    private fun refreshTileStates(module: YukiModule) {
        // 热重载重建单例后 systemTiles 为空、且 ROM 未必再调 setTiles：
        // 优先从跨热重载持久化的 QSPanel#getHost().getTiles() 恢复最新真实 QSTile 列表，
        // 其次回退 QSPanel.mRecords，避免编辑磁贴后算成空列表（图标全丢、点击无效）。
        if (systemTiles.isEmpty()) {
            val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
            if (panel != null) lastQsPanelRef = WeakReference(panel)
            val host = panel?.let { p ->
                runCatching { findMethod(p.javaClass, "getHost")?.invoke(p) }.getOrNull()
            }
            val tiles = host?.let { h ->
                runCatching { findMethod(h.javaClass, "getTiles")?.invoke(h) as? Collection<*> }.getOrNull()
            }
            val ctx = tileContext ?: (panel as? View)?.context ?: hostContext()
            if (tiles != null && ctx != null) {
                syncSystemTiles(module, tiles, ctx)
            } else {
                val recs = panel?.let { p ->
                    runCatching { findFieldDeep(p.javaClass, "mRecords")?.get(p) as? ArrayList<*> }.getOrNull()
                }
                val fallback = ArrayList<Any>()
                if (recs != null) {
                    for (r in recs) {
                        val t = runCatching { findFieldDeep(r.javaClass, "tile")?.get(r) }.getOrNull()
                            ?: continue
                        fallback.add(t)
                    }
                }
                if (fallback.isNotEmpty() && ctx != null) syncSystemTiles(module, fallback, ctx)
            }
        }
        val ctx = tileContext ?: (lastQsPanelRef?.get() as? View)?.context ?: hostContext() ?: return
        // 编辑页新增的 spec 若不在 QSPanel 当前列表内（ROM 支持但未加入），
        // 用 QSTileHost#createTile 按需创建独立实例，确保编辑后实时生效且重启后同样生效。
        val missing = layoutState.value.split(",")
            .map { it.trim() }
            .map { SPEC_ALIASES[it] ?: it }
            .distinct()
            .filter { it.isNotBlank() && it !in systemTiles }
        if (missing.isNotEmpty()) {
            val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
            val host = panel?.let { p ->
                runCatching { findMethod(p.javaClass, "getHost")?.invoke(p) }.getOrNull()
            }
            val createTile = host?.let { findMethod(it.javaClass, "createTile", String::class.java) }
            if (host != null && createTile != null) {
                var created = false
                for (spec in missing) {
                    val tile = runCatching { createTile.invoke(host, spec) }.getOrNull() ?: continue
                    if (readTileSpec(tile) == null) continue
                    systemTiles[spec] = tile
                    probedTiles[spec] = tile
                    created = true
                }
                if (created) syncSystemTiles(module, ArrayList<Any>(systemTiles.values), ctx)
            }
        }
        val preferred = layoutState.value.split(",")
            .map { it.trim() }
            .map { SPEC_ALIASES[it] ?: it }
            .distinct()
            .filter { it in systemTiles }
        // 不再硬截断 12 个：用户可自由增删并滚动，按 layout 优先顺序全部展示真实可用项
        val ordered = (preferred + systemTiles.keys.filter { it !in preferred }).take(64)
        val data = ordered.mapNotNull { spec ->
            systemTiles[spec]?.let { readTileState(it, spec, ctx) }
        }
        tileStates.value = data
    }

    /** 从 QSPanel#setTiles / QSTileHost#getTiles() 同步系统真实 tile 列表并注册状态回调。 */
    private fun syncSystemTiles(module: YukiModule, tiles: Collection<*>, context: Context) {
        tileContext = context
        lastQsPanelRef?.get()?.let { persistQsPanel(it) }
        val previous = LinkedHashMap(systemTiles)
        val next = LinkedHashMap<String, Any>()
        var instancesChanged = false
        for (tile in tiles) {
            if (tile == null) continue
            val spec = readTileSpec(tile) ?: continue
            next[spec] = tile
            if (previous[spec] !== tile) instancesChanged = true
        }
        val specsChanged = previous.keys != next.keys
        systemTiles.clear()
        systemTiles.putAll(next)
        // 移除已失效 spec 的回调缓存，避免实例重建后不再注册
        tileCallbacks.keys.retainAll { it in systemTiles }
        for ((spec, tile) in next) {
            if (!instancesChanged && tileCallbacks.containsKey(spec)) continue
            val cbCls = findCallbackClass(tile) ?: continue
            val proxy = java.lang.reflect.Proxy.newProxyInstance(
                cbCls.classLoader,
                arrayOf(cbCls),
                java.lang.reflect.InvocationHandler { _, method, _ ->
                    if (method.name == "onStateChanged") {
                        val root = overlays.values.firstOrNull()?.root
                        if (root != null && Looper.myLooper() != Looper.getMainLooper()) {
                            root.post { refreshTileStates(module) }
                        } else {
                            refreshTileStates(module)
                        }
                    }
                    null
                },
            )
            val addCb = tile.javaClass.methods.firstOrNull {
                it.name == "addCallback" && it.parameterTypes.size == 1 &&
                    it.parameterTypes[0].isAssignableFrom(cbCls)
            }
            if (addCb == null) {
                HookLog.w(module, TAG, "event=qs_style result=add_callback_missing spec=$spec cb=${cbCls.name}")
            } else {
                runCatching { addCb.invoke(tile, proxy) }
                    .onFailure { HookLog.w(module, TAG, "event=qs_style result=tile_callback_fail spec=$spec err=$it") }
            }
            tileCallbacks[spec] = proxy
        }
        if (specsChanged || instancesChanged || tileStates.value.isEmpty()) {
            refreshTileStates(module)
            pushTilesToApp(module, context)
            HookLog.i(module, TAG, "event=qs_style result=tiles_sync count=${systemTiles.size} shown=${tileStates.value.size}")
        }
    }

    private fun drawableToBitmap(d: android.graphics.drawable.Drawable?): Bitmap? {
        if (d == null) return null
        return runCatching {
            // 32×32 足够编辑页预览，且 49 项一次性经 Intent 传递约 200KB，
            // 远离 Binder 1MB 上限（避免 TransactionTooLargeException 崩溃）。
            val size = 32
            val copy = d.constantState?.newDrawable()?.mutate() ?: d
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            copy.setBounds(0, 0, size, size)
            copy.draw(c)
            bmp
        }.getOrNull()
    }

    private fun customTilePackage(spec: String): String? {
        if (!spec.startsWith("custom(")) return null
        val cn = runCatching {
            android.content.ComponentName.unflattenFromString(
                spec.removePrefix("custom(").removeSuffix(")")
            )
        }.getOrNull() ?: return null
        return cn.packageName
    }

    /** 把 SystemUI **全部**真实磁贴（含图标位图与第三方 custom(...) 入口）推送给 App 编辑页。 */
    private fun pushTilesToApp(module: YukiModule, context: Context) {
        val ctx = tileContext ?: context
        // 编辑页候选 = SystemUI 动态探测出的全部可用 spec（stock 未加入项 + 第三方 TileService）
        //            ∪ 当前面板真实磁贴。
        // systemTiles 会随 ROM 每次 QSPanel#setTiles 被重置为「当前已添加项」，
        // 若只推 systemTiles，编辑页候选会退化成仅原 ROM 已添加的部分。
        val all = LinkedHashMap<String, Any>()
        all.putAll(probedTiles)
        all.putAll(systemTiles)
        val data = ArrayList<QSStyleTileData>()
        val seen = HashSet<String>()
        for ((spec, tile) in all) {
            val d = readTileState(tile, spec, ctx) ?: continue
            data += d
            seen += spec
        }
        // createTile 失败时仍用 PackageManager 枚举到的 ServiceInfo 图标/标签补进候选，
        // 保证「SystemUI 能识别的」第三方入口全部可见且不缺图标。
        for ((spec, icon) in probedIconOverrides) {
            if (spec in seen) continue
            data += QSStyleTileData(
                spec = spec,
                label = probedLabelOverrides[spec] ?: spec,
                active = false,
                icon = icon,
            )
            seen += spec
        }
        for ((spec, label) in probedLabelOverrides) {
            if (spec in seen) continue
            data += QSStyleTileData(spec = spec, label = label, active = false)
            seen += spec
        }
        if (data.isEmpty()) return
        val specs = ArrayList<String>()
        val labels = ArrayList<String>()
        val icons = ArrayList<Bitmap>()
        val active = ArrayList<Int>()
        val disabled = ArrayList<Int>()
        val packages = ArrayList<String>()
        for (t in data) {
            specs += t.spec
            labels += t.label
            icons += drawableToBitmap(t.icon) ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            active += if (t.active) 1 else 0
            disabled += if (t.disabled) 1 else 0
            packages += customTilePackage(t.spec) ?: ""
        }
        runCatching {
            context.sendBroadcast(
                Intent(XposedRepo.ACTION_QS_TILES_SYNC)
                    .setPackage(XposedRepo.APP_PACKAGE)
                    .putStringArrayListExtra(XposedRepo.EXTRA_QS_SPECS, specs)
                    .putStringArrayListExtra(XposedRepo.EXTRA_QS_LABELS, labels)
                    .putParcelableArrayListExtra(XposedRepo.EXTRA_QS_ICONS, icons)
                    .putIntegerArrayListExtra(XposedRepo.EXTRA_QS_ACTIVE, active)
                    .putIntegerArrayListExtra(XposedRepo.EXTRA_QS_DISABLED, disabled)
                    .putStringArrayListExtra(XposedRepo.EXTRA_QS_PACKAGES, packages)
            )
        }.onFailure { HookLog.w(module, TAG, "event=qs_style result=tiles_push_fail err=$it") }
    }

    /**
     * 为面板上实际显示的第三方磁贴保持 TileService 监听与绑定。
     * ROM CustomTile#handleSetListening(true) 才会 updateDefaultTileAndIcon + refreshState +
     * TileServiceManager.setBindRequested(true)；探测阶段短暂监听后解绑会导致点击被静默吞掉。
     */
    private fun ensureCustomTilesListening() {
        customReleaseTask?.let { sliderWriteHandler.removeCallbacks(it) }
        customReleaseTask = null
        val visible = tileStates.value.map { it.spec }.filter { it.startsWith("custom(") }.toSet()
        val setListening = { tile: Any, listen: Boolean ->
            runCatching {
                cachedFindMethod(
                    tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                )?.invoke(tile, PANEL_LISTENING_KEY, listen)
            }
        }
        for (spec in visible) {
            val tile = systemTiles[spec] ?: continue
            if (spec !in customListeningSpecs) {
                setListening(tile, true)
                runCatching { cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile) }
                customListeningSpecs += spec
            }
        }
        for (spec in (customListeningSpecs - visible)) {
            systemTiles[spec]?.let { setListening(it, false) }
            customListeningSpecs -= spec
        }
    }

    /** 面板收起后延迟释放第三方监听，兼顾反复下拉的响应速度与第三方服务占用。 */
    private fun scheduleCustomTilesRelease() {
        if (customListeningSpecs.isEmpty() || customReleaseTask != null) return
        val task = Runnable {
            customReleaseTask = null
            val stale = customListeningSpecs.toList()
            customListeningSpecs.clear()
            for (spec in stale) {
                val tile = systemTiles[spec] ?: continue
                runCatching {
                    cachedFindMethod(
                        tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                    )?.invoke(tile, PANEL_LISTENING_KEY, false)
                }
            }
        }
        customReleaseTask = task
        sliderWriteHandler.postDelayed(task, 4000L)
    }

    /** 点击 / 长按直接走 ROM 原生 QSTile.click() / longClick() 通道，并同步真实状态。 */
    private fun invokeTile(module: YukiModule, spec: String, methodName: String) {
        val tile = systemTiles[spec] ?: return
        val m = cachedFindMethod(tile.javaClass, methodName)
        if (m == null) {
            HookLog.w(module, TAG, "event=qs_style result=tile_method_missing spec=$spec method=$methodName")
            return
        }
        if (methodName == "click" && spec.startsWith("custom(")) {
            // CustomTile#handleClick 首行在 mTile.state == STATE_UNAVAILABLE(0) 时直接 return，
            // 末尾还需要 mService 已绑定；服务绑定异步，未就绪时等待后再投递点击。
            ensureCustomTilesListening()
            val ready = runCatching {
                val service = cachedFindField(tile.javaClass, "mService")?.get(tile)
                val tileObj = cachedFindField(tile.javaClass, "mTile")?.get(tile)
                val state = tileObj?.let {
                    cachedFindMethod(it.javaClass, "getState")?.invoke(it) as? Int
                } ?: 0
                service != null && state != 0
            }.getOrDefault(false)
            if (!ready) {
                runCatching { cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile) }
                val retry = Runnable {
                    runCatching { m.invoke(tile) }
                        .onFailure {
                            HookLog.w(module, TAG, "event=qs_style result=tile_click fail spec=$spec err=$it")
                        }
                    scheduleTileStateRefresh(module, tile)
                }
                val root = overlays.values.firstOrNull()?.root
                if (root != null) root.postDelayed(retry, 220L)
                else sliderWriteHandler.postDelayed(retry, 220L)
                return
            }
        }
        runCatching { m.invoke(tile) }
            .onFailure { HookLog.w(module, TAG, "event=qs_style result=tile_$methodName fail spec=$spec err=$it") }
        // QSTileImpl#click() 经 handler 异步投递 handleClick()；正常由
        // QSTile$Callback.onStateChanged 刷新，这里补一次延迟 refreshState 兜底。
        if (methodName == "click") scheduleTileStateRefresh(module, tile)
    }

    private fun scheduleTileStateRefresh(module: YukiModule, tile: Any) {
        val task = Runnable {
            runCatching { findMethod(tile.javaClass, "refreshState")?.invoke(tile) }
            refreshTileStates(module)
        }
        val root = overlays.values.firstOrNull()?.root
        if (root != null) root.postDelayed(task, 180L)
        else sliderWriteHandler.postDelayed(task, 180L)
    }

    /**
     * 长按磁贴：有 DetailAdapter 的磁贴（如蓝牙、Wi-Fi）必须走 ROM 原生
     * `QSPanel#openDetails(spec)` → `showDetailAdapter` → `QSDetail#handleShowingDetail`，
     * 才会触发「磁贴详细卡片」浮层；`QSTileImpl#longClick()` 在 OnyxUI 上只会
     * `postStartActivityDismissingKeyguard(getLongClickIntent())` 打开设置页，不出详情菜单。
     * 无详情适配器 / 面板不可用时回退原生长按。
     */
    private fun openTileDetail(module: YukiModule, spec: String) {
        val panel = lastQsPanelRef?.get()
        if (panel != null) {
            val open = findMethod(panel.javaClass, "openDetails", java.lang.String::class.java)
            if (open != null) {
                // 把自绘磁贴的屏幕矩形交给详情卡片，替换 ROM 的 (x=width/2, y=0) 顶端起点
                val rect = tileBounds[spec]
                QsTileDetailCardHooks.provideCustomAnchor(rect)
                val err = runCatching { open.invoke(panel, spec) }.exceptionOrNull()
                if (err == null) {
                    HookLog.d(module, TAG, "event=qs_style result=detail_open spec=$spec anchor=$rect")
                    return
                }
                HookLog.w(module, TAG, "event=qs_style result=detail_open_fail spec=$spec err=$err")
            }
        }
        invokeTile(module, spec, "longClick")
    }

    // ------------------------------------------------------------ 挂载 / 更新 / 撤出

    /**
     * QS 专属展开进度：smali 实证 `getQsExpansionFraction()` =
     * `(mQsExpansionHeight - mQsMinExpansionHeight) / (mQsMaxExpansionHeight - mQsMinExpansionHeight)`。
     * 逐帧路径直接读三个字段，避免每帧一次 Java 反射方法调用与装箱。
     */
    private fun qsFraction(npc: Any): Float {
        // 热路径（逐帧）：字段已缓存且可直接读，去掉 runCatching 包装与装箱开销
        val hField = fQsExpansionHeight
        val minField = fQsMinHeight
        val maxField = fQsMaxHeight
        if (hField != null && minField != null && maxField != null) {
            val min = minField.getInt(npc)
            val max = maxField.getInt(npc)
            if (max > min) {
                return ((hField.getFloat(npc) - min) / (max - min)).coerceIn(0f, 1f)
            }
        }
        val m = mQsFrac ?: return expansionFallback
        val v = runCatching { m.invoke(npc) as? Number }.getOrNull()?.toFloat()
        return (v ?: expansionFallback).coerceIn(0f, 1f)
    }

    /**
     * 逐帧热路径：优先直接读已缓存的 `mBarState` 字段（一次字段读，无装箱/二次反射），
     * 仅在字段不可用时才回落到 `mKeyguardShowing`。
     */
    private fun isKeyguard(npc: Any): Boolean {
        val bar = fBarState
        if (bar != null) {
            val state = runCatching { bar.getInt(npc) }.getOrNull()
            if (state != null) return state == 1
        }
        val kg = fKeyguard ?: return false
        return runCatching { kg.getBoolean(npc) }.getOrDefault(false)
    }

    /**
     * 逐帧强制保持原生 QS 根节点（mQsFrame）隐藏/不可点：ROM 手势回调会重新
     * setVisibility(VISIBLE)，必须每帧压回。父 View INVISIBLE 时整棵子树都不绘制、
     * 不接受点击，无需遍历 285 个子 View；值未变不写属性，不增加卡顿。
     */
    private fun enforceNativeQsHidden(states: List<NativeState>) {
        for (s in states) {
            if (s.view.visibility != View.INVISIBLE) s.view.visibility = View.INVISIBLE
            if (s.view.isClickable) s.view.isClickable = false
            if (s.view.isFocusable) s.view.isFocusable = false
            if (s.view.isEnabled) s.view.isEnabled = false
        }
    }

    private fun restoreNativeQs(states: List<NativeState>) {
        for (s in states) {
            s.view.isEnabled = s.enabled
            s.view.isFocusable = s.focusable
            s.view.isClickable = s.clickable
            s.view.visibility = s.visibility
        }
    }

    /** 找 ROM 原生媒体播放器 MediaHeaderView（位于通知滚动容器内，不在 mQsFrame 子树里）。 */
    private fun findMediaHeaderView(npc: Any): View? {
        val scroller = runCatching {
            (fStackScroller?.get(npc) ?: fQsFrame?.get(npc)) as? View
        }.getOrNull() ?: return null
        fun walk(v: View): View? {
            if (v.javaClass.simpleName.contains("MediaHeaderView", ignoreCase = true)) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    v.getChildAt(i)?.let { found -> walk(found)?.let { return it } }
                }
            }
            return null
        }
        return walk(scroller)
    }

    private fun dumpShadeChildren(shadeRoot: ViewGroup): String =
        (0 until shadeRoot.childCount).joinToString(";") { i ->
            val c = shadeRoot.getChildAt(i) ?: return@joinToString "?"
            "${c.javaClass.simpleName}#${c.id}:v=${c.visibility},${c.width}x${c.height}"
        }.take(600)

    // ---- 逐帧合并：setExpandedHeightInternal / NPC#setQsExpansion 同帧都会进入 syncShade ----
    @Volatile private var pendingSyncModule: YukiModule? = null
    @Volatile private var pendingSyncNpc: Any? = null
    private var syncFramePosted = false

    private fun scheduleSyncShade(module: YukiModule, npc: Any) {
        pendingSyncModule = module
        pendingSyncNpc = npc
        if (syncFramePosted) return
        syncFramePosted = true
        Choreographer.getInstance().postFrameCallback { _ ->
            syncFramePosted = false
            val m = pendingSyncModule
            val n = pendingSyncNpc
            pendingSyncModule = null
            pendingSyncNpc = null
            if (m != null && n != null) {
                runCatching { syncShade(m, n) }
                    .onFailure { HookLog.w(m, TAG, "event=qs_style result=sync_fail err=$it") }
            }
        }
    }

    private fun syncShade(module: YukiModule, npc: Any) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val frame = runCatching { fQsFrame?.get(npc) }.getOrNull() as? View
            frame?.post { syncShade(module, npc) }
            return
        }
        lastNpcRef = WeakReference(npc)
        val on = isActive(module)
        val qsFrame = runCatching { fQsFrame?.get(npc) }.getOrNull() as? View
        val shadeRoot = qsFrame?.parent as? ViewGroup
        if (shadeRoot == null) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastHostFailMs > 2000L) {
                lastHostFailMs = now
                HookLog.w(
                    module, TAG,
                    "event=qs_style result=host_fail reason=qs_frame_null npc=${npc.javaClass.simpleName}",
                )
            }
            return
        }
        val cur = overlays[shadeRoot]
        if (!on) {
            if (cur != null) detachShade(module, shadeRoot, cur)
            return
        }
        // 与「莫奈取色优化」同源的惰性取色刷新：深浅色变化或 2s TTL 到期才重算
        lazyRefreshColors(module, shadeRoot.context)
        if (cur == null) {
            attachShade(module, shadeRoot, npc)
        } else {
            updateShade(cur, npc)
        }
    }

    private var lastSyncOverlay: ShadeOverlay? = null
    private var lastSyncP = -1f
    private var lastSyncKeyguard = false
    private var lastSyncCollapsing = false

    private fun updateShade(cur: ShadeOverlay, npc: Any) {
        val keyguard = isKeyguard(npc)
        val p = if (keyguard) 0f else qsFraction(npc)
        // 每次从完全收起态重新下拉时，把内部滚动容器定位到顶部
        if (keyguard || p <= 0.02f) {
            cur.wasCollapsed = true
        } else if (cur.wasCollapsed) {
            cur.wasCollapsed = false
            cur.scroller.scrollTo(0, 0)
            runCatching { (cur.scroller as? QsStyleScrollView)?.cancelOverscroll() }
            // 每次从收起态重新下拉，主动对齐亮度、音量与当前媒体会话真实状态
            refreshLiveStates(cur.root.context)
        }
        // 收起/回弹动画抵达两端后自动结束跟手态，避免交互门控一直不放行
        if (cur.collapsing && (keyguard || p <= 0.02f || p >= 0.99f)) cur.collapsing = false
        // HyperOS 触发式动画：P 直接以默认动画的 qsFraction 为参考对象，
        // 展开态为 1，从展开后的面板开始上移收起那一刻起算，直到完全收起为 0。
        // 状态机放在早退之前，保证端点也触发。
        if (shadeAnimType == NevisConfig.ShadeAnimTypes.HYPEROS) {
            driveHyperosReveal(cur, npc, p, keyguard)
        } else if (revealPhase != 0 || revealState.value != null) {
            // 切回默认 type：交还内容 alpha 与 host 透明度给原逻辑，强制重写一次属性
            resetHyperosReveal()
            lastSyncOverlay = null
        }
        // 同一帧多个 hook（setExpandedHeightInternal / setQsExpansion / onCollapseDrag）
        // 会重复进入：进度与锁屏态完全未变时跳过属性写，仍压回原生隐藏。
        if (cur === lastSyncOverlay && p == lastSyncP && keyguard == lastSyncKeyguard &&
            cur.collapsing == lastSyncCollapsing
        ) {
            if (!keyguard) enforceNativeQsHidden(cur.nativeQs)
            return
        }
        lastSyncOverlay = cur
        lastSyncP = p
        lastSyncKeyguard = keyguard
        lastSyncCollapsing = cur.collapsing
        // 展开期间保持面板上第三方 TileService 的监听/绑定，收起后延迟释放
        if (keyguard || p <= 0.02f) scheduleCustomTilesRelease() else ensureCustomTilesListening()
        if (shadeAnimType == NevisConfig.ShadeAnimTypes.HYPEROS) {
            // 缩放与逐层内容透明度由 revealState 驱动，不按 shade 进度逐帧 scrub
            applyHyperosReveal(cur)
        } else {
            // 默认：整体向下位移淡入
            val dy = -(1f - p) * 48f * cur.root.resources.displayMetrics.density
            // 值未变不重复写属性，避免逐帧 invalidate / requestLayout
            if (cur.root.alpha != p) cur.root.alpha = p
            if (cur.root.translationY != dy) cur.root.translationY = dy
            val cx = cur.root.width / 2f
            val cy = cur.root.height / 2f
            if (cur.root.pivotX != cx || cur.root.pivotY != cy) {
                cur.root.pivotX = cx
                cur.root.pivotY = cy
            }
            if (cur.root.scaleX != 1f) cur.root.scaleX = 1f
            if (cur.root.scaleY != 1f) cur.root.scaleY = 1f
        }
        val interactive = (p >= 0.99f || cur.collapsing) && !keyguard
        if (cur.root.interactive != interactive) {
            cur.root.interactive = interactive
            cur.scroller.isEnabled = interactive
        }
        // 只锁屏时 GONE；非锁屏恒 VISIBLE + alpha=0 隐藏，
        // 避免下拉/收起途中 GONE↔VISIBLE 触发整棵 shade 与 ComposeView 重新 measure/layout。
        val vis = if (keyguard) View.GONE else View.VISIBLE
        if (cur.root.visibility != vis) cur.root.visibility = vis
        // 锁屏交还 ROM；非锁屏 QS 展开时逐帧强制压回原生 QS 隐藏/禁点，
        // 覆盖 ROM 手势回调中重新 setVisibility(VISIBLE) 的情况。
        if (keyguard) restoreNativeQs(cur.nativeQs) else enforceNativeQsHidden(cur.nativeQs)
    }

    /** 中止并复位 HyperOS 展开动画（锁屏 / 切回默认 type / 完全收起时）。 */
    private fun resetHyperosReveal() {
        revealAnimator?.cancel()
        revealAnimator = null
        revealPhase = 0
        lastTriggerDir = 0
        lastTriggerTarget = 0
        if (revealState.value != null) revealState.value = null
    }

    /**
     * HyperOS 兼容触发状态机（方向 + p 区间），p 与默认动画同源（[qsFraction]）：
     *  - 展开态 p=1，从展开后的面板开始上移收起的那一刻起 p 从 1 递减，
     *    只要处于收起方向且 p<1 即直接收起，直到完全收起 p=0；
     *  - 收起途中（p∈0.5~1）改为下滑则重新展开；
     *  - 拉出时 p>0.5 触发展开，超过 0.5 后改为上移则收起；
     *  - 同方向持续移动不重复起动画，仅方向翻转且条件满足时切换。
     */
    private fun driveHyperosReveal(cur: ShadeOverlay, npc: Any, p: Float, keyguard: Boolean) {
        if (keyguard || p <= 0.02f) {
            resetHyperosReveal()
            revealState.value = 0f
            gestureDir = 0
            lastHyperosP = 0f
            return
        }
        val dp = p - lastHyperosP
        if (dp > HYPEROS_DIR_EPS) gestureDir = 1
        else if (dp < -HYPEROS_DIR_EPS) gestureDir = -1
        lastHyperosP = p

        val target = when {
            gestureDir < 0 && p < 1f -> -1
            gestureDir > 0 && p > HYPEROS_EXPAND_THRESHOLD -> 1
            else -> 0
        }
        if (target != 0 && (target != lastTriggerTarget || gestureDir != lastTriggerDir)) {
            lastTriggerTarget = target
            lastTriggerDir = gestureDir
            startHyperosReveal(cur, npc, toExpanded = target > 0)
        } else if (target == 0 && revealPhase == 0 && revealState.value == null) {
            revealState.value = 0f
        }
    }

    /**
     * 播放一次 HyperOS 展开或收起动画：
     *  - 展开：[revealState] 走线性时间（0→1），由 Compose 侧对每层局部时间完整套用
     *    [HyperOsShadeAnim.EXPAND_INTERPOLATOR]（快→慢），铺满 [HyperOsShadeAnim.EXPAND_MS]；
     *  - 收起：沿用 [HyperOsShadeAnim.COLLAPSE_INTERPOLATOR] 快速收敛链路（观感已确认）。
     * 容器本身不再整体缩放。
     */
    private fun startHyperosReveal(cur: ShadeOverlay, npc: Any, toExpanded: Boolean) {
        revealAnimator?.cancel()
        revealPhase = if (toExpanded) 1 else 3
        revealExpanding.value = toExpanded
        val from = revealState.value ?: 0f
        val to = if (toExpanded) 1f else 0f
        ValueAnimator.ofFloat(from, to).apply {
            duration = if (toExpanded) HyperOsShadeAnim.EXPAND_MS else HyperOsShadeAnim.COLLAPSE_MS
            interpolator = if (toExpanded) LinearInterpolator()
                else HyperOsShadeAnim.COLLAPSE_INTERPOLATOR
            addUpdateListener { a ->
                revealState.value = a.animatedValue as Float
                applyHyperosReveal(cur)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    revealAnimator = null
                    revealPhase = if (toExpanded) 2 else 0
                    applyHyperosReveal(cur)
                    updateShade(cur, npc)
                }
                override fun onAnimationCancel(animation: Animator) { revealAnimator = null }
            })
            revealAnimator = this
            start()
        }
    }

    private fun applyHyperosReveal(cur: ShadeOverlay) {
        val r = revealState.value ?: 0f
        // 缩放已下沉到图标/磁贴层，容器自身不再整体缩放；只快速淡入背景并复位变换属性。
        if (cur.root.scaleX != 1f) cur.root.scaleX = 1f
        if (cur.root.scaleY != 1f) cur.root.scaleY = 1f
        val cx = cur.root.width / 2f
        val cy = cur.root.height / 2f
        if (cur.root.pivotX != cx || cur.root.pivotY != cy) {
            cur.root.pivotX = cx
            cur.root.pivotY = cy
        }
        // 收起态 r=0 隐藏 host；r 略大于 0 即快速淡入背景，避免背景突现
        val hostAlpha = (r * 4f).coerceIn(0f, 1f)
        if (cur.root.alpha != hostAlpha) cur.root.alpha = hostAlpha
        if (cur.root.translationY != 0f) cur.root.translationY = 0f
    }

    private fun readExpandedHeight(npc: Any): Float? {
        fExpandedHeight?.let { return runCatching { it.getFloat(npc) }.getOrNull() }
        return runCatching { (mGetExpandedHeight?.invoke(npc) as? Number)?.toFloat() }.getOrNull()
    }

    private fun readMaxPanelHeight(npc: Any): Float? =
        runCatching { (mGetMaxPanelHeight?.invoke(npc) as? Number)?.toFloat() }.getOrNull()

    /**
     * 贴底上滑拖拽：只驱动整个 shade 高度，让 `setExpandedHeightInternal → onHeightUpdated`
     * 自动回写 QS 分数；仅当 ROM 未跟随时才补写 `NPC#setQsExpansion(F)`。
     * 这样每帧由 3 次反射调用降到 1 次，并避免重复触发原生 QSPanel 全量展开更新。
     */
    private fun onCollapseDrag(module: YukiModule, dy: Float) {
        val npc = lastNpcRef?.get() ?: return
        val setH = mSetExpandedHeight ?: return
        fallbackAnimator?.cancel()
        val curQsH = runCatching { fQsExpansionHeight?.getFloat(npc) }.getOrNull() ?: return
        val minH = runCatching { fQsMinHeight?.getInt(npc) ?: 0 }.getOrDefault(0)
        val maxH = runCatching { fQsMaxHeight?.getInt(npc) ?: Int.MAX_VALUE }.getOrDefault(Int.MAX_VALUE)
        val newQsH = (curQsH + dy).coerceIn(minH.toFloat(), maxH.toFloat())
        val wantP = if (maxH > minH) ((newQsH - minH) / (maxH - minH)).coerceIn(0f, 1f) else 1f
        val overlay = overlays.values.firstOrNull()
        overlay?.collapsing = true

        val curExpandedH = readExpandedHeight(npc)
        if (curExpandedH != null) {
            val newExpandedH = (curExpandedH + dy).coerceAtLeast(0f)
            runCatching { setH.invoke(npc, newExpandedH) }
                .onFailure { HookLog.w(module, TAG, "event=qs_style result=collapse_height_fail err=$it") }
        }
        // 仅在原生 onHeightUpdated 未把 QS 进度带下来时补一次，避免双链路每帧重算
        if (kotlin.math.abs(qsFraction(npc) - wantP) > 0.02f) {
            runCatching { mSetQsExpansion?.invoke(npc, newQsH) }
                .onFailure { HookLog.w(module, TAG, "event=qs_style result=collapse_drag_fail err=$it") }
        }
        overlay?.let { updateShade(it, npc) }
    }

    /**
     * 抬手：驱动**整个 shade 高度**收起或回弹，不能走 flingSettings（后者只动画
     * mQsExpansionHeight，不改 mExpandedHeight，会导致系统侧停在展开态而自绘 panel 淡出）。
     * `PanelViewController#flingToHeight(FZFFZ)` 才会 createHeightAnimator；若反射调用失败，
     * 用 ValueAnimator 兜底，确保任何情况下都不会停在中间进度。
     */
    private fun onCollapseEnd(module: YukiModule, velocity: Float) {
        val npc = lastNpcRef?.get() ?: return
        val overlay = overlays.values.firstOrNull()
        val animType = shadeAnimType
        val vel = velocity.coerceIn(-6000f, -1f)
        val p = qsFraction(npc)
        val shouldCollapse = p <= 0.7f || vel <= -1000f
        val targetH = if (shouldCollapse) 0f else readMaxPanelHeight(npc)
        if (targetH == null) {
            HookLog.w(module, TAG, "event=qs_style result=collapse_max_height_missing")
            return
        }
        // 保持 collapsing 直到动画抵达端点，期间不把触摸交还 ROM，避免抢手势
        overlay?.collapsing = true
        // ★ 多种下拉 / 收起动画统一分发点（按 type 标记）：
        //   HYPEROS 的视觉动画由 updateShade 的触发式 reveal 状态机负责，高度收起仍走
        //   ROM 原生 flingToHeight；其余未实现的 type 回退默认并打日志。
        val effectiveType = if (animType == NevisConfig.ShadeAnimTypes.DEFAULT ||
            animType == NevisConfig.ShadeAnimTypes.HYPEROS
        ) {
            NevisConfig.ShadeAnimTypes.DEFAULT
        } else {
            HookLog.d(module, TAG, "event=qs_style result=shade_anim_fallback type=$animType to=default")
            NevisConfig.ShadeAnimTypes.DEFAULT
        }
        val flingToHeight = mFlingToHeight
        val err = when (effectiveType) {
            NevisConfig.ShadeAnimTypes.DEFAULT -> if (flingToHeight != null) {
                runCatching {
                    // p2=false → 收起到 p3(0)；p2=true → 回弹到 p3(maxPanelHeight)
                    flingToHeight.invoke(npc, vel, !shouldCollapse, targetH, vel, false)
                }.exceptionOrNull()
            } else IllegalStateException("fling_to_height_null")
            // TODO(ShadeAnimTypes.SPRING / EASE_OUT / CUSTOM)：按 type 接入各自动画
            else -> IllegalStateException("unimplemented_shade_anim_type=$effectiveType")
        }

        if (err != null) {
            HookLog.w(module, TAG, "event=qs_style result=collapse_fling_fail anim=$animType err=$err")
            startFallbackFling(npc, targetH, vel)
        } else {
            HookLog.d(
                module, TAG,
                "event=qs_style result=collapse_end anim=$animType p=$p vel=$vel collapse=$shouldCollapse targetH=$targetH",
            )
        }
        overlay?.let { o ->
            updateShade(o, npc)
            // 极端情况下动画被打断时兜底解除跟手态
            o.root.postDelayed({
                o.collapsing = false
                updateShade(o, npc)
            }, 700L)
        }
    }

    private fun startFallbackFling(npc: Any, targetH: Float, vel: Float) {
        fallbackAnimator?.cancel()
        val startH = readExpandedHeight(npc) ?: return
        val dur = ((kotlin.math.abs(startH - targetH) /
            kotlin.math.max(kotlin.math.abs(vel), 500f)) * 1000f).toLong().coerceIn(180L, 420L)
        ValueAnimator.ofFloat(startH, targetH).apply {
            duration = dur
            interpolator = DecelerateInterpolator(1.3f)
            addUpdateListener { a ->
                val h = a.animatedValue as Float
                runCatching { mSetExpandedHeight?.invoke(npc, h) }
                overlays.values.firstOrNull()?.let { updateShade(it, npc) }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { fallbackAnimator = null }
                override fun onAnimationCancel(animation: Animator) { fallbackAnimator = null }
            })
            fallbackAnimator = this
            start()
        }
    }

    private fun attachShade(module: YukiModule, shadeRoot: ViewGroup, npc: Any) {
        var host: QsStyleHost? = null
        var composeView: ComposeView? = null
        var statusBarView: ComposeView? = null
        var statusBarOwners: HostOwners? = null
        var statusBarRecomposer: Recomposer? = null
        var statusBarRecomposerJob: Job? = null
        var recomposer: Recomposer? = null
        var recomposerJob: Job? = null
        var owners: HostOwners? = null
        var nativeQsRef: List<NativeState> = emptyList()
        var attached = false
        try {
            ensureHostState(module, shadeRoot.context)
            val qsFrame = runCatching { fQsFrame?.get(npc) }.getOrNull() as? View
            val colors = colorsState.value ?: systemColors(module, shadeRoot.context)
            val errHandler = CoroutineExceptionHandler { _, t ->
                HookLog.w(module, TAG, "event=qs_style result=recomposer_fail err=$t")
                shadeRoot.post {
                    val cur = overlays[shadeRoot]
                    if (cur != null) detachShade(module, shadeRoot, cur)
                }
            }
            val hostOwners = HostOwners().also { owners = it }
            val rc = Recomposer(Dispatchers.Main.immediate).also { recomposer = it }
            // 状态栏用独立 Recomposer，与主面板隔离：任一 Composition 异常不会互相传染
            val barRc = Recomposer(Dispatchers.Main.immediate).also { statusBarRecomposer = it }
            val barJob = CoroutineScope(AndroidUiDispatcher.Main + SupervisorJob() + errHandler).launch {
                barRc.runRecomposeAndApplyChanges()
            }.also { statusBarRecomposerJob = it }
            val h = QsStyleHost(shadeRoot.context, false).apply {
                setTag("nevis_qs_style_root")
                setBackgroundColor(colors.container?.toArgb() ?: AColor.TRANSPARENT)
                // 硬件层：alpha/translationY 逐帧动画只改 RenderNode 属性，不重绘 Compose 子树
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                alpha = 0f
                isClickable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }.also { host = it }
            val sv = QsStyleScrollView(
                shadeRoot.context,
                onCollapseDrag = { onCollapseDrag(module, it) },
                onCollapseEnd = { onCollapseEnd(module, it) },
            ).apply {
                isFillViewport = true
                isEnabled = false
            }
            val cv = ComposeView(shadeRoot.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setBackgroundColor(AColor.TRANSPARENT)
                setParentCompositionContext(rc)
                clipChildren = false
                clipToPadding = false
            }.also { composeView = it }
            sv.addView(cv)
            val clipBox = TopClipContainer(shadeRoot.context).apply {
                addView(sv, matchParentParams(this))
            }
            // 状态栏图标挂在滚动容器之上的独立顶部行（不重叠、不随滚动）；
            // 右边缘留 12.dp 与最右侧小磁贴对齐，顶部留 10.dp 与 panel 内边距一致。
            val overlayRes = ensureOverlayResources(module, shadeRoot.context)
            val barCv = ComposeView(shadeRoot.context).apply {
                setBackgroundColor(AColor.TRANSPARENT)
                setParentCompositionContext(barRc)
                isClickable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                // 状态栏显示层级必须高于滚动容器及其逐磁贴动画
                elevation = 100f
            }.also { statusBarView = it }
            h.addView(
                barCv,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            h.addView(
                clipBox,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )
            // barCv 先于 sv 添加，固定在垂直 LinearLayout 顶部、滚动容器之外。
            // Z 序由上面的 elevation=100f 保证；禁止调用 bringToFront()——
            // LinearLayout 会将其重排到子项末尾（垂直布局即底部），状态栏会掉到下面。

            val ownerErr = attachViewTreeOwners(cv, hostOwners)
            if (ownerErr != null) throw IllegalStateException(ownerErr)
            HookLog.w(module, TAG, "event=qs_style ${ensureSavedStateRestored(cv, hostOwners)}")
            val barOwners = HostOwners().also { statusBarOwners = it }
            val barOwnerErr = attachViewTreeOwners(barCv, barOwners)
            if (barOwnerErr != null) throw IllegalStateException(barOwnerErr)
            ensureSavedStateRestored(barCv, barOwners)
            barCv.setContent {
                QSStyleStatusBar(
                    statusIcons = statusIconsState,
                    overlayRes = overlayRes,
                    tint = colorsState.value?.iconTint ?: colors.iconTint,
                    align = statusBarAlignState.value,
                    offsetPercent = statusBarOffsetState.value,
                    scale = statusBarScaleState.value,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            val strings = stringsState.value ?: systemStrings(shadeRoot.context)
            cv.setContent {
                QSStylePanel(
                    layout = layoutState.value,
                    onLayoutChange = {},
                    strings = strings,
                    editing = false,
                    expansionState = expansionState,
                    colors = colorsState.value ?: colors,
                    tiles = tileStates.value.ifEmpty { null },
                    tileStyle = tileStyleState.value,
                    brightnessState = brightnessState,
                    onBrightnessChange = { setSystemBrightness(module, shadeRoot.context, it) },
                    volumeState = volumeState,
                    onVolumeChange = { setSystemVolume(module, shadeRoot.context, it) },
                    mediaState = mediaState,
                    onMediaAction = { onMediaAction(module, it) },
                    onTileClick = { invokeTile(module, it, "click") },
                    onTileLongClick = { openTileDetail(module, it) },
                    onSliderZones = { sv.setSliderZones(it) },
                    onTileBounds = { spec, rect -> tileBounds[spec] = rect },
                    statusIcons = statusIconsState,
                    overlayResources = ensureOverlayResources(module, shadeRoot.context),
                    revealState = revealState,
                    revealExpanding = revealExpanding,
                )
            }

            // ★ AndroidUiDispatcher.Main 自带 Choreographer MonotonicFrameClock；
            //   用 Dispatchers.Main.immediate 会每帧抛 "A MonotonicFrameClock is not available"，
            //   导致 attach → recomposer_fail → detach 无限循环（实测 2773 次）。
            val job = CoroutineScope(AndroidUiDispatcher.Main + SupervisorJob() + errHandler).launch {
                rc.runRecomposeAndApplyChanges()
            }.also { recomposerJob = it }

            // 隐藏 mQsFrame 根节点（含 QSPanel 原生亮度条）与通知容器里的 MediaHeaderView，
            // 不触碰通知列表本身；由自绘亮度条 + 自绘媒体卡片接替。
            val targetQs = qsFrame ?: error("qs_frame_null")
            val nativeQs = mutableListOf(
                NativeState(
                    targetQs, targetQs.visibility, targetQs.isClickable,
                    targetQs.isFocusable, targetQs.isEnabled,
                )
            )
            findMediaHeaderView(npc)?.let { mv ->
                nativeQs += NativeState(mv, mv.visibility, mv.isClickable, mv.isFocusable, mv.isEnabled)
            }
            nativeQsRef = nativeQs
            val overlay = ShadeOverlay(
                h, sv, cv, rc, job, hostOwners,
                statusBarView, statusBarOwners, statusBarRecomposer, statusBarRecomposerJob,
                nativeQs,
            )
            enforceNativeQsHidden(nativeQs)
            // 热重载重建单例后旧面板可能仍挂在 shadeRoot 上：先剥离带同 tag 的残留，
            // 保证任意时刻 shadeRoot 下只有一个 nevis_qs_style_root，避免叠加卡顿。
            for (i in shadeRoot.childCount - 1 downTo 0) {
                val child = shadeRoot.getChildAt(i) ?: continue
                if (child !== h && child.getTag() as? String == "nevis_qs_style_root") {
                    shadeRoot.removeView(child)
                }
            }
            overlays[shadeRoot]?.let { stale -> detachShade(module, shadeRoot, stale) }
            shadeRoot.addView(h, shadeRoot.childCount, matchParentParams(shadeRoot))

            overlays[shadeRoot] = overlay
            updateShade(overlay, npc)
            HookLog.w(
                module, TAG,
                "event=qs_style result=attach root=${shadeRoot.javaClass.simpleName} " +
                    "qsFrame=${qsFrameName(npc)} hidden=${nativeQs.size} " +
                    "p=${qsFraction(npc)} tree=[${dumpShadeChildren(shadeRoot)}]",
            )
            attached = true
        } catch (t: Throwable) {
            val trace = runCatching {
                android.util.Log.getStackTraceString(t).replace('\n', '|').take(1200)
            }.getOrDefault("")
            HookLog.w(module, TAG, "event=qs_style result=attach_fail err=$t trace=$trace")
        } finally {
            if (!attached) {
                runCatching { host?.let { shadeRoot.removeView(it) } }
                runCatching { composeView?.disposeComposition() }
                runCatching { statusBarView?.disposeComposition() }
                runCatching { recomposerJob?.cancel() }
                runCatching { recomposer?.cancel() }
                runCatching { statusBarRecomposerJob?.cancel() }
                runCatching { statusBarRecomposer?.cancel() }
                runCatching { owners?.destroy() }
                runCatching { statusBarOwners?.destroy() }
                runCatching { restoreNativeQs(nativeQsRef) }
            }
        }
    }

    private fun qsFrameName(npc: Any): String =
        (runCatching { fQsFrame?.get(npc) }.getOrNull() as? View)?.javaClass?.simpleName ?: "null"

    private fun detachShade(module: YukiModule, shadeRoot: ViewGroup, cur: ShadeOverlay) {
        runCatching {
            shadeRoot.removeView(cur.root)
            runCatching { (cur.scroller as? QsStyleScrollView)?.cancelOverscroll() }
            runCatching { cur.composeView.disposeComposition() }
            runCatching { cur.statusBarView?.disposeComposition() }
            cur.recomposerJob.cancel()
            cur.recomposer.cancel()
            runCatching { cur.statusBarRecomposerJob?.cancel() }
            runCatching { cur.statusBarRecomposer?.cancel() }
            cur.owners.destroy()
            cur.statusBarOwners?.destroy()
            restoreNativeQs(cur.nativeQs)
            overlays.remove(shadeRoot)
            HookLog.i(module, TAG, "event=qs_style result=detach")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style result=detach_fail err=$it")
        }
    }

    /** 从跨热重载持久化的 QSPanel#getHost().getTiles() 恢复真实 QSTile 数据源。 */
    private fun restoreSystemTiles(module: YukiModule) {
        val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
        if (panel != null) {
            lastQsPanelRef = WeakReference(panel)
            persistQsPanel(panel)
        }
        val host = panel?.let { p ->
            runCatching { findMethod(p.javaClass, "getHost")?.invoke(p) }.getOrNull()
        }
        val tiles = host?.let { h ->
            runCatching { findMethod(h.javaClass, "getTiles")?.invoke(h) as? Collection<*> }.getOrNull()
        }
        val ctx = (panel as? View)?.context ?: hostContext()
        if (tiles != null && ctx != null) {
            tileContext = ctx
            syncSystemTiles(module, tiles, ctx)
        } else if (panel != null && ctx != null) {
            tileContext = ctx
            refreshTileStates(module)
        }
    }

    /** 获取 QSTileHost：优先已存活 QSPanel，其次 ROM Dependency 单例，覆盖热重载/面板未挂载场景。 */
    private fun findQSTileHost(): Any? {
        val panels = listOfNotNull(lastQsPanelRef?.get(), persistedQsPanel())
        for (p in panels) {
            runCatching { findMethod(p.javaClass, "getHost")?.invoke(p) }.getOrNull()?.let { return it }
        }
        return runCatching {
            val dep = Class.forName("com.android.systemui.Dependency")
            val hostCls = Class.forName("com.android.systemui.qs.QSTileHost")
            findMethod(dep, "get", Class::class.java)?.invoke(null, hostCls)
        }.getOrNull()
    }

    /**
     * 完全复刻 ROM 原生 `TileQueryHelper` 的动态候选链路，不依赖 App 传入的静态目录：
     * 1) SystemUI 资源 `R.string.quick_settings_tiles_stock`（ROM 内置全部 spec）
     *    + `Settings.Secure["sysui_qs_tiles"]`（当前已加入 spec）合并去重；
     * 2) 逐个 `QSTileHost#createTile(spec)` + `isAvailable()` 过滤，仅保留真实可用项；
     * 3) `PackageManager.queryIntentServicesAsUser(QS_TILE)` 枚举第三方 TileService
     *    的 `custom(...)` 入口，取其图标与标签。
     * 只创建独立 QSTile 实例，绝不调用 addTile / 改系统 sysui_qs_tiles。
     */
    private fun probeAllTiles(module: YukiModule) {
        val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
        val ctx = (panel as? View)?.context ?: hostContext() ?: return
        tileContext = ctx
        val host = findQSTileHost()
        val createTile = host?.let { findMethod(it.javaClass, "createTile", String::class.java) }
        if (host == null || createTile == null) {
            HookLog.w(module, TAG, "event=qs_style result=probe_host_missing")
            // 没有 host 时仍把 PackageManager 可识别的第三方入口推给编辑页
            pushTilesToApp(module, ctx)
            return
        }

        // ① ROM 内置 stock 列表：从 SystemUI 宿主资源动态读取，不硬编码任何 spec。
        val stockRaw = runCatching {
            val id = ctx.resources.getIdentifier(
                "quick_settings_tiles_stock", "string", "com.android.systemui"
            ).let {
                if (it != 0) it else ctx.resources.getIdentifier(
                    "quick_settings_tiles_stock", "string", ctx.packageName
                )
            }
            if (id != 0) ctx.getString(id)
            else runCatching {
                val sysuiRes = ctx.createPackageContext("com.android.systemui", 0).resources
                val sysuiId = sysuiRes.getIdentifier(
                    "quick_settings_tiles_stock", "string", "com.android.systemui"
                )
                if (sysuiId != 0) sysuiRes.getString(sysuiId) else ""
            }.getOrDefault("")
        }.getOrDefault("")
        // ② 当前用户已加入的 spec（含第三方 custom(...)）
        val currentRaw = runCatching {
            Settings.Secure.getString(ctx.contentResolver, "sysui_qs_tiles")
        }.getOrDefault("") ?: ""
        val candidates = LinkedHashSet<String>()
        currentRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.let { candidates.addAll(it) }
        stockRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.let { candidates.addAll(it) }

        // ③ 内置 spec 逐个 createTile + isAvailable 探测（与 TileQueryHelper 一致）
        for (spec in candidates) {
            if (spec.startsWith("custom(") || systemTiles.containsKey(spec) || probedTiles.containsKey(spec)) continue
            val tile = runCatching { createTile.invoke(host, spec) }.getOrNull() ?: continue
                val available = runCatching {
                cachedFindMethod(tile.javaClass, "isAvailable")?.invoke(tile) as? Boolean
            }.getOrNull() ?: true
            if (!available) {
                runCatching { cachedFindMethod(tile.javaClass, "destroy")?.invoke(tile) }
                continue
            }
            // 与 TileQueryHelper 同源：短暂 listening + refreshState 拉取真实图标/标签，再取消
            runCatching {
                val setListening = cachedFindMethod(tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE)
                setListening?.invoke(tile, probeListeningKey, true)
                cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile)
                setListening?.invoke(tile, probeListeningKey, false)
                cachedFindMethod(tile.javaClass, "setTileSpec", String::class.java)?.invoke(tile, spec)
            }
            probedTiles[spec] = tile
        }

        // ④ 第三方 TileService：与 TileQueryHelper#addPackageTiles 同源
        val pm = ctx.packageManager
        val query = Intent("android.service.quicksettings.action.QS_TILE")
        // ActivityManager.getCurrentUser() 为隐藏 API，反射调用（与 ROM 同源）
        val userId = runCatching {
            findMethod(android.app.ActivityManager::class.java, "getCurrentUser")?.invoke(null) as? Int
        }.getOrNull() ?: 0
        // queryIntentServicesAsUser 为隐藏 API，反射调用并回退公开 queryIntentServices
        val resolveInfos: List<android.content.pm.ResolveInfo> = runCatching {
            val m = findMethod(
                pm.javaClass, "queryIntentServicesAsUser",
                Intent::class.java, Integer.TYPE, Integer.TYPE,
            )
            @Suppress("UNCHECKED_CAST")
            (m?.invoke(pm, query, 0, userId) as? List<android.content.pm.ResolveInfo>)
                ?: pm.queryIntentServices(query, 0)
        }.getOrDefault(emptyList())
        for (ri in resolveInfos) {
            val si = ri.serviceInfo ?: continue
            if ("android.permission.BIND_QUICK_SETTINGS_TILE" != si.permission) continue
            val cn = android.content.ComponentName(si.packageName, si.name)
            // 与 CustomTile.toSpec 同源：custom(pkg/.Cls)
            val spec = "custom(${cn.flattenToShortString()})"
            // 保持原色：由 TileIcon / 编辑页统一按莫奈前景色染色，避免双重 tint 把图标洗成纯白块
            val icon = runCatching { si.loadIcon(pm) }.getOrNull()
            val label = runCatching { si.loadLabel(pm)?.toString() }.getOrNull()
            if (icon != null) probedIconOverrides[spec] = icon
            if (!label.isNullOrEmpty()) probedLabelOverrides[spec] = label
            if (systemTiles.containsKey(spec) || probedTiles.containsKey(spec)) continue
            val tile = runCatching { createTile.invoke(host, spec) }.getOrNull() ?: continue
            // 与 ③ 内置 spec 同源：短暂绑定 TileService + refreshState，拉起真实
            // state.label / state.iconSupplier 后解绑，不常驻占用第三方服务连接。
            runCatching {
                val setListening = cachedFindMethod(
                    tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                )
                setListening?.invoke(tile, probeListeningKey, true)
                cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile)
                setListening?.invoke(tile, probeListeningKey, false)
                cachedFindMethod(tile.javaClass, "setTileSpec", String::class.java)?.invoke(tile, spec)
            }
            probedTiles[spec] = tile
        }

        // probedTiles 只作为编辑页候选与图标/标签来源，绝不并入 systemTiles：
        // systemTiles 代表面板真实显示的磁贴；合并会让所有候选都堆到面板上，
        // 且 ROM 后续 setTiles 回调会重置 systemTiles，候选由 probedTiles 独立持久保存。
        refreshTileStates(module)
        pushTilesToApp(module, ctx)
        HookLog.i(
            module, TAG,
            "event=qs_style result=probe_done system=${systemTiles.size} probed=${probedTiles.size} overrides=${probedIconOverrides.size}",
        )
    }

    /** 供 App 编辑页进入时请求即时全量同步（候选由 SystemUI 动态枚举，无需 App 传目录）。 */
    fun onRequestTilesSync(module: YukiModule) {
        if (!installed) return
        val run = Runnable {
            if (systemTiles.isEmpty()) restoreSystemTiles(module)
            probeAllTiles(module)
            val ctx = tileContext ?: hostContext()
            if (ctx != null) pushTilesToApp(module, ctx)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run()
        else Handler(Looper.getMainLooper()).post(run)
    }

    /**
     * 配置同步回调：只更新 Compose State，让已挂载面板自行重组，不拆装 View 树。
     *
     * 原实现每次都 detach 全部 overlays 再 syncShade 重新 attach，热重载时多个
     * 接收器串行触发会反复创建/销毁 ComposeView 并残留多层面板，是卡顿与叠加的根因。
     * [kv] 来自本次配置广播，直接写入当前 ClassLoader 的 HookConfigCache，
     * 避免旧接收器写入旧实例缓存导致「编辑磁贴不生效」。
     */
    fun onConfigChanged(module: YukiModule, kv: Bundle? = null) {
        if (!installed) return
        val apply = Runnable {
            if (kv != null && !kv.isEmpty) HookConfigCache.apply(kv)
            val prevAnimType = shadeAnimType
            shadeAnimType = readShadeAnimType(module)
            if (shadeAnimType != prevAnimType) {
                resetHyperosReveal()
                lastSyncOverlay = null
            }
            layoutState.value = readString(
                module, NevisConfig.KEY_HYPEROS_QS_TILE_LAYOUT,
                NevisConfig.DEFAULT_HYPEROS_QS_TILE_LAYOUT,
            )
            tileStyleState.value = readString(
                module, NevisConfig.KEY_HYPEROS_QS_TILE_STYLE, NevisConfig.QS_TILE_STYLE_BLOCK,
            )
            statusBarAlignState.value = readString(
                module, NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT,
            )
            statusBarOffsetState.value = readInt(
                module, NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_OFFSET, 0,
            ).coerceIn(0, 100)
            statusBarScaleState.value = readFloat(
                module, NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_SCALE, 1f,
            ).coerceIn(0.5f, 2f)
            if (systemTiles.isEmpty()) restoreSystemTiles(module)
            if (tileContext == null) tileContext = hostContext()
            refreshTileStates(module)
            refreshStatusBarIcons()
            val ctx = tileContext ?: hostContext()
            lastColorDark = null
            lastColorCheckMs = 0L
            lastMediaKey = null
            if (ctx != null) colorsState.value = systemColors(module, ctx)
            // 仅关闭时撤出面板；开启时不主动 attach，由 syncShade 按当前进度唯一挂载
            if (!isActive(module)) {
                for (root in overlays.keys.toList()) {
                    val cur = overlays[root] ?: continue
                    detachShade(module, root, cur)
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) apply.run()
        else Handler(Looper.getMainLooper()).post(apply)
    }

    // ------------------------------------------------------------ 安装

    fun install(module: YukiModule, cl: ClassLoader) {
        if (installed) return
        installed = true
        lastModule = module

        val pvcCls = runCatching { cl.loadClass(CLS_PVC) }.getOrNull()
        val npcCls = runCatching { cl.loadClass(CLS_PANEL_CTRL) }.getOrNull()
        val hostCls = npcCls ?: pvcCls
        if (hostCls != null) {
            // QS 专属进度（分离式 shade 下通知下拉时为 0，只有控制中心展开才 > 0）
            mQsFrac = findMethod(hostCls, "getQsExpansionFraction")
            fQsFrame = findFieldDeep(hostCls, "mQsFrame")
            fStackScroller = findFieldDeep(hostCls, "mNotificationStackScroller")
                ?: findFieldDeep(hostCls, "mStackScroller")
            fBarState = findFieldDeep(hostCls, "mBarState")
            fKeyguard = findFieldDeep(hostCls, "mKeyguardShowing")
            // 上滑退出链路（smali 实证：NPC#setQsExpansion(F) 写 mQsExpansionHeight，
            // 原生 handleQsTouch MOVE 就用它驱动 QS 跟手进度；抬手 flingSettings / collapse）
            val qsCls = npcCls ?: hostCls
            mGetExpandedHeight = findMethod(hostCls, "getExpandedHeight")
            mSetExpandedHeight = findMethod(hostCls, "setExpandedHeight", java.lang.Float.TYPE)
            mGetMaxPanelHeight = findMethod(hostCls, "getMaxPanelHeight")
            mSetQsExpansion = findMethod(qsCls, "setQsExpansion", java.lang.Float.TYPE)
            fExpandedHeight = findFieldDeep(hostCls, "mExpandedHeight")
            fQsExpansionHeight = findFieldDeep(qsCls, "mQsExpansionHeight")
            fQsMinHeight = findFieldDeep(qsCls, "mQsMinExpansionHeight")
            fQsMaxHeight = findFieldDeep(qsCls, "mQsMaxExpansionHeight")
            mFlingSettings = findMethod(
                qsCls, "flingSettings",
                java.lang.Float.TYPE, java.lang.Integer.TYPE, java.lang.Runnable::class.java,
                java.lang.Boolean.TYPE,
            )
            mCollapsePanel = findMethod(qsCls, "collapse", java.lang.Boolean.TYPE, java.lang.Float.TYPE)
            mFlingToHeight = findMethod(
                hostCls, "flingToHeight",
                java.lang.Float.TYPE, java.lang.Boolean.TYPE, java.lang.Float.TYPE,
                java.lang.Float.TYPE, java.lang.Boolean.TYPE,
            )
            HookLog.w(
                module, TAG,
                "event=qs_style_install result=collapse_refs " +
                    "getH=${mGetExpandedHeight != null} setH=${mSetExpandedHeight != null} " +
                    "setQs=${mSetQsExpansion != null} h=${fQsExpansionHeight != null} " +
                    "min=${fQsMinHeight != null} max=${fQsMaxHeight != null} " +
                    "expH=${fExpandedHeight != null} maxPanelH=${mGetMaxPanelHeight != null} " +
                    "flingToHeight=${mFlingToHeight != null} " +
                    "flingSettings=${mFlingSettings != null} collapse=${mCollapsePanel != null}",
            )
        }

        // 1) PanelViewController#setExpandedHeightInternal(float)：
        //    逐帧唯一漏斗（拖拽 + fling 收起 + 展开全部经过），负责挂载 + 动画 + 交互门控。
        val setH = findMethod(pvcCls ?: hostCls ?: return, "setExpandedHeightInternal", java.lang.Float.TYPE)
        if (setH != null) {
            module.hook(setH)
                .setId("qs_style_shade_host")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    scheduleSyncShade(module, chain.thisObject)
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_PVC#setExpandedHeightInternal")
        } else {
            HookLog.w(module, TAG, "event=qs_style_install result=fail reason=setExpandedHeightInternal_not_found")
        }

        // 2) QSFragment#setQsExpansion(float,float)：分离式控制中心单独唤出 QS 的进度补充。
        runCatching {
            val cls = cl.loadClass(CLS_QS_FRAGMENT)
            val m = findMethod(cls, "setQsExpansion", java.lang.Float.TYPE, java.lang.Float.TYPE)
                ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_qs_fraction")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    runCatching {
                        val a0 = chain.args.firstOrNull()
                        if (a0 is Number) expansionFallback = a0.toFloat().coerceIn(0f, 1f)
                    }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_QS_FRAGMENT#setQsExpansion")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=fraction_fail err=$it")
        }

        // 3) QSPanel#setTiles：宽松匹配（ROM 参数签名可能非 List），同步系统磁贴数据源。
        //    只读系统、绝不写回系统排序；模块内布局配置只决定显示哪些 spec 与顺序。
        runCatching {
            val cls = cl.loadClass(CLS_QS_PANEL)
            var c: Class<*>? = cls
            var m: Method? = null
            while (c != null && c != Any::class.java && m == null) {
                m = c.declaredMethods.firstOrNull { it.name == "setTiles" }
                    ?.apply { isAccessible = true }
                c = c.superclass
            }
            if (m == null) error("method_not_found")
            module.hook(m)
                .setId("qs_style_tiles_sync")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    runCatching {
                        // smali 实证 QSPanel#setTiles(Collection)，不是 List
                        val arg = chain.args.firstOrNull() as? Collection<*>
                        val v = chain.thisObject as? View
                        if (v != null) {
                            lastQsPanelRef = WeakReference(v)
                            persistQsPanel(v)
                        }
                        if (arg != null && v != null) syncSystemTiles(module, arg, v.context)
                    }.onFailure { HookLog.w(module, TAG, "event=qs_style result=tiles_sync_fail err=$it") }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_QS_PANEL#setTiles")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=tiles_sync_fail err=$it")
        }

        // 4) QSTileHost#getTiles()：ROM 的 QSPanel#setTiles 签名不固定，
        //    直接读 QSTileHost 返回的 QSTile 列表作为权威数据源兜底。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.qs.QSTileHost")
            val m = findMethod(cls, "getTiles") ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_host_tiles")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    runCatching {
                        // smali 实证 QSTileHost#getTiles() 返回 mTiles.values()（Collection，非 List）
                        val list = ret as? Collection<*>
                        val ctx = hostContext()
                        if (list != null && ctx != null) syncSystemTiles(module, list, ctx)
                    }.onFailure { HookLog.w(module, TAG, "event=qs_style result=host_tiles_fail err=$it") }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=QSTileHost#getTiles")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=host_tiles_fail err=$it")
        }

        // 5) NPC#setQsExpansion(float)：分离式控制中心 QS 进度的真实逐帧入口，
        //    覆盖原生跟手拖拽、flingSettings 动画以及我们模拟的贴底上滑收起。
        mSetQsExpansion?.let { m ->
            runCatching {
                module.hook(m)
                    .setId("qs_style_qs_expansion")
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        val ret = chain.proceed()
                        scheduleSyncShade(module, chain.thisObject)
                        ret
                    }
                HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_PANEL_CTRL#setQsExpansion")
            }.onFailure {
                HookLog.w(module, TAG, "event=qs_style_install result=qs_expansion_hook_fail err=$it")
            }
        }

        // 6) NPC#updateQsExpansion：smali 实证每帧会把 mQsFrame 设回 VISIBLE(0)，
        //    随后我们的 syncShade 再压回 INVISIBLE——一帧内可见性来回翻转会令整棵
        //    原生 QS 树（含数百子 View）反复 invalidate/measure，是下拉卡顿主因之一。
        //    在 ROM 方法返回的第一时间压回，避免可见性暴露到布局/绘制阶段。
        runCatching {
            val m = findMethod(cl.loadClass(CLS_PANEL_CTRL), "updateQsExpansion")
                ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_hide_native_qs")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    runCatching {
                        val npc = chain.thisObject
                        if (overlays.isNotEmpty() && !isKeyguard(npc)) {
                            val qf = runCatching { fQsFrame?.get(npc) }.getOrNull() as? View
                            if (qf != null && qf.visibility != View.INVISIBLE) {
                                qf.visibility = View.INVISIBLE
                                qf.isClickable = false
                            }
                        }
                    }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_PANEL_CTRL#updateQsExpansion")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=hide_native_qs_fail err=$it")
        }

        // 7) QsViewBlur#apply：updateQsExpansion 每帧读取 Settings 并给 mQsFrame 施加
        //    背景模糊（RenderEffect）。原生 QS 已整棵隐藏，该计算纯属浪费，直接跳过。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.qs.QsViewBlur")
            val m = findMethod(cls, "apply", View::class.java, Integer.TYPE, java.lang.Float.TYPE)
                ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_skip_qs_blur")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val npc = lastNpcRef?.get()
                    if (overlays.isNotEmpty() && npc != null && !isKeyguard(npc)) null
                    else chain.proceed()
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=QsViewBlur#apply")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=skip_qs_blur_fail err=$it")
        }

        // 8) 系统状态栏图标同步：捕获右侧 StatusIconContainer，图标增删/状态变化时刷新快照，
        //    供自绘 QS 状态栏按系统真实内容渲染（图标由用户 overlay 提供）。
        installStatusBarHooks(module, cl)

        // 9) 热重载后从仍存活的 QSPanel/QSTileHost 恢复 systemTiles，并监听 App 编辑页的同步请求。
        //    不恢复会导致图标全丢、点击无效、编辑磁贴不生效，必须重启作用域。
        restoreSystemTiles(module)
        registerTilesRequestReceiver(module)
    }

    private const val PROP_TILES_RECEIVER = "nevis.qs_style.tiles_req_receiver"

    private fun registerTilesRequestReceiver(module: YukiModule) {
        val props = System.getProperties()
        val ctx = hostContext()?.applicationContext ?: return
        runCatching {
            (props.get(PROP_TILES_RECEIVER) as? android.content.BroadcastReceiver)?.let { old ->
                runCatching { ctx.unregisterReceiver(old) }
                props.remove(PROP_TILES_RECEIVER)
            }
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    onRequestTilesSync(module)
                }
            }
            ctx.registerReceiver(receiver, IntentFilter(XposedRepo.ACTION_REQUEST_QS_TILES))
            props.put(PROP_TILES_RECEIVER, receiver)
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style result=tiles_req_register_fail err=$it")
        }
    }

    /** 运行时加载用户提供的 overlay_icons.apk 资源（Nevis assets → SystemUI files → AssetManager）。 */
    private fun ensureOverlayResources(
        module: YukiModule,
        context: Context,
    ): android.content.res.Resources? {
        overlayRes?.let { return it }
        return synchronized(this) {
            overlayRes ?: runCatching {
                val nevisCtx = context.createPackageContext(
                    "com.Nevkythera.OnyxUIEnhance.Nevis",
                    Context.CONTEXT_IGNORE_SECURITY,
                )
                val out = java.io.File(context.filesDir, "nevis_overlay_icons.apk")
                val size = nevisCtx.assets.open("overlay_icons.apk").use { it.available().toLong() }
                if (!out.exists() || out.length() != size) {
                    nevisCtx.assets.open("overlay_icons.apk").use { input ->
                        java.io.FileOutputStream(out).use { fo -> input.copyTo(fo) }
                    }
                }
                val am = android.content.res.AssetManager::class.java.newInstance()
                android.content.res.AssetManager::class.java
                    .getMethod("addAssetPath", String::class.java)
                    .invoke(am, out.absolutePath)
                android.content.res.Resources(
                    am,
                    context.resources.displayMetrics,
                    context.resources.configuration,
                ).also {
                    HookLog.w(module, TAG, "event=qs_style result=overlay_icons_loaded size=$size")
                }
            }.onFailure {
                HookLog.w(module, TAG, "event=qs_style result=overlay_icons_fail err=$it")
            }.getOrNull()?.also { overlayRes = it }
        }
    }

    private const val PROP_STATUS_ICON_CONTAINER = "nevis.qs_style.status_icon_container"

    /** 跨热重载持久化 StatusIconContainer 弱引用：热重载重建单例与 ClassLoader 后
     *  IconManager 构造函数不会重新执行，若只靠构造 hook 捕获，statusIconsState 会一直为空，
     *  自绘状态栏因 `raw.isEmpty()` 直接 return，表现为「吞掉状态栏显示」。 */
    private fun persistStatusIconContainer(g: ViewGroup) {
        statusIconContainerRef = WeakReference(g)
        runCatching { System.getProperties().put(PROP_STATUS_ICON_CONTAINER, WeakReference(g)) }
    }

    /** 捕获 StatusIconContainer 并订阅 IconManager 的图标变更回调。 */
    private fun installStatusBarHooks(module: YukiModule, cl: ClassLoader) {
        // 先尝试从跨热重载引用恢复已有图标快照，不等下一次系统图标变更
        refreshStatusBarIcons()
        val imCls = runCatching {
            cl.loadClass("com.android.systemui.statusbar.phone.StatusBarIconController\$IconManager")
        }.getOrNull() ?: return
        val cqCls = runCatching { cl.loadClass("com.android.systemui.statusbar.CommandQueue") }
            .getOrNull() ?: return
        runCatching {
            val ctor = imCls.getDeclaredConstructor(ViewGroup::class.java, cqCls)
            ctor.isAccessible = true
            module.hook(ctor)
                .setId("qs_style_status_container")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    val g = chain.args.firstOrNull() as? ViewGroup
                    if (g != null && g.javaClass.simpleName.contains("StatusIconContainer")) {
                        persistStatusIconContainer(g)
                        refreshStatusBarIcons()
                        HookLog.w(module, TAG, "event=qs_style result=status_container_captured")
                    }
                    ret
                }
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style result=status_container_fail err=$it")
        }

        val holderCls = runCatching {
            cl.loadClass("com.android.systemui.statusbar.phone.StatusBarIconHolder")
        }.getOrNull() ?: return
        val mobileCls = runCatching {
            cl.loadClass("com.android.systemui.statusbar.phone.StatusBarSignalPolicy\$MobileIconState")
        }.getOrNull()
        val wifiCls = runCatching {
            cl.loadClass("com.android.systemui.statusbar.phone.StatusBarSignalPolicy\$WifiIconState")
        }.getOrNull()
        val sbIconCls = runCatching { cl.loadClass("com.android.internal.statusbar.StatusBarIcon") }
            .getOrNull()
        val callbacks = listOfNotNull(
            "onIconAdded" to arrayOf<Class<*>>(
                Integer.TYPE, String::class.java, Boolean::class.javaPrimitiveType!!, holderCls,
            ),
            "onRemoveIcon" to arrayOf<Class<*>>(Integer.TYPE),
            "onSetIconHolder" to arrayOf<Class<*>>(Integer.TYPE, holderCls),
            sbIconCls?.let { c -> "onSetIcon" to arrayOf<Class<*>>(Integer.TYPE, c) },
            mobileCls?.let { c -> "onSetMobileIcon" to arrayOf<Class<*>>(Integer.TYPE, c) },
            wifiCls?.let { c -> "onSetSignalIcon" to arrayOf<Class<*>>(Integer.TYPE, c) },
        )
        for ((name, params) in callbacks) {
            runCatching {
                val m = findMethod(imCls, name, *params) ?: return@runCatching
                module.hook(m)
                    .setId("qs_style_status_icons_$name")
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept { chain ->
                        val ret = chain.proceed()
                        runCatching { refreshStatusBarIcons() }
                        ret
                    }
            }.onFailure {
                HookLog.w(module, TAG, "event=qs_style result=status_icon_hook_fail name=$name err=$it")
            }
        }
    }

    /** 读取系统 StatusIconContainer 当前可见子 View，生成自绘状态栏用的纯数据快照。 */
    private fun refreshStatusBarIcons() {
        // 热重载后单例字段为空时，从 System.getProperties() 恢复仍存活的容器引用
        val container = statusIconContainerRef?.get() ?: runCatching {
            (System.getProperties().get(PROP_STATUS_ICON_CONTAINER) as? WeakReference<*>)?.get()
        }.getOrNull() as? ViewGroup ?: return
        statusIconContainerRef = WeakReference(container)
        val displayable = runCatching {
            Class.forName("com.android.systemui.statusbar.StatusIconDisplayable")
        }.getOrNull()
        val items = ArrayList<QSStyleStatusIcon>()
        for (i in 0 until container.childCount) {
            val v = container.getChildAt(i) ?: continue
            val slot = runCatching {
                if (displayable?.isInstance(v) == true)
                    displayable.getMethod("getSlot").invoke(v) as? String else null
            }.getOrNull()
                ?: runCatching { v.getTag() as? String }.getOrNull()
                ?: runCatching { findFieldDeep(v.javaClass, "mSlot")?.get(v) as? String }.getOrNull()
                ?: continue
            val visible = runCatching {
                if (displayable?.isInstance(v) == true)
                    displayable.getMethod("isIconVisible").invoke(v) as? Boolean else null
            }.getOrNull() ?: (v.visibility == View.VISIBLE)
            if (!visible || v.visibility != View.VISIBLE) continue
            val cn = v.javaClass.simpleName
            val kind = when {
                cn.contains("Mobile") -> "mobile"
                cn.contains("Wifi") -> "wifi"
                cn.contains("Battery") || slot.contains("battery", true) -> "battery"
                else -> "icon"
            }
            val fallback = runCatching {
                val d = (v as? android.widget.ImageView)?.drawable
                d?.constantState?.newDrawable()?.mutate() ?: d?.mutate()
            }.getOrNull()
            items.add(
                QSStyleStatusIcon(
                    slot = slot,
                    kind = kind,
                    level = readStatusIconLevel(v, kind),
                    charging = kind == "battery" && readBatteryCharging(v),
                    networkType = if (kind == "mobile") readMobileNetworkType() else "",
                    fallback = fallback,
                )
            )
        }
        // 系统 StatusIconContainer 未暴露电池 slot 时，用 BatteryManager 补一个保证最右显示
        if (items.none { it.kind == "battery" }) {
            readBatteryFallback()?.let { items.add(it) }
        }
        statusIconsState.value = items
    }

    /** 读取系统当前移动网络类型；只在图标集合刷新时调用，不额外缓存以免错过 4G/5G 切换。 */
    private fun readMobileNetworkType(): String {
        val ctx = hostContext() ?: return ""
        val tm = runCatching {
            ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull() ?: return ""
        val t = runCatching { tm.dataNetworkType }.getOrNull()
            ?: TelephonyManager.NETWORK_TYPE_UNKNOWN
        return when (t) {
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_HSPAP -> "H+"
            TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_HSPA -> "H"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE -> "E"
            TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
            TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B,
            TelephonyManager.NETWORK_TYPE_1xRTT -> "3G"
            else -> ""
        }
    }

    /** 电池兜底：系统容器无电池 slot 时用 BatteryManager 读取电量与充电态。 */
    private fun readBatteryFallback(): QSStyleStatusIcon? {
        val ctx = hostContext() ?: return null
        val bm = runCatching {
            ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        }.getOrNull() ?: return null
        val level = runCatching {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrDefault(-1)
        if (level < 0) return null
        val charging = runCatching {
            val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }.getOrDefault(false)
        return QSStyleStatusIcon(slot = "battery", kind = "battery", level = level, charging = charging)
    }

    private fun readStatusIconLevel(v: View, kind: String): Int {
        if (kind == "mobile" || kind == "wifi") {
            val st = runCatching { findFieldDeep(v.javaClass, "mState")?.get(v) }.getOrNull()
            if (st != null) {
                runCatching { findFieldDeep(st.javaClass, "strengthId")?.getInt(st) }.getOrNull()
                    ?.let { return it.coerceIn(0, 4) }
                runCatching { findFieldDeep(st.javaClass, "iconId")?.getInt(st) }.getOrNull()
                    ?.let { return it.coerceIn(0, 4) }
            }
        }
        if (kind == "battery") {
            val ic = runCatching { findFieldDeep(v.javaClass, "mIcon")?.get(v) }.getOrNull()
            if (ic != null) {
                runCatching {
                    val style = findFieldDeep(ic.javaClass, "icon")?.get(ic)
                    if (style != null) findFieldDeep(style.javaClass, "level")?.getInt(style) else null
                }.getOrNull()?.let { return it.coerceIn(0, 100) }
            }
        }
        return (v as? android.widget.ImageView)?.drawable?.level ?: 0
    }

    private fun readBatteryCharging(v: View): Boolean {
        val d = (v as? android.widget.ImageView)?.drawable ?: return false
        val id = runCatching { findFieldDeep(d.javaClass, "mResId")?.getInt(d) ?: 0 }.getOrDefault(0)
        if (id != 0) {
            val name = runCatching { v.resources.getResourceEntryName(id) }.getOrDefault("")
            if (name.contains("charg", true)) return true
        }
        return false
    }

    private fun hostContext(): Context? =
        (lastNpcRef?.get()?.let { runCatching { fQsFrame?.get(it) }.getOrNull() as? View }?.context)
            ?: runCatching {
                val at = Class.forName("android.app.ActivityThread")
                    .getMethod("currentActivityThread").invoke(null)
                at.javaClass.getMethod("getApplication").invoke(at) as? Context
            }.getOrNull()
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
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
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.telephony.TelephonyManager
import android.provider.Settings
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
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
import android.widget.TextView
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleMediaDetailOverlay
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleMediaProgress
import com.Nevkythera.OnyxUIEnhance.Nevis.extractMediaPalette
import com.Nevkythera.OnyxUIEnhance.Nevis.mediaArtFingerprint
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color as CColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.foundation.gestures.detectTapGestures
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
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import com.Nevkythera.OnyxUIEnhance.Nevis.NevisQsShadeAnim
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleColors
import com.Nevkythera.OnyxUIEnhance.Nevis.QsEditTouchArbiter
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleMediaData
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStylePanel
import com.Nevkythera.OnyxUIEnhance.Nevis.QsTileStatusHint
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleStatusBar
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleStatusIcon
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleStrings
import com.Nevkythera.OnyxUIEnhance.Nevis.QSStyleTileData
import com.Nevkythera.OnyxUIEnhance.Nevis.QSLiquidGlassBackdrop
import com.Nevkythera.OnyxUIEnhance.Nevis.QSLiquidGlassGpu
import com.Nevkythera.OnyxUIEnhance.Nevis.QSGlassCounters
import com.Nevkythera.OnyxUIEnhance.Nevis.QSLiquidGlassLook
import com.Nevkythera.OnyxUIEnhance.Nevis.QsGlassBackdropView
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.GlassLayerBridgeHooks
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
 * 自绘 QS 样式面板的 SystemUI 宿主接入（NevisQS 样式布局）。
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
 *    NevisQS 逐层动画由 [revealState] 驱动各磁贴独立位移 + 1/2 尺寸缩放 + 渐显（展开与收起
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
            // NevisQS 逐层磁贴位移起始态在容器外（右上角），允许子层绘制超出边界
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
     * 左右与向下仍放行，保留 NevisQS 逐层动画的越界绘制。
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
            // 仅裁顶部（状态栏区域），左右与向下必须放行以保留逐层动画的越界绘制。
            // 不能用 Op.INTERSECT：会与父级裁剪求交，把磁贴位移到父容器边界外的部分切掉，
            // 造成动画过程中圆角色块/材质被直线裁切。
            canvas.clipRect(-w.toFloat(), 0f, w * 2f, h * 2f)
            super.dispatchDraw(canvas)
            canvas.restore()
        }
    }

    // ============================================================================
    // COUI 17 弹簧超限物理引擎：逐行移植自
    // third_party/coui/coui-ui/src/commonMain/kotlin/io/github/suqi8/coui/kmp/utils/COUIOverScroller.kt
    // 仅把 suspend withFrameNanos 换成 Choreographer.FrameCallback，算法与常量一字未改。
    // ============================================================================

    /** `COUIPhysicalAnimation` */
    private object CouiPhysicalAnimation {
        fun calcRealOverScrollDist(delta: Int, overScroll: Int, maxOverScroll: Int): Int =
            ((delta * (1f - min(abs(overScroll) * 1f / maxOverScroll, 1f))) / 5f * 2f).toInt()

        fun calcOverFlingDecelerateDist(edge: Int, over: Int, screenSize: Int): Int {
            val limit = screenSize * OVERFLING_MAX_DISTANCE_SCREEN_FACTOR
            val overShoot = over * limit
            return edge + (overShoot.toDouble() / sqrt(over.toDouble() * over + (limit * limit).toDouble())).toInt()
        }

        fun overScrollDragFactor(overScroll: Float, maxOverScroll: Float): Float {
            if (maxOverScroll <= 0f) return 0f
            return (1f - min(abs(overScroll) / maxOverScroll, 1f)) * OVERSCROLL_DRAG_RATIO
        }

        fun overFlingDisplayDistance(over: Float, screenSize: Float): Float {
            if (over == 0f || screenSize <= 0f) return 0f
            val limit = screenSize * OVERFLING_MAX_DISTANCE_SCREEN_FACTOR
            return over * limit / sqrt(over * over + limit * limit)
        }

        private const val OVERSCROLL_DRAG_RATIO = 0.4f
        private const val OVERFLING_MAX_DISTANCE_SCREEN_FACTOR = 0.3731f
    }

    /** `COUIOverScrollRelease` */
    private object CouiOverScrollRelease {
        const val FLING_THRESHOLD = 6000f
        const val CLICK_OFFSET_THRESHOLD = 10f
        fun isReverseFling(offset: Float, velocity: Float): Boolean =
            offset != 0f && abs(velocity) > FLING_THRESHOLD && sign(velocity) != sign(offset)
        fun springBackVelocity(offset: Float, velocity: Float): Float =
            if (abs(velocity) > FLING_THRESHOLD && sign(velocity) == sign(offset)) velocity else 0f
    }

    /** `VerticalSpringBackTensionMultiple` */
    private const val COUI_VERTICAL_SPRING_BACK_TENSION_MULTIPLE = 2.15f

    /** `COUISpringInterpolator` */
    private class CouiSpringInterpolator(
        stiffness: Double,
        dampingRatio: Double,
        initialVelocity: Double,
        cutRatio: Float,
        velocityUnit: Float,
        private val isFling: Boolean,
    ) {
        private val unDampedAngularFreq = sqrt(if (stiffness <= 0.0) DEFAULT_STIFFNESS else stiffness)
        private val dampingRatio = if (dampingRatio <= 0.0) DEFAULT_DAMPING_RATIO else dampingRatio
        private val initialVel = min(abs(initialVelocity), VELOCITY_MAX) / (if (velocityUnit <= 0f) DEFAULT_VELOCITY_UNIT else velocityUnit)
        private val cutRatio = if (cutRatio <= 0f) 1f else cutRatio
        private val angularFreq: Double
        private val impulse: Double
        private var finalValue = -1f

        init {
            val d = this.dampingRatio
            val w = unDampedAngularFreq
            if (d < 1.0) {
                angularFreq = sqrt(1.0 - d * d) * w
                impulse = (d * w - initialVel) / angularFreq
            } else if (d == 1.0) {
                angularFreq = 0.0
                impulse = -initialVel + w
            } else {
                angularFreq = 0.0
                impulse = -initialVel + d * w
            }
        }

        private fun originInterpolation(fraction: Float): Float {
            val f = (if (fraction >= 0f) fraction else 0f) * cutRatio
            val t = f.toDouble()
            var envelope = exp(-dampingRatio * unDampedAngularFreq * t)
            val a: Double
            val b: Double
            val c: Double
            if (dampingRatio < 1.0) {
                a = cos(angularFreq * t)
                b = impulse
                c = sin(angularFreq * t)
            } else {
                if (dampingRatio == 1.0) {
                    envelope = impulse * t + 1.0
                    return (1.0 - envelope * exp(-f * unDampedAngularFreq)).toFloat()
                }
                b = unDampedAngularFreq * sqrt(dampingRatio * dampingRatio - 1.0)
                if (!isFling) {
                    val x = fraction.toDouble() * b
                    return (
                        1.0 - (envelope / b) *
                            ((-initialVel + dampingRatio * unDampedAngularFreq) * sinh(x) + b * cosh(x))
                        ).toFloat()
                }
                envelope /= b
                a = (-initialVel + unDampedAngularFreq * dampingRatio) * sinh(dampingRatio * t)
                c = cosh(dampingRatio * t)
            }
            return (1.0 - envelope * (a + b * c)).toFloat()
        }

        fun getInterpolation(fraction: Float): Float {
            if (finalValue == -1f) {
                val atEnd = originInterpolation(1f)
                finalValue = if (atEnd != 0f && !atEnd.isNaN()) atEnd else 1f
            }
            return originInterpolation(fraction) / finalValue
        }

        fun getSpeed(fraction: Float): Float {
            val t = (if (fraction >= 0f) fraction else 0f).toDouble()
            val envelope = exp(-cutRatio * dampingRatio * unDampedAngularFreq * t)
            val d = dampingRatio
            val w = unDampedAngularFreq
            val r = cutRatio.toDouble()
            val speed = if (d < 1.0) {
                abs(
                    envelope * (
                        -r * (impulse * d * w + angularFreq) * sin(r * angularFreq * t) +
                            r * (impulse * angularFreq - d * w) * cos(r * angularFreq * t)
                        ),
                )
            } else if (d == 1.0) {
                abs(r * ((impulse - w) - impulse * r * w * t) * exp(-r * w * t))
            } else {
                val b = w * sqrt(d * d - 1.0)
                val k = r * ((b * b + initialVel * d * w) - d * d * w * w)
                if (isFling) {
                    abs((envelope / b) * (k * sinh(r * d * t) + r * d * ((d * w - initialVel) - w * b) * cosh(r * d * t)))
                } else {
                    val ft = fraction.toDouble()
                    abs((envelope / b) * (k * sinh(r * b * ft) + (-r * initialVel * b) * cosh(r * b * ft)))
                }
            }
            return speed.toFloat()
        }

        private companion object {
            const val DEFAULT_DAMPING_RATIO = 1.15
            const val DEFAULT_STIFFNESS = 40.0
            const val DEFAULT_VELOCITY_UNIT = 15000f
            const val VELOCITY_MAX = 20000.0
        }
    }

    /** `COUIReboundOverScroller` */
    private class CouiReboundOverScroller(
        private val springBackTensionMultiple: Float = 0.83f,
        private val isScrollView: Boolean = true,
    ) {
        private class Config(friction: Double, tension: Double) {
            var friction: Double = frictionFromOrigami(friction)
            var tension: Double = tensionFromOrigami(tension)

            fun applyFriction(value: Double) { friction = frictionFromOrigami(value) }
            fun applyTension(value: Double) { tension = tensionFromOrigami(value) }

            private fun frictionFromOrigami(value: Double): Double =
                if (value.toFloat() == 0f) 0.0 else ((value.toFloat() - 8f) * 3f + 25f).toDouble()
            private fun tensionFromOrigami(value: Double): Double =
                if (value.toFloat() == 0f) 0.0 else ((value.toFloat() - 30f) * 3.62f + 194f).toDouble()
        }

        private val flingFriction = FLING_FRICTION_NORMAL
        private val flingConfig = Config(flingFriction.toDouble(), 0.0)
        private val springBackConfig = Config(SPRING_BACK_FRICTION.toDouble(), SPRING_BACK_TENSION.toDouble())
        private var config = flingConfig

        var position = 0.0
            private set
        var velocity = 0.0
        var endValue = 0.0
            private set

        private var tempPosition = 0.0
        private var tempVelocity = 0.0
        private var startValue = 0.0
        private var count = 1
        private var finished = true
        private var isSpringBack = false
        private var tensionAdjusted = false
        private var withSpring = false
        private var startTime = 0L
        private var splineMinDelta = 0.0
        private var simulateSplineDistance = 0
        private var simulateSplineDuration = 0
        private var interpolator: CouiSpringInterpolator? = null
        private var refreshTime = SOLVER_TIMESTEP_SEC
        private var frameCallback: Choreographer.FrameCallback? = null

        val isAtRest: Boolean
            get() = abs(velocity) <= REST_SPEED_THRESHOLD_SPRING &&
                (abs(endValue - position) <= DISPLACEMENT_FROM_REST_THRESHOLD || config.tension == 0.0)

        fun setAtRest() {
            endValue = position
            tempPosition = position
            velocity = 0.0
            isSpringBack = false
        }

        private fun setCurrentValue(value: Double, atRest: Boolean) {
            startValue = value
            if (!isScrollView) tempPosition = 0.0
            position = value
            if (atRest) setAtRest()
        }

        private fun setEndValue(value: Double) {
            if (endValue == value) return
            startValue = position
            endValue = value
            finished = false
        }

        fun springBack(start: Int, min: Int, max: Int): Boolean {
            setCurrentValue(start.toDouble(), false)
            if (start in min..max) {
                config = Config(flingFriction.toDouble(), 0.0)
                return false
            }
            if (start > max) setEndValue(max.toDouble()) else setEndValue(min.toDouble())
            isSpringBack = true
            springBackConfig.applyFriction(SPRING_BACK_FRICTION.toDouble())
            springBackConfig.applyTension((springBackTensionMultiple * SPRING_BACK_TENSION).toDouble())
            config = springBackConfig
            return true
        }

        fun notifyEdgeReached(start: Int, edge: Int, min: Int, max: Int) {
            position = start.toDouble()
            tempPosition = edge.toDouble()
            tempVelocity = velocity
            springBack(start, min, max)
        }

        fun fling(start: Int, velocity: Int, nowMs: Long, frameIntervalSec: Float, min: Int = Int.MIN_VALUE, max: Int = Int.MAX_VALUE) {
            splineMinDelta = splineMinDelta(abs(velocity).toFloat())
            finished = false
            initFling(start, velocity, nowMs)
            interpolator = CouiSpringInterpolator(DEFAULT_STIFFNESS, DEFAULT_DAMPING_RATIO, velocity.toDouble(), 1f, DEFAULT_VELOCITY_UNIT, true)
            refreshTime = frameIntervalSec
            val durationScale = durationScale(abs(velocity).toFloat())
            val distanceScale = distanceScale(abs(velocity).toFloat())
            val edge = if (velocity >= 0) max.toDouble() else min.toDouble()
            val simulated = calculateFinalPosition(edge, false)
            val simulatedDistance = simulated[0] - start
            simulateSplineDistance = (simulatedDistance * distanceScale).toInt()
            simulateSplineDuration = (simulated[1] * durationScale).toInt()
            val curve = calculateFinalPosition(edge, true)
            withSpring = true
            endValue = curve[0].coerceIn(min, max).toDouble()
        }

        private fun initFling(start: Int, velocity: Int, nowMs: Long) {
            startTime = nowMs
            count = 1
            flingConfig.applyFriction(flingFriction.toDouble())
            flingConfig.applyTension(0.0)
            config = flingConfig
            setCurrentValue(start.toDouble(), true)
            this.velocity = velocity.toDouble()
        }

        private fun calculateFinalPosition(edge: Double, withInterpolator: Boolean): IntArray {
            val savedPosition = position.toInt()
            val savedVelocity = velocity.toInt()
            val savedCount = count
            val savedFinished = finished
            tempPosition = 0.0
            tempVelocity = 0.0
            count = 1
            var reachedEdge = false
            while (!finished) {
                val before = position
                if (withInterpolator) {
                    curveStep(count * refreshTime * 1000f / simulateSplineDuration)
                } else {
                    reboundStep()
                }
                val after = position
                if (abs(velocity) < SPLINE_MIN_VELOCITY) finished = true
                if (abs(after - before) < splineMinDelta) finished = true
                if (edge != -1.0 && !reachedEdge && (before - edge) * (after - edge) <= 0.0) {
                    position = edge
                    reachedEdge = true
                }
            }
            val finalPosition = position.toInt()
            val duration = count * refreshTime
            position = savedPosition.toDouble()
            velocity = savedVelocity.toDouble()
            count = savedCount
            tempPosition = 0.0
            tempVelocity = 0.0
            finished = savedFinished
            return intArrayOf(finalPosition, (duration * 1000f).toInt())
        }

        private fun curveStep(fraction: Float) {
            val curve = interpolator ?: return
            position = simulateSplineDistance * curve.getInterpolation(fraction) + startValue
            velocity = (curve.getSpeed(fraction) * simulateSplineDistance / simulateSplineDuration * 1000f).toDouble()
            count++
        }

        private fun reboundStep() {
            if (!isSpringBack && count == 1) {
                if (abs(velocity) > MID_VELOCITY_ADJUST_FRICTION && abs(velocity) < MAX_VELOCITY_ADJUST_FRICTION) {
                    config.friction = MID_FLING_BASE_FRICTION
                } else if (abs(velocity) <= MID_VELOCITY_ADJUST_FRICTION) {
                    config.friction = SLOW_FLING_BASE_FRICTION
                }
            }
            rk4(refreshTime)
            count++
        }

        /** `calculateWithRk4`：COUI 第一斜率 `(end - tempPosition) * tension` 不含 friction。 */
        private fun rk4(dt: Float) {
            val x = position
            val v = velocity
            val tension = config.tension
            val friction = config.friction
            val end = endValue
            val h = dt.toDouble()
            val a1 = (end - tempPosition) * tension
            val x2 = v * h / 2.0 + x
            val v2 = v + a1 * h / 2.0
            val a2 = (end - x2) * tension - friction * v2
            val x3 = x + v2 * h / 2.0
            val v3 = v + a2 * h / 2.0
            val a3 = (end - x3) * tension - friction * v3
            val x4 = x + v3 * h
            val v4 = v + a3 * h
            val dxdt = (v + (v2 + v3) * 2.0 + v4) * RK4_WEIGHT
            val dvdt = (a1 + (a2 + a3) * 2.0 + ((end - x4) * tension - friction * v4)) * RK4_WEIGHT
            position = x + dxdt * h
            velocity = v + h * dvdt
            tempPosition = x4
            tempVelocity = v4
        }

        fun update(nowMs: Long, frameDeltaSec: Float): Boolean {
            refreshTime = max(MIN_FRAME_INTERVAL, frameDeltaSec)
            if (refreshTime > ERROR_THRESHOLD) refreshTime = MIN_FRAME_INTERVAL
            if (isSpringBack) {
                if (isAtRest) return false
                val before = position
                val displacement = abs(endValue - position)
                if (!tensionAdjusted && displacement < SPRING_BACK_ADJUST_THRESHOLD) {
                    tensionAdjusted = true
                } else if (displacement < SPRING_BACK_STOP_THRESHOLD) {
                    position = endValue
                    tensionAdjusted = false
                    isSpringBack = false
                    return false
                }
                while (true) {
                    rk4(refreshTime)
                    if (abs(before - position) > MIN_UPDATE_ONE_STEP || !isSpringBack || isAtRest) break
                }
                count++
                return true
            }
            if (isAtRest) return false
            val before = position
            if (!withSpring) {
                reboundStep()
            } else {
                if (simulateSplineDuration <= 0) return false
                curveStep(max(nowMs - startTime, 0L).toFloat() / simulateSplineDuration)
            }
            val after = position
            if (!withSpring && abs(after - before) < splineMinDelta) return false
            if (withSpring && abs(velocity) < SPLINE_MIN_VELOCITY) return false
            if ((before - endValue) * (after - endValue) <= 0.0) {
                position = endValue
                return false
            }
            if (velocity.isNaN() || position.isNaN()) return false
            return true
        }

        private fun splineMinDelta(velocity: Float): Double = when {
            velocity <= 5000f -> 0.2
            velocity <= 8000f -> 0.3
            else -> 0.35
        }

        private fun distanceScale(velocity: Float): Float = when {
            velocity <= 2000f -> 1f
            velocity <= 6000f -> 1f - (velocity - 2000f) / 4000f * 0.19999999f
            velocity <= 10000f -> 0.8f
            velocity > 20000f -> 0.4f
            else -> 0.8f - (velocity - 10000f) / 10000f * 0.4f
        }

        private fun durationScale(velocity: Float): Float = when {
            velocity <= 2000f -> 1.3f
            velocity <= 6000f -> 1.3f - (velocity - 2000f) / 4000f * 0.49999994f
            velocity <= 10000f -> 0.8f
            velocity > 20000f -> 0.5f
            else -> 0.8f - (velocity - 10000f) / 10000f * 0.3f
        }

        /** `COUIReboundOverScroller.runFling` 的 Choreographer 等价实现。 */
        fun runFling(
            start: Int,
            velocity: Int,
            onFrame: (position: Double, speed: Double) -> Boolean,
            onDone: () -> Unit,
        ) {
            val choreographer = Choreographer.getInstance()
            var firstFrameNanos = -1L
            var lastFrameNanos = -1L
            var started = false
            val cb = object : Choreographer.FrameCallback {
                override fun doFrame(frameTimeNanos: Long) {
                    if (firstFrameNanos < 0L) {
                        firstFrameNanos = frameTimeNanos
                        lastFrameNanos = frameTimeNanos
                        choreographer.postFrameCallback(this)
                        return
                    }
                    val deltaSec = (frameTimeNanos - lastFrameNanos) / COUI_NANOS_PER_SECOND
                    lastFrameNanos = frameTimeNanos
                    if (!started) {
                        started = true
                        val frameInterval = deltaSec.coerceIn(COUI_MIN_DISPLAY_FRAME_INTERVAL_SEC, COUI_MAX_DISPLAY_FRAME_INTERVAL_SEC)
                        fling(start, velocity, firstFrameNanos / COUI_NANOS_PER_MILLI, frameInterval)
                    }
                    val moving = update(frameTimeNanos / COUI_NANOS_PER_MILLI, deltaSec)
                    val cont = onFrame(position, this@CouiReboundOverScroller.velocity) && moving
                    if (cont) {
                        choreographer.postFrameCallback(this)
                    } else {
                        frameCallback = null
                        onDone()
                    }
                }
            }
            frameCallback = cb
            choreographer.postFrameCallback(cb)
        }

        fun cancelFrame() {
            frameCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
            frameCallback = null
        }

        private companion object {
            const val FLING_FRICTION_NORMAL = 0.2f
            const val MID_FLING_BASE_FRICTION = 2.5
            const val SLOW_FLING_BASE_FRICTION = 2.5
            const val MID_VELOCITY_ADJUST_FRICTION = 4000.0
            const val MAX_VELOCITY_ADJUST_FRICTION = 10000.0
            const val SPRING_BACK_FRICTION = 12.19f
            const val SPRING_BACK_TENSION = 16f
            const val SPRING_BACK_ADJUST_THRESHOLD = 180.0
            const val SPRING_BACK_STOP_THRESHOLD = 0.25
            const val REST_SPEED_THRESHOLD_SPRING = 20.0
            const val DISPLACEMENT_FROM_REST_THRESHOLD = 0.05
            const val SPLINE_MIN_VELOCITY = 5.0
            const val MIN_UPDATE_ONE_STEP = 0.5
            const val RK4_WEIGHT = 0.16699999570846558
            const val DEFAULT_STIFFNESS = 40.0
            const val DEFAULT_DAMPING_RATIO = 1.15
            const val DEFAULT_VELOCITY_UNIT = 15000f
            const val MIN_FRAME_INTERVAL = 0.008f
            const val ERROR_THRESHOLD = 0.025f
            const val SOLVER_TIMESTEP_SEC = 0.016f
        }
    }

    private const val COUI_NANOS_PER_SECOND = 1_000_000_000f
    private const val COUI_NANOS_PER_MILLI = 1_000_000L
    private const val COUI_MIN_DISPLAY_FRAME_INTERVAL_SEC = 1f / 144f
    private const val COUI_MAX_DISPLAY_FRAME_INTERVAL_SEC = 1f / 60f
    /** COUI `COUIFlingBehavior.EDGE_TOLERANCE`：单帧未被内容消费超过 0.5px 即判定撞边。 */
    private const val COUI_EDGE_TOLERANCE = 0.5f

    /** `COUIOverScrollAxis` 的 Choreographer 等价实现，算法与常量严格一致。 */
    private class CouiOverScrollAxis(
        springBackTensionMultiple: Float,
        private val onOffsetChanged: (Float) -> Unit,
    ) {
        private val scroller = CouiReboundOverScroller(springBackTensionMultiple = springBackTensionMultiple)
        private var frameCallback: Choreographer.FrameCallback? = null

        var offset = 0f
            private set(value) {
                if (field != value) {
                    field = value
                    onOffsetChanged(value)
                }
            }

        /** 弹簧超限动画（springBack / flingBack / overfling）是否仍在播放。 */
        val isAnimating: Boolean get() = frameCallback != null

        fun reset() {
            cancel()
            offset = 0f
        }

        fun cancel() {
            frameCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
            frameCallback = null
        }

        fun drag(delta: Float, range: Float) {
            if (delta == 0f || range <= 0f) return
            offset += delta * CouiPhysicalAnimation.overScrollDragFactor(offset, range)
        }

        fun dragBack(delta: Float, range: Float): Float {
            if (delta == 0f || range <= 0f) return 0f
            val factor = CouiPhysicalAnimation.overScrollDragFactor(offset, range).coerceAtLeast(MIN_DRAG_FACTOR)
            val damped = delta * factor
            if (abs(damped) >= abs(offset)) {
                val used = -offset / factor
                offset = 0f
                return used
            }
            offset += damped
            return delta
        }

        fun springBack(velocity: Float, overFling: Boolean, screenSize: Float) {
            cancel()
            val start = if (overFling) 0f else offset
            var startPx = start.roundToInt()
            if (startPx == 0) {
                startPx = when {
                    velocity > 0f -> 1
                    velocity < 0f -> -1
                    else -> 0
                }
            }
            if (startPx == 0) {
                offset = 0f
                return
            }
            scroller.notifyEdgeReached(start = startPx, edge = 0, min = 0, max = 0)
            scroller.velocity = velocity.toDouble()
            var lastFrameNanos = -1L
            val cb = object : Choreographer.FrameCallback {
                override fun doFrame(frameTimeNanos: Long) {
                    val deltaSec = if (lastFrameNanos < 0L) FIRST_FRAME_INTERVAL_SEC else (frameTimeNanos - lastFrameNanos) / COUI_NANOS_PER_SECOND
                    lastFrameNanos = frameTimeNanos
                    val stillRunning = scroller.update(frameTimeNanos / COUI_NANOS_PER_MILLI, deltaSec)
                    val position = scroller.position.toFloat()
                    offset = if (overFling) CouiPhysicalAnimation.overFlingDisplayDistance(position, screenSize) else position
                    if (stillRunning) {
                        Choreographer.getInstance().postFrameCallback(this)
                    } else {
                        offset = 0f
                        frameCallback = null
                    }
                }
            }
            frameCallback = cb
            Choreographer.getInstance().postFrameCallback(cb)
        }

        fun flingBack(velocity: Float, onLeftover: (Float) -> Unit) {
            cancel()
            val start = offset
            if (start == 0f) {
                onLeftover(velocity)
                return
            }
            if (velocity == 0f || sign(velocity) == sign(start)) {
                springBack(velocity = 0f, overFling = false, screenSize = 0f)
                onLeftover(0f)
                return
            }
            var leftover = 0f
            var crossed = false
            scroller.runFling(
                start = start.roundToInt(),
                velocity = velocity.roundToInt(),
                onFrame = { position, speed ->
                    if (position == 0.0 || sign(position) != sign(start.toDouble())) {
                        offset = 0f
                        leftover = speed.toFloat()
                        crossed = true
                        false
                    } else {
                        offset = position.toFloat()
                        true
                    }
                },
                onDone = {
                    frameCallback = null
                    if (!crossed) {
                        springBack(velocity = 0f, overFling = false, screenSize = 0f)
                        leftover = 0f
                    }
                    onLeftover(leftover)
                },
            )
        }

        private companion object {
            const val MIN_DRAG_FACTOR = 0.004f
            const val FIRST_FRAME_INTERVAL_SEC = 0.008f
        }
    }

    /**
     * 自绘滚动容器：全展开后由自己独占触摸（DOWN 即向上申请 disallow，阻止 ROM
     * NotificationPanelView.TouchHandler 拦截垂直滑动）；内容可滚时正常滚动。
     *
     * 贴底上滑的手势分工：
     *   - 内容滚动**滑到**最底部：本手势余下位移与松手都交给 COUI 弹簧超限
     *     （拖拽超限 + springBack 回弹 / 撞边 overfling），绝不移交 shade；
     *   - 弹簧超限效果**播放期间**按下的新手势再上滑：把上滑消费直接交给 shade 上滑
     *     （残留超限位移并入首帧 shade 位移，不叠加）；
     *   - 上滑时容器**已经在最底部**：同样由 shade 上滑接管，按手指位移驱动整个 shade 高度。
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
        /**
         * DOWN 时底部弹簧超限回弹动画是否正在播放（不含同手势内的拖拽超限）。
         * 仅「超限动画播放期间按下的新手势」上滑才把消费交给 shade；
         * 同手势滚到底并超限必须完整走 COUI 拖拽超限 + 松手 springBack 回弹，
         * 绝不能被提前移交给 shade。
         */
        private var bottomOverscrollPlayed = false
        private var initialScrollY = 0
        /** 本手势是否已被本容器拦截为「滚动 / 超限」仲裁（不依赖 ScrollView 内部 mLastMotionY）。 */
        private var interceptDrag = false
        private var downY = 0f
        /** 自驱动滚动的小数累积，避免 dy.toInt() 截断造成基线漂移。 */
        private var pendingScrollDy = 0f
        /** 自驱动内容滚动后绕开了 ScrollView 内部 mLastMotionY / VelocityTracker，抬手惯性由本类接管。 */
        private val velocityTracker = VelocityTracker.obtain()
        /** 内容 fling 使用 COUI 的 COUIReboundOverScroller.fling 曲线，撞边当帧转 overfling 弹簧。 */
        private val contentFlingScroller = CouiReboundOverScroller()

        /** COUI 弹簧超限：offset 正=顶部下拉、负=底部上滑，由 onOverscrollOffsetChanged 应用位移。 */
        private val overScrollAxis = CouiOverScrollAxis(COUI_VERTICAL_SPRING_BACK_TENSION_MULTIPLE) {
            onOverscrollOffsetChanged(it)
        }
        private val overscroll: Float get() = overScrollAxis.offset
        /** COUI `LocalWindowInfo.containerDpSize.height.toPx()`。 */
        private val screenSize: Float
            get() = resources.displayMetrics.heightPixels.coerceAtLeast(1).toFloat()
        private var lastOverscrollY = 0f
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

        /** 控制中心内编辑态：放行 Compose 长按拖拽与候选区滚动，屏蔽 shade 收起与 COUI 超限仲裁。 */
        @Volatile private var editing = false
        /** 磁贴拖拽重排进行中：禁止 ScrollView 拦截垂直 MOVE，避免给 Compose 发 CANCEL。 */
        @Volatile private var editingDrag = false
        /** 编辑态切换容器动画进度：0=常规态，1=编辑态轻微收缩（桌面编辑态观感）。 */
        @Volatile private var editingProgress = 0f

        fun setEditingProgress(progress: Float) {
            editingProgress = progress.coerceIn(0f, 1f)
            val s = 1f - 0.035f * editingProgress
            if (scaleX != s) scaleX = s
            if (scaleY != s) scaleY = s
            val px = width / 2f
            val py = height / 2f
            if (pivotX != px) pivotX = px
            if (pivotY != py) pivotY = py
        }

        fun setEditing(enabled: Boolean) {
            editing = enabled
            isEnabled = enabled
            // 进入/退出编辑态都清掉 COUI 超限残留偏移与 fling，
            // 否则 getChildAt(0).translationY 残留会让首次滑动出现突兀跳变
            cancelOverscroll()
            collapseMode = false
            collapseStarted = false
            bottomOverscrollPlayed = false
            overscrollInterrupted = false
            pendingScrollDy = 0f
            if (!enabled) {
                editingDrag = false
                setParentsDisallow(false)
            }
        }

        fun setEditingDrag(active: Boolean) {
            val wasActive = editingDrag
            editingDrag = active
            if (active && !wasActive) {
                // Compose 拖拽 / 尺寸手柄已独占本次手势：清掉原生滚动惯性与超限残留，
                // 杜绝 ScrollView 与 Compose 同时消费同一串 MOVE。
                cancelContentFling()
                overScrollAxis.reset()
            } else if (!active && wasActive) {
                // 手势彻底结束才解除父级 disallow，避免 CANCEL 中途放行 shade 抢触摸
                setParentsDisallow(false)
            }
        }

        /**
         * 编辑态拖拽卡片时的边缘自动滚动：手指停在滚动容器上/下侧热区，
         * 按帧缓慢向对应方向滚动，越贴近边缘越快。
         *
         * @param gridY 手指相对 ComposeView（网格）的 Y（px）
         * @param dtSec 距上一帧的秒数
         * @return 本帧实际滚动的像素 dy（正=内容上移），供 Compose 修正浮起卡片落点
         */
        fun edgeAutoScrollStep(gridY: Float, dtSec: Float): Int {
            if (!editing || !editingDrag || dtSec <= 0f) return 0
            val content = getChildAt(0) ?: return 0
            val cvLoc = IntArray(2)
            content.getLocationOnScreen(cvLoc)
            val fingerY = cvLoc[1] + gridY
            val loc = IntArray(2)
            getLocationOnScreen(loc)
            val top = loc[1].toFloat()
            val bottom = top + height
            val density = resources.displayMetrics.density
            val zone = minOf(88f * density, height * 0.24f)
                .coerceAtLeast(36f * density)
            val factor = when {
                fingerY < top + zone -> -((top + zone - fingerY) / zone)
                    .coerceIn(0f, 1f)
                fingerY > bottom - zone -> ((fingerY - (bottom - zone)) / zone)
                    .coerceIn(0f, 1f)
                else -> 0f
            }
            if (factor == 0f) return 0
            // 进入热区即有最低速度避免死区，最高约 320dp/s 保持「缓慢移动」手感
            val maxSpeed = 320f * density
            val speed = (0.18f + 0.82f * abs(factor)) * maxSpeed
            val before = scrollY
            scrollBy(0, (factor * speed * dtSec).roundToInt())
            return scrollY - before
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

        override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
            super.onScrollChanged(l, t, oldl, oldt)
            QSLiquidGlassBackdrop.notifyGeometryChanged()
        }

        private fun onOverscrollOffsetChanged(value: Float) {
            getChildAt(0)?.translationY = value
            QSLiquidGlassBackdrop.notifyGeometryChanged()
        }

        private fun cancelContentFling() {
            contentFlingScroller.cancelFrame()
        }

        fun cancelOverscroll() {
            overScrollAxis.reset()
            cancelContentFling()
        }

        /**
         * 严格对齐 COUI `COUIFlingBehavior.performFling` + `COUIOverscrollEffect.applyToFling`：
         * 以逐帧 `delta` 与内容实际 `consumed` 之差判定撞边（`EDGE_TOLERANCE = 0.5f`），
         * 一旦触边当帧把当前速度交给 `springBack(overFling = true)`。
         * 不再等 `position` 越过 `range` 才交接——后者在已经贴底时会空跑一帧以上，
         * 是「滑到最底部后超限动画延迟」的直接原因。
         */
        private fun startContentFling(velocityPxPerSec: Float) {
            cancelContentFling()
            val range = scrollRangeY()
            if (range <= 0) return
            val vc = ViewConfiguration.get(context)
            if (abs(velocityPxPerSec) < vc.scaledMinimumFlingVelocity) return
            // 手指上滑 vy<0 → scrollY 增大 → COUI fling velocityY = -vy > 0
            var lastPosition = scrollY.toDouble()
            contentFlingScroller.runFling(
                start = scrollY,
                velocity = -velocityPxPerSec.roundToInt(),
                onFrame = { position, speed ->
                    val delta = (position - lastPosition).toFloat()
                    lastPosition = position
                    val before = scrollY
                    val target = (before + delta.roundToInt()).coerceIn(0, range)
                    if (target != before) scrollTo(0, target)
                    val consumed = (scrollY - before).toFloat()
                    if (abs(delta - consumed) > COUI_EDGE_TOLERANCE) {
                        // 撞顶 speed<0 → springBack >0；撞底 speed>0 → springBack <0
                        overScrollAxis.springBack(-speed.toFloat(), true, screenSize)
                        false
                    } else {
                        true
                    }
                },
                onDone = {},
            )
        }

        private fun setParentsDisallow(allow: Boolean) {
            var p: ViewParent? = parent
            while (p != null) {
                runCatching { p.requestDisallowInterceptTouchEvent(allow) }
                p = p.parent
            }
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (editing) {
                // 编辑态只阻止父级 shade 拦截垂直手势，触摸完全交给 Compose 拖拽/点击与
                // ScrollView 原生滚动，不再走 COUI 超限与 shade 收起仲裁。
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    setParentsDisallow(true)
                    QsEditTouchArbiter.beginGesture()
                } else if (ev.actionMasked == MotionEvent.ACTION_UP ||
                    ev.actionMasked == MotionEvent.ACTION_CANCEL
                ) {
                    // 手势被 Compose 独占时，UP/CANCEL 不代表整个交互结束，
                    // 保持 disallow 直到 setEditingDrag(false) 才释放。
                    // 不在此清除仲裁标记：让紧随其后的 Compose CANCEL/Release 仍能读到
                    // 「滚动已接管」，下一次 DOWN 时统一清零。
                    if (!editingDrag) setParentsDisallow(false)
                }
                return super.dispatchTouchEvent(ev)
            }
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                velocityTracker.clear()
                cancelContentFling()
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
                    // 「弹簧超限效果播放期间」按下：底部仍有超限偏移，或底部 overfling 回弹动画在跑。
                    // 必须在 cancel() 之前取样；仅此类新手势才把上滑消费交给 shade，
                    // 同手势滚到底超限时此值为 false，保证回弹动画完整播放。
                    bottomOverscrollPlayed = overscroll < -1f ||
                        (overScrollAxis.isAnimating && startedAtBottom)
                    // COUI：按下时冻结正在回弹的弹簧（保留当前偏移，不跳变），
                    // 并记录「本次手势打断了回弹」，避免残留 overscroll 阻断收起链路。
                    overScrollAxis.cancel()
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
                        if (abs(overscroll) > 1f) overScrollAxis.springBack(0f, false, screenSize)
                        else overScrollAxis.reset()
                    } else {
                        overscrollInterrupted = false
                    }
                }
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (editing) {
                // 拖拽重排期间绝不拦截；其余编辑态手势交给 ScrollView 原生滚动查看候选区
                if (editingDrag) return false
                val intercepted = super.onInterceptTouchEvent(ev)
                // 由真正做出拦截决策的 ScrollView 通知自绘网格：本次手势已被滚动接管，
                // 不得再走磁贴点击 / 长按 / 拖拽判断（Compose 的 ACTION_CANCEL 没有
                // 独立的 PointerEventType，坐标还可能归位，单靠位移阈值不够可靠）。
                if (intercepted) QsEditTouchArbiter.onScrollIntercepted()
                return intercepted
            }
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
                    // 只在真正拦截的那一帧同步 lastOverscrollY：该帧事件不会进入 onTouchEvent，
                    // 不更新会让首帧 dy 包含拦截前累计位移。未拦截帧绝不能同步——
                    // 否则每帧都把基准推到当前 y，onTouchEvent 收到的 dy 恒为 0，
                    // 表现为「滑到底部后超限动画延迟 / 起手顿一下」。
                    // 唯一仲裁：DOWN 落在亮度/音量轨道内时，由本类决定是否交给 Compose 滑块。
                    // 原先 24dp + 1.2px/ms 过低，正常偏快的拖拽即被判为甩动并转交滚动/收起，
                    // 给滑块发 CANCEL，表现为「拖亮度/音量条一顿一顿」；放宽到 64dp + 2.5px/ms，
                    // 仅真正的大幅快速甩动才让位给滚动。
                    if (downInSliderZone) {
                        val totalDy = ev.rawY - downRawY
                        val elapsed = (ev.eventTime - downEventTime).coerceAtLeast(1L)
                        if (kotlin.math.abs(totalDy) > 64f * density &&
                            kotlin.math.abs(totalDy) / elapsed > 2.5f
                        ) {
                            downInSliderZone = false
                        } else {
                            return false
                        }
                    }
                    // overscroll 是上一次手势残留的弹簧偏移，不属于本手势的内容滚动；
                    // 否则回弹途中再次上滑会被误判为「已滚动」而永远进不了收起链路。
                    if (scrollY != initialScrollY) scrolledDuringGesture = true
                    // 两类上滑由 shade 接管：① 手势起点已在底部且未滚动内容；
                    // ② 弹簧超限回弹动画播放期间按下的新手势。
                    // 本次手势从上方滚到底并超限时两类都不满足，完整交给 COUI 弹簧超限动画。
                    val canTakeCollapse =
                        (startedAtBottom && !scrolledDuringGesture) || bottomOverscrollPlayed
                    // 以系统 touchSlop 为基准的起手补偿：
                    // 收起接管阈值 = 1.5 × touchSlop，起手微颤不会反复进出 collapseMode
                    // 触发 shade 高度回写与 COUI 超限的交替抽搐，且随设备触控死区自适应。
                    val collapseSlop = touchSlop * NEVIS_QS_COLLAPSE_SLOP_FACTOR
                    if (!collapseMode && canTakeCollapse && !canScrollVertically(1)) {
                        upDrag = if (dy < 0f) upDrag - dy else 0f
                        if (upDrag >= collapseSlop) {
                            lastOverscrollY = ev.y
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
                    // 已在底部上滑、尚未达到收起阈值（含起手补偿）时先压住，不让 ScrollView
                    // 提前产生 overscroll glow；越过 collapseSlop 即拦截转收起并给子 View 发 CANCEL。
                    if (canTakeCollapse && dy < 0f && !collapseMode && upDrag < collapseSlop) {
                        return false
                    }
                    // 内容滚动 / 边界超限：自己按 touchSlop 判定拦截，向子 View 派发 CANCEL。
                    // 不再交给 super.onInterceptTouchEvent，避免 ScrollView 内部 mLastMotionY
                    // 与我们的 lastOverscrollY 脱节（那是滚到底后 leftover 被吞、直接停顿的根因）。
                    if (!interceptDrag) {
                        if (kotlin.math.abs(ev.y - downY) >= touchSlop) interceptDrag = true
                        else return false
                    }
                    lastOverscrollY = ev.y
                    return true
                }
            }
            return super.onInterceptTouchEvent(ev)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (editing) {
                // 编辑态完全交还 AOSP ScrollView 原生滚动：
                // 不能再走 COUI 超限 / shade 收起链路——onInterceptTouchEvent 在
                // 未收到 DOWN 的情况下拦截 MOVE 后进入此分支，lastOverscrollY 仍是旧值，
                // 首帧 dy 会把内容瞬间平移一大截（用户看到的「滑动跳变」）。
                return super.onTouchEvent(ev)
            }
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
            // COUI 弹簧超限：与 COUIOverScrollAxis 同源的 pre-scroll / post-scroll 消费模型，
            // 自己驱动 scrollBy 与 leftover 计算，彻底与 ScrollView 内部 mLastMotionY 解耦。
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastOverscrollY = ev.y
                    pendingScrollDy = 0f
                    overScrollAxis.cancel()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    var dy = ev.y - lastOverscrollY
                    lastOverscrollY = ev.y
                    lastY = ev.y
                    // ★ 弹簧超限回弹动画播放期间按下的新手势：上滑消费直接交给 shade 上滑。
                    //   残留超限位移并入首帧 shade 位移并清零，避免与 COUI 位移叠加跳变。
                    if (bottomOverscrollPlayed && dy < 0f) {
                        var total = dy
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (!collapseMode) {
                            collapseMode = true
                            collapseStarted = true
                            lastMoveMs = now - 16L
                            overscrollInterrupted = false
                            val residual = overscroll
                            if (residual != 0f) {
                                cancelOverscroll()
                                total += residual
                            }
                        }
                        val dt = (now - lastMoveMs).coerceAtLeast(1L)
                        lastMoveMs = now
                        velocity = dy * 1000f / dt
                        onCollapseDrag(total)
                        return true
                    }
                    // COUI onPreScroll：反向拉回时先由 dragBack 回收已有超限，
                    // 被消耗的 delta 从本帧扣除，余量继续驱动内容滚动，不再整帧顿住。
                    if (overscroll != 0f && dy * overscroll < 0f) {
                        val used = overScrollAxis.dragBack(dy, screenSize)
                        dy -= used
                        if (dy == 0f) {
                            scrolledDuringGesture = true
                            return true
                        }
                    }
                    val atTop = !canScrollVertically(-1)
                    val atBottom = !canScrollVertically(1)
                    if (overscroll != 0f || (atTop && dy > 0f) || (atBottom && dy < 0f)) {
                        overScrollAxis.drag(dy, screenSize)
                        scrolledDuringGesture = true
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
                        overScrollAxis.drag(leftover, screenSize)
                    }
                    if (step != 0 || leftover != 0f) scrolledDuringGesture = true
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pendingScrollDy = 0f
                    val vc = ViewConfiguration.get(context)
                    velocityTracker.computeCurrentVelocity(
                        1000, vc.scaledMaximumFlingVelocity.toFloat(),
                    )
                    val vy = velocityTracker.yVelocity
                    // COUI COUIOverscrollEffect.applyToFling 严格口径
                    val offset = overScrollAxis.offset
                    if (abs(offset) > 1f) {
                        if (CouiOverScrollRelease.isReverseFling(offset, vy)) {
                            overScrollAxis.flingBack(vy) { leftover ->
                                startContentFling(leftover)
                            }
                        } else {
                            val carried = CouiOverScrollRelease.springBackVelocity(offset, vy)
                            overScrollAxis.springBack(carried, false, screenSize)
                        }
                        return true
                    }
                    if (ev.actionMasked == MotionEvent.ACTION_UP && interceptDrag) {
                        startContentFling(vy)
                        return true
                    }
                }
            }
            return super.onTouchEvent(ev)
        }

        /** 与 AOSP `ScrollView.computeScrollRange()` 同源，保证 fling 终点与 canScrollVertically 一致。 */
        private fun scrollRangeY(): Int {
            val child = getChildAt(0) ?: return 0
            val lp = child.layoutParams as? MarginLayoutParams
            val top = child.top - (lp?.topMargin ?: 0)
            val bottom = child.bottom + (lp?.bottomMargin ?: 0)
            return (bottom - top + paddingTop + paddingBottom).coerceAtLeast(0)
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
        /** 媒体详情空壳浮层（挂在 shadeRoot 顶层，覆盖状态栏与全部磁贴）。 */
        val detailView: ComposeView? = null,
        /** ROM 原生 QS 根节点（mQsFrame）与媒体播放器（MediaHeaderView）原状态，撤出/锁屏时精确还原。 */
        val nativeQs: List<NativeState>,
        /** 正在跟手收起：期间保持触摸可用，避免 p 刚降一点就被 interactive 门控掐断手势。 */
        var collapsing: Boolean = false,
        /** 上次处于完全收起态：下拉重新展开时把内部滚动容器复位到顶部。 */
        var wasCollapsed: Boolean = true,
        /** 全屏液态玻璃蒙版：屏幕坐标系采样，一次绘出全部磁贴折射，与滚动/下拉位移解耦。 */
        val glassBackdrop: QsGlassBackdropView?,
    )

    private val overlays = WeakHashMap<ViewGroup, ShadeOverlay>()

    /** 媒体详情空壳展开态与容器变换起点矩形（Compose root 坐标，供浮层共享）。 */
    private val mediaDetailOpenState = mutableStateOf(false)
    private val mediaDetailAnchorState = mutableStateOf<Rect?>(null)
    private val mediaProgressState = mutableStateOf(QSStyleMediaProgress())
    private var mediaDetailProgressJob: Job? = null
    private var lastNpcRef: WeakReference<Any>? = null
    private var lastQsPanelRef: WeakReference<Any>? = null

    // ---- 跨热重载持久化 QSPanel ----
    // 热重载重建模块 ClassLoader 与所有 object 单例，systemTiles / tileCallbacks /
    // lastQsPanelRef 全部清空；但 SystemUI 进程不重启，ROM 的 QSPanel / QSTileHost /
    // QSTile 实例仍存活。SystemProperties 属 Bootstrap ClassLoader，可跨 ClassLoader 保存弱引用。
    private const val PROP_QS_PANEL = "nevis.qs_style.qs_panel_ref"
    /** 跨热重载保存存活的 NotificationPanelViewController，供新实例自愈重建 overlay。 */
    private const val PROP_NPC = "nevis.qs_style.npc_ref"

    private fun persistNpc(npc: Any?) {
        if (npc == null) return
        runCatching { System.getProperties().put(PROP_NPC, WeakReference(npc)) }
    }

    private fun persistedNpc(): Any? = runCatching {
        (System.getProperties().get(PROP_NPC) as? WeakReference<*>)?.get()
    }.getOrNull()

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
    /** 探测中标记：临时 QSTile 需要短暂保持 listening 等异步 icon 就绪，避免重入叠加。 */
    @Volatile private var probing = false
    private val probeHandler = Handler(Looper.getMainLooper())
    private var probeReleaseTask: Runnable? = null
    /** 自绘面板持有的 QSTile 监听 key（含系统磁贴与第三方 TileService）；固定字符串可跨热重载复用并正确清理旧 key。 */
    private const val PANEL_LISTENING_KEY = "nevis.qs_style.panel_listening"
    private val customListeningSpecs = mutableSetOf<String>()
    private var customReleaseTask: Runnable? = null
    /** 保持亮屏倒计时兜底轮询任务；仅面板展开且 caffeine 开启时运行。 */
    private var caffeineCountdownTask: Runnable? = null
    @Volatile private var panelExpanded = false
    private val tileCallbacks = mutableMapOf<String, Any>()
    /** 自绘磁贴屏幕矩形（spec → Rect），供详细卡片从原位展开/收起。 */
    private val tileBounds = mutableMapOf<String, android.graphics.Rect>()
    private var tileContext: Context? = null

    /** QS 归一化展开进度（分离式控制中心单独唤出 QS 时的补充来源）。 */
    /** 仅作为「宿主模式」判空标记传给 Compose；逐帧进度不写 Snapshot State，避免无谓重组开销。 */
    private val expansionState = mutableStateOf(0f)
    @Volatile private var expansionFallback = 0f
    /** 锁屏期间 NPC#mQsExpansionHeight 是否曾真实驱动过；区分真实收起与 NPC 未驱动的独立 QS。 */
    @Volatile private var npcDrivenOnKeyguard = false
    /** 下拉 / 收起动画类型标记（与 App dropdown 共用 NevisConfig.ShadeAnimTypes）。 */
    @Volatile private var shadeAnimType: String = NevisConfig.ShadeAnimTypes.DEFAULT
    // ---- NevisQS 动画参数（曲线/时长/逐层参数见 NevisQsShadeAnim） ----
    private const val NEVIS_QS_EXPAND_THRESHOLD = 0.5f
    /** 方向判定的最小进度差，过滤反复拖拽在阈值附近的同帧微颤，避免重复起动画。 */
    private const val NEVIS_QS_DIR_EPS = 0.004f
    /**
     * 下拉 / 收起方向补偿：以系统 `ViewConfiguration.scaledTouchSlop` 为基准折算成 p 死区，
     * 不写死某个 dp 值——设备密度、屏高、触控灵敏度不同，固定 dp 要么过钝要么拦不住抽搐。
     * 反向位移累计未越过死区前保持原方向，避免静止/惯性的微颤让状态机反复翻转；
     * 折算与钳制见 [revealCompensation]。
     */
    private const val NEVIS_QS_DIR_SLOP_MIN_P = 0.006f
    private const val NEVIS_QS_DIR_SLOP_MAX_P = 0.02f
    /** 收起接管起手死区相对系统 touchSlop 的倍数：留一点回弹余量，又不明显拖慢上滑收起。 */
    private const val NEVIS_QS_COLLAPSE_SLOP_FACTOR = 1.5f
    /** 收起终端后的回弹窗口：窗口内过滤 ROM 补写/回弹造成的 p 回升，超时后解除锁定。 */
    private const val NEVIS_QS_LATCH_WINDOW_MS = 800L
    /** 快速下拉单帧跨步阈值：一帧大跨步越过展开阈值视为真实新下拉，不受回弹锁影响。 */
    private const val NEVIS_QS_FAST_PULL_DP = 0.3f
    /** 横屏可用拉距短、p 上升帧少：放宽展开判定，避免「有时能展开、有时拉不开」。 */
    private const val NEVIS_QS_LANDSCAPE_EXPAND_THRESHOLD = 0.22f
    private const val NEVIS_QS_LANDSCAPE_LATCH_WINDOW_MS = 350L
    private const val NEVIS_QS_LANDSCAPE_FAST_PULL_DP = 0.08f
    /** 原生 QS 展开终点态的容错进度：横屏下 p 偶有浮点/计算误差到不了严格 1f。 */
    private const val NEVIS_QS_END_P = 0.96f
    /**
     * 窗口级模糊「有无」布尔去重状态：smali 实证 NPCWC#setBackgroundBlurRadius 每帧
     * 被 updateBlurCallback$1#doFrame 以精确半径调用，而 State.mBackgroundBlurRadius
     * 全 ROM 仅用于 isExpanded(State) 的 >0 布尔判定，中间整数值不影响任何窗口标志。
     * 仅在 0↔非0 翻转时放行，省掉下拉/收起期间每帧一整轮 apply(State)
     * （13 个 apply* + notifyStateChangedCallbacks）；真正的模糊仍由 BlurUtils#applyBlur
     * 逐帧以精确半径提交，视觉完全连续、零滞后。
     */
    @Volatile private var lastWindowBlurActive: Boolean? = null
    /**
     * 全局模糊半径「精确值去重」缓存：按 ViewRootImpl 记录上次已提交的整数半径。
     * 半径任一变化立即逐帧精确放行，绝不量化 / 不丢帧；仅同一根连续提交相同半径时
     * 跳过无谓的 SurfaceControl.Transaction 创建与 apply()。
     */
    private val lastAppliedBlurRadius = java.util.WeakHashMap<Any, Int>()
    /** 0=收起态，1=展开中，2=展开态，3=收起中；触发式状态机避免逐帧重复起动画。 */
    @Volatile private var revealPhase = 0
    private var lastNevisQsP = 0f
    /** 最近一次有效手指方向：+1 下滑 / -1 上滑 / 0 未定。 */
    private var gestureDir = 0
    /** 上一次触发的动画方向与目标，同方向持续移动不重复起动画。 */
    private var lastTriggerDir = 0
    private var lastTriggerTarget = 0
    /** 上滑已把 p 拖到收起终端：此后 ROM 回弹 / 补写 p 造成的回升不允许反向触发展开。 */
    private var collapseLatched = false
    /** latch 建立时刻（uptimeMillis）：只在收起终端后的回弹窗口内生效，超时后新下拉正常触发。 */
    private var collapseLatchedAtMs = 0L
    /** 收起终端之后连续上升的帧数，过滤单帧回弹。 */
    private var risingSinceCollapse = 0
    /** 方向翻转/确立前的反向位移累计（p），越过系统 touchSlop 折算的补偿死区才认可方向翻转。 */
    private var reverseAccum = 0f
    /** 收起终端滞回锁存：p 进入 0.02 后在补偿死区内仍按收起态处理，避免端点抽搐。 */
    private var collapseTerminalLatched = false
    /** null=不启用逐层控制（默认 type）；0..1=NevisQS 动画时间进度（非系统 shade 进度 p）。 */
    private val revealState = mutableStateOf<Float?>(null)
    /** 动画方向：true=展开（线性时间 + 逐层 EXPAND_INTERPOLATOR），false=收起（原收敛链路）。 */
    private val revealExpanding = mutableStateOf(true)
    private var revealAnimator: ValueAnimator? = null
    /** 旧模块布局 id → OnyxUI 反编译实证的系统 tile spec 兼容映射（配置仍只保存在模块内）。
     *  必须声明在 layoutState 之前：layoutState 的类初始化会调用 normalizeLayout 读取本映射。 */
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
    private val layoutState = mutableStateOf(normalizeLayout(NevisConfig.DEFAULT_NEVIS_QS_TILE_LAYOUT))
    /** 拖拽/尺寸手柄期间仅更新内存布局，抬手后一次性落盘，避免每跨一格阻塞主线程。 */
    private var hostLayoutDirty = false
    private var hostDragActive = false

    /**
     * 规范化宿主布局：别名映射、1×1~3×3 后缀、去重；内置 2×2 功能卡
     * （亮度/音量、媒体）尺寸固定 2×2，可随布局移除进入候选项再重新加入。
     * 默认布局已包含两者，默认启用状态不变；恢复默认布局即可一键找回。
     */
    private fun normalizeLayout(layout: String): String {
        val items = layout.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { raw ->
                val rawSpec = raw.substringBefore(":").trim()
                val spec = SPEC_ALIASES[rawSpec] ?: rawSpec
                if (spec.isBlank()) return@mapNotNull null
                if (spec in NevisConfig.QS_SPECIAL_SPECS) return@mapNotNull "$spec:2x2"
                val parts = raw.substringAfter(":", "").split("x", "X")
                val rows = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(1, 3)
                val cols = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 3)
                if (rows != null && cols != null && (rows != 1 || cols != 1)) {
                    "${spec}:${rows}x${cols}"
                } else spec
            }
            .distinctBy { it.substringBefore(":") }
            .take(64)
        return items.joinToString(",")
    }
    /** 控制中心内编辑态：长按面板空白处或状态栏占位切换，拖拽重排 / 候选追加全功能开放。 */
    private val editingState = mutableStateOf(false)
    /** 进入/退出编辑态时滚动容器的收缩/恢复动画，与 Compose 候选区展开同步。 */
    private var hostEditingTransition: ValueAnimator? = null
    private var hostEditingProgress = 0f

    /**
     * 切换控制中心内编辑态：同步所有 overlay 的触摸仲裁与 Compose 编辑态。
     * 进入时停掉进行中的展开/收起动画，避免编辑过程中面板被原生动画收起打断。
     */
    private fun setHostEditing(enabled: Boolean) {
        if (editingState.value == enabled) return
        editingState.value = enabled
        if (enabled) {
            // 进入编辑态瞬间用当前已探测到的全部候选刷新一次，
            // 避免异步探测/挂载时序导致控制中心内候选缺项。
            syncHostStrings()
        } else {
            hostDragActive = false
            flushHostLayout()
        }
        for (ov in overlays.values) {
            val scroller = ov.scroller as? QsStyleScrollView ?: continue
            scroller.setEditing(enabled)
            if (!enabled) scroller.cancelOverscroll()
        }
        if (enabled) {
            // 编辑态固定在完全展开帧（1f），容器 alpha=1 且逐层位移=0，
            // 同时停掉 ROM 进度驱动的展开/收起动画，避免编辑过程中面板被收起或变透明。
            revealAnimator?.cancel()
            revealAnimator = null
            revealPhase = 2
            revealState.value = 1f
            lastTriggerDir = 0
            lastTriggerTarget = 0
            collapseLatched = false
            lastNevisQsP = 1f
        } else if (shadeAnimType == NevisConfig.ShadeAnimTypes.HYPEROS) {
            revealState.value = 1f
            revealPhase = 2
            lastNevisQsP = 1f
        } else {
            resetNevisQsReveal()
        }
        // 滚动容器平滑收缩/恢复：进入编辑态微缩 3.5%，退出时回弹到 1，
        // 与面板内工具栏 / 候选区的纵向展开动画同时起止。
        hostEditingTransition?.cancel()
        val targetProgress = if (enabled) 1f else 0f
        hostEditingTransition = ValueAnimator.ofFloat(hostEditingProgress, targetProgress).apply {
            duration = if (enabled) 280L else 220L
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener { av ->
                val t = av.animatedValue as Float
                hostEditingProgress = t
                for (ov in overlays.values) {
                    (ov.scroller as? QsStyleScrollView)?.setEditingProgress(t)
                }
            }
            start()
        }
    }

    /**
     * 控制中心内编辑态写回布局：规范化 → 即时生效 → 落盘 + 与设置页同源。
     * 远程偏好在部分 LSPosed 实现下只读，写失败时由 App 侧 ACTION_LAYOUT_COMMIT 广播兜底落盘。
     */
    private fun commitHostLayout(layout: String, dragActive: Boolean) {
        val normalized = normalizeLayout(layout)
        if (normalized == layoutState.value) return
        layoutState.value = normalized
        lastHostStringsKey = null
        // 拖拽 / 尺寸手柄进行中：只更新内存态驱动实时重排，跳过远端 SP 写入、
        // 跨进程广播与全量 QSTile 状态刷新（否则每跨一格都同步阻塞主线程，造成极大卡顿）；
        // 抬手由 flushHostLayout() 一次性落盘。
        if (dragActive) {
            hostLayoutDirty = true
            return
        }
        persistHostLayout(normalized)
    }

    private fun flushHostLayout() {
        if (!hostLayoutDirty) return
        hostLayoutDirty = false
        persistHostLayout(layoutState.value)
    }

    private fun persistHostLayout(normalized: String) {
        val module = lastModule ?: return
        HookConfigCache.apply(Bundle().apply {
            putString(NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT, normalized)
        })
        runCatching {
            val editor = module.getRemotePreferences(NevisConfig.PREFS_NAME).edit()
            editor.putString(NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT, normalized)
            editor.apply()
        }
        val ctx = tileContext ?: hostContext()
        if (ctx != null) {
            runCatching {
                ctx.sendBroadcast(
                    Intent(XposedRepo.ACTION_LAYOUT_COMMIT)
                        .setPackage(XposedRepo.APP_PACKAGE)
                        .putExtra(XposedRepo.EXTRA_LAYOUT, normalized)
                )
            }
        }
        refreshTileStates(module)
    }
    private val tileStyleState = mutableStateOf(NevisConfig.QS_TILE_STYLE_BLOCK)
    /** M3E 样式 QS 磁贴图标（默认开启，仅作用于自绘 NevisQS 面板）。 */
    private val m3eTileIconState = mutableStateOf(true)
    /** QS 磁贴按压效果：amalor=Amalor 连通宽度按压（默认）、none=关闭。 */
    private val tilePressEffectState = mutableStateOf(NevisConfig.QS_TILE_PRESS_AMALOR)
    /** QS 磁贴未启用 / 启用态圆角百分比（0~100，G2 连续圆角）。 */
    private val tileCornerInactiveState = mutableStateOf(NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT)
    private val tileCornerActiveState = mutableStateOf(NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT)
    /** QS 磁贴未启用 / 已启用态背景色透明度百分比（0=原色，100=全透明）。 */
    private val tileBgInactiveOpacityState = mutableStateOf(0)
    private val tileBgActiveOpacityState = mutableStateOf(0)
    /** 磁贴背景：default=默认，liquid=液态玻璃。 */
    private val tileBgStyleState = mutableStateOf(NevisConfig.QS_TILE_BG_DEFAULT)
    /** 液态玻璃调节参数（对齐 clox droplet 参数）。 */
    private val glassLookState = mutableStateOf(QSLiquidGlassLook.DEFAULT)
    /** 液态玻璃抓帧节流时间戳（uptimeMillis）。 */
    private var lastGlassCaptureMs = 0L
    /** 液态玻璃抓帧连续失败次数；成功后清零，避免偶发失败导致整次下拉无采样。 */
    private var glassRetryCount = 0
    /** 抓帧会话号：每次释放/配置变更递增，丢弃跨会话旧帧回调。 */
    private var glassCaptureSession = 0L
    /** 最近一次面板触摸（DOWN/MOVE）时间戳；用于区分「展开初期的 progress≈0」与「已收起」。 */
    private var glassTouchMs = 0L

    /**
     * 展开态实时采样：由抓帧 worker 自调度循环，完全不经过主线程 Handler。
     * 关键：每次 tick 先无条件安排下一帧，再决定本帧是否真的抓——
     * 若把下一帧绑定在 capture() 完成回调上，一旦某帧 busy（手势抓帧正在进行）
     * 或 context 临时为空导致 capture() 早退，循环会永久断链并静默退回静态。
     */
    @Volatile private var glassOverlayVisible = false
    @Volatile private var glassRealtimeActive = false
    @Volatile private var glassAnchorRef: java.lang.ref.WeakReference<View>? = null
    private val glassRealtimeLoop: () -> Unit = {
        val module = lastModule
        val look = glassLookState.value
        val fps = look.sampleFps
        val anchor = glassAnchorRef?.get()
        if (!glassRealtimeActive || module == null || anchor == null || !glassOverlayVisible ||
            fps <= 0 || tileBgStyleState.value != NevisConfig.QS_TILE_BG_LIQUID
        ) {
            glassRealtimeActive = false
        } else {
            // 抓帧耗时主导时只留 2ms 喘息，避免旧实现的 +8ms 空转直接把 60/30 档拖慢一拍
            QSLiquidGlassBackdrop.postWorker(
                QSLiquidGlassBackdrop.intervalForFps(fps)
                    .coerceAtLeast(QSLiquidGlassBackdrop.lastTakenMs + 2L),
                glassRealtimeLoop,
            )
            if (!QSLiquidGlassBackdrop.busy && anchor.context != null) {
                captureGlassFrom(module, anchor)
            }
        }
    }

    private fun scheduleGlassRealtime() {
        if (glassRealtimeActive) return
        val look = glassLookState.value
        if (look.sampleFps <= 0 || tileBgStyleState.value != NevisConfig.QS_TILE_BG_LIQUID) return
        val anchor = overlays.values.firstOrNull { it.root.visibility == View.VISIBLE }?.root
            ?: return
        glassOverlayVisible = true
        glassAnchorRef = java.lang.ref.WeakReference(anchor)
        glassRealtimeActive = true
        QSLiquidGlassBackdrop.postWorker(0L, glassRealtimeLoop)
    }

    // 实时采样每帧都要拿 scrim 色与深浅主题；参数不变时 2s 内直接复用，
    // 避免每帧重复走 Monet 调色板 / UiModeManager 反射拖慢抓帧流水线。
    @Volatile private var glassScrimCacheKey = ""
    @Volatile private var glassScrimCacheMs = 0L
    @Volatile private var glassScrimCacheColor = 0
    @Volatile private var glassLightTextCache = false

    private fun glassCaptureTint(
        module: YukiModule,
        ctx: Context,
        look: QSLiquidGlassLook,
    ): Pair<Int, Boolean> {
        val now = android.os.SystemClock.uptimeMillis()
        val key = "${look.scrimOpacity}/${look.scrimConcentration}/${look.scrimTone}"
        if (key == glassScrimCacheKey && now - glassScrimCacheMs < 2000L) {
            return glassScrimCacheColor to glassLightTextCache
        }
        val color = runCatching {
            MonetQSHooks.glassCaptureScrimColor(
                module, ctx, look.scrimOpacity, look.scrimConcentration, look.scrimTone,
            )
        }.getOrDefault(0)
        val light = !MonetQSHooks.isDarkTheme()
        glassScrimCacheKey = key
        glassScrimCacheMs = now
        glassScrimCacheColor = color
        glassLightTextCache = light
        return color to light
    }

    // ---- 液态玻璃诊断：详细日志门控 + 进程级单调时间全局限流 ----
    private val glassDiagLock = Any()
    private var glassDiagBurst = 0
    private var glassDiagLastMs = 0L
    private var glassCounterSummaryMs = 0L

    /**
     * 正常诊断出口：先判「详细日志」开关，再按全局单调时间限流（首 3 条 + 每 1000ms 1 条），
     * **不随背景帧 capturedAt 重置**；仅通过时才求值 [msg]，避免实时采样每帧拼接长字符串。
     * 每 5 秒补一条低开销计数汇总，便于对照 Perfetto Trace 定位瓶颈。
     */
    private fun glassDiagInfo(module: YukiModule, msg: () -> String) {
        if (!HookLog.isVerbose(module)) return
        val now = android.os.SystemClock.uptimeMillis()
        val emit = synchronized(glassDiagLock) {
            val ok = glassDiagBurst < 3 || now - glassDiagLastMs >= 1000L
            if (ok) { glassDiagBurst++; glassDiagLastMs = now }
            ok
        }
        if (emit) HookLog.i(module, TAG, msg())
        val summary = synchronized(glassDiagLock) {
            if (now - glassCounterSummaryMs >= 5000L) {
                glassCounterSummaryMs = now
                true
            } else false
        }
        if (summary) HookLog.i(module, TAG, "event=qs_glass_counters ${QSGlassCounters.format()}")
    }

    /**
     * B 批单抓帧调度器：手势预抓、展开进度抓帧与实时采样循环全部收敛到这一个入口。
     * @Synchronized 串行化主线程 Hook 与实时 worker 的节流/重试判断；
     * [QSLiquidGlassBackdrop.capture] 内部再用原子标记兜底接纳，杜绝并发双抓与旧帧跨会话复用。
     */
    @Synchronized
    private fun requestGlassCapture(
        module: YukiModule,
        reason: String,
        anchor: View?,
        progress: Float,
        requireFrameNull: Boolean,
    ): Boolean {
        if (tileBgStyleState.value != NevisConfig.QS_TILE_BG_LIQUID) return false
        if (QSLiquidGlassBackdrop.busy || glassRetryCount >= 24) return false
        if (requireFrameNull && QSLiquidGlassBackdrop.frame != null) return false
        val look = glassLookState.value
        val now = android.os.SystemClock.uptimeMillis()
        val interval = QSLiquidGlassBackdrop.intervalForFps(look.sampleFps)
        val dt = now - lastGlassCaptureMs
        if (dt < interval) return false
        val ctx = anchor?.context ?: hostContext() ?: return false
        lastGlassCaptureMs = now
        glassRetryCount++
        val session = glassCaptureSession
        glassDiagInfo(module) {
            "event=qs_glass_diag_trigger reason=$reason progress=$progress " +
                "dt=$dt interval=$interval frameNull=${QSLiquidGlassBackdrop.frame == null} " +
                "retry=$glassRetryCount fps=${look.sampleFps} session=$session"
        }
        if (anchor != null) GlassLayerBridgeHooks.rememberShade(anchor)
        val display = if (anchor != null) anchor.display else runCatching {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
            dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        }.getOrNull()
        val (scrimColor, lightText) = glassCaptureTint(module, ctx, look)
        QSLiquidGlassBackdrop.capture(
            display = display,
            root = anchor?.rootView,
            scrimColor = scrimColor,
            lightText = lightText,
            look = look,
            log = { isError, msg ->
                if (isError) HookLog.w(module, TAG, msg()) else glassDiagInfo(module, msg)
            },
            onResult = { ok ->
                if (ok && session == glassCaptureSession) glassRetryCount = 0
            },
        )
        return true
    }

    /** 从 Shade 内的 View 抓一帧 Shade 后方显示内容；实时循环与展开进度抓帧共用。 */
    private fun captureGlassFrom(module: YukiModule, anchor: View) {
        requestGlassCapture(module, "realtime", anchor, -1f, false)
    }

    /**
     * 预抓液态玻璃背景帧：在面板下拉手势 ACTION_DOWN（shade 尚未展开、scrim 未生效）时立即抓一帧，
     * 拿到的是未被 shade 压黑的下层画面。sampleFps=0 下这一帧会沿用整个展开过程，
     * 避免等到 progress>0.5 再抓时 SurfaceControl.screenshot 已带上 shade scrim（实测平均亮度仅 22）。
     */
    private fun preCaptureGlass(module: YukiModule, reason: String, progress: Float) {
        requestGlassCapture(module, reason, null, progress, true)
    }
    /** 上一帧展开高度 px，用于驱动液态玻璃弯曲弹簧。 */
    private val statusBarAlignState = mutableStateOf(NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT)
    private val statusBarOffsetState = mutableStateOf(0)
    private val statusBarScaleState = mutableStateOf(1f)
    /** 自绘状态栏行高（dp，16~64，默认 24）。 */
    private val statusBarHeightState = mutableStateOf(24)
    /** 自绘状态栏电池百分比显示位置：inside=电池内（默认）、outside=电池右侧、hidden=不显示。 */
    private val statusBarBatteryPercentState = mutableStateOf(NevisConfig.QS_BATTERY_PERCENT_INSIDE)
    /** 自绘状态栏电池图标样式：solid=实心电量块（默认）、outline=旧版描边款。 */
    private val statusBarBatteryStyleState = mutableStateOf(NevisConfig.QS_BATTERY_STYLE_SOLID)
    /** 日期排列方式（left/center/right，默认 left）与边距（1~25%，默认 0）。 */
    private val dateAlignState = mutableStateOf(NevisConfig.QS_STATUS_BAR_ALIGN_LEFT)
    private val dateOffsetState = mutableStateOf(0)
    /** 时钟/日期文字从 Onyx 原生 QS 面板 qs_status_info 的 Clock / DateView 实时同步。 */
    private val clockTextState = mutableStateOf("")
    private val dateTextState = mutableStateOf("")
    private var clockDateStatusInfoRef: java.lang.ref.WeakReference<View>? = null
    private val tileStates = mutableStateOf<List<QSStyleTileData>>(emptyList())
    /** 状态栏磁贴开/关文字提示；token 递增保证相同文本也能重播时间轴。 */
    private val statusHintState = mutableStateOf<QsTileStatusHint?>(null)
    private var statusHintToken = 0L
    /** 用户点击过的 spec → 点击时刻；仅在这类点击引起 active 翻转时弹出提示。 */
    private val pendingTileClicks = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /**
     * WLAN / 蓝牙 / 热点点击开启后的「正在开启」过渡窗口截止时刻。
     * ROM 原生 QSTileImpl 在 handleClick 里用 refreshState(ARG_SHOW_TRANSIENT_ENABLING)
     * 把 mState 直接置为 ACTIVE(2)，副标题「正在开启…」；自绘侧的各种兜底刷新若用无参
     * refreshState()，会在硬件真正开启前把 mState 冲回 INACTIVE(1)，造成先闪一下未启用。
     * 窗口内所有刷新一律沿用 ROM 的 ARG_SHOW_TRANSIENT_ENABLING，读状态也强制 active。
     */
    private val transientEnablingUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** 合并后台线程同一帧内多个 QSTile 状态回调，避免点击一次磁贴触发整表重复刷新。 */
    private val refreshPending = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var lastHookModule: YukiModule? = null
    private val stringsState = mutableStateOf<QSStyleStrings?>(null)
    private val colorsState = mutableStateOf<QSStyleColors?>(null)
    private val brightnessState = mutableStateOf(0.62f)
    private val volumeState = mutableStateOf(0.5f)
    private val mediaState = mutableStateOf<QSStyleMediaData?>(null)

    // ---- 亮度/音量拖动节流：本地乐观更新每帧跟手，系统 Binder 写入 ≤ ~20Hz ----
    // 24ms 时几乎每帧同步写 Settings/AudioManager，主线程 Binder 与系统通知风暴导致拖拽掉帧；
    // 滑块本身由 brightnessState/volumeState 每帧乐观更新 + Canvas 重绘，完全不受写入频率影响。
    private const val SLIDER_WRITE_INTERVAL_MS = 48L
    /** 拖动期间抑制自身写入回灌 ContentObserver（trailing 写入后再留 500ms 给 ROM 亮度同步链路收敛）。 */
    private const val SLIDER_DRAG_SUPPRESS_MS = 500L
    private val sliderWriteHandler = Handler(Looper.getMainLooper())
    /**
     * 音量写入专用单线程：AudioManager#setStreamVolume 是同步 Binder，
     * 20Hz 在主线程调用会阻塞触控派发与 Compose 绘制，表现为音量条滑动卡顿。
     * 单线程保证写入严格有序，主线程只做乐观 State 更新与节流调度。
     */
    private val volumeWriteThread = HandlerThread("nevis-qs-volume-write").apply { start() }
    private val volumeWriteBgHandler = Handler(volumeWriteThread.looper)
    private var lastBrightnessWriteMs = 0L
    private var lastVolumeWriteMs = 0L
    private var lastBrightnessModeCheckMs = 0L
    private var cachedAutoBrightness = false
    private var lastWrittenBrightness = -1f
    @Volatile private var lastWrittenVolume = -1
    @Volatile private var sliderActiveUntilMs = 0L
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
    /** 磁贴状态外部广播兜底监听（与音量条 VOLUME_CHANGED_ACTION 同构）。 */
    private var tileStateReceiver: android.content.BroadcastReceiver? = null
    /** 音量条是否处于组合中；与 panelExpanded 共同决定独立监听链路的生命周期。 */
    private var volumeCardMounted = false
    /** 监听事件只置脏标记，合并到下一帧惰性读取最新系统音量。 */
    private var volumeDirty = false
    private var volumeReadScheduled = false
    private var volumeReadTask: Runnable? = null
    private var volumeSuppressEndTask: Runnable? = null
    private var mediaController: MediaController? = null
    private var mediaCallback: MediaController.Callback? = null
    private var mediaSessionManager: MediaSessionManager? = null
    private var mediaSessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private const val PROP_BRIGHTNESS_OBSERVER = "nevis.qs_style.brightness_observer"
    private const val PROP_VOLUME_OBSERVER = "nevis.qs_style.volume_observer"
    private const val PROP_VOLUME_RECEIVER = "nevis.qs_style.volume_receiver"
    private const val PROP_TILE_STATE_RECEIVER = "nevis.qs_style.tile_state_receiver"
    @Volatile private var lastModule: YukiModule? = null
    /** 原生 flingToHeight 不可用/失败时的抬手兜底动画。 */
    private var fallbackAnimator: ValueAnimator? = null
    /** 系统状态栏图标快照：顺序/可见性跟随 StatusIconContainer，图标由 overlay 提供。 */
    private val statusIconsState = mutableStateOf<List<QSStyleStatusIcon>>(emptyList())
    @Volatile private var overlayRes: android.content.res.Resources? = null
    @Volatile private var statusIconContainerRef: WeakReference<ViewGroup>? = null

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
    /** NPC#mQsExpanded：原生 QS 展开终点态，横屏下 p 上升帧少时作为展开兜底判据。 */
    @Volatile private var fQsExpanded: Field? = null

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
            readBool(module, NevisConfig.KEY_NEVIS_QS_PANEL, false)

    /**
     * 逐帧 QS hook 的远程偏好兜底缓存（1s TTL）：
     * `HookConfigCache` 优先保证广播变更实时生效；缓存仅作用于未命中时的跨进程读取，
     * 避免 `isActive` 等在拖拽每帧触发 `getRemotePreferences` 造成卡顿。
     */
    private const val REMOTE_PREFS_TTL_MS = 1000L
    @Volatile private var cachedRemotePrefsRef: SharedPreferences? = null
    @Volatile private var cachedRemotePrefsMs = 0L

    private fun cachedRemotePrefs(module: YukiModule): SharedPreferences? {
        val now = SystemClock.uptimeMillis()
        val cached = cachedRemotePrefsRef
        if (cached != null && now - cachedRemotePrefsMs < REMOTE_PREFS_TTL_MS) return cached
        val p = runCatching { module.getRemotePreferences(NevisConfig.PREFS_NAME) }.getOrNull()
        if (p != null) {
            cachedRemotePrefsRef = p
            cachedRemotePrefsMs = now
        }
        return p ?: cached
    }

    private fun readBool(module: YukiModule, key: String, def: Boolean): Boolean {
        if (HookConfigCache.contains(key)) return HookConfigCache.getBoolean(key, def)
        return runCatching {
            cachedRemotePrefs(module)?.getBoolean(key, def) ?: def
        }.getOrDefault(def)
    }

    private fun readString(module: YukiModule, key: String, def: String): String {
        if (HookConfigCache.contains(key)) return HookConfigCache.getString(key, def)
        return runCatching {
            cachedRemotePrefs(module)?.getString(key, def) ?: def
        }.getOrDefault(def)
    }

    private fun readInt(module: YukiModule, key: String, def: Int): Int {
        if (HookConfigCache.contains(key)) return HookConfigCache.getInt(key, def)
        return runCatching {
            cachedRemotePrefs(module)?.getInt(key, def) ?: def
        }.getOrDefault(def)
    }

    private fun readFloat(module: YukiModule, key: String, def: Float): Float {
        if (HookConfigCache.contains(key)) return HookConfigCache.getFloat(key, def)
        return runCatching {
            cachedRemotePrefs(module)?.getFloat(key, def) ?: def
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
            doneLabel = if (zh) "完成" else "Done",
            resetLabel = if (zh) "恢复默认布局" else "Reset layout",
            resetConfirmTitle = if (zh) "恢复默认布局？" else "Reset layout?",
            resetConfirmMessage = if (zh) "将清除当前磁贴顺序，恢复默认 QS 磁贴排列"
            else "This will clear the current tile order and restore the default QS layout",
            cancelLabel = if (zh) "取消" else "Cancel",
            confirmLabel = if (zh) "确定" else "OK",
            tileLabels = (if (zh) ZH_TILE_LABELS else EN_TILE_LABELS).toMutableMap().apply {
                putAll(if (zh) NevisConfig.QS_SPECIAL_LABELS_ZH else NevisConfig.QS_SPECIAL_LABELS_EN)
            },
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
                // 亮度/音量竖条未激活轨：与未开启色块磁贴同款 50% 淡染色莫奈色
                sliderTrack = CColor(pal.tileInactive),
            )
        } else {
            // 深浅色双套兜底：莫奈调色板不可用时，浅色模式不能沿用白色前景
            if (isSystemDark()) {
                QSStyleColors(
                    container = null,
                    primary = CColor(0xFF6750A4),
                    onPrimary = CColor.White,
                    secondary = CColor(0xFF49454F),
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
                    secondary = CColor(0xFFE8DEF8),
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

    /** 读取液态玻璃参数（对齐 clox droplet 默认值与范围）。 */
    private fun readGlassLook(module: YukiModule): QSLiquidGlassLook {
        val d = QSLiquidGlassLook.DEFAULT
        return QSLiquidGlassLook(
            blur = readBool(module, NevisConfig.KEY_QS_GLASS_BLUR, d.blur),
            blurPx = readInt(module, NevisConfig.KEY_QS_GLASS_BLUR_RADIUS, d.blurPx).coerceIn(2, 40),
            refract = readInt(module, NevisConfig.KEY_QS_GLASS_REFRACT, d.refract).coerceIn(-100, 100),
            rim = readInt(module, NevisConfig.KEY_QS_GLASS_RIM, d.rim).coerceIn(10, 100),
            mag = readInt(module, NevisConfig.KEY_QS_GLASS_MAG, d.mag).coerceIn(0, 40),
            chroma = readInt(module, NevisConfig.KEY_QS_GLASS_CHROMA, d.chroma).coerceIn(0, 100),
            tint = readInt(module, NevisConfig.KEY_QS_GLASS_TINT, d.tint).coerceIn(0, 30),
            rimLight = readInt(module, NevisConfig.KEY_QS_GLASS_RIM_LIGHT, d.rimLight).coerceIn(0, 100),
            spec = readInt(module, NevisConfig.KEY_QS_GLASS_SPEC, d.spec).coerceIn(0, 60),
            sampleScale = readInt(module, NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE, d.sampleScale).coerceIn(20, 100),
            sampleFps = QSLiquidGlassLook.normalizeSampleFps(
                readInt(module, NevisConfig.KEY_QS_GLASS_SAMPLE_FPS, d.sampleFps),
            ),
            scrimOpacity = readInt(
                module, NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY, d.scrimOpacity,
            ).coerceIn(0, 100),
            scrimConcentration = readInt(
                module, NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION, d.scrimConcentration,
            ).coerceIn(0, 100),
            scrimTone = readInt(module, NevisConfig.KEY_QS_GLASS_SCRIM_TONE, d.scrimTone).coerceIn(0, 2),
        )
    }

    /** 同步磁贴背景样式与液态玻璃参数；样式或参数变化时作废旧帧，下次展开重抓。 */
    private fun syncGlassConfig(module: YukiModule) {
        val style = readString(
            module, NevisConfig.KEY_NEVIS_QS_TILE_BG_STYLE, NevisConfig.QS_TILE_BG_DEFAULT,
        )
        val look = readGlassLook(module)
        val changed = style != tileBgStyleState.value || look != glassLookState.value
        tileBgStyleState.value = style
        glassLookState.value = look
        if (style != NevisConfig.QS_TILE_BG_LIQUID || changed) {
            runCatching { QSLiquidGlassBackdrop.release() }
            glassCaptureSession++
            glassRetryCount = 0
            lastGlassCaptureMs = 0L
        }
    }

    private fun ensureHostState(module: YukiModule, context: Context) {
        layoutState.value = normalizeLayout(
            readString(module, NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT, NevisConfig.DEFAULT_NEVIS_QS_TILE_LAYOUT)
        )
        tileStyleState.value = readString(module, NevisConfig.KEY_NEVIS_QS_TILE_STYLE, NevisConfig.QS_TILE_STYLE_BLOCK)
        m3eTileIconState.value = readBool(module, NevisConfig.KEY_M3E_QS_TILE_ICON, true)
        tilePressEffectState.value = readString(
            module, NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT, NevisConfig.QS_TILE_PRESS_AMALOR,
        )
        tileCornerInactiveState.value = readInt(
            module, NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE,
            NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
        ).coerceIn(0, 100)
        tileCornerActiveState.value = readInt(
            module, NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE,
            NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
        ).coerceIn(0, 100)
        tileBgInactiveOpacityState.value = readInt(
            module, NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY, 0,
        ).coerceIn(0, 100)
        tileBgActiveOpacityState.value = readInt(
            module, NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY, 0,
        ).coerceIn(0, 100)
        syncGlassConfig(module)
        statusBarAlignState.value = readString(module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT)
        statusBarOffsetState.value = readInt(module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET, 0).coerceIn(0, 25)
        dateAlignState.value = readString(
            module, NevisConfig.KEY_NEVIS_QS_DATE_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_LEFT,
        )
        dateOffsetState.value = readInt(module, NevisConfig.KEY_NEVIS_QS_DATE_OFFSET, 0).coerceIn(0, 25)
        statusBarScaleState.value = readFloat(module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE, 1f).coerceIn(0.5f, 3f)
        statusBarHeightState.value = readInt(module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT, 24).coerceIn(16, 64)
        statusBarBatteryPercentState.value = readString(
            module,
            NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT,
            NevisConfig.QS_BATTERY_PERCENT_INSIDE,
        )
        statusBarBatteryStyleState.value = readString(
            module,
            NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE,
            NevisConfig.QS_BATTERY_STYLE_SOLID,
        )
        if (stringsState.value == null) stringsState.value = systemStrings(context)
        lastColorDark = isSystemDark()
        lastColorCheckMs = android.os.SystemClock.uptimeMillis()
        colorsState.value = systemColors(module, context)
        tileContext = context
        val prevAnimType = shadeAnimType
        shadeAnimType = readShadeAnimType(module)
        if (shadeAnimType != prevAnimType) {
            resetNevisQsReveal()
            lastSyncOverlay = null
        }
        refreshTileStates(module)
        initSystemSources(module, context)
        // 宿主就绪后主动探测一次全部 SystemUI 可用磁贴（stock 未加入项 + 第三方 TileService），
        // 候选不再只依赖编辑页请求广播；延迟给异步状态回填留出时间。
        // 必须把 attach 的 shadeRoot.context 传给探测，否则早于 QSPanel 捕获时会静默 return。
        scheduleProbe(module, context)
    }

    @Volatile private var probeScheduled = false

    /** 去重调度一次全量磁贴探测：带 Context 兜底，QSPanel 捕获后也会补触发。 */
    private fun scheduleProbe(module: YukiModule, context: Context?, delayMs: Long = 600L) {
        if (probing || probeScheduled || probedTiles.isNotEmpty()) return
        probeScheduled = true
        probeHandler.postDelayed({
            probeScheduled = false
            probeAllTiles(module, context)
        }, delayMs)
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
        // 同一亮度档位不重复写：避免 SettingsProvider 连续通知与 ROM 亮度同步链路反复触发
        if (kotlin.math.abs(linear - lastWrittenBrightness) < 0.004f) return
        lastWrittenBrightness = linear
        val now = android.os.SystemClock.uptimeMillis()
        runCatching {
            // 自动亮度模式下直接写亮度会被系统忽略，先切手动；
            // 模式查询节流到 1s 一次，避免拖拽每帧多一次同步 Binder
            if (now - lastBrightnessModeCheckMs >= 1000L) {
                lastBrightnessModeCheckMs = now
                cachedAutoBrightness = Settings.System.getInt(
                    cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0,
                ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            }
            if (cachedAutoBrightness) {
                Settings.System.putInt(
                    cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                )
                cachedAutoBrightness = false
            }
            // 只写权威值 screen_brightness_float：ROM 的 BrightnessSynchronizer 会自动同步
            // screen_brightness 整数。此前双写会多一次 SettingsProvider 通知与一次同步回灌，
            // 是拖拽时主线程 Binder 风暴的重要来源。
            Settings.System.putFloat(cr, "screen_brightness_float", linear)
        }.onFailure {
            val errAt = android.os.SystemClock.elapsedRealtime()
            if (errAt - lastSliderFailLogMs >= 1000L) {
                lastSliderFailLogMs = errAt
                HookLog.w(module, TAG, "event=qs_style result=brightness_set_fail err=$it")
            }
        }
        // 不调用 DisplayManager.setTemporaryBrightness：临时亮度会持续覆盖系统
        // DisplayPowerController 的亮度状态，使屏幕超时的逐渐变暗（dim 动画）退化为瞬间降低。
        // 仅写 Settings.System，由 ROM 原生亮度同步链路接管，交还系统渐变控制。
    }

    /**
     * 亮度拖动优化：本地 State 每帧乐观更新（Canvas Draw 阶段直接读，零重组、零 Binder 等待），
     * 真正的 Settings.System 写入节流到 ~20Hz + 去重 + trailing 补写，保证最终值精确落盘。
     */
    private fun setSystemBrightness(module: YukiModule, ctx: Context, value: Float) {
        val clamped = value.coerceIn(0.02f, 1f)
        brightnessState.value = clamped
        val now = android.os.SystemClock.uptimeMillis()
        sliderActiveUntilMs = now + SLIDER_DRAG_SUPPRESS_MS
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

    /** 媒体播放器惰性刷新：仅标题 / 歌手 / 播放态 / 封面内容变化时才写 State 并重组播放器。 */
    private var lastMediaKey: String? = null
    private var artRetryTask: Runnable? = null
    private var artRetryCount = 0
    private fun refreshMedia(
        module: YukiModule,
        controller: MediaController,
        forceArt: Boolean = false,
    ) {
        val md = controller.metadata
        val st = controller.playbackState
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val playing = st?.state == PlaybackState.STATE_PLAYING
        if (title.isBlank() && artist.isBlank()) {
            cancelArtRetry()
            if (lastMediaKey != null) {
                lastMediaKey = null
                mediaState.value = null
                mediaProgressState.value = QSStyleMediaProgress()
            }
            return
        }
        val baseKey = "$title\u0000$artist\u0000$playing"
        // 播放中 onPlaybackStateChanged 每秒回调一次：同曲同播放态时直接跳过封面 URI
        // 重解码与指纹计算，仅更新进度；metadata 变化 / 封面异步到达时 forceArt=true 走完整链路。
        if (!forceArt && lastMediaKey?.substringBeforeLast('\u0000') == baseKey) {
            updateMediaProgress()
            return
        }
        val art = loadAlbumArt(md)
        // 封面内容指纹而非仅 art!=null：元数据先到、封面后到或同曲封面替换时都能正确刷新
        val key = "$baseKey\u0000${mediaArtFingerprint(art)}"
        if (key == lastMediaKey) {
            updateMediaProgress()
            return
        }
        lastMediaKey = key
        cancelArtRetry()
        // 第三方播放器常先发元数据再异步填充封面：短延迟重试，取到后立即刷新
        if (art == null) scheduleArtRetry()
        mediaState.value = QSStyleMediaData(
            title = title.ifBlank { artist },
            artist = artist,
            albumArt = art,
            playing = playing,
            palette = extractMediaPalette(art),
        )
        updateMediaProgress()
        HookLog.d(module, TAG, "event=qs_style result=media_sync title=$title playing=${st?.state} art=${art != null}")
    }

    /** 封面异步到达兜底：400ms 起最多 3 次，取到封面即调用 refreshMedia 更新并停止。 */
    private fun scheduleArtRetry() {
        if (artRetryTask != null) return
        artRetryCount = 0
        val task = object : Runnable {
            override fun run() {
                artRetryTask = null
                val ctrl = mediaController ?: return
                val art = loadAlbumArt(ctrl.metadata)
                if (art != null) {
                    lastModule?.let { refreshMedia(it, ctrl, forceArt = true) }
                    return
                }
                artRetryCount++
                if (artRetryCount < 3) {
                    artRetryTask = this
                    sliderWriteHandler.postDelayed(this, 600L)
                }
            }
        }
        artRetryTask = task
        sliderWriteHandler.postDelayed(task, 400L)
    }

    private fun cancelArtRetry() {
        artRetryTask?.let { sliderWriteHandler.removeCallbacks(it) }
        artRetryTask = null
        artRetryCount = 0
    }

    /** 读取并按需缩放专辑封面到 512px 以内；Bitmap 缺失时走 ALBUM_ART_URI / ART_URI 兜底。 */
    private fun loadAlbumArt(md: MediaMetadata?): android.graphics.Bitmap? {
        if (md == null) return null
        val raw = runCatching {
            md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
        }.getOrNull() ?: runCatching {
            val uriStr = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI)
                ?: return@runCatching null
            val ctx = tileContext ?: hostContext() ?: return@runCatching null
            ctx.contentResolver.openInputStream(android.net.Uri.parse(uriStr))?.use { inp ->
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                android.graphics.BitmapFactory.decodeStream(inp, null, opts)
            }
        }.getOrNull() ?: return null
        val maxSide = 512
        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
        if (scale >= 1f) return raw
        return runCatching {
            android.graphics.Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).roundToInt().coerceAtLeast(1),
                (raw.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        }.getOrNull()
    }

    /** 进度单独写 State，避免逐秒刷新重组 2×2 媒体卡；播放态按 lastPositionUpdateTime 外推。 */
    private fun updateMediaProgress() {
        val controller = mediaController ?: return
        val st = controller.playbackState ?: return
        val duration = runCatching {
            controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
        val pos = if (st.state == PlaybackState.STATE_PLAYING) {
            st.position + ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) *
                st.playbackSpeed.coerceIn(0.1f, 4f)).toLong()
        } else st.position
        val next = QSStyleMediaProgress(
            positionMs = pos.coerceIn(0L, duration.coerceAtLeast(pos)).coerceAtLeast(0L),
            durationMs = duration,
        )
        if (next != mediaProgressState.value) mediaProgressState.value = next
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
        // 音量档位未变化时不调用 AudioManager：每次 setStreamVolume 都是同步 Binder，
        // 且会触发 VOLUME_CHANGED_ACTION 广播 + Settings.System 写入，回灌观察者。
        if (target == lastWrittenVolume) return
        lastWrittenVolume = target
        runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }.onFailure {
            lastWrittenVolume = -1
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastSliderFailLogMs >= 1000L) {
                lastSliderFailLogMs = now
                HookLog.w(module, TAG, "event=qs_style result=volume_set_fail err=$it")
            }
        }
    }

    /** 音量拖动同亮度：本地乐观更新每帧跟手，AudioManager 写入节流到 ~20Hz + 去重 + trailing 补写。 */
    private fun setSystemVolume(module: YukiModule, ctx: Context, value: Float) {
        val am = cachedAudioManager ?: (ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
            ?.also { cachedAudioManager = it } ?: return
        // 显示层无极调节：系统 AudioManager 仍是离散档位，但乐观 State 保留连续浮点值，
        // 拖动观感不随档位跳变；writeVolumeNow 落盘时再量化到最近档位。
        val clamped = value.coerceIn(0f, 1f)
        volumeState.value = clamped
        val now = android.os.SystemClock.uptimeMillis()
        sliderActiveUntilMs = now + SLIDER_DRAG_SUPPRESS_MS
        val elapsed = now - lastVolumeWriteMs
        if (elapsed >= SLIDER_WRITE_INTERVAL_MS) {
            volumeWriteTask?.let { sliderWriteHandler.removeCallbacks(it) }
            volumeWriteTask = null
            pendingVolume = null
            lastVolumeWriteMs = now
            volumeWriteBgHandler.post { writeVolumeNow(module, am, clamped) }
            return
        }
        pendingVolume = clamped
        if (volumeWriteTask == null) {
            val task = Runnable {
                volumeWriteTask = null
                val latest = pendingVolume ?: return@Runnable
                pendingVolume = null
                lastVolumeWriteMs = android.os.SystemClock.uptimeMillis()
                volumeWriteBgHandler.post { writeVolumeNow(module, am, latest) }
            }
            volumeWriteTask = task
            sliderWriteHandler.postDelayed(task, SLIDER_WRITE_INTERVAL_MS - elapsed)
        }
    }

    private const val PROP_MEDIA_SESSIONS_LISTENER = "nevis.qs_style.media_sessions_listener"

    /** 亮度观察者：亮度是全局设置，任一时刻可能被外部调整；音量另走按需惰性监听链路。 */
    private fun ensureSliderObservers(module: YukiModule?, ctx: Context) {
        val appCtx = ctx.applicationContext ?: ctx
        val props = System.getProperties()
        if (brightnessObserver == null) {
            runCatching {
                (props.get(PROP_BRIGHTNESS_OBSERVER) as? ContentObserver)?.let {
                    appCtx.contentResolver.unregisterContentObserver(it)
                }
                props.remove(PROP_BRIGHTNESS_OBSERVER)
            }
            val handler = Handler(Looper.getMainLooper())
            val bObs = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = refreshBrightnessValue(appCtx)
            }
            // 只监听具体键而非 Settings.System 全子树，避免任意系统设置写入唤醒 Binder 读
            runCatching {
                val cr = appCtx.contentResolver
                cr.registerContentObserver(
                    Settings.System.getUriFor("screen_brightness_float"), false, bObs,
                )
                cr.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, bObs,
                )
                cr.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE), false, bObs,
                )
                props.put(PROP_BRIGHTNESS_OBSERVER, bObs)
                brightnessObserver = bObs
            }.onFailure {
                if (module != null) {
                    HookLog.w(module, TAG, "event=qs_style result=brightness_observer_fail err=$it")
                }
            }
        }
    }

    /**
     * 音量条独立监听链路：仅当音量卡已挂载且面板展开时注册，收起或移除即注销。
     * 首次绑定惰性取一次最新系统值；之后的变更由监听事件标脏、合并到下一帧按需读取。
     */
    private fun syncVolumeListener(module: YukiModule?, ctx: Context?) {
        if (!volumeCardMounted || !panelExpanded || ctx == null) {
            cancelVolumeRead()
            uninstallVolumeListener(ctx)
            return
        }
        val firstBind = volumeObserver == null || volumeReceiver == null
        if (firstBind) {
            installVolumeListener(module, ctx.applicationContext ?: ctx)
            applyVolumeFromSystem(ctx, force = false)
            volumeDirty = false
        }
    }

    private fun installVolumeListener(module: YukiModule?, appCtx: Context) {
        val props = System.getProperties()
        // 每次重建注销旧 ClassLoader 实例，避免热重载后只有旧单例 State 被更新
        runCatching {
            (props.get(PROP_VOLUME_OBSERVER) as? ContentObserver)?.let {
                appCtx.contentResolver.unregisterContentObserver(it)
            }
            (props.get(PROP_VOLUME_RECEIVER) as? android.content.BroadcastReceiver)?.let {
                appCtx.unregisterReceiver(it)
            }
            props.remove(PROP_VOLUME_OBSERVER)
            props.remove(PROP_VOLUME_RECEIVER)
        }
        val handler = Handler(Looper.getMainLooper())
        val obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = markVolumeDirty()
        }
        // 物理音量键 / 第三方 App 调音量的广播兜底
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = markVolumeDirty()
        }
        runCatching {
            appCtx.contentResolver.registerContentObserver(
                Settings.System.getUriFor("volume_music"), false, obs,
            )
            appCtx.registerReceiver(receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
            props.put(PROP_VOLUME_OBSERVER, obs)
            props.put(PROP_VOLUME_RECEIVER, receiver)
            volumeObserver = obs
            volumeReceiver = receiver
        }.onFailure {
            volumeObserver = null
            volumeReceiver = null
            if (module != null) {
                HookLog.w(module, TAG, "event=qs_style result=volume_listener_fail err=$it")
            }
        }
    }

    private fun uninstallVolumeListener(ctx: Context?) {
        if (volumeObserver == null && volumeReceiver == null) return
        val appCtx = ctx?.applicationContext ?: ctx
        val props = System.getProperties()
        if (appCtx != null) {
            runCatching {
                volumeObserver?.let { appCtx.contentResolver.unregisterContentObserver(it) }
                volumeReceiver?.let { appCtx.unregisterReceiver(it) }
            }
        }
        props.remove(PROP_VOLUME_OBSERVER)
        props.remove(PROP_VOLUME_RECEIVER)
        volumeObserver = null
        volumeReceiver = null
    }

    /** 监听回调不立即做 Binder 读，仅置脏并合并到下一帧惰性读取。 */
    private fun markVolumeDirty() {
        if (!volumeCardMounted || !panelExpanded) return
        volumeDirty = true
        scheduleVolumeRead()
    }

    private fun scheduleVolumeRead() {
        if (!volumeCardMounted || !panelExpanded || volumeReadScheduled) return
        volumeReadScheduled = true
        val task = Runnable {
            volumeReadScheduled = false
            volumeReadTask = null
            if (!volumeDirty || !volumeCardMounted || !panelExpanded) return@Runnable
            val ctx = tileContext
                ?: (lastQsPanelRef?.get() as? View)?.context
                ?: hostContext()
                ?: return@Runnable
            // 拖动 / 系统收敛窗口内保留乐观显示值，窗口结束再惰性补读
            if (android.os.SystemClock.uptimeMillis() < sliderActiveUntilMs) {
                scheduleVolumeReadAfterSuppress()
                return@Runnable
            }
            volumeDirty = false
            applyVolumeFromSystem(ctx, force = false)
        }
        volumeReadTask = task
        sliderWriteHandler.post(task)
    }

    private fun scheduleVolumeReadAfterSuppress() {
        if (volumeSuppressEndTask != null) return
        val delay = (sliderActiveUntilMs - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0L)
        val task = Runnable {
            volumeSuppressEndTask = null
            if (volumeDirty) scheduleVolumeRead()
        }
        volumeSuppressEndTask = task
        sliderWriteHandler.postDelayed(task, delay)
    }

    private fun cancelVolumeRead() {
        volumeReadTask?.let { sliderWriteHandler.removeCallbacks(it) }
        volumeReadTask = null
        volumeSuppressEndTask?.let { sliderWriteHandler.removeCallbacks(it) }
        volumeSuppressEndTask = null
        volumeReadScheduled = false
        volumeDirty = false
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

    /** 每次下拉重新展开时主动对齐亮度与媒体状态；音量按需惰性对齐，不主动 Binder 轮询。 */
    private fun refreshLiveStates(ctx: Context) {
        ensureSliderObservers(lastModule, ctx)
        refreshSliderValues(ctx)
        syncVolumeListener(lastModule, ctx)
        val msm = mediaSessionManager
            ?: (ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
                ?.also { mediaSessionManager = it }
        val sessions = runCatching { msm?.getActiveSessions(null) }.getOrNull().orEmpty()
        syncMediaController(ctx, sessions)
        // 每次从完全收起态重新下拉，强制所有原生 QSTile 读回真实系统状态：
        // 即便 ROM 原生 QSPanel 未处于 listening，也能借 refreshState 对齐 mState，
        // 避免自绘仍显示旧状态、点击时按旧 mState 反向切换。
        for ((spec, tile) in systemTiles) {
            refreshTileState(tile, spec)
        }
        // 与音量条首次绑定 applyVolumeFromSystem 同构：对齐后惰性读回一次最新状态
        markTileStateDirty()
    }

    private fun refreshSliderValues(ctx: Context) {
        // 滑块仍在拖动/系统同步收敛窗口内时不能用强制刷新覆盖乐观值，
        // 否则 ROM 量化回灌会把正在拖动的亮度拉回旧档位，表现为「抽搐」。
        val active = android.os.SystemClock.uptimeMillis() < sliderActiveUntilMs
        refreshBrightnessValue(ctx, force = !active)
        // 音量不再主动读取：仅消费监听链路上积累的脏标记，惰性读取一次
        if (volumeDirty) scheduleVolumeRead()
    }

    private fun refreshBrightnessValue(ctx: Context, force: Boolean = false) {
        // 拖动中跳过自身写入的回灌：本地乐观 State 已是最新值，省去每帧 Binder 读 + 重组
        val now = android.os.SystemClock.uptimeMillis()
        if (!force && now < sliderActiveUntilMs) return
        val b = readSystemBrightness(ctx)
        // ROM BrightnessSynchronizer 会把 screen_brightness_float 量化并经 screen_brightness
        // 回灌；与自身上次写入接近的偏差是回声而非外部变化，不回填显示值以免拖动后抽搐
        if (!force && lastWrittenBrightness >= 0f && abs(b - lastWrittenBrightness) < 0.02f) return
        if (abs(b - brightnessState.value) > 0.004f) brightnessState.value = b
    }

    /** 音量惰性读取唯一入口：系统音量是离散档位，自身写入的回声不拉回无极显示值。 */
    private fun applyVolumeFromSystem(ctx: Context, force: Boolean) {
        val v = readSystemVolume(ctx)
        val max = cachedAudioManager?.let { volumeMax(it) }?.coerceAtLeast(1) ?: 15
        if (!force && lastWrittenVolume >= 0 &&
            abs(v - lastWrittenVolume.toFloat() / max) < 0.01f
        ) return
        if (abs(v - volumeState.value) > 0.004f) volumeState.value = v
    }

    /** 媒体会话新增 / 切换 / 消失时重绑 controller 回调，并立即同步标题、歌手与播放态。 */
    private fun syncMediaController(ctx: Context, sessions: List<MediaController>) {
        val module = lastModule ?: return
        // 优先「播放中且已有元数据」的会话，避免播放中但 metadata 尚未就绪的会话
        // 抢占席位导致标题/封面迟迟不出现
        val controller = sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING && it.metadata != null
        }
            ?: sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.metadata != null }
            ?: sessions.firstOrNull()
        if (controller == null) {
            cancelArtRetry()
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
            cancelArtRetry()
            mediaCallback?.let { cb -> runCatching { mediaController?.unregisterCallback(cb) } }
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) =
                    refreshMedia(module, controller, forceArt = true)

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
                else -> if (action.startsWith("seek:")) {
                    action.substringAfter("seek:").toLongOrNull()?.let { target ->
                        tc.seekTo(target)
                        // 乐观更新本地进度，避免拖动松手后被 500ms 前的旧 playbackState 拉回
                        val cur = mediaProgressState.value
                        mediaProgressState.value = cur.copy(
                            positionMs = target.coerceIn(0L, cur.durationMs.coerceAtLeast(target)),
                        )
                    }
                }
            }
        }.onFailure { HookLog.w(module, TAG, "event=qs_style result=media_action_fail action=$action err=$it") }
    }

    // ------------------------------------------------------------ 系统 QSTile 链路（数据源 / 状态 / 点击）

    /** 沿类与接口继承链找 QSTile$Callback 接口，用于动态代理监听系统状态变化。 */
    private fun findCallbackClass(tile: Any): Class<*>? {
        // 优先精确锁定 QSTile$Callback：部分 ROM 磁贴子类自带同名 Callback 接口，
        // 若沿用「第一个名字含 Callback 的声明类」会挂错代理，导致 onStateChanged 永不送达。
        runCatching {
            var c: Class<*>? = tile.javaClass
            while (c != null && c != Any::class.java) {
                for (i in c.declaredClasses) {
                    if (i.isInterface && i.name == "com.android.systemui.plugins.qs.QSTile\$Callback") {
                        return i
                    }
                }
                for (i in c.interfaces) {
                    for (n in i.declaredClasses) {
                        if (n.isInterface && n.name == "com.android.systemui.plugins.qs.QSTile\$Callback") {
                            return n
                        }
                    }
                }
                c = c.superclass
            }
        }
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
     * ROM 中可能是多种包装：QSTileImpl$DrawableIcon / ResourceIcon（getDrawable(Context)）、
     * android.graphics.drawable.Icon（loadDrawable(Context)）、或自定义 Icon 子类；
     * 逐个尝试，任一成功即返回，彻底避免「图标获取不到 → 降级文字」。
     */
    private fun resolveIconDrawable(obj: Any?, ctx: Context): android.graphics.drawable.Drawable? {
        if (obj == null) return null
        if (obj is android.graphics.drawable.Drawable) return obj
        if (obj is android.graphics.drawable.Icon) {
            runCatching { obj.loadDrawable(ctx) }.getOrNull()?.let { return it }
        }
        // ① 常见 getDrawable(Context)
        runCatching {
            cachedFindMethod(obj.javaClass, "getDrawable", Context::class.java)
                ?.invoke(obj, ctx) as? android.graphics.drawable.Drawable
        }.getOrNull()?.let { return it }
        // ② 无参 getDrawable()
        runCatching {
            cachedFindMethod(obj.javaClass, "getDrawable")?.invoke(obj)
                as? android.graphics.drawable.Drawable
        }.getOrNull()?.let { return it }
        // ③ Icon.loadDrawable(Context)（部分 ROM Icon 包装未继承 android.graphics.drawable.Icon）
        runCatching {
            cachedFindMethod(obj.javaClass, "loadDrawable", Context::class.java)
                ?.invoke(obj, ctx) as? android.graphics.drawable.Drawable
        }.getOrNull()?.let { return it }
        // ④ 带附加布尔/整形参数的 getDrawable 重载（AOSP QSTileImpl$ResourceIcon 变体）
        for (m in runCatching { obj.javaClass.methods }.getOrDefault(emptyArray())) {
            if (m.name != "getDrawable") continue
            val d = runCatching {
                when {
                    m.parameterTypes.contentEquals(arrayOf(Context::class.java, Boolean::class.javaPrimitiveType)) ->
                        m.invoke(obj, ctx, false)
                    m.parameterTypes.contentEquals(arrayOf(Context::class.java, Int::class.javaPrimitiveType)) ->
                        m.invoke(obj, ctx, 0)
                    else -> null
                } as? android.graphics.drawable.Drawable
            }.getOrNull()
            if (d != null) return d
        }
        // ⑤ ResourceIcon 仅保存 mResId 时，直接用宿主 Context 解析资源
        runCatching {
            cachedFindField(obj.javaClass, "mResId")?.getInt(obj)?.takeIf { it != 0 }
                ?.let { ctx.getDrawable(it) }
        }.getOrNull()?.let { return it }
        return null
    }

    /** 与 ROM WifiTile / BluetoothTile / HotspotTile 的 transient enabling 集合一致。 */
    private val transientEnablingSpecs = setOf("wifi", "bluetooth", "hotspot")
    private const val TRANSIENT_ENABLING_WINDOW_MS = 6000L

    private fun isTransientEnabling(spec: String): Boolean =
        spec in transientEnablingSpecs &&
            (transientEnablingUntil[spec] ?: 0L) > android.os.SystemClock.elapsedRealtime()

    /** ROM `QSTileImpl.ARG_SHOW_TRANSIENT_ENABLING` 静态哨兵对象。 */
    private fun transientEnablingArg(): Any? = runCatching {
        findFieldDeep(
            Class.forName("com.android.systemui.qs.tileimpl.QSTileImpl"),
            "ARG_SHOW_TRANSIENT_ENABLING",
        )?.get(null)
    }.getOrNull()

    /**
     * 刷新 QSTile 状态：处于「正在开启」过渡窗口时，使用 ROM 官方的
     * `refreshState(ARG_SHOW_TRANSIENT_ENABLING)`，而不是无参 `refreshState()`，
     * 避免广播兜底 / 延迟刷新把 ACTIVE 过渡态冲回 INACTIVE 造成闪一下未启用。
     */
    private fun refreshTileState(tile: Any, spec: String) {
        val plain = cachedFindMethod(tile.javaClass, "refreshState")
        if (plain == null || !isTransientEnabling(spec)) {
            runCatching { plain?.invoke(tile) }
            return
        }
        val arg = transientEnablingArg()
        if (arg == null) {
            runCatching { plain.invoke(tile) }
            return
        }
        val withArg = runCatching {
            cachedFindMethod(tile.javaClass, "refreshState", Any::class.java)?.invoke(tile, arg)
        }
        if (withArg.isFailure || withArg.getOrNull() == null) {
            runCatching { plain.invoke(tile, arg) }
        }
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
        // QSTile.State.secondaryLabel：Onyx「保持亮屏」CaffeineTile 开启时写入
        // formatValueWithRemainingTime() 的倒计时（"MM:SS" 或 "∞"），关闭时为 null；
        // 其 CountDownTimer 每秒调用 refreshState() → onStateChanged，倒计时自动逐秒刷新。
        val secondaryLabel = runCatching {
            cachedFindField(state.javaClass, "secondaryLabel")?.get(state) as? CharSequence
        }.getOrNull()?.toString()?.trim().orEmpty()
        // 图标可能由异步 handleUpdateState / refreshState 回填并替换 state 实例，
        // 因此从最新 getState() 逐次尝试 icon → iconSupplier，仍未就绪才用 ServiceInfo 兜底。
        fun iconFromState(st: Any): android.graphics.drawable.Drawable? {
            // ① 原生 state.icon（DrawableIcon / ResourceIcon / framework Icon 包装）
            val iconObj = runCatching { cachedFindField(st.javaClass, "icon")?.get(st) }.getOrNull()
            resolveIconDrawable(iconObj, ctx)?.let { return it }
            // ② ROM CustomTile.handleUpdateState 实证：第三方 TileService 图标放在
            //    QSTile.State.iconSupplier (Supplier<QSTile.Icon>)，state.icon 恒为 null。
            val supplier = runCatching {
                cachedFindField(st.javaClass, "iconSupplier")?.get(st)
            }.getOrNull()
            val supplied = runCatching {
                when (supplier) {
                    is java.util.function.Supplier<*> -> supplier.get()
                    else -> supplier?.let { cachedFindMethod(it.javaClass, "get")?.invoke(it) }
                }
            }.getOrNull()
            return resolveIconDrawable(supplied, ctx)
        }
        var drawable = iconFromState(state)
        if (drawable == null) {
            // 异步回调已把新 state 写回 tile，重新读取一次可拿到刚就绪的图标
            val fresh = runCatching { cachedFindMethod(tile.javaClass, "getState")?.invoke(tile) }.getOrNull()
            if (fresh != null && fresh !== state) drawable = iconFromState(fresh)
        }
        // ③ 兜底：probeAllTiles 从 ServiceInfo 读取的第三方应用图标
        drawable = drawable ?: probedIconOverrides[spec]
        // 「正在开启」过渡态与 ROM 官方一致直接显示为开启（ACTIVE），不闪未启用
        val transient = isTransientEnabling(spec)
        return QSStyleTileData(
            spec = spec,
            label = label,
            active = st == 2 || transient,
            disabled = st == 0 && !transient,
            icon = drawable,
            secondaryLabel = secondaryLabel,
        )
    }

    /**
     * 实机渲染严格按 layoutState 中用户编辑后的顺序与子集展示：
     * systemTiles / probedTiles 提供真实 QSTile 实例与完整候选池，但**不再自动补齐**
     * 未加入布局的 spec——否则控制中心内「× 删除」后磁贴会立刻重新出现。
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
        val wanted = layoutState.value.split(",")
            .map { it.trim().substringBefore(":").trim() }
            .map { SPEC_ALIASES[it] ?: it }
            .distinct()
            .filter { it.isNotBlank() && it !in NevisConfig.QS_SPECIAL_SPECS }
        // ① 候选项来自 probedTiles（probeAllTiles 已 createTile + setTileSpec + 绑定监听），
        //    用户点击加入布局后直接纳入 systemTiles，确保立刻出现在磁贴列表且点击/长按可走原生通道。
        //    此前只认 systemTiles，导致候选点击后 layout 已更新但列表里没有该磁贴。
        var added = false
        for (spec in wanted) {
            if (spec in systemTiles) continue
            val probed = probedTiles[spec] ?: continue
            if (readTileSpec(probed) == null) continue
            systemTiles[spec] = probed
            added = true
        }
        // ② 仍缺失的（ROM 支持但未加入、probe 未覆盖）才按需 createTile。
        val missing = wanted.filter { it !in systemTiles }
        if (missing.isNotEmpty()) {
            val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
            val host = panel?.let { p ->
                runCatching { findMethod(p.javaClass, "getHost")?.invoke(p) }.getOrNull()
            }
            val createTile = host?.let { findMethod(it.javaClass, "createTile", String::class.java) }
            if (host != null && createTile != null) {
                for (spec in missing) {
                    val tile = runCatching { createTile.invoke(host, spec) }.getOrNull() ?: continue
                    // 与 probeAllTiles 同源：显式 setTileSpec + 绑定监听 + 刷新状态，
                    // 否则 readTileSpec 可能为空、状态与图标也不就绪。
                    runCatching {
                        cachedFindMethod(tile.javaClass, "setTileSpec", String::class.java)
                            ?.invoke(tile, spec)
                        cachedFindMethod(
                            tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                        )?.invoke(tile, probeListeningKey, true)
                        refreshTileState(tile, spec)
                    }
                    if (readTileSpec(tile) == null) continue
                    systemTiles[spec] = tile
                    probedTiles[spec] = tile
                    added = true
                }
            }
        }
        if (added) syncSystemTiles(module, ArrayList<Any>(systemTiles.values), ctx)
        // 严格按用户布局展示，不自动补齐 systemTiles 中未加入布局的项（删除后保持隐藏）
        val ordered = wanted.filter { it in systemTiles }.take(64)
        val prev = tileStates.value
        val prevById = prev.associateBy { it.spec }
        val data = ordered.mapNotNull { spec ->
            systemTiles[spec]?.let { tile ->
                val next = readTileState(tile, spec, ctx) ?: return@let null
                // 复用未变化项实例：状态切换期间通常只有被点击的 1 个磁贴变化，
                // 其余磁贴的 data 引用保持不变，Compose 跳过整表重组，
                // 220ms 渐变 / G2 圆角弹簧 / 共享元素整理动画不再被逐次回调打断。
                val old = prevById[spec]
                if (old != null &&
                    old.label == next.label &&
                    old.active == next.active &&
                    old.disabled == next.disabled &&
                    old.secondaryLabel == next.secondaryLabel &&
                    old.icon === next.icon
                ) old else next
            }
        }
        if (data.size != prev.size || data.indices.any { data[it] != prev[it] }) {
            tileStates.value = data
        }
        // 保持亮屏开启/关闭/倒计时变化时立即启停兜底轮询，不必等下一帧 updateShade
        if (panelExpanded && data.any { it.spec == "caffeine" && it.active }) {
            scheduleCaffeineCountdownTick()
        } else {
            cancelCaffeineCountdownTick()
        }
        // 仅对用户主动点击且真正发生「开 ↔ 关」翻转的磁贴弹出状态栏文字提示。
        // 多状态磁贴（勿扰/响铃模式等）只关注 active 的开关变化，不提示中间子状态。
        if (pendingTileClicks.isNotEmpty()) {
            val nowMs = android.os.SystemClock.elapsedRealtime()
            val prevBySpec = prev.associateBy { it.spec }
            for (next in data) {
                val clickedAt = pendingTileClicks[next.spec] ?: continue
                if (nowMs - clickedAt > 2500L) {
                    pendingTileClicks.remove(next.spec)
                    continue
                }
                val old = prevBySpec[next.spec] ?: continue
                if (old.active == next.active) continue
                pendingTileClicks.remove(next.spec)
                val name = old.label.takeIf { it.isNotBlank() } ?: next.label
                val stateText = if (next.active) "开" else "关"
                statusHintState.value = QsTileStatusHint("$name $stateText", ++statusHintToken)
            }
        }
        syncHostStrings()
    }

    private var lastHostStringsKey: String? = null

    /** 轻量读取 QSTile 真实标签，不解析图标。 */
    private fun readTileLabel(tile: Any, spec: String): String? =
        runCatching {
            cachedFindMethod(tile.javaClass, "getState")?.invoke(tile)?.let { st ->
                cachedFindField(st.javaClass, "label")?.get(st) as? CharSequence
            }?.toString()?.takeIf { it.isNotEmpty() }
        }.getOrNull()

    /**
     * 控制中心编辑态与 App 设置页共用的候选口径：
     * 当前 layout ∪ probedTiles ∪ systemTiles ∪ 探测到的图标/标签覆盖。
     * 此前控制中心漏了 [probedLabelOverrides]，当 createTile 失败但 PackageManager
     * 已读到第三方入口标签时，App 能看到而控制中心看不到。
     */
    private fun candidateSpecs(): List<String> {
        val layoutSpecs = layoutState.value.split(",")
            .map { it.trim().substringBefore(":").trim() }
            .map { SPEC_ALIASES[it] ?: it }
            .filter { it.isNotEmpty() }
        // 内置 2×2 功能卡纳入候选项：默认布局已启用，移除后可从候选区加回
        return (NevisConfig.QS_SPECIAL_SPECS.toList() +
            layoutSpecs +
            probedTiles.keys +
            systemTiles.keys +
            probedIconOverrides.keys +
            probedLabelOverrides.keys).distinct()
    }

    /**
     * 宿主控制中心编辑态的候选池与标签：与推给 App 的候选同源
     * （[candidateSpecs]），只在候选集合或布局变化时重建，避免每次磁贴状态回调都做反射。
     */
    private fun syncHostStrings() {
        val ctx = tileContext
            ?: (lastQsPanelRef?.get() as? View)?.context
            ?: hostContext()
            ?: return
        val all = LinkedHashMap<String, Any>()
        all.putAll(probedTiles)
        all.putAll(systemTiles)
        val specs = candidateSpecs()
        // 候选磁贴与已加入磁贴同源取真实 QSTile 图标 → 32×32 Bitmap，
        // 供编辑态候选区 previewIcon 显示；异步 state 就绪后图标集合变化会再同步一次。
        val prevIcons = stringsState.value?.tileIcons.orEmpty()
        val icons = LinkedHashMap<String, Bitmap>()
        for (spec in specs) {
            if (spec in NevisConfig.QS_SPECIAL_SPECS) continue
            val drw = runCatching { all[spec]?.let { readTileState(it, spec, ctx)?.icon } }.getOrNull()
                ?: probedIconOverrides[spec]
                ?: tileStates.value.firstOrNull { it.spec == spec }?.icon
            val bmp = drawableToBitmap(drw)
            if (bmp != null && bmp.width > 1 && bmp.height > 1) icons[spec] = bmp
            else prevIcons[spec]?.let { icons[spec] = it }
        }
        val key = specs.joinToString("\u0001") + "\u0002" +
            icons.keys.joinToString("\u0001") + "\u0003" +
            probedLabelOverrides.entries.joinToString("\u0001") { "${it.key}=${it.value}" }
        if (key == lastHostStringsKey && stringsState.value != null) return
        lastHostStringsKey = key
        val base = systemStrings(ctx)
        val labels = LinkedHashMap(base.tileLabels)
        val prev = stringsState.value?.tileLabels.orEmpty()
        for (spec in specs) {
            val label = all[spec]?.let { readTileLabel(it, spec) }
            labels[spec] = label
                ?: probedLabelOverrides[spec]
                ?: base.tileLabels[spec]
                ?: prev[spec]
                ?: spec
        }
        stringsState.value = base.copy(
            tileLabels = labels,
            tileIcons = icons,
            availableTileIds = specs,
        )
    }

    /** 从 QSPanel#setTiles / QSTileHost#getTiles() 同步系统真实 tile 列表并注册状态回调。 */
    private fun syncSystemTiles(module: YukiModule, tiles: Collection<*>, context: Context) {
        lastHookModule = module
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
        // QSTile 实例被 ROM 重建时，旧实例仍持有 PANEL_LISTENING_KEY；
        // 清掉旧监听记录，让 ensureVisibleTilesListening 给新实例重新注册并保持真实状态同步。
        for (spec in customListeningSpecs.toList()) {
            if (previous[spec] !== next[spec]) {
                previous[spec]?.let { oldTile ->
                    runCatching {
                        cachedFindMethod(
                            oldTile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                        )?.invoke(oldTile, PANEL_LISTENING_KEY, false)
                    }
                }
                customListeningSpecs -= spec
            }
        }
        for ((spec, tile) in next) {
            if (!instancesChanged && tileCallbacks.containsKey(spec)) continue
            val cbCls = findCallbackClass(tile) ?: continue
            val proxy = java.lang.reflect.Proxy.newProxyInstance(
                cbCls.classLoader,
                arrayOf(cbCls),
                java.lang.reflect.InvocationHandler { _, method, _ ->
                    if (method.name == "onStateChanged") {
                        lastHookModule = module
                        // 与音量条 markVolumeDirty 同构：只标脏，由 QsFrameCoalescer
                        // 合并到下一帧在主线程惰性读回真实状态。无论回调来自主线程或
                        // QSTileImpl 的 BG_LOOPER，都不会跨线程写 Compose State，
                        // 多磁贴同帧回调也只触发一次全表刷新。
                        markTileStateDirty()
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
        // 新实例一诞生就持续监听并读回真实状态，不等面板展开：
        // 与音量条 ContentObserver 的首次绑定 applyVolumeFromSystem 同构。
        ensureTileStateReceiver(module, context)
        ensureVisibleTilesListening()
        if (specsChanged || instancesChanged || tileStates.value.isEmpty()) {
            refreshTileStates(module)
            pushTilesToApp(module, context)
            HookLog.i(module, TAG, "event=qs_style result=tiles_sync count=${systemTiles.size} shown=${tileStates.value.size}")
        }
        // QSPanel 捕获 / setTiles 到达时才真正拿到宿主上下文：
        // 若此前 attach 阶段的探测因无 Context 被跳过，这里补调度，避免候选图标链路失效。
        scheduleProbe(module, context)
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
            // 按固有比例等比居中到 32×32：非正方形图标（Wi-Fi / 信号 / 第三方宽扁图标）
            // 在编辑页小磁贴与候选列表里不再被压扁
            val iw = copy.intrinsicWidth
            val ih = copy.intrinsicHeight
            val proportional = iw > 0 && ih > 0
            val s = if (proportional) minOf(size.toFloat() / iw, size.toFloat() / ih) else 1f
            val dw = if (proportional) (iw * s).roundToInt().coerceAtLeast(1) else size
            val dh = if (proportional) (ih * s).roundToInt().coerceAtLeast(1) else size
            val left = (size - dw) / 2
            val top = (size - dh) / 2
            copy.setBounds(left, top, left + dw, top + dh)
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
        // 探测结果/补推同时刷新控制中心编辑态候选池：
        // 此前只推 App，若宿主编辑态尚未走过 refreshTileStates，就会少部分候选。
        syncHostStrings()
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
     * 持续监听所有已发现的 QSTile（与音量条 ContentObserver 同生命周期：挂载期间常驻，
     * 不随面板收起释放）。自绘面板覆盖原生 QSPanel 后，原生面板未必处于 listening：
     * BluetoothTile 等在外部（设置 / 快捷开关 / 语音助手）改变硬件状态时不会 refreshState，
     * 自绘显示旧状态，点击又按过时的 mState 反向切换。用独立 PANEL_LISTENING_KEY
     * 持续保持 listening，QSTileImpl 的 lifecycle 常驻 RESUMED，BluetoothController 等
     * 回调随即经 onStateChanged → [markTileStateDirty] 刷新自绘；第三方 TileService
     * 也始终保持绑定，点击不会被静默吞掉。
     */
    private fun ensureVisibleTilesListening() {
        customReleaseTask?.let { sliderWriteHandler.removeCallbacks(it) }
        customReleaseTask = null
        if (systemTiles.isEmpty()) return
        for ((spec, tile) in systemTiles) {
            if (spec !in customListeningSpecs) {
                runCatching {
                    cachedFindMethod(
                        tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                    )?.invoke(tile, PANEL_LISTENING_KEY, true)
                    refreshTileState(tile, spec)
                }
                customListeningSpecs += spec
                markTileStateDirty()
            }
        }
        if (customListeningSpecs.any { it !in systemTiles }) {
            customListeningSpecs.retainAll { it in systemTiles }
        }
        // 保持亮屏倒计时：面板展开且 caffeine 处于开启态时每秒兜底对齐真实剩余时间
        if (panelExpanded && tileStates.value.any { it.spec == "caffeine" && it.active }) {
            scheduleCaffeineCountdownTick()
        } else {
            cancelCaffeineCountdownTick()
        }
    }

    /**
     * 磁贴状态脏标记 + 合帧惰性读回：与音量条 [markVolumeDirty] / [scheduleVolumeRead] 同构。
     * QSTile$Callback.onStateChanged 可能来自 BG_LOOPER，也可能同帧连续送达多个磁贴；
     * 这里只置脏并合并到下一帧主线程执行一次 refreshTileStates，避免重复全表反射读与
     * 跨线程写 Compose State。
     */
    private fun markTileStateDirty() {
        if (!refreshPending.compareAndSet(false, true)) return
        QsFrameCoalescer.post("qs_tile_state_refresh") {
            refreshPending.set(false)
            (lastHookModule ?: lastModule)?.let { m ->
                runCatching { refreshTileStates(m) }
                    .onFailure { HookLog.w(m, TAG, "event=qs_style result=tile_state_refresh_fail err=$it") }
            }
        }
    }

    /**
     * 与音量条 [installVolumeListener] 同构的外部状态广播兜底：
     * 蓝牙 / Wi-Fi / 飞行模式 / 电话状态在控制中心之外被改变时，即便 ROM 磁贴
     * controller 漏发 onStateChanged，这些低频广播也能主动 refreshState + 标脏读回，
     * 保证自绘状态与系统始终一致、点击不再按过时 mState 反向切换。
     */
    private fun ensureTileStateReceiver(module: YukiModule?, ctx: Context?) {
        if (tileStateReceiver != null || ctx == null) return
        val appCtx = ctx.applicationContext ?: ctx
        val props = System.getProperties()
        runCatching {
            (props.get(PROP_TILE_STATE_RECEIVER) as? android.content.BroadcastReceiver)?.let {
                appCtx.unregisterReceiver(it)
            }
            props.remove(PROP_TILE_STATE_RECEIVER)
        }
        val filter = IntentFilter().apply {
            addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                for ((spec, tile) in systemTiles) {
                    refreshTileState(tile, spec)
                }
                markTileStateDirty()
            }
        }
        runCatching {
            appCtx.registerReceiver(receiver, filter)
            tileStateReceiver = receiver
            props.put(PROP_TILE_STATE_RECEIVER, receiver)
        }.onFailure {
            tileStateReceiver = null
            if (module != null) {
                HookLog.w(module, TAG, "event=qs_style result=tile_state_receiver_fail err=$it")
            }
        }
    }

    private fun releaseTileStateReceiver(ctx: Context?) {
        val appCtx = ctx?.applicationContext ?: ctx ?: return
        val props = System.getProperties()
        runCatching {
            tileStateReceiver?.let { appCtx.unregisterReceiver(it) }
            (props.get(PROP_TILE_STATE_RECEIVER) as? android.content.BroadcastReceiver)?.let {
                appCtx.unregisterReceiver(it)
            }
        }
        props.remove(PROP_TILE_STATE_RECEIVER)
        tileStateReceiver = null
    }

    /**
     * 保持亮屏 (CaffeineTile) 倒计时兜底刷新。
     * 系统 CountDownTimer 每秒 onTick → refreshState() → onStateChanged 已能逐秒更新
     * secondaryLabel，但回调未送达或 tile 实例切换时倒计时会停住；这里在面板展开期间
     * 每秒主动对齐一次真实状态并读回 getState()，确保倒计时始终与系统同步。
     */
    private fun scheduleCaffeineCountdownTick() {
        if (caffeineCountdownTask != null) return
        val task = object : Runnable {
            override fun run() {
                if (!panelExpanded || overlays.isEmpty() ||
                    tileStates.value.none { it.spec == "caffeine" && it.active }
                ) {
                    caffeineCountdownTask = null
                    return
                }
                val tile = systemTiles["caffeine"] ?: run {
                    caffeineCountdownTask = null
                    return
                }
                runCatching { cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile) }
                // refreshState 投递到 BG_LOOPER 异步处理，稍后读回最新 secondaryLabel，
                // 再排下一秒；若期间已取消或被新任务替换则不叠加定时任务
                sliderWriteHandler.postDelayed({
                    if (panelExpanded) lastHookModule?.let { refreshTileStates(it) }
                    if (caffeineCountdownTask === this) {
                        sliderWriteHandler.postDelayed(this, 1000L)
                    }
                }, 60L)
            }
        }
        caffeineCountdownTask = task
        sliderWriteHandler.postDelayed(task, 1000L)
    }

    private fun cancelCaffeineCountdownTick() {
        caffeineCountdownTask?.let { sliderWriteHandler.removeCallbacks(it) }
        caffeineCountdownTask = null
    }

    /** 仅在自绘覆盖层彻底卸载时释放磁贴监听交还 ROM；面板收起期间保持持续监听。 */
    private fun releaseCustomTilesListening() {
        customReleaseTask?.let { sliderWriteHandler.removeCallbacks(it) }
        customReleaseTask = null
        if (customListeningSpecs.isEmpty()) return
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

    /** 点击 / 长按直接走 ROM 原生 QSTile.click() / longClick() 通道，并同步真实状态。 */
    private fun invokeTile(module: YukiModule, spec: String, methodName: String) {
        val tile = systemTiles[spec] ?: return
        if (methodName == "click") {
            pendingTileClicks[spec] = android.os.SystemClock.elapsedRealtime()
            // 部分系统磁贴点击动作本身就是打开详细菜单，不经过 openTileDetail()；
            // 点击前先写入自绘磁贴锚点，确保这类详情卡片也有正确起点。
            customAnchorFor(spec)?.let { QsTileDetailCardHooks.provideCustomAnchor(it) }
            if (spec in transientEnablingSpecs) {
                // 以用户点击时看到的当前激活态判断这次是「开启」还是「关闭」：
                // 仅开启时进入 ROM 同口径 transient enabling 窗口；关闭时立即退出。
                val ctx = tileContext ?: hostContext() ?: (tile as? View)?.context
                val beforeActive = tileStates.value.firstOrNull { it.spec == spec }?.active
                    ?: ctx?.let { readTileState(tile, spec, it)?.active }
                if (beforeActive == true) {
                    transientEnablingUntil.remove(spec)
                } else {
                    transientEnablingUntil[spec] =
                        android.os.SystemClock.elapsedRealtime() + TRANSIENT_ENABLING_WINDOW_MS
                }
            }
        }
        val m = cachedFindMethod(tile.javaClass, methodName)
        if (m == null) {
            HookLog.w(module, TAG, "event=qs_style result=tile_method_missing spec=$spec method=$methodName")
            return
        }
        if (methodName == "click" && spec.startsWith("custom(")) {
            // CustomTile#handleClick 首行在 mTile.state == STATE_UNAVAILABLE(0) 时直接 return，
            // 末尾还需要 mService 已绑定；服务绑定异步，未就绪时等待后再投递点击。
            ensureVisibleTilesListening()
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
                    // 同 click 前对齐：先刷新真实状态再投递点击，服务绑定完成后也不反向切换
                    runCatching { cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile) }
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
        if (methodName == "click") {
            // QSTileImpl#refreshState() 与 #click() 都向同一个 mHandler 投递消息（msg 5 / msg 2），
            // 先入队的 refreshState 保证 handleUpdateState 先把 mState 对齐真实系统状态，
            // 随后的 handleClick 才不会基于过时状态做反向切换（如蓝牙已开却把它关掉）。
            runCatching { cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile) }
        }
        val ok = runCatching { m.invoke(tile) }
            .onFailure { HookLog.w(module, TAG, "event=qs_style result=tile_$methodName fail spec=$spec err=$it") }
            .isSuccess
        // 第三方磁贴长按的兜底：原生 longClick 不可用时直接拉起该包主 Activity，
        // 再失败则落到应用详情页，保证长按总能打开相应的 Activity。
        if (!ok && methodName == "longClick" && spec.startsWith("custom(")) {
            launchCustomTileActivity(module, spec)
        }
        // QSTileImpl#click() 经 handler 异步投递 handleClick()；正常由
        // QSTile$Callback.onStateChanged 刷新，这里补一次延迟读回兜底。
        // 刷新走 refreshTileState()：「正在开启」窗口内沿用 ROM 的 transient 参数，
        // 绝不用无参 refreshState() 把 ACTIVE 冲回 INACTIVE。
        if (methodName == "click") scheduleTileStateRefresh(module, tile)
    }

    private fun launchCustomTileActivity(module: YukiModule, spec: String) {
        val ctx = hostContext()?.applicationContext ?: return
        val cn = runCatching {
            android.content.ComponentName.unflattenFromString(
                spec.removePrefix("custom(").removeSuffix(")"),
            )
        }.getOrNull()
        val pkg = cn?.packageName ?: return
        val candidates = listOfNotNull(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.parse("package:$pkg")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        for (intent in candidates) {
            val err = runCatching { ctx.startActivity(intent) }.exceptionOrNull()
            if (err == null) {
                HookLog.d(module, TAG, "event=qs_style result=custom_tile_activity_open pkg=$pkg")
                return
            }
        }
        HookLog.w(module, TAG, "event=qs_style result=custom_tile_activity_fail spec=$spec")
    }

    private fun scheduleTileStateRefresh(module: YukiModule, tile: Any) {
        val task = Runnable {
            val spec = readTileSpec(tile)
            if (spec != null) refreshTileState(tile, spec)
            refreshTileStates(module)
        }
        val root = overlays.values.firstOrNull()?.root
        if (root != null) root.postDelayed(task, 180L)
        else sliderWriteHandler.postDelayed(task, 180L)
    }

    /** QSTileImpl#getDetailAdapter() 非 null 才有详细菜单（WLAN / 蓝牙 / 勿扰等）。 */
    private fun hasTileDetailAdapter(spec: String): Boolean {
        val tile = systemTiles[spec] ?: return false
        return runCatching {
            cachedFindMethod(tile.javaClass, "getDetailAdapter")?.invoke(tile) != null
        }.getOrDefault(false)
    }

    /**
     * 长按磁贴：有 DetailAdapter 的磁贴（如蓝牙、Wi-Fi）必须走 ROM 原生
     * `QSPanel#openDetails(spec)` → `showDetailAdapter` → `QSDetail#handleShowingDetail`，
     * 才会触发「磁贴详细卡片」浮层；`QSTileImpl#longClick()` 在 OnyxUI 上只会
     * `postStartActivityDismissingKeyguard(getLongClickIntent())` 打开设置页，不出详情菜单。
     * 无详情适配器 / 面板不可用时回退原生长按。
     */
    /**
     * 自绘磁贴的实时屏幕矩形：
     * tileBounds 缓存的是相对 ComposeView 根的布局坐标（boundsInRoot），不含任何 View 层变换；
     * 这里实时补齐两段变换，使滚动 / 展开 / 超限回弹期间的起点仍然准确：
     *  1) ComposeView 的屏幕位置：AOSP 11 transformFromViewToWindowSpace() 已同时应用
     *     祖先 translation/scroll 与 ComposeView 自身 matrix（COUI 严格弹簧的超限位移）；
     *  2) 由于 getLocationOnScreen() 的 (0,0) 已带自身 matrix 平移，映射局部点时
     *     必须先扣除该平移、再对局部点施加完整 matrix，否则弹簧位移会被双算。
     * 注意切勿改用 boundsInWindow()：它已含 View 层变换，叠加后会重复计入祖先位移。
     */
    private fun customAnchorFor(spec: String): android.graphics.Rect? {
        val local = tileBounds[spec] ?: return null
        val cur = overlays.values.firstOrNull() ?: return null
        val cv = cur.composeView
        val loc = IntArray(2)
        cv.getLocationOnScreen(loc)
        var ox = loc[0].toFloat()
        var oy = loc[1].toFloat()
        val pts = floatArrayOf(
            local.left.toFloat(), local.top.toFloat(),
            local.right.toFloat(), local.bottom.toFloat(),
        )
        val m = cv.matrix
        if (!m.isIdentity) {
            val v = FloatArray(9)
            m.getValues(v)
            ox -= v[2]
            oy -= v[5]
            m.mapPoints(pts)
        }
        return android.graphics.Rect(
            (pts[0] + ox).toInt(), (pts[1] + oy).toInt(),
            (pts[2] + ox).toInt(), (pts[3] + oy).toInt(),
        )
    }

    /**
     * 详情卡片打开时的锚点反查：按 DetailAdapter 对象恒等找到对应 QSTile spec，
     * 覆盖「点击动作本身就是打开详细菜单」而绕过自绘 openTileDetail() 的系统磁贴。
     */
    private fun resolveDetailAnchor(adapter: Any): android.graphics.Rect? {
        val spec = systemTiles.entries.firstOrNull { (_, tile) ->
            runCatching {
                cachedFindMethod(tile.javaClass, "getDetailAdapter")?.invoke(tile) === adapter
            }.getOrDefault(false)
        }?.key ?: return null
        return customAnchorFor(spec)
    }

    private fun openTileDetail(module: YukiModule, spec: String) {
        // 无论后续走 QSPanel#openDetails 还是回退 QSTile#longClick（showDetailAdapter），
        // 都先提供自绘磁贴的实时屏幕矩形，避免特殊磁贴落到 ROM 的 (x=width/2, y=0) 兜底起点。
        val anchor = customAnchorFor(spec)
        QsTileDetailCardHooks.provideCustomAnchor(anchor)
        // 第三方 TileService（custom(pkg/.Cls)）没有 DetailAdapter：
        // QSPanel#openDetails(spec) 只会把 null 交给 showDetailAdapter，不会打开任何 Activity；
        // 必须直接走 ROM 原生 QSTileImpl#longClick()，由 CustomTile#getLongClickIntent()
        // 投递 QS_TILE_PREFERENCES（或回退应用详情页）并拉起对应 Activity。
        if (spec.startsWith("custom(")) {
            invokeTile(module, spec, "longClick")
            return
        }
        // 无 DetailAdapter 的磁贴：QSPanel#openDetails(spec) 对 null adapter 静默返回，
        // 必须直接走 ROM 原生 QSTileImpl#longClick() 的长按打开行为（getLongClickIntent）。
        if (!hasTileDetailAdapter(spec)) {
            invokeTile(module, spec, "longClick")
            return
        }
        val panel = lastQsPanelRef?.get()
        if (panel != null) {
            val open = findMethod(panel.javaClass, "openDetails", java.lang.String::class.java)
            if (open != null) {
                val err = runCatching { open.invoke(panel, spec) }.exceptionOrNull()
                if (err == null) {
                    // 自绘详情路径绕过了 QSTileImpl#longClick()，补上 ROM 同口径长按震动
                    vibrateTileLongPress(module, spec)
                    HookLog.d(module, TAG, "event=qs_style result=detail_open spec=$spec anchor=$anchor")
                    return
                }
                HookLog.w(module, TAG, "event=qs_style result=detail_open_fail spec=$spec err=$err")
            }
        }
        // 回退原生 longClick 自带 QSTileImpl#vibrateTile(100)，无需重复震动
        invokeTile(module, spec, "longClick")
    }

    /**
     * 复刻 ROM `QSTileImpl#vibrateTile(0x64)`（smali 2077-2131）：
     * 优先直接调用存活 QSTile 的原生方法，失败时按相同语义手动震动：
     * `Settings.System["quick_settings_vibrate"] == 1` 且 `Vibrator.hasVibrator()`
     * 时播放 100ms / DEFAULT_AMPLITUDE 的一次性震动。
     */
    private fun vibrateTileLongPress(module: YukiModule, spec: String) {
        val tile = systemTiles[spec]
        if (tile != null) {
            val m = cachedFindMethod(tile.javaClass, "vibrateTile", Integer.TYPE)
            if (m != null && runCatching { m.invoke(tile, 100) }.isSuccess) return
        }
        val ctx = hostContext() ?: return
        val enabled = runCatching {
            // Settings.System.getIntForUser 是隐藏 API，与 ROM smali 一样反射调用
            val m = findMethod(
                android.provider.Settings.System::class.java, "getIntForUser",
                android.content.ContentResolver::class.java, java.lang.String::class.java,
                Integer.TYPE, Integer.TYPE,
            )
            (m?.invoke(null, ctx.contentResolver, "quick_settings_vibrate", 0, -2) as? Int) == 1
        }.getOrDefault(false)
        if (!enabled) return
        val vib = runCatching {
            ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        }.getOrNull() ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            vib.vibrate(
                android.os.VibrationEffect.createOneShot(
                    100L, android.os.VibrationEffect.DEFAULT_AMPLITUDE,
                ),
            )
        }.onFailure { HookLog.d(module, TAG, "event=qs_style result=vibrate_fail err=$it") }
    }

    // ------------------------------------------------------------ 挂载 / 更新 / 撤出

    /**
     * QS 专属展开进度：smali 实证 `getQsExpansionFraction()` =
     * `(mQsExpansionHeight - mQsMinExpansionHeight) / (mQsMaxExpansionHeight - mQsMinExpansionHeight)`。
     * 逐帧路径直接读三个字段，避免每帧一次 Java 反射方法调用与装箱。
     */
    private fun qsFraction(npc: Any): Float {
        val raw = qsFractionFromNpc(npc)
        val keyguard = isKeyguard(npc)
        if (!keyguard) {
            npcDrivenOnKeyguard = false
            return raw
        }
        // ★ 锁屏下 QS 进度的唯一权威源必须是 mQsExpansionHeight：
        //   smali 实证 NPC#updateQsExpansion 15714-15765 正是用它 (> mQsMinExpansionHeight)
        //   决定 mQsFrame VISIBLE / mNotificationStackScroller GONE，并驱动 mKeyguardQsBlur。
        //   绝不能用 mExpandedHeight / getMaxPanelHeight() 代替：锁屏静止时整个通知栏 panel
        //   本就是满展开（mExpandedHeight == getMaxPanelHeight()），该比值恒为 1，会把
        //   自绘控制中心错误地显示在锁屏时钟处（未下拉 QS 时）。
        //   锁屏上滑收起的连续性由 setExpandedHeightInternal hook 中的
        //   syncKeyguardQsExpansion 逐帧同步 mQsExpansionHeight 保证，绕开 onHeightUpdated
        //   条件门冻结后一次性映射造成的跳变。
        if (raw > 0.01f) npcDrivenOnKeyguard = true
        return if (raw <= 0f && !npcDrivenOnKeyguard) {
            expansionFallback.coerceIn(0f, 1f)
        } else raw
    }

    private fun qsFractionFromNpc(npc: Any): Float {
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
            try {
                return bar.getInt(npc) == 1
            } catch (_: Throwable) {
                // 字段在该 ROM 上偶发读失败时才回落
            }
        }
        val kg = fKeyguard ?: return false
        return try { kg.getBoolean(npc) } catch (_: Throwable) { false }
    }

    /** 热路径读取原生 QS 是否已展开，避免每帧 runCatching 的 Result 装箱。 */
    private fun qsExpanded(npc: Any): Boolean {
        val f = fQsExpanded ?: return false
        return try { f.getBoolean(npc) } catch (_: Throwable) { false }
    }

    /**
     * 压回原生 QS 隐藏。
     *
     * ★ 通知横幅动画 / 下拉进度重置根因修复 ★
     * smali 实证（OnyxUI 11 `NotificationPanelViewController#updateQsExpansion` +
     * `setSplitMode` / `clearSplit`）：ROM 在分离式控制中心下会按触摸手势与展开模式
     * 主动改 `mQsFrame` 的 visibility：
     *   - 通知中心模式（mIsNotifOnlyMode）→ GONE(8)
     *   - 控制中心模式 / clearSplit（抬手、onClosingFinished、stopWaitingForOpenPanelGesture）
     *     → VISIBLE(0)
     *   - 锁屏展开 → VISIBLE(0) / INVISIBLE(4)
     * 旧实现在解锁态每帧把 `mQsFrame` 强压回 INVISIBLE，与 ROM 形成
     * 「VISIBLE/GONE ↔ INVISIBLE」逐帧可见性翻转；View#setFlags 在 VISIBILITY 变化时
     * 必然 `requestLayout()` 冒泡到 `NotificationsQuickSettingsContainer`，令通知栈
     * 重新 measure/layout —— 正是「手不触摸时通知横幅动画硬切、下拉进度被重置」的来源。
     *
     * 因此 mQsFrame 自身的 visibility 一律交还 ROM（只禁点），改为只隐藏其内部原生 QS
     * 子 View（带 nevis_scrim_marker 的锁屏遮罩保留）。锁屏下还必须保留 mQsFrame 本身
     * VISIBLE：NPC#updateQsExpansion 调用 mKeyguardQsBlur.apply(mQsFrame, ...)，
     * 模糊是挂在其背景上的 BackgroundBlurDrawable。子 View 可见性做值去重，稳态零写入。
     */
    private fun enforceNativeQsHidden(states: List<NativeState>, keyguard: Boolean, npc: Any?) {
        val qsFrame = runCatching { fQsFrame?.get(npc) }.getOrNull() as? ViewGroup
        for (s in states) {
            if (qsFrame != null && s.view === qsFrame) {
                if (s.view.isClickable) s.view.isClickable = false
                if (s.view.isFocusable) s.view.isFocusable = false
                if (s.view.isEnabled) s.view.isEnabled = false
                continue
            }
            if (s.view.visibility != View.INVISIBLE) s.view.visibility = View.INVISIBLE
            if (s.view.isClickable) s.view.isClickable = false
            if (s.view.isFocusable) s.view.isFocusable = false
            if (s.view.isEnabled) s.view.isEnabled = false
        }
        if (qsFrame != null) hideQsFrameNativeChildren(qsFrame)
    }

    private data class QsFrameChildState(
        val visibility: Int,
        val clickable: Boolean,
        val focusable: Boolean,
        val enabled: Boolean,
    )

    /** 隐藏 mQsFrame 原生子 View 时记录原始状态，卸载自绘覆盖时逐项恢复。 */
    private val qsFrameChildStates = java.util.IdentityHashMap<View, QsFrameChildState>()

    /** 隐藏 mQsFrame 内原生 QS 内容，保留莫奈锁屏 scrim（带 marker）与背景模糊层。 */
    private fun hideQsFrameNativeChildren(qsFrame: ViewGroup) {
        for (i in 0 until qsFrame.childCount) {
            val ch = qsFrame.getChildAt(i) ?: continue
            if (ch.getTag(com.Nevkythera.OnyxUIEnhance.Nevis.R.id.nevis_scrim_marker) != null) continue
            if (!qsFrameChildStates.containsKey(ch)) {
                qsFrameChildStates[ch] = QsFrameChildState(
                    ch.visibility, ch.isClickable, ch.isFocusable, ch.isEnabled,
                )
            }
            if (ch.visibility != View.INVISIBLE) ch.visibility = View.INVISIBLE
            if (ch.isClickable) ch.isClickable = false
            if (ch.isFocusable) ch.isFocusable = false
            if (ch.isEnabled) ch.isEnabled = false
        }
    }

    private fun restoreNativeQs(states: List<NativeState>, npc: Any? = null) {
        for (s in states) {
            s.view.isEnabled = s.enabled
            s.view.isFocusable = s.focusable
            s.view.isClickable = s.clickable
            s.view.visibility = s.visibility
        }
        if (npc != null && qsFrameChildStates.isNotEmpty()) {
            (runCatching { fQsFrame?.get(npc) }.getOrNull() as? ViewGroup)?.let { qf ->
                for (i in 0 until qf.childCount) {
                    val ch = qf.getChildAt(i) ?: continue
                    val orig = qsFrameChildStates.remove(ch) ?: continue
                    ch.visibility = orig.visibility
                    ch.isClickable = orig.clickable
                    ch.isFocusable = orig.focusable
                    ch.isEnabled = orig.enabled
                }
            }
            qsFrameChildStates.clear()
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

    // ---- 逐帧合并：所有 QS 面板 hook 统一走 QsFrameCoalescer ----
    // setExpandedHeightInternal / NPC#setQsExpansion / QSFragment#setQsExpansion
    // 同帧都会进入 syncShade，由统一合帧器保证每帧最多执行一次。
    private fun scheduleSyncShade(module: YukiModule, npc: Any) {
        QsFrameCoalescer.post("qs_style_sync") {
            runCatching { syncShade(module, npc) }
                .onFailure { HookLog.w(module, TAG, "event=qs_style result=sync_fail err=$it") }
        }
    }

    private fun syncShade(module: YukiModule, npc: Any) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val frame = runCatching { fQsFrame?.get(npc) }.getOrNull() as? View
            frame?.post { syncShade(module, npc) }
            return
        }
        lastNpcRef = WeakReference(npc)
        persistNpc(npc)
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
    /** 逐层动画进度的上次快照：driveNevisQsReveal 重置 revealState 后必须同步 hostAlpha，不能早退。 */
    private var lastSyncReveal: Float? = null

    private fun updateShade(cur: ShadeOverlay, npc: Any, fromRevealEnd: Boolean = false) {
        val keyguard = isKeyguard(npc)
        // 进入锁屏时清掉桌面态残留的 QSFragment 进度，避免锁屏首帧直接跳到展开态
        if (keyguard && !lastSyncKeyguard) {
            expansionFallback = 0f
            npcDrivenOnKeyguard = false
        }
        // 锁屏控制中心同样由自绘面板覆盖：smali 实证 NPC#setQsExpansion 在
        // mBarState=1（KEYGUARD）时一样更新 mQsExpansionHeight 并调用 updateQsExpansion，
        // 因此与解锁态共用 qsFraction(npc)，不再强制把锁屏 p 归零、把面板设 GONE。
        val p = qsFraction(npc)
        // 每次从完全收起态重新下拉时，把内部滚动容器定位到顶部
        if (p <= 0.02f) {
            cur.wasCollapsed = true
            // 面板收起时同步收掉媒体详情空壳，避免浮层脱离 h.alpha 残留在窗口顶层
            if (mediaDetailOpenState.value) mediaDetailOpenState.value = false
        // ★ 锁屏收起末尾绝不复位 npcDrivenOnKeyguard：一旦本次锁屏会话已由 NPC
        //   逐帧驱动过（mQsExpansionHeight 权威），复位会让下一帧 raw<=0 时重新启用
        //   残留的 expansionFallback（QSFragment 进度），把已归零的 p 拉回展开区间，
        //   即「锁屏呼出控制中心、上滑收起时 shade 进度跳变」。源归属只在进入/离开
        //   锁屏（updateShade 顶部 / qsFraction 非锁屏分支）重置一次。
        } else if (cur.wasCollapsed) {
            cur.wasCollapsed = false
            cur.scroller.scrollTo(0, 0)
            runCatching { (cur.scroller as? QsStyleScrollView)?.cancelOverscroll() }
            // 每次从收起态重新下拉，主动对齐亮度、音量与当前媒体会话真实状态
            refreshLiveStates(cur.root.context)
        }
        // 收起/回弹动画抵达两端后自动结束跟手态，避免交互门控一直不放行
        if (cur.collapsing && (p <= 0.02f || p >= 0.99f)) cur.collapsing = false
        // NevisQS 触发式动画：P 直接以默认动画的 qsFraction 为参考对象，
        // 展开态为 1，从展开后的面板开始上移收起那一刻起算，直到完全收起为 0。
        // 状态机放在早退之前，保证端点也触发。
        if (shadeAnimType == NevisConfig.ShadeAnimTypes.HYPEROS) {
            // 动画结束回调只刷新视图属性，不重入方向状态机：避免收起刚落定就被回弹/补写 p 误判成重新下拉
            if (!fromRevealEnd) driveNevisQsReveal(cur, npc, p)
        } else if (revealPhase != 0 || revealState.value != null) {
            // 切回默认 type：交还内容 alpha 与 host 透明度给原逻辑，强制重写一次属性
            resetNevisQsReveal()
            lastSyncOverlay = null
        }
        // 同一帧多个 hook（setExpandedHeightInternal / setQsExpansion / onCollapseDrag）
        // 会重复进入：进度、锁屏态与逐层动画进度都未变时才跳过属性写，仍压回原生隐藏。
        // ★ revealState 必须纳入早退条件：driveNevisQsReveal 可能在 p 未变时把 revealState
        //   重置为 0f / null；若此时早退，applyNevisQsReveal 不会执行，hostAlpha 残留旧值，
        //   而 Compose 撤掉逐层图层后磁贴恢复完整展开态 → 闪出一帧整个滚动容器展开态。
        val curReveal = revealState.value
        if (cur === lastSyncOverlay && p == lastSyncP && keyguard == lastSyncKeyguard &&
            cur.collapsing == lastSyncCollapsing && curReveal == lastSyncReveal
        ) {
            enforceNativeQsHidden(cur.nativeQs, keyguard, npc)
            return
        }
        lastSyncOverlay = cur
        lastSyncP = p
        lastSyncKeyguard = keyguard
        lastSyncCollapsing = cur.collapsing
        lastSyncReveal = curReveal
        // 磁贴监听与音量条一样常驻（收起期间同样持续接收外部状态变更），
        // 这里只维护倒计时任务与兜底补注册；真正释放只在 detachShade 卸载时发生。
        panelExpanded = p > 0.02f
        if (!panelExpanded) {
            cancelCaffeineCountdownTick()
        } else {
            ensureVisibleTilesListening()
        }
        // 音量条监听链路随面板展开/收起注册与注销，收起时清空待读脏标记
        syncVolumeListener(lastModule, cur.root.context)
        if (shadeAnimType == NevisConfig.ShadeAnimTypes.HYPEROS) {
            // 缩放与逐层内容透明度由 revealState 驱动，不按 shade 进度逐帧 scrub
            applyNevisQsReveal(cur)
        } else {
            // 默认：整体向下位移淡入
            val dy = -(1f - p) * 48f * cur.root.resources.displayMetrics.density
            // 值未变不重复写属性，避免逐帧 invalidate / requestLayout
            if (cur.root.alpha != p) cur.root.alpha = p
            if (cur.root.translationY != dy) {
                cur.root.translationY = dy
                // 默认下拉/收起动画逐帧改宿主 translationY，必须同步失效玻璃 Draw：
                // 否则 getLocationOnScreen 原点已变而玻璃沿用上一帧显示列表，表现为分离。
                QSLiquidGlassBackdrop.notifyRevealFrame()
            }
            val cx = cur.root.width / 2f
            val cy = cur.root.height / 2f
            if (cur.root.pivotX != cx || cur.root.pivotY != cy) {
                cur.root.pivotX = cx
                cur.root.pivotY = cy
            }
            if (cur.root.scaleX != 1f) cur.root.scaleX = 1f
            if (cur.root.scaleY != 1f) cur.root.scaleY = 1f
        }
        // 横屏下 p 可能因高度计算误差停在 0.96~0.99，原生 mQsExpanded 已为 true：
        // 仅用 p>=0.99f 会把交互门控永远锁死，表现为「面板拉开了却点不动/滚不动」。
        val qsExpanded = qsExpanded(npc)
        val fullyExpanded = p >= 0.99f || (qsExpanded && p >= NEVIS_QS_END_P)
        // 锁屏展开同样允许点击磁贴与滚动，但禁止进入控制中心内编辑态
        val canInteract = fullyExpanded || cur.collapsing
        if (editingState.value && (keyguard || !canInteract)) setHostEditing(false)
        val interactive = (editingState.value && !keyguard) || canInteract
        if (cur.root.interactive != interactive) {
            cur.root.interactive = interactive
            cur.scroller.isEnabled = interactive
        }
        // 完全收起态用 INVISIBLE 而非仅 alpha=0：alpha=0 时 View 仍参与绘制，
        // 若 Compose 逐层图层或原生 QS 有一帧时序错位，会闪出整个滚动容器的展开态；
        // INVISIBLE 直接跳过 draw，彻底杜绝闪帧。用 INVISIBLE 而非 GONE，
        // 不触发整棵 shade 与 ComposeView 重新 measure/layout。
        val hiddenByAlpha = !editingState.value && if (shadeAnimType == NevisConfig.ShadeAnimTypes.HYPEROS) {
            val r = revealState.value
            r == null || r <= 0f
        } else {
            p <= 0.02f
        }
        val vis = if (hiddenByAlpha) View.INVISIBLE else View.VISIBLE
        if (cur.root.visibility != vis) cur.root.visibility = vis
        glassOverlayVisible = vis == View.VISIBLE
        if (vis == View.VISIBLE) {
            glassAnchorRef = java.lang.ref.WeakReference(cur.root)
            // 兜底重启：非 setExpandedHeightInternal 路径唤出面板时也能恢复实时采样
            scheduleGlassRealtime()
        }
        // 玻璃蒙版在 TopClipContainer 内，显隐/alpha/位移继承 host；仅标脏触发重绘
        val glass = cur.glassBackdrop
        if (glass != null && cur.root.visibility == View.VISIBLE) glass.invalidate()
        // 锁屏与非锁屏 QS 展开时逐帧强制压回原生 QS 隐藏/禁点，
        // 覆盖 ROM 手势回调中重新 setVisibility(VISIBLE) 的情况。
        enforceNativeQsHidden(cur.nativeQs, keyguard, npc)
    }

    /** 中止并复位 NevisQS 展开动画（锁屏 / 切回默认 type / 完全收起时）。 */
    private fun resetNevisQsReveal() {
        revealAnimator?.cancel()
        revealAnimator = null
        revealPhase = 0
        lastTriggerDir = 0
        lastTriggerTarget = 0
        collapseLatched = false
        collapseLatchedAtMs = 0L
        risingSinceCollapse = 0
        reverseAccum = 0f
        collapseTerminalLatched = false
        if (revealState.value != null) revealState.value = null
    }

    /**
     * 把系统触控手势死区（scaledTouchSlop）折算成 QS 进度 p 的方向补偿死区：
     * 面板越高，同样一个 touchSlop 对应的 p 越小；随密度/屏高自适应，
     * 钳制在 [NEVIS_QS_DIR_SLOP_MIN_P, NEVIS_QS_DIR_SLOP_MAX_P] 防止极端设备下失效或过钝。
     */
    private fun revealCompensation(cur: ShadeOverlay): Float {
        val view = cur.root
        val panelPx = view.height.takeIf { it > 0 } ?: return 0.01f
        val slopPx = ViewConfiguration.get(view.context).scaledTouchSlop
        return (slopPx.toFloat() / panelPx).coerceIn(NEVIS_QS_DIR_SLOP_MIN_P, NEVIS_QS_DIR_SLOP_MAX_P)
    }

    /**
     * NevisQS 触发状态机（方向 + p 区间），p 与默认动画同源（[qsFraction]）：
     *  - 展开态 p=1，从展开后的面板开始上移收起的那一刻起 p 从 1 递减，
     *    只要处于收起方向且 p<1 即直接收起，直到完全收起 p=0；
     *  - 收起途中（p∈0.5~1）改为下滑则重新展开；
     *  - 拉出时 p>0.5 触发展开，超过 0.5 后改为上移则收起；
     *  - 同方向持续移动不重复起动画，仅方向翻转且条件满足时切换；
     *  - 上滑到收起终端后短暂锁定方向：ROM 回弹或补写 p 造成的回升不会把面板重新展开，
     *    只有连续多帧明确下滑越过展开阈值、或单帧大跨步快速下拉，才认可为新的下拉手势。
     */
    private fun driveNevisQsReveal(cur: ShadeOverlay, npc: Any, p: Float) {
        // 编辑态期间屏蔽 ROM 进度抖动触发的展开/收起状态机
        if (editingState.value) return
        val dm = cur.root.resources.displayMetrics
        val landscape = dm.widthPixels > dm.heightPixels
        val expandThreshold = if (landscape) {
            NEVIS_QS_LANDSCAPE_EXPAND_THRESHOLD
        } else NEVIS_QS_EXPAND_THRESHOLD
        val latchWindowMs = if (landscape) {
            NEVIS_QS_LANDSCAPE_LATCH_WINDOW_MS
        } else NEVIS_QS_LATCH_WINDOW_MS
        val risingFrames = if (landscape) 2 else 3
        val qsExpanded = qsExpanded(npc)
        if (p <= 0.02f) {
            // 只有确实经历过上滑收起才上锁（并在收起态持续保持）；初始收起态（尚未展开过）
            // 上锁会把首次快速下拉吞掉。
            val wasCollapseGesture = gestureDir < 0 || revealPhase == 3 || collapseLatched
            // 收起动画按自身曲线独立收敛，不按 p 硬切到 0：
            // 只有动画未播时才直接归零；动画在播时只复位方向/锁状态，
            // 由 onAnimationEnd 以 fromRevealEnd=true 完成收尾，避免终点抽搐。
            if (revealPhase != 3 || revealAnimator == null) {
                resetNevisQsReveal()
                revealState.value = 0f
            } else {
                lastTriggerDir = 0
                lastTriggerTarget = 0
                risingSinceCollapse = 0
            }
            gestureDir = 0
            lastNevisQsP = 0f
            reverseAccum = 0f
            collapseTerminalLatched = true
            collapseLatched = wasCollapseGesture
            collapseLatchedAtMs = if (wasCollapseGesture) android.os.SystemClock.uptimeMillis() else 0L
            return
        }
        // 终端补偿滞回：p 刚离开 0.02 但仍在补偿区内时继续按收起态处理，
        // 不重置 lastNevisQsP（保持 0f），既过滤 ROM 回弹抽搐又不漏算离开终端后的真实下拉。
        if (collapseTerminalLatched) {
            if (p <= 0.02f + revealCompensation(cur)) return
            collapseTerminalLatched = false
        }
        // 原生 QS 已抵达展开终点：直接解除回弹锁，避免横屏下拉帧数不足被误判为「未展开」。
        if (qsExpanded && p >= NEVIS_QS_END_P && gestureDir >= 0) {
            collapseLatched = false
            collapseLatchedAtMs = 0L
            risingSinceCollapse = 0
        }
        // 收起动画由自身 ValueAnimator 驱动，p 未变化（同帧多个 hook 重入）时跳过状态机
        if (p == lastNevisQsP && revealPhase == 3) return
        val dp = p - lastNevisQsP
        lastNevisQsP = p
        if (dp != 0f) {
            val dir = if (dp > 0f) 1 else -1
            // 方向补偿（系统 touchSlop 折算，对齐返回顶部 FAB 的方向去抖思路）：
            // 方向尚未确立、或与当前方向相反时，累计位移必须越过补偿 p 死区才认可翻转；
            // 同方向移动只需越过最小 eps 即刻响应，不引入额外延迟。
            val dirEps = maxOf(NEVIS_QS_DIR_EPS, revealCompensation(cur))
            val needsAccum = gestureDir == 0 || dir != gestureDir
            if (needsAccum) {
                reverseAccum += kotlin.math.abs(dp)
                if (reverseAccum < dirEps) return
                reverseAccum = 0f
            } else {
                reverseAccum = 0f
                if (kotlin.math.abs(dp) < NEVIS_QS_DIR_EPS) return
            }
            // 收起动画播放期间同样过滤 ROM 回弹/补写造成的 p 短时回升，避免反复 cancel 重启动画；
            // 仅连续多帧明确下拉越过展开阈值，或单帧大跨步快速下拉，才认可为新手势。
            val inCollapseAnim = revealPhase == 3 && revealAnimator != null
            if (dir > 0 && (collapseLatched || inCollapseAnim)) {
                val inReboundWindow = collapseLatched && android.os.SystemClock.uptimeMillis() -
                    collapseLatchedAtMs <= latchWindowMs
                val fastPull = dp > (if (landscape) {
                    NEVIS_QS_LANDSCAPE_FAST_PULL_DP
                } else NEVIS_QS_FAST_PULL_DP) && p > expandThreshold
                if ((inReboundWindow || inCollapseAnim) && !fastPull) {
                    risingSinceCollapse++
                    if (risingSinceCollapse < risingFrames || p <= expandThreshold) return
                }
                collapseLatched = false
                collapseLatchedAtMs = 0L
                risingSinceCollapse = 0
            }
            gestureDir = dir
            if (dir < 0) risingSinceCollapse = 0
        }

        val target = when {
            gestureDir < 0 && p < 1f -> -1
            gestureDir > 0 && p > expandThreshold -> 1
            else -> 0
        }
        if (target != 0 && (target != lastTriggerTarget || gestureDir != lastTriggerDir)) {
            lastTriggerTarget = target
            lastTriggerDir = gestureDir
            startNevisQsReveal(cur, npc, toExpanded = target > 0)
        } else if (target == 0 && revealPhase == 0 && revealState.value == null) {
            revealState.value = 0f
        }
        // 终点兜底：原生已展开且本帧未上滑，但状态机因方向判定未触发展开时强制补齐，
        // 杜绝横屏下「面板已到展开态、自绘 QS 却保持隐藏」。
        if (qsExpanded && p >= NEVIS_QS_END_P && dp >= -NEVIS_QS_DIR_EPS &&
            revealPhase != 2 && revealState.value != 1f
        ) {
            lastTriggerTarget = 1
            lastTriggerDir = 1
            startNevisQsReveal(cur, npc, toExpanded = true)
        }
    }

    /**
     * 播放一次 NevisQS 展开或收起动画（独立时间轴，不按系统 p 逐帧映射）。
     *  - 展开：[revealState] 走线性时间（from→1），由 Compose 侧对每层局部时间完整套用
     *    [NevisQsShadeAnim.EXPAND_INTERPOLATOR]（快→慢），铺满 [NevisQsShadeAnim.EXPAND_MS]；
     *  - 收起：[revealState] 沿 [NevisQsShadeAnim.COLLAPSE_INTERPOLATOR] 从 from→0，
     *    与 Compose 收起逐层公式共用 [NevisQsShadeAnim.COLLAPSE_MS] 时间轴；
     *  - 时长按剩余距离缩放，中途反向接续时不会速度突变。容器本身不再整体缩放。
     */
    private fun startNevisQsReveal(cur: ShadeOverlay, npc: Any, toExpanded: Boolean) {
        revealAnimator?.cancel()
        revealPhase = if (toExpanded) 1 else 3
        revealExpanding.value = toExpanded
        val from = revealState.value ?: 0f
        val to = if (toExpanded) 1f else 0f
        val remain = kotlin.math.abs(to - from)
        if (remain <= 0.001f) {
            revealState.value = to
            QSLiquidGlassBackdrop.notifyRevealFrame()
            revealPhase = if (toExpanded) 2 else 0
            applyNevisQsReveal(cur)
            return
        }
        ValueAnimator.ofFloat(from, to).apply {
            val fullDuration = if (toExpanded) {
                NevisQsShadeAnim.EXPAND_MS
            } else NevisQsShadeAnim.COLLAPSE_MS
            duration = (fullDuration * remain).toLong().coerceAtLeast(80L)
            interpolator = if (toExpanded) LinearInterpolator()
                else NevisQsShadeAnim.COLLAPSE_INTERPOLATOR
            addUpdateListener { a ->
                revealState.value = a.animatedValue as Float
                // 与磁贴 graphicsLayer 同一动画帧推进玻璃 Draw：不依赖 worker 抓帧回调，
                // 也不依赖 Compose 父 DrawNode 对 State 的订阅时序，根除慢一拍分离。
                QSLiquidGlassBackdrop.notifyRevealFrame()
                applyNevisQsReveal(cur)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    revealAnimator = null
                    revealPhase = if (toExpanded) 2 else 0
                    QSLiquidGlassBackdrop.notifyRevealFrame()
                    applyNevisQsReveal(cur)
                    updateShade(cur, npc, fromRevealEnd = true)
                }
                override fun onAnimationCancel(animation: Animator) { revealAnimator = null }
            })
            revealAnimator = this
            start()
        }
    }

    private fun applyNevisQsReveal(cur: ShadeOverlay) {
        val r = revealState.value ?: 0f
        // 缩放已下沉到图标/磁贴层，容器自身不再整体缩放；复位变换属性。
        if (cur.root.scaleX != 1f) cur.root.scaleX = 1f
        if (cur.root.scaleY != 1f) cur.root.scaleY = 1f
        val cx = cur.root.width / 2f
        val cy = cur.root.height / 2f
        if (cur.root.pivotX != cx || cur.root.pivotY != cy) {
            cur.root.pivotX = cx
            cur.root.pivotY = cy
        }
        // 收起态 r=0 隐藏 host；r 略大于 0 即快速淡入背景，避免背景突现。
        // 磁贴内容的逐层淡入由 Compose revealTile 与玻璃 contentAlpha 同帧驱动。
        val hostAlpha = (r * 4f).coerceIn(0f, 1f)
        if (cur.root.alpha != hostAlpha) cur.root.alpha = hostAlpha
        if (cur.root.translationY != 0f) {
            cur.root.translationY = 0f
            QSLiquidGlassBackdrop.notifyRevealFrame()
        }
    }

    private fun readExpandedHeight(npc: Any): Float? {
        fExpandedHeight?.let { return runCatching { it.getFloat(npc) }.getOrNull() }
        return runCatching { (mGetExpandedHeight?.invoke(npc) as? Number)?.toFloat() }.getOrNull()
    }

    private fun readMaxPanelHeight(npc: Any): Float? =
        runCatching { (mGetMaxPanelHeight?.invoke(npc) as? Number)?.toFloat() }.getOrNull()

    /**
     * 锁屏上滑收起手势期间，逐帧把 `mQsExpansionHeight` 同步到与 ROM
     * `onHeightUpdated` 锁屏分支同源的 `minH + (expandedH / maxPanelH) * (maxH - minH)`。
     *
     * smali 实证 `onHeightUpdated` 13469-13556：锁屏映射只在
     * `!mQsExpandImmediate && (!mQsExpanded || mQsTracking ||
     *  mQsExpansionAnimator != null || mQsExpansionFromOverscroll)` 时才调用
     * `setQsExpansion`。锁屏呼出控制中心后 `mQsExpanded=true`、`mQsTracking=false`、
     * `mQsExpansionAnimator=null`，上滑收起由 `setExpandedHeight` 驱动时该门为假，
     * `mQsExpansionHeight` 冻结；等某帧门偶然成立才一次性映射，shade 进度突跳。
     * 本函数只在 `collapsing` 期间调用，未下拉 QS 时绝不干预，避免把控制中心误显示到
     * 锁屏时钟处。
     */
    private fun syncKeyguardQsExpansion(npc: Any) {
        val setQs = mSetQsExpansion ?: return
        val expandedH = readExpandedHeight(npc) ?: return
        val maxPanelH = readMaxPanelHeight(npc) ?: return
        val minH = runCatching { fQsMinHeight?.getInt(npc) ?: 0 }.getOrDefault(0)
        val maxH = runCatching { fQsMaxHeight?.getInt(npc) ?: 0 }.getOrDefault(0)
        if (maxPanelH <= 0f || maxH <= minH) return
        val target = minH + (expandedH / maxPanelH).coerceIn(0f, 1f) * (maxH - minH)
        val current = runCatching { fQsExpansionHeight?.getFloat(npc) }.getOrNull()
        if (current != null && kotlin.math.abs(current - target) < 0.5f) return
        runCatching { setQs.invoke(npc, target) }
    }

    /**
     * 贴底上滑拖拽：只驱动整个 shade 高度，让 `setExpandedHeightInternal → onHeightUpdated`
     * 成为 QS 进度的唯一来源；仅在 ROM 完全未回写 QS 高度时才补写 `NPC#setQsExpansion(F)`。
     *
     * 不能再按 `curQsH + dy` 并行推算并和 `qsFraction` 比较差值补写：ROM 的映射斜率与
     * 线性推算并不一致，接近完全收起时 ROM 会把 `mQsExpansionHeight` 压到
     * `mQsMinExpansionHeight` 并置 `mQsExpanded=false`，此时补写会把 p 从 0 硬拉回非零值，
     * 触发展开阈值判定，表现为「收起途中突然跳到刚好判定展开的位置」。
     */
    private fun onCollapseDrag(module: YukiModule, dy: Float) {
        val npc = lastNpcRef?.get() ?: return
        val setH = mSetExpandedHeight ?: return
        val hField = fQsExpansionHeight ?: return
        fallbackAnimator?.cancel()
        val curQsH = runCatching { hField.getFloat(npc) }.getOrNull() ?: return
        val minH = runCatching { fQsMinHeight?.getInt(npc) ?: 0 }.getOrDefault(0)
        val maxH = runCatching { fQsMaxHeight?.getInt(npc) ?: Int.MAX_VALUE }.getOrDefault(Int.MAX_VALUE)
        val newQsH = (curQsH + dy).coerceIn(minH.toFloat(), maxH.toFloat())
        val overlay = overlays.values.firstOrNull()
        overlay?.collapsing = true

        val curExpandedH = readExpandedHeight(npc)
        if (curExpandedH != null) {
            val newExpandedH = (curExpandedH + dy).coerceAtLeast(0f)
            runCatching { setH.invoke(npc, newExpandedH) }
                .onFailure { HookLog.w(module, TAG, "event=qs_style result=collapse_height_fail err=$it") }
        }
        // 锁屏收起由 setExpandedHeightInternal hook 中的 syncKeyguardQsExpansion 同源同步，
        // 不再用 curQsH + dy 单独补写，避免与 ROM 映射斜率交替拉扯产生跳变。
        // 解锁态仅当 ROM 这一帧完全没动 mQsExpansionHeight 才兜底补写；
        // 已经触底（newQsH <= minH）绝不回写，避免把收起终点重新拉回展开区间。
        val afterQsH = runCatching { hField.getFloat(npc) }.getOrNull()
        if (!isKeyguard(npc) && afterQsH == curQsH && newQsH > minH + 1f) {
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
        var detailView: ComposeView? = null
        var statusBarOwners: HostOwners? = null
        var statusBarRecomposer: Recomposer? = null
        var statusBarRecomposerJob: Job? = null
        var recomposer: Recomposer? = null
        var recomposerJob: Job? = null
        var owners: HostOwners? = null
        var glassBackdrop: QsGlassBackdropView? = null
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
            // 液态玻璃已迁入 Compose 兄弟层（与磁贴同帧同 Canvas），不再挂载独立全屏蒙版 View；
            // 诊断日志仍走 HookLog 通道。glassBackdrop 保留用于热重载清理旧版本残留。
            // 异常/WARN 恒输出；正常诊断走 lambda 延迟构造 + 详细日志门控 + 进程级全局限流
            QSLiquidGlassBackdrop.diagLog = { HookLog.w(module, TAG, it) }
            QSLiquidGlassBackdrop.diagInfo = { glassDiagInfo(module, it) }
            // B 批：面板挂载时异步预热 EGL/shader/FBO，消除首次下拉的冷启动长帧
            QSLiquidGlassGpu.warmUp()
            val h = QsStyleHost(shadeRoot.context, false).apply {
                setTag("nevis_qs_style_root")
                setBackgroundColor(AColor.TRANSPARENT)
                // ★ 不设 LAYER_TYPE_HARDWARE：硬件加速下每个 View 自带 RenderNode，
                //   alpha / translationY 逐帧动画直接写 RenderNode 属性即可，无需整棵子树
                //   额外光栅化到一块全屏硬件层。实测给 QsStyleHost 加硬件层会让：
                //   ① 控制中心下拉/收起时「模糊半径渐变 + hostAlpha 逐帧变化」每帧重合成
                //      整块全屏 FBO 并叠加窗口背景模糊（通知栏下拉时本层不可见，故不卡）；
                //   ② QS 内任何局部渲染变化（磁贴挤压、封面 Crossfade）都使整块全屏 layer
                //      标脏重绘，而非局部 dirty 提交。移除后保留局部合成与精确模糊半径。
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
                // 顶部裁切由 TopClipContainer 提供，玻璃层在 Compose 内随滚动容器绘制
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
                    rowHeightDp = statusBarHeightState.value,
                    batteryPercent = statusBarBatteryPercentState.value,
                    batteryStyle = statusBarBatteryStyleState.value,
                    clockText = clockTextState,
                    dateText = dateTextState,
                    dateAlign = dateAlignState.value,
                    dateOffsetPercent = dateOffsetState.value,
                    statusHint = statusHintState,
                    batteryLowColor = readSystemLowBatteryColor(),
                    // 状态栏占位长按同样切换控制中心编辑态
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(onLongPress = {
                                setHostEditing(!editingState.value)
                            })
                        },
                )
            }

            mediaDetailOpenState.value = false
            mediaDetailAnchorState.value = null
            // 媒体详情空壳浮层：挂在 shadeRoot 顶层（高于状态栏与磁贴滚动容器），
            // 由同一 Recomposer 驱动，展开进度同步渐隐状态栏与其余磁贴。
            val detailCv = ComposeView(shadeRoot.context).apply {
                setBackgroundColor(AColor.TRANSPARENT)
                setParentCompositionContext(rc)
                isClickable = false
                visibility = View.INVISIBLE
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                elevation = 200f
            }.also { detailView = it }
            runCatching { attachViewTreeOwners(detailCv, hostOwners) }
            detailCv.setContent {
                QSStyleMediaDetailOverlay(
                    open = mediaDetailOpenState,
                    anchor = mediaDetailAnchorState,
                    colors = colorsState.value ?: colors,
                    mediaState = mediaState,
                    progressState = mediaProgressState,
                    notPlayingLabel = systemStrings(shadeRoot.context).notPlayingLabel,
                    onAction = { onMediaAction(module, it) },
                    onProgress = { v ->
                        val k = v.coerceIn(0f, 1f)
                        val faded = 1f - k
                        barCv.alpha = faded
                        clipBox.alpha = faded
                        // 展开完成时状态栏 + 磁贴彻底消失（INVISIBLE 同时退出触摸分发），不留残影
                        val gone = faded <= 0.001f
                        barCv.visibility = if (gone) View.INVISIBLE else View.VISIBLE
                        clipBox.visibility = if (gone) View.INVISIBLE else View.VISIBLE
                        // 详情浮层只在展开期间独占触摸，收起后完全放行 shade
                        val shown = k > 0.001f
                        detailCv.isClickable = shown
                        detailCv.visibility = if (shown) View.VISIBLE else View.INVISIBLE
                    },
                    onDismiss = { mediaDetailOpenState.value = false },
                )
            }
            // 仅在详情展开期间逐秒更新播放进度；收起/撤出不写 State，零额外重组
            mediaDetailProgressJob?.cancel()
            mediaDetailProgressJob = CoroutineScope(AndroidUiDispatcher.Main + SupervisorJob()).launch {
                while (true) {
                    // 与读秒同频的 1s 刷新：外推算法保证位置准确，同时把详情浮层重组减半
                    delay(1000L)
                    if (mediaDetailOpenState.value) updateMediaProgress()
                }
            }

            val strings = stringsState.value ?: systemStrings(shadeRoot.context)
            cv.setContent {
                QSStylePanel(
                    layout = layoutState.value,
                    onLayoutChange = { commitHostLayout(it, hostDragActive) },
                    strings = stringsState.value ?: strings,
                    editing = editingState.value,
                    onEditingChange = { setHostEditing(it) },
                    onResetLayout = { commitHostLayout(NevisConfig.DEFAULT_NEVIS_QS_TILE_LAYOUT, false) },
                    onDragActiveChange = {
                        hostDragActive = it
                        sv.setEditingDrag(it)
                        if (!it) flushHostLayout()
                    },
                    onEdgeAutoScroll = { gridY, dtSec -> sv.edgeAutoScrollStep(gridY, dtSec) },
                    expansionState = expansionState,
                    colors = colorsState.value ?: colors,
                    tiles = tileStates.value.ifEmpty { null },
                    tileStyle = tileStyleState.value,
                    brightnessState = brightnessState,
                    onBrightnessChange = { setSystemBrightness(module, shadeRoot.context, it) },
                    volumeState = volumeState,
                    onVolumeChange = { setSystemVolume(module, shadeRoot.context, it) },
                    onVolumeCardMounted = { mounted ->
                        volumeCardMounted = mounted
                        syncVolumeListener(lastModule, shadeRoot.context)
                    },
                    mediaState = mediaState,
                    onMediaAction = { onMediaAction(module, it) },
                    onMediaDetailClick = { mediaDetailOpenState.value = true },
                    onMediaBounds = { r ->
                        val cvLoc = IntArray(2)
                        cv.getLocationInWindow(cvLoc)
                        val rootLoc = IntArray(2)
                        shadeRoot.getLocationInWindow(rootLoc)
                        val dx = (cvLoc[0] - rootLoc[0]).toFloat()
                        val dy = (cvLoc[1] - rootLoc[1]).toFloat()
                        mediaDetailAnchorState.value = Rect(
                            r.left + dx, r.top + dy, r.right + dx, r.bottom + dy,
                        )
                    },
                    onTileClick = { invokeTile(module, it, "click") },
                    onTileDetailClick = { spec ->
                        if (hasTileDetailAdapter(spec)) openTileDetail(module, spec)
                        else invokeTile(module, spec, "click")
                    },
                    onTileLongClick = { spec ->
                        if (hasTileDetailAdapter(spec)) openTileDetail(module, spec)
                        else invokeTile(module, spec, "longClick")
                    },
                    onSliderZones = { sv.setSliderZones(it) },
                    onTileBounds = { spec, rect -> tileBounds[spec] = rect },
                    statusIcons = statusIconsState,
                    overlayResources = overlayRes,
                    m3eTileIcons = m3eTileIconState.value,
                    tilePressEffect = tilePressEffectState.value,
                    cornerInactivePercent = tileCornerInactiveState.value,
                    cornerActivePercent = tileCornerActiveState.value,
                    tileBgInactiveOpacity = tileBgInactiveOpacityState.value,
                    tileBgActiveOpacity = tileBgActiveOpacityState.value,
                    tileBgStyle = tileBgStyleState.value,
                    glassLook = glassLookState.value,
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
                detailCv, nativeQs, glassBackdrop = null,
            )
            enforceNativeQsHidden(nativeQs, isKeyguard(npc), npc)
            // 热重载重建单例后旧面板可能仍挂在 shadeRoot 上：先剥离带同 tag 的残留
            // 与旧媒体详情浮层，并释放旧 Composition / Recomposer，保证任意时刻
            // shadeRoot 下只有一个由当前 ClassLoader 驱动的 nevis_qs_style_root，
            // 避免旧状态残留导致部分界面不显示或叠加卡顿。
            clearStaleOverlayViews(shadeRoot, h, detailCv, null)
            overlays[shadeRoot]?.let { stale -> detachShade(module, shadeRoot, stale) }
            // 玻璃在 Compose 内绘制，shadeRoot 下只添加 host 与详情浮层
            shadeRoot.addView(h, shadeRoot.childCount, matchParentParams(shadeRoot))
            shadeRoot.addView(detailCv, shadeRoot.childCount, matchParentParams(shadeRoot))

            overlays[shadeRoot] = overlay
            sv.setEditing(editingState.value)
            sv.setEditingProgress(hostEditingProgress)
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
                mediaDetailOpenState.value = false
                mediaDetailAnchorState.value = null
                mediaDetailProgressJob?.cancel()
                mediaDetailProgressJob = null
                runCatching { host?.let { shadeRoot.removeView(it) } }
                runCatching { glassBackdrop?.let { (it.parent as? ViewGroup)?.removeView(it); it.dispose() } }
                runCatching { detailView?.let { shadeRoot.removeView(it) } }
                runCatching { detailView?.disposeComposition() }
                runCatching { composeView?.disposeComposition() }
                runCatching { statusBarView?.disposeComposition() }
                runCatching { recomposerJob?.cancel() }
                runCatching { recomposer?.cancel() }
                runCatching { statusBarRecomposerJob?.cancel() }
                runCatching { statusBarRecomposer?.cancel() }
                runCatching { owners?.destroy() }
                runCatching { statusBarOwners?.destroy() }
                runCatching { restoreNativeQs(nativeQsRef, lastNpcRef?.get()) }
            }
        }
    }

    private fun qsFrameName(npc: Any): String =
        (runCatching { fQsFrame?.get(npc) }.getOrNull() as? View)?.javaClass?.simpleName ?: "null"

    /**
     * 清理热重载前旧 ClassLoader 残留的面板根与媒体详情浮层。
     * 旧实例对象与当前 ClassLoader 类型不同，不能直接强转，只能按稳定 tag /
     * elevation 识别，并反射调用 ComposeView#disposeComposition 释放旧 Composition，
     * 避免旧 Recomposer 仍在后台写已脱离窗口的旧状态。
     */
    private fun clearStaleOverlayViews(
        shadeRoot: ViewGroup,
        keepRoot: View? = null,
        keepDetail: View? = null,
        keepGlass: View? = null,
    ) {
        for (i in shadeRoot.childCount - 1 downTo 0) {
            val child = shadeRoot.getChildAt(i) ?: continue
            val tag = child.getTag() as? String
            val isStaleRoot = child !== keepRoot && tag == "nevis_qs_style_root"
            val isStaleGlass = child !== keepGlass && tag == "nevis_qs_glass_backdrop"
            val isStaleDetail = child !== keepDetail &&
                child.elevation == 200f &&
                child.javaClass.name.contains("ComposeView")
            if (!isStaleRoot && !isStaleGlass && !isStaleDetail) continue
            runCatching { disposeStaleComposeTree(child) }
            // 旧 host 的 TopClipContainer 内可能嵌有上一版玻璃蒙版，需递归释放并移除
            if (isStaleRoot && child is ViewGroup) removeStaleGlassChildren(child)
            if (isStaleGlass && child is QsGlassBackdropView) child.dispose()
            runCatching { shadeRoot.removeView(child) }
        }
    }

    private fun removeStaleGlassChildren(group: ViewGroup) {
        val found = ArrayList<View>()
        fun scan(v: View) {
            if (v.getTag() as? String == "nevis_qs_glass_backdrop") found += v
            if (v is ViewGroup) for (i in 0 until v.childCount) v.getChildAt(i)?.let { scan(it) }
        }
        scan(group)
        for (v in found) {
            if (v is QsGlassBackdropView) runCatching { v.dispose() }
            runCatching { (v.parent as? ViewGroup)?.removeView(v) }
        }
    }

    private fun disposeStaleComposeTree(view: View) {
        if (view.javaClass.name.contains("ComposeView")) {
            runCatching { view.javaClass.getMethod("disposeComposition").invoke(view) }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                disposeStaleComposeTree(child)
            }
        }
    }

    private fun detachShade(module: YukiModule, shadeRoot: ViewGroup, cur: ShadeOverlay) {
        panelExpanded = false
        volumeCardMounted = false
        syncVolumeListener(module, shadeRoot.context)
        releaseCustomTilesListening()
        releaseTileStateReceiver(shadeRoot.context)
        cancelCaffeineCountdownTick()
        mediaDetailOpenState.value = false
        mediaDetailAnchorState.value = null
        mediaDetailProgressJob?.cancel()
        mediaDetailProgressJob = null
        runCatching {
            shadeRoot.removeView(cur.root)
            cur.glassBackdrop?.let { gb ->
                runCatching { (gb.parent as? ViewGroup)?.removeView(gb) }
                runCatching { gb.dispose() }
            }
            cur.detailView?.let {
                runCatching { shadeRoot.removeView(it) }
                runCatching { it.disposeComposition() }
            }
            runCatching { (cur.scroller as? QsStyleScrollView)?.cancelOverscroll() }
            runCatching { cur.composeView.disposeComposition() }
            runCatching { cur.statusBarView?.disposeComposition() }
            cur.recomposerJob.cancel()
            cur.recomposer.cancel()
            runCatching { cur.statusBarRecomposerJob?.cancel() }
            runCatching { cur.statusBarRecomposer?.cancel() }
            cur.owners.destroy()
            cur.statusBarOwners?.destroy()
            restoreNativeQs(cur.nativeQs, lastNpcRef?.get())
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
        // ★ 热重载自愈：probedTiles / probedIconOverrides / probedLabelOverrides 与
        //   clockDateStatusInfoRef 都是单例内存态，热重载后清空而原生 QSPanel 与
        //   qs_status_info 仍存活。补调度全量候选探测（含第三方 TileService）、
        //   重绑原生 qs_clock / qs_date 并立即向 App 推一次候选，避免日期不显示
        //   与编辑模式候选/第三方磁贴获取失败。
        if (panel != null && ctx != null) {
            bindQsClockDate(module, panel)
            scheduleProbe(module, ctx)
            pushTilesToApp(module, ctx)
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
    private fun probeAllTiles(module: YukiModule, fallbackCtx: Context? = null) {
        val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
        val ctx = (panel as? View)?.context ?: hostContext() ?: fallbackCtx ?: tileContext
        if (ctx == null) {
            HookLog.w(module, TAG, "event=qs_style result=probe_abort reason=no_context")
            return
        }
        tileContext = ctx
        if (probing) {
            // 探测尚未收尾：直接把当前已就绪的候选与图标补推一次，避免重复创建临时 QSTile
            pushTilesToApp(module, ctx)
            return
        }
        probing = true
        val host = findQSTileHost()
        val createTile = host?.let { findMethod(it.javaClass, "createTile", String::class.java) }
        if (host == null || createTile == null) {
            probing = false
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
            // 与 TileQueryHelper 同源：先 setTileSpec 再 listening + refreshState。
            // 保持 listening 直到探测收尾，给异步 handleUpdateState 回填真实图标的时间。
            runCatching {
                cachedFindMethod(tile.javaClass, "setTileSpec", String::class.java)?.invoke(tile, spec)
                val setListening = cachedFindMethod(tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE)
                setListening?.invoke(tile, probeListeningKey, true)
                cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile)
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
            // 与 ROM TileQueryHelper#addPackageTiles 同口径：服务与 Application 均无图标则跳过
            if (si.icon == 0 && (si.applicationInfo?.icon ?: 0) == 0) continue
            val cn = android.content.ComponentName(si.packageName, si.name)
            // 与 CustomTile.toSpec 同源：custom(pkg/.Cls)
            val spec = "custom(${cn.flattenToShortString()})"
            // 保持原色：由 TileIcon / 编辑页统一按莫奈前景色染色，避免双重 tint 把图标洗成纯白块
            val icon = runCatching { si.loadIcon(pm) }.getOrNull() ?: continue
            val label = runCatching { si.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotEmpty() }
                ?: runCatching { si.applicationInfo?.loadLabel(pm)?.toString() }.getOrNull()
            probedIconOverrides[spec] = icon
            if (!label.isNullOrEmpty()) probedLabelOverrides[spec] = label
            if (systemTiles.containsKey(spec) || probedTiles.containsKey(spec)) continue
            val tile = runCatching { createTile.invoke(host, spec) }.getOrNull() ?: continue
            // 与 ③ 内置 spec 同源：绑定 TileService + refreshState，等异步图标回填后统一解绑。
            runCatching {
                cachedFindMethod(tile.javaClass, "setTileSpec", String::class.java)?.invoke(tile, spec)
                val setListening = cachedFindMethod(
                    tile.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                )
                setListening?.invoke(tile, probeListeningKey, true)
                cachedFindMethod(tile.javaClass, "refreshState")?.invoke(tile)
            }
            probedTiles[spec] = tile
        }

        // probedTiles 只作为编辑页候选与图标/标签来源，绝不并入 systemTiles：
        // systemTiles 代表面板真实显示的磁贴；合并会让所有候选都堆到面板上，
        // 且 ROM 后续 setTiles 回调会重置 systemTiles，候选由 probedTiles 独立持久保存。
        refreshTileStates(module)
        pushTilesToApp(module, ctx)
        // 异步图标回填后补推两次，再统一取消临时监听；避免「即时读取时 state.icon 仍为 null」
        // 导致编辑页小磁贴降级为文字。
        probeReleaseTask?.let { probeHandler.removeCallbacks(it) }
        probeHandler.postDelayed({ pushTilesToApp(module, ctx) }, 300L)
        val release = Runnable {
            probeReleaseTask = null
            pushTilesToApp(module, ctx)
            for (t in probedTiles.values) {
                runCatching {
                    cachedFindMethod(
                        t.javaClass, "setListening", Any::class.java, java.lang.Boolean.TYPE,
                    )?.invoke(t, probeListeningKey, false)
                }
            }
            probing = false
        }
        probeReleaseTask = release
        probeHandler.postDelayed(release, 1200L)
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
            val ctx = tileContext ?: hostContext()
            probeAllTiles(module, ctx)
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
                resetNevisQsReveal()
                lastSyncOverlay = null
            }
            // ★ 磁贴规格布局只认本批明确下发的 nevis_qs_tile_layout：
            // 模块界面改动其它 NevisQS 键（样式/圆角/状态栏等）时不能顺带重读布局，
            // 否则在 HookConfigCache 未命中且远程偏好只读时会回落 DEFAULT，
            // 把控制中心内编辑态已提交的磁贴规格布局重置掉。
            if (kv?.containsKey(NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT) == true) {
                layoutState.value = normalizeLayout(
                    readString(
                        module, NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT,
                        NevisConfig.DEFAULT_NEVIS_QS_TILE_LAYOUT,
                    )
                )
            }
            tileStyleState.value = readString(
                module, NevisConfig.KEY_NEVIS_QS_TILE_STYLE, NevisConfig.QS_TILE_STYLE_BLOCK,
            )
            m3eTileIconState.value = readBool(module, NevisConfig.KEY_M3E_QS_TILE_ICON, true)
            tilePressEffectState.value = readString(
                module, NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT, NevisConfig.QS_TILE_PRESS_AMALOR,
            )
            tileCornerInactiveState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE,
                NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
            ).coerceIn(0, 100)
            tileCornerActiveState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE,
                NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
            ).coerceIn(0, 100)
            tileBgInactiveOpacityState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY, 0,
            ).coerceIn(0, 100)
            tileBgActiveOpacityState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY, 0,
            ).coerceIn(0, 100)
            syncGlassConfig(module)
            statusBarAlignState.value = readString(
                module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT,
            )
            statusBarOffsetState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET, 0,
            ).coerceIn(0, 25)
            dateAlignState.value = readString(
                module, NevisConfig.KEY_NEVIS_QS_DATE_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_LEFT,
            )
            dateOffsetState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_DATE_OFFSET, 0,
            ).coerceIn(0, 25)
            statusBarScaleState.value = readFloat(
                module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE, 1f,
            ).coerceIn(0.5f, 3f)
            statusBarHeightState.value = readInt(
                module, NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT, 24,
            ).coerceIn(16, 64)
            statusBarBatteryPercentState.value = readString(
                module,
                NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT,
                NevisConfig.QS_BATTERY_PERCENT_INSIDE,
            )
            statusBarBatteryStyleState.value = readString(
                module,
                NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE,
                NevisConfig.QS_BATTERY_STYLE_SOLID,
            )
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
                // 关闭时同样清理热重载残留的旧面板，避免关掉开关后旧界面仍在
                val npcForCleanup = lastNpcRef?.get() ?: persistedNpc()
                if (npcForCleanup != null) {
                    val frameField = fQsFrame ?: findFieldDeep(npcForCleanup.javaClass, "mQsFrame")
                    val qsFrameForCleanup = runCatching { frameField?.get(npcForCleanup) }.getOrNull() as? View
                    (qsFrameForCleanup?.parent as? ViewGroup)?.let { clearStaleOverlayViews(it) }
                }
            } else {
                // ★ 热重载自愈：热重载后新单例的 overlays 为空，旧 ClassLoader 的
                //   QsStyleHost / ComposeView 仍挂在 shadeRoot 上，其状态由已失效的
                //   旧 Recomposer 驱动，配置全量同步后部分界面不显示。
                //   仅在「当前实例尚无该 shadeRoot 的 overlay 且存在旧面板残留」时
                //   主动 syncShade 重建；普通配置变更 overlays 非空，不拆装 View 树。
                val npc = lastNpcRef?.get() ?: persistedNpc()
                if (npc != null) {
                    val frameField = fQsFrame ?: findFieldDeep(npc.javaClass, "mQsFrame")
                    val qsFrame = runCatching { frameField?.get(npc) }.getOrNull() as? View
                    val shadeRoot = qsFrame?.parent as? ViewGroup
                    val hasStaleRoot = shadeRoot != null &&
                        (0 until shadeRoot.childCount).any { i ->
                            shadeRoot.getChildAt(i)?.getTag() as? String == "nevis_qs_style_root"
                        }
                    if (shadeRoot != null && overlays[shadeRoot] == null && hasStaleRoot) {
                        HookLog.w(module, TAG, "event=qs_style result=hot_reload_recover reason=stale_overlay")
                        syncShade(module, npc)
                        val panel = lastQsPanelRef?.get() ?: persistedQsPanel()
                        if (panel != null) bindQsClockDate(module, panel)
                        val ctx = (panel as? View)?.context ?: shadeRoot.context
                        scheduleProbe(module, ctx)
                        pushTilesToApp(module, ctx)
                    }
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) apply.run()
        else Handler(Looper.getMainLooper()).post(apply)
    }

    /**
     * 从 Onyx 官方 QS 面板（QSPanel#addViewsAboveTiles inflate 的 qs_status_info，
     * 位于亮度条上方）绑定 qs_clock / qs_date 两个 TextView 的文字变化，
     * 让自绘控制面板的时钟与日期完全沿用 ROM 的显示链路（格式、24h 制、闹钟后缀等）。
     */
    private fun bindQsClockDate(module: YukiModule, panel: Any) {
        val statusInfo = runCatching {
            findFieldDeep(panel.javaClass, "mQsStatusInfo")?.get(panel) as? View
        }.getOrNull() ?: return
        // 同一个 QSPanel 只绑定一次；若面板重建（旧 View 已脱离窗口）允许重新绑定
        val bound = clockDateStatusInfoRef?.get()
        if (bound != null && bound === statusInfo) return
        val ctx = statusInfo.context
        fun viewNamed(name: String): TextView? {
            val id = ctx.resources.getIdentifier(name, "id", ctx.packageName)
            if (id == 0) return null
            return statusInfo.findViewById<View>(id) as? TextView
        }
        val clockView = viewNamed("qs_clock")
        val dateView = viewNamed("qs_date")
        if (clockView == null && dateView == null) return
        clockDateStatusInfoRef = java.lang.ref.WeakReference(statusInfo)
        fun sync() {
            val c = clockView?.text?.toString().orEmpty()
            val d = dateView?.text?.toString().orEmpty()
            if (clockTextState.value != c) clockTextState.value = c
            if (dateTextState.value != d) dateTextState.value = d
        }
        val watcher = object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = sync()
            override fun afterTextChanged(s: android.text.Editable?) = sync()
        }
        clockView?.addTextChangedListener(watcher)
        dateView?.addTextChangedListener(watcher)
        sync()
        // 兜底：部分 ROM 更新路径不触发 TextWatcher，每秒读一次原生文本
        val root = overlays.values.firstOrNull()?.root ?: statusInfo
        val tick = object : Runnable {
            override fun run() {
                if (!statusInfo.isAttachedToWindow) return
                sync()
                root.postDelayed(this, 1000L)
            }
        }
        root.postDelayed(tick, 1000L)
        HookLog.d(module, TAG, "event=qs_style clock_date_bound clock=${clockView != null} date=${dateView != null}")
    }

    // ------------------------------------------------------------ 安装

    fun install(module: YukiModule, cl: ClassLoader) {
        if (installed) return
        installed = true
        lastModule = module
        lastHookModule = module
        // 打开详细菜单时按 DetailAdapter 反查自绘磁贴起点（覆盖点击即展开详情的系统磁贴）
        QsTileDetailCardHooks.anchorResolver = { adapter -> resolveDetailAnchor(adapter) }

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
            fQsExpanded = findFieldDeep(hostCls, "mQsExpanded")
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
                    // 液态玻璃抓帧：排除 SystemUI shade 层抓其下壁纸与应用窗口，纹理固定在屏幕坐标系。
                    // sampleFps=0 时只抓首帧并在失败时重试；sampleFps>0 时展开态按帧率持续实时采样。
                    runCatching {
                        val look = glassLookState.value
                        val realtime = look.sampleFps > 0
                        if (tileBgStyleState.value == NevisConfig.QS_TILE_BG_LIQUID &&
                            !QSLiquidGlassBackdrop.busy &&
                            (realtime || (QSLiquidGlassBackdrop.frame == null && glassRetryCount < 24))
                        ) {
                            val exp = (chain.args.firstOrNull() as? Number)?.toFloat() ?: -1f
                            // setExpandedHeightInternal 的形参是展开高度（px），不是 0..1 进度。
                            // 真机日志 exp=15.344437 时抓帧，采样四角 ff16151a（scrim 压黑的过渡帧）。
                            // 必须除以 getMaxPanelHeight() 归一化，等到展开过半再抓真实背景。
                            val maxPanelH = readMaxPanelHeight(chain.thisObject)
                            val progress = if (maxPanelH != null && maxPanelH > 0f) {
                                (exp / maxPanelH).coerceIn(0f, 1f)
                            } else -1f
                            if (progress > 0.5f) {
                                val anchor = overlays.values.firstOrNull()?.root
                                    ?: runCatching { fQsFrame?.get(chain.thisObject) as? View }.getOrNull()
                                if (anchor != null) {
                                    requestGlassCapture(module, "expanded", anchor, progress, !realtime)
                                }
                            }
                        }
                        if (realtime) scheduleGlassRealtime()
                    }.onFailure { HookLog.w(module, TAG, "event=qs_glass_capture_failed err=$it") }
                    val ret = chain.proceed()
                    val npc = chain.thisObject
                    // 锁屏上滑收起（含抬手 fling）期间，按 ROM 锁屏同源公式逐帧同步
                    // mQsExpansionHeight，绕开 onHeightUpdated 条件门冻结造成的进度突跳；
                    // 未处于收起手势时不干预，避免未下拉 QS 时把控制中心显示到锁屏时钟处。
                    if (overlays.isNotEmpty() && isKeyguard(npc) &&
                        overlays.values.any { it.collapsing }
                    ) {
                        syncKeyguardQsExpansion(npc)
                    }
                    scheduleSyncShade(module, npc)
                    // 收起或关闭液态玻璃时释放旧帧，保证下一次下拉重新抓干净背景
                    runCatching {
                        val exp = (chain.args.firstOrNull() as? Number)?.toFloat() ?: -1f
                        val maxPanelH = readMaxPanelHeight(npc)
                        val progress = if (maxPanelH != null && maxPanelH > 0f) {
                            (exp / maxPanelH).coerceIn(0f, 1f)
                        } else -1f
                        // 只在真正收起（exp≈0 且触摸已结束 300ms）时释放：
                        // 预抓发生在 ACTION_DOWN、progress≈0，若沿用旧的 progress<=0.5 释放条件，
                        // 展开初期每一帧都会把刚预抓到的干净帧释放掉。
                        val idle = android.os.SystemClock.uptimeMillis() - glassTouchMs > 500L
                        if (tileBgStyleState.value != NevisConfig.QS_TILE_BG_LIQUID ||
                            (progress <= 0.02f && idle)
                        ) {
                            glassRealtimeActive = false
                            glassOverlayVisible = false
                            glassAnchorRef = null
                            QSLiquidGlassBackdrop.release()
                            glassCaptureSession++
                            lastGlassCaptureMs = 0L
                            glassRetryCount = 0
                        }
                    }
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
                    // 分离式控制中心独立唤出 QS 时可能不逐帧走 setExpandedHeightInternal，
                    // 仅更新 fallback 不会驱动面板同步；补一次合帧同步确保进度不丢。
                    lastNpcRef?.get()?.let { scheduleSyncShade(module, it) }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_QS_FRAGMENT#setQsExpansion")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=fraction_fail err=$it")
        }

        // 2.5) QSPanel#addViewsAboveTiles：亮度条上方的 Onyx 原生 qs_status_info 加载完成后，
        //      绑定 qs_clock / qs_date 文本链路，供自绘面板时钟与日期实时同步。
        runCatching {
            val cls = cl.loadClass(CLS_QS_PANEL)
            var c: Class<*>? = cls
            var m: Method? = null
            while (c != null && c != Any::class.java && m == null) {
                m = c.declaredMethods.firstOrNull {
                    it.name == "addViewsAboveTiles" && it.parameterTypes.isEmpty()
                }?.apply { isAccessible = true }
                c = c.superclass
            }
            if (m == null) error("method_not_found")
            module.hook(m)
                .setId("qs_style_clock_date")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val ret = chain.proceed()
                    runCatching {
                        (chain.thisObject as? View)?.let { bindQsClockDate(module, it) }
                    }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_QS_PANEL#addViewsAboveTiles")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=clock_date_bind_fail err=$it")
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
                            bindQsClockDate(module, v)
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

        // 6) NPC#updateQsExpansion：ROM 会按分离模式把 mQsFrame 设为 GONE(8) 或 VISIBLE(0)，
        //    ★ 绝不抢写 mQsFrame 自身的 visibility ★——每次 setVisibility 变化都会
        //    requestLayout() 冒泡到 NotificationsQuickSettingsContainer，重置通知栈
        //    正在进行的横幅动画 / 下拉进度。只在 ROM 返回后隐藏其原生 QS 子 View。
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
                        if (overlays.isNotEmpty()) {
                            val qf = runCatching { fQsFrame?.get(npc) }.getOrNull() as? ViewGroup
                            if (qf != null) hideQsFrameNativeChildren(qf)
                        }
                    }
                    ret
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=$CLS_PANEL_CTRL#updateQsExpansion")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=hide_native_qs_fail err=$it")
        }

        // 7) QsViewBlur#apply：解锁态原生 QS 已整棵隐藏，跳过其背景模糊计算；
        //    锁屏必须放行——mKeyguardQsBlur.apply(mQsFrame, ...) 正是锁屏控制中心
        //    背景模糊与锁屏 scrim 得以渲染的唯一入口（之前无条件跳过导致锁屏无模糊）。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.qs.QsViewBlur")
            val m = findMethod(cls, "apply", View::class.java, Integer.TYPE, java.lang.Float.TYPE)
                ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_skip_qs_blur")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val npc = lastNpcRef?.get()
                    // 锁屏或尚未挂载时放行；仅解锁态自绘覆盖时跳过
                    if (overlays.isNotEmpty() && npc != null && !isKeyguard(npc)) null
                    else chain.proceed()
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=QsViewBlur#apply")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=skip_qs_blur_fail err=$it")
        }

        // 7.2) QSFooterImpl#applyFooterBlur：反编译实证控制中心下拉期间每帧读两次
        //   Settings.System.getIntForUser，再对 4 个容器各做一次 QsViewBlur#apply + View.invalidate()。
        //   自绘 QS 已把原生 QS footer 整棵隐藏，这些调用纯属冗余，且 invalidate 会牵连
        //   局部模糊 Drawable 与窗口模糊重合成。与 QsViewBlur#apply 同样只在解锁自绘覆盖态跳过，
        //   锁屏放行以保持 ROM 原生锁屏 QS 模糊。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.qs.QSFooterImpl")
            val m = findMethod(cls, "applyFooterBlur")
                ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_skip_footer_blur")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val npc = lastNpcRef?.get()
                    if (overlays.isNotEmpty() && npc != null && !isKeyguard(npc)) null
                    else chain.proceed()
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=QSFooterImpl#applyFooterBlur")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=skip_footer_blur_fail err=$it")
        }

        // 7.3) BlurUtils#applyBlur(ViewRootImpl,int)：精确半径值去重（不量化、不丢帧）。
        //   updateBlurCallback$1#doFrame 每帧以弹簧合成的精确整数半径提交
        //   SurfaceControl.Transaction.setBackgroundBlurRadius + apply()；弹簧收敛或边界帧
        //   相邻帧半径相同时，重复事务对合成结果零贡献。仅同根连续相同半径跳过，
        //   半径但只要变化 1px 就逐帧精确放行，视觉零差异、零滞后。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.statusbar.BlurUtils")
            val vri = cl.loadClass("android.view.ViewRootImpl")
            val m = findMethod(cls, "applyBlur", vri, Integer.TYPE)
                ?: error("method_not_found")
            lastAppliedBlurRadius.clear()
            module.hook(m)
                .setId("qs_style_blur_exact_dedup")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val args = chain.args
                    val root = args.firstOrNull()
                    val radius = (args.getOrNull(1) as? Number)?.toInt()
                    if (root == null || radius == null) return@intercept chain.proceed()
                    val last = synchronized(lastAppliedBlurRadius) { lastAppliedBlurRadius[root] }
                    if (last == radius) null else {
                        val ret = chain.proceed()
                        synchronized(lastAppliedBlurRadius) { lastAppliedBlurRadius[root] = radius }
                        ret
                    }
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok target=BlurUtils#applyBlur")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=blur_exact_dedup_fail err=$it")
        }

        // 7.5) NotificationShadeWindowController#setBackgroundBlurRadius(int)：
        //   smali 实证 updateBlurCallback$1#doFrame 在半径变化期间每帧依次做三笔主线程工作：
        //   ① BlurUtils#applyBlur → SurfaceControl.Transaction.apply()（真正的模糊，必须逐帧精确）
        //   ② WallpaperManager#setWallpaperZoomOut（壁纸缩放）
        //   ③ NotificationShadeWindowController#setBackgroundBlurRadius → 全量 apply(State)
        //      （13 个 apply* + notifyStateChangedCallbacks，每帧重跑）
        //   而 ③ 写入的 State.mBackgroundBlurRadius 全 ROM 只被 isExpanded(State) 用于
        //   `> 0` 布尔判定，中间整数值不影响任何窗口标志。故仅按「有无模糊」布尔去重，
        //   不量化半径、不丢任何一帧模糊事务，视觉零差异、零滞后。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.statusbar.phone.NotificationShadeWindowController")
            val m = findMethod(cls, "setBackgroundBlurRadius", Integer.TYPE)
                ?: error("method_not_found")
            lastWindowBlurActive = null
            module.hook(m)
                .setId("qs_style_window_blur_bool_dedup")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val args = chain.args
                    val r = (args.firstOrNull() as? Number)?.toInt()
                    if (r == null) return@intercept chain.proceed()
                    val active = r > 0
                    if (lastWindowBlurActive == active) null else {
                        lastWindowBlurActive = active
                        chain.proceed()
                    }
                }
            HookLog.w(
                module, TAG,
                "event=qs_style_install result=ok target=NotificationShadeWindowController#setBackgroundBlurRadius",
            )
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=window_blur_dedup_fail err=$it")
        }

        // 8) 系统状态栏图标同步：捕获右侧 StatusIconContainer，图标增删/状态变化时刷新快照，
        //    供自绘 QS 状态栏按系统真实内容渲染（图标由用户 overlay 提供）。
        installStatusBarHooks(module, cl)

        // 9) 热重载后从仍存活的 QSPanel/QSTileHost 恢复 systemTiles，并监听 App 编辑页的同步请求。
        //    不恢复会导致图标全丢、点击无效、编辑磁贴不生效，必须重启作用域。
        restoreSystemTiles(module)
        registerTilesRequestReceiver(module)

        // 10) 按系统返回键：媒体详情展开时只收起详情浮层，编辑态只退出编辑，均不收起控制中心。
        //     smali 实证：NotificationShadeWindowViewController$2#handleKeyDown
        //     → StatusBar#onBackPressed()Z，返回 true 表示事件已消费。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.statusbar.phone.StatusBar")
            val m = findMethod(cls, "onBackPressed") ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_edit_back")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    when {
                        mediaDetailOpenState.value -> {
                            mediaDetailOpenState.value = false
                            true
                        }
                        editingState.value -> {
                            setHostEditing(false)
                            true
                        }
                        else -> chain.proceed()
                    }
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok id=qs_style_edit_back")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=edit_back_fail err=$it")
        }

        // 11) 媒体详情展开期间禁止 ROM shade 拦截触摸：否则 onQsIntercept 会穿透控制 shade 进度。
        //     smali 实证：NotificationPanelViewController$20#onInterceptTouchEvent 内调 onQsIntercept
        //     与 super(PanelViewController$TouchHandler#onInterceptTouchEvent)。
        runCatching {
            val cls = cl.loadClass("com.android.systemui.statusbar.phone.NotificationPanelViewController\$20")
            val m = findMethod(cls, "onInterceptTouchEvent", android.view.MotionEvent::class.java)
                ?: error("method_not_found")
            module.hook(m)
                .setId("qs_style_media_detail_touch")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    // 面板触摸起点预抓液态玻璃背景帧：此刻 shade 尚未展开、scrim 未生效，
                    // SurfaceControl.screenshot 抓到的是干净的桌面/应用画面；等到 progress>0.5
                    // 再抓时合成帧已被 shade scrim 压黑（实测四角 ff16151a）。
                    runCatching {
                        val ev = chain.args.firstOrNull() as? android.view.MotionEvent
                        if (ev != null) {
                            glassTouchMs = android.os.SystemClock.uptimeMillis()
                            if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                                preCaptureGlass(module, "touch_down", 0f)
                            }
                        }
                    }
                    if (mediaDetailOpenState.value) false else chain.proceed()
                }
            HookLog.w(module, TAG, "event=qs_style_install result=ok id=qs_style_media_detail_touch")
        }.onFailure {
            HookLog.w(module, TAG, "event=qs_style_install result=media_detail_touch_fail err=$it")
        }
    }

    private const val PROP_TILES_RECEIVER = "nevis.qs_style.tiles_req_receiver"

    private fun registerTilesRequestReceiver(module: YukiModule) {
        val props = System.getProperties()
        // onPackageReady 阶段宿主 Context 可能尚未就绪，原实现直接 return 导致
        // 编辑页请求广播无人接收、候选永远只有 ROM 已添加的 systemTiles；
        // 改为延迟重试直到拿到 Application Context。
        var attempt = 0
        fun tryRegister() {
            val ctx = hostContext()?.applicationContext
            if (ctx == null) {
                if (++attempt <= 20) probeHandler.postDelayed({ tryRegister() }, 500L)
                else HookLog.w(module, TAG, "event=qs_style result=tiles_req_register_fail reason=no_context")
                return
            }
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
                // 注册成功后立即补推一次候选：App 冷启动发出的请求广播可能早于本接收器就绪
                pushTilesToApp(module, ctx)
                HookLog.i(module, TAG, "event=qs_style result=tiles_req_registered attempt=$attempt")
            }.onFailure {
                HookLog.w(module, TAG, "event=qs_style result=tiles_req_register_fail err=$it")
            }
        }
        tryRegister()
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
    private const val PROP_BATTERY_RECEIVER = "nevis.qs_style.battery_receiver"
    private const val PROP_BT_BATTERY_RECEIVER = "nevis.qs_style.bt_battery_receiver"
    private const val PROP_STATUS_SETTINGS_OBSERVER = "nevis.qs_style.status_settings_observer"
    /** Onyx 状态栏设置：system:show_fourg_icon（默认 1 → 显示 4G，0 → 显示 LTE）。 */
    private const val KEY_SHOW_FOURG_ICON = "show_fourg_icon"
    /** 系统省电模式全局设置键（PowerManager#isPowerSaveMode 的同源兜底）。 */
    private const val KEY_LOW_POWER_MODE = "low_power"
    /** 跨热重载刷新回调：避免常驻 Observer 持有旧 ClassLoader 的单例方法。 */
    private const val PROP_REFRESH_STATUS_ICONS = "nevis.qs_style.refresh_status_icons_cb"
    /** 蓝牙媒体设备电量轻量缓存：图标集合刷新不频繁打 Binder，连接/电量广播强制重读。 */
    @Volatile private var cachedBtBatteryLevel = -1
    @Volatile private var cachedBtBatteryAt = 0L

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
        System.getProperties().put(PROP_REFRESH_STATUS_ICONS, Runnable { refreshStatusBarIcons() })
        installBatteryStateReceiver()
        installBluetoothBatteryReceiver()
        installStatusSettingsObserver()
    }

    /** ROM `com.android.systemui.R$array.batterymeter_color_levels`（public.xml 0x7f030008）。 */
    private const val ROM_BATTERY_COLOR_LEVELS_ID = 0x7f030008

    /** 系统低电广播状态：null 表示尚未收到广播，按 ROM 颜色阈值数组判定。 */
    @Volatile private var systemBatteryLow: Boolean? = null
    @Volatile private var cachedSystemLowColor: CColor? = null

    /**
     * 同步 ROM 低电红：
     * `BatteryMeterDrawableBase.getColorForLevel()` 用 `batterymeter_color_levels`（ROM 为 {15, 100}）
     * 分级，首档对应 `batterymeter_color_values` 中的 `?android:colorError`；
     * 系统低电广播 ACTION_BATTERY_LOW / ACTION_BATTERY_OKAY 由 PowerManagerService 发出。
     */
    private fun readSystemLowBatteryLevel(ctx: Context): Int {
        val romLevel = runCatching {
            val sysCtx = ctx.createPackageContext("com.android.systemui", Context.CONTEXT_IGNORE_SECURITY)
            sysCtx.resources.getIntArray(ROM_BATTERY_COLOR_LEVELS_ID).firstOrNull() ?: -1
        }.getOrDefault(-1)
        if (romLevel > 0) return romLevel
        // android.R.integer.config_criticalBatteryWarningLevel (0x10e002c)，非公开 R 常量
        return runCatching { ctx.resources.getInteger(0x10e002c) }.getOrDefault(15)
    }

    private fun readSystemLowBatteryColor(): CColor {
        cachedSystemLowColor?.let { return it }
        val ctx = hostContext() ?: return CColor(0xFFFF453A)
        val argb = runCatching {
            val sysCtx = ctx.createPackageContext("com.android.systemui", Context.CONTEXT_IGNORE_SECURITY)
            val tv = android.util.TypedValue()
            val theme = sysCtx.theme
            if (!theme.resolveAttribute(android.R.attr.colorError, tv, true)) return@runCatching null
            if (tv.type == android.util.TypedValue.TYPE_REFERENCE) {
                val out = android.util.TypedValue()
                if (!theme.resolveAttribute(tv.resourceId, out, true)) return@runCatching null
                out.data
            } else tv.data
        }.getOrNull()
        val color = argb?.let { CColor(it) } ?: CColor(0xFFFF453A)
        cachedSystemLowColor = color
        return color
    }

    /**
     * 系统低电红：与 ROM BatteryMeterDrawableBase.getColorForLevel() 同源，
     * 必须受「充电中」「电量高于 ROM 阈值」双重约束。
     * ACTION_BATTERY_LOW 置位后的广播状态在充电或电量回升时未必伴随 ACTION_BATTERY_OKAY，
     * 因此不能无条件优先广播值，否则低电红会一直卡住不消失。
     */
    private fun isSystemBatteryLow(level: Int, charging: Boolean = false): Boolean {
        if (charging) return false
        if (level < 0) return systemBatteryLow == true
        val threshold = hostContext()?.let { readSystemLowBatteryLevel(it) } ?: 15
        if (level > threshold) return false
        return systemBatteryLow ?: true
    }

    /**
     * 电池电量/充电变化由 BatteryController 直接更新 BatteryMeterView，不会走 IconManager 回调，
     * 仅靠图标集合刷新会导致自绘电池状态滞后。注册 ACTION_BATTERY_CHANGED 粘性广播后定点更新，
     * 不重新遍历 StatusIconContainer（惰性刷新，跨热重载只注册一次）。
     */
    private fun installBatteryStateReceiver() {
        if (System.getProperties().get(PROP_BATTERY_RECEIVER) != null) return
        val ctx = hostContext()?.applicationContext ?: return
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_BATTERY_LOW -> systemBatteryLow = true
                    Intent.ACTION_BATTERY_OKAY -> systemBatteryLow = false
                }
                // 省电模式切换广播不带电量字段，从粘性 BATTERY_CHANGED 补读当前电量/充电态
                val battery = if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                    intent
                } else {
                    runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
                        .getOrNull()
                }
                val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                val pct = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else -1
                val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                // 充电或电量回升到 ROM 阈值以上时清除低电广播残留，防止错过 ACTION_BATTERY_OKAY 后红色卡住
                if (charging || pct > readSystemLowBatteryLevel(ctx)) {
                    systemBatteryLow = false
                }
                updateBatteryStatus(pct, charging, isPowerSaveMode(), isSystemBatteryLow(pct, charging))
            }
        }
        runCatching {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            filter.addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            filter.addAction(Intent.ACTION_BATTERY_LOW)
            filter.addAction(Intent.ACTION_BATTERY_OKAY)
            ctx.registerReceiver(receiver, filter)
            System.getProperties().put(PROP_BATTERY_RECEIVER, receiver)
        }.onFailure {
            lastModule?.let { m ->
                HookLog.w(m, TAG, "event=qs_style result=battery_receiver_fail err=$it")
            }
        }
    }

    /** 系统省电模式开关（PowerManager 权威，Settings.Global.LOW_POWER_MODE 兜底）。 */
    private fun isPowerSaveMode(): Boolean {
        val ctx = hostContext() ?: return false
        val pm = runCatching {
            ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        }.getOrNull()
        if (pm != null) {
            return runCatching { pm.isPowerSaveMode }.getOrDefault(false)
        }
        return runCatching {
            Settings.Global.getInt(ctx.contentResolver, KEY_LOW_POWER_MODE, 0) == 1
        }.getOrDefault(false)
    }

    /** 定点更新电池图标状态，值未变不重组，避免整棵状态栏无谓重绘。 */
    private fun updateBatteryStatus(
        level: Int, charging: Boolean, powerSaver: Boolean, lowBattery: Boolean,
    ) {
        if (level < 0) return
        val cur = statusIconsState.value
        val idx = cur.indexOfFirst { it.kind == "battery" }
        if (idx < 0) {
            statusIconsState.value = cur + QSStyleStatusIcon(
                slot = "battery", kind = "battery", level = level,
                charging = charging, powerSaver = powerSaver, lowBattery = lowBattery,
            )
            return
        }
        val old = cur[idx]
        if (old.level == level && old.charging == charging &&
            old.powerSaver == powerSaver && old.lowBattery == lowBattery
        ) return
        statusIconsState.value = cur.toMutableList().also {
            it[idx] = old.copy(
                level = level, charging = charging, powerSaver = powerSaver,
                lowBattery = lowBattery,
            )
        }
    }

    /**
     * 蓝牙媒体设备连接/断开/电量上报时，ROM 的 PhoneStatusBarPolicy 会直接换图标而不走 IconManager 回调。
     * 动态注册蓝牙广播，定点替换蓝牙 slot 的电量，跨热重载只注册一次（存在 System.getProperties 中）。
     */
    private fun installBluetoothBatteryReceiver() {
        if (System.getProperties().get(PROP_BT_BATTERY_RECEIVER) != null) return
        val ctx = hostContext()?.applicationContext ?: return
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val level = readBluetoothMediaBatteryLevel(force = true)
                updateBluetoothBatteryStatus(level)
                // 连接瞬间蓝牙 slot 可能尚未进入快照，补一次完整刷新让其出现
                if (level >= 0 && statusIconsState.value.none { it.slot.contains("bluetooth", true) }) {
                    refreshStatusBarIcons()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
        }
        runCatching {
            ctx.registerReceiver(receiver, filter)
            System.getProperties().put(PROP_BT_BATTERY_RECEIVER, receiver)
        }.onFailure {
            lastModule?.let { m ->
                HookLog.w(m, TAG, "event=qs_style result=bt_battery_receiver_fail err=$it")
            }
        }
    }

    /**
     * 读取已连接蓝牙媒体设备电量（0..100），不支持/不可得返回 -1。
     * 首选 ROM 同源链路：PhoneStatusBarPolicy#updateBluetooth 正是用
     * BluetoothController#getBatteryLevel() 选 stat_sys_data_bluetooth_connected_battery_0..9，
     * 与系统状态栏电量条格数严格一致；反射 BluetoothDevice#getBatteryLevel 仅作兜底。
     */
    private fun readBluetoothMediaBatteryLevel(force: Boolean = false): Int {
        val now = System.currentTimeMillis()
        if (!force && now - cachedBtBatteryAt < 1500L) return cachedBtBatteryLevel
        val ctx = hostContext()?.applicationContext ?: return -1
        val romLevel = runCatching {
            val cl = hostContext()?.javaClass?.classLoader ?: ClassLoader.getSystemClassLoader()
            val dependency = Class.forName("com.android.systemui.Dependency", true, cl)
            val controllerClass = Class.forName(
                "com.android.systemui.statusbar.policy.BluetoothController", true, cl,
            )
            val controller = dependency.getMethod("get", Class::class.java)
                .invoke(null, controllerClass)
            controller?.javaClass?.getMethod("getBatteryLevel")?.invoke(controller) as? Int ?: -1
        }.getOrDefault(-1)
        val level = if (romLevel in 0..100) romLevel else readBluetoothMediaBatteryLevelFallback(ctx)
        cachedBtBatteryLevel = level
        cachedBtBatteryAt = now
        return level
    }

    /** 兜底：仅当 A2DP 媒体设备已连接时反射读取 BluetoothDevice#getBatteryLevel(@SystemApi)。 */
    private fun readBluetoothMediaBatteryLevelFallback(ctx: Context): Int {
        val manager = runCatching {
            ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        }.getOrNull()
        val adapter = runCatching {
            manager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
        }.getOrNull()
        return if (adapter == null || !adapter.isEnabled) {
            -1
        } else {
            val a2dpConnected = runCatching {
                adapter.getProfileConnectionState(BluetoothProfile.A2DP)
            }.getOrDefault(BluetoothAdapter.STATE_DISCONNECTED) == BluetoothAdapter.STATE_CONNECTED
            if (!a2dpConnected) {
                -1
            } else {
                // getConnectedDevices(int) 是 @SystemApi，反射调用（Android 11 ROM 运行时存在）
                val devices = runCatching {
                    BluetoothAdapter::class.java
                        .getMethod("getConnectedDevices", Int::class.javaPrimitiveType)
                        .invoke(adapter, BluetoothProfile.A2DP) as? List<*>
                }.getOrNull().orEmpty()
                devices.firstNotNullOfOrNull { raw ->
                    val device = raw as? BluetoothDevice ?: return@firstNotNullOfOrNull null
                    val lv = runCatching {
                        BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as? Int
                    }.getOrDefault(-1)
                    if (lv in 0..100) lv else null
                } ?: -1
            }
        }
    }

    /** 定点更新蓝牙图标电量，值未变不重组。 */
    private fun updateBluetoothBatteryStatus(level: Int) {
        val cur = statusIconsState.value
        val idx = cur.indexOfFirst { it.slot.contains("bluetooth", true) }
        if (idx < 0) return
        val old = cur[idx]
        if (old.btBatteryLevel == level) return
        statusIconsState.value = cur.toMutableList().also {
            it[idx] = old.copy(btBatteryLevel = level)
        }
    }

    /**
     * 订阅不走 IconManager 回调的系统设置，切换后延迟一拍重采图标快照：
     * - AIRPLANE_MODE_ON：StatusBarSignalPolicy#setIsAirplaneMode 直接显隐 airplane / mobile slot；
     * - system:show_fourg_icon：Onyx 控制 LTE 显示为 4G 还是 LTE（TunerService 默认 true）；
     * - LOW_POWER_MODE：省电模式切换时刷新电池高亮色（黄）。
     */
    private fun installStatusSettingsObserver() {
        if (System.getProperties().get(PROP_STATUS_SETTINGS_OBSERVER) != null) return
        val ctx = hostContext()?.applicationContext ?: return
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.postDelayed({
                    (System.getProperties().get(PROP_REFRESH_STATUS_ICONS) as? Runnable)?.run()
                }, 250L)
            }
        }
        runCatching {
            val cr = ctx.contentResolver
            cr.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.AIRPLANE_MODE_ON), false, observer,
            )
            cr.registerContentObserver(
                Settings.System.getUriFor(KEY_SHOW_FOURG_ICON), false, observer,
            )
            cr.registerContentObserver(
                Settings.Global.getUriFor(KEY_LOW_POWER_MODE), false, observer,
            )
            System.getProperties().put(PROP_STATUS_SETTINGS_OBSERVER, observer)
        }.onFailure {
            lastModule?.let { m ->
                HookLog.w(m, TAG, "event=qs_style result=status_settings_observer_fail err=$it")
            }
        }
    }

    /** 从 ROM WiFi 信号图标资源名提取真实档位（如 stat_signal_wifi_signal_3_os17 → 3）。 */
    private fun parseSignalLevelFromName(name: String?): Int? {
        if (name.isNullOrBlank()) return null
        val clean = name.replace(Regex("_os\\d+$"), "")
        return Regex("(?:^|[_-])(\\d+)$").find(clean)?.groupValues?.get(1)
            ?.toIntOrNull()?.coerceIn(0, 4)
    }

    /** 读取系统 StatusIconContainer 当前可见子 View，生成自绘状态栏用的纯数据快照。 */
    private fun refreshStatusBarIcons() {
        installBatteryStateReceiver()
        installBluetoothBatteryReceiver()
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
            val iconLevel = readStatusIconLevel(v, kind)
            val iconCharging = kind == "battery" && readBatteryCharging(v)
            items.add(
                QSStyleStatusIcon(
                    slot = slot,
                    kind = kind,
                    level = iconLevel,
                    charging = iconCharging,
                    powerSaver = kind == "battery" && isPowerSaveMode(),
                    lowBattery = kind == "battery" && isSystemBatteryLow(iconLevel, iconCharging),
                    btBatteryLevel = if (slot.contains("bluetooth", true)) {
                        readBluetoothMediaBatteryLevel()
                    } else -1,
                    networkType = if (kind == "mobile") readSystemNetworkTypeLabel(v) else "",
                    fallback = fallback,
                )
            )
        }
        // 飞行模式由 StatusBarSignalPolicy#setIsAirplaneMode 直接显隐 slot，不经过 IconManager 回调，
        // 这里按 Settings.Global.AIRPLANE_MODE_ON 显式校正：隐藏移动信号格、显示飞机图标；
        // 关闭飞行模式后移除可能残留的 airplane slot。
        val airplaneOn = runCatching {
            Settings.Global.getInt(hostContext()?.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        }.getOrDefault(false)
        if (airplaneOn) {
            items.removeAll { it.kind == "mobile" }
            if (items.none { it.slot.contains("airplane", true) }) {
                val airplane = QSStyleStatusIcon(slot = "airplane", kind = "icon")
                val insertAt = items.indexOfFirst { it.kind == "mobile" || it.kind == "wifi" }
                if (insertAt >= 0) items.add(insertAt, airplane) else items.add(0, airplane)
            }
        } else {
            items.removeAll { it.slot.contains("airplane", true) }
        }
        // 系统 StatusIconContainer 未暴露电池 slot 时，用 BatteryManager 补一个保证最右显示
        if (items.none { it.kind == "battery" }) {
            readBatteryFallback()?.let { items.add(it) }
        }
        statusIconsState.value = items
    }

    /**
     * 网络类型识别走系统链路（StatusBarMobileView#mState.typeId / typeContentDescription），
     * 显示文案映射为自绘字样，且 4G/LTE 跟随 Onyx 设置 system:show_fourg_icon
     * （与 MobileSignalController#mShow4gForLte 同源，默认 1 → "4G"，0 → "LTE"）；
     * 3G/H/H+ → "3G"，5G → "5G"，2G/E/G → "2G"；无服务 typeId<=0 时不显示字样。
     * 渲染由 QSStyle.kt 用自绘字体完成，不反射系统原生网络类型 Drawable。
     */
    private fun readSystemNetworkTypeLabel(v: View): String {
        val st = runCatching { findFieldDeep(v.javaClass, "mState")?.get(v) }.getOrNull() ?: return ""
        val typeId = runCatching { findFieldDeep(st.javaClass, "typeId")?.getInt(st) ?: 0 }
            .getOrDefault(0)
        val resName = typeId.takeIf { it > 0 }?.let {
            runCatching { v.resources.getResourceEntryName(it) }.getOrNull()
        }.orEmpty().lowercase()
        if (resName.isBlank()) return ""
        val desc = runCatching {
            findFieldDeep(st.javaClass, "typeContentDescription")?.get(st)?.toString()
        }.getOrNull().orEmpty().lowercase()
        val show4gForLte = runCatching {
            Settings.System.getInt(hostContext()?.contentResolver, KEY_SHOW_FOURG_ICON, 1)
        }.getOrDefault(1) == 1
        return when {
            "5g" in resName || "data_connection_5g" in desc || "5g" in desc -> "5G"
            "4g" in resName || "lte" in resName || "4g" in desc || "lte" in desc ->
                if (show4gForLte) "4G" else "LTE"
            "3g" in resName || "ic_h" in resName || "1x" in resName ||
                "3g" in desc || "3.5g" in desc || "cdma" in resName ||
                "hspa" in desc || "umts" in desc -> "3G"
            "edge" in resName || "ic_g_" in resName || "gprs" in resName ||
                "edge" in desc || "gprs" in desc -> "2G"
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
        return QSStyleStatusIcon(
            slot = "battery", kind = "battery", level = level,
            charging = charging, powerSaver = isPowerSaveMode(),
            lowBattery = isSystemBatteryLow(level, charging),
        )
    }

    private fun readStatusIconLevel(v: View, kind: String): Int {
        if (kind == "mobile") {
            // OnyxUI 11 的 MobileIconState.strengthId 是 SignalDrawable.getState(level, numLevels, inout)
            // 编码的 level，低 8 位为真实档位，0xFF 为 SignalDrawable.getEmptyState（无服务）。
            // 特殊状态（无服务 / 运营商变化等）统一映射到 overlay single_0（无格）图标；
            // 信号图标始终走自绘 overlay，不反射系统 SignalDrawable。
            val st = runCatching { findFieldDeep(v.javaClass, "mState")?.get(v) }.getOrNull()
            val strengthState = st?.let {
                runCatching { findFieldDeep(st.javaClass, "strengthId")?.getInt(st) }.getOrNull()
            }
            if (strengthState != null && strengthState >= 0) {
                val lv = strengthState and 0xFF
                return if (lv in 0..4) lv else 0
            }
            return 0
        }
        if (kind == "wifi") {
            // WifiIconState.strengthId 是 ROM WiFi 信号图标资源名，解析末尾档位数字。
            val st = runCatching { findFieldDeep(v.javaClass, "mState")?.get(v) }.getOrNull()
            val strengthId = st?.let {
                runCatching { findFieldDeep(st.javaClass, "strengthId")?.getInt(st) }.getOrNull()
            }
            val strengthName = strengthId?.takeIf { it > 0 }?.let {
                runCatching { v.resources.getResourceEntryName(it) }.getOrNull()
            }
            parseSignalLevelFromName(strengthName)?.let { return it }
            return (v as? android.widget.ImageView)?.drawable?.level?.coerceIn(0, 4) ?: 0
        }
        if (kind == "battery") {
            // 电量以 ACTION_BATTERY_CHANGED 粘性广播为准，避免 ROM 图标 level 缩放或刷新滞后
            val intent = runCatching {
                v.context.applicationContext.registerReceiver(
                    null, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                )
            }.getOrNull()
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) return (level * 100 / scale).coerceIn(0, 100)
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
        val intent = runCatching {
            v.context.applicationContext.registerReceiver(
                null, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            )
        }.getOrNull()
        if (intent != null) {
            when (intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
                BatteryManager.BATTERY_STATUS_CHARGING,
                BatteryManager.BATTERY_STATUS_FULL -> return true
                BatteryManager.BATTERY_STATUS_DISCHARGING,
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> return false
            }
        }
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

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.view.animation.Interpolator

/**
 * 初/末曲度 + 控制点横向位置 → 三次贝塞尔插值器（Launcher3【启动】动画 X/Y/缩放专用）。
 *
 * ## 为什么是贝塞尔而不是弹簧
 *
 * 启动动画走 QuickstepAppTransitionManagerImpl$6，由 ValueAnimator 驱动 6 个 FloatProp，
 * 其中 mDx/mDy/mScale 的曲线完全由 **Interpolator** 决定，而 ROM 原生插值器本身就是贝塞尔：
 * ```
 *   AGGRESSIVE_EASE  = PathInterpolator(0.2, 0, 0, 1)   // mDx/mDy
 *   EXAGGERATED_EASE = 两段 cubic Path 拼成的贝塞尔       // mScale
 * ```
 * 因此「改曲线形状 = 换贝塞尔插值器」才是与系统同语言的正确调节方式。
 * 早前的「刚度/阻尼 → 伪弹簧」是把物理参数硬映射成带过冲的分段曲线，越调越乱，已弃用。
 *
 * ## 四个控制点自由度
 *
 * 三次贝塞尔 P0=(0,0) P1=(x1,y1) P2=(x2,y2) P3=(1,1)：
 *  - **x1/x2（横向位置）**：控制缓动的「时间分布」，即观感上的加速度/速度感
 *    （把控制点左移＝更早完成＝感觉更快，右移＝更晚完成＝感觉更慢）。默认 0.28/0.72。
 *  - **y1/y2（曲度）**：控制缓动的「数值分布」，即初段/末段的陡缓。
 * 缩略值统一用 0..100 存 x*100 / y*100，-1 = 跟随系统（该维度用默认值，完全不干预）。
 *
 * ## 「不破坏曲线」的单调/无回弹保证
 *
 * x1,x2 ∈ [0,1] 时 X'(t)=3[(1-t)²x1 + 2(1-t)t(x2−x1) + t²(1−x2)] ≥ 0 恒成立，
 * 故 X(t) 单调不减（**无需 x1<x2**，与 CSS cubic-bezier 只约束 x∈[0,1] 一致）；
 * y1,y2 ∈ [0,1] 时 Y(t) 同样单调且恒在 [0,1]。二者合成 Y(X)：
 * ```
 *   单调不减、恒在 [0,1]、过 (0,0) 与 (1,1) ⇒ 数学上不可能过冲 / 回弹
 * ```
 * 所以拖动圆点无论怎么改 x/y（只要在 0..100 内），曲线都保持有效、终值精确 1.0，
 * 不会重演首帧瞬移或过冲被系统销毁的问题。
 *
 * -1（跟随系统）时调用方应**完全不生成**插值器，保留 ROM 原曲线，不用默认值覆盖。
 * 只调其中一项时，其余项用对应默认值作为近似 ROM 的中性基准。
 *
 * 本类同时被 hook 侧（生成 Interpolator）与 UI 侧（预览曲线）共用，保证「所见即所得」。
 */
object EasingCurve {

    /** 默认控制点横坐标：起步点 28%、收尾点 72%（严格递增）。 */
    private const val X1 = 0.28f
    private const val X2 = 0.72f

    /** 只调单项时，另一项的近似-ROM 中性基准。 */
    const val DEFAULT_START = 48
    const val DEFAULT_END = 55

    /** 控制点横坐标默认值（0.28 / 0.72 的 0..100 编码），x=-1 时使用。 */
    const val DEFAULT_X1 = 28
    const val DEFAULT_X2 = 72

    /**
     * 滑块值（0~100）→ 控制点纵坐标，锁死在 [0,1]（这是无回弹的关键）。
     */
    fun controlY1(start: Int): Float = (start.coerceIn(0, 100) / 100f)
    fun controlY2(end: Int): Float = (end.coerceIn(0, 100) / 100f)

    /** 滑块值（0~100）→ 控制点横坐标，锁死在 [0,1]（这是曲线为合法函数的关键）。 */
    fun controlX1(x1: Int): Float = (x1.coerceIn(0, 100) / 100f)
    fun controlX2(x2: Int): Float = (x2.coerceIn(0, 100) / 100f)

    /** 三次贝塞尔基函数（t ∈ [0,1]，端点 0/1 固定）。 */
    private fun bez(t: Float, p1: Float, p2: Float): Float {
        val mt = 1f - t
        return 3f * mt * mt * t * p1 + 3f * mt * t * t * p2 + t * t * t
    }

    /** 旧签名（默认横坐标）→ 新重载，保持其它调用方兼容。 */
    fun valueAt(input: Float, start: Int, end: Int): Float =
        valueAt(input, start, end, DEFAULT_X1, DEFAULT_X2)

    /**
     * 给定归一化时间 input（横轴 0~1），返回插值比例（纵轴）。
     * 先二分求 t 使 bezX(t) = input，再取 bezY(t) 并钳到 [0,1]。
     * x1/x2 < 0 时各自调整到默认 0.28 / 0.72；start/end < 0（跟随系统档）时
     * 调整到 DEFAULT_START(48)/DEFAULT_END(55)——必须与预览 offPreviewSpec 及
     * CurveEditorWidget 的 -1 调整完全同款，否则 hook 曲线会塌成控制点纵坐标 0
     * （极端贴底），与预览中性曲线不符，表现为「预览正常但 hook 缩放曲线没跟着应用」。
     */
    fun valueAt(input: Float, start: Int, end: Int, x1: Int, x2: Int): Float {
        val x = input.coerceIn(0f, 1f)
        val y1 = controlY1(if (start < 0) DEFAULT_START else start)
        val y2 = controlY2(if (end < 0) DEFAULT_END else end)
        val cx1 = if (x1 < 0) X1 else controlX1(x1)
        val cx2 = if (x2 < 0) X2 else controlX2(x2)
        var lo = 0f
        var hi = 1f
        repeat(40) {
            val mid = (lo + hi) * 0.5f
            if (bez(mid, cx1, cx2) < x) lo = mid else hi = mid
        }
        return bez((lo + hi) * 0.5f, y1, y2).coerceIn(0f, 1f)
    }

    /** 旧签名（默认横坐标）→ 新重载，保持其它调用方兼容。 */
    fun interpolator(start: Int, end: Int): Interpolator =
        interpolator(start, end, DEFAULT_X1, DEFAULT_X2)

    /**
     * 采样成查找表包装为 Interpolator（避免每帧二分求根）。
     * 无回弹设计：表值恒在 [0,1]，首尾精确 0/1。
     */
    fun interpolator(start: Int, end: Int, x1: Int, x2: Int): Interpolator {
        val samples = 64
        val table = FloatArray(samples + 1)
        for (i in 0..samples) {
            table[i] = valueAt(i.toFloat() / samples, start, end, x1, x2)
        }
        table[0] = 0f
        table[samples] = 1f
        return object : Interpolator {
            override fun getInterpolation(input: Float): Float {
                val x = input.coerceIn(0f, 1f) * samples
                val idx = x.toInt().coerceIn(0, samples - 1)
                val frac = x - idx
                val a = table[idx]
                val b = table[idx + 1]
                return a + (b - a) * frac
            }
        }
    }
}

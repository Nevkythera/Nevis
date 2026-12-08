package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.view.animation.Interpolator

/**
 * 刚度 / 阻尼 → 可控分段弹簧曲线（仅用于 launcher 图标转场；不接入 system_server 跨 Activity 动画）。
 *
 * 设计约束（真机踩坑记录见 LauncherIconAnimHooks 顶注）：
 *  - 严格从 0 起、末值精确回 1.0。256 曾把上升段写成 `1+A*u^p`，首帧就跳到 ~1，
 *    造成「动画被吞」；257 改为 `(1+A)*smoothstep(u)^p`。
 *  - 过冲幅度 A 硬上限 22%，避免窗口 / 图标冲出目标太远。
 *  - 滑块未调（-1）时调用方应保持 ROM 原曲线，不要用本类生成默认曲线覆盖。
 */
object SpringCurve {

    /** 刚度物理值上限（滑块 max）。 */
    const val MAX_STIFFNESS = 2000
    /** ROM 桌面手势弹簧默认值（反编译实证，-1=跟随系统时使用）。 */
    const val ROM_STIFFNESS = 800f
    const val ROM_DAMPING = 0.6f

    /**
     * 刚度：存储值直接作为物理 stiffness（1f~2000f），不再做 0~100 映射。
     * -1（跟随系统）返回 ROM 默认，便于构造插值器兜底。
     */
    fun mapStiffness(v: Int): Float = if (v < 0) ROM_STIFFNESS else v.coerceIn(1, MAX_STIFFNESS).toFloat()

    /**
     * 阻尼：存储的是百分比（1~250），物理阻尼比 = 百分比 ÷ 100 → 0.01~2.5。
     * -1（跟随系统）返回 ROM 默认 0.6f。
     */
    fun mapDamping(v: Int): Float = if (v < 0) ROM_DAMPING else (v.coerceIn(1, 250) / 100f)

    /**
     * @param overshoot true=几何量（允许冲到 1+A 再回落）；false=alpha / 需要单调的量
     */
    fun interpolator(stiffness: Float, damping: Float, overshoot: Boolean): Interpolator {
        val samples = 64
        val table = FloatArray(samples + 1)
        for (i in 0..samples) {
            table[i] = value(i.toFloat() / samples, stiffness, damping, overshoot)
        }
        table[samples] = 1f
        return object : Interpolator {
            override fun getInterpolation(input: Float): Float {
                val x = input.coerceIn(0f, 1f) * samples
                val idx = x.toInt().coerceIn(0, samples - 1)
                val frac = x - idx
                val a = table[idx]
                val b = table[idx + 1]
                return (a + (b - a) * frac).coerceAtLeast(0f)
            }
        }
    }

    fun value(t: Float, stiffness: Float, damping: Float, overshoot: Boolean): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        // 阻尼比可到 2.5（过阻尼）：1-damping 会为负，必须钳到 0，避免过冲量变负
        // 造成曲线在 [tPeak,1] 区间冲到 1 以下、末帧又跳回 1 的破形。
        val a = (0.02f + 0.20f * (1f - damping)).coerceAtLeast(0f)
        // 刚度范围 1~2000，按 2000 归一：刚度越大 kNorm 越大 → 上升越陡、峰值越早。
        val kNorm = (stiffness / MAX_STIFFNESS.toFloat()).coerceIn(0f, 1f)
        val power = 1.4f + 0.6f * (1f - kNorm)
        val tPeak = 0.58f - 0.16f * kNorm

        if (t < tPeak) {
            val u = t / tPeak
            val smooth = u * u * (3f - 2f * u)
            val rise = Math.pow(smooth.toDouble(), power.toDouble()).toFloat()
            return if (overshoot) (1f + a) * rise else rise.coerceIn(0f, 1f)
        }
        if (!overshoot) return 1f
        val u = (t - tPeak) / (1f - tPeak)
        val fall = (1f - u) * (1f - u) * (1f + 2f * u)
        return 1f + a * fall
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.view.animation.Animation
import android.view.animation.Interpolator
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo

/**
 * 精细调节曲线模型：把一个「总体」贝塞尔插值器解藕成 5 路**独立**插值器
 * （X 位移 / Y 位移 / 缩放 / 旋转 / 不透明度），每路各自一条贝塞尔 + 一个「速率」。
 *
 * ## 为什么 key 用「前缀 + 生成」而不是逐条注册常量
 *
 * 5 个动画合计 14 个插值器组，精细模式每组要 5 路 × (4 控制点 + 1 速率) + 模式 + 总时长
 * = 27 个键，共约 378 个键。若每个键都在 [com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig]
 * 里声明字段 + 注册 SCOPE_TAGS/CONFIG_LABELS，迟早撞上 JVM `num_parameters=u1`(255) 的上限。
 * 这里把这些**纯数值子项**按字符串前缀程序生成，直接走 [XposedRepo] / hook 的
 * `readInt(key, def)` 通道（与既有 `at_`/`ra_` 曲线数值一样，本就不进 pending、不进
 * SCOPE_TAGS、不进搜索索引），既不占字段、也不占注册位 —— 这就是注册扩容的根本解法。
 *
 * ## 速率语义
 *
 * `rate` 存百分整数 1..100，100 = 1.00x = 占满总时长；某路实际时长 =
 * `总时长 × rate / 100`。因此最高 1x，可让某路比总时长更早结束（如不透明度 0.4x）。
 *
 * ## 总体 / 精细
 *
 * `mode`=0（总体，默认）：hook 与预览走**原有**单贝塞尔 + 淡变倍率逻辑，行为完全不变；
 * `mode`=1（精细）：5 路各自贝塞尔与速率，alpha 用不透明度曲线本身（不再用线性 + 淡变倍率）。
 */
object FineCurve {
    const val MODE_OVERALL = 0
    const val MODE_FINE = 1

    /** 5 路维度代号：位移 X / 位移 Y / 缩放 / 旋转 / 不透明度。 */
    const val DIM_X = "x"
    const val DIM_Y = "y"
    const val DIM_SCALE = "s"
    const val DIM_ROT = "r"
    const val DIM_ALPHA = "a"
    val DIMS = listOf(DIM_X, DIM_Y, DIM_SCALE, DIM_ROT, DIM_ALPHA)

    const val RATE_MIN = 1
    const val RATE_MAX = 100          // 1.00x
    const val RATE_DEFAULT = 100      // 默认占满总时长
    const val TOTAL_DUR_MIN = 1
    const val TOTAL_DUR_MAX = 2000

    // ---- key 生成（前缀 + 维度 → 字符串键）----
    fun modeKey(prefix: String) = "${prefix}_fc_mode"
    fun totalDurKey(prefix: String) = "${prefix}_fc_tdur"
    fun bx1(prefix: String, dim: String) = "${prefix}_fc_${dim}_bx1"
    fun by1(prefix: String, dim: String) = "${prefix}_fc_${dim}_by1"
    fun bx2(prefix: String, dim: String) = "${prefix}_fc_${dim}_bx2"
    fun by2(prefix: String, dim: String) = "${prefix}_fc_${dim}_by2"
    fun rate(prefix: String, dim: String) = "${prefix}_fc_${dim}_rate"

    /** 某组全部 key（草稿播种用）。 */
    fun allKeys(prefix: String): List<String> = buildList {
        add(modeKey(prefix))
        add(totalDurKey(prefix))
        DIMS.forEach { d ->
            add(bx1(prefix, d)); add(by1(prefix, d))
            add(bx2(prefix, d)); add(by2(prefix, d))
            add(rate(prefix, d))
        }
    }

    /** 单键默认值：模式/总时长/速率/4 个控制点。 */
    fun defaultValue(key: String, defTotalDur: Int): Int = when {
        key.endsWith("_fc_mode") -> MODE_OVERALL
        key.endsWith("_fc_tdur") -> defTotalDur.coerceIn(TOTAL_DUR_MIN, TOTAL_DUR_MAX)
        key.endsWith("_rate") -> RATE_DEFAULT
        else -> -1  // 4 个贝塞尔控制点：-1 = 跟随系统（EasingCurve 中性基准）
    }

    /**
     * 从偏好仓库读取某组的全部精细键，作为草稿初始值。
     * @param defaults 前缀 → 该组「总动画时长」默认值（一般取原总体模式 duration 的已应用值）。
     */
    fun draftValues(repo: XposedRepo, defaults: Map<String, Int>): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        defaults.forEach { (p, defDur) ->
            allKeys(p).forEach { k -> out[k] = repo.getInt(k, defaultValue(k, defDur)) }
        }
        return out
    }

    /** 从草稿取值闭包读取某组全部精细键（预览 / 播种共用）。 */
    fun draftValuesFrom(get: (String) -> Int, prefix: String, defTotalDur: Int): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        allKeys(prefix).forEach { k -> out[k] = get(k) }
        return out
    }

    /**
     * 预设模板切换时同步的「精细模式中性基线」。
     *
     * 预设本质上是**总体调节**时代的模板（一条曲线 + 淡变倍率），它只描述总体参数。
     * 解藕后若使用者在精细模式下选预设，hook 读的是 `_fc_*` 精细键、与预设无关 —— 表现为
     * 「选了预设动画却没变」。因此每个 presetValues 都叠加本基线：
     *  - mode 复位为总体（0）⇒ 预设立即生效可见，分段开关同步切回「总体调节」；
     *  - 总时长对齐该段 preset 时长；
     *  - 5 路控制点全部 -1（跟随系统）+ 速率 1x ⇒ 精细模式是干净起点，使用者再逐路搭建。
     *
     * @param duration 该段预设的时长（ms），即原总体曲线时长。
     */
    fun presetNeutralValues(prefix: String, duration: Int): Map<String, Int> = buildMap {
        put(modeKey(prefix), MODE_OVERALL)
        put(totalDurKey(prefix), duration.coerceIn(TOTAL_DUR_MIN, TOTAL_DUR_MAX))
        DIMS.forEach { d ->
            put(bx1(prefix, d), -1)
            put(by1(prefix, d), -1)
            put(bx2(prefix, d), -1)
            put(by2(prefix, d), -1)
            put(rate(prefix, d), RATE_DEFAULT)
        }
    }

    /** 某一路的 4 控制点 + 速率。 */
    data class DimCurve(
        val y1: Int, val y2: Int, val x1: Int, val x2: Int, val rate: Int,
    ) {
        fun interpolator(): Interpolator = EasingCurve.interpolator(y1, y2, x1, x2)

        /** 本路实际时长 = 总时长 × rate/100。 */
        fun durationMs(totalDurMs: Long): Long =
            (totalDurMs * rate.coerceIn(RATE_MIN, RATE_MAX) / 100f)
                .toLong().coerceIn(1L, TOTAL_DUR_MAX.toLong())
    }

    /** 一组解析结果：模式 + 总时长 + 5 路曲线。 */
    data class Resolved(
        val mode: Int,
        val totalDurMs: Long,
        val dims: Map<String, DimCurve>,
    ) {
        val isFine: Boolean get() = mode == MODE_FINE

        operator fun get(dim: String): DimCurve = dims.getValue(dim)

        /**
         * 取某路的 (插值器, 时长)：精细模式用该路自身曲线与速率；
         * 总体模式调整到调用方给的单曲线 `fallbackInterpolator` / `fallbackDuration`。
         */
        fun use(dim: String, fallbackInterpolator: Interpolator, fallbackDurationMs: Long): Pair<Interpolator, Long> =
            if (isFine) {
                val d = dims.getValue(dim)
                d.interpolator() to d.durationMs(totalDurMs)
            } else {
                fallbackInterpolator to fallbackDurationMs
            }
    }

    /**
     * hook 侧：把某一路的 (插值器, 时长) 套用到一个子动画上，并统一 fill 语义。
     * 总体模式调整到调用方给的 `fallbackInterpolator` / `fallbackDurationMs`（= 旧行为），
     * 精细模式用该路自身曲线与 `总时长 × rate`。
     */
    fun style(
        resolved: Resolved,
        a: Animation,
        dim: String,
        fallbackInterpolator: Interpolator,
        fallbackDurationMs: Long,
    ) {
        val (interpolator, durationMs) = resolved.use(dim, fallbackInterpolator, fallbackDurationMs)
        a.duration = durationMs
        a.interpolator = interpolator
        a.setFillEnabled(true)
        a.fillBefore = true
        a.fillAfter = true
    }

    /**
     * 从 hook 的 `readInt(key, def)` 闭包解析一组。控制点缺省 -1（跟随系统中性）。
     */
    fun resolve(
        read: (String, Int) -> Int,
        prefix: String,
        defTotalDur: Int,
    ): Resolved {
        val mode = read(modeKey(prefix), MODE_OVERALL).coerceIn(MODE_OVERALL, MODE_FINE)
        val total = read(totalDurKey(prefix), defTotalDur)
            .coerceIn(TOTAL_DUR_MIN, TOTAL_DUR_MAX).toLong()
        val dims = DIMS.associateWith { d ->
            DimCurve(
                y1 = read(by1(prefix, d), -1).coerceIn(-1, 100),
                y2 = read(by2(prefix, d), -1).coerceIn(-1, 100),
                x1 = read(bx1(prefix, d), -1).coerceIn(-1, 100),
                x2 = read(bx2(prefix, d), -1).coerceIn(-1, 100),
                rate = read(rate(prefix, d), RATE_DEFAULT).coerceIn(RATE_MIN, RATE_MAX),
            )
        }
        return Resolved(mode, total, dims)
    }

    // ------------------------------------------------------------------ 预览辅助

    /** 一帧 5 路独立进度（各 0..1），供预览按维度分别套用位移/缩放/旋转/不透明度。 */
    data class Progress(
        val x: Float, val y: Float, val s: Float, val r: Float, val a: Float,
    ) {
        companion object {
            /** 总体模式：5 路全部同一进度 k（保持旧观感）。 */
            fun uniform(k: Float) = Progress(k, k, k, k, k)
        }
    }

    /**
     * 精细模式下，由单一线性时钟 clock(0..1) 求某组 5 路独立进度。
     *
     * 与 hook 完全同构：某路动画在 `总时长 × rate` 内跑完自己的贝塞尔；
     * 归一化到总时钟即 `localT = clock / rate`（clamp 0..1），再代入该路贝塞尔求值。
     * rate=1.00x 时 localT=clock，占满全程；rate=0.40x 时 40% 时刻即到终值并保持。
     *
     * @param get 草稿取值闭包 `(key) -> Int`
     */
    fun progressAt(clock: Float, get: (String) -> Int, prefix: String): Progress {
        fun k(dim: String): Float {
            val rate = get(rate(prefix, dim)).coerceIn(RATE_MIN, RATE_MAX) / 100f
            val localT = (clock / rate).coerceIn(0f, 1f)
            return EasingCurve.valueAt(
                localT,
                get(by1(prefix, dim)), get(by2(prefix, dim)),
                get(bx1(prefix, dim)), get(bx2(prefix, dim)),
            )
        }
        return Progress(k(DIM_X), k(DIM_Y), k(DIM_SCALE), k(DIM_ROT), k(DIM_ALPHA))
    }
}

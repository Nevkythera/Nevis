package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.pixelclock

import android.animation.ValueAnimator
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.View
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.util.MonetColors
import java.util.Calendar

/**
 * Pixel 风格可变字体锁屏时钟（纯自绘 View，运行于 SystemUI 进程）。
 *
 * 严格复刻 COE PixelClockHostView / NumOverlapClockView 的形变位移与堆叠渲染机制
 * （见反编译 one.dot.couiexpressive.hooks.systemui，分析见 COE_LOCKSCREEN_CLOCK_ANALYSIS.md）。
 *
 * ## 核心：一套字形 + 形变位移（不是显隐切换，不是双时钟）
 * 无论有无通知，画的都是同一组 4 位数字 + 冒号字形，每个字形持有一个
 * [GlyphTarget]（x/y/scale/alpha）。场景切换时用 ValueAnimator(0..1) 在
 * 两套目标之间补间——这正是 COE applyTarget() 的 translationX/Y + scaleX/Y + alpha 动画。
 * 由于 Android 11 无原生大小双时钟，本类把「田字格大钟 → 左上单行小钟」完整做在
 * 这一个 View 内，不依赖系统的 mBigClockContainer 淡出机制。
 *
 * ## 场景（Scene）
 *  - [Scene.LARGE]（progress=0，无通知）：HH / MM 上下两行田字格，居中偏上；
 *  - [Scene.COMPACT]（progress=1，有通知）：HH:MM 单行，移到左上，给下方通知让位；
 *  - AOD（darkAmount>0.5）：字号与字重按 COE aod 预设修正，并有防烧屏偏移。
 * 场景由 [setHasNotifications] 驱动，切换触发 550ms 形变动画。
 *
 * ## 视觉风格（Style）
 *  - [Style.SIMPLE]  ：Google Sans Flex 可变字体实心字（COE large/compact 字形）；
 *  - [Style.OVERLAP] ：COE NumOverlapClockView 超粗圆润数字 + DST_OUT 编织挖空叠压。
 *
 * ## 尺寸自适应（★ 用户硬约束：零绝对值 ★）
 * 所有尺寸一律 = View 实测宽/高 × 无量纲比例；字宽/字高由 Paint.getTextBounds /
 * FontMetrics 在运行时实测反推。不含任何 dp/px 常数、不含设计 dpi、不含基准宽度。
 * 因此不同 dpi / 不同尺寸的设备上，时钟相对屏幕的大小完全一致。
 */
class PixelClockView private constructor(
    context: Context,
    initialStyle: Style
) : View(context) {

    /** 两种视觉风格，顺序与 NevisConfig.KEY_PIXEL_CLOCK_STYLE 取值一致。 */
    enum class Style { SIMPLE, OVERLAP }
    private enum class Scene { LARGE, COMPACT }

    /** 单个字形的补间目标：位置(x,y)、缩放(scale)、透明度(alpha)。对应 COE GlyphTarget。 */
    private data class GlyphTarget(val x: Float, val y: Float, val scale: Float, val alpha: Float)

    /** 可变字体 5 路轴预设，数值对齐 COE ClockFontStyles。 */
    private data class Variation(
        val wght: Int, val wdth: Int, val rond: Int, val grad: Int, val opsz: Int
    ) {
        fun settings(): String =
            "'wght' $wght, 'wdth' $wdth, 'ROND' $rond, 'GRAD' $grad, 'opsz' $opsz, 'slnt' 0"
    }

    companion object {
        private const val NEVIS_PKG = "com.Nevkythera.OnyxUIEnhance.Nevis"
        private const val FONT_PATH =
            "fonts/GoogleSansFlex-VariableFont_GRAD,ROND,opsz,slnt,wdth,wght.ttf"
        private const val NUMERALS_FONT_PATH = "fonts/GoogleSansFlexClock-Numerals.ttf"
        private val METRIC_DIGITS = "0123456789".toCharArray()

        /**
         * ★★ 尺寸体系：纯相对，零绝对值 ★★
         * 所有尺寸 = View 实测宽/高 × 无量纲比例；字宽/字高由 getTextBounds /
         * FontMetrics 运行时实测。不含任何 dp/px 常数、不含设计 dpi、不含基准宽度。
         */
        private const val TEXT_RATIO = 0.42f                // COE setClockBaseSize(width×0.42) —— 仅作基准上限，实际字号由双约束反推
        /**
         * ★ SIMPLE 展开态字号 = 宽/高双约束反推（★ 对齐已写好的 OVERLAP 堆叠样式 ★）★
         * 用户反馈 SIMPLE 田字格「位置和大小错位」，要求对齐堆叠样式。两套样式同为
         * fill_parent 全屏宽、同样挂 big_clock_container，故直接复用 OVERLAP 已调好的
         * 相对占比口径：一行占屏宽 0.92、两行占屏高 0.56、顶部 height×0.13，
         * 且字号「完全由双约束反推」——与 STACK_ROW_WIDTH/HEIGHT_FRACTION 同值、无 base×cap 天花板。
         * 田字格仍是 2×2 标准排布（非堆叠编织），仅位置/大小基准与堆叠一致。纯相对、零绝对 dp。
         */
        private const val LARGE_ROW_WIDTH_FRACTION = 0.92f   // 一行两数字占屏宽：对齐 STACK_ROW_WIDTH_FRACTION
        private const val LARGE_TWO_ROW_HEIGHT_FRACTION = 0.56f // 两行含行距占屏高：对齐 STACK_ROW_HEIGHT_FRACTION

        /**
         * 堆叠时钟（OVERLAP）全相对布局。比例来自 COE NumOverlapClockView#prepareFrame：
         *   fMax2/fMax3 = 单字 ink 宽/高 + 2×density（density = 字号 × STACK_DENSITY_RATIO）
         *   f3 = 1.8×fMax2   行宽
         *   f4 = 1.85×fMax3  行高
         *   f5 = 0.8×fMax2   第二列右移
         *   f6 = 0.85×fMax3  第二行下移
         * 字号不再用 COE 的绝对 largeFontSize(150/170/200)，而由「一行占屏宽比例」与
         * 「两行占屏高比例」反推，再取较小者 —— 既自适应，也不会像绝对字号那样忽大忽小。
         *   wUnit = getTextBounds("8") @ textSize=100 / 100  （运行时实测，无量纲）
         *   tsByWidth  = width  × 0.92 / (1.8  × (wUnit + 2×d))
         *   tsByHeight = height × 0.56 / (1.85 × (hUnit + 2×d))
         *   ts = min(tsByWidth, tsByHeight)
         */
        private const val STACK_ROW_WIDTH_RATIO = 1.8f      // COE f3 = 1.8 × fMax2
        private const val STACK_ROW_HEIGHT_RATIO = 1.85f    // COE f4 = 1.85 × fMax3
        // COE 原生偏移 f5=0.8×fMax2 / f6=0.85×fMax3 —— 重叠仅 20%/15%，
        // 这是 DST_OUT 编织切断能露出背景缝隙的关键：重叠太多(如 0.62/0.66)会把超粗字形
        // 糊成一团、挖空缝随即被后画字形重填，视觉上「裁切消失」且成了规整田字。
        private const val STACK_SHIFT_X_RATIO = 0.8f        // COE f5：右列右移 0.8×字宽
        private const val STACK_SHIFT_Y_RATIO = 0.85f       // COE f6：下排下移 0.85×字高
        private const val STACK_SKEW_Y_RATIO = 0.14f        // 右列额外下移，形成「左边偏上、右边偏下」错落（用户诉求）
        // COE setCutWidth(fMax2*0.1)。展开态(LARGE)按用户要求对齐 COE 的窄缝 0.10；
        // 折叠态(COMPACT)数字用全宽 advance 排列、彼此几乎不交叠，挖空笔太窄就够不着
        // 相邻字形边缘 → 切不出编织缝、视觉上"不堆叠"。故折叠态单独放宽到 0.16 恢复叠压感。
        // 两者按形变进度插值，展开态/折叠态各自成立，互不牺牲。
        private const val STACK_CUT_RATIO_LARGE = 0.10f
        private const val STACK_CUT_RATIO_COMPACT = 0.16f
        private const val STACK_DENSITY_RATIO = 0.06f       // density = 字号 × 该比例（数字加粗，纯相对）
        /** AOD 防烧屏位移步长：以「一个描边宽度」为单位（纯相对、零绝对 dp），随实测字号自适应。 */
        private const val BURN_IN_STROKE_RATIO = 1.0f
        private const val STACK_ROW_WIDTH_FRACTION = 0.92f  // 一行占屏宽（大钟要够大）
        private const val STACK_ROW_HEIGHT_FRACTION = 0.56f // 两行占屏高（给状态栏/电量留白）
        private const val STACK_COMPACT_WIDTH_FRACTION = 0.72f // compact 单行占屏宽（收紧避免右端溢出屏幕；0.82→0.72 更紧凑）
        // COMPACT 场景数字步进整体收紧比例（<1 让相邻字形产生交叠，恢复图二那种紧凑交叠编织小钟）。
        // 仅作用于折叠态相邻数字的排布步进，冒号仍全宽以保留两侧裁切缝。
        private const val STACK_COMPACT_ADVANCE_RATIO = 0.82f
        private const val OVERLAP_COMPACT_LEFT_RATIO = 0.08f // OVERLAP compact 单行起点（靠左上，不再偏右）
        // COE compactAdvance(3) = widths[3]×0.75：收紧【分十位】压向冒号/分个位，冒号取全宽。
        // 此前误把 0.75 用在冒号上 → 冒号被压窄、与分十位脱离，DST_OUT 挖空笔够不着，冒号无裁切缝。
        private const val STACK_COMPACT_TENS_ADVANCE_RATIO = 0.75f
        // 通知态：冒号及其右侧字符（i=2/3/4）相对左半部分左移的比例（相对单字 ink 宽 fMax2）。
        // 目的是让冒号 ink 压到左边时个位(i=1)右缘，配合 overlaps[1] 加入 i=2，
        // 用冒号作 DST_OUT 源挖出「左边数字被冒号裁切」的缝；该缝与右侧「冒号被分十位裁切」
        // 同由 cutWidth 决定，视觉对称对齐。纯相对量（无绝对 dp），随形变进度 p 生效。
        private const val STACK_COMPACT_COLON_LEFT_SHIFT_RATIO = 0.20f
        private const val STACK_TOP_FRACTION = 0.13f        // 大钟顶部起点比例

        /**
         * COE 字形缩放（GlyphTarget.scale，作用于 textSize=width*0.42 之上）：
         * LARGE 亮屏 = 1.0 / AOD = 0.9；COMPACT 亮屏 = 0.3809524 / AOD = 0.4047619。
         * ★ 关键：0.82 不是字号系数，而是 LARGE 两行之间的「行距系数」
         *   （COE calculateGlyphTargets: f7 = f2 * 0.82 * f6）。此前误用为字号，导致大钟偏小 18%。
         */
        private const val LARGE_GLYPH_SCALE = 1.0f
        private const val LARGE_AOD_SCALE = 0.90f
        private const val LARGE_ROW_GAP_RATIO = 0.82f
        private const val COMPACT_GLYPH_SCALE = 0.3809524f
        private const val COMPACT_AOD_SCALE = 0.4047619f

        /**
         * 顶部/字距比例（对齐 calculateGlyphTargets 的结构，仅保留无量纲部分）。
         * COE 原用 dp(-10)/dp(8)/dp(32) 等绝对偏移；这里全部折算为「相对宽度的无量纲比例」
         * （数值即 原dp值/设计基准宽，但仅作为比例使用，乘实测 width 得偏移，跨 dpi 一致）。
         */
        /** 大钟顶部起点：对齐 OVERLAP 堆叠的 STACK_TOP_FRACTION=0.13（此前 0.242 偏下导致位置错位）。 */
        private const val LARGE_TOP_RATIO = 0.13f
        private const val LARGE_TOP_OFFSET_RATIO = -0.007861f
        private const val LARGE_AOD_TOP_OFFSET_RATIO = -0.018868f
        /** SIMPLE 单行起点：对齐 OVERLAP 堆叠的 0.08（此前 0.25 偏右，用户要求位置一致）。 */
        private const val COMPACT_LEFT_RATIO = 0.08f
        private const val COMPACT_LEFT_OFFSET_RATIO = 0.006289f
        private const val COMPACT_AOD_LEFT_OFFSET_RATIO = 0.007861f
        private const val COMPACT_TOP_RATIO = 0.105f
        private const val COMPACT_TOP_OFFSET_RATIO = 0.025157f
        private const val COMPACT_AOD_TOP_OFFSET_RATIO = 0.019654f
        /**
         * ★ SIMPLE 标准字符边距★（相对单字 ink 宽的无量纲比例，展开态/单行态共用）。
         * 用户要求「每个数字的间隔按标准边距同等处理」：所有字符一视同仁，每字符之后
         * 统一加同一段正边距，对齐 OVERLAP 堆叠每字符 ink + 2×density 的等边距口径。
         * 展开态田字格两数字之间、单行态 4 数字+冒号之间均用本常量（单一事实来源）：
         * 展开态不再用负字距 LARGE_TRACKING 收紧，单行态不再对冒号两侧单独放大间距。
         * 冒号自身仍取窄 advance（cW≈0.35×dW）。
         */
        private const val CHAR_GAP_RATIO = 0.08f
        /**
         * ★ 通知态（单行 HH:MM）字符边距★：用户要求「通知态间隔收紧约一半」，
         * 但展开态田字格边距要保持不变，故不复用 [CHAR_GAP_RATIO]，单独取约一半值。
         * 展开态仍用 CHAR_GAP_RATIO，两者独立，互不干扰。
         */
        private const val COMPACT_CHAR_GAP_RATIO = 0.04f

        /**
         * ★ AOD 过渡「物理位移+缩放」★（对齐 COE applyTarget 的 translation+scale 动画）。
         * COE AOD_LARGE_CLOCK_Y_OFFSET_DP=-24 折算成相对 View 高度的无量纲比例；
         * LARGE 态 AOD 整体上移该比例，配合 0.9 缩放形成连贯物理位移。
         * 全部相对量，零绝对 dp/px。
         */
        private const val AOD_LARGE_Y_OFFSET_RATIO = 0.025f
        /**
         * ★ COE AOD 四角炸开（NumOverlapClockView.prepareFrame dozing 分支）★
         * COE: f8 = fMax3 × 0.25（垂直）、f9 = fMax2 × 0.10（水平）；
         * 时十(0)上移 f8、时个(1)右移 f9、分十(3)左移 f9、分个(4)下移 f8（冒号不动）。
         * 逐数字方向各异，无法用外层统一 geo 表达，故在坐标层按 dozeGeom 逐帧插值——
         * 与外层缩放/位移同源、同步、首帧尾帧零跳变。仅 LARGE(stacked) 态生效。
         */
        private const val AOD_BURST_VERTICAL_RATIO = 0.25f
        private const val AOD_BURST_HORIZONTAL_RATIO = 0.10f
        /** 缩放锚点（时钟区域视觉中心）的纵向比例：LARGE 田字格中心 / COMPACT 单行中心。 */
        private const val DOZE_PIVOT_Y_LARGE = 0.30f
        private const val DOZE_PIVOT_Y_COMPACT = 0.15f

        /** COE ClockMotion 插值器 PathInterpolator(0.4,0,0.2,1) 的两段贝塞尔近似。 */
        private val CLOCK_INTERPOLATOR: Interpolator = PathInterpolator(
            android.graphics.Path().apply {
                moveTo(0f, 0f)
                cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
                cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
            }
        )
        /** COE PixelClockHostView.TRANSITION_DURATION = 550ms。 */
        private const val MORPH_DURATION_MS = 550L

        /**
         * 通知占位口径（★ 纯相对 ★）：getPreferredY 返回 totalHeight × 本比例。
         * AOSP 11 实证链路：preferredY 越大 → stackScrollerPadding 越大 → 通知越靠下。
         * 用户纠正的根因：时钟容器占位太大把通知顶到屏底；通知态时钟缩小时占位必须
         * 随之平滑收缩，让下方通知容器上来，清空后恢复。故占位随形变进度插值：
         *  - sceneProgress=0（LARGE 田字格大钟）：占位基准，比例较大（"原样"）；
         *  - sceneProgress=1（COMPACT 左上单行小钟）：占位收缩，比例较小（通知上来）。
         * 布尔突变会导致通知位置跳变，因此必须按连续形变进度 lerp。
         */
        private const val PREFERRED_Y_LARGE_RATIO = 0.18f
        private const val PREFERRED_Y_COMPACT_RATIO = 0.02f

        /**
         * 通知栈 padding 最终压缩口径（★ 兜底、纯相对 ★）。
         *
         * AOSP 11 的通知位置最终由 NotificationStackScrollLayout.setIntrinsicPadding(int) 落地，
         * 其值来自 KeyguardClockPositionAlgorithm.run() 的 stackScrollerPadding。该算法内部有
         * estimateKeyguardStackPadding() 覆盖分支，会把偏小的 padding 强行抬高——这正是此前
         * 只调 getPreferredY 比例却始终"通知占位不生效"的隐藏根因。
         *
         * 故在最终落点 setIntrinsicPadding 上按形变进度做二次压缩：
         *  - sceneProgress=0（LARGE 无通知）：scale=1.0，完全放行系统原值，不动原生布局；
         *  - sceneProgress=1（COMPACT 有通知）：scale=COMPACT，把通知起点压到小钟下方紧邻处；
         *  - 中间按进度线性插值，形变每一帧都平滑跟随，无跳变。
         *
         * 这是相对缩放（乘系统算出的 raw padding），不含任何绝对 dp/px。
         */
        // 用户反馈通知横幅与日期文字仍有明显空白，进一步压紧让通知上移贴近日期（LSPosed 实证 raw=488）。
        // 0.52→0.44→0.40：逐轮收紧，值越小 topPadding 越小、通知越贴近自绘日期行。
        private const val NOTIF_PADDING_COMPACT_SCALE = 0.40f

        /**
         * 自绘日期（纯相对）：字号 = 基准字号 × 比例；日期行在时钟下方一行。
         * LARGE：田字格下方居中；COMPACT：单行小钟下方左对齐，绝不放到时钟右侧
         * （用户明确：通知态位置不够，日期一行显示在时钟下面）。
         */
        // 展开态（LARGE 田字格）日期：用户反馈偏小，0.085 → 0.115（基准字号的相对比例，
        // 纯无量纲、跨 dpi 一致）。字号变大后 largeDateY 按 dateTs 比例下移，仍稳居时钟下方。
        private const val DATE_SIZE_RATIO_LARGE = 0.115f
        // COMPACT：相对「小钟数字字号」的比例。此前 0.90 → dateTs≈base×0.342（宽屏 ~155px），
        // 几乎与单行数字同大，用户反馈"日期太大"。下调到 0.45 → ≈base×0.17，约为数字一半。
        // 用户仍反馈通知态日期偏大，再下调到 0.35（≈base×0.13），进一步收紧。
        private const val DATE_SIZE_RATIO_COMPACT = 0.35f
        private const val DATE_MIN_SIZE_RATIO = 0.07f
        private const val DATE_GAP_RATIO = 0.12f
        private const val DATE_EDGE_RATIO = 0.04f
        /** 字形顶部对齐 y 时，ink 底部约为 y + 字高×该比例（无量纲，供日期定位到时钟下方）。 */
        private const val GLYPH_INK_BOTTOM_RATIO = 1.05f

        /** COE NumOverlapClockView.DOZE_MOVE_DURATION：AOD↔亮屏 doze 几何补间时长（750ms）。 */
        private const val DOZE_MOVE_DURATION_MS = 750L
        /** COE layoutFace：doze 描边/实心交叉淡化在前 300ms 线性走完（min(1, 750*f/300)）。 */
        private const val DOZE_FADE_DURATION_MS = 300L

        /** COE 五套字体预设（ROND=80 圆润度，AOD 降 wght 弱化烧屏）。
         *  AOD wght 原为 COE 的 100（极细弱化烧屏），用户真机反馈过细，故加粗到 280；
         *  仍显著低于亮屏 LARGE=450/COMPACT=500，保留 AOD 弱化语义与「细→粗」过渡方向感。 */
        private val BASE = Variation(450, 100, 80, 0, 144)
        private val LARGE = Variation(450, 102, 80, 0, 144)
        private val COMPACT = Variation(500, 100, 80, 15, 56)
        private val AOD_LARGE = Variation(280, 102, 80, 0, 144)
        private val AOD_COMPACT = Variation(280, 100, 80, 50, 56)

        @Volatile private var cachedTypeface: Typeface? = null
        @Volatile private var cachedNumerals: Typeface? = null

        fun create(context: Context, style: Style): PixelClockView =
            PixelClockView(context, style)

        /** 兼容旧调用签名：宽度参数已废弃，尺寸完全由 View 实测宽高相对推导。 */
        fun create(
            context: Context,
            style: Style,
            @Suppress("UNUSED_PARAMETER") deprecatedWidthPx: Int
        ): PixelClockView = PixelClockView(context, style)

        fun styleOf(v: Int): Style = if (v == 1) Style.OVERLAP else Style.SIMPLE

        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
        private fun lerp(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).toInt()
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        // COE 时钟恒为实心字：无论系统 setStyle 传 FILL 还是 STROKE。
        style = Paint.Style.FILL
    }

    /**
     * COE NumOverlapClockView 的 mask 笔（构造于第 346-348 行）：无抗锯齿 + DST_OUT。
     * 仅用于 AOD 描边层之上的「挖空层」saveLayer：把描边字内部挖空 → 只剩空心描边。
     * 亮屏层不用它（亮屏同源抗锯齿 paint，避免白块伪影）。
     */
    private val aodMaskPaint = Paint().apply { blendMode = BlendMode.DST_OUT }

    private var style: Style = initialStyle
    private var darkAmount = 0f
    /**
     * COE Frame 的两路补间量（layoutFace$lambda 第 439-455 行）：
     *  - [dozeGeom]：位置/字号/裁切等几何量，用 ClockMotion 插值器全程 750ms 补间（f）；
     *  - [dozeFade]：描边层/实心层的交叉淡化 alpha，前 300ms 线性走完（f2 = min(1,750*f/300)）。
     * 此前只有一路 dozeProgress 且几何量用 darkAmount>0.5 布尔突变，导致过渡生硬。
     */
    /** COE 几何补间量 f：0=纯亮屏，1=纯 AOD，ClockMotion 插值、750ms。 */
    private var dozeGeom = 0f
    /** COE 淡化补间量 f2：描边↔实心 alpha，前 300ms 线性。 */
    private var dozeFade = 0f
    private var dozeAnimator: ValueAnimator? = null

    /**
     * ★ AOD↔亮屏过渡 GPU 渲染★：
     * 过渡期字形内容本身不变（OVERLAP 下数字/字号/编织/颜色只依赖 sceneProgress），
     * 变的仅是几何偏移(dozeGeom)与两层 alpha(dozeFade)。此前每帧 invalidate 都让主线程
     * 重跑逐字形 drawText + Minikin shaping + DST_OUT 离屏合成 —— 这是过渡卡顿的真正根源
     * （前几轮只砍字体轴 shaping 无效，因为 drawText 本身仍在每帧执行）。
     *
     * 改为：过渡开始时把「纯亮屏稳态」与「纯 AOD 稳态」各栅格化一次到离屏 Bitmap（GPU 纹理），
     * 动画期 onDraw 只做两次 drawBitmap 交叉淡化（纯 GPU 合成），主线程零 drawText。
     * 忠实复刻 COE PixelClockHostView 两套 Frame crossfade 的过渡语义。
     */
    private var dozeLitTex: Bitmap? = null
    private var dozeAodTex: Bitmap? = null
    /** 纹理缓存签名：内容任何一项变化都需重建（时间/场景/颜色/尺寸/风格/烧屏偏移）。 */
    private var dozeTexKey = ""
    /** 供 drawBitmap 交叉淡化用的 paint（每帧只改 alpha，走 GPU）。 */
    private val dozeTexPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    /** 正在栅格化稳态纹理：此时必须让 drawOverlap 走完整 COE 路径而非轻量过渡路径。 */
    private var rasterizingTexture = false

    private var baseColor = Color.WHITE
    /**
     * 壁纸莫奈色板（AOSP SysuiColorExtractor TYPE_KEYGUARD 的 5 色渐变）。
     * COE 从壁纸主色派生 firstColor/secondColor 交替染四个数字形成深浅错落；
     * 我们直接用系统色板中不同明度的两个色做同样效果，避免混入 WHITE 变中性灰。
     */
    private var clockPalette: IntArray = intArrayOf(Color.WHITE)
    private var supportsDarkText = false
    /** COE firstColor/secondColor/strokeColor：从壁纸种子派生的深浅两档字色 + 描边色。 */
    private var clockFirstColor = Color.WHITE
    private var clockSecondColor = Color.WHITE
    /** COE strokeColor = clockColor(seed, tone90)：AOD 描边层专用色。 */
    private var clockStrokeColor = Color.WHITE
    /** 莫奈种子（跟随系统主题色，QS 同款）：派生深浅两档字色。变量名沿用历史，非壁纸色。 */
    private var wallpaperSeed = MonetColors.DEFAULT_SEED
    /** 上次派生字色时的明暗档（对齐 QS paletteDark，变更才重算）。 */
    private var lastDarkText = false

    // ★ 取色链路对齐 QS「莫奈取色优化」(MonetQSHooks.resolveSeed) ★
    // 只读系统已生效的 android:color/system_accent1_600（系统主题色，ROM Monet 跑过一轮的结果），
    // 与 ROM 当前显示同步；绝不读壁纸（动态壁纸取不到主色会失败）。id 永久缓存 + 色值 2s TTL。
    private var seedSource: Int = 0 /* NevisConfig.SEED_SOURCE_ROM */
    private var customSeed: Int = MonetColors.DEFAULT_SEED
    @Volatile private var accentColorId = 0
    @Volatile private var lastAccentColor = 0
    @Volatile private var lastAccentResolveMs = 0L

    private var wallpaperListener: WallpaperManager.OnColorsChangedListener? = null
    /**
     * ★ AOD 防烧屏位移★：像素偏移由实测字号按描边宽度推导（纯相对、零绝对 dp），
     * 每分钟在 上→右→下→左 间轮换，仅 AOD 稳态生效、退出 AOD 归零。
     * 两种风格（drawMorphGlyphs / drawOverlap）都已把 bx/by 加进字形坐标，故此字段一处更新、
     * 全风格生效。@Volatile 供 Hook 层读取同步给 ROM 充电信息 title。
     */
    @Volatile private var burnInX = 0f
    @Volatile private var burnInY = 0f
    /** 上一次参与位移计算的分钟刻度；同一分钟内幂等，避免重复回调。 */
    private var lastBurnInMinute = -1L
    /** AOD 防烧屏位移变化回调：Hook 层据此把 ROM 充电信息 title 同步到同一偏移。 */
    @Volatile private var onBurnInOffsetChanged: ((Float, Float) -> Unit)? = null
    private val calendar = Calendar.getInstance()

    /** 当前场景（目标态），由 [setHasNotifications] 更新。 */
    private var scene: Scene = Scene.LARGE
    /** 形变进度 0=LARGE → 1=COMPACT，由 [sceneAnimator] 补间。 */
    private var sceneProgress = 0f
    private var sceneAnimator: ValueAnimator? = null

    /** 有通知标志：COMPACT 场景对齐系统通知可见性。 */
    @Volatile private var hasNotifications = false

    /**
     * 自绘日期文字（截取自 ROM KeyguardSliceView.mTitle 的实际显示文本，格式与 ROM 一致）。
     * 空字符串时不绘制；系统日期控件由 Hook 层隐藏，避免出现两份日期。
     */
    @Volatile private var dateText: String = ""
    private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    /**
     * 自绘日期行的锚点（相对本 View 坐标）：[左端 X, ink 底部 Y]。
     * 供 Hook 层把原生 AOD 通知图标容器（mNotificationIcons）对齐到日期行下方——
     * 对齐 COE applyAodContentTarget 的「图标行左端对齐信息行起点、位于其下方」语义。
     */
    @Volatile private var dateAnchorX = 0f
    @Volatile private var dateAnchorBottom = 0f

    /**
     * 当前帧「时钟容器」的 ink 包围盒（数字 ∪ 日期）：
     *  - [clockInkLocal]：相对本 View 的局部坐标（数字由两种绘制函数就地累积，日期由 drawDate 并入）；
     *  - [clockHitRect] ：换算到屏幕坐标（drawClockFrame 每帧更新）。
     * 供「双击时钟息屏」命中判定使用——命中块是用户看到的整块时钟（数字+日期+周围留白），
     * 即「点击后不弹『向上滑动即可打开』提示」的时钟容器区，而不是只有数字笔画本身；
     * 绝不能用宿容器的全屏矩形（否则点击时钟外的壁纸区也会误判为时钟）。
     * 全部由实测字形/日期 ink 坐标推导，零绝对 dp。
     */
    private val clockInkLocal = android.graphics.RectF()
    private val clockHitRect = android.graphics.Rect()
    @Volatile private var clockHitRectValid = false
    /** 命中区相对「数字∪日期」块尺寸的容错外扩比例（无量纲，覆盖数字间空隙与时钟块留白）。 */
    private val HIT_PAD_RATIO = 0.22f

    /**
     * 形变进度变化回调（每帧触发）：Hook 层据此请求系统重算通知位置
     * （NotificationPanelViewController.positionClockAndNotifications），
     * 使通知栈 padding 随本 View 的容器占位收缩/恢复而平滑跟随。
     */
    @Volatile private var onSceneProgress: (() -> Unit)? = null
    fun setSceneProgressListener(cb: (() -> Unit)?) { onSceneProgress = cb }

    /** 由 Hook 层写入 ROM 原日期控件截取的文字。 */
    fun setDateText(text: CharSequence?) {
        val s = text?.toString()?.trim().orEmpty()
        if (s == dateText) return
        dateText = s
        invalidate()
    }

    /** 当前自绘日期文字（供 Hook 层去重，避免重复 post）。 */
    fun currentDateText(): String = dateText

    /**
     * 自绘日期行的屏幕坐标锚点 [左端 X, ink 底部 Y]。
     * 由 [drawDate] 每帧写入的相对锚点换算而来，供 Hook 层把原生 AOD 通知图标容器
     * （不同父容器）平移到日期行下方、左端对齐。图标容器与时钟 View 坐标系不同，
     * 故统一走屏幕坐标。未绘制过日期时返回 null，Hook 层应跳过。
     */
    fun dateAnchorOnScreen(): IntArray? {
        if (dateText.isEmpty() || dateAnchorBottom <= 0f) return null
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        return intArrayOf(
            (loc[0] + dateAnchorX).toInt(),
            (loc[1] + dateAnchorBottom).toInt()
        )
    }

    /**
     * 当前形变进度下的通知占位比例，供 ClockPlugin.getPreferredY 使用。
     * 随 sceneProgress 在 [PREFERRED_Y_LARGE_RATIO] ↔ [PREFERRED_Y_COMPACT_RATIO] 间平滑插值，
     * 保证形变动画每一帧占位与时钟形变同步，通知位置不跳变。
     */
    fun preferredYRatio(): Float =
        lerp(PREFERRED_Y_LARGE_RATIO, PREFERRED_Y_COMPACT_RATIO, sceneProgress)

    /**
     * 通知栈 intrinsicPadding 的相对压缩系数，供 Hook 层在 setIntrinsicPadding 最终落点拦截使用。
     * LARGE(progress=0)=1.0 放行系统原值；COMPACT(progress=1)=[NOTIF_PADDING_COMPACT_SCALE] 压紧；
     * 中间随形变进度线性插值，保证通知起点与时钟收缩同步、平滑无跳变。纯相对、零绝对值。
     */
    fun notificationPaddingScale(): Float =
        lerp(1f, NOTIF_PADDING_COMPACT_SCALE, sceneProgress)

    // ---- 字体轴形变引擎（对齐 DigitalClockFontMorph）----
    private var morphAnimator: ValueAnimator? = null
    private var currentVariation: Variation = targetVariation()
    private var targetVariationSnapshot: Variation = currentVariation

    init {
        val tf = cachedTypeface ?: loadTypeface().also { cachedTypeface = it }
        paint.typeface = tf
        applyVariation(currentVariation)
        paint.textSize = baseTextSize()
        // COE：创建即从壁纸取莫奈种子并派生错落深色（不再是中性灰白）。
        applyMonetColors()
    }

    /**
     * 对齐 COE FontUtils.buildCustomFont：在 Builder 上直接 setFontVariationSettings，
     * 生成自带轴参数的 Typeface。仅靠 Paint.setFontVariationSettings 在部分 ROM 上不生效，
     * 会退回默认字重，看起来「根本不是 COE 那套圆润可变字体」。
     */
    private fun loadTypeface(): Typeface = try {
        val nevisCtx = context.createPackageContext(NEVIS_PKG, 2)
        val tf = Typeface.Builder(nevisCtx.assets, FONT_PATH)
            .setFontVariationSettings(BASE.settings())
            .build()
        if (tf == Typeface.DEFAULT) Typeface.DEFAULT_BOLD else tf
    } catch (t: Throwable) {
        Typeface.DEFAULT_BOLD
    }

    /** 对齐 COE FontUtils.numberOverlapFont：超粗字重 wght≈1000、wdth≈108。 */
    private fun numeralsTypeface(): Typeface = try {
        cachedNumerals ?: context.createPackageContext(NEVIS_PKG, 2).let { ctx ->
            Typeface.Builder(ctx.assets, NUMERALS_FONT_PATH)
                .setFontVariationSettings("'wght' 1000, 'wdth' 108")
                .build().also { cachedNumerals = it }
        }
    } catch (t: Throwable) {
        cachedTypeface ?: Typeface.DEFAULT_BOLD
    }

    /** 按场景 + 是否 AOD 取字体轴预设；纹理栅格化需显式指定两态，不能读运行期 darkAmount。 */
    private fun variationFor(aod: Boolean): Variation = when {
        aod && scene == Scene.LARGE -> AOD_LARGE
        aod -> AOD_COMPACT
        scene == Scene.LARGE -> LARGE
        else -> COMPACT
    }

    private fun targetVariation(): Variation = variationFor(darkAmount > 0.5f)

    /** COE onMeasure: setClockBaseSize(width * 0.42)。宽度一律取 View 实测值。 */
    private fun baseTextSize(): Float {
        val w = if (width > 0) width.toFloat()
                else if (measuredWidth > 0) measuredWidth.toFloat()
                else return 1f   // 仅测量前的临时值，onMeasure/onDraw 会立即重设
        return w * TEXT_RATIO
    }

    private fun applyVariation(v: Variation) {
        runCatching { paint.setFontVariationSettings(v.settings()) }
    }

    // ---- 字形度量缓存（严格对齐 COE NumOverlapClockView.onDraw 第 806-816 行）----
    // COE 用 drawingBoundsFont/drawingBoundsSize 做 key，仅当字体或字号变化时重测
    // getTextBounds；此前我们每帧重测 ~17 次（textSize=100 的 3 项 + METRIC_DIGITS 10 个
    // + 5 个可见字形），这在 AOD↔亮屏过渡每帧重绘时是可观开销。
    // 缓存 11 个字形（0-9 + 冒号）在「当前 textSize」下的 raw ink box，key=(typeface, textSize)。
    // AOD 过渡期 sceneProgress 固定→ts 固定→全程命中；形变动画中 ts 逐帧变才重算。
    @Volatile private var glyphBoundsTypeface: Typeface? = null
    private var glyphBoundsSize = -1f
    /** 索引 0..9 = 数字 '0'..'9'，索引 10 = ':'。 */
    private val glyphBounds = Array(11) { android.graphics.Rect() }
    /** 独立的测量 Paint，避免污染绘制主线程 paint 的状态（抗锯齿/混合模式等）。 */
    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** textSize=100 基准单项度量（用于反推字号），仅依赖 numerals typeface。 */
    @Volatile private var unitMetricsTf: Typeface? = null
    private var unitW = 0f
    private var unitH = 0f
    private var unitC = 0f

    /** 基准 textSize=100 的 wUnit/hUnit/cUnit：numerals typeface 不变则只测 3 次。 */
    private fun ensureUnitMetrics(tf: Typeface) {
        if (unitMetricsTf === tf && unitW > 0f) return
        measurePaint.typeface = tf
        measurePaint.setFontVariationSettings("'wght' 1000, 'wdth' 108")
        measurePaint.textSize = 100f
        val r = android.graphics.Rect()
        measurePaint.getTextBounds("8", 0, 1, r)
        unitW = r.width().coerceAtLeast(1) / 100f
        unitH = r.height().coerceAtLeast(1) / 100f
        measurePaint.getTextBounds(":", 0, 1, r)
        unitC = r.width().coerceAtLeast(1) / 100f
        unitMetricsTf = tf
    }

    /** 确保 11 个字形在当前 (tf, ts) 下的 ink box 就绪（未变化时零 getTextBounds）。 */
    private fun ensureGlyphBounds(tf: Typeface, ts: Float) {
        if (glyphBoundsTypeface === tf && glyphBoundsSize == ts) return
        measurePaint.typeface = tf
        measurePaint.setFontVariationSettings("'wght' 1000, 'wdth' 108")
        measurePaint.textSize = ts
        for (i in 0..9) measurePaint.getTextBounds(i.toString(), 0, 1, glyphBounds[i])
        measurePaint.getTextBounds(":", 0, 1, glyphBounds[10])
        glyphBoundsTypeface = tf
        glyphBoundsSize = ts
    }

    /** 字形 → 缓存索引。 */
    private fun glyphIndex(c: Char): Int = if (c == ':') 10 else (c - '0').coerceIn(0, 9)

    /**
     * 形变到目标字体预设：对齐 COE DigitalClockFontMorph——
     * 5 路轴各自 16 帧线性插值 + ValueAnimator(0..1, 550ms, ClockInterpolator)。
     */
    @Synchronized
    private fun morphTo(target: Variation, animate: Boolean) {
        if (target == targetVariationSnapshot) return
        morphAnimator?.cancel()
        morphAnimator = null
        targetVariationSnapshot = target
        // ★ 卡顿根治★：OVERLAP（COE 堆叠时钟）的数字恒用 numeralsTypeface 固定轴，
        // drawOverlap 全程不读 currentVariation（见 770 行显式设 wght=1000/wdth=108）。
        // 此前 setDarkAmount 跨 0.5 阈值仍启动本 550ms 逐帧动画：每帧 applyVariation →
        // paint.setFontVariationSettings → Minikin 全量重新 shaping + glyph 缓存失效、
        // 再叠加 invalidate 重绘，正是 AOD↔亮屏过渡极其严重卡顿的根因。
        // 关键：短路时【不动 paint 的字体轴】——drawOverlap 开头每帧显式写 numerals 轴，
        // 视觉与稳态一致（避免第一轮「去重 numerals 轴」导致编织消失的回归）。
        // 仅 SIMPLE 风格（drawMorphGlyphs 读 currentVariation）才需要这套形变动画。
        if (style == Style.OVERLAP) {
            currentVariation = target
            return
        }
        if (!animate) {
            currentVariation = target
            applyVariation(currentVariation)
            invalidate()
            return
        }
        val from = currentVariation
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MORPH_DURATION_MS
            interpolator = CLOCK_INTERPOLATOR
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                val v = Variation(
                    lerp(from.wght, target.wght, t),
                    lerp(from.wdth, target.wdth, t),
                    lerp(from.rond, target.rond, t),
                    lerp(from.grad, target.grad, t),
                    lerp(from.opsz, target.opsz, t)
                )
                currentVariation = v
                applyVariation(v)
                invalidate()
            }
            start()
            morphAnimator = this
        }
    }

    fun applyStyle(newStyle: Style) {
        if (style == newStyle) return
        style = newStyle
        // ★ 热重载修复★：两种风格的字体轴/字号计算路径不同（SIMPLE 走可变字体轴形变，
        // OVERLAP 走 numerals 固定 wght=1000 轴）。度量缓存的 key 只含 (typeface, size)，
        // 风格切换后 numerals 轴状态改变，若沿用旧缓存会得到错误 ink box，导致热重载后
        // 字形/编织错位（表现为"热重载不生效"）。切换时清空两套度量缓存强制重测。
        glyphBoundsTypeface = null
        glyphBoundsSize = -1f
        unitMetricsTf = null
        unitW = 0f
        unitH = 0f
        unitC = 0f
        // 风格切换同时重置形变状态到当前场景目标，避免残留上一风格的字形轴。
        currentVariation = targetVariation()
        targetVariationSnapshot = currentVariation
        applyVariation(currentVariation)
        invalidate()
    }

    fun detachFromParent() {
        (parent as? android.view.ViewGroup)?.removeView(this)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wMode = MeasureSpec.getMode(widthMeasureSpec)
        val w = if (wMode == MeasureSpec.UNSPECIFIED) suggestedMinimumWidth.coerceAtLeast(1)
                else MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        // 形变需要覆盖田字格两行的高度；全屏容器给 EXACTLY 时直接采用。
        val h = if (hMode == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec)
                else (w * TEXT_RATIO * 2.4f).toInt().coerceAtLeast(1)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        // ★ 对齐 QS「莫奈取色优化」的惰性重读机制（对应 MonetQSHooks.paletteForGate）★
        // QS 每次下拉面板（refreshAll）都会 resolveSeed（2s TTL 去重），种子变了才重建色板；
        // 时钟的对应高频事件就是 onDraw：每次绘制惰性重读一次、变更才重算字色。
        // 这样开机早期兜底默认蓝后，只要时钟还在绘制，系统色一生效就会在 TTL 到期后自动追上。
        syncSeedLikeQs()
        val text = timeDigits()

        // ★ AOD↔亮屏 GPU 过渡★：动画运行期若两张稳态纹理就绪，只做两次 GPU drawBitmap
        // 交叉淡化，主线程零 drawText/shaping/DST_OUT —— 过渡卡顿根治（前几轮只砍字体轴
        // shaping 无效，因逐字形 drawText 每帧仍在跑）。纹理缺失/OOM 时自动回退下方逐帧路径。
        val anim = dozeAnimator
        // ★ AOD 四角炸开与纹理 crossfade 互斥★：
        //   crossfade 要求 lit/aod 两纹理「几何相同、只颜色不同」，炸开却让 aod 态四角位移
        //   （逐数字方向各异），两纹理几何不同 → crossfade 会重影。COE 原生就是逐帧
        //   Frame.interpolate 实现炸开过渡的，故 OVERLAP 风格过渡改走下方逐帧轻量路径
        //   （过渡期保留 DST_OUT 挖空，AOD 细线条不退回实心色块），炸开随 dozeGeom 平滑无跳变。
        //   SIMPLE 风格无逐数字炸开，两纹理几何相同，继续用 crossfade 的零 drawText 优化。
        if (style == Style.SIMPLE && anim != null && anim.isRunning &&
            dozeLitTex != null && dozeAodTex != null
        ) {
            val fade = dozeFade.coerceIn(0f, 1f)
            val g = dozeGeom.coerceIn(0f, 1f)
            // ★ 连贯物理位移+缩放（对齐 COE applyTarget 的 translation+scale）★
            // 两张纹理现在都按【同一基准几何（dz=0）】栅格化，只有实心彩色 / 空心描边色不同。
            // 因此对两张施加【完全相同】的 canvas 变换 geo(g)：同一个缩放、同一个位移，
            // 视觉上就是「一个时钟连续缩放+位移」，颜色从实心渐变到空心描边——无重影、无景深。
            // geo(g) 由 ClockMotion 插值器全程驱动，稳态也用同一 geo(dozeGeom)，首尾零跳变。
            val geo = dozeGeoAt(g)
            val pivotY = height * lerp(DOZE_PIVOT_Y_LARGE, DOZE_PIVOT_Y_COMPACT, sceneProgress)
            val pivotX = width / 2f
            // 实心层（彩色）随 fade 消失，空心描边层随 fade 出现；几何变换二者共用。
            drawTransformedTexture(
                canvas, dozeLitTex!!, geo, 1f - fade, pivotX, pivotY
            )
            drawTransformedTexture(
                canvas, dozeAodTex!!, geo, fade, pivotX, pivotY
            )
            dozeTexPaint.alpha = 255
            return
        }

        drawClockFrame(canvas, text)
    }

    /**
     * 用 canvas 变换绘制一张过渡纹理：以 (pivotX,pivotY) 为中心缩放 geo[0]，再平移
     * (geo[1],geo[2])，最后按 alpha 交叉淡化。仅过渡动画期调用，纯 GPU 合成。
     * 两张纹理共用同一个 geo → 严格重合的「单一时钟连续位移+缩放」。
     */
    private fun drawTransformedTexture(
        canvas: Canvas, tex: Bitmap, geo: FloatArray,
        alpha: Float, pivotX: Float, pivotY: Float
    ) {
        val k = geo[0]
        if (alpha <= 0f || k <= 0f) return
        dozeTexPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.save()
        // 以锚点为中心缩放：translate(pivot) → scale → translate(-pivot)；缩放后再整体平移。
        canvas.translate(geo[1], geo[2])
        canvas.translate(pivotX, pivotY)
        canvas.scale(k, k)
        canvas.translate(-pivotX, -pivotY)
        canvas.drawBitmap(tex, 0f, 0f, dozeTexPaint)
        canvas.restore()
    }

    /**
     * 当前 doze 插值 g（0=亮屏、1=AOD）相对「亮屏基准 g=0」的整组字形物理位姿：
     * 返回 [scale, dx, dy]。这是 AOD↔亮屏过渡的【唯一几何来源】——动画期纹理变换与稳态
     * 逐帧绘制共用它，保证首尾零跳变。
     *
     * 严格对齐 COE applyTarget：同一批字形整体 scale + translation，走 ClockMotion 插值器。
     *  - scale：LARGE 1→0.9（AOD_LARGE_SCALE）、COMPACT 1→0.405 比例；此前 Nevis 只按 scene
     *    插值字号、dz 从不缩放字形，导致 dozeGeoAt 假设的缩放与纹理内容对不上 = 景深重影根因。
     *  - dx/dy：LARGE AOD 垂直上移（折算相对高度）；COMPACT 用现有 AOD offset 差。
     * 数值全部来自既有常量 × 实测宽高（纯相对、零绝对 dp）。
     */
    private fun dozeGeoAt(dz: Float): FloatArray {
        val p = sceneProgress.coerceIn(0f, 1f)
        // 整组字形缩放比（相对 dz=0）：LARGE 1→0.9，COMPACT 1→(COMPACT_AOD_SCALE/COMPACT_GLYPH_SCALE)。
        val largeRatio = lerp(1f, LARGE_AOD_SCALE / LARGE_GLYPH_SCALE, dz)
        val compactRatio = lerp(
            1f, COMPACT_AOD_SCALE / COMPACT_GLYPH_SCALE, dz
        )
        val scale = lerp(largeRatio, compactRatio, p)
        // 位移：LARGE 态 AOD 垂直上移（COE AOD_CLOCK_Y_OFFSET 折算）；COMPACT 态用 offset 差。
        val dyLarge = -height * AOD_LARGE_Y_OFFSET_RATIO * dz
        val dyCompact = width * (COMPACT_AOD_TOP_OFFSET_RATIO - COMPACT_TOP_OFFSET_RATIO) * dz
        val dy = lerp(dyLarge, dyCompact, p)
        val dxCompact = width * (COMPACT_AOD_LEFT_OFFSET_RATIO - COMPACT_LEFT_OFFSET_RATIO) * dz
        val dx = lerp(0f, dxCompact, p)
        return floatArrayOf(scale, dx, dy)
    }

    /**
     * 把 doze 物理位姿施加到 canvas：以时钟视觉中心为锚点缩放 + 平移。
     * 稳态逐帧与动画期纹理共用 [dozeGeoAt] 的返回值，故两者严格一致、首尾无跳变。
     */
    private fun applyDozePose(canvas: Canvas, geo: FloatArray) {
        val k = geo[0]
        if (k == 1f && geo[1] == 0f && geo[2] == 0f) return
        val pivotY = height * lerp(DOZE_PIVOT_Y_LARGE, DOZE_PIVOT_Y_COMPACT, sceneProgress)
        val pivotX = width / 2f
        canvas.translate(geo[1], geo[2])
        canvas.translate(pivotX, pivotY)
        canvas.scale(k, k)
        canvas.translate(-pivotX, -pivotY)
    }

    /**
     * 绘制完整一帧（时钟 + 日期）。供正常 onDraw 与 GPU 纹理栅格化复用。
     * 栅格化时通过临时改写 dozeGeom/dozeFade 为稳态值 + [rasterizingTexture] 标志，
     * 让 drawOverlap 走完整 COE 编织路径（而非轻量过渡路径），生成与稳态逐帧一致的图像。
     */
    private fun drawClockFrame(canvas: Canvas, text: String) {
        // ★ 稳态也施加与动画末帧相同的 doze 位姿★：动画期纹理套 geo(g)，末帧 g=dozeGeom；
        // 动画结束后切回逐帧绘制必须套同一个 geo(dozeGeom)，否则 AOD 稳态与动画末帧跳变。
        // 栅格化两张纹理时（rasterizingTexture=true）不套位姿——纹理须保持同一基准几何，
        // 位姿统一由动画期的 canvas 变换承担，这样两张纹理严格重合、无景深重影。
        val geo = dozeGeoAt(dozeGeom)
        val applyPose = !rasterizingTexture &&
            (geo[0] != 1f || geo[1] != 0f || geo[2] != 0f)
        if (applyPose) {
            canvas.save()
            applyDozePose(canvas, geo)
        }
        val clockBottom = when (style) {
            Style.SIMPLE -> drawMorphGlyphs(canvas, text)
            Style.OVERLAP -> drawOverlap(canvas, text)
        }
        drawDate(canvas, baseTextSize(), clockBottom)
        if (applyPose) canvas.restore()
        // ★ 双击命中区换屏★：把本帧局部 ink 包围盒套用同一 doze 位姿后换算到屏幕坐标。
        // 只在亮屏交互态命中（AOD 下门控已禁双击），但仍按 geo 变换以保持与视觉严格一致。
        cacheClockHitRect(geo)
    }

    /**
     * 把当前帧 [clockInkLocal]（局部 ink 包围盒）按 doze 位姿 [geo] 变换后，
     * 换算成屏幕坐标缓存到 [clockHitRect]，供 Hook 层双击命中判定。
     * 位姿公式与 [applyDozePose] 完全一致（以视觉中心为锚点缩放 + 平移），零绝对尺寸。
     */
    private fun cacheClockHitRect(geo: FloatArray) {
        if (width <= 0 || height <= 0 || clockInkLocal.isEmpty) {
            clockHitRectValid = false
            return
        }
        val k = geo[0]
        val pivotY = height * lerp(DOZE_PIVOT_Y_LARGE, DOZE_PIVOT_Y_COMPACT, sceneProgress)
        val pivotX = width / 2f
        // ink 四角：先围绕锚点缩放、再平移（与 canvas 变换顺序一致）。
        fun tx(x: Float): Float = pivotX + (x - pivotX) * k + geo[1]
        fun ty(y: Float): Float = pivotY + (y - pivotY) * k + geo[2]
        val l = tx(clockInkLocal.left); val r = tx(clockInkLocal.right)
        val t = ty(clockInkLocal.top); val b = ty(clockInkLocal.bottom)
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        clockHitRect.set(
            (loc[0] + minOf(l, r)).toInt(),
            (loc[1] + minOf(t, b)).toInt(),
            (loc[0] + maxOf(l, r)).toInt(),
            (loc[1] + maxOf(t, b)).toInt()
        )
        clockHitRectValid = true
    }

    /**
     * 屏幕坐标点是否落在当前帧「时钟容器」（数字 ∪ 日期的真实绘制块）内（供双击息屏判定）。
     * 用实测字形/日期 ink 并集 + 相对容错，覆盖数字间空隙与时钟块周围一圈留白——对齐
     * 「点击时钟那块（不弹『向上滑动即可打开』提示）应息屏、点击壁纸则不」的用户语义；
     * 绝不把宿容器的全屏矩形当有效时钟区，避免壁纸/通知区误判。绝不引入绝对 dp。
     * @return 命中区尚未绘制（View 未布局/未绘制）时返回 null，调用方应按未命中处理。
     */
    fun isTapInsideClockArea(rawX: Float, rawY: Float): Boolean? {
        if (!clockHitRectValid || clockHitRect.isEmpty) return null
        val padX = clockHitRect.width() * HIT_PAD_RATIO
        val padY = clockHitRect.height() * HIT_PAD_RATIO
        return rawX >= clockHitRect.left - padX && rawX <= clockHitRect.right + padX &&
            rawY >= clockHitRect.top - padY && rawY <= clockHitRect.bottom + padY
    }

    /**
     * 把「纯亮屏稳态 (doze=0)」与「纯 AOD 稳态 (doze=1)」各栅格化一次到离屏 Bitmap。
     * 只在过渡启动、内容签名变化时执行（开销 = 2 帧完整绘制），换动画期每帧纯 GPU 合成。
     */
    private fun rasterizeDozeTextures(text: String) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val key = listOf(
            text, w, h, style.name,
            String.format("%.3f", sceneProgress),
            clockFirstColor, clockSecondColor, clockStrokeColor, baseColor,
            burnInX, burnInY
        ).joinToString("|")
        if (key == dozeTexKey && dozeLitTex != null && dozeAodTex != null) return

        val lit = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull()
            ?: return
        val aod = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull()
            ?: run { lit.recycle(); return }

        val sg = dozeGeom
        val sf = dozeFade
        val savedVariation = currentVariation
        rasterizingTexture = true
        try {
            // ★ SIMPLE 细→粗★：过渡是两套字形集 crossfade（亮屏 wght450 ↔ AOD wght280，仍比亮屏细）。
            // 我们只有一套可变字体，靠 paint 字体轴切换：亮屏纹理用粗体、AOD 纹理用细体，
            // 两张纹理几何完全相同（位姿由外层 geo(g) 统一施加），仅字形笔画粗细不同——
            // 交叉淡化即呈现「细→粗」形变，而非此前两张像素相同的空动画。
            // OVERLAP 不使用 currentVariation（drawOverlap 每帧显式写 numerals 轴），此切换对它无副作用。
            dozeGeom = 0f
            dozeFade = 0f
            if (style == Style.SIMPLE) {
                currentVariation = variationFor(aod = false)
                applyVariation(currentVariation)
            }
            drawClockFrame(android.graphics.Canvas(lit), text)

            dozeGeom = 1f
            dozeFade = 1f
            if (style == Style.SIMPLE) {
                currentVariation = variationFor(aod = true)
                applyVariation(currentVariation)
            }
            drawClockFrame(android.graphics.Canvas(aod), text)
        } finally {
            dozeGeom = sg
            dozeFade = sf
            if (style == Style.SIMPLE) {
                currentVariation = savedVariation
                applyVariation(currentVariation)
            }
            rasterizingTexture = false
        }
        dozeLitTex?.recycle()
        dozeAodTex?.recycle()
        dozeLitTex = lit
        dozeAodTex = aod
        dozeTexKey = key
    }

    /** 释放过渡纹理（动画结束 / View 销毁时），避免常驻大 Bitmap 占用。 */
    private fun releaseDozeTextures() {
        dozeLitTex?.recycle()
        dozeAodTex?.recycle()
        dozeLitTex = null
        dozeAodTex = null
        dozeTexKey = ""
    }

    /**
     * 自绘 ROM 日期（一行）。截取自 KeyguardSliceView.mTitle 的实际显示文字，格式与 ROM 一致。
     *
     * 位置（★ 纯相对，零绝对值 ★，随 [sceneProgress] 在两场景间平滑插值）：
     *  - LARGE（无通知）：田字格大钟下方居中；
     *  - COMPACT（有通知）：单行小钟下方一行、左对齐到小钟起点（绝不放右侧，用户诉求）。
     * 日期用系统默认字体（保证中文/多语言正常显示），字号与时钟同源按 [base] 相对推导。
     */
    private fun drawDate(canvas: Canvas, base: Float, clockBottom: Float) {
        if (dateText.isEmpty()) return
        val p = sceneProgress
        // ★ doze 几何归零★：AOD 位姿由外层 applyDozePose 统一施加（日期随整组缩放/位移，
        // 保证动画期纹理与稳态首尾一致）；此处维持亮屏基准，避免双重位姿/两张纹理日期错位。
        val dz = 0f

        val compactScale = lerp(COMPACT_GLYPH_SCALE, COMPACT_AOD_SCALE, dz)
        val largeDateTs = base * DATE_SIZE_RATIO_LARGE
        val compactDateTs = base * compactScale * DATE_SIZE_RATIO_COMPACT
        val dateTs = lerp(largeDateTs, compactDateTs, p)
            .coerceAtLeast(base * DATE_MIN_SIZE_RATIO)
        if (dateTs <= 0f) return
        datePaint.textSize = dateTs
        datePaint.typeface = Typeface.DEFAULT

        // X：LARGE 居中，COMPACT 左对齐到小钟起点；统一用 LEFT 绘制以便平滑插值。
        datePaint.textAlign = Paint.Align.LEFT
        val centeredLeft = width / 2f - datePaint.measureText(dateText) / 2f
        val compactLeftRatio = if (style == Style.OVERLAP)
            OVERLAP_COMPACT_LEFT_RATIO else COMPACT_LEFT_RATIO
        val compactLeft = width * compactLeftRatio +
            width * lerp(COMPACT_LEFT_OFFSET_RATIO, COMPACT_AOD_LEFT_OFFSET_RATIO, dz)
        // ★ AOD 防烧屏位移★：日期与时钟数字共用同一份 burnInX/Y（每分钟轮换上/右/下/左），
        //   与 drawMorphGlyphs / drawOverlap 的 bx/by 完全同源、同幅度。仅 AOD 下非零，
        //   亮屏 burnInX/Y 恒为 0，故不干扰展开/通知态亮屏布局。纯 view 局部坐标，无绝对 dp。
        val bx = burnInX
        val dateX = lerp(centeredLeft, compactLeft, p)
            .coerceIn(width * DATE_EDGE_RATIO, width * (1f - DATE_EDGE_RATIO)) + bx

        // Y（基线）：
        //  - LARGE：直接用时钟绘制函数返回的「当前帧真实字形底部」clockBottom，
        //    再加一个日期自身字号的间隙 → 日期必定在田字格数字下方，绝不再叠加。
        //    此前用 largeTop+largeRowGap+dateTs 估算，dateTs 远小于数字高度，
        //    导致日期落在第二行数字内部——这是"没有通知时日期和时钟叠在一起"的根因。
        //  - COMPACT：保留原公式（单行小钟下方紧接一行，用户已接受，不动避免回退）。
        val largeDateY = clockBottom + dateTs * (1f + DATE_GAP_RATIO)
        val compactTop = height * COMPACT_TOP_RATIO +
            width * lerp(COMPACT_TOP_OFFSET_RATIO, COMPACT_AOD_TOP_OFFSET_RATIO, dz)
        val compactDateY = compactTop + base * compactScale * (1f + DATE_GAP_RATIO) +
            dateTs * DATE_GAP_RATIO
        // ★ AOD 防烧屏位移★：Y 同样叠加 burnInY，与 X 一起构成「上下左右」四方向轮换。
        val dateY = lerp(largeDateY, compactDateY, p).coerceAtMost(height.toFloat()) + burnInY

        // 颜色跟随莫奈字色；AOD 稍暗，避免日期比数字更亮。
        datePaint.color = baseColor
        datePaint.alpha = (255f * (1f - darkAmount * 0.25f)).toInt().coerceIn(0, 255)
        val baselineY = dateY - datePaint.fontMetrics.ascent
        canvas.drawText(dateText, dateX, baselineY, datePaint)
        datePaint.alpha = 255

        // 记录日期行锚点（左端 X、ink 底部 Y，相对本 View 坐标），供 Hook 层把原生
        // AOD 通知图标容器（mNotificationIcons）对齐到日期行下方、左端对齐——
        // 对齐 COE applyAodContentTarget 的「图标行左端对齐信息行起点、位于其下方」语义。
        // drawText 的 y 参数是基线，ink 底部 = 基线 + descent；datePaint 为 LEFT 对齐，dateX 即左端。
        // ★ 锚点须随外层 doze pose 一起变换★：AOD 稳态时钟整体缩放+位移，视觉日期位置随之
        // 改变；若锚点仍用变换前逻辑坐标，AOD 通知图标会对齐到旧位置（回归）。栅格化时画布
        // 是离屏 bitmap（非真实显示），不在此更新锚点。
        if (!rasterizingTexture) {
            // ★ 双击命中区扩到「整个时钟容器」★：把日期行的真实 ink 并入 clockInkLocal，
            // 使命中块覆盖「数字 ∪ 日期」整体，而不是只有点在数字笔画上才命中。
            // 用户语义：点时钟那块（点击后不弹「向上滑动即可打开」提示的区域）都应息屏；
            // 坐标与数字同为未施加 doze pose 的局部坐标，由 cacheClockHitRect 统一套用同一 geo。
            clockInkLocal.union(
                dateX,
                baselineY + datePaint.fontMetrics.ascent,
                dateX + datePaint.measureText(dateText),
                baselineY + datePaint.fontMetrics.descent
            )
            val geo = dozeGeoAt(dozeGeom)
            val pivotY = height * lerp(DOZE_PIVOT_Y_LARGE, DOZE_PIVOT_Y_COMPACT, p)
            val pivotX = width / 2f
            val k = geo[0]
            dateAnchorX = geo[1] + pivotX + k * (dateX - pivotX)
            dateAnchorBottom = geo[2] + pivotY +
                k * (baselineY + datePaint.fontMetrics.descent - pivotY)
        }
    }

    private fun timeDigits(): String {
        calendar.timeInMillis = System.currentTimeMillis()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val h = if (DateFormat.is24HourFormat(context)) hour else {
            val hh = hour % 12; if (hh == 0) 12 else hh
        }
        return String.format("%02d%02d", h, minute)
    }

    /**
     * 风格①（COE large/compact）：一套 4 字形 + 冒号，在 LARGE 田字格与
     * COMPACT 左上单行两套 [GlyphTarget] 之间按 [sceneProgress] 补间绘制。
     */
    private fun drawMorphGlyphs(canvas: Canvas, text: String): Float {
        val chars = if (text.length >= 4) text.toCharArray() else return height.toFloat()
        val p = sceneProgress
        // ★ doze 几何归零★：AOD 位姿（缩放+位移）已上提到外层 applyDozePose 统一施加，
        // 内部只按亮屏几何基准绘制，避免与外层 pose 双重施加。描边空心化仍由 dozeFade 控制。
        val dz = 0f
        val bx = burnInX
        val by = burnInY
        val base = baseTextSize()

        paint.typeface = cachedTypeface ?: paint.typeface
        applyVariation(currentVariation)

        // ---- LARGE（田字格，无通知）目标 ----
        var largeScale = lerp(LARGE_GLYPH_SCALE, LARGE_AOD_SCALE, dz)
        // ★ 宽/高双约束反推字号★（对齐 OVERLAP 的相对大小，形态仍保持 COE 标准田字格）：
        // 以 textSize=100 实测单字墨迹宽/高（无量纲 unit），反推满足「一行两数字占屏宽比例」
        // 与「两行含行距占屏高比例」的字号，取较小者折算为 largeScale 上限；COE 基准(=1) 封顶。
        // 修复此前固定 width×0.42 在 fill_parent 全屏容器下数字撑满屏、底部出屏的问题。
        // ★ 固定用 LARGE 粗体轴测量★：栅格化 lit/aod 两态纹理分别切粗/细轴，
        // 若上限随 currentVariation 变化，两态收紧比例不一致会让 crossfade 形变跳动。
        applyVariation(LARGE)
        paint.textSize = 100f
        val lUnitW = maxOf(
            paint.measureText(chars[0].toString()),
            paint.measureText(chars[1].toString()),
            paint.measureText(chars[2].toString()),
            paint.measureText(chars[3].toString())
        ) / 100f
        val lUnitH = GLYPH_INK_BOTTOM_RATIO   // 单行字高 ≈ textSize×该比例（与 ink 缓存一致）
        // 一行两数字宽 ≈ 2×unitW×ts + 标准边距（相对字宽，与单行态同口径）
        val tsByWidth = width * LARGE_ROW_WIDTH_FRACTION /
            (lUnitW * (2f + CHAR_GAP_RATIO)).coerceAtLeast(0.1f)
        // 两行总高 ≈ 行距 + 单行高 = (LARGE_ROW_GAP_RATIO + unitH)×ts
        val tsByHeight = height * LARGE_TWO_ROW_HEIGHT_FRACTION /
            (LARGE_ROW_GAP_RATIO + lUnitH)
        // ★ 对齐已写好的 OVERLAP 堆叠样式★：字号完全由「宽/高双约束」反推的绝对值决定
        // （与 drawOverlap 的 tsLarge=min(tsByWidth,tsByHeight) 同口径），去掉此前 base×0.68
        // 天花板与 1f 封顶——这两道限制让 SIMPLE 田字格比堆叠明显偏小、位置错位。
        // 折算回相对 base 的倍数供 GlyphTarget.scale 使用（drawInterpolatedGlyph: textSize=base×scale）。
        // 堆叠样式已按同口径调好且不超屏，SIMPLE 复用同比例口径故不会超屏；保留下限防极端过小。
        val fitScale = (minOf(tsByWidth, tsByHeight) / base).coerceAtLeast(0.28f)
        largeScale = fitScale
        // 注：dz 恒 0（AOD 缩放由外层 applyDozePose 统一施加），此处 largeScale 即亮屏占比口径，
        // 不再用 LARGE_GLYPH_SCALE=1.0 封顶——否则会把双约束反推的字号重新压回 base 大小。
        applyVariation(currentVariation)   // 恢复当前帧真实字形轴
        // COE fDp2 = ((1-f6)*1.82*base)/2 + height×LARGE_TOP_RATIO + offset；亮屏 f6=1 时首项为 0。
        // 该补偿只由 AOD 缩放(dz)决定、与 largeScale 无关（外层 doze pose 统一施加缩放），
        // dz=0 亮屏时恒为 0，与 COE 亮屏语义一致。
        val aodScaleOnly = lerp(LARGE_GLYPH_SCALE, LARGE_AOD_SCALE, dz)
        val aodCenterComp = (1f - aodScaleOnly) * 1.82f * base / 2f
        val largeTop = aodCenterComp + height * LARGE_TOP_RATIO +
            width * lerp(LARGE_TOP_OFFSET_RATIO, LARGE_AOD_TOP_OFFSET_RATIO, dz) + by
        val largeTs = base * largeScale
        paint.textSize = largeTs
        // ★ 展开态标准间距★：两数字之间用与单行态同一口径的正边距（相对实测单字宽），
        // 替换此前 LARGE_TRACKING 负字距（收紧）。口径与 tsByWidth 分母一致，不溢出屏宽。
        val largeCharGap = paint.measureText("0") * CHAR_GAP_RATIO
        val cx = width / 2f
        val w0 = paint.measureText(chars[0].toString())
        val w1 = paint.measureText(chars[1].toString())
        val w2 = paint.measureText(chars[2].toString())
        val w3 = paint.measureText(chars[3].toString())
        val row1Total = w0 + w1 + largeCharGap
        val row2Total = w2 + w3 + largeCharGap
        val rowGap = base * LARGE_ROW_GAP_RATIO * largeScale
        val row1X0 = cx - row1Total / 2f
        val row2X0 = cx - row2Total / 2f
        // ★ 数字墨迹中心对齐格子中心★（用户诉求：第一行两个 1 分别对齐自己的中心点）
        // drawText 以 advance 左端为锚点（textAlign=LEFT）。数字字形（尤其 '1'）的墨迹
        // 在 advance 框内并不居中：硬编码 oneTrim(十位0.045/个位0.01)让两个相同的 '1'
        // 偏移不同 → 各自中心不对齐、同一行看起来歪。改为实测当前字号/字体轴下的墨迹框，
        // 令墨迹中心 = 格子中心：trim = advanceW/2 - inkLeft - inkWidth/2。
        // 仅对 '1' 施加（其余数字 advance≈ink 宽、本就接近居中，避免无谓抖动）。
        // 全部相对实测尺寸推导，零绝对 dp/px。
        val inkRect = android.graphics.Rect()
        fun centeredTrim(ch: Char, advanceW: Float): Float {
            if (ch != '1') return 0f
            paint.getTextBounds(ch.toString(), 0, 1, inkRect)
            val inkLeft = inkRect.left.toFloat()
            val inkW = inkRect.width().toFloat()
            return advanceW / 2f - inkLeft - inkW / 2f
        }
        val largeTargets = arrayOf(
            GlyphTarget(row1X0 + centeredTrim(chars[0], w0), largeTop, largeScale, 1f),
            GlyphTarget(row1X0 + w0 + largeCharGap + centeredTrim(chars[1], w1), largeTop, largeScale, 1f),
            GlyphTarget(row2X0 + centeredTrim(chars[2], w2), largeTop + rowGap, largeScale, 1f),
            GlyphTarget(row2X0 + w2 + largeCharGap + centeredTrim(chars[3], w3), largeTop + rowGap, largeScale, 1f)
        )
        val largeColon = GlyphTarget(cx, largeTop + rowGap * 0.5f, largeScale, 0f)

        // ---- COMPACT（左上单行，有通知）目标 ----
        val compactScale = lerp(COMPACT_GLYPH_SCALE, COMPACT_AOD_SCALE, dz)
        val compactTs = base * compactScale
        paint.textSize = compactTs
        val compactLeft = width * COMPACT_LEFT_RATIO +
            width * lerp(COMPACT_LEFT_OFFSET_RATIO, COMPACT_AOD_LEFT_OFFSET_RATIO, dz) + bx
        val compactTop = height * COMPACT_TOP_RATIO +
            width * lerp(COMPACT_TOP_OFFSET_RATIO, COMPACT_AOD_TOP_OFFSET_RATIO, dz) + by
        val dW = paint.measureText("0")
        val cW = dW * 0.35f
        // ★ 通知态间隔收紧★：每行 4 数字 + 冒号共用一段正边距，用独立的
        // [COMPACT_CHAR_GAP_RATIO]（约为展开态 CHAR_GAP_RATIO 的一半），使单行 HH:MM
        // 更紧凑；展开态仍用 CHAR_GAP_RATIO，互不影响。冒号仍用窄 advance。
        val charGap = dW * COMPACT_CHAR_GAP_RATIO
        val xs = FloatArray(5)
        var curX = compactLeft
        for (i in 0..4) {
            xs[i] = curX
            val advance = if (i == 2) cW else dW
            curX += advance + charGap
        }
        val compactTargets = arrayOf(
            GlyphTarget(xs[0], compactTop, compactScale, 1f),
            GlyphTarget(xs[1], compactTop, compactScale, 1f),
            GlyphTarget(xs[3], compactTop, compactScale, 1f),
            GlyphTarget(xs[4], compactTop, compactScale, 1f)
        )
        val compactColon = GlyphTarget(xs[2], compactTop, compactScale, 1f)

        paint.color = baseColor
        paint.shader = null
        // ★ 双击命中区（SIMPLE）★：就地累积当前帧 4 数字 + 冒号的真实绘制包围盒。
        // 全部取插值后的 GlyphTarget 位置与实测 ink 宽高，零绝对 dp。
        clockInkLocal.set(0f, 0f, 0f, 0f)
        for (i in 0..3) {
            val l = largeTargets[i]; val c = compactTargets[i]
            val s = lerp(l.scale, c.scale, p)
            val a = lerp(l.alpha, c.alpha, p)
            if (s > 0.01f && a > 0.01f) {
                val gx = lerp(l.x, c.x, p)
                val gy = lerp(l.y, c.y, p)
                val ts = base * s
                paint.textSize = ts
                val gw = paint.measureText(chars[i].toString())
                val gh = ts * GLYPH_INK_BOTTOM_RATIO
                clockInkLocal.union(gx, gy, gx + gw, gy + gh)
            }
            drawInterpolatedGlyph(canvas, chars[i].toString(), l, c, p, base)
        }
        // 冒号（LARGE 态 alpha=0 不绘制，COMPACT 态 alpha=1）：按插值 alpha 计入。
        val cs = lerp(largeColon.scale, compactColon.scale, p)
        val ca = lerp(largeColon.alpha, compactColon.alpha, p)
        if (cs > 0.01f && ca > 0.01f) {
            val cx2 = lerp(largeColon.x, compactColon.x, p)
            val cy2 = lerp(largeColon.y, compactColon.y, p)
            val cts = base * cs
            paint.textSize = cts
            clockInkLocal.union(cx2, cy2, cx2 + paint.measureText(":"), cy2 + cts * GLYPH_INK_BOTTOM_RATIO)
        }
        drawColon(canvas, largeColon, compactColon, p, base)
        // 当前帧字形 ink 底部（顶对齐 y + 约一个字高；无量纲比例，零绝对值）。
        // 供 drawDate 把日期放到时钟正下方——此前 drawDate 用另一套猜测坐标，导致重叠。
        val largeBottom = largeTop + rowGap + largeTs * GLYPH_INK_BOTTOM_RATIO
        val compactBottom = compactTop + compactTs * GLYPH_INK_BOTTOM_RATIO
        return lerp(largeBottom, compactBottom, p)
    }

    private fun drawInterpolatedGlyph(
        canvas: Canvas, ch: String, l: GlyphTarget, c: GlyphTarget, p: Float, base: Float
    ) {
        val scale = lerp(l.scale, c.scale, p)
        if (scale <= 0.01f) return
        val alpha = lerp(l.alpha, c.alpha, p)
        if (alpha <= 0.01f) return
        val x = lerp(l.x, c.x, p)
        val y = lerp(l.y, c.y, p)
        paint.textSize = base * scale
        paint.alpha = (255 * alpha).toInt()
        paint.color = baseColor
        canvas.drawText(ch, x, y - paint.fontMetrics.ascent, paint)
        paint.alpha = 255
    }

    private fun drawColon(
        canvas: Canvas, l: GlyphTarget, c: GlyphTarget, p: Float, base: Float
    ) {
        val scale = lerp(l.scale, c.scale, p)
        if (scale <= 0.01f) return
        val alpha = lerp(l.alpha, c.alpha, p)
        if (alpha <= 0.01f) return
        val x = lerp(l.x, c.x, p)
        val y = lerp(l.y, c.y, p)
        paint.textSize = base * scale
        paint.alpha = (255 * alpha).toInt()
        paint.color = baseColor
        canvas.drawText(":", x, y - paint.fontMetrics.ascent, paint)
        paint.alpha = 255
    }

    /**
     * 风格②（COE NumOverlapClockView）「堆叠时钟」：5 字形 H H : M M。
     *
     * 严格复刻 COE 三大机制（详见 COE_LOCKSCREEN_CLOCK_ANALYSIS.md）：
     *  ① 字号由「占屏宽/屏高比例 + 运行时实测字宽字高」反推（纯相对，无绝对基准）；
     *  ② ROUND 粗描边 + 超粗 numberOverlapFont，数字圆润厚重；
     *  ③ saveLayer + DST_OUT 挖空：先画底层字，再用 mask 笔把上层邻居字形描一遍，
     *     切断下层重叠笔画形成编织叠压（OVERLAPS={{1,3,3},{4,3},{},{4},{}}）。
     *
     * ★ 关键（此前一直错在这）：COE 的 compact 场景【字号与 stacked 相同】，只是把
     *   2×2 错位叠压【重排成单行 HH:MM】并移到左上给通知让位——绝不是把字号缩到 0.38×。
     *   此前缩小字号导致数字太小、圆孔 DST_OUT 挖空看不见。
     */
    private fun drawOverlap(canvas: Canvas, text: String): Float {
        if (text.length < 4) return height.toFloat()
        val chars = text.toCharArray()
        val digits = charArrayOf(chars[0], chars[1], ':', chars[2], chars[3])
        val p = sceneProgress
        // ★ doze 几何归零★：同 drawMorphGlyphs，AOD 位姿由外层 applyDozePose 统一施加。
        val dz = 0f
        val bx = burnInX
        val by = burnInY

        // numerals 字体自带 wght=1000/wdth=108；paint 残留 variation(wght 450) 会覆盖，
        // 故显式对齐（COE numberOverlapFont 的轴）。
        val numTypeface = numeralsTypeface()
        paint.typeface = numTypeface
        // numerals 轴固定 wght=1000/wdth=108：必须每帧显式写入 paint（残留的 morph 轴会覆盖），
        // 否则字形变细、ink 变小 → cutWidth 随之缩小 → 编织挖空切不断相邻笔画、堆叠样式消失。
        paint.setFontVariationSettings("'wght' 1000, 'wdth' 108")
        paint.textAlign = Paint.Align.LEFT
        paint.style = Paint.Style.FILL
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND

        // ---- 运行时实测单位字宽/字高（textSize=100 作参考，无量纲）----
        // COE 缓存：unit 度量仅依赖 numerals typeface，typeface 不变则零 getTextBounds。
        ensureUnitMetrics(numTypeface)
        val wUnit = unitW
        val hUnit = unitH
        val cUnit = unitC

        val d = STACK_DENSITY_RATIO
        // ---- ① 大钟字号：宽/高双约束反推，取较小者（纯相对，无绝对基准/dpi） ----
        val tsByWidth = width * STACK_ROW_WIDTH_FRACTION /
            (STACK_ROW_WIDTH_RATIO * (wUnit + 2f * d))
        val tsByHeight = height * STACK_ROW_HEIGHT_FRACTION /
            (STACK_ROW_HEIGHT_RATIO * (hUnit + 2f * d))
        val tsLarge = minOf(tsByWidth, tsByHeight).coerceAtLeast(1f)
        // compact 字号与大钟几乎相同（COE 语义），仅受「单行 HH:MM 占屏宽上限」约束。
        // COE compactAdvance：每段步进 = ink + 2×density；分十位(i=3)×0.75 收紧，其余全宽。
        // 总宽 ≈ 4×数字 + 冒号 - 0.25×数字（收紧量）→ 3.75wUnit + cUnit + 9.5d。
        val tsCompactByWidth = width * STACK_COMPACT_WIDTH_FRACTION /
            (3.75f * wUnit + cUnit + 9.5f * d)
        val tsCompact = minOf(tsLarge, tsCompactByWidth).coerceAtLeast(1f)
        val ts = lerp(tsLarge, tsCompact, p)
        if (ts <= 0f) return height.toFloat()
        paint.textSize = ts

        // ---- COE prepareFrame 度量：fMax2/fMax3 = ink + 2×density ----
        // COE 缓存：11 个字形 (0-9 + ':') 在当前 (tf, ts) 下的 ink box 只测一次；
        // AOD 过渡期 ts 固定 → 全程命中，零 getTextBounds；形变动画中 ts 逐帧变才重测。
        ensureGlyphBounds(numTypeface, ts)
        val density = ts * d
        var fMax2 = 0f
        var fMax3 = 0f
        for (i in 0..9) {
            val g = glyphBounds[i]
            fMax2 = maxOf(fMax2, g.width().toFloat() + 2f * density)
            fMax3 = maxOf(fMax3, g.height().toFloat() + 2f * density)
        }
        val rects = arrayOfNulls<android.graphics.Rect>(5)
        for (i in 0..4) rects[i] = glyphBounds[glyphIndex(digits[i])]
        // 展开态窄缝(0.10)↔折叠态宽缝(0.16)：折叠态需要更宽的 DST_OUT 挖空笔
        // 才能切断相邻字形笔画、恢复编织叠压（上一版统一 0.10 导致折叠态不堆叠）。
        val cutWidth = fMax2 * lerp(STACK_CUT_RATIO_LARGE, STACK_CUT_RATIO_COMPACT, p)

        // ---- 大钟 stacked 目标：2×2 错位叠压（COE prepareFrame stacked 分支） ----
        val rowW = STACK_ROW_WIDTH_RATIO * fMax2
        val rowH = STACK_ROW_HEIGHT_RATIO * fMax3
        val shiftX = STACK_SHIFT_X_RATIO * fMax2
        val shiftY = STACK_SHIFT_Y_RATIO * fMax3
        val largeCx = width / 2f + bx
        val stackTop = height * STACK_TOP_FRACTION + by
        val anchorX = largeCx - rowW / 2f
        // 右列（时个位 idx1、分个位 idx4）额外下沉 skewY → 左列偏上、右列偏下的错落。
        val skewY = STACK_SKEW_Y_RATIO * fMax3
        // ★★ COE AOD 四角炸开（prepareFrame dozing 分支）★★
        // COE: dozing 时 f8 = fMax3×0.25、f9 = fMax2×0.10，四角向外错位：
        //   时十(0) y-=f8（上）、时个(1) x+=f9（右）、分十(3) x-=f9（左）、分个(4) y+=f8（下）。
        // burst = dozeGeom（ClockMotion 插值的 0→1），与外层 geo 缩放/位移同一插值量，
        // 故炸开与缩放/淡化严格同步、首帧尾帧零跳变。只加到 LARGE 目标 sx/sy，
        // 经 sceneProgress 的 lerp 到 COMPACT 目标（lx/ly，不炸开）时自动衰减——对齐 COE
        // 「仅 stacked 态炸开」语义。
        // 位移全部相对 fMax2/fMax3（纯相对、零绝对 dp），跨 dpi 一致。
        val burst = dozeGeom.coerceIn(0f, 1f)
        val burstY = fMax3 * AOD_BURST_VERTICAL_RATIO * burst
        val burstX = fMax2 * AOD_BURST_HORIZONTAL_RATIO * burst
        val sx = floatArrayOf(
            anchorX + fMax2 / 2f,                       // 0 时十：x 不动
            anchorX + shiftX + fMax2 / 2f + burstX,    // 1 时个：右移 f9
            largeCx,                                     // 2 冒号：不动
            anchorX + fMax2 / 2f - burstX,              // 3 分十：左移 f9
            anchorX + shiftX + fMax2 / 2f               // 4 分个：x 不动
        )
        val sy = floatArrayOf(
            stackTop + fMax3 / 2f - burstY,             // 0 时十：上移 f8
            stackTop + fMax3 / 2f + skewY,              // 1 时个：y 不动
            stackTop + rowH / 2f,                        // 2 冒号：不动
            stackTop + fMax3 / 2f + shiftY,             // 3 分十：y 不动
            stackTop + fMax3 / 2f + shiftY + skewY + burstY // 4 分个：下移 f8
        )
        val sa = floatArrayOf(1f, 1f, 0f, 1f, 1f)  // 大钟隐藏冒号

        // ---- 小钟 compact 目标：左上单行 HH:MM（COE compactAdvance） ----
        // 起点用 OVERLAP 专用靠左比例（不再 0.25×宽导致偏右），字号已由 STACK_COMPACT_WIDTH_FRACTION 收紧。
        val compactLeft = width * OVERLAP_COMPACT_LEFT_RATIO +
            width * lerp(COMPACT_LEFT_OFFSET_RATIO, COMPACT_AOD_LEFT_OFFSET_RATIO, dz) + bx
        val compactTop = height * COMPACT_TOP_RATIO +
            width * lerp(COMPACT_TOP_OFFSET_RATIO, COMPACT_AOD_TOP_OFFSET_RATIO, dz) + by
        // 折叠态整体收紧比例：p=0(展开)→1.0 不影响大钟田字格；p=1(折叠)→收紧比例。
        // 用户反馈通知态"不够紧凑"：在 COE 分十位收紧基础上，对全部数字再统一收紧，
        // 使相邻字形交叠、编织缝更明显，回到图二那种紧凑交叠小钟。冒号(i==2)不收紧，
        // 保留全宽以维持两侧 DST_OUT 裁切缝。
        val compactTight = lerp(1f, STACK_COMPACT_ADVANCE_RATIO, p)
        val advance = FloatArray(5) { i ->
            val ink = (rects[i]?.width()?.toFloat() ?: (if (i == 2) cUnit else wUnit) * ts)
            // COE prepareFrame: widths[i] = 2×density + ink；
            // COE compactAdvance: 分十位(i=3)×0.75 收紧压向冒号，其余（含冒号）取全宽。
            // 此前把 0.75 误用在冒号 → 冒号被压窄、与分十位拉开，DST_OUT 挖空笔够不着，
            // 冒号两侧无重叠、无裁切缝。冒号改回全宽 + 分十位收紧后恢复 COE 编织关系。
            val w = ink + 2f * density
            when (i) {
                2 -> w                                          // 冒号全宽，保留裁切缝
                3 -> w * STACK_COMPACT_TENS_ADVANCE_RATIO * compactTight
                else -> w * compactTight
            }
        }
        val lx = FloatArray(5)
        var curX = compactLeft
        for (i in 0..4) {
            lx[i] = curX + advance[i] / 2f
            curX += advance[i]
        }
        // ★ 通知态左侧裁切★：把冒号(i=2)及其右侧字符(i=3/4)整体左移一点点，
        // 让冒号 ink 压向左邻时个位(i=1)右缘 → overlaps[1] 加入 i=2 后即可用冒号挖出
        // 「左边数字被冒号裁切」的缝，与右侧缝对称对齐。左移量 = 单字 ink 宽 × 相对比例，
        // 随形变进度 p 生效：展开态(p=0)不移动，大钟视觉不变；通知态(p=1)全力生效。
        val colonShift = fMax2 * STACK_COMPACT_COLON_LEFT_SHIFT_RATIO * p
        for (i in 2..4) lx[i] -= colonShift
        val ly = FloatArray(5) { compactTop + fMax3 / 2f }
        val la = floatArrayOf(1f, 1f, 1f, 1f, 1f)

        // ---- 逐字形在 stacked ↔ compact 中心间插值 ----
        val alphaArr = FloatArray(5) { lerp(sa[it], la[it], p) }
        val cxArr = FloatArray(5) { lerp(sx[it], lx[it], p) }
        val cyArr = FloatArray(5) { lerp(sy[it], ly[it], p) }
        // COE onDraw：textX = centerX - rect.exactCenterX(); baseline = centerY - rect.exactCenterY()
        val textX = FloatArray(5)
        val baselineArr = FloatArray(5)
        for (i in 0..4) {
            val r = rects[i] ?: continue
            textX[i] = cxArr[i] - r.exactCenterX()
            baselineArr[i] = cyArr[i] - r.exactCenterY()
        }

        // ---- COE 错落深浅染色（NumOverlapClockView.drawDigits 第414行）----
        // COE: 四数字依次 firstColor / secondColor / blend(first,second,alternate) /
        //      blend(second,first,alternate) → 深浅错落。first/second 由壁纸种子按 tone 派生。
        // COE prepareFrame: target.alternate = stacked ? 1 : 0 ——
        //   展开态(LARGE, p=0) alternate=1 → 第3位取 second、第4位取 first（强错落）；
        //   通知态(COMPACT, p=1) alternate=0 → 第3位取 first、第4位取 second。
        // 此前固定 0.5 是两者中间的「半混合色」，与 COE 都不符，故按形变进度插值。
        val first = clockFirstColor
        val second = clockSecondColor
        val alternate = lerp(1f, 0f, p)
        val colorFor = { i: Int -> when (i) {
            1, 2 -> second
            3 -> blend(first, second, alternate)
            4 -> blend(second, first, alternate)
            else -> first
        } }

        // ---- ③ layer = 所有可见字形 ink 包围盒并集，inset(-(border+cutWidth)) ----
        val layer = android.graphics.RectF()
        for (i in 0..4) {
            if (alphaArr[i] <= 0f) continue
            val r = rects[i] ?: continue
            layer.union(
                textX[i] + r.left, baselineArr[i] + r.top,
                textX[i] + r.right, baselineArr[i] + r.bottom
            )
        }
        // 当前帧字形真实 ink 底部（union 之后、外扩之前）——供 drawDate 把日期放到时钟下方。
        val inkBottom = if (layer.isEmpty) height.toFloat() else layer.bottom
        // ★ 双击命中区（OVERLAP）★：直接复用所有可见字形 ink 的并集（外扩之前），
        // 这是最精确的时钟真实占据区，零额外度量、零绝对 dp。
        clockInkLocal.set(if (layer.isEmpty) 0f else layer.left,
            if (layer.isEmpty) 0f else layer.top,
            if (layer.isEmpty) 0f else layer.right,
            if (layer.isEmpty) 0f else layer.bottom)
        // 外扩足够容纳加粗描边（density*2）与挖空笔（cutWidth），避免编织边被 layer 裁掉。
        val inset = -(density * 2f + cutWidth)
        layer.inset(inset, inset)
        if (layer.isEmpty) return inkBottom

        // COE OVERLAPS = {{1,3,3},{4,3},{},{4},{}}：画字形 i 后，把压在它上面的邻居
        // 用挖空笔再描一遍，切断下层重叠笔画 → 编织叠压（数字圆孔/交叉处清晰可见）。
        // ★ 通知态冒号裁切（两侧对称）★：COE 原版 overlaps[2]={}（冒号不参与编织），但用户要求：
        //  - 冒号被【右侧紧邻的分十位 i=3】裁切 → overlaps[2]={3}：画冒号后用分十位挖空冒号右侧；
        //  - 冒号【左边的时个位 i=1】被冒号裁切 → overlaps[1] 加入 i=2：画时个位后用冒号挖空其右缘，
        //    配合 lx[2..4] 的左移让冒号压到时个位上 → 形成"左边数字被冒号切断"的缝。
        //  两缝同由 cutWidth 决定 → 视觉对称对齐。
        // LARGE 展开态冒号 alpha=0（sa[2]=0f）根本不绘制，且 colonShift 随 p=0 为 0，
        // 故此改动只作用于通知态及形变中冒号可见时，不影响展开态大钟视觉。
        val overlaps = arrayOf(
            intArrayOf(1, 3, 3), intArrayOf(4, 3, 2), intArrayOf(3), intArrayOf(4), intArrayOf()
        )

        // ================= COE onDraw（第 838-850 行）doze 双层绘制 =================
        // COE drawDigits 第 412/414/418/422-424 行参数语义：
        //   z（dozing 层）、z2（第二遍 stroke 层）：
        //   - style  = (!z || z2) ? FILL : FILL_AND_STROKE   → 仅「AOD 第一遍」描边
        //   - color  = z2 ? WHITE : z ? strokeColor : 彩色
        //   - doze   = z2 ? 1 : (z ? doze : 1-doze)           → 亮屏层(1-doze)、AOD层(doze)
        //   - 挖空笔 = cutWidth + (z2 ? border : 0)
        // 亮屏只有一层彩色实心；AOD = 描边层 + DST_OUT 挖空层（挖出空心描边）。
        // dozeFade（COE 第二路 f2）由 ValueAnimator 在前 300ms 补间 → 两层交叉淡化即过渡动画；
        // 几何位移另走 dozeGeom（COE 第一路 f，ClockMotion 全程 750ms）。
        fun drawDigits(z: Boolean, z2: Boolean, doze: Float, simple: Boolean) {
            for (i in 0..4) {
                val a = alphaArr[i]
                if (a <= 0f) continue
                paint.blendMode = null
                paint.style = if (!z || z2) Paint.Style.FILL else Paint.Style.FILL_AND_STROKE
                paint.strokeWidth = density
                // COE drawDigits: z2→WHITE(挖空源)、z→strokeColor(AOD 空心描边)、亮屏→彩色。
                // 此前 z 层用 blend(baseColor, WHITE, .85) 是偏白灰，不是 COE 的 tone90 描边色。
                paint.color = if (z2) Color.WHITE
                              else if (z) clockStrokeColor
                              else colorFor(i)
                val fade = if (z2) 1f else if (z) doze else (1f - doze)
                paint.alpha = (255f * a * fade).toInt().coerceIn(0, 255)
                canvas.drawText(digits, i, 1, textX[i], baselineArr[i], paint)

                // simple=true 为历史轻量过渡开关（会跳过 DST_OUT 挖空令 AOD 细线条
                // 退回实心色块），现已不再启用；AOD→亮屏过渡同样走完整 COE 编织路径。
                if (simple) continue
                paint.blendMode = BlendMode.DST_OUT
                paint.style = Paint.Style.FILL_AND_STROKE
                paint.strokeWidth = cutWidth + (if (z2) density else 0f)
                for (over in overlaps[i]) {
                    val oa = alphaArr[over]
                    if (oa <= 0f) continue
                    paint.alpha = (255f * oa).toInt().coerceIn(0, 255)
                    canvas.drawText(digits, over, 1, textX[over], baselineArr[over], paint)
                }
            }
            paint.blendMode = null
        }

        // COE drawDigits 的 doze 淡化用第二路 f2（前 300ms 线性），几何仍用第一路 dozeGeom。
        val doze = dozeFade
        // ★ AOD→亮屏过渡保留挖空★：此前 transitioning 分支用 simple=true 跳过所有
        // DST_OUT 挖空笔与 saveLayer(aodMaskPaint)，结果 AOD 下被裁切成的细线条在
        // 过渡瞬间被取消裁剪、恢复成整块实心色块。现过渡期与稳态统一走完整 COE
        // 编织路径：AOD 层始终是「描边实心 + DST_OUT 内部挖空」的空心线条，
        // 再与亮屏实心层交叉淡化，线条→实心的变化连续且不冒出色块。
        // 层贡献 epsilon 阈值：贡献 <1% 的层直接跳过，稳态单层、仅真正交叉期双层。
        val LAYER_EPS = 0.01f
        // AOD 层（doze>EPS）：第一遍描边实心 + 第二遍 DST_OUT 挖空 → 空心描边数字。
        if (doze > LAYER_EPS) {
            val sc1 = canvas.saveLayer(layer, null)
            drawDigits(z = true, z2 = false, doze = doze, simple = false)
            val sc2 = canvas.saveLayer(layer, aodMaskPaint)
            drawDigits(z = true, z2 = true, doze = doze, simple = false)
            canvas.restoreToCount(sc2)
            canvas.restoreToCount(sc1)
        }
        // 亮屏层（doze<1-EPS）：彩色实心。
        if (doze < 1f - LAYER_EPS) {
            val sc3 = canvas.saveLayer(layer, null)
            drawDigits(z = false, z2 = false, doze = doze, simple = false)
            canvas.restoreToCount(sc3)
        }

        paint.blendMode = null
        paint.style = Paint.Style.FILL
        paint.strokeWidth = 0f
        paint.alpha = 255
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = cachedTypeface ?: paint.typeface
        applyVariation(currentVariation)
        return inkBottom
    }

    private fun blend(c0: Int, c1: Int, t: Float): Int {
        val a = (Color.alpha(c0) + (Color.alpha(c1) - Color.alpha(c0)) * t).toInt()
        val r = (Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t).toInt()
        val g = (Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t).toInt()
        val b = (Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t).toInt()
        return Color.argb(a, r, g, b)
    }

    /**
     * COE clockColor(seed, tone) 的等价实现（NumOverlapClockView#updatePalette 第 633-651 行）：
     * 取壁纸种子色的**色相**，在 CIELCh 里按 HCT tone 定明度、保留适度彩度，
     * 生成深浅两档字色——Material You / 莫奈色相的错落深染。
     *
     * ★ 严格对齐 COE 的 tone 常量（此前用 30/45、80/92 且深浅顺序颠倒，故配色不对）：
     *   - COE `z = !hasDarkTextHint`：亮壁纸(darkText=true)→z=false → first=27, second=15（深字）；
     *     暗壁纸(darkText=false)→z=true → first=96, second=84（浅字/AOD）。
     *   - strokeColor = clockColor(seed, 90)（COE 固定 tone 90，用于 AOD 空心描边）。
     * 注意 COE first 恒为「较亮/较深视场景」那一档：深字时 first(27) 比 second(15) 亮，
     * 浅字时 first(96) 比 second(84) 亮——first 始终比 second 高 12 tone。
     */
    private fun deriveClockColors(seed: Int, darkText: Boolean) {
        val hue = MonetColors.hueOf(seed)
        val firstTone: Double
        val secondTone: Double
        if (darkText) {
            // 亮壁纸深字：COE first=27 / second=15。
            firstTone = 27.0
            secondTone = 15.0
        } else {
            // 暗壁纸浅字：COE first=96 / second=84。
            firstTone = 96.0
            secondTone = 84.0
        }
        // 彩度：darkText 深字保持有色深字；浅字两档接近白，色域窄、彩度自然收敛。
        val c1 = 40.0.coerceAtMost(MonetColors.maxChromaAt(firstTone, hue))
        val c2 = 30.0.coerceAtMost(MonetColors.maxChromaAt(secondTone, hue))
        clockFirstColor = MonetColors.lchToArgb(firstTone, c1, hue)
        clockSecondColor = MonetColors.lchToArgb(secondTone, c2, hue)
        // COE strokeColor = clockColor(seed, 90)。
        val cs = 20.0.coerceAtMost(MonetColors.maxChromaAt(90.0, hue))
        clockStrokeColor = MonetColors.lchToArgb(90.0, cs, hue)
        baseColor = clockSecondColor
    }

    /**
     * 解析莫奈种子 —— 与 QS「莫奈取色优化」(MonetQSHooks.resolveSeed) **完全同款**链路。
     *
     * ★ 关键（用户要求）：跟随系统主题色，**绝不读壁纸**。
     *   旧实现在 ROM 源读 accent 失败时会 fallthrough 到 WallpaperManager 壁纸主色，
     *   WALLPAPER 源更是直接读壁纸 —— 动态壁纸时 `getWallpaperColors` 取不到主色 → 取色失败。
     *   现与 QS 对齐：只有 CUSTOM 源用自定义种子；其余一律读系统已生效的
     *   `android:color/system_accent1_600`（系统 Monet 跑过一轮的结果，跟随系统主题色），
     *   读不到就用 [NevisConfig.DEFAULT_SEED] 兜底。accent 色值带 2s TTL、资源 id 永久缓存。
     */
    private fun resolveSeed(): Int {
        if (seedSource == NevisConfig.SEED_SOURCE_CUSTOM && customSeed != 0) return customSeed
        // ROM / WALLPAPER 源：一律跟随系统主题色（QS 同款），不再读壁纸。
        return readSystemAccentSeed() ?: NevisConfig.DEFAULT_SEED
    }

    /** QS 同款：读系统已生效的 accent1_600（id 永久缓存 + 色值 2s TTL）。 */
    private fun readSystemAccentSeed(): Int? = runCatching {
        var id = accentColorId
        if (id == 0) {
            id = context.resources.getIdentifier("system_accent1_600", "color", "android")
            accentColorId = id
        }
        if (id == 0) return null
        val now = SystemClock.uptimeMillis()
        var c = lastAccentColor
        if (c == 0 || now - lastAccentResolveMs >= 2000L) {
            c = context.getColor(id)
            lastAccentColor = c
            lastAccentResolveMs = now
        }
        c
    }.getOrNull()

    /** 由 Hook 层注入种子源配置（与 QS 共用 KEY_SEED_SOURCE / KEY_CUSTOM_SEED）。 */
    fun setSeedSource(source: Int, custom: Int) {
        val changed = seedSource != source || customSeed != custom
        seedSource = source
        customSeed = custom
        if (changed) applyMonetColors()
    }

    /** 用当前种子 + 明暗模式刷新错落染色（配置注入 / 壁纸事件时显式重算）。 */
    private fun applyMonetColors() {
        wallpaperSeed = resolveSeed()
        lastDarkText = supportsDarkText
        deriveClockColors(wallpaperSeed, supportsDarkText)
        invalidate()
    }

    /**
     * ★★★ 与 QS「莫奈取色优化」完全同构的惰性重读（对齐 MonetQSHooks.paletteForGate）★★★
     *
     * QS 的机制是「事件驱动 + 惰性重读 + 变更检测」，没有定时器：
     *   1. 每次下拉面板（refreshAll）都会调 resolveSeed（2s TTL 去重，高频下每 2s 才真读一次）；
     *   2. paletteForGate 比对 paletteSeed/paletteDark，变了才重建色板；
     *   3. 因此开机早期兜底默认蓝后，用户下一次下拉就能追上生效后的系统主题色。
     *
     * 时钟完全照搬这套机制，只是把触发事件从「下拉面板」换成「时钟绘制 onDraw」：
     *   - resolveSeed() 与 QS 同款（读 system_accent1_600、id 永久缓存、色值 2s TTL、兜底蓝）；
     *   - 比对 wallpaperSeed/lastDarkText，变了才 deriveClockColors 重算字色（≈QS 重建色板）。
     * 这样只要时钟还在绘制，系统色一生效（TTL 到期后）就自动追上，无需任何定时器补读。
     *
     * 注意：读不到 accent 时 resolveSeed 返回 DEFAULT_SEED 且不写缓存，等 Monet 生效后
     * 下一次重读即可拿到真值；自定义种子源固定，比对相等自然跳过，无需特判。
     */
    private fun syncSeedLikeQs() {
        val fresh = resolveSeed()
        val dark = supportsDarkText
        if (fresh == wallpaperSeed && dark == lastDarkText) return
        wallpaperSeed = fresh
        lastDarkText = dark
        deriveClockColors(fresh, dark)
        // 纹理 key 含字色，下一帧自动重建；这里不 invalidate，避免 onDraw 内递归重绘。
    }

    /** 安装颜色变化监听：仅作重读系统主题色的触发信号（不读壁纸色），随 View 生命周期注册/注销。 */
    fun attachWallpaperListener() {
        if (wallpaperListener != null) return
        val wm = runCatching { WallpaperManager.getInstance(context) }.getOrNull() ?: return
        val listener = object : WallpaperManager.OnColorsChangedListener {
            override fun onColorsChanged(colors: WallpaperColors?, which: Int) {
                if (which and (WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM) != 0) {
                    post { applyMonetColors() }
                }
            }
        }
        wallpaperListener = listener
        runCatching { wm.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper())) }
    }

    /** 接收系统色板：supportsDarkText 决定深/浅字档；种子色跟随系统主题色（resolveSeed）。 */
    fun setClockPalette(palette: IntArray, darkText: Boolean) {
        clockPalette = palette.copyOf()
        supportsDarkText = darkText
        // 字色重算统一交给 onDraw 的 syncSeedLikeQs（比对 lastDarkText 变更才重算），
        // 与 QS「变更检测」同构，避免此处与惰性重读双重逻辑。
        invalidate()
    }

    // ---- ClockPlugin 回调转发 ----

    fun setDarkAmount(amount: Float) {
        if (darkAmount == amount && dozeAnimator == null) return
        darkAmount = amount
        // ★ 卡顿修复★：不再每帧改 View.alpha。
        // 该 View 挂在全屏容器（getBigClockView 返回，尺寸=整块大钟区域，接近全屏），
        // 对如此大的 View 每帧写 alpha 会让 RenderNode 每帧重建全屏离屏合成层 —— 这是
        // AOD↔亮屏过渡极其严重卡顿的主因。淡化效果已由 drawOverlap 内 doze 层的
        // paint.alpha 交叉淡化完整实现（z 层 = doze、亮屏层 = 1-doze），View alpha 纯属
        // 重复且代价高昂，故彻底移除，View 恒为不透明。

        // COE NumOverlapClockView.layoutFace（第 695-744 行）+ layoutFace$lambda（第 439-455 行）：
        // dozing 变化时启动 ValueAnimator(0..1, LinearInterpolator, DOZE_MOVE_DURATION=750ms)，
        // 每帧 animatedFraction 经【两路】插值再写入 current.interpolate(start, target, f, f2)：
        //   f  (几何：x/y/fontSize/cutWidth/border/colon/alternate) = ClockMotion(frac) 全程 750ms；
        //   f2 (doze：描边↔实心 alpha) = min(1, duration*frac/300) → 前 300ms 线性走完。
        // 此前只有单路 dozeProgress 且几何量用 darkAmount>0.5 布尔突变，过渡才生硬。
        // AOSP setDarkAmount 会被连续调用（0→1 多帧），只有跨 0.5 阈值才重启动画，避免每帧 cancel。
        val targetDoze = if (amount > 0.5f) 1f else 0f
        if (targetDoze != dozeTarget) {
            dozeTarget = targetDoze
            // ★ AOD 防烧屏★：进/出 AOD 立即刷新位移（不必等下一次 onTimeTick）；
            // 且须在下方栅格化纹理之前更新，让两张稳态纹理带上正确的烧屏偏移。
            updateBurnInOffset()
            dozeAnimator?.cancel()
            val fromGeom = dozeGeom
            val fromFade = dozeFade
            // ★ GPU 过渡★：动画启动前把两态稳态各栅格化一次（开销 2 帧），
            // 动画期 onDraw 只 drawBitmap 交叉淡化，主线程零 drawText/shaping。
            // 纹理由 rasterizeDozeTextures 内部临时改写 dozeGeom/dozeFade 为 0/1 后恢复，
            // 不影响 fromGeom/fromFade 的连续性。View 未测量好时该函数直接返回，
            // onDraw 自动回退逐帧路径，行为与改动前一致。
            // ★ OVERLAP 不栅格化★：AOD 四角炸开让 aod 态几何不同于 lit 态，crossfade 会重影；
            //   且 onDraw 已限定只有 SIMPLE 走纹理路径。OVERLAP 走逐帧轻量路径（不卡），
            //   栅格化纯属浪费，故跳过。
            if (style == Style.SIMPLE) rasterizeDozeTextures(timeDigits())
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = DOZE_MOVE_DURATION_MS
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { anim ->
                    val frac = anim.animatedValue as Float
                    // f：几何量，ClockMotion 路径插值器，全程 750ms 平滑（COE 第一路）。
                    dozeGeom = lerp(fromGeom, targetDoze, CLOCK_INTERPOLATOR.getInterpolation(frac))
                    // f2：淡化量，前 300ms 线性走完（COE 第二路 min(1,750*frac/300)）。
                    val fadeFrac = (DOZE_MOVE_DURATION_MS.toFloat() * frac / DOZE_FADE_DURATION_MS)
                        .coerceAtMost(1f)
                    dozeFade = lerp(fromFade, targetDoze, fadeFrac)
                    invalidate()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        // 动画结束释放大纹理，恢复正常逐帧稳态绘制（稳态本就无需纹理）。
                        releaseDozeTextures()
                    }
                })
                dozeAnimator = this
                start()
            }
        }
        morphTo(targetVariation(), animate = true)
        invalidate()
    }

    /** doze 动画的目标值（0=亮屏 / 1=AOD），用于判断是否跨阈值重启动画。 */
    @Volatile private var dozeTarget = 0f

    /**
     * 通知状态变化：驱动 LARGE（田字格大钟）↔ COMPACT（左上单行小钟）形变位移。
     */
    fun setHasNotifications(has: Boolean) {
        if (hasNotifications == has) return
        hasNotifications = has
        scene = if (has) Scene.COMPACT else Scene.LARGE
        val target = if (has) 1f else 0f
        sceneAnimator?.cancel()
        ValueAnimator.ofFloat(sceneProgress, target).apply {
            duration = MORPH_DURATION_MS
            interpolator = CLOCK_INTERPOLATOR
            addUpdateListener { anim ->
                sceneProgress = anim.animatedValue as Float
                invalidate()
                // 形变每帧请求系统重算通知栈 padding，使通知随容器占位收缩/恢复平滑跟随。
                onSceneProgress?.invoke()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    sceneProgress = target
                    invalidate()
                    onSceneProgress?.invoke()
                }
            })
            start()
            sceneAnimator = this
        }
        morphTo(targetVariation(), animate = true)
    }

    fun setClockTextColor(@Suppress("UNUSED_PARAMETER") color: Int) {
        // AOD 莫奈取色：ROM 经 ClockPlugin.setTextColor() 传入的常是「AOD 强调色」（本机为绿色），
        // 直接拿它当种子会让 AOD 空心描边变绿、与亮屏脱节。用户要求 AOD 跟随系统主题色，
        // 故始终用 resolveSeed 得到的系统主题色种子派生，忽略传入的 AOD 固定色。
        deriveClockColors(wallpaperSeed, supportsDarkText)
        invalidate()
    }

    fun setClockStyle(@Suppress("UNUSED_PARAMETER") s: Paint.Style) {
        paint.style = Paint.Style.FILL
    }

    fun setBurnInOffsetX(px: Float) { burnInX = px; invalidate() }
    fun setBurnInOffsetY(px: Float) { burnInY = px; invalidate() }

    /** Hook 层注册 AOD 防烧屏位移同步回调（用于 ROM 充电信息 title 跟随）。 */
    fun setBurnInOffsetListener(cb: ((Float, Float) -> Unit)?) { onBurnInOffsetChanged = cb }

    /** 当前防烧屏 X 偏移（供 Hook 层在充电信息文字更新时补同步）。 */
    fun currentBurnInX(): Float = burnInX
    /** 当前防烧屏 Y 偏移（供 Hook 层在充电信息文字更新时补同步）。 */
    fun currentBurnInY(): Float = burnInY

    /**
     * 每分钟由系统 ClockPlugin#onTimeTick 驱动（对齐 COE：updateBurnInOffset(now/60000)）。
     * 仅 AOD 稳态轮换位移方向；非 AOD 归零。位移量 = 一个描边宽度（纯相对、随实测字号自适应）。
     */
    fun timeTick() {
        updateBurnInOffset()
        // 种子重读已与 QS 同构：挂在 onDraw 的 syncSeedLikeQs（事件驱动 + 2s TTL），
        // 不再单独定时器补读；此处的 invalidate 会让 onDraw 走一次惰性重读。
        invalidate()
    }

    fun onTimeZoneChanged() = invalidate()

    /**
     * 计算并应用本分钟的防烧屏位移。
     * - 方向：minute % 4 → 0=上、1=右、2=下、3=左（轮流，避免烧屏）；
     * - 幅度：描边宽度 = baseTextSize() × STACK_DENSITY_RATIO × BURN_IN_STROKE_RATIO，
     *   全部来自实测宽度 × 无量纲比例，跨 dpi 一致、零绝对 dp；
     * - 门控：仅 AOD（dozeTarget>0.5f）；亮屏强制 (0,0)；同一分钟幂等。
     * 变化后回调 Hook 层，让 ROM 充电信息 title 同步到相同偏移。
     */
    private fun updateBurnInOffset() {
        val aod = dozeTarget > 0.5f
        if (!aod) {
            if (burnInX != 0f || burnInY != 0f) {
                burnInX = 0f
                burnInY = 0f
                onBurnInOffsetChanged?.invoke(0f, 0f)
            }
            lastBurnInMinute = -1L
            return
        }
        val minute = System.currentTimeMillis() / 60000L
        if (minute == lastBurnInMinute) return
        lastBurnInMinute = minute
        val step = (minute % 4L).toInt()   // 0上 1右 2下 3左
        val stroke = baseTextSize() * STACK_DENSITY_RATIO * BURN_IN_STROKE_RATIO
        val nx: Float
        val ny: Float
        when (step) {
            0 -> { nx = 0f; ny = -stroke }
            1 -> { nx = stroke; ny = 0f }
            2 -> { nx = 0f; ny = stroke }
            else -> { nx = -stroke; ny = 0f }
        }
        if (nx == burnInX && ny == burnInY) return
        burnInX = nx
        burnInY = ny
        onBurnInOffsetChanged?.invoke(nx, ny)
    }

    /** 当前形变状态下紧凑单行小钟占据的底部 Y（相对本 View 顶部），供 getPreferredY 让位通知栈。纯相对。 */
    fun clockBottomY(): Int {
        val top = height * COMPACT_TOP_RATIO + width * COMPACT_TOP_OFFSET_RATIO
        return (top + width * 0.30f).toInt().coerceAtMost(height).coerceAtLeast(0)
    }

    fun destroy() {
        morphAnimator?.cancel()
        sceneAnimator?.cancel()
        dozeAnimator?.cancel()
        morphAnimator = null
        sceneAnimator = null
        dozeAnimator = null
        releaseDozeTextures()
        wallpaperListener?.let { listener ->
            runCatching {
                WallpaperManager.getInstance(context).removeOnColorsChangedListener(listener)
            }
        }
        wallpaperListener = null
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Cubic
import androidx.graphics.shapes.Morph
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.navBarIconBlockColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * 关于页「作者」→「关于」区域的 **Pixel 开机向导风格双图形动画**（仿 Google Pixel
 * 设置向导：一个大图形在底部、一个小图形在右侧做下落动画，两者碰撞后同时切换形状，
 * 大图形受击轻微下沉、小图形反弹回原位，循环往复）。
 *
 * 移植自 CSE 的 v515 交接包。与 CSE 的差别：CSE 把本组件放进 `LargeTitlePage` 的
 * 记录端（被顶栏 miuix 模糊库模糊），而本模块已移除 miuix 模糊（minSdk=30，
 * RuntimeShader 需 Android 13+），改用 `NevisPage` 的 `backgroundContent` 背景层 ——
 * 图形落在页面底色之上、卡片之下，不被模糊，但碰撞 / 弹簧 / 视差 / 取色逻辑完全一致。
 *
 * ### 配色
 * 直接读取 navigation bar 图标所在的背景色块（`MaterialTheme.colorScheme.secondaryContainer`）——
 * 与首页状态卡片的 `m3eSeedTint` / `navBarIconBlockColor` 同源。该角色色随深/浅主题自动切换
 * （浅色档≈tone90、深色档≈tone30），「深/浅色模式都要」天然满足，不再用种子色重新派生。
 *
 * ### 随机起始形状（进程级只随机一次）
 * 打开应用时由共享的 [rememberRandomShapeStart] 按槽位（大图形=0、小图形=1）各抽一个形状索引，
 * 并缓存整个进程生命周期；切页 / 子树销毁重建导致的重挂载会读到同一缓存值。
 * 大、小图形各占一个槽位、各自独立随机，小图形仍强制与大图形错开。随机的是**起始图案**，
 * 动画的**时间相位**仍由 [wizardNowMs] 全局时钟续算，与随机起点正交。
 *
 * ### 动画参数
 *  - **旋转**：`GLOBAL_ROTATION_DURATION_MS = 18664ms/圈`，由全局时钟推导。
 *  - **形变**：`WIZARD_MORPH_MS = 175ms`，触发时机由固定等待改为「碰撞瞬间」。
 *  - **单周期 [WIZARD_CYCLE_MS]**：下落 1400 + 形变 175 + 回弹 1900 + 停顿 800 = 4275。
 *
 * ### 跟随列表（视差 + 淡出）
 * 通过 [scrollState] 读取滚动位置：图形随列表带阻尼地上移，并随滚动淡出。
 * `scrollState.value` 在 `Canvas` 绘制 lambda **内部每帧读取**，保证永远是最新滚动位置。
 *
 * 形状几何复用 [loadMorphGeometry] / [buildMorphPath]（与首页 StatusCard 同一套官方
 * `IndeterminateIndicatorPolygons` 数据），全链路 [runCatching] 兜底。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3eWizardFigures(
    modifier: Modifier = Modifier,
    lightColor: Color = navBarIconBlockColor(),
    /** 列表滚动状态：非空时图形随列表带阻尼上移并淡出；null 则固定显示。 */
    scrollState: ScrollState? = null,
) {
    // 重绘触发器：仅用于驱动 Canvas 每帧重绘。真实动画相位改由「进程级单调时钟」
    // [wizardNowMs] 推导，与组合 / 分页刷新导致的重挂载解耦 → 切回本页时相位从全局时钟
    // 续算，不再跳回初始态（消除「顿」）。
    val transition = rememberInfiniteTransition(label = "wizard_figures")
    val tickState: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(16, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wizard_tick"
    )

    // 形状数据只在 composition 时加载一次；失败 → null → 退化旋转方块兜底。
    val geometry = remember { loadMorphGeometry() }
    val shapeCount = (geometry?.morphs?.size ?: 1).coerceAtLeast(1)

    // 进程级随机一次（打开应用时抽，切页不重抽）。大/小各占一个槽位（0/1），独立随机。
    val largeShapeStart = rememberRandomShapeStart(0, shapeCount)
    val smallShapeStart = rememberRandomShapeStart(1, shapeCount)

    val path = remember { Path() }

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        // 进程级单调时钟（毫秒）
        val now = wizardNowMs()
        // 主时钟相位（0..1 循环）。
        val t = ((now % WIZARD_CYCLE_MS) / WIZARD_CYCLE_MS.toFloat())
        // 触发每帧重绘：读取 tickState 即订阅其每帧变化。
        tickState.value
        val rot = ((now % GLOBAL_ROTATION_DURATION_MS) / GLOBAL_ROTATION_DURATION_MS.toFloat()) * 360f

        // ★ 跟随列表：每帧直接读 scrollState.value。
        val scrollPx = scrollState?.value ?: 0
        val followPx = scrollPx * SCROLL_DAMPING

        // 淡出：随滚动位置推导，滚过 FADE_RANGE_FRAC 屏高后完全透明（上滑淡出）。
        val listAlpha = (1f - scrollPx / (h * FADE_RANGE_FRAC)).coerceIn(0f, 1f)
        if (listAlpha <= 0.001f) return@Canvas // 完全淡出后跳过绘制，省一帧。

        // 形状相位：由全局时钟推导，每过一整周期 +1 → 每次碰撞切到「下一组」形状。
        val shapePhase = ((now % (WIZARD_CYCLE_MS.toLong() * shapeCount)) /
            (WIZARD_CYCLE_MS.toLong() * shapeCount).toFloat()) * shapeCount
        // 把「形状序列」整体平移到随机起点 —— 每次加载控件从不同图案开始播放，
        // 而 shapePhase 决定的是「第几段动画」(时间相位，续算不重置)，两者正交、互不干扰。
        val phaseStep = floor(shapePhase).toInt() % shapeCount
        val idx = (phaseStep + largeShapeStart) % shapeCount
        val nxt = (idx + 1) % shapeCount
        // 小图形与大图形显示不同图案；小图形独立随机起点，撞上大图形时再错开 1。
        var idx2 = (phaseStep + smallShapeStart) % shapeCount
        if (shapeCount > 1 && idx2 == idx) idx2 = (idx2 + 1) % shapeCount
        val nxt2 = (idx2 + 1) % shapeCount

        // 每次「碰撞后」以 50% 概率切换小图形旋转方向。
        val cycleIndex = (now / WIZARD_CYCLE_MS).toInt()
        val collisions = cycleIndex + if (t >= WIZARD_FALL_END) 1 else 0
        val smallDir = if ((((collisions * 0x9E3779B1.toInt()) ushr 31) and 1) == 0) 1f else -1f

        // 形变进度：碰撞前 0、碰撞段 0→1（easeInOutCubic）、碰撞后保持 1。
        val morphT = when {
            t < WIZARD_FALL_END -> 0f
            t < WIZARD_IMPACT_END -> easeInOutCubic((t - WIZARD_FALL_END) / (WIZARD_IMPACT_END - WIZARD_FALL_END))
            else -> 1f
        }

        // 布局（按画布尺寸比例，自适应任意屏幕）。
        val largeR = minOf(w, h) * LARGE_R_FRAC
        val largeCx = w * 0.42f
        // 大图形圆心基线：屏幕 66% 高度 + 半个半径；v231 初版整体下移 50dp，
        // 设计要求"再往下 25dp" ⇒ 合计下移 75dp，更贴底、进一步拉开与小图形落点纵向间距。
        val largeCyBase = h * 0.66f + largeR * 0.5f + 75f * density
        val smallR = largeR * SMALL_RATIO
        val smallCx = w * 0.70f
        // 小图形静止最高点（圆心 y）。v231 初版误把"上移 50dp"实现成 +50dp（下移），
        // 使用者纠正应为**上移 50dp**：从原始 25dp 改为 -25dp（圆心移到屏幕上方之外）。
        // 这样小图形从屏外上方坠入、碰撞大图形、再弹回屏外，下落/回弹全程在屏内可见、
        // 且落程更长更有"下落"观感（仿 Pixel 向导从顶部坠入）。
        val restTopY = -25f * density
        // 形状感知接触点（精确对齐小图形实际落点 x）。
        val largePts = sampleShapeOutline(geometry, idx, nxt, morphT, largeR * 2f, rot, largeCx, largeCyBase, largeR)
        val smallPts = sampleShapeOutline(geometry, idx2, nxt2, morphT, smallR * 2f, rot * smallDir, smallCx, 0f, smallR)
        var smallHalfW = 0f
        for (p in smallPts) {
            val d = abs(p.first - smallCx)
            if (d > smallHalfW) smallHalfW = d
        }
        var smallBottomRel = 0f
        for (p in smallPts) {
            if (p.second > smallBottomRel) smallBottomRel = p.second
        }
        var largeTopAtX = Float.MAX_VALUE
        var found = false
        for (p in largePts) {
            if (p.first >= smallCx - smallHalfW && p.first <= smallCx + smallHalfW) {
                found = true
                if (p.second < largeTopAtX) largeTopAtX = p.second
            }
        }
        if (!found) largeTopAtX = largeCyBase - largeR // 兜底：完全错开时用近似。
        val collideY = largeTopAtX - smallBottomRel

        // 小图形纵向位置：① 下落（easeIn 慢→快）→ ② 撞击瞬间立即回弹（easeOut 快→慢）→
        //   ③ 到达最高点后停顿 PAUSE_MS，再进入下一周期。
        val smallY = when {
            t < WIZARD_FALL_END -> {
                val f = t / WIZARD_FALL_END
                lerp(restTopY, collideY, easeInCubic(f))
            }
            t < WIZARD_BOUNCE_END -> {
                val f = (t - WIZARD_FALL_END) / (WIZARD_BOUNCE_END - WIZARD_FALL_END)
                lerp(collideY, restTopY, easeOutCubic(f))
            }
            else -> restTopY // 最高点停顿 PAUSE_MS
        }

        // 大图形受击弹簧位移：碰撞后下沉、快速到最深、再带过冲回弹、衰减归零。
        val recoilPhase = ((t - WIZARD_FALL_END) / (WIZARD_RECOIL_END - WIZARD_FALL_END)).coerceIn(0f, 1f)
        val recoil = if (t >= WIZARD_FALL_END) springRecoil(recoilPhase) * largeR * RECOIL_FRAC else 0f
        val largeCy = largeCyBase + recoil

        // 视差跟随：整体随列表上移 followPx（速率 < 内容 → 阻尼滞后）。
        val oy = -followPx
        val color = lightColor.copy(alpha = FIGURE_ALPHA * listAlpha)

        if (geometry == null || geometry.morphs.isEmpty()) {
            drawWizardFallback(path, color, largeCx, largeCy + oy, largeR, smallCx, smallY + oy, smallR, rot)
        } else {
            // 大图形单方向慢旋；小图形用「偏移一组」形状相位（与大图形不同图案）+
            // 碰撞后 50% 切换旋转方向（rot * smallDir）。
            drawWizardShape(geometry, path, color, idx, nxt, morphT, largeCx, largeCy + oy, largeR * 2f, rot)
            drawWizardShape(geometry, path, color, idx2, nxt2, morphT, smallCx, smallY + oy, smallR * 2f, rot * smallDir)
        }
    }
}

/** 画一个由 [idx]→[nxt] 形变、居中于 (cx,cy)、直径 [shapeSize] 的 M3E 图形（绕中心 [rotation] 度缓慢旋转）。 */
private fun DrawScope.drawWizardShape(
    geometry: MorphGeometry,
    path: Path,
    color: Color,
    idx: Int,
    nxt: Int,
    morphT: Float,
    cx: Float,
    cy: Float,
    shapeSize: Float,
    rotation: Float
) {
    val morphs = geometry.morphs
    val count = morphs.size
    val i = idx.coerceIn(0, count - 1)
    val j = nxt.coerceIn(0, count - 1)
    val centers = geometry.centers
    val fitX = centers[i * 2] + (centers[j * 2] - centers[i * 2]) * morphT
    val fitY = centers[i * 2 + 1] + (centers[j * 2 + 1] - centers[i * 2 + 1]) * morphT

    buildMorphPath(
        path = path,
        cubics = morphs[i].asCubics(morphT),
        ccx = fitX,
        ccy = fitY,
        baseSize = shapeSize,
        cx = cx,
        cy = cy,
        bounds = geometry.bounds
    )
    rotate(degrees = rotation, pivot = Offset(cx, cy)) {
        drawPath(path = path, color = color)
    }
}

/** 形状库缺失时的兜底：两个随主时钟旋转（[rotation] 度）的方块，零第三方依赖。 */
private fun DrawScope.drawWizardFallback(
    path: Path,
    color: Color,
    largeCx: Float,
    largeCy: Float,
    largeR: Float,
    smallCx: Float,
    smallY: Float,
    smallR: Float,
    rotation: Float
) {
    path.rewind()
    path.moveTo(largeCx - largeR, largeCy - largeR)
    path.lineTo(largeCx + largeR, largeCy - largeR)
    path.lineTo(largeCx + largeR, largeCy + largeR)
    path.lineTo(largeCx - largeR, largeCy + largeR)
    path.close()
    rotate(degrees = rotation, pivot = Offset(largeCx, largeCy)) { drawPath(path, color) }

    path.rewind()
    path.moveTo(smallCx - smallR, smallY - smallR)
    path.lineTo(smallCx + smallR, smallY - smallR)
    path.lineTo(smallCx + smallR, smallY + smallR)
    path.lineTo(smallCx - smallR, smallY + smallR)
    path.close()
    rotate(degrees = -rotation, pivot = Offset(smallCx, smallY)) { drawPath(path, color) }
}

/** ease-in：慢 → 快（小图形下落段，撞击点速度最大）。 */
private fun easeInCubic(x: Float): Float = x * x * x

/** ease-out：快 → 慢（小图形回升段，回到原点时速度归零、不再过冲）。 */
private fun easeOutCubic(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)

/** 受击弹簧位移：相位 0→1，起点 0、终点 0，先快速下沉（正峰）再带阻尼过冲回弹。 */
private fun springRecoil(phase: Float): Float {
    if (phase <= 0f || phase >= 1f) return 0f
    val omega = 2f * PI.toFloat() * 1.5f
    val damp = 3.0f
    return (sin(phase * omega) * exp(-damp * phase)).toFloat()
}

/** 三次贝塞尔曲线在参数 [t] 处的点（x,y）。用于采样曲线本身（而不仅是控制点）。 */
private fun cubicPointAt(c: Cubic, t: Float): Pair<Float, Float> {
    val u = 1f - t
    val a = u * u * u
    val b = 3f * u * u * t
    val cc = 3f * u * t * t
    val d = t * t * t
    return (a * c.anchor0X + b * c.control0X + cc * c.control1X + d * c.anchor1X) to
        (a * c.anchor0Y + b * c.control0Y + cc * c.control1Y + d * c.anchor1Y)
}

/** 曲线采样点（落在曲线上，覆盖整段，逼近真实竖直极值）。 */
private val CUBIC_SAMPLES = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/**
 * 采样某图形在「当前旋转 + 当前形变」下的轮廓点（绝对坐标，已绕 (cx,cy) 旋转）。
 * `scale`/`fit` 与 [buildMorphPath] 完全一致，故采样到的就是实际绘制轮廓。曲线按 [CUBIC_SAMPLES]
 * 取点（落在曲线上，逼近真实极值）；形状库缺失时退化为旋转方块四顶点。
 * 调用方据此求接触点：大图形在小图形水平跨度内的最高点 − 小图形自身最下沿相对中心的偏移。
 */
private fun sampleShapeOutline(
    geometry: MorphGeometry?,
    idx: Int,
    nxt: Int,
    morphT: Float,
    shapeSize: Float,
    rotationDeg: Float,
    cx: Float,
    cy: Float,
    r: Float
): List<Pair<Float, Float>> {
    val rad = rotationDeg * PI.toFloat() / 180f
    val cos = cos(rad)
    val sin = sin(rad)
    val pts = mutableListOf<Pair<Float, Float>>()
    if (geometry != null && geometry.morphs.isNotEmpty()) {
        val count = geometry.morphs.size
        val i = idx.coerceIn(0, count - 1)
        val j = nxt.coerceIn(0, count - 1)
        val centers = geometry.centers
        val fitX = centers[i * 2] + (centers[j * 2] - centers[i * 2]) * morphT
        val fitY = centers[i * 2 + 1] + (centers[j * 2 + 1] - centers[i * 2 + 1]) * morphT
        val cubics = geometry.morphs[i].asCubics(morphT)
        val span = maxOf(
            geometry.bounds[2] - geometry.bounds[0],
            geometry.bounds[3] - geometry.bounds[1],
            MIN_SPAN
        )
        val scale = shapeSize / span
        for (c in cubics) {
            for (tt in CUBIC_SAMPLES) {
                val p = cubicPointAt(c, tt)
                val lx = (p.first - fitX) * scale
                val ly = (p.second - fitY) * scale
                pts.add(cx + (lx * cos - ly * sin) to cy + (lx * sin + ly * cos))
            }
        }
    } else {
        // 兜底：旋转方块四顶点。
        val corners = listOf(-r to -r, r to -r, r to r, -r to r)
        for ((ox, oy) in corners) {
            pts.add(cx + (ox * cos - oy * sin) to cy + (ox * sin + oy * cos))
        }
    }
    return pts
}

// ===================== 编排参数 =====================
/** 旋转周期：仿 StatusCard 的 18664ms/圈（独立慢速旋转，不随形变变速）。 */
private const val GLOBAL_ROTATION_DURATION_MS = 18664
/**
 * 单周期总时长 = 下落 1400 + 形变 175 + 回弹 1900 + 最高点停顿 800 = 4275。
 * 小图形下落更慢、回弹更慢、最高点停顿更短。
 */
private const val WIZARD_CYCLE_MS = 4275
/** 下落段时长（easeIn 慢→快，撞击点速度最大）。 */
private const val WIZARD_FALL_MS = 1400
/** 碰撞形变段时长：两图形切换图案更快。 */
private const val WIZARD_MORPH_MS = 175
/** 反弹段时长（碰撞后回弹归位，easeOut 快→慢）。 */
private const val WIZARD_BOUNCE_MS = 1900
/** 小图形回到最高点后的停顿时长。 */
private const val WIZARD_PAUSE_MS = 800
/** 大图形受击位移时长：受击弹簧回弹。 */
private const val WIZARD_RECOIL_MS = 2550
private val WIZARD_FALL_END = WIZARD_FALL_MS / WIZARD_CYCLE_MS.toFloat()
private val WIZARD_IMPACT_END = (WIZARD_FALL_MS + WIZARD_MORPH_MS) / WIZARD_CYCLE_MS.toFloat()
private val WIZARD_BOUNCE_END =
    (WIZARD_FALL_MS + WIZARD_MORPH_MS + WIZARD_BOUNCE_MS) / WIZARD_CYCLE_MS.toFloat()
/** 大图形受击位移的结束进度（超过则弹簧已衰减归零）。 */
private val WIZARD_RECOIL_END =
    (WIZARD_FALL_MS + WIZARD_RECOIL_MS) / WIZARD_CYCLE_MS.toFloat()
/** 大图形半径占 min(w,h) 的比例。 */
private const val LARGE_R_FRAC = 0.759f
/** 小图形半径 = 大图形半径的比例。 */
private const val SMALL_RATIO = 0.5f
/** 大图形受击弹簧幅度（相对自身半径的比例）。 */
private const val RECOIL_FRAC = 0.3f
/** 图形填充不透明度：100%（不再半透明合成）。滚动淡出仍由 listAlpha 单独作用。 */
private const val FIGURE_ALPHA = 1.0f
/** 视差阻尼：图形随列表移动的速率（<1 → 滞后于内容，产生阻尼感）。 */
private const val SCROLL_DAMPING = 0.5f
/** 淡出范围：滚动多少屏高后图形完全透明（上滑淡出）。 */
private const val FADE_RANGE_FRAC = 0.6f

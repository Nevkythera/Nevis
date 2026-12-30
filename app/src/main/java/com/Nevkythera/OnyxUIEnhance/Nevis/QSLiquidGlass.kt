package com.Nevkythera.OnyxUIEnhance.Nevis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 液态玻璃参数（对齐 clox 的 droplet 参数与默认值，单位与范围一致）。
 */
data class QSLiquidGlassLook(
    val blur: Boolean = true,
    val blurPx: Int = 5,
    val refract: Int = -75,
    val rim: Int = 50,
    val mag: Int = 20,
    val chroma: Int = 28,
    val tint: Int = 4,
    val rimLight: Int = 64,
    val spec: Int = 60,
    val shadow: Int = 27,
    /** 采样率（相对屏幕宽度的百分比，20~100）：50% ≈ 360px@720p。 */
    val sampleScale: Int = 50,
    /**
     * 实时采样帧率（0~30 fps）：0 表示只在下拉首帧抓一次，非 0 时展开态持续刷新。
     * 默认 0 避免展开态自反馈，设置内仍可手动开启实时采样。
     */
    val sampleFps: Int = 0,
    /** 采样遮罩层（预烧进背景帧）独立调节：不透明度 0..100。 */
    val scrimOpacity: Int = 70,
    /** 采样遮罩层染色浓度 0..100：0% 中性黑/白，100% 莫奈 scrim 色相。 */
    val scrimConcentration: Int = 50,
    /** 采样遮罩层色调：0=跟随系统，1=深色，2=亮色。 */
    val scrimTone: Int = 0,
) {
    companion object {
        val DEFAULT = QSLiquidGlassLook()
    }
}

/**
 * 液态玻璃抓帧源（SystemUI 进程内特权路径，与 ROM GlobalScreenshot 同源）。
 *
 * 采样链路保持不变：`SurfaceControl.screenshot(Rect(0,0,screenW,screenH), outW, outH, 0)`
 * 抓整屏，拷成 ARGB_8888 后做 3 组双向盒式模糊、预烧莫奈 scrim，写入三缓冲轮转位图。
 * 纹理固定在屏幕坐标系 `(0,0)`，与下拉/滚动位移解耦。
 */
object QSLiquidGlassBackdrop {
    @Volatile private var currentFrame: Frame? = null
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    private val worker: Handler = Handler(
        HandlerThread("nevis-qs-glass").apply { start() }.looper,
    )

    val frame: Frame? get() = currentFrame

    fun addFrameListener(l: () -> Unit) { listeners.add(l) }
    fun removeFrameListener(l: () -> Unit) { listeners.remove(l) }

    /** 三块固定 ARGB_8888 缓冲轮转，已发布位图永不 recycle。 */
    private val buffers = arrayOfNulls<Bitmap>(3)
    private var bufferIndex = 0

    @Synchronized
    private fun nextBuffer(w: Int, h: Int): Bitmap {
        val cur = buffers[bufferIndex]
        return if (cur != null && !cur.isRecycled && cur.width == w && cur.height == h) {
            cur
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { buffers[bufferIndex] = it }
        }
    }

    private fun publish(f: Frame?) {
        currentFrame = f
        listeners.forEach { runCatching { it() } }
    }

    /** 磁贴几何/圆角变化时只标脏蒙版，不触发 Compose 重组。 */
    fun notifyGeometryChanged() = listeners.forEach { runCatching { it() } }

    fun intervalForFps(fps: Int): Long =
        if (fps <= 0) 90L else (1000L / fps).coerceIn(33L, 1000L)

    @Volatile
    var busy: Boolean = false
        private set

    const val intervalMs: Int = 90

    @Volatile
    private var generation = 0L

    /**
     * 实时采样（sampleFps > 0）抓帧期间临时隐藏玻璃磁贴，防止 SurfaceControl.screenshot
     * 把已绘制的上一帧玻璃抓进下一帧纹理，形成逐帧自反馈的「超现实模糊」。
     */
    @Volatile
    var suppressDraw: Boolean = false
        private set

    /** 诊断日志出口：由 Hook 侧设置为 HookLog，Compose 层与之共用同一通道。 */
    @Volatile
    var diagLog: (String) -> Unit = {}

    private var errorStackLogged = 0

    class Frame(
        val bitmap: Bitmap,
        /** 已模糊并预烧 scrim 的纹理像素，供逐像素折射直接读取（与 bitmap 内容一致）。 */
        val pixels: IntArray,
        /** 抓帧时的屏幕宽（px），纹理坐标基准。 */
        val screenWidth: Int,
        /** 抓帧时的屏幕高（px），纹理坐标基准。 */
        val screenHeight: Int,
        /** 纹理相对屏幕的 X 缩放比 = bitmap.width / screenWidth。 */
        val scaleX: Float,
        /** 纹理相对屏幕的 Y 缩放比 = bitmap.height / screenHeight。 */
        val scaleY: Float,
        /** 同源莫奈 scrim（已预烧进 pixels）。 */
        val scrimColor: Int,
        /** 浅色主题：高光与边缘光改暗色，避免把采样纹理洗白。 */
        val lightText: Boolean,
        /** 抓到的原始帧平均亮度（0..255），用于区分干净帧与 scrim 压黑帧。 */
        val avgLuma: Int = -1,
        val capturedAt: Long = System.currentTimeMillis(),
    )

    /** 触发一次抓帧；[log] 回传诊断信息给 HookLog。 */
    fun capture(
        display: Display?,
        root: View?,
        scrimColor: Int,
        lightText: Boolean,
        look: QSLiquidGlassLook,
        log: (String) -> Unit = {},
        onResult: (Boolean) -> Unit = {},
    ) {
        if (busy) return
        busy = true
        val gen = generation
        val metrics = DisplayMetrics().also { display?.getRealMetrics(it) }
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        val rootInfo = root?.let { "${it.width}x${it.height}" } ?: "null"
        worker.post {
            val startMs = android.os.SystemClock.uptimeMillis()
            var ok = false
            var hw: Bitmap? = null
            try {
                if (gen == generation && screenW > 0 && screenH > 0) {
                    val crop = Rect(0, 0, screenW, screenH)
                    // 关闭模糊时必须完全跳过模糊：此前 else 3 + 无条件 3 组 boxBlur
                    // 会把整张纹理糊成普通毛玻璃，SDF 折射位移与色散全部被抹平
                    val strength = if (look.blur) look.blurPx else 0
                    val outW = (screenW * look.sampleScale / 100f).toInt()
                        .coerceIn(120, screenW).coerceAtMost(screenW)
                    val outH = (screenH.toFloat() * outW.toFloat() / screenW.toFloat()).toInt()
                        .coerceIn(120, screenH).coerceAtMost(screenH)
                    // 仅实时采样需要抑制玻璃自绘：展开首帧玻璃尚未绘制无需抑制，
                    // 避免默认模式下引入额外等待。等两帧 VSync 让隐藏生效后再抓。
                    val realtime = look.sampleFps > 0
                    if (realtime) {
                        suppressDraw = true
                        notifyGeometryChanged()
                        Thread.sleep(32)
                    }
                    try {
                        hw = grabScreen(crop, outW, outH)
                    } finally {
                        if (realtime) {
                            suppressDraw = false
                            notifyGeometryChanged()
                        }
                    }
                    val source = hw
                    if (source != null && !source.isRecycled && source.width > 0 && source.height > 0) {
                        val copy = runCatching {
                            source.copy(Bitmap.Config.ARGB_8888, false)
                        }.getOrNull()
                        if (copy != null && !copy.isRecycled && copy.width > 0 && copy.height > 0) {
                            val bw = copy.width; val bh = copy.height
                            val px = IntArray(bw * bh)
                            copy.getPixels(px, 0, bw, 0, 0, bw, bh)
                            runCatching { copy.recycle() }
                            val white = whiteRatio(px)
                            val luma = avgLuma(px)
                            if (white > 92) {
                                log("event=qs_glass_capture result=fail reason=white_frame white=$white% luma=$luma")
                            } else {
                                val down = (screenW / bw).coerceIn(1, 8)
                                val blurRadius = if (strength > 0) {
                                    (strength.toFloat() * 2.6f / down).toInt().coerceIn(1, 24)
                                } else 0
                                // 仅开启模糊时做盒式模糊；关闭时保留清晰采样，
                                // 让液态玻璃的边缘折射与色散真实可见
                                if (blurRadius > 0) {
                                    repeat(3) { runCatching { boxBlur(px, bw, bh, blurRadius) } }
                                }
                                val scaleX = bw.toFloat() / screenW.toFloat()
                                val scaleY = bh.toFloat() / screenH.toFloat()
                                // 采样遮罩层不透明度由独立滑块直接给出，不再固定乘 0.85
                                val glassScrim = scrimColor
                                // scrim 直接混入 px，使 Frame.pixels 与 Frame.bitmap 严格一致；
                                // 渲染器只读 pixels，不再有第二份数据源
                                val sa = Color.alpha(glassScrim)
                                if (sa > 0) {
                                    val sr = Color.red(glassScrim)
                                    val sg = Color.green(glassScrim)
                                    val sb = Color.blue(glassScrim)
                                    val ia = 255 - sa
                                    for (i in px.indices) {
                                        val p = px[i]
                                        px[i] = (0xFF shl 24) or
                                            ((((p shr 16 and 0xFF) * ia + sr * sa) / 255) shl 16) or
                                            ((((p shr 8 and 0xFF) * ia + sg * sa) / 255) shl 8) or
                                            (((p and 0xFF) * ia + sb * sa) / 255)
                                    }
                                }
                                val bmp = nextBuffer(bw, bh)
                                bmp.setPixels(px, 0, bw, 0, 0, bw, bh)
                                bufferIndex = (bufferIndex + 1) % 3
                                if (gen == generation) {
                                    publish(
                                        Frame(
                                            bmp, px, screenW, screenH, scaleX, scaleY,
                                            glassScrim, lightText, luma,
                                        ),
                                    )
                                    ok = true
                                    log(
                                        "event=qs_glass_capture result=ok path=screenshot root=$rootInfo " +
                                            "screen=${screenW}x${screenH} out=${bw}x${bh} " +
                                            "blur=$strength blurRadius=$blurRadius " +
                                            "scaleX=$scaleX scaleY=$scaleY white=$white% luma=$luma " +
                                            "fps=${look.sampleFps} buf=$bufferIndex gen=$gen " +
                                            "takenMs=${android.os.SystemClock.uptimeMillis() - startMs}",
                                    )
                                }
                            }
                        } else {
                            log("event=qs_glass_capture result=fail reason=copy_null")
                        }
                    } else {
                        log("event=qs_glass_capture result=fail reason=bitmap_null")
                    }
                }
            } catch (t: Throwable) {
                val stack = if (errorStackLogged++ < 2) {
                    " stack=${t.stackTrace?.take(5)?.joinToString(" | ")}"
                } else ""
                log("event=qs_glass_capture result=error err=$t$stack")
            } finally {
                runCatching { hw?.recycle() }
                busy = false
                onResult(ok)
            }
        }
    }

    /** 可分离 3 盒式模糊（近似高斯），只在小分辨率像素数组上执行。 */
    private fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int) {
        val tmp = IntArray(px.size)
        val size = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var sumR = 0; var sumG = 0; var sumB = 0; var sumA = 0
            for (k in -radius..radius) {
                val p = px[row + k.coerceIn(0, w - 1)]
                sumA += p ushr 24; sumR += p shr 16 and 0xFF
                sumG += p shr 8 and 0xFF; sumB += p and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = (sumA / size shl 24) or (sumR / size shl 16) or
                    (sumG / size shl 8) or (sumB / size)
                val out = px[row + (x - radius).coerceIn(0, w - 1)]
                val inn = px[row + (x + radius + 1).coerceIn(0, w - 1)]
                sumA += (inn ushr 24) - (out ushr 24)
                sumR += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
                sumG += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
                sumB += (inn and 0xFF) - (out and 0xFF)
            }
        }
        for (x in 0 until w) {
            var sumR = 0; var sumG = 0; var sumB = 0; var sumA = 0
            for (k in -radius..radius) {
                val p = tmp[k.coerceIn(0, h - 1) * w + x]
                sumA += p ushr 24; sumR += p shr 16 and 0xFF
                sumG += p shr 8 and 0xFF; sumB += p and 0xFF
            }
            for (y in 0 until h) {
                px[y * w + x] = (sumA / size shl 24) or (sumR / size shl 16) or
                    (sumG / size shl 8) or (sumB / size)
                val out = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                val inn = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                sumA += (inn ushr 24) - (out ushr 24)
                sumR += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
                sumG += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
                sumB += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }

    private fun grabScreen(crop: Rect, outW: Int, outH: Int): Bitmap? {
        val sc = Class.forName("android.view.SurfaceControl")
        val m = sc.getDeclaredMethod(
            "screenshot",
            Rect::class.java, Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
        )
        return m.invoke(null, Rect(crop), outW, outH, 0) as? Bitmap
    }

    private fun whiteRatio(px: IntArray): Int {
        var white = 0
        for (p in px) if ((p and 0xFFFFFF) >= 0xE0E0E0) white++
        return white * 100 / px.size.coerceAtLeast(1)
    }

    private fun avgLuma(px: IntArray): Int {
        var sum = 0L
        for (p in px) {
            val r = p shr 16 and 0xFF
            val g = p shr 8 and 0xFF
            val b = p and 0xFF
            sum += (r * 77 + g * 150 + b * 29) shr 8
        }
        return (sum / px.size.coerceAtLeast(1)).toInt()
    }

    fun release() {
        generation++
        worker.post { publish(null) }
    }

    /** 磁贴几何（局部坐标相对所属 ComposeView 根；屏幕坐标 = cvOrigin + x/y）。 */
    class GlassTile(
        val owner: View? = null,
        var x: Float = 0f,
        var y: Float = 0f,
        var width: Float = 0f,
        var height: Float = 0f,
        var radius: Float = 0f,
        var shadow: Boolean = true,
        var active: Boolean = false,
    )

    private val tiles = java.util.Collections.synchronizedList(ArrayList<GlassTile>())

    fun registerTile(owner: View? = null): GlassTile = GlassTile(owner).also { tiles.add(it) }
    fun unregisterTile(tile: GlassTile) { tiles.remove(tile) }
    /** 只取属于 [owner] 的磁贴：设置页预览与宿主面板各自独立，避免跨 ComposeView 坐标串扰。 */
    fun snapshotTiles(owner: View? = null): List<GlassTile> = synchronized(tiles) {
        tiles.filter {
            it.active && it.width >= 2f && it.height >= 2f && (owner == null || it.owner === owner)
        }
    }

    /**
     * [view] 在屏幕（全屏截图坐标系）中的像素原点。
     *
     * AOSP 11 `View.transformFromViewToWindowSpace()`（getLocationOnScreen 的底层实现）
     * 先对 (0,0) 应用 [view] 自身 matrix，再加 mLeft/mTop 并沿父链累乘变换，
     * 因此返回值**已包含自身 matrix 与祖先 translation/scroll**。
     * 此前额外补 view.matrix 的 v[2]/v[5] 会把 COUI 弹簧写在 ComposeView 自身 matrix 上的
     * 位移双算，表现为弹簧滚动期间玻璃与磁贴不一致、部分磁贴偏移；这里必须直接用该返回值。
     */
    fun offsetOf(view: View, out: FloatArray) {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        out[0] = loc[0].toFloat()
        out[1] = loc[1].toFloat()
    }

    /** 仅用于诊断日志：保留旧版沿 View 树累加以对照实际偏移。 */
    fun offsetOfLegacy(view: View, out: FloatArray) {
        out[0] = 0f; out[1] = 0f
        val root = view.rootView
        var v: View = view
        while (v !== root) {
            if (!v.matrix.isIdentity) v.matrix.mapPoints(out)
            out[0] += v.left; out[1] += v.top
            val p = v.parent as? View ?: break
            out[0] -= p.scrollX; out[1] -= p.scrollY
            v = p
        }
        val loc = IntArray(2)
        root.getLocationOnScreen(loc)
        out[0] += loc[0]; out[1] += loc[1]
    }
}

/**
 * 显式单锚点玻璃渲染器 —— 正向逐像素折射，完全不依赖 Canvas.drawVertices / drawBitmapMesh /
 * BitmapShader / localMatrix。
 *
 * 锚点只有一组显式公式，全部在 CPU 侧算完后一次 drawBitmap 提交：
 *   屏幕锚点：screenLeft = cvOrigin.x + tile.x，screenTop = cvOrigin.y + tile.y
 *   纹理锚点：tx = (screenLeft + hw + mapX[i]) * frame.scaleX
 *             ty = (screenTop  + hh + mapY[i]) * frame.scaleY
 *   蒙版锚点：localLeft = screenLeft - backdropOrigin.x，localTop = screenTop - backdropOrigin.y
 *             dst = RectF(localLeft, localTop, localLeft + w, localTop + h)
 *
 * 此前改走 drawBitmapMesh 试图全 GPU 化，但它的源坐标规则/目标自由与 clox 的
 * 「目标规则 → 源 = 目标 + disp(目标)」方向相反；强折射带内 disp 变化率 > 1，
 * 逆映射折叠且无稳定唯一解，表现为单侧折射缺失与滚动抽搐。这里回到正向映射，
 * 保留 0.65x 输出、同帧缓存、中心单次采样、GPU 叠加层与静态帧跳过。
 */
internal class QSLiquidGlassTileRenderer(
    private val w: Float,
    private val h: Float,
    private val radius: Float,
    private val look: QSLiquidGlassLook,
    private val lightText: Boolean,
) {
    private val hw = w * 0.5f
    private val hh = h * 0.5f
    private val outW: Int
    private val outH: Int
    /** 每个输出像素相对磁贴中心的折射后采样坐标。 */
    private val mapX: FloatArray
    private val mapY: FloatArray
    /** R/B 色散倍率。 */
    private val chroma: FloatArray
    /** 圆角轮廓 alpha（0..255），边缘 1px 抗锯齿。 */
    private val alpha: IntArray

    /** GPU 叠加层参数（高光 / 边缘光 / 圆角裁剪，全部走 HWUI 渐变与 Path）。 */
    private val specAlpha: Int
    private val rimTopAlpha: Int
    private val rimBottomAlpha: Int
    private val rimFade: Float
    private val specX: Float
    private val specY: Float
    private val specRadius: Float
    private val tintAlpha: Int
    private val tilePath = Path()
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    /** 缓存 GPU 渐变，避免每帧每磁贴重复分配 Shader。 */
    private var cachedShaderKey = -1L
    private var cachedSpecShader: Shader? = null
    private var cachedRimShader: Shader? = null

    /**
     * 每个磁贴独占一块输出位图，永不 recycle，只原地 setPixels 更新。
     * 此前按量化尺寸共享 renderer + 三缓冲轮转：drawBitmap 在 RecordingCanvas /
     * HWUI 中只记录 Bitmap 引用、延迟回放，一帧内超过 3 个磁贴就会覆写前面
     * 磁贴仍在引用的位图，直接导致错显内容、错位与滑动闪烁。
     */
    private var outBmp: Bitmap? = null
    private val outPx: IntArray
    private val dst = RectF()

    private var shadow: Bitmap? = null
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val shadowRect = RectF()

    /** 诊断用：最近一次 render 的首像素纹理锚点。 */
    var diagTex = ""
    var diagScreen = ""
    var diagLocal = ""

    /** 同帧同位置复用上次渲染结果，静态展开态零逐像素开销。 */
    private var lastFrameAt = -1L
    private var lastScreenX = Float.NaN
    private var lastScreenY = Float.NaN
    private var lastBuf: Bitmap? = null

    init {
        // 0.45x、上限 88 生成折射位图并由 GPU drawBitmap 双线性放大：
        // 折射是连续的柔和光学畸变，低分辨率放大后肉眼几乎无差，
        // 但主线程逐像素采样量降到原先 (0.65x/128) 的约 40%。
        outW = (w * 0.45f).toInt().coerceIn(12, 88)
        outH = (h * 0.45f).toInt().coerceIn(12, 88)
        val n = outW * outH
        mapX = FloatArray(n); mapY = FloatArray(n)
        chroma = FloatArray(n)
        alpha = IntArray(n)
        outPx = IntArray(n)

        val ref = min(w, h) * 0.5f
        val rimPx = (look.rim / 100f * ref).coerceAtLeast(1f)
        val turn = min(max(radius, rimPx), min(hw, hh))
        val refract = look.refract / 100f
        val mag = look.mag / 100f
        val chromaAmt = look.chroma / 100f
        // clox specStrength / dRimLight 系数
        val spec = (look.spec / 100f) * if (lightText) 0.7f else 1f
        val rimLight = look.rimLight / 100f
        rimFade = max(1.5f, ref * 0.08f)
        specX = min(w * 0.22f, ref * 1.6f)
        specY = ref * 0.44f
        specRadius = ref * 1.8f
        specAlpha = (spec * 255f).toInt().coerceIn(0, 255)
        rimTopAlpha = (rimLight * 255f).toInt().coerceIn(0, 255)
        rimBottomAlpha = (rimLight / 1.8f * 255f).toInt().coerceIn(0, 255)
        tintAlpha = (look.tint / 100f * 255f).toInt().coerceIn(0, 255)
        val stepX = w / outW
        val stepY = h / outH

        for (oy in 0 until outH) {
            val ly = (oy + 0.5f) * stepY - hh
            for (ox in 0 until outW) {
                val i = oy * outW + ox
                val lx = (ox + 0.5f) * stepX - hw
                val qx = abs(lx) - (hw - radius)
                val qy = abs(ly) - (hh - radius)
                val d = if (qx > 0f && qy > 0f) sqrt(qx * qx + qy * qy) - radius else max(qx, qy) - radius
                alpha[i] = ((0.5f - d) * 255f).toInt().coerceIn(0, 255)
                if (alpha[i] == 0) continue

                val ax = if (lx < 0f) -1f else 1f
                val ay = if (ly < 0f) -1f else 1f
                val tx = abs(lx) - (hw - turn)
                val ty = abs(ly) - (hh - turn)
                val nxp: Float
                val nyp: Float
                if (tx > 0f && ty > 0f) {
                    val len = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-3f)
                    nxp = ax * tx / len; nyp = ay * ty / len
                } else if (tx > ty) {
                    nxp = ax; nyp = 0f
                } else {
                    nxp = 0f; nyp = ay
                }
                val slope = (1f - (-d / rimPx).coerceIn(0f, 1f)).pow(2.2f)
                val shift = refract * slope * ref * 0.9f
                val t = (-d / ref).coerceIn(0f, 1f)
                mapX[i] = lx - lx * mag * t + nxp * shift
                mapY[i] = ly - ly * mag * t + nyp * shift
                chroma[i] = 1f + chromaAmt * 0.18f * slope
            }
        }
        appendG2RoundedRect(tilePath, w, h, radius)
    }

    /**
     * 渲染本磁贴的折射位图。[screenLeft]/[screenTop] 是磁贴在屏幕中的绝对左上角。
     */
    fun render(frame: QSLiquidGlassBackdrop.Frame, screenLeft: Float, screenTop: Float): Bitmap {
        // 屏幕坐标量化到 3px 网格：滚动/动画每帧位移 1~2px 时直接复用上次折射位图，
        // 目标绘制矩形仍使用精确 localLeft/localTop，采样偏差 ≤3px（0.45x 纹理下 <1.4 纹素）。
        val qx = (screenLeft / 3f).toInt().toFloat() * 3f
        val qy = (screenTop / 3f).toInt().toFloat() * 3f
        if (lastFrameAt == frame.capturedAt && lastScreenX == qx && lastScreenY == qy) {
            lastBuf?.let { return it }
        }
        val bmp = outBmp ?: Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            .also { outBmp = it }

        val src = frame.pixels
        val bw = frame.bitmap.width
        val bh = frame.bitmap.height
        val maxX = (bw - 1).toFloat()
        val maxY = (bh - 1).toFloat()
        val sx = frame.scaleX
        val sy = frame.scaleY
        // 唯一屏幕锚点：量化后的磁贴屏幕中心
        val centerScreenX = qx + hw
        val centerScreenY = qy + hh

        for (oy in 0 until outH) {
            val row = oy * outW
            for (ox in 0 until outW) {
                val i = row + ox
                val a = alpha[i]
                if (a == 0) { outPx[i] = 0; continue }
                val mx = mapX[i]; val my = mapY[i]
                val f = chroma[i]
                // 显式纹理锚点：屏幕绝对坐标 × scale，不经过任何 Canvas/Shader 矩阵
                val txG = (centerScreenX + mx) * sx
                val tyG = (centerScreenY + my) * sy

                val rgb = if (f > 1.002f) {
                    // 仅折射边缘做 R/B 色散三次采样；中心区域 f≈1 无需拆分通道
                    val txR = (centerScreenX + mx * f) * sx
                    val tyR = (centerScreenY + my * f) * sy
                    val invF = 2f - f
                    val txB = (centerScreenX + mx * invF) * sx
                    val tyB = (centerScreenY + my * invF) * sy
                    val r = sampleChannel(src, bw, bh, maxX, maxY, txR, tyR, 16)
                    val g = sampleChannel(src, bw, bh, maxX, maxY, txG, tyG, 8)
                    val b = sampleChannel(src, bw, bh, maxX, maxY, txB, tyB, 0)
                    (r shl 16) or (g shl 8) or b
                } else {
                    sampleRgb(src, bw, bh, maxX, maxY, txG, tyG)
                }
                outPx[i] = (a shl 24) or rgb
            }
        }
        bmp.setPixels(outPx, 0, outW, 0, 0, outW, outH)
        lastFrameAt = frame.capturedAt
        lastScreenX = qx
        lastScreenY = qy
        lastBuf = bmp
        diagScreen = "(${screenLeft.toInt()},${screenTop.toInt()})"
        diagTex = "(${((centerScreenX + mapX[0]) * sx).toInt()}," +
            "${((centerScreenY + mapY[0]) * sy).toInt()})"
        diagLocal = "(${localLeftOf(screenLeft)},${localTopOf(screenTop)})"
        return bmp
    }

    private var diagOriginX = 0f
    private var diagOriginY = 0f
    fun setBackdropOrigin(x: Float, y: Float) { diagOriginX = x; diagOriginY = y }
    private fun localLeftOf(screenLeft: Float) = (screenLeft - diagOriginX).toInt()
    private fun localTopOf(screenTop: Float) = (screenTop - diagOriginY).toInt()

    /** 绘制目标矩形（蒙版局部坐标）。 */
    fun dstRect(localLeft: Float, localTop: Float): RectF {
        dst.set(localLeft, localTop, localLeft + w, localTop + h)
        return dst
    }

    /**
     * GPU 叠加层：tint、左上角径向高光、沿 G2 圆角轮廓的线性渐变边缘光。
     * 全部使用 HWUI 原生渐变与 Path，坐标系为蒙版局部坐标，零 localMatrix 歧义。
     */
    fun drawOverlays(
        c: Canvas,
        localLeft: Float, localTop: Float,
        scrimColor: Int,
        lightText: Boolean,
    ) {
        val specV = if (lightText) 0 else 255
        val key = scrimColor.toLong()
        if (cachedShaderKey != key) {
            cachedShaderKey = key
            cachedSpecShader = if (specAlpha > 0) RadialGradient(
                specX, specY, specRadius,
                Color.argb(specAlpha, specV, specV, specV),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            ) else null
            cachedRimShader = if (rimTopAlpha > 0 || rimBottomAlpha > 0) LinearGradient(
                0f, 0f, 0f, h,
                Color.argb(rimTopAlpha, 255, 255, 255),
                Color.argb(rimBottomAlpha, 255, 255, 255),
                Shader.TileMode.CLAMP,
            ) else null
        }
        val save = c.save()
        try {
            c.translate(localLeft, localTop)
            c.clipPath(tilePath)
            if (tintAlpha > 0) {
                overlayPaint.shader = null
                overlayPaint.color = Color.argb(
                    tintAlpha,
                    Color.red(scrimColor), Color.green(scrimColor), Color.blue(scrimColor),
                )
                c.drawRect(0f, 0f, w, h, overlayPaint)
            }
            cachedSpecShader?.let {
                overlayPaint.shader = it
                c.drawRect(0f, 0f, w, h, overlayPaint)
            }
            cachedRimShader?.let {
                rimPaint.shader = it
                rimPaint.strokeWidth = rimFade * 1.6f
                c.drawPath(tilePath, rimPaint)
            }
        } finally {
            c.restoreToCount(save)
        }
    }

    /** 软阴影：ALPHA_8 1/3 降采样 + BlurMaskFilter，调用前已平移到磁贴左上角。 */
    fun drawShadow(c: Canvas, density: Float, alpha: Float) {
        val strength = look.shadow / 100f
        if (strength <= 0f || density <= 0f) return
        val pad = 12f * density
        val bmp = shadow ?: run {
            val k = 1f / 3f
            Bitmap.createBitmap(
                ((w + 2f * pad) * k).toInt().coerceAtLeast(1),
                ((h + 2f * pad) * k).toInt().coerceAtLeast(1),
                Bitmap.Config.ALPHA_8,
            ).also { b ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    maskFilter = BlurMaskFilter((5f * density * k).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
                }
                Canvas(b).drawRoundRect(
                    pad * k, pad * k, (pad + w) * k, (pad + h) * k,
                    radius * k, radius * k, p,
                )
                shadow = b
            }
        }
        shadowPaint.alpha = (strength * alpha * 255f).toInt().coerceIn(0, 255)
        val dy = 3.6f * density
        shadowRect.set(-pad, -pad + dy, w + pad, h + pad + dy)
        c.drawBitmap(bmp, null, shadowRect, shadowPaint)
    }

    companion object {
        /**
         * 按精确几何/参数构造独立渲染器，绝不跨磁贴共享。
         * 此前用量化 key 的 LruCache 复用 renderer，多个磁贴共享同一输出位图数组，
         * 在 RecordingCanvas 延迟回放下会互相覆写，造成错显内容与闪烁。
         */
        fun create(
            w: Float, h: Float, radius: Float, look: QSLiquidGlassLook, lightText: Boolean,
        ): QSLiquidGlassTileRenderer =
            QSLiquidGlassTileRenderer(w, h, radius, look, lightText)

        fun geometryKey(
            w: Float, h: Float, radius: Float, look: QSLiquidGlassLook, lightText: Boolean,
        ): String = "$w:$h:$radius:${look.refract}:${look.rim}:${look.mag}:" +
            "${look.chroma}:${look.rimLight}:${look.spec}:${look.tint}:${look.shadow}:$lightText"

        /** 双线性采样单通道（色散边缘用），快速 clamp。 */
        private fun sampleChannel(
            px: IntArray, bw: Int, bh: Int, maxX: Float, maxY: Float,
            x: Float, y: Float, shift: Int,
        ): Int {
            val fx = if (x < 0f) 0f else if (x > maxX) maxX else x
            val fy = if (y < 0f) 0f else if (y > maxY) maxY else y
            val x0 = fx.toInt(); val y0 = fy.toInt()
            val x1 = if (x0 + 1 < bw) x0 + 1 else x0
            val y1 = if (y0 + 1 < bh) y0 + 1 else y0
            val ax = fx - x0; val ay = fy - y0
            val r0 = y0 * bw; val r1 = y1 * bw
            val p00 = px[r0 + x0]; val p10 = px[r0 + x1]
            val p01 = px[r1 + x0]; val p11 = px[r1 + x1]
            val c00 = (p00 shr shift) and 0xFF
            val c10 = (p10 shr shift) and 0xFF
            val c01 = (p01 shr shift) and 0xFF
            val c11 = (p11 shr shift) and 0xFF
            val top = c00 + (c10 - c00) * ax
            val bot = c01 + (c11 - c01) * ax
            val v = (top + (bot - top) * ay).toInt()
            return if (v < 0) 0 else if (v > 255) 255 else v
        }

        /** 一次双线性采样打包 RGB（中心区域无色散，省去 2/3 采样次数）。 */
        private fun sampleRgb(
            px: IntArray, bw: Int, bh: Int, maxX: Float, maxY: Float, x: Float, y: Float,
        ): Int {
            val fx = if (x < 0f) 0f else if (x > maxX) maxX else x
            val fy = if (y < 0f) 0f else if (y > maxY) maxY else y
            val x0 = fx.toInt(); val y0 = fy.toInt()
            val x1 = if (x0 + 1 < bw) x0 + 1 else x0
            val y1 = if (y0 + 1 < bh) y0 + 1 else y0
            val ax = fx - x0; val ay = fy - y0
            val r0 = y0 * bw; val r1 = y1 * bw
            val p00 = px[r0 + x0]; val p10 = px[r0 + x1]
            val p01 = px[r1 + x0]; val p11 = px[r1 + x1]
            val w00 = (1f - ax) * (1f - ay)
            val w10 = ax * (1f - ay)
            val w01 = (1f - ax) * ay
            val w11 = ax * ay
            val r = ((p00 shr 16 and 0xFF) * w00 + (p10 shr 16 and 0xFF) * w10 +
                (p01 shr 16 and 0xFF) * w01 + (p11 shr 16 and 0xFF) * w11).toInt()
            val g = ((p00 shr 8 and 0xFF) * w00 + (p10 shr 8 and 0xFF) * w10 +
                (p01 shr 8 and 0xFF) * w01 + (p11 shr 8 and 0xFF) * w11).toInt()
            val b = ((p00 and 0xFF) * w00 + (p10 and 0xFF) * w10 +
                (p01 and 0xFF) * w01 + (p11 and 0xFF) * w11).toInt()
            return (r shl 16) or (g shl 8) or b
        }
    }
}

/**
 * 全屏液态玻璃蒙版 View。
 *
 * 逐磁贴按显式单锚点正向折射生成位图后一次 drawBitmap，
 * 圆角 G2 轮廓与高光/边缘光走 HWUI，无 drawVertices、无 drawBitmapMesh、无 localMatrix。
 */
class QsGlassBackdropView(
    context: Context,
    private val composeView: () -> View?,
    private val bgColor: () -> Int,
    private val look: () -> QSLiquidGlassLook,
    private val log: (String) -> Unit = {},
) : View(context) {
    /**
     * Compose 的 onGloballyPositioned 在 layout 阶段更新磁贴坐标，此时用同步 invalidate()
     * 让本帧 View 树遍历直接重绘蒙版；postInvalidateOnAnimation() 会排到下一帧，
     * 快速滚动时造成玻璃比磁贴滞后一帧（抽搐、内容错配）。worker 线程回调仍走 post。
     */
    private val listener = {
        if (Looper.myLooper() == Looper.getMainLooper()) invalidate()
        else postInvalidateOnAnimation()
    }
    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val backdropOrigin = FloatArray(2)
    private val cvOrigin = FloatArray(2)
    private val legacyBackdrop = FloatArray(2)
    private val legacyCv = FloatArray(2)

    private var diagFrameAt = -1L
    private var diagCount = 0
    private var diagLastMs = 0L
    /** 每磁贴独占渲染器；绝不共享输出位图。 */
    private val renderers = java.util.IdentityHashMap<QSLiquidGlassBackdrop.GlassTile, QSLiquidGlassTileRenderer>()

    init {
        QSLiquidGlassBackdrop.addFrameListener(listener)
        setWillNotDraw(false)
    }

    fun dispose() {
        QSLiquidGlassBackdrop.removeFrameListener(listener)
    }

    override fun onDetachedFromWindow() {
        dispose()
        super.onDetachedFromWindow()
    }

    /** 自绘异常绝不外抛到 SystemUI 主线程，避免整进程崩溃；只记录诊断日志。 */
    override fun onDraw(c: Canvas) {
        runCatching { onDrawInternal(c) }.onFailure {
            log("event=qs_glass_draw result=error err=$it")
        }
    }

    private fun onDrawInternal(c: Canvas) {
        val save = c.save()
        try {
            c.clipRect(0f, 0f, width.toFloat(), height.toFloat())
            val color = bgColor()
            if (color != Color.TRANSPARENT) c.drawColor(color)
            val suppressed = QSLiquidGlassBackdrop.suppressDraw
            if (suppressed) return
            val frame = QSLiquidGlassBackdrop.frame
            if (frame == null || frame.bitmap.isRecycled ||
                frame.scaleX <= 0f || frame.scaleY <= 0f ||
                frame.scaleX.isNaN() || frame.scaleY.isNaN()
            ) return
            val cv = composeView() ?: return
            val tiles = QSLiquidGlassBackdrop.snapshotTiles()
            if (tiles.isEmpty()) return
            QSLiquidGlassBackdrop.offsetOf(this, backdropOrigin)
            QSLiquidGlassBackdrop.offsetOf(cv, cvOrigin)
            val relX = cvOrigin[0] - backdropOrigin[0]
            val relY = cvOrigin[1] - backdropOrigin[1]
            val cfg = look()
            val lightText = frame.lightText
            val density = resources.displayMetrics.density

            val first = tiles[0]
            val firstCx = relX + first.x + first.width * 0.5f
            val firstCy = relY + first.y + first.height * 0.5f
            val emitDiag = emitDiagnostic(c, frame, tiles.size, relX, relY, firstCx, firstCy, cfg)

            for (t in tiles) {
                // 三个显式锚点，无任何矩阵参与
                val screenLeft = cvOrigin[0] + t.x
                val screenTop = cvOrigin[1] + t.y
                val localLeft = screenLeft - backdropOrigin[0]
                val localTop = screenTop - backdropOrigin[1]
                // 屏幕外磁贴直接跳过，不浪费逐像素采样（留出阴影边距）
                val pad = 24f
                if (localLeft + t.width < -pad || localTop + t.height < -pad ||
                    localLeft > width + pad || localTop > height + pad
                ) continue
                val renderer = renderers[t] ?: QSLiquidGlassTileRenderer.create(
                    t.width, t.height, t.radius, cfg, lightText,
                ).also { renderers[t] = it }
                renderer.setBackdropOrigin(backdropOrigin[0], backdropOrigin[1])
                if (t.shadow) {
                    val sv = c.save()
                    try {
                        c.translate(localLeft, localTop)
                        renderer.drawShadow(c, density, 1f)
                    } finally {
                        c.restoreToCount(sv)
                    }
                }
                val bmp = renderer.render(frame, screenLeft, screenTop)
                c.drawBitmap(bmp, null, renderer.dstRect(localLeft, localTop), drawPaint)
                renderer.drawOverlays(c, localLeft, localTop, frame.scrimColor, lightText)
                if (emitDiag && t === first) {
                    log(
                        "event=qs_glass_diag_mesh screen=${renderer.diagScreen} " +
                            "local=${renderer.diagLocal} " +
                            "tex=${renderer.diagTex} anchor=EXPLICIT " +
                            "wh=${t.width.toInt()}x${t.height.toInt()} r=${t.radius.toInt()}",
                    )
                }
            }
        } finally {
            c.restoreToCount(save)
        }
    }

    private fun emitDiagnostic(
        c: Canvas,
        frame: QSLiquidGlassBackdrop.Frame,
        tileCount: Int,
        relX: Float, relY: Float,
        firstCx: Float, firstCy: Float,
        cfg: QSLiquidGlassLook,
    ): Boolean {
        if (frame.capturedAt != diagFrameAt) {
            diagFrameAt = frame.capturedAt
            diagCount = 0
            diagLastMs = 0L
        }
        val now = android.os.SystemClock.uptimeMillis()
        val emit = diagCount < 3 || now - diagLastMs >= 1000L
        if (!emit) return false
        diagCount++
        diagLastMs = now
        QSLiquidGlassBackdrop.offsetOfLegacy(this, legacyBackdrop)
        QSLiquidGlassBackdrop.offsetOfLegacy(composeView() ?: this, legacyCv)
        val cm = runCatching {
            val v = FloatArray(9)
            c.matrix.getValues(v)
            "s=(${v[0]},${v[4]}) t=(${v[2]},${v[5]})"
        }.getOrDefault("unavailable")
        val clipInfo = runCatching {
            val r = Rect()
            c.getClipBounds(r)
            "(${r.left},${r.top},${r.right},${r.bottom})"
        }.getOrDefault("unknown")
        val bmp = frame.bitmap
        val bw = bmp.width; val bh = bmp.height
        val corners = runCatching {
            "tl=${Integer.toHexString(bmp.getPixel(0, 0))} " +
                "tr=${Integer.toHexString(bmp.getPixel(bw - 1, 0))} " +
                "bl=${Integer.toHexString(bmp.getPixel(0, bh - 1))} " +
                "br=${Integer.toHexString(bmp.getPixel(bw - 1, bh - 1))} " +
                "c=${Integer.toHexString(bmp.getPixel(bw / 2, bh / 2))}"
        }.getOrDefault("unavailable")
        val sx = (firstCx + backdropOrigin[0]) * frame.scaleX
        val sy = (firstCy + backdropOrigin[1]) * frame.scaleY
        log(
            "event=qs_glass_diag_draw seq=$diagCount age=${System.currentTimeMillis() - frame.capturedAt}ms " +
                "frame=${bw}x${bh} screen=${frame.screenWidth}x${frame.screenHeight} " +
                "scale=(${frame.scaleX},${frame.scaleY}) tiles=$tileCount " +
                "origin=(${backdropOrigin[0].toInt()},${backdropOrigin[1].toInt()}) " +
                "originLegacy=(${legacyBackdrop[0].toInt()},${legacyBackdrop[1].toInt()}) " +
                "cv=(${cvOrigin[0].toInt()},${cvOrigin[1].toInt()}) " +
                "cvLegacy=(${legacyCv[0].toInt()},${legacyCv[1].toInt()}) " +
                "rel=(${relX.toInt()},${relY.toInt()}) canvas=$cm " +
                "view=${width}x${height} elev=${elevation} clip=$clipInfo " +
                "centerSample=(${sx.toInt()},${sy.toInt()}) " +
                "sampleScale=${cfg.sampleScale} sampleFps=${cfg.sampleFps} luma=${frame.avgLuma} " +
                "pixels=$corners",
        )
        return true
    }
}

/**
 * Compose 内兄弟层液态玻璃绘制（替代独立全屏蒙版 View）。
 *
 * 全部玻璃磁贴与磁贴内容处于同一个 ComposeView / 同一帧 Draw 阶段，共享一份 [QSLiquidGlassBackdrop.Frame]
 * 与同一个硬件 Canvas（等价于 clox GlassPanel.Group 的容器级统一绘制）：
 * 编辑态缩放、逐层 reveal、按压形变与滚动位移自动与磁贴同步，不再有跨 View 锚点误差与标脏滞后。
 *
 * 锚点仍保持显式单锚点：
 *   绘制坐标 = tile.x/y - 本绘制层在 Compose root 内的原点
 *   采样坐标 = ComposeView.getLocationOnScreen() + tile.x/y（固定屏幕坐标系，不受容器滚动影响）
 */
object QSLiquidGlassComposeLayer {
    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val cvOrigin = FloatArray(2)

    /** 每磁贴独占渲染器与输出位图；几何/参数变化时才重建，绝不跨磁贴共享。 */
    private class Entry(
        var key: String,
        var renderer: QSLiquidGlassTileRenderer,
    )
    private val renderers = java.util.IdentityHashMap<QSLiquidGlassBackdrop.GlassTile, Entry>()
    private var diagFrameAt = -1L
    private var diagCount = 0
    private var diagLastMs = 0L

    /** 参数变化时清空独占渲染器，使其按新 look 重建。 */
    fun invalidate() { synchronized(renderers) { renderers.clear() } }

    fun draw(
        c: Canvas,
        composeView: View,
        layerOriginX: Float,
        layerOriginY: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        look: QSLiquidGlassLook,
        density: Float,
        liquidEnabled: Boolean,
    ) {
        if (!liquidEnabled || QSLiquidGlassBackdrop.suppressDraw) return
        val frame = QSLiquidGlassBackdrop.frame
        if (frame == null || frame.bitmap.isRecycled ||
            frame.scaleX <= 0f || frame.scaleY <= 0f ||
            frame.scaleX.isNaN() || frame.scaleY.isNaN()
        ) return
        val tiles = QSLiquidGlassBackdrop.snapshotTiles(composeView)
        if (tiles.isEmpty()) return
        QSLiquidGlassBackdrop.offsetOf(composeView, cvOrigin)

        // 不按签名跳过 Draw：Draw 被调用即表示系统要重录/重放 RenderNode 内容，
        // 跳过会画出空层，表现为滑动时整层玻璃闪烁消失。CPU 开销由每个独占
        // renderer 的「同帧同坐标缓存」承担，绘制本身只是一次 GPU drawBitmap。
        val lightText = frame.lightText
        val first = tiles[0]
        val emitDiag = run {
            if (frame.capturedAt != diagFrameAt) {
                diagFrameAt = frame.capturedAt
                diagCount = 0
                diagLastMs = 0L
            }
            val now = android.os.SystemClock.uptimeMillis()
            val ok = diagCount < 3 || now - diagLastMs >= 1000L
            if (ok) { diagCount++; diagLastMs = now }
            ok
        }

        for (t in tiles) {
            // 三个显式锚点，无任何隐式矩阵
            val screenLeft = cvOrigin[0] + t.x
            val screenTop = cvOrigin[1] + t.y
            val localLeft = t.x - layerOriginX
            val localTop = t.y - layerOriginY
            val pad = 24f
            if (localLeft + t.width < -pad || localTop + t.height < -pad ||
                localLeft > canvasWidth + pad || localTop > canvasHeight + pad
            ) continue
            val key = QSLiquidGlassTileRenderer.geometryKey(
                t.width, t.height, t.radius, look, lightText,
            )
            val renderer = synchronized(renderers) {
                val e = renderers[t]
                if (e != null && e.key == key) e.renderer
                else QSLiquidGlassTileRenderer.create(
                    t.width, t.height, t.radius, look, lightText,
                ).also { r ->
                    if (e != null) e.renderer = r else renderers[t] = Entry(key, r)
                }
            }
            if (t.shadow) {
                val sv = c.save()
                try {
                    c.translate(localLeft, localTop)
                    renderer.drawShadow(c, density, 1f)
                } finally {
                    c.restoreToCount(sv)
                }
            }
            val bmp = renderer.render(frame, screenLeft, screenTop)
            c.drawBitmap(bmp, null, renderer.dstRect(localLeft, localTop), drawPaint)
            renderer.drawOverlays(c, localLeft, localTop, frame.scrimColor, lightText)
            if (emitDiag && t === first) {
                QSLiquidGlassBackdrop.diagLog(
                    "event=qs_glass_diag_compose screen=(${screenLeft.toInt()},${screenTop.toInt()}) " +
                        "local=(${localLeft.toInt()},${localTop.toInt()}) " +
                        "cv=(${cvOrigin[0].toInt()},${cvOrigin[1].toInt()}) " +
                        "layer=(${layerOriginX.toInt()},${layerOriginY.toInt()}) " +
                        "tex=${renderer.diagTex} anchor=EXPLICIT " +
                        "tiles=${tiles.size} wh=${t.width.toInt()}x${t.height.toInt()} r=${t.radius.toInt()}",
                )
            }
        }
    }
}

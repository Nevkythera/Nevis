package com.Nevkythera.OnyxUIEnhance.Nevis

import android.content.Context
import android.graphics.Bitmap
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
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.GlassLayerBridgeHooks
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
    /** 采样率（相对屏幕宽度的百分比，20~100）：50% ≈ 360px@720p。 */
    val sampleScale: Int = 50,
    /**
     * 实时采样帧率档位（0=静态 / 15 / 30 / 60 fps）：0 表示只在下拉首帧抓一次，
     * 非 0 时展开态持续刷新。默认 0 避免展开态自反馈，设置内仍可手动开启实时采样。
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

        /** 采样帧率四档：0=静态 / 15 / 30 / 60 fps。 */
        val SAMPLE_FPS_STEPS = intArrayOf(0, 15, 30, 60)

        /** 读取旧配置时把无级值就近归一到档位，保证 UI 与 Hook 看到同一档位。 */
        fun normalizeSampleFps(value: Int): Int =
            SAMPLE_FPS_STEPS.indices.minByOrNull { abs(SAMPLE_FPS_STEPS[it] - value) }
                ?.let { SAMPLE_FPS_STEPS[it] } ?: 0
    }

    /**
     * 高光 / 边缘光 / tint 叠加层实际依赖的参数签名。
     * 折射、模糊、采样率等参数不影响 drawOverlays()，改这些设置不应让高光缓存失效。
     */
    fun overlayKey(): Long =
        (tint.toLong() shl 16) or (spec.toLong() shl 8) or rimLight.toLong()
}

/** 低开销分段计数：仅用于诊断与 Perfetto 关联，不参与任何渲染决策。 */
object QSGlassCounters {
    val cpuMapInit = java.util.concurrent.atomic.AtomicLong()
    val cpuRender = java.util.concurrent.atomic.AtomicLong()
    val overlayCreate = java.util.concurrent.atomic.AtomicLong()
    val gpuTimeout = java.util.concurrent.atomic.AtomicLong()
    val cpuFallback = java.util.concurrent.atomic.AtomicLong()
    val captureOk = java.util.concurrent.atomic.AtomicLong()
    val captureFail = java.util.concurrent.atomic.AtomicLong()

    fun format(): String = "mapInit=${cpuMapInit.get()} cpuRender=${cpuRender.get()} " +
        "overlayCreate=${overlayCreate.get()} gpuTimeout=${gpuTimeout.get()} " +
        "cpuFallback=${cpuFallback.get()} capOk=${captureOk.get()} capFail=${captureFail.get()}"

    /** 仅当系统 Trace 已开启时才包 section，关闭时零 JNI 开销。 */
    inline fun <T> trace(section: String, block: () -> T): T {
        if (!android.os.Trace.isEnabled()) return block()
        android.os.Trace.beginSection(section)
        try {
            return block()
        } finally {
            android.os.Trace.endSection()
        }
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
    /** 每块缓冲独占一份像素数组：getPixels 直接写目标数组，消除每帧 200KB 临时分配与二次拷贝。 */
    private val bufferPixels = arrayOfNulls<IntArray>(3)
    private var bufferIndex = 0

    @Synchronized
    private fun nextBuffer(w: Int, h: Int): Pair<Bitmap, IntArray> {
        val idx = bufferIndex
        val need = w * h
        var px = bufferPixels[idx]
        if (px == null || px.size < need) {
            px = IntArray(need)
            bufferPixels[idx] = px
        }
        val cur = buffers[idx]
        val bmp = if (cur != null && !cur.isRecycled && cur.width == w && cur.height == h) {
            cur
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { buffers[idx] = it }
        }
        return bmp to px
    }

    private fun publish(f: Frame?) {
        currentFrame = f
        listeners.forEach { runCatching { it() } }
    }

    /**
     * 磁贴几何/圆角变化时只标脏 Draw tick，不触发 Compose 重组。
     * 滚动时 22 个磁贴的 onGloballyPositioned 在同一帧连续触发，合并为一次通知，
     * 避免每帧 22 次 listener 遍历与 State 写入风暴；不改变同步语义，不引入滞后帧。
     */
    private var lastNotifyMs = 0L
    fun notifyGeometryChanged() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastNotifyMs < 2L) return
        lastNotifyMs = now
        notifyRevealFrame()
    }

    /**
     * 逐层 reveal 动画每帧调用：无节流，确保玻璃 Draw 与磁贴 graphicsLayer
     * 在动画的同一帧失效，不依赖抓帧 worker 回调或 Compose Draw 阶段的 State 订阅时序。
     */
    fun notifyRevealFrame() {
        listeners.forEach { runCatching { it() } }
    }

    fun intervalForFps(fps: Int): Long =
        if (fps <= 0) 90L else (1000L / fps).coerceIn(16L, 1000L)

    /** 在抓帧 worker 上延时执行任务（供实时采样循环自调度，不占用主线程）。 */
    fun postWorker(delayMs: Long, task: () -> Unit) {
        worker.postDelayed(task, delayMs.coerceAtLeast(0L))
    }

    /**
     * 单抓帧调度器的原子接纳标记：主线程 Hook 与实时 worker 都由 [tryBeginCapture] 竞争，
     * 避免旧实现 volatile「检查再设置」导致的双抓与背景缓冲竞争。
     */
    private val captureBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    val busy: Boolean get() = captureBusy.get()

    fun tryBeginCapture(): Boolean = captureBusy.compareAndSet(false, true)
    fun endCapture() { captureBusy.set(false) }

    /** 最近一帧抓帧实际耗时（ms），供实时采样周期自适应节流，防止 worker 积压。 */
    @Volatile
    var lastTakenMs: Long = 0L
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

    /** 异常 / 状态变化诊断（WARN，恒输出）：由 Hook 侧设置为 HookLog。 */
    @Volatile
    var diagLog: (String) -> Unit = {}

    /**
     * 正常诊断出口：**lambda 延迟构造**，由 Hook 侧按详细日志开关与进程级单调时间限流。
     * 关闭诊断或限流未通过时，调用方的日志字符串根本不会被拼接。
     */
    @Volatile
    var diagInfo: (() -> String) -> Unit = {}

    private var errorStackLogged = 0

    /**
     * 单调递增帧编号：作为 GL 纹理/模糊缓存与签名版本的唯一键。
     * capturedAt 是系统时钟毫秒，可能同毫秒重复或回拨，不能充当版本标识。
     */
    private val frameSeq = java.util.concurrent.atomic.AtomicLong(0)

    class Frame(
        val bitmap: Bitmap,
        /** 原始未模糊、未预烧 scrim 的纹理像素（与 bitmap 内容一致）；GPU 路径直接上传它。 */
        val pixels: IntArray,
        /** 抓帧时的屏幕宽（px），纹理坐标基准。 */
        val screenWidth: Int,
        /** 抓帧时的屏幕高（px），纹理坐标基准。 */
        val screenHeight: Int,
        /** 纹理相对屏幕的 X 缩放比 = bitmap.width / screenWidth。 */
        val scaleX: Float,
        /** 纹理相对屏幕的 Y 缩放比 = bitmap.height / screenHeight。 */
        val scaleY: Float,
        /** 同源莫奈 scrim：由 GPU shader 在采样时混合；CPU 回退在 [effectivePixels] 中预烧。 */
        val scrimColor: Int,
        /** 浅色主题：高光与边缘光改暗色，避免把采样纹理洗白。 */
        val lightText: Boolean,
        /** 抓到的原始帧平均亮度（0..255），用于区分干净帧与 scrim 压黑帧。 */
        val avgLuma: Int = -1,
        /** CPU 回退时等效的模糊半径（纹理像素），0 表示关闭模糊。 */
        val blurRadius: Int = 0,
        val capturedAt: Long = System.currentTimeMillis(),
        val frameId: Long = frameSeq.incrementAndGet(),
    ) {
        @Volatile private var processed: IntArray? = null

        /**
         * 仅 CPU 回退调用：按帧懒计算一次 3 组盒式模糊 + scrim 预烧，结果缓存复用。
         * GPU 路径完全不触发这段代码，抓帧 worker 也彻底免除全图模糊/混色开销。
         */
        @Synchronized
        fun effectivePixels(): IntArray {
            processed?.let { return it }
            val w = bitmap.width
            val h = bitmap.height
            val out = pixels.copyOf()
            if (blurRadius > 0) {
                repeat(3) { boxBlur(out, w, h, blurRadius) }
            }
            val sa = Color.alpha(scrimColor)
            if (sa > 0) {
                val sr = Color.red(scrimColor)
                val sg = Color.green(scrimColor)
                val sb = Color.blue(scrimColor)
                val ia = 255 - sa
                for (i in out.indices) {
                    val p = out[i]
                    out[i] = (0xFF shl 24) or
                        ((((p shr 16 and 0xFF) * ia + sr * sa) / 255) shl 16) or
                        ((((p shr 8 and 0xFF) * ia + sg * sa) / 255) shl 8) or
                        (((p and 0xFF) * ia + sb * sa) / 255)
                }
            }
            processed = out
            return out
        }

        /** 可分离 3 盒式模糊（近似高斯），与 GPU 两趟 9-tap 高斯观感对齐。 */
        private fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int) {
            val n = px.size
            val tmp = blurTmp?.let { if (it.size >= n) it else IntArray(n).also { a -> blurTmp = a } }
                ?: IntArray(n).also { a -> blurTmp = a }
            val size = radius * 2 + 1
            for (y in 0 until h) {
                val row = y * w
                var sumR = 0; var sumG = 0; var sumB = 0
                for (k in -radius..radius) {
                    val i = if (k < 0) 0 else if (k >= w) w - 1 else k
                    val p = px[row + i]
                    sumR += p shr 16 and 0xFF
                    sumG += p shr 8 and 0xFF
                    sumB += p and 0xFF
                }
                for (x in 0 until w) {
                    tmp[row + x] = (0xFF shl 24) or (sumR / size shl 16) or
                        (sumG / size shl 8) or (sumB / size)
                    val o = x - radius
                    val i = x + radius + 1
                    val out = px[row + if (o < 0) 0 else o]
                    val inn = px[row + if (i >= w) w - 1 else i]
                    sumR += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
                    sumG += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
                    sumB += (inn and 0xFF) - (out and 0xFF)
                }
            }
            for (x in 0 until w) {
                var sumR = 0; var sumG = 0; var sumB = 0
                for (k in -radius..radius) {
                    val j = if (k < 0) 0 else if (k >= h) h - 1 else k
                    val p = tmp[j * w + x]
                    sumR += p shr 16 and 0xFF
                    sumG += p shr 8 and 0xFF
                    sumB += p and 0xFF
                }
                for (y in 0 until h) {
                    px[y * w + x] = (0xFF shl 24) or (sumR / size shl 16) or
                        (sumG / size shl 8) or (sumB / size)
                    val o = y - radius
                    val i = y + radius + 1
                    val out = tmp[(if (o < 0) 0 else o) * w + x]
                    val inn = tmp[(if (i >= h) h - 1 else i) * w + x]
                    sumR += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
                    sumG += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
                    sumB += (inn and 0xFF) - (out and 0xFF)
                }
            }
        }

        companion object {
            private var blurTmp: IntArray? = null
        }
    }

    /** 触发一次抓帧；[log] 以 lambda 延迟构造诊断信息，仅在门控通过时才求值。 */
    fun capture(
        display: Display?,
        root: View?,
        scrimColor: Int,
        lightText: Boolean,
        look: QSLiquidGlassLook,
        log: (isError: Boolean, () -> String) -> Unit = { _, _ -> },
        onResult: (Boolean) -> Unit = {},
    ) {
        if (!tryBeginCapture()) return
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
                QSGlassCounters.trace("NevisGlass/CaptureLayers") {
                    if (gen == generation && screenW > 0 && screenH > 0) {
                        val crop = Rect(0, 0, screenW, screenH)
                        // 关闭模糊时必须完全跳过模糊：此前 else 3 + 无条件 3 组 boxBlur
                        // 会把整张纹理糊成普通毛玻璃，SDF 折射位移与色散全部被抹平
                        val strength = if (look.blur) look.blurPx else 0
                        val outW = (screenW * look.sampleScale / 100f).toInt()
                            .coerceIn(120, screenW).coerceAtMost(screenW)
                        val outH = (screenH.toFloat() * outW.toFloat() / screenW.toFloat()).toInt()
                            .coerceIn(120, screenH).coerceAtMost(screenH)
                        // 优先走 SurfaceFlinger 排除 Shade 子树的 layer 捕获：
                        // 直接得到 Shade 后方壁纸 + 应用窗口，无需 suppressDraw / sleep，
                        // 实时采样无自反馈也无额外两帧等待。失败时回退全屏 screenshot。
                        val realtime = look.sampleFps > 0
                        val layerBmp = QSGlassCounters.trace("NevisGlass/HardwareCopy") {
                            runCatching {
                                GlassLayerBridgeHooks.captureBehindShade(crop, outW, outH)
                            }.getOrNull()
                        }
                        val path = if (layerBmp != null) "layer_excluding" else "screenshot"
                        if (layerBmp != null) {
                            hw = layerBmp
                        } else {
                            // 仅回退路径的实时采样需要抑制玻璃自绘；等两帧 VSync 让隐藏生效后再抓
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
                        }
                        val source = hw
                        if (source != null && !source.isRecycled && source.width > 0 && source.height > 0) {
                            // layer_excluding 已返回独立 ARGB_8888 位图，直接 getPixels；
                            // 回退 screenshot 路径可能得到 Config#HARDWARE，必须先拷成软件位图。
                            val sw = QSGlassCounters.trace("NevisGlass/HardwareCopy") {
                                if (source.config == Bitmap.Config.HARDWARE) {
                                    source.copy(Bitmap.Config.ARGB_8888, false)
                                        ?: throw IllegalStateException("hardware_bitmap_copy_null")
                                } else source
                            }
                            val bw = sw.width; val bh = sw.height
                            val (bmp, px) = nextBuffer(bw, bh)
                            QSGlassCounters.trace("NevisGlass/GetPixels") {
                                sw.getPixels(px, 0, bw, 0, 0, bw, bh)
                            }
                            if (sw !== source) runCatching { sw.recycle() }
                            val stats = QSGlassCounters.trace("NevisGlass/FrameStats") {
                                frameStats(px, bw * bh)
                            }
                            val white = (stats ushr 32).toInt()
                            val luma = stats.toInt()
                            if (white > 92) {
                                QSGlassCounters.captureFail.incrementAndGet()
                                // 白帧拒绝时也推进槽位，避免后续帧反复复用同一块缓冲
                                bufferIndex = (bufferIndex + 1) % 3
                                log(true) {
                                    "event=qs_glass_capture result=fail reason=white_frame " +
                                        "white=$white% luma=$luma"
                                }
                            } else {
                                val down = (screenW / bw).coerceIn(1, 8)
                                val blurRadius = if (strength > 0) {
                                    (strength.toFloat() * 2.6f / down).toInt().coerceIn(1, 24)
                                } else 0
                                // 模糊与 scrim 预烧已全部移到 GPU shader：
                                // 抓帧 worker 只保留原始像素拷贝，避免每帧在 CPU 上做 6 遍全图盒式模糊与混色。
                                val scaleX = bw.toFloat() / screenW.toFloat()
                                val scaleY = bh.toFloat() / screenH.toFloat()
                                val glassScrim = scrimColor
                                bmp.setPixels(px, 0, bw, 0, 0, bw, bh)
                                bufferIndex = (bufferIndex + 1) % 3
                                if (gen == generation) {
                                    val published = Frame(
                                        bmp, px, screenW, screenH, scaleX, scaleY,
                                        glassScrim, lightText, luma, blurRadius,
                                    )
                                    publish(published)
                                    // B 批：抓帧 worker 发布后立即在 GL 线程预上传 + 预模糊，
                                    // 按 published.frameId 绑定；主线程 Draw 命中缓存后只剩折射/回读。
                                    // 非阻塞投递，绝不阻塞抓帧 worker 与实时采样循环。
                                    QSLiquidGlassGpu.preupload(published)
                                    ok = true
                                    QSGlassCounters.captureOk.incrementAndGet()
                                    log(false) {
                                        "event=qs_glass_capture result=ok path=$path root=$rootInfo " +
                                            "screen=${screenW}x${screenH} out=${bw}x${bh} " +
                                            "blur=$strength blurRadius=$blurRadius gpuFx=1 " +
                                            "scaleX=$scaleX scaleY=$scaleY white=$white% luma=$luma " +
                                            "fps=${look.sampleFps} buf=$bufferIndex gen=$gen " +
                                            "takenMs=${android.os.SystemClock.uptimeMillis() - startMs}"
                                    }
                                }
                            }
                        } else {
                            QSGlassCounters.captureFail.incrementAndGet()
                            log(true) { "event=qs_glass_capture result=fail reason=bitmap_null" }
                        }
                    }
                }
            } catch (t: Throwable) {
                QSGlassCounters.captureFail.incrementAndGet()
                val stack = if (errorStackLogged++ < 2) {
                    " stack=${t.stackTrace?.take(5)?.joinToString(" | ")}"
                } else ""
                log(true) { "event=qs_glass_capture result=error err=$t$stack" }
            } finally {
                lastTakenMs = android.os.SystemClock.uptimeMillis() - startMs
                runCatching { hw?.recycle() }
                endCapture()
                onResult(ok)
            }
        }
    }

    private val screenshotMethod: java.lang.reflect.Method by lazy {
        Class.forName("android.view.SurfaceControl").getDeclaredMethod(
            "screenshot",
            Rect::class.java, Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
        )
    }

    private fun grabScreen(crop: Rect, outW: Int, outH: Int): Bitmap? =
        screenshotMethod.invoke(null, Rect(crop), outW, outH, 0) as? Bitmap

    /** 单次遍历同时算白帧占比与平均亮度，只扫 [count] 个有效像素，不读复用数组的旧尾部。 */
    private fun frameStats(px: IntArray, count: Int): Long {
        var white = 0
        var sum = 0L
        val n = count.coerceIn(0, px.size)
        for (i in 0 until n) {
            val p = px[i]
            if ((p and 0xFFFFFF) >= 0xE0E0E0) white++
            val r = p shr 16 and 0xFF
            val g = p shr 8 and 0xFF
            val b = p and 0xFF
            sum += (r * 77 + g * 150 + b * 29) shr 8
        }
        val denom = n.coerceAtLeast(1)
        return ((white * 100L / denom) shl 32) or ((sum / denom) and 0xFFFFFFFFL)
    }

    fun release() {
        generation++
        QSLiquidGlassComposeLayer.invalidate()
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
        var active: Boolean = false,
        /** 逐帧绘制变换（HyperOS reveal 缩放/位移/淡入）：由 Draw 阶段回调写入，零状态零重组。 */
        var scaleX: Float = 1f,
        var scaleY: Float = 1f,
        var translationX: Float = 0f,
        var translationY: Float = 0f,
        var contentAlpha: Float = 1f,
        var revealUpdate: (() -> Unit)? = null,
        /** 下边两角圆角；普通磁贴与 [radius] 相同，滑块分段轨道内端小圆角。 */
        var radiusBottom: Float = 0f,
        /** 滑块分段轨道：只参与 GPU 折射图元，不创建高光叠加层（与滑块自绘观感一致）。 */
        var isSliderSegment: Boolean = false,
        /**
         * reveal 变换枢轴相对本图元静止左上角的偏移（NaN = 图元自身中心）。
         * 普通磁贴枢轴即自身中心；滑块两段同属整张 2×2 滑块卡的 reveal 层，
         * 枢轴在卡中心，需由 QSStyle 在布局阶段写入真实偏移。
         */
        var pivotOffsetX: Float = Float.NaN,
        var pivotOffsetY: Float = Float.NaN,
    )

    private val tiles = java.util.Collections.synchronizedList(ArrayList<GlassTile>())

    fun registerTile(owner: View? = null): GlassTile = GlassTile(owner).also { tiles.add(it) }

    /** 注销磁贴时同步清理高光与 CPU 缓存，避免 IdentityHashMap 强引用旧 owner View 与 reveal 闭包。 */
    fun unregisterTile(tile: GlassTile) {
        tiles.remove(tile)
        QSLiquidGlassComposeLayer.releaseTile(tile)
    }
    /** 只取属于 [owner] 的磁贴：设置页预览与宿主面板各自独立，避免跨 ComposeView 坐标串扰。 */
    fun snapshotTiles(owner: View? = null): List<GlassTile> = synchronized(tiles) {
        tiles.filter {
            it.active && it.width >= 2f && it.height >= 2f && (owner == null || it.owner === owner)
        }
    }

    /** 每帧复用的快照写入：滚动时省去 filter 的 ArrayList 分配。 */
    fun snapshotTilesInto(owner: View?, out: MutableList<GlassTile>) {
        synchronized(tiles) {
            out.clear()
            for (t in tiles) {
                if (t.active && t.width >= 2f && t.height >= 2f &&
                    (owner == null || t.owner === owner)
                ) out.add(t)
            }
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
    /** 下边两角圆角；默认与 [radius] 相同，滑块分段轨道外端/内端不同。 */
    private val radiusBottom: Float = radius,
) {
    private val hw = w * 0.5f
    private val hh = h * 0.5f
    private val outW: Int
    private val outH: Int
    /**
     * CPU 折射映射：**只在 CPU 回退首次 [render] 时初始化**。
     * GPU 正常路径仅使用下方 overlay 参数与 [drawOverlays]，不再为每个高光层
     * 分配 mapX/mapY/chroma/alpha/outPx 并逐像素计算 SDF、sqrt、pow 与折射。
     */
    private lateinit var mapX: FloatArray
    private lateinit var mapY: FloatArray
    private lateinit var chroma: FloatArray
    private lateinit var alpha: IntArray
    @Volatile private var cpuMapReady = false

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
    private lateinit var outPx: IntArray
    private val dst = RectF()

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
        // 0.7x、上限 140：CPU 回退路径也保证折射轮廓边缘锐度，
        // alpha 按输出像素跨度做精确抗锯齿，避免放大后产生宽糊边
        outW = (w * 0.70f).toInt().coerceIn(12, 140)
        outH = (h * 0.70f).toInt().coerceIn(12, 140)
        val ref = min(w, h) * 0.5f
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
        appendG2RoundedRect(tilePath, w, h, radius)
    }

    /**
     * CPU 折射映射：只在 CPU 回退首次 [render] 时分配数组并逐像素计算
     * SDF / sqrt / pow / 折射与色散。正常 GPU 路径仅创建叠加层，CpuMapInit 恒为 0。
     */
    @Synchronized
    private fun ensureCpuMap() {
        if (cpuMapReady) return
        QSGlassCounters.cpuMapInit.incrementAndGet()
        QSGlassCounters.trace("NevisGlass/CpuMapInit") {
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
            val stepX = w / outW
            val stepY = h / outH

            for (oy in 0 until outH) {
                val ly = (oy + 0.5f) * stepY - hh
                for (ox in 0 until outW) {
                    val i = oy * outW + ox
                    val lx = (ox + 0.5f) * stepX - hw
                    val r = if (ly < 0f) radius else radiusBottom
                    val qx = abs(lx) - (hw - r)
                    val qy = abs(ly) - (hh - r)
                    val d = if (qx > 0f && qy > 0f) sqrt(qx * qx + qy * qy) - r else max(qx, qy) - r
                    // 过渡宽度 = 1 输出像素对应的屏幕距离，避免降采样欠采样导致放大糊边
                    alpha[i] = ((0.5f - d / max(stepX, stepY)) * 255f).toInt().coerceIn(0, 255)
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
        }
        cpuMapReady = true
    }

    /**
     * 渲染本磁贴的折射位图。[screenLeft]/[screenTop] 是磁贴在屏幕中的绝对左上角。
     */
    fun render(frame: QSLiquidGlassBackdrop.Frame, screenLeft: Float, screenTop: Float): Bitmap {
        ensureCpuMap()
        QSGlassCounters.cpuRender.incrementAndGet()
        return QSGlassCounters.trace("NevisGlass/CpuRender") {
            renderMapped(frame, screenLeft, screenTop)
        }
    }

    private fun renderMapped(frame: QSLiquidGlassBackdrop.Frame, screenLeft: Float, screenTop: Float): Bitmap {
        // 不量化屏幕锚点：0.7x 输出下 3px 量化会造成边缘采样错位与模糊；
        // 完全静止时 qx/qy 不变仍可零成本复用上次位图
        val qx = screenLeft
        val qy = screenTop
        if (lastFrameAt == frame.frameId && lastScreenX == qx && lastScreenY == qy) {
            lastBuf?.let { return it }
        }
        val bmp = outBmp ?: Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            .also { outBmp = it }

        val src = frame.effectivePixels()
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
        lastFrameAt = frame.frameId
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
        alpha: Float = 1f,
    ) {
        val a = (alpha * 255f).toInt().coerceIn(0, 255)
        overlayPaint.alpha = a
        rimPaint.alpha = a
        val specV = if (lightText) 0 else 255
        val key = (scrimColor.toLong() shl 1) or (if (lightText) 1L else 0L)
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
                    (tintAlpha * alpha).toInt().coerceIn(0, 255),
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

    companion object {
        /**
         * 按精确几何/参数构造独立渲染器，绝不跨磁贴共享。
         * 此前用量化 key 的 LruCache 复用 renderer，多个磁贴共享同一输出位图数组，
         * 在 RecordingCanvas 延迟回放下会互相覆写，造成错显内容与闪烁。
         */
        fun create(
            w: Float, h: Float, radius: Float, look: QSLiquidGlassLook, lightText: Boolean,
            radiusBottom: Float = radius,
        ): QSLiquidGlassTileRenderer =
            QSLiquidGlassTileRenderer(w, h, radius, look, lightText, radiusBottom)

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
                // 屏幕外磁贴直接跳过，不浪费逐像素采样
                val pad = 24f
                if (localLeft + t.width < -pad || localTop + t.height < -pad ||
                    localLeft > width + pad || localTop > height + pad
                ) continue
                val renderer = renderers[t] ?: QSLiquidGlassTileRenderer.create(
                    t.width, t.height, t.radius, cfg, lightText,
                ).also { renderers[t] = it }
                renderer.setBackdropOrigin(backdropOrigin[0], backdropOrigin[1])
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
    private val dstRect = RectF()

    /** 每磁贴独占渲染器与输出位图；几何/参数变化时才重建，绝不跨磁贴共享。 */
    private class Entry(
        var look: QSLiquidGlassLook,
        var overlayKey: Long,
        var lightText: Boolean,
        var w: Float,
        var h: Float,
        var radius: Float,
        var radiusBottom: Float,
        var renderer: QSLiquidGlassTileRenderer,
    ) {
        /** CPU 折射渲染器：依赖完整 look（折射/色散/模糊等）。 */
        fun matches(
            l: QSLiquidGlassLook, lt: Boolean,
            tw: Float, th: Float, tr: Float, trb: Float,
        ): Boolean = (look === l || look == l) && lightText == lt &&
            w == tw && h == th && radius == tr && radiusBottom == trb

        /** GPU 高光叠加层：只依赖 tint/spec/rimLight 与几何/主题，不受折射等参数影响。 */
        fun matchesOverlay(
            key: Long, lt: Boolean,
            tw: Float, th: Float, tr: Float,
        ): Boolean = overlayKey == key && lightText == lt &&
            w == tw && h == th && radius == tr
    }
    /** GPU 图集路径的高光/边缘光叠加层渲染器（磁贴本体尺寸、上下同圆角）。 */
    private val renderers = java.util.IdentityHashMap<QSLiquidGlassBackdrop.GlassTile, Entry>()
    /** CPU 回退路径独占折射渲染器（玻璃内缩矩形、支持上下异圆角），与叠加层缓存分离。 */
    private val cpuRenderers = java.util.IdentityHashMap<QSLiquidGlassBackdrop.GlassTile, Entry>()
    /** Draw 每帧复用的容器与 Tile 对象，滚动时零集合/对象分配。 */
    private val snapshot = ArrayList<QSLiquidGlassBackdrop.GlassTile>(32)
    private val visible = ArrayList<QSLiquidGlassBackdrop.GlassTile>(32)
    private val gpuTiles = ArrayList<QSLiquidGlassGpu.Tile>(32)
    private val entries = ArrayList<QSLiquidGlassTileRenderer?>(32)
    /** 参数变化时清空独占渲染器，使其按新 look 重建。 */
    fun invalidate() {
        synchronized(renderers) { renderers.clear() }
        synchronized(cpuRenderers) { cpuRenderers.clear() }
    }

    /** 注销磁贴时按 tile 精确清理，避免 IdentityHashMap 长期强引用旧 View / reveal 闭包。 */
    fun releaseTile(tile: QSLiquidGlassBackdrop.GlassTile) {
        synchronized(renderers) { renderers.remove(tile) }
        synchronized(cpuRenderers) { cpuRenderers.remove(tile) }
    }

    /** 玻璃层相对磁贴色块四周内缩，避免 SDF 抗锯齿边缘与 dstRect 亚像素溢出色块轮廓。 */
    private const val INSET = 2f
    /** reveal 变换枢轴相对图元静止左上角；NaN 表示图元自身中心。 */
    private fun pivotX(t: QSLiquidGlassBackdrop.GlassTile) =
        if (t.pivotOffsetX.isNaN()) t.width * 0.5f else t.pivotOffsetX
    private fun pivotY(t: QSLiquidGlassBackdrop.GlassTile) =
        if (t.pivotOffsetY.isNaN()) t.height * 0.5f else t.pivotOffsetY
    /** 缩放围绕 graphicsLayer 枢轴：P' = Pivot + S * (P - Pivot) + T。 */
    private fun effLeft(t: QSLiquidGlassBackdrop.GlassTile) =
        t.x + (1f - t.scaleX) * pivotX(t) + t.translationX
    private fun effTop(t: QSLiquidGlassBackdrop.GlassTile) =
        t.y + (1f - t.scaleY) * pivotY(t) + t.translationY
    private fun effW(t: QSLiquidGlassBackdrop.GlassTile) = t.width * t.scaleX
    private fun effH(t: QSLiquidGlassBackdrop.GlassTile) = t.height * t.scaleY
    private fun glassLeft(t: QSLiquidGlassBackdrop.GlassTile) = effLeft(t) + INSET
    private fun glassTop(t: QSLiquidGlassBackdrop.GlassTile) = effTop(t) + INSET
    private fun glassW(t: QSLiquidGlassBackdrop.GlassTile) = (effW(t) - INSET * 2f).coerceAtLeast(2f)
    private fun glassH(t: QSLiquidGlassBackdrop.GlassTile) = (effH(t) - INSET * 2f).coerceAtLeast(2f)
    private fun glassR(t: QSLiquidGlassBackdrop.GlassTile) =
        (t.radius * minOf(t.scaleX, t.scaleY) - INSET).coerceAtLeast(0f)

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
        QSLiquidGlassBackdrop.snapshotTilesInto(composeView, snapshot)
        val tiles = snapshot
        if (tiles.isEmpty()) return
        QSLiquidGlassBackdrop.offsetOf(composeView, cvOrigin)

        // 不按签名跳过 Draw：Draw 被调用即表示系统要重录/重放 RenderNode 内容，
        // 跳过会画出空层，表现为滑动时整层玻璃闪烁消失。CPU 开销由每个独占
        // renderer 的「同帧同坐标缓存」承担，绘制本身只是一次 GPU drawBitmap。
        val lightText = frame.lightText
        val first = tiles[0]
        val overlayKey = look.overlayKey()

        // 先让每个磁贴写入当前帧的 reveal 变换（Draw 阶段纯计算，零状态/零重组），
        // 再按变换后的矩形筛可见磁贴并求并集 bbox：动画期间每个磁贴精确跟随缩放/位移/淡入。
        for (t in tiles) t.revealUpdate?.invoke()

        // GPU 正向折射只需覆盖磁贴本体 + 2px 抗锯齿，
        // 折射采样超出 bbox 的部分由 shader 直接从全屏 backdrop 纹理读取。
        val pad = 24f
        visible.clear()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (t in tiles) {
            val w = glassW(t)
            val h = glassH(t)
            val left = glassLeft(t)
            val top = glassTop(t)
            val localLeft = left - layerOriginX
            val localTop = top - layerOriginY
            if (localLeft + w < -pad || localTop + h < -pad ||
                localLeft > canvasWidth + pad || localTop > canvasHeight + pad
            ) continue
            visible.add(t)
            minX = min(minX, left)
            minY = min(minY, top)
            maxX = max(maxX, left + w)
            maxY = max(maxY, top + h)
        }
        if (visible.isEmpty()) return

        // 方案 B：离屏 GLES 3.0 一次提交全部兄弟磁贴；失败自动回退 CPU 渲染器
        for (i in visible.indices) {
            val t = visible[i]
            val x = cvOrigin[0] + glassLeft(t)
            val y = cvOrigin[1] + glassTop(t)
            // 滑块分段轨道上下圆角不同：外端大圆角、内端小圆角；普通磁贴沿用统一圆角
            val rt = if (t.isSliderSegment) (t.radius - INSET).coerceAtLeast(0f) else glassR(t)
            val rb = if (t.isSliderSegment) (t.radiusBottom - INSET).coerceAtLeast(0f) else glassR(t)
            if (i < gpuTiles.size) {
                gpuTiles[i].set(x, y, glassW(t), glassH(t), rt, t.contentAlpha, rb)
            } else {
                gpuTiles.add(QSLiquidGlassGpu.Tile(
                    x, y, glassW(t), glassH(t), rt, t.contentAlpha, rb,
                ))
            }
        }
        while (gpuTiles.size > visible.size) gpuTiles.removeAt(gpuTiles.size - 1)
        var anchor = "EXPLICIT"
        val gpu = if (gpuTiles.size <= 32) {
            QSLiquidGlassGpu.render(
                frame, cvOrigin[0], cvOrigin[1],
                minX - 3f, minY - 3f, maxX - minX + 6f, maxY - minY + 6f,
                gpuTiles, look,
            )
        } else null

        if (gpu != null) {
            anchor = "GPU_ES3"
            // 高光叠加层渲染器：按字段直接比对，零字符串分配；复用列表免每帧分配
            entries.clear()
            synchronized(renderers) {
                for (t in visible) {
                    // 滑块分段轨道不需要磁贴高光叠加层，直接跳过渲染器创建与叠加绘制
                    if (t.isSliderSegment) {
                        entries.add(null)
                        continue
                    }
                    val existing = renderers[t]
                    val e = if (existing != null && existing.matchesOverlay(
                            overlayKey, lightText, t.width, t.height, t.radius,
                        )
                    ) {
                        existing.renderer
                    } else QSGlassCounters.trace("NevisGlass/OverlayCreate") {
                        QSGlassCounters.overlayCreate.incrementAndGet()
                        QSLiquidGlassTileRenderer.create(
                            t.width, t.height, t.radius, look, lightText,
                        ).also { r ->
                            if (existing != null) {
                                existing.look = look; existing.overlayKey = overlayKey
                                existing.lightText = lightText
                                existing.w = t.width; existing.h = t.height
                                existing.radius = t.radius; existing.radiusBottom = t.radius
                                existing.renderer = r
                            } else renderers[t] = Entry(
                                look, overlayKey, lightText,
                                t.width, t.height, t.radius, t.radius, r,
                            )
                        }
                    }
                    entries.add(e)
                }
            }
            // 输出位图是 0.68x 分辨率但内容与 bbox 一一对应，dstRect 用原始 bbox 尺寸，
            // 绝不能再除 outScale（否则整层被二次放大 1/scale 倍并向右下错位）
            dstRect.set(
                gpu.bboxLocalX - layerOriginX, gpu.bboxLocalY - layerOriginY,
                gpu.bboxLocalX - layerOriginX + gpu.bboxWidth,
                gpu.bboxLocalY - layerOriginY + gpu.bboxHeight,
            )
            drawPaint.alpha = 255
            c.drawBitmap(gpu.bitmap, null, dstRect, drawPaint)
            for (i in visible.indices) {
                val t = visible[i]
                // 叠加层按未缩放几何缓存，用 Canvas 矩阵跟随 reveal 缩放与内缩，避免动画期间反复重建渲染器
                val sx = glassW(t) / t.width
                val sy = glassH(t) / t.height
                val sv = c.save()
                try {
                    c.translate(glassLeft(t) - layerOriginX, glassTop(t) - layerOriginY)
                    if (sx != 1f || sy != 1f) c.scale(sx, sy)
                    entries[i]?.drawOverlays(c, 0f, 0f, frame.scrimColor, lightText, t.contentAlpha)
                } finally {
                    c.restoreToCount(sv)
                }
            }
            if (first === visible[0]) {
                QSLiquidGlassBackdrop.diagInfo {
                    "event=qs_glass_diag_compose anchor=GPU_ES3 " +
                        "cv=(${cvOrigin[0].toInt()},${cvOrigin[1].toInt()}) " +
                        "bbox=(${minX.toInt()},${minY.toInt()})-(${maxX.toInt()},${maxY.toInt()}) " +
                        "gpu=${gpu.bitmap.width}x${gpu.bitmap.height} " +
                        "ms=${gpu.elapsedMs} tiles=${visible.size} look=${look.refract}/${look.rim}/${look.mag}"
                }
            }
            return
        }

        // CPU 回退：保持原有逐磁贴显式单锚点正向折射，同样内缩避免溢出色块边缘
        QSGlassCounters.cpuFallback.incrementAndGet()
        for (t in visible) {
            val drawW = glassW(t)
            val drawH = glassH(t)
            val screenLeft = cvOrigin[0] + glassLeft(t)
            val screenTop = cvOrigin[1] + glassTop(t)
            val localLeft = glassLeft(t) - layerOriginX
            val localTop = glassTop(t) - layerOriginY
            // 与 prepare() 中 GPU 图元圆角口径一致：外端大圆角、内端小圆角
            val drawRT = if (t.isSliderSegment) {
                (t.radius - INSET).coerceAtLeast(0f)
            } else glassR(t)
            val drawRB = if (t.isSliderSegment) {
                (t.radiusBottom - INSET).coerceAtLeast(0f)
            } else drawRT
            // 动画期间 reveal 缩放逐帧改变 drawW/drawH/drawRT：若按精确浮点尺寸建模，
            // 22 个磁贴每帧都会重建独占 CPU 渲染器并重算数万像素 SDF/sqrt/pow 折射映射，
            // 主线程阻塞且 GPU/CPU 口径反复切换。按 3px/1px 量化缓存同一磁贴的渲染器，
            // 再用 Canvas 矩阵精确补回实际尺寸；采样锚点仍是实际屏幕坐标，零画质档位变化。
            fun quant(v: Float, step: Float, minSteps: Int): Float =
                ((v + step * 0.5f) / step).toInt().coerceAtLeast(minSteps) * step
            val qW = quant(drawW, 3f, 1)
            val qH = quant(drawH, 3f, 1)
            val qRT = quant(drawRT, 1f, 0)
            val qRB = quant(drawRB, 1f, 0)
            val renderer = synchronized(cpuRenderers) {
                val e = cpuRenderers[t]
                if (e != null && e.matches(look, lightText, qW, qH, qRT, qRB)) e.renderer
                else QSGlassCounters.trace("NevisGlass/OverlayCreate") {
                    QSGlassCounters.overlayCreate.incrementAndGet()
                    QSLiquidGlassTileRenderer.create(
                        qW, qH, qRT, look, lightText, qRB,
                    ).also { r ->
                        if (e != null) {
                            e.look = look; e.overlayKey = overlayKey; e.lightText = lightText
                            e.w = qW; e.h = qH
                            e.radius = qRT; e.radiusBottom = qRB
                            e.renderer = r
                        } else cpuRenderers[t] = Entry(
                            look, overlayKey, lightText, qW, qH, qRT, qRB, r,
                        )
                    }
                }
            }
            val bmp = renderer.render(frame, screenLeft, screenTop)
            drawPaint.alpha = (t.contentAlpha * 255f).toInt().coerceIn(0, 255)
            val sx = drawW / qW
            val sy = drawH / qH
            val save = c.save()
            try {
                c.translate(localLeft, localTop)
                if (sx != 1f || sy != 1f) c.scale(sx, sy)
                c.drawBitmap(bmp, null, renderer.dstRect(0f, 0f), drawPaint)
                renderer.drawOverlays(c, 0f, 0f, frame.scrimColor, lightText, t.contentAlpha)
            } finally {
                c.restoreToCount(save)
            }
            if (t === first) {
                QSLiquidGlassBackdrop.diagInfo {
                    "event=qs_glass_diag_compose screen=(${screenLeft.toInt()},${screenTop.toInt()}) " +
                        "local=(${localLeft.toInt()},${localTop.toInt()}) " +
                        "cv=(${cvOrigin[0].toInt()},${cvOrigin[1].toInt()}) " +
                        "layer=(${layerOriginX.toInt()},${layerOriginY.toInt()}) " +
                        "tex=${renderer.diagTex} anchor=$anchor " +
                        "tiles=${tiles.size} wh=${t.width.toInt()}x${t.height.toInt()} r=${t.radius.toInt()}"
                }
            }
        }
    }
}

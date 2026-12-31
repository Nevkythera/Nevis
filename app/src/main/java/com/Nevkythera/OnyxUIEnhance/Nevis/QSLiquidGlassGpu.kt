package com.Nevkythera.OnyxUIEnhance.Nevis

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 离屏 GLES 3.0 液态玻璃折射渲染器（方案 B）。
 *
 * 不再经过 HWUI 的 drawVertices / BitmapShader / localMatrix / drawBitmapMesh，
 * 而是用独立 EGLContext + FBO + fragment shader 直接按 clox 正向公式计算：
 *   目标屏幕坐标 = cvOrigin + bboxLocal + gl_FragCoord / outScale
 *   源采样坐标   = 目标屏幕坐标 + disp(目标屏幕坐标)
 * 目标规则、源自由、一一对应，不存在 drawBitmapMesh 逆映射折叠，
 * 也不存在多个隐式 (0,0) 矩阵锚点。
 *
 * 所有活跃磁贴在同一次 draw call 中由同一 shader 遍历，天然共享同一份 backdrop
 * 纹理与同一块输出 Bitmap；重叠处取 SDF 最小距离所属磁贴，避免双重折射。
 * 不创建 SurfaceView / 不加入 View 合成树，因此不影响 TopClipContainer 裁切。
 *
 * 任一环节失败（EGL / shader / 超时）即返回 null，由上层回退到 CPU 渲染器。
 */
object QSLiquidGlassGpu {

    private const val MAX_TILES = 32
    private const val EGL_OPENGL_ES2_BIT = 0x0004
    private const val EGL_OPENGL_ES3_BIT_KHR = 0x00004000
    private const val MAX_OUTPUT_PIXELS = 200_000

    /** 一次渲染的结果：整层输出位图 + 它在 ComposeView 坐标系中的矩形与缩放比。 */
    class Result(
        val bitmap: Bitmap,
        val bboxLocalX: Float,
        val bboxLocalY: Float,
        val bboxWidth: Float,
        val bboxHeight: Float,
        val outScale: Float,
        val tiles: Int,
        val elapsedMs: Long,
    )

    private class Request(
        val sig: Long,
        val frame: QSLiquidGlassBackdrop.Frame,
        val cvOriginX: Float, val cvOriginY: Float,
        val bboxLocalX: Float, val bboxLocalY: Float,
        val bboxWidth: Float, val bboxHeight: Float,
        val tiles: List<Tile>,
        val look: QSLiquidGlassLook,
    )

    /** 提交给 GL 线程的磁贴描述（屏幕绝对坐标，alpha 用于 reveal 淡入淡出）；字段可复用免分配。 */
    class Tile(
        var screenX: Float = 0f,
        var screenY: Float = 0f,
        var width: Float = 0f,
        var height: Float = 0f,
        var radius: Float = 0f,
        var alpha: Float = 1f,
        /** 下边两角圆角；磁贴与 [radius] 相同，滑块分段轨道外端大圆角、内端小圆角。 */
        var radiusBottom: Float = 0f,
    ) {
        fun set(x: Float, y: Float, w: Float, h: Float, r: Float, a: Float, rb: Float = r) {
            screenX = x; screenY = y; width = w; height = h
            radius = r; radiusBottom = rb; alpha = a
        }
    }

    /** GLSL ES 1.00 语法：ES2 与 ES3 上下文均可编译，兼容低端/受限 GPU 驱动。 */
    private val vertexShader = """
        attribute vec2 aPos;
        void main() { gl_Position = vec4(aPos, 0.0, 1.0); }
    """.trimIndent()

    private val fragmentShader = """
        precision highp float;

        uniform sampler2D uBackdrop;
        uniform vec2 uScreenSize;
        uniform vec2 uBackdropSize;
        uniform vec2 uCvOrigin;
        uniform vec2 uBboxLocal;
        uniform float uOutW;
        uniform float uOutH;
        uniform vec2 uOutScale;
        uniform float uRefract;
        uniform float uRim;
        uniform float uMag;
        uniform float uChroma;
        uniform vec4 uScrim;
        uniform int uCount;
        uniform vec4 uTiles[$MAX_TILES];
        // x=上边两角圆角、y=下边两角圆角；磁贴上下相同，滑块分段轨道外端大圆角、内端小圆角
        uniform vec2 uRadii[$MAX_TILES];
        uniform float uOpacity[$MAX_TILES];

        vec3 backdropAt(vec2 screenPos) {
            vec2 texel = clamp(
                screenPos * (uBackdropSize / uScreenSize) + 0.5,
                vec2(0.5), uBackdropSize - 0.5
            );
            vec3 rgb = texture2D(uBackdrop, texel / uBackdropSize).rgb;
            // scrim 预烧移到 shader：与 CPU (p*(255-sa)+s*sa)/255 等价
            return mix(rgb, uScrim.rgb, uScrim.a);
        }

        // 上下圆角可不同：l.y<0 取上圆角，l.y>=0 取下圆角（Android 坐标系 y 向下）。
        // 磁贴上下相同；滑块分段轨道外端 20dp、内端 2dp，跟随实时圆角变化。
        float roundedSdf(vec2 l, vec2 halfSize, vec2 r) {
            float rad = l.y < 0.0 ? r.x : r.y;
            vec2 q = abs(l) - (halfSize - vec2(rad));
            if (q.x > 0.0 && q.y > 0.0) return length(q) - rad;
            return max(q.x, q.y) - rad;
        }

        void main() {
            // GL 的 y 轴向上，readPixels 首行是底部；与顺序读回配合时
            // 该坐标等价于原 uOutH - 1.0 - gl_FragCoord.y 再逐行倒序，省去 oh 次分段读回
            vec2 outPx = vec2(gl_FragCoord.x, gl_FragCoord.y - 1.0);
            vec2 screenPos = uCvOrigin + uBboxLocal + outPx / uOutScale;
            // uOutScale 为 (ow / bboxWidth, oh / bboxHeight) 的精确比值，
            // 避免 toInt() 截断后右/下边缘留出未绘制的透明细边

            // 1 个输出像素对应的屏幕距离：alpha 过渡固定为 1 输出像素宽，
            // 不随输出分辨率变化而欠采样（0.32x 时固定 0.5 屏幕像素的过渡
            // 会缩成 0.16 输出像素，放大后变成 3px 宽的糊边）
            float aa = 1.0 / min(uOutScale.x, uOutScale.y);
            float bestD = 2.0;
            vec4 chosen = vec4(0.0);
            vec2 chosenR = vec2(0.0);
            float chosenA = 0.0;
            // ES 1.00 要求 uniform 数组索引为常量或循环索引，不能在循环后用运行时变量索引
            for (int i = 0; i < $MAX_TILES; i++) {
                if (i >= uCount) break;
                vec4 t = uTiles[i];
                vec2 halfSize = t.zw * 0.5;
                vec2 l = screenPos - (t.xy + halfSize);
                // AABB 粗剔除：alpha 仅在 d < aa/2 时非零，此时 |l| 严格小于 halfSize + aa/2
                if (abs(l.x) > halfSize.x + aa || abs(l.y) > halfSize.y + aa) continue;
                float lim = min(halfSize.x, halfSize.y);
                vec2 r = vec2(min(uRadii[i].x, lim), min(uRadii[i].y, lim));
                float d = roundedSdf(l, halfSize, r);
                if (d < bestD) { bestD = d; chosen = t; chosenR = r; chosenA = uOpacity[i]; }
            }
            float alpha = clamp(0.5 - bestD / aa, 0.0, 1.0) * chosenA;
            if (alpha <= 0.0 || uCount <= 0) { gl_FragColor = vec4(0.0); return; }

            vec2 halfSize = chosen.zw * 0.5;
            vec2 center = chosen.xy + halfSize;
            vec2 l = screenPos - center;
            float ref = min(halfSize.x, halfSize.y);
            float r = min(l.y < 0.0 ? chosenR.x : chosenR.y, ref);
            float rimPx = max(uRim * ref, 1.0);
            float turn = min(max(r, rimPx), ref);
            float d = bestD;

            vec2 ax = vec2(l.x < 0.0 ? -1.0 : 1.0, l.y < 0.0 ? -1.0 : 1.0);
            vec2 tp = abs(l) - (halfSize - vec2(turn));
            vec2 n;
            if (tp.x > 0.0 && tp.y > 0.0) {
                n = ax * normalize(max(tp, vec2(0.001)));
            } else if (tp.x > tp.y) {
                n = vec2(ax.x, 0.0);
            } else {
                n = vec2(0.0, ax.y);
            }
            float slope = pow(1.0 - clamp(-d / rimPx, 0.0, 1.0), 2.2);
            float shift = uRefract * slope * ref * 0.9;
            float tt = clamp(-d / ref, 0.0, 1.0);
            // 与 CPU 显式单锚点公式逐项等价
            vec2 disp = -l * uMag * tt + n * shift;

            float f = 1.0 + uChroma * 0.18 * slope;
            vec3 rgb;
            if (f > 1.002) {
                float invF = 2.0 - f;
                rgb = vec3(
                    backdropAt(screenPos + disp * f).r,
                    backdropAt(screenPos + disp).g,
                    backdropAt(screenPos + disp * invF).b
                );
            } else {
                rgb = backdropAt(screenPos + disp);
            }
            // 以 BGRA 顺序写出：小端 glReadPixels(GL_RGBA) 按 Int32 读取后
            // 直接就是 ARGB_8888，省去回读时的逐像素通道重排
            gl_FragColor = vec4(rgb.bgr, alpha);
        }
    """.trimIndent()

    /**
     * 两趟可分离 9-tap 高斯模糊（水平 + 垂直），替代抓帧 worker 上的 3 组 CPU 盒式模糊。
     * 仅在背景帧或模糊半径变化时执行，同一帧内的滚动/动画折射直接复用模糊纹理。
     */
    private val blurFragmentShader = """
        precision mediump float;
        uniform sampler2D uSrc;
        uniform vec2 uStep;
        uniform vec2 uTexSize;
        void main() {
            // 用归一化 UV 而非像素坐标：允许输出分辨率低于输入（降采样模糊），
            // 同时保持与主折射 shader 完全相同的屏幕归一化 UV 坐标系。
            vec2 p = gl_FragCoord.xy / uTexSize;
            vec3 s = texture2D(uSrc, p).rgb * 0.227027;
            s += (texture2D(uSrc, p + uStep).rgb + texture2D(uSrc, p - uStep).rgb) * 0.1945946;
            s += (texture2D(uSrc, p + uStep * 2.0).rgb + texture2D(uSrc, p - uStep * 2.0).rgb) * 0.1216216;
            s += (texture2D(uSrc, p + uStep * 3.0).rgb + texture2D(uSrc, p - uStep * 3.0).rgb) * 0.054054;
            s += (texture2D(uSrc, p + uStep * 4.0).rgb + texture2D(uSrc, p - uStep * 4.0).rgb) * 0.016216;
            gl_FragColor = vec4(s, 1.0);
        }
    """.trimIndent()

    // 略低于 UI 线程优先级：滚动时 GL 线程满负荷不抢占 SystemUI 主线程 CPU，
    // 仍保持前台调度级别，不落入 background cgroup 被限流
    private val glThread = HandlerThread(
        "nevis-qs-glass-gl", android.os.Process.THREAD_PRIORITY_DISPLAY + 1,
    ).apply { start() }
    private val glHandler = Handler(glThread.looper)

    /** GL 线程是否有未完成的渲染请求：用于合并积压帧，避免主线程 await 排队超时。 */
    private val glBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    /** 背景预上传/预模糊是否已在 GL 线程排队：避免抓帧 worker 堆积预准备任务。 */
    private val prepQueued = java.util.concurrent.atomic.AtomicBoolean(false)
    /** 主线程折射帧已在 GL 线程排队：预上传绝不能插到它前面，否则 await 计入预模糊耗时并超时回退 CPU。 */
    private val renderQueued = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * 预热 EGL context、shader program、VBO/FBO 与纹理结构；只做初始化，
     * 不上传背景、不发布结果、不触碰签名，因此绝不改变首帧像素输出。
     * 在面板挂载阶段异步调用，消除冷启动首次 Draw 的编译长帧。
     */
    fun warmUp() {
        if (initialized || initError.isNotEmpty()) return
        glHandler.post { runCatching { ensureEgl() } }
    }

    /**
     * B 批：抓帧 worker 发布新帧后异步预上传 + 预模糊，按 [Frame.frameId] 绑定。
     * 非阻塞投递，不占用抓帧 worker；GL 线程串行执行，与主线程 render 不会竞争 GL 资源。
     * 仅当该帧仍是当前发布帧时才执行，避免三缓冲轮转后读到已被覆写的像素。
     */
    fun preupload(frame: QSLiquidGlassBackdrop.Frame) {
        if (!initialized || frame.bitmap.isRecycled) return
        // GL 线程正忙或主线程折射帧已排队时跳过预准备：
        // 预模糊一旦排在折射帧前面，主线程 await 会把两趟全屏高斯计入超时窗口，
        // 超时后又回退到 CPU 全屏盒式模糊 + 逐磁贴重建，是动画期卡顿与抽动的主因。
        // 跳过不丢帧，renderLocked 的幂等 prepareBackgroundLocked 会在当帧兜底。
        if (glBusy.get() || renderQueued.get()) return
        if (!prepQueued.compareAndSet(false, true)) return
        glHandler.post {
            try {
                if (!glBusy.get() && !renderQueued.get() &&
                    initialized && QSLiquidGlassBackdrop.frame === frame && !frame.bitmap.isRecycled
                ) {
                    prepareBackgroundLocked(frame, frame.blurRadius > 0)
                }
            } catch (_: Throwable) {
                // 异常由 renderLocked 的正常路径诊断，绝不发布异常帧
            } finally {
                prepQueued.set(false)
            }
        }
    }

    private var initialized = false
    private var initError = ""
    private var initCfg = ""
    private var display = EGL14.EGL_NO_DISPLAY
    private var context = EGL14.EGL_NO_CONTEXT
    private var surface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var blurProgram = 0
    private var vbo = 0
    private var fbo = 0
    private var bgTex = 0
    private var outTex = 0
    /** 两趟可分离高斯模糊的中间/结果纹理与 FBO。 */
    private var blurTexA = 0
    private var blurTexB = 0
    private var blurFboA = 0
    private var blurFboB = 0
    private var blurTexW = 0
    private var blurTexH = 0
    /** 模糊纹理对应的 (frameId, blurRadius) 签名；未变时同帧折射直接复用。 */
    private var blurredSig = Long.MIN_VALUE
    /** bgTex 当前已分配的存储尺寸：同尺寸沿用 texSubImage2D，仅尺寸变化时重建。 */
    private var bgTexW = 0
    private var bgTexH = 0
    private var outW = 0
    private var outH = 0
    private var uploadedFrameId = -1L

    private val tileUniform = FloatArray(MAX_TILES * 4)
    private val radiusUniform = FloatArray(MAX_TILES * 2)
    private val opacityUniform = FloatArray(MAX_TILES)
    private var locBackdrop = -1
    private var locScreenSize = -1
    private var locBackdropSize = -1
    private var locCvOrigin = -1
    private var locBboxLocal = -1
    private var locOutW = -1
    private var locOutH = -1
    private var locOutScale = -1
    private var locRefract = -1
    private var locRim = -1
    private var locMag = -1
    private var locChroma = -1
    private var locScrim = -1
    private var locCount = -1
    private var locTiles = -1
    private var locRadii = -1
    private var locOpacity = -1
    private var locPos = -1
    private var locBlurSrc = -1
    private var locBlurStep = -1
    private var locBlurTexSize = -1

    /**
     * 单帧同步快速通道：UI 线程只等当前帧的 GL 折射结果，绝不返回滞后帧。
     *
     * 异步双缓冲虽让 Draw 不等 glReadPixels，但滚动时发布的 Result 始终滞后 1~3 帧
     * 且在 0/1/2 帧间波动，导致玻璃内采样壁纸上下震动、高光叠加层与折射层错帧，
     * GL 完成后的 notifyGeometryChanged 又插入额外重绘。改单帧同步后每帧几何
     * 严格一致、无震动、无异步重绘通知；输出倍率 0.68x 保证边缘锐度，
     * 由 AABB 粗剔除、回读直写与 200k 像素上限控制同步开销。
     */
    @Volatile private var publishedSig = Long.MIN_VALUE
    @Volatile private var publishedResult: Result? = null

    /** 输出位图轮转池：异步提交后 HWUI 可能仍持有前一帧位图引用，绝不原地覆写正在使用的那块。 */
    private class Slot(var bitmap: Bitmap, var w: Int, var h: Int, var age: Long)
    private val slots = ArrayList<Slot>(6)
    private var slotSeq = 0L

    private fun nextSlot(w: Int, h: Int): Bitmap {
        // 优先复用同尺寸且最老的槽位；4 块轮转足以隔开 HWUI 的延迟回放
        var best: Slot? = null
        for (s in slots) {
            if (s.w != w || s.h != h || s.bitmap.isRecycled) continue
            if (best == null || s.age < best.age) best = s
        }
        if (best != null) {
            best.age = ++slotSeq
            return best.bitmap
        }
        val slot = Slot(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888), w, h, ++slotSeq)
        slots.add(slot)
        if (slots.size > 6) {
            // 只移除最老槽位，且绝不 recycle：已发布位图可能被 HWUI 纹理缓存引用
            var oldest = 0
            for (i in 1 until slots.size) if (slots[i].age < slots[oldest].age) oldest = i
            slots.removeAt(oldest)
        }
        return slot.bitmap
    }

    /** 复用的回读缓冲，避免每帧分配 DirectByteBuffer 与 IntArray。 */
    private var readBuf: ByteBuffer? = null
    private var flipInts: IntArray? = null

    private fun signature(
        frame: QSLiquidGlassBackdrop.Frame,
        cvOriginX: Float, cvOriginY: Float,
        bboxLocalX: Float, bboxLocalY: Float,
        bboxWidth: Float, bboxHeight: Float,
        tiles: List<Tile>,
        look: QSLiquidGlassLook,
    ): Long {
        var sig = frame.frameId xor frame.bitmap.width.toLong() xor (frame.bitmap.height.toLong() shl 16)
        sig = sig * 31L + frame.scrimColor.toLong()
        sig = sig * 31L + frame.blurRadius.toLong()
        sig = sig * 31L + (if (look.blur) 1L else 0L)
        fun mix(v: Float) { sig = sig * 31L + v.toBits() }
        mix(cvOriginX); mix(cvOriginY)
        mix(bboxLocalX); mix(bboxLocalY); mix(bboxWidth); mix(bboxHeight)
        mix(look.refract.toFloat()); mix(look.rim.toFloat())
        mix(look.mag.toFloat()); mix(look.chroma.toFloat())
        for (t in tiles) {
            mix(t.screenX); mix(t.screenY); mix(t.width); mix(t.height)
            mix(t.radius); mix(t.radiusBottom); mix(t.alpha)
        }
        return sig
    }

    /** 提交当前帧到 GL 线程并等待本帧结果；几何/帧/参数未变时直接复用上次位图。 */
    fun render(
        frame: QSLiquidGlassBackdrop.Frame,
        cvOriginX: Float,
        cvOriginY: Float,
        bboxLocalX: Float,
        bboxLocalY: Float,
        bboxWidth: Float,
        bboxHeight: Float,
        tiles: List<Tile>,
        look: QSLiquidGlassLook,
    ): Result? {
        if (tiles.isEmpty() || tiles.size > MAX_TILES) return null
        val sig = signature(frame, cvOriginX, cvOriginY, bboxLocalX, bboxLocalY, bboxWidth, bboxHeight, tiles, look)
        val pub = publishedResult
        if (sig == publishedSig && pub != null) return pub

        // GL 线程仍在算上一帧时不再入队：排队等待 = 上一帧剩余耗时 + 本帧耗时，
        // 必然撑爆主线程的同步等待窗口。本帧直接返回 null 走 CPU 当前帧回退，
        // 既零主线程阻塞，也绝不返回滞后帧（避免滚动时采样壁纸上下震动）。
        if (!glBusy.compareAndSet(false, true)) return null

        val req = Request(
            sig, frame, cvOriginX, cvOriginY,
            bboxLocalX, bboxLocalY, bboxWidth, bboxHeight, tiles, look,
        )
        val firstInit = !initialized
        val start = android.os.SystemClock.uptimeMillis()
        val done = CountDownLatch(1)
        var result: Result? = null
        var failure = ""
        renderQueued.set(true)
        glHandler.post {
            try {
                if (!ensureEgl()) failure = initError
                else result = renderLocked(req, start)
            } catch (t: Throwable) {
                failure = t.toString()
            } finally {
                renderQueued.set(false)
                glBusy.set(false)
                done.countDown()
            }
        }
        // 首次渲染含 EGL 配置 + shader 编译，冷启动可超过 120ms；之后单帧正常 <30ms
        val waitMs = if (firstInit) 400L else 150L
        val ok = QSGlassCounters.trace("NevisGlass/UIAwait") {
            try {
                done.await(waitMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                false
            }
        }
        if (!ok) {
            QSGlassCounters.gpuTimeout.incrementAndGet()
            QSLiquidGlassBackdrop.diagLog(
                "event=qs_glass_gpu result=timeout first=$firstInit cfg=$initCfg " +
                    "waited=$waitMs elapsed=${android.os.SystemClock.uptimeMillis() - start}",
            )
            publishedSig = Long.MIN_VALUE
            return null
        }
        if (result != null) {
            publishedSig = sig
            publishedResult = result
        } else if (failure.isNotEmpty()) {
            QSLiquidGlassBackdrop.diagLog("event=qs_glass_gpu result=fail err=$failure")
            publishedSig = Long.MIN_VALUE
            publishedResult = null
        }
        return result
    }

    private fun ensureEgl(): Boolean {
        if (initialized) return true
        if (initError.isNotEmpty()) return false
        fun fail(msg: String): Boolean {
            initError = msg
            QSLiquidGlassBackdrop.diagLog("event=qs_glass_gpu result=init_fail err=$msg")
            return false
        }
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return fail("no display")
        val ver = IntArray(2)
        if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) return fail("eglInitialize")
        // 真机（OnyxUI 11）对 ES3 + RGBA8888 + pbuffer 的严格组合可能返回 0 个配置，
        // 逐级放宽到 ES2 / 默认配置，避免 GPU 路径不可用而长期回退 CPU
        val attempts = listOf(
            "es3_rgba_pbuffer" to intArrayOf(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE,
            ),
            "es3_rgb_pbuffer" to intArrayOf(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_NONE,
            ),
            "es3_min" to intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_NONE,
            ),
            "es2_rgba_pbuffer" to intArrayOf(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE,
            ),
            "es2_min" to intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE,
            ),
            "any" to intArrayOf(EGL14.EGL_NONE),
        )
        var chosenConfig: EGLConfig? = null
        var chosenName = ""
        val tried = StringBuilder()
        for ((name, attrs) in attempts) {
            val configs = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            val ok = EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) && n[0] > 0
            tried.append("$name=${n[0]} ")
            if (ok) { chosenConfig = configs[0]; chosenName = name; break }
        }
        QSLiquidGlassBackdrop.diagInfo { "event=qs_glass_gpu result=config cfg=$chosenName tried=$tried" }
        val cfg = chosenConfig ?: return fail("eglChooseConfig all: $tried")

        for (v in intArrayOf(3, 2)) {
            context = EGL14.eglCreateContext(
                display, cfg, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, v, EGL14.EGL_NONE), 0,
            )
            if (context != EGL14.EGL_NO_CONTEXT) break
        }
        if (context == EGL14.EGL_NO_CONTEXT) return fail("eglCreateContext")
        surface = EGL14.eglCreatePbufferSurface(
            display, cfg,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        if (surface == EGL14.EGL_NO_SURFACE) {
            surface = EGL14.EGL_NO_SURFACE
        }
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
            if (surface != EGL14.EGL_NO_SURFACE) {
                surface = EGL14.EGL_NO_SURFACE
                if (!EGL14.eglMakeCurrent(display, surface, surface, context))
                    return fail("eglMakeCurrent")
            } else return fail("eglMakeCurrent")
        }

        val vs = compile(GLES20.GL_VERTEX_SHADER, vertexShader)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragmentShader)
        val bfs = compile(GLES20.GL_FRAGMENT_SHADER, blurFragmentShader)
        if (vs == 0 || fs == 0 || bfs == 0) return fail("shader compile")
        program = GLES20.glCreateProgram()
        GLES20.glBindAttribLocation(program, 0, "aPos")
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) return fail("link: ${GLES20.glGetProgramInfoLog(program)}")

        blurProgram = GLES20.glCreateProgram()
        GLES20.glBindAttribLocation(blurProgram, 0, "aPos")
        GLES20.glAttachShader(blurProgram, vs)
        GLES20.glAttachShader(blurProgram, bfs)
        GLES20.glLinkProgram(blurProgram)
        GLES20.glGetProgramiv(blurProgram, GLES20.GL_LINK_STATUS, linked, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        GLES20.glDeleteShader(bfs)
        if (linked[0] == 0) return fail("blur link: ${GLES20.glGetProgramInfoLog(blurProgram)}")
        GLES20.glUseProgram(program)

        locBlurSrc = GLES20.glGetUniformLocation(blurProgram, "uSrc")
        locBlurStep = GLES20.glGetUniformLocation(blurProgram, "uStep")
        locBlurTexSize = GLES20.glGetUniformLocation(blurProgram, "uTexSize")
        locBackdrop = GLES20.glGetUniformLocation(program, "uBackdrop")
        locScreenSize = GLES20.glGetUniformLocation(program, "uScreenSize")
        locBackdropSize = GLES20.glGetUniformLocation(program, "uBackdropSize")
        locCvOrigin = GLES20.glGetUniformLocation(program, "uCvOrigin")
        locBboxLocal = GLES20.glGetUniformLocation(program, "uBboxLocal")
        locOutW = GLES20.glGetUniformLocation(program, "uOutW")
        locOutH = GLES20.glGetUniformLocation(program, "uOutH")
        locOutScale = GLES20.glGetUniformLocation(program, "uOutScale")
        locRefract = GLES20.glGetUniformLocation(program, "uRefract")
        locRim = GLES20.glGetUniformLocation(program, "uRim")
        locMag = GLES20.glGetUniformLocation(program, "uMag")
        locChroma = GLES20.glGetUniformLocation(program, "uChroma")
        locScrim = GLES20.glGetUniformLocation(program, "uScrim")
        locCount = GLES20.glGetUniformLocation(program, "uCount")
        locTiles = GLES20.glGetUniformLocation(program, "uTiles[0]")
        locRadii = GLES20.glGetUniformLocation(program, "uRadii[0]")
        locOpacity = GLES20.glGetUniformLocation(program, "uOpacity[0]")
        locPos = GLES20.glGetAttribLocation(program, "aPos")

        val vb = IntArray(1)
        GLES20.glGenBuffers(1, vb, 0)
        vbo = vb[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f).size * 4,
            ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0)
            },
            GLES20.GL_STATIC_DRAW,
        )
        GLES20.glEnableVertexAttribArray(locPos)
        GLES20.glVertexAttribPointer(locPos, 2, GLES20.GL_FLOAT, false, 0, 0)

        val tex = IntArray(4)
        GLES20.glGenTextures(4, tex, 0)
        bgTex = tex[0]; outTex = tex[1]; blurTexA = tex[2]; blurTexB = tex[3]
        for (t in tex) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        val fb = IntArray(3)
        GLES20.glGenFramebuffers(3, fb, 0)
        fbo = fb[0]; blurFboA = fb[1]; blurFboB = fb[2]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, outTex, 0,
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboA)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, blurTexA, 0,
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboB)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, blurTexB, 0,
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        initialized = true
        initCfg = chosenName
        QSLiquidGlassBackdrop.diagInfo {
            "event=qs_glass_gpu result=init_ok cfg=$chosenName gl=${GLES20.glGetString(GLES20.GL_VERSION)}"
        }
        return true
    }

    private fun compile(type: Int, source: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, source)
        GLES20.glCompileShader(id)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            QSLiquidGlassBackdrop.diagLog(
                "event=qs_glass_gpu result=shader_fail type=$type err=${GLES20.glGetShaderInfoLog(id)}",
            )
            GLES20.glDeleteShader(id)
            return 0
        }
        return id
    }

    /**
     * 背景上传 + 两趟可分离 9-tap 高斯模糊的幂等实现，只在 GL 线程调用。
     * 抓帧 worker 通过 [preupload] 提前完成；主线程 [renderLocked] 命中 (frameId, blurRadius)
     * 后直接跳过，当前帧同步区只剩折射提交与回读，不改变任何采样公式或输出尺寸。
     */
    private fun prepareBackgroundLocked(
        frame: QSLiquidGlassBackdrop.Frame,
        blurEnabled: Boolean,
    ) {
        val bw = frame.bitmap.width
        val bh = frame.bitmap.height
        if (bw < 2 || bh < 2 || frame.bitmap.isRecycled) return
        val fid = frame.frameId

        // 同尺寸/格式首次分配 bgTex，之后用 texSubImage2D 只更新 texel，
        // 减少纹理存储重定义机会（不消除上传字节与驱动同步）。
        if (uploadedFrameId != fid || bgTexW != bw || bgTexH != bh) {
            QSGlassCounters.trace("NevisGlass/Upload") {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTex)
                if (bgTexW == bw && bgTexH == bh) {
                    android.opengl.GLUtils.texSubImage2D(
                        GLES20.GL_TEXTURE_2D, 0, 0, 0, frame.bitmap,
                    )
                } else {
                    android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, frame.bitmap, 0)
                    bgTexW = bw; bgTexH = bh
                }
            }
            uploadedFrameId = fid
            blurredSig = Long.MIN_VALUE
        }

        // 模糊 pass 与 bgTex 保持同分辨率：高模糊半径下额外降采样会产生明显像素感，
        // 已按真机反馈去除降采样计算；无模糊时仍完全跳过 blur pass。
        if (!blurEnabled || frame.blurRadius <= 0) {
            // 关闭模糊时清掉版本，保证下次开启必须重算，绝不复用陈旧模糊纹理
            blurredSig = Long.MIN_VALUE
            return
        }
        if (blurTexW != bw || blurTexH != bh) {
            for (t in intArrayOf(blurTexA, blurTexB)) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, bw, bh, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
                )
            }
            blurTexW = bw; blurTexH = bh
            blurredSig = Long.MIN_VALUE
        }
        val blurKey = fid * 31L + frame.blurRadius.toLong()
        if (blurredSig == blurKey) return
        QSGlassCounters.trace("NevisGlass/Blur") {
            val stepTexels = frame.blurRadius * 0.55f
            GLES20.glUseProgram(blurProgram)
            GLES20.glUniform1i(locBlurSrc, 0)
            GLES20.glUniform2f(locBlurTexSize, bw.toFloat(), bh.toFloat())
            GLES20.glViewport(0, 0, bw, bh)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            // Pass 1：水平模糊 bgTex -> blurTexA
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboA)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTex)
            GLES20.glUniform2f(locBlurStep, stepTexels / bw, 0f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            // Pass 2：垂直模糊 blurTexA -> blurTexB
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboB)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blurTexA)
            GLES20.glUniform2f(locBlurStep, 0f, stepTexels / bh)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
        blurredSig = blurKey
    }

    private fun renderLocked(
        req: Request,
        startMs: Long,
    ): Result? {
        val frame = req.frame
        val bw = frame.bitmap.width
        val bh = frame.bitmap.height
        if (bw < 2 || bh < 2 || frame.bitmap.isRecycled) return null

        val blurEnabled = req.look.blur && frame.blurRadius > 0
        prepareBackgroundLocked(frame, blurEnabled)

        // 0.68x 输出：1 输出像素 ≈ 1.47 屏幕像素，配合 1 输出像素宽的精确 AA，
        // 折射轮廓边缘接近原生锐度；像素量仍受 MAX_OUTPUT_PIXELS 封顶，
        // 且单帧同步等待配合 AABB 粗剔除 / 回读直写控制在帧预算内
        var scale = 0.68f
        val area = req.bboxWidth * req.bboxHeight * scale * scale
        if (area > MAX_OUTPUT_PIXELS) {
            scale *= kotlin.math.sqrt(MAX_OUTPUT_PIXELS.toFloat() / area)
        }
        val ow = max(2, (req.bboxWidth * scale).toInt())
        val oh = max(2, (req.bboxHeight * scale).toInt())
        val scaleX = ow / req.bboxWidth
        val scaleY = oh / req.bboxHeight
        QSGlassCounters.trace("NevisGlass/RefractSubmit") {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outTex)
            if (ow != outW || oh != outH) {
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, ow, oh, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
                )
                outW = ow; outH = oh
            }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
            GLES20.glViewport(0, 0, ow, oh)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (blurEnabled) blurTexB else bgTex)
            GLES20.glUniform1i(locBackdrop, 0)
            val sc = frame.scrimColor
            GLES20.glUniform4f(
                locScrim,
                Color.red(sc) / 255f, Color.green(sc) / 255f, Color.blue(sc) / 255f,
                Color.alpha(sc) / 255f,
            )
            GLES20.glUniform2f(locScreenSize, frame.screenWidth.toFloat(), frame.screenHeight.toFloat())
            GLES20.glUniform2f(locBackdropSize, bw.toFloat(), bh.toFloat())
            GLES20.glUniform2f(locCvOrigin, req.cvOriginX, req.cvOriginY)
            GLES20.glUniform2f(locBboxLocal, req.bboxLocalX, req.bboxLocalY)
            GLES20.glUniform1f(locOutW, ow.toFloat())
            GLES20.glUniform1f(locOutH, oh.toFloat())
            GLES20.glUniform2f(locOutScale, scaleX, scaleY)
            GLES20.glUniform1f(locRefract, req.look.refract / 100f)
            GLES20.glUniform1f(locRim, req.look.rim / 100f)
            GLES20.glUniform1f(locMag, req.look.mag / 100f)
            GLES20.glUniform1f(locChroma, req.look.chroma / 100f)
            GLES20.glUniform1i(locCount, req.tiles.size)
            for (i in req.tiles.indices) {
                val t = req.tiles[i]
                tileUniform[i * 4] = t.screenX
                tileUniform[i * 4 + 1] = t.screenY
                tileUniform[i * 4 + 2] = t.width
                tileUniform[i * 4 + 3] = t.height
                val lim = min(t.width, t.height) * 0.5f
                radiusUniform[i * 2] = min(t.radius, lim)
                radiusUniform[i * 2 + 1] = min(t.radiusBottom, lim)
                opacityUniform[i] = t.alpha
            }
            GLES20.glUniform4fv(locTiles, req.tiles.size, tileUniform, 0)
            GLES20.glUniform2fv(locRadii, req.tiles.size, radiusUniform, 0)
            GLES20.glUniform1fv(locOpacity, req.tiles.size, opacityUniform, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        val needed = ow * oh * 4
        var read = readBuf
        if (read == null || read.capacity() < needed) {
            read = ByteBuffer.allocateDirect(needed).order(ByteOrder.nativeOrder())
            readBuf = read
        }
        QSGlassCounters.trace("NevisGlass/ReadPixels") {
            read.position(0)
            GLES20.glReadPixels(0, 0, ow, oh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, read)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        }
        // glGetError 会强制 GPU pipeline flush；仅每 60 帧抽查一次
        if (slotSeq % 60L == 0L) {
            val err = GLES20.glGetError()
            if (err != GLES20.GL_NO_ERROR) {
                QSLiquidGlassBackdrop.diagLog("event=qs_glass_gpu result=gl_error err=$err")
                return null
            }
        }

        // shader 输出 BGRA，小端 Int32 即 ARGB_8888；
        // 直接从 IntBuffer 按行倒序读入目标数组，省去中间 raw 数组与整图 arraycopy 翻转
        val bmp = QSGlassCounters.trace("NevisGlass/BitmapWrite") {
            read.position(0)
            val n = ow * oh
            val slot = nextSlot(ow, oh)
            val outPx = flipInts?.let { if (it.size >= n) it else IntArray(n).also { arr -> flipInts = arr } }
                ?: IntArray(n).also { flipInts = it }
            // shader 的 outPx.y = gl_FragCoord.y - 1.0 与顺序读回像素等价：
            // 一次 IntBuffer.get 替代 oh 次按行倒序 get，减少 CPU 读回开销
            read.asIntBuffer().get(outPx, 0, n)
            slot.setPixels(outPx, 0, ow, 0, 0, ow, oh)
            slot
        }
        return Result(bmp, req.bboxLocalX, req.bboxLocalY, req.bboxWidth, req.bboxHeight,
            scaleX, req.tiles.size, android.os.SystemClock.uptimeMillis() - startMs)
    }

    /** 主动释放 EGL 资源（热重载 / 模块卸载时调用）。 */
    fun dispose() {
        glHandler.post {
            runCatching {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                    EGL14.eglReleaseThread()
                    // 绝不可 eglTerminate(display)：display 来自 EGL_DEFAULT_DISPLAY，
                    // 与 SystemUI 的 HWUI RenderThread 共用同一个 EGLDisplay。
                    // terminate 会把整个进程的 EGL 状态销毁，RenderThread 下一次
                    // eglMakeCurrent 触发 PowerVR 驱动
                    // "FORTIFY: pthread_mutex_lock called on a destroyed mutex" SIGABRT
                    //（tombstone_10/11/12 三起 SystemUI RenderThread 崩溃即此类）。
                }
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            surface = EGL14.EGL_NO_SURFACE
            initialized = false
            initError = ""
            uploadedFrameId = -1L
            blurredSig = Long.MIN_VALUE
            bgTexW = 0; bgTexH = 0
            blurTexW = 0; blurTexH = 0
            publishedSig = Long.MIN_VALUE
            publishedResult = null
            readBuf = null; flipInts = null
            outW = 0; outH = 0
            slots.clear()
        }
    }
}

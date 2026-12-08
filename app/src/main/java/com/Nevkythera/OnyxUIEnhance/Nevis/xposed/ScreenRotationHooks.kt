package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.Context
import android.content.res.Resources
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.Interpolator
import android.view.animation.LinearInterpolator
import android.view.animation.RotateAnimation
import android.view.animation.ScaleAnimation
import android.view.animation.TranslateAnimation
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/**
 * 「自定义旋转动画」——整屏旋转（framework ScreenRotationAnimation）侧实现。
 *
 * ## hook 落点：AnimationUtils.loadAnimation(Context, int)
 * A11 OnyxUI 反编译实证：ScreenRotationAnimation.startAnimation 的三条 packed-switch 分支，
 * 根据 DisplayContent.deltaRotation 加载 screen_rotate_±90/180/0 的 enter/exit 两条 AnimationSet：
 *  - delta=+90 : exit=0x10a0095(plus_90_exit),  enter=0x10a0094(plus_90_enter)
 *  - delta=-90 : exit=0x10a0093(minus_90_exit), enter=0x10a0092(minus_90_enter)
 *  - delta=180 : exit=0x10a008c(180_exit),      enter=0x10a008b(180_enter)
 *  - delta=0   : exit=0x10a008a(0_exit),        enter=0x10a0089(0_enter)
 * 另 mRotateAlphaAnimation=0x10a008e(screen_rotate_alpha)。三段式 start 与 finish 缩放资源
 * 在本版 controller 中并未被 load（startDisplayRotation 直接用 mRotateEnterAnimation），故不纳入。
 * 因此 hook 这一个静态加载点即可覆盖默认旋转路径；注入自定义资源路径同样经过此处。
 *
 * ## 作用域
 * 仅屏幕方向变化的旋转资源（下方白名单）。跨 Task 窗口跳转由未来「自定义跳转动画」负责；
 * 跨 Activity 转场(transit 6/7)由 [ActivityTransitionAnimHooks] 负责，本 hook 都不碰。
 *
 * ## 新配置结构（90/180 × enter/exit）
 * 4 段参数，与 deltaRotation 判定天然对齐：
 *  - 90°进入层(raS90E_*)：新方向显示层，原生 from=±90→to=0；起点可调(位移/缩放/旋转/淡变)→回正原生。
 *  - 90°退出层(raS90X_*)：旧截图层，原生 from=0→to=∓90；回正原生→落点可调。
 *  - 180°进入层(raS180E_*) / 180°退出层(raS180X_*)：同上，作用于 180° 两条。
 * 0°(纯淡变)与 jump/xfade exit 归入 90° 对应层，仅做淡变/位移/缩放，无旋转。
 *
 * ## 旋转角：绝对值 + 符号跟随系统方向（已移除「系统默认叠加」）
 * 用户配置的 rotate 就是**最终旋转角度**（度），不再叠加到系统原生的 ±90/±180 上。
 * 正值=跟随系统判定方向、负值=反向：叠加时乘原生非零端符号（enter=sign(nativeFrom)、
 * exit=sign(nativeTo)），故 +90 与 -90、+180 与 -180 用同一个正值即表达「同向旋转」。
 * 原生角度仅用来取方向符号，不再进入 from/to；另一端仍固定回正 0°，保证动画态↔正常态连贯。
 *
 * ## 安全边界
 * - 总开关默认关时整轮放行原生；总开关打开后 preset=0(大风车)/1(缩放) 都是真实模板，直接套用数值；
 * - 只替换白名单 resId，其它 loadAnimation 原样返回；恒先 chain.proceed() 拿原生，异常回退原生。
 */
object ScreenRotationHooks {

    private const val TAG = "Nevis.ScrRot"

    /** 进入层资源（新方向显示层/主角）：delta=±90/180/0 的 enter + alpha。 */
    private val ENTER_IDS = setOf(
        0x10a0094, // screen_rotate_plus_90_enter
        0x10a0092, // screen_rotate_minus_90_enter
        0x10a008b, // screen_rotate_180_enter
        0x10a0089, // screen_rotate_0_enter (纯淡变)
        0x10a008e, // screen_rotate_alpha (纯 alpha)
    )
    /** 退出层资源（旧截图层/视差）：delta=±90/180/0 的 exit + jump/xfade exit。 */
    private val EXIT_IDS = setOf(
        0x10a0095, // screen_rotate_plus_90_exit
        0x10a0093, // screen_rotate_minus_90_exit
        0x10a008c, // screen_rotate_180_exit
        0x10a008a, // screen_rotate_0_exit
        0x10a0087, // rotation_animation_jump_exit
        0x10a0088, // rotation_animation_xfade_exit
    )
    /** 180° 专属资源；其余白名单均为 90°（含 0°/jump/xfade，按 90° 段处理）。 */
    private val DEG180_IDS = setOf(0x10a008b, 0x10a008c)
    private val ROTATION_IDS = ENTER_IDS + EXIT_IDS

    @Volatile private var installed = false

    fun install(module: XposedModule, cl: ClassLoader) {
        if (installed) return
        runCatching {
            val cls = cl.loadClass("android.view.animation.AnimationUtils")
            val target = cls.declaredMethods.firstOrNull {
                it.name == "loadAnimation" &&
                    it.parameterTypes.size == 2 &&
                    it.parameterTypes[0] == Context::class.java &&
                    it.parameterTypes[1] == Integer.TYPE &&
                    it.returnType.name == "android.view.animation.Animation"
            } ?: throw IllegalStateException("AnimationUtils#loadAnimation(Context,int) not found")
            target.isAccessible = true
            module.hook(target)
                .setId("nevis_screen_rotation")
                .setPriority(0x30)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain -> handle(module, chain) }
            installed = true
            NevisLog.i(TAG, "event=scr_rot_install result=ok")
        }.onFailure {
            NevisLog.e(TAG, "event=scr_rot_install result=fail", it)
        }
    }

    private fun readBool(module: XposedModule, key: String, def: Boolean): Boolean {
        if (HookConfigCache.contains(key)) return HookConfigCache.getBoolean(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getBoolean(key, def)
        }.getOrDefault(def)
    }

    private fun readInt(module: XposedModule, key: String, def: Int): Int {
        if (HookConfigCache.contains(key)) return HookConfigCache.getInt(key, def)
        return runCatching {
            module.getRemotePreferences(NevisConfig.PREFS_NAME).getInt(key, def)
        }.getOrDefault(def)
    }

    private fun switchOn(module: XposedModule): Boolean =
        readBool(module, NevisConfig.KEY_MASTER_SWITCH, true) &&
            readBool(module, NevisConfig.KEY_CUSTOM_ROTATION_ANIM, false)

    // ------------------------------------------------------------ 拦截主体

    private fun handle(module: XposedModule, chain: XposedInterface.Chain): Any? {
        val args = chain.getArgs()
        val resId = (args.getOrNull(1) as? Number)?.toInt()
        if (resId == null || resId !in ROTATION_IDS) return chain.proceed()
        val native = chain.proceed()
        return try {
            if (!switchOn(module)) return native
            // 预设 0=大风车（默认槽位）、1=缩放（0.4.76 更新），均为真实模板：总开关一开就套用数值。
            // 旧版「preset==0 && !customized 放行原生」已废弃——该槽位已填入大风车模板，放行会让模板失效。
            val enter = resId in ENTER_IDS
            val deg180 = resId in DEG180_IDS
            buildRotationAnimation(module, native, resId, enter, deg180)
        } catch (t: Throwable) {
            NevisLog.w(TAG, "event=scr_rot result=fail err=${t.javaClass.simpleName}")
            native
        }
    }

    /**
     * 从系统原生 Animation 读出真实旋转 from/to，再叠加自定义参数。
     *
     * 原生 screen_rotate_*_enter/exit 是一组 AnimationSet（RotateAnimation + AlphaAnimation），
     * Rotate 的 from/to 已由 framework deltaRotation 判定方向。我们遍历拿到 RotateAnimation 的
     * from/to 作为基准：
     *  - 进入层：rotFrom = nativeFrom + off*sign(nativeFrom)，rotTo = nativeTo(=0)；
     *  - 退出层：rotFrom = nativeFrom(=0)，rotTo = nativeTo + off*sign(nativeTo)。
     * 位移/缩放/淡变按「进入层起点可调→回正 / 退出层回正→落点可调」重建，各用本段曲线插值器。
     */
    private fun buildRotationAnimation(
        module: XposedModule,
        native: Any?,
        resId: Int,
        enter: Boolean,
        deg180: Boolean,
    ): Animation {
        val (screenW, screenH) = currentScreenPx()

        // 读系统原生 Rotate 的 from/to（符号跟随的基准方向）。
        var nativeFrom = 0f
        var nativeTo = 0f
        if (native is AnimationSet) {
            for (child in native.animations) {
                if (child is RotateAnimation) {
                    nativeFrom = rotateDegrees(child, true)
                    nativeTo = rotateDegrees(child, false)
                    break
                }
            }
        } else if (native is RotateAnimation) {
            nativeFrom = rotateDegrees(native, true)
            nativeTo = rotateDegrees(native, false)
        }

        // ---- 本段的 11 个 key（按度数 + 层选前缀）----
        val seg = if (deg180) {
            if (enter) "S180E" else "S180X"
        } else {
            if (enter) "S90E" else "S90X"
        }
        // seg ∈ {S90E,S90X,S180E,S180X}、item ∈ {FROM_X,...,DUR} 与 NevisConfig.KEY_RA_* 严格同构：
        // "ra_" + seg.lowercase() + "_" + item.lowercase() → 真实偏好键（如 ra_s90e_dur）。
        fun k(item: String) = "ra_" + seg.lowercase() + "_" + item.lowercase()
        fun read(item: String, def: Int) = readInt(module, k(item), def)

        // 旋转锚点：按段（S90E/S90X/S180E/S180X）各自独立，进入/退出不再共用。
        // 与其余 11 个 key 同构：ra_<seg>_pivot_x / _y，直接复用 k()/read()。
        // 锚点 = 相对自身中心的倍率偏移：0 = 中心(0.5)，±100 = ±1 倍自身宽/高；
        // 调节范围 ±3x（±300），与 RELATIVE_TO_SELF 的 pivot 换算：pivot = 0.5 + offset/100。
        // 旋转与缩放共用本段锚点；位移仍按屏幕倍率独立计算。
        // 兜底默认 = 大风车模板（prefs 尚未写入时也能出效果）：锚点卡片右侧中部 (110%,0%)、曲线 (5,50)→(20,100)、
        // 时长 90 段 500ms / 180 段 600ms；与 ConfigStore.raPresetValues(0) 严格一致（pivotY 对齐 0.4.75 导出模板）。
        val pivotX = 0.5f + read("PIVOT_X", 110).coerceIn(-300, 300) / 100f
        val pivotY = 0.5f + read("PIVOT_Y", 0).coerceIn(-300, 300) / 100f

        val bx1 = read("BX1", 5)
        val by1 = read("BY1", 50)
        val bx2 = read("BX2", 20)
        val by2 = read("BY2", 100)
        val duration = read("DUR", if (deg180) 600 else 500).coerceIn(1, 2000).toLong()
        val motion = EasingCurve.interpolator(by1, by2, bx1, bx2)

        // 精细调节（5 路解藕）：前缀与本段 seg 同构小写，如 ra_s90e / ra_s180x。
        // 总体模式（默认）下 resolved.isFine=false，全部 FineCurve.style 都回退到上面的
        // duration + motion（/ 淡变回退 LinearInterpolator + fadeMs），行为与旧版逐字节一致。
        val fc = FineCurve.resolve({ kk, d -> readInt(module, kk, d) }, "ra_" + seg.lowercase(), duration.toInt())

        val set = AnimationSet(false)
        // ★ v0.4.77 关键修复：绝不调用 AnimationSet#setDuration()。
        //   AOSP AnimationSet.setDuration() 会打上 PROPERTY_DURATION_MASK，播放前
        //   propagateProperties() 据此把【每个】子动画的 duration 强制覆盖成 set 的 duration。
        //   alpha 淡变单独算出的 fadeMs（= 不透明度播放速度/淡变时长占比）因此被吞掉 ——
        //   正是「总体调节下不透明度播放速度怎么调都没反应」的根因。
        //   位移/缩放/旋转恰好都用 duration（与 set 一致）故看似正常，唯独淡变失效。
        //   改法：子动画各带自身时长，AnimationSet 自动取最大者作总时长；再加一条恒等
        //   「时长锚点」子动画撑住总时长（精细模式各路 rate<100 时也不会提前结束）。
        set.setFillEnabled(true)
        set.fillBefore = true
        set.fillAfter = true
        val totalDurMs = if (fc.isFine) fc.totalDurMs else duration
        val durationAnchor = AlphaAnimation(1f, 1f) // alpha 1→1：不改任何变换
        durationAnchor.duration = totalDurMs
        durationAnchor.setFillEnabled(true)
        durationAnchor.fillBefore = true
        durationAnchor.fillAfter = true
        set.addAnimation(durationAnchor) // 首个 add = 矩阵复合最内层，恒等无副作用

        // ---- 旋转：配置值即最终绝对角度 × 系统方向符号（不再叠加系统默认角度）----
        val configuredAngle = read("ROTATE", if (deg180) 180 else 90).coerceIn(-180, 180).toFloat()
        // 原生非零端只用于判定方向符号（正值跟随系统方向、负值反向）；不再把原生 ±90/±180
        // 叠加进结果——配置多少度就转多少度，另一端固定回正 0°。
        // enter 取 sign(nativeFrom)、exit 取 sign(nativeTo)；都为 0（纯淡变）则不旋转。
        val nativeEdge = if (enter) nativeFrom else nativeTo
        val dirSign = when {
            nativeEdge > 0f -> 1f
            nativeEdge < 0f -> -1f
            else -> 0f
        }
        val effectiveAngle = configuredAngle * dirSign
        val rotFrom: Float
        val rotTo: Float
        if (enter) {
            rotFrom = effectiveAngle
            rotTo = 0f
        } else {
            rotFrom = 0f
            rotTo = effectiveAngle
        }
        // 纯淡变资源(0_enter/exit、alpha、jump/xfade)没有原生旋转方向，只有配置了角度才补旋转。
        if (effectiveAngle != 0f) {
            val rotate = RotateAnimation(
                rotFrom, rotTo,
                Animation.RELATIVE_TO_SELF, pivotX,
                Animation.RELATIVE_TO_SELF, pivotY,
            )
            style(rotate, duration, motion, fc, FineCurve.DIM_ROT)
            set.addAnimation(rotate)
        }

        // ---- 缩放：进入层 scale→1 / 退出层 1→scale ----
        val scalePct = read("SCALE", 100).coerceIn(30, 200) / 100f
        val scaleFrom = if (enter) scalePct else 1f
        val scaleTo = if (enter) 1f else scalePct
        if (scaleFrom != 1f || scaleTo != 1f) {
            val scale = ScaleAnimation(
                scaleFrom, scaleTo, scaleFrom, scaleTo,
                Animation.RELATIVE_TO_SELF, pivotX,
                Animation.RELATIVE_TO_SELF, pivotY,
            )
            style(scale, duration, motion, fc, FineCurve.DIM_SCALE)
            set.addAnimation(scale)
        }

        // ---- 淡变端点 + 倍率时长：进入层 alpha→1 / 退出层 1→alpha ----
        val alphaPct = read("ALPHA", 0).coerceIn(0, 100) / 100f
        val alphaFrom = if (enter) alphaPct else 1f
        val alphaTo = if (enter) 1f else alphaPct
        val fadeRatio = read("FADE", 100).coerceIn(1, 100)
        val fadeMs = (duration * fadeRatio / 100f).toLong().coerceIn(1L, 5000L)
        if (alphaFrom != 1f || alphaTo != 1f) {
            val alpha = AlphaAnimation(alphaFrom, alphaTo)
            style(alpha, fadeMs, LinearInterpolator(), fc, FineCurve.DIM_ALPHA)
            set.addAnimation(alpha)
        }

        // 诊断日志门控跟随「详细日志」（原独立 at_diag 开关已删除）。
        if (readBool(module, NevisConfig.KEY_VERBOSE_LOG, false)) {
            NevisLog.i(
                TAG,
                "event=scr_rot resId=0x${Integer.toHexString(resId)} seg=$seg " +
                    "native=($nativeFrom->$nativeTo) angle=$configuredAngle eff=$effectiveAngle " +
                    "pivot=($pivotX,$pivotY) dur=$duration fade=$fadeMs tot=$totalDurMs fine=${fc.isFine}",
            )
        }
        // ★ 动画添加顺序 = 矩阵复合层级：framework AnimationSet 倒序遍历 + Transformation.compose(preConcat)
        //   ⇒【最后 add 者最外层、最后作用于点】。translate 必须【最后】add，使复合矩阵 M = T·(S·R·A)：
        //   旋转/缩放绕锚点先作用、整体位移最后作用 → 位移把窗口连同锚点一起搬走。
        //   （v0.4.75 修正：旧注释误作「最早 add 者最后作用」，把 translate 放第一致锚点固定在屏幕中心。）
        // ---- 位移（最后 add，最外层整体平移）：屏幕倍率，进入层 from→0 / 退出层 0→to ----
        val fromXp = read("FROM_X", 0).coerceIn(-200, 200).toFloat()
        val fromYp = read("FROM_Y", 0).coerceIn(-200, 200).toFloat()
        val (tXp, tYp) = if (enter) 0f to 0f else fromXp to fromYp
        val (sXp, sYp) = if (enter) fromXp to fromYp else 0f to 0f
        if (sXp != 0f || sYp != 0f || tXp != 0f || tYp != 0f) {
            if (fc.isFine) {
                // 精细模式：位移 X / Y 各自一条曲线 + 速率 → 拆成两条单轴 TranslateAnimation，
                // 仍【最后】add（两者都最外层），锚点随窗口整体搬走的不变式保持不变。
                val fromPx = screenW * sXp / 100f
                val toPx = screenW * tXp / 100f
                if (sXp != 0f || tXp != 0f) {
                    val tx = TranslateAnimation(
                        Animation.ABSOLUTE, fromPx,
                        Animation.ABSOLUTE, toPx,
                        Animation.ABSOLUTE, 0f,
                        Animation.ABSOLUTE, 0f,
                    )
                    style(tx, duration, motion, fc, FineCurve.DIM_X)
                    set.addAnimation(tx)
                }
                val fromPy = screenH * sYp / 100f
                val toPy = screenH * tYp / 100f
                if (sYp != 0f || tYp != 0f) {
                    val ty = TranslateAnimation(
                        Animation.ABSOLUTE, 0f,
                        Animation.ABSOLUTE, 0f,
                        Animation.ABSOLUTE, fromPy,
                        Animation.ABSOLUTE, toPy,
                    )
                    style(ty, duration, motion, fc, FineCurve.DIM_Y)
                    set.addAnimation(ty)
                }
            } else {
                val translate = TranslateAnimation(
                    Animation.ABSOLUTE, screenW * sXp / 100f,
                    Animation.ABSOLUTE, screenW * tXp / 100f,
                    Animation.ABSOLUTE, screenH * sYp / 100f,
                    Animation.ABSOLUTE, screenH * tYp / 100f,
                )
                style(translate, duration, motion, fc, FineCurve.DIM_X)
                set.addAnimation(translate)
            }
        }

        return set
    }

    /** 读 RotateAnimation 的起始/结束角度（反射兼容各 compileSdk）。 */
    private fun rotateDegrees(anim: RotateAnimation, from: Boolean): Float {
        val getter = if (from) "getFromDegrees" else "getToDegrees"
        val field = if (from) "mFromDegrees" else "mToDegrees"
        return runCatching {
            anim.javaClass.getMethod(getter).invoke(anim) as Float
        }.getOrElse {
            runCatching {
                anim.javaClass.getDeclaredField(field).apply { isAccessible = true }.getFloat(anim)
            }.getOrDefault(0f)
        }
    }

    private fun currentScreenPx(): Pair<Int, Int> = runCatching {
        val m = Resources.getSystem().displayMetrics
        m.widthPixels to m.heightPixels
    }.getOrDefault(1080 to 1920)

    /**
     * 套用 (时长, 插值器)：精细模式走该维度自身曲线与速率，总体模式回退到旧参数。
     * 统一走 [FineCurve.style] 以保证 fill 语义与其余 4 个动画一致。
     */
    private fun style(
        a: Animation,
        duration: Long,
        interpolator: Interpolator,
        fc: FineCurve.Resolved,
        dim: String,
    ) {
        FineCurve.style(fc, a, dim, interpolator, duration)
    }
}

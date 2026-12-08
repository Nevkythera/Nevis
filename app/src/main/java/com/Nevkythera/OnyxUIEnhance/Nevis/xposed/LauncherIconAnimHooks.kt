package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.Interpolator
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import kotlin.math.abs

/**
 * Launcher3 【启动】过渡动画 —— X轴位移 / Y轴位移 / 窗口缩放 三条各自独立的贝塞尔曲线。
 *
 * ## 反编译实证（OnyxUI Home，QuickstepAppTransitionManagerImpl$6）
 *
 * 应用图标打开动画走 `$6`（MultiValueUpdateListener 子类），由 `mIconLaunchAnimator`
 * （ValueAnimator，ROM 固定 450ms）驱动，构造 6 个 FloatProp：
 * ```
 *   index 1 = mDx           ROM: AGGRESSIVE_EASE   （X轴位移）—— 本模块注入贝塞尔
 *   index 2 = mDy           ROM: AGGRESSIVE_EASE   （Y轴位移）—— 本模块注入贝塞尔
 *   index 3 = mScale        ROM: EXAGGERATED_EASE  （窗口缩放）—— 本模块注入贝塞尔
 *   index 4 = mIconAlpha    LINEAR            （图标淡入淡出，仅调速）
 *   index 5 = mCroppedSize  EXAGGERATED_EASE  （窗口裁切，仅调速）
 *   index 6 = mWindowRadius EXAGGERATED_EASE  （窗口圆角，仅调速）
 * ```
 *
 * ## 为什么用贝塞尔而不是「刚度/阻尼弹簧」
 *
 * 启动动画的曲线完全由 FloatProp 的 Interpolator 决定，而 ROM 原生插值器本身就是贝塞尔
 * （AGGRESSIVE_EASE = PathInterpolator(0.2,0,0,1)，EXAGGERATED_EASE = 两段 cubic Path）。
 * 之前的「刚度/阻尼 → 伪弹簧过冲插值器」是把物理参数硬映射成带过冲的分段曲线，导致
 * 「阻尼调多大都回弹」。现改为所见即所得的三次贝塞尔：[EasingCurve] 把初曲度/末曲度映射成
 * 控制点纵坐标并锁在 [0,1]，曲线数学上单调、无过冲、无回弹。
 *
 * ## 插值计算公式（MultiValueUpdateListener.onAnimationUpdate 实证）
 *
 * ```
 *   totalTime = animator.duration × animatedFraction
 *   t         = clamp((totalTime - delay) / prop.duration, 0, 1)
 *   iv        = interpolator.getInterpolation(t)      // 贝塞尔恒在 [0,1]
 *   value     = start + (end - start) × iv
 * ```
 * 替换 args[5] 插值器 = 改变曲线形状（270 起 x1/y1/x2/y2 四维控制点均可调）。
 *
 * ## ★ 270：每条曲线独立时长 + 总时长取 max
 *
 * 三组曲线（mDx/mDy/mScale）并行播放，各自时长卡（-1 跟随 / 1~2000ms）只改写自己的
 * `prop.duration`（跟随时不碰 ROM 注入值）；`installDuration` 把 animator 总时长设为三者
 * **最大值**，使 release 在真正播完后触发。全跟随时不改写任何时长，行为与未装模块一致。
 * 272：上限按设计要求从 5000ms 收紧到 2000ms，使整段动画不超过 system_server ~2000ms 超时。
 *
 * ## ★ 热重载
 *
 * hook 无条件安装、每次 intercept 内实时读 HookConfigCache/远程偏好；配置广播一到，
 * 下一次打开应用即读到新值生效，无需重启桌面。-1=跟随系统时注入 null 插值器、零时长改写，
 * 行为与未装模块一致。
 *
 * ## ★ 269 修复：「一般」组两张卡（图标淡入淡出 / 圆角过渡）不生效
 *
 * 根因：先前版本对这两张卡的 `FloatProp.duration` 改写加了硬 cap（alpha 450f / 圆角 600f），
 * 而 ROM 实证 `mIconAlpha.duration=50ms`、`mCroppedSize/mWindowRadius.duration=375ms`，
 * cap 把任何 >1x 的「变慢」倍率压回原值附近，视觉上完全看不出变化。同时身份识别收窄成
 * 纯构造顺序，丢了 v260 的结构兜底。修复：去掉 450/600 硬 cap（现留 2000ms 宽松上限），
 * 恢复「index 为主 + LINEAR/delay25（alpha）、duration375（圆角）结构兜底」的识别，
 * delay 随倍率同比缩放。改动仅限本文件。
 */
object LauncherIconAnimHooks {

    private const val TAG = "Nevis"
    private const val PREFS = NevisConfig.PREFS_NAME

    private const val CLS_MVL = "com.android.quickstep.util.MultiValueUpdateListener"
    private const val CLS_FLOAT_PROP = "com.android.quickstep.util.MultiValueUpdateListener\$FloatProp"
    /** v309：浮动图标自身淡入淡出的独立 AnimatorSet（此前一直漏 hook，见 installFloatingFade）。 */
    private const val CLS_FLOATING_ICON = "com.android.launcher3.views.FloatingIconView"
    private const val CLS_DRAG_LAYER = "com.android.launcher3.dragndrop.DragLayer"

    /** listener 匿名类名片段（反编译实证）。启动 = $4/$6；退出（图标淡出）= $9。 */
    private const val LISTENER_OPEN_4 = "QuickstepAppTransitionManagerImpl\$4"
    private const val LISTENER_OPEN_6 = "QuickstepAppTransitionManagerImpl\$6"
    private const val LISTENER_EXIT_9 = "QuickstepAppTransitionManagerImpl\$9"

    // v307：支持 0.01x~5x（百分整数 1~500）。此前下限 10(0.1x)/上限 300(3x) 无法表达更极端倍率。
    private const val RATE_MIN = 1
    private const val RATE_MAX = 500

    /** 启动动画基础时长（ROM 默认 mIconLaunchAnimator.setDuration(450)，跟随基准）。 */
    private const val BASE_DURATION_MS = 450f
    /** 时长卡上限：272 起按设计要求收紧到 2000ms（低于 system_server ~2000ms 超时，规避被截断）。 */
    private const val MAX_DURATION_MS = 2000f
    /** 时长卡下限（设计要求到 1ms）。 */
    private const val MIN_DURATION_MS = 1f

    // ★ 一般组角色识别常量（反编译 $6/$9 smali 实证）。
    //   【启动 $6】mIconAlpha : LINEAR + delay=25 + duration≈50；mCroppedSize/mWindowRadius : EXAGGERATED_EASE + duration=375。
    //   【退出 $9】mAlpha     : LINEAR + delay=25 + duration=125（0x42fa0000）。
    //   ★ 关键：delay≈25 是 alpha 属性的唯一可靠结构特征——$6/$9 里其余所有 FloatProp 的 delay 均为 0。
    //     用 delay 识别 alpha，比 index（会随 ROM/混淆漂移）与插值器具体类型（ROM 的
    //     Interpolators.LINEAR 未必是 android.view.animation.LinearInterpolator）都可靠。
    private const val DUR_REVEAL = 375f
    private const val DELAY_ALPHA = 25f

    /** ★ v311 速度倍率：-1（跟随）→ 0f；其余 → 百分数/100，clamp 到 [0.01, 5.0]。语义=时间倍率，越大越缓（duration = 原生×倍率）。 */
    private fun rateOf(v: Int): Float = if (v < 0) 0f else v.coerceIn(RATE_MIN, RATE_MAX) / 100f

    /**
     * 读布尔配置（用于 Launcher 图标动画总门控）。门控走 pending → 确认后写入远程偏好，
     * hook 侧实时读取。默认 false（未装/未开时原样放行）。
     */
    private fun readBool(module: XposedModule, key: String, def: Boolean = false): Boolean =
        if (HookConfigCache.contains(key)) HookConfigCache.getBoolean(key, def)
        else runCatching { module.getRemotePreferences(PREFS).getBoolean(key, def) }.getOrDefault(def)

    /** Launcher 图标动画总门控：关闭时所有数值子项按「跟随系统」放行。默认 false。 */
    private fun masterOn(module: XposedModule): Boolean =
        readBool(module, NevisConfig.KEY_LAUNCHER_ICON_ANIM, false)

    /**
     * 读数值子项。★ 总门控关闭时一律返回 [def]（-1=跟随系统），使曲线/速度 hook 全部走
     * 原生放行路径——数值虽已存储但不生效，直到使用者在设置页打开总门控。
     */
    private fun readInt(module: XposedModule, key: String, def: Int = -1): Int {
        if (!masterOn(module)) return def
        return if (HookConfigCache.contains(key)) HookConfigCache.getInt(key, def)
        else runCatching { module.getRemotePreferences(PREFS).getInt(key, def) }.getOrDefault(def)
    }

    /** 一次动画的配置快照，全部字段在 intercept 内实时读取（热重载关键）。 */
    private data class Snap(
        val xs: Int, val xe: Int,   // X轴位移：初曲度 / 末曲度（纵坐标 y1/y2）
        val ys: Int, val ye: Int,   // Y轴位移：初曲度 / 末曲度
        val ss: Int, val se: Int,   // 窗口缩放：初曲度 / 末曲度
        val x1s: Int, val x2s: Int, // X轴位移：控制点1/2横坐标（0..100，-1=跟随）
        val x1y: Int, val x2y: Int, // Y轴位移：控制点横坐标
        val x1sc: Int, val x2sc: Int,// 窗口缩放：控制点横坐标
        val durX: Int, val durY: Int, val durScale: Int, // 每条曲线时长 ms（-1=跟随）
        val maxDuration: Long,      // 三组时长取 max（三组并行播放）
        val anyDurationSet: Boolean,// 是否有任一时长被显式设置
        val iconFadeRate: Float,
        val cornerRate: Float,
    ) {
        /** 某条曲线的有效时长（ms）：显式设置→clamp，跟随→null（不改写 ROM）。 */
        fun curveDuration(index: Int): Float? = when (index) {
            1 -> if (durX >= 0) durX.coerceIn(MIN_DURATION_MS.toInt(), MAX_DURATION_MS.toInt()).toFloat() else null
            2 -> if (durY >= 0) durY.coerceIn(MIN_DURATION_MS.toInt(), MAX_DURATION_MS.toInt()).toFloat() else null
            3 -> if (durScale >= 0) durScale.coerceIn(MIN_DURATION_MS.toInt(), MAX_DURATION_MS.toInt()).toFloat() else null
            else -> null
        }
    }

    /** 实时读取当前配置并推导三条曲线的目标时长（取 max）。 */
    private fun snapshot(module: XposedModule): Snap {
        // 复用历史 key（持久化兼容）：STIFFNESS 槽存「初曲度」，DAMPING 槽存「末曲度」，值域 -1..100。
        val xs = readInt(module, NevisConfig.KEY_START_X_STIFFNESS)
        val xe = readInt(module, NevisConfig.KEY_START_X_DAMPING)
        val ys = readInt(module, NevisConfig.KEY_START_Y_STIFFNESS)
        val ye = readInt(module, NevisConfig.KEY_START_Y_DAMPING)
        val ss = readInt(module, NevisConfig.KEY_START_SCALE_STIFFNESS)
        val se = readInt(module, NevisConfig.KEY_START_SCALE_DAMPING)
        // 270：控制点横坐标 + 每条曲线时长
        val x1s = readInt(module, NevisConfig.KEY_START_X_CURVE_X1)
        val x2s = readInt(module, NevisConfig.KEY_START_X_CURVE_X2)
        val x1y = readInt(module, NevisConfig.KEY_START_Y_CURVE_X1)
        val x2y = readInt(module, NevisConfig.KEY_START_Y_CURVE_X2)
        val x1sc = readInt(module, NevisConfig.KEY_START_SCALE_CURVE_X1)
        val x2sc = readInt(module, NevisConfig.KEY_START_SCALE_CURVE_X2)
        val durX = readInt(module, NevisConfig.KEY_START_X_DURATION)
        val durY = readInt(module, NevisConfig.KEY_START_Y_DURATION)
        val durScale = readInt(module, NevisConfig.KEY_START_SCALE_DURATION)
        val iconFadeRate = rateOf(readInt(module, NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE))
        val cornerRate = rateOf(readInt(module, NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION))

        // 三条并行动画：各自时长有效值（跟随→450 基准），总时长取三者最大。
        val effX = if (durX >= 0) durX.coerceIn(MIN_DURATION_MS.toInt(), MAX_DURATION_MS.toInt()) else BASE_DURATION_MS.toInt()
        val effY = if (durY >= 0) durY.coerceIn(MIN_DURATION_MS.toInt(), MAX_DURATION_MS.toInt()) else BASE_DURATION_MS.toInt()
        val effS = if (durScale >= 0) durScale.coerceIn(MIN_DURATION_MS.toInt(), MAX_DURATION_MS.toInt()) else BASE_DURATION_MS.toInt()
        val maxDuration = maxOf(effX, effY, effS).toLong()
        val anyDurationSet = durX >= 0 || durY >= 0 || durScale >= 0
        return Snap(xs, xe, ys, ye, ss, se, x1s, x2s, x1y, x2y, x1sc, x2sc,
            durX, durY, durScale, maxDuration, anyDurationSet, iconFadeRate, cornerRate)
    }

    /**
     * 控制点四维度（初曲度/末曲度 + 控制点1/2横坐标）任一被调 → 生成无回弹贝塞尔插值器；全 -1 才 null（跟随 ROM）。
     */
    private fun bezierOrNull(start: Int, end: Int, x1: Int, x2: Int): Interpolator? =
        if (start >= 0 || end >= 0 || x1 >= 0 || x2 >= 0) {
            EasingCurve.interpolator(
                if (start >= 0) start else EasingCurve.DEFAULT_START,
                if (end >= 0) end else EasingCurve.DEFAULT_END,
                x1, x2, // EasingCurve 内部对 <0 各自回退默认 0.28/0.72
            )
        } else null

    /**
     * ★ v307：每个 listener 实例所需的最小 animator 总时长（ms），由 FloatProp ctor hook 写入、
     * installDuration 在第一帧读取。MultiValueUpdateListener 的总时间轴上限 = animator.duration，
     * 单个 prop 的 (delay+duration) 超过它则 t 走不到 1 → 淡入/圆角卡在中途（「1x 以下失效」根因）。
     * 用 WeakHashMap 按 listener 实例索引，随 listener 回收自动清理。
     */
    private val neededAnimatorMs = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Float>())

    fun install(module: XposedModule, cl: ClassLoader) {
        // ★ 无条件安装 hook：热重载要求闭包不捕获配置，且「全跟随」时也必须装上。
        //   ★ v310：每个 install 独立 runCatching —— 此前三者顺序裸调用，任一（ctor/duration）
        //   抛异常都会中断后续 installFloatingFade，导致淡入淡出 hook 从未挂上、恒定 200ms。
        runCatching { installFloatPropCtor(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=icon_anim_ctor result=err ex=$it") }
        runCatching { installDuration(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=icon_anim_duration result=err ex=$it") }
        // ★ v309/v310：「图标淡入淡出速度」真正的作用对象——桌面图标自身的淡入淡出。
        //   $6.mIconAlpha/$9.mAlpha 只控制窗口 alpha；桌面图标（FloatingIconView）落地后
        //   的淡出/原图标淡入走独立的 createFadeAnimation() AnimatorSet（ROM 固定 200ms），
        //   此处单独挂接并按速度倍率改写其顶层 + 所有 child duration。
        runCatching { installFloatingFade(module, cl) }
            .onFailure { HookLog.w(module, TAG, "event=floating_fade_install result=err ex=$it") }
        HookLog.i(module, TAG, "event=icon_anim_install result=ok mode=bezier_live_config")
    }

    // ==================================================================
    // ★ v309：「图标淡入淡出速度」真正落点 —— FloatingIconView.createFadeAnimation()
    //
    // 反编译实证（OnyxUI Home，FloatingIconView.smali line 570~607）：
    //   private createFadeAnimation(View, DragLayer): AnimatorSet
    //     AnimatorSet.setDuration(0xc8=200ms)
    //     addListener($1)  // onAnimationStart → 原图标 setVisible；onAnimationEnd → finish 移除浮层
    //     play(ObjectAnimator.ofInt/Float(originalView, ALPHA, 0→1))
    //   caller（lambda$getFloatingIconView$2 line 551）：mFadeAnimatorSet = createFadeAnimation(...); start()
    //
    // 这才是「退出图标淡出 → 桌面图标淡入」这段使用者可见动画，ROM 固定 200ms。
    // $6/$9 的 mIconAlpha/mAlpha 只是窗口 alpha，改它们不影响这段图标自身的淡入淡出。
    // hook 返回的 AnimatorSet，把 duration 改成 200×rate（rate=时间倍率，越大越缓），
    // 与 $6/$9 共享同一个 KEY_LAUNCHER_ICON_ANIM_ICON_FADE 值，语义一致。
    // -1（跟随系统）→ rate=0 → 不动，零副作用。
    // ==================================================================
    private fun installFloatingFade(module: XposedModule, cl: ClassLoader) {
        val fic = runCatching { cl.loadClass(CLS_FLOATING_ICON) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=floating_fade result=missing class=$CLS_FLOATING_ICON")
            return
        }
        val dragLayer = runCatching { cl.loadClass(CLS_DRAG_LAYER) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=floating_fade result=missing class=$CLS_DRAG_LAYER")
            return
        }
        val m = runCatching {
            fic.getDeclaredMethod("createFadeAnimation", View::class.java, dragLayer)
                .apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=floating_fade result=missing_method sig=(View,DragLayer)")
            return
        }
        runCatching { module.deoptimize(m) }
        module.hook(m)
            .setId("floating_icon_fade_speed")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val result = chain.proceed()
                runCatching {
                    val raw = readInt(module, NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE)
                    val rate = rateOf(raw)
                    if (result is AnimatorSet) {
                        val base = result.duration          // ROM 固定 200ms
                        if (rate > 0f && base > 0L) {
                            // v311：时间倍率语义——数值越大动画越缓，duration = 原生×倍率。
                            val want = (base * rate).toLong().coerceIn(1L, MAX_DURATION_MS.toLong())
                            if (want != base) {
                                result.duration = want
                                // ★ v310 关键修复：Android AnimatorSet.start() 仅在 child.duration<0 时才套用
                                //   集合的 duration。ROM 的 ObjectAnimator 若自带 200ms（>=0），只改顶层无效
                                //   → 恒定 200ms。这里显式改写每个 child，确保真正生效。
                                for (child in result.childAnimations) {
                                    runCatching { child.duration = want }
                                }
                            }
                            HookLog.w(module, TAG,
                                "event=floating_fade_hit raw=$raw rate=$rate base=$base want=$want children=${result.childAnimations.size}")
                        } else {
                            HookLog.w(module, TAG, "event=floating_fade_hit raw=$raw rate=$rate base=$base action=skip")
                        }
                    } else {
                        HookLog.w(module, TAG, "event=floating_fade_hit result_not_animatorset cls=${result?.javaClass?.name}")
                    }
                }.onFailure { e ->
                    HookLog.w(module, TAG, "event=floating_fade_hit result=err ex=${e.javaClass.simpleName}:${e.message}")
                }
                result
            }
        HookLog.w(module, TAG, "event=floating_fade_install result=ok method=${m.name}")
    }

    // ==================================================================
    // 浮点属性构造拦截：改插值器（贝塞尔曲线）+ prop.duration（按速度同比缩放）。
    //   $6 打开：1=mDx 2=mDy 3=mScale 4=mIconAlpha 5=mCroppedSize 6=mWindowRadius
    //   每次 intercept 内实时读配置（热重载关键）。
    // ==================================================================
    private fun installFloatPropCtor(module: XposedModule, cl: ClassLoader) {
        val ctorIndex = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Int>())
        val fp = runCatching { cl.loadClass(CLS_FLOAT_PROP) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=icon_anim_ctor result=missing class=$CLS_FLOAT_PROP")
            return
        }
        val ctor = runCatching {
            fp.getDeclaredConstructor(
                cl.loadClass(CLS_MVL),
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                Interpolator::class.java,
            ).apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=icon_anim_ctor result=missing_ctor")
            return
        }

        module.hook(ctor)
            .setId("launcher_icon_anim_ctor")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val args = chain.args.toTypedArray()
                runCatching {
                    // args: [0]=outer, [1]=start, [2]=end, [3]=delay, [4]=duration, [5]=interp
                    val outerName = args.getOrNull(0)?.javaClass?.name.orEmpty()
                    // ★ 修复：退出侧 $9（getClosingWindowAnimators / 图标淡出）此前被整段放行，
                    //   导致 $9.mAlpha 完全不响应 fade 滑块。现纳入识别，与启动侧 $4/$6 分开处理。
                    val isOpen = outerName.contains(LISTENER_OPEN_4) || outerName.contains(LISTENER_OPEN_6)
                    val isExit = outerName.contains(LISTENER_EXIT_9)
                    if (!isOpen && !isExit) return@runCatching

                    val outer = args[0]!!
                    val index = ctorIndex.merge(outer, 1) { a, b -> a + b } ?: 1
                    val snap = snapshot(module)

                    val dur = args.getOrNull(4) as? Float ?: 0f
                    val delay = args.getOrNull(3) as? Float ?: 0f

                    // ★ 角色识别（反编译 $6/$9 smali 实证重写，取代脆弱的 index/插值器类型判断）：
                    //   delay≈25ms 是 alpha 属性的唯一可靠结构特征——
                    //   $6.mIconAlpha（启动淡入）与 $9.mAlpha（退出淡出）均为 LINEAR+delay25，
                    //   而 $6/$9 里其余所有 FloatProp（mDx/mDy/mScale/mCroppedSize/mWindowRadius）delay 全为 0。
                    //   旧版靠 index==4 或「propInterp is LinearInterpolator」识别启动 alpha：
                    //     · index 在部分 ROM/混淆下会漂移 → mIconAlpha 找不到；
                    //     · ROM 的 Interpolators.LINEAR 未必是 android.view.animation.LinearInterpolator → 兜底落空。
                    //   两者叠加即「启动淡入失效」的根因。改用 delay≈25 后两路 alpha 均可精确命中。
                    val isAlpha = delay > 0f && abs(delay - DELAY_ALPHA) < 0.5f

                    val interp: Interpolator?
                    val rate: Float
                    val isCurve: Boolean
                    when {
                        // ★ 退出侧 $9 只认 mAlpha（delay≈25）；其余属性（mDy/mScale，delay=0）一律放行，
                        //   绝不能落入下面的 index==1/2 曲线分支（那是启动侧语义，误改会破坏退出动画）。
                        isAlpha -> { interp = null; rate = snap.iconFadeRate; isCurve = false }
                        isExit -> return@runCatching
                        // 启动侧圆角两项：$6 index 5/6，或结构特征 duration≈375（EXAGGERATED_EASE）。
                        index == 5 || index == 6 ||
                            (dur > 0f && abs(dur - DUR_REVEAL) < 0.5f) -> {
                            interp = null; rate = snap.cornerRate; isCurve = false
                        }
                        // 启动侧三条曲线（$6 index 1=mDx 2=mDy 3=mScale）。
                        index == 1 -> { interp = bezierOrNull(snap.xs, snap.xe, snap.x1s, snap.x2s); rate = 0f; isCurve = true }
                        index == 2 -> { interp = bezierOrNull(snap.ys, snap.ye, snap.x1y, snap.x2y); rate = 0f; isCurve = true }
                        index == 3 -> { interp = bezierOrNull(snap.ss, snap.se, snap.x1sc, snap.x2sc); rate = 0f; isCurve = true }
                        else -> return@runCatching
                    }
                    if (interp != null && args.size > 5) args[5] = interp

                    if (isCurve) {
                        // ★ 270：仅当该曲线时长被显式设置时才改写 prop.duration；跟随(-1)时完全不碰
                        //   ROM 注入的 duration/delay，避免改变原生节奏（「不破坏注入值」）。
                        //   总时长由 installDuration 取三者 max 注入。
                        val curveDur = snap.curveDuration(index)
                        if (curveDur != null && curveDur > 0f && dur > 0f && args.size > 4) {
                            args[4] = curveDur
                            if (delay > 0f && curveDur != dur && args.size > 3) {
                                val ratio = curveDur / dur
                                if (ratio.isFinite() && ratio > 0f) args[3] = delay * ratio
                            }
                        }
                    } else if (rate > 0f && dur > 0f) {
                        // ★ v311 修正「倍率方向」：使用者要的是**时间倍率**——数值越大动画越缓，
                        //   ROM 原生时长 × 倍率。旧代码 dur/rate 语义反了：拖大反而变快。
                        //   现改为 dur×rate：1.00x=原生、5.00x=慢5倍、0.01x=快100倍。
                        //   delay 是相位偏移，不随倍率缩放（缩放会让慢速档相位巨大、启动延迟）。
                        var newDur = dur * rate
                        if (!newDur.isFinite() || newDur <= 0f) newDur = dur
                        // 总时长硬上限：给 animator 留出余量，避免 prop 走不完。
                        newDur = newDur.coerceAtMost(MAX_DURATION_MS - delay.coerceAtLeast(0f))
                        if (newDur != dur && args.size > 4) args[4] = newDur
                        // ★ 记录该 listener 所需 animator 总时长，installDuration 首帧联动延长，
                        //   使 rate>1（慢速）时 delay+newDur 不超过总时间轴 → t 能走到 1。
                        val need = delay.coerceAtLeast(0f) + newDur
                        synchronized(neededAnimatorMs) {
                            val prev = neededAnimatorMs[outer] ?: 0f
                            neededAnimatorMs[outer] = maxOf(prev, need)
                        }
                    }
                }
                chain.proceed(args)
            }
    }

    // ==================================================================
    // ★ 防提前销毁：第一帧把 mIconLaunchAnimator 的 duration 改成三条时长卡的 max。
    // 这样 $5.onAnimationEnd（release leash）在动画真正播完后才触发。
    // 270：总时长 = X/Y/缩放三条时长卡的 max（三组并行）；全跟随时不改写。
    // maxDuration 在第一帧实时读取（热重载关键）。
    // ==================================================================
    private fun installDuration(module: XposedModule, cl: ClassLoader) {
        val mvl = runCatching { cl.loadClass(CLS_MVL) }.getOrNull() ?: return
        val onUpdate = runCatching {
            mvl.getDeclaredMethod("onAnimationUpdate", ValueAnimator::class.java)
                .apply { isAccessible = true }
        }.getOrNull() ?: return
        runCatching { module.deoptimize(onUpdate) }

        val processed = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Boolean>())
        module.hook(onUpdate)
            .setId("launcher_icon_anim_duration")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val self = chain.thisObject
                if (self != null && processed.putIfAbsent(self, true) == null) {
                    runCatching {
                        val name = self.javaClass.name
                        val isOpen = name.contains(LISTENER_OPEN_4) || name.contains(LISTENER_OPEN_6)
                        if (!isOpen) return@runCatching
                        val animator = chain.args.getOrNull(0) as? ValueAnimator ?: return@runCatching
                        val snap = snapshot(module) // 实时读取
                        // ★ v307：把 fade/corner 速度所需的总时长也纳入 animator 时间轴。
                        val needMs = synchronized(neededAnimatorMs) { neededAnimatorMs[self] ?: 0f }
                        // 全跟随（三条时长 -1 且无速度倍率需求）时不改写，行为与未装模块一致。
                        if (!snap.anyDurationSet && needMs <= 0f) return@runCatching
                        val want = maxOf(snap.maxDuration, needMs.toLong()).coerceAtMost(MAX_DURATION_MS.toLong())
                        val base = animator.duration
                        if (base > 0L && want != base) {
                            animator.setDuration(want)
                        }
                    }
                }
                chain.proceed()
            }
    }
}

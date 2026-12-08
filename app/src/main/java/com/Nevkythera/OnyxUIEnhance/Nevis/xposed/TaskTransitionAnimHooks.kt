package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.res.Resources
import android.view.View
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
import java.lang.reflect.Field

/**
 * 「自定义跨 Task 动画」——framework（system_server）侧实现。
 *
 * ## 为什么 hook 在 system_server 而不是 SystemUI
 *
 * 本机 Android 11 / SDK 30，SystemUI 里 `com.android.wm.shell` 包类数为 0，没有
 * Android 12+ 的 Shell Transitions，动画播放权不在 SystemUI。所有应用的 Activity
 * 启动 / 关闭都必须经 system_server 的 `AppTransition#loadAnimation` 生成窗口
 * `Animation`。因此 hook 注入 system_server 一次，就能让**所有应用**（含未加入模块
 * 作用域的第三方 App）的转场都经过这里 —— 这是覆盖全局的唯一正确落点。
 *
 * ## 260：从"固定参数"升级为"全维度可自定义"
 *
 * - 开关改名：`KEY_CUSTOM_TASK_TRANSITION`（本功能已不局限任何固定风格）。
 * - 预设模板：`ttPreset`=0 时灌入经典硬编码参数（整屏滑入 + 1/4 宽视差 +
 *   快起贝塞尔）；=1 为自定义空白（无位移/无缩放/线性/不淡变）。
 * - 全维度可调（数值参数走 committed 热重载，hook 每次转场实时读）：
 *   - **进入动画（open）**：新页「起点」可调 → 原生落点 (0,0,100%)；
 *     旧页视差可调（x/y）。淡变时长 / 不透明度端点独立。
 *   - **退出动画（close）**：当前页「落点」可调 ← 原生起点 (0,0,100%)；
 *     下层页视差可调（x/y）。淡变时长 / 不透明度端点独立。
 *   - 位移单位 **dp**（hook 内 ×density 转 px，用 ABSOLUTE 像素模式），含 x/y 两轴。
 *   - **位移=屏幕倍率**（v329，替代原 dp）：配置值为「%当前屏幕边长」的百分整数
 *     （100=1.00x=满屏）。真机运行时 X = 配置值/100 × 当前屏宽、Y = 配置值/100 × 当前屏高。
 *     因按当前实际屏幕宽度/高度换算，同一配置在任意设备、横竖屏下占屏比例都一致 ——
 *     彻底解决 dp 在不同屏宽设备上观感不一的问题。RTL 下 X 取反。
 *   - 缩放：进入管起点缩放、退出管落点缩放（各一个值，另一端固定 100% 原生）。
 *   - 曲线：4 段各自独立（进入新页 / 进入视差 / 退出当前页 / 退出下层页），每段含
 *     贝塞尔 4 控制点（锁 [0,1] 无过冲）+ 时长。
 *     时长固定 1~2000ms（已取消「跟随系统」档）；系统默认兜底 400ms = framework scale 段实测。
 *   - 淡变时长 / 不透明度端点：前景与下层、open 与 close 各自独立（4 段）。
 *     跨 Task 转场背景默认露出壁纸（v0.4.79 根治：反编译 A11 OnyxUI framework 实证——
 *     原生 showWallpaper 来自 task_open/exit.xml 根 set 的 android:showWallpaper="true"，
 *     Animation(Context,AttributeSet) 构造读 TypedArray 写入 mShowWallpaper；framework
 *     判定读的正是 animatingContainer.getAnimation().getShowWallpaper()。我们纯代码 new
 *     的 AnimationSet(false) 走 Animation() 无参构造、不读 TypedArray，该字段默认 false
 *     ——这才是"原生有壁纸、替换后纯黑"的根因。修法：从 original 反射复制全套 @hide 标志
 *     字段到自建 set，不再调 greylist 方法、不再 hook 读取端），关掉开关则纯黑；
 *     下层页用自身 alpha 淡变，不再叠加 scrim 压暗遮罩。
 *
 * ## 范围判定（骨架：Task transit 白名单）
 *
 * `AppTransition#loadAnimation` 是全转场汇聚点（逐窗口调用、内部十几个分支）。本 hook
 * 只按 **transit 白名单** 判定范围，不调用 isTransitWithinTask（那是同 Task 内跨
 * Activity 的判据，与本功能相反）：
 *   - OPEN  = 8(TASK_OPEN) / 10(TASK_TO_FRONT) / 16(TASK_OPEN_BEHIND)
 *   - CLOSE = 9(TASK_CLOSE) / 11(TASK_TO_BACK)
 * 这些 transit 本身就是「整 Task 窗口」的打开 / 关闭 / 前后台切换，天然跨 Task。
 * 其余 transits 一律放行，交给各自 hook：
 *   - 跨 Activity 6/7                  → ActivityTransitionAnimHooks(at_)
 *   - relaunch 18（旋转/配置变化）       → ScreenRotationHooks(ra_)
 *   - keyguard 20~23                   → ScreenOnUnlockAnimHooks(su_) / ScreenOffUnlockAnimHooks(so_)
 *   - 半透明 24/25                      → framework maybeUpdateTransitToTranslucentAnim 降级，放行
 * 另排除自定义 overridePendingTransition / RemoteAnimation（mNextAppTransitionType != 0）。
 *
 * ## 安全边界（默认关、零侵入、可逆）— 全部保留
 *
 * - 总开关默认 false，受 master 门控；关闭时直接返回原 Animation。
 * - 恒先 `chain.proceed()` 执行原方法，构造新动画出任何异常都原样返回。
 * - 排除自定义 `overridePendingTransition` / RemoteAnimation（mNextAppTransitionType != 0）。
 * - `setHasRoundedCorners(true)`、子动画 fillBefore/fillAfter 保留。
 * - hook 用 ExceptionMode.PASSTHROUGH，未捕获异常交回系统。
 */
object TaskTransitionAnimHooks {

    private const val TAG = "Nevis.TaskTrans"

    // ---- 经典预设的兜底常量（配置读取失败时使用，等同原 246~251 观感）----
    private const val DEF_DURATION_MS = 450L
    // 屏幕倍率百分整数兜底（100=满屏=1.00x）：经典整屏滑入=100、1/4 屏宽视差=-25。
    private const val DEF_PARALLAX_RATIO = -25
    private const val DEF_SLIDE_RATIO = 100

    // ---- transit 白名单：framework AppTransition.isActivityTransit 认定的标准 Task 转场 ----
    // 6=ACTIVITY_OPEN、7=ACTIVITY_CLOSE（常量取自本机 framework WindowManager）。
    // 18=ACTIVITY_RELAUNCH（同 Activity 旋转/配置变化）刻意排除——交回原生旋转动画。
    // 跨 Task(8/9/10/11/16)、keyguard(20~23)、半透明(24/25) 一律不在白名单：
    // 其中半透明是 framework maybeUpdateTransitToTranslucentAnim 主动降级的结果，无需我们遍历。
    private val OPEN_TRANSITS = setOf(8, 10, 16)
    private val CLOSE_TRANSITS = setOf(9, 11)

    @Volatile private var installed = false
    private var fNextAppTransitionType: Field? = null

    fun install(module: XposedModule, cl: ClassLoader) {
        if (installed) return
        runCatching {
            val cls = cl.loadClass("com.android.server.wm.AppTransition")
            val target = cls.declaredMethods.firstOrNull {
                it.name == "loadAnimation" &&
                    it.returnType.name == "android.view.animation.Animation"
            } ?: throw IllegalStateException("AppTransition#loadAnimation not found")
            target.isAccessible = true
            fNextAppTransitionType = runCatching {
                cls.getDeclaredField("mNextAppTransitionType").apply { isAccessible = true }
            }.getOrNull()

            module.hook(target)
                .setId("nevis_task_transition")
                .setPriority(0x33)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain -> handle(module, chain) }
            installed = true
            NevisLog.i(TAG, "event=task_trans_install result=ok")
        }.onFailure {
            NevisLog.e(TAG, "event=task_trans_install result=fail", it)
        }
    }

    /** 每次转场实时读配置（hot reload）。缓存优先（含广播推送），远程偏好兜底。 */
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

    private fun switchOn(module: XposedModule): Boolean {
        val master = readBool(module, NevisConfig.KEY_MASTER_SWITCH, true)
        val enabled = readBool(module, NevisConfig.KEY_CUSTOM_TASK_TRANSITION, false)
        // 【修复 v0.4.51】移除"旋转开关开启时让位"的旧逻辑（原 && !rotationOn）。
        //   transits 6/7（跨 Task 打开/关闭窗口转场）本就是本 hook(at_) 的私有职责；
        //   旋转动画已撤销对 6/7 的接管（RotationTransitHooks 不再安装），只保留整屏旋转
        //   (ScreenRotationHooks)。两者作用域物理分离，本 hook 不再需要为旋转让位——
        //   否则旋转开关一开就会把自定义跨activity动画覆盖掉。
        return master && enabled
    }

    /**
     * 4 段曲线键集合。与 4 个动画场景一一对应：
     *  - OPEN_MAIN  : 进入·新页滑入（主角）
     *  - OPEN_PAR   : 进入·旧页视差（配角）
     *  - CLOSE_MAIN : 退出·当前页滑出（主角）
     *  - CLOSE_PAR  : 退出·下层页回正（配角）
     * 每段完整独立：贝塞尔 4 点 + 时长（1~2000ms，已取消跟随系统档）。
     *
     * v0.4.53：每段再带旋转角 + 旋转/缩放共用锚点（与 ScreenRotationHooks 同构）。
     * 旋转角=绝对角度、正数跟随系统方向（不叠加系统默认）；锚点=-3x~3x 倍率偏移。
     */
    private data class Seg(
        val prefix: String,   // FineCurve 精细调节 key 前缀（总体模式不使用）
        val bezierX1: String, val bezierY1: String, val bezierX2: String, val bezierY2: String,
        val duration: String,
        val rotate: String, val pivotX: String, val pivotY: String,
    )

    /** 按 (isOpen, enter) 定位本窗口对应的曲线段。 */
    private fun pickSeg(isOpen: Boolean, enter: Boolean): Seg = when {
        isOpen && enter -> Seg(
            "tt_open_main",
            NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1, NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1,
            NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2, NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2,
            NevisConfig.KEY_TT_OPEN_MAIN_DURATION,
            NevisConfig.KEY_TT_OPEN_MAIN_ROTATE, NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X,
            NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y,
        )
        isOpen && !enter -> Seg(
            "tt_open_par",
            NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1, NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1,
            NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2, NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2,
            NevisConfig.KEY_TT_OPEN_PAR_DURATION,
            NevisConfig.KEY_TT_OPEN_PAR_ROTATE, NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X,
            NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y,
        )
        !isOpen && !enter -> Seg(
            "tt_close_main",
            NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1, NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1,
            NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2, NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2,
            NevisConfig.KEY_TT_CLOSE_MAIN_DURATION,
            NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE, NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X,
            NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y,
        )
        else -> Seg(
            "tt_close_par",
            NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1, NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1,
            NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2, NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2,
            NevisConfig.KEY_TT_CLOSE_PAR_DURATION,
            NevisConfig.KEY_TT_CLOSE_PAR_ROTATE, NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X,
            NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y,
        )
    }

    // ------------------------------------------------------------ 拦截主体

    private fun handle(module: XposedModule, chain: XposedInterface.Chain): Any? {
        val original = chain.proceed()
        return try {
            if (!switchOn(module)) return original
            if (original == null) return original

            // 唯一模板=平移（值1）：总开关一开就套用数值；经典预设(值0)已删除，preset 锁定为 1。
            // 旧版「preset==1 && !customized 放行原生」已废弃——放行会让模板失效。
            //（buildAnimation 内部自行重读 preset 决定各段 fallback，此处无需再读。）
            val args = chain.getArgs()
            if (args.size < 3) return original
            val transit = (args[1] as? Number)?.toInt() ?: return original
            val enter = args[2] as? Boolean ?: return original
            val isOpen = transit in OPEN_TRANSITS
            if (!isOpen && transit !in CLOSE_TRANSITS) return original

            // 自定义动画 / clip reveal / thumbnail 分支：原 Animation 挂了 finished callback，
            // 替换返回值会丢回调导致应用卡死，必须放行。字段读失败一律放行。
            val self = runCatching { chain.thisObject }.getOrNull() ?: return original
            val f = fNextAppTransitionType ?: return original
            val customType = runCatching { f.getInt(self) }.getOrNull() ?: return original
            if (customType != 0) return original

            // ★ 跨 Task 范围：本 hook 只挂 Task transit 白名单（8/9/10/11/16），
            //   它们本来就是「整个 Task 窗口」的启动/关闭/前后台切换，天然跨 Task，
            //   无需也无法用 isTransitWithinTask（那是同 Task 内跨 Activity 的判据）。
            //   跨 Activity(6/7)、relaunch(18)、keyguard(20~23)、半透明(24/25) 均不在白名单，
            //   由上层的 at_ / su_ / so_ / ra_ hook 各自负责，本 hook 一律放行。
            if (readBool(module, NevisConfig.KEY_VERBOSE_LOG, false)) {
                NevisLog.i(TAG, "event=tt_diag task_transit transit=$transit open=$isOpen enter=$enter")
            }

            val (screenW, screenH) = currentScreenPx(args)
            buildAnimation(module, isOpen, enter, isRtl(), screenW, screenH, original)
        } catch (t: Throwable) {
            NevisLog.w(TAG, "event=task_trans result=fail err=${t.javaClass.simpleName}")
            original
        }
    }

    private fun isRtl(): Boolean = runCatching {
        Resources.getSystem().configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    }.getOrDefault(false)

    /**
     * 当前屏幕真实像素 (宽, 高)，随横竖屏旋转而交换。
     * 优先从转场参数里的 container → DisplayContent → Display#getRealSize 读取
     * （system_server 的 Resources.getSystem() 旋转后未必即时刷新，Display 更可靠）；
     * 全失败再回退系统 displayMetrics。fail-safe 回 (1080, 1920)。
     */
    private fun currentScreenPx(args: List<Any?>): Pair<Int, Int> {
        val fromDisplay = runCatching {
            val container = args.firstOrNull { a ->
                val n = a?.javaClass?.name ?: return@firstOrNull false
                n.startsWith("com.android.server.wm.") &&
                    (n.contains("WindowContainer") || n.contains("ActivityRecord") || n.contains("WindowState"))
            } ?: return@runCatching null
            val dc = invokeNoArg(container, "getDisplayContent") ?: return@runCatching null
            val display = getFieldAny(dc, "mDisplay") ?: return@runCatching null
            val point = android.graphics.Point()
            runCatching {
                display.javaClass
                    .getMethod("getRealSize", android.graphics.Point::class.java)
                    .apply { isAccessible = true }
                    .invoke(display, point)
            }
            if (point.x > 0 && point.y > 0) point.x to point.y else null
        }.getOrNull()
        if (fromDisplay != null) return fromDisplay
        return runCatching {
            val m = Resources.getSystem().displayMetrics
            m.widthPixels to m.heightPixels
        }.getOrDefault(1080 to 1920)
    }

    private fun invokeNoArg(target: Any, name: String): Any? = runCatching {
        var c: Class<*>? = target.javaClass
        while (c != null) {
            val m = runCatching { c.getDeclaredMethod(name) }.getOrNull()
            if (m != null) {
                m.isAccessible = true
                return@runCatching m.invoke(target)
            }
            c = c.superclass
        }
        null
    }.getOrNull()

    private fun getFieldAny(target: Any, name: String): Any? = runCatching {
        var c: Class<*>? = target.javaClass
        while (c != null) {
            val f = runCatching { c.getDeclaredField(name) }.getOrNull()
            if (f != null) {
                f.isAccessible = true
                return@runCatching f.get(target)
            }
            c = c.superclass
        }
        null
    }.getOrNull()

    /**
     * 【v0.4.79 根治】从 framework 原生动画 [original] 把全套 @hide 标志字段原样复制到自建 [set]。
     *
     * 反编译实证（A11 OnyxUI framework.jar + services.jar）：
     *  - 原生跨 Task 动画来自 res/anim/task_open_enter.xml 等，根 `<set>` 上明文声明
     *    `android:showWallpaper="true"` / `android:hasRoundedCorners="true"` / `android:zAdjustment="top"`；
     *  - `Animation(Context, AttributeSet)` 构造读 TypedArray（showWallpaper=index 12）写入
     *    [mShowWallpaper] 等私有字段；`AppTransition` 全程不调 setShowWallpaper；
     *  - `WallpaperController.findWallpaperTarget()` 判定读的正是
     *    `animatingContainer.getAnimation().getShowWallpaper()` → `Animation.getShowWallpaper()`
     *    → 返回 `mShowWallpaper`。
     * 而我们 `AnimationSet(false)` 走 `Animation()` 无参构造、不读 TypedArray，这些字段全默认
     * false/0 —— 这才是"原生有壁纸、替换后纯黑"的真正根因，与"魔改 ROM 吞反射"无关。
     *
     * 修法不再调 greylist/blacklist 方法（setShowWallpaper / setHasRoundedCorners 可能因
     * 隐藏 API 策略被 setAccessible 拒绝而静默失败），也不 hook 读取端方法，而是**直接按字段名
     * 读写**：original 的字段值原样搬到 set。这样原生带什么标志我们就带什么，开关关闭时
     * showWallpaper 写 false 保持纯黑语义。
     *
     * @return 复制是否成功（诊断日志区分「字段反射失败」与「设了仍黑」）。
     */
    private fun inheritWallpaperFlags(set: Animation, original: Any?, showWp: Boolean): Boolean {
        if (original !is Animation) return false
        val fields = listOf(
            "mShowWallpaper" to java.lang.Boolean.TYPE,
            "mHasRoundedCorners" to java.lang.Boolean.TYPE,
            "mZAdjustment" to java.lang.Integer.TYPE,
            "mDetachWallpaper" to java.lang.Boolean.TYPE,
            "mBackgroundColor" to java.lang.Integer.TYPE,
        )
        var copied = 0
        for ((name, type) in fields) {
            runCatching {
                val f = Animation::class.java.getDeclaredField(name).apply { isAccessible = true }
                val value = when (type) {
                    java.lang.Boolean.TYPE -> f.getBoolean(original)
                    java.lang.Integer.TYPE -> f.getInt(original)
                    else -> return@runCatching
                }
                if (name == "mShowWallpaper" && !showWp) {
                    // 开关关闭：壁纸标志强制写 false（其余标志仍继承原生）
                    f.setBoolean(set, false)
                } else when (type) {
                    java.lang.Boolean.TYPE -> f.setBoolean(set, value as Boolean)
                    java.lang.Integer.TYPE -> f.setInt(set, value as Int)
                    else -> return@runCatching
                }
                copied++
            }
        }
        return copied == fields.size
    }

    /** 读取任意 Animation 的 showWallpaper（诊断用；失败返回错误标记而非 null）。 */
    private fun peekShowWallpaper(a: Any?): Any = runCatching {
        val f = Animation::class.java.getDeclaredField("mShowWallpaper").apply { isAccessible = true }
        f.getBoolean(a)
    }.getOrElse { "err:${it.javaClass.simpleName}" }

    /**
     * 构造可自定义的 AnimationSet。每次新建 Interpolator，避免跨线程共享状态。
     *
     * 语义（enter 为 framework loadAnimation 的 boolean enter 参数）：
     *  - open + enter=true  → 新页滑入：起点 = openFrom(x,y,scale)，落点 = 原生 (0,0,100%)
     *  - open + enter=false → 旧页视差：起点原生 → 落点 = openParallax(x,y)；淡变落点用 open-par alpha
     *  - close + enter=false → 当前页滑出：起点原生 → 落点 = closeTo(x,y,scale)
     *  - close + enter=true  → 下层页回正：起点 = closeParallax(x,y) → 落点原生；淡变起点用 close-par alpha
     */
    private fun buildAnimation(
        module: XposedModule,
        isOpen: Boolean,
        enter: Boolean,
        rtl: Boolean,
        screenW: Int,
        screenH: Int,
        original: Any?,
    ): Animation {
        // 两档模板：0=景深、1=平移。配置键均由预设应用时全量写入，preset 只决定兜底默认值。
        val preset = readInt(module, NevisConfig.KEY_TT_PRESET, 1).coerceIn(0, 1)
        val classicPreset = preset == 0 // true=景深档的兜底数值，false=平移档

        // 本窗口是「主角」（新页滑入 / 当前页滑出）还是「配角视差」（旧页后退 / 下层回正）。
        val isMain = if (isOpen) enter else !enter

        // ---- 位移：x/y 两轴，单位=屏幕倍率百分整数（100=满屏=1.00x）----
        // 主角：进入调「起点」落点原生；退出调「落点」起点原生。
        // 视差：进入调落点(后退)；退出调起点(在左) → 落点原生。
        // ★ X 按当前屏宽、Y 按当前屏高换算，故同一配置在任意设备/横竖屏占屏比例一致，
        //   彻底解决 dp 在不同屏宽设备上观感不一的问题。
        val fromXPercent: Int
        val toXPercent: Int
        val fromYPercent: Int
        val toYPercent: Int
        when {
            isOpen && enter -> { // 进入·新页滑入：起点可调，落点原生
                fromXPercent = readInt(module, NevisConfig.KEY_TT_OPEN_FROM_X, if (classicPreset) DEF_SLIDE_RATIO else 0)
                fromYPercent = readInt(module, NevisConfig.KEY_TT_OPEN_FROM_Y, 0)
                toXPercent = 0; toYPercent = 0
            }
            isOpen && !enter -> { // 进入·旧页视差：起点原生，落点 = 视差
                fromXPercent = 0; fromYPercent = 0
                toXPercent = readInt(module, NevisConfig.KEY_TT_OPEN_PARALLAX_X, if (classicPreset) DEF_PARALLAX_RATIO else 0)
                toYPercent = readInt(module, NevisConfig.KEY_TT_OPEN_PARALLAX_Y, 0)
            }
            !isOpen && !enter -> { // 退出·当前页滑出：起点原生，落点可调
                fromXPercent = 0; fromYPercent = 0
                toXPercent = readInt(module, NevisConfig.KEY_TT_CLOSE_TO_X, if (classicPreset) DEF_SLIDE_RATIO else 0)
                toYPercent = readInt(module, NevisConfig.KEY_TT_CLOSE_TO_Y, 0)
            }
            else -> { // 退出·下层页回正：起点 = 视差(在左)，落点原生
                fromXPercent = readInt(module, NevisConfig.KEY_TT_CLOSE_PARALLAX_X, if (classicPreset) DEF_PARALLAX_RATIO else 0)
                fromYPercent = readInt(module, NevisConfig.KEY_TT_CLOSE_PARALLAX_Y, 0)
                toXPercent = 0; toYPercent = 0
            }
        }
        // RTL 下 X 取反；Y 不受 RTL 影响。百分整数 /100 × 当前屏幕边长 = ABSOLUTE 像素。
        val sign = if (rtl) -1f else 1f
        val fromX = sign * screenW * fromXPercent / 100f
        val toX = sign * screenW * toXPercent / 100f
        val fromY = screenH * fromYPercent / 100f
        val toY = screenH * toYPercent / 100f

        // ---- 本窗口对应的曲线段：贝塞尔 / 时长，4 段各自独立 ----
        val seg = pickSeg(isOpen, enter)
        // 时长：段内独立，固定 1~2000ms（已取消「跟随系统」档）。系统默认兜底 400ms = framework scale 段实测。
        val duration = readInt(module, seg.duration, if (classicPreset) DEF_DURATION_MS.toInt() else 400)
            .coerceIn(1, 2000).toLong()
        // 淡变时长 = 本窗口对应曲线段总时长 × 倍率（严格跟随动画总时长，绝不独立固定毫秒）。
        //   倍率为百分整数 1~100（100=1.00x）。前景页用 main 段倍率、下层页用 par 段倍率，
        //   与各自窗口的 duration（该段总时长）相乘 —— 前景淡入/淡出与下层淡变
        //   时长本就不同，故解耦为 4 个倍率键。
        val fadeRatioKey = if (isOpen) NevisConfig.KEY_TT_OPEN_FADE else NevisConfig.KEY_TT_CLOSE_FADE
        val fadeRatio = readInt(module, fadeRatioKey, if (classicPreset) 67 else 42).coerceIn(1, 100)
        val fadeMs = (duration * fadeRatio / 100f).toLong().coerceIn(1L, 5000L)
        val mainFadeRatioKey = if (isOpen) NevisConfig.KEY_TT_OPEN_MAIN_FADE else NevisConfig.KEY_TT_CLOSE_MAIN_FADE
        val mainFadeRatio = readInt(module, mainFadeRatioKey, if (classicPreset) 67 else 13).coerceIn(1, 100)
        val mainFadeMs = (duration * mainFadeRatio / 100f).toLong().coerceIn(1L, 5000L)

        // 曲线：本段贝塞尔控制点。-1=跟随系统（EasingCurve 用默认横坐标 / 中性曲度）；否则 0~100。
        val y1 = readInt(module, seg.bezierY1, if (classicPreset) 70 else -1)
        val y2 = readInt(module, seg.bezierY2, -1)
        val x1 = readInt(module, seg.bezierX1, if (classicPreset) 5 else -1)
        val x2 = readInt(module, seg.bezierX2, if (classicPreset) 10 else 100)
        val motion = EasingCurve.interpolator(y1, y2, x1, x2)
        // 精细调节：5 路独立曲线（key 程序生成，不占 ConfigStore 注册位）。总体模式行为不变。
        val fc = FineCurve.resolve({ k, d -> readInt(module, k, d) }, seg.prefix, duration.toInt())

        // ---- 旋转 + 锚点（v0.4.53：复用 ScreenRotationHooks 写法）----
        // 锚点 = 相对自身中心的倍率偏移：0=中心(0.5)，±100=±1 倍自身宽高，范围 -3x~3x（±300）；
        // 旋转与缩放共用本段锚点作为 pivot，位移仍按屏幕倍率独立计算。
        val pivotX = 0.5f + readInt(module, seg.pivotX, 0).coerceIn(-300, 300) / 100f
        val pivotY = 0.5f + readInt(module, seg.pivotY, 0).coerceIn(-300, 300) / 100f
        // 旋转角 = 绝对角度（度），不叠加任何系统默认；正数跟随系统方向（Android 约定顺时针为正），
        // 负值反向。跨 Task 转场没有原生旋转基准，故以本段 enter 语义决定 from/to 两端：
        //   enter=true（落位/回正的层）：from=角度 → to=0；enter=false（离场的层）：from=0 → to=角度。
        // 与 ScreenRotationHooks 的「enter 层 from 角→0 / exit 层 0→to 角」完全同构。
        val configuredAngle = readInt(module, seg.rotate, 0).coerceIn(-180, 180).toFloat()
        val dirSign = 1f // 正数跟随系统（Android 顺时针为正）方向；负值由配置自身带符号表达
        val effectiveAngle = configuredAngle * dirSign
        val rotFrom = if (enter) effectiveAngle else 0f
        val rotTo = if (enter) 0f else effectiveAngle

        // 诊断日志：门控跟随「详细日志」（原独立 at_diag 开关已删除），避免刷屏。
        // 打印每个窗口的 transit/enter/主角or视差、位移倍率(%)与换算后的实际 px、
        // 当前屏幕宽高，装机对比 enter/exit 两组。
        if (readBool(module, NevisConfig.KEY_VERBOSE_LOG, false)) {
            NevisLog.i(
                TAG,
                "event=at_diag open=$isOpen enter=$enter main=$isMain seg=${seg.duration} " +
                    "fromPct=($fromXPercent,$fromYPercent) toPct=($toXPercent,$toYPercent) " +
                    "fromPx=($fromX,$fromY) toPx=($toX,$toY) rtl=$rtl " +
                    "screen=(${screenW}x${screenH}) dur=$duration " +
                    "angle=$configuredAngle eff=$effectiveAngle pivot=($pivotX,$pivotY)"
            )
        }

        val set = AnimationSet(false)
        // ★ v0.4.78 关键修复：绝不调用 AnimationSet#setDuration()。
        //   AOSP AnimationSet.setDuration() 会打上 PROPERTY_DURATION_MASK，播放前
        //   propagateProperties() 据此把【每个】子动画的 duration 强制覆盖成 set 的 duration。
        //   alpha 淡变单独算出的时长（mainFadeMs / fadeMs = 不透明度播放速度）因此被吞掉 ——
        //   正是「总体调节下不透明度播放速度怎么调都没反应」的根因。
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
        // v0.4.79 根治：从原生动画 original 复制全套 @hide 标志字段（含 showWallpaper /
        // hasRoundedCorners / zAdjustment / detachWallpaper / backgroundColor）到自建 set。
        // 原生这些值来自 task_open/exit.xml 的 <set> 属性，framework 判定壁纸时读的正是
        // Animation#mShowWallpaper —— 我们此前纯代码构造丢失此标志才是纯黑根因。
        val showWp = readInt(module, NevisConfig.KEY_TT_SHOW_WALLPAPER, 1) == 1
        val wpApplied = inheritWallpaperFlags(set, original, showWp)
        // 圆角开关关闭时，继承来的 mHasRoundedCorners=true 需显式写回 false，否则开关失效。
        if (readInt(module, NevisConfig.KEY_TT_ROUNDED_CORNERS, 1) != 1) {
            runCatching {
                Animation::class.java.getDeclaredField("mHasRoundedCorners")
                    .apply { isAccessible = true }
                    .setBoolean(set, false)
            }
        }
        if (readBool(module, NevisConfig.KEY_VERBOSE_LOG, false)) {
            NevisLog.i(
                TAG,
                "event=tt_wallpaper switch=$showWp inherited=$wpApplied " +
                    "origShow=${peekShowWallpaper(original)} nowShow=${peekShowWallpaper(set)} " +
                    "open=$isOpen enter=$enter"
            )
        }
        // 主角窗口（新页滑入 / 当前页滑出）必须在上层。
        if (isMain) set.zAdjustment = Animation.ZORDER_TOP

        // 旋转：绝对角度（不叠加系统默认），enter 层 角→0 / exit 层 0→角；绕本段锚点旋转，
        // 与缩放共用同一 pivot（v0.4.53，与 ScreenRotationHooks 严格同构）。角度 0 则不加动画。
        if (effectiveAngle != 0f) {
            val rotate = RotateAnimation(
                rotFrom, rotTo,
                Animation.RELATIVE_TO_SELF, pivotX,
                Animation.RELATIVE_TO_SELF, pivotY,
            )
            FineCurve.style(fc, rotate, FineCurve.DIM_ROT, motion, duration)
            set.addAnimation(rotate)
        }

        // 缩放：4 段各自独立（与位移/曲线同段），另一端固定 100% 原生。
        //   - OPEN_MAIN  进入·新页滑入：起点缩放 → 原生 100%
        //   - OPEN_PAR   进入·旧页视差：原生 100% → 视差落点缩放
        //   - CLOSE_MAIN 退出·当前页滑出：原生 100% → 落点缩放
        //   - CLOSE_PAR  退出·下层页回正：视差起点缩放 → 原生 100%
        // ★ 缩放接入本段统一曲线 motion（v321：此前错用线性插值，故缩放与位移观感不一致）。
        val scaleFrom: Float
        val scaleTo: Float
        when {
            isOpen && enter -> { // OPEN_MAIN
                scaleFrom = readInt(module, NevisConfig.KEY_TT_OPEN_SCALE, 100).coerceIn(30, 200) / 100f
                scaleTo = 1f
            }
            isOpen && !enter -> { // OPEN_PAR
                scaleFrom = 1f
                scaleTo = readInt(module, NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE, 100).coerceIn(30, 200) / 100f
            }
            !isOpen && !enter -> { // CLOSE_MAIN
                scaleFrom = 1f
                scaleTo = readInt(module, NevisConfig.KEY_TT_CLOSE_SCALE, 100).coerceIn(30, 200) / 100f
            }
            else -> { // CLOSE_PAR
                scaleFrom = readInt(module, NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE, 100).coerceIn(30, 200) / 100f
                scaleTo = 1f
            }
        }
        if (scaleFrom != 1f || scaleTo != 1f) {
            val scale = ScaleAnimation(
                scaleFrom, scaleTo,
                scaleFrom, scaleTo,
                Animation.RELATIVE_TO_SELF, pivotX,
                Animation.RELATIVE_TO_SELF, pivotY,
            )
            FineCurve.style(fc, scale, FineCurve.DIM_SCALE, motion, duration)
            set.addAnimation(scale)
        }

        // 淡变端点不透明度：4 类窗口各自独立，取代原「前景硬编码 0↔1 + 下层 scrim 压暗」。
        //   跨 Task 转场背景本就是黑的，下层页直接用自身 alpha 淡变即可，无需 scrim 遮罩。
        //   - OPEN_MAIN  进入·新页：起点可调 → 落点恒 100（淡入）
        //   - OPEN_PAR   进入·旧页视差：起点恒 100 → 落点可调（被覆盖而变暗/淡出）
        //   - CLOSE_MAIN 退出·当前页：起点恒 100 → 落点可调（淡出）
        //   - CLOSE_PAR  退出·下层回正：起点可调 → 落点恒 100（由暗/透明恢复）
        //   时长：前景(main) 用 mainFadeMs、下层(par) 用 fadeMs（各自倍率，互不干扰）。
        val alphaFrom: Float
        val alphaTo: Float
        val alphaMs: Long
        when {
            isOpen && enter -> { // OPEN_MAIN
                alphaFrom = readInt(module, NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM, 0).coerceIn(0, 100) / 100f
                alphaTo = 1f
                alphaMs = mainFadeMs
            }
            isOpen && !enter -> { // OPEN_PAR：起点恒 100 → 落点可调（framework activity_open_exit alpha 1.0→0.4，默认 40）
                alphaFrom = 1f
                alphaTo = readInt(module, NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO, 40).coerceIn(0, 100) / 100f
                alphaMs = fadeMs
            }
            !isOpen && !enter -> { // CLOSE_MAIN
                alphaFrom = 1f
                alphaTo = readInt(module, NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO, 0).coerceIn(0, 100) / 100f
                alphaMs = mainFadeMs
            }
            else -> { // CLOSE_PAR：起点可调（由暗/透明恢复）→ 落点恒 100
                alphaFrom = readInt(module, NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM, 100).coerceIn(0, 100) / 100f
                alphaTo = 1f
                alphaMs = fadeMs
            }
        }
        // 100→100 即无淡变，不加动画（避免空动画干扰原生）。
        if (alphaFrom != 1f || alphaTo != 1f) {
            val alpha = AlphaAnimation(alphaFrom, alphaTo)
            // 总体模式=线性淡变×淡变倍率（旧行为）；精细模式=不透明度曲线自身速率。
            FineCurve.style(fc, alpha, FineCurve.DIM_ALPHA, LinearInterpolator(), alphaMs)
            set.addAnimation(alpha)
        }
        // ★ 动画添加顺序 = 矩阵复合层级：framework AnimationSet 倒序遍历子动画，Transformation.compose 用 preConcat ⇒ 【最后 add 者最外层、最后作用于点】。
        //   故 translate 必须【最后】add，使复合矩阵 M = T·(S·R·A)：旋转/缩放绕锚点（不动点）先作用，整体位移 T 最后作用 → 位移把窗口连同锚点一起搬走。
        //   （v0.4.75 修正：旧注释误作「最早 add 者最后作用于点」，把 translate 放第一，
        //     导致位移最内层先作用、锚点固定在屏幕中心不随窗口走。）
        //   精细模式：X/Y 各自独立曲线与速率，拆成两条 TranslateAnimation（仍都在最后 add）。
        if (fc.isFine) {
            if (fromX != 0f || toX != 0f) {
                val tx = TranslateAnimation(
                    Animation.ABSOLUTE, fromX,
                    Animation.ABSOLUTE, toX,
                    Animation.ABSOLUTE, 0f,
                    Animation.ABSOLUTE, 0f,
                )
                FineCurve.style(fc, tx, FineCurve.DIM_X, motion, duration)
                set.addAnimation(tx)
            }
            if (fromY != 0f || toY != 0f) {
                val ty = TranslateAnimation(
                    Animation.ABSOLUTE, 0f,
                    Animation.ABSOLUTE, 0f,
                    Animation.ABSOLUTE, fromY,
                    Animation.ABSOLUTE, toY,
                )
                FineCurve.style(fc, ty, FineCurve.DIM_Y, motion, duration)
                set.addAnimation(ty)
            }
        } else {
            val translate = TranslateAnimation(
                Animation.ABSOLUTE, fromX,
                Animation.ABSOLUTE, toX,
                Animation.ABSOLUTE, fromY,
                Animation.ABSOLUTE, toY,
            )
            style(translate, duration, motion)
            set.addAnimation(translate)
        }

        return set
    }

    private fun style(a: Animation, duration: Long, interpolator: Interpolator) {
        a.duration = duration
        a.interpolator = interpolator
        a.setFillEnabled(true)
        a.fillBefore = true
        a.fillAfter = true
    }
}

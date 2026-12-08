package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.res.Resources
import android.graphics.Point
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
 * 「自定义亮屏解锁进入应用界面动画」——framework（system_server）侧实现。
 *
 * ## 场景界定（与项目其它动画严格区分）
 * 亮屏状态下解锁后进入应用界面：Keyguard 正在消失（Keyguard going away），
 * 其下方某个应用窗口从自定义的「起点」放大到原生落点。与以下三套动画物理隔离：
 *  - [ActivityTransitionAnimHooks]：同 Task 跨 Activity 转场（transit 6/7）；
 *  - ScreenRotationHooks：整屏旋转资源（AnimationUtils#loadAnimation 白名单）；
 *  - CSE 参考项目的「类 Pixel 进入桌面动画」（本模块不涉及）。
 *
 * ## hook 落点（framework / system_server）
 * Android 11 中「解锁进入应用」与「解锁进入桌面」走 AppTransition 的 keyguard 系列 transit：
 *  - 20 = TRANSIT_KEYGUARD_GOING_AWAY —— 解锁进入应用窗口（★ 我们唯一接管的分支）
 *  - 21 = TRANSIT_KEYGUARD_GOING_AWAY_ON_WALLPAPER —— 解锁进入桌面/壁纸（Launcher3），
 *    framework 在 DisplayContent#handleNonAppWindowsInTransition 里以
 *    `transit == TRANSIT_KEYGUARD_GOING_AWAY_ON_WALLPAPER` 作为桌面侧(onWallpaper)动画分支。
 * 二者都在 `AppTransition#loadAnimation(attrs, transit, enter, appTransitionType)` 为每个窗口
 * 加载 enter/exit 动画。我们挂同一方法，gate **仅取 transit==20 且 enter=true**：只接管
 * 「进入应用窗口」的 enter 动画；transit 21 桌面侧、keyguard 退出、非 keyguard transit
 * 一律原样放行 —— 绝不 hook 到 Launcher3 桌面动画链路（0.4.68 修复：此前误把 21 也算入）。
 *
 * > setId=nevis_screen_on_unlock / priority=0x2E，与跨 Activity(0x32) 白名单不重叠，互不覆盖。
 *
 * ## 动画语义（单段：只调起点，落点固定原生）
 * 用户明确要求：**落点与销毁动画后的窗口位置一致（原生 0,0,100%,0°,100%），确保连贯性，
 * 只需修改动画起点**。因此本 hook 构造的 AnimationSet 只有一组「起点→原生」关键帧：
 *  - translate：from(fromX%屏宽, fromY%屏高) → (0,0)
 *  - rotate：from 配置角 → 0°（绕锚点）
 *  - scale：from 配置缩放 → 100%（绕锚点）
 *  - alpha：from 配置不透明度 → 100%
 * 动画添加顺序＝矩阵复合顺序（AnimationSet 用 postConcat，最早 add 者最后作用于点）：
 * translate 第一个 add，使 M = T·R·S —— 旋转/缩放绕锚点（不动点），随后整体被位移搬走。
 * 位移按当前屏幕宽高换算（%屏宽/高），任意设备/横竖屏占屏比例一致；RTL 下 X 取反。
 * 旋转角＝绝对角度（不叠加系统默认），缩放另一端固定 100%。
 *
 * ## 预设 / 安全边界（与两个兄弟功能同构）
 * - 总开关默认 false，受 master 门控；关闭时直接返回原 Animation。
 * - 两档模板：preset=0「MIUI」（0.4.76 更新）、preset=1「旋转落下」；总开关一开就套用对应 su_ 数值。
 *   旧版「preset==1 放行原生」已废弃——放行会让模板失效。
 * - 恒先 `chain.proceed()`，构造新动画出任何异常都原样返回。
 * - 排除自定义 overridePendingTransition / RemoteAnimation（mNextAppTransitionType != 0）。
 * - `setHasRoundedCorners(true)`、fillBefore/fillAfter 保留；ExceptionMode.PASSTHROUGH。
 */
object ScreenOnUnlockAnimHooks {

    private const val TAG = "Nevis.ScrUnlock"

    /** Keyguard 消失系列 transit（常量取自 framework WindowManager / AppTransition，A11）。 */
    /** 解锁进入应用窗口：唯一接管分支。 */
    private const val TRANSIT_KEYGUARD_GOING_AWAY = 20
    /** 解锁进入桌面/壁纸（Launcher3）：framework 桌面侧动画分支，明确放行、不 hook。 */
    private const val TRANSIT_KEYGUARD_GOING_AWAY_ON_WALLPAPER = 21

    /** 兜底默认＝MIUI 预设（0.4.76 更新，prefs 尚未写入时也能出效果，与 suPresetValues(0) 严格一致）。 */
    private const val DEF_SCALE = 85
    private const val DEF_ALPHA = 100
    private const val DEF_FADE = 100
    private const val DEF_BX1 = 5
    private const val DEF_BY1 = 50
    private const val DEF_BX2 = 10
    private const val DEF_BY2 = 100
    private const val DEF_DUR = 400L

    /** keyguard going away 动画标志位：NO_ANIMATIONS = 0x2（息屏解锁置位，亮屏解锁不置位）。 */
    private const val KEYGUARD_GOING_AWAY_FLAG_NO_ANIMATIONS = 0x2

    @Volatile private var installed = false
    private var fNextAppTransitionType: Field? = null
    private var fNextAppTransitionFlags: Field? = null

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
            fNextAppTransitionFlags = runCatching {
                cls.getDeclaredField("mNextAppTransitionFlags").apply { isAccessible = true }
            }.getOrNull()
            module.hook(target)
                .setId("nevis_screen_on_unlock")            // 与 nevis_activity_transition 不同 id
                .setPriority(0x2E)                          // 略低于跨 Activity(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain -> handle(module, chain) }
            installed = true
            NevisLog.i(
                TAG,
                "event=scr_unlock_install result=ok " +
                    "typeField=${if (fNextAppTransitionType != null) "yes" else "no"} " +
                    "flagsField=${if (fNextAppTransitionFlags != null) "yes" else "no"}"
            )
        }.onFailure {
            NevisLog.e(TAG, "event=scr_unlock_install result=fail", it)
        }
    }

    // ------------------------------------------------------------ 配置读取（hot reload）

    /** 每次转场实时读配置：缓存优先（含广播推送），远程偏好兜底。 */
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
            readBool(module, NevisConfig.KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM, false)

    // ------------------------------------------------------------ 拦截主体

    private fun handle(module: XposedModule, chain: XposedInterface.Chain): Any? {
        // 恒先 proceed 执行原方法（框架内部已有异常保护），后续任何判断失败都返回原生，fail-safe。
        val original = chain.proceed()
        return try {
            if (!switchOn(module)) return original
            if (original == null) return original

            // 两档模板：0=MIUI（0.4.76 更新）、1=旋转落下；总开关一开就套用对应数值，不放行原生。
            val preset = readInt(module, NevisConfig.KEY_SU_PRESET, 1).coerceIn(0, 1)

            val args = chain.getArgs()
            if (args.size < 3) return original
            // loadAnimation(attrs, transit, enter, appTransitionType)
            val transit = (args[1] as? Number)?.toInt() ?: return original
            val enter = args[2] as? Boolean ?: return original
            // ★ 只接管「解锁进入应用窗口」这一支（transit 20）。
            //   transit 21 = 进入桌面/壁纸（Launcher3），framework 用它区分桌面侧动画链路，
            //   显式排除、原样放行，不再 hook 桌面。keyguard 退出、非 keyguard transit 同样放行。
            if (transit == TRANSIT_KEYGUARD_GOING_AWAY_ON_WALLPAPER ||
                transit != TRANSIT_KEYGUARD_GOING_AWAY || !enter) return original

            // 自定义 overridePendingTransition / RemoteAnimation 分支：原 Animation 挂了回调，
            // 替换会丢回调导致卡死，必须放行。字段读失败一律放行。
            val self = runCatching { chain.thisObject }.getOrNull() ?: return original
            val f = fNextAppTransitionType ?: return original
            val customType = runCatching { f.getInt(self) }.getOrNull() ?: return original
            if (customType != 0) return original

            // ★ 链路互斥（修复"两条动画链路打架"）：
            //   loadAnimation（本 hook，上层）内部会调用 loadKeyguardExitAnimation（息屏 hook，下层），
            //   所以同一次解锁转场会先后经过两条 hook。若不区分，上层亮屏动画会用 su_ 参数覆盖下层
            //   刚生成的息屏动画 —— 这就是"息屏解锁被勾到上层链路"的根源。
            //   区分信号 = mNextAppTransitionFlags 的 NO_ANIMATIONS(0x2)：
            //     息屏解锁（屏幕从熄灭态点亮）→ 该位置位 → 本上层 hook 放行，交给我方的息屏 hook 独占；
            //     亮屏解锁（屏幕常亮滑动解锁）→ 该位不置位 → 本 hook 正常接管。
            //   字段读失败时按"非息屏"处理（保持亮屏原有行为），不阻断亮屏功能。
            val flagsField = fNextAppTransitionFlags
            if (flagsField != null) {
                val flags = runCatching { flagsField.getInt(self) }.getOrNull()
                if (flags != null && (flags and KEYGUARD_GOING_AWAY_FLAG_NO_ANIMATIONS) != 0) {
                    NevisLog.i(TAG, "event=scr_unlock_yield_to_off transit=$transit flags=$flags")
                    return original
                }
            }

            val (screenW, screenH) = currentScreenPx(args)
            buildAnimation(module, isRtl(), screenW, screenH, preset == 0)
        } catch (t: Throwable) {
            NevisLog.w(TAG, "event=scr_unlock result=fail err=${t.javaClass.simpleName}")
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
            val point = Point()
            runCatching {
                display.javaClass
                    .getMethod("getRealSize", Point::class.java)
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

    /** @hide API：Animation#setHasRoundedCorners(true)。 */
    private fun enableRoundedCorners(set: Animation) {
        runCatching {
            Animation::class.java
                .getDeclaredMethod("setHasRoundedCorners", java.lang.Boolean.TYPE)
                .apply { isAccessible = true }
                .invoke(set, true)
        }
    }

    /**
     * 构造单段自定义动画：起点可调 → 落点固定原生 (0,0,100%,0°,100%)。
     *
     * @param miuiPreset true=MIUI 档(preset=0)，贝塞尔/缩放/不透明度缺省回落到 MIUI 基准；
     *        false=旋转落下档(preset=1)，缺省回落到中性基准。用户 su_ 值始终优先覆盖。
     */
    private fun buildAnimation(
        module: XposedModule,
        rtl: Boolean,
        screenW: Int,
        screenH: Int,
        miuiPreset: Boolean,
    ): Animation {
        // ---- 起点位移：%屏宽/高（100=满屏），落点原生 (0,0) ----
        val fromXPercent = readInt(module, NevisConfig.KEY_SU_FROM_X, 0).coerceIn(-200, 200)
        val fromYPercent = readInt(module, NevisConfig.KEY_SU_FROM_Y, 0).coerceIn(-200, 200)
        val sign = if (rtl) -1f else 1f
        val fromX = sign * screenW * fromXPercent / 100f
        val fromY = screenH * fromYPercent / 100f

        // ---- 本段曲线：贝塞尔 4 点 + 时长（总体模式基准）----
        // ★ v377：与息屏 hook 对称修复——缺省统一为预设基准(5/50/10/100)，不再随 preset 回落 -1。
        //   根因同息屏：ConfigStore 默认恰等于预设值 → 选预设时这几个 key 不 dirty → 从不落盘；
        //   hook 读缺省若为 -1（中性曲线）就与 UI 预览的 5/50/10/100 永远不一致。
        //   落盘的用户值（含主动设的 -1 跟随系统）仍优先覆盖。
        val y1 = readInt(module, NevisConfig.KEY_SU_BY1, DEF_BY1)
        val y2 = readInt(module, NevisConfig.KEY_SU_BY2, DEF_BY2)
        val x1 = readInt(module, NevisConfig.KEY_SU_BX1, DEF_BX1)
        val x2 = readInt(module, NevisConfig.KEY_SU_BX2, DEF_BX2)
        val duration = readInt(module, NevisConfig.KEY_SU_DUR, DEF_DUR.toInt())
            .coerceIn(1, 2000).toLong()
        val motion: Interpolator = EasingCurve.interpolator(y1, y2, x1, x2)
        // 精细调节：5 路独立曲线（key 程序生成，不占 ConfigStore 注册位）。总体模式行为不变。
        val fc = FineCurve.resolve({ k, d -> readInt(module, k, d) }, "su", duration.toInt())

        // 淡变时长 = 动画总时长 × 倍率（严格跟随总时长）。
        val fadeRatio = readInt(module, NevisConfig.KEY_SU_FADE, DEF_FADE).coerceIn(1, 100)
        val fadeMs = (duration * fadeRatio / 100f).toLong().coerceIn(1L, 5000L)

        // ---- 旋转 + 缩放共用锚点：相对自身中心的倍率偏移 0=中心，±100=±1 倍自身宽高（±3x）----
        val pivotX = 0.5f + readInt(module, NevisConfig.KEY_SU_PIVOT_X, 0).coerceIn(-300, 300) / 100f
        val pivotY = 0.5f + readInt(module, NevisConfig.KEY_SU_PIVOT_Y, 0).coerceIn(-300, 300) / 100f

        // 旋转角＝绝对度数（不叠加系统默认），起点=角 → 落点回正 0°；配置 0 则不加动画。
        val angle = readInt(module, NevisConfig.KEY_SU_ROTATE, 0).coerceIn(-180, 180).toFloat()

        // 起点缩放 → 落点恒 100%；=100% 则不加动画。
        val scaleFrom = readInt(module, NevisConfig.KEY_SU_SCALE, if (miuiPreset) DEF_SCALE else 100)
            .coerceIn(30, 200) / 100f
        // 起点不透明度 → 落点恒 100%；=100 则不加动画。
        val alphaFrom = readInt(module, NevisConfig.KEY_SU_ALPHA, if (miuiPreset) DEF_ALPHA else 100)
            .coerceIn(0, 100) / 100f

        if (readBool(module, NevisConfig.KEY_VERBOSE_LOG, false)) {
            NevisLog.i(
                TAG,
                "event=scr_unlock_diag fromPct=($fromXPercent,$fromYPercent) " +
                    "fromPx=($fromX,$fromY) scale=$scaleFrom angle=$angle " +
                    "alpha=$alphaFrom pivot=($pivotX,$pivotY) dur=$duration fade=$fadeMs " +
                    "bezier=($x1,$y1,$x2,$y2) rtl=$rtl screen=(${screenW}x${screenH})"
            )
        }

        val set = AnimationSet(false)
        // ★ v0.4.78 关键修复：绝不调用 AnimationSet#setDuration()。
        //   AOSP AnimationSet.setDuration() 会打上 PROPERTY_DURATION_MASK，播放前
        //   propagateProperties() 据此把【每个】子动画的 duration 强制覆盖成 set 的 duration。
        //   alpha 淡变单独算出的 fadeMs（= 不透明度播放速度）因此被吞掉 ——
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
        enableRoundedCorners(set)
        set.zAdjustment = Animation.ZORDER_TOP // 进入的应用窗口是主角，必须在上层

        if (angle != 0f) {
            val rotate = RotateAnimation(
                angle, 0f,
                Animation.RELATIVE_TO_SELF, pivotX, Animation.RELATIVE_TO_SELF, pivotY,
            )
            FineCurve.style(fc, rotate, FineCurve.DIM_ROT, motion, duration)
            set.addAnimation(rotate)
        }
        if (scaleFrom != 1f) {
            val scale = ScaleAnimation(
                scaleFrom, 1f, scaleFrom, 1f,
                Animation.RELATIVE_TO_SELF, pivotX, Animation.RELATIVE_TO_SELF, pivotY,
            )
            FineCurve.style(fc, scale, FineCurve.DIM_SCALE, motion, duration)
            set.addAnimation(scale)
        }
        if (alphaFrom != 1f) {
            val alpha = AlphaAnimation(alphaFrom, 1f)
            // 总体模式=线性淡变×淡变倍率（旧行为）；精细模式=不透明度曲线自身速率。
            FineCurve.style(fc, alpha, FineCurve.DIM_ALPHA, LinearInterpolator(), fadeMs)
            set.addAnimation(alpha)
        }
        // ★ translate 必须【最后】add（v0.4.75 修正）：framework AnimationSet 倒序 + preConcat，最后 add 者最外层。
        //   位移 T 最后作用 → 旋转/缩放绕锚点先作用、整体再被位移搬走 → 锚点随窗口走。
        //   精细模式：X/Y 各自独立曲线与速率，拆成两条单向 TranslateAnimation（仍都在最后 add）。
        if (fc.isFine) {
            if (fromX != 0f) {
                val tx = TranslateAnimation(
                    Animation.ABSOLUTE, fromX, Animation.ABSOLUTE, 0f,
                    Animation.ABSOLUTE, 0f, Animation.ABSOLUTE, 0f,
                )
                FineCurve.style(fc, tx, FineCurve.DIM_X, motion, duration)
                set.addAnimation(tx)
            }
            if (fromY != 0f) {
                val ty = TranslateAnimation(
                    Animation.ABSOLUTE, 0f, Animation.ABSOLUTE, 0f,
                    Animation.ABSOLUTE, fromY, Animation.ABSOLUTE, 0f,
                )
                FineCurve.style(fc, ty, FineCurve.DIM_Y, motion, duration)
                set.addAnimation(ty)
            }
        } else if (fromX != 0f || fromY != 0f) {
            val translate = TranslateAnimation(
                Animation.ABSOLUTE, fromX, Animation.ABSOLUTE, 0f,
                Animation.ABSOLUTE, fromY, Animation.ABSOLUTE, 0f,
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

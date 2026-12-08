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
 * 「自定义息屏解锁进入应用界面动画」——framework（system_server）侧实现。
 *
 * ## 场景界定（与项目其它动画严格区分）
 * 息屏状态下解锁后进入应用界面：Keyguard 正在消失（Keyguard going away），
 * 其下方某个应用窗口从自定义的「起点」放大到原生落点。与以下三套动画物理隔离：
 *  - [ActivityTransitionAnimHooks]：同 Task 跨 Activity 转场（transit 6/7）；
 *  - ScreenOnUnlockAnimHooks：亮屏解锁进入应用（也走 keyguard transit，但独立开关/配置）；
 *  - ScreenRotationHooks：整屏旋转资源（AnimationUtils#loadAnimation 白名单）。
 *
 * ## hook 落点（framework / system_server）—— v0.5.4 起与亮屏同落点，flags 严格互斥
 * 历史：早期挂在 AppTransition#loadKeyguardExitAnimation(int)（keyguard 退场内部辅助方法），
 * 但该方法返回的 Animation 会被上层公共入口 AppTransition#loadAnimation 的 NO_ANIMATIONS 分支
 * 再次处理/覆盖；息屏场景（mNextAppTransitionFlags 的 0x2 置位）下最终应用到窗口的仍是系统默认
 * lock_screen_behind_enter 资源 —— 这正是「自定义曲线没定义到、改完仍播放默认动画」的根因。
 *
 * v0.5.4 按设计要求「对比隔壁亮屏实现并搬过来」：改为与亮屏 hook 完全相同的落点
 * `AppTransition#loadAnimation(attrs, transit, enter, appTransitionType)`，直接替换最终返回给窗口的
 * enter 动画；两条 hook 用 mNextAppTransitionFlags 的 NO_ANIMATIONS(0x2) 严格互斥：
 *  - 息屏解锁（0x2 置位）→ 亮屏 hook(0x2E) 放行，本 hook(0x2D) 接管，套用 so_ 配置；
 *  - 亮屏解锁（0x2 不置位）→ 本 hook 原样回传，亮屏 hook 接管，套用 su_ 配置；
 *  - flags 读不到 → 本 hook 按「亮屏」处理放行，交给亮屏 hook，避免双方同时接管。
 * libxposed 的 intercept 链为串行 proceed：高优先级亮屏 hook 先跑，其 chain.proceed() 返回本 hook
 * 的结果；本 hook 在亮屏场景原样回传 chain.proceed() 的结果，不覆盖亮屏的自定义动画。
 *
 * > setId=nevis_screen_off_unlock / priority=0x2D，与亮屏解锁(0x2E)、跨Activity(0x32) 均不重叠。
 *
 * ## 动画语义（单段：只调起点，落点固定原生）
 * 落点与销毁动画后的窗口位置一致（原生 0,0,100%,0°,100%），只修改动画起点：
 *  - translate：from(fromX%屏宽, fromY%屏高) → (0,0)
 *  - rotate：from 配置角 → 0°（绕锚点）
 *  - scale：from 配置缩放 → 100%（绕锚点）
 *  - alpha：from 配置不透明度 → 100%
 * 动画添加顺序＝矩阵复合顺序（AnimationSet 用 postConcat）：translate 最先 add → M = T·R·S。
 * 位移按当前屏幕宽高换算（%屏宽/高），横竖屏一致；RTL 下 X 取反。旋转角为绝对角度。
 *
 * ## 预设 / 安全边界（与兄弟功能同构）
 * - 总开关默认 false，受 master 门控；关闭时直接返回原 Animation。
 * - 两档模板：preset=0「MIUI」（0.4.76 更新）、preset=1「旋转落下」；总开关一开就套用对应 so_ 数值。
 *   旧版「preset==1 放行原生」已废弃——放行会让模板失效。
 * - 恒先 `chain.proceed()`，构造新动画出任何异常都原样返回。
 * - 排除自定义 overridePendingTransition / RemoteAnimation（mNextAppTransitionType != 0）。
 * - `setHasRoundedCorners(true)`、fillBefore/fillAfter 保留；ExceptionMode.PASSTHROUGH。
 */
object ScreenOffUnlockAnimHooks {

    private const val TAG = "Nevis.ScrOffUnlock"

    /** Keyguard 消失系列 transit（常量取自 framework WindowManager / AppTransition，A11）。 */
    /** 解锁进入应用窗口：唯一接管分支。 */
    private const val TRANSIT_KEYGUARD_GOING_AWAY = 20
    /** 解锁进入桌面/壁纸（Launcher3）：framework 桌面侧动画分支，明确放行、不 hook。 */
    private const val TRANSIT_KEYGUARD_GOING_AWAY_ON_WALLPAPER = 21

    /** keyguard going away 动画标志位：NO_ANIMATIONS = 0x2（息屏解锁置位，亮屏解锁不置位）。 */
    private const val KEYGUARD_GOING_AWAY_FLAG_NO_ANIMATIONS = 0x2

    /** 兜底默认＝MIUI 预设（0.4.76 更新，prefs 尚未写入时也能出效果，与 soPresetValues(0) 严格一致）。 */
    private const val DEF_SCALE = 85
    private const val DEF_ALPHA = 100
    private const val DEF_FADE = 100
    private const val DEF_BX1 = 5
    private const val DEF_BY1 = 50
    private const val DEF_BX2 = 10
    private const val DEF_BY2 = 100
    private const val DEF_DUR = 400L

    @Volatile private var installed = false
    private var fNextAppTransitionType: Field? = null
    private var fNextAppTransitionFlags: Field? = null

    fun install(module: XposedModule, cl: ClassLoader) {
        if (installed) return
        runCatching {
            val cls = cl.loadClass("com.android.server.wm.AppTransition")
            // ★ v0.5.4：与亮屏 hook 同落点——公共入口 loadAnimation（所有 keyguard 窗口转场汇聚点）。
            //   直接用 flags 精确互斥，不再碰 loadKeyguardExitAnimation（其内部返回值会被上层覆盖）。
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
                .setId("nevis_screen_off_unlock")           // 与亮屏(nevis_screen_on_unlock)不同 id
                .setPriority(0x2D)                          // 略低于亮屏(0x2E)，与跨Activity(0x32)不重叠
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain -> handle(module, chain) }
            installed = true
            NevisLog.i(
                TAG,
                "event=scr_off_unlock_install result=ok " +
                    "method=${target.declaringClass.name}#${target.name}(" +
                    "${target.parameterTypes.joinToString { it.simpleName }}):${target.returnType.simpleName} " +
                    "typeField=${if (fNextAppTransitionType != null) "yes" else "no"} " +
                    "flagsField=${if (fNextAppTransitionFlags != null) "yes" else "no"}"
            )
        }.onFailure {
            NevisLog.e(TAG, "event=scr_off_unlock_install result=fail", it)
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
            readBool(module, NevisConfig.KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM, false)

    // ------------------------------------------------------------ 拦截主体

    private fun handle(module: XposedModule, chain: XposedInterface.Chain): Any? {
        // 恒先 proceed 执行原方法（框架内部已有异常保护），后续任何判断失败都返回原生，fail-safe。
        val original = chain.proceed()

        // ★ 无条件诊断打点：本公共入口每次被调用都打一条，便于抓取 logcat 定位。
        val args = chain.getArgs()
        val transit = args.getOrNull(1)?.let { (it as? Number)?.toInt() }
        val enter = args.getOrNull(2) as? Boolean
        val sw = runCatching { switchOn(module) }.getOrDefault(false)
        // 两档模板：0=MIUI（0.4.76 更新）、1=旋转落下。
        val preset = runCatching { readInt(module, NevisConfig.KEY_SO_PRESET, 1).coerceIn(0, 1) }.getOrDefault(1)
        val customized = runCatching { readBool(module, NevisConfig.KEY_SO_CUSTOMIZED, false) }.getOrDefault(false)
        val self = runCatching { chain.thisObject }.getOrNull()
        val fRef = fNextAppTransitionType
        val customType = self?.let { s -> fRef?.let { f -> runCatching { f.getInt(s) }.getOrNull() } }
        val flagsRef = fNextAppTransitionFlags
        val gaFlags = self?.let { s -> flagsRef?.let { f -> runCatching { f.getInt(s) }.getOrNull() } }
        // 息屏场景 = NO_ANIMATIONS(0x2) 置位。flags 读不到 → null → 视为「非息屏」放行给亮屏 hook。
        val isScreenOff = gaFlags?.let { (it and KEYGUARD_GOING_AWAY_FLAG_NO_ANIMATIONS) != 0 }
        NevisLog.i(
            TAG,
            "event=scr_off_unlock_hit transit=$transit enter=$enter origNull=${original == null} " +
                "switch=$sw preset=$preset custom=$customized type=$customType " +
                "flags=$gaFlags screenOff=$isScreenOff hasSelf=${self != null} hasField=${fRef != null}"
        )

        return try {
            if (!sw) return original

            // loadAnimation(attrs, transit, enter, appTransitionType)：与亮屏 hook 完全一致的 gate。
            if (args.size < 3) return original
            if (transit == null) return original
            // 只接管「解锁进入应用窗口」enter 动画（transit 20）。
            // transit 21=进入桌面/壁纸（Launcher3）、exit 动画、非 keyguard transit 一律放行。
            if (transit == TRANSIT_KEYGUARD_GOING_AWAY_ON_WALLPAPER ||
                transit != TRANSIT_KEYGUARD_GOING_AWAY || enter != true) return original

            // 自定义 overridePendingTransition / RemoteAnimation 分支：原 Animation 挂了回调，
            // 替换会丢回调导致卡死，必须放行。字段读失败一律放行。
            val s = self ?: return original
            val f = fRef ?: return original
            val ct = customType ?: return original
            if (ct != 0) return original

            // ★ 链路互斥（与亮屏 hook 反向）：仅息屏场景（NO_ANIMATIONS 0x2 置位）由本 hook 接管；
            //   亮屏场景或 flags 读不到一律原样回传，交给上层亮屏 hook（0x2E）接管，避免双方互相覆盖。
            //   chain.proceed() 的结果在亮屏场景可能已是亮屏 hook 的自定义动画，原样回传不破坏它。
            if (isScreenOff != true) {
                NevisLog.i(TAG, "event=scr_off_unlock_yield_to_on transit=$transit flags=$gaFlags")
                return original
            }

            val (screenW, screenH) = currentScreenPx(args)
            val anim = buildAnimation(module, isRtl(), screenW, screenH, preset == 0)
            NevisLog.i(TAG, "event=scr_off_unlock_apply transit=$transit origNull=${original == null}")
            anim
        } catch (t: Throwable) {
            NevisLog.w(TAG, "event=scr_off_unlock result=fail err=${t.javaClass.simpleName}")
            original
        }
    }

    private fun isRtl(): Boolean = runCatching {
        Resources.getSystem().configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    }.getOrDefault(false)

    /**
     * 当前屏幕真实像素 (宽, 高)，随横竖屏旋转而交换（与亮屏 hook 同款实现）。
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
     */
    private fun buildAnimation(
        module: XposedModule,
        rtl: Boolean,
        screenW: Int,
        screenH: Int,
        miuiPreset: Boolean,
    ): Animation {
        // ---- 起点位移：%屏宽/高（100=满屏），落点原生 (0,0) ----
        val fromXPercent = readInt(module, NevisConfig.KEY_SO_FROM_X, 0).coerceIn(-200, 200)
        val fromYPercent = readInt(module, NevisConfig.KEY_SO_FROM_Y, 0).coerceIn(-200, 200)
        val sign = if (rtl) -1f else 1f
        val fromX = sign * screenW * fromXPercent / 100f
        val fromY = screenH * fromYPercent / 100f

        // ---- 本段曲线：贝塞尔 4 点 + 时长 ----
        // ★ v377 修复「息屏曲线怎么调都不生效」：缺省统一为预设基准(5/50/10/100)，
        //   不再随 preset 回落 -1。根因：ConfigStore 默认恰等于预设值 → 选预设时这几个 key
        //   不 dirty → applyAll 从不落盘；hook 读缺省若为 -1（中性曲线）就与 UI 预览的
        //   5/50/10/100 永远不一致。落盘的用户值（含主动设的 -1 跟随系统）仍优先覆盖。
        val y1 = readInt(module, NevisConfig.KEY_SO_BY1, DEF_BY1)
        val y2 = readInt(module, NevisConfig.KEY_SO_BY2, DEF_BY2)
        val x1 = readInt(module, NevisConfig.KEY_SO_BX1, DEF_BX1)
        val x2 = readInt(module, NevisConfig.KEY_SO_BX2, DEF_BX2)
        val duration = readInt(module, NevisConfig.KEY_SO_DUR, DEF_DUR.toInt())
            .coerceIn(1, 2000).toLong()
        val motion: Interpolator = EasingCurve.interpolator(y1, y2, x1, x2)
        // 精细调节：5 路独立曲线（key 程序生成，不占 ConfigStore 注册位）。总体模式行为不变。
        val fc = FineCurve.resolve({ k, d -> readInt(module, k, d) }, "so", duration.toInt())

        // 淡变时长 = 动画总时长 × 倍率（严格跟随总时长）。
        val fadeRatio = readInt(module, NevisConfig.KEY_SO_FADE, DEF_FADE).coerceIn(1, 100)
        val fadeMs = (duration * fadeRatio / 100f).toLong().coerceIn(1L, 5000L)

        // ---- 旋转 + 缩放共用锚点：相对自身中心的倍率偏移 0=中心，±100=±1 倍自身宽高（±3x）----
        val pivotX = 0.5f + readInt(module, NevisConfig.KEY_SO_PIVOT_X, 0).coerceIn(-300, 300) / 100f
        val pivotY = 0.5f + readInt(module, NevisConfig.KEY_SO_PIVOT_Y, 0).coerceIn(-300, 300) / 100f

        // 旋转角＝绝对度数（不叠加系统默认），起点=角 → 落点回正 0°；配置 0 则不加动画。
        val angle = readInt(module, NevisConfig.KEY_SO_ROTATE, 0).coerceIn(-180, 180).toFloat()

        // 起点缩放 → 落点恒 100%；=100% 则不加动画。
        val scaleFrom = readInt(module, NevisConfig.KEY_SO_SCALE, if (miuiPreset) DEF_SCALE else 100)
            .coerceIn(30, 200) / 100f
        // 起点不透明度 → 落点恒 100%；=100 则不加动画。
        val alphaFrom = readInt(module, NevisConfig.KEY_SO_ALPHA, if (miuiPreset) DEF_ALPHA else 100)
            .coerceIn(0, 100) / 100f

        if (readBool(module, NevisConfig.KEY_VERBOSE_LOG, false)) {
            NevisLog.i(
                TAG,
                "event=scr_off_unlock_diag fromPct=($fromXPercent,$fromYPercent) " +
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

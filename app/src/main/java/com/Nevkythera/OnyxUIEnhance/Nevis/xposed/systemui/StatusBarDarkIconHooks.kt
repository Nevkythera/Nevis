package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.graphics.Rect
import android.os.SystemClock
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * 「亮色背景显示纯黑」——在浅色背景下将状态栏上的图标与文字颜色改为纯黑色。
 *
 * ## 244 修复：电池「黑 → 白」单向延迟
 *
 * 243 把二值门控改成逐帧插值后，白→黑同步了，但黑→白仍慢一拍。反编译
 * `LightBarTransitionsController.smali` 确认 ROM 动画本身**双向完全对称**
 * （`ValueAnimator.ofFloat(mDarkIntensity, target)` → 每帧 `setIconTintInternal`
 * → `dispatchDark()` → `applyDarkIntensity(F)` → `applyIconTint()` → 所有
 * `onDarkChanged`），所以方向性延迟完全来自我们自己的电池链路，有三处：
 *
 * - **(a) 双重混合（主因）**：`DualToneHandler` 三个 getter 被 hook 后返回
 *   `blend(romColor, t)`，`BatteryMeterView.onDarkChanged` 把这个返回值写进
 *   `mNonAdapted*Color`，再传给 `updateColors(III)`；而 ① 又对这三个参数
 *   **再混合一次** → 实际是 `blend(blend(c,t), t)`。t 上升时更快变黑（看起来
 *   「同步」甚至提前），t 下降时被压暗、迟迟回不到白 —— 这就是使用者看到的
 *   「只有黑→白慢一拍」。
 * - **(b) intensity 只抬高不压低**：243 的 `onDarkChanged` 兜底写的是
 *   `if (raw > currentIntensity) currentIntensity = raw`，一旦
 *   `applyDarkIntensity` hook 被 ART 内联进 `dispatchDark()` 而没命中，
 *   下降方向就完全没有 intensity 来源，电池卡在黑色。
 * - **(c) t=0 / 开关关闭时不刷新**：smali 确认 `updateColors(III)` 把颜色写进
 *   **5 个持久 drawable + mTextColor + 百分比 TextView + unknown drawable**，
 *   不调用就停在上一帧的颜色。243 兜底条件是 `t > 0f`，亮背景切回暗背景
 *   最后一帧 t=0 时直接跳过补调，颜色保持在上一帧的深色。
 *
 * ### 244 做法
 *
 * 1. **电池只混合一次**：引入 [batteryFrame]（`ThreadLocal`）——在
 *    `BatteryMeterView.onDarkChanged` 调用栈内，getter hook 原样返回 ROM 色，
 *    由 ① `updateColors` 唯一混合点处理。这样 `mNonAdapted*Color` 也保持
 *    ROM 原色，兜底补调的基色才正确。
 * 2. **intensity 双向同步**：兜底改为直接赋值 `currentIntensity = raw`；同时
 *    deoptimize `LightBarTransitionsController.dispatchDark()` /
 *    `setIconTintInternal(F)` 两个**调用者**，撤销把 `applyDarkIntensity`
 *    内联进去的编译结果（v241 的教训：deoptimize 被调用方法本身没用）。
 * 3. **兜底无条件补调**：只要本次周期 ROM 没调过 `updateColors` 就补一次，
 *    t=0 或开关关闭时 `blendToBlack(c, 0) == c`，正好把持久黑色刷回 ROM 原色；
 *    补调走 [suppressBlend] 跳过 ①，避免二次混合。
 * 4. 去掉 [blendToBlack] 里 `color == PURE_BLACK` 的短路，避免任何残留。
 * 5. `updateColorsCalled` 改成 `ThreadLocal`，多 BatteryMeterView 实例
 *    （状态栏 / 锁屏）互不串扰。
 *
 * ## 链路结构（任一 hook 失效都有兜底）
 *
 * - **单色**：`applyDarkIntensity()` 前把 `mDarkModeIconColorSingleTone` 钳成
 *   `#FF000000`，让 ROM 自己插值与分发；关闭时写回 ROM 原值。
 * - **电池 ① 主路径**：hook `BatteryMeterView.updateColors(III)` 三个参数，
 *   按 t 混合后 `proceed(newArgs)`，一次绘制。
 * - **电池 ② 兜底**：hook `BatteryMeterView.onDarkChanged(Rect,F,I)`（接口回调，
 *   不会被内联），`proceed()` 后若 ① 未被调用就补调 `updateColors`。
 * - **信号 / 运营商 / DarkReceiverImpl**：hook `DualToneHandler` 三个 public
 *   getter，把返回值按 t 混合；deoptimize 4 个 `onDarkChanged` 调用者撤销内联。
 *
 * ## ⚠ 防烧屏避让
 *
 * 本类只改颜色（字段 + 返回值 + 一次反射调用），**不碰任何 translation / padding /
 * 尺寸 / 定时器 / gravity**，与 `BurnInProtectionController.swiftItems()`、
 * `PhoneStatusBarView.swiftStatusBarItems()`、`BurnInHelperKt.getBurnInOffset()` 完全正交。
 */
object StatusBarDarkIconHooks {

    private const val TAG = "Nevis"
    private const val PREFS = NevisConfig.PREFS_NAME

    private const val CLS_DISPATCHER = "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl"
    private const val CLS_LIGHT_BAR = "com.android.systemui.statusbar.phone.LightBarTransitionsController"
    private const val FIELD_DARK_TINT = "mDarkModeIconColorSingleTone"
    private const val METHOD_APPLY = "applyDarkIntensity"
    private const val METHOD_APPLY_ICON_TINT = "applyIconTint"

    /** 双色图标取色器：电池 / 信号 / 运营商 / DarkReceiverImpl 共用。 */
    private const val CLS_DUAL_TONE = "com.android.systemui.DualToneHandler"
    private val DUAL_TONE_GETTERS = listOf("getSingleColor", "getFillColor", "getBackgroundColor")

    /** 电池 View：颜色汇聚点 + 明暗回调入口。 */
    private const val CLS_BATTERY = "com.android.systemui.BatteryMeterView"
    private val CALLER_CLASSES = listOf(
        CLS_BATTERY,
        "com.android.systemui.statusbar.StatusBarMobileView",
        "com.android.systemui.qs.carrier.QSCarrier",
        "com.android.systemui.DarkReceiverImpl",
    )
    /** updateColors(fg, bg, single) 对应的三个 ROM 中间色字段。 */
    private val NON_ADAPTED_FIELDS = mapOf(
        "fg" to "mNonAdaptedForegroundColor",
        "bg" to "mNonAdaptedBackgroundColor",
        "single" to "mNonAdaptedSingleToneColor",
    )

    /** 不透明纯黑：ARGB 0xFF000000。 */
    private const val PURE_BLACK = 0xFF000000.toInt()

    /** 配置读取 TTL：约一帧，既滤掉同帧重复读取，又不让开关产生可感知延迟。 */
    private const val CONFIG_TTL_MS = 50L

    /** 所有实例共享同一个 ROM 资源原值；记录一次即可用于开关关闭时的还原。 */
    @Volatile private var originalDarkTint: Int? = null

    @Volatile private var cachedMaster = true
    @Volatile private var cachedEnabled = false
    @Volatile private var lastSync = 0L

    /**
     * 当前全局 darkIntensity（0=暗背景白图标，1=浅背景黑图标）。
     * 由 `applyDarkIntensity(F)` 每帧写入，`onDarkChanged` 的 args[1] 兜底；
     * **244 起双向同步**（不再只抬高不压低），这是修「黑→白延迟」的必要条件。
     */
    @Volatile private var currentIntensity = 0f

    /**
     * 244：本次 `onDarkChanged` 调用栈内是否为「电池帧」。为 true 时
     * `DualToneHandler` getter 不混合，把唯一混合点让给 ① `updateColors`。
     * `ThreadLocal` 保证多 View / 多线程互不串扰。
     */
    private val batteryFrame = ThreadLocal.withInitial { false }

    /**
     * 244：② 兜底补调 `updateColors` 时为 true，让 ① 跳过混合
     * （补调传入的已是混合结果），避免双重混合。
     */
    private val suppressBlend = ThreadLocal.withInitial { false }

    /** 本次 onDarkChanged 周期里 ① updateColors 是否真的被调用过。 */
    private val updateColorsCalled = ThreadLocal.withInitial { false }

    /** 开关变化时主动重分发用的实例与方法（弱引用，避免持有 SystemUI 对象）。 */
    @Volatile private var dispatcherRef: WeakReference<Any>? = null
    @Volatile private var applyIconTint: Method? = null

    fun install(module: XposedModule, cl: ClassLoader) {
        // 三条链路各自独立降级：任何一条装不上都不影响其它链路，也不影响 SystemUI 启动。
        installSingleTone(module, cl)
        installDualTone(module, cl)
        installBatteryChain(module, cl)
    }

    // ------------------------------------------------------------ 单色链路

    private fun installSingleTone(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_DISPATCHER) }.getOrNull() ?: run {
            HookLog.w(
                module, TAG,
                "event=sb_black_single result=skip reason=class_not_found cls=$CLS_DISPATCHER",
            )
            return
        }
        val tintField: Field = runCatching {
            cls.getDeclaredField(FIELD_DARK_TINT).apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=sb_black_single result=skip reason=field_not_found")
            return
        }
        val apply = runCatching {
            cls.getDeclaredMethod(METHOD_APPLY, Float::class.javaPrimitiveType!!)
                .apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=sb_black_single result=skip reason=method_not_found")
            return
        }
        applyIconTint = runCatching {
            cls.getDeclaredMethod(METHOD_APPLY_ICON_TINT).apply { isAccessible = true }
        }.getOrNull()

        // ★ 244：deoptimize 调用者，撤销 ART 把 applyDarkIntensity 内联进
        //   dispatchDark/setIconTintInternal 的编译结果。否则 currentIntensity
        //   在 intensity 下降时可能完全没有来源（243 单向延迟的诱因之一）。
        deoptimizeIntensityCallers(module, cl)

        runCatching {
            runCatching { module.deoptimize(apply) }
            module.hook(apply)
                .setId("sysui_statusbar_black_on_light_single")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    // 全局 intensity：明暗渐变动画每帧都会送进来，是唯一与 ROM 同步的时钟。
                    runCatching {
                        (chain.args.getOrNull(0) as? Float)?.let { currentIntensity = it }
                    }
                    val self = chain.thisObject
                    if (self != null) {
                        dispatcherRef = WeakReference(self)
                        runCatching { syncTint(module, self, tintField) }
                    }
                    chain.proceed()
                }
            HookLog.i(module, TAG, "event=sb_black_single result=ok redistribute=${applyIconTint != null}")
        }.onFailure {
            HookLog.w(
                module, TAG,
                "event=sb_black_single result=fail err=${it.javaClass.simpleName}",
            )
        }
    }

    /** 244：撤销把 `applyDarkIntensity(F)` 内联进动画调用者的编译结果。 */
    private fun deoptimizeIntensityCallers(module: XposedModule, cl: ClassLoader) {
        runCatching {
            val c = cl.loadClass(CLS_LIGHT_BAR)
            runCatching {
                module.deoptimize(c.getDeclaredMethod("dispatchDark").apply { isAccessible = true })
            }
            runCatching {
                module.deoptimize(
                    c.getDeclaredMethod(
                        "setIconTintInternal", Float::class.javaPrimitiveType!!,
                    ).apply { isAccessible = true },
                )
            }
        }
    }

    /** 每次明暗回调都重新判定：开关可热切换，不需要重启 SystemUI 即可开/关。 */
    private fun syncTint(module: XposedModule, self: Any, field: Field) {
        syncConfig(module)
        val cur = runCatching { field.getInt(self) }.getOrNull() ?: return
        if (cachedMaster && cachedEnabled) {
            if (cur != PURE_BLACK) {
                if (originalDarkTint == null) originalDarkTint = cur
                runCatching { field.setInt(self, PURE_BLACK) }
            }
        } else {
            // 关闭：只有当前值是我们写进去的纯黑时才还原，避免覆盖 ROM 自己的资源刷新。
            val orig = originalDarkTint ?: return
            if (cur == PURE_BLACK) runCatching { field.setInt(self, orig) }
        }
    }

    // ------------------------------------------------------------ 双色链路（getter / 信号 / 运营商）

    private fun installDualTone(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_DUAL_TONE) }.getOrNull() ?: run {
            HookLog.w(
                module, TAG,
                "event=sb_black_dual result=skip reason=class_not_found cls=$CLS_DUAL_TONE",
            )
            return
        }
        val getters: List<Method> = DUAL_TONE_GETTERS.mapNotNull { name ->
            runCatching {
                cls.getDeclaredMethod(name, Float::class.javaPrimitiveType!!)
                    .apply { isAccessible = true }
            }.getOrNull()
        }
        if (getters.isEmpty()) {
            HookLog.w(module, TAG, "event=sb_black_dual result=skip reason=no_getters")
            return
        }

        deoptimizeCallers(module, cl)

        var hooked = 0
        for (m in getters) {
            runCatching {
                runCatching { module.deoptimize(m) }
                module.hook(m)
                    .setId("sysui_statusbar_black_on_light_dual_${m.name}")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val orig = chain.proceed()
                        // ★ 244：电池帧内不混合。getter 的返回值会被 onDarkChanged
                        //   写进 mNonAdapted*Color，若在这里混合，① 会对参数再混合
                        //   一次 → 双重混合造成「黑→白」方向性滞后。电池交给 ① 处理。
                        if (batteryFrame.get() == true) return@intercept orig
                        // 不用 getter 的 t：它会被 isInArea 归零，与背景明暗无关。
                        val t = currentIntensity
                        if (shouldBlack(module) && t > 0f) {
                            val color = (orig as? Number)?.toInt() ?: return@intercept orig
                            blendToBlack(color, t)
                        } else {
                            orig
                        }
                    }
                hooked++
            }.onFailure {
                HookLog.w(
                    module, TAG,
                    "event=sb_black_dual_hook result=fail getter=${m.name} " +
                        "err=${it.javaClass.simpleName}",
                )
            }
        }
        HookLog.i(module, TAG, "event=sb_black_dual result=ok hooked=$hooked/${getters.size}")
    }

    /** 撤销 ART 把 DualToneHandler getter 内联进各 onDarkChanged 的编译结果。 */
    private fun deoptimizeCallers(module: XposedModule, cl: ClassLoader) {
        for (name in CALLER_CLASSES) {
            runCatching {
                val c = cl.loadClass(name)
                val m = c.getDeclaredMethod(
                    "onDarkChanged",
                    Rect::class.java,
                    Float::class.javaPrimitiveType!!,
                    Int::class.javaPrimitiveType!!,
                ).apply { isAccessible = true }
                module.deoptimize(m)
            }
        }
    }

    // ------------------------------------------------------------ 电池链路

    private fun installBatteryChain(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_BATTERY) }.getOrNull() ?: run {
            HookLog.w(
                module, TAG,
                "event=sb_black_battery result=skip reason=class_not_found cls=$CLS_BATTERY",
            )
            return
        }
        val updateColors = runCatching {
            cls.getDeclaredMethod(
                "updateColors",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
            ).apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(
                module, TAG,
                "event=sb_black_battery result=skip reason=updateColors_not_found",
            )
            return
        }
        val onDarkChanged = runCatching {
            cls.getDeclaredMethod(
                "onDarkChanged",
                Rect::class.java,
                Float::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
            ).apply { isAccessible = true }
        }.getOrNull()
        val nonAdapted: Map<String, Field> = NON_ADAPTED_FIELDS.mapNotNull { (k, n) ->
            runCatching { cls.getDeclaredField(n).apply { isAccessible = true } }
                .getOrNull()?.let { k to it }
        }.toMap()

        var argsHooked = false
        var fallbackHooked = false

        // ① 参数混合：电池唯一的颜色汇聚点（smali 确认 5 个 drawable + mTextColor
        //    + 百分比文字 + unknown drawable 全部由这里上色），按 t 插值一次。
        runCatching {
            onDarkChanged?.let { runCatching { module.deoptimize(it) } }
            module.hook(updateColors)
                .setId("sysui_statusbar_black_on_light_battery_args")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    // ② 兜底补调时传入的已是混合结果，跳过避免二次混合。
                    if (suppressBlend.get() == true) return@intercept chain.proceed()
                    updateColorsCalled.set(true)
                    // ★ 244：t=0 与开关关闭时也不再 early-return。
                    //   blendToBlack(c, 0) == c，正好把持久黑色刷回 ROM 原色。
                    val enabled = shouldBlack(module)
                    if (!enabled) return@intercept chain.proceed()
                    val t = currentIntensity
                    val a = chain.args
                    val fg = (a.getOrNull(0) as? Number)?.toInt()
                    val bg = (a.getOrNull(1) as? Number)?.toInt()
                    val single = (a.getOrNull(2) as? Number)?.toInt()
                    if (fg == null || bg == null || single == null) {
                        return@intercept chain.proceed()
                    }
                    chain.proceed(
                        arrayOf<Any>(
                            blendToBlack(fg, t),
                            blendToBlack(bg, t),
                            blendToBlack(single, t),
                        )
                    )
                }
            argsHooked = true
        }.onFailure {
            HookLog.w(
                module, TAG,
                "event=sb_black_battery_args result=fail err=${it.javaClass.simpleName}",
            )
        }

        // ② onDarkChanged 兜底：① 被内联失效、或 mUseWallpaperTextColors=true 时
        //    ROM 压根不调 updateColors（smali 1826 分支），颜色会停在旧值。
        //    onDarkChanged 是接口回调，不会被内联。
        if (onDarkChanged != null) {
            runCatching {
                module.hook(onDarkChanged)
                    .setId("sysui_statusbar_black_on_light_battery_fallback")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        // args[1] 是调用时传入的全局 intensity（isInArea 归零发生在
                        // 方法体内部，不影响 hook 读到的入口参数）。
                        // ★ 244：双向直接赋值，不再「只抬高不压低」。
                        val raw = runCatching {
                            chain.args.getOrNull(1) as? Float
                        }.getOrNull() ?: 0f
                        currentIntensity = raw

                        val prevFrame = batteryFrame.get() == true
                        batteryFrame.set(true)
                        updateColorsCalled.set(false)
                        val result = try {
                            chain.proceed()
                        } finally {
                            batteryFrame.set(prevFrame)
                        }

                        val self = chain.thisObject
                        // ★ 244：去掉 `t > 0f` 条件。ROM 的颜色是持久状态，只要本周期
                        //   没调过 updateColors 就必须补一次；t=0 / 开关关闭时以
                        //   effectiveT=0 补调，把黑色刷回 ROM 原色。
                        if (self != null && updateColorsCalled.get() != true) {
                            val fg = nonAdapted["fg"]?.let { f ->
                                runCatching { f.getInt(self) }.getOrNull()
                            }
                            val bg = nonAdapted["bg"]?.let { f ->
                                runCatching { f.getInt(self) }.getOrNull()
                            }
                            val single = nonAdapted["single"]?.let { f ->
                                runCatching { f.getInt(self) }.getOrNull()
                            }
                            if (fg != null && bg != null && single != null) {
                                val effectiveT = if (shouldBlack(module)) currentIntensity else 0f
                                val prevSuppress = suppressBlend.get() == true
                                suppressBlend.set(true)
                                try {
                                    updateColors.invoke(
                                        self,
                                        blendToBlack(fg, effectiveT),
                                        blendToBlack(bg, effectiveT),
                                        blendToBlack(single, effectiveT),
                                    )
                                } finally {
                                    suppressBlend.set(prevSuppress)
                                }
                            }
                        }
                        result
                    }
                fallbackHooked = true
            }.onFailure {
                HookLog.w(
                    module, TAG,
                    "event=sb_black_battery_fallback result=fail err=${it.javaClass.simpleName}",
                )
            }
        }

        HookLog.i(
            module, TAG,
            "event=sb_black_battery result=ok args=$argsHooked fallback=$fallbackHooked " +
                "fields=${nonAdapted.size} mode=single_blend",
        )
    }

    // ------------------------------------------------------------ 颜色计算

    /**
     * 与 `ArgbEvaluator` 同算法的逐通道线性插值，终点固定为纯黑 `#FF000000`。
     *
     * `t = 0` 原样返回 ROM 颜色（暗背景仍是白图标）；`t = 1` 纯黑；中间连续过渡。
     * ★ 244 去掉了 `color == PURE_BLACK` 的短路：t=0 时必须能把黑色刷回原色。
     *
     * 刻意**不调用** `android.animation.ArgbEvaluator.getInstance()`：那是 @hide API，
     * 对 compileSdk 的 android.jar 不可见（v241 首轮编译实测报 Unresolved reference）。
     */
    private fun blendToBlack(color: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        if (f <= 0f) return color
        val inv = 1f - f
        val sa = (color ushr 24) and 0xFF
        val sr = (color ushr 16) and 0xFF
        val sg = (color ushr 8) and 0xFF
        val sb = color and 0xFF
        // 终点 alpha = 255、RGB = 0：R/G/B 只需乘 inv，alpha 需向 255 收敛。
        val a = (sa + (0xFF - sa) * f).toInt()
        val r = (sr * inv).toInt()
        val g = (sg * inv).toInt()
        val b = (sb * inv).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    // ------------------------------------------------------------ 配置

    /** 统一判定：总开关 + 本功能开关，带 50ms TTL 缓存避免同一帧重复读 remote prefs。 */
    private fun shouldBlack(module: XposedModule): Boolean {
        syncConfig(module)
        return cachedMaster && cachedEnabled
    }

    private fun syncConfig(module: XposedModule) {
        val now = SystemClock.uptimeMillis()
        if (lastSync != 0L && now - lastSync < CONFIG_TTL_MS) return
        lastSync = now

        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull() ?: return
        val master = runCatching {
            prefs.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true)
        }.getOrDefault(cachedMaster)
        val on = runCatching {
            prefs.getBoolean(NevisConfig.KEY_STATUSBAR_BLACK_ON_LIGHT, false)
        }.getOrDefault(cachedEnabled)

        val changed = master != cachedMaster || on != cachedEnabled
        cachedMaster = master
        cachedEnabled = on
        if (changed) {
            HookLog.i(
                module, TAG,
                "event=sb_black_config master=$master enabled=$on t=$currentIntensity",
            )
            // 开关变化但 intensity 稳定时 ROM 不会重分发，主动跑一次
            // applyIconTint()，让所有 onDarkChanged 立即按新配置重算颜色
            // （关闭时 ② 会以 effectiveT=0 把持久黑色刷回 ROM 原色）。
            requestRedistribute(module)
        }
    }

    /** 反射调用 DarkIconDispatcherImpl.applyIconTint()，立即重新分发 tint。 */
    private fun requestRedistribute(module: XposedModule) {
        val self = dispatcherRef?.get() ?: return
        val m = applyIconTint ?: return
        runCatching { m.invoke(self) }.onFailure {
            HookLog.w(
                module, TAG,
                "event=sb_black_redistribute result=fail err=${it.javaClass.simpleName}",
            )
        }
    }
}

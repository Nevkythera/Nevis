package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import kotlin.math.roundToInt

/**
 * 「亮度条线性调节」—— 把 QS 亮度条的 gamma 非线性映射改成线性映射。
 *
 * ## 反编译实证（ROM 源码 / Android 11 SystemUI）
 *
 * `BrightnessController` 构造把滑块上限设为 `setMax(0xffff)` = 65535；
 * 拖动时 `onChanged(...)` → `BrightnessUtils.convertGammaToLinearFloat(value, min, max)`
 * → `setBrightness(float)` → `DisplayManager.setTemporaryBrightness(float)`；
 * 回写滑块时 `updateSlider(F,Z)` 反向调 `convertLinearToGammaFloat(linear, min, max)`。
 * 全 SystemUI 只有 `BrightnessController` 与 `BrightnessUtils` 涉及 gamma，
 * 没有 ROM 定制的第二条路径 —— hook 这两个静态方法即可完整覆盖 QS 亮度条。
 *
 * ## ROM 原生 gamma 曲线
 *
 * ```
 * norm = value / 65535
 * norm <= 0.5 : (norm / 0.5)^2                                   // 前段平方，迟钝
 * norm >  0.5 : exp((norm - 0.5599107)/0.1788328) + 0.2846689    // 后段指数，陡增
 * linear = lerp(min, max, constrain(ret, 0, 12) / 12)
 * ```
 *
 * 本 hook 在开关开启时把**两个方向都换成同一条线性映射**（必须成对改，否则
 * `updateSlider` 仍用 gamma 反算，会把滑块弹到错误位置，出现拖动跳变 / 回弹）：
 *
 * ```
 * 正向: linear = lerp(min, max, value / 65535)
 * 反向: value  = (linear - min) / (max - min) * 65535
 * ```
 *
 * 改动先登记进 pending（已写入 SCOPE_TAGS / CONFIG_LABELS），由重启菜单 /
 * 确认页统一应用后，hook 每次调用实时读远程偏好即可拿到新值。
 * 关闭时一律 `chain.proceed()`，完全交还 ROM 原生行为。
 */
object BrightnessLinearHooks {

    private const val TAG = "Nevis"
    private const val CLS_BRIGHTNESS_UTILS = "com.android.settingslib.display.BrightnessUtils"
    private const val PREFS = NevisConfig.PREFS_NAME
    private const val GAMMA_SPACE_MAX = 65535f

    fun install(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_BRIGHTNESS_UTILS) }.getOrNull() ?: run {
            HookLog.w(
                module, TAG,
                "event=brightness_linear_install result=skip reason=class_not_found " +
                    "cls=$CLS_BRIGHTNESS_UTILS",
            )
            return
        }
        val toLinear = runCatching {
            cls.getDeclaredMethod(
                "convertGammaToLinearFloat",
                Int::class.javaPrimitiveType!!,
                Float::class.javaPrimitiveType!!,
                Float::class.javaPrimitiveType!!,
            )
        }.getOrNull()
        val toGamma = runCatching {
            cls.getDeclaredMethod(
                "convertLinearToGammaFloat",
                Float::class.javaPrimitiveType!!,
                Float::class.javaPrimitiveType!!,
                Float::class.javaPrimitiveType!!,
            )
        }.getOrNull()
        if (toLinear == null || toGamma == null) {
            HookLog.w(
                module, TAG,
                "event=brightness_linear_install result=skip reason=method_not_found " +
                    "toLinear=${toLinear != null} toGamma=${toGamma != null}",
            )
            return
        }
        toLinear.isAccessible = true
        toGamma.isAccessible = true

        // ① 拖动：滑块位置 → 实际亮度（线性）
        module.hook(toLinear)
            .setId("sysui_brightness_linear_gamma_to_linear")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (!switchOn(module)) return@intercept chain.proceed()
                val value = chain.args.getOrNull(0) as? Int ?: return@intercept chain.proceed()
                val min = chain.args.getOrNull(1) as? Float ?: return@intercept chain.proceed()
                val max = chain.args.getOrNull(2) as? Float ?: return@intercept chain.proceed()
                val frac = (value.toFloat() / GAMMA_SPACE_MAX).coerceIn(0f, 1f)
                (min + (max - min) * frac) as Any
            }

        // ② 回写：当前亮度 → 滑块位置（同一条线性映射的逆）
        module.hook(toGamma)
            .setId("sysui_brightness_linear_linear_to_gamma")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (!switchOn(module)) return@intercept chain.proceed()
                val linear = chain.args.getOrNull(0) as? Float ?: return@intercept chain.proceed()
                val min = chain.args.getOrNull(1) as? Float ?: return@intercept chain.proceed()
                val max = chain.args.getOrNull(2) as? Float ?: return@intercept chain.proceed()
                val span = max - min
                val frac = if (span > 0f) ((linear - min) / span).coerceIn(0f, 1f) else 0f
                (frac * GAMMA_SPACE_MAX).roundToInt().coerceIn(0, 65535) as Any
            }

        HookLog.i(module, TAG, "event=brightness_linear_install result=ok")
    }

    /** 总开关 + 功能开关，实时读取；读不到偏好按关闭处理（不改变 ROM 行为）。 */
    private fun switchOn(module: YukiModule): Boolean {
        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull() ?: return false
        if (!prefs.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true)) return false
        return prefs.getBoolean(NevisConfig.KEY_BRIGHTNESS_LINEAR, false)
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Field

/**
 * 杂项强制启用：无视安卓版本号，强开 ROM 开发者写的安卓14样式特性。
 *
 * ## 根因（反编译 ROM 源码 实证，非推测）
 *
 * 该 ROM 在 SystemUI 里移植了安卓14样式的两个特性，但用 `android.util.OnyxFakeSpec
 * .androidVersion()` 取主版本号做了「版本 >= 阈值」的静态门控，**只在各自类的 `<clinit>`
 * 里赋值一次**：
 *
 *  - 返回指示器（胶囊）：`NavigationBarEdgePanel.<clinit>()` 读版本，>= 14(0xe) 置
 *    `sUseNewBackAnimation=true`（用 BackPanelBackNavigationPlugin 胶囊），否则 false（旧箭头）。
 *    该字段仅被 `EdgeBackGestureHandler.createEdgeBackPlugin()` 读取以二选一。
 *  - 电源菜单（A14 样式）：`GlobalActionsDialog.<clinit>()` 读版本，>= 12(0xc) 置
 *    `sUseNewPowerMenuStyle=true`（用 A14 样式电源菜单），否则 false（旧样式）。
 *
 * 当前设备是安卓11（OnyxFakeSpec 返回 11），两个门控都算 false → 特性不显示。
 *
 * ## 修复
 *
 * 在 `<clinit>` 的 `chain.proceed()` 之后，若对应开关开启，强置静态布尔为 true。
 * 同时，若类在 hook 安装时已经初始化（<clinit> 不会再跑），直接反射置位兜底。
 * 开关经 `nevis_prefs` 远程偏好实时读取；配置改动按本模块既有流程（待应用 → 重启作用域
 * 杀 SystemUI → 进程重启时 <clinit> 重跑并读取最新值）生效，与 QS 修复一致。
 *
 * 所有日志走 [YukiModule.log]（写入 LSPosed 模块日志）。
 */
object MiscHooks {

    private const val TAG = "Nevis.Misc"

    private const val CLS_EDGE_PANEL =
        "com.android.systemui.statusbar.phone.NavigationBarEdgePanel"
    private const val FLD_USE_NEW_BACK = "sUseNewBackAnimation"

    private const val CLS_GLOBAL_ACTIONS =
        "com.android.systemui.globalactions.GlobalActionsDialog"
    private const val FLD_USE_NEW_POWER = "sUseNewPowerMenuStyle"

    private const val KEY_MASTER = NevisConfig.KEY_MASTER_SWITCH
    private const val KEY_BACK = NevisConfig.KEY_FORCE_A14_BACK_INDICATOR
    private const val KEY_POWER = NevisConfig.KEY_FORCE_A14_POWER_MENU
    private const val PREFS = NevisConfig.PREFS_NAME

    private const val DEF_MASTER = true
    private const val DEF = false

    /** 开关实时读取：总开关与具体开关都开启时才生效。 */
    private fun switchOn(module: YukiModule, key: String): Boolean {
        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull() ?: return false
        val master = prefs.getBoolean(KEY_MASTER, DEF_MASTER)
        return master && prefs.getBoolean(key, DEF)
    }

    /**
     * 强置某个类的静态布尔字段为 true：先挂 `<clinit>` 钩子（覆盖尚未初始化的情况），
     * 再直接置位一次（覆盖 hook 安装时类已初始化的情况）。
     */
    private fun installClinitForce(
        module: YukiModule,
        cl: ClassLoader,
        clsName: String,
        fieldName: String,
        key: String,
        label: String,
    ) {
        try {
            val cls = runCatching { cl.loadClass(clsName) }.getOrNull() ?: run {
                HookLog.w(module, TAG,
                    "event=misc_install result=skip reason=class_not_found cls=$clsName label=$label"
                )
                return
            }
            val field = runCatching { cls.getDeclaredField(fieldName) }.getOrNull() ?: run {
                HookLog.w(module, TAG,
                    "event=misc_install result=skip reason=field_not_found " +
                        "cls=$clsName#$fieldName label=$label"
                )
                return
            }
            field.isAccessible = true

            // 兜底：若类此刻已初始化（<clinit> 不会再跑），直接置位覆盖此前算出的 false；
            // 若尚未初始化，下方 <clinit> 钩子会在初始化后再次置位。
            if (switchOn(module, key)) {
                runCatching { field.setBoolean(null, true) }
            }

            val clinit = runCatching { cls.getDeclaredMethod("<clinit>") }.getOrNull()
            if (clinit != null) {
                clinit.isAccessible = true
                module.hook(clinit)
                    .setId("misc_force_$label")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        chain.proceed()
                        if (switchOn(module, key)) {
                            runCatching { field.setBoolean(null, true) }
                            HookLog.i(module, TAG,
                                "event=misc_force result=ok label=$label field=$fieldName"
                            )
                        }
                        null // <clinit> 为 void
                    }
                HookLog.i(module, TAG,
                    "event=misc_install result=ok id=misc_force_$label target=$clsName#<clinit>"
                )
            } else {
                HookLog.w(module, TAG,
                    "event=misc_install result=skip reason=clinit_not_found cls=$clsName label=$label"
                )
            }
        } catch (t: Throwable) {
            HookLog.w(module, TAG, "event=misc_install result=fail label=$label err=$t")
        }
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        // 安卓14样式返回指示器（胶囊）：强置 sUseNewBackAnimation=true
        installClinitForce(
            module, cl, CLS_EDGE_PANEL, FLD_USE_NEW_BACK, KEY_BACK, "a14_back_indicator"
        )
        // 安卓14样式电源菜单：强置 sUseNewPowerMenuStyle=true
        installClinitForce(
            module, cl, CLS_GLOBAL_ACTIONS, FLD_USE_NEW_POWER, KEY_POWER, "a14_power_menu"
        )
    }
}

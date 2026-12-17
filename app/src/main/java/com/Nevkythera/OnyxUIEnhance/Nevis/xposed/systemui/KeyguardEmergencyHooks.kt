package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.view.View
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ArrayCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerB
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】隐藏 PIN 密码盘下方的「紧急呼叫」按钮。
 *
 * 作用域 com.android.systemui；配置键 hide_emergency_call_button。
 *
 * 还原程度：编译级 —— jadx 未能反编译的方法仍是占位实现，R8 synthetic lambda 回调由
 * DispatchHookerA/B 编译期桩替代。已把 jadx 的 try/catch + Result.Failure 冗余模式清理为
 * runCatching 等价写法，行为不变。
 */
class KeyguardEmergencyHooks private constructor() {
    private fun applyBottomPad(view: View, dp: Int) {
        val px = (dp * view.context.resources.displayMetrics.density + 0.5f).toInt()
        padOfParent.putIfAbsent(view, view.paddingBottom)
        view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, px)
    }

    private fun clearBottomPad(view: View) {
        padOfParent.remove(view)?.let { orig ->
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, orig)
        }
    }

    private fun enforceHide(module: YukiModule, view: View) {
        var parent: Any? = view.parent
        var eca: View? = null
        var inTarget = false
        for (i in 0 until 24) {
            val p = parent as? View ?: break
            val name = p.javaClass.name
            if (name in SKIP_ROOTS) return
            if (name in TARGET_ROOTS) {
                inTarget = true
            } else if (name == CLS_ECA && eca == null) {
                eca = p
            }
            parent = p.parent
        }
        val area = eca ?: return
        if (!switchOn(module) || !inTarget) {
            if (Checks.b(hidden.remove(area), java.lang.Boolean.TRUE)) {
                runCatching { area.visibility = View.VISIBLE }
                runCatching { (area.parent as? View)?.let { clearBottomPad(it) } }
                HookLog.i(module, TAG, "event=kg_emergency_restore visibility=VISIBLE")
            }
            return
        }
        val areaParent = area.parent as? View ?: return
        runCatching {
            if (area.visibility != View.GONE) {
                area.visibility = View.GONE
                HookLog.i(
                    module, TAG,
                    "event=kg_emergency_hide container=com.android.keyguard.EmergencyCarrierArea visibility=GONE"
                )
            }
            applyBottomPad(areaParent, BOTTOM_PAD_DP)
            Checks.e(hidden, "hidden")
            hidden[area] = java.lang.Boolean.TRUE
        }
    }

    private fun switchOn(module: YukiModule): Boolean {
        val cache = HookConfigCache
        val master = if (cache.contains(KEY_MASTER)) {
            cache.getBoolean(KEY_MASTER, true)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_MASTER, true) }
                .getOrDefault(true)
        }
        if (!master) return false
        return if (cache.contains(KEY_HIDE)) {
            cache.getBoolean(KEY_HIDE, false)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_HIDE, false) }
                .getOrDefault(false)
        }
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        Checks.f(module, "module")
        Checks.f(cl, "cl")
        val cls = runCatching { cl.loadClass(CLS_BUTTON) }.getOrNull()
        if (cls == null) {
            HookLog.w(
                module, TAG,
                "event=kg_emergency_install result=skip reason=class_not_found cls=com.android.keyguard.EmergencyButton"
            )
            return
        }
        val methods = ArrayCompat.z(arrayOf("onFinishInflate", "onAttachedToWindow", "updateEmergencyCallButton"))
        var hooked = 0
        for (name in methods) {
            val method: Method? = runCatching {
                cls.getDeclaredMethod(name).also { it.isAccessible = true }
            }.getOrNull()
            if (method != null) {
                val ok = runCatching {
                    module.hook(method)
                        .setId("sysui_kg_emergency_$name")
                        .setPriority(50)
                        .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                        .intercept(DispatchHookerB(0, this, module))
                    true
                }.getOrDefault(false)
                if (ok) hooked++
            }
        }
        HookLog.w(
            module, TAG,
            "event=kg_emergency_install result=ok hooked=$hooked/${methods.size} key=$KEY_HIDE enabled=${switchOn(module)} targets=${TARGET_ROOTS.size} skip=${SKIP_ROOTS.size}"
        )
    }

    companion object {
        @JvmField val INSTANCE = KeyguardEmergencyHooks()

        private const val BOTTOM_PAD_DP = 32
        private const val CLS_BUTTON = "com.android.keyguard.EmergencyButton"
        private const val CLS_ECA = "com.android.keyguard.EmergencyCarrierArea"
        private const val KEY_HIDE = "hide_emergency_call_button"
        private const val KEY_MASTER = "master_switch"
        private const val PREFS = "nevis_prefs"
        private const val TAG = "Nevis.KeyguardEmergency"

        private val TARGET_ROOTS = setOf(
            "com.android.keyguard.KeyguardPINView",
            "com.android.keyguard.KeyguardPasswordView",
            "com.android.keyguard.KeyguardPatternView",
        )
        private val SKIP_ROOTS = setOf(
            "com.android.keyguard.KeyguardSimPinView",
            "com.android.keyguard.KeyguardSimPukView",
        )
        private val hidden: MutableMap<View, Boolean> =
            Collections.synchronizedMap(WeakHashMap<View, Boolean>())
        private val padOfParent: MutableMap<View, Int> =
            Collections.synchronizedMap(WeakHashMap<View, Int>())

        /** R8 synthetic 回调：由 DispatchHookerB(ctorKind=1, variant=0) 转交。签名必须与反编译一致。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$3$0`(
            self: KeyguardEmergencyHooks,
            module: YukiModule,
            chain: XposedInterface.Chain,
        ): Any? {
            Checks.f(chain, "chain")
            val proceed = chain.proceed()
            val view = chain.thisObject as? View
            if (view != null) runCatching { self.enforceHide(module, view) }
            return proceed
        }
    }
}

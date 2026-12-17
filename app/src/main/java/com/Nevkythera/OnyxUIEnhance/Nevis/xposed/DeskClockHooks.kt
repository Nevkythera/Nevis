package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.res.Resources
import android.os.Bundle
import android.util.SparseArray
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.TextView
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.AccumulatorList
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.FieldRef
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.InvokeCallback
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListFactory
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.RetryCounter
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.WalkCallback
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap
import org.xmlpull.v1.XmlPullParser

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】时钟小屏适配（缩小倒计时与秒表控件）。
 *
 * 作用域：com.android.deskclock；配置键：deskclock_compact_ui。
 * 还原程度：编译级 —— jadx 的 Result.Failure 冗余模式清理为 runCatching 等价写法；
 * R8 synthetic lambda 回调由 WalkCallback / DispatchHookerA 桩替代，静态签名保持与 Java 版一致。
 */
class DeskClockHooks private constructor() {
    private fun applyCompact(module: YukiModule, view: View) {
        synchronized(handled) {
            if (handled.containsKey(view)) return
            handled[view] = true
            val counter = RetryCounter()
            walk(view, WalkCallback(0, view.resources, counter))
            if (counter.f3792d > 0) {
                HookLog.i(module, TAG, "event=compact result=ok hits=${counter.f3792d} root=${view.javaClass.simpleName}")
            }
        }
    }

    private fun dp(view: View, dp: Float): Int = (dp * view.resources.displayMetrics.density + 0.5f).toInt()

    private fun guardRootBottomPadding(view: View) {
        val viewGroup = view.parent as? ViewGroup ?: return
        val max = dp(viewGroup, 80.0f)
        val edge = dp(viewGroup, SIDE_EDGE_DP)
        trim(viewGroup, max, edge)
        runCatching {
            viewGroup.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean = `guardRootBottomPadding$lambda$0$0`(viewGroup, max, edge)
            })
        }
    }

    private fun nameOf(resources: Resources, id: Int): String? {
        if (id == CL_UNSET) return null
        idNames.get(id)?.let { return it }
        val name = runCatching { resources.getResourceEntryName(id) }.getOrNull()
        if (name != null) idNames.put(id, name)
        return name
    }

    private fun relaxRatio(view: View) {
        setLpField(view, "dimensionRatio", null)
        setLpField(view, "matchConstraintMaxWidth", 0)
        setLpField(view, "matchConstraintMaxHeight", 0)
    }

    private fun setLpField(view: View, name: String, value: Any?) {
        val lp = view.layoutParams ?: return
        runCatching {
            val field = lp.javaClass.getField(name)
            when (value) {
                is Int -> field.setInt(lp, value)
                is Float -> field.setFloat(lp, value)
                else -> field.set(lp, value)
            }
            view.layoutParams = lp
        }
    }

    private fun siblingId(view: View, resources: Resources, name: String): Int {
        val viewGroup = view.parent as? ViewGroup ?: return CL_UNSET
        for (i in 0 until viewGroup.childCount) {
            val child = viewGroup.getChildAt(i)
            if (child != null && child !== view && Checks.b(nameOf(resources, child.id), name)) {
                return child.id
            }
        }
        return CL_UNSET
    }

    private fun smallPadding(view: View, dp: Float) {
        val pad = dp(view, dp)
        view.setPaddingRelative(pad, view.paddingTop, pad, view.paddingBottom)
    }

    private fun stackStopwatchTime(view: View) {
        val linearLayout = view.parent as? LinearLayout ?: return
        if (linearLayout.orientation != LinearLayout.VERTICAL) {
            linearLayout.orientation = LinearLayout.VERTICAL
            linearLayout.gravity = 17 // Gravity.CENTER
        }
        val lp = view.layoutParams
        if (lp is LinearLayout.LayoutParams) {
            lp.width = -2 // WRAP_CONTENT
            lp.height = -2
            lp.weight = 0.0f
            view.layoutParams = lp
        }
        val parentLp = linearLayout.layoutParams
        parentLp.width = dp(linearLayout, SIDE_DIGITS_WIDTH_DP)
        parentLp.height = -2
        linearLayout.layoutParams = parentLp
        setLpField(linearLayout, "dimensionRatio", null)
        setLpField(linearLayout, "matchConstraintMaxWidth", 0)
        setLpField(linearLayout, "matchConstraintMaxHeight", 0)
        setLpField(linearLayout, "horizontalBias", 1.0f)
        setLpField(linearLayout, "verticalBias", 0.5f)
    }

    private fun switchOn(module: YukiModule): Boolean {
        val master = if (HookConfigCache.contains(KEY_MASTER)) {
            HookConfigCache.getBoolean(KEY_MASTER, true)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_MASTER, true) }.getOrDefault(true)
        }
        if (!master) return false
        return if (HookConfigCache.contains(KEY_COMPACT)) {
            HookConfigCache.getBoolean(KEY_COMPACT, false)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_COMPACT, false) }.getOrDefault(false)
        }
    }

    private fun walk(view: View, callback: InvokeCallback) {
        callback.invoke(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                if (child != null) walk(child, callback)
            }
        }
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        Checks.f(module, "module")
        Checks.f(cl, "cl")
        val inflaterCls = runCatching { cl.loadClass("android.view.LayoutInflater") }.getOrNull()
        if (inflaterCls == null) {
            HookLog.w(module, TAG, "event=install result=skip reason=inflater_not_found")
            return
        }
        val targets = ListFactory.l()
        runCatching { inflaterCls.getMethod("inflate", Int::class.javaPrimitiveType, ViewGroup::class.java, Boolean::class.javaPrimitiveType) }
            .getOrNull()?.let { targets.add(FieldRef("inflate_int", it)) }
        runCatching { inflaterCls.getMethod("inflate", XmlPullParser::class.java, ViewGroup::class.java, Boolean::class.javaPrimitiveType) }
            .getOrNull()?.let { targets.add(FieldRef("inflate_parser", it)) }
        val fragmentCls = runCatching { cl.loadClass("androidx.fragment.app.Fragment") }.getOrNull()
        if (fragmentCls != null) {
            runCatching { fragmentCls.getMethod("onViewCreated", View::class.java, Bundle::class.java) }
                .getOrNull()?.let { targets.add(FieldRef("fragment_on_view_created", it)) }
        }
        val e6 = ListFactory.e(targets)
        if (e6.isEmpty()) {
            HookLog.w(module, TAG, "event=install result=skip reason=no_hook_target")
            return
        }
        // 【实机修复】原 jadx 把 ArrayList 的 ListItr 强转为 ListIteratorStub 占位调整器
        // （hasNext() 恒 false）：运行期一个 hook 都挂不上。改为标准 Iterator 遍历。
        val iterator: Iterator<*> = e6.iterator()
        while (iterator.hasNext()) {
            val descriptor = iterator.next() as? FieldRef ?: continue
            val label = descriptor.f8781d as? String ?: continue
            val target = descriptor.f8782e as? Method ?: continue
            target.isAccessible = true
            val hooked = runCatching {
                module.hook(target).setId("deskclock_compact_$label").setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept(DispatchHookerA(INSTANCE, module, label, 1))
                true
            }.getOrElse { t ->
                HookLog.w(module, TAG, "event=install id=$label result=fail err=${t.javaClass.simpleName}:${t.message}")
                false
            }
            HookLog.i(module, TAG, "event=install id=$label result=${if (hooked) "ok" else "fail"} enabled=${switchOn(module)}")
        }
    }

    companion object {
        @JvmField val INSTANCE = DeskClockHooks()

        private const val CL_UNSET = -1
        private const val DIGIT_MARGIN_DP = 2.0f
        private const val KEY_COMPACT = "deskclock_compact_ui"
        private const val KEY_MASTER = "master_switch"
        private const val MAX_TIMER_CIRCLE_DP = 160.0f
        private const val PREFS = "nevis_prefs"
        private const val SIDE_CIRCLE_DP = 88.0f
        private const val SIDE_DIGITS_WIDTH_DP = 96.0f
        private const val SIDE_EDGE_DP = 8.0f
        private const val SIDE_HUNDREDTHS_SP = 12.0f
        private const val SIDE_MAIN_SP = 20.0f
        private const val SIDE_ROW_HEIGHT_DP = 104.0f
        private const val SMALL_PAD_DP = 4.0f
        private const val TAG = "Nevis.DeskClock"
        private const val TIMER_ITEM_SP = 28.0f
        private const val TIME_SETUP_SP = 40.0f

        private val DIGIT_IDS = setOf(
            "timer_setup_digit_0", "timer_setup_digit_00", "timer_setup_digit_1", "timer_setup_digit_2",
            "timer_setup_digit_3", "timer_setup_digit_4", "timer_setup_digit_5", "timer_setup_digit_6",
            "timer_setup_digit_7", "timer_setup_digit_8", "timer_setup_digit_9", "timer_setup_delete",
        )
        private val handled: MutableMap<View, Boolean> = Collections.synchronizedMap(WeakHashMap())
        private val idNames = SparseArray<String>()

        /** R8 synthetic 默认参数桩：smallPadding(view, f6=4.0f)。 */
        @JvmStatic
        fun `smallPadding$default`(self: DeskClockHooks, view: View, f6: Float, mask: Int, marker: Any?) {
            var value = f6
            if (mask and 2 != 0) value = SMALL_PAD_DP
            self.smallPadding(view, value)
        }

        /** 每帧裁剪根容器的底部 padding（对齐原 OnPreDrawListener）。 */
        @JvmStatic
        private fun `guardRootBottomPadding$lambda$0$0`(viewGroup: ViewGroup, max: Int, edge: Int): Boolean {
            trim(viewGroup, max, edge)
            return true
        }

        @JvmStatic
        private fun trim(viewGroup: ViewGroup, max: Int, edge: Int) {
            if (viewGroup.paddingBottom > max) {
                viewGroup.setPadding(viewGroup.paddingLeft, viewGroup.paddingTop, viewGroup.paddingRight, edge)
            }
        }

        /**
         * WalkCallback(variant=0) 转发入口：遍历 View 树，对命中的倒计时/秒表控件做小屏缩放。
         * 对应原 jadx 的 applyCompact$lambda$1。
         */
        @JvmStatic
        fun `applyCompact$lambda$1`(resources: Resources?, counter: RetryCounter?, v: View?) {
            if (v == null) return
            val self = INSTANCE
            Checks.c(resources)
            val nameOf = self.nameOf(resources ?: return, v.id) ?: return
            val unset: Int? = CL_UNSET
            val half = 0.5f
            val zeroF = 0.0f

            when (nameOf) {
                "timer_setup_time" -> {
                    (v as? TextView)?.setTextSize(2, TIME_SETUP_SP)
                    val pad = self.dp(v, 4.0f)
                    v.setPaddingRelative(self.dp(v, SIDE_EDGE_DP), pad, self.dp(v, SIDE_EDGE_DP), pad)
                    v.minimumHeight = self.dp(v, 48.0f)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "timer_setup_digits" -> {
                    self.relaxRatio(v)
                    `smallPadding$default`(self, v, 0.0f, 2, null)
                    val lp = v.layoutParams
                    if (lp is ViewGroup.MarginLayoutParams) {
                        lp.bottomMargin = self.dp(v, 4.0f)
                        v.layoutParams = lp
                    }
                    var parent = v.parent
                    while (parent is View) {
                        val pv = parent
                        if (pv.paddingBottom >= self.dp(pv, 80.0f)) {
                            pv.setPadding(pv.paddingLeft, pv.paddingTop, pv.paddingRight, self.dp(pv, SIDE_EDGE_DP))
                            counter?.f3792d = counter.f3792d + 1
                        }
                        parent = pv.parent
                    }
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                in DIGIT_IDS -> {
                    self.relaxRatio(v)
                    val lp = v.layoutParams
                    if (lp is ViewGroup.MarginLayoutParams) {
                        val m = self.dp(v, DIGIT_MARGIN_DP)
                        lp.setMargins(m, m, m, m)
                        v.layoutParams = lp
                    }
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "stopwatch_time_wrapper" -> {
                    val lp = v.layoutParams
                    lp.height = self.dp(v, SIDE_ROW_HEIGHT_DP)
                    v.layoutParams = lp
                    self.setLpField(v, "dimensionRatio", null)
                    self.setLpField(v, "matchConstraintMaxWidth", 0)
                    self.setLpField(v, "matchConstraintMaxHeight", 0)
                    self.setLpField(v, "startToStart", 0)
                    self.setLpField(v, "endToEnd", 0)
                    self.setLpField(v, "startToEnd", unset)
                    self.setLpField(v, "endToStart", unset)
                    self.setLpField(v, "leftToLeft", 0)
                    self.setLpField(v, "rightToRight", 0)
                    self.setLpField(v, "horizontalBias", half)
                    self.setLpField(v, "topToTop", 0)
                    self.setLpField(v, "topToBottom", unset)
                    self.setLpField(v, "bottomToTop", unset)
                    self.setLpField(v, "bottomToBottom", unset)
                    self.setLpField(v, "verticalBias", zeroF)
                    val lp4 = v.layoutParams
                    if (lp4 is ViewGroup.MarginLayoutParams) {
                        lp4.leftMargin = self.dp(v, SIDE_EDGE_DP)
                        lp4.rightMargin = self.dp(v, SIDE_EDGE_DP)
                        lp4.topMargin = self.dp(v, SIDE_EDGE_DP)
                        lp4.bottomMargin = 0
                        v.layoutParams = lp4
                    }
                    v.setPadding(0, 0, 0, 0)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "stopwatch_circle" -> {
                    val size = self.dp(v, SIDE_CIRCLE_DP)
                    val lp = v.layoutParams
                    lp.width = size
                    lp.height = size
                    v.layoutParams = lp
                    self.setLpField(v, "dimensionRatio", null)
                    self.setLpField(v, "matchConstraintMaxWidth", 0)
                    self.setLpField(v, "matchConstraintMaxHeight", 0)
                    self.setLpField(v, "horizontalBias", zeroF)
                    self.setLpField(v, "verticalBias", half)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "stopwatch_time_text" -> {
                    (v as? TextView)?.setTextSize(2, SIDE_MAIN_SP)
                    v.setPadding(0, 0, 0, 0)
                    self.stackStopwatchTime(v)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "stopwatch_hundredths_text" -> {
                    (v as? TextView)?.setTextSize(2, SIDE_HUNDREDTHS_SP)
                    v.setPadding(0, 0, 0, 0)
                    self.stackStopwatchTime(v)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "circle_container" -> {
                    self.setLpField(v, "matchConstraintMaxHeight", self.dp(v, MAX_TIMER_CIRCLE_DP))
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "timer_time_text" -> {
                    (v as? TextView)?.setTextSize(2, TIMER_ITEM_SP)
                    self.smallPadding(v, SIDE_EDGE_DP)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                "laps_list" -> {
                    val hasConstraint = runCatching { v.layoutParams.javaClass.getField("topToBottom") }.isSuccess
                    if (hasConstraint) {
                        val siblingId = self.siblingId(v, resources, "stopwatch_time_wrapper")
                        val lp = v.layoutParams
                        lp.height = 0
                        v.layoutParams = lp
                        self.setLpField(v, "matchConstraintMaxHeight", 0)
                        self.setLpField(v, "topToTop", unset)
                        self.setLpField(v, "bottomToTop", unset)
                        self.setLpField(v, "bottomToBottom", 0)
                        self.setLpField(v, "verticalBias", zeroF)
                        if (siblingId != CL_UNSET) self.setLpField(v, "topToBottom", siblingId)
                        val lp7 = v.layoutParams
                        if (lp7 is ViewGroup.MarginLayoutParams) {
                            lp7.topMargin = self.dp(v, 4.0f)
                            lp7.bottomMargin = 0
                            v.layoutParams = lp7
                        }
                    }
                    v.setPadding(v.paddingLeft, 0, v.paddingRight, self.dp(v, SIDE_EDGE_DP))
                    self.guardRootBottomPadding(v)
                    counter?.f3792d = counter.f3792d + 1
                    return
                }
                else -> return
            }
        }

        /** DispatchHookerA(variant=1) 转发入口。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$2$0$0`(
            self: DeskClockHooks,
            module: YukiModule,
            id: String?,
            chain: XposedInterface.Chain,
        ): Any? {
            Checks.f(chain, "chain")
            val proceed = chain.proceed()
            try {
                if (self.switchOn(module)) {
                    var view: View? = null
                    if (Checks.b(id, "fragment_on_view_created")) {
                        val args = chain.args
                        Checks.e(args, "getArgs(...)")
                        val first = ListCompat.m0(args)
                        if (first is View) view = first
                    } else if (proceed is View) {
                        view = proceed
                    }
                    if (view != null) self.applyCompact(module, view)
                }
                return proceed
            } catch (t: Throwable) {
                HookLog.e(module, TAG, "event=compact_hook id=$id result=fail msg=${t.message}")
                return proceed
            }
        }
    }
}

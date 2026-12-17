package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.ListCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.PrefixCompat
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Field
import java.lang.reflect.Method

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】全屏模式下收起状态栏（横屏）。
 *
 * 作用域：com.android.systemui；配置键：fix_fullscreen_collapse_bars（与 UI 侧 NevisConfig 一致）。
 *
 * 来源：0.2.47 release APK 经 jadx 反编译；R8 混淆后的包名/类名已还原成本工程路径。
 * 还原程度：编译级 —— jadx 的 try/catch + kotlin.Result.Failure 冗余模式已清理为 runCatching 等价写法；
 * R8 synthetic lambda 回调由 DispatchHookerA 编译期桩替代，静态签名保持与 Java 版一致。
 */
class FullscreenBarsHooks private constructor() {
    private fun applyOnyx19Chrome(obj: Any): Float {
        val viewOf = viewOf(obj, fStatusBarView) ?: return -1.0f
        val alpha = if (intOf(obj, fWindowState, 0) == WINDOW_STATE_SHOWING) 1.0f else 0.0f
        runCatching {
            viewOf.alpha = alpha
            val content = viewOf(obj, fStatusBarContent)
            if (content != null) content.alpha = 1.0f
            viewOf.background = baselineBackground
        }
        return alpha
    }

    private fun boolOf(obj: Any, field: Field?, fallback: Boolean): Boolean {
        if (field == null) return fallback
        return runCatching { field.getBoolean(obj) }.getOrDefault(fallback)
    }

    private fun cleanupPolicyBackup(module: YukiModule, context: Context?) {
        if (cleanupDone || context == null) return
        cleanupDone = true
        runCatching {
            val ctx = runCatching { context.createDeviceProtectedStorageContext() }
                .getOrDefault(context)
            val prefs = ctx.getSharedPreferences(POLICY_BACKUP_PREFS, 0)
            val backup = prefs.getString(POLICY_BACKUP_KEY, null)
            val current = Settings.Global.getString(context.contentResolver, KEY_POLICY_CONTROL)
            if (backup != null) {
                Settings.Global.putString(context.contentResolver, KEY_POLICY_CONTROL, backup)
                prefs.edit().remove(POLICY_BACKUP_KEY).apply()
                diagW(module, "event=fs_bars_policy result=backup_restored from='$current' to='$backup'")
            } else {
                val immersive = current != null && PrefixCompat.j0(current, "immersive.", false)
                diagW(module, "event=fs_bars_policy result=readonly value='$current' immersive_mode=${if (immersive) "ON" else "OFF"}")
            }
        }.onFailure { t ->
            INSTANCE.diagW(module, "event=fs_bars_policy result=error msg=${t.javaClass.simpleName}:${t.message}")
        }
    }

    private fun diagW(module: YukiModule, str: String) {
        Log.w(TAG, str)
        HookLog.w(module, TAG, str)
    }

    private fun ensureBaseline(view: View) {
        if (baselineCaptured) return
        baselineCaptured = true
        baselineBackground = view.background
    }

    /** 沿继承链查找声明字段并 setAccessible(true)（原包 smali 还原）。 */
    private fun findField(startClass: Class<*>, fieldName: String): Field? {
        var cursor: Class<*>? = startClass
        while (cursor != null && cursor != Any::class.java) {
            try {
                val found = cursor.getDeclaredField(fieldName)
                found.isAccessible = true
                return found
            } catch (ignored: Throwable) {
                // 继续向父类查找。
            }
            cursor = cursor.superclass
        }
        return null
    }

    private fun intOf(obj: Any, field: Field?, fallback: Int): Int {
        if (field == null) return fallback
        return runCatching { field.getInt(obj) }.getOrDefault(fallback)
    }

    private fun logDiagOnce(module: YukiModule, obj: Any, view: View) {
        if (diagLogged) return
        diagLogged = true
        diagW(
            module,
            "event=fs_bars_diag enabled=${switchOn(module)} orient=${orientationName(orientationOf(view))}" +
                " windowState=${intOf(obj, fWindowState, 0)} hidden=${boolOf(obj, fWindowHidden, false)}" +
                " panelExpanded=${boolOf(obj, fPanelExpanded, false)} state=${intOf(obj, fState, 0)}"
        )
    }

    private fun logThrottled(module: YukiModule, str: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLogMs < LOG_THROTTLE_MS) return
        lastLogMs = now
        HookLog.i(module, TAG, str)
    }

    private fun orientationName(i: Int): String = when (i) {
        ORIENTATION_PORTRAIT -> "portrait"
        ORIENTATION_LANDSCAPE -> "landscape"
        else -> "unknown($i)"
    }

    private fun orientationOf(view: View): Int =
        runCatching { view.resources.configuration.orientation }.getOrDefault(0)

    private fun switchOn(module: YukiModule): Boolean {
        val master: Boolean = if (HookConfigCache.contains(KEY_MASTER)) {
            HookConfigCache.getBoolean(KEY_MASTER, true)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_MASTER, true) }
                .getOrDefault(true)
        }
        if (!master) return false
        return if (HookConfigCache.contains(KEY_FIX)) {
            HookConfigCache.getBoolean(KEY_FIX, false)
        } else {
            runCatching { module.getRemotePreferences(PREFS).getBoolean(KEY_FIX, false) }
                .getOrDefault(false)
        }
    }

    private fun systemUiContext(): Context? = runCatching {
        val app = Class.forName("android.app.ActivityThread")
            .getMethod("currentApplication")
            .invoke(null)
        app as? Context
    }.getOrNull()

    private fun viewOf(obj: Any, field: Field?): View? {
        if (field == null) return null
        return runCatching { field.get(obj) as? View }.getOrNull()
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        Checks.f(module, "module")
        Checks.f(cl, "cl")
        val cls = runCatching { cl.loadClass(CLS_STATUS_BAR) }.getOrNull()
        if (cls == null) {
            diagW(module, "event=fs_bars_install result=skip reason=class_not_found cls=$CLS_STATUS_BAR")
            return
        }
        fStatusBarView = findField(cls, "mStatusBarView")
        fStatusBarContent = findField(cls, "mStatusBarContent")
        fWindowState = findField(cls, "mStatusBarWindowState")
        fWindowHidden = findField(cls, "mStatusBarWindowHidden")
        fPanelExpanded = findField(cls, "mPanelExpanded")
        fState = findField(cls, "mState")
        if (fStatusBarView == null || fWindowState == null) {
            diagW(
                module,
                "event=fs_bars_install result=skip reason=field_not_found view=${fStatusBarView != null}" +
                    " state=${fWindowState != null} content=${fStatusBarContent != null}"
            )
            return
        }
        val method = runCatching {
            cls.getDeclaredMethod("setWindowState", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        }.getOrNull()
        val method2 = runCatching {
            cls.getDeclaredMethod("setPanelExpanded", Boolean::class.javaPrimitiveType)
        }.getOrNull()
        if (method == null || method2 == null) {
            diagW(
                module,
                "event=fs_bars_install result=skip reason=method_not_found setWindowState=${method != null}" +
                    " setPanelExpanded=${method2 != null}"
            )
            return
        }
        method.isAccessible = true
        method2.isAccessible = true
        module.hook(method).setId("sysui_fs_bars_window_state").setPriority(50)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept(DispatchHookerA(module, 2))
        module.hook(method2).setId("sysui_fs_bars_panel_expanded").setPriority(50)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept(DispatchHookerA(module, 3))
        cleanupPolicyBackup(module, systemUiContext())
        diagW(
            module,
            "event=fs_bars_install result=ok targets=setWindowState,setPanelExpanded key=$KEY_FIX" +
                " enabled=${switchOn(module)} fields(view=${fStatusBarView != null},state=${fWindowState != null}" +
                ",content=${fStatusBarContent != null},hidden=${fWindowHidden != null}" +
                ",expanded=${fPanelExpanded != null},state2=${fState != null})"
        )
    }

    companion object {
        @JvmField val INSTANCE = FullscreenBarsHooks()

        private const val CLS_STATUS_BAR = "com.android.systemui.statusbar.phone.StatusBar"
        private const val KEY_FIX = "fix_fullscreen_collapse_bars"
        private const val KEY_MASTER = "master_switch"
        private const val KEY_POLICY_CONTROL = "policy_control"
        private const val LOG_THROTTLE_MS = 2000L
        private const val ORIENTATION_LANDSCAPE = 2
        private const val ORIENTATION_PORTRAIT = 1
        private const val POLICY_BACKUP_KEY = "original_policy_control"
        private const val POLICY_BACKUP_PREFS = "nevis_fs_bars_policy_backup"
        private const val PREFS = "nevis_prefs"
        private const val TAG = "Nevis.FullscreenBars"
        private const val WINDOW_STATE_SHOWING = 0

        @Volatile private var baselineBackground: Drawable? = null
        @Volatile private var baselineCaptured = false
        @Volatile private var cleanupDone = false
        @Volatile private var diagLogged = false
        @Volatile private var fPanelExpanded: Field? = null
        @Volatile private var fState: Field? = null
        @Volatile private var fStatusBarContent: Field? = null
        @Volatile private var fStatusBarView: Field? = null
        @Volatile private var fWindowHidden: Field? = null
        @Volatile private var fWindowState: Field? = null
        @Volatile private var lastLogMs = 0L
        @Volatile private var lastWsKey: String? = null

        /** R8 synthetic 默认参数桩：boolOf(obj, field, z4=false)。 */
        @JvmStatic
        fun `boolOf$default`(self: FullscreenBarsHooks, obj: Any, field: Field?, z4: Boolean, mask: Int, marker: Any?): Boolean {
            var value = z4
            if (mask and 4 != 0) value = false
            return self.boolOf(obj, field, value)
        }

        /** R8 synthetic 默认参数桩：intOf(obj, field, i6=0)。 */
        @JvmStatic
        fun `intOf$default`(self: FullscreenBarsHooks, obj: Any, field: Field?, i6: Int, mask: Int, marker: Any?): Int {
            var value = i6
            if (mask and 4 != 0) value = 0
            return self.intOf(obj, field, value)
        }

        /** DispatchHookerA(ctorKind=1, variant=2) 转发入口。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$4`(module: YukiModule, chain: XposedInterface.Chain): Any? {
            Checks.f(chain, "chain")
            val thisObject = chain.thisObject
            val viewOf = thisObject?.let { INSTANCE.viewOf(it, fStatusBarView) }
            if (viewOf != null) {
                val ctx = runCatching { viewOf.context }.getOrNull()
                INSTANCE.cleanupPolicyBackup(module, ctx)
            }
            val args = chain.args
            Checks.e(args, "getArgs(...)")
            val n0 = ListCompat.n0(args, 0)
            val n1 = ListCompat.n0(args, 1)
            val n2 = ListCompat.n0(args, 2)
            val orient = viewOf?.let { v -> INSTANCE.orientationName(INSTANCE.orientationOf(v)) } ?: "unknown"
            val hiddenBefore = thisObject?.let { INSTANCE.boolOf(it, fWindowHidden, false) } ?: false
            val windowStateBefore = thisObject?.let { INSTANCE.intOf(it, fWindowState, 0) } ?: -1
            val enabled = INSTANCE.switchOn(module)
            val key = "$n0|$n1|$n2|$orient|$hiddenBefore|$windowStateBefore|$enabled"
            if (!Checks.b(key, lastWsKey)) {
                lastWsKey = key
                INSTANCE.diagW(
                    module,
                    "event=fs_bars_ws display=$n0 window=$n1 state=$n2 orient=$orient hiddenBefore=$hiddenBefore" +
                        " windowStateBefore=$windowStateBefore enabled=$enabled"
                )
            }
            if (!enabled || thisObject == null || viewOf == null) return chain.proceed()
            INSTANCE.ensureBaseline(viewOf)
            INSTANCE.logDiagOnce(module, thisObject, viewOf)
            val proceed = chain.proceed()
            val alpha = INSTANCE.applyOnyx19Chrome(thisObject)
            INSTANCE.logThrottled(
                module,
                "event=fs_bars_apply src=setWindowState" +
                    " windowState=${`intOf$default`(INSTANCE, thisObject, fWindowState, 0, 4, null)}" +
                    " hidden=${`boolOf$default`(INSTANCE, thisObject, fWindowHidden, false, 4, null)}" +
                    " expanded=${`boolOf$default`(INSTANCE, thisObject, fPanelExpanded, false, 4, null)}" +
                    " state=${`intOf$default`(INSTANCE, thisObject, fState, 0, 4, null)}" +
                    " orient=$orient alpha=$alpha"
            )
            return proceed
        }

        /** DispatchHookerA(ctorKind=1, variant=3) 转发入口。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$5`(module: YukiModule, chain: XposedInterface.Chain): Any? {
            Checks.f(chain, "chain")
            if (!INSTANCE.switchOn(module)) return chain.proceed()
            val thisObject = chain.thisObject ?: return chain.proceed()
            val viewOf = INSTANCE.viewOf(thisObject, fStatusBarView) ?: return chain.proceed()
            INSTANCE.cleanupPolicyBackup(module, runCatching { viewOf.context }.getOrNull())
            INSTANCE.ensureBaseline(viewOf)
            INSTANCE.logDiagOnce(module, thisObject, viewOf)
            val args = chain.args
            Checks.e(args, "getArgs(...)")
            val expanded = ListCompat.n0(args, 0)
            val proceed = chain.proceed()
            val alpha = INSTANCE.applyOnyx19Chrome(thisObject)
            INSTANCE.logThrottled(
                module,
                "event=fs_bars_panel expanded=$expanded" +
                    " windowState=${`intOf$default`(INSTANCE, thisObject, fWindowState, 0, 4, null)}" +
                    " hidden=${`boolOf$default`(INSTANCE, thisObject, fWindowHidden, false, 4, null)}" +
                    " orient=${INSTANCE.orientationName(INSTANCE.orientationOf(viewOf))} alpha=$alpha"
            )
            return proceed
        }
    }
}

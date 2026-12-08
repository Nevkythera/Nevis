package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.hardware.display.DisplayManager
import android.os.Build
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.util.function.BiConsumer
import java.util.function.BiPredicate

/**
 * 「禁用 FLAG_SECURE」—— 照搬 [LSPosed/DisableFlagSecure](https://github.com/LSPosed/DisableFlagSecure)
 * 的 AOSP hook 实现，允许在设置了 FLAG_SECURE 的隐私界面下截图 / 录屏，并关闭 Android 14+ 的
 * 截图检测、Android 15+ 的录屏检测。
 *
 * ## 与原项目 / 各定制 ROM 的差异
 * - **只保留 AOSP（main）分支**：本模块面向OnyxUI安卓 11（API 30），故删除了上游针对
 *   小米 HyperOS / 三星 OneUI / OPPO·一加 OPlus / 魅族 Flyme / 小米 MIUI 的私有 hook 分支。
 *   这些分支挂在定制 ROM 的私有类上，在 AOSP OnyxUI环境下类根本不存在，运行时只会因
 *    `ClassNotFoundException` 被静默跳过，留着只增加维护噪声、误导读者。
 * - **加开关门控**：每个 hook 的 intercept 都先读 [NevisConfig.KEY_DISABLE_FLAG_SECURE]
 *   （默认关闭）。关闭时一律 `chain.proceed()` 原样放行，行为与未安装模块完全一致。开关经
 *   `getRemotePreferences` 实时读取，拨动后经 pending 门控确认、重启作用域生效（本键登记进
 *   [NevisConfig.SCOPE_TAGS]，作用域为 system_server + SystemUI）。
 * - **不搬 `hookOnResume()`**：原项目在「模块作用域未选中推荐应用」时给 Activity 弹
 *   "Incorrect module usage" 对话框，对 Nevis 无意义且会给所有第三方 app 弹窗。
 * - **版本常量与 StackWalker**：上游用 `SDK_INT_FULL >= BAKLAVA_1`（该常量 compileSdk 36
 *   未提供、目标机 API 30 更没有此字段，直接访问会 NoSuchFieldError）与
 *   `java.lang.StackWalker`（Android 无此类）。这里改用数值版本常量 + 统一的
 *   `Throwable().stackTrace` 栈帧判定（即上游 SDK<34 分支的实现），语义一致。
 *
 * ## 生效范围（由 LSPosed 作用域决定）
 * - **system_server**（`onSystemServerStarting`）：WindowState.isSecureLocked、
 *   ScreenCapture 的 CaptureArgs、DisplayControl / VirtualDisplayAdapter、
 *   ScreenshotHardwareBuffer、ActivityTaskManagerService 截图检测（U+）、
 *   WindowManagerService 录屏检测（V+）、ActivityManagerService 黑屏权限检查（S~T）。
 * - **app 进程**（`onPackageReady`，仅 `com.android.systemui`）：SystemUI 内的
 *   ScreenCapture（S~T 路径）。
 *
 * 所有 hook 安装都用 [safe] 逐项隔离，绝不因某个类/方法不存在而中断其它 hook。
 */
object DisableFlagSecureHooks {

    private const val TAG = "Nevis"
    private const val PREFS = NevisConfig.PREFS_NAME

    // ---- 上游的包名常量（AOSP 仅 SystemUI 一个 app 侧分支）----
    private const val SYSTEMUI = "com.android.systemui"

    // ---- 版本阈值：写成字面量，避免访问旧系统不存在的 SDK 常量字段 ----
    private const val U = 34          // UPSIDE_DOWN_CAKE (Android 14)
    private const val V = 35          // VANILLA_ICE_CREAM (Android 15)
    private const val BAKLAVA = 36    // BAKLAVA (Android 16)，上游 BAKLAVA_1 的近似阈值

    private val sdk: Int get() = Build.VERSION.SDK_INT
    private val isAtLeastU: Boolean get() = sdk >= U
    private val isAtLeastV: Boolean get() = sdk >= V
    /** 上游 `SDK_INT >= BAKLAVA && SDK_INT_FULL >= BAKLAVA_1` 的等价近似。 */
    private val isBaklava1: Boolean get() = sdk >= BAKLAVA

    /** 读不到远程偏好时保持上一次的结果，避免框架偶发返回 null 时功能抖动。 */
    @Volatile private var lastKnown = false

    /** 总开关 + 本功能开关（默认关闭）。任何异常都按「关闭」兜底，绝不误改系统行为。 */
    private fun switchOn(module: XposedModule): Boolean {
        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
            ?: return lastKnown
        val on = runCatching {
            prefs.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true) &&
                prefs.getBoolean(NevisConfig.KEY_DISABLE_FLAG_SECURE, false)
        }.getOrDefault(lastKnown)
        lastKnown = on
        return on
    }

    /** 每项 hook 独立 try/catch：类不存在（如非 AOSP 路径）静默跳过，其它异常记一行日志。 */
    private inline fun safe(module: XposedModule, name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            if (t !is ClassNotFoundException) {
                HookLog.w(
                    module, TAG,
                    "event=dfs_hook result=fail name=$name err=${t.javaClass.simpleName}",
                )
            }
        }
    }

    /** 上游 `hookE()`：hook + setId(方法签名)，保证 hook id 唯一、不与 Nevis 其它 hook 冲突。 */
    private fun hookE(module: XposedModule, executable: Executable): XposedInterface.HookBuilder =
        module.hook(executable).setId("dfs_" + executable.toGenericString())

    /** 上游 `hookMethods()`：按方法名批量 hook（同名重载全部挂上）。 */
    private fun hookMethods(
        module: XposedModule,
        clazz: Class<*>,
        names: Array<out String>,
        hooker: (XposedInterface.Chain) -> Any?,
    ) {
        val wanted = names.toHashSet()
        clazz.declaredMethods.filter { it.name in wanted }.forEach { m ->
            hookE(module, m).intercept { chain -> hooker(chain) }
        }
    }

    // ======================================================================
    // system_server 侧（NevisModule.onSystemServerStarting 调用）
    // ======================================================================

    fun installSystemServer(module: XposedModule, cl: ClassLoader) {
        // 上游 deoptimizeSystemServer：解除 ART 内联，保证下面的 hook 真正生效。
        safe(module, "deoptimize") { deoptimizeSystemServer(module, cl) }

        if (isAtLeastV) {
            // Android 15+ 录屏检测
            safe(module, "WindowManagerService") { hookWindowManagerService(module, cl) }
        }
        if (isAtLeastU) {
            // Android 14+ 截图检测
            safe(module, "ActivityTaskManagerService") { hookActivityTaskManagerService(module, cl) }
        }

        // S~Baklava：截屏合成参数强制允许捕获安全图层
        safe(module, "ScreenCapture") { hookScreenCapture(module, cl) }

        if (!isAtLeastU) {
            // S~T：CAPTURE_BLACKOUT_CONTENT 权限检查换成 READ_FRAME_BUFFER
            safe(module, "ActivityManagerService") { hookActivityManagerService(module, cl) }
        }

        // WifiDisplay / OverlayDisplay / VirtualDisplay
        safe(module, "DisplayControl") { hookDisplayControl(module, cl) }
        safe(module, "VirtualDisplayAdapter") { hookVirtualDisplayAdapter(module, cl) }

        // secureLocked flag：截图时不再被判为安全窗口
        safe(module, "WindowState") { hookWindowState(module, cl) }

        HookLog.i(module, TAG, "event=dfs_install result=ok where=system_server")
    }

    private fun deoptimizeSystemServer(module: XposedModule, cl: ClassLoader) {
        deoptimizeMethods(module, cl.loadClass("com.android.server.wm.WindowStateAnimator"), "createSurfaceLocked")
        deoptimizeMethods(module, cl.loadClass("com.android.server.wm.WindowManagerService"), "relayoutWindow")
        for (i in 0 until 20) {
            runCatching {
                val c = cl.loadClass("com.android.server.wm.RootWindowContainer\$\$ExternalSyntheticLambda$i")
                if (BiConsumer::class.java.isAssignableFrom(c)) deoptimizeMethods(module, c, "accept")
            }
            runCatching {
                val c = cl.loadClass("com.android.server.wm.DisplayContent\$$i")
                if (BiPredicate::class.java.isAssignableFrom(c)) deoptimizeMethods(module, c, "test")
            }
        }
    }

    private fun deoptimizeMethods(module: XposedModule, clazz: Class<*>, vararg names: String) {
        val wanted = names.toHashSet()
        clazz.declaredMethods.filter { it.name in wanted }.forEach { m ->
            runCatching { module.deoptimize(m) }
        }
    }

    /** `WindowState.isSecureLocked()`：除 surface 创建路径外一律返回 false。 */
    private fun hookWindowState(module: XposedModule, cl: ClassLoader) {
        val ws = cl.loadClass("com.android.server.wm.WindowState")
        val sysServerCl = ws.classLoader
        val m = ws.getDeclaredMethod("isSecureLocked")
        hookE(module, m).intercept { chain ->
            if (!switchOn(module)) return@intercept chain.proceed()
            // 上游 U+ 用 StackWalker、S~T 用 Throwable 栈；这里统一用后者（Android 无 StackWalker）。
            // 语义：surface 创建时保持原生判定，其余（截图 / 录屏判定）一律放行。
            for (frame in Throwable().stackTrace) {
                val n = frame.methodName
                if (n == "setInitialSurfaceControlProperties" || n == "createSurfaceLocked") {
                    val c = runCatching { cl.loadClass(frame.className) }.getOrNull() ?: continue
                    if (c.classLoader == sysServerCl) return@intercept chain.proceed()
                }
            }
            false
        }
    }

    /** `CaptureArgs.mCaptureSecureLayers`（Baklava+ 为 mSecureContentPolicy）强制置为允许。 */
    private fun hookScreenCapture(module: XposedModule, cl: ClassLoader) {
        val screenCaptureClazz: Class<*>
        val captureArgsClazz: Class<*>
        if (isBaklava1) {
            screenCaptureClazz = cl.loadClass("android.window.ScreenCaptureInternal")
            captureArgsClazz = cl.loadClass("android.window.ScreenCaptureInternal\$CaptureArgs")
        } else if (isAtLeastU) {
            screenCaptureClazz = cl.loadClass("android.window.ScreenCapture")
            captureArgsClazz = cl.loadClass("android.window.ScreenCapture\$CaptureArgs")
        } else {
            screenCaptureClazz = cl.loadClass("android.view.SurfaceControl")
            captureArgsClazz = cl.loadClass("android.view.SurfaceControl\$CaptureArgs")
        }
        val secureField: Field = captureArgsClazz.getDeclaredField(
            if (isBaklava1) "mSecureContentPolicy" else "mCaptureSecureLayers",
        )
        secureField.isAccessible = true
        hookMethods(module, screenCaptureClazz, arrayOf("nativeCaptureDisplay", "nativeCaptureLayers")) { chain ->
            if (!switchOn(module)) return@hookMethods chain.proceed()
            runCatching {
                secureField.set(chain.getArg(0), if (isBaklava1) 1 else true)
            }.onFailure {
                HookLog.w(module, TAG, "event=dfs_capture_args result=fail err=${it.javaClass.simpleName}")
            }
            chain.proceed()
        }
    }

    /** `DisplayControl.createDisplay/createVirtualDisplay` 的 secure 参数强制 true。 */
    private fun hookDisplayControl(module: XposedModule, cl: ClassLoader) {
        val dc = if (isAtLeastU) cl.loadClass("com.android.server.display.DisplayControl")
        else cl.loadClass("android.view.SurfaceControl")
        val sysServerCl = dc.classLoader
        val m = dc.getDeclaredMethod(
            if (isAtLeastV) "createVirtualDisplay" else "createDisplay",
            String::class.java,
            Boolean::class.javaPrimitiveType!!,
        )
        hookE(module, m).intercept { chain ->
            if (!switchOn(module)) return@intercept chain.proceed()
            if (!isAtLeastU) {
                for (frame in Throwable().stackTrace) {
                    if (frame.methodName == "createVirtualDisplayLocked") {
                        val c = runCatching { cl.loadClass(frame.className) }.getOrNull() ?: continue
                        if (c.classLoader == sysServerCl) return@intercept chain.proceed()
                    }
                }
            }
            val args = chain.args.toTypedArray()
            if (args.size > 1) args[1] = true
            chain.proceed(args)
        }
    }

    /** `VirtualDisplayAdapter.createVirtualDisplayLocked` 给 flags 加上 VIRTUAL_DISPLAY_FLAG_SECURE。 */
    private fun hookVirtualDisplayAdapter(module: XposedModule, cl: ClassLoader) {
        val c = cl.loadClass("com.android.server.display.VirtualDisplayAdapter")
        hookMethods(module, c, arrayOf("createVirtualDisplayLocked")) { chain ->
            if (!switchOn(module)) return@hookMethods chain.proceed()
            val caller = chain.getArg(2) as? Int ?: return@hookMethods chain.proceed()
            if (caller >= 10000 && chain.getArg(1) == null) return@hookMethods chain.proceed()
            val args = chain.args.toTypedArray()
            for (i in 3 until args.size) {
                val flags = args[i] as? Int ?: continue
                args[i] = flags or DisplayManager.VIRTUAL_DISPLAY_FLAG_SECURE
                return@hookMethods chain.proceed(args)
            }
            HookLog.w(module, TAG, "event=dfs_virtual_display result=skip reason=flag_not_found")
            chain.proceed()
        }
    }

    /** U+：`registerScreenCaptureObserver` 不注册（关闭截图检测）。 */
    private fun hookActivityTaskManagerService(module: XposedModule, cl: ClassLoader) {
        val cls = cl.loadClass("com.android.server.wm.ActivityTaskManagerService")
        val iBinder = cl.loadClass("android.os.IBinder")
        val observer = cl.loadClass("android.app.IScreenCaptureObserver")
        val m = cls.getDeclaredMethod("registerScreenCaptureObserver", iBinder, observer)
        hookE(module, m).intercept { chain ->
            if (!switchOn(module)) chain.proceed() else null
        }
    }

    /** V+：`registerScreenRecordingCallback` 返回 false（关闭录屏检测）。 */
    private fun hookWindowManagerService(module: XposedModule, cl: ClassLoader) {
        val cls = cl.loadClass("com.android.server.wm.WindowManagerService")
        val cb = cl.loadClass("android.window.IScreenRecordingCallback")
        val m = cls.getDeclaredMethod("registerScreenRecordingCallback", cb)
        hookE(module, m).intercept { chain ->
            if (!switchOn(module)) chain.proceed() else false
        }
    }

    /** S~T：黑屏内容截屏权限检查换成 READ_FRAME_BUFFER。 */
    private fun hookActivityManagerService(module: XposedModule, cl: ClassLoader) {
        val cls = cl.loadClass("com.android.server.am.ActivityManagerService")
        val m = cls.getDeclaredMethod(
            "checkPermission",
            String::class.java,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
        )
        hookE(module, m).intercept { chain ->
            if (!switchOn(module)) return@intercept chain.proceed()
            if (chain.getArg(0) == "android.permission.CAPTURE_BLACKOUT_CONTENT") {
                val args = chain.args.toTypedArray()
                args[0] = "android.permission.READ_FRAME_BUFFER"
                return@intercept chain.proceed(args)
            }
            chain.proceed()
        }
    }

    /** `ScreenshotHardwareBuffer.containsSecureLayers()` 恒 false。 */
    private fun hookScreenshotHardwareBuffer(module: XposedModule, cl: ClassLoader) {
        val cls = if (isBaklava1) {
            cl.loadClass("android.window.ScreenCaptureInternal\$ScreenshotHardwareBuffer")
        } else if (isAtLeastU) {
            cl.loadClass("android.window.ScreenCapture\$ScreenshotHardwareBuffer")
        } else {
            cl.loadClass("android.view.SurfaceControl\$ScreenshotHardwareBuffer")
        }
        val m = cls.getDeclaredMethod("containsSecureLayers")
        hookE(module, m).intercept { chain ->
            if (!switchOn(module)) chain.proceed() else false
        }
    }

    // ======================================================================
    // app 进程侧（NevisModule.onPackageReady 调用）
    // ======================================================================

    /**
     * 仅 AOSP 的 SystemUI 分支：在 S~T 上 hook SystemUI 进程内的 ScreenCapture，使其在截图
     * 合成时强制允许捕获安全图层。未在 LSPosed 作用域内勾选的进程会因类找不到被 [safe] 静默跳过。
     * 其它定制 ROM 的 app 侧分支（MIUI / OPlus / Flyme）已删除。
     */
    fun installPackage(module: XposedModule, pkg: String, cl: ClassLoader) {
        when (pkg) {
            SYSTEMUI -> {
                if (!isAtLeastU) safe(module, "AppScreenCapture") { hookScreenCapture(module, cl) }
            }
            else -> Unit
        }
    }
}

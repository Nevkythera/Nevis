package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.view.Display
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method

/**
 * SystemUI 重启卡死兜底。
 *
 * 反编译实证（NavigationBarController.smali:365）：
 *   createNavigationBar() 在创建导航栏之后调用 `IWindowManager.onOverlayChanged()`，
 *   且只 `catch RemoteException`，不捕获 SecurityException。
 * 本 ROM 在「重启 SystemUI（不重启整机）」路径下，WMS 的 onOverlayChanged()
 * 会以 SystemUI uid(10279) 调 SettingsProvider 校验包 "android"，抛
 * `SecurityException: Package android does not belong to 10279`，直接打断
 * KeyguardService.onCreate → StatusBar.createAndAddWindows，形成启动崩溃循环
 * （日志中同一异常出现 78 次）。
 *
 * 由于 `NavigationBarFragment.create()` 已在 onOverlayChanged() 之前完成，
 * 这里只吞掉这一条 SecurityException，不影响导航栏创建与后续启动流程。
 */
object SystemUiRestartGuard {
    private const val TAG = "Nevis.RestartGuard"
    @Volatile private var installed = false

    fun install(module: YukiModule, cl: ClassLoader) {
        if (installed) return
        installed = true
        val cls = runCatching {
            cl.loadClass("com.android.systemui.statusbar.NavigationBarController")
        }.getOrNull() ?: return
        val resultCls = runCatching {
            Class.forName("com.android.internal.statusbar.RegisterStatusBarResult", false, cl)
        }.getOrNull() ?: return
        val m: Method = runCatching {
            cls.getDeclaredMethod("createNavigationBar", Display::class.java, resultCls)
        }.getOrNull() ?: runCatching {
            cls.declaredMethods.first { it.name == "createNavigationBar" && it.parameterCount == 2 }
        }.getOrNull() ?: return
        runCatching {
            m.isAccessible = true
            module.hook(m)
                .setId("nevis_systemui_restart_guard")
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    try {
                        chain.proceed()
                    } catch (t: Throwable) {
                        if (isOverlayIdentityError(t)) {
                            HookLog.w(module, TAG, "event=overlay_changed_guard result=swallowed err=$t")
                            null
                        } else {
                            throw t
                        }
                    }
                }
            HookLog.i(module, TAG, "event=restart_guard result=installed method=$m")
        }.onFailure {
            HookLog.w(module, TAG, "event=restart_guard result=fail err=$it")
        }
    }

    private fun isOverlayIdentityError(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            val msg = cur.message.orEmpty()
            if (cur is SecurityException && msg.contains("does not belong to")) return true
            if (msg.contains("Package android does not belong to")) return true
            cur = cur.cause
        }
        return false
    }
}

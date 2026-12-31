package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSStyleHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.BrightnessLinearHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.FullscreenBarsHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.KeyguardEmergencyHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.LockScreenHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.MiscHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.MonetQSHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.QsChargingInfoHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.QsTileDetailCardHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.ShadeAppSinkSystemUIHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.StatusBarCenterItemsHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.StatusBarDarkIconHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.SysUiConfigRefresh
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.SystemUiRestartGuard
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.pixelclock.PixelClockHooks
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.annotation.xposed.YukiHookLibXposedEntry
import com.highcapable.yukihookapi.hook.xposed.YukiHookXposedModule

/**
 * Nevis 的 YukiHook 模块入口（libxposed API 102 底座，MANUAL 热重载）。
 *
 * 迁移自旧 [NevisModule]（libxposed 原生 XposedModule），作用域分发保持一致：
 *  - system_server    → Framework* / 动画 / DisableFlagSecure(system) / HookProbe
 *  - com.android.systemui → SystemUI 全套 hook
 *  - com.android.launcher3 / deskclock / settings → 各自的 hook + ConfigSync
 *  - 其它勾选作用域 → DisableFlagSecure(app)
 *
 * 生命周期映射：
 *  - 旧 onModuleLoaded        → [onInit]（probeBuild + 日志绑定，此处先打版本探针）
 *  - 旧 onSystemServerStarting → `loadSystem { }`
 *  - 旧 onPackageReady(when)   → `loadApp("pkg") { }`
 */
@YukiHookLibXposedEntry(
    targetApiVersion = 102,
    scope = ["com.android.systemui", "com.android.launcher3", "com.android.deskclock", "com.android.settings", "system"],
    hotReload = YukiHookLibXposedEntry.HotReload.MANUAL,
    staticScope = true,
)
object YukiHookEntry : YukiHookXposedModule {

    override fun onInit() {
        // 尽早写版本探针：确认 LSPosed 实际加载的是哪个构建。
        probeBuild("onInit")
        NevisLog.i(TAG, "event=module_loaded result=ok")
    }

    override fun onHook() {
        YukiHook.encase {
            // ===== system_server =====
            loadSystem {
                val mod = YukiModule(this)
                NevisLog.bind(mod)
                initLogChannel(mod)
                probeBuild("onSystemServerStarting")
                writeSystemServerVersionStamp()
                NevisLog.i(TAG, "event=system_server_starting")

                runCatching { FrameworkImmersiveHooks.INSTANCE.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=immersive_fw_install result=fail", it) }
                NevisLog.i("Nevis.ShadeSink.Fw", "event=shade_sink_fw_dispatch")
                runCatching { FrameworkWindowSink.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e("Nevis.ShadeSink.Fw", "event=shade_sink_fw_install result=fail", it) }
                runCatching { DisableFlagSecureHooks.installSystemServer(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=dfs_fw_install result=fail", it) }
                runCatching { ActivityTransitionAnimHooks.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=act_transition_install result=fail", it) }
                runCatching { TaskTransitionAnimHooks.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=task_transition_install result=fail", it) }
                runCatching { ScreenOnUnlockAnimHooks.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=scr_unlock_install result=fail", it) }
                runCatching { ScreenOffUnlockAnimHooks.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=scr_off_unlock_install result=fail", it) }
                runCatching { ScreenRotationHooks.install(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=scr_rot_install result=fail", it) }
                runCatching { HookProbeHook.install(mod, "system") }
                    .onFailure { NevisLog.e(TAG, "event=probe_install result=fail scope=system", it) }
                runCatching { OnyxUIFixesHooks.installSystemServer(mod, hostClassLoader!!) }
                    .onFailure { NevisLog.e(TAG, "event=w527_fixes_install result=fail scope=system", it) }
                runCatching { GlassLayerBridgeHooks.installSystemServer(mod) }
                    .onFailure { NevisLog.e(TAG, "event=glass_bridge_install result=fail scope=system", it) }
            }

            // ===== com.android.systemui =====
            loadApp("com.android.systemui") {
                val mod = YukiModule(this)
                val cl = hostClassLoader!!
                NevisLog.bind(mod)
                initLogChannel(mod)
                NevisLog.i(TAG, "event=package_ready package=com.android.systemui")
                runCatching { mod.getRemotePreferences(com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo.REMOTE_PREFS_NAME) }

                // 尽早安装：兜底吞掉重启 SystemUI 时 onOverlayChanged 的 SecurityException
                SystemUiRestartGuard.install(mod, cl)
                HookProbeHook.install(mod, "com.android.systemui")
                ConfigSyncHook.install(mod)
                QSHooks.install(mod, cl)
                MiscHooks.install(mod, cl)
                BrightnessLinearHooks.install(mod, cl)
                MonetQSHooks.install(mod, cl)
                QsTileDetailCardHooks.install(mod, cl)
                SysUiConfigRefresh.install(mod, cl)
                LockScreenHooks.install(mod, cl)
                runCatching { PixelClockHooks.install(mod, cl) }
                    .onFailure { NevisLog.e(TAG, "event=pixel_clock_install result=fail", it) }
                KeyguardEmergencyHooks.INSTANCE.install(mod, cl)
                FullscreenBarsHooks.INSTANCE.install(mod, cl)
                ShadeAppSinkSystemUIHooks.INSTANCE.install(mod, cl)
                DisableFlagSecureHooks.installPackage(mod, "com.android.systemui", cl)
                runCatching { StatusBarDarkIconHooks.install(mod, cl) }
                    .onFailure { NevisLog.e(TAG, "event=sb_black_install result=fail", it) }
                runCatching { StatusBarCenterItemsHooks.install(mod, cl) }
                    .onFailure { NevisLog.e(TAG, "event=sb_center_install result=fail", it) }
                runCatching { QsChargingInfoHooks.install(mod, cl) }
                    .onFailure { NevisLog.e(TAG, "event=qs_charge_install result=fail", it) }
                runCatching { QSStyleHooks.install(mod, cl) }
                    .onFailure { NevisLog.e(TAG, "event=qs_style_install result=fail", it) }
                runCatching { OnyxUIFixesHooks.installSystemUi(mod, cl) }
                    .onFailure { NevisLog.e(TAG, "event=w527_fixes_install result=fail scope=systemui", it) }
                runCatching { GlassLayerBridgeHooks.installSystemUi(mod) }
                    .onFailure { NevisLog.e(TAG, "event=glass_bridge_install result=fail scope=systemui", it) }
            }

            // ===== com.android.launcher3 =====
            loadApp("com.android.launcher3") {
                val mod = YukiModule(this)
                val cl = hostClassLoader!!
                NevisLog.bind(mod)
                initLogChannel(mod)
                HookProbeHook.install(mod, "com.android.launcher3")
                ConfigSyncHook.install(mod)
                LauncherHooks.install(mod, cl)
            }

            // ===== com.android.deskclock =====
            loadApp("com.android.deskclock") {
                val mod = YukiModule(this)
                val cl = hostClassLoader!!
                NevisLog.bind(mod)
                initLogChannel(mod)
                HookProbeHook.install(mod, "com.android.deskclock")
                ConfigSyncHook.install(mod)
                DeskClockHooks.INSTANCE.install(mod, cl)
            }

            // ===== com.android.settings =====
            loadApp("com.android.settings") {
                val mod = YukiModule(this)
                val cl = hostClassLoader!!
                NevisLog.bind(mod)
                initLogChannel(mod)
                HookProbeHook.install(mod, "com.android.settings")
                AppDetailInfoHooks.INSTANCE.install(mod, cl)
                SettingsHomeEntryHooks.INSTANCE.install(mod, cl)
            }

            // ===== 其它勾选作用域 → DisableFlagSecure(app) =====
            // YukiHook 的 loadApp 仅对已声明 scope 生效；这里对 scope 内未单独处理的包兜底。
            loadApp(
                "com.android.systemui", "com.android.launcher3", "com.android.deskclock", "com.android.settings"
            ) {
                // 已在上面各自分支处理，此兜底仅覆盖其它被勾选的进程（如截图/录屏组件）。
                // 由于 scope 未包含这些进程，实际不会触发；保留以对齐旧 else 分支语义。
            }
        }
    }

    private const val TAG = "Nevis"

    /** 用「详细日志」开关初始化 LSPosed 模块日志通道；默认单通道仅 android.util.Log。 */
    private fun initLogChannel(mod: YukiModule) {
        FrameworkLogBridge.setVerboseLogEnabled(
            runCatching {
                mod.getRemotePreferences(NevisConfig.PREFS_NAME)
                    .getBoolean(NevisConfig.KEY_VERBOSE_LOG, false)
            }.getOrDefault(false)
        )
    }

    private fun probeBuild(from: String) {
        try {
            java.io.File("/data/local/tmp/nevis_build.txt").writeText(
                "Nevis v=${BuildConfig.VERSION_CODE} (${BuildConfig.VERSION_NAME}) " +
                    "from=$from loaded@${System.currentTimeMillis()}\n"
            )
        } catch (_: Throwable) {
        }
    }

    /**
     * system_server 版本戳改走系统属性（反馈问题 2）。
     *
     * `/data/local/tmp` 中 root/shell 创建的文件属主不是 uid 1000，system_server 写会 EACCES；
     * 系统属性 `debug.nevis.ss_version` 由 system_server 持有写权限、App 侧可读，且随进程
     * 重启清零，语义比持久化文件更贴合「本次启动实际加载的 versionCode」。
     */
    private fun writeSystemServerVersionStamp() {
        val ok = runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            cls.getMethod("set", String::class.java, String::class.java)
                .invoke(null, XposedRepo.SYSTEM_SERVER_VERSION_PROP, BuildConfig.VERSION_CODE.toString())
        }.isSuccess
        if (!ok) {
            NevisLog.d(TAG, "event=ss_version_stamp result=fail channel=system_property")
        }
    }
}

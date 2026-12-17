package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.AppDetailInfoHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.DeskClockHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.DisableFlagSecureHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkImmersiveHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FrameworkShadeSinkHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.LauncherHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ActivityTransitionAnimHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.TaskTransitionAnimHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ScreenOnUnlockAnimHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ScreenOffUnlockAnimHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.SettingsHomeEntryHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.BrightnessLinearHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.FullscreenBarsHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.KeyguardEmergencyHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.LockScreenHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.MiscHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.MonetQSHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.pixelclock.PixelClockHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.QsTileDetailCardHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.ShadeAppSinkSystemUIHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.StatusBarCenterItemsHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.QsChargingInfoHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.StatusBarDarkIconHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.SysUiConfigRefresh
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Nevis 的 libxposed（API 102）模块入口。
 *
 * 本文件在 0.2.0 基底上集成了 0.2.47 反编译恢复的 8 个 hook：
 *   - com.android.systemui  → 原 8 个 + KeyguardEmergencyHooks / FullscreenBarsHooks / ShadeAppSinkSystemUIHooks
 *   - com.android.deskclock → ConfigSyncHook + DeskClockHooks（0.2.47 新增作用域）
 *   - com.android.settings  → AppDetailInfoHooks + SettingsHomeEntryHooks（0.2.47 新增作用域）
 *   - system_server         → FrameworkImmersiveHooks + FrameworkWindowSink（runCatching 包裹兜底；
 *                             207 起不再安装 FrameworkShadeSinkHooks，该类仅保留作还原对照）
 *
 * 生命周期回调分工：
 *  - [onModuleLoaded]         —— 本模块代码被注入时（拿不到 Application）。
 *  - [onSystemServerStarting] —— system_server 启动早期，用于系统服务类 hook。
 *  - [onPackageReady]         —— 作用域内每个包的 Application 就绪后落地各包 hook。
 */
class NevisModule : XposedModule() {

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        // 尽早绑定双通道日志：logcat 在开机阶段几秒内就会被 chatty 覆盖，
        // 只有同时落到 LSPosed 文件日志才能留住开机期的 install 记录。
        NevisLog.bind(this)
        probeBuild("onModuleLoaded")
        NevisLog.i(TAG, "event=module_loaded result=ok")
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        probeBuild("onSystemServerStarting")
        // ★ v317：system_server 专属版本戳。首页 hook 检测(old 判定靠 runningTargets 上报版本，
        //   但这台 ROM 上 system_server 常缺席 → 读到 null → 恒判响应 → "装新版没重启"漏报)。
        //   本回调只在 system_server 进程执行，写纯数字版本号到专属文件，App 打开时直接读它
        //   与当前 APK 版本比较：落后即判"需重启"。写文件通道已被 probeBuild 长期验证可用。
        writeSystemServerVersionStamp()
        NevisLog.i(TAG, "event=system_server_starting")
        // system_server 作用域的两个 hook 用 runCatching 包裹：反编译恢复时其 install
        // 主体未完整反编译，运行期若抛异常由框架 protective 模式隔离，不影响其他 hook。
        runCatching { FrameworkImmersiveHooks.INSTANCE.install(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=immersive_fw_install result=fail", it) }
        NevisLog.i("Nevis.ShadeSink.Fw", "event=shade_sink_fw_dispatch")
        // ★ 207：合并两条各自被实机验证过的通路 ——
        //   渲染用 FrameworkWindowSink（v200~204 实机确认「缩放确实发生了」：ROM 自己的
        //   窗口 surface + 进度到达即主动推帧），进度用 ACTION_PROGRESS 广播
        //   （v206 日志 send → receive 一一对应、p 值连续变化，通道完全打通）。
        //   原 0.2.47 的「ActivityRecord leash + 自建 Transaction」路径在这台 ROM 上
        //   197~206 十个版本从未下发过一帧（零 applied；206 连 skip / yield 都没有，
        //   是 applySink 中途静默 return），继续打补丁没有意义。
        //   本版同时修掉 v204 的四个症状：只缩应用主窗口（排除桌面/SystemUI/壁纸/输入法，
        //   「所有界面下沉 + 不居中」的根因就是系统窗口被一起缩放）、中心补偿按 v204
        //   原样叠加窗口基准位置 bx/by（收起还原到 bx/by 而非 0,0）、完全不改
        //   WallpaperManager.setWallpaperZoomOut 参数、不判 AppTransition.isRunning()。
        runCatching { FrameworkWindowSink.install(this, param.classLoader) }
            .onFailure { NevisLog.e("Nevis.ShadeSink.Fw", "event=shade_sink_fw_install result=fail", it) }
        // ★ 237：禁用 FLAG_SECURE（照搬 LSPosed/DisableFlagSecure）。hook 无条件注册，
        //   但每个 intercept 都实时读开关，默认关闭时一律原样放行、零功能影响。
        runCatching { DisableFlagSecureHooks.installSystemServer(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=dfs_fw_install result=fail", it) }
        // ★ 241：原「自定义状态栏高度 / 自定义控件大小」两个功能已删除，framework 侧
        //   不再安装 StatusBarResourceHooks（资源名白名单覆写），system_server 作用域
        //   不再有任何状态栏尺寸 hook。
        // ★ 246：自定义跨 Activity 动画。hook AppTransition#loadAnimation 是本机
        //   （Android 11 / 无 Shell Transitions）唯一能让**所有应用**转场生效的落点，
        //   故必须装在 system_server，而非 SystemUI 进程；开关默认关闭、实时门控。
        runCatching { ActivityTransitionAnimHooks.install(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=act_transition_install result=fail", it) }
        // ★ 跨 Task 过渡动画（tt_ 前缀，独立一套；骨架）：同挂 AppTransition#loadAnimation，
        //   transit 白名单 8/9/10/11/16（TASK_OPEN/CLOSE/TO_FRONT/TO_BACK/OPEN_BEHIND），
        //   与跨 Activity(6/7)、亮屏/息屏 keyguard(20~23)、旋转 均不重叠；priority 0x33。
        //   默认关闭、实时门控，关闭时原样放行，零侵入。
        runCatching { TaskTransitionAnimHooks.install(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=task_transition_install result=fail", it) }
        // ★ 亮屏解锁进入应用界面动画（su_ 前缀，独立一套）：hook AppTransition#loadAnimation
        //   的 keyguard 系列 transit 20/21（KEYGUARD_GOING_AWAY），只接管 enter 那支。
        //   与跨 Activity hook 同方法但 id/priority/transit 白名单互不重叠（本套 20/21 vs 6/7），
        //   当前为骨架（默认放行原生），后续接入自定义动画数值。
        runCatching { ScreenOnUnlockAnimHooks.install(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=scr_unlock_install result=fail", it) }
        // ★ 息屏解锁进入应用界面动画（so_，独立一套）：hook framework 专门方法
        //   AppTransition#loadKeyguardExitAnimation(int transit) —— 只在 keyguard going away 时被调用，
        //   天然不碰上层 loadAnimation 的所有其它动画。gate 仅 transit 20（进入应用）、
        //   显式放行 21（桌面/壁纸 Launcher3），与亮屏解锁「排除桌面」口径一致但 hook 点更精确。
        //   id/priority(0x2D) 与亮屏(0x2E)、跨Activity(0x32) 均不重叠。
        runCatching { ScreenOffUnlockAnimHooks.install(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=scr_off_unlock_install result=fail", it) }
        // ★ 自定义旋转动画（ra_，独立一套）：只负责**屏幕方向变化**时的整屏旋转。
        //   ScreenRotationHooks hook AnimationUtils#loadAnimation，仅白名单命中 screen_rotate_* 才替换。
        //
        //   RotationTransitHooks 不注册：屏幕旋转走 ScreenRotationAnimation，与
        //   ActivityTransitionAnimHooks 负责的 transits 6/7（跨 Activity 窗口转场）作用域不同，
        //   两套机制互不干扰：
        //     · transits 6/7（跨 Activity 打开/关闭窗口转场）→ ActivityTransitionAnimHooks(at_)
        //     · 屏幕方向变化的整屏旋转                       → ScreenRotationHooks(ra_)
        //   RotationTransitHooks.kt 保留源码供后续指示参考，但不再安装、不产生任何效果。
        runCatching { ScreenRotationHooks.install(this, param.classLoader) }
            .onFailure { NevisLog.e(TAG, "event=scr_rot_install result=fail", it) }
        // ★ 存活探针：system_server 进程收到 App 的 PING 后回 PONG（首页状态卡检测用）。
        runCatching { HookProbeHook.install(this, "system") }
            .onFailure { NevisLog.e(TAG, "event=probe_install result=fail scope=system", it) }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        val pkg = param.packageName
        NevisLog.i(TAG, "event=package_ready package=$pkg")
        // 远程偏好实例取一次即可（框架缓存，getXxx 每次都读最新值 → 实时生效）。
        runCatching { getRemotePreferences(XposedRepo.REMOTE_PREFS_NAME) }

        when (pkg) {
            "com.android.systemui" -> {
                // 存活探针（App 打开时 PING → 本进程回 PONG）。
                HookProbeHook.install(this, "com.android.systemui")
                // 配置同步广播接收端（App → 本进程代写远程偏好，见 ConfigSyncHook）。
                ConfigSyncHook.install(this)
                // 挂接 SystemUI 作用域的修复 hook（QS 上滑退出重播修复等）。
                QSHooks.install(this, param.classLoader)
                // 杂项强制启用：无视安卓版本号强开 A14 样式返回指示器 / 电源菜单。
                MiscHooks.install(this, param.classLoader)
                // 亮度条线性调节：把 QS 亮度条的 gamma 非线性映射改成线性映射。
                BrightnessLinearHooks.install(this, param.classLoader)
                // 莫奈取色优化（QS）：用模块取色引擎重绘磁贴/文字，并加全屏遮罩层。
                MonetQSHooks.install(this, param.classLoader)
                // 安卓17样式 QS 磁贴展开卡片：接管 QSDetail，改用独立浮层卡片 + 连贯物理位移动画。
                QsTileDetailCardHooks.install(this, param.classLoader)
                // ★ 217 取舍：原「重启后 Configuration 缓存不刷新」修复已**停用**。
                //   旧实现 hook Resources#getConfiguration() 并返回 Configuration 副本，
                //   破坏资源 qualifier 查找 → QS 分页间距被解析成 0dp + 滑动卡顿；
                //   且原问题（重启后资源不主动刷新）它并未解决。保留调用仅为在日志里
                //   留下 event=config_refresh result=disabled 的版本证据，
                //   install() 内部已是 no-op，不再注册任何钩子。
                SysUiConfigRefresh.install(this, param.classLoader)
                // 锁屏界面定制：双击时钟息屏、解锁界面背景不透明度、模糊壁纸（系统跨窗口模糊）。
                LockScreenHooks.install(this, param.classLoader)
                // Pixel 风格锁屏时钟：仅当 ROM 时钟样式为「默认」时，用动态代理 ClockPlugin
                // 注入自绘 LARGE/SMALL 两版时钟（可变字体 + 按屏宽自适应，适配高 dpi 手表）。
                runCatching { PixelClockHooks.install(this, param.classLoader) }
                    .onFailure { NevisLog.e(TAG, "event=pixel_clock_install result=fail", it) }
                // ★ 0.2.47 新增：锁屏紧急按钮/运营商区隐藏与定制。
                KeyguardEmergencyHooks.INSTANCE.install(this, param.classLoader)
                // ★ 0.2.47 新增：全屏应用下状态栏/导航栏沉浸处理。
                FullscreenBarsHooks.INSTANCE.install(this, param.classLoader)
                // ★ 0.2.47 新增：下拉通知阴影应用下沉（app sink）。
                ShadeAppSinkSystemUIHooks.INSTANCE.install(this, param.classLoader)
                // ★ 237：禁用 FLAG_SECURE 的 app 侧 hook（SystemUI 内 ScreenCapture）。
                DisableFlagSecureHooks.installPackage(this, pkg, param.classLoader)
                // ★ 242 状态栏功能（SystemUI 侧）：
                //   ① 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色。242 重写双色链路：
                //      不再依赖「DualToneHandler getter 不被内联」与「getter 收到的 intensity
                //      没被 isInArea 归零」这两个错误假设，改为直接钳
                //      BatteryMeterView.updateColors(III) 的三个颜色参数 +
                //      onDarkChanged 兜底反射调用；getter hook 只作为信号 / 运营商的补充。
                //   ② 状态栏控件居中（新增，默认关）：hook PhoneStatusBarView 的
                //      onFinishInflate / onLayout，只改 LinearLayout / TextView 的垂直
                //      gravity 位为 CENTER_VERTICAL，左右位与尺寸保持 ROM 默认，可逆。
                //   原「自定义高度 / 自定义控件大小」已删除，不再覆写任何 Resources dimen。
                //   两者都不碰 BurnInProtectionController / swiftStatusBarItems /
                //   getBurnInOffset，也不写 mBasePadding*。
                runCatching { StatusBarDarkIconHooks.install(this, param.classLoader) }
                    .onFailure { NevisLog.e(TAG, "event=sb_black_install result=fail", it) }
                runCatching { StatusBarCenterItemsHooks.install(this, param.classLoader) }
                    .onFailure { NevisLog.e(TAG, "event=sb_center_install result=fail", it) }
                // 下拉通知中心时在面板顶部显示充电电压/电流/功率（ROM 锁屏写法，默认关）。
                runCatching { QsChargingInfoHooks.install(this, param.classLoader) }
                    .onFailure { NevisLog.e(TAG, "event=qs_charge_install result=fail", it) }
            }
            "com.android.launcher3" -> {
                HookProbeHook.install(this, "com.android.launcher3")
                // 配置同步接收端也必须装进桌面进程（桌面进程需读取划卡白名单）。
                ConfigSyncHook.install(this)
                // 「OnyxUI Home」桌面：应用启动模糊半径等桌面定制。
                LauncherHooks.install(this, param.classLoader)
            }
            "com.android.deskclock" -> {                                        // ★ 0.2.47 新增作用域
                HookProbeHook.install(this, "com.android.deskclock")
                ConfigSyncHook.install(this)
                DeskClockHooks.INSTANCE.install(this, param.classLoader)
            }
            "com.android.settings" -> {                                         // ★ 0.2.47 新增作用域
                HookProbeHook.install(this, "com.android.settings")
                AppDetailInfoHooks.INSTANCE.install(this, param.classLoader)
                SettingsHomeEntryHooks.INSTANCE.install(this, param.classLoader)
            }
            else -> {
                // ★ 237：其余被勾选作用域的进程（MIUI / OPlus 截图、录屏组件等）落地
                //   禁用 FLAG_SECURE 的 app 侧 hook；未列出的包在内部直接跳过。
                DisableFlagSecureHooks.installPackage(this, pkg, param.classLoader)
            }
        }
    }

    private companion object {
        const val TAG = "Nevis"
        /** App 侧 [XposedRepo.probeAliveScopes] 读取的 system_server 版本戳文件（两处必须一致）。 */
        const val SYSTEM_SERVER_VERSION_FILE = "/data/local/tmp/nevis_ss_version.txt"
    }

    /**
     * 与日志过滤无关的硬探针：模块加载即把版本写进 /data/local/tmp/nevis_build.txt。
     * 用途：确认 LSPosed 实际加载的是哪个构建。adb shell cat 该文件即可，无需关心 logcat TAG。
     */
    private fun probeBuild(from: String) {
        try {
            val f = java.io.File("/data/local/tmp/nevis_build.txt")
            f.writeText(
                "Nevis v=${BuildConfig.VERSION_CODE} (${BuildConfig.VERSION_NAME}) " +
                    "from=$from loaded@${System.currentTimeMillis()}\n"
            )
        } catch (_: Throwable) {
            // 写文件失败不影响功能，仅诊断用。
        }
    }

    /**
     * v317：system_server 专属版本戳，纯文本内容就是本进程加载的模块 versionCode。
     *
     * 只在 [onSystemServerStarting]（仅 system_server 进程执行）调用，故该文件唯一反映
     * system_server 里加载的 hook 版本，不会被其他进程的 probeBuild 覆盖。App 侧
     * [XposedRepo.probeAliveScopes] 读它并与当前 APK versionCode 比较：落后 → 需重启设备。
     * 路径对 App 进程可读（/data/local/tmp 公共目录），且不依赖任何广播/框架上报。
     */
    private fun writeSystemServerVersionStamp() {
        try {
            java.io.File(SYSTEM_SERVER_VERSION_FILE).writeText(BuildConfig.VERSION_CODE.toString())
        } catch (t: Throwable) {
            NevisLog.w(TAG, "event=ss_version_stamp result=fail err=$t")
        }
    }
}

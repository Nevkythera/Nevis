package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.Context
import android.view.View
import java.util.ArrayList
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/**
 * 「OnyxUI Home」(com.android.launcher3) 桌面定制 —— 应用启动模糊强度 + 返回桌面/最近任务/应用抽屉 共用壁纸模糊半径。
 *
 * 反编译实证（OnyxUI Home / DepthController.setDepth）：
 *   模糊半径 v1 = depth × mMaxBlurRadius，作用对象是 DragLayer 表面（含壁纸/图标层）。
 *   - mSurfaceIsApp=true  → 应用 leash（应用启动/退出模糊）：ROM 一直生效。
 *   - mSurfaceIsApp=false → 桌面 DragLayer：直接 v1 = depth × mMaxBlurRadius（无 NORMAL 归零分支），
 *     模糊完全由 depth 驱动（ROM 自带平滑过渡）。
 *
 * 返回桌面 / 最近任务 / 应用抽屉 三者共用**同一个**壁纸模糊半径（单滑块、单 hook）：
 * 在 setDepth 期间临时改写 mMaxBlurRadius 上限，让 ROM 用我们的半径去算 v1，
 * proceed 之后立即还原。模糊本身由 ROM 的 depth 平滑驱动，只要上限不再中途翻转，
 * 视觉上就是平滑过渡、无硬切。滑块 0 = 跟随系统（用 ROM 默认上限），否则 = 值-1 px（depth=1 时峰值）。
 *
 * ★ 仅作用于**桌面 DragLayer 表面**（mSurfaceIsApp=false）：返回桌面 / 最近任务 / 应用抽屉
 *   都在这张表面上，故一个值即可覆盖三者。应用 leash 表面（mSurfaceIsApp=true，应用启动模糊）
 *   一律不碰 —— 它交给 getDepth hook 的「应用启动模糊强度」独立控制，避免改本滑块误伤应用启动模糊。
 */
object LauncherHooks {

    private const val TAG = "Nevis"

    private const val CLS_LAUNCHER_STATE = "com.android.launcher3.LauncherState"
    private const val PREFS = NevisConfig.PREFS_NAME

    /** 强度系数缓存（短 TTL，避免每个 getDepth 调用都读偏好）。 */
    @Volatile private var factorCache = -1f
    @Volatile private var factorCacheMs = 0L
    /** 上次读偏好时 HookConfigCache 的版本：版本一变（广播更新）立即让 TTL 缓存失效。 */
    @Volatile private var factorCacheRev = -1
    private const val FACTOR_TTL_MS = 500L

    // ==================================================================
    // 配置读取：进程内缓存优先、远程偏好兜底
    //
    // App 提交的 committed 配置经 SYNC_CONFIG 广播写进 HookConfigCache；这条通道
    // 不依赖 daemon binder 推送、也不受远程偏好只读实现限制，是最可靠的一份。
    // 只有在缓存里没有该键时（例如广播尚未到达的极短窗口）才回落远程偏好。
    // ==================================================================
    private fun readBoolCached(module: XposedModule, key: String, def: Boolean): Boolean =
        if (HookConfigCache.contains(key)) HookConfigCache.getBoolean(key, def)
        else runCatching { module.getRemotePreferences(PREFS).getBoolean(key, def) }.getOrDefault(def)

    private fun readIntCached(module: XposedModule, key: String, def: Int): Int =
        if (HookConfigCache.contains(key)) HookConfigCache.getInt(key, def)
        else runCatching { module.getRemotePreferences(PREFS).getInt(key, def) }.getOrDefault(def)

    private fun readStringCached(module: XposedModule, key: String, def: String): String =
        if (HookConfigCache.contains(key)) HookConfigCache.getString(key, def)
        else runCatching {
            module.getRemotePreferences(PREFS).getString(key, def) ?: def
        }.getOrDefault(def)

    /**
     * 配置 schema 版本（App 升级迁移后写入 nevis_prefs）。默认 0 = 旧版
     * （「跟随系统」哨兵为 0）；= [NevisConfig.SCHEMA_VERSION_CURRENT] 表示已统一为 -1。
     * 用于 Hook 侧在升级过渡期按旧/新两套语义解释同一个 raw 值，防止数值错位。
     */
    private fun readSchema(module: XposedModule): Int =
        readIntCached(module, NevisConfig.PREFS_SCHEMA_VERSION, 0)

    fun install(module: XposedModule, cl: ClassLoader) {
        val stateCls = runCatching { cl.loadClass(CLS_LAUNCHER_STATE) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=launcher_install result=skip reason=class_not_found cls=$CLS_LAUNCHER_STATE")
            return
        }
        // 基类 getDepth（非覆写的态直接返回 0，缩放后仍为 0，无副作用）。
        hookGetDepth(module, stateCls)
        // 命名内部态（如 BACKGROUND_APP 等）一并 hook，确保应用启动那种非零 depth 也被缩放。
        stateCls.declaredClasses?.forEach { nested ->
            if (stateCls.isAssignableFrom(nested)) hookGetDepth(module, nested)
        }
        // 匿名内部态（LauncherState$1 .. $N）兜底：部分 ROM 把关键态写成匿名类。
        for (i in 1..12) {
            val anon = runCatching { cl.loadClass("$CLS_LAUNCHER_STATE\$$i") }.getOrNull() ?: continue
            if (stateCls.isAssignableFrom(anon)) hookGetDepth(module, anon)
        }
        HookLog.i(module, TAG, "event=launcher_install result=ok id=launcher_app_launch_blur")
        // 返回桌面 / 最近任务 / 应用抽屉 共用壁纸模糊半径（单滑块、单 hook）。
        installHomeBlur(module, cl)
        // 划卡结束进程：上滑移除任务快照后，按白名单同时结束应用进程。
        // ★ 「划走后才杀」改为事件驱动：dismiss 阶段只把包名挂到 TaskView 并监听其脱离窗口，
        //   仅当卡片真正飞出、收尾动画结束、被 RecentsView 移除时才强杀，彻底规避「拖拽中误杀」。
        installSwipeKillProcess(module, cl)
        // 253「动画」组：图标打开/退出转场的曲线与速度。全部滑块跟随系统时内部直接返回，
        // 不装任何 hook，行为与未装模块一致。
        runCatching { LauncherIconAnimHooks.install(module, cl) }
            .onFailure { HookLog.e(module, TAG, "event=icon_anim_install result=fail err=$it") }
        // 手势上滑回桌面的退出动画调节（4 个 hook，独立于图标转场；全跟随系统时零 hook）。
        runCatching { LauncherExitAnimHooks.install(module, cl) }
            .onFailure { HookLog.e(module, TAG, "event=exit_anim_install result=fail err=$it") }
        // 图标增强三开关（铺满非自适应图标 / 图标主色作背景 / 退出图标贴合背景）。
        runCatching { LauncherIconEnhanceHooks.install(module, cl) }
            .onFailure { HookLog.e(module, TAG, "event=icon_enhance_install result=fail err=$it") }
        HookLog.i(module, TAG,
            "event=launcher_install_summary swipe_kill=ok icon_anim=ok exit_anim=ok icon_enhance=ok mode=detach_driven")
    }

    private fun hookGetDepth(module: XposedModule, cls: Class<*>) {
        val m = runCatching { cls.getDeclaredMethod("getDepth", Context::class.java) }.getOrNull()
            ?: runCatching { cls.getDeclaredMethod("getDepth") }.getOrNull()
            ?: return
        m.isAccessible = true
        module.hook(m)
            .setId("launcher_app_launch_blur_${cls.name}")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val factor = readFactor(module)
                // 跟随系统（滑块最左）：原值透传，零开销。
                if (factor == 1f) return@intercept chain.proceed()
                val original = (chain.proceed() as? Float) ?: return@intercept chain.proceed()
                // 第 2 格起 0~150px：线性缩放 depth（0=关闭，模糊消失；150≈系统满档）。
                return@intercept (original * factor) as Any
            }
    }

    /** 强度系数：-1=跟随系统（1f 透传）；0~150px → v/150。带短 TTL 缓存，降低读取频率。 */
    private fun readFactor(module: XposedModule): Float {
        val now = System.currentTimeMillis()
        val rev = HookConfigCache.revision
        // 缓存版本变化（广播刚写入新配置）时强制重算，避免 TTL 让新值最多延迟 500ms。
        if (factorCache >= 0f && factorCacheRev == rev && now - factorCacheMs < FACTOR_TTL_MS) {
            return factorCache
        }
        val schema = readSchema(module)
        val raw = readIntCached(module, NevisConfig.KEY_LAUNCHER_APP_BLUR, -1)
        val f = if (schema >= NevisConfig.SCHEMA_VERSION_CURRENT) {
            val v = raw.coerceIn(-1, 150)
            if (v < 0) 1f else v / 150f
        } else {
            // 旧语义：0=跟随系统，1~151=0~150px。
            val v = raw.coerceIn(0, 151)
            if (v <= 0) 1f else (v - 1) / 150f
        }
        factorCache = f
        factorCacheMs = now
        factorCacheRev = rev
        return f
    }

    // ==================================================================
    // 返回桌面 / 最近任务 / 应用抽屉 共用壁纸模糊半径（单滑块、单 hook）
    //
    // 做法：hook DepthController.setDepth，proceed 前临时改写 mMaxBlurRadius 上限、
    // proceed 后还原。模糊本身由 ROM 的 depth 平滑驱动，无自施加固定事务。
    //   - 对所有 surface 统一生效（返回桌面 / 最近任务 / 应用抽屉 的壁纸模糊共用同一上限）。
    //   - 滑块值 0=跟随系统（用 ROM 默认上限），否则 = 值-1 px 为 depth=1 时的峰值模糊。
    // ==================================================================
    private const val CLS_DEPTH_CONTROLLER = "com.android.launcher3.statehandlers.DepthController"
    private const val CLS_LAUNCHER = "com.android.launcher3.Launcher"

    /** 模糊半径上限字段（private int mMaxBlurRadius）：proceed 前临时改写、proceed 后还原。 */
    @Volatile private var fMaxBlur: Field? = null
    /** 表面类型字段（private boolean mSurfaceIsApp）：false=桌面 DragLayer，true=应用 leash。 */
    @Volatile private var fSurfaceIsApp: Field? = null
    /** ROM 默认模糊上限（首次读到 >0 时缓存），半径=0（跟随系统）时使用。 */
    @Volatile private var romMaxBlur = 0

    /** 模糊半径（新语义 -1=跟随系统、0~150px；旧语义 0=跟随系统、1~151=px+1）：带短 TTL 缓存。 */
    @Volatile private var blurRadiusCache = -2
    @Volatile private var blurRadiusMs = 0L
    @Volatile private var blurRadiusCacheRev = -1
    private fun readBlurRadius(module: XposedModule): Int {
        val now = System.currentTimeMillis()
        val rev = HookConfigCache.revision
        // -2 为「尚未缓存」哨兵（跟随系统合法值为 -1，不能用 -1 当哨兵）。
        if (blurRadiusCache != -2 && blurRadiusCacheRev == rev && now - blurRadiusMs < FACTOR_TTL_MS) {
            return blurRadiusCache
        }
        val schema = readSchema(module)
        val raw = readIntCached(module, NevisConfig.KEY_LAUNCHER_BLUR_RADIUS, -1)
        // 归一为「-1=跟随系统，0~150px」，installHomeBlur 无需关心 schema 版本。
        val v = if (schema >= NevisConfig.SCHEMA_VERSION_CURRENT) {
            raw.coerceIn(-1, 150)
        } else {
            if (raw <= 0) -1 else (raw - 1).coerceIn(0, 150)
        }
        blurRadiusCache = v
        blurRadiusMs = now
        blurRadiusCacheRev = rev
        return v
    }

    private fun installHomeBlur(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_DEPTH_CONTROLLER) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=launcher_install result=skip reason=depth_controller_not_found cls=$CLS_DEPTH_CONTROLLER")
            return
        }
        val m = runCatching { cls.getDeclaredMethod("setDepth", Float::class.javaPrimitiveType) }.getOrNull()
            ?: run {
                HookLog.w(module, TAG,
                    "event=launcher_install result=skip reason=setDepth_not_found")
                return
            }
        fMaxBlur = runCatching { cls.getDeclaredField("mMaxBlurRadius") }.getOrNull()?.also { it.isAccessible = true }
        fSurfaceIsApp = runCatching { cls.getDeclaredField("mSurfaceIsApp") }.getOrNull()?.also { it.isAccessible = true }
        if (fMaxBlur == null) {
            HookLog.w(module, TAG,
                "event=launcher_install result=skip reason=required_field_not_found")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("launcher_blur_radius")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val self = chain.thisObject
                // 应用 leash 表面（mSurfaceIsApp=true）= 应用启动/退出模糊：完全不碰，
                // 交给 getDepth hook 的「应用启动模糊强度」独立控制，避免本滑块误伤它。
                // 字段取不到时按桌面表面处理（兜底），保证单一 hook 仍生效。
                val isApp = runCatching { fSurfaceIsApp?.getBoolean(self) }.getOrNull() ?: false
                if (isApp) return@intercept chain.proceed()

                // 桌面 DragLayer 表面：返回桌面 / 最近任务 / 应用抽屉 共用同一上限。
                val saved = runCatching { fMaxBlur?.getInt(self) ?: 0 }.getOrDefault(0)
                val romMax = if (romMaxBlur > 0) romMaxBlur else saved
                val r = readBlurRadius(module)
                // -1=跟随系统（用 ROM 默认上限）；否则 = 值 px（depth=1 时峰值）。
                val eff = if (r < 0) romMax else r
                if (eff != saved) runCatching { fMaxBlur?.setInt(self, eff) }
                chain.proceed()
                // 还原为 ROM 默认上限，避免污染后续调用。
                val real = runCatching { fMaxBlur?.getInt(self) ?: 0 }.getOrDefault(saved)
                if (saved > 0) romMaxBlur = saved else if (real > 0) romMaxBlur = real
                val restore = if (saved > 0) saved else real
                if (restore > 0 && restore != eff) runCatching { fMaxBlur?.setInt(self, restore) }
            }
        HookLog.i(module, TAG, "event=launcher_install result=ok id=launcher_blur_radius")
    }

    // ==================================================================
    // 划卡结束进程
    //
    // 反编译实证（OnyxUI Home / smali_classes2）：
    //   .method public dismissTask(LTaskView;ZZ)V 是「划走任务快照」的唯一入口：
    //     TaskView 上滑（TaskView.smali:3037）、RecentsView$7（无障碍/清除）、
    //     MultiWindowSystemShortcut 等都调它；FallbackRecentsView 继承且未覆写，
    //     故 hook 基类即可同时覆盖普通 / fallback 两条最近任务路径。
    //   TaskView.mPackageName 来自 Task.key.getPackageName()（bind() 时赋值），包名可靠。
    //   ROM 自带的 private killTask(View) 全 dex **没有任何调用点** —— 这正是
    //     本 ROM「划卡不删后台」的根因（其实现就是 killBackgroundProcesses）。
    //
    // ★ 杀进程能力由 [LauncherSwipeKillService] 提供：它**常驻注入在桌面进程**
    //   （桌面是 android.uid.system，直接持有签名权限），一次性缓存 IActivityManager
    //   Binder 与常驻工作线程，用 killPids / forceStopPackage 按 pid 强杀，
    //   不依赖 su、模块 App 或 system_server 作用域 —— 服务不会「失效」。
    //   媒体应用的前台服务进程 adj 低，killBackgroundProcesses 杀不到，
    //   killPids 按 pid 直接 SIGKILL 才能停掉播放（详见该服务的注释）。
    //
    // 时机：chain.proceed() **之后**提交 —— 让 ROM 先移除快照、播放收尾动画。
    // 门控：应用列表勾选非空即开启（无独立布尔开关）；尊重 ROM 的「锁定应用」保护。
    // ==================================================================
    private const val CLS_RECENTS_VIEW = "com.android.quickstep.views.RecentsView"
    private const val CLS_TASK_VIEW = "com.android.quickstep.views.TaskView"
    private const val CLS_LOCKED_APPS_MANAGER = "com.android.quickstep.util.LockedAppsManager"

    /** 划卡强杀去重：同一包名 1s 内只杀一次，避免 dismissTask 与其内部 dismiss 等多个候选 hook 同一次划卡都触发而重复杀。 */
    @Volatile private var lastSwipeKillMs = 0L
    @Volatile private var lastSwipeKillPkg: String? = null

    /**
     * 「划卡 → 已划走」的真正信号：**卡片从窗口脱离**，而非 dismiss 调用本身。
     *
     * ★ 时机修正（v0.1.121~v0.1.123）：此前在 dismiss 候选方法里「跟着划动」就杀，
     *   或试图从 dismiss 的布尔参数判断「是否真划走」——但本 ROM 的 dismiss 在**拖拽过程中**
     *   就被反复调用，且参数里没有可靠的「移除」标志（`flag_val` 恒为 null），于是拖拽中/回落
     *   也被当成「划走」而误杀。
     *
     *   现改为**完全事件驱动、不依赖任何标志位**：dismiss 阶段只把「包名 + 时刻」挂到被划走的
     *   TaskView 上，并监听该 View 的 `OnAttachStateChangeListener`。只有当卡片**真正飞出、
     *   收尾动画结束、被 RecentsView 从视图层级移除**（`onViewDetachedFromWindow`）时，才强杀。
     *   拖拽中（手指未松开）、卡片回落（未划出）都只是「View 始终附在窗口上」→ 不脱离 → 不杀。
     */
    private val detachKillTs = Collections.synchronizedMap(WeakHashMap<View, Long>())
    private val detachKillPkg = Collections.synchronizedMap(WeakHashMap<View, String>())
    /** 避免同一 TaskView 重复 addOnAttachStateChangeListener（虚拟机按引用复用行，WeakHashMap 去重）。 */
    private val detachListenerAttached = Collections.synchronizedMap(WeakHashMap<View, Boolean>())

    /**
     * 关联项有效期。超过该时长仍未触发 detach，视为陈旧（视图被回收 / 最近任务整体关闭等），
     * 忽略这次 detach，避免误杀其它任务。3s 足够覆盖一次划卡「拖拽 → 划出 → 收尾动画脱落」。
     */
    private const val DETACH_KILL_TTL_MS = 3000L

    private fun installSwipeKillProcess(module: XposedModule, cl: ClassLoader) {
        // ★ 不同 ROM / 版本下 RecentsView 可能位于 launcher3 或 quickstep 包下，逐一尝试。
        val recentsCls = resolveClass(cl, CLS_RECENTS_VIEW, "com.android.launcher3.quickstep.views.RecentsView")
            ?: run {
                HookLog.w(module, TAG,
                    "event=launcher_install result=skip reason=recents_view_not_found cls=$CLS_RECENTS_VIEW")
                return
            }
        // ★ TaskView 同样可能跨包；收集全部候选类：作为 dismissTask 首参类型、
        //   也作为包名提取来源。首参包名不一致会导致签名不匹配 → hook 跳过。
        val tvPrimary = resolveClass(cl, CLS_TASK_VIEW, "com.android.launcher3.quickstep.views.TaskView")
            ?: run {
                HookLog.w(module, TAG,
                    "event=launcher_install result=skip reason=task_view_not_found cls=$CLS_TASK_VIEW")
                return
            }
        val tvSecondary = runCatching { cl.loadClass("com.android.quickstep.views.TaskView") }.getOrNull()
        HookLog.d(module, TAG,
            "event=launcher_swipe_kill_init recents=$recentsCls primary=$tvPrimary secondary=${tvSecondary != null}")
        // ★ dismissTask 的「声明类 / 签名 / 首参包名」都可能随 ROM 变化：
        //   1) 沿继承链查找（getDeclaredMethod 只查本类，声明在父类的方法会被漏掉）；
        //   2) 首参逐一试各 TaskView 候选类（含 View 兜底），避免包名不一致签名不匹配。
        //   这正是「划卡不杀进程」的头号根因——此前只试 (TaskView,boolean,boolean) 一种、
        //   且只在 recentsCls 本类查，签名/声明类对不上时 hook 直接跳过、日志报
        //   dismissTask_not_found，于是永远不触发杀进程。
        // ★ 候选划卡收尾方法：①精确签名的 dismissTask；②扫描 RecentsView（含父类）与
        //   TaskView（含父类）全部 declaredMethods，凡是名字含「ismiss」且（无参或首参是
        //   View 子类）的方法都作为入口。
        //   不同 ROM / 定制桌面的划卡收尾方法名不一（dismissTask / dismissTaskAnimated /
        //   dismissAllTasks / TaskView.dismiss / 厂商自命名），此前只挂 dismissTask 一种 →
        //   实际划卡走别的方法时 hook 永不触发、也看不到 pkg 日志。
        //   现扩大覆盖：逐一 hook 全部候选，命中的方法会在日志里列出。
        val dismissCandidates = findDismissTaskCandidates(recentsCls, tvPrimary, tvSecondary)
        if (dismissCandidates.isEmpty()) {
            HookLog.w(module, TAG,
                "event=launcher_install result=skip reason=dismissTask_not_found recents=$recentsCls")
            return
        }
        dismissCandidates.forEach { d ->
            HookLog.d(module, TAG,
                "event=launcher_swipe_kill_dismiss resolved=${d.declaringClass.name}#${d.name}" +
                    "(${d.parameterTypes.joinToString { it.simpleName }})")
        }
        // ★ 取被划走任务包名：多路回退 + 沿继承链取字段，命中路径记日志便于排查。
        val pkgExtractor = makePkgExtractor(module)
        dismissCandidates.forEach { d ->
            d.isAccessible = true
            module.hook(d)
                .setId("launcher_swipe_kill_process")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    // 首参即被划走的 TaskView；无 View 参数时（如 TaskView.dismiss()）退化到
                    // thisObject；都取不到再退化到第一个参数。
                    val args = chain.args
                    val taskView = args.firstOrNull { it != null && it is View }
                        ?: (chain.thisObject as? View)
                        ?: args.getOrNull(0)
                    val pkg = pkgExtractor(taskView)
                    // 先让 ROM 完整执行「移除任务快照」（含锁定判断与收尾动画），再做进程清理。
                    val result = chain.proceed()
                    if (pkg != null) {
                        // ★ 时机修正（本 ROM 实测）：dismiss 在拖拽过程中就被反复调用，且参数里
                        //   没有可靠的「是否真划走」标志——任何「参数布尔标志位」判断都会误杀。
                        //   故这里**不立即杀、也不靠标志位判断**，只把包名挂到该 TaskView 上，
                        //   等它**真正脱离窗口**（卡片飞出 + 收尾动画结束、被 RecentsView 移除）
                        //   时，由 OnAttachStateChangeListener 触发强杀。拖拽中 / 卡片回落都只是
                        //   「View 始终附在窗口」→ 不脱离 → 不杀，严格的「划走后才杀」。
                        attachKillOnDetach(module, taskView as? View, pkg)
                    } else {
                        HookLog.w(module, TAG,
                            "event=launcher_swipe_kill_process result=fail reason=no_package " +
                                "cls=${taskView?.javaClass?.name}")
                    }
                    result
                }
        }
        // ★ 服务随桌面进程一起初始化并常驻：Binder 代理 + 工作线程只建一次，
        //   之后每次划卡直接复用，不用再拉起任何外部服务。划卡时再用真实上下文惰性补全（见 maybeKillSwipedApp）。
        LauncherSwipeKillService.init(null)
        HookLog.i(module, TAG,
            "event=launcher_install result=ok id=launcher_swipe_kill_process methods=${dismissCandidates.size}")
    }

    /**
     * 把「划走后才杀」挂到具体 TaskView 上：记录包名 + 时刻，并为其登记一个
     * `OnAttachStateChangeListener`。**仅当该 View 真正脱离窗口**（卡片飞出、收尾动画结束、
     * 被 RecentsView 从视图层级移除）时才调用 [killSwipedPkg]。
     *
     * 这是严格意义上的「划走后才杀」：拖拽中（手指未松开）、卡片回落（未划出）都只是 View
     * 始终附在窗口 → 不会触发 detach → 不杀。与 ROM 的 dismiss 调用时机 / 参数标志位完全解耦，
     * 不再依赖任何脆弱的「是否真划走」推断。
     *
     * 同一 TaskView 可能被多个候选 dismiss 方法反复调用（dismissTask 内部又调 dismiss 等），
     * 故只挂一次监听器（[detachListenerAttached] 去重），但每次都刷新包名与时刻，
     * 保证「以最近一次划卡为准」、并让久远的陈旧 detach 被 TTL 过滤。
     */
    private fun attachKillOnDetach(module: XposedModule, view: View?, pkg: String) {
        if (view == null) return
        detachKillTs[view] = System.currentTimeMillis()
        detachKillPkg[view] = pkg
        if (detachListenerAttached[view] == true) return
        detachListenerAttached[view] = true
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                detachListenerAttached.remove(v)
                val ts = detachKillTs.remove(v) ?: 0L
                val p = detachKillPkg.remove(v) ?: return
                val age = System.currentTimeMillis() - ts
                if (age > DETACH_KILL_TTL_MS) {
                    HookLog.d(module, TAG,
                        "event=swipe_kill_detach result=skip reason=stale pkg=$p age=$age")
                    return
                }
                killSwipedPkg(module, v.context, p)
            }
        })
        HookLog.d(module, TAG,
            "event=swipe_kill_attach pkg=$pkg view=${view.javaClass.simpleName}")
    }

    /** detach 触发后的真正强杀：1s 同包去重，再交给常驻服务异步结束进程。 */
    private fun killSwipedPkg(module: XposedModule, ctx: Context?, pkg: String) {
        val now = System.currentTimeMillis()
        val dup = pkg == lastSwipeKillPkg && now - lastSwipeKillMs < 1000L
        lastSwipeKillMs = now
        lastSwipeKillPkg = pkg
        if (dup) {
            HookLog.d(module, TAG,
                "event=swipe_kill_detach result=skip reason=debounce pkg=$pkg")
            return
        }
        HookLog.i(module, TAG, "event=swipe_kill_detach result=kill pkg=$pkg")
        runCatching { maybeKillSwipedApp(module, ctx, pkg) }
            .onFailure { e ->
                HookLog.w(module, TAG,
                    "event=launcher_swipe_kill_process result=fail pkg=$pkg " +
                        "ex=${e.javaClass.simpleName}: ${e.message}")
            }
    }

    /** 按候选类名依次加载，返回第一个存在的类（兼容不同 ROM 的包名差异）。 */
    private fun resolveClass(cl: ClassLoader, vararg names: String): Class<*>? =
        names.firstNotNullOfOrNull { runCatching { cl.loadClass(it) }.getOrNull() }

    /**
     * 收集全部「划卡收尾」候选方法：只要被划卡时可能调用、且能从中取到 TaskView 的方法都纳入。
     *
     * ① 先按「声明类 + 精确签名」枚举 dismissTask 的常见变体
     *    (TaskView,boolean,boolean) / (TaskView,int,boolean) / (TaskView,boolean) /
     *    (TaskView) / (TaskView,int,int,boolean) 等，兼容 ROM 差异；
     * ② 再扫描 RecentsView（含父类）与 TaskView（含父类）的全部 declaredMethods，
     *    凡是名字含「ismiss」且（无参 或 首参是 View/TaskView 子类）的方法都作为入口。
     *    覆盖厂商自命名的划卡收尾方法（如 dismissTaskAnimated / dismissAllTasks /
     *    TaskView.dismiss 等）。
     *
     * ★ 背景：此前只挂 dismissTask 一种精确签名，而定制 ROM 的划卡收尾常走别的
     *   方法名 → hook 永不触发、也看不到 pkg 日志。扩大覆盖后，命中哪个方法会
     *   在 `launcher_swipe_kill_dismiss` 日志里一一列出。
     */
    private fun findDismissTaskCandidates(
        recentsCls: Class<*>,
        tvPrimary: Class<*>,
        tvSecondary: Class<*>?,
    ): List<Method> {
        val z = Boolean::class.javaPrimitiveType!!
        val i = Int::class.javaPrimitiveType!!
        val sigBodies: List<List<Class<*>>> = listOf(
            listOf(z, z),
            listOf(i, z),
            listOf(z),
            emptyList(),
            listOf(i, i, z),
            listOf(z, i, z),
            listOf(i, z, z),
        )
        // ① 精确签名枚举 dismissTask（兼容 ROM 差异）。
        val found = mutableSetOf<Method>()
        val tvCandidates = listOfNotNull(tvPrimary, tvSecondary, android.view.View::class.java)
        for (tv in tvCandidates) {
            for (body in sigBodies) {
                val sig = Array(body.size + 1) { idx -> if (idx == 0) tv else body[idx - 1] }
                findMethodUpwards(recentsCls, "dismissTask", *sig)?.let { found.add(it) }
            }
        }
        // ② 扫描候选入口：RecentsView 上「名字含 issmiss 且首参是 TaskView」的方法、
        //   TaskView 上「名字含 issmiss 且无参/首参是 View」的方法（覆盖厂商自命名收尾方法）。
        val tvOnly = listOfNotNull(tvPrimary, tvSecondary)
        val recentsViewFilter: (Array<Class<*>>) -> Boolean = { ps ->
            ps.isEmpty() || tvOnly.any { it.isAssignableFrom(ps[0]) }
        }
        val taskViewFilter: (Array<Class<*>>) -> Boolean = { ps ->
            ps.isEmpty() || android.view.View::class.java.isAssignableFrom(ps[0])
        }
        found.addAll(scanDismissMethods(listOf(recentsCls), recentsViewFilter))
        found.addAll(scanDismissMethods(listOfNotNull(tvPrimary, tvSecondary), taskViewFilter))
        return found.toList()
    }

    /** 扫描给定类（含父类）全部 declaredMethods，凡名字含「ismiss」且 [viewFilter] 通过即纳入候选入口。 */
    private fun scanDismissMethods(
        roots: List<Class<*>?>,
        viewFilter: (Array<Class<*>>) -> Boolean,
    ): List<Method> {
        val out = mutableSetOf<Method>()
        for (root in roots) {
            var c: Class<*>? = root
            while (c != null) {
                for (m in c.declaredMethods) {
                    if (m.name.lowercase().contains("ismiss") && viewFilter(m.parameterTypes)) {
                        m.isAccessible = true
                        out.add(m)
                    }
                }
                c = c.superclass
            }
        }
        return out.toList()
    }

    /** 在类及其全部父类中查找声明的方法（getDeclaredMethod 只查本类，会漏掉继承的方法）。 */
    private fun findMethodUpwards(cls: Class<*>, name: String, vararg args: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null) {
            runCatching { c!!.getDeclaredMethod(name, *args).apply { isAccessible = true } }
                .getOrNull()?.let { return it }
            c = c!!.superclass
        }
        return null
    }

    /**
     * 从 TaskView 取被划走任务的包名：多路回退，覆盖 ROM 差异。命中路径记一次日志，
     * 便于排查「最近任务包名获取失败」。返回 null 表示取不到（不触发杀进程，仅记日志）。
     *
     * ★ 关键修复（v0.1.111）：此前用 [Class.getMethod]（**仅 PUBLIC 方法**）反射
     *   getPackageName / getTask / getTaskInfo，而 ROM 内部这些大多是 package-private /
     *   protected → 永远解析为 null → 提取恒返回 null，且因没有任何成功分支被走到而
     *   **完全不打印日志**，表现为「看不到 pkg 日志」。
     *   现改为沿继承链 + setAccessible 的 [findMethodUpwards] / [findFieldUpwards]，
     *   并按运行时真实类惰性解析、缓存；且**所有出口（含取不到）都打印日志**，
     *   下一轮 logcat 一定能看到 pkg_extract（成功=path=…、失败=path=none cls=…）。
     */
    private fun makePkgExtractor(module: XposedModule): (Any?) -> String? {
        return fun(taskView: Any?): String? {
            if (taskView == null) {
                HookLog.w(module, TAG, "event=pkg_extract path=none reason=null_arg")
                return null
            }
            val cls = taskView.javaClass
            val meta = getTvMeta(cls)
            // ① TaskView.getPackageName()
            val a = runCatching { meta.getPkg?.invoke(taskView) as? String }.getOrNull()
            if (!a.isNullOrBlank()) {
                HookLog.i(module, TAG, "event=pkg_extract path=getPackageName pkg=$a cls=$cls")
                return a
            }
            // ② getTask() → Task/TaskContainer 上的 getPackageName / key.getPackageName()
            val task = runCatching { meta.getTask?.invoke(taskView) }.getOrNull()
            if (task != null) {
                val b = extractPkgFromTask(task)
                if (!b.isNullOrBlank()) {
                    HookLog.i(module, TAG, "event=pkg_extract path=getTask pkg=$b cls=$cls")
                    return b
                }
            }
            // ③ getTaskInfo() → TaskInfo → topActivity / realActivity / baseIntent.component
            val ti = runCatching { meta.getTaskInfo?.invoke(taskView) }.getOrNull()
            if (ti != null) {
                val c = extractPkgFromTaskInfo(ti)
                if (!c.isNullOrBlank()) {
                    HookLog.i(module, TAG, "event=pkg_extract path=getTaskInfo pkg=$c cls=$cls")
                    return c
                }
            }
            // ④ 字段兜底：mTask / task（沿继承链）→ 再从其 key / task 取包名。
            val d = meta.mTaskField?.let { f -> runCatching { f.get(taskView) }.getOrNull() }
                ?.let { extractPkgViaFields(it) }
            if (!d.isNullOrBlank()) {
                HookLog.i(module, TAG, "event=pkg_extract path=field pkg=$d cls=$cls")
                return d
            }
            HookLog.w(module, TAG, "event=pkg_extract path=none cls=$cls")
            return null
        }
    }

    /** 反射元数据缓存：按运行时真实类惰性解析一次并缓存，避免每次划卡重复反射。 */
    private data class TvMeta(
        val getPkg: Method?,
        val getTask: Method?,
        val getTaskInfo: Method?,
        val mTaskField: Field?,
    )
    private val tvMetaCache = mutableMapOf<Class<*>, TvMeta>()
    private fun getTvMeta(cls: Class<*>): TvMeta =
        tvMetaCache.getOrPut(cls) {
            // ★ getPackageName 必须排除 android.view.View 自身（其返回的是「桌面进程自己的包名」，
            //   而非被划走的应用），否则首条路径会拿到 com.android.launcher3 而误杀/误判。
            //   只在 TaskView 及其子类（非 View 直接声明）上解析到的 getPackageName 才采用。
            val viewCls = android.view.View::class.java
            TvMeta(
                findMethodUpwards(cls, "getPackageName")?.takeIf { it.declaringClass != viewCls },
                findMethodUpwards(cls, "getTask"),
                findMethodUpwards(cls, "getTaskInfo"),
                findFieldUpwards(cls, "mTask") ?: findFieldUpwards(cls, "task"),
            )
        }

    /** 沿继承链取字段（getField/getDeclaredField 只查本类）。 */
    private fun findFieldUpwards(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null) {
            runCatching { c!!.getDeclaredField(name).apply { isAccessible = true } }
                .getOrNull()?.let { return it }
            c = c!!.superclass
        }
        return null
    }

    /** 从 Task / TaskContainer 取包名：getPackageName / getTask().getPackageName / key.getPackageName()。 */
    private fun extractPkgFromTask(task: Any?): String? {
        if (task == null) return null
        findMethodUpwards(task.javaClass, "getPackageName")
            ?.let { runCatching { it.invoke(task) as? String }.getOrNull()?.takeIf { s -> s.isNotBlank() }?.let { return it } }
        val inner = findMethodUpwards(task.javaClass, "getTask")
            ?.let { runCatching { it.invoke(task) }.getOrNull() }
        if (inner != null && inner !== task) {
            findMethodUpwards(inner.javaClass, "getPackageName")
                ?.let { runCatching { it.invoke(inner) as? String }.getOrNull()?.takeIf { s -> s.isNotBlank() }?.let { return it } }
        }
        val key = findMethodUpwards(task.javaClass, "getKey")
            ?.let { runCatching { it.invoke(task) }.getOrNull() }
            ?: getFieldValue(task, "key") ?: getFieldValue(task, "mKey")
        if (key != null) {
            findMethodUpwards(key.javaClass, "getPackageName")
                ?.let { runCatching { it.invoke(key) as? String }.getOrNull()?.takeIf { s -> s.isNotBlank() }?.let { return it } }
        }
        return null
    }

    /** 从 TaskInfo 取包名：topActivity / realActivity / baseIntent.component。 */
    private fun extractPkgFromTaskInfo(ti: Any?): String? {
        if (ti == null) return null
        for (m in listOf("topActivity", "realActivity")) {
            val cn = findMethodUpwards(ti.javaClass, m)
                ?.let { runCatching { it.invoke(ti) as? android.content.ComponentName }.getOrNull() }
            cn?.packageName?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val intent = findMethodUpwards(ti.javaClass, "getBaseIntent")
            ?.let { runCatching { it.invoke(ti) as? android.content.Intent }.getOrNull() }
            ?: findMethodUpwards(ti.javaClass, "baseIntent")
                ?.let { runCatching { it.invoke(ti) as? android.content.Intent }.getOrNull() }
        intent?.component?.packageName?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    /** 沿继承链取字段值（getField/getDeclaredField 只查本类）。 */
    private fun getFieldValue(obj: Any, name: String): Any? {
        var c: Class<*>? = obj.javaClass
        while (c != null) {
            runCatching { c!!.getDeclaredField(name).apply { isAccessible = true }.get(obj) }.getOrNull()?.let { return it }
            c = c!!.superclass
        }
        return null
    }

    /** 反射字段兜底：沿继承链找 mTask / task，再从其 key / task 取包名。 */
    private fun extractPkgViaFields(task: Any?): String? {
        if (task == null) return null
        val key = getFieldValue(task, "key") ?: getFieldValue(task, "mKey")
        if (key != null) {
            findMethodUpwards(key.javaClass, "getPackageName")
                ?.let { runCatching { it.invoke(key) as? String }.getOrNull()?.takeIf { s -> s.isNotBlank() }?.let { return it } }
        }
        // task 自身（或其内嵌 task 字段）再取一次
        return extractPkgFromTask(task)
    }

    /** 唯一门控 = 应用列表勾选非空 + 包名命中；实际杀进程交给常驻服务异步执行。 */
    private fun maybeKillSwipedApp(module: XposedModule, ctx: Context?, pkg: String) {
        // ★ 用真实上下文惰性补全服务：安装期 init(null) 若因上下文为空导致 IAM 句柄没取到，
        //   这里会用真实上下文（dismiss 阶段传 TaskView/RecentsView 的 context，removeTask
        //   阶段传服务缓存的桌面 Application Context）重建，避免服务「挂空」。
        LauncherSwipeKillService.init(ctx)
        // ★ 总开关与白名单都走「进程内缓存优先、远程偏好兜底」：
        //   App 提交的配置经 SYNC_CONFIG 广播写进 HookConfigCache，不依赖 daemon
        //   binder 推送、也不受远程偏好只读实现影响。此前只读 getRemotePreferences，
        //   在实测设备上恒为空串 → 勾选 + 重启后划卡仍不删进程。
        if (!readBoolCached(module, NevisConfig.KEY_MASTER_SWITCH, true)) {
            HookLog.i(module, TAG, "event=launcher_swipe_kill_process result=skip reason=master_off pkg=$pkg")
            return
        }
        val raw = readStringCached(module, NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES, "")
        if (raw.isBlank()) {
            HookLog.i(module, TAG, "event=launcher_swipe_kill_process result=skip reason=empty_whitelist pkg=$pkg")
            return
        }
        if (!raw.split('\n').any { it.trim() == pkg }) {
            HookLog.i(module, TAG,
                "event=launcher_swipe_kill_process result=skip reason=not_selected pkg=$pkg")
            return
        }
        // ROM 的「锁定应用」划不走快照，这里也不该强行停止它的进程。
        if (ctx != null && isRomLocked(ctx, pkg)) {
            HookLog.i(module, TAG,
                "event=launcher_swipe_kill_process result=skip reason=app_locked pkg=$pkg")
            return
        }
        LauncherSwipeKillService.submit(module, pkg)
    }

    /** 反射调用 ROM 的 LockedAppsManager，尊重「锁定应用不可划走」的保护。 */
    private fun isRomLocked(ctx: Context, pkg: String): Boolean = runCatching {
        val cls = Class.forName(CLS_LOCKED_APPS_MANAGER, false, ctx.classLoader)
        val manager = cls.getDeclaredMethod("getInstance", Context::class.java)
            .apply { isAccessible = true }.invoke(null, ctx)
        cls.getDeclaredMethod("isAppLocked", String::class.java)
            .apply { isAccessible = true }.invoke(manager, pkg) as? Boolean ?: false
    }.getOrDefault(false)

}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.Context
import android.graphics.PointF
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections

/**
 * 手势导航「上滑应用返回桌面」退出动画调节 —— 三条弹簧各自独立的刚度 / 阻尼。
 *
 * ## 反编译实证（OnyxUI Home）
 *
 * 使用者说的「退出动画」= 手势上滑回桌面，链路 `FallbackSwipeHandler$FallbackHomeAnimationFactory`
 * → `RectFSpringAnim`。它内部有 **三条物理弹簧**，全部基于 androidx `SpringForce`（不是
 * 启动动画的 `MultiValueUpdateListener` + Interpolator）：
 * ```
 *  mRectXAnim   = FlingSpringAnim(property = RECT_CENTER_X)  → X 轴位移
 *  mRectYAnim   = FlingSpringAnim(property = RECT_Y)         → Y 轴位移
 *  mRectScaleAnim = SpringAnimation(property = RECT_SCALE_PROGRESS) + SpringForce → 窗口缩放
 * ```
 * 先前版本错误地把曲线接到 `$9`（`getClosingWindowAnimators`，图标转场链路），物理上不是这条，
 * 所以「所有调节完全不生效」。本版改挂上面三条弹簧。
 *
 * ## 三路独立改写点（不互相影响）
 *
 * - **X / Y 位移**：hook `FlingSpringAnim.lambda$new$0(...)`。该方法在 fling 结束时回调，
 *   内部 new `SpringForce` 并 `setStiffness(p4)` / `setDampingRatio(p5)`。其入参：
 *   `args[1]=property`（RECT_CENTER_X / RECT_Y，据此区分 X/Y）、`args[3]=stiffness`、
 *   `args[4]=damping`。直接改这两个入参即精确命中单条弹簧，**不碰全局 setter**。
 * - **缩放**：hook `SpringForce.setStiffness/setDampingRatio`，仅在 `RectFSpringAnim.start()`
 *   执行期（ThreadLocal 标记）改写——缩放的 SpringForce 正是在该方法体内同步 new + setter。
 * - **速度**：hook `FallbackHomeAnimationFactory.playAtomicAnimation(F)`，改 home alpha
 *   `ObjectAnimator` 的 duration（刚度/阻尼控制弹簧形态，速度单独控制淡入时长）。
 *
 * ## ★ 热重载
 *
 * 旧版在 install() 时一次性读配置并捕获进闭包 → 广播更新后闭包值不变，设置改不动。
 * 现改为 **hook 无条件安装、每次 intercept 内实时读 HookConfigCache/远程偏好**：
 * 配置广播一到，下一次上滑即读到新值并生效，无需重启桌面。-1=跟随系统时放行不改。
 *
 * ## 数值语义
 *
 * - 刚度：1~2000f 直通物理 stiffness；阻尼：1~250%（物理比=值÷100）。
 *   映射统一走 [SpringCurve.mapStiffness] / [SpringCurve.mapDamping]（新语义）。
 */
object LauncherExitAnimHooks {

    private const val TAG = "Nevis.ExitAnim"
    private const val PREFS = NevisConfig.PREFS_NAME

    private const val CLS_RECT_SPRING = "com.android.quickstep.util.RectFSpringAnim"
    private const val CLS_FLING_SPRING = "com.android.launcher3.anim.FlingSpringAnim"
    private const val CLS_SPRING_FORCE = "androidx.dynamicanimation.animation.SpringForce"
    private const val CLS_HOME_FACTORY = "com.android.quickstep.FallbackSwipeHandler\$FallbackHomeAnimationFactory"
    private const val CLS_ANIMATED_FLOAT = "com.android.quickstep.AnimatedFloat"
    /** 工作区页面容器：滑页 scrollX 的实时来源（Workspace 继承 PagedView）。 */
    private const val CLS_PAGED_VIEW = "com.android.launcher3.PagedView"
    /** 图标浮动视图：独立于 RectFSpringAnim 的第二条动画，需单独保护其 fastFinish。 */
    private const val CLS_FLOATING_ICON = "com.android.launcher3.views.FloatingIconView"
    /** DragLayer：createFadeAnimation 的第二个参数类型（fade 阶段图标所在浮层）。 */
    private const val CLS_DRAG_LAYER = "com.android.launcher3.dragndrop.DragLayer"
    /** Launcher 主 Activity：打开新应用 / 抽屉状态切换的观测点。 */
    private const val CLS_LAUNCHER = "com.android.launcher3.Launcher"
    /** 状态管理器：goToState(ALL_APPS)=划出抽屉 的观测点。 */
    private const val CLS_STATE_MANAGER = "com.android.launcher3.statemanager.StateManager"
    /** LauncherState.ALL_APPS / OVERVIEW 静态字段所属类。 */
    private const val CLS_LAUNCHER_STATE = "com.android.launcher3.LauncherState"
    /** Dock（Hotseat）容器类：用于判定退出图标是否固定在 Dock。 */
    private const val CLS_HOTSEAT = "com.android.launcher3.Hotseat"
    /** 状态基类：goToState 各重载的首参类型。 */
    private const val CLS_BASE_STATE = "com.android.launcher3.statemanager.BaseState"
    /**
     * v277：上滑手势处理器。其 onConsumerAboutToBeSwitched() 是 ROM 自带的「新上滑手势接管」入口
     * （从应用上滑进入最近任务等），区别于桌面内滑页（同一手势 MOVE，不切换 consumer）。
     * 注意：从桌面进入「应用抽屉」是 Launcher 内部手势（AllAppsSwipeController），不走本链路，
     * 故 v278 另加 [CLS_STATE_TOUCH] 的 onDragStart 兜底抽屉。
     */
    private const val CLS_SWIPE_HANDLER_V2 = "com.android.quickstep.BaseSwipeUpHandlerV2"
    /**
     * v278：Launcher 内部「状态切换手势」基类。onDragStart() 在进入抽屉（AllAppsSwipeController）
     * 与最近任务（OverviewSwipeController）时于手势起点调用；桌面内滑页由 PagedView 处理，不经此类
     * —— 因此是「必须打断」与「滑页放行」的可靠分界。public 方法，R8 保留。
     */
    private const val CLS_STATE_TOUCH = "com.android.launcher3.touch.AbstractStateChangeTouchController"

    private const val RATE_MIN = 10
    private const val RATE_MAX = 200
    /**
     * ★ v313：Dock 判定的可靠数据信号。反编译 OnyxUI Home：
     * `LauncherSettings$Favorites.CONTAINER_DESKTOP = -0x64`（-100，workspace 桌面图标容器），
     * `LauncherSettings$Favorites.CONTAINER_HOTSEAT = -0x65`（-101，Dock/Hotseat 图标容器），
     * `ItemInfo.container` 为 public int，`BubbleTextView.getTag()` 返回该图标的 ItemInfo。
     * 信号与 View 的 attach/parent 链无关，可覆盖 fade 阶段图标被 ViewCache detach、
     * parent 链断裂导致 isDockIcon 失效的情形。
     *
     * ★ v377 修复回归：常量曾误写为 -100（= CONTAINER_DESKTOP），导致所有 workspace 图标
     *   被判为 Dock 而跳过跟随 —— 表现为「所有图标都不动」。此处按反编译实证改为 -101。
     */
    private const val CONTAINER_HOTSEAT = -101

    /**
     * ★ v286：退出动画水平跟随统一由「每帧渲染叠加」承担，系数 = 1.0（完整页面位移）。
     *
     * 历史教训：v277 曾把页面位移拆成「弹簧落点偏移 TARGET=0.6（平移 mTargetRect +
     * onTargetPositionChanged 拽弹簧）+ 渲染叠加 RENDER=0.4」。但 mTargetRect 是
     * RectFSpringAnim 与 FallbackHomeAnimationFactory **共享的同一引用**，onUpdate() 每帧
     * 按它重算窗口位置/尺寸；平移它并重定向弹簧 → 窗口(物理落点)与图标(渲染叠加)两套坐标
     * 脱节，真机表现为「图标退出动画落点水平坐标异常」。
     *
     * 现方案回到 v275 的正确方向：**弹簧终点 / mTargetRect / 物理轨迹一丝不动**，只由
     * onUpdate() 每帧把 mCurrentCenterX 临时叠加完整 deltaX（系数 1.0），回调后立即还原。
     * 销毁帧的正确性改由 forceDestroyActive()「快照后先 end() 后清空登记」保证（v276 机制），
     * 不再依赖平移终点。
     */

    /** 缩放 setter hook 的阶段标记：仅 RectFSpringAnim.start() 执行期有效。 */
    private val inRectStart = ThreadLocal.withInitial { false }
    /** X/Y 的 lambda 内也会调 SpringForce setter；置位时跳过缩放 setter 改写，避免嵌套串改。 */
    private val inFlingLambda = ThreadLocal.withInitial { false }

    /**
     * 退出动画播放期间正在跟随滑页的动画记录。
     *
     * ★ v286 位移方式（回到 v275 设计）：不再修改 mTargetRect / 弹簧终点（那样弹簧会被
     * 「拽向」新终点，且与窗口共享 mTargetRect 会造成落点坐标异常）。改为「页面位移 +
     * 弹簧位移 = 最终位移」：弹簧终点/物理轨迹完全不动，每帧 onUpdate() 组装 mCurrentRect
     * 后、回调 listeners 前，临时把 mCurrentCenterX 叠加完整页面位移 deltaX；回调结束后
     * 立即还原，不污染弹簧内部状态。
     *
     * 实证：mCurrentCenterX 由 X 弹簧 property(RECT_CENTER_X.setValue → access$002) 每帧写入，
     * 随即 access$100 调 onUpdate()；onUpdate() 读它组装 mCurrentRect 并通知全部 listener
     * （窗口 SpringAnimationRunner + 图标 FloatingIconView）。故在 onUpdate() 入口叠加、出口还原
     * 即可让窗口与图标同时跟随，且弹簧 target 曲线一丝不动。
     */
    private data class ActiveAnim(
        val anim: Any,
        val centerXField: Field,
        var baseScrollX: Int? = null,
        var pager: Any? = null,
        /** 当前应叠加的页面水平位移（px）：页面内容左移为正 scrollX 增量，图标应左移 ⇒ 取负。 */
        var deltaX: Float = 0f,
        /** 是否 Dock（Hotseat）图标：Dock 固定不随页滑，此记录恒不叠加位移。 */
        var isDock: Boolean = false,
        /** 动画开始瞬间从 Launcher.getWorkspace() 精确捕获的 scrollX 基线（消除首帧延迟捕获误差）。 */
        var initialScrollX: Int? = null,
        /** 动画开始瞬间捕获的 workspace（PagedView）实例，作为 scrollTo 跟随的权威容器。 */
        var initialPager: Any? = null,
        /**
         * ★ v285：该退出动画是否已因「点桌面图标打开新应用」而进入并行、需冻结位移叠加。
         * 逐动画标记（而非全局开关）：仅 app_open 发生时标记当时存活的旧动画，
         * 避免全局开关导致无并行的正常退出滑页也被冻结（图标不跟随页面位移）。
         */
        var frozenForParallel: Boolean = false,
    )

    /** 线程安全：start()/onUpdate() 在 UI 线程，scrollTo() 可能在输入/UI 线程。 */
    private val activeAnims = Collections.synchronizedList(mutableListOf<ActiveAnim>())

    /**
     * 待登记的退出动画图标是否 Dock（Hotseat）图标。
     * 在 addAnimatorListener(floatingIconView) 时按 mOriginalIcon 的 parent 链判定；
     * 紧随其后的 start() 登记动画时读取。addAnimatorListener→start 为同步紧邻调用，
     * 单值变量即可，避免 map 累积残留动画对象。
     */
    @Volatile private var pendingDockIcon: Boolean = false

    /** 与 pendingDockIcon 同批捕获：动画开始瞬间的 workspace 及其 scrollX 基线。 */
    @Volatile private var pendingPager: Any? = null
    @Volatile private var pendingScrollX: Int? = null

    /**
     * 正在播放的退出动画对应的图标浮动视图（FloatingIconView）。
     * 由 setOnTargetChangeListener()（exit 动画 setAnimation 时调用）登记，
     * 自然结束的 onAnimationEnd 时移除。仅对登记过的图标抑制 fastFinish，避免误伤普通应用启动图标。
     */
    private val activeIcons = Collections.synchronizedSet(mutableSetOf<Any>())

    /**
     * ★ v307：处于「落点后淡出」阶段的浮动图标。此阶段 RectFSpringAnim 已结束，
     *   [activeAnims] 的 onUpdate 叠加不再运行，图标位置冻结；需在 scrollTo 时直接对
     *   这些图标注入 translationX 偏移，才能跟随桌面滑页。
     */
    private data class FadeFollow(
        val view: Any,
        val baseScrollX: Int,
        val baseTranslationX: Float,
        var pager: Any?,
    )

    private val fadeFollowers = Collections.synchronizedList(mutableListOf<FadeFollow>())

    /**
     * 「必须销毁」旁路标记：检测到打开新应用 / 划出抽屉时置位，
     * 使 end()/cancel()/fastFinish() 的抑制逻辑临时放行，主动销毁正在播放的退出动画。
     */
    private val forceDestroying = ThreadLocal.withInitial { false }

    /** 反射缓存：主动销毁时调用真实 end() / fastFinish()。 */
    @Volatile private var endMethodRef: Method? = null
    @Volatile private var fastFinishMethodRef: Method? = null

    /**
     * ★ 图标并行动画：是否处于「并行中」= 子开关开启 且 仍有被保护的旧退出动画在播。
     * activeAnims 在 forceDestroyActive 的 app_open 并行分支会直接跳过销毁、不清空，
     * 故它非空即代表旧退出动画仍存活 —— 正是需要冻结位移叠加 / 放行图标层的时刻。
     * 顺带剔除已自然结束（mAnimsStarted=false）的陈旧记录，避免标记长期误判。
     */
    private fun isParallelActive(module: XposedModule): Boolean {
        if (!readBool(module, NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM)) return false
        if (activeAnims.isEmpty()) return false
        val fStarted = startedFieldRef
        if (fStarted != null) {
            synchronized(activeAnims) {
                val it = activeAnims.iterator()
                while (it.hasNext()) {
                    if (!runCatching { fStarted.getBoolean(it.next().anim) }.getOrDefault(false)) it.remove()
                }
            }
        }
        return activeAnims.isNotEmpty()
    }

    /** RectFSpringAnim.mAnimsStarted 反射缓存，供 [isParallelActive] 过滤陈旧记录。 */
    @Volatile private var startedFieldRef: Field? = null

    /**
     * ★ 问题二：标识当前 reapplyState() 是否由 setCurrentAnimation(launch) 触发。
     * 仅在并行激活时用于放行图标层位移（吞掉瞬间归位），避免影响正常状态切换。
     */
    private val inLaunchSetCurrentAnimation = ThreadLocal.withInitial { false }

    /** Launcher 图标动画总门控：关闭时所有退出数值子项按「跟随系统」放行。默认 false。 */
    private fun launcherAnimMasterOn(module: XposedModule): Boolean =
        readBool(module, NevisConfig.KEY_LAUNCHER_ICON_ANIM)

    /**
     * 读数值子项。★ 总门控关闭时一律返回 -1（跟随系统），使退出刚度/阻尼/速度/摩擦/抛力
     * hook 全部走原生放行路径——数值虽已存储但不生效，直到使用者打开总门控。
     * 注意：触摸保护 / 图标并行动画是独立布尔开关（走 [readBool]），不受本门控影响。
     */
    private fun readInt(module: XposedModule, key: String): Int {
        if (!launcherAnimMasterOn(module)) return -1
        return if (HookConfigCache.contains(key)) HookConfigCache.getInt(key, -1)
        else runCatching { module.getRemotePreferences(PREFS).getInt(key, -1) }.getOrDefault(-1)
    }

    private fun readBool(module: XposedModule, key: String): Boolean =
        if (HookConfigCache.contains(key)) HookConfigCache.getBoolean(key, false)
        else runCatching { module.getRemotePreferences(PREFS).getBoolean(key, false) }.getOrDefault(false)

    private fun rateOf(v: Int): Float = if (v < 0) 0f else v.coerceIn(RATE_MIN, RATE_MAX) / 100f

    fun install(module: XposedModule, cl: ClassLoader) {
        // ★ 无条件安装三路 hook：热重载要求闭包不捕获配置，且「全跟随」时也必须装上，
        //   否则使用者从跟随改成自定义后无 hook 可用。
        installXY(module, cl)
        installScale(module, cl)
        installSpeed(module, cl)
        // 滑行摩擦系数（FlingSpringAnim fling 减速）+ 上抛力度（Y 速度传导倍率，已并入 installXY）。
        installFlingFriction(module, cl)
        // 触摸/滑页不打断退出动画 + 滑页跟随：hook 无条件安装，开关在每次 intercept 内实时读。
        installTouchKeep(module, cl)
        installRetarget(module, cl)
        // 图标（FloatingIconView）独立的 fastFinish 保护：与窗口的 end()/cancel() 是两条链。
        installIconKeep(module, cl)
        // ★ v307：退出图标落点后淡出 / 桌面图标淡入阶段，让浮层图标跟随桌面滑页。
        //   门控与「触摸不打断退出动画」(KEY_EXIT_ANIM_TOUCH_KEEP) 绑定。
        installFadeFollow(module, cl)
        // 「必须销毁」机制：打开新应用 / 划出抽屉 / 进入最近任务时，复用 ROM 自带打断链路
        // （onConsumerAboutToBeSwitched + AbstractStateChangeTouchController.onDragStart）主动销毁
        // 正在播放的退出动画，绕过上面的抑制。抽屉走 Launcher 内部手势，仅 onDragStart 能命中。
        installForceDestroy(module, cl)
        // 图标并行动画：放行图标层上移/下沉的时间动画，避免被 setCurrentAnimation 的
        // reapplyState 瞬间归位打断（让 getLauncherContentAnimator 的系统默认时长动画播完）。
        installIconLayerKeep(module, cl)
        HookLog.i(module, TAG, "event=exit_anim_install result=ok mode=live_config")
    }

    // ==================================================================
    // X / Y 位移：hook FlingSpringAnim 的 synthetic lambda，按 property 区分两条弹簧，
    // 每次 intercept 内实时读配置，改写 stiffness(args[3]) / damping(args[4]) 入参。
    // lambda 签名（实证）：
    //   (Object, FloatPropertyCompat, F, F, F, OnAnimationEndListener, DynamicAnimation, Z, F, F)
    //   args[1]=property  args[3]=stiffness  args[4]=damping
    // ==================================================================
    private fun installXY(module: XposedModule, cl: ClassLoader) {
        val flingCls = runCatching { cl.loadClass(CLS_FLING_SPRING) }.getOrNull()
        val rectCls = runCatching { cl.loadClass(CLS_RECT_SPRING) }.getOrNull()
        if (flingCls == null || rectCls == null) {
            HookLog.w(module, TAG, "event=exit_xy result=missing_class")
            return
        }

        // 反射拿到 RECT_CENTER_X / RECT_Y 两个 property 实例，按对象身份区分 X / Y。
        val centerX = runCatching {
            rectCls.getDeclaredField("RECT_CENTER_X").apply { isAccessible = true }.get(null)
        }.getOrNull()
        val rectY = runCatching {
            rectCls.getDeclaredField("RECT_Y").apply { isAccessible = true }.get(null)
        }.getOrNull()
        if (centerX == null || rectY == null) {
            HookLog.w(module, TAG, "event=exit_xy result=missing_property")
            return
        }

        // 找 synthetic lambda：名字以 lambda$new$ 开头、参数个数 10、第 2 参为 FloatPropertyCompat。
        val lambda = flingCls.declaredMethods.firstOrNull { m ->
            m.name.startsWith("lambda\$new\$") && m.parameterCount == 10 &&
                runCatching { m.parameterTypes[1].name.contains("FloatPropertyCompat") }.getOrDefault(false)
        }
        if (lambda == null) {
            HookLog.w(module, TAG, "event=exit_xy result=missing_lambda")
            return
        }
        runCatching { lambda.isAccessible = true }
        runCatching { module.deoptimize(lambda) }

        module.hook(lambda)
            .setId("exit_anim_xy_spring")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val args = chain.args.toTypedArray()
                val prop = args.getOrNull(1)
                val isX = prop === centerX
                val isY = prop === rectY
                // ★ 实时读取当前 X/Y 的刚度/阻尼（热重载关键）。
                val stiffRaw: Int
                val dampRaw: Int
                when {
                    isX -> {
                        stiffRaw = readInt(module, NevisConfig.KEY_EXIT_X_STIFFNESS)
                        dampRaw = readInt(module, NevisConfig.KEY_EXIT_X_DAMPING)
                    }
                    isY -> {
                        stiffRaw = readInt(module, NevisConfig.KEY_EXIT_Y_STIFFNESS)
                        dampRaw = readInt(module, NevisConfig.KEY_EXIT_Y_DAMPING)
                    }
                    else -> {
                        stiffRaw = -1; dampRaw = -1
                    }
                }
                val stiff = if (stiffRaw >= 0) SpringCurve.mapStiffness(stiffRaw) else null
                val damp = if (dampRaw >= 0) SpringCurve.mapDamping(dampRaw) else null
                if (stiff != null && args.size > 3) args[3] = stiff
                if (damp != null && args.size > 4) args[4] = damp
                // 上抛力度：args[2] = lambda 的速度乘子（构造 p10），Y 轴由
                // abs(vy*1000)*0.9/20000+0.1 算出、X 轴固定 1.0。仅对 Y 乘使用者倍率，
                // 影响 fling 结束后弹簧接手的起振速度（不改 fling 阶段）。
                if (isY) {
                    val throwRaw = readInt(module, NevisConfig.KEY_EXIT_THROW_FORCE)
                    if (throwRaw >= 0 && args.size > 2) {
                        val mult = throwRaw.coerceIn(10, 500) / 100f
                        val base = (args.getOrNull(2) as? Float) ?: 0f
                        args[2] = base * mult
                    }
                }
                // ★ 滑行摩擦（可见性修复）：fling 段位移被 RectFSpringAnim 传入的 min/max 边界
                //   （起点→终点，常仅几十~百余 px）钳制，单靠 setFriction 在短距退出动画里各档位
                //   几乎都能冲到边界，观感无差异。故把摩擦系数同时烘焙进 spring 起振速度乘子
                //   args[2]（与上抛力度同一已验证有效的挂点，连乘互不干扰）：以 ROM 默认
                //   friction=1.5 为基准，摩擦越大起振越弱→滑行越短越快停；越小则惯性滑行越明显。
                //   -1=跟随系统时不动 args[2]。
                val fricRaw = readInt(module, NevisConfig.KEY_EXIT_FLING_FRICTION)
                if (fricRaw >= 0 && args.size > 2) {
                    val f = fricRaw.coerceIn(10, 500) / 100f              // 0.10 ~ 5.00
                    val decay = (1.5f / f).coerceIn(0.30f, 3.00f)          // 1.5→1.0 不改
                    val base = (args.getOrNull(2) as? Float) ?: 0f
                    args[2] = base * decay
                }
                // ★ 解耦关键：无论 X/Y 是否跟随系统，都必须用 inFlingLambda 包住整个 lambda 执行期。
                //   lambda 内部会 new SpringForce 并调 setStiffness/setDampingRatio；若 X/Y 跟随时
                //   提前 return 不置位，一旦 fling 被 skip（cancel 同步触发 endListener）且此时
                //   RectFSpringAnim.start() 尚未返回（inRectStart=true），缩放 setter hook 会把
                //   缩放刚度/阻尼误写进 X/Y 弹簧 —— 这正是「调缩放却影响整体位移速度」的根因。
                inFlingLambda.set(true)
                try {
                    chain.proceed(args)
                } finally {
                    inFlingLambda.set(false)
                }
            }
    }

    // ==================================================================
    // 滑行摩擦系数：hook FlingSpringAnim.start()，在 fling 真正启动前反射改写
    // mFlingAnim(FlingAnimation).setFriction(使用者值)。ROM 默认读自 dimen
    // swipe_up_rect_xy_fling_friction=1.5；滑块 10~500 → 0.10~5.00，-1 放行。
    // FlingSpringAnim 仅用于退出动画 X/Y 两条弹簧，命中即目标，不误伤其它 fling。
    // ★ 实时读配置（热重载）。
    // ==================================================================
    private fun installFlingFriction(module: XposedModule, cl: ClassLoader) {
        val flingCls = runCatching { cl.loadClass(CLS_FLING_SPRING) }.getOrNull()
        if (flingCls == null) {
            HookLog.w(module, TAG, "event=exit_friction result=missing_class")
            return
        }
        val start = runCatching {
            flingCls.getDeclaredMethod("start").apply { isAccessible = true }
        }.getOrNull()
        val fFlingAnim = runCatching {
            flingCls.getDeclaredField("mFlingAnim").apply { isAccessible = true }
        }.getOrNull()
        if (start == null || fFlingAnim == null) {
            HookLog.w(module, TAG, "event=exit_friction result=missing_reflect")
            return
        }
        runCatching { module.deoptimize(start) }
        module.hook(start)
            .setId("exit_anim_fling_friction")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val raw = readInt(module, NevisConfig.KEY_EXIT_FLING_FRICTION)
                if (raw >= 0) {
                    runCatching {
                        val flingAnim = fFlingAnim.get(chain.thisObject)
                        val setter = flingAnim.javaClass.getMethod(
                            "setFriction", java.lang.Float.TYPE,
                        )
                        setter.invoke(flingAnim, raw.coerceIn(10, 500) / 100f)
                    }
                }
                chain.proceed()
            }
        HookLog.i(module, TAG, "event=exit_friction result=ok")
    }

    // ==================================================================
    // 缩放：hook SpringForce setter，仅在 RectFSpringAnim.start() 执行期改写。
    // 缩放的 SpringForce 在该方法体内同步 new + setter（smali 978~992 行）。
    // ★ setter 内实时读配置（热重载关键）。
    // ==================================================================
    private fun installScale(module: XposedModule, cl: ClassLoader) {
        val rectCls = runCatching { cl.loadClass(CLS_RECT_SPRING) }.getOrNull()
        val forceCls = runCatching { cl.loadClass(CLS_SPRING_FORCE) }.getOrNull()
        if (rectCls == null || forceCls == null) {
            HookLog.w(module, TAG, "event=exit_scale result=missing_class")
            return
        }

        // 标记 start(Context, PointF) 执行期。
        val start = runCatching {
            rectCls.getDeclaredMethod("start", Context::class.java, PointF::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
        if (start == null) {
            HookLog.w(module, TAG, "event=exit_scale result=missing_start")
            return
        }
        runCatching { module.deoptimize(start) }
        module.hook(start)
            .setId("exit_anim_scale_phase")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                inRectStart.set(true)
                try {
                    chain.proceed()
                } finally {
                    inRectStart.set(false)
                }
            }

        hookForceSetter(module, forceCls, "setStiffness", "scale_stiff", isStiffness = true)
        hookForceSetter(module, forceCls, "setDampingRatio", "scale_damp", isStiffness = false)
    }

    private fun hookForceSetter(
        module: XposedModule,
        forceCls: Class<*>,
        name: String,
        label: String,
        isStiffness: Boolean,
    ) {
        val m = runCatching {
            forceCls.getDeclaredMethod(name, Float::class.javaPrimitiveType).apply { isAccessible = true }
        }.getOrNull() ?: return
        runCatching { module.deoptimize(m) } // 防 ART 把 setter 内联进 start()
        module.hook(m)
            .setId("exit_anim_$label")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (inRectStart.get() == true && inFlingLambda.get() != true) {
                    // ★ 实时读取缩放弹簧的刚度/阻尼（热重载关键）。
                    val raw = if (isStiffness) {
                        readInt(module, NevisConfig.KEY_EXIT_SCALE_STIFFNESS)
                    } else {
                        readInt(module, NevisConfig.KEY_EXIT_SCALE_DAMPING)
                    }
                    if (raw >= 0) {
                        val value = if (isStiffness) SpringCurve.mapStiffness(raw) else SpringCurve.mapDamping(raw)
                        val args = chain.args.toTypedArray()
                        if (args.isNotEmpty()) args[0] = value
                        chain.proceed(args)
                    } else {
                        chain.proceed()
                    }
                } else {
                    chain.proceed()
                }
            }
    }

    // ==================================================================
    // 速度：改 home 层 alpha 淡入动画的 duration。
    // 落点 FallbackHomeAnimationFactory.playAtomicAnimation(F)V，proceed 后反射拿
    // mHomeAlpha 的当前 ObjectAnimator 改时长。该 factory 仅在上滑回桌面时构造，命中精确。
    // ★ 每次 intercept 内实时读速度倍率（热重载关键）。
    // ==================================================================
    private fun installSpeed(module: XposedModule, cl: ClassLoader) {
        val factory = runCatching { cl.loadClass(CLS_HOME_FACTORY) }.getOrNull()
        if (factory == null) {
            HookLog.w(module, TAG, "event=exit_speed result=missing_factory")
            return
        }
        val play = runCatching {
            factory.getDeclaredMethod("playAtomicAnimation", Float::class.javaPrimitiveType)
                .apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=exit_speed result=missing_method")
            return
        }

        val fHomeAlpha = runCatching {
            factory.getDeclaredField("mHomeAlpha").apply { isAccessible = true }
        }.getOrNull()
        val animatedFloat = runCatching { cl.loadClass(CLS_ANIMATED_FLOAT) }.getOrNull()
        val mGetAnim = animatedFloat?.let {
            runCatching { it.getDeclaredMethod("getCurrentAnimation").apply { isAccessible = true } }.getOrNull()
        }
        if (fHomeAlpha == null || mGetAnim == null) {
            HookLog.w(module, TAG, "event=exit_speed result=missing_reflect")
            return
        }

        module.hook(play)
            .setId("exit_anim_speed")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val result = chain.proceed()
                val rate = rateOf(readInt(module, NevisConfig.KEY_EXIT_SPEED)) // 实时读取
                if (rate > 0f) {
                    runCatching {
                        val homeAlpha = fHomeAlpha.get(chain.thisObject) ?: return@runCatching
                        val anim = mGetAnim.invoke(homeAlpha) as? android.animation.ValueAnimator
                            ?: return@runCatching
                        val base = anim.duration
                        if (base > 0L) {
                            val total = (base * rate).toLong()
                            if (total > 0L && total != base) anim.duration = total
                        }
                    }
                }
                result
            }
    }

    // ==================================================================
    // 触摸 / 滑页不打断退出动画 —— 吞掉「强制结束」的唯一汇合点 RectFSpringAnim.end()
    //
    // 反编译实证（OnyxUI Home）：所有会把退出动画瞬间销毁的路径最终都汇聚到
    // RectFSpringAnim.end()（对三条弹簧 skipToEnd + maybeOnEnd）：
    //   (a) 第一次桌面触摸：
    //       InputConsumerProxy.onInputConsumerMotionEvent(DOWN)
    //         → supplier(Lambda6).get() → BaseSwipeUpHandlerV2.createNewInputProxyHandler()
    //         → endRunningWindowAnim(true) → RunningWindowAnim$2.cancel()
    //         → RectFSpringAnim.cancel() → end()
    //   (b) 滑页切换输入消费者（★ v272 漏掉、导致「滑页仍被打断」的那条）：
    //       onConsumerAboutToBeSwitched() → reset() → STATE_HANDLER_INVALIDATED
    //         → invalidateHandler() → endRunningWindowAnim(false) → RunningWindowAnim$2.end()
    //         → RectFSpringAnim.end()（绕过 cancel，故 v272 只拦 cancel 无效）
    //   (c) 点击悬浮图标 fast-finish：FloatingIconView.setFastFinishRunnable → end()
    // 而动画「自然播完」走三条弹簧各自的 endListener → maybeOnEnd()，从不调用 end()。
    //
    // 因此开关开启时直接吞掉 RectFSpringAnim.end()（及 cancel() 的 onCancel 副作用），
    // 三条弹簧即可继续自然播完：桌面触摸、滑页都不再强制销毁退出动画。
    // 开关关闭时全部原样放行（默认行为完全不变）。开关每次 intercept 实时读（热重载）。
    // ==================================================================
    private fun installTouchKeep(module: XposedModule, cl: ClassLoader) {
        val rectCls = runCatching { cl.loadClass(CLS_RECT_SPRING) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=exit_touch_keep result=missing_class")
            return
        }

        // ① end()：强制结束的唯一汇合点，开关开启时吞掉。
        val end = runCatching {
            rectCls.getDeclaredMethod("end").apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=exit_touch_keep result=missing_end")
            return
        }
        runCatching { module.deoptimize(end) }
        endMethodRef = end
        module.hook(end)
            .setId("exit_touch_keep_end")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (forceDestroying.get() != true &&
                    readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)
                ) {
                    HookLog.i(module, TAG, "event=exit_touch_keep result=suppressed_end")
                    // 不 proceed：三条弹簧跳过 skipToEnd，自然播完直到各自 endListener 收尾。
                    null
                } else {
                    chain.proceed()
                }
            }

        // ② cancel()：吞掉 onCancel 回调副作用（end() 在其内部调用，已由 ① 兜底）。
        val cancel = runCatching {
            rectCls.getDeclaredMethod("cancel").apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=exit_touch_keep result=missing_cancel")
            return
        }
        runCatching { module.deoptimize(cancel) }
        module.hook(cancel)
            .setId("exit_touch_keep_cancel")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (forceDestroying.get() != true &&
                    readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)
                ) {
                    HookLog.i(module, TAG, "event=exit_touch_keep result=suppressed_cancel")
                    null
                } else {
                    chain.proceed()
                }
            }
        HookLog.i(module, TAG, "event=exit_touch_keep result=ok")
    }

    // ==================================================================
    // 滑页跟随（v275 设计 / v286 恢复）：位移 = 页面位移 + 弹簧位移
    //
    // ★ 旧方案（v273/274，及 v277~v285 的 TARGET 平移）改 mTargetRect 终点 +
    //   onTargetPositionChanged() 重定向弹簧：弹簧被「拽向」新终点观感差，更严重的是
    //   mTargetRect 与窗口共享同一引用，平移它导致窗口(物理)与图标(渲染)坐标脱节 →
    //   「图标退出动画落点水平坐标异常」。v286 彻底删掉终点平移 / 不碰弹簧物理：
    //
    // 反编译实证（RectFSpringAnim）：
    //   · mCurrentCenterX 由 X 弹簧 property(RECT_CENTER_X.setValue→access$002) 每帧写入，
    //     随即 access$100 调 onUpdate()；
    //   · onUpdate() 读 mCurrentCenterX + mCurrentScaleProgress 组装 mCurrentRect，再遍历
    //     mOnUpdateListeners 把 mCurrentRect 通知出去（窗口 SpringAnimationRunner 与图标
    //     LauncherSwipeHandlerV2$1 都从这里取位置）；
    //   · onUpdate() 是 private，但反射可 hook。
    //
    // 做法：
    //   ① hook RectFSpringAnim.onUpdate()：入口把 mCurrentCenterX 临时加上页面位移 deltaX，
    //      proceed（原逻辑据叠加后的值组装 mCurrentRect 并通知窗口/图标），finally 还原原值。
    //      ⇒ 弹簧轨迹/终点一丝不动，仅最终渲染位置叠加了页面位移，正是使用者要的公式。
    //   ② hook PagedView.scrollTo()：只更新每条活动动画的 deltaX（页面左移 ⇒ 负位移），
    //      不改 mTargetRect、不调 onTargetPositionChanged。
    //   ③ hook RectFSpringAnim.start()：proceed 后登记动画（mAnimsStarted=true），读取此前
    //      addAnimatorListener 阶段判定的 Dock 标记；自然结束后（mAnimsStarted=false）清理。
    //   ④ hook RectFSpringAnim.addAnimatorListener()：当入参是 FloatingIconView 时，读其
    //      mOriginalIcon 向上遍历 parent 找 Hotseat ⇒ 判定该退出图标是否 Dock（Dock 固定不跟随）。
    //
    // 开关关闭 / 无活动动画 / Dock 图标时，① 仅 proceed，零副作用。
    // ==================================================================
    private fun installRetarget(module: XposedModule, cl: ClassLoader) {
        val rectCls = runCatching { cl.loadClass(CLS_RECT_SPRING) }.getOrNull()
        val pagedCls = runCatching { cl.loadClass(CLS_PAGED_VIEW) }.getOrNull()
        val iconCls = runCatching { cl.loadClass(CLS_FLOATING_ICON) }.getOrNull()
        val hotseatCls = runCatching { cl.loadClass(CLS_HOTSEAT) }.getOrNull()
        if (rectCls == null || pagedCls == null) {
            HookLog.w(module, TAG, "event=exit_retarget result=missing_class")
            return
        }

        val fCenterX = runCatching {
            rectCls.getDeclaredField("mCurrentCenterX").apply { isAccessible = true }
        }.getOrNull()
        val fStarted = runCatching {
            rectCls.getDeclaredField("mAnimsStarted").apply { isAccessible = true }
        }.getOrNull()
        startedFieldRef = fStarted
        // ★ v286：水平「滑页跟随」不反射 mTargetRect / onTargetPositionChanged —— 弹簧终点一丝不动，
        //   全部由 onUpdate() 每帧叠加 deltaX 承担（原因见类内顶部系数说明）。
        val mOnUpdate = runCatching {
            rectCls.getDeclaredMethod("onUpdate").apply { isAccessible = true }
        }.getOrNull()
        val start = runCatching {
            rectCls.getDeclaredMethod("start", Context::class.java, PointF::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
        val scrollTo = runCatching {
            pagedCls.getDeclaredMethod(
                "scrollTo", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
        }.getOrNull()
        val addListener = runCatching {
            rectCls.getDeclaredMethod("addAnimatorListener", android.animation.Animator.AnimatorListener::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
        if (fCenterX == null || fStarted == null || mOnUpdate == null || start == null ||
            scrollTo == null || addListener == null
        ) {
            HookLog.w(module, TAG, "event=exit_retarget result=missing_reflect")
            return
        }
        runCatching { module.deoptimize(start) }
        runCatching { module.deoptimize(scrollTo) }
        runCatching { module.deoptimize(mOnUpdate) }

        // ④ addAnimatorListener(FloatingIconView)：判定 Dock + 精确捕获页面位移基线。
        //    本调用发生在 factory.setAnimation()（早于 start()），通过 FloatingIconView.mLauncher
        //    → getWorkspace() 拿到工作区实例与动画开始瞬间的 scrollX，避免延迟到首次 scrollTo
        //    才捕获基准导致首帧误差（误差会残留为「终点 X 轴偏移」）。
        //    单值 pending* 供紧随其后的 ③ start() 读取。
        if (iconCls != null && hotseatCls != null) {
            val fOriginal = runCatching {
                iconCls.getDeclaredField("mOriginalIcon").apply { isAccessible = true }
            }.getOrNull()
            val fLauncher = runCatching {
                iconCls.getDeclaredField("mLauncher").apply { isAccessible = true }
            }.getOrNull()
            if (fOriginal != null) {
                runCatching { module.deoptimize(addListener) }
                module.hook(addListener)
                    .setId("exit_retarget_dock_detect")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val listener = chain.args.getOrNull(0)
                        if (iconCls.isInstance(listener)) {
                            pendingDockIcon = runCatching {
                                isDockIcon(fOriginal.get(listener), hotseatCls)
                            }.getOrDefault(false)
                            // 精确捕获动画开始瞬间的 workspace 与 scrollX。
                            pendingPager = null
                            pendingScrollX = null
                            if (fLauncher != null) {
                                runCatching {
                                    val launcher = fLauncher.get(listener)
                                    val getWs = launcher?.javaClass?.getMethod("getWorkspace")
                                    val ws = getWs?.invoke(launcher)
                                    if (ws is android.view.View) {
                                        pendingPager = ws
                                        pendingScrollX = ws.scrollX
                                    }
                                }
                            }
                        }
                        chain.proceed()
                    }
            }
        }

        // ③ start()：登记本次退出动画（proceed 后 mAnimsStarted=true）。
        module.hook(start)
            .setId("exit_retarget_register")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val result = chain.proceed()
                if (readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)) {
                    runCatching {
                        synchronized(activeAnims) {
                            // 清理已自然结束的旧记录，避免累积。
                            val it = activeAnims.iterator()
                            while (it.hasNext()) {
                                val r = it.next()
                                if (!runCatching { fStarted.getBoolean(r.anim) }.getOrDefault(false)) it.remove()
                            }
                            val anim = chain.thisObject
                            val baseX = pendingScrollX
                            // 注意：pager 留空由 scrollTo 延迟捕获（scrollTo.thisObject 未必等于
                            // getWorkspace() 返回值）；仅把精确 scrollX 基线写入 initialScrollX/baseScrollX。
                            activeAnims.add(
                                ActiveAnim(
                                    anim, fCenterX,
                                    baseScrollX = baseX,
                                    initialScrollX = baseX,
                                    initialPager = pendingPager,
                                    isDock = pendingDockIcon,
                                )
                            )
                            HookLog.i(
                                module, TAG,
                                "event=exit_retarget result=registered dock=$pendingDockIcon baseX=$baseX",
                            )
                        }
                    }
                }
                result
            }

        // ① onUpdate()：入口叠加页面位移 → proceed → 还原。弹簧终点/轨迹完全不动。
        module.hook(mOnUpdate)
            .setId("exit_retarget_overlay")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val anim = chain.thisObject
                val rec = synchronized(activeAnims) { activeAnims.firstOrNull { it.anim === anim } }

                // ---- 原滑页 deltaX 叠加（v285/v286 逻辑保持不变）----
                // 冻结仅针对 app_open 标记过的旧动画：正常退出滑页照常跟随。
                val freezeForParallel = rec?.frozenForParallel == true
                val doOverlay = rec != null && !rec.isDock && rec.deltaX != 0f && !freezeForParallel &&
                    readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)
                var cxOverlayOrig: Float? = null
                if (doOverlay) {
                    // ★ v286：每帧渲染即时叠加「完整」页面位移 deltaX（系数 1.0，弹簧轨迹一丝不动）。
                    val overlay = rec!!.deltaX
                    val orig = runCatching { rec.centerXField.getFloat(anim) }.getOrDefault(0f)
                    rec.centerXField.setFloat(anim, orig + overlay)
                    cxOverlayOrig = orig
                }

                try {
                    chain.proceed()
                } finally {
                    if (cxOverlayOrig != null) rec?.centerXField?.setFloat(anim, cxOverlayOrig)
                }
            }

        // ② PagedView.scrollTo()：滑页时只更新 deltaX（渲染叠加的唯一来源），绝不碰弹簧终点。
        module.hook(scrollTo)
            .setId("exit_retarget_on_scroll")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val result = chain.proceed()
                if (readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP) && activeAnims.isNotEmpty()) {
                    val sx = runCatching { (chain.thisObject as android.view.View).scrollX }.getOrNull()
                    if (sx != null) {
                        synchronized(activeAnims) {
                            val it = activeAnims.iterator()
                            while (it.hasNext()) {
                                val r = it.next()
                                // 自然结束 -> 移除记录（强制 end 已被触摸保护吞掉，不会走到这）。
                                if (!runCatching { fStarted.getBoolean(r.anim) }.getOrDefault(false)) {
                                    it.remove()
                                    continue
                                }
                                // 首次滚动确定跟随的 PagedView 容器（延迟捕获，避免误判其它滚动体）。
                                if (r.pager == null) {
                                    r.pager = chain.thisObject
                                    if (r.baseScrollX == null) r.baseScrollX = r.initialScrollX ?: sx
                                }
                                // 只跟随同一工作区容器的滚动，避免其它 PagedView 干扰。
                                if (r.pager !== chain.thisObject) continue
                                val base = r.baseScrollX ?: r.initialScrollX ?: sx
                                // 页面内容随 scrollX 增大而左移 ⇒ 图标应左移 ⇒ deltaX 取负。
                                // ★ v286：这是水平位移的「唯一」来源，onUpdate() 每帧按它做
                                //   完整渲染叠加；弹簧终点 mTargetRect 全程不动，避免落点坐标异常。
                                r.deltaX = -(sx - base).toFloat()
                            }
                        }
                    }
                }
                // ★ v307：淡出阶段的浮动图标注入位移。此阶段弹簧已停，onUpdate 不再叠加，
                //   直接对图标 View 追加 translationX = 基线 + (当前 scrollX - 基线 scrollX)。
                //   与 activeAnims 的 onUpdate 叠加互斥（同一时刻图标只会处于其中一个阶段）。
                if (readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP) && fadeFollowers.isNotEmpty()) {
                    val sx = runCatching { (chain.thisObject as android.view.View).scrollX }.getOrNull()
                    if (sx != null) {
                        synchronized(fadeFollowers) {
                            val it = fadeFollowers.iterator()
                            while (it.hasNext()) {
                                val f = it.next()
                                // 只跟随同一工作区容器（pager 为空或首次命中即认定）。
                                if (f.pager == null) f.pager = chain.thisObject
                                if (f.pager !== chain.thisObject) continue
                                val tx = f.baseTranslationX - (sx - f.baseScrollX).toFloat()
                                runCatching { (f.view as? android.view.View)?.translationX = tx }
                            }
                        }
                    }
                }
                result
            }
        HookLog.i(module, TAG, "event=exit_retarget result=ok")
    }

    /**
     * 判断退出图标是否位于 Dock（Hotseat）。★ v313 双判据，任一命中即为 Dock：
     * ① 数据信号（最可靠）：View.getTag() → ItemInfo.container == CONTAINER_HOTSEAT(-101)。
     *    与 View 的 attach 状态 / parent 链无关 —— 修复 fade 阶段图标被 ViewCache detach、
     *    parent 链断裂导致只靠 parent 链判定失效（"改版没修好"）的根因。
     * ② parent 链兜底：向上遍历出现 Hotseat 实例（兼容 tag 非 ItemInfo / 字段名被 R8 改的情形）。
     */
    private fun isDockIcon(originalIcon: Any?, hotseatCls: Class<*>?): Boolean {
        if (originalIcon == null) return false
        // ① 数据信号：getTag() → ItemInfo.container
        val tag = runCatching { (originalIcon as? android.view.View)?.tag }.getOrNull()
        if (tag != null) {
            val container = runCatching {
                val f = tag.javaClass.getField("container").apply { isAccessible = true }
                f.getInt(tag)
            }.getOrNull()
            if (container == CONTAINER_HOTSEAT) return true
        }
        // ② parent 链兜底
        if (hotseatCls == null) return false
        var cur: Any? = originalIcon
        repeat(12) {
            if (cur == null) return false
            if (hotseatCls.isInstance(cur)) return true
            cur = runCatching { (cur as? android.view.View)?.parent }.getOrDefault(null)
        }
        return false
    }

    // ==================================================================
    // 图标保护：FloatingIconView.fastFinish()
    //
    // 反编译实证：v273 只保护了窗口（RectFSpringAnim.end/cancel），但「图标」是另一条独立动画链：
    //   触摸 DOWN → ListenerView.onControllerInterceptTouchEvent → handleClose(false)
    //     → mCloseListener.run()（= FloatingIconView$$ExternalSyntheticLambda1）
    //     → FloatingIconView.fastFinish()
    //     → mEndRunnable.run() / mFadeAnimatorSet.end() → finish() → removeView + recycle
    // 这正是「窗口动画生效了，但图标还是被强制销毁」的根因。
    //
    // fastFinish() 仅用于中断/快进，不参与自然完成（自然完成走 onAnimationEnd → mEndRunnable），
    // 故开关开启时抑制它对已登记的退出动画图标是安全的：图标随 RectFSpringAnim 自然播完后
    // 由 onAnimationEnd 正常收尾回收。
    //
    // 精确性：只抑制 activeIcons 中登记过的实例。登记点为 setOnTargetChangeListener()
    // （exit 动画 setAnimation 时才会对 FloatingIconView 调用），移除点为 onAnimationEnd；
    // 避免误伤从桌面启动应用等普通场景的 FloatingIconView。
    // ==================================================================
    private fun installIconKeep(module: XposedModule, cl: ClassLoader) {
        val iconCls = runCatching { cl.loadClass(CLS_FLOATING_ICON) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=exit_icon_keep result=missing_class")
            return
        }

        // ① 登记点：setOnTargetChangeListener(Runnable)。exit 动画 setAnimation 时调用，
        //    此时把 thisObject 记入 activeIcons（仅这一次调用的图标属于退出动画）。
        val setTarget = runCatching {
            iconCls.getDeclaredMethod("setOnTargetChangeListener", Runnable::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
        if (setTarget != null) {
            runCatching { module.deoptimize(setTarget) }
            module.hook(setTarget)
                .setId("exit_icon_keep_register")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val r = chain.proceed()
                    activeIcons.add(chain.thisObject)
                    r
                }
        }

        // ② 移除点：onAnimationEnd(Animator)。自然完成后回收，防止 activeIcons 累积/误抑制。
        val onEnd = runCatching {
            iconCls.getDeclaredMethod("onAnimationEnd", android.animation.Animator::class.java)
                .apply { isAccessible = true }
        }.getOrNull()
        if (onEnd != null) {
            runCatching { module.deoptimize(onEnd) }
            module.hook(onEnd)
                .setId("exit_icon_keep_unregister")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val icon = chain.thisObject
                    activeIcons.remove(icon)
                    // ★ v307：fade 动画结束（图标被回收）时同步移除淡出跟随登记。
                    synchronized(fadeFollowers) {
                        fadeFollowers.removeAll { it.view === icon }
                    }
                    chain.proceed()
                }
        }

        // ③ fastFinish()：仅对登记过的图标 + 开关开启 + 非强制销毁时抑制。
        val fastFinish = runCatching {
            iconCls.getDeclaredMethod("fastFinish").apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=exit_icon_keep result=missing_fast_finish")
            return
        }
        runCatching { module.deoptimize(fastFinish) }
        fastFinishMethodRef = fastFinish
        module.hook(fastFinish)
            .setId("exit_icon_keep_fast_finish")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (forceDestroying.get() != true &&
                    readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP) &&
                    activeIcons.contains(chain.thisObject)
                ) {
                    HookLog.i(module, TAG, "event=exit_icon_keep result=suppressed_fast_finish")
                    // 不 proceed：图标不被 end 淡出/回收，继续随窗口弹簧自然运动。
                    null
                } else {
                    chain.proceed()
                }
            }
        HookLog.i(module, TAG, "event=exit_icon_keep result=ok")
    }

    // ==================================================================
    // 必须销毁机制：打开新应用 / 划出应用抽屉 / 进入最近任务时，主动销毁正在播放的退出动画
    //
    // 需求：开关开启时触摸/滑页不再打断退出动画，但真正的「使用者去做别的事」（启动应用、
    // 划出抽屉、进入最近任务）必须让出资源并销毁动画，否则旧动画会与新的界面转场叠加冲突。
    // 使用者补充「如果 rom 里有该链路，那就忽略不计」——即这些入口若 ROM 自己已处理则不必强加，
    // 但这里主动销毁是幂等且无害的（动画已结束时 end()/fastFinish() 内部 mAnimsStarted 守卫会跳过）。
    //
    // 三个必须放行的操作：
    //   ① 打开应用   —— Launcher.startActivitySafely/Auth(View,Intent,ItemInfo,String)Z
    //   ② 上滑抽屉   —— StateManager.goToState(LauncherState.ALL_APPS, ...)
    //   ③ 最近任务   —— StateManager.goToState(LauncherState.OVERVIEW, ...)
    //
    // ★ v276 修复「②③ 未销毁」：旧版只 hook 私有终端 goToState(BaseState,Z,J,Runnable)，
    //   该 private 方法在 R8 下极可能被重命名 → getDeclaredMethod 返回 null → 状态 hook 静默失效；
    //   且漏检 OVERVIEW。本版改为 hook StateManager 全部 goToState 重载（public 因被外部调用
    //   保留方法名），逐个检查 args[0] 是否命中 ALL_APPS / OVERVIEW / OVERVIEW_PEEK / QUICK_SWITCH。
    //   任一重载命中即销毁，多重载覆盖互为冗余，避免单点失效。
    //
    // 做法：设置 forceDestroying 旁路标记 → 反射调用真实 RectFSpringAnim.end() 与
    // FloatingIconView.fastFinish()（此时上面的抑制 hook 因旁路标记放行）→ 复位标记。
    // ==================================================================
    private fun installForceDestroy(module: XposedModule, cl: ClassLoader) {
        val launcherCls = runCatching { cl.loadClass(CLS_LAUNCHER) }.getOrNull()
        val managerCls = runCatching { cl.loadClass(CLS_STATE_MANAGER) }.getOrNull()
        val stateCls = runCatching { cl.loadClass(CLS_LAUNCHER_STATE) }.getOrNull()
        val baseStateCls = runCatching { cl.loadClass(CLS_BASE_STATE) }.getOrNull()
        val swipeCls = runCatching { cl.loadClass(CLS_SWIPE_HANDLER_V2) }.getOrNull()

        // v277：复用 ROM 自带的新手势打断链路 onConsumerAboutToBeSwitched()。
        //   只在 Quickstep 输入消费者切换时调用（从应用上滑进入最近任务等）；「桌面内滑页」是
        //   同一手势 MOVE、不切换 consumer，不触发本方法。注意「从桌面划出抽屉」是 Launcher
        //   内部手势、不走本链路 —— 由下方 v278 的 onDragStart hook 兜底。命中即主动销毁。
        if (swipeCls != null) {
            val onSwitched = runCatching {
                swipeCls.getDeclaredMethod("onConsumerAboutToBeSwitched").apply { isAccessible = true }
            }.getOrNull()
            if (onSwitched != null) {
                runCatching { module.deoptimize(onSwitched) }
                module.hook(onSwitched)
                    .setId("exit_force_gesture_switch")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        forceDestroyActive(module, tag = "gesture_switch")
                        chain.proceed()
                    }
                HookLog.i(module, TAG, "event=exit_force_destroy result=gesture_hook_ok")
            }
        }

        // ★ v278 核心（修复抽屉未打断）：hook Launcher 内部状态切换手势的 onDragStart()。
        //   抽屉=AllAppsSwipeController、最近任务=OverviewSwipeController 均继承此类；手势一开始就调用。
        //   桌面内滑页由 PagedView 处理、不走此类 ⇒ 天然区分「必须打断」与「滑页放行」。
        //   比较 v277 的 onConsumerAboutToBeSwitched：那条链只在 Quickstep 的 consumer 切换时触发，
        //   而「从桌面划出抽屉」用的是 DeviceDownLatchesConsumer（无 swipe handler），故 v277 漏掉抽屉。
        val stateTouchCls = runCatching { cl.loadClass(CLS_STATE_TOUCH) }.getOrNull()
        if (stateTouchCls != null) {
            val onDragStart = runCatching {
                stateTouchCls.getDeclaredMethod("onDragStart", java.lang.Boolean.TYPE, java.lang.Float.TYPE)
                    .apply { isAccessible = true }
            }.getOrNull()
            if (onDragStart != null) {
                runCatching { module.deoptimize(onDragStart) }
                module.hook(onDragStart)
                    .setId("exit_force_state_gesture_start")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        forceDestroyActive(module, tag = "state_gesture_start")
                        chain.proceed()
                    }
                HookLog.i(module, TAG, "event=exit_force_destroy result=state_touch_hook_ok")
            } else {
                HookLog.w(module, TAG, "event=exit_force_destroy result=state_touch_onDragStart_missing")
            }
        } else {
            HookLog.w(module, TAG, "event=exit_force_destroy result=state_touch_class_missing")
        }

        if (launcherCls == null || managerCls == null || stateCls == null || baseStateCls == null) {
            HookLog.w(module, TAG, "event=exit_force_destroy result=missing_class (state hooks skipped)")
            return
        }

        // 反射拿需要销毁的静态状态实例（单例，按对象身份比较）。
        // 抽屉=ALL_APPS；最近任务=OVERVIEW/OVERVIEW_PEEK/QUICK_SWITCH（覆盖上滑悬停/速切等入口）。
        val destroyStates = listOf("ALL_APPS", "OVERVIEW", "OVERVIEW_PEEK", "QUICK_SWITCH")
            .mapNotNull { name ->
                runCatching {
                    stateCls.getDeclaredField(name).apply { isAccessible = true }.get(null)
                }.getOrNull()
            }
        HookLog.i(module, TAG, "event=exit_force_destroy result=states count=${destroyStates.size}")

        // ① 打开新应用：startActivitySafely / startActivitySafelyAuth(...)。
        //    按名称 + 参数个数(4) + 返回类型匹配，避免 Class.forName 精确签名在加固/R8 下失配。
        val startMethods = launcherCls.declaredMethods.filter { m ->
            (m.name == "startActivitySafely" || m.name == "startActivitySafelyAuth") &&
                m.parameterCount == 4
        }
        for (startSafe in startMethods) {
            runCatching {
                startSafe.isAccessible = true
                module.deoptimize(startSafe)
            }
            module.hook(startSafe)
                .setId("exit_force_destroy_app_open_${startSafe.name}")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    // ★ v285：proceed 之前先标记旧退出动画为「并行冻结」并清理位移状态，
                    //   确保 proceed 内部新启动动画读取到旧图标的 view 真实位置（避免错位）。
                    //   未开启并行动画 / 无旧退出动画时此调用为空操作，不影响普通开应用。
                    markParallelBeforeLaunch(module)
                    // proceed 之后再销毁，确保启动流程已确立（避免误判启动失败的情况）。
                    val r = chain.proceed()
                    forceDestroyActive(module, tag = "app_open")
                    r
                }
        }

        // ② ③ 抽屉 / 最近任务：hook StateManager 全部 goToState 重载。
        //    public 重载因被外部代码调用而保留方法名；同时兜底私有终端（若未被重命名）。
        //    每个重载检查 args[0]（目标状态）是否命中 destroyStates。
        if (destroyStates.isNotEmpty()) {
            val goToStateMethods = managerCls.declaredMethods.filter { m ->
                m.name == "goToState" && m.parameterCount >= 1 &&
                    runCatching { baseStateCls.isAssignableFrom(m.parameterTypes[0]) }.getOrDefault(false)
            }
            for ((idx, goToState) in goToStateMethods.withIndex()) {
                runCatching {
                    goToState.isAccessible = true
                    module.deoptimize(goToState)
                }
                module.hook(goToState)
                    .setId("exit_force_state_${goToState.parameterCount}_$idx")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val target = chain.args.getOrNull(0)
                        if (target != null && destroyStates.any { it === target }) {
                            forceDestroyActive(module, tag = "state_goToState")
                        }
                        chain.proceed()
                    }
            }
            HookLog.i(module, TAG, "event=exit_force_destroy result=state_hooks count=${goToStateMethods.size}")

            // 兜底：StateManager.setState(state, ...) —— 部分 ROM 直接 setState 而不经 goToState。
            val setStateMethods = managerCls.declaredMethods.filter { m ->
                m.name == "setState" && m.parameterCount >= 1 &&
                    runCatching { baseStateCls.isAssignableFrom(m.parameterTypes[0]) }.getOrDefault(false)
            }
            for ((idx, setState) in setStateMethods.withIndex()) {
                runCatching {
                    setState.isAccessible = true
                    module.deoptimize(setState)
                }
                module.hook(setState)
                    .setId("exit_force_setstate_${setState.parameterCount}_$idx")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val target = chain.args.getOrNull(0)
                        if (target != null && destroyStates.any { it === target }) {
                            forceDestroyActive(module, tag = "state_setState")
                        }
                        chain.proceed()
                    }
            }
        }
        HookLog.i(module, TAG, "event=exit_force_destroy result=ok")
    }

    /**
     * ★ v285/v286：在「点桌面图标打开新应用」的 startActivitySafely chain.proceed() **之前** 调用。
     * 仅当「触摸不打断退出动画」+「图标并行动画」两个开关都开启时，把当时存活的所有旧退出动画
     * 标记为 frozenForParallel（逐动画冻结）并清零 deltaX —— 使旧图标渲染回到 view 真实位置，
     * 确保 proceed 内部新启动动画读取到真实位置，避免「主屏图标错位 / 新窗口沿用旧退出位置」。
     * ★ v286：不再有「弹簧终点偏移」需要调整（水平位移全部是 onUpdate 渲染叠加），故删去
     *   v285 的 tr.offset 调整逻辑；Dock 记录恒无偏移，只需打标记。
     *
     * <p>必须在 proceed 之前执行：新启动动画的位置读取（getFloatingIconView / matchPositionOf）
     * 发生在 proceed 内部；若推迟到 proceed 之后（v283 旧做法）则读取时 deltaX 仍叠加着。
     * 逐动画标记而非全局开关，保证「无 app_open 的正常退出滑页」图标照常跟随位移。
     */
    private fun markParallelBeforeLaunch(module: XposedModule) {
        if (!readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)) return
        if (!readBool(module, NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM)) return
        synchronized(activeAnims) {
            for (r in activeAnims) {
                r.frozenForParallel = true
                r.deltaX = 0f
            }
        }
        HookLog.i(module, TAG, "event=exit_parallel_mark result=ok anims=${activeAnims.size}")
    }

    /** 主动销毁所有正在播放的退出动画（窗口 + 图标），绕过抑制。可重复调用（幂等）。 */
    private fun forceDestroyActive(module: XposedModule, tag: String) {
        if (!readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)) return

        // ★「图标并行动画」子开关：仅对「点击桌面图标打开新应用」这一条链路放行 ——
        //   app_open 由 4 参 startActivitySafely/Auth hook 触发，专指使用者点图标启动应用。
        //   开启后跳过本次强制销毁，让旧退出动画与新应用启动动画并行播放（实验性）。
        //   其余入口（抽屉 ALL_APPS、最近任务 OVERVIEW、手势切换/拖拽起始）不在此范围内，
        //   仍照常强制销毁 —— 避免与桌面状态切换产生叠加冲突。
        //   ★ v285：位移冻结 + 状态清理已前移到 markParallelBeforeLaunch（proceed 之前），
        //     此处仅负责「跳过销毁」，不再重复清理。
        if (tag == "app_open" && readBool(module, NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM)) {
            HookLog.i(module, TAG, "event=exit_force_destroy result=skipped_parallel tag=$tag")
            return
        }

        if (activeAnims.isEmpty() && activeIcons.isEmpty()) return

        forceDestroying.set(true)
        try {
            // ★ 快照但不先清空：end() 内部 skipToEnd 会触发最后一次 onUpdate()，
            //   该帧必须仍能在 activeAnims 找到记录以叠加 deltaX，否则图标会跳回「未叠加页面
            //   位移的原始弹簧终点」，与真实（已随页面移动的）图标位置产生 X 轴偏移。
            //   故清空延后到 end()/fastFinish() 全部完成之后。
            val snapAnims: List<ActiveAnim>
            val snapIcons: List<Any>
            synchronized(activeAnims) { snapAnims = activeAnims.toList() }
            synchronized(activeIcons) { snapIcons = activeIcons.toList() }

            val end = endMethodRef
            if (end != null) {
                for (rec in snapAnims) runCatching { end.invoke(rec.anim) }
            }
            val fast = fastFinishMethodRef
            if (fast != null) {
                for (icon in snapIcons) runCatching { fast.invoke(icon) }
            }

            // end()/fastFinish() 完成后再清空登记：
            // 此时弹簧已 skipToEnd，onUpdate 因 isEnded() 直接返回，deltaX 叠加与否都不再影响画面，
            // 但最后一帧已正确落在「页面位移 + 弹簧终点」上，图标相对终点无偏移。
            synchronized(activeAnims) { activeAnims.clear() }
            synchronized(activeIcons) { activeIcons.clear() }

            HookLog.i(
                module, TAG,
                "event=exit_force_destroy result=ok trigger=$tag anims=${snapAnims.size} icons=${snapIcons.size}",
            )
        } catch (t: Throwable) {
            HookLog.e(module, TAG, "event=exit_force_destroy result=fail trigger=$tag err=$t")
            // 异常路径也要清空，避免残留记录污染下一次退出动画。
            synchronized(activeAnims) { activeAnims.clear() }
            synchronized(activeIcons) { activeIcons.clear() }
        } finally {
            forceDestroying.set(false)
        }
    }

    // ==================================================================
    // 图标并行动画 · 图标层上移/下沉动画放行
    //
    // 反编译实证（QuickstepAppTransitionManagerImpl / StateManager）：
    //   · 应用启动/退出时，整个图标层（当前页 ShortcutAndWidgetContainer / Hotseat /
    //     search_container）的 TRANSLATION_Y 由 getLauncherContentAnimator() 用
    //     ObjectAnimator 驱动，显式不设时长 → 系统默认 ~300ms。
    //   · 退出侧的位移是弹簧「进度驱动」（SpringAnimationRunner.onUpdate → setPlayFraction
    //     → createAnimationToNewWorkspace(NORMAL) → WorkspaceStateTransitionAnimation 写
    //     VIEW_TRANSLATE_Y）；它挂在 StateManager.mConfig.currentAnimation 上。
    //   · 并行动画（点图标开新应用）时，composeIconLaunchAnimator 调
    //     StateManager.setCurrentAnimation(AnimatorSet, Animator[])，该方法内部先
    //     cancelAnimation()（mConfig.reset() 会 cancel 掉正在播的图标层时间动画），
    //     再 reapplyState() → 若 currentAnimation 已被 reset 为 null，则遍历
    //     stateHandlers.setState() 把图标层瞬间归位 → 上移/下沉动画被打断、跳变。
    //
    // 修复：并行激活时，hook setCurrentAnimation 置标记；hook cancelAnimation() 在该
    //   标记下吞掉 cancel（不 proceed）——正在播的图标层时间动画得以按系统默认时长
    //   完整播完，且因 currentAnimation 不再被 reset 为 null，随后的 reapplyState()
    //   会自动跳过 stateHandlers.setState() 归位（smali cond_3），图标层保留当前值，
    //   launch 的 getLauncherContentAnimator 动画从当前位置平滑接续。
    //   比直接吞 reapplyState 更安全：不触碰全局状态机的 setState。
    //   非并行 / 非 launch 触发时一律放行，避免影响正常状态切换。
    // ==================================================================
    private fun installIconLayerKeep(module: XposedModule, cl: ClassLoader) {
        val managerCls = runCatching { cl.loadClass(CLS_STATE_MANAGER) }.getOrNull()
        if (managerCls == null) {
            HookLog.w(module, TAG, "event=icon_layer_keep result=manager_class_missing")
            return
        }

        // setCurrentAnimation(AnimatorSet, Animator[]) —— varargs 重载，launch 走这个。
        // 只在该线程标记「本次 launch 调 setCurrentAnimation」，供 reapplyState 判定。
        val setCurrent = runCatching {
            managerCls.declaredMethods.first { m ->
                m.name == "setCurrentAnimation" && m.parameterCount == 2 &&
                    m.parameterTypes[1].isArray
            }.apply { isAccessible = true }
        }.getOrNull()
        if (setCurrent != null) {
            runCatching { module.deoptimize(setCurrent) }
            module.hook(setCurrent)
                .setId("exit_icon_layer_launch_mark")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val parallel = isParallelActive(module)
                    inLaunchSetCurrentAnimation.set(parallel)
                    try {
                        chain.proceed()
                    } finally {
                        inLaunchSetCurrentAnimation.set(false)
                    }
                }
        }

        // cancelAnimation() —— setCurrentAnimation 内部第一行调用，mConfig.reset() 会 cancel
        // 掉正在播的图标层时间动画。仅当上面标记置位（launch 且并行激活）时吞掉 cancel，
        // 让时间动画按系统默认时长播完；随后 reapplyState 因 currentAnimation 非空自动跳过归位。
        val cancelAnim = runCatching {
            managerCls.getDeclaredMethod("cancelAnimation").apply { isAccessible = true }
        }.getOrNull()
        if (cancelAnim == null) {
            HookLog.w(module, TAG, "event=icon_layer_keep result=cancel_missing")
            return
        }
        runCatching { module.deoptimize(cancelAnim) }
        module.hook(cancelAnim)
            .setId("exit_icon_layer_cancel_guard")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (inLaunchSetCurrentAnimation.get() == true && isParallelActive(module)) {
                    HookLog.i(module, TAG, "event=icon_layer_keep result=cancel_skipped")
                    // 不 proceed：保住正在播的图标层时间动画，不被 reset cancel。
                    null
                } else {
                    chain.proceed()
                }
            }
        HookLog.i(module, TAG, "event=icon_layer_keep result=ok")
    }

    // ==================================================================
    // ★ v307：退出图标「落点后淡出 / 桌面图标淡入」阶段跟随桌面滑页
    //
    // 反编译实证（FloatingIconView）：
    //   · 退出图标飞到落点后，窗口 RectFSpringAnim 结束 → onUpdate 停更 → 图标位置冻结
    //     （translationX 由最后一次 update() 的 rect 决定，此后不再变化）；
    //   · 随后 createFadeAnimation(View, DragLayer) 启动 200ms 淡出动画（只动 ALPHA，不动位置），
    //     同时桌面真实图标 alpha 0→1 淡入。这段时间内若使用者横滑桌面，图标不会跟随。
    //   · fade 期间的位置来源只有 View.translationX；没有弹簧、没有 onUpdate。
    //
    // 做法（门控 KEY_EXIT_ANIM_TOUCH_KEEP，与「触摸不打断退出动画」绑定）：
    //   ① hook createFadeAnimation：proceed 后登记图标 View + 当时 translationX 基线 +
    //      workspace.scrollX 基线（供 deltaX 计算）。
    //   ② PagedView.scrollTo hook 中（见 installRetarget）对这些图标直接 setTranslationX
    //      = 基线 + (当前 scrollX - 基线 scrollX)，即跟随页面位移。
    //   ③ onAnimationEnd(fade 结束 / 图标回收) 时移除登记（见 installIconKeep）。
    //
    // 与弹簧阶段 activeAnims 的 onUpdate 叠加互斥：同一图标在弹簧期走 onUpdate 叠加，
    // 弹簧结束后才进入 fade 登记，二者不会重叠叠加。
    //
    // ★ v312 范围限定：仅 workspace 容器下的图标在淡出阶段注入滑页跟随；Dock（Hotseat）
    //   图标固定在屏幕底部、不随工作区页面滑动，登记后不动。判定复用 installRetarget 同源的
    //   isDockIcon()（mOriginalIcon 向上找 Hotseat）。反射拿不到字段/类时按非 Dock 放行，
    //   保证 workspace 图标的跟随不失效。
    // ==================================================================
    private fun installFadeFollow(module: XposedModule, cl: ClassLoader) {
        val iconCls = runCatching { cl.loadClass(CLS_FLOATING_ICON) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=fade_follow result=missing_icon_class")
            return
        }
        // createFadeAnimation(View, DragLayer)：按名字 + 参数个数匹配，规避 R8/类型加载差异。
        val createFade = runCatching {
            iconCls.declaredMethods.first { m ->
                m.name == "createFadeAnimation" && m.parameterCount == 2
            }.apply { isAccessible = true }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=fade_follow result=missing_create_fade")
            return
        }
        // mLauncher：用于取 workspace.scrollX 基线。
        val fLauncher = runCatching {
            iconCls.getDeclaredField("mLauncher").apply { isAccessible = true }
        }.getOrNull()
        // ★ v312：Dock 判定所需——mOriginalIcon（FloatingIconView 的原图标 View）+ Hotseat 类。
        //   与 installRetarget 的 addAnimatorListener 判定同源，复用 isDockIcon()。
        val fOriginal = runCatching {
            iconCls.getDeclaredField("mOriginalIcon").apply { isAccessible = true }
        }.getOrNull()
        val hotseatCls = runCatching { cl.loadClass(CLS_HOTSEAT) }.getOrNull()
        runCatching { module.deoptimize(createFade) }

        module.hook(createFade)
            .setId("exit_fade_follow_register")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val result = chain.proceed()
                if (readBool(module, NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP)) {
                    runCatching {
                        // ★ v313：仅 workspace 图标登记跟随；Dock（Hotseat）图标不注入滑页位移。
                        // 反编译实证 createFadeAnimation(View target, DragLayer)：
                        //   args[0] 才是 fade 阶段真正淡入的目标桌面图标（BubbleTextView/…），
                        //   mOriginalIcon 是 getFirstMatchForAppClose 找到的源图标（通常同一 View）。
                        // 双对象判定：任一被判为 Dock 即跳过，杜绝单对象判定失效导致 dock 图标被施加位移。
                        // 注意：不再要求 fOriginal/hotseatCls 同时非空才判定 —— 反射缺失时仍可用
                        //   args[0] 的 ItemInfo.container 数据信号判定，切实修复"没修好"。
                        val fadeTarget = chain.args.getOrNull(0)
                        val dockByTarget = fadeTarget != null && isDockIcon(fadeTarget, hotseatCls)
                        val dockByOriginal = fOriginal != null &&
                            isDockIcon(runCatching { fOriginal.get(chain.thisObject) }.getOrNull(), hotseatCls)
                        if (dockByTarget || dockByOriginal) {
                            HookLog.i(
                                module, TAG,
                                "event=fade_follow result=skip_dock target=$dockByTarget original=$dockByOriginal",
                            )
                            return@runCatching
                        }
                        val view = chain.thisObject as? android.view.View ?: return@runCatching
                        val baseTx = view.translationX
                        // workspace.scrollX 基线：mLauncher → getWorkspace() → View.scrollX。
                        var baseSx = 0
                        var pager: Any? = null
                        if (fLauncher != null) {
                            val launcher = fLauncher.get(chain.thisObject)
                            val ws = runCatching {
                                launcher?.javaClass?.getMethod("getWorkspace")?.invoke(launcher)
                            }.getOrNull()
                            if (ws is android.view.View) {
                                baseSx = ws.scrollX
                                pager = ws
                            }
                        }
                        synchronized(fadeFollowers) {
                            // 同一图标重复登记时先清旧记录（幂等）。
                            fadeFollowers.removeAll { it.view === chain.thisObject }
                            fadeFollowers.add(FadeFollow(chain.thisObject, baseSx, baseTx, pager))
                        }
                        HookLog.i(module, TAG, "event=fade_follow result=registered baseSx=$baseSx baseTx=$baseTx")
                    }
                }
                result
            }
        HookLog.i(module, TAG, "event=fade_follow result=ok")
    }
}

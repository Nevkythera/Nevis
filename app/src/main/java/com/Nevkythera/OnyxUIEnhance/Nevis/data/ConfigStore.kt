package com.Nevkythera.OnyxUIEnhance.Nevis.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.Nevkythera.OnyxUIEnhance.Nevis.QSLiquidGlassLook
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FineCurve

/**
 * 顶栏/底栏布局模式的**进程级镜像**：true = 紧凑小屏布局（Nevis 原有 BarMetrics，默认），
 * false = 标准 Material3（严格对齐 CSE）。
 *
 * 为什么不放进 [ConfigStore]：AppTopBar / NevisPage / BottomBar 这类 widget 被
 * 十几个 Activity 复用且没有 config 参数；统一读这个 Compose 状态即可让任意
 * 页面在拨动开关后立刻重组，不必逐层传参。[ConfigStore] 构造/setter 负责同步。
 */
object BarLayoutRuntime {
    /** 紧凑布局开关：true（默认）= 紧凑小屏档；false = 标准 Material3 档。 */
    val useCompact = mutableStateOf(true)

    /**
     * 「显示返回顶部 FAB」开关（默认开）。
     * 与 [useCompact] 同理：NevisPage 这类 widget 被十几个 Activity 复用且无 config
     * 参数，FAB 显隐统一读这个进程级 Compose 状态，拨动开关后立刻重组。
     */
    val showBackToTopFab = mutableStateOf(true)

    /**
     * 当前页面是否有「任一 FAB 实际可见」（返回顶部 / 编辑应用撤销 / 私有停止）。
     * 由 [com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage] 实时上报，
     * [com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToastOverlay] 读取它决定 toast
     * 贴在左下角（无 FAB，8dp）还是上移到 FAB 之上（88dp），并用动画连贯位移。
     */
    val fabVisible = mutableStateOf(false)
}

/**
 * 主题色预设的**进程级镜像**（与 [BarLayoutRuntime] 同理）。
 *
 * 双主题单 Activity 架构下，主页 / 设定页 / 各二级页各自 `new ConfigStore(...)`，
 * 若把主题色状态放成实例字段，设定页改了只更新它自己那个实例，主页等仍是旧快照，
 * 必须整机重建（Activity recreate）才同步。这里把状态提升为进程级单例，所有
 * ConfigStore 实例共享同一个 [MutableState]：任一处 `setThemeColorPreset` 写入后，
 * 所有页面的 [com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisTheme] 立即重组同步。
 */
object ThemeColorRuntime {
    val preset = mutableStateOf(NevisConfig.THEME_COLOR_PRESET_FOLLOW_SYSTEM)
}

/**
 * 主题计算输入的**进程级镜像**（与 [ThemeColorRuntime] 同理）。
 *
 * 单 Activity + Navigation3 下，主页 / 设定页 / 各二级页各自 `new ConfigStore(...)`。
 * [com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisTheme] 依赖这些输入重算色板：
 * 深浅模式、动态色总开关、调色风格、色规范、AMOLED、取色来源、自定义种子。
 * 若放成实例字段，设定页改了只更新它自己那个 ConfigStore，其余页面的 ConfigStore
 * 仍是旧快照 → 必须整机重建（Activity recreate / 重启应用）才同步。
 *
 * 这里把状态提升为进程级单例，所有 ConfigStore 实例共用同一 [MutableState]：
 * 任一页 setter 写入后，所有存活页面的 NevisTheme 立即重组同步，无需重启。
 *
 * 注意：这些键都不在 [NevisConfig.SCOPE_TAGS] 中，setter 走 committed 直接落盘，
 * 不走 pending 门控，因此写镜像即可即时生效。
 */
object ThemeConfigRuntime {
    val dynamicColor = mutableStateOf(true)
    val seedSource = mutableStateOf(NevisConfig.SEED_SOURCE_ROM)
    val paletteStyle = mutableStateOf(NevisConfig.PALETTE_STYLE_TONAL_SPOT)
    val colorSpec = mutableStateOf(NevisConfig.COLOR_SPEC_2026)
    val customSeed = mutableStateOf(NevisConfig.DEFAULT_SEED)
    val forceAmoled = mutableStateOf(false)
    val themeMode = mutableStateOf(NevisConfig.THEME_FOLLOW_SYSTEM)
    /** 应用内显示大小倍率。NevisScaffold / MainScreen 据此缩放 density，同样需跨页即时同步。 */
    val displayScale = mutableStateOf(NevisConfig.DISPLAY_SCALE_DEFAULT)
}

/**
 * COUI 按压动效的**进程级镜像**（与 [ThemeColorRuntime] 同理）。
 *
 * 开关「MD Ripple 按压动效」：
 *  - false（默认）= 使用 COUI 原生按压反馈（COUIIndication 状态层，对齐 ColorOS 17）；
 *  - true = 使用 MD3/Android ripple（当前实现）。
 * 仅 COUI 主题下生效；M3E 主题恒用 ripple，不受本开关影响。
 *
 * 提升为进程级单例，确保设定页拨动后，所有存活页面的 [NevisTheme] 立即重组同步，
 * 无需整机重建（单 Activity + retainCoveredLayers 下被覆盖页不会重新组合）。
 */
object CouiRippleRuntime {
    val useMdRipple = mutableStateOf(false)
}

/**
 * Nevis 配置模型（第一阶段：只放「界面 / 取色 / 应用自身」相关项）。
 *
 * 与 CSE 的 `CseConfig`（60+ 项、852 行）不同，这里从一开始就按**新模块的形态**重排：
 * 只保留真正需要的字段，并预留「热重载门控」要用的字段位。后续每加一个功能，
 * 就在本类加字段 + 在 [SCOPE_TAGS] 里声明它影响哪些作用域。
 *
 * ## ★ 双区存储（热重载门控的核心，见 docs/热重载门控设计.md）
 *
 * 本类目前只提供**一区**（`nevis_prefs` = 已生效配置）。
 * 门控落地后会再加一区 `nevis_pending`：
 *  - 改动配置 → 写 pending，**不写** committed；
 *  - 点「热重载作用域」/「重启作用域」→ 列出受影响作用域 → 确认 →
 *    pending 合并进 committed（写本地 + 推远程）→ 触发框架热重载或进程重启。
 *
 * @param masterSwitch 模块总开关：所有 hook 执行前必须先校验它为 true。
 * @param dynamicColor 应用内莫奈取色总开关（关 = 用 MD3E 基线配色）。
 * @param seedSource 取色来源（见常量）：跟随 ROM 移植取色器 / 应用内壁纸取色 / 自定义。
 * @param paletteStyle 调色风格（material-kolor 的 PaletteStyle 序号）。
 * @param colorSpec 色规范（SPEC_2021 / SPEC_2025 / **SPEC_2026**）。
 * @param customSeed 自定义种子色（ARGB）。
 * @param themeColorPreset 主题色预设（搬自 NevaX，见 ThemeColorPreset）：COUI蓝 / 各莫奈色 / 跟随系统。
 *   与调色风格/色规范正交；默认跟随系统保持既有观感。
 * @param forceAmoled 深色模式下把背景压到纯黑（AMOLED）。
 * @param themeMode 应用内深浅色模式：跟随系统 / 浅色 / 深色。
 * @param showLauncherIcon 是否显示桌面图标。
 * @param displayScale 应用内显示大小倍率（[DISPLAY_SCALE_MIN] ~ [DISPLAY_SCALE_MAX]，默认 1.0）。
 *   同时作用于 dp 与 sp，只影响本应用界面，与系统「显示大小」设置无关。
 * @param compactLayout 顶栏/底栏布局：true=紧凑小屏布局（默认），false=标准 Material3（对齐 CSE）。
 * @param showBackToTopFab 是否在二级页显示「返回顶部」FAB（默认开）。
 */
class NevisConfig {
    var masterSwitch: Boolean = true
    var dynamicColor: Boolean = true
    var seedSource: Int = SEED_SOURCE_ROM
    var paletteStyle: Int = PALETTE_STYLE_TONAL_SPOT
    var colorSpec: Int = COLOR_SPEC_2026
    var customSeed: Int = DEFAULT_SEED
    /** 主题色预设（ordinal，见 ui.m3e.theme.ThemeColorPreset）。 */
    var themeColorPreset: Int = THEME_COLOR_PRESET_FOLLOW_SYSTEM
    var forceAmoled: Boolean = false
    var themeMode: Int = THEME_FOLLOW_SYSTEM
    /** 双主题 UI 风格：0=M3E（默认），1=COUI 17（对齐 NevaX）。 */
    var uiTheme: Int = UI_THEME_M3E
    /**
     * COUI 主题按压动效：false（默认）= COUI 原生按压反馈（COUIIndication 状态层）；
     * true = MD3/Android ripple。仅 COUI 下生效，M3E 恒用 ripple。纯 UI 即时生效。
     */
    var couiMdRipple: Boolean = false
    var showLauncherIcon: Boolean = true
    var displayScale: Float = DISPLAY_SCALE_DEFAULT
    var compactLayout: Boolean = true
    var showBackToTopFab: Boolean = true
    /**
     * 修复 QS（快速设置）面板上滑退出动画：该 ROM 在分离式控制中心下，
     * 上滑收起 QS 松手后面板会复位并重新播放一遍退出动画。开启后拦截重复的
     * collapse 触发，使退出动画只播放一次。作用于 SystemUI。
     */
    var fixQsSwipeExit: Boolean = false
    /**
     * 禁止 QS 面板回弹：禁止 QS 磁贴播放回弹动画（BlockBounce）。该 ROM 在
     * 磁贴不满屏时打开 QS 会播放一次无意义的回弹，观感为面板"跳一下"。
     * 作用于 SystemUI。
     */
    var disableQsBounce: Boolean = false
    /**
     * 强制启用安卓14样式返回指示器（胶囊）：无视安卓版本号，强置
     * NavigationBarEdgePanel.sUseNewBackAnimation=true，让返回手势走 A14 胶囊而非旧箭头。
     * 作用于 SystemUI。
     */
    var forceA14BackIndicator: Boolean = false
    /**
     * 强制启用安卓14样式电源菜单：无视安卓版本号，强置
     * GlobalActionsDialog.sUseNewPowerMenuStyle=true，让长按电源键走 A14 样式电源菜单。
     * 作用于 SystemUI。
     */
    var forceA14PowerMenu: Boolean = false
    /**
     * 详细日志：开启后 hook 侧打印全部日志（含 INFO 级诊断）；
     * 关闭时仅保留警告与错误。属排查辅助项，不影响任何作用域，改完立即生效。
     */
    var verboseLog: Boolean = false
    /**
     * 莫奈取色优化（QS）：把本模块算出的 Monet 配色覆盖到 SystemUI 的
     * QS（磁贴 / 文字 / 背景遮罩）。作用于 SystemUI。
     */
    var monetQsOptimize: Boolean = false
    /**
     * QS 遮罩不透明度（0~100，默认 70）。仅 [monetQsOptimize] 开启时生效，
     * 作用于 SystemUI 的 QS 全屏遮罩层。
     */
    var qsScrimOpacity: Int = 70
    /**
     * QS 遮罩染色浓度（0~100，默认 50）。仅 [monetQsOptimize] 开启时生效，
     * 作用于 SystemUI 的 QS 全屏遮罩层：0% 为纯中性（黑/白），100% 完全呈现
     * 带种子色相的染色目标。
     */
    var qsScrimConcentration: Int = 50
    /**
     * NevisQS 面板遮罩不透明度（0~100，默认 70）。[nevisQsPanel] 开启时
     * 接管「莫奈取色优化」的 [qsScrimOpacity]，作用于 SystemUI 全屏遮罩。
     */
    var nevisQsScrimOpacity: Int = 70
    /**
     * NevisQS 面板遮罩染色浓度（0~100，默认 50）。[nevisQsPanel] 开启时
     * 接管「莫奈取色优化」的 [qsScrimConcentration]。
     */
    var nevisQsScrimConcentration: Int = 50
    /**
     * M3E 亮度条（B2 样式）：把 SystemUI 的 QS 亮度条从 B-1 风格换成
     * Material3 Expressive 风格（参照 参考实现 24 SystemUI 的 Compose Slider：
     * 未激活轨道 + primary 激活轨道 + 竖直细手柄 + stop 指示点）。
     * 仅 [monetQsOptimize] 开启时生效，作用于 SystemUI。
     */
    var monetM3eBrightness: Boolean = false
    /**
     * 锁屏双击时钟息屏：开启后双击锁屏大时钟即可让设备休眠。作用于 SystemUI。
     */
    var lockDoubleTapClockSleep: Boolean = false
    /**
     * Pixel 风格锁屏时钟（复刻 COE LARGE / SMALL 两版，可变字体 + 按屏宽自适应）。
     * 开启后仅在 ROM 时钟样式为「默认」时，用动态代理 ClockPlugin 注入自绘时钟；
     * 非默认样式一律放行系统原时钟。作用于 SystemUI。
     */
    var pixelClock: Boolean = false
    /** Pixel 风格锁屏时钟视觉风格：0=简洁可变字体数字，1=数字重叠双色渐变。 */
    var pixelClockStyle: Int = 0
    /**
     * 时钟淡出动画：解锁消亡时给全体锁屏控件叠加一段 alpha 淡出，替代 ROM 的硬切销毁。
     * 默认关闭；仅当 [pixelClock] 开启时生效。作用于 SystemUI。
     */
    var pixelClockFadeOut: Boolean = false
    /**
     * 时钟淡出动画倍率（0~100 百分整数，0=0.00x 立即消失，100=1.00x 原速）。
     * 以原 ROM 动画时长（约 300ms）为基准：时长 = 基准 × 倍率。无「跟随系统」档。
     */
    var pixelClockFadeOutScale: Int = 100
    /**
     * 解锁界面（密码 / PIN / 图案）背景不透明度调节总开关：开启后接管解锁界面背景，
     * 并显示「不透明度」拖拽条。作用于 SystemUI。
     */
    var unlockBgOpacityEnabled: Boolean = false
    /**
     * 解锁界面背景不透明度（0~100，默认 100=完全不透明）。仅 [unlockBgOpacityEnabled]
     * 开启时生效，作用于 SystemUI 解锁界面背景。
     */
    var unlockBgOpacity: Int = 100
    /**
     * 解锁界面背景遮罩莫奈取色：开启后 bouncer 的背景遮罩 tint 用莫奈淡色调
     * （替代 ROM 的纯黑遮罩色）。受 [unlockBgOpacityEnabled] 门控。作用于 SystemUI。
     */
    var unlockBgMonet: Boolean = false
    /**
     * 解锁界面背景模糊壁纸：开启后使用系统自带的跨窗口模糊渲染解锁界面后面的壁纸。
     * 受 [unlockBgOpacityEnabled] 门控。作用于 SystemUI。
     */
    var unlockBgBlur: Boolean = false
    /**
     * 解锁界面背景模糊半径目标值（0~150 px，默认 25）。仅 [unlockBgBlur] 开启时生效；
     * 实际模糊半径随上滑进度从 0 渐进到此目标值。作用于 SystemUI 解锁界面背景。
     */
    var unlockBgBlurRadius: Int = 25
    /**
     * 解锁界面背景遮罩染色浓度（0~100，默认 50）。受 [unlockBgOpacityEnabled] 门控
     * （「解锁界面背景不透明度」开启时才显示）。背景遮罩莫奈取色已**强制开启**，本值
     * 控制莫奈淡色调的混入强度：0% 为纯中性（黑/白），100% 完全呈现带种子色相的染色目标。
     * 作用于 SystemUI 解锁界面背景。
     */
    var unlockBgMonetConcentration: Int = 50
    /**
     * 锁屏壁纸遮罩不透明度（0~100）。0 = 跟随系统；1~100 = 绝对不透明度
     * （作为锁屏 scrim_behind 的目标 alpha，越高越暗）。门控与滑块合一。
     */
    var lockscreenScrimOpacity: Int = 0
    /**
     * OnyxUI Home「应用启动模糊」强度（0~200，默认 100=跟随系统）。仅作用于桌面进程
     * （[com.android.launcher3]）：应用启动模糊半径，0=跟随系统（默认），1~151 = 0~150px。
     */
    var launcherAppBlur: Int = 0
    /**
     * 返回桌面 / 最近任务 / 应用抽屉 三者共用的壁纸模糊半径（0~151，默认 0=跟随系统）。
     * 仅作用于桌面进程（[com.android.launcher3]）：通过 hook `DepthController.setDepth`
     * 的 `mMaxBlurRadius` 上限统一控制 —— 返回桌面、最近任务、应用抽屉的壁纸模糊共用同一数值。
     * 0 表示沿用 ROM 默认上限（hook 仍生效，仅不覆盖）。
     */
    var launcherBlurRadius: Int = 0
    /**
     * 「划卡结束进程」应用白名单：以 `\n` 分隔的包名字符串（与 CSE `scopePackages` 同口径）。
     * 应用列表页只展示第三方应用（系统应用与系统桌面已被过滤）。
     *
     * ★ 这个列表非空即开启；改动登记进 [SCOPE_TAGS]（[ScopeTarget.LAUNCHER]），
     *   走 pending 门控：勾选后进「具体改动」清单，重启菜单确认时统一应用并重启桌面。
     */
    var launcherSwipeKillPackages: String = ""
    // ---- Launcher3 过渡动画调节（三组：启动 / 退出 / 一般）----
    // 统一语义：-1 = 跟随系统（Hook 完全放行，零开销）；>= 0 = 自定义值。
    // 时长类 = 倍率（百分数，10 = 0.10x，100 = 1.00x）。
    // 【启动组】= 贝塞尔曲线初曲度/末曲度（0~100），控制点纵坐标锁 [0,1]，单调无回弹；
    // 【退出组】= 真实物理弹簧 stiffness（1~2000f）/ damping（1~250%，物理比=值÷100）。
    // 全部登记 SCOPE_TAGS(LAUNCHER)，拨动后进「待应用改动」，重启桌面生效。
    //
    // 反编译实证（OnyxUI Home）：启动走 QuickstepAppTransitionManagerImpl$6 的 6 个 FloatProp
    // （mDx/mDy/mScale 由 ValueAnimator + Interpolator 驱动，原生插值器即贝塞尔），按初曲度/末曲度
    // 生成无回弹贝塞尔插值器注入；退出（手势上滑回桌面）走 FallbackHomeAnimationFactory →
    // RectFSpringAnim 的三条 SpringForce（保留物理弹簧）。
    // 三条属性完全独立，互不串改。启动 key 沿用历史 STIFFNESS/DAMPING 名（持久化兼容）。
    //
    // 【启动组】$6 listener，按构造顺序：mDx / mDy / mScale / mIconAlpha / mCroppedSize / mWindowRadius
    // 启动动画曲线 = 贝塞尔（非弹簧）：控制点纵坐标锁在 [0,1]，单调无回弹。
    // key 名沿用历史 STIFFNESS/DAMPING（持久化兼容），语义已改为「初曲度 / 末曲度」：
    //   STIFFNESS 槽 = 初曲度（起步快慢），DAMPING 槽 = 末曲度（收尾急缓），值域 -1..100，-1=跟随系统。
    /** 启动·X轴位移·初曲度（0~100，-1=跟随系统）。贝塞尔第一控制点纵坐标。 */
    var startXStiffness: Int = -1
    /** 启动·X轴位移·末曲度（0~100，-1=跟随系统）。贝塞尔第二控制点纵坐标。 */
    var startXDamping: Int = -1
    /** 启动·Y轴位移·初曲度（0~100，-1=跟随系统）。 */
    var startYStiffness: Int = -1
    /** 启动·Y轴位移·末曲度（0~100，-1=跟随系统）。 */
    var startYDamping: Int = -1
    /** 启动·窗口缩放·初曲度（0~100，-1=跟随系统）。 */
    var startScaleStiffness: Int = -1
    /** 启动·窗口缩放·末曲度（0~100，-1=跟随系统）。 */
    var startScaleDamping: Int = -1
    // ---- 270：控制点横向位置 + 每条曲线独立时长（三组并行，总时长取 max）----
    /** 启动·X轴位移·控制点1横向位置（0~100，-1=跟随=0.28）。 */
    var startXCurveX1: Int = -1
    /** 启动·X轴位移·控制点2横向位置（0~100，-1=跟随=0.72）。 */
    var startXCurveX2: Int = -1
    /** 启动·X轴位移·动画时长 ms（-1=跟随系统=450ms，1~2000）。 */
    var startXDuration: Int = -1
    /** 启动·Y轴位移·控制点1横向位置（0~100，-1=跟随=0.28）。 */
    var startYCurveX1: Int = -1
    /** 启动·Y轴位移·控制点2横向位置（0~100，-1=跟随=0.72）。 */
    var startYCurveX2: Int = -1
    /** 启动·Y轴位移·动画时长 ms（-1=跟随系统=450ms，1~2000）。 */
    var startYDuration: Int = -1
    /** 启动·窗口缩放·控制点1横向位置（0~100，-1=跟随=0.28）。 */
    var startScaleCurveX1: Int = -1
    /** 启动·窗口缩放·控制点2横向位置（0~100，-1=跟随=0.72）。 */
    var startScaleCurveX2: Int = -1
    /** 启动·窗口缩放·动画时长 ms（-1=跟随系统=450ms，1~2000）。 */
    var startScaleDuration: Int = -1
    /** 启动·动画速度倍率（历史兼容键，UI 已移除；key 保留持久化兼容）。 */
    var launcherIconAnimOpenDuration: Int = -1
    // ---- 一般组：图标淡入淡出 / 窗口圆角过渡（倍率，clamp 不超过动画总时长）----
    /** 图标淡入淡出速度倍率（10~200 = 0.10x~2.00x；-1=跟随系统，100=原速）。作用于 $6.mIconAlpha 与 $9.mAlpha。 */
    var launcherIconAnimIconFade: Int = -1
    /** 窗口圆角过渡速度倍率（10~300 = 0.10x~3.00x；-1=跟随系统，100=原速）。作用于 $6.mCroppedSize/mWindowRadius。 */
    var launcherIconAnimRevealDuration: Int = -1
    // ---- 退出组：手势上滑回桌面，三条独立弹簧的刚度/阻尼（RectFSpringAnim）----
    /** 退出·X轴位移·刚度（1~2000f 直通物理值，-1=跟随系统）。作用于 mRectXAnim。 */
    var exitXStiffness: Int = -1
    /** 退出·X轴位移·阻尼（1~250%，物理比=值÷100，-1=跟随系统）。作用于 mRectXAnim。 */
    var exitXDamping: Int = -1
    /** 退出·Y轴位移·刚度（1~2000f 直通物理值，-1=跟随系统）。作用于 mRectYAnim。 */
    var exitYStiffness: Int = -1
    /** 退出·Y轴位移·阻尼（1~250%，物理比=值÷100，-1=跟随系统）。作用于 mRectYAnim。 */
    var exitYDamping: Int = -1
    /** 退出·窗口缩放·刚度（1~2000f 直通物理值，-1=跟随系统）。作用于 mRectScaleAnim。 */
    var exitScaleStiffness: Int = -1
    /** 退出·窗口缩放·阻尼（1~250%，物理比=值÷100，-1=跟随系统）。作用于 mRectScaleAnim。 */
    var exitScaleDamping: Int = -1
    /** 退出·速度倍率（控制 home alpha 淡入时长，10~200；-1=跟随系统，100=原速）。 */
    var exitSpeed: Int = -1
    /**
     * 触摸不打断退出动画：手势上滑回桌面的退出动画（RectFSpringAnim）播放期间，
     * 触摸桌面不应立刻销毁动画。开启后拦截由「新触摸输入消费者」触发的那一次
     * cancel，让三条弹簧自然播完。作用于桌面进程（com.android.launcher3）。
     */
    var exitAnimTouchKeep: Boolean = false
    /**
     * 图标并行动画：触摸不打断退出动画开启时点击桌面图标打开新应用，不强制销毁旧退出动画，
     * 允许退出动画与新应用启动动画同时播放（实验性，可能图标错乱）。默认关闭。
     */
    var exitIconParallelAnim: Boolean = false
    /**
     * 图标增强①：非自适应图标强制放大盖满整个图标容器。默认关闭，作用于桌面进程。
     * hook 参考实现IconFactory.normalizeAndWrapToAdaptiveIcon，取消 legacy 图标的 0.46669 缩小与安全区留白。
     */
    var iconFillLegacy: Boolean = false
    /**
     * 图标增强②：自适应图标背景颜色取应用图标主色。默认关闭，作用于桌面进程。
     * hook 同 funnel，用前景 drawable 提取主色写入 wrapper 背景 ColorDrawable。
     */
    var iconBgFromIcon: Boolean = false
    /**
     * 图标增强③：非自适应图标退出动画完全跟随图标背景（取消前景视差）。默认关闭，作用于桌面进程。
     * hook ClipIconView.draw/setIcon，把前景位移归零，随背景整体移动。
     */
    var iconExitFollowBg: Boolean = false
    /**
     * 图标增强①辅助：铺满非自适应图标的缩放倍率（百分比，50~100，85=默认，100=恰好盖满容器）。
     * 仅在 [iconFillLegacy] 开启时有意义；hook setScale 时按该倍率放大（100 抵消 0.46669 缩小）。
     */
    var iconFillLegacyScale: Int = 85
    /**
     * 图标增强②子开关：仅对非自适应图标染色（Boolean，默认 false）。
     * 开启后「图标主色作背景」只作用于被包装的 legacy 图标（前景 FixedScaleDrawable），
     * 原生自适应图标保留 ROM 原背景；关闭时对全部 AdaptiveIconDrawable 染色。
     */
    var iconBgFromIconLegacyOnly: Boolean = false
    /**
     * 图标增强②取色模式：0=整体主色（默认，前景全图色彩频次众数），1=四周颜色（只取前景边缘带）。
     * 仅在 [iconBgFromIcon] 开启时有意义；hook dominantColor 按此模式取色写入背景。
     */
    var iconBgColorMode: Int = 0
    /**
     * 退出动画·滑行摩擦系数（FlingSpringAnim 的 friction，-1=跟随系统，10~500 → 0.10~5.00）。
     * 作用于 swipe_up_rect_xy_fling_friction 的 fling 减速阶段。
     */
    var exitFlingFriction: Int = -1
    /**
     * 退出动画·上抛力度（Y 速度传导倍率，-1=跟随系统，10~500 → 0.10~5.00 倍）。
     * 作用于 RectFSpringAnim.start() 中 Y 轴 velocity×倍率 公式。
     */
    var exitThrowForce: Int = -1
    /**
     * 「亮度条线性调节」：把 SystemUI 的 QS 亮度条从 gamma 非线性映射改成线性映射。
     *
     * 作用于 [com.android.systemui]：hook `BrightnessUtils` 的
     * `convertGammaToLinearFloat` / `convertLinearToGammaFloat` 两个静态方法（必须成对改），
     * 让滑块位置与实际亮度成正比 —— 拉到底才到最值。
     * 默认关闭。改动走 pending 门控，在重启菜单确认应用后生效。
     */
    var brightnessLinear: Boolean = false

    // ---- 0.2.47 新增功能：键名与默认值严格对齐原包反编译 NevisConfig ----
    /** 全屏模式下收起状态栏（横屏）。同时依赖 SystemUI 与 system_server 两个作用域。 */
    var fixFullscreenCollapseBars: Boolean = false
    /** 隐藏 PIN 密码盘下方的「紧急呼叫」按钮容器（SystemUI）。 */
    var hideEmergencyCallButton: Boolean = false
    /** 应用详情页底部显示版本与 SDK 信息，长按可复制（Settings）。 */
    var appDetailInfo: Boolean = false
    /** 设置首页显示「Nevis设置」跳转入口（Settings），原包默认开启。 */
    var showNevisSettingsEntry: Boolean = true
    /** 时钟小屏适配：缩小倒计时与秒表控件（DeskClock）。 */
    var deskclockCompactUi: Boolean = false
    /** 下拉 QS / 通知中心时界面整体下沉（SystemUI + system_server）。 */
    var qsAppWindowSink: Boolean = false
    /** 下沉倍率，50~200，100 = 1.00 倍（SystemUI + system_server）。 */
    var qsAppWindowSinkFactor: Int = 100
    /**
     * 禁用 FLAG_SECURE：照搬 LSPosed/DisableFlagSecure 的 hook 实现，允许在设置了
     * FLAG_SECURE 的隐私界面下截图 / 录屏，并关闭 Android 14+ 截图检测、15+ 录屏检测。
     *
     * 作用于 system_server 与被勾选作用域的 app 进程。hook 常驻但由本开关实时门控，
     * **默认关闭**；关闭时所有拦截原样放行，行为与未装模块一致。本键登记进 [SCOPE_TAGS]
     * （system_server + SystemUI），拨动后走 pending 门控，在重启菜单确认后重启这两个作用域生效。
     */
    var disableFlagSecure: Boolean = false
    // ---- 状态栏功能组（「系统界面 → 状态栏」页，先于「修复」组展示）----
    /** 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色。作用于 SystemUI。默认关。 */
    var statusbarBlackOnLight: Boolean = false
    /**
     * 状态栏控件居中：把贴容器顶部的控件（电池、时钟等）改为在容器内垂直居中。
     * 只改垂直 gravity 位，左右位置与尺寸保持 ROM 默认。作用于 SystemUI。默认关。
     */
    var statusbarCenterItems: Boolean = false
    /**
     * 充电时长按状态栏右侧显示电池信息（电压/电流/功率）。默认关，作用于 SystemUI。
     * 开启后：充电时长按状态栏右侧 1.5s（期间移动即取消）→ 隐藏除电池图标/百分比外的
     * 状态栏控件，并在电池左侧显示电压/电流/功率；再长按一次恢复。
     */
    var statusbarChargingInfo: Boolean = false
    /** 充电信息显示时长（秒）：1~15 秒，0=永久（断开电源时自动恢复）。 */
    var statusbarChargingInfoDuration: Int = 5
    /**
     * 自定义跨 Activity 动画总开关（总门控，默认关）。
     *
     * ★ 260：按设计要求把旧 `miuiActivityTransition`（键 `miui_activity_transition`）
     *   改名防认错 —— 新键 `custom_activity_transition`，本功能已不是"类 MIUI"专属，
     *   而是完整可自定义的跨 Activity 转场（预设模板只是其中一个选项）。
     *   卡片放在「系统界面 → 动画」页的入口（SwitchNavWidget：左侧进二级页、右侧总开关）。
     *   hook 落在 **system_server**（本机 Android 11 无 Shell Transitions，只有
     *   `AppTransition#loadAnimation` 能覆盖所有应用转场）。
     *   登记 `SCOPE_TAGS(SYSTEM_SERVER)`，拨动进 pending，重启菜单确认后生效。
     */
    var customActivityTransition: Boolean = false
    // ---- 自定义跨 Activity 动画数值参数（system_server 直读 committed，热重载即时生效）----
    /** 预设模板索引：0=MIUI 经典（灌入旧硬编码参数），1=系统默认（对齐 framework A11 硬编码，时长 400ms、曲线跟随系统原生）。默认=系统默认。 */
    var atPreset: Int = 1
    // ---- 进入动画（OPEN）：新页起点可调，「落点」固定系统原生 (0,0,100%) ----
    // ★ 位移单位=屏幕倍率的百分整数：100=1.00x。X 按当前屏宽、Y 按当前屏高，
    //   跨设备/横竖屏占屏比例恒定（dp 在不同屏宽设备上观感不一致，故改为倍率）。
    // ★ 系统默认（预设 1）出厂值 = 模拟原生 A10~A12 观感：窗口不位移 + 轻微缩放 +
    //   淡入淡出；前景/下层淡变时长各自独立（原生两者不同）。系统默认档位 hook 放行
    //   原生动画，这些数值只用于本机数值展示/预览；手改后切自定义，hook 才采用。
    /** 进入·新页起点 X 位移（%屏宽，100=满屏，正=从右侧；系统默认=0 不位移）。 */
    var atOpenFromX: Int = 0
    /** 进入·新页起点 Y 位移（%屏高，100=满屏，正=从下方）。 */
    var atOpenFromY: Int = 0
    /** 进入·新页起点缩放（百分整数，100=1.00x；系统默认=85，对齐 framework activity_open_enter 0.85→1.0）。 */
    var atOpenScale: Int = 85
    /** 进入·旧页视差缩放（百分整数，100=原生；系统默认=105，对齐 framework activity_open_exit 1.0→1.05）。 */
    var atOpenParallaxScale: Int = 105
    /** 进入·旧页视差 X 位移（%屏宽，负=向左后退；系统默认=0 不位移）。 */
    var atOpenParallaxX: Int = 0
    /** 进入·旧页视差 Y 位移（%屏高）。 */
    var atOpenParallaxY: Int = 0
    /** 进入·前景页（新页）淡入倍率（百分整数 1~100，100=1.00x；时长=前景曲线总时长×倍率）。系统默认≈13（对齐 framework activity_open_enter alpha 50ms/400ms）。 */
    var atOpenMainFade: Int = 13
    /** 进入·下层页（旧页）淡变倍率（百分整数 1~100；时长=下层曲线总时长×倍率）。系统默认≈42（对齐 framework activity_open_exit alpha 167ms/400ms）。 */
    var atOpenFade: Int = 42
    /** 进入·前景页（新页）淡变起点不透明度（0~100，落点恒为 100）。系统默认=0（全透明淡入）。 */
    var atOpenMainAlphaFrom: Int = 0
    /** 进入·下层页（旧页）淡变落点不透明度（0~100，起点恒为 100）。系统默认=40（对齐 framework activity_open_exit alpha 1.0→0.4）。 */
    var atOpenParAlphaTo: Int = 40
    // ---- 退出动画（CLOSE）：当前页落点可调，「起点」固定系统原生 (0,0,100%) ----
    /** 退出·当前页落点 X 位移（%屏宽，100=满屏，正=向右滑出；系统默认=0 不位移）。 */
    var atCloseToX: Int = 0
    /** 退出·当前页落点 Y 位移（%屏高）。 */
    var atCloseToY: Int = 0
    /** 退出·当前页落点缩放（百分整数；起点固定 100%；系统默认=90，对齐 framework activity_close_exit 1.0→0.9）。 */
    var atCloseScale: Int = 90
    /** 退出·下层页视差缩放（百分整数，100=原生；系统默认=110，对齐 framework activity_close_enter 1.1→1.0）。 */
    var atCloseParallaxScale: Int = 110
    /** 退出·下层页视差 X 位移（%屏宽，负=在左侧；系统默认=0 不位移）。 */
    var atCloseParallaxX: Int = 0
    /** 退出·下层页视差 Y 位移（%屏高）。 */
    var atCloseParallaxY: Int = 0
    /** 退出·前景页（当前页）淡出倍率（百分整数 1~100，100=1.00x；时长=前景曲线总时长×倍率）。系统默认≈13（对齐 framework activity_close_exit alpha 50ms/400ms）。 */
    var atCloseMainFade: Int = 13
    /** 退出·下层页淡变倍率（百分整数 1~100；时长=下层曲线总时长×倍率）。系统默认≈42（framework activity_close_enter 无 alpha，此值仅备用；下层回正不淡变由端点 100→100 保证）。 */
    var atCloseFade: Int = 42
    /** 退出·前景页（当前页）淡变落点不透明度（0~100，起点恒为 100）。系统默认=0（淡出到全透明）。 */
    var atCloseMainAlphaTo: Int = 0
    /** 退出·下层页淡变起点不透明度（0~100，落点恒为 100）。系统默认=100（下层不淡变，露出黑底）。 */
    var atCloseParAlphaFrom: Int = 100
    // ---- 曲线段：进入·新页（贝塞尔 + 时长，各自独立）----
    /** 进入·新页·贝塞尔控制点 x1（×100，0~100=0~1.0；-1=跟随系统）。 */
    var atOpenMainBezierX1: Int = -1
    /** 进入·新页·贝塞尔控制点 y1（初曲度，×100；-1=跟随系统）。 */
    var atOpenMainBezierY1: Int = -1
    /** 进入·新页·贝塞尔控制点 x2（×100；-1=跟随系统）。 */
    var atOpenMainBezierX2: Int = -1
    /** 进入·新页·贝塞尔控制点 y2（末曲度，×100；-1=跟随系统）。 */
    var atOpenMainBezierY2: Int = -1
    /** 进入·新页·动画时长（ms）：1~2000（已取消跟随系统档）。系统默认=400，对齐 framework scale 段 400ms。 */
    var atOpenMainDuration: Int = 400
    // ---- 曲线段：进入·旧页视差（贝塞尔 + 时长，各自独立）----
    /** 进入·旧页视差·贝塞尔控制点 x1（×100，0~100=0~1.0；-1=跟随系统）。 */
    var atOpenParBezierX1: Int = -1
    /** 进入·旧页视差·贝塞尔控制点 y1（初曲度，×100；-1=跟随系统）。 */
    var atOpenParBezierY1: Int = -1
    /** 进入·旧页视差·贝塞尔控制点 x2（×100；-1=跟随系统）。 */
    var atOpenParBezierX2: Int = -1
    /** 进入·旧页视差·贝塞尔控制点 y2（末曲度，×100；-1=跟随系统）。 */
    var atOpenParBezierY2: Int = -1
    /** 进入·旧页视差·动画时长（ms）：1~2000（已取消跟随系统档）。系统默认=400，对齐 framework scale 段 400ms。 */
    var atOpenParDuration: Int = 400
    // ---- 曲线段：退出·当前页（贝塞尔 + 时长，各自独立）----
    /** 退出·当前页·贝塞尔控制点 x1（×100，0~100=0~1.0；-1=跟随系统）。 */
    var atCloseMainBezierX1: Int = -1
    /** 退出·当前页·贝塞尔控制点 y1（初曲度，×100；-1=跟随系统）。 */
    var atCloseMainBezierY1: Int = -1
    /** 退出·当前页·贝塞尔控制点 x2（×100；-1=跟随系统）。 */
    var atCloseMainBezierX2: Int = -1
    /** 退出·当前页·贝塞尔控制点 y2（末曲度，×100；-1=跟随系统）。 */
    var atCloseMainBezierY2: Int = -1
    /** 退出·当前页·动画时长（ms）：1~2000（已取消跟随系统档）。系统默认=400，对齐 framework scale 段 400ms。 */
    var atCloseMainDuration: Int = 400
    // ---- 曲线段：退出·下层页（贝塞尔 + 时长，各自独立）----
    /** 退出·下层页·贝塞尔控制点 x1（×100，0~100=0~1.0；-1=跟随系统）。 */
    var atCloseParBezierX1: Int = -1
    /** 退出·下层页·贝塞尔控制点 y1（初曲度，×100；-1=跟随系统）。 */
    var atCloseParBezierY1: Int = -1
    /** 退出·下层页·贝塞尔控制点 x2（×100；-1=跟随系统）。 */
    var atCloseParBezierX2: Int = -1
    /** 退出·下层页·贝塞尔控制点 y2（末曲度，×100；-1=跟随系统）。 */
    var atCloseParBezierY2: Int = -1
    /** 退出·下层页·动画时长（ms）：1~2000（已取消跟随系统档）。系统默认=400，对齐 framework scale 段 400ms。 */
    var atCloseParDuration: Int = 400

    // ---- 旋转 + 锚点（4 段各自独立，复用「屏幕旋转动画」写法）----
    /** 绝对旋转角（度）：-180~180，正数跟随系统方向、不叠加系统默认，另一端回正 0°。 */
    var atOpenMainRotate: Int = 0
    /** 锚点水平（倍自身宽）：-300~300 即 -3x~3x，0=卡片中心；旋转与缩放共用。 */
    var atOpenMainPivotX: Int = 0
    var atOpenMainPivotY: Int = 0
    var atOpenParRotate: Int = 0
    var atOpenParPivotX: Int = 0
    var atOpenParPivotY: Int = 0
    var atCloseMainRotate: Int = 0
    var atCloseMainPivotX: Int = 0
    var atCloseMainPivotY: Int = 0
    var atCloseParRotate: Int = 0
    var atCloseParPivotX: Int = 0
    var atCloseParPivotY: Int = 0
    var customTaskTransition: Boolean = false
    // ================= 自定义旋转动画（独立一套，与跨 Activity 动画的 at_ 完全分离）=================
    /**
     * 自定义旋转动画总开关（总门控，默认关，system_server）。
     * 一套参数同时作用于两处：① 整屏旋转（ScreenRotationAnimation，同 Activity 方向变化 /
     * 跨 Activity 触发的方向变化）；② 同 Task 跨 Activity 窗口过渡（transit 6/7）。
     * 跨 Task 转场（8/9/10/11/16）一律放行，留给以后的「自定义跳转动画」。
     * 所有旋转角度均为**最终绝对角度**（正值跟随系统方向、负值反向），最终屏幕方向仍由 framework
     * deltaRotation 判断决定，故任何角度都不会把屏幕转到错误方向。
     */
    var customRotationAnim: Boolean = false
    /** 亮屏解锁进入应用界面动画总开关（system_server，默认关）。 */
    var customScreenOnUnlockAnim: Boolean = false
    // ---- 亮屏解锁进入应用界面动画（独立一套 su_；单段：只调起点，落点固定原生）----
    /** 预设：0=MIUI（0.4.76 更新）、1=旋转落下。 */
    var suPreset: Int = 1
    /** 套用预设后是否手改过任一数值（预设卡片描述据此显示「自定义」）。 */
    var suCustomized: Boolean = false
    /** 起点 X 位移（%屏宽，100=满屏，正=右侧）。 */
    var suFromX: Int = 0
    /** 起点 Y 位移（%屏高，100=满屏，正=下方）。 */
    var suFromY: Int = 0
    /** 起点缩放（百分整数，100=原尺寸；落点固定 100%）。 */
    var suScale: Int = 85
    /** 起点旋转（绝对角度 -180~180，落点回正 0°）。 */
    var suRotate: Int = 0
    /** 旋转/缩放共用锚点·水平倍率（-300~300 即 -3x~3x，0=中心）。 */
    var suPivotX: Int = 0
    /** 旋转/缩放共用锚点·垂直倍率。 */
    var suPivotY: Int = 0
    /** 起点不透明度（0~100，落点恒 100）。 */
    var suAlpha: Int = 0
    /** 淡变时长倍率（1~100，时长=动画总时长×倍率）。 */
    var suFade: Int = 100
    /** 贝塞尔控制点 x1（×100，0~100；-1=跟随系统）。 */
    var suBx1: Int = 5
    /** 贝塞尔控制点 y1（初曲度，×100；-1=跟随系统）。 */
    var suBy1: Int = 70
    /** 贝塞尔控制点 x2（×100；-1=跟随系统）。 */
    var suBx2: Int = 10
    /** 贝塞尔控制点 y2（末曲度，×100；-1=跟随系统）。 */
    var suBy2: Int = 100
    /** 动画时长（ms）：1~2000。 */
    var suDur: Int = 400
    /** 息屏解锁进入应用界面动画总开关（system_server，默认关）。 */
    var customScreenOffUnlockAnim: Boolean = false
    // ---- 息屏解锁进入应用界面动画（独立一套 so_；单段：只调起点，落点固定原生）----
    /** 预设：0=MIUI（0.4.76 更新）、1=旋转落下。 */
    var soPreset: Int = 1
    /** 套用预设后是否手改过任一数值（预设卡片描述据此显示「自定义」）。 */
    var soCustomized: Boolean = false
    /** 起点 X 位移（%屏宽，100=满屏，正=右侧）。 */
    var soFromX: Int = 0
    /** 起点 Y 位移（%屏高，100=满屏，正=下方）。 */
    var soFromY: Int = 0
    /** 起点缩放（百分整数，100=原尺寸；落点固定 100%）。 */
    var soScale: Int = 85
    /** 起点旋转（绝对角度 -180~180，落点回正 0°）。 */
    var soRotate: Int = 0
    /** 旋转/缩放共用锚点·水平倍率（-300~300 即 -3x~3x，0=中心）。 */
    var soPivotX: Int = 0
    /** 旋转/缩放共用锚点·垂直倍率。 */
    var soPivotY: Int = 0
    /** 起点不透明度（0~100，落点恒 100）。 */
    var soAlpha: Int = 0
    /** 淡变时长倍率（1~100，时长=动画总时长×倍率）。 */
    var soFade: Int = 100
    /** 贝塞尔控制点 x1（×100，0~100；-1=跟随系统）。 */
    var soBx1: Int = 5
    /** 贝塞尔控制点 y1（初曲度，×100；-1=跟随系统）。 */
    var soBy1: Int = 70
    /** 贝塞尔控制点 x2（×100；-1=跟随系统）。 */
    var soBx2: Int = 10
    /** 贝塞尔控制点 y2（末曲度，×100；-1=跟随系统）。 */
    var soBy2: Int = 100
    /** 动画时长（ms）：1~2000。 */
    var soDur: Int = 400

    /** 旋转动画预设：0=大风车（默认槽位）、1=缩放（0.4.76 更新），hook 直接套用对应数值。 */
    var raPreset: Int = 0
    /** 套用预设后是否手改过任一数值（预设卡片描述据此显示「大风车 / 增强 / 自定义」）。 */
    var raCustomized: Boolean = false
    // ---- 90°旋转·进入层(新方向显示层)：起点可调 → 回正原生 ----
    var raS90EFromX: Int = 0
    var raS90EFromY: Int = 0
    var raS90EScale: Int = 100
    var raS90ERotate: Int = 90
    var raS90EAlpha: Int = 0
    var raS90EFade: Int = 100
    var raS90EBx1: Int = 5
    var raS90EBy1: Int = 50
    var raS90EBx2: Int = 20
    var raS90EBy2: Int = 100
    var raS90EDur: Int = 500
    // ---- 90°旋转·退出层(旧截图层)：回正原生 → 落点可调 ----
    var raS90XFromX: Int = 0
    var raS90XFromY: Int = 0
    var raS90XScale: Int = 100
    var raS90XRotate: Int = 90
    var raS90XAlpha: Int = 0
    var raS90XFade: Int = 100
    var raS90XBx1: Int = 5
    var raS90XBy1: Int = 50
    var raS90XBx2: Int = 20
    var raS90XBy2: Int = 100
    var raS90XDur: Int = 500
    // ---- 180°旋转·进入层(新方向显示层)：起点可调 → 回正原生 ----
    var raS180EFromX: Int = 0
    var raS180EFromY: Int = 0
    var raS180EScale: Int = 100
    var raS180ERotate: Int = 180
    var raS180EAlpha: Int = 0
    var raS180EFade: Int = 100
    var raS180EBx1: Int = 5
    var raS180EBy1: Int = 50
    var raS180EBx2: Int = 20
    var raS180EBy2: Int = 100
    var raS180EDur: Int = 600
    // ---- 180°旋转·退出层(旧截图层)：回正原生 → 落点可调 ----
    var raS180XFromX: Int = 0
    var raS180XFromY: Int = 0
    var raS180XScale: Int = 100
    var raS180XRotate: Int = 180
    var raS180XAlpha: Int = 0
    var raS180XFade: Int = 100
    var raS180XBx1: Int = 5
    var raS180XBy1: Int = 50
    var raS180XBx2: Int = 20
    var raS180XBy2: Int = 100
    var raS180XDur: Int = 600
    // ---- 旋转锚点：相对卡片中心的位移倍率，90/180 × 进入/退出各一组 ----
    var raS90EPivotX: Int = 110
    var raS90EPivotY: Int = 100
    var raS90XPivotX: Int = 110
    var raS90XPivotY: Int = 100
    var raS180EPivotX: Int = 110
    var raS180EPivotY: Int = 100
    var raS180XPivotX: Int = 110
    var raS180XPivotY: Int = 100
    // ★ 241：「自定义状态栏高度」「自定义控件大小」两个配置项已按设计要求删除，
    //   相关 Hook / UI 滑块 / 文案 / SCOPE_TAGS / CONFIG_LABELS 一并清理。

    /**
     * 下拉 / 收起动画类型标记 —— App 下拉菜单与 SystemUI Hook 分发共用同一套稳定字符串。
     * 新增动画时：在此追加 type + [ORDER]，在 UI 下拉列表加文案，在 Hook 侧补分发实现。
     */
    object ShadeAnimTypes {
        /** 默认：沿用 ROM 原生 flingToHeight。 */
        const val DEFAULT = "default"
        /** HyperOS 样式：右上角锚点 0.5× 缩放 + 逐层图标渐显，p>0.5 展开、p<1 原路返回。 */
        const val HYPEROS = "hyperos"
        /** 预留：弹簧下拉 / 收起。 */
        const val SPRING = "spring"
        /** 预留：缓出下拉 / 收起。 */
        const val EASE_OUT = "ease_out"
        /** 预留：自定义曲线下拉 / 收起。 */
        const val CUSTOM = "custom"
        /** 下拉菜单稳定顺序（仅保留已实现的默认与 HyperOS，与 Hook 分发表一一对应）。 */
        val ORDER: List<String> = listOf(DEFAULT, HYPEROS)
        /** 未识别 / 尚未实现的 type 一律回退默认，避免面板停在中间态。 */
        fun normalize(v: String?): String = v?.takeIf { it in ORDER } ?: DEFAULT
    }

    companion object {
        /** 本地 / 远程偏好仓库名（Hook 侧用同名调用 getRemotePreferences）。 */
        const val PREFS_NAME = "nevis_prefs"

        /** pending 区仓库名：待确认的改动，只存本地，Hook 侧不可见。 */
        const val PENDING_PREFS_NAME = "nevis_pending"

        // ---- 取色来源 ----
        /** 跟随 ROM 移植的取色器（读系统主题种子色 / 系统 accent；读不到再落壁纸）。 */
        const val SEED_SOURCE_ROM = 0
        /** 应用内自己从壁纸取色（不读系统，完全本地口径）。 */
        const val SEED_SOURCE_WALLPAPER = 1
        /** 自定义种子色。 */
        const val SEED_SOURCE_CUSTOM = 2

        // ---- 调色风格 ----
        //
        // ★ 常量值必须与 ui/m3e/theme/PaletteStyle 的**枚举顺序**完全一致：
        //   主题侧用 `PaletteStyle.entries[index]` 反查（Theme.kt），错位就是配色串味。
        //   枚举顺序：TonalSpot / Neutral / Vibrant / Expressive / Rainbow /
        //             FruitSalad / Monochrome / Fidelity / Content
        const val PALETTE_STYLE_TONAL_SPOT = 0
        const val PALETTE_STYLE_NEUTRAL = 1
        const val PALETTE_STYLE_VIBRANT = 2
        const val PALETTE_STYLE_EXPRESSIVE = 3
        const val PALETTE_STYLE_RAINBOW = 4
        const val PALETTE_STYLE_FRUIT_SALAD = 5
        const val PALETTE_STYLE_MONOCHROME = 6
        const val PALETTE_STYLE_FIDELITY = 7
        const val PALETTE_STYLE_CONTENT = 8

        // ---- 色规范（下标对应 ui/m3e/theme/ThemeColorSpec 的条目顺序）----
        const val COLOR_SPEC_2021 = 0
        const val COLOR_SPEC_2025 = 1
        /** 默认：2026 规范（本模块保留 CSE 的 SPEC_2026 口径，不降级）。 */
        const val COLOR_SPEC_2026 = 2

        // ---- 主题色预设（搬自 NevaX，下标对应 ui/m3e/theme/ThemeColorPreset 的条目顺序）----
        //   顺序：CouiBlue / MonetBlue / Green / Purple / Red / Orange / Yellow / Cyan / FollowSystem
        const val THEME_COLOR_PRESET_COUI_BLUE = 0
        const val THEME_COLOR_PRESET_MONET_BLUE = 1
        const val THEME_COLOR_PRESET_GREEN = 2
        const val THEME_COLOR_PRESET_PURPLE = 3
        const val THEME_COLOR_PRESET_RED = 4
        const val THEME_COLOR_PRESET_ORANGE = 5
        const val THEME_COLOR_PRESET_YELLOW = 6
        const val THEME_COLOR_PRESET_CYAN = 7
        const val THEME_COLOR_PRESET_FOLLOW_SYSTEM = 8
        /** 主题色预设上限（含），用于 coerce。 */
        const val THEME_COLOR_PRESET_MAX = 8

        // ---- 应用内深浅色 ----
        const val THEME_FOLLOW_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        // ---- 双主题 UI 风格（M3E / COUI）----
        const val UI_THEME_M3E = 0
        const val UI_THEME_COUI = 1

        /** 取色兜底种子色（Material Color Utilities 的同款蓝）。 */
        const val DEFAULT_SEED: Int = 0xFF4285F4.toInt()

        // ---- 应用内显示大小 ----
        //
        // 只缩放本应用的 dp / sp，**不动系统设置**，也不影响被 hook 的进程。
        const val DISPLAY_SCALE_MIN = 0.70f
        const val DISPLAY_SCALE_MAX = 1.30f
        const val DISPLAY_SCALE_DEFAULT = 1.0f

        /** 把任意值夹回合法区间（读数来自外部/旧版本时兜底）。 */
        fun coerceDisplayScale(v: Float): Float =
            v.coerceIn(DISPLAY_SCALE_MIN, DISPLAY_SCALE_MAX)

        // ---- 键名 ----
        const val KEY_MASTER_SWITCH = "master_switch"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_SEED_SOURCE = "seed_source"
        const val KEY_PALETTE_STYLE = "palette_style"
        const val KEY_COLOR_SPEC = "color_spec"
        const val KEY_CUSTOM_SEED = "custom_seed"
        /** 主题色预设（0=CouiBlue…8=FollowSystem）。纯 UI 即时生效，不登记 SCOPE_TAGS。 */
        const val KEY_THEME_COLOR_PRESET = "theme_color_preset"
        const val KEY_FORCE_AMOLED = "force_amoled"
        const val KEY_THEME_MODE = "theme_mode"
        /** 双主题 UI 风格（0=M3E，1=COUI）。纯 UI 即时生效，不登记 SCOPE_TAGS。 */
        const val KEY_UI_THEME = "ui_theme"
        /** COUI 按压动效：false=COUI 原生反馈，true=MD3 ripple。仅 COUI 生效，纯 UI 即时生效。 */
        const val KEY_COUI_MD_RIPPLE = "coui_md_ripple"
        const val KEY_SHOW_LAUNCHER_ICON = "show_launcher_icon"
        const val KEY_DISPLAY_SCALE = "display_scale"
        const val KEY_COMPACT_LAYOUT = "compact_layout"
        const val KEY_SHOW_BACK_TO_TOP_FAB = "show_back_to_top_fab"
        /** 修复 QS 面板上滑退出时反复复位重播动画（作用于 SystemUI）。 */
        const val KEY_FIX_QS_SWIPE_EXIT = "fix_qs_swipe_exit"
        /** 禁止 QS 磁贴播放回弹动画（作用于 SystemUI）。 */
        const val KEY_DISABLE_QS_BOUNCE = "disable_qs_bounce"
        /** 强制启用安卓14样式返回指示器（胶囊），无视安卓版本号（作用于 SystemUI）。 */
        const val KEY_FORCE_A14_BACK_INDICATOR = "force_a14_back_indicator"
        /** 强制启用安卓14样式电源菜单，无视安卓版本号（作用于 SystemUI）。 */
        const val KEY_FORCE_A14_POWER_MENU = "force_a14_power_menu"
        /** 详细日志：开启打印全部日志，关闭仅保留警告与错误。 */
        const val KEY_VERBOSE_LOG = "verbose_log"
        /** 莫奈取色优化（QS）：用本模块取色覆盖 SystemUI 的 QS 配色。 */
        const val KEY_MONET_QS_OPTIMIZE = "monet_qs_optimize"
        /** QS 遮罩不透明度（0~100）。 */
        const val KEY_QS_SCRIM_OPACITY = "qs_scrim_opacity"
        /** QS 遮罩染色浓度（0~100）。 */
        const val KEY_QS_SCRIM_CONCENTRATION = "qs_scrim_concentration"
        /** M3E 亮度条（B2 样式）开关。 */
        const val KEY_MONET_M3E_BRIGHTNESS = "monet_m3e_brightness"
        /** 安卓17样式 QS 磁贴展开卡片（独立浮层 + 连贯物理位移动画，作用于 SystemUI）。 */
        const val KEY_QS_TILE_DETAIL_CARD = "qs_tile_detail_card"
        /** ★ 新卡片三处注册①：NevisQS 面板总门控（作用于 SystemUI，重启生效）。 */
        const val KEY_NEVIS_QS_PANEL = "nevis_qs_panel"
        /** ★ 新卡片三处注册①：NevisQS 面板遮罩不透明度（总开关开启时接管 qs_scrim_opacity）。 */
        const val KEY_NEVIS_QS_SCRIM_OPACITY = "nevis_qs_scrim_opacity"
        /** ★ 新卡片三处注册①：NevisQS 面板遮罩染色浓度（总开关开启时接管 qs_scrim_concentration）。 */
        const val KEY_NEVIS_QS_SCRIM_CONCENTRATION = "nevis_qs_scrim_concentration"
        /** 自绘控制中心 4 列磁贴顺序（逗号分隔 ID，独立配置，不联动系统 QS）。 */
        const val KEY_NEVIS_QS_TILE_LAYOUT = "nevis_qs_tile_layout"
        /** 自绘控制中心磁贴外观：block=色块（M3E 大色块，默认），outline=线框（无字外框）。 */
        const val KEY_NEVIS_QS_TILE_STYLE = "nevis_qs_tile_style"
        const val QS_TILE_STYLE_BLOCK = "block"
        const val QS_TILE_STYLE_OUTLINE = "outline"
        /** ★ 新卡片三处注册①：M3E 样式 QS 磁贴图标（默认开启，仅作用于自绘 NevisQS 面板）。 */
        const val KEY_M3E_QS_TILE_ICON = "m3e_qs_tile_icon"
        /** QS 磁贴按压效果：amalor=Amalor 连通宽度按压（默认），none=关闭。 */
        const val KEY_NEVIS_QS_TILE_PRESS_EFFECT = "nevis_qs_tile_press_effect"
        const val QS_TILE_PRESS_AMALOR = "amalor"
        const val QS_TILE_PRESS_NONE = "none"
        /** QS 磁贴未启用态圆角（相对磁贴半边长 0~100%，G2 连续圆角计算）。 */
        const val KEY_NEVIS_QS_TILE_CORNER_INACTIVE = "nevis_qs_tile_corner_inactive"
        /** QS 磁贴启用态圆角（相对磁贴半边长 0~100%，G2 连续圆角计算）。 */
        const val KEY_NEVIS_QS_TILE_CORNER_ACTIVE = "nevis_qs_tile_corner_active"
        /** 圆角默认百分比：20dp / 约 43dp 半边长 ≈ 46%，保持既有 20dp 圆角观感。 */
        const val DEFAULT_QS_TILE_CORNER_PERCENT = 46
        /** QS 磁贴未启用态背景色透明度（0~100%）：0%=保持原色，100%=全透明。 */
        const val KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY = "nevis_qs_tile_bg_inactive_opacity"
        /** QS 磁贴已启用态背景色透明度（0~100%）：0%=保持原色，100%=全透明。 */
        const val KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY = "nevis_qs_tile_bg_active_opacity"
        /** ★ 新卡片三处注册①：磁贴背景：default=默认（色块/线框），liquid=液态玻璃。 */
        const val KEY_NEVIS_QS_TILE_BG_STYLE = "nevis_qs_tile_bg_style"
        const val QS_TILE_BG_DEFAULT = "default"
        const val QS_TILE_BG_LIQUID = "liquid"
        /** 液态玻璃参数键（对齐 clox droplet 参数，直写 committed + 广播即时生效）。 */
        const val KEY_QS_GLASS_BLUR = "nevis_qs_glass_blur"
        const val KEY_QS_GLASS_BLUR_RADIUS = "nevis_qs_glass_blur_radius"
        const val KEY_QS_GLASS_REFRACT = "nevis_qs_glass_refract"
        const val KEY_QS_GLASS_RIM = "nevis_qs_glass_rim"
        const val KEY_QS_GLASS_MAG = "nevis_qs_glass_mag"
        const val KEY_QS_GLASS_CHROMA = "nevis_qs_glass_chroma"
        const val KEY_QS_GLASS_TINT = "nevis_qs_glass_tint"
        const val KEY_QS_GLASS_RIM_LIGHT = "nevis_qs_glass_rim_light"
        const val KEY_QS_GLASS_SPEC = "nevis_qs_glass_spec"
        const val KEY_QS_GLASS_SHADOW = "nevis_qs_glass_shadow"
        const val KEY_QS_GLASS_SAMPLE_SCALE = "nevis_qs_glass_sample_scale"
        const val KEY_QS_GLASS_SAMPLE_FPS = "nevis_qs_glass_sample_fps"
        /** 采样遮罩层（预烧进玻璃背景帧）独立调节：不透明度 / 染色浓度 / 深浅色色调。 */
        const val KEY_QS_GLASS_SCRIM_OPACITY = "nevis_qs_glass_scrim_opacity"
        const val KEY_QS_GLASS_SCRIM_CONCENTRATION = "nevis_qs_glass_scrim_concentration"
        const val KEY_QS_GLASS_SCRIM_TONE = "nevis_qs_glass_scrim_tone"
        const val QS_GLASS_SCRIM_TONE_FOLLOW = 0
        const val QS_GLASS_SCRIM_TONE_DARK = 1
        const val QS_GLASS_SCRIM_TONE_LIGHT = 2
        val QS_GLASS_KEYS = listOf(
            KEY_QS_GLASS_BLUR, KEY_QS_GLASS_BLUR_RADIUS, KEY_QS_GLASS_REFRACT, KEY_QS_GLASS_RIM,
            KEY_QS_GLASS_MAG, KEY_QS_GLASS_CHROMA, KEY_QS_GLASS_TINT, KEY_QS_GLASS_RIM_LIGHT,
            KEY_QS_GLASS_SPEC, KEY_QS_GLASS_SHADOW, KEY_QS_GLASS_SAMPLE_SCALE, KEY_QS_GLASS_SAMPLE_FPS,
            KEY_QS_GLASS_SCRIM_OPACITY, KEY_QS_GLASS_SCRIM_CONCENTRATION, KEY_QS_GLASS_SCRIM_TONE,
        )
        /** 自绘控制中心状态栏对齐方式：right=居右（默认）、center=居中、left=居左。 */
        const val KEY_NEVIS_QS_STATUS_BAR_ALIGN = "nevis_qs_status_bar_align"
        const val QS_STATUS_BAR_ALIGN_RIGHT = "right"
        const val QS_STATUS_BAR_ALIGN_CENTER = "center"
        const val QS_STATUS_BAR_ALIGN_LEFT = "left"
        /** 状态栏居左/居右间隔（1~25，相对屏幕宽度比例，0%=贴对应边，默认 0）。 */
        const val KEY_NEVIS_QS_STATUS_BAR_OFFSET = "nevis_qs_status_bar_offset"
        /** 自绘状态栏大小倍率（0.5~3.0，默认 1x）：图标、时钟、日期与提示文字同步缩放。 */
        const val KEY_NEVIS_QS_STATUS_BAR_SCALE = "nevis_qs_status_bar_scale"
        /** 自绘状态栏行高（dp，16~64，默认 24）：图标、时钟、日期所在行的高度，随大小倍率等比缩放。 */
        const val KEY_NEVIS_QS_STATUS_BAR_HEIGHT = "nevis_qs_status_bar_height"
        /** 控制中心日期对齐方式：left=居左（默认）、center=居中、right=居右。 */
        const val KEY_NEVIS_QS_DATE_ALIGN = "nevis_qs_date_align"
        /** 日期居左/居右间隔（1~25，相对屏幕宽度比例，0%=贴对应边，默认 0）。 */
        const val KEY_NEVIS_QS_DATE_OFFSET = "nevis_qs_date_offset"
        /** 自绘状态栏电池百分比显示：inside=电池图标内（默认）、outside=电池图标外（右侧）、hidden=不显示。 */
        const val KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT = "nevis_qs_status_bar_battery_percent"
        const val QS_BATTERY_PERCENT_HIDDEN = "hidden"
        const val QS_BATTERY_PERCENT_INSIDE = "inside"
        const val QS_BATTERY_PERCENT_OUTSIDE = "outside"
        /** 自绘状态栏电池图标样式：solid=实心电量块（默认）、outline=旧版描边空心款。 */
        const val KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE = "nevis_qs_status_bar_battery_style"
        const val QS_BATTERY_STYLE_SOLID = "solid"
        const val QS_BATTERY_STYLE_OUTLINE = "outline"
        /** ★ 新卡片三处注册①：下拉 / 收起动画类型标记（多种动画统一放入同一 dropdown 选择）。 */
        const val KEY_SHADE_COLLAPSE_ANIM_TYPE = "shade_collapse_anim_type"
        /** 4 列网格内置 2×2 功能卡 spec：亮度+音量双竖条、媒体播放卡片（非系统 QSTile）。 */
        const val QS_SPECIAL_SLIDER = "nevis_slider"
        const val QS_SPECIAL_MEDIA = "nevis_media"
        /** 内置 2×2 功能卡默认顺序：左滑块、右媒体，固定 2×2，可拖拽移动但不可改尺寸。 */
        const val QS_SPECIAL_LAYOUT = "nevis_slider:2x2,nevis_media:2x2"
        val QS_SPECIAL_SPECS = setOf(QS_SPECIAL_SLIDER, QS_SPECIAL_MEDIA)
        /** 内置 2×2 功能卡在编辑态候选区的显示名（非系统 QSTile，需要自绘标签）。 */
        val QS_SPECIAL_LABELS_ZH = mapOf(
            QS_SPECIAL_SLIDER to "亮度与音量",
            QS_SPECIAL_MEDIA to "媒体播放器",
        )
        val QS_SPECIAL_LABELS_EN = mapOf(
            QS_SPECIAL_SLIDER to "Brightness & Volume",
            QS_SPECIAL_MEDIA to "Media player",
        )
        /** 4 列网格默认顺序：顶部两个 2×2 功能卡 + 12 项系统 QSTile（3 行）。 */
        const val DEFAULT_NEVIS_QS_TILE_LAYOUT =
            "nevis_slider:2x2,nevis_media:2x2,wifi,cell,bt,flashlight,sound,dnd,rotation,airplane,hotspot,battery,screenrecord,cast"
        /** 锁屏双击时钟息屏开关。 */
        const val KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP = "lock_double_tap_clock_sleep"
        /** Pixel 风格锁屏时钟（复刻 COE 两版）总开关。 */
        const val KEY_PIXEL_CLOCK = "pixel_clock"
        /** Pixel 风格锁屏时钟视觉风格：0=简洁可变字体数字，1=数字重叠双色渐变。 */
        const val KEY_PIXEL_CLOCK_STYLE = "pixel_clock_style"
        /** 时钟淡出动画总开关（解锁消亡时给全体锁屏控件叠加 alpha 淡出）。 */
        const val KEY_PIXEL_CLOCK_FADE_OUT = "pixel_clock_fade_out"
        /** 时钟淡出动画倍率（0~100；0=立即消失，100=1.00x 原速）。 */
        const val KEY_PIXEL_CLOCK_FADE_OUT_SCALE = "pixel_clock_fade_out_scale"
        /** 解锁界面背景不透明度总开关。 */
        const val KEY_UNLOCK_BG_OPACITY_ENABLED = "unlock_bg_opacity_enabled"
        /** 解锁界面背景不透明度（0~100）。 */
        const val KEY_UNLOCK_BG_OPACITY = "unlock_bg_opacity"
        /** 解锁界面背景模糊壁纸开关。 */
        const val KEY_UNLOCK_BG_BLUR = "unlock_bg_blur"
        /** 解锁界面背景遮罩莫奈取色开关。 */
        const val KEY_UNLOCK_BG_MONET = "unlock_bg_monet"
        /** 解锁界面背景模糊半径目标值（0~150 px）。 */
        const val KEY_UNLOCK_BG_BLUR_RADIUS = "unlock_bg_blur_radius"
        /** 解锁界面背景遮罩染色浓度（0~100）。 */
        const val KEY_UNLOCK_BG_MONET_CONCENTRATION = "unlock_bg_monet_concentration"
        /** 锁屏壁纸遮罩不透明度（-1=跟随系统，0~100 绝对值，越高越暗）。 */
        const val KEY_LOCKSCREEN_SCRIM_OPACITY = "lockscreen_scrim_opacity"
        /** OnyxUI Home「应用启动模糊」强度（-1=跟随系统，0~150 直接为 px，作用于桌面进程）。 */
        const val KEY_LAUNCHER_APP_BLUR = "launcher_app_launch_blur"
        /** 返回桌面模糊半径（旧键，迁移用，勿删）。 */
        const val KEY_LAUNCHER_HOME_BLUR_RADIUS = "launcher_return_home_blur_radius"
        /** 最近任务模糊半径（旧键，迁移用，勿删）。 */
        const val KEY_LAUNCHER_RECENT_BLUR_RADIUS = "launcher_recent_tasks_blur_radius"
        /** 返回桌面 / 最近任务 / 应用抽屉 共用壁纸模糊半径（-1=跟随系统，0~150 直接为 px，作用于桌面进程）。 */
        const val KEY_LAUNCHER_BLUR_RADIUS = "launcher_blur_radius"
        /** 划卡结束进程应用白名单（\n 分隔包名，作用于桌面进程）。 */
        const val KEY_LAUNCHER_SWIPE_KILL_PACKAGES = "launcher_swipe_kill_packages"
        // ---- 253/255：OnyxUI Home 图标动画（-1=跟随系统）----
        // ---- 启动组：$6 listener，三条属性各自独立的贝塞尔初曲度/末曲度（单调无回弹）----
        // key 名沿用历史 STIFFNESS/DAMPING（持久化兼容）；STIFFNESS 槽=初曲度，DAMPING 槽=末曲度。
        /** 启动·X轴位移·初曲度（0~100，-1=跟随系统）。hook 读此键生成 mDx 贝塞尔插值器。 */
        const val KEY_START_X_STIFFNESS = "start_x_stiffness"
        /** 启动·X轴位移·末曲度（0~100，-1=跟随系统）。 */
        const val KEY_START_X_DAMPING = "start_x_damping"
        /** 启动·Y轴位移·初曲度（0~100，-1=跟随系统）。hook 读此键生成 mDy 贝塞尔插值器。 */
        const val KEY_START_Y_STIFFNESS = "start_y_stiffness"
        /** 启动·Y轴位移·末曲度（0~100，-1=跟随系统）。 */
        const val KEY_START_Y_DAMPING = "start_y_damping"
        /** 启动·窗口缩放·初曲度（0~100，-1=跟随系统）。hook 读此键生成 mScale 贝塞尔插值器。 */
        const val KEY_START_SCALE_STIFFNESS = "start_scale_stiffness"
        /** 启动·窗口缩放·末曲度（0~100，-1=跟随系统）。 */
        const val KEY_START_SCALE_DAMPING = "start_scale_damping"
        // ---- 270：控制点横向位置 + 每条曲线独立时长（三组并行，总时长取 max）----
        const val KEY_START_X_CURVE_X1 = "start_x_curve_x1"
        const val KEY_START_X_CURVE_X2 = "start_x_curve_x2"
        const val KEY_START_X_DURATION = "start_x_duration"
        const val KEY_START_Y_CURVE_X1 = "start_y_curve_x1"
        const val KEY_START_Y_CURVE_X2 = "start_y_curve_x2"
        const val KEY_START_Y_DURATION = "start_y_duration"
        const val KEY_START_SCALE_CURVE_X1 = "start_scale_curve_x1"
        const val KEY_START_SCALE_CURVE_X2 = "start_scale_curve_x2"
        const val KEY_START_SCALE_DURATION = "start_scale_duration"
        /** 启动·动画速度倍率（历史兼容键，UI 已移除）。 */
        const val KEY_LAUNCHER_ICON_ANIM_OPEN_DURATION = "launcher_icon_anim_open_duration"
        // ---- 一般组 ----
        /** 图标淡入淡出速度倍率（10~200，-1=跟随系统）。作用于 $6.mIconAlpha。 */
        const val KEY_LAUNCHER_ICON_ANIM_ICON_FADE = "launcher_icon_anim_icon_fade"
        /** 窗口圆角过渡速度倍率（10~300，-1=跟随系统）。作用于 $6.mCroppedSize/mWindowRadius。 */
        const val KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION = "launcher_icon_anim_reveal_duration"
        /** 【已废弃】原退出速度键，语义已并入退出组动画速度，保留常量兼容旧持久化数据。 */
        const val KEY_LAUNCHER_ICON_ANIM_CLOSE_DURATION = "launcher_icon_anim_close_duration"
        /** 【已废弃】原贝塞尔曲线键（启动/退出/横坐标），语义已替换为刚度/阻尼，保留常量兼容旧持久化数据。 */
        const val KEY_LAUNCHER_START_X_CURVE = "launcher_start_x_curve"
        const val KEY_LAUNCHER_START_X_SPRING = "launcher_start_x_spring"
        const val KEY_LAUNCHER_ICON_ANIM_CURVE = "launcher_icon_anim_curve"
        const val KEY_LAUNCHER_ICON_ANIM_SPRING = "launcher_icon_anim_spring"
        const val KEY_LAUNCHER_START_SCALE_CURVE = "launcher_start_scale_curve"
        const val KEY_LAUNCHER_START_SCALE_SPRING = "launcher_start_scale_spring"
        const val KEY_LAUNCHER_ANIM_CURVE_X1 = "launcher_anim_curve_x1"
        const val KEY_LAUNCHER_ANIM_CURVE_X2 = "launcher_anim_curve_x2"
        /** 【已废弃】原启动位移曲线独立键，保留常量兼容。 */
        const val KEY_LAUNCHER_ICON_ANIM_MOVE_CURVE = "launcher_icon_anim_move_curve"
        /** 【已废弃】原启动位移曲线末曲度键。 */
        const val KEY_LAUNCHER_ICON_ANIM_MOVE_SPRING = "launcher_icon_anim_move_spring"
        // ---- 退出组：三条独立弹簧的刚度/阻尼（RectFSpringAnim），各自独立不串改 ----
        /** 退出·X轴位移·刚度（0~100，-1=跟随系统）。 */
        const val KEY_EXIT_X_STIFFNESS = "exit_x_stiffness"
        /** 退出·X轴位移·阻尼（0~100，-1=跟随系统）。 */
        const val KEY_EXIT_X_DAMPING = "exit_x_damping"
        /** 退出·Y轴位移·刚度（0~100，-1=跟随系统）。 */
        const val KEY_EXIT_Y_STIFFNESS = "exit_y_stiffness"
        /** 退出·Y轴位移·阻尼（0~100，-1=跟随系统）。 */
        const val KEY_EXIT_Y_DAMPING = "exit_y_damping"
        /** 退出·窗口缩放·刚度（0~100，-1=跟随系统）。 */
        const val KEY_EXIT_SCALE_STIFFNESS = "exit_scale_stiffness"
        /** 退出·窗口缩放·阻尼（0~100，-1=跟随系统）。 */
        const val KEY_EXIT_SCALE_DAMPING = "exit_scale_damping"
        /** 退出·速度倍率（home alpha 淡入时长，10~200，-1=跟随系统）。 */
        const val KEY_EXIT_SPEED = "exit_speed"
        /** 触摸不打断退出动画（Boolean，默认 false）：拦截新触摸触发的 RectFSpringAnim.cancel，让退出动画播完。作用于桌面进程。 */
        const val KEY_EXIT_ANIM_TOUCH_KEEP = "exit_anim_touch_keep"
        /** 图标并行动画（Boolean，默认 false）：仅「触摸不打断退出动画」开启时显示。
         *  开启后，退出动画播放期间点击桌面图标打开新应用不再强制销毁旧动画，允许两个图标动画同时播放。
         *  桌面进程读取；因原生 FloatingIconView 用静态 sIconLoadResult + ViewCache 复用池，
         *  并行期间可能出现图标错乱/复位，属于「尝试并行」的实验性开关。 */
        const val KEY_EXIT_ICON_PARALLEL_ANIM = "exit_icon_parallel_anim"
        // ---- 图标增强（桌面进程，默认关闭，走 pending → 重启桌面生效）----
        /** 非自适应图标强制放大盖满图标容器（Boolean，默认 false）。 */
        const val KEY_ICON_FILL_LEGACY = "icon_fill_legacy"
        /** 自适应图标背景颜色取应用图标主色（Boolean，默认 false）。 */
        const val KEY_ICON_BG_FROM_ICON = "icon_bg_from_icon"
        /** 非自适应图标退出动画完全跟随背景、取消前景视差（Boolean，默认 false）。总开关。 */
        const val KEY_ICON_EXIT_FOLLOW_BG = "icon_exit_follow_bg"
        /** 铺满非自适应图标的缩放倍率（百分比 50~100，85=默认，100=完全盖满容器；仅在铺满开关开启时显示）。 */
        const val KEY_ICON_FILL_LEGACY_SCALE = "icon_fill_legacy_scale"
        /** 图标主色背景仅对非自适应图标染色（Boolean，默认 false；染色开关开启时的子开关）。 */
        const val KEY_ICON_BG_FROM_ICON_LEGACY_ONLY = "icon_bg_from_icon_legacy_only"
        /** 背景取色模式（Int：0=整体主色，1=四周颜色；染色开关开启时的分段按钮）。 */
        const val KEY_ICON_BG_COLOR_MODE = "icon_bg_color_mode"
        /** 退出·滑行摩擦系数（fling friction，-1=跟随系统，10~500 → 0.10~5.00）。 */
        const val KEY_EXIT_FLING_FRICTION = "exit_fling_friction"
        /** 退出·上抛力度（Y 速度传导倍率，-1=跟随系统，10~500 → 0.10~5.00）。 */
        const val KEY_EXIT_THROW_FORCE = "exit_throw_force"
        /** Launcher 图标动画总门控（默认关闭）：所有桌面动画数值子项均在 hook 侧先判此键。 */
        const val KEY_LAUNCHER_ICON_ANIM = "launcher_icon_anim"
        /** 亮度条线性调节（作用于 SystemUI 进程，改动走 pending 门控，确认应用后生效）。 */
        const val KEY_BRIGHTNESS_LINEAR = "brightness_linear"
        /** 禁用 FLAG_SECURE（照搬 LSPosed/DisableFlagSecure），默认关闭、拨动即时生效。 */
        const val KEY_DISABLE_FLAG_SECURE = "disable_flag_secure"
        // ---- 状态栏功能组（「系统界面 → 状态栏」页）----
        /** 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色（Boolean 开关，默认 false）。 */
        const val KEY_STATUSBAR_BLACK_ON_LIGHT = "statusbar_black_on_light"
        /** 242：状态栏控件居中（Boolean 开关，默认 false）。Hook 侧用同名读取。 */
        const val KEY_STATUSBAR_CENTER_ITEMS = "statusbar_center_items"
        /** 充电时长按状态栏右侧显示电池信息总开关（Boolean，默认 false）。 */
        const val KEY_STATUSBAR_CHARGING_INFO = "statusbar_charging_info"
        /** 充电信息显示时长（秒）：1~15，0=永久。数值项不登记 SCOPE_TAGS，hook 实时读 committed。 */
        const val KEY_STATUSBAR_CHARGING_INFO_DURATION = "statusbar_charging_info_duration"
        /** 260：自定义跨 Activity 动画总开关（改名自 key_miui_activity_transition，防认错；作用于 system_server）。 */
        const val KEY_CUSTOM_ACTIVITY_TRANSITION = "custom_activity_transition"
        // ---- 自定义跨 Activity 动画数值（system_server 直读 committed，热重载）----
        const val KEY_AT_PRESET = "at_preset"
        /** 预设卡片描述用：套用预设后是否手动改过任一数值（改过则显示「自定义」）。 */
        const val KEY_AT_CUSTOMIZED = "at_customized"
        // 进入动画（OPEN）：新页起点可调，落点固定系统原生 (0,0,100%)。
        const val KEY_AT_OPEN_FROM_X = "at_open_from_x"
        const val KEY_AT_OPEN_FROM_Y = "at_open_from_y"
        const val KEY_AT_OPEN_SCALE = "at_open_scale"
        const val KEY_AT_OPEN_PARALLAX_SCALE = "at_open_parallax_scale"
        const val KEY_AT_OPEN_PARALLAX_X = "at_open_parallax_x"
        const val KEY_AT_OPEN_PARALLAX_Y = "at_open_parallax_y"
        /** 进入·前景页（新页）淡入倍率（1~100，100=1.00x）。时长=前景曲线总时长×倍率。 */
        const val KEY_AT_OPEN_MAIN_FADE = "at_open_main_fade"
        /** 进入·下层页（旧页）淡变倍率（1~100）。时长=下层曲线总时长×倍率。 */
        const val KEY_AT_OPEN_FADE = "at_open_fade"
        /** 进入·前景页淡变起点不透明度（0~100，落点恒 100）。 */
        const val KEY_AT_OPEN_MAIN_ALPHA_FROM = "at_open_main_alpha_from"
        /** 进入·下层页淡变落点不透明度（0~100，起点恒 100）。 */
        const val KEY_AT_OPEN_PAR_ALPHA_TO = "at_open_par_alpha_to"
        // 退出动画（CLOSE）：当前页落点可调，起点固定系统原生 (0,0,100%)。
        const val KEY_AT_CLOSE_TO_X = "at_close_to_x"
        const val KEY_AT_CLOSE_TO_Y = "at_close_to_y"
        const val KEY_AT_CLOSE_SCALE = "at_close_scale"
        const val KEY_AT_CLOSE_PARALLAX_SCALE = "at_close_parallax_scale"
        const val KEY_AT_CLOSE_PARALLAX_X = "at_close_parallax_x"
        const val KEY_AT_CLOSE_PARALLAX_Y = "at_close_parallax_y"
        /** 退出·前景页（当前页）淡出倍率（1~100，100=1.00x）。时长=前景曲线总时长×倍率。 */
        const val KEY_AT_CLOSE_MAIN_FADE = "at_close_main_fade"
        /** 退出·下层页淡变倍率（1~100）。时长=下层曲线总时长×倍率。 */
        const val KEY_AT_CLOSE_FADE = "at_close_fade"
        /** 退出·前景页淡变落点不透明度（0~100，起点恒 100）。 */
        const val KEY_AT_CLOSE_MAIN_ALPHA_TO = "at_close_main_alpha_to"
        /** 退出·下层页淡变起点不透明度（0~100，落点恒 100）。 */
        const val KEY_AT_CLOSE_PAR_ALPHA_FROM = "at_close_par_alpha_from"
        // 曲线：4 段各自独立（进入新页 / 进入视差 / 退出当前页 / 退出下层页），均为贝塞尔。
        // 进入·新页
        const val KEY_AT_OPEN_MAIN_BEZIER_X1 = "open_main_bezier_x1"
        const val KEY_AT_OPEN_MAIN_BEZIER_Y1 = "open_main_bezier_y1"
        const val KEY_AT_OPEN_MAIN_BEZIER_X2 = "open_main_bezier_x2"
        const val KEY_AT_OPEN_MAIN_BEZIER_Y2 = "open_main_bezier_y2"
        const val KEY_AT_OPEN_MAIN_DURATION = "open_main_duration"
        // 进入·旧页视差
        const val KEY_AT_OPEN_PAR_BEZIER_X1 = "open_par_bezier_x1"
        const val KEY_AT_OPEN_PAR_BEZIER_Y1 = "open_par_bezier_y1"
        const val KEY_AT_OPEN_PAR_BEZIER_X2 = "open_par_bezier_x2"
        const val KEY_AT_OPEN_PAR_BEZIER_Y2 = "open_par_bezier_y2"
        const val KEY_AT_OPEN_PAR_DURATION = "open_par_duration"
        // 退出·当前页
        const val KEY_AT_CLOSE_MAIN_BEZIER_X1 = "close_main_bezier_x1"
        const val KEY_AT_CLOSE_MAIN_BEZIER_Y1 = "close_main_bezier_y1"
        const val KEY_AT_CLOSE_MAIN_BEZIER_X2 = "close_main_bezier_x2"
        const val KEY_AT_CLOSE_MAIN_BEZIER_Y2 = "close_main_bezier_y2"
        const val KEY_AT_CLOSE_MAIN_DURATION = "close_main_duration"
        // 退出·下层页
        const val KEY_AT_CLOSE_PAR_BEZIER_X1 = "close_par_bezier_x1"
        const val KEY_AT_CLOSE_PAR_BEZIER_Y1 = "close_par_bezier_y1"
        const val KEY_AT_CLOSE_PAR_BEZIER_X2 = "close_par_bezier_x2"
        const val KEY_AT_CLOSE_PAR_BEZIER_Y2 = "close_par_bezier_y2"
        const val KEY_AT_CLOSE_PAR_DURATION = "close_par_duration"
        // 旋转 + 锚点（复用「屏幕旋转动画」写法）：4 段各自独立。
        // 旋转角=绝对角度（正数跟随系统方向、不叠加系统默认），-180~180 度。
        // 锚点=相对自身中心的倍率偏移，0=中心，±100=±1 倍自身宽高，范围 -3x~3x（±300）；
        // 旋转与缩放共用本段锚点作为 pivot（与 ScreenRotationHooks 严格同构）。
        const val KEY_AT_OPEN_MAIN_ROTATE = "at_open_main_rotate"
        const val KEY_AT_OPEN_MAIN_PIVOT_X = "at_open_main_pivot_x"
        const val KEY_AT_OPEN_MAIN_PIVOT_Y = "at_open_main_pivot_y"
        const val KEY_AT_OPEN_PAR_ROTATE = "at_open_par_rotate"
        const val KEY_AT_OPEN_PAR_PIVOT_X = "at_open_par_pivot_x"
        const val KEY_AT_OPEN_PAR_PIVOT_Y = "at_open_par_pivot_y"
        const val KEY_AT_CLOSE_MAIN_ROTATE = "at_close_main_rotate"
        const val KEY_AT_CLOSE_MAIN_PIVOT_X = "at_close_main_pivot_x"
        const val KEY_AT_CLOSE_MAIN_PIVOT_Y = "at_close_main_pivot_y"
        const val KEY_AT_CLOSE_PAR_ROTATE = "at_close_par_rotate"
        const val KEY_AT_CLOSE_PAR_PIVOT_X = "at_close_par_pivot_x"
        const val KEY_AT_CLOSE_PAR_PIVOT_Y = "at_close_par_pivot_y"
        /** 【已废弃】原转场诊断日志开关；UI 已删除，hook 门控迁至 KEY_VERBOSE_LOG。键保留仅为兼容旧偏好数据。 */
        const val KEY_AT_DIAG = "at_diag"
        const val KEY_CUSTOM_TASK_TRANSITION = "custom_task_transition"
        // ---- 自定义跨 Task 动画数值（system_server 直读 committed，热重载）----
        const val KEY_TT_PRESET = "tt_preset"
        /** 预设卡片描述用：套用预设后是否手动改过任一数值（改过则显示「自定义」）。 */
        const val KEY_TT_CUSTOMIZED = "tt_customized"
        /**
         * 跨 Task 动画期间是否显示壁纸（0/1）。0=框架按纯黑背景填充（旧行为），
         * 1=给窗口动画置 Animation#setShowWallpaper(true)，露出桌面壁纸（原生观感）。
         * hook 每次转场 readInt 实时读取，默认 1（开）。
         */
        const val KEY_TT_SHOW_WALLPAPER = "tt_show_wallpaper"
        /**
         * 跨 Task 动画的 Activity 窗口圆角（0/1）。0=不调用 setHasRoundedCorners，
         * 1=调用（框架按系统设置注入圆角）。hook 每次转场 readInt 实时读取，默认 1（开）。
         */
        const val KEY_TT_ROUNDED_CORNERS = "tt_rounded_corners"
        // 进入动画（OPEN）：新页起点可调，落点固定系统原生 (0,0,100%)。
        const val KEY_TT_OPEN_FROM_X = "tt_open_from_x"
        const val KEY_TT_OPEN_FROM_Y = "tt_open_from_y"
        const val KEY_TT_OPEN_SCALE = "tt_open_scale"
        const val KEY_TT_OPEN_PARALLAX_SCALE = "tt_open_parallax_scale"
        const val KEY_TT_OPEN_PARALLAX_X = "tt_open_parallax_x"
        const val KEY_TT_OPEN_PARALLAX_Y = "tt_open_parallax_y"
        /** 进入·前景页（新页）淡入倍率（1~100，100=1.00x）。时长=前景曲线总时长×倍率。 */
        const val KEY_TT_OPEN_MAIN_FADE = "tt_open_main_fade"
        /** 进入·下层页（旧页）淡变倍率（1~100）。时长=下层曲线总时长×倍率。 */
        const val KEY_TT_OPEN_FADE = "tt_open_fade"
        /** 进入·前景页淡变起点不透明度（0~100，落点恒 100）。 */
        const val KEY_TT_OPEN_MAIN_ALPHA_FROM = "tt_open_main_alpha_from"
        /** 进入·下层页淡变落点不透明度（0~100，起点恒 100）。 */
        const val KEY_TT_OPEN_PAR_ALPHA_TO = "tt_open_par_alpha_to"
        // 退出动画（CLOSE）：当前页落点可调，起点固定系统原生 (0,0,100%)。
        const val KEY_TT_CLOSE_TO_X = "tt_close_to_x"
        const val KEY_TT_CLOSE_TO_Y = "tt_close_to_y"
        const val KEY_TT_CLOSE_SCALE = "tt_close_scale"
        const val KEY_TT_CLOSE_PARALLAX_SCALE = "tt_close_parallax_scale"
        const val KEY_TT_CLOSE_PARALLAX_X = "tt_close_parallax_x"
        const val KEY_TT_CLOSE_PARALLAX_Y = "tt_close_parallax_y"
        /** 退出·前景页（当前页）淡出倍率（1~100，100=1.00x）。时长=前景曲线总时长×倍率。 */
        const val KEY_TT_CLOSE_MAIN_FADE = "tt_close_main_fade"
        /** 退出·下层页淡变倍率（1~100）。时长=下层曲线总时长×倍率。 */
        const val KEY_TT_CLOSE_FADE = "tt_close_fade"
        /** 退出·前景页淡变落点不透明度（0~100，起点恒 100）。 */
        const val KEY_TT_CLOSE_MAIN_ALPHA_TO = "tt_close_main_alpha_to"
        /** 退出·下层页淡变起点不透明度（0~100，落点恒 100）。 */
        const val KEY_TT_CLOSE_PAR_ALPHA_FROM = "tt_close_par_alpha_from"
        // 曲线：4 段各自独立（进入新页 / 进入视差 / 退出当前页 / 退出下层页），均为贝塞尔。
        // 进入·新页
        const val KEY_TT_OPEN_MAIN_BEZIER_X1 = "tt_open_main_bezier_x1"
        const val KEY_TT_OPEN_MAIN_BEZIER_Y1 = "tt_open_main_bezier_y1"
        const val KEY_TT_OPEN_MAIN_BEZIER_X2 = "tt_open_main_bezier_x2"
        const val KEY_TT_OPEN_MAIN_BEZIER_Y2 = "tt_open_main_bezier_y2"
        const val KEY_TT_OPEN_MAIN_DURATION = "tt_open_main_duration"
        // 进入·旧页视差
        const val KEY_TT_OPEN_PAR_BEZIER_X1 = "tt_open_par_bezier_x1"
        const val KEY_TT_OPEN_PAR_BEZIER_Y1 = "tt_open_par_bezier_y1"
        const val KEY_TT_OPEN_PAR_BEZIER_X2 = "tt_open_par_bezier_x2"
        const val KEY_TT_OPEN_PAR_BEZIER_Y2 = "tt_open_par_bezier_y2"
        const val KEY_TT_OPEN_PAR_DURATION = "tt_open_par_duration"
        // 退出·当前页
        const val KEY_TT_CLOSE_MAIN_BEZIER_X1 = "tt_close_main_bezier_x1"
        const val KEY_TT_CLOSE_MAIN_BEZIER_Y1 = "tt_close_main_bezier_y1"
        const val KEY_TT_CLOSE_MAIN_BEZIER_X2 = "tt_close_main_bezier_x2"
        const val KEY_TT_CLOSE_MAIN_BEZIER_Y2 = "tt_close_main_bezier_y2"
        const val KEY_TT_CLOSE_MAIN_DURATION = "tt_close_main_duration"
        // 退出·下层页
        const val KEY_TT_CLOSE_PAR_BEZIER_X1 = "tt_close_par_bezier_x1"
        const val KEY_TT_CLOSE_PAR_BEZIER_Y1 = "tt_close_par_bezier_y1"
        const val KEY_TT_CLOSE_PAR_BEZIER_X2 = "tt_close_par_bezier_x2"
        const val KEY_TT_CLOSE_PAR_BEZIER_Y2 = "tt_close_par_bezier_y2"
        const val KEY_TT_CLOSE_PAR_DURATION = "tt_close_par_duration"
        // 旋转 + 锚点（复用「屏幕旋转动画」写法）：4 段各自独立。
        // 旋转角=绝对角度（正数跟随系统方向、不叠加系统默认），-180~180 度。
        // 锚点=相对自身中心的倍率偏移，0=中心，±100=±1 倍自身宽高，范围 -3x~3x（±300）；
        // 旋转与缩放共用本段锚点作为 pivot（与 ScreenRotationHooks 严格同构）。
        const val KEY_TT_OPEN_MAIN_ROTATE = "tt_open_main_rotate"
        const val KEY_TT_OPEN_MAIN_PIVOT_X = "tt_open_main_pivot_x"
        const val KEY_TT_OPEN_MAIN_PIVOT_Y = "tt_open_main_pivot_y"
        const val KEY_TT_OPEN_PAR_ROTATE = "tt_open_par_rotate"
        const val KEY_TT_OPEN_PAR_PIVOT_X = "tt_open_par_pivot_x"
        const val KEY_TT_OPEN_PAR_PIVOT_Y = "tt_open_par_pivot_y"
        const val KEY_TT_CLOSE_MAIN_ROTATE = "tt_close_main_rotate"
        const val KEY_TT_CLOSE_MAIN_PIVOT_X = "tt_close_main_pivot_x"
        const val KEY_TT_CLOSE_MAIN_PIVOT_Y = "tt_close_main_pivot_y"
        const val KEY_TT_CLOSE_PAR_ROTATE = "tt_close_par_rotate"
        const val KEY_TT_CLOSE_PAR_PIVOT_X = "tt_close_par_pivot_x"
        const val KEY_TT_CLOSE_PAR_PIVOT_Y = "tt_close_par_pivot_y"
        /** 【已废弃】原转场诊断日志开关；UI 已删除，hook 门控迁至 KEY_VERBOSE_LOG。键保留仅为兼容旧偏好数据。 */
        const val KEY_TT_DIAG = "tt_diag"

        // ---- 亮屏解锁进入应用界面动画（su_ 前缀，独立一套，作用于 system_server keyguard transit 20/21）----
        /** 亮屏解锁进入应用界面动画总开关（默认关，system_server）。 */
        const val KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM = "custom_screen_on_unlock_anim"
        /** 预设：0=MIUI（0.4.76 更新）、1=旋转落下。 */
        const val KEY_SU_PRESET = "su_preset"
        /** 套用预设后是否手改过任一数值。 */
        const val KEY_SU_CUSTOMIZED = "su_customized"
        // 单段动画参数：只调起点，落点固定系统原生 (0,0,100%,0°,100%)。
        const val KEY_SU_FROM_X = "su_from_x"
        const val KEY_SU_FROM_Y = "su_from_y"
        const val KEY_SU_SCALE = "su_scale"
        const val KEY_SU_ROTATE = "su_rotate"
        const val KEY_SU_PIVOT_X = "su_pivot_x"
        const val KEY_SU_PIVOT_Y = "su_pivot_y"
        const val KEY_SU_ALPHA = "su_alpha"
        const val KEY_SU_FADE = "su_fade"
        const val KEY_SU_BX1 = "su_bx1"
        const val KEY_SU_BY1 = "su_by1"
        const val KEY_SU_BX2 = "su_bx2"
        const val KEY_SU_BY2 = "su_by2"
        const val KEY_SU_DUR = "su_dur"
        // ---- 息屏解锁进入应用界面动画（so_ 前缀，独立一套，作用于 system_server keyguard transit 20/21）----
        /** 息屏解锁进入应用界面动画总开关（默认关，system_server）。 */
        const val KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM = "custom_screen_off_unlock_anim"
        /** 预设：0=MIUI（0.4.76 更新）、1=旋转落下。 */
        const val KEY_SO_PRESET = "so_preset"
        /** 套用预设后是否手改过任一数值。 */
        const val KEY_SO_CUSTOMIZED = "so_customized"
        // 单段动画参数：只调起点，落点固定系统原生 (0,0,100%,0°,100%)。
        const val KEY_SO_FROM_X = "so_from_x"
        const val KEY_SO_FROM_Y = "so_from_y"
        const val KEY_SO_SCALE = "so_scale"
        const val KEY_SO_ROTATE = "so_rotate"
        const val KEY_SO_PIVOT_X = "so_pivot_x"
        const val KEY_SO_PIVOT_Y = "so_pivot_y"
        const val KEY_SO_ALPHA = "so_alpha"
        const val KEY_SO_FADE = "so_fade"
        const val KEY_SO_BX1 = "so_bx1"
        const val KEY_SO_BY1 = "so_by1"
        const val KEY_SO_BX2 = "so_bx2"
        const val KEY_SO_BY2 = "so_by2"
        const val KEY_SO_DUR = "so_dur"

        // ---- 自定义旋转动画（独立一套，作用于整屏旋转 + 同 Task 跨 Activity 窗口过渡）----
        /** 旋转动画总开关（默认关，system_server）。 */
        const val KEY_CUSTOM_ROTATION_ANIM = "custom_rotation_anim"
        /** 预设：0=大风车模板（默认槽位）、1=缩放（0.4.76 更新），hook 直接套用对应数值。 */
        const val KEY_RA_PRESET = "ra_preset"
        /** 套用预设后是否手改过数值。 */
        const val KEY_RA_CUSTOMIZED = "ra_customized"
        // 90°旋转·进入层(新方向显示层)
        const val KEY_RA_S90E_FROM_X = "ra_s90e_from_x"
        const val KEY_RA_S90E_FROM_Y = "ra_s90e_from_y"
        const val KEY_RA_S90E_SCALE = "ra_s90e_scale"
        const val KEY_RA_S90E_ROTATE = "ra_s90e_rotate"
        const val KEY_RA_S90E_ALPHA = "ra_s90e_alpha"
        const val KEY_RA_S90E_FADE = "ra_s90e_fade"
        const val KEY_RA_S90E_BX1 = "ra_s90e_bx1"
        const val KEY_RA_S90E_BY1 = "ra_s90e_by1"
        const val KEY_RA_S90E_BX2 = "ra_s90e_bx2"
        const val KEY_RA_S90E_BY2 = "ra_s90e_by2"
        const val KEY_RA_S90E_DUR = "ra_s90e_dur"
        // 90°旋转·退出层(旧截图层)
        const val KEY_RA_S90X_FROM_X = "ra_s90x_from_x"
        const val KEY_RA_S90X_FROM_Y = "ra_s90x_from_y"
        const val KEY_RA_S90X_SCALE = "ra_s90x_scale"
        const val KEY_RA_S90X_ROTATE = "ra_s90x_rotate"
        const val KEY_RA_S90X_ALPHA = "ra_s90x_alpha"
        const val KEY_RA_S90X_FADE = "ra_s90x_fade"
        const val KEY_RA_S90X_BX1 = "ra_s90x_bx1"
        const val KEY_RA_S90X_BY1 = "ra_s90x_by1"
        const val KEY_RA_S90X_BX2 = "ra_s90x_bx2"
        const val KEY_RA_S90X_BY2 = "ra_s90x_by2"
        const val KEY_RA_S90X_DUR = "ra_s90x_dur"
        // 180°旋转·进入层(新方向显示层)
        const val KEY_RA_S180E_FROM_X = "ra_s180e_from_x"
        const val KEY_RA_S180E_FROM_Y = "ra_s180e_from_y"
        const val KEY_RA_S180E_SCALE = "ra_s180e_scale"
        const val KEY_RA_S180E_ROTATE = "ra_s180e_rotate"
        const val KEY_RA_S180E_ALPHA = "ra_s180e_alpha"
        const val KEY_RA_S180E_FADE = "ra_s180e_fade"
        const val KEY_RA_S180E_BX1 = "ra_s180e_bx1"
        const val KEY_RA_S180E_BY1 = "ra_s180e_by1"
        const val KEY_RA_S180E_BX2 = "ra_s180e_bx2"
        const val KEY_RA_S180E_BY2 = "ra_s180e_by2"
        const val KEY_RA_S180E_DUR = "ra_s180e_dur"
        // 180°旋转·退出层(旧截图层)
        const val KEY_RA_S180X_FROM_X = "ra_s180x_from_x"
        const val KEY_RA_S180X_FROM_Y = "ra_s180x_from_y"
        const val KEY_RA_S180X_SCALE = "ra_s180x_scale"
        const val KEY_RA_S180X_ROTATE = "ra_s180x_rotate"
        const val KEY_RA_S180X_ALPHA = "ra_s180x_alpha"
        const val KEY_RA_S180X_FADE = "ra_s180x_fade"
        const val KEY_RA_S180X_BX1 = "ra_s180x_bx1"
        const val KEY_RA_S180X_BY1 = "ra_s180x_by1"
        const val KEY_RA_S180X_BX2 = "ra_s180x_bx2"
        const val KEY_RA_S180X_BY2 = "ra_s180x_by2"
        const val KEY_RA_S180X_DUR = "ra_s180x_dur"
        // 旋转锚点：相对卡片中心的位移倍率，90/180 × 进入/退出各一组
        const val KEY_RA_S90E_PIVOT_X = "ra_s90e_pivot_x"
        const val KEY_RA_S90E_PIVOT_Y = "ra_s90e_pivot_y"
        const val KEY_RA_S90X_PIVOT_X = "ra_s90x_pivot_x"
        const val KEY_RA_S90X_PIVOT_Y = "ra_s90x_pivot_y"
        const val KEY_RA_S180E_PIVOT_X = "ra_s180e_pivot_x"
        const val KEY_RA_S180E_PIVOT_Y = "ra_s180e_pivot_y"
        const val KEY_RA_S180X_PIVOT_X = "ra_s180x_pivot_x"
        const val KEY_RA_S180X_PIVOT_Y = "ra_s180x_pivot_y"
        // ★ 241：KEY_STATUSBAR_HEIGHT_DP / KEY_STATUSBAR_ICON_SCALE_X100 随功能删除；
        //   旧偏好中若残留这两个键，已无任何 Hook 读取，属于无害历史数据，不做迁移。

        /**
         * 配置 schema 版本键（写在 nevis_prefs，Hook 侧用同名读取）。
         * 用于一次性迁移「跟随系统」哨兵值 0 → -1，避免升级后 Hook 把旧默认值 0 误读成真实值。
         */
        const val PREFS_SCHEMA_VERSION = "nevis_prefs_schema_version"

        /** 当前 schema 版本。=1 表示「跟随系统」哨兵已统一为 -1（旧版用 0 表示跟随系统）。 */
        const val SCHEMA_VERSION_CURRENT = 1

        /**
         * ★ 跨 Activity 动画位移单位 dp→屏幕倍率 的一次性迁移标记（与通用 schema 版本解耦，
         * 便于单独演进）。旧版位移存 dp（如 220/-55），新版语义为「%屏宽/高」（100=1.00x）。
         * 单位语义完全不同且旧值依赖设备密度无法可靠换算，故迁移时把这些位移键重置为
         * 新倍率默认值；幂等，迁移过一次即写标记。
         */
        const val KEY_AT_RATIO_MIGRATED = "at_ratio_migrated_v2"

        /**
         * 升级迁移：把旧版「跟随系统 = 0」的哨兵值改写为新版 -1，杜绝升级后数值错位。
         *
         * 旧语义（schema 0）：0 = 跟随系统；模糊类 raw = px + 1（1~151 → 0~150px），
         *   遮罩类 raw = 绝对值（1~100）。
         * 新语义（schema 1）：-1 = 跟随系统；raw = 真实值（模糊 0~150px / 遮罩 0~100%）。
         *
         * 幂等：已为 [SCHEMA_VERSION_CURRENT] 时直接返回。对尚无该键的纯净安装，
         * 默认 0（旧版跟随系统）被改写为 -1，等价于「出厂即 -1」。
         */
        fun migrateIfNeeded(repo: XposedRepo) {
            // ★ 位移单位 dp→倍率：独立标记、先于通用 schema 早退执行，
            //   否则 schema 1 的旧配置会被开头的 return 跳过迁移。
            migrateAtDisplacementToRatio(repo)
            if (repo.getInt(PREFS_SCHEMA_VERSION, 0) >= SCHEMA_VERSION_CURRENT) return
            migrateFollowKey(repo, KEY_LAUNCHER_APP_BLUR, hasOffset = true, max = 150)
            migrateFollowKey(repo, KEY_LAUNCHER_BLUR_RADIUS, hasOffset = true, max = 150)
            migrateFollowKey(repo, KEY_LOCKSCREEN_SCRIM_OPACITY, hasOffset = false, max = 100)
            repo.setInt(PREFS_SCHEMA_VERSION, SCHEMA_VERSION_CURRENT)
        }

        /**
         * 跨 Activity 动画位移 dp→屏幕倍率 迁移。
         *
         * 旧版 8 个位移键以 dp 存储（MIUI 默认 220/-55），新版改为「%屏宽/高」
         * （100=1.00x，MIUI 默认 100/-25）。单位语义不同且旧 dp 值依赖具体设备密度与屏宽，
         * 无法在迁移时无损换算，故直接把这 8 个键重置为新倍率默认值（MIUI/空白由 preset 决定）。
         * 只对已存在的键写入，避免给纯净安装凭空造键。幂等：迁移标记存在即跳过。
         */
        private fun migrateAtDisplacementToRatio(repo: XposedRepo) {
            if (repo.contains(KEY_AT_RATIO_MIGRATED)) return
            val miui = repo.getInt(KEY_AT_PRESET, 0) == 0
            val fromX = if (miui) 100 else 0
            val paraX = if (miui) -25 else 0
            val reset = listOf(
                KEY_AT_OPEN_FROM_X to fromX, KEY_AT_OPEN_FROM_Y to 0,
                KEY_AT_OPEN_PARALLAX_X to paraX, KEY_AT_OPEN_PARALLAX_Y to 0,
                KEY_AT_CLOSE_TO_X to fromX, KEY_AT_CLOSE_TO_Y to 0,
                KEY_AT_CLOSE_PARALLAX_X to paraX, KEY_AT_CLOSE_PARALLAX_Y to 0,
            )
            reset.forEach { (key, value) -> if (repo.contains(key)) repo.setInt(key, value) }
            repo.setInt(KEY_AT_RATIO_MIGRATED, 1)
        }

        /**
         * 单键迁移：旧版 0（跟随系统）→ 新 -1；旧版真实值按 [hasOffset] 平移到新 raw。
         * [hasOffset]=true（模糊类）：旧 raw = px + 1，新 raw = px（旧 1~151 → 新 0~150）；
         * [hasOffset]=false（遮罩类）：旧 raw 即绝对值，新 raw 不变（旧 1~100 → 新 1~100）。
         *
         * 键不存在时直接跳过：默认值由读者按新语义（跟随系统 = -1）处理，无需落盘 -1；
         * 这样也保留了 [KEY_LAUNCHER_BLUR_RADIUS] 的旧「home / recent」双键调整路径
         * （它们仅在单键缺失时才被读取），避免把遗留自定义值误覆盖成跟随系统。
         */
        private fun migrateFollowKey(repo: XposedRepo, key: String, hasOffset: Boolean, max: Int) {
            if (!repo.contains(key)) return
            val old = repo.getInt(key, 0)
            val new = if (old <= 0) -1
            else if (hasOffset) (old - 1).coerceIn(0, max)
            else old.coerceIn(0, max)
            if (new != old) repo.setInt(key, new)
        }

        // ---- 0.2.47 新增功能键（与原包 NevisConfig.KEY_* 同名同值）----
        const val KEY_FIX_FULLSCREEN_COLLAPSE_BARS = "fix_fullscreen_collapse_bars"
        const val KEY_HIDE_EMERGENCY_CALL_BUTTON = "hide_emergency_call_button"
        const val KEY_APP_DETAIL_INFO = "app_detail_info"
        const val KEY_SHOW_NEVIS_SETTINGS_ENTRY = "show_nevis_settings_entry"
        const val KEY_DESKCLOCK_COMPACT_UI = "deskclock_compact_ui"
        const val KEY_QS_APP_WINDOW_SINK = "qs_app_window_sink"
        const val KEY_QS_APP_WINDOW_SINK_FACTOR = "qs_app_window_sink_factor"

        // ---- OnyxUI 修复：五项独立开关，默认全关，单项直控 hook 门控 ----
        const val KEY_W527_STATUS_BAR_TAP_GUARD = "w527_status_bar_tap_guard"
        const val KEY_W527_QS_BOUNCE = "w527_qs_bounce"
        const val KEY_W527_QS_EDITOR = "w527_qs_editor"
        const val KEY_W527_COLOR_FADE = "w527_color_fade"
        const val KEY_W527_RADIO_STATS = "w527_radio_stats"
        /**
         * ★ 作用域标记表：键 → 该配置生效所依赖的作用域。
         *
         * 门控落地后，每改一项配置就按本表把作用域记进 pending 集合。
         * 现阶段（页面 UI 阶段）只声明、不消费。
         *
         * 说明：应用自身相关的项（取色 / 深浅色 / 桌面图标）不写进本表 ——
         * 它们不需要重载任何作用域，改完立即生效。
         */
        val SCOPE_TAGS: Map<String, Set<ScopeTarget>> = mapOf(
            // 总开关：所有作用域的 hook 都要先校验它
            KEY_MASTER_SWITCH to ScopeTarget.entries.toSet(),
            // QS 上滑退出重播修复：仅 SystemUI
            KEY_FIX_QS_SWIPE_EXIT to setOf(ScopeTarget.SYSTEM_UI),
            KEY_DISABLE_QS_BOUNCE to setOf(ScopeTarget.SYSTEM_UI),
            KEY_FORCE_A14_BACK_INDICATOR to setOf(ScopeTarget.SYSTEM_UI),
            KEY_FORCE_A14_POWER_MENU to setOf(ScopeTarget.SYSTEM_UI),
            KEY_MONET_QS_OPTIMIZE to setOf(ScopeTarget.SYSTEM_UI),
            KEY_QS_SCRIM_OPACITY to setOf(ScopeTarget.SYSTEM_UI),
            KEY_QS_SCRIM_CONCENTRATION to setOf(ScopeTarget.SYSTEM_UI),
            KEY_MONET_M3E_BRIGHTNESS to setOf(ScopeTarget.SYSTEM_UI),
            KEY_QS_TILE_DETAIL_CARD to setOf(ScopeTarget.SYSTEM_UI),
            // ★ 新卡片三处注册①：NevisQS 面板总门控（SystemUI hook 门控）。
            KEY_NEVIS_QS_PANEL to setOf(ScopeTarget.SYSTEM_UI),
            KEY_NEVIS_QS_SCRIM_OPACITY to setOf(ScopeTarget.SYSTEM_UI),
            KEY_NEVIS_QS_SCRIM_CONCENTRATION to setOf(ScopeTarget.SYSTEM_UI),
            // M3E 样式 QS 磁贴图标刻意不登记 SCOPE_TAGS：与 QS 磁贴样式一致，直写 committed +
            // 广播，由 QSStyleHooks.onConfigChanged 实时切换，不进「待改动配置」清单。
            // 按压效果与圆角自定义同样直写 committed + 广播实时生效，不进「待改动配置」清单。
            // 下拉 / 收起动画类型刻意不登记 SCOPE_TAGS：直写 committed + 广播，
            // 由 QSStyleHooks.onConfigChanged 实时更新 shadeAnimType，不进「待改动配置」清单。
            KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP to setOf(ScopeTarget.SYSTEM_UI),
            // ★ 新卡片三处注册①：Pixel 风格锁屏时钟总开关（作用于 SystemUI，重启生效）。
            KEY_PIXEL_CLOCK to setOf(ScopeTarget.SYSTEM_UI),
            // 时钟淡出动画：作用于 SystemUI；开关与倍率经 committed + 广播即时生效。
            KEY_PIXEL_CLOCK_FADE_OUT to setOf(ScopeTarget.SYSTEM_UI),
            KEY_PIXEL_CLOCK_FADE_OUT_SCALE to setOf(ScopeTarget.SYSTEM_UI),
            // 媒体信息开关：走 committed + 广播即时生效，由 PixelClockHooks 动态显隐，无需重启。
            // 视觉风格刻意不登记 SCOPE_TAGS：切换走 committed + 广播即时生效，
            // 由 PixelClockHooks.onStyleChanged 让存活 View 直接换绘制分支，无需重启 SystemUI。
            KEY_UNLOCK_BG_OPACITY_ENABLED to setOf(ScopeTarget.SYSTEM_UI),
            KEY_UNLOCK_BG_OPACITY to setOf(ScopeTarget.SYSTEM_UI),
            KEY_UNLOCK_BG_BLUR to setOf(ScopeTarget.SYSTEM_UI),
            KEY_UNLOCK_BG_MONET to setOf(ScopeTarget.SYSTEM_UI),
            KEY_UNLOCK_BG_BLUR_RADIUS to setOf(ScopeTarget.SYSTEM_UI),
            KEY_UNLOCK_BG_MONET_CONCENTRATION to setOf(ScopeTarget.SYSTEM_UI),
            KEY_LOCKSCREEN_SCRIM_OPACITY to setOf(ScopeTarget.SYSTEM_UI),
            KEY_LAUNCHER_APP_BLUR to setOf(ScopeTarget.LAUNCHER),
            KEY_LAUNCHER_BLUR_RADIUS to setOf(ScopeTarget.LAUNCHER),
            // 亮度条线性调节：改动登记进 pending，重启菜单 / 确认页可统一应用。
            KEY_BRIGHTNESS_LINEAR to setOf(ScopeTarget.SYSTEM_UI),
            // ★ 「划卡结束进程」应用白名单**走 pending 门控**：勾选应用后登记进本表的
            //   [ScopeTarget.LAUNCHER] 作用域，落地到「待应用改动」确认页；在重启菜单
            //   确认后由 PendingStore.commitAll 合并进 committed 并广播到桌面进程。
            //   与其它作用域配置一致：改动不立即生效，需经重启作用域才应用到桌面。
            //   （此前为避免白名单卡在 pending 曾临时移出本表，现改回统一门控。）
            KEY_LAUNCHER_SWIPE_KILL_PACKAGES to setOf(ScopeTarget.LAUNCHER),
            // ---- Launcher3 过渡动画：数值子项已与 ConfigStore 解耦（DraftStore 草稿制）----
            // ★ 所有动画数值（启动组曲线 / 退出组弹簧 / 一般组速度）刻意**不登记** SCOPE_TAGS：
            //   在页面里改值只动草稿，「应用」时直写 committed + 广播热重载，立即生效，
            //   无需重启桌面；生效与否由总门控 KEY_LAUNCHER_ICON_ANIM 在 hook 侧统一拦截。
            //   仅总开关登记本表（默认关闭、确认后启用，保持「零侵入 + 可逆」的安全边界）。
            KEY_LAUNCHER_ICON_ANIM to setOf(ScopeTarget.LAUNCHER),
            // 触摸不打断退出动画：hook 在桌面进程，改动走 pending、重启桌面生效。
            KEY_EXIT_ANIM_TOUCH_KEEP to setOf(ScopeTarget.LAUNCHER),
            // 图标并行动画：hook 在桌面进程，改动进 pending，重启桌面生效；仅主开关开启时显示。
            KEY_EXIT_ICON_PARALLEL_ANIM to setOf(ScopeTarget.LAUNCHER),
            // 图标增强 + 退出动画两个数值：均 hook 在桌面进程，改动进 pending，重启桌面生效。
            KEY_ICON_FILL_LEGACY to setOf(ScopeTarget.LAUNCHER),
            KEY_ICON_BG_FROM_ICON to setOf(ScopeTarget.LAUNCHER),
            KEY_ICON_EXIT_FOLLOW_BG to setOf(ScopeTarget.LAUNCHER),
            KEY_ICON_FILL_LEGACY_SCALE to setOf(ScopeTarget.LAUNCHER),
            KEY_ICON_BG_FROM_ICON_LEGACY_ONLY to setOf(ScopeTarget.LAUNCHER),
            KEY_ICON_BG_COLOR_MODE to setOf(ScopeTarget.LAUNCHER),
            // ---- 0.2.47 新增功能：作用域标记（按原包 SCOPE_TAGS 还原）----
            KEY_FIX_FULLSCREEN_COLLAPSE_BARS to setOf(ScopeTarget.SYSTEM_SERVER, ScopeTarget.SYSTEM_UI),
            KEY_HIDE_EMERGENCY_CALL_BUTTON to setOf(ScopeTarget.SYSTEM_UI),
            KEY_APP_DETAIL_INFO to setOf(ScopeTarget.SETTINGS),
            KEY_SHOW_NEVIS_SETTINGS_ENTRY to setOf(ScopeTarget.SETTINGS),
            KEY_DESKCLOCK_COMPACT_UI to setOf(ScopeTarget.DESKCLOCK),
            KEY_QS_APP_WINDOW_SINK to setOf(ScopeTarget.SYSTEM_UI, ScopeTarget.SYSTEM_SERVER),
            KEY_QS_APP_WINDOW_SINK_FACTOR to setOf(ScopeTarget.SYSTEM_UI, ScopeTarget.SYSTEM_SERVER),
            // 禁用 FLAG_SECURE：AOSP hook 跑在 system_server 与 SystemUI，需这两个作用域重启后生效。
            KEY_DISABLE_FLAG_SECURE to setOf(ScopeTarget.SYSTEM_SERVER, ScopeTarget.SYSTEM_UI),
            // ---- 状态栏功能组（「系统界面 → 状态栏」页，先于「修复」组）----
            // 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色：hook 只跑 SystemUI。
            KEY_STATUSBAR_BLACK_ON_LIGHT to setOf(ScopeTarget.SYSTEM_UI),
            // 242 状态栏控件居中：只 hook PhoneStatusBarView 的布局回调，仅 SystemUI。
            KEY_STATUSBAR_CENTER_ITEMS to setOf(ScopeTarget.SYSTEM_UI),
            // ★ 新卡片三处注册①：充电信息总开关（总门控，SystemUI）；时长数值项不登记，hook 实时读。
            KEY_STATUSBAR_CHARGING_INFO to setOf(ScopeTarget.SYSTEM_UI),
            // ★ 260：自定义跨 Activity 动画总开关（改名自旧 MIUI 键）。
            //   登记 SYSTEM_SERVER → 拨动进 pending，重启菜单确认后 commit 生效。
            //   ★ 数值参数（KEY_AT_*）刻意**不登记** SCOPE_TAGS：hook 每次转场实时读
            //   committed，滑块改动直接落 committed + 广播热重载，无需重启 system_server
            //   （重启框架=重启设备，若每个滑块都要求重启，实验调试无法进行）。
            //   总开关仍进门控：默认关闭、确认后启用，保持"零侵入 + 可逆"的安全边界。
            KEY_CUSTOM_ACTIVITY_TRANSITION to setOf(ScopeTarget.SYSTEM_SERVER),
            // ★ 新卡片三处注册①：跨 Task 过渡动画总开关（总门控，system_server）。
            //   tt_ 数值子项刻意不登记：DraftStore 直写 committed + 广播热重载，无需重启框架。
            KEY_CUSTOM_TASK_TRANSITION to setOf(ScopeTarget.SYSTEM_SERVER),
            // ★ 新卡片三处注册①：旋转动画总开关（总门控，system_server）。
            //   ra_ 数值子项刻意不登记：DraftStore 直写 committed + 广播热重载，无需重启框架。
            KEY_CUSTOM_ROTATION_ANIM to setOf(ScopeTarget.SYSTEM_SERVER),
            // ★ 新卡片三处注册①：亮屏解锁进入应用界面动画总开关（总门控，system_server）。
            //   su_ 数值子项刻意不登记：DraftStore 直写 committed + 广播热重载，无需重启框架。
            KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM to setOf(ScopeTarget.SYSTEM_SERVER),
            KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM to setOf(ScopeTarget.SYSTEM_SERVER),
            // ★ 新卡片三处注册①：OnyxUI 修复五项独立开关（默认关，重启作用域生效）。
            KEY_W527_STATUS_BAR_TAP_GUARD to setOf(ScopeTarget.SYSTEM_UI),
            KEY_W527_QS_BOUNCE to setOf(ScopeTarget.SYSTEM_UI),
            KEY_W527_QS_EDITOR to setOf(ScopeTarget.SYSTEM_UI),
            KEY_W527_COLOR_FADE to setOf(ScopeTarget.SYSTEM_SERVER),
            KEY_W527_RADIO_STATS to setOf(ScopeTarget.SYSTEM_SERVER),
        )

        /**
         * ★ 配置清单：偏好键 → 界面显示名（字符串资源）。
         *
         * 「具体改动」清单（重启菜单 / 待应用确认页）靠本表把 pending 里的键翻译成
         * 可读性好的名称。**凡在 [SCOPE_TAGS] 登记的键都必须同时登记到本表**，
         * 否则该改动在清单里会退化成显示键名，且 [scopeKeysWithoutLabel] 会报出来。
         *
         * 不进 pending 的项无需登记：应用自身配置（取色 / 主题 / 语言 / 桌面图标 /
         * 详细日志）、迁移用的旧键。划卡白名单现已纳入门控，必须登记显示名。
         *
         * ★★★ 通用规则（凡是新增功能所加的卡片都必须遵守）：新键一律注册进三处，
         *   缺一处就会漏搜索 / 漏跳转 / 改动清单退化成键名：
         *   ① 本文件 NevisConfig 定义 KEY + 本 CONFIG_LABELS 显示名 + SCOPE_TAGS 作用域；
         *   ② MainScreen.SETTING_SEARCH_INDEX 搜索索引（键 → 标题/描述）；
         *   ③ ChangeNav.KEY_TO_ACTIVITY 跳转映射（改动清单点击定位到对应 Activity）。
         *   另：对应卡片 Activity 内用 entry(KEY) 包裹并接 config.setXxx setter。
         */
        val CONFIG_LABELS: Map<String, Int> = mapOf(
            KEY_MASTER_SWITCH to R.string.setting_master_switch,
            // ★ 新卡片三处注册①：双主题 UI 风格（纯 UI，切主题重建，不登记 SCOPE_TAGS）。
            KEY_UI_THEME to R.string.ui_theme,
            // ★ 新卡片三处注册①：主题色预设（纯 UI，即时生效，不登记 SCOPE_TAGS）。
            KEY_THEME_COLOR_PRESET to R.string.theme_color,
            // ★ 新卡片三处注册①：COUI 按压动效（纯 UI，仅 COUI 生效，不登记 SCOPE_TAGS）。
            KEY_COUI_MD_RIPPLE to R.string.coui_md_ripple,
            KEY_FIX_QS_SWIPE_EXIT to R.string.fix_qs_swipe_exit,
            KEY_DISABLE_QS_BOUNCE to R.string.disable_qs_bounce,
            KEY_FORCE_A14_BACK_INDICATOR to R.string.force_a14_back_indicator,
            KEY_FORCE_A14_POWER_MENU to R.string.force_a14_power_menu,
            KEY_MONET_QS_OPTIMIZE to R.string.monet_qs_optimize,
            KEY_QS_SCRIM_OPACITY to R.string.qs_scrim_opacity,
            // ★ 新卡片三处注册①：NevisQS 面板总门控显示名。
            KEY_NEVIS_QS_PANEL to R.string.nevis_qs_panel,
            KEY_NEVIS_QS_SCRIM_OPACITY to R.string.nevis_qs_scrim_opacity,
            KEY_NEVIS_QS_SCRIM_CONCENTRATION to R.string.nevis_qs_scrim_concentration,
            // ★ 新卡片三处注册①：M3E 样式 QS 磁贴图标显示名。
            KEY_M3E_QS_TILE_ICON to R.string.m3e_qs_tile_icon,
            KEY_NEVIS_QS_TILE_PRESS_EFFECT to R.string.nevis_qs_tile_press_effect,
            KEY_NEVIS_QS_TILE_CORNER_INACTIVE to R.string.nevis_qs_tile_corner_inactive,
            KEY_NEVIS_QS_TILE_CORNER_ACTIVE to R.string.nevis_qs_tile_corner_active,
            KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY to R.string.nevis_qs_tile_bg_inactive_opacity,
            KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY to R.string.nevis_qs_tile_bg_active_opacity,
            KEY_NEVIS_QS_TILE_BG_STYLE to R.string.nevis_qs_tile_bg_style,
            KEY_QS_GLASS_BLUR to R.string.nevis_qs_glass_blur,
            KEY_QS_GLASS_BLUR_RADIUS to R.string.nevis_qs_glass_blur_radius,
            KEY_QS_GLASS_REFRACT to R.string.nevis_qs_glass_refract,
            KEY_QS_GLASS_RIM to R.string.nevis_qs_glass_rim,
            KEY_QS_GLASS_MAG to R.string.nevis_qs_glass_mag,
            KEY_QS_GLASS_CHROMA to R.string.nevis_qs_glass_chroma,
            KEY_QS_GLASS_TINT to R.string.nevis_qs_glass_tint,
            KEY_QS_GLASS_RIM_LIGHT to R.string.nevis_qs_glass_rim_light,
            KEY_QS_GLASS_SPEC to R.string.nevis_qs_glass_spec,
            KEY_QS_GLASS_SHADOW to R.string.nevis_qs_glass_shadow,
            KEY_QS_GLASS_SAMPLE_SCALE to R.string.nevis_qs_glass_sample_scale,
            KEY_QS_GLASS_SAMPLE_FPS to R.string.nevis_qs_glass_sample_fps,
            KEY_QS_GLASS_SCRIM_OPACITY to R.string.nevis_qs_glass_scrim_opacity,
            KEY_QS_GLASS_SCRIM_CONCENTRATION to R.string.nevis_qs_glass_scrim_concentration,
            KEY_QS_GLASS_SCRIM_TONE to R.string.nevis_qs_glass_scrim_tone,
            KEY_NEVIS_QS_STATUS_BAR_ALIGN to R.string.nevis_qs_status_bar_align,
            KEY_NEVIS_QS_STATUS_BAR_OFFSET to R.string.nevis_qs_status_bar_offset_left,
            KEY_NEVIS_QS_STATUS_BAR_SCALE to R.string.nevis_qs_status_bar_scale,
            KEY_NEVIS_QS_STATUS_BAR_HEIGHT to R.string.nevis_qs_status_bar_height,
            KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT to R.string.nevis_qs_status_bar_battery_percent,
            KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE to R.string.nevis_qs_status_bar_battery_style,
            KEY_NEVIS_QS_DATE_ALIGN to R.string.nevis_qs_date_align,
            KEY_NEVIS_QS_DATE_OFFSET to R.string.nevis_qs_date_offset,
            // ★ 新卡片三处注册①：下拉 / 收起动画类型显示名。
            KEY_SHADE_COLLAPSE_ANIM_TYPE to R.string.entry_shade_anim,
            KEY_QS_SCRIM_CONCENTRATION to R.string.qs_scrim_concentration,
            KEY_MONET_M3E_BRIGHTNESS to R.string.monet_m3e_brightness,
            KEY_QS_TILE_DETAIL_CARD to R.string.qs_tile_detail_card,
            KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP to R.string.lock_double_tap_clock_sleep,
            // ★ 新卡片三处注册①：Pixel 风格锁屏时钟总开关 + 视觉风格显示名。
            KEY_PIXEL_CLOCK to R.string.pixel_clock,
            KEY_PIXEL_CLOCK_STYLE to R.string.pixel_clock_style,
            // 时钟淡出动画显示名。
            KEY_PIXEL_CLOCK_FADE_OUT to R.string.pixel_clock_fade_out,
            KEY_PIXEL_CLOCK_FADE_OUT_SCALE to R.string.pixel_clock_fade_out_scale,
            KEY_UNLOCK_BG_OPACITY_ENABLED to R.string.unlock_bg_opacity_enabled,
            KEY_UNLOCK_BG_OPACITY to R.string.unlock_bg_opacity,
            KEY_UNLOCK_BG_BLUR to R.string.unlock_bg_blur,
            KEY_UNLOCK_BG_MONET to R.string.unlock_bg_monet,
            KEY_UNLOCK_BG_BLUR_RADIUS to R.string.unlock_bg_blur_radius,
            KEY_UNLOCK_BG_MONET_CONCENTRATION to R.string.unlock_bg_monet_concentration,
            KEY_LOCKSCREEN_SCRIM_OPACITY to R.string.lockscreen_scrim_opacity,
            KEY_LAUNCHER_APP_BLUR to R.string.app_launch_blur,
            KEY_LAUNCHER_BLUR_RADIUS to R.string.return_home_blur,
            KEY_BRIGHTNESS_LINEAR to R.string.brightness_linear,
            KEY_LAUNCHER_SWIPE_KILL_PACKAGES to R.string.swipe_kill_process,
            // ---- Launcher3 过渡动画三组：具体改动清单里的显示名 ----
            // 启动组：三条各自的贝塞尔初曲度/末曲度 + 速度
            KEY_START_X_STIFFNESS to R.string.start_x_stiffness,
            KEY_START_X_DAMPING to R.string.start_x_damping,
            KEY_START_Y_STIFFNESS to R.string.start_y_stiffness,
            KEY_START_Y_DAMPING to R.string.start_y_damping,
            KEY_START_SCALE_STIFFNESS to R.string.start_scale_stiffness,
            KEY_START_SCALE_DAMPING to R.string.start_scale_damping,
            // 270：控制点横向位置 + 每条曲线独立时长
            KEY_START_X_CURVE_X1 to R.string.start_x_curve_x1,
            KEY_START_X_CURVE_X2 to R.string.start_x_curve_x2,
            KEY_START_X_DURATION to R.string.start_x_duration,
            KEY_START_Y_CURVE_X1 to R.string.start_y_curve_x1,
            KEY_START_Y_CURVE_X2 to R.string.start_y_curve_x2,
            KEY_START_Y_DURATION to R.string.start_y_duration,
            KEY_START_SCALE_CURVE_X1 to R.string.start_scale_curve_x1,
            KEY_START_SCALE_CURVE_X2 to R.string.start_scale_curve_x2,
            KEY_START_SCALE_DURATION to R.string.start_scale_duration,
            KEY_LAUNCHER_ICON_ANIM_OPEN_DURATION to R.string.start_speed,
            // 一般组
            KEY_LAUNCHER_ICON_ANIM_ICON_FADE to R.string.icon_fade_speed,
            KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION to R.string.corner_speed,
            // 退出组：三条独立弹簧的刚度/阻尼 + 速度
            KEY_EXIT_X_STIFFNESS to R.string.exit_x_stiffness,
            KEY_EXIT_X_DAMPING to R.string.exit_x_damping,
            KEY_EXIT_Y_STIFFNESS to R.string.exit_y_stiffness,
            KEY_EXIT_Y_DAMPING to R.string.exit_y_damping,
            KEY_EXIT_SCALE_STIFFNESS to R.string.exit_scale_stiffness,
            KEY_EXIT_SCALE_DAMPING to R.string.exit_scale_damping,
            KEY_EXIT_SPEED to R.string.exit_speed,
            // 触摸不打断退出动画：具体改动清单里的显示名（与 SCOPE_TAGS 配套）
            KEY_EXIT_ANIM_TOUCH_KEEP to R.string.exit_anim_touch_keep,
            KEY_EXIT_ICON_PARALLEL_ANIM to R.string.exit_icon_parallel_anim,
            // 图标增强 + 退出动画数值：具体改动清单显示名（与 SCOPE_TAGS 配套）
            KEY_ICON_FILL_LEGACY to R.string.icon_fill_legacy,
            KEY_ICON_BG_FROM_ICON to R.string.icon_bg_from_icon,
            KEY_ICON_EXIT_FOLLOW_BG to R.string.icon_exit_follow_bg,
            KEY_ICON_FILL_LEGACY_SCALE to R.string.icon_fill_legacy_scale,
            KEY_ICON_BG_FROM_ICON_LEGACY_ONLY to R.string.icon_bg_from_icon_legacy_only,
            KEY_ICON_BG_COLOR_MODE to R.string.icon_bg_color_mode,
            KEY_EXIT_FLING_FRICTION to R.string.exit_fling_friction,
            KEY_EXIT_THROW_FORCE to R.string.exit_throw_force,
            // ---- 0.2.47 新增功能：在「具体改动」清单里的显示名 ----
            KEY_FIX_FULLSCREEN_COLLAPSE_BARS to R.string.fix_fullscreen_collapse_bars,
            KEY_HIDE_EMERGENCY_CALL_BUTTON to R.string.hide_emergency_call_button,
            KEY_APP_DETAIL_INFO to R.string.app_detail_info,
            KEY_SHOW_NEVIS_SETTINGS_ENTRY to R.string.show_nevis_settings_entry,
            KEY_DESKCLOCK_COMPACT_UI to R.string.deskclock_compact_ui,
            KEY_QS_APP_WINDOW_SINK to R.string.qs_app_window_sink,
            KEY_QS_APP_WINDOW_SINK_FACTOR to R.string.qs_app_window_sink_factor,
            // 禁用 FLAG_SECURE：具体改动清单里的显示名（与 SCOPE_TAGS 配套）
            KEY_DISABLE_FLAG_SECURE to R.string.disable_flag_secure,
            // ---- 状态栏功能组：具体改动清单里的显示名 ----
            // 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色。
            // 241：本表引用的 statusbar_black_on_light / _desc 已补齐 values（默认中文）/
            // values-zh-rCN / values-en 三份文案，中文与英文环境下都能显示正确译文；
            // 两个已删除功能的键（高度 / 控件倍率）不再登记，SCOPE_TAGS 亦已同步移除。
            KEY_STATUSBAR_BLACK_ON_LIGHT to R.string.statusbar_black_on_light,
            // 242 状态栏控件居中：文案已补齐 values / values-zh-rCN / values-en 三份中英文。
            KEY_STATUSBAR_CENTER_ITEMS to R.string.statusbar_center_items,
            // ★ 新卡片三处注册①：充电信息总开关显示名。
            KEY_STATUSBAR_CHARGING_INFO to R.string.statusbar_charging_info,
            // 260 自定义跨 Activity 动画总开关：具体改动清单里的显示名（与 SCOPE_TAGS 配套）。
            //   数值参数 KEY_AT_* 不进 pending（直读 committed 热重载），无需登记本表。
            KEY_CUSTOM_ACTIVITY_TRANSITION to R.string.custom_activity_transition,
            // ★ 新卡片三处注册①：跨 Task 过渡动画总开关（与 SCOPE_TAGS 配套）。
            KEY_CUSTOM_TASK_TRANSITION to R.string.custom_task_transition,
            // Launcher 图标动画总门控：与 SCOPE_TAGS(LAUNCHER) 配套。
            KEY_LAUNCHER_ICON_ANIM to R.string.launcher_icon_anim,
            // ★ 新卡片三处注册①：旋转动画总开关（与 SCOPE_TAGS 配套）。
            KEY_CUSTOM_ROTATION_ANIM to R.string.custom_rotation_anim,
            // ★ 新卡片三处注册①：亮屏解锁进入应用界面动画总开关（与 SCOPE_TAGS 配套）。
            KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM to R.string.entry_screen_on_unlock_anim,
            KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM to R.string.entry_aod_unlock_anim,
            // ★ 新卡片三处注册①：OnyxUI 修复显示名（与 SCOPE_TAGS 配套）。
            KEY_W527_STATUS_BAR_TAP_GUARD to R.string.w527_status_bar_tap_guard,
            KEY_W527_QS_BOUNCE to R.string.w527_qs_bounce,
            KEY_W527_QS_EDITOR to R.string.w527_qs_editor,
            KEY_W527_COLOR_FADE to R.string.w527_color_fade,
            KEY_W527_RADIO_STATS to R.string.w527_radio_stats,
        )

        /** 自检：[SCOPE_TAGS] 中缺显示名的键（正常应为空集合）。 */
        fun scopeKeysWithoutLabel(): Set<String> = SCOPE_TAGS.keys - CONFIG_LABELS.keys

        /**
         * 读取合并后的壁纸模糊半径（新语义：-1=跟随系统，0~150 直接为 px），并向旧版
         * 「返回桌面 / 最近任务」两个独立键做迁移。
         * pending 区优先（所见即所得），其次新键，最后调整到两个旧键中的较大值
         * （旧键 0=跟随系统、1~151=px+1 → 归一为 -1 / 0~150px）。
         */
        fun readLauncherBlurRadius(repo: XposedRepo): Int {
            val pending = PendingStore.get(repo, KEY_LAUNCHER_BLUR_RADIUS) as? Int
            if (pending != null) return pending.coerceIn(-1, 150)
            return if (repo.contains(KEY_LAUNCHER_BLUR_RADIUS)) {
                val v = repo.getInt(KEY_LAUNCHER_BLUR_RADIUS, -1)
                if (v < 0) -1 else v.coerceIn(0, 150)
            } else {
                // 旧版：两个独立键（0=跟随系统，1~151=px+1）→ 新语义 -1=跟随，0~150=px
                val old = repo.getInt(KEY_LAUNCHER_HOME_BLUR_RADIUS, 0)
                    .coerceAtLeast(repo.getInt(KEY_LAUNCHER_RECENT_BLUR_RADIUS, 0))
                if (old <= 0) -1 else (old - 1).coerceIn(0, 150)
            }
        }

        fun fromPrefs(repo: XposedRepo): NevisConfig = NevisConfig().apply {
            masterSwitch = repo.getBoolean(KEY_MASTER_SWITCH, true)
            dynamicColor = repo.getBoolean(KEY_DYNAMIC_COLOR, true)
            seedSource = repo.getInt(KEY_SEED_SOURCE, SEED_SOURCE_ROM)
            paletteStyle = repo.getInt(KEY_PALETTE_STYLE, PALETTE_STYLE_TONAL_SPOT)
            colorSpec = repo.getInt(KEY_COLOR_SPEC, COLOR_SPEC_2026)
            customSeed = repo.getInt(KEY_CUSTOM_SEED, DEFAULT_SEED)
            themeColorPreset = repo.getInt(KEY_THEME_COLOR_PRESET, THEME_COLOR_PRESET_FOLLOW_SYSTEM)
                .coerceIn(0, THEME_COLOR_PRESET_MAX)
            forceAmoled = repo.getBoolean(KEY_FORCE_AMOLED, false)
            themeMode = repo.getInt(KEY_THEME_MODE, THEME_FOLLOW_SYSTEM)
            uiTheme = repo.getInt(KEY_UI_THEME, UI_THEME_M3E).coerceIn(0, 1)
            couiMdRipple = repo.getBoolean(KEY_COUI_MD_RIPPLE, false)
            showLauncherIcon = repo.getBoolean(KEY_SHOW_LAUNCHER_ICON, true)
            displayScale = coerceDisplayScale(repo.getFloat(KEY_DISPLAY_SCALE, DISPLAY_SCALE_DEFAULT))
            compactLayout = repo.getBoolean(KEY_COMPACT_LAYOUT, true)
            showBackToTopFab = repo.getBoolean(KEY_SHOW_BACK_TO_TOP_FAB, true)
            fixQsSwipeExit = repo.getBoolean(KEY_FIX_QS_SWIPE_EXIT, false)
            disableQsBounce = repo.getBoolean(KEY_DISABLE_QS_BOUNCE, false)
            forceA14BackIndicator = repo.getBoolean(KEY_FORCE_A14_BACK_INDICATOR, false)
            forceA14PowerMenu = repo.getBoolean(KEY_FORCE_A14_POWER_MENU, false)
            verboseLog = repo.getBoolean(KEY_VERBOSE_LOG, false)
            monetQsOptimize = repo.getBoolean(KEY_MONET_QS_OPTIMIZE, false)
            qsScrimOpacity = repo.getInt(KEY_QS_SCRIM_OPACITY, 70)
            qsScrimConcentration = repo.getInt(KEY_QS_SCRIM_CONCENTRATION, 50)
            nevisQsScrimOpacity = repo.getInt(KEY_NEVIS_QS_SCRIM_OPACITY, 70)
            nevisQsScrimConcentration = repo.getInt(KEY_NEVIS_QS_SCRIM_CONCENTRATION, 50)
            monetM3eBrightness = repo.getBoolean(KEY_MONET_M3E_BRIGHTNESS, false)
            lockDoubleTapClockSleep = repo.getBoolean(KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP, false)
            pixelClock = repo.getBoolean(KEY_PIXEL_CLOCK, false)
            pixelClockStyle = repo.getInt(KEY_PIXEL_CLOCK_STYLE, 0).coerceIn(0, 1)
            pixelClockFadeOut = repo.getBoolean(KEY_PIXEL_CLOCK_FADE_OUT, false)
            pixelClockFadeOutScale = repo.getInt(KEY_PIXEL_CLOCK_FADE_OUT_SCALE, 100).coerceIn(0, 100)
            unlockBgOpacityEnabled = repo.getBoolean(KEY_UNLOCK_BG_OPACITY_ENABLED, false)
            unlockBgOpacity = repo.getInt(KEY_UNLOCK_BG_OPACITY, 100)
            unlockBgBlur = repo.getBoolean(KEY_UNLOCK_BG_BLUR, false)
            unlockBgMonet = repo.getBoolean(KEY_UNLOCK_BG_MONET, false)
            unlockBgBlurRadius = repo.getInt(KEY_UNLOCK_BG_BLUR_RADIUS, 25).coerceIn(0, 150)
            unlockBgMonetConcentration = repo.getInt(KEY_UNLOCK_BG_MONET_CONCENTRATION, 50).coerceIn(0, 100)
            lockscreenScrimOpacity = repo.getInt(KEY_LOCKSCREEN_SCRIM_OPACITY, -1).coerceIn(-1, 100)
            launcherAppBlur = repo.getInt(KEY_LAUNCHER_APP_BLUR, -1).coerceIn(-1, 150)
            launcherBlurRadius = readLauncherBlurRadius(repo)
            launcherSwipeKillPackages = repo.getString(KEY_LAUNCHER_SWIPE_KILL_PACKAGES, "")
            // Launcher3 过渡动画三组：-1=跟随系统为出厂默认，区间按各卡片滑轨上限收敛。
            // 启动组：三条各自的刚度/阻尼 + 速度
            startXStiffness = repo.getInt(KEY_START_X_STIFFNESS, -1).coerceIn(-1, 100)
            startXDamping = repo.getInt(KEY_START_X_DAMPING, -1).coerceIn(-1, 100)
            startYStiffness = repo.getInt(KEY_START_Y_STIFFNESS, -1).coerceIn(-1, 100)
            startYDamping = repo.getInt(KEY_START_Y_DAMPING, -1).coerceIn(-1, 100)
            startScaleStiffness = repo.getInt(KEY_START_SCALE_STIFFNESS, -1).coerceIn(-1, 100)
            startScaleDamping = repo.getInt(KEY_START_SCALE_DAMPING, -1).coerceIn(-1, 100)
            // 控制点横向位置（-1 或 0..100）+ 每条曲线时长（-1 或 1..2000）
            startXCurveX1 = repo.getInt(KEY_START_X_CURVE_X1, -1).coerceIn(-1, 100)
            startXCurveX2 = repo.getInt(KEY_START_X_CURVE_X2, -1).coerceIn(-1, 100)
            startXDuration = repo.getInt(KEY_START_X_DURATION, -1).let { if (it < 0) -1 else it.coerceIn(1, 2000) }
            startYCurveX1 = repo.getInt(KEY_START_Y_CURVE_X1, -1).coerceIn(-1, 100)
            startYCurveX2 = repo.getInt(KEY_START_Y_CURVE_X2, -1).coerceIn(-1, 100)
            startYDuration = repo.getInt(KEY_START_Y_DURATION, -1).let { if (it < 0) -1 else it.coerceIn(1, 2000) }
            startScaleCurveX1 = repo.getInt(KEY_START_SCALE_CURVE_X1, -1).coerceIn(-1, 100)
            startScaleCurveX2 = repo.getInt(KEY_START_SCALE_CURVE_X2, -1).coerceIn(-1, 100)
            startScaleDuration = repo.getInt(KEY_START_SCALE_DURATION, -1).let { if (it < 0) -1 else it.coerceIn(1, 2000) }
            launcherIconAnimOpenDuration = repo.getInt(KEY_LAUNCHER_ICON_ANIM_OPEN_DURATION, -1).coerceIn(-1, 300)
            // 一般组
            launcherIconAnimIconFade = repo.getInt(KEY_LAUNCHER_ICON_ANIM_ICON_FADE, -1).coerceIn(-1, 500)
            launcherIconAnimRevealDuration = repo.getInt(KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION, -1).coerceIn(-1, 300)
            // 退出组：三条独立弹簧的刚度/阻尼 + 速度
            exitXStiffness = repo.getInt(KEY_EXIT_X_STIFFNESS, -1).coerceIn(-1, 2000)
            exitXDamping = repo.getInt(KEY_EXIT_X_DAMPING, -1).coerceIn(-1, 250)
            exitYStiffness = repo.getInt(KEY_EXIT_Y_STIFFNESS, -1).coerceIn(-1, 2000)
            exitYDamping = repo.getInt(KEY_EXIT_Y_DAMPING, -1).coerceIn(-1, 250)
            exitScaleStiffness = repo.getInt(KEY_EXIT_SCALE_STIFFNESS, -1).coerceIn(-1, 2000)
            exitScaleDamping = repo.getInt(KEY_EXIT_SCALE_DAMPING, -1).coerceIn(-1, 250)
            exitSpeed = repo.getInt(KEY_EXIT_SPEED, -1).coerceIn(-1, 200)
            exitAnimTouchKeep = repo.getBoolean(KEY_EXIT_ANIM_TOUCH_KEEP, false)
            exitIconParallelAnim = repo.getBoolean(KEY_EXIT_ICON_PARALLEL_ANIM, false)
            // 图标增强 + 退出动画数值（桌面进程）
            iconFillLegacy = repo.getBoolean(KEY_ICON_FILL_LEGACY, false)
            iconBgFromIcon = repo.getBoolean(KEY_ICON_BG_FROM_ICON, false)
            iconExitFollowBg = repo.getBoolean(KEY_ICON_EXIT_FOLLOW_BG, false)
            iconFillLegacyScale = repo.getInt(KEY_ICON_FILL_LEGACY_SCALE, 85).coerceIn(50, 100)
            iconBgFromIconLegacyOnly = repo.getBoolean(KEY_ICON_BG_FROM_ICON_LEGACY_ONLY, false)
            iconBgColorMode = repo.getInt(KEY_ICON_BG_COLOR_MODE, 0).coerceIn(0, 1)
            exitFlingFriction = repo.getInt(KEY_EXIT_FLING_FRICTION, -1).coerceIn(-1, 500)
            exitThrowForce = repo.getInt(KEY_EXIT_THROW_FORCE, -1).coerceIn(-1, 500)
            brightnessLinear = repo.getBoolean(KEY_BRIGHTNESS_LINEAR, false)
            // 0.2.47 新增：默认值与合法区间均按原包 fromPrefs 还原
            fixFullscreenCollapseBars = repo.getBoolean(KEY_FIX_FULLSCREEN_COLLAPSE_BARS, false)
            hideEmergencyCallButton = repo.getBoolean(KEY_HIDE_EMERGENCY_CALL_BUTTON, false)
            appDetailInfo = repo.getBoolean(KEY_APP_DETAIL_INFO, false)
            showNevisSettingsEntry = repo.getBoolean(KEY_SHOW_NEVIS_SETTINGS_ENTRY, true)
            deskclockCompactUi = repo.getBoolean(KEY_DESKCLOCK_COMPACT_UI, false)
            qsAppWindowSink = repo.getBoolean(KEY_QS_APP_WINDOW_SINK, false)
            qsAppWindowSinkFactor = repo.getInt(KEY_QS_APP_WINDOW_SINK_FACTOR, 100).coerceIn(50, 200)
            disableFlagSecure = repo.getBoolean(KEY_DISABLE_FLAG_SECURE, false)
            // 状态栏功能组（快照与主构造默认值一致：两个开关都默认关）
            statusbarBlackOnLight = repo.getBoolean(KEY_STATUSBAR_BLACK_ON_LIGHT, false)
            statusbarCenterItems = repo.getBoolean(KEY_STATUSBAR_CENTER_ITEMS, false)
            statusbarChargingInfo = repo.getBoolean(KEY_STATUSBAR_CHARGING_INFO, false)
            statusbarChargingInfoDuration = repo.getInt(KEY_STATUSBAR_CHARGING_INFO_DURATION, 5).coerceIn(0, 15)
            // 260 自定义跨 Activity 动画：总开关默认关 + 数值参数（热重载）。
            customActivityTransition = repo.getBoolean(KEY_CUSTOM_ACTIVITY_TRANSITION, false)
            atPreset = repo.getInt(KEY_AT_PRESET, 1).coerceIn(0, 1)
            atOpenFromX = repo.getInt(KEY_AT_OPEN_FROM_X, 0).coerceIn(-200, 200)
            atOpenFromY = repo.getInt(KEY_AT_OPEN_FROM_Y, 0).coerceIn(-200, 200)
            atOpenScale = repo.getInt(KEY_AT_OPEN_SCALE, 85).coerceIn(30, 200)
            atOpenParallaxScale = repo.getInt(KEY_AT_OPEN_PARALLAX_SCALE, 105).coerceIn(30, 200)
            atOpenParallaxX = repo.getInt(KEY_AT_OPEN_PARALLAX_X, 0).coerceIn(-200, 200)
            atOpenParallaxY = repo.getInt(KEY_AT_OPEN_PARALLAX_Y, 0).coerceIn(-200, 200)
            atOpenMainFade = repo.getInt(KEY_AT_OPEN_MAIN_FADE, 13).coerceIn(1, 100)
            atOpenFade = repo.getInt(KEY_AT_OPEN_FADE, 42).coerceIn(1, 100)
            atOpenMainAlphaFrom = repo.getInt(KEY_AT_OPEN_MAIN_ALPHA_FROM, 0).coerceIn(0, 100)
            atOpenParAlphaTo = repo.getInt(KEY_AT_OPEN_PAR_ALPHA_TO, 40).coerceIn(0, 100)
            atCloseToX = repo.getInt(KEY_AT_CLOSE_TO_X, 0).coerceIn(-200, 200)
            atCloseToY = repo.getInt(KEY_AT_CLOSE_TO_Y, 0).coerceIn(-200, 200)
            atCloseScale = repo.getInt(KEY_AT_CLOSE_SCALE, 90).coerceIn(30, 200)
            atCloseParallaxScale = repo.getInt(KEY_AT_CLOSE_PARALLAX_SCALE, 110).coerceIn(30, 200)
            atCloseParallaxX = repo.getInt(KEY_AT_CLOSE_PARALLAX_X, 0).coerceIn(-200, 200)
            atCloseParallaxY = repo.getInt(KEY_AT_CLOSE_PARALLAX_Y, 0).coerceIn(-200, 200)
            atCloseMainFade = repo.getInt(KEY_AT_CLOSE_MAIN_FADE, 13).coerceIn(1, 100)
            atCloseFade = repo.getInt(KEY_AT_CLOSE_FADE, 42).coerceIn(1, 100)
            atCloseMainAlphaTo = repo.getInt(KEY_AT_CLOSE_MAIN_ALPHA_TO, 0).coerceIn(0, 100)
            atCloseParAlphaFrom = repo.getInt(KEY_AT_CLOSE_PAR_ALPHA_FROM, 100).coerceIn(0, 100)
            atOpenMainBezierX1 = repo.getInt(KEY_AT_OPEN_MAIN_BEZIER_X1, -1).coerceIn(-1, 100)
            atOpenMainBezierY1 = repo.getInt(KEY_AT_OPEN_MAIN_BEZIER_Y1, -1).coerceIn(-1, 100)
            atOpenMainBezierX2 = repo.getInt(KEY_AT_OPEN_MAIN_BEZIER_X2, -1).coerceIn(-1, 100)
            atOpenMainBezierY2 = repo.getInt(KEY_AT_OPEN_MAIN_BEZIER_Y2, -1).coerceIn(-1, 100)
            atOpenMainDuration = repo.getInt(KEY_AT_OPEN_MAIN_DURATION, 400).coerceIn(1, 2000)
            atOpenParBezierX1 = repo.getInt(KEY_AT_OPEN_PAR_BEZIER_X1, -1).coerceIn(-1, 100)
            atOpenParBezierY1 = repo.getInt(KEY_AT_OPEN_PAR_BEZIER_Y1, -1).coerceIn(-1, 100)
            atOpenParBezierX2 = repo.getInt(KEY_AT_OPEN_PAR_BEZIER_X2, -1).coerceIn(-1, 100)
            atOpenParBezierY2 = repo.getInt(KEY_AT_OPEN_PAR_BEZIER_Y2, -1).coerceIn(-1, 100)
            atOpenParDuration = repo.getInt(KEY_AT_OPEN_PAR_DURATION, 400).coerceIn(1, 2000)
            atCloseMainBezierX1 = repo.getInt(KEY_AT_CLOSE_MAIN_BEZIER_X1, -1).coerceIn(-1, 100)
            atCloseMainBezierY1 = repo.getInt(KEY_AT_CLOSE_MAIN_BEZIER_Y1, -1).coerceIn(-1, 100)
            atCloseMainBezierX2 = repo.getInt(KEY_AT_CLOSE_MAIN_BEZIER_X2, -1).coerceIn(-1, 100)
            atCloseMainBezierY2 = repo.getInt(KEY_AT_CLOSE_MAIN_BEZIER_Y2, -1).coerceIn(-1, 100)
            atCloseMainDuration = repo.getInt(KEY_AT_CLOSE_MAIN_DURATION, 400).coerceIn(1, 2000)
            atCloseParBezierX1 = repo.getInt(KEY_AT_CLOSE_PAR_BEZIER_X1, -1).coerceIn(-1, 100)
            atCloseParBezierY1 = repo.getInt(KEY_AT_CLOSE_PAR_BEZIER_Y1, -1).coerceIn(-1, 100)
            atCloseParBezierX2 = repo.getInt(KEY_AT_CLOSE_PAR_BEZIER_X2, -1).coerceIn(-1, 100)
            atCloseParBezierY2 = repo.getInt(KEY_AT_CLOSE_PAR_BEZIER_Y2, -1).coerceIn(-1, 100)
            atCloseParDuration = repo.getInt(KEY_AT_CLOSE_PAR_DURATION, 400).coerceIn(1, 2000)
            // 旋转 + 锚点（4 段各自独立；默认 0°、中心锚点）
            atOpenMainRotate = repo.getInt(KEY_AT_OPEN_MAIN_ROTATE, 0).coerceIn(-180, 180)
            atOpenMainPivotX = repo.getInt(KEY_AT_OPEN_MAIN_PIVOT_X, 0).coerceIn(-300, 300)
            atOpenMainPivotY = repo.getInt(KEY_AT_OPEN_MAIN_PIVOT_Y, 0).coerceIn(-300, 300)
            atOpenParRotate = repo.getInt(KEY_AT_OPEN_PAR_ROTATE, 0).coerceIn(-180, 180)
            atOpenParPivotX = repo.getInt(KEY_AT_OPEN_PAR_PIVOT_X, 0).coerceIn(-300, 300)
            atOpenParPivotY = repo.getInt(KEY_AT_OPEN_PAR_PIVOT_Y, 0).coerceIn(-300, 300)
            atCloseMainRotate = repo.getInt(KEY_AT_CLOSE_MAIN_ROTATE, 0).coerceIn(-180, 180)
            atCloseMainPivotX = repo.getInt(KEY_AT_CLOSE_MAIN_PIVOT_X, 0).coerceIn(-300, 300)
            atCloseMainPivotY = repo.getInt(KEY_AT_CLOSE_MAIN_PIVOT_Y, 0).coerceIn(-300, 300)
            atCloseParRotate = repo.getInt(KEY_AT_CLOSE_PAR_ROTATE, 0).coerceIn(-180, 180)
            atCloseParPivotX = repo.getInt(KEY_AT_CLOSE_PAR_PIVOT_X, 0).coerceIn(-300, 300)
            atCloseParPivotY = repo.getInt(KEY_AT_CLOSE_PAR_PIVOT_Y, 0).coerceIn(-300, 300)
            customTaskTransition = repo.getBoolean(KEY_CUSTOM_TASK_TRANSITION, false)
            // 亮屏解锁进入应用界面动画 snapshot（总开关默认关 + MIUI 预设数值）。
            customScreenOnUnlockAnim = repo.getBoolean(KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM, false)
            suPreset = repo.getInt(KEY_SU_PRESET, 1).coerceIn(0, 1)
            suCustomized = repo.getBoolean(KEY_SU_CUSTOMIZED, false)
            suFromX = repo.getInt(KEY_SU_FROM_X, 0).coerceIn(-200, 200)
            suFromY = repo.getInt(KEY_SU_FROM_Y, 0).coerceIn(-200, 200)
            suScale = repo.getInt(KEY_SU_SCALE, 85).coerceIn(30, 200)
            suRotate = repo.getInt(KEY_SU_ROTATE, 0).coerceIn(-180, 180)
            suPivotX = repo.getInt(KEY_SU_PIVOT_X, 0).coerceIn(-300, 300)
            suPivotY = repo.getInt(KEY_SU_PIVOT_Y, 0).coerceIn(-300, 300)
            suAlpha = repo.getInt(KEY_SU_ALPHA, 0).coerceIn(0, 100)
            suFade = repo.getInt(KEY_SU_FADE, 100).coerceIn(1, 100)
            suBx1 = repo.getInt(KEY_SU_BX1, 5).coerceIn(-1, 100)
            suBy1 = repo.getInt(KEY_SU_BY1, 70).coerceIn(-1, 100)
            suBx2 = repo.getInt(KEY_SU_BX2, 10).coerceIn(-1, 100)
            suBy2 = repo.getInt(KEY_SU_BY2, 100).coerceIn(-1, 100)
            suDur = repo.getInt(KEY_SU_DUR, 400).coerceIn(1, 2000)
            customScreenOffUnlockAnim = repo.getBoolean(KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM, false)
            soPreset = repo.getInt(KEY_SO_PRESET, 1).coerceIn(0, 1)
            soCustomized = repo.getBoolean(KEY_SO_CUSTOMIZED, false)
            soFromX = repo.getInt(KEY_SO_FROM_X, 0).coerceIn(-200, 200)
            soFromY = repo.getInt(KEY_SO_FROM_Y, 0).coerceIn(-200, 200)
            soScale = repo.getInt(KEY_SO_SCALE, 85).coerceIn(30, 200)
            soRotate = repo.getInt(KEY_SO_ROTATE, 0).coerceIn(-180, 180)
            soPivotX = repo.getInt(KEY_SO_PIVOT_X, 0).coerceIn(-300, 300)
            soPivotY = repo.getInt(KEY_SO_PIVOT_Y, 0).coerceIn(-300, 300)
            soAlpha = repo.getInt(KEY_SO_ALPHA, 0).coerceIn(0, 100)
            soFade = repo.getInt(KEY_SO_FADE, 100).coerceIn(1, 100)
            soBx1 = repo.getInt(KEY_SO_BX1, 5).coerceIn(-1, 100)
            soBy1 = repo.getInt(KEY_SO_BY1, 70).coerceIn(-1, 100)
            soBx2 = repo.getInt(KEY_SO_BX2, 10).coerceIn(-1, 100)
            soBy2 = repo.getInt(KEY_SO_BY2, 100).coerceIn(-1, 100)
            soDur = repo.getInt(KEY_SO_DUR, 400).coerceIn(1, 2000)
            // 自定义旋转动画（独立一套）snapshot：默认关 + 大风车预设（默认槽位）+ 全套数值。
            customRotationAnim = repo.getBoolean(KEY_CUSTOM_ROTATION_ANIM, false)
            raPreset = repo.getInt(KEY_RA_PRESET, 0).coerceIn(0, 1)
            raCustomized = repo.getBoolean(KEY_RA_CUSTOMIZED, false)
            raS90EFromX = repo.getInt(KEY_RA_S90E_FROM_X, 0).coerceIn(-200, 200)
            raS90EFromY = repo.getInt(KEY_RA_S90E_FROM_Y, 0).coerceIn(-200, 200)
            raS90EScale = repo.getInt(KEY_RA_S90E_SCALE, 100).coerceIn(30, 200)
            raS90ERotate = repo.getInt(KEY_RA_S90E_ROTATE, 90).coerceIn(-180, 180)
            raS90EAlpha = repo.getInt(KEY_RA_S90E_ALPHA, 0).coerceIn(0, 100)
            raS90EFade = repo.getInt(KEY_RA_S90E_FADE, 100).coerceIn(1, 100)
            raS90EBx1 = repo.getInt(KEY_RA_S90E_BX1, 5).coerceIn(-1, 100)
            raS90EBy1 = repo.getInt(KEY_RA_S90E_BY1, 50).coerceIn(-1, 100)
            raS90EBx2 = repo.getInt(KEY_RA_S90E_BX2, 20).coerceIn(-1, 100)
            raS90EBy2 = repo.getInt(KEY_RA_S90E_BY2, 100).coerceIn(-1, 100)
            raS90EDur = repo.getInt(KEY_RA_S90E_DUR, 500).coerceIn(1, 2000)
            raS90XFromX = repo.getInt(KEY_RA_S90X_FROM_X, 0).coerceIn(-200, 200)
            raS90XFromY = repo.getInt(KEY_RA_S90X_FROM_Y, 0).coerceIn(-200, 200)
            raS90XScale = repo.getInt(KEY_RA_S90X_SCALE, 100).coerceIn(30, 200)
            raS90XRotate = repo.getInt(KEY_RA_S90X_ROTATE, 90).coerceIn(-180, 180)
            raS90XAlpha = repo.getInt(KEY_RA_S90X_ALPHA, 0).coerceIn(0, 100)
            raS90XFade = repo.getInt(KEY_RA_S90X_FADE, 100).coerceIn(1, 100)
            raS90XBx1 = repo.getInt(KEY_RA_S90X_BX1, 5).coerceIn(-1, 100)
            raS90XBy1 = repo.getInt(KEY_RA_S90X_BY1, 50).coerceIn(-1, 100)
            raS90XBx2 = repo.getInt(KEY_RA_S90X_BX2, 20).coerceIn(-1, 100)
            raS90XBy2 = repo.getInt(KEY_RA_S90X_BY2, 100).coerceIn(-1, 100)
            raS90XDur = repo.getInt(KEY_RA_S90X_DUR, 500).coerceIn(1, 2000)
            raS180EFromX = repo.getInt(KEY_RA_S180E_FROM_X, 0).coerceIn(-200, 200)
            raS180EFromY = repo.getInt(KEY_RA_S180E_FROM_Y, 0).coerceIn(-200, 200)
            raS180EScale = repo.getInt(KEY_RA_S180E_SCALE, 100).coerceIn(30, 200)
            raS180ERotate = repo.getInt(KEY_RA_S180E_ROTATE, 180).coerceIn(-180, 180)
            raS180EAlpha = repo.getInt(KEY_RA_S180E_ALPHA, 0).coerceIn(0, 100)
            raS180EFade = repo.getInt(KEY_RA_S180E_FADE, 100).coerceIn(1, 100)
            raS180EBx1 = repo.getInt(KEY_RA_S180E_BX1, 5).coerceIn(-1, 100)
            raS180EBy1 = repo.getInt(KEY_RA_S180E_BY1, 50).coerceIn(-1, 100)
            raS180EBx2 = repo.getInt(KEY_RA_S180E_BX2, 20).coerceIn(-1, 100)
            raS180EBy2 = repo.getInt(KEY_RA_S180E_BY2, 100).coerceIn(-1, 100)
            raS180EDur = repo.getInt(KEY_RA_S180E_DUR, 600).coerceIn(1, 2000)
            raS180XFromX = repo.getInt(KEY_RA_S180X_FROM_X, 0).coerceIn(-200, 200)
            raS180XFromY = repo.getInt(KEY_RA_S180X_FROM_Y, 0).coerceIn(-200, 200)
            raS180XScale = repo.getInt(KEY_RA_S180X_SCALE, 100).coerceIn(30, 200)
            raS180XRotate = repo.getInt(KEY_RA_S180X_ROTATE, 180).coerceIn(-180, 180)
            raS180XAlpha = repo.getInt(KEY_RA_S180X_ALPHA, 0).coerceIn(0, 100)
            raS180XFade = repo.getInt(KEY_RA_S180X_FADE, 100).coerceIn(1, 100)
            raS180XBx1 = repo.getInt(KEY_RA_S180X_BX1, 5).coerceIn(-1, 100)
            raS180XBy1 = repo.getInt(KEY_RA_S180X_BY1, 50).coerceIn(-1, 100)
            raS180XBx2 = repo.getInt(KEY_RA_S180X_BX2, 20).coerceIn(-1, 100)
            raS180XBy2 = repo.getInt(KEY_RA_S180X_BY2, 100).coerceIn(-1, 100)
            raS180XDur = repo.getInt(KEY_RA_S180X_DUR, 600).coerceIn(1, 2000)
            raS90EPivotX = repo.getInt(KEY_RA_S90E_PIVOT_X, 110).coerceIn(-300, 300)
            raS90EPivotY = repo.getInt(KEY_RA_S90E_PIVOT_Y, 100).coerceIn(-300, 300)
            raS90XPivotX = repo.getInt(KEY_RA_S90X_PIVOT_X, 110).coerceIn(-300, 300)
            raS90XPivotY = repo.getInt(KEY_RA_S90X_PIVOT_Y, 100).coerceIn(-300, 300)
            raS180EPivotX = repo.getInt(KEY_RA_S180E_PIVOT_X, 110).coerceIn(-300, 300)
            raS180EPivotY = repo.getInt(KEY_RA_S180E_PIVOT_Y, 100).coerceIn(-300, 300)
            raS180XPivotX = repo.getInt(KEY_RA_S180X_PIVOT_X, 110).coerceIn(-300, 300)
            raS180XPivotY = repo.getInt(KEY_RA_S180X_PIVOT_Y, 100).coerceIn(-300, 300)
        
        }
    }
}

/**
 * 界面侧的配置状态容器：读一次偏好 → 之后所有写操作同步更新内存态与持久化。
 *
 * 为什么不直接用 `mutableStateOf(fromPrefs(repo))` 包整个 [NevisConfig]：
 * 那样任何一个字段变化都会让整棵树重组（含主题重算）。这里每个字段一个 State，
 * 只有真正变化的那一处重组。
 */
class ConfigStore(private val repo: XposedRepo) {

    // ★ 升级迁移：每次构建时检查 schema，把旧「跟随系统 = 0」哨兵改写为 -1。
    //   幂等（schema 已为当前版本即跳过），仅在 App 进程首次构造本类时真正落盘一次。
    init {
        NevisConfig.migrateIfNeeded(repo)
        // 布局模式：把已生效偏好同步到进程级镜像，供无 config 参数的 widget 读取。
        BarLayoutRuntime.useCompact.value = readB(NevisConfig.KEY_COMPACT_LAYOUT, true)
        BarLayoutRuntime.showBackToTopFab.value = readB(NevisConfig.KEY_SHOW_BACK_TO_TOP_FAB, true)
        // 主题色预设：同步到进程级镜像，让所有页面的 NevisTheme 共享同一状态（跨页即时生效）。
        ThemeColorRuntime.preset.value = readI(
            NevisConfig.KEY_THEME_COLOR_PRESET,
            NevisConfig.THEME_COLOR_PRESET_FOLLOW_SYSTEM
        ).coerceIn(0, NevisConfig.THEME_COLOR_PRESET_MAX)
        // 主题计算输入：同步到进程级镜像，让所有页面的 NevisTheme 共享同一状态（跨页即时生效）。
        // 用 committed 值（repo.getX）而非 readX（pending 优先）——这些键不走 pending 门控，
        // 且镜像应反映已落盘的生效配置；每次构造都同步一次，确保多实例首帧一致。
        ThemeConfigRuntime.dynamicColor.value = repo.getBoolean(NevisConfig.KEY_DYNAMIC_COLOR, true)
        ThemeConfigRuntime.seedSource.value = repo.getInt(NevisConfig.KEY_SEED_SOURCE, NevisConfig.SEED_SOURCE_ROM)
        ThemeConfigRuntime.paletteStyle.value = repo.getInt(NevisConfig.KEY_PALETTE_STYLE, NevisConfig.PALETTE_STYLE_TONAL_SPOT)
        ThemeConfigRuntime.colorSpec.value = repo.getInt(NevisConfig.KEY_COLOR_SPEC, NevisConfig.COLOR_SPEC_2026)
        ThemeConfigRuntime.customSeed.value = repo.getInt(NevisConfig.KEY_CUSTOM_SEED, NevisConfig.DEFAULT_SEED)
        ThemeConfigRuntime.forceAmoled.value = repo.getBoolean(NevisConfig.KEY_FORCE_AMOLED, false)
        ThemeConfigRuntime.themeMode.value = repo.getInt(NevisConfig.KEY_THEME_MODE, NevisConfig.THEME_FOLLOW_SYSTEM)
        ThemeConfigRuntime.displayScale.value = NevisConfig.coerceDisplayScale(
            repo.getFloat(NevisConfig.KEY_DISPLAY_SCALE, NevisConfig.DISPLAY_SCALE_DEFAULT)
        )
        // COUI 按压动效：同步到进程级镜像，让所有页面的 NevisTheme 共享同一状态（跨页即时生效）。
        CouiRippleRuntime.useMdRipple.value = readB(NevisConfig.KEY_COUI_MD_RIPPLE, false)
    }

    // ---- 读：pending 优先（所见即所得），没有待应用改动时回落 committed ----

    private fun readB(key: String, def: Boolean) =
        (PendingStore.get(repo, key) as? Boolean) ?: repo.getBoolean(key, def)
    private fun readI(key: String, def: Int) =
        (PendingStore.get(repo, key) as? Int) ?: repo.getInt(key, def)
    private fun readF(key: String, def: Float) =
        (PendingStore.get(repo, key) as? Float) ?: repo.getFloat(key, def)
    private fun readS(key: String, def: String) =
        (PendingStore.get(repo, key) as? String) ?: repo.getString(key, def)

    val masterSwitch: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_MASTER_SWITCH, true))
    /** 主题计算输入：与 [ThemeConfigRuntime] 共享同一进程级状态，任一页改动后所有页面即时重组。 */
    val dynamicColor: MutableState<Boolean> = ThemeConfigRuntime.dynamicColor
    val seedSource: MutableState<Int> = ThemeConfigRuntime.seedSource
    val paletteStyle: MutableState<Int> = ThemeConfigRuntime.paletteStyle
    val colorSpec: MutableState<Int> = ThemeConfigRuntime.colorSpec
    val customSeed: MutableState<Int> = ThemeConfigRuntime.customSeed
    /** 主题色预设状态（0=CouiBlue…8=FollowSystem）。与 [ThemeColorRuntime] 共享同一进程级状态，跨页即时同步。 */
    val themeColorPreset: MutableState<Int> = ThemeColorRuntime.preset
    val forceAmoled: MutableState<Boolean> = ThemeConfigRuntime.forceAmoled
    val themeMode: MutableState<Int> = ThemeConfigRuntime.themeMode
    /** 双主题 UI 风格状态（0=M3E，1=COUI）。 */
    val uiTheme: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_UI_THEME, NevisConfig.UI_THEME_M3E).coerceIn(0, 1))
    /** COUI 按压动效状态。与 [CouiRippleRuntime] 共享进程级状态，跨页即时同步。 */
    val couiMdRipple: MutableState<Boolean> = CouiRippleRuntime.useMdRipple
    val showLauncherIcon: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_SHOW_LAUNCHER_ICON, true))
    /** 显示大小倍率。与 [ThemeConfigRuntime] 共享进程级状态，跨页即时同步。 */
    val displayScale: MutableState<Float> = ThemeConfigRuntime.displayScale
    /** 紧凑布局开关（true=紧凑小屏档，默认；false=标准 Material3/CSE）。与 [BarLayoutRuntime] 共享同一状态。 */
    val compactLayout: MutableState<Boolean> = BarLayoutRuntime.useCompact
    /** 显示「返回顶部」FAB（默认开）。与 [BarLayoutRuntime] 共享同一进程级状态。 */
    val showBackToTopFab: MutableState<Boolean> = BarLayoutRuntime.showBackToTopFab
    /** 修复 QS 面板上滑退出时反复复位重播动画（作用于 SystemUI）。 */
    val fixQsSwipeExit: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_FIX_QS_SWIPE_EXIT, false))
    /** 禁止 QS 磁贴播放回弹动画（作用于 SystemUI）。 */
    val disableQsBounce: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_DISABLE_QS_BOUNCE, false))
    /** 强制启用安卓14样式返回指示器（胶囊），无视安卓版本号（作用于 SystemUI）。 */
    val forceA14BackIndicator: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_FORCE_A14_BACK_INDICATOR, false))
    /** 强制启用安卓14样式电源菜单，无视安卓版本号（作用于 SystemUI）。 */
    val forceA14PowerMenu: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_FORCE_A14_POWER_MENU, false))
    /** 详细日志（排查问题用；不属于任何作用域，立即生效）。 */
    val verboseLog: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_VERBOSE_LOG, false))
    /** 莫奈取色优化（QS 配色覆盖）。作用于 SystemUI。 */
    val monetQsOptimize: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_MONET_QS_OPTIMIZE, false))
    val qsScrimOpacity: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_QS_SCRIM_OPACITY, 70))
    val qsScrimConcentration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_QS_SCRIM_CONCENTRATION, 50))
    /** NevisQS 面板遮罩不透明度（总开关开启时接管莫奈取色优化的同名设置）。 */
    val nevisQsScrimOpacity: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_NEVIS_QS_SCRIM_OPACITY, 70))
    /** NevisQS 面板遮罩染色浓度（总开关开启时接管莫奈取色优化的同名设置）。 */
    val nevisQsScrimConcentration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_NEVIS_QS_SCRIM_CONCENTRATION, 50))
    /** M3E 亮度条（B2 样式）开关。作用于 SystemUI 作用域。 */
    val monetM3eBrightness: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_MONET_M3E_BRIGHTNESS, false))
    /** 安卓17样式 QS 磁贴展开卡片（独立浮层 + 连贯物理位移动画）。作用于 SystemUI 作用域。 */
    val qsTileDetailCard: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_QS_TILE_DETAIL_CARD, false))
    /** 锁屏双击时钟息屏。作用于 SystemUI 作用域。 */
    val lockDoubleTapClockSleep: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP, false))
    /** Pixel 风格锁屏时钟。作用于 SystemUI 作用域。 */
    val pixelClock: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_PIXEL_CLOCK, false))
    /** Pixel 风格锁屏时钟视觉风格（0=简洁，1=数字重叠）。作用于 SystemUI 作用域。 */
    val pixelClockStyle: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_PIXEL_CLOCK_STYLE, 0).coerceIn(0, 1))
    /** 时钟淡出动画总开关。作用于 SystemUI 作用域。 */
    val pixelClockFadeOut: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT, false))
    /** 时钟淡出动画倍率（0~100，100=1.00x）。作用于 SystemUI 作用域。 */
    val pixelClockFadeOutScale: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT_SCALE, 100).coerceIn(0, 100))
    /** 解锁界面背景不透明度总开关。作用于 SystemUI 作用域。 */
    val unlockBgOpacityEnabled: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, false))
    /** 解锁界面背景不透明度（0~100，默认 100）。作用于 SystemUI 作用域。 */
    val unlockBgOpacity: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_UNLOCK_BG_OPACITY, 100))
    /** 解锁界面背景模糊壁纸。作用于 SystemUI 作用域。 */
    val unlockBgBlur: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_UNLOCK_BG_BLUR, false))
    /** 解锁界面背景遮罩莫奈取色。作用于 SystemUI 作用域。 */
    val unlockBgMonet: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_UNLOCK_BG_MONET, false))
    /** 解锁界面背景模糊半径目标值（0~150 px）。作用于 SystemUI 作用域。 */
    val unlockBgBlurRadius: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_UNLOCK_BG_BLUR_RADIUS, 25).coerceIn(0, 150))
    /** 解锁界面背景遮罩染色浓度（0~100，默认 50）。作用于 SystemUI 作用域。 */
    val unlockBgMonetConcentration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_UNLOCK_BG_MONET_CONCENTRATION, 50).coerceIn(0, 100))
    /** 锁屏壁纸遮罩不透明度（-1=跟随系统，0~100 绝对值，越高越暗）。作用于 SystemUI 作用域。 */
    val lockscreenScrimOpacity: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY, -1).coerceIn(-1, 100))
    /** OnyxUI Home「应用启动模糊」强度（-1=跟随系统，0~150 直接为 px）。作用于桌面作用域。 */
    val launcherAppBlur: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_LAUNCHER_APP_BLUR, -1).coerceIn(-1, 150))
    /** 返回桌面 / 最近任务 / 应用抽屉 共用壁纸模糊半径（-1=跟随系统，0~150 直接为 px）。作用于桌面作用域。 */
    val launcherBlurRadius: MutableState<Int> =
        mutableStateOf(NevisConfig.readLauncherBlurRadius(repo))
    /** 划卡结束进程应用白名单（\n 分隔包名）。作用于桌面作用域，同时也是唯一门控：非空即开启。 */
    val launcherSwipeKillPackages: MutableState<String> =
        mutableStateOf(readS(NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES, ""))
    // ---- Launcher3 过渡动画三组（每项一个 State，-1=跟随系统）----
    // 启动组：三条各自的贝塞尔初曲度/末曲度 + 速度（key 沿用历史名，语义为曲线，-1..100）
    val startXStiffness: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_X_STIFFNESS, -1).coerceIn(-1, 100))
    val startXDamping: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_X_DAMPING, -1).coerceIn(-1, 100))
    val startYStiffness: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_Y_STIFFNESS, -1).coerceIn(-1, 100))
    val startYDamping: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_Y_DAMPING, -1).coerceIn(-1, 100))
    val startScaleStiffness: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_SCALE_STIFFNESS, -1).coerceIn(-1, 100))
    val startScaleDamping: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_SCALE_DAMPING, -1).coerceIn(-1, 100))
    // 270：控制点横向位置 + 每条曲线时长
    val startXCurveX1: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_X_CURVE_X1, -1).coerceIn(-1, 100))
    val startXCurveX2: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_X_CURVE_X2, -1).coerceIn(-1, 100))
    val startXDuration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_X_DURATION, -1).let { if (it < 0) -1 else it.coerceIn(1, 2000) })
    val startYCurveX1: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_Y_CURVE_X1, -1).coerceIn(-1, 100))
    val startYCurveX2: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_Y_CURVE_X2, -1).coerceIn(-1, 100))
    val startYDuration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_Y_DURATION, -1).let { if (it < 0) -1 else it.coerceIn(1, 2000) })
    val startScaleCurveX1: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_SCALE_CURVE_X1, -1).coerceIn(-1, 100))
    val startScaleCurveX2: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_SCALE_CURVE_X2, -1).coerceIn(-1, 100))
    val startScaleDuration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_START_SCALE_DURATION, -1).let { if (it < 0) -1 else it.coerceIn(1, 2000) })
    val launcherIconAnimOpenDuration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_LAUNCHER_ICON_ANIM_OPEN_DURATION, -1).coerceIn(-1, 300))
    // 一般组
    val launcherIconAnimIconFade: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE, -1).coerceIn(-1, 500))
    val launcherIconAnimRevealDuration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION, -1).coerceIn(-1, 300))
    // 退出组
    val exitXStiffness: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_X_STIFFNESS, -1).coerceIn(-1, 2000))
    val exitXDamping: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_X_DAMPING, -1).coerceIn(-1, 250))
    val exitYStiffness: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_Y_STIFFNESS, -1).coerceIn(-1, 2000))
    val exitYDamping: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_Y_DAMPING, -1).coerceIn(-1, 250))
    val exitScaleStiffness: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_SCALE_STIFFNESS, -1).coerceIn(-1, 2000))
    val exitScaleDamping: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_SCALE_DAMPING, -1).coerceIn(-1, 250))
    val exitSpeed: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_SPEED, -1).coerceIn(-1, 200))
    /** 触摸不打断退出动画。作用于桌面作用域，改动走 pending 门控，重启桌面生效。默认关。 */
    val exitAnimTouchKeep: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP, false))
    /** 图标并行动画：仅主开关开启时显示，默认关。 */
    val exitIconParallelAnim: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM, false))
    // ---- 图标增强 + 退出动画数值（桌面进程，改动走 pending，重启桌面生效）----
    val iconFillLegacy: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_ICON_FILL_LEGACY, false))
    val iconBgFromIcon: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_ICON_BG_FROM_ICON, false))
    val iconExitFollowBg: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_ICON_EXIT_FOLLOW_BG, false))
    /** 铺满缩放倍率：百分比 50~100，85=默认，100=完全盖满容器（仅铺满开关开启时有意义）。 */
    val iconFillLegacyScale: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_ICON_FILL_LEGACY_SCALE, 85).coerceIn(50, 100))
    /** 图标主色背景仅对非自适应图标染色（染色开关开启时的子开关）。 */
    val iconBgFromIconLegacyOnly: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY, false))
    /** 背景取色模式：0=整体主色，1=四周颜色（染色开关开启时的分段按钮）。 */
    val iconBgColorMode: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_ICON_BG_COLOR_MODE, 0).coerceIn(0, 1))
    val exitFlingFriction: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_FLING_FRICTION, -1).coerceIn(-1, 500))
    val exitThrowForce: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_EXIT_THROW_FORCE, -1).coerceIn(-1, 500))
    /** 亮度条线性调节。作用于 SystemUI 作用域；不进门控，拨动即时生效。 */
    val brightnessLinear: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_BRIGHTNESS_LINEAR, false))

    // ---- 0.2.47 新增功能：界面状态（每项一个 State，避免整树重组）----
    val fixFullscreenCollapseBars: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS, false))
    val hideEmergencyCallButton: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_HIDE_EMERGENCY_CALL_BUTTON, false))
    val appDetailInfo: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_APP_DETAIL_INFO, false))
    val showNevisSettingsEntry: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_SHOW_NEVIS_SETTINGS_ENTRY, true))
    val deskclockCompactUi: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_DESKCLOCK_COMPACT_UI, false))
    val qsAppWindowSink: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_QS_APP_WINDOW_SINK, false))
    val qsAppWindowSinkFactor: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR, 100).coerceIn(50, 200))
    /** 禁用 FLAG_SECURE。默认关闭；登记进 SCOPE_TAGS（system_server + SystemUI），确认后重启作用域生效。 */
    val disableFlagSecure: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_DISABLE_FLAG_SECURE, false))

    // ---- OnyxUI 修复（默认全关，经 pending 门控重启作用域生效）----
    val w527StatusBarTapGuard: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_W527_STATUS_BAR_TAP_GUARD, false))
    val w527QsBounce: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_W527_QS_BOUNCE, false))
    val w527QsEditor: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_W527_QS_EDITOR, false))
    val w527ColorFade: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_W527_COLOR_FADE, false))
    val w527RadioStats: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_W527_RADIO_STATS, false))

    // ---- 状态栏功能组（「系统界面 → 状态栏」页，先于「修复」组展示）----
    /** 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色。作用于 SystemUI 作用域。默认关。 */
    val statusbarBlackOnLight: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_STATUSBAR_BLACK_ON_LIGHT, false))
    /** 242 状态栏控件居中：电池 / 时钟等控件在容器内垂直居中（左右不变）。默认关。 */
    val statusbarCenterItems: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_STATUSBAR_CENTER_ITEMS, false))
    /** 下拉通知中心时在面板顶部显示充电电压/电流/功率（由旧状态栏长按迁移）。默认关。 */
    val statusbarChargingInfo: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_STATUSBAR_CHARGING_INFO, false))
    /** 显示时长（秒）：1~15，0=永久。 */
    val statusbarChargingInfoDuration: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_STATUSBAR_CHARGING_INFO_DURATION, 5).coerceIn(0, 15))

    // ---- NevisQS 面板（自绘控制中心）----
    /** 总门控（SystemUI hook 门控，默认关闭，拨动进 pending）。 */
    val nevisQsPanel: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_NEVIS_QS_PANEL, false))
    /** 自绘 4 列网格磁贴顺序（独立配置，逗号分隔 ID，不联动系统 QS）。 */
    val nevisQsTileLayout: MutableState<String> =
        mutableStateOf(
            readS(NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT, NevisConfig.DEFAULT_NEVIS_QS_TILE_LAYOUT)
        )
    init {
        // 控制中心内编辑态写回布局时同步内存态，避免设置页仍显示旧布局
        repo.addQsLayoutCommitListener { nevisQsTileLayout.value = it }
    }
    /** 自绘磁贴外观：默认「色块」（严格复刻莫奈取色优化 M3E 大色块）。 */
    val nevisQsTileStyle: MutableState<String> =
        mutableStateOf(
            readS(NevisConfig.KEY_NEVIS_QS_TILE_STYLE, NevisConfig.QS_TILE_STYLE_BLOCK)
        )
    /** M3E 样式 QS 磁贴图标（默认开启，仅作用于自绘 NevisQS 面板）。 */
    val m3eQsTileIcon: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_M3E_QS_TILE_ICON, true))
    /** QS 磁贴按压效果：默认 Amalor 连通宽度按压。 */
    val nevisQsTilePressEffect: MutableState<String> =
        mutableStateOf(
            readS(NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT, NevisConfig.QS_TILE_PRESS_AMALOR)
        )
    /** QS 磁贴未启用态圆角百分比（0~100），默认 46%。 */
    val nevisQsTileCornerInactive: MutableState<Int> =
        mutableStateOf(
            readI(
                NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE,
                NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
            ).coerceIn(0, 100)
        )
    /** QS 磁贴启用态圆角百分比（0~100），默认 46%。 */
    val nevisQsTileCornerActive: MutableState<Int> =
        mutableStateOf(
            readI(
                NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE,
                NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
            ).coerceIn(0, 100)
        )
    /** QS 磁贴未启用态背景色透明度百分比（0~100），默认 0%=保持原色。 */
    val nevisQsTileBgInactiveOpacity: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY, 0).coerceIn(0, 100))
    /** QS 磁贴已启用态背景色透明度百分比（0~100），默认 0%=保持原色。 */
    val nevisQsTileBgActiveOpacity: MutableState<Int> =
        mutableStateOf(readI(NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY, 0).coerceIn(0, 100))
    /** 磁贴背景：default=默认（色块/线框），liquid=液态玻璃。 */
    val nevisQsTileBgStyle: MutableState<String> =
        mutableStateOf(readS(NevisConfig.KEY_NEVIS_QS_TILE_BG_STYLE, NevisConfig.QS_TILE_BG_DEFAULT))
    /** 液态玻璃调节参数（对齐 clox droplet 参数，默认与 clox PANEL 一致）。 */
    val nevisQsGlassLook: MutableState<QSLiquidGlassLook> =
        mutableStateOf(readGlassLook())

    private fun readGlassLook(): QSLiquidGlassLook {
        val d = QSLiquidGlassLook.DEFAULT
        return QSLiquidGlassLook(
            blur = readB(NevisConfig.KEY_QS_GLASS_BLUR, d.blur),
            blurPx = readI(NevisConfig.KEY_QS_GLASS_BLUR_RADIUS, d.blurPx).coerceIn(2, 40),
            refract = readI(NevisConfig.KEY_QS_GLASS_REFRACT, d.refract).coerceIn(-100, 100),
            rim = readI(NevisConfig.KEY_QS_GLASS_RIM, d.rim).coerceIn(10, 100),
            mag = readI(NevisConfig.KEY_QS_GLASS_MAG, d.mag).coerceIn(0, 40),
            chroma = readI(NevisConfig.KEY_QS_GLASS_CHROMA, d.chroma).coerceIn(0, 100),
            tint = readI(NevisConfig.KEY_QS_GLASS_TINT, d.tint).coerceIn(0, 30),
            rimLight = readI(NevisConfig.KEY_QS_GLASS_RIM_LIGHT, d.rimLight).coerceIn(0, 100),
            spec = readI(NevisConfig.KEY_QS_GLASS_SPEC, d.spec).coerceIn(0, 60),
            shadow = readI(NevisConfig.KEY_QS_GLASS_SHADOW, d.shadow).coerceIn(0, 60),
            sampleScale = readI(NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE, d.sampleScale).coerceIn(20, 100),
            sampleFps = readI(NevisConfig.KEY_QS_GLASS_SAMPLE_FPS, d.sampleFps).coerceIn(0, 30),
            scrimOpacity = readI(NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY, d.scrimOpacity).coerceIn(0, 100),
            scrimConcentration = readI(
                NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION, d.scrimConcentration,
            ).coerceIn(0, 100),
            scrimTone = readI(NevisConfig.KEY_QS_GLASS_SCRIM_TONE, d.scrimTone).coerceIn(0, 2),
        )
    }
    /** 状态栏对齐方式：默认居右。 */
    val nevisQsStatusBarAlign: MutableState<String> =
        mutableStateOf(
            readS(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT)
        )
    /** 状态栏居左/居右间隔（1~25% 屏宽），默认 0%。 */
    val nevisQsStatusBarOffset: MutableState<Int> =
        mutableStateOf(
            readI(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET, 0).coerceIn(0, 25)
        )
    /** 自绘状态栏大小倍率（0.5~3.0，含图标、时钟、日期与提示文字），默认 1x。 */
    val nevisQsStatusBarScale: MutableState<Float> =
        mutableStateOf(
            readF(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE, 1f).coerceIn(0.5f, 3f)
        )
    /** 自绘状态栏行高（16~64dp），默认 24dp（与 16dp 图标行留 4dp 上下呼吸空间）。 */
    val nevisQsStatusBarHeight: MutableState<Int> =
        mutableStateOf(
            readI(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT, 24).coerceIn(16, 64)
        )
    /** 控制中心日期对齐方式：默认居左。 */
    val nevisQsDateAlign: MutableState<String> =
        mutableStateOf(
            readS(NevisConfig.KEY_NEVIS_QS_DATE_ALIGN, NevisConfig.QS_STATUS_BAR_ALIGN_LEFT)
        )
    /** 日期居左/居右间隔（1~25% 屏宽），默认 0%。 */
    val nevisQsDateOffset: MutableState<Int> =
        mutableStateOf(
            readI(NevisConfig.KEY_NEVIS_QS_DATE_OFFSET, 0).coerceIn(0, 25)
        )
    /** 状态栏电池百分比显示位置：默认电池图标内。 */
    val nevisQsStatusBarBatteryPercent: MutableState<String> =
        mutableStateOf(
            readS(
                NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT,
                NevisConfig.QS_BATTERY_PERCENT_INSIDE,
            )
        )
    /** 状态栏电池图标样式：默认实心电量块。 */
    val nevisQsStatusBarBatteryStyle: MutableState<String> =
        mutableStateOf(
            readS(
                NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE,
                NevisConfig.QS_BATTERY_STYLE_SOLID,
            )
        )
    /** 下拉 / 收起动画类型标记（默认原生；直写 committed + 广播，SystemUI 实时生效）。 */
    val shadeCollapseAnimType: MutableState<String> =
        mutableStateOf(
            NevisConfig.ShadeAnimTypes.normalize(
                readS(NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE, NevisConfig.ShadeAnimTypes.DEFAULT)
            )
        )

    // ---- 自定义跨 Activity 动画（「系统界面 → 动画 → Activity 转场」；hook 在 system_server）----
    /** 260：总开关改名自旧 MIUI 键，默认关闭。登记 SYSTEM_SERVER，拨动后进 pending 门控确认。 */
    val customActivityTransition: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_CUSTOM_ACTIVITY_TRANSITION, false))
    val customTaskTransition: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_CUSTOM_TASK_TRANSITION, false))
    /**
     * Launcher 图标动画总门控（默认关闭）。所有桌面动画数值子项在 hook 侧先判此键。
     * 登记 SCOPE_TAGS(LAUNCHER)，拨动进 pending、重启桌面确认后生效。
     */
    val launcherIconAnim: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_LAUNCHER_ICON_ANIM, false))
    // 数值参数：直读 committed（readI/readB 优先 pending，但这些键不进 pending），热重载。
    val atPreset: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_PRESET, 1).coerceIn(0, 1))
    /** 套用预设后是否手改过数值（预设卡片描述据此显示当前预设名 / 自定义）。 */
    val atCustomized: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_AT_CUSTOMIZED, false))
    val atOpenFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_FROM_X, 0).coerceIn(-200, 200))
    val atOpenFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_FROM_Y, 0).coerceIn(-200, 200))
    val atOpenScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_SCALE, 85).coerceIn(30, 200))
    val atOpenParallaxScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PARALLAX_SCALE, 105).coerceIn(30, 200))
    val atOpenParallaxX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PARALLAX_X, 0).coerceIn(-200, 200))
    val atOpenParallaxY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PARALLAX_Y, 0).coerceIn(-200, 200))
    val atOpenMainFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_FADE, 13).coerceIn(1, 100))
    val atOpenFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_FADE, 42).coerceIn(1, 100))
    val atOpenMainAlphaFrom: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_ALPHA_FROM, 0).coerceIn(0, 100))
    val atOpenParAlphaTo: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_ALPHA_TO, 40).coerceIn(0, 100))
    val atCloseToX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_TO_X, 0).coerceIn(-200, 200))
    val atCloseToY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_TO_Y, 0).coerceIn(-200, 200))
    val atCloseScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_SCALE, 90).coerceIn(30, 200))
    val atCloseParallaxScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PARALLAX_SCALE, 110).coerceIn(30, 200))
    val atCloseParallaxX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PARALLAX_X, 0).coerceIn(-200, 200))
    val atCloseParallaxY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PARALLAX_Y, 0).coerceIn(-200, 200))
    val atCloseMainFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_FADE, 13).coerceIn(1, 100))
    val atCloseFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_FADE, 42).coerceIn(1, 100))
    val atCloseMainAlphaTo: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_ALPHA_TO, 0).coerceIn(0, 100))
    val atCloseParAlphaFrom: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_ALPHA_FROM, 100).coerceIn(0, 100))
    val atOpenMainBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X1, -1).coerceIn(-1, 100))
    val atOpenMainBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y1, -1).coerceIn(-1, 100))
    val atOpenMainBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X2, -1).coerceIn(-1, 100))
    val atOpenMainBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y2, -1).coerceIn(-1, 100))
    val atOpenMainDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_DURATION, 400).coerceIn(1, 2000))
    val atOpenParBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X1, -1).coerceIn(-1, 100))
    val atOpenParBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y1, -1).coerceIn(-1, 100))
    val atOpenParBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X2, -1).coerceIn(-1, 100))
    val atOpenParBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y2, -1).coerceIn(-1, 100))
    val atOpenParDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_DURATION, 400).coerceIn(1, 2000))
    val atCloseMainBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X1, -1).coerceIn(-1, 100))
    val atCloseMainBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y1, -1).coerceIn(-1, 100))
    val atCloseMainBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X2, -1).coerceIn(-1, 100))
    val atCloseMainBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y2, -1).coerceIn(-1, 100))
    val atCloseMainDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_DURATION, 400).coerceIn(1, 2000))
    val atCloseParBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X1, -1).coerceIn(-1, 100))
    val atCloseParBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y1, -1).coerceIn(-1, 100))
    val atCloseParBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X2, -1).coerceIn(-1, 100))
    val atCloseParBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y2, -1).coerceIn(-1, 100))
    val atCloseParDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_DURATION, 400).coerceIn(1, 2000))

    // ---- 旋转 + 锚点（4 段各自独立；默认 0°、中心锚点，数值走草稿热重载）----
    val atOpenMainRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_ROTATE, 0).coerceIn(-180, 180))
    val atOpenMainPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_PIVOT_X, 0).coerceIn(-300, 300))
    val atOpenMainPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_MAIN_PIVOT_Y, 0).coerceIn(-300, 300))
    val atOpenParRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_ROTATE, 0).coerceIn(-180, 180))
    val atOpenParPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_PIVOT_X, 0).coerceIn(-300, 300))
    val atOpenParPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_OPEN_PAR_PIVOT_Y, 0).coerceIn(-300, 300))
    val atCloseMainRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_ROTATE, 0).coerceIn(-180, 180))
    val atCloseMainPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_PIVOT_X, 0).coerceIn(-300, 300))
    val atCloseMainPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_MAIN_PIVOT_Y, 0).coerceIn(-300, 300))
    val atCloseParRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_ROTATE, 0).coerceIn(-180, 180))
    val atCloseParPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_PIVOT_X, 0).coerceIn(-300, 300))
    val atCloseParPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_AT_CLOSE_PAR_PIVOT_Y, 0).coerceIn(-300, 300))
    // 两档模板：0=景深（0.4.76 更新）、1=平移。
    val ttPreset: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_PRESET, 1).coerceIn(0, 1))
    /** 套用预设后是否手改过数值（预设卡片描述据此显示当前预设名 / 自定义）。 */
    val ttCustomized: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_TT_CUSTOMIZED, false))
    /** 跨 Task 动画期间显示壁纸（0/1，默认 1=开）。 */
    val ttShowWallpaper: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_SHOW_WALLPAPER, 1).coerceIn(0, 1))
    /** 跨 Task 动画的 Activity 窗口圆角（0/1，默认 1=开）。 */
    val ttRoundedCorners: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_ROUNDED_CORNERS, 1).coerceIn(0, 1))
    val ttOpenFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_FROM_X, 0).coerceIn(-200, 200))
    val ttOpenFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_FROM_Y, 0).coerceIn(-200, 200))
    val ttOpenScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_SCALE, 85).coerceIn(30, 200))
    val ttOpenParallaxScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE, 105).coerceIn(30, 200))
    val ttOpenParallaxX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PARALLAX_X, 0).coerceIn(-200, 200))
    val ttOpenParallaxY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PARALLAX_Y, 0).coerceIn(-200, 200))
    val ttOpenMainFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_FADE, 13).coerceIn(1, 100))
    val ttOpenFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_FADE, 42).coerceIn(1, 100))
    val ttOpenMainAlphaFrom: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM, 0).coerceIn(0, 100))
    val ttOpenParAlphaTo: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO, 40).coerceIn(0, 100))
    val ttCloseToX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_TO_X, 0).coerceIn(-200, 200))
    val ttCloseToY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_TO_Y, 0).coerceIn(-200, 200))
    val ttCloseScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_SCALE, 90).coerceIn(30, 200))
    val ttCloseParallaxScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE, 110).coerceIn(30, 200))
    val ttCloseParallaxX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PARALLAX_X, 0).coerceIn(-200, 200))
    val ttCloseParallaxY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PARALLAX_Y, 0).coerceIn(-200, 200))
    val ttCloseMainFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_FADE, 13).coerceIn(1, 100))
    val ttCloseFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_FADE, 42).coerceIn(1, 100))
    val ttCloseMainAlphaTo: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO, 0).coerceIn(0, 100))
    val ttCloseParAlphaFrom: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM, 100).coerceIn(0, 100))
    val ttOpenMainBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1, -1).coerceIn(-1, 100))
    val ttOpenMainBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1, -1).coerceIn(-1, 100))
    val ttOpenMainBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2, -1).coerceIn(-1, 100))
    val ttOpenMainBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2, -1).coerceIn(-1, 100))
    val ttOpenMainDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_DURATION, 400).coerceIn(1, 2000))
    val ttOpenParBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1, -1).coerceIn(-1, 100))
    val ttOpenParBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1, -1).coerceIn(-1, 100))
    val ttOpenParBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2, -1).coerceIn(-1, 100))
    val ttOpenParBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2, -1).coerceIn(-1, 100))
    val ttOpenParDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_DURATION, 400).coerceIn(1, 2000))
    val ttCloseMainBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1, -1).coerceIn(-1, 100))
    val ttCloseMainBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1, -1).coerceIn(-1, 100))
    val ttCloseMainBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2, -1).coerceIn(-1, 100))
    val ttCloseMainBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2, -1).coerceIn(-1, 100))
    val ttCloseMainDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_DURATION, 400).coerceIn(1, 2000))
    val ttCloseParBezierX1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1, -1).coerceIn(-1, 100))
    val ttCloseParBezierY1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1, -1).coerceIn(-1, 100))
    val ttCloseParBezierX2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2, -1).coerceIn(-1, 100))
    val ttCloseParBezierY2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2, -1).coerceIn(-1, 100))
    val ttCloseParDuration: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_DURATION, 400).coerceIn(1, 2000))

    // ---- 旋转 + 锚点（4 段各自独立；默认 0°、中心锚点，数值走草稿热重载）----
    val ttOpenMainRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_ROTATE, 0).coerceIn(-180, 180))
    val ttOpenMainPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X, 0).coerceIn(-300, 300))
    val ttOpenMainPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y, 0).coerceIn(-300, 300))
    val ttOpenParRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_ROTATE, 0).coerceIn(-180, 180))
    val ttOpenParPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X, 0).coerceIn(-300, 300))
    val ttOpenParPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y, 0).coerceIn(-300, 300))
    val ttCloseMainRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE, 0).coerceIn(-180, 180))
    val ttCloseMainPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X, 0).coerceIn(-300, 300))
    val ttCloseMainPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y, 0).coerceIn(-300, 300))
    val ttCloseParRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_ROTATE, 0).coerceIn(-180, 180))
    val ttCloseParPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X, 0).coerceIn(-300, 300))
    val ttCloseParPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y, 0).coerceIn(-300, 300))

    // ---- 亮屏解锁进入应用界面动画状态（独立一套 su_；总开关走门控，数值走草稿热重载）----
    /** 亮屏解锁动画总门控。登记 SCOPE_TAGS(SYSTEM_SERVER)，改动进 pending，重启菜单确认后生效。 */
    val customScreenOnUnlockAnim: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM, false))
    // 两档模板：0=MIUI（0.4.77 更新）、1=旋转落下。
    val suPreset: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_PRESET, 1).coerceIn(0, 1))
    val suCustomized: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_SU_CUSTOMIZED, false))
    val suFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_FROM_X, 0).coerceIn(-200, 200))
    val suFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_FROM_Y, 0).coerceIn(-200, 200))
    val suScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_SCALE, 85).coerceIn(30, 200))
    val suRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_ROTATE, 0).coerceIn(-180, 180))
    val suPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_PIVOT_X, 0).coerceIn(-300, 300))
    val suPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_PIVOT_Y, 0).coerceIn(-300, 300))
    val suAlpha: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_ALPHA, 0).coerceIn(0, 100))
    val suFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_FADE, 100).coerceIn(1, 100))
    val suBx1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_BX1, 5).coerceIn(-1, 100))
    val suBy1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_BY1, 50).coerceIn(-1, 100))
    val suBx2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_BX2, 10).coerceIn(-1, 100))
    val suBy2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_BY2, 100).coerceIn(-1, 100))
    val suDur: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SU_DUR, 400).coerceIn(1, 2000))
    val customScreenOffUnlockAnim: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM, false))
    // 两档模板：0=MIUI（0.4.77 更新）、1=旋转落下。
    val soPreset: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_PRESET, 1).coerceIn(0, 1))
    val soCustomized: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_SO_CUSTOMIZED, false))
    val soFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_FROM_X, 0).coerceIn(-200, 200))
    val soFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_FROM_Y, 0).coerceIn(-200, 200))
    val soScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_SCALE, 85).coerceIn(30, 200))
    val soRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_ROTATE, 0).coerceIn(-180, 180))
    val soPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_PIVOT_X, 0).coerceIn(-300, 300))
    val soPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_PIVOT_Y, 0).coerceIn(-300, 300))
    val soAlpha: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_ALPHA, 0).coerceIn(0, 100))
    val soFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_FADE, 100).coerceIn(1, 100))
    val soBx1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_BX1, 5).coerceIn(-1, 100))
    val soBy1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_BY1, 50).coerceIn(-1, 100))
    val soBx2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_BX2, 10).coerceIn(-1, 100))
    val soBy2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_BY2, 100).coerceIn(-1, 100))
    val soDur: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_SO_DUR, 400).coerceIn(1, 2000))

    // ---- 自定义旋转动画状态（独立一套 ra_；总开关走门控，数值走草稿热重载）----
    /** 旋转动画总门控。登记 SCOPE_TAGS(SYSTEM_SERVER)，改动进 pending，重启菜单确认后生效。 */
    val customRotationAnim: MutableState<Boolean> =
        mutableStateOf(readB(NevisConfig.KEY_CUSTOM_ROTATION_ANIM, false))
    // 两档模板：0=大风车、1=缩放（0.4.77 新增）。
    val raPreset: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_PRESET, 0).coerceIn(0, 1))
    val raCustomized: MutableState<Boolean> = mutableStateOf(readB(NevisConfig.KEY_RA_CUSTOMIZED, false))
    val raS90EFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_FROM_X, 0).coerceIn(-200, 200))
    val raS90EFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_FROM_Y, 0).coerceIn(-200, 200))
    val raS90EScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_SCALE, 100).coerceIn(30, 200))
    val raS90ERotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_ROTATE, 90).coerceIn(-180, 180))
    val raS90EAlpha: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_ALPHA, 0).coerceIn(0, 100))
    val raS90EFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_FADE, 100).coerceIn(1, 100))
    val raS90EBx1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_BX1, 5).coerceIn(-1, 100))
    val raS90EBy1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_BY1, 50).coerceIn(-1, 100))
    val raS90EBx2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_BX2, 20).coerceIn(-1, 100))
    val raS90EBy2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_BY2, 100).coerceIn(-1, 100))
    val raS90EDur: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_DUR, 500).coerceIn(1, 2000))
    val raS90XFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_FROM_X, 0).coerceIn(-200, 200))
    val raS90XFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_FROM_Y, 0).coerceIn(-200, 200))
    val raS90XScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_SCALE, 100).coerceIn(30, 200))
    val raS90XRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_ROTATE, 90).coerceIn(-180, 180))
    val raS90XAlpha: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_ALPHA, 0).coerceIn(0, 100))
    val raS90XFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_FADE, 100).coerceIn(1, 100))
    val raS90XBx1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_BX1, 5).coerceIn(-1, 100))
    val raS90XBy1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_BY1, 50).coerceIn(-1, 100))
    val raS90XBx2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_BX2, 20).coerceIn(-1, 100))
    val raS90XBy2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_BY2, 100).coerceIn(-1, 100))
    val raS90XDur: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_DUR, 500).coerceIn(1, 2000))
    val raS180EFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_FROM_X, 0).coerceIn(-200, 200))
    val raS180EFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_FROM_Y, 0).coerceIn(-200, 200))
    val raS180EScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_SCALE, 100).coerceIn(30, 200))
    val raS180ERotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_ROTATE, 180).coerceIn(-180, 180))
    val raS180EAlpha: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_ALPHA, 0).coerceIn(0, 100))
    val raS180EFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_FADE, 100).coerceIn(1, 100))
    val raS180EBx1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_BX1, 5).coerceIn(-1, 100))
    val raS180EBy1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_BY1, 50).coerceIn(-1, 100))
    val raS180EBx2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_BX2, 20).coerceIn(-1, 100))
    val raS180EBy2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_BY2, 100).coerceIn(-1, 100))
    val raS180EDur: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_DUR, 600).coerceIn(1, 2000))
    val raS180XFromX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_FROM_X, 0).coerceIn(-200, 200))
    val raS180XFromY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_FROM_Y, 0).coerceIn(-200, 200))
    val raS180XScale: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_SCALE, 100).coerceIn(30, 200))
    val raS180XRotate: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_ROTATE, 180).coerceIn(-180, 180))
    val raS180XAlpha: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_ALPHA, 0).coerceIn(0, 100))
    val raS180XFade: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_FADE, 100).coerceIn(1, 100))
    val raS180XBx1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_BX1, 5).coerceIn(-1, 100))
    val raS180XBy1: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_BY1, 50).coerceIn(-1, 100))
    val raS180XBx2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_BX2, 20).coerceIn(-1, 100))
    val raS180XBy2: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_BY2, 100).coerceIn(-1, 100))
    val raS180XDur: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_DUR, 600).coerceIn(1, 2000))
    // 旋转锚点：相对卡片中心的位移倍率，90/180 × 进入/退出各一组
    val raS90EPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_PIVOT_X, 110).coerceIn(-300, 300))
    val raS90EPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90E_PIVOT_Y, 100).coerceIn(-300, 300))
    val raS90XPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_PIVOT_X, 110).coerceIn(-300, 300))
    val raS90XPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S90X_PIVOT_Y, 100).coerceIn(-300, 300))
    val raS180EPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_PIVOT_X, 110).coerceIn(-300, 300))
    val raS180EPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180E_PIVOT_Y, 100).coerceIn(-300, 300))
    val raS180XPivotX: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_PIVOT_X, 110).coerceIn(-300, 300))
    val raS180XPivotY: MutableState<Int> = mutableStateOf(readI(NevisConfig.KEY_RA_S180X_PIVOT_Y, 100).coerceIn(-300, 300))

    // ---- 写：统一走 XposedRepo（同时写本地 + 推远程）----

    fun setMasterSwitch(v: Boolean) = update(NevisConfig.KEY_MASTER_SWITCH, v) { masterSwitch.value = v }
    fun setDynamicColor(v: Boolean) = update(NevisConfig.KEY_DYNAMIC_COLOR, v) { dynamicColor.value = v }
    fun setSeedSource(v: Int) = update(NevisConfig.KEY_SEED_SOURCE, v) { seedSource.value = v }
    fun setPaletteStyle(v: Int) = update(NevisConfig.KEY_PALETTE_STYLE, v) { paletteStyle.value = v }
    fun setColorSpec(v: Int) = update(NevisConfig.KEY_COLOR_SPEC, v) { colorSpec.value = v }
    fun setCustomSeed(v: Int) = update(NevisConfig.KEY_CUSTOM_SEED, v) { customSeed.value = v }
    /** 主题色预设（纯 UI，即时生效，不触发作用域热重载）；写镜像使所有页面同步。 */
    fun setThemeColorPreset(v: Int) {
        val safe = v.coerceIn(0, NevisConfig.THEME_COLOR_PRESET_MAX)
        update(NevisConfig.KEY_THEME_COLOR_PRESET, safe) { ThemeColorRuntime.preset.value = safe }
    }
    fun setForceAmoled(v: Boolean) = update(NevisConfig.KEY_FORCE_AMOLED, v) { forceAmoled.value = v }
    fun setThemeMode(v: Int) = update(NevisConfig.KEY_THEME_MODE, v) { themeMode.value = v }
    /** 切换双主题 UI 风格（0=M3E，1=COUI）。切换需重建所有 Activity 才能套用新主题。 */
    fun setUiTheme(v: Int) = update(NevisConfig.KEY_UI_THEME, v.coerceIn(0, 1)) { uiTheme.value = v.coerceIn(0, 1) }
    /** COUI 按压动效（纯 UI，即时生效）；写镜像使所有页面同步，不触发作用域热重载。 */
    fun setCouiMdRipple(v: Boolean) =
        update(NevisConfig.KEY_COUI_MD_RIPPLE, v) { CouiRippleRuntime.useMdRipple.value = v }
    fun setShowLauncherIcon(v: Boolean) = update(NevisConfig.KEY_SHOW_LAUNCHER_ICON, v) { showLauncherIcon.value = v }
    /** 顶栏/底栏布局模式开关（纯界面设置，立即生效，不属任何作用域）。 */
    fun setCompactLayout(v: Boolean) = update(NevisConfig.KEY_COMPACT_LAYOUT, v) { compactLayout.value = v }
    /** 「返回顶部」FAB 显隐开关（纯界面设置，立即生效，不属任何作用域）。 */
    fun setShowBackToTopFab(v: Boolean) = update(NevisConfig.KEY_SHOW_BACK_TO_TOP_FAB, v) { showBackToTopFab.value = v }

    /** 显示大小：夹回合法区间后再落盘，避免旧数据/异常值把界面放大到不可用。 */
    fun setDisplayScale(v: Float) {
        val safe = NevisConfig.coerceDisplayScale(v)
        update(NevisConfig.KEY_DISPLAY_SCALE, safe) { displayScale.value = safe }
    }

    /** 修复 QS 面板上滑退出时反复复位重播动画。作用于 SystemUI 作用域。 */
    fun setFixQsSwipeExit(v: Boolean) = update(NevisConfig.KEY_FIX_QS_SWIPE_EXIT, v) { fixQsSwipeExit.value = v }

    /** 禁止 QS 磁贴播放回弹动画。作用于 SystemUI 作用域。 */
    fun setDisableQsBounce(v: Boolean) = update(NevisConfig.KEY_DISABLE_QS_BOUNCE, v) { disableQsBounce.value = v }

    /** 强制启用安卓14样式返回指示器（胶囊），无视安卓版本号。作用于 SystemUI 作用域。 */
    fun setForceA14BackIndicator(v: Boolean) = update(NevisConfig.KEY_FORCE_A14_BACK_INDICATOR, v) { forceA14BackIndicator.value = v }

    /** 强制启用安卓14样式电源菜单，无视安卓版本号。作用于 SystemUI 作用域。 */
    fun setForceA14PowerMenu(v: Boolean) = update(NevisConfig.KEY_FORCE_A14_POWER_MENU, v) { forceA14PowerMenu.value = v }
    /** 详细日志开关。不属任何作用域，写完立即推远程偏好。 */
    fun setVerboseLog(v: Boolean) = update(NevisConfig.KEY_VERBOSE_LOG, v) { verboseLog.value = v }

    /** 莫奈取色优化（QS 配色覆盖）。作用于 SystemUI 作用域。 */
    fun setMonetQsOptimize(v: Boolean) = update(NevisConfig.KEY_MONET_QS_OPTIMIZE, v) { monetQsOptimize.value = v }
    fun setQsScrimOpacity(v: Int) = update(NevisConfig.KEY_QS_SCRIM_OPACITY, v.coerceIn(0, 100)) { qsScrimOpacity.value = v.coerceIn(0, 100) }
    fun setQsScrimConcentration(v: Int) =
        update(NevisConfig.KEY_QS_SCRIM_CONCENTRATION, v.coerceIn(0, 100)) { qsScrimConcentration.value = v.coerceIn(0, 100) }
    fun setNevisQsScrimOpacity(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_SCRIM_OPACITY, v.coerceIn(0, 100)) { nevisQsScrimOpacity.value = v.coerceIn(0, 100) }
    fun setNevisQsScrimConcentration(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_SCRIM_CONCENTRATION, v.coerceIn(0, 100)) { nevisQsScrimConcentration.value = v.coerceIn(0, 100) }
    /** M3E 亮度条（B2 样式）开关。作用于 SystemUI 作用域。 */
    fun setMonetM3eBrightness(v: Boolean) =
        update(NevisConfig.KEY_MONET_M3E_BRIGHTNESS, v) { monetM3eBrightness.value = v }
    /** 安卓17样式 QS 磁贴展开卡片（独立浮层 + 连贯物理位移动画）。作用于 SystemUI 作用域。 */
    fun setQsTileDetailCard(v: Boolean) =
        update(NevisConfig.KEY_QS_TILE_DETAIL_CARD, v) { qsTileDetailCard.value = v }
    /** 锁屏双击时钟息屏。作用于 SystemUI 作用域。 */
    fun setLockDoubleTapClockSleep(v: Boolean) =
        update(NevisConfig.KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP, v) { lockDoubleTapClockSleep.value = v }
    /** Pixel 风格锁屏时钟。作用于 SystemUI 作用域。 */
    fun setPixelClock(v: Boolean) =
        update(NevisConfig.KEY_PIXEL_CLOCK, v) { pixelClock.value = v }
    /** Pixel 风格锁屏时钟视觉风格（0=简洁，1=数字重叠）。作用于 SystemUI 作用域。 */
    fun setPixelClockStyle(v: Int) =
        update(NevisConfig.KEY_PIXEL_CLOCK_STYLE, v.coerceIn(0, 1)) { pixelClockStyle.value = v.coerceIn(0, 1) }
    /** 时钟淡出动画总开关。作用于 SystemUI 作用域。 */
    fun setPixelClockFadeOut(v: Boolean) =
        update(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT, v) { pixelClockFadeOut.value = v }
    /** 时钟淡出动画倍率（0~100，100=1.00x）。作用于 SystemUI 作用域。 */
    fun setPixelClockFadeOutScale(v: Int) =
        update(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT_SCALE, v.coerceIn(0, 100)) { pixelClockFadeOutScale.value = v.coerceIn(0, 100) }
    /** 解锁界面背景不透明度总开关。作用于 SystemUI 作用域。 */
    fun setUnlockBgOpacityEnabled(v: Boolean) =
        update(NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, v) { unlockBgOpacityEnabled.value = v }
    /** 解锁界面背景不透明度（0~100）。作用于 SystemUI 作用域。 */
    fun setUnlockBgOpacity(v: Int) =
        update(NevisConfig.KEY_UNLOCK_BG_OPACITY, v.coerceIn(0, 100)) { unlockBgOpacity.value = v.coerceIn(0, 100) }
    /** 解锁界面背景模糊壁纸。作用于 SystemUI 作用域。 */
    fun setUnlockBgBlur(v: Boolean) =
        update(NevisConfig.KEY_UNLOCK_BG_BLUR, v) { unlockBgBlur.value = v }
    /** 解锁界面背景遮罩莫奈取色。作用于 SystemUI 作用域。 */
    fun setUnlockBgMonet(v: Boolean) =
        update(NevisConfig.KEY_UNLOCK_BG_MONET, v) { unlockBgMonet.value = v }
    /** 解锁界面背景模糊半径目标值（0~150 px）。作用于 SystemUI 作用域。 */
    fun setUnlockBgBlurRadius(v: Int) =
        update(NevisConfig.KEY_UNLOCK_BG_BLUR_RADIUS, v.coerceIn(0, 150)) { unlockBgBlurRadius.value = v.coerceIn(0, 150) }
    /** 解锁界面背景遮罩染色浓度（0~100）。作用于 SystemUI 作用域。 */
    fun setUnlockBgMonetConcentration(v: Int) =
        update(NevisConfig.KEY_UNLOCK_BG_MONET_CONCENTRATION, v.coerceIn(0, 100)) { unlockBgMonetConcentration.value = v.coerceIn(0, 100) }
    /** 锁屏壁纸遮罩不透明度（-1=跟随系统，0~100 绝对值）。作用于 SystemUI 作用域。 */
    fun setLockscreenScrimOpacity(v: Int) =
        update(NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY, v.coerceIn(-1, 100)) { lockscreenScrimOpacity.value = v.coerceIn(-1, 100) }
    /** OnyxUI Home「应用启动模糊」强度（-1=跟随系统，0~150 直接为 px）。作用于桌面作用域。 */
    fun setLauncherAppBlur(v: Int) =
        update(NevisConfig.KEY_LAUNCHER_APP_BLUR, v.coerceIn(-1, 150)) { launcherAppBlur.value = v.coerceIn(-1, 150) }
    /** 返回桌面 / 最近任务 / 应用抽屉 共用壁纸模糊半径（-1=跟随系统，0~150 直接为 px）。作用于桌面作用域。 */
    fun setLauncherBlurRadius(v: Int) =
        update(NevisConfig.KEY_LAUNCHER_BLUR_RADIUS, v.coerceIn(-1, 150)) { launcherBlurRadius.value = v.coerceIn(-1, 150) }
    /** 划卡结束进程应用白名单（\n 分隔包名）。作用于桌面作用域，改动走 pending 门控（确认后生效）。 */
    fun setLauncherSwipeKillPackages(v: String) =
        update(NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES, v) { launcherSwipeKillPackages.value = v }
    // ---- Launcher3 过渡动画三组设值（登记 SCOPE_TAGS，走 pending → 重启桌面生效）----
    // 启动组：三条各自的贝塞尔初曲度/末曲度 + 速度（key 沿用历史名，语义为曲线，-1..100）
    fun setStartXStiffness(v: Int) =
        update(NevisConfig.KEY_START_X_STIFFNESS, v.coerceIn(-1, 100)) {
            startXStiffness.value = v.coerceIn(-1, 100)
        }
    fun setStartXDamping(v: Int) =
        update(NevisConfig.KEY_START_X_DAMPING, v.coerceIn(-1, 100)) {
            startXDamping.value = v.coerceIn(-1, 100)
        }
    fun setStartYStiffness(v: Int) =
        update(NevisConfig.KEY_START_Y_STIFFNESS, v.coerceIn(-1, 100)) {
            startYStiffness.value = v.coerceIn(-1, 100)
        }
    fun setStartYDamping(v: Int) =
        update(NevisConfig.KEY_START_Y_DAMPING, v.coerceIn(-1, 100)) {
            startYDamping.value = v.coerceIn(-1, 100)
        }
    fun setStartScaleStiffness(v: Int) =
        update(NevisConfig.KEY_START_SCALE_STIFFNESS, v.coerceIn(-1, 100)) {
            startScaleStiffness.value = v.coerceIn(-1, 100)
        }
    fun setStartScaleDamping(v: Int) =
        update(NevisConfig.KEY_START_SCALE_DAMPING, v.coerceIn(-1, 100)) {
            startScaleDamping.value = v.coerceIn(-1, 100)
        }
    // 270：控制点横向位置 + 每条曲线时长
    fun setStartXCurveX1(v: Int) =
        update(NevisConfig.KEY_START_X_CURVE_X1, v.coerceIn(-1, 100)) { startXCurveX1.value = v.coerceIn(-1, 100) }
    fun setStartXCurveX2(v: Int) =
        update(NevisConfig.KEY_START_X_CURVE_X2, v.coerceIn(-1, 100)) { startXCurveX2.value = v.coerceIn(-1, 100) }
    fun setStartXDuration(v: Int) =
        update(NevisConfig.KEY_START_X_DURATION, if (v < 0) -1 else v.coerceIn(1, 2000)) {
            startXDuration.value = if (v < 0) -1 else v.coerceIn(1, 2000) }
    fun setStartYCurveX1(v: Int) =
        update(NevisConfig.KEY_START_Y_CURVE_X1, v.coerceIn(-1, 100)) { startYCurveX1.value = v.coerceIn(-1, 100) }
    fun setStartYCurveX2(v: Int) =
        update(NevisConfig.KEY_START_Y_CURVE_X2, v.coerceIn(-1, 100)) { startYCurveX2.value = v.coerceIn(-1, 100) }
    fun setStartYDuration(v: Int) =
        update(NevisConfig.KEY_START_Y_DURATION, if (v < 0) -1 else v.coerceIn(1, 2000)) {
            startYDuration.value = if (v < 0) -1 else v.coerceIn(1, 2000) }
    fun setStartScaleCurveX1(v: Int) =
        update(NevisConfig.KEY_START_SCALE_CURVE_X1, v.coerceIn(-1, 100)) { startScaleCurveX1.value = v.coerceIn(-1, 100) }
    fun setStartScaleCurveX2(v: Int) =
        update(NevisConfig.KEY_START_SCALE_CURVE_X2, v.coerceIn(-1, 100)) { startScaleCurveX2.value = v.coerceIn(-1, 100) }
    fun setStartScaleDuration(v: Int) =
        update(NevisConfig.KEY_START_SCALE_DURATION, if (v < 0) -1 else v.coerceIn(1, 2000)) {
            startScaleDuration.value = if (v < 0) -1 else v.coerceIn(1, 2000) }
    fun setLauncherIconAnimOpenDuration(v: Int) =
        update(NevisConfig.KEY_LAUNCHER_ICON_ANIM_OPEN_DURATION, v.coerceIn(-1, 300)) {
            launcherIconAnimOpenDuration.value = v.coerceIn(-1, 300)
        }
    // 一般组
    fun setLauncherIconAnimIconFade(v: Int) =
        update(NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE, v.coerceIn(-1, 500)) {
            launcherIconAnimIconFade.value = v.coerceIn(-1, 500)
        }
    fun setLauncherIconAnimRevealDuration(v: Int) =
        update(NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION, v.coerceIn(-1, 300)) {
            launcherIconAnimRevealDuration.value = v.coerceIn(-1, 300)
        }
    // 退出组：三条独立弹簧的刚度/阻尼 + 速度
    fun setExitXStiffness(v: Int) =
        update(NevisConfig.KEY_EXIT_X_STIFFNESS, v.coerceIn(-1, 2000)) {
            exitXStiffness.value = v.coerceIn(-1, 2000)
        }
    fun setExitXDamping(v: Int) =
        update(NevisConfig.KEY_EXIT_X_DAMPING, v.coerceIn(-1, 250)) {
            exitXDamping.value = v.coerceIn(-1, 250)
        }
    fun setExitYStiffness(v: Int) =
        update(NevisConfig.KEY_EXIT_Y_STIFFNESS, v.coerceIn(-1, 2000)) {
            exitYStiffness.value = v.coerceIn(-1, 2000)
        }
    fun setExitYDamping(v: Int) =
        update(NevisConfig.KEY_EXIT_Y_DAMPING, v.coerceIn(-1, 250)) {
            exitYDamping.value = v.coerceIn(-1, 250)
        }
    fun setExitScaleStiffness(v: Int) =
        update(NevisConfig.KEY_EXIT_SCALE_STIFFNESS, v.coerceIn(-1, 2000)) {
            exitScaleStiffness.value = v.coerceIn(-1, 2000)
        }
    fun setExitScaleDamping(v: Int) =
        update(NevisConfig.KEY_EXIT_SCALE_DAMPING, v.coerceIn(-1, 250)) {
            exitScaleDamping.value = v.coerceIn(-1, 250)
        }
    fun setExitSpeed(v: Int) =
        update(NevisConfig.KEY_EXIT_SPEED, v.coerceIn(-1, 200)) {
            exitSpeed.value = v.coerceIn(-1, 200)
        }
    /** 触摸不打断退出动画。登记 SCOPE_TAGS(LAUNCHER)，改动进 pending，重启桌面后生效。 */
    fun setExitAnimTouchKeep(v: Boolean) =
        update(NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP, v) { exitAnimTouchKeep.value = v }
    /** 图标并行动画。登记 SCOPE_TAGS(LAUNCHER)，改动进 pending，重启桌面后生效。 */
    fun setExitIconParallelAnim(v: Boolean) =
        update(NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM, v) { exitIconParallelAnim.value = v }
    // ---- 图标增强 + 退出动画数值（桌面进程，走 pending，重启桌面生效）----
    fun setIconFillLegacy(v: Boolean) =
        update(NevisConfig.KEY_ICON_FILL_LEGACY, v) { iconFillLegacy.value = v }
    fun setIconBgFromIcon(v: Boolean) =
        update(NevisConfig.KEY_ICON_BG_FROM_ICON, v) { iconBgFromIcon.value = v }
    fun setIconExitFollowBg(v: Boolean) =
        update(NevisConfig.KEY_ICON_EXIT_FOLLOW_BG, v) { iconExitFollowBg.value = v }
    /** 铺满缩放倍率：夹回 50~200 后落盘。 */
    fun setIconFillLegacyScale(v: Int) =
        update(NevisConfig.KEY_ICON_FILL_LEGACY_SCALE, v.coerceIn(50, 100)) {
            iconFillLegacyScale.value = v.coerceIn(50, 100)
        }
    fun setIconBgFromIconLegacyOnly(v: Boolean) =
        update(NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY, v) { iconBgFromIconLegacyOnly.value = v }
    /** 背景取色模式：夹回 0~1 后落盘。 */
    fun setIconBgColorMode(v: Int) =
        update(NevisConfig.KEY_ICON_BG_COLOR_MODE, v.coerceIn(0, 1)) {
            iconBgColorMode.value = v.coerceIn(0, 1)
        }
    /** 退出·滑行摩擦系数：夹回 -1~500 后落盘。 */
    fun setExitFlingFriction(v: Int) =
        update(NevisConfig.KEY_EXIT_FLING_FRICTION, v.coerceIn(-1, 500)) {
            exitFlingFriction.value = v.coerceIn(-1, 500)
        }
    /** 退出·上抛力度：夹回 -1~500 后落盘。 */
    fun setExitThrowForce(v: Int) =
        update(NevisConfig.KEY_EXIT_THROW_FORCE, v.coerceIn(-1, 500)) {
            exitThrowForce.value = v.coerceIn(-1, 500)
        }

    /**
     * 「恢复动画默认设置」：把本页所有动画参数一次性重置为初始值。
     *
     * 全部经 [update] 写 pending —— 已在初始值的键会因「与 committed 相同」被自动从
     * pending 移除，只有真正改过的键才进「具体改动」清单，重启桌面后统一生效。
     * 初始值：曲线初曲度 / 末曲度 / 刚度 / 阻尼 / 速度类 = -1（跟随系统）。
     */
    fun resetLauncherAnim() {
        // 启动组：三条各自的贝塞尔初曲度/末曲度 + 速度
        setStartXStiffness(-1)
        setStartXDamping(-1)
        setStartYStiffness(-1)
        setStartYDamping(-1)
        setStartScaleStiffness(-1)
        setStartScaleDamping(-1)
        // 270：控制点横向位置 + 每条曲线时长
        setStartXCurveX1(-1)
        setStartXCurveX2(-1)
        setStartXDuration(-1)
        setStartYCurveX1(-1)
        setStartYCurveX2(-1)
        setStartYDuration(-1)
        setStartScaleCurveX1(-1)
        setStartScaleCurveX2(-1)
        setStartScaleDuration(-1)
        setLauncherIconAnimOpenDuration(-1)
        // 一般组
        setLauncherIconAnimIconFade(-1)
        setLauncherIconAnimRevealDuration(-1)
        // 退出组：三条独立弹簧 + 速度
        setExitXStiffness(-1)
        setExitXDamping(-1)
        setExitYStiffness(-1)
        setExitYDamping(-1)
        setExitScaleStiffness(-1)
        setExitScaleDamping(-1)
        setExitSpeed(-1)
        // 退出动画两个数值
        setExitFlingFriction(-1)
        setExitThrowForce(-1)
    }

    /** 亮度条线性调节。作用于 SystemUI 作用域；不进门控，拨动即时生效。 */
    fun setBrightnessLinear(v: Boolean) =
        update(NevisConfig.KEY_BRIGHTNESS_LINEAR, v) { brightnessLinear.value = v }

    // ---- 0.2.47 新增功能：写入统一走 update（本地 + 远程偏好 + pending 门控）----
    fun setFixFullscreenCollapseBars(v: Boolean) =
        update(NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS, v) { fixFullscreenCollapseBars.value = v }
    fun setHideEmergencyCallButton(v: Boolean) =
        update(NevisConfig.KEY_HIDE_EMERGENCY_CALL_BUTTON, v) { hideEmergencyCallButton.value = v }
    fun setAppDetailInfo(v: Boolean) =
        update(NevisConfig.KEY_APP_DETAIL_INFO, v) { appDetailInfo.value = v }
    fun setShowNevisSettingsEntry(v: Boolean) =
        update(NevisConfig.KEY_SHOW_NEVIS_SETTINGS_ENTRY, v) { showNevisSettingsEntry.value = v }
    fun setDeskclockCompactUi(v: Boolean) =
        update(NevisConfig.KEY_DESKCLOCK_COMPACT_UI, v) { deskclockCompactUi.value = v }
    fun setQsAppWindowSink(v: Boolean) =
        update(NevisConfig.KEY_QS_APP_WINDOW_SINK, v) { qsAppWindowSink.value = v }
    /** 下沉倍率：夹回 50~200 后落盘，与原包 clamp / 滑块 range 一致。 */
    fun setQsAppWindowSinkFactor(v: Int) =
        update(NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR, v.coerceIn(50, 200)) {
            qsAppWindowSinkFactor.value = v.coerceIn(50, 200)
        }
    /** 禁用 FLAG_SECURE。登记进 SCOPE_TAGS：拨动后走 pending 门控，重启 system_server / SystemUI 作用域后生效。 */
    fun setDisableFlagSecure(v: Boolean) =
        update(NevisConfig.KEY_DISABLE_FLAG_SECURE, v) { disableFlagSecure.value = v }

    // ---- OnyxUI 修复：全部登记进 SCOPE_TAGS，走 pending → 重启作用域生效 ----
    fun setW527StatusBarTapGuard(v: Boolean) =
        update(NevisConfig.KEY_W527_STATUS_BAR_TAP_GUARD, v) { w527StatusBarTapGuard.value = v }
    fun setW527QsBounce(v: Boolean) =
        update(NevisConfig.KEY_W527_QS_BOUNCE, v) { w527QsBounce.value = v }
    fun setW527QsEditor(v: Boolean) =
        update(NevisConfig.KEY_W527_QS_EDITOR, v) { w527QsEditor.value = v }
    fun setW527ColorFade(v: Boolean) =
        update(NevisConfig.KEY_W527_COLOR_FADE, v) { w527ColorFade.value = v }
    fun setW527RadioStats(v: Boolean) =
        update(NevisConfig.KEY_W527_RADIO_STATS, v) { w527RadioStats.value = v }

    // ---- 状态栏功能组：写入统一走 update（本地 + 远程偏好 + pending 门控）----
    /** 在浅色背景下将状态栏上的图标与文字颜色改为纯黑色。登记进 SCOPE_TAGS（SystemUI）。默认关。 */
    fun setStatusbarBlackOnLight(v: Boolean) =
        update(NevisConfig.KEY_STATUSBAR_BLACK_ON_LIGHT, v) { statusbarBlackOnLight.value = v }
    /** 242 状态栏控件居中。登记进 SCOPE_TAGS（SystemUI），拨动后需重启 SystemUI 生效。默认关。 */
    fun setStatusbarCenterItems(v: Boolean) =
        update(NevisConfig.KEY_STATUSBAR_CENTER_ITEMS, v) { statusbarCenterItems.value = v }
    /** 充电信息总开关：登记 SCOPE_TAGS(SystemUI)，拨动后需重启 SystemUI 生效。 */
    fun setStatusbarChargingInfo(v: Boolean) =
        update(NevisConfig.KEY_STATUSBAR_CHARGING_INFO, v) { statusbarChargingInfo.value = v }
    /** 显示时长：数值项不登记 SCOPE_TAGS，直写 committed + 广播，hook 实时读取。 */
    fun setStatusbarChargingInfoDuration(v: Int) =
        update(NevisConfig.KEY_STATUSBAR_CHARGING_INFO_DURATION, v.coerceIn(0, 15)) {
            statusbarChargingInfoDuration.value = v.coerceIn(0, 15)
        }

    /** NevisQS 面板总门控：登记 SCOPE_TAGS(SystemUI)，拨动进 pending。 */
    fun setNevisQsPanel(v: Boolean) =
        update(NevisConfig.KEY_NEVIS_QS_PANEL, v) { nevisQsPanel.value = v }

    /** 自绘 4 列网格顺序：独立配置，不登记 SCOPE_TAGS，直写 committed + 广播。 */
    fun setNevisQsTileLayout(v: String) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT, v) { nevisQsTileLayout.value = v }

    /** 自绘磁贴外观：独立配置，直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsTileStyle(v: String) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_STYLE, v) { nevisQsTileStyle.value = v }

    /** M3E 样式 QS 磁贴图标：直写 committed + 广播，实时切换自绘磁贴图标。 */
    fun setM3eQsTileIcon(v: Boolean) =
        update(NevisConfig.KEY_M3E_QS_TILE_ICON, v) { m3eQsTileIcon.value = v }

    /** QS 磁贴按压效果：直写 committed + 广播，实时切换。 */
    fun setNevisQsTilePressEffect(v: String) {
        val effect = if (v == NevisConfig.QS_TILE_PRESS_NONE) {
            NevisConfig.QS_TILE_PRESS_NONE
        } else NevisConfig.QS_TILE_PRESS_AMALOR
        update(NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT, effect) {
            nevisQsTilePressEffect.value = effect
        }
    }

    /** QS 磁贴未启用态圆角百分比（0~100）：直写 committed + 广播，实时生效。 */
    fun setNevisQsTileCornerInactive(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE, v.coerceIn(0, 100)) {
            nevisQsTileCornerInactive.value = v.coerceIn(0, 100)
        }

    /** QS 磁贴启用态圆角百分比（0~100）：直写 committed + 广播，实时生效。 */
    fun setNevisQsTileCornerActive(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE, v.coerceIn(0, 100)) {
            nevisQsTileCornerActive.value = v.coerceIn(0, 100)
        }

    /** QS 磁贴未启用态背景色透明度（0~100）：直写 committed + 广播，实时生效。 */
    fun setNevisQsTileBgInactiveOpacity(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY, v.coerceIn(0, 100)) {
            nevisQsTileBgInactiveOpacity.value = v.coerceIn(0, 100)
        }

    /** QS 磁贴已启用态背景色透明度（0~100）：直写 committed + 广播，实时生效。 */
    fun setNevisQsTileBgActiveOpacity(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY, v.coerceIn(0, 100)) {
            nevisQsTileBgActiveOpacity.value = v.coerceIn(0, 100)
        }

    /** 磁贴背景：直写 committed + 广播，实时切换默认 / 液态玻璃。 */
    fun setNevisQsTileBgStyle(v: String) =
        update(NevisConfig.KEY_NEVIS_QS_TILE_BG_STYLE, v) { nevisQsTileBgStyle.value = v }

    /** 液态玻璃单项参数：直写 committed + 广播，实时生效。 */
    fun setNevisQsGlass(key: String, value: Any) {
        val cur = nevisQsGlassLook.value
        // update<reified T> 要求具体 T，不能传 Any；按参数类型分别调用
        when (key) {
            NevisConfig.KEY_QS_GLASS_BLUR -> {
                val v = value as Boolean
                update(key, v) { nevisQsGlassLook.value = cur.copy(blur = v) }
            }
            NevisConfig.KEY_QS_GLASS_BLUR_RADIUS -> {
                val v = (value as Int).coerceIn(2, 40)
                update(key, v) { nevisQsGlassLook.value = cur.copy(blurPx = v) }
            }
            NevisConfig.KEY_QS_GLASS_REFRACT -> {
                val v = (value as Int).coerceIn(-100, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(refract = v) }
            }
            NevisConfig.KEY_QS_GLASS_RIM -> {
                val v = (value as Int).coerceIn(10, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(rim = v) }
            }
            NevisConfig.KEY_QS_GLASS_MAG -> {
                val v = (value as Int).coerceIn(0, 40)
                update(key, v) { nevisQsGlassLook.value = cur.copy(mag = v) }
            }
            NevisConfig.KEY_QS_GLASS_CHROMA -> {
                val v = (value as Int).coerceIn(0, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(chroma = v) }
            }
            NevisConfig.KEY_QS_GLASS_TINT -> {
                val v = (value as Int).coerceIn(0, 30)
                update(key, v) { nevisQsGlassLook.value = cur.copy(tint = v) }
            }
            NevisConfig.KEY_QS_GLASS_RIM_LIGHT -> {
                val v = (value as Int).coerceIn(0, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(rimLight = v) }
            }
            NevisConfig.KEY_QS_GLASS_SPEC -> {
                val v = (value as Int).coerceIn(0, 60)
                update(key, v) { nevisQsGlassLook.value = cur.copy(spec = v) }
            }
            NevisConfig.KEY_QS_GLASS_SHADOW -> {
                val v = (value as Int).coerceIn(0, 60)
                update(key, v) { nevisQsGlassLook.value = cur.copy(shadow = v) }
            }
            NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE -> {
                val v = (value as Int).coerceIn(20, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(sampleScale = v) }
            }
            NevisConfig.KEY_QS_GLASS_SAMPLE_FPS -> {
                val v = (value as Int).coerceIn(0, 30)
                update(key, v) { nevisQsGlassLook.value = cur.copy(sampleFps = v) }
            }
            NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY -> {
                val v = (value as Int).coerceIn(0, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(scrimOpacity = v) }
            }
            NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION -> {
                val v = (value as Int).coerceIn(0, 100)
                update(key, v) { nevisQsGlassLook.value = cur.copy(scrimConcentration = v) }
            }
            NevisConfig.KEY_QS_GLASS_SCRIM_TONE -> {
                val v = (value as Int).coerceIn(0, 2)
                update(key, v) { nevisQsGlassLook.value = cur.copy(scrimTone = v) }
            }
        }
    }

    /** 液态玻璃恢复 clox PANEL 默认参数。 */
    fun resetNevisQsGlass() {
        val d = QSLiquidGlassLook.DEFAULT
        fun writeInt(key: String, v: Int) = update(key, v) { }
        update(NevisConfig.KEY_QS_GLASS_BLUR, d.blur) { }
        writeInt(NevisConfig.KEY_QS_GLASS_BLUR_RADIUS, d.blurPx)
        writeInt(NevisConfig.KEY_QS_GLASS_REFRACT, d.refract)
        writeInt(NevisConfig.KEY_QS_GLASS_RIM, d.rim)
        writeInt(NevisConfig.KEY_QS_GLASS_MAG, d.mag)
        writeInt(NevisConfig.KEY_QS_GLASS_CHROMA, d.chroma)
        writeInt(NevisConfig.KEY_QS_GLASS_TINT, d.tint)
        writeInt(NevisConfig.KEY_QS_GLASS_RIM_LIGHT, d.rimLight)
        writeInt(NevisConfig.KEY_QS_GLASS_SPEC, d.spec)
        writeInt(NevisConfig.KEY_QS_GLASS_SHADOW, d.shadow)
        writeInt(NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE, d.sampleScale)
        writeInt(NevisConfig.KEY_QS_GLASS_SAMPLE_FPS, d.sampleFps)
        writeInt(NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY, d.scrimOpacity)
        writeInt(NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION, d.scrimConcentration)
        writeInt(NevisConfig.KEY_QS_GLASS_SCRIM_TONE, d.scrimTone)
        nevisQsGlassLook.value = d
    }

    /** 状态栏对齐方式：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsStatusBarAlign(v: String) =
        update(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN, v) { nevisQsStatusBarAlign.value = v }

    /** 状态栏居左/居右间隔（1~25% 屏宽）：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsStatusBarOffset(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET, v.coerceIn(0, 25)) {
            nevisQsStatusBarOffset.value = v.coerceIn(0, 25)
        }

    /** 自绘状态栏大小倍率（0.5~3.0，含图标、时钟、日期与提示文字）：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsStatusBarScale(v: Float) =
        update(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE, v.coerceIn(0.5f, 3f)) {
            nevisQsStatusBarScale.value = v.coerceIn(0.5f, 3f)
        }

    /** 自绘状态栏行高（16~64dp）：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsStatusBarHeight(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT, v.coerceIn(16, 64)) {
            nevisQsStatusBarHeight.value = v.coerceIn(16, 64)
        }

    /** 控制中心日期对齐方式：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsDateAlign(v: String) =
        update(NevisConfig.KEY_NEVIS_QS_DATE_ALIGN, v) { nevisQsDateAlign.value = v }

    /** 日期居左/居右间隔（1~25% 屏宽）：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsDateOffset(v: Int) =
        update(NevisConfig.KEY_NEVIS_QS_DATE_OFFSET, v.coerceIn(0, 25)) {
            nevisQsDateOffset.value = v.coerceIn(0, 25)
        }

    /** 状态栏电池百分比显示位置：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsStatusBarBatteryPercent(v: String) {
        val mode = when (v) {
            NevisConfig.QS_BATTERY_PERCENT_HIDDEN,
            NevisConfig.QS_BATTERY_PERCENT_OUTSIDE -> v
            else -> NevisConfig.QS_BATTERY_PERCENT_INSIDE
        }
        update(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT, mode) {
            nevisQsStatusBarBatteryPercent.value = mode
        }
    }

    /** 状态栏电池图标样式：直写 committed + 广播，热更新 SystemUI 宿主。 */
    fun setNevisQsStatusBarBatteryStyle(v: String) {
        val style = if (v == NevisConfig.QS_BATTERY_STYLE_OUTLINE) {
            NevisConfig.QS_BATTERY_STYLE_OUTLINE
        } else NevisConfig.QS_BATTERY_STYLE_SOLID
        update(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE, style) {
            nevisQsStatusBarBatteryStyle.value = style
        }
    }

    /** 下拉 / 收起动画类型：直写 committed + 广播，由 SystemUI Hook 实时按 type 分发。 */
    fun setShadeCollapseAnimType(v: String) {
        val type = NevisConfig.ShadeAnimTypes.normalize(v)
        update(NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE, type) {
            shadeCollapseAnimType.value = type
        }
    }

    // ---- 260 自定义跨 Activity 动画总开关（改名自旧 MIUI 键）----
    /** 登记 SCOPE_TAGS(SYSTEM_SERVER)，改动进 pending，重启菜单确认后生效。默认关。 */
    fun setCustomActivityTransition(v: Boolean) =
        update(NevisConfig.KEY_CUSTOM_ACTIVITY_TRANSITION, v) { customActivityTransition.value = v }
    fun setCustomTaskTransition(v: Boolean) =
        update(NevisConfig.KEY_CUSTOM_TASK_TRANSITION, v) { customTaskTransition.value = v }

    /** 亮屏解锁进入应用界面动画总门控（骨架）。登记 SCOPE_TAGS(SYSTEM_SERVER)，改动进 pending，重启菜单确认后生效。 */
    fun setCustomScreenOnUnlockAnim(v: Boolean) =
        update(NevisConfig.KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM, v) { customScreenOnUnlockAnim.value = v }

    fun setCustomScreenOffUnlockAnim(v: Boolean) =
        update(NevisConfig.KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM, v) { customScreenOffUnlockAnim.value = v }

    /** 旋转动画总门控。登记 SCOPE_TAGS(SYSTEM_SERVER)，改动进 pending，重启菜单确认后生效。 */
    fun setCustomRotationAnim(v: Boolean) =
        update(NevisConfig.KEY_CUSTOM_ROTATION_ANIM, v) { customRotationAnim.value = v }

    /**
     * Launcher 图标动画总门控。登记 SCOPE_TAGS(LAUNCHER)，改动进 pending。
     * 注意：数值子项已与 ConfigStore 解耦（走 [DraftStore] 直写 committed 实时生效），
     * 生效与否由本门控在 hook 侧统一拦截——门控关闭时所有子项原样放行。
     */
    fun setLauncherIconAnim(v: Boolean) =
        update(NevisConfig.KEY_LAUNCHER_ICON_ANIM, v) { launcherIconAnim.value = v }

    // ---- 草稿应用通道 ----
    // 两个动画调节页的子项已与 ConfigStore 解耦：编辑走 DraftStore（内存草稿），
    // 「应用」时经下面两个方法把整组数值直写 committed（不进 pending、不走门控确认），
    // hook 侧每次 intercept 实时读取 → 立即生效；是否真正采用由各自总门控决定。

    /** 直接写一个 int 到 committed（含远程同步），供 [DraftStore] 批量应用使用。 */
    fun commitDraftValue(key: String, value: Int) {
        repo.setInt(key, value)
    }

    /** 同步单个 at_ 子项的 Compose 状态（应用草稿后让预设描述/自定义标记即时刷新）。 */
    fun refreshAtStates() {
        atCustomized.value = readB(NevisConfig.KEY_AT_CUSTOMIZED, false)
        atPreset.value = readI(NevisConfig.KEY_AT_PRESET, 1).coerceIn(0, 1)
    }
    /** 同步单个 at_ 子项的 Compose 状态（应用草稿后让预设描述/自定义标记即时刷新）。 */
    fun refreshTtStates() {
        ttCustomized.value = readB(NevisConfig.KEY_TT_CUSTOMIZED, false)
        ttPreset.value = readI(NevisConfig.KEY_TT_PRESET, 1).coerceIn(0, 1)
        ttShowWallpaper.value = readI(NevisConfig.KEY_TT_SHOW_WALLPAPER, 1).coerceIn(0, 1)
        ttRoundedCorners.value = readI(NevisConfig.KEY_TT_ROUNDED_CORNERS, 1).coerceIn(0, 1)
    }

    /** 同步单个 ra_ 子项的 Compose 状态（应用草稿后让预设描述/自定义标记即时刷新）。 */
    fun refreshRaStates() {
        raCustomized.value = readB(NevisConfig.KEY_RA_CUSTOMIZED, false)
        raPreset.value = readI(NevisConfig.KEY_RA_PRESET, 0).coerceIn(0, 1)
    }

    // ---- 260 数值参数 setter（不进 SCOPE_TAGS → 直写 committed + 广播热重载）----
    fun setAtPreset(v: Int) = update(NevisConfig.KEY_AT_PRESET, v.coerceIn(0, 1)) { atPreset.value = v.coerceIn(0, 1) }

    /** 标记/清除「已手改」。由 applyAtPreset 在灌入参数后清除；由 update 在写 at_ 数值时自动置位。 */
    fun setAtCustomized(v: Boolean) = update(NevisConfig.KEY_AT_CUSTOMIZED, v) { atCustomized.value = v }
    fun setAtOpenFromX(v: Int) = update(NevisConfig.KEY_AT_OPEN_FROM_X, v.coerceIn(-200, 200)) { atOpenFromX.value = v.coerceIn(-200, 200) }
    fun setAtOpenFromY(v: Int) = update(NevisConfig.KEY_AT_OPEN_FROM_Y, v.coerceIn(-200, 200)) { atOpenFromY.value = v.coerceIn(-200, 200) }
    fun setAtOpenScale(v: Int) = update(NevisConfig.KEY_AT_OPEN_SCALE, v.coerceIn(30, 200)) { atOpenScale.value = v.coerceIn(30, 200) }
    fun setAtOpenParallaxScale(v: Int) = update(NevisConfig.KEY_AT_OPEN_PARALLAX_SCALE, v.coerceIn(30, 200)) { atOpenParallaxScale.value = v.coerceIn(30, 200) }
    fun setAtOpenParallaxX(v: Int) = update(NevisConfig.KEY_AT_OPEN_PARALLAX_X, v.coerceIn(-200, 200)) { atOpenParallaxX.value = v.coerceIn(-200, 200) }
    fun setAtOpenParallaxY(v: Int) = update(NevisConfig.KEY_AT_OPEN_PARALLAX_Y, v.coerceIn(-200, 200)) { atOpenParallaxY.value = v.coerceIn(-200, 200) }
    fun setAtOpenMainFade(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_FADE, v.coerceIn(1, 100)) { atOpenMainFade.value = v.coerceIn(1, 100) }
    fun setAtOpenFade(v: Int) = update(NevisConfig.KEY_AT_OPEN_FADE, v.coerceIn(1, 100)) { atOpenFade.value = v.coerceIn(1, 100) }
    fun setAtOpenMainAlphaFrom(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_ALPHA_FROM, v.coerceIn(0, 100)) { atOpenMainAlphaFrom.value = v.coerceIn(0, 100) }
    fun setAtOpenParAlphaTo(v: Int) = update(NevisConfig.KEY_AT_OPEN_PAR_ALPHA_TO, v.coerceIn(0, 100)) { atOpenParAlphaTo.value = v.coerceIn(0, 100) }
    fun setAtCloseToX(v: Int) = update(NevisConfig.KEY_AT_CLOSE_TO_X, v.coerceIn(-200, 200)) { atCloseToX.value = v.coerceIn(-200, 200) }
    fun setAtCloseToY(v: Int) = update(NevisConfig.KEY_AT_CLOSE_TO_Y, v.coerceIn(-200, 200)) { atCloseToY.value = v.coerceIn(-200, 200) }
    fun setAtCloseScale(v: Int) = update(NevisConfig.KEY_AT_CLOSE_SCALE, v.coerceIn(30, 200)) { atCloseScale.value = v.coerceIn(30, 200) }
    fun setAtCloseParallaxScale(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PARALLAX_SCALE, v.coerceIn(30, 200)) { atCloseParallaxScale.value = v.coerceIn(30, 200) }
    fun setAtCloseParallaxX(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PARALLAX_X, v.coerceIn(-200, 200)) { atCloseParallaxX.value = v.coerceIn(-200, 200) }
    fun setAtCloseParallaxY(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PARALLAX_Y, v.coerceIn(-200, 200)) { atCloseParallaxY.value = v.coerceIn(-200, 200) }
    fun setAtCloseMainFade(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_FADE, v.coerceIn(1, 100)) { atCloseMainFade.value = v.coerceIn(1, 100) }
    fun setAtCloseFade(v: Int) = update(NevisConfig.KEY_AT_CLOSE_FADE, v.coerceIn(1, 100)) { atCloseFade.value = v.coerceIn(1, 100) }
    fun setAtCloseMainAlphaTo(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_ALPHA_TO, v.coerceIn(0, 100)) { atCloseMainAlphaTo.value = v.coerceIn(0, 100) }
    fun setAtCloseParAlphaFrom(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PAR_ALPHA_FROM, v.coerceIn(0, 100)) { atCloseParAlphaFrom.value = v.coerceIn(0, 100) }
    fun setAtOpenMainBezierX1(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X1, v.coerceIn(-1, 100)) { atOpenMainBezierX1.value = v.coerceIn(-1, 100) }
    fun setAtOpenMainBezierY1(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y1, v.coerceIn(-1, 100)) { atOpenMainBezierY1.value = v.coerceIn(-1, 100) }
    fun setAtOpenMainBezierX2(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X2, v.coerceIn(-1, 100)) { atOpenMainBezierX2.value = v.coerceIn(-1, 100) }
    fun setAtOpenMainBezierY2(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y2, v.coerceIn(-1, 100)) { atOpenMainBezierY2.value = v.coerceIn(-1, 100) }
    fun setAtOpenMainDuration(v: Int) = update(NevisConfig.KEY_AT_OPEN_MAIN_DURATION, v.coerceIn(1, 2000)) { atOpenMainDuration.value = v.coerceIn(1, 2000) }
    fun setAtOpenParBezierX1(v: Int) = update(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X1, v.coerceIn(-1, 100)) { atOpenParBezierX1.value = v.coerceIn(-1, 100) }
    fun setAtOpenParBezierY1(v: Int) = update(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y1, v.coerceIn(-1, 100)) { atOpenParBezierY1.value = v.coerceIn(-1, 100) }
    fun setAtOpenParBezierX2(v: Int) = update(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X2, v.coerceIn(-1, 100)) { atOpenParBezierX2.value = v.coerceIn(-1, 100) }
    fun setAtOpenParBezierY2(v: Int) = update(NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y2, v.coerceIn(-1, 100)) { atOpenParBezierY2.value = v.coerceIn(-1, 100) }
    fun setAtOpenParDuration(v: Int) = update(NevisConfig.KEY_AT_OPEN_PAR_DURATION, v.coerceIn(1, 2000)) { atOpenParDuration.value = v.coerceIn(1, 2000) }
    fun setAtCloseMainBezierX1(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X1, v.coerceIn(-1, 100)) { atCloseMainBezierX1.value = v.coerceIn(-1, 100) }
    fun setAtCloseMainBezierY1(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y1, v.coerceIn(-1, 100)) { atCloseMainBezierY1.value = v.coerceIn(-1, 100) }
    fun setAtCloseMainBezierX2(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X2, v.coerceIn(-1, 100)) { atCloseMainBezierX2.value = v.coerceIn(-1, 100) }
    fun setAtCloseMainBezierY2(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y2, v.coerceIn(-1, 100)) { atCloseMainBezierY2.value = v.coerceIn(-1, 100) }
    fun setAtCloseMainDuration(v: Int) = update(NevisConfig.KEY_AT_CLOSE_MAIN_DURATION, v.coerceIn(1, 2000)) { atCloseMainDuration.value = v.coerceIn(1, 2000) }
    fun setAtCloseParBezierX1(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X1, v.coerceIn(-1, 100)) { atCloseParBezierX1.value = v.coerceIn(-1, 100) }
    fun setAtCloseParBezierY1(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y1, v.coerceIn(-1, 100)) { atCloseParBezierY1.value = v.coerceIn(-1, 100) }
    fun setAtCloseParBezierX2(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X2, v.coerceIn(-1, 100)) { atCloseParBezierX2.value = v.coerceIn(-1, 100) }
    fun setAtCloseParBezierY2(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y2, v.coerceIn(-1, 100)) { atCloseParBezierY2.value = v.coerceIn(-1, 100) }
    fun setAtCloseParDuration(v: Int) = update(NevisConfig.KEY_AT_CLOSE_PAR_DURATION, v.coerceIn(1, 2000)) { atCloseParDuration.value = v.coerceIn(1, 2000) }
    fun setTtPreset(v: Int) = update(NevisConfig.KEY_TT_PRESET, v.coerceIn(0, 1)) { ttPreset.value = v.coerceIn(0, 1) }
    fun setTtShowWallpaper(v: Int) = update(NevisConfig.KEY_TT_SHOW_WALLPAPER, v.coerceIn(0, 1)) { ttShowWallpaper.value = v.coerceIn(0, 1) }
    fun setTtRoundedCorners(v: Int) = update(NevisConfig.KEY_TT_ROUNDED_CORNERS, v.coerceIn(0, 1)) { ttRoundedCorners.value = v.coerceIn(0, 1) }

    /** 标记/清除「已手改」。由 applyTtPreset 在灌入参数后清除；由 update 在写 at_ 数值时自动置位。 */
    fun setTtCustomized(v: Boolean) = update(NevisConfig.KEY_TT_CUSTOMIZED, v) { ttCustomized.value = v }
    fun setTtOpenFromX(v: Int) = update(NevisConfig.KEY_TT_OPEN_FROM_X, v.coerceIn(-200, 200)) { ttOpenFromX.value = v.coerceIn(-200, 200) }
    fun setTtOpenFromY(v: Int) = update(NevisConfig.KEY_TT_OPEN_FROM_Y, v.coerceIn(-200, 200)) { ttOpenFromY.value = v.coerceIn(-200, 200) }
    fun setTtOpenScale(v: Int) = update(NevisConfig.KEY_TT_OPEN_SCALE, v.coerceIn(30, 200)) { ttOpenScale.value = v.coerceIn(30, 200) }
    fun setTtOpenParallaxScale(v: Int) = update(NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE, v.coerceIn(30, 200)) { ttOpenParallaxScale.value = v.coerceIn(30, 200) }
    fun setTtOpenParallaxX(v: Int) = update(NevisConfig.KEY_TT_OPEN_PARALLAX_X, v.coerceIn(-200, 200)) { ttOpenParallaxX.value = v.coerceIn(-200, 200) }
    fun setTtOpenParallaxY(v: Int) = update(NevisConfig.KEY_TT_OPEN_PARALLAX_Y, v.coerceIn(-200, 200)) { ttOpenParallaxY.value = v.coerceIn(-200, 200) }
    fun setTtOpenMainFade(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_FADE, v.coerceIn(1, 100)) { ttOpenMainFade.value = v.coerceIn(1, 100) }
    fun setTtOpenFade(v: Int) = update(NevisConfig.KEY_TT_OPEN_FADE, v.coerceIn(1, 100)) { ttOpenFade.value = v.coerceIn(1, 100) }
    fun setTtOpenMainAlphaFrom(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM, v.coerceIn(0, 100)) { ttOpenMainAlphaFrom.value = v.coerceIn(0, 100) }
    fun setTtOpenParAlphaTo(v: Int) = update(NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO, v.coerceIn(0, 100)) { ttOpenParAlphaTo.value = v.coerceIn(0, 100) }
    fun setTtCloseToX(v: Int) = update(NevisConfig.KEY_TT_CLOSE_TO_X, v.coerceIn(-200, 200)) { ttCloseToX.value = v.coerceIn(-200, 200) }
    fun setTtCloseToY(v: Int) = update(NevisConfig.KEY_TT_CLOSE_TO_Y, v.coerceIn(-200, 200)) { ttCloseToY.value = v.coerceIn(-200, 200) }
    fun setTtCloseScale(v: Int) = update(NevisConfig.KEY_TT_CLOSE_SCALE, v.coerceIn(30, 200)) { ttCloseScale.value = v.coerceIn(30, 200) }
    fun setTtCloseParallaxScale(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE, v.coerceIn(30, 200)) { ttCloseParallaxScale.value = v.coerceIn(30, 200) }
    fun setTtCloseParallaxX(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PARALLAX_X, v.coerceIn(-200, 200)) { ttCloseParallaxX.value = v.coerceIn(-200, 200) }
    fun setTtCloseParallaxY(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PARALLAX_Y, v.coerceIn(-200, 200)) { ttCloseParallaxY.value = v.coerceIn(-200, 200) }
    fun setTtCloseMainFade(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_FADE, v.coerceIn(1, 100)) { ttCloseMainFade.value = v.coerceIn(1, 100) }
    fun setTtCloseFade(v: Int) = update(NevisConfig.KEY_TT_CLOSE_FADE, v.coerceIn(1, 100)) { ttCloseFade.value = v.coerceIn(1, 100) }
    fun setTtCloseMainAlphaTo(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO, v.coerceIn(0, 100)) { ttCloseMainAlphaTo.value = v.coerceIn(0, 100) }
    fun setTtCloseParAlphaFrom(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM, v.coerceIn(0, 100)) { ttCloseParAlphaFrom.value = v.coerceIn(0, 100) }
    fun setTtOpenMainBezierX1(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1, v.coerceIn(-1, 100)) { ttOpenMainBezierX1.value = v.coerceIn(-1, 100) }
    fun setTtOpenMainBezierY1(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1, v.coerceIn(-1, 100)) { ttOpenMainBezierY1.value = v.coerceIn(-1, 100) }
    fun setTtOpenMainBezierX2(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2, v.coerceIn(-1, 100)) { ttOpenMainBezierX2.value = v.coerceIn(-1, 100) }
    fun setTtOpenMainBezierY2(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2, v.coerceIn(-1, 100)) { ttOpenMainBezierY2.value = v.coerceIn(-1, 100) }
    fun setTtOpenMainDuration(v: Int) = update(NevisConfig.KEY_TT_OPEN_MAIN_DURATION, v.coerceIn(1, 2000)) { ttOpenMainDuration.value = v.coerceIn(1, 2000) }
    fun setTtOpenParBezierX1(v: Int) = update(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1, v.coerceIn(-1, 100)) { ttOpenParBezierX1.value = v.coerceIn(-1, 100) }
    fun setTtOpenParBezierY1(v: Int) = update(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1, v.coerceIn(-1, 100)) { ttOpenParBezierY1.value = v.coerceIn(-1, 100) }
    fun setTtOpenParBezierX2(v: Int) = update(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2, v.coerceIn(-1, 100)) { ttOpenParBezierX2.value = v.coerceIn(-1, 100) }
    fun setTtOpenParBezierY2(v: Int) = update(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2, v.coerceIn(-1, 100)) { ttOpenParBezierY2.value = v.coerceIn(-1, 100) }
    fun setTtOpenParDuration(v: Int) = update(NevisConfig.KEY_TT_OPEN_PAR_DURATION, v.coerceIn(1, 2000)) { ttOpenParDuration.value = v.coerceIn(1, 2000) }
    fun setTtCloseMainBezierX1(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1, v.coerceIn(-1, 100)) { ttCloseMainBezierX1.value = v.coerceIn(-1, 100) }
    fun setTtCloseMainBezierY1(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1, v.coerceIn(-1, 100)) { ttCloseMainBezierY1.value = v.coerceIn(-1, 100) }
    fun setTtCloseMainBezierX2(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2, v.coerceIn(-1, 100)) { ttCloseMainBezierX2.value = v.coerceIn(-1, 100) }
    fun setTtCloseMainBezierY2(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2, v.coerceIn(-1, 100)) { ttCloseMainBezierY2.value = v.coerceIn(-1, 100) }
    fun setTtCloseMainDuration(v: Int) = update(NevisConfig.KEY_TT_CLOSE_MAIN_DURATION, v.coerceIn(1, 2000)) { ttCloseMainDuration.value = v.coerceIn(1, 2000) }
    fun setTtCloseParBezierX1(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1, v.coerceIn(-1, 100)) { ttCloseParBezierX1.value = v.coerceIn(-1, 100) }
    fun setTtCloseParBezierY1(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1, v.coerceIn(-1, 100)) { ttCloseParBezierY1.value = v.coerceIn(-1, 100) }
    fun setTtCloseParBezierX2(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2, v.coerceIn(-1, 100)) { ttCloseParBezierX2.value = v.coerceIn(-1, 100) }
    fun setTtCloseParBezierY2(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2, v.coerceIn(-1, 100)) { ttCloseParBezierY2.value = v.coerceIn(-1, 100) }
    fun setTtCloseParDuration(v: Int) = update(NevisConfig.KEY_TT_CLOSE_PAR_DURATION, v.coerceIn(1, 2000)) { ttCloseParDuration.value = v.coerceIn(1, 2000) }

    /**
     * 预设模板：一次性灌入一组参数（全部直写 committed，热重载）。
     * 0=MIUI 经典（整屏滑入 + 视差 + 50% 遮罩 + 快起贝塞尔）；
     * 1=系统默认（对齐 framework A11：不位移 + 缩放 85/105/90/110 + 时长 400ms + 淡变，
     *   曲线跟随系统原生、前景/下层淡变倍率各自不同）。数值来源与 [atPresetValues] 保持单一数据源。
     */
    fun applyAtPreset(index: Int) {
        val v = atPresetValues(index) // 单一数据源：两套预设的完整数值表
        setAtPreset(index)
        setAtOpenFromX(v[NevisConfig.KEY_AT_OPEN_FROM_X] ?: 0)
        setAtOpenFromY(v[NevisConfig.KEY_AT_OPEN_FROM_Y] ?: 0)
        setAtOpenScale(v[NevisConfig.KEY_AT_OPEN_SCALE] ?: 100)
        setAtOpenParallaxScale(v[NevisConfig.KEY_AT_OPEN_PARALLAX_SCALE] ?: 100)
        setAtOpenParallaxX(v[NevisConfig.KEY_AT_OPEN_PARALLAX_X] ?: 0)
        setAtOpenParallaxY(v[NevisConfig.KEY_AT_OPEN_PARALLAX_Y] ?: 0)
        setAtOpenMainFade(v[NevisConfig.KEY_AT_OPEN_MAIN_FADE] ?: 50)
        setAtOpenFade(v[NevisConfig.KEY_AT_OPEN_FADE] ?: 75)
        setAtOpenMainAlphaFrom(v[NevisConfig.KEY_AT_OPEN_MAIN_ALPHA_FROM] ?: 0)
        setAtOpenParAlphaTo(v[NevisConfig.KEY_AT_OPEN_PAR_ALPHA_TO] ?: 100)
        setAtCloseToX(v[NevisConfig.KEY_AT_CLOSE_TO_X] ?: 0)
        setAtCloseToY(v[NevisConfig.KEY_AT_CLOSE_TO_Y] ?: 0)
        setAtCloseScale(v[NevisConfig.KEY_AT_CLOSE_SCALE] ?: 100)
        setAtCloseParallaxScale(v[NevisConfig.KEY_AT_CLOSE_PARALLAX_SCALE] ?: 100)
        setAtCloseParallaxX(v[NevisConfig.KEY_AT_CLOSE_PARALLAX_X] ?: 0)
        setAtCloseParallaxY(v[NevisConfig.KEY_AT_CLOSE_PARALLAX_Y] ?: 0)
        setAtCloseMainFade(v[NevisConfig.KEY_AT_CLOSE_MAIN_FADE] ?: 50)
        setAtCloseFade(v[NevisConfig.KEY_AT_CLOSE_FADE] ?: 75)
        setAtCloseMainAlphaTo(v[NevisConfig.KEY_AT_CLOSE_MAIN_ALPHA_TO] ?: 0)
        setAtCloseParAlphaFrom(v[NevisConfig.KEY_AT_CLOSE_PAR_ALPHA_FROM] ?: 100)
        setAtOpenMainBezierX1(v[NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X1] ?: -1)
        setAtOpenMainBezierY1(v[NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y1] ?: -1)
        setAtOpenMainBezierX2(v[NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X2] ?: -1)
        setAtOpenMainBezierY2(v[NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y2] ?: -1)
        setAtOpenMainDuration(v[NevisConfig.KEY_AT_OPEN_MAIN_DURATION] ?: 400)
        setAtOpenParBezierX1(v[NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X1] ?: -1)
        setAtOpenParBezierY1(v[NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y1] ?: -1)
        setAtOpenParBezierX2(v[NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X2] ?: -1)
        setAtOpenParBezierY2(v[NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y2] ?: -1)
        setAtOpenParDuration(v[NevisConfig.KEY_AT_OPEN_PAR_DURATION] ?: 400)
        setAtCloseMainBezierX1(v[NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X1] ?: -1)
        setAtCloseMainBezierY1(v[NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y1] ?: -1)
        setAtCloseMainBezierX2(v[NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X2] ?: -1)
        setAtCloseMainBezierY2(v[NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y2] ?: -1)
        setAtCloseMainDuration(v[NevisConfig.KEY_AT_CLOSE_MAIN_DURATION] ?: 400)
        setAtCloseParBezierX1(v[NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X1] ?: -1)
        setAtCloseParBezierY1(v[NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y1] ?: -1)
        setAtCloseParBezierX2(v[NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X2] ?: -1)
        setAtCloseParBezierY2(v[NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y2] ?: -1)
        setAtCloseParDuration(v[NevisConfig.KEY_AT_CLOSE_PAR_DURATION] ?: 400)
        // 全部灌入完成后清除「自定义」标记：当前配置与所选预设完全一致。
        setAtCustomized(false)
    }
    fun applyTtPreset(index: Int) {
        val v = ttPresetValues(index) // 单一数据源：两套预设的完整数值表
        setTtPreset(index)
        setTtOpenFromX(v[NevisConfig.KEY_TT_OPEN_FROM_X] ?: 0)
        setTtOpenFromY(v[NevisConfig.KEY_TT_OPEN_FROM_Y] ?: 0)
        setTtOpenScale(v[NevisConfig.KEY_TT_OPEN_SCALE] ?: 100)
        setTtOpenParallaxScale(v[NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE] ?: 100)
        setTtOpenParallaxX(v[NevisConfig.KEY_TT_OPEN_PARALLAX_X] ?: 0)
        setTtOpenParallaxY(v[NevisConfig.KEY_TT_OPEN_PARALLAX_Y] ?: 0)
        setTtOpenMainFade(v[NevisConfig.KEY_TT_OPEN_MAIN_FADE] ?: 50)
        setTtOpenFade(v[NevisConfig.KEY_TT_OPEN_FADE] ?: 75)
        setTtOpenMainAlphaFrom(v[NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM] ?: 0)
        setTtOpenParAlphaTo(v[NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO] ?: 100)
        setTtCloseToX(v[NevisConfig.KEY_TT_CLOSE_TO_X] ?: 0)
        setTtCloseToY(v[NevisConfig.KEY_TT_CLOSE_TO_Y] ?: 0)
        setTtCloseScale(v[NevisConfig.KEY_TT_CLOSE_SCALE] ?: 100)
        setTtCloseParallaxScale(v[NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE] ?: 100)
        setTtCloseParallaxX(v[NevisConfig.KEY_TT_CLOSE_PARALLAX_X] ?: 0)
        setTtCloseParallaxY(v[NevisConfig.KEY_TT_CLOSE_PARALLAX_Y] ?: 0)
        setTtCloseMainFade(v[NevisConfig.KEY_TT_CLOSE_MAIN_FADE] ?: 50)
        setTtCloseFade(v[NevisConfig.KEY_TT_CLOSE_FADE] ?: 75)
        setTtCloseMainAlphaTo(v[NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO] ?: 0)
        setTtCloseParAlphaFrom(v[NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM] ?: 100)
        setTtOpenMainBezierX1(v[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1] ?: -1)
        setTtOpenMainBezierY1(v[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1] ?: -1)
        setTtOpenMainBezierX2(v[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2] ?: -1)
        setTtOpenMainBezierY2(v[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2] ?: -1)
        setTtOpenMainDuration(v[NevisConfig.KEY_TT_OPEN_MAIN_DURATION] ?: 400)
        setTtOpenParBezierX1(v[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1] ?: -1)
        setTtOpenParBezierY1(v[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1] ?: -1)
        setTtOpenParBezierX2(v[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2] ?: -1)
        setTtOpenParBezierY2(v[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2] ?: -1)
        setTtOpenParDuration(v[NevisConfig.KEY_TT_OPEN_PAR_DURATION] ?: 400)
        setTtCloseMainBezierX1(v[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1] ?: -1)
        setTtCloseMainBezierY1(v[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1] ?: -1)
        setTtCloseMainBezierX2(v[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2] ?: -1)
        setTtCloseMainBezierY2(v[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2] ?: -1)
        setTtCloseMainDuration(v[NevisConfig.KEY_TT_CLOSE_MAIN_DURATION] ?: 400)
        setTtCloseParBezierX1(v[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1] ?: -1)
        setTtCloseParBezierY1(v[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1] ?: -1)
        setTtCloseParBezierX2(v[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2] ?: -1)
        setTtCloseParBezierY2(v[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2] ?: -1)
        setTtCloseParDuration(v[NevisConfig.KEY_TT_CLOSE_PAR_DURATION] ?: 400)
        // 全部灌入完成后清除「自定义」标记：当前配置与所选预设完全一致。
        setTtCustomized(false)
    }

    // ================= 草稿初值助手（两个动画页与 ConfigStore 解耦后专用）=================
    // 子项已从 SCOPE_TAGS / 搜索 / 跳转移除，写入不再经本类 setter，而是由页面内
    // DraftStore 直写 committed。这里只提供「页面进入时的已应用值快照」，范围约束沿用
    // 本类字段初始化里的 coerce（避免各处重复写 clamp）。

    /** Launcher 图标动画页子项的已应用值快照（键 → 当前 committed 值）。 */
    fun launcherAnimDraftValues(): Map<String, Int> = mapOf(
        NevisConfig.KEY_START_X_STIFFNESS to startXStiffness.value,
        NevisConfig.KEY_START_X_DAMPING to startXDamping.value,
        NevisConfig.KEY_START_Y_STIFFNESS to startYStiffness.value,
        NevisConfig.KEY_START_Y_DAMPING to startYDamping.value,
        NevisConfig.KEY_START_SCALE_STIFFNESS to startScaleStiffness.value,
        NevisConfig.KEY_START_SCALE_DAMPING to startScaleDamping.value,
        NevisConfig.KEY_START_X_CURVE_X1 to startXCurveX1.value,
        NevisConfig.KEY_START_X_CURVE_X2 to startXCurveX2.value,
        NevisConfig.KEY_START_X_DURATION to startXDuration.value,
        NevisConfig.KEY_START_Y_CURVE_X1 to startYCurveX1.value,
        NevisConfig.KEY_START_Y_CURVE_X2 to startYCurveX2.value,
        NevisConfig.KEY_START_Y_DURATION to startYDuration.value,
        NevisConfig.KEY_START_SCALE_CURVE_X1 to startScaleCurveX1.value,
        NevisConfig.KEY_START_SCALE_CURVE_X2 to startScaleCurveX2.value,
        NevisConfig.KEY_START_SCALE_DURATION to startScaleDuration.value,
        NevisConfig.KEY_LAUNCHER_ICON_ANIM_OPEN_DURATION to launcherIconAnimOpenDuration.value,
        NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE to launcherIconAnimIconFade.value,
        NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION to launcherIconAnimRevealDuration.value,
        NevisConfig.KEY_EXIT_X_STIFFNESS to exitXStiffness.value,
        NevisConfig.KEY_EXIT_X_DAMPING to exitXDamping.value,
        NevisConfig.KEY_EXIT_Y_STIFFNESS to exitYStiffness.value,
        NevisConfig.KEY_EXIT_Y_DAMPING to exitYDamping.value,
        NevisConfig.KEY_EXIT_SCALE_STIFFNESS to exitScaleStiffness.value,
        NevisConfig.KEY_EXIT_SCALE_DAMPING to exitScaleDamping.value,
        NevisConfig.KEY_EXIT_SPEED to exitSpeed.value,
        NevisConfig.KEY_EXIT_FLING_FRICTION to exitFlingFriction.value,
        NevisConfig.KEY_EXIT_THROW_FORCE to exitThrowForce.value,
    )

    /** 跨 Activity 动画页子项的已应用值快照（含预设索引；不含 boolean 的「自定义」标记）。 */
    fun activityTransitionDraftValues(): Map<String, Int> = mapOf(
        NevisConfig.KEY_AT_PRESET to atPreset.value,
        NevisConfig.KEY_AT_OPEN_FROM_X to atOpenFromX.value,
        NevisConfig.KEY_AT_OPEN_FROM_Y to atOpenFromY.value,
        NevisConfig.KEY_AT_OPEN_SCALE to atOpenScale.value,
        NevisConfig.KEY_AT_OPEN_PARALLAX_SCALE to atOpenParallaxScale.value,
        NevisConfig.KEY_AT_OPEN_PARALLAX_X to atOpenParallaxX.value,
        NevisConfig.KEY_AT_OPEN_PARALLAX_Y to atOpenParallaxY.value,
        NevisConfig.KEY_AT_OPEN_MAIN_FADE to atOpenMainFade.value,
        NevisConfig.KEY_AT_OPEN_FADE to atOpenFade.value,
        NevisConfig.KEY_AT_OPEN_MAIN_ALPHA_FROM to atOpenMainAlphaFrom.value,
        NevisConfig.KEY_AT_OPEN_PAR_ALPHA_TO to atOpenParAlphaTo.value,
        NevisConfig.KEY_AT_CLOSE_TO_X to atCloseToX.value,
        NevisConfig.KEY_AT_CLOSE_TO_Y to atCloseToY.value,
        NevisConfig.KEY_AT_CLOSE_SCALE to atCloseScale.value,
        NevisConfig.KEY_AT_CLOSE_PARALLAX_SCALE to atCloseParallaxScale.value,
        NevisConfig.KEY_AT_CLOSE_PARALLAX_X to atCloseParallaxX.value,
        NevisConfig.KEY_AT_CLOSE_PARALLAX_Y to atCloseParallaxY.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_FADE to atCloseMainFade.value,
        NevisConfig.KEY_AT_CLOSE_FADE to atCloseFade.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_ALPHA_TO to atCloseMainAlphaTo.value,
        NevisConfig.KEY_AT_CLOSE_PAR_ALPHA_FROM to atCloseParAlphaFrom.value,
        NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X1 to atOpenMainBezierX1.value,
        NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y1 to atOpenMainBezierY1.value,
        NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X2 to atOpenMainBezierX2.value,
        NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y2 to atOpenMainBezierY2.value,
        NevisConfig.KEY_AT_OPEN_MAIN_DURATION to atOpenMainDuration.value,
        NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X1 to atOpenParBezierX1.value,
        NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y1 to atOpenParBezierY1.value,
        NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X2 to atOpenParBezierX2.value,
        NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y2 to atOpenParBezierY2.value,
        NevisConfig.KEY_AT_OPEN_PAR_DURATION to atOpenParDuration.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X1 to atCloseMainBezierX1.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y1 to atCloseMainBezierY1.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X2 to atCloseMainBezierX2.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y2 to atCloseMainBezierY2.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_DURATION to atCloseMainDuration.value,
        NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X1 to atCloseParBezierX1.value,
        NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y1 to atCloseParBezierY1.value,
        NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X2 to atCloseParBezierX2.value,
        NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y2 to atCloseParBezierY2.value,
        NevisConfig.KEY_AT_CLOSE_PAR_DURATION to atCloseParDuration.value,
        NevisConfig.KEY_AT_OPEN_MAIN_ROTATE to atOpenMainRotate.value,
        NevisConfig.KEY_AT_OPEN_MAIN_PIVOT_X to atOpenMainPivotX.value,
        NevisConfig.KEY_AT_OPEN_MAIN_PIVOT_Y to atOpenMainPivotY.value,
        NevisConfig.KEY_AT_OPEN_PAR_ROTATE to atOpenParRotate.value,
        NevisConfig.KEY_AT_OPEN_PAR_PIVOT_X to atOpenParPivotX.value,
        NevisConfig.KEY_AT_OPEN_PAR_PIVOT_Y to atOpenParPivotY.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_ROTATE to atCloseMainRotate.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_PIVOT_X to atCloseMainPivotX.value,
        NevisConfig.KEY_AT_CLOSE_MAIN_PIVOT_Y to atCloseMainPivotY.value,
        NevisConfig.KEY_AT_CLOSE_PAR_ROTATE to atCloseParRotate.value,
        NevisConfig.KEY_AT_CLOSE_PAR_PIVOT_X to atCloseParPivotX.value,
        NevisConfig.KEY_AT_CLOSE_PAR_PIVOT_Y to atCloseParPivotY.value,
    )
    fun taskTransitionDraftValues(): Map<String, Int> = mapOf(
        NevisConfig.KEY_TT_PRESET to ttPreset.value,
        NevisConfig.KEY_TT_SHOW_WALLPAPER to ttShowWallpaper.value,
        NevisConfig.KEY_TT_ROUNDED_CORNERS to ttRoundedCorners.value,
        NevisConfig.KEY_TT_OPEN_FROM_X to ttOpenFromX.value,
        NevisConfig.KEY_TT_OPEN_FROM_Y to ttOpenFromY.value,
        NevisConfig.KEY_TT_OPEN_SCALE to ttOpenScale.value,
        NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE to ttOpenParallaxScale.value,
        NevisConfig.KEY_TT_OPEN_PARALLAX_X to ttOpenParallaxX.value,
        NevisConfig.KEY_TT_OPEN_PARALLAX_Y to ttOpenParallaxY.value,
        NevisConfig.KEY_TT_OPEN_MAIN_FADE to ttOpenMainFade.value,
        NevisConfig.KEY_TT_OPEN_FADE to ttOpenFade.value,
        NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM to ttOpenMainAlphaFrom.value,
        NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO to ttOpenParAlphaTo.value,
        NevisConfig.KEY_TT_CLOSE_TO_X to ttCloseToX.value,
        NevisConfig.KEY_TT_CLOSE_TO_Y to ttCloseToY.value,
        NevisConfig.KEY_TT_CLOSE_SCALE to ttCloseScale.value,
        NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE to ttCloseParallaxScale.value,
        NevisConfig.KEY_TT_CLOSE_PARALLAX_X to ttCloseParallaxX.value,
        NevisConfig.KEY_TT_CLOSE_PARALLAX_Y to ttCloseParallaxY.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_FADE to ttCloseMainFade.value,
        NevisConfig.KEY_TT_CLOSE_FADE to ttCloseFade.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO to ttCloseMainAlphaTo.value,
        NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM to ttCloseParAlphaFrom.value,
        NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1 to ttOpenMainBezierX1.value,
        NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1 to ttOpenMainBezierY1.value,
        NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2 to ttOpenMainBezierX2.value,
        NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2 to ttOpenMainBezierY2.value,
        NevisConfig.KEY_TT_OPEN_MAIN_DURATION to ttOpenMainDuration.value,
        NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1 to ttOpenParBezierX1.value,
        NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1 to ttOpenParBezierY1.value,
        NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2 to ttOpenParBezierX2.value,
        NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2 to ttOpenParBezierY2.value,
        NevisConfig.KEY_TT_OPEN_PAR_DURATION to ttOpenParDuration.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1 to ttCloseMainBezierX1.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1 to ttCloseMainBezierY1.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2 to ttCloseMainBezierX2.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2 to ttCloseMainBezierY2.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_DURATION to ttCloseMainDuration.value,
        NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1 to ttCloseParBezierX1.value,
        NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1 to ttCloseParBezierY1.value,
        NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2 to ttCloseParBezierX2.value,
        NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2 to ttCloseParBezierY2.value,
        NevisConfig.KEY_TT_CLOSE_PAR_DURATION to ttCloseParDuration.value,
        NevisConfig.KEY_TT_OPEN_MAIN_ROTATE to ttOpenMainRotate.value,
        NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X to ttOpenMainPivotX.value,
        NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y to ttOpenMainPivotY.value,
        NevisConfig.KEY_TT_OPEN_PAR_ROTATE to ttOpenParRotate.value,
        NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X to ttOpenParPivotX.value,
        NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y to ttOpenParPivotY.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE to ttCloseMainRotate.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X to ttCloseMainPivotX.value,
        NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y to ttCloseMainPivotY.value,
        NevisConfig.KEY_TT_CLOSE_PAR_ROTATE to ttCloseParRotate.value,
        NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X to ttCloseParPivotX.value,
        NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y to ttCloseParPivotY.value,
    )

    /** 旋转动画页子项的已应用值快照（含预设索引；不含 boolean 的「自定义」标记）。 */
    fun rotationDraftValues(): Map<String, Int> = mapOf(
        NevisConfig.KEY_RA_PRESET to raPreset.value,
        NevisConfig.KEY_RA_S90E_FROM_X to raS90EFromX.value,
        NevisConfig.KEY_RA_S90E_FROM_Y to raS90EFromY.value,
        NevisConfig.KEY_RA_S90E_SCALE to raS90EScale.value,
        NevisConfig.KEY_RA_S90E_ROTATE to raS90ERotate.value,
        NevisConfig.KEY_RA_S90E_ALPHA to raS90EAlpha.value,
        NevisConfig.KEY_RA_S90E_FADE to raS90EFade.value,
        NevisConfig.KEY_RA_S90E_BX1 to raS90EBx1.value,
        NevisConfig.KEY_RA_S90E_BY1 to raS90EBy1.value,
        NevisConfig.KEY_RA_S90E_BX2 to raS90EBx2.value,
        NevisConfig.KEY_RA_S90E_BY2 to raS90EBy2.value,
        NevisConfig.KEY_RA_S90E_DUR to raS90EDur.value,
        NevisConfig.KEY_RA_S90X_FROM_X to raS90XFromX.value,
        NevisConfig.KEY_RA_S90X_FROM_Y to raS90XFromY.value,
        NevisConfig.KEY_RA_S90X_SCALE to raS90XScale.value,
        NevisConfig.KEY_RA_S90X_ROTATE to raS90XRotate.value,
        NevisConfig.KEY_RA_S90X_ALPHA to raS90XAlpha.value,
        NevisConfig.KEY_RA_S90X_FADE to raS90XFade.value,
        NevisConfig.KEY_RA_S90X_BX1 to raS90XBx1.value,
        NevisConfig.KEY_RA_S90X_BY1 to raS90XBy1.value,
        NevisConfig.KEY_RA_S90X_BX2 to raS90XBx2.value,
        NevisConfig.KEY_RA_S90X_BY2 to raS90XBy2.value,
        NevisConfig.KEY_RA_S90X_DUR to raS90XDur.value,
        NevisConfig.KEY_RA_S180E_FROM_X to raS180EFromX.value,
        NevisConfig.KEY_RA_S180E_FROM_Y to raS180EFromY.value,
        NevisConfig.KEY_RA_S180E_SCALE to raS180EScale.value,
        NevisConfig.KEY_RA_S180E_ROTATE to raS180ERotate.value,
        NevisConfig.KEY_RA_S180E_ALPHA to raS180EAlpha.value,
        NevisConfig.KEY_RA_S180E_FADE to raS180EFade.value,
        NevisConfig.KEY_RA_S180E_BX1 to raS180EBx1.value,
        NevisConfig.KEY_RA_S180E_BY1 to raS180EBy1.value,
        NevisConfig.KEY_RA_S180E_BX2 to raS180EBx2.value,
        NevisConfig.KEY_RA_S180E_BY2 to raS180EBy2.value,
        NevisConfig.KEY_RA_S180E_DUR to raS180EDur.value,
        NevisConfig.KEY_RA_S180X_FROM_X to raS180XFromX.value,
        NevisConfig.KEY_RA_S180X_FROM_Y to raS180XFromY.value,
        NevisConfig.KEY_RA_S180X_SCALE to raS180XScale.value,
        NevisConfig.KEY_RA_S180X_ROTATE to raS180XRotate.value,
        NevisConfig.KEY_RA_S180X_ALPHA to raS180XAlpha.value,
        NevisConfig.KEY_RA_S180X_FADE to raS180XFade.value,
        NevisConfig.KEY_RA_S180X_BX1 to raS180XBx1.value,
        NevisConfig.KEY_RA_S180X_BY1 to raS180XBy1.value,
        NevisConfig.KEY_RA_S180X_BX2 to raS180XBx2.value,
        NevisConfig.KEY_RA_S180X_BY2 to raS180XBy2.value,
        NevisConfig.KEY_RA_S180X_DUR to raS180XDur.value,
        NevisConfig.KEY_RA_S90E_PIVOT_X to raS90EPivotX.value,
        NevisConfig.KEY_RA_S90E_PIVOT_Y to raS90EPivotY.value,
        NevisConfig.KEY_RA_S90X_PIVOT_X to raS90XPivotX.value,
        NevisConfig.KEY_RA_S90X_PIVOT_Y to raS90XPivotY.value,
        NevisConfig.KEY_RA_S180E_PIVOT_X to raS180EPivotX.value,
        NevisConfig.KEY_RA_S180E_PIVOT_Y to raS180EPivotY.value,
        NevisConfig.KEY_RA_S180X_PIVOT_X to raS180XPivotX.value,
        NevisConfig.KEY_RA_S180X_PIVOT_Y to raS180XPivotY.value,
    )

    /** 亮屏解锁进入应用界面动画页子项的已应用值快照（含预设索引；不含 boolean 的「自定义」标记）。 */
    fun screenOnUnlockDraftValues(): Map<String, Int> = mapOf(
        NevisConfig.KEY_SU_PRESET to suPreset.value,
        NevisConfig.KEY_SU_FROM_X to suFromX.value,
        NevisConfig.KEY_SU_FROM_Y to suFromY.value,
        NevisConfig.KEY_SU_SCALE to suScale.value,
        NevisConfig.KEY_SU_ROTATE to suRotate.value,
        NevisConfig.KEY_SU_PIVOT_X to suPivotX.value,
        NevisConfig.KEY_SU_PIVOT_Y to suPivotY.value,
        NevisConfig.KEY_SU_ALPHA to suAlpha.value,
        NevisConfig.KEY_SU_FADE to suFade.value,
        NevisConfig.KEY_SU_BX1 to suBx1.value,
        NevisConfig.KEY_SU_BY1 to suBy1.value,
        NevisConfig.KEY_SU_BX2 to suBx2.value,
        NevisConfig.KEY_SU_BY2 to suBy2.value,
        NevisConfig.KEY_SU_DUR to suDur.value,
    )

    fun screenOffUnlockDraftValues(): Map<String, Int> = mapOf(
        NevisConfig.KEY_SO_PRESET to soPreset.value,
        NevisConfig.KEY_SO_FROM_X to soFromX.value,
        NevisConfig.KEY_SO_FROM_Y to soFromY.value,
        NevisConfig.KEY_SO_SCALE to soScale.value,
        NevisConfig.KEY_SO_ROTATE to soRotate.value,
        NevisConfig.KEY_SO_PIVOT_X to soPivotX.value,
        NevisConfig.KEY_SO_PIVOT_Y to soPivotY.value,
        NevisConfig.KEY_SO_ALPHA to soAlpha.value,
        NevisConfig.KEY_SO_FADE to soFade.value,
        NevisConfig.KEY_SO_BX1 to soBx1.value,
        NevisConfig.KEY_SO_BY1 to soBy1.value,
        NevisConfig.KEY_SO_BX2 to soBx2.value,
        NevisConfig.KEY_SO_BY2 to soBy2.value,
        NevisConfig.KEY_SO_DUR to soDur.value,
    )

    // ---- 门控（热重载）相关的读数，供重启菜单 / PendingScopesActivity 使用 ----

    /**
     * 响应式读取待应用改动条数。
     *
     * 依赖 [PendingStore.tick]（全局 Compose 状态）触发重组：pending 本身是
     * 普通 SharedPreferences，不读 tick 的话菜单永远拿到旧值（表现为拨了开关
     * 菜单两项还是灰的）。
     */
    fun reactivePendingCount(): Int {
        PendingStore.tick.value // 读 tick：pending 变更时让调用方重组
        return PendingStore.count(repo)
    }

    /** 响应式读取「具体改动」清单（重启菜单 / 待应用确认页展示用）。 */
    fun reactivePendingChanges(): List<PendingChange> {
        PendingStore.tick.value // 读 tick：pending 变更时让调用方重组
        return PendingStore.changes(repo)
    }

    /** 待应用的改动条数（非响应式，逻辑判断用）。 */
    fun pendingCount(): Int = PendingStore.count(repo)

    /** 待应用改动聚合到作用域：作用域 → 改动条数。 */
    fun pendingScopes(): Map<ScopeTarget, Int> = PendingStore.dirtyScopes(repo)

    /** pending 区是否已记录某键的改动。 */
    fun hasPending(key: String): Boolean = PendingStore.get(repo, key) != null

    /**
     * 写偏好 + 更新内存态。
     *
     * ★ 门控规则（docs/热重载门控设计.md）：
     *   - 键在 [NevisConfig.SCOPE_TAGS] 里 → 只写 pending，**不碰 committed**；
     *     在 PendingScopesActivity 确认后才由 [PendingStore.commitAll] 合并。
     *   - 改回与 committed 相同的值 → 从 pending 移除（diff 为空不再计入改动）。
     *   - 不在表里的键（应用自身配置）→ 维持原路径：立即写本地 + 推远程。
     */
    private inline fun <reified T> update(key: String, value: T, apply: () -> Unit) {
        // 套用预设后，手动改动任一 at_ 数值 → 标记「自定义」，供预设卡片描述显示。
        // 排除 KEY_AT_PRESET / KEY_AT_CUSTOMIZED 本身，避免套用预设/清除标记时误置位。
        if (key.startsWith("at_") &&
            key != NevisConfig.KEY_AT_PRESET &&
            key != NevisConfig.KEY_AT_CUSTOMIZED &&
            !atCustomized.value
        ) {
            atCustomized.value = true
            repo.setBoolean(NevisConfig.KEY_AT_CUSTOMIZED, true)
        }
        // 跨 Task：手动改动任一 tt_ 数值 → 标记「自定义」。
        if (key.startsWith("tt_") &&
            key != NevisConfig.KEY_TT_PRESET &&
            key != NevisConfig.KEY_TT_CUSTOMIZED &&
            !ttCustomized.value
        ) {
            ttCustomized.value = true
            repo.setBoolean(NevisConfig.KEY_TT_CUSTOMIZED, true)
        }
        if (NevisConfig.SCOPE_TAGS.containsKey(key)) {
            val committedEquals = when (value) {
                is Boolean -> repo.getBoolean(key, !value) == value
                is Int -> repo.getInt(key, value + 1) == value
                is Long -> repo.getLong(key, value + 1) == value
                is Float -> repo.getFloat(key, value + 1f) == value
                is String -> repo.getString(key, "") == value
                else -> false
            }
            if (committedEquals) PendingStore.remove(repo, key)
            else PendingStore.put(repo, key, value as Any)
            // tick 由 PendingStore.put/remove 统一递增
        } else {
            when (value) {
                is Boolean -> repo.setBoolean(key, value)
                is Int -> repo.setInt(key, value)
                is Long -> repo.setLong(key, value)
                is Float -> repo.setFloat(key, value)
                is String -> repo.setString(key, value)
            }
        }
        apply()
    }

    companion object {
        @Composable
        fun remember(context: Context = LocalContext.current): ConfigStore =
            remember(context) { ConfigStore(XposedRepo.getInstance(context)) }

        /**
         * 预设模板的完整数值表（键 → 值），供草稿层 [DraftStore.setAll] 复用，
         * 与 [applyAtPreset] 的写入语义保持单一数据源。
         * - index=0 经典预设：整屏滑入(+100%)/视差(-25%)/scale100/快起贝塞尔(5,70,10,100)/450ms。
         * - index=1「旋转插入」（来自 0.4.75 导出模板）：前景滑入(+100%,+20%)并旋转 +15°、
         *   下层视差 scale 90/85% + 横移 -7/-10%，四段统一快起贝塞尔(5,70,10,100)/450ms；
         *   前景不淡变(alpha 100)，下层 open 淡到 50 / close 由 50 起。hook 两档均直接套用数值。
         * 预设索引本身由调用方单独 set（草稿页会一并应用）。
         */
        fun atPresetValues(index: Int): Map<String, Int> {
            val classic = index == 0
            // 两套预设曲线一致：快起(5,70,10,100)/450ms。
            val bx1 = 5
            val by1 = 70
            val bx2 = 10
            val by2 = 100
            val cdur = 450
            return mapOf(
                // 位移（%屏宽高）
                NevisConfig.KEY_AT_OPEN_FROM_X to 100,
                NevisConfig.KEY_AT_OPEN_FROM_Y to if (classic) 0 else 20,
                NevisConfig.KEY_AT_OPEN_SCALE to 100,
                NevisConfig.KEY_AT_OPEN_PARALLAX_SCALE to if (classic) 100 else 90,
                NevisConfig.KEY_AT_OPEN_PARALLAX_X to if (classic) -25 else -7,
                NevisConfig.KEY_AT_OPEN_PARALLAX_Y to 0,
                NevisConfig.KEY_AT_CLOSE_TO_X to if (classic) 100 else 105,
                NevisConfig.KEY_AT_CLOSE_TO_Y to if (classic) 0 else 20,
                NevisConfig.KEY_AT_CLOSE_SCALE to 100,
                NevisConfig.KEY_AT_CLOSE_PARALLAX_SCALE to if (classic) 100 else 85,
                NevisConfig.KEY_AT_CLOSE_PARALLAX_X to if (classic) -25 else -10,
                NevisConfig.KEY_AT_CLOSE_PARALLAX_Y to 0,
                NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X1 to bx1,
                NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y1 to by1,
                NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_X2 to bx2,
                NevisConfig.KEY_AT_OPEN_MAIN_BEZIER_Y2 to by2,
                NevisConfig.KEY_AT_OPEN_MAIN_DURATION to cdur,
                NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X1 to bx1,
                NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y1 to by1,
                NevisConfig.KEY_AT_OPEN_PAR_BEZIER_X2 to bx2,
                NevisConfig.KEY_AT_OPEN_PAR_BEZIER_Y2 to by2,
                NevisConfig.KEY_AT_OPEN_PAR_DURATION to cdur,
                NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X1 to bx1,
                NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y1 to by1,
                NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_X2 to bx2,
                NevisConfig.KEY_AT_CLOSE_MAIN_BEZIER_Y2 to by2,
                NevisConfig.KEY_AT_CLOSE_MAIN_DURATION to cdur,
                NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X1 to bx1,
                NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y1 to by1,
                NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_X2 to bx2,
                NevisConfig.KEY_AT_CLOSE_PAR_BEZIER_Y2 to by2,
                NevisConfig.KEY_AT_CLOSE_PAR_DURATION to cdur,
                // 淡变倍率（1~100，100=1.00x）：实际时长=对应段曲线总时长×倍率。
                NevisConfig.KEY_AT_OPEN_MAIN_FADE to 67,
                NevisConfig.KEY_AT_OPEN_FADE to 67,
                NevisConfig.KEY_AT_CLOSE_MAIN_FADE to 67,
                NevisConfig.KEY_AT_CLOSE_FADE to 67,
                // 淡变端点不透明度：前景不淡变(100)，下层 open 落点=50 / close 起点=50（原 scrim 观感由下层 alpha 表达）。
                NevisConfig.KEY_AT_OPEN_MAIN_ALPHA_FROM to 100,
                NevisConfig.KEY_AT_OPEN_PAR_ALPHA_TO to 50,
                NevisConfig.KEY_AT_CLOSE_MAIN_ALPHA_TO to 100,
                NevisConfig.KEY_AT_CLOSE_PAR_ALPHA_FROM to 50,
                // 旋转 + 锚点：经典不旋转；「旋转插入」前景进入/退出各 +15°，中心锚点（0=中心）。
                NevisConfig.KEY_AT_OPEN_MAIN_ROTATE to if (classic) 0 else 15,
                NevisConfig.KEY_AT_OPEN_MAIN_PIVOT_X to 0,
                NevisConfig.KEY_AT_OPEN_MAIN_PIVOT_Y to 0,
                NevisConfig.KEY_AT_OPEN_PAR_ROTATE to 0,
                NevisConfig.KEY_AT_OPEN_PAR_PIVOT_X to 0,
                NevisConfig.KEY_AT_OPEN_PAR_PIVOT_Y to 0,
                NevisConfig.KEY_AT_CLOSE_MAIN_ROTATE to if (classic) 0 else 15,
                NevisConfig.KEY_AT_CLOSE_MAIN_PIVOT_X to 0,
                NevisConfig.KEY_AT_CLOSE_MAIN_PIVOT_Y to 0,
                NevisConfig.KEY_AT_CLOSE_PAR_ROTATE to 0,
                NevisConfig.KEY_AT_CLOSE_PAR_PIVOT_X to 0,
                NevisConfig.KEY_AT_CLOSE_PAR_PIVOT_Y to 0,
            ) + FineCurve.presetNeutralValues("at_open_main", cdur) +
                FineCurve.presetNeutralValues("at_open_par", cdur) +
                FineCurve.presetNeutralValues("at_close_main", cdur) +
                FineCurve.presetNeutralValues("at_close_par", cdur)
        }
        /**
         * 预设模板的完整数值表（键 → 值），供草稿层 [DraftStore.setAll] 复用，
         * 与 [applyTtPreset] 的写入语义保持单一数据源。
         * - index=0「景深」（来自 0.4.76 导出模板）：前景整屏滑入(+100%)并缩到 75%、下层视差 -100% 亦缩到 75%、
         *   全部不淡变、无旋转、快起贝塞尔(5,70,10,100)/450ms，前后景同时缩小形成纵深感。
         * - index=1「平移」：前景整屏滑入(+100%)/下层视差 -100%/全部 100% 不缩放不淡变、无旋转、
         *   快起贝塞尔(5,70,10,100)/450ms。hook 两档均直接套用数值。
         * 预设索引本身由调用方单独 set（草稿页会一并应用）。
         */
        fun ttPresetValues(index: Int): Map<String, Int> {
            val depth = index == 0
            // 两套预设曲线一致：快起(5,70,10,100)/450ms。
            val bx1 = 5
            val by1 = 70
            val bx2 = 10
            val by2 = 100
            val cdur = 450
            return mapOf(
                // 位移（%屏宽高）：两档前景整屏滑入 100、视差 -100；景深=前后景均缩到 75%，平移=不缩放(100)。
                NevisConfig.KEY_TT_OPEN_FROM_X to 100,
                NevisConfig.KEY_TT_OPEN_FROM_Y to 0,
                NevisConfig.KEY_TT_OPEN_SCALE to if (depth) 75 else 100,
                NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE to if (depth) 75 else 100,
                NevisConfig.KEY_TT_OPEN_PARALLAX_X to -100,
                NevisConfig.KEY_TT_OPEN_PARALLAX_Y to 0,
                NevisConfig.KEY_TT_CLOSE_TO_X to 100,
                NevisConfig.KEY_TT_CLOSE_TO_Y to 0,
                NevisConfig.KEY_TT_CLOSE_SCALE to if (depth) 75 else 100,
                NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE to if (depth) 75 else 100,
                NevisConfig.KEY_TT_CLOSE_PARALLAX_X to -100,
                NevisConfig.KEY_TT_CLOSE_PARALLAX_Y to 0,
                NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1 to bx1,
                NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1 to by1,
                NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2 to bx2,
                NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2 to by2,
                NevisConfig.KEY_TT_OPEN_MAIN_DURATION to cdur,
                NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1 to bx1,
                NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1 to by1,
                NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2 to bx2,
                NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2 to by2,
                NevisConfig.KEY_TT_OPEN_PAR_DURATION to cdur,
                NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1 to bx1,
                NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1 to by1,
                NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2 to bx2,
                NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2 to by2,
                NevisConfig.KEY_TT_CLOSE_MAIN_DURATION to cdur,
                NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1 to bx1,
                NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1 to by1,
                NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2 to bx2,
                NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2 to by2,
                NevisConfig.KEY_TT_CLOSE_PAR_DURATION to cdur,
                // 淡变倍率（1~100，100=1.00x）：实际时长=对应段曲线总时长×倍率。两档统一 67≈原 300/450ms。
                NevisConfig.KEY_TT_OPEN_MAIN_FADE to 67,
                NevisConfig.KEY_TT_OPEN_FADE to 67,
                NevisConfig.KEY_TT_CLOSE_MAIN_FADE to 67,
                NevisConfig.KEY_TT_CLOSE_FADE to 67,
                // 淡变端点不透明度：两档均全部不淡变（前景/下层 open、close 全 100）。
                //   景深靠前后景同时缩小表达纵深、平移靠纯位移，二者都不引入淡变。
                NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM to 100,
                NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO to 100,
                NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO to 100,
                NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM to 100,
                // 旋转 + 锚点：两套预设均为 0°、中心锚点（旋转为可选增强项，默认不旋转）。
                NevisConfig.KEY_TT_OPEN_MAIN_ROTATE to 0,
                NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X to 0,
                NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y to 0,
                NevisConfig.KEY_TT_OPEN_PAR_ROTATE to 0,
                NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X to 0,
                NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y to 0,
                NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE to 0,
                NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X to 0,
                NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y to 0,
                NevisConfig.KEY_TT_CLOSE_PAR_ROTATE to 0,
                NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X to 0,
                NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y to 0,
            ) + FineCurve.presetNeutralValues("tt_open_main", cdur) +
                FineCurve.presetNeutralValues("tt_open_par", cdur) +
                FineCurve.presetNeutralValues("tt_close_main", cdur) +
                FineCurve.presetNeutralValues("tt_close_par", cdur)
        }

        /**
         * 旋转动画预设数值表（键 → 值），与 hook 侧读取的 ra_ 键一一对应。
         * - index=0「大风车」（默认槽位，原「系统默认」；数值对齐 0.4.75 导出模板）：4 段绕卡片右侧中部
         *   (pivotX=110%, pivotY=0%) 旋转 90°/180°，起点不透明度 0→1，曲线 (5,50)→(20,100)，
         *   时长 90 段 500ms / 180 段 600ms；不位移、不缩放。hook 不再放行原生，直接套用本组数值。
         * - index=1「缩放」（来自 0.4.76 导出模板）：4 段均在中心(0,0)锚点，起点缩到 30%、基本不旋转
         *   （仅 s180x=50°），曲线 (5,50)→(20,100)，时长 90 段 500ms / 180 段 600ms。
         *   手改任一数值即切「自定义」。
         */
        fun raPresetValues(index: Int): Map<String, Int> {
            val windmill = index == 0
            return mapOf(
                NevisConfig.KEY_RA_S90E_FROM_X to 0,
                NevisConfig.KEY_RA_S90E_FROM_Y to 0,
                NevisConfig.KEY_RA_S90E_SCALE to if (windmill) 100 else 30,
                NevisConfig.KEY_RA_S90E_ROTATE to if (windmill) 90 else 0,
                NevisConfig.KEY_RA_S90E_ALPHA to 0,
                NevisConfig.KEY_RA_S90E_FADE to if (windmill) 100 else 30,
                NevisConfig.KEY_RA_S90E_BX1 to 5,
                NevisConfig.KEY_RA_S90E_BY1 to 50,
                NevisConfig.KEY_RA_S90E_BX2 to 20,
                NevisConfig.KEY_RA_S90E_BY2 to 100,
                NevisConfig.KEY_RA_S90E_DUR to 500,
                NevisConfig.KEY_RA_S90X_FROM_X to 0,
                NevisConfig.KEY_RA_S90X_FROM_Y to 0,
                NevisConfig.KEY_RA_S90X_SCALE to if (windmill) 100 else 30,
                NevisConfig.KEY_RA_S90X_ROTATE to if (windmill) 90 else 0,
                NevisConfig.KEY_RA_S90X_ALPHA to 0,
                NevisConfig.KEY_RA_S90X_FADE to if (windmill) 100 else 10,
                NevisConfig.KEY_RA_S90X_BX1 to 5,
                NevisConfig.KEY_RA_S90X_BY1 to 50,
                NevisConfig.KEY_RA_S90X_BX2 to 20,
                NevisConfig.KEY_RA_S90X_BY2 to 100,
                NevisConfig.KEY_RA_S90X_DUR to 500,
                NevisConfig.KEY_RA_S180E_FROM_X to 0,
                NevisConfig.KEY_RA_S180E_FROM_Y to 0,
                NevisConfig.KEY_RA_S180E_SCALE to if (windmill) 100 else 30,
                NevisConfig.KEY_RA_S180E_ROTATE to if (windmill) 180 else 0,
                NevisConfig.KEY_RA_S180E_ALPHA to 0,
                NevisConfig.KEY_RA_S180E_FADE to if (windmill) 100 else 30,
                NevisConfig.KEY_RA_S180E_BX1 to 5,
                NevisConfig.KEY_RA_S180E_BY1 to 50,
                NevisConfig.KEY_RA_S180E_BX2 to 20,
                NevisConfig.KEY_RA_S180E_BY2 to 100,
                NevisConfig.KEY_RA_S180E_DUR to 600,
                NevisConfig.KEY_RA_S180X_FROM_X to 0,
                NevisConfig.KEY_RA_S180X_FROM_Y to 0,
                NevisConfig.KEY_RA_S180X_SCALE to if (windmill) 100 else 30,
                NevisConfig.KEY_RA_S180X_ROTATE to if (windmill) 180 else 50,
                NevisConfig.KEY_RA_S180X_ALPHA to 0,
                NevisConfig.KEY_RA_S180X_FADE to if (windmill) 100 else 10,
                NevisConfig.KEY_RA_S180X_BX1 to 5,
                NevisConfig.KEY_RA_S180X_BY1 to 50,
                NevisConfig.KEY_RA_S180X_BX2 to 20,
                NevisConfig.KEY_RA_S180X_BY2 to 100,
                NevisConfig.KEY_RA_S180X_DUR to 600,
                NevisConfig.KEY_RA_S90E_PIVOT_X to if (windmill) 110 else 0,
                NevisConfig.KEY_RA_S90E_PIVOT_Y to 0,
                NevisConfig.KEY_RA_S90X_PIVOT_X to if (windmill) 110 else 0,
                NevisConfig.KEY_RA_S90X_PIVOT_Y to 0,
                NevisConfig.KEY_RA_S180E_PIVOT_X to if (windmill) 110 else 0,
                NevisConfig.KEY_RA_S180E_PIVOT_Y to 0,
                NevisConfig.KEY_RA_S180X_PIVOT_X to if (windmill) 110 else 0,
                NevisConfig.KEY_RA_S180X_PIVOT_Y to 0,
            ) + FineCurve.presetNeutralValues("ra_s90e", 500) +
                FineCurve.presetNeutralValues("ra_s90x", 500) +
                FineCurve.presetNeutralValues("ra_s180e", 600) +
                FineCurve.presetNeutralValues("ra_s180x", 600)
        }

        /**
         * 亮屏解锁进入应用界面动画预设数值表（键 → 值），与 hook 侧读取的 su_ 键一一对应。
         * 单段动画：只调起点，落点固定系统原生 (0,0,100%,0°,100%)。
         * - index=0「MIUI」（来自 0.4.76 导出模板，hook 直接套用）：窗口从中心偏小的 85% 放大到 100%，
         *   起点不透明（alpha=100/fade=100），不位移不旋转，曲线 (5,50)→(10,100)，时长 400ms。
         * - index=1「旋转落下」（来自 0.4.75 导出模板）：窗口从 200% 缩放并旋转 +30° 落到原生，
         *   起点半透明（alpha=50/fade=15），曲线 (5,50)→(10,100)，时长 400ms。hook 两档均直接套用。
         *   手改任一数值即切「自定义」。
         */
        fun suPresetValues(index: Int): Map<String, Int> {
            val miuiZoom = index == 0
            return mapOf(
                NevisConfig.KEY_SU_FROM_X to 0,
                NevisConfig.KEY_SU_FROM_Y to 0,
                NevisConfig.KEY_SU_SCALE to if (miuiZoom) 85 else 200,
                NevisConfig.KEY_SU_ROTATE to if (miuiZoom) 0 else 30,
                NevisConfig.KEY_SU_PIVOT_X to 0,
                NevisConfig.KEY_SU_PIVOT_Y to 0,
                NevisConfig.KEY_SU_ALPHA to if (miuiZoom) 100 else 50,
                NevisConfig.KEY_SU_FADE to if (miuiZoom) 100 else 15,
                NevisConfig.KEY_SU_BX1 to 5,
                NevisConfig.KEY_SU_BY1 to 50,
                NevisConfig.KEY_SU_BX2 to 10,
                NevisConfig.KEY_SU_BY2 to 100,
                NevisConfig.KEY_SU_DUR to 400,
            ) + FineCurve.presetNeutralValues("su", 400)
        }

        /**
         * 息屏解锁进入应用界面动画预设数值表（键 → 值），与 hook 侧读取的 so_ 键一一对应。
         * 单段动画：只调起点，落点固定系统原生 (0,0,100%,0°,100%)。
         * - index=0「MIUI」（来自 0.4.76 导出模板，hook 直接套用）：窗口从中心偏小的 85% 放大到 100%，
         *   起点不透明（alpha=100/fade=100），不位移不旋转，曲线 (5,50)→(10,100)，时长 400ms。
         * - index=1「旋转落下」（来自 0.4.75 导出模板）：窗口从 200% 缩放并旋转 +30° 落到原生，
         *   起点半透明（alpha=50/fade=15），曲线 (5,50)→(10,100)，时长 400ms。hook 两档均直接套用。
         *   手改任一数值即切「自定义」。
         */
        fun soPresetValues(index: Int): Map<String, Int> {
            val miuiZoom = index == 0
            return mapOf(
                NevisConfig.KEY_SO_FROM_X to 0,
                NevisConfig.KEY_SO_FROM_Y to 0,
                NevisConfig.KEY_SO_SCALE to if (miuiZoom) 85 else 200,
                NevisConfig.KEY_SO_ROTATE to if (miuiZoom) 0 else 30,
                NevisConfig.KEY_SO_PIVOT_X to 0,
                NevisConfig.KEY_SO_PIVOT_Y to 0,
                NevisConfig.KEY_SO_ALPHA to if (miuiZoom) 100 else 50,
                NevisConfig.KEY_SO_FADE to if (miuiZoom) 100 else 15,
                NevisConfig.KEY_SO_BX1 to 5,
                NevisConfig.KEY_SO_BY1 to 50,
                NevisConfig.KEY_SO_BX2 to 10,
                NevisConfig.KEY_SO_BY2 to 100,
                NevisConfig.KEY_SO_DUR to 400,
            ) + FineCurve.presetNeutralValues("so", 400)
        }
    }
}

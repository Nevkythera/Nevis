package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.PaletteStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.ThemeColorPreset
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.ThemeColorSpec
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.dynamicColorScheme
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RomMonetBridge
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.COUIThemeColors
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.Colors
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Nevis 应用主题 —— Material 3 Expressive (MD3E)，配色走 vendored material-kolor。
 *
 * ## ★ 与 CSE 的关键差异：种子色来源
 *
 * CSE 直接写死：
 * ```
 * val seed = Color(context.getColor(android.R.color.system_accent1_500))
 * ```
 * 这在 Android 12+ 没问题，但在**目标 ROM（OnyxUI / Android 11）上会直接抛异常** ——
 * `system_accent1_*` 是 A12 才加入的资源，A11 的 framework 里没有。
 *
 * 本模块改走 [RomMonetBridge.resolveSeed]：
 *  - 优先读 **ROM 移植取色器**写下的种子色（Settings 覆盖包 / 动态色资源 / 静态 accent）；
 *  - 读不到才用应用内壁纸取色；
 *  - 终态兜底 [NevisConfig.DEFAULT_SEED]。
 *
 * ## ★ SPEC_2026 没有丢
 *
 * 换的只是"种子色从哪来"，**生成规范**仍由 `colorSpec` 决定、默认 SPEC_2026：
 * `dynamicColorScheme(..., colorSpec = ThemeColorSpec.SPEC_2026)`。
 * 两者正交 —— 不管种子取自 ROM 还是壁纸，出来的都是同一套 2026 规范配色。
 *
 * @param darkTheme 是否深色。由调用方按 `themeMode`（跟随系统/浅/深）算好后传入。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NevisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    config: ConfigStore,
    content: @Composable () -> Unit
) {
    val seedResult = rememberSeedResult(config)
    val dynamic = config.dynamicColor.value
    val styleIndex = config.paletteStyle.value
    val specIndex = config.colorSpec.value
    val amoled = config.forceAmoled.value

    // 双主题：0=M3E（现有完整保留），1=COUI 17（对齐 NevaX）。
    val isCoui = config.uiTheme.value == NevisConfig.UI_THEME_COUI

    // ── 主题色预设（搬自 NevaX，与调色风格/色规范正交）──
    val preset = ThemeColorPreset.resolve(config.themeColorPreset.value)
    // COUI蓝在 M3E 下不可见 → **仅运行时降级为「跟随系统」**（不改配置、切回 COUI 自动恢复）。
    // 固定种子预设在两种主题下都走现有 material-kolor；COUI蓝只在 COUI 主题下走官方固定色板。
    val effectivePreset = if (!isCoui && preset == ThemeColorPreset.CouiBlue) {
        ThemeColorPreset.FollowSystem
    } else {
        preset
    }
    val presetSeedHex = effectivePreset.seedHex
    // 选了具体莫奈色预设 → 强制开启动态配色（否则选色无效果）；跟随系统仍尊重 dynamic 开关。
    val effectiveDynamic = dynamic || presetSeedHex != null
    val schemeSeed = presetSeedHex?.let { Color(it) } ?: Color(seedResult.seed)

    // MD3 配色：作为两种主题的共同输入（COUI蓝在 COUI 分支改用官方固定色板，不消费它）。
    val md3Scheme = remember(schemeSeed, darkTheme, effectiveDynamic, styleIndex, specIndex, amoled) {
        if (!effectiveDynamic) {
            if (darkTheme) null else expressiveLightColorScheme()
        } else {
            dynamicColorScheme(
                keyColor = schemeSeed,
                isDark = darkTheme,
                style = PaletteStyle.entries.getOrElse(styleIndex) { PaletteStyle.TonalSpot },
                contrastLevel = 0.0,
                colorSpec = ThemeColorSpec.entries.getOrElse(specIndex) { ThemeColorSpec.SPEC_2026 },
            ).let { scheme ->
                if (amoled && darkTheme) amoled(scheme) else scheme
            }
        }
    }

    // ★ 深色模式 ripple 改浅色：保证两种主题下涟漪都可辨。
    val rippleColor = if (darkTheme) Color.White else Color.Black
    CompositionLocalProvider(
        LocalRippleConfiguration provides RippleConfiguration(color = rippleColor)
    ) {
        if (!isCoui) {
            // ---- 主题 A：Material 3 Expressive（原样保留）----
            // ★ 外层安全基线 COUITheme：让 M3E 页面内复用的 COUI 组件（如 in-place 搜索栏
            //   TopAppBarSearchBar）能取到色板，避免走 COUI 默认值。绝进 MonetSystem 动态分支
            //   （依赖旧 material-kolor，NoClassDefFoundError），固定 System + isDark 安全。
            COUITheme(
                controller = ThemeController(
                    colorSchemeMode = ColorSchemeMode.System,
                    isDark = darkTheme,
                )
            ) {
                val baseCoui = COUITheme.colorScheme
                // 用 M3E 的 md3Scheme 映射出 COUI 色板 → 搜索栏取色跟随 M3E 主题色预设/深浅。
                val searchCouiColors = md3Scheme?.toCouiColors(darkTheme) ?: baseCoui
                COUITheme(colors = searchCouiColors) {
                    MaterialExpressiveTheme(
                        colorScheme = md3Scheme,
                        motionScheme = MotionScheme.expressive()
                    ) {
                        // 把最终生效的 Activity 背景色写入进程级镜像，供主题外的宿主读取。
                        // @Composable 的 colorScheme 必须先在外层读成普通值，再交给 SideEffect。
                        val m3eActivityBg = MaterialTheme.colorScheme.background
                        val m3eToastContainer = MaterialTheme.colorScheme.primaryContainer
                        val m3eToastOnContainer = MaterialTheme.colorScheme.onPrimaryContainer
                        val m3eToastBody = MaterialTheme.typography.bodyMedium
                        SideEffect {
                            ThemeBackgroundRuntime.update(m3eActivityBg)
                            NoticeThemeRuntime.updateM3(m3eToastContainer, m3eToastOnContainer, m3eToastBody)
                        }
                        CompositionLocalProvider(LocalAppUiStyle provides AppUiStyle.M3E) {
                            NevisThemeContent(content)
                        }
                    }
                }
            }
        } else {
            // ---- 主题 B：COUI 17（ColorOS 风格，与 NevaX 同源）----
            // 外层安全基线 controller 永远 System，绝不进 COUI MonetSystem 分支
            // （那条路径依赖旧 material-kolor，运行时会 NoClassDefFoundError）。
            // COUI蓝：controller 带 themeColor=COUIThemeColors.Blue，走 withThemeColor 固定色板
            //   （仅 System/Light/Dark 模式生效，安全），得到 NevaX 同款官方 COUI 蓝。
            // isDark 显式传 Nevis 算出的 darkTheme，确保强制深/浅色时 COUI蓝也跟随配置。
            val controller = remember(effectivePreset, darkTheme) {
                if (effectivePreset == ThemeColorPreset.CouiBlue) {
                    ThemeController(
                        colorSchemeMode = ColorSchemeMode.System,
                        themeColor = COUIThemeColors.Blue,
                        isDark = darkTheme,
                    )
                } else {
                    ThemeController(colorSchemeMode = ColorSchemeMode.System, isDark = darkTheme)
                }
            }
            COUITheme(controller = controller) {
                // 安全基线色板（composable 上下文取值，供 MD3 scheme 缺失时兜底）。
                // COUI蓝时它就是官方蓝板，直接用；其余预设才用 Nevis 种子色映射覆盖。
                val baseCoui = COUITheme.colorScheme
                val couiColors = remember(md3Scheme, darkTheme, baseCoui, effectivePreset) {
                    if (effectivePreset == ThemeColorPreset.CouiBlue) {
                        baseCoui
                    } else {
                        md3Scheme?.toCouiColors(darkTheme) ?: baseCoui
                    }
                }
                COUITheme(colors = couiColors) {
                    // 把当前 COUI 色板写入通知镜像，供顶层 Snackbar overlay 取色。
                    SideEffect { NoticeThemeRuntime.updateCoui(couiColors) }
                    // COUI 色板再桥接回 MD3，喂给现有 widget，自动呈现 ColorOS 配色。
                    val bridged = couiBridgedColorScheme()
                    // ★ COUI 原生按压反馈（COUIIndication 状态层）。COUITheme 已把
                    //   LocalIndication 设为它；但内层 MaterialExpressiveTheme 内部的
                    //   MaterialTheme 会把 LocalIndication 覆盖成 MD3 ripple。此处在进入
                    //   MaterialExpressiveTheme 之前先把 COUI 的原生 indication 取出来，
                    //   出来后按开关决定最终用哪一个 —— 默认关闭=COUI 原生，开启=MD3 ripple。
                    val couiIndication = LocalIndication.current
                    CompositionLocalProvider(LocalAppUiStyle provides AppUiStyle.COUI) {
                        MaterialExpressiveTheme(
                            colorScheme = bridged,
                            motionScheme = MotionScheme.expressive()
                        ) {
                            // COUI 桥接后的 background（= c.background）写入镜像，供主题外宿主读取。
                            val couiActivityBg = MaterialTheme.colorScheme.background
                            // ★ COUI 下 toast 直接复用 M3eToastOverlay（官方 Snackbar 在手表屏
                            //   触摸/位置有问题）。取色走 m3 镜像，且必须与 COUI 返回顶部 FAB
                            //   完全同一套官方配对色 primary/onPrimary：
                            //   - 旧实现用 primaryContainer/onPrimaryContainer，但 bridged 的
                            //     primaryContainer=c.containerTheme（深浅都是亮蓝）、
                            //     onPrimaryContainer=c.labelPrimary（浅黑深白）——深色模式下
                            //     就成了「白字 + 亮蓝底」撞色，可读性低。
                            //   - 改用 primary/onPrimary（= c.primary/c.onPrimary，蓝底白字），
                            //     深浅模式都保持配对，返回顶部 FAB 已验证可行。
                            val couiToastContainer = MaterialTheme.colorScheme.primary
                            val couiToastOnContainer = MaterialTheme.colorScheme.onPrimary
                            val couiToastBody = MaterialTheme.typography.bodyMedium
                            SideEffect {
                                ThemeBackgroundRuntime.update(couiActivityBg)
                                NoticeThemeRuntime.updateM3(couiToastContainer, couiToastOnContainer, couiToastBody)
                            }
                            // 此时 LocalIndication 已被 MaterialTheme 换成 MD3 ripple。
                            val md3Indication = LocalIndication.current
                            val pressIndication =
                                if (config.couiMdRipple.value) md3Indication else couiIndication
                            CompositionLocalProvider(LocalIndication provides pressIndication) {
                                // COUI 官方 OverlayDropdownPopup 的宿主：COUI Scaffold 自带
                                // COUIPopupHost，popup host 作为内容兄弟节点采样 backdrop，
                                // 得到 ColorOS 17 下拉/对话框的背板模糊与材质描边。
                                NevisCouiOverlayHost(content)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * COUI 主题的 overlay 宿主（对齐 NevaX）——仅供 COUI 分支使用。
 *
 * ## 返回消费（关键）
 *
 * COUI 的 `OverlayDialog` / `OverlayInputDialog` / `OverlayDropdownPopup` 内部都注册
 * `NavigationBackHandler`。它的 `LocalNavigationEventDispatcherOwner` **必须沿用 Activity
 * 宿主 dispatcher**（ComponentActivity 经 activity 1.13 自动提供），才能与页面导航
 * [RootNavDisplay] 的 back handler 注册在同一条链上——dialog 后注册、优先消费：按一次返回
 * 只关 dialog，不会穿透到导航栈把页面一起弹掉。
 *
 * 切勿在这里用 `rememberNavigationEventDispatcherOwner(parent = null)` 创建游离 owner：
 * 那样 dialog 的 handler 挂在与宿主断开的 dispatcher 上，收不到系统返回，导致「返回时 dialog
 * 与页面一起消失」。也不能用 `parent = LocalNavigationEventDispatcherOwner.current` 建子
 * dispatcher——子 dispatcher 收不到父级的事件分发。NevaX 不创建任何 owner，正是此因。
 *
 * ## 材质模糊 / 位置
 *
 * 外层用 COUI `Scaffold`（提供 popup/dialog state host，`renderInRootScaffold=true` 的对话框
 * 落在这里、全屏覆盖），内容整体录制为 overlay backdrop，popup host 作为兄弟节点采样它。
 * Android 11 无 runtime shader 时 backdrop 为 null，[couiPopupMaterialBlurProvider] 返回 null，
 * COUI 对话框自动降级为不透明实色——安全。
 */
@Composable
private fun NevisCouiOverlayHost(content: @Composable () -> Unit) {
    val overlayBackdrop = rememberCouiPageBackdrop(COUITheme.colorScheme.backgroundWithCard)
    val overlayBlur = remember(overlayBackdrop) {
        couiPopupMaterialBlurProvider(overlayBackdrop)
    }
    io.github.suqi8.coui.kmp.basic.Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .couiLayerBackdrop(overlayBackdrop)
        ) {
            CompositionLocalProvider(
                LocalPopupMaterialBlur provides overlayBlur,
                LocalCouiOverlayBackdrop provides overlayBackdrop,
            ) {
                NevisThemeContent(content)
            }
        }
    }
}

/** 两种主题共用的内容壳。通知 overlay 已移到 MainActivity 顶层全局挂载（单份）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NevisThemeContent(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
    }
}

/**
 * AMOLED 处理：把 surface 系角色全部压到纯黑。
 *
 * 只改容器类角色（`surface*` / `background`），`on*` 与 primary 系不动 ——
 * 内容色保持不变才不会破坏对比度。
 */
private fun amoled(scheme: ColorScheme): ColorScheme = scheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color.Black,
    surfaceBright = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerHigh = Color.Black,
    surfaceContainerHighest = Color.Black,
)

/**
 * 解析当前种子色（**在 IO 线程**读 Settings / 壁纸，避免卡首帧）。
 *
 * ## ★ 跨 Activity 缓存（修复「每次打开 Activity 都闪一下默认蓝」）
 *
 * 旧实现用 `remember { mutableStateOf(DEFAULT_SEED) }`：**按组合（按 Activity）作用域**。
 * 每个新 Activity 首帧都用 [NevisConfig.DEFAULT_SEED] 渲染，等 [LaunchedEffect] 异步
 * 解析出真实种子色再重组 → 每次打开 Activity 都闪一下别的颜色。
 *
 * 现改为：解析结果写入应用级、跨 Activity 共享的 [NevisSeedCache]，首帧即读已解析好的
 * 种子色；[NevisApp] 还会在 `onCreate` 里预取一次，使冷启动首帧也已是正确配色。
 */
@Composable
fun rememberSeedResult(config: ConfigStore): RomMonetBridge.SeedResult {
    val context = LocalContext.current
    val source = config.seedSource.value
    val custom = config.customSeed.value

    LaunchedEffect(source, custom) {
        val r = withContext(Dispatchers.IO) {
            RomMonetBridge.resolveSeed(context, source, custom)
        }
        // 写回主线程，保证 Compose 快照正确触发重组（LaunchedEffect 默认在主线程续跑）
        NevisSeedCache.update(r)
    }

    // 读全局缓存：跨 Activity 复用，消除重复取色造成的默认蓝闪烁
    return NevisSeedCache.seedResult.value
}

/**
 * 种子色全局缓存（应用级、跨 Activity 共享）。
 *
 * 取色（[RomMonetBridge.resolveSeed]）走 IO 且有延迟，若每个 Activity 各自 `remember`
 * 首帧都会先用 [NevisConfig.DEFAULT_SEED] 渲染再重组 → 每次打开 Activity 都闪一下
 * 默认蓝。把解析结果集中到这里，首帧即用正确配色；[NevisApp] 预取进一步消除冷启动闪烁。
 */
internal object NevisSeedCache {
    private val _seedResult = mutableStateOf(
        RomMonetBridge.SeedResult(NevisConfig.DEFAULT_SEED, RomMonetBridge.SeedOrigin.DEFAULT)
    )

    /** 当前种子色（Compose 可观察）。 */
    val seedResult: State<RomMonetBridge.SeedResult> get() = _seedResult

    /** 是否已完成过一次解析（用于判断是否已有可用缓存）。 */
    var resolved: Boolean = false
        private set

    /** 写入解析结果，标记已解析。 */
    fun update(result: RomMonetBridge.SeedResult) {
        resolved = true
        _seedResult.value = result
    }
}

/**
 * 当前生效的 **Activity 背景色**（进程级镜像，跟随主题色预设 / 深浅 / COUI↔M3E）。
 *
 * 为什么需要进程级镜像：[ThemeSwitchDepthHost] 位于 MainActivity 的 setContent 顶层、
 * 在各页面自己的 [NevisTheme] **之外**，此处 MaterialTheme / COUITheme 均未注入，
 * 直接读 `colorScheme.background` 只会拿到固定默认值、不跟随主题色。由 [NevisTheme]
 * 在注入真实主题后写入本镜像，宿主与页面外布局再读它，即得到与 Activity 内容同源的背景色。
 *
 * 注：COUI 下写入的是桥接后的 `background`（对应 `c.background`），而非页面底色的
 * `surfaceContainer`（`c.backgroundWithCard`，即"中心色"）—— 两者不同，不能用错。
 */
internal object ThemeBackgroundRuntime {
    private val _background = mutableStateOf(Color(0xFFFFFBFE))
    val background: State<Color> get() = _background
    fun update(color: Color) { _background.value = color }
}

/**
 * 全局通知（toast / snackbar）主题镜像 —— 进程级，供主题外的顶层 overlay 读取。
 *
 * 单 Activity 下通知 overlay 挂在 MainActivity 顶层（各页面 NevisTheme 之外），拿不到
 * MaterialTheme / COUITheme 的 Local。由 [NevisTheme] 在注入真实主题后写入本镜像：
 * - M3E：写 primaryContainer / onPrimaryContainer / bodyMedium；
 * - COUI：写 bridged 的 primary / onPrimary（= COUI 官方配对色 c.primary/c.onPrimary，
 *   与返回顶部 FAB 一致，蓝底白字，深浅模式均配对可读）、bodyMedium。
 *
 * 两种主题统一走 [M3eToastOverlay]（COUI 官方 Snackbar 在手表屏触摸/位置有问题，已弃用），
 * 故 toast 取色只需 m3 镜像。COUI 色板字段 [couiColors] / [isCoui] 为历史遗留，保留兼容。
 */
internal object NoticeThemeRuntime {
    private val _isCoui = mutableStateOf(false)
    val isCoui: State<Boolean> get() = _isCoui

    private val _couiColors = mutableStateOf<Colors?>(null)
    val couiColors: State<Colors?> get() = _couiColors

    private val _m3Container = mutableStateOf(Color(0xFFEADDFF))
    val m3Container: State<Color> get() = _m3Container
    private val _m3OnContainer = mutableStateOf(Color(0xFF21005D))
    val m3OnContainer: State<Color> get() = _m3OnContainer
    private val _m3Body = mutableStateOf<androidx.compose.ui.text.TextStyle?>(null)
    val m3Body: State<androidx.compose.ui.text.TextStyle?> get() = _m3Body

    /** M3E 分支注入主题后调用。 */
    fun updateM3(container: Color, onContainer: Color, body: androidx.compose.ui.text.TextStyle) {
        _isCoui.value = false
        _m3Container.value = container
        _m3OnContainer.value = onContainer
        _m3Body.value = body
    }

    /** COUI 分支注入主题后调用。 */
    fun updateCoui(colors: Colors) {
        _isCoui.value = true
        _couiColors.value = colors
    }
}

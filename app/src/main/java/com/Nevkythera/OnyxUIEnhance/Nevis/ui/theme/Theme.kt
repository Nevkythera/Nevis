package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.PaletteStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.ThemeColorSpec
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.dynamicColorScheme
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RomMonetBridge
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
 * 这在 Android 12+ 没问题，但在**目标 ROM（crDroid / Android 11）上会直接抛异常** ——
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

    val colorScheme = remember(seedResult, darkTheme, dynamic, styleIndex, specIndex, amoled) {
        if (!dynamic) {
            // 关闭动态配色：浅色用 Expressive 基线；深色交给框架默认（传 null）。
            if (darkTheme) null else expressiveLightColorScheme()
        } else {
            dynamicColorScheme(
                keyColor = Color(seedResult.seed),
                isDark = darkTheme,
                style = PaletteStyle.entries.getOrElse(styleIndex) { PaletteStyle.TonalSpot },
                contrastLevel = 0.0,
                colorSpec = ThemeColorSpec.entries.getOrElse(specIndex) { ThemeColorSpec.SPEC_2026 },
            ).let { scheme ->
                // AMOLED：把 surface 系角色压到纯黑（on* 角色不动，可读性不受影响）。
                if (amoled && darkTheme) amoled(scheme) else scheme
            }
        }
    }

    // ★ 深色模式 ripple 改浅色：
    //   Material3 默认 ripple 跟随内容色（onSurface 等），在深色背景下本应偏亮，
    //   但 M3E 主题实测被染成偏暗 → 深色模式下点击按钮的涟漪几乎看不见。
    //   这里显式覆写 RippleConfiguration：深色模式用白色（浅）、浅色模式用黑色（深），
    //   保证两种模式下涟漪都清晰可辨。
    val rippleColor = if (darkTheme) Color.White else Color.Black
    CompositionLocalProvider(
        LocalRippleConfiguration provides RippleConfiguration(color = rippleColor)
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive()
        ) {
            Box(Modifier.fillMaxSize()) {
                content()
                // ★ 全局 M3E 通知 overlay：所有 toast 统一走 M3eToast → 底部堆叠列表，
                //   挂在内容之上（同 Box 层叠）。队列与计时在 M3eToast 全局单例中，
                //   overlay 只读共享状态 → 切 Activity 不重播。配色取 primaryContainer
                //   （莫奈种子色 + 浅/深模式，保留）；外观为独立圆角卡片 + 8dp 间距
                //   （退回 0.4.61 版，撤销连接样式）；入场从下往上位移+放大+回弹，
                //   多条从下往上叠加、可左右滑删除，增删用 animateItem 连贯补位。
                M3eToastOverlay()
            }
        }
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

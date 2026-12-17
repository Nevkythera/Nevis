package com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemTopRadius
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemBottomRadius
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.PendingScopesActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.DevDiagRuntime
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LauncherIconController
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.HookRepairConfirmDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.PaletteStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.ThemeColorSpec
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisBars
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.BarMetrics
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ChoiceWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.RestartMenu
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.M3eWizardFigures
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.m3eMorphStatusDecoration
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.m3eSeedTint
import com.Nevkythera.OnyxUIEnhance.Nevis.DeveloperOptionsActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.DeskClockActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.EasterEggActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.FrameworkActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.LauncherActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.SettingsActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.SystemUiActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisTheme
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberRebootRunner
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.rememberSeedResult
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RomMonetBridge
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RootManagerDetector
import com.Nevkythera.OnyxUIEnhance.Nevis.util.SystemUiRestarter
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.util.rememberAppIconPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// =====================================================================
// 页签
// =====================================================================

/**
 * 底栏三个页签。
 *
 * ★ 与 CSE 的差别：第二页由「设置」改名为「**功能**」—— 它装的是**模块内的
 *   功能开关与入口**，而应用自身的配置（语言 / 主题 / 取色 / 显示大小）全部
 *   收进「关于」页。语义上"功能 = 对被 hook 的进程做的事"，与"应用自身的
 *   显示偏好"彻底分开。
 */
private enum class Tab(
    @StringRes val labelRes: Int,
    val icon: Int,
    val focusIcon: Int
) {
    HOME(R.string.tab_home, R.drawable.home_outline, R.drawable.home_filled),
    FEATURE(R.string.tab_feature, R.drawable.settings_outline, R.drawable.settings_filled),
    ABOUT(R.string.tab_about, R.drawable.info_outline, R.drawable.info_filled),
}

private const val PAGE_HOME = 0
private const val PAGE_FEATURE = 1
private const val PAGE_ABOUT = 2

/**
 * 底栏切页定位曲线：复用「自定义跨Activity动画」新页整屏划入的曲线。
 * 来源 [com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ActivityTransitionAnimHooks] 的
 * `PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)`（OPEN/enter，卡片划入），
 * 这里用 Compose 的 [CubicBezierEasing] 做等价替换。
 */
private val SlideInEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

/** 底栏高度（与 NevisPage 的 bottomSpacer 对齐，防止最后一条卡片被盖住）。随布局模式开关动态取值。 */
@Composable private fun bottomBarHeight() = BarMetrics.bottomBarHeight

/**
 * 首页大标题入场是否已播放过（**进程级**，非 Compose 状态）。
 *
 * 仅在「应用每次启动后显示的首模块页」播放一次：先显示 "Dream goes on" 1 秒，
 * 再淡入淡出到 Nevis 模块名。进程存活期间（含首页↔其他页签来回切换）不再重播；
 * 下次冷启动（新进程）重新播放。用模块级 `var` 即可，所有页面同属一个进程。
 */
private var homeIntroPlayed = false

/** 首页大标题入场动画的第一段文案。 */
private const val HOME_INTRO_TITLE = "Dream goes on"

/**
 * 功能页大标题栏文案（★ 项目约定的固定字面量「Nevis绝招」，不随应用语言变化）。
 *
 * 只改本页 [NevisPage] 的大标题；底栏页签仍显示「功能 / Features」。
 * 与彩蛋页「碎碎念」一样是中文专名，硬编码、不进 strings 资源、不做翻译。
 */
private const val FEATURE_PAGE_TITLE = "Nevis绝招"

// ---- OnyxUI 版本校验（首页设备信息）----
/** 待校验的系统属性键。 */
private const val PROP_ONYXUI_VERSION = "ro.onyxui.detailed.version"
/** 本模块适配的 OnyxUI 最低版本（>= 此版本即兼容）。不含前导 'V'。 */
private const val MIN_ONYXUI_VERSION = "1.10.25.01"
// 「不再提示」偏好仓库名与两个键已迁到 DevDiagRuntime（供开发者选项撤销标记共用）。

/**
 * 把 OnyxUI 版本串规整成整数段列表。
 *
 * 输入可能带前导 'V'（如系统属性 "V1.10.25.01"），先去掉前导 'V' 及一切非数字前缀，
 * 再按 '.' 拆成每段的整数；空段按 0 处理。
 */
private fun normalizeOnyxVersion(raw: String): List<Int> {
    val digits = raw.trim().removePrefix("V").dropWhile { !it.isDigit() }
    return digits.split('.').map { it.toIntOrNull() ?: 0 }
}

/**
 * 比较两个 OnyxUI 版本号：按 '.' 分段，**逐段（从高位到低位）比较数值大小**，
 * 段数不等时缺的段视为 0。返回负数表示 a < b，0 表示相等，正数表示 a > b。
 *
 * 这正是设计要求的「数字从右往左分别比较大小」语义（例：
 * 1.9.9.22 < 1.10.25.01；1.9.16.61 < 1.10.25.01；1.10.25.02 > 1.10.25.01；
 * 2.00.53.1 > 1.10.25.01）。版本 >= [MIN_ONYXUI_VERSION] 即判定兼容。
 */
private fun compareOnyxVersion(a: String, b: String): Int {
    val la = normalizeOnyxVersion(a)
    val lb = normalizeOnyxVersion(b)
    val len = if (la.size >= lb.size) la.size else lb.size
    for (i in 0 until len) {
        val x = la.getOrElse(i) { 0 }
        val y = lb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

/** 系统 OnyxUI 版本是否兼容本模块（>= 适配下限）。 */
private fun isOnyxUiCompatible(raw: String): Boolean =
    compareOnyxVersion(raw, MIN_ONYXUI_VERSION) >= 0

// ---- 关于页的链接 / 作者（品牌专名与 URL 不翻译）----
private const val AUTHOR_NAME = "云屿沫辰"
private const val COOLAPK_URL = "https://www.coolapk.com/u/39292342"
private const val COOLAPK_SCHEME_URL = "coolmarket://u/39292342"

/** 酷安包名：优先拉起酷安客户端，装了 HD 版也能命中。 */
private val COOLAPK_PACKAGES = listOf("com.coolapk.market", "com.coolapk.market.hd")

// =====================================================================
// 主界面
// =====================================================================

/**
 * 模块主界面：底栏三页签（首页 / 功能 / 关于）+ 右上角重启菜单。
 *
 * ## 三页分工（本次按 CSE 的布局重排）
 *
 * | 页 | 内容 |
 * |---|---|
 * | **首页** | 纯状态信息：激活状态卡（含作用域 / root）+ 模块状态 + 设备信息 |
 * | **功能** | 模块内功能的管理入口（主题 / 状态栏 / 快捷设置 / 锁屏）+ 模块总开关 |
 * | **关于** | 应用展示 + 应用配置（语言 / 主题 / 显示大小 / 桌面图标）+ 莫奈取色 + 关于 |
 *
 * ## ★ 显示大小（[NevisConfig.displayScale]）
 *
 * 在 `NevisTheme` **外层**覆写 `LocalDensity`：把系统 density 与 fontScale
 * 同时乘上倍率，于是 dp 与 sp 一起缩放（只影响本应用）。放在外层是为了让
 * 主题里的排版样式也一并跟着变。
 */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val repo = remember(context) { XposedRepo.getInstance(context) }
    val config = ConfigStore.remember(context)

    // ★ 三页横向分页容器：pagerState 是唯一真源；page 仅供底栏高亮用，跟随 pager 同步。
    //   v299 起三页常驻（beyondViewportPageCount=2，不再 key 销毁重建）以消除切页卡顿；
    //   topbar 正确性改由 pageResetSignal 复位保证 —— 每页维护一个计数，settledPage 变化到
    //   某页时递增该页计数，NevisPage 收到变化即把滚动位置 + 顶栏折叠态复位到展开顶端。
    val pagerState = rememberPagerState(initialPage = PAGE_HOME, pageCount = { 3 })
    val pagerScope = rememberCoroutineScope()
    var page by remember { mutableIntStateOf(PAGE_HOME) }
    LaunchedEffect(pagerState.currentPage) { page = pagerState.currentPage }

    // 每页的复位信号：递增即驱动 NevisPage 把该页滚动位置 + 顶栏折叠态复位到展开顶端。
    // ★ 改为「点击按钮后先刷新、再切页」：
    //   - 点击底栏按钮：在启动切页动画【之前】先递增目标页信号 → 目标页先行复位，
    //     切过去即是干净的初始态，消除"切完才跳回顶部"的观感跳变。clickSwitchTarget
    //     记录本次点击目标，settled 时跳过重复复位，避免打断切页后立即滚动。
    //   - 左右滑动手势：不经过按钮，仍在动画停稳（settledPage 变化）后复位目标页。
    var homeReset by remember { mutableIntStateOf(0) }
    var featureReset by remember { mutableIntStateOf(0) }
    var aboutReset by remember { mutableIntStateOf(0) }
    var lastSettled by remember { mutableIntStateOf(pagerState.settledPage) }
    /** 点击切页的目标页；= -1 表示无点击切页待收尾（滑动手势场景）。 */
    var clickSwitchTarget by remember { mutableIntStateOf(-1) }

    fun refreshPage(target: Int) {
        when (target) {
            PAGE_HOME -> homeReset++
            PAGE_FEATURE -> featureReset++
            else -> aboutReset++
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        if (settled != lastSettled) {
            lastSettled = settled
            val wasClickTarget = settled == clickSwitchTarget
            clickSwitchTarget = -1
            // 点击切页已在点击瞬间刷新过；只有滑动手势切页才在这里补做复位。
            if (!wasClickTarget) refreshPage(settled)
        }
    }
    var active by remember { mutableStateOf(repo.isActive) }
    var info by remember { mutableStateOf(repo.frameworkInfo()) }
    var missing by remember { mutableStateOf(repo.missingScope()) }
    // 检测中标志：每次打开 app 强制显示约 500ms（模块加载期主线程卡死），加载完毕后再
    // 切换为真实状态。★ 初值无条件 true：即便框架服务已经绑定，也要完整经历"检测中"
    // 阶段，不能跳过直显最终态。
    var determining by remember { mutableStateOf(true) }
    // ★ 最短"检测中"展示时长：覆盖模块加载期（约 500ms），到期后结束检测中、切换真实态。
    //   期间主线程卡死不必处理；只要保证加载期内状态卡一直停留"检测中"即可。
    LaunchedEffect(Unit) {
        delay(500)
        determining = false
    }
    var restartMenuVisible by remember { mutableStateOf(false) }

    /** Root 管理器探测结果；null = 仍在探测中。 */
    var rootInfo by remember { mutableStateOf<RootManagerDetector.RootInfo?>(null) }

    // ── Hook 存活探测（每次打开应用探测一次）──
    /** 未响应的作用域条目名（scopeKey）；null = 探测尚未完成。 */
    var unresponsiveHooks by remember { mutableStateOf<List<String>?>(null) }
    /** 修复确认对话框是否显示。 */
    var hookRepairVisible by remember { mutableStateOf(false) }
    // ★ 「忽略本次未响应」标记已迁到进程级 DevDiagRuntime：由「开发人员选项 → 撤销标记」
    //   置位，主页读同一份状态（见下方 unresponsiveDismissed）。探测刷新时这里重置为 false。

    // 服务激活后探测一次：只对框架确认在运行的作用域判定"无响应"。
    LaunchedEffect(active, repo) {
        if (!active) return@LaunchedEffect
        repo.probeAliveScopes { unresponsive ->
            unresponsiveHooks = unresponsive
            DevDiagRuntime.unresponsiveDismissed.value = false
        }
    }

    /**
     * 点「重启作用域」（二次确认后）：不再热重载，直接 root 重启未响应的作用域进程。
     * 逻辑与 PendingScopesActivity 的 restart 分支一致：
     *  - 含 system_server → 整机重启（它无法单独重载，重启进程等于软重启系统）；
     *  - 其余 → 逐个 pkill 对应进程，系统会自动拉起并重新注入 Hook；
     *  - 无 root → 提示无法重启。
     * 重启后延迟重新探测一次，刷新状态卡。
     */
    val runHookRepair: () -> Unit = runHookRepair@ {
        hookRepairVisible = false
        val scopes = unresponsiveHooks.orEmpty().mapNotNull { ScopeTarget.fromScopeKey(it) }
        if (scopes.isEmpty()) return@runHookRepair
        if (!SystemUiRestarter.isRootAvailable()) {
            M3eToast.show(context.getString(R.string.pending_no_root), long = true)
            return@runHookRepair
        }
        if (ScopeTarget.SYSTEM_SERVER in scopes) {
            // 系统框架未响应只能整机重启。
            if (SystemUiRestarter.rebootSystem()) {
                M3eToast.show(context.getString(R.string.pending_done), long = true)
            } else {
                M3eToast.show(context.getString(R.string.pending_no_root), long = true)
            }
        } else {
            var allOk = true
            for (s in scopes) {
                if (!SystemUiRestarter.restartProcess(s.processName)) allOk = false
            }
            M3eToast.show(
                context.getString(
                    if (allOk) R.string.hook_repair_restart_done else R.string.hook_repair_restart_failed
                ),
                long = true,
            )
            // 进程被杀后系统自动拉起 + 重新注入需要时间，延迟再探测一次刷新状态卡。
            pagerScope.launch {
                delay(3500)
                repo.probeAliveScopes { unresponsive ->
                    unresponsiveHooks = unresponsive
                    DevDiagRuntime.unresponsiveDismissed.value = false
                }
            }
        }
    }

    // 服务绑定/断开、作用域变化都回调在 Binder 线程 → 这里只是赋 State，安全。
    DisposableEffect(repo) {
        repo.onActiveChanged = { newActive ->
            active = newActive
            // ★ determining 不再由绑定回调提前结束：统一交给上方 500ms 定时器，
            //   保证模块加载期内状态卡一直停留"检测中"。
        }
        repo.onServiceInfoChanged = { newInfo ->
            info = newInfo
            missing = repo.missingScope()
        }
        onDispose {
            repo.onActiveChanged = null
            repo.onServiceInfoChanged = null
        }
    }

    // ★ 持续检测：框架服务绑定有延迟，单次读取（remember { repo.isActive }）会误报
    //   "未激活"。这里轮询直到确认激活（最多约 10 秒），并接住「绑定早于回调注册」
    //   的竞态——注册回调后立即同步一次，若此时服务已绑定就直接拿到 true。
    LaunchedEffect(Unit) {
        active = repo.isActive
        info = repo.frameworkInfo()
        missing = repo.missingScope()
        // ★ 不再在此读写 determining —— 它统一由上方 500ms 定时器控制，保证加载期
        //   一直显示"检测中"。本次询只负责刷新 active/info/missing 三个真实状态。
        var tries = 0
        while (!repo.isActive && tries < 20) {
            delay(500)
            active = repo.isActive
            info = repo.frameworkInfo()
            missing = repo.missingScope()
            tries++
        }
    }

    // Root 探测要跑 su，必须离开主线程（首页状态卡要展示它）。
    LaunchedEffect(Unit) {
        rootInfo = withContext(Dispatchers.IO) {
            runCatching { RootManagerDetector.detect() }.getOrNull()
        }
    }

    val darkTheme = when (config.themeMode.value) {
        NevisConfig.THEME_DARK -> true
        NevisConfig.THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }

    // ★ 显示大小：dp 与 sp 一起缩放，只作用于本应用界面。
    val displayScale = config.displayScale.value
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(displayScale, baseDensity) {
        Density(
            density = baseDensity.density * displayScale,
            fontScale = baseDensity.fontScale * displayScale,
        )
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        NevisTheme(darkTheme = darkTheme, config = config) {
            Box(modifier = Modifier.fillMaxSize()) {
                // ★ 三页横向分页容器：左右滑直接切页；每一页仍复用原有的 HomePage /
                //   FeaturePage / AboutPage（含各自的 TopAppBar + nestedScroll + bottomSpacer），
                //   只是改由 pager 承载。
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize(),
                    // ★ v299 三页常驻：beyondViewportPageCount=2 让全部 3 页始终组合，
                    //   切页不再销毁重建 → 根治 v298「key 整页重建」带来的切页卡顿。
                    //   顶栏/滚动正确性改由 pageResetSignal 复位保证（见上方复位计数与
                    //   NevisPage 内的复位 LaunchedEffect）—— 与 v295~v297 失败方案的区别：
                    //   那几版只复位 scrollState、漏了 heightOffset；这里两者一起归零，
                    //   且 material3 1.4.0-alpha16 的 state 是唯一真源（collapseBar 已实证）。
                    beyondViewportPageCount = 2,
                ) { pagerPage ->
                    when (pagerPage) {
                        PAGE_HOME -> HomePage(
                            repo = repo,
                            active = active,
                            missing = missing,
                            info = info,
                            rootInfo = rootInfo,
                            determining = determining,
                            unresponsiveHooks = unresponsiveHooks,
                            unresponsiveDismissed = DevDiagRuntime.unresponsiveDismissed.value,
                            pageResetSignal = homeReset,
                            onRepairHooks = { hookRepairVisible = true },
                        )

                        PAGE_FEATURE -> FeaturePage(
                            onOpenRestartMenu = { restartMenuVisible = true },
                            pageResetSignal = featureReset,
                        )

                        else -> AboutPage(
                            config = config,
                            context = context,
                            pageResetSignal = aboutReset,
                        )
                    }
                }

                // 底栏：不透明大色块（莫奈取色）+ 导航条 inset
                BottomBar(
                    current = page,
                    // 点底栏切页：仍是横向平移 + 保留滑动手势；v299 按要求反馈改回非线性
                    // 「由快到慢」缓出曲线 SlideInEasing（CubicBezierEasing(0.05,0.7,0.1,1)），
                    // 起步快、末段柔和收住；时长保持 420ms。LinearEasing 匀速平移已弃用。
                    onSelect = { target ->
                        if (target != pagerState.currentPage) {
                            // ★ 先刷新再切页：点击瞬间就递增目标页复位信号，让目标页在切页
                            //   动画开始前先把滚动位置 + 顶栏折叠态归位到展开顶端，切过去即是
                            //   干净初始态，不再出现"切完才跳回顶部"的观感跳变。
                            clickSwitchTarget = target
                            refreshPage(target)
                            pagerScope.launch {
                                pagerState.animateScrollToPage(
                                    page = target,
                                    animationSpec = tween(
                                        durationMillis = 420,
                                        easing = SlideInEasing,
                                    ),
                                )
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // 重启菜单（浮层）。★ 照搬 CSE 的 RestartOverlay：
                //   二级（选动作）→ 三级（确认）是同一个卡片内的连贯淡入淡出，
                //   不再像以前那样"点重启系统后弹出一个新的确认对话框"。
                RestartMenu(
                    visible = restartMenuVisible,
                    onDismiss = { restartMenuVisible = false },
                    // 热重载门控：pending 区里待应用的改动条数（0 = 两项置灰）。
                    // 走响应式读取：pending 变更（拨开关）会立刻让菜单刷新启用态。
                    pendingCount = config.reactivePendingCount(),
                    onHotReload = { PendingScopesActivity.start(context, hotReload = true) },
                    onRestartScopes = { PendingScopesActivity.start(context, hotReload = false) },
                    onReboot = rememberRebootRunner(),
                )

                // Hook 修复确认对话框：列出未响应作用域，二次确认后直接重启对应进程。
                if (hookRepairVisible) {
                    HookRepairConfirmDialog(
                        scopes = unresponsiveHooks.orEmpty().mapNotNull { ScopeTarget.fromScopeKey(it) },
                        onConfirm = runHookRepair,
                        onDismiss = { hookRepairVisible = false },
                    )
                }
            }
        }
    }
}

// =====================================================================
// 首页 —— 状态信息
// =====================================================================

/**
 * 首页：只放**状态信息**，不放任何配置开关。
 *
 * 照 CSE 的 HomePage 布局：状态卡 → 模块状态组 → 设备信息组。
 * 应用自身的配置项（语言 / 取色 / 显示大小等）已全部迁到「关于」页。
 */
@Composable
private fun HomePage(
    repo: XposedRepo,
    active: Boolean,
    missing: List<String>,
    info: XposedRepo.FrameworkInfo?,
    rootInfo: RootManagerDetector.RootInfo?,
    determining: Boolean,
    unresponsiveHooks: List<String>?,
    unresponsiveDismissed: Boolean,
    pageResetSignal: Int,
    onRepairHooks: () -> Unit,
) {
    val context = LocalContext.current
    val uiPrefs = remember { context.getSharedPreferences(DevDiagRuntime.UI_PREFS_NAME, Context.MODE_PRIVATE) }

    // ★ 首页大标题入场动画：应用启动后首次显示首页时，大标题先显示 "Dream goes on"
    //   1 秒，再淡入淡出切换为 Nevis 模块名（AppTopBar 的标题交叉淡入淡出承接过渡）。
    //   homeIntroPlayed 为进程级守卫：播放过一次后即便在首页与其他页签间来回切换也不再重播。
    val appName = stringResource(R.string.app_name)
    var homeTitle by remember { mutableStateOf(if (homeIntroPlayed) appName else HOME_INTRO_TITLE) }
    LaunchedEffect(Unit) {
        if (!homeIntroPlayed) {
            delay(1000)
            homeIntroPlayed = true
            homeTitle = appName
        }
    }

    // OnyxUI 版本校验：读 system.prop 的 ro.onyxui.detailed.version，与适配版本比对。
    var onyxVersion by remember { mutableStateOf<String?>(null) }
    var showUnsupported by remember { mutableStateOf(false) }
    var showUnknown by remember { mutableStateOf(false) }
    val suppressUnsupported by remember {
        mutableStateOf(uiPrefs.getBoolean(DevDiagRuntime.KEY_SUPPRESS_UNSUPPORTED, false))
    }
    val suppressUnknown by remember {
        mutableStateOf(uiPrefs.getBoolean(DevDiagRuntime.KEY_SUPPRESS_UNKNOWN, false))
    }

    LaunchedEffect(Unit) {
        val v = withContext(Dispatchers.IO) { readSystemProp(PROP_ONYXUI_VERSION) }
        onyxVersion = v
        when {
            v == null -> if (!suppressUnknown) showUnknown = true
            !isOnyxUiCompatible(v) -> if (!suppressUnsupported) showUnsupported = true
        }
    }

    NevisPage(
        title = homeTitle,
        isHomePage = true,
        bottomSpacer = bottomBarHeight(),
        pageResetSignal = pageResetSignal,
        // ★ 首页不放重启按钮：这页没有任何会改动 hook 目标进程的配置项，
        //   点了也没东西可重载（此前恒为置灰状态）。需要重载的在「功能」页。
        isRestartAvailable = false,
    ) {
        // ── 状态卡：检测中 / 激活 / 作用域缺失 / Hook 未响应 / root 不可用 / 正常 ──
        StatusCard(
            active = active,
            missing = missing,
            info = info,
            rootInfo = rootInfo,
            determining = determining,
            unresponsiveHooks = unresponsiveHooks,
            unresponsiveDismissed = unresponsiveDismissed,
            onRequestScope = {
                repo.requestScope(missing, onApproved = { }, onFailed = { })
            },
            onRepairHooks = onRepairHooks,
        )

        // ── 设备信息 ──
        SplicedColumnGroup(title = stringResource(R.string.group_device_info)) {
            entry("onyxui_version") {
                OptionWidget(
                    title = stringResource(R.string.onyxui_version),
                    description = onyxVersion?.let { v ->
                        if (!isOnyxUiCompatible(v)) "$v ${stringResource(R.string.onyxui_unsupported_tag)}" else v
                    } ?: stringResource(R.string.unknown),
                    showArrow = false,
                    iconRes = R.drawable.android,
                    onClick = { },
                    // ★ 清除「不再提示」标记入口已迁至「开发人员选项 → 撤销标记」。
                )
            }
            entry("android_version") {
                OptionWidget(
                    title = stringResource(R.string.android_version),
                    description = "Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）",
                    showArrow = false,
                    iconRes = R.drawable.android,
                    onClick = { }
                )
            }
            entry("device_model") {
                OptionWidget(
                    title = stringResource(R.string.device_model),
                    description = "${Build.MANUFACTURER} ${Build.MODEL}",
                    showArrow = false,
                    iconRes = R.drawable.aod_tablet,
                    onClick = { }
                )
            }
            entry("root_manager") {
                OptionWidget(
                    title = stringResource(R.string.root_manager),
                    description = rootInfo?.let { r ->
                        r.nameLiteral ?: stringResource(r.nameRes)
                    } ?: stringResource(R.string.state_detecting),
                    showArrow = false,
                    iconRes = R.drawable.family_history,
                    onClick = { }
                )
            }
        }
        if (showUnsupported) {
            OnyxVersionDialog(
                title = stringResource(R.string.onyxui_unsupported_title),
                message = stringResource(R.string.onyxui_unsupported_msg),
                showDontShowAgain = true,
                onDontShowAgain = {
                    uiPrefs.edit().putBoolean(DevDiagRuntime.KEY_SUPPRESS_UNSUPPORTED, true).apply()
                },
                onDismiss = { showUnsupported = false }
            )
        }
        if (showUnknown) {
            OnyxVersionDialog(
                title = stringResource(R.string.onyxui_unknown_title),
                message = stringResource(R.string.onyxui_unknown_msg),
                showDontShowAgain = true,
                onDontShowAgain = {
                    uiPrefs.edit().putBoolean(DevDiagRuntime.KEY_SUPPRESS_UNKNOWN, true).apply()
                },
                onDismiss = { showUnknown = false }
            )
        }
    }
}

/**
 * 状态卡片（照 CSE 的 `StatusCard`，Nevis 扩展为六态）。
 *
 * 优先级：**未激活 > 作用域缺失 > Hook 未响应 > root 不可用 > 正常**。
 * 「未激活」不谈作用域（服务都没绑定），先引导启用模块。
 *
 * - 作用域缺失态整卡可点击 → 向 LSPosed 申请缺失作用域；
 * - Hook 未响应态（黄色强调）整卡可点击 → 弹修复对话框（先热重载，失败再手动强杀）。
 */
@Composable
private fun StatusCard(
    active: Boolean,
    missing: List<String>,
    info: XposedRepo.FrameworkInfo?,
    rootInfo: RootManagerDetector.RootInfo?,
    determining: Boolean,
    unresponsiveHooks: List<String>?,
    unresponsiveDismissed: Boolean,
    onRequestScope: () -> Unit,
    onRepairHooks: () -> Unit,
) {
    val scopeMissing = active && missing.isNotEmpty()
    // ★ 「忽略本次」标记由「开发人员选项 → 撤销标记」置位，本次会话内不再显示黄色未响应态。
    val hookUnresponsive = active && !scopeMissing &&
        !unresponsiveHooks.isNullOrEmpty() && !unresponsiveDismissed
    val rootUnavailable = rootInfo != null && !rootInfo.hasSu

    val container: Color
    val onContainer: Color
    val iconRes: Int
    val headline: String

    when {
        // ★ 模块加载期（约 500ms 主线程卡死）无条件优先显示"检测中"：不再限定 !active，
        //   这样即便服务已绑定、即便作用域齐全，加载完成前也一律停留检测态，
        //   加载完（determining 翻 false）后再落到下面的真实状态。
        determining -> {
            container = MaterialTheme.colorScheme.secondaryContainer
            onContainer = MaterialTheme.colorScheme.onSecondaryContainer
            iconRes = R.drawable.info_filled
            headline = stringResource(R.string.state_detecting)
        }
        !active -> {
            container = MaterialTheme.colorScheme.errorContainer
            onContainer = MaterialTheme.colorScheme.onErrorContainer
            iconRes = R.drawable.warning_filled
            headline = stringResource(R.string.module_not_activated)
        }
        scopeMissing -> {
            container = MaterialTheme.colorScheme.tertiary
            onContainer = MaterialTheme.colorScheme.onTertiary
            iconRes = R.drawable.warning_filled
            headline = stringResource(R.string.scope_incomplete)
        }
        hookUnresponsive -> {
            // ★ 黄色强调：作用域都在、模块也激活，但框架确认在运行的进程里有 Hook 没回执。
            container = MaterialTheme.colorScheme.tertiary
            onContainer = MaterialTheme.colorScheme.onTertiary
            iconRes = R.drawable.warning_filled
            headline = stringResource(R.string.hook_unresponsive)
        }
        rootUnavailable -> {
            container = MaterialTheme.colorScheme.tertiaryContainer
            onContainer = MaterialTheme.colorScheme.onTertiaryContainer
            iconRes = R.drawable.info_filled
            headline = stringResource(R.string.root_not_available)
        }
        else -> {
            container = MaterialTheme.colorScheme.primary
            onContainer = MaterialTheme.colorScheme.onPrimary
            iconRes = R.drawable.check_circle
            headline = stringResource(R.string.activated)
        }
    }

    // ★ M3E 首页状态卡装饰取色：以导航栏图标背景色块（secondaryContainer）为基准，
    // 若该色与卡片底色完全相同则用同色相相邻 tone 档兜底，保证图形始终可见。
    val shapeTint = m3eSeedTint(container)

    // ===== 检测完成 ripple 反馈 =====
    // app 启动先进入「检测中」(determining=true)，框架绑定完成后 determining 翻 false。
    // 捕捉这个下降沿，触发一次从卡片右下角 M3E 图形中心扩散、覆盖整卡的高不透明度波纹；
    // 只播一次，不随重组 / 切页重复。颜色跟随检测完后的卡片状态色（container）。
    val rippleProgress = remember { Animatable(0f) }
    var lastDetermining by remember { mutableStateOf(determining) }
    LaunchedEffect(determining) {
        if (lastDetermining && !determining) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(1f, animationSpec = tween(1400, easing = FastOutSlowInEasing))
        }
        lastDetermining = determining
    }

    val sub = when {
        // ★ 「检测中」态专用短副文本：此前误用了超长的 activation_hint，
        //   在 410×502 这类小屏上会换行成七八行，把状态卡撑到近 200dp，
        //   应用刚打开的首帧直接挤进大标题栏区域。
        //   检测中只需一句短提示，不要提前把启用引导整段铺开。
        determining -> stringResource(R.string.state_detecting_hint)
        !active -> stringResource(R.string.activation_hint)
        scopeMissing -> stringResource(
            R.string.scope_incomplete_hint,
            missing.joinToString("、")
        )
        hookUnresponsive -> stringResource(R.string.hook_unresponsive_hint)
        info != null -> buildString {
            append(info.name.ifBlank { "LSPosed" })
            if (info.version.isNotBlank()) append(" ").append(info.version)
            // apiVersion == 0（root 兜底探测拿不到框架版本）时省略 API 段
            if (info.apiVersion > 0) append(" · API ").append(info.apiVersion)
        }
        else -> stringResource(R.string.activation_hint)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = container,
        modifier = Modifier
            .fillMaxWidth()
            // 手表屏：外边距 8/6（常规屏 12/8）
            .padding(horizontal = 8.dp, vertical = 6.dp)
            // ★ ripple 圆角裁切：把点击时绘制的 ripple 限制在与卡片一致的 24dp 圆角内，
            //   避免水波纹以直角溢出卡片边角。须置于 clickable 之前才作用于其 ripple。
            .clip(RoundedCornerShape(24.dp))
            // ★ 点击修复：仅在"作用域缺失 / 未响应"态生效。
            //   原「长按忽略本次未响应」入口已迁至「开发人员选项 → 撤销标记」。
            .clickable(
                enabled = scopeMissing || hookUnresponsive,
                onClick = {
                    if (scopeMissing) onRequestScope()
                    else if (hookUnresponsive) onRepairHooks()
                },
            )
    ) {
        Row(
            // 手表屏：内边距 14/12（常规屏 18/24）
            // ★ M3E 几何装饰：先 clip 到 24dp 圆角（裁掉溢出卡片的 157.5dp 图形），
            //   再挂 drawBehind 修饰符画在背景之上、文字之下；drawBehind 不参与测量，
            //   不会把卡片撑高。
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                // 检测完成 ripple：drawBehind 先声明 → 先绘制 → 位于 M3E 图形之下、卡片背景之上，
                // 满足「层级比 md 图形低一层」。用同一 Row 坐标系（padding 前），中心取
                // 右下角图形中心(size.w-2dp, size.h-2dp)，半径扩到整卡对角线以完整覆盖。
                // 颜色=检测完后的卡片状态前景色 onContainer（高不透明度），随进度淡出。
                .detectionRipple(rippleProgress.value, onContainer)
                .m3eMorphStatusDecoration(shapeTint)
                .padding(vertical = 14.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResourceCompat(id = iconRes),
                contentDescription = headline,
                tint = onContainer,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = onContainer
                )
                Text(
                    text = sub,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = onContainer
                )
            }
        }
    }
}

/**
 * 检测完成 ripple：以卡片右下角 M3E 图形中心为圆心，向外扩散并覆盖整卡。
 *
 * - 中心 = (size.width-2dp, size.height-2dp)，与 [m3eMorphStatusDecoration] 的图形中心一致；
 * - 半径从 0 扩到整卡对角线（含 2dp 内收偏移的最大触角距离），确保波纹铺满整卡；
 * - [progress] 0→1：前段半径快速铺开且保持高不透明度，后段整体淡出，形成一次明显的反馈；
 * - 调用方把它放在 `m3eMorphStatusDecoration` 之前声明 → 本层先绘制 → 位于图形之下。
 */
private fun Modifier.detectionRipple(progress: Float, color: Color): Modifier = drawBehind {
    if (progress <= 0f || progress >= 1f) return@drawBehind
    val shift = 2.dp.toPx()
    val cx = size.width - shift
    val cy = size.height - shift
    // 到四个角的最远距离：确保波纹能完整覆盖整卡（圆心在右下角内收处）。
    val corners = listOf(
        kotlin.math.hypot(cx, cy),
        kotlin.math.hypot(size.width - cx, cy),
        kotlin.math.hypot(cx, size.height - cy),
        kotlin.math.hypot(size.width - cx, size.height - cy),
    )
    val maxRadius = (corners.maxOrNull() ?: size.width) * 1.08f
    // 半径曲线：progress 0→0.55 铺满整卡，之后半径保持、仅淡出。
    val expand = (progress / 0.55f).coerceIn(0f, 1f)
    val radius = maxRadius * expand
    // 不透明度：起步即高位（0.55），铺开阶段维持，末段平滑淡出到 0，效果明显但不残留。
    val alpha = when {
        progress < 0.55f -> 0.55f * (0.35f + 0.65f * (progress / 0.55f))
        else -> 0.55f * (1f - (progress - 0.55f) / 0.45f)
    }.coerceIn(0f, 1f)
    drawCircle(color = color.copy(alpha = alpha), radius = radius, center = Offset(cx, cy))
}

// =====================================================================
// 功能页 —— 模块内功能（二级菜单入口）
// =====================================================================

/**
 * 功能页的二级菜单入口：每个作用域对应一个二级页（点进去管理该进程的具体功能）。
 *
 * [scope] 即 LSPosed 静态作用域（com.android.systemui / launcher3 / settings /
 * deskclock），其 `scopeKey` 与包名同形，正好用作取系统图标的包名；
 * [fallbackIconRes] 是系统图标取不到时（包名不匹配等）的内置兜底矢量。
 */
private data class FeatureEntry(
    val scope: ScopeTarget,
    val labelRes: Int,
    val fallbackIconRes: Int,
)

/** 功能主页的入口卡片（顺序与 scope.list 一致，末尾追加「系统框架」）。 */
private val FEATURE_ENTRIES = listOf(
    FeatureEntry(ScopeTarget.SYSTEM_UI, R.string.feature_systemui, R.drawable.android),
    FeatureEntry(ScopeTarget.LAUNCHER, R.string.entry_launcher, R.drawable.home_outline),
    FeatureEntry(ScopeTarget.SETTINGS, R.string.entry_settings, R.drawable.settings_outline),
    FeatureEntry(ScopeTarget.DESKCLOCK, R.string.entry_deskclock, R.drawable.clock),
    // 严格对齐 0.2.47：原包 FEATURE_ENTRIES 只有上述 4 个入口，没有「系统框架」卡片。
    // system_server 作用域的功能（沉浸 / 下沉）改由控制中心页的开关控制。
)

/**
 * 搜索可命中的一项「具体设置」：配置键 + 标题/描述资源。
 *
 * 点击结果通过 [ChangeNav.navigate] 跳到该设置所属的子页面 Activity，并携带
 * [ChangeNav.EXTRA_HIGHLIGHT_KEY] = [SearchSettingItem.key]，由目标页滚动定位并高光
 * 命中卡片（与「具体改动」清单的跳转复用同一套机制）。
 *
 * 索引覆盖四个作用域下的所有子页面设置项（控制中心 / 状态栏 / 锁屏 / PIN 屏 /
 * OnyxUI Home / 莫奈 QS 等），即设计要求的「功能页搜索包括所有子页面内的设置」。
 * 键名与 [com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav] 的映射保持一致，保证跳转目标正确。
 */
private data class SearchSettingItem(
    val key: String,
    val labelRes: Int,
    val descRes: Int?,
)

/** 功能页搜索索引：所有子页面内的设置项（键 → 标题/描述 → 经 ChangeNav 跳转到对应子页）。 */
private val SETTING_SEARCH_INDEX = listOf(
    // 控制中心（QuickSettingsActivity）
    SearchSettingItem(NevisConfig.KEY_MONET_QS_OPTIMIZE, R.string.monet_qs_optimize, R.string.monet_qs_optimize_desc),
    // 安卓17 样式 QS 磁贴展开卡片：与「莫奈取色优化」同组，功能页可直接搜到。
    SearchSettingItem(NevisConfig.KEY_QS_TILE_DETAIL_CARD, R.string.qs_tile_detail_card, R.string.qs_tile_detail_card_desc),
    SearchSettingItem(NevisConfig.KEY_FIX_QS_SWIPE_EXIT, R.string.fix_qs_swipe_exit, R.string.fix_qs_swipe_exit_desc),
    SearchSettingItem(NevisConfig.KEY_DISABLE_QS_BOUNCE, R.string.disable_qs_bounce, R.string.disable_qs_bounce_desc),
    // 系统界面杂项（SystemUiActivity）
    SearchSettingItem(NevisConfig.KEY_BRIGHTNESS_LINEAR, R.string.brightness_linear, R.string.brightness_linear_desc),
    SearchSettingItem(NevisConfig.KEY_FORCE_A14_BACK_INDICATOR, R.string.force_a14_back_indicator, R.string.force_a14_back_indicator_desc),
    SearchSettingItem(NevisConfig.KEY_FORCE_A14_POWER_MENU, R.string.force_a14_power_menu, R.string.force_a14_power_menu_desc),
    // 莫奈取色优化（MonetQsActivity）
    SearchSettingItem(NevisConfig.KEY_QS_SCRIM_OPACITY, R.string.qs_scrim_opacity, R.string.qs_scrim_opacity_desc),
    SearchSettingItem(NevisConfig.KEY_QS_SCRIM_CONCENTRATION, R.string.qs_scrim_concentration, R.string.qs_scrim_concentration_desc),
    SearchSettingItem(NevisConfig.KEY_MONET_M3E_BRIGHTNESS, R.string.monet_m3e_brightness, R.string.monet_m3e_brightness_desc),
    // OnyxUI Home（LauncherActivity）
    SearchSettingItem(NevisConfig.KEY_LAUNCHER_APP_BLUR, R.string.app_launch_blur, R.string.app_launch_blur_desc),
    SearchSettingItem(NevisConfig.KEY_LAUNCHER_BLUR_RADIUS, R.string.return_home_blur, R.string.return_home_blur_desc),
    SearchSettingItem(NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES, R.string.swipe_kill_process, R.string.swipe_kill_process_desc),
    // 锁屏 / PIN 屏（LockScreenActivity）
    SearchSettingItem(NevisConfig.KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP, R.string.lock_double_tap_clock_sleep, R.string.lock_double_tap_clock_sleep_desc),
    // ★ 新卡片三处注册②：Pixel 风格锁屏时钟总开关 + 视觉风格（LockScreenActivity；SystemUI）
    SearchSettingItem(NevisConfig.KEY_PIXEL_CLOCK, R.string.pixel_clock, R.string.pixel_clock_desc),
    SearchSettingItem(NevisConfig.KEY_PIXEL_CLOCK_STYLE, R.string.pixel_clock_style, R.string.pixel_clock_style_desc),
    SearchSettingItem(NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY, R.string.lockscreen_scrim_opacity, R.string.lockscreen_scrim_opacity_desc),
    SearchSettingItem(NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED, R.string.unlock_bg_opacity_enabled, null),
    SearchSettingItem(NevisConfig.KEY_UNLOCK_BG_OPACITY, R.string.unlock_bg_opacity, null),
    SearchSettingItem(NevisConfig.KEY_UNLOCK_BG_MONET_CONCENTRATION, R.string.unlock_bg_monet_concentration, null),
    SearchSettingItem(NevisConfig.KEY_UNLOCK_BG_BLUR, R.string.unlock_bg_blur, null),
    SearchSettingItem(NevisConfig.KEY_UNLOCK_BG_BLUR_RADIUS, R.string.unlock_bg_blur_radius, null),
    // ---- 0.2.47 新增功能（索引顺序按原包 MainScreenKt.SETTING_SEARCH_INDEX）----
    SearchSettingItem(NevisConfig.KEY_QS_APP_WINDOW_SINK, R.string.qs_app_window_sink, R.string.qs_app_window_sink_desc),
    SearchSettingItem(NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR, R.string.qs_app_window_sink_factor, R.string.qs_app_window_sink_factor_desc),
    SearchSettingItem(NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS, R.string.fix_fullscreen_collapse_bars, R.string.fix_fullscreen_collapse_bars_desc),
    // ★ 新卡片三处注册②：下拉通知中心显示充电信息总开关（QuickSettingsActivity；SystemUI）
    SearchSettingItem(NevisConfig.KEY_STATUSBAR_CHARGING_INFO, R.string.statusbar_charging_info, R.string.statusbar_charging_info_desc),
    SearchSettingItem(NevisConfig.KEY_HIDE_EMERGENCY_CALL_BUTTON, R.string.hide_emergency_call_button, R.string.hide_emergency_call_button_desc),
    SearchSettingItem(NevisConfig.KEY_APP_DETAIL_INFO, R.string.app_detail_info, R.string.app_detail_info_desc),
    SearchSettingItem(NevisConfig.KEY_SHOW_NEVIS_SETTINGS_ENTRY, R.string.show_nevis_settings_entry, R.string.show_nevis_settings_entry_desc),
    SearchSettingItem(NevisConfig.KEY_DESKCLOCK_COMPACT_UI, R.string.deskclock_compact_ui, R.string.deskclock_compact_ui_desc),
    // ---- 过渡动画两个功能：子设置项已与配置层解耦（页面内草稿），不注册搜索栏；
    //      仅两个总门控 + 独立功能开关保留索引。----
    // Launcher 图标动画总门控（LauncherAnimActivity；默认关闭）
    SearchSettingItem(NevisConfig.KEY_LAUNCHER_ICON_ANIM, R.string.launcher_icon_anim, R.string.launcher_icon_anim_desc),
    // 自定义跨 Activity 动画总门控（ActivityTransitionAnimActivity；system_server）
    SearchSettingItem(NevisConfig.KEY_CUSTOM_ACTIVITY_TRANSITION, R.string.custom_activity_transition, R.string.custom_activity_transition_desc),
    // ★ 新卡片三处注册②：跨 Task 过渡动画总门控（TaskTransitionAnimActivity；system_server，骨架）
    SearchSettingItem(NevisConfig.KEY_CUSTOM_TASK_TRANSITION, R.string.custom_task_transition, R.string.custom_task_transition_desc),
    // ★ 新卡片三处注册②：旋转动画总门控（RotationAnimActivity；system_server）
    SearchSettingItem(NevisConfig.KEY_CUSTOM_ROTATION_ANIM, R.string.custom_rotation_anim, R.string.entry_rotation_anim_desc),
    // ★ 新卡片三处注册②：亮屏解锁进入应用界面动画总门控（ScreenOnUnlockAnimActivity；system_server，骨架）
    SearchSettingItem(NevisConfig.KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM, R.string.entry_screen_on_unlock_anim, R.string.entry_screen_on_unlock_anim_desc),
    // ★ 新卡片三处注册②：息屏解锁进入应用界面动画总门控（ScreenOffUnlockAnimActivity；system_server）
    SearchSettingItem(NevisConfig.KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM, R.string.entry_aod_unlock_anim, R.string.entry_aod_unlock_anim_desc),
    // 独立开关（非动画数值子项，仍走 ConfigStore 门控）：触摸保护 / 图标并行 / 图标增强
    SearchSettingItem(NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP, R.string.exit_anim_touch_keep, R.string.exit_anim_touch_keep_desc),
    SearchSettingItem(NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM, R.string.exit_icon_parallel_anim, R.string.exit_icon_parallel_anim_desc),
    SearchSettingItem(NevisConfig.KEY_ICON_EXIT_FOLLOW_BG, R.string.icon_exit_follow_bg, R.string.icon_exit_follow_bg_desc),
    SearchSettingItem(NevisConfig.KEY_ICON_FILL_LEGACY, R.string.icon_fill_legacy, R.string.icon_fill_legacy_desc),
    SearchSettingItem(NevisConfig.KEY_ICON_FILL_LEGACY_SCALE, R.string.icon_fill_legacy_scale, R.string.icon_fill_legacy_scale_desc),
    SearchSettingItem(NevisConfig.KEY_ICON_BG_FROM_ICON, R.string.icon_bg_from_icon, R.string.icon_bg_from_icon_desc),
    SearchSettingItem(NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY, R.string.icon_bg_from_icon_legacy_only, R.string.icon_bg_from_icon_legacy_only_desc),
    SearchSettingItem(NevisConfig.KEY_ICON_BG_COLOR_MODE, R.string.icon_bg_color_mode, R.string.icon_bg_color_mode_desc),
    // ★★★ 规则：凡是新增功能所加的卡片，键必须同时注册进三处，否则搜索/跳转/改动清单会漏：
    //   ① ConfigStore.NevisConfig 定义 KEY + CONFIG_LABELS 显示名（+ SCOPE_TAGS 作用域）
    //   ② 本 SETTING_SEARCH_INDEX 搜索索引（键 → 标题/描述 → 经 ChangeNav 跳转）
    //   ③ ChangeNav.KEY_TO_ACTIVITY 跳转映射（改动清单点击定位到对应 Activity）
    //   另：对应卡片的 Activity 内用 entry(KEY) 包裹，并接 config.setXxx setter。
)

/**
 * 功能页：**四个作用域二级页的独立入口** + 列表顶部的提交式搜索栏。
 *
 * 每张入口卡片对应一个**独立 Activity**（[SystemUiActivity] / [LauncherActivity] /
 * [SettingsActivity] / [DeskClockActivity]）—— 点卡片即 `startActivity` 跳过去，
 * 返回键 `finish()` 回主界面。这样四个入口各自是独立页面，结构清晰，
 * 也方便后续为每个作用域写不同的功能项。
 *
 * 列表顶部的搜索栏检索四个作用域入口与所有子页面内的具体设置项（见
 * [SETTING_SEARCH_INDEX]）；**提交式检索**：只有点击搜索按钮 / 输入法回车才过滤，
 * 逐字键入期间结果列表完全不重组。结果以 [androidx.compose.foundation.lazy.LazyColumn]
 * 卡片呈现，屏幕之外的卡片不参与组合。点作用域入口跳到对应二级页；点设置项经
 * [ChangeNav.navigate] 跳到对应子页并高光定位具体卡片。
 *
 * 入口图标直接从对应系统应用取（见 [rememberAppIconPainter]）。这里每一项将来都会
 * hook 目标进程，因此改它们**需要重载作用域** —— 右上角重启菜单正是为此存在。
 */

/** 读取字符串资源；找不到（理论上不会发生）时兜底返回空串，绝不抛异常导致界面崩溃。 */
private fun safeString(context: Context, @StringRes resId: Int): String =
    runCatching { context.getString(resId) }.getOrDefault("")

/**
 * 功能页结果列表的一行：每张卡片对应 [androidx.compose.foundation.lazy.LazyColumn]
 * 的一个独立 item。一个 item = 一张卡片，LazyColumn 只组合/渲染当前可见区域（含少量预取）
 * 的 item，屏幕之外的卡片根本不参与组合 —— 这正是设计要求的「卡片在屏幕显示之外，
 * 隐藏掉以免不必要性能开销」。
 */
private sealed interface FeatureRow {
    val key: String

    /** 作用域入口卡片。 */
    data class Scope(val entry: FeatureEntry) : FeatureRow {
        override val key: String get() = entry.scope.scopeKey
    }

    /** 搜索命中的具体设置项卡片。 */
    data class Setting(val item: SearchSettingItem) : FeatureRow {
        override val key: String get() = item.key
    }

    /** 有查询但无任何命中时的占位卡片。 */
    object NoResult : FeatureRow {
        override val key: String get() = "search_no_result"
    }
}

/**
 * 连接式分段卡片圆角，与 [SplicedColumnGroup] / SegmentedColumn 口径一致：
 * 首/末条目外侧 16dp、相邻连接处 5dp、条目间 2dp 呼吸缝。
 * LazyColumn 形态下由调用方按 index 自行下发（不再经 SegmentedColumn）。
 */
private fun segmentedShape(index: Int, count: Int): androidx.compose.foundation.shape.RoundedCornerShape = when {
    count <= 1 -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    index == 0 -> androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 16.dp, topEnd = 16.dp, bottomEnd = 5.dp, bottomStart = 5.dp,
    )
    index == count - 1 -> androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 5.dp, topEnd = 5.dp, bottomEnd = 16.dp, bottomStart = 16.dp,
    )
    else -> androidx.compose.foundation.shape.RoundedCornerShape(5.dp)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FeaturePage(
    onOpenRestartMenu: () -> Unit,
    pageResetSignal: Int,
) {
    val context = LocalContext.current

    // ★ 提交式检索：
    //   · [query] 只是输入框草稿：逐字符键入只重组输入框本身，**绝不触发结果列表重组**；
    //   · [searchQuery] 是「已提交」的检索词，只有点搜索按钮 / 输入法回车 / 点清除才更新。
    //   此前用「输入即过滤 + 120ms 防抖 + 外层 AnimatedContent」的组合，在英文界面键入
    //   第二个字符时仍会卡死崩溃；现在键入期间结果列表一次都不重算，从根上规避。
    var query by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    // ★ 作用域入口图标提前一次性取好（系统应用图标走 PackageManager，较重量级），
    //   存进 Map 直接下发，避免在列表重组热路径里反复取图标。
    //   系统框架（system_server）作用域没有真实包名，其入口图标直接取框架包「android」的应用图标。
    val systemUiIcon = rememberAppIconPainter(ScopeTarget.SYSTEM_UI.scopeKey)
    val launcherIcon = rememberAppIconPainter(ScopeTarget.LAUNCHER.scopeKey)
    val settingsIcon = rememberAppIconPainter(ScopeTarget.SETTINGS.scopeKey)
    val deskclockIcon = rememberAppIconPainter(ScopeTarget.DESKCLOCK.scopeKey)
    val frameworkIcon = rememberAppIconPainter("android")
    val scopeIconMap = mapOf(
        ScopeTarget.SYSTEM_UI to systemUiIcon,
        ScopeTarget.LAUNCHER to launcherIcon,
        ScopeTarget.SETTINGS to settingsIcon,
        ScopeTarget.DESKCLOCK to deskclockIcon,
        ScopeTarget.SYSTEM_SERVER to frameworkIcon,
    )

    // ★ 检索范围：① 四个作用域入口；② 所有子页面内的具体设置项。
    //   只在 searchQuery（已提交）变化时重算，用 safeString 取本地化串，中/英环境都能匹配。
    val q = searchQuery
    val scopeResults = remember(q) {
        if (q.isEmpty()) FEATURE_ENTRIES
        else FEATURE_ENTRIES.filter { safeString(context, it.labelRes).contains(q, ignoreCase = true) }
    }
    val settingResults = remember(q) {
        if (q.isEmpty()) emptyList()
        else SETTING_SEARCH_INDEX.filter { item ->
            val label = safeString(context, item.labelRes)
            val desc = item.descRes?.let { safeString(context, it) } ?: ""
            label.contains(q, ignoreCase = true) || desc.contains(q, ignoreCase = true)
        }
    }

    // 结果行列表：空查询 = 全部入口；有查询且无命中 = 占位；否则 = 入口 + 设置项。
    val rows = remember(q, scopeResults, settingResults) {
        buildList<FeatureRow> {
            when {
                q.isEmpty() -> FEATURE_ENTRIES.forEach { add(FeatureRow.Scope(it)) }
                scopeResults.isEmpty() && settingResults.isEmpty() -> add(FeatureRow.NoResult)
                else -> {
                    scopeResults.forEach { add(FeatureRow.Scope(it)) }
                    settingResults.forEach { add(FeatureRow.Setting(it)) }
                }
            }
        }
    }

    NevisPage(
        title = FEATURE_PAGE_TITLE,
        bottomSpacer = bottomBarHeight(),
        pageResetSignal = pageResetSignal,
        isRestartAvailable = true,
        restartEnabled = true,
        onRestartClick = onOpenRestartMenu,
        // ★ 走 LazyColumn 通道：只组合/渲染可见区域的卡片，屏幕外卡片不参与组合。
        lazyContent = {
            // 搜索栏作为列表首项（随列表滚动，不吸顶）。
            item(key = "feature_search_bar") {
                FeatureSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = { searchQuery = query.trim() },
                    onClear = {
                        query = ""
                        searchQuery = ""
                    },
                )
            }

            itemsIndexed(
                items = rows,
                key = { _, row -> row.key },
            ) { index, row ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        // 连接式卡片：2dp 呼吸缝
                        .padding(top = if (index == 0) 0.dp else 2.dp)
                        // ★ 进出场淡入淡出改用 LazyColumn 原生的 animateItem：
                        //   不再套「外层 AnimatedContent + 内层 AnimatedVisibility」的嵌套过渡
                        //   （那正是此前概率性崩溃的根因），且仍保留切换时的淡入淡出。
                        .animateItem(
                            fadeInSpec = tween(220),
                            fadeOutSpec = tween(220),
                        )
                ) {
                    // ★ 连接处圆角必须与首页 SegmentedColumn 同口径下发 Top/Bottom 半径：
                    //   BaseWidget 现按这两个 Local 裁剪，若只下发旧 shape（已不用于裁剪），
                    //   它们取默认 16dp → 每张卡全 16dp、连接处该 5dp 处错乱。
                    //   首项上16、末项下16、中间全5；单卡全16。
                    val itemTopRadius = if (rows.size <= 1 || index == 0) 16.dp else 5.dp
                    val itemBottomRadius =
                        if (rows.size <= 1 || index == rows.size - 1) 16.dp else 5.dp
                    CompositionLocalProvider(
                        LocalSegmentedItemShape provides segmentedShape(index, rows.size),
                        LocalSegmentedItemTopRadius provides itemTopRadius,
                        LocalSegmentedItemBottomRadius provides itemBottomRadius,
                    ) {
                        when (row) {
                            is FeatureRow.Scope -> FeatureEntryCardContent(
                                entry = row.entry,
                                context = context,
                                icon = scopeIconMap[row.entry.scope],
                            )
                            is FeatureRow.Setting -> SettingResultCard(
                                item = row.item,
                                context = context,
                            )
                            FeatureRow.NoResult -> OptionWidget(
                                title = stringResource(R.string.search_no_result),
                                showArrow = false,
                                enabled = false,
                                onClick = { },
                            )
                        }
                    }
                }
            }
        },
        content = {},
    )
}

/**
 * 功能卡片内容（复用 [OptionWidget] 控件工厂）：左侧取对应系统应用图标，右侧箭头，
 * 点按跳转对应作用域二级页。搜索结果与默认入口共用，避免重复绘制。
 *
 * 图标由调用方一次性取好并通过 [icon] 传入，列表重组热路径不再取系统图标。
 */
@Composable
private fun FeatureEntryCardContent(
    entry: FeatureEntry,
    context: Context,
    icon: Painter?,
) {
    OptionWidget(
        title = safeString(context, entry.labelRes),
        // 高度用 minHeight 钉在原两行卡片的高度（11+24+20+11 = 66dp），标题垂直居中。
        modifier = Modifier.heightIn(min = 66.dp),
        iconPainter = icon,
        iconRes = if (icon == null) entry.fallbackIconRes else null,
        iconPainterTint = null,
        showArrow = true,
        onClick = { launchScopeActivity(context, entry.scope) },
    )
}

/**
 * 搜索命中的「具体设置」卡片：标题 + 可选描述，点按经 [ChangeNav.navigate] 跳到该设置
 * 所属的子页面并携带高光定位键，由目标页滚动定位并闪烁命中卡片。
 */
@Composable
private fun SettingResultCard(
    item: SearchSettingItem,
    context: Context,
) {
    val desc = item.descRes?.let { safeString(context, it) }
    OptionWidget(
        title = safeString(context, item.labelRes),
        description = desc,
        showArrow = true,
        onClick = { ChangeNav.navigate(context, item.key) },
    )
}

/**
 * 功能页搜索栏：圆角胶囊输入框 + 右侧「清除」与「搜索」按钮。
 *
 * ★ 左侧不再放搜索图标：右侧已有可点的搜索按钮，左边再放一个图标既重复又把
 *   placeholder 挤到中间。删掉后文字统一左对齐（[textStyle] 用 TextAlign.Start），
 *   左边缘与下方结果卡片内的文字对齐，右侧按钮仍保持同一基线。
 *
 * ★ 提交式检索：输入只改草稿 [query]，**不会**触发检索；只有
 *   · 点击右侧搜索按钮，或
 *   · 软键盘的「搜索」动作 / 回车（[ImeAction.Search]）
 * 才回调 [onSearch] 提交。清除按钮回调 [onClear] 同时清空草稿与已提交的检索词。
 * 复用 M3 的 [OutlinedTextField]：去掉描边、用 surfaceBright 底色，与卡片风格统一。
 */
@Composable
private fun FeatureSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        placeholder = {
            Text(
                text = stringResource(R.string.feature_search_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
            )
        },
        // ★ 无 leadingIcon：删掉左侧搜索图标后，输入文字 / placeholder 直接由默认
        //   内边距起排，不再被图标挤到中间；显式把 textStyle 设为 TextAlign.Start，
        //   保证文字整体左对齐、与下方结果卡片文字同一基线。
        //   注：value/onValueChange 版 OutlinedTextField 没有 contentPadding 参数，
        //   故用 textStyle 控制对齐，不引入该参数（否则编译不过）。
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Start),
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(
                            painter = painterResourceCompat(id = R.drawable.close),
                            contentDescription = stringResource(R.string.feature_search_clear),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = {
                    onSearch()
                    keyboardController?.hide()
                }) {
                    Icon(
                        painter = painterResourceCompat(id = R.drawable.search),
                        contentDescription = stringResource(R.string.feature_search_submit),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        // ★ 软键盘动作设为「搜索」：点键盘搜索键 / 按回车即提交，并收起键盘。
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            onSearch()
            keyboardController?.hide()
        }),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
        ),
    )
}

/**
 * 按作用域跳转到对应的独立二级页 Activity。
 *
 * 四个入口各自是一个 Activity（见各 `*Activity` 文件），这里只做「作用域 → 组件」的
 * 映射。非 Activity 上下文（如 Service 回调）补 `FLAG_ACTIVITY_NEW_TASK`。
 */
private fun launchScopeActivity(context: Context, scope: ScopeTarget) {
    val intent = when (scope) {
        ScopeTarget.SYSTEM_UI -> Intent(context, SystemUiActivity::class.java)
        ScopeTarget.LAUNCHER -> Intent(context, LauncherActivity::class.java)
        ScopeTarget.SETTINGS -> Intent(context, SettingsActivity::class.java)
        ScopeTarget.DESKCLOCK -> Intent(context, DeskClockActivity::class.java)
        // 系统框架（system_server）二级页：承载该作用域下的功能。
        ScopeTarget.SYSTEM_SERVER -> Intent(context, FrameworkActivity::class.java)
    }
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

// =====================================================================
// 关于页 —— 关于信息 + 应用配置
// =====================================================================

/**
 * 关于页：应用展示 + **应用配置** + 莫奈取色 + 关于信息。
 *
 * ★ 本次的改动：CSE 里散在首页的「应用配置」「语言」等，加上新的「显示大小」，
 * 统一收在这里 —— 这些都是**本应用自身的显示偏好**，改完立即生效，
 * 不需要重载任何作用域，与「功能」页那批需要重载的配置形成对照。
 */
@Composable
private fun AboutPage(
    config: ConfigStore,
    context: Context,
    pageResetSignal: Int,
) {
    var languageIndex by remember { mutableIntStateOf(LocaleManager.current(context)) }

    // 拖动中的草稿值：只在松手（onValueChangeFinished）时才写进 ConfigStore。
    var scaleDraft by remember { mutableFloatStateOf(config.displayScale.value) }

    // ★ 作者彩蛋触发：连续点击【模块作者】卡片 5 次打开 EasterEggActivity。
    //   连续 = 两次点击间隔 ≤ 1500ms，超时计数清零重数；达到 5 次即时打开并复位。
    var authorClicks by remember { mutableIntStateOf(0) }
    var lastAuthorClickMs by remember { mutableLongStateOf(0L) }

    // ── 各选择项的选项文案（顺序必须与 ConfigStore 的常量下标一致）──
    val languageOptions = listOf(
        stringResource(R.string.option_follow_system),
        "简体中文",
        "English",
    )
    val themeOptions = listOf(
        stringResource(R.string.theme_follow_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark),
    )
    // 调色风格 / 色规范的名字由枚举自带（PaletteStyle.displayName 等），
    // 顺序与 ConfigStore 的 PALETTE_STYLE_* / COLOR_SPEC_* 常量一致。
    val paletteStyleOptions = PaletteStyle.entries.map { it.displayName }
    val colorSpecOptions = ThemeColorSpec.entries.map { it.displayName }

    NevisPage(
        title = stringResource(R.string.tab_about),
        bottomSpacer = bottomBarHeight(),
        pageResetSignal = pageResetSignal,
        // ★ M3E 关于页双图形：作为背景装饰层（落在页面底色之上、卡片之下），
        //   随列表滚动带阻尼上移并淡出。取色直接读 secondaryContainer（导航栏图标背景色块）。
        backgroundContent = { scrollState ->
            M3eWizardFigures(Modifier.fillMaxSize(), scrollState = scrollState)
        },
    ) {
        // ── 应用展示 ──
        AboutHero()

        // ── 作者（置顶）──
        SplicedColumnGroup(title = stringResource(R.string.group_author)) {
            entry("module_author") {
                OptionWidget(
                    iconRes = R.drawable.ic_avatar_tiger,
                    title = stringResource(R.string.module_author),
                    description = AUTHOR_NAME,
                    // 头像是彩色矢量（自带 5 种 fillColor），染色会把它压成单色剪影
                    tintIcon = false,
                    iconSize = 40.dp,
                    onClick = {
                        // ★ 连续 5 次点击触发作者彩蛋（EasterEggActivity）。
                        val now = System.currentTimeMillis()
                        if (now - lastAuthorClickMs > 1500L) authorClicks = 0
                        lastAuthorClickMs = now
                        authorClicks += 1
                        if (authorClicks >= 5) {
                            authorClicks = 0
                            EasterEggActivity.start(context)
                        }
                    }
                )
            }
            entry("coolapk") {
                OptionWidget(
                    iconRes = R.drawable.coolapk,
                    title = stringResource(R.string.coolapk_homepage),
                    description = COOLAPK_URL,
                    // ★ 酷安 logo 是**纯白**路径（fillColor = @android:color/white），
                    //   不染色的话在浅色卡片上等于隐形，深色模式下也一样 —— 必须染色。
                    tintIcon = true,
                    onClick = { openCoolapk(context, COOLAPK_URL) }
                )
            }
        }

        // ── 应用配置 ──
        // ★ 「显示桌面图标」入口已移除：其显隐依赖 PackageManager.setComponentEnabledSetting，
        //   在目标 ROM（Android 11）上不可用，故不再暴露该开关。
        SplicedColumnGroup(title = stringResource(R.string.group_app_config)) {
            entry("verbose_log") {
                SwitchWidget(
                    title = stringResource(R.string.verbose_log),
                    description = stringResource(R.string.verbose_log_desc),
                    checked = config.verboseLog.value,
                    onCheckedChange = config::setVerboseLog,
                    iconRes = R.drawable.log
                )
            }
            entry("language") {
                // ★ 手表屏：点击 → 弹出列表选择对话框（DropdownMenu 在 410px 宽
                //   的屏上会被挤到边缘甚至被裁掉）。
                ChoiceWidget(
                    title = stringResource(R.string.setting_language),
                    selectedIndex = languageIndex,
                    options = languageOptions,
                    iconRes = R.drawable.language,
                    onSelect = {
                        languageIndex = it
                        LocaleManager.apply(context, it)
                    }
                )
            }
            entry("theme_mode") {
                ChoiceWidget(
                    title = stringResource(R.string.setting_theme_mode),
                    selectedIndex = config.themeMode.value,
                    options = themeOptions,
                    iconRes = R.drawable.difference,
                    onSelect = { config.setThemeMode(it) }
                )
            }
            entry("display_scale") {
                // ★ 显示大小：70% ~ 130%。
                //   · 滑轨是**无极**的（steps = 0，不画刻度定位点）；
                //   · 每次移动仍量化到 1%（[quantizeScale]）；
                //   · **松手才提交** —— 拖动过程中每帧提交会让整棵 Compose 树
                //     按新 density 重新测量排版，手表上直接卡成幻灯片。
                SliderWidget(
                    title = stringResource(R.string.setting_display_scale),
                    description = stringResource(R.string.setting_display_scale_desc),
                    iconRes = R.drawable.search,
                    value = scaleDraft,
                    onValueChange = { scaleDraft = quantizeScale(it) },
                    onValueChangeFinished = { config.setDisplayScale(scaleDraft) },
                    valueRange = NevisConfig.DISPLAY_SCALE_MIN..NevisConfig.DISPLAY_SCALE_MAX,
                    valueText = "${(scaleDraft * 100).roundToInt()}%"
                )
            }
            // ★ 紧凑布局开关（默认开）：放在「显示大小」正下方。语义已反转——
            //   开=紧凑小屏档，关=标准 Material3（CSE 对齐）档；不设 desc。
            entry("compact_layout") {
                SwitchWidget(
                    title = stringResource(R.string.compact_layout),
                    checked = config.compactLayout.value,
                    onCheckedChange = config::setCompactLayout,
                    iconRes = R.drawable.dock_to_bottom_filled
                )
            }
            // ★ 显示「返回顶部」FAB（默认开）：放在「紧凑布局」正下方，纯界面设置立即生效。
            entry("show_back_to_top_fab") {
                SwitchWidget(
                    title = stringResource(R.string.show_back_to_top_fab),
                    checked = config.showBackToTopFab.value,
                    onCheckedChange = config::setShowBackToTopFab,
                    iconRes = R.drawable.arrow_forward_ios
                )
            }

            // ── 以下三项原属独立的「莫奈取色」组，现合并在「应用配置」组下方 ──
            //
            // ★ 「动态取色」开关与「取色来源」已删除：
            //   · 动态取色**必须开启**，没有关闭的余地（本模块的存在意义就是莫奈取色）；
            //   · 取色来源固定为 `SEED_SOURCE_ROM`（跟随 ROM 移植的取色器），
            //     不再开放选择 —— 这两个常量在数据层保留默认值，只是 UI 不再暴露。
            entry("palette_style") {
                // 9 种风格：对话框里的列表可滚动，比"点一下换一个"直观得多。
                ChoiceWidget(
                    title = stringResource(R.string.setting_palette_style),
                    selectedIndex = config.paletteStyle.value,
                    options = paletteStyleOptions,
                    iconRes = R.drawable.blur_on,
                    onSelect = { config.setPaletteStyle(it) }
                )
            }
            entry("color_spec") {
                ChoiceWidget(
                    title = stringResource(R.string.setting_color_spec),
                    selectedIndex = config.colorSpec.value,
                    options = colorSpecOptions,
                    iconRes = R.drawable.check_circle,
                    onSelect = { config.setColorSpec(it) }
                )
            }
            entry("amoled") {
                SwitchWidget(
                    title = stringResource(R.string.setting_amoled),
                    description = stringResource(R.string.setting_amoled_desc),
                    checked = config.forceAmoled.value,
                    onCheckedChange = { config.setForceAmoled(it) },
                    iconRes = R.drawable.aod_tablet
                )
            }
            // ── 开发人员选项（特殊入口：独立 Activity，顶栏无重启菜单）──
            entry("developer_options") {
                OptionWidget(
                    title = stringResource(R.string.entry_developer_options),
                    description = stringResource(R.string.entry_developer_options_desc),
                    iconRes = R.drawable.code,
                    onClick = { DeveloperOptionsActivity.start(context) }
                )
            }
        }
    }
}

/**
 * 读取系统属性（反射 android.os.SystemProperties）。拿不到或空值返回 null。
 */
private fun readSystemProp(key: String): String? = runCatching {
    val cls = Class.forName("android.os.SystemProperties")
    val m = cls.getMethod("get", String::class.java, String::class.java)
    val v = m.invoke(null, key, "") as? String
    v?.takeIf { it.isNotBlank() }
}.getOrNull()

/**
 * OnyxUI 版本校验对话框：适配版本不符 / 无法读取版本时弹出。
 * 走 [NevisDialog] 以继承显示大小与莫奈取色。
 */
@Composable
private fun OnyxVersionDialog(
    title: String,
    message: String,
    showDontShowAgain: Boolean,
    onDontShowAgain: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    NevisDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (showDontShowAgain && onDontShowAgain != null) {
                        TextButton(onClick = { onDontShowAgain(); onDismiss() }) {
                            Text(stringResource(R.string.dont_show_again))
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.ok))
                    }
                }
            }
        }
    }
}

/**
 * 打开酷安链接：
 *   1. 先试酷安客户端的 Scheme（coolmarket://）深链；
 *   2. 不行则用酷安包名 + ACTION_VIEW 打开 https；
 *   3. 都不行（没装酷安）则调整系统浏览器。
 */
private fun openCoolapk(context: Context, url: String) {
    val schemeOk = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(COOLAPK_SCHEME_URL)).apply {
                setPackage(COOLAPK_PACKAGES.first())
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        )
        true
    }.getOrDefault(false)
    if (schemeOk) return

    for (pkg in COOLAPK_PACKAGES) {
        val ok = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage(pkg)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
            true
        }.getOrDefault(false)
        if (ok) return
    }

    // 调整系统浏览器
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        )
    }
}

/** 显示大小滑条：把任意拖动值量化到 **1%** 粒度（滑轨本身无刻度点）。 */
private fun quantizeScale(v: Float): Float =
    ((v * 100f).roundToInt() / 100f).coerceIn(
        NevisConfig.DISPLAY_SCALE_MIN,
        NevisConfig.DISPLAY_SCALE_MAX
    )

/** 关于页顶部的应用展示：图标 + 应用名 + 版本胶囊。 */
@Composable
private fun AboutHero() {
    val context = LocalContext.current
    val versionText = remember {
        runCatching {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pi.longVersionCode
            } else {
                @Suppress("DEPRECATION") pi.versionCode.toLong()
            }
            "${pi.versionName} ($code)"
        }.getOrDefault("—")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 手表屏：上下各收 8dp，图标 88dp → 60dp
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 应用图标（自适应图标 → 必须走兼容层栅格化，原生 painterResource 会崩）
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                // 跟随「使用备用图标」：与桌面当前生效的图标保持同款
                painter = painterResourceCompat(
                    id = LauncherIconController.currentLauncherIconRes(context)
                ),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(40.dp)
            )
        }

        Text(
            text = stringResource(R.string.app_name),
            // 手表屏：headlineSmall(24sp) → titleLarge(22sp)
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Text(
                text = versionText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

// =====================================================================
// 底栏（不透明大色块）
// =====================================================================

@Composable
private fun BottomBar(
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val barColor = NevisBars.bottomBarColor()
    // ★ 导航栏沉浸（关键）：edge-to-edge 下，手势小白条落在 navigationBars 的 bottom
    //   inset 区。旧写法把 windowInsetsPadding 直接挂在 NavigationBar 上 —— 该 inset
    //   变成 NavigationBar「之外」的一圈 padding，底栏色块只画在 58dp 内容区，inset 区
    //   露出根部透明背景。
    //   修法：外层 Box 先铺底栏色 + 把 navigationBars(Bottom) 收进自身 padding，
    //   background/模糊 画满整个 Box（含 inset 区），NavigationBar 再叠在其上 —— 手势区
    //   与底栏连成一体，不再透明。inset 区同时挂空 tap 手势吃掉点击，避免穿透到底下列表。
    Box(
        modifier = modifier
            .fillMaxWidth()
            // ★ 不透明大色块（无模糊）：纯莫奈取色 barColor，铺满含 inset 的整个 Box。
            .background(barColor)
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
            )
            .pointerInput(Unit) { detectTapGestures { /* 吃掉手势区点击，避免穿透 */ } }
    ) {
        // ★ 底栏两套排布由布局模式开关切换（对齐 CSE / 紧凑小屏）：
        //   - 标准档：严格照搬 CSE v443 MainScreen 的 NavigationBar + NavigationBarItem ——
        //     label 用原生 Text(stringResource) 不自定义字号、栏高取 M3 默认 80dp。
        //   - 紧凑档：沿用 Nevis 原有 —— 64dp 栏高、label 统一 12sp/14sp 显式样式。
        //   ★ 取色两档统一（图标显式 tint + 五项 Colors）：紧凑档此前漏 tint/配色项，
        //     导致「开启紧凑布局后导航栏取色有问题」，已修复。
        //   两档都不设 alwaysShowLabel（默认 false）：选中页签才显示文字。
        val standard = BarMetrics.standard()
        NavigationBar(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (standard) 80.dp else BarMetrics.bottomBarHeight),
            // CSE 栏体恒透明，底色/模糊由外层壳（本例的 barColor 大色块）提供。
            containerColor = if (standard) Color.Transparent else barColor,
            tonalElevation = 0.dp
        ) {
            Tab.entries.forEachIndexed { index, tab ->
                val selected = current == index
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(index) },
                    icon = {
                        Icon(
                            painter = painterResourceCompat(
                                id = if (selected) tab.focusIcon else tab.icon
                            ),
                            contentDescription = stringResource(tab.labelRes),
                            // ★ 两档都显式染色：矢量自带固定填充，不指定 tint 时深色模式
                            //   下会残留黑/不可见（CSE v345 修复）。紧凑档此前漏了 tint
                            //   导致「开启紧凑布局后导航栏取色有问题」，这里按选中态取色。
                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    // 标准档：原生 Text，不自定义字号/行高（与 CSE 严格一致）。
                    // 紧凑档：显式统一 12sp / 14sp / 单行，避免不同语言的标签基线不齐。
                    label = {
                        if (standard) {
                            Text(stringResource(tab.labelRes))
                        } else {
                            Text(
                                text = stringResource(tab.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center,
                            )
                        }
                    },
                    // ★ 两档统一五项配色（紧凑档此前只给两项，未选中图标/文字落到
                    //   默认色 → 与莫奈底栏不同色）：选中=onSecondaryContainer，
                    //   未选中=onSurfaceVariant，指示器=secondaryContainer。
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                )
            }
        }
    }
}

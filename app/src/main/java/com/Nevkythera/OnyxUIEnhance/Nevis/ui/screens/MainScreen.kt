package com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.DevDiagRuntime
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LauncherIconController
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.HookRepairConfirmDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialogButton
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisBars
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.BarMetrics
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.LocalTopBarTouchCaptured
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.captureTopBarTouch
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.CouiFloatingNavBar
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.CouiNavTab
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.LocalNavBarScrollReporter
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberNavBarAutoHideState
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.RestartMenu
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.M3eWizardFigures
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.m3eMorphStatusDecoration
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.theme.m3eSeedTint
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisTheme
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberRebootRunner
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarSearchState
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.rememberSeedResult
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RomMonetBridge
import com.Nevkythera.OnyxUIEnhance.Nevis.util.RootManagerDetector
import com.Nevkythera.OnyxUIEnhance.Nevis.util.SystemUiRestarter
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.util.rememberAppIconPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    //   v300 起对齐 CSE 最新版（c299bb9）：三页常驻（beyondViewportPageCount=2，永不离屏
    //   销毁），**切页时不做任何复位** —— 页面切走保留原状、切回保持原样，topbar 折叠态
    //   与滚动位置、色块 alpha 天然同源，根治「切回旧页顶栏错位 + 色块脱钩」。
    //   旧 v299 的 pageResetSignal 在切页时把 scrollTo(0) 与 heightOffset=0 分帧强行归零，
    //   正是栏体/色块脱钩的根源，已整体移除（含三个页面函数的对应参数）。
    val pagerState = rememberPagerState(initialPage = PAGE_HOME, pageCount = { 3 })
    val pagerScope = rememberCoroutineScope()
    // ★ COUI 顶栏按钮按下期间独占触摸：pager 临时关闭用户滚动，保住 COUI 按钮的拖拽形变
    //   （对齐 CSE；不消费事件，仅 here 读信号）。M3E 按钮不写此位，恒为 false 不受影响。
    val topBarTouchCaptured = remember { mutableStateOf(false) }
    // ★ 悬浮底栏随容器滚动显隐的驱动（对齐 CSE）。滚动增量由各页 NevisPage 通过
    //   LocalNavBarScrollReporter 上报；切页时强制恢复显示，避免残留上滑隐藏态。
    //   COUI 原生 FloatingNavigationBar(visible) 内部自带 CSE 同款缩放淡入淡出弹簧
    //   （alpha response 0.2 / scale 0.8↔1 response 0.35 bounce 0.35 / 30px blur），
    //   这里只负责把 visible 按滚动方向翻转，动画交给原生控件，不重复实现。
    val navBarAutoHide = rememberNavBarAutoHideState()
    var page by remember { mutableIntStateOf(PAGE_HOME) }
    LaunchedEffect(pagerState.currentPage) {
        page = pagerState.currentPage
        navBarAutoHide.show()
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
                CompositionLocalProvider(
                    LocalTopBarTouchCaptured provides topBarTouchCaptured,
                    // ★ 各页 NevisPage 把滚动增量上报给底栏显隐状态（对齐 CSE）。
                    LocalNavBarScrollReporter provides { dy -> navBarAutoHide.onScroll(dy) },
                ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        // ★ 横向拉到边缘超限时露出的底色改为 Activity 背景色（跟随主题色设置），
                        //   而非页面底色的"中心色" surfaceContainer。此处在 NevisTheme 内，
                        //   COUI 下 background 桥接为 c.background。
                        .background(MaterialTheme.colorScheme.background),
                    // ★ COUI 顶栏按钮按下期间暂停用户滚动（读 LocalTopBarTouchCaptured），保住
                    //   COUI 按钮材质形变；抬起即恢复。M3E 下该位恒 false，行为不变。
                    userScrollEnabled = !topBarTouchCaptured.value,
                    // ★ 三页常驻（对齐 CSE c299bb9）：beyondViewportPageCount=2 让全部 3 页
                    //   始终组合、永不离屏销毁。这样顶栏的折叠态/滚动位置/色块 alpha 在切页
                    //   全程保持同源，切回来仍是离开时的原样 —— 不再用任何复位信号去强行
                    //   归零（那正是栏体错位 + 色块脱钩的根因）。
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
                            onRepairHooks = { hookRepairVisible = true },
                        )

                        PAGE_FEATURE -> FeaturePage(
                            onOpenRestartMenu = { restartMenuVisible = true },
                        )

                        else -> AboutPage(context = context)
                    }
                }
                }

                // 底栏：不透明大色块（莫奈取色）+ 导航条 inset
                BottomBar(
                    current = page,
                    // ★ COUI 悬浮底栏随滚动显隐（对齐 CSE 缩放淡入淡出）；M3E 底栏恒显不受影响。
                    visible = navBarAutoHide.visible,
                    // 点底栏切页：仍是横向平移 + 保留滑动手势；v299 按要求反馈改回非线性
                    // 「由快到慢」缓出曲线 SlideInEasing（CubicBezierEasing(0.05,0.7,0.1,1)），
                    // 起步快、末段柔和收住；时长保持 420ms。LinearEasing 匀速平移已弃用。
                    onSelect = { target ->
                        if (target != pagerState.currentPage) {
                            // 对齐 CSE：三页常驻，切页只做横向平移，不做任何滚动/顶栏复位。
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
                    onHotReload = { com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.startPendingScopes(context, hotReload = true) },
                    onRestartScopes = { com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.startPendingScopes(context, hotReload = false) },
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
        // ★ 首页不放重启按钮：这页没有任何会改动 hook 目标进程的配置项，
        //   点了也没东西可重载（此前恒为置灰状态）。需要重载的在「功能」页。
        isRestartAvailable = false,
        // ★ 界面风格切换入口已迁入「设定」页（Route.Preferences），主页顶栏不再显示。
        showThemeSwitch = false,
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
            // 左右外边距对齐同页其它卡片：COUI 下 SplicedColumnGroupCoui 用 16dp，
            // M3E 下 SegmentedColumn 用 8dp；垂直边距两种主题保持 6dp。
            .padding(
                horizontal = if (LocalAppUiStyle.current == AppUiStyle.COUI) 16.dp else 8.dp,
                vertical = 6.dp,
            )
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
    /** 非作用域入口的直达路由（如临时功能入口）；非空时点击优先走该路由。 */
    val route: com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route? = null,
)

/** 功能主页的入口卡片（四个作用域入口 + OnyxUI 修复入口）。 */
private val FEATURE_ENTRIES = listOf(
    FeatureEntry(ScopeTarget.SYSTEM_UI, R.string.feature_systemui, R.drawable.android),
    FeatureEntry(ScopeTarget.LAUNCHER, R.string.entry_launcher, R.drawable.home_outline),
    FeatureEntry(ScopeTarget.SETTINGS, R.string.entry_settings, R.drawable.settings_outline),
    FeatureEntry(ScopeTarget.DESKCLOCK, R.string.entry_deskclock, R.drawable.clock),
    // 严格对齐 0.2.47：原包 FEATURE_ENTRIES 只有上述 4 个入口，没有「系统框架」卡片。
    // system_server 作用域的功能（沉浸 / 下沉）改由控制中心页的开关控制。
    // OnyxUI 修复入口：按「状态栏 / QS 面板 / 其它」分组承载 ROM 修复开关，单项直控 hook 门控。
    FeatureEntry(
        ScopeTarget.SYSTEM_UI,
        R.string.entry_onyxui_fixes,
        R.drawable.android,
        route = com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.OnyxUiFixes,
    ),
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
    // ★ 界面风格已迁入「设定」页（Route.Preferences）。
    SearchSettingItem(NevisConfig.KEY_UI_THEME, R.string.ui_theme, R.string.ui_theme_desc),
    // ★ 主题色预设（搬自 NevaX），同在「设定」页。
    SearchSettingItem(NevisConfig.KEY_THEME_COLOR_PRESET, R.string.theme_color, R.string.theme_color_desc),
    // ★ 新卡片三处注册②：COUI 按压动效（仅 COUI 主题显示，设定页）。
    SearchSettingItem(NevisConfig.KEY_COUI_MD_RIPPLE, R.string.coui_md_ripple, R.string.coui_md_ripple_desc),
    // 控制中心（QuickSettingsActivity）
    SearchSettingItem(NevisConfig.KEY_MONET_QS_OPTIMIZE, R.string.monet_qs_optimize, R.string.monet_qs_optimize_desc),
    // 安卓17 样式 QS 磁贴展开卡片：与「莫奈取色优化」同组，功能页可直接搜到。
    SearchSettingItem(NevisConfig.KEY_QS_TILE_DETAIL_CARD, R.string.qs_tile_detail_card, R.string.qs_tile_detail_card_desc),
    // ★ 新卡片三处注册②：NevisQS 面板总门控与页内开关。
    SearchSettingItem(NevisConfig.KEY_NEVIS_QS_PANEL, R.string.nevis_qs_panel, R.string.nevis_qs_panel_desc),
    SearchSettingItem(NevisConfig.KEY_NEVIS_QS_TILE_STYLE, R.string.nevis_qs_tile_style, R.string.nevis_qs_tile_style_desc),
    SearchSettingItem(NevisConfig.KEY_M3E_QS_TILE_ICON, R.string.m3e_qs_tile_icon, R.string.m3e_qs_tile_icon_desc),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT,
        R.string.nevis_qs_tile_press_effect,
        R.string.nevis_qs_tile_press_effect_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE,
        R.string.nevis_qs_tile_corner_inactive,
        R.string.nevis_qs_tile_corner_inactive_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE,
        R.string.nevis_qs_tile_corner_active,
        R.string.nevis_qs_tile_corner_active_desc,
    ),
    SearchSettingItem(NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY, R.string.nevis_qs_tile_bg_inactive_opacity, null),
    SearchSettingItem(NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY, R.string.nevis_qs_tile_bg_active_opacity, null),
    SearchSettingItem(NevisConfig.KEY_NEVIS_QS_TILE_BG_STYLE, R.string.nevis_qs_tile_bg_style, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_BLUR, R.string.nevis_qs_glass_blur, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_BLUR_RADIUS, R.string.nevis_qs_glass_blur_radius, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_REFRACT, R.string.nevis_qs_glass_refract, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_RIM, R.string.nevis_qs_glass_rim, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_MAG, R.string.nevis_qs_glass_mag, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_CHROMA, R.string.nevis_qs_glass_chroma, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_TINT, R.string.nevis_qs_glass_tint, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_RIM_LIGHT, R.string.nevis_qs_glass_rim_light, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SPEC, R.string.nevis_qs_glass_spec, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SHADOW, R.string.nevis_qs_glass_shadow, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE, R.string.nevis_qs_glass_sample_scale, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SAMPLE_FPS, R.string.nevis_qs_glass_sample_fps, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY, R.string.nevis_qs_glass_scrim_opacity, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION, R.string.nevis_qs_glass_scrim_concentration, null),
    SearchSettingItem(NevisConfig.KEY_QS_GLASS_SCRIM_TONE, R.string.nevis_qs_glass_scrim_tone, null),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN,
        R.string.nevis_qs_status_bar_align,
        R.string.nevis_qs_status_bar_align_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET,
        R.string.nevis_qs_status_bar_offset_left,
        R.string.nevis_qs_status_bar_offset_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE,
        R.string.nevis_qs_status_bar_scale,
        R.string.nevis_qs_status_bar_scale_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT,
        R.string.nevis_qs_status_bar_height,
        R.string.nevis_qs_status_bar_height_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT,
        R.string.nevis_qs_status_bar_battery_percent,
        R.string.nevis_qs_status_bar_battery_percent_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE,
        R.string.nevis_qs_status_bar_battery_style,
        R.string.nevis_qs_status_bar_battery_style_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_DATE_ALIGN,
        R.string.nevis_qs_date_align,
        R.string.nevis_qs_date_align_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_DATE_OFFSET,
        R.string.nevis_qs_date_offset_left,
        R.string.nevis_qs_date_offset_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_SCRIM_OPACITY,
        R.string.nevis_qs_scrim_opacity,
        R.string.nevis_qs_scrim_opacity_desc,
    ),
    SearchSettingItem(
        NevisConfig.KEY_NEVIS_QS_SCRIM_CONCENTRATION,
        R.string.nevis_qs_scrim_concentration,
        R.string.nevis_qs_scrim_concentration_desc,
    ),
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
    SearchSettingItem(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT, R.string.pixel_clock_fade_out, R.string.pixel_clock_fade_out_desc),
    SearchSettingItem(NevisConfig.KEY_PIXEL_CLOCK_FADE_OUT_SCALE, R.string.pixel_clock_fade_out_scale, R.string.pixel_clock_fade_out_scale_desc),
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
    // ★ 新卡片三处注册②：下拉 / 收起动画类型（QSStylePage 内 dropdown 卡片；SystemUI）
    SearchSettingItem(NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE, R.string.entry_shade_anim, R.string.entry_shade_anim_desc),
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
    // ★ 新卡片三处注册②：OnyxUI 修复页（状态栏 / QS 面板 / 其它，单项直控门控）
    SearchSettingItem(NevisConfig.KEY_W527_STATUS_BAR_TAP_GUARD, R.string.w527_status_bar_tap_guard, R.string.w527_status_bar_tap_guard_desc),
    SearchSettingItem(NevisConfig.KEY_W527_QS_BOUNCE, R.string.w527_qs_bounce, R.string.w527_qs_bounce_desc),
    SearchSettingItem(NevisConfig.KEY_W527_QS_EDITOR, R.string.w527_qs_editor, R.string.w527_qs_editor_desc),
    SearchSettingItem(NevisConfig.KEY_W527_COLOR_FADE, R.string.w527_color_fade, R.string.w527_color_fade_desc),
    SearchSettingItem(NevisConfig.KEY_W527_RADIO_STATS, R.string.w527_radio_stats, R.string.w527_radio_stats_desc),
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
        override val key: String get() = entry.route?.toString() ?: entry.scope.scopeKey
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

@Suppress("DEPRECATION") // material3 版本已钉死：官方 SearchBar query 便捷重载即全屏形态，等价 inputField 重载
@OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class,
)
@Composable
private fun FeaturePage(
    onOpenRestartMenu: () -> Unit,
) {
    val context = LocalContext.current
    val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI
    val captured = LocalTopBarTouchCaptured.current

    // ★ 搜索：按主题分流。
    //   - COUI：官方 in-place 搜索（TopAppBarSearchBar 挂 NevisPage.barArea，标题让位、
    //     内容淡出、结果淡入，searchState 驱动整套过渡，对齐 NevaX 同款），即时过滤。
    //   - M3E：恢复历史的提交式胶囊 FeatureSearchBar（git HEAD 旧实现）——query 只是
    //     输入框草稿，逐字键入不触发结果重组；只有点搜索 / 回车才提交到 searchQuery。
    //     用户要求「M3E 搜索栏恢复成以前的状态」，故不再用 MD3 全屏 SearchBar。
    var query by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchState = rememberTopAppBarSearchState(active = searching)

    // 返回键：仅 COUI 的 in-place 搜索需要外层拦截（M3E 走提交式胶囊，无全屏 Dialog）。
    BackHandler(enabled = searching && isCoui) {
        searching = false
        query = ""
    }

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
    //   COUI 即时过滤取 query；M3E 提交式取 searchQuery（只有点搜索/回车才更新）。
    val q = (if (isCoui) query else searchQuery).trim()
    val scopeResults = remember(q) {
        if (q.isEmpty()) FEATURE_ENTRIES
        else FEATURE_ENTRIES.filter { safeString(context, it.labelRes).contains(q, ignoreCase = true) }
    }
    val settingResults = remember(q, isCoui) {
        if (q.isEmpty()) emptyList()
        else SETTING_SEARCH_INDEX.filter { item ->
            // 「紧凑布局」仅负责 M3E：COUI 下不显示开关，搜索结果也一并排除
            if (isCoui && item.key == NevisConfig.KEY_COMPACT_LAYOUT) return@filter false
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

    // 常态内容行：四个作用域入口（不随 query 过滤）。搜索态下这层由 NevisPage 淡出，
    // 过滤结果走独立的搜索结果层（COUI）/ SearchBar content（M3E），与 NevaX 同构。
    val normalRows = remember { FEATURE_ENTRIES.map { FeatureRow.Scope(it) } }

    // COUI 搜索胶囊升到状态栏正下方后，结果列表顶部要避开「状态栏 + 52dp 胶囊行」。
    val density = LocalDensity.current
    val statusBarDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }

    if (isCoui) {
        // ── COUI：官方 in-place 搜索（保留原样）──
        NevisPage(
            title = FEATURE_PAGE_TITLE,
            bottomSpacer = bottomBarHeight(),
            isRestartAvailable = true,
            restartEnabled = true,
            onRestartClick = onOpenRestartMenu,
            // 把搜索变形状态交给 NevisPage —— 标题淡出上移 / 常态内容淡出 / 结果淡入。
            couiSearchState = searchState,
            // 搜索栏放入顶栏下沿吸顶槽位（NevaX 的 topBarBottomContent 对应物）。
            barArea = {
                TopAppBarSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    expanded = searching,
                    onExpandedChange = { active ->
                        searching = active
                        if (!active) query = ""
                    },
                    cancelText = stringResource(R.string.feature_search_cancel),
                    label = stringResource(R.string.feature_search_hint),
                    modifier = Modifier.captureTopBarTouch(captured),
                )
            },
            // 搜索结果层：胶囊上浮后，结果从「状态栏 + 胶囊行」下方开始铺开。
            searchResultContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = statusBarDp + 60.dp,
                        bottom = 16.dp + bottomBarHeight(),
                    ),
                ) {
                    featureRows(rows, context, scopeIconMap, animate = false, isCoui = true)
                }
            },
            // ★ 走 LazyColumn 通道：只组合/渲染可见区域的卡片，屏幕外卡片不参与组合。
            lazyContent = {
                featureRows(normalRows, context, scopeIconMap, animate = true, isCoui = true)
            },
            content = {},
        )
    } else {
        // ── M3E：恢复历史的提交式胶囊搜索（git HEAD 旧实现）──
        //   FeatureSearchBar 作为列表首项随内容滚动；query 是草稿，只有点搜索 / 回车
        //   才提交到 searchQuery 驱动 rows 过滤。不再用 MD3 全屏 SearchBar（本轮曾改，
        //   用户要求「恢复成以前的状态」）。
        NevisPage(
            title = FEATURE_PAGE_TITLE,
            bottomSpacer = bottomBarHeight(),
            isRestartAvailable = true,
            restartEnabled = true,
            onRestartClick = onOpenRestartMenu,
            lazyContent = {
                item(key = "m3e_search_bar") {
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
                featureRows(rows, context, scopeIconMap, animate = true, isCoui = false)
            },
            content = {},
        )
    }
}

/**
 * 搜索结果 / 常态入口共用的结果行集合（[LazyListScope] 扩展）。
 *
 * 连接式圆角与首页 SegmentedColumn 同口径：首项上16、末项下16、中间全5、单卡全16；
 * 进出场用 LazyColumn 原生 [Modifier.animateItem] 淡入淡出（不再用嵌套 AnimatedContent，
 * 那正是此前概率性崩溃的根因）。[animate]=false 用于搜索态结果层（过渡由 COUI
 * searchState / M3E SearchBar 自己驱动，避免双重动画）。
 */
private fun LazyListScope.featureRows(
    rows: List<FeatureRow>,
    context: Context,
    scopeIconMap: Map<ScopeTarget, Painter?>,
    animate: Boolean,
    isCoui: Boolean,
) {
    if (isCoui) {
        // ★ COUI：四个入口是**一个卡片组**（对齐首页/关于页 SplicedColumnGroup 的 COUI 分支）：
        //   一张 COUI Card（cardBackground 底色 + squircle 大圆角）包住全部行，行间由
        //   CardListGroup 画官方分割线（COUIPreferenceItemDecoration），而不是四张独立卡片。
        //   CardListGroup 按行序解析 Head/Middle/Tail，BasicComponent 行自动带分割线与按压反馈。
        item(key = "feature_card_group") {
            CouiCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                cornerRadius = CardDefaults.CornerRadius,
            ) {
                CardListGroup(showDividers = true) {
                    rows.forEach { row ->
                        item(key = row.key) {
                            FeatureRowContent(row = row, context = context, scopeIconMap = scopeIconMap)
                        }
                    }
                }
            }
        }
        return
    }

    // M3E：沿用连接式分段卡片（首/末 16dp、中间 5dp、2dp 呼吸缝），逐行 animateItem。
    itemsIndexed(items = rows, key = { _, row -> row.key }) { index, row ->
        val baseModifier = Modifier
            .padding(horizontal = 8.dp)
            .padding(top = if (index == 0) 0.dp else 2.dp)
        val rowModifier = if (animate) {
            baseModifier.animateItem(fadeInSpec = tween(220), fadeOutSpec = tween(220))
        } else {
            baseModifier
        }
        Box(modifier = rowModifier) {
            // 连接处圆角必须与首页 SegmentedColumn 同口径下发 Top/Bottom 半径：
            // BaseWidget 现按这两个 Local 裁剪，若只下发旧 shape（已不用于裁剪），
            // 它们取默认 16dp → 每张卡全 16dp、连接处该 5dp 处错乱。
            val itemTopRadius = if (rows.size <= 1 || index == 0) 16.dp else 5.dp
            val itemBottomRadius =
                if (rows.size <= 1 || index == rows.size - 1) 16.dp else 5.dp
            CompositionLocalProvider(
                LocalSegmentedItemShape provides segmentedShape(index, rows.size),
                LocalSegmentedItemTopRadius provides itemTopRadius,
                LocalSegmentedItemBottomRadius provides itemBottomRadius,
            ) {
                FeatureRowContent(row = row, context = context, scopeIconMap = scopeIconMap)
            }
        }
    }
}

/**
 * 功能页搜索栏（M3E 恢复历史的提交式胶囊，对齐 git HEAD 旧实现）。
 *
 * 圆角胶囊输入框 + 右侧「清除 / 搜索」按钮。提交式：[query] 只是输入框草稿，逐字键入
 * 不触发结果列表重组；只有点搜索按钮 / 输入法回车（[ImeAction.Search]）才回调
 * [onSearch] 提交；[onClear] 同时清空草稿与已提交检索词。这是本轮改成 MD3 全屏
 * SearchBar 之前一直在用的实现，用户要求「恢复成以前的状态」故原样恢复。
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

/** 功能页结果行的具体内容（入口 / 搜索命中设置 / 无结果占位），COUI 与 M3E 两种外壳共用。 */
@Composable
private fun FeatureRowContent(
    row: FeatureRow,
    context: Context,
    scopeIconMap: Map<ScopeTarget, Painter?>,
) {
    when (row) {
        is FeatureRow.Scope -> FeatureEntryCardContent(
            entry = row.entry,
            context = context,
            icon = scopeIconMap[row.entry.scope],
        )
        is FeatureRow.Setting -> SettingResultCard(item = row.item, context = context)
        FeatureRow.NoResult -> OptionWidget(
            title = stringResource(R.string.search_no_result),
            showArrow = false,
            enabled = false,
            onClick = { },
        )
    }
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
        onClick = {
            val route = entry.route
            if (route != null) {
                com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.to(route)
            } else {
                launchScopeActivity(entry.scope)
            }
        },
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
 * 按作用域跳转到对应的二级页（单 Activity + Navigation3）。
 *
 * 纯单 Activity 架构：所有入口统一走 [NevisNav.to] 驱动 MainActivity 的 backStack，
 * 不再有独立 Activity / startActivity 兜底。
 */
private fun launchScopeActivity(scope: ScopeTarget) {
    com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.to(
        when (scope) {
            ScopeTarget.SYSTEM_UI -> com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.SystemUi
            ScopeTarget.LAUNCHER -> com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.Launcher
            ScopeTarget.SETTINGS -> com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.Settings
            ScopeTarget.DESKCLOCK -> com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.DeskClock
            ScopeTarget.SYSTEM_SERVER -> com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.Framework
        }
    )
}

// =====================================================================
// 关于页 —— 关于信息 + 应用配置
// =====================================================================

/**
 * 关于页：应用展示 + 作者 + 关于信息 + 底部「设定」入口。
 *
 * ★ 应用自身配置（语言 / 主题 / 取色 / 显示大小 / 界面风格等）已整体迁入
 *   独立的「设定」页（[com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.Preferences]）；
 *   本页只保留一个入口卡片，点击跳转到该页。
 */
@Composable
private fun AboutPage(
    context: Context,
) {
    // ★ 作者彩蛋触发：连续点击【模块作者】卡片 5 次打开 EasterEggActivity。
    //   连续 = 两次点击间隔 ≤ 1500ms，超时计数清零重数；达到 5 次即时打开并复位。
    var authorClicks by remember { mutableIntStateOf(0) }
    var lastAuthorClickMs by remember { mutableLongStateOf(0L) }

    NevisPage(
        title = stringResource(R.string.tab_about),
        bottomSpacer = bottomBarHeight(),
        // ★ M3E 关于页双图形：作为背景装饰层（落在页面底色之上、卡片之下），
        //   随列表滚动带阻尼上移并淡出。取色直接读 secondaryContainer（导航栏图标背景色块）。
        //   COUI 主题下不渲染这两个 md 图形（ColorOS 风格无此装饰）。
        backgroundContent = { scrollState ->
            if (LocalAppUiStyle.current != AppUiStyle.COUI) {
                M3eWizardFigures(Modifier.fillMaxSize(), scrollState = scrollState)
            }
        },
    ) {
        // ── 应用展示 ──
        AboutHero()

        // ── 作者（置顶）──
        SplicedColumnGroup(title = stringResource(R.string.group_author)) {
            entry("module_author") {
                OptionWidget(
                    iconRes = R.drawable.ic_avatar_author,
                    title = stringResource(R.string.module_author),
                    description = AUTHOR_NAME,
                    // 头像是彩色位图，染色会把它压成单色剪影；圆角矩形裁形
                    tintIcon = false,
                    iconSize = 40.dp,
                    iconCornerRadius = 12.dp,
                    // 头像作为卡片根 Box 的兄弟层，与标准图标槽同中心，文案仍与其他卡片对齐
                    iconOverlayAligned = true,
                    onClick = {
                        // ★ 连续 5 次点击触发作者彩蛋（EasterEggActivity）。
                        val now = System.currentTimeMillis()
                        if (now - lastAuthorClickMs > 1500L) authorClicks = 0
                        lastAuthorClickMs = now
                        authorClicks += 1
                        if (authorClicks >= 5) {
                            authorClicks = 0
                            com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.to(
                                com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.EasterEgg
                            )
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

        // ── 设定入口：应用自身配置整体迁入「设定」页（Route.Preferences）──
        SplicedColumnGroup(title = "") {
            entry("preferences") {
                OptionWidget(
                    title = stringResource(R.string.entry_preferences),
                    description = stringResource(R.string.entry_preferences_desc),
                    iconRes = R.drawable.settings_outline,
                    onClick = {
                        com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.to(
                            com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route.Preferences
                        )
                    }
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
    NevisDialog(
        onDismissRequest = onDismiss,
        title = title,
        summary = message,
        negative = if (showDontShowAgain && onDontShowAgain != null) {
            NevisDialogButton(
                stringResource(R.string.dont_show_again),
                { onDontShowAgain(); onDismiss() },
            )
        } else null,
        positive = NevisDialogButton(stringResource(R.string.ok), onDismiss, recommended = true),
    )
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
    modifier: Modifier = Modifier,
    /** COUI 悬浮底栏显隐（对齐 CSE 缩放淡入淡出）；M3E 分支忽略，恒显。 */
    visible: Boolean = true,
) {
    // ── COUI 17 分支（对齐 CSE）：COUI 原生悬浮胶囊底栏 ──
    // 原生控件自带 melt-ball 滑动/reorder/材质模糊 + 贴底 inset；provider 缺失时回退实色，不崩。
    // visible 交给原生 FloatingNavigationBar 驱动 CSE 17 显隐弹簧（alpha + scale + blur），
    // 由 NavBarAutoHideState 按容器滚动方向翻转（见 MainScreen 的 LocalNavBarScrollReporter）。
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        val couiTabs = Tab.entries.map { CouiNavTab(it.labelRes, it.icon, it.focusIcon) }
        CouiFloatingNavBar(
            tabs = couiTabs,
            selectedPage = current,
            onSelect = onSelect,
            modifier = modifier,
            visible = visible,
        )
        return
    }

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

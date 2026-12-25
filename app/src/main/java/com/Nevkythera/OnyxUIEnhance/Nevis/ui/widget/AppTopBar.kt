package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ComponentOverrideApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.LocalTwoRowsTopAppBarOverride
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TwoRowsTopAppBarOverride
import androidx.compose.material3.TwoRowsTopAppBarOverrideScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalThemeDepthSwitcher
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LauncherIconController
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.basic.IconButton as CouiIconButton
import io.github.suqi8.coui.kmp.basic.MarqueeText
import io.github.suqi8.coui.kmp.basic.ScrollBehavior as CouiScrollBehaviorType
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchState

/**
 * 顶栏按钮「独占触摸」开关 —— 由按钮在按下/抬起时写入，由外层 HorizontalPager 读取并
 * 临时关闭 `userScrollEnabled`（对齐 CSE）。
 *
 * 为什么不消费整串事件：COUI 的 `CouiIconButton.materialPanel` 内部 `couiTouchMotion` 在
 * `PointerEventPass.Final` 判定 `positionChangedIgnoreConsumed() && isConsumed` → ACTION_CANCEL，
 * 直接掐断 COUIMaterialEffect 的按压缩放 / 橡皮筋拖拽跟随 / 面积守恒形变。所以事件**不能**被消费；
 * 正确做法是让父级 pager 在按钮按下期间主动放弃滚动，事件仍完整送达按钮，形变与点击都由
 * COUI 原生处理。默认值 false（无 pager 场景，如二级 Activity），按钮照常用、不会缺 Provider 崩溃。
 */
val LocalTopBarTouchCaptured = compositionLocalOf<MutableState<Boolean>> {
    mutableStateOf(false)
}

/** 监听本按钮的按下串，按下时置位、抬起/取消时复位。全程不消费任何事件。 */
internal fun Modifier.captureTopBarTouch(captured: MutableState<Boolean>): Modifier =
    pointerInput(captured) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val pointerId = down.id
            captured.value = true
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) break
                }
            } finally {
                captured.value = false
            }
        }
    }

/**
 * 主题感知的顶栏图标按钮（对齐 CSE）：COUI 主题下用官方 COUI IconButton（ColorOS 17 圆形
 * 材质底 + 按压反馈，40dp），M3E 下用原生 IconButton。签名与原生一致，各调用点无需改动。
 * 按下期间通过 [LocalTopBarTouchCaptured] 通知外层 pager 放弃滚动，保住 COUI 按钮形变。
 */
@Composable
private fun TopBarIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * 重启按钮「作用域可用」一次性高亮脉冲进度（0..1）；<0 或到端点不绘制。
     * 高亮画在按钮自身 modifier 链最前（材质底之下、capture 之前），不新增任何
     * 布局/触摸父节点 —— 让按钮保持 actions Row 的直接子节点，与 CSE
     * ThemedIconButton 的触摸链完全同构（capture 直接挂在按钮根）。
     */
    rippleProgress: Float = -1f,
    content: @Composable () -> Unit,
) {
    val captured = LocalTopBarTouchCaptured.current
    val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI
    // 颜色须在组合上下文取（theme.colorScheme 是 @Composable），再传给 DrawScope。
    val rippleColor = if (isCoui) COUITheme.colorScheme.primary
                      else MaterialTheme.colorScheme.primary
    val decorated = if (rippleProgress > 0f && rippleProgress < 1f) {
        modifier.drawBehind {
            drawCircle(
                color = rippleColor.copy(alpha = 0.42f * (1f - rippleProgress)),
                radius = size.minDimension / 2f * (0.5f + 0.9f * rippleProgress),
            )
        }
    } else {
        modifier
    }
    val guarded = decorated.captureTopBarTouch(captured)
    if (isCoui) {
        CouiIconButton(onClick = onClick, modifier = guarded.size(40.dp), enabled = enabled, content = content)
    } else {
        IconButton(onClick = onClick, modifier = guarded, enabled = enabled, content = content)
    }
}

/**
 * 大标题顶栏 —— 外观是官方的 [LargeTopAppBar]，但标题动画换成
 * **单一标题连续平移 + 缩放**（框架默认是「大/小两个标题交叉淡入」）。
 *
 * 这三条约束继承自 CSE，全部保留：
 *
 *  1. **栏体恒全透明**：`containerColor` / `scrolledContainerColor` 都为透明 ——
 *     展开态大标题区不得有任何底色（iOS 同款），滚动后浮现的**色块**由兄弟节点
 *     （[NevisPage] 的 [barSurface]）负责。
 *  2. **`modifier` 不能直接传给 [LargeTopAppBar]**：框架会把调用方的 modifier
 *     并进那条带整栏垂直 `draggable` 的链（与 nestedScroll 抢手势，大标题行不渲染）。
 *     所以外面先包一层 `Box(modifier)`。
 *  3. **本组件不带任何背景**：背景由 [NevisPage] 的兄弟节点承包，这里只画文字与图标。
 *
 * ★ 相对 CSE 的改动：首页左上角不再用运行时合成的动态桌面图标
 *   （`DynamicLauncherIcon` 依赖已随 CSE 业务层一起剔除），改为直接显示模块图标。
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ComponentOverrideApi::class,
    ExperimentalFoundationApi::class,
)
@Composable
fun AppTopBar(
    title: String,
    /** M3E 分支的滚动行为（COUI 分支忽略）。 */
    scrollBehavior: TopAppBarScrollBehavior,
    /** COUI 分支的滚动行为（M3E 分支忽略），内部读 displayedHeightOffset 弹簧跟随。 */
    couiScrollBehavior: CouiScrollBehaviorType,
    modifier: Modifier = Modifier,
    isHomePage: Boolean = false,
    isBackAvailable: Boolean = false,
    onBackClick: () -> Unit = {},
    isRestartAvailable: Boolean = false,
    restartEnabled: Boolean = true,
    onRestartClick: () -> Unit = {},
    isMoreAvailable: Boolean = false,
    moreMenuContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {},
    /** 是否在顶栏显示「界面风格」切换入口（仅主页开启）。 */
    showThemeSwitch: Boolean = false,
    /** in-place 搜索态（对齐 NevaX / COUI 17 设置首页）；两套主题都接：COUI 走官方顶栏让位，M3E 走 graphicsLayer 让位。null = 普通顶栏。 */
    couiSearchState: TopAppBarSearchState? = null,
) {
    // ★ 重启按钮「作用域可用」高亮：读全局 pending tick（改了设置未应用）触发重组。
    //   AppTopBar 只被 NevisPage 一处调用，覆盖所有页面顶栏，故在此统一处理。
    val topBarContext = LocalContext.current
    // 当前 UI 风格：COUI 下顶栏标题改走 COUI 字体；主页顶栏提供快捷切换入口。
    val appUiStyle = LocalAppUiStyle.current
    val themeConfig = remember(topBarContext) { ConfigStore(XposedRepo.getInstance(topBarContext)) }
    val pendingTick = PendingStore.tick.value // 订阅：pending 增删时重组
    val scopeAvailable = if (isRestartAvailable) {
        PendingStore.count(XposedRepo.getInstance(topBarContext)) > 0
    } else false
    // 一次性高亮 ripple：从「不可用 → 可用」的跳变沿触发；进入页面即已可用不重播。
    val restartRipple = remember { Animatable(0f) }
    var lastScopeAvailable by remember { mutableStateOf(false) }
    LaunchedEffect(scopeAvailable, pendingTick) {
        if (scopeAvailable && !lastScopeAvailable) {
            restartRipple.snapTo(0f)
            restartRipple.animateTo(1f, animationSpec = tween(560, easing = FastOutSlowInEasing))
        }
        lastScopeAvailable = scopeAvailable
    }

    // ★ 约束 2：modifier 退到外层包裹。
    Box(modifier = modifier) {
        val isCoui = appUiStyle == AppUiStyle.COUI
        // ★ COUI 顶栏按钮尺寸统一交给 TopBarIconButton 内的 CouiIconButton 官方默认
        //   （与右侧重启菜单按钮完全一致，不显式传 size）；M3E 仍按 BarMetrics 档位。
        //   此前 COUI 下传 BarMetrics.actionButtonSize 会把按钮顶到 48dp，与重启按钮 40dp 不一致。
        val actionButtonModifier = if (isCoui) Modifier else Modifier.size(BarMetrics.actionButtonSize)

        // 导航位 / 动作区两条分支共用，逻辑单一来源（对齐 CSE：避免两套主题按钮行为漂移）。
        val navigationSlot: @Composable () -> Unit = {
            if (isHomePage) {
                // 跟随「使用备用图标」：桌面当前显示哪个图标，应用内顶栏就显示哪个。
                val navContext = LocalContext.current
                val navIconRes = LauncherIconController.currentLauncherIconRes(navContext)
                val standard = BarMetrics.standard()
                Box(
                    modifier = Modifier
                        .padding(
                            start = if (standard) 4.dp else 6.dp,
                            end = if (standard) 4.dp else 2.dp,
                        )
                        .size(if (standard) 34.dp else 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResourceCompat(id = navIconRes),
                        contentDescription = null
                    )
                }
            }
            if (isBackAvailable) {
                TopBarIconButton(
                    onClick = onBackClick,
                    modifier = actionButtonModifier
                ) {
                    Icon(
                        painter = painterResourceCompat(id = R.drawable.arrow_back),
                        contentDescription = stringResource(R.string.back),
                        tint = if (isCoui) COUITheme.colorScheme.labelPrimary
                               else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        val actionsSlot: @Composable RowScope.() -> Unit = {
            // ★ 主题切换入口：主页顶栏提供 M3E ↔ COUI 快捷切换（与设置页同配置/同重建逻辑）。
            if (showThemeSwitch) {
                // 景深过场宿主（CSE 同款）；onClick 非 Composable，故在此组合上下文先取。
                val depthSwitcher = LocalThemeDepthSwitcher.current
                TopBarIconButton(
                    onClick = {
                        val next = if (themeConfig.uiTheme.value == NevisConfig.UI_THEME_COUI)
                            NevisConfig.UI_THEME_M3E else NevisConfig.UI_THEME_COUI
                        val applyChange = {
                            themeConfig.setUiTheme(next)
                            com.Nevkythera.OnyxUIEnhance.Nevis.recreateAllForTheme()
                        }
                        if (depthSwitcher != null) {
                            depthSwitcher.switch(applyChange, recreateAfter = true)
                        } else {
                            applyChange()
                        }
                    },
                    modifier = actionButtonModifier
                ) {
                    Icon(
                        painter = painterResourceCompat(id = R.drawable.format_color_fill),
                        contentDescription = stringResource(R.string.ui_theme),
                        tint = if (isCoui) COUITheme.colorScheme.labelPrimary
                               else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (isMoreAvailable) {
                var moreExpanded by remember { mutableStateOf(false) }
                Box {
                    TopBarIconButton(
                        onClick = { moreExpanded = true },
                        modifier = actionButtonModifier
                    ) {
                        Icon(
                            painter = painterResourceCompat(id = R.drawable.more_vert),
                            contentDescription = stringResource(R.string.more),
                            tint = if (isCoui) COUITheme.colorScheme.labelPrimary
                                   else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(
                        expanded = moreExpanded,
                        onDismissRequest = { moreExpanded = false }
                    ) {
                        moreMenuContent()
                    }
                }
            }
            if (isRestartAvailable) {
                // ★ 对齐 CSE：按钮本体直接作为 actions Row 的子节点，不再外包任何
                //   Box，也不显式传 size —— captureTopBarTouch 直接挂在按钮根，
                //   左右拖拽/横滑的触摸链与 CSE ThemedIconButton 完全同构，不被 pager 抢走。
                //   pending 高亮改由 TopBarIconButton 内部 drawBehind 绘制（见 rippleProgress）。
                TopBarIconButton(
                    onClick = onRestartClick,
                    enabled = restartEnabled,
                    rippleProgress = restartRipple.value,
                ) {
                    Icon(
                        painter = painterResourceCompat(id = R.drawable.refresh),
                        contentDescription = stringResource(R.string.restart_menu_title),
                        tint = if (isCoui) {
                            if (restartEnabled) COUITheme.colorScheme.labelPrimary
                            else COUITheme.colorScheme.labelTertiary.copy(alpha = 0.4f)
                        } else {
                            if (restartEnabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }

        if (isCoui) {
            // ★ COUI：CSE 官方顶栏几何（CouiMarqueeTopBar）—— 复刻官方 TopAppBar 的
            //   measure/placement，标题用官方 MarqueeText，读 displayedHeightOffset 弹簧值；
            //   栏体透明，磨砂/色块仍由 NevisPage 的兄弟节点承包。
            CouiMarqueeTopBar(
                title = title,
                navigationIcon = navigationSlot,
                actions = actionsSlot,
                scrollBehavior = couiScrollBehavior,
                searchState = couiSearchState,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
        CompositionLocalProvider(
            LocalTwoRowsTopAppBarOverride provides SingleSlidingTitleOverride
        ) {
            // ★ in-place 搜索让位（对齐 COUI 官方 TopAppBar）：搜索激活时标题/图标淡出、
            //   上移并缩小，为上浮的搜索胶囊让位。COUI 分支由 CouiMarqueeTopBar 内部处理，
            //   M3E 这里用 graphicsLayer 读同一 searchState 的 progress/contentAlpha 复刻。
            val searchAlpha = couiSearchState?.contentAlpha ?: 1f
            val searchProgress = couiSearchState?.progress ?: 0f
            val searchTravelPx = with(LocalDensity.current) { 57.dp.toPx() }
            val searchChrome: Modifier = Modifier.graphicsLayer {
                alpha = searchAlpha
                val scale = 0.8f + 0.2f * searchAlpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin.Center
                translationY = -searchTravelPx * searchProgress
            }
            LargeTopAppBar(
                title = {
                    // 不指定字号，沿用框架通过 CompositionLocal 下发的样式 ——
                    // 真正决定字号/位置的是下面的 override。
                    //
                    // ★ 所有 Activity 的大标题统一跑马灯：basicMarquee 只在「文字宽 >
                    //   可用宽」时循环横向滚动，短标题保持静止；wrapContentWidth 让
                    //   标题控件宽度随文本自适应，不强行铺满整栏。overflow 必须改成
                    //   Clip —— 用 Ellipsis 会先把长标题截断成「…」再滚，看不到全文。
                    //
                    // ★ 标题变更时做交叉淡入淡出（fade out 旧 → fade in 新）：
                    //   首页入场动画（"Dream goes on" → "Nevis"）即依赖此过渡；
                    //   页签间切换标题也一并获得平滑淡入淡出。
                    AnimatedContent(
                        targetState = title,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(320)) togetherWith
                                fadeOut(animationSpec = tween(320))
                        },
                        label = "topbar_title_crossfade"
                    ) { targetTitle ->
                        Text(
                            text = targetTitle,
                            style = LocalTextStyle.current,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .wrapContentWidth()
                                .basicMarquee(iterations = Int.MAX_VALUE)
                                .then(searchChrome),
                        )
                    }
                },
                navigationIcon = { Box(searchChrome) { navigationSlot() } },
                actions = { Row(searchChrome) { actionsSlot() } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    // 显式给内容色：默认值是 Unspecified，落到 Icon 上就是"用矢量图
                    // 自带的固定填充色"（arrow_back 是白色），深浅模式下都不会反转。
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                scrollBehavior = scrollBehavior
            )
        }
        }
    }
}

/** 大标题展开态与折叠态的横向起点。 */
private val TitleExpandedStart = 16.dp
private val TitleCollapsedGap = 12.dp

/**
 * [TextUnit] 线性插值。
 *
 * 不用 `androidx.compose.ui.text.lerp(TextStyle, …)`：它是库内 `internal`，
 * 应用侧引用会编译报 Unresolved。
 */
private fun lerpTextUnit(start: TextUnit, stop: TextUnit, fraction: Float): TextUnit =
    TextUnit(
        start.value + (stop.value - start.value) * fraction,
        start.type,
    )

/**
 * 把框架默认的「两个标题交叉淡入」换成「**一个**标题连续平移 + 缩放」。
 *
 * 骨架仍是两行（高度结构必须与框架一致，否则 `heightOffsetLimit` 反推不准）：
 *
 * ```
 * y = 0          ── 栏顶
 * y = S          ── 折叠行（高 64dp，内容不随滚动平移）
 * y = S + 64dp   ── 展开行（高 88dp，随 heightOffset 收缩）
 * y = S + 152dp  ── 栏底（展开态）        S = statusBar 高
 * ```
 *
 * 标题**放在折叠行里**：折叠态由 `Row(CenterVertically)` 天然保证像素级正确，
 * 展开态只是相对这个基准的位移量（不做绝对 y 推导 —— 那要同时猜对 inset、
 * 行高、字体 leading，必错）。
 *
 * 位置与字号全部走 `graphicsLayer`（draw 阶段）：**零重组、零重新排版**；
 * 文字只按展开态字号排版一次，折叠态的缩放由 GPU `scaleX/scaleY` 得到 ——
 * 逐帧插值字号会触发重新整形 + 光栅化，肉眼就是文字「哆嗦」。
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ComponentOverrideApi::class,
)
private object SingleSlidingTitleOverride : TwoRowsTopAppBarOverride {

    @Composable
    override fun TwoRowsTopAppBarOverrideScope.TwoRowsTopAppBar() {
        val density = LocalDensity.current
        val behavior = scrollBehavior ?: return

        // ★ 两套布局共用同一份 [BarMetrics]（与 [NevisPage] 顶部留白严格一致）：
        //   - 标准 Material3（CSE 对齐，默认）：折叠 64dp / 展开 152dp / 底距 28dp，
        //     字号 headlineMedium(28sp) → titleLarge，折叠态不缩放（CSE 口径）。
        //   - 紧凑小屏：折叠 52dp / 展开 96dp / 底距 12dp，字号 titleLarge(22sp)，
        //     折叠态再按 0.9 倍缩小一点点。
        val standard = BarMetrics.standard()
        // ★ COUI 主题下大标题改用 COUI 字体（ColorOS 17 观感）；M3E 保持原样。
        //   COUI headlineL = 28sp sans-serif-medium，与 standard 档 headlineMedium 同尺寸。
        val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI
        val largeStyle: TextStyle = if (isCoui) {
            COUITheme.textStyles.headlineL
        } else if (standard) {
            MaterialTheme.typography.headlineMedium
        } else {
            MaterialTheme.typography.titleLarge
        }
        val compactFactor = if (standard || isCoui) 1f else 0.9f
        val smallStyle: TextStyle = if (isCoui) {
            // COUI 折叠态小标题（18sp），缩放比由 largeStyle/smallStyle 字号推出。
            COUITheme.textStyles.headlineS
        } else if (standard) {
            MaterialTheme.typography.titleLarge
        } else {
            largeStyle.copy(
                fontSize = largeStyle.fontSize * compactFactor,
                lineHeight = if (largeStyle.lineHeight.isSp) largeStyle.lineHeight * compactFactor
                else largeStyle.lineHeight,
            )
        }

        val collapsedPx = with(density) { BarMetrics.collapsedBarHeight.toPx() }
        val expandedPx = with(density) { BarMetrics.expandedBarHeight.toPx() }

        // ★ 折叠距离判断（紧凑档被破坏的根因修复）：
        //   折叠区间 [heightOffsetLimit, 0] 必须严格由当前布局几何量决定 ——
        //   limit = -(展开高 - 折叠高)。原 onSizeChanged 用框架公式
        //   `heightOffsetLimit = -(size.height - heightOffset)` 反推，在本 override 里
        //   .height() 把 Spacer 实测高钉死为常量 fullH，这个反推就退化成
        //   -(fullH - heightOffset)：切档瞬间 heightOffset 还停在旧档位的值（非 0），
        //   于是 limit 被算错（例如标准→紧凑时 heightOffset=-88px、fullH=44dp，
        //   反推出 -(44 - (-88)) = -132px 而非 -44px），collapsedFraction 随之错乱。
        //   这里在组合期按当前档位显式下发 limit，并把越界的 heightOffset 夹回新区间；
        //   布局档位一变（standard 取反值）即重算，彻底与「切换时的旧 offset」解耦。
        val collapseDistancePx = -(expandedPx - collapsedPx)
        LaunchedEffect(standard, collapseDistancePx) {
            behavior.state.heightOffsetLimit = collapseDistancePx
            val current = behavior.state.heightOffset
            if (current !in collapseDistancePx..0f) {
                behavior.state.heightOffset = current.coerceIn(collapseDistancePx, 0f)
            }
        }

        // 导航位的实测右缘（px）：图标自带 padding，「宽度」与「右缘 x」不等，
        // 用宽度推会把标题摆到图标里面。
        var iconRightPx by remember { mutableStateOf(0f) }

        // 位移量（相对「标题 Box 基准位」= 紧跟在图标之后）：
        //   展开 x = 16dp（与页面内容左内边距对齐）
        //   折叠 x = 图标右缘 + 12dp（停在图标右边，不重叠）
        val dxAt = { t: Float ->
            val xExpanded = with(density) { TitleExpandedStart.toPx() }
            val xCollapsed = iconRightPx + with(density) { TitleCollapsedGap.toPx() }
            (xExpanded + (xCollapsed - xExpanded) * t) - iconRightPx
        }

        // 展开态行高（px）：文字恒以展开态字号排版，Row 按它居中。
        val largeLinePx = with(density) {
            if (largeStyle.lineHeight.isSp) largeStyle.lineHeight.toPx()
            else largeStyle.fontSize.toPx()
        }

        // 插值后的行高，供「摆放用的盒高」与「实际渲染行高」共用，避免错位。
        val lerpedLineHeightPx = { t: Float ->
            val sp = if (largeStyle.lineHeight.isSp && smallStyle.lineHeight.isSp) {
                lerpTextUnit(largeStyle.lineHeight, smallStyle.lineHeight, t)
            } else {
                lerpTextUnit(largeStyle.fontSize, smallStyle.fontSize, t)
            }
            with(density) { sp.toPx() }
        }

        // 排版盒 top：两端都取框架下发的几何量，不做「标定值」。
        //   展开 = expandedHeight − titleBottomPadding − boxH  （= M3 原版 28dp 底距）
        //   折叠 = collapsedHeight/2 − boxH/2                  （折叠行内居中）
        val bottomPadPx = with(density) { BarMetrics.titleBottomPadding.toPx() }
        val boxTopExpanded = expandedPx - bottomPadPx
        val boxTopCollapsed = collapsedPx / 2f
        val boxTopAt = { t: Float, boxH: Float ->
            val a = boxTopExpanded - boxH
            val b = boxTopCollapsed - boxH / 2f
            a + (b - a) * t
        }

        Box(
            modifier = modifier
                .drawBehind { drawRect(color = colors.containerColor) }
                // ★ 防点击穿透：内容滚动后会平移到顶栏背后（NevisPage 的三层
                //   兄弟结构），顶栏容器原先没有任何指针输入，点击标题/空白区
                //   会落到底下列表卡片上。这里挂一个**空 tap 手势**：
                //   - 完整"点击"（按下→抬起，无滑动）被消费 → 不再透传；
                //   - 拖动不消费 → 背后内容的滚动、顶栏自身的折叠手势照常。
                //   子级（返回 / 重启等 IconButton）在 main pass 先于本容器
                //   收到事件，不受影响。
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics { isTraversalGroup = true }
        ) {
            // ── 折叠行：导航位 + 唯一那个标题 + 动作按钮 ──
            Row(
                modifier = Modifier
                    .windowInsetsPadding(windowInsets)
                    .fillMaxWidth()
                    .height(BarMetrics.collapsedBarHeight)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // `actions` 的类型是 `@Composable RowScope.() -> Unit`，而它现在被包在
                // Box 里（隐式接收者是 BoxScope），Kotlin 不会自动调整 —— 显式传。
                val rowScope = this
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            val p = coords.positionInParent()
                            iconRightPx = p.x + coords.size.width
                        }
                ) { navigationIcon() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            val t = behavior.state.collapsedFraction.coerceIn(0f, 1f)
                            val lineH = lerpedLineHeightPx(t)
                            translationX = dxAt(t)
                            // translationY 是**增量**：本节点被 Row 按测量高度
                            // (largeLinePx) 居中，得先减掉那个默认盒顶。
                            val defaultTop = (collapsedPx - largeLinePx) / 2f
                            translationY = boxTopAt(t, lineH) - defaultTop
                            // GPU 等比缩放替代逐帧改字号。
                            val s = lerpTextUnit(largeStyle.fontSize, smallStyle.fontSize, t)
                                .value / largeStyle.fontSize.value
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0f)
                        },
                ) {
                    CompositionLocalProvider(
                        LocalTextStyle provides largeStyle,
                        LocalContentColor provides colors.titleContentColor,
                    ) {
                        title()
                    }
                }

                Box { with(rowScope) { actions() } }
            }

            // ── 展开行：纯占位，高度随 heightOffset 收缩；折叠距离由上面按几何量下发 ──
            Spacer(
                modifier = Modifier
                    .windowInsetsPadding(windowInsets.only(WindowInsetsSides.Horizontal))
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val fullH = (expandedPx - collapsedPx).toInt()
                        val off = behavior.state.heightOffset
                        val h = (fullH + off).toInt().coerceAtLeast(0)
                        val placeable =
                            measurable.measure(Constraints.fixed(constraints.maxWidth, fullH))
                        layout(constraints.maxWidth, h) { placeable.place(0, 0) }
                    }
                    .height(BarMetrics.expandedBarHeight - BarMetrics.collapsedBarHeight)
                    .onSizeChanged {
                        // ★ 不用框架的 -(size.height - heightOffset) 反推：本 Spacer 的
                        //   实测高被 .height() 钉死为常量 fullH，反推在 heightOffset≠0
                        //   时（切档瞬间尤其）会把 limit 算错。统一按下发的几何距离取值，
                        //   与上面的 LaunchedEffect 口径一致。
                        behavior.state.heightOffsetLimit = collapseDistancePx
                    }
            )
        }
    }
}

/**
 * COUI 大标题栏（对齐 CSE 最新版官方实现）—— 几何照官方 COUI `TopAppBar` 的
 * TopAppBarLayout 复刻，标题换成官方 [MarqueeText]，读 `displayedHeightOffset` 弹簧值。
 *
 * 不叠加额外 translationY/scale：官方布局已在 measure/placement 阶段把大标题从展开位
 * morph 到折叠位，手写图层会二次位移，正是「顶栏位移显示问题」的根因。
 *
 * 这是 COUI 主题下「官方顶栏」与旧的「M3E LargeTopAppBar 套 COUI 字体」的本质区别。
 */
@Composable
private fun CouiMarqueeTopBar(
    title: String,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    scrollBehavior: CouiScrollBehaviorType,
    modifier: Modifier = Modifier,
    /** 搜索态：激活时标题/图标淡出并上移缩小，为上浮的搜索胶囊让位（对齐 COUI 官方 TopAppBar）。 */
    searchState: TopAppBarSearchState? = null,
) {
    val density = LocalDensity.current
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    val state = scrollBehavior.state
    val couiDefaults = io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
    val largeFontSize = couiDefaults.largeTitleFontSize()
    val smallFontSize = with(density) { couiDefaults.SmallTitleTextSize.toSp() }
    val largeStyle = TextStyle(fontSize = largeFontSize, fontWeight = FontWeight.SemiBold)
    val smallStyle = TextStyle(fontSize = smallFontSize, fontWeight = FontWeight.Medium)
    val titleColor = COUITheme.colorScheme.labelPrimary

    Layout(
        content = {
            Box(Modifier.layoutId("navigationIcon")) { navigationIcon() }
            Box(Modifier.layoutId("title")) {
                MarqueeText(text = title, color = titleColor, style = smallStyle)
            }
            Box(Modifier.layoutId("largeTitle")) {
                MarqueeText(text = title, color = titleColor, style = largeStyle)
            }
            Box(Modifier.layoutId("actionIcons")) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(couiDefaults.ActionItemSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        },
        modifier = modifier
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)),
    ) { measurables, constraints ->
        val navigationPlaceable = measurables
            .first { it.layoutId == "navigationIcon" }
            .measure(constraints.copy(minWidth = 0, minHeight = 0))
        val actionPlaceable = measurables
            .first { it.layoutId == "actionIcons" }
            .measure(constraints.copy(minWidth = 0, minHeight = 0))

        val tierPadding = couiDefaults
            .horizontalPadding(constraints.maxWidth.toDp(), windowHeightPx.toDp())
            .roundToPx()
        val navigationIconPaddingPx = tierPadding
        val actionIconPaddingPx = tierPadding
        val titlePaddingPx = tierPadding

        val hasNavigationIcon = navigationPlaceable.width > 0
        val hasActions = actionPlaceable.width > 0
        val collapsedTitleX = if (hasNavigationIcon) {
            navigationIconPaddingPx + navigationPlaceable.width +
                couiDefaults.NavigationIconGap.roundToPx()
        } else {
            titlePaddingPx
        }
        val collapsedTitleEnd = if (hasActions) {
            constraints.maxWidth - actionIconPaddingPx - actionPlaceable.width -
                couiDefaults.ActionIconGap.roundToPx()
        } else {
            constraints.maxWidth - titlePaddingPx
        }
        val collapsedTitleMaxWidth = (collapsedTitleEnd - collapsedTitleX).coerceAtLeast(0)
        val largeTitleMaxWidth = (constraints.maxWidth - 2 * titlePaddingPx).coerceAtLeast(0)

        val collapsedTitlePlaceable = measurables
            .first { it.layoutId == "title" }
            .measure(constraints.copy(minWidth = 0, maxWidth = collapsedTitleMaxWidth, minHeight = 0))
        val largeTitlePlaceable = measurables
            .first { it.layoutId == "largeTitle" }
            .measure(constraints.copy(minWidth = 0, maxWidth = largeTitleMaxWidth, minHeight = 0))

        val collapsedHeightPx = with(density) { couiDefaults.CollapsedHeight.roundToPx() }
        val expandedHeightPx = with(density) { couiDefaults.ExpandedHeight.roundToPx() }
        val expansionPx = (expandedHeightPx - collapsedHeightPx).coerceAtLeast(0)
        val limit = -expansionPx.toFloat()
        if (state.heightOffsetLimit != limit) state.heightOffsetLimit = limit

        val rawOffset = runCatching { state.displayedHeightOffset }
            .getOrNull()
            ?.takeIf { it.isFinite() }
            ?: 0f
        val offsetPx = rawOffset.roundToInt()
        val collapseFraction = if (expansionPx > 0) {
            (abs(offsetPx.toFloat()) / expansionPx.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val easedFraction = CollapsingTitleEasing.transform(collapseFraction)
        val verticalCenter = collapsedHeightPx / 2
        val collapsedTitleY = verticalCenter - collapsedTitlePlaceable.height / 2
        val largeTitleTop = with(density) { couiDefaults.LargeTitleTopPadding.roundToPx() }
        val collapsedTitleScale = (smallFontSize.value / largeFontSize.value).coerceIn(0f, 1f)
        val largeTitleScale = lerpFloat(1f, collapsedTitleScale, easedFraction)
        val largeTitleX = lerpFloat(
            titlePaddingPx.toFloat(),
            collapsedTitleX.toFloat(),
            easedFraction,
        )
        val largeTitleY = lerpFloat(
            largeTitleTop.toFloat(),
            (collapsedTitleY + expansionPx).toFloat(),
            easedFraction,
        ) + offsetPx
        val barHeight = (expandedHeightPx + offsetPx).coerceAtLeast(collapsedHeightPx)
        val collapsed = collapseFraction >= CollapsedTitleSwapFraction
        val pivotX = if (layoutDirection == LayoutDirection.Rtl) 1f else 0f

        // ★ 搜索变形（对齐 COUI 官方 TopAppBarLayout 的 animToEdit）：标题/图标淡出、
        //   上移并缩小，为上浮到状态栏下方的搜索胶囊让位。胶囊本身走 NevisPage.barArea
        //   吸顶槽位，这里只处理标题区，故 layoutHeight 保持不变（避免内容与栏体脱钩）。
        val searchProgress = searchState?.progress ?: 0f
        val searchAlpha = searchState?.contentAlpha ?: 1f
        val titleShift = -(with(density) { TopAppBarSearchDefaults.TitleTravel.toPx() } * searchProgress).roundToInt()
        val titleSearchScale = lerpFloat(TopAppBarSearchDefaults.TitleEndScale, 1f, searchAlpha)

        layout(constraints.maxWidth, barHeight) {
            largeTitlePlaceable.placeRelativeWithLayer(
                x = largeTitleX.roundToInt(),
                y = largeTitleY.roundToInt() + titleShift,
            ) {
                transformOrigin = TransformOrigin(pivotX, 0f)
                scaleX = largeTitleScale * titleSearchScale
                scaleY = largeTitleScale * titleSearchScale
                alpha = searchAlpha * if (collapsed) 0f else 1f
            }
            collapsedTitlePlaceable.placeRelativeWithLayer(
                x = collapsedTitleX,
                y = collapsedTitleY + titleShift,
            ) {
                transformOrigin = TransformOrigin(pivotX, 0f)
                scaleX = titleSearchScale
                scaleY = titleSearchScale
                alpha = searchAlpha * if (collapsed) 1f else 0f
            }
            navigationPlaceable.placeRelativeWithLayer(
                x = navigationIconPaddingPx,
                y = verticalCenter - navigationPlaceable.height / 2 + titleShift,
            ) { alpha = searchAlpha }
            actionPlaceable.placeRelativeWithLayer(
                x = constraints.maxWidth - actionIconPaddingPx - actionPlaceable.width,
                y = verticalCenter - actionPlaceable.height / 2 + titleShift,
            ) { alpha = searchAlpha }
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private val CollapsingTitleEasing = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)
private const val CollapsedTitleSwapFraction = 0.9999f

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LauncherIconController
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R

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
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    isHomePage: Boolean = false,
    isBackAvailable: Boolean = false,
    onBackClick: () -> Unit = {},
    isRestartAvailable: Boolean = false,
    restartEnabled: Boolean = true,
    onRestartClick: () -> Unit = {},
    isMoreAvailable: Boolean = false,
    moreMenuContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {},
) {
    // ★ 重启按钮「作用域可用」高亮：读全局 pending tick（改了设置未应用）触发重组。
    //   AppTopBar 只被 NevisPage 一处调用，覆盖所有页面顶栏，故在此统一处理。
    val topBarContext = LocalContext.current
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
        CompositionLocalProvider(
            LocalTwoRowsTopAppBarOverride provides SingleSlidingTitleOverride
        ) {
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
                                .basicMarquee(iterations = Int.MAX_VALUE),
                        )
                    }
                },
                navigationIcon = {
                    if (isHomePage) {
                        // 跟随「使用备用图标」：桌面当前显示哪个图标，
                        // 应用内顶栏就显示哪个（与 CSE 的 AppTopBar 同口径）。
                        val navContext = LocalContext.current
                        val navIconRes = LauncherIconController.currentLauncherIconRes(navContext)
                        // ★ 标准 Material3（CSE）档：图标 34dp + start/end 各 4dp；
                        //   紧凑档保留 Nevis 的 24dp + start 6 / end 2。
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
                        IconButton(
                            onClick = onBackClick,
                            // 手表屏：官方 48dp 触摸区在 410px 宽的屏上过肥
                            modifier = Modifier.size(BarMetrics.actionButtonSize)
                        ) {
                            Icon(
                                painter = painterResourceCompat(id = R.drawable.arrow_back),
                                contentDescription = stringResource(R.string.back),
                                // 必须显式染色：arrow_back 自带的是固定深色填充，
                                // 不指定 tint 时深色模式下就是个黑箭头（看不见）。
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                actions = {
                    if (isMoreAvailable) {
                        var moreExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(
                                onClick = { moreExpanded = true },
                                modifier = Modifier.size(BarMetrics.actionButtonSize)
                            ) {
                                Icon(
                                    painter = painterResourceCompat(id = R.drawable.more_vert),
                                    contentDescription = stringResource(R.string.more),
                                    tint = MaterialTheme.colorScheme.onSurface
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
                        // ★ 作用域可用时播放一次高亮 ripple：扩散 + 淡出的莫奈色环，
                        //   画在图标背后，不挡点击；动画值由上面 LaunchedEffect 驱动。
                        val rp = restartRipple.value
                        Box(
                            modifier = Modifier.size(BarMetrics.actionButtonSize),
                            contentAlignment = Alignment.Center
                        ) {
                            if (rp > 0f && rp < 1f) {
                                Box(
                                    Modifier
                                        .size(BarMetrics.actionButtonSize * (0.5f + 0.9f * rp))
                                        .clip(CircleShape)
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.42f * (1f - rp))
                                        )
                                )
                            }
                            IconButton(
                                onClick = onRestartClick,
                                enabled = restartEnabled,
                                modifier = Modifier.size(BarMetrics.actionButtonSize)
                            ) {
                                Icon(
                                    painter = painterResourceCompat(id = R.drawable.refresh),
                                    contentDescription = stringResource(R.string.restart_menu_title),
                                    tint = if (restartEnabled) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                },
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
        val largeStyle: TextStyle = if (standard) {
            MaterialTheme.typography.headlineMedium
        } else {
            MaterialTheme.typography.titleLarge
        }
        val compactFactor = if (standard) 1f else 0.9f
        val smallStyle: TextStyle = if (standard) {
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
                // Box 里（隐式接收者是 BoxScope），Kotlin 不会自动回退 —— 显式传。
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

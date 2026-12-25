package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import com.Nevkythera.OnyxUIEnhance.Nevis.data.BarLayoutRuntime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.FloatingActionButton as CouiFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisBars
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.barSurface
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.topBarGradientStops
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchState
import io.github.suqi8.coui.kmp.basic.topAppBarSearchContent
import io.github.suqi8.coui.kmp.basic.topAppBarSearchResults
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.TransformOrigin
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 页面私有「停止」FAB（如「开发人员选项」的 M3E Toast 测试）：在返回顶部 FAB 左侧渲染，
 * 显隐**只取决于 [visible]**（如播放中）。与编辑 FAB 同款常驻组合 + 200ms FastOutSlowIn
 * 同帧动画；null 时不渲染，普通页面零影响。
 *
 * @param visible 是否显示（播放中为 true）
 * @param onClick 点击回调（终止播放）
 */
data class StopFabSpec(
    val visible: Boolean,
    val onClick: () -> Unit,
)

/**
 * 列表页骨架：**每页一条自己的大标题顶栏 + 折叠后出现的色块条**。
 *
 * # 三层结构（兄弟关系，绝不能互相嵌套）
 *
 * | 层 | 作用 | 关系 |
 * |---|---|---|
 * | ① 内容 Column / LazyColumn | 页面主体 | —— |
 * | ② 渐变底色条 | 滚动后浮出的渐变不透明度底色 | ①的**兄弟**，画在①之后才能盖住它 |
 * | ③ [AppTopBar] 大标题栏 | 纯文字 | ②的**兄弟**，画在②之后 → 标题压在底色之上 |
 *
 * # ★ 相对 CSE `LargeTitlePage` 的改动：模糊 → 渐变不透明度底色
 *
 * CSE 的 ② 是 miuix 玻璃、COUI 官方是凝光模糊，都依赖 RuntimeShader、**最低 Android 13**，
 * 本模块 minSdk=30 用不了。官方在无 shader 时会降级成一块不透明纯色大色块；这里不要那块
 * 死板纯色，而是保留官方有模糊时那张**垂直渐变底色**，并在官方 `GradientBackgroundDrawable`
 * 形态上加大 alpha 与浓区范围（浅色 1→0.88→0.35→0 / 深色 0.78→0.6→0.22→0），
 * 顶部浓保住标题、下沿渐隐融入内容，只去掉模糊（见 ui/theme/BarSurface.kt）。
 *
 * 连带删掉的还有那三条"记录端铁律"（兄弟节点 / 垫底 / 订阅 heightOffset）——
 * 它们全是为了喂给模糊采样用的。**没有模糊就不需要记录层**：
 *  - ① 不再挂 `.layerBackdrop`，也不再 `drawWithContent` 订阅 `heightOffset`；
 *  - ② 只画一层渐变 brush，靠 alpha 淡入即可；渐变 endY 取裁剪后的可见高度。
 *
 * # 为什么不用 Scaffold
 *
 * `Scaffold` 的 `innerPadding.top` 恒等于顶栏**当前**高度、且 topBar 画在内容之后：
 * 内容永远进不到顶栏背后（没有"滚动时内容从标题下穿过"的效果）。所以这里自己来：
 * 固定顶留白 = 展开态栏高，再靠 `translationY` 补偿栏体收缩。
 *
 * # 继承自参考实现的几条修法（都是真机验证过的坑）
 *
 *  - **滚动状态一律普通 `remember`**：`rememberTopAppBarState()` / `rememberScrollState()`
 *    都是 saveable，Activity 重建（如切语言）后两份旧值异步恢复 → `collapsedFraction`
 *    与列表滚动脱钩（大标题悬在列表中段）。
 *  - **内容要跟着栏体一起上移**（`translationY = heightOffset`）：否则栏体先收缩掉
 *    88dp、内容原地不动，标题走完自己那段内容才开始动 → 观感割裂。
 *  - **展开态零像素**：`drawWithContent` 里硬截断，`collapsedFraction == 0` 时一个像素都不画。
 *
 * @param title 大标题文案（折叠后变成 64dp 栏里的小标题）。
 * @param bottomSpacer 底部内容留白 = 悬浮底栏高度 + 导航条 inset。
 * @param barColor 折叠后浮出的色块颜色（默认 [NevisBars.topBarColor]，莫奈取色）。
 * @param overlay 浮层（重启菜单等），画在最上层。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NevisPage(
    title: String,
    bottomSpacer: Dp = 0.dp,
    barColor: Color = NevisBars.topBarColor(),
    pageBackgroundColor: Color = NevisBars.pageColor(),
    isHomePage: Boolean = false,
    isBackAvailable: Boolean = false,
    onBackClick: () -> Unit = {},
    isRestartAvailable: Boolean = false,
    restartEnabled: Boolean = true,
    onRestartClick: () -> Unit = {},
    isMoreAvailable: Boolean = false,
    moreMenuContent: @Composable ColumnScope.() -> Unit = {},
    /** 是否在顶栏显示「界面风格」切换入口（仅主页开启）。 */
    showThemeSwitch: Boolean = false,
    /** 顶栏下沿的附加区域（**吸顶**，不随内容滚动），如分段按钮 / 搜索栏。 */
    barArea: (@Composable () -> Unit)? = null,
    /**
     * COUI in-place 搜索态（对齐 NevaX）。非 null 时：普通内容随搜索进入淡出，
     * [searchResultContent] 淡入并上浮；顶栏标题/图标同步让位。M3E 传 null。
     */
    couiSearchState: TopAppBarSearchState? = null,
    /** 搜索结果层（与 [couiSearchState] 配套），在搜索激活时取代普通内容显示。 */
    searchResultContent: (@Composable () -> Unit)? = null,
    /**
     * 需要高光定位的配置键（来自重启确认页「具体改动」清单跳转 extra）。
     * 非空时页面会先**滚动定位**到对应卡片、定位完成后再播放两下高光闪烁。
     * 透传进内部 [SplicedColumnGroup] / FlashContainer，并由本页负责滚动。
     */
    highlightKey: String? = null,
    /**
     * 懒列表内容（[LazyColumn] 形态），与 [content] 的 verticalScroll Column **二选一**。
     *
     * `LazyColumn` 一旦落进带 `.verticalScroll` 的 Column，就会被以 Infinity 最大
     * 高度测量并抛 IllegalStateException —— 几百行以上的页面一律走本参数。
     */
    lazyContent: (LazyListScope.() -> Unit)? = null,
    lazyContentPadding: PaddingValues = PaddingValues(0.dp),
    /** 背景装饰层（如关于页 Pixel 向导风格双图形）：落在页面底色之上、卡片之下，随列表视差/淡出。
     *  入参为本页滚动状态 [ScrollState]，供装饰跟随列表上移与淡出。绘制在内容之前，不截获点击。 */
    backgroundContent: @Composable BoxScope.(scrollState: ScrollState) -> Unit = {},
    /**
     * 编辑态 FAB（应用 / 撤销更改）：在返回顶部 FAB **左侧**渲染，供带草稿配置的功能页使用。
     * 显隐**只取决于 [EditActions.dirty]**——设置一改即显示，与方向感知/滚动位置无关。
     * null（默认）时不渲染，普通页面零影响。
     */
    editActions: EditActions? = null,
    /**
     * 私有「停止」FAB：在返回顶部 FAB 左侧渲染，显隐仅由 [StopFabSpec.visible] 驱动
     * （如 M3E Toast 播放中）。null 时零影响。动画与其余 FAB 同帧同规格。
     */
    stopFab: StopFabSpec? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // ★ 滚动状态一律普通 remember（非 saveable）：避免 Activity 重建（切语言等）后两份旧值
    //   异步恢复导致 collapsedFraction 与列表滚动脱钩。
    //   ★ v300 对齐 CSE 最新版（c299bb9）：三页常驻、切页不做任何复位。页面切走保留原状、
    //   切回保持原样，栏体折叠态与滚动位置、色块 alpha 全程同源 —— 旧的 pageResetSignal
    //   在切页时把 scrollTo(0) 与 heightOffset=0 分帧归零，正是「顶栏错位 + 色块脱钩」根因，
    //   已整体移除。barArea / 高光跳转等处的程序化折叠（collapseBar）不受影响。
    val density = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI

    // ★ 折叠/展开高度按主题 token（对齐 CSE LargeTitlePage）：
    //   COUI 用官方 TopAppBarDefaults（CollapsedHeight / ExpandedHeight），与 CouiMarqueeTopBar
    //   的官方几何一致；M3E 沿用 [BarMetrics]，与 SingleSlidingTitleOverride 一致。两者都含 statusBar。
    val collapsedBarHeight = with(density) {
        val base = if (isCoui)
            io.github.suqi8.coui.kmp.basic.TopAppBarDefaults.CollapsedHeight
        else BarMetrics.collapsedBarHeight
        (base.toPx() + statusBarPx).toDp()
    }
    val expandedBarHeight = with(density) {
        val base = if (isCoui)
            io.github.suqi8.coui.kmp.basic.TopAppBarDefaults.ExpandedHeight
        else BarMetrics.expandedBarHeight
        (base.toPx() + statusBarPx).toDp()
    }
    // heightOffset 为负值：折叠量 = -(展开高 - 折叠高)。
    val collapsedOffsetPx = with(density) { (collapsedBarHeight - expandedBarHeight).toPx() }

    // ★ 滚动行为按主题分流（对齐 CSE）：
    //  · COUI：官方 COUIScrollBehavior，栏体在 measure 阶段读 displayedHeightOffset（临界阻尼弹簧）。
    //    本页所有跟随位移（内容 / 色块 / barArea）必须读同一个值，才能与官方栏体逐帧同步、不脱钩。
    //  · M3E ：原 exitUntilCollapsedScrollBehavior，0 改动。
    // 两套 state 都普通 remember 自建（不用 saveable），避免切语言重建后旧值异步恢复脱钩。
    // ★ 初始 heightOffset = 0f（展开态）：第二个参数原为 collapsedOffsetPx（负值=折叠），
    //   导致 COUI 主题下所有页面一进来大标题就是折叠的。改为 0 让 topbar 默认展开，
    //   与 M3E 的 TopAppBarState(0f,0f,0f) 口径一致；heightOffsetLimit 仍为折叠下限，
    //   滚动时照常折叠。
    val couiBarState = remember {
        io.github.suqi8.coui.kmp.basic.TopAppBarState(collapsedOffsetPx, 0f, 0f)
    }
    // canScroll lambda 必须跨重组稳定：否则 COUIScrollBehavior 工厂内 remember 失配重建，
    // follower 协程取消 → displayedHeightOffset 跳回裸 heightOffset → 顶栏 / 内容抽搐（CSE 踩坑）。
    val couiCanScroll: () -> Boolean = remember { { true } }
    val couiScrollBehavior = io.github.suqi8.coui.kmp.basic.COUIScrollBehavior(
        state = couiBarState, canScroll = couiCanScroll
    )
    val m3eBarState = remember { TopAppBarState(0f, 0f, 0f) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(m3eBarState)

    // 统一滚动连接：COUI 读弹簧跟随值 displayedHeightOffset，M3E 读 heightOffset。
    val scrollConnection = if (isCoui) couiScrollBehavior.nestedScrollConnection
                           else scrollBehavior.nestedScrollConnection

    // ★ 容器滚动 → 悬浮底栏显隐（对齐 CSE）：观察用户滚动消耗的纵向增量，只上报不消费
    //   （返回 Offset.Zero），与顶栏 scrollConnection 并存。上报器由 MainScreen 经
    //   LocalNavBarScrollReporter 注入（指向 NavBarAutoHideState.onScroll）；未接入的
    //   二级 Activity 用默认空实现，零影响。lambda 键 remember 保证切页重建后仍指同一上报器。
    val navBarScrollReporter = LocalNavBarScrollReporter.current
    val navBarObserveConnection = remember(navBarScrollReporter) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && consumed.y != 0f) {
                    navBarScrollReporter(consumed.y)
                }
                return Offset.Zero
            }
        }
    }

    val barOffset: () -> Float = if (isCoui) { { couiBarState.displayedHeightOffset } }
                                 else { { m3eBarState.heightOffset } }
    // COUI 顶栏背景不透明度 —— 读栏体弹簧跟随值 displayedHeightOffset / 折叠总距离，
    // 与展开/收起进度同源连续；不用官方 glowScrollOffsetPx（它在 heightOffset==0 时
    // 切到 contentOffset，弹簧起停瞬间数值跳变 → 色块某一时刻突然显示/消失）。
    // M3E 不走此值，② 层原样恢复 0.4.75 备份的 collapsedFraction 写法。
    val collapseDistancePx = (-collapsedOffsetPx).coerceAtLeast(1f)
    val barSurfaceAlpha: () -> Float =
        { (kotlin.math.abs(barOffset()) / collapseDistancePx).coerceIn(0f, 1f) }
    // 程序化折叠：高光跳转后把当前主题的顶栏动画到折叠下限（COUI 折叠 couiBarState，M3E 折叠 m3eBarState）。
    val collapseTopBar: suspend () -> Unit = {
        val limit = if (isCoui) couiBarState.heightOffsetLimit else m3eBarState.heightOffsetLimit
        if (limit < 0f) {
            val anim = Animatable(if (isCoui) couiBarState.heightOffset else m3eBarState.heightOffset)
            runCatching {
                anim.animateTo(limit, tween(durationMillis = 220))
                if (isCoui) couiBarState.heightOffset = anim.value else m3eBarState.heightOffset = anim.value
            }
            if (isCoui) couiBarState.heightOffset = limit else m3eBarState.heightOffset = limit
        }
    }

    val scrollState = remember { ScrollState(0) }
    val lazyListState = rememberLazyListState()

    var barAreaHeightPx by remember { mutableStateOf(0f) }
    val barAreaHeight = with(density) { barAreaHeightPx.toDp() }

    // ★ 高光定位协调器：来自重启确认页「具体改动」清单的跳转 extra。
    //   页面先把目标卡片滚动到可视区，定位完成后再把 flashKey 置位触发两下高光。
    //   定位下沿用**折叠态**栏高：跳转后栏体本就会折叠，卡片落在折叠栏之下才不会被盖住。
    val topInsetPx = remember(expandedBarHeight, barAreaHeight) {
        { with(density) { (collapsedBarHeight + barAreaHeight).toPx() } }
    }
    val highlightCoordinator = remember(highlightKey) {
        HighlightCoordinator(scrollState, topInsetPx).also { it.pendingKey = highlightKey }
    }

    // 先滚动定位、再高光：等目标卡片上报位置 → animateScrollTo → 置 flashKey 触发闪烁。
    //
    // ★ 稳健性三要点（都是「部分卡片高光失效」的踩坑点）：
    //  1. 入场时 AnimatedVisibility 展开 / 顶栏测量会让坐标漂移，先等一帧再读位置；
    //  2. 目标卡片可能永远不上报位置（key 不对齐、卡片 visible=false、页面漏传
    //     highlightKey），first() 会永久挂起 → flashKey 永远置不上 → 高光彻底不亮。
    //     用 withTimeoutOrNull 兜底，超时也强制置 flashKey，至少保证能闪；
    //  3. 只有**真的滚到位之后**才置 flashKey，严格保证「先定位、后高光」。
        LaunchedEffect(highlightKey) {
            val targetKey = highlightKey ?: return@LaunchedEffect
            highlightCoordinator.pendingKey = targetKey
            highlightCoordinator.flashKey = null
            // 懒列表（LazyColumn）暂不支持滚动定位，等组合落地后直接高光 + 折叠顶栏。
            if (lazyContent != null) {
                delay(120)
                collapseTopBar()
                highlightCoordinator.flashKey = targetKey
                return@LaunchedEffect
            }
            // 等布局稳定（顶栏 / 动画的首帧测量）后再取位置。
            delay(150)
            val marginPx = with(density) { 12.dp.toPx() }
            // 等目标卡片布局完成并上报自身根坐标；1.5s 内没等到就放弃滚动、直接高光。
            val pos = withTimeoutOrNull(1500L) {
                snapshotFlow { highlightCoordinator.positionOf(targetKey) }
                    .filterNotNull()
                    .first()
            }
            // ★ 折叠顶栏：程序化滚动（scrollState.animateScrollTo）只改 scrollState、
            //   不进入 nestedScroll 手势链路，而 M3 的 ExitUntilCollapsedScrollBehavior
            //   仅在 Drag 源下才收起栏体 → heightOffset 始终为 0 → 大标题不收起、
            //   背景色块（alpha 由 collapsedFraction 驱动）不淡入。这正是「跳转后顶栏背景
            //   不显示」的根因。这里显式把 heightOffset 动画到其下限，保证跳转后顶栏立即
            //   收起 + 背景显示，无需手动滑动。
            collapseTopBar()
            if (pos != null) {
                // ★★★ 定位被顶栏挡住的根因与修复：
                //   卡片上报的 pos 来自 onGloballyPositioned → localToRoot，是**布局坐标**，
                //   不含内容 Column 上 `.graphicsLayer { translationY = heightOffset }` 的位移。
                //   而 collapseBar 已把 heightOffset 动画到 -collapseDistPx：整块内容（连同卡片）
                //   在**视觉上上移 collapseDistPx**。旧算法只按布局坐标算滚动量、没扣掉这段上移，
                //   于是卡片视觉落点比预期高 collapseDistPx，正好被折叠后的顶栏盖住。
                //
                //   推导（root 坐标，y 向下）：
                //     A（卡片绝对内容位置，与滚动无关）= pos + scrollState.value
                //     滚动到 S、折叠后：卡片视觉 y = (A - S) + heightOffset = A - S - collapseDistPx
                //     期望视觉 y = topInsetPx() + marginPx
                //     ⇒ S = A - collapseDistPx - topInsetPx() - marginPx
                //   即目标滚动量要**减去** collapseDistPx（少滚一点），卡片才会落到顶栏下方。
                //
                //   另：旧的 `max(desired, collapseDistPx)` 下限已删除 —— 它当初用来"逼出"折叠、
                //   让色块淡入；现由上面的 collapseBar 显式折叠驱动，不再依赖滚动距离。
                //   若保留，命中靠顶卡片时会把滚动量顶到 collapseDistPx、反而又把卡片推上去被挡。
                // 折叠距离按当前主题 token（COUI 官方几何 / M3E BarMetrics）算好的 collapsedOffsetPx 取负，
                // 与 collapseTopBar 动画到的下限严格一致，避免 COUI 下定位落点被顶栏盖住。
                val collapseDistPx = -collapsedOffsetPx
                val desired = pos + scrollState.value - topInsetPx() - marginPx - collapseDistPx
                val target = desired.coerceAtLeast(0f).toInt()
                if (scrollState.value != target) scrollState.animateScrollTo(target)
            }
            highlightCoordinator.flashKey = targetKey
        }

    CompositionLocalProvider(LocalHighlightCoordinator provides highlightCoordinator) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBackgroundColor)
                .nestedScroll(scrollConnection)
                // ★ 底栏显隐观察：仅监听用户滚动增量，不消费事件（对齐 CSE）。
                .nestedScroll(navBarObserveConnection)
        ) {
        // 〇 背景装饰层（关于页双图形等）：落在页面底色之上、内容卡片之下，
        //   随本页滚动状态做视差 / 淡出。绘制在 ① 之前，不截获点击。
        backgroundContent(scrollState)

        // ① 页面内容（填满屏幕）。搜索激活时随搜索态淡出（对齐 NevaX / COUI 17）。
        val contentSearchModifier =
            if (couiSearchState != null) Modifier.topAppBarSearchContent(couiSearchState) else Modifier
        if (lazyContent != null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .then(contentSearchModifier),
                state = lazyListState,
                contentPadding = PaddingValues(
                    top = expandedBarHeight + barAreaHeight +
                        with(density) { barOffset().toDp() } +
                        lazyContentPadding.calculateTopPadding(),
                    bottom = 16.dp + bottomSpacer +
                        lazyContentPadding.calculateBottomPadding()
                )
            ) {
                lazyContent()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(contentSearchModifier)
                    .verticalScroll(scrollState)
                    .padding(top = expandedBarHeight + barAreaHeight, bottom = 16.dp + bottomSpacer)
                    // ★ 内容跟栏体一起上移：栏体收缩量就是 barOffset（COUI 为弹簧值）。
                    .graphicsLayer { translationY = barOffset() }
            ) {
                content()
            }
        }

        // ①′ 搜索结果层：搜索激活时淡入 + 上浮，覆盖在普通内容之上（对齐 NevaX）。
        //    结果列表自行管理滚动与顶部留白（胶囊已上浮到状态栏下方）。
        if (couiSearchState != null && searchResultContent != null && couiSearchState.isResultsVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .topAppBarSearchResults(couiSearchState)
            ) {
                searchResultContent()
            }
        }

        // ② 采样端 → 折叠后浮出的底色，必须是 ① 的兄弟、且排在 ① 之后。
        //   · M3E：原样恢复 0.4.75 备份写法 —— drawWithContent 门槛 + graphicsLayer alpha
        //     + barSurface(barColor)，alpha 只读 collapsedFraction，与栏体折叠严格同源。
        //   · COUI：加浓后的自定义渐变 stops（基于官方 TopAppBarGlow 形态）+
        //     与栏体同源的连续折叠进度 alpha，在绘制阶段直接乘进颜色（不依赖独立 graphicsLayer 订阅）。
        //   · Box 高度取最大展开量（expandedBarHeight + barAreaHeight）；
        //     绘制阶段用 clipRect 把下沿裁到「当前栏体高度 + barArea 高度」，
        //     与 ③′（barArea）的下沿逐帧对齐。
        if (isCoui) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(
                        if (barArea != null) expandedBarHeight + barAreaHeight
                        else collapsedBarHeight
                    )
                    .drawWithContent {
                        val alpha = barSurfaceAlpha()
                        if (alpha > 0f) {
                            val visibleBottom = if (barArea != null) {
                                (size.height + barOffset()).coerceIn(0f, size.height)
                            } else {
                                size.height
                            }
                            if (visibleBottom > 0f) {
                                clipRect(0f, 0f, size.width, visibleBottom) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            *topBarGradientStops(barColor, alpha),
                                            startY = 0f,
                                            endY = visibleBottom,
                                        ),
                                        size = Size(size.width, visibleBottom),
                                    )
                                }
                            }
                        }
                    }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(
                        if (barArea != null) expandedBarHeight + barAreaHeight
                        else collapsedBarHeight
                    )
                    .drawWithContent {
                        if (m3eBarState.collapsedFraction > 0f) {
                            if (barArea != null) {
                                val bottom = (size.height + barOffset()).coerceIn(0f, size.height)
                                clipRect(0f, 0f, size.width, bottom) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        }
                    }
                    .graphicsLayer {
                        // ★ 与 0.4.75 备份一致：不透明度跟随折叠度，手抚/程序化折叠每帧同源。
                        alpha = m3eBarState.collapsedFraction.coerceIn(0f, 1f)
                    }
                    .barSurface(barColor)
            )
        }

        // ③ 透明点击拦截层（对齐 CSE LargeTitlePage）：覆盖当前顶栏（含 barArea）实际占用的
        //   区域，仅消费「点按」、不消费拖拽/滚动 —— 既防止透过全透明/收起态顶栏误触下方卡片，
        //   又不阻断从顶栏区发起的滚动（拖拽下传到内容层触发栏体折叠）。
        //   高度随折叠度动态收缩：展开 = expandedBarHeight + barAreaHeight，
        //   收起 = collapsedBarHeight + barAreaHeight；与 ③′ barArea、② 底色下沿同源读数。
        //   COUI 分支此前完全没有这层（CouiMarqueeTopBar 是纯 Layout），收起态点击会穿透，
        //   这正是要修的问题；M3E 分支 AppTopBar 内部虽有一层 tap 拦截，这里统一补齐、
        //   两层都只消费点按互不冲突。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    (expandedBarHeight + barAreaHeight + with(density) { barOffset().toDp() })
                        .coerceIn(
                            collapsedBarHeight + barAreaHeight,
                            expandedBarHeight + barAreaHeight,
                        )
                )
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { /* 仅消费点按，阻止穿透到下方卡片 */ })
                }
        )

        // ③ 大标题栏：栏体全透明，底色由 ② 负责（必须 fillMaxWidth）。
        AppTopBar(
            title = title,
            scrollBehavior = scrollBehavior,
            couiScrollBehavior = couiScrollBehavior,
            modifier = Modifier.fillMaxWidth(),
            isHomePage = isHomePage,
            isBackAvailable = isBackAvailable,
            onBackClick = onBackClick,
            isRestartAvailable = isRestartAvailable,
            restartEnabled = restartEnabled,
            onRestartClick = onRestartClick,
            isMoreAvailable = isMoreAvailable,
            moreMenuContent = moreMenuContent,
            showThemeSwitch = showThemeSwitch,
            couiSearchState = couiSearchState,
        )

        // ③′ 顶栏下沿附加区（吸顶，随栏体收缩一起上移）。
        //
        // 位置 = expandedBarHeight + heightOffset：
        //   · 展开态 → 落在大标题正下方；
        //   · 折叠态 → 落到折叠栏正下方。
        // ★ onSizeChanged 必须在 padding **之后**（链的内层）：放在前面会把
        //   expandedBarHeight 一起算进来，barAreaHeight 直接翻倍。
        if (barArea != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = expandedBarHeight)
                    .graphicsLayer {
                        // ★ COUI in-place 搜索：胶囊从标题下方升到状态栏正下方（对齐 COUI 官方
                        //   TopAppBar 的 contentTop = barHeight*(1-searchProgress)）。
                        // ★ 修复「折叠态点搜索栏，胶囊跑到屏幕外」：
                        //   旧式 translationY = barOffset() - risePx 在展开态正确（barOffset=0），
                        //   但折叠态 barOffset 已是负值，再叠加 risePx 会双重上移，把胶囊推到
                        //   状态栏上方屏幕外。搜索态的目标应是「状态栏正下方」这一个**绝对位置**，
                        //   与当前折叠量无关。故在「静止跟随位 barOffset()」与「固定搜索位 targetY」
                        //   之间按 searchProgress 插值：搜索激活时完全脱离 barOffset。
                        //   M3E 不传 couiSearchState → progress=0，lerp 结果=barOffset，行为不变。
                        val restY = barOffset()
                        val targetY = if (couiSearchState != null) {
                            statusBarPx - with(density) { expandedBarHeight.toPx() }
                        } else restY
                        val p = couiSearchState?.progress ?: 0f
                        translationY = restY + (targetY - restY) * p
                    }
                    .onSizeChanged { barAreaHeightPx = it.height.toFloat() }
            ) {
                barArea()
            }
        }

        // ④ 返回顶部 FAB：受「显示返回顶部 FAB」开关控制（默认开），读进程级
        //   BarLayoutRuntime 状态，拨动开关后立即重组。
        //   ★ 单 Activity 迁移修复：旧逻辑用 `hostActivity !is MainActivity` 判断
        //     （多 Activity 时代 FAB 只在独立二级 Activity 显示、MainActivity 一律不显示）。
        //     迁移后所有页面（含二级页）都跑在 MainActivity，该判断恒为 false →
        //     整个 FAB 区块 gate 关闭 → 返回顶部/应用/撤销 FAB 全部不显示。
        //     现改用页面参数 [isHomePage] 区分：主页仍不显示 FAB，其余页按开关显示。
        val showBackToTopFab = !isHomePage && BarLayoutRuntime.showBackToTopFab.value
        // 整个 FAB 区块不成立时（如 MainActivity 无返回顶部 / 无 stopFab），上报 false，
        // 避免沿用上一页遗留的 true 让 toast 一直悬空。区块成立时交由区块内 LaunchedEffect 精报。
        LaunchedEffect(showBackToTopFab || stopFab != null) {
            if (!(showBackToTopFab || stopFab != null)) BarLayoutRuntime.fabVisible.value = false
        }
        // ★ 私有停止 FAB 不受「返回顶部 FAB」开关约束：播放期间即便关闭了返回顶部按钮，
        //   停止入口也必须可用（否则播放无法终止）。故 gate 加 stopFab != null。
        if (showBackToTopFab || stopFab != null) {
            val fabScope = rememberCoroutineScope()
            val scrolledDown by remember {
                derivedStateOf {
                    if (lazyContent != null) {
                        lazyListState.firstVisibleItemIndex > 0 ||
                            lazyListState.firstVisibleItemScrollOffset > 240
                    } else {
                        scrollState.value > 240
                    }
                }
            }
            // ★ FAB 方向感知：手指上滑（继续向下浏览）隐藏，手指下滑（往回看）显示。
            //   只在本 FAB 可见范围内启动滚动监听，避免无谓协程。
            var fabShowByDirection by remember { mutableStateOf(true) }
            // 本 FAB 的 interactionSource：按压期间冻结方向感知，避免拖拽中列表滚动把 FAB 隐藏。
            //   ★ 不额外叠加 pointerInput 监听 —— 那会打乱官方 FAB 的 clickable tap 序列
            //     （上一轮「松手误触点击」的根因）。enabled 恒定后，即便 Press 被 touch-slop
            //     取消，pointerInput(enabled) 也不会被 dispose，橡皮筋仍完整。
            val topFabInteraction = remember { MutableInteractionSource() }
            val topFabPressed by topFabInteraction.collectIsPressedAsState()
            LaunchedEffect(lazyContent != null) {
                // 统一滚动位置标尺：LazyColumn 用「首项索引 × 大常数 + 项内偏移」，普通 Column 用 value。
                fun scrollPos(): Long = if (lazyContent != null) {
                    lazyListState.firstVisibleItemIndex.toLong() * 1_000_000L +
                        lazyListState.firstVisibleItemScrollOffset.toLong()
                } else {
                    scrollState.value.toLong()
                }
                var lastPos: Long? = null
                snapshotFlow { scrollPos() }.collect { pos ->
                    // 按住 FAB 期间只推进基准、不改方向，避免拖拽中 FAB 被滚动方向隐藏。
                    //   enabled 恒定后，即便 Press 被 touch-slop 取消，橡皮筋也不会被掐断。
                    if (topFabPressed) {
                        lastPos = pos
                        return@collect
                    }
                    val prev = lastPos
                    lastPos = pos
                    if (prev != null) {
                        val delta = pos - prev
                        // 去抖：位移超过 4px 才判定方向，避免静止/惯性的微小抖动让 FAB 闪烁。
                        if (delta >= 4) fabShowByDirection = false       // 往下浏览（手指上滑）→ 隐藏
                        else if (delta <= -4) fabShowByDirection = true  // 往回看（手指下滑）→ 显示
                    }
                }
            }
            // ★ 显隐最终条件：受开关约束 + 滚过阈值 + 方向感知。
            //   （stopFab 单独存在时 gate 被打开，但返回顶部 FAB 仍受自身开关控制）
            //   只用于显隐 alpha/scale，不参与 enabled —— enabled 恒定（见 FAB 调用处）。
            val showTopFab = showBackToTopFab && scrolledDown && fabShowByDirection

            // ★ 实时上报「当前页面是否有任一 FAB 实际可见」给全局 toast overlay（进程级状态）。
            //   任一 FAB（编辑应用/撤销、返回顶部、私有停止）可见即为 true；toast 据此在
            //   「贴左下角 8dp」与「FAB 之上 88dp」之间用动画连贯位移（见 M3eToastOverlay）。
            //   用 key 跟踪三个目标态，随滚动/方向/停止状态变化即时改写。
            LaunchedEffect(editActions?.dirty == true, showTopFab, stopFab?.visible == true) {
                BarLayoutRuntime.fabVisible.value =
                    (editActions?.dirty == true) || showTopFab || (stopFab?.visible == true)
            }

            // ★★★ FAB 动画彻底重构（根治「逐层出现 / 动画丢失」）：
            //    旧方案用 AnimatedVisibility，它的 enter/exit 有独立的组合/反组合生命周期，
            //    content 组合与 offset 让位动画（animateDpAsState）错帧启动 —— 这才是
            //    「从右到左逐层出现」和「返回顶部显示时编辑 FAB 丢失缩放淡入淡出」的真正根因。
            //    新方案：三个 FAB 全部【常驻组合】，显隐进度用 animateFloatAsState 手动驱动，
            //    alpha/scale 直接在绘制层读进度 State.value（每帧只重绘不重组）。所有动画
            //    （两个显隐进度 + 两个让位 offset）统一 200ms FastOutSlowIn，同帧更新 target，
            //    严格同步、互不打断。
            val fabStep = 68.dp // FAB 直径 56dp + 间距 12dp
            val fabSpec = tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing)

            // 显隐进度：编辑 FAB 由 dirty 决定，返回顶部由 showTopFab 决定。
            //   两者独立条件但同规格；同帧触发时进度完全一致 → 同时显示/消失。
            val editAppear = animateFloatAsState(
                targetValue = if (editActions?.dirty == true) 1f else 0f,
                animationSpec = fabSpec,
                label = "editFabsAppear",
            )
            val topAppear = animateFloatAsState(
                targetValue = if (showTopFab) 1f else 0f,
                animationSpec = fabSpec,
                label = "topFabAppear",
            )

            // 让位 offset：返回顶部显示时，应用左让 1 step、撤销左让 2 step。
            //   保留 State<Dp> 不 `by` 解包 → 绘制层读取，每帧只重绘不重组。
            val applyOffsetX = animateDpAsState(
                targetValue = if (showTopFab) -fabStep else 0.dp,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "applyFabOffsetX",
            )
            val revertOffsetX = animateDpAsState(
                targetValue = if (showTopFab) -fabStep * 2 else -fabStep,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "revertFabOffsetX",
            )

            // 私有停止 FAB：显隐由 stopFab.visible 驱动；占据返回顶部 FAB 左侧一格。
            //   返回顶部显示时左让 1 step（停在 apply 槽位），否则占最右槽位 —— 与编辑 FAB 同帧同规格。
            val stopAppear = animateFloatAsState(
                targetValue = if (stopFab?.visible == true) 1f else 0f,
                animationSpec = fabSpec,
                label = "stopFabAppear",
            )
            val stopOffsetX = animateDpAsState(
                targetValue = if (showTopFab) -fabStep else 0.dp,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "stopFabOffsetX",
            )

            // 编辑态 FAB（应用 / 撤销更改）：常驻组合，显隐由 editAppear 进度驱动。
            if (editActions != null) {
                EditActionFabs(
                    actions = editActions,
                    revertOffsetX = revertOffsetX,
                    applyOffsetX = applyOffsetX,
                    appearProgress = editAppear,
                )
            }

            // 私有停止 FAB（×）：常驻组合，显隐由 stopAppear 进度驱动，位于返回顶部 FAB 左侧。
            //   「M3E Toast 测试」播放期间显示，点击终止播放；动画与其余 FAB 完全同款。
            if (stopFab != null) {
                val stopModifier = Modifier
                    .align(Alignment.BottomEnd)
                    // ★ bottom 加入 bottomSpacer（底栏高度）：FAB 浮在悬浮导航栏之上，
                    //   不与导航栏重合（用户报「FAB 与导航栏重合」）。
                    .padding(end = 16.dp, bottom = 16.dp + bottomSpacer)
                    .graphicsLayer {
                        val p = stopAppear.value
                        alpha = p
                        scaleX = p
                        scaleY = p
                        transformOrigin = TransformOrigin.Center
                        translationX = stopOffsetX.value.toPx()
                    }
                if (LocalAppUiStyle.current == AppUiStyle.COUI) {
                    // COUI：官方 FAB（ColorOS 17 形状/弹簧/色板），危险停止态用 error 容器色。
                    // ★ material=false + shadowElevation=0：Nevis 未提供 LocalMaterialBackdrop，
                    //   且 Android 11 无 runtime shader，官方材质层 / Oplus 阴影会绘制异常导致
                    //   FAB 不可见。关掉特效后退化为官方形状+官方色板的纯绘制，稳定可见。
                    // ★ 直接用官方 FAB + 真实 onClick：官方 clickable 保点击有效、couiTouchMotion
                    //   保橡皮筋跟手。旧的 CouiFabWithBoundsClick 自定义包装从实现起就是坏的
                    //   （点击无反应 + 丢橡皮筋），已整体推翻删除。
                    CouiFloatingActionButton(
                        modifier = stopModifier,
                        onClick = stopFab.onClick,
                        // ★★★ 同返回顶部 FAB：显隐/命中交给官方 visible —— 隐藏时 interactive=false
                        //   且动画结束后真正退出组合、不再参与命中。只用外部 graphicsLayer 的
                        //   alpha/scale 会让隐藏态 FAB 常驻组合、盖住同槽位的下层 FAB 抢点击/拖拽。
                        visible = stopFab.visible,
                        enabled = true,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        material = false,
                        shadowElevation = 0.dp,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.close),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            // ★ COUI FAB 提供 COUI LocalContentColor，M3 Icon 读 M3 的，
                            //   跨体系不互通 → 显式 tint 到 contentColor。
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                } else {
                    FloatingActionButton(
                        modifier = stopModifier,
                        onClick = stopFab.onClick,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.close),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // 返回顶部 FAB：常驻组合，显隐由 topAppear 进度驱动，占据最右槽位（offset 0）。
            val topFabModifier = Modifier
                .align(Alignment.BottomEnd)
                // ★ bottom 加入 bottomSpacer（底栏高度）：FAB 浮在悬浮导航栏之上，
                //   不与导航栏重合（用户报「FAB 与导航栏重合」）。
                .padding(end = 16.dp, bottom = 16.dp + bottomSpacer)
                .graphicsLayer {
                    val p = topAppear.value
                    alpha = p
                    scaleX = p
                    scaleY = p
                    transformOrigin = TransformOrigin.Center
                }
            val onTopClick: () -> Unit = {
                fabScope.launch {
                    if (lazyContent != null) lazyListState.animateScrollToItem(0)
                    else scrollState.animateScrollTo(0)
                }
            }
            // 向上箭头（自绘，避免引入 material-icons 依赖）；颜色随 FAB 的 contentColor。
            fun topArrow(tint: Color): @Composable () -> Unit = {
                androidx.compose.foundation.Canvas(modifier = Modifier.size(24.dp)) {
                    val w = size.width
                    val h = size.height
                    val stroke = androidx.compose.ui.graphics.StrokeCap.Round
                    val sw = 2.5.dp.toPx()
                    drawLine(tint, androidx.compose.ui.geometry.Offset(w / 2, h * 0.78f),
                        androidx.compose.ui.geometry.Offset(w / 2, h * 0.22f), sw, stroke)
                    drawLine(tint, androidx.compose.ui.geometry.Offset(w / 2, h * 0.22f),
                        androidx.compose.ui.geometry.Offset(w * 0.26f, h * 0.48f), sw, stroke)
                    drawLine(tint, androidx.compose.ui.geometry.Offset(w / 2, h * 0.22f),
                        androidx.compose.ui.geometry.Offset(w * 0.74f, h * 0.48f), sw, stroke)
                }
            }
            if (LocalAppUiStyle.current == AppUiStyle.COUI) {
                // COUI：官方 FAB，用官方默认主色板（primary/onPrimary）。
                // ★ 同停止 FAB：关掉材质层 / Oplus 阴影特效，保证在无 backdrop / 无 shader 环境可见。
                // ★ 直接用官方 FAB + 真实 onTopClick：官方 clickable 保点击有效、couiTouchMotion
                //   保橡皮筋跟手。旧的 CouiFabWithBoundsClick 自定义包装从实现起就是坏的
                //   （点击无反应 + 丢橡皮筋），已整体推翻删除。
                CouiFloatingActionButton(
                    modifier = topFabModifier,
                    onClick = onTopClick,
                    // ★★★ 显隐/命中一律交给官方 visible 参数（此前完全没用，是全部问题的根因）：
                    //   官方 FAB 在 visible=false 时 interactive=false，且隐藏动画一结束就
                    //   `if (!visible && gone) return` 真正退出组合、不再参与命中测试。
                    //   旧方案只靠外部 graphicsLayer 的 alpha/scale 显隐，隐藏态 FAB 常驻组合；
                    //   又曾把 enabled 改成恒 true → 隐藏的返回顶部 FAB 一直 interactive，
                    //   在最右槽位（translationX=0）盖住后绘制的应用 FAB，抢走点击/拖拽/造成穿透。
                    //   这正是「首次出现应用 FAB 点击无反应+穿透，滚动调出返回顶部 FAB 后全好」的根因。
                    visible = showTopFab,
                    // enabled 恒 true：fillColor 恒 containerColor（取色不丢），pointerInput(enabled)
                    // 不因滚动/方向翻转而 dispose（橡皮筋不被掐断）。交互由 visible 全权控制。
                    enabled = true,
                    // ★ 用本 FAB 的 interactionSource 感知按压，供方向感知协程在拖拽期间冻结判定。
                    interactionSource = topFabInteraction,
                    containerColor = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.primary,
                    contentColor = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.onPrimary,
                    material = false,
                    shadowElevation = 0.dp,
                ) { topArrow(io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.onPrimary)() }
            } else {
                val fabContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                FloatingActionButton(
                    modifier = topFabModifier,
                    onClick = onTopClick,
                    interactionSource = topFabInteraction,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = fabContentColor,
                ) { topArrow(fabContentColor)() }
            }
        }

        overlay()
        }
    }
}

/** 分组标题的小字号样式（页面内次要说明文字）。 */
@Composable
fun PageSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)
    )
}

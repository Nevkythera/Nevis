package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisBars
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
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.TransformOrigin
import com.Nevkythera.OnyxUIEnhance.Nevis.MainActivity
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.barSurface

/**
 * 从 Compose 的 [Context] 向上回溯找到宿主 [Activity]。
 * NevisPage 据此判定当前是否处于 MainActivity —— 返回顶部 FAB 只在独立 Activity 显示。
 */
private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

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
 * | ② 色块条（[barSurface]） | 滚动后浮出的不透明大色块 | ①的**兄弟**，画在①之后才能盖住它 |
 * | ③ [AppTopBar] 大标题栏 | 纯文字 | ②的**兄弟**，画在②之后 → 标题压在色块之上 |
 *
 * # ★ 相对 CSE `LargeTitlePage` 的改动：模糊 → 不透明大色块
 *
 * CSE 的 ② 是 miuix 玻璃（记录端 `layerBackdrop` + 采样端 `drawBackdrop`），
 * 那套依赖 RuntimeShader、**最低 Android 13**，本模块 minSdk=30 用不了，已整块删除
 * （见 ui/theme/BarSurface.kt）。
 *
 * 连带删掉的还有那三条"记录端铁律"（兄弟节点 / 垫底 / 订阅 heightOffset）——
 * 它们全是为了喂给模糊采样用的。**没有模糊就不需要记录层**：
 *  - ① 不再挂 `.layerBackdrop`，也不再 `drawWithContent` 订阅 `heightOffset`；
 *  - ② 只是一块 `background(surfaceContainerHigh)`，靠 alpha 淡入即可。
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
    /** 顶栏下沿的附加区域（**吸顶**，不随内容滚动），如分段按钮 / 搜索栏。 */
    barArea: (@Composable () -> Unit)? = null,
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
     * 显隐**只取决于 [EditActions.dirty]**——使用者一改设置即显示，与方向感知/滚动位置无关。
     * null（默认）时不渲染，普通页面零影响。
     */
    editActions: EditActions? = null,
    /**
     * 私有「停止」FAB：在返回顶部 FAB 左侧渲染，显隐仅由 [StopFabSpec.visible] 驱动
     * （如 M3E Toast 播放中）。null 时零影响。动画与其余 FAB 同帧同规格。
     */
    stopFab: StopFabSpec? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    /**
     * 三页常驻复位信号（MainScreen 的分页容器专用）：本页重新成为停留页时外部递增此值，
     * [NevisPage] 收到变化后把滚动位置 + 顶栏折叠态一并复位到「展开态顶端」。
     * 默认 0 = 不启用复位（独立 Activity 里的页面本就是全新组合，无需复位）。
     *
     * ★ 为什么需要它：v299 起三页常驻（不再用 key 销毁重建）以消除切页卡顿，常驻页切走时
     *   会保留旧的滚动位置与折叠态，切回必须显式复位。v296 曾做类似复位但**只复位了
     *   scrollState、漏了 scrollBehavior.state.heightOffset**，导致 NestedScrollConnection
     *   内部状态脱钩、顶栏卡在折叠态而失败；这里两者一起复位 —— material3 1.4.0-alpha16
     *   里 state 是唯一真源（collapseBar 已实证直接改 heightOffset 有效），归零即可。
     */
    pageResetSignal: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    // ★ 滚动状态一律普通 remember（非 saveable）：避免 Activity 重建（切语言等）后两份旧值
    //   异步恢复导致 collapsedFraction 与列表滚动脱钩。三页常驻下的切页复位改由下方
    //   pageResetSignal 的 LaunchedEffect 完成（v299；v298 的 key 整页销毁已移除以消除卡顿）。
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        remember { TopAppBarState(0f, 0f, 0f) }
    )
    val scrollState = remember { ScrollState(0) }
    val lazyListState = rememberLazyListState()

    // ★ 三页常驻复位：本页重新成为停留页（pageResetSignal 变化且非 0）时，把滚动位置与
    //   顶栏折叠态一起复位到展开顶端。滚动与 heightOffset/contentOffset 必须同时复位 ——
    //   只复位其一正是 v296 失败的根因。先 scroll 再归零 state，程序化滚动不进 nestedScroll
    //   手势链，故归零后的 state 不会被回滚。
    LaunchedEffect(pageResetSignal) {
        if (pageResetSignal == 0) return@LaunchedEffect // 首次组合本就在顶端，无需复位
        if (lazyContent != null) lazyListState.scrollToItem(0) else scrollState.scrollTo(0)
        scrollBehavior.state.heightOffset = 0f
        scrollBehavior.state.contentOffset = 0f
    }

    val density = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(density)

    // ★ 栏高取 [BarMetrics]（48 / 96dp），**不用**框架的 64 / 152dp：
    //   AppTopBar 的 TwoRowsTopAppBarOverride 内部用的也是同一份常量，
    //   两者必须一致，否则内容顶部留白与栏体实际高度对不上。
    val collapsedBarHeight = with(density) {
        (BarMetrics.collapsedBarHeight.toPx() + statusBarPx).toDp()
    }
    val expandedBarHeight = with(density) {
        (BarMetrics.expandedBarHeight.toPx() + statusBarPx).toDp()
    }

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
                collapseBar(scrollBehavior)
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
            collapseBar(scrollBehavior)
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
                // LaunchedEffect 非组合上下文：用纯函数按当前布局模式取值。
                // 开关语义已反转为「紧凑布局」（默认开）：标准档 = 紧凑关闭，故取反。
                val std = !BarLayoutRuntime.useCompact.value
                val collapseDistPx = with(density) {
                    (BarMetrics.expanded(std) - BarMetrics.collapsed(std)).toPx()
                }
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
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
        // 〇 背景装饰层（关于页双图形等）：落在页面底色之上、内容卡片之下，
        //   随本页滚动状态做视差 / 淡出。绘制在 ① 之前，不截获点击。
        backgroundContent(scrollState)

        // ① 页面内容（填满屏幕）。
        if (lazyContent != null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                state = lazyListState,
                contentPadding = PaddingValues(
                    top = expandedBarHeight + barAreaHeight +
                        with(density) { scrollBehavior.state.heightOffset.toDp() } +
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
                    .verticalScroll(scrollState)
                    .padding(top = expandedBarHeight + barAreaHeight, bottom = 16.dp + bottomSpacer)
                    // ★ 内容跟栏体一起上移：栏体收缩量就是 heightOffset。
                    .graphicsLayer { translationY = scrollBehavior.state.heightOffset }
            ) {
                content()
            }
        }

        // ② 采样端 → 现在是**不透明大色块**。必须是 ① 的兄弟、且排在 ① 之后。
        //
        //   · Box 高度取最大展开量（expandedBarHeight + barAreaHeight）；
        //   · 绘制阶段用 clipRect 把下沿裁到「当前栏体高度 + barArea 高度」，
        //     与 ③′（barArea）的下沿逐帧对齐；
        //   · alpha 口径 = collapsedFraction：展开态一个像素都不画（透出页面底色），
        //     随栏体折叠同步淡入，折叠到底拉满。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    if (barArea != null) expandedBarHeight + barAreaHeight
                    else collapsedBarHeight
                )
                .drawWithContent {
                    if (scrollBehavior.state.collapsedFraction > 0f) {
                        if (barArea != null) {
                            val bottom = (size.height + scrollBehavior.state.heightOffset)
                                .coerceIn(0f, size.height)
                            clipRect(0f, 0f, size.width, bottom) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    }
                }
                .graphicsLayer {
                    // ★ 不透明度过渡跟随折叠度（而非独立动画）：展开态 0、折叠到底拉满。
                    //   手抚/程序化折叠的每一帧都直接读 collapsedFraction，色块淡入与栏体同步。
                    alpha = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
                }
                // ★ 不透明大色块（无模糊）：折叠态浮出、纯莫奈取色 barColor。
                .barSurface(barColor)
        )

        // ③ 大标题栏：栏体全透明，底色由 ② 负责（必须 fillMaxWidth）。
        AppTopBar(
            title = title,
            scrollBehavior = scrollBehavior,
            modifier = Modifier.fillMaxWidth(),
            isHomePage = isHomePage,
            isBackAvailable = isBackAvailable,
            onBackClick = onBackClick,
            isRestartAvailable = isRestartAvailable,
            restartEnabled = restartEnabled,
            onRestartClick = onRestartClick,
            isMoreAvailable = isMoreAvailable,
            moreMenuContent = moreMenuContent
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
                    .graphicsLayer { translationY = scrollBehavior.state.heightOffset }
                    .onSizeChanged { barAreaHeightPx = it.height.toFloat() }
            ) {
                barArea()
            }
        }

        // ④ 返回顶部 FAB：**只在独立 Activity 显示，MainActivity 一律不显示**。
        //   MainActivity 承载「首页/功能/关于」三页常驻容器，滚动复位另有机制；
        //   设计要求 FAB 不出现在 MainActivity，仅其它二级/三级 Activity 中出现。
        //   注意不能用 !isHomePage 判断——功能页/关于页 isHomePage 也是 false 但仍属 MainActivity。
        //   ★ 受「显示返回顶部 FAB」开关控制（默认开）：读进程级 BarLayoutRuntime 状态，
        //     拨动开关后立即重组；MainActivity 一律不显示不受此开关影响。
        val hostActivity = LocalContext.current.findHostActivity()
        val showBackToTopFab = hostActivity != null && hostActivity !is MainActivity &&
            BarLayoutRuntime.showBackToTopFab.value
        // 整个 FAB 区块不成立时（如 MainActivity 无返回顶部 / 无 stopFab），上报 false，
        // 避免沿用上一页遗留的 true 让 toast 一直悬空。区块成立时交由区块内 LaunchedEffect 精报。
        LaunchedEffect(showBackToTopFab || stopFab != null) {
            if (!(showBackToTopFab || stopFab != null)) BarLayoutRuntime.fabVisible.value = false
        }
        // ★ 私有停止 FAB 不受「返回顶部 FAB」开关约束：播放期间即便使用者关了返回顶部按钮，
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
                FloatingActionButton(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 16.dp)
                        .graphicsLayer {
                            val p = stopAppear.value
                            alpha = p
                            scaleX = p
                            scaleY = p
                            transformOrigin = TransformOrigin.Center
                            translationX = stopOffsetX.value.toPx()
                        },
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

            // 返回顶部 FAB：常驻组合，显隐由 topAppear 进度驱动，占据最右槽位（offset 0）。
            val fabContentColor = MaterialTheme.colorScheme.onPrimaryContainer
            FloatingActionButton(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .graphicsLayer {
                        val p = topAppear.value
                        alpha = p
                        scaleX = p
                        scaleY = p
                        transformOrigin = TransformOrigin.Center
                    },
                onClick = {
                    fabScope.launch {
                        if (lazyContent != null) lazyListState.animateScrollToItem(0)
                        else scrollState.animateScrollTo(0)
                    }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = fabContentColor,
            ) {
                // 向上箭头（自绘，避免引入 material-icons 依赖）。
                androidx.compose.foundation.Canvas(modifier = Modifier.size(24.dp)) {
                    val c = fabContentColor
                    val w = size.width
                    val h = size.height
                    val stroke = androidx.compose.ui.graphics.StrokeCap.Round
                    val sw = 2.5.dp.toPx()
                    // 竖杆
                    drawLine(c, androidx.compose.ui.geometry.Offset(w / 2, h * 0.78f),
                        androidx.compose.ui.geometry.Offset(w / 2, h * 0.22f), sw, stroke)
                    // 左斜边
                    drawLine(c, androidx.compose.ui.geometry.Offset(w / 2, h * 0.22f),
                        androidx.compose.ui.geometry.Offset(w * 0.26f, h * 0.48f), sw, stroke)
                    // 右斜边
                    drawLine(c, androidx.compose.ui.geometry.Offset(w / 2, h * 0.22f),
                        androidx.compose.ui.geometry.Offset(w * 0.74f, h * 0.48f), sw, stroke)
                }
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

/**
 * 把大标题栏显式折叠到底：将 [TopAppBarScrollBehavior] 的 heightOffset 动画到其下限
 * （heightOffsetLimit，负值），从而 collapsedFraction → 1、大标题收起、背景色块（alpha
 * 由 collapsedFraction 驱动）淡入。
 *
 * 程序化滚动（scrollState.animateScrollTo）不会驱动 nestedScroll 手势链，M3 的
 * ExitUntilCollapsedScrollBehavior 仅在 Drag 源下才收起栏体，故必须显式设置 heightOffset。
 */
@OptIn(ExperimentalMaterial3Api::class)
private suspend fun collapseBar(scrollBehavior: TopAppBarScrollBehavior) {
    val limit = scrollBehavior.state.heightOffsetLimit
    if (limit >= 0f) return  // 顶栏尚未测量到有效下限（极少见的竞态），跳过避免异常。
    val anim = Animatable(scrollBehavior.state.heightOffset)
    runCatching {
        anim.animateTo(limit, tween(durationMillis = 220))
        scrollBehavior.state.heightOffset = anim.value
    }
    // 最终兜底：确保完全折叠（动画被打断或 limit 中途变化也安全）。
    scrollBehavior.state.heightOffset = limit
}

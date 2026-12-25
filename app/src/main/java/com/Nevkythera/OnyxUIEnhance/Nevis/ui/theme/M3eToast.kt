package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.BarLayoutRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max

/** 通知停留时长。 */
private const val DURATION_SHORT_MS = 2000L
private const val DURATION_LONG_MS = 3500L
/** 出场动画时长：向右逐渐加速滑出（上轮 150ms 太快、几乎一闪而过，本次放慢到 280ms）。 */
private const val EXIT_ANIM_MS = 280L
/**
 * 出场缓动：更强的"慢起快收"加速曲线。
 * 相比 FastOutLinearInEasing(0.4,0,1,1)，起点更平缓（x1=0.7），后段加速更陡 → 设计要求"起点慢、整体快"。
 */
private val ToastExitEasing = CubicBezierEasing(0.7f, 0f, 1f, 1f)
/** 卡片圆角：外观退回先前版本的 14dp（本次早前的 10.5dp 连接样式已撤销）。 */
private val TOAST_CORNER = 14.dp

/**
 * 全局 M3E 通知总线 —— 取代系统 [android.widget.Toast]。
 *
 * ## ★ 为什么队列放在全局单例（修复「切 Activity 后 toast 被继承重播」）
 * 早期版本把 `collect` 写在 [M3eToastOverlay] 组合内：每开一个 Activity 就多一个 collector。
 * 当某 Activity 退场、collector 归零时，[show] 投递的消息会积压在 [MutableSharedFlow] 的
 * `extraBufferCapacity` 缓冲里；新 Activity 重新订阅时一次性拿到这些积压消息 → **全部重播**。
 *
 * 现在把队列 [toasts]、自动消失计时 [timers]、唯一的 collect 消费者全部收进本 object，
 * 进程级只启动一次（[scope] + `init`）。overlay 不再订阅消息流，只渲染共享的 [toasts]：
 * - Activity 切走：overlay 销毁，但全局 collector 仍在跑，消息正常被消费、计时继续；
 * - Activity 回来：overlay 读的是 [toasts] 的**当前状态**，不会重新消费任何历史消息 → 不重播。
 *
 * ## 出场动画（设计要求：向右逐渐加速移出，起点慢、整体快）
 * 计时到点不直接移除，而是先把 id 写入可观察集合 [exiting]；卡片观察到自己进入出场态后，
 * 沿 X 正向（向右）以 ToastExitEasing（CubicBezier(0.7,0,1,1)，慢起快收＝逐渐加速）滑出屏幕，
 * 动画结束再调用 [finalizeDismiss] 真正移除。另设一条全局兜底计时，确保卡片不在前台
 * （overlay 未组合）时也能最终移除，避免消息永久残留。
 *
 * ## 堆叠上限：无上限
 * 不再按条数裁剪 [toasts]，同时把消息缓冲容量放大到 64，减少瞬时连发被 DROP 的概率。
 *
 * ## 触摸作用域（设计要求：触摸仅在卡片内）
 * overlay 根 [Box] 与 [Column] 均无手势节点，卡片之外的空白区域点击会穿透到底层 content；
 * 只有每张卡片自身的 pointerInput 响应左右滑动删除，且仅在该卡片矩形内生效。
 *
 * ## 投递方式（任意上下文均可，非挂起、线程安全）
 * ```
 * M3eToast.show(context.getString(R.string.xxx))             // 短
 * M3eToast.show(context.getString(R.string.xxx), long = true) // 长
 * ```
 */
object M3eToast {
    /** durationMs > 0 时按该时长停留（测试用特殊 toast）；否则按 long 走短/长两档。 */
    data class Msg(val id: Long, val text: String, val long: Boolean, val durationMs: Long = 0L)

    private val _messages = MutableSharedFlow<Msg>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val messages = _messages.asSharedFlow()

    /** 全局可见队列（Compose 可观察）：所有 Activity 的 overlay 共享同一份，切页不重播。无堆叠上限。 */
    val toasts = mutableStateListOf<Msg>()

    /** 正在播放出场滑出的 id（Compose 可观察）：卡片据此触发向右加速滑出。 */
    val exiting = mutableStateListOf<Long>()

    /** 每条消息的自动消失 job，划走时取消，避免重复计时。 */
    private val timers = mutableMapOf<Long, Job>()

    /** 全局自增 id，作为消息唯一标识。 */
    private val idGen = AtomicLong(0L)

    /** 进程级作用域：主线程、单例，承载唯一消费者与所有计时。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        // 进程内唯一的消息消费者。object 首次访问（首次 show / 首次渲染 overlay）时启动。
        scope.launch {
            messages.collect { enqueue(it) }
        }
    }

    /**
     * 投递一条通知。非挂起、线程安全，可从任意上下文调用。
     *
     * ★ 两种主题统一走本 M3E toast 队列：COUI 官方 Snackbar 在手表屏上触摸范围/位置
     *   一直无法正确工作，用户要求 COUI 也直接复用本自绘 toast。取色由 [NoticeThemeRuntime]
     *   的 m3 镜像承载——M3E 分支写 MD3 容器色，COUI 分支写 COUI 桥接色（coui 蓝下为蓝色），
     *   故本 toast 在两种主题下都能跟随当前主题色。
     */
    fun show(text: String, long: Boolean = false) {
        _messages.tryEmit(Msg(idGen.incrementAndGet(), text, long))
    }

    /**
     * 投递一条「测试用特殊 toast」：按指定时长停留（M3E Toast 测试脚本用，30s）。
     * 与 [show] 共用同一队列/overlay/出场动画，仅自动消失时长不同。
     */
    fun showSpecial(text: String, durationMs: Long) {
        _messages.tryEmit(Msg(idGen.incrementAndGet(), text, false, durationMs))
    }

    /** 清掉所有测试用特殊通知，用于重播/中断彩蛋时清场；普通通知不受影响。 */
    fun clearSpecial() {
        for (msg in toasts.toList()) {
            if (msg.durationMs > 0L) finalizeDismiss(msg.id)
        }
    }

    /** 入队（主线程）：新消息插到列表头 = reverseLayout 下视觉最底部。无堆叠上限。 */
    private fun enqueue(msg: Msg) {
        toasts.add(0, msg)
        val duration = if (msg.durationMs > 0L) msg.durationMs
                       else if (msg.long) DURATION_LONG_MS else DURATION_SHORT_MS
        timers[msg.id] = scope.launch {
            delay(duration)
            beginExit(msg.id)
        }
    }

    /** 计时到点：标记进入出场态，由卡片播放向右加速滑出；并设兜底确保最终移除。 */
    private fun beginExit(id: Long) {
        timers.remove(id)?.cancel()
        if (id in exiting) return
        if (toasts.none { it.id == id }) return
        exiting.add(id)
        // 兜底：卡片不在前台（overlay 未组合、无人播放动画）时，也要最终移除，避免残留。
        scope.launch {
            delay(EXIT_ANIM_MS + 100L)
            finalizeDismiss(id)
        }
    }

    /** 卡片滑出动画完成后调用：真正移除。幂等，可从手势/出场动画/兜底任一路径调用。 */
    fun finalizeDismiss(id: Long) {
        timers.remove(id)?.cancel()
        exiting.remove(id)
        toasts.removeAll { it.id == id }
    }

    /** 兼容旧调用：等价于 [finalizeDismiss]。 */
    fun dismiss(id: Long) = finalizeDismiss(id)
}

/**
 * M3E 通知 overlay：挂在 [NevisTheme] 内容层最上方，填满整屏但只在底部渲染条目，
 * 其余区域不截获点击。
 *
 * - **共享状态**：只读 [M3eToast.toasts]，自身不订阅消息流、不持有计时 —— 故 Activity
 *   切换不会重播（详见 [M3eToast] 的注释）。
 * - **配色**：容器用 `primaryContainer / onPrimaryContainer`，取自 [MaterialTheme.colorScheme]，
 *   由 [NevisTheme] 的莫奈种子色生成并随浅/深模式切换 —— 真正跟随取色，非中性灰。
 * - **堆叠**：新消息在最底、旧的往上叠；条目独立圆角卡片、间距 8dp，**无条数上限**。
 * - **出场**：计时到点后卡片向右逐渐加速滑出（见 [M3eToast] 出场动画说明）。
 * - **触摸**：仅卡片矩形内响应左右滑动删除；卡片外的空白/底部区域点击穿透到底层 App。
 * - **删除**：每条可左右滑；滑过阈值先做滑出动画再移除。
 */
@Composable
fun M3eToastOverlay() {
    // 根 Box 仅用于把列表锚定到底部居中。Box 无 pointerInput/clickable，不拦截触摸：
    // 卡片之外的空白区域点击会穿透到底层 content()（设计要求"触摸仅在 toast 卡片内"）。
    // ★ 实时监测 FAB 可见性（NevisPage 进程级上报），有 FAB 时整叠上移到 FAB 之上（88dp），
    //   无 FAB 时贴回左下角（8dp，先前版本位置）。animateDpAsState 提供连贯位移动画。
    val fabVisible by BarLayoutRuntime.fabVisible
    val toastBottom by animateDpAsState(
        targetValue = if (fabVisible) 88.dp else 8.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "toastBottomClearance",
    )

    // ★ 出屏销毁阈值（本次要求）：多条 toast 从底部往上叠，顶部溢出屏幕后继续往上堆叠；
    //   当某张卡片的布局底边越过「屏幕顶部再往上 0.5×屏幕高度」时，直接销毁该控件。
    //   窗口高度按 px 实测（比 LocalConfiguration 的 dp 更准，含显示大小/折叠屏等变化）。
    //   用布局坐标（positionInWindow）而非 graphicsLayer 位移动画，避免入场/补位瞬间的抖动误判。
    var windowHeightPx by remember { mutableFloatStateOf(0f) }
    val destroyTopPx = -0.5f * windowHeightPx
    Box(Modifier.fillMaxSize().onSizeChanged { windowHeightPx = it.height.toFloat() }) {
        Column(
            modifier = Modifier
                // ★ 靠屏幕左侧：由 BottomCenter 改为 BottomStart。
                .align(Alignment.BottomStart)
                // ★ 关键修复（堆叠溢出方向）：Column 默认受父 Box 传入的 maxHeight=屏高 约束，
                //   内容超高时会被 clamp 到屏高、溢出发生在【底部】——最新 toast 被挤到屏幕下方之外，
                //   而顶部老 toast 卡在 y≈0 永远到不了出屏销毁阈值（表现为"最上面直接消失/最下面被挤出"）。
                //   wrapContentHeight(unbounded=true) 让 Column 以【无限高】测量自身（高度=全部内容高度，
                //   可超过屏高），再配合 align=BottomStart 把【底边钉在屏幕底部】→ 整叠向上溢出：
                //   最新 toast 始终留在显示区内，最老 toast 被逐级顶出屏幕顶部，越过 destroyTopPx 后销毁。
                .wrapContentHeight(unbounded = true)
                // bottom 由 fabVisible 实时驱动：有 FAB 上移到 88dp，无 FAB 贴回 8dp。
                .padding(start = 16.dp, end = 16.dp, bottom = toastBottom),
            verticalArrangement = Arrangement.spacedBy(8.dp), // 独立卡片间距
        ) {
            // ★ 保持普通 Column（不能换回 LazyColumn），一条改动同时满足三点：
            //   (1) 无滚动手势节点 → 卡片外/底部区域触摸穿透到底层 App（"触摸仅在卡片内"）；
            //   (2) 无高度约束、无 clip → 多条 toast 占满屏幕时顶部自然溢出到屏幕外，不被压缩/阻挡（本次反馈）；
            //   (3) 增删位的连贯动画改由每张卡片内部的 reflowY 实现（见 SwipeableToastCard），等效原 animateItem。
            val gapPx = with(LocalDensity.current) { 8.dp.toPx() }
            val count = M3eToast.toasts.size
            // toasts 新消息在头部，asReversed 使其显示在视觉最底部。
            M3eToast.toasts.asReversed().forEachIndexed { index, msg ->
                key(msg.id) {
                    // slot = 从底部数第几个（0 = 最新、最底）。新 toast 插入后老卡片 slot +1 → 触发补位动画。
                    // 用 key(msg.id) 让每张卡片的状态跟随消息本身，增删时不会错位复用。
                    val slot = count - 1 - index
                    SwipeableToastCard(msg = msg, slot = slot, gapPx = gapPx, destroyTopPx = destroyTopPx)
                }
            }
        }
    }
}

/**
 * 单条可左右滑删除的独立圆角通知卡片（外观退回 0.4.61 版）。
 *
 * 位移动画走 Compose 标准写法：
 * - 入场：「从下往上快速位移 + 放大 + 回弹」—— 单个低阻尼 [spring]（overshoot > 1）
 *   同时驱动 translationY（从下方冲上、过冲后回落）与 scale（放大后回弹），标准 expressive 手感；
 * - 出场：「向右逐渐加速移出」—— 观察到 [M3eToast.exiting] 含自身 id 后，沿 X 正向以
 *   ToastExitEasing（慢起快收＝逐渐加速）滑出屏幕，结束回调 [M3eToast.finalizeDismiss]；
 * - 手势跟手：[detectHorizontalDragGestures] + [Animatable.snapTo]；
 * - 划出：[Animatable.animateTo] + [tween]（同样使用加速 easing）；回弹复位：[spring]；
 */
@Composable
private fun SwipeableToastCard(
    msg: M3eToast.Msg,
    slot: Int = 0,
    gapPx: Float = 0f,
    destroyTopPx: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val enter = remember { Animatable(0f) } // 0 = 下方且缩小，1 = 就位；overshoot >1 产生回弹
    // ★ 增删位补间：用 animateFloatAsState 让「显示槽位」在 composition 阶段就平滑追随 slot，
    //   补偿量 = (slot - animatedSlot) * 单条步长，在 graphicsLayer 里叠加到 translationY。
    //   关键点：animateFloatAsState 的首帧值就是旧 slot，故布局跳到新槽位的那一帧卡片仍停在旧
    //   视觉位置，随后平滑滑入新位 —— 不像 LaunchedEffect+snapTo 那样出现"先到新位又被拉回"的抽动。
    val animatedSlot by animateFloatAsState(
        targetValue = slot.toFloat(),
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
        label = "toastReflow",
    )
    var itemWidthPx by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableFloatStateOf(0f) }
    var dismissed by remember { mutableStateOf(false) }

    // ★ 出屏自毁（本次要求）：多条 toast 往上叠，顶部溢出屏幕后仍继续上移叠加；
    //   当本卡片的**布局底边**越过 destroyTopPx（= 屏幕顶部再往上 0.5×屏高）时，直接销毁本控件。
    //   - 取 onGloballyPositioned 的布局坐标（positionInWindow），不含 graphicsLayer 的入场/补位
    //     位移动画 → 判定稳定，不会因瞬时回弹误判；
    //   - 自毁只发生在列表最顶端的老卡片：本卡片被移除后，下方所有卡片 slot 重新编号时
    //     「从底数第几」不变（见 overlay 的 slot = count-1-index），故最下面 toast 布局不受影响；
    //   - isOffscreen 在布局回调里只置位一个本地布尔，真正的移除放到 LaunchedEffect 里做，
    //     避免在 layout 阶段写全局 SnapshotStateList 触发重组异常。
    var isOffscreen by remember { mutableStateOf(false) }

    // 入场：从下往上快速位移 + 放大 + 回弹。低阻尼 spring 让数值冲过 1 再回落，
    // translationY/scale 因此自然产生过冲回弹，无需手写多段动画。
    LaunchedEffect(msg.id) {
        enter.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f))
    }

    // 出屏自毁：布局回调置位 isOffscreen 后，在安全阶段移除本条（幂等）。
    LaunchedEffect(isOffscreen) {
        if (isOffscreen) M3eToast.finalizeDismiss(msg.id)
    }

    // 出场（自动计时到点）：向右逐渐加速滑出 → 真正移除。手势划出走下方 dismiss()，二者幂等。
    val isExiting = msg.id in M3eToast.exiting
    LaunchedEffect(isExiting) {
        if (isExiting && !dismissed) {
            dismissed = true
            offsetX.animateTo(
                targetValue = max(itemWidthPx, 480f) + 240f,
                animationSpec = tween(EXIT_ANIM_MS.toInt(), easing = ToastExitEasing),
            )
            M3eToast.finalizeDismiss(msg.id)
        }
    }

    // 手势划出屏幕 → 从全局队列移除。方向跟随手势，同样用加速 easing。
    suspend fun dismissBySwipe() {
        if (dismissed) return
        dismissed = true
        val dir = if (offsetX.value >= 0f) 1f else -1f
        offsetX.animateTo(
            targetValue = dir * (max(itemWidthPx, 480f) + 240f),
            animationSpec = tween(EXIT_ANIM_MS.toInt(), easing = ToastExitEasing),
        )
        M3eToast.finalizeDismiss(msg.id)
    }

    // 通知 overlay 已挂到 MainActivity 顶层（主题外），取色走进程级镜像（由 NevisTheme 写入）。
    val toastContainer = NoticeThemeRuntime.m3Container.value
    val toastOnContainer = NoticeThemeRuntime.m3OnContainer.value
    Surface(
        shape = RoundedCornerShape(TOAST_CORNER),
        color = toastContainer, // 莫奈取色保留（从镜像读，跟随当前主题）
        contentColor = toastOnContainer,
        modifier = modifier
            .onSizeChanged {
                itemWidthPx = it.width.toFloat()
                itemHeightPx = it.height.toFloat()
            }
            // ★ 出屏检测（本次要求）：读**布局坐标**底边（positionInWindow，不含 graphicsLayer
            //   的入场/补位位移动画 → 判定稳定），底边越过 destroyTopPx（屏幕顶部再上移 0.5×屏高）
            //   即置位 isOffscreen，由上面的 LaunchedEffect 销毁本控件。
            .onGloballyPositioned { coords ->
                val bottomY = coords.positionInWindow().y + coords.size.height
                if (!isOffscreen && destroyTopPx < 0f && bottomY < destroyTopPx) {
                    isOffscreen = true
                }
            }
            .graphicsLayer {
                val e = enter.value
                translationX = offsetX.value
                // 入场位移 + 增删位补间位移叠加。补间 = (新槽位 - 平滑显示槽位) * 单条步长：
                // 插/删那一帧 animatedSlot 仍是旧值 → 补偿把本条拉回旧视觉位，随后平滑滑入新位。
                val reflowOffset = (slot - animatedSlot) * (itemHeightPx + gapPx)
                translationY = (1f - e) * itemHeightPx + reflowOffset
                val s = 0.82f + 0.18f * e                 // 放大：0.82 → 1，过冲时 >1 再回弹
                scaleX = s
                scaleY = s
                alpha = e.coerceIn(0f, 1f) * (
                    1f - (abs(offsetX.value) / (max(itemWidthPx, 480f) * 1.4f)).coerceIn(0f, 0.6f)
                    )
            }
            .pointerInput(msg.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(offsetX.value) > itemWidthPx * 0.32f) {
                                dismissBySwipe()
                            } else {
                                offsetX.animateTo(0f, spring())
                            }
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = msg.text,
                style = NoticeThemeRuntime.m3Body.value ?: MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Start, // ★ 文字排版靠左（本轮要求），多行也保持左对齐。
                maxLines = 2,
            )
        }
    }
}

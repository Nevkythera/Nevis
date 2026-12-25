package com.Nevkythera.OnyxUIEnhance.Nevis.ui.transition

import android.view.ViewConfiguration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.CouiOverscrollConnection
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Which half of a C17 window a [SharedElementWindowLayer] paints. Mirrors ONextBox's
 * `FeatureWindowSurface`: the SAME animated frame is rendered twice — the [Icon] half (the source
 * card snapshot) is mounted BELOW the stable chrome, and the [Task] half (the real page + hit
 * layer) is mounted ABOVE it. That split is exactly what keeps the nav bar / top bar from being
 * covered by a shrinking card on the way back, the way ONextBox layers its bottom chrome.
 */
internal enum class SharedWindowSurface { Icon, Task }

/**
 * Renders the floating window that carries the detail content from the source card rectangle to
 * full screen. The content is laid out at full viewport size and scaled into the animated frame,
 * so it never re-composes while the window grows — the same trick ONextBox's C17FeatureWindowLayer
 * uses with `placeWithLayer`.
 *
 * @param surface [Icon] paints only the card snapshot (mount below the chrome); [Task] paints the
 *   real page and the closing hit layer (mount above the chrome). Both halves read the same frame
 *   and the same predictive transform, so they move as one window split across the chrome layer.
 */
@Composable
internal fun SharedElementWindowLayer(
    controller: SharedElementController,
    viewport: androidx.compose.ui.geometry.Rect,
    modifier: Modifier = Modifier,
    /** Explicit animation to render. Null = the controller's foreground animation. */
    animation: LaunchAnimation? = null,
    /** Explicit session. Null = the controller's foreground session. */
    sessionOverride: LaunchSession? = null,
    /** Called when a self-driven outgoing window has fully closed, so it can be retired. */
    onOutgoingFinished: ((LaunchAnimation) -> Unit)? = null,
    /** Which half of the window this layer paints. See [SharedWindowSurface]. */
    surface: SharedWindowSurface = SharedWindowSurface.Task,
    content: @Composable () -> Unit,
) {
    if (viewport.width <= 0f || viewport.height <= 0f) return
    val density = LocalDensity.current
    val isOutgoing = animation != null
    val anim = animation ?: controller.animation
    val session = sessionOverride ?: controller.session ?: return
    val direction = anim?.direction ?: LaunchDirection.Opening
    // Outgoing windows own a per-window motion (geometry/radius); the foreground uses the tracks
    // on the controller. This is ONextBox's FeatureLaunchMotion-per-animation architecture.
    val motion = anim?.motion
    // An outgoing closing window self-drives its own motion to 0 in a LaunchedEffect, decoupled
    // from the foreground spring and from the global workspace tracks. ONLY the Icon surface drives
    // it — ONextBox's `C17ClosingFeatureWindowLayer` guards with `surface != Task` so the two halves
    // of the same window (mounted above/below the chrome) never run the animation twice.
    if (isOutgoing && surface == SharedWindowSurface.Icon && motion != null && onOutgoingFinished != null) {
        val finished by rememberUpdatedState(onOutgoingFinished)
        LaunchedEffect(anim, viewport) {
            val closeSpecs = specsFor(LaunchDirection.Closing)
            coroutineScope {
                val radiusJob = launch {
                    motion.radius.animateTo(
                        0f,
                        initialVelocity = anim.initialVelocity?.radius ?: motion.radius.velocity,
                        animationSpec = closeSpecs.radius,
                    )
                }
                try {
                    motion.geometry.animateTo(
                        0f,
                        initialVelocity = anim.initialVelocity?.geometry ?: motion.geometry.velocity,
                        animationSpec = closeSpecs.geometry,
                    )
                } finally {
                    radiusJob.cancel()
                }
            }
            finished(anim)
        }
    }
    val frame by remember(controller, session, direction, viewport, motion) {
        derivedStateOf {
            // On close, land on this window's captured return origin (scroll-follow for the
            // foreground via currentOrigin; frozen at handoff for an outgoing window), mapped to
            // the workspace scale. On open, start from the press-time rect.
            val origin = if (direction == LaunchDirection.Closing) {
                anim?.returnOrigin ?: controller.currentOrigin(session)
            } else session.origin
            // Foreground closing: deliver the raw finger drag as a post-lerp top offset so it is
            // never scaled down by the geometry spring (fixes "跟手但卡在顶部内侧"). An outgoing
            // window has a frozen returnOrigin and must NOT consume the foreground's live drag.
            val dragOffset = if (direction == LaunchDirection.Closing && !isOutgoing) {
                controller.closeDragOffset
            } else 0f
            val geo = motion?.geometry?.value ?: controller.geometry.value
            val computed = windowFrame(
                origin = origin,
                viewport = viewport,
                geometryProgress = geo,
                radiusProgress = motion?.radius?.value ?: controller.radius.value,
                direction = direction,
                extraTopOffset = dragOffset,
                extraLeftOffset = if (direction == LaunchDirection.Closing && !isOutgoing) {
                    controller.homePagerXOffset()
                } else 0f,
            )
            val nowMs = System.currentTimeMillis()
            if (nowMs - controller.lastFrameDiagLogMs >= 90L) {
                controller.lastFrameDiagLogMs = nowMs
                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                    "SharedAnim",
                    "frame.dir=${direction} originTop=${"%.0f".format(origin.top)} srcTop=${"%.0f".format(origin.top - viewport.top)} geo=${"%.3f".format(geo)} frameTop=${"%.0f".format(computed.top)} frameH=${"%.0f".format(computed.height)} drag=${"%.0f".format(dragOffset)}",
                    com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
                )
            }
            computed
        }
    }
    // Closing hit layer (ONextBox FeatureLaunchQueueHitLayer). Only the FOREGROUND window drives
    // the Home list's scroll state; outgoing leashes accept a tap to promote themselves (A→B→A)
    // but never scroll, so parallel windows cannot multiply the delta. The hit layer is mounted
    // BELOW as a frame-sized child of the root box — its `scrollable` consumes drags with Compose's
    // native touch-slop + fling + nestedScroll. Taps are deliberately NOT consumed on the
    // foreground window: the still-composed Home scene beneath receives them first in Compose's
    // bottom-up Main pass (ONextBox hit regions -> onOpen), so a RETURN never reverses back open.
    // Outside the frame nothing is mounted either, so events fall through to the real Home card.
    val homeScrollState = if (direction == LaunchDirection.Closing && !isOutgoing) {
        controller.currentHomeScrollState()
    } else null
    // Predictive back applies a finger-paced C17 collapse transform to the whole leash: the window
    // shrinks toward the swipe edge and offsets vertically with the touch delta. On commit the
    // controller keeps this same motion alive and springs ITS OWN progress back to 0 on the reset
    // spring (400/1), while the inner geometry independently closes on the close spring (160/0.84).
    // The outer transform is applied verbatim — never blended onto `geometry`. That blend was the
    // bug: it froze the outer transform at its last hand frame and detached the window from the
    // finger. ONextBox's C17FeatureWindowLayer applies the transform directly.
    val backMotion = controller.predictiveBackMotion ?: anim?.predictive
    // C17 rounded-window clipping is needed ONLY while the predictive gesture is live (the window
    // is scaled down into a rounded card that follows the finger). After commit, the SAME motion
    // stays attached as `anim.predictive` while its progress springs back to 0; keeping clip=true
    // then crops the Icon plate / Task page to the layer's full-screen bounds the instant a drag
    // pushes `frame.top` negative — the plate vanishes at the top edge and "can't travel above the
    // screen". Down/left/right looked fine only because the predictive translation carried the WHOLE
    // layer (clip included) off those edges; the upward translation was pinned inside the screen.
    // Both halves already clip themselves to `frame.cornerDp`, so drop the outer layer clip during
    // the close — this is what finally lets a dragged plate cross the top edge, matching the other
    // three sides.
    val predictiveGestureActive = controller.predictiveBackMotion != null
    val predictiveModifier = if (backMotion != null) {
        Modifier.graphicsLayer {
            val transform = backMotion.toC17Transform(viewport, density.density)
            scaleX = transform.scale
            scaleY = transform.scale
            translationX = transform.translationX
            translationY = transform.translationY
            transformOrigin = TransformOrigin(0f, 0f)
            shape = RoundedCornerShape(WINDOW_CORNER_DP.dp)
            clip = predictiveGestureActive
        }
    } else Modifier
    // The closing hit layer is a frame-sized CHILD (mounted after the task surface below), not a
    // full-screen modifier: its bounds ARE the window rect, so `scrollable` consumes drags exactly
    // on the window and everything outside falls through to the Home cards beneath. It carries the
    // predictive transform is applied ONLY to the visual subtree (icon plate + task content).
    // The closing hit layer is mounted on a SEPARATE, untransformed sibling root below — mirroring
    // ONextBox's FeatureLaunchQueueHitLayer, independent of C17FeatureWindowLayer's predictive
    // graphicsLayer. If the scrollable hit layer sat INSIDE the scaled/translated layer, Compose
    // would inverse-map pointer coordinates through that per-frame-changing transform, and the
    // card's own settle displacement would leak into the list scroll delta ("卡片位移串到滚动").
    // On the stable root the hit layer consumes pure screen-space drags.
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(predictiveModifier)) {
        // C17 "source plate" — ONextBox's C17FeatureWindowIcon. The real card hid its pixels
        // (alpha=0, layout slot kept) and this root-level plate takes over its visual while the
        // window grows. It lives OUTSIDE the scroll container, so it scales/translates freely
        // without being clipped. Visible while the task surface is not yet opaque; the opaque task
        // then paints over the exact same frame rect, giving a seamless card -> page fade-in.
        // Icon surface ONLY — mounted BELOW the stable chrome, so a shrinking card on the way back
        // passes UNDER the nav bar / top bar instead of covering them (ONextBox Icon surface).
        if (surface == SharedWindowSurface.Icon && frame.taskAlpha < 1f) {
            // Read the snapshot in composition so a newly captured bitmap subscribes this layer.
            // Outgoing windows carry their OWN card snapshot; the foreground reads the controller's.
            val snapshot = anim?.snapshot ?: controller.activeSnapshot
            // frame geometry is already in window PIXELS (it comes from boundsInWindow), so it
            // must NOT be multiplied by density again — ONextBox's `rect.width.toDp().roundToPx()`
            // is a px→dp→px round-trip that lands back on the same pixel value. Multiplying here
            // inflated every plate ~density× and constrainWidth clamped it to full-screen width,
            // which is why the card stretched and never landed at its real size.
            // Preserve the snapshot's own aspect ratio so the plate scales uniformly instead of
            // being rubber-stretched onto the morphing frame's changing aspect ratio.
            val sourceAspect = remember(snapshot) {
                if (snapshot != null && snapshot.height > 0) {
                    snapshot.width.toFloat() / snapshot.height.toFloat()
                } else 0f
            }
            // PLATE SIZE DIAGNOSTIC: if the captured bitmap was clipped by LazyColumn to only the
            // visible strip (e.g. 366x208), sourceAspect ~1.76 and frame.width/sourceAspect ~208 —
            // a plate whose top=-208 then has its bottom at y=0 (whole card painted above screen).
            // frame.height (449) is the un-clipped full card rect and is what the plate MUST use.
            val nowMs = System.currentTimeMillis()
            if (nowMs - controller.lastPlateDiagLogMs >= 120L) {
                controller.lastPlateDiagLogMs = nowMs
                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                    "SharedAnim",
                    "plate.size snap=${if (snapshot != null) "${snapshot.width}x${snapshot.height}" else "null"} aspect=${"%.3f".format(sourceAspect)} frameW=${"%.0f".format(frame.width)} frameH=${"%.0f".format(frame.height)} oldPlateH=${"%.0f".format(if (sourceAspect > 0f) frame.width / sourceAspect else frame.height)}",
                    com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
                )
            }
            // PROBLEM 3 FIX: the plate must be allowed to travel OUTSIDE the viewport as the list
            // scrolls the source card off-screen. Do NOT clamp its size with constrainWidth/Height
            // (the parent is fillMaxSize, so those clamp to the screen bounds) and do NOT clip it to
            // the viewport — placeWithLayer coordinates may be negative / beyond the screen. The
            // only clip is the card's own interpolated corner radius.
            // PROBLEM 1 FIX: place the plate with a plain `.offset` + `.size` instead of a custom
            // `layout { placeWithLayer(...) }`. placeWithLayer puts the child inside a layout node
            // whose own bounds are only (width,height) at the parent's origin; combined with the
            // node-level `.clip()` this truncated the plate as soon as `frame.top` went negative
            // (card scrolled past the TOP of the screen) — exactly "卡在屏幕上边缘 / 移不到 topbar
            // 上侧". An `offset` accepts negative/large coordinates and is never clipped by its
            // own bounds, so the plate now follows the frozen origin + scroll compensation all the
            // way out of the viewport (ONextBox's C17FeatureWindowIcon uses this same offset form).
            // SIZE: the plate IS the card's own snapshot, so it must keep the SNAPSHOT's aspect
            // ratio and scale uniformly with frame.width. `frame` morphs the Task surface (the real
            // detail page) from the card rect to full screen, so its aspect is deliberately stretched
            // toward the viewport ratio (width ~366->390, height 383->502). Sizing the plate to
            // frame.width x frame.height forced the fixed-ratio snapshot into that ever-narrower
            // rect; Crop then scaled it up by the height ratio (~1.3x) and cropped both sides —
            // "所有卡片替身等比例放大". Deriving height from the snapshot aspect keeps the plate a
            // uniform, uncropped copy of the card. Safe now that the snapshot is complete
            // (capture.scope confirmed 366x383); the old 208px-strip case that motivated
            // frame.height no longer occurs.
            val plateWidth = frame.width.roundToInt().coerceAtLeast(1)
            val plateHeight = if (sourceAspect > 0f) {
                (frame.width / sourceAspect).roundToInt().coerceAtLeast(1)
            } else frame.height.roundToInt().coerceAtLeast(1)
            Box(
                modifier = Modifier
                    .offset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }
                    .size(
                        width = with(density) { plateWidth.toDp() },
                        height = with(density) { plateHeight.toDp() },
                    )
                    .graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha },
            ) {
                // Clip + backing colours live on an INNER box sized exactly to the plate. The clip
                // therefore only rounds the plate's own corners and never trims its position in the
                // viewport. A preference/setting row's snapshot is transparent (its background is
                // painted by the parent COUI Card, outside the captured node); the two backing
                // layers reproduce the real row's colour. Opaque card snapshots cover them fully.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(frame.cornerDp.dp))
                        .background(COUITheme.colorScheme.surface)
                        .background(COUITheme.colorScheme.cardBackground),
                ) {
                    if (snapshot != null) {
                        // The plate container is sized to frame.width x frame.height, whose ASPECT
                        // RATIO changes on every animation frame (card ratio -> full-viewport ratio).
                        // FillBounds rubber-stretches the fixed-ratio snapshot onto that changing
                        // aspect => "所有卡片替身异常拉伸". Crop keeps the snapshot's own aspect
                        // (uniform scale, centered crop), so it fills the plate WITHOUT distortion.
                        // This mirrors the Task surface, which also uses a uniform scale + clip.
                        Image(
                            bitmap = snapshot,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        }
        // Task surface ONLY — mounted ABOVE the stable chrome so the real page covers the nav bar
        // while open, exactly like ONextBox's Task surface. Its hit layer must also sit above the
        // chrome, otherwise the navbar would swallow window taps during a return.
        if (surface == SharedWindowSurface.Task) {
        // ONextBox's C17FeatureWindowLayer: the task surface is laid out at the animated frame's
        // exact rect (via a left/top offset + fixed size), clipped to the interpolated corner
        // radius, and its CONTENT is measured at full viewport size then scaled down uniformly.
        // The uniform scale + viewport-sized content is what makes it a coherent layer clip
        // instead of a squashed window: the page keeps its full-screen geometry and is only
        // revealed through a shrinking, corner-clipped window frame.
        // TOP-EDGE FIX (same class of bug already fixed on the Icon plate above): a `.layout` node
        // whose own bounds are only (width,height) at the parent's origin, with the child moved by
        // `placeWithLayer(frame.left, frame.top)` and a node-level `.clip = true`, CLIPS the child
        // as soon as frame.top goes negative. When the source card is scrolled partly above the
        // screen (top < 0), the whole detail surface got cropped to y>=0 — the page looked like it
        // was "pushed down into the screen". `placeWithLayer` positions the content relative to a
        // fixed (0,0)-(width,height) clip window, so a negative top slides the CONTENT out from
        // under that window instead of moving the window with it. Placing the whole node with
        // `.offset { IntOffset(frame.left, frame.top) }` MOVES the node (and its clip) together, so
        // the corner clip stays glued to the plate at any negative/large coordinate — exactly the
        // fix that made the Icon plate cross the top edge. The inner Layout now places its
        // viewport-sized, uniformly-scaled content at (0,0) inside this node.
        Box(
            modifier = Modifier
                .offset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }
                .size(
                    width = with(density) { frame.width.roundToInt().toDp() },
                    height = with(density) { frame.height.roundToInt().toDp() },
                )
                .graphicsLayer {
                    alpha = frame.taskAlpha
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .graphicsLayer {
                    shape = RoundedCornerShape(frame.cornerDp.dp)
                    clip = true
                }
                .background(COUITheme.colorScheme.surface),
        ) {
            Layout(
                content = {
                    Box(
                        Modifier
                            .fillMaxSize()
                            // Report the FIRST real content frame of a cold-opening foreground
                            // window. The controller gates its opening spring on this signal so a
                            // freshly-composed movable tree (first card tap) is laid out before the
                            // animation advances — no "spring runs but nothing renders" stall. The
                            // controller's `session === s` guard makes repeat calls harmless.
                            .onGloballyPositioned {
                                if (!isOutgoing && direction == LaunchDirection.Opening) {
                                    controller.markContentReady(session)
                                }
                            },
                    ) { content() }
                },
                modifier = Modifier.fillMaxSize(),
            ) { measurables, constraints ->
                // Measure content at the full viewport, then apply ONE uniform scale (derived from
                // width only) at place time. ONextBox does this so the detail page never stretches
                // to match a changing aspect ratio — the corner-clipped frame does the revealing.
                val child = measurables.single().measure(
                    Constraints.fixed(
                        viewport.width.roundToInt().coerceAtLeast(1),
                        viewport.height.roundToInt().coerceAtLeast(1),
                    )
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    child.placeWithLayer(0, 0) {
                        val scale = frame.width / viewport.width
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }
        }
        } // end if (surface == Task) — visual subtree done
        } // end visual subtree Box (predictive-transformed)

        // Closing hit layer (ONextBox FeatureLaunchQueueHitLayer). Mounted on the STABLE root,
        // OUTSIDE the predictive-transformed visual Box — exactly like ONextBox's hit layer at
        // Root.kt, independent of the window's predictive graphicsLayer. Two regions:
        //  * frame-sized `scrollable` — consumes drags with pure screen deltas to drive the Home
        //    list (touch-slop + fling + nestedScroll); the card's settle displacement can't leak.
        //  * CARD-sized tap region at the source card's origin rect — ONextBox's per-card hit
        //    region (`featureLaunchHitRegions`): a tap THERE interrupts the retreat and reopens.
        //  Everything outside both regions falls through to the real Home cards beneath.
        if (surface == SharedWindowSurface.Task && direction == LaunchDirection.Closing) {
            // ─────────────────────────────────────────────────────────────────────────────
            // 单个、全屏、边界恒定的 hit 节点（对齐 ONextBox 的 FeatureLaunchQueueHitLayer 常驻思想）。
            //
            // 为什么必须全屏 + 边界恒定（这是"抽搐"的真正根因）：
            //   上一轮把 frame 触摸节点从 `.layout{placeWithLayer}` 改成 `.offset { frame.left/top }`，
            //   frame 每帧都随回落弹簧变化 → 节点布局边界每帧移动。Modifier.scrollable 用「节点局部
            //   坐标」算 drag delta，节点一移动就产生虚假 delta → 滚动 Home → currentOrigin() 的滚动
            //   补偿改变 → frame 再移动 → 节点再移动…… 正反馈自激，表现为替身到顶栏附近来回"抽搐"。
            //   解法：hit 节点铺满全屏且从不随 frame 移动（fillMaxSize，无 offset/layout 位移），
            //   scrollable 拿到的是纯屏幕 delta，彻底切断这条 feedback 环。
            //
            // 为什么这样滑"当前卡片"也能消费：
            //   全屏节点覆盖整个屏幕，窗口/卡片/窗口外任何位置的拖动都命中同一个 scrollable，
            //   统一驱动 Home 列表——不再有"卡片区域挡住下层 scrollable"的问题。
            //
            // 点击与滑动的仲裁：用一个自定义 pointerInput 取代重叠的 card tap 节点。它在 Main pass
            //   观察 down→up，只有「位移在 touch-slop 内」才算点击；一旦超过 slop 就判定为拖动，
            //   直接 return 让 scrollable 独占手势（不会既滚又重开）。落点必须位于源卡片 rect 内
            //   才触发重开，否则把点击消费掉（不穿透到下面的 Home 卡片，避免退出动画期间误触
            //   打开新详情）。这样 ONextBox 的「同节点 scrollable + tap 共存」语义完全对齐。
            // ─────────────────────────────────────────────────────────────────────────────
            val returnOrigin = anim?.returnOrigin ?: controller.currentOrigin(session)
            // The plate's visual position now carries the raw drag as a post-lerp offset, so the
            // re-open hit region must follow the SAME offset or a tap on the dragged card would
            // miss it. Outgoing windows carry a frozen origin and no live drag (offset = 0).
            val hitDragOffset = if (!isOutgoing) controller.closeDragOffset else 0f
            val cardLeft = returnOrigin.hitLeft - viewport.left
            val cardTop = returnOrigin.hitTop - viewport.top + hitDragOffset
            val cardWidth = returnOrigin.hitWidth.coerceAtLeast(returnOrigin.restingWidth)
            val cardHeight = returnOrigin.hitHeight.coerceAtLeast(returnOrigin.restingHeight)
            val touchSlop = ViewConfiguration.get(androidx.compose.ui.platform.LocalContext.current)
                .scaledTouchSlop.toFloat()
            // OVERSCROLL LINKAGE (opt-in, beyond ONextBox): the hit layer's scrollable drives the
            // real Home list state, but — being a sibling overlay — its nestedScroll events never
            // reach the Home list's own overScrollVertical() node. So we attach a HEADLESS COUI
            // connection on THIS node: same COUIOverScrollAxis damping/RK4 spring as the standard
            // OverscrollNode, but no LayoutModifierNode (displacing the scrollable node itself
            // would feed its own layer offset back as a fake delta -> jitter). It publishes the
            // real damped offset into controller.overscrollOffsetPx, which BOTH the landing plate
            // (closeDragOffset) and the background scene (SharedElementSourceTransform) read, so
            // the two rubber-band and settle as one body.
            // Sign: COUI offsetPx is positive past the TOP edge (content pulled down). The plate
            // adds it directly and the background applies it as translationY — both move down,
            // matching the finger. No gating/hand-off: layout scrollOffset freezes at the edge, so
            // the two terms never fight (that dual-source gating was the old 错位 bug).
            // OWNER-ISOLATED: ONLY the closing FOREGROUND leash owns the global overscroll offset.
            // An outgoing parallel window has `homeScrollState == null` (no nestedScroll -> it never
            // produces an offset), so its connection stays null and it neither writes nor clears —
            // otherwise its unmount would clear the NEW foreground's live rubber-band ("下沉" suddenly
            // snapping + a few-px landing jump in rapid A<->B). A stable token fences every write/clear
            // to the owner, so a stale connection from a disposed window is ignored.
            val owner = remember(anim) { Any() }
            val ownsOverscroll = homeScrollState != null
            val overscroll = remember(anim, ownsOverscroll) {
                if (ownsOverscroll) {
                    CouiOverscrollConnection(isVertical = true) { offset ->
                        controller.publishOverscroll(owner, offset)
                    }
                } else null
            }
            overscroll?.let { it.screenSize = viewport.height }
            val overscrollScope = rememberCoroutineScope()
            LaunchedEffect(overscroll) {
                if (overscroll != null) {
                    controller.claimOverscroll(owner)
                    overscroll.attach(overscrollScope)
                }
            }
            DisposableEffect(overscroll) {
                onDispose {
                    if (overscroll != null) {
                        overscroll.reset()
                        // No-op if a newer foreground already took ownership.
                        controller.releaseOverscroll(owner)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (homeScrollState != null && overscroll != null) {
                            Modifier
                                // nestedScroll must wrap scrollable to act as its parent connection
                                // and receive the unconsumed `available` once the list hits an edge.
                                .nestedScroll(overscroll)
                                .scrollable(
                                    state = homeScrollState,
                                    orientation = Orientation.Vertical,
                                    // 与 ONextBox FeatureLaunchQueueHitLayer (FeatureWindowMotion.kt:665)
                                    // 一致：reverseDirection = true，手指方向以屏幕为准驱动底层 Home 列表。
                                    reverseDirection = true,
                                )
                        } else Modifier
                    )
                    .pointerInput(anim) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // 落点完全由列表真实滚动位置(closeDragOffset)驱动，pointerInput 只做
                            // 三向仲裁：点击重开 / 纵向交给 scrollable / 横向交给 pager。这里不再
                            // 累加任何裸 dy，也不设置任何 gate——那正是双源打架、动画销毁残留的根源。
                            // 只有"按下后位移始终在 slop 内、且抬起点仍在卡片 rect 内"才算点击重开。
                            var dragged = false
                            var horizontalDrag = false
                            var upX = down.position.x
                            var upY = down.position.y
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                upX = change.position.x
                                upY = change.position.y
                                val dx = upX - down.position.x
                                val dy = upY - down.position.y
                                if (dx * dx + dy * dy > touchSlop * touchSlop) {
                                    if (!dragged) {
                                        horizontalDrag = kotlin.math.abs(dx) > kotlin.math.abs(dy)
                                    }
                                    dragged = true
                                }
                                if (!change.pressed) break
                            }
                            if (horizontalDrag) {
                                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                                    "SharedAnim", "hit.result=yield-horizontal",
                                    com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
                                )
                                // Leave the event un-consumed: never reopen, never block the pager.
                                return@awaitEachGesture
                            }
                            if (dragged) {
                                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                                    "SharedAnim", "hit.result=drag homeScrollState=${homeScrollState != null}",
                                    com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
                                )
                                return@awaitEachGesture
                            }
                            // down 落在源卡片矩形内才重开；否则吞掉这次点击，不穿透到 Home。
                            val inCard = down.position.x >= cardLeft && down.position.x <= cardLeft + cardWidth &&
                                down.position.y >= cardTop && down.position.y <= cardTop + cardHeight
                            com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                                "SharedAnim",
                                "hit.result=tap inCard=$inCard down=(${down.position.x.toInt()},${down.position.y.toInt()}) cardRect=[${cardLeft.toInt()},${cardTop.toInt()},${(cardLeft + cardWidth).toInt()},${(cardTop + cardHeight).toInt()}]",
                                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
                            )
            if (inCard) {
                if (isOutgoing) {
                    if (anim != null) controller.promoteOutgoing(anim)
                } else {
                    controller.requestReopenFromCard()
                }
            } else if (!isOutgoing) {
                // Tap OUTSIDE the source card during the closing animation: the foreground detail
                // content covers the screen and its own clickable swallows the tap before it can
                // reach the Home card beneath (Compose fall-through is unreliable here; logs showed
                // `hit.result=tap inCard=false` with no following `card.tap`). Do a DETERMINISTIC
                // hit-test instead: add the viewport origin to convert node-local -> window coords,
                // then let the matched Home card fire its real click (seed + open -> handoffAndOpen
                // parallel A->B animation). No match = plain tap on empty space, do nothing.
                val wx = down.position.x + viewport.left
                val wy = down.position.y + viewport.top
                controller.hitTestAndOpenCard(wx, wy)
            }
                        }
                    }
            )
        }
    } // end stable root (hit layer on untransformed root; visual subtree above carries predictive transform)
}

/** Rounds the window layer to the interpolated corner radius. Kept separate so `clip` re-reads the
 * frame each frame without re-measuring the child. */
/**
 * Applies the C17 "source scene" treatment to whatever sits behind the leash: scale 1 -> 0.9 and
 * fade-out. Mirrors ONextBox's C17StableBaseSceneLayer geometry/alpha tracks.
 *
 * NO Compose-side pixel blur here. Blurring this subtree (whether via `Modifier.blur` or a layer
 * `renderEffect`) rasterises the whole page into a flat bitmap and severs COUI's runtime-shader
 * material/backdrop sampling — every material control (buttons, search capsule, chips, nav bar)
 * silently degrades to a flat grey block. The depth blur is instead applied at the WINDOW layer by
 * [WindowDepthBlur] (`setBackgroundBlurRadius`, CSE's ThemeSwitchDepthHost recipe): it blurs the
 * desktop revealed around the shrunken workspace, giving a true full-screen blur while the Compose
 * controls keep their live COUI 17 material rendering.
 */
@Composable
internal fun SharedElementSourceTransform(
    controller: SharedElementController,
    active: Boolean,
    content: @Composable () -> Unit,
) {
    val transformed = if (active) {
        Modifier.graphicsLayer {
            val scale = lerp(1f, SOURCE_SCALE, controller.workspaceScaleProgress().coerceIn(0f, 1f))
            scaleX = scale
            scaleY = scale
            alpha = 1f - controller.workspaceAlphaProgress().coerceIn(0f, 1f)
            transformOrigin = TransformOrigin.Center
            // OVERSCROLL LINKAGE: the whole Home scene rubber-bands by the SAME damped offset the
            // floating plate carries (closeDragOffset adds controller.overscrollOffsetPx). Both read
            // one value, so the container and plate move as one body and spring back together.
            // translationY is a post-scale pixel translate, so the 0.9 workspace scale does not
            // dilute it — it matches the plate's frame-top offset 1:1.
            translationY = controller.overscrollOffsetPx
        }
    } else Modifier
    Box(Modifier.fillMaxSize().then(transformed)) { content() }
}

/** Measures the host viewport in window coordinates. */
internal fun Modifier.reportViewport(onBounds: (androidx.compose.ui.geometry.Rect) -> Unit): Modifier =
    onGloballyPositioned { onBounds(it.boundsInWindow()) }

/** Convert a px offset to IntOffset via the current density. */
internal fun Float.pxToDpOffset(density: androidx.compose.ui.unit.Density) = (this / density.density)

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.transition

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orchestrates the C17-style shared-element transition on top of Navigation3.
 *
 * Ported feature-for-feature from ONextBox's Root controller. Three things matter for the "desktop"
 * feel and were the missing pieces in earlier ports:
 *
 * 1. INTERRUPTION — opening and closing share ONE set of Animatable tracks. A back press while the
 *    opening spring is still running just retargets those same tracks to 0; Animatable keeps the
 *    live value AND velocity, so the window reverses from its exact current frame (no snap/park).
 *    Animation jobs are scheduled (cancel-old / start-new) instead of awaited inside a blocking
 *    `collect`, so a new direction can interrupt the previous one immediately.
 * 2. RETURN-TO-ORIGIN — the tapped card keeps reporting its window rect while the transition runs
 *    (onGloballyPositioned). [liveOrigin] is that latest value, so a closing window lands back on
 *    wherever the card has scrolled to, not the frozen press-time rect ("从哪来回哪去").
 * 3. SOURCE ESCAPE — [activeSourceKey] tells the source card to hide its pixels (alpha=0) while its
 *    geometry slot is preserved. The visual is carried by a root-level floating leash that is a
 *    sibling of the scroll container, so its scale/translation is never clipped by the list.
 */
@Stable
class SharedElementController {
    /** Master switch from Settings. */
    var enabled by mutableStateOf(true)

    /** Full host bounds, measured once; the leash interpolates the card rect toward this. */
    var viewport by mutableStateOf(Rect.Zero)

    /** The active launch: route + the captured source-card rectangle. */
    var session by mutableStateOf<LaunchSession?>(null)
        private set

    /** The running foreground animation, or null at rest / in the settled-open state. */
    var animation by mutableStateOf<LaunchAnimation?>(null)
        private set

    /**
     * Windows that are closing in parallel while a NEW window opens on top — ONextBox's
     * `outgoingFeatureAnimations`. Each owns its own [LaunchMotion] (geometry/radius) and self-drives
     * to 0 inside its leash Composable, independent of the foreground's springs. This is what makes
     * "close A while opening B" show both windows animating instead of one hard-cutting.
     */
    val outgoingAnimations = mutableStateListOf<LaunchAnimation>()

    /** Gesture-owned predictive-back progress (snapped from BackEvent, never spring-driven). */
    var predictiveBackMotion by mutableStateOf<PredictiveBackMotion?>(null)
        private set

    /** Coroutine scopes injected by the host. */
    var predictiveScope: kotlinx.coroutines.CoroutineScope? = null
    var animationScope: kotlinx.coroutines.CoroutineScope? = null

    /** Set when the destination Nav entry has actually placed its readiness marker. */
    var readySession by mutableStateOf<LaunchSession?>(null)
        private set

    /**
     * Set when the floating window's REAL detail tree has laid out its first frame. On a cold
     * first tap the movableContent tree is composed for the very first time (network-backed detail
     * screen, images, many nodes); if the opening spring runs before that first frame, the window
     * animates while nothing is drawn yet — a visible "动画在算但不渲染" stall. A gated spring waits
     * for this signal so the very first frame already shows real content. Interrupt/parallel/
     * predictive-commit paths already have the tree cached and skip the gate.
     */
    var contentReadySession by mutableStateOf<LaunchSession?>(null)
        private set

    fun markContentReady(s: LaunchSession) {
        if (session === s) contentReadySession = s
    }

    /** True during the handoff frame so the nav entry renders a marker instead of the real tree. */
    var suppressTransition by mutableStateOf(false)
        private set

    /** Source card rectangle per route, so a back transition can land on the same card. */
    val origins = mutableMapOf<Route, LaunchOrigin>()

    /**
     * Latest window rect of the source card currently feeding the transition. Continuously
     * refreshed by the card's onGloballyPositioned, so closing follows scroll ("从哪来回哪去").
     */
    var liveOrigin by mutableStateOf<LaunchOrigin?>(null)
        private set

    /**
     * Home 列表在源卡片最后一次 onGloballyPositioned 上报时的滚动偏移。卡片随列表滚出视口被
     * LazyColumn 回收后回调停止、liveOrigin 冻结在屏幕边缘；此后用 (当前滚动 - 该值) 补偿冻结
     * 的 origin，替身才能继续随列表移出屏幕上/下边缘（ONextBox `atGridPosition` 等价手段）。
     */
    private var scrollAtSourceMeasure: Int? = null
    private var lastOriginLogMs = 0L
    private var lastPredictiveLogMs = 0L

    /**
     * Continuous HorizontalPager position (page index + offset fraction), written from MainActivity
     * every frame. While a closing leash runs, the Home page holding the source card can slide out
     * sideways under the finger; the returning window must translate by the SAME amount or its
     * landing x stays on the old screen position ("落点错位"). [homePagerPageAtLaunch] is the anchor
     * captured when the leash launches, so the compensation is purely the pager displacement since
     * then. Decays to zero at full-screen in [windowFrame] so the foreground detail never shifts.
     */
    var homePagerPage by mutableFloatStateOf(0f)
    private var homePagerPageAtLaunch = 0f

    /** Horizontal pager displacement (px) to compensate a closing window's landing left. */
    fun homePagerXOffset(): Float = -(homePagerPage - homePagerPageAtLaunch) * viewport.width
    /** Rapid-switch diagnostic: the launch-time pager anchor, exposed read-only for logging. */
    val homePagerPageAtLaunchDebug: Float get() = homePagerPageAtLaunch
    /** Throttle for per-frame frame-geometry diagnostics (open + close). */
    var lastFrameDiagLogMs = 0L
    /** Throttle for the Icon-plate size diagnostic (snapshot aspect vs frame). */
    var lastPlateDiagLogMs = 0L
    /** Throttle for the capture-layer DrawScope size diagnostic. */
    var lastCaptureDiagLogMs = 0L

    /**
     * Closing return anchor. At the first closing frame we lock {card rect, list scroll}; every
     * later frame is anchor + (currentScroll - anchorScroll). We must NOT read [liveOrigin] per frame:
     * the source card's boundsInWindow is clamped to the viewport edge when LazyColumn recycles it,
     * and onGloballyPositioned fires repeatedly at the edge, so base.top jumps (0/12/47/...) while
     * scrollAtSourceMeasure is refreshed — double compensation -> jitter, and the plate sticks at
     * the top bar. ONextBox's atGridPosition uses exactly one anchor + scroll, never a live rect.
     */
    private var closeAnchor: LaunchOrigin? = null
    private var closeAnchorSession: LaunchSession? = null

    /**
     * SINGLE landing coordinate source — ONextBox `gridPosition` equivalent. The plate follows the
     * Home list's REAL continuous scroll position, captured once at close-lock and re-read every
     * frame: `closeDragOffset = -(now - anchor)`. One source, monotonic, item-recycle-proof, and
     * naturally includes fling; past an edge the list stops consuming so the plate stops with it
     * (exactly how ONextBox's `returnOrigin.atGridPosition(gridPosition)` behaves — it never reads
     * the overscroll layer translation, which is a `placeWithLayer` draw-only displacement).
     *
     * This REPLACED two fighting sources: (a) an unbounded raw-finger-dy accumulator and (b) an
     * independent COUI headless-overscroll offset. Their two gated hand-offs oscillated at the edge
     * (osPx -109 -> -27 -> -1 -> -20 -> -71) and accumulated across sessions (dragPx -225), which
     * was the "边缘偏移/错位/抽搐" bug.
     */
    private var closeScrollAnchorPx: Float? = null

    /** Drop the closing anchor so the next closing frame re-locks from the then-current state. */
    private fun invalidateCloseAnchor() {
        closeAnchor = null
        closeAnchorSession = null
        closeScrollAnchorPx = null
    }

    /**
     * The active Home list's continuous scroll position in layout px — ONextBox's `gridPosition`
     * equivalent. `ScrollIndicatorState.scrollOffset = avgItemSize * firstVisibleIndex +
     * firstVisibleScrollOffset` is globally continuous (index is averaged in), unlike the raw
     * `firstVisibleItemScrollOffset` (resets on recycle) or a single `itemInfo.offset` (jumps to a
     * different item's slot on recycle). For the Home card lists — uniform-height cards — this is
     * exact. COUI's overscroll is a `placeWithLayer` draw-only translation and does NOT move this
     * value, so — exactly as in ONextBox — the plate deliberately does NOT rubber-band with the
     * overscroll layer; that draw layer belongs to the background container only.
     */
    private fun homeScrollPositionPx(): Float? {
        val list = homeLazyLists[activeHomeTab] ?: return null
        return list.scrollIndicatorState?.scrollOffset?.toFloat()
    }

    /** Stable key of the source card feeding the current transition; drives pixel hiding. */
    var activeSourceKey by mutableStateOf<String?>(null)
        private set

    /**
     * Rectangle reported by the card that was just tapped. [open] consumes it on the next push.
     * A plain navigation (button / non-card) leaves this null and gets a normal push.
     */
    var pendingOrigin: LaunchOrigin? = null
    var pendingSourceKey: String? = null

    /**
     * Pixel snapshot of the tapped card, captured at click time. Consumed together with
     * [pendingOrigin] and painted by the leash's source plate so the card's real visuals fly out.
     */
    var pendingSnapshot: ImageBitmap? = null

    /**
     * The snapshot currently owned by the leash. Kept alive for the whole transition so the source
     * plate can paint the exact card pixels mixed out as the task surface fades in.
     *
     * The bitmap is captured at POINTER DOWN (before COUI's press-tint spring paints), so it is a
     * clean interaction-free frame — no press highlight baked in — while still being a plain bitmap
     * the leash paints without re-composing the card (no image reload / no jank).
     */
    var activeSnapshot by mutableStateOf<ImageBitmap?>(null)
        private set

    /**
     * Publish a pointer-down capture. The click path normally forwards [pendingSnapshot] into
     * [launch]; but capture runs in an external coroutine and can land just AFTER [launch] read a
     * null pendingSnapshot. Seeding the state-backed [activeSnapshot] here closes that race — the
     * leash plate subscribes to it and picks the bitmap up on the next recombination.
     */
    fun publishCapturedSnapshot(bitmap: ImageBitmap) {
        pendingSnapshot = bitmap
        activeSnapshot = bitmap
    }

    /**
     * Seed ONLY the state-backed plate snapshot, never [pendingSnapshot]. Used by the closing
     * hit-target capture path: the foreground leash plate reads activeSnapshot directly, while
     * pendingSnapshot is a one-shot consumed by open() on the NEXT tap. Writing pendingSnapshot
     * from an async capture lets a stale bitmap land right before the next open() and poison its
     * launch (wrong snapshot / rapid-switch drift). This split keeps each tap's snapshot isolated.
     */
    fun seedPlateSnapshot(bitmap: ImageBitmap) {
        activeSnapshot = bitmap
    }

    /** Whether the detail route has actually been pushed onto the nav back stack. */
    var detailPushed by mutableStateOf(false)
        private set

    // Parallel progress tracks. Kept on the controller (not per-animation) so an interrupted
    // animation can continue from the exact current frame and velocity.
    val geometry = Animatable(0f)
    val radius = Animatable(0f)
    val workspaceScale = Animatable(0f)
    val workspaceAlpha = Animatable(0f)
    val blur = Animatable(0f)

    /** Navigation hooks injected by the host so this class never touches the back stack directly. */
    var onPush: (Route) -> Unit = {}
    var onPop: () -> Unit = {}

    /** Handle of the currently scheduled (cancellable) animation coroutine. */
    private var animationJob: Job? = null

    val activeRoute: Route? get() = animation?.session?.route ?: session?.route
    val leashActive: Boolean get() = animation != null || session != null ||
        predictiveBackMotion != null || outgoingAnimations.isNotEmpty()

    /** True while the floating leash owns the real detail tree; the Nav entry must show a marker. */
    fun owns(route: Route): Boolean =
        session?.route == route || animation?.session?.route == route ||
            outgoingAnimations.any { it.session.route == route } ||
            (predictiveBackMotion != null && session?.route == route)

    /** An outgoing window still owns this route's source card (keep it hidden until it lands). */
    fun outgoingOwnsSource(key: String): Boolean =
        outgoingAnimations.any { it.sourceKey == key }

    /**
     * Origin a closing window should land on: the latest reported rect, never the stale one.
     *
     * 卡片随 Home 列表滚出视口被回收后 onGloballyPositioned 停止，[liveOrigin] 冻结在屏幕边缘。
     * 用「当前滚动 - 最后一次上报时的滚动」补偿冻结 rect 的 top，替身才能继续随列表移出屏幕，
     * 而不是卡在上下边缘 —— ONextBox `returnOrigin.atGridPosition(gridPosition)` 等价手段。
     */
    fun currentOrigin(s: LaunchSession): LaunchOrigin {
        // Lock the landing rect on the first closing frame of THIS session. Use the card's TRUE
        // resting geometry (not the press/visual rect that launchOriginFrom shrinks by pressScale)
        // so the window lands at the card's real size — this is the "落点缩放不对" fix. The anchor
        // is captured once and never re-read from liveOrigin, so a recycled/clamped card rect
        // cannot inject a jump.
        if (closeAnchorSession !== s || closeAnchor == null) {
            // CRITICAL — anchor from the CLEAN click-time origin, never from liveOrigin.
            // s.origin is captured at pointer-down while the Home scene is still unscaled, so its
            // resting geometry is the true full-size rect. liveOrigin / origins[route], by contrast,
            // are continuously overwritten by onSourceMeasured() with boundsInWindow() readings
            // taken WHILE the closing leash keeps Home sunk by SharedElementSourceTransform
            // (TransformOrigin.Center, scale lerp(1, SOURCE_SCALE=0.9)). Those readings are scaled:
            //   366 -> 329 (= x0.9), 262 -> 236, and a top card's top is pushed toward the center
            //   (=> "落点往下偏移"). Locking them produced exactly the 329/366 jitter and the
            //   top-edge droop seen in the logs. ONextBox's toReturnOrigin applies workspaceScale
            //   FORWARD from a clean resting rect; it never lets a scaled rect define the target.
            // Scroll-follow during closing is carried by the SINGLE gridPosition-equivalent source
            // ([closeScrollAnchorPx] + [homeScrollPositionPx]), so the clean static origin + scroll
            // delta is both correct and free of scale pollution.
            val clean = s.origin
            val base = if (clean.restingWidth > 0f && clean.restingHeight > 0f) {
                clean
            } else {
                origins[s.route] ?: liveOrigin ?: clean
            }
            closeAnchor = base.copy(
                left = base.restingLeft,
                top = base.restingTop,
                width = base.restingWidth,
                height = base.restingHeight,
                pressScale = 1f,
            )
            // ONextBox `onLaunchOriginChanged` captures gridPosition at press time; every later
            // frame is origin.atGridPosition(current). Expressed here as a scroll delta from this
            // locked anchor — re-locked on EVERY close so no displacement leaks across sessions.
            closeScrollAnchorPx = homeScrollPositionPx()
            closeAnchorSession = s
            com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                "SharedAnim",
                "anchor.lock route=${s.route::class.simpleName} top=${"%.0f".format(closeAnchor!!.top)} left=${"%.0f".format(closeAnchor!!.left)} w=${"%.0f".format(closeAnchor!!.width)} h=${"%.0f".format(closeAnchor!!.height)} gridAnchor=${"%.0f".format(closeScrollAnchorPx ?: Float.NaN)}",
                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
            )
        }
        val anchor = closeAnchor!!
        val drag = closeDragOffset
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastOriginLogMs >= 80L) {
            lastOriginLogMs = nowMs
            com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                "SharedAnim",
                "origin.drag dragPx=${"%.0f".format(drag)} gridNow=${"%.0f".format(homeScrollPositionPx() ?: Float.NaN)} anchorTop=${"%.0f".format(anchor.top)}",
                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
            )
        }
        // The drag is deliberately NOT folded into origin.top any more. Doing so let windowFrame's
        // `lerp(srcTop, 0, physical)` scale it by `physical`, so a fast close spring crushed the
        // displacement. The plate offset is now delivered through [closeDragOffset] and added by the
        // leash to the FINAL frame top, fully 1:1 and unbounded on all four edges. The anchor is a
        // pure, drag-free static rect — matching ONextBox's frozen return origin.
        return anchor
    }

    /**
     * The plate's post-lerp window offset — ONextBox `atGridPosition` expressed as a scroll delta.
     * `-(now - anchor)`: list content scrolls up (offset decreases) => source card rises => plate
     * rises. ONE monotonic, unbounded-on-normal-scroll, list-clamped-at-edge source. No raw finger
     * dy, no separate overscroll offset — those two gated sources were the oscillation/错位 bug.
     *
     * OVERSCROLL LINKAGE (opt-in): once past the list edge, `homeScrollPositionPx` freezes (COUI's
     * overscroll is a `placeWithLayer` draw-only translation, it does NOT move the layout scroll
     * offset), so we add [overscrollOffsetPx] — the REAL damped displacement from the hit layer's
     * headless COUI connection. The very same value drives the background scene's translationY, so
     * the container and the plate rubber-band and spring back as ONE body. No gating/hand-off: the
     * two terms are orthogonal (scroll is frozen while osPx is live), so there is no oscillation.
     */
    val closeDragOffset: Float
        get() {
            if (animation?.direction != LaunchDirection.Closing) return 0f
            val anchor = closeScrollAnchorPx ?: return 0f
            val now = homeScrollPositionPx() ?: return 0f
            return -(now - anchor) + overscrollOffsetPx
        }

    /**
     * REAL damped overscroll displacement from the closing hit layer's headless COUI connection
     * ([io.github.suqi8.coui.kmp.utils.CouiOverscrollConnection]). Positive when rubber-banding
     * DOWN past the TOP edge (content pulled down); matches the applied `placeWithLayer` translation
     * sign. Read by [closeDragOffset] (the plate) and SharedElementSourceTransform.translationY
     * (the background scene) so both move as one. 0 during normal scrolling.
     *
     * OWNER-ISOLATED (ONextBox per-window motion semantics): only the single CLOSING foreground
     * leash owns this global value. A parallel A->B handoff mounts a second (outgoing) leash whose
     * unmount must NOT clear a newer foreground's rubber-band — that race made the background
     * scene's sink ("下沉") and the plate's landing jump by a few px. Writes/clears are fenced by
     * [overscrollOwner]; a stale connection from a disposed window is ignored.
     */
    var overscrollOffsetPx by mutableFloatStateOf(0f)
        private set

    /** Token of the leash currently allowed to publish/clear [overscrollOffsetPx]. */
    private var overscrollOwner: Any? = null

    /** Claim ownership of the global overscroll offset (only the closing foreground leash calls). */
    fun claimOverscroll(owner: Any) {
        overscrollOwner = owner
    }

    /** Publish a damped offset only if [owner] still owns the global value. */
    fun publishOverscroll(owner: Any, offset: Float) {
        if (overscrollOwner === owner) overscrollOffsetPx = offset
    }

    /** Clear + release only if [owner] still owns; a stale window's cleanup is a no-op. */
    fun releaseOverscroll(owner: Any) {
        if (overscrollOwner === owner) {
            overscrollOffsetPx = 0f
            overscrollOwner = null
        }
    }

    /**
     * Fingerprint of the active Home list's REAL scroll geometry. Unlike raw finger dy — which
     * keeps accumulating while the list content is rubber-band clamped past its top/bottom edge
     * (overscroll) — this value only changes when the list actually scrolls. The closing hit layer
     * gates its raw-dy plate compensation on this: when the list is overscrolled and the source
     * card is stationary, the returning plate must NOT keep flying off screen with the finger.
     * Returns null when no list is registered, in which case callers keep the unbounded behaviour.
     */
    fun homeScrollGeometry(): Long? {
        val list = homeLazyLists[activeHomeTab] ?: return null
        return (list.firstVisibleItemIndex.toLong() shl 32) or
            (list.firstVisibleItemScrollOffset.toLong() and 0xffffffffL)
    }

    /** Continuous rect report from a card. Only the transition's own source is accepted. */
    fun onSourceMeasured(key: String, origin: LaunchOrigin) {
        if (!leashActive || activeSourceKey != key) return
        liveOrigin = origin
        // 记住这次上报对应的列表滚动位置，供卡片回收后推算其已移出视口的真实坐标。
        scrollAtSourceMeasure = currentHomeScrollState()?.scrollIndicatorState?.scrollOffset
        activeRoute?.let { origins[it] = origin }
    }

    /**
     * Three independent source-scene progress tracks, verbatim from ONextBox's
     * `launchWorkspaceScaleProgress` / `launchWorkspaceAlphaProgress` /
     * `launchWorkspaceBlurProgress`.
     */
    fun workspaceScaleProgress(): Float =
        (predictiveBackMotion?.c17WindowScale() ?: workspaceScale.value).coerceIn(0f, 1f)

    fun workspaceAlphaProgress(): Float =
        (predictiveBackMotion?.c17WindowScale() ?: workspaceAlpha.value).coerceIn(0f, 1f)

    fun workspaceBlurProgress(): Float =
        (predictiveBackMotion?.c17WindowScale() ?: blur.value).coerceIn(0f, 1f)

    /**
     * Begin a predictive back for the settled detail page. Pops the destination before the first
     * progress frame so home is prepared beneath the finger-following window.
     */
    fun startPredictiveBack(): PredictiveBackMotion? {
        val s = session ?: return null
        if (animation != null || predictiveBackMotion != null) return null
        predictiveBackMotion?.progressJob?.cancel()
        val motion = PredictiveBackMotion()
        suppressTransition = true
        predictiveBackMotion = motion
        detailPushed = false // route is popped below; a commit must not pop it again
        onPop()
        return motion
    }

    suspend fun updatePredictiveBack(motion: PredictiveBackMotion, event: BackEventCompat) {
        if (predictiveBackMotion !== motion) return
        motion.updatePointer(event)
        motion.progressJob?.cancel()
        motion.progress.snapTo(event.progress.coerceIn(0f, 1f))
        // Predictive gesture diagnostics (native semantics: raw field names, bare values).
        // The previous logs only covered the closing hit-layer drag (dragPx), which is why a
        // gesture-back with dragPx=0 looked like "nothing happened" — the transform lives here.
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastPredictiveLogMs >= 80L) {
            lastPredictiveLogMs = nowMs
            val td = if (motion.startTouchY.isNaN() || motion.touchY.isNaN()) 0f else motion.touchY - motion.startTouchY
            val t = motion.toC17Transform(viewport, 1f)
            com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                "SharedAnim",
                "predictive p=${"%.3f".format(motion.progress.value)} " +
                    "c17p=${"%.3f".format(motion.c17Progress())} " +
                    "touchDelta=${"%.0f".format(td)} " +
                    "edge=${motion.swipeEdge} " +
                    "scale=${"%.3f".format(t.scale)} " +
                    "tx=${"%.0f".format(t.translationX)} " +
                    "ty=${"%.0f".format(t.translationY)} " +
                    "viewport=${"%.0fx%.0f".format(viewport.width, viewport.height)}",
                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
            )
        }
    }

    /**
     * Commit: the hand-follow window revealed some amount. The inner close leash continues toward
     * the source card while the OUTER transform springs its own progress back to 0 in parallel.
     */
    suspend fun commitPredictiveBack(motion: PredictiveBackMotion) {
        if (predictiveBackMotion !== motion) return
        motion.progressJob?.cancel()
        val initialVelocity = motion.progress.velocity
        motion.progress.stop()
        val s = session ?: return
        val workspaceStart = motion.c17WindowScale()
        workspaceScale.snapTo(workspaceStart)
        workspaceAlpha.snapTo(workspaceStart)
        blur.snapTo(workspaceStart)
        predictiveBackMotion = null
        suppressTransition = true
        animation = LaunchAnimation(s, LaunchDirection.Closing, predictive = motion)
        motion.progressJob = predictiveScope?.launch {
            motion.progress.animateTo(
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = PREDICTIVE_RESET_DAMPING,
                    stiffness = PREDICTIVE_RESET_STIFFNESS,
                    visibilityThreshold = 0.0005f,
                ),
            )
        }
    }

    /** Cancel: spring the window back to full screen and restore the detail route. */
    fun cancelPredictiveBack(motion: PredictiveBackMotion) {
        if (predictiveBackMotion !== motion) return
        val s = session ?: return
        motion.progressJob?.cancel()
        motion.progressJob = predictiveScope?.launch {
            val initialVelocity = motion.progress.velocity
            motion.progress.stop()
            motion.progress.animateTo(
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = PREDICTIVE_RESET_DAMPING,
                    stiffness = PREDICTIVE_RESET_STIFFNESS,
                    visibilityThreshold = 0.0005f,
                ),
            )
            if (predictiveBackMotion === motion && animation == null) {
                onPush(s.route)
                detailPushed = true
                predictiveBackMotion = null
                suppressTransition = false
            }
        }
    }

    /**
     * Called when a card is tapped. Returns true when the transition took over navigation.
     */
    fun launch(
        route: Route,
        origin: LaunchOrigin,
        key: String?,
        snapshot: ImageBitmap?,
    ): Boolean {
        if (!enabled || viewport.width <= 0f || viewport.height <= 0f) return false
        // Anchor the closing-window x compensation to the pager position at launch time. Any
        // sideways pager travel while this leash runs is then subtracted from the landing left.
        homePagerPageAtLaunch = homePagerPage
        com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
            "SharedAnim",
            "launch.open route=${route::class.simpleName} originTop=${"%.0f".format(origin.top)} originLeft=${"%.0f".format(origin.left)} originH=${"%.0f".format(origin.height)} vpTop=${"%.0f".format(viewport.top)} vpLeft=${"%.0f".format(viewport.left)}",
            com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
        )
        // ONextBox's "exit then re-open the SAME feature" interrupt: a closing leash owns input,
        // but a tap on that same feature must reverse the running leash in place instead of being
        // swallowed. Reuse the shared Animatables (value + captured velocity) and flip direction,
        // exactly like `openFeatureSubPageFromMain`'s running-Closing branch (see Root.kt).
        val running = animation
        if (running != null && running.direction == LaunchDirection.Closing &&
            running.session.route == route
        ) {
            reopenRunning(snapshot, running)
            return true
        }
        // ONextBox's parallel windows: a tap on a DIFFERENT window while a leash owns the screen
        // does not get swallowed. Transfer the current foreground into `outgoingAnimations` as a
        // closing window (carrying its live frame + velocity) and open the new window on top. Both
        // then animate at once — "close A while opening B". A→B→A promotes an existing outgoing
        // window back to the foreground, reusing its motion (no duplicate/ghost trees).
        if (leashActive) {
            if (activeRoute == route) return true // same window: opening owns input, swallow
            handoffAndOpen(route, origin, key, snapshot)
            return true
        }
        origins[route] = origin
        liveOrigin = origin
        scrollAtSourceMeasure = currentHomeScrollState()?.scrollIndicatorState?.scrollOffset
        invalidateCloseAnchor()
        activeSourceKey = key
        activeSnapshot = snapshot
        // Reset every track to the opening start in the SAME call that publishes the
        // session/animation. UNDISPATCHED runs the snap synchronously on this (Main) caller
        // before it can suspend, so the leash's first composition reads 0f — not the previous
        // run's end value (1f) which would flash full-screen and make animateTo(1) a no-op.
        animationScope?.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            geometry.snapTo(0f)
            radius.snapTo(0f)
            workspaceScale.snapTo(0f)
            workspaceAlpha.snapTo(0f)
            blur.snapTo(0f)
        }
        val s = LaunchSession(route, origin)
        session = s
        animation = LaunchAnimation(s, LaunchDirection.Opening)
        return true
    }

    /**
     * "Close the current window while opening [route]" — ONextBox's `openFeatureSubPageFromMain`
     * different-mode branch. The old foreground becomes a self-driven outgoing closing window
     * (carrying its exact current frame + velocity via a fresh [LaunchMotion]); the new route
     * becomes the foreground opening. The global workspace tracks are preserved so the desktop
     * never pops back out between the two windows.
     */
    private fun handoffAndOpen(
        route: Route, origin: LaunchOrigin, key: String?, snapshot: ImageBitmap?,
    ) {
        // A→B→A: promote an outgoing window of this route back to the foreground instead of
        // creating a second owner (prevents duplicate/ghost movable trees).
        val resumed = outgoingAnimations.lastOrNull { it.session.route == route }
        if (resumed != null) {
            outgoingAnimations.remove(resumed)
            resumed.motion?.let {
                animationScope?.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    geometry.snapTo(it.geometry.value)
                    radius.snapTo(it.radius.value)
                }
            }
            if (snapshot != null) activeSnapshot = snapshot else resumed.snapshot?.let { activeSnapshot = it }
            activeSourceKey = key ?: resumed.sourceKey
            origins[route] = origin
            liveOrigin = origin
            scrollAtSourceMeasure = currentHomeScrollState()?.scrollIndicatorState?.scrollOffset
            invalidateCloseAnchor()
            // RAPID-SWITCH LANDING FIX: the tap that resumed this outgoing window may be at a DIFFERENT
            // card position than the first launch (the Home list scrolled while A→B→A). Reusing
            // resumed.session kept its STALE origin, so the next close anchored there -> landing drift.
            // Build a fresh session with the NEW tap origin; the movable tree is keyed by ROUTE
            // (detailTrees) and owns() checks session.route, so tree reuse is unaffected.
            val resumedSession = resumed.session.copy(origin = origin)
            session = resumedSession
            if (detailPushed) { onPop(); detailPushed = false }
            suppressTransition = true
            animation = LaunchAnimation(
                resumedSession, LaunchDirection.Opening,
                interrupted = true,
                initialVelocity = LaunchVelocity(
                    geometry = resumed.motion?.geometry?.velocity ?: 0f,
                    radius = resumed.motion?.radius?.velocity ?: 0f,
                    workspace = workspaceScale.velocity,
                    blur = blur.velocity,
                ),
                preserveWorkspace = true,
            )
            return
        }

        // 1. Freeze the current foreground into an outgoing closing window.
        // PREDICTIVE-CROSSOVER FIX — a window mid predictive-back keeps its C17 SHRINK in a
        // PredictiveBackMotion transform while its own `geometry` is still ~1f (full screen).
        // Transfer that motion to the outgoing window; otherwise it snaps back to a full-screen,
        // untransformed page and paints a second full-page OVERLAY on the newly opened window
        // (the "设置页和关于页叠在一起 / 全屏页+内容浮层 / 动画结束后才消失" bug). This mirrors
        // commitPredictiveBack, which hands the same motion to the closing leash via `predictive`.
        val handingPredictive = predictiveBackMotion ?: animation?.predictive
        com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
            "SharedAnim",
            "handoff crossover=${handingPredictive != null} out=${session?.route?.let { it::class.simpleName }} in=${route::class.simpleName} geo=${"%.3f".format(geometry.value)}",
            com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
        )
        session?.let { current ->
            val outMotion = LaunchMotion(geometry.value, radius.value)
            outgoingAnimations.add(
                LaunchAnimation(
                    session = current,
                    direction = LaunchDirection.Closing,
                    motion = outMotion,
                    sourceKey = activeSourceKey,
                    snapshot = activeSnapshot,
                    returnOrigin = currentOrigin(current),
                    interrupted = true,
                    initialVelocity = LaunchVelocity(
                        geometry = geometry.velocity,
                        radius = radius.velocity,
                        workspace = workspaceScale.velocity,
                        blur = blur.velocity,
                    ),
                    preserveWorkspace = true,
                    predictive = handingPredictive,
                )
            )
        }
        // 2. Cancel the foreground job and predictive reset; the outgoing leash owns its own now.
        animationJob?.cancel()
        animation?.predictive?.progressJob?.cancel()
        predictiveBackMotion?.progressJob?.cancel()
        predictiveBackMotion = null
        // The outgoing window's self-drive only springs geometry/radius, NOT the predictive
        // transform, so restart the handed motion's progress rebound here (same spec as a
        // normal commit close). Without this the transferred C17 transform would freeze at
        // its last hand frame instead of easing back to 0 as the window returns to its card.
        if (handingPredictive != null) {
            handingPredictive.progressJob = predictiveScope?.launch {
                // stop() is suspend; read velocity after stopping so the rebound starts clean.
                handingPredictive.progress.stop()
                val reboundVelocity = handingPredictive.progress.velocity
                handingPredictive.progress.animateTo(
                    targetValue = 0f,
                    initialVelocity = reboundVelocity,
                    animationSpec = spring(
                        dampingRatio = PREDICTIVE_RESET_DAMPING,
                        stiffness = PREDICTIVE_RESET_STIFFNESS,
                        visibilityThreshold = 0.0005f,
                    ),
                )
            }
        }
        if (detailPushed) { onPop(); detailPushed = false }

        // 3. Establish the new foreground opening. geometry/radius restart from the tapped card;
        //    the GLOBAL workspace tracks are NOT reset — they stay sunk while both windows run.
        origins[route] = origin
        liveOrigin = origin
        scrollAtSourceMeasure = currentHomeScrollState()?.scrollIndicatorState?.scrollOffset
        invalidateCloseAnchor()
        activeSourceKey = key
        activeSnapshot = snapshot
        animationScope?.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            geometry.snapTo(0f)
            radius.snapTo(0f)
        }
        val s = LaunchSession(route, origin)
        session = s
        suppressTransition = true
        animation = LaunchAnimation(s, LaunchDirection.Opening, preserveWorkspace = true)
    }

    /** An outgoing window finished closing on its own (called from its leash). */
    fun finishOutgoing(anim: LaunchAnimation) {
        outgoingAnimations.remove(anim)
    }

    /**
     * A tap delivered to a still-closing parallel window: promote it back to the foreground and
     * reverse its motion in place (A→B→A). The route currently on top is transferred to outgoing
     * first, so both windows keep animating — ONextBox's resume-existing-outgoing branch.
     */
    fun promoteOutgoing(anim: LaunchAnimation) {
        if (!outgoingAnimations.remove(anim)) return
        // Move whatever is currently foreground into outgoing as well (unless it is the same route).
        val top = session
        if (top != null && top.route != anim.session.route) {
            val topMotion = LaunchMotion(geometry.value, radius.value)
            outgoingAnimations.add(
                LaunchAnimation(
                    session = top, direction = LaunchDirection.Closing, motion = topMotion,
                    sourceKey = activeSourceKey, snapshot = activeSnapshot,
                    returnOrigin = currentOrigin(top), interrupted = true,
                    initialVelocity = LaunchVelocity(
                        geometry.velocity, radius.velocity, workspaceScale.velocity, blur.velocity),
                    preserveWorkspace = true,
                )
            )
        }
        animationJob?.cancel()
        animation?.predictive?.progressJob?.cancel()
        predictiveBackMotion?.progressJob?.cancel()
        predictiveBackMotion = null
        if (detailPushed) { onPop(); detailPushed = false }
        anim.motion?.let {
            animationScope?.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                geometry.snapTo(it.geometry.value)
                radius.snapTo(it.radius.value)
            }
        }
        anim.snapshot?.let { activeSnapshot = it }
        activeSourceKey = anim.sourceKey
        origins[anim.session.route] = anim.returnOrigin ?: anim.session.origin
        liveOrigin = anim.returnOrigin ?: anim.session.origin
        scrollAtSourceMeasure = currentHomeScrollState()?.scrollIndicatorState?.scrollOffset
        invalidateCloseAnchor()
        session = anim.session
        suppressTransition = true
        animation = LaunchAnimation(
            anim.session, LaunchDirection.Opening,
            interrupted = true,
            initialVelocity = LaunchVelocity(
                geometry = anim.motion?.geometry?.velocity ?: 0f,
                radius = anim.motion?.radius?.velocity ?: 0f,
                workspace = workspaceScale.velocity,
                blur = blur.velocity,
            ),
            preserveWorkspace = true,
        )
    }

    /**
     * Reverse a still-running Closing leash back into Opening in place — ONextBox's
     * `openFeatureSubPageFromMain` closing branch (`runningAnimation.copy(direction = Opening,
     * interrupted = true, preserveWorkspace = true, initialVelocity = velocitySnapshot())`).
     *
     * Key: NO track is snapped. The shared Animatables keep their exact current value AND velocity,
     * so the window turns around from the frame it is actually on (no restart from the card). The
     * session origin is kept too — retargeting geometry to the newly tapped card mid-flight would
     * make the single scalar jump. A predictive commit's reset motion is preserved so the outer
     * hand-follow transform keeps unwinding smoothly.
     */
    private fun reopenRunning(
        snapshot: ImageBitmap?,
        running: LaunchAnimation,
    ) {
        val v = velocitySnapshot()
        if (snapshot != null) activeSnapshot = snapshot
        invalidateCloseAnchor()
        suppressTransition = true
        animation = LaunchAnimation(
            running.session,
            LaunchDirection.Opening,
            predictive = running.predictive,
            interrupted = true,
            initialVelocity = v,
        )
    }

    /**
     * A tap delivered to the CARD-SIZED hit region of a closing foreground window (ONextBox's
     * FeatureLaunchQueueHitRegion → onOpen): interrupt the retreat and reverse it back open in
     * place. Taps elsewhere on the window content are NOT routed here — they fall through to the
     * Home cards beneath, exactly as ONextBox limits the hit region to the launcher card rect.
     */
    fun requestReopenFromCard(): Boolean {
        val running = animation
        if (running == null || running.direction != LaunchDirection.Closing) return false
        reopenRunning(null, running)
        return true
    }

    /**
     * Snapshot the live springs' velocity BEFORE a cancellation clears it. ONextBox's
     * `FeatureLaunchMotion.velocitySnapshot` — the interrupt reverse must start from the exact
     * velocity the opening had, or the direction change shows a stall.
     */
    private fun velocitySnapshot(): LaunchVelocity = LaunchVelocity(
        geometry = geometry.velocity,
        radius = radius.velocity,
        workspace = workspaceScale.velocity,
        blur = blur.velocity,
    )

    /**
     * Unified back handler. KEY FIX: an in-flight OPENING is reversed in place instead of parked —
     * the shared Animatables keep their velocity (captured pre-cancel), producing the
     * interrupt/reverse spring ONextBox has. A settled page plays a normal closing leash.
     */
    fun requestBack(): Boolean {
        val s = session ?: return false
        when {
            animation == null -> {
                invalidateCloseAnchor()
                suppressTransition = true
                animation = LaunchAnimation(s, LaunchDirection.Closing)
                return true
            }
            animation!!.direction == LaunchDirection.Opening -> {
                // Capture velocity while the opening springs are still live; the scheduled job
                // will cancel those springs before the reverse begins.
                suppressTransition = true
                animation = LaunchAnimation(
                    s, LaunchDirection.Closing, interrupted = true,
                    initialVelocity = velocitySnapshot(),
                )
                return true
            }
            else -> return false // already closing
        }
    }

    /** Park the leash when navigating to an unrelated page (no shared-element relationship). */
    fun park() {
        predictiveBackMotion?.progressJob?.cancel()
        animation?.predictive?.progressJob?.cancel()
        animationJob?.cancel()
        outgoingAnimations.forEach { it.predictive?.progressJob?.cancel() }
        outgoingAnimations.clear()
        predictiveBackMotion = null
        session = null
        animation = null
        readySession = null
        activeSourceKey = null
        activeSnapshot = null
        liveOrigin = null
        scrollAtSourceMeasure = null
        overscrollOwner = null
        overscrollOffsetPx = 0f
        invalidateCloseAnchor()
        detailPushed = false
        suppressTransition = false
    }

    fun markReady(s: LaunchSession) {
        if (session === s) readySession = s
    }

    // --- Home scroll target (ONextBox FeatureLaunchQueueHitLayer) ---
    // The closing leash's hit layer needs the REAL ScrollableState of the visible Home list so a
    // drag is consumed by Compose's native `scrollable` (touch-slop + fling + nestedScroll), not by
    // a hand-rolled per-move delta forwarder. Each Home tab registers its LazyListState here;
    // HomeHost marks which tab is active (pager current page).
    private val homeScrollStates = mutableMapOf<String, ScrollableState>()
    // Keep the ORIGINAL LazyListState (not the ScrollableState wrapper) so a tapped card's TRUE
    // window rect can be read from layoutInfo.visibleItemsInfo. boundsInWindow() reports a clamped
    // top (0) for an item scrolled out above the viewport; LazyListItemInfo.offset is the real,
    // un-clipped position (negative when partly above the top edge).
    private val homeLazyLists = mutableMapOf<String, LazyListState>()
    var activeHomeTab: String = "community"

    /**
     * Window-space Y where the active Home list's content area begins (top bar + status bar).
     * `LazyListItemInfo.offset` is relative to the LIST CONTENT origin, NOT the window, so a card's
     * true window top = [homeListWindowTop] + offset. Logs proved the old `viewport.top + offset`
     * was 187px short: a fully-visible card reported boundsInWindow.top=214 but offset=27, and a
     * partly-scrolled card offset=-216 while its real top was 187+(-216)=-29. Using the raw offset
     * pushed EVERY leash 187px too high ("向上偏移 / 被移到分界线上方").
     *
     * Calibrated from any fully-visible card: windowTop(=boundsInWindow.top, un-clipped while the
     * card is on screen) minus its list-content offset. Once learned it stays valid because the
     * list container does not move during the transition.
     */
    private var homeListWindowTop: Float? = null

    /** Raw LazyColumn content offset of a card (un-clipped, negative when scrolled above the top). */
    private fun cardContentOffset(cardKey: String): Float? {
        val list = homeLazyLists[activeHomeTab] ?: return null
        val suffix = cardKey.substringAfterLast(':', cardKey)
        val info = list.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            item.key.toString() == suffix
        } ?: return null
        return info.offset.toFloat()
    }

    /**
     * Learn the list container's window top from a card that is fully on screen. [windowTop] must
     * be an un-clipped boundsInWindow().top (>0). Called continuously from onGloballyPositioned for
     * every visible card, so the base is calibrated before any (possibly off-screen) card is tapped.
     */
    fun observeCardWindowTop(cardKey: String, windowTop: Float) {
        if (windowTop <= 0f) return
        val offset = cardContentOffset(cardKey) ?: return
        homeListWindowTop = windowTop - offset
    }

    /**
     * TRUE window-space top of a source card = list content offset + calibrated list window top.
     * Falls back to boundsInWindow-based [viewport] only before calibration (first frame).
     */
    fun cardTrueTop(cardKey: String): Float? {
        val offset = cardContentOffset(cardKey) ?: return null
        val base = homeListWindowTop
        return if (base != null) base + offset else viewport.top + offset
    }

    /**
     * Deterministic hit-target registry for Home cards. During the closing leash the foreground
     * detail content covers the screen and swallows taps (its input bounds are full-viewport before
     * the uniform scale), so relying on Compose event "fall-through" to reach the Home card's own
     * clickable is unreliable — logs showed `hit.result=tap inCard=false` with NO `card.tap` after.
     * Instead every live Home card registers its key + a callback that (a) reports its exact window
     * rect and (b) fires its real click (seed + open). The closing hit layer, on a tap OUTSIDE the
     * source card, asks us to hit-test that window point; the matching card's real click runs, which
     * sets pendingOrigin -> open() -> handoffAndOpen() (parallel A->B animation), deterministic.
     */
    data class CardHitTarget(
        val key: String,
        val windowRect: () -> Rect?,
        /** Fire the card's real click SYNCHRONOUSLY (origin -> open, no defer: rapid taps must not
         * reorder origin setup). See [captureSnapshot] for the separate bitmap fill. */
        val onClick: () -> Unit,
        /**
         * Capture this card's real pixels into the state-backed activeSnapshot which the leash plate
         * subscribes to. Deferred (async) is fine and race-safe: the plate picks the bitmap up on the
         * next recombination. The card's own pointerInput never sees the down (detail content + hit
         * layer eat it), so its normal async capture never runs — this is the only way the plate gets
         * content on the hit-target path. MUST be separate from [onClick]: deferring the click itself
         * delays/reorders origin on rapid taps -> landing drift.
         */
        val captureSnapshot: () -> Unit,
    )
    private val cardHitTargets = mutableMapOf<String, CardHitTarget>()

    fun registerCardHitTarget(target: CardHitTarget): () -> Unit {
        cardHitTargets[target.key] = target
        return { cardHitTargets.remove(target.key) }
    }

    /**
     * Hit-test a window-space point against all registered Home cards (topmost/last first). Returns
     * the matched card key after firing its click, or null if the point is on no card. "Window-space"
     * means the same coords as boundsInWindow() — the hit layer must add viewport.left/top to its
     * node-local down position before calling.
     */
    fun hitTestAndOpenCard(windowX: Float, windowY: Float): String? {
        // Snap the target rect for the tap: cards higher in the z-order (registered later) win.
        for (target in cardHitTargets.values.reversed()) {
            val r = try { target.windowRect() } catch (t: Throwable) { null } ?: continue
            if (windowX >= r.left && windowX <= r.right && windowY >= r.top && windowY <= r.bottom) {
                com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.d(
                    "SharedAnim",
                    "hit.result=open-other key=${target.key} at=(${windowX.toInt()},${windowY.toInt()})",
                    com.Nevkythera.OnyxUIEnhance.Nevis.data.AppLogger.Category.INTERACTION,
                )
                target.onClick()
                target.captureSnapshot()
                return target.key
            }
        }
        return null
    }

    fun registerHomeScroll(key: String, state: ScrollableState): () -> Unit {
        if (state is LazyListState) homeLazyLists[key] = state
        // ONextBox model: the hit layer drives the SAME ScrollState the Home list uses. No
        // delegating wrapper with a fling accumulator — that wrapper's `scroll()` ran inside the
        // hit layer's coroutine, so disposing the hit layer (animation end) cancelled the list's
        // in-flight fling and left a stale gate => "动画销毁重置滚动容器滑动状态/触摸消费".
        // The plate now reads the list's real position directly (homeScrollPositionPx), so there is
        // nothing to accumulate and nothing to double-count. Register the real state verbatim.
        homeScrollStates[key] = state
        return {
            homeScrollStates.remove(key, state)
            homeLazyLists.remove(key)
        }
    }

    /** The visible Home list's scroll state, consumed directly by the closing hit layer. */
    fun currentHomeScrollState(): ScrollableState? = homeScrollStates[activeHomeTab]

    /**
     * Lock the Home horizontal pager ONLY during a system predictive-back gesture (the finger is
     * driving a vertical dismiss; horizontal paging there is meaningless and would fight the
     * back transform). A normal closing leash no longer locks it: the user asked to keep swiping
     * tabs during the exit animation. The resulting activeHomeTab switch and land-x drift are
     * handled by [homePagerXOffset] compensation on the returning window, so the pager lock is
     * deliberately NOT applied to [LaunchDirection.Closing] any more.
     */
    val homePagerScrollLocked: Boolean
        get() = predictiveBackMotion != null

    /**
     * Cancel the previous animation coroutine and start a fresh one. This is what makes a new
     * direction interrupt an in-flight spring: the old job is cancelled while the shared
     * Animatable retains its current value + velocity, and the new job retargets from there.
     */
    fun scheduleAnimation(anim: LaunchAnimation) {
        animationJob?.cancel()
        animationJob = animationScope?.launch { animate(anim) }
    }

    /** Driven by the scheduled animation coroutine. */
    suspend fun animate(anim: LaunchAnimation) {
        val opening = anim.direction == LaunchDirection.Opening
        val target = if (opening) 1f else 0f
        val specs = specsFor(anim.direction)

        // ROOT CAUSE FIX — mirror ONextBox's per-animation FeatureLaunchMotion(initialGeometry).
        // The geometry/radius/workspace tracks live on this controller and are REUSED across
        // launches. ONextBox constructs a fresh motion with initialGeometry 0f (opening) / 1f
        // (closing), so its spring always travels a real distance. Without snapping here, a
        // leftover value equal to `target` (e.g. geometry still 1f after park() on a
        // detail->detail jump, or workspace tracks left at 1f from the previous opening) makes
        // animateTo(target) a no-op: the spring is skipped and the window hard-cuts. An
        // interrupted reverse must KEEP its live value + velocity, so we never snap in that case.
        // A predictive commit already placed the workspace tracks at the finger-follow scale
        // (commitPredictiveBack), so leave those alone too.
        if (!anim.interrupted) {
            val initial = if (opening) 0f else 1f
            geometry.snapTo(initial)
            radius.snapTo(initial)
            // preserveWorkspace (a new window opened during handoff): the GLOBAL workspace tracks
            // are shared with the still-closing outgoing window — never snap them, just keep
            // driving them toward this window's target so the desktop stays continuously sunk.
            if (anim.predictive == null && !anim.preserveWorkspace) {
                workspaceScale.snapTo(initial)
                workspaceAlpha.snapTo(initial)
                blur.snapTo(initial)
            }
        }

        // COLD-OPEN GATE — a first card tap composes the detail movable tree for the very first
        // time (network-backed screen, images, hundreds of nodes). If the spring starts now, it
        // advances the geometry while the window has drawn nothing yet — the "动画在计算但前面
        // 一小段时间不渲染" stall the user sees. A repeat/interrupted open reuses the already-
        // composed tree, which is why it never stutters. Wait for the window's first real content
        // frame before starting the spring; bounded by a timeout so a never-laid-out tree cannot
        // hang the transition. Only a plain first launch is gated — interrupt/parallel/predictive
        // paths must react instantly and already have their content cached.
        if (opening && !anim.interrupted && !anim.preserveWorkspace && anim.predictive == null) {
            withTimeoutOrNull(600L) {
                snapshotFlow { contentReadySession }.first { it === anim.session }
            }
            if (animation !== anim) return // superseded while waiting; let the newer animation own it
        }

        // Closing pops first so home is prepared beneath the still-opaque leash. A predictive
        // commit already popped in startPredictiveBack; an interrupted opening never pushed.
        if (!opening && anim.predictive == null && detailPushed) {
            onPop()
            detailPushed = false
        }

        // ONextBox builds a FRESH motion each non-interrupted launch, so its velocity is 0.
        // We reuse Animatables and snap them above, but snapTo can leave a large synthetic
        // velocity (1->0). Only an interrupted reverse should inherit live velocity; every
        // ordinary open/close starts from rest, exactly like a new FeatureLaunchMotion.
        val v = anim.initialVelocity
        val vel = if (v != null) v else LaunchVelocity(0f, 0f, 0f, 0f)
        coroutineScope {
            val scaleJob = launch {
                workspaceScale.animateTo(target, specs.workspace, initialVelocity = vel.workspace)
            }
            val alphaJob = launch {
                workspaceAlpha.animateTo(target, specs.workspace, initialVelocity = vel.workspace)
            }
            val blurJob = launch {
                blur.animateTo(target, specs.blur, initialVelocity = vel.blur)
            }
            val radiusJob = launch {
                radius.animateTo(target, specs.radius, initialVelocity = vel.radius)
            }
            try {
                geometry.animateTo(target, specs.geometry, initialVelocity = vel.geometry)
            } finally {
                scaleJob.cancel()
                alphaJob.cancel()
                blurJob.cancel()
                radiusJob.cancel()
            }
        }

        // A newer animation replaced this one while we were springing; let it own the cleanup.
        if (animation !== anim) return

        if (opening) {
            suppressTransition = true
            readySession = null
            onPush(anim.session.route)
            detailPushed = true
            // Wait until NavDisplay has placed the destination marker, then move the same tree in.
            withTimeoutOrNull(750L) {
                snapshotFlow { readySession }.first { it === anim.session }
            }
            if (animation !== anim) return
            animation = null
        } else {
            // 回落动画播完后，hit layer 的 scrollable 可能仍在进行触摸消费（drag / fling 惯性）。
            // 若在 spring 结束的这一帧立刻 session=null 卸载 leash，hit layer 会被移出组合树，
            // 正在进行的 fling 协程被掐断 —— 用户反馈的"动画播完后中断触摸消费"。
            // 对齐 ONextBox：hit layer 是常驻在 launcher 上的，不随窗口动画卸载。这里在清理前
            // 等列表滚动真正停息（isScrollInProgress 回落），有界超时防止永不停止的 fling 卡死；
            // 期间可能有新动画接管（重新打开 / 并行窗口），若被接管则让新动画负责收尾。
            val homeScroll = currentHomeScrollState()
            if (homeScroll != null) {
                withTimeoutOrNull(1200L) {
                    snapshotFlow { homeScroll.isScrollInProgress }.first { !it }
                }
            }
            if (animation !== anim) return

            // The foreground (last-clicked) window finished its full close and Main is handed back.
            // No older parallel leash may remain above the now-visible launcher — retire all of them
            // at once (ONextBox Root.kt 2037-2041).
            outgoingAnimations.toList().forEach { it.predictive?.progressJob?.cancel() }
            outgoingAnimations.clear()
            session = null
            animation = null
            readySession = null
            activeSourceKey = null
            activeSnapshot = null
            liveOrigin = null
            scrollAtSourceMeasure = null
            overscrollOwner = null
            overscrollOffsetPx = 0f
            invalidateCloseAnchor()
            suppressTransition = false
        }
    }
}

data class LaunchSession(val route: Route, val origin: LaunchOrigin)

data class LaunchVelocity(
    val geometry: Float,
    val radius: Float,
    val workspace: Float,
    val blur: Float,
)

data class LaunchAnimation(
    val session: LaunchSession,
    val direction: LaunchDirection,
    val predictive: PredictiveBackMotion? = null,
    val interrupted: Boolean = false,
    val initialVelocity: LaunchVelocity? = null,
    // --- Parallel-window fields (ONextBox outgoingFeatureAnimations) ---
    /** Per-window geometry/radius. Non-null ONLY for outgoing windows; foreground uses the tracks
     * on the controller so all its existing interrupt logic stays untouched. */
    val motion: LaunchMotion? = null,
    /** The source card key this window flies from/to; keeps its pixels hidden until landing. */
    val sourceKey: String? = null,
    /** Card pixel snapshot painted on this window's source plate. */
    val snapshot: ImageBitmap? = null,
    /** Explicit landing origin for a closing outgoing window (captured at handoff time). */
    val returnOrigin: LaunchOrigin? = null,
    /** True when the workspace (global) must NOT be snapped/reset by this animation. */
    val preserveWorkspace: Boolean = false,
)

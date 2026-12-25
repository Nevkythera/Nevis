package com.Nevkythera.OnyxUIEnhance.Nevis.ui.transition

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** ONextBox BottomChromeRouteMotion parity: the same 360ms easing the page slide uses. */
private val ChromeRouteCurve = CubicBezierEasing(.4f, 0f, .6f, 1f)

/**
 * How far the stable chrome slides below the screen edge when the current root route is no longer
 * Home. Mirrors ONextBox's `BottomBarRouteHiddenOffset` — enough to fully clear the floating bar.
 */
private val ChromeRouteHideDistance = 120.dp

/**
 * Route visibility of the permanent root chrome. [visible] is true when Home is the current root
 * (including while a shared-element leash owns the screen). The 360ms tween runs IN PARALLEL with
 * the ordinary page slide, so the nav bar glides out on push and back in on pop instead of
 * freezing or popping — ONextBox's `rememberBottomChromeRouteVisibility`.
 */
@Composable
internal fun rememberChromeRouteVisibility(visible: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(360, easing = ChromeRouteCurve),
        label = "Chrome route visibility",
    )

/**
 * Deferred content opacity of the stable chrome. Mirrors ONextBox's `LocalBottomBarContentOpacity`:
 * the scene layer owns the transform (scale) while each chrome piece applies
 * `1 - workspaceAlpha` to its own content, so a material backdrop is not flattened by a
 * layer-wide alpha.
 */
internal val LocalChromeContentOpacity = staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * Port of ONextBox's `C17StableChromeSceneLayer` (FeatureChromeLayer.kt).
 *
 * The chrome is a normal, ORDERED child of the activity root — drawn AFTER the base scene but
 * BEFORE the feature window — so a window flying back to its card passes OVER the chrome and, on
 * landing, reveals chrome already restored to its resting place. No detached overlay above the
 * leash, no last-frame pop.
 *
 * The transform mirrors `SharedElementSourceTransform` (the base scene): scale 1 -> [SOURCE_SCALE]
 * about the centre, so the chrome sinks together with the workspace geometry.
 *
 * CRITICAL — CHROME IS NEVER BLURRED. ONextBox's C17StableChromeSceneLayer applies only scale +
 * alpha + `CompositingStrategy.ModulateAlpha`, never a pixel blur. Any `renderEffect`/`Modifier.blur`
 * on this layer rasterises its whole subtree into a flat bitmap and destroys COUI's runtime-shader
 * material sampling, turning the top bar / nav bar (buttons, search capsule, chips) into flat grey
 * blocks — the exact "控件变灰" regression. `ModulateAlpha` keeps the deferred content-opacity fade
 * from flattening the translucent materials. The depth blur itself lives at the WINDOW layer in
 * [WindowDepthBlur] (CSE's `setBackgroundBlurRadius` recipe): it blurs the desktop revealed around
 * the shrunken workspace — a true full-screen blur that never touches the Compose control tree.
 */
@Composable
internal fun C17StableChromeSceneLayer(
    transformActive: Boolean,
    workspaceScaleProgress: () -> Float,
    workspaceAlphaProgress: () -> Float,
    // 1 = Home is the current root and the chrome rests in place; 0 = a non-Home route is now
    // frontmost and the chrome has slid below the screen edge. Driven by a 360ms tween that runs
    // in parallel with the ordinary page slide (see rememberChromeRouteVisibility).
    routeVisibility: Float = 1f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val visibility = routeVisibility.coerceIn(0f, 1f)
    val hideDistancePx = with(LocalDensity.current) { ChromeRouteHideDistance.toPx() }
    val latestContentOpacity by rememberUpdatedState<() -> Float> {
        (if (transformActive) 1f - workspaceAlphaProgress().coerceIn(0f, 1f) else 1f) * visibility
    }
    val contentOpacity = remember { { latestContentOpacity() } }
    CompositionLocalProvider(LocalChromeContentOpacity provides contentOpacity) {
        Box(
            modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = if (transformActive) {
                        lerp(1f, SOURCE_SCALE, workspaceScaleProgress().coerceIn(0f, 1f))
                    } else 1f
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin.Center
                    // ONextBox parity: the whole chrome glides down as a non-Home route takes over,
                    // on the SAME 360ms clock as the page slide, so it reads as one cross-page
                    // animation rather than a bar that freezes / vanishes. At rest (visibility 1)
                    // this is 0 and the leash keeps a crisp, stationary bar.
                    translationY = (1f - visibility) * hideDistancePx
                    // ONextBox parity: ModulateAlpha fades the layer's content (deferred opacity)
                    // WITHOUT flattening COUI's translucent materials into an offscreen grey bitmap.
                    // No renderEffect here — the depth blur is a window-layer effect (WindowDepthBlur).
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
        ) {
            content()
        }
    }
}

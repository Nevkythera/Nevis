package com.Nevkythera.OnyxUIEnhance.Nevis.ui.transition

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Max window-background blur radius in px (CSE ThemeSwitchDepthHost uses 24px). */
private const val WINDOW_BLUR_MAX_PX = 24f

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * CSE-style window-level depth blur.
 *
 * The C17 workspace sink shrinks this Activity's content; the area revealed around it is the
 * window's own background — i.e. the desktop / wallpaper / whatever is composited *behind* this
 * window. A Compose `Modifier.blur` only blurs this Activity's own draw tree and can never touch a
 * layer behind the window. [android.view.Window.setBackgroundBlurRadius] (API 31+, used by CSE's
 * ThemeSwitchDepthHost) asks the system compositor to blur everything behind the window, which is
 * the only way to blur "Activity 以外的层".
 *
 * At rest the window background is restored to [pageBackground] so the app never shows raw desktop
 * through any gap and keeps tracking system dark / Monet. During a transition (>0) the background
 * is made transparent and the compositor blur is driven from [progress], so the shrinking workspace
 * reveals a blurred desktop exactly like CSE. On API < 31 blur is unavailable; the background is
 * kept opaque so nothing leaks.
 */
@Composable
fun WindowDepthBlur(progress: Float, pageBackground: Color) {
    val context = LocalContext.current
    val p = rememberUpdatedState(progress.coerceIn(0f, 1f))
    val bg = rememberUpdatedState(pageBackground)

    DisposableEffect(context) {
        val window = context.findActivity()?.window
        // Initialise the window drawable to the app's own page background (C17 "follow the page").
        window?.setBackgroundDrawable(ColorDrawable(bg.value.toArgb()))
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { window?.setBackgroundBlurRadius(0) }
            }
        }
    }

    LaunchedEffect(context) {
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        snapshotFlow { p.value to bg.value }
            .map { (progressValue, color) ->
                val radius = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (progressValue * WINDOW_BLUR_MAX_PX).toInt()
                } else 0
                radius to color
            }
            .distinctUntilChanged()
            .collect { (radius, color) ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0) {
                    // Transparent background lets the blurred desktop show through the margins the
                    // shrinking workspace uncovers (CSE's windowBackground=transparent recipe).
                    window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                    runCatching { window.setBackgroundBlurRadius(radius) }
                } else {
                    runCatching { window.setBackgroundBlurRadius(0) }
                    window.setBackgroundDrawable(ColorDrawable(color.toArgb()))
                }
            }
    }
}

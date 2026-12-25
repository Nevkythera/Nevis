package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import android.app.Activity
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.Nevkythera.OnyxUIEnhance.Nevis.util.ThemeDepthTransition
import kotlinx.coroutines.launch

/**
 * 主题切换景深控制器（CSE 同款）。
 *
 * [switch] 先播放退出景深（内容缩小 + 背景模糊渐增 + 压暗遮罩），动画结束后调用
 * [apply]；根据 [recreateAfter] 决定入场衔接方式：
 *  - **true（切换语言 / 应用UI）**：apply 内部会 recreate 全 App，新 Activity 首帧由
 *    [ThemeSwitchDepthHost] 读取 [ThemeDepthTransition] 标记，反向播放入场动画；
 *  - **false（切换主题色）**：apply 只写共享状态触发重组、不 recreate，故在当前协程
 *    内直接反向播放入场，避免依赖跨 Activity 标记（否则会卡在景深态）。
 */
interface ThemeDepthSwitcher {
    fun switch(apply: () -> Unit, recreateAfter: Boolean = true)
}

/** 由 [ThemeSwitchDepthHost] 下发；无宿主时为 null，调用方退化为直接执行切换。 */
val LocalThemeDepthSwitcher = compositionLocalOf<ThemeDepthSwitcher?> { null }

/** 景深最小缩放（ONextBox / CSE activity 切换口径：缩到 90%）。 */
private const val DEPTH_SCALE_MIN = 0.90f

/** 景深最大模糊半径（px）。 */
private const val DEPTH_BLUR_MAX_PX = 24f

/** scrim 压暗遮罩的最大不透明度：景深最深时压到全黑（100%），recreate 后再从全黑淡入。 */
private const val DEPTH_SCRIM_MAX_ALPHA = 1.0f

/**
 * 主题切换景深宿主 —— 只在 MainActivity 包住主内容。
 *
 * - 退出：整个内容层 scale 1.0 → 0.90，RenderEffect 模糊 0 → 24px，黑色 scrim alpha 0 → 1；
 * - 入场：recreate 后新 Activity 从 0.90 + 24px + 全黑反向恢复；
 * - 两者用进程级 [ThemeDepthTransition] 衔接，spring 参数与 AOSP / 共享转场一致。
 *
 * 缩放 / 模糊作用在 graphicsLayer 绘制层，不改变布局测量，因此不影响卡片分割线、
 * Pager 位置或任何点击命中区域。模糊为 Android S+ API，A11 下安全降级：仍保留
 * 缩放与 scrim 过场，只是不模糊。
 */
@Composable
fun ThemeSwitchDepthHost(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 必须在创建 Animatable 前消费：recreate 后的首帧就要处于景深状态，避免闪一下正常画面。
    val consumeEnter = remember { ThemeDepthTransition.consumeEnter() }
    // progress: 1f = 正常；0f = 景深（缩小 + 模糊 + 全黑）。
    val progress = remember { Animatable(if (consumeEnter) 0f else 1f) }
    val enterSpring = spring<Float>(dampingRatio = 1f, stiffness = 100f)

    LaunchedEffect(consumeEnter) {
        if (consumeEnter) {
            progress.animateTo(1f, enterSpring)
        }
    }

    val p = progress.value.coerceIn(0f, 1f)
    val scale = DEPTH_SCALE_MIN + (1f - DEPTH_SCALE_MIN) * p
    val blurPx = (1f - p) * DEPTH_BLUR_MAX_PX
    // scrim 不透明度随进度连贯插值：正常态 0，景深最深 DEPTH_SCRIM_MAX_ALPHA。
    val scrimAlpha = (1f - p) * DEPTH_SCRIM_MAX_ALPHA
    // 缩小后四周露出的底色 —— 取进程级镜像里的 Activity 背景色（跟随主题色预设 / 深浅 /
    // COUI↔M3E）。本宿主在 NevisTheme 之外，不能读 MaterialTheme/COUITheme 的 Local
    // （恒为默认值、不跟随主题色），必须由 NevisTheme 注入真实主题后写入的镜像取得。
    val baseColor = ThemeBackgroundRuntime.background.value

    // 窗口背景模糊：与内容层模糊叠加，强化景深感（Android S+ 有效）。
    LaunchedEffect(p) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val window = (context as? Activity)?.window
            runCatching { window?.setBackgroundBlurRadius(blurPx.toInt()) }
        }
    }
    DisposableEffect(context) {
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { (context as? Activity)?.window?.setBackgroundBlurRadius(0) }
            }
        }
    }

    val switcher = remember(scope, progress, enterSpring) {
        object : ThemeDepthSwitcher {
            override fun switch(apply: () -> Unit, recreateAfter: Boolean) {
                scope.launch {
                    // 退出景深：播到最深（缩放 + 模糊 + 全黑）。
                    progress.animateTo(0f, enterSpring)
                    if (recreateAfter) {
                        // 先标记再 recreate：recreate 会销毁当前 scope，标记必须在此之前落地。
                        ThemeDepthTransition.markEnter()
                        apply()
                    } else {
                        // 无 recreate（主题色共享状态即时生效）：apply 后清残留标记，
                        // 在当前协程内反向播入场，避免依赖跨 Activity 的 enter 标记。
                        apply()
                        ThemeDepthTransition.consumeEnter()
                        progress.animateTo(1f, enterSpring)
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalThemeDepthSwitcher provides switcher) {
        // 最底层：主题背景色垫底。内容缩到 0.90 后左右两侧露出的就是它，
        // 而不是窗口透明区（系统桌面 / 黑边）—— 这就是「背景留白」根因。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(baseColor)
        ) {
            // 中间层：内容缩放 + 模糊。绘制层变换，不改测量与命中区域。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = if (blurPx >= 0.5f) {
                                android.graphics.RenderEffect
                                    .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                                    .asComposeRenderEffect()
                            } else {
                                null
                            }
                        }
                    }
            ) {
                content()
            }

            // 最上层：scrim 压暗遮罩，覆盖全屏（含两侧露出的底色）。
            // alpha 随进度连贯插值，与缩放/模糊完全同步；正常态 alpha=0 不拦截点击。
            if (scrimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha))
                )
            }
        }
    }
}

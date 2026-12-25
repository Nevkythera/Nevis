package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Home
import kotlin.math.cos
import kotlin.math.sin

/**
 * COUI 17 原生悬浮胶囊底栏（对齐 CSE 同名组件）。
 *
 * 用 COUI 原生 [FloatingNavigationBar] / [FloatingNavigationBarItem]，拿齐 ColorOS 17 的
 * melt-ball 滑动、reorder 拖拽、材质模糊（provider 缺失时原生自动回退实色，不崩）。
 * 原生控件自带贴底与 navigationBar inset（defaultWindowInsetsPadding=true）。
 *
 * 图标：主页用 COUI 官方 [COUIIcons.Home]，设置/关于用 C17 还原矢量 [C17NavIcons]，
 * 选中态由原生 colors.contentColor 自动 tint。
 */
@Composable
fun CouiFloatingNavBar(
    tabs: List<CouiNavTab>,
    selectedPage: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    FloatingNavigationBar(modifier = modifier, visible = visible) {
        tabs.forEachIndexed { index, tab ->
            FloatingNavigationBarItem(
                selected = selectedPage == index,
                onClick = { onSelect(index) },
                icon = couiNavIcon(index),
                label = stringResource(tab.labelRes),
            )
        }
    }
}

/** 页签索引 → ColorOS 17 系统底栏图标。 */
private fun couiNavIcon(index: Int) = when (index) {
    0 -> COUIIcons.Home
    1 -> C17NavIcons.SettingsOutline
    else -> C17NavIcons.InfoOutline
}

/** 悬浮底栏页签数据（labelRes 对应 string 资源，icon/focusIcon 保留以兼容调用点）。 */
data class CouiNavTab(
    val labelRes: Int,
    val icon: Int,
    val focusIcon: Int,
)

/** ColorOS 17 系统底栏官方矢量图标（从 CSE / ONextBox 搬来）。 */
object C17NavIcons {
    val SettingsOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "C17SettingsOutline",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                val deg = Math.PI.toFloat() / 180f
                for (i in 0 until 6) {
                    val a = (i * 60f - 90f) * deg
                    val x = 12f + 8.6f * cos(a)
                    val y = 12f + 8.6f * sin(a)
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                val deg = Math.PI.toFloat() / 180f
                for (s in 0..16) {
                    val a = (s * 360f / 16f) * deg
                    val x = 12f + 2.65f * cos(a)
                    val y = 12f + 2.65f * sin(a)
                    if (s == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        }.build()
    }

    val InfoOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "C17InfoOutline",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(12f, 3.15f)
                arcToRelative(8.85f, 8.85f, 0f, true, true, 0f, 17.7f)
                arcToRelative(8.85f, 8.85f, 0f, true, true, 0f, -17.7f)
                close()
            }
            path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2.05f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 10.1f)
                verticalLineTo(16.25f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 6.15f)
                arcToRelative(1.15f, 1.15f, 0f, true, true, 0f, 2.3f)
                arcToRelative(1.15f, 1.15f, 0f, true, true, 0f, -2.3f)
                close()
            }
        }.build()
    }
}

/** 悬浮底栏「随容器滚动显隐」状态（对齐 CSE）。 */
class NavBarAutoHideState {
    var visible by mutableStateOf(true)
        private set
    private var accumulated = 0f

    fun onScroll(dy: Float) {
        accumulated += dy
        if (accumulated <= -20f) { visible = false; accumulated = 0f }
        else if (accumulated >= 10f) { visible = true; accumulated = 0f }
    }

    fun show() { visible = true; accumulated = 0f }
}

@Composable
fun rememberNavBarAutoHideState(): NavBarAutoHideState = remember { NavBarAutoHideState() }

val LocalNavBarScrollReporter = compositionLocalOf<(dy: Float) -> Unit> { {} }

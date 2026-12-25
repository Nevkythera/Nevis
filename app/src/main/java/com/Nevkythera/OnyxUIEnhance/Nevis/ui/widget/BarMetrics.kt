package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.BarLayoutRuntime
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle

/**
 * 顶栏 / 底栏尺寸 —— **仅 M3E** 由 [BarLayoutRuntime] 的「紧凑布局」开关切换，
 * COUI 主题恒取标准档（对齐 CSE 官方几何），不受该开关影响：
 *
 * - **紧凑小屏（默认，开关开）**：Nevis 原有 BarMetrics 值（折叠 52dp / 展开 96dp /
 *   底距 12dp / 动作按钮 40dp / 底栏 64dp），面向 410×502 这类手表屏省空间。
 * - **标准 Material3（CSE 对齐，开关关）**：框架下发常量（LargeTopAppBar 折叠 64dp /
 *   展开 152dp、大标题底距 28dp、IconButton 48dp、NavigationBar 80dp），即 CSE v443
 *   AppTopBar / LargeTitlePage / MainScreen 的口径。
 *
 * 取值函数（[collapsed] 等）是**纯函数**，可在 LaunchedEffect 等非组合上下文调用；
 * `@Composable` 属性是它们在组合内的便捷包装，读取即订阅开关状态、拨动后自动重组。
 * 两个 Activity 共用同一份进程级状态，不需要向 widget 逐层传参。
 */
object BarMetrics {
    /**
     * 当前是否为标准 Material3（CSE 对齐）布局。
     * 布局开关语义已反转为「紧凑布局」（[BarLayoutRuntime.useCompact]，默认开），
     * 故标准档 = 紧凑档关闭，取反读取，避免两处状态各写一份。
     *
     * ★ 「紧凑布局」开关仅负责 M3E：COUI 主题恒为标准档（对齐 CSE 官方几何），
     *   设置页与搜索中均隐藏该开关，彻底隔绝对 COUI 的影响。
     */
    @Composable
    fun standard(): Boolean =
        LocalAppUiStyle.current == AppUiStyle.COUI || !BarLayoutRuntime.useCompact.value

    /** 折叠态栏高（不含状态栏）。标准 64dp / 紧凑 52dp。 */
    fun collapsed(standard: Boolean): Dp = if (standard) 64.dp else 52.dp

    /** 展开态栏高（不含状态栏）。标准 152dp / 紧凑 96dp。 */
    fun expanded(standard: Boolean): Dp = if (standard) 152.dp else 96.dp

    /** 展开态大标题与栏底间距。标准 28dp / 紧凑 12dp。 */
    fun titleBottom(standard: Boolean): Dp = if (standard) 28.dp else 12.dp

    /** 底栏高度。标准（M3 NavigationBar 默认）80dp / 紧凑 64dp。 */
    fun bottom(standard: Boolean): Dp = if (standard) 80.dp else 64.dp

    /** 顶栏动作按钮触摸区边长。标准（M3 默认）48dp / 紧凑 40dp。 */
    fun action(standard: Boolean): Dp = if (standard) 48.dp else 40.dp

    // ---- 组合内便捷读取（读取状态 → 拨动开关自动重组）----

    @get:Composable val collapsedBarHeight: Dp get() = collapsed(standard())
    @get:Composable val expandedBarHeight: Dp get() = expanded(standard())
    @get:Composable val titleBottomPadding: Dp get() = titleBottom(standard())
    @get:Composable val bottomBarHeight: Dp get() = bottom(standard())
    @get:Composable val actionButtonSize: Dp get() = action(standard())

    /** 折叠行 / 动作行的水平内边距。CSE 与 Nevis 一致，均为 4dp。 */
    val rowHorizontalPadding: Dp = 4.dp
}

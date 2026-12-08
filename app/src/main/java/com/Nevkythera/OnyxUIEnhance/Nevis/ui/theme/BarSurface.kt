package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme

/**
 * 顶栏 / 底栏的**不透明大色块** —— 替代 CSE 的 miuix 玻璃模糊。
 *
 * ## 为什么是"不透明大色块"而不是模糊
 *
 * miuix-blur 的实时模糊靠 RuntimeShader（`AGSL`），**最低要求 Android 13（API 33）**；
 * 本模块 minSdk=30（Android 11），直接删库。删掉之后顶栏/底栏必须有别的东西撑住，
 * 否则滚动时内容会从标题底下**直接穿过去**（CSE 的 BarBlur 注释里也写了：
 * 「调用方必须自己给不透明底兜底，否则栏会是透明的」）。
 *
 * 所以这里把模糊替换成**莫奈取色的不透明大色块**：
 *  - 颜色取 `surfaceContainer` —— 它是 material-kolor 按 SPEC_2026 从种子色派生出来的，
 *    会跟着系统取色一起变，视觉上仍是"莫奈那一套"；
 *  - **完全不透明**（alpha = 1f）：CSE 那边必须留 0.5f 是为了透出模糊，这里没有模糊，
 *    留半透明反而会让内容透上来、标题读不清。
 *
 * ## 保留的 CSE 口径
 *  - 顶栏色块仍然只在**折叠后**淡入（alpha 跟随 `collapsedFraction`）：
 *    展开态大标题区无色块，与 iOS / CSE 观感一致；
 *  - 底栏色块**常驻不透明**（底栏本来就是常驻的，不需要淡入）。
 */
object NevisBars {

    /**
     * 顶栏折叠后露出的色块颜色。
     *
     * 用 `surfaceContainer` 而非 `surface`：页面底色也是 surfaceContainer，
     * 折叠后色块要与页面底色**略微区分**开，所以用更高一阶的
     * `surfaceContainerHigh`（MD3 的 tonal elevation 语义）。
     */
    @Composable
    @ReadOnlyComposable
    fun topBarColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

    /** 底栏色块颜色（比页面底色高一阶，与顶栏同材质）。 */
    @Composable
    @ReadOnlyComposable
    fun bottomBarColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

    /** 页面底色（卡片浮在它上面）。 */
    @Composable
    @ReadOnlyComposable
    fun pageColor(): Color = MaterialTheme.colorScheme.surfaceContainer

    /** 底栏上沿分隔线：色块与内容之间的一条极淡描边，避免"糊成一片"。 */
    @Composable
    @ReadOnlyComposable
    fun dividerColor(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
}

/**
 * 把节点变成一块**不透明色块**（栏体背景）。
 *
 * @param color 通常来自 [NevisBars.topBarColor] / [NevisBars.bottomBarColor]。
 */
fun Modifier.barSurface(color: Color): Modifier = this.background(color)

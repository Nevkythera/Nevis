package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.clipWithShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.pressRadiusPulseTrigger
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.rememberPressRadiusPulse
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonColors
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.MarqueeText
import io.github.suqi8.coui.kmp.basic.SegmentButton
import io.github.suqi8.coui.kmp.basic.TextButtonColors
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 分段选择卡片：一行 N 个互斥选项，供在两/三种取值方式间直接切换。
 *
 * ## v394：分段按钮形态复用 CSE vc443（ScopeActivity 的 ButtonGroup）
 *
 * 采用 M3E 官方 `ButtonGroup` + `ToggleButton` + `Modifier.animateWidth(interactionSource)`
 * 的写法：每个按钮各持一个 [MutableInteractionSource]，按下时该段横向撑开、相邻段被挤窄，
 * 松手回弹（Amalor / CSE 同款手感）；连接处形状用
 * [ButtonGroupDefaults.connectedLeadingButtonShapes] / `connectedMiddleButtonShapes` /
 * `connectedTrailingButtonShapes`。
 *
 * 关键点（CSE v350 踩坑）：必须走带 `overflowIndicator` 的新 [ButtonGroup] 重载 ——
 * 废弃的无参重载不会逐项渲染 `customItem` 登记的 `ButtonGroupContent`，会让整条分段按钮消失。
 * 两个 `weight(1f)` 的按钮永远排得下，`overflowIndicator` 传空即可。
 *
 * ## 取色：保持 Nevis 原方案不变
 *
 * - 选中段：`secondaryContainer` 底 + `onSecondaryContainer` 字；
 * - 未选段：`surfaceContainerHighest`（下发给 ToggleButton 的 containerColor，与原轨道同色）
 *   + `onSurfaceVariant` 字；
 * - 外层仍是 `surfaceBright` 卡片外壳 + `surfaceContainerHighest` 胶囊轨道。
 */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun SegmentedChoiceWidget(
    title: String,
    description: String? = null,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * 是否显示卡片内的标题 / 说明文案。默认 true 保持原外观。
     * 贝塞尔「总体调节 / 精细调节」分段开关所在卡片要求「仅保留分段按钮」，调用处传 false ——
     * 此时标题与说明均不渲染，卡片外壳仍保留（surfaceBright + 内边距 + 圆角脉冲），只剩一行分段按钮。
     */
    showText: Boolean = true,
) {
    val tick = Haptic.rememberTick()
    val alpha = if (enabled) 1f else 0.38f
    val track = RoundedCornerShape(50)
    // 按下圆角脉冲：与首页 BaseWidget 同款，走 Canvas 裁剪 + 不消费事件的按下触发。
    val pressPulse = rememberPressRadiusPulse()

    // ── COUI 17 分支（对齐 CSE 原生观感）：COUI SegmentButton ──
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        Column(modifier = modifier.fillMaxWidth()) {
            if (showText) {
                BasicComponent(title = title, summary = description, enabled = enabled)
            }
            if (options.isNotEmpty()) {
                SegmentButton(
                    items = options,
                    selectedIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)),
                    onSelectedIndexChange = { idx ->
                        if (idx != selectedIndex) { tick(); onSelect(idx) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = if (showText) 4.dp else 11.dp)
                        .alpha(alpha),
                    enabled = enabled,
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clipWithShape(pressPulse.shape)
            .pressRadiusPulseTrigger(pressPulse)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        if (showText) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
            }
        }
        if (options.isNotEmpty()) {
            // showText=false 时没有标题，分段按钮上方不再留 10dp 间隔，卡片仅保留一行按钮。
            if (showText) Spacer(Modifier.height(10.dp))
            // 每个按钮各持一个 interactionSource —— animateWidth 靠它监听按下并做横向形变。
            val interactions = remember(options.size) { List(options.size) { MutableInteractionSource() } }
            // connected*ButtonShapes() 是 @Composable，须在 composable 作用域创建，
            // 不能放进 forEachIndexed 的普通 lambda（否则编译报 "composable invocation"）。
            val leadingShape = ButtonGroupDefaults.connectedLeadingButtonShapes()
            val middleShape = ButtonGroupDefaults.connectedMiddleButtonShapes()
            val trailingShape = ButtonGroupDefaults.connectedTrailingButtonShapes()
            ButtonGroup(
                overflowIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(track)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(3.dp)
                    .alpha(alpha),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEachIndexed { index, label ->
                    val selected = index == selectedIndex
                    // 连接处形状：首段左全圆、末段右全圆、中间段小圆（CSE vc443 口径）。
                    val shapes = when {
                        index == 0 -> leadingShape
                        index == options.size - 1 -> trailingShape
                        else -> middleShape
                    }
                    customItem(
                        buttonGroupContent = {
                            ToggleButton(
                                checked = selected,
                                onCheckedChange = { checked ->
                                    // 互斥语义：只对「从未选 → 选中」响应，点已选项不调整。
                                    if (checked && !selected) {
                                        tick()
                                        onSelect(index)
                                    }
                                },
                                enabled = enabled,
                                interactionSource = interactions[index],
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(interactions[index])
                                    .fillMaxHeight(),
                                shapes = shapes,
                                // 取色不变：沿用 Nevis 原分段按钮的莫奈角色。
                                colors = ToggleButtonDefaults.toggleButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        },
                        menuContent = {},
                    )
                }
            }
        }
    }
}

/**
 * 图标版「取消 / 确认」分段按钮条：× 取消、✓ 确认，外观与 [SegmentedChoiceWidget]
 * 的 M3E 分段按钮完全一致（ButtonGroup + ToggleButton + animateWidth + connected shapes）。
 *
 * 用于「热重载 / 重启二次确认」页的底部固定栏：外层 [Surface] 胶囊壳内左右留白
 * （[barHorizontalPadding]），两条各 [weight(1f)]；调用方把它放进 NevisPage 的 overlay
 * 并用 `Alignment.BottomCenter` 固定，即与滚动内容分离、居中贴底。
 *
 * @param cancelLabel 取消按钮文案 / 无障碍标签（确认页传「取消」）。
 * @param confirmLabel 确认按钮文案 / 无障碍标签（确认页传「热重载 / 重启」语义）。
 *
 * ## COUI 17 分支
 *
 * 用户要求「拆成两个独立的按钮放在最底部，左一个右一个，自适应左右宽度」。
 * 用官方 Button 拼一行：左取消（`textButtonColors()` 次级灰胶囊）、右确认
 * （`textButtonColorsPrimary()` 主色实心胶囊），两个各 [weight] 等宽填满整行。
 * 按钮形态、圆角、按压反馈全部由 COUI 官方 Button 负责，与 `DialogButtonBar` 同款。
 * ★ 文字用官方 [MarqueeText]：英文下「Hot reload scopes / Restart scopes」等长文案
 *   在窄屏会被 Ellipsis 截断，跑马灯让完整内容滚动可见；放得下时静止居中。
 * M3E 分支保留原 [ButtonGroup] + [ToggleButton] 图标条不变。
 */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun ConfirmIconBar(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    cancelLabel: String,
    confirmLabel: String,
    modifier: Modifier = Modifier,
    barHorizontalPadding: androidx.compose.ui.unit.Dp = 8.dp,
) {
    // ── COUI：两个独立官方胶囊按钮，左取消 / 右确认，等宽自适应铺满 ──
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        val tick = Haptic.rememberTick()
        // 官方按钮形态 + 官方跑马灯文字：保留官方配色/圆角/按压反馈，仅把被截断的文字
        // 换成 MarqueeText。TextButton 内部写死 Text(overflow=Ellipsis)，无法塞跑马灯，
        // 故用底层 Button(content slot) 手工映射同等配色，content 里放 MarqueeText。
        val cancelColors = ButtonDefaults.textButtonColors()
        val confirmColors = ButtonDefaults.textButtonColorsPrimary()
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    tick()
                    onCancel()
                },
                modifier = Modifier.weight(1f),
                minWidth = 0.dp,
                colors = ButtonColors(
                    color = cancelColors.color,
                    disabledColor = cancelColors.disabledColor,
                    contentColor = cancelColors.textColor,
                    disabledContentColor = cancelColors.disabledTextColor,
                ),
            ) {
                MarqueeText(
                    text = cancelLabel,
                    style = COUITheme.textStyles.buttonL,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Button(
                onClick = {
                    tick()
                    onConfirm()
                },
                modifier = Modifier.weight(1f),
                minWidth = 0.dp,
                colors = ButtonColors(
                    color = confirmColors.color,
                    disabledColor = confirmColors.disabledColor,
                    contentColor = confirmColors.textColor,
                    disabledContentColor = confirmColors.disabledTextColor,
                ),
            ) {
                MarqueeText(
                    text = confirmLabel,
                    style = COUITheme.textStyles.buttonL,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        return
    }

    val cs = MaterialTheme.colorScheme
    val tick = Haptic.rememberTick()
    val track = RoundedCornerShape(50)
    val leadingShape = ButtonGroupDefaults.connectedLeadingButtonShapes()
    val trailingShape = ButtonGroupDefaults.connectedTrailingButtonShapes()
    val cancelInteraction = remember { MutableInteractionSource() }
    val confirmInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = track,
        color = cs.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        ButtonGroup(
            overflowIndicator = {},
            modifier = Modifier
                .padding(horizontal = barHorizontalPadding, vertical = 6.dp)
                .height(52.dp)
                .clip(track)
                .background(cs.surfaceContainerHighest)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // 取消（×）：左侧段，未选中色；点击即取消。
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = false,
                        onCheckedChange = { checked ->
                            if (checked) {
                                tick()
                                onCancel()
                            }
                        },
                        interactionSource = cancelInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(cancelInteraction)
                            .fillMaxHeight(),
                        shapes = leadingShape,
                        colors = ToggleButtonDefaults.toggleButtonColors(
                            containerColor = cs.surfaceContainerHighest,
                            contentColor = cs.onSurfaceVariant,
                            checkedContainerColor = cs.secondaryContainer,
                            checkedContentColor = cs.onSecondaryContainer,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = cancelLabel,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                menuContent = {},
            )
            // 确认（✓）：右侧段，主强调色；点击即确认执行。
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = false,
                        onCheckedChange = { checked ->
                            if (checked) {
                                tick()
                                onConfirm()
                            }
                        },
                        interactionSource = confirmInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(confirmInteraction)
                            .fillMaxHeight(),
                        shapes = trailingShape,
                        colors = ToggleButtonDefaults.toggleButtonColors(
                            containerColor = cs.primaryContainer,
                            contentColor = cs.onPrimaryContainer,
                            checkedContainerColor = cs.primary,
                            checkedContentColor = cs.onPrimary,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = confirmLabel,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                menuContent = {},
            )
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.couiSwitchColors
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Switch as CouiSwitch
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 高亮总开关卡片（移植自 CSE 的 `HighlightSwitchCard`）。
 *
 * 整卡铺主题强调容器色（primaryContainer），与同页其余 surface 卡片形成明确主次对比，
 * 用在功能页顶部的**总门控**位。开关滑块内带勾/叉图标（MD3E 标志性细节），
 * 整卡可点、带触感反馈；`enabled=false` 时整体降透明度并吞掉点击。
 *
 * 相对 CSE 的差异：触感统一走 [Haptic.rememberTick]（Nevis 三通道组合）；
 * 滑块勾/叉图标用 Nevis 自带的 R.drawable.check / close（经 painterResourceCompat）。
 *
 * @param title 卡片标题（调用方传「启用 / 禁用」等随状态变化的文案）。
 * @param subtitle 可选副标题（列表项第二行，onPrimaryContainer 78% 透明）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HighlightSwitchCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    subtitle: String? = null,
    onLongClick: (() -> Unit)? = null,
    cornerRadius: Dp = 42.dp,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 16.dp,
) {
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val contentAlpha = if (enabled) 1f else 0.38f
    val tick = Haptic.rememberTick()

    val handleToggle: () -> Unit = {
        tick()
        onCheckedChange(!checked)
    }

    // ── COUI 17 分支（对齐 CSE）──
    // 总开关关闭（或禁用）时回落到 COUI 普通卡片配色，只有真正启用才用强调色容器；
    // 颜色 220ms 淡入淡出，避免硬切。卡片点击/长按走 COUI Card 原生按压反馈。
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        val highlighted = checked && enabled
        val colorSpec = tween<androidx.compose.ui.graphics.Color>(durationMillis = 220)
        val cardFill by animateColorAsState(
            targetValue = if (highlighted) COUITheme.colorScheme.containerTheme
            else COUITheme.colorScheme.cardBackground,
            animationSpec = colorSpec, label = "highlight_card_fill",
        )
        val cardPressed by animateColorAsState(
            targetValue = if (highlighted) COUITheme.colorScheme.containerThemeHalftone
            else COUITheme.colorScheme.cardPressed,
            animationSpec = colorSpec, label = "highlight_card_pressed",
        )
        val titleColor by animateColorAsState(
            targetValue = if (highlighted) COUITheme.colorScheme.onPrimary
            else COUITheme.colorScheme.labelPrimary,
            animationSpec = colorSpec, label = "highlight_card_title",
        )
        val subtitleColor by animateColorAsState(
            targetValue = if (highlighted) COUITheme.colorScheme.onPrimary.copy(alpha = 0.78f)
            else COUITheme.colorScheme.labelSecondary,
            animationSpec = colorSpec, label = "highlight_card_subtitle",
        )
        Card(
            // ★ 左右边距由外层 SplicedColumnGroupCoui 统一提供（整组 padding(horizontal=16dp)），
            //   此处不再自带水平 padding，否则双重缩进会比同组标准卡片（CurveEditorWidget /
            //   SliderWidget 等 fillMaxWidth() 无额外 padding）窄一截（用户报「没对齐标准卡片」）。
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            colors = CardDefaults.defaultColors(
                color = cardFill,
                contentColor = titleColor,
                pressedColor = cardPressed,
            ),
            onClick = if (enabled) handleToggle else null,
            onLongPress = if (enabled) onLongClick else null,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CouiText(
                        text = title, color = titleColor,
                        style = COUITheme.textStyles.headlineXS,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    subtitle?.let {
                        CouiText(
                            text = it, color = subtitleColor,
                            style = COUITheme.textStyles.bodyS,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                CouiSwitch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
                    colors = couiSwitchColors(),
                )
            }
        }
        return
    }
    val clickModifier = if (onLongClick == null) {
        Modifier.clickable(enabled = enabled) { handleToggle() }
    } else {
        Modifier.combinedClickable(
            enabled = enabled,
            onLongClick = onLongClick,
            onClick = handleToggle,
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .then(clickModifier),
        color = container,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Column {
                    Text(
                        text = title,
                        color = onContainer.copy(alpha = contentAlpha),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    subtitle?.let {
                        Text(
                            text = it,
                            color = onContainer.copy(alpha = contentAlpha * 0.78f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Switch(
                enabled = enabled,
                checked = checked,
                thumbContent = {
                    Icon(
                        painter = painterResourceCompat(id = if (checked) R.drawable.check else R.drawable.close),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
                colors = SwitchDefaults.colors(
                    checkedIconColor = MaterialTheme.colorScheme.primary,
                    uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                onCheckedChange = null,
            )
        }
    }
}

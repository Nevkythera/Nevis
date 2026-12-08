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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat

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

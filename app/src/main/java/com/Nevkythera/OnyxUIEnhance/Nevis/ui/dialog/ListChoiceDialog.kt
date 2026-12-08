package com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat

/**
 * 列表选择对话框 —— 手表上的「下拉菜单」替代品。
 *
 * ## 为什么不用 DropdownMenu
 *
 * 参考实现（CSE / Amalor）用的是 `DropdownMenu`：**锚定在卡片行下方**弹出。在
 * 410×502 的表盘上有两个硬伤：
 *
 *  1. 菜单定位由锚点 + 屏幕边界共同决定，屏幕太窄时会被挤到边缘甚至被裁掉，
 *     选项文字换行；
 *  2. 菜单项的可点区域只有一行高（约 48dp），手指/表冠很难精确点中。
 *
 * 对话框是**居中浮层 + 自己的滚动列表**，不受锚点位置影响，列表项可以做得更大，
 * 长选项列表（如 9 种调色风格）还能滚动。
 *
 * ## ★ 尺寸自适应
 *
 * 外壳走 [NevisDialog]：宽度 `fillMaxWidth`（左右各留 10dp），高度上限为屏幕的
 * 86%。本组件的列表用 `weight(1f, fill = false)` 吃掉剩余空间 —— 选项多时列表
 * 内部滚动，标题与底部按钮始终留在可见范围内，不会像固定高度那样被顶出屏幕。
 *
 * @param selectedIndex 当前选中项下标。
 * @param onSelect 选中回调；本组件在回调后**立即关闭**对话框（单选语义，无需"确定"）。
 */
@Composable
fun ListChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    description: String? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    // density / colorScheme / typography 的透传、以及高度上限由 [NevisDialog] 统一负责。
    NevisDialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // ── 标题区（图标居中且放大，标题随之居中）──
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (iconRes != null) {
                        Icon(
                            painter = painterResourceCompat(id = iconRes),
                            contentDescription = null,
                            tint = colorScheme.primary,
                            // ★ 居中 + 放大到 36dp（原为 24dp 且左对齐）：
                            //   图标是这里唯一的视觉锚点，小了既看不清也不像标题。
                            modifier = Modifier
                                .size(36.dp)
                                .padding(bottom = 10.dp),
                        )
                    }
                    Text(
                        text = title,
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (description != null) {
                        Text(
                            text = description,
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    }
                }

                // ── 选项列表（吃掉剩余高度，超出则内部滚动）──
                val itemShape = RoundedCornerShape(14.dp)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 12.dp),
                ) {
                    itemsIndexed(options) { index, text ->
                        val selected = index == selectedIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(itemShape)
                                .background(
                                    if (selected) colorScheme.secondaryContainer
                                    else Color.Transparent
                                )
                                .clickable {
                                    onSelect(index)
                                    onDismissRequest()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = text,
                                style = typography.bodyLarge,
                                color = if (selected) colorScheme.onSecondaryContainer
                                else colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(
                                    painter = painterResourceCompat(id = R.drawable.check),
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // ── 关闭 ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismissRequest) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                }
            }
        }
    }
}

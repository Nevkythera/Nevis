package com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalCouiOverlayBackdrop
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.couiDialogBackgroundColor
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.rememberCouiDialogBlur
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import io.github.suqi8.coui.kmp.layout.ListDialogItem
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayListDialog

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
 * ## 主题分流
 *
 * - **COUI**：直接用官方 [OverlayListDialog]，列表项是官方胶囊按钮，税务/模糊/描边/动画全由
 *   COUI `ListDialogContentLayout` 负责（与 NevaX 同款）。点选即关。
 * - **M3E**：用 [NevisDialog] 自绘列表，保持原有视觉与显示大小自适应。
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
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiListChoiceDialog(
            title = title,
            options = options,
            onSelect = onSelect,
            onDismissRequest = onDismissRequest,
            description = description,
        )
        return
    }
    M3ListChoiceDialog(
        title = title,
        options = options,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        iconRes = iconRes,
        description = description,
    )
}

/** COUI：官方 OverlayListDialog（点选即关，两阶段退出动画）。 */
@Composable
private fun CouiListChoiceDialog(
    title: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    description: String?,
) {
    val backdrop = LocalCouiOverlayBackdrop.current
    val hasBlur = backdrop != null
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    var visible by remember { mutableStateOf(true) }

    OverlayListDialog(
        show = visible,
        items = options.map { ListDialogItem(text = it) },
        onItemClick = { index ->
            currentOnSelect(index)
            visible = false
        },
        title = title,
        summary = description,
        negative = DialogButtonBarAction(stringResource(R.string.dialog_cancel)) { visible = false },
        backgroundColor = couiDialogBackgroundColor(hasBlur),
        backgroundModifier = rememberCouiDialogBlur(backdrop),
        materialStroke = hasBlur,
        onDismissRequest = { if (visible) visible = false },
        onDismissFinished = { if (!visible) currentOnDismiss() },
    )
}

/** M3E：自绘列表，复用 [NevisDialog] 外壳的 density / 主题 / 限高。 */
@Composable
private fun M3ListChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    iconRes: Int?,
    description: String?,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    NevisDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        negative = NevisDialogButton(stringResource(R.string.dialog_cancel), onDismissRequest),
    ) {
        Column(modifier = modifier.fillMaxSize()) {
            // ── 标题区（图标居中且放大，标题随之居中）──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (iconRes != null) {
                    Icon(
                        painter = painterResourceCompat(id = iconRes),
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier
                            .size(36.dp)
                            .padding(bottom = 10.dp),
                    )
                }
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
        }
    }
}

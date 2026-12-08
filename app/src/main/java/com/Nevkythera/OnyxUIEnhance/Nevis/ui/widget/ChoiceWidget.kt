package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.ListChoiceDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.BaseWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import androidx.compose.foundation.layout.size

/**
 * 多选一设置项 —— 点击整卡弹出**列表选择对话框**（手表友好版）。
 *
 * ## ★ 相对参考实现（CSE 的 `ChoiceWidget`）的改动：DropdownMenu → Dialog
 *
 * CSE 用的是锚定在卡片下方的 `DropdownMenu`。那套在手机上没问题，在 410×502 的
 * 表盘上不行：菜单位置由锚点 + 屏幕边界共同决定，屏幕太窄时会被挤到边缘甚至被裁掉，
 * 而且菜单项只有一行高（约 48dp），很难点准。这里换成
 * [ListChoiceDialog] —— 居中浮层 + 可滚动列表，不受锚点影响。
 *
 * ## ★ 当前值放在**说明行**而不是右侧
 *
 * CSE 把当前值放 trailing（标题行右端 + 箭头）。手表屏横向只有 410px，标题 + 值 +
 * 箭头挤在一行时标题会被压得逐字换行（CSE 的注释里就记过这个坑，靠 150dp 硬上限兜）。
 * 这里直接把值放到标题下方的说明行，右侧只留一个 12dp 箭头 —— 标题与值各占满整行宽度。
 */
@Composable
fun ChoiceWidget(
    title: String,
    selectedIndex: Int,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    enabled: Boolean = true,
    /** 功能说明行；为空时保持原行为（说明行只显示当前选中值）。 */
    description: String? = null,
    /** 为 false 时说明行只显示 [description] 原文，不再追加「· 当前值」（用于预设卡展示当前预设名/自定义）。 */
    showCurrentValue: Boolean = true,
    /** 无图标时是否保留 24dp 左侧空槽；预设卡传 false 以与同列顶左卡片对齐。 */
    reserveLeadingSlot: Boolean = true,
    /**
     * 对话框内高亮项，可与卡片说明解耦。预设卡在「已自定义」时传 -1，
     * 使 dialog 不高亮任何旧预设（卡片显示「自定义」后 dialog 仍高亮旧模板是 bug）。
     * 为 null 时沿用 [selectedIndex]。
     */
    dialogSelectedIndex: Int? = null,
) {
    var showDialog by remember { mutableStateOf(false) }
    val currentText = options.getOrElse(selectedIndex) { "" }
    // 单选项（如「总开关提示」）无需重复显示当前值；多选项时「说明 · 当前值」并列。
    // showCurrentValue=false 时 description 即完整文案（如预设卡显示当前预设名/自定义）。
    val displayText = when {
        description.isNullOrBlank() -> currentText
        !showCurrentValue -> description
        options.size <= 1 -> description
        else -> "$description · $currentText"
    }

    if (showDialog) {
        ListChoiceDialog(
            title = title,
            options = options,
            // -1=不高亮任何项（自定义态）；否则沿用卡片选中项并 clamp 到合法范围。
            selectedIndex = (dialogSelectedIndex ?: selectedIndex)
                .let { if (it < 0) -1 else it.coerceIn(0, (options.size - 1).coerceAtLeast(0)) },
            onSelect = onSelect,
            onDismissRequest = { showDialog = false },
            iconRes = iconRes,
        )
    }

    BaseWidget(
        modifier = modifier,
        title = title,
        description = displayText,
        shape = LocalSegmentedItemShape.current,
        icon = iconRes?.let { painterResourceCompat(id = it) },
        reserveLeadingSlot = reserveLeadingSlot,
        onClick = { showDialog = true },
        enabled = enabled,
        trailingContent = { _ ->
            Icon(
                painter = painterResourceCompat(id = R.drawable.arrow_forward_ios),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
        },
    )
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.BaseWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.GroupedDropdownMenuPopup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.cardIconTint
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 多选一设置项 —— 点击整行弹出**真正的下拉菜单**（对齐 CSE 同名组件）。
 *
 * ## ★ 相对旧实现的改动：ListChoiceDialog → 真正的下拉菜单
 *
 * 旧实现用居中的 [ListChoiceDialog]（对话框）代替下拉，理由是手表屏（410×502）太窄、
 * 锚定菜单会被裁掉。现按用户要求对齐 CSE/NevaX 官方方案：
 *  - COUI 分支：[OverlayDropdownPreference] —— COUI 官方下拉，锚定在行下方弹出，带 COUI
 *    17 背板模糊 / 弹簧拖拽 / 精确点击锚点 / 选中态原生勾选动画。宿主由 AppTheme 的
 *    COUI Scaffold popup host 提供（见 [com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisTheme]）。
 *  - M3E 分支：[GroupedDropdownMenuPopup] + [DropdownMenuItem] —— Material 3 官方下拉。
 *
 * 当前值放在说明行（而非右侧），维持 Nevis 既有观感；COUI 分支关闭 preference 自带的
 * 右侧 value，避免与说明行重复。公开签名保持不变，调用方（各 screen）无需改动。
 *
 * @param dialogSelectedIndex 下拉内高亮项，可与卡片说明解耦。预设卡在「已自定义」时传 -1，
 *   使下拉不高亮任何旧预设；为 null 时沿用 [selectedIndex]。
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
     * 下拉内高亮项，可与卡片说明解耦。预设卡在「已自定义」时传 -1，
     * 使下拉不高亮任何旧预设；为 null 时沿用 [selectedIndex]。
     */
    dialogSelectedIndex: Int? = null,
) {
    val currentText = options.getOrElse(selectedIndex) { "" }
    // 单选项（如「总开关提示」）无需重复显示当前值；多选项时「说明 · 当前值」并列。
    // showCurrentValue=false 时 description 即完整文案（如预设卡显示当前预设名/自定义）。
    val displayText = when {
        description.isNullOrBlank() -> currentText
        !showCurrentValue -> description
        options.size <= 1 -> description
        else -> "$description · $currentText"
    }
    // 下拉内真正的高亮下标：-1=不高亮；否则 clamp 到合法范围。
    val highlightIndex = (dialogSelectedIndex ?: selectedIndex)
        .let { if (it < 0) -1 else it.coerceIn(0, (options.size - 1).coerceAtLeast(0)) }

    // ── COUI 17 分支（对齐 CSE）：官方 OverlayDropdownPreference ──
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        val entry = remember(options, highlightIndex, onSelect) {
            DropdownEntry(
                items = options.mapIndexed { index, text ->
                    DropdownItem(
                        text = text,
                        selected = highlightIndex >= 0 && index == highlightIndex,
                        onClick = { onSelect(index) },
                    )
                },
            )
        }
        OverlayDropdownPreference(
            entry = entry,
            title = title,
            summary = displayText,
            modifier = modifier.fillMaxWidth(),
            startAction = when {
                iconRes != null -> {
                    {
                        CouiIcon(
                            painter = painterResourceCompat(id = iconRes),
                            contentDescription = null,
                            tint = cardIconTint(COUITheme.colorScheme.labelSecondary),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                reserveLeadingSlot -> {
                    { Spacer(Modifier.size(24.dp)) }
                }
                else -> null
            },
            enabled = enabled,
            // 当前值已并入说明行，关闭右侧 value 避免重复；同时避免窄屏横向挤压标题。
            showValue = false,
        )
        return
    }

    // ── M3E 分支（对齐 CSE）：官方 DropdownMenu ──
    var expanded by remember { mutableStateOf(false) }
    Box {
        BaseWidget(
            modifier = modifier,
            title = title,
            description = displayText,
            shape = LocalSegmentedItemShape.current,
            icon = iconRes?.let { painterResourceCompat(id = it) },
            reserveLeadingSlot = reserveLeadingSlot,
            onClick = { expanded = true },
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
        // 菜单锚点必须与整行同处一个布局作用域，才能以行为锚点弹出。
        GroupedDropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            groupSizes = listOf(options.size),
        ) { _, itemIndex, _ ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = options[itemIndex],
                        color = if (itemIndex == highlightIndex)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = {
                    expanded = false
                    onSelect(itemIndex)
                },
                enabled = enabled,
            )
        }
    }
}

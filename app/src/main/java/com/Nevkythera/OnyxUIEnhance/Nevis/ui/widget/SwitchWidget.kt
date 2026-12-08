package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.SwitchWidget as M3eSwitchWidget

/**
 * 带开关的设置项 —— 复刻 Amalor 的 `SwitchWidget`（M3E 风格）。
 *
 * 内部委托 m3e 的 [M3eSwitchWidget]：`surfaceBright` 底色 + `ListItem` 排版 +
 * 由外层 `SegmentedColumn` 下发的连接圆角（`LocalSegmentedItemShape`），
 * 整行可点击切换，Switch 滑块内带勾/叉图标（MD3E 标志性细节），并带 ToggleOn/ToggleOff 触感。
 *
 * 公开签名保持不变，调用方（各 screen）无需改动。
 *
 * 规范要点（照 Amalor 迁移）：
 *  - 整行可点击，点标题区域也能切换（而不是只有 Switch 本体可点）；
 *  - 标题 `titleMedium`，说明 `bodyMedium`（说明色为内容色 70% 透明）；
 *  - Switch 滑块内勾/叉 `thumbContent`；
 *  - 无图标时按 [reserveIconSpace] 决定是否保留左侧占位。
 *
 * [reserveIconSpace] 说明：`ListItem` 的正文起点是 `startPadding + leading 宽度`，
 * 所以"有没有图标"会直接改变标题左边缘。本参数取 true 时，即使没传图标也保留一个
 * 等宽（24dp）的 leading 空槽，使标题与同列有图标的卡片**严格左对齐** —— 这正是
 * 迁移到 m3e 后一度丢失、导致"开关错位"的行为；取 false 时文字顶左，
 * 与 Amalor 的无图标卡片一致。
 */
@Composable
fun SwitchWidget(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    // v394：无图标时是否仍保留左侧图标占位（24dp Spacer）。
    // 默认 true 保持既有对齐；需要文字顶左的开关传 false。
    reserveIconSpace: Boolean = true,
    description: String? = null,
    enabled: Boolean = true,
    /** 内容区内边距。嵌入其它卡片内部时传 PaddingValues(horizontal=0.dp) 避免双倍缩进。 */
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
) {
    M3eSwitchWidget(
        modifier = modifier,
        title = title,
        description = description,
        shape = LocalSegmentedItemShape.current,
        icon = iconRes?.let { painterResourceCompat(id = it) },
        enabled = enabled,
        checked = checked,
        onCheckedChange = onCheckedChange,
        // 无图标时按调用方要求决定是否保留对齐空槽（默认 true = 与有图标的卡片对齐）
        reserveLeadingSlot = reserveIconSpace,
        contentPadding = contentPadding,
    )
}

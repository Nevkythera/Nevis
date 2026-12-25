package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.SwitchWidget as M3eSwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.cardIconTint
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.couiSwitchColors
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.Switch as CouiSwitch
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 带开关的设置项 —— 按当前 UI 风格分流。（委派方式对齐 CSE 同源实现）
 *
 * - **M3E**：委托 `M3eSwitchWidget`（surfaceBright + ListItem + 连接圆角 + 勾叉滑块）。
 * - **COUI 17**：[CouiCenteredBasicRow]（COUI `BasicComponent` 的 content 重载，图标相对
 *   整卡垂直居中）+ COUI `Switch`，由外层 CardListGroup 提供 ColorOS 17 分割线与按下反馈；
 *   整行可点击切换，Switch 本体 `onCheckedChange = null` 不单独接收点击以避免双重触发。
 *
 * 公开签名保持不变，调用方（各 screen）无需改动。
 *
 * [reserveIconSpace]：COUI 分支下无图标时保留 24dp 占位，保证与同组有图标行严格左对齐。
 */
@Composable
fun SwitchWidget(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    // v394：无图标时是否仍保留左侧图标占位（24dp Spacer）。
    reserveIconSpace: Boolean = true,
    description: String? = null,
    enabled: Boolean = true,
    /** 内容区内边距。嵌入其它卡片内部时传 PaddingValues(horizontal=0.dp) 避免双倍缩进。 */
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiCenteredBasicRow(
            modifier = modifier,
            title = title,
            summary = description,
            enabled = enabled,
            onClick = { onCheckedChange(!checked) },
            startAction = when {
                iconRes != null -> {
                    {
                        CouiIcon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = cardIconTint(COUITheme.colorScheme.labelSecondary),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                reserveIconSpace -> {
                    { Spacer(Modifier.size(24.dp)) }
                }
                else -> null
            },
            endActions = {
                // 整行点击已负责切换；此处传 null 避免与 BasicComponent 的 clickable 双重触发。
                CouiSwitch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
                    colors = couiSwitchColors(),
                )
            },
        )
        return
    }

    M3eSwitchWidget(
        modifier = modifier,
        title = title,
        description = description,
        shape = LocalSegmentedItemShape.current,
        icon = iconRes?.let { painterResource(id = it) },
        enabled = enabled,
        checked = checked,
        onCheckedChange = onCheckedChange,
        // 无图标时按调用方要求决定是否保留对齐空槽（默认 true = 与有图标的卡片对齐）
        reserveLeadingSlot = reserveIconSpace,
        contentPadding = contentPadding,
    )
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.BaseWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.couiSwitchColors
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import io.github.suqi8.coui.kmp.basic.Switch as CouiSwitch
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat

/**
 * **带开关且可点进二级页**的设置卡片（= 「分段开关卡片」）。
 *
 * 与 `ui.m3e.component.SwitchWidget` 的区别：本卡的
 * **点击区域分成两段**，中间用一条竖线（`trailingDivider`）明示分界：
 *
 * | 区域 | 行为 |
 * |---|---|
 * | 卡片左侧（标题 / 说明） | 走 [onClick] —— 进入下一级 activity（子设置项） |
 * | 右侧 Switch | 走 [onCheckedChange] —— 开关本功能，不触发页面跳转 |
 *
 * 视觉规范（按设计要求）：
 *  - **不带左侧图标**，且 `reserveLeadingSlot = false` 让标题/说明文字顶左对齐，
 *    不会因空图标槽位而与同列卡片错位；
 *  - 右侧开关复用 M3E 组件库同款 [Switch]（带 check/close 拇指图标 + 触感反馈），
 *    与其它设置卡片观感一致；
 *  - 文字与开关之间由 [BaseWidget] 的 `trailingDivider` 画一条 32dp 竖线，
 *    提示「左边这块可以点」。
 *
 * Compose 的事件分发：点到 Switch 时由它自身消费（`onTrailingClick` 未设时，
 * 开关放在独立的 trailing 容器里，点击不会冒泡到整卡 [onClick]），
 * 因此「拨开关」与「进二级页」互不干扰。
 */
@Composable
fun SwitchNavWidget(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    /** 点击卡片左侧区域（非 Switch 部分）时的回调——用于进入二级页。 */
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
) {
    // ★ 触感：三通道组合（见 util.Haptic）。整卡点击由 BaseWidget 统一触发，
    //   Switch 本体的点击被自身消费、不冒泡到整卡，故在此单独触发一次。
    val tick = Haptic.rememberTick()
    val handleCheckedChange: (Boolean) -> Unit = { value ->
        tick()
        onCheckedChange(value)
    }

    // ── COUI 17 分支（对齐 CSE）：CouiCenteredBasicRow + COUI Switch ──
    // 左侧文字区域 onClick 进二级页；右侧 Switch 独立消费点击（onCheckedChange=null 由 endActions 内点击处理），互不冒泡。
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiCenteredBasicRow(
            modifier = modifier,
            title = title,
            summary = description,
            enabled = enabled,
            onClick = onClick,
            endActions = {
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    // 竖线明示左侧区域可点击（对齐 M3E 的 trailingDivider）。
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .size(width = 1.dp, height = 32.dp)
                            .background(COUITheme.colorScheme.divider),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                    CouiSwitch(
                        checked = checked,
                        onCheckedChange = { handleCheckedChange(it) },
                        enabled = enabled,
                        colors = couiSwitchColors(),
                    )
                }
            },
        )
        return
    }

    BaseWidget(
        modifier = modifier,
        title = title,
        description = description,
        shape = LocalSegmentedItemShape.current,
        contentPadding = contentPadding,
        // ★ 不带左侧图标，且不保留空图标槽位 → 文字顶左，与同列卡片对齐。
        icon = null,
        enabled = enabled,
        reserveLeadingSlot = false,
        // ★ 文字与开关之间的竖线：明示左侧区域可点击。
        trailingDivider = true,
        onClick = onClick,
        trailingContent = { interactionSource ->
            Switch(
                enabled = enabled,
                checked = checked,
                onCheckedChange = handleCheckedChange,
                interactionSource = interactionSource,
                colors = SwitchDefaults.colors(
                    checkedIconColor = MaterialTheme.colorScheme.primary,
                    uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                thumbContent = {
                    Icon(
                        painter = painterResourceCompat(
                            if (checked) R.drawable.check else R.drawable.close
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
    )
}

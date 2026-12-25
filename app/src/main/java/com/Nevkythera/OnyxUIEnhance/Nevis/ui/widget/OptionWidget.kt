package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.BaseWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.cardIconTint
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 纯展示 / 可点击的设置项 —— 复刻 Amalor 的 `BaseWidget`（M3E 风格）。
 *
 * 内部以 surfaceBright 为底色、`ListItem` 排版，由外层 `SegmentedColumn` 下发的
 * 连接圆角（`LocalSegmentedItemShape`）裁形；右侧箭头（12dp 细箭头）置于 trailing。
 * 公开签名保持不变，调用方无需改动。
 *
 * 规范要点（照 Amalor / MCGA 迁移）：
 *  - 箭头用 `arrow_forward_ios` 矢量、12dp（**不是** Material 的 24dp KeyboardArrowRight）；
 *  - 图标默认 24dp、`onSurfaceVariant` 着色（M3 规范色）；
 *  - [isError] 为 true 时右侧箭头转 error 色（用于"未检测到"这类异常态）；
 *  - [tintIcon] 置 false 时不染色，用于彩色图标（如作者头像、品牌 Logo），
 *    配合 [iconSize] 可放大到 40dp。
 */
@Composable
fun OptionWidget(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    /** 直接传 Painter（如从系统应用取的图标，见 [rememberAppIconPainter]）；与 [iconRes] 二选一。 */
    iconPainter: Painter? = null,
    /**
     * 当 [iconPainter] 来自系统应用图标时，是否对其染色：
     *  - null（默认）—— **保留系统图标原色**（自适应图标 / 主题图标包的原设计）；
     *  - 非 null —— 染成该颜色（如把它当单色图标用）。
     * [iconRes] 走内置矢量时仍由 [tintIcon] 决定。
     */
    iconPainterTint: Color? = null,
    description: String? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    tintIcon: Boolean = true,
    /** 长按回调（如长按版本卡片清除「不再提示」标记）；为 null 时不启用长按。 */
    onLongClick: (() -> Unit)? = null,
    showArrow: Boolean = true,
    /** 图标边长。默认 24dp（列表项常规尺寸）；品牌图标可调大。 */
    iconSize: Dp = 24.dp,
    /** 图标圆角裁剪半径。0dp 表示不裁剪；用于作者头像等位图的圆角矩形外观。 */
    iconCornerRadius: Dp = 0.dp,
    /** 图标作为卡片根 Box 的兄弟层独立绘制、不参与 Row 测量（仅用于大尺寸作者头像）。 */
    iconOverlayAligned: Boolean = false,
    /** [iconOverlayAligned] 时内容行保留的标准图标槽宽，保证文案与其他卡片对齐。 */
    iconOverlaySlotSize: Dp = 24.dp,
    /**
     * 无图标时是否保留等宽 leading 槽位（见 [com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.BaseWidget]）。
     * 默认 true（与旧版一致）；无图标且希望文字顶到最左时置 false。
     */
    reserveLeadingSlot: Boolean = true,
    /** 卡片内容区的四周内边距（文字相对卡片上下边缘的内边距）。默认与 BaseWidget 一致。 */
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
) {
    // ── COUI 17 分支（对齐 CSE）：CouiCenteredBasicRow + COUI Icon/箭头 ──
    // 由外层 CardListGroup 提供 ColorOS 17 分割线与按下反馈，忽略 M3E 的 clip(shape)/contentPadding。
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        val couiArrowTint = if (isError) COUITheme.colorScheme.error
            else cardIconTint(COUITheme.colorScheme.labelTertiary)
        val iconClipModifier = if (iconCornerRadius > 0.dp) {
            Modifier.clip(RoundedCornerShape(iconCornerRadius))
        } else Modifier
        val iconSlotModifier = Modifier.size(iconSize)
        // 与 M3E 同构：iconOverlayAligned 时头像作为根 Box 的兄弟层独立绘制，
        // 内容行只留标准图标槽宽占位，文案与其他卡片严格对齐。
        Box {
            CouiCenteredBasicRow(
                modifier = modifier,
                title = title,
                summary = description,
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
                startAction = when {
                    iconOverlayAligned && (iconPainter != null || iconRes != null) -> {
                        { androidx.compose.foundation.layout.Spacer(Modifier.size(iconOverlaySlotSize)) }
                    }
                    iconPainter != null -> {
                        {
                            Box(iconSlotModifier, contentAlignment = Alignment.Center) {
                                CouiIcon(
                                    painter = iconPainter,
                                    contentDescription = null,
                                    tint = iconPainterTint ?: Color.Unspecified,
                                    modifier = Modifier.then(iconClipModifier),
                                )
                            }
                        }
                    }
                    iconRes != null -> {
                        {
                            Box(iconSlotModifier, contentAlignment = Alignment.Center) {
                                CouiIcon(
                                    painter = painterResourceCompat(id = iconRes),
                                    contentDescription = null,
                                    tint = if (tintIcon) cardIconTint(COUITheme.colorScheme.labelSecondary) else Color.Unspecified,
                                    modifier = Modifier.then(iconClipModifier),
                                )
                            }
                        }
                    }
                    reserveLeadingSlot -> {
                        { androidx.compose.foundation.layout.Spacer(iconSlotModifier) }
                    }
                    else -> null
                },
                endActions = if (showArrow) {
                    {
                        CouiIcon(
                            painter = painterResourceCompat(id = R.drawable.arrow_forward_ios),
                            contentDescription = null,
                            tint = couiArrowTint,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                } else null,
            )
            if (iconOverlayAligned) {
                val overlayPainter = iconPainter ?: iconRes?.let { painterResourceCompat(id = it) }
                if (overlayPainter != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 16.dp)
                            .offset(x = -(iconSize - iconOverlaySlotSize) / 2)
                            .size(iconSize),
                        contentAlignment = Alignment.Center,
                    ) {
                        CouiIcon(
                            painter = overlayPainter,
                            contentDescription = null,
                            tint = if (iconPainter != null) iconPainterTint ?: Color.Unspecified
                                   else if (tintIcon) cardIconTint(COUITheme.colorScheme.labelSecondary)
                                   else Color.Unspecified,
                            modifier = Modifier.then(iconClipModifier),
                        )
                    }
                }
            }
        }
        return
    }

    // tintIcon=false 时交给原色图标；isError 时箭头转 error 色
    val arrowTint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

    // 解析最终图标与染色：系统 Painter 优先，且其染色走 iconPainterTint（默认原色）。
    val resolvedIcon = iconPainter ?: (iconRes?.let { painterResourceCompat(id = it) })
    val resolvedTint = if (iconPainter != null) {
        iconPainterTint ?: Color.Unspecified
    } else {
        if (tintIcon) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
    }
    // ★ 无图标时不再保留等宽 leading 槽位（删除空图标占位），让标题顶到最左；
    //   有图标时仍按 [reserveLeadingSlot] 原样对齐。菜单页 / 搜索页的纯文字卡片由此去掉空白占位。
    val effectiveReserve = if (resolvedIcon == null) false else reserveLeadingSlot

    BaseWidget(
        modifier = modifier,
        title = title,
        description = description,
        shape = LocalSegmentedItemShape.current,
        contentPadding = contentPadding,
        icon = resolvedIcon,
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        iconSize = iconSize,
        iconShape = if (iconCornerRadius > 0.dp) RoundedCornerShape(iconCornerRadius) else null,
        iconOverlayAligned = iconOverlayAligned,
        iconOverlaySlotSize = iconOverlaySlotSize,
        reserveLeadingSlot = effectiveReserve,
        // Color.Unspecified = 不染色，保留 drawable 自身的颜色
        iconTint = resolvedTint,
        trailingContent = if (showArrow) {
            { _ ->
                Icon(
                    painter = painterResourceCompat(id = R.drawable.arrow_forward_ios),
                    contentDescription = null,
                    tint = arrowTint,
                    modifier = Modifier.size(12.dp)
                )
            }
        } else null,
    )
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.IconButton as CouiIconButton
import io.github.suqi8.coui.kmp.basic.SegmentButton
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 自定义动画页「预览区」主题适配工具。
 *
 * 五个动画预览（Activity 转场 / Task 转场 / 旋转 / 亮屏 / 息屏）此前直接用了 M3E 的
 * `MaterialTheme.colorScheme` 角色色 + `IconButton`/`Icon`/`Text`/`ButtonGroup`。本文件把
 * 这些控件与取色统一收口为主题感知入口：COUI 下改走 COUI 官方控件与 COUI 色板，
 * M3E 下保持原样。预览色块是"模拟窗口前后景"的示意色，取两套主题各自的主/次强调色。
 */

/** 预览区配色（按主题解析一次）。 */
data class AnimPreviewColors(
    val container: Color,      // 预览容器底色
    val screen: Color,         // 设备屏幕内容区底色
    val primary: Color,        // 前景窗口色块
    val onPrimary: Color,
    val secondary: Color,      // 下层 / 视差窗口色块
    val onSecondary: Color,
    val outline: Color,        // 虚线屏幕边框
    val iconTint: Color,       // 控制栏图标
)

@Composable
fun animPreviewColors(): AnimPreviewColors = if (LocalAppUiStyle.current == AppUiStyle.COUI) {
    val cs = COUITheme.colorScheme
    AnimPreviewColors(
        container = cs.backgroundWithCard,
        screen = cs.surface,
        primary = cs.primary,
        onPrimary = cs.onPrimary,
        secondary = cs.containerThemeHalftone,
        onSecondary = cs.labelPrimary,
        outline = cs.divider,
        iconTint = cs.labelSecondary,
    )
} else {
    val cs = MaterialTheme.colorScheme
    AnimPreviewColors(
        container = cs.surfaceContainer,
        screen = cs.surfaceContainerLowest,
        primary = cs.primary,
        onPrimary = cs.onPrimary,
        secondary = cs.secondaryContainer,
        onSecondary = cs.onSecondaryContainer,
        outline = cs.outline,
        iconTint = cs.onSurfaceVariant,
    )
}

/** 主题感知的预览图标按钮：COUI 用 CouiIconButton，M3E 用 Material3 IconButton。 */
@Composable
fun PreviewIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiIconButton(onClick = onClick, modifier = modifier, content = content)
    } else {
        IconButton(onClick = onClick, modifier = modifier, content = content)
    }
}

/** 主题感知的预览图标：COUI 用 CouiIcon，M3E 用 Material3 Icon。 */
@Composable
fun PreviewIcon(
    painter: Painter,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiIcon(painter = painter, contentDescription = contentDescription, tint = tint, modifier = modifier)
    } else {
        Icon(painter = painter, contentDescription = contentDescription, tint = tint, modifier = modifier)
    }
}

/** 主题感知的预览文字：COUI 用 CouiText（textStyles），M3E 用 Material3 Text。 */
@Composable
fun PreviewText(
    text: String,
    color: Color,
    textAlign: TextAlign? = null,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiText(
            text = text,
            color = color,
            textAlign = textAlign,
            style = style,
            modifier = modifier,
        )
    } else {
        Text(
            text = text,
            color = color,
            textAlign = textAlign,
            style = style,
            modifier = modifier,
        )
    }
}

/** COUI 主题文字样式：预览内"窗口色块"上的说明文字（中等字重、14sp 档）。 */
@Composable
fun previewBlockTextStyle(): TextStyle =
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        COUITheme.textStyles.bodyM.copy(fontWeight = FontWeight.Medium)
    } else {
        MaterialTheme.typography.bodyMedium
    }

/** 预览内小号文字样式（分段标签 / 时长等）。 */
@Composable
fun previewLabelTextStyle(): TextStyle =
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        COUITheme.textStyles.caption
    } else {
        MaterialTheme.typography.labelSmall
    }

/**
 * 主题感知的紧凑分段按钮（旋转预览 90°/180° 切换）：
 * COUI 用官方 [SegmentButton]（一行等权胶囊 + 滑动指示），M3E 交给调用方保留原 ButtonGroup。
 * 返回 true 表示已由本函数渲染 COUI 分支，调用方应 return；false 表示 M3E 分支需自行绘制。
 */
@Composable
fun PreviewSegmentedCompact(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
): Boolean {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        SegmentButton(
            items = labels,
            selectedIndex = selected.coerceIn(0, (labels.size - 1).coerceAtLeast(0)),
            onSelectedIndexChange = { if (it != selected) onSelect(it) },
            modifier = modifier,
        )
        return true
    }
    return false
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialogButton
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 页脚「恢复默认设置」卡片：点击弹二次确认，确认后恢复动画默认配置。
 *
 * ## 视觉（严格莫奈取色 + 深浅色自适应）
 *
 * - 卡片底色 [MaterialTheme.colorScheme.primaryContainer]，文字 `onPrimaryContainer`
 *   —— 这就是 M3E 的「高亮 / filled tonal」语义，浅色是淡色底、深色是深色调底；
 * - 左侧圆形图标舱 `primary` 底 + `onPrimary` 图标（refresh）。
 *
 * ## M3E 变形动画（圆角变小）
 *
 * 按下瞬间圆角从 [CORNER_IDLE]=28dp 收缩到 [CORNER_PRESSED]=12dp，抬起回弹，
 * 用 [spring] 弹簧插值（M3E Expressive 标志性 shape morph），由
 * [collectIsPressedAsState] 驱动 [animateDpAsState]。全程不改布局尺寸，只动圆角。
 *
 * @param onConfirm 二次确认后回调（由调用方执行「恢复初始值」）。
 */
@Composable
fun ResetAnimSwitch(
    title: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        ResetAnimSwitchCoui(title, onConfirm, modifier)
        return
    }
    val cs = MaterialTheme.colorScheme
    val tick = Haptic.rememberTick()
    var showDialog by remember { mutableStateOf(false) }

    // ---- M3E shape morph：按下圆角变小、抬起回弹 ----
    // 用 Animatable<Float> 驱动（animateDpAsState 在本工程 compose 版本不可用）。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerAnim = remember { Animatable(CORNER_IDLE_VALUE) }
    LaunchedEffect(pressed) {
        cornerAnim.animateTo(
            targetValue = if (pressed) CORNER_PRESSED_VALUE else CORNER_IDLE_VALUE,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }
    val corner: Dp = cornerAnim.value.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(corner))
                .background(cs.primaryContainer)
                .clickable(
                    interactionSource = interaction,
                    indication = null, // 用 shape morph 取代默认 ripple，避免叠加
                ) {
                    tick()
                    showDialog = true
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧圆形图标舱（primary 高亮）
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(cs.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResourceCompat(R.drawable.refresh),
                    contentDescription = null,
                    tint = cs.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(Modifier.width(14.dp))

            // 标题
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = cs.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showDialog) {
        ResetConfirmDialog(
            onDismiss = { showDialog = false },
            onConfirm = {
                showDialog = false
                onConfirm()
            },
        )
    }
}

/** 二次确认对话框（复用 [NevisDialog] 外壳，主题 / density / 高度自适应一致）。 */
@Composable
private fun ResetConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    NevisDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.reset_launcher_anim_dialog_title),
        summary = stringResource(R.string.reset_launcher_anim_dialog_msg),
        negative = NevisDialogButton(stringResource(R.string.dialog_cancel), onDismiss),
        positive = NevisDialogButton(stringResource(R.string.dialog_confirm), onConfirm, recommended = true),
    )
}

/**
 * COUI 版「恢复默认设置」卡片：官方 Card（自带 ColorOS 按压反馈，无需 M3E 的 shape morph），
 * COUI 色板图标舱 + CouiText 标题；二次确认复用主题感知的 [NevisDialog]。
 * 与桌面过渡动画页其它 COUI 控件同款观感。
 */
@Composable
private fun ResetAnimSwitchCoui(
    title: String,
    onConfirm: () -> Unit,
    modifier: Modifier,
) {
    val cs = COUITheme.colorScheme
    val tick = Haptic.rememberTick()
    var showDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(
            color = cs.containerThemeHalftone,
            contentColor = cs.labelPrimary,
        ),
        onClick = {
            tick()
            showDialog = true
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧圆形图标舱（COUI 主题色高亮）
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(cs.primary),
                contentAlignment = Alignment.Center,
            ) {
                CouiIcon(
                    painter = painterResourceCompat(R.drawable.refresh),
                    contentDescription = null,
                    tint = cs.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(Modifier.width(14.dp))

            CouiText(
                title,
                style = COUITheme.textStyles.headlineXS,
                color = cs.labelPrimary,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showDialog) {
        ResetConfirmDialog(
            onDismiss = { showDialog = false },
            onConfirm = {
                showDialog = false
                onConfirm()
            },
        )
    }
}

private const val CORNER_IDLE_VALUE = 28f
private const val CORNER_PRESSED_VALUE = 12f

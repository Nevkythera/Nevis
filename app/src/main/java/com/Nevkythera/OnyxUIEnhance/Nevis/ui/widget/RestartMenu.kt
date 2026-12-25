package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.activity.compose.BackHandler
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialogButton
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalCouiOverlayBackdrop
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.couiDialogBackgroundColor
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.rememberCouiDialogBlur
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayListDialog
import io.github.suqi8.coui.kmp.layout.ListDialogItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.R

private const val ACTION_NONE = ""
private const val ACTION_HOT_RELOAD = "hot_reload"
private const val ACTION_RESTART_SCOPES = "restart_scopes"
private const val ACTION_REBOOT = "reboot"

/** 浮层进出场动画时长（毫秒）。 */
private const val OVERLAY_ANIM_MS = 200

/** 黑色遮罩的最大不透明度。 */
private const val SCRIM_ALPHA = 0.5f

/**
 * 重启菜单（页面内浮层）：全屏黑色遮罩 + 居中卡片，点击空白处关闭。
 *
 * ★ 照搬 CSE 的 `RestartOverlay`：**二级（选项）→ 三级（确认）用 `AnimatedContent`
 * 做连贯的交叉淡入淡出**，而不是像以前那样「点重启系统 → 弹出一个新的确认对话框」。
 * 确认文案与「取消 / 确定」按钮都落在**同一个卡片内部**，随菜单项一起淡入淡出，
 * 视觉上是一段连续的转场，不会突兀地多出一个独立窗口。
 *
 * 由宿主无条件组合并传入 [visible]：关闭时能播完整退出动画，且内部状态跨开关保留。
 *
 * @param pendingCount 待应用的改动数量（0 = 没有需要重载的改动，热重载 / 重启作用域
 *   两项置灰）。门控落地后这里传 pending 区里登记的作用域数量。
 * @param onHotReload 确认「热重载作用域」后的回调（门控落地：打开 PendingScopesActivity）。
 * @param onRestartScopes 确认「重启作用域」后的回调。
 * @param onReboot 确认「重启系统」后的回调（见 [rememberRebootRunner]）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestartMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    pendingCount: Int = 0,
    onHotReload: () -> Unit,
    onRestartScopes: () -> Unit,
    onReboot: () -> Unit,
) {
    // ★ 主题分流：COUI 不做自绘浮层，直接复用官方 OverlayListDialog（一级选项），
    //   点选后叠加一份新的官方 OverlayDialog（二次确认）。M3E 保留下方自绘浮层。
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiRestartMenu(
            visible = visible,
            onDismiss = onDismiss,
            pendingCount = pendingCount,
            onHotReload = onHotReload,
            onRestartScopes = onRestartScopes,
            onReboot = onReboot,
        )
        return
    }

    // 当前所处阶段：选动作（NONE）还是确认（某个具体动作）。
    var pending by remember { mutableStateOf(ACTION_NONE) }

    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = OVERLAY_ANIM_MS, easing = FastOutSlowInEasing),
        label = "restart_menu"
    )

    // 每次打开都回到「二级：选择重启对象」。
    LaunchedEffect(visible) { if (visible) pending = ACTION_NONE }

    // ★ 菜单内按下系统返回键 → 关闭菜单（而非退出 Activity）。
    BackHandler(enabled = visible) { onDismiss() }

    // 完全关闭（且动画归零）后不再渲染，避免全屏 Box 拦截触摸。
    if (!visible && progress == 0f) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = SCRIM_ALPHA * progress))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 手表屏：左右各留 10dp（常规屏 28dp），否则卡片只剩 149dp 宽。
                .padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = progress
                        val s = 0.85f + 0.15f * progress
                        scaleX = s
                        scaleY = s
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.restart_menu_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )

                    AnimatedContent(
                        targetState = pending,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(160)) togetherWith
                                fadeOut(animationSpec = tween(100))
                        },
                        label = "restart_stage"
                    ) { stage ->
                        if (stage == ACTION_NONE) {
                            // ── 二级：选择重启对象 ──
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val scopeActionsEnabled = pendingCount > 0
                                RestartMenuRow(
                                    iconRes = R.drawable.bolt,
                                    label = stringResource(R.string.hot_reload_scopes),
                                    enabled = scopeActionsEnabled,
                                    onClick = { pending = ACTION_HOT_RELOAD }
                                )
                                RestartMenuRow(
                                    iconRes = R.drawable.ic_restart_systemui,
                                    label = stringResource(R.string.restart_scopes),
                                    enabled = scopeActionsEnabled,
                                    onClick = { pending = ACTION_RESTART_SCOPES }
                                )
                                RestartMenuRow(
                                    iconRes = R.drawable.ic_restart_device,
                                    label = stringResource(R.string.restart_device),
                                    enabled = true,
                                    onClick = { pending = ACTION_REBOOT }
                                )
                                // ★ 菜单内「取消」按钮：点按退出菜单（不关闭 Activity）。
                                // 仅在主菜单阶段显示；进入确认阶段后由确认行自身的取消按钮接管。
                                FilledTonalButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.dialog_cancel))
                                }
                            }
                        } else {
                            // ── 三级：确认（连贯淡入，不再弹出独立对话框）──
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(
                                        when (stage) {
                                            ACTION_REBOOT -> R.string.reboot_confirm_message
                                            ACTION_HOT_RELOAD -> R.string.hot_reload_confirm_message
                                            else -> R.string.restart_scopes_confirm_message
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    FilledTonalButton(onClick = { pending = ACTION_NONE }) {
                                        Text(stringResource(R.string.dialog_cancel))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            pending = ACTION_NONE
                                            onDismiss()
                                            when (stage) {
                                                ACTION_REBOOT -> onReboot()
                                                ACTION_HOT_RELOAD -> onHotReload()
                                                else -> onRestartScopes()
                                            }
                                        }
                                    ) {
                                        Text(stringResource(R.string.dialog_confirm))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * COUI 主题重启菜单：不做任何自绘浮层，直接复用官方对话框。
 *
 * - **一级**：官方 [OverlayListDialog]，三个动作行（热重载 / 重启作用域 / 重启系统），
 *   启用态随 [pendingCount] 门控；底部官方「取消」按钮。
 * - **二次确认**：点选某动作后一级关闭，叠加一份新的官方对话框（[NevisDialog] 在 COUI 下
 *   就是 COUI 官方 OverlayDialog），显示该动作的确认文案 + 取消/确定。
 * - 两级对话框各自有官方进退场动画与返回键处理，无自绘 Surface / 遮罩 / AnimatedContent。
 */
@Composable
private fun CouiRestartMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    pendingCount: Int,
    onHotReload: () -> Unit,
    onRestartScopes: () -> Unit,
    onReboot: () -> Unit,
) {
    // 一级弹窗的显示态：宿主 visible 打开；点选动作或取消后置 false 触发官方退出动画。
    var listVisible by remember { mutableStateOf(false) }
    // 当前待确认的动作；ACTION_NONE = 无二次确认框。
    var pending by remember { mutableStateOf(ACTION_NONE) }

    val backdrop = LocalCouiOverlayBackdrop.current
    val hasBlur = backdrop != null

    // 宿主打开 → 重置为一级（每次打开都回到选动作阶段）。
    LaunchedEffect(visible) {
        if (visible) {
            pending = ACTION_NONE
            listVisible = true
        } else {
            listVisible = false
        }
    }

    val scopeActionsEnabled = pendingCount > 0
    val items = listOf(
        ListDialogItem(text = stringResource(R.string.hot_reload_scopes), enabled = scopeActionsEnabled),
        ListDialogItem(text = stringResource(R.string.restart_scopes), enabled = scopeActionsEnabled),
        ListDialogItem(text = stringResource(R.string.restart_device), enabled = true),
    )

    // ── 一级：官方列表对话框 ──
    OverlayListDialog(
        show = listVisible,
        items = items,
        onItemClick = { index ->
            // 点选动作：关闭一级，进入二次确认（叠加一份新的 dialog）。
            pending = when (index) {
                0 -> ACTION_HOT_RELOAD
                1 -> ACTION_RESTART_SCOPES
                else -> ACTION_REBOOT
            }
            listVisible = false
        },
        title = stringResource(R.string.restart_menu_title),
        negative = DialogButtonBarAction(text = stringResource(R.string.dialog_cancel)) {
            listVisible = false
        },
        backgroundColor = couiDialogBackgroundColor(hasBlur),
        backgroundModifier = rememberCouiDialogBlur(backdrop),
        materialStroke = hasBlur,
        onDismissRequest = { if (listVisible) listVisible = false },
        onDismissFinished = {
            // 一级退出动画结束：若没有进入二次确认阶段，则整菜单关闭。
            if (!listVisible && pending == ACTION_NONE) onDismiss()
        },
    )

    // ── 二次确认：叠加一份新的官方对话框 ──
    if (pending != ACTION_NONE) {
        val confirmMessage = stringResource(
            when (pending) {
                ACTION_REBOOT -> R.string.reboot_confirm_message
                ACTION_HOT_RELOAD -> R.string.hot_reload_confirm_message
                else -> R.string.restart_scopes_confirm_message
            }
        )
        val action = pending
        NevisDialog(
            onDismissRequest = {
                pending = ACTION_NONE
                onDismiss()
            },
            title = stringResource(R.string.restart_menu_title),
            summary = confirmMessage,
            negative = NevisDialogButton(
                text = stringResource(R.string.dialog_cancel),
                onClick = {
                    pending = ACTION_NONE
                    onDismiss()
                },
            ),
            positive = NevisDialogButton(
                text = stringResource(R.string.dialog_confirm),
                recommended = true,
                onClick = {
                    pending = ACTION_NONE
                    onDismiss()
                    when (action) {
                        ACTION_REBOOT -> onReboot()
                        ACTION_HOT_RELOAD -> onHotReload()
                        else -> onRestartScopes()
                    }
                },
            ),
        )
    }
}

@Composable
private fun RestartMenuRow(
    iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = if (enabled) onClick else ({ }),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            // 去掉说明文字后行变矮，纵向补到 14dp 保证触摸区（手表屏）。
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResourceCompat(iconRes),
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
            Spacer(Modifier.width(14.dp))
            // 只显示标题，不再带说明文字（手表屏空间紧张，菜单项语义自解释）。
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.FloatingActionButton as CouiFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialogButton
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 编辑态操作集合：由页面把「应用 / 撤销更改」两个动作交给 [NevisPage]，
 * NevisPage 在返回顶部 FAB 左侧统一渲染（有未应用改动即显示）。
 *
 * @param onApply 应用草稿：把草稿值直写偏好、立即生效。
 * @param onRevert 撤销更改：丢弃草稿，恢复为已应用值。
 * @param dirty 当前是否有未应用的草稿改动；设置一有更改即为 true，两个 FAB 随即显示。
 */
data class EditActions(
    val onApply: () -> Unit,
    val onRevert: () -> Unit,
    val dirty: Boolean,
)

/** 待二次确认的编辑动作。 */
private enum class PendingEdit { APPLY, REVERT }

/**
 * 「应用 / 撤销更改」两个 FAB —— 供带草稿配置的功能页复用（当前用于两个动画页，
 * 未来其它「编辑草稿 + 应用」页面可直接接入）。
 *
 * 布局：本函数在 [NevisPage] 的右下角 Box 内渲染，每个 FAB 独立 `align(BottomEnd)`
 * 后再用 [applyOffsetX] / [revertOffsetX] 平移到自己的稳定槽位。
 *
 * 槽位（从右到左）：应用 → 撤销更改 →（NevisPage 随后渲染的）返回顶部由调用方 offset 让位。
 * 显隐由 [appearProgress]（0f→1f）驱动：设置一有更改即显示，撤销/应用后自动隐藏。
 *
 * ★★ 动画一致性：两个 FAB **常驻组合**，alpha/scale 直接绑定 [appearProgress]，而该进度
 *   与返回顶部 FAB、让位 offset 由 NevisPage 在**同一帧**用相同 200ms FastOutSlowIn 驱动。
 *   彻底不用 AnimatedVisibility（其 content 组合/反组合与 offset 动画错帧，是「逐层出现」
 *   和「动画丢失」的根因）。绘制层读 State → 每帧只重绘不重组，动画不被打断。
 *   缩放锚点锁定 FAB 自身几何中心 [TransformOrigin.Center]。
 *
 * ★ 点击任一 FAB 不再立即执行，而是先弹二次确认对话框，确认后才回调对应 action。
 */
@Composable
fun BoxScope.EditActionFabs(
    actions: EditActions,
    revertOffsetX: State<Dp>,
    applyOffsetX: State<Dp>,
    /** 显隐进度 0f→1f：由 NevisPage 用 animateFloatAsState 驱动，与返回顶部 FAB 同帧同规格。 */
    appearProgress: State<Float>,
) {
    // ★★ 彻底放弃 AnimatedVisibility：它的 enter/exit 有独立的组合/反组合生命周期，
    //    content 首次组合与 offset 让位动画（animateDpAsState）不在同一帧启动 —— 这正是
    //    「多个 FAB 从右到左逐层出现」「返回顶部显示时编辑 FAB 丢失缩放淡入淡出」的根因。
    //    改为两个 FAB 常驻组合，alpha/scale 直接读 appearProgress.value（与让位 offset
    //    同帧、同 200ms FastOutSlowIn），在绘制层读取 State → 每帧只重绘不重组，
    //    动画全程不被打断，且三个 FAB 严格同时显示 / 同时缩小淡出。

    // ★ 二次确认：点击只记录待执行动作，确认后才真正 apply / revert。
    var pending by remember { mutableStateOf<PendingEdit?>(null) }

    // ★ COUI：两个 FAB 走官方实现，与 NevisPage 的返回顶部 / 停止 FAB 完全同款。
    //   - 官方 FAB 的 clickable 保点击有效、couiTouchMotion 保橡皮筋跟手，切勿再用
    //     自定义 pointerInput 包装（CouiFabWithBoundsClick 从实现起就是坏的，已删除）。
    //   - material=false + shadowElevation=0：Nevis 未提供 LocalMaterialBackdrop，且
    //     Android 11 无 runtime shader，官方材质层 / Oplus 阴影会绘制异常导致 FAB 不可见；
    //     关掉特效后退化为官方形状 + 官方色板的纯绘制，稳定可见。
    val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI

    // 撤销更改（应用左侧）：与 AppTopBar 重启菜单同款图标（refresh）。
    //   alpha/scale 直接绑定 appearProgress：p=0 完全透明且缩为 0（隐藏），p=1 正常。
    val revertModifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 16.dp, bottom = 16.dp)
        .graphicsLayer {
            val p = appearProgress.value
            alpha = p
            scaleX = p
            scaleY = p
            transformOrigin = TransformOrigin.Center
            translationX = revertOffsetX.value.toPx()
        }
    if (isCoui) {
        CouiFloatingActionButton(
            modifier = revertModifier,
            onClick = { pending = PendingEdit.REVERT },
            // ★★★ 显隐/命中交给官方 visible：dirty=false 时 interactive=false 且动画结束后
            //   真正退出组合、不参与命中；不再靠外部 alpha/scale 常驻组合（那会让隐藏态 FAB
            //   盖住同槽位下层 FAB 抢点击/拖拽）。enabled 恒 true：取色稳定、pointerInput 不 dispose。
            visible = actions.dirty,
            enabled = true,
            containerColor = COUITheme.colorScheme.primary,
            contentColor = COUITheme.colorScheme.onPrimary,
            material = false,
            shadowElevation = 0.dp,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.refresh),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                // ★ COUI FAB 提供的是 COUI 的 LocalContentColor，M3 的 Icon 读的是 M3 的
                //   LocalContentColor，两者不互通 → 必须显式 tint 才能与 contentColor 统一。
                tint = COUITheme.colorScheme.onPrimary,
            )
        }
    } else {
        FloatingActionButton(
            modifier = revertModifier,
            onClick = { pending = PendingEdit.REVERT },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.refresh),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }

    // 应用（✓）：主强调色。
    val applyModifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 16.dp, bottom = 16.dp)
        .graphicsLayer {
            val p = appearProgress.value
            alpha = p
            scaleX = p
            scaleY = p
            transformOrigin = TransformOrigin.Center
            translationX = applyOffsetX.value.toPx()
        }
    if (isCoui) {
        CouiFloatingActionButton(
            modifier = applyModifier,
            onClick = { pending = PendingEdit.APPLY },
            // ★★★ 同撤销 FAB：visible 控制显隐/命中，enabled 恒 true 保取色与拖拽稳定。
            visible = actions.dirty,
            enabled = true,
            containerColor = COUITheme.colorScheme.primary,
            contentColor = COUITheme.colorScheme.onPrimary,
            material = false,
            shadowElevation = 0.dp,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.check),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                // ★ 显式 tint 统一到 COUI contentColor（跨 LocalContentColor 体系）。
                tint = COUITheme.colorScheme.onPrimary,
            )
        }
    } else {
        FloatingActionButton(
            modifier = applyModifier,
            onClick = { pending = PendingEdit.APPLY },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.check),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }

    // 二次确认对话框：确认后执行对应动作并关闭，取消仅关闭。
    val action = pending
    if (action != null) {
        EditConfirmDialog(
            isApply = action == PendingEdit.APPLY,
            onDismiss = { pending = null },
            onConfirm = {
                when (action) {
                    PendingEdit.APPLY -> actions.onApply()
                    PendingEdit.REVERT -> actions.onRevert()
                }
                pending = null
            },
        )
    }
}

/** 编辑 FAB 二次确认对话框（复用 [NevisDialog] 外壳，主题 / density / 高度自适应一致）。 */
@Composable
private fun EditConfirmDialog(
    isApply: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    NevisDialog(
        onDismissRequest = onDismiss,
        title = stringResource(
            if (isApply) R.string.edit_fab_apply_title else R.string.edit_fab_revert_title
        ),
        summary = stringResource(
            if (isApply) R.string.edit_fab_apply_msg else R.string.edit_fab_revert_msg
        ),
        negative = NevisDialogButton(stringResource(R.string.dialog_cancel), onDismiss),
        positive = NevisDialogButton(stringResource(R.string.dialog_confirm), onConfirm, recommended = true),
    )
}

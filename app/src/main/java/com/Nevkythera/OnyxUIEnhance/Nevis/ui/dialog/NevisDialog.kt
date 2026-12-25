package com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalCouiOverlayBackdrop
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.couiDialogBackgroundColor
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.rememberCouiDialogBlur
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog

/**
 * 主题无关的对话框按钮描述。
 *
 * [recommended] 在 COUI 下会被提升为官方「主色实心胶囊」推荐按钮（每个对话框至多一个）；
 * 在 M3E 下用主题 primary 着色。[neutral] 槽位按官方语义用于危险操作，两套主题都用 error 色。
 */
data class NevisDialogButton(
    val text: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val recommended: Boolean = false,
)

/**
 * 对话框外壳 —— 全 App 对话框统一入口，按当前主题分流到两套**原生**实现。
 *
 * ## COUI（官方 OverlayDialog）
 *
 * 直接把 [title] / [summary] / 三个按钮槽位交给 COUI 官方 [OverlayDialog]，视觉 100% 由官方
 * `DialogContentLayout` 负责：45dp squircle 圆角、`surface` 底色 + COUI 17 材质模糊 + 描边、
 * 官方标题/说明排版、官方 `DialogButtonBar` 胶囊按钮（横向/竖向自适应）、官方进退场弹簧和遮罩。
 * [content]（自定义控件，如输入框 / 滑块）放进官方 `customContent` 槽位，随面板限高滚动，
 * 按钮栏始终可见。**不再自绘 `Surface`** —— 这是之前"官方外壳套 M3 内瓤、看起来四不像"的根因。
 *
 * ## M3E（Material 3）
 *
 * 独立 window `Dialog` + 手动透传 density / colorScheme / typography / shapes（显示大小、深浅色、
 * 莫奈取色全部生效）+ 屏幕高度 86% 限高；`Surface(24dp, surfaceContainerHigh)` + M3 标题/说明/
 * `TextButton`，与改造前视觉一致。[content] 放进带 `weight` 的滚动区，按钮栏固定在底部。
 *
 * 两种主题下 density / 主题都正确继承或透传；Android 11 无 runtime shader 时 COUI backdrop 为
 * null → 材质模糊降级为官方不透明实色，安全。
 */
@Composable
fun NevisDialog(
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    positive: NevisDialogButton? = null,
    negative: NevisDialogButton? = null,
    neutral: NevisDialogButton? = null,
    content: (@Composable () -> Unit)? = null,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiNevisDialog(
            onDismissRequest = onDismissRequest,
            title = title,
            summary = summary,
            positive = positive,
            negative = negative,
            neutral = neutral,
            content = content,
        )
    } else {
        M3NevisDialog(
            onDismissRequest = onDismissRequest,
            title = title,
            summary = summary,
            positive = positive,
            negative = negative,
            neutral = neutral,
            content = content,
        )
    }
}

/** COUI：完全交给官方 OverlayDialog。 */
@Composable
private fun CouiNevisDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    summary: String?,
    positive: NevisDialogButton?,
    negative: NevisDialogButton?,
    neutral: NevisDialogButton?,
    content: (@Composable () -> Unit)?,
) {
    val backdrop = LocalCouiOverlayBackdrop.current
    val hasBlur = backdrop != null
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)

    // 两阶段关闭：任何关闭动作（点遮罩 / 返回 / 点按钮）都先置 visible=false 触发 COUI
    // 官方退出动画，等 onDismissFinished 回调后再执行调用方的 onClick / onDismissRequest。
    // 之前按钮 onClick 直接透传，调用方在 onClick 里把对话框移出组合 → 动画没机会播。
    var visible by remember { mutableStateOf(true) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requestDismiss(action: () -> Unit) {
        if (visible) {
            pendingAction = action
            visible = false
        }
    }

    OverlayDialog(
        show = visible,
        title = title,
        summary = summary,
        backgroundColor = couiDialogBackgroundColor(hasBlur),
        backgroundModifier = rememberCouiDialogBlur(backdrop),
        materialStroke = hasBlur,
        // 点遮罩 / 返回键：把 onDismissRequest 作为待执行动作，同样先播退出动画。
        onDismissRequest = { requestDismiss { currentOnDismiss() } },
        onDismissFinished = {
            if (!visible) {
                val action = pendingAction
                pendingAction = null
                action?.invoke()
            }
        },
        customContent = content?.let { c -> { Box(modifier = Modifier.fillMaxWidth()) { c() } } },
        content = {
            // 官方按钮栏：recommended 提升为主色实心胶囊，颜色/材质/圆角全由 COUI 负责。
            // 按钮 onClick 不直接执行，而是先请求退出动画，动画结束后再执行。
            DialogButtonBar(
                negative = negative?.toCouiAction(::requestDismiss),
                positive = positive?.toCouiAction(::requestDismiss),
                neutral = neutral?.toCouiAction(::requestDismiss),
            )
        },
    )
}

private fun NevisDialogButton.toCouiAction(
    requestDismiss: (() -> Unit) -> Unit,
): DialogButtonBarAction = DialogButtonBarAction(
    text = text,
    enabled = enabled,
    recommended = recommended,
    onClick = { requestDismiss(onClick) },
)

/** M3E：独立 window + density / 主题透传 + 86% 限高，M3 原生外观。 */
@Composable
private fun M3NevisDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    summary: String?,
    positive: NevisDialogButton?,
    negative: NevisDialogButton?,
    neutral: NevisDialogButton?,
    content: (@Composable () -> Unit)?,
) {
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides density) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = typography,
                shapes = shapes,
            ) {
                val screenHeightDp = LocalConfiguration.current.screenHeightDp
                val maxHeight = (screenHeightDp * MAX_HEIGHT_RATIO).dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxHeight),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                        color = colorScheme.surfaceContainerHigh,
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                            if (title != null) {
                                Text(
                                    text = title,
                                    style = typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface,
                                )
                            }
                            if (summary != null) {
                                Text(
                                    text = summary,
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            if (content != null) {
                                Box(modifier = Modifier.weight(1f, fill = false)) { content() }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                if (neutral != null) {
                                    TextButton(onClick = neutral.onClick, enabled = neutral.enabled) {
                                        Text(neutral.text, color = colorScheme.error)
                                    }
                                }
                                if (negative != null) {
                                    TextButton(onClick = negative.onClick, enabled = negative.enabled) {
                                        Text(negative.text)
                                    }
                                }
                                if (positive != null) {
                                    TextButton(onClick = positive.onClick, enabled = positive.enabled) {
                                        Text(
                                            positive.text,
                                            color = if (positive.recommended) colorScheme.primary else Color.Unspecified,
                                        )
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

/** 对话框高度上限占屏幕高度的比例（仅 M3E 分支使用；COUI 由 OverlayDialog 内部限高）。 */
private const val MAX_HEIGHT_RATIO = 0.86f

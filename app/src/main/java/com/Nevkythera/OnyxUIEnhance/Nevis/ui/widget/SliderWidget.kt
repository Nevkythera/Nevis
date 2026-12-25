package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialogButton
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.ValueIndicator
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Slider as CouiSlider
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.clipWithShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.pressRadiusPulseTrigger
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.rememberPressRadiusPulse
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat

/**
 * 带滑条的设置项（如「显示大小」）。
 *
 * ## 为什么不用 m3e 的 `BaseWidget`
 *
 * `BaseWidget` 是**单行 Row**（图标 / 标题 / 右侧附件），没有"标题下方独占整行"
 * 的槽位 —— 而滑条必须横跨整卡宽度才好拖动，塞进 trailing 会被挤成一条窄轨。
 * 所以这里自己搭卡片外壳，但**逐项沿用** BaseWidget 的排版常量，保证与同列的
 * 开关 / 选项卡片视觉一致：
 *
 *  - 底色 `surfaceBright`、圆角取外层下发的连接圆角（[rememberPressRadiusPulse] 提供按下脉冲）；
 *  - 内容四周 16.dp，图标 24.dp，图标色 `onSurfaceVariant`；
 *  - 标题 `titleMedium`、说明 `bodyMedium`（说明色 = 内容色 70% 透明）；
 *  - 未启用时整卡 alpha 0.38（与 `BaseWidget` 的 disabled 表现一致）。
 *
 * ## 数值指示（参照 CSE `SliderWidget`）
 *
 * 数值放在标题行右端的 [ValueIndicator] 小胶囊里（`primaryContainer` 淡色圆角底），
 * 而不是裸 [Text]：既明确"这是一个值"，也避免长数值把标题挤到换行。
 * 点击胶囊弹出 [ValueInputDialog]，可直接键入精确数值 —— 与 CSE 的
 * `valueEditable` / `ValueInputDialog` 同口径；Nevis 侧对话框改用 [NevisDialog]，
 * 以继承模块自身的主题与 density（不直接用 `AlertDialog`）。
 */
@Composable
fun SliderWidget(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    /** 当前值的展示文案（如 "100%"）。 */
    valueText: String,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    description: String? = null,
    /**
     * 松手（拖拽结束）时回调 —— **真正落盘/生效的时机**。
     *
     * ★ 显示大小这类"改一下就要整屏重新排版"的配置必须只在松手时提交：
     *   拖动过程中每帧提交会让整棵 Compose 树按新 density 重新测量排版，
     *   在手表这类小屏低性能设备上直接卡成幻灯片。
     */
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    /** 点数值胶囊是否弹出精确输入对话框（默认开，与 CSE 一致）。 */
    valueEditable: Boolean = true,
    /**
     * 输入框在「显示值」空间工作：把 raw 换算成显示值作为初始值 / 输入范围，
     * 回写时再换算回 raw。用于「最左=跟随系统」的滑块——其显示值比 raw 小 1
     * （如 0~151 → 0~150px），否则在输入框键入 75 实际会变成 74。
     * 默认恒等映射（显示值即 raw），不影响其它滑块。
     */
    rawToDisplay: (Float) -> Float = { it },
    displayToRaw: (Float) -> Float = { it },
    containerColor: Color = MaterialTheme.colorScheme.surfaceBright,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val alpha = if (enabled) 1f else 0.38f
    val iconSize = 24.dp
    // 按下圆角脉冲：与首页 BaseWidget 同款（连接圆角 → 16dp → 回落），走 Canvas 裁剪。
    val pressPulse = rememberPressRadiusPulse()
    var showInput by remember { mutableStateOf(false) }

    if (showInput) {
        // 输入框统一在「显示值」空间工作：范围与初始值都经 rawToDisplay 转换，
        // 确认时再经 displayToRaw 换算回滑块 raw 值回写。
        val displayRange =
            rawToDisplay(valueRange.start)..rawToDisplay(valueRange.endInclusive)
        ValueInputDialog(
            title = title,
            initial = rawToDisplay(value),
            range = displayRange,
            onDismiss = { showInput = false },
            onConfirm = { display ->
                val clamped = display.coerceIn(displayRange.start, displayRange.endInclusive)
                onValueChange(displayToRaw(clamped))
                // 精确输入等价于「拖动结束」：必须补发松手回调，否则那些只在
                // onValueChangeFinished 里落盘的配置不会生效。
                onValueChangeFinished?.invoke()
                showInput = false
            },
        )
    }

    // ── COUI 17 分支（对齐 CSE）：裸 BasicComponent + COUI Slider ──
    // 作为同一个 CardListGroup item 的两行直接铺在外层卡片内，圆角/分割线/按下反馈由外层统一提供；
    // 数值指示器并入标题行右端，点击弹 Nevis 的 ValueInputDialog（保留 raw/display 映射）。
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        Column {
            BasicComponent(
                modifier = modifier,
                title = title,
                summary = description,
                enabled = enabled,
                endActions = {
                    CouiText(
                        text = valueText,
                        color = COUITheme.colorScheme.labelSecondary.copy(alpha = alpha),
                        style = COUITheme.textStyles.bodyS,
                    )
                },
                onClick = if (valueEditable) { { showInput = true } } else null,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            ) {
                CouiSlider(
                    value = value,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    valueRange = valueRange,
                    steps = 0,
                    enabled = enabled,
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // ★ 与 BaseWidget/SwitchWidget 统一「Canvas 绘制阶段裁剪」（clipWithShape），
            //   不再用 Modifier.clip 的 RenderNode 裁剪。同一连接式列表组里开关卡与滑条卡
            //   若混用两种裁剪引擎，Android 11 上连接处（首/末 16dp、相邻 5dp）圆角会被
            //   渲染成不同形状 —— 即"相邻卡片之间圆角不正常 / 静态连接处形状不对"。
            //   统一为 Canvas clipPath 后，全组圆角口径一致，水波纹/背景同样被裁切。
            .clipWithShape(pressPulse.shape)
            .pressRadiusPulseTrigger(pressPulse)
            .background(containerColor)
            // 卡片不套 clickable：滑条要独占拖动手势，避免与整行点击打架。
            // 内边距与 BaseWidget 的紧凑口径一致（手表屏：横向 14dp / 纵向 10dp）。
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null) {
                Box(modifier = Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResourceCompat(id = iconRes),
                        contentDescription = null,
                        modifier = Modifier.alpha(alpha),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f).alpha(alpha)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = contentColor)
                if (description != null) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.7f),
                    )
                }
            }

            ValueIndicator(
                text = valueText,
                enabled = enabled,
                // 英文「Follow\nsystem」主动换行，胶囊要允许两行，否则会被截成「Follow」。
                maxLines = 2,
                onClick = if (valueEditable) { { showInput = true } } else null,
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .alpha(alpha),
            enabled = enabled,
            valueRange = valueRange,
            // ★ 无极滑轨：steps = 0 → 不画刻度定位点，可连续拖动。
            //   "每次移动仍是 1%" 由调用方在 [onValueChange] 里量化到 0.01 实现，
            //   与滑轨是否显示刻度点是两件事（刻度点只是视觉吸附提示）。
            steps = 0,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
        )
    }
}

/**
 * 点击数值胶囊后的精确输入框（与 CSE `ValueInputDialog` 同口径）。
 *
 * 支持负号与小数；超出范围会被夹回。用 [NevisDialog] 而非 `AlertDialog`，
 * 保证与模块内其它对话框共享主题 / density / 圆角语言。
 */
@Composable
private fun ValueInputDialog(
    title: String,
    initial: Float,
    range: ClosedFloatingPointRange<Float>,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) {
    var text by remember { mutableStateOf(formatNumber(initial)) }

    NevisDialog(
        onDismissRequest = onDismiss,
        title = title,
        negative = NevisDialogButton(stringResource(R.string.dialog_cancel), onDismiss),
        positive = NevisDialogButton(
            stringResource(R.string.dialog_confirm),
            { text.trim().toFloatOrNull()?.let(onConfirm) },
            recommended = true,
        ),
    ) {
        NevisDialogTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            label = stringResource(R.string.value_input_hint),
            // 允许负值（如位移）时用文本键盘（数字键盘没有负号）；否则用小数数字键盘。
            keyboardType = if (range.start < 0f) KeyboardType.Text else KeyboardType.Decimal,
        )
    }
}

/** 整数值显示成整数，非整数保留必要的小数位。 */
private fun formatNumber(v: Float): String =
    if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()

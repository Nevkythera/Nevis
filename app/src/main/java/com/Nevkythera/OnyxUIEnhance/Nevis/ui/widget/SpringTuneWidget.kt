package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.ValueIndicator
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.clipWithShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.pressRadiusPulseTrigger
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.rememberPressRadiusPulse
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.SpringCurve

/**
 * 弹簧「刚度 + 阻尼」双滑块卡（启动 / 退出动画 X/Y/缩放各一张）。
 *
 * 三条弹簧各自独立：拖动某张卡的刚度/阻尼只改写对应那条弹簧的物理参数，不影响其它两条。
 * 数值语义（整数存储，-1 = 跟随系统，零 hook 开销）：
 * - **刚度**：`1f ~ 2000f`，直接作为 Android 弹簧的 `stiffness` 物理值，显示带 `f`；
 * - **阻尼**：`1% ~ 250%`，物理阻尼比 = 输入 ÷ 100（0.01~2.5），显示带 `%`。
 *
 * 全部控件取莫奈 `primary` / `onSurface` 系列角色，深浅色自动适配。
 */
@Composable
fun SpringTuneWidget(
    title: String,
    description: String?,
    stiffness: Int,
    damping: Int,
    onStiffnessChange: (Int) -> Unit,
    onDampingChange: (Int) -> Unit,
    stiffnessLabel: String,
    dampingLabel: String,
    followSystem: String,
    modifier: Modifier = Modifier,
    /** 卡片底部可选追加内容（如实验性子开关）；仅传入时在阻尼滑块下方渲染。 */
    footer: (@Composable () -> Unit)? = null,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val thumb = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.secondaryContainer
    // 按下圆角脉冲：与首页 BaseWidget 同款，走 Canvas 裁剪 + 不消费事件的按下触发。
    val pressPulse = rememberPressRadiusPulse()

    val stiffRange = stringResource(R.string.spring_stiffness_range)
    val dampRange = stringResource(R.string.spring_damping_range)

    val stiffText = if (stiffness < 0) followSystem else "${stiffness}f"
    val dampText = if (damping < 0) followSystem else "$damping%"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clipWithShape(pressPulse.shape)
            .pressRadiusPulseTrigger(pressPulse)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = onSurface)
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
        }

        Spacer(Modifier.height(10.dp))
        SpringSliderRow(
            label = stiffnessLabel,
            valueText = stiffText,
            value = stiffness,
            valueMax = SpringCurve.MAX_STIFFNESS,
            rangeHint = stiffRange,
            thumb = thumb,
            track = track,
            followSystem = followSystem,
            onChange = onStiffnessChange,
        )

        Spacer(Modifier.height(12.dp))
        SpringSliderRow(
            label = dampingLabel,
            valueText = dampText,
            value = damping,
            valueMax = 250,
            rangeHint = dampRange,
            thumb = thumb,
            track = track,
            followSystem = followSystem,
            onChange = onDampingChange,
        )
        if (footer != null) {
            Spacer(Modifier.height(10.dp))
            footer()
        }
    }
}

@Composable
private fun SpringSliderRow(
    label: String,
    valueText: String,
    value: Int,
    valueMax: Int,
    rangeHint: String,
    thumb: androidx.compose.ui.graphics.Color,
    track: androidx.compose.ui.graphics.Color,
    followSystem: String,
    onChange: (Int) -> Unit,
) {
    var showInput by remember { mutableStateOf(false) }
    if (showInput) {
        SpringNumberDialog(
            title = label,
            initial = value,
            valueMax = valueMax,
            rangeHint = rangeHint,
            followSystem = followSystem,
            onDismiss = { showInput = false },
            onConfirm = { v ->
                onChange(v)
                showInput = false
            },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        ValueIndicator(text = valueText, enabled = true, maxLines = 2, onClick = { showInput = true })
    }
    // -1 = 跟随系统（滑轨最左），1..valueMax = 有效物理值。0 视作跟随，避免出现非法中间值。
    Slider(
        value = value.coerceIn(-1, valueMax).toFloat(),
        onValueChange = { raw ->
            val iv = raw.toInt()
            onChange(if (iv <= 0) -1 else iv.coerceAtMost(valueMax))
        },
        valueRange = -1f..valueMax.toFloat(),
        steps = 0,
        colors = SliderDefaults.colors(
            thumbColor = thumb,
            activeTrackColor = thumb,
            inactiveTrackColor = track,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SpringNumberDialog(
    title: String,
    initial: Int,
    valueMax: Int,
    rangeHint: String,
    followSystem: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember { mutableStateOf(if (initial < 0) "" else initial.toString()) }
    NevisDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("$rangeHint · ${followSystem}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = {
                        val parsed = text.trim().toIntOrNull()
                        // 留空或非正数 → -1 跟随系统；否则钳制到 [1, valueMax]。
                        val value = if (parsed == null || parsed <= 0) -1 else parsed.coerceAtMost(valueMax)
                        onConfirm(value)
                    }) {
                        Text(stringResource(R.string.dialog_confirm), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}


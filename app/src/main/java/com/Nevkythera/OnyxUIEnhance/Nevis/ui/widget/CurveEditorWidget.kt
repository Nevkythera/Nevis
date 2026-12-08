package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.EasingCurve
import kotlin.math.roundToInt

/** 动画时长上限（ms）：1~2000；min=-1 时附带「跟随系统」档（桌面动画专用）。与 ConfigStore、hook、文案保持一致。 */
private const val CURVE_MAX_DURATION = 2000

/**
 * 可视化「贝塞尔曲线」编辑卡片（启动动画 X/Y/缩放各一张）。
 *
 * 三次贝塞尔 P0=(0,0) P1=(x1,y1) P2=(x2,y2) P3=(1,1)，四个维度都可调：
 *  - **x1/x2（横向位置）**：缓动的时间分布 / 速度感；
 *  - **y1/y2（初/末曲度）**：缓动的数值分布。
 * 全部锁在 [0,1]，曲线数学上恒单调、终值 (1,1)、无过冲无回弹（见 [EasingCurve]）。
 *
 * ## 拖拽 vs 外层滚动（271）
 * 用 `awaitEachGesture` 做**按需拦截**：手指按下时先做命中测试——
 *  - 命中圆点：`consume()` 后续所有移动事件，进入拖拽循环，外层 `verticalScroll` 收不到滚动；
 *  - 未命中（点在曲线图背景）：立即返回、**一个事件都不消费**，外层列表照常滚动。
 *
 * ## 卡片内容（272）
 * 卡片内**仅保留时长滑块**（速度调节），且用模块「一般滑块写法」（[CurveSliderRow]）：
 * label + 右上角 `ValueIndicator` 高亮数值（点击弹独立输入 dialog）+ 实时 Slider。
 * 初/末曲度、控制点 X 均移到右上角「详细调节」对话框。
 *
 * 详情对话框内 5 项滑块同样用一般写法，取消/确认固定在底部（内层滚动区加 weight）。
 * 所有滑块 thumb 统一莫奈主强调色 `primary`；圆点同色，随深浅主题变化。
 */
@Composable
fun CurveEditorWidget(
    title: String,
    description: String?,
    start: Int,
    end: Int,
    x1: Int,
    x2: Int,
    duration: Int,
    onStartChange: (Int) -> Unit,
    onEndChange: (Int) -> Unit,
    onX1Change: (Int) -> Unit,
    onX2Change: (Int) -> Unit,
    onDurationChange: (Int) -> Unit,
    startLabel: String,
    endLabel: String,
    x1Label: String,
    x2Label: String,
    durationLabel: String,
    followSystem: String,
    /** 时长是否允许「跟随系统」档（-1）。桌面动画保留；跨 Activity 动画传 false 强制 1~2000ms。 */
    durationFollowEnabled: Boolean = true,
    /** 速率模式（精细调节专用）：滑块解释为 1~100 的「占满总时长比例」，显示 x 倍率。 */
    durationIsRate: Boolean = false,
    /** 覆盖时长/速率滑块的显示文本（速率模式传 "%.2fx"）。 */
    durationValueText: ((Int) -> String)? = null,
    /** 覆盖时长/速率滑块的取值范围提示。 */
    durationRangeHint: String? = null,
    modifier: Modifier = Modifier,
) {
    val curveColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val refColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    // 圆点用莫奈主强调色（随主题变化，不加描边）
    val handleColor = MaterialTheme.colorScheme.primary
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.secondaryContainer
    val durationRange = durationRangeHint ?: stringResource(
        if (durationFollowEnabled) R.string.curve_duration_range else R.string.curve_duration_range_fixed
    )
    // 速率模式：滑块 1~100（0.01x~1.00x），无「跟随系统」档、无超时警告。
    val sliderMin = if (durationIsRate || !durationFollowEnabled) 1 else -1
    val sliderMax = if (durationIsRate) 100 else CURVE_MAX_DURATION
    fun durationText(v: Int): String = durationValueText?.invoke(v)
        ?: if (durationFollowEnabled && !durationIsRate && v < 0) followSystem else "$v ms"

    var showDetail by remember { mutableStateOf(false) }
    // 按下圆角脉冲：与首页 BaseWidget 同款，走 Canvas 裁剪 + 不消费事件的按下触发。
    val pressPulse = rememberPressRadiusPulse()

    // 拖拽期持有当前控制点值：pointerInput 用 Unit 作 key（避免值变化导致手势中断），
    // 每次组合把最新值写入 holder，按下时从 holder 读取做命中测试。
    val dragState = remember { CurveDragState() }
    dragState.x1 = x1; dragState.x2 = x2; dragState.start = start; dragState.end = end

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clipWithShape(pressPulse.shape)
            .pressRadiusPulseTrigger(pressPulse)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        // ---- 标题行 ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (description != null) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                }
            }
            ValueIndicator(
                text = stringResource(R.string.curve_tune),
                enabled = true,
                maxLines = 2,
                onClick = { showDetail = true },
            )
        }

        Spacer(Modifier.height(10.dp))

        // ---- 曲线预览（可拖拽圆点；未命中圆点时背景滑动放行外层滚动）----
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pad = 14.dp.toPx()
                        val w = size.width - pad * 2
                        val h = size.height - pad * 2
                        if (w <= 0f || h <= 0f) return@awaitEachGesture
                        val s = if (dragState.start < 0) EasingCurve.DEFAULT_START else dragState.start
                        val e = if (dragState.end < 0) EasingCurve.DEFAULT_END else dragState.end
                        val px1 = if (dragState.x1 < 0) EasingCurve.DEFAULT_X1 / 100f else dragState.x1 / 100f
                        val px2 = if (dragState.x2 < 0) EasingCurve.DEFAULT_X2 / 100f else dragState.x2 / 100f
                        val h1 = Offset(pad + px1 * w, pad + (1f - s / 100f) * h)
                        val h2 = Offset(pad + px2 * w, pad + (1f - e / 100f) * h)
                        val hitRadius = 18.dp.toPx()
                        val picked = when {
                            (down.position - h1).getDistance() <= hitRadius -> 1
                            (down.position - h2).getDistance() <= hitRadius -> 2
                            else -> 0
                        }
                        // 未命中圆点：不消费任何事件 → 外层 verticalScroll 正常滚动
                        if (picked == 0) return@awaitEachGesture

                        // 命中圆点：消费 down 并进入拖拽循环，阻止外层滚动
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val nx = (((change.position.x - pad) / w).coerceIn(0f, 1f) * 100f).roundToInt()
                            val ny = ((1f - ((change.position.y - pad) / h).coerceIn(0f, 1f)) * 100f).roundToInt()
                            if (picked == 1) {
                                if (nx != dragState.x1) onX1Change(nx)
                                if (ny != dragState.start) onStartChange(ny)
                            } else {
                                if (nx != dragState.x2) onX2Change(nx)
                                if (ny != dragState.end) onEndChange(ny)
                            }
                        }
                    }
                }
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .clip(MaterialTheme.shapes.small),
        ) {
            val pad = 14.dp.toPx()
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            if (w <= 0f || h <= 0f) return@Canvas
            fun xOf(t: Float) = pad + t * w
            fun yOf(v: Float) = pad + (1f - v) * h

            // 网格（四等分）
            for (i in 0..4) {
                val f = i / 4f
                drawLine(gridColor, Offset(xOf(f), pad), Offset(xOf(f), pad + h), strokeWidth = 1f)
                drawLine(gridColor, Offset(pad, yOf(f)), Offset(pad + w, yOf(f)), strokeWidth = 1f)
            }
            // 线性参考对角线（虚线）
            drawLine(
                refColor,
                Offset(xOf(0f), yOf(0f)),
                Offset(xOf(1f), yOf(1f)),
                strokeWidth = 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )

            val s = if (start < 0) EasingCurve.DEFAULT_START else start
            val e = if (end < 0) EasingCurve.DEFAULT_END else end
            val px1 = if (x1 < 0) EasingCurve.DEFAULT_X1 / 100f else EasingCurve.controlX1(x1)
            val px2 = if (x2 < 0) EasingCurve.DEFAULT_X2 / 100f else EasingCurve.controlX2(x2)
            val py1 = EasingCurve.controlY1(s)
            val py2 = EasingCurve.controlY2(e)

            // 控制线：P0→P1 与 P3→P2
            drawLine(refColor, Offset(xOf(0f), yOf(0f)), Offset(xOf(px1), yOf(py1)), strokeWidth = 1.5f)
            drawLine(refColor, Offset(xOf(1f), yOf(1f)), Offset(xOf(px2), yOf(py2)), strokeWidth = 1.5f)

            // 当前曲线
            val path = Path()
            for (i in 0..120) {
                val t = i / 120f
                val v = EasingCurve.valueAt(t, s, e, x1, x2)
                val point = Offset(xOf(t), yOf(v))
                if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, curveColor, style = Stroke(width = 3.dp.toPx()))

            // 两个控制点手柄（莫奈主强调色）
            drawCircle(handleColor, radius = 8.dp.toPx(), center = Offset(xOf(px1), yOf(py1)))
            drawCircle(handleColor, radius = 8.dp.toPx(), center = Offset(xOf(px2), yOf(py2)))
        }

        Spacer(Modifier.height(12.dp))

        // ---- 时长滑块（卡片内唯一滑块，速度调节；一般滑块写法）----
        CurveSliderRow(
            label = durationLabel,
            value = duration.coerceIn(sliderMin, sliderMax),
            min = sliderMin, max = sliderMax, validMin = 1,
            valueText = durationText(duration),
            rangeHint = durationRange,
            followSystem = followSystem,
            thumb = primary, track = track,
            onChange = onDurationChange,
        )
        if (!durationIsRate && duration > 1900) {
            Text(
                stringResource(R.string.curve_duration_warn),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (showDetail) {
            CurveDetailDialog(
                title = title,
                start = start, end = end, x1 = x1, x2 = x2, duration = duration,
                startLabel = startLabel, endLabel = endLabel,
                x1Label = x1Label, x2Label = x2Label, durationLabel = durationLabel,
                followSystem = followSystem,
                durationFollowEnabled = durationFollowEnabled,
                durationIsRate = durationIsRate,
                durationValueText = durationValueText,
                durationRangeHint = durationRangeHint,
                onDismiss = { showDetail = false },
                onConfirm = { s, e, a, b, d ->
                    onStartChange(s); onEndChange(e); onX1Change(a); onX2Change(b); onDurationChange(d)
                    showDetail = false
                },
            )
        }
    }
}

/** 拖拽期控制点值的可变持有者（pointerInput 用 Unit key，避免值变化中断手势）。 */
private class CurveDragState {
    var x1: Int = -1
    var x2: Int = -1
    var start: Int = -1
    var end: Int = -1
}

/** 右上角「详细调节」对话框：5 项滑块均用模块「一般滑块写法」，取消/确认固定底部。 */
@Composable
private fun CurveDetailDialog(
    title: String,
    start: Int, end: Int, x1: Int, x2: Int, duration: Int,
    startLabel: String, endLabel: String, x1Label: String, x2Label: String, durationLabel: String,
    followSystem: String,
    durationFollowEnabled: Boolean,
    durationIsRate: Boolean = false,
    durationValueText: ((Int) -> String)? = null,
    durationRangeHint: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int, Int, Int, Int) -> Unit,
) {
    var ds by remember { mutableStateOf(start) }
    var de by remember { mutableStateOf(end) }
    var dx1 by remember { mutableStateOf(x1) }
    var dx2 by remember { mutableStateOf(x2) }
    var dd by remember { mutableStateOf(duration) }

    val rangeHint = stringResource(R.string.value_input_hint)
    val durationRange = durationRangeHint ?: stringResource(
        if (durationFollowEnabled) R.string.curve_duration_range else R.string.curve_duration_range_fixed
    )
    val durSliderMin = if (durationIsRate || !durationFollowEnabled) 1 else -1
    val durSliderMax = if (durationIsRate) 100 else CURVE_MAX_DURATION
    fun durText(v: Int): String = durationValueText?.invoke(v)
        ?: if (durationFollowEnabled && !durationIsRate && v < 0) followSystem else "$v ms"
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.secondaryContainer

    NevisDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(10.dp))
                // weight(1f, fill=false)：滚动区只吃剩余空间，取消/确认永远固定在底部可见
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    CurveSliderRow(x1Label, dx1, -1, 100, 0,
                        if (dx1 < 0) followSystem else "$dx1", rangeHint, followSystem, primary, track) { dx1 = it }
                    CurveSliderRow(startLabel, ds, -1, 100, 0,
                        if (ds < 0) followSystem else "$ds", rangeHint, followSystem, primary, track) { ds = it }
                    CurveSliderRow(x2Label, dx2, -1, 100, 0,
                        if (dx2 < 0) followSystem else "$dx2", rangeHint, followSystem, primary, track) { dx2 = it }
                    CurveSliderRow(endLabel, de, -1, 100, 0,
                        if (de < 0) followSystem else "$de", rangeHint, followSystem, primary, track) { de = it }
                    CurveSliderRow(durationLabel, dd.coerceIn(durSliderMin, durSliderMax), durSliderMin, durSliderMax, 1,
                        durText(dd), durationRange, followSystem, primary, track) { dd = it }
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = { onConfirm(ds, de, dx1, dx2, dd) }) {
                        Text(stringResource(R.string.dialog_confirm), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/**
 * 模块「一般滑块写法」一行：label（左）+ `ValueIndicator` 高亮数值（右上角，点击弹输入对话框）+ 实时滑块。
 * 对齐 SpringTuneWidget 的 SpringSliderRow：数值不是裸文本，而是可点击的胶囊，点开独立精确输入。
 *
 * @param validMin 有效值下限（跟随 -1 之外的最小值）：控制点/曲度为 0，时长为 1。
 */
@Composable
private fun CurveSliderRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    validMin: Int,
    valueText: String,
    rangeHint: String,
    followSystem: String,
    thumb: Color,
    track: Color,
    onChange: (Int) -> Unit,
) {
    var showInput by remember { mutableStateOf(false) }
    if (showInput) {
        CurveNumberDialog(
            title = label, initial = value, min = min, max = max, validMin = validMin,
            rangeHint = rangeHint, followSystem = followSystem,
            onDismiss = { showInput = false },
            onConfirm = { v -> onChange(v); showInput = false },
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
    Slider(
        value = value.coerceIn(min, max).toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        valueRange = min.toFloat()..max.toFloat(),
        steps = 0,
        colors = SliderDefaults.colors(
            thumbColor = thumb,
            activeTrackColor = thumb,
            inactiveTrackColor = track,
        ),
    )
}

/** 点击高亮数值弹出的独立数值输入对话框（对齐 SpringNumberDialog）。 */
@Composable
private fun CurveNumberDialog(
    title: String,
    initial: Int,
    min: Int,
    max: Int,
    validMin: Int,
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
                    label = { Text("$rangeHint · $followSystem") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = {
                        val parsed = text.trim().toIntOrNull()
                        // 允许跟随时（min<0）：留空/负数 → -1；禁用跟随时（min>=1）：钳制到 [validMin, max]。
                        val value = if (parsed == null || parsed < 0) {
                            if (min < 0) -1 else validMin
                        } else parsed.coerceIn(validMin, max)
                        onConfirm(value)
                    }) {
                        Text(stringResource(R.string.dialog_confirm), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

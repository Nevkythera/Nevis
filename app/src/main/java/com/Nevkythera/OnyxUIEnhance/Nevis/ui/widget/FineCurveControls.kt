package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.DraftStore
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FineCurve

/**
 * 精细调节 UI 的共享文案包（在组合作用域内一次性 resolve，供非组合的 build lambda 使用）。
 */
data class FineCurveLabels(
    val modeTitle: String,
    val modeDesc: String,
    val overall: String,
    val fine: String,
    val totalDuration: String,
    val totalDurationRange: String,
    val rate: String,
    val rateRange: String,
    val curveTitle: String,
    val curveDesc: String,
    val start: String,
    val end: String,
    val x1: String,
    val x2: String,
    val durationLabel: String,
    val followSystem: String,
    val dimTitles: List<String>,
    val dimDescriptions: List<String>,
)

@Composable
fun rememberFineCurveLabels(): FineCurveLabels = FineCurveLabels(
    modeTitle = stringResource(R.string.fine_curve_mode_title),
    modeDesc = stringResource(R.string.fine_curve_mode_desc),
    overall = stringResource(R.string.fine_curve_mode_overall),
    fine = stringResource(R.string.fine_curve_mode_fine),
    totalDuration = stringResource(R.string.fine_curve_total_duration),
    totalDurationRange = stringResource(R.string.fine_curve_total_duration_range),
    rate = stringResource(R.string.fine_curve_rate),
    rateRange = stringResource(R.string.fine_curve_rate_range),
    curveTitle = stringResource(R.string.at_bezier),
    curveDesc = stringResource(R.string.at_bezier_desc),
    start = stringResource(R.string.curve_start_label),
    end = stringResource(R.string.curve_end_label),
    x1 = stringResource(R.string.launcher_anim_curve_x1),
    x2 = stringResource(R.string.launcher_anim_curve_x2),
    durationLabel = stringResource(R.string.curve_duration),
    followSystem = stringResource(R.string.follow_system),
    dimTitles = listOf(
        stringResource(R.string.fine_curve_dim_x),
        stringResource(R.string.fine_curve_dim_y),
        stringResource(R.string.fine_curve_dim_scale),
        stringResource(R.string.fine_curve_dim_rot),
        stringResource(R.string.fine_curve_dim_alpha),
    ),
    dimDescriptions = List(5) { stringResource(R.string.at_bezier_desc) },
)

/** 某组「总体模式」原有单曲线的 5 个 key（4 控制点 + 时长）。 */
data class OverallCurveKeys(
    val bx1: String, val by1: String, val bx2: String, val by2: String, val duration: String,
)

/** 速率显示：1~100 → 0.01x~1.00x。 */
fun fineRateText(v: Int): String = String.format(java.util.Locale.US, "%.2fx", v / 100f)

private const val FINE_TOTAL_DUR_MAX = 2000

/** 当前组是否处于精细模式（供调用方门控原曲线卡片 / 淡变滑块）。 */
fun fineIsFine(draft: DraftStore, prefix: String): Boolean =
    draft[FineCurve.modeKey(prefix)] == FineCurve.MODE_FINE

/**
 * 往 entry 列表追加「分段开关」卡片（总体调节 / 精细调节）。key = modeKey，供跳转定位。
 */
fun MutableList<StableEntry>.addFineModeSwitch(
    prefix: String,
    draft: DraftStore,
    set: (String, Int) -> Unit,
    labels: FineCurveLabels,
) {
    add(StableEntry(FineCurve.modeKey(prefix), true, { _ ->
        SegmentedChoiceWidget(
            title = labels.modeTitle,
            description = labels.modeDesc,
            options = listOf(labels.overall, labels.fine),
            selectedIndex = draft[FineCurve.modeKey(prefix)].coerceIn(0, 1),
            onSelect = { set(FineCurve.modeKey(prefix), it) },
            // 本轮要求：总体/精细分段开关所在卡片不要标题与说明文案，仅保留分段按钮。
            // showText=false 影响全部五个动画界面（它们共用本 helper）。
            showText = false,
        )
    }))
}

/**
 * 精细模式卡片：总动画时长（开关正下方）+ 5 路独立曲线（X/Y/缩放/旋转/不透明度），
 * 每路时长滑块改为速率滑块（最高 1x）。
 */
fun MutableList<StableEntry>.addFineEntries(
    prefix: String,
    draft: DraftStore,
    set: (String, Int) -> Unit,
    labels: FineCurveLabels,
    /** 是否可见。恒注册卡片、用 visible 切换以触发 SegmentedColumn 的展开/收起动画。 */
    visible: Boolean = true,
) {
    add(StableEntry(FineCurve.totalDurKey(prefix), visible, { _ ->
        SliderWidget(
            title = labels.totalDuration,
            description = labels.totalDurationRange,
            value = draft[FineCurve.totalDurKey(prefix)].toFloat(),
            valueRange = 1f..FINE_TOTAL_DUR_MAX.toFloat(),
            valueText = "${draft[FineCurve.totalDurKey(prefix)]} ms",
            onValueChange = { set(FineCurve.totalDurKey(prefix), it.toInt().coerceIn(1, FINE_TOTAL_DUR_MAX)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }))
    FineCurve.DIMS.forEachIndexed { idx, dim ->
        add(StableEntry(FineCurve.bx1(prefix, dim), visible, { _ ->
            CurveEditorWidget(
                title = labels.dimTitles[idx],
                description = labels.dimDescriptions[idx],
                start = draft[FineCurve.by1(prefix, dim)],
                end = draft[FineCurve.by2(prefix, dim)],
                x1 = draft[FineCurve.bx1(prefix, dim)],
                x2 = draft[FineCurve.bx2(prefix, dim)],
                duration = draft[FineCurve.rate(prefix, dim)].coerceIn(1, 100),
                onStartChange = { set(FineCurve.by1(prefix, dim), it) },
                onEndChange = { set(FineCurve.by2(prefix, dim), it) },
                onX1Change = { set(FineCurve.bx1(prefix, dim), it) },
                onX2Change = { set(FineCurve.bx2(prefix, dim), it) },
                onDurationChange = { set(FineCurve.rate(prefix, dim), it.coerceIn(1, 100)) },
                startLabel = labels.start,
                endLabel = labels.end,
                x1Label = labels.x1,
                x2Label = labels.x2,
                durationLabel = labels.rate,
                followSystem = labels.followSystem,
                durationFollowEnabled = false,
                durationIsRate = true,
                durationValueText = ::fineRateText,
                durationRangeHint = labels.rateRange,
                modifier = Modifier.fillMaxWidth(),
            )
        }))
    }
}

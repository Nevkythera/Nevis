package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav.EXTRA_HIGHLIGHT_KEY
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.DraftStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.data.rememberDraftStore
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ChoiceWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.CurveEditorWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.EditActions
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.HighlightSwitchCard
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.StableEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.FineCurveLabels
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.addFineEntries
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.addFineModeSwitch
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.fineIsFine
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberFineCurveLabels
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.EasingCurve
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FineCurve
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 「Task 转场动画」三级页（系统界面 → 动画 → Task 转场；hook 在 system_server）。
 *
	 * 完整自定义跨 Task 动画：预设模板 + 顶部循环预览 + 进入(open)/退出(close)两组
	 * （各含位移 x/y、缩放、旧页/下层页视差、淡变时长、淡变端点不透明度）+ 4 段各自独立的曲线。
	 * 位移单位=屏幕倍率（百分整数，100=1.00x=满屏）：X 按屏宽、Y 按屏高换算，
	 * 同一配置在任意设备/横竖屏占屏比例一致（与 hook 一致）。
 * 总开关为「动画预览」下方的高亮开关（Enable/Disable），仍走 system_server 门控。
 *
 * 语义：进入动画的「落点」与退出动画的「起点」固定系统原生(0,0,100%)，不可调；
 * 其余（进入起点、退出落点、视差）才是可调项。位移单位=屏幕倍率。
 *
 * ★ 数值子项已与 ConfigStore 解耦：编辑只改页面内草稿（[DraftStore]），顶部预览实时
 *   跟随草稿；底部「应用 / 撤销更改」FAB 才把草稿直写 committed（hook 实时读、立即生效）。
 *   生效与否由预览下方总门控决定。总开关的启停仍在上级页走 pending 门控。
 */
class TaskTransitionAnimActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        val highlightKey = intent.getStringExtra(EXTRA_HIGHLIGHT_KEY)

        setContent {
            NevisScaffold(config = config) {
                TaskTransitionAnimPage(
                    config = config,
                    highlightKey = highlightKey,
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, TaskTransitionAnimActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

@Composable
private fun TaskTransitionAnimPage(
    config: ConfigStore,
    highlightKey: String?,
    onBack: () -> Unit,
) {
    val masterEnabled by config.customTaskTransition

    val followSystem = stringResource(R.string.app_launch_blur_system)
    // 预览下方总门控的标题：开=启用、关=禁用（CSE HighlightSwitchCard 同款口径）。
    val masterSwitchLabel = if (masterEnabled) {
        stringResource(R.string.tt_master_on)
    } else {
        stringResource(R.string.tt_master_off)
    }

    // 位移/缩放统一按「倍率」显示：配置值为百分整数，100=1.00x。
    fun ratioText(v: Int) = String.format(java.util.Locale.US, "%.2fx", v / 100f)
    // 旋转角按度显示（绝对值，正数跟随系统方向）。
    fun degreeText(v: Int) = String.format(java.util.Locale.US, "%d°", v)

    // ============ 数值草稿层（与 ConfigStore 解耦，直写 committed）============
    val repo = XposedRepo.getInstance(LocalContext.current)
    val fineLabels = rememberFineCurveLabels()
    // 4 段各自的 FineCurve key 前缀；总时长默认沿用对应段的原总体 duration 已应用值。
    val ttFineDefaults = mapOf(
        "tt_open_main" to config.ttOpenMainDuration.value,
        "tt_open_par" to config.ttOpenParDuration.value,
        "tt_close_main" to config.ttCloseMainDuration.value,
        "tt_close_par" to config.ttCloseParDuration.value,
    )
    val draft = rememberDraftStore(repo) {
        config.taskTransitionDraftValues() + FineCurve.draftValues(repo, ttFineDefaults)
    }
    // 「已手改」标记：非草稿 int 键（config 里是 boolean），单独以 Compose state 持有，
    // 应用时落盘；选预设清除、手改任一数值置位。
    var customized by remember { mutableStateOf(config.ttCustomized.value) }
    // 任一子项写入都标记「自定义」。
    fun ttSet(key: String, value: Int) {
        draft.set(key, value)
        customized = true
    }

    val editActions = EditActions(
        onApply = {
            draft.applyAll()
            repo.setBoolean(NevisConfig.KEY_TT_CUSTOMIZED, customized)
            config.ttPreset.value = draft[NevisConfig.KEY_TT_PRESET]
            config.ttCustomized.value = customized
        },
        onRevert = {
            draft.revertAll()
            customized = config.ttCustomized.value
        },
        // 预设索引/自定义标记的变化也算「有改动」，即使数值 draft 未变也能应用/撤销。
        dirty = draft.anyDirty || customized != config.ttCustomized.value,
    )

    val preset = draft[NevisConfig.KEY_TT_PRESET]
    // 两档模板：0=「景深」（0.4.76 导出，见 ConfigStore.ttPresetValues(0)）、1=「平移」。
    val presetDisplayOrder = listOf(0, 1) // 显示位置 0→值0(景深)，1→值1(平移)
    val presetNames = listOf(
        stringResource(R.string.tt_preset_classic), // 位置 0：景深
        stringResource(R.string.tt_preset_system), // 位置 1：平移
    )
    fun presetToDisplay(value: Int) = presetDisplayOrder.indexOf(value).coerceAtLeast(0)
    fun displayToPreset(display: Int) = presetDisplayOrder.getOrElse(display) { 1 }
    // 预设卡片描述：未手改过显示当前预设名，改过任一数值则显示「自定义」。
    val presetDesc = if (customized) {
        stringResource(R.string.tt_customized)
    } else {
        presetNames.getOrElse(presetToDisplay(preset)) { presetNames.firstOrNull().orEmpty() }
    }

    FeatureSubPage(
        scope = ScopeTarget.SYSTEM_SERVER,
        titleRes = R.string.entry_task_transition_anim,
        onBack = onBack,
        highlightKey = highlightKey,
        editActions = editActions,
        afterLeadingContent = {
        // ===== 总门控高亮开关（Enable/Disable 文案随状态切换）——常显，置于预览之上 =====
        SplicedColumnGroup(
            title = "",
            highlightKey = highlightKey,
        ) {
            entry(NevisConfig.KEY_CUSTOM_TASK_TRANSITION) {
                HighlightSwitchCard(
                    title = masterSwitchLabel,
                    checked = masterEnabled,
                    onCheckedChange = config::setCustomTaskTransition,
                )
            }
        }

        // 总门控关闭时，下方所有配置卡片折叠收起；开启时展开。
        // 动画预览与开关换位置后，此处留一段上下边距分隔两个控件。
        Spacer(Modifier.height(12.dp))
        androidx.compose.animation.AnimatedVisibility(
            visible = masterEnabled,
            enter = androidx.compose.animation.expandVertically() +
                androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() +
                androidx.compose.animation.fadeOut(),
        ) {
        Column {

        // ===== 动画预览容器（开关下方，循环播放进入/退出）；组标题按设计要求留空 =====
        SplicedColumnGroup(
            title = "",
            highlightKey = highlightKey,
        ) {
            entry("tt_preview") {
                TaskTransitionPreview(draft::get)
            }
        }

        // ===== 预设模板组 =====
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_preset),
            highlightKey = highlightKey,
        ) {
            entry(NevisConfig.KEY_TT_PRESET) {
                ChoiceWidget(
                    title = stringResource(R.string.tt_preset),
                    description = presetDesc,
                    selectedIndex = presetToDisplay(preset),
                    options = presetNames,
                    onSelect = { displayIdx ->
                        // 显示位置 → 真实 preset 值（0=景深，1=平移）。
                        val idx = displayToPreset(displayIdx)
                        draft.setAll(ConfigStore.ttPresetValues(idx))
                        draft.set(NevisConfig.KEY_TT_PRESET, idx)
                        customized = false
                    },
                    showCurrentValue = false,
                    reserveLeadingSlot = false,
                    // 已自定义时 dialog 不高亮任何旧预设（卡片显示「自定义」保持一致）。
                    dialogSelectedIndex = if (customized) -1 else presetToDisplay(preset),
                )
            }
        }

        // ===== 进入动画（open）组：新页起点可调，落点原生 =====
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_open),
            highlightKey = highlightKey,
        ) {
            entry(NevisConfig.KEY_TT_OPEN_FROM_X) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_from_x),
                    description = stringResource(R.string.tt_open_from_x_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_FROM_X].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_FROM_X]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_FROM_X, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_OPEN_FROM_Y) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_from_y),
                    description = stringResource(R.string.tt_axis_y_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_FROM_Y].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_FROM_Y]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_FROM_Y, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_OPEN_SCALE) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_scale),
                    description = stringResource(R.string.tt_open_scale_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_SCALE].toFloat(),
                    valueRange = 30f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_SCALE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_SCALE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 新页起点：旋转 + 锚点（复用旋转动画写法）
            ttRotAnchorSliders(
                NevisConfig.KEY_TT_OPEN_MAIN_ROTATE, NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X,
                NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y, R.string.tt_open_main_rotate,
                R.string.tt_open_main_pivot_x, R.string.tt_open_main_pivot_y,
                draft, ::ttSet, ::ratioText, ::degreeText,
            )
            entry(NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_main_alpha_from),
                    description = stringResource(R.string.tt_alpha_from_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM].toFloat(),
                    valueRange = 0f..100f,
                    valueText = "${draft[NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM]}%",
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 恒注册 + visible 切换 → SegmentedColumn 播放展开/收起动画。
            entry(NevisConfig.KEY_TT_OPEN_MAIN_FADE, visible = !fineIsFine(draft, "tt_open_main")) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_main_fade),
                    description = stringResource(R.string.tt_main_fade_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_MAIN_FADE].toFloat(),
                    valueRange = 1f..100f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_MAIN_FADE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_FADE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_OPEN_PARALLAX_X) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_parallax_x),
                    description = stringResource(R.string.tt_open_parallax_x_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_PARALLAX_X].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_PARALLAX_X]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_PARALLAX_X, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_OPEN_PARALLAX_Y) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_parallax_y),
                    description = stringResource(R.string.tt_axis_y_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_PARALLAX_Y].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_PARALLAX_Y]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_PARALLAX_Y, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_parallax_scale),
                    description = stringResource(R.string.tt_open_parallax_scale_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE].toFloat(),
                    valueRange = 30f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 旧页视差：旋转 + 锚点（复用旋转动画写法）
            ttRotAnchorSliders(
                NevisConfig.KEY_TT_OPEN_PAR_ROTATE, NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X,
                NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y, R.string.tt_open_par_rotate,
                R.string.tt_open_par_pivot_x, R.string.tt_open_par_pivot_y,
                draft, ::ttSet, ::ratioText, ::degreeText,
            )
            entry(NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_par_alpha_to),
                    description = stringResource(R.string.tt_alpha_to_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO].toFloat(),
                    valueRange = 0f..100f,
                    valueText = "${draft[NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO]}%",
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 恒注册 + visible 切换 → SegmentedColumn 播放展开/收起动画。
            entry(NevisConfig.KEY_TT_OPEN_FADE, visible = !fineIsFine(draft, "tt_open_par")) {
                SliderWidget(
                    title = stringResource(R.string.tt_open_fade),
                    description = stringResource(R.string.tt_fade_desc),
                    value = draft[NevisConfig.KEY_TT_OPEN_FADE].toFloat(),
                    valueRange = 1f..100f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_OPEN_FADE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_OPEN_FADE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // ===== 退出动画（close）组：当前页落点可调，起点原生 =====
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_close),
            highlightKey = highlightKey,
        ) {
            entry(NevisConfig.KEY_TT_CLOSE_TO_X) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_to_x),
                    description = stringResource(R.string.tt_close_to_x_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_TO_X].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_TO_X]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_TO_X, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_CLOSE_TO_Y) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_to_y),
                    description = stringResource(R.string.tt_axis_y_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_TO_Y].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_TO_Y]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_TO_Y, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_CLOSE_SCALE) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_scale),
                    description = stringResource(R.string.tt_close_scale_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_SCALE].toFloat(),
                    valueRange = 30f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_SCALE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_SCALE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 当前页落点：旋转 + 锚点（复用旋转动画写法）
            ttRotAnchorSliders(
                NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE, NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X,
                NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y, R.string.tt_close_main_rotate,
                R.string.tt_close_main_pivot_x, R.string.tt_close_main_pivot_y,
                draft, ::ttSet, ::ratioText, ::degreeText,
            )
            entry(NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_main_alpha_to),
                    description = stringResource(R.string.tt_alpha_to_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO].toFloat(),
                    valueRange = 0f..100f,
                    valueText = "${draft[NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO]}%",
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 恒注册 + visible 切换 → SegmentedColumn 播放展开/收起动画。
            entry(NevisConfig.KEY_TT_CLOSE_MAIN_FADE, visible = !fineIsFine(draft, "tt_close_main")) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_main_fade),
                    description = stringResource(R.string.tt_main_fade_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_MAIN_FADE].toFloat(),
                    valueRange = 1f..100f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_MAIN_FADE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_FADE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_CLOSE_PARALLAX_X) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_parallax_x),
                    description = stringResource(R.string.tt_close_parallax_x_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_PARALLAX_X].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_PARALLAX_X]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_PARALLAX_X, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_CLOSE_PARALLAX_Y) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_parallax_y),
                    description = stringResource(R.string.tt_axis_y_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_PARALLAX_Y].toFloat(),
                    valueRange = -200f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_PARALLAX_Y]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_PARALLAX_Y, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            entry(NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_parallax_scale),
                    description = stringResource(R.string.tt_close_parallax_scale_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE].toFloat(),
                    valueRange = 30f..200f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 下层页视差：旋转 + 锚点（复用旋转动画写法）
            ttRotAnchorSliders(
                NevisConfig.KEY_TT_CLOSE_PAR_ROTATE, NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X,
                NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y, R.string.tt_close_par_rotate,
                R.string.tt_close_par_pivot_x, R.string.tt_close_par_pivot_y,
                draft, ::ttSet, ::ratioText, ::degreeText,
            )
            entry(NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_par_alpha_from),
                    description = stringResource(R.string.tt_alpha_from_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM].toFloat(),
                    valueRange = 0f..100f,
                    valueText = "${draft[NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM]}%",
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 恒注册 + visible 切换 → SegmentedColumn 播放展开/收起动画。
            entry(NevisConfig.KEY_TT_CLOSE_FADE, visible = !fineIsFine(draft, "tt_close_par")) {
                SliderWidget(
                    title = stringResource(R.string.tt_close_fade),
                    description = stringResource(R.string.tt_fade_desc),
                    value = draft[NevisConfig.KEY_TT_CLOSE_FADE].toFloat(),
                    valueRange = 1f..100f,
                    valueText = ratioText(draft[NevisConfig.KEY_TT_CLOSE_FADE]),
                    onValueChange = { ttSet(NevisConfig.KEY_TT_CLOSE_FADE, it.toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // ===== 曲线组：4 段各自独立（进入新页 / 进入视差 / 退出当前页 / 退出下层页），均为贝塞尔 =====
        // 段1：进入·新页滑入
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_curve_open_main),
            highlightKey = highlightKey,
        ) {
            ttCurveGroup(
                prefix = "tt_open_main",
                bezierKey = NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1,
                y1 = draft[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1], y2 = draft[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2],
                x1 = draft[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1], x2 = draft[NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2],
                onY1 = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1, it) }, onY2 = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2, it) },
                onX1 = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1, it) }, onX2 = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2, it) },
                duration = draft[NevisConfig.KEY_TT_OPEN_MAIN_DURATION],
                onDuration = { ttSet(NevisConfig.KEY_TT_OPEN_MAIN_DURATION, it) },
                draft = draft, set = ::ttSet, labels = fineLabels, followSystem = followSystem,
            )
        }

        // 段2：进入·旧页视差
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_curve_open_par),
            highlightKey = highlightKey,
        ) {
            ttCurveGroup(
                prefix = "tt_open_par",
                bezierKey = NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1,
                y1 = draft[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1], y2 = draft[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2],
                x1 = draft[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1], x2 = draft[NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2],
                onY1 = { ttSet(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1, it) }, onY2 = { ttSet(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2, it) },
                onX1 = { ttSet(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1, it) }, onX2 = { ttSet(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2, it) },
                duration = draft[NevisConfig.KEY_TT_OPEN_PAR_DURATION],
                onDuration = { ttSet(NevisConfig.KEY_TT_OPEN_PAR_DURATION, it) },
                draft = draft, set = ::ttSet, labels = fineLabels, followSystem = followSystem,
            )
        }

        // 段3：退出·当前页滑出
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_curve_close_main),
            highlightKey = highlightKey,
        ) {
            ttCurveGroup(
                prefix = "tt_close_main",
                bezierKey = NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1,
                y1 = draft[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1], y2 = draft[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2],
                x1 = draft[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1], x2 = draft[NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2],
                onY1 = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1, it) }, onY2 = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2, it) },
                onX1 = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1, it) }, onX2 = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2, it) },
                duration = draft[NevisConfig.KEY_TT_CLOSE_MAIN_DURATION],
                onDuration = { ttSet(NevisConfig.KEY_TT_CLOSE_MAIN_DURATION, it) },
                draft = draft, set = ::ttSet, labels = fineLabels, followSystem = followSystem,
            )
        }

        // 段4：退出·下层页回正
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_curve_close_par),
            highlightKey = highlightKey,
        ) {
            ttCurveGroup(
                prefix = "tt_close_par",
                bezierKey = NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1,
                y1 = draft[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1], y2 = draft[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2],
                x1 = draft[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1], x2 = draft[NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2],
                onY1 = { ttSet(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1, it) }, onY2 = { ttSet(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2, it) },
                onX1 = { ttSet(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1, it) }, onX2 = { ttSet(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2, it) },
                duration = draft[NevisConfig.KEY_TT_CLOSE_PAR_DURATION],
                onDuration = { ttSet(NevisConfig.KEY_TT_CLOSE_PAR_DURATION, it) },
                draft = draft, set = ::ttSet, labels = fineLabels, followSystem = followSystem,
            )
        }

        // 页尾：显示壁纸 / Activity 圆角（草稿 0/1 值，随应用/撤销生效；不标记「自定义」，因非动画数值）
        SplicedColumnGroup(
            title = stringResource(R.string.group_tt_display),
            highlightKey = highlightKey,
        ) {
            entry(NevisConfig.KEY_TT_SHOW_WALLPAPER) {
                SwitchWidget(
                    title = stringResource(R.string.tt_show_wallpaper),
                    description = stringResource(R.string.tt_show_wallpaper_desc),
                    checked = draft[NevisConfig.KEY_TT_SHOW_WALLPAPER] == 1,
                    onCheckedChange = { draft.set(NevisConfig.KEY_TT_SHOW_WALLPAPER, if (it) 1 else 0) },
                    reserveIconSpace = false,
                )
            }
            entry(NevisConfig.KEY_TT_ROUNDED_CORNERS) {
                SwitchWidget(
                    title = stringResource(R.string.tt_rounded_corners),
                    description = stringResource(R.string.tt_rounded_corners_desc),
                    checked = draft[NevisConfig.KEY_TT_ROUNDED_CORNERS] == 1,
                    onCheckedChange = { draft.set(NevisConfig.KEY_TT_ROUNDED_CORNERS, if (it) 1 else 0) },
                    reserveIconSpace = false,
                )
            }
        }

        } // end Column（可折叠配置区）
        } // end AnimatedVisibility（总门控折叠）
        }, // end afterLeadingContent
    )
}

/**
 * 单段曲线控制：贝塞尔曲线编辑器（内含时长滑块）。
 * 跨 Task 动画四段时长固定 1~2000ms，取消「跟随系统」档（durationFollowEnabled=false），
 * 与配置层数值一一对应，无需再做 0↔-1 映射。
 */
/** 说明：本函数体内所有 widget 调用都在 entry{} 的 @Composable content lambda 内，
 *  故本函数本身不需要 @Composable（且被在非组合的 build lambda 中调用）。 */
private fun TaskSplicedColumnGroupScope.TaskCurveControls(
    bezierKey: String,
    y1: Int, y2: Int, x1: Int, x2: Int,
    onY1: (Int) -> Unit, onY2: (Int) -> Unit, onX1: (Int) -> Unit, onX2: (Int) -> Unit,
    duration: Int, onDuration: (Int) -> Unit,
    followSystem: String,
    /** 恒注册卡片、用 visible 切换以触发 SegmentedColumn 的展开/收起动画。 */
    visible: Boolean = true,
) {
    entry(bezierKey, visible = visible) {
        CurveEditorWidget(
            title = stringResource(R.string.tt_bezier),
            description = stringResource(R.string.tt_bezier_desc),
            start = y1, end = y2, x1 = x1, x2 = x2,
            duration = duration.coerceIn(1, 2000),
            onStartChange = onY1, onEndChange = onY2,
            onX1Change = onX1, onX2Change = onX2,
            onDurationChange = onDuration,
            durationFollowEnabled = false,
            startLabel = stringResource(R.string.curve_start_label),
            endLabel = stringResource(R.string.curve_end_label),
            x1Label = stringResource(R.string.launcher_anim_curve_x1),
            x2Label = stringResource(R.string.launcher_anim_curve_x2),
            durationLabel = stringResource(R.string.curve_duration),
            followSystem = followSystem,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 供 TaskCurveControls 使用的 receiver 类型（SplicedColumnGroup 的 entry 扩展所在作用域）。 */
private typealias TaskSplicedColumnGroupScope = MutableList<StableEntry>

/** 一段曲线的完整控制：分段开关（总体/精细）+ 总体单曲线 / 精细 5 路。 */
private fun TaskSplicedColumnGroupScope.ttCurveGroup(
    prefix: String,
    bezierKey: String,
    y1: Int, y2: Int, x1: Int, x2: Int,
    onY1: (Int) -> Unit, onY2: (Int) -> Unit, onX1: (Int) -> Unit, onX2: (Int) -> Unit,
    duration: Int, onDuration: (Int) -> Unit,
    draft: DraftStore, set: (String, Int) -> Unit,
    labels: FineCurveLabels, followSystem: String,
) {
    addFineModeSwitch(prefix, draft, set, labels)
    // 两模式卡片恒注册、靠 visible 切换触发 SegmentedColumn 的展开/收起动画。
    TaskCurveControls(bezierKey, y1, y2, x1, x2, onY1, onY2, onX1, onX2, duration, onDuration, followSystem,
        visible = !fineIsFine(draft, prefix))
    addFineEntries(prefix, draft, set, labels, visible = fineIsFine(draft, prefix))
}

/**
 * 一段的「旋转角 + 水平锚点 + 垂直锚点」三张滑块（v0.4.53，复用旋转动画写法）。
 * 旋转角=绝对角度 -180°~180°；锚点=相对自身中心倍率 -3x~3x（存 ±300），旋转与缩放共用。
 */
private fun TaskSplicedColumnGroupScope.ttRotAnchorSliders(
    rotateKey: String, pivotXKey: String, pivotYKey: String,
    rotateTitle: Int, pivotXTitle: Int, pivotYTitle: Int,
    draft: DraftStore, set: (String, Int) -> Unit,
    ratioText: (Int) -> String, degreeText: (Int) -> String,
) {
    entry(rotateKey) {
        SliderWidget(
            title = stringResource(rotateTitle),
            description = stringResource(R.string.tt_rotate_desc),
            value = draft[rotateKey].toFloat(),
            valueRange = -180f..180f,
            valueText = degreeText(draft[rotateKey]),
            onValueChange = { set(rotateKey, it.toInt()) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    entry(pivotXKey) {
        SliderWidget(
            title = stringResource(pivotXTitle),
            description = stringResource(R.string.tt_pivot_desc),
            value = draft[pivotXKey].toFloat(),
            valueRange = -300f..300f,
            valueText = ratioText(draft[pivotXKey]),
            onValueChange = { set(pivotXKey, it.toInt()) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    entry(pivotYKey) {
        SliderWidget(
            title = stringResource(pivotYTitle),
            description = stringResource(R.string.tt_pivot_desc),
            value = draft[pivotYKey].toFloat(),
            valueRange = -300f..300f,
            valueText = ratioText(draft[pivotYKey]),
            onValueChange = { set(pivotYKey, it.toInt()) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 顶部动画预览：一个虚线「设备屏幕」内叠放两个同尺寸色块（下层页 / 前景页）。
 *
 * 循环两阶段，每阶段两个卡片**同时**播放、各用各自的曲线（与真实转场一致）：
 *  - 阶段 0 进入：前景按 open-main 从起点滑入到原生；下层按 open-par 从原生视差到落点。
 *  - 阶段 1 退出：前景按 close-main 从原生滑出到落点；下层按 close-par 从视差起点回正到原生。
 * 每个阶段开始时把两个进度一次性 snap 到 0 作为干净起点，随后两个 Animatable 并行推进，
 * 阶段内部不再重置 → 消除旧版 4 段串行 + 反复 snapTo 造成的「抽」。卡片 fillMaxSize 填满
 * 屏幕且被 clip 到屏幕内，尺寸完全一致；位移/缩放单位均为屏幕倍率（与配置一致）。
 *
 * @param get 草稿取值函数 `(key) -> Int`。传 [DraftStore.get] 即可让预览实时跟随草稿编辑。
 */
/** 离散步进状态：阶段 + 两个窗口在本阶段是否可见（静止态隐藏已完成窗口）。 */
private data class TaskPreviewStep(val phase: Int, val fgVisible: Boolean, val bgVisible: Boolean)

/** 一帧的完整渲染状态：离散步进 + 四条进度，原子组装后一次性供组合读取。 */
private data class TaskPreviewFrame(
    val step: TaskPreviewStep,
    val mainK: Float,
    val parK: Float,
    val fadeK: Float,     // 下层页 alpha 淡变进度（独立 fade 时长，与 hook 一致）
    val mainFadeK: Float, // 前景页 alpha 淡入淡出进度（独立 mainFade 时长，与 hook 一致）
    val mainFine: FineCurve.Progress? = null, // 精细模式：主角段（fg 窗口）5 路独立进度
    val parFine: FineCurve.Progress? = null,  // 精细模式：视差段（bg 窗口）5 路独立进度
)

@Composable
private fun TaskTransitionPreview(get: (String) -> Int) {
    val fgBlock = stringResource(R.string.tt_preview_fg)
    val bgBlock = stringResource(R.string.tt_preview_bg)
    val pauseLabel = stringResource(R.string.tt_preview_pause)
    val playLabel = stringResource(R.string.tt_preview_play)
    val rotateLabel = stringResource(R.string.tt_preview_rotate)

    // 预览控制：暂停/播放定格当前帧；横竖屏切换强制翻转预览框宽高比。
    var playing by remember { mutableStateOf(true) }
    val initialLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    var landscape by remember { mutableStateOf(initialLandscape) }

    // 稳定 key：只有配置真正变化才重启循环。避免用 spec 对象（每次重组都 new，引用不等）。
    val specKey = buildList {
      addAll(listOf(
        get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1), get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1),
        get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2), get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2), get(NevisConfig.KEY_TT_OPEN_MAIN_DURATION),
        get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1), get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1),
        get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2), get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2), get(NevisConfig.KEY_TT_OPEN_PAR_DURATION),
        get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1), get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1),
        get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2), get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2), get(NevisConfig.KEY_TT_CLOSE_MAIN_DURATION),
        get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1), get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1),
        get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2), get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2), get(NevisConfig.KEY_TT_CLOSE_PAR_DURATION),
        get(NevisConfig.KEY_TT_OPEN_SCALE), get(NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE),
        get(NevisConfig.KEY_TT_CLOSE_SCALE), get(NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE),
        get(NevisConfig.KEY_TT_OPEN_MAIN_FADE), get(NevisConfig.KEY_TT_OPEN_FADE),
        get(NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM), get(NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO),
        get(NevisConfig.KEY_TT_CLOSE_MAIN_FADE), get(NevisConfig.KEY_TT_CLOSE_FADE),
        get(NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO), get(NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM),
        // 旋转 + 锚点（任一变化重启预览，做到所见即所得）
        get(NevisConfig.KEY_TT_OPEN_MAIN_ROTATE), get(NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X),
        get(NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y),
        get(NevisConfig.KEY_TT_OPEN_PAR_ROTATE), get(NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X),
        get(NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y),
        get(NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE), get(NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X),
        get(NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y),
        get(NevisConfig.KEY_TT_CLOSE_PAR_ROTATE), get(NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X),
        get(NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y),
      ))
      // 精细模式键：任一变化也重启（总体模式下这些键存在但不用，值稳定不影响）。
      addAll(FineCurve.allKeys("tt_open_main").map { get(it) })
      addAll(FineCurve.allKeys("tt_open_par").map { get(it) })
      addAll(FineCurve.allKeys("tt_close_main").map { get(it) })
      addAll(FineCurve.allKeys("tt_close_par").map { get(it) })
    }.joinToString(",")

    // 四条进度由 Animatable 驱动：主角位移/缩放、视差位移、下层 alpha 淡变、前景 alpha 淡变。
    // 前景淡变时长（mainFade）与下层淡变时长（fade）各自独立，与 hook 的 4 段淡变一致。
    // 离散 step（阶段 + 可见性）用 mutableStateOf；四条经 snapshotFlow 原子合成单一帧，杜绝
    // "新 phase 配旧进度=1" 的中间态（前景瞬移到落点又被拉回的根因）。
    val mainT = remember { Animatable(0f) }
    val parT = remember { Animatable(0f) }
    val fadeT = remember { Animatable(0f) }
    val mainFadeT = remember { Animatable(0f) }
    val stepRef = remember { mutableStateOf(TaskPreviewStep(0, fgVisible = true, bgVisible = true)) }
    val frame = remember {
        mutableStateOf(TaskPreviewFrame(stepRef.value, 0f, 0f, 0f, 0f, null, null))
    }

    LaunchedEffect(specKey) {
        launch {
            snapshotFlow {
                val p = stepRef.value.phase
                val mainPrefix = if (p == 0) "tt_open_main" else "tt_close_main"
                val parPrefix = if (p == 0) "tt_open_par" else "tt_close_par"
                val mainFine = if (get(FineCurve.modeKey(mainPrefix)) == FineCurve.MODE_FINE) {
                    FineCurve.progressAt(mainT.value, get, mainPrefix)
                } else null
                val parFine = if (get(FineCurve.modeKey(parPrefix)) == FineCurve.MODE_FINE) {
                    FineCurve.progressAt(parT.value, get, parPrefix)
                } else null
                TaskPreviewFrame(stepRef.value, mainT.value, parT.value, fadeT.value, mainFadeT.value, mainFine, parFine)
            }.collect { frame.value = it }
        }
        while (true) {
            // 暂停：在此挂起等待恢复（不重启循环、不重置进度 → 定格当前帧）。
            while (!playing) {
                delay(40)
            }
            for (p in 0..1) {
                val mainPrefix = if (p == 0) "tt_open_main" else "tt_close_main"
                val parPrefix = if (p == 0) "tt_open_par" else "tt_close_par"
                val mainFine = get(FineCurve.modeKey(mainPrefix)) == FineCurve.MODE_FINE
                val parFine = get(FineCurve.modeKey(parPrefix)) == FineCurve.MODE_FINE
                // 精细模式：线性总时钟跑 totalDur，5 路由 progressAt 各按自身曲线/速率换算。
                // 总体模式：原单贝塞尔（旧行为不变）。
                val mainSpec: AnimationSpec<Float>
                val parSpec: AnimationSpec<Float>
                if (mainFine) {
                    val total = get(FineCurve.totalDurKey(mainPrefix)).coerceIn(1, 2000)
                    mainSpec = tween<Float>(durationMillis = total, easing = LinearEasing)
                } else if (p == 0) {
                    mainSpec = ttPreviewSpec(
                        get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X1), get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y1),
                        get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_X2), get(NevisConfig.KEY_TT_OPEN_MAIN_BEZIER_Y2),
                        get(NevisConfig.KEY_TT_OPEN_MAIN_DURATION),
                    )
                } else {
                    mainSpec = ttPreviewSpec(
                        get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X1), get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y1),
                        get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_X2), get(NevisConfig.KEY_TT_CLOSE_MAIN_BEZIER_Y2),
                        get(NevisConfig.KEY_TT_CLOSE_MAIN_DURATION),
                    )
                }
                if (parFine) {
                    val total = get(FineCurve.totalDurKey(parPrefix)).coerceIn(1, 2000)
                    parSpec = tween<Float>(durationMillis = total, easing = LinearEasing)
                } else if (p == 0) {
                    parSpec = ttPreviewSpec(
                        get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X1), get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y1),
                        get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_X2), get(NevisConfig.KEY_TT_OPEN_PAR_BEZIER_Y2),
                        get(NevisConfig.KEY_TT_OPEN_PAR_DURATION),
                    )
                } else {
                    parSpec = ttPreviewSpec(
                        get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X1), get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y1),
                        get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_X2), get(NevisConfig.KEY_TT_CLOSE_PAR_BEZIER_Y2),
                        get(NevisConfig.KEY_TT_CLOSE_PAR_DURATION),
                    )
                }
                // 淡变时长 = 对应段曲线总时长 × 倍率（与 hook 一致，严格跟随动画总时长）。
                //   下层 alpha 用 par 段总时长 × 下层倍率；前景 alpha 用 main 段总时长 × 前景倍率。
                val parDurMs = ttPreviewDurationMs(if (p == 0) get(NevisConfig.KEY_TT_OPEN_PAR_DURATION) else get(NevisConfig.KEY_TT_CLOSE_PAR_DURATION))
                val mainDurMs = ttPreviewDurationMs(if (p == 0) get(NevisConfig.KEY_TT_OPEN_MAIN_DURATION) else get(NevisConfig.KEY_TT_CLOSE_MAIN_DURATION))
                val parFadeRatio = (if (p == 0) get(NevisConfig.KEY_TT_OPEN_FADE) else get(NevisConfig.KEY_TT_CLOSE_FADE)).coerceIn(1, 100)
                val mainFadeRatio = (if (p == 0) get(NevisConfig.KEY_TT_OPEN_MAIN_FADE) else get(NevisConfig.KEY_TT_CLOSE_MAIN_FADE)).coerceIn(1, 100)
                val fadeMs = (parDurMs * parFadeRatio / 100f).toInt().coerceAtLeast(1)
                val mainFadeMs = (mainDurMs * mainFadeRatio / 100f).toInt().coerceAtLeast(1)
                val fadeSpec = tween<Float>(durationMillis = fadeMs, easing = LinearEasing)
                val mainFadeSpec = tween<Float>(durationMillis = mainFadeMs, easing = LinearEasing)

                // 阶段开始：两个窗口都可见、四条进度归零；采集器读到干净的起点帧。
                stepRef.value = TaskPreviewStep(p, fgVisible = true, bgVisible = true)
                mainT.snapTo(0f)
                parT.snapTo(0f)
                fadeT.snapTo(0f)
                mainFadeT.snapTo(0f)
                awaitAll(
                    async { mainT.animateTo(1f, animationSpec = mainSpec) },
                    async { parT.animateTo(1f, animationSpec = parSpec) },
                    async { fadeT.animateTo(1f, animationSpec = fadeSpec) },
                    async { mainFadeT.animateTo(1f, animationSpec = mainFadeSpec) },
                )
                // 一轮播放完：隐藏已完成使命的窗口，直到下轮动画开始才重新显示。
                //   进入完成 → 新页(前景)已铺满，旧页(背景)被覆盖 → 隐藏背景。
                //   退出完成 → 当前页(前景)已滑出 → 隐藏前景。
                stepRef.value = if (p == 0) {
                    TaskPreviewStep(0, fgVisible = true, bgVisible = false)
                } else {
                    TaskPreviewStep(1, fgVisible = false, bgVisible = true)
                }
                delay(700) // 静止态停留，展示"隐藏一个窗口"后的状态
            }
        }
    }

    val mk = frame.value.mainK
    val pk = frame.value.parK
    val fk = frame.value.fadeK
    val mfk = frame.value.mainFadeK
    val step = frame.value.step
    val mainFine = frame.value.mainFine
    val parFine = frame.value.parFine
    // 精细模式：主角窗口(fg) X/Y/缩放/旋转各用自己的进度通道；总体模式仍用 mk/pk。
    val fgKX = mainFine?.x ?: mk
    val fgKY = mainFine?.y ?: mk
    val fgKS = mainFine?.s ?: mk
    val fgKR = mainFine?.r ?: mk
    val bgKX = parFine?.x ?: pk
    val bgKY = parFine?.y ?: pk
    val bgKS = parFine?.s ?: pk
    val bgKR = parFine?.r ?: pk

    // 设备屏幕比例。预览框宽 132dp、高随当前设备宽高比；横竖屏切换按钮强制翻转宽高比。
    // 位移=屏幕倍率：配置值百分整数 /100 × 预览框边长 → X 用预览宽、Y 用预览高，
    // 与 hook 真机「X×当前屏宽 / Y×当前屏高」语义一致，任意方向占屏比例恒定。
    val configuration = LocalConfiguration.current
    val deviceW = configuration.screenWidthDp.coerceAtLeast(1).toFloat()
    val deviceH = configuration.screenHeightDp.coerceAtLeast(1).toFloat()
    // 预览方向：默认跟随设备当前方向；点「切换横竖屏」按钮强制翻转宽高比。
    // landscape=true 用「宽/高」比例（宽扁），false 用「高/宽」比例（竖长）。
    val deviceAspect = deviceH / deviceW
    val aspect = if (landscape) 1f / deviceAspect else deviceAspect
    val screenWF = 132f
    // 横屏比例下高度会小于宽度，放宽下限以呈现宽扁屏幕。
    val screenHF = (screenWF * aspect).coerceIn(50f, 320f)
    val screenW = screenWF.dp
    val screenH = screenHF.dp
    // 倍率映射：百分整数 /100 × 预览框对应边长。
    val openFromX = get(NevisConfig.KEY_TT_OPEN_FROM_X) / 100f * screenWF
    val openFromY = get(NevisConfig.KEY_TT_OPEN_FROM_Y) / 100f * screenHF
    val openScale = get(NevisConfig.KEY_TT_OPEN_SCALE) / 100f
    val openParX = get(NevisConfig.KEY_TT_OPEN_PARALLAX_X) / 100f * screenWF
    val openParY = get(NevisConfig.KEY_TT_OPEN_PARALLAX_Y) / 100f * screenHF
    val closeToX = get(NevisConfig.KEY_TT_CLOSE_TO_X) / 100f * screenWF
    val closeToY = get(NevisConfig.KEY_TT_CLOSE_TO_Y) / 100f * screenHF
    val closeScale = get(NevisConfig.KEY_TT_CLOSE_SCALE) / 100f
    val openParScale = get(NevisConfig.KEY_TT_OPEN_PARALLAX_SCALE) / 100f
    val closeParScale = get(NevisConfig.KEY_TT_CLOSE_PARALLAX_SCALE) / 100f
    val closeParX = get(NevisConfig.KEY_TT_CLOSE_PARALLAX_X) / 100f * screenWF
    val closeParY = get(NevisConfig.KEY_TT_CLOSE_PARALLAX_Y) / 100f * screenHF

    var fgX = 0f; var fgY = 0f; var fgS = 1f
    var bgX = 0f; var bgY = 0f; var bgS = 1f
    if (step.phase == 0) { // 进入：前景主角滑入 + 下层视差，同时进行
        fgX = ttLerp(openFromX, 0f, fgKX); fgY = ttLerp(openFromY, 0f, fgKY); fgS = ttLerp(openScale, 1f, fgKS)
        bgX = ttLerp(0f, openParX, bgKX); bgY = ttLerp(0f, openParY, bgKY); bgS = ttLerp(1f, openParScale, bgKS)
    } else { // 退出：前景主角滑出 + 下层回正，同时进行
        fgX = ttLerp(0f, closeToX, fgKX); fgY = ttLerp(0f, closeToY, fgKY); fgS = ttLerp(1f, closeScale, fgKS)
        bgX = ttLerp(closeParX, 0f, bgKX); bgY = ttLerp(closeParY, 0f, bgKY); bgS = ttLerp(closeParScale, 1f, bgKS)
    }

    // 旋转 + 锚点（v0.4.53，与 hook 严格同构）：4 段各自独立，进入层 角→0、退出层 0→角。
    // 预览 phase0=进入：fg=新页起点(MAIN,enter=true) 角→0、bg=旧页视差(PAR,enter=false) 0→角；
    // 预览 phase1=退出：fg=当前页落点(MAIN,enter=false) 0→角、bg=下层页视差(PAR,enter=true) 角→0。
    // 正数跟随系统方向（Android 顺时针为正），不叠加系统默认。
    val fgAngleKey: String
    val fgPivotXKey: String
    val fgPivotYKey: String
    val bgAngleKey: String
    val bgPivotXKey: String
    val bgPivotYKey: String
    val fgEnter: Boolean
    val bgEnter: Boolean
    if (step.phase == 0) {
        fgAngleKey = NevisConfig.KEY_TT_OPEN_MAIN_ROTATE
        fgPivotXKey = NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_X
        fgPivotYKey = NevisConfig.KEY_TT_OPEN_MAIN_PIVOT_Y
        bgAngleKey = NevisConfig.KEY_TT_OPEN_PAR_ROTATE
        bgPivotXKey = NevisConfig.KEY_TT_OPEN_PAR_PIVOT_X
        bgPivotYKey = NevisConfig.KEY_TT_OPEN_PAR_PIVOT_Y
        fgEnter = true; bgEnter = false
    } else {
        fgAngleKey = NevisConfig.KEY_TT_CLOSE_MAIN_ROTATE
        fgPivotXKey = NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_X
        fgPivotYKey = NevisConfig.KEY_TT_CLOSE_MAIN_PIVOT_Y
        bgAngleKey = NevisConfig.KEY_TT_CLOSE_PAR_ROTATE
        bgPivotXKey = NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_X
        bgPivotYKey = NevisConfig.KEY_TT_CLOSE_PAR_PIVOT_Y
        fgEnter = false; bgEnter = true
    }
    val fgAngle = get(fgAngleKey).toFloat()
    val bgAngle = get(bgAngleKey).toFloat()
    // 锚点：0=中心(0.5)，±100=±1 倍自身宽高，范围 -3x~3x，与 hook 的 pivot=0.5+offset/100 严格一致。
    val fgPivotXf = 0.5f + get(fgPivotXKey).coerceIn(-300, 300) / 100f
    val fgPivotYf = 0.5f + get(fgPivotYKey).coerceIn(-300, 300) / 100f
    val bgPivotXf = 0.5f + get(bgPivotXKey).coerceIn(-300, 300) / 100f
    val bgPivotYf = 0.5f + get(bgPivotYKey).coerceIn(-300, 300) / 100f
    val fgTransformOrigin = TransformOrigin(fgPivotXf, fgPivotYf)
    val bgTransformOrigin = TransformOrigin(bgPivotXf, bgPivotYf)
    // enter 层：角→0（mk/pk 从 0→1）；exit 层：0→角。
    val fgRot = if (fgEnter) ttLerp(fgAngle, 0f, fgKR) else ttLerp(0f, fgAngle, fgKR)
    val bgRot = if (bgEnter) ttLerp(bgAngle, 0f, bgKR) else ttLerp(0f, bgAngle, bgKR)

    // 淡变端点不透明度：与 hook 一致，4 类窗口各自独立。
    //   前景：进入 openMainAlphaFrom → 1（起点可调）；退出 1 → closeMainAlphaTo（落点可调）。
    //   下层：进入 1 → openParAlphaTo（落点可调，变暗/淡出）；退出 closeParAlphaFrom → 1（起点可调，恢复）。
    //   跨 Task 转场背景本就是黑的，下层页用自身 alpha 淡变，不再叠加 scrim 压暗遮罩。
    // 精细模式：不透明度用各自段的 alpha 曲线通道（含自身速率），不再用线性淡变倍率时钟。
    val fgAK = mainFine?.a ?: mfk
    val bgAK = parFine?.a ?: fk
    val fgFadeAlpha = if (step.phase == 0) {
        ttLerp(get(NevisConfig.KEY_TT_OPEN_MAIN_ALPHA_FROM) / 100f, 1f, fgAK)
    } else {
        ttLerp(1f, get(NevisConfig.KEY_TT_CLOSE_MAIN_ALPHA_TO) / 100f, fgAK)
    }
    val bgFadeAlpha = if (step.phase == 0) {
        ttLerp(1f, get(NevisConfig.KEY_TT_OPEN_PAR_ALPHA_TO) / 100f, bgAK)
    } else {
        ttLerp(get(NevisConfig.KEY_TT_CLOSE_PAR_ALPHA_FROM) / 100f, 1f, bgAK)
    }
    // 叠加"一轮播完隐藏"的可见性。
    val fgAlpha = if (step.fgVisible) fgFadeAlpha else 0f
    val bgAlpha = if (step.bgVisible) bgFadeAlpha else 0f
    // 溢出虚线「设备屏幕」之外的色块残影不透明度（半透明）。
    val outOfScreenScrim = 0.3f

    val screenShape = RoundedCornerShape(10.dp)
    // ★ 容器底色同步莫奈取色：与旋转/亮屏/息屏三个预览容器一致改用 surfaceContainer（随深浅色模式切换）。
    //   下方"屏幕内容区"仍用 surfaceContainerLowest 模拟黑色转场屏，不随之改动。
    val previewContainerColor = MaterialTheme.colorScheme.surfaceContainer
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(previewContainerColor)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(screenH + 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // ① 虚线屏幕之外的半透明 scrim 残影层（不裁剪）：
        //    与屏幕内两色块完全相同的位移/缩放/可见性，仅整体降低不透明度。
        //    屏幕内的部分随后被下面不透明的屏幕内容区盖住，只有溢出虚线的部分透出，
        //    直观呈现"色块滑出设备屏幕后仍留一层半透明残影"。
        Box(
            modifier = Modifier
                .size(width = screenW, height = screenH),
            contentAlignment = Alignment.Center,
        ) {
            // 下层 / 视差窗口残影：旋转与缩放共用下层锚点。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = bgX.dp, y = bgY.dp)
                    .graphicsLayer {
                        transformOrigin = bgTransformOrigin
                        alpha = bgAlpha * outOfScreenScrim
                        scaleX = bgS; scaleY = bgS; rotationZ = bgRot
                    }
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
            // 前景 / 主角窗口残影：旋转与缩放共用前景锚点。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = fgX.dp, y = fgY.dp)
                    .graphicsLayer {
                        transformOrigin = fgTransformOrigin
                        alpha = fgAlpha * outOfScreenScrim
                        scaleX = fgS; scaleY = fgS; rotationZ = fgRot
                    }
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        // ② 屏幕内容区：裁剪到屏幕边缘，不透明底色盖住屏幕内残影；两个卡片 fillMaxSize 填满，尺寸完全一致。
        Box(
            modifier = Modifier
                .size(width = screenW, height = screenH)
                .clip(screenShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.Center,
        ) {
            // 下层 / 视差窗口（背景色块）：alpha 随可见性，缩放/旋转共用下层锚点。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = bgX.dp, y = bgY.dp)
                    .graphicsLayer {
                        transformOrigin = bgTransformOrigin
                        alpha = bgAlpha; scaleX = bgS; scaleY = bgS; rotationZ = bgRot
                    }
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    bgBlock,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            // 前景 / 主角窗口（主色块，绘制在上层）：alpha 随可见性，缩放/旋转共用前景锚点。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = fgX.dp, y = fgY.dp)
                    .graphicsLayer {
                        transformOrigin = fgTransformOrigin
                        alpha = fgAlpha; scaleX = fgS; scaleY = fgS; rotationZ = fgRot
                    }
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    fgBlock,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        // 虚线屏幕边框（绘制在卡片之上，不被裁剪）
        val outlineColor = MaterialTheme.colorScheme.outline
        Box(
            modifier = Modifier
                .size(width = screenW, height = screenH)
                .drawBehind {
                    drawRoundRect(
                        color = outlineColor,
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f),
                        ),
                    )
                },
        )
        // 锚点标记：画在虚线边框与残影遮罩之上（层级最高），但仍受外层容器 clip 裁切，溢出边框即不显示（对齐 hook）。
        // 共有 4 个锚点（4 段各一），每相位只显示当前对应的两个（key 随 step.phase 切换）：
        //   进入 phase0 → 前景=新页起点(OPEN_MAIN)、下层=旧页视差(OPEN_PAR)；
        //   退出 phase1 → 前景=当前页落点(CLOSE_MAIN)、下层=下层页视差(CLOSE_PAR)。
        // 位置 = 卡片中心 + 本层位移(bgX/bgY、fgX/fgY) + 相对中心的锚点偏移，
        // 与 hook 的 M=T·R·S 语义一致：位移整体搬走窗口并带走锚点，锚点自身调节不受位移影响。
        // 绘制顺序：先下层(bg)后前景(fg) → 前景页锚点在上层页锚点之上；二者都在残影遮罩之上。
        // 按莫奈色染色：下层锚点=secondaryContainer，前景锚点=primary，各加 onXxx 高光细边防同色撞色。
        Box(
            Modifier.offset(
                x = bgX.dp + screenW * (bgPivotXf - 0.5f),
                y = bgY.dp + screenH * (bgPivotYf - 0.5f),
            ).size(13.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .border(2.dp, MaterialTheme.colorScheme.onSecondaryContainer, CircleShape)
        )
        Box(
            Modifier.offset(
                x = fgX.dp + screenW * (fgPivotXf - 0.5f),
                y = fgY.dp + screenH * (fgPivotYf - 0.5f),
            ).size(13.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
        )
    } // end 屏幕框 Box

        // 预览控制栏（左下角）：暂停/播放 + 横竖屏切换，全部 MD 图标。
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { playing = !playing }) {
                Icon(
                    painter = painterResourceCompat(
                        id = if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow
                    ),
                    contentDescription = if (playing) pauseLabel else playLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = { landscape = !landscape }) {
                Icon(
                    painter = painterResourceCompat(id = R.drawable.ic_screen_rotation),
                    contentDescription = rotateLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    } // end 外层 Column
}

/** 单段曲线的实际时长（ms）：固定 1~2000（跨 Task 动画已取消「跟随系统」档）。供曲线与淡变共用同一口径。 */
private fun ttPreviewDurationMs(duration: Int): Int = duration.coerceIn(1, 2000)

/** 由单段贝塞尔曲线配置构造 Compose 动画规格：tween(Easing)。 */
private fun ttPreviewSpec(
    bx1: Int, by1: Int, bx2: Int, by2: Int, duration: Int,
): AnimationSpec<Float> {
    val durMs = ttPreviewDurationMs(duration)
    val cx1 = if (bx1 < 0) EasingCurve.DEFAULT_X1 / 100f else bx1 / 100f
    val cy1 = if (by1 < 0) EasingCurve.DEFAULT_START / 100f else by1 / 100f
    val cx2 = if (bx2 < 0) EasingCurve.DEFAULT_X2 / 100f else bx2 / 100f
    val cy2 = if (by2 < 0) EasingCurve.DEFAULT_END / 100f else by2 / 100f
    return tween<Float>(durationMillis = durMs, easing = CubicBezierEasing(cx1, cy1, cx2, cy2))
}

private fun ttLerp(a: Float, b: Float, k: Float): Float = a + (b - a) * k

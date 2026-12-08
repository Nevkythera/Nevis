package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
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
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.FineCurveLabels
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.HighlightSwitchCard
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.StableEntry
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
 * 「自定义旋转动画」三级页（系统界面 → 动画 → 旋转动画；hook 在 system_server）。
 *
 * 完全独立的一套参数（KEY_RA_* / ra_ 前缀），与「自定义跨activity动画」(at_) 作用域物理分离：
 * 本功能只负责**屏幕方向变化**时的整屏旋转，门控 [NevisConfig.KEY_CUSTOM_ROTATION_ANIM]；
 * hook 挂在 AnimationUtils#loadAnimation (ScreenRotationHooks)，白名单命中 screen_rotate_* 才替换。
 * 【修复 v0.4.51】曾有一个 RotationTransitHooks 与 at_ 同挂 transits 6/7（跨 Activity 打开/关闭）
 * 并令 at_ 让位，导致旋转开关一开就把自定义跨activity动画覆盖；该 hook 已撤销注册，不再生效。
 *
 * ## 配置结构（90/180 × enter/exit = 4 段）
 * 系统旋转由 DisplayContent.deltaRotation 判定方向（from→to 自动含 ±90/±180 符号），我们只做
 * 「相对目标角度的偏移」。拆成 4 段，每段一层、6 个数值滑块 + 1 条独立贝塞尔曲线：
 *  - 90°进入层(S90E)：新方向显示层，原生 ±90→0；起点可调（位移/缩放/旋转/淡变）→ 回正原生。
 *  - 90°退出层(S90X)：旧截图层，原生 0→∓90；回正原生 → 落点可调。
 *  - 180°进入层(S180E) / 180°退出层(S180X)：同上，作用于 180° 两条。
 * 旋转角已是绝对角度（度），不再叠加系统默认的 ±90/±180；hook 内乘系统方向符号
 * （正数跟随系统方向、负数反向），另一端固定回正 0°。
 * 位移单位=屏幕倍率（100=1.00x=满屏），X 按屏宽、Y 按屏高；锚点倍率范围 -3x~3x。颜色暂不处理。
 *
 * 数值子项与 ConfigStore 解耦：编辑只改页面草稿 [DraftStore]，预览实时跟随；
 * 底部「应用/撤销」FAB 才把草稿直写 committed，hook 实时读、立即生效。
 */
class RotationAnimActivity : ComponentActivity() {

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
                RotationAnimPage(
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
                Intent(context, RotationAnimActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

/** 一段（90/180 × enter/exit）的 11 个偏好键。 */
private data class RaSegKeys(
    val fromX: String, val fromY: String, val scale: String, val rotate: String,
    val alpha: String, val fade: String,
    val bx1: String, val by1: String, val bx2: String, val by2: String, val dur: String,
    val pivotX: String, val pivotY: String,
)

@Composable
private fun RotationAnimPage(
    config: ConfigStore,
    highlightKey: String?,
    onBack: () -> Unit,
) {
    val masterEnabled by config.customRotationAnim
    val followSystem = stringResource(R.string.app_launch_blur_system)
    val masterSwitchLabel = if (masterEnabled) {
        stringResource(R.string.ra_master_on)
    } else {
        stringResource(R.string.ra_master_off)
    }

    fun ratioText(v: Int) = String.format(java.util.Locale.US, "%.2fx", v / 100f)
    fun degreeText(v: Int) = String.format(java.util.Locale.US, "%d°", v)

    // ============ 数值草稿层（与 ConfigStore 解耦，直写 committed）============
    val repo = XposedRepo.getInstance(LocalContext.current)
    // 4 段精细调节前缀，与 hook（ScreenRotationHooks）的 "ra_" + seg.lowercase() 严格同构。
    val fineLabels = rememberFineCurveLabels()
    val raFineDefaults = mapOf(
        "ra_s90e" to config.raS90EDur.value,
        "ra_s90x" to config.raS90XDur.value,
        "ra_s180e" to config.raS180EDur.value,
        "ra_s180x" to config.raS180XDur.value,
    )
    val draft = rememberDraftStore(repo) {
        config.rotationDraftValues() + FineCurve.draftValues(repo, raFineDefaults)
    }
    var customized by remember { mutableStateOf(config.raCustomized.value) }
    fun raSet(key: String, value: Int) {
        draft.set(key, value)
        customized = true
    }

    val editActions = EditActions(
        onApply = {
            draft.applyAll()
            repo.setBoolean(NevisConfig.KEY_RA_CUSTOMIZED, customized)
            config.raPreset.value = draft[NevisConfig.KEY_RA_PRESET]
            config.raCustomized.value = customized
        },
        onRevert = {
            draft.revertAll()
            customized = config.raCustomized.value
        },
        dirty = draft.anyDirty || customized != config.raCustomized.value,
    )

    val preset = draft[NevisConfig.KEY_RA_PRESET]
    // 两档模板：0=大风车、1=「缩放」（0.4.76 导出，值见 ConfigStore.raPresetValues）。
    // 显示位置↔真实 preset 值一致（无需映射）。
    val presetNames = listOf(
        stringResource(R.string.ra_preset_system), // 位置 0：大风车模板
        stringResource(R.string.ra_preset_enhanced), // 位置 1：缩放
    )
    val presetDesc = if (customized) {
        stringResource(R.string.ra_customized)
    } else {
        presetNames.getOrElse(preset) { presetNames.firstOrNull().orEmpty() }
    }

    // 4 段 UI 描述（与 ScreenRotationHooks 的分段选择严格一一对应）。
    val s90e = RaSegKeys(
        NevisConfig.KEY_RA_S90E_FROM_X, NevisConfig.KEY_RA_S90E_FROM_Y,
        NevisConfig.KEY_RA_S90E_SCALE, NevisConfig.KEY_RA_S90E_ROTATE,
        NevisConfig.KEY_RA_S90E_ALPHA, NevisConfig.KEY_RA_S90E_FADE,
        NevisConfig.KEY_RA_S90E_BX1, NevisConfig.KEY_RA_S90E_BY1,
        NevisConfig.KEY_RA_S90E_BX2, NevisConfig.KEY_RA_S90E_BY2,
        NevisConfig.KEY_RA_S90E_DUR,
        NevisConfig.KEY_RA_S90E_PIVOT_X, NevisConfig.KEY_RA_S90E_PIVOT_Y,
    )
    val s90x = RaSegKeys(
        NevisConfig.KEY_RA_S90X_FROM_X, NevisConfig.KEY_RA_S90X_FROM_Y,
        NevisConfig.KEY_RA_S90X_SCALE, NevisConfig.KEY_RA_S90X_ROTATE,
        NevisConfig.KEY_RA_S90X_ALPHA, NevisConfig.KEY_RA_S90X_FADE,
        NevisConfig.KEY_RA_S90X_BX1, NevisConfig.KEY_RA_S90X_BY1,
        NevisConfig.KEY_RA_S90X_BX2, NevisConfig.KEY_RA_S90X_BY2,
        NevisConfig.KEY_RA_S90X_DUR,
        NevisConfig.KEY_RA_S90X_PIVOT_X, NevisConfig.KEY_RA_S90X_PIVOT_Y,
    )
    val s180e = RaSegKeys(
        NevisConfig.KEY_RA_S180E_FROM_X, NevisConfig.KEY_RA_S180E_FROM_Y,
        NevisConfig.KEY_RA_S180E_SCALE, NevisConfig.KEY_RA_S180E_ROTATE,
        NevisConfig.KEY_RA_S180E_ALPHA, NevisConfig.KEY_RA_S180E_FADE,
        NevisConfig.KEY_RA_S180E_BX1, NevisConfig.KEY_RA_S180E_BY1,
        NevisConfig.KEY_RA_S180E_BX2, NevisConfig.KEY_RA_S180E_BY2,
        NevisConfig.KEY_RA_S180E_DUR,
        NevisConfig.KEY_RA_S180E_PIVOT_X, NevisConfig.KEY_RA_S180E_PIVOT_Y,
    )
    val s180x = RaSegKeys(
        NevisConfig.KEY_RA_S180X_FROM_X, NevisConfig.KEY_RA_S180X_FROM_Y,
        NevisConfig.KEY_RA_S180X_SCALE, NevisConfig.KEY_RA_S180X_ROTATE,
        NevisConfig.KEY_RA_S180X_ALPHA, NevisConfig.KEY_RA_S180X_FADE,
        NevisConfig.KEY_RA_S180X_BX1, NevisConfig.KEY_RA_S180X_BY1,
        NevisConfig.KEY_RA_S180X_BX2, NevisConfig.KEY_RA_S180X_BY2,
        NevisConfig.KEY_RA_S180X_DUR,
        NevisConfig.KEY_RA_S180X_PIVOT_X, NevisConfig.KEY_RA_S180X_PIVOT_Y,
    )
    FeatureSubPage(
        scope = ScopeTarget.SYSTEM_SERVER,
        titleRes = R.string.entry_rotation_anim_title,
        onBack = onBack,
        highlightKey = highlightKey,
        editActions = editActions,
        afterLeadingContent = {
            // ===== 总门控高亮开关 =====
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                entry(NevisConfig.KEY_CUSTOM_ROTATION_ANIM) {
                    HighlightSwitchCard(
                        title = masterSwitchLabel,
                        checked = masterEnabled,
                        onCheckedChange = config::setCustomRotationAnim,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            AnimatedVisibility(
                visible = masterEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    // ===== 动画预览 =====
                    SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                        entry("ra_preview") {
                            RotationPreview(s90e, s90x, s180e, s180x, draft, draft::get)
                        }
                    }

                    // ===== 预设模板组 =====
                    SplicedColumnGroup(
                        title = stringResource(R.string.group_ra_preset),
                        highlightKey = highlightKey,
                    ) {
                        entry(NevisConfig.KEY_RA_PRESET) {
                            ChoiceWidget(
                                title = stringResource(R.string.ra_preset),
                                description = presetDesc,
                                selectedIndex = preset,
                                options = presetNames,
                                onSelect = { idx ->
                                    draft.setAll(ConfigStore.raPresetValues(idx))
                                    draft.set(NevisConfig.KEY_RA_PRESET, idx)
                                    customized = false
                                },
                                showCurrentValue = false,
                                reserveLeadingSlot = false,
                                dialogSelectedIndex = if (customized) -1 else preset,
                            )
                        }
                    }

                    // ===== 2 组数值（90° / 180°）：每组含进入 6 滑块 + 退出 6 滑块 =====
                    // 进入用「起点·×」标签、退出用「落点·×」标签，同组内靠标签区分。
                    SplicedColumnGroup(title = stringResource(R.string.group_ra_90), highlightKey = highlightKey) {
                        // 锚点已按进入/退出解藕，各自排在本段滑块组内。
                        raSegSliders("ra_s90e", s90e, true, draft, ::raSet, ::ratioText, ::degreeText)
                        raSegSliders("ra_s90x", s90x, false, draft, ::raSet, ::ratioText, ::degreeText)
                    }
                    SplicedColumnGroup(title = stringResource(R.string.group_ra_180), highlightKey = highlightKey) {
                        raSegSliders("ra_s180e", s180e, true, draft, ::raSet, ::ratioText, ::degreeText)
                        raSegSliders("ra_s180x", s180x, false, draft, ::raSet, ::ratioText, ::degreeText)
                    }

                    // ===== 4 组动画曲线：分别对应 90°进入 / 90°退出 / 180°进入 / 180°退出 =====
                    // 每组先给「总体/精细」分段开关：总体=原单曲线 + 时长；精细=总时长 + 5 路解藕曲线（速率≤1x）。
                    SplicedColumnGroup(title = stringResource(R.string.group_ra_s90e), highlightKey = highlightKey) {
                        raCurveGroup("ra_s90e", s90e, draft, ::raSet, fineLabels, followSystem)
                    }
                    SplicedColumnGroup(title = stringResource(R.string.group_ra_s90x), highlightKey = highlightKey) {
                        raCurveGroup("ra_s90x", s90x, draft, ::raSet, fineLabels, followSystem)
                    }
                    SplicedColumnGroup(title = stringResource(R.string.group_ra_s180e), highlightKey = highlightKey) {
                        raCurveGroup("ra_s180e", s180e, draft, ::raSet, fineLabels, followSystem)
                    }
                    SplicedColumnGroup(title = stringResource(R.string.group_ra_s180x), highlightKey = highlightKey) {
                        raCurveGroup("ra_s180x", s180x, draft, ::raSet, fineLabels, followSystem)
                    }
                }
            }
        }, // end afterLeadingContent
    )
}

/** 单段内的 2 锚点 + 6 数值滑块（receiver 为 SplicedColumnGroup 作用域）。曲线已抽离为独立组。 */
private fun MutableList<StableEntry>.raSegSliders(
    prefix: String,
    keys: RaSegKeys,
    isEnter: Boolean,
    draft: DraftStore,
    set: (String, Int) -> Unit,
    ratioText: (Int) -> String,
    degreeText: (Int) -> String,
) {
    // 本段专属锚点（进入/退出已解藕），旋转与缩放共用；排在本段最前。
    // 标题按进入「起点」/ 退出「落点」区分，倍率范围 -3x~3x（存 -300~300，/100 得倍率）。
    val pivotXLabel = if (isEnter) R.string.ra_pivot_x_e else R.string.ra_pivot_x_x
    val pivotYLabel = if (isEnter) R.string.ra_pivot_y_e else R.string.ra_pivot_y_x
    raSlider(keys.pivotX, pivotXLabel, R.string.ra_desc_pivot,
        -300f..300f, ratioText, draft, set)
    raSlider(keys.pivotY, pivotYLabel, R.string.ra_desc_pivot,
        -300f..300f, ratioText, draft, set)

    val fromXLabel = if (isEnter) R.string.ra_from_x_e else R.string.ra_from_x_x
    val fromYLabel = if (isEnter) R.string.ra_from_y_e else R.string.ra_from_y_x
    val scaleLabel = if (isEnter) R.string.ra_scale_e else R.string.ra_scale_x
    val rotateLabel = if (isEnter) R.string.ra_rotate_e else R.string.ra_rotate_x
    val alphaLabel = if (isEnter) R.string.ra_alpha_e else R.string.ra_alpha_x
    val fadeLabel = if (isEnter) R.string.ra_fade_e else R.string.ra_fade_x

    raSlider(keys.fromX, fromXLabel, R.string.ra_desc_from_x,
        -200f..200f, ratioText, draft, set)
    raSlider(keys.fromY, fromYLabel, R.string.ra_desc_from_y,
        -200f..200f, ratioText, draft, set)
    raSlider(keys.scale, scaleLabel, R.string.ra_desc_scale,
        30f..200f, ratioText, draft, set)
    raSlider(keys.rotate, rotateLabel, R.string.ra_rotate_desc,
        -180f..180f, degreeText, draft, set)
    raSlider(keys.alpha, alphaLabel, R.string.ra_desc_alpha,
        0f..100f, { "${it}%" }, draft, set)
    // 淡变速率只在「总体」模式有意义（不透明度走线性 + 倍率）；精细模式下不透明度有独立曲线与速率，
    // 与其余 4 个动画一致地隐藏本卡片，避免两组并存产生歧义。
    // 恒注册 + visible 切换 → SegmentedColumn 播放展开/收起动画。
    raSlider(keys.fade, fadeLabel, R.string.ra_desc_fade,
        1f..100f, ratioText, draft, set, visible = !fineIsFine(draft, prefix))
}

/** 单个滑块 entry。 */
private fun MutableList<StableEntry>.raSlider(
    key: String,
    titleRes: Int,
    descRes: Int,
    range: ClosedFloatingPointRange<Float>,
    valueText: (Int) -> String,
    draft: DraftStore,
    set: (String, Int) -> Unit,
    /** 恒注册卡片、用 visible 切换以触发 SegmentedColumn 的展开/收起动画。 */
    visible: Boolean = true,
) {
    entry(key, visible = visible) {
        SliderWidget(
            title = stringResource(titleRes),
            description = stringResource(descRes),
            value = draft[key].toFloat(),
            valueRange = range,
            valueText = valueText(draft[key]),
            onValueChange = { set(key, it.toInt()) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 单段曲线组：先「总体 / 精细」分段开关，再按模式二选一渲染。
 *  - 总体：原有单贝塞尔 + 时长（[raCurveEntry]，行为完全不变）；
 *  - 精细：总动画时长卡片（开关正下方）+ 5 路独立曲线（X/Y/缩放/旋转/不透明度），
 *    每路时长滑块改为「占满总时长的速率」，最高 1x（[addFineEntries]）。
 */
private fun MutableList<StableEntry>.raCurveGroup(
    prefix: String,
    keys: RaSegKeys,
    draft: DraftStore,
    set: (String, Int) -> Unit,
    labels: FineCurveLabels,
    followSystem: String,
) {
    addFineModeSwitch(prefix, draft, set, labels)
    // 两模式卡片恒注册、靠 visible 切换触发 SegmentedColumn 的展开/收起动画。
    raCurveEntry(keys.bx1, keys.by1, keys.bx2, keys.by2, keys.dur, draft, set, followSystem,
        visible = !fineIsFine(draft, prefix))
    addFineEntries(prefix, draft, set, labels, visible = fineIsFine(draft, prefix))
}

/** 单段曲线 entry（贝塞尔编辑器 + 固定 1~2000ms 时长）。 */
private fun MutableList<StableEntry>.raCurveEntry(
    bx1Key: String, by1Key: String, bx2Key: String, by2Key: String, durKey: String,
    draft: DraftStore,
    set: (String, Int) -> Unit,
    followSystem: String,
    /** 恒注册卡片、用 visible 切换以触发 SegmentedColumn 的展开/收起动画。 */
    visible: Boolean = true,
) {
    entry(durKey, visible = visible) {
        CurveEditorWidget(
            title = stringResource(R.string.at_bezier),
            description = stringResource(R.string.at_bezier_desc),
            start = draft[by1Key], end = draft[by2Key],
            x1 = draft[bx1Key], x2 = draft[bx2Key],
            duration = draft[durKey].coerceIn(1, 2000),
            onStartChange = { set(by1Key, it) }, onEndChange = { set(by2Key, it) },
            onX1Change = { set(bx1Key, it) }, onX2Change = { set(bx2Key, it) },
            onDurationChange = { set(durKey, it) },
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

// ===== 预览 =====

/** 离散步进状态：phase=0 演 90° 旋转、phase=1 演 180° 旋转；dirSign 每轮翻转实现顺/逆时针交替。 */
private data class RotStep(val phase: Int, val dirSign: Float)
/** 一帧原子渲染状态。scrimK：轮次切换遮罩透明度，0=透明、1=纯容器色（莫奈）。
 *  fineMainK / fineParK：精细模式下进入层/退出层的 5 路独立进度（null=总体模式，走 mainK/parK 统一进度）。 */
private data class RotFrame(
    val step: RotStep, val mainK: Float, val parK: Float, val fadeK: Float, val mainFadeK: Float,
    val scrimK: Float,
    val fineMainK: FineCurve.Progress? = null,
    val fineParK: FineCurve.Progress? = null,
)

@Composable
private fun RotationPreview(
    s90e: RaSegKeys, s90x: RaSegKeys, s180e: RaSegKeys, s180x: RaSegKeys,
    draft: DraftStore,
    get: (String) -> Int,
) {
    val fgBlock = stringResource(R.string.ra_preview_fg)
    val bgBlock = stringResource(R.string.ra_preview_bg)
    val pauseLabel = stringResource(R.string.at_preview_pause)
    val playLabel = stringResource(R.string.at_preview_play)
    val rotateLabel = stringResource(R.string.at_preview_rotate)
    val phase90Label = stringResource(R.string.ra_preview_phase_90)
    val phase180Label = stringResource(R.string.ra_preview_phase_180)

    var playing by remember { mutableStateOf(true) }
    // 分段按钮：0=演 90° 旋转、1=演 180° 旋转；只播放选中的一场。
    var selectedPhase by remember { mutableStateOf(0) }
    val initialLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    var landscape by remember { mutableStateOf(initialLandscape) }

    // 任一预览相关数值变化即重启动画，保证所见即所得；锚点已并入各段 keys。
    // 精细模式的键不在 RaSegKeys 里（程序生成），追加到 spec 里才会跟随编辑重启。
    val allSegs = listOf("ra_s90e" to s90e, "ra_s90x" to s90x, "ra_s180e" to s180e, "ra_s180x" to s180x)
    val specBase = allSegs.joinToString("|") { (pfx, k) ->
        listOf(k.bx1, k.by1, k.bx2, k.by2, k.dur, k.scale, k.rotate, k.alpha, k.fade, k.fromX, k.fromY,
            k.pivotX, k.pivotY).joinToString(",") { get(it).toString() } +
            "," + FineCurve.allKeys(pfx).joinToString(",") { get(it).toString() }
    }

    val mainT = remember { Animatable(0f) }
    val parT = remember { Animatable(0f) }
    val fadeT = remember { Animatable(0f) }
    val mainFadeT = remember { Animatable(0f) }
    // ★ 轮次切换黑幕 scrim：播放完后淡入到纯黑 → 全黑下切下一个动画首帧 → 淡出。
    val scrimT = remember { Animatable(0f) }
    val stepRef = remember { mutableStateOf(RotStep(selectedPhase, 1f)) }
    val frame = remember { mutableStateOf(RotFrame(stepRef.value, 0f, 0f, 0f, 0f, 0f)) }
    // 切换分段（selectedPhase）或任一数值变化都重启播放。
    val specKey = specBase + "|phase=" + selectedPhase.toString()

    LaunchedEffect(specKey) {
        launch {
            // 精细模式：两层的 5 路独立进度按各自前缀实时求值；总体模式保持旧通道（null）。
            val fineEnterPfx = if (selectedPhase == 0) "ra_s90e" else "ra_s180e"
            val fineExitPfx = if (selectedPhase == 0) "ra_s90x" else "ra_s180x"
            snapshotFlow {
                RotFrame(
                    stepRef.value, mainT.value, parT.value, fadeT.value, mainFadeT.value, scrimT.value,
                    fineMainK = if (fineIsFine(draft, fineEnterPfx)) {
                        FineCurve.progressAt(mainT.value, get, fineEnterPfx)
                    } else {
                        null
                    },
                    fineParK = if (fineIsFine(draft, fineExitPfx)) {
                        FineCurve.progressAt(parT.value, get, fineExitPfx)
                    } else {
                        null
                    },
                )
            }.collect { frame.value = it }
        }
        // ★ 播放节拍：
        //   播放 → 等 200ms → 500ms 黑幕淡入到纯黑 →【全黑下静默切下一场首帧】→
        //   500ms 黑幕淡出 → 等 200ms → 播放 → …。
        //   切换藏在纯黑期，用户看不到「跳回起点」；黑幕只覆盖动画预览区，不盖下方控制按钮。
        // 重启（specKey 变化）时先归零到干净首帧，scrim 归透明，避免残留上轮末态。
        scrimT.snapTo(0f)
        mainT.snapTo(0f); parT.snapTo(0f); fadeT.snapTo(0f); mainFadeT.snapTo(0f)
        stepRef.value = RotStep(selectedPhase, 1f)
        var clockwise = true
        while (true) {
            // ① 播放这一场（首帧已在上一轮纯黑期设好；首轮为上面的干净首帧）。
            while (!playing) delay(40)
            // 只播放分段按钮选中的那一场：90° 或 180°；进入层+退出层同场同时播放。
            val p = selectedPhase
            val enter = if (p == 0) s90e else s180e
            val exit = if (p == 0) s90x else s180x
            val mainSpec = previewSpec(get(enter.bx1), get(enter.by1), get(enter.bx2), get(enter.by2), get(enter.dur))
            val parSpec = previewSpec(get(exit.bx1), get(exit.by1), get(exit.bx2), get(exit.by2), get(exit.dur))
            val mainDur = get(enter.dur).coerceIn(1, 2000)
            val parDur = get(exit.dur).coerceIn(1, 2000)
            val mainFadeMs = (mainDur * get(enter.fade).coerceIn(1, 100) / 100f).toInt().coerceAtLeast(1)
            val fadeMs = (parDur * get(exit.fade).coerceIn(1, 100) / 100f).toInt().coerceAtLeast(1)
            val mainFadeSpec = tween<Float>(durationMillis = mainFadeMs, easing = LinearEasing)
            val fadeSpec = tween<Float>(durationMillis = fadeMs, easing = LinearEasing)
            // 精细模式：时钟走「总动画时长」的线性 tween，5 路曲线与速率在 snapshotFlow 里换算，
            // 不透明度不再用线性倍率时钟（与 hook 同构：各维度自己决定何时到终值）。
            val mainIsFine = fineIsFine(draft, if (p == 0) "ra_s90e" else "ra_s180e")
            val exitIsFine = fineIsFine(draft, if (p == 0) "ra_s90x" else "ra_s180x")
            val mainTotal = get(FineCurve.totalDurKey(if (p == 0) "ra_s90e" else "ra_s180e"))
                .coerceIn(1, 2000)
            val exitTotal = get(FineCurve.totalDurKey(if (p == 0) "ra_s90x" else "ra_s180x"))
                .coerceIn(1, 2000)
            val mainClockSpec = if (mainIsFine) {
                tween<Float>(durationMillis = mainTotal, easing = LinearEasing)
            } else {
                mainSpec
            }
            val exitClockSpec = if (exitIsFine) {
                tween<Float>(durationMillis = exitTotal, easing = LinearEasing)
            } else {
                parSpec
            }
            awaitAll(
                async { mainT.animateTo(1f, animationSpec = mainClockSpec) },
                async { parT.animateTo(1f, animationSpec = exitClockSpec) },
                async { fadeT.animateTo(1f, animationSpec = if (exitIsFine) exitClockSpec else fadeSpec) },
                async { mainFadeT.animateTo(1f, animationSpec = if (mainIsFine) mainClockSpec else mainFadeSpec) },
            )
            // ② 播完等 200ms，停在落点。
            delay(200)
            while (!playing) delay(40)
            // ③ 500ms 黑幕淡入到纯黑。
            scrimT.animateTo(1f, animationSpec = tween<Float>(durationMillis = 500, easing = LinearEasing))
            // ④ 全黑下静默切下一场首帧：翻转方向、归零到起始态、刷新帧数据。
            clockwise = !clockwise
            stepRef.value = RotStep(p, if (clockwise) 1f else -1f)
            mainT.snapTo(0f); parT.snapTo(0f); fadeT.snapTo(0f); mainFadeT.snapTo(0f)
            // ⑤ 500ms 黑幕淡出，露出下一场首帧。
            scrimT.animateTo(0f, animationSpec = tween<Float>(durationMillis = 500, easing = LinearEasing))
            // ⑥ 再等 200ms 后进入下一轮。
            delay(200)
        }
    }

    // 渲染后再次读取终值即可（specKey 变化会重建 LaunchedEffect）。
    val fineEnterPfx = if (selectedPhase == 0) "ra_s90e" else "ra_s180e"
    val fineExitPfx = if (selectedPhase == 0) "ra_s90x" else "ra_s180x"
    val enterIsFine = fineIsFine(draft, fineEnterPfx)
    val exitIsFine = fineIsFine(draft, fineExitPfx)

    val mk = frame.value.mainK; val pk = frame.value.parK
    val fk = frame.value.fadeK; val mfk = frame.value.mainFadeK
    val fineMain = frame.value.fineMainK
    val finePar = frame.value.fineParK
    val phase = frame.value.step.phase
    val scrimK = frame.value.scrimK
    // dirSign 为预览模拟的系统方向：每轮 ±1 翻转，展示顺/逆时针两种旋转；与 hook 的
    // 系统方向符号语义一致（正数配置跟随系统方向）。
    val dirSign = frame.value.step.dirSign
    val enter = if (phase == 0) s90e else s180e
    val exit = if (phase == 0) s90x else s180x
    // 锚点已解藕：进入层用进入段、退出层用退出段各自的锚点，互不影响。
    // 相对自身中心的倍率偏移 0=中心(0.5)，范围 -3x~3x，与 hook 的 pivot=0.5+offset/100 严格一致。
    val enterPivotXf = 0.5f + get(enter.pivotX).coerceIn(-300, 300) / 100f
    val enterPivotYf = 0.5f + get(enter.pivotY).coerceIn(-300, 300) / 100f
    val exitPivotXf = 0.5f + get(exit.pivotX).coerceIn(-300, 300) / 100f
    val exitPivotYf = 0.5f + get(exit.pivotY).coerceIn(-300, 300) / 100f
    val enterAnchor = TransformOrigin(enterPivotXf, enterPivotYf)
    val exitAnchor = TransformOrigin(exitPivotXf, exitPivotYf)

    val configuration = LocalConfiguration.current
    val deviceW = configuration.screenWidthDp.coerceAtLeast(1).toFloat()
    val deviceH = configuration.screenHeightDp.coerceAtLeast(1).toFloat()
    val deviceAspect = deviceH / deviceW
    val aspect = if (landscape) 1f / deviceAspect else deviceAspect
    val screenWF = 132f
    val screenHF = (screenWF * aspect).coerceIn(50f, 320f)
    val screenW = screenWF.dp
    val screenH = screenHF.dp

    // 进入层：起点带绝对角度（不再叠加系统默认 ±90/±180，正数乘 dirSign 跟随系统方向）→ 回正目标。
    // 精细模式下 X/Y/缩放/旋转/不透明度各用自己的进度通道（各含自身速率，≤总时长某比例）。
    val enterPX = fineMain?.x ?: mk
    val enterPY = fineMain?.y ?: mk
    val enterPS = fineMain?.s ?: mk
    val enterPR = fineMain?.r ?: mk
    val enterPA = fineMain?.a ?: mfk
    val fgRot = lerp(get(enter.rotate).toFloat() * dirSign, 0f, enterPR)
    val fgX = lerp(get(enter.fromX) / 100f * screenWF, 0f, enterPX)
    val fgY = lerp(get(enter.fromY) / 100f * screenHF, 0f, enterPY)
    val fgS = lerp(get(enter.scale) / 100f, 1f, enterPS)
    val fgA = lerp(get(enter.alpha) / 100f, 1f, enterPA)

    // 退出层：回正（旋转 0）→ 落点绝对角度（同样不叠加系统默认，乘系统方向符号）。
    // ★ 与 ScreenRotationHooks 严格一致：退出层角度乘 sign(nativeTo)（与进入层反向），
    //   故落点 = -get(exit.rotate) × dirSign；dirSign 每轮翻转 → 顺/逆时针交替。
    val exitPX = finePar?.x ?: pk
    val exitPY = finePar?.y ?: pk
    val exitPS = finePar?.s ?: pk
    val exitPR = finePar?.r ?: pk
    val exitPA = finePar?.a ?: fk
    val bgRot = lerp(0f, -get(exit.rotate).toFloat() * dirSign, exitPR)
    val bgX = lerp(0f, get(exit.fromX) / 100f * screenWF, exitPX)
    val bgY = lerp(0f, get(exit.fromY) / 100f * screenHF, exitPY)
    val bgS = lerp(1f, get(exit.scale) / 100f, exitPS)
    val bgA = lerp(1f, get(exit.alpha) / 100f, exitPA)

    val outOfScreenScrim = 0.3f

    val screenShape = RoundedCornerShape(10.dp)
    // 容器底色 + 轮次切换 scrim 共用同一莫奈色：浅/深色模式自动适配。scrim 取容器同色后，
    //   淡入到不透明时整块容器（含四周 padding）被完全盖满，四周不再有遗漏边框。
    val previewContainerColor = MaterialTheme.colorScheme.surfaceContainer
    // ★ 裁切对齐 hook：外层容器用 clip(shape) 裁切其内所有子元素（锚点标记、残影、虚线框、
    //   色块），容器边框之外一律不显示 —— 与实际 hook 中「屏幕外不可见」一致（0.4.68 改回）。
    //   锚点定位严格按 hook 语义：pivot=0.5+offset/100，不动点相对中心偏移 offset/100×自身卡片
    //   宽高，且随位移(fgX/bgX)整体搬走；超出容器边框时由 clip 裁掉（见下方锚点注释）。
    // padding 从容器 Column 下移到动画 Box：scrim 的 matchParentSize 因而覆盖含 padding 的整块预览区。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(previewContainerColor),
    ) {
        // ★ 无 padding 的外层 wrapper：作为 scrim 的 matchParentSize 基准。
        //   之前 scrim 挂在带 padding 的动画 Box 内，matchParentSize 只覆盖内容区，
        //   动画色块溢出到 padding 环时盖不住。wrapper 无 padding，
        //   scrim 提到这一层即可连同四周 padding 一起盖满；控制栏 Row 在 wrapper 之外不受遮挡。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(screenH + 26.dp),
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            // 残影层
            Box(Modifier.size(width = screenW, height = screenH), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().offset(x = bgX.dp, y = bgY.dp).graphicsLayer {
                    transformOrigin = exitAnchor
                    alpha = bgA * outOfScreenScrim; scaleX = bgS; scaleY = bgS; rotationZ = bgRot
                }.background(MaterialTheme.colorScheme.secondaryContainer))
                Box(Modifier.fillMaxSize().offset(x = fgX.dp, y = fgY.dp).graphicsLayer {
                    transformOrigin = enterAnchor
                    alpha = fgA * outOfScreenScrim; scaleX = fgS; scaleY = fgS; rotationZ = fgRot
                }.background(MaterialTheme.colorScheme.primary))
            }
            // 屏幕内容
            Box(Modifier.size(width = screenW, height = screenH).clip(screenShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().offset(x = bgX.dp, y = bgY.dp).graphicsLayer {
                    transformOrigin = exitAnchor
                    alpha = bgA; scaleX = bgS; scaleY = bgS; rotationZ = bgRot
                }.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                    Text(bgBlock, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Box(Modifier.fillMaxSize().offset(x = fgX.dp, y = fgY.dp).graphicsLayer {
                    transformOrigin = enterAnchor
                    alpha = fgA; scaleX = fgS; scaleY = fgS; rotationZ = fgRot
                }.background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Text(fgBlock, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary)
                }
            }
            val outlineColor = MaterialTheme.colorScheme.outline
            Box(Modifier.size(width = screenW, height = screenH).drawBehind {
                drawRoundRect(color = outlineColor, cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)))
            })
            // 两个锚点标记：画在虚线边框与残影遮罩之上（层级最高），但仍受外层容器 clip 裁切，溢出边框即不显示（对齐 hook）。
            // 绘制顺序：先下层(bg=退出层)后前景(fg=进入层) → 前景页锚点在上层页锚点之上；二者都在残影遮罩之上。
            // 位置 = 该层位移(fgX/bgX) + 卡片尺寸×(pivot-0.5) = 位移 + 卡片尺寸×offset/100，
            // 严格对应 hook 的 RELATIVE_TO_SELF pivot(0.5+offset/100) + T·R·S（锚点不动、随位移整体搬走）。
            // 按「作用于对应卡片」的莫奈色染色区分，并加配对前景色(onXxx)高光细边防止撞色。
            Box(
                Modifier.offset(
                    x = bgX.dp + screenW * (exitPivotXf - 0.5f),
                    y = bgY.dp + screenH * (exitPivotYf - 0.5f),
                ).size(13.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .border(2.dp, MaterialTheme.colorScheme.onSecondaryContainer, CircleShape)
            )
            Box(
                Modifier.offset(
                    x = fgX.dp + screenW * (enterPivotXf - 0.5f),
                    y = fgY.dp + screenH * (enterPivotYf - 0.5f),
                ).size(13.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
            )
        }
        // 轮次切换遮罩：挂到无 padding 的 wrapper 层，matchParentSize 覆盖整块动画预览区（含四周 padding），
        //   层级最高；控制栏 Row 在 wrapper 之外不受遮挡。
        // 取容器同色 previewContainerColor（莫奈，随深浅色模式切换），alpha=scrimK（0 透明→1 纯容器色）；
        // 完全不透明时整块预览区连同四周被同色盖满、无遗漏，切换动画首帧用户看不到跳变。
        if (scrimK > 0f) {
            Box(
                Modifier.matchParentSize().graphicsLayer { alpha = scrimK }
                    .background(previewContainerColor)
            )
        }
        }
        // 控制栏：左侧暂停/播放 + 横竖屏；右下角 M3E 分段按钮（90°/180°），与图标按钮同底对齐。
        // ★ 底部 scrim：与动画区 scrim 同色(surfaceContainer 莫奈)同 alpha(scrimK)，覆盖按钮所在的整行区域
        //   （动画溢出到本区域的部分也被盖住）；scrim 先画、按钮后画 → 底部被遮罩但按钮控件保持可见/可点。
        //   与动画区 scrim 上下相邻无间隔，二者拼接覆盖整个预览容器。
        Box(modifier = Modifier.fillMaxWidth()) {
            if (scrimK > 0f) {
                Box(
                    Modifier.matchParentSize().graphicsLayer { alpha = scrimK }
                        .background(previewContainerColor)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { playing = !playing }) {
                    Icon(painter = painterResourceCompat(id = if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                        contentDescription = if (playing) pauseLabel else playLabel,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { landscape = !landscape }) {
                    Icon(painter = painterResourceCompat(id = R.drawable.ic_screen_rotation),
                        contentDescription = rotateLabel, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.weight(1f))
                PhaseSegmentedCompact(
                    labels = listOf(phase90Label, phase180Label),
                    selected = selectedPhase,
                    onSelect = { selectedPhase = it },
                )
            }
        }
    }
}

/**
 * 紧凑版 M3E 分段按钮：ButtonGroup + ToggleButton + connected shapes（单胶囊轨道，
 * 不再叠加原生 SegmentedButton 的「选中块 + 外层轨道」两个背景色块）。
 * 用于旋转预览右下角切换 90°/180°，文字与左右边距均收窄。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PhaseSegmentedCompact(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val track = RoundedCornerShape(50)
    val leadingShape = ButtonGroupDefaults.connectedLeadingButtonShapes()
    val trailingShape = ButtonGroupDefaults.connectedTrailingButtonShapes()
    ButtonGroup(
        overflowIndicator = {},
        modifier = modifier
            .height(30.dp)
            .clip(track)
            .background(cs.surfaceContainerHighest)
            .padding(1.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        labels.forEachIndexed { index, label ->
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = selected == index,
                        onCheckedChange = { checked -> if (checked && selected != index) onSelect(index) },
                        // 文案最小边距压到极低：去掉默认 contentPadding 的大留白，宽度改为内容自适应下限，
                        // 避免 90°/180° 在小屏上因内边距过大被裁切。
                        modifier = Modifier.widthIn(min = 34.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp),
                        shapes = if (index == 0) leadingShape else trailingShape,
                        colors = ToggleButtonDefaults.toggleButtonColors(
                            containerColor = cs.surfaceContainerHighest,
                            contentColor = cs.onSurfaceVariant,
                            checkedContainerColor = cs.secondaryContainer,
                            checkedContentColor = cs.onSecondaryContainer,
                        ),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                },
                menuContent = {},
            )
        }
    }
}

private fun previewDurationMs(duration: Int): Int = duration.coerceIn(1, 2000)

private fun previewSpec(bx1: Int, by1: Int, bx2: Int, by2: Int, duration: Int): AnimationSpec<Float> {
    val durMs = previewDurationMs(duration)
    val cx1 = if (bx1 < 0) EasingCurve.DEFAULT_X1 / 100f else bx1 / 100f
    val cy1 = if (by1 < 0) EasingCurve.DEFAULT_START / 100f else by1 / 100f
    val cx2 = if (bx2 < 0) EasingCurve.DEFAULT_X2 / 100f else bx2 / 100f
    val cy2 = if (by2 < 0) EasingCurve.DEFAULT_END / 100f else by2 / 100f
    return tween<Float>(durationMillis = durMs, easing = CubicBezierEasing(cx1, cy1, cx2, cy2))
}

private fun lerp(a: Float, b: Float, k: Float): Float = a + (b - a) * k

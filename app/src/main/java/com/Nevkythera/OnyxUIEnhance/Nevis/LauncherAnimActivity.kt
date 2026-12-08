package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.data.rememberDraftStore
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.CurveEditorWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.EditActions
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.HighlightSwitchCard
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ResetAnimSwitch
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SpringTuneWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import java.util.Locale

/**
 * 「过渡动画调节」页（OnyxUI Home 三级页，作用域 [ScopeTarget.LAUNCHER]）。
 *
 * ## 列表组：总门控 + 启动组 + 退出组 + 一般组
 *
 * - **总门控**：高亮开关（启用/禁用），走 ConfigStore pending → 重启桌面生效；
 *   关闭时 hook 侧放行系统动画，下面所有数值子项均不生效。
 * - **启动组**（$6 listener）：X轴位移、Y轴位移、窗口缩放各一张贝塞尔曲线卡（初曲度/末曲度），
 *   曲线控制点纵坐标锁 [0,1]，单调无回弹；配合动画速度（同时控制三者）倍率调节时长。
 * - **退出组**（RectFSpringAnim 三条独立弹簧）：X轴位移、Y轴位移、窗口缩放各自的刚度/阻尼 + 速度；
 * - **一般组**：图标淡入淡出速度（0.1x~2x）、窗口圆角过渡速度（0.1x~3x）。
 *
 * ★ 数值子项已与 ConfigStore 解耦：编辑只改页面内草稿（[rememberDraftStore]），
 *   底部「应用 / 撤销更改」FAB 才把草稿直写 committed（hook 实时读、立即生效）。
 *   生效与否由顶部总门控统一拦截。
 *
 * 速度倍率：-1 跟随系统，10~300 → 0.10x~3.00x。
 */
class LauncherAnimActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        val highlightKey = intent.getStringExtra(ChangeNav.EXTRA_HIGHLIGHT_KEY)

        setContent {
            NevisScaffold(config = config) {
                LauncherAnimPage(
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
                Intent(context, LauncherAnimActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

@Composable
private fun LauncherAnimPage(
    config: ConfigStore,
    highlightKey: String?,
    onBack: () -> Unit,
) {
    val followSystem = stringResource(R.string.app_launch_blur_system)
    // 启动组=贝塞尔初曲度/末曲度；退出组=弹簧刚度/阻尼（两组标签不同）
    val curveStartLabel = stringResource(R.string.curve_start_label)
    val curveEndLabel = stringResource(R.string.curve_end_label)
    val curveX1Label = stringResource(R.string.launcher_anim_curve_x1)
    val curveX2Label = stringResource(R.string.launcher_anim_curve_x2)
    val curveDurationLabel = stringResource(R.string.curve_duration)
    val stiffnessLabel = stringResource(R.string.spring_stiffness)
    val dampingLabel = stringResource(R.string.spring_damping)

    // 时间倍率：-1 跟随系统；正数=原生时长×倍率，越大越缓。用 Locale.US 避免小数点变逗号。
    fun rateText(v: Int) =
        if (v < 0) followSystem else String.format(Locale.US, "%.2fx", v / 100f)

    // ============ 总门控（走 pending，重启桌面生效）============
    val masterEnabled = config.launcherIconAnim.value
    val masterSwitchLabel = if (masterEnabled) {
        stringResource(R.string.at_master_on)
    } else {
        stringResource(R.string.at_master_off)
    }

    // ============ 数值草稿层（与 ConfigStore 解耦，直写 committed）============
    val repo = XposedRepo.getInstance(LocalContext.current)
    val draft = rememberDraftStore(repo) { config.launcherAnimDraftValues() }
    val editActions = EditActions(
        onApply = { draft.applyAll() },
        onRevert = { draft.revertAll() },
        dirty = draft.anyDirty,
    )

    // ---- 启动组：三条曲线，每条 = 初/末曲度 + 控制点横向位置 + 独立时长（速度取三者 max）----
    val startXStiffness = draft[NevisConfig.KEY_START_X_STIFFNESS]
    val startXDamping = draft[NevisConfig.KEY_START_X_DAMPING]
    val startYStiffness = draft[NevisConfig.KEY_START_Y_STIFFNESS]
    val startYDamping = draft[NevisConfig.KEY_START_Y_DAMPING]
    val startScaleStiffness = draft[NevisConfig.KEY_START_SCALE_STIFFNESS]
    val startScaleDamping = draft[NevisConfig.KEY_START_SCALE_DAMPING]
    val startXCurveX1 = draft[NevisConfig.KEY_START_X_CURVE_X1]
    val startXCurveX2 = draft[NevisConfig.KEY_START_X_CURVE_X2]
    val startXDuration = draft[NevisConfig.KEY_START_X_DURATION]
    val startYCurveX1 = draft[NevisConfig.KEY_START_Y_CURVE_X1]
    val startYCurveX2 = draft[NevisConfig.KEY_START_Y_CURVE_X2]
    val startYDuration = draft[NevisConfig.KEY_START_Y_DURATION]
    val startScaleCurveX1 = draft[NevisConfig.KEY_START_SCALE_CURVE_X1]
    val startScaleCurveX2 = draft[NevisConfig.KEY_START_SCALE_CURVE_X2]
    val startScaleDuration = draft[NevisConfig.KEY_START_SCALE_DURATION]
    // ---- 退出组：三条独立弹簧的刚度/阻尼 + 速度 ----
    val exitXStiffness = draft[NevisConfig.KEY_EXIT_X_STIFFNESS]
    val exitXDamping = draft[NevisConfig.KEY_EXIT_X_DAMPING]
    val exitYStiffness = draft[NevisConfig.KEY_EXIT_Y_STIFFNESS]
    val exitYDamping = draft[NevisConfig.KEY_EXIT_Y_DAMPING]
    val exitScaleStiffness = draft[NevisConfig.KEY_EXIT_SCALE_STIFFNESS]
    val exitScaleDamping = draft[NevisConfig.KEY_EXIT_SCALE_DAMPING]
    val exitSpeed = draft[NevisConfig.KEY_EXIT_SPEED]
    val exitFlingFriction = draft[NevisConfig.KEY_EXIT_FLING_FRICTION]
    val exitThrowForce = draft[NevisConfig.KEY_EXIT_THROW_FORCE]
    // ---- 一般组 ----
    val iconFade = draft[NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE]
    val cornerSpeed = draft[NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION]

    FeatureSubPage(
        scope = ScopeTarget.LAUNCHER,
        titleRes = R.string.entry_launcher_anim,
        onBack = onBack,
        highlightKey = highlightKey,
        editActions = editActions,
        afterLeadingContent = {
            // ================= 总门控（高亮开关：启用/禁用）——常显 =================
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                entry(NevisConfig.KEY_LAUNCHER_ICON_ANIM) {
                    HighlightSwitchCard(
                        title = masterSwitchLabel,
                        checked = masterEnabled,
                        onCheckedChange = config::setLauncherIconAnim,
                    )
                }
            }

            // 总门控关闭时，下方所有配置卡片折叠收起；开启时展开。
            Spacer(Modifier.height(8.dp))
            AnimatedVisibility(
                visible = masterEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
            Column {

            // ================= 启动组 =================
            SplicedColumnGroup(
                title = stringResource(R.string.group_launcher_anim_start),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_START_X_STIFFNESS) {
                    CurveEditorWidget(
                        title = stringResource(R.string.start_x_curve),
                        description = stringResource(R.string.start_x_curve_desc),
                        start = startXStiffness, end = startXDamping,
                        x1 = startXCurveX1, x2 = startXCurveX2, duration = startXDuration,
                        onStartChange = { draft.set(NevisConfig.KEY_START_X_STIFFNESS, it) },
                        onEndChange = { draft.set(NevisConfig.KEY_START_X_DAMPING, it) },
                        onX1Change = { draft.set(NevisConfig.KEY_START_X_CURVE_X1, it) },
                        onX2Change = { draft.set(NevisConfig.KEY_START_X_CURVE_X2, it) },
                        onDurationChange = { draft.set(NevisConfig.KEY_START_X_DURATION, it) },
                        startLabel = curveStartLabel, endLabel = curveEndLabel,
                        x1Label = curveX1Label, x2Label = curveX2Label,
                        durationLabel = curveDurationLabel,
                        followSystem = followSystem, modifier = Modifier.fillMaxWidth(),
                    )
                }
                entry(NevisConfig.KEY_START_Y_STIFFNESS) {
                    CurveEditorWidget(
                        title = stringResource(R.string.start_y_curve),
                        description = stringResource(R.string.start_y_curve_desc),
                        start = startYStiffness, end = startYDamping,
                        x1 = startYCurveX1, x2 = startYCurveX2, duration = startYDuration,
                        onStartChange = { draft.set(NevisConfig.KEY_START_Y_STIFFNESS, it) },
                        onEndChange = { draft.set(NevisConfig.KEY_START_Y_DAMPING, it) },
                        onX1Change = { draft.set(NevisConfig.KEY_START_Y_CURVE_X1, it) },
                        onX2Change = { draft.set(NevisConfig.KEY_START_Y_CURVE_X2, it) },
                        onDurationChange = { draft.set(NevisConfig.KEY_START_Y_DURATION, it) },
                        startLabel = curveStartLabel, endLabel = curveEndLabel,
                        x1Label = curveX1Label, x2Label = curveX2Label,
                        durationLabel = curveDurationLabel,
                        followSystem = followSystem, modifier = Modifier.fillMaxWidth(),
                    )
                }
                entry(NevisConfig.KEY_START_SCALE_STIFFNESS) {
                    CurveEditorWidget(
                        title = stringResource(R.string.start_scale_curve),
                        description = stringResource(R.string.start_scale_curve_desc),
                        start = startScaleStiffness, end = startScaleDamping,
                        x1 = startScaleCurveX1, x2 = startScaleCurveX2, duration = startScaleDuration,
                        onStartChange = { draft.set(NevisConfig.KEY_START_SCALE_STIFFNESS, it) },
                        onEndChange = { draft.set(NevisConfig.KEY_START_SCALE_DAMPING, it) },
                        onX1Change = { draft.set(NevisConfig.KEY_START_SCALE_CURVE_X1, it) },
                        onX2Change = { draft.set(NevisConfig.KEY_START_SCALE_CURVE_X2, it) },
                        onDurationChange = { draft.set(NevisConfig.KEY_START_SCALE_DURATION, it) },
                        startLabel = curveStartLabel, endLabel = curveEndLabel,
                        x1Label = curveX1Label, x2Label = curveX2Label,
                        durationLabel = curveDurationLabel,
                        followSystem = followSystem, modifier = Modifier.fillMaxWidth(),
                    )
                }
                // 270：原全局「动画速度」卡已移除——时长改为每张曲线卡内独立调节，总时长取三者 max。
            }

            // ================= 退出组：三条独立弹簧的刚度/阻尼 + 速度 =================
            SplicedColumnGroup(
                title = stringResource(R.string.group_launcher_anim_exit),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_EXIT_X_STIFFNESS) {
                    SpringTuneWidget(
                        title = stringResource(R.string.exit_x_curve),
                        description = stringResource(R.string.exit_x_stiff_damp_desc),
                        stiffness = exitXStiffness, damping = exitXDamping,
                        onStiffnessChange = { draft.set(NevisConfig.KEY_EXIT_X_STIFFNESS, it) },
                        onDampingChange = { draft.set(NevisConfig.KEY_EXIT_X_DAMPING, it) },
                        stiffnessLabel = stiffnessLabel, dampingLabel = dampingLabel,
                        followSystem = followSystem, modifier = Modifier.fillMaxWidth(),
                    )
                }
                entry(NevisConfig.KEY_EXIT_Y_STIFFNESS) {
                    SpringTuneWidget(
                        title = stringResource(R.string.exit_y_curve),
                        description = stringResource(R.string.exit_y_stiff_damp_desc),
                        stiffness = exitYStiffness, damping = exitYDamping,
                        onStiffnessChange = { draft.set(NevisConfig.KEY_EXIT_Y_STIFFNESS, it) },
                        onDampingChange = { draft.set(NevisConfig.KEY_EXIT_Y_DAMPING, it) },
                        stiffnessLabel = stiffnessLabel, dampingLabel = dampingLabel,
                        followSystem = followSystem, modifier = Modifier.fillMaxWidth(),
                    )
                }
                entry(NevisConfig.KEY_EXIT_SCALE_STIFFNESS) {
                    SpringTuneWidget(
                        title = stringResource(R.string.exit_scale_curve),
                        description = stringResource(R.string.exit_scale_stiff_damp_desc),
                        stiffness = exitScaleStiffness, damping = exitScaleDamping,
                        onStiffnessChange = { draft.set(NevisConfig.KEY_EXIT_SCALE_STIFFNESS, it) },
                        onDampingChange = { draft.set(NevisConfig.KEY_EXIT_SCALE_DAMPING, it) },
                        stiffnessLabel = stiffnessLabel, dampingLabel = dampingLabel,
                        followSystem = followSystem, modifier = Modifier.fillMaxWidth(),
                    )
                }
                entry(NevisConfig.KEY_EXIT_SPEED) {
                    SliderWidget(
                        title = stringResource(R.string.exit_speed),
                        description = stringResource(R.string.exit_speed_desc),
                        value = exitSpeed.toFloat(),
                        valueRange = -1f..200f,
                        valueText = rateText(exitSpeed),
                        onValueChange = { draft.set(NevisConfig.KEY_EXIT_SPEED, it.toInt()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // 滑行摩擦：fling 惯性减速阶段，ROM 默认 1.5；-1 跟随，10~500 → 0.10x~5.00x。
                entry(NevisConfig.KEY_EXIT_FLING_FRICTION) {
                    SliderWidget(
                        title = stringResource(R.string.exit_fling_friction),
                        description = stringResource(R.string.exit_fling_friction_desc),
                        value = exitFlingFriction.toFloat(),
                        valueRange = -1f..500f,
                        valueText = rateText(exitFlingFriction),
                        onValueChange = { draft.set(NevisConfig.KEY_EXIT_FLING_FRICTION, it.toInt()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // 上抛力度：Y 速度传导到弹簧起振的倍率；-1 跟随，10~500 → 0.10x~5.00x。
                entry(NevisConfig.KEY_EXIT_THROW_FORCE) {
                    SliderWidget(
                        title = stringResource(R.string.exit_throw_force),
                        description = stringResource(R.string.exit_throw_force_desc),
                        value = exitThrowForce.toFloat(),
                        valueRange = -1f..500f,
                        valueText = rateText(exitThrowForce),
                        onValueChange = { draft.set(NevisConfig.KEY_EXIT_THROW_FORCE, it.toInt()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ================= 一般组 =================
            SplicedColumnGroup(
                title = stringResource(R.string.group_launcher_anim_common),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE) {
                    SliderWidget(
                        title = stringResource(R.string.icon_fade_speed),
                        description = stringResource(R.string.icon_fade_speed_desc),
                        value = iconFade.toFloat(),
                        valueRange = -1f..500f,
                        valueText = rateText(iconFade),
                        onValueChange = { draft.set(NevisConfig.KEY_LAUNCHER_ICON_ANIM_ICON_FADE, it.toInt()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                entry(NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION) {
                    SliderWidget(
                        title = stringResource(R.string.corner_speed),
                        description = stringResource(R.string.corner_speed_desc),
                        value = cornerSpeed.toFloat(),
                        valueRange = -1f..300f,
                        valueText = rateText(cornerSpeed),
                        onValueChange = { draft.set(NevisConfig.KEY_LAUNCHER_ICON_ANIM_REVEAL_DURATION, it.toInt()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ---- 页脚：恢复默认设置卡片（清空草稿为 -1，点「应用」后生效）----
            Spacer(Modifier.height(4.dp))
            ResetAnimSwitch(
                title = stringResource(R.string.reset_launcher_anim),
                onConfirm = { draft.fill(-1) },
            )
            Spacer(Modifier.height(8.dp))
            } // end Column（可折叠配置区）
            } // end AnimatedVisibility（总门控折叠）
        },
    )
}

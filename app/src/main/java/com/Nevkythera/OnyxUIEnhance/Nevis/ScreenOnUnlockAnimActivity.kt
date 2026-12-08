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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
 * 「亮屏解锁进入应用界面动画」三级页（系统界面 → 自定义界面转场动画 → 本页；hook 在 system_server）。
 *
 * ## 场景
 * 亮屏状态下解锁（Keyguard going away，transit 20/21），下方应用窗口从自定义「起点」放大到
 * 原生落点。与跨 Activity 动画(transit 6/7)、整屏旋转、CSE 参考项目的进桌面逐图标动画物理隔离。
 *
 * ## 动画语义（单段：只调起点，落点固定原生）
 * 使用者明确要求：落点与销毁动画后的窗口位置一致（原生 0,0,100%,0°,100%），确保连贯性，
 * 只需修改动画起点。因此本页只有一组「起点」参数，落点不提供任何调节项：
 *  - 位移 / 旋转 / 缩放 / 不透明度：起点可调 → 落点固定原生；
 *  - 贝塞尔曲线 + 时长：控制这段「起点 → 原生」的运动节奏。
 * 参数与其他两个动画功能同构（KEY_SU_* / su_ 前缀），hook 侧 ScreenOnUnlockAnimHooks 实时读取。
 *
 * ## 配置结构
 * 数值子项与 ConfigStore 解耦：编辑只改页面草稿 [DraftStore]，预览实时跟随；
 * 底部「应用/撤销」FAB 才把草稿直写 committed，hook 实时读、立即生效。
 * 预设 0=MIUI 界面放大（默认，放大淡入），预设 1=系统默认（空白槽位，hook 放行原生）。
 */
class ScreenOnUnlockAnimActivity : ComponentActivity() {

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
                ScreenOnUnlockAnimPage(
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
                Intent(context, ScreenOnUnlockAnimActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

@Composable
private fun ScreenOnUnlockAnimPage(
    config: ConfigStore,
    highlightKey: String?,
    onBack: () -> Unit,
) {
    val masterEnabled by config.customScreenOnUnlockAnim
    val followSystem = stringResource(R.string.app_launch_blur_system)
    val masterSwitchLabel = if (masterEnabled) {
        stringResource(R.string.su_master_on)
    } else {
        stringResource(R.string.su_master_off)
    }

    fun ratioText(v: Int) = String.format(java.util.Locale.US, "%.2fx", v / 100f)
    fun degreeText(v: Int) = String.format(java.util.Locale.US, "%d°", v)

    // ============ 数值草稿层（与 ConfigStore 解耦，直写 committed）============
    val repo = XposedRepo.getInstance(LocalContext.current)
    val fineLabels = rememberFineCurveLabels()
    val finePrefix = "su"
    val draft = rememberDraftStore(repo) {
        config.screenOnUnlockDraftValues() + FineCurve.draftValues(
            repo, mapOf(finePrefix to config.suDur.value)
        )
    }
    var customized by remember { mutableStateOf(config.suCustomized.value) }
    fun suSet(key: String, value: Int) {
        draft.set(key, value)
        customized = true
    }

    val editActions = EditActions(
        onApply = {
            draft.applyAll()
            repo.setBoolean(NevisConfig.KEY_SU_CUSTOMIZED, customized)
            config.suPreset.value = draft[NevisConfig.KEY_SU_PRESET]
            config.suCustomized.value = customized
        },
        onRevert = {
            draft.revertAll()
            customized = config.suCustomized.value
        },
        dirty = draft.anyDirty || customized != config.suCustomized.value,
    )

    val preset = draft[NevisConfig.KEY_SU_PRESET]
    // 两档模板：0=「MIUI」（0.4.76 更新）、1=旋转落下。显示位置 ↔ 真实值需映射。
    val presetDisplayOrder = listOf(0, 1) // 显示位置 0→值0(MIUI)，1→值1(旋转落下)
    val presetNames = listOf(
        stringResource(R.string.su_preset_miui), // 位置 0：MIUI
        stringResource(R.string.su_preset_system), // 位置 1：旋转落下
    )
    fun presetToDisplay(value: Int) = presetDisplayOrder.indexOf(value).coerceAtLeast(0)
    fun displayToPreset(display: Int) = presetDisplayOrder.getOrElse(display) { 1 }
    val presetDesc = if (customized) {
        stringResource(R.string.su_customized)
    } else {
        presetNames.getOrElse(presetToDisplay(preset)) { presetNames.firstOrNull().orEmpty() }
    }

    FeatureSubPage(
        scope = ScopeTarget.SYSTEM_SERVER,
        titleRes = R.string.entry_screen_on_unlock_anim,
        onBack = onBack,
        highlightKey = highlightKey,
        editActions = editActions,
        afterLeadingContent = {
            // ===== 总门控高亮开关 =====
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                entry(NevisConfig.KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM) {
                    HighlightSwitchCard(
                        title = masterSwitchLabel,
                        checked = masterEnabled,
                        onCheckedChange = config::setCustomScreenOnUnlockAnim,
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
                    // ===== 动画预览（单段：起点 → 原生落点）=====
                    SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                        entry("su_preview") {
                            UnlockEnterPreview(draft::get)
                        }
                    }

                    // ===== 预设模板组 =====
                    SplicedColumnGroup(
                        title = stringResource(R.string.group_su_preset),
                        highlightKey = highlightKey,
                    ) {
                        entry(NevisConfig.KEY_SU_PRESET) {
                            ChoiceWidget(
                                title = stringResource(R.string.su_preset),
                                description = presetDesc,
                                selectedIndex = presetToDisplay(preset),
                                options = presetNames,
                                onSelect = { displayIdx ->
                                    val idx = displayToPreset(displayIdx)
                                    draft.setAll(ConfigStore.suPresetValues(idx))
                                    draft.set(NevisConfig.KEY_SU_PRESET, idx)
                                    customized = false
                                },
                                showCurrentValue = false,
                                reserveLeadingSlot = false,
                                dialogSelectedIndex = if (customized) -1 else presetToDisplay(preset),
                            )
                        }
                    }

                    // ===== 起点参数（10 个滑块：2 锚点 + 6 数值 + 曲线/时长独立组）=====
                    SplicedColumnGroup(
                        title = stringResource(R.string.group_su_params),
                        highlightKey = highlightKey,
                    ) {
                        suSlider(NevisConfig.KEY_SU_PIVOT_X, R.string.su_pivot_x, R.string.su_desc_pivot,
                            -300f..300f, ::ratioText, draft, ::suSet)
                        suSlider(NevisConfig.KEY_SU_PIVOT_Y, R.string.su_pivot_y, R.string.su_desc_pivot,
                            -300f..300f, ::ratioText, draft, ::suSet)
                        suSlider(NevisConfig.KEY_SU_FROM_X, R.string.su_from_x, R.string.su_desc_from_x,
                            -200f..200f, ::ratioText, draft, ::suSet)
                        suSlider(NevisConfig.KEY_SU_FROM_Y, R.string.su_from_y, R.string.su_desc_from_y,
                            -200f..200f, ::ratioText, draft, ::suSet)
                        suSlider(NevisConfig.KEY_SU_SCALE, R.string.su_scale, R.string.su_desc_scale,
                            30f..200f, ::ratioText, draft, ::suSet)
                        suSlider(NevisConfig.KEY_SU_ROTATE, R.string.su_rotate, R.string.su_rotate_desc,
                            -180f..180f, ::degreeText, draft, ::suSet)
                        suSlider(NevisConfig.KEY_SU_ALPHA, R.string.su_alpha, R.string.su_desc_alpha,
                            0f..100f, { "${it}%" }, draft, ::suSet)
                        // 淡变速率滑块耦合进「总体调节」：精细模式下不显示（不透明度曲线自带速率）。
                        // 恒注册 + visible 切换 → SegmentedColumn 播放展开/收起动画。
                        suSlider(NevisConfig.KEY_SU_FADE, R.string.su_fade, R.string.su_desc_fade,
                            1f..100f, ::ratioText, draft, ::suSet,
                            visible = !fineIsFine(draft, finePrefix))
                    }

                    // ===== 动画曲线：分段开关（总体/精细）+ 总体单曲线 / 精细 5 路 =====
                    SplicedColumnGroup(title = stringResource(R.string.group_su_curve), highlightKey = highlightKey) {
                        addFineModeSwitch(finePrefix, draft, ::suSet, fineLabels)
                        // 两个模式的卡片恒注册、靠 visible 切换：SegmentedColumn 的 AnimatedVisibility
                        // 才能看到 visible 翻转并播放展开/收起动画（此前按 if 增删 entry 会跳过动画）。
                        // 总体调节：原单贝塞尔 + 时长（淡变速率滑块在总体模式下仍显示于参数组）
                        entry(NevisConfig.KEY_SU_DUR, visible = !fineIsFine(draft, finePrefix)) {
                                CurveEditorWidget(
                                    title = stringResource(R.string.at_bezier),
                                    description = stringResource(R.string.at_bezier_desc),
                                    start = draft[NevisConfig.KEY_SU_BY1],
                                    end = draft[NevisConfig.KEY_SU_BY2],
                                    x1 = draft[NevisConfig.KEY_SU_BX1],
                                    x2 = draft[NevisConfig.KEY_SU_BX2],
                                    duration = draft[NevisConfig.KEY_SU_DUR].coerceIn(1, 2000),
                                    onStartChange = { suSet(NevisConfig.KEY_SU_BY1, it) },
                                    onEndChange = { suSet(NevisConfig.KEY_SU_BY2, it) },
                                    onX1Change = { suSet(NevisConfig.KEY_SU_BX1, it) },
                                    onX2Change = { suSet(NevisConfig.KEY_SU_BX2, it) },
                                    onDurationChange = { suSet(NevisConfig.KEY_SU_DUR, it) },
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
                        // 精细调节：总时长 + 5 路独立曲线，恒注册、仅在精细模式可见。
                        addFineEntries(finePrefix, draft, ::suSet, fineLabels,
                            visible = fineIsFine(draft, finePrefix))
                    }
                }
            }
        },
    )
}

/** 单个滑块 entry。 */
private fun MutableList<StableEntry>.suSlider(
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

// ===== 预览（单段：起点 → 原生落点）=====

/** 一帧原子渲染状态。scrimK：轮次切换遮罩透明度，0=透明、1=纯容器色（莫奈）。
 *  fine：精细模式下 5 路独立进度（非空）；总体模式为 null，走 mainK/fadeK。 */
private data class UnlockFrame(
    val mainK: Float, val fadeK: Float, val scrimK: Float, val fine: FineCurve.Progress?,
)

@Composable
private fun UnlockEnterPreview(get: (String) -> Int) {
    val pauseLabel = stringResource(R.string.at_preview_pause)
    val playLabel = stringResource(R.string.at_preview_play)
    val rotateLabel = stringResource(R.string.at_preview_rotate)

    var playing by remember { mutableStateOf(true) }
    val initialLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    var landscape by remember { mutableStateOf(initialLandscape) }

    // 任一预览相关数值变化即重启动画，保证所见即所得。
    val finePrefix = "su"
    val isFine = get(FineCurve.modeKey(finePrefix)) == FineCurve.MODE_FINE
    val specKey = buildList {
        addAll(listOf(
            NevisConfig.KEY_SU_FROM_X, NevisConfig.KEY_SU_FROM_Y, NevisConfig.KEY_SU_SCALE,
            NevisConfig.KEY_SU_ROTATE, NevisConfig.KEY_SU_ALPHA, NevisConfig.KEY_SU_FADE,
            NevisConfig.KEY_SU_PIVOT_X, NevisConfig.KEY_SU_PIVOT_Y,
            NevisConfig.KEY_SU_BX1, NevisConfig.KEY_SU_BY1, NevisConfig.KEY_SU_BX2, NevisConfig.KEY_SU_BY2,
            NevisConfig.KEY_SU_DUR,
        ))
        if (isFine) addAll(FineCurve.allKeys(finePrefix))
    }.joinToString("|") { "${it}=${get(it)}" }

    val mainT = remember { Animatable(0f) }
    val fadeT = remember { Animatable(0f) }
    // ★ 轮次切换黑幕 scrim：播放完后淡入到纯黑 → 全黑下回起点 → 淡出。
    val scrimT = remember { Animatable(0f) }
    val frame = remember { mutableStateOf(UnlockFrame(0f, 0f, 0f, null)) }

    LaunchedEffect(specKey) {
        launch {
            snapshotFlow {
                val fine = if (isFine) FineCurve.progressAt(mainT.value, get, finePrefix) else null
                UnlockFrame(mainT.value, fadeT.value, scrimT.value, fine)
            }.collect { frame.value = it }
        }
        // ★ 播放节拍：
        //   播放 → 等 200ms → 500ms 黑幕淡入到纯黑 →【全黑下静默回起点】→
        //   500ms 黑幕淡出 → 等 200ms → 播放 → …。
        //   回起点藏在纯黑期，使用者看不到「跳回起点」；黑幕只覆盖动画预览区，不盖下方控制按钮。
        // 重启（specKey 变化）时先归零到干净首帧，scrim 归透明，避免残留上轮末态。
        scrimT.snapTo(0f)
        mainT.snapTo(0f); fadeT.snapTo(0f)
        while (true) {
            while (!playing) delay(40)
            // 精细模式：线性总时钟跑 totalDur，5 路由 progressAt 各按自身曲线/速率换算；
            // 总体模式：原单贝塞尔 mainSpec + 线性淡变 fadeSpec（旧行为不变）。
            val mainSpec: AnimationSpec<Float>
            val fadeSpec: AnimationSpec<Float>
            if (isFine) {
                val total = get(FineCurve.totalDurKey(finePrefix)).coerceIn(1, 2000)
                mainSpec = tween<Float>(durationMillis = total, easing = LinearEasing)
                fadeSpec = tween<Float>(durationMillis = total, easing = LinearEasing)
            } else {
                val dur = get(NevisConfig.KEY_SU_DUR).coerceIn(1, 2000)
                mainSpec = previewSpec(
                    get(NevisConfig.KEY_SU_BX1), get(NevisConfig.KEY_SU_BY1),
                    get(NevisConfig.KEY_SU_BX2), get(NevisConfig.KEY_SU_BY2), dur,
                )
                val fadeMs = (dur * get(NevisConfig.KEY_SU_FADE).coerceIn(1, 100) / 100f)
                    .toInt().coerceAtLeast(1)
                fadeSpec = tween<Float>(durationMillis = fadeMs, easing = LinearEasing)
            }

            // ① 播放这一场（首帧已在上一轮纯黑期设好；首轮为上面的干净首帧）。
            awaitAll(
                async { mainT.animateTo(1f, animationSpec = mainSpec) },
                async { fadeT.animateTo(1f, animationSpec = fadeSpec) },
            )
            // ② 播完等 200ms，停在落点。
            delay(200)
            while (!playing) delay(40)
            // ③ 500ms 黑幕淡入到纯黑。
            scrimT.animateTo(1f, animationSpec = tween<Float>(durationMillis = 500, easing = LinearEasing))
            // ④ 全黑下静默回到起点，让起点/落点差异可辨（尤其 MIUI 放大从 85% 淡入）。
            mainT.snapTo(0f)
            fadeT.snapTo(0f)
            // ⑤ 500ms 黑幕淡出，露出起点画面。
            scrimT.animateTo(0f, animationSpec = tween<Float>(durationMillis = 500, easing = LinearEasing))
            // ⑥ 再等 200ms 后进入下一轮。
            delay(200)
        }
    }

    val mk = frame.value.mainK
    val fk = frame.value.fadeK
    val scrimK = frame.value.scrimK
    val fineFrame = frame.value.fine

    val configuration = LocalConfiguration.current
    val deviceW = configuration.screenWidthDp.coerceAtLeast(1).toFloat()
    val deviceH = configuration.screenHeightDp.coerceAtLeast(1).toFloat()
    val deviceAspect = deviceH / deviceW
    val aspect = if (landscape) 1f / deviceAspect else deviceAspect
    val screenWF = 132f
    val screenHF = (screenWF * aspect).coerceIn(60f, 280f)
    val screenW = screenWF.dp
    val screenH = screenHF.dp

    // 锚点：相对自身中心的倍率偏移 0=中心(0.5)，与 hook 的 pivot=0.5+offset/100 严格一致。
    val pivotXf = 0.5f + get(NevisConfig.KEY_SU_PIVOT_X).coerceIn(-300, 300) / 100f
    val pivotYf = 0.5f + get(NevisConfig.KEY_SU_PIVOT_Y).coerceIn(-300, 300) / 100f
    val anchor = TransformOrigin(pivotXf, pivotYf)

    // 起点 → 原生落点：位移/旋转/缩放归零回正，不透明度到 100%。
    // 精细模式：X/Y/缩放/旋转/不透明度各用自己的进度通道；总体模式仍用 mk/fk。
    val kx = fineFrame?.x ?: mk
    val ky = fineFrame?.y ?: mk
    val ks = fineFrame?.s ?: mk
    val kr = fineFrame?.r ?: mk
    val ka = fineFrame?.a ?: fk
    val fgX = lerp(get(NevisConfig.KEY_SU_FROM_X) / 100f * screenWF, 0f, kx)
    val fgY = lerp(get(NevisConfig.KEY_SU_FROM_Y) / 100f * screenHF, 0f, ky)
    val fgRot = lerp(get(NevisConfig.KEY_SU_ROTATE).toFloat(), 0f, kr)
    val fgS = lerp(get(NevisConfig.KEY_SU_SCALE) / 100f, 1f, ks)
    val fgA = lerp(get(NevisConfig.KEY_SU_ALPHA) / 100f, 1f, ka)

    // 溢出虚线「设备屏幕」之外的应用窗口残影不透明度（半透明），与旋转动画预览容器一致。
    val outOfScreenScrim = 0.3f

    val screenShape = RoundedCornerShape(10.dp)
    // 容器底色 + 轮次切换 scrim 共用同一莫奈色：浅/深色模式自动适配。scrim 取容器同色后，
    //   淡入到不透明时整块容器（含四周 padding）被完全盖满，四周不再有遗漏边框。
    val previewContainerColor = MaterialTheme.colorScheme.surfaceContainer
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // ★ 裁切对齐 hook：clip(shape) 裁切其内所有子元素（锚点标记、应用窗口色块、虚线框），
            //   容器边框之外一律不显示 —— 与实际 hook「屏幕外不可见」一致（0.4.68 改回）。
            //   锚点偏移严格按 hook：pivot=0.5+offset/100，不动点相对中心=offset/100×自身卡片宽高，
            //   随位移(fgX)整体搬走；超出容器时由 clip 裁掉（见下方锚点注释）。
            // padding 从容器 Column 下移到动画 Box：scrim 的 matchParentSize 因而覆盖含 padding 的整块预览区。
            .clip(RoundedCornerShape(12.dp))
            .background(previewContainerColor),
    ) {
        // ★ 无 padding 的外层 wrapper：作为 scrim 的 matchParentSize 基准。
        //   scrim 之前挂在带 padding 的动画 Box 内，matchParentSize 只覆盖内容区，
        //   动画色块溢出到 padding 环时盖不住（"四周没盖住"）。wrapper 无 padding，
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
            // 残影层（不裁剪）：应用窗口溢出虚线「设备屏幕」之外的部分以半透明显示，
            //   与自定义旋转动画预览容器一致；屏幕内的部分随后被下面不透明的屏幕内容层盖住，
            //   只有溢出虚线的部分透出。最外层容器 clip 仍保证容器边框之外一律不可见（对齐 hook）。
            Box(Modifier.size(width = screenW, height = screenH), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxSize().offset(x = fgX.dp, y = fgY.dp).graphicsLayer {
                        transformOrigin = anchor
                        alpha = fgA * outOfScreenScrim; scaleX = fgS; scaleY = fgS; rotationZ = fgRot
                    }.background(MaterialTheme.colorScheme.primary, screenShape),
                )
            }
            // 屏幕内容层（裁剪到虚线框）：落点底色 + 应用窗口，超出虚线框的部分被裁掉。
            // 按设计要求移除中心说明文案，仅保留色块与本次聚焦的锚点标记。
            Box(
                Modifier.size(width = screenW, height = screenH).clip(screenShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                // 应用窗口：从起点放大/淡入到原生落点；transformOrigin=锚点，随后整体位移。
                Box(
                    Modifier.fillMaxSize().offset(x = fgX.dp, y = fgY.dp).graphicsLayer {
                        transformOrigin = anchor
                        alpha = fgA; scaleX = fgS; scaleY = fgS; rotationZ = fgRot
                    }.background(MaterialTheme.colorScheme.primary),
                )
            }
            // 屏幕外框虚线（颜色在 drawBehind 之外读取，draw lambda 非 @Composable）
            val outlineColor = MaterialTheme.colorScheme.outline
            Box(Modifier.size(width = screenW, height = screenH).drawBehind {
                drawRoundRect(
                    color = outlineColor,
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)),
                )
            })
            // 锚点标记：画在虚线框之上，但仍受外层容器 clip 裁切，溢出边框即不显示（对齐 hook 屏幕外不可见）。
            // 定位 = 卡片位移(fgX/fgY) + 卡片尺寸×(pivot-0.5) = 位移 + 卡片尺寸×offset/100，
            // 严格对应 hook 的 RELATIVE_TO_SELF pivot(0.5+offset/100) + AnimationSet 的 T·R·S（锚点为不动点、随位移整体搬走）。
            Box(
                Modifier.offset(
                    x = fgX.dp + screenW * (pivotXf - 0.5f),
                    y = fgY.dp + screenH * (pivotYf - 0.5f),
                ).size(13.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
            )
        }
        // 轮次切换遮罩：挂到无 padding 的 wrapper 层，matchParentSize 覆盖整块动画预览区（含四周 padding），
        //   层级最高；控制栏 Row 在 wrapper 之外不受遮挡。
        // 取容器同色 previewContainerColor（莫奈，随深浅色模式切换），alpha=scrimK（0 透明→1 纯容器色）；
        // 完全不透明时整块预览区连同四周被同色盖满、无遗漏，回到起点使用者看不到跳变。
        if (scrimK > 0f) {
            Box(
                Modifier.matchParentSize().graphicsLayer { alpha = scrimK }
                    .background(previewContainerColor)
            )
        }
        }
        // 控制栏：左侧暂停/播放 + 横竖屏切换。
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
                    Icon(
                        painter = painterResourceCompat(id = if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow),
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
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun previewDurationMs(duration: Int): Int = duration.coerceIn(1, 2000)

/** 与 hook 的 EasingCurve 一致：-1（跟随系统）项回落到默认控制点。 */
private fun previewSpec(bx1: Int, by1: Int, bx2: Int, by2: Int, duration: Int): AnimationSpec<Float> {
    val durMs = previewDurationMs(duration)
    val cx1 = if (bx1 < 0) EasingCurve.DEFAULT_X1 / 100f else bx1 / 100f
    val cy1 = if (by1 < 0) EasingCurve.DEFAULT_START / 100f else by1 / 100f
    val cx2 = if (bx2 < 0) EasingCurve.DEFAULT_X2 / 100f else bx2 / 100f
    val cy2 = if (by2 < 0) EasingCurve.DEFAULT_END / 100f else by2 / 100f
    return tween<Float>(durationMillis = durMs, easing = CubicBezierEasing(cx1, cy1, cx2, cy2))
}

private fun lerp(a: Float, b: Float, k: Float): Float = a + (b - a) * k

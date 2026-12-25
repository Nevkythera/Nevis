package com.Nevkythera.OnyxUIEnhance.Nevis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.PorterDuff
import android.widget.ImageView
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ChoiceWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.HighlightSwitchCard
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NoteText
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.PreviewIconButton
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.AnimPreviewColors
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.animPreviewColors
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.previewBlockTextStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.previewLabelTextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 自绘控制中心磁贴目录：id 对齐 OnyxUI Android 11 反编译 QSFactoryImpl 得到的系统 QSTile spec。
 * 布局顺序/显示子集仍只保存在模块 ConfigStore，不写回系统 QSTileHost。
 */
private data class HyperOsQsTileSpec(
    val id: String,
    val zh: String,
    val en: String,
    val glyph: String,
    val defaultOn: Boolean = false,
)

private val HYPEROS_QS_TILE_CATALOG: List<HyperOsQsTileSpec> = listOf(
    HyperOsQsTileSpec("wifi", "Wi-Fi", "Wi-Fi", "W", true),
    HyperOsQsTileSpec("cell", "移动数据", "Mobile data", "4G", true),
    HyperOsQsTileSpec("bt", "蓝牙", "Bluetooth", "B", true),
    HyperOsQsTileSpec("flashlight", "手电筒", "Flashlight", "光"),
    HyperOsQsTileSpec("sound", "声音模式", "Sound", "音", true),
    HyperOsQsTileSpec("dnd", "勿扰", "Do Not Disturb", "勿"),
    HyperOsQsTileSpec("rotation", "自动旋转", "Auto-rotate", "转", true),
    HyperOsQsTileSpec("airplane", "飞行模式", "Airplane mode", "飞"),
    HyperOsQsTileSpec("hotspot", "个人热点", "Hotspot", "热"),
    HyperOsQsTileSpec("battery", "省电模式", "Battery saver", "省"),
    HyperOsQsTileSpec("screenrecord", "屏幕录制", "Screen record", "录"),
    HyperOsQsTileSpec("cast", "投屏", "Cast", "投"),
    HyperOsQsTileSpec("location", "位置信息", "Location", "位"),
    HyperOsQsTileSpec("nfc", "NFC", "NFC", "N"),
    HyperOsQsTileSpec("dark", "深色模式", "Dark mode", "深"),
    HyperOsQsTileSpec("night", "护眼模式", "Night display", "护"),
    HyperOsQsTileSpec("reading_mode", "阅读模式", "Reading mode", "阅"),
    HyperOsQsTileSpec("livedisplay", "显示模式", "Live display", "显"),
    HyperOsQsTileSpec("anti_flicker", "防闪烁", "Anti-flicker", "闪"),
    HyperOsQsTileSpec("aod", "息屏显示", "AOD", "熄"),
    HyperOsQsTileSpec("ambient_display", "环境显示", "Ambient display", "环"),
    HyperOsQsTileSpec("heads_up", "悬浮通知", "Heads up", "浮"),
    HyperOsQsTileSpec("caffeine", "屏幕常亮", "Caffeine", "亮"),
    HyperOsQsTileSpec("saver", "流量节省", "Data saver", "流"),
    HyperOsQsTileSpec("vpn", "VPN", "VPN", "V"),
    HyperOsQsTileSpec("sync", "同步", "Sync", "同"),
    HyperOsQsTileSpec("work", "工作模式", "Work mode", "工"),
    HyperOsQsTileSpec("gaming", "游戏模式", "Gaming mode", "游"),
    HyperOsQsTileSpec("profiles", "情景模式", "Profiles", "情"),
    HyperOsQsTileSpec("mono", "单声道", "Mono audio", "单"),
    HyperOsQsTileSpec("volume_panel", "音量面板", "Volume", "量"),
    HyperOsQsTileSpec("soundsearch", "声音搜索", "Sound search", "搜"),
    HyperOsQsTileSpec("powermenu", "电源菜单", "Power menu", "电"),
    HyperOsQsTileSpec("reboot", "重启", "Reboot", "重"),
    HyperOsQsTileSpec("user", "用户切换", "User", "户"),
    HyperOsQsTileSpec("weather", "天气", "Weather", "天"),
    HyperOsQsTileSpec("locale", "语言切换", "Locale", "语"),
    HyperOsQsTileSpec("dpi", "显示密度", "Density", "密"),
    HyperOsQsTileSpec("edge_retraction", "边缘收缩", "Edge retraction", "边"),
    HyperOsQsTileSpec("inversion", "颜色反转", "Color inversion", "反"),
    HyperOsQsTileSpec("bg_auto_clear", "后台自动清理", "Background clear", "清"),
    HyperOsQsTileSpec("dataswitch", "数据切换", "Data switch", "切"),
    HyperOsQsTileSpec("cpuinfo", "CPU 信息", "CPU info", "C"),
    HyperOsQsTileSpec("fpsinfo", "FPS 信息", "FPS info", "F"),
    HyperOsQsTileSpec("compass", "指南针", "Compass", "南"),
    HyperOsQsTileSpec("smartpixels", "智能像素", "Smart pixels", "像"),
    HyperOsQsTileSpec("powershare", "反向充电", "Power share", "充"),
    HyperOsQsTileSpec("onthego", "OTG", "On-the-go", "O"),
    HyperOsQsTileSpec("usb_tether", "USB 共享", "USB tether", "U"),
)

private val HYPEROS_QS_TILE_BY_ID: Map<String, HyperOsQsTileSpec> =
    HYPEROS_QS_TILE_CATALOG.associateBy { it.id }

/**
 * 样式渲染所需文案（纯字符串）。
 *
 * SystemUI 宿主进程里模块 R.string 资源 id 与宿主 Resources 不对齐，绝不能在
 * [QSStylePanel] 内直接调用 `stringResource`；由调用方传入已解析好的文案：
 * 页内预览用 [rememberQSStyleStrings]，SystemUI hook 侧用宿主 Context 自行构造。
 */
data class QSStyleStrings(
    val progressLabel: String,
    val brightnessLabel: String,
    val volumeLabel: String,
    val notPlayingLabel: String,
    val playDescription: String,
    val addTilesLabel: String,
    val tileLabels: Map<String, String>,
    /** SystemUI 同步的真实图标（位图），供 App 内编辑页预览。 */
    val tileIcons: Map<String, android.graphics.Bitmap> = emptyMap(),
    /** SystemUI 同步的静态目录外 spec → 标签（含第三方 custom(...) TileService 入口）。 */
    val extraTileIds: Map<String, String> = emptyMap(),
    /** SystemUI 真实存在的磁贴候选（含第三方入口）；空表示尚未同步成功。 */
    val availableTileIds: List<String> = emptyList(),
)

/**
 * 宿主模式配色（纯值，不触碰模块/宿主主题）。
 * [container] 为 null 时顶层不画背景，由「莫奈取色优化」的全屏 scrim 提供背景遮罩。
 */
data class QSStyleColors(
    val container: Color? = null,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val outline: Color,
    val iconTint: Color,
    /** 亮度/音量竖条未激活轨：与「莫奈取色优化」M3E 亮度条同源 secondaryContainer。 */
    val sliderTrack: Color = outline,
)

/**
 * 宿主模式磁贴数据（由 QSStyleHooks 从系统 QSTile 同步，纯值不依赖 SystemUI 插件类）。
 * [spec] 为系统 QSTileHost 的 tile spec；点击/长按由宿主回调转交 ROM 原生通道。
 */
data class QSStyleTileData(
    val spec: String,
    val label: String,
    val active: Boolean,
    val disabled: Boolean = false,
    val icon: android.graphics.drawable.Drawable? = null,
)

/** 宿主模式媒体播放卡片数据（由 MediaSessionManager 同步，纯值不依赖 SystemUI 类）。 */
data class QSStyleMediaData(
    val title: String,
    val artist: String,
    val albumArt: android.graphics.Bitmap? = null,
    val playing: Boolean = false,
)

@Composable
fun rememberQSStyleStrings(
    synced: List<XposedRepo.SynQsTile> = emptyList(),
): QSStyleStrings {
    val zh = runCatching {
        @Suppress("DEPRECATION")
        Locale.getDefault().language.equals("zh", ignoreCase = true)
    }.getOrDefault(true)
    val labels = linkedMapOf<String, String>()
    HYPEROS_QS_TILE_CATALOG.forEach { labels[it.id] = if (zh) it.zh else it.en }
    val extra = linkedMapOf<String, String>()
    val icons = linkedMapOf<String, android.graphics.Bitmap>()
    synced.forEach { t ->
        labels[t.spec] = t.label
        t.icon?.let { icons[t.spec] = it }
        if (!HYPEROS_QS_TILE_BY_ID.containsKey(t.spec)) extra[t.spec] = t.label
    }
    return QSStyleStrings(
        progressLabel = stringResource(R.string.hyperos_qs_progress),
        brightnessLabel = stringResource(R.string.hyperos_qs_brightness),
        volumeLabel = stringResource(R.string.hyperos_qs_volume),
        notPlayingLabel = stringResource(R.string.hyperos_qs_not_playing),
        playDescription = stringResource(R.string.hyperos_qs_play),
        addTilesLabel = stringResource(R.string.hyperos_qs_add_tiles),
        tileLabels = labels,
        tileIcons = icons,
        extraTileIds = extra,
        availableTileIds = synced.map { it.spec }.distinct(),
    )
}

/** 4 列网格；进入/退出动画统一为整体向下位移淡入（无逐层 lag）。 */
private const val HYPEROS_QS_COLUMNS = 4

/** 自绘 QS 样式管理页（模板复用自定义过渡动画页：门控高亮开关 + 折叠预览配置区）。 */
@Composable
fun QSStyleScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    NevisScaffold(config = config) {
        QSStylePage(config = config, highlightKey = highlightKey, onBack = onBack)
    }
}

@Composable
private fun QSStylePage(
    config: ConfigStore,
    highlightKey: String?,
    onBack: () -> Unit,
) {
    val masterEnabled by config.hyperosQsPanel
    val tileStyle by config.hyperosQsTileStyle
    val shadeAnimType by config.shadeCollapseAnimType
    val statusBarAlign by config.hyperosQsStatusBarAlign
    val statusBarOffset by config.hyperosQsStatusBarOffset
    val statusBarScale by config.hyperosQsStatusBarScale
    val masterSwitchLabel = if (masterEnabled) {
        stringResource(R.string.hyperos_qs_enable)
    } else {
        stringResource(R.string.hyperos_qs_disable)
    }
    val actionLabel = stringResource(R.string.hyperos_qs_edit)
    val doneLabel = stringResource(R.string.hyperos_qs_done)
    val resetLabel = stringResource(R.string.hyperos_qs_reset)
    val appCtx = LocalContext.current
    val repo = remember(appCtx) { XposedRepo.getInstance(appCtx) }
    var synced by remember { mutableStateOf(repo.syncedQsTiles) }
    DisposableEffect(repo) {
        val listener: (List<XposedRepo.SynQsTile>) -> Unit = { synced = it }
        repo.addQsTilesListener(listener)
        // 进入编辑页主动向 SystemUI 请求一次全量真实磁贴（含图标与第三方入口），
        // 候选由 SystemUI 自身动态枚举，App 不传任何静态目录。
        runCatching {
            appCtx.sendBroadcast(
                android.content.Intent(XposedRepo.ACTION_REQUEST_QS_TILES)
                    .setPackage("com.android.systemui")
            )
        }
        onDispose { repo.removeQsTilesListener(listener) }
    }
    val styleStrings = rememberQSStyleStrings(synced)

    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(masterEnabled) {
        if (!masterEnabled) editing = false
    }

    FeatureSubPage(
        scope = ScopeTarget.SYSTEM_UI,
        titleRes = R.string.hyperos_qs_panel,
        onBack = onBack,
        highlightKey = highlightKey,
        afterLeadingContent = {
            // ===== 总门控高亮开关（Enable/Disable 文案随状态切换）——常显 =====
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                entry(NevisConfig.KEY_HYPEROS_QS_PANEL) {
                    HighlightSwitchCard(
                        title = masterSwitchLabel,
                        checked = masterEnabled,
                        onCheckedChange = config::setHyperosQsPanel,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ===== 磁贴样式下拉（色块 / 线框），默认色块 =====
            SplicedColumnGroup(
                title = stringResource(R.string.hyperos_qs_tile_style),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_HYPEROS_QS_TILE_STYLE) {
                    val styleOptions = listOf(
                        stringResource(R.string.hyperos_qs_tile_style_block),
                        stringResource(R.string.hyperos_qs_tile_style_outline),
                    )
                    ChoiceWidget(
                        title = stringResource(R.string.hyperos_qs_tile_style),
                        description = stringResource(R.string.hyperos_qs_tile_style_desc),
                        options = styleOptions,
                        selectedIndex = if (tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE) 1 else 0,
                        onSelect = { idx ->
                            config.setHyperosQsTileStyle(
                                if (idx == 1) NevisConfig.QS_TILE_STYLE_OUTLINE
                                else NevisConfig.QS_TILE_STYLE_BLOCK
                            )
                        },
                        reserveLeadingSlot = false,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ===== 下拉 / 收起动画类型：dropdownmenu 卡片，按 ShadeAnimTypes 标记分发 =====
            SplicedColumnGroup(
                title = stringResource(R.string.shade_anim_type),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE) {
                    val animLabels = mapOf(
                        NevisConfig.ShadeAnimTypes.DEFAULT to stringResource(R.string.shade_anim_type_default),
                        NevisConfig.ShadeAnimTypes.HYPEROS to stringResource(R.string.shade_anim_type_hyperos),
                        NevisConfig.ShadeAnimTypes.SPRING to stringResource(R.string.shade_anim_type_spring),
                        NevisConfig.ShadeAnimTypes.EASE_OUT to stringResource(R.string.shade_anim_type_ease_out),
                        NevisConfig.ShadeAnimTypes.CUSTOM to stringResource(R.string.shade_anim_type_custom),
                    )
                    val animOptions = NevisConfig.ShadeAnimTypes.ORDER.map { animLabels.getValue(it) }
                    val animSelectedIndex = NevisConfig.ShadeAnimTypes.ORDER.indexOf(shadeAnimType).coerceAtLeast(0)
                    ChoiceWidget(
                        title = stringResource(R.string.entry_shade_anim),
                        description = stringResource(R.string.shade_anim_type_desc),
                        options = animOptions,
                        selectedIndex = animSelectedIndex,
                        onSelect = { idx ->
                            NevisConfig.ShadeAnimTypes.ORDER.getOrNull(idx)?.let {
                                config.setShadeCollapseAnimType(it)
                            }
                        },
                        reserveLeadingSlot = false,
                    )
                }
            }
            NoteText(text = stringResource(R.string.shade_anim_skeleton_hint))

            AnimatedVisibility(
                visible = masterEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    // ===== 自绘控制中心预览（4 列网格 + 逐层浮现下沉 + 长按拖拽）=====
                    SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                        entry("hyperos_qs_preview") {
                            QSStylePanel(
                                layout = config.hyperosQsTileLayout.value,
                                onLayoutChange = config::setHyperosQsTileLayout,
                                editing = editing,
                                strings = styleStrings,
                                tileStyle = tileStyle,
                            )
                        }
                    }

                    // ===== 状态栏：对齐方式 + 居左/居右间隔（相对屏幕宽度比例）=====
                    SplicedColumnGroup(
                        title = stringResource(R.string.hyperos_qs_status_bar),
                        highlightKey = highlightKey,
                    ) {
                        entry(NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_ALIGN) {
                            val alignOptions = listOf(
                                stringResource(R.string.hyperos_qs_status_bar_align_right),
                                stringResource(R.string.hyperos_qs_status_bar_align_center),
                                stringResource(R.string.hyperos_qs_status_bar_align_left),
                            )
                            ChoiceWidget(
                                title = stringResource(R.string.hyperos_qs_status_bar_align),
                                description = stringResource(R.string.hyperos_qs_status_bar_align_desc),
                                options = alignOptions,
                                selectedIndex = when (statusBarAlign) {
                                    NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> 2
                                    NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> 1
                                    else -> 0
                                },
                                onSelect = { idx ->
                                    config.setHyperosQsStatusBarAlign(
                                        when (idx) {
                                            2 -> NevisConfig.QS_STATUS_BAR_ALIGN_LEFT
                                            1 -> NevisConfig.QS_STATUS_BAR_ALIGN_CENTER
                                            else -> NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT
                                        }
                                    )
                                },
                                reserveLeadingSlot = false,
                            )
                        }
                        entry(
                            NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_OFFSET,
                            visible = statusBarAlign != NevisConfig.QS_STATUS_BAR_ALIGN_CENTER,
                        ) {
                            SliderWidget(
                                title = stringResource(
                                    if (statusBarAlign == NevisConfig.QS_STATUS_BAR_ALIGN_LEFT) {
                                        R.string.hyperos_qs_status_bar_offset_left
                                    } else {
                                        R.string.hyperos_qs_status_bar_offset_right
                                    }
                                ),
                                value = statusBarOffset.toFloat(),
                                onValueChange = { config.setHyperosQsStatusBarOffset(it.toInt()) },
                                valueRange = 0f..100f,
                                valueText = "$statusBarOffset%",
                                description = stringResource(R.string.hyperos_qs_status_bar_offset_desc),
                            )
                        }
                        entry(NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_SCALE) {
                            SliderWidget(
                                title = stringResource(R.string.hyperos_qs_status_bar_scale),
                                value = statusBarScale,
                                onValueChange = config::setHyperosQsStatusBarScale,
                                valueRange = 0.5f..2f,
                                valueText = String.format(
                                    java.util.Locale.US, "%.2fx", statusBarScale,
                                ),
                                description = stringResource(R.string.hyperos_qs_status_bar_scale_desc),
                            )
                        }
                    }

                    // ===== 编辑 / 恢复默认 =====
                    SplicedColumnGroup(
                        title = stringResource(R.string.hyperos_qs_edit),
                        highlightKey = highlightKey,
                    ) {
                        entry(NevisConfig.KEY_HYPEROS_QS_TILE_LAYOUT) {
                            OptionWidget(
                                title = if (editing) doneLabel else actionLabel,
                                description = stringResource(R.string.hyperos_qs_edit_hint),
                                reserveLeadingSlot = false,
                                showArrow = false,
                                onClick = { editing = !editing },
                            )
                        }
                        entry("hyperos_qs_reset_layout") {
                            OptionWidget(
                                title = resetLabel,
                                description = stringResource(R.string.hyperos_qs_hint),
                                reserveLeadingSlot = false,
                                showArrow = false,
                                onClick = {
                                    config.setHyperosQsTileLayout(NevisConfig.DEFAULT_HYPEROS_QS_TILE_LAYOUT)
                                },
                            )
                        }
                    }
                }
            }
        },
    )
}

/**
 * HyperOS 展开 / 收起动画参数（App 预览与 SystemUI Hook 共用）。
 *
 * 展开：ValueAnimator 走线性时间，逐层 [linear] 时间轴铺满 [EXPAND_MS]，
 * 每层位移/缩放独立套用 [EXPAND_INTERPOLATOR]（完整从快到慢），不透明度按进度线性渐变。
 * 收起：保持原有快速收敛链路（[COLLAPSE_INTERPOLATOR] + [LAYER_STAGGER_MS] / [LAYER_DURATION_MS]），
 * 与展开参数解耦，避免改动收起观感。
 */
object HyperOsShadeAnim {
    const val START_SCALE = 0.5f
    /** 展开时长从 1440 调快一半至 720；收起保持 900 不变。 */
    const val EXPAND_MS = 720L
    const val COLLAPSE_MS = 900L
    /** 展开逐层间隔与单层时长按实际层数动态归一化到 [EXPAND_MS]（等比 60f）。 */
    const val EXPAND_STAGGER_MS = 60f
    /** 收起专用参数（观感已确认，保持不变）。 */
    const val LAYER_STAGGER_MS = 60f
    const val LAYER_DURATION_MS = 600f
    /** 展开位移/缩放：起点斜率大、终点斜率为 0，完整铺满单层时长，避免慢尾段被截断。 */
    val EXPAND_INTERPOLATOR = android.view.animation.PathInterpolator(0.05f, 0.45f, 0.2f, 1f)
    /** 收起位移（观感已确认，保持不变）。 */
    val COLLAPSE_INTERPOLATOR = android.view.animation.PathInterpolator(0.05f, 0.7f, 0.15f, 1f)
}

/**
 * 自绘 QS 样式渲染入口（样式分发点；后续新增样式在此按样式 ID 分发到对应 Composable）。
 *
 * 第一版（HyperOS 样式布局）：亮度条 + 固定 4 列磁贴网格 + 进度驱动的逐层浮现下沉 + 编辑态增删拖拽。
 *
 * @param expansion 非 null 时由外部原生展开进度驱动（SystemUI hook 实机场景），隐藏预览播放控件；
 *                  null 时为 Nevis 页内预览，由内部 Animatable 自驱动并展示播放/进度控件。
 */
@Composable
fun QSStylePanel(
    layout: String,
    onLayoutChange: (String) -> Unit,
    strings: QSStyleStrings,
    editing: Boolean = false,
    expansion: Float? = null,
    /** 宿主模式：原生展开进度的 State。读取下推到 graphicsLayer lambda，避免整树重组。 */
    expansionState: State<Float>? = null,
    /** 宿主模式配色；container=null 即去白底，交由莫奈 scrim 提供背景。 */
    colors: QSStyleColors? = null,
    /** 宿主模式：从系统 QSTile 同步的真实磁贴数据；非 null 时替代本地静态目录。 */
    tiles: List<QSStyleTileData>? = null,
    /** 宿主模式点击/长按：转交 ROM 原生 QSTile.click() / longClick()。 */
    onTileClick: ((String) -> Unit)? = null,
    onTileLongClick: ((String) -> Unit)? = null,
    /** 磁贴外观：block=色块（M3E 大色块，默认），outline=线框（无字外框）。 */
    tileStyle: String = NevisConfig.QS_TILE_STYLE_BLOCK,
    /** 宿主模式真实系统亮度 State（0..1）；读取下推到亮度条子组件，拖动不重组磁贴网格。 */
    brightnessState: State<Float>? = null,
    /** 宿主模式亮度拖动回调。 */
    onBrightnessChange: ((Float) -> Unit)? = null,
    /** 宿主模式真实音量 State（0..1）；读取下推到 2×2 指示器子组件。 */
    volumeState: State<Float>? = null,
    /** 宿主模式音量拖动回调。 */
    onVolumeChange: ((Float) -> Unit)? = null,
    /** 宿主模式当前媒体播放信息 State；读取下推到媒体卡片子组件。 */
    mediaState: State<QSStyleMediaData?>? = null,
    /** 宿主模式媒体控制动作：play / pause / next / prev。 */
    onMediaAction: ((String) -> Unit)? = null,
    /** 宿主模式上报亮度/音量轨道矩形（窗口坐标），由 View 层唯一仲裁触摸。 */
    onSliderZones: ((List<androidx.compose.ui.geometry.Rect>) -> Unit)? = null,
    /** 宿主模式上报每个磁贴的屏幕矩形，供详细卡片从磁贴原位展开/收起。 */
    onTileBounds: ((String, android.graphics.Rect) -> Unit)? = null,
    /** 宿主模式系统状态栏图标集合（slot/类型/级别/兜底 Drawable），由 Hook 侧实时同步。 */
    statusIcons: State<List<QSStyleStatusIcon>>? = null,
    /** 用户提供的状态栏图标 overlay 资源（com.android.systemui.overlay）。 */
    overlayResources: android.content.res.Resources? = null,
    /** HyperOS 展开动画进度 State（0..1）；null 表示不启用逐层控制（默认 type），读取下推到 graphicsLayer。 */
    revealState: State<Float?>? = null,
    /** 当前动画方向（true=展开 / false=收起）；仅展开使用逐层完整 ease-out 时间轴，收起保持原链路。 */
    revealExpanding: State<Boolean>? = null,
) {
    // 候选严格以 SystemUI 动态同步的真实入口为准；仅 App 内预览模式（无宿主同步）才用静态默认布局。
    val allowedIds = remember(strings, colors) {
        strings.availableTileIds.ifEmpty {
            if (colors == null) HYPEROS_QS_TILE_BY_ID.keys.toList() else emptyList()
        }
    }
    val tileIds = remember(layout, allowedIds) {
        layout.split(",").map { it.trim() }.filter { it in allowedIds }.distinct()
    }
    val currentTileIds by rememberUpdatedState(tileIds)
    val currentOnLayoutChange by rememberUpdatedState(onLayoutChange)

    val pc = if (colors == null) animPreviewColors() else null
    // 预览模式亮度 State：与宿主模式统一走 State<Float>，让滑块在 Canvas 绘制阶段读值，
    // 拖动时只重绘 Canvas，不触发整棵 QS 面板重组。
    val brightnessLocal = remember { mutableFloatStateOf(0.62f) }
    val volumeLocal = remember { mutableFloatStateOf(0.5f) }
    var brightness by brightnessLocal
    var draggingId by remember { mutableStateOf<String?>(null) }
    var localActiveIds by remember {
        mutableStateOf(HYPEROS_QS_TILE_CATALOG.filter { it.defaultOn }.map { it.id }.toSet())
    }
    val progress = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf(false) }

    // 循环播放「收起 → 展开」，中途反向连续；只在页内预览模式启动，实机由原生进度驱动。
    LaunchedEffect(playing, expansion) {
        if (playing && expansion == null) {
            while (true) {
                progress.snapTo(1f)
                progress.animateTo(0f, tween(420, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
                delay(200)
                progress.animateTo(1f, tween(620, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
                delay(900)
            }
        }
    }

    // 基础「向下位移 + 淡入」：不再按行分层 lag。
    // 宿主模式由外层全屏容器的 View 动画驱动，Compose 内部保持静态 p=1，
    // 避免每帧重组；页内预览用同一个整体位移淡入口径播放。
    val p = if (editing || expansionState != null) 1f else (expansion ?: progress.value)

    val cardShape = if (colors == null) Modifier.clip(RoundedCornerShape(16.dp)) else Modifier
    val bgColor = colors?.container ?: pc?.container ?: Color.Transparent
    // 宿主模式动画由外层 View 硬件层驱动，省掉一个整屏合成层
    val hostMotion = if (expansionState != null) Modifier else Modifier.graphicsLayer {
        alpha = p
        // 下拉时从上往下淡入：起始在上方（-16dp），随进度回到 0
        translationY = -(1f - p) * 16.dp.toPx()
    }
    // HyperOS 逐层磁贴动画：滚动容器与行不动，直接改每个磁贴的位移 + 1/2 尺寸缩放 + 渐显。
    // 起始态等效于整面板以右上角 (W,0) 锚定 0.5× 缩小且保持原排列，逐磁贴换算成位移向量；
    // 绘制超出滚动容器时由 View 层 clipChildren=false 放行。
    // 布局坐标只在首次布局写入，动画每帧只在 graphicsLayer 绘制阶段读取，零重组。
    var panelOrigin by remember { mutableStateOf(Offset.Zero) }
    var panelWidthPx by remember { mutableFloatStateOf(0f) }
    val tileCenters = remember { mutableStateMapOf<String, Offset>() }
    val recordTileCenter: (String, androidx.compose.ui.layout.LayoutCoordinates) -> Unit =
        { key, coords ->
            val c = coords.boundsInRoot().center
            if (tileCenters[key] != c) tileCenters[key] = c
        }
    // 逐层时间轴需要最大层号（layer 0 = 亮度条/媒体，layer 1..N = 磁贴行），
    // 让展开的 stagger + 单层时长精确铺满 EXPAND_MS，不浪费 ease-out 慢尾段。
    val sourceCount = tiles?.size ?: tileIds.size
    val maxLayer = (sourceCount + HYPEROS_QS_COLUMNS - 1) / HYPEROS_QS_COLUMNS + 1
    val expandStagger = minOf(
        HyperOsShadeAnim.EXPAND_STAGGER_MS,
        HyperOsShadeAnim.EXPAND_MS * 0.35f / maxLayer.coerceAtLeast(1),
    )
    val expandLayerDuration = (HyperOsShadeAnim.EXPAND_MS - maxLayer * expandStagger)
        .coerceAtLeast(1f)
    val revealTile: (String, Int) -> Modifier = { key, layer ->
        val state = revealState
        if (state == null) Modifier else Modifier.graphicsLayer {
            // null 表示默认下拉动画，不启用逐层控制；必须直接早退而不能按 0f 处理，
            // 否则 alpha=0 + 0.5× 缩放会让所有磁贴不可见（只看得到状态栏）。
            val rs = state.value ?: return@graphicsLayer
            val expanding = revealExpanding?.value == true
            val (motion, opacity) = if (expanding) {
                // 展开：rs 为线性时间进度（0→1），每层错开 expandStagger 毫秒；
                // 位移/缩放对局部线性时间完整套用 ease-out（快→慢），
                // 不透明度按动画进度线性渐变，最后一层在 rs=1 时恰好到位。
                val linear = (
                    (rs * HyperOsShadeAnim.EXPAND_MS - layer * expandStagger) /
                        expandLayerDuration
                    ).coerceIn(0f, 1f)
                HyperOsShadeAnim.EXPAND_INTERPOLATOR.getInterpolation(linear) to linear
            } else {
                // 收起：保持原链路不变（观感已确认）
                val local = (
                    (rs * HyperOsShadeAnim.EXPAND_MS - layer * HyperOsShadeAnim.LAYER_STAGGER_MS) /
                        HyperOsShadeAnim.LAYER_DURATION_MS
                    ).coerceIn(0f, 1f)
                local to local
            }
            val inv = 1f - motion
            alpha = opacity
            val scale = HyperOsShadeAnim.START_SCALE +
                (1f - HyperOsShadeAnim.START_SCALE) * motion
            scaleX = scale
            scaleY = scale
            val center = tileCenters[key]
            val w = panelWidthPx
            if (center != null && w > 0f) {
                val k = inv * (1f - HyperOsShadeAnim.START_SCALE)
                translationX = k * (w - (center.x - panelOrigin.x))
                translationY = -k * (center.y - panelOrigin.y)
            }
            transformOrigin = TransformOrigin.Center
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(cardShape)
            .background(bgColor)
            .then(hostMotion)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .onGloballyPositioned {
                if (panelOrigin != it.positionInRoot()) panelOrigin = it.positionInRoot()
                val w = it.size.width.toFloat()
                if (panelWidthPx != w) panelWidthPx = w
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 顶部操作栏：仅页内预览展示播放逐层动画 + 展开进度滑杆；实机由原生进度驱动。
        if (expansionState == null && expansion == null) {
            val pv = pc ?: animPreviewColors()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewIconButton(
                    onClick = {
                        playing = !playing
                        // 暂停时保持当前帧，不强制归位
                    }
                ) {
                    Text(
                        if (playing) "❚❚" else "▶",
                        color = pv.iconTint,
                        fontSize = 14.sp,
                    )
                }
                Text(
                    strings.progressLabel,
                    style = previewLabelTextStyle(),
                    color = pv.iconTint,
                )
                Slider(
                    value = p,
                    onValueChange = {
                        playing = false
                        scope.launch { progress.snapTo(it) }
                    },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = pv.primary,
                        activeTrackColor = pv.primary,
                        inactiveTrackColor = pv.outline,
                    ),
                )
            }
        }

        // 状态栏由宿主在滚动容器外单独挂载（QSStyleHooks），不受滚动容器滚动影响。

        // 顶部两个 2×2 组件并排（各占 2 列 × 2 行，合计 4 列 × 2 行，置于 panel 最顶上）：
        // 左 = 亮度 + 音量两根竖条放在同一个 2×2 组件内；右 = 2×2 样式媒体播放器。
        Row(
            // 顶部组件层级高于下方磁贴行，展开位移时不被磁贴遮挡
            modifier = Modifier.fillMaxWidth().zIndex(100f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QSStyleDualSliderCard(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .then(revealTile("slider", 0))
                    .onGloballyPositioned { recordTileCenter("slider", it) },
                colors = colors,
                pc = pc,
                brightnessLabel = strings.brightnessLabel,
                volumeLabel = strings.volumeLabel,
                brightnessState = brightnessState ?: brightnessLocal,
                volumeState = volumeState ?: volumeLocal,
                onBrightnessChange = onBrightnessChange ?: { brightness = it },
                onVolumeChange = onVolumeChange ?: {},
                onSliderZones = onSliderZones,
            )
            QSStyleMediaSlot(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .then(revealTile("media", 0))
                    .onGloballyPositioned { recordTileCenter("media", it) },
                mediaState = mediaState,
                colors = colors,
                tileStyle = tileStyle,
                notPlayingLabel = strings.notPlayingLabel,
                onAction = onMediaAction,
            )
        }

        // 4 列网格：长按拖拽重排，严格遵循 4 列，增删后自动补位。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(editing) {
                    if (!editing) return@pointerInput
                    val spacingPx = 8.dp.toPx()
                    fun indexAt(pos: Offset, size: IntSize, count: Int): Int {
                        if (count <= 0 || size.width <= 0) return -1
                        val cellW = (size.width - spacingPx * (HYPEROS_QS_COLUMNS - 1)) / HYPEROS_QS_COLUMNS
                        val step = cellW + spacingPx
                        val col = (pos.x / step).toInt().coerceIn(0, HYPEROS_QS_COLUMNS - 1)
                        val maxRow = ((count - 1) / HYPEROS_QS_COLUMNS).coerceAtLeast(0)
                        val row = (pos.y / step).toInt().coerceIn(0, maxRow)
                        return (row * HYPEROS_QS_COLUMNS + col).coerceIn(0, count - 1)
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { pos ->
                            val idx = indexAt(pos, size, currentTileIds.size)
                            draggingId = currentTileIds.getOrNull(idx)
                        },
                        onDrag = { change, _ ->
                            val id = draggingId ?: return@detectDragGesturesAfterLongPress
                            val from = currentTileIds.indexOf(id)
                            val to = indexAt(change.position, size, currentTileIds.size)
                            if (from >= 0 && to >= 0 && to != from) {
                                val reordered = currentTileIds.toMutableList().apply { add(to, removeAt(from)) }
                                currentOnLayoutChange(reordered.joinToString(","))
                            }
                        },
                        onDragEnd = { draggingId = null },
                        onDragCancel = { draggingId = null },
                    )
                },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val gridItems: List<QSStyleTileData?> = if (tiles != null) {
                // 宿主模式：完全使用从系统 QSTile 同步的 spec / label / 状态
                tiles.chunked(HYPEROS_QS_COLUMNS).flatMap { row ->
                    row + List(HYPEROS_QS_COLUMNS - row.size) { null }
                }
            } else {
                tileIds.chunked(HYPEROS_QS_COLUMNS).flatMap { row ->
                    row.map { id ->
                        QSStyleTileData(
                            spec = id,
                            label = strings.tileLabels[id] ?: id,
                            active = id in localActiveIds,
                        )
                    } + List(HYPEROS_QS_COLUMNS - row.size) { null }
                }
            }
            val gridRows = gridItems.chunked(HYPEROS_QS_COLUMNS)
            gridRows.forEachIndexed { rowIndex, rowItems ->
                // 末行不足 4 格时补空位，保证所有行严格 4 列对齐。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 上面的 QS 磁贴显示层级大于下面的：逐层展开位移时上方磁贴压住下方磁贴
                        .zIndex((gridRows.size - rowIndex).toFloat()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEachIndexed { col, data ->
                        val key = data?.spec ?: "empty_${rowIndex}_$col"
                        Box(
                            Modifier
                                .weight(1f)
                                .then(revealTile(key, rowIndex + 1))
                                .onGloballyPositioned { recordTileCenter(key, it) }
                        ) {
                            if (data != null) {
                                HyperOsQsTile(
                                    data = data,
                                    glyph = HYPEROS_QS_TILE_BY_ID[data.spec]?.glyph,
                                    previewIcon = strings.tileIcons[data.spec],
                                    colors = colors,
                                    tileStyle = tileStyle,
                                    onBounds = onTileBounds?.let { cb -> { r -> cb(data.spec, r) } },
                                    editing = editing,
                                    dragging = draggingId == data.spec,
                                    onRemove = {
                                        currentOnLayoutChange(
                                            currentTileIds.filterNot { it == data.spec }.joinToString(",")
                                        )
                                    },
                                    onClick = {
                                        if (tiles != null) {
                                            onTileClick?.invoke(data.spec)
                                        } else {
                                            localActiveIds = if (data.spec in localActiveIds) {
                                                localActiveIds - data.spec
                                            } else localActiveIds + data.spec
                                        }
                                    },
                                    onLongClick = {
                                        if (tiles != null) onTileLongClick?.invoke(data.spec)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 编辑态：展示尚未加入的磁贴，点击即追加到末尾（自动补位）
        if (editing && pc != null) {
            // 只列出 SystemUI 真实存在的 QSTile 入口（含第三方 custom(...)），
            // 不再混入 ROM 未提供的静态目录项。
            val available = strings.availableTileIds.filterNot { it in tileIds }
            if (available.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        strings.addTilesLabel,
                        style = previewLabelTextStyle(),
                        color = pc.iconTint,
                    )
                    available.chunked(3).forEach { group ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            group.forEach { spec ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(pc.secondary)
                                        .clickable {
                                            currentOnLayoutChange(
                                                (currentTileIds + spec).joinToString(",")
                                            )
                                        }
                                        .padding(horizontal = 6.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        val icon = strings.tileIcons[spec]
                                        if (icon != null && icon.width > 1 && icon.height > 1) {
                                            Image(
                                                bitmap = icon.asImageBitmap(),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(pc.onSecondary),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Text(
                                            strings.tileLabels[spec] ?: spec,
                                            style = previewLabelTextStyle(),
                                            color = pc.onSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个 4 列磁贴，按 [tileStyle] 分发两种外观：
 * - **色块**（默认）：严格复刻「莫奈取色优化」的 M3E 大色块 —— 实心背景 + 图标圆形底板 + 文字标签，
 *   颜色全部取自同一 QsPalette（tileActive / tileInactive / labelActive / labelInactive）。
 * - **线框**：无字、无图标圆底、无实心底色，只留圆角外框 + 居中图标，
 *   外框/图标取 QsPalette 的 primary / outline / onSurface。
 * 点击/长按在宿主模式走 ROM 原生 QSTile 通道。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HyperOsQsTile(
    data: QSStyleTileData,
    glyph: String?,
    /** App 内编辑页预览：SystemUI 同步过来的真实图标位图。 */
    previewIcon: android.graphics.Bitmap? = null,
    colors: QSStyleColors?,
    tileStyle: String = NevisConfig.QS_TILE_STYLE_BLOCK,
    onBounds: ((android.graphics.Rect) -> Unit)? = null,
    editing: Boolean,
    dragging: Boolean,
    onRemove: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val pc = if (colors == null) animPreviewColors() else null
    val active = data.active
    val isOutline = tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE

    val accent = colors?.primary ?: pc!!.primary
    val inactiveBg = colors?.secondary ?: pc!!.secondary
    val activeFg = colors?.onPrimary ?: pc!!.onPrimary

    // 开启/关闭颜色渐变动画（220ms）：只保留一个 Float 动画进度，
    // 背景 / 边框 / 图标染色全部在 Draw 阶段按进度插值。
    // ★ 原先 5 个 animate*AsState 在组合层逐帧解包，导致每个磁贴 60fps 全量重组，
    //   是开关状态渐变卡顿的直接原因；现在只触发 Draw 阶段重绘，零重组。
    val progress = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "qs_tile_active",
    )
    val outline = colors?.outline ?: pc!!.outline
    val iconTint = colors?.iconTint ?: pc!!.iconTint
    val tilePaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val surface = Modifier.drawBehind {
        val p = progress.value
        val corner = 20.dp.toPx()
        val path = android.graphics.Path().apply {
            addRoundRect(
                0f, 0f, size.width, size.height, corner, corner,
                android.graphics.Path.Direction.CW,
            )
        }
        if (isOutline) {
            tilePaint.style = android.graphics.Paint.Style.STROKE
            tilePaint.strokeWidth = (1f + p) * density
            tilePaint.color = lerpColor(outline, accent, p).toArgb()
        } else {
            tilePaint.style = android.graphics.Paint.Style.FILL
            tilePaint.color = lerpColor(inactiveBg, accent, p).toArgb()
        }
        drawIntoCanvas { it.nativeCanvas.drawPath(path, tilePaint) }
    }

    val localView = LocalView.current
    // 正常态不创建 graphicsLayer（每个都是独立合成层）；仅拖拽抬升/禁用时按需加
    val tileMotion = if (dragging) {
        Modifier.graphicsLayer { scaleX = 1.06f; scaleY = 1.06f }
    } else if (data.disabled) {
        Modifier.graphicsLayer { alpha = 0.45f }
    } else Modifier
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .then(tileMotion)
            .then(surface)
            .let { m ->
                if (onBounds == null) m
                else m.onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    val loc = IntArray(2).also { localView.getLocationOnScreen(it) }
                    onBounds(
                        android.graphics.Rect(
                            (b.left + loc[0]).toInt(), (b.top + loc[1]).toInt(),
                            (b.right + loc[0]).toInt(), (b.bottom + loc[1]).toInt(),
                        )
                    )
                }
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isOutline) {
            TileIcon(
                data, glyph, previewIcon,
                tintOf = { lerpColor(iconTint, accent, progress.value) },
                size = 28.dp,
            )
        } else {
            // 色块：仅保留色块背景，去文字与圆形底板，图标居中。
            // ★ 系统 QSTile 图标 Drawable 原色偏暗，不染色时在当前色块上不可见；
            //   按激活态套莫奈前景色，与线框样式同源取色。
            TileIcon(
                data = data,
                glyph = glyph,
                previewIcon = previewIcon,
                tintOf = { lerpColor(iconTint, activeFg, progress.value) },
                size = 28.dp,
            )
        }

        if (editing) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "×",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** 磁贴图标：色块样式用系统原色（不染色），线框样式按莫奈 tint 染色且拷贝 Drawable 防污染宿主。 */
@Composable
private fun TileIcon(
    data: QSStyleTileData,
    glyph: String?,
    previewIcon: android.graphics.Bitmap?,
    tintOf: (() -> Color)?,
    size: androidx.compose.ui.unit.Dp,
) {
    val drw = data.icon
    // 1×1 是 SystemUI 图标获取失败时的透明占位，不能挡住文字 fallback
    val bmp = previewIcon?.takeIf { it.width > 1 && it.height > 1 }
    if (drw != null) {
        // 直接在 Compose Canvas 绘制，省掉每磁贴一个 AndroidView(ImageView) 的测量/布局开销；
        // 且始终拷贝 Drawable 再设 bounds/tint，绝不污染 SystemUI 原生正在使用的实例。
        val drawable = remember(drw) {
            runCatching {
                drw.constantState?.newDrawable()?.mutate() ?: drw.mutate()
            }.getOrDefault(drw)
        }
        Canvas(modifier = Modifier.size(size)) {
            // Draw 阶段才读取进度色：只触发重绘，不触发 Compose 重组
            val argb = tintOf?.invoke()?.toArgb()
            if (argb != null) drawable.setColorFilter(argb, PorterDuff.Mode.SRC_IN)
            else drawable.clearColorFilter()
            drawable.setBounds(0, 0, this.size.width.toInt(), this.size.height.toInt())
            drawIntoCanvas { canvas -> drawable.draw(canvas.nativeCanvas) }
        }
    } else if (bmp != null) {
        val tint = tintOf?.invoke()
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = Modifier.size(size),
        )
    } else {
        Text(
            glyph ?: data.label.take(1).ifEmpty { "?" },
            color = tintOf?.invoke() ?: Color.White,
            fontSize = if (size >= 28.dp) 20.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/** 线性 ARGB 插值：用于 Draw 阶段按动画进度计算颜色，避免 animateColorAsState 触发重组。 */
private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    alpha = a.alpha + (b.alpha - a.alpha) * t,
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
)

/**
 * 亮度 + 音量双竖条：**同一个组件、无外壳**，占 2 列 × 2 行（与 2×2 播放器并排合计 4 列 × 2 行）。
 * 去掉外壳与内边距后，两根滑块各精确占 1 列宽、间距 8dp，与下方 4 列磁贴网格严格对齐；
 * 统一上报两条轨道矩形给 View 层仲裁触摸。滑块几何与分段配色取自 Amalor 的 MD3E 竖条规则：
 * 轨道宽 0.875×列宽、手柄宽 0.9375×列宽、外圆角 20dp（与磁贴同）、手柄上下各留 6dp 间隙，
 * 按下时只收窄手柄而不挤压轨道。数值 State 下推到各竖条的 Canvas 绘制阶段读取，
 * 拖动亮度/音量只重绘对应 Canvas，不触发 QS 面板重组。
 */
@Composable
private fun QSStyleDualSliderCard(
    modifier: Modifier = Modifier,
    colors: QSStyleColors?,
    pc: AnimPreviewColors?,
    brightnessLabel: String,
    volumeLabel: String,
    brightnessState: State<Float>,
    volumeState: State<Float>,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSliderZones: ((List<androidx.compose.ui.geometry.Rect>) -> Unit)? = null,
) {
    // 轨道矩形只写 View 层 @Volatile 缓存，不经 Compose State / LaunchedEffect，
    // 避免布局微动时触发整张双竖条卡片重组。
    val zones = remember { arrayOf<androidx.compose.ui.geometry.Rect?>(null, null) }
    val reportZones = {
        val cb = onSliderZones
        if (cb != null) {
            val list = listOfNotNull(zones[0], zones[1])
            if (list.isNotEmpty()) cb(list)
        }
    }
    val fg = colors?.iconTint ?: pc!!.iconTint
    val accent = colors?.primary ?: pc!!.primary
    // 与「莫奈取色优化」M3E 亮度条同源：未激活轨 secondaryContainer，激活段 primary
    val track = colors?.sliderTrack ?: pc!!.secondary
    val onAccent = colors?.onPrimary ?: pc!!.onPrimary
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AmalorVerticalSlider(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            label = brightnessLabel,
            isBrightness = true,
            valueState = brightnessState,
            accent = accent,
            track = track,
            fg = fg,
            onAccent = onAccent,
            onChange = onBrightnessChange,
            onZone = { zones[0] = it; reportZones() },
        )
        AmalorVerticalSlider(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            label = volumeLabel,
            isBrightness = false,
            valueState = volumeState,
            accent = accent,
            track = track,
            fg = fg,
            onAccent = onAccent,
            onChange = onVolumeChange,
            onZone = { zones[1] = it; reportZones() },
        )
    }
}

/**
 * Amalor MD3E 竖条：分段圆角轨道 + 按下时只收窄手柄，从下往上增长。
 * 数值在 Canvas 绘制阶段读取 [valueState]，拖动仅重绘 Canvas，不触发重组。
 */
@Composable
private fun AmalorVerticalSlider(
    modifier: Modifier = Modifier,
    label: String,
    isBrightness: Boolean,
    valueState: State<Float>,
    accent: Color,
    track: Color,
    fg: Color,
    onAccent: Color,
    onChange: (Float) -> Unit,
    onZone: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val touchSlop = remember(context) {
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    }
    var pressed by remember { mutableStateOf(false) }
    // 用 rememberUpdatedState 而非把 onChange 作为 pointerInput key：
    // 父级重组重建 lambda 时不会重启正在进行的拖拽，避免「拖滑块有时没反应」。
    val currentOnChange by rememberUpdatedState(onChange)
    val currentValueState = rememberUpdatedState(valueState)
    val segmentPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    // 绘制阶段复用 Path / RectF / radii：拖动时每帧只做 reset+set，零对象分配
    val segmentPath = remember { android.graphics.Path() }
    val segmentRect = remember { android.graphics.RectF() }
    val segmentRadii = remember { FloatArray(8) }
    val iconPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }
    }
    var lastZone by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    Box(
        modifier = modifier.semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                // 占满 1 列宽，与下方 4 列 QS 磁贴同宽、同 8dp 间距、同 16dp 外圆角；
                // 轨道 0.875×列宽、手柄 0.9375×列宽，观感与基础磁贴色块一致
                .fillMaxWidth()
                .fillMaxHeight()
                // 上报窗口坐标轨道矩形，由 View 层 QsStyleScrollView 唯一仲裁（同矩形不重复上报）
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInWindow()
                    if (rect != lastZone) {
                        lastZone = rect
                        onZone?.invoke(rect)
                    }
                }
                .pointerInput(Unit) {
                    val slop = touchSlop
                    var downY = 0f
                    var startValue = 0f
                    var dragging = false
                    var sawMove = false
                    // 相对位移拖拽：手指上移多少，滑块数值就增加多少（与触点绝对位置无关）
                    fun updateFromDelta(y: Float) {
                        val bottom = size.height
                        val inset = 2f * density
                        val span = (bottom - 2f * inset).coerceAtLeast(1f)
                        currentOnChange((startValue + (downY - y) / span).coerceIn(0.02f, 1f))
                    }
                    // 纯 Compose 手势：不再调用 requestDisallowInterceptTouchEvent。
                    // 是否交给滑块由 View 层按轨道区域 + 速度统一判定，彻底消除双向拉锯
                    // 导致的「拖一次后 disallow 残留、滑块失灵」。
                    // ★ pointerInput 的挂起块只执行一次，绝不能在 Release 时 break 退出
                    //   while(true)：否则协程结束，后续所有手势都不再被监听，表现为
                    //   「滑块拖拽一次之后再也无法触摸」。只复位状态，保持循环常驻。
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val change = ev.changes.firstOrNull() ?: continue
                            when (ev.type) {
                                PointerEventType.Press -> {
                                    downY = change.position.y
                                    // 锁定按下瞬间的数值，后续只按手指相对位移增减，不按触点绝对位置跳变
                                    startValue = currentValueState.value.value.coerceIn(0.02f, 1f)
                                    dragging = false
                                    sawMove = false
                                    pressed = true
                                    change.consume()
                                }
                                PointerEventType.Move -> {
                                    if (!change.pressed) continue
                                    sawMove = true
                                    if (!dragging && kotlin.math.abs(change.position.y - downY) >= slop) {
                                        dragging = true
                                    }
                                    if (dragging) {
                                        updateFromDelta(change.position.y)
                                    }
                                    change.consume()
                                }
                                PointerEventType.Release -> {
                                    // 补齐最后一帧相对位移；轻点（未越过 slop）不跳值
                                    if (dragging) {
                                        updateFromDelta(change.position.y)
                                    }
                                    pressed = false
                                    dragging = false
                                    sawMove = false
                                    change.consume()
                                }
                                else -> {
                                    // 取消事件：复位按下态，但保持协程存活等待下一次 DOWN
                                    if (!change.pressed) {
                                        pressed = false
                                        dragging = false
                                        sawMove = false
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val unit = density // 1dp
            val top = 0f
            val bottom = size.height
            val trackW = (w * 0.875f).coerceAtLeast(2f * unit)
            val handleW = (w * 0.9375f).coerceAtLeast(trackW)
            // 与基础 QS 磁贴 RoundedCornerShape(20.dp) 同圆角
            val corner = 20f * unit
            val thumbInset = 2f * unit
            val cx = w / 2f
            val v = valueState.value.coerceIn(0f, 1f)
            // QsSliderRules.thumbY
            val centerY = bottom - thumbInset - (bottom - top - 2f * thumbInset).coerceAtLeast(1f) * v
            val halfHandle = (if (pressed) 1f else 2f) * unit
            val gap = 6f * unit
            fun segment(y0: Float, y1: Float, rTop: Float, rBottom: Float, color: Color) {
                if (y1 - y0 <= 0.5f) return
                val limit = (y1 - y0) / 2f
                val a = minOf(rTop, limit)
                val b = minOf(rBottom, limit)
                segmentRadii[0] = a; segmentRadii[1] = a
                segmentRadii[2] = a; segmentRadii[3] = a
                segmentRadii[4] = b; segmentRadii[5] = b
                segmentRadii[6] = b; segmentRadii[7] = b
                segmentRect.set(cx - trackW / 2f, y0, cx + trackW / 2f, y1)
                segmentPath.reset()
                segmentPath.addRoundRect(
                    segmentRect, segmentRadii, android.graphics.Path.Direction.CW,
                )
                segmentPaint.color = color.toArgb()
                drawIntoCanvas { it.nativeCanvas.drawPath(segmentPath, segmentPaint) }
            }
            // 上段未激活 / 下段激活，手柄上下各留 gap，外侧圆角 16dp、内侧 2dp
            segment(top, centerY - halfHandle - gap, corner, 2f * unit, track)
            segment(centerY + halfHandle + gap, bottom, 2f * unit, corner, accent)
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - handleW / 2f, centerY - halfHandle),
                size = Size(handleW, halfHandle * 2f),
                cornerRadius = CornerRadius(halfHandle),
            )
            // QsSliderRules.iconY：图标默认停在轨道底部上方 28dp，手柄接近时上移避让
            val resting = bottom - 28f * unit
            val clearance = 24f * unit
            val iconY = if (resting - centerY >= clearance) resting else minOf(resting, centerY - clearance)
            val iconData = if (isBrightness) {
                SliderIconPaths.BRIGHTNESS
            } else {
                when {
                    v <= 0f -> SliderIconPaths.VOLUME_OFF
                    v <= 0.5f -> SliderIconPaths.VOLUME_DOWN
                    else -> SliderIconPaths.VOLUME_UP
                }
            }
            val iconColor = if (iconY > centerY) onAccent else fg
            // 与基础 QS 磁贴图标同为 28dp，宽轨下观感统一
            val halfSize = 14f * unit
            val iconPath = sliderIconPath(iconData)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                native.translate(cx - halfSize, iconY - halfSize)
                val s = (halfSize * 2f) / 24f
                native.scale(s, s)
                iconPaint.color = iconColor.toArgb()
                native.drawPath(iconPath, iconPaint)
                native.restore()
            }
        }
    }
}

/**
 * 亮度 / 音量图标路径复刻：取自 Amalor 的 Google Material Icons Rounded（24dp viewport）。
 * ★ 不通过模块 R.drawable 加载：SystemUI 宿主进程的 Context 只有宿主资源表，
 *   模块资源 id 在宿主里无效（实机表现为图标不显示）。路径常量由 PathParser 自绘，
 *   跨进程 100% 可用且与 Amalor 外观完全一致。
 */
private object SliderIconPaths {
    const val BRIGHTNESS =
        "M20 8.69V5c0-.55-.45-1-1-1h-3.69l-2.6-2.6c-.39-.39-1.02-.39-1.41 0L8.69 4H5" +
            "c-.55 0-1 .45-1 1v3.69l-2.6 2.6c-.39.39-.39 1.02 0 1.41L4 15.3V19c0 .55.45 1 1 1h3.69" +
            "l2.6 2.6c.39.39 1.02.39 1.41 0l2.6-2.6H19c.55 0 1-.45 1-1v-3.69l2.6-2.6" +
            "c.39-.39.39-1.02 0-1.41L20 8.69zM12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6 6 2.69 6 6" +
            "-2.69 6-6 6zm0-10c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4z"
    const val VOLUME_OFF =
        "M3.63 3.63c-.39.39-.39 1.02 0 1.41L7.29 8.7 7 9H4c-.55 0-1 .45-1 1v4c0 .55.45 1 1 1h3" +
            "l3.29 3.29c.63.63 1.71.18 1.71-.71v-4.17l4.18 4.18c-.49.37-1.02.68-1.6.91" +
            "c-.36.15-.58.53-.58.92 0 .72.73 1.18 1.39.91.8-.33 1.55-.77 2.22-1.31l1.34 1.34" +
            "c.39.39 1.02.39 1.41 0 .39-.39.39-1.02 0-1.41L5.05 3.63c-.39-.39-1.02-.39-1.42 0z" +
            "M19 12c0 .82-.15 1.61-.41 2.34l1.53 1.53c.56-1.17.88-2.48.88-3.87 0-3.83-2.4-7.11-5.78-8.4" +
            "c-.59-.23-1.22.23-1.22.86v.19c0 .38.25.71.61.85C17.18 6.54 19 9.06 19 12z" +
            "m-8.71-6.29l-.17.17L12 7.76V6.41c0-.89-1.08-1.33-1.71-.7z" +
            "M16.5 12c0-1.77-1.02-3.29-2.5-4.03v1.79l2.48 2.48c.01-.08.02-.16.02-.24z"
    const val VOLUME_DOWN =
        "M18.5 12c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02z" +
            "M5 10v4c0 .55.45 1 1 1h3l3.29 3.29c.63.63 1.71.18 1.71-.71V6.41" +
            "c0-.89-1.08-1.34-1.71-.71L9 9H6c-.55 0-1 .45-1 1z"
    const val VOLUME_UP =
        "M3 10v4c0 .55.45 1 1 1h3l3.29 3.29c.63.63 1.71.18 1.71-.71V6.41" +
            "c0-.89-1.08-1.34-1.71-.71L7 9H4c-.55 0-1 .45-1 1z" +
            "m13.5 2c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02z" +
            "M14 4.45v.2c0 .38.25.71.6.85C17.18 6.53 19 9.06 19 12s-1.82 5.47-4.4 6.5" +
            "c-.36.14-.6.47-.6.85v.2c0 .63.63 1.07 1.21.85C18.6 19.11 21 15.84 21 12" +
            "s-2.4-7.11-5.79-8.4c-.58-.23-1.21.22-1.21.85z"
}

private val sliderIconPathCache = HashMap<String, android.graphics.Path>()

private fun sliderIconPath(data: String): android.graphics.Path =
    sliderIconPathCache.getOrPut(data) { parseSliderIconPath(data) }

/**
 * 精简 SVG path 解析（覆盖 M/L/H/V/C/S/Z 大小写命令），替代隐藏 API
 * android.graphics.PathParser —— 在 SystemUI 宿主进程里零依赖、100% 可用。
 */
private fun parseSliderIconPath(d: String): android.graphics.Path {
    val path = android.graphics.Path()
    val tokens = Regex("[MmLlHhVvCcSsZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?")
        .findAll(d).map { it.value }.toList()
    var i = 0
    var cmd = ' '
    var cx = 0f
    var cy = 0f
    var sx = 0f
    var sy = 0f
    var ctrlX = 0f
    var ctrlY = 0f
    var lastCurve = false
    fun num(): Float = tokens[i++].toFloat()
    while (i < tokens.size) {
        val t = tokens[i]
        if (t.length == 1 && t[0].isLetter()) {
            cmd = t[0]
            i++
            if (cmd == 'Z' || cmd == 'z') {
                path.close()
                cx = sx
                cy = sy
                lastCurve = false
                continue
            }
        }
        val rel = cmd.isLowerCase()
        when (cmd.uppercaseChar()) {
            'M' -> {
                val x = num()
                val y = num()
                cx = if (rel) cx + x else x
                cy = if (rel) cy + y else y
                path.moveTo(cx, cy)
                sx = cx
                sy = cy
                cmd = if (rel) 'l' else 'L'
            }
            'L' -> {
                val x = num()
                val y = num()
                cx = if (rel) cx + x else x
                cy = if (rel) cy + y else y
                path.lineTo(cx, cy)
                lastCurve = false
            }
            'H' -> {
                val x = num()
                cx = if (rel) cx + x else x
                path.lineTo(cx, cy)
                lastCurve = false
            }
            'V' -> {
                val y = num()
                cy = if (rel) cy + y else y
                path.lineTo(cx, cy)
                lastCurve = false
            }
            'C' -> {
                val x1 = num()
                val y1 = num()
                val x2 = num()
                val y2 = num()
                val x = num()
                val y = num()
                val ax1 = if (rel) cx + x1 else x1
                val ay1 = if (rel) cy + y1 else y1
                val ax2 = if (rel) cx + x2 else x2
                val ay2 = if (rel) cy + y2 else y2
                val ax = if (rel) cx + x else x
                val ay = if (rel) cy + y else y
                path.cubicTo(ax1, ay1, ax2, ay2, ax, ay)
                ctrlX = ax2
                ctrlY = ay2
                cx = ax
                cy = ay
                lastCurve = true
            }
            'S' -> {
                val x2 = num()
                val y2 = num()
                val x = num()
                val y = num()
                val ax1 = if (lastCurve) 2f * cx - ctrlX else cx
                val ay1 = if (lastCurve) 2f * cy - ctrlY else cy
                val ax2 = if (rel) cx + x2 else x2
                val ay2 = if (rel) cy + y2 else y2
                val ax = if (rel) cx + x else x
                val ay = if (rel) cy + y else y
                path.cubicTo(ax1, ay1, ax2, ay2, ax, ay)
                ctrlX = ax2
                ctrlY = ay2
                cx = ax
                cy = ay
                lastCurve = true
            }
            else -> break
        }
    }
    return path
}

/**
 * 媒体播放控制图标路径：复刻 ROM SystemUI 原生 vector（24dp viewport）
 * ic_skip_previous_white / ic_play_arrow_white / ic_pause_white / ic_skip_next_white。
 * 用户提供的 overlay_icons.apk 只含状态栏与 QS 状态图标，不含媒体传输控制图标；
 * 与亮度/音量图标同样走自绘路径，不依赖宿主资源 id，热重载后依然稳定。
 */
private object MediaIconPaths {
    const val PREV = "M6 6h2v12H6zm3.5 6l8.5 6V6z"
    const val PLAY = "M8 5v14l11-7z"
    const val PAUSE = "M6 19h4V5H6v14zm8-14v14h4V5h-4z"
    const val NEXT = "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"
}

/** 2×2 样式播放器卡片：MediaSession 状态变化只重组媒体子组件，外观跟随磁贴样式。 */
@Composable
private fun QSStyleMediaSlot(
    modifier: Modifier = Modifier,
    mediaState: State<QSStyleMediaData?>?,
    colors: QSStyleColors?,
    tileStyle: String,
    notPlayingLabel: String,
    onAction: ((String) -> Unit)?,
) {
    val pc = if (colors == null) animPreviewColors() else null
    val media = mediaState?.value
    val cardBg = colors?.secondary ?: pc!!.secondary
    val accent = colors?.primary ?: pc!!.primary
    val onAccent = colors?.onPrimary ?: pc!!.onPrimary
    val fg = colors?.iconTint ?: pc!!.iconTint
    val outline = colors?.outline ?: pc!!.outline
    val shape = RoundedCornerShape(20.dp)
    val surface = if (tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE) {
        Modifier.border(width = 1.dp, color = outline, shape = shape)
    } else {
        Modifier.clip(shape).background(cardBg)
    }

    Column(
        modifier = modifier.then(surface).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Text(
            media?.title?.takeIf { it.isNotBlank() } ?: notPlayingLabel,
            style = previewBlockTextStyle(),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val artist = media?.artist?.takeIf { it.isNotBlank() }
        if (artist != null) {
            Text(
                artist,
                style = previewLabelTextStyle(),
                color = fg.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaActionButton(MediaIconPaths.PREV, fg, null) { onAction?.invoke("prev") }
            val playing = media?.playing == true
            MediaActionButton(
                if (playing) MediaIconPaths.PAUSE else MediaIconPaths.PLAY,
                if (playing) onAccent else fg,
                if (playing) accent else null,
            ) { onAction?.invoke(if (playing) "pause" else "play") }
            MediaActionButton(MediaIconPaths.NEXT, fg, null) { onAction?.invoke("next") }
        }
    }
}

@Composable
private fun MediaActionButton(
    iconData: String,
    tint: Color,
    bg: Color?,
    onClick: () -> Unit,
) {
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .then(if (bg != null) Modifier.background(bg) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val path = sliderIconPath(iconData)
            val s = size.width / 24f
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                native.scale(s, s)
                paint.color = tint.toArgb()
                native.drawPath(path, paint)
                native.restore()
            }
        }
    }
}

/** 系统状态栏图标的轻量快照：slot 顺序与可见性完全跟随系统 statusbar，图标优先用用户 overlay。 */
data class QSStyleStatusIcon(
    val slot: String,
    val kind: String = "icon",
    /** 信号强度 0..4 / 电量 0..100。 */
    val level: Int = 0,
    val charging: Boolean = false,
    /** 移动网络类型（LTE / 5G / H+ / E / 3G / 2G），仅 mobile 图标填充。 */
    val networkType: String = "",
    /** overlay 未覆盖该 slot 时回落到系统原图标。 */
    val fallback: android.graphics.drawable.Drawable? = null,
)

private const val QS_OVERLAY_PKG = "com.android.systemui.overlay"

/** 系统 slot/类型 → overlay 图标资源名；返回 null 表示回落到系统原 Drawable。 */
private fun overlayIconName(item: QSStyleStatusIcon): String? {
    val s = item.slot.lowercase()
    return when (item.kind) {
        "mobile" -> "stat_signal_signal_lte_single_${item.level.coerceIn(0, 4)}_os17"
        "wifi" -> "stat_signal_wifi_signal_${item.level.coerceIn(0, 4)}_os17"
        "battery" -> "stat_battery_horizontal_frame"
        else -> when {
            s.contains("alarm") -> "stat_sys_alarm"
            s.contains("bluetooth") -> "stat_sys_data_bluetooth"
            s.contains("location") -> "stat_sys_location"
            s.contains("dnd") || s.contains("zen") -> "stat_sys_dnd"
            s.contains("airplane") -> "stat_sys_airplane_mode"
            s.contains("vpn") -> "stat_sys_vpn_ic"
            s.contains("nfc") -> "stat_sys_nfc"
            s.contains("data_saver") -> "stat_sys_data_saver"
            s.contains("headset") -> "stat_sys_headset"
            s.contains("sos") -> "stat_sys_sos"
            s.contains("vibrate") -> "stat_sys_ringer_vibrate"
            s.contains("silent") || s.contains("mute") || s.contains("volume") -> "stat_sys_ringer_silent"
            s.contains("performance") -> "stat_sys_high_performance"
            else -> null
        }
    }
}

private fun overlayDrawable(
    res: android.content.res.Resources?,
    name: String,
): android.graphics.drawable.Drawable? {
    if (res == null) return null
    val id = runCatching { res.getIdentifier(name, "drawable", QS_OVERLAY_PKG) }.getOrDefault(0)
    if (id == 0) return null
    val d = runCatching { res.getDrawable(id) }.getOrNull() ?: return null
    return runCatching { d.constantState?.newDrawable()?.mutate() ?: d.mutate() }.getOrDefault(d)
}

/**
 * 复用模块自带 Google Sans Flex 可变字体，以 ROND=100 圆润轴渲染 LTE 信号类型。
 * 与 PixelClockView.loadTypeface 同源加载方式（createPackageContext + Builder 轴参数）。
 */
private fun loadGoogleSansRounded(context: android.content.Context): android.graphics.Typeface =
    runCatching {
        val nevisCtx = context.createPackageContext("com.Nevkythera.OnyxUIEnhance.Nevis", 2)
        val tf = android.graphics.Typeface.Builder(
            nevisCtx.assets,
            "fonts/GoogleSansFlex-VariableFont_GRAD,ROND,opsz,slnt,wdth,wght.ttf",
        ).setFontVariationSettings(
            "'wght' 700, 'wdth' 100, 'ROND' 100, 'GRAD' 0, 'opsz' 14, 'slnt' 0",
        ).build()
        if (tf == android.graphics.Typeface.DEFAULT) android.graphics.Typeface.DEFAULT_BOLD else tf
    }.getOrDefault(android.graphics.Typeface.DEFAULT_BOLD)

/**
 * 自绘状态栏：由宿主挂在滚动容器之外的顶部固定层，右边缘与最右侧小磁贴对齐。
 * 内容顺序/可见性来自系统 StatusIconContainer，图标优先取 overlay_icons.apk 中的资源；
 * 电池恒定排在最右，信号图标右侧显示系统网络类型（LTE 用模块圆润字体）。
 */
@Composable
internal fun QSStyleStatusBar(
    statusIcons: State<List<QSStyleStatusIcon>>?,
    overlayRes: android.content.res.Resources?,
    tint: Color,
    align: String = NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT,
    offsetPercent: Int = 0,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val raw = statusIcons?.value ?: return
    if (raw.isEmpty()) return
    // 电池恒定排在最右，其余保持系统 StatusIconContainer 顺序
    val items = remember(raw) {
        raw.filter { it.kind != "battery" } + raw.filter { it.kind == "battery" }
    }
    val tintArgb = tint.toArgb()
    val context = LocalContext.current
    val roundedFamily = remember(context) { FontFamily(loadGoogleSansRounded(context)) }
    // 与图标 Canvas 的 16.dp 高度严格对齐：行高 = 16dp，字号约为行高的 82%
    val iconLineHeight = with(LocalDensity.current) { (16.dp.value / fontScale).sp }
    // 预先一次性解析全部 Drawable，避免循环内 remember 随图标数量变化错位
    // stat_battery_horizontal_frame.png 只是 1x1 占位图，真正外框是 percent_out_bg
    val batteryDrawables = remember(overlayRes) {
        Triple(
            overlayDrawable(overlayRes, "stat_battery_horizontal_percent_out_bg")
                ?: overlayDrawable(overlayRes, "stat_battery_horizontal_bg"),
            overlayDrawable(overlayRes, "stat_battery_horizontal_percent_out_progress")
                ?: overlayDrawable(overlayRes, "stat_battery_horizontal_progress"),
            overlayDrawable(overlayRes, "stat_charge_normal"),
        )
    }
    val resolved = remember(items, overlayRes) {
        items.map { item ->
            val drw = if (item.kind == "battery") null else {
                val name = overlayIconName(item)
                val d = if (name != null) overlayDrawable(overlayRes, name) else null
                d ?: item.fallback?.let {
                    runCatching { it.constantState?.newDrawable()?.mutate() ?: it.mutate() }.getOrDefault(it)
                }
            }
            item to drw
        }
    }
    val alignMode = when (align) {
        NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> NevisConfig.QS_STATUS_BAR_ALIGN_LEFT
        NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> NevisConfig.QS_STATUS_BAR_ALIGN_CENTER
        else -> NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT
    }
    // 间隔 = 图标组到所选屏幕边的留白，按屏幕宽度比例计算：
    // 0% 贴对应边，100% 到达对侧边；居中时忽略该间隔。
    val screenWidthDp = with(LocalDensity.current) {
        context.resources.displayMetrics.widthPixels.toDp()
    }
    val offsetDp = if (alignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER) 0.dp
    else screenWidthDp * (offsetPercent.coerceIn(0, 100) / 100f)
    val arrangement = when (alignMode) {
        NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> Arrangement.Start
        NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> Arrangement.Center
        else -> Arrangement.End
    }
    val edgePadding = when (alignMode) {
        NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> Modifier.padding(start = offsetDp)
        NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT -> Modifier.padding(end = offsetDp)
        else -> Modifier
    }
    val s = scale.coerceIn(0.5f, 2f)
    // 缩放原点跟随对齐方式：居右时右边缘锚定、居左时左边缘锚定、居中时中心锚定，
    // 保证调节大小时不会破坏已设置的对齐与间隔。
    val scaleOrigin = when (alignMode) {
        NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> TransformOrigin(0f, 0.5f)
        NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> TransformOrigin(0.5f, 0.5f)
        else -> TransformOrigin(1f, 0.5f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp * s)
            .then(edgePadding),
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.graphicsLayer(
                scaleX = s,
                scaleY = s,
                transformOrigin = scaleOrigin,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        resolved.forEach { (item, drw) ->
            if (item.kind == "battery") {
                val frame = batteryDrawables.first
                val progress = batteryDrawables.second
                val charge = batteryDrawables.third
                // 直接使用 overlay 的水平电池外框 + level 裁剪进度 + 充电闪电，
                // 不再叠加自定义圆角边框（外框和正极已由 percent_out_bg 矢量图提供）
                Box(
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .size(28.dp, 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (frame != null) {
                        Canvas(Modifier.matchParentSize()) {
                            frame.setColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
                            frame.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                            drawIntoCanvas { c -> frame.draw(c.nativeCanvas) }
                        }
                    }
                    if (progress != null) {
                        Canvas(Modifier.matchParentSize()) {
                            progress.level = item.level.coerceIn(0, 100) * 100
                            progress.setColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
                            progress.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                            drawIntoCanvas { c -> progress.draw(c.nativeCanvas) }
                        }
                    }
                    if (item.charging && charge != null) {
                        Canvas(Modifier.matchParentSize()) {
                            charge.setColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
                            // 闪电原始尺寸 10×16dp，保持比例居中，不拉伸到电池宽度
                            val cw = (10.dp.toPx()).toInt()
                            val ch = (16.dp.toPx()).toInt()
                            val left = ((size.width - cw) / 2f).toInt()
                            charge.setBounds(left, 0, left + cw, ch)
                            drawIntoCanvas { c -> charge.draw(c.nativeCanvas) }
                        }
                    }
                }
            } else {
                if (drw != null) {
                    Canvas(
                        modifier = Modifier
                            .padding(end = 2.dp)
                            .size(17.dp, 16.dp),
                    ) {
                        drw.setColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
                        drw.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                        drawIntoCanvas { c -> drw.draw(c.nativeCanvas) }
                    }
                }
                // 信号图标右侧显示系统网络类型；LTE 用模块自带 Google Sans Rounded 渲染
                if (item.kind == "mobile" && item.networkType.isNotBlank()) {
                    Text(
                        text = item.networkType,
                        color = tint,
                        fontSize = iconLineHeight * 0.82f,
                        lineHeight = iconLineHeight,
                        fontWeight = if (item.networkType == "LTE") FontWeight.Bold else FontWeight.Medium,
                        fontFamily = if (item.networkType == "LTE") roundedFamily else null,
                        maxLines = 1,
                        modifier = Modifier.padding(end = 2.dp),
                    )
                }
            }
        }
        }
    }
}

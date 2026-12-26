package com.Nevkythera.OnyxUIEnhance.Nevis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import android.animation.ValueAnimator
import android.graphics.PorterDuff
import android.view.Choreographer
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
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.AnimPreviewColors
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.animPreviewColors
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.previewBlockTextStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.previewLabelTextStyle
import kotlinx.coroutines.CoroutineScope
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
    /** 编辑态「完成」按钮文案（控制中心内编辑态与设置页共用）。 */
    val doneLabel: String = "完成",
    /** 编辑态「恢复默认布局」按钮文案。 */
    val resetLabel: String = "恢复默认布局",
    /** 恢复默认布局二次确认弹窗文案。 */
    val resetConfirmTitle: String = "恢复默认布局？",
    val resetConfirmMessage: String = "将清除当前磁贴顺序，恢复默认 QS 磁贴排列",
    val cancelLabel: String = "取消",
    val confirmLabel: String = "确定",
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
    /** 亮度/音量未激活轨 & 未开启色块磁贴同款背景：50% 淡染色莫奈色（secondaryContainer × 中性色）。 */
    val sliderTrack: Color = outline,
)

/** 页内预览主题色 → 宿主 QS 编辑态配色，候选区/工具栏与设置页同源。 */
private fun AnimPreviewColors.toQSStyleColors(): QSStyleColors = QSStyleColors(
    container = container,
    primary = primary,
    onPrimary = onPrimary,
    secondary = secondary,
    onSecondary = onSecondary,
    outline = outline,
    iconTint = iconTint,
    sliderTrack = outline,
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
        doneLabel = stringResource(R.string.hyperos_qs_done),
        resetLabel = stringResource(R.string.hyperos_qs_reset),
        resetConfirmTitle = if (zh) "恢复默认布局？" else "Reset layout?",
        resetConfirmMessage = if (zh) "将清除当前磁贴顺序，恢复默认 QS 磁贴排列"
        else "This will clear the current tile order and restore the default QS layout",
        cancelLabel = if (zh) "取消" else "Cancel",
        confirmLabel = if (zh) "确定" else "OK",
        tileLabels = labels,
        tileIcons = icons,
        extraTileIds = extra,
        availableTileIds = synced.map { it.spec }.distinct(),
    )
}

/** 4 列网格；进入/退出动画统一为整体向下位移淡入（无逐层 lag）。 */
private const val HYPEROS_QS_COLUMNS = 4
/** 磁贴最大跨度（长×宽，行×列），最高 3×3。 */
private const val QS_TILE_MAX_SPAN = 3

/** 带跨行/跨列尺寸的磁贴布局条目；1×1 序列化时省略后缀，兼容旧布局字符串。 */
private data class QsTileEntry(val spec: String, val rows: Int = 1, val cols: Int = 1)

/** 编辑态点击增删时，磁贴在「已加入网格 ↔ 候选区」之间飞行的补间状态。 */
private data class QsFlyCard(
    val spec: String,
    val from: androidx.compose.ui.geometry.Rect,
    val to: androidx.compose.ui.geometry.Rect,
    val progress: Animatable<Float, AnimationVector1D>,
)

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * 编辑态磁贴位置/尺寸弹簧补间：sharedElement 只在可见性切换时驱动，
 * 尺寸手柄拖拽期间同一 key 的 bounds 变化会瞬移；这里由四个 Animatable
 * 在布局阶段驱动位置与尺寸，重排/缩放全程连贯且零逐帧重组。
 */
private class QsTileBoundsMotion(initial: Rect) {
    val x = Animatable(initial.left)
    val y = Animatable(initial.top)
    val width = Animatable(initial.width)
    val height = Animatable(initial.height)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun animateTo(target: Rect, scope: CoroutineScope) {
        scope.launch {
            val spec = MotionScheme.expressive().fastSpatialSpec<Float>()
            launch { x.animateTo(target.left, spec) }
            launch { y.animateTo(target.top, spec) }
            launch { width.animateTo(target.width, spec) }
            launch { height.animateTo(target.height, spec) }
        }
    }

    fun snapTo(target: Rect, scope: CoroutineScope) {
        scope.launch {
            x.snapTo(target.left)
            y.snapTo(target.top)
            width.snapTo(target.width)
            height.snapTo(target.height)
        }
    }
}

/** 在布局阶段读取补间进度，替代固定 offset + size 的瞬移定位。 */
private fun Modifier.qsAnimatedBounds(motion: QsTileBoundsMotion): Modifier =
    layout { measurable, _ ->
        val w = motion.width.value.roundToInt().coerceAtLeast(1)
        val h = motion.height.value.roundToInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) {
            placeable.place(motion.x.value.roundToInt(), motion.y.value.roundToInt())
        }
    }

private fun parseTileEntries(layout: String): List<QsTileEntry> {
    val parsed = layout.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { raw ->
            val spec = raw.substringBefore(":").trim()
            if (spec.isEmpty()) return@mapNotNull null
            val suffix = raw.substringAfter(":", "").trim()
            val parts = suffix.split("x", "X")
            val rows = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(1, QS_TILE_MAX_SPAN) ?: 1
            val cols = parts.getOrNull(1)?.toIntOrNull()
                ?.coerceIn(1, minOf(QS_TILE_MAX_SPAN, HYPEROS_QS_COLUMNS)) ?: 1
            // 内置 2×2 功能卡（亮度/音量、媒体）尺寸固定，不随后缀变形
            if (spec in NevisConfig.QS_SPECIAL_SPECS) QsTileEntry(spec, 2, 2)
            else QsTileEntry(spec, rows, cols)
        }
        .distinctBy { it.spec }
    // 兼容旧布局字符串：缺失的内置 2×2 功能卡自动补齐到顶部
    val specials = listOf(
        QsTileEntry(NevisConfig.QS_SPECIAL_SLIDER, 2, 2),
        QsTileEntry(NevisConfig.QS_SPECIAL_MEDIA, 2, 2),
    ).filterNot { s -> parsed.any { it.spec == s.spec } }
    return specials + parsed
}

private fun formatTileEntries(entries: List<QsTileEntry>): String = entries.joinToString(",") { e ->
    if (e.rows == 1 && e.cols == 1) e.spec else "${e.spec}:${e.rows}x${e.cols}"
}

private data class PlacedTile(val entry: QsTileEntry, val row: Int, val col: Int)

/**
 * 4 列网格自动排版：按布局顺序依次寻找第一个可容纳 rows×cols 的连续空位（允许回填前方空洞），
 * 与桌面图标网格一致；跨行/跨列磁贴不会覆盖已占用格位。
 */
private fun placeTiles(entries: List<QsTileEntry>): List<PlacedTile> {
    val occupied = HashSet<Int>()
    val placed = ArrayList<PlacedTile>(entries.size)
    for (entry in entries) {
        val rows = entry.rows.coerceIn(1, QS_TILE_MAX_SPAN)
        val cols = entry.cols.coerceIn(1, minOf(QS_TILE_MAX_SPAN, HYPEROS_QS_COLUMNS))
        var row = 0
        while (true) {
            val col = (0..(HYPEROS_QS_COLUMNS - cols)).firstOrNull { c ->
                (0 until rows).all { dr ->
                    (0 until cols).all { dc -> (row + dr) * HYPEROS_QS_COLUMNS + (c + dc) !in occupied }
                }
            }
            if (col != null) {
                for (dr in 0 until rows) {
                    for (dc in 0 until cols) occupied.add((row + dr) * HYPEROS_QS_COLUMNS + (col + dc))
                }
                placed.add(PlacedTile(entry.copy(rows = rows, cols = cols), row, col))
                break
            }
            row++
        }
    }
    return placed
}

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
    val m3eTileIcons by config.m3eQsTileIcon
    val tilePressEffect by config.hyperosQsTilePressEffect
    val tileCornerInactive by config.hyperosQsTileCornerInactive
    val tileCornerActive by config.hyperosQsTileCornerActive
    val shadeAnimType by config.shadeCollapseAnimType
    val statusBarAlign by config.hyperosQsStatusBarAlign
    val statusBarOffset by config.hyperosQsStatusBarOffset
    val statusBarScale by config.hyperosQsStatusBarScale
    val statusBarBatteryPercent by config.hyperosQsStatusBarBatteryPercent
    val statusBarBatteryStyle by config.hyperosQsStatusBarBatteryStyle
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

            // ===== QS 磁贴按压效果：dropdownmenu 选择，默认 Amalor 连通宽度按压（不含圆角按压变化）=====
            SplicedColumnGroup(
                title = stringResource(R.string.hyperos_qs_tile_press_effect),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_HYPEROS_QS_TILE_PRESS_EFFECT) {
                    val pressOptions = listOf(
                        stringResource(R.string.hyperos_qs_tile_press_amalor),
                        stringResource(R.string.hyperos_qs_tile_press_none),
                    )
                    ChoiceWidget(
                        title = stringResource(R.string.hyperos_qs_tile_press_effect),
                        description = stringResource(R.string.hyperos_qs_tile_press_effect_desc),
                        options = pressOptions,
                        selectedIndex = if (tilePressEffect == NevisConfig.QS_TILE_PRESS_NONE) 1 else 0,
                        onSelect = { idx ->
                            config.setHyperosQsTilePressEffect(
                                if (idx == 1) NevisConfig.QS_TILE_PRESS_NONE
                                else NevisConfig.QS_TILE_PRESS_AMALOR
                            )
                        },
                        reserveLeadingSlot = false,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ===== QS 磁贴圆角自定义：未启用 / 已启用各一个 0%~100% 入口（G2 连续圆角）=====
            SplicedColumnGroup(
                title = stringResource(R.string.hyperos_qs_tile_corner),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_HYPEROS_QS_TILE_CORNER_INACTIVE) {
                    SliderWidget(
                        title = stringResource(R.string.hyperos_qs_tile_corner_inactive),
                        description = stringResource(R.string.hyperos_qs_tile_corner_inactive_desc),
                        value = tileCornerInactive.toFloat(),
                        onValueChange = { config.setHyperosQsTileCornerInactive(it.toInt()) },
                        valueRange = 0f..100f,
                        valueText = "$tileCornerInactive%",
                    )
                }
                entry(NevisConfig.KEY_HYPEROS_QS_TILE_CORNER_ACTIVE) {
                    SliderWidget(
                        title = stringResource(R.string.hyperos_qs_tile_corner_active),
                        description = stringResource(R.string.hyperos_qs_tile_corner_active_desc),
                        value = tileCornerActive.toFloat(),
                        onValueChange = { config.setHyperosQsTileCornerActive(it.toInt()) },
                        valueRange = 0f..100f,
                        valueText = "$tileCornerActive%",
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ===== M3E 样式 QS 磁贴图标（默认开启，使用 overlay_icons.apk 的 AVD/Lottie 图标）=====
            SplicedColumnGroup(
                title = "",
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_M3E_QS_TILE_ICON) {
                    SwitchWidget(
                        title = stringResource(R.string.m3e_qs_tile_icon),
                        description = stringResource(R.string.m3e_qs_tile_icon_desc),
                        reserveIconSpace = false,
                        checked = m3eTileIcons,
                        onCheckedChange = config::setM3eQsTileIcon,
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
                                m3eTileIcons = m3eTileIcons,
                                tilePressEffect = tilePressEffect,
                                cornerInactivePercent = tileCornerInactive,
                                cornerActivePercent = tileCornerActive,
                                overlayResources = remember(appCtx) { loadOverlayIcons(appCtx) },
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
                        entry(NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_BATTERY_STYLE) {
                            val styleOptions = listOf(
                                stringResource(R.string.hyperos_qs_battery_style_solid),
                                stringResource(R.string.hyperos_qs_battery_style_outline),
                            )
                            ChoiceWidget(
                                title = stringResource(R.string.hyperos_qs_status_bar_battery_style),
                                description = stringResource(R.string.hyperos_qs_status_bar_battery_style_desc),
                                options = styleOptions,
                                selectedIndex = if (statusBarBatteryStyle == NevisConfig.QS_BATTERY_STYLE_OUTLINE) 1 else 0,
                                onSelect = { idx ->
                                    val style = if (idx == 1) {
                                        NevisConfig.QS_BATTERY_STYLE_OUTLINE
                                    } else NevisConfig.QS_BATTERY_STYLE_SOLID
                                    config.setHyperosQsStatusBarBatteryStyle(style)
                                    // 旧版描边样式不支持电池内百分比，自动切到右侧，避免配置与 UI 不一致
                                    if (style == NevisConfig.QS_BATTERY_STYLE_OUTLINE &&
                                        statusBarBatteryPercent == NevisConfig.QS_BATTERY_PERCENT_INSIDE
                                    ) {
                                        config.setHyperosQsStatusBarBatteryPercent(
                                            NevisConfig.QS_BATTERY_PERCENT_OUTSIDE,
                                        )
                                    }
                                },
                                reserveLeadingSlot = false,
                            )
                        }
                        entry(NevisConfig.KEY_HYPEROS_QS_STATUS_BAR_BATTERY_PERCENT) {
                            val isOutline = statusBarBatteryStyle == NevisConfig.QS_BATTERY_STYLE_OUTLINE
                            val percentOptions = buildList {
                                add(stringResource(R.string.hyperos_qs_battery_percent_hidden))
                                if (!isOutline) add(stringResource(R.string.hyperos_qs_battery_percent_inside))
                                add(stringResource(R.string.hyperos_qs_battery_percent_outside))
                            }
                            ChoiceWidget(
                                title = stringResource(R.string.hyperos_qs_status_bar_battery_percent),
                                description = stringResource(R.string.hyperos_qs_status_bar_battery_percent_desc),
                                options = percentOptions,
                                selectedIndex = when (statusBarBatteryPercent) {
                                    NevisConfig.QS_BATTERY_PERCENT_HIDDEN -> 0
                                    NevisConfig.QS_BATTERY_PERCENT_OUTSIDE -> percentOptions.lastIndex
                                    else -> if (isOutline) percentOptions.lastIndex else 1
                                },
                                onSelect = { idx ->
                                    config.setHyperosQsStatusBarBatteryPercent(
                                        when {
                                            idx == 0 -> NevisConfig.QS_BATTERY_PERCENT_HIDDEN
                                            idx == percentOptions.lastIndex -> NevisConfig.QS_BATTERY_PERCENT_OUTSIDE
                                            else -> NevisConfig.QS_BATTERY_PERCENT_INSIDE
                                        }
                                    )
                                },
                                reserveLeadingSlot = false,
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
 * 每层位移/缩放独立套用 [EXPAND_INTERPOLATOR]（快→慢），不透明度按进度线性渐变。
 * 收起：保持原有快速收敛链路（[COLLAPSE_INTERPOLATOR] + [LAYER_STAGGER_MS] / [LAYER_DURATION_MS]），
 * 与展开参数解耦，收起观感已确认，不随展开调整。
 *
 * 注：`revealState` 是动画自身的时间进度，不是系统 shade 进度 p；
 * p 只用于触发状态机判定方向，不参与逐层绘制。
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
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QSStylePanel(
    layout: String,
    onLayoutChange: (String) -> Unit,
    strings: QSStyleStrings,
    editing: Boolean = false,
    /** 宿主模式：长按空白处 / 状态栏占位切换编辑态的回调；null 表示页内预览（由设置页开关控制）。 */
    onEditingChange: ((Boolean) -> Unit)? = null,
    /** 宿主模式：编辑态「恢复默认布局」回调。 */
    onResetLayout: (() -> Unit)? = null,
    /** 宿主模式：磁贴拖拽重排开始/结束，供 View 层暂停滚动拦截。 */
    onDragActiveChange: ((Boolean) -> Unit)? = null,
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
    /** M3E 样式 QS 磁贴图标（默认开启，仅作用于自绘 NevisQS 面板）。 */
    m3eTileIcons: Boolean = true,
    /** QS 磁贴按压效果：amalor=Amalor 连通宽度按压（默认），none=关闭。 */
    tilePressEffect: String = NevisConfig.QS_TILE_PRESS_AMALOR,
    /** QS 磁贴未启用态圆角百分比（0~100，G2 连续圆角）。 */
    cornerInactivePercent: Int = NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
    /** QS 磁贴启用态圆角百分比（0~100，G2 连续圆角）。 */
    cornerActivePercent: Int = NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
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
    /** 兼容保留：拉出/收起现已统一到同一线性时间轴与同一逐层映射，不再按方向分叉。 */
    revealExpanding: State<Boolean>? = null,
) {
    // 候选严格以 SystemUI 动态同步的真实入口为准；仅 App 内预览模式（无宿主同步）才用静态默认布局。
    val allowedIds = remember(strings, colors) {
        strings.availableTileIds.ifEmpty {
            if (colors == null) HYPEROS_QS_TILE_BY_ID.keys.toList() else emptyList()
        }
    }
    val tileEntries = remember(layout, allowedIds, colors) {
        val parsed = parseTileEntries(layout)
        // 宿主模式编辑操作严格按 layout 顺序（与 tileStates 展示一致），
        // 不因候选尚未探测完成而丢失 layout 中的项，避免拖拽 index 与实际网格错位。
        if (colors != null) parsed else parsed.filter { it.spec in allowedIds }
    }
    val tileIds = remember(tileEntries) { tileEntries.map { it.spec } }
    val currentTileEntries by rememberUpdatedState(tileEntries)
    val currentTileIds by rememberUpdatedState(tileIds)
    val currentOnLayoutChange by rememberUpdatedState(onLayoutChange)

    val pc = if (colors == null) animPreviewColors() else null
    // 预览模式亮度 State：与宿主模式统一走 State<Float>，让滑块在 Canvas 绘制阶段读值，
    // 拖动时只重绘 Canvas，不触发整棵 QS 面板重组。
    val brightnessLocal = remember { mutableFloatStateOf(0.62f) }
    val volumeLocal = remember { mutableFloatStateOf(0.5f) }
    var brightness by brightnessLocal
    val scope = rememberCoroutineScope()
    var draggingId by remember { mutableStateOf<String?>(null) }
    /** 桌面式拖拽：被拖磁贴相对手指的实时位移与放大；松手后弹簧归位，不触发逐帧重组。 */
    val dragTranslation = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    /** 松手后的归位动画进行中：保留被拖磁贴的抬升图层直到位移收敛。 */
    var settleSpec by remember { mutableStateOf<String?>(null) }
    val dragScale by animateFloatAsState(
        targetValue = if (draggingId != null || settleSpec != null) 1.18f else 1f,
        animationSpec = MotionScheme.expressive().fastSpatialSpec<Float>(),
        label = "qs_tile_drag_scale",
    )
    /** 编辑态长按原地松手后进入「尺寸调整待命」的磁贴：边框高亮 + 右下角伸长手柄。 */
    var selectedSpec by remember { mutableStateOf<String?>(null) }
    /** 恢复默认布局二次确认弹窗显示态。 */
    var showResetConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(editing) {
        if (!editing) {
            showResetConfirm = false
            selectedSpec = null
            draggingId = null
            settleSpec = null
            scope.launch { dragTranslation.snapTo(Offset.Zero) }
        }
    }
    var localActiveIds by remember {
        mutableStateOf(HYPEROS_QS_TILE_CATALOG.filter { it.defaultOn }.map { it.id }.toSet())
    }
    val progress = remember { Animatable(1f) }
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
            // 编辑态关闭逐层 reveal 动画，不读 tileCenters；
            // 此时跳过每帧 boundsInRoot() 遍历与 stateMap 写入，避免拖慢共享元素整理动画。
            if (!editing) {
                val c = coords.boundsInRoot().center
                if (tileCenters[key] != c) tileCenters[key] = c
            }
        }
    // 逐层时间轴需要最大层号（layer 0 = 亮度条/媒体，layer 1..N = 磁贴行），
    // 让展开的 stagger + 单层时长精确铺满 EXPAND_MS，不浪费 ease-out 慢尾段。
    // 磁贴图标按磁贴实际边长比例缩放：4 列网格、12dp 左右内边距、8dp 列间距，
    // 竖屏（≈393dp）得 28dp 与原值一致；横屏屏宽更大，磁贴同步变大，图标放大到上限 48dp，
    // 不再因写死 28dp 而在横屏显得过小。
    val tileIconSize = run {
        val widthDp = LocalContext.current.resources.configuration.screenWidthDp
        ((widthDp - 48f) / HYPEROS_QS_COLUMNS * 0.33f).dp.coerceIn(28.dp, 48.dp)
    }
    val sourceCount = tiles?.size ?: tileIds.count { it !in NevisConfig.QS_SPECIAL_SPECS }
    val maxLayer = (sourceCount + HYPEROS_QS_COLUMNS - 1) / HYPEROS_QS_COLUMNS + 1
    val expandStagger = minOf(
        HyperOsShadeAnim.EXPAND_STAGGER_MS,
        HyperOsShadeAnim.EXPAND_MS * 0.35f / maxLayer.coerceAtLeast(1),
    )
    val expandLayerDuration = (HyperOsShadeAnim.EXPAND_MS - maxLayer * expandStagger)
        .coerceAtLeast(1f)
    // 只有逐层动画真正在播（0 < r < 1）时才挂 graphicsLayer：
    // 默认 type（null）与动画端点（0f/1f）完全不挂层，避免 18+ 个空/静止 RenderNode
    // 常驻参与 shade 0→1 的逐帧合成。derivedStateOf 只在布尔结果翻转时重组，不随帧重组。
    val useRevealLayers by remember(revealState) {
        derivedStateOf { revealState?.value?.let { it > 0f && it < 1f } == true }
    }
    val revealTile: (String, Int) -> Modifier = { key, layer ->
        val state = revealState
        // 编辑态关闭逐层动画偏移，保证拖拽落点与磁贴实际位置一致
        if (editing || state == null || !useRevealLayers) Modifier else Modifier.graphicsLayer {
            // 显式关闭图层裁剪，避免缩放/位移过程中磁贴圆角与图标被自身图层边界切掉
            clip = false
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
                // 收起：独立 ValueAnimator 沿 COLLAPSE_INTERPOLATOR 从 from→0，
                // rs 即剩余归一化时间，按 COLLAPSE_MS 映射到原逐层 stagger/duration 时间轴
                val local = (
                    (rs * HyperOsShadeAnim.COLLAPSE_MS - layer * HyperOsShadeAnim.LAYER_STAGGER_MS) /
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
    // SharedTransitionLayout 提供编辑态「已加入 ↔ 候选」跨区域共享元素位移，
    // 同时驱动面板其余磁贴的整理补位动画；非编辑态不挂 sharedElement，零额外开销。
    SharedTransitionLayout {
        // 点击增删的跨区域连贯位移动画：sharedElement 只在 AnimatedVisibility
        // 自身可见性切换时驱动，编辑态「已加入 ↔ 候选」内容增删不会触发；
        // 这里用独立的补间飞行卡片显式完成从起点矩形到终点矩形的平滑过渡。
        var flyCard by remember { mutableStateOf<QsFlyCard?>(null) }
        var pendingFly by remember { mutableStateOf<Pair<String, Rect>?>(null) }
        var flyLayerOrigin by remember { mutableStateOf(Offset.Zero) }
        val tileRects = remember { mutableStateMapOf<String, Rect>() }
        val candidateRects = remember { mutableStateMapOf<String, Rect>() }
        fun armFly(spec: String, from: Rect) {
            if (from.width <= 0f || from.height <= 0f) return
            pendingFly = spec to from
            scope.launch {
                delay(700)
                if (pendingFly?.first == spec) pendingFly = null
            }
        }
        fun startFlyTo(spec: String, to: Rect) {
            val p = pendingFly ?: return
            if (p.first != spec) return
            pendingFly = null
            scope.launch {
                val anim = Animatable(0f)
                flyCard = QsFlyCard(spec, p.second, to, anim)
                anim.animateTo(1f, MotionScheme.expressive().fastSpatialSpec<Float>())
                flyCard = null
            }
        }
        // 目标容器完成布局后（新磁贴出现在网格 / 候选区），立即启动跨容器补间飞行
        LaunchedEffect(
            pendingFly?.first,
            pendingFly?.first?.let { tileRects[it] },
            pendingFly?.first?.let { candidateRects[it] },
        ) {
            val p = pendingFly ?: return@LaunchedEffect
            val dest = if (p.first in currentTileIds) tileRects[p.first] else candidateRects[p.first]
            if (dest != null && dest.width > 0f && dest.height > 0f) startFlyTo(p.first, dest)
        }
        AnimatedVisibility(
            visible = true,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
        ) {
            // RowScope / key 等内层 receiver 会遮蔽 AnimatedVisibilityScope，
            // 先捕获共享元素所需的动画作用域。
            val avScope: AnimatedVisibilityScope = this
    Box(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { flyLayerOrigin = it.positionInRoot() }
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(cardShape)
            .background(bgColor)
            .then(hostMotion)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            // 宿主编辑态入口：长按面板空白处（未被磁贴/滑块消费的 down）切换编辑态。
            // detectTapGestures 默认 requireUnconsumed=true，子控件消费 down 时不会误触发。
            .pointerInput(editing, onEditingChange) {
                val cb = onEditingChange ?: return@pointerInput
                detectTapGestures(onLongPress = { cb(!editing) })
            }
            .onGloballyPositioned {
                if (panelOrigin != it.positionInRoot()) panelOrigin = it.positionInRoot()
                val w = it.size.width.toFloat()
                if (panelWidthPx != w) panelWidthPx = w
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 控制中心内编辑态工具栏：完成 / 恢复默认布局（平滑展开/收起，驱动滚动容器内容过渡）
        AnimatedVisibility(
            visible = editing && onEditingChange != null,
            enter = expandVertically(animationSpec = MotionScheme.expressive().fastSpatialSpec<IntSize>()) +
                fadeIn(tween(160)),
            exit = shrinkVertically(animationSpec = MotionScheme.expressive().fastSpatialSpec<IntSize>()) +
                fadeOut(tween(140)),
        ) {
            if (onEditingChange != null) {
                val ep = colors ?: pc!!.toQSStyleColors()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ep.primary)
                            .clickable { onEditingChange.invoke(false) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(strings.doneLabel, color = ep.onPrimary, style = previewLabelTextStyle())
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ep.secondary)
                            .clickable { showResetConfirm = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(strings.resetLabel, color = ep.onSecondary, style = previewLabelTextStyle())
                    }
                }
            }
        }
        // 恢复默认布局二次确认：紧贴工具栏展示，无需滚动即可见；
        // 面板内模态卡片，不依赖系统 Dialog 窗口（SystemUI 宿主安全）。
        AnimatedVisibility(
            visible = showResetConfirm,
            enter = expandVertically(animationSpec = MotionScheme.expressive().fastSpatialSpec<IntSize>()) +
                fadeIn(tween(160)),
            exit = shrinkVertically(animationSpec = MotionScheme.expressive().fastSpatialSpec<IntSize>()) +
                fadeOut(tween(120)),
        ) {
            val ep = colors ?: pc!!.toQSStyleColors()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ep.secondary)
                    .border(1.dp, ep.outline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        strings.resetConfirmTitle,
                        color = ep.iconTint,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        strings.resetConfirmMessage,
                        color = ep.iconTint,
                        style = previewLabelTextStyle(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ep.outline.copy(alpha = 0.35f))
                                .clickable { showResetConfirm = false }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(strings.cancelLabel, color = ep.iconTint, style = previewLabelTextStyle())
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ep.primary)
                                .clickable {
                                    showResetConfirm = false
                                    if (onResetLayout != null) {
                                        onResetLayout.invoke()
                                    } else {
                                        currentOnLayoutChange(NevisConfig.DEFAULT_HYPEROS_QS_TILE_LAYOUT)
                                    }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(strings.confirmLabel, color = ep.onPrimary, style = previewLabelTextStyle())
                        }
                    }
                }
            }
        }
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

        // 4 列网格：亮度+音量双竖条与媒体播放器均为 2×2 内置卡，与普通磁贴一同参与
        // placeTiles 排版、长按拖拽重排与共享元素整理动画；原地松手则选中并伸出右下角尺寸手柄。
        val placed = remember(tileEntries) { placeTiles(tileEntries) }
        val gridRowCount = (placed.maxOfOrNull { it.row + it.entry.rows } ?: 1).coerceAtLeast(1)
        val currentPlaced by rememberUpdatedState(placed)
        val currentEntries by rememberUpdatedState(tileEntries)
        Column(modifier = Modifier.fillMaxWidth()) {
            // Amalor 连通宽度按压：仅 1×1 磁贴启用，多尺寸磁贴避免横向挤压变形。
            val pressEnabled = tilePressEffect == NevisConfig.QS_TILE_PRESS_AMALOR
            val densityPx = LocalDensity.current.density
            val rowPress = remember { mutableStateMapOf<Int, QsTilePressRow>() }
            DisposableEffect(pressEnabled) {
                if (!pressEnabled) {
                    rowPress.values.forEach { it.dispose() }
                    rowPress.clear()
                }
                onDispose { rowPress.values.forEach { it.dispose() } }
            }
            val spacing = 8.dp
            val editPalette = colors ?: pc!!.toQSStyleColors()
            val gridTouchSlop = android.view.ViewConfiguration.get(LocalContext.current)
                .scaledTouchSlop.toFloat()
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cell = (maxWidth - spacing * (HYPEROS_QS_COLUMNS - 1)) / HYPEROS_QS_COLUMNS
                val step = cell + spacing
                val gridHeight = cell * gridRowCount + spacing * (gridRowCount - 1)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gridHeight)
                        // 编辑态网格唯一触摸仲裁：长按重排 / 尺寸手柄 / 点击增删 / 交还滚动
                        // 全部在同一 pointerInput 内完成，杜绝父子 pointerInput 互抢与
                        // ScrollView touchSlop 拦截先于 setEditingDrag(true) 的问题。
                        .pointerInput(editing) {
                            if (!editing) return@pointerInput
                            val touchSlop = gridTouchSlop
                            val longPressMs = 220L
                            awaitPointerEventScope {
                                while (true) {
                                    val initial = awaitPointerEvent(
                                        androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                    )
                                    if (initial.type != PointerEventType.Press) continue
                                    val down = initial.changes.firstOrNull { it.pressed } ?: continue
                                    // 在 Initial pass 消费 DOWN，阻止外层「长按空白处切换编辑态」
                                    // 误触发；网格内子项编辑态已交出触摸，候选区在网格之外不受影响。
                                    down.consume()
                                    val downPos = down.position
                                    val spacingPx = spacing.toPx()
                                    val stepPx = cell.toPx() + spacingPx
                                    val cellPx = stepPx - spacingPx
                                    val handlePx = 22.dp.toPx()
                                    fun centerOf(spec: String?): Offset {
                                        val hit = currentPlaced.firstOrNull { it.entry.spec == spec }
                                            ?: return Offset.Zero
                                        val w = hit.entry.cols * cellPx + spacingPx * (hit.entry.cols - 1)
                                        val h = hit.entry.rows * cellPx + spacingPx * (hit.entry.rows - 1)
                                        return Offset(hit.col * stepPx + w / 2f, hit.row * stepPx + h / 2f)
                                    }
                                    fun resizeHit(pos: Offset): Boolean {
                                        val target = selectedSpec ?: return false
                                        val hit = currentPlaced.firstOrNull { it.entry.spec == target }
                                            ?: return false
                                        val hx = hit.col * stepPx + cellPx * hit.entry.cols +
                                            spacingPx * (hit.entry.cols - 1) - handlePx
                                        val hy = hit.row * stepPx + cellPx * hit.entry.rows +
                                            spacingPx * (hit.entry.rows - 1) - handlePx
                                        return pos.x >= hx && pos.x <= hx + handlePx * 2.5f &&
                                            pos.y >= hy && pos.y <= hy + handlePx * 2.5f
                                    }
                                    /** 命中 pos 所在格位的磁贴；多尺寸磁贴按实际占位矩形判断。 */
                                    fun specAtPos(pos: Offset): String? {
                                        if (size.width <= 0) return null
                                        return currentPlaced.firstOrNull { p ->
                                            val l = p.col * stepPx
                                            val t = p.row * stepPx
                                            val r = l + p.entry.cols * cellPx + spacingPx * (p.entry.cols - 1)
                                            val b = t + p.entry.rows * cellPx + spacingPx * (p.entry.rows - 1)
                                            pos.x >= l && pos.x <= r && pos.y >= t && pos.y <= b
                                        }?.entry?.spec
                                    }
                                    fun rectOf(spec: String?): Rect {
                                        val hit = currentPlaced.firstOrNull { it.entry.spec == spec }
                                            ?: return Rect.Zero
                                        val l = hit.col * stepPx
                                        val t = hit.row * stepPx
                                        return Rect(
                                            l, t,
                                            l + hit.entry.cols * cellPx + spacingPx * (hit.entry.cols - 1),
                                            t + hit.entry.rows * cellPx + spacingPx * (hit.entry.rows - 1),
                                        )
                                    }
                                    // 命中右下角尺寸手柄：无需长按，立即独占手势并通知 ScrollView 停止拦截
                                    var handleMode = resizeHit(downPos)
                                    // 锁定手柄拖拽起点的左上角；尺寸变化引起的重排不能挪动锚点，
                                    // 否则向上/向左缩小会被绝对坐标错位吞掉（只能放大不能缩小）。
                                    val anchorHit = if (handleMode) {
                                        currentPlaced.firstOrNull { it.entry.spec == selectedSpec }
                                    } else null
                                    val anchorCol = anchorHit?.col ?: 0
                                    val anchorRow = anchorHit?.row ?: 0
                                    var armed = handleMode
                                    var draggedSpec: String? = null
                                    var grabOffset = Offset.Zero
                                    var moved = false
                                    if (armed) onDragActiveChange?.invoke(true)
                                    var finished = false
                                    var lastKnownPos = downPos
                                    // 独立定时器触发长按：手指静止时不会再有 MOVE 事件，
                                    // 仅靠事件循环判断时间会导致长按永不触发、抬手被当成点击。
                                    val longPressJob = scope.launch {
                                        delay(longPressMs)
                                        if (finished || armed || handleMode) return@launch
                                        if ((lastKnownPos - downPos).getDistance() > touchSlop) return@launch
                                        val spec = specAtPos(downPos)
                                        if (spec != null) {
                                            armed = true
                                            draggedSpec = spec
                                            draggingId = spec
                                            // 记住手指相对磁贴中心的抓握点：浮起瞬间不跳，
                                            // 重排后仍保持抓握点不变，彻底消除长按后的偏移。
                                            grabOffset = downPos - centerOf(spec)
                                            dragTranslation.snapTo(Offset.Zero)
                                            onDragActiveChange?.invoke(true)
                                        }
                                    }
                                    try {
                                    while (!finished) {
                                        val ev = awaitPointerEvent()
                                        val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        lastKnownPos = change.position
                                        if (!change.pressed) {
                                            if (armed) {
                                                change.consume()
                                                onDragActiveChange?.invoke(false)
                                                val released = draggedSpec
                                                draggingId = null
                                                if (released != null) {
                                                    settleSpec = released
                                                    if (!handleMode) {
                                                        // 长按浮起后原地松手 → 选中并显示伸长手柄；
                                                        // 拖动松手 → 取消待命态，由共享元素弹簧完成落位。
                                                        selectedSpec = if (moved) null else released
                                                    }
                                                    scope.launch {
                                                        dragTranslation.animateTo(
                                                            Offset.Zero,
                                                            MotionScheme.expressive().fastSpatialSpec<Offset>(),
                                                        )
                                                        settleSpec = null
                                                    }
                                                }
                                            } else if ((change.position - downPos).getDistance() < touchSlop) {
                                                // 编辑态普通点击：统一处理增删 / 选中
                                                val spec = specAtPos(downPos)
                                                if (spec != null && spec !in NevisConfig.QS_SPECIAL_SPECS) {
                                                    change.consume()
                                                    if (selectedSpec != null) {
                                                        selectedSpec = if (selectedSpec == spec) null else spec
                                                    } else {
                                                        armFly(spec, rectOf(spec))
                                                        currentOnLayoutChange(
                                                            formatTileEntries(currentTileEntries.filterNot { it.spec == spec })
                                                        )
                                                    }
                                                }
                                            }
                                            finished = true
                                            break
                                        }
                                        if (!armed) {
                                            if ((change.position - downPos).getDistance() > touchSlop) {
                                                // 长按前已滑动 → 交还 ScrollView 原生滚动，不消费
                                                finished = true
                                                break
                                            }
                                            continue
                                        }
                                        change.consume()
                                        if (handleMode) {
                                            val target = selectedSpec ?: continue
                                            val originX = anchorCol * stepPx
                                            val originY = anchorRow * stepPx
                                            val maxCols = minOf(
                                                QS_TILE_MAX_SPAN,
                                                HYPEROS_QS_COLUMNS - anchorCol,
                                            )
                                            val wantCols = ((change.position.x - originX + spacingPx * 0.5f) / stepPx)
                                                .toInt().coerceIn(1, maxCols)
                                            val wantRows = ((change.position.y - originY + spacingPx * 0.5f) / stepPx)
                                                .toInt().coerceIn(1, QS_TILE_MAX_SPAN)
                                            val entries = currentEntries
                                            val idx = entries.indexOfFirst { it.spec == target }
                                            if (target !in NevisConfig.QS_SPECIAL_SPECS &&
                                                idx >= 0 &&
                                                (entries[idx].rows != wantRows || entries[idx].cols != wantCols)
                                            ) {
                                                val updated = entries.toMutableList().also {
                                                    it[idx] = it[idx].copy(rows = wantRows, cols = wantCols)
                                                }
                                                currentOnLayoutChange(formatTileEntries(updated))
                                            }
                                        } else {
                                            val id = draggedSpec ?: continue
                                            if ((change.position - downPos).getDistance() > touchSlop) moved = true
                                            // 浮起磁贴中心实时对齐手指减去抓握点，不因重排跳变
                                            val targetOffset = change.position - grabOffset - centerOf(id)
                                            scope.launch { dragTranslation.snapTo(targetOffset) }
                                            val targetSpec = specAtPos(change.position)
                                            val entries = currentEntries
                                            val from = entries.indexOfFirst { it.spec == id }
                                            val to = entries.indexOfFirst { it.spec == targetSpec }
                                            if (moved && from >= 0 && to >= 0 && from != to) {
                                                val reordered = entries.toMutableList().apply { add(to, removeAt(from)) }
                                                currentOnLayoutChange(formatTileEntries(reordered))
                                            }
                                        }
                                    }
                                    } finally {
                                        longPressJob.cancel()
                                    }
                                }
                            }
                        },
                ) {
                    val liftedSpec = draggingId ?: settleSpec
                    placed.forEach { p ->
                        val entry = p.entry
                        val spec = entry.spec
                        val isSpecial = spec in NevisConfig.QS_SPECIAL_SPECS
                        val data: QSStyleTileData? = if (isSpecial) {
                            // 内置 2×2 功能卡不是系统 QSTile：构造虚拟项让共享元素/拖拽绑定生效
                            QSStyleTileData(spec = spec, label = "", active = false)
                        } else if (tiles != null) {
                            tiles.firstOrNull { it.spec == spec }
                        } else {
                            QSStyleTileData(
                                spec = spec,
                                label = strings.tileLabels[spec] ?: spec,
                                active = spec in localActiveIds,
                            )
                        }
                        val tileW = cell * entry.cols + spacing * (entry.cols - 1)
                        val tileH = cell * entry.rows + spacing * (entry.rows - 1)
                        key(spec) {
                            val isDragged = editing && data != null && spec == liftedSpec
                            // 内置 2×2 卡尺寸固定，不进入尺寸调整待命态
                            val isSelected = editing && !isSpecial && data != null && spec == selectedSpec
                            val pxDensity = LocalDensity.current.density
                            val targetRect = Rect(
                                p.col * step.value * pxDensity,
                                p.row * step.value * pxDensity,
                                p.col * step.value * pxDensity + tileW.value * pxDensity,
                                p.row * step.value * pxDensity + tileH.value * pxDensity,
                            )
                            val boundsMotion = if (editing) {
                                remember(spec) { QsTileBoundsMotion(targetRect) }
                            } else null
                            // 编辑态由 qsAnimatedBounds 在布局阶段补间位置与尺寸；
                            // 拖拽中直接 snap，避免与手指跟随位移叠加产生双动画。
                            LaunchedEffect(editing, targetRect, isDragged) {
                                if (!editing || isDragged) {
                                    boundsMotion?.snapTo(targetRect, scope)
                                } else {
                                    boundsMotion?.animateTo(targetRect, scope)
                                }
                            }
                            val dragMotion = if (isDragged) {
                                Modifier
                                    .zIndex(80f)
                                    .graphicsLayer {
                                        scaleX = dragScale
                                        scaleY = dragScale
                                        translationX = dragTranslation.value.x
                                        translationY = dragTranslation.value.y
                                        shadowElevation = 18.dp.toPx()
                                        clip = false
                                    }
                            } else Modifier
                            val press = if (pressEnabled && entry.rows == 1 && entry.cols == 1) {
                                rowPress.getOrPut(p.row) { QsTilePressRow(densityPx) }
                            } else null
                            val baseLayout = if (editing && boundsMotion != null) {
                                Modifier.qsAnimatedBounds(boundsMotion)
                            } else {
                                Modifier.offset(x = step * p.col, y = step * p.row).size(tileW, tileH)
                            }
                            Box(
                                baseLayout
                                    .zIndex(if (isSelected) 60f else (gridRowCount - p.row).toFloat())
                                    .then(revealTile(spec, p.row + 1))
                                    .then(dragMotion)
                                    // 飞行补间期间隐藏实体，由顶层 flyCard 独显，避免双影
                                    .graphicsLayer { alpha = if (flyCard?.spec == spec) 0f else 1f }
                                    .onGloballyPositioned { coords ->
                                        // 编辑态共享元素每帧都会触发布局回调；逐层动画与按压宽度
                                        // 均不参与编辑态，跳过坐标遍历与状态写入，保证整理动画流畅。
                                        if (!editing) {
                                            recordTileCenter(spec, coords)
                                            press?.setWidth(p.col, coords.size.width.toFloat())
                                        } else if (pendingFly != null) {
                                            // 仅在跨容器飞行待命/进行中记录坐标，
                                            // 避免布局补间每帧写 state 触发整网格重组。
                                            val r = Rect(
                                                coords.positionInRoot() - flyLayerOrigin,
                                                Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                                            )
                                            if (tileRects[spec] != r) tileRects[spec] = r
                                        }
                                    }
                            ) {
                                if (isSpecial) {
                                    // 内置 2×2 功能卡：作为网格成员随拖拽重排，编辑态下交出自身触摸，
                                    // 由父级长按拖拽独占仲裁；非编辑态恢复滑块/媒体按钮交互。
                                    if (spec == NevisConfig.QS_SPECIAL_SLIDER) {
                                        QSStyleDualSliderCard(
                                            modifier = Modifier.fillMaxSize(),
                                            colors = colors,
                                            pc = pc,
                                            brightnessLabel = strings.brightnessLabel,
                                            volumeLabel = strings.volumeLabel,
                                            brightnessState = brightnessState ?: brightnessLocal,
                                            volumeState = volumeState ?: volumeLocal,
                                            onBrightnessChange = onBrightnessChange ?: { brightness = it },
                                            onVolumeChange = onVolumeChange ?: {},
                                            onSliderZones = onSliderZones,
                                            editing = editing,
                                        )
                                    } else {
                                        QSStyleMediaSlot(
                                            modifier = Modifier.fillMaxSize(),
                                            mediaState = mediaState,
                                            colors = colors,
                                            tileStyle = tileStyle,
                                            notPlayingLabel = strings.notPlayingLabel,
                                            onAction = onMediaAction,
                                            editing = editing,
                                        )
                                    }
                                } else if (data != null) {
                                    HyperOsQsTile(
                                        data = data,
                                        glyph = HYPEROS_QS_TILE_BY_ID[spec]?.glyph,
                                        previewIcon = strings.tileIcons[spec],
                                        colors = colors,
                                        tileStyle = tileStyle,
                                        m3eTileIcons = m3eTileIcons,
                                        overlayResources = overlayResources,
                                        iconSize = tileIconSize,
                                        rows = entry.rows,
                                        cols = entry.cols,
                                        selected = isSelected,
                                        pressRow = press,
                                        pressCol = p.col,
                                        cornerInactivePercent = cornerInactivePercent,
                                        cornerActivePercent = cornerActivePercent,
                                        onBounds = if (editing) null else onTileBounds?.let { cb -> { r -> cb(spec, r) } },
                                        dragging = draggingId == spec,
                                        // 编辑态已加入磁贴交出自身点击消费，由网格统一仲裁长按拖拽 /
                                        // 尺寸手柄 / 点击增删，避免 combinedClickable 抢先消费 DOWN。
                                        clickEnabled = !editing,
                                        onClick = {
                                            press?.click(p.col)
                                            if (tiles != null) {
                                                onTileClick?.invoke(spec)
                                            } else {
                                                localActiveIds = if (spec in localActiveIds) {
                                                    localActiveIds - spec
                                                } else localActiveIds + spec
                                            }
                                        },
                                        onLongClick = {
                                            if (!editing && tiles != null) onTileLongClick?.invoke(spec)
                                        },
                                    )
                                }
                                // 右下角高亮伸长手柄：长按浮起后原地松手选中时出现；
                                // 拖拽由外层不随动的网格容器统一仲裁，避免手柄随磁贴移动造成坐标抖动。
                                if (isSelected) {
                                    val handleSize = 22.dp
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(handleSize)
                                            .clip(RoundedCornerShape(topStart = 10.dp, bottomEnd = 10.dp))
                                            .background(editPalette.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Canvas(Modifier.size(14.dp)) {
                                            val c = editPalette.onPrimary
                                            val sw = 1.8.dp.toPx()
                                            drawLine(c, Offset(2.dp.toPx(), 12.dp.toPx()), Offset(12.dp.toPx(), 2.dp.toPx()), sw)
                                            drawLine(c, Offset(7.dp.toPx(), 12.dp.toPx()), Offset(12.dp.toPx(), 7.dp.toPx()), sw)
                                            drawLine(c, Offset(2.dp.toPx(), 7.dp.toPx()), Offset(7.dp.toPx(), 2.dp.toPx()), sw)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 编辑态：展示尚未加入的磁贴，点击即追加到末尾（自动补位）。
        // 候选项与上方已加入磁贴统一使用 HyperOsQsTile（4 列正方形 QS 磁贴）：
        // 同样的 M3E 图标、G2 连续圆角、莫奈配色与按压/切换外观，仅去掉 × 删除按钮。
        // 进出编辑态时用纵向展开/收缩动画平滑改变滚动容器内容高度。
        AnimatedVisibility(
            visible = editing,
            enter = expandVertically(animationSpec = MotionScheme.expressive().fastSpatialSpec<IntSize>()) +
                fadeIn(tween(180)),
            exit = shrinkVertically(animationSpec = MotionScheme.expressive().fastSpatialSpec<IntSize>()) +
                fadeOut(tween(140)),
        ) {
            val editPalette = colors ?: pc!!.toQSStyleColors()
            // 只列出 SystemUI 真实存在的 QSTile 入口（含第三方 custom(...)），
            // 不再混入 ROM 未提供的静态目录项。
            val available = strings.availableTileIds.filterNot { it in tileIds }
            if (available.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        strings.addTilesLabel,
                        style = previewLabelTextStyle(),
                        color = editPalette.iconTint,
                    )
                    available.chunked(HYPEROS_QS_COLUMNS).forEach { group ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            group.forEach { spec ->
                                key(spec) {
                                    // 与已加入区共用 qs_edit_<spec> 共享元素：点击候选磁贴加入时，
                                    // 从候选位置连贯飞到已加入磁贴末尾；其余磁贴同步做整理补位动画。
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .sharedElement(
                                                rememberSharedContentState(key = "qs_edit_$spec"),
                                                animatedVisibilityScope = avScope,
                                                boundsTransform = { _, _ ->
                                                    MotionScheme.expressive().fastSpatialSpec()
                                                },
                                            )
                                            .graphicsLayer { alpha = if (flyCard?.spec == spec) 0f else 1f }
                                            .onGloballyPositioned { coords ->
                                                val r = Rect(
                                                    coords.positionInRoot() - flyLayerOrigin,
                                                    Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                                                )
                                                if (candidateRects[spec] != r) candidateRects[spec] = r
                                            }
                                    ) {
                                        HyperOsQsTile(
                                            data = QSStyleTileData(
                                                spec = spec,
                                                label = strings.tileLabels[spec] ?: spec,
                                                active = false,
                                            ),
                                            glyph = HYPEROS_QS_TILE_BY_ID[spec]?.glyph,
                                            previewIcon = strings.tileIcons[spec],
                                            colors = colors,
                                            tileStyle = tileStyle,
                                            m3eTileIcons = m3eTileIcons,
                                            overlayResources = overlayResources,
                                            iconSize = tileIconSize,
                                            cornerInactivePercent = cornerInactivePercent,
                                            cornerActivePercent = cornerActivePercent,
                                            dragging = false,
                                            onClick = {
                                                armFly(spec, candidateRects[spec] ?: Rect.Zero)
                                                currentOnLayoutChange(
                                                    formatTileEntries(currentTileEntries + QsTileEntry(spec))
                                                )
                                            },
                                            onLongClick = {},
                                        )
                                    }
                                }
                            }
                            repeat(HYPEROS_QS_COLUMNS - group.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        // 点击增删跨容器飞行卡片：起点矩形 → 目标矩形，缩放与位移同帧插值；
        // 读取 Animatable 下推到 graphicsLayer，飞行期间零重组，结束后自然移除。
        flyCard?.let { fc ->
            val fp = colors ?: pc!!.toQSStyleColors()
            val fw = fc.from.width
            val fh = fc.from.height
            if (fw > 0f && fh > 0f) {
                val density = LocalDensity.current.density
                Box(
                    Modifier
                        .offset { IntOffset(fc.from.left.roundToInt(), fc.from.top.roundToInt()) }
                        .size((fw / density).dp, (fh / density).dp)
                        .graphicsLayer {
                            val t = fc.progress.value
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = lerpF(1f, (fc.to.width / fw).coerceIn(0.2f, 5f), t)
                            scaleY = lerpF(1f, (fc.to.height / fh).coerceIn(0.2f, 5f), t)
                            translationX = lerpF(0f, fc.to.left - fc.from.left, t)
                            translationY = lerpF(0f, fc.to.top - fc.from.top, t)
                            alpha = 0.94f
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(fp.primary)
                        .border(1.dp, fp.onPrimary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        strings.tileLabels[fc.spec] ?: fc.spec,
                        color = fp.onPrimary,
                        style = previewLabelTextStyle(),
                        maxLines = 1,
                    )
                }
            }
        }
    }
    }
}
}
}

// ==================== G2 连续圆角（Kyant0/Capsule G2Continuity 算法移植，无外部依赖） ====================

private data class G2Point(val x: Double, val y: Double) {
    operator fun plus(o: G2Point) = G2Point(x + o.x, y + o.y)
    operator fun minus(o: G2Point) = G2Point(x - o.x, y - o.y)
    operator fun times(k: Double) = G2Point(x * k, y * k)
}

private data class G2Cubic(
    val p0: G2Point,
    val p1: G2Point,
    val p2: G2Point,
    val p3: G2Point,
)

/**
 * 直线 → 三次贝塞尔 → 圆弧 → 三次贝塞尔 → 直线 的 G2 连续过渡段控制点。
 * 与 G2ContinuityProfile.createBaseBezier / generateG2ContinuousBezierWithZeroStartCurvature 等价：
 * 起点曲率为 0（与直边 G2 连续），终点曲率与圆弧曲率匹配。
 */
private fun g2CornerBezier(
    extendedFraction: Double,
    arcFraction: Double,
    bezierCurvatureScale: Double,
    arcCurvatureScale: Double,
): G2Cubic {
    val arcRadians = PI * 0.5 * arcFraction
    val bezierRadians = (PI * 0.5 - arcRadians) * 0.5
    val sin = sin(bezierRadians)
    val cos = cos(bezierRadians)
    val start = G2Point(-extendedFraction, 0.0)
    // 100% 圆角（Capsule profile）的单位曲率解析分支：与 G2ContinuityProfile 同源
    if (bezierCurvatureScale == 1.0 && arcCurvatureScale == 1.0) {
        val halfTan = sin / (1.0 + cos)
        return G2Cubic(
            start,
            G2Point((1.0 - 1.5 / (1.0 + cos)) * halfTan, 0.0),
            G2Point(halfTan, 0.0),
            G2Point(sin, 1.0 - cos),
        )
    }
    val radiusScale = 1.0 / arcCurvatureScale
    val invSqrt2 = 1.0 / sqrt(2.0)
    val arcCenter = G2Point(0.0, 1.0) + G2Point(invSqrt2, -invSqrt2) * (1.0 - radiusScale)
    val arcStart = arcCenter + G2Point(sin, -cos) * radiusScale

    val startTan = G2Point(1.0, 0.0)
    val endTan = G2Point(cos, sin)
    val a2 = 1.5 * bezierCurvatureScale
    val b = startTan.x * endTan.y - startTan.y * endTan.x
    val dx = arcStart.x - start.x
    val dy = arcStart.y - start.y
    val c1 = -dy * startTan.x + dx * startTan.y
    val c2 = dy * endTan.x - dx * endTan.y
    val lambda0 = -c2 / b - a2 * c1 * c1 / b / b / b
    val lambda3 = -c1 / b
    val p1 = start + G2Point(
        (lambda0 * startTan.x).coerceAtLeast(0.0),
        (lambda0 * startTan.y).coerceAtLeast(0.0),
    )
    val p2 = arcStart - G2Point(
        (lambda3 * endTan.x).coerceAtLeast(0.0),
        (lambda3 * endTan.y).coerceAtLeast(0.0),
    )
    return G2Cubic(start, p1, p2, arcStart)
}

/**
 * 生成四角同半径的 G2 连续圆角矩形路径（0% 直角 → 100% 全圆/胶囊）。
 * 直边与圆角间曲率从 0 连续爬升至峰值再回落，消除普通圆弧（G1）的曲率阶跃。
 */
private fun appendG2RoundedRect(
    path: android.graphics.Path,
    width: Float,
    height: Float,
    radius: Float,
) {
    path.reset()
    if (width <= 0f || height <= 0f) return
    if (radius <= 0.01f) {
        path.addRect(0f, 0f, width, height, android.graphics.Path.Direction.CW)
        return
    }
    val r = minOf(radius, width * 0.5f, height * 0.5f).toDouble()
    val w = width.toDouble()
    val h = height.toDouble()
    val cx = w * 0.5
    val cy = h * 0.5
    // Capsule G2ContinuityProfile.RoundedRectangle / Capsule 固定几何参数
    val rectExt = 0.5286651
    val rectArc = 5.0 / 9.0
    val rectK = 1.0732051
    val capExt = rectExt * 0.75
    val ratioV = ((cy / r - 1.0) / rectExt).coerceIn(0.0, 1.0)
    val ratioH = ((cx / r - 1.0) / rectExt).coerceIn(0.0, 1.0)
    val ratio = minOf(ratioV, ratioH)
    val extFrac = capExt + (rectExt - capExt) * ratio
    val extFracV = extFrac * ratioV
    val extFracH = extFrac * ratioH
    val offsetV = -r * extFracV
    val offsetH = -r * extFracH
    val bezKScaleV = 1.0 + (rectK - 1.0) * ratioV
    val bezKScaleH = 1.0 + (rectK - 1.0) * ratioH
    val arcFrac = rectArc * ratio
    val arcKScale = 1.0 + (rectK - 1.0) * ratio
    val bezV = g2CornerBezier(extFracV, arcFrac, bezKScaleV, arcKScale)
    val bezH = g2CornerBezier(extFracH, arcFrac, bezKScaleH, arcKScale)
    val rArc = (r / arcKScale).toFloat()
    val shift = r * (1.0 - 1.0 / arcKScale)
    val arcSweep = (90.0 * arcFrac).toFloat()
    val halfGap = 45.0 * (1.0 - arcFrac)

    fun scopedArc(acx: Double, acy: Double, startDeg: Double) {
        val mid = Math.toRadians(startDeg + arcSweep * 0.5)
        val x = (acx + cos(mid) * shift).toFloat()
        val y = (acy + sin(mid) * shift).toFloat()
        path.arcTo(x - rArc, y - rArc, x + rArc, y + rArc, startDeg.toFloat(), arcSweep, false)
    }

    var x = 0.0
    var y = r
    path.moveTo(x.toFloat(), (y - offsetV).toFloat())
    // TL：左竖边 → 贝塞尔 → 圆弧 → 贝塞尔 → 顶边
    path.cubicTo(
        (x + bezV.p1.y * r).toFloat(), (y - bezV.p1.x * r).toFloat(),
        (x + bezV.p2.y * r).toFloat(), (y - bezV.p2.x * r).toFloat(),
        (x + bezV.p3.y * r).toFloat(), (y - bezV.p3.x * r).toFloat(),
    )
    scopedArc(r, r, 180.0 + halfGap)
    x = r
    y = 0.0
    path.cubicTo(
        (x - bezH.p2.x * r).toFloat(), (y + bezH.p2.y * r).toFloat(),
        (x - bezH.p1.x * r).toFloat(), (y + bezH.p1.y * r).toFloat(),
        (x - (bezH.p0.x * r).coerceAtLeast(offsetH)).toFloat(), (y + bezH.p0.y * r).toFloat(),
    )
    // 顶边直线 → TR
    x = w - r
    y = 0.0
    path.lineTo((x + offsetH).toFloat(), y.toFloat())
    path.cubicTo(
        (x + bezH.p1.x * r).toFloat(), (y + bezH.p1.y * r).toFloat(),
        (x + bezH.p2.x * r).toFloat(), (y + bezH.p2.y * r).toFloat(),
        (x + bezH.p3.x * r).toFloat(), (y + bezH.p3.y * r).toFloat(),
    )
    scopedArc(w - r, r, -90.0 + halfGap)
    x = w
    y = r
    path.cubicTo(
        (x - bezV.p2.y * r).toFloat(), (y - bezV.p2.x * r).toFloat(),
        (x - bezV.p1.y * r).toFloat(), (y - bezV.p1.x * r).toFloat(),
        (x - bezV.p0.y * r).toFloat(), (y - (bezV.p0.x * r).coerceAtLeast(offsetV)).toFloat(),
    )
    // 右竖边直线 → BR
    x = w
    y = h - r
    path.lineTo(x.toFloat(), (y + offsetV).toFloat())
    path.cubicTo(
        (x - bezV.p1.y * r).toFloat(), (y + bezV.p1.x * r).toFloat(),
        (x - bezV.p2.y * r).toFloat(), (y + bezV.p2.x * r).toFloat(),
        (x - bezV.p3.y * r).toFloat(), (y + bezV.p3.x * r).toFloat(),
    )
    scopedArc(w - r, h - r, halfGap)
    x = w - r
    y = h
    path.cubicTo(
        (x + bezH.p2.x * r).toFloat(), (y - bezH.p2.y * r).toFloat(),
        (x + bezH.p1.x * r).toFloat(), (y - bezH.p1.y * r).toFloat(),
        (x + (bezH.p0.x * r).coerceAtLeast(offsetH)).toFloat(), (y - bezH.p0.y * r).toFloat(),
    )
    // 底边直线 → BL
    x = r
    y = h
    path.lineTo((x - offsetH).toFloat(), y.toFloat())
    path.cubicTo(
        (x - bezH.p1.x * r).toFloat(), (y - bezH.p1.y * r).toFloat(),
        (x - bezH.p2.x * r).toFloat(), (y - bezH.p2.y * r).toFloat(),
        (x - bezH.p3.x * r).toFloat(), (y - bezH.p3.y * r).toFloat(),
    )
    scopedArc(r, h - r, 90.0 + halfGap)
    x = 0.0
    y = h - r
    path.cubicTo(
        (x + bezV.p2.y * r).toFloat(), (y + bezV.p2.x * r).toFloat(),
        (x + bezV.p1.y * r).toFloat(), (y + bezV.p1.x * r).toFloat(),
        (x + bezV.p0.y * r).toFloat(), (y + (bezV.p0.x * r).coerceAtLeast(offsetV)).toFloat(),
    )
    path.close()
}

/** Amalor QsShapeSpring 同款空间弹簧：M3 Expressive fastSpatialSpec + 初速度延续。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class AmalorSpatialSpring(initial: Float) {
    private val spec = MotionScheme.expressive().fastSpatialSpec<Float>()
    var value = initial
        private set
    var velocity = 0f
        private set
    var target = initial
        private set
    private var animation: TargetBasedAnimation<Float, AnimationVector1D>? = null
    private var started = 0L
    private var durationScale = 1f
    val isRunning: Boolean get() = animation != null

    fun retarget(next: Float, now: Long, scale: Float) {
        if (!scale.isFinite() || scale <= 0f) { snapTo(next); return }
        if (next == target) return
        sample(now)
        target = next
        started = now
        durationScale = scale
        animation = TargetBasedAnimation(
            spec, Float.VectorConverter, value, next,
            initialVelocityVector = AnimationVector1D(velocity),
        )
    }

    fun sample(now: Long) {
        val motion = animation ?: return
        val time = ((now - started).coerceAtLeast(0L) / durationScale.toDouble()).toLong()
        value = motion.getValueFromNanos(time)
        velocity = motion.getVelocityVectorFromNanos(time).value
        if (motion.isFinishedFromNanos(time)) snapTo(target)
    }

    fun snapTo(next: Float) {
        value = next
        target = next
        velocity = 0f
        animation = null
    }
}

/**
 * Amalor QsClickPulse / QsClickMotionRules 的 Compose 移植：连通宽度按压反馈。
 * 点击某列时该列按 22.5% 宽扩张（原 Amalor 15% 幅度加大 1/2；容量受相邻列
 * min(24dp, 22.5%宽) 限制），同行相邻列等量收缩，整行总宽恒定；
 * 达到 75% 目标后释放回弹。按压圆角变化按需求暂不搬。
 * 用 Choreographer 帧回调推动弹簧并写 graphicsLayer 状态，零布局、零重组。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class QsTilePressRow(private val density: Float) {
    private val columns = HYPEROS_QS_COLUMNS
    private val scaleStates = Array(columns) { mutableFloatStateOf(1f) }
    private val shiftStates = Array(columns) { mutableFloatStateOf(0f) }
    val running = mutableStateOf(false)
    private val springs = Array(columns) { AmalorSpatialSpring(0f) }
    private val deltas = FloatArray(columns)
    private val widths = FloatArray(columns)
    private var clicked = -1
    private var targetDelta = 0f
    private var releasing = true
    private var durationScale = 1f
    private var pending = false
    private val choreographer = Choreographer.getInstance()
    private val frame = Choreographer.FrameCallback { now ->
        pending = false
        runCatching { sample(now) }
    }

    fun setWidth(col: Int, width: Float) {
        if (col in widths.indices) widths[col] = width
    }

    fun scaleAt(col: Int): Float = scaleStates[col].floatValue
    fun shiftAt(col: Int): Float = shiftStates[col].floatValue

    fun click(col: Int) {
        if (col !in 0 until columns || !ValueAnimator.areAnimatorsEnabled() ||
            widths.any { it < 0f }
        ) return
        val now = System.nanoTime()
        sampleValues(now)
        val targets = connectedDeltas(col)
        if (targets[col] == 0f) { reset(); return }
        clicked = col
        targetDelta = targets[col]
        durationScale = ValueAnimator.getDurationScale()
        releasing = false
        for (i in springs.indices) springs[i].retarget(targets[i], now, durationScale)
        running.value = true
        schedule()
    }

    /** 与 Amalor QsClickMotionRules.deltas 同口径，扩张幅度整体加大 1/2；空列（宽 0）不参与扩张。 */
    private fun connectedDeltas(clicked: Int): FloatArray {
        val result = FloatArray(columns)
        if (clicked !in widths.indices || widths[clicked] <= 0f || density <= 0f) return result
        fun capacity(index: Int) = if (index !in widths.indices || widths[index] <= 0f) {
            0f
        } else minOf(24f * density, widths[index] * 0.225f)
        val growth = widths[clicked] * 0.225f
        when (clicked) {
            0 -> minOf(growth, capacity(1)).let { result[0] = it; result[1] = -it }
            columns - 1 -> minOf(growth, capacity(clicked - 1)).let {
                result[clicked] = it
                result[clicked - 1] = -it
            }
            else -> {
                val half = minOf(growth / 2f, capacity(clicked - 1), capacity(clicked + 1))
                result[clicked] = half * 2f
                result[clicked - 1] = -half
                result[clicked + 1] = -half
            }
        }
        return result
    }

    private fun sample(now: Long) {
        sampleValues(now)
        if (!releasing && clicked >= 0 &&
            (springs[clicked].value / targetDelta >= 0.75f || springs.none { it.isRunning })
        ) {
            releasing = true
            for (spring in springs) spring.retarget(0f, now, durationScale)
        }
        if (releasing && springs.none { it.isRunning }) { reset(); return }
        var shift = 0f
        for (i in 0 until columns) {
            val w = widths[i]
            val d = deltas[i]
            scaleStates[i].floatValue = if (w > 0f) (w + d) / w else 1f
            shiftStates[i].floatValue = shift
            shift += d
        }
        schedule()
    }

    private fun sampleValues(now: Long) {
        var limit = 1f
        for (i in springs.indices) {
            springs[i].sample(now)
            val v = springs[i].value
            if (!v.isFinite()) { reset(); return }
            deltas[i] = v
            if (v != 0f && widths[i] > 0f) limit = minOf(limit, widths[i] * 0.375f / abs(v))
        }
        if (limit < 1f) for (i in deltas.indices) deltas[i] *= limit
    }

    private fun schedule() {
        if (!pending && running.value) {
            pending = true
            choreographer.postFrameCallback(frame)
        }
    }

    private fun reset() {
        if (pending) choreographer.removeFrameCallback(frame)
        pending = false
        for (spring in springs) spring.snapTo(0f)
        deltas.fill(0f)
        for (i in 0 until columns) {
            scaleStates[i].floatValue = 1f
            shiftStates[i].floatValue = 0f
        }
        clicked = -1
        targetDelta = 0f
        releasing = true
        running.value = false
    }

    fun dispose() = reset()
}

/**
 * 单个 4 列磁贴，按 [tileStyle] 分发两种外观：
 * - **色块**（默认）：严格复刻「莫奈取色优化」的 M3E 大色块 —— 实心背景 + 图标圆形底板 + 文字标签，
 *   颜色全部取自同一 QsPalette（tileActive / tileInactive / labelActive / labelInactive）。
 * - **线框**：无字、无图标圆底、无实心底色，只留圆角外框 + 居中图标，
 *   外框/图标取 QsPalette 的 primary / outline / onSurface。
 * 点击/长按在宿主模式走 ROM 原生 QSTile 通道。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HyperOsQsTile(
    data: QSStyleTileData,
    glyph: String?,
    /** App 内编辑页预览：SystemUI 同步过来的真实图标位图。 */
    previewIcon: android.graphics.Bitmap? = null,
    colors: QSStyleColors?,
    tileStyle: String = NevisConfig.QS_TILE_STYLE_BLOCK,
    m3eTileIcons: Boolean = false,
    overlayResources: android.content.res.Resources? = null,
    /** 图标尺寸随磁贴边长自适应，横屏下不再固定 28dp。 */
    iconSize: androidx.compose.ui.unit.Dp = 28.dp,
    /** 跨行 / 跨列尺寸（长×宽 = 行×列），1×1 为默认正方形磁贴。 */
    rows: Int = 1,
    cols: Int = 1,
    /** 编辑态尺寸调整待命：边框高亮提示可拖动右下角手柄伸长。 */
    selected: Boolean = false,
    /** Amalor 连通宽度按压控制器与当前列号；null 表示关闭按压效果。 */
    pressRow: QsTilePressRow? = null,
    pressCol: Int = 0,
    /** 未启用 / 启用态圆角百分比（0~100，相对磁贴半边长，G2 连续圆角）。 */
    cornerInactivePercent: Int = NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
    cornerActivePercent: Int = NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
    onBounds: ((android.graphics.Rect) -> Unit)? = null,
    dragging: Boolean,
    /** 编辑态已加入磁贴传 false，把 DOWN 交给网格统一仲裁；候选磁贴保持 true。 */
    clickEnabled: Boolean = true,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val pc = if (colors == null) animPreviewColors() else null
    val active = data.active
    val isOutline = tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE

    val accent = colors?.primary ?: pc!!.primary
    // 未开启「色块」背景：与亮度条/音量条未激活轨同款 50% 淡染色莫奈色
    val inactiveBg = colors?.sliderTrack ?: pc!!.secondary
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
    // 圆角状态连续变换动画：Amalor QsShapeSpring 同款 M3 Expressive fastSpatialSpec 弹簧，
    // 在「未启用圆角」与「启用圆角」之间带初速度连续过渡，允许轻微过冲并钳制在 0~100%。
    // 与颜色进度一样只在 Draw 阶段读值，零重组。
    // 两端圆角一致时目标恒为 0f：不启动第二套弹簧，省掉默认配置下所有磁贴的逐帧状态更新
    val cornerAnimated = cornerInactivePercent != cornerActivePercent
    val cornerProgress = animateFloatAsState(
        targetValue = if (cornerAnimated && active) 1f else 0f,
        animationSpec = MotionScheme.expressive().fastSpatialSpec<Float>(),
        label = "qs_tile_corner",
    )
    val outline = colors?.outline ?: pc!!.outline
    val iconTint = colors?.iconTint ?: pc!!.iconTint
    val tilePaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val tilePath = remember { android.graphics.Path() }
    val surface = Modifier.drawBehind {
        val p = progress.value
        val cornerFraction = (
            cornerInactivePercent +
                (cornerActivePercent - cornerInactivePercent) * cornerProgress.value
            ).coerceIn(0f, 100f) / 100f
        val radiusPx = minOf(size.width, size.height) * 0.5f * cornerFraction
        appendG2RoundedRect(tilePath, size.width, size.height, radiusPx)
        if (isOutline) {
            tilePaint.style = android.graphics.Paint.Style.STROKE
            tilePaint.strokeWidth = (1f + p) * density
            tilePaint.color = lerpColor(outline, accent, p).toArgb()
        } else {
            tilePaint.style = android.graphics.Paint.Style.FILL
            tilePaint.color = lerpColor(inactiveBg, accent, p).toArgb()
        }
        drawIntoCanvas { it.nativeCanvas.drawPath(tilePath, tilePaint) }
        if (selected) {
            // 尺寸调整待命态：沿 G2 连续圆角描高亮边框，提示可拖动右下角手柄伸长
            tilePaint.style = android.graphics.Paint.Style.STROKE
            tilePaint.strokeWidth = 2.5.dp.toPx()
            tilePaint.color = accent.toArgb()
            drawIntoCanvas { it.nativeCanvas.drawPath(tilePath, tilePaint) }
        }
    }

    // 按压脉冲仅在运行期间挂 graphicsLayer；静止态零额外合成层。
    // 逐帧只改 scaleX / translationX 状态，不触发组合重组。
    val pressing by remember(pressRow) {
        derivedStateOf { pressRow?.running?.value == true }
    }
    val tileMotion = if (pressRow != null && pressing) {
        Modifier.graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = pressRow.scaleAt(pressCol)
            translationX = pressRow.shiftAt(pressCol)
        }
    } else if (dragging) {
        // 放大与跟手由外层 dragMotion 统一驱动，此处不重复缩放
        Modifier
    } else if (data.disabled) {
        Modifier.graphicsLayer { alpha = 0.45f }
    } else Modifier
    // Amalor 图标反向缩放：保持图标像素不被按压的横向变形拉伸
    val iconPressModifier = if (pressRow != null && pressing) {
        Modifier.graphicsLayer {
            transformOrigin = TransformOrigin.Center
            scaleX = 1f / pressRow.scaleAt(pressCol).coerceAtLeast(0.1f)
        }
    } else Modifier
    // 多尺寸排版口径（长×宽 = 行×列）：
    //  - 1×1：保持原样，图标居中无文字
    //  - 1×2 / 1×3 / 2×3（列 > 行）：左边放图标，右边格放文字
    //  - 2×1 / 3×1 / 3×2 / 2×2 / 3×3（行 ≥ 列）：上面放图标，下面放文字
    val showLabel = rows > 1 || cols > 1
    val horizontalLayout = cols > rows
    // ★ 颜色插值只在 Draw 阶段读 progress： graphicsLayer.colorFilter 在绘制时执行，
    // 绝不能在组合层写 lerpColor(..., progress.value) —— 那会让每个磁贴在 220ms
    // 状态渐变期间每帧全量重组（图标 remember / Text / clickable 全部重建），
    // 与按压弹簧和共享元素整理动画叠加后表现为严重卡顿。
    val labelModifier = Modifier.graphicsLayer {
        colorFilter = ColorFilter.tint(lerpColor(iconTint, activeFg, progress.value))
    }
    val contentIconSize = if (showLabel) (iconSize.value * 0.8f).dp else iconSize
    val iconContent: @Composable () -> Unit = {
        Box(modifier = iconPressModifier, contentAlignment = Alignment.Center) {
            if (isOutline) {
                TileIcon(
                    data, glyph, previewIcon,
                    tintOf = { lerpColor(iconTint, accent, progress.value) },
                    size = contentIconSize,
                    m3eNames = M3E_QS_ICON_NAMES[data.spec],
                    active = active,
                    m3eTileIcons = m3eTileIcons,
                    overlayResources = overlayResources,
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
                    size = contentIconSize,
                    m3eNames = M3E_QS_ICON_NAMES[data.spec],
                    active = active,
                    m3eTileIcons = m3eTileIcons,
                    overlayResources = overlayResources,
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(tileMotion)
            .then(surface)
            .let { m ->
                if (onBounds == null) m
                else m.onGloballyPositioned { coords ->
                    // 只缓存相对 Compose 窗口的布局坐标；屏幕偏移（滚动 / 展开平移）
                    // 改由 Hook 侧在打开详情时实时叠加 ComposeView.getLocationOnScreen()，
                    // 避免滚动后缓存的屏幕矩形过期导致详情动画起点错位。
                    val b = coords.boundsInWindow()
                    onBounds(
                        android.graphics.Rect(
                            b.left.toInt(), b.top.toInt(),
                            b.right.toInt(), b.bottom.toInt(),
                        )
                    )
                }
            }
            // 去掉按压时盖在色块上的 indication scrim/涟漪，保持磁贴材质原样
            .combinedClickable(
                enabled = clickEnabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!showLabel) {
            iconContent()
        } else if (horizontalLayout) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { iconContent() }
                Text(
                    data.label,
                    modifier = Modifier.weight(1.25f).then(labelModifier),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { iconContent() }
                Text(
                    data.label,
                    modifier = labelModifier,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * M3E 样式 QS 磁贴图标资源映射（spec → active/inactive drawable 名）。
 * 资源来自内置 overlay_icons.apk（com.android.systemui.overlay），按静态图标显示、不播放动画。
 * 未列出的 spec 回退到系统 QSTile 原图标。
 */
private val M3E_QS_ICON_NAMES: Map<String, Pair<String, String>> = mapOf(
    "wifi" to ("status_bar_qs_wifi_active" to "status_bar_qs_wifi_inactive"),
    "cell" to ("status_bar_qs_data_active" to "status_bar_qs_data_inactive"),
    "bt" to ("status_bar_qs_bluetooth_active" to "status_bar_qs_bluetooth_inactive"),
    "flashlight" to ("status_bar_qs_flashlight_active" to "status_bar_qs_flashlight_inactive"),
    "hotspot" to ("status_bar_qs_hotspot_active" to "status_bar_qs_hotspot_inactive"),
    "location" to ("status_bar_qs_location_active" to "status_bar_qs_location_inactive"),
    "rotation" to ("status_bar_qs_rotation_active" to "status_bar_qs_rotation_inactive"),
    "airplane" to ("status_bar_qs_airplane_active" to "status_bar_qs_airplane_inactive"),
    "screenrecord" to ("status_bar_qs_screenrecord_full_record" to "status_bar_qs_screenrecord_disable"),
    "dark" to ("darkmode_on_status_bar" to "darkmode_off_status_bar"),
    "dnd" to ("status_bar_qs_dnd_active" to "status_bar_qs_dnd_inactive"),
    "nfc" to ("status_bar_qs_nfc_active" to "status_bar_qs_nfc_inactive"),
    "battery" to ("status_bar_qs_super_power_save_active" to "status_bar_qs_super_power_save_inactive"),
    "saver" to ("status_bar_qs_super_power_save_active" to "status_bar_qs_super_power_save_inactive"),
    "camera" to ("status_bar_qs_camera_allowed" to "status_bar_qs_camera_blocked"),
    "mic" to ("status_bar_qs_mic_allowed" to "status_bar_qs_mic_blocked"),
)

/** App 预览页复用内置 overlay_icons.apk 加载 M3E 图标资源。 */
private fun loadOverlayIcons(context: android.content.Context): android.content.res.Resources? = runCatching {
    val out = java.io.File(context.cacheDir, "nevis_overlay_icons.apk")
    context.assets.open("overlay_icons.apk").use { input ->
        java.io.FileOutputStream(out).use { fo -> input.copyTo(fo) }
    }
    val am = android.content.res.AssetManager::class.java.newInstance()
    android.content.res.AssetManager::class.java
        .getMethod("addAssetPath", String::class.java)
        .invoke(am, out.absolutePath)
    android.content.res.Resources(
        am, context.resources.displayMetrics, context.resources.configuration,
    )
}.getOrNull()

/** M3E 矢量磁贴图标：按 Amalor 同口径用 SRC_IN 莫奈角色色染色，静态显示、不播放动画。 */
@Composable
private fun M3eQsTileIcon(
    drawable: android.graphics.drawable.Drawable,
    tintOf: (() -> Color)?,
    size: androidx.compose.ui.unit.Dp,
) {
    // 直接在 Compose Canvas 绘制，不再为每磁贴挂一个 AndroidView(ImageView)：
    // 省掉 18 个 View 的测量/布局与 tint bridge，且 tintOf 在 Draw 阶段读取，
    // 220ms 激活渐变可逐帧平滑染色且不触发任何重组。
    // overlayDrawable 已拷贝并 mutate，安全设置 bounds / colorFilter。
    Canvas(modifier = Modifier.size(size)) {
        val argb = tintOf?.invoke()?.toArgb()
        drawProportionalDrawable(drawable, argb)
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
    m3eNames: Pair<String, String>? = null,
    active: Boolean = false,
    m3eTileIcons: Boolean = false,
    overlayResources: android.content.res.Resources? = null,
) {
    val m3eName = if (m3eTileIcons && m3eNames != null && overlayResources != null) {
        if (active) m3eNames.first else m3eNames.second
    } else null
    // remember 必须无条件调用：开关切换时可安全重建 M3E Drawable，不破坏 composition 槽位
    val m3eDrawable = remember(overlayResources, m3eName) {
        if (m3eName != null) overlayDrawable(overlayResources, m3eName) else null
    }
    if (m3eDrawable != null) {
        M3eQsTileIcon(m3eDrawable, tintOf, size)
        return
    }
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
            // Draw 阶段才读取进度色：只触发重绘，不触发 Compose 重组；
            // 按固有比例等比居中，非正方形第三方图标（如热点/WiFi）不会被压扁
            val argb = tintOf?.invoke()?.toArgb()
            drawProportionalDrawable(drawable, argb)
        }
    } else if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(size).graphicsLayer {
                colorFilter = tintOf?.invoke()?.let { ColorFilter.tint(it) }
            },
        )
    } else {
        Text(
            glyph ?: data.label.take(1).ifEmpty { "?" },
            color = Color.White,
            modifier = Modifier.graphicsLayer {
                colorFilter = ColorFilter.tint(tintOf?.invoke() ?: Color.White)
            },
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
    /** 编辑态禁用滑块触摸消费，把长按拖拽交还网格父级。 */
    editing: Boolean = false,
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
    // 未激活轨与未开启「色块」磁贴同款 50% 淡染色莫奈色，激活段 primary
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
            interactive = !editing,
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
            interactive = !editing,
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
    interactive: Boolean = true,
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
                .pointerInput(interactive) {
                    if (!interactive) return@pointerInput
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
    /** 编辑态禁用三键点击消费，使长按拖拽可覆盖整张 2×2 媒体卡。 */
    editing: Boolean = false,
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
        // 三键平分卡片宽度，中间播放/暂停键严格居中（此前 wrapContent + spacedBy
        // 依赖父级居中，图标视觉重心略偏时中间键看起来靠右）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaActionButton(MediaIconPaths.PREV, fg, null, !editing) { onAction?.invoke("prev") }
            val playing = media?.playing == true
            MediaActionButton(
                if (playing) MediaIconPaths.PAUSE else MediaIconPaths.PLAY,
                if (playing) onAccent else fg,
                if (playing) accent else null,
                !editing,
            ) { onAction?.invoke(if (playing) "pause" else "play") }
            MediaActionButton(MediaIconPaths.NEXT, fg, null, !editing) { onAction?.invoke("next") }
        }
    }
}

@Composable
private fun MediaActionButton(
    iconData: String,
    tint: Color,
    bg: Color?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .then(if (bg != null) Modifier.background(bg) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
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
    /** 已连接蓝牙媒体设备电量 0..100；-1 表示不支持或不可用，此时蓝牙位显示普通图标。 */
    val btBatteryLevel: Int = -1,
    /** 移动网络类型（LTE / 5G / H+ / E / 3G / 2G），仅 mobile 图标填充。 */
    val networkType: String = "",
    /** overlay 未覆盖该 slot 时回落到系统原图标。 */
    val fallback: android.graphics.drawable.Drawable? = null,
)

private const val QS_OVERLAY_PKG = "com.android.systemui.overlay"

/**
 * 蓝牙媒体设备电量 → overlay 中 ROM 原生的 10 档蓝牙电量图标。
 * 图标右侧竖条按 10% 一格填充（与 ROM PhoneStatusBarPolicy 的电量分档一致）；
 * 返回 null 表示设备不支持电量上报，继续用普通蓝牙图标。
 */
private fun bluetoothBatteryIconName(level: Int): String? = when {
    level < 0 -> null
    level >= 100 -> "stat_bt_battery_black_9"
    level >= 90 -> "stat_bt_battery_black_8"
    level >= 80 -> "stat_bt_battery_black_7"
    level >= 70 -> "stat_bt_battery_black_6"
    level >= 60 -> "stat_bt_battery_black_5"
    level >= 50 -> "stat_bt_battery_black_4"
    level >= 40 -> "stat_bt_battery_black_3"
    level >= 30 -> "stat_bt_battery_low_1"
    level >= 20 -> "stat_bt_battery_low_2"
    else -> "stat_bt_battery_black_0"
}

/** 系统 slot/类型 → overlay 图标资源名；返回 null 表示回落到系统原 Drawable。 */
private fun overlayIconName(item: QSStyleStatusIcon): String? {
    val s = item.slot.lowercase()
    return when (item.kind) {
        "mobile" -> "stat_signal_signal_lte_single_${item.level.coerceIn(0, 4)}_os17"
        "wifi" -> "stat_signal_wifi_signal_${item.level.coerceIn(0, 4)}_os17"
        "battery" -> "stat_battery_horizontal_frame"
        else -> when {
            s.contains("alarm") -> "stat_sys_alarm"
            s.contains("bluetooth") ->
                bluetoothBatteryIconName(item.btBatteryLevel) ?: "stat_sys_data_bluetooth"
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

/** overlay 状态栏图标的设计宽高比（与 vector viewport 一致），避免依赖 Drawable.intrinsic 造成拉伸。 */
private fun overlayIconAspect(name: String): Pair<Int, Int>? = when (name) {
    "stat_sys_alarm", "stat_sys_dnd", "stat_sys_location", "stat_sys_airplane_mode",
    "stat_sys_data_saver", "stat_sys_headset", "stat_sys_high_performance", "stat_sys_sos",
    "stat_bt_battery_black_0", "stat_bt_battery_black_3", "stat_bt_battery_black_4",
    "stat_bt_battery_black_5", "stat_bt_battery_black_6", "stat_bt_battery_black_7",
    "stat_bt_battery_black_8", "stat_bt_battery_black_9",
    "stat_bt_battery_low_1", "stat_bt_battery_low_2" -> 18 to 16
    "stat_sys_ringer_silent", "stat_sys_vpn_ic" -> 20 to 16
    "stat_sys_ringer_vibrate" -> 19 to 18
    "stat_sys_data_bluetooth", "stat_sys_nfc" -> 16 to 16
    else -> null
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
 * 按 Drawable 固有宽高比居中绘制，绝不非等比拉伸。
 * overlay 的 WiFi / 移动信号等图标是宽扁比例，直接 setBounds 到固定矩形会被左右挤压；
 * 通用图标、状态栏图标、QS 磁贴图标统一走此函数。
 * [aspect] 用于 LayerDrawable 等没有固有宽高的复合资源，显式指定与其外框一致的宽高比。
 */
private fun DrawScope.drawProportionalDrawable(
    drw: android.graphics.drawable.Drawable,
    tintArgb: Int? = null,
    maxWidth: Float = size.width,
    maxHeight: Float = size.height,
    fill: Boolean = false,
    aspect: Pair<Int, Int>? = null,
) {
    val iw = aspect?.first ?: drw.intrinsicWidth
    val ih = aspect?.second ?: drw.intrinsicHeight
    val proportional = !fill && iw > 0 && ih > 0
    val scale = if (proportional) minOf(maxWidth / iw, maxHeight / ih) else 1f
    val fallbackSide = minOf(maxWidth, maxHeight)
    // 无固有宽高（如系统 StateList/LayerDrawable fallback）且非 fill 时按正方形居中，
    // 绝不把图标非等比拉满 17×16dp 矩形造成勿扰等图标变形。
    val dw = if (proportional) iw * scale else if (fill) maxWidth else fallbackSide
    val dh = if (proportional) ih * scale else if (fill) maxHeight else fallbackSide
    val left = (size.width - dw) / 2f
    val top = (size.height - dh) / 2f
    if (tintArgb != null) drw.setColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
    else drw.clearColorFilter()
    drw.setBounds(
        left.roundToInt(), top.roundToInt(),
        (left + dw).roundToInt(), (top + dh).roundToInt(),
    )
    drawIntoCanvas { c -> drw.draw(c.nativeCanvas) }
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
    batteryPercent: String = NevisConfig.QS_BATTERY_PERCENT_INSIDE,
    batteryStyle: String = NevisConfig.QS_BATTERY_STYLE_SOLID,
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
    val batteryTypeface = remember(context) { loadGoogleSansRounded(context) }
    val batteryPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    // 缩放系数：直接烘焙进所有尺寸、字号与绘制 bounds，不使用 Row.graphicsLayer 放大
    // （graphicsLayer 会先按 17×16dp 光栅化再位图拉伸，scale>1 时图标明显发糊）
    val s = scale.coerceIn(0.5f, 2f)
    // 与图标 Canvas 的 16.dp*s 高度严格对齐：行高 = 16dp*s，字号约为行高的 82%
    val iconLineHeight = with(LocalDensity.current) { (16.dp.value * s / fontScale).sp }
    // 电池外百分比：与电池内数字（7.5dp*s 实测字号）同款圆润字体，略大一点（8.5dp*s），
    // 行高贴合字形，不再沿用 16dp 图标行高导致百分比明显过大
    val batteryOutsideTextSize = with(LocalDensity.current) { (8.5.dp.value * s / fontScale).sp }
    val batteryOutsideLineHeight = with(LocalDensity.current) { (10.dp.value * s / fontScale).sp }
    // 预先一次性解析全部 Drawable，避免循环内 remember 随图标数量变化错位
    // [0] 实心电量 level 裁剪、[1] 旧版描边外框、[2] 旧版内嵌填充、[3] 右侧充电闪电。
    val batteryDrawables = remember(overlayRes) {
        arrayOf(
            overlayDrawable(overlayRes, "stat_battery_horizontal_progress"),
            overlayDrawable(overlayRes, "stat_battery_horizontal_percent_out_bg"),
            overlayDrawable(overlayRes, "stat_battery_horizontal_percent_out_progress"),
            overlayDrawable(overlayRes, "stat_charge_normal"),
        )
    }
    val isSolidStyle = batteryStyle != NevisConfig.QS_BATTERY_STYLE_OUTLINE
    val percentMode = when (batteryPercent) {
        NevisConfig.QS_BATTERY_PERCENT_HIDDEN -> NevisConfig.QS_BATTERY_PERCENT_HIDDEN
        NevisConfig.QS_BATTERY_PERCENT_OUTSIDE -> NevisConfig.QS_BATTERY_PERCENT_OUTSIDE
        else -> if (isSolidStyle) NevisConfig.QS_BATTERY_PERCENT_INSIDE else NevisConfig.QS_BATTERY_PERCENT_HIDDEN
    }
    val batteryLowColor = Color(0xFFFF453A)
    val batteryChargingColor = Color(0xFF34C759)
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp * s)
            .then(edgePadding),
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        resolved.forEach { (item, drw) ->
            if (item.kind == "battery") {
                val solidProgress = batteryDrawables[0]
                val outlineFrame = batteryDrawables[1]
                val outlineProgress = batteryDrawables[2]
                val charge = batteryDrawables[3]
                val level = item.level.coerceIn(0, 100)
                // 电池内百分比只显示数字，不带 "%"；电池外仍按 "$level%" 显示
                val pctText = if (percentMode == NevisConfig.QS_BATTERY_PERCENT_INSIDE) {
                    "$level"
                } else "$level%"
                // 低电量红色优先，其次充电绿色，否则跟随状态栏 tint
                val batColor = when {
                    level < 15 -> batteryLowColor
                    item.charging -> batteryChargingColor
                    else -> tint
                }
                val batArgb = batColor.toArgb()
                // 低电红/充电绿只作用于电池本体；百分比与右侧充电闪电恒为状态栏 tint（白）
                val dimArgb = (batArgb and 0x00ffffff) or (0x55 shl 24)
                val inverseArgb = (tintArgb xor 0x00ffffff) or (0xff shl 24)
                // 旧版描边样式按 28:16 等比缩到 20dp 宽（与其他状态栏图标 16~20dp 宽度一致），
                // 严格等比，不再横向撑宽到 28dp；实心样式保持 17×16dp 等比盒。
                // 尺寸均已含 s，按目标分辨率直接光栅化。
                val batBoxW = if (isSolidStyle) 17.dp * s else 20.dp * s
                val batBoxH = if (isSolidStyle) 16.dp * s else batBoxW * 16f / 28f
                Row(
                    modifier = Modifier.padding(end = 2.dp * s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(batBoxW, batBoxH),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            if (isSolidStyle) {
                                // 实心样式：按 stat_battery_horizontal_bg 的 23×12 viewport 自绘
                                // 半透明空心轮廓与正极，再叠加 level 裁剪的实心电量，避免整块白色
                                val scale = minOf(size.width / 23f, size.height / 12f)
                                val dw = 23f * scale
                                val dh = 12f * scale
                                val left = (size.width - dw) / 2f
                                val top = (size.height - dh) / 2f
                                drawIntoCanvas { c ->
                                    batteryPaint.style = android.graphics.Paint.Style.STROKE
                                    batteryPaint.strokeWidth = 1.1f * scale
                                    batteryPaint.color = dimArgb
                                    c.nativeCanvas.drawRoundRect(
                                        left, top, left + 20f * scale, top + dh,
                                        3.4f * scale, 3.4f * scale, batteryPaint,
                                    )
                                    batteryPaint.style = android.graphics.Paint.Style.FILL
                                    batteryPaint.color = dimArgb
                                    c.nativeCanvas.drawRoundRect(
                                        left + 21f * scale, top + 3.25f * scale,
                                        left + 22.5f * scale, top + 8.75f * scale,
                                        0.4f * scale, 0.4f * scale, batteryPaint,
                                    )
                                }
                                if (solidProgress != null) {
                                    solidProgress.level = level * 100
                                    drawProportionalDrawable(solidProgress, batArgb, aspect = 23 to 12)
                                }
                                if (percentMode == NevisConfig.QS_BATTERY_PERCENT_INSIDE) {
                                    // 数字主体固定白色（随状态栏 tint），保留一圈反色细描边，
                                    // 保证在白色/绿/红实心电量上也能清晰读出
                                    batteryPaint.typeface = batteryTypeface
                                    batteryPaint.textAlign = android.graphics.Paint.Align.CENTER
                                    batteryPaint.textSize = 7.5.dp.toPx() * s
                                    val cx = left + 10f * scale
                                    val cy = top + dh / 2f
                                    val fm = batteryPaint.fontMetrics
                                    val baseline = cy - (fm.ascent + fm.descent) / 2f
                                    drawIntoCanvas { c ->
                                        batteryPaint.style = android.graphics.Paint.Style.STROKE
                                        batteryPaint.strokeWidth = 1.dp.toPx() * s
                                        batteryPaint.color = inverseArgb
                                        c.nativeCanvas.drawText(pctText, cx, baseline, batteryPaint)
                                        batteryPaint.style = android.graphics.Paint.Style.FILL
                                        batteryPaint.color = tintArgb
                                        c.nativeCanvas.drawText(pctText, cx, baseline, batteryPaint)
                                    }
                                }
                            } else {
                                // 旧版描边样式：以 28×16dp 逻辑 bounds 等比绘制外框与内嵌电量。
                                // outlineProgress 是 LayerDrawable，其 item 的 top/bottom/start/end 为固定 dp
                                // insets；不能靠 setBounds 直接放大（那样 insets 不随 s 缩放、
                                // 电量条会与外框错位）。在 Canvas 上按盒宽比例整体等比缩放，
                                // 保证任意缩放系数下外框/电量/正极严格对齐且不变形。
                                val baseW = 28.dp.toPx()
                                val baseH = 16.dp.toPx()
                                drawIntoCanvas { c ->
                                    val nc = c.nativeCanvas
                                    nc.save()
                                    nc.scale(size.width / baseW, size.height / baseH)
                                    val bounds = baseW.roundToInt() to baseH.roundToInt()
                                    if (outlineFrame != null) {
                                        outlineFrame.setColorFilter(batArgb, PorterDuff.Mode.SRC_IN)
                                        outlineFrame.setBounds(0, 0, bounds.first, bounds.second)
                                        outlineFrame.draw(nc)
                                    }
                                    if (outlineProgress != null) {
                                        outlineProgress.level = level * 100
                                        // 内嵌电量与外框同色（全不透明），靠外框轮廓与间隙保留层次
                                        outlineProgress.setColorFilter(batArgb, PorterDuff.Mode.SRC_IN)
                                        outlineProgress.setBounds(0, 0, bounds.first, bounds.second)
                                        outlineProgress.draw(nc)
                                    }
                                    nc.restore()
                                }
                            }
                        }
                    }
                    // 充电样式独立显示在电池右侧，恒为状态栏 tint，不渲染成绿色
                    if (item.charging && charge != null) {
                        Canvas(
                            modifier = Modifier
                                .padding(start = 1.dp * s)
                                .size(9.dp * s, 10.dp * s),
                        ) {
                            drawProportionalDrawable(charge, tintArgb)
                        }
                    }
                    if (percentMode == NevisConfig.QS_BATTERY_PERCENT_OUTSIDE) {
                        Text(
                            text = pctText,
                            color = tint,
                            fontSize = batteryOutsideTextSize,
                            lineHeight = batteryOutsideLineHeight,
                            fontWeight = FontWeight.Medium,
                            fontFamily = roundedFamily,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 1.dp * s),
                        )
                    }
                }
            } else {
                if (drw != null) {
                    Canvas(
                        modifier = Modifier
                            .padding(end = 2.dp * s)
                            .size(17.dp * s, 16.dp * s),
                    ) {
                        // WiFi / 移动信号等 overlay 图标按资源 viewport 比例等比居中，
                        // 尺寸已含 s，矢量/位图直接按放大后的目标分辨率绘制，不会发糊或拉伸
                        drawProportionalDrawable(
                            drw, tintArgb,
                            aspect = overlayIconName(item)?.let(::overlayIconAspect),
                        )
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
                        modifier = Modifier.padding(end = 2.dp * s),
                    )
                }
            }
        }
    }
}

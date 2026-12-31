package com.Nevkythera.OnyxUIEnhance.Nevis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
import com.Nevkythera.OnyxUIEnhance.Nevis.util.MonetColors
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.QsColorEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 自绘控制中心磁贴目录：id 对齐 OnyxUI Android 11 反编译 QSFactoryImpl 得到的系统 QSTile spec。
 * 布局顺序/显示子集仍只保存在模块 ConfigStore，不写回系统 QSTileHost。
 */
private data class NevisQsTileSpec(
    val id: String,
    val zh: String,
    val en: String,
    val glyph: String,
    val defaultOn: Boolean = false,
)

private val NEVIS_QS_TILE_CATALOG: List<NevisQsTileSpec> = listOf(
    NevisQsTileSpec("wifi", "Wi-Fi", "Wi-Fi", "W", true),
    NevisQsTileSpec("cell", "移动数据", "Mobile data", "4G", true),
    NevisQsTileSpec("bt", "蓝牙", "Bluetooth", "B", true),
    NevisQsTileSpec("flashlight", "手电筒", "Flashlight", "光"),
    NevisQsTileSpec("sound", "声音模式", "Sound", "音", true),
    NevisQsTileSpec("dnd", "勿扰", "Do Not Disturb", "勿"),
    NevisQsTileSpec("rotation", "自动旋转", "Auto-rotate", "转", true),
    NevisQsTileSpec("airplane", "飞行模式", "Airplane mode", "飞"),
    NevisQsTileSpec("hotspot", "个人热点", "Hotspot", "热"),
    NevisQsTileSpec("battery", "省电模式", "Battery saver", "省"),
    NevisQsTileSpec("screenrecord", "屏幕录制", "Screen record", "录"),
    NevisQsTileSpec("cast", "投屏", "Cast", "投"),
    NevisQsTileSpec("location", "位置信息", "Location", "位"),
    NevisQsTileSpec("nfc", "NFC", "NFC", "N"),
    NevisQsTileSpec("dark", "深色模式", "Dark mode", "深"),
    NevisQsTileSpec("night", "护眼模式", "Night display", "护"),
    NevisQsTileSpec("reading_mode", "阅读模式", "Reading mode", "阅"),
    NevisQsTileSpec("livedisplay", "显示模式", "Live display", "显"),
    NevisQsTileSpec("anti_flicker", "防闪烁", "Anti-flicker", "闪"),
    NevisQsTileSpec("aod", "息屏显示", "AOD", "熄"),
    NevisQsTileSpec("ambient_display", "环境显示", "Ambient display", "环"),
    NevisQsTileSpec("heads_up", "悬浮通知", "Heads up", "浮"),
    NevisQsTileSpec("caffeine", "屏幕常亮", "Caffeine", "亮"),
    NevisQsTileSpec("saver", "流量节省", "Data saver", "流"),
    NevisQsTileSpec("vpn", "VPN", "VPN", "V"),
    NevisQsTileSpec("sync", "同步", "Sync", "同"),
    NevisQsTileSpec("work", "工作模式", "Work mode", "工"),
    NevisQsTileSpec("gaming", "游戏模式", "Gaming mode", "游"),
    NevisQsTileSpec("profiles", "情景模式", "Profiles", "情"),
    NevisQsTileSpec("mono", "单声道", "Mono audio", "单"),
    NevisQsTileSpec("volume_panel", "音量面板", "Volume", "量"),
    NevisQsTileSpec("soundsearch", "声音搜索", "Sound search", "搜"),
    NevisQsTileSpec("powermenu", "电源菜单", "Power menu", "电"),
    NevisQsTileSpec("reboot", "重启", "Reboot", "重"),
    NevisQsTileSpec("user", "用户切换", "User", "户"),
    NevisQsTileSpec("weather", "天气", "Weather", "天"),
    NevisQsTileSpec("locale", "语言切换", "Locale", "语"),
    NevisQsTileSpec("dpi", "显示密度", "Density", "密"),
    NevisQsTileSpec("edge_retraction", "边缘收缩", "Edge retraction", "边"),
    NevisQsTileSpec("inversion", "颜色反转", "Color inversion", "反"),
    NevisQsTileSpec("bg_auto_clear", "后台自动清理", "Background clear", "清"),
    NevisQsTileSpec("dataswitch", "数据切换", "Data switch", "切"),
    NevisQsTileSpec("cpuinfo", "CPU 信息", "CPU info", "C"),
    NevisQsTileSpec("fpsinfo", "FPS 信息", "FPS info", "F"),
    NevisQsTileSpec("compass", "指南针", "Compass", "南"),
    NevisQsTileSpec("smartpixels", "智能像素", "Smart pixels", "像"),
    NevisQsTileSpec("powershare", "反向充电", "Power share", "充"),
    NevisQsTileSpec("onthego", "OTG", "On-the-go", "O"),
    NevisQsTileSpec("usb_tether", "USB 共享", "USB tether", "U"),
)

private val NEVIS_QS_TILE_BY_ID: Map<String, NevisQsTileSpec> =
    NEVIS_QS_TILE_CATALOG.associateBy { it.id }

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
    /** QSTile.State.secondaryLabel（如「保持亮屏」开启后的倒计时；空表示无副标题）。 */
    val secondaryLabel: String = "",
)

/**
 * 磁贴开/关切换时在状态栏区域短暂显示的文字提示。
 * [token] 单调递增，保证连续两次相同文本也能重新触发一次完整渐隐/渐显时间轴。
 */
data class QsTileStatusHint(
    val text: String,
    val token: Long,
)

/** 从专辑封面提取的莫奈配色：背景按封面亮暗分浅/深，前景与背景反色。 */
data class QSStyleMediaPalette(
    val background: Color,
    val foreground: Color,
    val lightCover: Boolean,
)

/** 宿主模式媒体播放卡片数据（由 MediaSessionManager 同步，纯值不依赖 SystemUI 类）。 */
data class QSStyleMediaData(
    val title: String,
    val artist: String,
    val albumArt: android.graphics.Bitmap? = null,
    val playing: Boolean = false,
    /** 封面莫奈取色；null 表示无封面，回退到全局莫奈配色。 */
    val palette: QSStyleMediaPalette? = null,
)

/** 封面内容指纹：对同一张封面稳定，内容变化即变，用于驱动封面刷新而不重复重组。 */
fun mediaArtFingerprint(art: android.graphics.Bitmap?): Long {
    if (art == null || art.isRecycled || art.width <= 0 || art.height <= 0) return 0L
    var h = 14695981039346656037uL
    val stepX = maxOf(1, art.width / 6)
    val stepY = maxOf(1, art.height / 6)
    for (y in 0 until 6) {
        for (x in 0 until 6) {
            val px = runCatching {
                art.getPixel(minOf(x * stepX, art.width - 1), minOf(y * stepY, art.height - 1))
            }.getOrDefault(0)
            h = (h xor px.toULong()) * 1099511628211uL
        }
    }
    return h.toLong()
}

/**
 * 从专辑封面提取莫奈主色，完全复用模块内取色管线：
 * - [MonetColors.seedFromBitmap] 按 CIELCh 彩度/面积评分取种子色；无有效有彩像素返回 null →
 *   回落系统莫奈配色（而不是像旧 HSV 径直退化成红色/近黑）。
 * - [QsColorEngine.build] 按封面亮暗生成浅/深两套 M3 角色：亮封面 → 浅色 scheme，暗封面 → 深色 scheme；
 *   控件前景取 primary（浅色下 tone 40 有彩中深，不是纯黑；深色下 tone 80 亮色），
 *   背景取 tileInactive（50% 淡染 secondaryContainer），与整个模块 QS 观感统一。
 * - 文字背衬色块取 [QsColorEngine.build] 的 background/foreground 同源莫奈色，
 *   中心不透明度不超过 70%，边缘柔和渐隐。
 */
fun extractMediaPalette(art: android.graphics.Bitmap?): QSStyleMediaPalette? {
    if (art == null || art.isRecycled || art.width <= 0 || art.height <= 0) return null
    val seed = MonetColors.seedFromBitmap(art, areaExponent = 0.85) ?: return null
    val sample = runCatching {
        android.graphics.Bitmap.createScaledBitmap(art, 32, 32, true)
    }.getOrNull() ?: return null
    return try {
        var lumSum = 0f
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val px = sample.getPixel(x, y)
                val r = (px ushr 16) and 0xff
                val g = (px ushr 8) and 0xff
                val b = px and 0xff
                lumSum += (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
            }
        }
        val light = lumSum / (32f * 32f) >= 0.52f
        val pal = QsColorEngine.build(seed, dark = !light)
        QSStyleMediaPalette(
            background = Color(pal.tileInactive).copy(alpha = if (light) 0.78f else 0.66f),
            foreground = Color(pal.tileActive),
            lightCover = light,
        )
    } finally {
        sample.recycle()
    }
}

/**
 * 切歌时莫奈配色过渡：背景 / 前景按 420ms 渐变，驱动文字背衬色块同步换色。
 */
@Composable
private fun animatedMediaPalette(target: QSStyleMediaPalette?): QSStyleMediaPalette? {
    val spec = remember { tween<Color>(420, easing = FastOutSlowInEasing) }
    val bg = animateColorAsState(target?.background ?: Color.Transparent, spec).value
    val fg = animateColorAsState(target?.foreground ?: Color.Transparent, spec).value
    return target?.copy(background = bg, foreground = fg)
}

/**
 * 封面层：仅做下缘大区间柔和 alpha 渐变，不叠加任何 scrim 遮罩。
 * 离屏合成让 DstIn 只衰减封面自身 alpha，不污染卡片背景。
 */
private fun Modifier.mediaCoverFade(
    fadeStart: Float = 0.16f,
): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black,
                        Color.Black.copy(alpha = 0.86f),
                        Color.Black.copy(alpha = 0.45f),
                        Color.Transparent,
                    ),
                    startY = size.height * fadeStart,
                    endY = size.height,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

/**
 * 歌曲名 / 艺术家文字背衬色块：莫奈取色、大圆角、边缘不透明度渐变，
 * 中心最大不透明度 0.68（不超过 70%），常驻绘制，不依赖按压状态。
 */
@Composable
private fun MediaTextBackdrop(
    color: Color,
    modifier: Modifier = Modifier,
    /** 未在播放态整卡为纯色，无需渐变色块。 */
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .then(
                if (enabled) {
                    Modifier
                        .clip(RoundedCornerShape(28.dp))
                        .drawBehind {
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        color.copy(alpha = 0.68f),
                                        color.copy(alpha = 0.60f),
                                        color.copy(alpha = 0.34f),
                                        color.copy(alpha = 0.08f),
                                    ),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = maxOf(size.width, size.height) * 0.72f,
                                ),
                            )
                        }
                } else Modifier,
            ),
        content = content,
    )
}

/** 切歌时封面交叉淡入淡出（320ms）；下缘 alpha 渐变由外层同层常驻绘制。 */
@Composable
private fun MediaCoverImage(
    art: android.graphics.Bitmap?,
    placeholder: @Composable () -> Unit,
) {
    Crossfade(
        targetState = art,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        modifier = Modifier.fillMaxSize(),
    ) { bitmap ->
        if (bitmap != null) {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
            )
        } else {
            placeholder()
        }
    }
}

/** 媒体播放进度（毫秒）；与媒体元数据 State 分离，避免逐秒刷新重组 2×2 媒体卡。 */
data class QSStyleMediaProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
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
    NEVIS_QS_TILE_CATALOG.forEach { labels[it.id] = if (zh) it.zh else it.en }
    labels.putAll(if (zh) NevisConfig.QS_SPECIAL_LABELS_ZH else NevisConfig.QS_SPECIAL_LABELS_EN)
    val extra = linkedMapOf<String, String>()
    val icons = linkedMapOf<String, android.graphics.Bitmap>()
    synced.forEach { t ->
        labels[t.spec] = t.label
        t.icon?.let { icons[t.spec] = it }
        if (!NEVIS_QS_TILE_BY_ID.containsKey(t.spec)) extra[t.spec] = t.label
    }
    return QSStyleStrings(
        progressLabel = stringResource(R.string.nevis_qs_progress),
        brightnessLabel = stringResource(R.string.nevis_qs_brightness),
        volumeLabel = stringResource(R.string.nevis_qs_volume),
        notPlayingLabel = stringResource(R.string.nevis_qs_not_playing),
        playDescription = stringResource(R.string.nevis_qs_play),
        addTilesLabel = stringResource(R.string.nevis_qs_add_tiles),
        doneLabel = stringResource(R.string.nevis_qs_done),
        resetLabel = stringResource(R.string.nevis_qs_reset),
        resetConfirmTitle = if (zh) "恢复默认布局？" else "Reset layout?",
        resetConfirmMessage = if (zh) "将清除当前磁贴顺序，恢复默认 QS 磁贴排列"
        else "This will clear the current tile order and restore the default QS layout",
        cancelLabel = if (zh) "取消" else "Cancel",
        confirmLabel = if (zh) "确定" else "OK",
        tileLabels = labels,
        tileIcons = icons,
        extraTileIds = extra,
        // 内置 2×2 功能卡（亮度/音量、媒体）同属候选项：默认布局已启用，移除后可从候选区加回
        availableTileIds = (synced.map { it.spec } + NevisConfig.QS_SPECIAL_SPECS).distinct(),
    )
}

/** 4 列网格；进入/退出动画统一为整体向下位移淡入（无逐层 lag）。 */
private const val NEVIS_QS_COLUMNS = 4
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
 * 由 x/y/w/h 四个 Animatable 在布局与绘制阶段同步驱动，尺寸手柄改尺寸与重排均连贯。
 * 旧目标动画必须取消，避免连续跨格时多个动画同时争夺同一 Animatable 造成卡顿/抖动。
 */
private class QsTileBoundsMotion(initial: Rect) {
    /** 绘制/布局阶段直接读取的补间值：snap 时同步写入，零协程、零动画调度。 */
    var x by mutableFloatStateOf(initial.left)
        private set
    var y by mutableFloatStateOf(initial.top)
        private set
    var w by mutableFloatStateOf(initial.width)
        private set
    var h by mutableFloatStateOf(initial.height)
        private set
    private var animJob: Job? = null
    private var lastTarget = initial

    /**
     * 仅当目标矩形真正变化时才工作：
     * - animated=false（拖拽移动进行中）：直接同步写 x/y/w/h，不启动任何协程；
     * - animated=true（尺寸切换 / 点击增删后的整理补位）：启动一次弹簧动画补间位置与尺寸。
     */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun update(target: Rect, scope: CoroutineScope, animated: Boolean) {
        if (target == lastTarget && animJob == null && w == target.width && h == target.height) return
        lastTarget = target
        animJob?.cancel()
        animJob = null
        if (!animated) {
            x = target.left
            y = target.top
            w = target.width
            h = target.height
            return
        }
        val fromX = x
        val fromY = y
        val fromW = w
        val fromH = h
        // 单条归一化进度驱动 x/y/w/h：每次跨格每个磁贴只起 1 个协程 / 1 个弹簧，
        // 且四值同帧同步写入（旧实现 4 个 Animatable + 4 个 launch，20+ 磁贴
        // 每跨一格要起 80+ 协程，是编辑态尺寸切换严重卡顿的直接原因）。
        val anim = Animatable(0f)
        val job = scope.launch {
            anim.animateTo(1f, MotionScheme.expressive().fastSpatialSpec<Float>()) {
                val t = this.value
                x = lerpF(fromX, target.left, t)
                y = lerpF(fromY, target.top, t)
                w = lerpF(fromW, target.width, t)
                h = lerpF(fromH, target.height, t)
            }
        }
        animJob = job
        job.invokeOnCompletion { if (animJob === job) animJob = null }
    }
}

/**
 * 尺寸补间参与 measure（仅动画期间按帧重测该磁贴子树，稳态与目标一致），
 * 位置补间放在 graphicsLayer：只改 RenderNode 平移，不触发位置变化时的 measure/layout。
 * 注意 layout 阶段必须把子项放到 target 位置（与官方 Modifier.offset 同理），
 * graphicsLayer 只负责运动中的位移差；若 place(0, 0)，稳态差值为 0 会让所有磁贴堆到左上角。
 */
private fun Modifier.qsAnimatedBounds(
    motion: QsTileBoundsMotion,
    target: Rect,
): Modifier = this
    .layout { measurable, _ ->
        val w = motion.w.roundToInt().coerceAtLeast(1)
        val h = motion.h.roundToInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) {
            placeable.place(target.left.roundToInt(), target.top.roundToInt())
        }
    }
    .graphicsLayer {
        translationX = motion.x - target.left
        translationY = motion.y - target.top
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
                ?.coerceIn(1, minOf(QS_TILE_MAX_SPAN, NEVIS_QS_COLUMNS)) ?: 1
            // 内置 2×2 功能卡（亮度/音量、媒体）尺寸固定，不随后缀变形；
            // 可从布局移除进入候选项，因此不再自动补齐到顶部（默认布局已包含，默认启用不变）
            if (spec in NevisConfig.QS_SPECIAL_SPECS) QsTileEntry(spec, 2, 2)
            else QsTileEntry(spec, rows, cols)
        }
        .distinctBy { it.spec }
    return parsed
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
        val cols = entry.cols.coerceIn(1, minOf(QS_TILE_MAX_SPAN, NEVIS_QS_COLUMNS))
        var row = 0
        while (true) {
            val col = (0..(NEVIS_QS_COLUMNS - cols)).firstOrNull { c ->
                (0 until rows).all { dr ->
                    (0 until cols).all { dc -> (row + dr) * NEVIS_QS_COLUMNS + (c + dc) !in occupied }
                }
            }
            if (col != null) {
                for (dr in 0 until rows) {
                    for (dc in 0 until cols) occupied.add((row + dr) * NEVIS_QS_COLUMNS + (col + dc))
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
    val masterEnabled by config.nevisQsPanel
    val tileStyle by config.nevisQsTileStyle
    val m3eTileIcons by config.m3eQsTileIcon
    val tilePressEffect by config.nevisQsTilePressEffect
    val tileCornerInactive by config.nevisQsTileCornerInactive
    val tileCornerActive by config.nevisQsTileCornerActive
    val tileBgInactiveOpacity by config.nevisQsTileBgInactiveOpacity
    val tileBgActiveOpacity by config.nevisQsTileBgActiveOpacity
    val tileBgStyle by config.nevisQsTileBgStyle
    val glassLook by config.nevisQsGlassLook
    val shadeAnimType by config.shadeCollapseAnimType
    val statusBarAlign by config.nevisQsStatusBarAlign
    val statusBarOffset by config.nevisQsStatusBarOffset
    val statusBarScale by config.nevisQsStatusBarScale
    val statusBarHeight by config.nevisQsStatusBarHeight
    val statusBarBatteryPercent by config.nevisQsStatusBarBatteryPercent
    val statusBarBatteryStyle by config.nevisQsStatusBarBatteryStyle
    val dateAlign by config.nevisQsDateAlign
    val dateOffset by config.nevisQsDateOffset
    val nevisQsScrimOpacity by config.nevisQsScrimOpacity
    val nevisQsScrimConcentration by config.nevisQsScrimConcentration
    val masterSwitchLabel = if (masterEnabled) {
        stringResource(R.string.nevis_qs_enable)
    } else {
        stringResource(R.string.nevis_qs_disable)
    }
    FeatureSubPage(
        scope = ScopeTarget.SYSTEM_UI,
        titleRes = R.string.nevis_qs_panel,
        onBack = onBack,
        highlightKey = highlightKey,
        afterLeadingContent = {
            // ===== 总门控高亮开关（Enable/Disable 文案随状态切换）——常显 =====
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                entry(NevisConfig.KEY_NEVIS_QS_PANEL) {
                    HighlightSwitchCard(
                        title = masterSwitchLabel,
                        checked = masterEnabled,
                        onCheckedChange = config::setNevisQsPanel,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ===== 磁贴：外观样式 + 未启用/已启用背景色透明度（0%=原色，100%=全透明）=====
            SplicedColumnGroup(
                title = stringResource(R.string.group_nevis_qs_tile),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_NEVIS_QS_TILE_STYLE) {
                    val styleOptions = listOf(
                        stringResource(R.string.nevis_qs_tile_style_block),
                        stringResource(R.string.nevis_qs_tile_style_outline),
                    )
                    ChoiceWidget(
                        title = stringResource(R.string.nevis_qs_tile_style),
                        options = styleOptions,
                        selectedIndex = if (tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE) 1 else 0,
                        onSelect = { idx ->
                            config.setNevisQsTileStyle(
                                if (idx == 1) NevisConfig.QS_TILE_STYLE_OUTLINE
                                else NevisConfig.QS_TILE_STYLE_BLOCK
                            )
                        },
                        reserveLeadingSlot = false,
                    )
                }
                entry(NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_tile_bg_inactive_opacity),
                        value = tileBgInactiveOpacity.toFloat(),
                        onValueChange = { config.setNevisQsTileBgInactiveOpacity(it.toInt()) },
                        valueRange = 0f..100f,
                        valueText = "$tileBgInactiveOpacity%",
                    )
                }
                entry(NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_tile_bg_active_opacity),
                        value = tileBgActiveOpacity.toFloat(),
                        onValueChange = { config.setNevisQsTileBgActiveOpacity(it.toInt()) },
                        valueRange = 0f..100f,
                        valueText = "$tileBgActiveOpacity%",
                    )
                }
                // M3E 样式 QS 磁贴图标（默认开启，使用 overlay_icons.apk 的 AVD/Lottie 图标）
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

            // ===== 磁贴背景：默认 / 液态玻璃（切到液态玻璃后展开 clox droplet 参数）=====
            val isLiquid = tileBgStyle == NevisConfig.QS_TILE_BG_LIQUID
            SplicedColumnGroup(
                title = stringResource(R.string.group_nevis_qs_tile_bg),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_NEVIS_QS_TILE_BG_STYLE) {
                    ChoiceWidget(
                        title = stringResource(R.string.nevis_qs_tile_bg_style),
                        options = listOf(
                            stringResource(R.string.nevis_qs_tile_bg_default),
                            stringResource(R.string.nevis_qs_tile_bg_liquid),
                        ),
                        selectedIndex = if (tileBgStyle == NevisConfig.QS_TILE_BG_LIQUID) 1 else 0,
                        onSelect = { idx ->
                            config.setNevisQsTileBgStyle(
                                if (idx == 1) NevisConfig.QS_TILE_BG_LIQUID
                                else NevisConfig.QS_TILE_BG_DEFAULT
                            )
                        },
                        reserveLeadingSlot = false,
                    )
                }
                // 常驻 entry + visible：由 SplicedColumnGroup 驱动 COUI / M3E 两分支的展开收起动画
                entry(NevisConfig.KEY_QS_GLASS_BLUR, visible = isLiquid) {
                    SwitchWidget(
                        title = stringResource(R.string.nevis_qs_glass_blur),
                        description = stringResource(R.string.nevis_qs_glass_blur_desc),
                        checked = glassLook.blur,
                        onCheckedChange = { config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_BLUR, it) },
                        reserveIconSpace = false,
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_BLUR_RADIUS, visible = isLiquid && glassLook.blur) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_blur_radius),
                        value = glassLook.blurPx.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_BLUR_RADIUS, it.toInt())
                        },
                        valueRange = 2f..40f,
                        valueText = "${glassLook.blurPx} px",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_REFRACT, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_refract),
                        value = glassLook.refract.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_REFRACT, it.toInt())
                        },
                        valueRange = -100f..100f,
                        valueText = "${glassLook.refract}",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_RIM, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_rim),
                        value = glassLook.rim.toFloat(),
                        onValueChange = { config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_RIM, it.toInt()) },
                        valueRange = 10f..100f,
                        valueText = "${glassLook.rim}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_MAG, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_mag),
                        value = glassLook.mag.toFloat(),
                        onValueChange = { config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_MAG, it.toInt()) },
                        valueRange = 0f..40f,
                        valueText = "${glassLook.mag}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_CHROMA, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_chroma),
                        value = glassLook.chroma.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_CHROMA, it.toInt())
                        },
                        valueRange = 0f..100f,
                        valueText = "${glassLook.chroma}",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_TINT, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_tint),
                        value = glassLook.tint.toFloat(),
                        onValueChange = { config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_TINT, it.toInt()) },
                        valueRange = 0f..30f,
                        valueText = "${glassLook.tint}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_RIM_LIGHT, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_rim_light),
                        value = glassLook.rimLight.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_RIM_LIGHT, it.toInt())
                        },
                        valueRange = 0f..100f,
                        valueText = "${glassLook.rimLight}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_SPEC, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_spec),
                        value = glassLook.spec.toFloat(),
                        onValueChange = { config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_SPEC, it.toInt()) },
                        valueRange = 0f..60f,
                        valueText = "${glassLook.spec}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_sample_scale),
                        value = glassLook.sampleScale.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_SAMPLE_SCALE, it.toInt())
                        },
                        valueRange = 20f..100f,
                        valueText = "${glassLook.sampleScale}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_SAMPLE_FPS, visible = isLiquid) {
                    val fpsOptions = listOf(
                        stringResource(R.string.nevis_qs_glass_fps_static),
                        stringResource(R.string.nevis_qs_glass_fps_15),
                        stringResource(R.string.nevis_qs_glass_fps_30),
                        stringResource(R.string.nevis_qs_glass_fps_60),
                    )
                    val fpsSteps = QSLiquidGlassLook.SAMPLE_FPS_STEPS
                    ChoiceWidget(
                        title = stringResource(R.string.nevis_qs_glass_sample_fps),
                        options = fpsOptions,
                        selectedIndex = fpsSteps.indexOf(glassLook.sampleFps).coerceAtLeast(0),
                        onSelect = { idx ->
                            config.setNevisQsGlass(
                                NevisConfig.KEY_QS_GLASS_SAMPLE_FPS,
                                fpsSteps.getOrElse(idx) { 0 },
                            )
                        },
                        reserveLeadingSlot = false,
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_scrim_opacity),
                        value = glassLook.scrimOpacity.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_SCRIM_OPACITY, it.toInt())
                        },
                        valueRange = 0f..100f,
                        valueText = "${glassLook.scrimOpacity}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION, visible = isLiquid) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_glass_scrim_concentration),
                        value = glassLook.scrimConcentration.toFloat(),
                        onValueChange = {
                            config.setNevisQsGlass(
                                NevisConfig.KEY_QS_GLASS_SCRIM_CONCENTRATION, it.toInt(),
                            )
                        },
                        valueRange = 0f..100f,
                        valueText = "${glassLook.scrimConcentration}%",
                    )
                }
                entry(NevisConfig.KEY_QS_GLASS_SCRIM_TONE, visible = isLiquid) {
                    val toneOptions = listOf(
                        stringResource(R.string.nevis_qs_glass_scrim_tone_follow),
                        stringResource(R.string.nevis_qs_glass_scrim_tone_dark),
                        stringResource(R.string.nevis_qs_glass_scrim_tone_light),
                    )
                    ChoiceWidget(
                        title = stringResource(R.string.nevis_qs_glass_scrim_tone),
                        options = toneOptions,
                        selectedIndex = glassLook.scrimTone.coerceIn(0, 2),
                        onSelect = { idx ->
                            config.setNevisQsGlass(NevisConfig.KEY_QS_GLASS_SCRIM_TONE, idx)
                        },
                        reserveLeadingSlot = false,
                    )
                }
                entry("nevis_qs_glass_reset", visible = isLiquid) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        TextButton(onClick = config::resetNevisQsGlass) {
                            Text(stringResource(R.string.nevis_qs_glass_reset))
                        }
                    }
                }
            }
            // 选择「液态玻璃」后，在展开参数卡片的最下方展示算法致谢小字。
            if (isLiquid) {
                Spacer(Modifier.height(4.dp))
                NoteText(stringResource(R.string.nevis_qs_glass_credit))
            }

            Spacer(Modifier.height(12.dp))

            // ===== QS 磁贴圆角自定义：未启用 / 已启用各一个 0%~100% 入口（G2 连续圆角）=====
            SplicedColumnGroup(
                title = stringResource(R.string.nevis_qs_tile_corner),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_tile_corner_inactive),
                        description = stringResource(R.string.nevis_qs_tile_corner_inactive_desc),
                        value = tileCornerInactive.toFloat(),
                        onValueChange = { config.setNevisQsTileCornerInactive(it.toInt()) },
                        valueRange = 0f..100f,
                        valueText = "$tileCornerInactive%",
                    )
                }
                entry(NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE) {
                    SliderWidget(
                        title = stringResource(R.string.nevis_qs_tile_corner_active),
                        description = stringResource(R.string.nevis_qs_tile_corner_active_desc),
                        value = tileCornerActive.toFloat(),
                        onValueChange = { config.setNevisQsTileCornerActive(it.toInt()) },
                        valueRange = 0f..100f,
                        valueText = "$tileCornerActive%",
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ===== 动画卡片组：磁贴按压效果 + 下拉 / 收起动画类型（dropdownmenu，desc 仅显示已选项）=====
            SplicedColumnGroup(
                title = stringResource(R.string.group_animation),
                highlightKey = highlightKey,
            ) {
                entry(NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT) {
                    val pressOptions = listOf(
                        stringResource(R.string.nevis_qs_tile_press_amalor),
                        stringResource(R.string.nevis_qs_tile_press_none),
                    )
                    ChoiceWidget(
                        title = stringResource(R.string.nevis_qs_tile_press_effect),
                        options = pressOptions,
                        selectedIndex = if (tilePressEffect == NevisConfig.QS_TILE_PRESS_NONE) 1 else 0,
                        onSelect = { idx ->
                            config.setNevisQsTilePressEffect(
                                if (idx == 1) NevisConfig.QS_TILE_PRESS_NONE
                                else NevisConfig.QS_TILE_PRESS_AMALOR
                            )
                        },
                        reserveLeadingSlot = false,
                    )
                }
                entry(NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE) {
                    val animLabels = mapOf(
                        NevisConfig.ShadeAnimTypes.DEFAULT to stringResource(R.string.shade_anim_type_default),
                        NevisConfig.ShadeAnimTypes.HYPEROS to stringResource(R.string.shade_anim_type_hyperos),
                    )
                    val animOptions = NevisConfig.ShadeAnimTypes.ORDER.map { animLabels.getValue(it) }
                    val animSelectedIndex = NevisConfig.ShadeAnimTypes.ORDER.indexOf(shadeAnimType).coerceAtLeast(0)
                    ChoiceWidget(
                        title = stringResource(R.string.entry_shade_anim),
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

            AnimatedVisibility(
                visible = masterEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    // ===== 背景遮罩：总开关开启时接管「莫奈取色优化」的 scrim 设置 =====
                    SplicedColumnGroup(
                        title = stringResource(R.string.group_background_mask),
                        highlightKey = highlightKey,
                    ) {
                        entry(NevisConfig.KEY_NEVIS_QS_SCRIM_OPACITY) {
                            SliderWidget(
                                title = stringResource(R.string.nevis_qs_scrim_opacity),
                                description = stringResource(R.string.nevis_qs_scrim_opacity_desc),
                                value = nevisQsScrimOpacity.toFloat(),
                                valueRange = 0f..100f,
                                valueText = "$nevisQsScrimOpacity%",
                                onValueChange = { config.setNevisQsScrimOpacity(it.toInt()) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        entry(NevisConfig.KEY_NEVIS_QS_SCRIM_CONCENTRATION) {
                            SliderWidget(
                                title = stringResource(R.string.nevis_qs_scrim_concentration),
                                description = stringResource(R.string.nevis_qs_scrim_concentration_desc),
                                value = nevisQsScrimConcentration.toFloat(),
                                valueRange = 0f..100f,
                                valueText = "$nevisQsScrimConcentration%",
                                onValueChange = { config.setNevisQsScrimConcentration(it.toInt()) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    // ===== 状态栏：对齐方式 + 居左/居右间隔（相对屏幕宽度比例）=====
                    SplicedColumnGroup(
                        title = stringResource(R.string.nevis_qs_status_bar),
                        highlightKey = highlightKey,
                    ) {
                        entry(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN) {
                            val alignOptions = listOf(
                                stringResource(R.string.nevis_qs_status_bar_align_right),
                                stringResource(R.string.nevis_qs_status_bar_align_center),
                                stringResource(R.string.nevis_qs_status_bar_align_left),
                            )
                            ChoiceWidget(
                                title = stringResource(R.string.nevis_qs_status_bar_align),
                                options = alignOptions,
                                selectedIndex = when (statusBarAlign) {
                                    NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> 2
                                    NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> 1
                                    else -> 0
                                },
                                onSelect = { idx ->
                                    config.setNevisQsStatusBarAlign(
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
                            NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET,
                            visible = statusBarAlign != NevisConfig.QS_STATUS_BAR_ALIGN_CENTER,
                        ) {
                            SliderWidget(
                                title = stringResource(
                                    if (statusBarAlign == NevisConfig.QS_STATUS_BAR_ALIGN_LEFT) {
                                        R.string.nevis_qs_status_bar_offset_left
                                    } else {
                                        R.string.nevis_qs_status_bar_offset_right
                                    }
                                ),
                                value = statusBarOffset.toFloat(),
                                onValueChange = { config.setNevisQsStatusBarOffset(it.toInt()) },
                                valueRange = 1f..25f,
                                valueText = "$statusBarOffset%",
                                description = stringResource(R.string.nevis_qs_status_bar_offset_desc),
                            )
                        }
                        entry(NevisConfig.KEY_NEVIS_QS_DATE_ALIGN) {
                            val dateAlignOptions = listOf(
                                stringResource(R.string.nevis_qs_status_bar_align_right),
                                stringResource(R.string.nevis_qs_status_bar_align_center),
                                stringResource(R.string.nevis_qs_status_bar_align_left),
                            )
                            ChoiceWidget(
                                title = stringResource(R.string.nevis_qs_date_align),
                                options = dateAlignOptions,
                                selectedIndex = when (dateAlign) {
                                    NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> 2
                                    NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> 1
                                    else -> 0
                                },
                                onSelect = { idx ->
                                    config.setNevisQsDateAlign(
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
                            NevisConfig.KEY_NEVIS_QS_DATE_OFFSET,
                            visible = dateAlign != NevisConfig.QS_STATUS_BAR_ALIGN_CENTER,
                        ) {
                            SliderWidget(
                                title = stringResource(
                                    if (dateAlign == NevisConfig.QS_STATUS_BAR_ALIGN_LEFT) {
                                        R.string.nevis_qs_date_offset_left
                                    } else {
                                        R.string.nevis_qs_date_offset_right
                                    }
                                ),
                                value = dateOffset.toFloat(),
                                onValueChange = { config.setNevisQsDateOffset(it.toInt()) },
                                valueRange = 1f..25f,
                                valueText = "$dateOffset%",
                                description = stringResource(R.string.nevis_qs_date_offset_desc),
                            )
                        }
                        entry(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE) {
                            SliderWidget(
                                title = stringResource(R.string.nevis_qs_status_bar_scale),
                                value = statusBarScale,
                                onValueChange = config::setNevisQsStatusBarScale,
                                valueRange = 0.5f..3f,
                                valueText = String.format(
                                    java.util.Locale.US, "%.2fx", statusBarScale,
                                ),
                                description = stringResource(R.string.nevis_qs_status_bar_scale_desc),
                            )
                        }
                        entry(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT) {
                            SliderWidget(
                                title = stringResource(R.string.nevis_qs_status_bar_height),
                                value = statusBarHeight.toFloat(),
                                onValueChange = { config.setNevisQsStatusBarHeight(it.toInt()) },
                                valueRange = 16f..64f,
                                valueText = "$statusBarHeight dp",
                                description = stringResource(R.string.nevis_qs_status_bar_height_desc),
                            )
                        }
                        entry(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE) {
                            val styleOptions = listOf(
                                stringResource(R.string.nevis_qs_battery_style_solid),
                                stringResource(R.string.nevis_qs_battery_style_outline),
                            )
                            ChoiceWidget(
                                title = stringResource(R.string.nevis_qs_status_bar_battery_style),
                                options = styleOptions,
                                selectedIndex = if (statusBarBatteryStyle == NevisConfig.QS_BATTERY_STYLE_OUTLINE) 1 else 0,
                                onSelect = { idx ->
                                    val style = if (idx == 1) {
                                        NevisConfig.QS_BATTERY_STYLE_OUTLINE
                                    } else NevisConfig.QS_BATTERY_STYLE_SOLID
                                    config.setNevisQsStatusBarBatteryStyle(style)
                                    // 旧版描边样式不支持电池内百分比，自动切到右侧，避免配置与 UI 不一致
                                    if (style == NevisConfig.QS_BATTERY_STYLE_OUTLINE &&
                                        statusBarBatteryPercent == NevisConfig.QS_BATTERY_PERCENT_INSIDE
                                    ) {
                                        config.setNevisQsStatusBarBatteryPercent(
                                            NevisConfig.QS_BATTERY_PERCENT_OUTSIDE,
                                        )
                                    }
                                },
                                reserveLeadingSlot = false,
                            )
                        }
                        entry(NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT) {
                            val isOutline = statusBarBatteryStyle == NevisConfig.QS_BATTERY_STYLE_OUTLINE
                            val percentOptions = buildList {
                                add(stringResource(R.string.nevis_qs_battery_percent_hidden))
                                if (!isOutline) add(stringResource(R.string.nevis_qs_battery_percent_inside))
                                add(stringResource(R.string.nevis_qs_battery_percent_outside))
                            }
                            ChoiceWidget(
                                title = stringResource(R.string.nevis_qs_status_bar_battery_percent),
                                options = percentOptions,
                                selectedIndex = when (statusBarBatteryPercent) {
                                    NevisConfig.QS_BATTERY_PERCENT_HIDDEN -> 0
                                    NevisConfig.QS_BATTERY_PERCENT_OUTSIDE -> percentOptions.lastIndex
                                    else -> if (isOutline) percentOptions.lastIndex else 1
                                },
                                onSelect = { idx ->
                                    config.setNevisQsStatusBarBatteryPercent(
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
                }
            }
        },
    )
}

/**
 * NevisQS 展开 / 收起动画参数（App 预览与 SystemUI Hook 共用）。
 *
 * 展开：ValueAnimator 走线性时间，逐层 [linear] 时间轴铺满 [EXPAND_MS]，
 * 每层位移/缩放独立套用 [EXPAND_INTERPOLATOR]（快→慢），不透明度按进度线性渐变。
 * 收起：保持原有快速收敛链路（[COLLAPSE_INTERPOLATOR] + [LAYER_STAGGER_MS] / [LAYER_DURATION_MS]），
 * 与展开参数解耦，收起观感已确认，不随展开调整。
 *
 * 注：`revealState` 是动画自身的时间进度，不是系统 shade 进度 p；
 * p 只用于触发状态机判定方向，不参与逐层绘制。
 */
object NevisQsShadeAnim {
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
 * 液态玻璃专用 DrawModifierNode：帧/几何变化只调用 [invalidateDraw] 标脏本绘制节点，
 * **不写 Compose State**，避免下拉/收起动画期间每帧触发整棵 QS 面板重组（22+ 磁贴
 * 重测重绘风暴）。玻璃与磁贴同在该 ComposeView 的同一帧 Draw 中提交，根除慢一拍分离。
 */
private class GlassDrawNode : DrawModifierNode, Modifier.Node() {
    var drawBlock: (DrawScope.() -> Unit)? = null
    /** 玻璃层在 ComposeView 根内的原点，布局回调直接写入并失效 Draw，不触发重组。 */
    var layerOriginX: Float = 0f
    var layerOriginY: Float = 0f

    override fun ContentDrawScope.draw() {
        drawBlock?.invoke(this)
        drawContent()
    }
}

private data class GlassDrawElement(
    val node: GlassDrawNode,
    val block: DrawScope.() -> Unit,
) : ModifierNodeElement<GlassDrawNode>() {
    /** 复用 remember 持有的同一节点，保留布局回调写入的 layerOrigin，避免重组丢原点。 */
    override fun create(): GlassDrawNode = node.also { it.drawBlock = block }
    override fun update(node: GlassDrawNode) { node.drawBlock = block }
}

private fun Modifier.glassDraw(node: GlassDrawNode, block: DrawScope.() -> Unit): Modifier =
    this then GlassDrawElement(node, block)

/**
 * 自绘 QS 样式渲染入口（样式分发点；后续新增样式在此按样式 ID 分发到对应 Composable）。
 *
 * NevisQS 样式布局：亮度条 + 固定 4 列磁贴网格 + 进度驱动的逐层浮现下沉 + 编辑态增删拖拽。
 *
 * @param expansion 非 null 时由外部原生展开进度驱动（SystemUI hook 实机场景），隐藏预览播放控件；
 *                  null 时为 Nevis 页内预览，由内部 Animatable 自驱动并展示播放/进度控件。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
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
    /** 宿主模式：编辑态拖拽到滚动容器上下边缘时逐帧自动滚动；
     *  入参为手指相对网格的 Y 与帧间隔秒数，返回本帧实际滚动 dy（正=内容上移）。 */
    onEdgeAutoScroll: ((Float, Float) -> Int)? = null,
    expansion: Float? = null,
    /** 宿主模式：原生展开进度的 State。读取下推到 graphicsLayer lambda，避免整树重组。 */
    expansionState: State<Float>? = null,
    /** 宿主模式配色；container=null 即去白底，交由莫奈 scrim 提供背景。 */
    colors: QSStyleColors? = null,
    /** 宿主模式：从系统 QSTile 同步的真实磁贴数据；非 null 时替代本地静态目录。 */
    tiles: List<QSStyleTileData>? = null,
    /** 宿主模式点击/长按：转交 ROM 原生 QSTile.click() / longClick()。 */
    onTileClick: ((String) -> Unit)? = null,
    /** 宿主模式点击多尺寸磁贴图标以外区域（文字等）：有详情菜单展开详情，否则回退 [onTileClick]。 */
    onTileDetailClick: ((String) -> Unit)? = null,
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
    /** QS 磁贴未启用态背景色透明度（0~100）：0%=原色，100%=全透明；disabled 磁贴与整体 0.45f 相乘叠加。 */
    tileBgInactiveOpacity: Int = 0,
    /** QS 磁贴已启用态背景色透明度（0~100）：0%=原色，100%=全透明；媒体卡底色同步跟随。 */
    tileBgActiveOpacity: Int = 0,
    /** QS 磁贴背景：default=默认（色块/线框），liquid=液态玻璃。 */
    tileBgStyle: String = NevisConfig.QS_TILE_BG_DEFAULT,
    /** 液态玻璃调节参数（仅 tileBgStyle=liquid 时生效）。 */
    glassLook: QSLiquidGlassLook = QSLiquidGlassLook.DEFAULT,
    /** 宿主模式真实系统亮度 State（0..1）；读取下推到亮度条子组件，拖动不重组磁贴网格。 */
    brightnessState: State<Float>? = null,
    /** 宿主模式亮度拖动回调。 */
    onBrightnessChange: ((Float) -> Unit)? = null,
    /** 宿主模式真实音量 State（0..1）；读取下推到 2×2 指示器子组件。 */
    volumeState: State<Float>? = null,
    /** 宿主模式音量拖动回调。 */
    onVolumeChange: ((Float) -> Unit)? = null,
    /** 音量条进入/离开组合时通知宿主，驱动按需惰性监听链路的注册与注销。 */
    onVolumeCardMounted: ((Boolean) -> Unit)? = null,
    /** 宿主模式当前媒体播放信息 State；读取下推到媒体卡片子组件。 */
    mediaState: State<QSStyleMediaData?>? = null,
    /** 宿主模式媒体控制动作：play / pause / next / prev。 */
    onMediaAction: ((String) -> Unit)? = null,
    /** 宿主模式点击媒体卡片正文（非三键）展开媒体详情空壳；null 表示禁用。 */
    onMediaDetailClick: (() -> Unit)? = null,
    /** 宿主模式上报媒体卡片矩形（Compose root 坐标），供详情卡片容器变换起点。 */
    onMediaBounds: ((Rect) -> Unit)? = null,
    /** 宿主模式上报亮度/音量轨道矩形（窗口坐标），由 View 层唯一仲裁触摸。 */
    onSliderZones: ((List<androidx.compose.ui.geometry.Rect>) -> Unit)? = null,
    /** 宿主模式上报每个磁贴的屏幕矩形，供详细卡片从磁贴原位展开/收起。 */
    onTileBounds: ((String, android.graphics.Rect) -> Unit)? = null,
    /** 宿主模式系统状态栏图标集合（slot/类型/级别/兜底 Drawable），由 Hook 侧实时同步。 */
    statusIcons: State<List<QSStyleStatusIcon>>? = null,
    /** 用户提供的状态栏图标 overlay 资源（com.android.systemui.overlay）。 */
    overlayResources: android.content.res.Resources? = null,
    /** NevisQS 展开动画进度 State（0..1）；null 表示不启用逐层控制（默认 type），读取下推到 graphicsLayer。 */
    revealState: State<Float?>? = null,
    /** 兼容保留：拉出/收起现已统一到同一线性时间轴与同一逐层映射，不再按方向分叉。 */
    revealExpanding: State<Boolean>? = null,
) {
    // 候选严格以 SystemUI 动态同步的真实入口为准；仅 App 内预览模式（无宿主同步）才用静态默认布局。
    val allowedIds = remember(strings, colors) {
        strings.availableTileIds.ifEmpty {
            if (colors == null) NEVIS_QS_TILE_BY_ID.keys.toList() else emptyList()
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

    // 候选磁贴的临时顺序：只在编辑态内拖拽重排时更新，不写回 ConfigStore，
    // 退出编辑态立即丢弃，下次进入恢复系统探测的默认顺序。
    val availableBase = remember(strings.availableTileIds, tileIds) {
        strings.availableTileIds.filterNot { it in tileIds }
    }
    var candidateOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    val available = remember(availableBase, candidateOrder) {
        if (candidateOrder.isEmpty()) availableBase
        else {
            val keep = availableBase.toSet()
            candidateOrder.filter { it in keep } + availableBase.filterNot { it in candidateOrder }
        }
    }
    val currentAvailable by rememberUpdatedState(available)
    val candidateMotions = remember { mutableStateMapOf<String, QsTileBoundsMotion>() }
    /** 候选区跟手位移：每帧直接写 State（零协程），松手由 candidateDragSettle 弹簧归位。 */
    var candidateDragOffset by remember { mutableStateOf(Offset.Zero) }
    val candidateDragSettle = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var candidateDraggingId by remember { mutableStateOf<String?>(null) }
    var candidateSettleSpec by remember { mutableStateOf<String?>(null) }

    val pc = if (colors == null) animPreviewColors() else null
    // 预览模式亮度 State：与宿主模式统一走 State<Float>，让滑块在 Canvas 绘制阶段读值，
    // 拖动时只重绘 Canvas，不触发整棵 QS 面板重组。
    val brightnessLocal = remember { mutableFloatStateOf(0.62f) }
    val volumeLocal = remember { mutableFloatStateOf(0.5f) }
    var brightness by brightnessLocal
    val scope = rememberCoroutineScope()
    var draggingId by remember { mutableStateOf<String?>(null) }
    /** 桌面式拖拽：被拖磁贴相对手指的实时位移与放大；MOVE 直接写 State，零协程重建。 */
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    /** 松手归位动画载体：与跟手 State 分离，避免每帧 MOVE 走 Animatable 的挂起调度。 */
    val dragSettle = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    /** 松手后的归位动画进行中：保留被拖磁贴的抬升图层直到位移收敛。 */
    var settleSpec by remember { mutableStateOf<String?>(null) }
    val dragScale by animateFloatAsState(
        targetValue = if (draggingId != null || settleSpec != null) 1.18f else 1f,
        animationSpec = MotionScheme.expressive().fastSpatialSpec<Float>(),
        label = "qs_tile_drag_scale",
    )
    /** 编辑态长按原地松手后进入「尺寸调整待命」的磁贴：边框高亮 + 右下角伸长手柄。 */
    var selectedSpec by remember { mutableStateOf<String?>(null) }
    /** 正在拖动手柄改尺寸的磁贴：尺寸走弹簧补间，手柄实时跟手。 */
    var resizingSpec by remember { mutableStateOf<String?>(null) }
    /** 手柄跟手的绝对中心坐标（px）：每帧直接写 State，跨格重排时手柄不跳动。 */
    var resizeHandleCenter by remember { mutableStateOf(Offset.Unspecified) }
    /** 恢复默认布局二次确认弹窗显示态。 */
    var showResetConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(editing) {
        if (!editing) {
            showResetConfirm = false
            selectedSpec = null
            resizingSpec = null
            resizeHandleCenter = Offset.Unspecified
            draggingId = null
            settleSpec = null
            // 候选拖拽顺序仅编辑态内有效，退出即丢弃，不做持久化
            candidateOrder = emptyList()
            candidateMotions.clear()
            candidateDraggingId = null
            candidateSettleSpec = null
            dragOffset = Offset.Zero
            candidateDragOffset = Offset.Zero
            dragSettle.stop()
            candidateDragSettle.stop()
        }
    }
    fun settleDragOffset(released: String) {
        scope.launch {
            dragSettle.snapTo(dragOffset)
            dragSettle.animateTo(Offset.Zero, MotionScheme.expressive().fastSpatialSpec<Offset>()) {
                if (settleSpec == released) dragOffset = this.value
            }
            if (settleSpec == released) settleSpec = null
        }
    }
    fun settleCandidateDragOffset(released: String) {
        scope.launch {
            candidateDragSettle.snapTo(candidateDragOffset)
            candidateDragSettle.animateTo(
                Offset.Zero,
                MotionScheme.expressive().fastSpatialSpec<Offset>(),
            ) {
                if (candidateSettleSpec == released) candidateDragOffset = this.value
            }
            if (candidateSettleSpec == released) candidateSettleSpec = null
        }
    }
    var localActiveIds by remember {
        mutableStateOf(NEVIS_QS_TILE_CATALOG.filter { it.defaultOn }.map { it.id }.toSet())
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
    // Compose 兄弟层液态玻璃：新帧或磁贴几何变化只调用 GlassDrawNode.invalidateDraw()
    // 标脏本绘制节点，不写 Compose State，避免下拉/收起动画期间每帧触发整棵 QS 面板重组。
    // 所有玻璃磁贴与磁贴内容共用本 ComposeView 的同一帧 Canvas，编辑态缩放 / 逐层动画 /
    // 滚动位移自动同步，无需独立全屏蒙版 View 与跨 View 坐标换算。
    val glassOwner = LocalView.current
    val glassDrawNode = remember { GlassDrawNode() }
    DisposableEffect(glassOwner) {
        val listener = {
            if (glassDrawNode.isAttached) {
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    glassDrawNode.invalidateDraw()
                } else {
                    // capture 在 worker 线程 publish 时也会回调，切回主线程再失效 Draw 节点
                    glassOwner.post { if (glassDrawNode.isAttached) glassDrawNode.invalidateDraw() }
                }
            }
        }
        QSLiquidGlassBackdrop.addFrameListener(listener)
        onDispose { QSLiquidGlassBackdrop.removeFrameListener(listener) }
    }
    // 宿主模式动画由外层 View 硬件层驱动，省掉一个整屏合成层
    val hostMotion = if (expansionState != null) Modifier else Modifier.graphicsLayer {
        alpha = p
        // 下拉时从上往下淡入：起始在上方（-16dp），随进度回到 0
        translationY = -(1f - p) * 16.dp.toPx()
    }
    // NevisQS 逐层磁贴动画：滚动容器与行不动，直接改每个磁贴的位移 + 1/2 尺寸缩放 + 渐显。
    // 起始态等效于整面板以右上角 (W,0) 锚定 0.5× 缩小且保持原排列，逐磁贴换算成位移向量；
    // 绘制超出滚动容器时由 View 层 clipChildren=false 放行。
    // 布局坐标只在首次布局写入，动画每帧只在 graphicsLayer 绘制阶段读取，零重组。
    var panelOrigin by remember { mutableStateOf(Offset.Zero) }
    var panelWidthPx by remember { mutableFloatStateOf(0f) }
    val tileCenters = remember { mutableStateMapOf<String, Offset>() }
    val recordTileCenter: (String, androidx.compose.ui.layout.LayoutCoordinates) -> Unit =
        { key, coords ->
            // 编辑态关闭逐层 reveal 动画，不读 tileCenters；
            // ★ 逐层动画在播时同样冻结坐标缓存：boundsInRoot() 包含 graphicsLayer 的
            //   缩放/平移，动画期间每帧写入 tileCenters 会与 revealTile 的绘制变换形成
            //   自反馈（逐帧 state 失效 + 布局回调），是 HyperOS 下拉卡顿的直接原因。
            //   布局本身不动，静止态缓存的锚点即为正确值，动画结束自然恢复上报。
            val animating = revealState?.value?.let { it > 0f && it < 1f } == true
            if (!editing && !animating) {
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
        ((widthDp - 48f) / NEVIS_QS_COLUMNS * 0.33f).dp.coerceIn(28.dp, 48.dp)
    }
    val sourceCount = tiles?.size ?: tileIds.count { it !in NevisConfig.QS_SPECIAL_SPECS }
    val maxLayer = (sourceCount + NEVIS_QS_COLUMNS - 1) / NEVIS_QS_COLUMNS + 1
    val expandStagger = minOf(
        NevisQsShadeAnim.EXPAND_STAGGER_MS,
        NevisQsShadeAnim.EXPAND_MS * 0.35f / maxLayer.coerceAtLeast(1),
    )
    val expandLayerDuration = (NevisQsShadeAnim.EXPAND_MS - maxLayer * expandStagger)
        .coerceAtLeast(1f)
    // 只有逐层动画真正在播（0 < r < 1）时才挂 graphicsLayer：
    // 默认 type（null）与动画端点（0f/1f）完全不挂层，避免 18+ 个空/静止 RenderNode
    // 常驻参与 shade 0→1 的逐帧合成。derivedStateOf 只在布尔结果翻转时重组，不随帧重组。
    val useRevealLayers by remember(revealState) {
        derivedStateOf { revealState?.value?.let { it > 0f && it < 1f } == true }
    }
    // reveal 变换的唯一公式：磁贴 graphicsLayer 与玻璃层 Draw 阶段共用同一份计算，
    // 保证动画期间每个磁贴的玻璃严格跟随缩放/位移/淡入，且不写任何 Compose State（零重组）。
    val revealScratch = remember { FloatArray(4) }
    val revealXform: (String, Int, FloatArray) -> Unit = { key, layer, out ->
        val state = revealState
        if (editing || state == null) {
            out[0] = 1f; out[1] = 0f; out[2] = 0f; out[3] = 1f
        } else {
            val rs = state.value ?: 1f
            val expanding = revealExpanding?.value == true
            val (motion, opacity) = if (expanding) {
                // 展开：rs 为线性时间进度（0→1），每层错开 expandStagger 毫秒；
                // 位移/缩放对局部线性时间完整套用 ease-out（快→慢），
                // 不透明度按动画进度线性渐变，最后一层在 rs=1 时恰好到位。
                val linear = (
                    (rs * NevisQsShadeAnim.EXPAND_MS - layer * expandStagger) /
                        expandLayerDuration
                    ).coerceIn(0f, 1f)
                NevisQsShadeAnim.EXPAND_INTERPOLATOR.getInterpolation(linear) to linear
            } else {
                // 收起：独立 ValueAnimator 沿 COLLAPSE_INTERPOLATOR 从 from→0，
                // rs 即剩余归一化时间，按 COLLAPSE_MS 映射到原逐层 stagger/duration 时间轴
                val local = (
                    (rs * NevisQsShadeAnim.COLLAPSE_MS - layer * NevisQsShadeAnim.LAYER_STAGGER_MS) /
                        NevisQsShadeAnim.LAYER_DURATION_MS
                    ).coerceIn(0f, 1f)
                local to local
            }
            val inv = 1f - motion
            out[0] = NevisQsShadeAnim.START_SCALE +
                (1f - NevisQsShadeAnim.START_SCALE) * motion
            val center = tileCenters[key]
            val w = panelWidthPx
            if (center != null && w > 0f) {
                val k = inv * (1f - NevisQsShadeAnim.START_SCALE)
                out[1] = k * (w - (center.x - panelOrigin.x))
                out[2] = -k * (center.y - panelOrigin.y)
            } else {
                out[1] = 0f; out[2] = 0f
            }
            out[3] = opacity
        }
    }
    /** 玻璃层 Draw 阶段调用：把当前帧 reveal 变换写入对应 GlassTile（无状态写入、零重组）。 */
    val revealInto: (String, Int, QSLiquidGlassBackdrop.GlassTile) -> Unit = { key, layer, gt ->
        val state = revealState
        // 直接读原始 State 而非 derivedStateOf：Draw 阶段 derivedStateOf 的快照隔离
        // 会让玻璃层读到上一帧的动画判定，表现为位移/缩放慢磁贴一拍。
        if (editing || state == null || state.value?.let { it > 0f && it < 1f } != true) {
            gt.scaleX = 1f; gt.scaleY = 1f
            gt.translationX = 0f; gt.translationY = 0f
            gt.contentAlpha = 1f
        } else {
            revealXform(key, layer, revealScratch)
            gt.scaleX = revealScratch[0]; gt.scaleY = revealScratch[0]
            gt.translationX = revealScratch[1]; gt.translationY = revealScratch[2]
            gt.contentAlpha = revealScratch[3]
        }
    }
    val revealTile: (String, Int) -> Modifier = { key, layer ->
        val state = revealState
        // 常驻轻量 graphicsLayer（静止态为 identity、clip=false，HWUI 不分配离屏层），
        // 与玻璃层 revealInto 使用完全相同的原始 revealState 判定与 revealXform 公式：
        // 绝不经 useRevealLayers(derivedStateOf) 决定是否挂层，derivedStateOf 的快照隔离
        // 会让磁贴图形层在动画首/尾帧比玻璃层早一帧挂上或撤掉（下拉慢一拍、收起快一拍）。
        // 编辑态关闭逐层动画偏移，保证拖拽落点与磁贴实际位置一致。
        if (editing || state == null) Modifier else Modifier.graphicsLayer {
            clip = false
            val rs = state.value
            if (rs == null || rs <= 0f || rs >= 1f) {
                alpha = 1f; scaleX = 1f; scaleY = 1f
                translationX = 0f; translationY = 0f
            } else {
                revealXform(key, layer, revealScratch)
                alpha = revealScratch[3]
                scaleX = revealScratch[0]
                scaleY = revealScratch[0]
                translationX = revealScratch[1]
                translationY = revealScratch[2]
                transformOrigin = TransformOrigin.Center
            }
        }
    }
    // 编辑态「已加入 ↔ 候选」跨容器飞行由独立 flyCard 显式补间完成；
    // 不再常驻 SharedTransitionLayout / sharedElement 追踪（编辑态拖拽热路径零额外布局节点）。
    run {
        // 点击增删的跨区域连贯位移动画：由独立的补间飞行卡片完成从起点矩形到终点矩形的平滑过渡。
        var flyCard by remember { mutableStateOf<QsFlyCard?>(null) }
        var pendingFly by remember { mutableStateOf<Pair<String, Rect>?>(null) }
        var flyLayerOrigin by remember { mutableStateOf(Offset.Zero) }
        /** 候选区相对飞行图层的原点：仅在容器位置变化时更新，避免每个候选磁贴每帧写 stateMap。 */
        var candidateGridOrigin by remember { mutableStateOf(Offset.Zero) }
        val tileRects = remember { mutableStateMapOf<String, Rect>() }
        val candidateRects = remember { mutableStateMapOf<String, Rect>() }
        fun armFly(spec: String, from: Rect) {
            if (from.width <= 0f || from.height <= 0f) return
            // 清掉上一次飞行残留的目标矩形，确保只接受本次布局完成后的新坐标
            tileRects.remove(spec)
            candidateRects.remove(spec)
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
        run {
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
            .onGloballyPositioned { coords ->
                val o = coords.positionInRoot()
                if (glassDrawNode.layerOriginX != o.x || glassDrawNode.layerOriginY != o.y) {
                    glassDrawNode.layerOriginX = o.x
                    glassDrawNode.layerOriginY = o.y
                    if (glassDrawNode.isAttached) glassDrawNode.invalidateDraw()
                }
            }
            // 帧/几何变化由 GlassDrawNode.invalidateDraw() 标脏，不写 Compose State；
            // 动画 State 则在 Draw 阶段直接订阅，由 Compose 自身在同一帧标脏本 DrawNode。
            .glassDraw(glassDrawNode) {
                // ★ 必须无条件读取原始 revealState / revealExpanding，不能放进条件分支：
                //   QSLiquidGlassComposeLayer.draw() 在无背景帧时会提前返回，若只在其中
                //   间接读 State，父 DrawNode 就未注册依赖，只能等手动 invalidateDraw，
                //   与磁贴 graphicsLayer 的 State 失效不在同一帧 → 分离（下拉慢、收起快）。
                revealState?.value
                revealExpanding?.value
                drawIntoCanvas { canvas ->
                    QSLiquidGlassComposeLayer.draw(
                        c = canvas.nativeCanvas,
                        composeView = glassOwner,
                        layerOriginX = glassDrawNode.layerOriginX,
                        layerOriginY = glassDrawNode.layerOriginY,
                        canvasWidth = size.width,
                        canvasHeight = size.height,
                        look = glassLook,
                        density = density,
                        // HyperOS 逐层 reveal 动画期间，每个 GlassTile 在 Draw 阶段通过
                        // revealInto 精确套用同帧 graphicsLayer 缩放/位移/淡入，玻璃随磁贴同步
                        liquidEnabled = tileBgStyle == NevisConfig.QS_TILE_BG_LIQUID,
                    )
                }
            }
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
                                    // 只有宿主控制中心编辑态（onResetLayout != null）可以恢复默认布局；
                                    // 模块界面预览不得借 currentOnLayoutChange 把 DEFAULT 写回配置。
                                    onResetLayout?.invoke()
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
            // Amalor 连通宽度按压：按磁贴块统一驱动，点击只影响被按行及其中参与挤压的
            // 跨行磁贴本体，未涉及的行完全静止（无挤压、无位移）。
            val pressEnabled = tilePressEffect == NevisConfig.QS_TILE_PRESS_AMALOR
            val densityPx = LocalDensity.current.density
            // 布局重排后随 placed 重建协调器，清空旧弹簧，避免残留状态。
            // 协调器是普通对象，写入 HashMap 不触发 Snapshot 重组，按压零重组。
            val pressCoordinator = remember(placed, pressEnabled) {
                QsTilePressCoordinator()
            }
            DisposableEffect(pressCoordinator, pressEnabled) {
                val active = pressCoordinator
                if (!pressEnabled) active.dispose()
                onDispose { active.dispose() }
            }
            // 每行完整覆盖 4 列的块列表：跨行延伸块（ownerRow != r）由起始行统一驱动，
            // 但可作为邻居吸收本行挤压；仅内置 2×2 卡不可吸收。
            val rowBlocks = remember(placed, gridRowCount) {
                (0 until gridRowCount).associateWith { r ->
                    val blocks = ArrayList<PressBlock>()
                    var c = 0
                    while (c < NEVIS_QS_COLUMNS) {
                        val holder = placed.firstOrNull { t ->
                            t.row <= r && r < t.row + t.entry.rows &&
                                t.col <= c && c < t.col + t.entry.cols
                        }
                        if (holder == null) { c++; continue }
                        val end = (holder.col + holder.entry.cols).coerceAtMost(NEVIS_QS_COLUMNS)
                        val special = holder.entry.spec in NevisConfig.QS_SPECIAL_SPECS
                        blocks.add(
                            PressBlock(
                                col = holder.col,
                                cols = end - holder.col,
                                ownerRow = holder.row,
                                spec = holder.entry.spec,
                                deformable = holder.row == r && !special,
                                absorbable = !special,
                            ),
                        )
                        c = end
                    }
                    blocks
                }
            }
            val spacing = 8.dp
            val editPalette = colors ?: pc!!.toQSStyleColors()
            val gridContext = LocalContext.current
            val gridViewConfig = android.view.ViewConfiguration.get(gridContext)
            val gridTouchSlop = gridViewConfig.scaledTouchSlop.toFloat()
            // 对齐系统长按超时（Settings.System "long_press_timeout"，默认 400ms）：
            // 220ms 太短，手指按在磁贴上缓慢起手滚动时会被长按抢占，拖走磁贴而不是滚列表。
            val gridLongPressMs = runCatching {
                android.provider.Settings.System.getLong(
                    gridContext.contentResolver,
                    "long_press_timeout",
                    400L,
                )
            }.getOrDefault(400L).coerceIn(300L, 600L)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cell = (maxWidth - spacing * (NEVIS_QS_COLUMNS - 1)) / NEVIS_QS_COLUMNS
                val step = cell + spacing
                val gridHeight = cell * gridRowCount + spacing * (gridRowCount - 1)
                pressCoordinator.setGeometry(cell.value * densityPx, spacing.value * densityPx)
                fun motionFor(spec: String, cols: Int): TilePressMotion =
                    pressCoordinator.motionFor(spec, cols)
                /** 按压协调：按磁贴块下发 (宽度变化 dw, 左边缘位移 dx)，
                 *  跨行磁贴在所有覆盖行共用同一形变（整体矩形上下不撕裂），
                 *  未参与本次按压的行完全静止（无挤压、无位移）。 */
                fun triggerTilePress(p: PlacedTile) {
                    if (!pressEnabled || p.entry.spec in NevisConfig.QS_SPECIAL_SPECS) return
                    val cellPx = cell.value * densityPx
                    val spacingPx = spacing.value * densityPx
                    val lastRow = (p.row + p.entry.rows).coerceAtMost(gridRowCount)
                    val endCol = (p.col + p.entry.cols).coerceAtMost(NEVIS_QS_COLUMNS)
                    fun clickGrowth(d: FloatArray): Float {
                        var s = 0f
                        for (i in p.col until endCol) s += d[i]
                        return s
                    }
                    val rawByRow = HashMap<Int, FloatArray>()
                    for (r in p.row until lastRow) {
                        rawByRow[r] = connectedPressDeltas(
                            p.col, p.entry.cols, rowBlocks[r].orEmpty(),
                            cellPx, spacingPx, densityPx,
                        )
                    }
                    // ★ 1×2 等跨行磁贴是一个整体矩形：所有覆盖行的扩张量必须完全相同，
                    //   取各行实际可吸收量的最小值并等比缩放，否则上/下半部分宽度撕裂，
                    //   表现为右下角磁贴按压动画方向异常。等比缩放保持每行总宽守恒。
                    val uniform = (p.row until lastRow).minOf { r ->
                        maxOf(0f, clickGrowth(rawByRow[r] ?: FloatArray(NEVIS_QS_COLUMNS)))
                    }
                    if (uniform > 0f) {
                        for (r in p.row until lastRow) {
                            val d = rawByRow[r] ?: continue
                            val s = clickGrowth(d)
                            if (s > uniform) {
                                val k = uniform / s
                                for (i in d.indices) d[i] *= k
                            }
                        }
                    }
                    // 逐行把列宽变化换算成每个磁贴块的 (dw, dx)，按 spec 汇总：
                    // 跨行磁贴以起始行目标为准，确保整块刚性一致。
                    val targets = HashMap<String, Pair<Float, Float>>()
                    for (r in p.row until lastRow) {
                        val rowDelta = rawByRow[r] ?: continue
                        var shift = 0f
                        for (block in rowBlocks[r].orEmpty()) {
                            val end = (block.col + block.cols).coerceAtMost(NEVIS_QS_COLUMNS)
                            var dw = 0f
                            for (i in block.col until end) dw += rowDelta[i]
                            // 固定锚定的图形层：左边缘不动，宽度按 dw 缩放，dx 为本行左侧累计
                            if (!targets.containsKey(block.spec)) targets[block.spec] = dw to shift
                            shift += dw
                        }
                    }
                    // 未参与按压的行不在 targets 中，弹簧保持静止（无挤压、无位移）
                    pressCoordinator.applyTargets(targets)
                }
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
                            val longPressMs = gridLongPressMs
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
                                    // 矩形索引：只在布局跨格（currentPlaced 引用变化）时重建一次，
                                    // 避免每帧 MOVE 反复线性扫描 + 重复乘法计算命中矩形。
                                    var indexedPlaced = currentPlaced
                                    var rectBySpec: Map<String, Rect> = emptyMap()
                                    var rectList: List<Pair<String, Rect>> = emptyList()
                                    fun refreshRectIndex() {
                                        val src = currentPlaced
                                        if (src === indexedPlaced && rectBySpec.isNotEmpty()) return
                                        indexedPlaced = src
                                        rectBySpec = src.associate { p ->
                                            val l = p.col * stepPx
                                            val t = p.row * stepPx
                                            p.entry.spec to Rect(
                                                l, t,
                                                l + p.entry.cols * cellPx + spacingPx * (p.entry.cols - 1),
                                                t + p.entry.rows * cellPx + spacingPx * (p.entry.rows - 1),
                                            )
                                        }
                                        rectList = rectBySpec.toList()
                                    }
                                    refreshRectIndex()
                                    fun rectOf(spec: String?): Rect = if (spec == null) Rect.Zero
                                        else rectBySpec[spec] ?: Rect.Zero
                                    fun centerOf(spec: String?): Offset = rectOf(spec).center
                                    fun resizeHit(pos: Offset): Boolean {
                                        val r = rectOf(selectedSpec)
                                        if (r == Rect.Zero) return false
                                        val hx = r.right - handlePx
                                        val hy = r.bottom - handlePx
                                        return pos.x >= hx && pos.x <= hx + handlePx * 2.5f &&
                                            pos.y >= hy && pos.y <= hy + handlePx * 2.5f
                                    }
                                    /** 命中 pos 所在格位的磁贴；多尺寸磁贴按实际占位矩形判断。 */
                                    fun specAtPos(pos: Offset): String? {
                                        if (size.width <= 0) return null
                                        return rectList.firstOrNull { (_, r) ->
                                            pos.x >= r.left && pos.x <= r.right &&
                                                pos.y >= r.top && pos.y <= r.bottom
                                        }?.first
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
                                    // 手柄拖拽起点的磁贴矩形：跟随位移以此为基准，不受重排影响
                                    val anchorRect = if (handleMode) rectOf(selectedSpec) else Rect.Zero
                                    var armed = handleMode
                                    var draggedSpec: String? = null
                                    var grabOffset = Offset.Zero
                                    var moved = false
                                    if (armed) onDragActiveChange?.invoke(true)
                                    if (handleMode) resizingSpec = selectedSpec
                                    var finished = false
                                    // 记录本次手势从 DOWN 起的最大位移：父级 ScrollView 拦截滚动后
                                    // 向 Compose 派发的 ACTION_CANCEL 会被映射成 Release，且坐标可能
                                    // 归位到 DOWN 附近；只比较最后一帧位置会把滚动误判成点击。
                                    // 以全程最大位移为准即可稳定区分「滚动」与「原地轻点」。
                                    var maxTravel = 0f
                                    // 拖拽视觉位置：真实 MOVE 到达时取 change.position（已含滚动位移）；
                                    // 边缘自动滚动的帧间没有 MOVE，则按实际滚动 dy 手动累加。
                                    var visualDragPos = downPos
                                    var autoScrollJob: Job? = null
                                    val edgeScroll = onEdgeAutoScroll
                                    /** 统一处理拖拽落点：浮起卡片跟手 + 插入目标重排。 */
                                    fun applyDragAt(pos: Offset, id: String) {
                                        refreshRectIndex()
                                        // 直接写 State：每帧 MOVE 不再新建协程、不走 Animatable 挂起调度
                                        dragOffset = pos - grabOffset - centerOf(id)
                                        val targetSpec = specAtPos(pos)
                                        val entries = currentEntries
                                        val from = entries.indexOfFirst { it.spec == id }
                                        val to = entries.indexOfFirst { it.spec == targetSpec }
                                        if (moved && from >= 0 && to >= 0 && from != to) {
                                            val reordered = entries.toMutableList().apply { add(to, removeAt(from)) }
                                            currentOnLayoutChange(formatTileEntries(reordered))
                                        }
                                    }
                                    // 独立定时器触发长按：手指静止时不会再有 MOVE 事件，
                                    // 仅靠事件循环判断时间会导致长按永不触发、抬手被当成点击。
                                    val longPressJob = scope.launch {
                                        delay(longPressMs)
                                        if (finished || armed || handleMode) return@launch
                                        if (maxTravel > touchSlop) return@launch
                                        if (QsEditTouchArbiter.isScrolling()) return@launch
                                        val spec = specAtPos(downPos)
                                        if (spec != null) {
                                            armed = true
                                            draggedSpec = spec
                                            draggingId = spec
                                            // 记住手指相对磁贴中心的抓握点：浮起瞬间不跳，
                                            // 重排后仍保持抓握点不变，彻底消除长按后的偏移。
                                            grabOffset = downPos - centerOf(spec)
                                            settleSpec = null
                                            dragOffset = Offset.Zero
                                            onDragActiveChange?.invoke(true)
                                            // 长按浮起后启动边缘自动滚动：手指停在滚动容器上/下侧热区时
                                            // 逐帧缓慢滚动，并同步修正浮起卡片的落点与插入目标。
                                            if (edgeScroll != null) {
                                                autoScrollJob = scope.launch {
                                                    var lastFrameNs = 0L
                                                    while (isActive) {
                                                        val now = withFrameNanos { it }
                                                        val dtSec = if (lastFrameNs == 0L) 0f
                                                            else ((now - lastFrameNs) / 1_000_000_000f)
                                                                .coerceIn(0f, 0.05f)
                                                        lastFrameNs = now
                                                        val id = draggedSpec ?: continue
                                                        if (!armed || !moved || finished) continue
                                                        val dy = edgeScroll(visualDragPos.y, dtSec)
                                                        if (dy == 0) continue
                                                        visualDragPos += Offset(0f, dy.toFloat())
                                                        applyDragAt(visualDragPos, id)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    try {
                                    while (!finished) {
                                        // 父级 ScrollView 一旦确认接管滚动，立即放弃本次手势：
                                        // 不长按、不拖拽、不做点击增删，滚动完全交还容器。
                                        if (QsEditTouchArbiter.isScrolling()) {
                                            if (armed) {
                                                onDragActiveChange?.invoke(false)
                                                resizingSpec = null
                                                resizeHandleCenter = Offset.Unspecified
                                                draggingId = null
                                                val released = draggedSpec
                                                if (released != null) {
                                                    settleSpec = released
                                                    settleDragOffset(released)
                                                }
                                            }
                                            finished = true
                                            break
                                        }
                                        val ev = awaitPointerEvent()
                                        val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        maxTravel = maxOf(
                                            maxTravel,
                                            (change.position - downPos).getDistance(),
                                        )
                                        if (!change.pressed) {
                                            if (armed) {
                                                change.consume()
                                                onDragActiveChange?.invoke(false)
                                                resizingSpec = null
                                                resizeHandleCenter = Offset.Unspecified
                                                val released = draggedSpec
                                                draggingId = null
                                                if (released != null) {
                                                    settleSpec = released
                                                    if (!handleMode) {
                                                        // 长按浮起后原地松手 → 选中并显示伸长手柄；
                                                        // 拖动松手 → 取消待命态，由共享元素弹簧完成落位。
                                                        selectedSpec = if (moved) null else released
                                                    }
                                                    settleDragOffset(released)
                                                }
                                            } else if (!QsEditTouchArbiter.isScrolling() &&
                                                ev.type == PointerEventType.Release &&
                                                maxTravel < touchSlop
                                            ) {
                                                // 编辑态普通点击：统一处理增删 / 选中。
                                                // 必须是真实抬手、父级未接管滚动且全程未超 touchSlop，
                                                // 杜绝父级 ScrollView 拦截滚动后归位坐标误判点击。
                                                val spec = specAtPos(downPos)
                                                if (spec != null) {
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
                                            if (maxTravel > touchSlop) {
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
                                                NEVIS_QS_COLUMNS - anchorCol,
                                            )
                                            // 以「按下时的磁贴右下角 + 手指位移」为准，消除命中区宽于手柄
                                            // 带来的抓握点偏差；手柄中心严格跟手，半格即跨格切换。
                                            val delta = change.position - downPos
                                            val desiredRight = (anchorRect.right + delta.x).coerceIn(
                                                originX + cellPx,
                                                originX + maxCols * stepPx - spacingPx,
                                            )
                                            val desiredBottom = (anchorRect.bottom + delta.y).coerceIn(
                                                originY + cellPx,
                                                originY + QS_TILE_MAX_SPAN * stepPx - spacingPx,
                                            )
                                            resizeHandleCenter = Offset(
                                                desiredRight - handlePx / 2f,
                                                desiredBottom - handlePx / 2f,
                                            )
                                            val wantCols = ((desiredRight - originX + spacingPx) / stepPx)
                                                .roundToInt().coerceIn(1, maxCols)
                                            val wantRows = ((desiredBottom - originY + spacingPx) / stepPx)
                                                .roundToInt().coerceIn(1, QS_TILE_MAX_SPAN)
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
                                            // 真实 MOVE 坐标已反映最近一次自动滚动的容器位移，重置视觉位置避免重复累加
                                            visualDragPos = change.position
                                            applyDragAt(visualDragPos, id)
                                        }
                                    }
                                    } finally {
                                        longPressJob.cancel()
                                        autoScrollJob?.cancel()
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
                            // 拖拽移动 / 松手归位期间位置直接 snap（零协程、零弹簧争抢）；
                            // 手柄改尺寸与点击增删后的整理补位启用位置 + 尺寸弹簧动画。
                            // 编辑态固定使用同一条 qsAnimatedBounds 布局链，不随手势状态切换
                            // Modifier 树结构，避免选中进入尺寸待命态时 LayoutNode 突变引发崩溃。
                            val activeEditGesture = draggingId != null || settleSpec != null
                            val animateBounds = editing && boundsMotion != null && !activeEditGesture
                            LaunchedEffect(
                                animateBounds, p.col, p.row, entry.cols, entry.rows, cell, densityPx,
                            ) {
                                boundsMotion?.update(targetRect, scope, animated = animateBounds)
                            }
                            val dragMotion = if (isDragged) {
                                Modifier
                                    .zIndex(80f)
                                    .graphicsLayer {
                                        scaleX = dragScale
                                        scaleY = dragScale
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                        shadowElevation = 18.dp.toPx()
                                        clip = false
                                    }
                            } else Modifier
                            val baseLayout = if (editing && boundsMotion != null) {
                                Modifier.qsAnimatedBounds(boundsMotion, targetRect)
                            } else {
                                Modifier.offset(x = step * p.col, y = step * p.row).size(tileW, tileH)
                            }
                            // 仅在跨容器飞行真正进行时给对应磁贴挂 alpha 图层；
                            // 稳态 20+ 磁贴不再常驻空 RenderNode。
                            val hideForFly = flyCard?.spec == spec
                            val flyLocModifier = if (!editing) {
                                Modifier.onGloballyPositioned { recordTileCenter(spec, it) }
                            } else if (pendingFly != null) {
                                Modifier.onGloballyPositioned { coords ->
                                    val r = Rect(
                                        coords.positionInRoot() - flyLayerOrigin,
                                        Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                                    )
                                    if (tileRects[spec] != r) tileRects[spec] = r
                                }
                            } else Modifier
                            // 按压形变按磁贴块独立持有，跨行磁贴上下共用同一实例
                            val press = if (pressEnabled) motionFor(p.entry.spec, p.entry.cols) else null
                            Box(
                                baseLayout
                                    .zIndex(if (isSelected) 60f else (gridRowCount - p.row).toFloat())
                                    .then(revealTile(spec, p.row + 1))
                                    .then(dragMotion)
                                    // 飞行补间期间隐藏实体，由顶层 flyCard 独显，避免双影
                                    .then(if (hideForFly) Modifier.graphicsLayer { alpha = 0f } else Modifier)
                                    .then(flyLocModifier)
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
                                            onVolumeCardMounted = onVolumeCardMounted,
                                            onSliderZones = onSliderZones,
                                            editing = editing,
                                            bgInactiveOpacity = tileBgInactiveOpacity,
                                            bgActiveOpacity = tileBgActiveOpacity,
                                            glassEnabled = tileBgStyle == NevisConfig.QS_TILE_BG_LIQUID,
                                            glassRevealUpdate = { revealInto(spec, p.row + 1, it) },
                                        )
                                    } else {
                                        QSStyleMediaSlot(
                                            modifier = Modifier.fillMaxSize(),
                                            mediaState = mediaState,
                                            colors = colors,
                                            tileStyle = tileStyle,
                                            bgInactiveOpacity = tileBgInactiveOpacity,
                                            bgActiveOpacity = tileBgActiveOpacity,
                                            tileBgStyle = tileBgStyle,
                                            glassLook = glassLook,
                                            notPlayingLabel = strings.notPlayingLabel,
                                            onAction = onMediaAction,
                                            onDetailClick = onMediaDetailClick,
                                            onCardBounds = onMediaBounds,
                                            editing = editing,
                                            glassRevealUpdate = { revealInto(spec, p.row + 1, it) },
                                        )
                                    }
                                } else if (data != null) {
                                    NevisQsTile(
                                        data = data,
                                        glyph = NEVIS_QS_TILE_BY_ID[spec]?.glyph,
                                        previewIcon = strings.tileIcons[spec],
                                        colors = colors,
                                        tileStyle = tileStyle,
                                        m3eTileIcons = m3eTileIcons,
                                        overlayResources = overlayResources,
                                        iconSize = tileIconSize,
                                        rows = entry.rows,
                                        cols = entry.cols,
                                        selected = isSelected,
                                        pressMotion = press,
                                        cornerInactivePercent = cornerInactivePercent,
                                        cornerActivePercent = cornerActivePercent,
                                        bgInactiveOpacity = tileBgInactiveOpacity,
                                        bgActiveOpacity = tileBgActiveOpacity,
                                        tileBgStyle = tileBgStyle,
                                        glassLook = glassLook,
                                        onBounds = if (editing || useRevealLayers) null else onTileBounds?.let { cb -> { r -> cb(spec, r) } },
                                        // 编辑态尺寸补间每帧重测子树：跳过 tileOrigin/iconAbs 的
                                        // onGloballyPositioned 回调，编辑态点击由网格统一仲裁不需要热区
                                        skipBounds = editing || useRevealLayers,
                                        glassRevealUpdate = { revealInto(spec, p.row + 1, it) },
                                        dragging = draggingId == spec,
                                        // 编辑态已加入磁贴交出自身点击消费，由网格统一仲裁长按拖拽 /
                                        // 尺寸手柄 / 点击增删，避免 detectTapGestures 抢先消费 DOWN。
                                        clickEnabled = !editing,
                                        onClick = {
                                            triggerTilePress(p)
                                            if (tiles != null) {
                                                onTileClick?.invoke(spec)
                                            } else {
                                                localActiveIds = if (spec in localActiveIds) {
                                                    localActiveIds - spec
                                                } else localActiveIds + spec
                                            }
                                        },
                                        onDetailClick = {
                                            triggerTilePress(p)
                                            if (tiles != null) {
                                                onTileDetailClick?.invoke(spec)
                                                    ?: onTileClick?.invoke(spec)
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
                                            .graphicsLayer {
                                                if (resizingSpec == spec &&
                                                    resizeHandleCenter != Offset.Unspecified
                                                ) {
                                                    val hp = handleSize.toPx()
                                                    translationX =
                                                        resizeHandleCenter.x - (targetRect.right - hp / 2f)
                                                    translationY =
                                                        resizeHandleCenter.y - (targetRect.bottom - hp / 2f)
                                                }
                                            }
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
        // 候选项与上方已加入磁贴统一使用 NevisQsTile（4 列正方形 QS 磁贴）：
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
            val editSpacing = 8.dp
            val editContext = LocalContext.current
            val editTouchSlop = android.view.ViewConfiguration.get(editContext)
                .scaledTouchSlop.toFloat()
            val editLongPressMs = runCatching {
                android.provider.Settings.System.getLong(
                    editContext.contentResolver,
                    "long_press_timeout",
                    400L,
                )
            }.getOrDefault(400L).coerceIn(300L, 600L)
            val candidateDragScale by animateFloatAsState(
                targetValue = if (candidateDraggingId != null || candidateSettleSpec != null) 1.18f else 1f,
                animationSpec = MotionScheme.expressive().fastSpatialSpec<Float>(),
                label = "qs_candidate_drag_scale",
            )
            LaunchedEffect(available) {
                candidateMotions.keys.retainAll(available.toSet())
            }
            // 只列出 SystemUI 真实存在的 QSTile 入口（含第三方 custom(...)），
            // 不再混入 ROM 未提供的静态目录项；顺序可在编辑态内临时拖拽重排。
            if (available.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        strings.addTilesLabel,
                        style = previewLabelTextStyle(),
                        color = editPalette.iconTint,
                    )
                    val candRows = (available.size + NEVIS_QS_COLUMNS - 1) / NEVIS_QS_COLUMNS
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cell = (maxWidth - editSpacing * (NEVIS_QS_COLUMNS - 1)) / NEVIS_QS_COLUMNS
                        val step = cell + editSpacing
                        val gridHeight = cell * candRows + editSpacing * (candRows - 1)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(gridHeight)
                                .onGloballyPositioned { candidateGridOrigin = it.positionInRoot() - flyLayerOrigin }
                                // 候选区独立触摸仲裁：长按浮起拖拽重排 / 点击加入 / 交还滚动。
                                // 重排结果只写 candidateOrder（临时内存态），退出编辑态即丢弃。
                                .pointerInput(editing) {
                                    if (!editing) return@pointerInput
                                    val touchSlop = editTouchSlop
                                    val longPressMs = editLongPressMs
                                    val candSpacing = editSpacing.toPx()
                                    val candCell = (size.width - candSpacing * (NEVIS_QS_COLUMNS - 1)) /
                                        NEVIS_QS_COLUMNS
                                    val candStep = candCell + candSpacing
                                    fun centerOf(spec: String?): Offset {
                                        val idx = currentAvailable.indexOf(spec)
                                        if (idx < 0) return Offset.Zero
                                        return Offset(
                                            (idx % NEVIS_QS_COLUMNS) * candStep + candCell / 2f,
                                            (idx / NEVIS_QS_COLUMNS) * candStep + candCell / 2f,
                                        )
                                    }
                                    fun specAtPos(pos: Offset): String? {
                                        if (size.width <= 0 || candCell <= 0) return null
                                        val c = (pos.x / candStep).toInt().coerceIn(0, NEVIS_QS_COLUMNS - 1)
                                        val rows = ((currentAvailable.size + NEVIS_QS_COLUMNS - 1) /
                                            NEVIS_QS_COLUMNS).coerceAtLeast(1)
                                        val r = (pos.y / candStep).toInt().coerceIn(0, rows - 1)
                                        return currentAvailable.getOrNull(r * NEVIS_QS_COLUMNS + c)
                                    }
                                    awaitPointerEventScope {
                                        while (true) {
                                            val initial = awaitPointerEvent(
                                                androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                            )
                                            if (initial.type != PointerEventType.Press) continue
                                            val down = initial.changes.firstOrNull { it.pressed } ?: continue
                                            down.consume()
                                            val downPos = down.position
                                            var armed = false
                                            var draggedSpec: String? = null
                                            var grabOffset = Offset.Zero
                                            var moved = false
                                            var finished = false
                                            var maxTravel = 0f
                                            var visualDragPos = downPos
                                            var autoScrollJob: Job? = null
                                            val edgeScroll = onEdgeAutoScroll
                                            fun applyCandidateDragAt(pos: Offset, id: String) {
                                                candidateDragOffset = pos - grabOffset - centerOf(id)
                                                val targetSpec = specAtPos(pos)
                                                val list = currentAvailable
                                                val from = list.indexOf(id)
                                                val to = list.indexOf(targetSpec)
                                                if (moved && from >= 0 && to >= 0 && from != to) {
                                                    candidateOrder = list.toMutableList().apply {
                                                        add(to, removeAt(from))
                                                    }
                                                }
                                            }
                                            val longPressJob = scope.launch {
                                                delay(longPressMs)
                                                if (finished || armed) return@launch
                                                if (maxTravel > touchSlop) return@launch
                                                if (QsEditTouchArbiter.isScrolling()) return@launch
                                                val spec = specAtPos(downPos)
                                                if (spec != null) {
                                                    armed = true
                                                    draggedSpec = spec
                                                    candidateDraggingId = spec
                                                    grabOffset = downPos - centerOf(spec)
                                                    candidateSettleSpec = null
                                                    candidateDragOffset = Offset.Zero
                                                    onDragActiveChange?.invoke(true)
                                                    if (edgeScroll != null) {
                                                        autoScrollJob = scope.launch {
                                                            var lastFrameNs = 0L
                                                            while (isActive) {
                                                                val now = withFrameNanos { it }
                                                                val dtSec = if (lastFrameNs == 0L) 0f
                                                                    else ((now - lastFrameNs) / 1_000_000_000f)
                                                                        .coerceIn(0f, 0.05f)
                                                                lastFrameNs = now
                                                                val id = draggedSpec ?: continue
                                                                if (!armed || !moved || finished) continue
                                                                val dy = edgeScroll(visualDragPos.y, dtSec)
                                                                if (dy == 0) continue
                                                                visualDragPos += Offset(0f, dy.toFloat())
                                                                applyCandidateDragAt(visualDragPos, id)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            try {
                                                while (!finished) {
                                                    if (QsEditTouchArbiter.isScrolling()) {
                                                        if (armed) {
                                                            onDragActiveChange?.invoke(false)
                                                            candidateDraggingId = null
                                                            val released = draggedSpec
                                                            if (released != null) {
                                                                candidateSettleSpec = released
                                                                settleCandidateDragOffset(released)
                                                            }
                                                        }
                                                        finished = true
                                                        break
                                                    }
                                                    val ev = awaitPointerEvent()
                                                    val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    maxTravel = maxOf(
                                                        maxTravel,
                                                        (change.position - downPos).getDistance(),
                                                    )
                                                    if (!change.pressed) {
                                                        if (armed) {
                                                            change.consume()
                                                            onDragActiveChange?.invoke(false)
                                                            val released = draggedSpec
                                                            candidateDraggingId = null
                                                            if (released != null) {
                                                                candidateSettleSpec = released
                                                                settleCandidateDragOffset(released)
                                                            }
                                                        } else if (!QsEditTouchArbiter.isScrolling() &&
                                                            ev.type == PointerEventType.Release &&
                                                            maxTravel < touchSlop
                                                        ) {
                                                            val spec = specAtPos(downPos)
                                                            if (spec != null) {
                                                                change.consume()
                                                                val idx = currentAvailable.indexOf(spec)
                                                                val candSpacingPx = editSpacing.toPx()
                                                                val candCellPx = candStep - candSpacingPx
                                                                val cOrigin = candidateGridOrigin
                                                                val from = if (idx >= 0) {
                                                                    val l = cOrigin.x + (idx % NEVIS_QS_COLUMNS) * candStep
                                                                    val t = cOrigin.y + (idx / NEVIS_QS_COLUMNS) * candStep
                                                                    Rect(l, t, l + candCellPx, t + candCellPx)
                                                                } else Rect.Zero
                                                                armFly(spec, from)
                                                                val added = if (spec in NevisConfig.QS_SPECIAL_SPECS) {
                                                                    QsTileEntry(spec, 2, 2)
                                                                } else QsTileEntry(spec)
                                                                currentOnLayoutChange(
                                                                    formatTileEntries(
                                                                        currentTileEntries + added,
                                                                    )
                                                                )
                                                            }
                                                        }
                                                        finished = true
                                                        break
                                                    }
                                                    if (!armed) {
                                                        if (maxTravel > touchSlop) {
                                                            finished = true
                                                            break
                                                        }
                                                        continue
                                                    }
                                                    change.consume()
                                                    val id = draggedSpec ?: continue
                                                    if ((change.position - downPos).getDistance() > touchSlop) {
                                                        moved = true
                                                    }
                                                    visualDragPos = change.position
                                                    applyCandidateDragAt(visualDragPos, id)
                                                }
                                            } finally {
                                                longPressJob.cancel()
                                                autoScrollJob?.cancel()
                                            }
                                        }
                                    }
                                }
                        ) {
                            available.forEachIndexed { index, spec ->
                                key(spec) {
                                    val col = index % NEVIS_QS_COLUMNS
                                    val row = index / NEVIS_QS_COLUMNS
                                    val pxDensity = LocalDensity.current.density
                                    val targetRect = Rect(
                                        col * step.value * pxDensity,
                                        row * step.value * pxDensity,
                                        (col * step.value + cell.value) * pxDensity,
                                        (row * step.value + cell.value) * pxDensity,
                                    )
                                    val motion = candidateMotions.getOrPut(spec) {
                                        QsTileBoundsMotion(targetRect)
                                    }
                                    val isDragged = candidateDraggingId == spec ||
                                        candidateSettleSpec == spec
                                    // 候选区拖拽重排期间仅关闭补间（同步 snap，零协程），
                                    // 布局链固定为 qsAnimatedBounds，避免手势切换时 LayoutNode 突变。
                                    val activeCandidateGesture = candidateDraggingId != null ||
                                        candidateSettleSpec != null
                                    val animateBounds = !activeCandidateGesture
                                    LaunchedEffect(animateBounds, col, row, cell, pxDensity) {
                                        motion.update(targetRect, scope, animated = animateBounds)
                                    }
                                    val hideForFly = flyCard?.spec == spec
                                    val candidateBaseLayout = Modifier.qsAnimatedBounds(motion, targetRect)
                                    Box(
                                        candidateBaseLayout
                                            .zIndex(if (isDragged) 80f else 0f)
                                            .then(
                                                if (isDragged) Modifier.graphicsLayer {
                                                    translationX = candidateDragOffset.x
                                                    translationY = candidateDragOffset.y
                                                    scaleX = candidateDragScale
                                                    scaleY = candidateDragScale
                                                    shadowElevation = 18.dp.toPx()
                                                    clip = false
                                                } else Modifier
                                            )
                                            .then(if (hideForFly) Modifier.graphicsLayer { alpha = 0f } else Modifier)
                                            .then(
                                                if (pendingFly != null) Modifier.onGloballyPositioned { coords ->
                                                    val r = Rect(
                                                        coords.positionInRoot() - flyLayerOrigin,
                                                        Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                                                    )
                                                    if (candidateRects[spec] != r) candidateRects[spec] = r
                                                } else Modifier
                                            )
                                    ) {
                                        if (spec in NevisConfig.QS_SPECIAL_SPECS) {
                                            // 内置 2×2 功能卡候选缩略图：自绘双竖条 / 播放三角，
                                            // 与其余候选磁贴同为 1×1 正方形，加入后自动恢复 2×2
                                            QSStyleSpecialCandidateTile(
                                                spec = spec,
                                                colors = colors,
                                                tileStyle = tileStyle,
                                                cornerInactivePercent = cornerInactivePercent,
                                            )
                                        } else {
                                            NevisQsTile(
                                                data = QSStyleTileData(
                                                    spec = spec,
                                                    label = strings.tileLabels[spec] ?: spec,
                                                    active = false,
                                                ),
                                                glyph = NEVIS_QS_TILE_BY_ID[spec]?.glyph,
                                                previewIcon = strings.tileIcons[spec],
                                                colors = colors,
                                                tileStyle = tileStyle,
                                                m3eTileIcons = m3eTileIcons,
                                                overlayResources = overlayResources,
                                                iconSize = tileIconSize,
                                                cornerInactivePercent = cornerInactivePercent,
                                                cornerActivePercent = cornerActivePercent,
                                                bgInactiveOpacity = tileBgInactiveOpacity,
                                                bgActiveOpacity = tileBgActiveOpacity,
                                                tileBgStyle = tileBgStyle,
                                                glassLook = glassLook,
                                                dragging = isDragged,
                                                clickEnabled = false,
                                                onClick = {},
                                                onLongClick = {},
                                            )
                                        }
                                    }
                                }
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
internal fun appendG2RoundedRect(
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
        // 仅有 retarget 需要当前速度作为初速度，常规帧跳过 velocity 求值
        sample(now, needVelocity = true)
        target = next
        started = now
        durationScale = scale
        animation = TargetBasedAnimation(
            spec, Float.VectorConverter, value, next,
            initialVelocityVector = AnimationVector1D(velocity),
        )
    }

    fun sample(now: Long, needVelocity: Boolean = true) {
        val motion = animation ?: return
        val time = ((now - started).coerceAtLeast(0L) / durationScale.toDouble()).toLong()
        value = motion.getValueFromNanos(time)
        if (needVelocity) velocity = motion.getVelocityVectorFromNanos(time).value
        if (motion.isFinishedFromNanos(time)) snapTo(target)
    }

    fun snapTo(next: Float) {
        value = next
        target = next
        velocity = 0f
        animation = null
    }
}

/** 行内磁贴块：起始列、跨列数、所属起始行、磁贴 spec、是否由本行直接形变、是否可吸收邻居挤压。
 *  跨行延伸块 deformable=false（由起始行统一驱动），但 absorbable=true（可随邻居按压同步挤压）。 */
private data class PressBlock(
    val col: Int,
    val cols: Int,
    val ownerRow: Int,
    val spec: String,
    val deformable: Boolean,
    val absorbable: Boolean = deformable,
)

/** 与 Amalor QsClickMotionRules.deltas 同口径，扩张幅度整体加大 1/2；
 *  [rowBlocks] 覆盖本行全部 4 列，扩张量按被点击磁贴的跨列均摊到各列，
 *  再从同行左右紧邻磁贴的跨度等量吸收，整行总宽守恒；固定占位块容量为 0，
 *  阻断左右邻居跨过它相互挤压。
 *  ★ 两侧容量可不对称：一侧为固定占位块（容量 0）时扩张量全部由另一侧吸收，
 *    被点击块向可变形侧扩张、贴住固定块的一侧边缘不动，既不会重叠也不会整块不动画。 */
private fun connectedPressDeltas(
    col: Int,
    cols: Int,
    rowBlocks: List<PressBlock>,
    cellPx: Float,
    spacingPx: Float,
    density: Float,
    columns: Int = NEVIS_QS_COLUMNS,
): FloatArray {
    val result = FloatArray(columns)
    val tileWidth = { span: Int -> span * cellPx + (span - 1).coerceAtLeast(0) * spacingPx }
    val clickedWidth = tileWidth(cols)
    if (cellPx <= 0f || clickedWidth <= 0f || density <= 0f) return result
    fun capacity(block: PressBlock) = if (!block.absorbable) {
        0f
    } else minOf(24f * density, tileWidth(block.cols) * 0.225f)
    fun distribute(start: Int, span: Int, total: Float) {
        val per = total / span
        for (i in start until (start + span).coerceAtMost(columns)) result[i] += per
    }
    val growth = clickedWidth * 0.225f
    val prev = rowBlocks.lastOrNull { it.col + it.cols <= col }
    val next = rowBlocks.firstOrNull { it.col >= col + cols }
    val capPrev = prev?.let { capacity(it) } ?: 0f
    val capNext = next?.let { capacity(it) } ?: 0f
    val share = minOf(growth, capPrev + capNext)
    if (share <= 0f) return result
    // 各承担一半，受各自容量限制；一侧容量不足（或为固定占位块 0）时
    // 剩余量全部转给另一侧，保证整行守恒且贴住固定块的边缘不动。
    var absorbPrev = minOf(share / 2f, capPrev)
    var absorbNext = minOf(share / 2f, capNext)
    var remain = share - absorbPrev - absorbNext
    if (remain > 0f) {
        val extraPrev = minOf(remain, capPrev - absorbPrev)
        absorbPrev += extraPrev
        remain -= extraPrev
        absorbNext += minOf(remain, capNext - absorbNext)
    }
    distribute(col, cols, absorbPrev + absorbNext)
    if (prev != null && absorbPrev > 0f) distribute(prev.col, prev.cols, -absorbPrev)
    if (next != null && absorbNext > 0f) distribute(next.col, next.cols, -absorbNext)
    return result
}

/**
 * 单个磁贴的按压形变：宽度变化 dw 与左边缘位移 dx 各由一条 Amalor 弹簧驱动，
 * 由 [QsTilePressCoordinator] 统一推进。形变数值保存在普通字段，graphicsLayer
 * 在 Draw 阶段只读一个 frame 信号 State 建立订阅——每帧最多一次 State 写入，
 * 避免 scale/shift/running 三条 State 各自触发 snapshot 通知与多层 draw 失效。
 * 零布局、零重组。磁贴跨行时所有覆盖行共用同一实例，天然上下严丝合缝。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class TilePressMotion(
    private val tileWidth: Float,
    private val cellPx: Float,
) {
    val frame = mutableIntStateOf(0)
    var scaleNow = 1f
        private set
    var shiftNow = 0f
        private set
    var runningNow = false
        private set
    private val dwSpring = AmalorSpatialSpring(0f)
    private val dxSpring = AmalorSpatialSpring(0f)

    fun retarget(dwTarget: Float, dxTarget: Float, now: Long, durationScale: Float) {
        dwSpring.retarget(dwTarget, now, durationScale)
        dxSpring.retarget(dxTarget, now, durationScale)
    }

    /** 采样弹簧并更新普通字段，仅在数值变化时递增帧信号；返回是否仍在运行。 */
    fun sample(now: Long): Boolean {
        dwSpring.sample(now, needVelocity = false)
        dxSpring.sample(now, needVelocity = false)
        var v = dwSpring.value
        if (!v.isFinite()) { reset(); return false }
        val limit = if (cellPx > 0f && v != 0f) cellPx * 0.375f / abs(v) else 1f
        if (limit < 1f) v *= limit
        val dx = dxSpring.value
        if (!dx.isFinite()) { reset(); return false }
        val s = if (tileWidth > 0f) ((tileWidth + v) / tileWidth).coerceIn(0.5f, 1.6f) else 1f
        if (scaleNow != s || shiftNow != dx) {
            scaleNow = s
            shiftNow = dx
            frame.intValue++
        }
        return dwSpring.isRunning || dxSpring.isRunning
    }

    fun peak(): Float = maxOf(abs(dwSpring.value), abs(dxSpring.value))

    fun setRunning(running: Boolean) {
        if (runningNow != running) {
            runningNow = running
            frame.intValue++
        }
    }

    fun reset() {
        dwSpring.snapTo(0f)
        dxSpring.snapTo(0f)
        if (scaleNow != 1f || shiftNow != 0f || runningNow) {
            scaleNow = 1f
            shiftNow = 0f
            runningNow = false
            frame.intValue++
        }
    }
}

/**
 * 按磁贴块驱动的按压协调器（取代按行 4 列模型）：
 * 目标以 spec -> (宽度变化 dw, 左边缘位移 dx) 下发，跨行磁贴作为单一节点整块形变；
 * 未参与本次按压的行完全静止（无挤压、无位移），跨行邻居收缩后与上方行右邻居之间
 * 留出弹性缝隙，符合「只按下方一格」的物理反馈。
 * 整个网格共用一个 Choreographer 帧回调，达到 75% 目标后释放回弹，零布局、零重组。
 * ★ 点击回调同帧还要执行 ROM QSTile.refreshState/click 反射与状态表刷新，
 *   applyTargets 只登记目标，弹簧构造与首帧 State 写入推迟到下一帧，避免点击帧超时。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class QsTilePressCoordinator {
    private val motions = HashMap<String, TilePressMotion>()
    private var cellPx = 0f
    private var spacingPx = 0f
    private var pulseTarget = 0f
    private var releasing = true
    private var durationScale = 1f
    private var pending = false
    private var pendingTargets: Map<String, Pair<Float, Float>>? = null
    private val choreographer = Choreographer.getInstance()
    private val frame = Choreographer.FrameCallback { now ->
        pending = false
        runCatching {
            pendingTargets?.let { beginPress(it, now) }
            sample(now)
        }
    }

    fun setGeometry(cellPx: Float, spacingPx: Float) {
        if (this.cellPx == cellPx && this.spacingPx == spacingPx) return
        this.cellPx = cellPx
        this.spacingPx = spacingPx
    }

    fun tileWidth(cols: Int): Float =
        cols * cellPx + (cols - 1).coerceAtLeast(0) * spacingPx

    fun motionFor(spec: String, cols: Int): TilePressMotion =
        motions.getOrPut(spec) { TilePressMotion(tileWidth(cols), cellPx) }

    /** 目标为 spec -> (宽度变化 dw, 左边缘位移 dx)，单位 px。 */
    fun applyTargets(targets: Map<String, Pair<Float, Float>>) {
        if (!ValueAnimator.areAnimatorsEnabled() || cellPx <= 0f ||
            targets.isEmpty() || targets.values.none { it.first != 0f || it.second != 0f }
        ) {
            reset()
            return
        }
        pendingTargets = targets
        if (!pending) {
            pending = true
            choreographer.postFrameCallback(frame)
        }
    }

    private fun beginPress(targets: Map<String, Pair<Float, Float>>, now: Long) {
        pendingTargets = null
        pulseTarget = targets.values.maxOf { maxOf(abs(it.first), abs(it.second)) }
        durationScale = ValueAnimator.getDurationScale()
        releasing = false
        // 上一次按压仍在回弹的磁贴一并归零，避免连续点击时形变叠加
        for (m in motions.values) {
            m.sample(now)
            m.retarget(0f, 0f, now, durationScale)
        }
        for ((spec, target) in targets) {
            val m = motions[spec] ?: continue
            m.retarget(target.first, target.second, now, durationScale)
            m.setRunning(true)
        }
    }

    private fun sample(now: Long) {
        var anyRunning = false
        var peak = 0f
        for (m in motions.values) {
            if (!m.runningNow) continue
            if (m.sample(now)) anyRunning = true
            peak = maxOf(peak, m.peak())
        }
        if (!releasing && (peak >= pulseTarget * 0.75f || !anyRunning)) {
            releasing = true
            for (m in motions.values) {
                if (m.runningNow) m.retarget(0f, 0f, now, durationScale)
            }
        }
        if (releasing && !anyRunning) {
            reset()
            return
        }
        schedule()
    }

    private fun schedule() {
        if (!pending && motions.values.any { it.runningNow }) {
            pending = true
            choreographer.postFrameCallback(frame)
        }
    }

    private fun reset() {
        if (pending) choreographer.removeFrameCallback(frame)
        pending = false
        pendingTargets = null
        for (m in motions.values) {
            m.reset()
            m.setRunning(false)
        }
        pulseTarget = 0f
        releasing = true
    }

    fun dispose() = reset()
}

/**
 * M3E 三键控制条：与 QS 磁贴 [QsTilePressCoordinator] 同口径的 Amalor 连通宽度按压/脉冲。
 * 点击时本键扩张 22.5%，仅左右**紧邻**按钮按 min(24dp, 22.5%宽) 容量等量吸收，
 * 整行总宽恒定；不波及非相邻按钮。长按保持扩张与圆角状态，快速单击也会走完
 * 脉冲到峰值（75% 目标归一化到 1.0）后再弹簧回弹。
 * Choreographer 帧回调推动弹簧并写 graphicsLayer 状态，零布局、零重组。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class QsMediaPressBar(private val count: Int, private val density: Float) {
    private val scaleStates = Array(count) { mutableFloatStateOf(1f) }
    private val shiftStates = Array(count) { mutableFloatStateOf(0f) }
    private val pressStates = Array(count) { mutableFloatStateOf(0f) }
    val running = mutableStateOf(false)
    private val springs = Array(count) { AmalorSpatialSpring(0f) }
    private val deltas = FloatArray(count)
    private val widths = FloatArray(count)
    private var active = -1
    private var held = false
    private var targetDelta = 0f
    private var releasing = true
    private var durationScale = 1f
    private var pending = false
    private val choreographer = Choreographer.getInstance()
    private val frame = Choreographer.FrameCallback { now ->
        pending = false
        runCatching { sample(now) }
    }

    fun setWidths(values: FloatArray) {
        for (i in 0 until count.coerceAtMost(values.size)) widths[i] = values[i]
    }

    fun scaleAt(index: Int): Float = scaleStates[index.coerceIn(0, count - 1)].floatValue
    fun shiftAt(index: Int): Float = shiftStates[index.coerceIn(0, count - 1)].floatValue
    fun pressAt(index: Int): Float = pressStates[index.coerceIn(0, count - 1)].floatValue

    fun down(index: Int) {
        if (index !in 0 until count || !ValueAnimator.areAnimatorsEnabled() ||
            widths[index] <= 0f
        ) return
        val now = System.nanoTime()
        sampleValues(now)
        val targets = connectedDeltas(index)
        if (targets[index] == 0f) { reset(); return }
        active = index
        held = true
        targetDelta = targets[index]
        durationScale = ValueAnimator.getDurationScale()
        releasing = false
        for (i in springs.indices) springs[i].retarget(targets[i], now, durationScale)
        running.value = true
        schedule()
    }

    fun up(index: Int) {
        if (index != active) return
        held = false
        val now = System.nanoTime()
        sampleValues(now)
        if (springs[active].value / targetDelta >= 0.75f || springs.none { it.isRunning }) {
            beginRelease(now)
        }
    }

    private fun beginRelease(now: Long) {
        releasing = true
        for (spring in springs) spring.retarget(0f, now, durationScale)
    }

    /** 与 QS 磁贴 connectedPressDeltas 同口径：只从紧邻左右按钮吸收扩张，总宽守恒。 */
    private fun connectedDeltas(clicked: Int): FloatArray {
        val result = FloatArray(count)
        val clickedW = widths[clicked]
        if (clickedW <= 0f || density <= 0f) return result
        fun capacity(index: Int) = minOf(24f * density, widths[index] * 0.225f)
        val growth = clickedW * 22.5f / 100f
        val prev = clicked - 1
        val next = clicked + 1
        val hasPrev = prev in 0 until count
        val hasNext = next in 0 until count
        val capPrev = if (hasPrev) capacity(prev) else 0f
        val capNext = if (hasNext) capacity(next) else 0f
        when {
            hasPrev && hasNext -> {
                val half = minOf(growth / 2f, capPrev, capNext)
                result[clicked] = half * 2f
                result[prev] = -half
                result[next] = -half
            }
            hasNext -> {
                val share = minOf(growth, capNext)
                result[clicked] = share
                result[next] = -share
            }
            hasPrev -> {
                val share = minOf(growth, capPrev)
                result[clicked] = share
                result[prev] = -share
            }
        }
        return result
    }

    private fun sample(now: Long) {
        sampleValues(now)
        if (!releasing && active >= 0 && !held &&
            (springs[active].value / targetDelta >= 0.75f || springs.none { it.isRunning })
        ) {
            beginRelease(now)
        }
        if (releasing && springs.none { it.isRunning }) { reset(); return }
        var shift = 0f
        for (i in 0 until count) {
            val w = widths[i]
            val d = deltas[i]
            scaleStates[i].floatValue = if (w > 0f) (w + d) / w else 1f
            shiftStates[i].floatValue = shift
            shift += d
            pressStates[i].floatValue = if (i == active && targetDelta > 0f) {
                (springs[i].value / targetDelta / 0.75f).coerceIn(0f, 1f)
            } else 0f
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
        for (i in 0 until count) {
            scaleStates[i].floatValue = 1f
            shiftStates[i].floatValue = 0f
            pressStates[i].floatValue = 0f
        }
        active = -1
        held = false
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
/** 内置 2×2 功能卡在编辑态候选区的 1×1 缩略图：与其余候选同款 G2 圆角外观，自绘图标。 */
@Composable
private fun QSStyleSpecialCandidateTile(
    spec: String,
    colors: QSStyleColors?,
    tileStyle: String,
    cornerInactivePercent: Int,
) {
    val pc = if (colors == null) animPreviewColors() else null
    val accent = colors?.primary ?: pc!!.primary
    val inactiveBg = colors?.sliderTrack ?: pc!!.secondary
    val outline = colors?.outline ?: pc!!.outline
    val iconTint = colors?.iconTint ?: pc!!.iconTint
    val isOutline = tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE
    val tilePath = remember { android.graphics.Path() }
    val tilePaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val radiusPx = minOf(size.width, size.height) * 0.5f *
                    (cornerInactivePercent.coerceIn(0, 100) / 100f)
                appendG2RoundedRect(tilePath, size.width, size.height, radiusPx)
                tilePaint.style = if (isOutline) {
                    android.graphics.Paint.Style.STROKE
                } else {
                    android.graphics.Paint.Style.FILL
                }
                tilePaint.strokeWidth = 1.dp.toPx()
                tilePaint.color = if (isOutline) outline.toArgb() else inactiveBg.toArgb()
                drawIntoCanvas { it.nativeCanvas.drawPath(tilePath, tilePaint) }
            },
        contentAlignment = Alignment.Center,
    ) {
        val iconSize = 28.dp
        if (spec == NevisConfig.QS_SPECIAL_SLIDER) {
            // 亮度 + 音量双竖条缩略图
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                listOf(0.72f, 0.48f).forEach { f ->
                    Box(
                        modifier = Modifier
                            .width(7.dp)
                            .height(iconSize)
                            .clip(RoundedCornerShape(4.dp))
                            .background(iconTint.copy(alpha = 0.28f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(f)
                                .background(accent),
                        )
                    }
                }
            }
        } else {
            // 媒体播放器播放三角缩略图
            Canvas(Modifier.size(iconSize)) {
                val path = sliderIconPath(MediaIconPaths.PLAY)
                val s = size.width / 24f
                drawIntoCanvas { c ->
                    val native = c.nativeCanvas
                    native.save()
                    native.scale(s, s)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                    paint.color = iconTint.toArgb()
                    native.drawPath(path, paint)
                    native.restore()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NevisQsTile(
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
    /** Amalor 按磁贴块按压形变控制器；null 表示关闭按压效果。 */
    pressMotion: TilePressMotion? = null,
    /** 未启用 / 启用态圆角百分比（0~100，相对磁贴半边长，G2 连续圆角）。 */
    cornerInactivePercent: Int = NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
    cornerActivePercent: Int = NevisConfig.DEFAULT_QS_TILE_CORNER_PERCENT,
    /** 未启用 / 已启用态背景色透明度（0~100）：0%=原色，100%=全透明。 */
    bgInactiveOpacity: Int = 0,
    bgActiveOpacity: Int = 0,
    /** 磁贴背景：default=默认，liquid=液态玻璃。 */
    tileBgStyle: String = NevisConfig.QS_TILE_BG_DEFAULT,
    glassLook: QSLiquidGlassLook = QSLiquidGlassLook.DEFAULT,
    onBounds: ((android.graphics.Rect) -> Unit)? = null,
    /** 逐层 reveal 动画在播时跳过 boundsInRoot 上报与局部坐标写入：
     *  变换态坐标会污染详情卡片起点缓存，且每帧触发全网格 onGloballyPositioned 回调。 */
    skipBounds: Boolean = false,
    /** Draw 阶段把同帧 reveal 缩放/位移/淡入写入本磁贴的玻璃几何。 */
    glassRevealUpdate: (QSLiquidGlassBackdrop.GlassTile) -> Unit = {},
    dragging: Boolean,
    /** 编辑态已加入 / 候选磁贴均传 false，把 DOWN 交给各自网格的统一触摸仲裁。 */
    clickEnabled: Boolean = true,
    onClick: () -> Unit,
    /** 点击图标以外区域（如文字）时触发：有详细菜单展开详情，否则回退到 [onClick]。 */
    onDetailClick: () -> Unit = onClick,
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
    val isGlass = tileBgStyle == NevisConfig.QS_TILE_BG_LIQUID && !isOutline
    /** Compose 兄弟层中的磁贴矩形：布局阶段更新相对本 ComposeView 的坐标，Draw 阶段更新圆角。 */
    val glassOwner = LocalView.current
    val glassTile = remember(glassOwner) { QSLiquidGlassBackdrop.registerTile(glassOwner) }
    glassTile.revealUpdate = { glassRevealUpdate(glassTile) }
    DisposableEffect(Unit) {
        onDispose { QSLiquidGlassBackdrop.unregisterTile(glassTile) }
    }
    val surface = Modifier
        .onGloballyPositioned { coords ->
            val p = coords.positionInRoot()
            val w = coords.size.width.toFloat()
            val h = coords.size.height.toFloat()
            // graphicsLayer 动画期间布局不变但本回调仍会触发：
            // 仅在几何/激活态真变时通知，避免下拉时 22 磁贴 × 每帧的通知风暴
            if (glassTile.x != p.x || glassTile.y != p.y ||
                glassTile.width != w || glassTile.height != h ||
                glassTile.active != isGlass
            ) {
                glassTile.x = p.x
                glassTile.y = p.y
                glassTile.width = w
                glassTile.height = h
                glassTile.active = isGlass
                QSLiquidGlassBackdrop.notifyGeometryChanged()
            }
        }
        .drawBehind {
        val p = progress.value
        val cornerFraction = (
            cornerInactivePercent +
                (cornerActivePercent - cornerInactivePercent) * cornerProgress.value
            ).coerceIn(0f, 100f) / 100f
        val radiusPx = minOf(size.width, size.height) * 0.5f * cornerFraction
        appendG2RoundedRect(tilePath, size.width, size.height, radiusPx)
        // 背景色透明度按激活进度插值；disabled 磁贴的整体 alpha=0.45f 在外层
        // graphicsLayer 与此相乘，图标/文字仍只受 0.45f 影响
        val bgAlpha = (
            1f - (bgInactiveOpacity + (bgActiveOpacity - bgInactiveOpacity) * p) / 100f
            ).coerceIn(0f, 1f)
        if (isOutline) {
            tilePaint.style = android.graphics.Paint.Style.STROKE
            tilePaint.strokeWidth = (1f + p) * density
            tilePaint.color = lerpColor(outline, accent, p).toArgb()
        } else {
            // 玻璃折射由 Compose 兄弟层与磁贴同帧同 Canvas 绘出；原色块按自身不透明度直接盖在上方
            val glassOk = isGlass && QSLiquidGlassBackdrop.frame != null
            if (glassTile.active != isGlass) {
                glassTile.active = isGlass
                QSLiquidGlassBackdrop.notifyGeometryChanged()
            }
            if (glassOk && kotlin.math.abs(glassTile.radius - radiusPx) > 0.5f) {
                glassTile.radius = radiusPx
                QSLiquidGlassBackdrop.notifyGeometryChanged()
            }
            tilePaint.style = android.graphics.Paint.Style.FILL
            tilePaint.color = lerpColor(inactiveBg, accent, p)
                .copy(alpha = bgAlpha).toArgb()
            drawIntoCanvas { it.nativeCanvas.drawPath(tilePath, tilePaint) }
        }
        if (selected) {
            // 尺寸调整待命态：沿 G2 连续圆角描高亮边框，提示可拖动右下角手柄伸长
            tilePaint.style = android.graphics.Paint.Style.STROKE
            tilePaint.strokeWidth = 2.5.dp.toPx()
            tilePaint.color = accent.toArgb()
            drawIntoCanvas { it.nativeCanvas.drawPath(tilePath, tilePaint) }
        }
    }

    // ★ 按压 layer 常驻、running 只在 graphicsLayer lambda 内读：
    //   原先 derivedStateOf 在组合层订阅 running，按压起止会让整网格磁贴全量重组
    //   （Modifier 节点增删 + 图标/文字子树重建），是挤压动画卡顿的直接原因。
    //   同时 disabled alpha 必须与按压 transform 合进同一个 graphicsLayer：
    //   互斥 if/else 分支会在按压期间丢掉 alpha=0.45f，表现为不可点击磁贴
    //   动画中「变成未开启状态」、动画结束才恢复。
    val tileMotion = if (pressMotion != null && !dragging) {
        Modifier.graphicsLayer {
            // Draw 阶段只订阅单一 frame 信号，形变数值直接读普通字段
            pressMotion.frame.intValue
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = pressMotion.scaleNow
            translationX = pressMotion.shiftNow
            if (data.disabled) alpha = 0.45f
        }
    } else if (dragging) {
        // 放大与跟手由外层 dragMotion 统一驱动，此处不重复缩放
        if (data.disabled) Modifier.graphicsLayer { alpha = 0.45f } else Modifier
    } else if (data.disabled) {
        Modifier.graphicsLayer { alpha = 0.45f }
    } else Modifier
    // Amalor 图标反向缩放：保持图标像素不被按压的横向变形拉伸（同样零重组）
    val iconPressModifier = if (pressMotion != null) {
        Modifier.graphicsLayer {
            pressMotion.frame.intValue
            if (pressMotion.runningNow) {
                transformOrigin = TransformOrigin.Center
                scaleX = 1f / pressMotion.scaleNow.coerceAtLeast(0.1f)
            }
        }
    } else Modifier
    // 多尺寸排版口径（长×宽 = 行×列）：
    //  - 1×1：保持原样，图标居中无文字
    //  - 1×2 / 1×3 / 2×3（列 > 行）：左边放图标，右边格放文字
    //  - 2×1 / 3×1 / 3×2 / 2×2 / 3×3（行 ≥ 列）：上面放图标，下面放文字
    val showLabel = rows > 1 || cols > 1
    val horizontalLayout = cols > rows
    // 图标热区取整个图标 Box（含图标周边留白，远大于图标本身）在磁贴内的本地矩形；
    // 点击落在热区内切换状态，落在图标以外（文字及周围空白）走详细菜单。
    var tileOrigin by remember { mutableStateOf(Offset.Zero) }
    var iconAbs by remember { mutableStateOf(Rect.Zero) }
    // ★ 颜色插值只在 Draw 阶段读 progress： graphicsLayer.colorFilter 在绘制时执行，
    // 绝不能在组合层写 lerpColor(..., progress.value) —— 那会让每个磁贴在 220ms
    // 状态渐变期间每帧全量重组（图标 remember / Text / clickable 全部重建），
    // 与按压弹簧和共享元素整理动画叠加后表现为严重卡顿。
    val labelModifier = Modifier.graphicsLayer {
        colorFilter = ColorFilter.tint(lerpColor(iconTint, activeFg, progress.value))
        // 与图标同口径反向缩放：非 1×1 磁贴启用连通宽度挤压后，文字像素不被横向拉伸
        if (pressMotion != null) {
            pressMotion.frame.intValue
            if (pressMotion.runningNow) {
                transformOrigin = TransformOrigin.Center
                scaleX = 1f / pressMotion.scaleNow.coerceAtLeast(0.1f)
            }
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(tileMotion)
            .then(surface)
                .let { m ->
                    if (onBounds == null || skipBounds) m
                    else m.onGloballyPositioned { coords ->
                    // 只缓存相对 ComposeView 根（boundsInRoot）的布局坐标：
                    // boundsInWindow() 已包含 ComposeView 及其祖先的 View 层 translationY
                    // （COUI 超限弹簧、宿主展开动画），若 Hook 侧再叠加一次 getLocationOnScreen()
                    // 就会把这段位移重复计入，令详情卡片起点在动画/回弹期间飞出屏幕。
                    // 滚动 / 展开 / 超限平移的实时屏幕位置统一由 Hook 侧在当前帧用
                    // ComposeView.getLocationOnScreen()（已含 ComposeView 自身 matrix）叠加本局部矩形得到。
                    val b = coords.boundsInRoot()
                    onBounds(
                        android.graphics.Rect(
                            b.left.toInt(), b.top.toInt(),
                            b.right.toInt(), b.bottom.toInt(),
                        )
                    )
                }
            }
            .then(if (skipBounds) Modifier else Modifier.onGloballyPositioned { tileOrigin = it.positionInRoot() })
            // 按点击坐标分流：图标热区（含周边留白）内切换状态，
            // 图标以外的文字区域走详细菜单；无 detailed 菜单由 Hook 侧回退切换状态。
            // 无 indication，保持磁贴材质原样；长按仍打开详细菜单。
            .pointerInput(clickEnabled, showLabel, onClick, onDetailClick, onLongClick) {
                if (!clickEnabled) return@pointerInput
                detectTapGestures(
                    onTap = { pos ->
                        val iconRect = Rect(iconAbs.topLeft - tileOrigin, iconAbs.size)
                        if (showLabel && iconRect.width > 0f && iconRect.height > 0f &&
                            pos !in iconRect
                        ) {
                            onDetailClick()
                        } else {
                            onClick()
                        }
                    },
                    onLongPress = { onLongClick() },
                )
            }
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 大号磁贴（2×2 / 3×3 及以上）图标按跨度放大，同时受图标格尺寸钳制，
        // 保证上下/左右文字排版不被挤压；1×1 与窄长磁贴保持原图标尺寸。
        val largeTile = showLabel && rows >= 2 && cols >= 2
        val contentIconSize = if (!showLabel) {
            iconSize
        } else {
            val scale = when {
                rows >= 3 || cols >= 3 -> 2.1f
                else -> 1.7f
            }
            val slotLimit = if (horizontalLayout) {
                minOf(maxWidth * 0.42f, maxHeight * 0.66f)
            } else {
                minOf(maxWidth * 0.66f, maxHeight * 0.50f)
            }
            (iconSize * scale).coerceAtMost(slotLimit).coerceAtLeast(iconSize * 0.85f)
        }
        val labelFontSize = if (largeTile) 14.sp else 12.sp
        // Onyx「保持亮屏」(caffeine / CaffeineTile)：开启时 QSTile.State.secondaryLabel 为
        // formatValueWithRemainingTime() 产生的倒计时（"MM:SS" 或无限时长 "∞"），关闭时为 null。
        val countdown = data.secondaryLabel.takeIf {
            data.spec == "caffeine" && data.active && it.isNotBlank()
        }
        val tileContext = LocalContext.current
        val roundedFamily = remember(tileContext) { FontFamily(loadGoogleSansRounded(tileContext)) }
        // 大磁贴文字安全宽度：结合当前磁贴实际尺寸（1×2 / 2×1 / 2×2 / 3×… 等）与
        // 当前生效的圆角百分比，计算圆角弧线在文字所在边缘处的水平内缩；
        // basicMarquee 只在文字真正超出这段宽度时才滚动，否则静止不闪动。
        val density = LocalDensity.current
        val targetCornerPercent = if (active) cornerActivePercent else cornerInactivePercent
        val cornerRadiusPx = with(density) {
            (minOf(maxWidth + 12.dp, maxHeight + 12.dp) * 0.5f *
                (targetCornerPercent.coerceIn(0, 100) / 100f)).toPx()
        }
        val textEdgePx = with(density) { 10.dp.toPx() }
        val cornerInset = with(density) {
            (if (cornerRadiusPx > textEdgePx) {
                val d = cornerRadiusPx - textEdgePx
                cornerRadiusPx - sqrt((cornerRadiusPx * cornerRadiusPx - d * d).coerceAtLeast(0f))
            } else 0f).toDp()
        }
        val safeLabelMaxWidth = if (horizontalLayout) {
            (maxWidth - 6.dp) * 1.25f / 2.25f - cornerInset
        } else {
            maxWidth - cornerInset * 2f
        }.coerceAtLeast(24.dp)
        val displayLabel = countdown ?: data.label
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
        if (!showLabel) {
            if (countdown != null) {
                // 1×1 小磁贴：开启保持亮屏后图标位置显示 Google Sans Rounded 倒计时
                Text(
                    countdown,
                    modifier = Modifier.then(labelModifier),
                    color = Color.White,
                    fontFamily = roundedFamily,
                    fontSize = if (countdown == "∞") 20.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            } else {
                iconContent()
            }
        } else if (horizontalLayout) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        // 图标触摸热区至少 48dp，且覆盖整个图标格与周边留白，避免识别过小
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .then(if (skipBounds) Modifier else Modifier.onGloballyPositioned { coords ->
                            val p = coords.positionInRoot()
                            iconAbs = Rect(
                                p,
                                Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                            )
                        }),
                    contentAlignment = Alignment.Center,
                ) { iconContent() }
                Text(
                    displayLabel,
                    modifier = Modifier
                        .weight(1.25f)
                        .widthIn(max = safeLabelMaxWidth)
                        .then(labelModifier)
                        .basicMarquee(iterations = Int.MAX_VALUE),
                    color = Color.White,
                    fontSize = labelFontSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        // 图标触摸热区至少 48dp，且覆盖整个图标格与周边留白，避免识别过小
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .then(if (skipBounds) Modifier else Modifier.onGloballyPositioned { coords ->
                            val p = coords.positionInRoot()
                            iconAbs = Rect(
                                p,
                                Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                            )
                        }),
                    contentAlignment = Alignment.Center,
                ) { iconContent() }
                Text(
                    displayLabel,
                    modifier = Modifier
                        .widthIn(max = safeLabelMaxWidth)
                        .then(labelModifier)
                        .basicMarquee(iterations = Int.MAX_VALUE),
                    color = Color.White,
                    fontSize = labelFontSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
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
    /** 挂载/卸载通知宿主，驱动音量惰性监听链路；rememberUpdatedState 保证回调常新而不反复重注册。 */
    onVolumeCardMounted: ((Boolean) -> Unit)? = null,
    onSliderZones: ((List<androidx.compose.ui.geometry.Rect>) -> Unit)? = null,
    /** 编辑态禁用滑块触摸消费，把长按拖拽交还网格父级。 */
    editing: Boolean = false,
    /** 不透明度跟随磁贴总体设置：未启用态（轨道背景色）/ 已启用态（亮色填充）。 */
    bgInactiveOpacity: Int = 0,
    bgActiveOpacity: Int = 0,
    /** 液态玻璃折射是否启用（跟随磁贴背景样式）。 */
    glassEnabled: Boolean = false,
    /** 玻璃层 Draw 阶段调用，使滑块分段轨道跟随 HyperOS 逐层 reveal 动画。 */
    glassRevealUpdate: (QSLiquidGlassBackdrop.GlassTile) -> Unit = {},
) {
    val mountedCallback by rememberUpdatedState(onVolumeCardMounted)
    DisposableEffect(Unit) {
        mountedCallback?.invoke(true)
        onDispose { mountedCallback?.invoke(false) }
    }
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
            inactiveOpacity = bgInactiveOpacity,
            activeOpacity = bgActiveOpacity,
            glassEnabled = glassEnabled,
            glassRevealUpdate = glassRevealUpdate,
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
            inactiveOpacity = bgInactiveOpacity,
            activeOpacity = bgActiveOpacity,
            glassEnabled = glassEnabled,
            glassRevealUpdate = glassRevealUpdate,
        )
    }
}

/**
 * 音量 / 亮度图标「位移叠加」缓出引擎。
 *
 * 图标最终位置 = baseY(value) + offset。value 每次变化只把 -Δbase 累加进 offset
 * （保证当前帧图标位置连续、不跳变），绝不按实时落点重启终点动画；单一 Choreographer
 * 帧循环让 offset 指数衰减到 0，天然「从快到慢」。连续拖拽与按键调节共用同一叠加，
 * 零重组、零动画打断：拖拽时衰减极快（tau≈30ms，约 2 帧跟手余量），
 * 外部按键时较慢（tau≈180ms，明显的从快到慢缓出）。
 */
private class SliderIconEase(private val write: (Float) -> Unit) {
    private var offset = 0f
    private var lastBase = Float.NaN
    private var lastFrame = 0L
    private var tauMs = 180f
    private var pending = false
    private val choreographer = Choreographer.getInstance()
    private val frame = Choreographer.FrameCallback { now ->
        pending = false
        val dt = if (lastFrame == 0L) 16.7f else ((now - lastFrame) / 1_000_000f).coerceIn(0f, 50f)
        lastFrame = now
        offset *= kotlin.math.exp(-dt / tauMs)
        if (kotlin.math.abs(offset) < 0.08f) {
            offset = 0f
            write(0f)
            return@FrameCallback
        }
        write(offset)
        schedule()
    }

    /** 绘制阶段直接读取的当前偏移；绝不在 draw 中写 Compose State，避免双重重绘。 */
    fun offsetNow(): Float = offset

    fun onBase(base: Float, dragging: Boolean) {
        tauMs = if (dragging) 30f else 180f
        if (lastBase.isNaN()) {
            lastBase = base
            return
        }
        val delta = base - lastBase
        lastBase = base
        if (delta == 0f) return
        offset = (offset - delta).coerceIn(-260f, 260f)
        // 数值变化本身已使 Canvas 失效，这里只改普通字段并排帧；
        // 唯一 State 写入在帧回调的衰减里，每帧最多一次重绘触发。
        lastFrame = 0L
        schedule()
    }

    fun onPressChanged(pressed: Boolean) {
        tauMs = if (pressed) 30f else 180f
        lastFrame = 0L
    }

    private fun schedule() {
        if (!pending) {
            pending = true
            choreographer.postFrameCallback(frame)
        }
    }

    fun dispose() {
        if (pending) choreographer.removeFrameCallback(frame)
        pending = false
        offset = 0f
    }
}

/**
 * Amalor MD3E 竖条：分段圆角轨道 + 按下时只收窄手柄，从下往上增长。
 * 数值与图标位移全部在 Canvas 绘制阶段读取 [valueState] / 缓出偏移，拖动零重组。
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
    /** 不透明度跟随磁贴总体设置：0%=原色，100%=全透明露出液态玻璃。 */
    inactiveOpacity: Int = 0,
    activeOpacity: Int = 0,
    glassEnabled: Boolean = false,
    glassRevealUpdate: (QSLiquidGlassBackdrop.GlassTile) -> Unit = {},
) {
    val density = LocalDensity.current.density
    val inactiveAlpha = (1f - inactiveOpacity / 100f).coerceIn(0f, 1f)
    val activeAlpha = (1f - activeOpacity / 100f).coerceIn(0f, 1f)
    // 手柄上下两段轨道各自注册为独立玻璃图元：手柄与 6dp 间隙天然不在图元内（不模糊），
    // 外端 20dp / 内端 2dp 圆角独立跟随。
    val glassOwner = LocalView.current
    val inactiveGlass = remember(glassOwner) {
        QSLiquidGlassBackdrop.registerTile(glassOwner).also { it.isSliderSegment = true }
    }
    val activeGlass = remember(glassOwner) {
        QSLiquidGlassBackdrop.registerTile(glassOwner).also { it.isSliderSegment = true }
    }
    DisposableEffect(Unit) {
        onDispose {
            QSLiquidGlassBackdrop.unregisterTile(inactiveGlass)
            QSLiquidGlassBackdrop.unregisterTile(activeGlass)
        }
    }
    // 布局坐标缓存（相对 ComposeView root），与磁贴 GlassTile 同坐标系；
    // 玻璃层 Draw 阶段的 revealUpdate 与滑块 Canvas 绘制共用同一份几何，帧帧同步。
    val sliderBox = remember { FloatArray(4) }
    val currentGlassUpdate by rememberUpdatedState(glassRevealUpdate)
    val currentGlassEnabled by rememberUpdatedState(glassEnabled)
    val currentInactiveAlpha by rememberUpdatedState(inactiveAlpha)
    val currentActiveAlpha by rememberUpdatedState(activeAlpha)
    val context = LocalContext.current
    val touchSlop = remember(context) {
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    }
    var pressed by remember { mutableStateOf(false) }
    val thumbInsetPx = 2f * density
    val restingOffset = 28f * density
    val clearance = 24f * density
    // 用 rememberUpdatedState 而非把 onChange 作为 pointerInput key：
    // 父级重组重建 lambda 时不会重启正在进行的拖拽，避免「拖滑块有时没反应」。
    val currentOnChange by rememberUpdatedState(onChange)
    val currentValueState = rememberUpdatedState(valueState)
    /** 刷新上下两段玻璃图元；返回几何/激活态是否变化，供 Draw 阶段触发玻璃层重绘。 */
    fun updateGlassSegments(): Boolean {
        val bx = sliderBox[0]; val by = sliderBox[1]
        val w = sliderBox[2]; val h = sliderBox[3]
        if (!currentGlassEnabled || w <= 2f || h <= 2f) {
            val changed = inactiveGlass.active || activeGlass.active
            inactiveGlass.active = false
            activeGlass.active = false
            return changed
        }
        val unit = density
        val trackW = (w * 0.875f).coerceAtLeast(2f * unit)
        val corner = 20f * unit
        val inner = 2f * unit
        val cx = bx + w / 2f
        val left = cx - trackW / 2f
        val v = valueState.value.coerceIn(0f, 1f)
        val centerY = by + h - thumbInsetPx - (h - 2f * thumbInsetPx).coerceAtLeast(1f) * v
        val halfHandle = (if (pressed) 1f else 2f) * unit
        val gap = 6f * unit
        val topEnd = centerY - halfHandle - gap
        val bottomStart = centerY + halfHandle + gap
        val topH = topEnd - by
        val bottomH = by + h - bottomStart
        val topActive = topH >= 2f && currentInactiveAlpha > 0f
        val botActive = bottomH >= 2f && currentActiveAlpha > 0f
        // ★ reveal 层挂在整张 2×2 滑块卡上，枢轴是卡中心；
        //   玻璃图元只是卡内的一段轨道，必须显式告诉 drawTile 枢轴相对图元左上角的偏移，
        //   否则动画缩放时玻璃按「轨道段中心」做逆变换，与主色块按「卡中心」缩放不一致，
        //   表现为模糊层被异常裁切/错位。
        val pivotX = cx - left
        val cardCenterY = by + h * 0.5f
        val pivotYTop = cardCenterY - by
        val pivotYBot = cardCenterY - bottomStart
        val changed = inactiveGlass.x != left || inactiveGlass.y != by ||
            inactiveGlass.width != trackW || inactiveGlass.height != topH ||
            inactiveGlass.active != topActive || activeGlass.y != bottomStart ||
            activeGlass.height != bottomH || activeGlass.active != botActive ||
            inactiveGlass.pivotOffsetX != pivotX || activeGlass.pivotOffsetX != pivotX ||
            inactiveGlass.pivotOffsetY != pivotYTop ||
            activeGlass.pivotOffsetY != pivotYBot
        inactiveGlass.apply {
            x = left; y = by; width = trackW; height = topH
            radius = corner; radiusBottom = inner
            pivotOffsetX = pivotX; pivotOffsetY = pivotYTop
            active = topActive
            revealUpdate = {
                updateGlassSegments()
                currentGlassUpdate(inactiveGlass)
            }
        }
        activeGlass.apply {
            x = left; y = bottomStart; width = trackW; height = bottomH
            radius = inner; radiusBottom = corner
            pivotOffsetX = pivotX; pivotOffsetY = pivotYBot
            active = botActive
            revealUpdate = {
                updateGlassSegments()
                currentGlassUpdate(activeGlass)
            }
        }
        return changed
    }
    // ★ 位移叠加：基础位移在绘制阶段按原生 QsSliderRules.iconY 即时计算，
    //   缓出偏移由单一 SliderIconEase 帧循环增量累加并指数衰减（从快到慢）。
    //   组合层绝不读 valueState.value，拖拽每帧只重绘 Canvas，零重组、零动画重启。
    // 仅作为帧回调衰减时的重绘触发器，绘制阶段读普通字段 offsetNow()，不在 draw 中写 State
    val easeOffset = remember { mutableFloatStateOf(0f) }
    val iconEase = remember { SliderIconEase { easeOffset.floatValue = it } }
    DisposableEffect(iconEase) { onDispose { iconEase.dispose() } }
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
                    val p = coords.positionInRoot()
                    val sz = coords.size
                    val fw = sz.width.toFloat()
                    val fh = sz.height.toFloat()
                    if (sliderBox[0] != p.x || sliderBox[1] != p.y ||
                        sliderBox[2] != fw || sliderBox[3] != fh
                    ) {
                        sliderBox[0] = p.x; sliderBox[1] = p.y
                        sliderBox[2] = fw; sliderBox[3] = fh
                        updateGlassSegments()
                        QSLiquidGlassBackdrop.notifyGeometryChanged()
                    }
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
                                    iconEase.onPressChanged(true)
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
                                    iconEase.onPressChanged(false)
                                    dragging = false
                                    sawMove = false
                                    change.consume()
                                }
                                else -> {
                                    // 取消事件：复位按下态，但保持协程存活等待下一次 DOWN
                                    if (!change.pressed) {
                                        pressed = false
                                        iconEase.onPressChanged(false)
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
            val cx = w / 2f
            // 数值在 Canvas 绘制阶段读取 valueState，拖动仅重绘 Canvas，不触发重组
            val v = currentValueState.value.value.coerceIn(0f, 1f)
            // QsSliderRules.thumbY
            val centerY = bottom - thumbInsetPx - (bottom - top - 2f * thumbInsetPx).coerceAtLeast(1f) * v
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
            // 与玻璃层 Draw 阶段同步刷新上下两段轨道图元，拖动/按下/zero 重组时帧帧对齐
            if (updateGlassSegments()) QSLiquidGlassBackdrop.notifyGeometryChanged()
            // 上段未激活（关闭态）/ 下段激活（启用态）：不透明度跟随磁贴总体设置
            segment(top, centerY - halfHandle - gap, corner, 2f * unit,
                track.copy(alpha = inactiveAlpha))
            segment(centerY + halfHandle + gap, bottom, 2f * unit, corner,
                accent.copy(alpha = activeAlpha))
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - handleW / 2f, centerY - halfHandle),
                size = Size(handleW, halfHandle * 2f),
                cornerRadius = CornerRadius(halfHandle),
            )
            // 位移叠加：baseY（原生 QsSliderRules.iconY 即时基础位移）+
            // easeOffset（增量累加、指数衰减的从快到慢缓出偏移），拖拽与按键共用、零重组
            val iconCenterY = centerY
            val iconResting = bottom - restingOffset
            // 与修改前 QsSliderRules.iconY 逐字等价，绝不能简化成 maxOf/minOf
            val iconBaseY = if (iconResting - iconCenterY >= clearance) {
                iconResting
            } else {
                minOf(iconResting, iconCenterY - clearance)
            }
            iconEase.onBase(iconBaseY, pressed)
            val iconY = iconBaseY + iconEase.offsetNow()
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

/**
 * 2×2 样式播放器卡片：与媒体详情卡片同款全景封面（贴顶贴边正方形居中裁切、
 * 下缘大区间柔和 alpha 渐变），歌名/艺术家与 M3E 三键层叠在封面之上。
 * MediaSession 状态变化只重组媒体子组件，外观跟随磁贴样式。
 */
@Composable
private fun QSStyleMediaSlot(
    modifier: Modifier = Modifier,
    mediaState: State<QSStyleMediaData?>?,
    colors: QSStyleColors?,
    tileStyle: String,
    /** 媒体卡底色按播放态跟随「已启用/未启用」背景色透明度（0%=原色，100%=全透明）；封面与内部控件不受影响。 */
    bgInactiveOpacity: Int = 0,
    bgActiveOpacity: Int = 0,
    tileBgStyle: String = NevisConfig.QS_TILE_BG_DEFAULT,
    glassLook: QSLiquidGlassLook = QSLiquidGlassLook.DEFAULT,
    notPlayingLabel: String,
    onAction: ((String) -> Unit)?,
    /** 编辑态禁用三键点击消费，使长按拖拽可覆盖整张 2×2 媒体卡。 */
    editing: Boolean = false,
    /** 点击卡片正文（非三键）展开媒体详情空壳。 */
    onDetailClick: (() -> Unit)? = null,
    /** 上报卡片矩形（Compose root 坐标），供详情卡片容器变换起点。 */
    onCardBounds: ((Rect) -> Unit)? = null,
    /** Draw 阶段把同帧 reveal 缩放/位移/淡入写入本卡片的玻璃几何。 */
    glassRevealUpdate: (QSLiquidGlassBackdrop.GlassTile) -> Unit = {},
) {
    val pc = if (colors == null) animPreviewColors() else null
    val media = mediaState?.value
    // 「未在播放」态：整卡使用与普通 QS 磁贴未激活态完全一致的纯色莫奈色，
    // 不叠加封面渐变、alpha 渐隐与文字背衬色块。
    val idle = media == null
    // 播放无封面曲目时同样回落普通 QS 磁贴背景，不放封面渐变占位与文字背衬色块
    val noCover = media?.albumArt == null
    val plain = idle || noCover
    val tileBg = colors?.sliderTrack ?: pc!!.secondary
    // 切歌时莫奈配色渐变，与封面交叉淡入淡出同步
    val palette = animatedMediaPalette(media?.palette)
    // 封面莫奈取色：浅/深背景与前景反色；未在播放 / 无封面时回退普通磁贴背景
    val cardBg = if (plain) tileBg else (palette?.background ?: colors?.secondary ?: pc!!.secondary)
    val accent = colors?.primary ?: pc!!.primary
    val onAccent = colors?.onPrimary ?: pc!!.onPrimary
    val fg = if (plain) (colors?.iconTint ?: pc!!.iconTint)
    else (palette?.foreground ?: colors?.iconTint ?: pc!!.iconTint)
    val textBackdrop = palette?.background?.copy(alpha = 1f)
        ?: colors?.secondary?.copy(alpha = 1f)
        ?: pc!!.secondary.copy(alpha = 1f)
    val outline = colors?.outline ?: pc!!.outline
    val shape = RoundedCornerShape(20.dp)
    val mediaGlassOwner = LocalView.current
    val mediaGlassTile = remember(mediaGlassOwner) {
        QSLiquidGlassBackdrop.registerTile(mediaGlassOwner)
    }
    mediaGlassTile.revealUpdate = { glassRevealUpdate(mediaGlassTile) }
    DisposableEffect(Unit) {
        onDispose { QSLiquidGlassBackdrop.unregisterTile(mediaGlassTile) }
    }
    val mediaGlass = tileBgStyle == NevisConfig.QS_TILE_BG_LIQUID &&
        tileStyle != NevisConfig.QS_TILE_STYLE_OUTLINE
    val surface = if (tileStyle == NevisConfig.QS_TILE_STYLE_OUTLINE) {
        Modifier.border(width = 1.dp, color = outline, shape = shape)
    } else {
        // 只调底色 alpha：封面图、歌名/艺术家与三键作为子层绘制在其上，不受影响。
        // 与普通 QS 磁贴同口径：未在播放用「未启用」滑块，播放中用「已启用」滑块。
        val bgOpacity = if (idle) bgInactiveOpacity else bgActiveOpacity
        val bgAlpha = (1f - bgOpacity / 100f).coerceIn(0f, 1f)
        val tileColor = cardBg.copy(alpha = bgAlpha)
        if (mediaGlass) {
            Modifier
                .onGloballyPositioned { coords ->
                    val p = coords.positionInRoot()
                    val w = coords.size.width.toFloat()
                    val h = coords.size.height.toFloat()
                    if (mediaGlassTile.x != p.x || mediaGlassTile.y != p.y ||
                        mediaGlassTile.width != w || mediaGlassTile.height != h ||
                        mediaGlassTile.active != mediaGlass
                    ) {
                        mediaGlassTile.x = p.x
                        mediaGlassTile.y = p.y
                        mediaGlassTile.width = w
                        mediaGlassTile.height = h
                        mediaGlassTile.active = mediaGlass
                        QSLiquidGlassBackdrop.notifyGeometryChanged()
                    }
                }
                .drawBehind {
                    val radiusPx = 20.dp.toPx()
                    if (mediaGlass && kotlin.math.abs(mediaGlassTile.radius - radiusPx) > 0.5f) {
                        mediaGlassTile.radius = radiusPx
                        QSLiquidGlassBackdrop.notifyGeometryChanged()
                    }
                    // 原色块按自身不透明度直接盖在上方，不与玻璃纹理混色
                    if (bgAlpha > 0f) {
                        drawRoundRect(
                            color = tileColor,
                            cornerRadius = CornerRadius(radiusPx),
                        )
                    }
                }
        } else {
            Modifier.clip(shape).background(tileColor)
        }
    }
    val title = media?.title?.takeIf { it.isNotBlank() } ?: notPlayingLabel
    val titleStyle = previewBlockTextStyle()
    val measurer = rememberTextMeasurer()
    val detailInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .then(surface)
            .clip(shape)
            .onGloballyPositioned { coords ->
                if (coords.size.width > 0 && coords.size.height > 0) {
                    onCardBounds?.invoke(
                        Rect(
                            coords.positionInRoot(),
                            Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                        ),
                    )
                }
            }
            // 三键各自 clickable 优先消费正文之外的媒体动作；点击歌曲/艺术家/空白区域展开详情
            // indication=null 去掉按压时覆盖整卡的默认 ripple 压暗遮罩
            .then(
                if (!editing && onDetailClick != null) {
                    Modifier.clickable(
                        onClick = onDetailClick,
                        indication = null,
                        interactionSource = detailInteraction,
                    )
                } else Modifier,
            ),
    ) {
        // 全景封面：顶部贴卡片顶、左右贴卡片边，正方形居中裁切；
        // 与详情卡片同口径的大区间柔和 alpha 渐变，让叠层控件下方自然淡出
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .aspectRatio(1f)
                .let { if (plain) it else it.mediaCoverFade() },
        ) {
            MediaCoverImage(
                art = media?.albumArt,
            ) {
                // 未在播放或播放无封面曲目时整卡纯色莫奈背景，不放封面渐变占位与装饰图标。
                if (!plain) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        accent.copy(alpha = 0.85f),
                                        cardBg.copy(alpha = 0.95f),
                                    ),
                                ),
                            ),
                    )
                }
            }
        }
        // 控件层盖在封面之上：歌名/艺术家带莫奈大圆角渐变色块，三键整行平分对齐
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MediaTextBackdrop(
                color = textBackdrop,
                enabled = !plain,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // 歌曲名跑马灯：实测文本宽度超过可用宽度才滚动，短标题保持居中不闪动
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val density = LocalDensity.current
                        val titleOverflow = remember(title, titleStyle, maxWidth) {
                            measurer.measure(title, titleStyle).size.width > with(density) { maxWidth.toPx() }
                        }
                        Text(
                            title,
                            modifier = Modifier
                                .widthIn(max = maxWidth)
                                .then(if (titleOverflow) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
                            style = titleStyle,
                            color = fg,
                            textAlign = if (titleOverflow) TextAlign.Start else TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val artist = media?.artist?.takeIf { it.isNotBlank() }
                    if (artist != null) {
                        Text(
                            artist,
                            modifier = Modifier.fillMaxWidth(),
                            style = previewLabelTextStyle(),
                            color = fg.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // 与媒体详情卡片完全一致的 M3E 三键（紧凑尺寸），共享相邻连通挤压 + 脉冲动画
            QSStyleM3eMediaControls(
                playing = media?.playing == true,
                tint = fg,
                onPrimary = onAccent,
                accent = accent,
                inactive = outline.copy(alpha = 0.22f),
                onAction = { action -> onAction?.invoke(action) },
                compact = true,
                enabled = !editing,
                palette = palette,
            )
        }
    }
}

/**
 * 媒体详情卡片（容器变换 + 内容等比缩放）：
 * 从媒体卡片原位（[anchor]）用 M3 Expressive `defaultSpatialSpec`（spring 0.8/380，
 * 与 ROM 自带控制中心详细菜单卡片同一动画参数）连贯放大到展开矩形；
 * 卡片半透明、无压暗遮罩，内容以展开态固定尺寸排版并整体等比缩放（无内部重排位移），
 * [onProgress] 同步隐藏状态栏与其余磁贴。
 * 内容：贴顶贴边的正方形全景封面（下缘大区间柔和 alpha 渐变）→ 其上层叠歌曲信息、
 * 时间 + M3E 拖拽进度条与三键播放控制。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QSStyleMediaDetailOverlay(
    open: State<Boolean>,
    anchor: State<Rect?>,
    colors: QSStyleColors,
    mediaState: State<QSStyleMediaData?>,
    progressState: State<QSStyleMediaProgress>,
    onAction: (String) -> Unit,
    onProgress: (Float) -> Unit,
    onDismiss: () -> Unit,
    /** 「未在播放」态显示文案，与 2×2 媒体磁贴一致。 */
    notPlayingLabel: String = "未在播放",
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open.value) {
        progress.animateTo(
            if (open.value) 1f else 0f,
            MotionScheme.expressive().defaultSpatialSpec<Float>(),
        ) {
            onProgress(value.coerceIn(0f, 1f))
        }
        // 收起动画落定后显式归零，确保状态栏/磁贴透明度与触摸门控必然还原
        if (!open.value) onProgress(0f)
    }
    // ★ 只在「是否可见」布尔翻转时重组（整个展开/收起期间两次），
    //   绝不在组合层逐帧读 progress.value —— 否则详情浮层连同封面、文字、
    //   拖拽条、三键控制每帧全量重组，拖拽时表现为明显掉帧。
    val shown by remember { derivedStateOf { progress.value > 0.001f } }
    if (!shown) return
    val density = LocalDensity.current
    val dismissInteraction = remember { MutableInteractionSource() }
    val media = mediaState.value
    val playback = progressState.value
    val idle = media == null
    // 切歌时莫奈配色渐变，与封面交叉淡入淡出同步
    val palette = animatedMediaPalette(media?.palette)
    // 莫奈取色背景色：有封面取封面莫奈背景，无封面与普通 QS 磁贴未激活背景一致
    val monetBg = palette?.background ?: colors.sliderTrack
    // 封面莫奈取色：浅/深背景随封面亮暗切换，前景与背景反色；无封面回退全局配色
    val cardFg = palette?.foreground ?: colors.iconTint
    val textBackdrop = palette?.background?.copy(alpha = 1f)
        ?: colors.sliderTrack
    // 骨架照搬 QsTileDetailCardHooks.applyTransform：展开允许轻微过冲，收起 clamp 防翻转；
    // 卡片前段淡入、内容后段 fade-through；不画 50% 黑压暗 scrim。
    // 所有进度读取均下推到 graphicsLayer / 点击回调，展开与收起全程零逐帧重组。
    fun safeProgress(): Float = progress.value.coerceIn(0f, 1f)
    fun cardAlpha(): Float = ((safeProgress() - 0.08f) / 0.42f).coerceIn(0f, 1f)
    fun contentAlpha(): Float = ((safeProgress() - 0.42f) / 0.58f).coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                enabled = true,
                onClick = { if (progress.value > 0.5f) onDismiss() },
                indication = null,
                interactionSource = dismissInteraction,
            ),
    ) {
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        with(density) {
            // 与 QsTileDetailCardHooks.showCardNow 同口径：宽 min(屏宽 0.9, 440dp)、
            // 高 min(屏高 0.88, 800dp)，Gravity.CENTER 居中。
            val cardW = minOf(w * 0.9f, 440.dp.toPx())
            val cardH = minOf(h * 0.88f, 800.dp.toPx())
            val target = Rect(
                (w - cardW) / 2f,
                (h - cardH) / 2f,
                (w + cardW) / 2f,
                (h + cardH) / 2f,
            )
            val from = anchor.value?.takeIf { it.width > 0f && it.height > 0f }
                ?: Rect(target.center.x - 20.dp.toPx(), target.center.y - 20.dp.toPx(),
                    target.center.x + 20.dp.toPx(), target.center.y + 20.dp.toPx())
            // buildGeom：起点矩形 → 目标矩形的 container transform（pivot 左上）
            val sx0 = (from.width / cardW).coerceAtLeast(0.01f)
            val sy0 = (from.height / cardH).coerceAtLeast(0.01f)
            val tx0 = from.left - target.left
            val ty0 = from.top - target.top
            // 自绘锚点圆角 20dp，起点按 min(r, min(w,h)/2) 与磁贴对齐，终点 20dp
            val radius = 20.dp.toPx()
            val startRadius = minOf(radius, minOf(from.width, from.height) / 2f)
            // 全景封面：卡片等宽正方形，顶部/左右贴满卡片边缘，居中裁切；
            // 控件叠在封面之上，封面下缘用大区间柔和 alpha 渐变淡出，保留卡片半透明底色
            val coverHeight = cardW
            Box(
                modifier = Modifier
                    .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                    .size(cardW.toDp(), cardH.toDp())
                    .graphicsLayer {
                        val raw = progress.value
                        val safe = raw.coerceIn(0f, 1f)
                        val geomU = if (open.value) raw else safe
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = lerpF(sx0, 1f, geomU)
                        scaleY = lerpF(sy0, 1f, geomU)
                        translationX = lerpF(tx0, 0f, geomU)
                        translationY = lerpF(ty0, 0f, geomU)
                        alpha = cardAlpha()
                        // 圆角裁剪随进度连续变化：放在 graphicsLayer 内，只更新 RenderNode clip，零重组
                        shape = RoundedCornerShape(lerpF(startRadius, radius, safe) / density.density)
                        clip = true
                    }
                    // 纯 flat 莫奈取色圆角填充，随封面亮暗切换浅/深；无压暗 scrim
                    .background(monetBg)
                    // 卡片自身吃掉点击，避免点封面/歌名等空白处误触发背景的 dismiss
                    .clickable(
                        enabled = true,
                        onClick = {},
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(coverHeight.toDp())
                        // 离屏合成让 DstIn 只衰减封面自身 alpha，不叠加任何 scrim 遮罩，
                        // 卡片背景半透明质感保持不变
                        .mediaCoverFade(),
                ) {
                    MediaCoverImage(
                        art = media?.albumArt,
                    ) {
                        // 背景与装饰图标统一为莫奈取色背景色：装饰图标融入背景，不再显示白色播放三角
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(monetBg),
                        )
                    }
                }
                // 控件层叠在封面之上：整体上移一点避免三键穿出卡片，文字字号统一 ×1.5
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = 12.dp)
                        .graphicsLayer { alpha = contentAlpha() }
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // 歌曲名 / 艺术家（超宽跑马灯），跟随封面莫奈前景色
                    val fg = cardFg
                    // 未在播放时与磁贴同口径显示「未在播放」，不显示破折号占位
                    val title = media?.title?.takeIf { it.isNotBlank() } ?: notPlayingLabel
                    fun TextStyle.enlarged(): TextStyle {
                        val unspecified = androidx.compose.ui.unit.TextUnit.Unspecified
                        return copy(
                            fontSize = fontSize * 1.5f,
                            lineHeight = if (lineHeight != unspecified) lineHeight * 1.5f else unspecified,
                        )
                    }
                    val titleStyle = previewBlockTextStyle().enlarged()
                    val labelStyle = previewLabelTextStyle().enlarged()
                    val measurer = rememberTextMeasurer()
                    // 歌曲名 / 艺术家共用莫奈大圆角渐变背衬色块；未在播放时不用文字背衬遮罩
                    MediaTextBackdrop(
                        color = textBackdrop,
                        enabled = !idle,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val titleOverflow = remember(title, titleStyle, maxWidth) {
                                    measurer.measure(title, titleStyle).size.width >
                                        with(density) { maxWidth.toPx() }
                                }
                                Text(
                                    title,
                                    modifier = Modifier
                                        .widthIn(max = maxWidth)
                                        .then(
                                            if (titleOverflow) Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                            else Modifier,
                                        ),
                                    style = titleStyle,
                                    color = fg,
                                    textAlign = if (titleOverflow) TextAlign.Start else TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val artist = media?.artist.orEmpty()
                            if (artist.isNotBlank()) {
                                Text(
                                    artist,
                                    modifier = Modifier.fillMaxWidth(),
                                    style = labelStyle,
                                    color = fg.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    // 未在播放时隐藏歌曲进度条与左右进度时间显示
                    if (!idle) {
                        // M3E 拖拽进度条（左上当前进度 / 右上总时长 + 分段轨道 + 竖条 handle + 播放波浪）
                        QSStyleM3eSeekBar(
                            fraction = if (playback.durationMs > 0L) {
                                (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f,
                            durationMs = playback.durationMs,
                            playing = media.playing,
                            accent = fg,
                            track = fg.copy(alpha = 0.28f),
                            timeColor = fg.copy(alpha = 0.72f),
                            timeStyle = labelStyle,
                            // 曲目切换标识：变化时立即对齐新曲目进度，不走上一首的跟随动画
                            trackKey = "${media.title}\u0000${media.artist}\u0000${mediaArtFingerprint(media.albumArt)}",
                            onSeek = { f -> onAction("seek:${(f * playback.durationMs).toLong()}") },
                        )
                    }
                    // M3E 三键控制：QS 磁贴同款左右连通挤压 + G2 连续圆角保持
                    QSStyleM3eMediaControls(
                        playing = media?.playing == true,
                        tint = fg,
                        onPrimary = colors.onPrimary,
                        accent = colors.primary,
                        inactive = colors.outline.copy(alpha = 0.22f),
                        onAction = onAction,
                        palette = palette,
                    )
                }
            }
        }
    }
}

/**
 * M3E 拖拽进度条，沿用自定义几何并整体放大：
 * 6dp 分段轨道、6×26dp 圆角竖条 handle（按下收窄 38%）、两侧 5dp 间隔，
 * 无竖条旁的额外尾点；播放时以与轨道同粗的波浪**替代**已播放直线段（不再重叠细线），
 * 上方左为当前播放进度、右为歌曲总时长。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QSStyleM3eSeekBar(
    fraction: Float,
    durationMs: Long,
    playing: Boolean,
    accent: Color,
    track: Color,
    timeColor: Color,
    /** 详情卡片传入 ×1.5 时间文字样式；2×2 磁贴沿用默认小号样式。 */
    timeStyle: TextStyle? = null,
    onSeek: (Float) -> Unit,
    /** 曲目标识：变化时拖拽条以 420ms「从快到慢」缓出位移到新曲目进度。 */
    trackKey: Any? = null,
) {
    val animFraction = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    /** 区分「点击定位」与「按住拖动」：仅真正 Move 后才跟手 snap，点击走非线性位移。 */
    var moved by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    var pressTarget by remember { mutableFloatStateOf(0f) }
    val press = remember { Animatable(0f) }
    // 由快到慢（单调减速）的非线性位移：打开详情时手柄从 0 滑向当前进度，
    // 以及点击轨道任意位置时手柄滑向落点，均使用同一条缓出曲线。
    val seekSpec = tween<Float>(420, easing = CubicBezierEasing(0.12f, 0.86f, 0.28f, 1f))
    /** 播放进度以 1s 节奏匀速跟随，与「点击定位 / 展开」的 420ms 非线性缓出分开。 */
    val followSpec = tween<Float>(1000, easing = LinearEasing)
    /** 仅用户点击定位时递增；首次组合（-1→0）即详情展开，同样走非线性缓出。 */
    var seekToken by remember { mutableStateOf(0L) }
    var lastSeekToken by remember { mutableStateOf(-1L) }
    /** 点击定位的落点在 Press 时锁定，不被随后到达的播放位置回写改写。 */
    var seekTarget by remember { mutableFloatStateOf(0f) }
    /** 非线性位移进行中：屏蔽逐秒播放位置回写，绝不打断 420ms 缓出。 */
    val seeking = remember { mutableStateOf(false) }
    // ★ 切歌时新曲目进度与上一首不连续（常从上首 0.7 跳回 0）：
    //   不能交给 followSpec 的 1000ms 线性跟随（异常缓慢），也不能瞬间 snapTo
    //   （缺少位移动画）；与点击定位 / 详情展开共用 seekSpec 的 420ms「从快到慢」
    //   缓出。动画期间 seeking.value=true 屏蔽逐秒播放位置回写，保证曲线完整播完。
    //   必须放在其余 effect 之前，先清掉残留定位态再启动切歌缓出。
    LaunchedEffect(trackKey) {
        dragging = false
        moved = false
        seekToken = lastSeekToken
        seeking.value = true
        try {
            animFraction.animateTo(fraction.coerceIn(0f, 1f), seekSpec)
        } finally {
            seeking.value = false
        }
    }
    // seeking 纳入 key：420ms 缓出结束后自动恢复逐秒跟随，不依赖下一次 fraction 变化
    LaunchedEffect(fraction, dragging, seeking.value) {
        if (dragging || seeking.value) return@LaunchedEffect
        // 播放中逐秒推进：线性匀速跟随，不再每秒重启缓出动画造成「追一下、停一下」
        animFraction.animateTo(fraction.coerceIn(0f, 1f), followSpec)
    }
    // ★ 手指拖动跟手：仅在开始拖动时启动一次 snapshotFlow 收集，全程不因 Move 重启协程；
    //   旧写法 LaunchedEffect(dragging, moved, dragFraction) 每次 Move 都重启，
    //   叠加宿主乐观更新 progressState 触发的重组，是拖拽条卡顿的直接来源。
    //   snapTo 同时打断 Press 时启动的定位缓出，无缝交接给手指。
    LaunchedEffect(dragging, moved) {
        if (!dragging || !moved) return@LaunchedEffect
        snapshotFlow { dragFraction }.collect { animFraction.snapTo(it) }
    }
    // ★ 非线性定位只由 seekToken 驱动：抬手（dragging 翻转）与播放位置回写都不
    //   重启/取消本 effect，确保详情展开与点击定位的 420ms「从快到慢」缓出完整播完；
    //   否则抬手瞬间缓出被截断，剩余距离被 followSpec 线性接管，曲线就变了。
    LaunchedEffect(seekToken) {
        if (seekToken == lastSeekToken) return@LaunchedEffect
        lastSeekToken = seekToken
        val target = (if (seekToken == 0L) fraction else seekTarget).coerceIn(0f, 1f)
        seeking.value = true
        try {
            animFraction.animateTo(target, seekSpec)
        } finally {
            seeking.value = false
        }
    }
    LaunchedEffect(pressTarget) {
        press.animateTo(pressTarget, MotionScheme.expressive().fastSpatialSpec<Float>())
    }
    // 播放 ↔ 暂停时波浪振幅平滑过渡：0 即直线、1 为完整波浪，不会出现突变
    val waveBlend = remember { Animatable(0f) }
    LaunchedEffect(playing, dragging) {
        waveBlend.animateTo(
            if (playing && !dragging) 1f else 0f,
            tween(340, easing = FastOutSlowInEasing),
        )
    }
    val waveTransition = rememberInfiniteTransition(label = "media_seek_wave")
    // 在 Draw 阶段读 State，波浪逐帧推进零重组
    val wavePhase = waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "media_seek_wave_phase",
    )
    // 左侧时间文字跟随手柄的真实动画位置；derivedStateOf 仅在格式化秒数变化时重组，
    // 拖动时不再每次 Move 都重组时间 Text。
    val shownTime by remember(durationMs) {
        derivedStateOf {
            val f = if (dragging && moved) dragFraction else animFraction.value
            formatMediaTime((f * durationMs).toLong())
        }
    }
    // onSeek 在宿主乐观更新播放进度时会随重组更换实例：用 rememberUpdatedState +
    // pointerInput(Unit) 避免每次重组重建手势协程、打断正在进行的拖动。
    val onSeekState = rememberUpdatedState(onSeek)
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val segmentPath = remember { android.graphics.Path() }
    val radii = remember { FloatArray(8) }
    val wavePath = remember { android.graphics.Path() }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                shownTime,
                style = timeStyle ?: previewLabelTextStyle(),
                color = timeColor,
                maxLines = 1,
            )
            Text(
                formatMediaTime(durationMs),
                style = timeStyle ?: previewLabelTextStyle(),
                color = timeColor,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) {
                var lastSeekSent = 0L
                awaitPointerEventScope {
                    while (true) {
                        // Initial pass 优先于父级详情背景的 dismiss 点击，拖动绝不误关浮层
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        fun fractionAt(x: Float): Float =
                            (x / size.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        when (ev.type) {
                            PointerEventType.Press -> {
                                val down = ev.changes.firstOrNull { it.pressed } ?: continue
                                down.consume()
                                dragging = true
                                moved = false
                                pressTarget = 1f
                                dragFraction = fractionAt(down.position.x)
                                seekTarget = dragFraction
                                seekToken++
                                lastSeekSent = android.os.SystemClock.uptimeMillis()
                                onSeekState.value(dragFraction)
                            }
                            PointerEventType.Move -> if (dragging) {
                                val move = ev.changes.firstOrNull { it.pressed } ?: continue
                                move.consume()
                                moved = true
                                dragFraction = fractionAt(move.position.x)
                                val now = android.os.SystemClock.uptimeMillis()
                                if (now - lastSeekSent >= 90L) {
                                    lastSeekSent = now
                                    onSeekState.value(dragFraction)
                                }
                            }
                            PointerEventType.Release -> if (dragging) {
                                val up = ev.changes.firstOrNull { !it.pressed } ?: continue
                                up.consume()
                                dragging = false
                                moved = false
                                pressTarget = 0f
                                onSeekState.value(dragFraction)
                            }
                            else -> if (dragging && ev.changes.any { !it.pressed }) {
                                ev.changes.forEach { it.consume() }
                                dragging = false
                                moved = false
                                pressTarget = 0f
                            }
                        }
                    }
                }
            },
    ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val cy = size.height / 2f
                val halfTrack = 3.dp.toPx()
                // 按下收窄动画只在 Draw 阶段读 press.value，零重组
                val p = press.value.coerceIn(0f, 1f)
                // 竖条手柄加粗到 6dp、加高到 26dp，与 6dp 轨道同宽且按下收窄 38%
                val sepW = 6.dp.toPx() * (1f - 0.38f * p)
                val sepR = sepW / 2f
                val sepHalfH = 13.dp.toPx()
                val gap = 5.dp.toPx()
                // Draw 阶段读进度，播放逐帧只重绘不重组；点击定位走 animFraction 的非线性位移
                val drawFraction = if (dragging && moved) dragFraction else animFraction.value
                // 竖条中心沿「左内边距→右内边距」映射，0%/100% 时轨道端点仍对齐且竖条不越界
                val usable = (w - 2f * (sepR + gap)).coerceAtLeast(0f)
                val endX = sepR + gap + (drawFraction * usable).coerceIn(0f, usable)
                val beforeRight = (endX - sepR - gap).coerceAtLeast(0f)
                val afterLeft = (endX + sepR + gap).coerceAtMost(w)
                val top = cy - halfTrack
                val bottom = cy + halfTrack
                fun drawSegment(left: Float, right: Float, color: Color, roundLeft: Boolean, roundRight: Boolean) {
                    if (right - left <= 0.5f) return
                    radii[0] = if (roundLeft) halfTrack else 0f
                    radii[1] = if (roundLeft) halfTrack else 0f
                    radii[2] = if (roundRight) halfTrack else 0f
                    radii[3] = if (roundRight) halfTrack else 0f
                    radii[4] = if (roundRight) halfTrack else 0f
                    radii[5] = if (roundRight) halfTrack else 0f
                    radii[6] = if (roundLeft) halfTrack else 0f
                    radii[7] = if (roundLeft) halfTrack else 0f
                    segmentPath.rewind()
                    segmentPath.addRoundRect(
                        android.graphics.RectF(left, top, right, bottom),
                        radii,
                        android.graphics.Path.Direction.CW,
                    )
                    paint.color = color.toArgb()
                    paint.style = android.graphics.Paint.Style.FILL
                    drawIntoCanvas { it.nativeCanvas.drawPath(segmentPath, paint) }
                }
                // 播放/暂停通过 waveBlend 平滑过渡：振幅按 blend 缩放，lineWidth 始终等于轨道高度，
                // blend→0 时波浪自然收敛为直线，无突变、无粗细跳变、无双线重叠
                val blend = waveBlend.value.coerceIn(0f, 1f)
                val waveActive = blend > 0.005f && beforeRight > 14.dp.toPx()
                if (!waveActive) {
                    drawSegment(0f, beforeRight, accent, roundLeft = true, roundRight = false)
                }
                drawSegment(afterLeft, w, track, roundLeft = false, roundRight = true)
                if (waveActive) {
                    val amp = 3.dp.toPx() * blend
                    val waveLen = 40.dp.toPx()
                    // ★ 每 1000ms 周期正好推进一个完整波长：wavePhase 在 1→0 Restart 时
                    //   (phase * waveLen) % waveLen 相位连续。旧值 34dp 非波长整数倍，
                    //   Restart 瞬间相位倒退 34/40 周期，与读秒同频，肉眼即「卡一下」。
                    val shift = (wavePhase.value * waveLen) % waveLen
                    val k = 2f * kotlin.math.PI.toFloat() / waveLen
                    wavePath.rewind()
                    var x = 0f
                    var first = true
                    while (x <= beforeRight) {
                        val y = cy + amp * kotlin.math.sin((x + shift) * k)
                        if (first) { wavePath.moveTo(x, y); first = false } else wavePath.lineTo(x, y)
                        // 3px 采样步长：40dp 波长仍有约 40 点/周期，曲线平滑且每帧少 1/3 计算量
                        x += 3f
                    }
                    val waveEndY = cy + amp * kotlin.math.sin((beforeRight + shift) * k)
                    wavePath.lineTo(beforeRight, waveEndY)
                    paint.color = accent.toArgb()
                    paint.style = android.graphics.Paint.Style.STROKE
                    // 与轨道同粗的线宽，波浪本身就是已播放段
                    paint.strokeWidth = halfTrack * 2f
                    paint.strokeCap = android.graphics.Paint.Cap.ROUND
                    drawIntoCanvas { it.nativeCanvas.drawPath(wavePath, paint) }
                    // 波浪左端圆帽（激活轨道的端点圆）
                    val firstY = cy + amp * kotlin.math.sin(shift * k)
                    drawCircle(color = accent, radius = halfTrack, center = Offset(0f, firstY))
                    paint.style = android.graphics.Paint.Style.FILL
                }
                // 中央竖条 handle（按下收窄 38%；移除左侧尾点，避免与竖条并排出现多余小点）
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(endX - sepR, cy - sepHalfH),
                    size = Size(sepW, sepHalfH * 2f),
                    cornerRadius = CornerRadius(sepR),
                )
            }
        }
    }
}

/** 媒体时长格式化：mm:ss，超过一小时为 h:mm:ss。 */
private fun formatMediaTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

private data class QsMediaBtnSpec(
    val icon: String,
    val tint: Color,
    val container: Color,
    val size: Dp,
    val action: String,
    /** 静止态圆角占比：1f 为圆形，<1f 为圆角矩形（播放态中间播放/暂停键）。 */
    val baseCorner: Float = 1f,
)

/**
 * M3E 三键控制：与 QS 磁贴同一套 Amalor 连通宽度按压/脉冲——
 * 按下按钮横向扩张 22.5%，仅左右相邻按钮等量吸收，整行总宽恒定；
 * 长按保持扩张与 G2 圆角状态，快速单击仍走完脉冲至峰值再回弹；
 * 无上下压扁/位移，图标反向补偿防变形。[compact] 用于 2×2 媒体 QS 磁贴。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QSStyleM3eMediaControls(
    playing: Boolean,
    tint: Color,
    onPrimary: Color,
    accent: Color,
    inactive: Color,
    onAction: (String) -> Unit,
    compact: Boolean = false,
    enabled: Boolean = true,
    /** 封面莫奈取色：非空时三键统一取前景色，按钮背景不透明度加大。 */
    palette: QSStyleMediaPalette? = null,
) {
    val density = LocalDensity.current.density
    val sizes = if (compact) listOf(30.dp, 36.dp, 30.dp) else listOf(56.dp, 64.dp, 56.dp)
    val press = remember(density, compact) {
        QsMediaPressBar(3, density).also { bar ->
            bar.setWidths(FloatArray(3) { i -> sizes[i].value * density })
        }
    }
    DisposableEffect(press) { onDispose { press.dispose() } }
    // 有封面莫奈色时：图标与中间键取前景色，上一首/下一首背景取前景色 0.34 alpha（明显加大不透明度）；
    // 无封面时回退全局配色，同样提高上一首/下一首背景不透明度（0.22 → 0.38）
    val btnFg = palette?.foreground ?: tint
    val btnBg = palette?.foreground?.copy(alpha = 0.34f) ?: inactive.copy(alpha = 0.38f)
    val centerBg = palette?.foreground ?: accent
    val centerIcon = if (palette != null) {
        palette.background.copy(alpha = 1f)
    } else onPrimary
    val items = listOf(
        QsMediaBtnSpec(MediaIconPaths.PREV, btnFg, btnBg, sizes[0], "prev"),
        QsMediaBtnSpec(
            if (playing) MediaIconPaths.PAUSE else MediaIconPaths.PLAY,
            centerIcon, centerBg, sizes[1],
            if (playing) "pause" else "play",
            // 播放态中间键本身就是圆角矩形；暂停态为圆形，按下仍走 G2 连续圆角变换
            baseCorner = if (playing) 0.42f else 1f,
        ),
        QsMediaBtnSpec(MediaIconPaths.NEXT, btnFg, btnBg, sizes[2], "next"),
    )
    // 两处统一平分整行宽度：无贴左、无硬编码间距，剩余空间由 SpaceEvenly 均分
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            QSStyleM3eMediaButton(
                iconData = item.icon,
                tint = item.tint,
                containerColor = item.container,
                buttonSize = item.size,
                baseCorner = item.baseCorner,
                iconRatio = if (compact) 0.54f else 0.42f,
                press = press,
                index = index,
                enabled = enabled,
                onClick = { onAction(item.action) },
            )
        }
    }
}

@Composable
private fun QSStyleM3eMediaButton(
    iconData: String,
    tint: Color,
    containerColor: Color,
    buttonSize: Dp,
    baseCorner: Float,
    /** 图标相对按钮直径的占比；紧凑磁贴三键适当放大以保证小尺寸下清晰可读。 */
    iconRatio: Float = 0.42f,
    press: QsMediaPressBar,
    index: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val bgPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val bgPath = remember { android.graphics.Path() }
    val pressing by remember(press) { derivedStateOf { press.running.value } }
    val motion = if (pressing) {
        Modifier.graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = press.scaleAt(index)
            translationX = press.shiftAt(index)
        }
    } else Modifier
    Box(
        modifier = Modifier
            .size(buttonSize)
            .then(motion)
            .drawBehind {
                val p = press.pressAt(index).coerceIn(0f, 1f)
                // 与 QS 磁贴一致的 G2 连续圆角百分比变换：
                // 圆形静止态（1.0）按压过渡到 0.42；播放态中间键已是 0.42 圆角矩形，按压再收紧到 0.32
                val cornerFraction = if (baseCorner < 0.99f) {
                    (baseCorner - 0.10f * p).coerceIn(0f, 1f)
                } else {
                    (1f - 0.58f * p).coerceIn(0f, 1f)
                }
                appendG2RoundedRect(
                    bgPath, size.width, size.height,
                    minOf(size.width, size.height) * 0.5f * cornerFraction,
                )
                bgPaint.color = containerColor.toArgb()
                bgPaint.style = android.graphics.Paint.Style.FILL
                drawIntoCanvas { it.nativeCanvas.drawPath(bgPath, bgPaint) }
            }
            .pointerInput(enabled, press, index, onClick) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    var pressed = false
                    while (true) {
                        val ev = awaitPointerEvent(
                            androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                        )
                        when (ev.type) {
                            PointerEventType.Press -> {
                                val down = ev.changes.firstOrNull { it.pressed } ?: continue
                                down.consume()
                                pressed = true
                                press.down(index)
                            }
                            PointerEventType.Release -> {
                                val change = ev.changes.firstOrNull { !it.pressed } ?: continue
                                change.consume()
                                val inside = change.position.x >= 0f && change.position.x <= size.width &&
                                    change.position.y >= 0f && change.position.y <= size.height
                                val wasPressed = pressed
                                pressed = false
                                press.up(index)
                                if (wasPressed && inside) onClick()
                            }
                            else -> if (ev.changes.any { !it.pressed }) {
                                ev.changes.forEach { it.consume() }
                                if (pressed) press.up(index)
                                pressed = false
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(buttonSize * iconRatio)
                .graphicsLayer {
                    scaleX = 1f / press.scaleAt(index).coerceAtLeast(0.5f)
                },
        ) {
            val path = sliderIconPath(iconData)
            val s = size.width / 24f
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = tint.toArgb()
            drawIntoCanvas { c ->
                val native = c.nativeCanvas
                native.save()
                native.scale(s, s)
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
    /** 系统省电模式开启：电池高亮色改为黄色。 */
    val powerSaver: Boolean = false,
    /** 系统低电状态（ACTION_BATTERY_LOW / ROM batterymeter_color_levels）：电池高亮色改为系统 error 红。 */
    val lowBattery: Boolean = false,
    /** 已连接蓝牙媒体设备电量 0..100；-1 表示不支持或不可用，此时蓝牙位显示普通图标。 */
    val btBatteryLevel: Int = -1,
    /** 自绘网络类型字样（由系统链路识别后映射为 LTE / 5G / 3G / 2G）。 */
    val networkType: String = "",
    /** overlay 未覆盖该 slot 时回落到系统原图标。 */
    val fallback: android.graphics.drawable.Drawable? = null,
)

private const val QS_OVERLAY_PKG = "com.android.systemui.overlay"

/**
 * 蓝牙媒体设备电量 → overlay 中 ROM 原生的 10 档「蓝牙 + 右侧电量条」整合图标。
 * 档位按图标实际填充高度精确对齐 ROM PhoneStatusBarPolicy（每格 10%）：
 * black_9=10/10 … black_3=4/10、low_2=3/10、low_1=2/10、black_0=0/10。
 * 返回 null 表示电量不可得，此时回退到系统原生 fallback（ROM 自身已带电量条），
 * 绝不用无电量条的 stat_sys_data_bluetooth 覆盖系统图标。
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
    level >= 30 -> "stat_bt_battery_low_2"
    level >= 20 -> "stat_bt_battery_low_1"
    else -> "stat_bt_battery_black_0"
}

/** 系统 slot/类型 → overlay 图标资源名；返回 null 表示回落到系统原 Drawable。 */
private fun overlayIconName(item: QSStyleStatusIcon): String? {
    val s = item.slot.lowercase()
    return when (item.kind) {
        // 移动信号严格使用自绘 overlay 的 single 图标；信号强度与特殊状态均由系统链路
        // 解析为 0..4 档，无服务 / 运营商变化等特殊状态统一落到 single_0（无格）图标。
        "mobile" -> "stat_signal_signal_lte_single_${item.level.coerceIn(0, 4)}_os17"
        "wifi" -> "stat_signal_wifi_signal_${item.level.coerceIn(0, 4)}_os17"
        "battery" -> "stat_battery_horizontal_frame"
        else -> when {
            s.contains("alarm") -> "stat_sys_alarm"
            s.contains("bluetooth") -> bluetoothBatteryIconName(item.btBatteryLevel)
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
    /** 状态栏显示区域行高（dp，16~64，默认 24），随 scale 等比缩放；各控件在行内垂直居中。 */
    rowHeightDp: Int = 24,
    batteryPercent: String = NevisConfig.QS_BATTERY_PERCENT_INSIDE,
    batteryStyle: String = NevisConfig.QS_BATTERY_STYLE_SOLID,
    /** 时钟与日期文字直接取自 Onyx 原生 QS 面板（qs_status_info 中的 Clock / DateView）。 */
    clockText: State<String>? = null,
    dateText: State<String>? = null,
    dateAlign: String = NevisConfig.QS_STATUS_BAR_ALIGN_LEFT,
    dateOffsetPercent: Int = 0,
    statusHint: State<QsTileStatusHint?>? = null,
    /** 系统低电高亮色（ROM `?android:colorError`）；预览模式用默认红。 */
    batteryLowColor: Color = Color(0xFFFF453A),
    modifier: Modifier = Modifier,
) {
    val raw = statusIcons?.value.orEmpty()
    // 磁贴状态切换提示：状态栏渐隐 → 文字渐显 → 停留 2s → 文字渐隐 → 状态栏渐显。
    // 两段 alpha 只改 RenderNode 属性，不触发整棵状态栏子树逐帧重组。
    val barAlpha = remember { Animatable(1f) }
    val hintAlpha = remember { Animatable(0f) }
    val hintText = remember { mutableStateOf<String?>(null) }
    val hint = statusHint?.value
    LaunchedEffect(hint) {
        if (hint == null) return@LaunchedEffect
        hintText.value = hint.text
        // 连续切换：若上一条提示仍在显示，直接续时并更新文字，避免闪烁重播。
        if (hintAlpha.value < 0.99f) {
            barAlpha.animateTo(0f, tween(160))
            hintAlpha.animateTo(1f, tween(180))
        }
        delay(2000)
        hintAlpha.animateTo(0f, tween(160))
        barAlpha.animateTo(1f, tween(180))
        hintText.value = null
    }
    // 电池恒定排在最右，其余保持系统 StatusIconContainer 顺序
    val items = remember(raw) {
        raw.filter { it.kind != "battery" } + raw.filter { it.kind == "battery" }
    }
    // 充电闪电独立存在度动画：插入/移除时平滑撑开并从右侧滑入，带动同槽位让位
    val batteryCharging = items.any { it.kind == "battery" && it.charging }
    val chargePresence = remember { Animatable(0f) }
    LaunchedEffect(batteryCharging) {
        chargePresence.animateTo(
            if (batteryCharging) 1f else 0f,
            tween(260, easing = FastOutSlowInEasing),
        )
    }
    val tintArgb = tint.toArgb()
    val context = LocalContext.current
    val roundedFamily = remember(context) { FontFamily(loadGoogleSansRounded(context)) }
    val batteryTypeface = remember(context) { loadGoogleSansRounded(context) }
    val batteryPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    // 缩放系数：直接烘焙进所有尺寸、字号与绘制 bounds，不使用 Row.graphicsLayer 放大
    // （graphicsLayer 会先按 17×16dp 光栅化再位图拉伸，scale>1 时图标明显发糊）
    val s = scale.coerceIn(0.5f, 3f)
    // 可调行高：与大小倍率同比例缩放，默认 24dp*s 与原有默认高度一致；
    // 下限 16dp*s 保证 16dp*s 图标与 16dp*s 行高文字始终不被裁切。
    val rowHeight = rowHeightDp.coerceIn(16, 64).dp * s
    // 与图标 Canvas 的 16.dp*s 高度严格对齐的行高基线（网络类型/提示文字字号取 82%）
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
    val batteryChargingColor = Color(0xFF34C759)
    val batteryPowerSaveColor = Color(0xFFFFCC00)
    val resolved = remember(items, overlayRes) {
        items.map { item ->
            val drw = if (item.kind == "battery") null else {
                val name = overlayIconName(item)
                val d = if (name != null) overlayDrawable(overlayRes, name) else null
                d ?: item.fallback?.let { src ->
                    val copy = runCatching {
                        src.constantState?.newDrawable()?.mutate() ?: src.mutate()
                    }.getOrDefault(src)
                    // SignalDrawable 的信号格数/无服务编码存在实例 level 中，
                    // newDrawable() 不复制 level，必须显式带过来，否则会退回空信号。
                    copy.level = src.level
                    copy
                }
            }
            item to drw
        }
    }
    // 图标增删动画：按 slot 维持稳定的存在度（0~1）。
    // 新增从 0 撑开、移除收缩到 0 后才从显示列表移除；Row 内每个槽位的宽度随存在度
    // 连续变化，其余图标自动平滑位移让位，不做整行重排跳变。
    // 存在度只在 layout / graphicsLayer 的 lambda 中读取，逐帧只跑布局与绘制，零重组。
    val presenceAnims = remember {
        mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()
    }
    /** 每个槽位至多一个活跃存在度动画，避免高频状态刷新重复 launch 相互争抢导致跳变。 */
    val presenceJobs = remember { mutableStateMapOf<String, Job>() }
    val displayedIcons = remember {
        mutableStateOf<List<Pair<String, Pair<QSStyleStatusIcon, android.graphics.drawable.Drawable?>>>>(
            emptyList(),
        )
    }
    var iconsInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(resolved) {
        if (!iconsInitialized) {
            iconsInitialized = true
            displayedIcons.value = resolved.map { it.first.slot to it }
            for (it in resolved) presenceAnims[it.first.slot] = Animatable(1f)
            return@LaunchedEffect
        }
        val desired = resolved.map { it.first.slot to it }
        val desiredMap = desired.toMap()
        val desiredKeys = desiredMap.keys
        val existing = displayedIcons.value
        val existingKeys = existing.map { it.first }.toSet()
        // 保留旧顺序：仍在 desired 的槽位替换为最新数据；退出项暂留原位播放收缩动画。
        val merged = existing.mapNotNull { (key, old) ->
            if (key in desiredKeys) key to desiredMap.getValue(key) else key to old
        }.toMutableList()
        // 新槽位按 desired 中的真实位置插入（不再一律堆到电池前），
        // 保证 LTE 等网络类型图标始终紧跟移动信号，避免增删时图标错位重叠
        for ((key, entry) in desired) {
            if (key in existingKeys) continue
            val desiredPos = desired.indexOfFirst { it.first == key }
            merged.add(desiredPos.coerceIn(0, merged.size), key to entry)
        }
        displayedIcons.value = merged
        for (key in desiredKeys) {
            val anim = presenceAnims.getOrPut(key) { Animatable(0f) }
            if (anim.value < 0.999f) {
                // 若该槽位此前正处于退出收缩，先取消旧动画再反向撑开
                presenceJobs[key]?.cancel()
                presenceJobs[key] = launch {
                    anim.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                    presenceJobs.remove(key)
                }
            }
        }
        for (key in existingKeys - desiredKeys) {
            val anim = presenceAnims[key] ?: continue
            presenceJobs[key]?.cancel()
            presenceJobs[key] = launch {
                anim.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                if (anim.value <= 0.001f && presenceAnims[key] === anim) {
                    displayedIcons.value = displayedIcons.value.filterNot { it.first == key }
                    presenceAnims.remove(key)
                }
                presenceJobs.remove(key)
            }
        }
    }
    val alignMode = when (align) {
        NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> NevisConfig.QS_STATUS_BAR_ALIGN_LEFT
        NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> NevisConfig.QS_STATUS_BAR_ALIGN_CENTER
        else -> NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT
    }
    // 间隔 = 图标组到所选屏幕边的留白，按屏幕宽度比例计算（1~25%，0% 贴边）：
    // 居中时忽略该间隔；时钟的边距与之同值、方向相反。
    val screenWidthDp = with(LocalDensity.current) {
        context.resources.displayMetrics.widthPixels.toDp()
    }
    val offsetDp = if (alignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER) 0.dp
    else screenWidthDp * (offsetPercent.coerceIn(0, 25) / 100f)
    val dateAlignMode = when (dateAlign) {
        NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> NevisConfig.QS_STATUS_BAR_ALIGN_LEFT
        NevisConfig.QS_STATUS_BAR_ALIGN_CENTER -> NevisConfig.QS_STATUS_BAR_ALIGN_CENTER
        else -> NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT
    }
    val dateOffsetDp = if (dateAlignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER) 0.dp
    else screenWidthDp * (dateOffsetPercent.coerceIn(0, 25) / 100f)
    // 状态栏图标 Canvas 16dp*s，按 overlay 资源宽高比居中后实心图形约 11~13dp*s。
    // 中文日期的 em 盒接近字号，取 10sp*s 与图标对齐；时钟为纯数字，实际墨迹高度
    // 约为字号的 70%，取 13sp*s 才能让数字视觉高度与状态图标一致。
    // 两者行高均保持 16dp*s，在图标行内垂直居中；用 iconLineHeight
    // (=16dp*s / fontScale) 推导避免系统字体缩放二次放大。
    val dateTextStyle = TextStyle(
        color = tint,
        fontSize = iconLineHeight * 0.675f,
        fontWeight = FontWeight.Medium,
        lineHeight = iconLineHeight,
    )
    val clockTextStyle = dateTextStyle.copy(fontSize = iconLineHeight * 0.8125f)
    @Composable
    fun statusText(
        text: String,
        modifier: Modifier = Modifier,
        style: TextStyle = dateTextStyle,
    ) {
        Text(
            text = text,
            modifier = modifier,
            style = style,
            maxLines = 1,
            softWrap = false,
        )
    }
    val clock = clockText?.value?.takeIf { it.isNotBlank() }
    val date = dateText?.value?.takeIf { it.isNotBlank() }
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
    Box(modifier = modifier) {
        Column {
        // 日期行：位于时钟与状态栏图标上方；状态图标居中时时钟上移到此行与日期同行。
        // 提示显示时随 barAlpha 一起渐隐，保证状态栏所有文字（日期/时钟/网络类型/百分比）全部隐藏。
        if (date != null || (alignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER && clock != null)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .graphicsLayer { alpha = barAlpha.value },
            ) {
                when (dateAlignMode) {
                    NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> {
                        if (date != null) {
                            statusText(
                                date,
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = dateOffsetDp),
                            )
                        }
                        if (alignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER && clock != null) {
                            statusText(
                                clock,
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = dateOffsetDp),
                                style = clockTextStyle,
                            )
                        }
                    }
                    NevisConfig.QS_STATUS_BAR_ALIGN_RIGHT -> {
                        if (alignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER && clock != null) {
                            statusText(
                                clock,
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = dateOffsetDp),
                                style = clockTextStyle,
                            )
                        }
                        if (date != null) {
                            statusText(
                                date,
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = dateOffsetDp),
                            )
                        }
                    }
                    else -> Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(8.dp * s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 日期居中时，状态图标居中的场景下时钟靠在日期左侧
                        if (alignMode == NevisConfig.QS_STATUS_BAR_ALIGN_CENTER && clock != null) {
                            statusText(clock, style = clockTextStyle)
                        }
                        if (date != null) statusText(date)
                    }
                }
            }
        }
        Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .then(edgePadding)
                .graphicsLayer { alpha = barAlpha.value },
            horizontalArrangement = arrangement,
            verticalAlignment = Alignment.CenterVertically,
        ) {
        displayedIcons.value.forEach { (key, slotEntry) ->
            val (item, drw) = slotEntry
            val presence = presenceAnims[key]
            Box(
                modifier = Modifier
                    // clipToBounds 必须在 layout 之前（外层）：layout 收缩槽位宽度时子内容为
                    // 居中收拢而带负偏移，若裁剪放在 layout 内层只会按子内容完整宽度裁，
                    // 负偏移溢出的部分会压到相邻图标（典型现象：LTE 与信号格重叠）。
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = presence?.value ?: 1f
                        val placeable = measurable.measure(constraints.copy(minWidth = 0))
                        val w = (placeable.width * p).roundToInt()
                        layout(w, placeable.height) {
                            // 收缩时内容居中收拢，由外层 clipToBounds 严格裁到槽位宽度
                            placeable.placeRelative((w - placeable.width) / 2, 0)
                        }
                    }
                    .graphicsLayer {
                        val p = presence?.value ?: 1f
                        alpha = p
                        val sc = 0.75f + 0.25f * p
                        scaleX = sc
                        scaleY = sc
                    },
            ) {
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
                // 高亮色优先级：充电绿 > 系统低电红 > 省电黄 > 状态栏 tint
                // 充电时即便低电广播残留也不应继续显示红色
                val batColor = when {
                    item.charging -> batteryChargingColor
                    item.lowBattery -> batteryLowColor
                    item.powerSaver -> batteryPowerSaveColor
                    else -> tint
                }
                val batArgb = batColor.toArgb()
                // 底色纯中性：恒取状态栏 tint 降 alpha，不随低电/充电/省电状态染色；
                // 高亮色只作用于按 level 裁剪的实心电量层，内百分比按文字落点分区域着色，
                // 右侧充电闪电恒为状态栏 tint（白）
                val dimArgb = (tintArgb and 0x00ffffff) or (0x55 shl 24)
                // 电池本体按 viewport 等比绘制，高度与其他状态栏图标的实际可见高度
                // （Canvas 16dp*s 内按 18:16 等比居中，实心约 12~13dp*s）对齐：
                // - 实心样式 viewport 23:12 → 盒 23×12dp*s，scale 恰为 s，本体高 12dp*s；
                //   此前 17×16dp 盒被宽度限制，本体仅 17*12/23≈8.87dp*s，明显小于其他图标。
                // - 旧版描边样式 viewport 28:16 → 盒 24.5×14dp*s，本体高 14dp*s。
                // 尺寸均已含 s，按目标分辨率直接光栅化。
                val batBoxW = if (isSolidStyle) 23.dp * s else 24.5.dp * s
                val batBoxH = if (isSolidStyle) 12.dp * s else 14.dp * s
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
                                // 中性半透明实心底色与正极，再叠加 level 裁剪的高亮电量；
                                // 高亮未覆盖处应是实心填充底色，而不是空心描边轮廓
                                val scale = minOf(size.width / 23f, size.height / 12f)
                                val dw = 23f * scale
                                val dh = 12f * scale
                                val left = (size.width - dw) / 2f
                                val top = (size.height - dh) / 2f
                                drawIntoCanvas { c ->
                                    batteryPaint.style = android.graphics.Paint.Style.FILL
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
                                    // 电池内百分比：浅色模式下状态栏 tint 为深色、电池本体为深色，
                                    // 文字无论充电 / 省电 / 低电都一律纯白；深色模式下维持原规则
                                    // （常态白色电池黑字，特殊状态纯白）。仅作用于电池图标内，
                                    // 电池图标外百分比（QS_BATTERY_PERCENT_OUTSIDE）保持 tint 不变。
                                    val darkBatteryBody =
                                        0.299f * tint.red + 0.587f * tint.green + 0.114f * tint.blue < 0.5f
                                    batteryPaint.typeface = batteryTypeface
                                    batteryPaint.textAlign = android.graphics.Paint.Align.CENTER
                                    // 内百分比随大小倍率等比放大，与 12dp*s 高的电池本体匹配
                                    batteryPaint.textSize = 9.5.dp.toPx() * s
                                    val cx = left + 10f * scale
                                    val cy = top + dh / 2f
                                    // 按数字实际墨迹矩形居中：fontMetrics 的 ascent 含变音符号留白，
                                    // 用 (ascent+descent)/2 会让数字视觉偏上；getTextBounds 实测
                                    // 纯数字墨迹范围，保证任意字体/位数都严格居中于电池本体。
                                    val textBounds = android.graphics.Rect()
                                    batteryPaint.getTextBounds(pctText, 0, pctText.length, textBounds)
                                    val baseline = cy - (textBounds.top + textBounds.bottom) / 2f
                                    val specialState = item.charging || item.powerSaver || item.lowBattery
                                    drawIntoCanvas { c ->
                                        batteryPaint.style = android.graphics.Paint.Style.FILL
                                        batteryPaint.color =
                                            if (darkBatteryBody || specialState) 0xffffffff.toInt()
                                            else 0xff000000.toInt()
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
                                        // 外框恒为中性状态栏色，不随低电/充电/省电状态变色
                                        outlineFrame.setColorFilter(tintArgb, PorterDuff.Mode.SRC_IN)
                                        outlineFrame.setBounds(0, 0, bounds.first, bounds.second)
                                        outlineFrame.draw(nc)
                                    }
                                    if (outlineProgress != null) {
                                        outlineProgress.level = level * 100
                                        // 内嵌电量跟随高亮色（低电红/充电绿/省电黄/常态 tint），
                                        // 与中性外框靠轮廓与间隙保留层次
                                        outlineProgress.setColorFilter(batArgb, PorterDuff.Mode.SRC_IN)
                                        outlineProgress.setBounds(0, 0, bounds.first, bounds.second)
                                        outlineProgress.draw(nc)
                                    }
                                    nc.restore()
                                }
                            }
                        }
                    }
                    // 充电样式独立显示在电池右侧，恒为状态栏 tint，不渲染成绿色；
                    // 随充电态平滑撑开并从右侧滑入，影响同槽位宽度让位
                    if (charge != null) {
                        Box(
                            modifier = Modifier
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val p = chargePresence.value
                                    val placeable = measurable.measure(constraints.copy(minWidth = 0))
                                    val w = (placeable.width * p).roundToInt()
                                    layout(w, placeable.height) {
                                        placeable.placeRelative(w - placeable.width, 0)
                                    }
                                }
                                .graphicsLayer {
                                    val p = chargePresence.value
                                    alpha = p
                                    translationX = (1f - p) * 6.dp.toPx()
                                },
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .padding(start = 1.dp * s)
                                    .size(9.dp * s, 10.dp * s),
                            ) {
                                drawProportionalDrawable(charge, tintArgb)
                            }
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
                // 图标与网络类型字样横向排布，绝不在 Box 内叠放导致 LTE 压在信号图标上
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                    // 网络类型字样由系统链路识别后映射为自绘文案（4G→LTE、3G→3G），
                    // 用模块自带的 Google Sans Rounded 字体渲染，不反射系统原生网络类型 Drawable。
                    if (item.kind == "mobile" && item.networkType.isNotBlank()) {
                        Text(
                            text = item.networkType,
                            color = tint,
                            fontSize = iconLineHeight * 0.82f,
                            lineHeight = iconLineHeight,
                            fontWeight = if (item.networkType == "LTE" || item.networkType == "4G") {
                                FontWeight.Bold
                            } else FontWeight.Medium,
                            fontFamily = if (item.networkType == "LTE" || item.networkType == "4G") {
                                roundedFamily
                            } else null,
                            maxLines = 1,
                            modifier = Modifier.padding(end = 2.dp * s),
                        )
                    }
                }
            }
            }
        }
        }
        // 状态图标非居中时：时钟与状态图标同一行，落在相反一侧，
        // 边距与状态栏边距同值、方向相反（状态栏靠右 → 时钟靠左）。
        if (alignMode != NevisConfig.QS_STATUS_BAR_ALIGN_CENTER && clock != null) {
            val clockEdge = when (alignMode) {
                NevisConfig.QS_STATUS_BAR_ALIGN_LEFT -> Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = offsetDp)
                else -> Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = offsetDp)
            }
            statusText(
                clock,
                clockEdge.graphicsLayer { alpha = barAlpha.value },
                style = clockTextStyle,
            )
        }
        }
        }
        val text = hintText.value
        if (text != null) {
            // 提示文字独占整个状态栏显示区域的正中间（覆盖日期行 + 图标行），
            // 此时状态栏所有文字与图标已随 barAlpha 渐隐；2 秒后提示渐隐再恢复。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = hintAlpha.value },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    color = tint,
                    fontSize = iconLineHeight * 0.82f,
                    lineHeight = iconLineHeight,
                    fontWeight = FontWeight.Medium,
                    fontFamily = roundedFamily,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 编辑态触摸仲裁：宿主 [com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSStyleHooks] 中的
 * QsStyleScrollView 与自绘网格之间的单向信号。
 *
 * Android Compose 没有 PointerEventType.Cancel：父 ScrollView 拦截 MOVE 后派发的
 * ACTION_CANCEL 会被 AndroidComposeView 映射成 Release，坐标还可能归位到 DOWN 附近。
 * 仅靠末帧位移无法百分之百区分「真实抬手」与「滚动被取消」，因此由真正做出拦截决策的
 * ScrollView 在 onInterceptTouchEvent 返回 true 时置位，网格一旦读到即彻底放弃本次手势的
 * 点击 / 长按 / 拖拽，把滚动完全交还给滚动容器。
 */
object QsEditTouchArbiter {
    @Volatile private var scrollIntercepted = false

    /** 新 DOWN 到来时清除上一手势的拦截标记。 */
    fun beginGesture() {
        scrollIntercepted = false
    }

    /** ScrollView 在编辑态确认接管滚动时调用。 */
    fun onScrollIntercepted() {
        scrollIntercepted = true
    }

    fun isScrolling(): Boolean = scrollIntercepted
}

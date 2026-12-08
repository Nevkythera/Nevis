package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.widget.ImageView
import com.Nevkythera.OnyxUIEnhance.Nevis.PendingScopesActivity
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.RestartMenu
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberRebootRunner
import com.Nevkythera.OnyxUIEnhance.Nevis.util.Haptic
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「划卡结束进程」的应用列表页（OnyxUI Home 二级页的三级页）。
 *
 * 界面参考网盘 CSE 的 `ScopeActivity`（按应用勾选、\n 分隔持久化、搜索、
 * 已勾选置顶且始终可见、图标按行懒加载 + LruCache），但**骨架仍是 Nevis 自己的**：
 *  - 用 [NevisScaffold] + [NevisPage]（大标题顶栏 + 不透明莫奈色块条），
 *    不复制 CSE 的 `LargeTitlePage` / `AppTheme` / `miuix` 玻璃模糊 ——
 *    后者依赖 RuntimeShader，最低 Android 13，本模块 minSdk=30 用不了；
 *  - 列表走 [NevisPage] 的 `lazyContent` 通道（唯一的滚动容器）。
 *
 * 按设计要求：
 *  - 列表**不显示系统应用**，也**不显示系统桌面**；
 *  - **没有独立的门控开关**：勾选了应用即开启、全部取消即关闭；
 *  - 搜索栏放在应用列表组内（作为组首卡片），**不放 topbar**；
 *  - 不显示列表组名，也不留任何占位。
 */
class LauncherAppListActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))

        setContent {
            NevisScaffold(config = config) {
                SwipeKillAppListPage(
                    config = config,
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, LauncherAppListActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

/** 一条应用列表项：不持有 Drawable，图标按行懒加载（见 [AppRow]），避免大列表 OOM。 */
private data class AppEntry(
    val packageName: String,
    val label: String,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SwipeKillAppListPage(
    config: ConfigStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val packagesRaw by config.launcherSwipeKillPackages

    // 重启菜单（浮层）：与 LauncherActivity / 主界面一致，点击顶栏重启按钮弹出，
    // 在「待应用改动」确认页统一应用并重启桌面进程，使划卡白名单等改动生效。
    var restartMenuVisible by remember { mutableStateOf(false) }
    val rebootRunner = rememberRebootRunner()

    // 勾选集合：与 CSE 一致，\n 分隔的字符串持久化到跨进程配置。
    // 这个集合「非空」本身就是功能开关，不需要额外的布尔开关。
    val selected = remember(packagesRaw) {
        packagesRaw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
    }

    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadUserApps(context) }
    }

    // 已勾选置顶 → 组内按名称，勾选变化后实时重排。
    val displayApps = remember(apps, selected) {
        apps?.sortedWith(
            compareBy(
                { if (it.packageName in selected) 0 else 1 },
                { it.label.lowercase() },
            )
        )
    }

    var query by remember { mutableStateOf("") }
    // 已勾选的应用始终可见：即使被搜索词过滤掉，使用者也能取消勾选。
    val filteredApps = remember(displayApps, query, selected) {
        val list = displayApps ?: return@remember null
        val q = query.trim().lowercase()
        list.filter { app ->
            if (app.packageName in selected) return@filter true
            if (q.isNotEmpty() && !app.label.lowercase().contains(q) &&
                !app.packageName.lowercase().contains(q)
            ) return@filter false
            true
        }
    }

    fun toggle(pkg: String) {
        val next = selected.toMutableSet()
        if (!next.remove(pkg)) next.add(pkg)
        // 排序后落盘：保证同一个勾选集合总得到同一个字符串，pending diff 不抖动。
        config.setLauncherSwipeKillPackages(next.sorted().joinToString("\n"))
    }

    // 估算「首屏可见应用行数」：仅这些行做逐层淡入动画，其余（需下滑才看到）直接显示，
    // 避免使用者往下列表时还要等控件一个个淡入。屏幕高度 - 大标题栏/状态栏(~120dp) -
    // 搜索框(~72dp) - 底部留白，每行约 64dp。
    val density = LocalDensity.current
    val visibleRows = with(density) {
        ((LocalConfiguration.current.screenHeightDp.dp - 200.dp).toPx() / 64.dp.toPx())
            .toInt().coerceAtLeast(4)
    }

    // ★ 逐层淡入「只播放一次」：应用首次加载完成、列表渲染出来时播一次；
    //   之后的搜索过滤、勾选重排等导致的列表变化一律不再重播（避免每次输入/勾选都闪一遍）。
    //   这里用一个页面级开关：等到首屏所有行动画播完后再置 true，此后 [StaggeredItem] 的
    //   animate 入参恒为 false，卡片直接显示、不重播。
    var introPlayed by remember { mutableStateOf(false) }
    LaunchedEffect(apps) {
        if (apps != null) {
            delay(((visibleRows - 1) * 45L + 320L).coerceAtLeast(0L))
            introPlayed = true
        }
    }

    NevisPage(
        title = stringResource(R.string.swipe_kill_app_list_title),
        isBackAvailable = true,
        onBackClick = onBack,
        // ★ 顶栏重启按钮：应用列表里的划卡白名单改动走 pending 门控，需经「待应用改动」确认
        //   并重启桌面后才生效，因此这里也需要重启菜单入口（与 LauncherActivity 一致）。
        isRestartAvailable = true,
        restartEnabled = true,
        onRestartClick = { restartMenuVisible = true },
        // ★ 搜索栏不再放 topbar：它作为应用列表组的首张卡片随列表滚动，
        //   因此 barArea 不再传入，顶栏下沿也不再预留任何占位。
        lazyContentPadding = PaddingValues(bottom = 24.dp),
        lazyContent = {
            // ★ 搜索框与应用卡片**分离**：自成一张独立卡片（四周 16dp 圆角、与其它界面一致的 8dp
            //   外边距），下方留出间隔，不再与应用行视觉连成一组。搜索框本身直接显示、不参与逐层淡入。
            item(key = "app_search") {
                StaggeredItem(index = 0, animate = false) {
                    AppSearchField(query = query, onQueryChange = { query = it })
                }
                Spacer(Modifier.height(12.dp))
            }

            val list = filteredApps
            when {
                // ★ 严格照搬 CSE 的 `ScopeActivity`：加载态用 M3 Expressive 官方几何指示器
                //   `LoadingIndicator()`（圆角三角形旋转弧线），外裹一个 240dp 最小高度的居中 Box。
                list == null -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }
                }
                list.isEmpty() -> item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.swipe_kill_no_apps),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    // 应用行一律用「连接态」圆角连成一组（首/末 16dp、中间 5dp）。
                    // 仅首屏可见的若干行做逐层淡入，其余（需下滑才看到）直接显示，避免下拉等待。
                    itemsIndexed(list, key = { _, app -> app.packageName }) { index, app ->
                        StaggeredItem(index = index, animate = index < visibleRows && !introPlayed) {
                            AppRow(
                                app = app,
                                checked = app.packageName in selected,
                                isFirst = index == 0,
                                isLast = index == list.lastIndex,
                                onClick = { toggle(app.packageName) },
                            )
                        }
                    }
                }
            }
        },
    ) { }

    RestartMenu(
        visible = restartMenuVisible,
        onDismiss = { restartMenuVisible = false },
        // 响应式读取 pending 区改动条数：勾选应用后立即反映到重启菜单的启用态。
        pendingCount = config.reactivePendingCount(),
        onHotReload = { PendingScopesActivity.start(context, hotReload = true) },
        onRestartScopes = { PendingScopesActivity.start(context, hotReload = false) },
        onReboot = rebootRunner,
    )
}

/**
 * 独立搜索框卡片：与应用行**分离**，自成一张四周 16dp 圆角的卡片，
 * 外边距与其它界面一致（8dp）。下方由调用方再留一段间隔，避免与应用行视觉相连。
 */
@Composable
private fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(AppRowCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.swipe_kill_search_hint)) },
            leadingIcon = {
                Icon(
                    painter = painterResourceCompat(id = R.drawable.search),
                    contentDescription = null,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            painter = painterResourceCompat(id = R.drawable.close),
                            contentDescription = null,
                        )
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
            ),
            shape = MaterialTheme.shapes.extraLarge,
        )
    }
}

/**
 * 读取可勾选的应用：只保留**使用者应用**，并排除系统桌面与模块自身。
 *
 * 与 CSE 不同：这里**不提供**「显示系统应用」开关 —— 使用者明确要求列表不显示
 * 系统应用以及系统桌面。系统桌面用 `ACTION_MAIN + CATEGORY_HOME` 解析出的包名集合
 * 全覆盖排除（含第三方桌面，避免把桌面自己划走），并显式排除 `com.android.launcher3`。
 */
private fun loadUserApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val self = context.packageName
    val homePackages = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())
    val excluded = homePackages + "com.android.launcher3"
    return runCatching {
        pm.getInstalledApplications(0)
            .asSequence()
            .filter { it.packageName != self && it.packageName !in excluded }
            // FLAG_SYSTEM：系统应用（含已更新的系统应用）一律不显示。
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .map { ai ->
                AppEntry(
                    packageName = ai.packageName,
                    label = runCatching { pm.getApplicationLabel(ai).toString() }
                        .getOrDefault(ai.packageName),
                )
            }
            .toList()
    }.getOrDefault(emptyList())
}

/** 应用行圆角：首/末行 16dp、中间行 5dp，与 SplicedColumnGroup 的连接卡片同值。 */
private val AppRowCornerRadius = 16.dp
private val AppRowConnectionRadius = 5.dp

/**
 * 应用列表的单行：圆角连接卡片、surfaceBright 底、按压水波纹（**不做动态圆角** ——
 * Nevis 的 SegmentedColumn 明确禁止逐帧改裁剪形状，会闪烁）、图标异步懒加载。
 */
@Composable
private fun AppRow(
    app: AppEntry,
    checked: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    // ★ 勾选触感：整行点击与 Checkbox 各自消费点击、互不冒泡，故每条路径都触发一次。
    //   用三通道 Haptic（忽略系统「触感反馈」总开关 + Vibrator 兜底）。
    val tick = Haptic.rememberTick()
    val onToggle: () -> Unit = { tick(); onClick() }
    var icon by remember(app.packageName) { mutableStateOf(AppIconCache.get(app.packageName)) }

    // 按行懒加载图标：packageName 作 key，节点复用换行时自动取消上一次协程。
    LaunchedEffect(app.packageName) {
        if (icon == null) {
            icon = withContext(Dispatchers.IO) {
                AppIconCache.get(app.packageName) ?: try {
                    context.packageManager.getApplicationIcon(app.packageName).also {
                        AppIconCache.put(app.packageName, it)
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    val topStart = if (isFirst) AppRowCornerRadius else AppRowConnectionRadius
    val bottomEnd = if (isLast) AppRowCornerRadius else AppRowConnectionRadius
    val shape = RoundedCornerShape(
        topStart = topStart,
        topEnd = topStart,
        bottomEnd = bottomEnd,
        bottomStart = bottomEnd,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)   // 与其它界面一致的 8dp 外边距；行间 2dp 呼吸缝
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onToggle,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 图标槽恒定 40dp 占位：加载完成前后行的左边缘不会来回平移。
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            icon?.let { d ->
                AndroidView(
                    factory = { ctx -> ImageView(ctx) },
                    // 勾选变化 → 列表重排 → 节点复用但换了 app，必须同步重设图标。
                    update = { it.setImageDrawable(d) },
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
    }
}

/**
 * 应用图标缓存（进程内单例，按字节计量）。快速滚动时同一行图标会被反复请求，
 * LruCache 兜住最近可见的图标，避免反复走 PackageManager，也不让 800+ 图标常驻内存。
 */
private object AppIconCache {
    private const val MAX_BYTES = 24 * 1024 * 1024 // 24MB

    private val cache = object : android.util.LruCache<String, Drawable>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Drawable): Int {
            val w = value.intrinsicWidth.coerceAtLeast(1)
            val h = value.intrinsicHeight.coerceAtLeast(1)
            return w * h * 4 // ARGB_8888 粗估
        }
    }

    fun get(pkg: String): Drawable? = cache.get(pkg)
    fun put(pkg: String, d: Drawable) {
        cache.put(pkg, d)
    }
}

/**
 * 逐层淡入容器：首屏可见的卡片按 [index] 顺序延迟，从上到下依次淡入 + 轻微上浮；
 * 超出首屏（需下滑才看到）的卡片直接显示，不播放动画，避免下拉时还要等控件一个个淡入。
 *
 * ★ 预留占位：内容始终参与布局（用 [androidx.compose.ui.graphics.graphicsLayer] 控制透明度，
 * 不改变占位高度），加载动画期间再覆盖一层淡色占位框，保证列表不会因动画回弹 / 跳动
 * 出现显示问题。
 *
 * @param animate 是否播放逐层淡入。false 时直接显示内容（不参与动画、不预留额外占位框）。
 */
@Composable
private fun StaggeredItem(
    index: Int,
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!animate) {
        content()
        return
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 45L)
        shown = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "stagger_alpha",
    )
    val offsetY by animateFloatAsState(
        targetValue = if (shown) 0f else 12f,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "stagger_offset",
    )
    Box(modifier = modifier.fillMaxWidth()) {
        // 内容常驻：始终占位（动画期间高度不塌，列表不跳动）。
        Box(Modifier.graphicsLayer { this.alpha = alpha; translationY = offsetY }) {
            content()
        }
        // 加载动画期间覆盖一层淡色占位框，内容淡入后随之消失。
        if (alpha < 1f) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { this.alpha = 1f - alpha }
                    .clip(RoundedCornerShape(AppRowCornerRadius))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            )
        }
    }
}

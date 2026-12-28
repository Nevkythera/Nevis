package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.app.UiModeManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.SparseArray
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSStyleHooks
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Field
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 安卓17 样式 QS 磁贴展开卡片（方案 B：独立浮层 + 连贯物理位移）。
 *
 * ## 接管点
 * Hook SystemUI 的 `QSDetail.handleShowingDetail(DetailAdapter, int x, int y, boolean)`：
 *  - `adapter != null`（展开）：抑制原方法（连同 ROM 原生卡片与圆形揭开动画），改为在
 *    通知面板窗口根容器上挂一个全屏浮层，展示自绘的安卓17 风格卡片；
 *  - `adapter == null`（收起）：反向动画移除浮层，并放行 ROM 原逻辑复位状态机。
 *
 * ## 内容
 * 反编译 `ROM 源码` 确认：磁贴详情的**真实内容**由
 * `DetailAdapter.createDetailView(Context, View convertView, ViewGroup parent): View` 生成
 * （WiFi 接入点列表 / 蓝牙设备 / 亮度条 / DND 选项 / 移动数据…），并配套 getTitle / getToggleState
 * / setToggleState / getSettingsIntent / getMetricsCategory。卡片直接复用 ROM 的真实内容视图
 * （按 category 缓存），只自绘外壳（居中大标题 + 参考实现 风格加载条 + 开关 + 列表 + footer）。
 * 外壳严格使用 [QsColorEngine.QsPalette]（与「莫奈取色优化」同一取色引擎）取色。
 *
 * ## 层级
 * 沿 parent 链找到**窗口最顶层 ViewGroup**（NotificationShadeWindowView / DecorView），挂上去并设
 * 高 elevation + bringToFront，盖住所有 QS 磁贴与 QSDetail。原生 QSDetail 因整个
 * handleShowingDetail 被抑制而停在布局默认的 INVISIBLE，不手动改它。
 *
 * ## 起点位置（真实磁贴 View）
 * 顺着 `MonetQSHooks.refreshQSPanel()` 已验证链路：
 * `QSDetail.mQsPanel → QSPanel.mRecords → Record.detailAdapter（就是本 hook 的 adapter）→
 * TileRecord.tileView`，对象恒等匹配到被点磁贴，`getGlobalVisibleRect()` 取屏幕矩形作为
 * container transform 起点，100% 跟随视觉位置。
 *
 * ## 时机
 * hook 本就在主线程，同步构建并 addView；addView 前把卡片整体 alpha=0，再用 OnPreDrawListener
 * 在首帧绘制前（布局已完成）计算几何、套 t=0、启动动画，第一帧就是起点小磁贴态，杜绝闪现。
 *
 * ## 弹簧曲线（对齐 参考实现 / M3 Expressive）
 * 反编译 参考实现 `MotionScheme$ExpressiveMotionSchemeImpl` 拿到安卓17 真实 spatial spring：
 *  - `defaultSpatialSpec = spring(dampingRatio=0.8f, stiffness=380f)`  ← 展开与收起都用这条
 *  - `fastSpatialSpec   = spring(dampingRatio=0.6f, stiffness=800f)`
 * 目标 ROM（Android 11 OnyxUI）无 androidx.dynamicanimation / Compose spring 库，故用自写
 * [SpringInterpolator]（与 Compose `SpringSimulation` 完全相同的单位质量阻尼谐振解析解），
 * 只把参数换成上面的真值；动画时长由 ζ / stiffness 物理推导 [SpringInterpolator.settleSeconds]。
 * 收起原用 fastSpatial(0.6,800) 回弹约 9.5%（过大），统一改为 defaultSpatial(0.8,380)，
 * 回弹降到约 1.5%，与展开一致、对齐 参考实现 —— 既「展开无可见回弹」又「收起回弹收敛」。
 *
 * ## 磁贴参与变换
 * 展开前把真实磁贴 draw() 成 Bitmap 快照做浮层 ghost，隐藏真实磁贴；ghost 与卡片共用同一 [Geom]
 * 互补变换，u=0/u=1 两端几何完全重合（标准 container transform 的「共享容器」），内容 cross-fade。
 * 收起时卡片 clamp 防翻转，ghost 用弹簧原始进度（允许 <0）连贯位移缩小回默认位置并轻微回弹。
 *
 * ## 圆角（直接读 ROM 算好的 px，彻底对齐）
 * 反编译 `ROM 源码` 的 `QSTileBaseView` 确认磁贴圆角真实链路：
 * `cornerRadiusFromSetting(Context)`（`getDimensionPixelSize` 或 `getIntForUser × density + 0.5`）
 * → 私有字段 `mTileCornerRadius:I`（**已是 px**）→ `clampedTileCornerRadius()` =
 * `min(mTileCornerRadius, min(w,h)/2)`。
 * 此前自行重算 `getIntForUser` + 单位换算与 ROM 不一致。现在
 * [resolveRadiusPx] 优先直接反射读真实磁贴 `mTileCornerRadius`（零换算、100% 一致），回落
 * `clampedTileCornerRadius()` → ROM 静态 `cornerRadiusFromSetting(Context)` → ROM dimen → 18dp。
 *
 * ## 卡片分类
 * [CardKind] 三类：WLAN(`WifiTile$WifiDetailAdapter`) / BT(`BluetoothTile$BluetoothDetailAdapter`)
 * / PLAIN（其余全部）。设计要求**加载条与定制外壳只出现在 WLAN 和 BT**；PLAIN 卡片
 * （移动数据 / 屏幕缩放 / 投屏 / DND / 账户切换 / 天气…）一律按 ROM 默认列表行为：开关等控件
 * 留在 ROM 自己的列表里，不在顶部固定，不改背景 / padding / 可见性 / 图标，仅外套
 * `ScrollView(fillViewport=true)` 保证超长内容可滑动。
 *
 * ## 卡片内部（仅 WLAN/BT）
 * 居中大标题（getTitle，文案不变）→ 标题下居中 参考实现 加载条 [Los24Loader]（152dp×4dp，
 * 常驻轨道背景；开关开启即持续播放动画段，关闭时只留背景）→ 无背景开关行（左「开/关」
 * 状态文字 + 右原生 `android.widget.Switch`）→ ROM 真实内容列表 → footer。卡片展开高度
 * 0.82 屏高 / 720dp；开关关闭时 [applyToggleState] 隐藏内容区并收缩到自然高度。
 * 上下 padding 20→12dp、加载条 topMargin 16→10dp、开关行 10→6dp、
 * footer 10→4dp、按钮 10→6dp，兼容大 dpi 圆屏手表设备能看到列表。
 *
 * ## 更多设置（动画播完再收 QS 面板）
 * 点击「更多设置」不再立即 startActivity / collapsePanels；登记 pending 动作，先触发卡片收起
 * 动画，等收起动画 onEnd（浮层移除后）再启动设置页 + collapseQsPanel（反射
 * StatusBarManager.collapsePanels 折叠整个通知栏），保证收起动画完整可见。
 *
 * ## 动画期间点击
 * [animationRunning] / [closeRequested] / [dismissRunning] 三个标志：动画播放中吞掉 dim、
 * 「完成」「更多设置」的点击；dismissCard 幂等，杜绝收起动画期间点击导致「立即复位并重新播放」。
 *
 * ## scrim
 * 展开卡片背景 scrim 不取色，固定 50% 纯黑 Color.argb(128,0,0,0)，alpha 随动画 0→1 渐显。
 *
 * ## 资源错位规避
 * hook 跑在 SystemUI 进程，文案一律按名字从 ROM 资源取（quick_settings_done /
 * quick_settings_more_settings），用 android.R.string.* 兜底，避免模块资源 id 错位。
 *
 * ## 五点反馈修正
 * 1. 加载条只出现在 WLAN/BT：删除「非移动数据即定制」判断，改用精确 [cardKindOf] 分类。
 * 2. 开关换回原生 `android.widget.Switch`（取色仍来自同一 [QsColorEngine.QsPalette]）；
 *    PLAIN 卡片不再在顶部固定开关，全部按 ROM 默认列表行为处理。
 * 3. 压缩控件上下边距（回调放大了一档）。
 * 4. 隐藏 WLAN `QSDetailItems` 的 `@android:id/empty` 里 56dp 大 wifi 预加载图标；
 *    加载条去掉 `isScanning()` 隐藏 API 反射 + 1.5s 宽限期（反射失败恒 false 正是
 *    「搜索 wifi/BT 时没动画」根因），当时改为开关开启即持续播放（再改为跟随
 *    ROM 扫描信号）。
 * 5. [startCardWatcher] 300ms 轮询 `getToggleState()`：BT 关闭态展开详情时 ROM 会自动
 *    启用蓝牙，现在能静默同步开关 / 状态文字 / 内容可见性 / 卡片高度，不反向写 ROM。
 *
 * ## 延续自 的既有能力
 * 关闭态整块隐藏 ROM 内容区（连带「WLAN 已关闭」图标与文字）并用 [animateCardHeight]
 * 收缩卡片；[Los24Loader] 标题下居中 152dp×4dp 常驻轨道背景；PLAIN 内容外套
 * ScrollView(fillViewport=true)；递归把 ROM 内容 TextView 染 `labelInactive`（浅/深色
 * 自适应）并把定制分支内容根 padding 覆写成 4dp；语言跟随系统（开关行取 ROM
 * `switch_bar_on/off`，`detailCache` 带 locale 指纹）。
 *
 * ## 四点反馈修正
 * 1. 边距回调放大一档（col 上下 12→16dp、加载条 10→14、开关行 6→10 / 4→8、
 *    footer 4→8、按钮 6→10）；卡片高度 0.82→0.88 屏高、上限 720→800dp。
 * 2. 加载条跟随 ROM 扫描状态（[installScanSignalHook]）。
 * 3. 开关取色对齐模块 UI `SwitchDefaults.colors`（选中轨道改**纯 primary**），抽出
 *    [switchThumbTints] / [switchTrackTints] 复用；[tintRomSwitches] 递归把 PLAIN 卡片里
 *    ROM 自带的 Switch / CheckBox / RadioButton 也统一染色。
 * 4. 返回键：[installBackKeyHook] 在浮层显示中拦截 `StatusBar.onBackPressed()` 改走
 *    [requestRomClose] 收卡片；[OverlayRoot] 另加焦点 + `dispatchKeyEvent` 吞 BACK 兜底。
 *
 * ## 加载条扫描检测重构（「负责检测搜索」的部分）
 * 严格「只在 ROM 报告正在搜索时才播」在真机上等于几乎不播：WiFi 扫描通常
 * 瞬间完成、`mAccessPoints` 非空 → `fireScanStateChanged(false)`，`QSDetail.mScanState`
 * 恒 false；且当时 [installScanSignalHook] 带了 `showing && cardKind==WLAN &&
 * DetailAdapter.this$0===tile` 三重门控，展开前的信号全部丢弃。
 *
 * 反编译 `ROM 源码` 得到 ROM 负责检测搜索的完整链路：
 * ```
 * WifiTile$WifiDetailAdapter.updateItems() / BluetoothTile$...updateItems()
 *   → QSTileImpl.fireScanStateChanged(Z)                       // 发 Handler 消息 MSG=9
 *   → QSTileImpl$H.handleMessage → QSTileImpl.handleScanStateChanged(Z)
 *   → 遍历 mCallbacks: QSTile.Callback.onScanStateChanged(Z)
 *   → QSDetail.access$500 → QSDetail.handleScanStateChanged(Z)   // ★ ROM 权威点
 *   → mScanState = Z + mQsDetailHeaderProgress 的 Animatable start()/stop()
 * ```
 * 现在挂两个源信号 hook（只读不改 ROM）：[installDetailScanHook] 取 ROM 权威点、
 * [installTileScanHook] 取上游 `fireScanStateChanged` 兜底，再反射读 `mScanState` 作最后
 * 兜底。每个信号点都打 `HookLog.d`（受「详细日志」门控），真机 logcat 过滤
 * `scan_signal` / `scan_detail` / `scan_poll` 即可抓到整条链，快速定位哪一环断了。
 * 另补 参考实现 `animateProgressBar` 同款 1500ms **展开宽限期**：展开即先播一轮，之后严格
 * 跟随 ROM 扫描状态 —— 既不会「一直加载」，也不会「从不播放」。
 */
internal object QsTileDetailCardHooks {

    private const val TAG = "Nevis"
    private const val PREFS = NevisConfig.PREFS_NAME
    private const val KEY_MASTER = NevisConfig.KEY_MASTER_SWITCH
    private const val KEY_FEATURE = NevisConfig.KEY_QS_TILE_DETAIL_CARD
    private const val CLS_QS_DETAIL = "com.android.systemui.qs.QSDetail"
    private const val CLS_QS_TILE_IMPL = "com.android.systemui.qs.tileimpl.QSTileImpl"
    private const val CLS_STATUS_BAR = "com.android.systemui.statusbar.phone.StatusBar"
    private const val ROM_PKG = "com.android.systemui"

    // 参考实现 MotionScheme$ExpressiveMotionSchemeImpl 反编译真值（安卓17 M3 Expressive）。
    // 展开与收起都用 defaultSpatial(0.8,380)，回弹约 1.5%，对齐 参考实现。
    private const val SPRING_DAMPING = 0.8f
    private const val SPRING_STIFFNESS = 380f

    /** 参考实现 `BluetoothDetailsContentManager.animateProgressBar` 的 `delay(0x5dc)` = 1500ms。 */
    private const val SCAN_GRACE_MS = 1500L

    private val mainHandler = Handler(Looper.getMainLooper())

    // ---- 当前浮层引用（同一时刻只有一个）----
    @Volatile private var host: FrameLayout? = null
    @Volatile private var card: FrameLayout? = null
    @Volatile private var dim: View? = null
    @Volatile private var cardBg: GradientDrawable? = null
    @Volatile private var inner: LinearLayout? = null
    @Volatile private var anchorRef: View? = null
    @Volatile private var animator: ValueAnimator? = null
    @Volatile private var showing = false

    // ---- 动画期间输入屏蔽 / 收起幂等 / 延迟动作 ----
    /** 任意 container transform 动画进行中（展开或收起）：吞掉所有点击。 */
    @Volatile private var animationRunning = false
    /** 已发起过关闭请求：忽略后续重复点击，避免「重新播放一次收起动画」。 */
    @Volatile private var closeRequested = false
    /** 收起动画正在播放：dismissCard 幂等，ROM 重复回调 handleShowingDetail(null) 不再重播。 */
    @Volatile private var dismissRunning = false
    /** 「更多设置」延迟到收起动画结束后执行的动作。 */
    @Volatile private var pendingMoreSettings: Intent? = null
    @Volatile private var pendingCollapseQs = false
    @Volatile private var pendingActionCtx: Context? = null

    // ---- 磁贴 ghost ----
    @Volatile private var ghost: ImageView? = null
    @Volatile private var ghostBitmap: Bitmap? = null
    @Volatile private var tileViewRef: View? = null
    @Volatile private var tileOrigAlpha = 1f
    @Volatile private var tileHidden = false
    @Volatile private var removing = false

    /** showCardNow 提前找到的真实磁贴（View + 屏幕矩形），供 OnPreDraw / ghost 复用。 */
    @Volatile private var pendingAnchorTile: Pair<View?, Rect>? = null
    /** 自绘 QS 面板提供的磁贴屏幕矩形：原生磁贴被隐藏时改从我们自己的磁贴位置展开/收起。 */
    @Volatile private var customAnchorRect: Rect? = null
    @Volatile private var customAnchorAtMs = 0L
    /**
     * 详情打开时的锚点反查回调：部分系统磁贴「点击动作本身就是打开详细菜单」，
     * 不经过自绘面板的 openTileDetail()，因此没有提前 push 锚点；
     * 这里按 DetailAdapter 对象恒等反查对应自绘磁贴的实时屏幕矩形。
     */
    @Volatile var anchorResolver: ((Any) -> Rect?)? = null

    /** 由 QSStyleHooks 在长按自绘磁贴时设置；传 null 恢复 ROM 原生锚点查找。 */
    fun provideCustomAnchor(rect: Rect?) {
        customAnchorRect = rect
        customAnchorAtMs = if (rect != null) SystemClock.elapsedRealtime() else 0L
    }

    /** 一次性消费锚点；超过 2s 视为陈旧残留，避免污染后续 ROM 原生详情。 */
    private fun takeCustomAnchor(): Rect? {
        val r = customAnchorRect ?: return null
        customAnchorRect = null
        return if (SystemClock.elapsedRealtime() - customAnchorAtMs <= 2000L) r else null
    }
    /** 本浮层解析出的 ROM 磁贴圆角 px（resolveRadiusPx 算好一次，动画各阶段复用）。 */
    @Volatile private var radiusPx = -1f

    // ---- 卡片分类（只有 WLAN / BT 走定制外壳，其余全部按 ROM 默认行为）----
    /** 当前浮层对应的 DetailAdapter 实例，供状态轮询读 getToggleState()。 */
    @Volatile private var currentAdapter: Any? = null
    @Volatile private var cardKind: CardKind = CardKind.PLAIN
    // ---- 标题下 参考实现 加载条（仅 WLAN/BT，居中 152dp、常驻轨道背景）----
    @Volatile private var headerLoader: Los24Loader? = null
    /** ROM 扫描状态（两个扫描信号 hook 写入；null = 本次尚未收到）。 */
    @Volatile private var romScanning: Boolean? = null
    /** 最近一次扫描信号来源，供详细日志定位「负责检测搜索」的具体环节。 */
    @Volatile private var scanSource: String = "none"
    /** 参考实现 1500ms 展开宽限期截止时刻（elapsedRealtime）。 */
    @Volatile private var scanGraceUntilMs = 0L
    /** 加载条上一次的 active 值：只在状态翻转时打 scan_poll 日志，避免 300ms 刷屏。 */
    @Volatile private var lastLoaderActive: Boolean? = null

    // ---- 开关状态驱动的动态高度 / 内容可见性 ----
    /** 卡片 LayoutParams 引用（动态改高度做收缩/展开动画）。 */
    @Volatile private var cardLp: FrameLayout.LayoutParams? = null
    @Volatile private var cardExpandedH = 0
    @Volatile private var cardCollapsedH = 0
    @Volatile private var heightAnimator: ValueAnimator? = null
    /** 内容区（含 ScrollView）——开关关闭时隐藏，连带隐藏 "WLAN已关闭" 图标与文字。 */
    @Volatile private var contentHostRef: FrameLayout? = null
    /** 开关行左侧状态文字与原生 Switch，用于状态同步。 */
    @Volatile private var stateTextRef: TextView? = null
    @Volatile private var switchRef: Switch? = null
    /** 开关监听器：轮询同步 ROM 状态时临时摘除再挂回，避免反向写 setToggleState。 */
    @Volatile private var toggleListener: CompoundButton.OnCheckedChangeListener? = null
    /** 当前开关状态（null = 该 adapter 无 toggle）。 */
    @Volatile private var toggleState: Boolean? = null
    /** ROM 内容视图缓存的语言指纹：系统语言变化时清缓存，保证卡片内文案跟随系统。 */
    @Volatile private var detailCacheLocale: String = ""

    /** 复用 ROM 的真实详情内容视图（按 getMetricsCategory() 缓存），与 ROM 的 mDetailViews 同策略。 */
    private val detailCache = SparseArray<View>()

    // 取色缓存（与 MonetQSHooks 同策略：进程内不中途变化，热重载会重建实例）。
    @Volatile private var palette: QsColorEngine.QsPalette? = null
    @Volatile private var paletteDark = false
    @Volatile private var paletteSeed = 0
    @Volatile private var accentId = 0
    @Volatile private var accentColor = 0
    @Volatile private var accentResolveMs = 0L

    // ---- 安装 ----

    fun install(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_QS_DETAIL) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_detail_card result=skip reason=cls_not_found")
            return
        }
        // 按「方法名 + 参数形状」匹配，不依赖 DetailAdapter 类精确相等（plugins 接口可能由
        // 别的 ClassLoader 加载，loadClass 失败会让恒等式不成立 → hook 静默装不上）。
        val m = runCatching {
            var c: Class<*>? = cls
            var found: java.lang.reflect.Method? = null
            while (c != null && c != Any::class.java) {
                found = c.declaredMethods.firstOrNull {
                    it.name == "handleShowingDetail" &&
                        it.parameterTypes.size == 4 &&
                        !it.parameterTypes[0].isPrimitive &&
                        it.parameterTypes[1] == Int::class.javaPrimitiveType &&
                        it.parameterTypes[2] == Int::class.javaPrimitiveType &&
                        it.parameterTypes[3] == Boolean::class.javaPrimitiveType
                }
                if (found != null) break
                c = c.superclass
            }
            found
        }.getOrNull()
        if (m == null) {
            HookLog.w(module, TAG, "event=qs_detail_card result=skip reason=method_not_found")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("qs_detail_card")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (!featureOn(module)) {
                    // 功能关闭时若还残留浮层（例如热切换），清掉并恢复真实磁贴 alpha，
                    // 否则会挡住 ROM 原生展开。
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        runCatching { removeHostImmediate() }
                    }
                    HookLog.d(module, TAG, "event=qs_detail_card hit=pass reason=feature_off")
                    return@intercept chain.proceed()
                }
                val self = chain.thisObject as? View ?: return@intercept chain.proceed()
                val adapter = chain.args.getOrNull(0)
                if (adapter == null) {
                    // 收起：反向动画关浮层；放行 ROM 原逻辑复位 mDetailAdapter / 网格可见性等。
                    dismissCard(module)
                    HookLog.d(module, TAG, "event=qs_detail_card hit=close")
                    return@intercept chain.proceed()
                }
                val x = (chain.args.getOrNull(1) as? Int) ?: 0
                val y = (chain.args.getOrNull(2) as? Int) ?: 0
                HookLog.d(module, TAG,
                    "event=qs_detail_card hit=open x=$x y=$y adapter=${adapter.javaClass.name}")
                runCatching { showCard(module, self, adapter, x, y) }
                    .onFailure { HookLog.e(module, TAG, "event=qs_detail_card result=show_fail err=$it") }
                // 抑制原方法：ROM 原生卡片、setupDetailHeader/Footer、圆形揭开动画全在这一
                // 个方法体内；一个 return null 全干掉，换成我们的独立浮层卡片。
                return@intercept null
            }

        // 额外挂两个「源信号」hook，都只读不改 ROM 行为。
        installScanSignalHook(module, cl)
        installBackKeyHook(module, cl)

        HookLog.w(module, TAG,
            "event=qs_detail_card result=installed feature=${featureOn(module)} " +
                "target=${cls.name}#handleShowingDetail params=" +
                m.parameterTypes.joinToString(",") { it.simpleName })
    }

    /**
     * 加载条「负责检测搜索」的信号采集（只读，不改 ROM 行为）。
     *
     * 反编译 `ROM 源码` 得到 ROM 完整链路：
     * ```
     * WifiTile$WifiDetailAdapter.updateItems() / BluetoothTile$...updateItems()
     *   → QSTileImpl.fireScanStateChanged(Z)                  // 发 Handler 消息 MSG=9
     *   → QSTileImpl$H.handleMessage → QSTileImpl.handleScanStateChanged(Z)
     *   → 遍历 mCallbacks: QSTile.Callback.onScanStateChanged(Z)
     *   → QSDetail.access$500 → QSDetail.handleScanStateChanged(Z)   // ★ ROM 权威点
     *   → mScanState = Z + mQsDetailHeaderProgress 的 Animatable start()/stop()
     * ```
     * 挂两个源信号 hook：① [installDetailScanHook] 取 ROM 权威点；② [installTileScanHook]
     * 取上游 `fireScanStateChanged` 兜底。所有信号点均打 `HookLog.d`（受「详细日志」门控），
     * 真机 logcat 过滤 `scan_signal` / `scan_detail` / `scan_poll` 即可抓到整条链，
     * 快速定位哪一环断了 —— 这正是「负责检测搜索」的部分。
     */
    private fun installScanSignalHook(module: YukiModule, cl: ClassLoader) {
        installDetailScanHook(module, cl)
        installTileScanHook(module, cl)
    }

    /** 在类继承链上按「方法名 + 单 boolean 参数」找方法（含 private）。 */
    private fun findBoolMethod(cls: Class<*>, name: String): java.lang.reflect.Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val f = c.declaredMethods.firstOrNull {
                it.name == name &&
                    it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == Boolean::class.javaPrimitiveType
            }
            if (f != null) return f
            c = c.superclass
        }
        return null
    }

    /**
     * ROM 权威点：`QSDetail.handleScanStateChanged(Z)` —— 它同时写 `mScanState` 并
     * start()/stop() 原生扫描条 `mQsDetailHeaderProgress` 的 Animatable，是 ROM 自己
     * 「检测搜索」的落点。无条件缓存（只受 featureOn 门控），不需要 showing / cardKind /
     * DetailAdapter 恒等匹配 —— 那三重门控正是信号全丢的根因。
     */
    private fun installDetailScanHook(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_QS_DETAIL) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_detail_card scan_detail skip reason=cls_not_found")
            return
        }
        val m = runCatching { findBoolMethod(cls, "handleScanStateChanged") }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_detail_card scan_detail skip reason=method_not_found")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("qs_detail_card_scan_detail")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val v = chain.args.getOrNull(0) as? Boolean
                if (v != null && featureOn(module)) {
                    romScanning = v
                    scanSource = "QSDetail.handleScanStateChanged"
                    HookLog.d(module, TAG,
                        "event=qs_detail_card scan_detail on=$v showing=$showing kind=$cardKind")
                }
                chain.proceed()
            }
        HookLog.w(module, TAG, "event=qs_detail_card scan_detail installed target=${cls.name}")
    }

    /**
     * 上游兜底：`QSTileImpl.fireScanStateChanged(Z)`。WiFi/蓝牙扫描结果变化时由
     * `*.DetailAdapter.updateItems()` 调用；只在权威点还没给过信号时写入，避免别的磁贴
     * 的扫描状态污染当前卡片。
     */
    private fun installTileScanHook(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_QS_TILE_IMPL) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_detail_card scan_signal skip reason=cls_not_found")
            return
        }
        val m = runCatching { findBoolMethod(cls, "fireScanStateChanged") }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_detail_card scan_signal skip reason=method_not_found")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("qs_detail_card_scan")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val v = chain.args.getOrNull(0) as? Boolean
                if (v != null && featureOn(module)) {
                    val tn = chain.thisObject.javaClass.name
                    val fromDetail = scanSource.startsWith("QSDetail")
                    val relevant = when (cardKind) {
                        CardKind.WLAN -> tn.contains("WifiTile")
                        CardKind.BT -> tn.contains("BluetoothTile")
                        CardKind.PLAIN -> false
                    }
                    HookLog.d(module, TAG,
                        "event=qs_detail_card scan_signal on=$v tile=$tn " +
                            "relevant=$relevant fromDetail=$fromDetail " +
                            "showing=$showing kind=$cardKind source=$scanSource")
                    // 权威点（QSDetail）给过信号就不覆盖；否则只接受与当前卡片同类 tile 的信号，
                    // 且每次都更新（含 false）—— 否则扫描结束的 false 会被漏掉、加载条停不下来。
                    if (!fromDetail && relevant) {
                        romScanning = v
                        scanSource = "QSTileImpl.fireScanStateChanged:$tn"
                    }
                }
                chain.proceed()
            }
        HookLog.w(module, TAG, "event=qs_detail_card scan_hook installed target=${cls.name}")
    }

    /**
     * 返回键优先收起详情卡片，而不是收起整个 QS 面板。
     *
     * 反编译 `NotificationShadeWindowViewController$2.dispatchKeyEvent`：BACK 键在窗口层
     * 就被**无条件消费**（ACTION_DOWN 调 `StatusBar.onBackPressed()`，DOWN / UP 都 return
     * true），按键事件根本不会分发到我们的浮层 View —— 所以给浮层抢焦点 / OnKeyListener
     * 都无效。这里直接 hook `StatusBar.onBackPressed()`：浮层显示中不放行原逻辑，改走
     * [requestRomClose] 触发卡片收起动画，并 return true 表示已消费。
     */
    private fun installBackKeyHook(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_STATUS_BAR) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=qs_detail_card back_hook skip reason=cls_not_found")
            return
        }
        val m = runCatching {
            var c: Class<*>? = cls
            var found: java.lang.reflect.Method? = null
            while (c != null && c != Any::class.java) {
                found = c.declaredMethods.firstOrNull {
                    it.name == "onBackPressed" && it.parameterTypes.isEmpty()
                }
                if (found != null) break
                c = c.superclass
            }
            found
        }.getOrNull()
        if (m == null) {
            HookLog.w(module, TAG, "event=qs_detail_card back_hook skip reason=method_not_found")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("qs_detail_card_back")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (featureOn(module) && showing) {
                    HookLog.d(module, TAG, "event=qs_detail_card back_intercept")
                    requestRomClose(module)
                    return@intercept true
                }
                chain.proceed()
            }
        HookLog.w(module, TAG, "event=qs_detail_card back_hook installed target=${cls.name}")
    }

    // ---- 开关 / 取色 ----

    private fun featureOn(module: YukiModule): Boolean =
        runCatching {
            val p = module.getRemotePreferences(PREFS)
            // 自绘 QS 样式面板接管时自动启用同一套详细菜单界面（长按磁贴走
            // QSTileImpl#longClick() → QSDetail#handleShowingDetail，浮层挂在窗口根，
            // 位于自绘 host 之上），不再与其互斥；独立开关仍可单独开启。
            p.getBoolean(KEY_MASTER, true) &&
                (p.getBoolean(KEY_FEATURE, false) || QSStyleHooks.isActive(module))
        }.getOrDefault(false)

    private fun darkNow(ctx: Context?): Boolean {
        val um = ctx?.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return when (um?.nightMode) {
            UiModeManager.MODE_NIGHT_YES -> true
            UiModeManager.MODE_NIGHT_NO -> false
            else -> ((ctx?.resources?.configuration?.uiMode
                ?: 0) and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun resolveSeed(module: YukiModule, ctx: Context?): Int {
        val p = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
            ?: return NevisConfig.DEFAULT_SEED
        val source = p.getInt(NevisConfig.KEY_SEED_SOURCE, NevisConfig.SEED_SOURCE_ROM)
        if (source == NevisConfig.SEED_SOURCE_CUSTOM) {
            val c = p.getInt(NevisConfig.KEY_CUSTOM_SEED, 0)
            if (c != 0) return c
        }
        if (ctx != null) {
            runCatching {
                var id = accentId
                if (id == 0) {
                    id = ctx.resources.getIdentifier("system_accent1_600", "color", "android")
                    accentId = id
                }
                if (id != 0) {
                    val now = SystemClock.uptimeMillis()
                    var c = accentColor
                    if (c == 0 || now - accentResolveMs >= 2000L) {
                        c = ctx.getColor(id)
                        accentColor = c
                        accentResolveMs = now
                    }
                    return c
                }
            }
        }
        return NevisConfig.DEFAULT_SEED
    }

    private fun paletteFor(module: YukiModule, ctx: Context?): QsColorEngine.QsPalette? {
        val dark = darkNow(ctx)
        val seed = resolveSeed(module, ctx)
        val cached = palette
        if (cached != null && paletteDark == dark && paletteSeed == seed) return cached
        val built = runCatching { QsColorEngine.build(seed, dark) }.getOrNull() ?: return palette
        palette = built
        paletteDark = dark
        paletteSeed = seed
        return built
    }

    // ---- 浮层：挂到窗口最顶层 ----

    /** 沿 parent 链找到窗口最顶层 ViewGroup（DecorView / NotificationShadeWindowView）。 */
    private fun topHost(anchor: View): ViewGroup? {
        var cur: View? = anchor
        var top: ViewGroup? = null
        while (cur != null) {
            val node = cur
            if (node is ViewGroup) top = node
            cur = runCatching { node.parent as? View }.getOrNull()
        }
        return top ?: runCatching { anchor.rootView as? ViewGroup }.getOrNull()
    }

    private fun fullLp(vg: ViewGroup): ViewGroup.LayoutParams =
        if (vg is FrameLayout) {
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        } else {
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

    /**
     * 浮层根：额外监听「窗口不再可见」与「被 detach」。
     *
     * 动画期间会把真实 QS 磁贴 alpha 置 0（由 ghost 代替它参与变换）。正常关闭有
     * [removeHostImmediate] 恢复，但可能直接上滑收起整个通知栏、或 ROM 重建 QS 面板，
     * 这些路径不会回调我们的关闭逻辑 —— 若不恢复，磁贴会永久「消失」。这里在窗口隐藏/detach
     * 时主动把整个浮层清掉（进而恢复磁贴 alpha），兜住所有异常路径。
     */
    private class OverlayRoot(ctx: Context) : FrameLayout(ctx) {
        var onVanish: (() -> Unit)? = null
        /** 返回 true 时吞掉整棵浮层的触摸（动画播放期间点击屏幕无效果）。 */
        var blockInput: (() -> Boolean)? = null
        /** 返回键兜底（主路径是 StatusBar.onBackPressed hook）。 */
        var onBack: (() -> Unit)? = null

        override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
            val e = event ?: return false
            if (e.keyCode == KeyEvent.KEYCODE_BACK &&
                (e.action == KeyEvent.ACTION_DOWN || e.action == KeyEvent.ACTION_UP)) {
                // DOWN 也吞掉，避免 ROM 在 UP 之前抢先收起整个 QS 面板。
                if (e.action == KeyEvent.ACTION_UP) onBack?.invoke()
                return true
            }
            return super.dispatchKeyEvent(e)
        }

        override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
            // 拦在分发最上游：动画期间连开关、footer 按钮、dim 都收不到点击，
            // 杜绝「收起动画播放中点击 → 立即复位并重新播放一次」。
            if (blockInput?.invoke() == true) return true
            return super.dispatchTouchEvent(ev)
        }

        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            if (visibility != View.VISIBLE) onVanish?.invoke()
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            onVanish?.invoke()
        }
    }

    /**
     * hook 本就在主线程（QSDetail 的 Runnable 走 UI handler），同步构建浮层，不再无条件 post
     * 一帧 —— 那一帧里 ROM 原生 QSDetail 会先闪出来。
     */
    private fun showCard(module: YukiModule, anchor: View, adapter: Any, ax: Int, ay: Int) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showCardNow(module, anchor, adapter, ax, ay)
        } else {
            mainHandler.post { showCardNow(module, anchor, adapter, ax, ay) }
        }
    }

    private fun showCardNow(module: YukiModule, anchor: View, adapter: Any, ax: Int, ay: Int) {
        // ★ 必须在 removeHostImmediate() 之前取出并消费自绘磁贴锚点：
        //   removeHostImmediate() 会清空 customAnchorRect，若在其后才读，永远拿到 null，
        //   于是退回 ROM 的 (x=width/2, y=0) 顶端起点，表现为「从屏幕上方飞入」。
        val requestedAnchor = takeCustomAnchor()
            ?: runCatching { anchorResolver?.invoke(adapter) }.getOrNull()
        runCatching {
            val ctx = anchor.context ?: return@runCatching
            val vg = topHost(anchor) ?: run {
                HookLog.e(module, TAG, "event=qs_detail_card result=show_fail reason=no_top_host")
                return@runCatching
            }
            val pal = paletteFor(module, ctx) ?: return@runCatching

            // 上一个浮层：无动画立即移除（会恢复上一个真实磁贴 alpha、回收 bitmap）。
            removeHostImmediate()
            // 新浮层：清掉上一次遗留的延迟动作与关闭标志。
            pendingMoreSettings = null
            pendingCollapseQs = false
            pendingActionCtx = null
            closeRequested = false
            dismissRunning = false
            romScanning = null // 新浮层：等 ROM 下一次扫描信号
            scanSource = "none"
            lastLoaderActive = null
            // 参考实现 animateProgressBar 同款 1500ms 展开宽限期，展开即先播一轮，
            // 之后才严格跟随 ROM 扫描状态（既不「一直加载」也不「从不播放」）。
            scanGraceUntilMs = SystemClock.elapsedRealtime() + SCAN_GRACE_MS
            HookLog.d(module, TAG, "event=qs_detail_card scan_grace ms=$SCAN_GRACE_MS")

            // 提前定位真实磁贴，用它的 mTileCornerRadius 精确解析圆角，
            // 并缓存几何起点矩形，首帧 OnPreDraw 不再重复反射，动画加载更稳。
            // 优先用自绘磁贴的真实屏幕矩形，恢复「从哪来回哪去」；无自绘锚点时再找 ROM 磁贴。
            val anchorTile = if (requestedAnchor != null) {
                null to requestedAnchor
            } else {
                runCatching { findAnchorTile(anchor, adapter) }.getOrNull()
            }
            pendingAnchorTile = anchorTile
            radiusPx = if (requestedAnchor != null) dp(ctx, 20).toFloat()
            else resolveRadiusPx(ctx, anchorTile?.first)
            cardKind = cardKindOf(adapter)
            currentAdapter = adapter
            HookLog.d(module, TAG,
                "event=qs_detail_card radius=${radiusPx.toInt()}px " +
                    "tile=${anchorTile != null} kind=$cardKind")

            // ★ 不读 ctx.resources.displayMetrics：本机 ROM 的 SystemUI Resources
            //   存在配置缓存不刷新（见 SysUiConfigRefresh），横屏下 widthPixels/heightPixels
            //   可能仍是竖屏值，导致详细菜单高宽比不刷新。改从 Display.getRealMetrics 取
            //   实时屏幕尺寸；旋转时由下方 root 的 onLayoutChange 同步重算。
            val (cardW, cardH) = cardSize(ctx)

            // 注：不再改 ROM QSDetail 的 visibility。抑制 handleShowingDetail 后
            // QSDetail 保持布局默认的 INVISIBLE，原生卡片/header 不会显示。
            // ---- 浮层根：全屏，高 elevation 盖住 QS 磁贴 + QSDetail ----
            val root = OverlayRoot(ctx).apply {
                layoutParams = fullLp(vg)
                isClickable = true
                elevation = dp(ctx, 48).toFloat()
                // 窗口隐藏 / 被移除时兜底清场（恢复真实磁贴 alpha）。异步 post 避免
                // 在 onDetachedFromWindow 回调里重入 removeHostImmediate。
                onVanish = { mainHandler.post { runCatching { removeHostImmediate() } } }
                // 动画播放期间吞掉整棵浮层的触摸（设计要求「播放动画时点击屏幕无效果」）。
                blockInput = { animationRunning }
                // 返回键兜底 —— 抢焦点并吞 BACK，覆盖按键分发顺序不同的 ROM。
                isFocusable = true
                isFocusableInTouchMode = true
                onBack = { requestRomClose(module) }
            }

            // dim：设计要求不取色，固定 50% 纯黑；alpha 随动画 0→1。
            val dimV = View(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(Color.argb(128, 0, 0, 0))
                alpha = 0f
                setOnClickListener { requestRomClose(module) }
            }
            root.addView(dimV)

            // ---- 卡片：纯 flat 圆角，无描边高光、无自身 elevation 阴影 ----
            val bg = cardBackground(ctx, pal)
            val cardV = FrameLayout(ctx).apply {
                background = bg
                outlineProvider = ViewOutlineProvider.BACKGROUND
                clipToOutline = true
                isClickable = true // 吞卡片内点击，避免误触 dim
                pivotX = 0f
                pivotY = 0f
                // 关键：addView 之前就整体透明，任何情况下第一帧都不会闪出完整卡片。
                alpha = 0f
            }

            val cardInner = buildCardInner(ctx, pal, adapter, module, cardW, cardKind)
                .apply { alpha = 0f }
            cardV.addView(
                cardInner,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            val lp = FrameLayout.LayoutParams(cardW, cardH, Gravity.CENTER)

            // 预测量「内容区隐藏」时的自然高度，并依据初始开关状态决定卡片
            // 初始高度与 ROM 内容可见性 —— WiFi/蓝牙关闭态像安卓12+一样不显示
            // 「WLAN 已关闭」图标与文字，卡片直接以收缩高度出场（container transform 的
            // 终点矩形也在 OnPreDraw 里据此自然算出，无需二次收缩）。
            cardLp = lp
            cardExpandedH = cardH
            cardCollapsedH = cardH
            val ch0 = contentHostRef
            if (cardKind != CardKind.PLAIN && ch0 != null) {
                val prevVis = ch0.visibility
                ch0.visibility = View.GONE
                cardInner.measure(
                    View.MeasureSpec.makeMeasureSpec(cardW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                )
                cardCollapsedH = cardInner.measuredHeight.coerceAtLeast(dp(ctx, 160))
                val collapsedNow = toggleState == false
                ch0.visibility = if (collapsedNow) View.GONE else prevVis
                if (collapsedNow) lp.height = cardCollapsedH
            }
            HookLog.d(module, TAG,
                "event=qs_detail_card height expanded=$cardExpandedH " +
                    "collapsed=$cardCollapsedH toggle=$toggleState kind=$cardKind")

            root.addView(cardV, lp)

            // ★ 横竖屏旋转时刷新卡片高宽比：cardLp / cardExpandedH / cardCollapsedH
            //   是打开时一次性算好的，旋转后不会自行更新。以浮层根尺寸变化为触发，
            //   重新从 Display 读取真实屏幕尺寸并刷新卡片布局参数与折叠态高度。
            var firstRootLayout = true
            root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                if (firstRootLayout) {
                    firstRootLayout = false
                    return@addOnLayoutChangeListener
                }
                if (!showing || card !== cardV || animationRunning) return@addOnLayoutChangeListener
                val (nw, nh) = cardSize(ctx)
                val cur = cardLp ?: return@addOnLayoutChangeListener
                if (cur.width == nw && cur.height == nh) return@addOnLayoutChangeListener
                cur.width = nw
                cur.height = nh
                cardExpandedH = nh
                cardCollapsedH = nh
                contentHostRef?.let { ch0 ->
                    val prevVis = ch0.visibility
                    ch0.visibility = View.GONE
                    cardInner.measure(
                        View.MeasureSpec.makeMeasureSpec(nw, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    )
                    cardCollapsedH = cardInner.measuredHeight.coerceAtLeast(dp(ctx, 160))
                    ch0.visibility = prevVis
                    if (toggleState == false) cur.height = cardCollapsedH
                }
                cardV.setLayoutParams(cur)
                // 收起动画的终点与锚点位置也随旋转变化，按新几何重建，避免收起时错位
                val anchorTile = pendingAnchorTile
                val newRect = anchorTile?.let { pair ->
                    val tile = pair.first
                    if (tile != null && tile.isAttachedToWindow) {
                        val r = Rect()
                        if (tile.getGlobalVisibleRect(r) && !r.isEmpty && r.width() > 0 && r.height() > 0) {
                            r
                        } else pair.second
                    } else pair.second
                }
                val hostLoc = IntArray(2)
                root.getLocationOnScreen(hostLoc)
                lastGeom = buildGeom(
                    module, ctx, anchor, ax, ay,
                    hostLoc[0], hostLoc[1],
                    cardV.left.toFloat(), cardV.top.toFloat(),
                    nw.toFloat(), cur.height.toFloat(),
                    newRect,
                )
            }

            vg.addView(root)
            root.bringToFront()
            root.requestFocus() // 让浮层成为焦点 View，dispatchKeyEvent 才能收到 BACK
            host = root
            card = cardV
            dim = dimV
            cardBg = bg
            inner = cardInner
            anchorRef = anchor
            showing = true

            // watcher 依赖 host 已赋值，必须在 addView + 引用赋值之后启动
            // （放在 buildCardInner 里时 host 为 null，加载条从未播放）。
            startCardWatcher(module, ctx)
            // ROM 列表异步填充，补两次延迟重染保证新增条目文字/图标也适配、大图标保持隐藏。
            scheduleContentRetint(pal)

            // ---- 首帧绘制前：布局已完成，能拿到真实 left/top/width/height ----
            val vto = cardV.viewTreeObserver
            var geomFired = false
            vto.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    // attach 时临时 ViewTreeObserver 会被 merge 到窗口 observer，捕获的
                    // vto 可能已失效；用一次性标志 + 当前 observer 兜底，保证只执行一次。
                    if (geomFired) return true
                    geomFired = true
                    runCatching {
                        val obs = cardV.viewTreeObserver
                        if (obs.isAlive) obs.removeOnPreDrawListener(this)
                    }
                    if (!showing || card !== cardV) return true

                    val endLeft = cardV.left.toFloat()
                    val endTop = cardV.top.toFloat()
                    val endW = cardV.width.toFloat()
                    val endH = cardV.height.toFloat()
                    if (endW <= 0f || endH <= 0f) {
                        // 极端情况没布局好：直接以最终态显示，不做动画（不闪不卡）。
                        val flat = Geom(1f, 1f, 0f, 0f,
                            cornerRadiusPx(ctx), cornerRadiusPx(ctx))
                        lastGeom = flat
                        applyTransform(cardV, cardInner, dimV, bg, flat, 1f, 1f)
                        applyGhostTransform(flat, 1f, 1f)
                        return true
                    }

                    val hostLoc = IntArray(2)
                    root.getLocationOnScreen(hostLoc)
                    // 顺着 MonetQSHooks 已验证的 mRecords → tileView 链路，复用 showCardNow
                    // 提前缓存的真实磁贴 View（抓快照）与屏幕矩形（几何起点）。
                    val anchorTile = pendingAnchorTile
                    val geom = buildGeom(module, ctx, anchor, ax, ay,
                        hostLoc[0], hostLoc[1], endLeft, endTop, endW, endH,
                        anchorTile?.second)
                    lastGeom = geom

                    // ---- 磁贴 ghost：让原有 QS 磁贴划入 container transform ----
                    prepareGhost(ctx, root, anchorTile?.first, geom,
                        endLeft, endTop, endW, endH)

                    // 第一帧就套 t=0 起点态（卡片透明、ghost 显示磁贴），再启动弹簧动画。
                    applyTransform(cardV, cardInner, dimV, bg, geom, 0f, 0f)
                    applyGhostTransform(geom, 0f, 0f)
                    HookLog.w(module, TAG,
                        "event=qs_detail_card anim open ghost=${ghost != null} " +
                            "spring=expressive/default(0.8,380) " +
                            "geom_src=${if (anchorTile != null) "tile" else "fallback"}")
                    runAnimation(open = true, geom = geom, card = cardV,
                        inner = cardInner, dim = dimV, bg = bg, onEnd = null)
                    return true
                }
            })
        }.onFailure { HookLog.e(module, TAG, "event=qs_detail_card result=show_fail err=$it") }
    }

    /**
     * 找到**真实 QS 磁贴 View** 及其屏幕矩形，作为 container transform 起点。
     *
     * 顺着 `MonetQSHooks.refreshQSPanel()` 已验证的链路：
     *   `QSDetail.mQsPanel` → `QSPanel.mRecords`(ArrayList<TileRecord>)
     *   → `Record.detailAdapter`（QSPanel 展开时把 `tile.getDetailAdapter()` 存进来，
     *     正是本 hook 拿到的 adapter 对象）→ `TileRecord.tileView`（确切磁贴控件）。
     * 对象恒等匹配定位被点磁贴，`getGlobalVisibleRect()` 拿屏幕绝对矩形，与浮层根
     * 的屏幕位置相减即得 root 坐标系下的起点矩形。不受磁贴 translation / 分页布局影响。
     */
    private fun findAnchorTile(anchor: View, adapter: Any): Pair<View, Rect>? {
        val panel = runCatching {
            findField(anchor.javaClass, "mQsPanel")?.get(anchor)
        }.getOrNull() ?: return null
        val recs = runCatching {
            findField(panel.javaClass, "mRecords")?.get(panel) as? ArrayList<*>
        }.getOrNull() ?: return null
        for (rec in recs) {
            if (rec == null) continue
            val da = runCatching {
                findField(rec.javaClass, "detailAdapter")?.get(rec)
            }.getOrNull() ?: continue
            if (da !== adapter) continue
            val tv = runCatching {
                findField(rec.javaClass, "tileView")?.get(rec) as? View
            }.getOrNull() ?: continue
            if (!tv.isAttachedToWindow || tv.visibility != View.VISIBLE) continue
            val r = Rect()
            if (tv.getGlobalVisibleRect(r) && !r.isEmpty && r.width() > 0 && r.height() > 0) {
                return tv to r
            }
        }
        return null
    }

    /** 依据真实磁贴矩形（或 ROM x/y 兜底）构造 container transform 几何。 */
    private fun buildGeom(
        module: YukiModule,
        ctx: Context,
        anchor: View,
        ax: Int, ay: Int,
        hostX: Int, hostY: Int,
        endLeft: Float, endTop: Float, endW: Float, endH: Float,
        rect: Rect?,
    ): Geom {
        val radius = cornerRadiusPx(ctx) // 直接读真实磁贴 mTileCornerRadius（px）
        val source: String
        val startLeft: Float
        val startTop: Float
        val startW: Float
        val startH: Float
        if (rect != null) {
            source = "tile"
            startLeft = rect.left.toFloat() - hostX
            startTop = rect.top.toFloat() - hostY
            startW = rect.width().toFloat()
            startH = rect.height().toFloat()
        } else {
            // 兜底：非磁贴详情（showDetailAdapter 路径）或字段形状不同，仍用 ROM 的
            // (x, y) 换算成一个以锚点为中心的小胶囊，保证有起点、不至于无动画。
            source = "fallback"
            val anchorLoc = IntArray(2)
            anchor.getLocationOnScreen(anchorLoc)
            val cx = anchorLoc[0] + ax - hostX
            val cy = anchorLoc[1] + ay - hostY
            startW = (endW * 0.42f).coerceAtLeast(dp(ctx, 120).toFloat())
            startH = (endH * 0.16f).coerceIn(dp(ctx, 68).toFloat(), dp(ctx, 120).toFloat())
            startLeft = cx - startW / 2f
            startTop = cy - startH / 2f
        }
        HookLog.w(module, TAG,
            "event=qs_detail_card geom source=$source radius=${radius.toInt()} " +
                "start=[$startLeft,$startTop,$startW,$startH] end=[$endLeft,$endTop,$endW,$endH]")
        // 起点就是真实磁贴矩形，圆角直接取 ROM 磁贴圆角，并套 ROM 同款
        // clamp = min(r, min(w,h)/2)，不再自己合成胶囊圆角，与磁贴视觉完全一致。
        val startRadius = min(radius, min(startW, startH) / 2f)
        return Geom(
            sx0 = (startW / endW).coerceAtLeast(0.01f),
            sy0 = (startH / endH).coerceAtLeast(0.01f),
            tx0 = startLeft - endLeft,
            ty0 = startTop - endTop,
            startRadius = startRadius,
            endRadius = radius,
        )
    }

    // ---- 磁贴 ghost ----

    /**
     * 抓真实磁贴的 Bitmap 快照做成浮层 ghost，并隐藏真实磁贴。
     *
     * ghost laid out 在起点矩形，与 card 共用同一 [Geom] 的互补变换，u=0 / u=1 两端几何完全重合
     * —— 标准 container transform 的「共享容器」。内容通过 cross-fade 在两者间交接。
     *
     * OnPreDraw 时整个 view tree 已 measure/layout 完，新 addView 的 ghost 需手动
     * measure+layout 一次，保证**第一帧**就能画出来（否则又要等一帧 → 闪现）。
     */
    private fun prepareGhost(
        ctx: Context,
        root: FrameLayout,
        tileView: View?,
        geom: Geom,
        endLeft: Float, endTop: Float, endW: Float, endH: Float,
    ) {
        if (tileView == null) return
        val bmp = captureTileSnapshot(tileView) ?: return
        val gw = (endW * geom.sx0).roundToInt().coerceAtLeast(1)
        val gh = (endH * geom.sy0).roundToInt().coerceAtLeast(1)
        val gl = (endLeft + geom.tx0).roundToInt()
        val gt = (endTop + geom.ty0).roundToInt()
        val radius = min(geom.startRadius, min(gw, gh) / 2f)
        val iv = ImageView(ctx).apply {
            setImageBitmap(bmp)
            scaleType = ImageView.ScaleType.FIT_XY
            pivotX = 0f
            pivotY = 0f
            alpha = 0f
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, radius)
                }
            }
            clipToOutline = true
        }
        val lp = FrameLayout.LayoutParams(gw, gh).apply {
            leftMargin = gl
            topMargin = gt
        }
        root.addView(iv, lp)
        iv.measure(
            View.MeasureSpec.makeMeasureSpec(gw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(gh, View.MeasureSpec.EXACTLY),
        )
        iv.layout(gl, gt, gl + gw, gt + gh)
        ghost = iv
        ghostBitmap = bmp
        hideAnchorTile(tileView)
    }

    private fun captureTileSnapshot(tv: View): Bitmap? = runCatching {
        val w = tv.width
        val h = tv.height
        if (w <= 0 || h <= 0) return@runCatching null
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        tv.draw(Canvas(b))
        b
    }.getOrNull()

    private fun hideAnchorTile(tv: View) {
        restoreAnchorTile() // 先恢复上一次（快速切换磁贴时）
        tileViewRef = tv
        tileOrigAlpha = tv.alpha
        tv.alpha = 0f
        tileHidden = true
    }

    /** 任何退出路径都必须恢复真实磁贴 alpha，否则磁贴会永久「消失」。 */
    private fun restoreAnchorTile() {
        if (tileHidden) {
            runCatching { tileViewRef?.alpha = tileOrigAlpha }
        }
        tileHidden = false
        tileViewRef = null
        tileOrigAlpha = 1f
    }

    // ---- 卡片内部结构（贴近 参考实现 qsdialog，严格莫奈取色）----

    private fun buildCardInner(
        ctx: Context,
        pal: QsColorEngine.QsPalette,
        adapter: Any,
        module: YukiModule,
        cardW: Int,
        kind: CardKind,
    ): LinearLayout {
        // 只有 WLAN / BT 使用自绘外壳；其余一律按 ROM 默认列表行为。
        val wlanBt = kind != CardKind.PLAIN
        val padH = dp(ctx, 20)
        // 压到 12dp 太小，回调到 16dp（仍小于 的 20dp），
        // 兼顾视觉留白与圆屏手表设备能看到列表。
        val padV = dp(ctx, 16)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
        }

        // ===== 内容区：复用 ROM 的 createDetailView() 真实视图 =====
        // 真正挂载顺序为 header(标题+加载条) → 开关行 → 内容 → footer。
        val contentHost = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0, 1f,
            )
        }
        contentHostRef = contentHost
        val real = inflateDetailContent(ctx, adapter, contentHost, module, cardW)
        if (real != null) {
            runCatching { (real.parent as? ViewGroup)?.removeView(real) }
            if (!wlanBt) {
                // PLAIN（移动数据 / 屏幕缩放 / 投屏 / DND / 账户切换 / 天气…）
                // 一律按 ROM 默认行为：不改 background / padding / 可见性 / 图标，
                // 开关等控件留在 ROM 自己的列表里（例如屏幕缩放的 DisplayDensityPicker），
                // 不在顶部固定。外套 ScrollView(fillViewport=true) 仅为保证超长内容可滑动。
                // 与 ROM 源码 qs_detail.xml / 参考实现 NestedScrollView 同策略。
                val sv = ScrollView(ctx).apply {
                    setFillViewport(true)
                    isVerticalScrollBarEnabled = false
                }
                sv.addView(
                    real,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
                contentHost.addView(
                    sv,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            } else {
                // WLAN/BT：定制外壳 —— 清背景让卡片底色透出、矢量图标染 primary、
                // 隐藏 ROM 自带扫描条（改由标题下 Los24Loader 统一表现）。
                // ROM 内容根布局自带 16dp 左右 padding，比开关行（col 20 + row 4 = 24dp）
                // 窄 12dp，统一覆写成 4dp 让内容左右边距与开关控件同步。
                runCatching {
                    real.setPadding(dp(ctx, 4), real.paddingTop, dp(ctx, 4), real.paddingBottom)
                }
                real.background = null
                contentHost.addView(
                    real,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                tintDetailIcons(real, pal)
                // 内容异步刷新（WiFi/蓝牙列表）新增的图标也染色。
                contentHost.setOnHierarchyChangeListener(
                    object : ViewGroup.OnHierarchyChangeListener {
                        override fun onChildViewAdded(parent: View, child: View) {
                            tintDetailIcons(child, pal)
                            tintRomSwitches(child, pal)
                        }
                        override fun onChildViewRemoved(parent: View, child: View) = Unit
                    },
                )
            }
            // ROM 内容里的 TextView 统一染 onSurface，适配浅色/深色模式
            // （跳过 CompoundButton，避免破坏 ROM 自带开关/勾选框的文字状态）。
            tintDetailText(real, pal)
            // ROM 详情里自带的开关/勾选框也统一莫奈取色（含 PLAIN 卡片）。
            tintRomSwitches(real, pal)
        } else {
            val body = TextView(ctx).apply {
                text = ctx.getText(android.R.string.unknownName)
                textSize = 14f
                setTextColor(withAlpha(pal.labelInactive, 0.78f))
            }
            contentHost.addView(body)
        }

        // ===== header：参考实现 风格居中大标题 + 标题正下方居中 152dp 加载条 =====
        val headerHost = FrameLayout(ctx)
        val center = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val title = TextView(ctx).apply {
            text = callRom(adapter, "getTitle") as? CharSequence
                ?: ctx.getText(android.R.string.unknownName)
            textSize = 22f
            setTextColor(pal.labelInactive) // onSurface 系，深浅色自适应
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        center.addView(
            title,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        // 安卓11 DetailAdapter 无 getSubTitle（参考实现 TileDetailsViewModel 才有），副标题舍弃。
        if (wlanBt) {
            // 把 时代标题下那条「居中横条」正式实现为 参考实现 加载条。
            // 仅 WLAN/BT 才显示加载条，其他特殊卡片不再出现。
            // 宽 152dp / 高 4dp / 距标题 16dp（bluetooth_tile_dialog.xml 真值）/
            // 常驻轨道背景 + 可选动画段。删除旧装饰 handle 与满宽 ScanLoader，合并为这一条。
            val loader = Los24Loader(
                ctx,
                pal.iconActive,                     // 动画段：primary
                withAlpha(pal.labelInactive, 0.22f), // 常驻轨道：22% onSurface
            )
            headerLoader = loader
            // 动画由 startCardWatcher 的 scanningNow() 驱动 —— 展开 1500ms 宽限期内
            // 先播一轮（参考实现 animateProgressBar），之后严格跟随 ROM 扫描信号；
            // 关闭 / 未搜索时 setActive(false) 只留常驻背景轨道。
            center.addView(
                loader,
                LinearLayout.LayoutParams(dp(ctx, 152), dp(ctx, 4)).apply {
                    topMargin = dp(ctx, 14)
                },
            )
        } else {
            headerLoader = null
        }
        headerHost.addView(
            center,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        col.addView(
            headerHost,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        // ===== 无背景开关行：仅 WLAN/BT；左侧「开/关」状态文字 + 右侧原生 Switch =====
        if (wlanBt) {
            val toggle = runCatching {
                callRom(adapter, "getToggleState") as? Boolean
            }.getOrNull()
            toggleState = toggle
            if (toggle != null) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    // 无背景、无描边；左右 4dp 与内容区同步（col 已 20dp）。
                    // 上下 padding 6→10dp、topMargin 4→8dp。
                    setPadding(dp(ctx, 4), dp(ctx, 10), dp(ctx, 4), dp(ctx, 10))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(ctx, 8) }
                }
                val stateText = TextView(ctx).apply {
                    text = onOffLabel(ctx, toggle)
                    textSize = 16f
                    setTextColor(pal.labelInactive)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f,
                    )
                }
                stateTextRef = stateText
                // 换回 ROM 原生 android.widget.Switch 样式（设计要求），
                // 颜色仍全部取自同一 QsPalette（严格莫奈取色）。
                val sw = Switch(ctx).apply {
                    textOn = ""
                    textOff = ""
                    showText = false
                    isChecked = toggle
                    isEnabled = runCatching {
                        callRom(adapter, "getToggleEnabled") as? Boolean ?: true
                    }.getOrDefault(true)
                    thumbTintList = switchThumbTints(pal)
                    trackTintList = switchTrackTints(pal)
                }
                val listener = CompoundButton.OnCheckedChangeListener { _, checked ->
                    stateText.text = onOffLabel(ctx, checked)
                    toggleState = checked
                    runCatching { callRom(adapter, "setToggleState", checked) }
                        .onFailure {
                            HookLog.e(module, TAG, "event=qs_detail_card toggle err=$it")
                        }
                    // 关闭 → 隐藏内容区 + 卡片收缩；开启 → 显示内容区 + 卡片展开。
                    applyToggleState(ctx, checked, animate = true)
                }
                toggleListener = listener
                sw.setOnCheckedChangeListener(listener)
                switchRef = sw
                row.addView(stateText)
                row.addView(sw)
                col.addView(row)
            }
        } else {
            // 其余卡片不在顶部固定开关，开关留在 ROM 自己的列表里。
            toggleState = null
            stateTextRef = null
            switchRef = null
            toggleListener = null
        }

        col.addView(contentHost)

        // ===== footer：更多设置(getSettingsIntent) + 完成 =====
        val footer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(ctx, 8) }
        }
        val settingsIntent = runCatching {
            callRom(adapter, "getSettingsIntent") as? Intent
        }.getOrNull()
        val moreText = romString(ctx, "quick_settings_more_settings")
        if (settingsIntent != null && moreText != null) {
            val more = TextView(ctx).apply {
                text = moreText
                textSize = 14f
                setTextColor(pal.iconActive) // primary，borderless 文字按钮
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(ctx, 18), dp(ctx, 10), dp(ctx, 18), dp(ctx, 10))
                setOnClickListener {
                    // 动画期间点击无效；否则只登记待执行动作，先触发收起动画，
                    // 等动画播完（浮层移除）后再启动设置页 + 折叠整个 QS 面板。
                    if (animationRunning || closeRequested) return@setOnClickListener
                    pendingMoreSettings = settingsIntent
                    pendingCollapseQs = true
                    pendingActionCtx = ctx
                    requestRomClose(module)
                }
            }
            footer.addView(more)
        }
        val done = TextView(ctx).apply {
            text = romString(ctx, "quick_settings_done") ?: ctx.getText(android.R.string.ok)
            textSize = 14f
            setTextColor(pal.labelActive) // onPrimary
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 18).toFloat() // 圆角 18dp
                setColor(pal.iconActive) // primary 填充
            }
            setPadding(dp(ctx, 24), dp(ctx, 10), dp(ctx, 24), dp(ctx, 10))
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setOnClickListener { requestRomClose(module) }
        }
        footer.addView(done, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { marginStart = dp(ctx, 8) })
        col.addView(footer)

        // startCardWatcher 依赖 host 已赋值，改由 showCardNow 在 addView 之后启动
        // （放在这里时 host 仍是 null，watcher 直接 return，加载条从未播放）。
        return col
    }

    /**
     * 卡片生命周期 watcher（300ms 一跳），合并三件事：
     *
     * 1. **状态同步**：轮询 `DetailAdapter.getToggleState()`。BT 关闭态展开详情时 ROM 会
     *    自动启用蓝牙（`BluetoothTile.handleSecondaryClick` → showDetail），但卡片原先只在
     *    创建时读一次 toggle，导致开关 / 内容 / 高度都不刷新。现在发现 ROM 侧状态与本地
     *    [toggleState] 不一致就静默回写：临时摘除 Switch 监听器避免反向 `setToggleState`，
     *    同步状态文字、开关、内容可见性与卡片高度。
     * 2. **加载条**：由 [scanningNow] 统一裁定 —— 展开 1500ms 宽限期内先播一轮，
     *    之后严格跟随 ROM 扫描信号（[installDetailScanHook] 权威点 / [installTileScanHook]
     *    上游兜底 / 反射 `QSDetail.mScanState` / BT 的 `isDiscovering()`）。只有「开关开启
     *    且判定为搜索中」才 `setActive(true)`，其余只留 152dp 常驻背景轨道；状态翻转时打
     *    `scan_poll` 详细日志，便于抓 logcat 定位。
     * 3. **隐藏 WLAN 大预加载图标**：`WifiDetailAdapter.updateItems()` 在扫描出 AP 前调
     *    `QSDetailItems.setEmptyState(...)`，显示 `@android:id/empty` 里那个 56dp
     *    `@android:id/icon` 大 wifi 图标。ROM 异步刷新会重设，故每跳强制 GONE。
     *
     * 用 `host === owner` 守卫，浮层被移除后自动停。
     */
    private fun startCardWatcher(module: YukiModule, ctx: Context) {
        val owner = host ?: return
        val adapter = currentAdapter
        val tick = object : Runnable {
            override fun run() {
                if (!showing || host !== owner) {
                    headerLoader?.stop()
                    return
                }
                if (cardKind != CardKind.PLAIN) {
                    // 1) ROM 状态 → 卡片 UI（BT 展开自动开启后刷新）
                    val remote = adapter?.let {
                        runCatching { callRom(it, "getToggleState") as? Boolean }.getOrNull()
                    }
                    if (remote != null && remote != toggleState) {
                        toggleState = remote
                        stateTextRef?.text = onOffLabel(ctx, remote)
                        switchRef?.let { sw ->
                            val l = toggleListener
                            sw.setOnCheckedChangeListener(null)
                            sw.isChecked = remote
                            sw.setOnCheckedChangeListener(l)
                        }
                        applyToggleState(ctx, remote, animate = true)
                        HookLog.d(module, TAG, "event=qs_detail_card state_synced on=$remote")
                    }
                    // 2) 加载条：展开宽限期内 or ROM 正在搜索，且开关开启 → 播放动画段
                    val scanning = scanningNow()
                    val active = scanning && toggleState != false
                    headerLoader?.setActive(active)
                    // 只在状态翻转时打日志，真机可据此抓「负责检测搜索」的整条链。
                    if (active != lastLoaderActive) {
                        lastLoaderActive = active
                        HookLog.d(module, TAG,
                            "event=qs_detail_card scan_poll active=$active scanning=$scanning " +
                                "grace=${SystemClock.elapsedRealtime() < scanGraceUntilMs} " +
                                "rom=$romScanning source=$scanSource toggle=$toggleState")
                    }
                    // 3) WLAN 大预加载图标
                    if (cardKind == CardKind.WLAN) hideEmptyStateIcon(contentHostRef)
                }
                mainHandler.postDelayed(this, 300L)
            }
        }
        mainHandler.postDelayed(tick, 0)
    }

    /**
     * 隐藏 `QSDetailItems` empty state 里那个 56dp 大 wifi 预加载图标。
     *
     * 反编译 `qs_detail_items.xml`：`<LinearLayout android:id="@android:id/empty">` 内含
     * `<ImageView android:id="@android:id/icon" 56dp>` + `<TextView @android:id/title>`。
     * 列表项 `qs_detail_item.xml` **同样**用 `@android:id/icon`，因此必须先在整棵内容树里
     * 定位 `@android:id/empty` 容器，再在其内部找图标，避免误隐藏列表项图标。
     */
    private fun hideEmptyStateIcon(root: View?) {
        val v = root ?: return
        runCatching {
            val empty = v.findViewById<View>(android.R.id.empty) ?: return@runCatching
            val icon = empty.findViewById<View>(android.R.id.icon) ?: return@runCatching
            if (icon.visibility != View.GONE) icon.visibility = View.GONE
        }
    }

    /**
     * ROM 当前是否在搜索设备（加载条动画开关的唯一判据）。
     *
     * 1. **展开宽限期**（参考实现 `animateProgressBar` 的 `delay(0x5dc)` = 1500ms）：展开即
     *    先播一轮，避免 ROM 扫描已瞬间结束、`mScanState` 恒 false 时「从不播放」。
     * 2. 宽限期过后严格跟随 ROM：优先用两个扫描信号 hook 缓存的 [romScanning]（权威点
     *    `QSDetail.handleScanStateChanged` > 上游 `QSTileImpl.fireScanStateChanged`）；
     *    没收到就反射读 `QSDetail.mScanState`；BT 再补 `BluetoothAdapter.isDiscovering()`。
     */
    @Suppress("DEPRECATION")
    private fun scanningNow(): Boolean {
        if (SystemClock.elapsedRealtime() < scanGraceUntilMs) return true
        val cached = romScanning
        if (cached != null) return cached
        return when (cardKind) {
            CardKind.WLAN -> readRomScanState()
            CardKind.BT -> runCatching {
                BluetoothAdapter.getDefaultAdapter()?.isDiscovering == true
            }.getOrDefault(false) || readRomScanState()
            CardKind.PLAIN -> false
        }
    }

    /** 扫描信号最后兜底：反射读 QSDetail 的私有 mScanState。 */
    private fun readRomScanState(): Boolean {
        val self = anchorRef ?: return false
        return runCatching {
            findField(self.javaClass, "mScanState")?.getBoolean(self) ?: false
        }.getOrDefault(false)
    }

    /**
     * ROM 内容（WiFi/蓝牙列表）多为异步填充，初次 [tintDetailText] / [tintDetailIcons]
     * 覆盖不到后续新增的条目。展开后延迟两次对内容区做一次轻量重染，保证异步刷新出来的
     * item 也适配浅色/深色。图标染色只对 WLAN/BT 定制分支生效，PLAIN 分支
     * 保持 ROM 默认行为；WLAN 同时再压一次大预加载图标。
     */
    private fun scheduleContentRetint(pal: QsColorEngine.QsPalette) {
        val ch = contentHostRef ?: return
        val owner = host
        val kind = cardKind
        listOf(300L, 1000L).forEach { delay ->
            mainHandler.postDelayed({
                if (!showing || host !== owner) return@postDelayed
                for (i in 0 until ch.childCount) {
                    val child = ch.getChildAt(i) ?: continue
                    if (kind != CardKind.PLAIN) tintDetailIcons(child, pal)
                    tintDetailText(child, pal)
                    tintRomSwitches(child, pal) // 异步新增的 ROM 开关也取色
                }
                if (kind == CardKind.WLAN) hideEmptyStateIcon(ch)
            }, delay)
        }
    }

    /** 反射调 `DetailAdapter.createDetailView`，按 getMetricsCategory() 缓存复用真实内容视图。 */
    private fun inflateDetailContent(
        ctx: Context,
        adapter: Any,
        parent: ViewGroup,
        module: YukiModule,
        cardW: Int,
    ): View? {
        val cat = runCatching {
            (callRom(adapter, "getMetricsCategory") as? Number)?.toInt() ?: -1
        }.getOrDefault(-1)
        // 系统语言变化时清缓存，让 createDetailView 用新 locale 重建内容，
        // 保证卡片内 ROM 文案跟随系统语言（设计要求「语言尽量跟随系统」）。
        val loc = runCatching {
            ctx.resources.configuration.locales.toString()
        }.getOrDefault("")
        if (detailCacheLocale.isNotEmpty() && loc != detailCacheLocale) {
            detailCache.clear()
            HookLog.d(module, TAG, "event=qs_detail_card locale_changed clear_cache $loc")
        }
        detailCacheLocale = loc
        val cached = if (cat >= 0) detailCache.get(cat) else null
        val v = runCatching {
            val m = adapter.javaClass.methods.firstOrNull {
                it.name == "createDetailView" &&
                    it.parameterTypes.size == 3 &&
                    it.parameterTypes[0] == Context::class.java &&
                    it.parameterTypes[1] == View::class.java &&
                    it.parameterTypes[2] == ViewGroup::class.java
            } ?: return@runCatching null
            m.isAccessible = true
            m.invoke(adapter, ctx, cached, parent) as? View
        }.getOrNull()
        if (v == null) {
            HookLog.w(module, TAG,
                "event=qs_detail_card result=content_null adapter=${adapter.javaClass.name}")
            return null
        }
        if (cat >= 0) detailCache.put(cat, v)
        HookLog.d(module, TAG,
            "event=qs_detail_card content=${v.javaClass.name} cat=$cat cached=${cached != null}")
        return v
    }

    /**
     * 对真实内容里的**矢量图标 / 进度条**做处理（呼应「莫奈取色优化」）：
     *  - 矢量 ImageView → SRC_IN 染 primary；
     *  - ROM 自带 ProgressBar（设备搜索指示）→ 参考实现 primary 染色，并 GONE 隐藏（改由我们
     *    标题下的 参考实现 加载条统一表现，避免重复进度条）。Switch/CheckBox 一律不碰。
     */
    private fun tintDetailIcons(v: View, pal: QsColorEngine.QsPalette) {
        runCatching {
            if (v is ProgressBar) {
                // ROM 自带扫描进度条：染成 primary 并隐藏，由标题下 Los24Loader 统一表现。
                v.progressTintList = ColorStateList.valueOf(pal.iconActive)
                v.indeterminateTintList = ColorStateList.valueOf(pal.iconActive)
                v.visibility = View.GONE
            } else if (v is ImageView) {
                val d = v.drawable
                if (d != null && d !is BitmapDrawable) {
                    v.setColorFilter(pal.iconActive, PorterDuff.Mode.SRC_IN) // primary
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    v.getChildAt(i)?.let { tintDetailIcons(it, pal) }
                }
            }
        }
    }

    /**
     * 把 ROM 内容里的 TextView 文字色统一染成 `pal.labelInactive`(onSurface)，
     * 适配浅色 / 深色模式。ROM 内容视图用的是 SystemUI 自身主题色，挂到我们莫奈取色的
     * 卡片上后可能与底色对比度不足；统一换成同一 scheme 的 onSurface。跳过
     * CompoundButton（Switch / CheckBox / RadioButton），避免破坏其文字状态。
     */
    private fun tintDetailText(v: View, pal: QsColorEngine.QsPalette) {
        runCatching {
            if (v is TextView && v !is android.widget.CompoundButton) {
                v.setTextColor(pal.labelInactive)
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    v.getChildAt(i)?.let { tintDetailText(it, pal) }
                }
            }
        }
    }

    /**
     * 开关状态驱动内容可见性 + 卡片高度收缩 / 展开。
     *
     * 关闭 → 整块隐藏 ROM 内容区（连带 `QSDetailItems` 的 `@android:id/empty` 图标与
     * 「WLAN 已关闭」文字，对齐安卓12+ 无该字样的设计），卡片收缩到 header+加载条+
     * 开关行+footer 的自然高度；开启 → 内容显示、卡片展开回 0.82 屏高。
     * 加载条在关闭态 `setActive(false)`，只留 152dp 常驻背景轨道（设计要求）。
     */
    private fun applyToggleState(ctx: Context, on: Boolean, animate: Boolean) {
        if (cardKind == CardKind.PLAIN) return // PLAIN 卡片无自绘开关，不做高度收缩
        val ch = contentHostRef ?: return
        val lp = cardLp ?: return
        val c = card ?: return
        val target = if (on) cardExpandedH else cardCollapsedH
        ch.visibility = if (on) View.VISIBLE else View.GONE
        // 只有开关开启且 ROM 正在搜索才播放动画段，否则只留常驻背景轨道。
        headerLoader?.setActive(on && scanningNow())
        if (!animate) {
            lp.height = target
            c.requestLayout()
            return
        }
        animateCardHeight(target)
    }

    /** 卡片高度平滑过渡（Gravity.CENTER 使上下同时收缩/展开，贴近安卓12+ 观感）。 */
    private fun animateCardHeight(target: Int) {
        val lp = cardLp ?: return
        val c = card ?: return
        if (lp.height == target) return
        heightAnimator?.cancel()
        val va = ValueAnimator.ofInt(lp.height, target).apply {
            duration = 320L
            // M3 emphasized decelerate；此处不用弹簧，避免高度过冲成负值。
            interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener {
                lp.height = (it.animatedValue as Int).coerceAtLeast(1)
                c.requestLayout()
            }
        }
        heightAnimator = va
        va.start()
    }

    /**
     * 精确对齐 ROM 磁贴圆角。
     *
     * 反编译 `ROM 源码` 的 `QSTileBaseView` 确认真实链路：
     * `cornerRadiusFromSetting(Context)` → 私有字段 `mTileCornerRadius:I`（**已是 px**）
     * → `clampedTileCornerRadius()` = min(mTileCornerRadius, min(w,h)/2)。
     *
     * 此前 自己重算 `getIntForUser` 再乘 density，与 ROM 实际取值不一致。现在按
     * 优先级直接读 ROM 自己算好的值，全程零单位换算：
     * 1. 真实磁贴实例的 `mTileCornerRadius`（最准，ROM 已从 system:qs_tile_corner_radius 算好）；
     * 2. ROM 实例方法 `clampedTileCornerRadius()`（含 clamp）；
     * 3. ROM 静态方法 `cornerRadiusFromSetting(Context)`；
     * 4. ROM `R.dimen.qs_tile_corner_radius`；
     * 5. 兜底 18dp。
     */
    private fun resolveRadiusPx(ctx: Context, tileView: View?): Float {
        // 1) 真实磁贴实例已缓存的 px 圆角
        if (tileView != null) {
            val raw = runCatching {
                findField(tileView.javaClass, "mTileCornerRadius")?.getInt(tileView) ?: -1
            }.getOrNull() ?: -1
            if (raw > 0) return raw.toFloat()
            // 2) ROM 自身 clamp 后的实际渲染圆角
            val clamped = runCatching {
                var c: Class<*>? = tileView.javaClass
                var mm: java.lang.reflect.Method? = null
                while (c != null && c != Any::class.java) {
                    mm = runCatching {
                        c.getDeclaredMethod("clampedTileCornerRadius")
                    }.getOrNull()
                    if (mm != null) break
                    c = c.superclass
                }
                val m = mm ?: return@runCatching -1
                m.isAccessible = true
                (m.invoke(tileView) as? Number)?.toInt() ?: -1
            }.getOrNull() ?: -1
            if (clamped > 0) return clamped.toFloat()
        }
        // 3) ROM 静态 cornerRadiusFromSetting(Context)
        val fromSetting = runCatching {
            var c: Class<*>? = tileView?.javaClass
                ?: Class.forName(
                    "com.android.systemui.qs.tileimpl.QSTileBaseView",
                    false, ctx.classLoader,
                )
            var px = -1
            while (c != null && c != Any::class.java) {
                val m = runCatching {
                    c.getDeclaredMethod("cornerRadiusFromSetting", Context::class.java)
                }.getOrNull()
                if (m != null) {
                    m.isAccessible = true
                    px = (m.invoke(null, ctx) as? Number)?.toInt() ?: -1
                    break
                }
                c = c.superclass
            }
            px
        }.getOrDefault(-1)
        if (fromSetting > 0) return fromSetting.toFloat()
        // 4) ROM dimen
        val fromDimen = runCatching {
            val id = ctx.resources.getIdentifier("qs_tile_corner_radius", "dimen", ROM_PKG)
            if (id != 0) ctx.resources.getDimensionPixelSize(id) else -1
        }.getOrDefault(-1)
        if (fromDimen > 0) return fromDimen.toFloat()
        // 5) 兜底
        return dp(ctx, 18).toFloat()
    }

    /** 动画各阶段统一取 [radiusPx]（showCardNow 已用真实磁贴解析好）；缓存失效时才重算。 */
    private fun cornerRadiusPx(ctx: Context): Float =
        if (radiusPx > 0f) radiusPx else resolveRadiusPx(ctx, tileViewRef)

    /**
     * 卡片分类。反编译 `ROM 源码` 确认各类 DetailAdapter：
     *  - WLAN：`WifiTile$WifiDetailAdapter`（QSDetailItems 列表 + 56dp 大预加载图标）
     *  - BT  ：`BluetoothTile$BluetoothDetailAdapter`（关闭态展开时 ROM 会自动启用蓝牙）
     *  - 其余：`CellularTile$CellularDetailAdapter`、`DensityTile$DensityDetailAdapter`
     *    （屏幕缩放）、`CastTile$CastDetailAdapter`、`DndTile$DndDetailAdapter`、
     *    `UserTile`、`WeatherTile$WeatherDetailAdapter` … 这些卡片的开关/选项都放在
     *    ROM 自己的列表内容里（例如屏幕缩放由 DisplayDensityPicker 生成）。
     *
     * 加载条与定制外壳**只出现在 WLAN 和 BT**；其余卡片一律按 ROM
     * 默认行为处理 —— 不在顶部固定开关、不改背景 / padding / 可见性 / 图标，
     * 仅外套 ScrollView(fillViewport) 保证超长内容可滑动。
     */
    private enum class CardKind { WLAN, BT, PLAIN }

    private fun cardKindOf(adapter: Any): CardKind {
        val n = adapter.javaClass.name
        return when {
            n.contains("WifiTile") && n.contains("WifiDetailAdapter") -> CardKind.WLAN
            n.contains("BluetoothTile") && n.contains("BluetoothDetailAdapter") -> CardKind.BT
            else -> CardKind.PLAIN
        }
    }

    /**
     * 开关行左侧状态文字优先取 ROM `switch_bar_on` / `switch_bar_off`
     * （SystemUI 资源，跟随系统语言），彻底避免模块资源 id 在 SystemUI 进程错位；
     * 取不到时按 locale 兜底中文「开/关」或英文 On/Off。
     */
    private fun onOffLabel(ctx: Context, on: Boolean): CharSequence {
        val rom = romString(ctx, if (on) "switch_bar_on" else "switch_bar_off")
        if (!rom.isNullOrEmpty()) return rom
        val lang = runCatching {
            ctx.resources.configuration.locales.get(0)?.language
        }.getOrNull()
        val zh = lang?.startsWith("zh", ignoreCase = true) == true
        return when {
            zh && on -> "开"
            zh -> "关"
            on -> "On"
            else -> "Off"
        }
    }

    /**
     * 开关取色统一规范，对齐模块 UI 的
     * `SwitchDefaults.colors(checkedIconColor=primary, uncheckedIconColor=surfaceContainerHighest)`
     * 与 M3 默认色：**选中轨道纯 primary**（用了 50% 半透明，偏灰不好看）、
     * 选中拇指 onPrimary、未选中拇指 outline、未选中轨道 surfaceContainerHighest。
     * 全部来自同一 [QsColorEngine.QsPalette]，严格莫奈取色。
     */
    private fun switchThumbTints(pal: QsColorEngine.QsPalette): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(pal.labelActive, pal.switchOutline),
    )

    private fun switchTrackTints(pal: QsColorEngine.QsPalette): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(pal.iconActive, pal.switchTrackOff),
    )

    /**
     * 把 ROM 详情内容里**自带的开关控件**（Switch / CheckBox / RadioButton）
     * 也统一染成莫奈配色。只改 tint，不改布局 / 可见性 / 文字，保持 ROM 默认行为 ——
     * 设计要求「别的详细卡片界面也改」，例如屏幕缩放列表里的开关。
     */
    private fun tintRomSwitches(v: View, pal: QsColorEngine.QsPalette) {
        runCatching {
            if (v is Switch) {
                v.thumbTintList = switchThumbTints(pal)
                v.trackTintList = switchTrackTints(pal)
            } else if (v is CompoundButton) {
                v.buttonTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(pal.iconActive, pal.switchOutline),
                )
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    v.getChildAt(i)?.let { tintRomSwitches(it, pal) }
                }
            }
        }
    }

    // ---- container transform 动画 ----

    private data class Geom(
        val sx0: Float, val sy0: Float,
        val tx0: Float, val ty0: Float,
        val startRadius: Float, val endRadius: Float,
    )

    /**
     * 自实现弹簧插值器（目标 ROM 无 androidx.dynamicanimation / Compose spring 库）。
     *
     * 与 Compose `SpringSimulation` 相同的单位质量阻尼谐振解析解，初值 x(0)=0、目标 1、初速 0：
     *  - 欠阻尼 ζ<1：`1 - e^(-ζωn t)·[cos(ωd t) + (ζωn/ωd)·sin(ωd t)]`，ωd=ωn√(1-ζ²)
     *  - 临界 ζ=1：`1 - (1+ωn t)·e^(-ωn t)`
     *  - 过阻尼 ζ>1：`1 - (r2·e^(r1 t) - r1·e^(r2 t))/(r2 - r1)`，r=-ζωn ± ωn√(ζ²-1)
     *
     * `getInterpolation` 返回**允许 >1**（overshoot），ValueAnimator 不 clamp，于是 scale /
     * translation 会自然「弹过一点再收回」，与安卓17 一致。ωn=√stiffness。
     * 展开与收起统一用 参考实现 `ExpressiveMotionSchemeImpl.defaultSpatialSpec`
     * (ζ=0.8, k=380)，回弹约 1.5%，与展开一致、对齐 参考实现（此前收起用 fastSpatial 回弹过大）。
     */
    private class SpringInterpolator(
        dampingRatio: Float,
        stiffness: Float,
        private val durationSec: Float,
    ) : TimeInterpolator {
        private val z = dampingRatio.coerceAtLeast(0.01f)
        private val wn = sqrt(stiffness)

        override fun getInterpolation(input: Float): Float {
            val t = input * durationSec
            val decay = exp(-z * wn * t)
            return when {
                z < 1f - 1e-4f -> {
                    val wd = wn * sqrt(1f - z * z)
                    1f - decay * (cos(wd * t) + (z * wn / wd) * sin(wd * t))
                }
                z <= 1f + 1e-4f -> 1f - (1f + wn * t) * decay
                else -> {
                    val a = wn * sqrt(z * z - 1f)
                    val r1 = -z * wn + a
                    val r2 = -z * wn - a
                    1f - (r2 * exp(r1 * t) - r1 * exp(r2 * t)) / (r2 - r1)
                }
            }
        }

        companion object {
            /**
             * 弹簧的物理「稳定时长」：包络 e^(-ζωn t) 衰减到 1% 约 -ln(0.01)/(ζωn)，再乘 1.8
             * 让欠阻尼的第一峰 overshoot 与回落完整可见。
             */
            fun settleSeconds(damping: Float, stiffness: Float): Float {
                val wn = sqrt(stiffness)
                return ((-ln(0.01f) / (damping * wn)) * 1.8f).coerceIn(0.42f, 0.90f)
            }
        }
    }

    /**
     * 卡片容器变换。
     * @param geomU 用于 scale/translation 的几何进度：展开允许 >1 的轻微过冲（弹一下），
     *               收起必须 clamp（否则负 scale 会让卡片翻转）。
     * @param safeU 恒 clamp 到 [0,1]，用于圆角/alpha，防越界。
     */
    private fun applyTransform(
        card: View, inner: View, dim: View, bg: GradientDrawable, g: Geom,
        geomU: Float, safeU: Float,
    ) {
        card.scaleX = lerp(g.sx0, 1f, geomU)
        card.scaleY = lerp(g.sy0, 1f, geomU)
        card.translationX = lerp(g.tx0, 0f, geomU)
        card.translationY = lerp(g.ty0, 0f, geomU)
        bg.cornerRadius = lerp(g.startRadius, g.endRadius, safeU)
        card.invalidateOutline()
        // 卡片容器在 u 前段淡入：u=0 时完全透明（此时由 ghost 显示磁贴），不闪现。
        card.alpha = ((safeU - 0.08f) / 0.42f).coerceIn(0f, 1f)
        dim.alpha = safeU
        // 内容 fade-through：后 58% 区间淡入，避免缩放早期内容被压扁。
        inner.alpha = ((safeU - 0.42f) / 0.58f).coerceIn(0f, 1f)
    }

    /**
     * 磁贴 ghost 的互补变换：ghost laid out 在磁贴矩形，u=0 与卡片起点重合（scale 1），
     * u=1 放大/位移到卡片矩形（scale 1/sx0、translation -tx0）。
     *
     * @param rawU 弹簧原始进度，收起时允许 &lt;0 —— 这会让 ghost 缩得比默认位置更小、位移越过
     *             头，再弹回，即「QS 磁贴连贯位移缩小到默认位置并回弹」。
     * @param safeU clamp 后的进度，只用于 alpha 防越界。
     */
    private fun applyGhostTransform(g: Geom, rawU: Float, safeU: Float) {
        val v = ghost ?: return
        v.scaleX = lerp(1f, 1f / g.sx0, rawU)
        v.scaleY = lerp(1f, 1f / g.sy0, rawU)
        v.translationX = lerp(0f, -g.tx0, rawU)
        v.translationY = lerp(0f, -g.ty0, rawU)
        v.alpha = (1f - safeU / 0.42f).coerceIn(0f, 1f)
    }

    private fun runAnimation(
        open: Boolean,
        geom: Geom,
        card: View,
        inner: View,
        dim: View,
        bg: GradientDrawable,
        onEnd: (() -> Unit)?,
    ) {
        animator?.cancel()
        // 动画播放期间吞掉所有点击。上面的 cancel() 会同步回调旧动画的
        // onAnimationEnd（把 animationRunning 置 false），所以必须在 cancel 之后再置 true。
        animationRunning = true
        // 展开与收起都用 参考实现 defaultSpatial(0.8,380)。
        val damping = SPRING_DAMPING
        val stiffness = SPRING_STIFFNESS
        val durSec = SpringInterpolator.settleSeconds(damping, stiffness)
        val va = if (open) ValueAnimator.ofFloat(0f, 1f) else ValueAnimator.ofFloat(1f, 0f)
        va.duration = (durSec * 1000f).toLong()
        va.interpolator = SpringInterpolator(damping, stiffness, durSec)
        va.addUpdateListener { a ->
            val raw = a.animatedValue as Float
            val safe = raw.coerceIn(0f, 1f)
            // 展开：卡片可轻微过冲弹一下（约 1.5%）；收起：卡片 clamp 防翻转，回弹交给 ghost。
            val geomU = if (open) raw else safe
            applyTransform(card, inner, dim, bg, geom, geomU, safe)
            applyGhostTransform(geom, raw, safe)
        }
        // cancel() 也会回调 onAnimationEnd；快速切换磁贴时，新浮层会 cancel 旧浮层的
        // 关闭动画，不能让这次 cancel 误触发 onEnd 去 removeHostImmediate()（否则刚建好的
        // 新浮层会被删掉）。用 canceled 标志只让「自然播完」的关闭动画执行收尾。
        var canceled = false
        va.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: android.animation.Animator) {
                canceled = true
            }
            override fun onAnimationEnd(animation: android.animation.Animator) {
                animationRunning = false
                if (!open && !canceled) onEnd?.invoke()
            }
        })
        animator = va
        va.start()
    }

    // ---- 关闭 ----

    /** 由「完成」/遮罩/「更多设置」主动关闭：通知 ROM 关详情，触发 adapter==null 收起流程。 */
    private fun requestRomClose(module: YukiModule) {
        // 动画播放中、或已发起过关闭 → 直接吞掉点击，避免「立即复位并重新
        // 播放一次收起动画」。遮罩/完成/更多设置三个入口都走这里，统一屏蔽。
        if (animationRunning || closeRequested) {
            HookLog.d(module, TAG, "event=qs_detail_card close_ignored reason=animating")
            return
        }
        closeRequested = true
        val self = anchorRef
        if (self == null) { dismissCard(module); return }
        val ok = runCatching {
            val f = findField(self.javaClass, "mQsPanel") ?: return@runCatching false
            val panel = f.get(self) ?: return@runCatching false
            val close = panel.javaClass.getMethod("closeDetail")
            close.isAccessible = true
            close.invoke(panel)
            true
        }.getOrDefault(false)
        HookLog.d(module, TAG, "event=qs_detail_card closeDetail=$ok")
        if (!ok) {
            // 兜底：拿不到 QSPanel 时直接移除浮层（ROM 状态可能残留，但至少不卡死 UI）。
            dismissCard(module)
        } else {
            // closeDetail() 正常会回调 handleShowingDetail(null, ...) → 本 hook 的收起分支。
            // 但个别 ROM 实现可能不回调，导致浮层一直盖在面板上。延时兜底：若届时的浮层
            // 仍是本次这一个（期间没有新开详情），就强制收起，避免卡死。
            val closingHost = host
            mainHandler.postDelayed({
                if (closingHost != null && showing && host === closingHost) {
                    HookLog.d(module, TAG, "event=qs_detail_card close_fallback")
                    dismissCard(module)
                }
            }, 900L)
        }
    }

    /** 折叠整个 QS 面板（通知栏）：反射 StatusBarManager.collapsePanels（隐藏 API）。 */
    private fun collapseQsPanel(ctx: Context, module: YukiModule) {
        val ok = runCatching {
            val sbm = ctx.getSystemService("statusbar") ?: return@runCatching false
            val cls = sbm.javaClass
            val m = runCatching { cls.getMethod("collapsePanels") }.getOrNull()
                ?: runCatching { cls.getMethod("animateCollapsePanels", Int::class.javaPrimitiveType) }
                    .getOrNull()
                ?: return@runCatching false
            m.isAccessible = true
            if (m.parameterTypes.isEmpty()) m.invoke(sbm) else m.invoke(sbm, 0)
            true
        }.getOrDefault(false)
        HookLog.d(module, TAG, "event=qs_detail_card collapse_qs=$ok")
    }

    /**
     * 收起动画播完后执行「更多设置」登记的延迟动作。
     * 设计要求「点击后先播放完卡片收起动画，再收起 QS 面板」，因此 startActivity 与
     * collapsePanels 都不能在点击当下执行，统一延后到这里。
     */
    private fun drainPendingActions(module: YukiModule) {
        val ctx = pendingActionCtx
        val si = pendingMoreSettings
        val collapse = pendingCollapseQs
        pendingActionCtx = null
        pendingMoreSettings = null
        pendingCollapseQs = false
        if (ctx == null) return
        if (si != null) {
            runCatching { ctx.startActivity(si.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { HookLog.e(module, TAG, "event=qs_detail_card settings err=$it") }
        }
        if (collapse) collapseQsPanel(ctx, module)
    }

    /** 收起：反向动画 → 移除浮层 → 执行「更多设置」延迟动作。幂等。 */
    private fun dismissCard(module: YukiModule) {
        mainHandler.post {
            // 收起动画已在播（ROM 可能因重复点击多次回调 handleShowingDetail）
            // → 直接忽略，避免重新播放一次收起动画。
            if (dismissRunning) {
                HookLog.d(module, TAG, "event=qs_detail_card dismiss ignored reason=running")
                return@post
            }
            // 收起动画期间不再跑高度收缩/展开动画，避免与 scale/translation 打架。
            runCatching { heightAnimator?.cancel() }
            val c = card
            val i = inner
            val d = dim
            val bg = cardBg
            if (!showing || c == null || i == null || d == null || bg == null) {
                removeHostImmediate()
                return@post
            }
            // 用上次几何值反向；若拿不到就重建一个「从中心小胶囊」的等价几何。
            val g = lastGeom ?: Geom(
                sx0 = 0.42f, sy0 = 0.16f, tx0 = 0f, ty0 = 0f,
                startRadius = dp(c.context, 40).toFloat(),
                endRadius = cornerRadiusPx(c.context),
            )
            dismissRunning = true
            HookLog.d(module, TAG,
                "event=qs_detail_card anim close ghost=${ghost != null} " +
                    "spring=expressive/default(0.8,380)")
            runAnimation(
                open = false, geom = g, card = c, inner = i, dim = d, bg = bg,
                onEnd = {
                    dismissRunning = false
                    removeHostImmediate()
                    // 收起动画完整播完、浮层移除后，才启动设置页 / 收 QS 面板。
                    drainPendingActions(module)
                },
            )
            HookLog.d(module, TAG, "event=qs_detail_card dismiss")
        }
    }

    @Volatile private var lastGeom: Geom? = null

    private fun removeHostImmediate() {
        if (removing) return
        removing = true
        try {
            runCatching { animator?.cancel() }
            animator = null
            runCatching { heightAnimator?.cancel() }
            heightAnimator = null
            runCatching { headerLoader?.stop() }
            headerLoader = null
            // 任何退出路径都恢复真实磁贴 alpha，并回收 ghost bitmap。
            restoreAnchorTile()
            runCatching {
                ghost?.setImageBitmap(null)
                ghostBitmap?.recycle()
            }
            ghost = null
            ghostBitmap = null
            runCatching {
                val h = host
                (h?.parent as? ViewGroup)?.removeView(h)
            }
            host = null
            card = null
            dim = null
            cardBg = null
            inner = null
            anchorRef = null
            lastGeom = null
            // 不清 customAnchorRect：openDetails 可能先关闭旧卡片再开新卡片，
            // 由 showCardNow 的 takeCustomAnchor() 一次性消费（带 2s 时效兜底）。
            // 清掉所有交互/动画状态，避免残留到下一次浮层。
            // pendingMoreSettings / pendingCollapseQs / pendingActionCtx 留给
            // drainPendingActions 消费（或由 showCardNow 开新浮层时清空）。
            animationRunning = false
            closeRequested = false
            dismissRunning = false
            pendingAnchorTile = null
            radiusPx = -1f
            cardKind = CardKind.PLAIN
            currentAdapter = null
            romScanning = null
            scanSource = "none"
            scanGraceUntilMs = 0L
            lastLoaderActive = null
            // 清掉动态高度 / 开关 / 内容区引用，避免残留到下一次浮层。
            cardLp = null
            cardExpandedH = 0
            cardCollapsedH = 0
            contentHostRef = null
            stateTextRef = null
            switchRef = null
            toggleListener = null
            toggleState = null
            showing = false
        } finally {
            removing = false
        }
    }

    // ---- ROM 反射 / 资源小工具 ----

    /** 调 DetailAdapter 的 public 方法（按名字 + 参数个数匹配，容错不同 ROM 实现）。 */
    private fun callRom(target: Any, name: String, vararg args: Any?): Any? = runCatching {
        val m = target.javaClass.methods.firstOrNull {
            it.name == name && it.parameterTypes.size == args.size
        } ?: return@runCatching null
        m.isAccessible = true
        m.invoke(target, *args)
    }.getOrNull()

    private fun findField(clazz: Class<*>, name: String): Field? {
        var c: Class<*>? = clazz
        while (c != null && c != Any::class.java) {
            val k = c
            val f = runCatching {
                val fld = k.getDeclaredField(name)
                fld.isAccessible = true
                fld
            }.getOrNull()
            if (f != null) return f
            c = k.superclass
        }
        return null
    }

    /** 按名字从 ROM 资源取文案（跟随系统语言），规避模块资源 id 在 SystemUI 进程错位。 */
    private fun romString(ctx: Context, name: String): CharSequence? = runCatching {
        val id = ctx.resources.getIdentifier(name, "string", ROM_PKG)
        if (id != 0) ctx.resources.getText(id) else null
    }.getOrNull()

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /**
     * 实时屏幕尺寸下的详细菜单卡片宽高：宽 min(屏宽 0.9, 440dp)、
     * 高 min(屏高 0.88, 800dp)，Gravity.CENTER 居中。
     * 不读 SystemUI Resources#displayMetrics（本机 ROM 横竖屏切换后其缓存不刷新，
     * 见 SysUiConfigRefresh），改由 Display.getRealMetrics 取当前真实显示尺寸。
     */
    private fun cardSize(ctx: Context): Pair<Int, Int> {
        val dm = DisplayMetrics()
        runCatching {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.defaultDisplay?.getRealMetrics(dm)
        }
        if (dm.widthPixels <= 0 || dm.heightPixels <= 0 || dm.density <= 0f) {
            dm.setTo(ctx.resources.displayMetrics)
        }
        val cardW = (dm.widthPixels * 0.9f).roundToInt()
            .coerceAtMost((440f * dm.density).roundToInt())
        val cardH = (dm.heightPixels * 0.88f).roundToInt()
            .coerceAtMost((800f * dm.density).roundToInt())
        return cardW to cardH
    }

    private fun dp(ctx: Context, v: Int): Int =
        (v * ctx.resources.displayMetrics.density).roundToInt()

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun cardBackground(ctx: Context, pal: QsColorEngine.QsPalette): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            // 直接取真实磁贴 mTileCornerRadius（ROM 已从
            // system:qs_tile_corner_radius 算好的 px），与 QS 磁贴圆角完全一致。
            cornerRadius = cornerRadiusPx(ctx)
            setColor(pal.tileInactive) // surfaceContainerHigh：与面板背景拉开层次
            // 设计要求展开卡片边缘不要高光 → 去掉主色描边，纯色圆角填充；卡片自身 elevation
            // 也已在 showCardNow 中移除（不再产生边缘阴影/发光）。
        }

    /**
     * 参考实现 加载条（`bluetooth_tile_dialog.xml` 反编译真值）。
     *
     * 宽 152dp / 高 4dp / 标题正下方居中 / 距标题 16dp，由外部 LinearLayout.LayoutParams
     * 指定。**常驻轨道背景永远绘制**；`setActive(true)` 时才叠加一段 primary 不确定滑动段
     * 并跑 ValueAnimator。`setActive(false)`（开关关闭）时只留背景轨道、长度不变、绝不
     * GONE —— 设计要求「开关关闭时也保持显示（只有背景），长度跟随 参考实现」。
     */
    private class Los24Loader(
        ctx: Context,
        private val segColor: Int,
        private val trackColor: Int,
    ) : View(ctx) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
        private val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = segColor }
        private var offset = 0f
        private var active = false
        private var anim: ValueAnimator? = null

        /** 只切动画段，不改 visibility：关闭态保留常驻背景轨道。 */
        fun setActive(on: Boolean) {
            if (active == on) return
            active = on
            if (on) {
                if (anim?.isRunning != true) {
                    anim = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 1100L
                        repeatCount = ValueAnimator.INFINITE
                        repeatMode = ValueAnimator.RESTART
                        addUpdateListener {
                            offset = it.animatedValue as Float
                            invalidate()
                        }
                        start()
                    }
                }
            } else {
                anim?.cancel()
                anim = null
                offset = 0f
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val r = h / 2f
            // 常驻轨道背景（关闭态也显示，设计要求「只有背景」）。
            canvas.drawRoundRect(0f, 0f, w, h, r, r, trackPaint)
            if (!active) return
            // 滑动段：从左侧屏幕外滑到右侧屏幕外，两端淡入淡出（参考实现 不确定进度观感）。
            val segW = w * 0.34f
            val x = -segW + (w + segW) * offset
            val a = sin(offset * Math.PI).toFloat().coerceIn(0f, 1f)
            segPaint.alpha = (a * 255f).roundToInt()
            canvas.drawRoundRect(x, 0f, x + segW, h, r, r, segPaint)
            segPaint.alpha = 255
        }

        fun stop() {
            anim?.cancel()
            anim = null
            active = false
            invalidate()
        }
    }
}

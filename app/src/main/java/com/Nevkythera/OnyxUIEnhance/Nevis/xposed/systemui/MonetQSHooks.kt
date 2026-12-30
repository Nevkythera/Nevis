package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.app.UiModeManager
import android.content.ContentResolver
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.provider.Settings
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.PorterDuff
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSStyleHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QsFrameCoalescer
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.ArrayDeque
import java.util.Collections
import java.util.WeakHashMap

/**
 * 莫奈取色优化（QS）：用**模块自己的取色引擎**重绘 QS 磁贴与文字，并在
 * 整个通知面板（通知中心 + QS）上叠加一层全屏 scrim 遮罩，替换 ROM 自带的全屏色块。
 *
 * ## 取色点（反编译 `ROM 源码` 确认）
 *
 * | 元素 | 取色点 | 原实现 |
 * |---|---|---|
 * | 磁贴背景 | `QSTileBaseView.getTileBackgroundColor(I)I` | `mColorActive`(=accent1_600) 经 `adjustAlpha(mColorActive, mActiveAlpha)` |
 * | 图标圆 | `QSTileBaseView.getCircleColor(I)I` | 同上，直接返回 `mColorActive`/`mColorDisabled` |
 * | 磁贴文字 | `QSTileView.mColorLabelActive/Default/Unavailable` | `qs_tile_on_active` / `qs_tile_on_inactive` / `qs_tile_on_inactive_variant` |
 *
 * 磁贴激活态背景/图标圆统一走 `primary`；未激活态用与亮度条/音量条同款的
 * 50% 淡染色莫奈色 `tileInactive`（不再交回 ROM 中性色）。
 * 磁贴文字按状态取色：激活 = onPrimary（深色模式下为暗色、浅色模式下为亮色），
 * 未激活 = onSurface（深色模式下为亮色、浅色模式下为暗色）；次级标识（如 WiFi 的 5GHz）一并覆盖。
 *
 * QS footer（编辑 / 设置 / 动作区 / 背景指示区四个容器）自 217 起严格跟随**未激活磁贴背景**：
 * 基色取 ROM 资源 `qs_tile_bg_inactive`，不透明度取 ROM 系统设置 `qs_tile_inactive_alpha`，
 * 与磁贴 `getTileBackgroundColor(1)` 的 `adjustAlpha(...)` 结果一致（见 refreshFooters）。
 *
 * ## 背景遮罩：全屏 scrim 遮罩（替换 ROM 自带的全屏色块）
 *
 * 反编译实证：ROM 在 `NotificationShadeWindowView`(`super_notification_shade.xml`) 里用
 * `ScrimView#scrim_behind` 作为「整个界面的背景」——它叠在模糊层（window 级 blur /
 * `QsViewBlur` 作用于 `mQsFrame`）之上，是一块**全屏色块**。这正是「背景遮罩」的真正位置，
 * 而**不是** `QSContainerImpl.mBackground`（`quick_settings_background`，只覆盖 QS 面板自身）。
 *
 * 因此本模块的做法：
 * 1. 把 ROM 自带的 `scrim_behind` **整层置为不可见**（`installScrimBehindHide` hook
 *    `ScrimView.setViewAlpha`，对 `scrim_behind` 强制 alpha=0；仅改 `setTint(0)` 不够，
 *    因为可见色 = `blendARGB(wallpaperMain, tint, tintAlpha)` 仍会露出壁纸主色），
 *    让模糊层透出来，改由我们自己的 scrim 遮罩接管配色；
 * 2. 在 `NotificationPanelViewController.mQsFrame` 的父容器里插入一层全屏 `View`
 *    （`monet_scrim` / `monet_scrim_qs` / `monet_scrim_drag` 三个 hook 驱动其 alpha），
 *    背景色取本引擎的 `scrim` 角色（浅色接近纯白 / 深色接近纯黑，中性、不压暗），
 *    不透明度由 `qs_scrim_opacity` 配置（「NevisQS 面板」总开关开启时由
 *    `nevis_qs_scrim_opacity` / `nevis_qs_scrim_concentration` 接管），
 *    alpha 随**整个面板**展开比例淡入淡出
 *    （`getExpandedFraction()`，来自 `PanelViewController` 基类），因此**既覆盖通知中心、
 *    也覆盖 QS**（0.1.30 误把遮罩定位到 QS 面板自身背景，本次已退回）。
 *
 * ## 253：与 LockScreenHooks 的 scrim_behind 冲突（AOD 遮罩不显示的真因）
 *
 * 上面第 1 步的「强制 alpha=0」和 [refreshScrim] 的「每帧兜底压 0」原本只有
 * `isKeyguardNow()` 一个豁免，且 [install] 无条件安装这两个钩子、**不看任何开关**。
 * 但 `LockScreenHooks` 的锁屏壁纸遮罩（含 AOD）最终也必须落到同一个
 * `ScrimView.setViewAlpha(F)` 上，反射调用同样经过本文件的 hook ⇒ 被改成 0f。
 *
 * 场景「屏幕超时息屏、设备**没有锁定**」时 NPC.mBarState != 1，锁屏豁免不成立，
 * 于是 250 / 252 在 LockScreenHooks 里改上游字段、改动画终点、加后置兜底全被截断
 * —— 这不是落点层级问题，而是**本模块内两个 hook 互相打架**。已锁定（KEYGUARD）
 * 时豁免生效，所以只有「未锁定息屏」这个场景坏，与实测完全吻合。
 *
 * 修复：屏幕非交互（Dozing / Asleep，`PowerManager.isInteractive == false`）时
 * 本文件完全不接管 `scrim_behind`，两处压 0 都跳过。理由：莫奈全屏 scrim 只服务于
 * 「下拉 QS 面板」，屏幕已灭时面板不可能展开，压 0 没有任何收益。详见
 * [isDisplayInteractive]。
 */
object MonetQSHooks {

    private const val TAG = "Nevis"

    private const val CLS_TILE_BASE = "com.android.systemui.qs.tileimpl.QSTileBaseView"
    private const val CLS_TILE_VIEW = "com.android.systemui.qs.tileimpl.QSTileView"
    /** 主图标容器（FrameLayout，内含真正承载图标的 ImageView）：其子树内的 ImageView 一律跳过，避免把主图标当成辅助图标重染。 */
    private const val CLS_QS_ICON_VIEW = "com.android.systemui.qs.tileimpl.QSIconViewImpl"
    /** 信号磁贴图标视图（Wifi/Cellular 共用）：其上直接挂了 mIn/mOut 数据上传/下载箭头 ImageView。 */
    private const val CLS_SIGNAL_TILE_VIEW = "com.android.systemui.qs.SignalTileView"
    private const val CLS_QS_TILE_STATE = "com.android.systemui.plugins.qs.QSTile\$State"
    private const val CLS_NPC = "com.android.systemui.statusbar.phone.NotificationPanelViewController"
    private const val CLS_SCRIM_VIEW = "com.android.systemui.statusbar.ScrimView"

    private const val CLS_KEYGUARD_STATE = "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl"

    private const val PREFS = NevisConfig.PREFS_NAME
    private const val KEY_MASTER = NevisConfig.KEY_MASTER_SWITCH
    private const val KEY_OPTIMIZE = NevisConfig.KEY_MONET_QS_OPTIMIZE
    private const val KEY_M3E_BRIGHTNESS = NevisConfig.KEY_MONET_M3E_BRIGHTNESS
    private const val KEY_SEED_SOURCE = NevisConfig.KEY_SEED_SOURCE
    private const val KEY_CUSTOM_SEED = NevisConfig.KEY_CUSTOM_SEED
    private const val DEF_MASTER = true

    /** 状态：一次构建好的调色板（避免每个磁贴重复算）。 */
    @Volatile private var palette: QsColorEngine.QsPalette? = null
    @Volatile private var paletteDark: Boolean = false
    @Volatile private var paletteSeed: Int = 0

    /** 非锁屏全屏 scrim 遮罩：以 NPC 实例为键，缓存我们插入 mQsFrame 父容器的 View（覆盖通知中心 + QS）。 */
    private val scrims = java.util.WeakHashMap<Any, View>()

    /**
     * 锁屏 QS scrim 遮罩：以 NPC 实例为键，缓存我们插入 **mQsFrame 内部**的 View。
     * 与 [scrims] 分离：锁屏 scrim 只覆盖「锁屏下拉的 QS 面板」（mQsFrame 区域），
     * 不覆盖密码输入界面（bouncer 是 mQsFrame 之外的独立视图），因此绝不会染到锁屏密码背景。
     * 其 alpha 随锁屏 QS 的模糊展开比例增长（由 updateQsExpansion 驱动），从「模糊开始渲染」起淡入。
     */
    private val lockScrims = java.util.WeakHashMap<Any, View>()

    @Volatile private var scrimBehindId: Int = 0

    /**
     * ROM `ScrimController.attachViews` 钩子按字段捕获的 `scrim_behind` 实例。
     * 按**对象身份**匹配远比 id 猜测可靠——id 解析失败 / ROM 改名会让
     * 「id 匹配 + setViewAlpha 拦截」整条链路静默失效。
     */
    @Volatile private var romScrimBehindView: View? = null
    /** 缓存的 ScrimView.setViewAlpha 句柄（每帧兜底压 0 用，避免反复反射查找）。 */
    @Volatile private var behindSetAlphaM: Method? = null

    /** 兜底压 0 ROM scrim_behind 时的重入守卫（该调用会再次进入自身钩子）。 */
    @Volatile private var forcingBehindAlpha = false

    /** `QSTileBaseView.mColorDisabled`（禁用色，带降透明度）：不可用磁贴图标即用此色，
     *  文本对齐该色即可让透明度与图标一致。字段声明在 QSTileBaseView，QSTileView 继承之。 */
    private var fTileDisabled: Field? = null

    /** `QSTileBaseView.mInactiveAlpha`：未激活磁贴背景的真实不透明度。
     *  ROM 反编译实证：`Settings.System.getIntForUser(cr, "qs_tile_inactive_alpha", 35, -2)/100f`，
     *  并由 TunerService 监听 `system:qs_tile_inactive_alpha`，在 `updateQsTileSettings()`
     *  里直接刷新 `mTileShape`（**不走** `handleStateChanged`）。
     *  ★ 217：此字段仅作**兜底**。主路径直接读 ROM 系统设置（见 systemTileInactiveAlpha），
     *    因为 Tuner 改设置那次变化本 hook 抓不到，靠缓存会「不跟随系统设置」。 */
    private var fInactiveAlpha: Field? = null
    /** 最近一次从真实磁贴抓到的未激活不透明度（0..1），仅作设置读取失败时的兜底。 */
    @Volatile private var inactiveAlpha = 0.35f
    /** ★ 216：footer **四个容器** View 引用（编辑 / 设置 / 动作区 / 背景指示区），
     *  随面板刷新实时跟色 + 跟透明度。不放进 WeakHashMap / 不在热重载时清空——
     *  onFinishInflate 不会在重载后重跑，但 View 仍在界面里，
     *  靠 refreshFooters（配合 footerApplied 复位）在面板刷新时续上。 */
    private val footerViews = java.util.concurrent.CopyOnWriteArrayList<View>()

    /**
     * 锁屏是否正在显示。由 `installKeyguardState` 通过 `KeyguardStateControllerImpl.isShowing()`
     * 实时维护。scrim 的所有改动（隐藏 ROM 全屏色块 / 显示我们的 scrim）都只在**非锁屏**
     * 时生效，锁屏下完全交还 ROM，避免破坏锁屏密码输入遮罩、也不在锁屏强制显示 scrim。
     */
    @Volatile private var keyguardShowing: Boolean = false

    /** 模块引用：供跨作用域的夜间切换刷新回调使用。 */
    @Volatile private var mod: YukiModule? = null
    /**
     * 最近一次挂载的 NPC 实例：供 `scrim_behind` 钩子在 ROM 更新不透明度时反查并
     * 刷新我们的 scrim（scrim_behind 与 NPC 不在同一对象上，靠此桥接）。
     */
    @Volatile private var lastNpc: Any? = null

    /**
     * 全屏 scrim 刷新所需的反射句柄，从 [installScrim] 提升到对象级，
     * 供「夜间模式切换」时对所有已挂载面板做全量重刷（自定义 View 不走 ROM 重主题）。
     */
    private var fQsFrame: Field? = null
    private var fKeyguard: Field? = null
    /** 整体面板展开比例（0 收起 → 1 全展开），来自 PanelViewController 基类。用于非锁屏全屏 scrim。 */
    private var mFrac: Method? = null
    /**
     * 锁屏 QS 专属展开比例 `getQsExpansionFraction()`（0 收起 → 1 全展开），来自 NPC 自身。
     * ★ 锁屏下拉 QS 时，ROM 正是用这个方法驱动 mQsFrame 的模糊半径平滑渐变（见 updateQsExpansion
     *   第 15794 行 getQsExpansionFraction → lerp 模糊半径）。锁屏 scrim 必须复用同一比例，
     *   否则用 mFrac（整体 shade 比例 getExpandedFraction）在锁屏下拉时不是平滑的，会「一露头就硬切」。
     */
    private var qsFrac: Method? = null
    /** NPC.mBarState：==1（KEYGUARD）表示锁屏。用于区分锁屏 / 非锁屏 scrim 渲染分支。 */
    private var fBarState: Field? = null

    // ★ 进度采集缓存（对齐「背景下沉」ShadeAppSinkSystemUIHooks 的采集-消费链路）★★
    // 原实现每次绘制都现场反射 mFrac/qsFrac，且 `as? Float` 只认 Float 装箱、失败即 0，
    // 初始/个别帧拿不到值就不透明度突变到 0。改为：hook 回调里读一次写入缓存（Number 兼容
    // + clamp + seen 标志），消费侧只读缓存；读失败时保持上次值，绝不写 0。
    /** 整体面板展开进度缓存（getExpandedFraction），用于非锁屏全屏 scrim。 */
    @Volatile private var shadeFracSample = 0f
    @Volatile private var shadeFracSeen = false
    /** 锁屏 QS 展开进度缓存（getQsExpansionFraction），用于锁屏 QS scrim。 */
    @Volatile private var qsFracSample = 0f
    @Volatile private var qsFracSeen = false

    /** 主线程 Handler：夜间切换回调可能来自任意线程（getConfiguration 钩子内），视图操作统一抛主线程。 */
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * 已挂载的 QSPanel / QuickQSPanel 实例（弱引用）：供「接管所有 QS 控件」直接遍历，
     * 不再依赖 NPC 是否曾被展开（之前 forceRefreshQs 依赖 lastNpc，面板未展开时 lastNpc 为 null
     * 直接 return，导致接管「完全没执行」——正是 0.1.58 接管失败的根因）。
     */
    private val qsPanels = java.util.WeakHashMap<View, Boolean>()

    /** SystemUI 进程上下文（用于取色 / 系统服务），从首个可见的 SystemUI View 取得并缓存。 */
    @Volatile private var runtimeCtx: Context? = null
    /** 缓存的 UiModeManager：可靠深色检测源（不读易过期的 SystemUI context config）。 */
    @Volatile private var umInst: UiModeManager? = null

    // ---- 每帧热路径缓存（QS 拖拽逐帧刷新的性能优化）----
    // 拖拽展开时 setExpandedHeightInternal 每帧都触发 refreshAll，此前每帧要执行
    // 6+ 次远程偏好读取 + 2 次 resources.getIdentifier（AssetManager JNI 查询），
    // 是拖拽卡顿的主因之一。SystemUI 侧配置受「重启作用域」门控（进程内不会中途变化），
    // 热重载会重建本实例（缓存随之清空），这里统一带 1s TTL 缓存：60fps 下读取频率
    // 从每秒 360+ 次降到每键每秒 1 次，且不会错过真实变更。
    private val intPrefCache = HashMap<String, Pair<Long, Int>>()
    private val boolPrefCache = HashMap<String, Pair<Long, Boolean>>()
    private val PREF_TTL_MS = 1000L

    // ---- 逐帧合并与系统态缓存（下拉/收起卡顿与日志噪声的根因修复）----
    // 三个逐帧 hook（setExpandedHeightInternal / updateQsExpansion / ScrimView.setViewAlpha）
    // 会在同一帧重复进入 scrim 刷新，此前每帧最多跑 3 遍完整取色 + 反射 + 系统服务查询。
    // 统一收口到 QsFrameCoalescer：与 QSStyleHooks / ShadeAppSink 等共用同一帧回调，
    // 每帧唯一一次，FrameCallback 在 performTraversals 前执行，视觉零延迟。
    private fun scheduleRefresh(module: YukiModule, npc: Any?) {
        if (npc == null) return
        lastNpc = npc
        QsFrameCoalescer.post("monet_scrim_refresh") {
            runCatching { refreshAll(module, npc) }.onFailure { logScrimFail(module, it) }
        }
    }

    /** 逐帧失败日志去重：WARN 恒输出，不节流会每帧刷满 LSPosed 日志并拖慢主线程。 */
    @Volatile private var lastScrimFailMs = 0L
    private fun logScrimFail(module: YukiModule, err: Throwable) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastScrimFailMs < 1000L) return
        lastScrimFailMs = now
        HookLog.w(module, TAG, "event=monet_scrim result=fail err=$err")
    }

    /** 亮屏态缓存：PowerManager.isInteractive 是 Binder 查询，逐帧调用开销显著。 */
    @Volatile private var interactiveCache = true
    @Volatile private var interactiveCheckMs = 0L
    private const val INTERACTIVE_TTL_MS = 400L

    /** 深浅色缓存：UiModeManager.nightMode 逐帧查询同样是无谓开销。 */
    @Volatile private var darkCache = false
    @Volatile private var darkCheckMs = 0L
    private const val DARK_TTL_MS = 500L

    private fun cachedInt(module: YukiModule, key: String, def: Int): Int {
        val now = SystemClock.uptimeMillis()
        intPrefCache[key]?.let { (t, v) -> if (now - t < PREF_TTL_MS) return v }
        val v = runCatching {
            module.getRemotePreferences(PREFS).getInt(key, def)
        }.getOrDefault(def)
        intPrefCache[key] = now to v
        return v
    }

    private fun cachedBool(module: YukiModule, key: String, def: Boolean): Boolean {
        val now = SystemClock.uptimeMillis()
        boolPrefCache[key]?.let { (t, v) -> if (now - t < PREF_TTL_MS) return v }
        val v = runCatching {
            module.getRemotePreferences(PREFS).getBoolean(key, def)
        }.getOrDefault(def)
        boolPrefCache[key] = now to v
        return v
    }

    private fun enabled(module: YukiModule): Boolean =
        cachedBool(module, KEY_MASTER, DEF_MASTER) && cachedBool(module, KEY_OPTIMIZE, false) &&
            // 自绘 QS 样式面板接管时互斥关闭原生 QS 重绘 Hook，避免双层重绘拖慢 Android 11。
            !QSStyleHooks.isActive(module)

    /**
     * 全屏/锁屏 scrim 的门控：总开关 +（「莫奈取色优化」开 **或** 「NevisQS 面板」开）。
     * 启用自绘 QS 面板即自动启用本引擎的全屏 scrim，不受「莫奈取色优化」开关控制；
     * [enabled] 的原生重绘互斥只影响原生 QS 磁贴重绘，不影响 scrim。
     */
    private fun scrimGate(module: YukiModule): Boolean =
        cachedBool(module, KEY_MASTER, DEF_MASTER) &&
            (cachedBool(module, KEY_OPTIMIZE, false) || QSStyleHooks.isActive(module))

    /** 供自绘 QS 样式层取用的同源调色板（与 scrim 完全同一取色结果）。 */
    internal fun paletteForScrim(module: YukiModule, ctx: Context?): QsColorEngine.QsPalette? =
        paletteForGate(module, isDark(ctx), ctx) { scrimGate(module) }

    /**
     * 供液态玻璃采样层叠加的同源莫奈 scrim（全展开目标色，alpha=配置不透明度）。
     * 与 [refreshScrim] 完全同色同源，但不乘展开进度 frac，保证展开起点抓的帧
     * 在整段展开动画里色调稳定。
     */
    internal fun liquidGlassScrimColor(module: YukiModule, ctx: Context): Int {
        val pal = paletteForScrim(module, ctx) ?: return 0
        val op = (scrimOpacity(module) / 100f).coerceIn(0f, 1f)
        if (op <= 0f) return 0
        val conc = (scrimConcentration(module) / 100f).coerceIn(0f, 1f)
        val neutral = if (isDark(ctx)) Color.BLACK else Color.WHITE
        val rgb = blendArgb(neutral, pal.scrim, conc)
        return Color.argb((op * 255f).toInt().coerceIn(0, 255), Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }

    /**
     * 采样遮罩层独立配色：与 [liquidGlassScrimColor] 同源莫奈 scrim，但使用玻璃自己的
     * 不透明度 / 染色浓度 / 深浅色色调（0=跟随系统，1=深色，2=亮色），不与全屏 scrim 耦合。
     */
    internal fun glassCaptureScrimColor(
        module: YukiModule,
        ctx: Context,
        opacity: Int,
        concentration: Int,
        tone: Int,
    ): Int {
        val pal = paletteForScrim(module, ctx) ?: return 0
        val op = (opacity / 100f).coerceIn(0f, 1f)
        if (op <= 0f) return 0
        val conc = (concentration / 100f).coerceIn(0f, 1f)
        val dark = when (tone) {
            NevisConfig.QS_GLASS_SCRIM_TONE_DARK -> true
            NevisConfig.QS_GLASS_SCRIM_TONE_LIGHT -> false
            else -> isDark(ctx)
        }
        val neutral = if (dark) Color.BLACK else Color.WHITE
        val rgb = blendArgb(neutral, pal.scrim, conc)
        return Color.argb((op * 255f).toInt().coerceIn(0, 255), Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }

    // accent 色解析缓存：getIdentifier 结果（id 稳定，永久缓存）+ 色值（2s TTL，
    // 兜住「不重启进程就换壁纸 / 切主题」的罕见场景）。
    @Volatile private var accentColorId = 0
    @Volatile private var lastAccentColor = 0
    @Volatile private var lastAccentResolveMs = 0L
    private const val ACCENT_TTL_MS = 2000L

    /** 当前种子的 ARGB（自定义源用 custom_seed；其它源取 ROM 已生效的 accent1_600 反推）。 */
    private fun resolveSeed(module: YukiModule, ctx: Context?): Int {
        val source = cachedInt(module, KEY_SEED_SOURCE, NevisConfig.SEED_SOURCE_ROM)
        if (source == NevisConfig.SEED_SOURCE_CUSTOM) {
            val c = cachedInt(module, KEY_CUSTOM_SEED, 0)
            if (c != 0) return c
        }
        // 非自定义：跟随 ROM 当前实际生效的动态色（说明 ROM 的 Monet 已跑过一轮）。
        if (ctx != null) {
            runCatching {
                var id = accentColorId
                if (id == 0) {
                    id = ctx.resources.getIdentifier(
                        "system_accent1_600", "color", "android"
                    )
                    accentColorId = id
                }
                if (id != 0) {
                    val now = SystemClock.uptimeMillis()
                    var c = lastAccentColor
                    if (c == 0 || now - lastAccentResolveMs >= ACCENT_TTL_MS) {
                        c = ctx.getColor(id)
                        lastAccentColor = c
                        lastAccentResolveMs = now
                    }
                    return c
                }
            }
        }
        return NevisConfig.DEFAULT_SEED
    }

    /** 取（必要时重建）调色板，按传入门控决定是否放行（QS 用 [enabled]）。 */
    private fun paletteForGate(
        module: YukiModule,
        dark: Boolean,
        ctx: Context?,
        gate: () -> Boolean,
    ): QsColorEngine.QsPalette? {
        if (!gate()) return null
        val seed = resolveSeed(module, ctx)
        val cached = palette
        if (cached != null && paletteDark == dark && paletteSeed == seed) return cached
        val built = runCatching { QsColorEngine.build(seed, dark) }.getOrNull() ?: return null
        palette = built
        paletteDark = dark
        paletteSeed = seed
        HookLog.i(module, TAG,
            "event=monet_palette result=ok seed=0x%08x dark=%s".format(seed, dark))
        return built
    }

    /** QS 磁贴 / scrim 取色（受 QS 莫奈优化总开关门控）。 */
    private fun paletteFor(module: YukiModule, dark: Boolean, ctx: Context?): QsColorEngine.QsPalette? =
        paletteForGate(module, dark, ctx) { enabled(module) }

    /** 用 Context 判断当前是否深色主题（兼容旧调用点）。 */
    private fun isDark(ctx: Context?): Boolean = realIsDark()

    /** 供液态玻璃判定高光/边缘光的明暗极性。 */
    internal fun isDarkTheme(): Boolean = realIsDark()

    /**
     * 可靠深色检测：不读 SystemUI 那一份「重启后易过期」的 context config，而是
     * 优先取 UiModeManager 的确定值（手动切换深色即此路径，权威），AUTO/CUSTOM 回落到
     * 框架级 Resources.getSystem() 的实时 uiMode（系统级 config 永远正确）。这样无论 ROM 的
     * 配置缓存多破，我们模块自管的 QS 控件 / scrim / 通知卡片都能拿到正确的深色态重新取色。
     */
    private fun realIsDark(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - darkCheckMs < DARK_TTL_MS) return darkCache
        darkCheckMs = now
        val ctx = runtimeCtx ?: reflectSysCtx()
        if (umInst == null && ctx != null) {
            umInst = ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        }
        darkCache = when (umInst?.nightMode) {
            UiModeManager.MODE_NIGHT_YES -> true
            UiModeManager.MODE_NIGHT_NO -> false
            else -> (Resources.getSystem().configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        return darkCache
    }

    /** 反射 SystemUI 进程的 system context（结果缓存复用）。 */
    @Volatile private var sysCtxM: Context? = null
    private fun reflectSysCtx(): Context? {
        sysCtxM?.let { return it }
        val c = runCatching {
            val at = Class.forName("android.app.ActivityThread")
                .getMethod("currentActivityThread").invoke(null)
            at.javaClass.getMethod("getSystemContext").invoke(at) as? Context
        }.getOrNull()
        if (c != null) sysCtxM = c
        return c
    }

    // ==================================================================
    // 1. 磁贴背景 / 图标圆：hook QSTileBaseView 的两个取色方法
    // ==================================================================

    private fun installTileColors(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_TILE_BASE) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=base_not_found")
            return
        }
        installTileBgHook(module, cls)
        // ---- getCircleColor(I)I：图标圆底色 ----
        // 只接管激活态；未激活交回 ROM。
        installIntColorHook(module, cls, "getCircleColor", "tile_circle") { self, state ->
            if (state != 2) return@installIntColorHook null
            val ctx = (self as View).context
            val pal = paletteFor(module, isDark(ctx), ctx) ?: return@installIntColorHook null
            pal.iconActive
        }
    }

    /**
     * `getTileBackgroundColor(I)I`：磁贴背景色。
     * - state == 2（激活）：用引擎 primary 作为**实心**色块，深色模式下也是清晰的彩色激活态
     *   （0.1.30 用 ROM 的 0.35 alpha 复用会把浅色 primary 压成深色调，已修正）。
     * - state == 0（不可开关 / 禁用）：复用未激活态（state == 1）的取色结果，使两者配色完全一致
     *   （ROM 原实现里不可用态 alpha 仅 0.12，明显比未激活的 0.35 淡，观感不一致，设计要求统一）。
     * - state == 1（未激活）：与自绘「色块」磁贴 / 亮度条 / 音量条同款 50% 淡染色莫奈色
     *   [QsColorEngine.QsPalette.tileInactive]；取色不可用时交回 ROM。
     */
    private fun installTileBgHook(module: YukiModule, cls: Class<*>) {
        val m = findIntMethodDeep(cls, "getTileBackgroundColor") ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=method_not_found m=getTileBackgroundColor cls=${cls.simpleName}")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("monet_tile_bg")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val state = (chain.args.getOrNull(0) as? Int) ?: 0
                if (state == 2 || state == 1) {
                    val self = chain.thisObject as? View
                    val ctx = self?.context
                    val pal = paletteFor(module, isDark(ctx), ctx)
                    if (pal != null) {
                        return@intercept if (state == 2) pal.tileActive else pal.tileInactive
                    }
                    return@intercept chain.proceed()
                }
                if (state == 0) {
                    // 不可开关态 → 强制走未激活态取色，与未激活完全一致。
                    return@intercept chain.proceed(arrayOf<Any?>(1))
                }
                chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=monet_install result=ok id=monet_tile_bg target=${cls.name}#getTileBackgroundColor")
    }

    /**
     * hook 形如 `int m(int state)` 的私有方法：命中开关时返回自定义色，
     * 否则交回 `chain.proceed()` 走原逻辑。
     */
    private fun installIntColorHook(
        module: YukiModule,
        cls: Class<*>,
        methodName: String,
        id: String,
        pick: (Any, Int) -> Int?,
    ) {
        val m = findIntMethodDeep(cls, methodName) ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=method_not_found m=$methodName cls=${cls.simpleName}")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("monet_$id")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val state = (chain.args.getOrNull(0) as? Int) ?: 0
                val c = runCatching { pick(chain.thisObject, state) }.getOrNull()
                if (c != null) c else chain.proceed()
            }
        HookLog.i(module, TAG,
            "event=monet_install result=ok id=monet_$id target=${cls.name}#$methodName")
    }

    /** 沿继承链找「单 int 参数」的方法（方法可能声明在父类）。 */
    private fun findIntMethodDeep(cls: Class<*>, name: String): java.lang.reflect.Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching {
                c.declaredMethods.firstOrNull {
                    it.name == name &&
                        it.parameterTypes.size == 1 &&
                        it.parameterTypes[0] == Int::class.javaPrimitiveType
                }
            }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }

    /** 沿继承链找字段（`getDeclaredField` 只看当前类，字段可能声明在父类）。 */
    private fun findFieldDeep(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching { c.getDeclaredField(name) }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }

    /** 沿继承链找方法（参数类型精确匹配，可变长），用于基类 `PanelViewController` 的方法。 */
    private fun findMethodDeep(cls: Class<*>, name: String, vararg params: Class<*>?): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching {
                c.declaredMethods.firstOrNull {
                    it.name == name &&
                        it.parameterTypes.size == params.size &&
                        it.parameterTypes.zip(params).all { (a, b) -> a == b }
                }
            }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }

    // ==================================================================
    // 2. 磁贴文字色：替换 QSTileView 的三个 ColorStateList 字段
    // ==================================================================

    private fun installLabelColors(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_TILE_VIEW) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=tileview_not_found")
            return
        }
        // 标题（mLabel）与附属标识（mSecondLine，如 WiFi 下方的「5GHz」）是两个独立 TextView。
        // 原生 handleStateChanged 里未激活态的次级标签固定用 qs_tile_on_inactive_variant
        // 资源色、不随我们的 ColorStateList 字段走，所以只替换字段会让「只有标题生效」。
        // 做法：hook 之后直接按状态给两个 TextView 设色，统一覆盖。
        val fLabel = findFieldDeep(cls, "mLabel")
        val fSecond = findFieldDeep(cls, "mSecondLine")
        if (fLabel == null) {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=label_field_not_found")
            return
        }
        fLabel.isAccessible = true
        fSecond?.isAccessible = true
        fTileDisabled = findFieldDeep(cls, "mColorDisabled")?.also { it.isAccessible = true }
        // ★ 217：此字段仅作 footer 不透明度的**兜底**（主源直接读 ROM 系统设置，
        //   见 systemTileInactiveAlpha）；Tuner 改设置时 ROM 不走本方法，故不能只靠它。
        fInactiveAlpha = findFieldDeep(cls, "mInactiveAlpha")?.also { it.isAccessible = true }

        // 该方法是 `protected void handleStateChanged(QSTile$State)`，带一个参数，
        // 不能按无参查找（否则静默 skip，文字色不会生效）。
        val m = runCatching {
            cls.declaredMethods.firstOrNull {
                it.name == "handleStateChanged" && it.parameterTypes.size == 1
            }
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=handleStateChanged_not_found")
            return
        }
        module.hook(m)
            .setId("monet_label")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                runCatching {
                    val self = chain.thisObject as View
                    val pal = paletteFor(module, isDark(self.context), self.context)
                        ?: return@runCatching
                    // 取磁贴状态：0=禁用 / 1=未激活 / 2=激活
                    val st = chain.args.firstOrNull() ?: return@runCatching
                    val state = runCatching {
                        st.javaClass.getField("state").getInt(st)
                    }.getOrDefault(-1)
                    val color = when (state) {
                        2 -> pal.labelActive
                        1 -> pal.labelInactive
                        0 -> {
                            // 不可开关态：文本色直接复用图标的「禁用色」(mColorDisabled，
                            // 带降透明度)，使文本透明度与图标保持一致（图标在该态即此色）。
                            fTileDisabled?.get(self) as? Int ?: pal.labelInactive
                        }
                        else -> pal.labelInactive
                    }
                    (fLabel.get(self) as? android.widget.TextView)?.setTextColor(color)
                    (fSecond?.get(self) as? android.widget.TextView)?.setTextColor(color)
                    // 兜底值：缓存真实磁贴的未激活不透明度，变了顺手重刷 footer。
                    val ia = fInactiveAlpha?.getFloat(self) ?: 0.35f
                    if (ia != inactiveAlpha) {
                        inactiveAlpha = ia
                        runCatching { refreshFooters(module) }
                    }
                }.onFailure {
                    HookLog.w(module, TAG, "event=monet_label result=fail err=$it")
                }
                null
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_label")
    }

    // ==================================================================
    // 0. 锁屏状态追踪：scrim 的全部改动只在「非锁屏」时生效
    // ==================================================================

    /**
     * 实时维护 [keyguardShowing]：hook `KeyguardStateControllerImpl.isShowing()`，
     * 把返回值缓存到全局标记。该接口在锁屏状态变化时会被系统频繁调用，标记始终保持最新。
     * 锁屏（含密码/图案 bouncer）下我们**不**触碰 ROM 的 scrim_behind，也不显示自己的 scrim，
     * 完全交还 ROM，避免破坏锁屏输入遮罩、也不在锁屏强制显示 scrim。
     */
    private fun installKeyguardState(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_KEYGUARD_STATE) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=keyguardstate_not_found")
            return
        }
        val m = runCatching { cls.getDeclaredMethod("isShowing") }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=isShowing_not_found")
            return
        }
        module.hook(m)
            .setId("monet_keyguard")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val showing = chain.proceed() as? Boolean ?: false
                keyguardShowing = showing
                showing
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_keyguard")
    }

    // ==================================================================
    // 3. 全屏背景遮罩
    //    (a) 隐藏 ROM 自带的 scrim_behind 全屏色块（blur 之上的那层全屏 tint）
    //    (b) 插入我们自己的全屏 scrim 遮罩（覆盖通知中心 + QS）
    //    以上两条只针对「非锁屏」：锁屏下完全交还 ROM。
    // ==================================================================

    /**
     * 捕获 ROM `ScrimController.attachViews` 注入的 scrim 实例（按 `mScrimBehind`
     * 字段读取，对象身份匹配），供 [refreshScrim] 兜底压 0 与
     * [installScrimBehindHide] 的身份匹配兜底。
     */
    private fun installScrimCapture(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching {
            cl.loadClass("com.android.systemui.statusbar.phone.ScrimController")
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=scrimctrl_not_found")
            return
        }
        val scrimCls = runCatching { cl.loadClass(CLS_SCRIM_VIEW) }.getOrNull() ?: return
        val attach = runCatching {
            cls.getDeclaredMethod("attachViews", scrimCls, scrimCls, scrimCls)
        }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=attachViews_not_found")
            return
        }
        val fBehind = findFieldDeep(cls, "mScrimBehind")?.also { it.isAccessible = true }
        attach.isAccessible = true
        module.hook(attach)
            .setId("monet_scrim_capture")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                runCatching {
                    romScrimBehindView = fBehind?.get(chain.thisObject) as? View
                }
                null
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_scrim_capture")
    }

    /**
     * (a) ROM 自带的「覆盖在模糊层之上的全屏色块」就是 `ScrimView#scrim_behind`。
     * 反编译实证：其可见色 = `blendARGB(wallpaperMain, tint, tintAlpha)`（见
     * `ScrimView.updateColorWithTint`），单靠改 `setTint` 把 tint 置 0 仍会露出壁纸主色，
     * 必须让整层不可见。这里 hook `setViewAlpha(float)`，对 scrim_behind 强制 alpha=0，
     * 让模糊层透出，改由我们自己的 scrim 遮罩接管配色；scrim_in_front 等其它层不受影响。
     */
    private fun installScrimBehindHide(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_SCRIM_VIEW) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=scrimview_not_found")
            return
        }
        val m = runCatching { cls.getDeclaredMethod("setViewAlpha", Float::class.javaPrimitiveType) }.getOrNull()
            ?: run {
                HookLog.w(module, TAG, "event=monet_install result=skip reason=setViewAlpha_not_found")
                return
            }
        module.hook(m)
            .setId("monet_scrim_hide")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val view = chain.thisObject as? View
                if (view != null) {
                    if (scrimBehindId == 0) {
                        scrimBehindId = view.resources.getIdentifier(
                            "scrim_behind", "id", "com.android.systemui"
                        )
                    }
                    val behindMatch = (scrimBehindId != 0 && view.id == scrimBehindId) ||
                        (romScrimBehindView != null && view === romScrimBehindView)
                    if (behindMatch) {
                        // ★ 253：屏幕非交互（息屏 / AOD / dozing）时完全交还 ROM 与
                        //   LockScreenHooks 的锁屏壁纸遮罩：既不压 0，也不刷新
                        //   我们自己的 shade scrim。根因与取舍见 [isDisplayInteractive]。
                        //   这一条必须放在 isKeyguardNow() 之前 ——「息屏未锁定」时
                        //   mBarState != 1，锁屏豁免不成立，正是被压 0 的场景。
                        if (!isDisplayInteractive(view.context)) {
                            return@intercept chain.proceed()
                        }
                        // 重入守卫：refreshScrim 的兜底压 0 也会调 setViewAlpha，别再递归刷新。
                        if (forcingBehindAlpha) return@intercept chain.proceed()
                        // ★ 锁屏下完全交还 ROM 的 scrim_behind：它就是「锁屏背景遮罩」，
                        // 强制 alpha=0 会把锁屏密码输入界面背景也弄透明（历史 bug）。
                        // 锁屏的 QS scrim 由 refreshLockScreenScrim 另走 mQsFrame 子层接管，不碰这里。
                        // 判定走 mBarState 优先（isKeyguardNow），避免 isShowing 缓存滞留误判。
                        if (isKeyguardNow()) return@intercept chain.proceed()
                        // 隐藏 ROM 全屏色块（blendARGB(wallpaperMain, tint, tintAlpha) 仍会露壁纸主色，
                        // 必须整层 alpha=0），改由我们的莫奈 scrim 接管配色，并立刻跟随 ROM 动画刷新。
                        // 合并到帧回调：本 hook 每帧被 ROM 调用，若在此同步刷新会与
                        // setExpandedHeightInternal / updateQsExpansion 同帧重复执行。
                        scheduleRefresh(module, lastNpc)
                        return@intercept chain.proceed(arrayOf<Any?>(0f))
                    }
                }
                chain.proceed()
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_scrim_hide")
    }

    /**
     * (b) 我们自己的全屏 scrim 遮罩。在 `mQsFrame` 的父容器里插入一层 MATCH_PARENT 的 View，
     * 背景取引擎 `scrim` 角色（浅色接近纯白 / 深色接近纯黑，中性、不压暗），alpha 随**整个面板**
     * 的展开比例（`getExpandedFraction()`，0 收起 → 1 全展开）淡入淡出——因此既覆盖通知中心，
     * 也覆盖 QS（ROM 自带的全屏色块已在 (a) 中隐藏）。展开比例来自 `PanelViewController` 基类
     * 的 `setExpandedHeight` / `getExpandedFraction`，通知中心与 QS 的任意展开都会触发刷新。
     */
    private fun installScrim(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_NPC) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=npc_not_found")
            return
        }
        fQsFrame = findFieldDeep(cls, "mQsFrame")?.also { it.isAccessible = true }
        // 锁屏状态：锁屏（含密码输入）下完全不显示我们的 scrim。
        fKeyguard = findFieldDeep(cls, "mKeyguardShowing")?.also { it.isAccessible = true }
        // 整体面板展开比例（0 收起 → 1 全展开），来自 PanelViewController 基类。用于非锁屏全屏 scrim。
        mFrac = findMethodDeep(cls, "getExpandedFraction")
        // 锁屏 QS 专属展开比例（用于锁屏 scrim 平滑跟随，避免硬切）。private 方法，需 setAccessible。
        qsFrac = runCatching { cls.getDeclaredMethod("getQsExpansionFraction") }
            .getOrNull()?.also { it.isAccessible = true }
        // mBarState：==1（KEYGUARD）即锁屏。用于锁屏 / 非锁屏 scrim 分流。
        fBarState = findFieldDeep(cls, "mBarState")?.also { it.isAccessible = true }
        // 统一刷新：非锁屏全屏 scrim（覆盖通知中心 + QS）+ 锁屏 QS scrim（mQsFrame 子层）+ 底部按钮。
        // 这套回调由 setExpandedHeight / updateQsExpansion / setQsExpansion 三处触发；
        // 其中 updateQsExpansion 正是 ROM 对锁屏 mQsFrame 应用模糊（mKeyguardQsBlur.apply）的同名方法，
        // 故锁屏 QS 的「模糊开始渲染」点也驱动我们的锁屏 scrim 淡入。
        val refresh = { self: Any -> scheduleRefresh(module, self) }

        // 钩子 1：**逐帧唯一漏斗** `PanelViewController.setExpandedHeightInternal(F)`。
        // 反编译实证：拖拽（PanelViewController$TouchHandler）与 fling 收起动画
        // （PanelViewController$3 的 ValueAnimator 回调）都**直调 setExpandedHeightInternal**，
        // 而 `setExpandedHeight` 只是普通入口、且收起动画根本不经过它——这正是先前版本
        // 「收起过程中遮罩纹丝不动、完全收起后才硬切消失」的根因。hook 它一处即覆盖
        // 拖拽 + 惯性收起 + 展开全部逐帧路径。
        // ★ 不再额外 hook setExpandedHeight / setQsExpansion：那两个也会在同帧触发，
        //   造成一次刷新变两三次（QS 拖拽卡顿的元凶之一）。
        val pvc = runCatching {
            cl.loadClass("com.android.systemui.statusbar.phone.PanelViewController")
        }.getOrNull()
        val mSetH = pvc?.let {
            findMethodDeep(it, "setExpandedHeightInternal", Float::class.javaPrimitiveType)
        }
        if (mSetH != null) {
            module.hook(mSetH)
                .setId("monet_scrim")
                .setPriority(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    if (chain.thisObject.javaClass.name == CLS_NPC) refresh(chain.thisObject)
                    null
                }
        } else {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=setExpandedHeightInternal_not_found")
        }

        // 钩子 2：QS 状态切换时的展开刷新（锁屏 QS 下拉的逐帧驱动走这里）。
        val mUpdate = runCatching { cls.getDeclaredMethod("updateQsExpansion") }.getOrNull()
        if (mUpdate != null) {
            module.hook(mUpdate)
                .setId("monet_scrim_qs")
                .setPriority(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    chain.proceed()
                    if (chain.thisObject.javaClass.name == CLS_NPC) refresh(chain.thisObject)
                    null
                }
        }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_scrim")
    }

    /**
     * 是否处于锁屏（KEYGUARD）。锁屏走 [refreshLockScreenScrim]，非锁屏走 [refreshScrim]，互斥。
     *
     * ★ 以 NPC 自身的 `mBarState` 为准（ROM 每次状态切换都会写入，不会滞留旧值）；
     *   字段不可用时才回落 `keyguardShowing`（isShowing 钩子缓存）。旧的「缓存优先」
     *   顺序在缓存滞留 true 时会把整个非锁屏分支误判成锁屏——遮罩固定不动/失效的根因。
     */
    private fun isKeyguard(npc: Any?): Boolean {
        val bar = runCatching { fBarState?.getInt(npc) }.getOrNull()
        if (bar != null) return bar == 1
        return keyguardShowing
    }

    /** 无 NPC 上下文时的锁屏判定：优先用最近挂载 NPC 的 mBarState。 */
    private fun isKeyguardNow(): Boolean {
        lastNpc?.let { return isKeyguard(it) }
        return keyguardShowing
    }

    /**
     * 253：屏幕是否处于可交互态（PowerManager.isInteractive，Awake / Dreaming 为 true，
     * Dozing / Asleep 为 false）。
     *
     * ★ 为什么必须加这个判定（「息屏未锁定时 AOD 的 scrim 不显示」的真因）：
     *   [installScrimBehindHide] 与 [refreshScrim] 会把 ROM 的 `scrim_behind` 整层压成
     *   alpha=0，唯一豁免是 [isKeyguardNow]。而目标场景是「屏幕超时息屏、设备**没有**
     *   锁定」⇒ NPC.mBarState != 1 ⇒ isKeyguardNow() == false ⇒ 走压 0 分支。
     *   另一边 LockScreenHooks 的锁屏壁纸遮罩（250/252）最终都要落到
     *   `ScrimView.setViewAlpha(F)`，反射调用同样经过本文件的 hook，被无条件改成 0f
     *   —— 两个模块自己在打架，所以 250/252 无论改上游字段、动画终点还是后置兜底
     *   都不可能生效。已锁定（KEYGUARD）时 isKeyguardNow()==true 放行，故锁屏下正常。
     *
     * 修复取舍：莫奈全屏 scrim 只服务于「下拉 QS 面板」，屏幕已灭时面板不可能展开，
     * 压 0 毫无收益。故**屏幕非交互时本文件完全不接管 scrim_behind**，直接与 ROM /
     * LockScreenHooks 解耦，不需要协调两个 hook 的优先级或 ROM 的调用时序。
     *
     * 判定失败（拿不到 Context / PowerManager）时保守返回 true，保持原有 QS scrim
     * 行为，不因新增判定反而弄坏下拉面板。
     */
    private fun isDisplayInteractive(ctx: Context?): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - interactiveCheckMs < INTERACTIVE_TTL_MS) return interactiveCache
        interactiveCheckMs = now
        interactiveCache = runCatching {
            ((ctx ?: runtimeCtx)?.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.isInteractive ?: true
        }.getOrDefault(true)
        return interactiveCache
    }

    /**
     * ★ 进度采集（对齐背景下沉采集侧）★：在逐帧 hook 回调里把展开进度读一次写入缓存，
     * 供 [shadeFraction] / [lockScreenFraction] 消费。要点（与 ShadeAppSinkSystemUIHooks 一致）：
     *  - 用 `as? Number` 而非 `as? Float`：ROM 反射返回的装箱类型未必恰是 Float，只认 Float
     *    会让进度通道静默恒 0（背景下沉 v213 踩过的坑）；
     *  - clamp 到 [0,1]；
     *  - ★ 只有成功读到才写入并置 seen；读失败时保留上次缓存值与 seen，绝不写 0
     *    —— 这正是「初始获取值丢失导致不透明度突变」的根因修复。
     * 须在 chain.proceed() 之后调用（先让 ROM 更新本帧进度，反射读到的才是新值）。
     */
    private fun sampleExpansion(npc: Any?) {
        if (npc == null) return
        mFrac?.let { m ->
            val v = runCatching { (m.invoke(npc) as? Number)?.toFloat() }.getOrNull()
            if (v != null && v.isFinite()) {
                shadeFracSample = v.coerceIn(0f, 1f)
                shadeFracSeen = true
            }
        }
        qsFrac?.let { m ->
            val v = runCatching { (m.invoke(npc) as? Number)?.toFloat() }.getOrNull()
            if (v != null && v.isFinite()) {
                qsFracSample = v.coerceIn(0f, 1f)
                qsFracSeen = true
            }
        }
    }

    /** 非锁屏 scrim 进度：读采集缓存；从未成功采集过才返回 0（初始状态，无突变可言）。 */
    private fun shadeFraction(): Float =
        if (shadeFracSeen) shadeFracSample.coerceIn(0f, 1f) else 0f

    /**
     * 锁屏 QS scrim 进度：QS 专属比例已采集则用它（与 ROM 模糊同源，平滑），
     * 否则回落到整体 shade 比例；两者都没有才 0。
     */
    private fun lockScreenFraction(): Float = when {
        qsFracSeen -> qsFracSample.coerceIn(0f, 1f)
        shadeFracSeen -> shadeFracSample.coerceIn(0f, 1f)
        else -> 0f
    }

    /**
     * 统一刷新调度：根据锁屏状态分流到两套 scrim（互斥，避免重叠）。
     * - 非锁屏：全屏 scrim（覆盖通知中心 + QS，插入 mQsFrame 父容器）。
     * - 锁屏：QS 面板 scrim（插入 mQsFrame 内部，仅覆盖锁屏下拉的 QS 面板）。
     * 由 setExpandedHeight / updateQsExpansion / setQsExpansion 三处触发；
     * 其中 updateQsExpansion 正是 ROM 对锁屏 mQsFrame 应用模糊（mKeyguardQsBlur.apply）的同名方法，
     * 故锁屏 QS「模糊开始渲染」也驱动锁屏 scrim 淡入。
     */
    private fun refreshAll(module: YukiModule, npc: Any?) {
        // ★ 先采集进度到缓存（chain.proceed 之后已由调用方保证），再消费。
        sampleExpansion(npc)
        lastNpc = npc
        if (isKeyguard(npc)) {
            hideFullScrim(npc)
            refreshLockScreenScrim(module, npc)
        } else {
            hideLockScrim(npc)
            refreshScrim(module, npc, fQsFrame, mFrac, fKeyguard)
        }
        refreshFooters(module)
        // 接管所有 QS 控件：QS 展开期间持续同步磁贴 / 底部按钮 / 亮度条配色（节流）。
        maybeForceRefreshQs(module)
    }

    /**
     * 隐藏非锁屏全屏 scrim：只把 ColorDrawable 置全透明，**绝不写 visibility**。
     * 之前锁屏分流 / 取色兜底写 GONE，而 refreshScrim 为避免 requestLayout 删掉了
     * visibility 恢复，导致只要经过一次锁屏，解锁后的莫奈 scrim 就被永久吞掉。
     * 全程保持 VISIBLE、只用颜色 alpha 控制显隐，既零 requestLayout 又不会丢遮罩。
     */
    private fun hideFullScrim(npc: Any?) {
        val cd = scrims[npc]?.background as? ColorDrawable ?: return
        if (cd.color != 0) cd.setColor(0)
    }

    /** 隐藏锁屏 QS scrim：只在 visibility 真变化时写，避免每帧无谓 requestLayout。 */
    private fun hideLockScrim(npc: Any?) {
        val v = lockScrims[npc] ?: return
        if (v.visibility != View.GONE) v.visibility = View.GONE
    }

    /**
     * 非锁屏全屏 scrim（覆盖通知中心 + QS）：插入 mQsFrame 的**父容器**（即整个 shade 根），
     * 复用 ROM scrim_behind 的实时不透明度平滑淡入淡出（无硬切）。锁屏下完全不显示（交还锁屏专用 scrim）。
     */
    private fun refreshScrim(
        module: YukiModule,
        npc: Any?,
        fQsFrame: Field?,
        mFrac: Method?,
        fKeyguard: Field?,
    ) {
        if (npc == null || fQsFrame == null) return
        lastNpc = npc
        // 自绘 QS 接管时本层就是唯一的背景遮罩（host 背景透明），不再撤掉。
        // 锁屏下本方法不显示：交还 refreshLockScreenScrim 的 mQsFrame 子层 scrim。
        if (isKeyguard(npc)) {
            hideFullScrim(npc)
            return
        }
        val qsFrame = runCatching { fQsFrame.get(npc) }.getOrNull() as? View ?: return
        val parent = qsFrame.parent as? ViewGroup ?: return
        val ctx = qsFrame.context
        val pal = paletteForScrim(module, ctx) ?: run {
            hideFullScrim(npc)
            return
        }
        var scrim = scrims[npc]
        if (scrim == null || scrim.parent != parent) {
            // ★ 热重载安全：热重载时 libxposed 重新执行 install()，但旧模块实例
            //   插入的 scrim View 仍在父容器里、且再也无人重绘——它会残留成一层
            //   固定旧色的遮罩压在 QS 面板上，导致切深色时「面板没反应」。
            //   用跨 classloader 稳定的 R.id 标记本模块注入的 scrim，插入前先清掉
            //   父容器里所有带该标记的残留 View，保证全局只剩一个、且始终由当前
            //   实例重绘。
            for (i in parent.childCount - 1 downTo 0) {
                val ch = parent.getChildAt(i)
                if (ch != null && ch !== scrim &&
                    ch.getTag(R.id.nevis_scrim_marker) != null
                ) {
                    runCatching { parent.removeView(ch) }
                }
            }
            // 首次挂载时补压一次 ROM scrim_behind（息屏跳过），此后由
            // installScrimBehindHide 的 hook 逐帧强制 0，不再每帧反射重入。
            if (isDisplayInteractive(ctx)) {
                romScrimBehindView?.let { behind ->
                    forcingBehindAlpha = true
                    runCatching {
                        val m = behindSetAlphaM ?: behind.javaClass
                            .getMethod("setViewAlpha", Float::class.javaPrimitiveType)
                            .also { behindSetAlphaM = it }
                        m.invoke(behind, 0f)
                    }
                    forcingBehindAlpha = false
                }
            }
            scrim = View(ctx)
            scrim.setTag(R.id.nevis_scrim_marker, true)
            scrim.background = ColorDrawable(0)
            scrim.isClickable = false
            scrim.isFocusable = false
            scrim.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val idx = parent.indexOfChild(qsFrame).let { if (it < 0) 0 else it }
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            runCatching { parent.addView(scrim, idx, lp) }
            scrims[npc] = scrim
            HookLog.i(module, TAG, "event=monet_scrim result=attached")
        }
        // 尺寸参数在创建时一次性配好（MATCH_PARENT / 无边距），★ 不再每帧重新赋值
        // layoutParams——那会每帧触发 requestLayout（整个 shade 重新 measure/layout，
        // 是 QS 拖拽卡顿的主要来源）。
        // 兜底压 0 ROM 的 scrim_behind 已在首次 attach 时执行一次；此后
        // installScrimBehindHide 的 hook 会在 ROM 每次 setViewAlpha 时强制 0，
        // 无需每帧反射重入（原实现是下拉卡顿与日志噪声的主要来源之一）。
        // 遮罩透明度 = 配置值 × 面板展开比例（getExpandedFraction，0 收起 → 1 全展开）。
        // ★ 不再间接依赖 ROM scrim_behind 的 setViewAlpha 捕获值（ROM 未必每帧调用，
        //   捕获值滞留会让遮罩「固定在某一透明度、滑块怎么改都不动」——实测根因）。
        // ★ 进度改走采集缓存（shadeFraction）：由 refreshAll 逐帧采集，读失败保持上次值，
        //   消除「初始/个别帧反射丢值 → 不透明度突变到 0」。详见 sampleExpansion / shadeFraction。
        val op = (scrimOpacity(module) / 100f).coerceIn(0f, 1f)
        // 分离式控制中心下 QS 可独立展开（此时整体 shade 比例可能为 0），
        // 自绘 QS 接管时取两者较大值，保证 QS 下拉时 scrim 同步淡入。
        // 直接复用 sampleExpansion 已采集的 QS 进度缓存，省掉每帧一次反射调用
        val qsOnlyFrac = if (qsFracSeen) qsFracSample.coerceIn(0f, 1f) else 0f
        val frac = if (QSStyleHooks.isActive(module)) maxOf(shadeFraction(), qsOnlyFrac) else shadeFraction()
        val alpha = (op * frac * 255f).toInt().coerceIn(0, 255)
        val color = if (alpha <= 0) 0 else {
            // 染色浓度：0% 纯中性（黑/白），100% 完全呈现 pal.scrim（带色相的染色目标）。
            val conc = (scrimConcentration(module) / 100f).coerceIn(0f, 1f)
            val neutral = if (isDark(ctx)) Color.BLACK else Color.WHITE
            val rgb = blendArgb(neutral, pal.scrim, conc)
            Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
        }
        // 值没变就不重设：ColorDrawable.setColor 每帧调用都会触发重绘 / 状态检查，
        // 拖拽中绝大多数帧的值是一样的。
        // ★ 通知中心动画零扰动 ★：不再随 alpha 跨 0 边界切换 scrim 的 visibility——
        // scrim 与 mQsFrame 同为 NotificationsQuickSettingsContainer 子 View，
        // VISIBLE↔INVISIBLE 会 requestLayout 冒泡重置通知栈横幅动画。
        // alpha<=0 时 color=0（全透明 ColorDrawable）且 clickable=false，保持 VISIBLE 零影响。
        val cd = scrim.background as? ColorDrawable
        if (cd?.color != color) cd?.setColor(color)
    }

    /**
     * 锁屏 QS scrim：插入 **mQsFrame 内部**（仅覆盖「锁屏下拉的 QS 面板」，不覆盖密码输入界面——
     * bouncer 是 mQsFrame 之外的独立视图，锚定 mQsFrame 子层天然不会染到它）。
     *
     * **不透明度跟随 QS 下拉程度（getQsExpansionFraction）连续变化**：由 updateQsExpansion 钩子在
     * 下拉过程中逐帧驱动，alpha = 配置不透明度 × 展开比例，随模糊一起平滑淡入淡出——
     * 全程用 View.alpha 连续过渡，**绝不做 GONE/VISIBLE 瞬切**（那是先前版本「硬切」的根因）。
     * 展开比例为 0 时 alpha→0 自然隐去，但 View 仍 VISIBLE，因此从收起到展开无任何跳变。
     */
    private fun refreshLockScreenScrim(module: YukiModule, npc: Any?) {
        if (npc == null || fQsFrame == null) return
        lastNpc = npc
        if (!isKeyguard(npc)) {
            hideLockScrim(npc)
            return
        }
        val qsFrame = (runCatching { fQsFrame!!.get(npc) }.getOrNull() as? ViewGroup) ?: return
        // 锁屏 QS 专属比例（与 ROM 模糊半径同源），平滑跟随下拉；兜底用整体 shade 比例。
        // ★ 改走采集缓存（lockScreenFraction）：QS 比例优先、shade 兜底，读失败保持上次值，
        //   不再每帧现场反射导致丢值突变（详见 sampleExpansion / lockScreenFraction）。
        val frac = lockScreenFraction()
        val ctx = qsFrame.context
        val pal = paletteForScrim(module, ctx)
        var scrim = lockScrims[npc]
        if (pal == null) {
            // 未启用 / 调色板不可用：直接撤掉，交还 ROM。
            hideLockScrim(npc)
            return
        }
        if (scrim == null || scrim.parent != qsFrame) {
            // 热重载安全：清掉 mQsFrame 内带标记的残留 scrim 再重建，保证全局唯一、由当前实例重绘。
            for (i in qsFrame.childCount - 1 downTo 0) {
                val ch = qsFrame.getChildAt(i)
                if (ch != null && ch !== scrim &&
                    ch.getTag(R.id.nevis_scrim_marker) != null
                ) {
                    runCatching { qsFrame.removeView(ch) }
                }
            }
            scrim = View(ctx)
            scrim.setTag(R.id.nevis_scrim_marker, true)
            scrim.background = ColorDrawable(0)
            scrim.isClickable = false
            scrim.isFocusable = false
            scrim.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // 加入 mQsFrame 最底层（index 0）：位于模糊背景之上、QS 内容之下 → 一层 scrim 遮罩。
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            runCatching { qsFrame.addView(scrim, 0, lp) }
            lockScrims[npc] = scrim
            HookLog.i(module, TAG, "event=monet_lock_scrim result=attached")
        }
        // 底色按中性（黑/白）与 pal.scrim 按浓度混合，以完整 alpha 落进背景；
        // 实际可见度交给 View.alpha 随下拉比例连续过渡（无硬切）。
        // 值没变就不重设（拖拽中绝大多数帧的值是一样的，避免无谓重绘）。
        val conc = (scrimConcentration(module) / 100f).coerceIn(0f, 1f)
        val neutral = if (isDark(ctx)) Color.BLACK else Color.WHITE
        val rgb = blendArgb(neutral, pal.scrim, conc)
        val cd = scrim.background as? ColorDrawable
        if (cd?.color != rgb) cd?.setColor(rgb)
        val op = (scrimOpacity(module) / 100f).coerceIn(0f, 1f)
        val a = (op * frac).coerceIn(0f, 1f)
        if (scrim.alpha != a) scrim.alpha = a
        if (scrim.visibility != View.VISIBLE) scrim.visibility = View.VISIBLE
    }

    /**
     * 「NevisQS 面板」总开关开启时，由 NevisQS 面板的 scrim 设置接管
     * 「莫奈取色优化」中的同名设置；关闭后继续沿用莫奈取色优化的值，两套配置互不覆盖。
     */
    /**
     * NevisQS 面板背景 scrim 实时生效：直读配置同步广播写入的 [HookConfigCache]，
     * 绕开 [cachedInt] 的 1s TTL；仅受「功能总开关」门控，其余逻辑不变。
     */
    private fun scrimOpacity(module: YukiModule): Int =
        if (QSStyleHooks.isActive(module)) {
            val key = NevisConfig.KEY_NEVIS_QS_SCRIM_OPACITY
            if (HookConfigCache.contains(key)) HookConfigCache.getInt(key, 70)
            else cachedInt(module, key, 70)
        } else {
            cachedInt(module, NevisConfig.KEY_QS_SCRIM_OPACITY, 70)
        }

    private fun scrimConcentration(module: YukiModule): Int =
        if (QSStyleHooks.isActive(module)) {
            val key = NevisConfig.KEY_NEVIS_QS_SCRIM_CONCENTRATION
            if (HookConfigCache.contains(key)) HookConfigCache.getInt(key, 50)
            else cachedInt(module, key, 50)
        } else {
            cachedInt(module, NevisConfig.KEY_QS_SCRIM_CONCENTRATION, 50)
        }

    /** 两个 ARGB 颜色按 t∈[0,1] 线性混合（忽略各自 alpha，调用方另行叠加）。 */
    private fun blendArgb(a: Int, b: Int, t: Float): Int {
        val ar = Color.red(a).toFloat(); val ag = Color.green(a).toFloat(); val ab = Color.blue(a).toFloat()
        val br = Color.red(b).toFloat(); val bg = Color.green(b).toFloat(); val bb = Color.blue(b).toFloat()
        return Color.rgb(
            (ar + (br - ar) * t).toInt().coerceIn(0, 255),
            (ag + (bg - ag) * t).toInt().coerceIn(0, 255),
            (ab + (bb - ab) * t).toInt().coerceIn(0, 255),
        )
    }

    // ==================================================================
    // 4. QS footer 四个容器：套用未激活磁贴色 + 未激活不透明度
    //    ★ 216：完整搬回原 0.2.47 实现（此前工程里是简化重写版，接线与写法都有错）
    // ==================================================================
    private const val CLS_QS_FOOTER = "com.android.systemui.qs.QSFooterImpl"

    /**
     * 原 0.2.47 采集的**四个** footer 容器：
     * `mEditContainer` / `mSettingsContainer` / `mActionsContainer` / `mBgIndicatorContainer`。
     *
     * ROM 反编译 `QSFooterImpl.java` 确认这 4 个各自绑定 `m*Blur`，都带
     * `qs_footer_btn_bg` 的「Blur 层 + 圆角色块」LayerDrawable；而 `mPowerButton`
     * 只是 `mActionsContainer` 里的子按钮、**没有自己的背景色块**。
     * 旧实现接成 `mEditContainer / mSettingsContainer / mPowerButton`，既漏掉两个
     * 真正要染色的容器，又对一个图标按钮做无效 tint —— 这是本次要修的接线错误。
     */
    private fun installFooterButtons(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_QS_FOOTER) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=qsfooter_not_found")
            return
        }
        val fEdit = findFieldDeep(cls, "mEditContainer")
        val fSettings = findFieldDeep(cls, "mSettingsContainer")
        val fActions = findFieldDeep(cls, "mActionsContainer")
        val fBgIndicator = findFieldDeep(cls, "mBgIndicatorContainer")
        listOfNotNull(fEdit, fSettings, fActions, fBgIndicator).forEach { it.isAccessible = true }

        // 这些子 View 在 onFinishInflate() 里才 findViewById 出来，必须挂这里。
        val m = runCatching { cls.getDeclaredMethod("onFinishInflate") }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=onFinishInflate_not_found")
            return
        }
        module.hook(m)
            .setId("monet_footer")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                runCatching {
                    val self = chain.thisObject as View
                    // 只收集 View 引用；上色交给 refreshFooters（面板刷新时实时跑），
                    // 开关切换 / 热重载后也能跟上，不用等进程重启。
                    // ★ 216：listOfNotNull 是对原 0.2.47 的必要修正 —— 原版把反射取不到的
                    //   null 也 add 进 footerViews，会在 refreshFooters 的 first().context 处 NPE。
                    footerViews.clear()
                    footerApplied.clear()
                    listOfNotNull(
                        fEdit?.get(self) as? View,
                        fSettings?.get(self) as? View,
                        fActions?.get(self) as? View,
                        fBgIndicator?.get(self) as? View,
                    ).forEach { footerViews.add(it) }
                    refreshFooters(module)
                }.onFailure {
                    HookLog.w(module, TAG, "event=monet_footer result=fail err=$it")
                }
                null
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_footer")
    }

    /**
     * 原 0.2.47 `MonetQSHooks$FooterStamp`：逐 View 记录「已应用的颜色 + 当时的 Drawable 弱引用」。
     *
     * 旧实现用**全局** `lastFooterColor/lastFooterAlpha` 去重，一旦 ROM 重建了某个
     * View 的 Drawable（配置刷新 / 主题切换 / 分页重建），颜色没变就会整体跳过刷新，
     * 该 View 永久丢色。逐 View + drawable 弱引用能正确识别「Drawable 换了」并重染。
     */
    private class FooterStamp(val color: Int, drawable: Drawable) {
        val drawableRef: WeakReference<Drawable> = WeakReference(drawable)
    }

    private val footerApplied =
        Collections.synchronizedMap(WeakHashMap<View, FooterStamp>())
    /** 原版缓存的 ROM 原始色（资源 `qs_tile_bg_tint`），关闭模块时精确还原。 */
    @Volatile private var footerOriginalTint: ColorStateList? = null

    /**
     * 底部四个容器的实时跟色，结构严格按原 0.2.47：
     * 只改圆角色块 `GradientDrawable.setColor(int)`，不碰外层 RippleDrawable 的 tint /
     * alpha（旧实现 `view.background.setTintList(...)` + `d.alpha=...` 会把 Blur 层和
     * ripple 高亮一起染色，视觉发灰且按下反馈丢失）。
     *
     * ## ★ 217 取色修正（设计要求：取色 + 不透明度跟随 QS 磁贴未激活背景色，
     *    且「不透明度跟随 ROM 系统设置」）
     *
     * ROM 反编译 `QSTileBaseView` 实证，未激活磁贴背景的真实结果是：
     * ```
     * mColorInactive = context.getColor(R.color.qs_tile_bg_inactive);        // :132
     * mInactiveAlpha = Settings.System.getIntForUser(                        // :469
     *     cr, "qs_tile_inactive_alpha", 35, -2) / 100f;
     * getTileBackgroundColor(1) = adjustAlpha(mColorInactive, mInactiveAlpha); // :365
     * ```
     * 且 `TunerService` 监听 `system:qs_tile_inactive_alpha`（:513），变化时
     * `updateQsTileSettings()` **直接**改 `mTileShape`，不走 `handleStateChanged`。
     *
     * 本工程文件头已明确「未激活态交回 ROM」，所以磁贴显示的就是这个 **ROM 资源色**。
     * 216 的两处偏差因此都不成立：
     * - 取色用了模块调色引擎的 `pal.tileInactive`（莫奈色），与磁贴的 ROM 资源色 RGB 不同；
     * - 不透明度只在 `handleStateChanged` 里抓 `mInactiveAlpha`，Tuner 改设置那次抓不到，
     *   footer 因此「不跟随 ROM 系统设置」。
     *
     * 217 直接复刻 ROM 公式：基色读 `qs_tile_bg_inactive`，alpha 现场读 ROM 设置
     * （`getIntForUser(-2)` 优先），每次刷新重算不缓存 → 取色与不透明度都实时跟随磁贴。
     */
    private fun refreshFooters(module: YukiModule) {
        if (footerViews.isEmpty()) return
        val ctx = footerViews.first().context
        val dark = isDark(ctx)
        val pal = paletteFor(module, dark, ctx)
        if (pal == null) {
            footerViews.forEach { clearFooterStyle(it) }
            footerApplied.clear()
            return
        }
        // ★ 性能修复（v238）：见上方字段注释。dark/调色板变化立即重算，否则每 1s 才重算一次，
        //   把每帧的 getIdentifier + 反射 getMethod + 跨进程 getIntForUser 三重开销降到约 1/60。
        val now = SystemClock.elapsedRealtime()
        val recompute = dark != lastFooterDark
            || pal.tileInactive != lastFooterPalTileInactive
            || now - lastFooterColorMs >= 1000L
        if (recompute) {
            lastFooterDark = dark
            lastFooterPalTileInactive = pal.tileInactive
            lastFooterColorMs = now
            // 基色：ROM 未激活磁贴背景的资源色；资源缺失（不同 ROM 分支）时退回模块调色引擎。
            val base = romTileInactiveBase(ctx) ?: pal.tileInactive
            // 不透明度：ROM 系统设置 qs_tile_inactive_alpha；读取失败才逐级兜底到真实磁贴字段。
            val alpha = systemTileInactiveAlpha(ctx) ?: inactiveAlpha.coerceIn(0f, 1f)
            lastFooterColor = romAdjustAlpha(base, alpha)
            if (lastFooterColor != lastFooterAppliedColor) {
                lastFooterAppliedColor = lastFooterColor
                HookLog.i(module, TAG,
                    "event=monet_footer result=color base=#${Integer.toHexString(base)} " +
                        "alpha=$alpha color=#${Integer.toHexString(lastFooterColor)}")
            }
        }
        val color = lastFooterColor
        for (v in footerViews) {
            val g = footerGradient(v) ?: continue
            val stamp = footerApplied[v]
            if (stamp == null || stamp.color != color || stamp.drawableRef.get() !== g) {
                @Suppress("DEPRECATION")
                g.setColor(color)
                footerApplied[v] = FooterStamp(color, g)
            }
        }
    }

    /** 仅供颜色变化时节流诊断日志：记录上一次实际给 footer 上过的颜色。 */
    @Volatile private var lastFooterAppliedColor = 0
    // ★ v238 性能：footer 颜色计算节流。下拉逐帧过程中 dark 状态与调色板都不可能变化，
    //   原实现每帧都跑 romTileInactiveBase（getIdentifier 资源表遍历）+
    //   systemTileInactiveAlpha（反射 getMethod + 跨进程 Settings.System.getIntForUser
    //   Binder 调用）三重重活，是 Monet 下拉卡顿的主因之一。改为：dark 或调色板变化立即
    //   重算，否则每 1000ms 才重算一次 alpha，把每帧级 IPC/反射降到约 1/60。
    @Volatile private var lastFooterDark = false
    @Volatile private var lastFooterPalTileInactive = 0
    @Volatile private var lastFooterColorMs = 0L
    @Volatile private var lastFooterColor = 0
    // getIntForUser 反射句柄缓存：Settings.System 类方法，进程内不变，只解析一次。
    private var getIntForUserM: Method? = null

    /**
     * ROM `QSTileBaseView.adjustAlpha(int, float)` 的等价实现：
     * `Color.argb(Math.round(Color.alpha(i) * f), r, g, b)`。
     * ★ 217 起 footer 改用 ROM 公式而不是原 0.2.47 的 `applyAlphaFactor`（后者对
     *   A 通道直接截断而非四舍五入）——两者只差 1/255，但 footer 现在要严格等于
     *   磁贴背景色，故与 ROM 对齐。
     */
    private fun romAdjustAlpha(color: Int, factor: Float): Int = Color.argb(
        Math.round(Color.alpha(color) * factor.coerceIn(0f, 1f)).coerceIn(0, 255),
        Color.red(color), Color.green(color), Color.blue(color),
    )

    /**
     * ★ 217：ROM 未激活磁贴背景的基色 —— `context.getColor(R.color.qs_tile_bg_inactive)`。
     * 用 `getIdentifier` 而不是编译期 R 引用（后者会拿到**本模块**资源），并带 theme
     * 以跟随夜间模式 / 主题覆盖；取不到（资源名不同）返回 null，由调用方兜底。
     */
    private fun romTileInactiveBase(ctx: Context): Int? = runCatching {
        val res = ctx.resources
        val id = res.getIdentifier("qs_tile_bg_inactive", "color", ctx.packageName)
        if (id == 0) null else res.getColor(id, ctx.theme)
    }.getOrNull()

    /**
     * ★ 217：footer 不透明度的**主源** —— ROM 系统设置 `qs_tile_inactive_alpha`。
     * ROM 用 `Settings.System.getIntForUser(cr, key, 35, -2)`（QSTileBaseView:469），
     * 而原 0.2.47 的 `systemTileAlpha()` 用不带 user 的 `getInt`，在这台 ROM 上可能读不到
     * 配置值而恒为默认 35 —— 216 注释里记的「透明度没变化」老 bug 即源于此。
     * 故优先反射 `getIntForUser` 与 ROM 完全一致；hidden API 被拦时退回 `getInt`；
     * 两者都失败才由调用方兜底到真实磁贴字段。每次调用现场读、不缓存，
     * 保证在 ROM 设置里改完透明度后 footer 立即跟随。
     */
    private fun systemTileInactiveAlpha(ctx: Context): Float? {
        val cr = ctx.contentResolver
        val fromUser = runCatching {
            // ★ v238 性能：getMethod 反射解析只做一次（此前每帧都解析一次，叠加上方每帧调用，
            //   成为下拉卡顿元凶之一）。Settings.System 是 framework 类，方法签名跨 ROM 稳定。
            val m = getIntForUserM ?: Settings.System::class.java.getMethod(
                "getIntForUser",
                ContentResolver::class.java,
                String::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            ).also { getIntForUserM = it }
            (m.invoke(null, cr, "qs_tile_inactive_alpha", 35, -2) as Int) / 100f
        }.getOrNull()
        val value = fromUser ?: runCatching {
            Settings.System.getInt(cr, "qs_tile_inactive_alpha", 35) / 100f
        }.getOrNull()
        return value?.coerceIn(0f, 1f)
    }

    /**
     * 原版 `footerFillDrawable`：ROM 给这 4 个容器套的是「Blur 层 + 圆角色块」的
     * LayerDrawable；若第 0 层类名含 Blur，就取最后一层（真正的色块），避免把
     * 模糊层一起染色。旧实现完全没有这层处理。
     */
    private fun footerFillDrawable(view: View): Drawable? {
        val bg = view.background ?: return null
        if (bg !is LayerDrawable || bg.numberOfLayers < 2) return bg
        val first = bg.getDrawable(0) ?: return bg
        return if (first.javaClass.name.contains("Blur", ignoreCase = true)) {
            bg.getDrawable(bg.numberOfLayers - 1) ?: bg
        } else bg
    }

    /** 原版 `footerGradient`：广度优先遍历 Drawable 树，找出真正的 GradientDrawable 色块。 */
    private fun footerGradient(view: View): GradientDrawable? {
        val fill = footerFillDrawable(view) ?: return null
        val queue = ArrayDeque<Drawable>()
        queue.addLast(fill.mutate())
        while (!queue.isEmpty()) {
            val d = queue.removeFirst()
            if (d is GradientDrawable) return d
            if (d is LayerDrawable) {
                for (i in 0 until d.numberOfLayers) d.getDrawable(i)?.let { queue.addLast(it) }
            }
        }
        return null
    }

    /** 原版 `originalFooterTint`：读 ROM 资源 `qs_tile_bg_tint` 并缓存，供关闭时还原。 */
    private fun originalFooterTint(context: Context): ColorStateList? {
        footerOriginalTint?.let { return it }
        return runCatching {
            val res = context.resources
            val id = res.getIdentifier("qs_tile_bg_tint", "color", context.packageName)
            if (id == 0) null else {
                val csl = res.getColorStateList(id, context.theme)
                footerOriginalTint = csl
                csl
            }
        }.getOrNull()
    }

    /** 还原 ROM 默认：把色块颜色设回原始 ColorStateList（而不是粗暴 setTintList(null)）。 */
    private fun clearFooterStyle(view: View) {
        val g = footerGradient(view) ?: return
        val csl = originalFooterTint(view.context)
            ?: ColorStateList.valueOf(Color.argb(89, 255, 255, 255))
        g.setColor(csl)
    }

    // ==================================================================
    // 5. 磁贴图标（激活态）：改成与磁贴文字一致的颜色（onPrimary）
    // ==================================================================
    private const val CLS_TILE_IMPL = "com.android.systemui.qs.tileimpl.QSTileImpl"

    private fun installIconTint(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_TILE_IMPL) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=tileimpl_not_found")
            return
        }
        // `public static int getColorForState(Context, int)`：QSIconViewImpl 的图标着色最终走它。
        val m = runCatching {
            cls.getDeclaredMethod(
                "getColorForState", Context::class.java, Int::class.javaPrimitiveType
            )
        }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=getColorForState_not_found")
            return
        }
        module.hook(m)
            .setId("monet_icon")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val ctx = chain.args.getOrNull(0) as? Context
                val state = (chain.args.getOrNull(1) as? Int) ?: -1
                if (state == 2 && ctx != null) {
                    val pal = runCatching { paletteFor(module, isDark(ctx), ctx) }.getOrNull()
                    if (pal != null) return@intercept pal.labelActive
                }
                chain.proceed()
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_icon")
    }

    // ==================================================================
    // 5b. 辅助图标取色：展开箭头（chevron / side view）与移动数据的上传/下载箭头
    // ==================================================================

    /**
     * 主图标（`getColorForState`，state==2 → labelActive）与文字（`mColorLabel*` 字段）已被
     * 取色覆盖，但**辅助图标**走的是另一条绘制路径——既不在 [getColorForState] 里、也不在
     * `QSTileView` 的 ColorStateList 字段里，因此保持 ROM 默认色（多为纯白/系统 accent），
     * 与莫奈取色格格不入。典型两类：
     *  - 有展开菜单的磁贴右侧**展开箭头**（chevron / side view）；
     *  - 移动数据磁贴在有流量时显示的**上传 / 下载两个箭头**（数据活动指示）。
     *
     * 这两类在 OnyxUI/LOS 里都是代码动态绘制的矢量图标（资源表里没有具名 id，无法用
     * `getIdentifier` 命中），因此用**视图树遍历**：在 `QSTileView.handleStateChanged` 之后
     * （ROM 已把箭头加进视图树），把主图标容器（`QSIconViewImpl`）之外的所有**矢量**
     * `ImageView` 统一染上当前调色板的标签色；位图（头像等）一律跳过，避免误染。
     *
     * 颜色与状态对齐：激活态用 [QsColorEngine.QsPalette.labelActive]、未激活态用
     * [QsColorEngine.QsPalette.labelInactive]，与磁贴文字一致；不可用态不接管，交还 ROM。
     * 用 `getTag(R.id.nevis_aux_tint)` 记录上次色值做去抖；模块关闭时统一清 tint 还原。
     */
    private fun installAuxIconTint(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_TILE_VIEW) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=tileview_not_found id=monet_aux")
            return
        }
        val iconViewCls = runCatching { cl.loadClass(CLS_QS_ICON_VIEW) }.getOrNull()
        val m = findHandleStateChanged(cls) ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=handleStateChanged_not_found id=monet_aux")
            return
        }
        m.isAccessible = true
        module.hook(m)
            .setId("monet_aux")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                runCatching {
                    val self = chain.thisObject as? View ?: return@runCatching
                    if (!enabled(module)) {
                        clearAuxTint(self, iconViewCls)
                        return@runCatching
                    }
                    val ctx = self.context ?: return@runCatching
                    val pal = paletteFor(module, isDark(ctx), ctx) ?: return@runCatching
                    // QSTile$State.state：0=不可用 / 1=未激活 / 2=激活；读不到按激活处理（箭头是可见控件，保证染色）。
                    val stObj = chain.args.getOrNull(0) ?: return@runCatching
                    val st = runCatching { stObj.javaClass.getField("state").getInt(stObj) }.getOrElse { 2 }
                    val color = when (st) {
                        2 -> pal.labelActive
                        1 -> pal.labelInactive
                        else -> return@runCatching
                    }
                    tintAuxIcons(self, color, iconViewCls)
                }.onFailure {
                    HookLog.w(module, TAG, "event=monet_aux result=fail err=$it")
                }
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_aux target=${cls.name}#handleStateChanged")
    }

    /** 沿继承链找 `handleStateChanged(QSTile$State)`（单参数，参数类型不限）。 */
    private fun findHandleStateChanged(cls: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            runCatching {
                c.declaredMethods.firstOrNull {
                    it.name == "handleStateChanged" && it.parameterTypes.size == 1
                }
            }.getOrNull()?.let { return it }
            c = c.superclass
        }
        return null
    }

    /** 把 [root] 视图树里、主图标容器之外的所有矢量 ImageView 染成 [color]（位图跳过）。 */
    private fun tintAuxIcons(root: View, color: Int, iconViewCls: Class<*>?) {
        val deque = ArrayDeque<View>()
        deque.add(root)
        while (deque.isNotEmpty()) {
            val v = deque.removeFirst()
            if (v is ViewGroup) {
                if (iconViewCls != null && iconViewCls.isInstance(v)) continue // 主图标子树整棵跳过
                for (i in 0 until v.childCount) v.getChildAt(i)?.let { deque.add(it) }
            } else if (v is ImageView) {
                val d = v.drawable ?: continue
                if (d is BitmapDrawable) continue // 头像等位图不染，只染矢量箭头/chevron
                val last = v.getTag(R.id.nevis_aux_tint) as? Int ?: 0
                if (last != color) {
                    runCatching { v.setColorFilter(color, PorterDuff.Mode.SRC_IN) }
                    v.setTag(R.id.nevis_aux_tint, color)
                }
            }
        }
    }

    /** 还原：清掉辅助图标上的取色 tint（模块关闭 / 去激活时用）。 */
    private fun clearAuxTint(root: View, iconViewCls: Class<*>?) {
        val deque = ArrayDeque<View>()
        deque.add(root)
        while (deque.isNotEmpty()) {
            val v = deque.removeFirst()
            if (v is ViewGroup) {
                if (iconViewCls != null && iconViewCls.isInstance(v)) continue
                for (i in 0 until v.childCount) v.getChildAt(i)?.let { deque.add(it) }
            } else if (v is ImageView) {
                val last = v.getTag(R.id.nevis_aux_tint) as? Int ?: 0
                if (last != 0) {
                    runCatching { v.setColorFilter(null) }
                    v.setTag(R.id.nevis_aux_tint, 0)
                }
            }
        }
    }

    // ==================================================================
    // 5b. 数据上传/下载箭头取色：直接 hook SignalTileView.setIcon
    // ==================================================================

    /**
     * 数据上传/下载箭头取色：直接 hook [CLS_SIGNAL_TILE_VIEW].setIcon。
     *
     * 反编译实证（ROM 源码）：`SignalTileView`（`QSIconViewImpl` 子类）在构造时就把
     * `mIn`/`mOut`（数据上传/下载箭头，`ic_qs_signal_in/out` 的 ImageView）**直接 addView
     * 到自己身上**，而主信号图标 `mSignal`/`mOverlay` 在内部 `mIconFrame` 里。先前版本
     * `installAuxIconTint` 把整个 `QSIconViewImpl` 子树跳过了，导致这两个箭头被一并跳过、
     * 没被取色（WLAN 与移动数据都没覆盖到）。这里精确命中 `setIcon`（ROM 在此设置两个
     * 箭头的可见性），按 State 激活态给它们染 labelActive/labelInactive，与磁贴文字一致。
     * 因为 `SignalTileView` 同时是 WifiTile 与 CellularTile 的图标视图，一次 hook 覆盖两者。
     */
    private fun installSignalTrafficTint(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_SIGNAL_TILE_VIEW) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=signaltileview_not_found id=monet_traffic")
            return
        }
        val stateCls = runCatching { cl.loadClass(CLS_QS_TILE_STATE) }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=qs_tile_state_not_found id=monet_traffic")
            return
        }
        val m = runCatching { cls.getDeclaredMethod("setIcon", stateCls, Boolean::class.javaPrimitiveType) }.getOrNull()
            ?: run {
                HookLog.w(module, TAG, "event=monet_install result=skip reason=setIcon_not_found id=monet_traffic")
                return
            }
        val fIn = runCatching { cls.getDeclaredField("mIn") }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=field_mIn_not_found id=monet_traffic")
            return
        }
        val fOut = runCatching { cls.getDeclaredField("mOut") }.getOrNull() ?: run {
            HookLog.w(module, TAG, "event=monet_install result=skip reason=field_mOut_not_found id=monet_traffic")
            return
        }
        m.isAccessible = true
        fIn.isAccessible = true
        fOut.isAccessible = true
        val fields = listOf(fIn, fOut)
        module.hook(m)
            .setId("monet_traffic")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                runCatching {
                    val self = chain.thisObject as? View ?: return@runCatching
                    val apply: (color: Int) -> Unit = { color ->
                        for (f in fields) {
                            val iv = runCatching { f.get(self) as? ImageView }.getOrNull() ?: continue
                            val last = iv.getTag(R.id.nevis_aux_tint) as? Int ?: 0
                            if (color == 0) {
                                if (last != 0) {
                                    runCatching { iv.setColorFilter(null) }
                                    iv.setTag(R.id.nevis_aux_tint, 0)
                                }
                            } else if (last != color) {
                                runCatching { iv.setColorFilter(color, PorterDuff.Mode.SRC_IN) }
                                iv.setTag(R.id.nevis_aux_tint, color)
                            }
                        }
                    }
                    if (!enabled(module)) {
                        apply(0) // 还原
                        return@runCatching
                    }
                    val ctx = self.context ?: return@runCatching
                    val pal = paletteFor(module, isDark(ctx), ctx) ?: return@runCatching
                    val stObj = chain.args.getOrNull(0) ?: return@runCatching
                    val st = runCatching { stObj.javaClass.getField("state").getInt(stObj) }.getOrElse { 2 }
                    val color = if (st == 2) pal.labelActive else pal.labelInactive
                    apply(color)
                }.onFailure {
                    HookLog.w(module, TAG, "event=monet_traffic result=fail err=$it")
                }
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_traffic target=${cls.name}#setIcon")
    }

    // ==================================================================
    // 6. 亮度条：替换 ToggleSeekBar 的 progressDrawable
    // ==================================================================

    private const val CLS_TOGGLE_SEEKBAR = "com.android.systemui.settings.ToggleSeekBar"

    /**
     * 亮度条（莫奈取色）：方案 1 —— 直接在原 `ToggleSeekBar.onDraw` 上接管绘制。
     *
     * 接管时清掉系统自带进度条 / thumb / 外框（避免双层），并在 `onDraw`（进度变化
     * 时必触发）里按当前调色板自绘轨道与进度；恢复时完整交还原生样式。
     * 亮度图标：ROM 自带的左右 ImageView 保留。
     * 作用范围严格限定亮度条：按类名过滤，音量条等其它进度条一律原样放行。
     */
    private fun installBrightness(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_TOGGLE_SEEKBAR) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=toggleseekbar_not_found")
            return
        }
        val mOnDraw = findMethodDeep(cls, "onDraw", android.graphics.Canvas::class.java)
            ?: run {
                HookLog.w(module, TAG,
                    "event=monet_install result=skip reason=onDraw_not_found")
                return
            }
        module.hook(mOnDraw)
            .setId("monet_brightness")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val self = chain.thisObject as? android.widget.SeekBar ?: return@intercept null
                // ★ 只作用于亮度条实例（ToggleSeekBar）；音量条等其它进度条一律原样放行。
                if (self.javaClass.name != CLS_TOGGLE_SEEKBAR) return@intercept chain.proceed()
                val canvas = chain.args.getOrNull(0) as? android.graphics.Canvas ?: return@intercept null
                val ctx = self.context
                val en = enabled(module)
                val pal = if (en) paletteFor(module, isDark(ctx), ctx) else null
                val m3ePref = runCatching { module.getRemotePreferences(PREFS) }
                    .getOrNull()?.getBoolean(KEY_M3E_BRIGHTNESS, false) ?: false
                val m3e = m3ePref && en && pal != null
                // ★ 接管（清系统进度条/thumb、接管 onDraw 自绘）严格由 M3E 开关决定：
                //   开关关 → active=false → 完整交还原生亮度条，不再有任何 B1/M3E 接管残留。
                //   此前 active 只看「上层门控（总开关+莫奈优化）」，导致 M3E 关了仍被 B1 样式接管。
                val active = m3e
                val state = brightnessState(self)
                if (!state.initialized) {
                    state.origParentBg = (self.parent as? View)?.background
                    state.origProgressDrawable = self.progressDrawable
                    state.origThumb = runCatching { self.thumb }.getOrNull()
                    state.initialized = true
                }
                // 模块开启且调色板就绪时才接管；否则交还 ROM 原生亮度条。
                if (state.mode != m3e || state.lastSeed != paletteSeed || state.active != active) {
                    state.mode = m3e
                    state.lastSeed = paletteSeed
                    state.active = active
                    if (active) {
                        // ★ 清掉系统自带进度条 / thumb / 外框，改为 onDraw 顶层自绘。
                        (self.parent as? View)?.background = null
                        self.progressDrawable = null
                        runCatching { self.thumb = null }
                        // ★ 解除父容器裁切链：沿父链向上把
                        //   clipChildren / clipToPadding 置 false 并保存原值，onDraw 内容
                        //   不再被容器边界裁掉，左右边缘铺满。
                        disableAncestorClip(self, state)
                    } else {
                        // 交还 ROM 原生亮度条（恢复外框与原始 drawable / thumb / 裁切链）。
                        restoreAncestorClip(state)
                        (self.parent as? View)?.background = state.origParentBg
                        self.progressDrawable = state.origProgressDrawable
                        runCatching { self.thumb = state.origThumb }
                    }
                }
                chain.proceed()
                // 一次性几何诊断：记录 seekbar → 顶层每一层的宽度/位置/内边距/裁切标志，
                // 用于精确定位「左右边缘被裁切」的真实来源。
                if (active && !state.diagLogged) {
                    state.diagLogged = true
                    runCatching {
                        val sb2 = StringBuilder()
                        var v: View? = self
                        var d = 0
                        while (v != null && d < 8) {
                            sb2.append(v.javaClass.simpleName).append("[w=").append(v.width)
                                .append(" l=").append(v.left).append(" r=").append(v.right)
                            (v as? android.view.ViewGroup)?.let {
                                sb2.append(" pl=").append(it.paddingLeft)
                                    .append(" pr=").append(it.paddingRight)
                                    .append(" cc=").append(it.clipChildren)
                                    .append(" ctp=").append(it.clipToPadding)
                                    .append(" cto=").append(runCatching { it.clipToOutline }.getOrDefault(false))
                            }
                            sb2.append("] <- ")
                            v = v.parent as? View
                            d++
                        }
                        HookLog.i(module, TAG,
                            "event=brightness_diag pal=ok m3e=$m3e $sb2")
                    }
                }
                // 在 onDraw 顶层（proceed 之后）自绘：进度实时跟随 slider.progress。
                val bw = self.width.toFloat()
                val bh = self.height.toFloat()
                if (active && bw > 0f && bh > 0f) {
                    val bmax = self.max.coerceAtLeast(1)
                    val bfrac = self.progress.coerceIn(0, bmax).toFloat() / bmax
                    if (m3e) drawM3eBrightness(canvas, bw, bh, bfrac, pal)
                    else drawB1Brightness(canvas, bw, bh, bfrac, self.context, pal)
                    // 亮度图标：仅保留右侧 brightness_icon，隐藏左侧；右侧做莫奈取色 + 把手重叠位移动画。
                    runCatching { updateBrightnessIcon(self, pal, m3e, bw, bh, bfrac, state) }
                } else if (!active) {
                    // 未启用：还原图标（显示左侧、清除 tint、复位位移），交还 ROM 原生亮度条。
                    runCatching { restoreBrightnessIcon(state) }
                }
                null
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_brightness")
    }


    /** 每个亮度条实例的样式状态（弱引用，Activity 销毁后自动回收，避免泄漏）。 */
    private class BState(
        var mode: Boolean = false,
        var initialized: Boolean = false,
        var origParentBg: android.graphics.drawable.Drawable? = null,
        var lastSeed: Int = -1,
        var active: Boolean = false,
        var origProgressDrawable: android.graphics.drawable.Drawable? = null,
        var origThumb: android.graphics.drawable.Drawable? = null,
        /** 接管时被关闭裁切的祖先容器及原值（clipChildren/clipToPadding/clipToOutline），去激活时恢复。 */
        var savedClip: MutableList<Pair<android.view.ViewGroup, Triple<Boolean, Boolean, Boolean>>>? = null,
        /** 几何诊断日志只打一次，避免刷屏。 */
        var diagLogged: Boolean = false,
        // ---- 亮度图标（莫奈取色 + 重叠位移动画）----
        /** 已定位的图标：右侧 brightness_icon（保留并取色 / 动画）、左侧图标（隐藏）。 */
        var iconRight: ImageView? = null,
        var iconLeft: ImageView? = null,
        /** 是否已定位过图标（布局稳定后复用，避免每帧重找）。 */
        var iconsFound: Boolean = false,
        /** 上次应用到图标上的莫奈 tint（配色/深浅变化时重设）。 */
        var iconTint: Int = 0,
        /** 上次图标位移动画的目标 translationX（用于去抖，避免每帧重启动画）。 */
        var iconTx: Float = 0f,
    )
    private val brightnessStates = java.util.WeakHashMap<android.widget.SeekBar, BState>()
    private fun brightnessState(s: android.widget.SeekBar): BState {
        var st = brightnessStates[s]
        if (st == null) { st = BState(); brightnessStates[s] = st }
        return st
    }

    /** 解除父容器裁切链时最多向上遍历的层数（QS 行 → 面板，足够覆盖）。 */
    private const val MAX_CLIP_ANCESTORS = 6

    /**
     * 沿父链向上关闭 [android.view.ViewGroup.setClipChildren] / `clipToPadding`
     * 并保存原值（去激活时经 [restoreAncestorClip] 恢复）。
     * 实测亮度条裁切来自父容器，解除后 onDraw 内容不再被容器边界裁掉。
     */
    private fun disableAncestorClip(sb: android.widget.SeekBar, state: BState) {
        val saved = ArrayList<Pair<android.view.ViewGroup, Triple<Boolean, Boolean, Boolean>>>()
        var p = sb.parent as? android.view.ViewGroup
        var depth = 0
        while (p != null && depth < MAX_CLIP_ANCESTORS) {
            val outline = runCatching { p.clipToOutline }.getOrDefault(false)
            saved.add(p to Triple(p.clipChildren, p.clipToPadding, outline))
            p.clipChildren = false
            p.clipToPadding = false
            // ★ outline 裁切（setClipToOutline(true) 的圆角容器，如 ToggleSliderView）
            //   不受 clipChildren 影响，必须一并关闭，否则 onDraw 内容仍被裁。
            runCatching { p.clipToOutline = false }
            p = p.parent as? android.view.ViewGroup
            depth++
        }
        state.savedClip = saved
    }

    /** 恢复 [disableAncestorClip] 关闭的祖先容器裁切状态。 */
    private fun restoreAncestorClip(state: BState) {
        state.savedClip?.forEach { (v, c) ->
            v.clipChildren = c.first
            v.clipToPadding = c.second
            runCatching { v.clipToOutline = c.third }
        }
        state.savedClip = null
    }


    /**
     * 亮度条图标定位（每个亮度条实例只找一次，布局稳定后复用）：
     * 父 FrameLayout（`quick_settings_brightness_dialog` 根）里有两个 ImageView ——
     * 右侧 `brightness_icon`（保留、取色、动画）与左侧无 id 图标（隐藏）。
     * 按 id `brightness_icon` 取右侧；其余 ImageView 视为左侧。id 解析失败时退化为按 x 位置
     * （更靠右者为要保留的右侧图标），保证「只留右侧一个」在任意 ROM 变体上成立。
     */
    private fun findBrightnessIcons(self: SeekBar, state: BState) {
        if (state.iconsFound) return
        val tsv = self.parent as? ViewGroup ?: return
        val frame = tsv.parent as? ViewGroup ?: return
        val iconId = runCatching {
            self.context.resources.getIdentifier("brightness_icon", "id", "com.android.systemui")
        }.getOrDefault(0)
        val views = (0 until frame.childCount).mapNotNull { frame.getChildAt(it) as? ImageView }
        if (iconId != 0) {
            state.iconRight = views.firstOrNull { it.id == iconId }
            state.iconLeft = views.firstOrNull { it !== state.iconRight }
        } else {
            val sorted = views.sortedBy { it.left }
            state.iconLeft = sorted.firstOrNull()
            state.iconRight = sorted.lastOrNull()
        }
        state.iconsFound = true
    }

    /**
     * 更新亮度条图标（仅启用时调用）：
     *  - 隐藏左侧图标，只留右侧 `brightness_icon`；
     *  - 右侧图标做莫奈取色（深色 / 浅色模式均按当前 palette 重设 tint）；
     *  - 当滑块把手逼近图标（即将重叠）时，让图标做连贯位移动画、跟随在把手左侧；
     *    把手移开后（不重叠）回到默认位置。
     *
     * 坐标说明：图标与亮度条同属父 FrameLayout，但亮度条（ToggleSeekBar）隔着一层
     * ToggleSliderView，故用**布局坐标**（`View.getLeft()`，不受 translationX 影响）把图标
     * 位置换算到亮度条画布坐标系，避免「读取已位移图标位置」造成的正反馈抖动。
     */
    private fun updateBrightnessIcon(
        self: SeekBar,
        pal: QsColorEngine.QsPalette,
        m3e: Boolean,
        w: Float, h: Float, frac: Float, state: BState,
    ) {
        findBrightnessIcons(self, state)
        val right = state.iconRight ?: return
        // 隐藏左侧图标（只保留右侧一个）
        state.iconLeft?.visibility = View.GONE
        // 把手在亮度条画布坐标系中的位置（与 drawM3e / drawB1 的 thumb 几何一致）
        val (handleCenter, thumbHalf) = computeBrightnessHandle(self, w, h, frac, m3e)
        val tsv = self.parent as? View
        val selfLeftInFrame = self.left.toFloat() + (tsv?.left?.toFloat() ?: 0f)
        val iconLeftInSeek = right.left.toFloat() - selfLeftInFrame
        val iconRightInSeek = iconLeftInSeek + right.width
        val handleRight = handleCenter + thumbHalf
        // 与把手的横向间距 = 图标相对亮度条的上下边距（(条高-图标高)/2），让图标被推到把手左侧时
        // 与色块边缘的间距和上下边距一致，避免过大留白。取不到图标高度时退化为 0.12×条高。
        val vMargin = if (right.height > 0) (h - right.height) * 0.5f else h * 0.12f
        val gap = vMargin.coerceAtLeast(2f)
        // 仅当把手右缘逼近图标左缘（即将重叠）时才位移；否则保持默认位置（图标在把手右侧）。
        val targetTx = if (handleRight < iconLeftInSeek - gap) {
            0f
        } else {
            val desiredRight = handleCenter - thumbHalf - gap
            desiredRight - right.width - iconLeftInSeek
        }
        // 莫奈取色：图标在把手右侧（默认位）时，取「把手左侧色块」同色（进度填充 = primary），
        // 与右侧未填充色块形成对比；图标被推到把手左侧时，取「把手右侧色块」同色
        // （M3E = secondaryContainer / B1 = surfaceContainer 轨道色），与左侧进度填充形成对比。
        // 深浅模式均由 palette 自动适配 —— 永远取「相反一侧色块」的颜色，保证清晰可见。
        val onRightOfHandle = targetTx == 0f
        val tint = if (onRightOfHandle) {
            pal.brightnessProgress
        } else if (m3e) {
            pal.brightnessTrackM3e
        } else {
            pal.brightnessTrack
        }
        if (state.iconTint != tint) {
            runCatching { right.setColorFilter(tint, PorterDuff.Mode.SRC_IN) }
            state.iconTint = tint
        }
        // 零延迟贴手：直接设定 translationX，让图标紧密跟随把手左侧（无缓动滞后）。
        state.iconTx = targetTx
        runCatching { right.translationX = targetTx }
    }

    /**
     * 还原亮度条图标（未启用 / 去激活时调用）：左侧图标复位可见、右侧图标清 tint、
     * 位移归零，并清空定位缓存（配置或深浅切换后视图可能重建，下次重新查找）。
     */
    private fun restoreBrightnessIcon(state: BState) {
        state.iconLeft?.visibility = View.VISIBLE
        state.iconRight?.let { iv ->
            runCatching { iv.animate()?.cancel() }
            iv.translationX = 0f
            runCatching { iv.setColorFilter(null) }
        }
        state.iconTint = 0
        state.iconTx = 0f
        state.iconsFound = false
        state.iconLeft = null
        state.iconRight = null
    }

    /**
     * 计算亮度条把手中心 x 与半把手宽（亮度条画布坐标系，全宽 w）。
     * 与 [drawM3eBrightness] / [drawB1Brightness] 的 thumb 几何保持一致，
     * 使图标位移贴合自绘把手。
     */
    private fun computeBrightnessHandle(
        self: SeekBar, w: Float, h: Float, frac: Float, m3e: Boolean,
    ): Pair<Float, Float> {
        return if (m3e) {
            val thumbW = h * (8f / 52f)       // 竖条宽（drawM3eBrightness 同款：h/52 × 8）
            val handleCenter = (frac * w).coerceIn(thumbW / 2f, (w - thumbW / 2f).coerceAtLeast(thumbW / 2f))
            handleCenter to (thumbW / 2f)
        } else {
            val ctx = self.context
            val trackId = ctx.resources.getIdentifier(
                "brightness_slider_track_height", "dimen", "com.android.systemui")
            val trackPx = if (trackId > 0) ctx.resources.getDimensionPixelSize(trackId) else 0
            val th = if (trackPx > 0) {
                val cand = trackPx.toFloat()
                if (cand < h * 0.7f) cand else h * 0.7f
            } else h * 0.45f
            val thumbR = th * 0.45f
            val tx = (frac * w).coerceIn(thumbR, (w - thumbR).coerceAtLeast(thumbR))
            tx to thumbR
        }
    }

    private val m3ePaint by lazy { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    /**
     * B2 / M3E 亮度条自绘（坐标系：SeekBar 自身）。
     *
     * 尺寸严格按 参考实现 SystemUI 的 Compose M3E Slider 实测值等比缩放
     * （`BrightnessSliderDimensions.Default` / `InternalDimensions` 反编译实证）：
     *   竖条 52×4dp、轨道 40dp、段间隙 6dp；
     *   参考实现 总高 = 竖条 52dp，ROM 槽高 32dp → 全部尺寸按 h/52 缩放。
     * 色块圆角：外端全胶囊（0.5×色块高），靠竖条一侧内角小圆角（0.125×色块高）。
     *
     * 亮度图标直接使用 ROM 自带的左右 ImageView（见 installBrightness 注释），
     * 这里不再绘制任何图标。
     */
    /**
     * B2 / M3E 亮度条自绘（坐标系：覆盖层自身，全宽）。
     * 覆盖层全宽自绘，不受原亮度条内部 thumb padding 裁切，左右边缘不再被切。
     */
    private fun drawM3eBrightness(
        canvas: android.graphics.Canvas,
        w: Float, h: Float, frac: Float,
        pal: QsColorEngine.QsPalette,
    ) {
        if (w <= 0f || h <= 0f) return
        val centerY = h / 2f

        // 参考实现 尺寸 → ROM 槽高等比缩放（全部以 h/52 为基准）
        val trackH = h * (40f / 52f)
        val thumbW = h * (8f / 52f)       // 竖条基准 4dp × 200%（项目约定两倍）
        val radius = trackH * 0.5f        // 照搬竖线胶囊圆角并加大：全胶囊（0.5×色块高）
        val gap = h * (6f / 52f)          // ThumbTrackGapSize 6dp
        val trackTop = centerY - trackH / 2f
        val trackBottom = centerY + trackH / 2f

        val handleCenter = (frac * w)
            .coerceIn(thumbW / 2f, (w - thumbW / 2f).coerceAtLeast(thumbW / 2f))
        val handleLeft = handleCenter - thumbW / 2f
        val handleRight = handleCenter + thumbW / 2f
        val activeRight = handleLeft - gap
        val inactiveLeft = handleRight + gap

        val paint = m3ePaint
        // 左右两段色块：外端保持全胶囊圆角（radius = 半高），靠竖条一侧的
        // 内角改用小圆角（0.125×色块高，原内角全胶囊过大）；
        // 拉满时未激活段宽度 ≤ 0 直接跳过，避免残缺。
        val innerR = trackH * 0.125f
        if (inactiveLeft < w) {
            paint.color = pal.brightnessTrackM3e      // secondaryContainer
            canvas.drawSegment(
                inactiveLeft, trackTop, w, trackBottom,
                outerCorner = radius, innerCorner = innerR, outerOnRight = true, paint = paint,
            )
        }
        if (activeRight > 0f) {
            paint.color = pal.brightnessProgress      // primary
            canvas.drawSegment(
                0f, trackTop, activeRight, trackBottom,
                outerCorner = radius, innerCorner = innerR, outerOnRight = false, paint = paint,
            )
        }

        // 竖条手柄（primary，全槽高、比色块高一点，端头全圆）
        paint.color = pal.brightnessProgress
        canvas.drawRoundRect(handleLeft, 0f, handleRight, h, thumbW / 2f, thumbW / 2f, paint)
    }

    /**
     * B1 / B2 亮度条自绘（坐标系：覆盖层自身，全宽）。
     * 覆盖层全宽自绘，不受原亮度条内部 thumb padding 裁切，左右边缘不再被切。
     */
    private fun drawB1Brightness(
        canvas: android.graphics.Canvas,
        w: Float, h: Float, frac: Float,
        ctx: android.content.Context,
        pal: QsColorEngine.QsPalette,
    ) {
        if (w <= 0f || h <= 0f) return
        val trackId = ctx.resources.getIdentifier(
            "brightness_slider_track_height", "dimen", "com.android.systemui")
        val trackPx = if (trackId > 0) ctx.resources.getDimensionPixelSize(trackId) else 0
        val th = if (trackPx > 0) {
            val cand = trackPx.toFloat()
            if (cand < h * 0.7f) cand else h * 0.7f
        } else h * 0.45f
        val centerY = h / 2f
        val top = centerY - th / 2f
        val bottom = centerY + th / 2f
        val radius = th / 2f

        val paint = m3ePaint

        // 背景轨（secondaryContainer），全宽铺满，不被裁切
        paint.color = pal.brightnessTrack
        canvas.drawRoundRect(0f, top, w, bottom, radius, radius, paint)
        // 进度填充（primary），至少保留一个小圆角避免 0% 时残缺
        val fillRight = (frac * w).coerceAtLeast(radius * 2f)
        if (fillRight > 0f) {
            paint.color = pal.brightnessProgress
            canvas.drawRoundRect(0f, top, fillRight, bottom, radius, radius, paint)
        }
        // 拇指（primary 实心圆，端头不溢出）
        val thumbR = th * 0.45f
        val tx = (frac * w).coerceIn(thumbR, (w - thumbR).coerceAtLeast(thumbR))
        paint.color = pal.brightnessProgress
        canvas.drawCircle(tx, centerY, thumbR, paint)
    }

    /** 单个色块段绘制：外端胶囊圆角 + 靠竖条一侧内角小圆角（按角分别设半径）。 */
    private fun android.graphics.Canvas.drawSegment(
        l: Float, t: Float, r: Float, b: Float,
        outerCorner: Float, innerCorner: Float,
        outerOnRight: Boolean,
        paint: android.graphics.Paint,
    ) {
        // addRoundRect 半径顺序：左上、右上、右下、左下
        val (tl, tr) = if (outerOnRight) innerCorner to outerCorner
                       else outerCorner to innerCorner
        val path = android.graphics.Path()
        path.addRoundRect(
            l, t, r, b,
            floatArrayOf(tl, tl, tr, tr, tr, tr, tl, tl),
            android.graphics.Path.Direction.CW,
        )
        drawPath(path, paint)
    }

    // ==================================================================
    // 7.5 QSPanel 实例捕获 + 深色切换自驱动广播
    //     （解决 0.1.58 接管失败：forceRefreshQs 依赖 lastNpc，面板未展开时
    //       lastNpc 为 null 直接 return，导致接管「完全没执行」）
    // ==================================================================
    private const val CLS_QS_PANEL = "com.android.systemui.qs.QSPanel"

    /**
     * 捕获 QSPanel / QuickQSPanel 实例：hook `onAttachedToWindow()`（都继承自 QSPanel，一次 hook 全覆盖）。
     * 捕获后登记到 [qsPanels]，并借机取到 SystemUI 进程上下文用于注册深色广播。这样「接管所有 QS 控件」
     * 直接遍历已挂载的 panel，不再依赖面板是否曾被下拉展开过。
     */
    private fun installQSPanelCapture(module: YukiModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_QS_PANEL) }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=qspanel_not_found")
            return
        }
        val m = runCatching { cls.getDeclaredMethod("onAttachedToWindow") }.getOrNull() ?: run {
            HookLog.w(module, TAG,
                "event=monet_install result=skip reason=onAttachedToWindow_not_found")
            return
        }
        module.hook(m)
            .setId("monet_qspanel_capture")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                chain.proceed()
                runCatching {
                    val self = chain.thisObject as? View ?: return@runCatching
                    qsPanels[self] = true
                    if (runtimeCtx == null) runtimeCtx = self.context
                    // 挂载时若已启用，立即按当前真实深色接管一次（覆盖进程启动早期旧色）。
                    if (enabled(module)) runCatching { refreshQSPanel(self) }
                }.onFailure {
                    HookLog.w(module, TAG, "event=qspanel_capture result=fail err=$it")
                }
                null
            }
        HookLog.i(module, TAG, "event=monet_install result=ok id=monet_qspanel_capture")
    }


    // ==================================================================
    // 8. 接管所有 QS 控件：切换深浅色时**强制刷新**（完全由本模块配色，
    //    不再依赖 ROM 自身那套「部分刷新 / 缓存不刷新」的主题管道）
    // ==================================================================

    /** 递归收集类名含 [kw] 的 View（用于定位 QSPanel / QuickQSPanel / ToggleSeekBar）。 */
    private fun collectViewsByClass(root: View, kw: String, out: MutableList<View>) {
        if (root.javaClass.name.contains(kw)) out.add(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val ch = root.getChildAt(i) ?: continue
                collectViewsByClass(ch, kw, out)
            }
        }
    }

    /**
     * 对单个 QSPanel 内所有磁贴**强制重绘**：直接调用 `QSTileView.handleStateChanged(state)`，
     * 让 ROM 重跑绘制流程并重新经过本模块的 getTileBackgroundColor / getCircleColor / handleStateChanged
     * / getColorForState 全部取色钩子——按当前真实深浅色完整重算。
     *
     * 关键：只调 `QSTile.refreshState()` 不够——状态未变时 ROM 会跳过 handleStateChanged，取色钩子
     * 压根不被调用（这是 0.1.58 接管失败的第二层原因）。直接调 handleStateChanged 可绕过这层跳过，
     * 确保「切换深浅色强制刷新」真正落到位。refreshState 作为补充调整一并调用。
     */
    private fun refreshQSPanel(panel: View): Int {
        val recs = runCatching {
            findFieldDeep(panel.javaClass, "mRecords")?.get(panel) as? ArrayList<*>
        }.getOrNull() ?: return 0
        var tiles = 0
        for (rec in recs) {
            if (rec == null) continue
            val tile = runCatching { rec.javaClass.getField("tile").get(rec) }.getOrNull() ?: continue
            val tileView = runCatching { rec.javaClass.getField("tileView").get(rec) }.getOrNull()
            tiles++
            runCatching {
                val state = tile.javaClass.getMethod("getState").invoke(tile)
                val hsm = tileView?.javaClass?.declaredMethods?.firstOrNull {
                    it.name == "handleStateChanged" && it.parameterTypes.size == 1
                }
                hsm?.also { it.isAccessible = true; it.invoke(tileView, state) }
            }.onFailure {
                mod?.let { HookLog.w(it, TAG, "event=qs_refresh result=fail err=$it") }
            }
            // 补充调整：触发 onStateChanged → handleStateChanged（部分 ROM 走此路径）。
            runCatching { tile.javaClass.getMethod("refreshState").invoke(tile) }
        }
        return tiles
    }

    /**
     * 强制接管刷新所有 QS 控件：遍历已捕获的 QSPanel / QuickQSPanel，对每张磁贴强制重绘重触发取色钩子；
     * 同时重刷底部按钮、亮度条、通知卡片——全部由本模块配色，不依赖 ROM 自身在切深色时
     * 「只刷一小部分 / 不刷新」的破损管道。直接遍历 [qsPanels]，不再依赖面板是否曾被展开过。
     */
    private fun forceRefreshQs(module: YukiModule) {
        val panels = ArrayList(qsPanels.keys)
        var tiles = 0
        for (p in panels) tiles += refreshQSPanel(p)
        // 亮度条：清掉样式状态，并重刷替换滑块的调色板 / 模式后重绘。
        brightnessStates.clear()
        val sliders = ArrayList<View>()
        for (p in panels) collectViewsByClass(p, "ToggleSeekBar", sliders)
        sliders.forEach { it.invalidate() }
        refreshFooters(module)
        HookLog.i(module, TAG,
            "event=qs_force_refresh result=ok panels=${panels.size} tiles=$tiles sliders=${sliders.size}")
    }

    /** forceRefreshQs 门控：**仅在进入展开的上升沿**全量接管一次。
     *  磁贴配色只依赖深色状态 / 种子（拖拽过程中根本不会变），磁贴取色钩子本身
     *  也会在 ROM 重绘时实时触发——展开中周期性全量重绑纯属浪费，是拖拽中途
     *  周期性掉帧的直接元凶（此前 300ms→1500ms 节流都只是缓解）。 */
    @Volatile private var lastQsExpanded = false
    private fun maybeForceRefreshQs(module: YukiModule) {
        // 同样改走采集缓存，避免现场反射丢值导致展开上升沿误判。
        val frac = shadeFraction()
        if (frac < 0.05f) {
            lastQsExpanded = false
            return               // 仅 QS 真正展开时接管，避免打扰纯通知栏展开
        }
        if (lastQsExpanded) return
        lastQsExpanded = true
        forceRefreshQs(module)
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        mod = module
        // ★ 热重载安全：libxposed 重载模块代码时进程不重启，onPackageReady 会再次跑到这里。
        //   静态缓存的旧状态（调色板 / 已插入的 scrim View / 已套用的亮度条 Drawable）
        //   不清掉，开关切换就只能靠重启作用域生效——这正是「热重载不生效」的根因。
        //   这里全部复位，让重载后的第一次刷新从干净状态起步。
        palette = null
        paletteDark = false
        paletteSeed = 0
        scrims.values.forEach { v -> (v.parent as? ViewGroup)?.removeView(v) }
        scrims.clear()
        brightnessStates.clear()
        inactiveAlpha = 0.35f
        keyguardShowing = false
        // 进度采集缓存复位：重载后从「从未采集」起步，第一帧 sampleExpansion 立即重建，
        // 避免沿用旧实例的 seen/值造成不透明度跳变。
        shadeFracSeen = false
        shadeFracSample = 0f
        qsFracSeen = false
        qsFracSample = 0f
        // ★ 216（对齐原 0.2.47）：热重载时清掉逐 View 的染色戳，让 refreshFooters
        // 重新对现存的 footer Drawable 上一次色；footerViews 本身故意不清
        // （onFinishInflate 不会在重载后重跑，View 仍在界面里）。
        footerApplied.clear()
        footerOriginalTint = null
        lastFooterAppliedColor = 0   // ★ 217：让重载后第一次上色重新打一条诊断日志
        // footerViews 故意不清：热重载时 onFinishInflate 不会重跑，但底部按钮 View
        // 仍在界面里，refreshFooters 会在面板刷新时续上。
        installKeyguardState(module, cl)
        installTileColors(module, cl)
        installLabelColors(module, cl)
        installIconTint(module, cl)
        installAuxIconTint(module, cl)   // 展开箭头取色优化
        installSignalTrafficTint(module, cl)  // WLAN/移动数据 上下行箭头取色优化
        installScrimCapture(module, cl)
        installScrimBehindHide(module, cl)
        // ★ 199：壁纸缩放跟踪源已移除（实测导致上拉 QS 时 scrim 闪烁），
        //   scrim 回到单一、稳定的展开比例驱动。
        installScrim(module, cl)
        installFooterButtons(module, cl)
        installBrightness(module, cl)
        installQSPanelCapture(module, cl)   // 捕获 panel 实例 + 注册深色广播（接管失败修复）
    }

}

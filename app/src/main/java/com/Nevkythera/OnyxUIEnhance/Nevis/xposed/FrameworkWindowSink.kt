package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * QS 下拉「应用窗口下沉」——framework 侧（system_server）。
 *
 * ## v207 架构：两条各自被实机验证过的通路合并
 *
 * 1. **渲染**：严格复用 v200~v204 实机确认「缩放确实发生」的那条路径 ——
 *    `SurfaceControl` **实例方法** `setMatrix(sc, FFFF)` / `setPosition(sc, FF)` 直接改
 *    ROM 窗口 native surface；`WindowSurfaceController#setMatrixInTransaction` hook 在
 *    ROM 每帧下发矩阵后重新叠加，防止被合成事务覆盖；进度到达时主动 `pushFrame()`。
 *    缩放对象只取应用主窗口（排除桌面 / SystemUI / 壁纸 / 输入法）。
 * 2. **进度**：`ACTION_PROGRESS` 广播（v206 日志 `send → receive` 一一对应、
 *    p 值连续变化，通道完全打通）。**完全不碰** `WallpaperManager.setWallpaperZoomOut`
 *    的参数 —— 203/204 篡改它正是「壁纸层严重错位」的根因。
 *
 * 原 0.2.47 的「遍历 mRoot 收集 ActivityRecord leash → 自建 Transaction 下发」路径
 * 在本机 ROM 上从 197 到 206 共十个版本**从未有过一条 `result=applied`**，206 更是
 * 连 `skip` / `yield` / `crash` 都没有（applySink 中途静默 return）。
 * 因此自建 `SurfaceControl.Transaction`（206 的 fw_reflect 只证明 API 存在，并未证明
 * 能出帧）**只作为实例方法不可用时的兜底**，绝不作主路径。
 *
 * ## 动画优先级（设计要求：桌面动画 ＞ 我们的缩放动画）
 *
 * 只盯 **RecentsAnimationController**（手势导航 / 最近任务），并带 2s 卡死释放。
 * **不判 AppTransition.isRunning()**：QS 下拉时通知阴影窗口自身的出现 / 位移会让它
 * 恒为 true，判它等于把「QS 下拉自己」当成桌面动画，一帧都下发不出去（205 的
 * `yield src=app_transition`、203/204 的「有时不缩放」都是这个原因）。
 *
 * ## v208：修「钩子太激进 / 整个界面缩小 / 壁纸被误缩」
 *
 * v207 实机已生效，但把 SystemUI 与壁纸一起缩了，四周出现大黑边。根因是
 * `installMatrixHook` 在 identity 态调用了**无过滤**的 `registerTarget(self)`：
 * 每个经过 `setMatrixInTransaction` 的 WindowSurfaceController（状态栏、导航栏、
 * 壁纸、输入法……）都被登记进 targets，随后 `pushFrame()` 无差别遍历缩放。
 *
 * 修复原则：**targets 是唯一权威白名单，且只能由严格过滤过的 `scanTargets()` 填充**。
 * 1. `installMatrixHook` 改为只对已登记在 targets 里的 surface 叠加一帧，绝不新增目标；
 * 2. `registerTarget` 加 `isAppWindow` 防御，删除会绕过过滤的 `applyTo`；
 * 3. 窗口判定改用权威的 `WindowState.mAttrs.type`（`LayoutParams.type`），只接受
 *    应用窗口 `1..99`，明确排除壁纸 `TYPE_WALLPAPER=2013` 与所有系统窗口 `>=2000`；
 * 4. 补全系统包名排除，要求应用窗口挂 ActivityRecord 且非桌面。
 *
 * ## v209：修「下拉不跟随、结束硬切数值」（上滑退出同理）
 *
 * v208 范围问题解决后，实机只剩「下拉 QS 时窗口完全不动，松开/下拉完才一次性跳到
 * 最终缩放值」。发送端（SystemUI 两个逐帧 hook + 120ms 心跳）经 206 日志确认是连续的，
 * 阻塞点全在 framework 侧的 `desktopAnimating()` 门控：
 *
 * 1. `pushFrame()` 里 `if (!enabled || desktopAnimating()) return` —— 该判据读
 *    `mRecentsAnimationController` 的 `mCanceled / mPendingStart`，部分 ROM 在 QS 下拉
 *    期间恒为 true，整个下拉过程的中间进度帧被直接吞掉；只有动作结束、标志复位后
 *    心跳补发的那一条 progress 才出帧 ⇒ 视觉上就是「硬切」。
 * 2. `currentScale()` 里同样的门控返回 1f —— matrix hook 因此**不叠加**，ROM 每帧写入的
 *    identity 矩阵会把 `pushFrame()` 刚推的缩放立刻覆盖，下拉期间连一帧都留不住。
 * 3. `installLayoutFrameHook` 里的动画边沿 `restoreAll()` 也会在误判时清掉残留缩放。
 *
 * 修复：三处门控全部移除，`desktopAnimating()` 降级为**仅日志**字段（`anim=`），
 * 不再阻止任何一帧下发。动画优先级仍成立且更可靠：QS 下拉与手势导航是互斥的
 * 动作，progress>0 时不可能正在跑桌面动画；手势开始时 QS 已收起、progress=0，
 * 我们只下发 identity，完全不干扰 ROM 动画；手指停住 1.5s 超时自动归零还原。
 *
 * 另外补一条**物理保障**：下拉时应用窗口自身没有位置/矩阵变化，ROM 不会为它调用
 * `setMatrixInTransaction`，单靠 matrix hook 不足以让缩放持续可见。故在
 * `RootWindowContainer#applySurfaceChangesTransaction` 每帧末尾，对 targets 白名单
 * 按最新 progress 再叠一次 —— 这才是「连续跟随」真正落地的地方。
 *
 * ## v210：修 v209 的「明显卡顿」与「有时硬切」
 *
 * v209 实机反馈：连续跟随基本有了，但**卡顿感很明显、且有时候仍会硬切**。
 * 复盘后确认 v209 自己引入了两个性能问题，另外还有两个更早就存在的状态 bug：
 *
 * 卡顿：
 * 1. ★ **每帧补发放错位置**：`applySurfaceChangesTransaction` 是 WMS 每帧布局入口，
 *    `SurfaceControl.setMatrix/setPosition` 实例方法各自会独立提交一次 SurfaceFlinger
 *    事务；在这里每帧再下发一遍，等于在关键路径上插 2 次 binder 事务，并与广播推帧、
 *    matrix hook 叠加成**三重下发**。且 WMS 真正的 `closeSurfaceTransaction()` 发生在该
 *    方法返回**之后**，这里下发的事务随后还会被 ROM 覆盖，时灵时不灵。
 *    → 本版整体移除；连续跟随交给 `installMatrixHook`（ROM 每帧对有 surface 的窗口
 *    都会调 `setMatrixInTransaction`，v209 已移除其门控，每帧按当前 s 叠加足够连续）。
 * 2. ★ **`pushLog(字符串)` 参数急切求值**：`anim=${desktopAnimating()}` 在节流判断前
 *    就已构造，等于每 16ms 跑一遍 `recentsAnimating()` 的 WMS 反射。→ 改惰性 lambda。
 * 3. 心跳每 120ms 重发**完全相同**的进度，framework 侧全量下发一遍。→ 缩放值去重。
 * 4. `targets` 为空时 `scanTargets(force=true)` 绕过节流，每个广播都全表遍历
 *    `mWindowMap`。→ force 也加 120ms 下限；`scheduleReset` 改为单个循环任务，
 *    不再每 16ms `postDelayed` 一个新 Runnable。
 *
 * 硬切：
 * 1. ★ `pushFrame()` 用 `if (s >= 0.999f) targets.clear()`：`scaleOf(0.01)=0.9992`
 *    已 ≥ 0.999，**下拉刚起步就清空 targets**，重扫到才突然出现缩放；连带
 *    `scheduleReset()` 的 `restoreAll()` 对空 map 空转，收起态变换没被还原。
 *    → 改为只在 `progress <= 0.001f` 时**先 restoreAll 再 clear**，并做一次去重。
 * 2. ★ `refreshConfig()` 在 `getRemotePreferences` 偶发返回 null / 抛错时把 `enabled`
 *    判成 false 并 **`progress = 0f` 强制清零**，500ms 缓存周期内窗口突然弹回原大小。
 *    → 读失败保持上次配置，删掉改 progress 的副作用。
 * 3. 收起态 SystemUI 每个逐帧回调都 `emit(0)`（`publish` 的 delta 检查带 `value>0`
 *    条件，0→0 从不节流），造成广播风暴。→ 完全相同值不重发。
 *
 * ## v211：纠正 v210 的架构误判，恢复连续跟随
 *
 * v210 实机：「卡顿已解决，但只剩硬切 —— 只有 QS **完全下拉**或**完全退出**才一次性
 * 改变窗口大小」。这条症状精确指向**事务时序**：
 *
 * `SurfaceControl.setMatrix/setPosition` 实例方法写的是全局事务。只有在 ROM 的
 * `openSurfaceTransaction → applySurfaceChangesTransaction → closeSurfaceTransaction`
 * **窗口之内**下发，我们的写入才会合并进同一个事务、排在 ROM 之后而不被覆盖。
 * 广播接收器里的 `pushFrame()` 是**独立事务**：下拉期间 ROM 每帧跑布局，随即用
 * identity 覆盖；等 QS 动画停止、ROM 不再刷新窗口矩阵，那一帧才留得住 —— 于是
 * 只有两个端点能看见变化，中间全程不动。
 *
 * v210 为了治卡顿删掉布局帧补发时，依据是「ROM 每帧都会调 setMatrixInTransaction，
 * matrix hook 足够」—— **这个依据是错的**：下拉时应用窗口自身没有矩阵变化，
 * `prepareSurfaceLocked` 会跳过 `setMatrixInTransaction`，matrix hook 根本不触发。
 * v209 的布局帧补发才是连续跟随的真正来源（当时只观察到「卡顿 + 有时硬切」，
 * 并未说完全不跟随），删掉它等于删掉了唯一持续且不被覆盖的下发路径。
 *
 * v211：**恢复布局帧补发，但把 v209 的三重下发收敛成一重** ——
 * 1. 主下发 = `installLayoutFrameHook` 在 `chain.proceed()` 之后、ROM 事务窗口内
 *    对 targets 白名单按当前 progress 每帧一次；
 * 2. `pushFrame()` **不再下发**（广播到达只更新状态 + 惰性日志），消除独立事务与
 *    事务风暴；
 * 3. `installMatrixHook` 保留，仅作「ROM 在别的路径改矩阵」的辅助叠加；
 * 4. v210 的所有减负全部保留：惰性日志、120ms 重扫下限、单循环 reset、
 *    收起态「先 restore 再 clear」、配置读失败保持、SystemUI 重复值不重发。
 *
 * 因此 v211 每帧只有**一次**白名单下发（v209 是三处），既有连续跟随也不该再卡。
 *
 * ## v212：★ 彻底脱离 ROM 帧循环与全局事务（v211 实机「还是没变化」）
 *
 * v211 的实机日志（LSPosed_20261112_203431）把两个前提全部证伪：
 *
 * 1. **布局帧不是每帧**。`event=wsink frame` 13 条确实带连续 p 值
 *    （0.039 / 0.090 / 0.242 / 0.266 / 0.303 / 0.325 / 0.427 / 1.0）、
 *    `targets=1 enabled=true renderer_instance=true`，但相邻两条的**时间间隔是
 *    575ms ~ 7.4s**。本机 Android 11 / SDK 30 / RQ3A 上
 *    `RootWindowContainer#applySurfaceChangesTransaction` 只在 WMS 有窗口层级变更时
 *    调用；QS 下拉是 SystemUI 自己的动画，WMS 不重布局。靠它做「每帧补发」
 *    物理上就不成立 —— 补发频率是每秒一次量级，不是 16ms。
 * 2. **实例方法没有可靠提交**。deprecated `SurfaceControl.setMatrix/setPosition`
 *    实例方法写的是 `sGlobalTransaction`，必须等 ROM 的 `closeTransaction()` 才 apply。
 *    在布局帧 hook 内写入后，本帧已无提交点；只有 QS 动画停止、ROM 不再跑布局时，
 *    最后一次写入才显现 —— 这就是「只有完全下拉 / 完全退出才一次性改变」。
 *
 * 另外日志里 `event=wsink restore result=identity targets=1` 出现在下拉中途
 * （20:33:41.026，紧随 `recv p=0.120` 之后 73ms），`resetRunnable` /
 * `pushFrame()` 里直接 `restoreAll()` 会把缩放瞬间弹回，是第二处硬切源。
 *
 * v212 架构：**framework 侧自己驱动，自己提交，自己平滑**。
 * 1. 单个常驻 `driveRunnable`，`DRIVE_MS=16ms` 自循环，只在
 *    `enabled && (progress>0 || visualProgress>0)` 时运行；
 * 2. 下发改用**显式 `SurfaceControl.Transaction` 构造 → setMatrix/setPosition →
 *    `apply()` 立即提交**，不依赖 `sGlobalTransaction` 是否被 ROM apply、也不依赖
 *    ROM 何时布局；被 ROM 布局帧覆盖后 16ms 内自动补回，肉眼连续；
 * 3. `visualProgress` 对广播 progress 做指数插值，离散广播值变成平滑视觉变化，
 *    收起态也平滑收敛回 identity 后才清 targets —— 上滑不再硬切；
 * 4. `installLayoutFrameHook` 退回纯引用抓取（`purpose=refs_only`），移除其中
 *    的每帧下发，避免不可靠写入 + 事务叠加造成卡顿；
 * 5. `installMatrixHook` 保留 v208 白名单叠加，改走同一条显式 Tx 下发；
 * 6. v208 白名单 / 居中 bx,by、v210 减负（惰性日志、120ms 重扫下限、
 *    配置读失败保持、SystemUI 重复值不重发）、动画优先级全部保留。
 *
 * ## v229：只换「跟踪源」，渲染一字不动
 *
 * 实测确认 v213~v215 的 QS / shade 展开回调 + qsSession / qsCollapseLatch 状态机
 * 合成出来的线性进度不适合驱动应用窗口缩放，要求改回原 0.2.47 的
 * **跟随模糊半径动态下沉**。
 *
 * 新进度值 = ROM `NotificationShadeDepthController$updateBlurCallback$1.doFrame()`
 * 合成的**全局 shade 模糊半径**经 `BlurUtils.ratioOfBlurRadius()` 归一化后的 0..1 值，
 * 即 `WallpaperManager.setWallpaperZoomOut(IBinder,float)` 的 float 入参。它是
 * shadeSpring 弹簧动画的输出，比线性展开比例平滑，收起时天然逐帧递减到 0。
 *
 * 采集点放在 **SystemUI 侧**（该类 `installZoomHook()` 只读 args[1]、先原样 proceed），
 * 仍通过既有的 `ACTION_PROGRESS` 广播送进本类；`noteProgress()` / `pushFrame()` /
 * `driveRunnable` / `visualProgress` / `scaleOf()` / 白名单 / 显式 Transaction
 * 全部保持不变。理由与「绝不抓错局部模糊半径」的论证见
 * `ShadeAppSinkSystemUIHooks` 的 v229 章节与下面 `installSessionHook()` 的注释。
 *
 * 本版**没有**新增或读取任何 `BackgroundBlurDrawable.setBlurRadius(int)`、
 * `BlurUtils.applyBlur(ViewRootImpl,int)`、`ActivatableNotificationView.mHunBlur*`、
 * `QsViewBlur` / `QSTileBaseView` / `ToggleSliderView` 等局部模糊半径。
 */
object FrameworkWindowSink {

    private const val TAG = "Nevis.ShadeSink.Fw"

    private const val CLS_WMS = "com.android.server.wm.WindowManagerService"
    private const val CLS_ROOT = "com.android.server.wm.RootWindowContainer"
    private const val CLS_WS = "com.android.server.wm.WindowState"
    private const val CLS_WSA = "com.android.server.wm.WindowStateAnimator"
    private const val CLS_WSC = "com.android.server.wm.WindowSurfaceController"
    private const val CLS_AR = "com.android.server.wm.ActivityRecord"
    private const val CLS_SESSION = "com.android.server.wm.Session"
    private const val CLS_SURFACE_CONTROL = "android.view.SurfaceControl"
    private const val CLS_TX = "android.view.SurfaceControl\$Transaction"
    private const val MODULE_PACKAGE = "com.Nevkythera.OnyxUIEnhance.Nevis"

    // 进度 / 配置广播常量（与原 0.2.47 smali、SystemUI 侧逐字一致）
    private const val ACTION_PROGRESS = "com.nevkythera.nevis.action.SHADE_SINK_PROGRESS"
    private const val EXTRA_PROGRESS = "shade_sink_progress"
    private const val ACTION_SYNC_CONFIG = "com.nevkythera.nevis.action.SYNC_CONFIG"
    private const val ACTION_SYNC_REQUEST = "com.nevkythera.nevis.action.SYNC_CONFIG_REQUEST"
    private const val EXTRA_KV = "kv"
    private const val PREFS_NAME = "nevis_prefs"

    /**
     * 本模块所有会流向系统进程的自定义广播 action。AMS 的
     * checkBroadcastFromSystem 对「系统 UID 发送的非 protected-broadcast」会打
     * Slog.wtf + new Throwable() 抓栈；开机阶段 LSPosed 日志桥接会转发这些 WTF，
     * 高频时足以压垮 LSP 核心服务。这里统一短路诊断检查，不影响广播投递。
     */
    /**
     * 自有广播统一按前缀短路 AMS `checkBroadcastFromSystem` 的 WTF。
     *
     * 逐项枚举会漏 action（实测崩溃报告里 `HOOK_PONG` 就漏了），每条
     * `Sending non-protected broadcast` WTF 都带 `Caused by: java.lang.Throwable` 堆栈，
     * 开机期会经 LSPosed 日志桥灌进 daemon 的 logd 通道，放大 lspd 的
     * `__vfprintf` / `SplitByLogdChunks` 崩溃。按前缀短路可一次覆盖全部自有 action。
     */
    private const val OWN_BROADCAST_PREFIX = "com.nevkythera.nevis.action."

    private const val BASE_SINK = 0.08f
    private const val MIN_SCALE = 0.7f
    private const val CONFIG_CACHE_MS = 500L
    private const val LOG_THROTTLE_MS = 600L
    /** 推帧日志单独用较短节流，一次下拉能抓到多条不同 p/scale，用于验证「连续跟随」。 */
    private const val PUSH_LOG_THROTTLE_MS = 300L
    /**
     * ★ v215：3000ms → 8000ms，且语义改为「连续 8s **完全没收到任何广播**」才兜底。
     *
     * v214 用 `lastChangeMs`（只在 p>0 时刷新），一旦 SystemUI 发过一条 p=0，
     * 即使心跳仍在跑也会在 3s 后 decay；215 改用 `lastRecvMs`（每条广播都刷新）。
     * SystemUI 心跳 120ms 一拍，8s 静默只可能是 SystemUI 已死，此时归零是正确兜底。
     * 收起永远靠明确 p=0，超时不参与动画。
     */
    private const val PROGRESS_TIMEOUT_MS = 8000L
    private const val SCAN_THROTTLE_MS = 500L
    /** force 重扫的最小间隔：避免 targets 为空时每个广播都全表遍历 mWindowMap。 */
    private const val SCAN_RETRY_MS = 120L
    /** 动画标志连续为真的上限；真实手势动画远短于此，超过即视为 ROM 卡标志，忽略它。 */
    private const val ANIM_STUCK_RELEASE_MS = 2000L
    /** ★ v212：framework 自建驱动循环的帧间隔，与 60Hz 合成节奏对齐。 */
    private const val DRIVE_MS = 16L
    /** ★ v212：视觉进度已收敛（手指停住）后的降频间隔，避免无变化时仍每帧提交事务。 */
    private const val DRIVE_IDLE_MS = 32L
    /** ★ v212：视觉进度向广播进度收敛的系数；0.35 约 3~4 帧跟上，既不滞后也不硬切。 */
    private const val VISUAL_ALPHA = 0.35f
    /** ★ v212：视觉进度收敛阈值，小于它即认为到位。 */
    private const val VISUAL_EPS = 0.002f

    @Volatile private var installed = false
    @Volatile private var moduleRef: YukiModule? = null

    // ---- 运行期状态 ----
    @Volatile private var progress = 0f
    @Volatile private var lastChangeMs = 0L
    /** ★ v215：最近一次收到**任意**广播的时刻（含 p=0）。超时兜底只看它，
     *  不再用只在 p>0 刷新的 lastChangeMs —— 后者会把「发过一次 0 但心跳仍在」
     *  误判成链路断掉。 */
    @Volatile private var lastRecvMs = 0L
    @Volatile private var enabled = false
    @Volatile private var factor = 100
    @Volatile private var configMs = 0L
    /** ★ v214：连续读到 disabled 的次数；≥ 2（间隔 500ms）才真正关闭，防单次误读。 */
    @Volatile private var disabledConfirm = 0
    @Volatile private var lastLogMs = 0L
    @Volatile private var lastRecvLogMs = 0L
    @Volatile private var lastRecvLogValue = -1f
    @Volatile private var lastPushLogMs = 0L
    @Volatile private var lastScanMs = 0L
    @Volatile private var wmsRef: Any? = null
    @Volatile private var rootRef: Any? = null
    @Volatile private var animSinceMs = 0L
    /** v210：整个下拉期间只挂一个循环检查任务，不再每 16ms 新建 Runnable。 */
    @Volatile private var resetScheduled = false
    /** 最近一次下发的缩放值：收起态用来判断是否已还原过，避免重复下发 identity。 */
    @Volatile private var lastAppliedScale = -1f
    /** ★ v212：平滑后的视觉进度，驱动循环按它出帧，广播 progress 只作为目标值。 */
    @Volatile private var visualProgress = 0f
    /** ★ v212：驱动循环是否已在运行，避免重复 post 造成多份循环。 */
    @Volatile private var driving = false
    /** ★ v212：显式 Transaction 下发结果（日志用），首次成功/失败各记录一次。 */
    @Volatile private var txResultLogged = false
    @Volatile private var lastTxOk = false
    /** ★ v215：Tx 日志 1s 节流窗口与窗口内失败次数。 */
    @Volatile private var lastTxLogMs = 0L
    @Volatile private var txFailCount = 0
    @Volatile private var receiverInstalled = false
    /** 动态广播接收器是否注册成功；失败时显式记录，配置判定回落 remote_prefs。 */
    @Volatile private var recvReady = false
    /** 配置状态去重的最后一次输出，避免 `disabled_pending` 每 500ms 重复打印。 */
    @Volatile private var lastCfgState: String? = null
    /** ★ v240：AMS 广播检查短路 hook 的安装状态；失败会延迟重试，避免像 v239 那样静默失效。 */
    @Volatile private var amsHookInstalled = false
    @Volatile private var amsHookAttempts = 0
    /** SYNC_CONFIG 广播推来的配置值，仅当 remote prefs 不可用时兜底。 */
    @Volatile private var syncedEnabled: Boolean? = null
    @Volatile private var syncedFactor: Int? = null

    /** 已捕获的目标表面：key = SurfaceControl 实例（不持有 WindowState）。 */
    private val targets = ConcurrentHashMap<Any, Target>()

    private val handler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * v210：单个可复用的超时检查任务。到期时若期间又有新进度（心跳会刷新
     * lastChangeMs）就自行重排。
     *
     * ★ v212：超时**不再直接 `restoreAll()`**。日志里 `event=wsink restore` 出现在
     * 下拉中途（紧随 `recv p=0.120` 后 73ms），瞬间把缩放弹回 identity 正是「硬切」
     * 的第二来源。现在只把目标进度归零，交给驱动循环把 visualProgress 平滑收敛，
     * 到位后由 `finishDrive()` 统一还原并清 targets。
     */
    private val resetRunnable by lazy {
        Runnable {
            resetScheduled = false
            // ★ v215：看「最后一次收到广播」，而不是「最后一次收到 p>0」。
            // 心跳持续在跑时 lastRecvMs 每 120ms 刷新，永远不会误归零。
            if (SystemClock.elapsedRealtime() - lastRecvMs >= PROGRESS_TIMEOUT_MS) {
                progress = 0f
                startDrive()
                throttledLog(
                    "event=wsink reset result=decay_target0 silent_ms=" +
                        (SystemClock.elapsedRealtime() - lastRecvMs),
                )
            } else {
                scheduleReset()
            }
        }
    }

    /**
     * ★★ v212 **唯一主下发**：framework 侧自建 16ms 驱动循环，单个常驻 Runnable。
     *
     * 不依赖 ROM 什么时候跑 `applySurfaceChangesTransaction`（实机间隔 575ms~7.4s），
     * 也不依赖 `sGlobalTransaction` 会不会被 ROM apply。每帧显式构造
     * `SurfaceControl.Transaction` 并 `apply()` 立即提交；即使被 ROM 的布局帧覆盖，
     * 16ms 后就会补回，肉眼看到的是连续跟随而非端点跳变。
     *
     * `visualProgress` 对广播 progress 做指数插值：离散的广播值变成平滑视觉变化，
     * 收起时也平滑收敛回 0 —— 上滑退出不再硬切。
     */
    private val driveRunnable by lazy {
        object : Runnable {
            override fun run() {
                val target = progress
                val cur = visualProgress
                val next = cur + (target - cur) * VISUAL_ALPHA
                val diff = kotlin.math.abs(target - next)
                val settled = diff < VISUAL_EPS
                visualProgress = if (settled) target else next

                val active = enabled && (target > 0.001f || visualProgress > VISUAL_EPS)
                if (!active) {
                    finishDrive()
                    return
                }

                if (targets.isEmpty()) scanTargets(force = true)
                val s = scaleOf(visualProgress)
                if (targets.isNotEmpty()) {
                    for (t in targets.values) {
                        applySurface(t.surface, t.w, t.h, t.baseX, t.baseY, s)
                    }
                    lastAppliedScale = s
                }
                // 惰性 lambda：anim 的 WMS 反射只在真正写日志（300ms 一次）时求值
                pushLog {
                    "event=wsink drive p=$visualProgress target=$target scale=$s" +
                        " targets=${targets.size} ok_tx=$lastTxOk" +
                        " enabled=$enabled anim=${desktopAnimating()}" +
                        " renderer_instance=${mScSetMatrix != null && mScSetPosition != null}"
                }
                // 手指移动时 16ms 全速跟随；肉眼已收敛后降到 32ms 维持，避免空转提交
                handler.postDelayed(this, if (settled) DRIVE_IDLE_MS else DRIVE_MS)
            }
        }
    }

    /** 启动驱动循环；`driving` 去重，避免多条广播 post 出多份循环。 */
    private fun startDrive() {
        if (driving) return
        driving = true
        handler.removeCallbacks(driveRunnable)
        handler.post(driveRunnable)
    }

    /** 驱动循环收敛结束：统一还原 identity、清空白名单，并把循环标记为已停止。 */
    private fun finishDrive() {
        driving = false
        if (!enabled || progress <= 0.001f) {
            visualProgress = 0f
            if (lastAppliedScale != 1f) {
                val n = targets.size
                restoreAll()
                lastAppliedScale = 1f
                throttledLog("event=wsink drive_stop result=identity targets=$n")
            }
            targets.clear()
        } else {
            visualProgress = progress
        }
    }

    private class Target(
        val surface: Any,
        val w: Int,
        val h: Int,
        val baseX: Float,
        val baseY: Float,
    )

    // ---- 反射句柄 ----
    private var fWindowMap: Field? = null             // WMS.mWindowMap
    private var fWSWinAnimator: Field? = null         // WindowState.mWinAnimator
    private var fWSActivityRecord: Field? = null      // WindowState.mActivityRecord
    private var fWSHasSurface: Field? = null          // WindowState.mHasSurface
    private var fWSAttrs: Field? = null               // WindowState.mAttrs（权威窗口类型来源）
    private var fLpType: Field? = null                // WindowManager.LayoutParams.type
    private var fWSAWin: Field? = null                // WindowStateAnimator.mWin
    private var fWSASurfaceController: Field? = null  // WindowStateAnimator.mSurfaceController
    private var fSessionService: Field? = null        // Session.mService
    private var fRootService: Field? = null           // WindowContainer.mWmService（拿 WMS 引用）
    private var fWscAnimator: Field? = null           // WindowSurfaceController.mAnimator
    private var fWscSurfaceControl: Field? = null     // WindowSurfaceController.mSurfaceControl
    private var fWscSurfaceX: Field? = null           // WindowSurfaceController.mSurfaceX
    private var fWscSurfaceY: Field? = null           // WindowSurfaceController.mSurfaceY
    private var fWscSurfaceW: Field? = null           // WindowSurfaceController.mSurfaceW
    private var fWscSurfaceH: Field? = null           // WindowSurfaceController.mSurfaceH
    private var fWscWindowType: Field? = null         // WindowSurfaceController.mWindowType
    private var mIsActivityTypeHome: Method? = null   // ActivityRecord.isActivityTypeHome()
    private var mGetOwningPackage: Method? = null     // WindowState.getOwningPackage()
    private var mWmsGetRecents: Method? = null        // WMS.getRecentsAnimationController()
    private var fWmsRecents: Field? = null            // WMS.mRecentsAnimationController（兜底）
    private var fRecentsCanceled: Field? = null       // RecentsAnimationController.mCanceled
    private var fRecentsPendingStart: Field? = null   // RecentsAnimationController.mPendingStart

    /** 主下发路径（v204 实机生效）：SurfaceControl 实例方法 setMatrix / setPosition。 */
    private var mScSetMatrix: Method? = null
    private var mScSetPosition: Method? = null
    /** 兜底路径：自建 SurfaceControl.Transaction（仅实例方法不可用时使用）。 */
    private var txCtor: Constructor<*>? = null
    private var mTxSetMatrix: Method? = null
    private var mTxSetPosition: Method? = null
    private var mTxApply: Method? = null

    // ---------------------------------------------------------------- install

    fun install(module: YukiModule, cl: ClassLoader) {
        if (installed) return
        installed = true
        moduleRef = module

        NevisLog.i(TAG, "event=wsink install enter mode=broadcast_push")
        // ★ 必须最先装：开机早期 SystemUI 一启动就可能高频发 ACTION_PROGRESS，
        // 若等 resolveHandles / 窗口 hook 都装完再装 AMS 短路，会留下数秒 WTF 窗口。
        installBroadcastCheckHook(module, cl)
        resolveHandles(cl)
        installSessionHook(module, cl)
        installLayoutFrameHook(module, cl)
        installMatrixHook(module, cl)
        installProgressReceiver(module)

        NevisLog.i(
            TAG,
            "event=wsink install result=" + (if (hasRenderer()) "ok" else "no_renderer") +
                " sc_instance=" + (mScSetMatrix != null && mScSetPosition != null) +
                " tx=" + (txCtor != null && mTxSetMatrix != null && mTxApply != null) +
                " window_map=" + (fWindowMap != null) +
                " wsc_surface=" + (fWscSurfaceControl != null) +
                " attrs_type=" + (fWSAttrs != null && fLpType != null) +
                " legacy_type=" + (fWscWindowType != null) +
                " activity_record=" + (fWSActivityRecord != null) +
                " owning_pkg=" + (mGetOwningPackage != null) +
                " recents=" + (mWmsGetRecents != null || fWmsRecents != null),
        )
    }

    private fun hasRenderer(): Boolean =
        (mScSetMatrix != null && mScSetPosition != null) ||
            (txCtor != null && mTxSetMatrix != null && mTxApply != null)

    private fun resolveHandles(cl: ClassLoader) {
        // 核心字段 + 主下发 API：单独 try，任何一步失败都不影响后面兜底 API 的解析。
        runCatching {
            val wms = cl.loadClass(CLS_WMS)
            val root = cl.loadClass(CLS_ROOT)
            val ws = cl.loadClass(CLS_WS)
            val wsa = cl.loadClass(CLS_WSA)
            val wsc = cl.loadClass(CLS_WSC)
            val ar = cl.loadClass(CLS_AR)
            val session = cl.loadClass(CLS_SESSION)
            val sc = cl.loadClass(CLS_SURFACE_CONTROL)

            fWindowMap = findField(wms, "mWindowMap")
            fWSWinAnimator = findField(ws, "mWinAnimator")
            fWSActivityRecord = findField(ws, "mActivityRecord")
            fWSHasSurface = findField(ws, "mHasSurface")
            // ★ 权威窗口类型：WindowState.mAttrs.type（LayoutParams.type），
            // 壁纸=2013、系统窗口>=2000 都能一眼排除，比 mWindowType 可靠。
            fWSAttrs = findField(ws, "mAttrs")
            fLpType = runCatching {
                cl.loadClass("android.view.WindowManager\$LayoutParams")
                    .getField("type").apply { isAccessible = true }
            }.getOrNull()
            fWSAWin = findField(wsa, "mWin")
            fWSASurfaceController = findField(wsa, "mSurfaceController")
            fSessionService = findField(session, "mService")
            // Android 11 的 WindowContainer 字段名在不同分支是 mWmService / mService，两个都试
            fRootService = findField(root, "mWmService") ?: findField(root, "mService")
            fWscAnimator = findField(wsc, "mAnimator")
            fWscSurfaceControl = findField(wsc, "mSurfaceControl")
            fWscSurfaceX = findField(wsc, "mSurfaceX")
            fWscSurfaceY = findField(wsc, "mSurfaceY")
            fWscSurfaceW = findField(wsc, "mSurfaceW")
            fWscSurfaceH = findField(wsc, "mSurfaceH")
            fWscWindowType = findField(wsc, "mWindowType")

            mIsActivityTypeHome = findMethod(ar, "isActivityTypeHome")
            mGetOwningPackage = findMethod(ws, "getOwningPackage")
            mWmsGetRecents = findMethod(wms, "getRecentsAnimationController")
            fWmsRecents = findField(wms, "mRecentsAnimationController")

            val recents = runCatching {
                cl.loadClass("com.android.server.wm.RecentsAnimationController")
            }.getOrNull()
            if (recents != null) {
                fRecentsCanceled = findField(recents, "mCanceled")
                fRecentsPendingStart = findField(recents, "mPendingStart")
            }

            // ★ 主路径：SurfaceControl 的**实例**方法（不是静态方法，也不是 Transaction）
            // v204 实机用它 + setMatrixInTransaction 叠加，已确认「缩放确实发生了」。
            mScSetMatrix = runCatching {
                sc.getMethod(
                    "setMatrix",
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                ).apply { isAccessible = true }
            }.getOrNull()
            mScSetPosition = runCatching {
                sc.getMethod(
                    "setPosition",
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                ).apply { isAccessible = true }
            }.getOrNull()
        }.onFailure {
            NevisLog.e(TAG, "event=wsink resolve result=fail", it)
        }

        // 兜底：自建 Transaction 的反射句柄，独立 try，失败不影响主路径。
        runCatching {
            val sc = cl.loadClass(CLS_SURFACE_CONTROL)
            val tx = cl.loadClass(CLS_TX)
            txCtor = runCatching { tx.getDeclaredConstructor().apply { isAccessible = true } }.getOrNull()
            mTxSetMatrix = runCatching {
                tx.getDeclaredMethod(
                    "setMatrix", sc,
                    Float::class.javaPrimitiveType, Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType, Float::class.javaPrimitiveType,
                ).apply { isAccessible = true }
            }.getOrNull()
            mTxSetPosition = runCatching {
                tx.getDeclaredMethod(
                    "setPosition", sc,
                    Float::class.javaPrimitiveType, Float::class.javaPrimitiveType,
                ).apply { isAccessible = true }
            }.getOrNull()
            mTxApply = runCatching {
                tx.getDeclaredMethod("apply").apply { isAccessible = true }
            }.getOrNull()
        }.onFailure {
            NevisLog.w(TAG, "event=wsink resolve_tx result=fail err=" + it.javaClass.simpleName)
        }

        NevisLog.i(
            TAG,
            "event=wsink resolve result=ok sc_instance=" +
                (mScSetMatrix != null && mScSetPosition != null) +
                " tx=" + (txCtor != null && mTxSetMatrix != null && mTxApply != null) +
                " wms_ref=" + (fSessionService != null || fRootService != null) +
                " attrs_type=" + (fWSAttrs != null && fLpType != null) +
                " activity_record=" + (fWSActivityRecord != null) +
                " surface_xy=" + (fWscSurfaceX != null && fWscSurfaceY != null),
        )
    }

    /**
     * Session hook **只用来抓 WMS 引用**，绝不读 args[1] 当进度、更不改它。
     * args[1] 是 ROM 壁纸缩放的输入（模糊半径归一化值），203/204 就是在这里和
     * WallpaperManager 调用点篡改它，造成「壁纸层严重错位」。
     *
     * ★ v229：进度源已改为「跟随模糊半径动态下沉」，但采集点放在 **SystemUI 侧**
     * `WallpaperManager.setWallpaperZoomOut(IBinder,float)` 的只读 hook 上，再通过
     * `ACTION_PROGRESS` 广播送进来，本 hook 保持纯引用抓取。原因有二：
     * 1. `Session#setWallpaperZoomOut` 是跨进程入口，Launcher3 的 `DepthController` /
     *    `FallbackDepthController` 也会用桌面景深 `mDepth` 调它；在 system_server 侧
     *    读会抓错来源（原 0.2.47 需靠 `acceptZoomToken()` 过滤 launcher，而该方法在原包
     *    里被 jadx 反编译成抛异常的桩，实际失效）。SystemUI 作用域内该方法全量唯一调用者
     *    就是 `NotificationShadeDepthController$updateBlurCallback$1`（全局 shade blur 合成），
     *    天然排除 toast / HUN / 横幅通知 / QS tile / 亮度条的局部模糊半径。
     * 2. v212 的 16ms 驱动 + 显式 Transaction + visualProgress 插值已被实机确认达标，
     *    换跟踪源不需要碰渲染路径。
     *
     * 因此本 hook 依旧 `chain.proceed()` 原样放行、**绝不读写 args**，壁纸缩放不受任何影响。
     */
    private fun installSessionHook(module: YukiModule, cl: ClassLoader) {
        runCatching {
            val sessionCls = cl.loadClass(CLS_SESSION)
            val m = sessionCls.declaredMethods.firstOrNull {
                it.name == "setWallpaperZoomOut" &&
                    it.parameterTypes.size == 2 &&
                    it.parameterTypes[1] == Float::class.javaPrimitiveType
            } ?: throw IllegalStateException("setWallpaperZoomOut not found")
            m.isAccessible = true
            module.hook(m)
                .setId("nevis_wsink_wmsref")
                .setPriority(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val r = chain.proceed()
                    runCatching {
                        val self = chain.thisObject
                        if (self != null && wmsRef == null) wmsRef = fSessionService?.get(self)
                    }
                    r
                }
            NevisLog.i(TAG, "event=wsink hook target=Session#setWallpaperZoomOut result=ok purpose=wms_ref_only no_arg_mutation")
        }.onFailure {
            NevisLog.e(TAG, "event=wsink hook target=Session#setWallpaperZoomOut result=fail", it)
        }
    }

    /**
     * ★ v212：**退回纯引用抓取**（`purpose=refs_only`），这里不再下发任何变换。
     *
     * v211 把这里当「每帧主下发」，实机日志证伪了两个前提：
     * - `applySurfaceChangesTransaction` 在 QS 下拉期间相邻调用间隔 575ms~7.4s，
     *   根本不是每帧；QS 动画是 SystemUI 自己的，WMS 不重布局。
     * - deprecated `SurfaceControl` 实例方法写 `sGlobalTransaction`，在本方法内写入
     *   后本帧已无提交点，只有 ROM 停止布局时最后一次写入才显现 → 端点硬切。
     *
     * 主下发已移到 `driveRunnable`（16ms 自建循环 + 显式 Transaction.apply()）。
     * 这里只保留 WMS / root 引用抓取与配置刷新，成本与 v210 的 refs_only 一致。
     */
    private fun installLayoutFrameHook(module: YukiModule, cl: ClassLoader) {
        runCatching {
            val root = cl.loadClass(CLS_ROOT)
            val m = root.declaredMethods.firstOrNull {
                it.name == "applySurfaceChangesTransaction" && it.parameterTypes.isEmpty()
            } ?: throw IllegalStateException("applySurfaceChangesTransaction not found")
            m.isAccessible = true
            module.hook(m)
                .setId("nevis_wsink_frame")
                .setPriority(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    runCatching {
                        val self = chain.thisObject
                        if (rootRef == null) rootRef = self
                        if (wmsRef == null && self != null) wmsRef = fRootService?.get(self)
                    }
                    refreshConfig()
                    chain.proceed()
                }
            NevisLog.i(TAG, "event=wsink hook target=RootWindowContainer#applySurfaceChangesTransaction result=ok purpose=refs_only")
        }.onFailure {
            NevisLog.e(TAG, "event=wsink hook target=RootWindowContainer#applySurfaceChangesTransaction result=fail", it)
        }
    }

    /**
     * ★ 关键兜底 hook：ROM 每次给窗口下发变换矩阵后，**只对 targets 白名单里**的表面
     * 再叠一次缩放，防止我们的变换被合成事务覆盖（v204 靠它持续生效）。
     *
     * v208 修复：v207 在这里的 identity 分支调用了**无过滤**的 `registerTarget(self)`，
     * 把 SystemUI / 壁纸 / 导航栏 / 输入法全部登记进 targets，导致整个界面被缩、
     * 壁纸缩小露出大黑边。现在**绝不新增目标**，只做白名单叠加。
     */
    private fun installMatrixHook(module: YukiModule, cl: ClassLoader) {
        runCatching {
            val wsc = cl.loadClass(CLS_WSC)
            val m = wsc.declaredMethods.firstOrNull {
                it.name == "setMatrixInTransaction" &&
                    it.parameterTypes.size == 5 &&
                    it.parameterTypes[0] == Float::class.javaPrimitiveType &&
                    it.parameterTypes[4] == Boolean::class.javaPrimitiveType
            } ?: throw IllegalStateException("setMatrixInTransaction not found")
            m.isAccessible = true
            module.hook(m)
                .setId("nevis_wsink_matrix")
                .setPriority(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val r = chain.proceed()
                    runCatching {
                        val self = chain.thisObject
                        if (self != null && enabled) {
                            // ★ 只认 scanTargets 严格过滤后登记的白名单 surface。
                            // SystemUI / 壁纸 / 导航栏 / 输入法永远不在这里，绝不新增目标。
                            val sc = fWscSurfaceControl?.get(self)
                            val t = if (sc != null) targets[sc] else null
                            if (t != null) {
                                val s = currentScale()
                                if (s < 0.999f) {
                                    applySurface(t.surface, t.w, t.h, t.baseX, t.baseY, s)
                                }
                            }
                        }
                    }
                    r
                }
            NevisLog.i(TAG, "event=wsink hook target=WindowSurfaceController#setMatrixInTransaction result=ok purpose=whitelist_overlay")
        }.onFailure {
            NevisLog.e(TAG, "event=wsink hook target=WindowSurfaceController#setMatrixInTransaction result=fail", it)
        }
    }

    // ------------------------------------------------------------ AMS 日志短路

    /**
     * ★★ v240：短路 AMS [ActivityManagerService.checkBroadcastFromSystem] 对本模块
     * `ACTION_PROGRESS` 广播的 `Slog.wtf("Sending non-protected broadcast ...")` 日志。
     *
     * 实机现象：开启「QS 下拉下沉」后，ActivityManager 每帧刷一条 error 级日志
     * `Sending non-protected broadcast com.nevkythera.nevis.action.SHADE_SINK_PROGRESS
     * from system uid ... pkg com.android.systemui`，下拉时约 60 条/秒，非常烦人。
     *
     * 根因：SystemUI 以系统身份把自定义 action 的广播发给 system_server 包，AMS 的
     * checkBroadcastFromSystem 对「非 protected-broadcast 白名单、调用者是系统应用」的广播
     * 会打 wtf + new Throwable() 抓栈。该方法是**纯诊断**：本机 ROM 的 services.jar smali
     * 已核对，方法体全为 action 白名单比对，命中任一即 return，全部不匹配才落到 wtf；
     * 它不阻塞、不改变广播投递（投递在 broadcastIntentLocked 别处完成）。因此对本 action
     * 直接提前 return 即可消除日志，且**不影响任何进度投递 / 下沉渲染**。
     *
     * 为什么不用「给广播加 FLAG_RECEIVER_FROM_SHELL」取巧：checkBroadcastFromSystem 顶部
     * 确有 `if (getFlags() & 0x400000 != 0) return`（跳过检查），但 services.jar 的
     * broadcastIntentLocked 会校验调用者 UID，非 shell/root 时直接打印
     * `Removing FLAG_RECEIVER_FROM_SHELL because caller is UID ...` 并**剥掉该 flag**，
     * 于是 wtf 照旧、还平白多一条日志。故取巧无效，只能在此短路。
     *
     * 实现要点：
     * 1. hook 装在 system_server 作用域（本方法由 onSystemServerStarting 调用），AMS 在此进程；
     *    本机 ROM 中该方法只有 1 个声明（private，签名固定），按名字取首个即可；
     * 2. 本方法会被系统**每条**广播调用，拦截逻辑保持 O(1)：遍历参数，Intent 比对 action、
     *    String 直接比对，命中即 return null 抑制原方法；其余广播（及任何异常）一律
     *    chain.proceed()。注意签名第 3 个 String 是 callerPackage 而非 action，不能只扫
     *    String，也不能只认 args[0] —— 不同 ROM 参数顺序可能变化；
     * 3. 失败（方法不存在 / hook 异常 / 开机早期 AMS 类未就绪）会延迟重试，并仅记日志降级，
     *    绝不阻断进度或渲染链路。v239 的教训正是「hook 没装上却无人察觉」，故此处加重试 +
     *    成功/失败日志 + attempt 计数，实机可直接查 `wsink ams_hook` 确认是否生效。
     */
    private fun installBroadcastCheckHook(module: YukiModule, cl: ClassLoader) {
        if (amsHookInstalled) return
        amsHookAttempts++
        runCatching {
            val ams = cl.loadClass("com.android.server.am.ActivityManagerService")
            // 不同 ROM 可能存在重载；优先取参数含 Intent 的那个，避免挂到错误签名上。
            val candidates = ams.declaredMethods.filter { it.name == "checkBroadcastFromSystem" }
            val target = candidates.firstOrNull { m ->
                m.parameterTypes.any { Intent::class.java.isAssignableFrom(it) }
            } ?: candidates.firstOrNull()
                ?: throw IllegalStateException("checkBroadcastFromSystem not found in ActivityManagerService")
            target.isAccessible = true
            module.hook(target)
                .setId("nevis_wsink_ams_broadcast_check")
                .setPriority(0x32)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    try {
                        // 遍历全部参数，兼容不同 ROM 的参数顺序：Intent 直接取 action，
                        // String 直接比对，BroadcastRecord 则反射读其 intent 字段。
                        for (a in chain.getArgs()) {
                            if (a == null) continue
                            val act = when (a) {
                                is Intent -> a.action
                                is String -> a
                                else -> {
                                    var c: Class<*>? = a.javaClass
                                    var found: String? = null
                                    while (c != null && found == null) {
                                        val f = runCatching {
                                            c.getDeclaredField("intent").apply { isAccessible = true }
                                        }.getOrNull()
                                        if (f != null) {
                                            found = (runCatching { f.get(a) }.getOrNull() as? Intent)?.action
                                        }
                                        c = c.superclass
                                    }
                                    found
                                }
                            }
                            if (act != null && act.startsWith(OWN_BROADCAST_PREFIX)) return@intercept null
                        }
                    } catch (_: Throwable) {
                        // 任何异常都走原路径，绝不吞掉 AMS 对其他广播的检查。
                    }
                    chain.proceed()
                }
            amsHookInstalled = true
            NevisLog.i(
                TAG,
                "event=wsink ams_hook result=ok attempt=$amsHookAttempts " +
                    "target=ActivityManagerService#checkBroadcastFromSystem",
            )
        }.onFailure {
            NevisLog.w(
                TAG,
                "event=wsink ams_hook result=fail attempt=$amsHookAttempts " +
                    "err=${it.javaClass.simpleName}:${it.message}",
            )
        }
        if (!amsHookInstalled && amsHookAttempts < 50) {
            // 开机早期 AMS 类可能尚未就绪；200ms 快速重试覆盖前 10 秒启动窗口，
            // 尽量让 SystemUI 开始发广播前短路已生效。失败仅日志仍在，绝不阻断进度。
            handler.postDelayed({ installBroadcastCheckHook(module, cl) }, 200L)
        }
    }

    // ------------------------------------------------------------ 广播进度通道

    /**
     * 注册 ACTION_PROGRESS 接收器。沿用 206 实机验证成功的 application context 路径，
     * 启动早期 AMS 未装配完成时经 [SystemServerReady] 等待就绪 + 指数退避，不再同一次
     * 启动流程里连续命中 `IActivityManager.registerReceiverWithFeature` NPE。
     * 非 AMS 错误才尝试 getSystemContext() 兜底；最终失败显式记录 `recvReady=false`。
     */
    private fun installProgressReceiver(module: YukiModule) {
        if (receiverInstalled) return
        SystemServerReady.schedule(
            tag = TAG,
            label = "wsink recv",
            action = {
                val ctx = runCatching {
                    val at = Class.forName("android.app.ActivityThread")
                    val m = at.getDeclaredMethod("currentApplication").apply { isAccessible = true }
                    (m.invoke(null) as? Context)?.applicationContext
                }.getOrNull()
                    ?: throw SystemServerReady.NotReadyException("no_context")
                val filter = IntentFilter().apply {
                    addAction(ACTION_SYNC_CONFIG)
                    addAction(ACTION_PROGRESS)
                }
                val recv = object : BroadcastReceiver() {
                    override fun onReceive(c: Context, intent: Intent) {
                        runCatching {
                            when (intent.action) {
                                ACTION_PROGRESS -> {
                                    val p = intent.getFloatExtra(EXTRA_PROGRESS, 0f)
                                    noteProgress(p)
                                    throttledRecvLog("event=wsink recv p=$p enabled=$enabled", p)
                                }
                                ACTION_SYNC_CONFIG -> {
                                    val b: Bundle? = intent.getBundleExtra(EXTRA_KV)
                                    if (b != null && !b.isEmpty) {
                                        if (b.containsKey(NevisConfig.KEY_QS_APP_WINDOW_SINK)) {
                                            syncedEnabled = b.getBoolean(NevisConfig.KEY_QS_APP_WINDOW_SINK, false)
                                        }
                                        if (b.containsKey(NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR)) {
                                            syncedFactor = b.getInt(NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR, 100)
                                        }
                                        configMs = 0L
                                    }
                                }
                            }
                        }.onFailure {
                            NevisLog.w(TAG, "event=wsink recv result=fail err=${it.javaClass.simpleName}")
                        }
                    }
                }
                runCatching {
                    ctx.registerReceiver(recv, filter)
                    receiverInstalled = true
                    recvReady = true
                    runCatching { ctx.sendBroadcast(Intent(ACTION_SYNC_REQUEST).setPackage(MODULE_PACKAGE)) }
                    NevisLog.i(TAG, "event=wsink recv result=installed src=application")
                }.onFailure { primary ->
                    if (SystemServerReady.isAmsNotReady(primary)) throw primary
                    val sys = runCatching {
                        val at = Class.forName("android.app.ActivityThread")
                        val mt = at.getDeclaredMethod("currentActivityThread").apply { isAccessible = true }
                        val ms = at.getDeclaredMethod("getSystemContext").apply { isAccessible = true }
                        ms.invoke(mt.invoke(null)) as? Context
                    }.getOrNull()
                    val ok = if (sys != null) {
                        runCatching {
                            sys.registerReceiver(recv, filter)
                            receiverInstalled = true
                            recvReady = true
                            runCatching { sys.sendBroadcast(Intent(ACTION_SYNC_REQUEST).setPackage(MODULE_PACKAGE)) }
                            NevisLog.i(TAG, "event=wsink recv result=installed src=system_context")
                            true
                        }.getOrDefault(false)
                    } else false
                    if (!ok) throw primary
                }
            },
            onGiveUp = {
                recvReady = false
                NevisLog.w(TAG, "event=wsink recv result=unavailable fallback=remote_prefs")
            },
        )
    }

    // ------------------------------------------------------------ 进度 → 推帧

    /** 收到一次下拉进度即推一帧（v200 被证实「生效」的关键）。 */
    private fun noteProgress(f: Float) {
        val now = SystemClock.elapsedRealtime()
        val clamped = f.coerceIn(0f, 1f)
        val before = progress
        lastRecvMs = now
        progress = clamped
        if (clamped > 0.001f) {
            // 从「收起」进入「下拉」的那一帧：强制扫一次目标，且**绕过**重扫下限
            // （否则首帧 targets 为空、要等下一个 120ms 窗口才出帧，又变成硬切）。
            if (before <= 0.001f) {
                lastScanMs = 0L
                scanTargets(force = true)
            }
            lastChangeMs = now
        }
        pushFrame()
        scheduleReset()
    }

    /**
     * v210：整个下拉期间只保留**一个**待执行的超时检查任务。
     * v209 每条进度（约 16ms 一次）都 `postDelayed` 一个新 Runnable，1.5s 内会堆近
     * 百个待执行对象；现在用单个循环任务 + `resetScheduled` 去重。
     */
    private fun scheduleReset() {
        if (resetScheduled) return
        resetScheduled = true
        handler.postDelayed(resetRunnable, PROGRESS_TIMEOUT_MS + 32L)
    }

    /**
     * 广播到达 = 更新目标进度 + 确保驱动循环在跑，**不在这里下发任何变换**。
     *
     * ★ v212：收起态**不再立即 `restoreAll()`**。实机日志里下拉中途也会收到 p=0
     * （20:33:41.026 的 `event=wsink restore` 紧随 `recv p=0.120` 后 73ms），
     * 瞬间还原 identity 会把刚推出的缩放弹回，正是「硬切 / 一次性移动」的第二来源。
     * 现在交给 `driveRunnable` 把 `visualProgress` 平滑收敛到 0，到位后由
     * `finishDrive()` 统一还原并清 targets —— 上滑退出也是连续还原。
     */
    private fun pushFrame() {
        refreshConfig()
        if (!enabled) {
            // 开关关闭要立即生效，不等插值收敛。
            if (lastAppliedScale != 1f) {
                val n0 = targets.size
                restoreAll()
                lastAppliedScale = 1f
                throttledLog("event=wsink restore result=disabled targets=$n0")
            }
            targets.clear()
            visualProgress = 0f
            return
        }
        startDrive()
    }

    /** 按窗口基准位置还原 identity，不把位置抹成 0。 */
    private fun restoreAll() {
        for (t in targets.values) {
            applySurface(t.surface, t.w, t.h, t.baseX, t.baseY, 1f)
        }
    }

    /**
     * matrix hook 白名单叠加取用的当前缩放。
     *
     * ★ v209 关键修复：原来这里同样带 `desktopAnimating()` 门控，误判时返回 1f，
     * 叠加不下发，ROM 每帧的 identity 矩阵会把 `pushFrame` 刚下发的缩放**立刻覆盖**
     * —— 这正是「下拉过程中完全不动、下拉完突然出现最终缩放」的直接原因。
     */
    private fun currentScale(): Float {
        refreshConfig()
        if (!enabled) return 1f
        return scaleOf(progress)
    }

    private fun scaleOf(p: Float): Float {
        if (p <= 0.001f) return 1f
        val f = factor.coerceIn(50, 200) / 100f
        return (1f - BASE_SINK * p * f).coerceIn(MIN_SCALE, 1f)
    }

    private fun refreshConfig() {
        val now = SystemClock.elapsedRealtime()
        if (now - configMs < CONFIG_CACHE_MS) return
        configMs = now
        // remote prefs 是 v204 / v206 实机验证过能读到 enabled=true 的通道，优先。
        val prefs = runCatching { moduleRef?.getRemotePreferences(PREFS_NAME) }.getOrNull()
        if (prefs == null) {
            // ★ v210 硬切修复：跨进程 prefs 偶发返回 null / 抛错时**保持上次配置**。
            // v209 在这里把 enabled 判成 false 并 `progress = 0f` 强制清零，于是
            // 500ms 缓存周期内窗口突然弹回原大小、下一轮又恢复 —— 正是「有时候硬切」。
            // 有 SYNC_CONFIG 广播值就用它兜底，否则一律不动状态。
            val se = syncedEnabled
            if (se != null) {
                enabled = se
                factor = syncedFactor ?: factor
            }
            throttledLog("event=wsink cfg result=remote_null keep_enabled=$enabled")
            return
        }
        runCatching {
            // ★ v214：缺省值改用上次状态，key 偶发缺失时不会被冲成 false。
            val on = prefs.getBoolean(NevisConfig.KEY_QS_APP_WINDOW_SINK, enabled)
            val master = prefs.getBoolean("master_switch", true)
            val desired = on && master
            if (desired) {
                enabled = true
                disabledConfirm = 0
                if (lastCfgState != "enabled") {
                    lastCfgState = "enabled"
                    NevisLog.i(TAG, "event=wsink cfg result=enabled recv_ready=$recvReady")
                }
            } else {
                // v210 只防了 prefs == null；prefs 非 null 却偶发读到 false 时，
                // pushFrame() 的 `!enabled` 会立刻 restoreAll()，展开状态下窗口
                // 瞬间弹回原大小。连续两次（间隔 500ms）明确读到 disabled 才关闭。
                disabledConfirm = (disabledConfirm + 1).coerceAtMost(2)
                if (disabledConfirm >= 2) enabled = false
                // ★ 状态收敛：disabled_pending / disabled 各只打一次，状态翻转时再打，
                //   避免 90 秒内 27 次重复输出；同时显式记录动态广播注册状态。
                val state = if (enabled) "disabled_pending" else "disabled"
                if (lastCfgState != state) {
                    lastCfgState = state
                    throttledLog(
                        "event=wsink cfg result=$state confirm=$disabledConfirm " +
                            "keep_enabled=$enabled recv_ready=$recvReady",
                    )
                }
            }
            factor = prefs.getInt(NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR, factor)
        }.onFailure {
            throttledLog(
                "event=wsink cfg result=read_fail keep_enabled=$enabled err=${it.javaClass.simpleName}",
            )
        }
        // ★ 不再有 `if (!enabled) progress = 0f`：配置与进度是两个独立状态。
        // 开关关闭时由 SystemUI 侧 emit(0) 走正常还原流程，不该在这里偷改进度。
    }

    // ------------------------------------------------------------- 动画优先级

    /**
     * 只判 RecentsAnimationController（手势导航 / 最近任务），带 2s 卡死释放。
     * 不判 AppTransition.isRunning()：QS 下拉自身会让它恒为 true。
     *
     * ★ v209：本函数**只用于 `event=wsink frame ... anim=` 日志诊断**，不再参与任何
     * 出帧决策。它读的是 ROM 内部标志，在部分 ROM 的 QS 下拉期间会恒为 true，
     * 拿它当门控就等于把「QS 下拉自己」判成桌面动画（205 的 yield、208 的硬切
     * 都源于此）。真正的动画优先级靠「互斥动作 + progress=0 下发 identity」保证。
     */
    private fun desktopAnimating(): Boolean {
        val anim = recentsAnimating()
        val now = SystemClock.elapsedRealtime()
        if (!anim) {
            animSinceMs = 0L
            return false
        }
        if (animSinceMs == 0L) animSinceMs = now
        if (now - animSinceMs > ANIM_STUCK_RELEASE_MS) {
            throttledLog("event=wsink anim_stuck_release ms=${now - animSinceMs}")
            return false
        }
        return true
    }

    private fun recentsAnimating(): Boolean {
        val wms = wmsRef ?: return false
        val rac = runCatching { mWmsGetRecents?.invoke(wms) }.getOrNull()
            ?: runCatching { fWmsRecents?.get(wms) }.getOrNull()
            ?: return false
        val canceled = runCatching { fRecentsCanceled?.get(rac) as? Boolean }.getOrNull() ?: true
        val pending = runCatching { fRecentsPendingStart?.get(rac) as? Boolean }.getOrNull() ?: true
        return !canceled && !pending
    }

    // ------------------------------------------------------------- 表面收集/下发

    /**
     * 从 WMS.mWindowMap 扫出**前台应用主窗口** —— 这是 targets 白名单的**唯一**填充入口。
     * targets 一旦只含应用窗口，pushFrame / matrix hook / restoreAll 就都不可能误伤
     * SystemUI 或壁纸。
     */
    private fun scanTargets(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        // v210：force 也保留一个最小间隔。v209 里 force 完全绕过节流，targets 一旦
        // 为空就每个广播（约 16ms）全表遍历 mWindowMap + 逐窗口反射，是卡顿源之一。
        val gap = if (force) SCAN_RETRY_MS else SCAN_THROTTLE_MS
        if (now - lastScanMs < gap) return
        lastScanMs = now
        runCatching {
            val wms = wmsRef ?: return
            val map = fWindowMap?.get(wms) as? Map<*, *> ?: return
            var found = 0
            var rejected = 0
            for (value in map.values) {
                val win = value ?: continue
                if ((fWSHasSurface?.get(win) as? Boolean) != true) continue
                val anim = fWSWinAnimator?.get(win) ?: continue
                val wsc = fWSASurfaceController?.get(anim) ?: continue
                if (!isAppWindow(wsc, win)) {
                    rejected++
                    continue
                }
                if (registerTarget(wsc, win)) found++
            }
            val head = "event=wsink scan found=$found rejected=$rejected total=${targets.size}" +
                " wms=${wmsRef != null} type_src=" +
                (if (fWSAttrs != null && fLpType != null) "mAttrs" else "legacy")
            if (found == 0) {
                // 一个目标都没扫到时把可见窗口的 type/包名/有无 ActivityRecord 打出来，
                // 复验时一眼就能判断是过滤过严还是 wmsRef 没就绪。
                val sb = StringBuilder()
                var n = 0
                for (value in map.values) {
                    if (n >= 8) break
                    val win = value ?: continue
                    if ((fWSHasSurface?.get(win) as? Boolean) != true) continue
                    val t = windowTypeOf(win) ?: -1
                    val pkg = runCatching { mGetOwningPackage?.invoke(win) as? String }.getOrNull() ?: "?"
                    val hasAr = runCatching { fWSActivityRecord?.get(win) }.getOrNull() != null
                    sb.append(' ').append(t).append('/').append(pkg)
                        .append(if (hasAr) "/ar" else "/noar")
                    n++
                }
                throttledLog(head + " result=empty visible=$sb")
            } else {
                throttledLog(head)
            }
        }
    }

    /** 防御性二次过滤：即使将来看错了调用点，也不会把非应用窗口塞进 targets。 */
    private fun registerTarget(wsc: Any, win: Any): Boolean {
        if (!isAppWindow(wsc, win)) return false
        val sc = fWscSurfaceControl?.get(wsc) ?: return false
        val w = (fWscSurfaceW?.get(wsc) as? Int) ?: 0
        val h = (fWscSurfaceH?.get(wsc) as? Int) ?: 0
        if (w <= 0 || h <= 0) return false
        val bx = (fWscSurfaceX?.get(wsc) as? Float) ?: 0f
        val by = (fWscSurfaceY?.get(wsc) as? Float) ?: 0f
        targets[sc] = Target(sc, w, h, bx, by)
        return true
    }

    /** 权威窗口类型：WindowState.mAttrs.type（LayoutParams.type）。拿不到返回 null。 */
    private fun windowTypeOf(win: Any): Int? {
        val attrs = fWSAttrs?.get(win) ?: return null
        return runCatching { fLpType?.get(attrs) as? Int }.getOrNull()
    }

    /**
     * 严格判定「应用主窗口」，三道关卡：
     * 1. 窗口类型 ∈ [1,99]（FIRST_APPLICATION_WINDOW..LAST_APPLICATION_WINDOW）。
     *    壁纸 TYPE_WALLPAPER=2013、状态栏/导航栏/通知阴影 >=2000、应用子窗口 >=1000
     *    全部排除；优先用权威的 mAttrs.type，避免 legacy mWindowType 语义不确定。
     * 2. 非桌面 Activity（isActivityTypeHome）。
     * 3. 包名排除 launcher / systemui / wallpaper / inputmethod / quickstep 等系统 UI。
     * 另：两个 type 字段都拿不到时要求必须有 ActivityRecord，避免全盘放行。
     */
    private fun isAppWindow(wsc: Any, win: Any): Boolean {
        // --- 1) 窗口类型 ---
        val authoritative = windowTypeOf(win)
        val legacy = runCatching { fWscWindowType?.get(wsc) as? Int }.getOrNull()
        if (authoritative != null) {
            if (authoritative < 1 || authoritative > 99) return false
        } else if (legacy != null) {
            if (legacy < 1 || legacy > 99) return false
        } else {
            // 两个 type 字段都拿不到：只靠 ActivityRecord 兜底，壁纸/SystemUI 无 ar 会被挡掉
            val ar0 = runCatching { fWSActivityRecord?.get(win) }.getOrNull() ?: return false
            val home0 = runCatching { mIsActivityTypeHome?.invoke(ar0) as? Boolean }.getOrNull()
            if (home0 == true) return false
        }

        // --- 2) 非桌面 Activity（ActivityRecord 拿得到才判，拿不到不误杀应用窗口） ---
        val ar = runCatching { fWSActivityRecord?.get(win) }.getOrNull()
        if (ar != null) {
            val home = runCatching { mIsActivityTypeHome?.invoke(ar) as? Boolean }.getOrNull()
            if (home == true) return false
        }

        // --- 3) 系统 UI / 壁纸 / 输入法包名排除 ---
        val pkg = runCatching { mGetOwningPackage?.invoke(win) as? String }.getOrNull()
        if (pkg != null) {
            val p = pkg.lowercase()
            if (p.contains("launcher") || p.contains("systemui") ||
                p.contains("wallpaper") || p.contains("inputmethod") ||
                p.contains("quickstep") || p.contains("recents") ||
                p.contains("wallpaperpicker") || p.contains("livewallpaper") ||
                p == "android"
            ) return false
        }
        return true
    }

    /**
     * 绕**窗口自身中心**缩放：矩阵以表面左上角为原点，故位置向内收 size*(1-s)/2。
     * 必须叠加窗口基准位置 bx/by（v204 原样，实机验证可出帧）：
     * 收起态还原到 (bx, by)，而不是 (0,0)，否则窗口会跳到左上角。
     * 「不居中」的根因是 v204 把系统窗口也一起缩了造成的整体错位，
     * 本版已用 isAppWindow 把桌面 / SystemUI / 壁纸 / 输入法全部排除。
     */
    private fun applySurface(sc: Any, w: Int, h: Int, bx: Float, by: Float, s: Float) {
        val identity = s >= 0.999f
        val dsdx = if (identity) 1f else s
        val px = if (identity) bx else bx + w * (1f - s) / 2f
        val py = if (identity) by else by + h * (1f - s) / 2f

        // ★★ v212 主路径：显式 Transaction → 写入 → `apply()` **立即提交**。
        // v208~v211 用的 deprecated 实例方法写的是 `sGlobalTransaction`，必须等 ROM
        // `closeTransaction()` 才 apply；v211 实机证明在布局帧 hook 内写入没有可靠
        // 提交点，只有 ROM 停止布局时最后一帧才显现 —— 即「端点硬切」。
        // 显式 Tx 不依赖任何 ROM 时序，被 ROM 布局帧覆盖后 16ms 内由驱动循环补回。
        var txErr: String? = null
        val okTx = runCatching {
            val ctor = txCtor ?: return@runCatching false
            val mm = mTxSetMatrix ?: return@runCatching false
            // setPosition 必须可用：缺了它只缩不放，窗口会偏离中心（v204 的「不居中」）
            val mp = mTxSetPosition ?: return@runCatching false
            val ma = mTxApply ?: return@runCatching false
            val tx = ctor.newInstance() ?: return@runCatching false
            mm.invoke(tx, sc, dsdx, 0f, 0f, dsdx)
            mp.invoke(tx, sc, px, py)
            ma.invoke(tx)
            true
        }.onFailure { txErr = it.javaClass.simpleName }
            .getOrDefault(false)
        logTxResult(okTx, txErr)
        if (okTx) return

        // 兜底：deprecated 实例方法（v204 曾实机出帧，仅当显式 Tx 不可用 / 抛错时）
        runCatching {
            val mm = mScSetMatrix ?: return@runCatching
            val mp = mScSetPosition ?: return@runCatching
            mm.invoke(sc, dsdx, 0f, 0f, dsdx)
            mp.invoke(sc, px, py)
        }
    }

    /**
     * ★ v215：Tx 日志改纯时间节流（1s 一条）+ 失败计数。
     *
     * 旧实现按「成功/失败翻转」打日志，而实机有两个 target 一个每帧抛
     * InvocationTargetException、另一个成功，于是 `ok` 每帧翻转两次 —— 214 日志里
     * 70 条 `fallback_instance` + 70 条 `ok`，16ms 一帧就是每秒上百条日志，
     * 既刷爆 LSPosed 文件日志，也给 system_server 主线程增添无谓负担，
     * 间接放大心跳延迟。这里只收日志，**下发主路径一字不动**。
     */
    private fun logTxResult(ok: Boolean, err: String?) {
        lastTxOk = ok
        if (!ok) txFailCount++
        val now = SystemClock.elapsedRealtime()
        if (now - lastTxLogMs < 1000L) return
        lastTxLogMs = now
        txResultLogged = true
        NevisLog.i(
            TAG,
            "event=wsink tx result=" + (if (ok) "ok" else "fallback_instance") +
                " err=" + (err ?: "none") + " fails_1s=$txFailCount",
        )
        txFailCount = 0
    }

    private fun throttledLog(msg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLogMs < LOG_THROTTLE_MS) return
        lastLogMs = now
        NevisLog.i(TAG, msg)
    }

    /**
     * ★ v215：接收日志「值变化立即打 + 相同值 600ms 一条」。
     * 旧实现 3s 纯时间节流，把 214 那条致命的单发 `p=0` 完全吞掉，直接导致
     * 连续两轮误判根因。任何一次进度翻转现在都必然可见。
     */
    private fun throttledRecvLog(msg: String, value: Float) {
        val now = SystemClock.elapsedRealtime()
        val changed = value != lastRecvLogValue
        if (!changed && now - lastRecvLogMs < LOG_THROTTLE_MS) return
        lastRecvLogMs = now
        lastRecvLogValue = value
        NevisLog.i(TAG, msg)
    }

    /**
     * 推帧日志用 300ms 节流：一次下拉（通常 300~600ms）能抓到多条**不同** p/scale，
     * 用来直接证明「缩放连续跟随下拉程度」，又不会把日志刷爆。
     *
     * ★ v210：参数改为**惰性 lambda**。v209 传的是已拼接好的字符串，
     * `anim=${desktopAnimating()}` 在节流判断之前就求值，导致每 16ms 都跑一遍
     * `recentsAnimating()` 的 WMS 反射 —— 300ms 节流只挡住了写日志，没挡住开销。
     */
    private fun pushLog(msg: () -> String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPushLogMs < PUSH_LOG_THROTTLE_MS) return
        lastPushLogMs = now
        NevisLog.i(TAG, msg())
    }

    // ------------------------------------------------------------------ 反射工具

    private fun findField(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val f = runCatching { c.getDeclaredField(name) }.getOrNull()
            if (f != null) {
                f.isAccessible = true
                return f
            }
            c = c.superclass
        }
        return null
    }

    private fun findMethod(cls: Class<*>, name: String, vararg params: Class<*>): Method? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            val m = runCatching { c.getDeclaredMethod(name, *params) }.getOrNull()
            if (m != null) {
                m.isAccessible = true
                return m
            }
            c = c.superclass
        }
        return null
    }
}

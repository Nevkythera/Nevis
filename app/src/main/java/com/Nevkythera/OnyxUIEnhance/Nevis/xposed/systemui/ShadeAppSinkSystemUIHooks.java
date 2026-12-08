package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookConfigCache;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ShadeAppSinkState;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.RetryCounter;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.RetryRunnable;

/**
 * 【按原 0.2.47 还原】采集 QS 下拉深度，用广播把线性进度送进 system_server。
 *
 * <p>作用域：{@code com.android.systemui}；配置键：{@code qs_app_window_sink}。
 *
 * <h2>为什么必须走广播、不能改 WallpaperManager.setWallpaperZoomOut</h2>
 * 203/204 曾在 {@code WallpaperManager.setWallpaperZoomOut(IBinder, float)} 调用点把 ROM 的
 * 「模糊半径归一化值」替换成线性进度。该参数同时是 ROM 壁纸缩放的输入，改它直接导致
 * **壁纸层严重错位**；而且 204 改成收起态也替换后，缩放范围从「应用界面」扩大到所有窗口。
 * 原 0.2.47 从不碰这个参数，只在自己的广播通道里传进度 —— 这是壁纸不错位的关键。
 *
 * <h2>进度通道（206~215 形态；229 起降级为兜底，见文末 229 章节）</h2>
 * <ol>
 *   <li>{@code NotificationShadeDepthController.onPanelExpansionChanged(float, boolean)} →
 *       {@code shadeExpansion}；{@code NotificationPanelViewController.setQsExpansion(float)} →
 *       {@code qsExpansion}；两者变化即 {@link #publish}。</li>
 *   <li>{@link #publish} 以 16ms 间隔 / 0.003 变化量节流，{@link #emit} 发
 *       {@code ACTION_PROGRESS} 广播（{@code setPackage("android")}）给 system_server。</li>
 *   <li>120ms 心跳持续重发，配合 framework 侧 3000ms 进度有效期，手指停住不会弹回。</li>
 * </ol>
 *
 * <p><b>206 收敛</b>：205 额外挂过 {@code WallpaperManager.setWallpaperZoomOut} 的只读
 * tick，但原包 smali 的 {@code install()} 只有两个展开 hook，且该方法正是 203/204
 * 造成壁纸错位的同一个入口。本版**整体删除**该 hook 及其方法体，进度完全由两个
 * 逐帧回调 + 心跳驱动，回到原 0.2.47 形态。
 *
 * <p><b>229 更新</b>：v205 的 tick 之所以被删，是因为它只把 doFrame 当「逐帧触发器」
 * 重发旧的 {@code max(shade, qs)}，<b>从未读 args[1] 的值</b>。229 重新挂上这个入口
 * 并只读该值，作为主进度源；下面三个展开 hook 与 215 状态机保留为兜底
 * （{@code blurZoomSeen=false} 时才启用）。详见文末 229 章节。
 *
 * <p><b>210 收敛</b>：{@code publish()} 的 delta 节流带了 {@code value > 0.0f} 条件，
 * 导致收起态 {@code 0→0} 从不节流 —— ROM 若每帧回调 {@code onPanelExpansionChanged}，
 * 就是每帧一条跨进程广播打到 system_server 主线程，是 v209「明显卡顿」的来源之一。
 * 本版在节流前增加「完全相同值不重发」；手指停住仍由 120ms 心跳续期。
 *
 * <h2>213：★ 反编译 SystemUI，修「上滑退出 QS 时 QS 完全收起后窗口才开始还原」</h2>
 *
 * 依据 {@code systemui_11_jadx}（本机 Android 11 / SDK 30 / RQ3A，含 Onyx 魔改）：
 *
 * <ol>
 *   <li>{@code NotificationShadeDepthController implements PanelExpansionListener}，
 *       由 {@code NotificationShadeWindowViewController:267} 注册。
 *       {@code PanelViewController#notifyBarPanelExpansionChanged()} 把
 *       {@code getExpansionFractionForListeners()} 分发给它 —— 这是 0..1 归一化值。</li>
 *   <li><b>根因</b>：{@code NotificationPanelViewController#setQsExpansion(float)} 第
 *       1741 行在 QS 收起期间会<b>提前 return</b>：
 *       <pre>
 *       if (mBarState != 0 || mKeyguardShowing || mQsFrame == null
 *               || mQsFrame.getVisibility() != 0
 *               || mNotificationStackScroller == null
 *               || mNotificationStackScroller.getVisibility() == 0) {
 *           return;   // QS 收起时通知列表重新出现 → 命中
 *       }
 *       ...
 *       notifyBarPanelExpansionChanged();   // 1752 行：被跳过
 *       </pre>
 *       QS 收起全过程 {@code onPanelExpansionChanged} 不再回调，{@code shadeExpansion}
 *       被<b>冻结在 1</b>；又因 {@code publish()} 用 {@code max(shade, qs)}，这个冻结的 1
 *       把进度锁死，直到 QS 完全收起、整个面板开始收起才松开 —— 精确对应
 *       「QS 完全收起后，界面才开始缩回原样」。这也解释了下拉为什么是连贯的：
 *       下拉时该 return 不命中，shade 逐帧回调正常。</li>
 *   <li><b>被漏采的权威进度源</b>：{@code setQsExpansion()} 在 return <b>之前</b>的
 *       1710 行无条件调用 {@code updateQsExpansion()}，其 1789 行：
 *       <pre>
 *       float qsExpansionFraction = getQsExpansionFraction();
 *       this.mQs.setQsExpansion(qsExpansionFraction, getHeaderTranslation());
 *       </pre>
 *       ROM 魔改了 QS 插件接口为 {@code QS.setQsExpansion(float f, float f2)}
 *       （AOSP 11 只有一个 float，f2 是 {@code getHeaderTranslation()}），实现在
 *       {@code QSFragment#setQsExpansion(float,float)}，第一个参数正是
 *       {@code getQsExpansionFraction()} = {@code (h-min)/(max-min)}，<b>0..1 归一化</b>。
 *       它在 QS 展开 / 收起全过程逐帧调用，且不受 1741 行提前 return 影响。</li>
 *   <li>{@code setQsExpansion(float)} 的入参是<b>像素高度</b>不是比例：方法内
 *       {@code min = clamp(f, mQsMinExpansionHeight, mQsMaxExpansionHeight)}。
 *       旧 hook 直接 {@code clamp(f, 0, 1)} 是失真取值，不能当进度用。</li>
 * </ol>
 *
 * <b>修复</b>：
 * 1. 新增 {@code QSFragment#setQsExpansion(float,float)} hook，把归一化的
 *    {@code args[0]} 作为权威 QS 进度（{@code qsExpansion}）并记录时间戳；
 * 2. 保留 {@code NPVC#setQsExpansion} hook 作为兜底：先 {@code proceed()} 再反射
 *    {@code getQsExpansionFraction()} / 三个高度字段算归一化值，仅在 QSFragment
 *    hook 未命中时启用，绝不 clamp 像素高度；
 * 3. {@link #computeValue()} 用「新鲜度」合成：QS 活跃期由归一化 QS 值主导，
 *    shade 仅在自身有新鲜回调时参与 {@code max}（下拉语义不变）；QS 收起期间
 *    shade 冻结即被忽略，进度随 QS 逐帧递减；QS 会话刚结束时维持最后进度，
 *    避免切回冻结的 shade=1 造成回弹硬切；
 * 4. 心跳改为重发 {@code lastSentValue}，不再重新算 {@code max} 把进度推回去。
 *
 * <h2>214：★ 修「QS / 通知中心仍展开时，应用界面突然不收缩」</h2>
 *
 * 213 把心跳从「重算 {@code max(shade, qs)}」改成「重发 {@link #lastSentValue}」，
 * 修好了 QS 收起空窗，却也丢掉了 212 自带的自愈能力（展开时 shade 恒 1）。
 * 此时 {@link #lastSentValue} 有一个致命污染源：{@code publish()} 的 disabled 分支
 * 在 {@code switchOn()} 因跨进程 {@code getRemotePreferences} 偶发返回 null 而判 false
 * 时，会 {@code emit(0)} 把 {@link #lastSentValue} 钉成 0。随后
 * {@code qs_hold} 维持这个 0、{@code publish()} 因「完全相同值不重发」直接 return、
 * 心跳因 {@code value > 0} 不成立而停发 —— framework 超时归零，窗口还原且**再也回不来**。
 * 精确对应「没收起 QS、展开状态下有时候突然不收缩」。
 *
 * <b>修复</b>：
 * 1. {@link #masterOn()} / {@link #switchOn()} 改粘性缓存：读失败保持上次值，
 *    只有明确读到合法值才更新，缺省值也用缓存，杜绝偶发误判 false；
 * 2. {@code publish()} 的 disabled 分支要求连续 3 次明确 disabled 才 {@code emit(0)}；
 * 3. 心跳加 {@code finally} 无条件重排 + 全 Throwable 捕获（旧 Runnable 抛一次异常
 *    就永久停摆）；
 * 4. 心跳严格自愈：仅在「{@code lastPublishedValue > 0} 且
 *    shade/qs 都 > 0.9（QS 完全展开态）」而进度却被清零时恢复，排除 QS 收起过程
 *    （qs 递减）与已明确收起（{@code lastPublishedValue} 清零），不破坏上滑动画；
 * 5. framework 侧：进度有效期 1500ms → 3000ms（收起靠明确 p=0，超时只是兜底，
 *    避免 ROM 主线程卡顿误触发）；{@code refreshConfig()} 读到 {@code enabled=false}
 *    需连续 2 次确认，缺省值改用上次状态。
 *
 * <h2>215：★ 推翻 213 新鲜度模型，修「展开状态下突然不收缩」（实机日志定论）</h2>
 *
 * 214 实机日志（{@code LSPosed_20261112_235130.zip}）证明 214 修的方向是错的：
 * <pre>
 * 23:49:15.705  send p=1.0 src=qs+shade      （心跳，send 日志 3s 节流）
 * 23:49:16.868  drive target=0.0             （仅隔 304ms，远小于 3s 超时）
 * 23:49:21.781  reset decay_target0          （节流后才打出的兜底日志）
 * </pre>
 * 即进度是**被一条主动发出的 p=0 清零**的，不是超时归零；那条广播被 3s 的
 * send/recv 日志节流完全吞掉，所以此前两轮都看不到。链路是：QS 展开后手指停住
 * → QSFragment 回调必然停止 → 213 的 250ms {@code qsFresh} 过期 →
 * {@code computeValue()} 退回 {@code shade} 单通道（日志里 4 条 {@code src=shade}
 * 即此状态）→ ROM 任意一次 {@code shade=0} 回调就 {@code emit(0)} →
 * 214 新增的 {@code lastPublishedValue=0} 把心跳自愈依据一并清掉 →
 * 心跳重发 {@code lastSentValue=0} 且 {@code value>0} 不成立而停发 →
 * framework 超时归零，窗口还原且再也回不来。
 *
 * <b>215 修复</b>：
 * 1. {@code computeValue()} 改**持久状态机**：qs/shade 采样后永久有效，只有明确
 *    数值才改变状态。QS 会话中 QS 归一化值唯一权威（静止不失效、shade 瞬时 0
 *    不参与）；qs 明确归零后用 {@code qsCollapseLatch} 屏蔽冻结的 shade=1 防回弹，
 *    shade 也归零时解除；二次下拉立刻解除 latch。彻底删除 250ms 新鲜度判定；
 * 2. 心跳恢复「重算当前权威状态」（212 的自愈语义），不再重发可被污染的
 *    {@code lastSentValue}；删除 {@code heartbeatValue()} 补丁；
 * 3. {@code publish()} 的 disabled 分支不再 {@code emit(0)}，真关闭由心跳唯一的
 *    0 值翻转处理，消除污染源；
 * 4. {@code switchOn()/masterOn()} 单次误读 false 不污染缓存、读到 true 立即恢复
 *    （214 的粘性缓存会把一次误判永久钉死，是「更频繁」的帮凶）；
 * 5. send 日志改「值变化立即打 + 相同值 1s」，附 {@code origin/qs/shade}；
 *    framework 侧 recv 同样改值变化立即打、超时改 8s「完全无广播」兜底、
 *    Tx 日志改 1s 节流消除每帧异常日志风暴。
 *
 * <h2>229：★★ 跟踪源改为「跟随模糊半径动态下沉」（回到原 0.2.47 的信号）</h2>
 *
 * 使用者判断：v213~v215 那套「QS / shade 展开回调 + qsSession / qsCollapseLatch 状态机」
 * 合成出来的线性进度作为**应用窗口缩放的跟踪源并不好**。原 0.2.47 跟的是 ROM 自己
 * 算出来的**全局 shade 模糊半径**，本版改回这个权威信号。
 *
 * <p>ROM 链路（已用 {@code /tmp/su_smali} 与 services 反编译逐行核实）：
 * <pre>
 * NotificationShadeDepthController$updateBlurCallback$1.doFrame()
 *   → p2 = 最终合成的**整数模糊半径**：
 *       0.4 × shadeSpring.radius + 0.6 × shadeAnimation.radius
 *       → max(wakeAndUnlockBlurRadius)
 *       → × (1 − brightnessMirrorSpring.ratio)
 *       → × (1 − notificationLaunch.linearProgress)^2
 *       → max(globalActionsSpring.radius)
 *       → scrimsVisible 时强制 0
 *   → BlurUtils.applyBlur(viewRootImpl, p2)
 *   → p1 = BlurUtils.ratioOfBlurRadius(p2)
 *        = MathUtils.map(minBlurRadius, maxBlurRadius, 0f, 1f, p2)   // 0..1 归一化
 *   → WallpaperManager.setWallpaperZoomOut(shadeWindowToken, p1)      ← ★ 本版 hook 点
 *   → com.android.server.wm.Session#setWallpaperZoomOut(token, p1)    ← 原 0.2.47 读的位置
 *   → WallpaperController#setWallpaperZoomOut(WindowState, p1)
 * </pre>
 * 这个 {@code p1} 比线性展开比例更平滑（shadeSpring 是弹簧动画），且收起时天然
 * 逐帧递减到 0 —— 正是「动态下沉」要的连续跟随，不需要任何状态机去猜会话边界。
 *
 * <p><b>为什么绝不会抓错局部模糊半径</b>：
 * <ol>
 *   <li>SystemUI APK 的 smali 中 {@code setWallpaperZoomOut} 的调用者<b>全量只有
 *       一个</b>：{@code NotificationShadeDepthController$updateBlurCallback$1}；</li>
 *   <li>toast 只有 {@code recents_onboarding_toast_arrow_corner_radius} 这类<b>圆角</b>
 *       资源，根本没有模糊；横幅通知 / HUN 的 {@code mHunBlurDrawable}、
 *       {@code mShadeBlurRadius}、{@code sBlurRadius}、{@code drawHunBlurLayer()}，
 *       QS tile 的 {@code QsViewBlur} / {@code QSTileBaseView}，亮度条
 *       {@code ToggleSliderView}，走的都是
 *       {@code BackgroundBlurDrawable.setBlurRadius(int)}，<b>完全不经过本入口</b>。
 *       本版也<b>不 hook</b> {@code BlurUtils.applyBlur(ViewRootImpl,int)}
 *       （它有 GlobalActionsImpl / StatusBarKeyguardViewManager 等多个调用者，有歧义）；</li>
 *   <li>Launcher3 的 {@code DepthController} / {@code FallbackDepthController} 也会调
 *       {@code WallpaperManager.setWallpaperZoomOut(windowToken, mDepth)}（桌面景深），
 *       并同时 {@code setBackgroundBlurRadius(mDepth × mMaxBlurRadius)}。但那是
 *       <b>另一个进程</b>；本 hook 装在 {@code com.android.systemui} 作用域，
 *       天然看不到。这正是原 0.2.47 要在 framework 侧加
 *       {@code acceptZoomToken()} 过滤 launcher token 的原因 —— 而该方法在原包里
 *       被 jadx 反编译成 {@code UnsupportedOperationException} 桩，实际会抛异常，
 *       原包的 {@code noteProgress} 因此从未执行。</li>
 * </ol>
 *
 * <p><b>与 v205 的本质区别</b>：v205 的 {@code installZoomTick()} 只把这个 doFrame 当
 * 「逐帧触发器」重新 publish 一次旧的 {@code max(shade, qs)}，<b>从未读 args[1] 的值</b>；
 * v206 因此整体删掉它。v229 读的正是这个值本身，才叫「跟随模糊半径」。
 *
 * <p><b>绝不改 args</b>：先原样 {@code chain.proceed()} 让 ROM 完成壁纸缩放，再只读取值。
 * v203/204 篡改这个参数正是「壁纸层严重错位」的根因。
 *
 * <p><b>兜底</b>：若 ROM 未启用 shade blur / zoom hook 未命中（{@code blurZoomSeen=false}），
 * {@link #computeValue()} 自动调整到 v215 的 QS 展开状态机，功能不至于全废。
 *
 * <p><b>不动的部分</b>：framework 侧 {@code FrameworkWindowSink} 的 v212 渲染路径
 * （16ms 驱动 + 显式 Transaction.apply + visualProgress 插值、driveRunnable /
 * finishDrive 状态机、白名单、缩放公式）一字不改 —— 使用者已确认下拉 / 上滑动画达标；
 * 它的 {@code installSessionHook()} 继续保持「只抓 WMS 引用、绝不读 args[1]」，
 * 以便在 framework 侧彻底隔离 Launcher3 的桌面景深调用。
 */
public final class ShadeAppSinkSystemUIHooks {
    private static final String CLS_DEPTH = "com.android.systemui.statusbar.NotificationShadeDepthController";
    private static final String CLS_PANEL = "com.android.systemui.statusbar.phone.NotificationPanelViewController";
    /** 213：ROM 魔改 QS 插件接口的实现类，逐帧接收 0..1 归一化 QS 比例。 */
    private static final String CLS_QS_FRAGMENT = "com.android.systemui.qs.QSFragment";
    /** 229：★ 全局 shade 模糊半径归一化值的唯一出口（SystemUI 进程内唯一调用者）。 */
    private static final String CLS_WALLPAPER_MANAGER = "android.app.WallpaperManager";

    private static final long HEARTBEAT_MS = 120L;
    private static final float MIN_DELTA = 0.003f;
    private static final long MIN_SEND_INTERVAL_MS = 16L;
    /** 213：QS 归一化回调视为「新鲜」的窗口；超出即认为 QS 会话已停。 */
    private static final long QS_FRESH_MS = 250L;
    /** 213：shade 回调的新鲜窗口；QS 收起期间 ROM 跳过该回调，据此识别冻结。 */
    private static final long SHADE_FRESH_MS = 250L;
    private static final String TAG = "Nevis.ShadeSink.SysUI";

    private static volatile Context ctxRef;
    private static volatile boolean installed;
    private static volatile long lastSentMs;
    private static volatile XposedModule moduleRef;
    /** 213 起语义修正为 **0..1 归一化 QS 比例**（旧值曾被写入像素高度 clamp 结果）。 */
    private static volatile float qsExpansion;
    private static volatile float shadeExpansion;
    private static volatile boolean wasEnabled;
    private static volatile float lastSentValue = -1.0f;
    /** 206：发送端诊断日志节流器（3s 一条），用于确认广播确实从 SystemUI 发出。 */
    private static volatile long lastSendLogMs;

    /** 213：QSSetExpansion 归一化值最后更新时刻（elapsedRealtime），0 表示从未采样。 */
    private static volatile long lastQsMs;
    /** 213：shade 回调最后更新时刻，用于识别 ROM 在 QS 收起期间冻结 shade。 */
    private static volatile long lastShadeMs;
    /** 213：QSFragment hook 是否安装成功；失败时 NPVC hook 走反射兜底。 */
    private static volatile boolean qsFragmentHooked;
    /** 213：缓存 NPVC#getQsExpansionFraction() 反射句柄（private 方法，只解析一次）。 */
    private static volatile Method qsFractionMethod;
    /** 213：本次发布的进度来源，写入 send 日志便于实机复验。 */
    private static volatile String valueSrc = "shade";

    /**
     * 214：★ 粘性开关缓存。{@code getRemotePreferences} 是跨进程调用，偶发返回 null /
     * 读到默认值 false；旧 {@link #switchOn()} 此时直接判 false，{@link #publish} 随即
     * {@code emit(0)} 把 {@link #lastSentValue} 钉成 0，展开状态下窗口突然还原且回不来。
     * 读失败一律保持上次值，只有明确读到合法值才更新。
     */
    private static volatile boolean enabledCache = false;
    private static volatile boolean masterCache = true;
    /** 215：remote prefs 连续明确读到 false 的次数；≥ 3 才污染缓存，单次误读不生效。 */
    private static volatile int enabledFalseStreak = 0;
    private static volatile int masterFalseStreak = 0;
    /**
     * 215：★ QS 会话状态机（取代 213 的 250ms 新鲜度时间戳）。
     * QS 展开后手指停住时 QSFragment 回调必然停止，用「时间过期」判定会话结束
     * 会把静止误判成收起，退回不可靠的 shade 单通道 —— 这是「展开状态下突然不收缩」
     * 的真正根因。现在 qsExpansion / shadeExpansion 一旦采样即持久有效，只有**明确
     * 收到 0 值**才改变会话状态。
     */
    private static volatile boolean qsSession = false;
    /** 215：QS 已明确收起，等待 shade 也归零，期间忽略冻结的 shade=1 防回弹。 */
    private static volatile boolean qsCollapseLatch = false;
    /** 215：心跳 / 回调来源标记，写进 send 日志，下一轮可一眼分辨谁改了进度。 */
    private static volatile String emitOrigin = "callback";
    /** 215：send 日志节流：值变化立即打，相同值最多 1s 一条（旧实现 3s 会吞掉致命的 0）。 */
    private static volatile float lastSendLogValue = -1.0f;
    /** 215：心跳异常诊断日志节流。 */
    private static volatile long lastBeatLogMs = 0L;

    /**
     * ★★ 229：ROM 全局 shade 模糊半径的归一化值，应用窗口下沉的**唯一权威进度**。
     * 来源是 {@code WallpaperManager.setWallpaperZoomOut(IBinder,float)} 的 float 入参，
     * 即 {@code BlurUtils.ratioOfBlurRadius(最终合成模糊半径)}。静止时 ROM spring 收敛
     * 不再回调，本值保持不变（窗口保持下沉）；收起时 ROM 逐帧递减到 0（平滑还原）。
     */
    private static volatile float blurZoom = 0.0f;
    /** 229：是否读到过权威模糊半径；为 true 后 {@link #computeValue()} 直接返回它。 */
    private static volatile boolean blurZoomSeen = false;
    /** 229：最近一次读到模糊半径的时刻（诊断用）。 */
    private static volatile long lastZoomMs = 0L;
    /** 229：zoom hook 是否安装成功，写入安装日志便于实机复验。 */
    private static volatile boolean zoomHooked = false;

    public static final ShadeAppSinkSystemUIHooks INSTANCE = new ShadeAppSinkSystemUIHooks();

    private ShadeAppSinkSystemUIHooks() {
    }

    // ------------------------------------------------------------ 进度发布

    /** 记录并发送一次进度。 */
    public final void emit(XposedModule module, float value) {
        emit(module, value, "callback");
    }

    /** 215：带来源标记，心跳与回调在日志里可区分。 */
    private final void emit(XposedModule module, float value, String origin) {
        lastSentMs = SystemClock.elapsedRealtime();
        lastSentValue = value;
        emitOrigin = origin;
        send(module, value);
    }

    /**
     * 按原包节流策略发布当前下拉比例。
     * 中间值按 16ms / 0.003 节流；到 0 或 1 时立即发一次，保证收起/全展开不丢帧。
     */
    private final void publish(XposedModule module) {
        if (!masterOn() || !switchOn()) {
            // ★ 215：这里**绝不** emit(0)。213/214 的 disabled 分支曾因跨进程 prefs
            // 偶发误读而 emit(0)，把 lastSentValue 钉成 0，是「展开态突然不收缩」
            // 的污染源之一。真关闭时由心跳统一发一次明确的 0，路径唯一且可诊断。
            wasEnabled = false;
            return;
        }
        wasEnabled = true;
        // 【229】主进度源是 ROM 全局 shade 模糊半径归一化值（跟随弹簧动画，逐帧平滑）；
        // blurZoomSeen=false 时才调整到【215】QS/shade 持久状态机作兜底。
        float value = computeValue();
        // 【210】完全相同的值不重发。原逻辑的 delta 检查带 `value > 0.0f` 条件，
        // 收起态 0→0 从不节流；ROM 若每帧回调 onPanelExpansionChanged，就会变成
        // 每帧一条跨进程广播（system_server 主线程 onReceive），是 v209 卡顿源之一。
        // 手指停住时仍由 startHeartbeat() 每 120ms 重发，framework 侧不会超时归零。
        if (value == lastSentValue) return;
        long now = SystemClock.elapsedRealtime();
        if ((value != 0.0f || lastSentValue == 0.0f)
                && (value != 1.0f || lastSentValue == 1.0f)) {
            if (now - lastSentMs < MIN_SEND_INTERVAL_MS) return;
            if (value > 0.0f && Math.abs(value - lastSentValue) < MIN_DELTA) return;
        }
        emit(module, value);
    }

    /**
     * ★★ 215：进度合成 —— **持久状态机**，彻底移除 213 的 250ms 新鲜度时间戳。
     *
     * <p><b>214 为什么更频繁（实机日志定论）</b>：QS 完全展开后手指停住，
     * {@code QSFragment#setQsExpansion} 必然停止回调，250ms 后 {@code qsFresh}
     * 过期，{@code computeValue()} 退回 {@code shade} 单通道（日志中多次出现
     * {@code src=shade} 即此状态）。此时 ROM 任意一次 {@code shade=0} 回调都会
     * {@code emit(0)}，214 又把 {@code lastPublishedValue} 一并清零，心跳自愈依据
     * 消失 → 心跳停发 → framework 超时归零 → 窗口还原且再不恢复。
     * 日志里 {@code 23:49:15.705 target=1.0} → {@code 23:49:16.868 target=0.0}
     * 仅隔 304ms，远小于 3s 超时，证明是**主动发 0** 而非超时；那条 p=0 广播
     * 被 3s 的 send/recv 日志节流完全吞掉，所以此前几轮都看不到。
     *
     * <p><b>215 语义</b>（qs/shade 采样后持久有效，只有明确数值才改变状态）：
     * <ol>
     *   <li>{@code qs > 0} → QS 会话中，QS 归一化值<b>唯一权威</b>。下拉/上滑/静止
     *       全程连续；shade 冻结在 1 或瞬时回调 0 都不参与，永不误清零；</li>
     *   <li>{@code qs} 明确归零（QS 收起完成）→ 置 {@code qsCollapseLatch}，
     *       期间返回 0 并<b>忽略冻结的 shade=1</b>，避免 213 修掉的回弹硬切；
     *       shade 也明确降到 0 时解除 latch，回到纯通知面板语义；</li>
     *   <li>latch 期间 qs 重新 &gt; 0→ 立即解除，不卡死；</li>
     *   <li>从未展开过 QS（{@code qsSession=false}）→ 回到 {@code shade}，
     *       纯通知面板下拉行为不变。</li>
     * </ol>
     */
    private final float computeValue() {
        // ★★ 229：跟随模糊半径 —— ROM 已把 shadeSpring / shadeAnimation / wakeAndUnlock /
        // brightnessMirror / notificationLaunch / globalActions / scrimsVisible 全部合成
        // 成最终模糊半径并归一化。它比线性展开比例更平滑（弹簧动画），且收起时天然
        // 逐帧递减到 0，不需要 qsSession / qsCollapseLatch 去猜会话边界。
        if (blurZoomSeen) {
            valueSrc = "blur_radius";
            return clamp(blurZoom, 0.0f, 1.0f);
        }
        // 兜底：ROM 未启用 shade blur / zoom hook 未命中时，调整到 215 的 QS 展开状态机。
        float qs = clamp(qsExpansion, 0.0f, 1.0f);
        float shade = clamp(shadeExpansion, 0.0f, 1.0f);

        // ① QS 展开中 / 保持展开：QS 值权威，静止不失效。
        if (qs > 0.001f) {
            qsCollapseLatch = false;
            qsSession = true;
            valueSrc = "qs";
            return qs;
        }
        // ② QS 已明确收起：等 shade 也归零，期间屏蔽冻结的 shade=1。
        if (qsCollapseLatch) {
            if (shade <= 0.001f) qsCollapseLatch = false;
            valueSrc = "qs_collapse_hold";
            return 0.0f;
        }
        // ③ qs 从 >0 明确变为 0：进入收起锁存。
        if (qsSession) {
            qsSession = false;
            qsCollapseLatch = true;
            valueSrc = "qs_collapse_hold";
            return 0.0f;
        }
        // ④ 纯通知面板下拉（本次从未展开 QS）。
        valueSrc = "shade";
        return shade;
    }

    /**
     * ★ 213 兜底：把 {@code NPVC#setQsExpansion} 的**像素高度**换算成 0..1。
     * 优先反射 ROM 自带的 {@code getQsExpansionFraction()} = (h-min)/(max-min)；
     * 反射不可用时用三个高度字段自行计算；都失败返回 -1（本次不更新 QS 进度）。
     * 仅在 QSFragment hook 未命中时启用。
     */
    private final float readQsFraction(Object panel) {
        if (panel == null) return -1.0f;
        try {
            if (qsFractionMethod == null) {
                Class<?> c = panel.getClass();
                while (c != null && c != Object.class) {
                    try {
                        qsFractionMethod = c.getDeclaredMethod("getQsExpansionFraction");
                        break;
                    } catch (Throwable ignored) {
                        c = c.getSuperclass();
                    }
                }
                if (qsFractionMethod != null) qsFractionMethod.setAccessible(true);
            }
            if (qsFractionMethod != null) {
                Object v = qsFractionMethod.invoke(panel);
                if (v instanceof Number) return clamp(((Number) v).floatValue(), 0.0f, 1.0f);
            }
        } catch (Throwable ignored) {
            // 落到字段兜底
        }
        try {
            Field fh = findField(panel.getClass(), "mQsExpansionHeight");
            Field flo = findField(panel.getClass(), "mQsMinExpansionHeight");
            Field fhi = findField(panel.getClass(), "mQsMaxExpansionHeight");
            if (fh != null && flo != null && fhi != null) {
                float h = ((Number) fh.get(panel)).floatValue();
                float lo = ((Number) flo.get(panel)).floatValue();
                float hi = ((Number) fhi.get(panel)).floatValue();
                if (hi > lo) return clamp((h - lo) / (hi - lo), 0.0f, 1.0f);
            }
        } catch (Throwable ignored) {
            // 两个通道都拿不到，本次跳过
        }
        return -1.0f;
    }

    private Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private final void send(XposedModule module, float value) {
        Context ctx = ctxRef;
        if (ctx == null) {
            // 【206】ctx 为空是「进度一条都发不出去」的静默失败，必须可见。
            long n = SystemClock.elapsedRealtime();
            if (n - lastSendLogMs >= 3000L) {
                lastSendLogMs = n;
                HookLog.INSTANCE.w(module, TAG,
                        "event=shade_sink_sysui result=send_fail reason=no_context p=" + value);
            }
            return;
        }
        // ★ v239 回归修复：广播是本功能**唯一可靠的跨进程进度通道**，必须恢复。
        //   v238 曾误判「framework 侧 Session#setWallpaperZoomOut 每帧都能独立拿到同一个
        //   值」而整体删除广播；但 229 章节已写明：只有 ROM 启用 shade blur 时
        //   WallpaperManager.setWallpaperZoomOut 才会逐帧调用；blurZoomSeen=false 的 ROM
        //   走 QS/shade 展开状态机，进度只能靠这条广播送进 system_server。砍掉广播等于
        //   砍掉这些 ROM 的全部进度 → QS 下拉下沉完全不生效（本次回归）。
        //
        //   卡顿根因不是广播本身，而是 AMS.checkBroadcastFromSystem() 对每条非保护广播
        //   new Throwable() 抓栈。framework 侧已新增 installBroadcastCheckHook() 对本
        //   action 短路该检查，因此恢复广播不会重现日志风暴 / 拖拽卡顿。
        try {
            ctx.sendBroadcast(new Intent(ShadeAppSinkState.ACTION_PROGRESS)
                    .setPackage(ShadeAppSinkState.SYSTEM_SERVER_PACKAGE)
                    .putExtra(ShadeAppSinkState.EXTRA_PROGRESS, value));
            // 【215】值变化立即打，相同值最多 1s 一条。
            long n = SystemClock.elapsedRealtime();
            boolean changed = value != lastSendLogValue;
            if (changed || n - lastSendLogMs >= 1000L) {
                lastSendLogMs = n;
                lastSendLogValue = value;
                HookLog.INSTANCE.i(module, TAG,
                        "event=shade_sink_sysui result=send p=" + value
                                + " src=" + valueSrc + " origin=" + emitOrigin
                                + " blur=" + blurZoom + " zoomSeen=" + blurZoomSeen
                                + " qs=" + qsExpansion + " shade=" + shadeExpansion
                                + " target=android");
            }
        } catch (Throwable t) {
            HookLog.INSTANCE.w(module, TAG,
                    "event=shade_sink_sysui result=send_fail err=" + t.getClass().getSimpleName());
        }
    }

    /**
     * ★★ 215：心跳恢复 212 的「重算当前权威状态」自愈语义，但基于 215 的持久状态机。
     *
     * <p>213/214 重发 {@link #lastSentValue}，本质是把一个可被 {@code emit(0)} 污染的
     * 变量当成状态源 —— 一旦污染，心跳自己就把污染值反复重发（或干脆停发），永远
     * 无法自愈。215 改为每拍重新 {@link #computeValue()}：QS 展开静止时
     * {@code qsExpansion} 持久为 1，心跳恒定发 1；只有 QS 明确收起才会递减到 0。
     * 因此不再需要 {@code lastPublishedValue} / {@code heartbeatValue()} 那套补丁。
     *
     * <p>发送策略：值发生翻转（含明确归零）立即发一次；展开态持续每 120ms 保活；
     * 收起态 0→0 不重发，避免 v209 那种每帧跨进程广播风暴。开关确实关闭时由
     * {@code value=0} 的翻转统一发一次明确的 0，窗口正常还原、路径唯一可诊断。
     * {@code finally} 无条件重排，一次异常不会让心跳永久停摆。
     */
    private void startHeartbeat() {
        final Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    XposedModule module = moduleRef;
                    if (module != null) {
                        boolean on = masterOn() && switchOn();
                        float value = on ? computeValue() : 0.0f;
                        boolean changed = value != lastSentValue;
                        if (changed || value > 0.0f) {
                            emit(module, value, "heartbeat");
                        }
                        if (changed && !on) {
                            long n = SystemClock.elapsedRealtime();
                            if (n - lastBeatLogMs >= 3000L) {
                                lastBeatLogMs = n;
                                HookLog.INSTANCE.i(module, TAG,
                                        "event=shade_sink_sysui result=disabled_emit0"
                                                + " qs=" + qsExpansion + " shade=" + shadeExpansion);
                            }
                        }
                    }
                } catch (Throwable t) {
                    long n = SystemClock.elapsedRealtime();
                    if (n - lastBeatLogMs >= 3000L) {
                        lastBeatLogMs = n;
                        XposedModule module = moduleRef;
                        if (module != null) {
                            HookLog.INSTANCE.w(module, TAG,
                                    "event=shade_sink_sysui result=beat_err err="
                                            + t.getClass().getSimpleName());
                        }
                    }
                } finally {
                    handler.postDelayed(this, HEARTBEAT_MS);
                }
            }
        }, HEARTBEAT_MS);
    }

    // ------------------------------------------------------------ 配置 / Context

    /**
     * 214：粘性读取。{@code HookConfigCache}（SYNC_CONFIG 广播填充）优先；remote prefs
     * 只在**成功返回**时更新缓存；返回 null / 抛错一律保持上次值。
     * 旧实现 {@code prefs != null && prefs.getBoolean(..., false)} 在读失败时判 false，
     * 是「展开状态下突然不收缩」的触发点。
     */
    public final boolean masterOn() {
        HookConfigCache cache = HookConfigCache.INSTANCE;
        // SYNC_CONFIG 广播值是明确的、可信的配置，直接采用。
        if (cache.contains("master_switch")) {
            masterCache = cache.getBoolean("master_switch", masterCache);
            return masterCache;
        }
        SharedPreferences prefs = remotePrefs();
        if (prefs != null) {
            boolean v = prefs.getBoolean("master_switch", masterCache);
            if (v) {
                masterCache = true;
                masterFalseStreak = 0;
            } else if (++masterFalseStreak >= 3) {
                // ★ 215：单次偶发误读 false 不污染缓存；读到 true 立刻恢复。
                // 214 的粘性缓存会把一次误判永久钉死，反而是「更频繁」的帮凶。
                masterCache = false;
            }
        }
        return masterCache;
    }

    public final boolean switchOn() {
        HookConfigCache cache = HookConfigCache.INSTANCE;
        ShadeAppSinkState state = ShadeAppSinkState.INSTANCE;
        if (cache.contains(state.getKEY_ENABLED())) {
            enabledCache = cache.getBoolean(state.getKEY_ENABLED(), enabledCache);
            return enabledCache;
        }
        SharedPreferences prefs = remotePrefs();
        if (prefs != null) {
            boolean v = prefs.getBoolean(state.getKEY_ENABLED(), enabledCache);
            if (v) {
                enabledCache = true;
                enabledFalseStreak = 0;
            } else if (++enabledFalseStreak >= 3) {
                enabledCache = false;
            }
        }
        return enabledCache;
    }

    private final SharedPreferences remotePrefs() {
        try {
            XposedModule module = moduleRef;
            return module != null ? module.getRemotePreferences("nevis_prefs") : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private void resolveContext(XposedModule module) {
        // 共享桩：RetryRunnable 会回调 resolveContext$tryResolve，签名必须保持。
        resolveContext$tryResolve(module, new RetryCounter(), new Handler(Looper.getMainLooper()));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final void resolveContext$tryResolve(XposedModule module, RetryCounter counter, Handler handler) {
        Application app = null;
        try {
            Object o = Class.forName("android.app.ActivityThread")
                    .getDeclaredMethod("currentApplication", (Class[]) null)
                    .invoke(null, (Object[]) null);
            if (o instanceof Application) app = (Application) o;
        } catch (Throwable ignored) {
            // 开机早期 Application 尚未就绪，走重试
        }
        if (app != null) {
            ctxRef = app.getApplicationContext();
            HookLog.INSTANCE.i(module, TAG,
                    "event=shade_sink_sysui result=context_ok attempt=" + counter.f3792d);
            return;
        }
        int attempt = ++counter.f3792d;
        if (attempt <= 20) {
            handler.postDelayed(new RetryRunnable(module, counter, handler), 500L);
        } else {
            HookLog.INSTANCE.w(module, TAG,
                    "event=shade_sink_sysui result=fail reason=no_application");
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$0$0(ShadeAppSinkSystemUIHooks self, XposedModule module,
                                                   XposedInterface.Chain chain) throws Throwable {
        List<Object> args = chain.getArgs();
        Object a0 = args.isEmpty() ? null : args.get(0);
        // 【213】用 Number 而非 Float：原始类型装箱类型在不同框架实现下不一定恰是 Float，
        // 只认 Float 会让本通道静默恒 0。同时记录回调时间戳供 computeValue() 判新鲜度。
        if (a0 instanceof Number) {
            shadeExpansion = clamp(((Number) a0).floatValue(), 0.0f, 1.0f);
            lastShadeMs = SystemClock.elapsedRealtime();
        }
        self.publish(module);
        return chain.proceed();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$2$0(ShadeAppSinkSystemUIHooks self, XposedModule module,
                                                   XposedInterface.Chain chain) throws Throwable {
        // ★ 213：必须先 proceed()，让 ROM 更新 mQsExpansionHeight / visibility，
        // 反射读到的才是本帧真实值。旧实现在 proceed() 前把 args[0] 的**像素高度**
        // clamp 到 0..1，任何 >1px 的高度都变成 1.0，进度源完全失真。
        Object ret = chain.proceed();
        if (!qsFragmentHooked) {
            float q = self.readQsFraction(chain.getThisObject());
            if (q >= 0.0f) {
                qsExpansion = q;
                lastQsMs = SystemClock.elapsedRealtime();
            }
        }
        self.publish(module);
        return ret;
    }

    /**
     * ★ 213：QSFragment#setQsExpansion(float,float) —— ROM 魔改 QS 插件接口的实现。
     * args[0] = {@code NPVC#getQsExpansionFraction()} 的 0..1 归一化值，
     * 由 updateQsExpansion() 逐帧调用，且不受 setQsExpansion() 1741 行提前 return 影响，
     * 因此 QS 上滑收起全过程都有连续进度。这是本版修复的核心采集点。
     */
    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$3$0(ShadeAppSinkSystemUIHooks self, XposedModule module,
                                                   XposedInterface.Chain chain) throws Throwable {
        List<Object> args = chain.getArgs();
        Object a0 = args.isEmpty() ? null : args.get(0);
        if (a0 instanceof Number) {
            qsExpansion = clamp(((Number) a0).floatValue(), 0.0f, 1.0f);
            lastQsMs = SystemClock.elapsedRealtime();
        }
        self.publish(module);
        return chain.proceed();
    }

    /**
     * ★★ 229：唯一权威采集点 ——
     * {@code WallpaperManager.setWallpaperZoomOut(IBinder, float)} 的 float 入参。
     *
     * <p>该 float 是 ROM {@code NotificationShadeDepthController$updateBlurCallback$1.doFrame()}
     * 把<b>全局 shade 模糊半径</b>合成后经 {@code BlurUtils.ratioOfBlurRadius()} 归一化
     * 的结果（详见类注释的 ROM 链路）。SystemUI 进程内调用者全量唯一，因此绝不会是
     * toast 圆角、HUN / 横幅通知、QS tile、亮度条或桌面景深的局部模糊半径。
     *
     * <p>与 v205 {@code installZoomTick()} 的本质区别：v205 只拿它当逐帧触发器重发旧的
     * {@code max(shade, qs)}，从未读 args[1]；这里读的正是这个值本身。
     *
     * <p><b>绝不改 args</b>：先原样 {@code chain.proceed()} 让 ROM 完成壁纸缩放，
     * 再只读取值。v203/204 篡改参数正是「壁纸层严重错位」的根因；本回调全程包在
     * try/catch 里，任何异常都不影响 ROM 原路径。
     */
    /* JADX INFO: Access modifiers changed from: private */
    public static final Object install$lambda$4$0(ShadeAppSinkSystemUIHooks self, XposedModule module,
                                                   XposedInterface.Chain chain) throws Throwable {
        // 与原 0.2.47 的 installSessionHook$lambda$4$0 同序：先只读记录参数，
        // 再原样 proceed()，最后才处理进度。绝不修改 args。
        Float zoom = null;
        try {
            List<Object> args = chain.getArgs();
            Object a1 = args.size() > 1 ? args.get(1) : null;
            // 用 Number 而非 Float：原始类型装箱类型在不同框架实现下不一定恰是 Float。
            if (a1 instanceof Number) {
                zoom = clamp(((Number) a1).floatValue(), 0.0f, 1.0f);
            }
        } catch (Throwable ignored) {
            // 只读通道，异常绝不外溢
        }
        Object ret = chain.proceed();
        if (zoom != null) {
            try {
                self.noteBlurZoom(module, zoom);
            } catch (Throwable ignored) {
                // 采集异常不得影响 ROM 原路径
            }
        }
        return ret;
    }

    /** 229：记录 ROM 模糊半径归一化值并触发一次发布（走 215 的节流 / 去重 / 广播）。 */
    private final void noteBlurZoom(XposedModule module, float zoom) {
        blurZoom = zoom;
        blurZoomSeen = true;
        lastZoomMs = SystemClock.elapsedRealtime();
        publish(module);
    }

    // ------------------------------------------------------------ 安装

    private Method findMethod(Class<?> cls, String name, Class<?>... params) {
        while (cls != null && !cls.equals(Object.class)) {
            try {
                Method m = cls.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }

    /**
     * 229：★ 模糊半径只读 hook（主进度源）+ 三个 QS / shade 展开 hook（兜底）
     * + 广播心跳；framework 渲染侧完全不动。
     */
    public final void install(final XposedModule module, ClassLoader classLoader) {
        if (installed) return;
        installed = true;
        moduleRef = module;

        int hooked = 0;
        try {
            Class<?> depthController = classLoader.loadClass(CLS_DEPTH);
            Method onExpansion = findMethod(depthController, "onPanelExpansionChanged", Float.TYPE, Boolean.TYPE);
            if (onExpansion == null) {
                HookLog.INSTANCE.w(module, TAG,
                        "event=shade_sink_sysui result=skip reason=depth_method_not_found");
            } else {
                module.hook(onExpansion)
                        .setId("shade_sink_depth_expansion")
                        .setPriority(50)
                        .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                        .intercept(new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                                return ShadeAppSinkSystemUIHooks.install$lambda$0$0(
                                        ShadeAppSinkSystemUIHooks.INSTANCE, module, chain);
                            }
                        });
                hooked++;
            }
        } catch (Throwable t) {
            HookLog.INSTANCE.w(module, TAG,
                    "event=shade_sink_sysui result=depth_fail err=" + t.getClass().getSimpleName());
        }

        try {
            Class<?> panelController = classLoader.loadClass(CLS_PANEL);
            Method setQsExpansion = findMethod(panelController, "setQsExpansion", Float.TYPE);
            if (setQsExpansion == null) {
                HookLog.INSTANCE.w(module, TAG,
                        "event=shade_sink_sysui result=skip reason=qs_method_not_found");
            } else {
                module.hook(setQsExpansion)
                        .setId("shade_sink_qs_expansion")
                        .setPriority(50)
                        .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                        .intercept(new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                                return ShadeAppSinkSystemUIHooks.install$lambda$2$0(
                                        ShadeAppSinkSystemUIHooks.INSTANCE, module, chain);
                            }
                        });
                hooked++;
            }
        } catch (Throwable t) {
            HookLog.INSTANCE.w(module, TAG,
                    "event=shade_sink_sysui result=qs_fail err=" + t.getClass().getSimpleName());
        }

        // ★ 213：QS 归一化进度主采集点。失败必须显式记录，否则 NPVC hook 会自动
        // 切到反射兜底，实机日志也能一眼看出走的是哪条路径。
        try {
            Class<?> qsFragment = classLoader.loadClass(CLS_QS_FRAGMENT);
            Method setQsExpansion2 = findMethod(qsFragment, "setQsExpansion", Float.TYPE, Float.TYPE);
            if (setQsExpansion2 == null) {
                HookLog.INSTANCE.w(module, TAG,
                        "event=shade_sink_sysui result=skip reason=qs_fragment_method_not_found");
            } else {
                module.hook(setQsExpansion2)
                        .setId("shade_sink_qs_fraction")
                        .setPriority(50)
                        .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                        .intercept(new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                                return ShadeAppSinkSystemUIHooks.install$lambda$3$0(
                                        ShadeAppSinkSystemUIHooks.INSTANCE, module, chain);
                            }
                        });
                qsFragmentHooked = true;
                hooked++;
            }
        } catch (Throwable t) {
            HookLog.INSTANCE.w(module, TAG,
                    "event=shade_sink_sysui result=qs_fragment_fail err=" + t.getClass().getSimpleName());
        }

        // ★★ 229：主进度源。v206 删掉的是 205「只触发 publish、不读值」的
        // installZoomTick()；本版重新挂上同一个入口，但**读 args[1] 的模糊半径归一化值**，
        // 且先原样 proceed()、绝不改参数，不会重演 203/204 的壁纸错位。
        if (installZoomHook(module, classLoader)) hooked++;

        // 三个 QS / shade 展开 hook 保留为兜底：仅在 zoom 通道完全未命中
        // （blurZoomSeen=false，如 ROM 关闭了 shade blur）时才由 computeValue() 采用。
        resolveContext(module);
        startHeartbeat();

        HookLog.INSTANCE.i(module, TAG,
                "event=shade_sink_sysui_install result=ok hooked=" + hooked
                        + " qs_fragment=" + qsFragmentHooked
                        + " blur_zoom=" + zoomHooked
                        + " enabled=" + switchOn() + " mode=blur_radius");
    }

    /**
     * 229：装载 {@code WallpaperManager.setWallpaperZoomOut(IBinder, float)} 只读 hook。
     * 该方法是 SystemUI 内全局 shade 模糊半径的唯一出口，装在本作用域即可天然排除
     * Launcher3 DepthController 的桌面景深调用（它在另一个进程）。
     *
     * @return 是否安装成功（供 install() 统计 hooked 数量）
     */
    private boolean installZoomHook(final XposedModule module, ClassLoader cl) {
        try {
            Class<?> wm = cl.loadClass(CLS_WALLPAPER_MANAGER);
            Method m = findMethod(wm, "setWallpaperZoomOut", IBinder.class, Float.TYPE);
            if (m == null) {
                HookLog.INSTANCE.w(module, TAG,
                        "event=shade_sink_sysui result=zoom_hook_skip reason=method_not_found");
                return false;
            }
            module.hook(m)
                    .setId("shade_sink_blur_radius")
                    .setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            return ShadeAppSinkSystemUIHooks.install$lambda$4$0(
                                    ShadeAppSinkSystemUIHooks.INSTANCE, module, chain);
                        }
                    });
            zoomHooked = true;
            HookLog.INSTANCE.i(module, TAG,
                    "event=shade_sink_sysui result=zoom_hook_ok"
                            + " target=WallpaperManager#setWallpaperZoomOut"
                            + " purpose=read_blur_radius_only no_arg_mutation");
            return true;
        } catch (Throwable t) {
            HookLog.INSTANCE.w(module, TAG,
                    "event=shade_sink_sysui result=zoom_hook_fail err=" + t.getClass().getSimpleName());
            return false;
        }
    }
}

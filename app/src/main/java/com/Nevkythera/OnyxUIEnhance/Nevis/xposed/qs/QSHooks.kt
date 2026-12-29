package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs

import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Method

/**
 * 快速设置（QS）相关修复。
 *
 * ## 修复：QS 面板「复位重播」（打开后被自动收回 / 上滑退出动画重播）
 *
 * ### 根因（LSPosed 模块日志 + WatchPanel logcat 实证，非推测）
 *
 * 该 ROM 是分离式控制中心（`mSplitLeftNotif`，QS-only 模式）。诊断日志显示每次
 * 下拉打开 QS（磁贴不满屏）后 ~640ms，都有一条 `flingToHeight(0, false, 0)`（vel=0）
 * 把面板自动收回 —— 唯一以 vel=0 调 `fling(FZ)` 的方法是
 * [NotificationPanelViewController.collapseEmptyExpandedShadeIfNeeded]：
 * OnyxUI 在「阴影态 + 通知栈不可见 + `mQsExpansionHeight <= mQsMinExpansionHeight`」
 * 时收起"空的已展开面板"。
 *
 * - 磁贴不满屏 ⇒ QS 内容高度 == min ⇒ 条件成立 ⇒ 面板打开即被收回（复位 + 重播退出动画）；
 * - 磁贴成列表 ⇒ QS 高度 > min ⇒ 条件不成立 ⇒ 无 bug；
 * - QS 之外的模糊背景手势不经过该逻辑 ⇒ 无 bug。
 * 三者与实测现象完全吻合。
 *
 * ### 辅助保留：finishContentScrollFling 返回值修正
 *
 * 上滑松手时 TouchHandler 只有在 `mConsumingForContentScroll == true` 才会调用
 * `finishContentScrollFling`；而 `range <= 0` 时 `consumeDragForContentScroll`
 * 第一行就返回 false，该标志恒为 false（日志零 `event=fling` 实证）。此 hook
 * 在其确实被走到时提供同样的边界保护：内容无可滚（range<=0）或处于顶/底边界时
 * 强制返回 false，让面板走标准收起。
 *
 * 受 `master_switch` 与 `fix_qs_swipe_exit` 两个开关实时控制（读远程偏好；
 * 远程偏好由 App 侧经 ConfigSyncHook 广播通道代写，见 xposed/ConfigSyncHook）。
 *
 * 所有日志走 [YukiModule.log]（写入 LSPosed 模块日志），便于导出日志定位。
 */
object QSHooks {

    private const val TAG = "Nevis.QS"

    private const val CLS_NPC =
        "com.android.systemui.statusbar.phone.NotificationPanelViewController"

    private const val KEY_MASTER = NevisConfig.KEY_MASTER_SWITCH
    private const val KEY_FIX = NevisConfig.KEY_FIX_QS_SWIPE_EXIT
    private const val KEY_NO_BOUNCE = NevisConfig.KEY_DISABLE_QS_BOUNCE
    private const val PREFS = NevisConfig.PREFS_NAME

    /** 总开关默认开启；本修复默认**关闭**（需手动启用）。 */
    private const val DEF_MASTER = true
    private const val DEF_FIX = false

    /**
     * 逐帧 QS hook 的配置缓存：
     * `collapseEmptyExpandedShadeIfNeeded` 会在面板展开期间每帧被调用，此前每帧两次
     * `getRemotePreferences`（跨进程读取），是 QS 下拉卡顿与日志桥接压力来源之一。
     * 与 MonetQSHooks 一致采用 1s TTL 缓存 `SharedPreferences` 活引用。
     */
    private const val PREFS_TTL_MS = 1000L
    /** 诊断 hook 节流：`consumeDragForContentScroll` 在拖动期间每次回调都触发。 */
    private const val DIAG_THROTTLE_MS = 500L
    @Volatile private var cachedPrefs: SharedPreferences? = null
    @Volatile private var cachedPrefsMs = 0L
    @Volatile private var lastDiagMs = 0L

    private fun cachedPrefs(module: YukiModule): SharedPreferences? {
        val now = SystemClock.uptimeMillis()
        val cached = cachedPrefs
        if (cached != null && now - cachedPrefsMs < PREFS_TTL_MS) return cached
        val p = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
        if (p != null) {
            cachedPrefs = p
            cachedPrefsMs = now
        }
        return p ?: cached
    }

    /** 栈帧摘要，用于定位「谁调了 flingQsWithCurrentVelocity」这类问题。 */
    private fun callerSummary(depth: Int = 6): String {
        val st = Throwable().stackTrace
        return st.drop(2).take(depth).joinToString("<-") { f ->
            f.className.substringAfterLast('.').substringBefore('$') + "#" + f.methodName
        }
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        try {
            val cls = runCatching { cl.loadClass(CLS_NPC) }.getOrNull() ?: run {
                HookLog.w(module, TAG, "event=install_hook result=skip reason=class_not_found cls=$CLS_NPC")
                return
            }

            // finishContentScrollFling(Z)Z —— 手势松手时决定"内容滚动 or 面板 fling"接管
            val target = cls.declaredMethods.firstOrNull { m ->
                m.name == "finishContentScrollFling" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == Boolean::class.javaPrimitiveType &&
                    m.returnType == Boolean::class.javaPrimitiveType
            }
            if (target == null) {
                HookLog.w(module, TAG,
                    "event=install_hook result=skip reason=method_not_found cls=$CLS_NPC#finishContentScrollFling"
                )
                return
            }
            target.isAccessible = true

            // 缓存反射引用，避免每次拦截都查找
            val fBarState = cls.getDeclaredField("mBarState").apply { isAccessible = true }
            val fQs = cls.getDeclaredField("mQs").apply { isAccessible = true }
            val fQsExpanded = cls.getDeclaredField("mQsExpanded").apply { isAccessible = true }
            val getCurrentExpandVelocity = cls.superclass!!.getDeclaredMethod("getCurrentExpandVelocity")
            // ==================================================================================
            // 修复依据：与「系统界面onyx1.9」逐方法对照
            // ==================================================================================
            // 反编译两版 NotificationPanelViewController / PanelViewController 后的三处结构性差异：
            //
            //  ① flingQsWithCurrentVelocity 的「不展开」分支
            //       旧版: flingSettings(vel, 2, () -> fling(vel, false), false)
            //             → QS 高度平滑动画到 0，动画结束后再收起整个面板
            //       新版: collapse(false, 1.0f)
            //             → NPC.collapse 先置 mQsExpandImmediate=true，让面板高度按「QS 满展开」
            //               重算（瞬间归位），随后才跑收起动画（重播）
            //  ② NPC 覆写 getCurrentExpandVelocity()：正值 × 放大增益（实测 1.5）；旧版无
            //  ③ onTrackingStopped 新增 mQs.recoilQsBlockBounce(...)；旧版无
            //
            // 修复 = ① 完整还原旧版两步收起 + ② 在面板层丢弃「QS 已全开时仍判展开」的 fling。
            val mVTV = cls.declaredMethods.firstOrNull {
                it.name == "flingQsWithCurrentVelocity" &&
                    it.parameterTypes.size == 2 &&
                    it.parameterTypes[0] == Float::class.javaPrimitiveType
            }
            // ------- 旧版（系统界面onyx1.9，已确认无 bug）实现所需的方法/字段引用 -------
            // 旧版 flingQsWithCurrentVelocity 的「不展开」分支是：
            //   flingSettings(vel, 2 /*QS 高度动画到 0*/, () -> fling(vel, false), false)
            // 当前版改成了 collapse(false, 1.0f)，而归位就来自 collapse 里的 mQsExpandImmediate。
            val mFlingExpandsQs = cls.declaredMethods.firstOrNull {
                it.name == "flingExpandsQs" && it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == Float::class.javaPrimitiveType &&
                    it.returnType == Boolean::class.javaPrimitiveType
            }?.apply { isAccessible = true }
            val mGetQSVel = runCatching {
                cls.getDeclaredMethod("getCurrentQSVelocity").apply { isAccessible = true }
            }.getOrNull()
            val mQsGain = runCatching {
                cls.getDeclaredMethod("qsExpandVelocityAmplificationGain").apply { isAccessible = true }
            }.getOrNull()
            val mIsOnKeyguard = runCatching {
                cls.getDeclaredMethod("isOnKeyguard").apply { isAccessible = true }
            }.getOrNull()
            val mFlingSettingsZ = runCatching {
                cls.getDeclaredMethod(
                    "flingSettings",
                    Float::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Runnable::class.java,
                    Boolean::class.javaPrimitiveType
                ).apply { isAccessible = true }
            }.getOrNull()
            val mNpcFlingFZ = runCatching {
                cls.getDeclaredMethod(
                    "fling",
                    Float::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                ).apply { isAccessible = true }
            }.getOrNull()
            // 面板层当前展开高度 / 最大高度：用于判断「QS 已全开」
            val fExpandedHeight = runCatching {
                cls.superclass!!.getDeclaredField("mExpandedHeight").apply { isAccessible = true }
            }.getOrNull()
            val mGetMaxPanelHeight = runCatching {
                cls.getDeclaredMethod("getMaxPanelHeight").apply { isAccessible = true }
            }.getOrNull()
            // 手势起点是否为「面板闭合」（onTouchEvent DOWN 时由 isFullyCollapsed() 写入，
            // 整个手势期间保持不变）：用于区分「下拉打开」与「已开状态下的回拉」。
            val fPanelClosedOnDown = runCatching {
                cls.superclass!!.getDeclaredField("mPanelClosedOnDown").apply { isAccessible = true }
            }.getOrNull()

            if (mVTV == null) {
                HookLog.w(module, TAG,
                    "event=install_hook result=skip reason=method_not_found " +
                        "flingQsWithCurrentVelocity=false"
                )
            } else {
                mVTV.isAccessible = true

                // (1) flingQsWithCurrentVelocity —— 把 onyx 新版的「collapse 全收起」还原成
                //     旧版（系统界面onyx1.9，无 bug）的两步收起：
                //
                //   旧版: flingSettings(vel, 2, { fling(vel, false) }, false)
                //         → QS 高度平滑动画到 0（面板高度随之下移）→ 动画结束再 fling 收起面板
                //   新版: collapse(false, 1.0f)
                //         → NPC.collapse 先置 mQsExpandImmediate=true，让 calculatePanelHeightQsExpanded
                //           / onHeightUpdated 用「QS 满展开高度」重算面板高度 —— QS 瞬间跳回全开
                //           ，随后 super.collapse 才跑收起（「重播上滑动画」）。
                //
                // flingQsWithCurrentVelocity 只有一个语义：磁贴区手势松手后的裁决；打开 QS 走的是
                // onQsIntercept 的 expand 分支，不会进这里，因此改动不会影响「下拉打开」。
                module.hook(mVTV)
                    .setId("qs_restore_old_collapse")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val self = chain.thisObject ?: return@intercept chain.proceed()

                        val prefs = cachedPrefs(module)
                        val masterOn = prefs?.getBoolean(KEY_MASTER, DEF_MASTER) ?: DEF_MASTER
                        val fixOn = prefs?.getBoolean(KEY_FIX, DEF_FIX) ?: DEF_FIX
                        if (!masterOn || !fixOn) return@intercept chain.proceed()

                        val barState = runCatching { fBarState.getInt(self) }.getOrDefault(-1)
                        val qsExpanded = runCatching { fQsExpanded.getBoolean(self) }.getOrDefault(false)
                        // 仅阴影态 + QS 已展开：其余场景（锁屏、通知栏、未展开）完全保持原生
                        if (barState != 0 || !qsExpanded) return@intercept chain.proceed()

                        if (mGetQSVel == null || mFlingSettingsZ == null || mNpcFlingFZ == null) {
                            HookLog.w(module, TAG,
                                "event=qs_fix result=old_path_unavailable " +
                                    "qsVel=${mGetQSVel != null} flingSettings=${mFlingSettingsZ != null} " +
                                    "fling=${mNpcFlingFZ != null}"
                            )
                            return@intercept chain.proceed()
                        }

                        // 与新版完全一致地取速度（正值 × 放大增益），保证「展开/收起」判定不偏
                        var vel = runCatching { mGetQSVel.invoke(self) as Float }.getOrDefault(0f)
                        if (vel > 0f && mQsGain != null) {
                            vel *= runCatching { mQsGain.invoke(self) as Float }.getOrDefault(1f)
                        }
                        val expands = mFlingExpandsQs?.let {
                            runCatching { it.invoke(self, vel) as Boolean }.getOrDefault(false)
                        } ?: false
                        val keyguard = mIsOnKeyguard?.let {
                            runCatching { it.invoke(self) as Boolean }.getOrDefault(false)
                        } ?: false

                        HookLog.i(module, TAG,
                            "event=qs_fix result=fling_qs_eval vel=$vel expands=$expands " +
                                "keyguard=$keyguard bar=$barState live=$qsExpanded"
                        )

                        // 展开意图 / 锁屏：保持原生（旧版在锁屏走的就是 flingSettings，行为已正确）
                        if (expands || keyguard) return@intercept chain.proceed()

                        // 走旧版两步收起：QS 高度动画到 0，结束后 fling(vel, false) 收起面板
                        val resume = Runnable {
                            runCatching { mNpcFlingFZ.invoke(self, vel, false) }
                        }
                        val ok = runCatching {
                            mFlingSettingsZ.invoke(self, vel, 2, resume, false)
                        }
                        if (ok.isFailure) {
                            HookLog.w(module, TAG,
                                "event=qs_fix result=old_path_fail err=${ok.exceptionOrNull()?.message}"
                            )
                            return@intercept chain.proceed()
                        }
                        HookLog.i(module, TAG,
                            "event=qs_fix result=old_two_step_collapse vel=$vel " +
                                "bar=$barState live=$qsExpanded"
                        )
                        null // 接管：不再走新版 collapse（归位快照的源头）
                    }
                HookLog.i(module, TAG,
                    "event=install_hook result=ok id=qs_restore_old_collapse " +
                        "target=$CLS_NPC#flingQsWithCurrentVelocity"
                )
            }

            // ------------------------------------------- 主修复②：面板层「展开向 fling」拦截
            //
            // 旧版对照（系统界面onyx1.9 vs 当前版）：
            //  · 当前版 NPC 覆写了 getCurrentExpandVelocity()：基类 yVelocity > 0 时 × 放大增益（实测 1.5），
            //    旧版没有这个覆写；
            //  · 当前版 onTrackingStopped 新增 mQs.recoilQsBlockBounce(...)，旧版没有。
            // 两者叠加使「磁贴区上滑松手」在面板层被 endMotionEvent 判成「展开」→
            // fling(vel, expand=true, maxPanelHeight=502) → 面板被甩回全开（「瞬间归位」）。
            //
            // 拦截条件刻意只看「此刻是否已经全开」：Qt 已展开 + 阴影态 + 面板高度已达 ~满高
            // 且 fling 方向是 expand。QS 已经在全开位，任何「再展开」都是多余动作 —— 直接丢弃，
            // 之后由 QS 层（flingQsWithCurrentVelocity，已还原成旧版两步收起）完成一次平滑退出。
            //
            // 「下拉打开 QS」时 mQsExpanded 尚未置位、面板高度也远小于满高，两道门都过不去；
            // 「背景区上滑」本来就是 expand=false；锁屏/通知栏 barState != 0 —— 全部不受影响。
            val mPanelFling = cls.superclass!!.declaredMethods.firstOrNull {
                it.name == "fling" && it.parameterTypes.size == 4 &&
                    it.parameterTypes[0] == Float::class.javaPrimitiveType &&
                    it.parameterTypes[1] == Boolean::class.javaPrimitiveType &&
                    it.parameterTypes[2] == Float::class.javaPrimitiveType &&
                    it.parameterTypes[3] == Boolean::class.javaPrimitiveType
            }

            if (mPanelFling == null) {
                HookLog.w(module, TAG,
                    "event=install_hook result=skip reason=method_not_found cls=PanelViewController#fling(FZFZ)"
                )
            } else {
                mPanelFling.isAccessible = true
                module.hook(mPanelFling)
                    .setId("qs_fix_block_refull")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        // fling(F, expand, maxHeight, isClick)
                        val expand = (chain.args.getOrNull(1) as? Boolean) ?: false
                        if (!expand) return@intercept chain.proceed()

                        val self = chain.thisObject ?: return@intercept chain.proceed()
                        val prefs = cachedPrefs(module)
                        val masterOn = prefs?.getBoolean(KEY_MASTER, DEF_MASTER) ?: DEF_MASTER
                        val fixOn = prefs?.getBoolean(KEY_FIX, DEF_FIX) ?: DEF_FIX
                        if (!masterOn || !fixOn) return@intercept chain.proceed()

                        val barState = runCatching { fBarState.getInt(self) }.getOrDefault(-1)
                        val qsExpanded = runCatching { fQsExpanded.getBoolean(self) }.getOrDefault(false)
                        if (barState != 0 || !qsExpanded) return@intercept chain.proceed()

                        val h = fExpandedHeight?.let { runCatching { it.getFloat(self) }.getOrNull() } ?: 0f
                        val max = mGetMaxPanelHeight?.let {
                            runCatching { it.invoke(self) as Int }.getOrNull()
                        } ?: 0
                        // 未全开（打开过程中的正常 fling）一律放行
                        if (max <= 0 || h < 0.85f * max) return@intercept chain.proceed()

                        val vel = (chain.args.getOrNull(0) as? Float) ?: 0f
                        val maxArg = (chain.args.getOrNull(2) as? Float) ?: 0f

                        // ---- 防误伤：下拉打开的手势绝不能被吞 ----
                        // 「吞掉展开 fling」只有一种语义：QS 已在全开位，这次展开是手势方向
                        // 误判产生的多余动作。但同一个方法也承载着「把手感面板拉到全高」的
                        // 唯一动力，一旦误吞，面板就会停在松手时的半空高度不再上升
                        // 。
                        //
                        // 两道前置放行条件，任一成立即走原生：
                        //  · mPanelClosedOnDown：本次手势从闭合面板开始（即下拉打开）；
                        //  · vel > 0：速度朝「展开」方向，即正在往下拉。
                        // 只有「手势起点面板已开 + 速度不朝下」这种矛盾组合才可能是误判。
                        val closedOnDown = fPanelClosedOnDown?.let {
                            runCatching { it.getBoolean(self) }.getOrNull()
                        }
                        if (closedOnDown == null || closedOnDown) return@intercept chain.proceed()
                        if (vel > 0f) return@intercept chain.proceed()

                        HookLog.i(module, TAG,
                            "event=qs_fix result=block_refull_fling vel=$vel h=$h max=$max " +
                                "argMax=$maxArg bar=$barState live=$qsExpanded closedOnDown=$closedOnDown"
                        )
                        null // QS 已全开：丢弃「再展开」fling，消除「瞬间归位」
                    }
                HookLog.i(module, TAG,
                    "event=install_hook result=ok id=qs_fix_block_refull target=PanelViewController#fling(FZFZ)"
                )
            }

            module.hook(target)
                .setId("qs_fix_swipe_exit")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    val result = chain.proceed() as Boolean

                    val self = chain.thisObject
                    // 开关实时读取：修复关闭时完全保持原行为
                    val prefs = cachedPrefs(module)
                    val masterOn = prefs?.getBoolean(KEY_MASTER, DEF_MASTER) ?: DEF_MASTER
                    val fixOn = prefs?.getBoolean(KEY_FIX, DEF_FIX) ?: DEF_FIX

                    // 诊断信息（每次手势松手一条，频率极低；orig=false 也记录，
                    // 用于确认本方法是否真的在触发路径上）
                    val barState = runCatching { fBarState.getInt(self) }.getOrDefault(-1)
                    val vel = runCatching { (getCurrentExpandVelocity.invoke(self) as Float) }
                        .getOrDefault(0f)
                    val qs = runCatching { fQs.get(self) }.getOrNull()
                    val range = runCatching {
                        qs?.javaClass?.getMethod("getContentScrollRange")?.invoke(qs) as? Int
                    }.getOrNull() ?: -1
                    val y = runCatching {
                        qs?.javaClass?.getMethod("getContentScrollY")?.invoke(qs) as? Float
                    }.getOrNull() ?: Float.NaN
                    HookLog.i(module, TAG,
                        "event=fling vel=$vel bar=$barState range=$range y=$y " +
                            "master=$masterOn fix=$fixOn orig=$result"
                    )

                    if (!result) return@intercept result // 面板已接管（标准收起路径），无需干预
                    if (!masterOn || !fixOn) return@intercept result
                    if (self == null) return@intercept result

                    // 仅阴影态（非锁屏/非阴影过渡）干预
                    if (barState != 0) return@intercept result

                    // 仅上滑（展开速度为负）干预
                    if (vel >= 0f) return@intercept result

                    if (qs == null) return@intercept result

                    // QS 内容无可滚动区间（磁贴不满屏，range<=0 —— 实测 bug 场景），或内容
                    // 滚动处于顶部/底部边界（无内容可滚）→ 上滑意图就是退出面板：
                    // 强制返回 false，让面板走标准 fling 收起（与背景区域上滑行为一致）。
                    // 有列表且滚到中间时保持原逻辑。
                    val atEdge = runCatching {
                        if (range < 0) return@runCatching false // 反射失败：不冒险
                        if (range <= 0) return@runCatching true
                        y <= 0.5f || y >= range - 1f
                    }.getOrDefault(false)

                    if (atEdge) {
                        HookLog.i(module, TAG, "event=qs_fix result=force_panel_fling vel=$vel")
                        return@intercept false
                    }
                    result
                }

            HookLog.i(module, TAG,
                "event=install_hook result=ok id=qs_fix_swipe_exit target=$CLS_NPC#finishContentScrollFling"
            )

            // --------------------------------------------------------------- 真修复
            // hook collapseEmptyExpandedShadeIfNeeded() —— 「复位重播」的真正源头。
            //
            // 日志实证（LSPosed 模块日志 + WatchPanel logcat，2026-10-31 18:50）：
            // 每次下拉打开 QS（磁贴不满屏），面板甩开 + BlockBounce 回弹后 ~640ms，
            // 都会出现一条 vel=0 的 flingToHeight(0, false, 0) —— 即面板被自动收回。
            // 唯一以 vel=0 调 fling(FZ) 的就是本方法：OnyxUI 在「QS-only 分离模式 +
            // 通知栈不可见 + mQsExpansionHeight <= mQsMinExpansionHeight」时收起空面板。
            //
            // 磁贴不满屏 ⇒ QS 内容高度小 ⇒ height == min ⇒ 条件成立 ⇒ 打开即被收回
            // ；磁贴成列表 ⇒ height > min ⇒ 条件
            // 不成立 ⇒ 无 bug —— 与实测现象完全吻合。
            //
            // （前一版押的 finishContentScrollFling 实际只在 mConsumingForContentScroll
            //  == true 时才被 TouchHandler 调用，而 range<=0 时 consumeDragForContentScroll
            //  第一行就返回 false，该标志恒为 false，故从未命中 —— 日志零 event=fling 实证。）
            //
            // 修复：修复开启 + 阴影态时直接吞掉本调用，让打开的 QS 面板正常停留。
            val emptyCollapse = cls.declaredMethods.firstOrNull {
                it.name == "collapseEmptyExpandedShadeIfNeeded" && it.parameterTypes.isEmpty()
            }
            if (emptyCollapse == null) {
                HookLog.w(module, TAG,
                    "event=install_hook result=skip reason=method_not_found cls=$CLS_NPC#collapseEmptyExpandedShadeIfNeeded"
                )
            } else {
                emptyCollapse.isAccessible = true
                module.hook(emptyCollapse)
                    .setId("qs_fix_empty_shade_collapse")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val prefs = cachedPrefs(module)
                        val masterOn = prefs?.getBoolean(KEY_MASTER, DEF_MASTER) ?: DEF_MASTER
                        val fixOn = prefs?.getBoolean(KEY_FIX, DEF_FIX) ?: DEF_FIX
                        if (!masterOn || !fixOn) return@intercept chain.proceed()

                        val barState = runCatching { fBarState.getInt(chain.thisObject) }.getOrDefault(-1)
                        if (barState != 0) return@intercept chain.proceed() // 仅阴影态干预

                        // 注：本方法会被 onHeightUpdated 每帧调用，原先的 event=qs_fix 诊断日志会持续刷屏，
                        // 已移除；行为不变——仍吞掉该调用，让已打开的 QS 面板正常停留。
                        null // 吞掉：不自动收回已打开的 QS 面板
                    }
                HookLog.i(module, TAG,
                    "event=install_hook result=ok id=qs_fix_empty_shade_collapse target=$CLS_NPC#collapseEmptyExpandedShadeIfNeeded"
                )
            }

            // --------------------------------------------------------------- 诊断
            // log-only 诊断 hook：不做任何行为修改，只为在 LSPosed 日志里画出
            // 「QS 上滑 → 松手」的真实调用路径（此前无 event=fling 记录，说明
            // finishContentScrollFling 可能根本不在触发路径上）。
            val clsQsFragment = runCatching { cl.loadClass("com.android.systemui.qs.QSFragment") }.getOrNull()

            fun diagHook(id: String, target: Method) = runCatching {
                module.hook(target)
                    .setId(id)
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val r = chain.proceed()
                        // 逐帧诊断 hook 节流：避免拖动期间每帧字符串拼接 + LSPosed 日志桥接开销
                        val now = SystemClock.uptimeMillis()
                        if (now - lastDiagMs >= DIAG_THROTTLE_MS) {
                            lastDiagMs = now
                            HookLog.i(module, TAG, "event=diag id=$id args=${chain.args.joinToString()} ret=$r")
                        }
                        r
                    }
            }.onFailure { HookLog.w(module, TAG, "event=diag result=fail id=$id err=${it.message}") }

            // 面板侧：拖拽期间的内容滚动消费判定（松手前的每次拖动回调）
            cls.declaredMethods.firstOrNull {
                it.name == "consumeDragForContentScroll" && it.parameterTypes.size == 1
            }?.let { diagHook("diag_consume_drag", it) }

            // 面板侧：所有收起/展开动画的最终落点
            cls.declaredMethods.firstOrNull {
                it.name == "flingToHeight" && it.parameterTypes.size == 5
            }?.let { diagHook("diag_fling_to_height", it) }

            // QS 侧：内容滚动接管（split 模式 bug 嫌疑路径）
            clsQsFragment?.declaredMethods?.firstOrNull {
                it.name == "flingContent" && it.parameterTypes.size == 1
            }?.let { diagHook("diag_qs_fling_content", it) }

            // QS 侧：BlockBounce 回弹 ——「复位重播」的视觉源头（0.1.13 真修复）。
            //
            // 日志实证：每次打开 QS 都触发 recoilQsBlockBounce(vel, true)。磁贴不满屏
            // （getContentScrollRange() <= 0）时，QS 内容无可滚区块，这个回弹作用在静态
            // 内容上 —— 视觉上就是面板"跳一下复位 + 重播动画"；磁贴成列表（range>0）
            // 时回弹有实际滚动语义、表现正常；背景手势不触发回弹 —— 与三处观察吻合。
            // 修复：range<=0 时把 recoil 换成 settle（立即归位，不播回弹）。
            clsQsFragment?.declaredMethods?.firstOrNull {
                it.name == "recoilQsBlockBounce" && it.parameterTypes.size == 2
            }?.let { recoil ->
                recoil.isAccessible = true
                val settle = runCatching {
                    clsQsFragment.getDeclaredMethod("settleQsBlockBounce").apply { isAccessible = true }
                }.getOrNull()
                module.hook(recoil)
                    .setId("qs_fix_recoil_static_qs")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val prefs = cachedPrefs(module)
                        val masterOn = prefs?.getBoolean(KEY_MASTER, DEF_MASTER) ?: DEF_MASTER
                        val noBounce = prefs?.getBoolean(KEY_NO_BOUNCE, false) ?: false
                        if (!masterOn || !noBounce) return@intercept chain.proceed()

                        val qs = chain.thisObject
                        val range = runCatching {
                            qs.javaClass.getMethod("getContentScrollRange").invoke(qs) as? Int
                        }.getOrNull() ?: -1

                        runCatching { settle?.invoke(qs) }
                        HookLog.i(module, TAG,
                            "event=qs_no_bounce result=settle_recoil_instead range=$range args=${chain.args.joinToString()}"
                        )
                        null // 吞掉回弹
                    }
                HookLog.i(module, TAG,
                    "event=install_hook result=ok id=qs_fix_recoil_static_qs target=QSFragment#recoilQsBlockBounce"
                )
            }
        } catch (t: Throwable) {
            HookLog.w(module, TAG, "event=install_hook result=fail id=qs_fix_swipe_exit err=$t")
        }
    }
}
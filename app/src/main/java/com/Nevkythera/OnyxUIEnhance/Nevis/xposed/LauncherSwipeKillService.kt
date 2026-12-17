package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Method

/**
 * 「划卡结束进程」执行器 —— **常驻注入在 OnyxUI Home（com.android.launcher3）进程内**。
 *
 * # 为什么是「注入到桌面的服务」，而不是外部服务
 *
 * 桌面是 `android:sharedUserId="android.uid.system"`（已反编译确认），因此本进程
 * 天然持有 `FORCE_STOP_PACKAGES` / `KILL_BACKGROUND_PROCESSES` 等签名权限，可以直接
 * 通过 `IActivityManager` Binder 让 system_server 替我们杀进程。
 *
 * 早期版本在划卡时临时 `su -c "am force-stop"`：这条链依赖 Magisk 的 su 服务、
 * 且 launcher 是系统应用，授权可能被静默拒绝 —— 命令退出码为 0 但什么都没做，
 * 正是「日志 result=ok、应用却没被杀」的来源。现在**完全移除 su / 模块 App / 广播 /
 * system_server 作用域等任何外部依赖**：反射结果、Binder 代理、常驻工作线程都在
 * 桌面进程里初始化一次并长期存活，桌面不重启服务就不会失效。
 *
 * # 为什么能杀掉媒体应用（重点）
 *
 * 音乐/视频类应用挂着**前台服务**，进程 adj 很低：
 *  - `ActivityManager.killBackgroundProcesses`（ROM `killTask` 用的那条）只清理
 *    adj 超过阈值的后台进程，前台服务进程**杀不到** —— 这就是「划卡还在放歌」；
 *  - 本服务改用 A11 `IActivityManager` 上实测存在的三个接口：
 *      1. `getRunningAppProcesses()` → 按 uid 收集该包的**所有** pid
 *         （主进程 + `:player` / `:remote` / 前台服务进程，一个不漏）；
 *      2. `killPids(int[], String, boolean)` → 在 system_server 内按 pid 直接
 *         SIGKILL，不看 adj，媒体前台服务进程一样立刻停；
 *      3. `forceStopPackage(String, int)` → 清掉服务 / 闹钟 / Job、把包置为
 *         stopped，抑制 MediaSession / 音频焦点把应用重新拉起来。
 *    `killPids` 不可用时退回 `killApplicationProcess(processName, uid)` 逐个杀。
 *
 * 复核：杀完延迟片刻再查一次进程表，日志给出 `alive_after`，直接可判断是否真的杀干净。
 */
object LauncherSwipeKillService {

    private const val TAG = "Nevis"
    private const val USER_CURRENT = -2

    @Volatile private var appContext: Context? = null
    @Volatile private var iam: Any? = null
    @Volatile private var mForceStop: Method? = null
    @Volatile private var mGetRunningProcs: Method? = null
    @Volatile private var mKillPids: Method? = null
    @Volatile private var mKillAppProcess: Method? = null
    @Volatile private var worker: Handler? = null

    /**
     * 幂等初始化：hook 安装 / 首次划卡时调用一次。
     * 缓存在桌面进程里，之后每次划卡直接复用，不再重复反射、不再拉起任何外部服务。
     */
    @Synchronized
    fun init(context: Context?) {
        val ctx = context?.applicationContext ?: currentApplication()?.applicationContext
        // ★ 已有「完整可用」实例（worker + IAM 句柄 + 上下文）则不重建，避免重复建工作线程。
        //   若此前（安装期）上下文为空导致 IAM 句柄没取到，这里用真实上下文补建，
        //   避免服务「挂空」——这正是「划卡不杀进程」的一类成因。
        if (worker != null && iam != null && appContext != null) return
        if (ctx != null) appContext = ctx
        if (iam == null) {
            iam = runCatching {
                Class.forName("android.app.ActivityManager")
                    .getDeclaredMethod("getService").apply { isAccessible = true }.invoke(null)
                    ?: Class.forName("android.app.ActivityManagerNative")
                        .getDeclaredMethod("getDefault").apply { isAccessible = true }.invoke(null)
            }.getOrNull()
        }
        val ic = runCatching { Class.forName("android.app.IActivityManager") }.getOrNull()
        if (iam != null && ic != null && (mForceStop == null || mKillPids == null)) {
            // javaPrimitiveType 是 Class<T>?（可空），find 的 vararg 要非空 Class<*>，故补 !!。
            mForceStop = find(ic, "forceStopPackage", String::class.java, Int::class.javaPrimitiveType!!)
            mGetRunningProcs = find(ic, "getRunningAppProcesses")
            mKillPids = find(
                ic, "killPids",
                IntArray::class.java, String::class.java, Boolean::class.javaPrimitiveType!!,
            )
            mKillAppProcess = find(
                ic, "killApplicationProcess", String::class.java, Int::class.javaPrimitiveType!!,
            )
        }
        if (worker == null) worker = Handler(HandlerThread("NevisSwipeKill").apply { start() }.looper)
    }

    /**
     * 提交一次杀进程任务（异步，不阻塞 dismiss 动画 / 主线程）。
     * 结果通过 [HookLog] 输出，格式：
     * `event=launcher_swipe_kill_process pkg=… result=ok|fail uid=… pids=N … alive_after=N`
     */
    fun submit(module: YukiModule, pkg: String) {
        if (worker == null) init(null)
        val h = worker
        if (h == null) {
            HookLog.w(module, TAG, "event=launcher_swipe_kill_process result=fail reason=no_worker pkg=$pkg")
            return
        }
        h.post {
            val detail = runCatching { execute(pkg) }
                .getOrElse { "result=fail reason=exception ex=${it.javaClass.simpleName}" }
            // detail 以 result= 开头，拼成完整一行；失败恒输出，成功走详细日志门控。
            val line = "event=launcher_swipe_kill_process pkg=$pkg $detail"
            if (detail.startsWith("result=ok")) HookLog.i(module, TAG, line)
            else HookLog.w(module, TAG, line)
        }
    }

    /** 实际执行（运行在常驻工作线程）。返回不含 pkg 的结果摘要。 */
    private fun execute(pkg: String): String {
        val ctx = appContext ?: return "result=fail reason=no_context"
        val uid = runCatching {
            ctx.packageManager.getApplicationInfo(pkg, 0).uid
        }.getOrNull() ?: return "result=fail reason=no_uid"

        // ① 先取快照：force-stop 之后进程可能已消失，pids 就再也拿不到了。
        val mine = runCatching {
            @Suppress("UNCHECKED_CAST")
            val all = mGetRunningProcs?.invoke(iam) as? List<ActivityManager.RunningAppProcessInfo>
            all.orEmpty().filter { it.uid == uid }
        }.getOrDefault(emptyList())
        val pids = mine.map { it.pid }.distinct().toIntArray()
        val procNames = mine.map { it.processName }.distinct().filter { it.isNotBlank() }

        // ② 按 pid 直接 SIGKILL（system_server 内执行，无视 adj / 前台服务）。
        var killed = 0
        if (pids.isNotEmpty() && mKillPids != null) {
            val ok = runCatching {
                mKillPids?.invoke(iam, pids, "nevis_swipe_kill", true) as? Boolean ?: false
            }.getOrDefault(false)
            if (ok) killed = pids.size
        }

        // ③ 强行停止：清服务/闹钟/Job 并置 stopped，抑制媒体会话把应用拉回来。
        val forceStop = runCatching {
            mForceStop?.invoke(iam, pkg, USER_CURRENT)
            mForceStop != null
        }.getOrDefault(false)

        // ④ killPids 不可用或失败时，按进程名逐个补刀（至少保证主进程）。
        var byName = 0
        if (killed == 0 && mKillAppProcess != null) {
            val names = procNames.ifEmpty { listOf(pkg) }
            names.forEach { n ->
                if (runCatching {
                        mKillAppProcess?.invoke(iam, n, uid); true
                    }.getOrDefault(false)
                ) byName++
            }
        }

        // ⑤ 复核：真杀掉了才算 ok（避免再出现「日志 ok 但应用还在」）。
        val aliveAfter = runCatching {
            Thread.sleep(200)
            @Suppress("UNCHECKED_CAST")
            val now = mGetRunningProcs?.invoke(iam) as? List<ActivityManager.RunningAppProcessInfo>
            now.orEmpty().count { it.uid == uid }
        }.getOrDefault(-1)

        val anyAction = killed > 0 || byName > 0 || forceStop
        val result = when {
            !anyAction -> "result=fail"
            aliveAfter > 0 -> "result=fail"
            else -> "result=ok"
        }
        return buildString {
            append(result)
            append(" uid=$uid pids=${pids.size} killed=$killed by_name=$byName")
            append(" force_stop=${if (forceStop) 1 else 0} alive_after=$aliveAfter")
            if (!anyAction) append(" reason=no_channel")
            else if (aliveAfter > 0) append(" reason=process_alive")
            else if (aliveAfter < 0) append(" unverified=1")
        }
    }

    private fun find(cls: Class<*>, name: String, vararg args: Class<*>): Method? =
        runCatching { cls.getDeclaredMethod(name, *args).apply { isAccessible = true } }.getOrNull()

    /** 已缓存的桌面进程 Application Context（安装期 / 首次划卡时惰性补全）。供锁屏判断等使用。 */
    fun context(): Context? = appContext

    /** 拿不到 RecentsView.context 时的兜底（LSPosed 已绕过 hidden API 限制）。 */
    private fun currentApplication(): Context? = runCatching {
        Class.forName("android.app.ActivityThread")
            .getDeclaredMethod("currentApplication").apply { isAccessible = true }
            .invoke(null) as? Context
    }.getOrNull()
}

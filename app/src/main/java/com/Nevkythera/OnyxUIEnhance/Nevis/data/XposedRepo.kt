package com.Nevkythera.OnyxUIEnhance.Nevis.data

import android.graphics.Bitmap
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.HotReloadResult
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * 配置同步 + LSPosed 激活状态 + 热重载 / 重启作用域的**框架侧通道**。
 *
 * ## 激活判定
 * 不读 Hook 写的信号文件（CSE 旧方案有三个致命缺陷：要等 hook 真跑过、会过期、
 * `onModuleLoaded` 阶段拿不到 Application）。改为通过 [XposedServiceHelper] 绑定
 * 框架提供的 [XposedService]：绑定成功 = 已激活，断开 = 未激活。快且准。
 *
 * ## 配置同步
 * 用 [XposedService.getRemotePreferences] 打通「设置界面 ↔ Hook 进程」：
 * 界面写本地偏好时同步写远程，Hook 侧按同名读取。
 *
 * ## 热重载 / 重启作用域
 * [hotReloadTargets] 是门控的最终执行端：给定作用域 → 对应的运行目标进程 →
 * 请求框架热重载；框架不支持或目标是 system_server 时，由调用方走 root 兜底
 * （杀进程 / 软重启）。详见 docs/热重载门控设计.md。
 */
class XposedRepo private constructor(context: Context) {

    companion object {
        /** 远程偏好仓库名，Hook 侧需用同名调用 getRemotePreferences。 */
        const val REMOTE_PREFS_NAME = "nevis_prefs"

        /** 模块自身包名（Hook 侧回发 ACK 广播的目标）。 */
        const val APP_PACKAGE = "com.Nevkythera.OnyxUIEnhance.Nevis"

        /**
         * system_server 进程的 Context 包名。LSPosed 作用域条目写作 `"system"`，
         * 但 `Intent.setPackage()` 需要真实包名才能定向到 framework 侧动态注册的接收器。
         * 与 `ShadeAppSinkState.SYSTEM_SERVER_PACKAGE` 同源。
         */
        const val SYSTEM_SERVER_PACKAGE = "android"

        /** App → SystemUI（Hook）的配置同步广播。 */
        const val ACTION_SYNC_CONFIG = "com.nevkythera.nevis.action.SYNC_CONFIG"

        /** SystemUI（Hook）→ App 的同步回执广播（同时是"Hook 存活"信号）。 */
        const val ACTION_SYNC_ACK = "com.nevkythera.nevis.action.SYNC_CONFIG_ACK"

        /**
         * Hook → App 的**全量同步请求**：作用域进程刚启动（如确认改动后重启桌面）时，
         * 进程内配置缓存是空的，主动请 App 把 committed 全量配置再广播一次重建缓存。
         */
        const val ACTION_SYNC_REQUEST = "com.nevkythera.nevis.action.SYNC_CONFIG_REQUEST"

        /**
         * App → 各作用域进程（Hook）：请求回报当前进程内生效的配置快照。
         * App 绑定服务时发出，用于回收「只在 SystemUI 进程内编辑保存、远程偏好只读」
         * 而未能通过 ACTION_LAYOUT_COMMIT 落盘的配置；Hook 回 [ACTION_SYNC_REPORT]。
         */
        const val ACTION_CONFIG_REPORT_REQUEST = "com.nevkythera.nevis.action.CONFIG_REPORT_REQUEST"

        /** 各作用域进程（Hook）→ App：回传当前进程内生效配置快照。 */
        const val ACTION_SYNC_REPORT = "com.nevkythera.nevis.action.SYNC_CONFIG_REPORT"

        /** SystemUI（Hook）→ App：同步 QSTileHost 当前真实磁贴列表（含图标与第三方 custom 入口）。 */
        const val ACTION_QS_TILES_SYNC = "com.nevkythera.nevis.action.QS_TILES_SYNC"
        /** App 编辑页进入时向 SystemUI 请求一次全量真实磁贴（含图标）同步。 */
        const val ACTION_REQUEST_QS_TILES = "com.nevkythera.nevis.action.REQUEST_QS_TILES"
        /** SystemUI（控制中心内编辑态）→ App：写回磁贴布局，与设置页 committed 配置同源。 */
        const val ACTION_LAYOUT_COMMIT = "com.nevkythera.nevis.action.LAYOUT_COMMIT"
        const val EXTRA_LAYOUT = "qs_layout"
        const val EXTRA_QS_SPECS = "qs_specs"
        const val EXTRA_QS_LABELS = "qs_labels"
        const val EXTRA_QS_ICONS = "qs_icons"
        const val EXTRA_QS_ACTIVE = "qs_active"
        const val EXTRA_QS_DISABLED = "qs_disabled"
        const val EXTRA_QS_PACKAGES = "qs_packages"

        /** 同步广播 extra：远程偏好仓库名。 */
        const val EXTRA_GROUP = "group"

        /** 同步广播 extra：键值 Bundle。 */
        const val EXTRA_KV = "kv"

        // ---- Hook 存活探测（App PING → 各作用域进程 Hook 回 PONG）----
        /** App → 各作用域进程：探测请求广播。 */
        const val ACTION_HOOK_PING = "com.nevkythera.nevis.action.HOOK_PING"

        /** 各作用域进程 Hook → App：存活回执广播。 */
        const val ACTION_HOOK_PONG = "com.nevkythera.nevis.action.HOOK_PONG"

        /** 探测广播 extra：本次探测的令牌（避免旧回执串扰）。 */
        const val EXTRA_PROBE_TOKEN = "probe_token"

        /** 回执 extra：回执方的作用域条目名（见 ScopeTarget.scopeKey）。 */
        const val EXTRA_PROBE_SCOPE = "probe_scope"

        /**
         * ★ v298 起 Hook 存活判定 = 框架权威数据 [XposedService.runningTargets]。
         *
         * v294~v297 依次试过"临时 PONG 接收器 / 常驻 PONG / 文件心跳"，在该
         * ROM 上全部误报"未响应"：Hook→App 广播不可达、Hook 侧写文件失败/被清。
         * 根因是这些都依赖**被 hook 进程主动上报**，通道一断就全是"未响应"。
         *
         * runningTargets 是框架自己维护的"当前已注入模块且正在运行的目标"清单，
         * App 只需 binder 查询即可，不依赖被 hook 进程配合、不依赖任何文件/广播：
         *  - 清单里的进程 = 框架确认 Hook 已挂上 → 响应；
         *  - 常驻进程（system_server / systemui / launcher）不在清单 = Hook 没挂上 → 未响应；
         *  - 非常驻进程（settings / deskclock）不在清单 = 没启动而已，不误报；
         *  - 清单里但 loadedVersionCode 落后当前模块 = 代码是旧的，需重载 → 未响应。
         * 清单整表为空（框架暂未刷新）时一律不判定，避免冷启动瞬间误报。
         */

        /**
         * 模块声明的静态作用域 —— 与 `META-INF/xposed/scope.list` **逐行一致**，
         * 且与 [ScopeTarget.STATIC_SCOPE] 同源（避免两处手写走样）。
         *
         * 硬编码而非运行时读 APK 里的 scope.list：后者要解压自身 sourceDir，
         * 在 split APK / 各 ROM 安装路径差异下反而更容易失败。
         */
        val EXPECTED_SCOPE: List<String> = ScopeTarget.STATIC_SCOPE

        private const val TAG = "Nevis"

        /**
         * system_server 专属版本戳系统属性（由 YukiHookEntry.loadSystem 写入本进程加载的
         * versionCode）。这是 v317 起修复 hook 检测漏报的核心信号：不依赖 runningTargets 上报、
         * 不依赖 Hook→App 广播（这台 ROM 上均不可达），也避开 `/data/local/tmp` 的 EACCES。
         * `debug.` 前缀属性随 system_server 重启清零，恰好表达"本次启动实际加载的版本"。
         */
        const val SYSTEM_SERVER_VERSION_PROP = "debug.nevis.ss_version"

        /** 旧版文件版本戳，仅作兼容兜底（新版本已改用 [SYSTEM_SERVER_VERSION_PROP]）。 */
        private const val SYSTEM_SERVER_VERSION_FILE = "/data/local/tmp/nevis_ss_version.txt"

        @Volatile
        private var instance: XposedRepo? = null

        fun getInstance(context: Context): XposedRepo =
            instance ?: synchronized(this) {
                instance ?: XposedRepo(context.applicationContext).also { instance = it }
            }
    }

    private val appContext = context.applicationContext

    /** App 本地偏好。即使模块未激活也要能正常读写，保证界面不崩。 */
    private val localPrefs: SharedPreferences =
        appContext.getSharedPreferences(NevisConfig.PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * pending 区（`nevis_pending`）：待确认的配置改动，只存本地。
     * Hook 侧不可见；在 [com.Nevkythera.OnyxUIEnhance.Nevis.PendingScopesActivity]
     * 确认后才合并进 [localPrefs] + 远程。
     */
    fun pendingPrefs(): SharedPreferences =
        appContext.getSharedPreferences(NevisConfig.PENDING_PREFS_NAME, Context.MODE_PRIVATE)

    /** committed 区（[localPrefs]，Hook 侧可见）：用于读取改动前的旧值。 */
    fun committedPrefs(): SharedPreferences = localPrefs

    /**
     * 248：把本地偏好**同步**落盘（`commit()` 而非 `apply()`）。
     *
     * 整机重启 / 杀进程前必须调用：[setBoolean] 等写入用的是 androidx `edit {}`，
     * 默认走 `apply()` 异步写盘；紧接着 `su -c reboot` 会直接杀掉 zygote，异步写盘
     * 可能来不及，刚提交的值在重启后又变回旧值 —— 正是「点了重启系统，
     * 改动还是不生效」。空 edit + `commit = true` 会让 SharedPreferencesImpl 把内存里
     * 的全部改动同步写盘并返回，成本极低；pending 区也一并 flush（clear 也走 apply）。
     */
    fun flushToDisk() {
        runCatching { localPrefs.edit(commit = true) { } }
        runCatching { pendingPrefs().edit(commit = true) { } }
    }

    /** LSPosed 侧远程偏好。仅在服务绑定成功后可用。 */
    private var remotePrefs: SharedPreferences? = null

    /** 当前绑定的框架服务，未激活时为 null。 */
    @Volatile
    private var service: XposedService? = null

    /**
     * Hook 广播通道回执标志（仅诊断用）：SystemUI 内的 Hook 收到同步广播并代写远程
     * 偏好后回发 ACK。**不参与激活判定**（激活判定照搬 CSE：服务绑定即激活）。
     */
    @Volatile
    private var hookAlive: Boolean = false

    /**
     * 各作用域最近一次 PONG 心跳时刻（scopeKey → elapsedRealtime）。由常驻 PONG
     * 接收器更新，[probeAliveScopes] 据此判定存活，避免"临时接收器 + 严格超时"在低性能
     * 设备上把广播延迟误判成 Hook 失效。用 synchronizedMap 因接收器在 Binder 线程回调。
     */
    private val lastPongAt = java.util.Collections.synchronizedMap(mutableMapOf<String, Long>())

    /** 激活状态变化回调（在 Binder 线程触发，调用方需自行切回主线程）。 */
    var onActiveChanged: ((Boolean) -> Unit)? = null

    /** 服务绑定成功后回调，可用来刷新框架信息展示。 */
    var onServiceInfoChanged: ((FrameworkInfo?) -> Unit)? = null

    /** 框架信息快照。 */
    data class FrameworkInfo(
        val name: String,
        val version: String,
        val apiVersion: Int,
        val scope: List<String>
    )

    /**
     * 单个目标进程的热重载 / 重启结果。
     *
     * @param processName 目标进程名。
     * @param ok true = 已接受请求（SUCCEEDED / IN_PROGRESS）。
     * @param status 框架返回的状态；请求本身抛异常时为 null。
     */
    data class TargetReloadResult(
        val processName: String,
        val pid: Int,
        val ok: Boolean,
        val status: HotReloadResult.Status?,
        val message: String?
    )

    /** SystemUI 同步过来的单个真实 QS 磁贴（含图标与第三方 TileService 入口）。 */
    data class SynQsTile(
        val spec: String,
        val label: String,
        val icon: Bitmap?,
        val active: Boolean,
        val disabled: Boolean,
        /** custom(...) 磁贴所属第三方包名；系统磁贴为 null。 */
        val pkg: String?,
    )

    @Volatile
    private var info: FrameworkInfo? = null

    /** SystemUI 当前真实磁贴列表（由 ACTION_QS_TILES_SYNC 推送）。 */
    @Volatile
    var syncedQsTiles: List<SynQsTile> = emptyList()
        private set

    private val qsTilesListeners = CopyOnWriteArrayList<(List<SynQsTile>) -> Unit>()
    private val qsLayoutCommitListeners = CopyOnWriteArrayList<(String) -> Unit>()

    /** 控制中心内编辑态写回布局时，通知 ConfigStore 同步内存态（避免设置页仍显示旧布局）。 */
    fun addQsLayoutCommitListener(l: (String) -> Unit) {
        qsLayoutCommitListeners.add(l)
    }

    fun addQsTilesListener(l: (List<SynQsTile>) -> Unit) {
        qsTilesListeners.add(l)
        if (syncedQsTiles.isNotEmpty()) l(syncedQsTiles)
    }

    fun removeQsTilesListener(l: (List<SynQsTile>) -> Unit) {
        qsTilesListeners.remove(l)
    }

    fun frameworkInfo(): FrameworkInfo? = info

    /** 是否已激活（照搬 CSE：框架服务绑定成功 = 已激活）。 */
    val isActive: Boolean get() = service != null

    /** 当前框架的 API 版本（未激活时为 0）。 */
    val apiVersion: Int get() = service?.apiVersion ?: 0

    init {
        registerAckReceiver()
        registerSyncRequestReceiver()
        registerSyncReportReceiver()
        registerPongReceiver()
        registerQsTilesReceiver()
        registerLayoutCommitReceiver()
        // ★ 激活检测：与 CSE 完全一致的实现（XposedServiceHelper 绑定框架服务）。
        XposedServiceHelper.registerListener(
            object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(s: XposedService) {
                    service = s
                    remotePrefs = runCatching {
                        s.getRemotePreferences(REMOTE_PREFS_NAME)
                    }.getOrNull()

                    // 双向合并而非本地覆盖：先回收 SystemUI 侧编辑保存的配置，再统一广播
                    mergeOnBind()

                    info = buildInfo(s)

                    Log.i(TAG, "event=xposed_service result=bound framework=${info?.name} api=${info?.apiVersion}")
                    onActiveChanged?.invoke(true)
                    onServiceInfoChanged?.invoke(info)
                }

                override fun onServiceDied(s: XposedService) {
                    service = null
                    remotePrefs = null
                    info = null
                    Log.i(TAG, "event=xposed_service result=died")
                    onActiveChanged?.invoke(false)
                    onServiceInfoChanged?.invoke(null)
                }
            }
        )
    }

    /**
     * 注册 Hook ACK 接收器（仅诊断：收到 ACK 说明 SystemUI 内的 Hook 存活且已代写
     * 配置，写入日志便于 LSPosed 日志排查；不影响激活判定）。
     */
    private fun registerAckReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val first = !hookAlive
                        hookAlive = true
                        Log.i(TAG, "event=sync_ack result=received first=$first")
                    }
                },
                IntentFilter(ACTION_SYNC_ACK),
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Log.w(TAG, "event=sync_ack result=register_fail err=${it.message}")
        }
    }

    /**
     * 注册 Hook 存活 PONG 的**常驻**接收器（与 ACK 同构）。
     *
     * 原 [probeAliveScopes] 每次探测临时注册一个接收器、1.2s 后注销，在低性能设备上
     * PONG 广播晚于超时到达就被丢弃 → 全部作用域误报"未响应"。改为常驻：任何时刻收到
     * PONG 都记下该作用域的时间戳，探测时只要心跳在新鲜期内即判存活，彻底消除时序误报。
     *
     * 同时兼容两类回执：
     *  - 被动应答：Hook 收到 PING 后回的 PONG（带 token + scope）；
     *  - 主动心跳：Hook 探针注册成功后立即回的 PONG（带 scope，无 token）。
     * 二者都刷新时间戳。
     */
    private fun registerPongReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val scope = intent.getStringExtra(EXTRA_PROBE_SCOPE) ?: return
                        lastPongAt[scope] = SystemClock.elapsedRealtime()
                    }
                },
                IntentFilter(ACTION_HOOK_PONG),
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Log.w(TAG, "event=probe_pong result=register_fail err=${it.message}")
        }
    }

    /** 注册 SystemUI → App 的真实磁贴列表同步接收端（含图标与第三方 TileService 入口）。 */
    private fun registerQsTilesReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val specs = intent.getStringArrayListExtra(EXTRA_QS_SPECS) ?: return
                        val labels = intent.getStringArrayListExtra(EXTRA_QS_LABELS).orEmpty()
                        val icons = runCatching {
                            intent.getParcelableArrayListExtra<Bitmap>(EXTRA_QS_ICONS)
                        }.getOrNull().orEmpty()
                        val active = intent.getIntegerArrayListExtra(EXTRA_QS_ACTIVE).orEmpty()
                        val disabled = intent.getIntegerArrayListExtra(EXTRA_QS_DISABLED).orEmpty()
                        val packages = intent.getStringArrayListExtra(EXTRA_QS_PACKAGES).orEmpty()
                        // 一次推送里个别磁贴图标尚未异步就绪时，保留上次已解析的真实图标，
                        // 避免 1×1 占位覆盖掉有效图标、让编辑页小磁贴反复降级为文字。
                        val prevIcons = syncedQsTiles.associate { it.spec to it.icon }
                        val list = specs.mapIndexed { i, spec ->
                            val icon = icons.getOrNull(i)?.takeIf { it.width > 1 && it.height > 1 }
                                ?: prevIcons[spec]?.takeIf { it.width > 1 && it.height > 1 }
                            SynQsTile(
                                spec = spec,
                                label = labels.getOrNull(i) ?: spec,
                                icon = icon,
                                active = (active.getOrNull(i) ?: 0) == 1,
                                disabled = (disabled.getOrNull(i) ?: 0) == 1,
                                pkg = packages.getOrNull(i)?.takeIf { it.isNotEmpty() },
                            )
                        }
                        syncedQsTiles = list
                        qsTilesListeners.forEach { runCatching { it(list) } }
                        Log.i(TAG, "event=qs_tiles_sync result=received count=${list.size}")
                    }
                },
                IntentFilter(ACTION_QS_TILES_SYNC),
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Log.w(TAG, "event=qs_tiles_sync result=register_fail err=${it.message}")
        }
    }

    /**
     * 接收 SystemUI 控制中心内编辑态写回的磁贴布局：
     * 写 committed（本地 + 远程偏好 + 广播同步所有作用域），并通知 ConfigStore 内存态。
     */
    private fun registerLayoutCommitReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val layout = intent.getStringExtra(EXTRA_LAYOUT)?.trim().orEmpty()
                        if (layout.isEmpty()) return
                        setString(NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT, layout)
                        qsLayoutCommitListeners.forEach { runCatching { it(layout) } }
                        Log.i(TAG, "event=layout_commit result=received count=${layout.split(',').size}")
                    }
                },
                IntentFilter(ACTION_LAYOUT_COMMIT),
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Log.w(TAG, "event=layout_commit result=register_fail err=${it.message}")
        }
    }

    /**
     * 注册「全量同步请求」接收端：某个作用域进程刚被重启后，进程内缓存是空的，
     * 其 Hook 会发 [ACTION_SYNC_REQUEST] 请 App 把 committed 全量配置重新广播一遍。
     *
     * ★ 只回广播、不写远程偏好：广播是 [ConfigSyncHook] 唯一可靠的落地通道
     *   （不依赖 daemon binder 推送、也不受远程偏好只读实现限制）。
     */
    private fun registerSyncRequestReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        Log.i(TAG, "event=sync_request result=received action=push_all")
                        syncViaBroadcast(localPrefs.all)
                    }
                },
                IntentFilter(ACTION_SYNC_REQUEST),
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Log.w(TAG, "event=sync_request result=register_fail err=${it.message}")
        }
    }

    /**
     * 注册「作用域生效配置回报」接收端：App 绑定服务时发出 [ACTION_CONFIG_REPORT_REQUEST]，
     * 各作用域进程回传其 [HookConfigCache] 快照。控制中心内编辑保存的布局若因远程偏好只读
     * 未能写进 App 的 localPrefs，就靠这次回报回收，避免 App 启动时用旧值覆盖编辑结果。
     */
    private fun registerSyncReportReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val kv = intent.getBundleExtra(EXTRA_KV) ?: return
                        if (kv.isEmpty) return
                        val diff = HashMap<String, Any?>()
                        localPrefs.edit(commit = true) {
                            for (k in kv.keySet()) {
                                @Suppress("DEPRECATION")
                                when (val v = kv.get(k)) {
                                    is Boolean -> {
                                        if (!localPrefs.contains(k) || localPrefs.getBoolean(k, false) != v) {
                                            putBoolean(k, v); diff[k] = v
                                        }
                                    }
                                    is Int -> {
                                        if (!localPrefs.contains(k) || localPrefs.getInt(k, 0) != v) {
                                            putInt(k, v); diff[k] = v
                                        }
                                    }
                                    is Long -> {
                                        if (!localPrefs.contains(k) || localPrefs.getLong(k, 0L) != v) {
                                            putLong(k, v); diff[k] = v
                                        }
                                    }
                                    is Float -> {
                                        if (!localPrefs.contains(k) || localPrefs.getFloat(k, 0f) != v) {
                                            putFloat(k, v); diff[k] = v
                                        }
                                    }
                                    is String -> {
                                        if (!localPrefs.contains(k) || localPrefs.getString(k, null) != v) {
                                            putString(k, v); diff[k] = v
                                        }
                                    }
                                }
                            }
                        }
                        if (diff.isEmpty()) return
                        remotePrefs?.edit {
                            diff.forEach { (k, v) ->
                                when (v) {
                                    is Boolean -> putBoolean(k, v)
                                    is Int -> putInt(k, v)
                                    is Long -> putLong(k, v)
                                    is Float -> putFloat(k, v)
                                    is String -> putString(k, v)
                                }
                            }
                        }
                        syncViaBroadcast(diff)
                        val layout = diff[NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT] as? String
                        if (layout != null) qsLayoutCommitListeners.forEach { runCatching { it(layout) } }
                        Log.i(TAG, "event=sync_report result=merged keys=${diff.keys.joinToString(",")}")
                    }
                },
                IntentFilter(ACTION_SYNC_REPORT),
                ContextCompat.RECEIVER_EXPORTED
            )
        }.onFailure {
            Log.w(TAG, "event=sync_report result=register_fail err=${it.message}")
        }
    }

    /** 请求所有作用域进程回传当前生效配置快照（与 [syncViaBroadcast] 同一目标映射）。 */
    private fun requestConfigReport() {
        for (pkg in EXPECTED_SCOPE) {
            val target = if (pkg == "system") SYSTEM_SERVER_PACKAGE else pkg
            runCatching {
                appContext.sendBroadcast(
                    Intent(ACTION_CONFIG_REPORT_REQUEST).setPackage(target)
                )
            }.onFailure {
                Log.w(TAG, "event=config_report_req result=fail target=$target err=${it.message}")
            }
        }
    }

    /** App 冷启动后主动请 SystemUI 重推真实候选磁贴（含第三方 TileService，避免推送在后台期间丢失）。 */
    private fun requestQsTilesSync() {
        runCatching {
            appContext.sendBroadcast(Intent(ACTION_REQUEST_QS_TILES).setPackage("com.android.systemui"))
        }.onFailure {
            Log.w(TAG, "event=qs_tiles_req result=fail err=${it.message}")
        }
    }

    /**
     * 经广播通道同步配置：发给**所有作用域进程**内安装的 Hook
     * （[com.Nevkythera.OnyxUIEnhance.Nevis.xposed.ConfigSyncHook]）。
     *
     * ★ 按 [EXPECTED_SCOPE] 逐包定向发送。作用域条目 `"system"` 是 LSPosed 的名字、
     *   不是真实包名，必须映射成 [SYSTEM_SERVER_PACKAGE]（`"android"`）后**照常发送**。
     *   早期还原版在这里 `continue` 跳过，导致 framework 进程的 HookConfigCache
     *   永远收不到配置、QS 下沉的 system_server 侧开关恒为 false（实机验证失效）。
     *   原包 0.2.47 的 XposedRepo.syncViaBroadcast 正是把 `"system"` 替换为该系统包名。
     *
     * 与服务绑定完全无关，服务绑定失效时也照常工作。
     */
    private fun syncViaBroadcast(values: Map<String, Any?>) {
        val kv = Bundle()
        values.forEach { (k, v) ->
            when (v) {
                is Boolean -> kv.putBoolean(k, v)
                is Int -> kv.putInt(k, v)
                is Long -> kv.putLong(k, v)
                is Float -> kv.putFloat(k, v)
                is String -> kv.putString(k, v)
            }
        }
        if (kv.isEmpty) return
        for (pkg in EXPECTED_SCOPE) {
            // "system" 是作用域条目名；system_server 的 Context 包名为 "android"，
            // setPackage("android") 能定向到 framework 侧动态注册的广播接收器。
            val target = if (pkg == "system") SYSTEM_SERVER_PACKAGE else pkg
            runCatching {
                appContext.sendBroadcast(
                    Intent(ACTION_SYNC_CONFIG)
                        .setPackage(target)
                        .putExtra(EXTRA_GROUP, REMOTE_PREFS_NAME)
                        .putExtra(EXTRA_KV, kv)
                )
            }.onFailure {
                Log.w(TAG, "event=sync_broadcast result=fail target=$target err=${it.message}")
            }
        }
    }

    // ---------------------------------------------------------------- 作用域

    /** 当前生效的作用域（服务未绑定/模块未激活时为空表）。 */
    fun currentScope(): List<String> = service?.scope.orEmpty()

    /** 缺失的作用域（[EXPECTED_SCOPE] − 当前，顺序跟随期望表）。 */
    fun missingScope(): List<String> =
        EXPECTED_SCOPE.filterNot { currentScope().contains(it) }

    /**
     * 探测各作用域的 Hook 是否生效（首页状态卡「Hook 无响应」黄色态的数据源）。
     *
     * ## 判定口径（v298 重写 = 框架权威数据 [XposedService.runningTargets]）
     * runningTargets 是框架维护的"当前已注入本模块且正在运行的目标进程"清单，每条含
     * processName / pid / loadedVersionCode。App 通过 binder 直接查询，**不依赖被 hook
     * 进程主动上报**（广播/文件/日志三条通道在该 ROM 上都不可靠，见 companion 注释）。
     *
     * 对每个静态作用域 [ScopeTarget]：
     *  - **system_server（系统框架）特殊**：它就是框架服务的宿主，服务能绑定即证明 Hook 生效，
     *    且它通常不出现在 runningTargets → 恒判响应，绝不按"缺席"误报（重启后必现的坑）。
     *  - 清单中无对应 processName：
     *    · [ScopeTarget.isResident] 常驻进程（systemui / launcher）——
     *      它们理应一直在跑，缺席即 Hook 没挂上 → 判未响应；
     *    · 非常驻（settings / deskclock）—— 只是当前没启动，不误报。
     *  - 清单中有但 [HookedTarget.loadedVersionCode] < 当前模块版本 → 代码是旧的、
     *      模块更新后尚未重载 → 判未响应（提示重启作用域）。
     *
     * ## 安全阀
     *  - 服务未绑定（模块未激活）→ 空表，状态卡走"未激活"态，不显示黄卡；
     *  - 清单整表为空（框架刚绑定尚未刷新目标）→ 空表，避免冷启动瞬间全误报。
     *
     * @param onDone 回调：无响应的作用域条目名列表（scopeKey），空表 = 无需修复。
     *   同步查询几个字段后同步回调，调用方在主线程 LaunchedEffect 中调用。
     */
    fun probeAliveScopes(onDone: (List<String>) -> Unit) {
        val s = service
        if (s == null) {
            Log.w(TAG, "event=probe_scopes result=skip reason=service_not_bound")
            onDone(emptyList())
            return
        }
        val targets = runCatching { s.runningTargets }.getOrNull().orEmpty()
        // 安全阀：框架尚未刷新运行目标时不要误报，等下一次打开应用再判。
        if (targets.isEmpty()) {
            Log.w(TAG, "event=probe_scopes result=skip reason=running_targets_empty")
            onDone(emptyList())
            return
        }
        val currentVersion = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).longVersionCode
        }.getOrDefault(0L)

        // processName → 已加载的模块版本。system_server 在框架里可能记作 "system_server"
        // 或 "android"，两种都认（与 syncViaBroadcast 的包名映射同理）。
        val versionByProcess = HashMap<String, Long>()
        for (t in targets) {
            val name = t.processName
            val ver = t.loadedVersionCode
            versionByProcess[name] = ver
            if (name == SYSTEM_SERVER_PACKAGE || name == "system_server") {
                versionByProcess["system_server"] = ver
                versionByProcess[SYSTEM_SERVER_PACKAGE] = ver
            }
        }

        val responded = mutableListOf<String>()
        val unresponsive = mutableListOf<String>()
        for (scope in ScopeTarget.entries) {
            // ★ v317 system_server（系统框架）判定 —— 修"装新版没重启仍显示正常"的漏报。
            //   历史根因：v298~v316 全靠 runningTargets 上报的 loadedVersionCode 判版本，
            //     但这台 ROM 上 system_server 常年缺席该清单 → ver=null → 恒判响应 → 漏报。
            //   现在改三重信号（优先级从高到低）：
            //     ① 版本戳系统属性 debug.nevis.ss_version —— system_server 的 hook 在
            //        loadSystem 亲笔写入本进程加载的 versionCode，最权威，且不依赖
            //        /data/local/tmp 写权限。读到即以它为准。
            //     ② runningTargets 里 system_server/android 的 loadedVersionCode（读不到①时兜底）。
            //     ③ 常驻进程（systemui/launcher）版本落后 —— "模块整体更新但没重启"的旁证。
            //   全部信号都读不到 → 调整"服务绑定即响应"（保留冷启动防误报兜底）。
            if (scope == ScopeTarget.SYSTEM_SERVER) {
                val stampVer = readSystemServerStamp()
                val rtVer = versionByProcess["system_server"] ?: versionByProcess[SYSTEM_SERVER_PACKAGE]
                val residentStale = listOf(ScopeTarget.SYSTEM_UI, ScopeTarget.LAUNCHER)
                    .mapNotNull { versionByProcess[it.processName] }
                    .any { it > 0 && currentVersion > 0 && it < currentVersion }
                val loadedForLog = stampVer ?: rtVer
                val reason = when {
                    stampVer != null && currentVersion > 0 && stampVer < currentVersion ->
                        "stale_version(stamp):$stampVer<$currentVersion"
                    stampVer != null -> null // 版本戳读到且不是旧版 → 权威判响应
                    rtVer != null && currentVersion > 0 && rtVer < currentVersion ->
                        "stale_version(target):$rtVer<$currentVersion"
                    residentStale -> "stale_version(resident_not_restarted)<$currentVersion"
                    else -> null
                }
                if (reason == null) responded += scope.scopeKey else unresponsive += scope.scopeKey
                Log.i(
                    TAG,
                    "event=probe_scope scope=${scope.scopeKey} process=system_server " +
                        "stamp=${stampVer ?: "-"} rt=${rtVer ?: "-"} residentStale=$residentStale " +
                        "loaded=${loadedForLog ?: "-"} current=$currentVersion " +
                        "result=${if (reason == null) "ok" else reason}"
                )
                continue
            }
            val ver = versionByProcess[scope.processName]
            val reason = when {
                ver == null && scope.isResident -> "absent_resident"
                ver != null && currentVersion > 0 && ver < currentVersion -> "stale_version:$ver<$currentVersion"
                else -> null
            }
            if (reason == null) responded += scope.scopeKey else unresponsive += scope.scopeKey
            Log.i(
                TAG,
                "event=probe_scope scope=${scope.scopeKey} process=${scope.processName} " +
                    "loaded=${ver ?: "-"} current=$currentVersion " +
                    "result=${if (reason == null) "ok" else reason}"
            )
        }
        Log.i(
            TAG,
            "event=probe_scopes result=done running=${targets.size} " +
                "responded=${responded.joinToString(",")} unresponsive=${unresponsive.joinToString(",")}"
        )
        onDone(unresponsive)
    }

    // --------------------------------------------- 开发者选项：Hook 状态快照（带时间戳）

    /** 单个作用域的 Hook 状态快照（「开发人员选项」页显示用）。 */
    data class ScopeState(
        val scopeKey: String,
        val alive: Boolean,
        /** 最近一次确认存活的墙钟毫秒；null = 进程启动以来从未确认过。 */
        val lastSeenAt: Long?,
    )

    /**
     * 各作用域「最近一次确认存活」的墙钟时间，进程内维护、跨页面共享。
     * 判存活时刷新为当前时间；判未响应时保留上次值，供 UI 显示「未响应 · 最后心跳 HH:mm:ss」。
     */
    private val lastAliveWallMs =
        java.util.Collections.synchronizedMap(mutableMapOf<String, Long>())

    /**
     * 各作用域 Hook 状态快照 —— 「开发人员选项」页每秒轮询的数据源。
     *
     * ★ 判定口径与 [probeAliveScopes] 完全一致：[XposedService.runningTargets] +
     *   system_server 版本戳文件（权威数据，不依赖被 hook 进程上报）。**绝不读文件心跳**
     *   `/data/local/tmp/nevis_probe/` —— 那条通道在本机 ROM 上写失败/被清，v298 起已废弃
     *   （见 companion 注释），开发者选项页旧实现读它才导致「一直检测不到」。
     *
     * 时间戳语义：权威通道没有心跳写入时刻，故以「最近一次确认存活的时刻」代替 —— 每次判
     * 存活即刷新 [lastSeenAt] 为当前墙钟时间，UI 上显示为心跳时间，随实时监测滚动。
     *
     * 安全阀：服务未绑定 / runningTargets 尚未刷新（空表）时一律判未响应且不刷新时间戳，
     * 与 [probeAliveScopes] 的冷启动防误报口径一致。
     */
    fun probeScopeStates(): Map<String, ScopeState> {
        val s = service
        val targets = if (s == null) {
            emptyList()
        } else {
            runCatching { s.runningTargets }.getOrNull().orEmpty()
        }
        val now = System.currentTimeMillis()
        if (targets.isEmpty()) {
            // 数据不可用：保留历史时间戳，但一律判未响应（避免冷启动误报「全部存活」）。
            return ScopeTarget.entries.associate { scope ->
                scope.scopeKey to ScopeState(scope.scopeKey, false, lastAliveWallMs[scope.scopeKey])
            }
        }

        val currentVersion = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).longVersionCode
        }.getOrDefault(0L)

        // processName → 已加载版本；system_server 记作 "system_server" 或 "android"，两种都认。
        val versionByProcess = HashMap<String, Long>()
        for (t in targets) {
            val name = t.processName
            val ver = t.loadedVersionCode
            versionByProcess[name] = ver
            if (name == SYSTEM_SERVER_PACKAGE || name == "system_server") {
                versionByProcess["system_server"] = ver
                versionByProcess[SYSTEM_SERVER_PACKAGE] = ver
            }
        }

        // 判定规则与 probeAliveScopes 逐字一致（system_server 三重信号 / 常驻缺席 / 版本落后）。
        fun aliveOf(scope: ScopeTarget): Boolean {
            if (scope == ScopeTarget.SYSTEM_SERVER) {
                val stampVer = readSystemServerStamp()
                val rtVer = versionByProcess["system_server"] ?: versionByProcess[SYSTEM_SERVER_PACKAGE]
                val residentStale = listOf(ScopeTarget.SYSTEM_UI, ScopeTarget.LAUNCHER)
                    .mapNotNull { versionByProcess[it.processName] }
                    .any { it > 0 && currentVersion > 0 && it < currentVersion }
                return when {
                    stampVer != null && currentVersion > 0 && stampVer < currentVersion -> false
                    stampVer != null -> true
                    rtVer != null && currentVersion > 0 && rtVer < currentVersion -> false
                    residentStale -> false
                    else -> true
                }
            }
            val ver = versionByProcess[scope.processName]
            return when {
                ver == null && scope.isResident -> false
                ver != null && currentVersion > 0 && ver < currentVersion -> false
                else -> true
            }
        }

        return ScopeTarget.entries.associate { scope ->
            val alive = aliveOf(scope)
            if (alive) lastAliveWallMs[scope.scopeKey] = now
            scope.scopeKey to ScopeState(
                scopeKey = scope.scopeKey,
                alive = alive,
                lastSeenAt = lastAliveWallMs[scope.scopeKey],
            )
        }
    }

    /**
     * 读取 system_server 的 hook 写入的版本戳：优先系统属性 [SYSTEM_SERVER_VERSION_PROP]，
     * 读不到再兜底旧版文件。内容是纯数字 versionCode；均读不到时返回 null，
     * 让 [probeAliveScopes] 调整到 runningTargets 旁证判定。
     */
    private fun readSystemServerStamp(): Long? {
        val fromProp = runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            cls.getMethod("get", String::class.java, String::class.java)
                .invoke(null, SYSTEM_SERVER_VERSION_PROP, "") as? String
        }.getOrNull()?.trim()?.toLongOrNull()
        if (fromProp != null) return fromProp
        return runCatching {
            java.io.File(SYSTEM_SERVER_VERSION_FILE).readText().trim().toLongOrNull()
        }.getOrNull()
    }

    /**
     * 向框架**申请作用域**（首页作用域缺失卡片的点击动作）。
     *
     * LSPosed 收到后会弹审批对话框等待确认；通过/拒绝都在 [onApproved] /
     * [onFailed] 回调（保证切回**主线程**）。
     */
    fun requestScope(
        packages: List<String>,
        onApproved: (List<String>) -> Unit,
        onFailed: (String) -> Unit
    ) {
        val s = service
        if (s == null) {
            Log.w(TAG, "event=scope_request result=fail reason=service_not_bound")
            onFailed("")
            return
        }
        val main = Handler(Looper.getMainLooper())
        runCatching {
            s.requestScope(packages, object : XposedService.OnScopeEventListener {
                override fun onScopeRequestApproved(approved: List<String>) {
                    Log.i(TAG, "event=scope_request result=approved scope=${s.scope.orEmpty()}")
                    refreshInfo(s)
                    main.post { onApproved(approved) }
                }

                override fun onScopeRequestFailed(message: String) {
                    Log.w(TAG, "event=scope_request result=failed reason=${message.orEmpty()}")
                    main.post { onFailed(message.orEmpty()) }
                }
            })
        }.onFailure { e ->
            Log.w(TAG, "event=scope_request result=fail reason=${e.message}")
            main.post { onFailed(e.message.orEmpty()) }
        }
    }

    private fun refreshInfo(s: XposedService) {
        info = buildInfo(s)
        onServiceInfoChanged?.invoke(info)
    }

    private fun buildInfo(s: XposedService): FrameworkInfo? = runCatching {
        FrameworkInfo(
            name = s.frameworkName.orEmpty(),
            version = s.frameworkVersion.orEmpty(),
            apiVersion = s.apiVersion,
            scope = s.scope.orEmpty()
        )
    }.getOrNull()

    // ---------------------------------------------------------------- 读写

    fun getBoolean(key: String, def: Boolean): Boolean = localPrefs.getBoolean(key, def)
    fun contains(key: String): Boolean = localPrefs.contains(key)
    fun getInt(key: String, def: Int): Int = localPrefs.getInt(key, def)
    fun getLong(key: String, def: Long): Long = localPrefs.getLong(key, def)
    fun getFloat(key: String, def: Float): Float = localPrefs.getFloat(key, def)
    fun getString(key: String, def: String): String = localPrefs.getString(key, def) ?: def

    /**
     * 写入并同步到远程（若已激活）。
     *
     * 同步走双通道：
     *  1. 服务已绑定 → 直接写远程偏好（官方路径）；
     *  2. **广播** → SystemUI 内的 Hook 代写（[syncViaBroadcast]，服务绑定失效时
     *     的兜底，且比服务更稳：不依赖 daemon 的 binder 推送）。两条都发，幂等。
     *
     * ★ 门控落地后：需要重载作用域的配置项在**确认**之前不会走到这里（它们停留在
     *   pending 区），确认时统一调用本方法批量写入。见 docs/热重载门控设计.md。
     */
    fun setBoolean(key: String, value: Boolean, syncRemote: Boolean = true) {
        localPrefs.edit { putBoolean(key, value) }
        if (syncRemote) {
            remotePrefs?.edit { putBoolean(key, value) }
            syncViaBroadcast(mapOf(key to value))
        }
    }

    fun setInt(key: String, value: Int, syncRemote: Boolean = true) {
        localPrefs.edit { putInt(key, value) }
        if (syncRemote) {
            remotePrefs?.edit { putInt(key, value) }
            syncViaBroadcast(mapOf(key to value))
        }
    }

    fun setLong(key: String, value: Long, syncRemote: Boolean = true) {
        localPrefs.edit { putLong(key, value) }
        if (syncRemote) {
            remotePrefs?.edit { putLong(key, value) }
            syncViaBroadcast(mapOf(key to value))
        }
    }

    fun setFloat(key: String, value: Float, syncRemote: Boolean = true) {
        localPrefs.edit { putFloat(key, value) }
        if (syncRemote) {
            remotePrefs?.edit { putFloat(key, value) }
            syncViaBroadcast(mapOf(key to value))
        }
    }

    fun setString(key: String, value: String, syncRemote: Boolean = true) {
        localPrefs.edit { putString(key, value) }
        if (syncRemote) {
            remotePrefs?.edit { putString(key, value) }
            syncViaBroadcast(mapOf(key to value))
        }
    }

    /**
     * App 绑定服务时的双向合并（替代原「本地全量覆盖远程」）：
     *  1. 远端已有而本地缺失/不同的键回填 committed（回收 SystemUI 内编辑保存的配置）；
     *  2. 请各作用域回报进程内生效快照（兼容远程偏好只读的实现）；
     *  3. 把合并后的 committed 统一广播给所有作用域；
     *  4. 主动请求 SystemUI 重推候选磁贴（含第三方 TileService）。
     */
    private fun mergeOnBind() {
        val remote = remotePrefs
        if (remote != null) {
            val merged = HashMap<String, Any?>()
            val local = localPrefs.all
            remote.all.forEach { (k, v) ->
                if (v != null && v != local[k]) merged[k] = v
            }
            if (merged.isNotEmpty()) {
                localPrefs.edit(commit = true) {
                    merged.forEach { (k, v) ->
                        when (v) {
                            is Boolean -> putBoolean(k, v)
                            is Int -> putInt(k, v)
                            is Long -> putLong(k, v)
                            is Float -> putFloat(k, v)
                            is String -> putString(k, v)
                        }
                    }
                }
                val layout = merged[NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT] as? String
                if (layout != null) qsLayoutCommitListeners.forEach { runCatching { it(layout) } }
                Log.i(TAG, "event=merge_on_bind result=remote_restore keys=${merged.keys.joinToString(",")}")
            }
        }
        requestConfigReport()
        syncViaBroadcast(localPrefs.all)
        requestQsTilesSync()
    }

    // ------------------------------------------------- 热重载 / 重启作用域

    /**
     * 对**指定进程名**的运行目标请求框架热重载。
     *
     * @param processNames 目标进程名集合（来自 [ScopeTarget.processName]）。
     *   为空时直接回调空结果，不去问框架。
     * @param onlyStale true = 只重载「模块版本过旧」的进程（模块自更新后的自动生效路径）。
     * @param onDone 每个目标一条结果，统一在**主线程**回调。
     */
    fun hotReloadTargets(
        processNames: Set<String>,
        onlyStale: Boolean = false,
        onDone: (List<TargetReloadResult>) -> Unit
    ) {
        val s = service
        if (s == null || processNames.isEmpty()) {
            onDone(emptyList())
            return
        }
        val currentVersion = runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).longVersionCode }.getOrDefault(0L)
        val targets = runCatching { s.runningTargets }.getOrNull().orEmpty()
            .filter { it.processName in processNames }
            .filter { !onlyStale || it.loadedVersionCode != currentVersion }
        if (targets.isEmpty()) {
            onDone(emptyList())
            return
        }
        val main = Handler(Looper.getMainLooper())
        val results = CopyOnWriteArrayList<TargetReloadResult>()
        val remaining = AtomicInteger(targets.size)
        val settle = Runnable {
            if (remaining.decrementAndGet() == 0) main.post { onDone(results.toList()) }
        }
        for (t in targets) {
            runCatching {
                s.hotReloadModule(t, Bundle(), object : XposedService.HotReloadCallback {
                    override fun onHotReloadResult(target: HookedTarget, result: HotReloadResult) {
                        val ok = result.status == HotReloadResult.Status.SUCCEEDED ||
                            result.status == HotReloadResult.Status.IN_PROGRESS
                        results += TargetReloadResult(
                            processName = target.processName,
                            pid = target.pid,
                            ok = ok,
                            status = result.status,
                            message = result.message
                        )
                        Log.i(
                            TAG,
                            "event=hot_reload target=${target.processName} pid=${target.pid} " +
                                "result=${if (ok) "ok" else "fail"} status=${result.status} " +
                                "msg=${result.message}"
                        )
                        settle.run()
                    }
                })
            }.onFailure { e ->
                results += TargetReloadResult(
                    processName = t.processName,
                    pid = t.pid,
                    ok = false,
                    status = null,
                    message = e.message
                )
                Log.w(
                    TAG,
                    "event=hot_reload target=${t.processName} result=fail " +
                        "ex=${e.javaClass.simpleName}: ${e.message}"
                )
                settle.run()
            }
        }
    }
}

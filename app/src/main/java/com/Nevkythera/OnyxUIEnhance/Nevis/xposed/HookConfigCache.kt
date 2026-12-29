package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap

/**
 * Hook 进程内的配置缓存 —— **每个被注入的作用域进程各持有一份**。
 *
 * ## 为什么需要它（「勾上应用、重启后划卡还是不删进程」的根因）
 *
 * 配置原本只有一条通道：App 侧 `XposedService.getRemotePreferences()` 写 →
 * Hook 侧 `YukiModule.getRemotePreferences()` 读同一份文件。但实测在部分
 * 设备/框架组合上存在两个断点：
 *  1. daemon 向模块 App 推送服务 binder 静默失效 → App 拿不到 `XposedService`，
 *     `remotePrefs` 恒为 null，`setString()` 只写了 App 本地偏好；
 *  2. Hook 进程内 `getRemotePreferences()` 是**只读**实现
 *     （`UnsupportedOperationException: Read only implementation`），
 *     [ConfigSyncHook] 里的 `editor.commit()` 会抛异常被吞掉。
 *
 * 结果：App 提交的「划卡结束进程」白名单根本到不了桌面进程，
 * `LauncherHooks.maybeKillSwipedApp()` 读到的永远是空串 → 划卡不杀进程。
 *
 * ## 本缓存打通的可靠通道
 *
 * App 用**定向广播**把键值直接送进 Hook 进程（不经过 daemon / 远程偏好）：
 * `setPackage("com.android.launcher3")` → 桌面进程内 [ConfigSyncHook] 的接收器
 * → [apply] 写进本进程内存 → `LauncherHooks` 读取时**优先命中缓存**。
 *
 * 广播是「变更触发」的一次性事件，进程重启后内存会清空；因此 [ConfigSyncHook]
 * 注册成功后会主动发 `ACTION_SYNC_REQUEST` 请 App 回一份**全量**配置重建缓存。
 * 这样「确认改动 → 广播即时生效」与「重启桌面 → 全量重建」两条路径都闭合。
 *
 * 读远程偏好仍作为兜底保留：框架实现正常时它本来就是实时生效的。
 */
object HookConfigCache {

    private val values = ConcurrentHashMap<String, Any>()

    /** 每收到一次同步广播自增，仅供日志诊断比对（写入顺序无并发要求）。 */
    @Volatile
    var revision: Int = 0
        private set

    /**
     * 合并一批键值（在 `BroadcastReceiver.onReceive` 里同步调用）。
     * 只接受偏好支持的基本类型；其余类型视为删除该键。
     */
    fun apply(kv: Bundle) {
        for (k in kv.keySet()) {
            @Suppress("DEPRECATION")
            when (val v = kv.get(k)) {
                is Boolean, is Int, is Long, is Float, is String -> values[k] = v
                else -> values.remove(k)
            }
        }
        revision++
    }

    /** 从远程偏好整表灌入缓存：热重载重建单例后立即恢复框架侧已落盘的配置。 */
    fun apply(all: Map<String, Any?>) {
        for ((k, v) in all) {
            when (v) {
                is Boolean, is Int, is Long, is Float, is String -> values[k] = v
                else -> values.remove(k)
            }
        }
        revision++
    }

    /** 导出当前进程内生效快照，供 App 绑定服务时回填 committed（覆盖远程偏好只读场景）。 */
    fun snapshot(): Bundle = Bundle().apply {
        for ((k, v) in values) {
            when (v) {
                is Boolean -> putBoolean(k, v)
                is Int -> putInt(k, v)
                is Long -> putLong(k, v)
                is Float -> putFloat(k, v)
                is String -> putString(k, v)
            }
        }
    }

    /** 缓存里是否已有该键（区分「缓存没这条」与「缓存里是默认值」）。 */
    fun contains(key: String): Boolean = values.containsKey(key)

    fun getBoolean(key: String, def: Boolean): Boolean = values[key] as? Boolean ?: def
    fun getInt(key: String, def: Int): Int = values[key] as? Int ?: def
    fun getLong(key: String, def: Long): Long = values[key] as? Long ?: def
    fun getFloat(key: String, def: Float): Float = values[key] as? Float ?: def
    fun getString(key: String, def: String): String = values[key] as? String ?: def
}

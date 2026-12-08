package com.Nevkythera.OnyxUIEnhance.Nevis.data

import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import org.json.JSONObject

/**
 * pending 区（`nevis_pending`）：使用者改了但**还没确认应用**的配置改动。
 *
 * 与 committed 区（`nevis_prefs`，Hook 侧可见）完全隔离 —— 只有
 * [PendingScopesActivity] 里使用者确认后才由 [commitAll] 批量合并进 committed
 * 并推送远程。详细设计见 docs/热重载门控设计.md。
 *
 * 存储格式：每个键一条 JSON（`{"t":"b|s|f|l","v":...}`）——SharedPreferences
 * 无法按键查类型，带类型前缀最省事且不怕键值类型冲突。
 *
 * 受影响作用域不做持久化：每次由 [dirtyScopes] 从 pending 键 ×
 * [NevisConfig.SCOPE_TAGS] 现算，避免两份数据不同步。
 */
/** 一条待应用改动：偏好键 + 新值 + 改动前旧值 + 界面显示名 + 受影响作用域。 */
data class PendingChange(
    val key: String,
    val value: Any,
    val oldValue: Any,
    val labelRes: Int?,
    val scopes: Set<ScopeTarget>,
)

object PendingStore {

    private const val TAG = "Nevis"

    /**
     * pending 区变更计数（**全局** Compose 状态）。
     *
     * 必须放在 PendingStore 顶层而不是某个 ConfigStore 实例上：每个 Activity /
     * 页面都各自 new ConfigStore，写开关的实例和画重启菜单的实例不是同一个 ——
     * tick 挂实例上菜单永远收不到通知（表现为"开关拨了、菜单两项还是灰"）。
     * 读它即可获得响应式刷新（见 ConfigStore.reactivePendingCount）。
     */
    val tick = mutableStateOf(0)

    private fun prefs(repo: XposedRepo): SharedPreferences = repo.pendingPrefs()

    // ---------------------------------------------------------------- 读写

    /** 写入一条 pending 改动（支持 Boolean / Int / Long / Float / String）。 */
    fun put(repo: XposedRepo, key: String, value: Any) {
        val body = when (value) {
            is Boolean -> JSONObject().put("t", "b").put("v", value)
            is Int -> JSONObject().put("t", "i").put("v", value)
            is Long -> JSONObject().put("t", "l").put("v", value)
            is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
            is String -> JSONObject().put("t", "s").put("v", value)
            else -> return
        }
        prefs(repo).edit { putString(key, body.toString()) }
        tick.value++
    }

    /** 读取一条 pending 改动（还原为原始类型），不存在时返回 null。 */
    fun get(repo: XposedRepo, key: String): Any? = runCatching {
        val raw = prefs(repo).getString(key, null) ?: return@runCatching null
        val o = JSONObject(raw)
        when (o.getString("t")) {
            "b" -> o.getBoolean("v")
            "i" -> o.getInt("v")
            "l" -> o.getLong("v")
            "f" -> o.getDouble("v").toFloat()
            "s" -> o.getString("v")
            else -> null
        }
    }.getOrNull()

    fun remove(repo: XposedRepo, key: String) {
        prefs(repo).edit { remove(key) }
        tick.value++
    }

    fun keys(repo: XposedRepo): Set<String> = prefs(repo).all.keys

    fun count(repo: XposedRepo): Int = keys(repo).size

    // ---------------------------------------------------------------- 聚合

    /**
     * 按 [NevisConfig.SCOPE_TAGS] 把 pending 改动聚合到作用域：
     * 作用域 → 计入它的改动条数（一个键可同时计入多个作用域）。
     */
    fun dirtyScopes(repo: XposedRepo): Map<ScopeTarget, Int> {
        val counts = HashMap<ScopeTarget, Int>()
        for (key in keys(repo)) {
            val scopes = NevisConfig.SCOPE_TAGS[key] ?: continue
            for (s in scopes) counts.merge(s, 1, Int::plus)
        }
        return counts
    }

    /**
     * 「具体改动」清单：把 pending 区每条记录翻译为可展示的 [PendingChange]。
     * 显示名取自 [NevisConfig.CONFIG_LABELS]；漏登记的键 labelRes 为 null，
     * 由 UI 兜底显示键名，避免新配置忘了登记就整项消失。
     */
    fun changes(repo: XposedRepo): List<PendingChange> = keys(repo)
        .mapNotNull { key ->
            val value = get(repo, key) ?: return@mapNotNull null
            PendingChange(
                key = key,
                value = value,
                oldValue = oldCommittedValue(repo, key, value),
                labelRes = NevisConfig.CONFIG_LABELS[key],
                scopes = NevisConfig.SCOPE_TAGS[key] ?: emptySet(),
            )
        }
        .sortedBy { it.key }

    /**
     * 读取改动前的 committed 旧值（用于「具体改动」卡片展示 旧→新）。
     * 按 [value] 的类型从 [XposedRepo.committedPrefs] 取；键不存在时退回该类型零值
     * （Boolean=false、数值=0、String=""），对应「首次开启 / 默认值」的语义。
     */
    private fun oldCommittedValue(repo: XposedRepo, key: String, value: Any): Any {
        val p = repo.committedPrefs()
        return when (value) {
            is Boolean -> if (p.contains(key)) p.getBoolean(key, false) else false
            is Int -> if (p.contains(key)) p.getInt(key, 0) else 0
            is Long -> if (p.contains(key)) p.getLong(key, 0L) else 0L
            is Float -> if (p.contains(key)) p.getFloat(key, 0f) else 0f
            is String -> if (p.contains(key)) p.getString(key, "") ?: "" else ""
            else -> value
        }
    }

    // ---------------------------------------------------------------- 提交

    /**
     * 确认动作的最终执行端：pending 全量合并进 committed（本地 + 远程）并清空。
     *
     * 必须在**执行热重载/重启之前**调用 —— 先让 committed 就位，随后重载的
     * 进程无论走框架热重载还是被杀重启，都能读到新配置。
     */
    fun commitAll(repo: XposedRepo) {
        val snapshot = prefs(repo).all.toMap()
        for ((key, raw) in snapshot) {
            val value = runCatching {
                val o = JSONObject(raw as String)
                when (o.getString("t")) {
                    "b" -> o.getBoolean("v")
                    "i" -> o.getInt("v")
                    "l" -> o.getLong("v")
                    "f" -> o.getDouble("v").toFloat()
                    "s" -> o.getString("v")
                    else -> null
                }
            }.getOrNull() ?: continue
            when (value) {
                is Boolean -> repo.setBoolean(key, value)
                is Int -> repo.setInt(key, value)
                is Long -> repo.setLong(key, value)
                is Float -> repo.setFloat(key, value)
                is String -> repo.setString(key, value)
            }
        }
        prefs(repo).edit { clear() }
        // ★ 248：确认动作常常紧跟着整机重启 / 杀进程。上面的 setBoolean 与这里的
        //   clear 都走 `edit {}`（apply 异步写盘），reboot 直接杀 zygote 时异步写盘
        //   可能来不及，committed 在重启后又变回旧值 —— 这正是使用者反馈的「点了重启
        //   系统，改动还是不生效」。同步落盘，保证「先生效、再重启」。
        repo.flushToDisk()
        tick.value++
        Log.i(TAG, "event=pending_commit result=ok count=${snapshot.size}")
    }
}

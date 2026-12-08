package com.Nevkythera.OnyxUIEnhance.Nevis.data

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FineCurve
import org.json.JSONArray
import org.json.JSONObject

/**
 * 「转场动画配置」导入器 —— 开发人员选项 → 导入转场动画配置。
 *
 * 与 [TransitionAnimExport] 严格对称：读取导出（或使用者编辑成模板）的 JSON，按 `type` /
 * `schema` 校验后，把 `overall`（总体调节原始偏好键）与 `fine`（精细曲线 5 路独立参数）
 * 逐键写回 committed（[XposedRepo.setInt]，`syncRemote=true` → 推远程 + 广播热重载）。
 *
 * ## 为什么直写 committed（不进 pending）
 * 5 种动画的数值参数（at_/tt_/ra_/su_/so_ 及 `_fc_*`）按设计**不登记 SCOPE_TAGS**：
 * hook 每次转场实时读 committed，草稿「应用」也是直写 committed 立即生效。导入走同一条
 * 通道，天然做到「导入即生效」，无需重启 system_server（那等于重启设备）。
 * 总开关（KEY_CUSTOM_*）不在此文件导出范围内，导入不动开关状态。
 *
 * ## 安全边界
 * - `type` 必须等于 [TransitionAnimExport.TYPE]，`schema` 在 [1, SCHEMA] 内，否则拒绝；
 * - `overall` 只接受 5 个 draftValues 键集合内的键，`fine` 只接受已知 14 个 prefix，
 *   避免畸形/恶意文件覆盖 master_switch 等无关偏好；
 * - 精细曲线分量做范围钳制（mode 0..1 / tdur 1..2000 / rate 1..100 / 控制点 -1..100）；
 * - 缺失的键跳过（支持只含部分字段的精简模板），不写默认值、不清空现有配置；
 * - 单键解析异常被吞掉并计入 skipped，不中断整次导入。
 */
object TransitionAnimImport {

    /** 配置文件类型/schema 不合法，或文件中没有任何可导入项。 */
    class InvalidConfigException(message: String) : Exception(message)

    /** 导入结果统计，供 UI 显示「已导入 N 项」。 */
    data class Result(
        val applied: Int,
        val skipped: Int,
        val sourceVersion: String?,
    )

    /** 已知的精细曲线 prefix（与导出端的 5 组 segments 逐字一致）。 */
    private val FINE_PREFIXES = setOf(
        "at_open_main", "at_open_par", "at_close_main", "at_close_par",
        "tt_open_main", "tt_open_par", "tt_close_main", "tt_close_par",
        "ra_s90e", "ra_s90x", "ra_s180e", "ra_s180x",
        "su", "so",
    )

    /**
     * 解析并应用导入。
     * @param json 文件全文（SAF 读入的 UTF-8 文本）。
     * @param repo 写入通道（直写 committed + 远程 + 广播）。
     * @param config 仅用于取 5 组 overall 白名单键集合（与导出单一数据源对齐）。
     */
    fun parseAndApply(json: String, repo: XposedRepo, config: ConfigStore): Result {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw InvalidConfigException("JSON 解析失败：${e.message ?: e.javaClass.simpleName}")
        }

        // ---- 校验 type / schema ----
        val type = runCatching { root.getString("type") }.getOrDefault("")
        if (type != TransitionAnimExport.TYPE) {
            throw InvalidConfigException("不是转场动画配置（type=$type）")
        }
        val schema = runCatching { root.getInt("schema") }.getOrDefault(-1)
        if (schema < 1 || schema > TransitionAnimExport.SCHEMA) {
            throw InvalidConfigException("不支持的配置版本（schema=$schema）")
        }

        val sourceVersion = root.optJSONObject("app")?.optString("version_name")?.takeIf { it.isNotBlank() }

        // overall 白名单：导出时 overall 的键正是这 5 组 draftValues 的键，天然对齐。
        val overallWhitelist = buildSet {
            addAll(config.activityTransitionDraftValues().keys)
            addAll(config.taskTransitionDraftValues().keys)
            addAll(config.rotationDraftValues().keys)
            addAll(config.screenOnUnlockDraftValues().keys)
            addAll(config.screenOffUnlockDraftValues().keys)
        }

        var applied = 0
        var skipped = 0

        // 直写 committed（syncRemote=true → hook 侧实时生效）。
        val write: (String, Int) -> Unit = { key, value ->
            repo.setInt(key, value)
            applied++
        }

        val animations = root.optJSONObject("animations")
            ?: throw InvalidConfigException("缺少 animations 节点")

        val groupNames = animations.keys()
        while (groupNames.hasNext()) {
            val groupName = groupNames.next()
            val group = animations.optJSONObject(groupName) ?: continue

            // ---------- overall：原始偏好键 → {value, ...} ----------
            group.optJSONObject("overall")?.let { ov ->
                val keys = ov.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key !in overallWhitelist) { skipped++; continue }
                    val raw = ov.opt(key)
                    val value = (raw as? Number)?.toInt()
                        ?: (raw as? JSONObject)?.optIntOrNull("value")
                    if (value == null) { skipped++; continue }
                    write(key, value)
                }
            }

            // ---------- fine：每 prefix 的 mode/tdur/5 路贝塞尔 ----------
            group.optJSONObject("fine")?.let { fine ->
                val prefixes = fine.keys()
                while (prefixes.hasNext()) {
                    val prefix = prefixes.next()
                    if (prefix !in FINE_PREFIXES) { skipped++; continue }
                    val node = fine.optJSONObject(prefix) ?: continue

                    node.optIntOrNull("mode")?.let { write(FineCurve.modeKey(prefix), it.coerceIn(FineCurve.MODE_OVERALL, FineCurve.MODE_FINE)) }
                    node.optIntOrNull("total_duration_ms")?.let {
                        write(FineCurve.totalDurKey(prefix), it.coerceIn(FineCurve.TOTAL_DUR_MIN, FineCurve.TOTAL_DUR_MAX))
                    }

                    node.optJSONArray("dimensions")?.let { dims -> applyDimensions(prefix, dims, write) { skipped++ } }
                }
            }
        }

        if (applied == 0) throw InvalidConfigException("未找到可导入的配置项")
        return Result(applied, skipped, sourceVersion)
    }

    /** 逐路写入 5 维精细曲线：bx1/by1/bx2/by2/rate。单路异常计入 skipped。 */
    private fun applyDimensions(
        prefix: String,
        dims: JSONArray,
        write: (String, Int) -> Unit,
        onSkip: () -> Unit,
    ) {
        for (i in 0 until dims.length()) {
            val d = runCatching { dims.getJSONObject(i) }.getOrNull() ?: run { onSkip(); continue }
            val dim = d.optString("dim", "")
            if (dim !in FineCurve.DIMS) { onSkip(); continue }
            // 4 个贝塞尔控制点（-1=跟随 / 0..100）。keyFor 按字段名分派到 FineCurve 的生成函数。
            fun keyFor(field: String): String = when (field) {
                "bx1" -> FineCurve.bx1(prefix, dim)
                "by1" -> FineCurve.by1(prefix, dim)
                "bx2" -> FineCurve.bx2(prefix, dim)
                else -> FineCurve.by2(prefix, dim) // "by2"
            }
            listOf("bx1", "by1", "bx2", "by2").forEach { field ->
                d.optIntOrNull(field)?.let { write(keyFor(field), it.coerceIn(-1, 100)) }
                    ?: onSkip()
            }
            d.optIntOrNull("rate")?.let { write(FineCurve.rate(prefix, dim), it.coerceIn(FineCurve.RATE_MIN, FineCurve.RATE_MAX)) }
                ?: onSkip()
        }
    }

    /** 字段存在且为整数时返回 Int，否则 null（兼容 desc 等非数值字段）。 */
    private fun JSONObject.optIntOrNull(name: String): Int? =
        if (has(name) && !isNull(name)) runCatching { getInt(name) }.getOrNull() else null
}

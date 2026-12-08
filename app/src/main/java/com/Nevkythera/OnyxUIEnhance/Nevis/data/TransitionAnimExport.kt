package com.Nevkythera.OnyxUIEnhance.Nevis.data

import com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.FineCurve
import org.json.JSONArray
import org.json.JSONObject

/**
 * 「转场动画配置」导出器 —— 开发人员选项 → 导出转场动画配置。
 *
 * ## 产物契约（供未来导入 / 全局配置导入导出共用）
 * 顶层固定三个字段：
 *  - `type`    : "nevis_transition_anim_config" —— 文件类型判别符，导入时据此识别；
 *  - `schema`  : 整数，JSON 结构版本（当前 1），未来字段增删据此做兼容迁移；
 *  - `app`     : 导出时的应用版本（versionName / versionCode / package），便于追溯。
 * 其余按 5 种动画分组，每组同时导出：
 *  - `overall` : 总体调节模式的原始偏好键（at_/tt_/ra_/su_/so_ 前缀）；
 *  - `fine`    : 精细调节模式的 5 路独立曲线（程序生成 _fc_ 键，逐维度展开）。
 * 每个键都附 `desc`/`unit`/`range` 说明，文件自解释 —— 便于直接编辑成动画模板后再导入。
 *
 * ## 数据来源
 * 全部读 [XposedRepo.committedPrefs]（Hook 侧真正看到的已应用值），缺失键用
 * [ConfigStore] 的默认值兜底，保证导出即「当前生效配置」的完整快照。
 */
object TransitionAnimExport {

    const val TYPE = "nevis_transition_anim_config"
    const val SCHEMA = 1

    /** 5 路维度的中文说明（与 [FineCurve.DIMS] 顺序一致）。 */
    private val DIM_LABELS = listOf("X位移", "Y位移", "缩放", "旋转", "不透明度")

    /**
     * 一段「精细曲线」的可读结构：模式 + 总时长 + 5 路（贝塞尔控制点 + 速率）。
     */
    private fun fineGroup(prefix: String, read: (String, Int) -> Int): JSONObject = JSONObject().apply {
        put("mode", read(FineCurve.modeKey(prefix), FineCurve.MODE_OVERALL))
        put("mode_desc", "0=总体调节(用overall的单曲线), 1=精细调节(用本对象5路独立曲线)")
        put("total_duration_ms", read(FineCurve.totalDurKey(prefix), 400))
        put("total_duration_desc", "精细模式总动画时长; 各路实际时长=total_duration_ms×rate/100")
        val dims = JSONArray()
        FineCurve.DIMS.forEachIndexed { idx, d ->
            dims.put(JSONObject().apply {
                put("dim", d)
                put("label", DIM_LABELS[idx])
                put("bx1", read(FineCurve.bx1(prefix, d), -1))
                put("by1", read(FineCurve.by1(prefix, d), -1))
                put("bx2", read(FineCurve.bx2(prefix, d), -1))
                put("by2", read(FineCurve.by2(prefix, d), -1))
                put("rate", read(FineCurve.rate(prefix, d), FineCurve.RATE_DEFAULT))
                put("bezier_desc", "三次贝塞尔P1=(bx1,by1),P2=(bx2,by2),值0..100;-1=跟随系统默认")
                put("rate_desc", "占满总时长比例,1..100=0.01x..1.00x;100=用满全程")
            })
        }
        put("dimensions", dims)
    }

    /** 把一组原始偏好键读成「键→值 + 说明」的可读对象。 */
    private fun overallGroup(
        keys: Map<String, Int>,
        read: (String, Int) -> Int,
        labels: Map<String, String> = emptyMap(),
    ): JSONObject = JSONObject().apply {
        keys.forEach { (k, def) ->
            put(k, JSONObject().apply {
                put("value", read(k, def))
                if (labels[k] != null) put("desc", labels[k])
            })
        }
    }

    /**
     * 构建完整导出 JSON。
     * @param config 仅用于取各键值兜底默认（[ConfigStore] 的 xxxDraftValues 快照）。
     */
    fun build(config: ConfigStore, repo: XposedRepo, packageName: String): JSONObject {
        val prefs = repo.committedPrefs()
        // 读已应用值；偏好里没有则用配置默认值兜底。
        fun read(key: String, def: Int): Int =
            if (prefs.contains(key)) prefs.getInt(key, def) else def

        val root = JSONObject().apply {
            put("type", TYPE)
            put("schema", SCHEMA)
            put("app", JSONObject().apply {
                put("version_name", BuildConfig.VERSION_NAME)
                put("version_code", BuildConfig.VERSION_CODE)
                put("package", packageName)
                put("exported_at", java.text.SimpleDateFormat(
                    "yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()
                ).format(java.util.Date()))
            })
            put("readme", "五种转场动画配置完整快照。overall=总体调节单曲线参数; fine=精细调节5路独立曲线(X/Y/缩放/旋转/不透明度)。可直接编辑数值做成模板, 未来导入工具按 type 识别、按 schema 兼容。")
        }

        val animations = JSONObject()

        // ---------- 1) 跨 Activity 过渡 ----------
        run {
            val c = config.activityTransitionDraftValues()
            val prefixes = listOf("at_open_main", "at_open_par", "at_close_main", "at_close_par")
            val fine = JSONObject()
            prefixes.forEach { fine.put(it, fineGroup(it, ::read)) }
            animations.put("activity_transition", JSONObject().apply {
                put("label", "跨Activity过渡动画")
                put("overall", overallGroup(c, ::read))
                put("fine", fine)
                put("segments", JSONArray().apply {
                    prefixes.forEach { put(it) }
                })
            })
        }

        // ---------- 2) 跨 Task 过渡 ----------
        run {
            val c = config.taskTransitionDraftValues()
            val prefixes = listOf("tt_open_main", "tt_open_par", "tt_close_main", "tt_close_par")
            val fine = JSONObject()
            prefixes.forEach { fine.put(it, fineGroup(it, ::read)) }
            animations.put("task_transition", JSONObject().apply {
                put("label", "跨Task过渡动画")
                put("overall", overallGroup(c, ::read))
                put("fine", fine)
                put("segments", JSONArray().apply {
                    prefixes.forEach { put(it) }
                })
            })
        }

        // ---------- 3) 自定义旋转 ----------
        run {
            val c = config.rotationDraftValues()
            val prefixes = listOf("ra_s90e", "ra_s90x", "ra_s180e", "ra_s180x")
            val fine = JSONObject()
            prefixes.forEach { fine.put(it, fineGroup(it, ::read)) }
            animations.put("rotation", JSONObject().apply {
                put("label", "自定义旋转动画")
                put("overall", overallGroup(c, ::read))
                put("fine", fine)
                put("segments", JSONArray().apply {
                    prefixes.forEach { put(it) }
                })
            })
        }

        // ---------- 4) 亮屏解锁 ----------
        run {
            val c = config.screenOnUnlockDraftValues()
            animations.put("screen_on_unlock", JSONObject().apply {
                put("label", "亮屏解锁动画")
                put("overall", overallGroup(c, ::read))
                put("fine", JSONObject().apply { put("su", fineGroup("su", ::read)) })
                put("segments", JSONArray().put("su"))
            })
        }

        // ---------- 5) 息屏解锁 ----------
        run {
            val c = config.screenOffUnlockDraftValues()
            animations.put("screen_off_unlock", JSONObject().apply {
                put("label", "息屏解锁动画")
                put("overall", overallGroup(c, ::read))
                put("fine", JSONObject().apply { put("so", fineGroup("so", ::read)) })
                put("segments", JSONArray().put("so"))
            })
        }

        root.put("animations", animations)
        return root
    }
}

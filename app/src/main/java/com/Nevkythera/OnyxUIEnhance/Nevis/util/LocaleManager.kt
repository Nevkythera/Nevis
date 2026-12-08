package com.Nevkythera.OnyxUIEnhance.Nevis.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale


object LocaleManager {

    private const val TAG = "CSE"

    /** 语言选项索引 —— 与 UI 下拉框的下标一一对应，改动时两边必须同步。 */
    const val FOLLOW_SYSTEM = 0
    const val SIMPLIFIED_CHINESE = 1
    const val ENGLISH = 2

    /** 可选语言数量（UI 用它来构造下拉项）。 */
    const val OPTION_COUNT = 3

    
    private const val PREFS_NAME = "androidx.appcompat.app.AppCompatDelegate.application_locales_record_file"

    /** AndroidX 记录语言列表用的键名。 */
    private const val KEY_LOCALES = "locales"

    /** 本模块自己的配置文件名（与 `ConfigStore` 保持一致）。 */
    private const val LEGACY_PREFS_NAME = "cse_config"

    /** 本模块自己的语言键 —— 跨版本稳定，作为兜底真源。 */
    private const val LEGACY_KEY = "app_language"

    /** 供 `values/` 兜底资源用的空语言标签。 */
    private const val TAG_FOLLOW_SYSTEM = ""

    /**
     * 进程内语言真源：`apply()` 切换语言时**同步**写入，`resolveTag()` 最优先读它。
     *
     * ★ 修复「应用设置里英文改为中文不立即刷新、要重启应用」：
     *   旧链路只有「SharedPreferences.apply() 异步落盘 + AppCompatDelegate
     *   .setApplicationLocales() 异步排队 + Activity.recreate()」，三者之间存在时序竞态。
     *   尤其 setApplicationLocales 在 API<33（目标 ROM 是 Android 11）走 AndroidX 兼容层，
     *   会抢先触发配置变更 / 状态保存，使随后手动 recreate() 被吞，或重建后的
     *   attachBaseContext 仍读到旧值 —— 界面保持旧语言；杀进程重启后冷启动重新读盘才生效，
     *   正是使用者看到的现象。
     *   加这层同步内存真源后，任何时刻（含重建瞬间、含彩蛋 Activity 的语言判定）读到的
     *   都是刚选中的语言，不再受异步落盘 / AndroidX 排队影响；冷启动由持久化偏好兜底。
     *   null = 本进程尚未切换过语言（走持久化读取）。
     */
    @Volatile
    private var runtimeTag: String? = null

    // ────────────────────────────────────────────────────────────────
    // 写
    // ────────────────────────────────────────────────────────────────

    /** 语言下标 → 持久化标签。集中一处，避免多处 when 漂移。 */
    private fun tagFor(index: Int): String = when (index) {
        SIMPLIFIED_CHINESE -> "zh-CN"
        ENGLISH -> "en"
        else -> TAG_FOLLOW_SYSTEM
    }

    /**
     * 应用语言（立即生效）。
     *
     * @param index [FOLLOW_SYSTEM] / [SIMPLIFIED_CHINESE] / [ENGLISH]
     */
    fun apply(context: Context, index: Int) {
        val tag = tagFor(index)

        // ① 立即写进程内内存真源（同步、立即可见，不受异步落盘 / AndroidX 排队影响）。
        runtimeTag = tag

        // ② 同步落盘（persist 内改用 commit）：保证冷启动、以及其它 Activity 的
        //    attachBaseContext 都能立刻读到新值。
        //    ★ 不落盘是更早前「换英文重启又变回跟随系统」的根因，务必保留。
        persist(context, index)

        // ③ 仅 API 33+（Android 13+）才通知系统「应用语言」设置页。目标 ROM 是
        //    Android 11（API 30），既没有 per-app 语言系统 UI，此处调用又只会走
        //    AndroidX 兼容层的异步排队（抢先触发配置变更 / 状态保存），正是历史上
        //    「切换语言不立即刷新」的竞态来源 —— 低版本一律跳过。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales: LocaleListCompat = when (index) {
                SIMPLIFIED_CHINESE -> LocaleListCompat.forLanguageTags("zh-CN")
                ENGLISH -> LocaleListCompat.forLanguageTags("en")
                // 空列表 = 清除本应用的语言设置，回落到跟随系统
                else -> LocaleListCompat.getEmptyLocaleList()
            }
            runCatching { AppCompatDelegate.setApplicationLocales(locales) }
                .onFailure { Log.w(TAG, "event=locale_apply id=appcompat_failed err=${it.message}") }
        }

        // ④ 确定性重建 Activity：让 attachBaseContext 重新用新语言包装 context、
        //    Compose 重新组合，界面文字立即刷新。
        recreateAllActivities()
    }

    /**
     * 记录语言选择。由 Activity 在**重建之前**调用，
     * 保证新 Activity 起来时能立刻读到正确值。
     */
    fun persist(context: Context, index: Int) {
        val tag = tagFor(index)

        // 本模块自己的偏好（兜底真源）
        // ★ commit() 同步落盘而非 apply()：语言切换后紧接着 Activity 重建，
        //   同步写盘确保重建 / 冷启动读到的一定是新值，不留异步窗口。
        runCatching {
            context.applicationContext
                .getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(LEGACY_KEY, tag).commit()
        }.onFailure {
            Log.w(TAG, "event=locale_persist id=legacy_failed err=${it.message}")
        }

        // AndroidX 的偏好 —— 尽量与官方存储保持一致（部分版本会读这里做迁移）
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_LOCALES, tag).commit()
        }
    }

    // ────────────────────────────────────────────────────────────────
    // 读
    // ────────────────────────────────────────────────────────────────

    
    fun current(context: Context): Int = indexOf(resolveTag(context))

    
    fun resolveTag(context: Context): String {
        // ⓪ 本进程内刚切换的语言（同步真源）—— 优先于一切异步 / 持久化来源。
        //    语言切换后、Activity 重建瞬间也立即生效，是「立即刷新」的关键。
        runtimeTag?.let { return it }

        val app = context.applicationContext

        // ① 本模块自己的配置
        runCatching {
            app.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(LEGACY_KEY, null)
        }.getOrNull()?.let { return normalize(it) }

        // ② AndroidX 的存储
        runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LOCALES, null)
        }.getOrNull()?.let { return normalize(it) }

        // ③ 内存态
        val live = AppCompatDelegate.getApplicationLocales()
        if (!live.isEmpty) return normalize(live.toLanguageTags())

        return TAG_FOLLOW_SYSTEM
    }

    /** 语言标签 → 下拉框下标。 */
    fun indexOf(tag: String): Int {
        if (tag.isBlank()) return FOLLOW_SYSTEM
        return when (Locale.forLanguageTag(tag).language.lowercase(Locale.ROOT)) {
            "zh" -> SIMPLIFIED_CHINESE
            "en" -> ENGLISH
            else -> FOLLOW_SYSTEM
        }
    }

    /** 把各种来源的标签统一成 `"zh-CN"` / `"en"` / `""`。 */
    private fun normalize(raw: String): String {
        if (raw.isBlank()) return TAG_FOLLOW_SYSTEM
        return when (Locale.forLanguageTag(raw).language.lowercase(Locale.ROOT)) {
            "zh" -> "zh-CN"
            "en" -> "en"
            // 其他语言（含使用者手动改系统设置选的语言）一律当「跟随系统」处理
            else -> TAG_FOLLOW_SYSTEM
        }
    }

    // ────────────────────────────────────────────────────────────────
    // Activity 重建 & Context 覆盖
    // ────────────────────────────────────────────────────────────────

    
    private fun recreateAllActivities() {
        val activities = ActivityTracker.activities()
        if (activities.isEmpty()) {
            Log.w(TAG, "event=locale_apply id=recreate_skipped reason=no_activity_tracked")
            return
        }
        // ★ post 到下一消息循环：绕开「列表选择对话框 dismiss / onSaveInstanceState」
        //   这一窗口，也避开 AppCompatDelegate 历史上抢先触发的配置变更，保证
        //   recreate() 稳定落地，不会因状态保存后被吞掉而「看起来没刷新」。
        val main = Handler(Looper.getMainLooper())
        activities.forEach { activity ->
            main.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                runCatching { activity.recreate() }
                    .onFailure { Log.w(TAG, "event=locale_apply id=recreate_failed err=${it.message}") }
            }
        }
        Log.i(TAG, "event=locale_apply id=recreate count=${activities.size}")
    }

    
    fun wrap(context: Context): Context {
        val tag = resolveTag(context)
        // 跟随系统：不再直接返回原 context（否则系统语言既非 zh 也非 en 时，
        // Android 会兜底命中 values/ 里的中文资源）。改为按系统语言解析出一个
        // 具体语言：简/繁体中文 → 简体中文；其余语言一律英文。
        val resolved = if (tag.isBlank()) resolveFollowSystemTag(context) else tag
        val locale = Locale.forLanguageTag(resolved)
        Locale.setDefault(locale)

        val config = Configuration(context.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(locale))
        } else {
            @Suppress("DEPRECATION")
            config.locale = locale
        }
        return context.createConfigurationContext(config)
    }

    /**
     * 「跟随系统」时，把系统语言解析为模块实际使用的语言标签：
     * - 以系统**首选（第一）语言**为准——简体/繁体中文 → 简体中文 `zh-CN`；
     * - 任何其它首选语言 → 英文 `en`。
     *
     * ★ 此前会遍历系统语言列表的全部条目，只要其中任一条是中文就判为中文。
     *   许多设备把中文设为「次要语言」（首选仍是英文），于是系统首要语言明明是
     *   英文、模块却显示中文——即「跟随系统 在英语下还是显示中文」的根因。
     *   现只取首选语言判定，与 Android 原生「跟随系统」语义一致。
     */
    private fun resolveFollowSystemTag(context: Context): String {
        val sys = LocaleListCompat.getDefault()
        val primary = sys[0]
        return if (primary?.language?.equals("zh", ignoreCase = true) == true) "zh-CN" else "en"
    }

    /** 当前语言标签，仅用于日志。 */
    fun describe(context: Context): String =
        resolveTag(context).ifBlank { "follow_system" }

    /**
     * 存活 Activity 的登记表 —— 由 `MainActivity` 在
     * `onCreate` 里通过 `Application.registerActivityLifecycleCallbacks` 注册，
     * 用弱引用避免泄漏。
     */
    internal object ActivityTracker {
        private val refs = mutableListOf<java.lang.ref.WeakReference<Activity>>()

        fun register(activity: Activity) {
            refs.removeAll { it.get() == null }
            if (refs.none { it.get() === activity }) {
                refs.add(java.lang.ref.WeakReference(activity))
            }
        }

        fun unregister(activity: Activity) {
            refs.removeAll { it.get() == activity || it.get() == null }
        }

        fun activities(): List<Activity> {
            refs.removeAll { it.get() == null }
            return refs.mapNotNull { it.get() }
        }
    }
}

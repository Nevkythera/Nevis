package com.Nevkythera.OnyxUIEnhance.Nevis.data

import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 模块作用域（与 `META-INF/xposed/scope.list` **逐行一致**）。
 *
 * 本枚举是「热重载门控」的基础设施 —— 后面写功能时，每个配置项都要声明它**影响
 * 哪些作用域**（打标记）；使用者在界面上改配置时先不生效，等点右上角重启图标 →
 * 选「热重载作用域」/「重启作用域」→ 确认后，才把改动应用到这些作用域上。
 *
 * @param scopeKey 写给 LSPosed 的作用域条目名。**系统框架的条目名是 `system`**
 *   （不是 `android`），写错会静默失效。
 * @param hotReloadable 框架热重载（`XposedService.hotReloadModule`）是否可用：
 *   - true  —— 普通应用进程（Settings / SystemUI / Launcher / DeskClock），
 *              可以只重载模块代码、不杀进程，使用者几乎无感；
 *   - false —— system_server：重载它等于软重启系统（zygote 重启），
 *              必须走「重启」而不是「热重载」。
 * @param processName 进程名，用于 root 兜底时 `kill`/`pkill` 定位。
 */
enum class ScopeTarget(
    val scopeKey: String,
    val processName: String,
    val hotReloadable: Boolean,
) {
    SETTINGS(
        scopeKey = "com.android.settings",
        processName = "com.android.settings",
        hotReloadable = true,
    ),
    SYSTEM_UI(
        scopeKey = "com.android.systemui",
        processName = "com.android.systemui",
        hotReloadable = true,
    ),
    LAUNCHER(
        scopeKey = "com.android.launcher3",
        processName = "com.android.launcher3",
        hotReloadable = true,
    ),
    DESKCLOCK(
        scopeKey = "com.android.deskclock",
        processName = "com.android.deskclock",
        hotReloadable = true,
    ),
    SYSTEM_SERVER(
        scopeKey = "system",
        processName = "system_server",
        // 热重载 system_server 会让整个系统软重启，语义上属于「重启」而非热重载。
        hotReloadable = false,
    ),
    ;

    /**
     * 是否常驻的"普通应用"进程 —— 它们理应一直在运行，缺席 runningTargets 即视为 Hook 没挂上。
     *
     * systemui / launcher 开机后常驻；settings / deskclock 只在使用者打开时才运行，不能因
     * "没在 runningTargets 里"就判未响应（会误报）。system_server 例外：它是框架服务宿主、
     * 通常不出现在 runningTargets，由 XposedRepo.probeAliveScopes 单独按"服务绑定即响应"
     * 判定，不依赖本属性。
     */
    val isResident: Boolean
        get() = this == SYSTEM_UI || this == LAUNCHER

    /** 列表展示用的本地化名称（PendingScopesActivity 用）。 */
    val displayRes: Int
        get() = when (this) {
            SETTINGS -> R.string.scope_display_settings
            SYSTEM_UI -> R.string.scope_display_systemui
            LAUNCHER -> R.string.scope_display_launcher
            DESKCLOCK -> R.string.scope_display_deskclock
            SYSTEM_SERVER -> R.string.scope_display_system_server
        }

    /** 列表展示用的作用域图标（PendingScopesActivity 卡片左侧用）。 */
    val iconRes: Int
        get() = when (this) {
            SETTINGS -> R.drawable.settings_filled
            SYSTEM_UI -> R.drawable.ic_restart_systemui
            LAUNCHER -> R.drawable.home_filled
            DESKCLOCK -> R.drawable.clock
            SYSTEM_SERVER -> R.drawable.architecture
        }

    companion object {
        /** 与 scope.list 顺序一致的静态作用域清单（作用域完整性检测用）。 */
        val STATIC_SCOPE: List<String> = entries.map { it.scopeKey }

        /** 按 LSPosed 作用域条目名反查（框架返回的 scope 列表用）。 */
        fun fromScopeKey(key: String): ScopeTarget? =
            entries.firstOrNull { it.scopeKey == key }
    }
}

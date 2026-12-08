package com.Nevkythera.OnyxUIEnhance.Nevis.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 桌面图标显隐控制。
 *
 * 原理：
 *   AndroidManifest 中真正的入口 MainActivity **不带 LAUNCHER**，
 *   桌面图标由 activity-alias（LauncherAlias）提供。通过
 *   PackageManager.setComponentEnabledSetting 启用/禁用别名，即可在
 *   **不卸载应用**的前提下让桌面图标出现或消失。
 *
 * 注意（重要）：
 *   - 隐藏后图标会消失，使用者只能通过 LSPosed 管理器等入口再次打开本 App。
 *     因此界面上必须给出明确提示。
 *   - 部分桌面（如 OPPO 桌面）状态刷新有短暂延迟，属正常现象。
 *
 * ★ 备用桌面图标（四叶草）功能已按需求整体移除：别名、图标资源、
 *   「使用备用图标」开关与相关配置一并清理，仅保留显隐控制。
 */
object LauncherIconController {

    private val ALIAS = ComponentName(
        "com.Nevkythera.OnyxUIEnhance.Nevis",
        "com.Nevkythera.OnyxUIEnhance.Nevis.LauncherAlias"
    )

    /** 当前桌面图标是否可见。 */
    fun isIconVisible(context: Context): Boolean {
        val pm = context.packageManager
        return when (pm.getComponentEnabledSetting(ALIAS)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
            else -> true
        }
    }

    /** 当前桌面图标资源：主图标（应用内顶栏 / 关于页 hero 展示用，与桌面同款）。 */
    fun currentLauncherIconRes(@Suppress("UNUSED_PARAMETER") context: Context): Int =
        R.mipmap.ic_launcher

    /**
     * 设置桌面图标可见性。
     *
     * @return true 表示设置成功
     */
    fun setIconVisible(context: Context, visible: Boolean): Boolean = try {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(
            ALIAS,
            if (visible) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
        true
    } catch (_: Throwable) {
        false
    }
}

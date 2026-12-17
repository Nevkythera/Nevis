package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig

/**
 * 把「具体改动」清单里的配置键，映射到它所属的 Settings Activity，
 * 供重启确认页（[PendingScopesActivity]）里点击某条改动时直接跳过去并高光定位。
 *
 * 映射依据：每条 [NevisConfig.SCOPE_TAGS] 键实际由哪个 Activity 的开关 / 滑块控制
 * （见各 Activity 里的 `config.setXxx` 调用）。
 *
 * 各目标 Activity 在 `onCreate` 里读取 [EXTRA_HIGHLIGHT_KEY]，并把该 key 透传给
 * 自己的 `SplicedColumnGroup` / `FeatureSubPage`，由卡片命中后播放两下高光闪烁。
 *
 * ★★★ 规则：凡是新增功能所加的卡片，其配置键必须同时注册进三处（缺一处就漏）：
 *   ① ConfigStore：NevisConfig.KEY + CONFIG_LABELS 显示名 + SCOPE_TAGS 作用域；
 *   ② MainScreen.SETTING_SEARCH_INDEX：搜索索引（键 → 标题/描述）；
 *   ③ 本 MAP：跳转映射（改动清单点击定位到对应 Activity）。
 */
object ChangeNav {
    /** 跳转时携带的 extra：要定位并高光的配置键。 */
    const val EXTRA_HIGHLIGHT_KEY = "nevis.highlight_key"

    private val MAP: Map<String, Class<out Activity>> = mapOf(
        // 控制中心（QuickSettingsActivity）
        NevisConfig.KEY_MONET_QS_OPTIMIZE to QuickSettingsActivity::class.java,
        NevisConfig.KEY_QS_TILE_DETAIL_CARD to QuickSettingsActivity::class.java,
        NevisConfig.KEY_FIX_QS_SWIPE_EXIT to QuickSettingsActivity::class.java,
        NevisConfig.KEY_DISABLE_QS_BOUNCE to QuickSettingsActivity::class.java,
        // 系统界面杂项（SystemUiActivity）
        NevisConfig.KEY_BRIGHTNESS_LINEAR to SystemUiActivity::class.java,
        NevisConfig.KEY_FORCE_A14_BACK_INDICATOR to SystemUiActivity::class.java,
        NevisConfig.KEY_FORCE_A14_POWER_MENU to SystemUiActivity::class.java,
        // 自定义跨 Activity 动画总开关：已挪到三级页「动画预览」下方的高亮开关，
        // 点击改动清单直接跳到三级页并高光定位该开关。
        NevisConfig.KEY_CUSTOM_ACTIVITY_TRANSITION to ActivityTransitionAnimActivity::class.java,
        // ★ 新卡片三处注册③：跨 Task 过渡动画总开关 → 对应三级页并高光定位（骨架）。
        NevisConfig.KEY_CUSTOM_TASK_TRANSITION to TaskTransitionAnimActivity::class.java,
        // ★ 新卡片三处注册③：旋转动画总开关 → 旋转动画页并高光定位总开关。
        //   旋转 ra_ 数值子项同样已与配置层解耦（页面内草稿），不进清单/搜索，仅总门控映射。
        NevisConfig.KEY_CUSTOM_ROTATION_ANIM to RotationAnimActivity::class.java,
        // ★ 新卡片三处注册③：亮屏解锁进入应用界面动画总开关 → 对应三级页并高光定位（骨架）。
        NevisConfig.KEY_CUSTOM_SCREEN_ON_UNLOCK_ANIM to ScreenOnUnlockAnimActivity::class.java,
        // ★ 新卡片三处注册③：息屏解锁进入应用界面动画总开关 → 对应三级页并高光定位。
        NevisConfig.KEY_CUSTOM_SCREEN_OFF_UNLOCK_ANIM to ScreenOffUnlockAnimActivity::class.java,
        // ★ 跨 Activity 动画数值子项已与配置层解耦（页面内草稿），不再进 pending 改动清单，
        //   也从搜索栏移除，故无需跳转映射。仅保留上面的总门控映射。
        // 莫奈取色优化（MonetQsActivity）
        NevisConfig.KEY_QS_SCRIM_OPACITY to MonetQsActivity::class.java,
        NevisConfig.KEY_QS_SCRIM_CONCENTRATION to MonetQsActivity::class.java,
        NevisConfig.KEY_MONET_M3E_BRIGHTNESS to MonetQsActivity::class.java,
        // OnyxUI Home（LauncherActivity）
        NevisConfig.KEY_LAUNCHER_APP_BLUR to LauncherActivity::class.java,
        NevisConfig.KEY_LAUNCHER_BLUR_RADIUS to LauncherActivity::class.java,
        // 「划卡结束进程」白名单：勾选应用后改动进清单，点击跳到 OnyxUI Home 入口卡片。
        NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES to LauncherActivity::class.java,
        // Launcher 图标动画总门控：改动进清单后点击跳到「过渡动画调节」页并高光定位。
        // ★ Launcher 动画数值子项已与配置层解耦（页面内草稿），不再进 pending 改动清单，
        //   也从搜索栏移除，故无需跳转映射。仅保留下面的总门控映射。
        NevisConfig.KEY_LAUNCHER_ICON_ANIM to LauncherAnimActivity::class.java,
        // 触摸不打断退出动画 + 图标并行动画子开关：卡片在 LauncherActivity 的「动画」组内。
        NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP to LauncherActivity::class.java,
        NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM to LauncherActivity::class.java,
        // 图标增强：贴合背景开关在 LauncherActivity「动画」组；铺满/主色背景在「图标」组。
        NevisConfig.KEY_ICON_EXIT_FOLLOW_BG to LauncherActivity::class.java,
        NevisConfig.KEY_ICON_FILL_LEGACY to LauncherActivity::class.java,
        NevisConfig.KEY_ICON_FILL_LEGACY_SCALE to LauncherActivity::class.java,
        NevisConfig.KEY_ICON_BG_FROM_ICON to LauncherActivity::class.java,
        NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY to LauncherActivity::class.java,
        NevisConfig.KEY_ICON_BG_COLOR_MODE to LauncherActivity::class.java,
        // 锁屏 / 解锁背景（LockScreenActivity）
        NevisConfig.KEY_LOCK_DOUBLE_TAP_CLOCK_SLEEP to LockScreenActivity::class.java,
        // ★ 新卡片三处注册③：Pixel 风格锁屏时钟总开关 + 视觉风格 → 锁屏页并高光定位。
        NevisConfig.KEY_PIXEL_CLOCK to LockScreenActivity::class.java,
        NevisConfig.KEY_PIXEL_CLOCK_STYLE to LockScreenActivity::class.java,
        NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY to LockScreenActivity::class.java,
        NevisConfig.KEY_UNLOCK_BG_OPACITY_ENABLED to LockScreenActivity::class.java,
        NevisConfig.KEY_UNLOCK_BG_OPACITY to LockScreenActivity::class.java,
        NevisConfig.KEY_UNLOCK_BG_BLUR to LockScreenActivity::class.java,
        NevisConfig.KEY_UNLOCK_BG_MONET to LockScreenActivity::class.java,
        NevisConfig.KEY_UNLOCK_BG_BLUR_RADIUS to LockScreenActivity::class.java,
        NevisConfig.KEY_UNLOCK_BG_MONET_CONCENTRATION to LockScreenActivity::class.java,
        // ---- 0.2.47 新增功能：配置键 → 所在页面（与 SETTING_SEARCH_INDEX 对应）----
        NevisConfig.KEY_QS_APP_WINDOW_SINK to QuickSettingsActivity::class.java,
        NevisConfig.KEY_QS_APP_WINDOW_SINK_FACTOR to QuickSettingsActivity::class.java,
        NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS to StatusBarActivity::class.java,
        // ★ 新卡片三处注册③：充电信息总开关 → 控制中心页并高光定位（由状态栏页迁移而来）。
        NevisConfig.KEY_STATUSBAR_CHARGING_INFO to QuickSettingsActivity::class.java,
        NevisConfig.KEY_HIDE_EMERGENCY_CALL_BUTTON to LockScreenActivity::class.java,
        NevisConfig.KEY_APP_DETAIL_INFO to SettingsActivity::class.java,
        NevisConfig.KEY_SHOW_NEVIS_SETTINGS_ENTRY to SettingsActivity::class.java,
        NevisConfig.KEY_DESKCLOCK_COMPACT_UI to DeskClockActivity::class.java,
        // 总开关（主界面）
        NevisConfig.KEY_MASTER_SWITCH to MainActivity::class.java,
    )

    /**
     * 跳转到 [key] 所属的 Activity，并带上高光定位 extra。
     * 找不到映射时静默返回（不崩溃）。
     */
    fun navigate(context: Context, key: String) {
        val target = MAP[key] ?: return
        context.startActivity(
            Intent(context, target).apply {
                putExtra(EXTRA_HIGHLIGHT_KEY, key)
            }
        )
    }
}

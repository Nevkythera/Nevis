package com.Nevkythera.OnyxUIEnhance.Nevis

import android.content.Context

/**
 * 把「具体改动」清单里的配置键，经 [NevisNav.toKey] 映射到它所属的子页面并高光定位。
 *
 * 纯单 Activity 架构：跳转统一走 Navigation3 backStack，配置键 → 页面/高光的映射逻辑
 * 集中在 [NevisNav.routeForKey]。本对象保留 [navigate] 入口仅为兼容既有调用点。
 *
 * ★★★ 规则：凡是新增功能所加的卡片，其配置键必须同时注册进三处（缺一处就漏）：
 *   ① ConfigStore：NevisConfig.KEY + CONFIG_LABELS 显示名 + SCOPE_TAGS 作用域；
 *   ② MainScreen.SETTING_SEARCH_INDEX：搜索索引（键 → 标题/描述）；
 *   ③ NevisNav.routeForKey：跳转映射（改动清单点击定位到对应页面）。
 */
object ChangeNav {
    /** 跳转到 [key] 所属页面并高光定位（单 Activity + Navigation3）。 */
    fun navigate(context: Context, key: String) {
        com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav.toKey(key)
    }
}

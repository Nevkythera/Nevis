package com.Nevkythera.OnyxUIEnhance.Nevis.data

/**
 * Hook 侧与界面侧共享的偏好键名（轻量对象，避免 Hook 进程加载 Compose 相关类）。
 * 键值必须与 [NevisConfig] 的常量一致。
 */
object NevisKeys {
    const val MASTER_SWITCH = "master_switch"
    /** 修复 QS 面板上滑退出时反复复位重播动画。作用于 SYSTEM_UI。 */
    const val FIX_QS_SWIPE_EXIT = "fix_qs_swipe_exit"
    const val DISABLE_QS_BOUNCE = "disable_qs_bounce"
}

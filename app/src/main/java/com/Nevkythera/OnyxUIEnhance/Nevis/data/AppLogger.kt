package com.Nevkythera.OnyxUIEnhance.Nevis.data

import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog

/**
 * 兼容 NevaX transition 包日志调用的轻量 shim。
 *
 * NevaX 的共享元素转场代码里有大量 `AppLogger.d(tag, msg, Category.INTERACTION)` 调用，
 * 为保持与 NevaX 同源、不在 3000 行转场代码里逐处改日志，这里提供相同签名并转发到
 * Nevis 自己的 [NevisLog]（保留版本后缀 + LSPosed 双通道）。
 */
object AppLogger {
    enum class Category(val label: String) {
        UI("UI"), API("API"), INTERACTION("交互"), OTHER("其他"),
        VERBOSE("详细"), DEBUG("调试"), WARN("警告"), ERROR("错误"),
    }

    @JvmStatic fun d(tag: String, msg: String, cat: Category = Category.OTHER) =
        NevisLog.d(tag, "[$cat.label] $msg")

    @JvmStatic fun i(tag: String, msg: String, cat: Category = Category.OTHER) =
        NevisLog.i(tag, "[$cat.label] $msg")

    @JvmStatic fun w(tag: String, msg: String, cat: Category = Category.OTHER) =
        NevisLog.w(tag, "[$cat.label] $msg")

    @JvmStatic fun e(tag: String, msg: String, cat: Category = Category.OTHER) =
        NevisLog.e(tag, "[$cat.label] $msg")

    @JvmStatic fun setEnabled(enabled: Boolean) { /* Nevis 始终按 NevisLog 策略输出，保留签名兼容 */ }
}

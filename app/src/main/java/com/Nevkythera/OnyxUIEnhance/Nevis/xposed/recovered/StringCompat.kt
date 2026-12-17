package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部字符串工具（被 R8 混淆为 StringCompat）。
// s0(s)        = 判断字符串是否为空/非空（返回 boolean）。
// D0(s, prefix)= 判断字符串是否以 prefix 开头（返回 boolean）。
object StringCompat {
    @JvmStatic fun s0(s: String?): Boolean = s != null && s.isNotEmpty()
    @JvmStatic fun D0(s: String?, prefix: String?): Boolean {
        if (s == null || prefix == null) return false
        return s.startsWith(prefix)
    }
}

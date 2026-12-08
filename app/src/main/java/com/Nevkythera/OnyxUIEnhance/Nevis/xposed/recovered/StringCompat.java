package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部字符串工具（被 R8 混淆为 StringCompat）。
// s0(s)        = 判断字符串是否为空/非空（返回 boolean）。
// D0(s, prefix)= 判断字符串是否以 prefix 开头（返回 boolean）。
public final class StringCompat {
    public static boolean s0(String s) {
        return s != null && !s.isEmpty();
    }
    public static boolean D0(String s, String prefix) {
        if (s == null || prefix == null) return false;
        return s.startsWith(prefix);
    }
}

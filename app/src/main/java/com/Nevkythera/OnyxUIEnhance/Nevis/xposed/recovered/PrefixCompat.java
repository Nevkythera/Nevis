package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部工具（被 R8 混淆为 PrefixCompat）。
// j0(s, prefix, ignoreCase) = s 是否以 prefix 开头。
public final class PrefixCompat {
    public static boolean j0(String s, String prefix, boolean ignoreCase) {
        if (s == null || prefix == null) return false;
        return s.regionMatches(ignoreCase, 0, prefix, 0, prefix.length());
    }
}

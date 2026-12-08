package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部日志/诊断工具（被 R8 混淆为 kotlin.jvm.internal.m）。
// jadx 误将其映射为 kotlin.jvm.internal.m（标准库中不存在），在此独立包重建为中性占位。
// f/e/c = 各种级别的诊断/非空校验（类似 Kotlin Intrinsics.checkNotNull，返回原对象）。
// b     = 带布尔返回的诊断判断（类似 Objects.equals）。
public final class Checks {
    public static Object f(Object obj, String tag) { return obj; }
    public static Object e(Object obj, String tag) { return obj; }
    public static Object c(Object obj) { return obj; }
    public static boolean b(Object a, Object b) { return java.util.Objects.equals(a, b); }
}

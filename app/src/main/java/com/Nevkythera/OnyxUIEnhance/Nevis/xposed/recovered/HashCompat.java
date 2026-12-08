package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部哈希/数学工具（被 R8 混淆为 HashCompat）。
// 仅用于编译通过；运行期真实实现由 R8 混淆原始名不可见，此处为中性占位。
public final class HashCompat {
    // 反编译用法：HashCompat.b(int, int, int) 参与 Leash.hashCode 计算。
    public static int b(int a, int b, int c) {
        return a + 31 * (b + 31 * c);
    }
}

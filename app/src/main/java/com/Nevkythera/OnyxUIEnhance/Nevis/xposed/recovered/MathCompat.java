package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部数学/工具（被 R8 混淆为 MathCompat）。
// w(v, lo, hi) = 夹紧到 [lo, hi]（clamp）。
// x(v, a, b)   = 中性占位（原实现含 Compose 内联常量，运行期不可见）。
public final class MathCompat {
    public static float w(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
    public static float x(Object v, int a, int b) {
        return 0.0f;
    }
}

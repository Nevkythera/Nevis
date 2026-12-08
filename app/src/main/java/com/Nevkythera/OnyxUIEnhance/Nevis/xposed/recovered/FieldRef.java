package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部数据类（字段描述符 / 二元组）。
// 仅用于编译通过；运行期真实类型由 R8 混淆原始名不可见，此处为中性占位。
// 反编译代码将两字段分别强转为 String / Number / List / Method 等多种类型，
// 故字段统一声明为 Object（编译期强转均合法）。
public final class FieldRef {
    public Object f8781d;
    public Object f8782e;

    public FieldRef(String a, String b) { this.f8781d = a; this.f8782e = b; }
    public FieldRef(Float a, Float b) { this.f8781d = a; this.f8782e = b; }
    public FieldRef(String a, Object b) { this.f8781d = a; this.f8782e = b; }
}

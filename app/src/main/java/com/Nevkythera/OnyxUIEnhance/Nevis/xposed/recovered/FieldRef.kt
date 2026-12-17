package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部数据类（字段描述符 / 二元组）。
// 仅用于编译通过；运行期真实类型由 R8 混淆原始名不可见，此处为中性占位。
// 反编译代码将两字段分别强转为 String / Number / List / Method 等多种类型，
// 故字段统一声明为 Any?（编译期强转均合法）。
class FieldRef(
    @JvmField var f8781d: Any?,
    @JvmField var f8782e: Any?,
) {
    constructor(a: String?, b: String?) : this(a as Any?, b as Any?)
    constructor(a: Float?, b: Float?) : this(a as Any?, b as Any?)
    constructor(a: String?, b: Any?) : this(a as Any?, b)
}

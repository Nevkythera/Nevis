package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部工具（被 R8 混淆为 ArrayCompat）。
// z(arr) = 字符串数组转 List<String>。
object ArrayCompat {
    @JvmStatic fun z(arr: Array<String>): List<String> = java.util.Arrays.asList(*arr)
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.AccumulatorList

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部 Kotlin 集合/构造工具（被 R8 混淆为 ListFactory）。
// G = listOf(...)，F = listOf(single)。createFailure 已映射到 kotlin.ResultKt.createFailure。
object ListFactory {
    @JvmStatic fun <T> G(vararg items: T): List<T> = listOf(*items)
    @JvmStatic fun <T> F(single: T): List<T> = listOf(single)
    @JvmStatic fun l(): AccumulatorList = AccumulatorList()
    @JvmStatic fun e(input: AccumulatorList): AccumulatorList = input
}

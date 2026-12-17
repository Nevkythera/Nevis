package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部类（被 R8 混淆为 kotlin.jvm.internal.w）。
// ShadeAppSinkSystemUIHooks 中作为重试计数器使用：new RetryCounter() / wVar.f3792d（自增计数）。
class RetryCounter {
    @JvmField var f3792d: Int = 0
}

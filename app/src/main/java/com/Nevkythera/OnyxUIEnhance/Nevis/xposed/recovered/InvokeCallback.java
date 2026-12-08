package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Kotlin/Compose 函数式接口（被 R8 混淆为 InvokeCallback）。
// 真实签名 Object invoke(Object)（对应 xposed.d implements InvokeCallback 的 invoke(Object)）。
// DeskClockHooks.walk(View, InvokeCallback) 通过 cVar.invoke(view) 遍历视图树。
public interface InvokeCallback {
    Object invoke(Object obj);
}

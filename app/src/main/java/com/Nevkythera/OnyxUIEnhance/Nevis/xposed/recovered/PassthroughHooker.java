package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部 Xposed 拦截回调类（被 R8 混淆为 b）。
// 用于 module.hook(method).intercept(new PassthroughHooker(0, this, module))。
// 令其实现 libxposed 的 XposedInterface.Hooker，使 intercept(...) 编译通过；
// 运行期真实行为由 R8 混淆原始名不可见，此处为中性占位。
public class PassthroughHooker implements XposedInterface.Hooker {
    public PassthroughHooker(int i, Object owner, XposedModule module) {}

    @Override
    public Object intercept(XposedInterface.Chain chain) throws Throwable {
        return null;
    }
}

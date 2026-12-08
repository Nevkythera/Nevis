package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部数据类（hook 目标描述符：类/方法/标签三元组）。
// 真实字段被 R8 混淆为 f8788d / f8789e / f8790f；反编译代码将其强转为 Class / Method / String，
// 故字段统一声明为 Object（编译期强转均合法）。
public final class HookTarget {
    public Object f8788d;
    public Object f8789e;
    public Object f8790f;

    public HookTarget(Class<?> cls, Object method, String tag) {
        this.f8788d = cls;
        this.f8789e = method;
        this.f8790f = tag;
    }
}

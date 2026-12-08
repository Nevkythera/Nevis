package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import java.util.ArrayList;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部「下沉进度 Leash 列表」单例（被 R8 混淆为 LeashListSingleton）。
// FrameworkShadeSinkHooks 中 lastLeashes/leashCache 等字段类型为 List<Leash>，并直接以
// s.f8836d（裸类型）赋值/参与三元表达式。故以裸 ArrayList 为基底：裸类型到
// List<Leash> 的赋值仅产生「未检查」警告（可编译），运行期真实类型由 R8 混淆原始名不可见。
public final class LeashListSingleton extends ArrayList {
    // 反编译恢复桩：原代码引用 s.f8836d（某单例/常量字段）。
    public static final LeashListSingleton f8836d = new LeashListSingleton();
}

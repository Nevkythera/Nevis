package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import java.util.List;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部工具（被 R8 混淆为 ListCompat）。
// n0(list, i) = 取列表第 i 个元素（jadx 对集合下标访问的包装）。
// m0(list)     = 取列表首个元素。
public final class ListCompat {
    public static Object n0(List<?> list, int i) {
        if (list == null || i < 0 || i >= list.size()) return null;
        return list.get(i);
    }
    public static Object m0(List<?> list) {
        if (list == null || list.isEmpty()) return null;
        return list.get(0);
    }
}

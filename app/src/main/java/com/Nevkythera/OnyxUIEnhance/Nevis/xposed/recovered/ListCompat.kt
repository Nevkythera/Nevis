package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部工具（被 R8 混淆为 ListCompat）。
// n0(list, i) = 取列表第 i 个元素（jadx 对集合下标访问的包装）。
// m0(list)    = 取列表首个元素。
object ListCompat {
    @JvmStatic fun n0(list: List<*>?, i: Int): Any? =
        if (list == null || i < 0 || i >= list.size) null else list[i]

    @JvmStatic fun m0(list: List<*>?): Any? =
        if (list.isNullOrEmpty()) null else list[0]
}

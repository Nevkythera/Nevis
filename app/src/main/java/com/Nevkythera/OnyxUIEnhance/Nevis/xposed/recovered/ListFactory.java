package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import java.util.Arrays;
import java.util.List;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.AccumulatorList;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部 Kotlin 集合/构造工具（被 R8 混淆为 ListFactory）。
// G = listOf(...)，F = listOf(single)。createFailure 已映射到 kotlin.ResultKt.createFailure。
// l()/e() 构建 AccumulatorList 构建器（下沉进度状态累积器）。
public final class ListFactory {
    public static <T> List<T> G(T... items) {
        return Arrays.asList(items);
    }
    public static <T> List<T> F(T item) {
        return java.util.Collections.singletonList(item);
    }
    public static AccumulatorList l() {
        return new AccumulatorList();
    }
    public static AccumulatorList e(AccumulatorList in) {
        return in;
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import java.util.Arrays;
import java.util.List;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部工具（被 R8 混淆为 ArrayCompat）。
// z(arr) = 字符串数组转 List<String>。
public final class ArrayCompat {
    public static List<String> z(String[] arr) {
        return Arrays.asList(arr);
    }
}

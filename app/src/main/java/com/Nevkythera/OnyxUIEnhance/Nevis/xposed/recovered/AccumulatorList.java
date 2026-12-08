package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import java.util.ArrayList;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部构建器/累积器（被 R8 混淆为 AccumulatorList）。
// DeskClockHooks 将其作为「方法描述符列表」使用：ListFactory.l() 创建、l6.add(...) 累积、
// e6.isEmpty()/e6.listIterator(0) 遍历。故以 ArrayList<Object> 为其基底，编译期即可
// 获得 add / isEmpty / listIterator 等行为；运行期真实类型由 R8 混淆原始名不可见。
public final class AccumulatorList extends ArrayList<Object> {
    public AccumulatorList() {
        super();
    }
}

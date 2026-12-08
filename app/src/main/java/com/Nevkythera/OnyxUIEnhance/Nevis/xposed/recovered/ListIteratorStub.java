package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import java.util.ListIterator;
import java.util.NoSuchElementException;

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部调整器类型（被 R8 混淆为 ListIteratorStub）。
// DeskClockHooks 中 `v vVar = (v) listIterator;`，故令其实现 ListIterator<Object>，
// 使从 ListIterator 的向下转型在编译期合法；运行期真实类型由 R8 混淆原始名不可见。
public final class ListIteratorStub implements ListIterator<Object> {
    @Override public boolean hasNext() { return false; }
    @Override public Object next() { throw new NoSuchElementException(); }
    @Override public boolean hasPrevious() { return false; }
    @Override public Object previous() { throw new NoSuchElementException(); }
    @Override public int nextIndex() { return 0; }
    @Override public int previousIndex() { return -1; }
    @Override public void remove() {}
    @Override public void set(Object e) {}
    @Override public void add(Object e) {}
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

// 反编译恢复桩：原 0.2.47 中 Nevis 项目内部调整器类型（被 R8 混淆为 ListIteratorStub）。
// DeskClockHooks 中 `v vVar = (v) listIterator;`，故令其实现 MutableListIterator<Any?>，
// 使从 ListIterator 的向下转型在编译期合法；运行期真实类型由 R8 混淆原始名不可见。
class ListIteratorStub : MutableListIterator<Any?> {
    override fun hasNext(): Boolean = false
    override fun hasPrevious(): Boolean = false
    override fun next(): Any? = throw NoSuchElementException()
    override fun nextIndex(): Int = 0
    override fun previous(): Any? = throw NoSuchElementException()
    override fun previousIndex(): Int = -1
    override fun remove() {}
    override fun set(element: Any?) {}
    override fun add(element: Any?) {}
}

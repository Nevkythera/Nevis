package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

/**
 * 【0.2.47 恢复】Kotlin runCatching / Result 的等价工具（jadx 记为 {@code w4.i.a}）。
 *
 * <p>Kotlin 的 {@code Result} 是 value class：编译后失败值并不是 {@code kotlin.Result}
 * 的实例，而是 {@code kotlin.Result$Failure}（内含 {@code exception} 字段）。jadx 把
 * {@code getOrNull()} 还原成了「判断 x 是否为 kotlin.Result」的形式，该判断运行期恒为 false。
 *
 * <p>因此恢复代码统一改用 {@link #isFailure(Object)} 判断失败，
 * {@link #exceptionOrNull(Object)} 取出真实异常供日志诊断。
 *
 * <p>Kotlin 源码无法直接引用 internal 的 {@code Result.Failure}，但运行期失败值的类名
 * 恒为 {@code kotlin.Result$Failure}，故用类名 + 反射读字段，与 Java 版行为完全等价。
 */
object Results {
    private const val FAILURE_CLASS = "kotlin.Result\$Failure"

    /** 判断 runCatching 的结果是否为失败值。 */
    @JvmStatic fun isFailure(result: Any?): Boolean =
        result != null && result.javaClass.name == FAILURE_CLASS

    /** 取出失败值里的异常；非失败值返回 null。 */
    @JvmStatic fun exceptionOrNull(result: Any?): Throwable? {
        if (!isFailure(result)) return null
        return runCatching {
            val f = result!!.javaClass.getDeclaredField("exception")
            f.isAccessible = true
            f.get(result) as? Throwable
        }.getOrNull()
    }
}

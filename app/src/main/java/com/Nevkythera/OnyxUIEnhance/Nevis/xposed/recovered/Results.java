package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

/**
 * 【0.2.47 恢复】Kotlin runCatching / Result 的等价工具（jadx 记为 {@code w4.i.a}）。
 *
 * <p>Kotlin 的 {@code Result} 是 value class：编译后失败值并不是 {@code kotlin.Result}
 * 的实例，而是 {@code kotlin.Result.Failure}（内含 {@code exception} 字段）。jadx 把
 * {@code getOrNull()} 还原成了「判断 x 是否为 kotlin.Result」的形式，
 * 该判断运行期恒为 false —— 一旦反射调用抛异常，Failure 对象就会被当成正常值
 * 强转成目标类型，抛出 ClassCastException 且被外层吞掉，表现为「hook 静默失效」。
 *
 * <p>因此恢复代码统一改用 {@link #isFailure(Object)} 判断失败，
 * {@link #exceptionOrNull(Object)} 取出真实异常供日志诊断（此前是恒返回 null 的占位，
 * 导致所有失败日志全部丢失）。
 */
public final class Results {
    /** 判断 runCatching 的结果是否为失败值。 */
    public static boolean isFailure(Object result) {
        return result instanceof kotlin.Result.Failure;
    }

    /** 取出失败值里的异常；非失败值返回 null。 */
    public static Throwable exceptionOrNull(Object result) {
        if (result instanceof kotlin.Result.Failure) {
            return ((kotlin.Result.Failure) result).exception;
        }
        return null;
    }

    private Results() {
    }
}

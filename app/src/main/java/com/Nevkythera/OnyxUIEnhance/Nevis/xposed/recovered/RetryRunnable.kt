package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered

import android.os.Handler
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.ShadeAppSinkSystemUIHooks
import io.github.libxposed.api.XposedModule

/**
 * 【0.2.47 真实分发还原】对应原包 R8 synthetic 类 {@code ...xposed.c}（implements Runnable）。
 *
 * 原包 c(XposedModule, w, Handler) 的 run() 走 switch default 分支：
 * {@code ShadeAppSinkSystemUIHooks.resolveContext$tryResolve(module, counter, handler)}。
 * 这是 SystemUI 启动时拿不到 Application 的 500ms 重试链，最多 20 次。
 */
class RetryRunnable(
    private val module: XposedModule,
    private val counter: Any?,
    private val handler: Handler,
) : Runnable {
    override fun run() {
        ShadeAppSinkSystemUIHooks.`resolveContext$tryResolve`(module, counter as RetryCounter, handler)
    }
}

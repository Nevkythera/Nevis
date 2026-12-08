package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered;

import android.os.Handler;
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.ShadeAppSinkSystemUIHooks;
import io.github.libxposed.api.XposedModule;

/**
 * 【0.2.47 真实分发还原】对应原包 R8 synthetic 类
 * {@code com.Nevkythera.OnyxUIEnhance.Nevis.xposed.c}（implements Runnable）。
 *
 * <p>原包 {@code c(XposedModule, w, Handler)} 构造的 run() 走 switch default 分支：
 * {@code ShadeAppSinkSystemUIHooks.resolveContext$tryResolve(module, counter, handler)}。
 * 这是 SystemUI 启动时拿不到 Application 的 500ms 重试链，最多 20 次。
 *
 * <p>原包另一构造 {@code c(w, Handler, XposedModule)} 对应 ConfigSyncHook 的 case 0，
 * 本次还原未实例化，故不实现。此前版本为空 run() 占位，导致重试链断开。
 */
public final class RetryRunnable implements Runnable {

    private final XposedModule module;
    private final Object counter;
    private final Handler handler;

    public RetryRunnable(XposedModule module, Object counter, Handler handler) {
        this.module = module;
        this.counter = counter;
        this.handler = handler;
    }

    @Override
    public void run() {
        ShadeAppSinkSystemUIHooks.resolveContext$tryResolve(
                module, (RetryCounter) counter, handler);
    }
}

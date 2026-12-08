package com.Nevkythera.OnyxUIEnhance.Nevis.util;

import android.util.Log;

import io.github.libxposed.api.XposedModule;

/**
 * 日志包装：自动在每条日志末尾追加当前 APK 的 versionCode（v=NNN）。
 *
 * ## 为什么需要版本后缀
 *
 * 本模块的 system_server 钩子（Framework*Hooks）只在整机重启时由 LSPosed 重新加载，
 * 而 SystemUI 侧（onPackageReady）随应用进程重启即生效。两者版本可能不一致，导致
 * “一侧好、一侧死”。把 v= 印到每条日志上，运行时只要 `grep v=197` 即可确认设备上
 * 跑的到底是哪个构建，无需关心 TAG。
 *
 * ## 双通道（198 起）
 *
 * ★ 只写 `android.util.Log` 是不够的：logcat 是环形缓冲区，开机时段 system_server
 * 输出极其密集，模块在开机瞬间打的 install 日志**几秒内就被 chatty 覆盖**
 * （实测 LSPosed 导出包里只剩 chatty expire，Nevis.ShadeSink.Fw 只剩 1 行）。
 * 这正是前几轮“framework 侧零日志”误判的直接原因——不是没跑，是没留住。
 *
 * 因此 [bind] 之后，同一行日志会**同时**写入 LSPosed 的模块日志文件
 * （`module.log()`，按文件落盘、不滚动）。LSPosed 导出的 `log/modules_*.log`
 * 里就能完整看到开机阶段 framework 侧的全部记录。
 *
 * 未 [bind]（或绑定前）时退化为只写 logcat，行为与旧版一致。
 *
 * ## 返回值
 *
 * 各方法返回 int（透传 android.util.Log 的返回值），以兼容反编译源码里
 * `Integer.valueOf(Log.i(...))` 这类写法。
 */
public final class NevisLog {

    private static final String V = " v=" + com.Nevkythera.OnyxUIEnhance.Nevis.BuildConfig.VERSION_CODE;

    /** LSPosed 模块实例：用于把日志同时落到 LSPosed 文件日志。可能为 null（未绑定）。 */
    private static volatile XposedModule boundModule;

    private NevisLog() {
    }

    /**
     * 绑定 LSPosed 模块实例，使后续日志同时写入 LSPosed 文件日志。
     * 由各 framework hook 在自己的 install 入口调用，重复调用无害。
     */
    public static void bind(XposedModule module) {
        boundModule = module;
    }

    /** 同时写 logcat 与 LSPosed 文件日志。priority 用 android.util.Log 的级别常量。 */
    private static void dualLog(int priority, String tag, String msg, Throwable tr) {
        String line = msg + V;
        XposedModule m = boundModule;
        if (m != null) {
            try {
                m.log(priority, tag, tr == null ? line : line + " | " + tr);
            } catch (Throwable ignored) {
                // 文件日志失败不影响功能；logcat 那条仍然写了。
            }
        }
    }

    public static int i(String tag, String msg) {
        dualLog(Log.INFO, tag, msg, null);
        return Log.i(tag, msg + V);
    }

    public static int w(String tag, String msg) {
        dualLog(Log.WARN, tag, msg, null);
        return Log.w(tag, msg + V);
    }

    public static int e(String tag, String msg) {
        dualLog(Log.ERROR, tag, msg, null);
        return Log.e(tag, msg + V);
    }

    public static int d(String tag, String msg) {
        dualLog(Log.DEBUG, tag, msg, null);
        return Log.d(tag, msg + V);
    }

    public static int i(String tag, String msg, Throwable tr) {
        dualLog(Log.INFO, tag, msg, tr);
        return Log.i(tag, msg + V, tr);
    }

    public static int w(String tag, String msg, Throwable tr) {
        dualLog(Log.WARN, tag, msg, tr);
        return Log.w(tag, msg + V, tr);
    }

    public static int e(String tag, String msg, Throwable tr) {
        dualLog(Log.ERROR, tag, msg, tr);
        return Log.e(tag, msg + V, tr);
    }

    public static int d(String tag, String msg, Throwable tr) {
        dualLog(Log.DEBUG, tag, msg, tr);
        return Log.d(tag, msg + V, tr);
    }
}

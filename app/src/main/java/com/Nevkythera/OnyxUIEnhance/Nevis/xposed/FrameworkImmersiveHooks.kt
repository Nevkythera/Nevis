package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.NevisLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Checks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.DispatchHookerA
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.recovered.Results
import io.github.libxposed.api.XposedInterface
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import java.lang.reflect.Method

/* compiled from: r8-map-id-dc446dd64174a627c6c05ec428d0aa3a1d22508dcee256f6df0f7728017cdd2c */
/* loaded from: classes.dex */
/**
 * 【0.2.47 恢复】全屏沉浸：hook ActivityThread forcesImmersive。
 * 作用域 system_server；配置键 fix_fullscreen_collapse_bars（与 FullscreenBarsHooks 共用）。
 *
 * 还原程度：编译级。已把 jadx 的 try/catch + Result.Failure 冗余模式清理为 runCatching 等价写法。
 */
class FrameworkImmersiveHooks private constructor() {
    private fun diagW(str: String) {
        val module = moduleRef
        if (module != null) {
            HookLog.w(module, TAG, str)
        } else {
            NevisLog.w(TAG, str)
        }
    }

    private fun logHit(str: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHitLogMs < LOG_THROTTLE_MS) return
        lastHitLogMs = now
        diagW("event=fw_immersive_hit $str enabled=true")
    }

    private fun prefs(module: YukiModule): SharedPreferences? {
        remotePrefs?.let { return it }
        val p = runCatching { module.getRemotePreferences(PREFS) }.getOrNull()
        remotePrefs = p
        return p
    }

    private fun switchOn(module: YukiModule): Boolean {
        val p = prefs(module)
        if (p == null && !HookConfigCache.contains(KEY_FIX)) return lastEnabled
        val cache = HookConfigCache
        val master = if (cache.contains(KEY_MASTER)) cache.getBoolean(KEY_MASTER, true)
                     else p?.getBoolean(KEY_MASTER, true) ?: true
        val fix = if (cache.contains(KEY_FIX)) cache.getBoolean(KEY_FIX, false)
                  else p?.getBoolean(KEY_FIX, false) ?: false
        val enabled = master && fix
        lastEnabled = enabled
        return enabled
    }

    private fun installConfigReceiver(module: YukiModule) {
        if (receiverInstalled) return
        // ★ 启动早期 AMS 未装配完成时直接 registerReceiver 会命中
        //   IActivityManager.registerReceiverWithFeature NPE；统一等 AMS 就绪 + 指数退避。
        SystemServerReady.schedule(
            tag = TAG,
            label = "fw_immersive_sync",
            action = {
                val cls = Class.forName("android.app.ActivityThread")
                val at = cls.getDeclaredMethod("currentActivityThread").apply { isAccessible = true }.invoke(null)
                    ?: throw SystemServerReady.NotReadyException("no_current_activity_thread")
                val ctx = cls.getDeclaredMethod("getSystemContext").apply { isAccessible = true }
                    .invoke(at) as? Context ?: throw SystemServerReady.NotReadyException("no_system_context")
                ctx.registerReceiver(object : BroadcastReceiver() {
                    override fun onReceive(c: Context?, intent: Intent?) {
                        Checks.f(c, "c")
                        Checks.f(intent, "intent")
                        val extra = intent?.getBundleExtra(XposedRepo.EXTRA_KV) ?: return
                        if (extra.isEmpty) return
                        HookConfigCache.apply(extra)
                    }
                }, IntentFilter(XposedRepo.ACTION_SYNC_CONFIG))
                receiverInstalled = true
                runCatching {
                    ctx.sendBroadcast(Intent(XposedRepo.ACTION_SYNC_REQUEST).setPackage(XposedRepo.APP_PACKAGE))
                }
                diagW("event=fw_immersive_sync result=installed fallback=remote_prefs")
            },
        )
    }

    /**
     * 0.2.47 主入口还原：全屏沉浸 hook（system_server 作用域）。
     * hook InsetsPolicy.forcesImmersive(int, WindowState):boolean，横屏全屏强制返回 false；
     * 并对 FORCES_CALLERS 里的调用者做 deoptimize，确保内联不绕过 hook。
     * 回调交给 DispatchHookerA 的 variant 2 分发到 install$lambda$0$2。
     */
    fun install(module: YukiModule, classLoader: ClassLoader) {
        if (installed) return
        installed = true
        moduleRef = module
        runCatching { installConfigReceiver(module) }
            .onFailure { diagW("event=fw_immersive_receiver result=fail err=$it") }
        prefs(module)

        var hookInstalled = false
        var deoptimized = 0
        runCatching {
            val insetsPolicy = classLoader.loadClass(CLS_INSETS_POLICY)
            var forcesImmersive: Method? = null
            var forcesLandscape: Method? = null
            for (candidate in insetsPolicy.declaredMethods) {
                val n = candidate.name
                val params = candidate.parameterTypes
                if (Checks.b(n, M_FORCES) && params.size == 2 &&
                    params[0].name == "int" &&
                    params[1].name == "com.android.server.wm.WindowState" &&
                    candidate.returnType.name == "boolean"
                ) {
                    forcesImmersive = candidate
                } else if (Checks.b(n, M_FORCES_LANDSCAPE) && params.size == 1 &&
                    params[0].name == "com.android.server.wm.WindowState" &&
                    candidate.returnType.name == "boolean"
                ) {
                    forcesLandscape = candidate
                }
            }
            if (forcesImmersive == null || forcesLandscape == null) {
                diagW(
                    "event=fw_immersive_hook result=skip target=forcesImmersive reason=not_target11" +
                        " forcesImmersive=${forcesImmersive != null}" +
                        " forcesLandscapeImmersive=${forcesLandscape != null}"
                )
            } else {
                forcesImmersive.isAccessible = true
                forcesLandscape.isAccessible = true
                module.hook(forcesImmersive)
                    .setId("fw_immersive_forces")
                    .setPriority(50)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(DispatchHookerA(this, module, forcesLandscape, 2))
                hookInstalled = true
                for (callerName in FORCES_CALLERS) {
                    for (caller in insetsPolicy.declaredMethods) {
                        if (Checks.b(caller.name, callerName)) {
                            runCatching { if (module.deoptimize(caller)) deoptimized++ }
                        }
                    }
                }
            }
        }.onFailure { t ->
            diagW("event=fw_immersive_hook result=fail target=forcesImmersive err=${t.javaClass.simpleName}:${t.message}")
        }
        diagW(
            "event=fw_immersive_install result=ok hookForces=$hookInstalled" +
                " deoptimized=$deoptimized enabled=${switchOn(module)} key=$KEY_FIX"
        )
    }

    companion object {
        @JvmField val INSTANCE = FrameworkImmersiveHooks()

        private const val CLS_INSETS_POLICY = "com.android.server.wm.InsetsPolicy"
        private const val KEY_FIX = "fix_fullscreen_collapse_bars"
        private const val KEY_MASTER = "master_switch"
        private const val LOG_THROTTLE_MS = 3000L
        private const val M_FORCES = "forcesImmersive"
        private const val M_FORCES_LANDSCAPE = "forcesLandscapeImmersive"
        private const val PREFS = "nevis_prefs"
        private const val TAG = "Nevis.FrameworkImmersive"
        private const val TYPE_STATUS_BAR = 0

        @Volatile private var installed = false
        @Volatile private var lastEnabled = false
        @Volatile private var lastHitLogMs = 0L
        @Volatile private var moduleRef: YukiModule? = null
        @Volatile private var receiverInstalled = false
        @Volatile private var remotePrefs: SharedPreferences? = null

        private val FORCES_CALLERS = arrayOf(
            "getNavControlTarget", "getStatusControlTarget", "hidesBarFromApp", "getFakeControlTarget"
        )

        /** R8 synthetic 回调：由 DispatchHookerA(ctorKind=0, variant=2) 转交。 */
        @JvmStatic
        @Throws(Throwable::class)
        fun `install$lambda$0$2`(
            self: FrameworkImmersiveHooks,
            module: YukiModule,
            method: Method?,
            chain: XposedInterface.Chain,
        ): Any? {
            Checks.f(chain, "chain")
            if (!self.switchOn(module)) return chain.proceed()
            val arg0 = chain.args.getOrNull(0) as? Int ?: 0
            if (arg0 != 0) return chain.proceed()
            if (chain.args.getOrNull(1) == null) return chain.proceed()
            val isForced = runCatching {
                val r = method?.invoke(chain.thisObject, chain.args[1])
                (r as? Boolean) ?: false
            }.getOrDefault(false)
            if (!isForced) return chain.proceed()
            self.logHit("src=forcesImmersive type=0->false (landscape fullscreen)")
            return java.lang.Boolean.FALSE
        }
    }
}

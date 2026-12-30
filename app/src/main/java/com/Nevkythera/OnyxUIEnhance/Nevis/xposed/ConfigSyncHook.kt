package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.qs.QSStyleHooks
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui.pixelclock.PixelClockHooks

/**
 * 配置同步广播接收端（运行在**每个安装了本 Hook 的作用域进程内**：SystemUI / Launcher3）。
 *
 * ## 为什么存在
 * 常规同步链路是「App → daemon 远程偏好 → Hook 读」，但实测在部分设备/框架组合上
 * 有两个断点：daemon 向 App 推送服务 binder 静默失效（App 拿不到 [XposedService]，
 * `remotePrefs` 恒为 null）；Hook 进程内 `getRemotePreferences()` 又是**只读**实现
 * （`UnsupportedOperationException: Read only implementation`），代写会抛异常被吞掉。
 * 结果 App 提交的配置根本到不了 Hook 侧 —— 桌面读不到「划卡结束进程」白名单，
 * 表现为勾选 + 重启后划卡仍不删进程。
 *
 * ## 本类打通的可靠通道
 * App 用**定向广播**把配置键值发给每个作用域进程（见 [XposedRepo.syncViaBroadcast]），
 * 本接收器收到后：
 *  1. **先写进 [HookConfigCache]（进程内内存）** —— 这是唯一不依赖 daemon / 远程偏好
 *     可写性的通道，Hook 侧读配置时优先命中它，配置即时生效；
 *  2. 再尝试代写远程偏好（保留原路径，成功时框架侧也更完整，失败不影响 ①）；
 *  3. 回发 ACK 广播给 App（Hook 存活信号）。
 *
 * 另外，注册成功后会主动发 [XposedRepo.ACTION_SYNC_REQUEST] 请 App 回一份**全量**
 * 配置：作用域进程刚被重启（如确认改动后重启桌面）时进程内缓存是空的，靠这次
 * 全量重建，保证「重启后」配置依然在。
 */
object ConfigSyncHook {

    private const val TAG = "Nevis.Sync"

    /**
     * 热重载会重建模块 ClassLoader，Kotlin `object` 的静态字段随类一起丢弃；
     * 用 Bootstrap ClassLoader 的 System.getProperties() 跨 ClassLoader 保存旧接收器，
     * 保证每个作用域进程任意时刻只有一个活跃同步接收器。
     */
    private const val PROP_RECEIVER = "nevis.config_sync.receiver"
    private const val PROP_APP = "nevis.config_sync.app"
    private const val PROP_REPORT_RECEIVER = "nevis.config_sync.report_receiver"
    private const val PROP_REPORT_APP = "nevis.config_sync.report_app"

    /**
     * 自绘 QS 面板即时生效键集合：与 [QSStyleHooks.onConfigChanged] 实际读取的键一一对应。
     * 任何一项变更广播到达后都必须触发 onConfigChanged，否则 Hook 侧缓存字段（如
     * shadeAnimType / tileStyleState / statusBar*State）不会刷新，表现为「设置不实时生效」。
     */
    private val QS_STYLE_KEYS = setOf(
        NevisConfig.KEY_NEVIS_QS_PANEL,
        NevisConfig.KEY_NEVIS_QS_TILE_LAYOUT,
        NevisConfig.KEY_NEVIS_QS_TILE_STYLE,
        NevisConfig.KEY_M3E_QS_TILE_ICON,
        NevisConfig.KEY_NEVIS_QS_TILE_PRESS_EFFECT,
        NevisConfig.KEY_NEVIS_QS_TILE_CORNER_INACTIVE,
        NevisConfig.KEY_NEVIS_QS_TILE_CORNER_ACTIVE,
        NevisConfig.KEY_NEVIS_QS_TILE_BG_INACTIVE_OPACITY,
        NevisConfig.KEY_NEVIS_QS_TILE_BG_ACTIVE_OPACITY,
        NevisConfig.KEY_NEVIS_QS_TILE_BG_STYLE,
        NevisConfig.KEY_NEVIS_QS_SCRIM_OPACITY,
        NevisConfig.KEY_NEVIS_QS_SCRIM_CONCENTRATION,
        *NevisConfig.QS_GLASS_KEYS.toTypedArray(),
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_ALIGN,
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_OFFSET,
        NevisConfig.KEY_NEVIS_QS_DATE_ALIGN,
        NevisConfig.KEY_NEVIS_QS_DATE_OFFSET,
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_SCALE,
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_HEIGHT,
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_PERCENT,
        NevisConfig.KEY_NEVIS_QS_STATUS_BAR_BATTERY_STYLE,
        NevisConfig.KEY_SHADE_COLLAPSE_ANIM_TYPE,
        NevisConfig.KEY_MASTER_SWITCH,
    )

    fun install(module: YukiModule) {
        try {
            // onPackageReady 时机早于 Application attach（实测 currentApplication() 为
            // null，日志 event=sync_hook result=skip reason=no_application 证实），
            // 因此改为**主线程延迟重试**，直到拿到 Application 再注册接收器。
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            var attempt = 0

            fun tryInstall() {
                val app = runCatching {
                    Class.forName("android.app.ActivityThread")
                        .getDeclaredMethod("currentApplication")
                        .invoke(null) as? Application
                }.getOrNull()
                if (app == null) {
                    if (++attempt <= 20) { // 约 10s 内每 500ms 重试一次
                        main.postDelayed({ tryInstall() }, 500L)
                    } else {
                        module.log(Log.WARN, TAG, "event=sync_hook result=fail reason=no_application_after_retry")
                    }
                    return
                }
                registerReceiver(module, app, attempt)
            }

            tryInstall()
        } catch (t: Throwable) {
            module.log(Log.WARN, TAG, "event=sync_hook result=fail err=$t")
        }
    }

    private fun registerReceiver(module: YukiModule, app: Application, attempt: Int) {
        try {
            // ★ 先反注册上一个 ClassLoader 遗留的接收器，避免热重载后多个接收器叠加
            val props = System.getProperties()
            val oldReceiver = props.remove(PROP_RECEIVER) as? BroadcastReceiver
            val oldApp = props.remove(PROP_APP) as? Application
            val hadOld = oldReceiver != null && oldApp != null
            if (hadOld) {
                runCatching { oldApp!!.unregisterReceiver(oldReceiver!!) }
                    .onFailure { module.log(Log.WARN, TAG, "event=sync_hook result=unregister_old_fail err=$it") }
            }
            val oldReportReceiver = props.remove(PROP_REPORT_RECEIVER) as? BroadcastReceiver
            val oldReportApp = props.remove(PROP_REPORT_APP) as? Application
            if (oldReportReceiver != null && oldReportApp != null) {
                runCatching { oldReportApp.unregisterReceiver(oldReportReceiver) }
                    .onFailure { module.log(Log.WARN, TAG, "event=sync_hook result=unregister_old_report_fail err=$it") }
            }
            // ★ 热重载重建 HookConfigCache 后先从远程偏好灌入已落盘配置：
            //   即使 App 不在后台、收不到 ACTION_SYNC_REQUEST，Hook 也能立即读到应用内配置
            //   （日期显示、候选磁贴等不再回落默认值）。
            runCatching {
                module.getRemotePreferences(XposedRepo.REMOTE_PREFS_NAME).all.let {
                    HookConfigCache.apply(it)
                }
            }.onFailure {
                module.log(Log.WARN, TAG, "event=sync_hook result=cache_restore_fail err=$it")
            }
            val receiver = object : BroadcastReceiver() {
                @Suppress("DEPRECATION")
                override fun onReceive(context: Context, intent: Intent) {
                    try {
                        val group = intent.getStringExtra(XposedRepo.EXTRA_GROUP)
                            ?: XposedRepo.REMOTE_PREFS_NAME
                        val kv = intent.getBundleExtra(XposedRepo.EXTRA_KV)
                        if (kv != null && !kv.isEmpty) {
                            // ★ ① 先无条件写进进程内缓存：这是最可靠的一条通道，
                            //   即使下面写远程偏好因只读实现失败，Hook 侧读配置也能命中。
                            HookConfigCache.apply(kv)
                            // ★ 图标增强热重载：配置广播到达时，若本批含图标增强键，
                            //   主动清桌面图标缓存并 forceReload。热重载只重装 hook 不杀进程，
                            //   已 bind 的图标是生成期缓存产物、不会自动重生成 —— 这是
                            //   「图标增强 hook 热重载不生效」的根因。非桌面进程在 refresh
                            //   内部按类存在性安全跳过。见 LauncherIconEnhanceHooks.doRefresh。
                            if (containsIconEnhanceKey(kv)) {
                                LauncherIconEnhanceHooks.onConfigChanged(module, context.classLoader)
                            }
                            // ★ 像素时钟风格切换即时生效：收到 pixel_clock_style 广播时，
                            //   让 SystemUI 进程内已注入的存活 View 直接换绘制分支，无需重启 SystemUI。
                            //   非 SystemUI 进程无存活 View，onStyleChanged 内部安全跳过。
                            if (kv.containsKey(NevisConfig.KEY_PIXEL_CLOCK_STYLE)) {
                                PixelClockHooks.onStyleChanged(module)
                            }
                            // ★ 像素时钟开关即时生效★：改开关 + 热重载不杀 SystemUI，
                            // setClockPlugin 不会再被调；收到开关键广播后主动触发自愈注入/撤出，
                            // 无需重启作用域（开关广播比样式广播多一个 master_switch 触发源）。
                            if (kv.containsKey(NevisConfig.KEY_PIXEL_CLOCK) ||
                                kv.containsKey(NevisConfig.KEY_MASTER_SWITCH)
                            ) {
                                PixelClockHooks.onSwitchChanged(module)
                            }
                            // ★ 自绘 QS 样式面板：开关或磁贴布局变更广播到达后即时挂载/撤出或重排，
                            //   无需重启 SystemUI（热重载路径同样由本回调覆盖）。
                            if (kv.keySet().any { it in QS_STYLE_KEYS }) {
                                // 把 kv 一并传下去：热重载后当前 ClassLoader 的 HookConfigCache 是空的，
                                // 直接消费本批键值才能确保编辑磁贴即时生效。
                                QSStyleHooks.onConfigChanged(module, kv)
                            }
                            // ★ 诊断：无论下面远程偏好是否只读，都先打印本次落地的键集合，
                            //   以及「划卡结束进程」白名单的条数。这样只读实现下也能一眼看出
                            //   白名单到底有没有进进程缓存（此前 readonly_skip 不带 keys，是排查盲点）。
                            //   该日志属详细诊断，受「详细日志」门控（verbose 关闭时不输出）。
                            val wlRaw = kv.getString(NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES, null)
                            val wlCount = wlRaw?.takeIf { it.isNotBlank() }?.split('\n')?.count { it.isNotBlank() } ?: 0
                            HookLog.i(module, TAG,
                                "event=sync_apply_cache group=$group keys=${kv.keySet().joinToString(",")} " +
                                    "swipe_kill_whitelist=$wlCount")
                            try {
                                val prefs = module.getRemotePreferences(group)
                                val editor = prefs.edit()
                                for (k in kv.keySet()) {
                                    when (val v = kv.get(k)) {
                                        is Boolean -> editor.putBoolean(k, v)
                                        is Int -> editor.putInt(k, v)
                                        is Long -> editor.putLong(k, v)
                                        is Float -> editor.putFloat(k, v)
                                        is String -> editor.putString(k, v)
                                        else -> editor.remove(k)
                                    }
                                }
                                // commit 同步落盘（经 daemon 写库）；部分框架实现下
                                // SystemUI 进程内远程偏好只读（实测
                                // UnsupportedOperationException: Read only
                                // implementation），写入失败可忽略 —— App 侧经服务
                                // 通道已写过同一份远程偏好。
                                editor.commit()
                                HookLog.i(module, TAG, "event=sync_apply group=$group keys=${kv.keySet().joinToString(",")}")
                            } catch (t: Throwable) {
                                // SystemUI 进程内远程偏好只读（实测 UnsupportedOperationException:
                                // Read only implementation），写入失败可忽略——App 侧经服务通道已写过
                                // 同一份远程偏好，且本模块运行期读取走 getRemotePreferences 直接读同文件，
                                // 配置仍实时生效。降为 DEBUG，避免每次同步设置都刷一条 WARN 造成"告警轰炸"。
                                // ★ 带上 keys，避免只读实现下完全看不到「这次同步了哪些键」。
                                HookLog.d(module, TAG, "event=sync_apply result=readonly_skip keys=${kv.keySet().joinToString(",")} err=$t")
                            }
                        }
                        // ACK：告知 App「本作用域进程内的 Hook 活着」—— 无论写入成功与否
                        // 都要回（ACK 是激活信号，不能被写入异常吞掉）。
                        context.sendBroadcast(
                            Intent(XposedRepo.ACTION_SYNC_ACK)
                                .setPackage(XposedRepo.APP_PACKAGE)
                        )
                    } catch (t: Throwable) {
                        module.log(Log.WARN, TAG, "event=sync_ack result=fail err=$t")
                    }
                }
            }

            // Android 13+ 动态注册跨应用接收器需显式声明 exported；目标 ROM 是 A11，
            // 但保持兼容写法，避免高版本框架上注册失败。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(
                    receiver,
                    IntentFilter(XposedRepo.ACTION_SYNC_CONFIG),
                    Context.RECEIVER_EXPORTED,
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(receiver, IntentFilter(XposedRepo.ACTION_SYNC_CONFIG))
            }
            props[PROP_RECEIVER] = receiver
            props[PROP_APP] = app

            // App 绑定服务时请求回报本进程生效快照；远程偏好只读时这是回收编辑结果的唯一通道
            val reportReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val snapshot = HookConfigCache.snapshot()
                    if (snapshot.isEmpty) return
                    runCatching {
                        context.sendBroadcast(
                            Intent(XposedRepo.ACTION_SYNC_REPORT)
                                .setPackage(XposedRepo.APP_PACKAGE)
                                .putExtra(XposedRepo.EXTRA_KV, snapshot)
                        )
                    }.onFailure {
                        module.log(Log.WARN, TAG, "event=sync_report result=fail err=$it")
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(
                    reportReceiver,
                    IntentFilter(XposedRepo.ACTION_CONFIG_REPORT_REQUEST),
                    Context.RECEIVER_EXPORTED,
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(reportReceiver, IntentFilter(XposedRepo.ACTION_CONFIG_REPORT_REQUEST))
            }
            props[PROP_REPORT_RECEIVER] = reportReceiver
            props[PROP_REPORT_APP] = app
            HookLog.i(module, TAG, "event=sync_hook result=installed attempt=$attempt replaced=$hadOld")

            // ★ 每次注册都请 App 回全量配置：热重载会重建模块 ClassLoader，
            //   HookConfigCache（Kotlin object）随旧 ClassLoader 一同清空，
            //   「热重载时进程内缓存仍有效」的假设并不成立。若不重拉全量，
            //   在远程偏好只读的实现下 readString 会回落 DEFAULT，
            //   把控制中心已提交的磁贴规格布局重置为默认。
            runCatching {
                app.sendBroadcast(
                    Intent(XposedRepo.ACTION_SYNC_REQUEST)
                        .setPackage(XposedRepo.APP_PACKAGE)
                )
                HookLog.i(module, TAG, "event=sync_request result=sent action=request_all replaced=$hadOld")
            }.onFailure {
                module.log(Log.WARN, TAG, "event=sync_request result=fail err=$it")
            }
        } catch (t: Throwable) {
            module.log(Log.WARN, TAG, "event=sync_hook result=fail err=$t")
        }
    }

    /**
     * 本批广播是否含「图标增强」生成期键。
     * 只有铺满/染色（及其子键、取色模式）会改变**图标生成结果**，需要清缓存重生成；
     * 退出贴合背景是 draw() 期实时读取、无需重生成，故不列入（避免无谓的桌面 reload）。
     */
    private fun containsIconEnhanceKey(kv: Bundle): Boolean = kv.keySet().any {
        it == NevisConfig.KEY_ICON_FILL_LEGACY ||
            it == NevisConfig.KEY_ICON_FILL_LEGACY_SCALE ||
            it == NevisConfig.KEY_ICON_BG_FROM_ICON ||
            it == NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY ||
            it == NevisConfig.KEY_ICON_BG_COLOR_MODE
    }
}

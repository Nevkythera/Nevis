package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.annotation.xposed.YukiHookLibXposedEntry
import com.highcapable.yukihookapi.hook.xposed.YukiHookXposedModule

/**
 * YukiHook 迁移骨架入口（编译验证用）。
 *
 * 该入口以 libxposed API 102 为底座，声明热重载策略为 MANUAL，
 * 作用域与旧 [NevisModule] 一致。迁移期间先用最小 hook 验证
 * KSP / 依赖 / 注解处理链是否打通，通过后再把各 *Hooks 逐步挂入。
 */
@YukiHookLibXposedEntry(
    targetApiVersion = 102,
    scope = ["com.android.systemui", "com.android.launcher3", "com.android.deskclock", "com.android.settings", "system"],
    hotReload = YukiHookLibXposedEntry.HotReload.MANUAL,
)
object YukiHookEntry : YukiHookXposedModule {
    override fun onHook() {
        YukiHook.encase {
            loadApp("com.android.systemui") {
                // 最小验证 hook：PackageParam.hook(Member) 是 YukiHook core 原生 API，
                // 无需 KavaRef。空实现仅验证 DSL 编译与安装链。
                Class.forName("android.widget.TextView")
                    .getDeclaredMethod("setText", CharSequence::class.java)
                    .hook { after { /* skeleton: no-op */ } }
            }
        }
    }
}

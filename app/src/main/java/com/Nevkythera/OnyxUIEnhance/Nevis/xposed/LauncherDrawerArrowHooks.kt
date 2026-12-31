package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.graphics.Canvas
import android.graphics.drawable.Drawable
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface

/**
 * 隐藏 OnyxUI Home（com.android.launcher3）桌面 Dock 栏上方的「应用抽屉箭头指示器」。
 *
 * 反编译实证（OnyxUI_Home_11.apk / smali_classes2）：
 *   - 桌面层实际 Views 为 `com.android.quickstep.views.ShelfScrimView`，
 *     继承自 `com.android.launcher3.views.ScrimView`（scrim_view.xml 指定）。
 *   - 常驻箭头由 `ScrimView.mDragHandle` 绘制：
 *     `onDraw(Canvas)` → `drawDragHandle(Canvas)` → `mDragHandle.draw(canvas)`；
 *     drawable 来自 `drag_handle_indicator_shadow.xml` → `ShadowDrawable` →
 *     `drag_handle_indicator_no_shadow.xml`（向上的 chevron）。
 *   - `updateDragHandleVisibility(Drawable)` 根据 `shouldDragHandleBeVisible()`
 *     决定装载还是清空 `mDragHandle`。
 *   - `ShelfScrimView.shouldDragHandleBeVisible()` 覆写了基类：当双区上滑模型且
 *     未达新手引导阈值时**直接返回 true，不调用 super**，因此只 hook 基类不够，
 *     必须同时 hook 子类与基类的 `shouldDragHandleBeVisible()`。
 *   - `ArrowTipView` / `ArrowPopup` 是教学气泡与弹窗箭头，不是本目标。
 *
 * 门控：[NevisConfig.KEY_HIDE_DRAWER_ARROW_INDICATOR]（作用域 LAUNCHER，
 * 经 pending 确认后重启桌面生效），并尊重总开关 [NevisConfig.KEY_MASTER_SWITCH]。
 *
 * 四层拦截，保证开关开启后不绘制、不留触摸教学动画：
 *   1) `shouldDragHandleBeVisible()`（ShelfScrimView + ScrimView）→ false，
 *      让原生 `updateDragHandleVisibility` 主动清空 `mDragHandle` 并 invalidate；
 *   2) `drawDragHandle(Canvas)`（ScrimView，ShelfScrimView 未覆写）→ 直接跳过绘制；
 *   3) `startDragHandleEducationAnim()`（ScrimView）→ false，禁掉点击箭头的教学动画；
 *   4) `updateDragHandleVisibility(Drawable)`（ScrimView private）→ 兜底清空 mDragHandle。
 */
object LauncherDrawerArrowHooks {

    private const val TAG = "Nevis"
    private const val CLS_SCRIM_VIEW = "com.android.launcher3.views.ScrimView"
    private const val CLS_SHELF_SCRIM_VIEW = "com.android.quickstep.views.ShelfScrimView"

    /** 进程内缓存优先、远程偏好兜底（与 [LauncherHooks] 同口径）。 */
    private fun readBoolCached(module: YukiModule, key: String, def: Boolean): Boolean =
        if (HookConfigCache.contains(key)) HookConfigCache.getBoolean(key, def)
        else runCatching { module.getRemotePreferences(NevisConfig.PREFS_NAME).getBoolean(key, def) }
            .getOrDefault(def)

    private fun enabled(module: YukiModule): Boolean {
        if (!readBoolCached(module, NevisConfig.KEY_MASTER_SWITCH, true)) return false
        return readBoolCached(module, NevisConfig.KEY_HIDE_DRAWER_ARROW_INDICATOR, false)
    }

    fun install(module: YukiModule, cl: ClassLoader) {
        val scrim = runCatching { cl.loadClass(CLS_SCRIM_VIEW) }.getOrNull()
        if (scrim == null) {
            HookLog.w(module, TAG,
                "event=launcher_drawer_arrow result=skip reason=scrim_view_not_found cls=$CLS_SCRIM_VIEW")
            return
        }

        var installed = 0
        // ① 可见性判定：基类 + ShelfScrimView 子类（子类存在直接 return true 的快路径）。
        val classes = listOfNotNull(
            scrim,
            runCatching { cl.loadClass(CLS_SHELF_SCRIM_VIEW) }.getOrNull(),
        )
        for (c in classes) {
            val m = runCatching { c.getDeclaredMethod("shouldDragHandleBeVisible") }.getOrNull()
                ?: continue
            m.isAccessible = true
            module.hook(m)
                .setId("launcher_hide_drawer_arrow_visible_${c.name}")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    if (enabled(module)) false as Any else chain.proceed()
                }
            installed++
        }

        // ② 绘制兜底：无论 drawable 以何种途径留存在 mDragHandle，都直接跳过绘制。
        runCatching { scrim.getDeclaredMethod("drawDragHandle", Canvas::class.java) }.getOrNull()
            ?.let { m ->
                m.isAccessible = true
                module.hook(m)
                    .setId("launcher_hide_drawer_arrow_draw")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        if (enabled(module)) return@intercept Unit
                        chain.proceed()
                    }
                installed++
            }

        // ③ 教学动画兜底：隐藏后点击原命中区域不再播放箭头演示动画。
        runCatching { scrim.getDeclaredMethod("startDragHandleEducationAnim") }.getOrNull()
            ?.let { m ->
                m.isAccessible = true
                module.hook(m)
                    .setId("launcher_hide_drawer_arrow_education")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        if (enabled(module)) false as Any else chain.proceed()
                    }
                installed++
            }

        // ④ 装载兜底：private updateDragHandleVisibility(Drawable)，开启时主动清空并刷新。
        runCatching {
            scrim.getDeclaredMethod("updateDragHandleVisibility", Drawable::class.java)
        }.getOrNull()?.let { m ->
            m.isAccessible = true
            val fDragHandle = runCatching { scrim.getDeclaredField("mDragHandle") }.getOrNull()
                ?.apply { isAccessible = true }
            module.hook(m)
                .setId("launcher_hide_drawer_arrow_update")
                .setPriority(XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept { chain ->
                    if (!enabled(module)) return@intercept chain.proceed()
                    val self = chain.thisObject
                    if (fDragHandle != null && runCatching { fDragHandle.get(self) }.getOrNull() != null) {
                        runCatching {
                            fDragHandle.set(self, null)
                            (self as? android.view.View)?.invalidate()
                        }
                    }
                    Unit
                }
            installed++
        }

        HookLog.i(module, TAG,
            "event=launcher_drawer_arrow result=ok hooks=$installed")
    }
}

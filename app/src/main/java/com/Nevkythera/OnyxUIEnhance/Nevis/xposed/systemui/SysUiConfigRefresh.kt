package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.YukiModule

/**
 * 系统界面「重启后 Configuration 缓存不刷新」修复 —— ★ 217 起**停用**（取舍）。
 *
 * ## 为什么停用（项目约定）
 *
 * 实机反馈三条：
 *  1. 本机制导致滑动 QS 磁贴分页列表时卡顿；被强制刷新后「每两个分页之间的间隔
 *     被判定为 0dp，即贴在一起」；
 *  2. 本 hook **并没有解决**当初的目标（系统界面重启后资源不主动刷新）；
 *  3. 修起来代价高，允许适当取舍。
 *
 * ## 「0dp」的机制（ROM 反编译实证，不是猜测）
 *
 * `PagedTileLayout.java`：
 * ```
 * :393  mPageGap = getContext().getResources()
 *              .getDimensionPixelSize(R.dimen.qs_tile_margin_horizontal);
 * :530  getChildAt(i).setTranslationX(((r.left - getScrollX()) / width) * mPageGap);
 * ```
 * `TileLayout.updateResources():126` 也用
 * `resources.getConfiguration().orientation == 1` 选横 / 竖屏列数。
 * `Resources#getConfiguration()` 是 SystemUI 资源读取的**极高频**入口，
 * `getDimensionPixelSize()` 依赖它选资源 qualifier。
 *
 * 216 的「返回 `Configuration(cfg)` 副本」策略只要校正窗口激活，就会让这个 getter
 * 返回**非 framework 内部原对象**。AOSP 11 `ResourcesImpl#getConfiguration()` 返回的是
 * 内部 `mConfiguration` **引用**，调用方（含 ROM 资源框架、`updateConfiguration()`
 * 的 diff 计算、`PagedTileLayout.mLayoutOrientation` 的比较）依赖对象同一性与完整字段；
 * 换成副本会破坏资源查找与配置比较，于是 `qs_tile_margin_horizontal` 被解析成 0
 * → `mPageGap = 0` → 分页贴在一起，同时高频路径每次构造新对象 → 滑动掉帧。
 *
 * ## 更致命的结构性死锁：校正窗口永远不会关闭
 *
 * 216 的窗口关闭条件是「getter 发现 `cfg.orientation == realOrientation`，即系统已同步」，
 * 但**原问题恰恰就是系统界面重启后不派发 configuration change**。也就是说在真正需要
 * 修复的场景里系统永远不会同步方向 → `correctionActive` 恒为 true → getter
 * **每一次调用都返回一个新副本**。副作用不是「一次性」而是「持续到进程结束」，
 * 这正好解释了卡顿与 0dp 为什么在日常使用中反复出现，而不只是重启后第一帧。
 *
 * 换言之：要靠替换 getter 返回值去「修」方向，就必须持续替换；持续替换就必然破坏
 * 资源查找。收益（原问题未解决）为零，代价（QS 分页不可用）为高，没有可调参数
 * 或节流能同时满足两端 —— 这是结构性矛盾，不是实现细节没调好。
 *
 * ## 217 的取舍
 *
 * **彻底不再 hook `Resources#getConfiguration()`**：`install()` 只打一条 disabled 日志，
 * 不注册任何钩子、不起 tick、不读 prefs、不碰 Configuration。SystemUI 的 Configuration /
 * 资源链路完全交回 ROM，QS 分页与资源 qualifier 恢复原生行为。
 *
 * `NevisModule.kt` 仍保留对 `install()` 的调用，目的是在 LSPosed 日志里留下
 * `event=config_refresh result=disabled` 这条可验证的版本证据（确认 217 确已停用），
 * 而不是静默删除调用导致无法判断运行时是否真的没挂钩子。
 *
 * ## 若将来恢复，正确方向
 *
 * 不是 hook getter，而是：监听系统真正派发的 `onConfigurationChanged`、在 QS 面板
 * 重建时定点调用 `TileLayout.updateResources()` / `PagedTileLayout` 的重算入口，
 * 或针对具体未刷新的 View 做定点 `invalidate()` —— **绝不改变
 * `Resources#getConfiguration()` 的返回值**。
 */
object SysUiConfigRefresh {

    private const val TAG = "Nevis.ConfigRefresh"

    @Suppress("UNUSED_PARAMETER")
    fun install(module: YukiModule, cl: ClassLoader) {
        HookLog.i(module, TAG,
            "event=config_refresh result=disabled reason=qs_paged_tile_regression " +
                "detail=no_getConfiguration_hook")
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.BarMetrics
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.EditActions
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.RestartMenu
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.rememberRebootRunner

/** 底栏高度（与 NevisPage 的 bottomSpacer 对齐，防止最后一条卡片被盖住）。 */
@Composable private fun bottomBarHeight() = BarMetrics.bottomBarHeight

/** 三级页入口（如「系统界面」下的控制中心 / 状态栏）。 */
data class FeatureSubEntry(
    @StringRes val labelRes: Int,
    val iconRes: Int? = null,
    val onClick: () -> Unit,
)

/**
 * 「修复」列表组里的一条开关项。
 *
 * @param labelRes 主标题资源 id（如「修复QS面板上滑退出动画」）。
 * @param descRes 副标题（说明）资源 id，可为空。
 * @param iconRes 左侧图标，可为空（空时文字顶左对齐）。
 * @param checked 当前开关状态。
 * @param onCheckedChange 使用者拨动开关的回调。
 */
data class FixEntry(
    @StringRes val labelRes: Int,
    /** 该开关对应的配置键（[NevisConfig.KEY_*]）。用于在「具体改动」清单里点击后跳转过来时，让本卡片被高光定位。 */
    val configKey: String? = null,
    @StringRes val descRes: Int? = null,
    val iconRes: Int? = null,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit,
)

/**
 * 「功能」列表组里的一条**数值滑块**项（与 [FixEntry] 同组、同外壳）。
 *
 * 典型用法是带「跟随系统」的特殊滑块：`valueRange` 从 `-1f` 起，
 * `-1` 由调用方在 [valueText] 里翻译成「跟随系统」，其余为绝对值。
 * 不传 iconRes —— [SliderWidget] 在无图标时不会渲染图标槽位，也就不会
 * 出现「空图标占位 / 图标浮在上方」的排版问题。
 *
 * @param valueText 当前值的展示文案（如 "28dp" / "跟随系统"），由调用方在
 *                  Composable 作用域里用 `stringResource` 拼好后传入。
 */
data class SliderEntry(
    /** 对应配置键，用于「具体改动」清单跳转后的高光定位。 */
    val configKey: String,
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int? = null,
    val value: Float,
    val valueRange: ClosedFloatingPointRange<Float>,
    val valueText: String,
    val onValueChange: (Float) -> Unit,
)

/**
 * 作用域二级页：**某个作用域下的具体功能管理**（系统界面 / 桌面 / 设置 / 闹钟）。
 *
 * 由四个独立的 Activity（[com.Nevkythera.OnyxUIEnhance.Nevis.SystemUiActivity] 等）
 * 各自承载 —— 点「功能」页的入口卡片即跳转到对应 Activity，返回键 `finish()` 回主界面。
 *
 * 本页自带顶栏（返回 + 重启作用域）与重启菜单浮层，是一个**自包含**的页面，
 * 不依赖主界面的状态，因此能直接放进单独的 Activity。
 *
 * 现阶段为骨架（敬请期待）—— 但结构已就绪：顶栏带返回按钮，且保留「重启作用域」
 * 入口（因为本页配置将 hook 该进程，改完需要重启对应进程才生效）。
 *
 * @param scope 当前二级页对应的作用域（门控落地后用于决定「重启作用域」具体杀哪个进程）。
 * @param titleRes 顶栏大标题的资源 id（如 `R.string.feature_systemui`）。
 * @param onBack 返回动作（Activity 里即 `finish()`）。
 */
@Composable
fun FeatureSubPage(
    scope: ScopeTarget,
    @StringRes titleRes: Int,
    onBack: () -> Unit,
    subEntries: List<FeatureSubEntry> = emptyList(),
    /** 入口卡片的**内部**内容边距（文字相对卡片上下边缘的内边距）。默认与 BaseWidget 一致。 */
    subEntryContentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
    /** 「修复」列表组：一组修复型开关（带主/副标题的 SwitchWidget）。默认空。 */
    fixEntries: List<FixEntry> = emptyList(),
    /** 「功能」列表组（无标题，置于「修复」组之上）：正式功能开关（带主/副标题的 SwitchWidget）。默认空。 */
    featureEntries: List<FixEntry> = emptyList(),
    /**
     * 与 [featureEntries] **同一个无名列表组**里的数值滑块（渲染在开关之后）。
     * 用于「自定义状态栏高度 / 控件大小」这类带「跟随系统」的特殊滑块。默认空。
     */
    sliderEntries: List<SliderEntry> = emptyList(),
    /** 「杂项」列表组：一组杂项开关（带主/副标题的 SwitchWidget）。默认空。 */
    miscEntries: List<FixEntry> = emptyList(),
    /**
     * 「杂项」列表组里的**入口型条目**（跳转二级页，如「指纹 Ripple 解锁动效」）。
     * 渲染在 [miscEntries] 之后、同一列表组内，用带右箭头的 [OptionWidget]。
     */
    miscActionEntries: List<FeatureSubEntry> = emptyList(),
    /**
     * 需要高光定位的配置键（来自重启确认页的跳转 extra）。命中对应卡片时播放两下闪烁。
     * 透传给内部所有 [SplicedColumnGroup]。
     */
    highlightKey: String? = null,
    /** 顶部卡片（[leadingCard]）对应的配置键；用于让该卡片也能被高光定位。默认不定位。 */
    leadingCardKey: String? = null,
    /**
     * 顶部自定义卡片内容 —— 用于取代原来的「敬请期待」占位。
     * 非空时渲染在最上方（原占位所在位置），典型用法是「开关 + 点左侧进二级页」的卡片。
     */
    leadingCard: (@Composable () -> Unit)? = null,
    /**
     * 位于顶部卡片组**之外**、紧随其后的独立内容。
     *
     * 与 [leadingCard] 不同：leadingCard 会被包进顶层 `SplicedColumnGroup(title = "")`
     * 的一个 entry 里；本参数渲染在**该组闭合之后**，用于放不属于顶部组、
     * 需要独立成组的功能入口（如 OnyxUI Home 的「划卡结束进程」）。
     */
    afterLeadingContent: (@Composable () -> Unit)? = null,
    /**
     * [leadingCard] 本身是否**已经是一个完整的 [SplicedColumnGroup]**。
     *
     * 默认 false（兼容单卡片用法，如控制中心的「开关 + 跳二级页」卡片）：
     * 内容会被包进顶层组的一个 entry，由外层提供卡片外壳与圆角。
     *
     * 置 true 时直接作为**顶层独立组**渲染，不再套外层 entry —— 因为
     * [SplicedColumnGroup] 自带左右 8dp 边距，若再包一层就会形成「组套组」，
     * 内部卡片左右各多 8dp，宽度与同页其它卡片不一致（OnyxUI Home「模糊」组）。
     */
    leadingCardAsGroup: Boolean = false,
    /**
     * 编辑态 FAB（应用 / 撤销更改）：透传给 [NevisPage]，在返回顶部 FAB 左侧渲染。
     * 供带草稿配置的功能页（如两个动画页）使用；普通页面不传即无。
     */
    editActions: EditActions? = null,
) {
    var restartMenuVisible by remember { mutableStateOf(false) }
    val rebootRunner = rememberRebootRunner()
    // 热重载门控：本页自包含的 ConfigStore（不依赖宿主传配置）
    val context = androidx.compose.ui.platform.LocalContext.current
    val pageConfig = remember(context) {
        ConfigStore(
            com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo.getInstance(context)
        )
    }

    NevisPage(
        title = stringResource(titleRes),
        bottomSpacer = bottomBarHeight(),
        isBackAvailable = true,
        onBackClick = onBack,
        isRestartAvailable = true,
        restartEnabled = true,
        onRestartClick = { restartMenuVisible = true },
        // ★ 透传高光定位键：NevisPage 据此先滚动定位、再触发卡片两下高光。
        highlightKey = highlightKey,
        // ★ 透传编辑态 FAB（应用 / 撤销更改）。
        editActions = editActions,
    ) {
        // ★ 已是完整卡片组的顶部内容：直接作为顶层组渲染，不再包一层 entry。
        //   「组套组」会让两组各带左右 8dp 边距，内部卡片比同页其它卡片窄 8dp。
        if (leadingCardAsGroup) leadingCard?.invoke()

        if (subEntries.isNotEmpty() || (leadingCard != null && !leadingCardAsGroup)) {
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                // 普通顶部单卡片：取代原来的「敬请期待」占位，仍由外层组提供卡片外壳。
                val card = leadingCard
                if (card != null && !leadingCardAsGroup) {
                    entry(leadingCardKey ?: "leading_card") { card() }
                }
                subEntries.forEach { sub ->
                    entry("sub_${sub.labelRes}") {
                        OptionWidget(
                            contentPadding = subEntryContentPadding,
                            title = stringResource(sub.labelRes),
                            iconRes = sub.iconRes,
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = sub.onClick,
                        )
                    }
                }
            }
        } else if (
            fixEntries.isEmpty() && miscEntries.isEmpty() && miscActionEntries.isEmpty() && featureEntries.isEmpty() &&
            sliderEntries.isEmpty() && afterLeadingContent == null && !leadingCardAsGroup
        ) {
            // 整页空空如也时才显示「敬请期待」占位
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                entry("coming_soon") {
                    OptionWidget(
                        contentPadding = subEntryContentPadding,
                        title = stringResource(R.string.coming_soon),
                        description = stringResource(R.string.entry_subpage_hint),
                        iconRes = R.drawable.info_outline,
                        enabled = false,
                        showArrow = false,
                        onClick = { },
                    )
                }
            }
        }

        // ★ 顶部卡片组之外的独立内容：与上面的组并列，不在同一个列表组内。
        afterLeadingContent?.invoke()

        // 「功能」列表组（无标题，置于「修复」组之上）：开关 + 数值滑块共用同一组外壳
        if (featureEntries.isNotEmpty() || sliderEntries.isNotEmpty()) {
            SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                featureEntries.forEach { f ->
                    entry(f.configKey ?: "feature_${f.labelRes}") {
                        SwitchWidget(
                            title = stringResource(f.labelRes),
                            description = f.descRes?.let { stringResource(it) },
                            iconRes = f.iconRes,
                            // 功能项无图标：文字顶左，与同页有图标卡片视觉区分
                            reserveIconSpace = false,
                            checked = f.checked,
                            onCheckedChange = f.onCheckedChange,
                        )
                    }
                }
                sliderEntries.forEach { s ->
                    entry(s.configKey) {
                        SliderWidget(
                            title = stringResource(s.labelRes),
                            description = s.descRes?.let { stringResource(it) },
                            // 不传 iconRes：无空图标占位，也没有图标浮在标题上方
                            value = s.value,
                            valueRange = s.valueRange,
                            valueText = s.valueText,
                            onValueChange = s.onValueChange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 「修复」列表组：修复型开关（分组标题来自 group_fix）
        if (fixEntries.isNotEmpty()) {
            SplicedColumnGroup(title = stringResource(R.string.group_fix), highlightKey = highlightKey) {
                fixEntries.forEach { fix ->
                    entry(fix.configKey ?: "fix_${fix.labelRes}") {
                        SwitchWidget(
                            title = stringResource(fix.labelRes),
                            description = fix.descRes?.let { stringResource(it) },
                            iconRes = fix.iconRes,
                            // 修复项无图标：文字顶左，与同页有图标卡片视觉区分
                            reserveIconSpace = false,
                            checked = fix.checked,
                            onCheckedChange = fix.onCheckedChange,
                        )
                    }
                }
            }
        }

        // 「杂项」列表组：放在列表最底部（分组标题来自 group_misc）
        if (miscEntries.isNotEmpty() || miscActionEntries.isNotEmpty()) {
            SplicedColumnGroup(title = stringResource(R.string.group_misc), highlightKey = highlightKey) {
                miscEntries.forEach { misc ->
                    entry(misc.configKey ?: "misc_${misc.labelRes}") {
                        SwitchWidget(
                            title = stringResource(misc.labelRes),
                            description = misc.descRes?.let { stringResource(it) },
                            iconRes = misc.iconRes,
                            // 杂项无图标：文字顶左
                            reserveIconSpace = false,
                            checked = misc.checked,
                            onCheckedChange = misc.onCheckedChange,
                        )
                    }
                }
                // 入口型条目（如指纹 Ripple）：与开关同组，带右箭头的 OptionWidget。
                miscActionEntries.forEach { act ->
                    entry("misc_action_${act.labelRes}") {
                        OptionWidget(
                            title = stringResource(act.labelRes),
                            description = null,
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = act.onClick,
                        )
                    }
                }
            }
        }
    }

    RestartMenu(
        visible = restartMenuVisible,
        onDismiss = { restartMenuVisible = false },
        // 热重载门控：pending 区里待应用的改动条数（0 = 两项置灰）。
        // 响应式读取：pending 变更（拨开关）立刻刷新菜单启用态。
        pendingCount = pageConfig.reactivePendingCount(),
        onHotReload = {
            com.Nevkythera.OnyxUIEnhance.Nevis.PendingScopesActivity.start(context, hotReload = true)
        },
        onRestartScopes = {
            com.Nevkythera.OnyxUIEnhance.Nevis.PendingScopesActivity.start(context, hotReload = false)
        },
        onReboot = rebootRunner,
    )
}

package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SegmentedChoiceWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SliderWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SwitchWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R


/** OnyxUI Home 页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。 */
@Composable
fun LauncherScreen(config: ConfigStore, highlightKey: String? = null, onBack: () -> Unit) {
    val nav = NevisNav

    NevisScaffold(config = config) {
        val launcherAppBlur by config.launcherAppBlur
        // 滑块语义：最左（-1）= 跟随系统；0~150 直接为 px（内部值即 px）。
        val appBlurText = if (launcherAppBlur < 0) {
            stringResource(R.string.app_launch_blur_system)
        } else {
            "$launcherAppBlur px"
        }
        val blur by config.launcherBlurRadius
        // 与「应用启动模糊强度」完全一致：最左（-1）= 跟随系统；0~150 直接为 px。
        val blurText = if (blur < 0) {
            stringResource(R.string.app_launch_blur_system)
        } else {
            "$blur px"
        }
        val exitAnimTouchKeep by config.exitAnimTouchKeep
        val exitIconParallelAnim by config.exitIconParallelAnim
        val iconFillLegacy by config.iconFillLegacy
        val iconBgFromIcon by config.iconBgFromIcon
        val iconExitFollowBg by config.iconExitFollowBg
        val iconFillLegacyScale by config.iconFillLegacyScale
        val iconBgFromIconLegacyOnly by config.iconBgFromIconLegacyOnly
        val iconBgColorMode by config.iconBgColorMode
        val hideDrawerArrowIndicator by config.hideDrawerArrowIndicator

        FeatureSubPage(
            scope = ScopeTarget.LAUNCHER,
            titleRes = R.string.entry_launcher,
            onBack = onBack,
            // ★ 透传高光定位键：NevisPage 据此创建协调器，先滚动定位再触发卡片高光。
            highlightKey = highlightKey,
            leadingCard = {
                SplicedColumnGroup(
                    title = stringResource(R.string.group_blur),
                    highlightKey = highlightKey,
                ) {
                    entry(NevisConfig.KEY_LAUNCHER_APP_BLUR) {
                        SliderWidget(
                            title = stringResource(R.string.app_launch_blur),
                            description = stringResource(R.string.app_launch_blur_desc),
                            value = launcherAppBlur.toFloat(),
                            valueRange = -1f..150f,
                            valueText = appBlurText,
                            // 内部值即 px：最左 -1 = 跟随系统，0~150 = 模糊强度 px。
                            onValueChange = { config.setLauncherAppBlur(it.toInt()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 返回桌面 / 最近任务 / 应用抽屉 共用同一壁纸模糊半径（单滑块、单 hook）。
                    entry(NevisConfig.KEY_LAUNCHER_BLUR_RADIUS) {
                        SliderWidget(
                            title = stringResource(R.string.return_home_blur),
                            description = stringResource(R.string.return_home_blur_desc),
                            value = blur.toFloat(),
                            valueRange = -1f..150f,
                            valueText = blurText,
                            // 内部值即 px：最左 -1 = 跟随系统，0~150 = 模糊半径 px。
                            onValueChange = { config.setLauncherBlurRadius(it.toInt()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            // 「模糊」组本身已是完整 SplicedColumnGroup，作为顶层组直接渲染。
            leadingCardAsGroup = true,
            afterLeadingContent = {
                // ★ 动画卡片已迁入 LauncherAnimActivity；本组只留一张入口卡片跳转过去。
                SplicedColumnGroup(
                    title = stringResource(R.string.group_animation),
                    highlightKey = highlightKey,
                ) {
                    entry("launcher_anim_entry") {
                        OptionWidget(
                            title = stringResource(R.string.entry_launcher_anim),
                            description = stringResource(R.string.entry_launcher_anim_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.LauncherAnim) },
                        )
                    }
                    // 触摸不打断退出动画：开关卡片。
                    entry(NevisConfig.KEY_EXIT_ANIM_TOUCH_KEEP) {
                        SwitchWidget(
                            title = stringResource(R.string.exit_anim_touch_keep),
                            description = stringResource(R.string.exit_anim_touch_keep_desc),
                            checked = exitAnimTouchKeep,
                            onCheckedChange = { config.setExitAnimTouchKeep(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 图标并行动画：仅「触摸不打断退出动画」开启时显示。
                    entry(NevisConfig.KEY_EXIT_ICON_PARALLEL_ANIM, visible = exitAnimTouchKeep) {
                        SwitchWidget(
                            title = stringResource(R.string.exit_icon_parallel_anim),
                            description = stringResource(R.string.exit_icon_parallel_anim_desc),
                            checked = exitIconParallelAnim,
                            onCheckedChange = { config.setExitIconParallelAnim(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 退出图标贴合背景：总开关。
                    entry(NevisConfig.KEY_ICON_EXIT_FOLLOW_BG) {
                        SwitchWidget(
                            title = stringResource(R.string.icon_exit_follow_bg),
                            description = stringResource(R.string.icon_exit_follow_bg_desc),
                            checked = iconExitFollowBg,
                            onCheckedChange = { config.setIconExitFollowBg(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // ★「图标」组：插在「动画」组与「最近任务」组之间（项目约定）。
                SplicedColumnGroup(
                    title = stringResource(R.string.group_icon),
                    highlightKey = highlightKey,
                ) {
                    entry(NevisConfig.KEY_ICON_FILL_LEGACY) {
                        SwitchWidget(
                            title = stringResource(R.string.icon_fill_legacy),
                            description = stringResource(R.string.icon_fill_legacy_desc),
                            checked = iconFillLegacy,
                            onCheckedChange = { config.setIconFillLegacy(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 铺满缩放倍率：仅铺满开关开启时显示（100=完全铺满容器）。
                    entry(NevisConfig.KEY_ICON_FILL_LEGACY_SCALE, visible = iconFillLegacy) {
                        SliderWidget(
                            title = stringResource(R.string.icon_fill_legacy_scale),
                            description = stringResource(R.string.icon_fill_legacy_scale_desc),
                            value = iconFillLegacyScale.toFloat(),
                            valueRange = 50f..100f,
                            valueText = "$iconFillLegacyScale%",
                            onValueChange = { config.setIconFillLegacyScale(it.toInt()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    entry(NevisConfig.KEY_ICON_BG_FROM_ICON) {
                        SwitchWidget(
                            title = stringResource(R.string.icon_bg_from_icon),
                            description = stringResource(R.string.icon_bg_from_icon_desc),
                            checked = iconBgFromIcon,
                            onCheckedChange = { config.setIconBgFromIcon(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 子开关：仅对非自适应图标染色（仅染色开关开启时显示）。
                    entry(NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY, visible = iconBgFromIcon) {
                        SwitchWidget(
                            title = stringResource(R.string.icon_bg_from_icon_legacy_only),
                            description = stringResource(R.string.icon_bg_from_icon_legacy_only_desc),
                            checked = iconBgFromIconLegacyOnly,
                            onCheckedChange = { config.setIconBgFromIconLegacyOnly(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 取色范围分段按钮：整体主色 / 四周颜色（仅染色开关开启时显示）。
                    entry(NevisConfig.KEY_ICON_BG_COLOR_MODE, visible = iconBgFromIcon) {
                        SegmentedChoiceWidget(
                            title = stringResource(R.string.icon_bg_color_mode),
                            description = stringResource(R.string.icon_bg_color_mode_desc),
                            options = listOf(
                                stringResource(R.string.icon_bg_color_mode_whole),
                                stringResource(R.string.icon_bg_color_mode_edge),
                            ),
                            selectedIndex = iconBgColorMode,
                            onSelect = { config.setIconBgColorMode(it) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // 「划卡结束进程」入口：独立成组，排在「图标」组下方。
                SplicedColumnGroup(title = stringResource(R.string.group_recents), highlightKey = highlightKey) {
                    entry(NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES) {
                        OptionWidget(
                            title = stringResource(R.string.swipe_kill_process),
                            description = stringResource(R.string.swipe_kill_process_desc),
                            reserveLeadingSlot = false,
                            showArrow = true,
                            onClick = { nav.to(Route.LauncherAppList) },
                        )
                    }
                }
                // ★ 页面最下方的「其它」卡片组：隐藏桌面抽屉箭头指示器。
                SplicedColumnGroup(
                    title = stringResource(R.string.group_onyxui_other),
                    highlightKey = highlightKey,
                ) {
                    entry(NevisConfig.KEY_HIDE_DRAWER_ARROW_INDICATOR) {
                        SwitchWidget(
                            title = stringResource(R.string.hide_drawer_arrow_indicator),
                            description = stringResource(R.string.hide_drawer_arrow_indicator_desc),
                            checked = hideDrawerArrowIndicator,
                            onCheckedChange = { config.setHideDrawerArrowIndicator(it) },
                            reserveIconSpace = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
        )
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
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

/**
 * 「OnyxUI Home」二级页（作用域 [ScopeTarget.LAUNCHER] = `com.android.launcher3`）。
 *
 * 与 CSE 的 `LauncherActivity` 同构：独立 Activity，所有 hook 都挂在桌面进程，
 * 改完点「重启作用域」杀桌面进程即重载配置。
 */
class LauncherActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        // 来自重启确认页「具体改动」清单的跳转：需要高光定位到对应卡片的配置键。
        val highlightKey = intent.getStringExtra(ChangeNav.EXTRA_HIGHLIGHT_KEY)

        setContent {
            NevisScaffold(config = config) {
                val appBlur by config.launcherAppBlur
                // 滑块语义：最左（-1）= 跟随系统；0~150 直接为 px（内部值即 px）。
                val appBlurText = if (appBlur < 0) {
                    stringResource(R.string.app_launch_blur_system)
                } else {
                    "$appBlur px"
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

                // 253/255「动画」卡片已迁入独立的 LauncherAnimActivity「过渡动画调节」页，
                // 本页只保留一张入口卡片（见 afterLeadingContent）。

                FeatureSubPage(
                    scope = ScopeTarget.LAUNCHER,
                    titleRes = R.string.entry_launcher,
                    onBack = { finish() },
                    // ★ 透传高光定位键：NevisPage 据此创建协调器，先滚动定位再触发卡片高光。
                    //   漏传会让本页所有卡片在新协调器逻辑下完全不闪（pendingKey 恒为 null）。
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
                                    value = appBlur.toFloat(),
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
                    // 「模糊」组本身已是完整 SplicedColumnGroup，作为顶层组直接渲染，
                    // 不再被外层 entry 包一层（否则左右各多 8dp，宽度与其它卡片不一致）。
                    leadingCardAsGroup = true,
                    // 组顺序：模糊 → 过渡动画调节入口 → 最近任务。afterLeadingContent 在 NevisPage 的
                    // Column 里依次渲染，多个 SplicedColumnGroup 并列即自然形成上下顺序。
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
                                    onClick = { LauncherAnimActivity.start(this@LauncherActivity) },
                                )
                            }
                            // 触摸不打断退出动画：开关卡片。hook 在桌面进程 RectFSpringAnim.cancel，
                            // 走 pending 门控，重启桌面后生效。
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
                            // 图标并行动画：仅「触摸不打断退出动画」开启时显示（稳定键 → 展开收起动画）。
                            // 开启后退出动画播放期间点击桌面图标打开新应用不再强制销毁旧动画。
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
                            // 退出图标贴合背景：总开关——所有图标退出动画取消前景视差，整体随背景移动。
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
                                    // ★ 不显示左侧图标：无图标时 OptionWidget 自动不保留 leading 槽位，
                                    //   标题与描述顶到最左，与同页纯文字卡片视觉一致。
                                    reserveLeadingSlot = false,
                                    showArrow = true,
                                    onClick = { LauncherAppListActivity.start(this@LauncherActivity) },
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, LauncherActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

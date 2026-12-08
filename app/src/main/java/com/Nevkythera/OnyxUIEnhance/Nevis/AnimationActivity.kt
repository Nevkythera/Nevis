package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.res.stringResource
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager

/**
 * 「自定义界面转场动画」三级页：从「系统界面」二级页进入（位于「锁屏界面」下方）。
 *
 * 本页收纳**系统级**界面转场动画，共五个功能入口：
 *  1. 跨Activity过渡动画 —— 已实现，进 [ActivityTransitionAnimActivity] 调全维度参数；
 *  1b. 跨Task过渡动画 —— 已搭骨架，进 [TaskTransitionAnimActivity]（transit 8/9/10/11/16）；
 *  2. 旋转动画 —— 已实现，进 [RotationAnimActivity] 调位移/缩放/旋转/淡变全维度参数；
 *  3. 息屏解锁进入应用界面动画 —— 壳子（敬请期待）；
 *  4. 亮屏解锁进入应用界面动画 —— 已搭骨架，进 [ScreenOnUnlockAnimActivity]（hook 挂 system_server
 *     AppTransition#loadAnimation 的 keyguard transit 20/21，当前默认放行原生）。
 *
 * 跨 Activity 动画的 hook 落在 system_server（本机 A11 无 Shell Transitions，
 * 只有 AppTransition#loadAnimation 能覆盖所有应用转场），故 scope 用 [ScopeTarget.SYSTEM_SERVER]，
 * 顶栏「重启作用域」会正确重启 system_server 使改动生效。
 */
class AnimationActivity : ComponentActivity() {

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
                FeatureSubPage(
                    scope = ScopeTarget.SYSTEM_SERVER,
                    titleRes = R.string.entry_animation,
                    onBack = { finish() },
                    highlightKey = highlightKey,
                    // 四个功能入口：「跨Activity过渡动画」「旋转动画」已实现，其余两个为壳子（敬请期待）。
                    // 各页总门控开关已挪到对应三级页「动画预览」下方的高亮开关。
                    leadingCard = {
                        SplicedColumnGroup(title = "", highlightKey = highlightKey) {
                            // 1. 跨Activity过渡动画 —— 已实现，进入全维度参数调节页。
                            entry(NevisConfig.KEY_CUSTOM_ACTIVITY_TRANSITION) {
                                OptionWidget(
                                    title = stringResource(R.string.custom_activity_transition),
                                    description = stringResource(R.string.custom_activity_transition_desc),
                                    reserveLeadingSlot = false,
                                    // 右侧小箭头：与项目其它入口卡片写法一致（OptionWidget 默认 showArrow=true）。
                                    showArrow = true,
                                    // build lambda 带 receiver，this 不指向 Activity，须显式限定。
                                    onClick = { ActivityTransitionAnimActivity.start(this@AnimationActivity) },
                                )
                            }
                            // 1b. 跨Task过渡动画 —— 骨架，进入全维度参数调节页（transit 8/9/10/11/16）。
                            entry(NevisConfig.KEY_CUSTOM_TASK_TRANSITION) {
                                OptionWidget(
                                    title = stringResource(R.string.custom_task_transition),
                                    description = stringResource(R.string.custom_task_transition_desc),
                                    reserveLeadingSlot = false,
                                    showArrow = true,
                                    onClick = { TaskTransitionAnimActivity.start(this@AnimationActivity) },
                                )
                            }
                            // 2. 旋转动画 —— 已实现，进入独立的位移/缩放/旋转/淡变全维度调节页。
                            entry(NevisConfig.KEY_CUSTOM_ROTATION_ANIM) {
                                OptionWidget(
                                    title = stringResource(R.string.entry_rotation_anim),
                                    description = stringResource(R.string.entry_rotation_anim_desc),
                                    reserveLeadingSlot = false,
                                    showArrow = true,
                                    onClick = { RotationAnimActivity.start(this@AnimationActivity) },
                                )
                            }
                            // 3. 息屏解锁进入应用界面动画 —— 进入独立配置页（hook 挂 system_server
                            //    AppTransition#loadKeyguardExitAnimation，gate transit 20、排除桌面侧 21）。
                            entry("entry_aod_unlock_anim") {
                                OptionWidget(
                                    title = stringResource(R.string.entry_aod_unlock_anim),
                                    description = stringResource(R.string.entry_aod_unlock_anim_desc),
                                    reserveLeadingSlot = false,
                                    showArrow = true,
                                    onClick = { ScreenOffUnlockAnimActivity.start(this@AnimationActivity) },
                                )
                            }
                            // 4. 亮屏解锁进入应用界面动画 —— 进入独立配置页（新 key；
                            //    原 entry_screen_off_unlock_anim 字符串/key 保留供以后引用）。
                            entry("entry_screen_on_unlock_anim") {
                                OptionWidget(
                                    title = stringResource(R.string.entry_screen_on_unlock_anim),
                                    description = stringResource(R.string.entry_screen_on_unlock_anim_desc),
                                    reserveLeadingSlot = false,
                                    showArrow = true,
                                    onClick = { ScreenOnUnlockAnimActivity.start(this@AnimationActivity) },
                                )
                            }
                        }
                    },
                    leadingCardAsGroup = true,
                )
            }
        }
    }

    /** 壳子入口点击反馈：提示「敬请期待」。 */
    private fun showComingSoon() {
        M3eToast.show(getString(R.string.coming_soon))
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, AnimationActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

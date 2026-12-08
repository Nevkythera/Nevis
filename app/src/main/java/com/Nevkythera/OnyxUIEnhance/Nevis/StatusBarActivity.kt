package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FixEntry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 状态栏（Status Bar）三级页：从「系统界面」二级页进入。
 *
 * 与其它作用域二级页同构：独立 Activity，自带大标题顶栏 + 重启作用域浮层，
 * 返回键 `finish()` 回到「系统界面」。配置改完需要重启 SystemUI 进程生效。
 *
 * ★ 241：「自定义状态栏高度」「自定义控件大小」两个滑块已按设计要求删除。
 * ★ 242：新增「状态栏控件居中」（默认关），本页共 2 个功能开关：
 *   「在浅色背景下将状态栏上的图标与文字颜色改为纯黑色」与「状态栏控件居中」。
 */
class StatusBarActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        // 「具体改动」清单跳转过来时用于高光定位对应开关卡片。
        val highlightKey = intent.getStringExtra(
            com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav.EXTRA_HIGHLIGHT_KEY
        )

        setContent {
            NevisScaffold(config = config) {
                FeatureSubPage(
                    scope = ScopeTarget.SYSTEM_UI,
                    titleRes = R.string.entry_status_bar,
                    onBack = { finish() },
                    highlightKey = highlightKey,
                    // 无名「功能」列表组：置于「修复」组之上，2 个开关（都默认关）。
                    featureEntries = listOf(
                        FixEntry(
                            configKey = NevisConfig.KEY_STATUSBAR_BLACK_ON_LIGHT,
                            labelRes = R.string.statusbar_black_on_light,
                            descRes = R.string.statusbar_black_on_light_desc,
                            checked = config.statusbarBlackOnLight.value,
                            onCheckedChange = config::setStatusbarBlackOnLight,
                        ),
                        FixEntry(
                            configKey = NevisConfig.KEY_STATUSBAR_CENTER_ITEMS,
                            labelRes = R.string.statusbar_center_items,
                            descRes = R.string.statusbar_center_items_desc,
                            checked = config.statusbarCenterItems.value,
                            onCheckedChange = config::setStatusbarCenterItems,
                        ),
                    ),
                    fixEntries = listOf(
                        FixEntry(
                            configKey = NevisConfig.KEY_FIX_FULLSCREEN_COLLAPSE_BARS,
                            labelRes = R.string.fix_fullscreen_collapse_bars,
                            descRes = R.string.fix_fullscreen_collapse_bars_desc,
                            checked = config.fixFullscreenCollapseBars.value,
                            onCheckedChange = config::setFixFullscreenCollapseBars,
                        ),
                    ),
                )
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, StatusBarActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

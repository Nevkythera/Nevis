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
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.screens.FeatureSubPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.R

/**
 * 「系统框架」二级页（作用域 [ScopeTarget.SYSTEM_SERVER] = `system`）。
 *
 * 与 CSE 同构：独立 Activity，所有 hook 都挂在 system_server 进程，
 * 改完点「重启作用域」杀 system_server 即重载配置（注意 system_server 重载等同软重启）。
 *
 * 现阶段承载系统框架相关信息展示（框架名称 / 版本 / API），后续在此扩展
 * system_server 作用域下的具体功能项。
 */
class FrameworkActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        // 来自重启确认页「具体改动」清单的跳转：需要高光定位到对应卡片的配置键。
        val highlightKey = intent.getStringExtra(ChangeNav.EXTRA_HIGHLIGHT_KEY)
        // 框架信息来自 XposedRepo 缓存（服务绑定成功后填充），未激活时可能为 null。
        val info = XposedRepo.getInstance(this).frameworkInfo()

        setContent {
            NevisScaffold(config = config) {
                FeatureSubPage(
                    scope = ScopeTarget.SYSTEM_SERVER,
                    titleRes = R.string.entry_framework,
                    onBack = { finish() },
                    // ★ 透传高光定位键：返回页据此滚动定位并触发卡片两下高光闪烁。
                    highlightKey = highlightKey,
                    // 框架信息组已是一个完整 SplicedColumnGroup，作为顶层组直接渲染，
                    // 不再被外层 entry 再包一层（避免左右各多 8dp、宽度与其它卡片不一致）。
                    leadingCardAsGroup = true,
                    leadingCard = {
                        SplicedColumnGroup(
                            title = stringResource(R.string.group_framework_info),
                            highlightKey = highlightKey,
                        ) {
                            entry("framework_name") {
                                OptionWidget(
                                    title = stringResource(R.string.framework_name),
                                    description = info?.name?.takeIf { it.isNotBlank() } ?: "LSPosed",
                                    showArrow = false,
                                    iconRes = R.drawable.architecture,
                                    onClick = { },
                                )
                            }
                            entry("framework_version") {
                                OptionWidget(
                                    title = stringResource(R.string.framework_version),
                                    description = info?.version?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.unknown),
                                    showArrow = false,
                                    iconRes = R.drawable.architecture,
                                    onClick = { },
                                )
                            }
                            entry("framework_api") {
                                OptionWidget(
                                    title = stringResource(R.string.framework_api),
                                    description = if (info != null && info.apiVersion > 0)
                                        info.apiVersion.toString() else stringResource(R.string.unknown),
                                    showArrow = false,
                                    iconRes = R.drawable.architecture,
                                    onClick = { },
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
                Intent(context, FrameworkActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

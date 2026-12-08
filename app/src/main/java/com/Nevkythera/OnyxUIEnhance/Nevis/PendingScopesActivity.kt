package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.PendingChangesCard
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ConfirmIconBar
import com.Nevkythera.OnyxUIEnhance.Nevis.ChangeNav
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.util.SystemUiRestarter
import com.Nevkythera.OnyxUIEnhance.Nevis.util.rememberAppIconPainter

/**
 * 待应用改动确认页（热重载门控的最终确认端）。
 *
 * 重启菜单里点「热重载作用域」/「重启作用域」后进入本页：把 pending 改动按
 * [NevisConfig.SCOPE_TAGS] 聚合出的作用域以列表形式展示（应用名 + 包名 + 改动
 * 条数），使用者点「确认」后才真正执行：
 *
 *  1. [PendingStore.commitAll] —— pending 合并进 committed（本地 + 推远程），
 *     Hook 侧从此读到新值；
 *  2. 按 mode 执行：
 *     - HOT_RELOAD → [XposedRepo.hotReloadTargets]（框架只重载模块代码，不杀进程）；
 *       系统框架改动无法热重载，只提示需重启系统；
 *     - RESTART → root `pkill` 各作用域进程；包含系统框架时直接走整机重启。
 *
 * 取消则 pending 原样保留，回到上一页仍显示「待应用」。
 */
class PendingScopesActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val hotMode = intent.getStringExtra(EXTRA_MODE) != MODE_RESTART
        val config = ConfigStore(XposedRepo.getInstance(this))

        setContent {
            NevisScaffold(config = config) {
                PendingScopesPage(
                    config = config,
                    hotMode = hotMode,
                    onBack = { finish() },
                    onConfirmed = { execute(config, hotMode) },
                )
            }
        }
    }

    // ---------------------------------------------------------------- 执行

    private fun execute(config: ConfigStore, hotMode: Boolean) {
        val repo = XposedRepo.getInstance(this)
        // ★ 248：**先提交，再决定要不要重启**。
        //   旧版先判 `scopes.isEmpty()` 就 finish：pending 里若存在未登记
        //   SCOPE_TAGS 的键（版本迁移残留 / 漏登记的新配置），scopes 为空但改动
        //   确实存在，会被永久丢在 pending 区、永远不生效。现在无论作用域集合
        //   是否为空，都先把 pending 合并进 committed（含同步落盘）。
        //   scopes 必须在 commitAll 清空 pending 之前算好。
        val scopes = config.pendingScopes().keys
        val hasChanges = PendingStore.keys(repo).isNotEmpty()
        PendingStore.commitAll(repo)
        if (!hasChanges) {
            finish()
            return
        }

        val appContext = applicationContext
        if (hotMode) {
            val reloadable = scopes.filter { it != ScopeTarget.SYSTEM_SERVER }
            if (ScopeTarget.SYSTEM_SERVER in scopes) {
                M3eToast.show(appContext.getString(R.string.pending_system_server_warn), long = true)
            }
            if (reloadable.isEmpty()) {
                finish()
                return
            }
            if (!repo.isActive) {
                M3eToast.show(appContext.getString(R.string.pending_not_active), long = true)
                finish()
                return
            }
            repo.hotReloadTargets(reloadable.map { it.processName }.toSet()) { results ->
                // 热重载请求已被框架受理即视为执行成功（框架可能异步返回 IN_PROGRESS，
                // 此时不应报失败）。只有完全没有目标时才提示失败。
                if (results.isEmpty()) {
                    M3eToast.show(appContext.getString(R.string.pending_hot_failed), long = true)
                } else {
                    M3eToast.show(appContext.getString(R.string.pending_hot_done), long = true)
                }
            }
        } else {
            if (ScopeTarget.SYSTEM_SERVER in scopes) {
                // 系统框架只能整机重启（重载它等于软重启）
                if (SystemUiRestarter.rebootSystem()) {
                    M3eToast.show(appContext.getString(R.string.pending_done), long = true)
                } else {
                    M3eToast.show(appContext.getString(R.string.pending_no_root), long = true)
                }
            } else {
                var allOk = SystemUiRestarter.isRootAvailable()
                if (!allOk) {
                    M3eToast.show(appContext.getString(R.string.pending_no_root), long = true)
                } else {
                    for (s in scopes) {
                        if (!SystemUiRestarter.restartProcess(s.processName)) allOk = false
                    }
                    M3eToast.show(
                        appContext.getString(
                            if (allOk) R.string.pending_done else R.string.pending_hot_failed
                        ),
                        long = true
                    )
                }
            }
        }
        finish()
    }

    // ---------------------------------------------------------------- 页面

    @Composable
    private fun PendingScopesPage(
        config: ConfigStore,
        hotMode: Boolean,
        onBack: () -> Unit,
        onConfirmed: () -> Unit,
    ) {
        val scopes = remember { config.pendingScopes().toSortedMap() }
        val empty = scopes.isEmpty()

        NevisPage(
            title = stringResource(
                if (hotMode) R.string.pending_page_title_hot else R.string.pending_page_title_restart
            ),
            isBackAvailable = true,
            onBackClick = onBack,
            // ★ 底部固定确认栏与滚动内容分离：给内容留出被栏体遮挡的高度。
            bottomSpacer = 96.dp,
            overlay = {
                if (!empty) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 20.dp)
                    ) {
                        ConfirmIconBar(
                            onCancel = onBack,
                            onConfirm = onConfirmed,
                            cancelLabel = stringResource(R.string.dialog_cancel),
                            confirmLabel = stringResource(
                                if (hotMode) R.string.pending_confirm_hot
                                else R.string.pending_confirm_restart
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
        ) {
            if (empty) {
                Text(
                    text = stringResource(R.string.pending_scopes_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            } else {
                // 具体改动：默认折叠，点按展开 / 收起；与重启菜单共用同一组件。
                // 与下方作用域卡片同宽（SplicedColumnGroup 默认左右 8dp）。
                // 展开后每条改动可点：直接跳到对应设置页并高光定位该卡片。
                PendingChangesCard(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    onChangeClick = { key ->
                        ChangeNav.navigate(this@PendingScopesActivity, key)
                    },
                )
                SplicedColumnGroup(title = "") {
                    scopes.forEach { (scope, count) ->
                        entry("scope_${scope.name}") {
                            // 左侧显示「相对应作用域应用」的真实图标（系统桌面同款），
                            // 不再用重启图标；取不到时退回内置矢量图。
                            val iconPackage =
                                if (scope == ScopeTarget.SYSTEM_SERVER) "android" else scope.scopeKey
                            val appIcon = rememberAppIconPainter(iconPackage)
                            OptionWidget(
                                iconPainter = appIcon,
                                iconRes = if (appIcon == null) scope.iconRes else null,
                                title = stringResource(scope.displayRes),
                                description = "${scope.scopeKey} · " +
                                    stringResource(R.string.pending_items_count, count),
                                showArrow = false,
                                onClick = { },
                            )
                        }
                    }
                }
                if (hotMode && ScopeTarget.SYSTEM_SERVER in scopes.keys) {
                    Text(
                        text = stringResource(R.string.pending_system_server_warn),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                if (!hotMode && ScopeTarget.SYSTEM_SERVER in scopes.keys) {
                    Text(
                        text = stringResource(R.string.pending_system_server_reboot_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                if (!XposedRepo.getInstance(this@PendingScopesActivity).isActive) {
                    Text(
                        text = stringResource(R.string.pending_not_active),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                // ★ 取消 / 确认按钮已移到 NevisPage 的 overlay 底部固定栏，与滚动内容分离。
            }
        }
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val MODE_RESTART = "restart"

        /** @param hotReload true = 热重载模式；false = 重启作用域模式。 */
        fun start(context: Context, hotReload: Boolean) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, PendingScopesActivity::class.java).apply {
                    putExtra(EXTRA_MODE, if (hotReload) "hot" else MODE_RESTART)
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

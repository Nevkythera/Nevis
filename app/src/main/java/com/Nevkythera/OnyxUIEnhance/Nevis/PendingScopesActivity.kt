package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.NevisNav
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.PendingChangesCard
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.ConfirmIconBar
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import com.Nevkythera.OnyxUIEnhance.Nevis.util.SystemUiRestarter
import com.Nevkythera.OnyxUIEnhance.Nevis.util.rememberAppIconPainter
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import io.github.suqi8.coui.kmp.theme.COUITheme


/**
 * 待应用改动确认页内容（供独立 Activity 与单 Activity Navigation3 route 共用）。
 *
 * [onChangeClick] 由调用方决定「具体改动」卡片点击后的跳转：
 * 独立 Activity 走 [ChangeNav.navigate]，单 Activity 走 [NevisNav.toKey]。
 */
@Composable
fun PendingScopesRouteScreen(
    config: ConfigStore,
    hotMode: Boolean,
    onBack: () -> Unit,
    onConfirmed: () -> Unit,
    onChangeClick: ((String) -> Unit)? = null,
) {
    val clickHandler: (String) -> Unit = onChangeClick ?: { key -> NevisNav.toKey(key) }
    NevisScaffold(config = config) {
        PendingScopesPage(
            config = config,
            hotMode = hotMode,
            onBack = onBack,
            onConfirmed = onConfirmed,
            onChangeClick = clickHandler,
        )
    }
}

@Composable
private fun PendingScopesPage(
    config: ConfigStore,
    hotMode: Boolean,
    onBack: () -> Unit,
    onConfirmed: () -> Unit,
    onChangeClick: (String) -> Unit,
) {
    val context = LocalContext.current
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
            PendingNoticeText(
                text = stringResource(R.string.pending_scopes_none),
                error = false,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        } else {
            // 具体改动：默认折叠，点按展开 / 收起；展开后每条改动可点跳转并高光定位。
            // 左右间距由 PendingChangesCard 按主题内置对齐标准卡片（COUI 16dp / M3E 8dp），
            // 这里只给与下方卡片组的纵向分隔。
            PendingChangesCard(
                modifier = Modifier.padding(bottom = 8.dp),
                onChangeClick = onChangeClick,
            )
            SplicedColumnGroup(title = "") {
                scopes.forEach { (scope, count) ->
                    entry("scope_${scope.name}") {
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
                PendingNoticeText(
                    text = stringResource(R.string.pending_system_server_warn),
                    error = true,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (!hotMode && ScopeTarget.SYSTEM_SERVER in scopes.keys) {
                PendingNoticeText(
                    text = stringResource(R.string.pending_system_server_reboot_note),
                    error = true,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (!XposedRepo.getInstance(context).isActive) {
                PendingNoticeText(
                    text = stringResource(R.string.pending_not_active),
                    error = true,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/**
 * 确认页里的说明 / 警告文字（空态、system_server 警告、未激活提示）。
 *
 * COUI 主题下完全使用 COUI 控件：[CouiText] + `COUITheme.textStyles` + `COUITheme.colorScheme`；
 * M3E 分支保留 Material3 Text。error=true 时用 error 语义色，否则用次要说明色。
 */
@Composable
private fun PendingNoticeText(
    text: String,
    error: Boolean,
    modifier: Modifier = Modifier,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiText(
            text = text,
            style = COUITheme.textStyles.bodyS,
            color = if (error) COUITheme.colorScheme.error else COUITheme.colorScheme.labelSecondary,
            modifier = modifier,
        )
    } else {
        androidx.compose.material3.Text(
            text = text,
            style = if (error) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = if (error) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = modifier,
        )
    }
}

/**
 * 执行 pending 改动（提交 + 热重载/重启）。
 *
 * @param context 用于取 XposedRepo / Toast 文案；[onDone] 执行完成后关闭确认页
 *                （独立 Activity = finish()，单 Activity = NevisNav.back()）。
 */
fun executePendingScopes(
    context: Context,
    config: ConfigStore,
    hotMode: Boolean,
    onDone: () -> Unit,
) {
    val repo = XposedRepo.getInstance(context)
    // ★ 248：**先提交，再决定要不要重启**。
    val appContext = context.applicationContext
    val scopes = config.pendingScopes().keys
    val pendingKeys = PendingStore.keys(repo)
    val hasChanges = pendingKeys.isNotEmpty()
    PendingStore.commitAll(repo)
    if (!hasChanges) {
        onDone()
        return
    }
    if (hotMode) {
        val reloadable = scopes.filter { it != ScopeTarget.SYSTEM_SERVER }
        if (ScopeTarget.SYSTEM_SERVER in scopes) {
            M3eToast.show(appContext.getString(R.string.pending_system_server_warn), long = true)
        }
        if (reloadable.isEmpty()) {
            onDone()
            return
        }
        if (!repo.isActive) {
            M3eToast.show(appContext.getString(R.string.pending_not_active), long = true)
            onDone()
            return
        }
        repo.hotReloadTargets(reloadable.map { it.processName }.toSet()) { results ->
            if (results.isEmpty()) {
                M3eToast.show(appContext.getString(R.string.pending_hot_failed), long = true)
            } else {
                M3eToast.show(appContext.getString(R.string.pending_hot_done), long = true)
            }
        }
    } else {
        if (ScopeTarget.SYSTEM_SERVER in scopes) {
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
    onDone()
}

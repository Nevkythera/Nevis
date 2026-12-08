package com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat

/**
 * 「需要重启作用域」二次确认对话框。
 *
 * 正文先写「将重启以下作用域」，随后逐行列出各作用域包名（一个包名一行）；
 * 若清单含系统框架（system_server），末尾再补一行红色强调小字提示「确认后将重启设备」。
 * 使用者确认后由调用方用 root 直接重启对应进程（system_server 走整机重启）以重新注入 Hook。
 */
@Composable
fun HookRepairConfirmDialog(
    scopes: List<ScopeTarget>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    // ★ 逐行列包名：普通作用域用 processName（即 com.android.xxx 包名），
    //   系统框架的 processName 是 system_server，正好作为它那一行的显示名。
    val hasSystemServer = scopes.any { it == ScopeTarget.SYSTEM_SERVER }
    NevisDialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // ★ 只有「标题 / 说明 / 包名清单 / 警告」这类正文进入滚动容器：
                //   小屏（如 410×502 手表）包名清单较长时正文可滚动，避免被父级高度上限裁掉。
                //   ★ 底部「取消/确定」按钮 Row 放在滚动容器之外，始终固定在底部不随正文滚动。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResourceCompat(id = R.drawable.warning_filled),
                        contentDescription = null,
                        tint = colorScheme.tertiary,
                        modifier = Modifier
                            .size(36.dp)
                            .padding(bottom = 8.dp),
                    )
                    Text(
                        text = stringResource(R.string.hook_repair_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.hook_repair_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    // ★ 包名逐行列出（一个包名一行），文本左对齐便于逐行阅读。
                    Text(
                        text = scopes.joinToString("\n") { it.processName },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    )
                    // ★ 含系统框架时末尾换行补一行红色强调小字提示（重启设备警告）。
                    if (hasSystemServer) {
                        Text(
                            text = stringResource(R.string.hook_repair_system_server_warn),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.error,
                            textAlign = TextAlign.Start,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        )
                    }
                }
                // ★ 底部按钮：滚动容器之外，固定在底部，不随正文滚动。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    FilledTonalButton(onClick = onConfirm) {
                        Text(stringResource(R.string.hook_repair_confirm))
                    }
                }
            }
        }
    }
}

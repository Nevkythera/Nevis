package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.DevDiagRuntime
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ScopeTarget
import com.Nevkythera.OnyxUIEnhance.Nevis.data.TransitionAnimExport
import com.Nevkythera.OnyxUIEnhance.Nevis.data.TransitionAnimImport
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.HookRepairConfirmDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.ToastTestPlayer
import com.Nevkythera.OnyxUIEnhance.Nevis.util.SystemUiRestarter
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.SplicedColumnGroup
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.StopFabSpec
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.entry
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「开发人员选项」页 —— 从「关于 → 应用配置」组进入的特殊页面。
 *
 * ★ 特殊约定：本页用 [NevisPage]（非 FeatureSubPage），顶栏**不带「重启作用域」菜单**
 *   （isRestartAvailable 默认 false），与作者彩蛋页同类，供调试/实验性开关使用。
 *
 * 当前内容：
 *  - 构建信息（版本名 / 版本代码）+ 当前时间戳；
 *  - Hook 进程状态：仅停留在本页时轮询各作用域心跳文件，实时显示存活/未响应与最后心跳时间戳；
 *  - 撤销标记：原散落在主页状态卡长按 / 版本条目长按的两个 flag 操作集中到这里。
 */
class DeveloperOptionsActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))
        val versionName = BuildConfig.VERSION_NAME
        val versionCode = BuildConfig.VERSION_CODE

        setContent {
            NevisScaffold(config = config) {
                DeveloperOptionsPage(
                    config = config,
                    versionLabel = "$versionName ($versionCode)",
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // 退出「开发人员选项」时终止 toast 测试播放（停止后续投递），
        // 但 stop() 不清除已显示的 toast —— 它们按各自时长自然消失。
        ToastTestPlayer.stop()
    }

    companion object {
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, DeveloperOptionsActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

@Composable
private fun DeveloperOptionsPage(
    config: ConfigStore,
    versionLabel: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    // 「导出转场动画配置」：SAF 让使用者选保存位置，拿到 Uri 后写入完整 JSON 快照。
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = TransitionAnimExport.build(config, XposedRepo.getInstance(context), context.packageName)
                .toString(2) // 缩进 2 空格，方便人/AI 直接阅读、编辑成模板
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("openOutputStream returned null")
            M3eToast.show(context.getString(R.string.dev_export_anim_ok))
        }.onFailure { e ->
            M3eToast.show(context.getString(R.string.dev_export_anim_fail, e.message ?: "unknown"))
        }
    }

    // 「导入转场动画配置」：SAF 让使用者选 JSON 文件，读入全文后按 type/schema 校验并写回 committed。
    //   与导出对称：数值走 XposedRepo.setInt 直写 committed + 推远程 + 广播热重载，hook 实时生效。
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } ?: error("openInputStream returned null")
            val result = TransitionAnimImport.parseAndApply(text, XposedRepo.getInstance(context), config)
            M3eToast.show(
                context.getString(R.string.dev_import_anim_ok, result.applied)
            )
        }.onFailure { e ->
            val msg = if (e is TransitionAnimImport.InvalidConfigException) e.message
            else "${e.message ?: e.javaClass.simpleName}"
            M3eToast.show(context.getString(R.string.dev_import_anim_fail, msg))
        }
    }

    // ── 实时监测：当前时间 + 各 Hook 进程状态。仅本 Composable 在组合中（页面可见）时轮询，
    //    离开页面 LaunchedEffect 自动取消，不后台常驻耗电。
    // ★ 数据源改为 XposedRepo.probeScopeStates()（框架 runningTargets + 版本戳权威判定），
    //   不再读已废弃的文件心跳通道 —— 那正是之前「一直检测不到」的根因。
    val repo = remember { XposedRepo.getInstance(context) }
    val pageScope = rememberCoroutineScope()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scopeStates by remember { mutableStateOf<Map<String, XposedRepo.ScopeState>>(emptyMap()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            scopeStates = withContext(Dispatchers.IO) { repo.probeScopeStates() }
            delay(1000L)
        }
    }

    // ★ 长按某个作用域卡片 → 弹出二次确认 dialog → 确认后 root 重启该作用域进程。
    //   复用主页状态卡同一套 HookRepairConfirmDialog 与 SystemUiRestarter：
    //   system_server 走整机重启（dialog 内已有红色警告），其余进程 pkill 后由系统自动拉起。
    var restartScope by remember { mutableStateOf<ScopeTarget?>(null) }
    fun performRestart(scope: ScopeTarget) {
        restartScope = null
        if (!SystemUiRestarter.isRootAvailable()) {
            M3eToast.show(context.getString(R.string.pending_no_root), long = true)
            return
        }
        val ok = if (scope == ScopeTarget.SYSTEM_SERVER) {
            SystemUiRestarter.rebootSystem()
        } else {
            SystemUiRestarter.restartProcess(scope.processName)
        }
        M3eToast.show(
            context.getString(if (ok) R.string.hook_repair_restart_done else R.string.hook_repair_restart_failed),
            long = true,
        )
        // 进程被杀后系统自动拉起 + 重新注入 Hook 需要时间，延迟再探测一次刷新状态卡。
        if (scope != ScopeTarget.SYSTEM_SERVER && ok) {
            pageScope.launch {
                delay(3500L)
                scopeStates = withContext(Dispatchers.IO) { repo.probeScopeStates() }
            }
        }
    }

    // 播放中显示私有停止 FAB（×），点击终止；新增特殊入口播放文本，全部为中文硬编码常量，禁止翻译。
    val playing by ToastTestPlayer.playing
    NevisPage(
        title = stringResource(R.string.entry_developer_options),
        isBackAvailable = true,
        onBackClick = onBack,
        bottomSpacer = 0.dp,
        stopFab = StopFabSpec(visible = playing, onClick = { ToastTestPlayer.stop() }),
    ) {
        SplicedColumnGroup(title = stringResource(R.string.group_dev_build_info)) {
            entry("dev_version") {
                InfoRow(text = stringResource(R.string.dev_version_name) + ": " + versionLabel)
            }
            entry("dev_current_time") {
                InfoRow(
                    text = stringResource(R.string.dev_current_time) + ": " + formatFull(nowMs)
                )
            }
        }

        SplicedColumnGroup(title = stringResource(R.string.dev_hook_status)) {
            entry("dev_hook_status_hint") {
                InfoRow(text = stringResource(R.string.dev_hook_status_hint))
            }
            for (scope in ScopeTarget.entries) {
                entry("dev_hook_${scope.scopeKey}") {
                    val state = scopeStates[scope.scopeKey]
                    // alive 由框架权威判定直接给出；时间戳 = 最近一次确认存活的时刻。
                    val description = when {
                        state == null -> stringResource(R.string.dev_scope_no_heartbeat)
                        state.alive && state.lastSeenAt != null ->
                            stringResource(R.string.dev_scope_alive, formatClock(state.lastSeenAt))
                        !state.alive && state.lastSeenAt != null ->
                            stringResource(R.string.dev_scope_dead, formatClock(state.lastSeenAt))
                        else -> stringResource(R.string.dev_scope_no_heartbeat)
                    }
                    OptionWidget(
                        title = stringResource(scope.displayRes),
                        description = description,
                        showArrow = false,
                        iconRes = scope.iconRes,
                        onClick = { },
                        onLongClick = { restartScope = scope },
                        isError = state?.alive == false,
                    )
                }
            }
        }

        SplicedColumnGroup(title = stringResource(R.string.group_dev_debug)) {
            // 「导出转场动画配置」：把 5 种动画的 overall + fine 完整快照写成 .json（SAF 选保存位置）。
            //   文件带 type/schema/app 版本信息与逐键说明，可直接编辑成模板，供未来导入功能读取。
            entry("dev_export_anim_config") {
                OptionWidget(
                    title = stringResource(R.string.dev_export_anim_config),
                    description = stringResource(R.string.dev_export_anim_config_desc),
                    iconRes = R.drawable.code,
                    showArrow = false,
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                        exportLauncher.launch("nevis_anim_config_${BuildConfig.VERSION_NAME}_${stamp}.json")
                    },
                )
            }
            // 「导入转场动画配置」：从 JSON（导出文件或使用者编辑的模板）恢复五种动画参数与精细曲线。
            //   导入即生效（直写 committed + 广播热重载），不动总开关。
            entry("dev_import_anim_config") {
                OptionWidget(
                    title = stringResource(R.string.dev_import_anim_config),
                    description = stringResource(R.string.dev_import_anim_config_desc),
                    iconRes = R.drawable.refresh,
                    showArrow = false,
                    onClick = { importLauncher.launch("*/*") },
                )
            }
            // 「M3E Toast 测试」：标题/文案全部中文硬编码（特殊文案，禁止翻译）。
            //   播放 1~22 行；短时间连点超过 3 次触发彩蛋播 28~56 行（不可被测试按钮打断）。
            entry("dev_m3e_toast_test") {
                OptionWidget(
                    title = "M3E Toast测试",
                    description = "点击播放测试文本",
                    iconRes = R.drawable.notifications,
                    showArrow = false,
                    onClick = { ToastTestPlayer.onTestClick() },
                )
            }
            // 撤销「需要重启作用域」标记：等价于原主页状态卡「忽略本次未响应」长按。
            entry("dev_clear_restart_flag") {
                OptionWidget(
                    title = stringResource(R.string.dev_clear_restart_flag),
                    description = stringResource(R.string.dev_clear_restart_flag_desc),
                    showArrow = false,
                    onClick = {
                        DevDiagRuntime.unresponsiveDismissed.value = true
                        M3eToast.show(context.getString(R.string.hook_unresponsive_cleared))
                    },
                )
            }
            // 撤销版本检测「不再提示」标记：等价于原 onyxui_version 长按清除。
            entry("dev_clear_suppress_flag") {
                OptionWidget(
                    title = stringResource(R.string.dev_clear_suppress_flag),
                    description = stringResource(R.string.dev_clear_suppress_flag_desc),
                    showArrow = false,
                    onClick = {
                        DevDiagRuntime.clearOnyxSuppress(context)
                        M3eToast.show(context.getString(R.string.dev_flags_cleared))
                    },
                )
            }
        }

        // ★ 长按作用域卡片后的二次确认 dialog（复用主页状态卡同款）。
        restartScope?.let { scope ->
            HookRepairConfirmDialog(
                scopes = listOf(scope),
                onConfirm = { performRestart(scope) },
                onDismiss = { restartScope = null },
            )
        }
    }
}

/** 构建信息 / 时间戳的纯文本行（沿用原 dev_version 的 Surface 外观）。 */
@Composable
private fun InfoRow(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

private fun formatFull(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ts))

private fun formatClock(ts: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ts))

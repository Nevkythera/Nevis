package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.M3eToast
import com.Nevkythera.OnyxUIEnhance.Nevis.util.SystemUiRestarter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 整机重启的执行器（带 busy 防抖 + M3E overlay 通知反馈）。
 *
 * 从 MainScreen 的 `runRestart` 抽出来，让主界面与四个作用域二级页共用同一条
 * 重启逻辑，避免重复写 su 下发 / 线程切换 / 结果提示。
 *
 * ★ 248：**确认后先把改动生效，再重启系统**。
 *
 * 重启菜单有三项：「热重载作用域」「重启作用域」会打开 `PendingScopesActivity`，
 * 由它调用 `PendingStore.commitAll` 提交 pending；但第三项「重启系统」走的是本
 * 执行器，以前直接 `rebootSystem()`，**pending 区从来没被提交** —— 使用者拨完开关
 * 点「重启系统」，改动永远停在 pending，重启后 Hook 读到的还是旧值，表现为
 * 「改动不生效」。（这也是 246 的动画被误判成「完全不生效」的真正原因。）
 *
 * 现在顺序固定为：
 *  1. `PendingStore.commitAll` —— pending 合并进 committed，并向各作用域定向广播；
 *  2. `commitAll` 内部同步落盘 —— 避免 `reboot` 打断 `apply()` 的异步写盘；
 *  3. `SystemUiRestarter.rebootSystem` —— 最后才真正重启。
 *
 * 返回 `() -> Unit`：每次点确认按钮就调用一次。busy 用 remembered 的 State 持有，
 * 闭包捕获的是 State 对象本身（而非瞬时值），因此跨重组仍然有效。
 */
@Composable
fun rememberRebootRunner(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = remember { mutableStateOf(false) }

    val runner = lam@{
        if (busy.value) return@lam
        busy.value = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val repo = XposedRepo.getInstance(context)
                // ① 先生效改动：pending → committed + 远程偏好 + 定向广播 + 同步落盘。
                //    没有 pending 时本调用是 no-op，纯重启行为不受影响。
                PendingStore.commitAll(repo)
                // ② 再重启系统。
                SystemUiRestarter.rebootSystem()
            }
            M3eToast.show(
                if (ok) context.getString(R.string.reboot_done)
                else context.getString(R.string.restart_failed)
            )
            busy.value = false
        }
    }
    return runner
}

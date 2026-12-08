package com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 对话框外壳 —— 负责两件所有对话框都绕不开的事。
 *
 * ## ① 透传 density 与主题
 *
 * `Dialog` 走的是**独立 window + 独立 composition**（`ComposeView.setContent` 会另起
 * 一棵 composition 树），外部 Compose 的 [LocalDensity] 与 [MaterialTheme]
 * **都不会自动继承**。不处理的话有三个可见后果，而且都很难一眼看出原因：
 *
 *  1. **「显示大小」对对话框无效** —— 显示大小就是覆写 `LocalDensity` 实现的，
 *     对话框会永远按系统默认 density 渲染，与页面其它部分字号不一致；
 *  2. **深浅色 / AMOLED 失效** —— `MaterialTheme.colorScheme` 退回默认配色；
 *  3. **莫奈取色失效** —— 同上，取色结果也挂在 colorScheme 上。
 *
 * ## ② ★ 尺寸自适应（手表必需）
 *
 * 平台默认的 `Dialog` 宽度跟随系统最小宽度（手机上是 320dp 左右的一档），
 * 而且**完全不限制高度** —— 在 410×502 这类小屏上，内容一多就直接顶出屏幕，
 * 底部按钮被切掉、也没法滚动到。
 *
 * 所以这里：
 *   - `usePlatformDefaultWidth = false` —— 宽度改由内容自己决定（不再是平台那一档）；
 *   - 外层 `Box(fillMaxSize + padding)` —— 留出可点的「外部区域」（Compose 的
 *     Dialog 靠它判定点击外部关闭），同时把内容居中；
 *   - 高度上限 = `screenHeightDp × [MAX_HEIGHT_RATIO]`，由内容自己在该上限内
 *     滚动（各对话框内部用 `weight(1f, fill = false)` 让列表吃掉剩余空间）。
 *
 * 注意 [LocalConfiguration] 读的是**系统**配置（dp），不受本应用"显示大小"影响
 * —— 这正是我们要的：限制的是**物理屏幕**能放下的高度。
 */
@Composable
fun NevisDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides density) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = typography,
                shapes = shapes,
            ) {
                val screenHeightDp = LocalConfiguration.current.screenHeightDp
                // 上限 86%：上下各留约 7% 的空白，保证"点击外部关闭"有可点区域，
                // 也让对话框看起来是浮在页面之上而不是糊满屏。
                val maxHeight = (screenHeightDp * MAX_HEIGHT_RATIO).dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxHeight),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

/** 对话框高度上限占屏幕高度的比例。 */
private const val MAX_HEIGHT_RATIO = 0.86f

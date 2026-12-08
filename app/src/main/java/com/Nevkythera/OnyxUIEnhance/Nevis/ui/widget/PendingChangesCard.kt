package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.R
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingChange
import com.Nevkythera.OnyxUIEnhance.Nevis.data.PendingStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat

/**
 * 「具体改动」折叠卡片 —— 重启菜单与 `PendingScopesActivity` 共用。
 *
 * - **默认折叠**，只占一行；点按头部才展开，再点收起（[AnimatedVisibility] 做展开 / 收起）。
 * - 头部是一整块**带背景的按钮**（[Surface] + secondaryContainer 底色），不是纯文字按钮；
 *   右侧只留旋转箭头，不再显示「展开 / 收起」文字。
 * - 展开后逐条列出 pending 区里的改动：**配置名称 + 改动前→改动后**（如 关闭→开启、
 *   75px→150px），让使用者确认前后差异。
 * - 数据自给自足：内部读 [PendingStore.tick]，拨动开关后清单会立刻刷新，
 *   名称来自 [NevisConfig.CONFIG_LABELS]，漏登记的键兜底显示键名，不会整项消失。
 */
@Composable
fun PendingChangesCard(
    modifier: Modifier = Modifier,
    /** 点击某条展开的具体改动时的回调（参数为配置键）；为空则整行不可点。 */
    onChangeClick: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val tick = PendingStore.tick.value
    val changes = remember(tick) {
        PendingStore.changes(XposedRepo.getInstance(context))
    }
    if (changes.isEmpty()) return

    // 默认折叠：只有使用者点击才展开 / 缩回。
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "pending_changes_arrow"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            // 头部按钮：整块带背景，点按切换展开 / 收起。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { expanded = !expanded }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = changes.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pending_changes_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = stringResource(R.string.pending_changes_count, changes.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    painter = painterResourceCompat(R.drawable.arrow_forward_ios),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(arrowRotation),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    changes.forEachIndexed { index, change ->
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                                    .height(1.dp)
                                    .background(
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                            .copy(alpha = 0.12f)
                                    )
                            )
                        }
                        val rowClickable = onChangeClick != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (rowClickable) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { onChangeClick?.invoke(change.key) }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 4.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = change.labelRes?.let { stringResource(it) } ?: change.key,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatChangePair(change.key, change.oldValue, change.value),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            // 可点跳转：右侧加一个轻量箭头提示「点了能过去」。
                            if (rowClickable) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    painter = painterResourceCompat(R.drawable.arrow_forward_ios),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        .copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 「跟随系统」类配置键：新语义哨兵统一为 -1（旧版为 0）。这些键在「具体改动」
 * 清单里 raw 即真实值，-1 显示「跟随系统」。
 */
private val FOLLOW_MINUS_ONE_KEYS = setOf(
    NevisConfig.KEY_LAUNCHER_APP_BLUR,
    NevisConfig.KEY_LAUNCHER_BLUR_RADIUS,
    NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY,
)

@Composable
private fun renderValue(key: String, value: Any): String = when (value) {
    is Boolean -> stringResource(
        if (value) R.string.change_value_on else R.string.change_value_off
    )
    is Float -> if (value % 1f == 0f) value.toInt().toString() else value.toString()
    is Int -> renderNum(key, value)
    is Long -> renderNum(key, value.toInt())
    // ★ 划卡白名单是 \n 分隔的包名串，整串铺出来会撑破「改动前→后」这一行，
    //   改成显示已勾选的应用数量（改动前 0 个 → 改动后 N 个）。
    is String -> if (key == NevisConfig.KEY_LAUNCHER_SWIPE_KILL_PACKAGES) {
        val n = value.split('\n').count { it.trim().isNotEmpty() }
        stringResource(R.string.change_value_app_count, n)
    } else value
    else -> stringResource(R.string.change_unknown)
}

@Composable
private fun renderNum(key: String, n: Int): String = when {
    key !in FOLLOW_MINUS_ONE_KEYS -> n.toString()
    // 所有特殊滑块最左端（-1）统一显示「跟随系统」，再按各自单位展示绝对值：
    // 锁屏遮罩 = %，模糊类 = px。（241：状态栏高度 / 控件倍率两个滑块已删除）
    n < 0 -> stringResource(R.string.follow_system)
    key == NevisConfig.KEY_LOCKSCREEN_SCRIM_OPACITY -> "$n%"
    else -> "${n}px"
}

/** 改动前 → 改动后，例如 关闭→开启 / 75px→150px。 */
@Composable
private fun formatChangePair(key: String, old: Any, new: Any): String =
    "${renderValue(key, old)} → ${renderValue(key, new)}"

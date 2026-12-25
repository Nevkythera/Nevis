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
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.util.painterResourceCompat
import io.github.suqi8.coui.kmp.basic.Badge
import io.github.suqi8.coui.kmp.basic.BadgeDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 「具体改动」折叠卡片 —— 重启菜单与 `PendingScopesActivity` 共用。
 *
 * - **默认折叠**，只占一行；点按头部才展开，再点收起（[AnimatedVisibility] 做展开 / 收起）。
 * - 头部是一整块**带背景的按钮**（M3E：Surface + secondaryContainer；COUI：官方 [Card]，
 *   自带 ColorOS 17 按压反馈），不是纯文字按钮；右侧只留旋转箭头，不再显示「展开 / 收起」文字。
 * - 展开后逐条列出 pending 区里的改动：**配置名称 + 改动前→改动后**（如 关闭→开启、
 *   75px→150px），以便对比前后差异。
 * - 数据自给自足：内部读 [PendingStore.tick]，拨动开关后清单会立刻刷新，
 *   名称来自 [NevisConfig.CONFIG_LABELS]，漏登记的键兜底显示键名，不会整项消失。
 *
 * ## 双主题
 * - M3E：Surface / Text / Icon / MaterialTheme 角色色（原实现）。
 * - COUI：官方 [Card]（按压反馈）+ [CouiText]（`COUITheme.textStyles`）+ [CouiIcon]
 *   + [HorizontalDivider] + [Badge] 数字胶囊 + `COUITheme.colorScheme` 语义色，
 *   不使用任何 Material3 控件 / 角色色。
 */
@Composable
fun PendingChangesCard(
    modifier: Modifier = Modifier,
    /** 点击某条展开的具体改动时的回调（参数为配置键）；为空则整行不可点。 */
    onChangeClick: ((String) -> Unit)? = null,
) {
    // ★ 左右间距必须对齐同页的标准卡片组（SplicedColumnGroup）：
    //   COUI 标准卡片左右 16dp（Card + CardListGroup / HighlightSwitchCard 同款），
    //   M3E 标准卡片左右 8dp（SegmentedColumn contentPadding）。此前调用处固定 8dp，
    //   COUI 下这张自定义卡片比标准卡片宽出一截（缩进更少）。把间距内置到组件，
    //   按主题选值，调用处只管纵向间距即可，永远与标准卡片左右对齐。
    val isCoui = LocalAppUiStyle.current == AppUiStyle.COUI
    val alignedModifier = modifier.padding(
        horizontal = if (isCoui) 16.dp else 8.dp,
    )
    if (isCoui) {
        PendingChangesCardCoui(modifier = alignedModifier, onChangeClick = onChangeClick)
    } else {
        PendingChangesCardM3e(modifier = alignedModifier, onChangeClick = onChangeClick)
    }
}

/** COUI 17 版「具体改动」折叠卡片：全部使用 COUI 官方控件与色板。 */
@Composable
private fun PendingChangesCardCoui(
    modifier: Modifier,
    onChangeClick: ((String) -> Unit)?,
) {
    val context = LocalContext.current
    val tick = PendingStore.tick.value
    val changes = remember(tick) {
        PendingStore.changes(XposedRepo.getInstance(context))
    }
    if (changes.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "pending_changes_arrow",
    )
    val cs = COUITheme.colorScheme
    val ts = COUITheme.textStyles

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(
            color = cs.containerThemeHalftone,
            contentColor = cs.labelPrimary,
        ),
        onClick = { expanded = !expanded },
        insideMargin = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 12.dp, vertical = 10.dp
        ),
    ) {
        // 头部：数字徽标 + 标题 / 数量 + 旋转箭头。整行点按由 Card 的 onClick 承担（官方按压反馈）。
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Badge(
                count = changes.size,
                colors = BadgeDefaults.badgeColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary,
                    strokeColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                CouiText(
                    text = stringResource(R.string.pending_changes_title),
                    style = ts.headlineXS,
                    color = cs.labelPrimary,
                )
                CouiText(
                    text = stringResource(R.string.pending_changes_count, changes.size),
                    style = ts.bodyS,
                    color = cs.labelSecondary,
                )
            }
            Spacer(Modifier.width(4.dp))
            CouiIcon(
                painter = painterResourceCompat(R.drawable.arrow_forward_ios),
                contentDescription = null,
                tint = cs.labelTertiary,
                modifier = Modifier.size(18.dp).rotate(arrowRotation),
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
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            color = cs.divider,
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
                                    ) { onChangeClick.invoke(change.key) }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 4.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(6.dp).clip(CircleShape).background(cs.primary),
                        )
                        Spacer(Modifier.width(10.dp))
                        CouiText(
                            text = change.labelRes?.let { stringResource(it) } ?: change.key,
                            style = ts.bodyM,
                            color = cs.labelPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        CouiText(
                            text = formatChangePair(change.key, change.oldValue, change.value),
                            style = ts.bodyXL,
                            color = cs.primary,
                        )
                        if (rowClickable) {
                            Spacer(Modifier.width(8.dp))
                            CouiIcon(
                                painter = painterResourceCompat(R.drawable.arrow_forward_ios),
                                contentDescription = null,
                                tint = cs.labelTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** M3E 版「具体改动」折叠卡片（原实现，保持不变）。 */
@Composable
private fun PendingChangesCardM3e(
    modifier: Modifier,
    onChangeClick: ((String) -> Unit)?,
) {
    val context = LocalContext.current
    val tick = PendingStore.tick.value
    val changes = remember(tick) {
        PendingStore.changes(XposedRepo.getInstance(context))
    }
    if (changes.isEmpty()) return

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
                                        ) { onChangeClick.invoke(change.key) }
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

package com.Nevkythera.OnyxUIEnhance.Nevis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Nevkythera.OnyxUIEnhance.Nevis.data.ConfigStore
import com.Nevkythera.OnyxUIEnhance.Nevis.data.XposedRepo
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.dialog.NevisDialog
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.m3e.component.LocalSegmentedItemShape
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.NevisScaffold
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.NevisPage
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget.OptionWidget
import com.Nevkythera.OnyxUIEnhance.Nevis.util.LocaleManager
import java.util.Locale

/*
 * ============================================================================
 * 作者彩蛋（Easter Egg）Activity —— 实现规则（★ 非使用者需要禁止在优化代码时删除 ★）
 * ----------------------------------------------------------------------------
 * 1. 触发方式：在「关于」页连续点击【模块作者】卡片 5 次，打开本 Activity。
 *    连续点击指两次点击间隔不超过 1500 毫秒，超时则计数清零重数（逻辑在 MainScreen）。
 * 2. 内容来源：从应用 assets 目录下的 `easteregg/` 文件夹读取多个 .txt / .json 文件。
 *    每个文件 = 一张卡片 + 其对话内容。
 * 3. 文件命名约定：`[顺序数字]_[卡片标题].txt`
 *    - 文件名前面（下划线之前）的数字用于决定卡片的布局/排列顺序，数字越小越靠前；
 *    - 下划线之后的文字就是**列表卡片上显示的名称**（rules.md：「而文件名则是卡片名称」）。
 *    - 例：`12_作者的话.txt` → 排在第 12 个（数字仅排序用，不显示），卡片显示「作者的话」。
 * 4. 卡片展示：读取后按数字升序排序，以卡片列表形式展示。
 * 5. 标题与正文解析（★ rules.md 规则）：
 *    - **列表卡片标题 = 文件名**（去掉数字前缀与扩展名，见规则 3），与 txt 内容无关；
 *    - 每个文件的**第一行**形如 `*标题*`（两个星号包裹），这是该卡片「对话内容详情页」
 *      的**大标题栏**内容（rules.md：「这是 activity 的大标题栏的内容」）；
 *    - 正文文本**忽略第一行**（首行与紧随其后的空行均不算正文）；
 *    - 若首行不是 `*...*` 格式，详情页大标题栏退而用文件名标题。
 *    - ★ 卡片名与详情大标题栏是**两个独立字段**（[EggCard.cardTitle] / [EggCard.detailTitle]），
 *      不可混用：此前误把首行当作卡片名，使用者已明确要求改为跟随文件名。
 * 6. 点击卡片打开对话内容：点击某张卡片，以 Activity 形式展示该 txt 的正文内容。
 *    ★ 多个卡片共用同一个 Activity（EasterEggActivity）：通过 Intent extra `card`
 *      传入文件名（唯一 key）来切换要显示的内容，无需为每张卡片新建 Activity。
 *      - `card` extra 为空 → 展示卡片列表；
 *      - `card` extra 非空 → 展示该卡片的对话内容，并提供返回到列表的方式
 *        （系统返回键 / 顶栏返回箭头 finish()）。
 * 7. 语言规则（★ 使用者明确要求）：本界面**仅中文、不可翻译**。
 *    - 大标题栏固定显示「碎碎念」；卡片标题、正文全部取自 assets 原始中文文本，
 *      不进入任何 strings 资源、不做国际化；
 *    - attachBaseContext 强制 zh-CN，即使使用者在「设置」里选了英文，本界面仍为中文；
 *    - ★ 说明对话框**只在「主列表页」弹**：本界面用同一 Activity 复用，`card` extra
 *      为空 = 主列表、「点击卡片进入的分支详情页」（`card` 非空）**不弹**，避免每进
 *      一层详情就重复弹出（规则 6）。
 *    - ★ 判定范围收紧为「非中文语言」才弹：简体中文、繁体中文（zh-Hant / TW / HK /
 *      MO）一律**不弹**；只有英文、日文等其它语言才弹。中文原句：「这是一个彩蛋，
 *      但我们很抱歉该界面无法使用其他语言。」对话框按设计要求显示该句的**英文翻译**
 *      （硬编码，不进 strings —— 本界面强制 zh-CN，走资源只会取到中文，非中文使用者看不懂）。
 * 8. rules.md 是规则说明文件，**不是**卡片，加载时按文件名显式排除，不参与展示。
 * 9. 当前 txt / json 内容由使用者通过压缩包提供（如「碎碎念.zip」）。代码只需保证
 *    按上述规则读取、排序、展示；新增/修改内容只需替换 assets/easteregg/ 下的文件，无需改代码。
 * 10. 本注释与规则为彩蛋业务逻辑契约，非性能/样式代码，禁止在「优化代码」时删除。
 * ============================================================================
 */

/** 大标题栏固定文案（仅中文，不可翻译）。 */
private const val EGG_PAGE_TITLE = "碎碎念"

/** 列表为空时的占位文案（仅中文，不可翻译）。 */
private const val EGG_EMPTY_HINT = "暂无碎碎念\n把 txt / json 放进 assets/easteregg/ 后可用"

/** 文件名（去扩展名后）前缀数字正则：`12_作者的话` / `12 作者的话`。 */
private val EGG_ORDER_PATTERN = Regex("""^(\d+)[_ ]?(.*)$""")

/** 正文首行标题正则：`*作者的话*`。 */
private val EGG_TITLE_LINE = Regex("""^\*(.+?)\*$""")

/** 允许作为卡片的资源扩展名（小写）。 */
private val EGG_ACCEPTED_EXT = setOf("txt", "json")

/** 不参与卡片加载的文件名（规则说明文件等）。 */
private val EGG_EXCLUDED_FILES = setOf("rules.md", "rules", "readme.md")

/**
 * 进入彩蛋界面时是否需要弹「仅简体中文」说明（规则 7）。
 *
 * ★ 设计要求：弹窗**只在主列表页**（`card` extra 为空）出现，分支详情页（[EasterEggActivity]
 *   复用同一 Activity、`card` 非空）不弹；且判定范围收紧为「非中文语言」才弹 —— 简体中文、
 *   繁体中文（zh-Hant / TW / HK / MO）一律不弹，英文、日文等其它语言才弹。判定顺序：
 *   ① 应用内显式选的语言（[LocaleManager.resolveTag] 读持久化偏好，最可靠）；
 *   ② 「跟随系统」时按系统**首选**语言判定。
 */
private fun resolveUserNeedsNotice(ctx: Context, config: Configuration): Boolean {
    val tag = runCatching { LocaleManager.resolveTag(ctx) }.getOrDefault("")
    if (tag.isNotBlank()) return !isChinese(Locale.forLanguageTag(tag))
    val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        config.locales[0]
    } else {
        @Suppress("DEPRECATION") config.locale
    }
    return !isChinese(primary)
}

/** 中文（含简体 zh-Hans 与繁体 zh-Hant / TW / HK / MO）：返回 true 时**不**弹说明。 */
private fun isChinese(l: Locale?): Boolean {
    if (l == null) return false
    return l.language.equals("zh", ignoreCase = true)
}

/**
 * 单张卡片：
 * - [key] 文件名，作唯一 key（Intent extra 用）；
 * - [order] 文件名数字前缀，决定排列顺序；
 * - [cardTitle] **列表卡片**上显示的名称 = 文件名（rules.md 规则 3）；
 * - [detailTitle] **详情页大标题栏**文案 = 正文首行 `*标题*`（rules.md 规则 5）；
 * - [content] 详情页正文（已忽略首行）。
 */
private data class EggCard(
    val key: String,
    val order: Int,
    val cardTitle: String,
    val detailTitle: String,
    val content: String,
)

class EasterEggActivity : ComponentActivity() {

    /**
     * 使用者**实际使用**的语言是否为「非中文」（在 [attachBaseContext] 强制中文之前记录）。
     * 仅用于：非中文语言 + 主列表页时弹一次说明对话框（见规则 7）。
     * 本界面的卡片标题/正文仍强制中文（规则 7），不受此标志影响。
     */
    private var userNeedsLanguageNotice = false

    override fun attachBaseContext(newBase: Context) {
        // ★ 规则 7：本界面强制中文，不随系统/应用语言切换。
        val locale = Locale.forLanguageTag("zh-CN")
        // ★ 在覆盖语言之前，先记录使用者实际语言（用于判断是否弹提示）。
        //   判定为「非中文」才弹：简体中文、繁体中文（zh-Hant/TW/HK/MO）都不弹；
        //   且弹窗只在主列表页出现（见 [onCreate] 中 selectedCard 是否为空的判定）。
        val baseConfig = newBase.resources.configuration
        userNeedsLanguageNotice = resolveUserNeedsNotice(newBase, baseConfig)

        Locale.setDefault(locale)
        val config = Configuration(baseConfig)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(locale))
        } else {
            @Suppress("DEPRECATION")
            config.locale = locale
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val config = ConfigStore(XposedRepo.getInstance(this))

        // ★ 规则 7：弹窗仅在「主列表页」显示；点击卡片进入的分支详情页
        //   （selectedCard 非空）不弹，避免详情页重复弹出。且只有非中文语言才弹
        //   （见 [resolveUserNeedsNotice] / [isChinese]）。
        val selectedCard = intent.getStringExtra(EXTRA_CARD)
        val showNotice = userNeedsLanguageNotice && selectedCard == null

        setContent {
            NevisScaffold(config = config) {
                EasterEggScreen(
                    context = this,
                    // ★ 规则 6：用同一 Activity + `card` extra 复用。
                    selectedCard = selectedCard,
                    // ★ 规则 7：非中文语言 + 主列表页时，弹一次说明对话框。
                    userNeedsLanguageNotice = showNotice,
                    onCardClick = { key ->
                        // 点击卡片 → 以同一 Activity 形式打开对话内容（仅切换 extra）。
                        startActivity(
                            Intent(this@EasterEggActivity, EasterEggActivity::class.java)
                                .putExtra(EXTRA_CARD, key)
                        )
                    },
                    onBack = { finish() }
                )
            }
        }
    }

    companion object {
        /** 选中卡片的 key（= assets/easteregg 下的文件名）。空 = 卡片列表。 */
        const val EXTRA_CARD = "card"

        /** 从「关于」页作者彩蛋触发时调用。 */
        fun start(context: Context) {
            val needsNewTask = (context as? Activity) == null
            context.startActivity(
                Intent(context, EasterEggActivity::class.java).apply {
                    if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

/**
 * 彩蛋界面：根据 [selectedCard] 在「卡片列表」与「对话内容详情」两种形态间切换。
 * 两种形态都复用同一个 [EasterEggActivity]（见 [EasterEggActivity]）。
 */
@Composable
private fun EasterEggScreen(
    context: Context,
    selectedCard: String?,
    /** 使用者实际语言是否为「非中文」：为 true 且处于主列表页时弹一次说明对话框（本界面内容仍强制中文，见规则 7）。 */
    userNeedsLanguageNotice: Boolean,
    onCardClick: (String) -> Unit,
    onBack: () -> Unit,
) {
    // ★ 规则 7 配套：不是简体中文就弹说明。提示是给非简中使用者看的，
    //   故按设计要求显示中文原句的英文翻译（硬编码、不进 strings，避免被 zh-CN 覆盖）。
    var showLanguageNotice by remember { mutableStateOf(userNeedsLanguageNotice) }
    if (showLanguageNotice) {
        NevisDialog(onDismissRequest = { showLanguageNotice = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Text(
                        text = "Notice",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        // 中文原句（项目约定，规则 7）：
                        // 「这是一个彩蛋，但我们很抱歉该界面无法使用其他语言。」
                        // 按设计要求翻译后显示 —— 界面强制 zh-CN，提示必须能被非简中使用者读懂。
                        text = "This is an Easter egg, but we're sorry that this page " +
                            "isn't available in other languages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showLanguageNotice = false }) {
                            Text("OK")
                        }
                    }
                }
            }
        }
    }

    // ★ 规则 2/3/4/9：读取 assets/easteregg/ 下全部卡片，按文件名数字前缀升序排序。
    val cards = remember { loadEggCards(context) }

    if (selectedCard == null) {
        // ── 卡片列表形态 ──
        NevisPage(
            title = EGG_PAGE_TITLE, // 规则 7：固定「碎碎念」，仅中文
            bottomSpacer = 0.dp,
        ) {
            if (cards.isEmpty()) {
                // 尚未放入内容：给出友好占位（后续把压缩包内容放进 assets/easteregg/ 即可）。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = EGG_EMPTY_HINT,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // ★ 圆角优化：给卡片统一 16dp 圆角（默认 LocalSegmentedItemShape 为 0dp 方角）。
                CompositionLocalProvider(LocalSegmentedItemShape provides RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                    ) {
                        cards.forEach { card ->
                            OptionWidget(
                                // ★ 规则 3/5：列表卡片名 = 文件名（去掉数字前缀与扩展名），
                                //   绝不能用正文首行 *标题*（那是详情页大标题栏）。
                                title = card.cardTitle,
                                showArrow = true,
                                onClick = { onCardClick(card.key) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    } else {
        // ── 对话内容详情形态（同一 Activity，由 extra 切换）──
        val card = cards.firstOrNull { it.key == selectedCard }
        NevisPage(
            // ★ 规则 5：详情大标题栏 = 正文首行 *标题*（detailTitle），
            //   与列表卡片名（cardTitle = 文件名）是两个独立字段，不可混用。
            title = card?.detailTitle ?: EGG_PAGE_TITLE,
            isBackAvailable = true,
            onBackClick = onBack,
            bottomSpacer = 0.dp,
        ) {
            // ★ 圆角优化：正文包一层 16dp 圆角卡片容器，与列表卡片视觉统一。
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceBright,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = card?.content ?: "",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

/**
 * 从 `assets/easteregg/` 读取全部卡片，按文件名数字前缀升序排序。
 *
 * 规则 3：文件名形如 `12_作者的话.txt` → order=12；无数字前缀的文件 order 置为最大，排到最后。
 * 规则 3/5：列表卡片名（[EggCard.cardTitle]）= 文件名去掉数字前缀与扩展名；
 *          详情大标题栏（[EggCard.detailTitle]）= 正文首行 `*标题*`，二者互不干扰。
 * 规则 8：rules.md 等说明文件显式排除，不计入卡片。
 * 规则 2：仅收 `.txt` / `.json`。读取失败的文件跳过，不影响其余卡片。
 */
private fun loadEggCards(context: Context): List<EggCard> {
    val am = context.assets
    val names = runCatching { am.list("easteregg") }.getOrNull() ?: return emptyList()
    return names
        .filter { it.isNotBlank() && it.lowercase() !in EGG_EXCLUDED_FILES }
        .mapNotNull { name ->
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in EGG_ACCEPTED_EXT) return@mapNotNull null

            val base = name.substringBeforeLast('.', name)
            val orderMatch = EGG_ORDER_PATTERN.matchEntire(base)
            val order = orderMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
            // ★ 规则 3：下划线之后的文字即列表卡片名称（数字仅排序用，不显示）。
            val fileTitle = orderMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() } ?: base

            val raw = runCatching {
                am.open("easteregg/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrDefault("")

            // ★ 规则 5：首行 *标题* 只作详情大标题栏；卡片名恒为文件名。
            val (detailTitle, body) = parseEggText(raw, fileTitle)
            EggCard(
                key = name,
                order = order,
                cardTitle = fileTitle,
                detailTitle = detailTitle,
                content = body,
            )
        }
        .sortedWith(compareBy({ it.order }, { it.cardTitle }))
}

/**
 * 解析单张卡片正文（规则 5）：
 * - 首行若形如 `*标题*`（两个星号包裹）→ 取其中文本作为**详情页大标题栏**；
 * - 首行不是 `*...*` 时，详情页大标题栏退而用 [fileTitle]（来自文件名）；
 * - 正文 = 首行之后的内容，并跳过紧随首行的空行（首行恒不计入正文）；
 * - 返回 `detailTitle to body`；列表卡片名不在此解析，见 [loadEggCards]。
 * 所有内容仅中文、不可翻译（规则 7）。
 */
private fun parseEggText(raw: String, fileTitle: String): Pair<String, String> {
    val lines = raw.replace("\r\n", "\n").split("\n")
    if (lines.isEmpty()) return fileTitle to ""

    val firstLine = lines[0].trim()
    val titleMatch = EGG_TITLE_LINE.matchEntire(firstLine)
    val detailTitle = titleMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        ?: fileTitle

    val body = lines
        .drop(1)                         // 忽略首行
        .dropWhile { it.isBlank() }      // 跳过首行后紧跟的空行
        .joinToString("\n")
        .trimEnd()

    return detailTitle to body
}

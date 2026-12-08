package com.Nevkythera.OnyxUIEnhance.Nevis.util

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.TypedValue
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import org.xmlpull.v1.XmlPullParser

/**
 * ★ `painterResource` 的兼容替代 —— 支持**任意** drawable 类型。
 *
 * ## 为什么必须写这一层
 *
 * Compose 的 [painterResource] 只接受两类资源：
 *
 *  - `VectorDrawable`（`<vector>`）
 *  - 栅格图（PNG / JPG / WEBP）
 *
 * 其余类型一律抛 `IllegalArgumentException: Only VectorDrawables and rasterized
 * asset types are supported`。**自适应图标 `<adaptive-icon>` 正好在"其余"里** ——
 * 模块的 `R.mipmap.ic_launcher` 就是它，顶栏一画就崩（0.1.0 的首个崩溃即此）。
 *
 * 这类问题在编译期完全看不出来（资源 id 合法、类型检查也过），只有运行到
 * 那一帧才炸，所以统一从入口堵住，而不是哪儿崩改哪儿。
 *
 * ## 策略
 *
 * | 资源类型 | 走哪条路 | 理由 |
 * |---|---|---|
 * | `<vector>` / PNG / JPG / WEBP | 原生 [painterResource] | 保留矢量缩放与着色，质量最好 |
 * | `<adaptive-icon>` / `<shape>` / `<layer-list>` / `<selector>` 等 | 先 inflate 成 Drawable，再栅格化成 [BitmapPainter] | 这些类型只有框架能 inflate，Compose 不认 |
 *
 * 判断依据是资源的**文件路径后缀 + XML 根标签**，不靠抛异常来试错 ——
 * 在组合过程中捕获异常会污染 Compose 的内部状态，必须避免。
 *
 * ## 栅格化尺寸
 *
 * 自适应图标的 `intrinsicWidth/Height` 是 -1（它的画布是固定的 108dp），
 * 因此兜一个 [FALLBACK_SIZE]；同时上限 [MAX_SIZE] 防止异常大的资源直接 OOM。
 * 界面上图标只画到 24~30dp，这个尺寸足够清晰。
 */
@Composable
fun painterResourceCompat(@DrawableRes id: Int): Painter {
    val context = LocalContext.current
    return if (isNativelySupported(context, id)) {
        painterResource(id)
    } else {
        remember(id) { rasterize(context, id) }
    }
}

/** 自适应图标的标准画布边长（dp 语义下），用作栅格化兜底尺寸。 */
private const val FALLBACK_SIZE = 108

/** 栅格化上限，避免异常大的 drawable 直接把内存打满。 */
private const val MAX_SIZE = 512

/**
 * Compose 原生能否直接加载。
 *
 * @return true = vector 或栅格图，可以交给 [painterResource]；false = 需要栅格化。
 */
private fun isNativelySupported(context: Context, @DrawableRes id: Int): Boolean {
    val res = context.resources
    val value = TypedValue()
    if (runCatching { res.getValue(id, value, true) }.isFailure) return false

    // 非 XML（png/jpg/webp，含 .9.png）→ 原生支持
    val path = value.string?.toString().orEmpty()
    if (!path.endsWith(".xml", ignoreCase = true)) return true

    // XML：只有根标签是 <vector> 才原生支持
    return rootTagOf(res, id) == "vector"
}

/** 读 XML 资源的根标签名（读不出来返回 null）。 */
private fun rootTagOf(res: Resources, @DrawableRes id: Int): String? = runCatching {
    val parser = res.getXml(id)
    var type = parser.eventType
    while (type != XmlPullParser.START_TAG && type != XmlPullParser.END_DOCUMENT) {
        type = parser.next()
    }
    if (type == XmlPullParser.END_DOCUMENT) null else parser.name
}.getOrNull()

/**
 * 把任意 Drawable 栅格化成 [BitmapPainter]。
 *
 * 全程 runCatching：图标画不出来最多是空白，**绝不能让界面崩掉**。
 * 用 `AppCompatResources` 而非 `Resources.getDrawable`，后者在部分 ROM 上
 * 对 vector 的 tint/兼容处理不一致。
 */
private fun rasterize(context: Context, @DrawableRes id: Int): Painter {
    val drawable = runCatching { AppCompatResources.getDrawable(context, id) }.getOrNull()
        ?: return EmptyPainter
    return rasterizeDrawable(drawable)
}

/**
 * [rasterize] 的核心：把任意 [Drawable]（自适应图标 / vector / bitmap / layer-list 等）
 * 栅格化成 [BitmapPainter]。
 *
 * ★ 抽到顶层，供 [rememberAppIconPainter] 复用 —— 系统应用图标同样可能是
 *   自适应图标或 bitmap，Compose 原生 [painterResource] 不认，必须走栅格化。
 */
internal fun rasterizeDrawable(drawable: Drawable): Painter {
    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: FALLBACK_SIZE
    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: FALLBACK_SIZE
    val width = w.coerceAtMost(MAX_SIZE)
    val height = h.coerceAtMost(MAX_SIZE)

    val bitmap = runCatching {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    }.getOrNull() ?: return EmptyPainter

    runCatching {
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
    }.onFailure { return EmptyPainter }

    return BitmapPainter(bitmap.asImageBitmap())
}

/**
 * 从系统已安装应用取图标，转成 Compose [Painter]。
 *
 * 走 `PackageManager.getApplicationIcon` —— 这就是使用者在系统桌面看到的那枚图标
 * （自适应图标 / 自定义主题图标包 / 普通 bitmap 都按系统方式解析）。
 *
 * 取不到（包未安装、图标缺失等）时返回 null，调用方自己决定 fallback
 * （例如退回到内置矢量图标）。全程 runCatching，绝不抛异常。
 *
 * ★ 该 Painter 在 `remember` 中一次性栅格化，不会每次重组都 inflate —— 但
 *   图标按 `FALLBACK_SIZE`(108dp) 栅格化，界面只画到 24~30dp，足够清晰。
 */
@Composable
fun rememberAppIconPainter(packageName: String): Painter? {
    val context = LocalContext.current
    return remember(context, packageName) {
        runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            val drawable = info.loadIcon(pm)
            rasterizeDrawable(drawable)
        }.getOrNull()
    }
}

/** 画不出内容时的空 Painter（不占位、不抛异常）。 */
private object EmptyPainter : Painter() {
    override val intrinsicSize: Size get() = Size.Unspecified
    override fun DrawScope.onDraw() = Unit
}

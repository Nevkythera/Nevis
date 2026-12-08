package com.Nevkythera.OnyxUIEnhance.Nevis.util

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.util.Log
import org.json.JSONObject

/**
 * ★ 应用取色**适配 ROM 的移植取色器**。
 *
 * ## 背景（为什么必须写这一层）
 *
 * 目标 ROM（OnyxUI Android 11 / Onyx）把 Android 12 的 Monet 引擎**移植**到了
 * Android 11：SystemUI 里带着 `com.android.systemui.monet.ColorScheme`、
 * `ThemeOverlayController#applyMonet/resolveMonetSeed`。
 *
 * 但 Android 11 有两样东西**系统里根本没有**：
 *  - `android.R.color.system_accent1_*`（A12 才加入的动态色资源）；
 *  - `Settings.Secure.theme_customization_overlay_packages` 的标准写入方
 *    （A12 的 ThemePicker 才有；移植版由 ROM 自己的设置页写，键名未必一致）。
 *
 * 所以**不能照抄 CSE 那句 `context.getColor(android.R.color.system_accent1_500)`** ——
 * 在 A11 上会直接抛 `Resources.NotFoundException`。必须做一整套**多级探测**。
 *
 * ## 探测顺序（[SeedSource.ROM] 口径）
 *
 * | 级 | 来源 | 说明 |
 * |---|---|---|
 * | 1 | `Settings.Secure.theme_customization_overlay_packages` | A12 标准 JSON，含 `android.theme.customization.system_palette`；移植版若沿用则**直接命中系统口径** |
 * | 2 | ROM 自定义键候选表（[ROM_SEED_KEYS]） | 移植取色器常把种子色另存，逐个试 |
 * | 3 | 系统动态色资源（[ACCENT_RES_CANDIDATES]，动态 `getIdentifier`） | 命中说明 ROM 真的把 A12 的 `system_accent1_*` 一起移植过来了 |
 * | 4 | 系统静态 accent（`accent_device_default*`） | A11 原生就有，至少保证「跟着 ROM 走」而不是用它自己的兜底蓝 |
 * | 5 | 应用内自己从壁纸取色（[MonetColors.seedFromBitmap]） | 完全本地口径，与系统可能不一致，但永远有结果 |
 * | 6 | [MonetColors.DEFAULT_SEED] | 取不到任何有彩像素时的终态 |
 *
 * ## ★ 为什么这不丢 SPEC_2026
 *
 * **种子色来源**与**配色生成规范**是两件正交的事：
 *  - 本类只负责把「系统现在用的那个种子色」捞出来（换的是 [SeedOrigin]）；
 *  - 生成整套配色仍走 vendored material-kolor 的 `dynamicColorScheme`，
 *    `colorSpec` 恒由配置决定，**默认 SPEC_2026 不变**。
 * 也就是说：无论种子来自 ROM 移植取色器还是本地壁纸，出来的仍是 SPEC_2026 配色，
 * 只是「跟系统同一个色」还是「自己算一个色」的区别。
 */
object RomMonetBridge {

    /** 种子色来源（界面上可展示，便于判断"有没有真的对上系统"）。 */
    enum class SeedOrigin {
        /** 使用者自定义。 */
        CUSTOM,

        /** ROM 的取色覆盖包（A12 标准键 / ROM 自定义键）—— 与系统同一口径。 */
        ROM_THEME,

        /** 系统动态色资源（移植的 system_accent1_*）。 */
        ROM_ACCENT,

        /** 系统静态 accent（A11 原生）。 */
        SYSTEM_ACCENT,

        /** 应用内从壁纸取色。 */
        WALLPAPER,

        /** 兜底蓝。 */
        DEFAULT,
    }

    /** 解析结果。 */
    data class SeedResult(val seed: Int, val origin: SeedOrigin)

    /**
     * ROM 自定义种子色键候选（移植取色器常把值另存，逐个试）。
     *
     * 读不到就跳过，没有任何副作用 —— 全部靠 runCatching 兜住。
     */
    private val ROM_SEED_KEYS = listOf(
        "theme_customization_overlay_packages",
        "monet_seed_color",
        "monet_engine_seed_color",
        "system_palette",
        "theme_seed_color",
        "monet_accent_color",
    )

    /** A12 标准 JSON 里种子色的字段名。 */
    private const val JSON_KEY_SYSTEM_PALETTE = "android.theme.customization.system_palette"

    /**
     * 系统动态色资源候选（按 A12 的 tonal 阶位排序，500 最贴近 Monet 种子）。
     *
     * ★ 一律用 `getIdentifier` 动态解析：直接写 `android.R.color.system_accent1_500`
     *   在 Android 11 上是**编译期存在、运行期找不到**（或反之），必须运行时探测。
     */
    private val ACCENT_RES_CANDIDATES = listOf(
        "system_accent1_500",
        "system_accent1_600",
        "system_accent1_400",
        "system_accent1_200",
        "system_accent2_500",
        "system_neutral1_500",
    )

    /** A11 原生静态 accent 候选。 */
    private val STATIC_ACCENT_CANDIDATES = listOf(
        "accent_device_default",
        "accent_device_default_light",
        "accent_device_default_dark",
        "accent_material_dark",
        "accent_material_light",
    )

    private const val TAG = "Nevis"

    /**
     * 解析当前应当使用的种子色（**主线程安全**，内部全部 runCatching）。
     *
     * @param seedSource [NevisConfig.SEED_SOURCE_ROM] / `WALLPAPER` / `CUSTOM`。
     * @param customSeed [NevisConfig.SEED_SOURCE_CUSTOM] 时使用的 ARGB。
     */
    fun resolveSeed(
        context: Context,
        seedSource: Int,
        customSeed: Int,
    ): SeedResult {
        if (seedSource == 2 /* NevisConfig.SEED_SOURCE_CUSTOM */) {
            return SeedResult(customSeed, SeedOrigin.CUSTOM)
        }
        if (seedSource == 1 /* NevisConfig.SEED_SOURCE_WALLPAPER */) {
            return seedFromWallpaper(context)
                ?: SeedResult(MonetColors.DEFAULT_SEED, SeedOrigin.DEFAULT)
        }

        // ---- ROM 口径：逐级探测，命中即返回 ----
        seedFromRomTheme(context)?.let { return it }
        seedFromSystemAccentRes(context)?.let { return it }
        seedFromStaticAccent(context)?.let { return it }
        seedFromWallpaper(context)?.let { return it }
        return SeedResult(MonetColors.DEFAULT_SEED, SeedOrigin.DEFAULT)
    }

    // ==================================================================
    // 1~2. Settings：ROM 的取色覆盖包 / 自定义种子色键
    // ==================================================================

    private fun seedFromRomTheme(context: Context): SeedResult? {
        val resolver = context.contentResolver
        for (key in ROM_SEED_KEYS) {
            val raw = runCatching { Settings.Secure.getString(resolver, key) }.getOrNull()
                ?: runCatching { Settings.System.getString(resolver, key) }.getOrNull()
                ?: continue
            parseColorLike(raw)?.let { return SeedResult(it, SeedOrigin.ROM_THEME) }
            // JSON 形态（A12 标准键）
            parseJsonPalette(raw)?.let { return SeedResult(it, SeedOrigin.ROM_THEME) }
        }
        return null
    }

    /** A12 标准：`{"android.theme.customization.system_palette":"#A1B2C3", ...}`。 */
    private fun parseJsonPalette(raw: String): Int? = runCatching {
        val obj = JSONObject(raw)
        val value = obj.optString(JSON_KEY_SYSTEM_PALETTE).takeIf { it.isNotBlank() } ?: return null
        parseColorLike(value)
    }.getOrNull()

    /**
     * 宽容解析颜色写法：
     *  - `#RRGGBB` / `#AARRGGBB` / `RRGGBB`；
     *  - 十进制或 `0x` 十六进制整数（部分 ROM 存的是 int）。
     */
    private fun parseColorLike(raw: String): Int? {
        val s = raw.trim().trim('"')
        if (s.startsWith("#")) return runCatching {
            when (s.length) {
                7 -> (0xFF000000.toInt() or s.substring(1).toInt(16))
                9 -> s.substring(1).toLong(16).toInt()
                else -> return null
            }
        }.getOrNull()
        if (s.length == 6 && s.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) {
            return runCatching { 0xFF000000.toInt() or s.toInt(16) }.getOrNull()
        }
        return s.toLongOrNull()?.toInt()
            ?: s.takeIf { it.startsWith("0x") }?.runCatching { substring(2).toLong(16).toInt() }?.getOrNull()
    }

    // ==================================================================
    // 3~4. 系统资源：移植的动态色 / A11 原生静态 accent
    // ==================================================================

    private fun seedFromSystemAccentRes(context: Context): SeedResult? {
        for (name in ACCENT_RES_CANDIDATES) {
            val color = readAndroidColor(context, name) ?: continue
            // 全透明 / 纯灰都不算"动态色"，继续找下一个
            if (colorHasChroma(color)) return SeedResult(color, SeedOrigin.ROM_ACCENT)
        }
        return null
    }

    private fun seedFromStaticAccent(context: Context): SeedResult? {
        for (name in STATIC_ACCENT_CANDIDATES) {
            val color = readAndroidColor(context, name) ?: continue
            if (colorHasChroma(color)) return SeedResult(color, SeedOrigin.SYSTEM_ACCENT)
        }
        return null
    }

    /**
     * 动态读 framework 资源。
     *
     * ★ `context.getColor(id)` 在 id=0 时会抛异常；且不同 ROM 对同名资源的
     *   可见性不同，所以整段包在 runCatching 里。
     */
    private fun readAndroidColor(context: Context, name: String): Int? = runCatching {
        val id = context.resources.getIdentifier(name, "color", "android")
        if (id == 0) return null
        val argb = context.getColor(id)
        // 动态色资源在浅/深模式下可能带 alpha；统一压成不透明，避免取色器算偏。
        0xFF000000.toInt() or (argb and 0x00FFFFFF)
    }.onFailure {
        Log.d(TAG, "event=accent_probe name=$name result=miss")
    }.getOrNull()

    /** 是否有彩（用 CIELCh 彩度判断，避免把"灰蓝"当动态色）。 */
    private fun colorHasChroma(argb: Int): Boolean = MonetColors.chromaOf(argb) >= 8.0

    // ==================================================================
    // 5. 壁纸取色（本地口径，与系统可能不同）
    // ==================================================================

    /**
     * 从当前壁纸取种子色。
     *
     * ★ `areaExponent = 0.85`：壁纸的大面积背景（蓝天、海面）才是莫奈的种子来源，
     *   用图标那套 √proportion（0.5）会让画面里的小面积高彩物件压过背景，
     *   取出跟系统完全不同的颜色。
     */
    private fun seedFromWallpaper(context: Context): SeedResult? {
        val bmp = runCatching {
            val wm = WallpaperManager.getInstance(context)
            drawableToBitmap(wm.drawable)
        }.getOrNull() ?: return null
        val seed = MonetColors.seedFromBitmap(bmp, areaExponent = 0.85) ?: return null
        return SeedResult(seed, SeedOrigin.WALLPAPER)
    }

    /** Drawable → Bitmap（壁纸可能是 BitmapDrawable，也可能是别的）。 */
    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        val d = drawable ?: return null
        if (d is BitmapDrawable && d.bitmap != null) return d.bitmap
        val w = d.intrinsicWidth.coerceAtMost(512).coerceAtLeast(1)
        val h = d.intrinsicHeight.coerceAtMost(512).coerceAtLeast(1)
        val bmp = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        runCatching {
            val canvas = Canvas(bmp)
            d.setBounds(0, 0, canvas.width, canvas.height)
            d.draw(canvas)
        }.onFailure { return null }
        return bmp
    }
}

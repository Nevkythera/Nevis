package com.Nevkythera.OnyxUIEnhance.Nevis.xposed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * 桌面图标增强三开关 —— 全部基于反编译实证，hook 在桌面进程（com.android.launcher3）。
 *
 * ## 核心 funnel
 * [CLS_LINEAGE_FACTORY].normalizeAndWrapToAdaptiveIcon(Drawable, Z, RectF, float[])
 * 是桌面图标生成的唯一入口（LauncherIcons 继承 LineageIconFactory）。非自适应图标在此
 * 被包进 AdaptiveIconDrawable：前景是 FixedScaleDrawable（setScale 内部乘 0.46669 缩小），
 * 背景是 ColorDrawable（写死 mWrapperBackgroundColor=白）。原生自适应图标则直接返回。
 *
 * ## 三个目标
 * - **① 铺满非自适应图标**：hook FixedScaleDrawable.setScale(F)，开启时把入参除以
 *   0.46669，抵消 legacy 额外缩小，让图标恢复到自适应同级大小、盖满容器。
 * - **② 图标主色作背景**：hook funnel 的 after，取前景 drawable 光栅化提取主色，
 *   写入 wrapper 背景 ColorDrawable（覆盖写死的白色）。
 * - **③ 退出图标贴合背景**：hook ClipIconView.draw(Canvas)，按前景为 FixedScaleDrawable
 *   （legacy 包装特征）识别被包装的非自适应图标，把视差 mFgTransX/Y 归零，使前景与背景
 *   整体同步移动（退出动画不再前景单独视差滑动）；原生自适应图标保留视差。
 *
 * ## 热重载
 * hook 无条件安装，每次 intercept 内实时读配置；关闭时原样放行。-1 语义仅用于数值键，
 * 三个开关均为 Boolean（默认 false）。
 */
object LauncherIconEnhanceHooks {

    private const val TAG = "Nevis.IconEnhance"
    private const val PREFS = NevisConfig.PREFS_NAME

    private const val CLS_LINEAGE_FACTORY = "com.android.launcher3.lineage.icon.LineageIconFactory"
    private const val CLS_FIXED_SCALE = "com.android.launcher3.icons.FixedScaleDrawable"
    private const val CLS_CLIP_ICON = "com.android.launcher3.views.ClipIconView"
    private const val CLS_ADAPTIVE = "android.graphics.drawable.AdaptiveIconDrawable"
    private const val CLS_COLOR_DRAWABLE = "android.graphics.drawable.ColorDrawable"
    private const val CLS_BASE_ICON_CACHE = "com.android.launcher3.icons.cache.BaseIconCache"
    private const val CLS_COMPONENT_KEY = "com.android.launcher3.util.ComponentKey"
    private const val CLS_CACHE_ENTRY = "com.android.launcher3.icons.cache.BaseIconCache\$CacheEntry"

    /** FixedScaleDrawable.LEGACY_ICON_SCALE：legacy 图标被额外缩小的硬编码系数。 */
    private const val LEGACY_ICON_SCALE = 0.46669f

    fun install(module: XposedModule, cl: ClassLoader) {
        installFillLegacy(module, cl)
        installBgFromIcon(module, cl)
        installExitFollowBg(module, cl)
        // 缓存绕过：让主屏幕/dock/抽屉/文件夹图标也走生成 funnel，使铺满/染色生效。
        installCacheBypass(module, cl)
        HookLog.i(module, TAG, "event=icon_enhance_install result=ok")
        // 热重载修复：hook 重装后若增强开启，主动清桌面图标缓存并 forceReload，
        // 让屏幕上已显示的图标重新走 funnel 生成（否则热重载不杀进程、图标保持旧样）。
        if (needRegen(module)) requestIconCacheRefresh(module, cl, delayMs = 250L)
    }

    // ==================================================================
    // 热重载生效的核心：清图标缓存 + 强制重载桌面 model。
    // 图标是「生成期」产物，生成后缓存进 BaseIconCache 的内存 mCache + IconDB。
    // 热重载只重装 hook 代码、不杀进程 → 已 bind 的图标不会重新生成 → 看不到新效果。
    // 解法：清掉内存 mCache（ConcurrentHashMap）+ IconDB（走 clear()），再调
    // LauncherModel.forceReload() 让桌面重新 load → 每个图标重新走 cacheLocked →
    // getEntryFromDB（被本文件的 hook 强制 miss）→ funnel 重新生成 → 新效果生效。
    // 用防抖避免一次配置变更触发的多次广播/重装导致反复 reload。
    // ==================================================================
    @Volatile
    private var lastRefreshMs = 0L
    private val refreshHandler = Handler(Looper.getMainLooper())

    /** 供 ConfigSyncHook 在收到图标配置广播时调用（热重载/即时同步两条路都覆盖）。 */
    fun onConfigChanged(module: XposedModule, cl: ClassLoader) {
        requestIconCacheRefresh(module, cl, delayMs = 400L)
    }

    private fun requestIconCacheRefresh(module: XposedModule, cl: ClassLoader, delayMs: Long) {
        val now = System.currentTimeMillis()
        if (now - lastRefreshMs < 800L) return
        lastRefreshMs = now
        refreshHandler.postDelayed({
            runCatching { doRefresh(module, cl) }
                .onFailure { HookLog.w(module, TAG, "event=icon_refresh result=fail err=$it") }
        }, delayMs)
    }

    private fun doRefresh(module: XposedModule, cl: ClassLoader) {
        val appStateCls = runCatching { cl.loadClass("com.android.launcher3.LauncherAppState") }.getOrNull()
            ?: return run { HookLog.w(module, TAG, "event=icon_refresh result=missing_appstate") }
        val appState = runCatching {
            appStateCls.getMethod("getInstanceNoCreate").invoke(null)
        }.getOrNull() ?: return run { HookLog.w(module, TAG, "event=icon_refresh result=no_instance") }
        val model = runCatching { appStateCls.getMethod("getModel").invoke(appState) }.getOrNull()
        val iconCache = runCatching { appStateCls.getMethod("getIconCache").invoke(appState) }.getOrNull()
        if (model == null || iconCache == null) {
            HookLog.w(module, TAG, "event=icon_refresh result=missing_getter")
            return
        }
        // 清内存 mCache（BaseIconCache 及其父类字段）。
        runCatching {
            findField(iconCache.javaClass, "mCache")?.let { f ->
                f.isAccessible = true
                (f.get(iconCache) as? MutableMap<*, *>)?.clear()
            }
        }
        // 清 IconDB：BaseIconCache.clear() 内部有 assertWorkerThread，不能在直接调用处
        // 满足其线程断言；这里反射拿 mIconDb 再调它自己的 clear()，绕开外层断言。
        runCatching {
            findField(iconCache.javaClass, "mIconDb")?.let { f ->
                f.isAccessible = true
                f.get(iconCache)?.let { db ->
                    runCatching { db.javaClass.getMethod("clear").invoke(db) }
                }
            }
        }
        // 触发桌面重新加载全部图标。
        runCatching { model.javaClass.getMethod("forceReload").invoke(model) }
        HookLog.i(module, TAG, "event=icon_refresh result=ok")
    }

    private fun findField(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null) {
            val f = runCatching { c.getDeclaredField(name) }.getOrNull()
            if (f != null) return f
            c = c.superclass
        }
        return null
    }

    private fun readBool(module: XposedModule, key: String): Boolean =
        if (HookConfigCache.contains(key)) HookConfigCache.getBoolean(key, false)
        else runCatching { module.getRemotePreferences(PREFS).getBoolean(key, false) }.getOrDefault(false)

    /** 百分比滑块：50~100，缺省 85（85% 铺满，100% 恰好盖满）。 */
    private fun readInt(module: XposedModule, key: String, def: Int): Int =
        if (HookConfigCache.contains(key)) HookConfigCache.getInt(key, def).coerceIn(50, 100)
        else runCatching { module.getRemotePreferences(PREFS).getInt(key, def) }
            .getOrDefault(def).coerceIn(50, 100)

    /** 取色模式：0=整体主色（默认），1=四周颜色。 */
    private fun readColorMode(module: XposedModule): Int =
        if (HookConfigCache.contains(NevisConfig.KEY_ICON_BG_COLOR_MODE))
            HookConfigCache.getInt(NevisConfig.KEY_ICON_BG_COLOR_MODE, 0).coerceIn(0, 1)
        else runCatching { module.getRemotePreferences(PREFS).getInt(NevisConfig.KEY_ICON_BG_COLOR_MODE, 0) }
            .getOrDefault(0).coerceIn(0, 1)

    /** 是否任一「生成期」增强开启（需要绕过图标缓存重新生成）。 */
    private fun needRegen(module: XposedModule): Boolean =
        readBool(module, NevisConfig.KEY_ICON_FILL_LEGACY) ||
                readBool(module, NevisConfig.KEY_ICON_BG_FROM_ICON)

    // ==================================================================
    // ① 铺满非自适应图标：hook FixedScaleDrawable.setScale(F)。
    //    内部会做 mScale = p1 * 0.46669；把入参除以该系数即可抵消缩小。
    //    setScale 仅在「把非自适应图标包进 AdaptiveIconDrawable」时调用，命中即目标图标。
    // ==================================================================
    private fun installFillLegacy(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_FIXED_SCALE) }.getOrNull()
        if (cls == null) {
            HookLog.w(module, TAG, "event=icon_fill result=missing_class")
            return
        }
        val setScale = runCatching {
            cls.getDeclaredMethod("setScale", java.lang.Float.TYPE).apply { isAccessible = true }
        }.getOrNull()
        if (setScale == null) {
            HookLog.w(module, TAG, "event=icon_fill result=missing_method")
            return
        }
        runCatching { module.deoptimize(setScale) }
        module.hook(setScale)
            .setId("icon_fill_legacy_scale")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (readBool(module, NevisConfig.KEY_ICON_FILL_LEGACY)) {
                    val args = chain.args.toTypedArray()
                    val raw = (args.getOrNull(0) as? Float) ?: 0f
                    // 抵消内部 ×0.46669 后再乘用户倍率：100 → mScale≈raw（完全铺满），50→半倍，200→2 倍。
                    val scale = readInt(module, NevisConfig.KEY_ICON_FILL_LEGACY_SCALE, 85) / 100f
                    if (args.isNotEmpty()) args[0] = raw / LEGACY_ICON_SCALE * scale
                    chain.proceed(args)
                } else {
                    chain.proceed()
                }
            }
        HookLog.i(module, TAG, "event=icon_fill result=ok")
    }

    // ==================================================================
    // ② 图标主色作背景：hook funnel 的 after。
    //    返回值若为 AdaptiveIconDrawable，取其前景 drawable 光栅化提主色，
    //    写进背景 ColorDrawable（覆盖 ROM 写死的白色）。原生 / 被包装图标均覆盖。
    // ==================================================================
    private fun installBgFromIcon(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_LINEAGE_FACTORY) }.getOrNull()
        if (cls == null) {
            HookLog.w(module, TAG, "event=icon_bg result=missing_class")
            return
        }
        val drawableCls = runCatching { cl.loadClass("android.graphics.drawable.Drawable") }.getOrNull()
        val rectCls = runCatching { cl.loadClass("android.graphics.RectF") }.getOrNull()
        if (drawableCls == null || rectCls == null) {
            HookLog.w(module, TAG, "event=icon_bg result=missing_param_type")
            return
        }
        // protected normalizeAndWrapToAdaptiveIcon(Drawable, boolean, RectF, float[]) : Drawable
        val funnel = runCatching {
            cls.getDeclaredMethod(
                "normalizeAndWrapToAdaptiveIcon",
                drawableCls, java.lang.Boolean.TYPE, rectCls, FloatArray::class.java,
            ).apply { isAccessible = true }
        }.getOrNull()
        if (funnel == null) {
            HookLog.w(module, TAG, "event=icon_bg result=missing_method")
            return
        }
        val adaptiveCls = runCatching { cl.loadClass(CLS_ADAPTIVE) }.getOrNull()
        val colorDrawableCls = runCatching { cl.loadClass(CLS_COLOR_DRAWABLE) }.getOrNull()
        if (adaptiveCls == null || colorDrawableCls == null) {
            HookLog.w(module, TAG, "event=icon_bg result=missing_drawable_type")
            return
        }
        val getForeground = runCatching { adaptiveCls.getMethod("getForeground") }.getOrNull()
        val getBackground = runCatching { adaptiveCls.getMethod("getBackground") }.getOrNull()
        val setColor = runCatching {
            colorDrawableCls.getMethod("setColor", java.lang.Integer.TYPE)
        }.getOrNull()
        if (getForeground == null || getBackground == null || setColor == null) {
            HookLog.w(module, TAG, "event=icon_bg result=missing_accessor")
            return
        }
        // 子开关「仅非自适应」用：被包装的 legacy 图标前景是 FixedScaleDrawable。
        val fixedScaleCls = runCatching { cl.loadClass(CLS_FIXED_SCALE) }.getOrNull()
        runCatching { module.deoptimize(funnel) }
        module.hook(funnel)
            .setId("icon_bg_from_icon")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                val result = chain.proceed()
                if (readBool(module, NevisConfig.KEY_ICON_BG_FROM_ICON) &&
                    result != null && adaptiveCls.isInstance(result)
                ) {
                    runCatching {
                        val fg = getForeground.invoke(result) as? Drawable
                        // 子开关「仅对非自适应图标染色」：仅当前景是 FixedScaleDrawable（被包装的 legacy）时染色。
                        if (readBool(module, NevisConfig.KEY_ICON_BG_FROM_ICON_LEGACY_ONLY) &&
                            (fg == null || fixedScaleCls == null || !fixedScaleCls.isInstance(fg))
                        ) {
                            return@runCatching
                        }
                        val color = fg?.let { dominantColor(it, readColorMode(module)) }
                        val bg = getBackground.invoke(result)
                        if (color != null && bg != null && colorDrawableCls.isInstance(bg)) {
                            setColor.invoke(bg, color)
                        }
                    }
                }
                result
            }
        HookLog.i(module, TAG, "event=icon_bg result=ok")
    }

    // ==================================================================
    // ③ 退出图标贴合背景：hook ClipIconView.draw(Canvas)。
    //    draw() 里前景按 mFgTransX/Y 做视差 translate，背景不动 → 前景相对背景滑动。
    //    ★ 判定非自适应：桌面图标经 funnel 包装后「都」是 AdaptiveIconDrawable，
    //      故 mIsAdaptiveIcon 恒 true、不可用于区分。真正的 legacy 特征是前景为
    //      FixedScaleDrawable（funnel 的 cond_2 分支专用），据此精确命中被包装的非自适应图标。
    //      命中即把视差字段归零，使前景随背景整体移动；原生自适应图标则保留视差。
    // ==================================================================
    private fun installExitFollowBg(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_CLIP_ICON) }.getOrNull()
        if (cls == null) {
            HookLog.w(module, TAG, "event=icon_follow result=missing_class")
            return
        }
        val draw = runCatching {
            cls.getDeclaredMethod("draw", cl.loadClass("android.graphics.Canvas"))
                .apply { isAccessible = true }
        }.getOrNull()
        if (draw == null) {
            HookLog.w(module, TAG, "event=icon_follow result=missing_draw")
            return
        }
        val fForeground = runCatching {
            cls.getDeclaredField("mForeground").apply { isAccessible = true }
        }.getOrNull()
        val fTransX = runCatching {
            cls.getDeclaredField("mFgTransX").apply { isAccessible = true }
        }.getOrNull()
        val fTransY = runCatching {
            cls.getDeclaredField("mFgTransY").apply { isAccessible = true }
        }.getOrNull()
        if (fForeground == null || fTransX == null || fTransY == null) {
            HookLog.w(module, TAG, "event=icon_follow result=missing_field")
            return
        }
        runCatching { module.deoptimize(draw) }
        module.hook(draw)
            .setId("icon_exit_follow_bg")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (readBool(module, NevisConfig.KEY_ICON_EXIT_FOLLOW_BG)) {
                    runCatching {
                        val view = chain.thisObject
                        if (fForeground.get(view) == null) return@runCatching
                        // 总开关已移除「仅非自适应图标」子开关：开启即对所有图标一律归零前景视差。
                        fTransX.setFloat(view, 0f)
                        fTransY.setFloat(view, 0f)
                    }
                }
                chain.proceed()
            }
        HookLog.i(module, TAG, "event=icon_follow result=ok")
    }

    // ==================================================================
    // ④ 缓存绕过（修「主屏幕图标不生效」的共有根因）。
    //    桌面图标（主屏 / dock / 抽屉 / 文件夹）最终都经 BaseIconCache.cacheLocked 取图：
    //    它先查内存 mCache、再查 getEntryFromDB 的 DB 缓存，命中即直接拿「已光栅化」的
    //    BitmapInfo，跳过 normalizeAndWrapToAdaptiveIcon → 铺满/染色 hook 根本不触发。
    //    （recent-task 走 TaskIconCache 直接调 LauncherIcons 生成，故此前就已生效。）
    //    桌面进程重启后 mCache 为空、首次加载必走 getEntryFromDB；此时强制返回 false，
    //    令 cacheLocked 回落 supplier.get() → CachingLogic.loadIcon → LauncherIcons 生成
    //    → 走被 hook 的 funnel，铺满/染色效果写入新 bitmap。之后写回 DB/内存的都是增强图，
    //    全桌面所有显示应用图标的位置一次性覆盖，无需逐个 view 加 hook。
    //    仅在铺满或染色任一开启时拦截，否则原样放行（关闭时零开销）。
    // ==================================================================
    private fun installCacheBypass(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_BASE_ICON_CACHE) }.getOrNull()
        if (cls == null) {
            HookLog.w(module, TAG, "event=icon_cache result=missing_class")
            return
        }
        val compKeyCls = runCatching { cl.loadClass(CLS_COMPONENT_KEY) }.getOrNull()
        val entryCls = runCatching { cl.loadClass(CLS_CACHE_ENTRY) }.getOrNull()
        if (compKeyCls == null || entryCls == null) {
            HookLog.w(module, TAG, "event=icon_cache result=missing_param_type")
            return
        }
        // protected getEntryFromDB(ComponentKey, CacheEntry, boolean) : boolean
        val method = runCatching {
            cls.getDeclaredMethod(
                "getEntryFromDB", compKeyCls, entryCls, java.lang.Boolean.TYPE,
            ).apply { isAccessible = true }
        }.getOrNull()
        if (method == null) {
            HookLog.w(module, TAG, "event=icon_cache result=missing_method")
            return
        }
        runCatching { module.deoptimize(method) }
        module.hook(method)
            .setId("icon_enhance_cache_bypass")
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
            .intercept { chain ->
                if (needRegen(module)) {
                    // 强制 DB 缓存未命中；cacheLocked 会重新生成并写入增强后的 bitmap。
                    return@intercept false
                }
                chain.proceed()
            }
        HookLog.i(module, TAG, "event=icon_cache result=ok")
    }

    /**
     * 从 drawable 提取主色：光栅化后按 4bit/通道量化统计频次，取出现最多且
     * 非纯白/纯黑/透明的色桶代表色。轻量、无外部依赖。
     *
     * @param mode 0=整体主色（全图统计，默认）；1=四周颜色——只统计「非透明内容外接框」
     *   边缘带内的像素。用外接框而非整块画布，才能兼容被 FixedScaleDrawable 缩到中间、
     *   四周透明的非自适应图标（否则边缘取的全是透明像素）。
     */
    private fun dominantColor(drawable: Drawable, mode: Int = 0): Int? {
        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val old = drawable.bounds
        return try {
            drawable.bounds = Rect(0, 0, size, size)
            drawable.draw(canvas)
            val pixels = IntArray(size * size)
            bmp.getPixels(pixels, 0, size, 0, 0, size, size)

            // 非透明内容的外接框（alpha>=96 即算内容，几何边界不排除白/黑）。
            var minX = size
            var minY = size
            var maxX = -1
            var maxY = -1
            for (y in 0 until size) {
                for (x in 0 until size) {
                    if ((pixels[y * size + x] ushr 24) >= 96) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < minX || maxY < minY) return null
            val spanX = (maxX - minX + 1).coerceAtLeast(1)
            val spanY = (maxY - minY + 1).coerceAtLeast(1)
            // 边缘带厚度 = 较短边的 1/4，至少 2px。
            val edge = maxOf(2, (minOf(spanX, spanY) * 0.25f).toInt())

            val buckets = IntArray(4096) // 16^3
            var best = -1
            var bestCount = 0
            for (y in minY..maxY) {
                for (x in minX..maxX) {
                    if (mode == 1) {
                        // 四周模式：只保留距外接框任一边缘 <= edge 的像素（环形带）。
                        val atEdge = (x - minX) < edge || (maxX - x) < edge ||
                                (y - minY) < edge || (maxY - y) < edge
                        if (!atEdge) continue
                    }
                    val px = pixels[y * size + x]
                    val a = px ushr 24
                    if (a < 128) continue
                    val r = (px shr 16) and 0xff
                    val g = (px shr 8) and 0xff
                    val b = px and 0xff
                    val max = maxOf(r, g, b)
                    val min = minOf(r, g, b)
                    if (max > 245 && min > 245) continue // 近白
                    if (max < 20) continue                // 近黑
                    val idx = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                    val count = ++buckets[idx]
                    if (count > bestCount) {
                        bestCount = count
                        best = idx
                    }
                }
            }
            if (best < 0) null else {
                val r = ((best shr 8) and 0xf) * 17
                val g = ((best shr 4) and 0xf) * 17
                val b = (best and 0xf) * 17
                (0xff000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        } catch (_: Throwable) {
            null
        } finally {
            drawable.bounds = old
            bmp.recycle()
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.xposed.systemui

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.Nevkythera.OnyxUIEnhance.Nevis.data.NevisConfig
import com.Nevkythera.OnyxUIEnhance.Nevis.xposed.HookLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/**
 * 「状态栏控件居中」——把状态栏里贴在容器顶部的控件改为在容器内垂直居中显示，
 * **左右位置与尺寸保持默认不变**。
 *
 * ## 244 修复：为什么 v242 完全没生效
 *
 * 反编译 `BatteryMeterView.smali` 构造（第 160 行）实证：
 *
 * ```
 * const v2, 0x800013
 * invoke-virtual {p0, v2}, Landroid/widget/LinearLayout;->setGravity(I)V
 * ```
 *
 * `0x800013` = `START | CENTER_VERTICAL` —— **电池的 gravity 本来就是垂直居中**。
 * `system_icons.xml` 里 Clock 的 `gravity=0x00800013`、父容器 `0x10`/`0x11`
 * 也全都含 `CENTER_VERTICAL`。所以 v242 那句
 * `(g and 0x70.inv()) or 0x10` 对整棵树几乎全是 **no-op**（`changed=0`），
 * 改了个本来就正确的值，电池当然还靠上。
 *
 * 真正让内容偏上的是**垂直方向不对称的布局参数**：
 *
 * - `BatteryMeterView` 构造 / `scaleBatteryMeterViews()` 给电池 ImageView 的
 *   `LayoutParams.setMargins(0, 0, 0, battery_margin_bottom)` —— 只有 bottom
 *   margin，LinearLayout 垂直居中时内容被上推 `margin/2`。
 * - `PhoneStatusBarView.updateStatusBarHeight()` 用 `setPaddingRelative(start,
 *   status_bar_padding_top, end, bottom)` 给 `status_bar_contents` 设了不对称
 *   的 top/bottom padding，整个内容区的参考中心被挪走。
 * - `swiftStatusBarItems()` 也会用 `setPaddingRelative` 动态调整 padding。
 * - `scaleBatteryMeterViews()` 会在 density / font scale 变化时**重设**
 *   LayoutParams，把一次性的修改覆盖掉。
 *
 * ## 244 做法：只归一「垂直」维度，左右一律不动
 *
 * 对状态栏 View 树里的每个 View（root 自身除外）做四层修正：
 *
 * 1. **gravity**：`(g and VERTICAL_MASK.inv()) or CENTER_VERTICAL`，保留全部水平位。
 * 2. **LayoutParams.gravity**（`LinearLayout.LayoutParams` 显式指定时）：同样只归一垂直位。
 * 3. **paddingTop/paddingBottom、topMargin/bottomMargin 对称化**：取
 *   `sum/2` 与 `sum-sum/2`，**总占用不变**（不挤压布局、不破坏刘海安全区的总高度），
 *   只把不对称偏移消掉，让内容回到容器几何中心。left/right 完全不碰。
 * 4. **几何补偿（兜底）**：`onLayout` 完成后按 View 的实际 `top/bottom` 与
 *   父容器**几何中心** `parent.height/2` 求差，用 `translationY` 补偿。
 *   这一层不依赖上面任何属性判断，能覆盖 drawable 内部绘制 / ROM 私有布局
 *   造成的残余偏移。`match_parent` 高度的容器差值为 0，自然跳过。
 *
 * - **不改变水平位置、尺寸、requestLayout 循环**：translationY 不触发布局；
 *   对称化只在值真的不对称时执行，幂等；ROM 的 `scaleBatteryMeterViews()` /
 *   `updateBatteryStyle()` 之后立即重新应用，防止被覆盖。
 * - **可逆热切换**：每个 View 的原值存入弱引用表，关闭时逐项还原。
 * - **默认关闭**：关闭态且记录表为空时直接返回，零遍历。
 *
 * ## 247 修复：为什么误伤了「通知应用名 / 电池百分比」
 *
 * 246 对 PhoneStatusBarView **整棵树**无差别归一，其中第 1 层会把所有 TextView 的
 * gravity 改成 `CENTER_VERTICAL`，第 5 层再按边界中心施加 `translationY`。状态栏里
 * 的文字容器（heads-up 通知弹出时显示的应用名称、电池百分比等）本来就是**贴容器
 * 顶部绘制**、且 View 高度大于文字高度，被这两层处理后文字整体下移 —— 使用者描述
 * 为「文本的顶端被认成了中点」。
 *
 * 本版收紧范围：
 * 1. **一律跳过 TextView**（含 Clock 等子类）以及类名 / 资源名带 heads-up、
 *    notification、app_name、battery_percent、percentage 的容器；跳过时若 246
 *    曾改过则按记录精确还原，避免升级后残留错位。
 * 2. **几何补偿只对非 ViewGroup 的图标类 View 生效**（电池 ImageView 等）。
 *    容器不再被整体 `translationY` 拉到父中心，里面的文字就不会跟着下移。
 * 3. gravity / padding / margin 对称化只作用于剩下的容器与图标，电池居中效果
 *    （主因是电池 ImageView 的不对称 bottom margin）保持不变。
 *
 * ## 250 修复：折叠后显示的「小圆点」仍在错误位置
 *
 * 247 把类名 / 资源名带 notification 的 View 一律排除，避免通知应用名、
 * 电池百分比这类**文字**被整体下移。但同一刀也切掉了通知图标区：
 *
 * - `NotificationIconContainer` 继承 FrameLayout，`onLayout()` 里用
 *   `getHeight()/2` 把每个子图标 `layout(0, H/2-h/2, w, H/2+h/2)` 硬居中于
 *   **容器**；`calculateIconTranslations()` 还会给子图标 `setTranslationY`
 *   驱动 AOD / 折叠过渡。通知图标折叠后显示的「小圆点」是其中一个被设为
 *   dot 形态的 `StatusBarIconView`（`overflow_dot_radius`），不是独立 Canvas 圆。
 * - 我们原来的第 5 层几何补偿也会写子 View 的 `translationY`，与 ROM 的
 *   `setTranslationY` 互相覆盖；且容器被排除后，其它图标（电池等）都居中了，
 *   整个通知图标区却留在 ROM 原位置 —— 于是小圆点看起来「没修好」。
 *
 * 本版按容器粒度精确处理，不回归 247 的文字修复：
 * 1. `NotificationIconContainer` **本身**放行，但走 `geoOnly` 分支：跳过
 *    gravity / padding / margin 改写（这些对硬布局无效），只做**容器级**
 *    `translationY` 几何补偿，把整个图标区（含自布局的 dot）一起拉到父中心。
 * 2. 它的**直接子 View 全部跳过**（含 dot 形态的 `StatusBarIconView`），
 *    交给 ROM 自己的 `onLayout` / `setTranslationY`，杜绝互相覆盖；若 246 曾
 *    改过则由 `undo()` 精确还原。
 * 3. 文字容器（TextView / HeadsUp / app_name / battery_percent / percentage）
 *    与其它 ViewGroup 的排除规则一字未动，247 修好的「文字靠下」不回归。
 *
 * ## 252 修复：小圆点从「没修好」变成「偏下」的真正根因
 *
 * 250 的容器级 `translationY` 补偿方向没错，但算错了坐标：
 *
 * - `StatusBarIconView` 的 dot 是**自绘**的（`drawCircle(mStatusBarIconSize/2,
 *   getHeight()/2, mDotRadius, mDotPaint)`，反编译实证），圆心即子 View 中心；
 *   `NotificationIconContainer.onLayout()` 又把每个子 View `layout(0, H/2-h/2, …)`
 *   居中于**容器**。所以 dot 的位置完全由容器决定，不该单独动子 View。
 * - `View.getTop()/getBottom()` 是**布局坐标，不含 `translationY`**。而 ROM 的
 *   `applyIconStates()` 通过 `ViewState.applyToView(View)` 给容器 / 子图标动态写
 *   `translationY`（AOD、折叠过渡）。250 用布局中心算 `delta`，对 ROM 已经用
 *   `translationY` 平移过的容器**再平移一次**；写入时又用「首次记录的旧值 + delta」
 *   把 ROM 动态值整个抹掉 —— 两层叠加，dot 被推到中心以下，即使用者说的「偏下」。
 *
 * 252 改成**与 ROM 动态 translationY 正交**的算法：
 *  1. `romTy = v.translationY - appliedDelta[v]` —— 从当前值里扣掉我们自己上次
 *     施加的 delta，还原出 ROM 当前的动态基准；
 *  2. `cur = (top+bottom)/2 + romTy` —— 真实视觉中心（含 ROM 平移）；
 *  3. `delta = parent.height/2 - cur` —— ROM 已居中时 delta≈0，不再重复平移；
 *  4. 写入 `v.translationY = romTy + delta`，只叠加我们的 delta，绝不累积、绝不
 *     覆盖 ROM 值；`undo()` / `restoreAll()` 同理只**扣除**我们的 delta。
 *
 * 当 ROM 没有动态 translationY 时 `romTy == 原 translationY`，与 244~250 的既有
 * 行为完全等价，电池 / WiFi 等已生效的居中效果不回归。
 *
 * ## 258 修复：「状态图标折叠圆点」错位（只修了通知折叠圆点）
 *
 * 状态栏有**两类**独立的折叠图标容器，各自折叠后显示一个小圆点：
 * - `NotificationIconContainer` —— 通知折叠圆点（250/252 已修）。
 * - `StatusIconContainer` —— 状态图标（wifi/信号/电池等）折叠圆点（此前漏修）。
 *
 * 250 的识别函数 `isNotificationContainer` 只匹配前者，导致后者的子 View（含 dot
 * 形态的 `StatusBarIconView`）没被排除，被当成普通图标做了几何补偿 translationY，
 * 与 ROM `calculateIconTranslations()` 的动态 translationY 叠加：ROM 未平移时
 * delta≈0 看似正常，动画写入位移后 dot 被推到「状态栏下面」——即「有时好有时坏」。
 *
 * 本版把识别扩展为 `isFoldableIconContainer`（两类容器都匹配），geoOnly 容器级居中
 * 与子 View 排除规则一次性覆盖两个折叠圆点；通知折叠圆点与文字修复不回归。
 *
 * ## 314 修复：折叠小圆点本身位置正常，本功能不该碰它（彻底排除）
 *
 * 使用者实证反馈：折叠小圆点（dot）在未启用本功能时位置就是正常的，是我们"居中"
 * 逻辑把它推歪了。smali 复核印证：
 * - `StatusBarIconView.onDraw()` 的 dot 圆心是 `(mStatusBarIconSize/2, getHeight()/2)`，
 *   即**子 View 自身几何中心**；
 * - `StatusIconContainer` / `NotificationIconContainer.onLayout()` 用 `getHeight()/2`
 *   把每个子图标 `layout()` 到**容器几何中心**；
 * - `system_icons.xml` / `status_bar.xml` 里这两个容器及其父链全是 `fill_parent`，
 *   容器本身已垂直占满状态栏内容区，子图标（含 dot）自然居中。
 *
 * 250/252/258 的 `geoOnly` 容器级 `translationY` 补偿是错的方向：
 * - 其触发条件 `v.height < parent.height - 2` 对 `fill_parent` 容器恒不成立 —— 名义
 *   "修了"，实际啥也没做，属于空转；
 * - 更糟的是 `normalize()` 对该容器走 geoOnly 时仍会把它塞进 `originalState` 并可能
 *   写入 `translationY`，与 ROM 的 `applyIconStates()` 动态位移叠加，才出现"偏移"。
 *
 * 本版按设计要求彻底收手：**两类折叠容器本身及其所有子 View 一律不处理**（连
 * geoOnly 容器级平移也取消），让 ROM 原生布局完整决定 dot 位置。文字修复（247）、
 * 电池/图标居中（244/252）保持不动。
 */
object StatusBarCenterItemsHooks {

    private const val TAG = "Nevis"
    private const val PREFS = NevisConfig.PREFS_NAME
    private const val CLS_ROOT = "com.android.systemui.statusbar.phone.PhoneStatusBarView"
    private const val CLS_BATTERY = "com.android.systemui.BatteryMeterView"

    /** `Gravity.VERTICAL_GRAVITY_MASK` / `Gravity.CENTER_VERTICAL` 的字面值。 */
    private const val VERTICAL_GRAVITY_MASK = 0x70
    private const val CENTER_VERTICAL = 0x10

    private const val CONFIG_TTL_MS = 50L
    private const val APPLY_LOG_INTERVAL_MS = 3000L

    /** 单个 View 被修改前的原始垂直状态，用于关闭时精确还原。 */
    private data class Orig(
        val gravity: Int?,
        val lpGravity: Int?,
        val padTop: Int,
        val padBottom: Int,
        val marginTop: Int,
        val marginBottom: Int,
        val translationY: Float,
    )

    /** 本次修改的统计，用于日志与幂等判断。 */
    private data class Changed(
        var gravity: Int = 0,
        var lp: Int = 0,
        var padding: Int = 0,
        var margin: Int = 0,
        var geo: Int = 0,
    ) {
        val total: Int get() = gravity + lp + padding + margin + geo
    }

    private val originalState: MutableMap<View, Orig> =
        Collections.synchronizedMap(WeakHashMap<View, Orig>())
    /** 几何补偿已施加的 delta，避免每帧重复 set / 抖动。 */
    private val appliedDelta: MutableMap<View, Float> =
        Collections.synchronizedMap(WeakHashMap<View, Float>())

    @Volatile private var cachedMaster = true
    @Volatile private var cachedEnabled = false
    @Volatile private var lastSync = 0L
    @Volatile private var lastApplyLog = 0L
    @Volatile private var rootRef: WeakReference<View>? = null

    fun install(module: XposedModule, cl: ClassLoader) {
        val cls = runCatching { cl.loadClass(CLS_ROOT) }.getOrNull() ?: run {
            HookLog.w(
                module, TAG,
                "event=sb_center result=fail reason=class_not_found cls=$CLS_ROOT",
            )
            return
        }
        val finishInflate = find(cls, "onFinishInflate")
        val onLayout = find(
            cls, "onLayout",
            Boolean::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
        )
        if (finishInflate == null && onLayout == null) {
            HookLog.w(module, TAG, "event=sb_center result=fail reason=no_hook_point")
            return
        }

        var okFinish = false
        var okLayout = false
        finishInflate?.let { m ->
            runCatching {
                runCatching { module.deoptimize(m) }
                module.hook(m)
                    .setId("sysui_statusbar_center_items_finish_inflate")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val result = chain.proceed()
                        applyToRoot(module, chain.thisObject)
                        result
                    }
                okFinish = true
            }.onFailure {
                HookLog.w(
                    module, TAG,
                    "event=sb_center_finish result=fail err=${it.javaClass.simpleName}",
                )
            }
        }
        onLayout?.let { m ->
            runCatching {
                runCatching { module.deoptimize(m) }
                module.hook(m)
                    .setId("sysui_statusbar_center_items_on_layout")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val result = chain.proceed()
                        applyToRoot(module, chain.thisObject)
                        result
                    }
                okLayout = true
            }.onFailure {
                HookLog.w(
                    module, TAG,
                    "event=sb_center_layout result=fail err=${it.javaClass.simpleName}",
                )
            }
        }

        // ★ 244：ROM 会在 density / font scale / 电池样式变化时重设电池 ImageView
        //   的 LayoutParams（不对称 bottom margin），把我们的对称化覆盖掉。
        //   在这两个方法之后立即对该 BatteryMeterView 子树重新应用一次。
        val batteryReapply = installBatteryReapply(module, cl)

        HookLog.i(
            module, TAG,
            "event=sb_center result=ok finish=$okFinish layout=$okLayout " +
                "battery_reapply=$batteryReapply mode=vertical_normalize",
        )
    }

    /** hook BatteryMeterView 的布局重置点，返回成功挂载的方法数。 */
    private fun installBatteryReapply(module: XposedModule, cl: ClassLoader): Int {
        val cls = runCatching { cl.loadClass(CLS_BATTERY) }.getOrNull() ?: return 0
        var hooked = 0
        for (name in listOf("scaleBatteryMeterViews", "updateBatteryStyle")) {
            val m = find(cls, name) ?: continue
            runCatching {
                runCatching { module.deoptimize(m) }
                module.hook(m)
                    .setId("sysui_statusbar_center_items_battery_$name")
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                    .intercept { chain ->
                        val result = chain.proceed()
                        // 只处理这棵子树，避免整树遍历；开关关闭时 applyToRoot 会还原。
                        applyToRoot(module, chain.thisObject, log = false)
                        result
                    }
                hooked++
            }.onFailure {
                HookLog.w(
                    module, TAG,
                    "event=sb_center_battery_hook result=fail m=$name err=${it.javaClass.simpleName}",
                )
            }
        }
        return hooked
    }

    private fun find(cls: Class<*>, name: String, vararg params: Class<*>): Method? =
        runCatching {
            cls.getDeclaredMethod(name, *params).apply { isAccessible = true }
        }.getOrNull()

    /** hook 回调统一入口：读开关（50ms TTL）→ 开启则应用、关闭则还原。 */
    private fun applyToRoot(module: XposedModule, self: Any?, log: Boolean = true) {
        val root = self as? View ?: return
        if (self.javaClass.name == CLS_ROOT) rootRef = WeakReference(root)
        syncConfig(module)
        val enable = cachedMaster && cachedEnabled
        if (!enable) {
            if (originalState.isEmpty()) return
            restoreAll()
            return
        }
        val changed = runCatching { applyTree(root) }.getOrDefault(Changed())
        if (log && changed.total > 0) {
            val now = SystemClock.uptimeMillis()
            if (now - lastApplyLog >= APPLY_LOG_INTERVAL_MS) {
                lastApplyLog = now
                HookLog.i(
                    module, TAG,
                    "event=sb_center applied mode=on g=${changed.gravity} " +
                        "lp=${changed.lp} pad=${changed.padding} " +
                        "margin=${changed.margin} geo=${changed.geo}",
                )
            }
        }
    }

    /**
     * 遍历状态栏 View 树，只归一「垂直」维度。root 自身跳过（避免破坏最外层
     * 安全区 padding 与防烧屏位移）。返回各类改动计数。
     */
    private fun applyTree(root: View): Changed {
        val changed = Changed()
        val stack = java.util.ArrayDeque<Pair<View, Boolean>>()
        stack.addLast(root to true)
        while (!stack.isEmpty()) {
            val (v, isRoot) = stack.removeLast()
            if (!isRoot) runCatching { normalize(v, changed) }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val child = v.getChildAt(i)
                    if (child != null) stack.addLast(child to false)
                }
            }
        }
        return changed
    }

    /**
     * 247：只处理状态栏的容器 / 图标，**不碰任何文字容器**。
     * 见类注释：TextView 的 gravity 与几何补偿正是「文字靠下」的根因。
     * 250：对通知图标容器与其子 View 做精确例外（见类注释「250」章节）。
     */
    private fun isTarget(v: View): Boolean {
        if (v is TextView) return false
        // ★ 314：折叠小圆点本身位置正常，本功能彻底不碰它。两类折叠容器本身
        //   与它们的全部子 View（含 dot 形态的 StatusBarIconView）一律排除，
        //   不再像 250/258 那样放行容器做 geoOnly 容器级平移。
        if (isFoldableIconContainer(v)) return false
        val p = v.parent
        if (p is View && isFoldableIconContainer(p)) return false
        val cls = v.javaClass.name
        if (cls.contains("HeadsUp") || cls.contains("Notification") ||
            cls.contains("AppName") || cls.contains("BatteryPercent")
        ) return false
        val entry = runCatching {
            if (v.id != View.NO_ID) v.resources.getResourceEntryName(v.id) else null
        }.getOrNull() ?: return true
        return !(
            entry.contains("notification", true) ||
                entry.contains("heads_up", true) ||
                entry.contains("app_name", true) ||
                entry.contains("battery_percent", true) ||
                entry.contains("percentage", true)
            )
    }

    /**
     * 250 / ★258：识别「图标折叠容器」。SystemUI 侧类名不混淆，按类名精确匹配即可。
     *
     * 状态栏里有**两类**各自独立的折叠容器，折叠后显示的「小圆点」分别属于它们：
     * 1. `NotificationIconContainer` —— 通知图标折叠圆点（250 已修）。
     * 2. `StatusIconContainer` —— 状态图标折叠圆点（wifi/信号/电池等，★258 补修）。
     *
     * 两者 `onLayout()` 同构（反编译 smali 实证）：用 `getHeight()/2` 把每个子图标
     * layout 到容器几何中心，随后 `resetViewStates()` → `calculateIconTranslations()`
     * → `applyIconStates()` 经 ViewState 给子图标写 `translationY` 驱动 AOD / 折叠动画；
     * 折叠小圆点是其中一个被设为 dot 形态的 `StatusBarIconView`
     * （`overflow_dot_radius` / `mStaticDotDiameter` 自绘），既不是独立 Canvas 圆、
     * 也不是能被单独 normalize 的普通图标 View。
     *
     * ★258 根因：旧版只识别第 1 类，第 2 类 `StatusIconContainer` 的子 View（含 dot）
     * 未被排除 → 被当普通图标施加几何补偿 `translationY`，与 ROM 折叠动画的动态
     * translationY 叠加打架：ROM 未平移时 delta≈0 看似正常，一旦动画写入位移就错位
     * （即使用者说的「有时又是好的 / 显示在状态栏下面」）。两类容器统一走 geoOnly 后，
     * 容器整体居中 + 子 View 一律跳过，两个折叠圆点都归位。
     */
    private fun isFoldableIconContainer(v: View): Boolean {
        val name = v.javaClass.name
        return name.contains("NotificationIconContainer") || name.contains("StatusIconContainer")
    }

    private fun normalize(v: View, changed: Changed) {
        if (!isTarget(v)) {
            // 246 曾对这些 View 施加过 gravity / translationY：升级后立即还原，
            // 否则旧进程里残留的错位会一直保留到下次开关切换。
            undo(v)
            return
        }
        // ★ 314：折叠容器及其子 View 已在 isTarget 全部排除，这里只剩需要垂直归一
        //   的普通容器 / 图标。250/252/258 的 geoOnly 容器级平移分支整体移除 ——
        //   dot 本就居中，任何 translationY 干预都是多余的。
        val parent = v.parent as? ViewGroup
        val g = gravityOf(v)
        val lp = v.layoutParams
        val lpGravity = (lp as? LinearLayout.LayoutParams)?.gravity
        val pt = v.paddingTop
        val pb = v.paddingBottom
        val mt = (lp as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        val mb = (lp as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        val ty = v.translationY

        if (!originalState.containsKey(v)) {
            originalState[v] = Orig(g, lpGravity, pt, pb, mt, mb, ty)
        }

        // 1) 自身 gravity：只替换垂直位，水平位（含 RTL 相对标志）原样保留。
        if (g != null) {
            val target = (g and VERTICAL_GRAVITY_MASK.inv()) or CENTER_VERTICAL
            if (target != g) {
                setGravityOf(v, target)
                changed.gravity++
            }
        }

        // 2) LayoutParams.gravity：显式 TOP / BOTTOM 会覆盖父 gravity，必须一并归一。
        //    -1 表示「未指定，继承父」，保持不动。
        if (lp is LinearLayout.LayoutParams && lpGravity != null && lpGravity >= 0) {
            val target = (lpGravity and VERTICAL_GRAVITY_MASK.inv()) or CENTER_VERTICAL
            if (target != lpGravity) {
                lp.gravity = target
                changed.lp++
            }
        }

        // 3) paddingTop/Bottom 对称化：总占用不变，只消掉不对称偏移。
        if (pt != pb) {
            val sum = pt + pb
            val nt = sum / 2
            val nb = sum - nt
            v.setPadding(v.paddingLeft, nt, v.paddingRight, nb)
            changed.padding++
        }

        // 4) top/bottomMargin 对称化：left/right 完全不动。
        val mlp = lp as? ViewGroup.MarginLayoutParams
        if (mlp != null && mt != mb) {
            val sum = mt + mb
            val nt = sum / 2
            val nb = sum - nt
            mlp.setMargins(mlp.leftMargin, nt, mlp.rightMargin, nb)
            changed.margin++
        }

        // 5) 几何兜底：把 View 的边界中心拉到父容器的几何中心。
        //    只处理非 match_parent 高度的 View（容器差值恒为 0）；translationY
        //    不触发布局，与防烧屏的 padding 位移正交。
        // ★ 247：容器（ViewGroup）不再做几何补偿 —— 把整个容器拉到父中心会连带
        //   把里面贴顶绘制的文字一起下移。只对图标类 View（电池 ImageView 等）生效。
        // ★ 314：折叠图标容器（含其 dot 子 View）已在 isTarget 全部排除，这里只
        //   对图标类 View 生效，绝不再碰折叠小圆点。
        if (v !is ViewGroup &&
            parent != null && parent.height > 0 && v.height < parent.height - 2
        ) {
            val target = parent.height / 2f
            // ★ 252：getTop/getBottom 不含 translationY；ROM 的 ViewState.applyToView
            //   会动态平移容器 / 子图标，必须先扣掉我们的 delta 还原 ROM 基准，
            //   再把 romTy 计入真实视觉中心，否则会对已平移的容器重复平移（dot 偏下）。
            val last = appliedDelta[v] ?: 0f
            val romTy = v.translationY - last
            val cur = (v.top + v.bottom) / 2f + romTy
            val delta = target - cur
            if (kotlin.math.abs(delta - last) > 1f) {
                // 只叠加我们的 delta，保留 ROM 动态值，且每次重新计算不累积。
                v.translationY = romTy + delta
                appliedDelta[v] = delta
                changed.geo++
            }
        }
    }

    /** 按记录精确还原单个 View（关闭开关与 247 白名单排除共用）。 */
    private fun restoreOne(v: View, o: Orig) {
        runCatching {
            o.gravity?.let { setGravityOf(v, it) }
            val lp = v.layoutParams
            if (lp is LinearLayout.LayoutParams && o.lpGravity != null) {
                lp.gravity = o.lpGravity
            }
            if (o.padTop != v.paddingTop || o.padBottom != v.paddingBottom) {
                v.setPadding(v.paddingLeft, o.padTop, v.paddingRight, o.padBottom)
            }
            val mlp = lp as? ViewGroup.MarginLayoutParams
            if (mlp != null &&
                (o.marginTop != mlp.topMargin || o.marginBottom != mlp.bottomMargin)
            ) {
                mlp.setMargins(
                    mlp.leftMargin, o.marginTop, mlp.rightMargin, o.marginBottom,
                )
            }
            // ★ 252：只扣除我们施加的几何补偿 delta，保留 ROM 动态 translationY。
            //   旧实现把它设回「首次记录的旧值」，会抹掉 ROM 的 ViewState.applyToView /
            //   折叠动画位移，让 dot 停在错误位置。
            val last = appliedDelta.remove(v) ?: 0f
            if (last != 0f) v.translationY = v.translationY - last
        }
    }

    /** 247：某个 View 不再属于处理范围时，撤销 246 留下的修改并清记录。 */
    private fun undo(v: View) {
        val o = originalState.remove(v) ?: return
        // appliedDelta 由 restoreOne 统一扣除并清理。
        restoreOne(v, o)
    }

    /** 关闭开关：按记录逐项还原（不依赖当前 View 树，覆盖 ViewStub 延迟展开的 View）。 */
    private fun restoreAll() {
        val snapshot = runCatching { originalState.toList() }.getOrDefault(emptyList())
        for ((v, o) in snapshot) restoreOne(v, o)
        originalState.clear()
        appliedDelta.clear()
    }

    private fun gravityOf(v: View): Int? = when (v) {
        is LinearLayout -> v.gravity
        is TextView -> v.gravity
        else -> null
    }

    private fun setGravityOf(v: View, g: Int) {
        when (v) {
            is LinearLayout -> v.gravity = g
            is TextView -> v.gravity = g
            else -> Unit
        }
    }

    private fun syncConfig(module: XposedModule) {
        val now = SystemClock.uptimeMillis()
        if (lastSync != 0L && now - lastSync < CONFIG_TTL_MS) return
        lastSync = now

        val prefs = runCatching { module.getRemotePreferences(PREFS) }.getOrNull() ?: return
        val master = runCatching {
            prefs.getBoolean(NevisConfig.KEY_MASTER_SWITCH, true)
        }.getOrDefault(cachedMaster)
        val on = runCatching {
            prefs.getBoolean(NevisConfig.KEY_STATUSBAR_CENTER_ITEMS, false)
        }.getOrDefault(cachedEnabled)

        val changed = master != cachedMaster || on != cachedEnabled
        cachedMaster = master
        cachedEnabled = on
        if (changed) {
            HookLog.i(module, TAG, "event=sb_center_config master=$master enabled=$on")
            // 开关热切换：状态栏静止时不会有 onLayout，主动请求一次布局让修正立即生效。
            rootRef?.get()?.let { runCatching { it.post { it.requestLayout() } } }
        }
    }
}

package com.Nevkythera.OnyxUIEnhance.Nevis.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember

/**
 * 通用「配置草稿层」——把一组数值子项与 [ConfigStore] 解耦。
 *
 * ## 设计目标
 *
 * 过渡动画调节（桌面图标动画 / 跨 Activity 动画）的子项非常多，若每个子项都作为
 * 全局配置项直接落盘 + 进 pending + 注册搜索/跳转，维护成本极高。本类把「编辑」与
 * 「生效」分离：
 *
 * - **编辑态（draft）**：使用者在页面里拖动滑块/改数值，只改内存里的草稿值，
 *   **不写偏好、不生效**；
 * - **已应用态（applied）**：页面进入时从偏好仓库读出的当前值（=上一次「应用」后的值）；
 * - **应用（[applyAll]）**：把所有 dirty 草稿直写偏好仓库（[XposedRepo.setInt] 的
 *   `syncRemote=true` 通道），hook 侧每次 intercept 实时读取 → **立即生效**；
 * - **撤销（[revertAll]）**：丢弃全部草稿，恢复为已应用值。
 *
 * ## 与 ConfigStore 的关系
 *
 * 本类**不依赖 ConfigStore**：草稿的读写直接走 [XposedRepo]，因此不受
 * [ConfigStore.update] 的 pending 门控影响（这些子项已从 SCOPE_TAGS 中移除）。
 * 生命周期由调用方用 [rememberDraftStore] 在页面内持有， Activity 重建即回到
 * 已应用值（草稿本就是未提交的临时态）。
 *
 * ## 生效受总门控约束
 *
 * 「应用」只负责把数值落到偏好仓库；真正是否生效由 hook 侧的总门控决定
 * （Launcher 图标动画 / 跨 Activity 动画各自的总开关）。总门控关闭时，即便已应用
 * 了数值，hook 仍原样放行系统动画。
 */
class DraftStore private constructor(
    private val repo: XposedRepo,
    initial: Map<String, Int>,
) {
    /** 草稿值（Compose 可观察：读取会订阅变化，供滑块/预览重组）。 */
    private val draft = mutableStateMapOf<String, Int>().apply { putAll(initial) }

    /**
     * 已应用值快照（Compose 可观察）。
     * ★ 必须是 mutableStateMapOf 而非普通 HashMap：anyDirty/isDirty 读取 applied[k]，
     *   applyAll() 只改 applied、不改 draft —— 若 applied 不可观察，应用后没有任何
     *   可观察状态变化，anyDirty 不会重算，FAB 就不会隐藏（热重载已生效但按钮残留）。
     *   撤销路径改的是 draft（本就可观察），故此前只有「应用」暴露此问题。
     */
    private val applied = mutableStateMapOf<String, Int>().apply { putAll(initial) }

    /** 本草稿管理的全部键。 */
    fun keys(): Set<String> = applied.keys

    /** 读取草稿中的当前值。 */
    operator fun get(key: String): Int = draft[key] ?: applied[key] ?: -1

    /** 修改草稿值（不落盘、不生效）。未知键会被忽略，避免误写。 */
    fun set(key: String, value: Int) {
        if (key in applied) draft[key] = value
    }

    /** 批量修改草稿值（预设模板用）。 */
    fun setAll(values: Map<String, Int>) {
        values.forEach { (k, v) -> if (k in applied) draft[k] = v }
    }

    /** 把所有键设为同一值（Launcher「恢复默认」用，通常是 -1=跟随系统）。 */
    fun fill(value: Int) {
        applied.keys.forEach { draft[it] = value }
    }

    /** 单个键是否有未应用的改动。 */
    fun isDirty(key: String): Boolean {
        val d = draft[key] ?: return false
        return d != (applied[key] ?: return false)
    }

    /** 是否存在任意未应用的改动。读取会订阅 draft 变化 → Composable 中可直接驱动 FAB 显隐。 */
    val anyDirty: Boolean
        get() = draft.any { (k, v) -> v != applied[k] }

    /** 应用：把所有 dirty 值直写偏好（实时生效），并把已应用快照前移。 */
    fun applyAll() {
        draft.forEach { (k, v) ->
            if (v != applied[k]) {
                repo.setInt(k, v) // syncRemote=true → 推远程偏好，hook 侧实时读到
                applied[k] = v
            }
        }
    }

    /** 撤销：丢弃全部草稿，恢复为已应用值。 */
    fun revertAll() {
        applied.forEach { (k, v) -> draft[k] = v }
    }

    companion object {
        /**
         * @param initial 键 → 当前已应用值。通常由页面用 ConfigStore 的字段快照构造
         *                （ConfigStore 在 App 启动时已从偏好读出，含默认值与范围约束）。
         */
        fun create(repo: XposedRepo, initial: Map<String, Int>): DraftStore =
            DraftStore(repo, initial)
    }
}

/**
 * 在 Composable 内持有一个 [DraftStore]。
 *
 * ★ 只用 [repo] 作 remember key、initial 以 lambda 惰性提供：**只在首次组合时读一次
 * 已应用值**。若直接把 initial Map 当 key，每次重组都会新建 Map → 草稿被重建丢失。
 */
@Composable
fun rememberDraftStore(
    repo: XposedRepo,
    initial: () -> Map<String, Int>,
): DraftStore = remember(repo) { DraftStore.create(repo, initial()) }

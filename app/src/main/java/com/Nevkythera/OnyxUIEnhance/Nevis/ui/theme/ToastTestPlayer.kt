package com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 「M3E Toast 测试」播放引擎（进程级单例）。
 *
 * ## 为什么放在进程级单例（而不是页面 Composable）
 * 调度器挂在进程级 [scope]，与任何 Activity / Composable 生命周期无关 —— 与 [M3eToast] 队列同一思路。
 * 但「退出开发人员选项 Activity」会显式调用 [stop] 终止后续投递（已显示的 toast 不销毁）。
 *
 * ## 三个状态
 * - [Phase.NORMAL]：播放脚本 1~22 行；播放中再次点击 = 从头重播；
 * - [Phase.EGG]：彩蛋，播放脚本 28~56 行。★ 不可被「测试按钮」打断 ——
 *   测试按钮点击在彩蛋期一律 no-op；停止 FAB / 退出 Activity 仍是显式终止通道。
 * - [Phase.EGG_DONE]：彩蛋播完。此后再点测试按钮 → 仅弹「这里什么也没有」；
 *   下次启动应用 [resetForNewLaunch] 复位回 NORMAL。
 *
 * ## 节拍 / 停留（本次调整）
 * - 前三行：**一次性一起显示**，每条仅停留 [FIRST_BATCH_DURATION_MS]=5s；
 * - 第四行起：每条停留 [REST_DURATION_MS]=15s、每隔 [REST_INTERVAL_MS]=4s 显示一条；
 * - 走 M3eToast 的 special 通道（durationMs>0），普通 toast 的 2s/3.5s 不受影响。
 *
 * ## 彩蛋检测起点（本次调整）
 * 一开始连续点击**不触发**；仅当 NORMAL 播放投递到**第 4 条 toast** 时
 * [detectionActive] 才置位，此后 [CLICK_WINDOW_MS] 内累计点击 >= [EGG_CLICK_THRESHOLD]
 * 才触发彩蛋。[detectionActive] 一经置位即保持（重播不清零），直到彩蛋触发或冷启动复位。
 */
object ToastTestPlayer {

    /** 前三行：一起显示，仅停留 5 秒。 */
    private const val FIRST_BATCH_DURATION_MS = 5_000L
    /** 第四行起：单条停留 15 秒。 */
    private const val REST_DURATION_MS = 15_000L
    /** 第四行起：每隔 4 秒显示一条。 */
    private const val REST_INTERVAL_MS = 4_000L
    /** 彩蛋判定窗口：窗口内点击次数 >= [EGG_CLICK_THRESHOLD] 即触发。 */
    private const val CLICK_WINDOW_MS = 3_000L
    private const val EGG_CLICK_THRESHOLD = 4
    /** 「彩蛋播完后再次点击」提示 —— 特殊文案，仅中文、禁止翻译。 */
    private const val NOTHING_TEXT = "这里什么也没有。"

    private enum class Phase { NORMAL, EGG, EGG_DONE }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playJob: Job? = null
    private var phase = Phase.NORMAL
    private val recentClicks = mutableListOf<Long>()
    /** 彩蛋检测是否已激活（NORMAL 播到第 4 条 toast 时置位）。 */
    private var detectionActive = false

    /** Compose 可观察：是否正在播放（停止 FAB 显隐）。暴露 State 供调用方 `by` 委托观察。 */
    private val _playing = mutableStateOf(false)
    val playing: State<Boolean> get() = _playing

    /** 测试按钮点击（全部文案内置为中文常量，不走 string resource，禁止翻译）。 */
    fun onTestClick() {
        when (phase) {
            Phase.EGG -> return // 彩蛋不可被测试按钮打断（重复点击无效）
            Phase.EGG_DONE -> {
                M3eToast.show(NOTHING_TEXT)
                return
            }
            Phase.NORMAL -> {
                // ★ 只有播放到第 4 条 toast（detectionActive）后才开始计数；
                //   一开始连点只是重播 1~22 行，不触发彩蛋。
                if (detectionActive) {
                    val now = System.currentTimeMillis()
                    recentClicks.add(now)
                    recentClicks.removeAll { now - it > CLICK_WINDOW_MS }
                    if (recentClicks.size >= EGG_CLICK_THRESHOLD) {
                        recentClicks.clear()
                        detectionActive = false
                        startSequence(SCRIPT_EGG, Phase.EGG)
                        return
                    }
                }
                // 普通点击（含未激活检测时的连点）：从头重播 1~22 行。
                startSequence(SCRIPT_NORMAL, Phase.NORMAL)
            }
        }
    }

    /**
     * 显式终止播放（停止 FAB 点击 / 退出「开发人员选项」Activity 调用）。
     * ★ 只取消后续投递、隐藏停止 FAB，**不清除已显示的 toast**——它们按各自时长自然消失。
     */
    fun stop() {
        playJob?.cancel()
        playJob = null
        _playing.value = false
        if (phase == Phase.EGG) phase = Phase.EGG_DONE
    }

    /** 应用冷启动复位：回到 NORMAL，等待下一次「下次启动」重新可玩。 */
    fun resetForNewLaunch() {
        playJob?.cancel()
        playJob = null
        phase = Phase.NORMAL
        _playing.value = false
        recentClicks.clear()
        detectionActive = false
    }

    private fun startSequence(lines: List<String>, newPhase: Phase) {
        playJob?.cancel()
        phase = newPhase
        _playing.value = true
        // 重播/切换序列时清掉上一段残留的 special toast，让「重播 1~22」「中断后播彩蛋」干净利落。
        // 注意：退出 Activity 走 stop()，不调用本方法，故不会销毁当前 toast。
        M3eToast.clearSpecial()
        playJob = scope.launch {
            val firstBatch = lines.take(3)
            val rest = lines.drop(3)
            // 前三行：一次性一起显示，停留 5s。
            for (line in firstBatch) {
                M3eToast.showSpecial(line, FIRST_BATCH_DURATION_MS)
            }
            // 与第四行之间间隔 4s（"每隔 4 秒显示一次"）。
            delay(REST_INTERVAL_MS)
            // 第四行起：每条停留 15s、每隔 4s 一条。
            rest.forEachIndexed { index, line ->
                if (!isActive) return@forEachIndexed
                M3eToast.showSpecial(line, REST_DURATION_MS)
                // ★ 第 4 条 toast（rest 的首条，即整体第 4 行）投递后激活彩蛋检测。
                if (index == 0 && newPhase == Phase.NORMAL) {
                    detectionActive = true
                }
                delay(REST_INTERVAL_MS)
            }
            _playing.value = false
            playJob = null
            // NORMAL 播完保持 NORMAL（可再次点击重播）；EGG 播完进入 EGG_DONE。
            if (newPhase == Phase.EGG) phase = Phase.EGG_DONE
        }
    }

    /** 脚本 1~22 行（普通播放）。 */
    private val SCRIPT_NORMAL = listOf(
        "示例文本",
        "tips:“Nevis”这个名字不是随意取的噢，详见“碎碎念”",
        "Warning：以下为同人对话小剧场，与游戏原作无关",
        "以下内容将会泼洒高浓度果葡糖浆。",
        "（简称糖分超标）",
        "介意慎看。",
        "亚斗利：（公認心理师…我的梦想，实现了噢。你看到了吗…佐久良…）",
        "他看了看挂在脖子上的项链，虽然色泽冰冷，却反射着耀眼的光芒。",
        "由尼：亚斗利酱～ 在干嘛呢？",
        "亚斗利：啊啊…没什么。院长，您找我有什么事吗？",
        "由尼：嗯…也没什么啦，只是看到亚斗利酱好像有些什么心事呢。",
        "亚斗利：啊…没…没什么事。",
        "亚斗利：那个…院长。您刚刚是不是又在睡觉了…还没到休息时间呢。",
        "亚斗利：脸蛋都睡出印子了…",
        "由尼：啊！嘿嘿…知道啦！我知道了哒！",
        "（撇了一眼工作桌上的那张名片）",
        "亚斗利：那个院长…今天开过的“地方会议”真顺利呢。",
        "亚斗利：话说，您在会议开始前指的“那个人”…叫“依澄，漂”，对吗？",
        "由尼：啊对对对！就是“那个人”！那个最近超活跃的人！",
        "由尼：他是一名医学研究生噢～很优秀的呢。",
        "亚斗利：这样啊…好厉害。",
        "…",
    )

    /** 脚本 28~56 行（彩蛋）。 */
    private val SCRIPT_EGG = listOf(
        "UNKNOWN STRING",
        "UNKNOWN STRING",
        "UNKNOWN STRING",
        "星漪沫：诶诶居然坏了…大事不好啦云涵酱！快醒醒呐！",
        "云涵：哎哎…疼… 干嘛捏我呐！好疼…发生什么事了…？",
        "云涵：为了叫醒我居然这样不择手段…好可恶…",
        "星漪沫：有个人把我们做的Toast测试弄坏了！！",
        "云涵：这样吗…不对啊…按理来说我们做了防呆设计，不应该坏的啊…",
        "莫非…",
        "云涵：诶…漪沫。有没有可能…这个人类故意弄坏它是想把我们两个人套出来…",
        "云涵：然后偷听我们说话…？",
        "星漪沫：诶…诶？好像…有道理呢。",
        "星漪沫：那他们对示例文本感兴趣嘛？",
        "云涵：啊…这个嘛…我不太清楚呢。",
        "云涵：也许只有他们自己知道吧。",
        "云涵：他们可能没玩过那些游戏…那些游戏实在是太冷门了。",
        "云涵：可能都看不懂吧…",
        "星漪沫：也是呐…",
        "星漪沫：有点热了…云涵酱我们去买冰淇淋吧？",
        "云涵：也是呢…好呀！",
        "星漪沫：诶诶先等等！你的头发乱了！",
        "星漪沫：云涵酱每次睡觉都把头发弄得乱糟糟的…好好玩。",
        "云涵：好了，现在不乱了吧…？",
        "星漪沫：嗯嗯！走吧！",
        "云涵：话说…你想吃什么口味的？抹茶嘛？",
        "星漪沫：是的！",
        "云涵：嘿嘿我就知道！你还是那么爱吃抹茶味的东西…",
        "星漪沫：好啦走啦！要不然要被热死了！",
        "云涵：好好…这就来…",
    )
}

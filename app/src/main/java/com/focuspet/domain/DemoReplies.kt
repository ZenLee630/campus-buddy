package com.focuspet.domain

/**
 * 本地演示回复（预览模式：关闭「使用云端接口」时使用）。
 * 纯函数、无网络、无密钥、无随机数；按关键词返回脚本回复，默认按会话轮次轮换。
 * 对应架构 6.4 与附录 B；演示 / 兜底用，不做语义理解，不冒充大模型。
 */
object DemoReplies {
    private val TIRED = listOf("累", "辛苦", "休息", "困", "好累")
    private val FOCUS = listOf("专注", "复习", "学习", "高数", "考试", "番茄", "写作业")
    private val PRAISE = listOf("夸", "棒", "打气", "加油", "厉害")
    private val ANXIOUS = listOf("焦虑", "紧张", "来不及")
    private val GREET = listOf("你好", "在吗", "嗨")
    private val ASCII_GREET_RE = Regex("^(hi|hello)(\\b|[!！,，。.\\s])", RegexOption.IGNORE_CASE)

    private val DEFAULT_TURNS = listOf(
        "嗯嗯，栗子在听。慢慢说，我陪着你。",
        "我记着呢，你接着说。",
        "累了就歇会儿，我在这儿。",
    )

    fun reply(userText: String, turn: Int = 0, focusMin: Int = 25): String {
        val t = userText.trim()
        val min = focusMin.coerceIn(1, 120)
        return when {
            t.isNotEmpty() && TIRED.any { t.contains(it) } ->
                "辛苦啦。先喝口水、伸个懒腰，我陪你缓一缓。"
            t.isNotEmpty() && FOCUS.any { t.contains(it) } ->
                "那先来一个 $min 分钟的专注番茄吧，我会在计时里陪着你。"
            t.isNotEmpty() && PRAISE.any { t.contains(it) } ->
                "你已经很棒啦，能坐下来开始就已经赢了一半。"
            t.isNotEmpty() && ANXIOUS.any { t.contains(it) } ->
                "别急，我们一件一件来。先深呼吸一下，我陪着你。"
            t.isNotEmpty() && (GREET.any { t.contains(it) } || ASCII_GREET_RE.containsMatchIn(t)) ->
                "我在呀，今天想聊点什么？"
            else -> DEFAULT_TURNS[((turn % DEFAULT_TURNS.size) + DEFAULT_TURNS.size) % DEFAULT_TURNS.size]
        }
    }
}

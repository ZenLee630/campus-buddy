package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DemoReplies 单元测试（v3.2 新增）：预览模式的本地演示回复。
 * 纯函数：关键词匹配（累 / 专注 / 夸 / 焦虑 / 寒暄）、默认轮换、focusMin 注入与越界、空输入兜底、分支优先级。
 */
class DemoRepliesTest {

    private val tiredReply = "辛苦啦。先喝口水、伸个懒腰，我陪你缓一缓。"
    private val praiseReply = "你已经很棒啦，能坐下来开始就已经赢了一半。"
    private val anxiousReply = "别急，我们一件一件来。先深呼吸一下，我陪着你。"
    private val greetReply = "我在呀，今天想聊点什么？"
    private val defaultTurns = listOf(
        "嗯嗯，栗子在听。慢慢说，我陪着你。",
        "我记着呢，你接着说。",
        "累了就歇会儿，我在这儿。",
    )

    private fun focusReply(min: Int) = "那先来一个 $min 分钟的专注番茄吧，我会在计时里陪着你。"

    @Test
    fun reply_tiredKeywords_returnTiredReply() {
        val inputs = listOf(
            "今天有点累",
            "辛苦啦",
            "想休息一下",
            "好困",
            "好累啊",
            "累死了",
            "先休息",
        )
        inputs.forEach { text ->
            assertEquals("「$text」应命中累 / 辛苦 / 休息 / 困", tiredReply, DemoReplies.reply(text))
        }
    }

    @Test
    fun reply_focusKeywords_returnFocusReply_withDefaultFocusMin25() {
        val inputs = listOf(
            "陪我专注",
            "复习高数",
            "开始学习",
            "要考试了",
            "吃个番茄",
            "写作业去",
            "高数好难",
        )
        inputs.forEach { text ->
            assertEquals("「$text」应命中专注 / 复习 / 学习 / 高数 / 考试 / 番茄 / 写作业", focusReply(25), DemoReplies.reply(text))
        }
    }

    @Test
    fun reply_usesFocusMinSetting() {
        assertEquals("focusMin=45 → 文案含 45 分钟", focusReply(45), DemoReplies.reply("陪我专注", focusMin = 45))
        assertTrue("文案应含「45 分钟」", DemoReplies.reply("陪我专注", focusMin = 45).contains("45 分钟"))
        assertEquals("focusMin=25 → 文案含 25 分钟", focusReply(25), DemoReplies.reply("陪我专注", focusMin = 25))
        assertEquals("focusMin=5 → 文案含 5 分钟", focusReply(5), DemoReplies.reply("复习", focusMin = 5))
        assertEquals("turn 不影响专注分支", focusReply(45), DemoReplies.reply("陪我专注", turn = 2, focusMin = 45))
    }

    @Test
    fun reply_praiseKeywords_returnPraiseReply() {
        val inputs = listOf("夸夸我", "你真棒", "给我打气", "加油", "好厉害", "夸一下")
        inputs.forEach { text ->
            assertEquals("「$text」应命中夸 / 棒 / 打气 / 加油 / 厉害", praiseReply, DemoReplies.reply(text))
        }
    }

    @Test
    fun reply_anxiousKeywords_returnAnxiousReply() {
        val inputs = listOf("有点焦虑", "好紧张", "来不及了", "我焦虑死了")
        inputs.forEach { text ->
            assertEquals("「$text」应命中焦虑 / 紧张 / 来不及", anxiousReply, DemoReplies.reply(text))
        }
    }

    @Test
    fun reply_greetingKeywords_ignoreCase() {
        val inputs = listOf("你好", "在吗", "嗨", "hi", "hello", "HI", "Hello!", "Hi there", "HELLO")
        inputs.forEach { text ->
            assertEquals("「$text」应命中寒暄（忽略大小写）", greetReply, DemoReplies.reply(text))
        }
    }

    @Test
    fun reply_default_rotatesByTurn() {
        val input = "今天天气不错"

        assertEquals("turn=0 → 第 1 句", defaultTurns[0], DemoReplies.reply(input, turn = 0))
        assertEquals("turn=1 → 第 2 句", defaultTurns[1], DemoReplies.reply(input, turn = 1))
        assertEquals("turn=2 → 第 3 句", defaultTurns[2], DemoReplies.reply(input, turn = 2))
        assertEquals("turn=3 → 回到第 1 句", defaultTurns[0], DemoReplies.reply(input, turn = 3))
        assertEquals("turn=4 → 第 2 句（按 3 取模）", defaultTurns[1], DemoReplies.reply(input, turn = 4))
    }

    @Test
    fun reply_emptyInput_usesDefaultRotation() {
        assertEquals("空输入 turn=0 → 第 1 句", defaultTurns[0], DemoReplies.reply(""))
        assertEquals("空输入 turn=0 显式传参 → 第 1 句", defaultTurns[0], DemoReplies.reply("", turn = 0))
        assertEquals("纯空白也走默认轮换 → 第 1 句", defaultTurns[0], DemoReplies.reply("   "))
        assertEquals("空输入 turn=1 → 第 2 句", defaultTurns[1], DemoReplies.reply("", turn = 1))
        assertEquals("纯空白 turn=2 → 第 3 句", defaultTurns[2], DemoReplies.reply("   ", turn = 2))
        assertEquals("空输入 turn=3 → 回到第 1 句", defaultTurns[0], DemoReplies.reply("", turn = 3))
    }

    @Test
    fun reply_priority_followsKeywordOrder() {
        // 累在专注之前
        assertEquals(
            "「今天有点累，陪我聊两句」→ 累",
            tiredReply,
            DemoReplies.reply("今天有点累，陪我聊两句"),
        )
        assertEquals(
            "「今天有点累，还想复习高数」→ 累优先于专注",
            tiredReply,
            DemoReplies.reply("今天有点累，还想复习高数"),
        )
        assertEquals(
            "「有点累，夸夸我」→ 累优先于夸",
            tiredReply,
            DemoReplies.reply("有点累，夸夸我"),
        )
        // 专注在夸 / 焦虑 / 寒暄之前
        assertEquals("「陪我专注」→ 专注", focusReply(25), DemoReplies.reply("陪我专注"))
        assertEquals("「夸夸我」→ 夸", praiseReply, DemoReplies.reply("夸夸我"))
        assertEquals(
            "「有点焦虑，但还想复习」→ 专注优先于焦虑",
            focusReply(25),
            DemoReplies.reply("有点焦虑，但还想复习"),
        )
        // 夸在焦虑 / 寒暄之前
        assertEquals(
            "「好紧张，夸夸我」→ 夸优先于焦虑",
            praiseReply,
            DemoReplies.reply("好紧张，夸夸我"),
        )
        // 寒暄在默认之前
        assertEquals("「你好，今天天气不错」→ 寒暄", greetReply, DemoReplies.reply("你好，今天天气不错"))
    }

    @Test
    fun reply_focusMinOutOfRange_isClampedTo1To120() {
        assertEquals("focusMin=0 → 钳到 1", focusReply(1), DemoReplies.reply("陪我专注", focusMin = 0))
        assertEquals("focusMin=-5 → 钳到 1", focusReply(1), DemoReplies.reply("陪我专注", focusMin = -5))
        assertEquals("focusMin=999 → 钳到 120", focusReply(120), DemoReplies.reply("陪我专注", focusMin = 999))
        assertEquals("focusMin=121 → 钳到 120", focusReply(120), DemoReplies.reply("陪我专注", focusMin = 121))

        // 越界时回复仍然合法（非空、带分钟数）
        listOf(0, -1, 999).forEach { min ->
            val reply = DemoReplies.reply("复习", focusMin = min)
            assertTrue("focusMin=$min 的回复不应为空", reply.isNotBlank())
            assertTrue("focusMin=$min 的回复应含「分钟」", reply.contains("分钟"))
        }
    }
}

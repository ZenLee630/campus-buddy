package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ChatLogic 单元测试（v3.2）：system prompt（人设 + 形态 / 活动 / 等级 / 今日完成，无长期记忆）、
 * 上下文裁剪、请求组装、回复与输入截断、错误文案全映射、测试连接消息。
 * 纯字符串规则，不联网、不依赖当前时间（日期标签由调用方传入固定值）。
 */
class ChatLogicTest {

    private val info = ChatStateInfo(
        condition = "充满活力",
        activity = "专注中",
        level = 3,
        expInLevel = 45,
        todayCount = 4,
        todayMinutes = 100,
        todayLabel = "12月22日 · 周二",
    )

    // ---------- buildSystemPrompt ----------

    @Test
    fun buildSystemPrompt_matchesAppendixA2PersonaOpening() {
        val prompt = ChatLogic.buildSystemPrompt(info)

        assertTrue(
            "开头应逐字使用附录 A.2 人设，实际：${prompt.take(100)}",
            prompt.startsWith("你是「栗子」，一只住在大学生手机里的校园桌宠，陪主人专注、学习、聊天。"),
        )
        assertTrue(
            "应含回复风格约束「说话自然、口语、简短（一般 1–3 句）」",
            prompt.contains("说话自然、口语、简短（一般 1–3 句）"),
        )
        assertTrue("应含不列清单 / 不说教 / 不写小作文约束", prompt.contains("不要列清单") && prompt.contains("不要说教"))
        assertTrue("应含不编造约束", prompt.contains("不知道的事就说不知道，不编造"))
        assertTrue("应含状态可轻量引用约束", prompt.contains("可以轻轻引用主人的状态"))
    }

    @Test
    fun buildSystemPrompt_injectsStateSection_andAllFiveLines() {
        val prompt = ChatLogic.buildSystemPrompt(info)

        assertTrue("应含【主人当前状态】标题", prompt.contains("【主人当前状态】"))
        val expectedLines = listOf(
            "- 栗子形态：充满活力（正常 / 充满活力 / 疲惫 / 饥饿）",
            "- 当前活动：专注中（待机 / 专注中 / 已暂停 / 休息中 / 开心）",
            "- 等级：Lv.3（经验 45/100）",
            "- 今日完成：4 个专注番茄，共 100 分钟",
            "- 今天：12月22日 · 周二",
        )
        expectedLines.forEach { line ->
            assertTrue("应含状态行「$line」，实际 prompt：\n$prompt", prompt.contains(line))
        }

        // 状态是现算注入的，不是写死的：换一组值应原样出现
        val other = ChatLogic.buildSystemPrompt(
            ChatStateInfo(
                condition = "饥饿",
                activity = "待机",
                level = 1,
                expInLevel = 0,
                todayCount = 0,
                todayMinutes = 0,
                todayLabel = "1月1日 · 周五",
            ),
        )
        assertTrue(other.contains("- 栗子形态：饥饿（正常 / 充满活力 / 疲惫 / 饥饿）"))
        assertTrue(other.contains("- 当前活动：待机（待机 / 专注中 / 已暂停 / 休息中 / 开心）"))
        assertTrue(other.contains("- 等级：Lv.1（经验 0/100）"))
        assertTrue(other.contains("- 今日完成：0 个专注番茄，共 0 分钟"))
        assertTrue(other.contains("- 今天：1月1日 · 周五"))
    }

    @Test
    fun buildSystemPrompt_endsWithDialogueInstruction_andHasNoMemoryBlock() {
        val prompt = ChatLogic.buildSystemPrompt(info)

        assertTrue("应含【对话】标题", prompt.contains("【对话】"))
        assertTrue(
            "应以【对话】的回复指令收尾",
            prompt.endsWith("下面是最近的对话，请只回复最后一条用户消息。"),
        )
        assertFalse("v3.2 system prompt 不应再出现「长期记忆」", prompt.contains("长期记忆"))
        assertFalse("v3.2 system prompt 不应再出现记忆区块", prompt.contains("记忆"))
    }

    @Test
    fun constants_matchContract() {
        assertEquals("单会话最多保留 200 条", 200L, ChatLogic.MAX_MESSAGES.toLong())
        assertEquals("上下文最近 12 条", 12L, ChatLogic.CONTEXT_MESSAGES.toLong())
        assertEquals("上下文总字数上限 3000", 3000L, ChatLogic.CONTEXT_CHARS.toLong())
        assertEquals("单条用户输入上限 500 字", 500L, ChatLogic.USER_TEXT_MAX_LEN.toLong())
        assertEquals("回复截断上限 2000 字", 2000L, ChatLogic.REPLY_MAX_LEN.toLong())
        assertEquals("max_tokens 260", 260L, ChatLogic.CHAT_MAX_TOKENS.toLong())
        assertEquals("temperature 0.85", 0.85, ChatLogic.CHAT_TEMPERATURE, 0.0)
        assertEquals("聊天超时 20s", 20_000L, ChatLogic.CHAT_TIMEOUT_MS)
        assertEquals("测试连接超时 15s", 15_000L, ChatLogic.TEST_TIMEOUT_MS)
    }

    @Test
    fun missingKeyMessage_mentionsAiChatSettingAndPreviewFallback() {
        val msg = ChatLogic.MISSING_KEY_MESSAGE

        assertTrue("MISSING_KEY_MESSAGE 应非空", msg.isNotBlank())
        assertTrue("应含「AI 聊天」引导，实际：$msg", msg.contains("AI 聊天"))
        assertTrue("应引导去「设置」", msg.contains("设置"))
        assertTrue("应提示可关掉「使用云端接口」", msg.contains("使用云端接口"))
        assertTrue("应提示可用本地演示回复", msg.contains("本地演示回复"))
    }

    // ---------- cleanHistory ----------

    @Test
    fun cleanHistory_keepsOnlyLast12Messages() {
        val history = (1..15).map { i ->
            ChatTurn(role = if (i % 2 == 1) "user" else "assistant", text = "消息$i")
        }
        val cleaned = ChatLogic.cleanHistory(history)

        assertEquals("最多保留最近 12 条", 12, cleaned.size)
        assertEquals("保留的是最后 12 条，顺序不变", history.takeLast(12), cleaned)
        assertEquals("第一条应是原第 4 条", "消息4", cleaned.first().text)
        assertEquals("最后一条应是原第 15 条", "消息15", cleaned.last().text)
    }

    @Test
    fun cleanHistory_keepsAllWhenWithinLimits() {
        val short = listOf(
            ChatTurn("user", "你好"),
            ChatTurn("assistant", "我在呀，今天想聊点什么？"),
            ChatTurn("user", "今天有点累"),
        )
        assertEquals("≤12 条且 ≤3000 字应原样保留", short, ChatLogic.cleanHistory(short))
        assertTrue("空历史返回空列表", ChatLogic.cleanHistory(emptyList()).isEmpty())

        val exactly12 = (0 until 12).map { i ->
            ChatTurn(role = if (i % 2 == 0) "user" else "assistant", text = "第${i}条")
        }
        assertEquals("恰好 12 条不裁剪", exactly12, ChatLogic.cleanHistory(exactly12))
    }

    @Test
    fun cleanHistory_dropsEarliestWhenTotalCharsExceed3000() {
        // 13 条 × 300 字：先取最近 12 条 = 3600 字，再从最早丢 2 条 → 10 条 = 3000 字（正好不超）
        val turns = (0..12).map { i ->
            ChatTurn(
                role = if (i % 2 == 0) "user" else "assistant",
                text = "第${i}条-".padEnd(300, '字'),
            )
        }
        val cleaned = ChatLogic.cleanHistory(turns)

        assertEquals("3600 字超限 → 从最早丢 2 条后剩 10 条", 10, cleaned.size)
        assertEquals("保留的是原第 3..12 条", turns.subList(3, 13), cleaned)
        assertEquals("首条应是原第 3 条", turns[3].text, cleaned.first().text)
        assertEquals("末条应是原第 12 条", turns[12].text, cleaned.last().text)
        assertTrue("裁剪后总字数不超过 3000", cleaned.sumOf { it.text.length } <= ChatLogic.CONTEXT_CHARS)
    }

    @Test
    fun cleanHistory_exactCharBoundary_3000Kept_3001DropsEarliest() {
        // 12 条 × 250 字 = 3000：恰好不超，全部保留
        val exact = (0 until 12).map { i ->
            ChatTurn(role = if (i % 2 == 0) "user" else "assistant", text = "字".repeat(250))
        }
        assertEquals("总字数恰好 3000 不丢消息", 12, ChatLogic.cleanHistory(exact).size)

        // 首条 251 字 + 其余 11 条 × 250 = 3001：丢最早 1 条 → 11 条
        val over = listOf(
            ChatTurn("user", "字".repeat(251)),
        ) + (1 until 12).map { i ->
            ChatTurn(role = if (i % 2 == 0) "user" else "assistant", text = "字".repeat(250))
        }
        val cleaned = ChatLogic.cleanHistory(over)
        assertEquals("3001 字 → 丢最早 1 条", 11, cleaned.size)
        assertEquals("保留原第 2..12 条", over.drop(1), cleaned)
        assertTrue("裁剪后总字数不超过 3000", cleaned.sumOf { it.text.length } <= ChatLogic.CONTEXT_CHARS)
    }

    @Test
    fun cleanHistory_alwaysKeepsAtLeastTheLastMessage() {
        // 3 条各 2000 字：总 6000 字，只能一路丢到只剩最后一条
        val three = listOf(
            ChatTurn("user", "字".repeat(2000)),
            ChatTurn("assistant", "字".repeat(2000)),
            ChatTurn("user", "字".repeat(2000)),
        )
        val cleaned = ChatLogic.cleanHistory(three)
        assertEquals("再超限也至少保留最后 1 条", 1, cleaned.size)
        assertEquals("保留的是最后一条", three.last(), cleaned.single())

        // 单条自身就超 3000：不能丢，仍保留
        val singleHuge = listOf(ChatTurn("user", "字".repeat(5000)))
        assertEquals("单条超 3000 字也保留最后一条", singleHuge, ChatLogic.cleanHistory(singleHuge))
    }

    // ---------- buildApiMessages ----------

    @Test
    fun buildApiMessages_hasSystemFirst_andMapsRoles() {
        val history = listOf(
            ChatTurn("user", "你好"),
            ChatTurn("assistant", "嗨，今天过得怎么样？"),
            ChatTurn("user", "今天有点累，陪我聊两句"),
        )

        val messages = ChatLogic.buildApiMessages(info, history)

        assertEquals("1 条 system + 3 条历史", 4, messages.size)
        assertEquals("第一条是 system", "system", messages[0].role)
        assertEquals("system 内容应等于 buildSystemPrompt", ChatLogic.buildSystemPrompt(info), messages[0].content)
        assertEquals(
            "历史角色映射：user → user，assistant → assistant",
            listOf("user", "assistant", "user"),
            messages.drop(1).map { it.role },
        )
        assertEquals(
            "历史内容与顺序不变",
            listOf("你好", "嗨，今天过得怎么样？", "今天有点累，陪我聊两句"),
            messages.drop(1).map { it.content },
        )
    }

    @Test
    fun buildApiMessages_withoutHistory_isJustSystem() {
        val messages = ChatLogic.buildApiMessages(info, emptyList())

        assertEquals("没有历史时只有 system", 1, messages.size)
        assertEquals("system", messages.single().role)
        assertEquals(ChatLogic.buildSystemPrompt(info), messages.single().content)
    }

    @Test
    fun buildApiMessages_appliesHistoryCleaningBeforeSending() {
        val history = (1..15).map { i ->
            ChatTurn(role = if (i % 2 == 1) "user" else "assistant", text = "消息$i")
        }
        val messages = ChatLogic.buildApiMessages(info, history)

        assertEquals("1 条 system + 最近 12 条历史", 13, messages.size)
        assertEquals(
            "只发送最后 12 条（消息 4..15）",
            (4..15).map { "消息$it" },
            messages.drop(1).map { it.content },
        )
        assertEquals(
            "角色映射正确（user/assistant）",
            (4..15).map { if (it % 2 == 0) "assistant" else "user" },
            messages.drop(1).map { it.role },
        )
    }

    @Test
    fun buildApiMessages_truncatesOverlongContextTo3000Chars() {
        val turns = (0..12).map { i ->
            ChatTurn(role = if (i % 2 == 0) "user" else "assistant", text = "第${i}条-".padEnd(300, '字'))
        }
        val messages = ChatLogic.buildApiMessages(info, turns)

        assertEquals("1 条 system + 裁剪后的 10 条", 11, messages.size)
        assertEquals("保留原第 3..12 条", turns.subList(3, 13).map { it.text }, messages.drop(1).map { it.content })
        assertEquals(
            "上下文总字数 = 3000（上限内）",
            ChatLogic.CONTEXT_CHARS,
            messages.drop(1).sumOf { it.content.length },
        )
    }

    // ---------- normalizeUserText / truncateReply ----------

    @Test
    fun normalizeUserText_trimsAndLimitsTo500() {
        assertEquals("首尾空白应去掉", "今天有点累", ChatLogic.normalizeUserText("  今天有点累  "))
        assertEquals("换行与制表符也 trim", "你好", ChatLogic.normalizeUserText("\n\t你好\t\n"))
        assertEquals("空串 → 空串", "", ChatLogic.normalizeUserText(""))
        assertEquals("纯空白 → 空串", "", ChatLogic.normalizeUserText("   \n\t "))

        val exact500 = "字".repeat(500)
        assertEquals("恰好 500 字不截断", exact500, ChatLogic.normalizeUserText(exact500))
        assertEquals("501 字截到 500", 500, ChatLogic.normalizeUserText("字".repeat(501)).length)
        assertEquals("超长内容取前 500 字", exact500, ChatLogic.normalizeUserText("字".repeat(501)))
        assertEquals(
            "先 trim 再截断：首尾空白不占 500 额度",
            exact500,
            ChatLogic.normalizeUserText("  " + exact500 + "  "),
        )
    }

    @Test
    fun truncateReply_trimsAndLimitsTo2000() {
        assertEquals("首尾空白应去掉", "辛苦啦。", ChatLogic.truncateReply("  辛苦啦。  "))
        assertEquals("空串 → 空串", "", ChatLogic.truncateReply(""))
        assertEquals("纯空白 → 空串", "", ChatLogic.truncateReply("   \n "))

        val exact2000 = "字".repeat(2000)
        assertEquals("恰好 2000 字不截断", exact2000, ChatLogic.truncateReply(exact2000))
        assertEquals("2001 字截到 2000", 2000, ChatLogic.truncateReply("字".repeat(2001)).length)
        assertEquals("超长回复取前 2000 字", exact2000, ChatLogic.truncateReply("字".repeat(2500)))
        assertEquals(
            "先 trim 再截断：首尾空白不占 2000 额度",
            exact2000,
            ChatLogic.truncateReply("  " + exact2000 + "  "),
        )
    }

    // ---------- friendlyError 全映射 ----------

    private fun assertError(raw: String?, expected: String) {
        assertEquals("raw=${raw?.let { "「$it」" } ?: "null"} 的错误文案", expected, ChatLogic.friendlyError(raw))
    }

    @Test
    fun friendlyError_mapsAuthAndBalance() {
        val auth = "密钥无效或没有权限，去「设置 → AI 聊天」检查一下"
        assertError("HTTP 401", auth)
        assertError("HTTP 403", auth)
        assertError("HTTP 402", "账户余额不足，先换个密钥或稍后再试")
    }

    @Test
    fun friendlyError_mapsNotFoundRateLimitAndServer() {
        assertError("HTTP 404", "接口地址不对，或模型名不存在，检查一下设置")
        assertError("HTTP 429", "请求太频繁或额度受限，缓一会儿再试")
        assertError("HTTP 500", "服务返回异常（HTTP 500），稍后再试")
        assertError("HTTP 503", "服务返回异常（HTTP 503），稍后再试")
        assertError("HTTP 400", "服务返回异常（HTTP 400），稍后再试")
    }

    @Test
    fun friendlyError_mapsTimeouts() {
        assertError("TIMEOUT_20", "连接超时（20 秒），检查网络后再试")
        assertError("TIMEOUT_15", "连接超时（15 秒），检查网络后再试")
        assertError("TIMEOUT", "连接超时，检查网络后再试")
    }

    @Test
    fun friendlyError_mapsNetworkFormatAndUnknown() {
        assertError("NETWORK", "网络不通，或接口不允许访问")
        assertError("FORMAT", "返回格式异常，稍后再试")
        assertError("UNKNOWN", "连接失败，稍后再试")
        assertError("SOMETHING_ELSE", "连接失败，稍后再试")
    }

    @Test
    fun friendlyError_mapsNoKeyAndBlank() {
        assertError("NO_KEY", ChatLogic.MISSING_KEY_MESSAGE)
        assertError(null, "连接失败，稍后再试")
        assertError("", "连接失败，稍后再试")
        assertError("   ", "连接失败，稍后再试")
    }

    // ---------- testMessages ----------

    @Test
    fun testMessages_returnsSystemAndPing() {
        val messages = ChatLogic.testMessages()

        assertEquals("测试连接请求固定 2 条", 2, messages.size)
        assertEquals("第一条是 system", "system", messages[0].role)
        assertEquals("system 文案固定", "你是一个连接测试助手，只需回复 OK。", messages[0].content)
        assertEquals("第二条是 user", "user", messages[1].role)
        assertEquals("user 发 ping", "ping", messages[1].content)
    }
}

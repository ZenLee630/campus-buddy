package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ChatStoreCodec 单元测试（v3.2 新增）：聊天记录文件 `files/chat/history.json` 的编解码、
 * 损坏 JSON / 版本校验、未知字段忽略、sanitize 过滤 / 排序 / id 重建、trim 200 上限、空会话可读。
 */
class ChatStoreCodecTest {

    // ---------- encode / decode 往返 ----------

    @Test
    fun encodeDecode_roundTripsMessages() {
        val messages = listOf(
            ChatMessage(id = 1L, role = "user", text = "今天有点累，陪我聊两句", ts = 1_000L),
            ChatMessage(id = 2L, role = "assistant", text = "辛苦啦。先喝口水、伸个懒腰，我陪你缓一缓。", ts = 2_000L),
            ChatMessage(id = 3L, role = "user", text = "我待会儿还有一节高数要复习", ts = 3_000L),
            ChatMessage(id = 4L, role = "assistant", text = "那先来一个 25 分钟的专注番茄吧，我会在计时里陪着你。", ts = 4_000L),
        )

        val text = ChatStoreCodec.encode(messages, updatedAt = 5_000L)
        val decoded = ChatStoreCodec.decode(text)

        assertEquals("encode → decode 应还原消息（id / role / text / ts）", messages, decoded)
        assertEquals("顺序保持", listOf("user", "assistant", "user", "assistant"), decoded.map { it.role })
        assertEquals("ts 保持", listOf(1_000L, 2_000L, 3_000L, 4_000L), decoded.map { it.ts })
    }

    @Test
    fun encode_containsVersionUpdatedAtAndMessages_andNoIntent() {
        val text = ChatStoreCodec.encode(
            messages = listOf(
                ChatMessage(id = 1L, role = "user", text = "今天有点累", ts = 1_000L),
                ChatMessage(id = 2L, role = "assistant", text = "辛苦啦。", ts = 2_000L),
            ),
            updatedAt = 1_790_000_000_000L,
        )

        assertTrue("应包含 version 1，实际：${text.take(120)}", text.contains("\"version\": 1"))
        assertTrue("应包含 updatedAt", text.contains("\"updatedAt\": 1790000000000"))
        assertTrue("应包含 messages 数组", text.contains("\"messages\""))
        assertTrue("应写入 role=user", text.contains("\"role\": \"user\""))
        assertTrue("应写入 role=assistant", text.contains("\"role\": \"assistant\""))
        assertTrue("应写入 text", text.contains("\"text\": \"今天有点累\""))
        assertTrue("应写入 ts", text.contains("\"ts\": 1000"))
        assertFalse("不应写 intent 之类的旧字段", text.contains("intent"))
        assertTrue("应是 JSON 对象", text.trim().startsWith("{") && text.trim().endsWith("}"))
    }

    @Test
    fun encodeEmptyConversation_roundTripsToEmpty_andKeepsVersion() {
        val text = ChatStoreCodec.encode(emptyList(), updatedAt = 1_790_000_000_000L)

        assertTrue("空会话仍保留 version 1", text.contains("\"version\": 1"))
        assertTrue("空会话仍保留 updatedAt", text.contains("\"updatedAt\": 1790000000000"))
        assertTrue("清空后的空会话应可读回空列表", ChatStoreCodec.decode(text).isEmpty())
    }

    // ---------- decode 的边界与异常 ----------

    @Test
    fun decode_emptyInput_returnsEmptyList() {
        assertTrue("空串 → 空表", ChatStoreCodec.decode("").isEmpty())
        assertTrue("纯空白 → 空表", ChatStoreCodec.decode("   \n\t ").isEmpty())
    }

    @Test
    fun decode_malformedJson_throwsIllegalArgumentExceptionWithChineseReason() {
        listOf(
            "这不是 JSON",
            """{ "version": 1, "messages": }""",
            "[]",
            "null",
            """{"version":1,"messages":"not-an-array"}""",
        ).forEach { bad ->
            val e = assertThrows("坏 JSON / 坏结构应抛 IllegalArgumentException：$bad", IllegalArgumentException::class.java) {
                ChatStoreCodec.decode(bad)
            }
            val msg = e.message.orEmpty()
            assertTrue("异常消息应非空", msg.isNotBlank())
            assertTrue("异常消息应是可读中文，实际：$msg", msg.any { it.code in 0x4E00..0x9FFF })
            assertTrue("异常消息应说明格式不对，实际：$msg", msg.contains("格式不对"))
        }
    }

    @Test
    fun decode_unsupportedVersion_throwsIllegalArgumentExceptionWithChineseReason() {
        listOf(0, 2, 99).forEach { version ->
            val e = assertThrows(
                "version=$version 应被拒绝",
                IllegalArgumentException::class.java,
            ) { ChatStoreCodec.decode("""{"version":$version,"updatedAt":0,"messages":[]}""") }
            val msg = e.message.orEmpty()
            assertTrue("异常消息应含「版本」，实际：$msg", msg.contains("版本"))
            assertTrue("异常消息应含不支持的版本号 $version，实际：$msg", msg.contains(version.toString()))
            assertTrue("异常消息应是可读中文，实际：$msg", msg.any { it.code in 0x4E00..0x9FFF })
        }
    }

    @Test
    fun decode_ignoresUnknownFields() {
        val json = """
            {
              "version": 1,
              "updatedAt": 2000,
              "extra": "ignored",
              "messages": [
                {"id": 1, "role": "user", "text": "你好", "ts": 1000, "intent": "写作业", "name": "x"},
                {"id": 2, "role": "assistant", "text": "我在呀", "ts": 1500, "extra": 1}
              ]
            }
        """.trimIndent()

        val messages = ChatStoreCodec.decode(json)

        assertEquals("旧 / 未知字段不应导致失败", 2, messages.size)
        assertEquals("内容保留", listOf("你好", "我在呀"), messages.map { it.text })
        assertEquals("角色保留", listOf("user", "assistant"), messages.map { it.role })
        assertEquals("id 重建为 1..2", listOf(1L, 2L), messages.map { it.id })
        assertEquals("ts 保留", listOf(1000L, 1500L), messages.map { it.ts })
    }

    @Test
    fun decode_rebuildsIdsToSequential() {
        val json = """
            {
              "version": 1,
              "updatedAt": 3000,
              "messages": [
                {"id": 10, "role": "user", "text": "第一句", "ts": 1000},
                {"id": 20, "role": "assistant", "text": "第二句", "ts": 2000},
                {"id": 10, "role": "user", "text": "第三句", "ts": 3000}
              ]
            }
        """.trimIndent()

        val messages = ChatStoreCodec.decode(json)

        assertEquals("decode 后 id 重建为 1..n 递增", listOf(1L, 2L, 3L), messages.map { it.id })
        assertEquals("内容顺序保留", listOf("第一句", "第二句", "第三句"), messages.map { it.text })
        assertEquals("ts 保留", listOf(1000L, 2000L, 3000L), messages.map { it.ts })
    }

    // ---------- sanitize ----------

    @Test
    fun sanitize_filtersInvalidRoleAndEmptyText() {
        val raw = listOf(
            ChatMessage(id = 1L, role = "user", text = "保留用户", ts = 1_000L),
            ChatMessage(id = 2L, role = "assistant", text = "保留栗子", ts = 2_000L),
            ChatMessage(id = 3L, role = "system", text = "系统消息应被过滤", ts = 3_000L),
            ChatMessage(id = 4L, role = "tool", text = "工具消息应被过滤", ts = 4_000L),
            ChatMessage(id = 5L, role = "USER", text = "角色大小写不对应被过滤", ts = 5_000L),
            ChatMessage(id = 6L, role = "user", text = "", ts = 6_000L),
            ChatMessage(id = 7L, role = "assistant", text = "   ", ts = 7_000L),
        )

        val clean = ChatStoreCodec.sanitize(raw)

        assertEquals("只留 role∈{user,assistant} 且 text 非空", listOf("保留用户", "保留栗子"), clean.map { it.text })
        assertEquals("有效消息只剩 2 条", 2, clean.size)
        assertEquals("角色保留", listOf("user", "assistant"), clean.map { it.role })
        assertEquals("id 重建为 1..2", listOf(1L, 2L), clean.map { it.id })
        assertEquals("ts 保留", listOf(1_000L, 2_000L), clean.map { it.ts })
    }

    @Test
    fun sanitize_sortsByTsThenId_andRebuildsIds() {
        // ts 顺序与输入顺序不同；ts 相同时按原 id 升序
        val raw = listOf(
            ChatMessage(id = 9L, role = "user", text = "c", ts = 300L),
            ChatMessage(id = 5L, role = "user", text = "a", ts = 100L),
            ChatMessage(id = 7L, role = "assistant", text = "b-late", ts = 200L),
            ChatMessage(id = 3L, role = "user", text = "b-early", ts = 200L),
        )

        val clean = ChatStoreCodec.sanitize(raw)

        assertEquals("按 (ts, id) 升序排列", listOf("a", "b-early", "b-late", "c"), clean.map { it.text })
        assertEquals("id 按新顺序重建为 1..4", listOf(1L, 2L, 3L, 4L), clean.map { it.id })
        assertEquals("ts 随原消息保留", listOf(100L, 200L, 200L, 300L), clean.map { it.ts })
        assertEquals("role 随原消息保留", listOf("user", "user", "assistant", "user"), clean.map { it.role })
        assertEquals("空列表 sanitize 后仍为空", emptyList<ChatMessage>(), ChatStoreCodec.sanitize(emptyList()))
    }

    // ---------- trim ----------

    @Test
    fun trim_keepsLatest200_andDropsOldest() {
        val all = (1..205).map { i ->
            ChatMessage(
                id = i.toLong(),
                role = if (i % 2 == 1) "user" else "assistant",
                text = "消息$i",
                ts = i * 1_000L,
            )
        }

        val trimmed = ChatStoreCodec.trim(all)

        assertEquals("默认保留最近 200 条", 200, trimmed.size)
        assertEquals("默认上限与 ChatLogic.MAX_MESSAGES 一致", ChatLogic.MAX_MESSAGES, trimmed.size)
        assertEquals("丢最早 5 条，保留消息 6..205", (6..205).map { "消息$it" }, trimmed.map { it.text })
        assertEquals("最新一条在最后", "消息205", trimmed.last().text)
        assertEquals("id 按保留结果重建为 1..200", (1L..200L).toList(), trimmed.map { it.id })
        assertEquals("ts 保留", (6..205).map { it * 1_000L }, trimmed.map { it.ts })
    }

    @Test
    fun trim_customMax_keepsLatest_andRebuildsIds() {
        val three = listOf(
            ChatMessage(id = 1L, role = "user", text = "一", ts = 1_000L),
            ChatMessage(id = 2L, role = "assistant", text = "二", ts = 2_000L),
            ChatMessage(id = 3L, role = "user", text = "三", ts = 3_000L),
        )

        val max2 = ChatStoreCodec.trim(three, max = 2)
        assertEquals("max=2 保留最近 2 条", listOf("二", "三"), max2.map { it.text })
        assertEquals("max=2 时 id 重建为 1..2", listOf(1L, 2L), max2.map { it.id })

        val max10 = ChatStoreCodec.trim(three, max = 10)
        assertEquals("max 大于条数时全部保留", listOf("一", "二", "三"), max10.map { it.text })
        assertEquals("id 仍重建为 1..3", listOf(1L, 2L, 3L), max10.map { it.id })

        val max1 = ChatStoreCodec.trim(three, max = 1)
        assertEquals("max=1 只留最新一条", "三", max1.single().text)
        assertEquals("max=1 时 id 重建为 1", 1L, max1.single().id)

        assertTrue("空列表 trim 后仍为空", ChatStoreCodec.trim(emptyList()).isEmpty())
    }
}

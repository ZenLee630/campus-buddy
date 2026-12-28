package com.focuspet.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 聊天记录文件 `files/chat/history.json` 的编解码（纯 Kotlin，单测覆盖）。
 * 聊天记录不入库：不写 Room，独立本机文件；不进备份、不被清除数据清掉。
 */
object ChatStoreCodec {
    const val VERSION = 1

    @Serializable
    data class StoreFile(
        val version: Int = VERSION,
        val updatedAt: Long = 0L,
        val messages: List<StoredMessage> = emptyList(),
    )

    @Serializable
    data class StoredMessage(
        val id: Long = 0L,
        val role: String = "user",
        val text: String = "",
        val ts: Long = 0L,
    )

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /** 编码：只写合法消息（过滤无效 role / 空文本、排序、重建 id），便于文件自描述。 */
    fun encode(messages: List<ChatMessage>, updatedAt: Long): String {
        val clean = sanitize(messages)
        val file = StoreFile(
            version = VERSION,
            updatedAt = updatedAt,
            messages = clean.map { StoredMessage(it.id, it.role, it.text, it.ts) },
        )
        return json.encodeToString(StoreFile.serializer(), file)
    }

    /**
     * 解码：空串 → 空列表；坏 JSON / 版本不支持 / 结构异常 → 抛 IllegalArgumentException（中文原因），
     * 由 FileChatStore 捕获后改名留证并从空会话开始。
     */
    fun decode(text: String): List<ChatMessage> {
        if (text.isBlank()) return emptyList()
        val file = runCatching { json.decodeFromString(StoreFile.serializer(), text) }
            .getOrElse { throw IllegalArgumentException("聊天记录文件格式不对：${it.message?.take(80) ?: "解析失败"}") }
        require(file.version == VERSION) { "不支持的聊天记录版本：${file.version}（当前 $VERSION）" }
        return sanitize(file.messages.map { ChatMessage(it.id, it.role, it.text, it.ts) })
    }

    /** 只留 role ∈ {user, assistant} 且 text 非空；按 (ts, id) 排序；id 统一重建为 1..n 递增。 */
    fun sanitize(messages: List<ChatMessage>): List<ChatMessage> {
        val valid = messages
            .filter { (it.role == "user" || it.role == "assistant") && it.text.isNotBlank() }
            .sortedWith(compareBy<ChatMessage> { it.ts }.thenBy { it.id })
        return valid.mapIndexed { i, m -> m.copy(id = (i + 1).toLong(), text = m.text.trim()) }
    }

    /** 保留最近 max 条（超出丢最早）。 */
    fun trim(messages: List<ChatMessage>, max: Int = ChatLogic.MAX_MESSAGES): List<ChatMessage> {
        if (max <= 0) return emptyList()
        val clean = sanitize(messages)
        return if (clean.size <= max) clean else clean.takeLast(max).mapIndexed { i, m -> m.copy(id = (i + 1).toLong()) }
    }
}

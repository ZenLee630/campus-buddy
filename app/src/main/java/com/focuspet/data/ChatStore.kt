package com.focuspet.data

import android.content.Context
import com.focuspet.domain.ChatMessage
import com.focuspet.domain.ChatStoreCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 聊天记录存取接口（不入库：不写 Room，独立本机文件 `files/chat/history.json`）。
 * 不进备份、不被「清除数据」清掉；清空对话只清它。
 */
interface ChatStore {
    suspend fun load(): List<ChatMessage>
    suspend fun save(messages: List<ChatMessage>, updatedAt: Long)
    suspend fun clear()
}

/**
 * 文件读写辅助（FileChatStore 与 Room v1→v2 迁移共用）。
 * 写：同目录 tmp → 原子替换（失败回退直写）；读：不存在 / 失败 → 空；解析失败 → 改名 `history.corrupt.json` 留证后从空会话开始。
 */
object ChatHistoryFiles {
    fun read(file: File): List<ChatMessage> {
        if (!file.exists()) return emptyList()
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        return runCatching { ChatStoreCodec.decode(text) }.getOrElse {
            runCatching {
                val bad = File(file.parentFile, "history.corrupt.json")
                if (bad.exists()) bad.delete()
                file.copyTo(bad, overwrite = true)
                file.delete()
            }
            emptyList()
        }
    }

    fun write(file: File, messages: List<ChatMessage>, updatedAt: Long) {
        val dir = file.parentFile
        if (dir != null && !dir.exists()) dir.mkdirs()
        val text = ChatStoreCodec.encode(messages, updatedAt)
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        val moved = runCatching {
            Files.move(
                tmp.toPath(), file.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
            )
            true
        }.getOrDefault(false)
        if (!moved) {
            runCatching {
                if (file.exists()) file.delete()
                if (!tmp.renameTo(file)) {
                    file.writeText(text, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }
}

/** 本机文件实现的聊天记录存储（应用私有目录）。 */
class FileChatStore(
    context: Context,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ChatStore {
    private val file: File = File(File(context.applicationContext.filesDir, "chat"), "history.json")

    override suspend fun load(): List<ChatMessage> = withContext(Dispatchers.IO) { ChatHistoryFiles.read(file) }

    override suspend fun save(messages: List<ChatMessage>, updatedAt: Long) = withContext(Dispatchers.IO) {
        ChatHistoryFiles.write(file, ChatStoreCodec.trim(messages), updatedAt)
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        ChatHistoryFiles.write(file, emptyList(), clock())
    }
}

package com.focuspet.data

import com.focuspet.domain.ApiMessage
import com.focuspet.domain.ChatConfig
import com.focuspet.domain.ChatLogic
import com.focuspet.domain.PersonaRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * 聊天接口的原始错误码（中文短句由 ChatLogic.friendlyError 统一生成，对应架构附录 A.4）。
 * raw：HTTP 401/403/402/404/429/其它 nnn、TIMEOUT_20/TIMEOUT_15、NETWORK、FORMAT、NO_KEY。
 */
class ChatApiException(message: String) : Exception(message)

interface ChatApi {
    suspend fun complete(
        config: ChatConfig,
        messages: List<ApiMessage>,
        maxTokens: Int = ChatLogic.CHAT_MAX_TOKENS,
        temperature: Double = ChatLogic.CHAT_TEMPERATURE,
        timeoutMs: Long = ChatLogic.CHAT_TIMEOUT_MS,
    ): String
}

/**
 * OpenAI 兼容的 chat/completions 客户端（只用 HttpURLConnection + kotlinx.serialization，不引 OkHttp/Retrofit）。
 * 只有聊天模块会用到网络；这是「除聊天外不联网」硬约束的例外；不打印 / 不持久化密钥与消息。
 */
class OpenAiChatApi : ChatApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun complete(
        config: ChatConfig,
        messages: List<ApiMessage>,
        maxTokens: Int,
        temperature: Double,
        timeoutMs: Long,
    ): String = withContext(Dispatchers.IO) {
        val key = config.apiKey.trim()
        val endpoint = config.endpoint.trim().ifEmpty { PersonaRules.DEFAULT_ENDPOINT }
        val model = PersonaRules.normalizeModel(config.model)
        if (key.isEmpty()) throw ChatApiException("NO_KEY")

        val payload = buildJsonObject {
            put("model", model)
            put("messages", buildJsonArray {
                messages.forEach { m ->
                    add(buildJsonObject {
                        put("role", m.role)
                        put("content", m.content)
                    })
                }
            })
            put("max_tokens", maxTokens)
            put("temperature", temperature)
            put("stream", false)
        }.toString()

        val conn = runCatching { URL(endpoint).openConnection() as HttpURLConnection }
            .getOrElse { throw ChatApiException("NETWORK") }
        conn.apply {
            requestMethod = "POST"
            connectTimeout = minOf(timeoutMs, 10_000L).toInt()
            readTimeout = timeoutMs.toInt()
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw ChatApiException("HTTP $code")
            val root = runCatching { json.parseToJsonElement(body).jsonObject }
                .getOrElse { throw ChatApiException("FORMAT") }
            val content = runCatching {
                root["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.contentOrNull
            }.getOrNull()
            if (content.isNullOrBlank()) throw ChatApiException("FORMAT")
            content
        } catch (e: ChatApiException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw ChatApiException("TIMEOUT_${timeoutMs / 1000}")
        } catch (e: IOException) {
            throw ChatApiException("NETWORK")
        } catch (e: Exception) {
            throw ChatApiException("UNKNOWN")
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}

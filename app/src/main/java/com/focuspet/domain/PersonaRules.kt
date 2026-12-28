package com.focuspet.domain

import java.net.URI

/** 人格模型（聊天）配置校验与展示（纯 Kotlin，单测覆盖）。 */
object PersonaRules {
    const val DEFAULT_ENDPOINT = "https://api.deepseek.com/chat/completions"
    const val DEFAULT_MODEL = "deepseek-chat"

    /** 本机 / 模拟器调试地址的 host 白名单（精确匹配，不做前缀匹配）。 */
    private val LOCAL_HTTP_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

    /**
     * 接口地址只接受 https；本机 / 模拟器调试地址放行 http。返回 null 表示不合法。
     * 用 URI 解析后按 scheme + host 精确判断，避免 `http://localhost.evil.com` 这类前缀伪装被放行。
     */
    fun normalizeEndpoint(raw: String?): String? {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty()) return DEFAULT_ENDPOINT
        val uri = runCatching { URI(u) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase()
        return when {
            scheme == "https" && host != null -> u
            scheme == "http" && host in LOCAL_HTTP_HOSTS -> u
            else -> null
        }
    }

    /** 密钥校验：null = 通过；否则返回给用户看的原因。 */
    fun validateKey(key: String?): String? {
        val k = key?.trim().orEmpty()
        if (k.isEmpty()) return "请输入 API 密钥（sk-… 那串）"
        if (k.any { it.isWhitespace() }) return "密钥里不能有空格或换行，检查一下有没有复制全"
        if (k.length < 8) return "密钥太短了，检查一下有没有复制全"
        return null
    }

    fun normalizeModel(raw: String?): String = raw?.trim().orEmpty().ifEmpty { DEFAULT_MODEL }

    fun maskKey(key: String?): String {
        val k = key.orEmpty()
        if (k.isEmpty()) return ""
        if (k.length <= 8) return "••••" + k.takeLast(2)
        return k.take(3) + "…" + k.takeLast(4)
    }
}

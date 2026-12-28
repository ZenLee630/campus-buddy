package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * PersonaRules 单元测试：接口地址校验 / 密钥校验 / 模型名 / 密钥遮罩。
 */
class PersonaRulesTest {

    // ---------- normalizeEndpoint ----------

    @Test
    fun normalizeEndpoint_emptyOrBlank_returnsDefault() {
        assertEquals("null → 默认地址", PersonaRules.DEFAULT_ENDPOINT, PersonaRules.normalizeEndpoint(null))
        assertEquals("空串 → 默认地址", PersonaRules.DEFAULT_ENDPOINT, PersonaRules.normalizeEndpoint(""))
        assertEquals("纯空白 → 默认地址", PersonaRules.DEFAULT_ENDPOINT, PersonaRules.normalizeEndpoint("   \t\n "))
    }

    @Test
    fun normalizeEndpoint_keepsHttpsUnchanged() {
        val deepseek = "https://api.deepseek.com/chat/completions"
        assertEquals("默认 https 地址原样保留", deepseek, PersonaRules.normalizeEndpoint(deepseek))
        assertEquals(
            "其它 https 地址保留",
            "https://example.com/v1/chat",
            PersonaRules.normalizeEndpoint("https://example.com/v1/chat"),
        )
        assertEquals("首尾空白会 trim", deepseek, PersonaRules.normalizeEndpoint("  $deepseek  "))
        assertEquals(
            "https 协议大小写不敏感，原样返回",
            "HTTPS://example.com/v1",
            PersonaRules.normalizeEndpoint("HTTPS://example.com/v1"),
        )
    }

    @Test
    fun normalizeEndpoint_allowsLocalAndEmulatorHttp() {
        val allowed = listOf(
            "http://localhost",
            "http://localhost:8080",
            "http://LOCALHOST:8080",
            "http://127.0.0.1:11434/v1/chat/completions",
            "http://10.0.2.2:8765/chat/completions",
        )
        allowed.forEach { url ->
            assertEquals("应放行本机/模拟器调试地址：$url", url, PersonaRules.normalizeEndpoint(url))
        }
    }

    @Test
    fun normalizeEndpoint_rejectsHttpHostsThatOnlyStartWithLocalPrefix() {
        // 前缀像本机、实际是远程 host：必须按 host 精确匹配，不能 startsWith 放行
        val spoofed = listOf(
            "http://localhost.evil.com/v1",
            "http://127.0.0.1.evil.com/v1",
            "http://10.0.2.2.evil.com/v1",
            "http://localhost@evil.com/v1",
            "http://localhost.evil.com",
            "http://127.0.0.1.evil.com",
            "http://10.0.2.2.evil.com",
        )
        spoofed.forEach { url ->
            assertNull("远程 host 伪装成本机前缀，应拒绝：$url", PersonaRules.normalizeEndpoint(url))
        }
    }

    @Test
    fun normalizeEndpoint_rejectsRemoteHttpAndGarbage() {
        val rejected = listOf(
            "http://api.deepseek.com/chat/completions",
            "http://example.com/v1",
            "http://192.168.1.10:8000/v1",
            "ftp://example.com/v1",
            "api.deepseek.com/chat/completions",
            "随便写的",
            "not a url",
        )
        rejected.forEach { raw ->
            assertNull("应拒绝：$raw", PersonaRules.normalizeEndpoint(raw))
        }
    }

    @Test
    fun normalizeEndpoint_parseFailureOrNoHost_returnsNull() {
        listOf(
            "https://",
            "https://not a url",
            "http://localhost:abc",
            "http://local host:8080",
        ).forEach { raw ->
            assertNull("解析失败 / 取不到 host 应返回 null：$raw", PersonaRules.normalizeEndpoint(raw))
        }
    }

    // ---------- validateKey ----------

    @Test
    fun validateKey_emptyOrBlank_reportsMissing() {
        assertEquals("null → 提示输入密钥", "请输入 API 密钥（sk-… 那串）", PersonaRules.validateKey(null))
        assertEquals("空串 → 提示输入密钥", "请输入 API 密钥（sk-… 那串）", PersonaRules.validateKey(""))
        assertEquals("纯空白 → 提示输入密钥", "请输入 API 密钥（sk-… 那串）", PersonaRules.validateKey("   "))
    }

    @Test
    fun validateKey_innerWhitespace_reportsWhitespaceError() {
        val expected = "密钥里不能有空格或换行，检查一下有没有复制全"
        assertEquals("中间有空格", expected, PersonaRules.validateKey("sk-abc def"))
        assertEquals("中间有换行", expected, PersonaRules.validateKey("sk-abc\ndef"))
        assertEquals("中间有制表符", expected, PersonaRules.validateKey("sk-abc\tdef"))
        assertEquals("中间有全角空格", expected, PersonaRules.validateKey("sk-abc\u3000def"))
    }

    @Test
    fun validateKey_tooShort_reportsLengthError() {
        val expected = "密钥太短了，检查一下有没有复制全"
        assertEquals("7 位太短", expected, PersonaRules.validateKey("1234567"))
        assertEquals("sk-123 太短", expected, PersonaRules.validateKey("sk-123"))
        assertEquals("1 位太短", expected, PersonaRules.validateKey("a"))
    }

    @Test
    fun validateKey_normalKey_passes() {
        assertNull("标准 sk-xxxxxxxx 应通过", PersonaRules.validateKey("sk-xxxxxxxx"))
        assertNull("8 位正好到下限应通过", PersonaRules.validateKey("12345678"))
        assertNull("长密钥应通过", PersonaRules.validateKey("sk-1234567890abcdef"))
    }

    // ---------- normalizeModel ----------

    @Test
    fun normalizeModel_defaultsAndTrims() {
        assertEquals("null → 默认模型", PersonaRules.DEFAULT_MODEL, PersonaRules.normalizeModel(null))
        assertEquals("空串 → 默认模型", PersonaRules.DEFAULT_MODEL, PersonaRules.normalizeModel(""))
        assertEquals("纯空白 → 默认模型", PersonaRules.DEFAULT_MODEL, PersonaRules.normalizeModel("   "))
        assertEquals("前后空白 trim", "deepseek-reasoner", PersonaRules.normalizeModel("  deepseek-reasoner  "))
        assertEquals("正常模型名保留", "deepseek-chat", PersonaRules.normalizeModel("deepseek-chat"))
    }

    // ---------- maskKey ----------

    @Test
    fun maskKey_masksEmptyShortAndLongKeys() {
        assertEquals("null → 空串", "", PersonaRules.maskKey(null))
        assertEquals("空串 → 空串", "", PersonaRules.maskKey(""))
        assertEquals("短密钥（≤8）只露后 2 位", "••••34", PersonaRules.maskKey("sk-1234"))
        assertEquals("恰好 8 位仍走短遮罩", "••••78", PersonaRules.maskKey("12345678"))
        assertEquals("长密钥（>8）露前 3 后 4", "sk-…cdef", PersonaRules.maskKey("sk-1234567890abcdef"))
        assertEquals("9 位密钥走长遮罩", "123…6789", PersonaRules.maskKey("123456789"))
        assertFalse(
            "遮罩不能露出中间密钥段",
            PersonaRules.maskKey("sk-1234567890abcdef").contains("1234567890"),
        )
    }
}

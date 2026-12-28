package com.focuspet.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 备份导出 / 导入的 JSON 编解码（纯本地，不联网）。
 * v2：roundCount、主题、onboardingDone；兼容读取 v1 旧备份；旧备份里可能存在的扩展字段（如 intent）忽略不报错。
 * 聊天记录、聊天配置、API 密钥、悬浮窗坐标不进备份（分别在 files/chat/history.json 与 focuspet_chat_prefs 单独存放）。
 */
@Serializable
data class BackupPayload(
    val app: String = "focuspet",
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long = 0L,
    val pet: PetState = PetState(),
    val sessions: List<FocusSession> = emptyList(),
    val settings: SettingsSnapshot = SettingsSnapshot(),
) {
    companion object {
        const val CURRENT_VERSION = 2
    }
}

/** 导入失败一律抛 IllegalArgumentException（中文原因），调用方必须在清空旧数据之前调用 decode。 */
object BackupCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val VALID_KINDS = setOf("FOCUS", "SHORT_BREAK", "LONG_BREAK")
    private val VALID_RESULTS = setOf("COMPLETED", "ABANDONED")

    fun encode(payload: BackupPayload): String = json.encodeToString(BackupPayload.serializer(), payload)

    fun decode(text: String): BackupPayload {
        // 兼容带 UTF-8 BOM 的文件（某些编辑器 / 脚本导出会带 BOM），避免被当成坏 JSON。
        val clean = text.removePrefix("\uFEFF").trim()
        if (clean.isBlank()) throw IllegalArgumentException("备份文件是空的")
        val payload = runCatching { json.decodeFromString(BackupPayload.serializer(), clean) }
            .getOrElse { throw IllegalArgumentException("备份文件格式不对：不是有效的 JSON，检查一下文件是否损坏") }
        require(payload.version in 1..BackupPayload.CURRENT_VERSION) {
            "不支持的备份版本：${payload.version}（当前支持 1–${BackupPayload.CURRENT_VERSION}）"
        }
        validate(payload)
        // v1 旧备份没有 onboardingDone 字段：按架构 9.5 取默认 true（导入后不重弹首次说明）。
        val normalized = if (payload.version == 1) {
            payload.copy(settings = payload.settings.copy(onboardingDone = true))
        } else {
            payload
        }
        return normalized
    }

    /** 字段基本校验：非法值直接拒绝，避免导入把状态写坏。 */
    private fun validate(p: BackupPayload) {
        require(p.pet.exp >= 0) { "备份里的经验值是负数" }
        require(p.pet.mood in 0..100) { "备份里的心情值超出 0–100" }
        require(p.pet.roundCount >= 0) { "备份里的完成轮次是负数" }
        require(p.settings.focusMin in 1..120) { "备份里的专注时长超出 1–120 分钟" }
        require(p.settings.shortBreakMin in 1..120) { "备份里的短休时长超出 1–120 分钟" }
        require(p.settings.longBreakMin in 1..120) { "备份里的长休时长超出 1–120 分钟" }
        require(p.settings.theme in setOf("quiet", "cassette", "moss", "glass")) { "备份里的主题不认识：${p.settings.theme}" }
        p.sessions.forEachIndexed { i, s ->
            require(s.kind in VALID_KINDS) { "第 ${i + 1} 条记录的计时类型不认识：${s.kind}" }
            require(s.plannedMin in 0..120) { "第 ${i + 1} 条记录的时长超出范围" }
            require(s.result == null || s.result in VALID_RESULTS) { "第 ${i + 1} 条记录的结果不认识：${s.result}" }
            require(s.endAt == null || s.endAt >= 0L) { "第 ${i + 1} 条记录的时间戳不对" }
        }
    }
}

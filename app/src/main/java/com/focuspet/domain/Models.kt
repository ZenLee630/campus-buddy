package com.focuspet.domain

import kotlinx.serialization.Serializable

/** 宠物状态（纯数据，可在 JVM 单测里算）。 */
@Serializable
data class PetState(
    val level: Int = 1,
    val exp: Int = 0,
    val mood: Int = 70,
    val streakDays: Int = 0,
    val lastCheckinDate: String? = null,
    /** 累计完成的番茄数（用于「每 4 轮提示该长休息了」）。 */
    val roundCount: Int = 0,
)

/** 一次计时记录（专注 / 休息）。v3.2 起不再记录「这一轮做什么」。 */
@Serializable
data class FocusSession(
    val id: Long = 0L,
    val kind: String = "FOCUS",       // FOCUS / SHORT_BREAK / LONG_BREAK
    val plannedMin: Int = 0,
    val startAt: Long = 0L,
    val endAt: Long? = null,
    val result: String? = null,       // COMPLETED / ABANDONED，进行中为 null
    val expGain: Int = 0,
    val createdAt: Long = 0L,
)

/** 设置快照（用于备份导出）。 */
@Serializable
data class SettingsSnapshot(
    val focusMin: Int = 25,
    val shortBreakMin: Int = 5,
    val longBreakMin: Int = 15,
    val soundOn: Boolean = true,
    val vibrateOn: Boolean = true,
    val notifyOn: Boolean = true,
    val theme: String = "moss",       // quiet / cassette / moss / glass
    val onboardingDone: Boolean = false,
)

/**
 * 聊天配置（OpenAI 兼容接口；密钥只存本机 `focuspet_chat_prefs`，不进备份、不写主数据）。
 * useCloud = true 云端模式；false = 预览模式（本地演示回复，不联网）。
 */
@Serializable
data class ChatConfig(
    val useCloud: Boolean = true,
    val apiKey: String = "",
    val endpoint: String = PersonaRules.DEFAULT_ENDPOINT,
    val model: String = PersonaRules.DEFAULT_MODEL,
) {
    val configured: Boolean get() = apiKey.isNotBlank()
}

/** 聊天消息（成功轮次落盘；失败待重试的消息只在内存）。 */
data class ChatMessage(
    val id: Long = 0L,
    val role: String,                 // user / assistant
    val text: String,
    val ts: Long = 0L,
)

/** 发送失败、等待重试的用户消息（仅内存；重试成功后才随回复一起落盘）。 */
data class ChatFailure(
    val text: String,
    val reason: String,
)

/** 一次计时完成产生的事件（服务/补记 → UI 弹完成卡片或提示）。 */
data class FocusEvent(
    val kind: String,                 // FOCUS / SHORT_BREAK / LONG_BREAK
    val resumed: Boolean = false,     // 是否是「上一次专注已完成」的补记
    val plannedMin: Int = 0,
    val levelUp: Boolean = false,
)

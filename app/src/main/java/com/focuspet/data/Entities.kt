package com.focuspet.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.focuspet.domain.FocusSession
import com.focuspet.domain.PetState

/**
 * Room 只存主数据：专注记录（focus_session）与宠物状态（pet_state）。
 * 聊天记录 / 聊天配置 / 密钥不入库（files/chat/history.json 与 focuspet_chat_prefs）。
 */

@Entity(tableName = "focus_session")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val kind: String,
    val plannedMin: Int,
    val startAt: Long,
    val endAt: Long?,
    val result: String?,
    val expGain: Int,
    val createdAt: Long,
)

@Entity(tableName = "pet_state")
data class PetStateEntity(
    @PrimaryKey val id: Int = 1,
    val level: Int = 1,
    val exp: Int = 0,
    val mood: Int = 70,
    val streakDays: Int = 0,
    val lastCheckinDate: String? = null,
    val roundCount: Int = 0,
)

fun FocusSessionEntity.toDomain(): FocusSession = FocusSession(
    id = id, kind = kind, plannedMin = plannedMin, startAt = startAt,
    endAt = endAt, result = result, expGain = expGain, createdAt = createdAt,
)

fun FocusSession.toEntity(): FocusSessionEntity = FocusSessionEntity(
    id = id, kind = kind, plannedMin = plannedMin, startAt = startAt,
    endAt = endAt, result = result, expGain = expGain, createdAt = createdAt,
)

fun PetStateEntity.toDomain(): PetState = PetState(
    level = level, exp = exp, mood = mood, streakDays = streakDays,
    lastCheckinDate = lastCheckinDate, roundCount = roundCount,
)

fun PetState.toEntity(): PetStateEntity = PetStateEntity(
    id = 1, level = level, exp = exp, mood = mood, streakDays = streakDays,
    lastCheckinDate = lastCheckinDate, roundCount = roundCount,
)

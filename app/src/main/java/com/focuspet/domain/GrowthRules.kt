package com.focuspet.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 成长规则（纯函数，单测覆盖）。
 * 对应 PRD 5.5 与草案 4.2：完成 +10 经验、+2 心情；放弃 +0 经验、-5 心情；
 * 每 100 经验升 1 级；连续打卡按自然日算；每完成 4 轮提示长休（roundCount）。
 */
object GrowthRules {
    const val EXP_PER_FOCUS = 10
    const val EXP_PER_LEVEL = 100
    const val MOOD_INITIAL = 70
    const val MOOD_MAX = 100
    const val MOOD_MIN = 0
    const val MOOD_COMPLETE = 2
    const val MOOD_ABANDON = 5
    /** 心情低于这个值 → 疲惫。 */
    const val TIRED_MOOD_THRESHOLD = 40
    /** 心情达到这个值 → 充满活力。 */
    const val ENERGETIC_MOOD_THRESHOLD = 80
    /** 超过这么多天没打卡 → 饥饿。 */
    const val HUNGRY_IDLE_DAYS = 2

    fun levelOf(exp: Int): Int = 1 + exp.coerceAtLeast(0) / EXP_PER_LEVEL

    /** 当前等级内的经验（0..99）。 */
    fun expInLevel(exp: Int): Int = exp.coerceAtLeast(0) % EXP_PER_LEVEL

    fun applyFocusCompleted(pet: PetState, today: LocalDate): PetState {
        val exp = pet.exp + EXP_PER_FOCUS
        val streak = computeStreak(pet.lastCheckinDate, pet.streakDays, today)
        return pet.copy(
            exp = exp,
            level = levelOf(exp),
            mood = (pet.mood + MOOD_COMPLETE).coerceAtMost(MOOD_MAX),
            streakDays = streak,
            lastCheckinDate = today.toString(),
            roundCount = pet.roundCount + 1,
        )
    }

    fun applyAbandoned(pet: PetState): PetState =
        pet.copy(mood = (pet.mood - MOOD_ABANDON).coerceAtLeast(MOOD_MIN))

    fun computeStreak(lastCheckinDate: String?, currentStreak: Int, today: LocalDate): Int {
        if (lastCheckinDate == null) return 1
        val last = runCatching { LocalDate.parse(lastCheckinDate) }.getOrNull() ?: return 1
        return when {
            last == today -> currentStreak.coerceAtLeast(1)
            last == today.minusDays(1) -> currentStreak.coerceAtLeast(0) + 1
            else -> 1
        }
    }

    /**
     * 展示形态（F5；只影响展示，不改数值规则），按顺序命中：
     *  1) 饥饿：经验 > 0 且距上次打卡超过 2 天（没有打卡记录视为超过）；
     *  2) 疲惫：心情 < 40；
     *  3) 充满活力：心情 >= 80；
     *  4) 正常：其余。
     */
    fun conditionOf(pet: PetState, today: LocalDate): PetCondition {
        val gapDays: Long = pet.lastCheckinDate
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { ChronoUnit.DAYS.between(it, today) }
            ?: Long.MAX_VALUE
        return when {
            pet.exp > 0 && gapDays > HUNGRY_IDLE_DAYS -> PetCondition.HUNGRY
            pet.mood < TIRED_MOOD_THRESHOLD -> PetCondition.TIRED
            pet.mood >= ENERGETIC_MOOD_THRESHOLD -> PetCondition.ENERGETIC
            else -> PetCondition.NORMAL
        }
    }

    /** 连续打卡断了一天没来：下次完成时按 1 重算；界面展示时把旧的连续天数归零。 */
    fun effectiveStreak(pet: PetState, today: LocalDate): Int {
        val last = pet.lastCheckinDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return 0
        val diff = ChronoUnit.DAYS.between(last, today)
        return when {
            diff <= 0 -> pet.streakDays
            diff == 1L -> pet.streakDays
            else -> 0
        }
    }
}

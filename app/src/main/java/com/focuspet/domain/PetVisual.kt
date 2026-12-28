package com.focuspet.domain

import java.time.LocalDate

/** 形态（展示层）：正常 / 充满活力 / 疲惫 / 饥饿。只影响展示，不改数值规则。 */
enum class PetCondition(val label: String) {
    NORMAL("正常"),
    ENERGETIC("充满活力"),
    TIRED("疲惫"),
    HUNGRY("饥饿"),
}

/** 活动标签：待机 / 专注中 / 已暂停 / 休息中 / 开心。 */
enum class PetActivity(val label: String) {
    IDLE("待机"),
    FOCUSING("专注中"),
    PAUSED("已暂停"),
    BREAKING("休息中"),
    HAPPY("开心"),
}

/** 桌宠素材（四主题里立绘 / 像素两套：制服 / 户外 / 夕阳）。 */
enum class PetArt { UNIFORM, OUTDOOR, EVENING, PIXEL_UNIFORM, PIXEL_OUTDOOR, PIXEL_EVENING }

/**
 * 展示用视觉状态：形态 + 活动 → 素材 / 状态文案 / 气泡。
 * 状态文案统一为「形态 · 活动」（如「正常 · 待机」「充满活力 · 专注中」）。
 */
data class PetVisual(
    val condition: PetCondition,
    val activity: PetActivity,
    val art: PetArt,
    val statusLabel: String,
    val bubble: String,
)

/**
 * 状态 → 形态 / 素材 / 气泡 / 文案 的映射。
 * 只影响展示，不改 5.2 的心情 / 经验数值规则；形态判定见 [GrowthRules.conditionOf]。
 */
object PetVisualRules {

    /** 活动：计时优先于「开心」（完成卡片展示期间）。 */
    fun activityOf(timer: TimerState, celebrating: Boolean = false): PetActivity = when {
        timer.phase == TimerPhase.FOCUSING -> PetActivity.FOCUSING
        timer.phase == TimerPhase.PAUSED -> PetActivity.PAUSED
        timer.phase == TimerPhase.BREAKING -> PetActivity.BREAKING
        celebrating -> PetActivity.HAPPY
        else -> PetActivity.IDLE
    }

    /** 「形态 · 活动」：如「正常 · 待机」「正常 · 开心」「充满活力 · 专注中」。 */
    fun statusLabel(condition: PetCondition, activity: PetActivity): String =
        "${condition.label} · ${activity.label}"

    /** 气泡文案：活动决定专注 / 暂停 / 休息 / 开心；待机时看形态。 */
    fun bubble(condition: PetCondition, activity: PetActivity): String = when (activity) {
        PetActivity.FOCUSING -> "别摸鱼，我陪你"
        PetActivity.PAUSED -> "先歇一下？"
        PetActivity.BREAKING -> "休息一下，伸个懒腰"
        PetActivity.HAPPY -> "完成啦！"
        PetActivity.IDLE -> when (condition) {
            PetCondition.HUNGRY -> "有点饿了，陪我待一会儿"
            PetCondition.TIRED -> "有点蔫，陪我待一会儿"
            PetCondition.ENERGETIC -> "状态满满，一起开始吧"
            PetCondition.NORMAL -> "一起开始吧"
        }
    }

    /** 素材映射：磁带用像素栗子；安静计时器疲惫 / 饥饿时换夕阳；苔藓 / 玻璃用立绘；休息统一换户外。 */
    fun artFor(theme: String, condition: PetCondition, activity: PetActivity): PetArt = when (theme) {
        "cassette" -> when {
            activity == PetActivity.BREAKING -> PetArt.PIXEL_OUTDOOR
            condition == PetCondition.TIRED || condition == PetCondition.HUNGRY -> PetArt.PIXEL_EVENING
            else -> PetArt.PIXEL_UNIFORM
        }
        "quiet" -> when {
            activity == PetActivity.BREAKING -> PetArt.OUTDOOR
            condition == PetCondition.TIRED || condition == PetCondition.HUNGRY -> PetArt.EVENING
            else -> PetArt.UNIFORM
        }
        else -> if (activity == PetActivity.BREAKING) PetArt.OUTDOOR else PetArt.UNIFORM
    }

    fun visualFor(
        theme: String,
        timer: TimerState,
        pet: PetState,
        today: LocalDate,
        celebrating: Boolean = false,
    ): PetVisual {
        val condition = GrowthRules.conditionOf(pet, today)
        val activity = activityOf(timer, celebrating)
        return PetVisual(
            condition = condition,
            activity = activity,
            art = artFor(theme, condition, activity),
            statusLabel = statusLabel(condition, activity),
            bubble = bubble(condition, activity),
        )
    }
}

package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * GrowthRules 单元测试（v3.2）：经验 / 心情 / 等级 / 连续打卡 / 四形态 conditionOf / 有效连续天数。
 * 日期全部使用固定 LocalDate，不依赖当前真实时间。
 */
class GrowthRulesTest {

    private val today = LocalDate.of(2026, 12, 22) // 周二

    // ---------- 完成一次 ----------

    @Test
    fun applyFocusCompleted_addsExpMoodRound_andUpdatesCheckin() {
        val before = PetState(
            level = 1,
            exp = 20,
            mood = 70,
            streakDays = 0,
            lastCheckinDate = null,
            roundCount = 2,
        )
        val after = GrowthRules.applyFocusCompleted(before, today)

        assertEquals("完成一轮经验 +10", 30, after.exp)
        assertEquals("20 经验仍是 1 级", 1, after.level)
        assertEquals("心情 +2", 72, after.mood)
        assertEquals("累计轮次 +1", 3, after.roundCount)
        assertEquals("首次打卡连续天数记 1", 1, after.streakDays)
        assertEquals("打卡日期写今天", "2026-12-22", after.lastCheckinDate)
    }

    @Test
    fun applyFocusCompleted_capsMoodAt100() {
        assertEquals("98 + 2 = 100", 100, GrowthRules.applyFocusCompleted(PetState(mood = 98), today).mood)
        assertEquals("99 + 2 封顶 100", 100, GrowthRules.applyFocusCompleted(PetState(mood = 99), today).mood)
        assertEquals("100 + 2 仍为 100", 100, GrowthRules.applyFocusCompleted(PetState(mood = 100), today).mood)
        assertEquals("70 + 2 = 72，不受上限影响", 72, GrowthRules.applyFocusCompleted(PetState(mood = 70), today).mood)
    }

    /**
     * 等级规则：每 100 经验升 1 级，levelOf(exp) = 1 + exp / 100。
     * 验收清单里的「90→2」按「90 经验完成一轮 +10 到 100 后升到 2 级」覆盖；
     * 纯函数 levelOf(90) 仍是 1 级（与 190→2、200→3 的 floor 规则一致）。
     */
    @Test
    fun applyFocusCompleted_levelsUpAt100Exp() {
        val cases = listOf(
            0 to 1,    // 0 → 完成 +10 → 10 → 1 级
            90 to 2,   // 90 → 完成 +10 → 100 → 2 级
            100 to 2,  // 100 → 完成 +10 → 110 → 2 级
            190 to 3,  // 190 → 完成 +10 → 200 → 3 级
            200 to 3,  // 200 → 完成 +10 → 210 → 3 级
        )
        for ((expBefore, expectedLevel) in cases) {
            val before = PetState(exp = expBefore, level = GrowthRules.levelOf(expBefore))
            val after = GrowthRules.applyFocusCompleted(before, today)
            assertEquals("从 $expBefore 经验完成一轮后经验应为 ${expBefore + 10}", expBefore + 10, after.exp)
            assertEquals("从 $expBefore 经验完成一轮后等级", expectedLevel, after.level)
        }
    }

    @Test
    fun applyFocusCompleted_streak_firstTime_sameDay_yesterday_gap() {
        // 首次打卡：无记录 → 1
        val first = GrowthRules.applyFocusCompleted(PetState(streakDays = 0, lastCheckinDate = null), today)
        assertEquals("首次打卡连续天数记 1", 1, first.streakDays)

        // 同日再完成一轮：不再 +1
        val sameDay = GrowthRules.applyFocusCompleted(
            PetState(streakDays = 3, lastCheckinDate = "2026-12-22"),
            today,
        )
        assertEquals("同一天完成多轮，连续天数不重复累加", 3, sameDay.streakDays)

        // 昨天打过卡：+1
        val yesterday = GrowthRules.applyFocusCompleted(
            PetState(streakDays = 3, lastCheckinDate = "2026-12-21"),
            today,
        )
        assertEquals("昨天有打卡，今天 +1", 4, yesterday.streakDays)

        // 上次打卡是前天（断两天）：重算为 1
        val gapTwoDays = GrowthRules.applyFocusCompleted(
            PetState(streakDays = 9, lastCheckinDate = "2026-12-20"),
            today,
        )
        assertEquals("上次打卡是前天，连续天数重算为 1", 1, gapTwoDays.streakDays)
        assertEquals("重算后打卡日期仍更新为今天", "2026-12-22", gapTwoDays.lastCheckinDate)

        // 断更久：同样重算 1
        val longGap = GrowthRules.applyFocusCompleted(
            PetState(streakDays = 9, lastCheckinDate = "2026-12-10"),
            today,
        )
        assertEquals("断更超过两天，连续天数重算为 1", 1, longGap.streakDays)
    }

    @Test
    fun computeStreak_boundaries() {
        assertEquals("无记录首次记 1", 1, GrowthRules.computeStreak(null, 0, today))
        assertEquals("无记录即使旧 streak 非 0 也从 1 开始", 1, GrowthRules.computeStreak(null, 7, today))
        assertEquals("同日不 +1", 3, GrowthRules.computeStreak("2026-12-22", 3, today))
        assertEquals("昨天 +1", 4, GrowthRules.computeStreak("2026-12-21", 3, today))
        assertEquals("昨天且旧 streak 为 0 时记 1", 1, GrowthRules.computeStreak("2026-12-21", 0, today))
        assertEquals("前天（断两天）重算 1", 1, GrowthRules.computeStreak("2026-12-20", 3, today))
        assertEquals("更早重算 1", 1, GrowthRules.computeStreak("2026-12-01", 3, today))
        assertEquals("非法日期按首次记 1", 1, GrowthRules.computeStreak("not-a-date", 3, today))
    }

    // ---------- 放弃 ----------

    @Test
    fun applyAbandoned_lowersMoodBy5_andKeepsEverythingElse() {
        val before = PetState(
            level = 2,
            exp = 120,
            mood = 70,
            streakDays = 3,
            lastCheckinDate = "2026-12-21",
            roundCount = 5,
        )
        val after = GrowthRules.applyAbandoned(before)

        assertEquals("放弃心情 -5", 65, after.mood)
        assertEquals("经验不变", 120, after.exp)
        assertEquals("等级不变", 2, after.level)
        assertEquals("轮次不变", 5, after.roundCount)
        assertEquals("连续天数不变", 3, after.streakDays)
        assertEquals("打卡记录不变", "2026-12-21", after.lastCheckinDate)
        assertEquals("除心情外其它字段都应保持", before.copy(mood = 65), after)
    }

    @Test
    fun applyAbandoned_moodNeverBelowZero() {
        assertEquals("3 - 5 钳到 0", 0, GrowthRules.applyAbandoned(PetState(mood = 3)).mood)
        assertEquals("0 - 5 仍为 0", 0, GrowthRules.applyAbandoned(PetState(mood = 0)).mood)
        assertEquals("5 - 5 = 0", 0, GrowthRules.applyAbandoned(PetState(mood = 5)).mood)
        assertEquals("6 - 5 = 1", 1, GrowthRules.applyAbandoned(PetState(mood = 6)).mood)
    }

    // ---------- levelOf / expInLevel ----------

    @Test
    fun levelOf_uses100ExpPerLevel() {
        assertEquals("0 经验 1 级", 1, GrowthRules.levelOf(0))
        assertEquals("10 经验仍 1 级", 1, GrowthRules.levelOf(10))
        assertEquals("90 经验仍 1 级（100 才升级）", 1, GrowthRules.levelOf(90))
        assertEquals("99 经验仍 1 级", 1, GrowthRules.levelOf(99))
        assertEquals("100 经验升 2 级", 2, GrowthRules.levelOf(100))
        assertEquals("190 经验 2 级", 2, GrowthRules.levelOf(190))
        assertEquals("199 经验 2 级", 2, GrowthRules.levelOf(199))
        assertEquals("200 经验升 3 级", 3, GrowthRules.levelOf(200))
        assertEquals("250 经验 3 级", 3, GrowthRules.levelOf(250))
        assertEquals("负数经验按 0 处理", 1, GrowthRules.levelOf(-10))
    }

    @Test
    fun expInLevel_wrapsEvery100Exp() {
        assertEquals("0 经验在 1 级内是 0", 0, GrowthRules.expInLevel(0))
        assertEquals("10 经验在 1 级内是 10", 10, GrowthRules.expInLevel(10))
        assertEquals("90 经验在 1 级内是 90", 90, GrowthRules.expInLevel(90))
        assertEquals("100 经验进入 2 级后从 0 开始", 0, GrowthRules.expInLevel(100))
        assertEquals("190 经验在 2 级内是 90", 90, GrowthRules.expInLevel(190))
        assertEquals("199 经验在 2 级内是 99", 99, GrowthRules.expInLevel(199))
        assertEquals("200 经验进入 3 级后从 0 开始", 0, GrowthRules.expInLevel(200))
        assertEquals("负数经验按 0 处理", 0, GrowthRules.expInLevel(-10))
    }

    // ---------- conditionOf：四形态（按顺序命中） ----------

    @Test
    fun conditionOf_defaultPet_isNormal_andMoodBands() {
        assertEquals("初始状态（exp=0、mood=70）→ 正常", PetCondition.NORMAL, GrowthRules.conditionOf(PetState(), today))
        assertEquals("心情 80 → 充满活力", PetCondition.ENERGETIC, GrowthRules.conditionOf(PetState(mood = 80), today))
        assertEquals("心情 79（差 1）→ 正常", PetCondition.NORMAL, GrowthRules.conditionOf(PetState(mood = 79), today))
        assertEquals("心情 100 → 充满活力", PetCondition.ENERGETIC, GrowthRules.conditionOf(PetState(mood = 100), today))
        assertEquals("心情 39 → 疲惫", PetCondition.TIRED, GrowthRules.conditionOf(PetState(mood = 39), today))
        assertEquals("心情 40（差 1）→ 正常", PetCondition.NORMAL, GrowthRules.conditionOf(PetState(mood = 40), today))
        assertEquals("心情 0 → 疲惫", PetCondition.TIRED, GrowthRules.conditionOf(PetState(mood = 0), today))
    }

    @Test
    fun conditionOf_hungry_whenExpPositiveAndOver2DaysNoCheckin() {
        val base = PetState(exp = 20, mood = 70, streakDays = 3)

        assertEquals(
            "exp>0 且 3 天没打卡 → 饥饿",
            PetCondition.HUNGRY,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = "2026-12-19"), today),
        )
        assertEquals(
            "exp>0 且 4 天没打卡 → 饥饿",
            PetCondition.HUNGRY,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = "2026-12-18"), today),
        )
        assertEquals(
            "exp>0 且 10 天没打卡 → 饥饿",
            PetCondition.HUNGRY,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = "2026-12-12"), today),
        )
        assertEquals(
            "exp>0 且没有打卡记录（视为超过 2 天）→ 饥饿",
            PetCondition.HUNGRY,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = null), today),
        )
    }

    @Test
    fun conditionOf_hungryBoundary_2DaysOrLess_isNotHungry() {
        val base = PetState(exp = 20, mood = 70, streakDays = 3)

        assertEquals(
            "exp>0 且 2 天没打卡（恰好 2 天，不算超过）→ 正常",
            PetCondition.NORMAL,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = "2026-12-20"), today),
        )
        assertEquals(
            "昨天打卡 → 正常",
            PetCondition.NORMAL,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = "2026-12-21"), today),
        )
        assertEquals(
            "今天打卡 → 正常",
            PetCondition.NORMAL,
            GrowthRules.conditionOf(base.copy(lastCheckinDate = "2026-12-22"), today),
        )
    }

    @Test
    fun conditionOf_hungry_requiresExpPositive() {
        assertEquals(
            "exp=0 时即使很久没打卡也不饥饿 → 正常",
            PetCondition.NORMAL,
            GrowthRules.conditionOf(PetState(exp = 0, mood = 70, lastCheckinDate = "2026-12-01"), today),
        )
        assertEquals(
            "exp=0 且无打卡记录 → 正常",
            PetCondition.NORMAL,
            GrowthRules.conditionOf(PetState(exp = 0, mood = 70, lastCheckinDate = null), today),
        )
        assertEquals(
            "exp=0、心情 85、很久没打卡 → 充满活力（而不是饥饿）",
            PetCondition.ENERGETIC,
            GrowthRules.conditionOf(PetState(exp = 0, mood = 85, lastCheckinDate = "2026-12-01"), today),
        )
    }

    @Test
    fun conditionOf_hungry_takesPriorityOverTiredAndEnergetic() {
        assertEquals(
            "饥饿优先于疲惫：exp>0、3 天没打卡、心情 30 → 饥饿",
            PetCondition.HUNGRY,
            GrowthRules.conditionOf(PetState(exp = 20, mood = 30, lastCheckinDate = "2026-12-19"), today),
        )
        assertEquals(
            "饥饿优先于充满活力：exp>0、3 天没打卡、心情 90 → 饥饿",
            PetCondition.HUNGRY,
            GrowthRules.conditionOf(PetState(exp = 20, mood = 90, lastCheckinDate = "2026-12-19"), today),
        )
        assertEquals(
            "今天打过卡、心情 30 → 疲惫（不饥饿）",
            PetCondition.TIRED,
            GrowthRules.conditionOf(PetState(exp = 20, mood = 30, lastCheckinDate = "2026-12-22"), today),
        )
        assertEquals(
            "今天打过卡、心情 80 → 充满活力（不饥饿）",
            PetCondition.ENERGETIC,
            GrowthRules.conditionOf(PetState(exp = 20, mood = 80, lastCheckinDate = "2026-12-22"), today),
        )
    }

    @Test
    fun conditionOf_recentCheckin_moodBoundariesWithExp() {
        val checkedIn = PetState(exp = 100, lastCheckinDate = "2026-12-22")

        assertEquals("打卡过、心情 39 → 疲惫", PetCondition.TIRED, GrowthRules.conditionOf(checkedIn.copy(mood = 39), today))
        assertEquals("打卡过、心情 40 → 正常", PetCondition.NORMAL, GrowthRules.conditionOf(checkedIn.copy(mood = 40), today))
        assertEquals("打卡过、心情 79 → 正常", PetCondition.NORMAL, GrowthRules.conditionOf(checkedIn.copy(mood = 79), today))
        assertEquals("打卡过、心情 80 → 充满活力", PetCondition.ENERGETIC, GrowthRules.conditionOf(checkedIn.copy(mood = 80), today))
        assertEquals("打卡过、心情 100 → 充满活力", PetCondition.ENERGETIC, GrowthRules.conditionOf(checkedIn.copy(mood = 100), today))
        // 昨天打卡（1 天）也不触发饥饿
        assertEquals(
            "昨天打卡、心情 39 → 疲惫",
            PetCondition.TIRED,
            GrowthRules.conditionOf(checkedIn.copy(mood = 39, lastCheckinDate = "2026-12-21"), today),
        )
    }

    // ---------- effectiveStreak ----------

    @Test
    fun effectiveStreak_keepsTodayAndYesterday_only() {
        assertEquals(
            "今天打过卡：保留连续天数",
            5,
            GrowthRules.effectiveStreak(PetState(streakDays = 5, lastCheckinDate = "2026-12-22"), today),
        )
        assertEquals(
            "昨天打过卡：保留连续天数",
            5,
            GrowthRules.effectiveStreak(PetState(streakDays = 5, lastCheckinDate = "2026-12-21"), today),
        )
        assertEquals(
            "前天打过卡：归 0",
            0,
            GrowthRules.effectiveStreak(PetState(streakDays = 5, lastCheckinDate = "2026-12-20"), today),
        )
        assertEquals(
            "更早打卡：归 0",
            0,
            GrowthRules.effectiveStreak(PetState(streakDays = 5, lastCheckinDate = "2026-12-01"), today),
        )
        assertEquals(
            "无打卡记录：归 0",
            0,
            GrowthRules.effectiveStreak(PetState(streakDays = 5, lastCheckinDate = null), today),
        )
        assertEquals("默认宠物：归 0", 0, GrowthRules.effectiveStreak(PetState(), today))
    }
}

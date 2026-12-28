package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * PetVisualRules 单元测试（v3.2）：四形态 + 五活动、状态文案「形态 · 活动」、气泡、四主题素材映射、
 * visualFor 组合。日期固定为 2026-12-22；计时状态用 TimerEngine 以固定时间戳构造。
 */
class PetVisualRulesTest {

    private val today = LocalDate.of(2026, 12, 22)

    private val healthy = PetState(mood = 70) // exp=0、无打卡记录 → 正常
    private val energetic = PetState(mood = 85) // 心情 ≥ 80 → 充满活力
    private val tired = PetState(mood = 30) // 心情 < 40 → 疲惫
    private val hungry = PetState(exp = 20, mood = 70, lastCheckinDate = "2026-12-19") // exp>0 且 3 天没打卡 → 饥饿

    private fun focusingTimer() = TimerEngine.start(TimerState(), TimerKind.FOCUS, 25 * 60 * 1000L, 1_000L)
    private fun pausedTimer() = TimerEngine.pause(focusingTimer(), 61_000L)
    private fun breakingTimer() = TimerEngine.start(TimerState(), TimerKind.SHORT_BREAK, 5 * 60 * 1000L, 1_000L)

    private val allConditions = PetCondition.values().toList()
    private val allActivities = PetActivity.values().toList()
    private val nonBreakingActivities = allActivities.filter { it != PetActivity.BREAKING }

    // ---------- activityOf ----------

    @Test
    fun activityOf_mapsTimerPhases() {
        assertEquals("IDLE 计时 → 待机", PetActivity.IDLE, PetVisualRules.activityOf(TimerState()))
        assertEquals("FOCUSING → 专注中", PetActivity.FOCUSING, PetVisualRules.activityOf(focusingTimer()))
        assertEquals("PAUSED → 已暂停", PetActivity.PAUSED, PetVisualRules.activityOf(pausedTimer()))
        assertEquals("BREAKING → 休息中", PetActivity.BREAKING, PetVisualRules.activityOf(breakingTimer()))
    }

    @Test
    fun activityOf_celebrating_isHappyOnlyWhenIdle() {
        assertEquals(
            "待机 + celebrating → 开心",
            PetActivity.HAPPY,
            PetVisualRules.activityOf(TimerState(), celebrating = true),
        )
        assertEquals(
            "待机 + 不庆祝 → 待机",
            PetActivity.IDLE,
            PetVisualRules.activityOf(TimerState(), celebrating = false),
        )

        // 计时优先于 celebrating
        assertEquals(
            "FOCUSING 优先于 celebrating",
            PetActivity.FOCUSING,
            PetVisualRules.activityOf(focusingTimer(), celebrating = true),
        )
        assertEquals(
            "PAUSED 优先于 celebrating",
            PetActivity.PAUSED,
            PetVisualRules.activityOf(pausedTimer(), celebrating = true),
        )
        assertEquals(
            "BREAKING 优先于 celebrating",
            PetActivity.BREAKING,
            PetVisualRules.activityOf(breakingTimer(), celebrating = true),
        )
        assertEquals(
            "专注中即使不庆祝也显示专注中",
            PetActivity.FOCUSING,
            PetVisualRules.activityOf(focusingTimer(), celebrating = false),
        )
    }

    // ---------- statusLabel ----------

    @Test
    fun statusLabel_combinesConditionAndActivity() {
        // 关键示例（契约与架构 5.3 点名）
        assertEquals("正常 · 待机", PetVisualRules.statusLabel(PetCondition.NORMAL, PetActivity.IDLE))
        assertEquals("正常 · 开心", PetVisualRules.statusLabel(PetCondition.NORMAL, PetActivity.HAPPY))
        assertEquals("充满活力 · 专注中", PetVisualRules.statusLabel(PetCondition.ENERGETIC, PetActivity.FOCUSING))
        assertEquals("疲惫 · 已暂停", PetVisualRules.statusLabel(PetCondition.TIRED, PetActivity.PAUSED))
        assertEquals("饥饿 · 休息中", PetVisualRules.statusLabel(PetCondition.HUNGRY, PetActivity.BREAKING))

        // 穷举：永远是「{形态 label} · {活动 label}」
        for (condition in allConditions) {
            for (activity in allActivities) {
                assertEquals(
                    "$condition + $activity 的状态文案",
                    "${condition.label} · ${activity.label}",
                    PetVisualRules.statusLabel(condition, activity),
                )
            }
        }
    }

    // ---------- bubble ----------

    @Test
    fun bubble_followsActivity() {
        val expected = mapOf(
            PetActivity.FOCUSING to "别摸鱼，我陪你",
            PetActivity.PAUSED to "先歇一下？",
            PetActivity.BREAKING to "休息一下，伸个懒腰",
            PetActivity.HAPPY to "完成啦！",
        )
        assertEquals("应覆盖除 IDLE 外的全部活动", allActivities.toSet() - PetActivity.IDLE, expected.keys)

        // 活动文案与形态无关：四种形态下都相同
        for (condition in allConditions) {
            expected.forEach { (activity, bubble) ->
                assertEquals("$condition + $activity 的气泡", bubble, PetVisualRules.bubble(condition, activity))
            }
        }
    }

    @Test
    fun bubble_idleFollowsCondition() {
        val expected = mapOf(
            PetCondition.HUNGRY to "有点饿了，陪我待一会儿",
            PetCondition.TIRED to "有点蔫，陪我待一会儿",
            PetCondition.ENERGETIC to "状态满满，一起开始吧",
            PetCondition.NORMAL to "一起开始吧",
        )
        assertEquals("应覆盖全部四形态", allConditions.toSet(), expected.keys)

        expected.forEach { (condition, bubble) ->
            val actual = PetVisualRules.bubble(condition, PetActivity.IDLE)
            assertEquals("$condition 待机气泡", bubble, actual)
        }
    }

    // ---------- artFor ----------

    @Test
    fun artFor_cassette_usesPixelArt() {
        for (condition in allConditions) {
            assertEquals(
                "磁带 · 休息 → 像素户外（优先于形态）",
                PetArt.PIXEL_OUTDOOR,
                PetVisualRules.artFor("cassette", condition, PetActivity.BREAKING),
            )
        }
        for (condition in listOf(PetCondition.TIRED, PetCondition.HUNGRY)) {
            for (activity in nonBreakingActivities) {
                assertEquals(
                    "磁带 · $condition + $activity → 像素夕阳",
                    PetArt.PIXEL_EVENING,
                    PetVisualRules.artFor("cassette", condition, activity),
                )
            }
        }
        for (condition in listOf(PetCondition.NORMAL, PetCondition.ENERGETIC)) {
            for (activity in nonBreakingActivities) {
                assertEquals(
                    "磁带 · $condition + $activity → 像素制服",
                    PetArt.PIXEL_UNIFORM,
                    PetVisualRules.artFor("cassette", condition, activity),
                )
            }
        }
    }

    @Test
    fun artFor_quiet_usesStandeeAndEveningWhenTiredOrHungry() {
        for (condition in allConditions) {
            assertEquals(
                "安静 · 休息 → 户外（优先于形态）",
                PetArt.OUTDOOR,
                PetVisualRules.artFor("quiet", condition, PetActivity.BREAKING),
            )
        }
        for (condition in listOf(PetCondition.TIRED, PetCondition.HUNGRY)) {
            for (activity in nonBreakingActivities) {
                assertEquals(
                    "安静 · $condition + $activity → 夕阳",
                    PetArt.EVENING,
                    PetVisualRules.artFor("quiet", condition, activity),
                )
            }
        }
        for (condition in listOf(PetCondition.NORMAL, PetCondition.ENERGETIC)) {
            for (activity in nonBreakingActivities) {
                assertEquals(
                    "安静 · $condition + $activity → 制服",
                    PetArt.UNIFORM,
                    PetVisualRules.artFor("quiet", condition, activity),
                )
            }
        }
    }

    @Test
    fun artFor_mossAndGlass_useOutdoorForBreak_andUniformOtherwise() {
        for (theme in listOf("moss", "glass")) {
            for (condition in allConditions) {
                assertEquals(
                    "$theme · $condition + 休息 → 户外",
                    PetArt.OUTDOOR,
                    PetVisualRules.artFor(theme, condition, PetActivity.BREAKING),
                )
                for (activity in nonBreakingActivities) {
                    assertEquals(
                        "$theme · $condition + $activity → 制服（疲惫 / 饥饿也不换夕阳）",
                        PetArt.UNIFORM,
                        PetVisualRules.artFor(theme, condition, activity),
                    )
                }
            }
        }
    }

    // ---------- visualFor ----------

    @Test
    fun visualFor_cassetteFocusing_combinesConditionActivityArtAndCopy() {
        val visual = PetVisualRules.visualFor("cassette", focusingTimer(), healthy, today)

        assertEquals(
            "磁带 + 正常 + 专注中",
            PetVisual(
                condition = PetCondition.NORMAL,
                activity = PetActivity.FOCUSING,
                art = PetArt.PIXEL_UNIFORM,
                statusLabel = "正常 · 专注中",
                bubble = "别摸鱼，我陪你",
            ),
            visual,
        )
    }

    @Test
    fun visualFor_mossCelebrating_isHappyWithUniformArt() {
        val visual = PetVisualRules.visualFor("moss", TimerState(), healthy, today, celebrating = true)

        assertEquals(
            "苔藓 + 待机庆祝 → 开心 + 制服立绘",
            PetVisual(
                condition = PetCondition.NORMAL,
                activity = PetActivity.HAPPY,
                art = PetArt.UNIFORM,
                statusLabel = "正常 · 开心",
                bubble = "完成啦！",
            ),
            visual,
        )
    }

    @Test
    fun visualFor_quietTired_usesEveningArt() {
        val visual = PetVisualRules.visualFor("quiet", TimerState(), tired, today)

        assertEquals(
            "安静 + 疲惫 → 夕阳立绘",
            PetVisual(
                condition = PetCondition.TIRED,
                activity = PetActivity.IDLE,
                art = PetArt.EVENING,
                statusLabel = "疲惫 · 待机",
                bubble = "有点蔫，陪我待一会儿",
            ),
            visual,
        )
    }

    @Test
    fun visualFor_hungry_usesEveningArt_andBreakingStillWinsArt() {
        // 磁带 + 饥饿 + 待机 → 像素夕阳
        assertEquals(
            "磁带 + 饥饿 → 像素夕阳",
            PetVisual(
                condition = PetCondition.HUNGRY,
                activity = PetActivity.IDLE,
                art = PetArt.PIXEL_EVENING,
                statusLabel = "饥饿 · 待机",
                bubble = "有点饿了，陪我待一会儿",
            ),
            PetVisualRules.visualFor("cassette", TimerState(), hungry, today),
        )
        // 安静 + 饥饿 + 待机 → 夕阳立绘
        assertEquals(
            "安静 + 饥饿 → 夕阳立绘",
            PetArt.EVENING,
            PetVisualRules.visualFor("quiet", TimerState(), hungry, today).art,
        )
        // 苔藓 + 饥饿 → 仍是制服立绘（苔藓 / 玻璃不换夕阳）
        assertEquals(
            "苔藓 + 饥饿 → 制服立绘",
            PetArt.UNIFORM,
            PetVisualRules.visualFor("moss", TimerState(), hungry, today).art,
        )
        // 磁带 + 饥饿 + 休息中：计时优先，素材与气泡都按休息，形态仍是饥饿
        assertEquals(
            "磁带 + 饥饿 + 休息中 → 形态饥饿、活动休息中、素材像素户外",
            PetVisual(
                condition = PetCondition.HUNGRY,
                activity = PetActivity.BREAKING,
                art = PetArt.PIXEL_OUTDOOR,
                statusLabel = "饥饿 · 休息中",
                bubble = "休息一下，伸个懒腰",
            ),
            PetVisualRules.visualFor("cassette", breakingTimer(), hungry, today),
        )
    }

    @Test
    fun visualFor_energetic_keepsConditionInLabelWhileActivityDrivesCopy() {
        // 磁带 + 充满活力 + 专注中 → 像素制服（专注固定制服），文案带形态
        assertEquals(
            "磁带 + 充满活力 + 专注中",
            PetVisual(
                condition = PetCondition.ENERGETIC,
                activity = PetActivity.FOCUSING,
                art = PetArt.PIXEL_UNIFORM,
                statusLabel = "充满活力 · 专注中",
                bubble = "别摸鱼，我陪你",
            ),
            PetVisualRules.visualFor("cassette", focusingTimer(), energetic, today),
        )
        // 苔藓 + 充满活力 + 待机
        assertEquals(
            "苔藓 + 充满活力 + 待机",
            PetVisual(
                condition = PetCondition.ENERGETIC,
                activity = PetActivity.IDLE,
                art = PetArt.UNIFORM,
                statusLabel = "充满活力 · 待机",
                bubble = "状态满满，一起开始吧",
            ),
            PetVisualRules.visualFor("moss", TimerState(), energetic, today),
        )
    }

    @Test
    fun visualFor_isCompositionOfPureRules_forAllThemesTimerPhasesAndConditions() {
        val timers = listOf(
            "IDLE" to TimerState(),
            "FOCUSING" to focusingTimer(),
            "PAUSED" to pausedTimer(),
            "BREAKING" to breakingTimer(),
        )
        val pets = listOf(
            "正常" to healthy,
            "充满活力" to energetic,
            "疲惫" to tired,
            "饥饿" to hungry,
        )
        for (theme in listOf("quiet", "cassette", "moss", "glass")) {
            for ((timerName, timer) in timers) {
                for (celebrating in listOf(false, true)) {
                    for ((petName, pet) in pets) {
                        val condition = GrowthRules.conditionOf(pet, today)
                        val activity = PetVisualRules.activityOf(timer, celebrating)
                        val expected = PetVisual(
                            condition = condition,
                            activity = activity,
                            art = PetVisualRules.artFor(theme, condition, activity),
                            statusLabel = PetVisualRules.statusLabel(condition, activity),
                            bubble = PetVisualRules.bubble(condition, activity),
                        )
                        assertEquals(
                            "$theme / $timerName / celebrating=$celebrating / $petName 应由纯函数组合而成",
                            expected,
                            PetVisualRules.visualFor(theme, timer, pet, today, celebrating),
                        )
                    }
                }
            }
        }
    }
}

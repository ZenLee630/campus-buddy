package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * StatsCalculator 单元测试：只统计 FOCUS + COMPLETED；按显式时区分组；今日 / 本周 / 总计；recent 排序。
 */
class StatsCalculatorTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 22)

    private fun ts(iso: String): Long = Instant.parse(iso).toEpochMilli()

    private fun record(
        id: Long,
        kind: String = "FOCUS",
        plannedMin: Int = 25,
        endAt: Long? = null,
        result: String? = "COMPLETED",
        startAt: Long = (endAt ?: 0L) - plannedMin * 60_000L,
    ) = FocusSession(
        id = id,
        kind = kind,
        plannedMin = plannedMin,
        startAt = startAt,
        endAt = endAt,
        result = result,
        expGain = if (kind == "FOCUS" && result == "COMPLETED") 10 else 0,
        createdAt = startAt,
    )

    @Test
    fun compute_onlyCountsFocusCompleted_forTodayWeekAndTotal() {
        val sessions = listOf(
            // 今天（上海 12/22 10:00）完成 25 分钟
            record(id = 1, plannedMin = 25, endAt = ts("2026-12-22T02:00:00Z"), result = "COMPLETED"),
            // 今天放弃 / 进行中 / 短休 / 长休：都不计入统计
            record(id = 2, plannedMin = 50, endAt = ts("2026-12-22T03:00:00Z"), result = "ABANDONED"),
            record(id = 3, plannedMin = 30, endAt = null, result = null, startAt = ts("2026-12-22T04:00:00Z")),
            record(id = 4, kind = "SHORT_BREAK", plannedMin = 5, endAt = ts("2026-12-22T02:10:00Z"), result = "COMPLETED"),
            record(id = 5, kind = "LONG_BREAK", plannedMin = 15, endAt = ts("2026-12-22T02:30:00Z"), result = "COMPLETED"),
            // 昨天（上海 12/21 14:00）完成 40 分钟
            record(id = 6, plannedMin = 40, endAt = ts("2026-12-21T06:00:00Z"), result = "COMPLETED"),
            // 6 天前（上海 12/16 14:00，本周窗口第一天）完成 20 分钟
            record(id = 7, plannedMin = 20, endAt = ts("2026-12-16T06:00:00Z"), result = "COMPLETED"),
            // 7 天前（上海 12/15 14:00，本周窗口之外）完成 60 分钟：计入总计，不计入本周
            record(id = 8, plannedMin = 60, endAt = ts("2026-12-15T06:00:00Z"), result = "COMPLETED"),
        )

        val stats = StatsCalculator.compute(sessions, today, shanghai)

        assertEquals("今日只算 FOCUS+COMPLETED 的条数", 1, stats.todayCount)
        assertEquals("今日专注分钟只算 FOCUS+COMPLETED", 25, stats.todayMinutes)
        assertEquals("总计 = 今天 1 + 昨天 1 + 6 天前 1 + 7 天前 1", 4, stats.totalCount)
        assertEquals("总专注分钟 = 25 + 40 + 20 + 60", 145, stats.totalMinutes)

        assertEquals("本周固定 7 天", 7, stats.week.size)
        assertEquals("本周窗口第一天是 today-6", LocalDate.of(2026, 12, 16), stats.week.first().date)
        assertEquals("本周窗口最后一天是 today", today, stats.week.last().date)
        assertEquals(
            "本周 7 天按时间正序（旧 → 新）",
            (0..6).map { LocalDate.of(2026, 12, 16).plusDays(it.toLong()) },
            stats.week.map { it.date },
        )

        val byDate = stats.week.associateBy { it.date }
        assertEquals(
            "12/16：6 天前那条 20 分钟",
            DailyStat(LocalDate.of(2026, 12, 16), 1, 20),
            byDate[LocalDate.of(2026, 12, 16)],
        )
        assertEquals(
            "12/21：昨天那条 40 分钟",
            DailyStat(LocalDate.of(2026, 12, 21), 1, 40),
            byDate[LocalDate.of(2026, 12, 21)],
        )
        assertEquals(
            "12/22：今天那条 25 分钟",
            DailyStat(LocalDate.of(2026, 12, 22), 1, 25),
            byDate[LocalDate.of(2026, 12, 22)],
        )
        listOf(17, 18, 19, 20).forEach { day ->
            assertEquals(
                "12 月 $day 日没有记录，应为 0",
                DailyStat(LocalDate.of(2026, 12, day), 0, 0),
                byDate[LocalDate.of(2026, 12, day)],
            )
        }

        assertEquals("本周分钟 = 20 + 40 + 25（不含 7 天前的 60）", 85, stats.weekMinutes)
    }

    @Test
    fun compute_groupsByLocalDateInGivenZone() {
        // A：UTC 12/21 16:00 = 上海 12/22 00:00 → 上海时区算「今天」
        val a = record(id = 1, plannedMin = 25, endAt = ts("2026-12-21T16:00:00Z"), result = "COMPLETED")
        // B：UTC 12/21 15:59 = 上海 12/21 23:59 → 上海时区算「昨天」
        val b = record(id = 2, plannedMin = 40, endAt = ts("2026-12-21T15:59:00Z"), result = "COMPLETED")
        val sessions = listOf(a, b)

        val sh = StatsCalculator.compute(sessions, today, shanghai)
        assertEquals("上海时区：A 落在 12/22 → 今日 1 条", 1, sh.todayCount)
        assertEquals("上海时区：A 的 25 分钟计入今日", 25, sh.todayMinutes)
        val shByDate = sh.week.associateBy { it.date }
        assertEquals(
            "上海时区：12/21 只有 B",
            DailyStat(LocalDate.of(2026, 12, 21), 1, 40),
            shByDate[LocalDate.of(2026, 12, 21)],
        )
        assertEquals(
            "上海时区：12/22 只有 A",
            DailyStat(LocalDate.of(2026, 12, 22), 1, 25),
            shByDate[LocalDate.of(2026, 12, 22)],
        )
        assertEquals("上海时区：本周分钟 = 40 + 25", 65, sh.weekMinutes)

        // 同一批记录按 UTC 分组：A、B 都落在 UTC 12/21，今天（12/22）为 0
        val utc = StatsCalculator.compute(sessions, today, ZoneOffset.UTC)
        assertEquals("UTC 时区：今天没有记录", 0, utc.todayCount)
        assertEquals("UTC 时区：今天 0 分钟", 0, utc.todayMinutes)
        val utcByDate = utc.week.associateBy { it.date }
        assertEquals(
            "UTC 时区：12/21 有 A+B 共 65 分钟",
            DailyStat(LocalDate.of(2026, 12, 21), 2, 65),
            utcByDate[LocalDate.of(2026, 12, 21)],
        )
        assertEquals(
            "UTC 时区：12/22 为 0",
            DailyStat(LocalDate.of(2026, 12, 22), 0, 0),
            utcByDate[LocalDate.of(2026, 12, 22)],
        )

        assertEquals("总计不受时区分组影响（上海）", 2, sh.totalCount)
        assertEquals("总计不受时区分组影响（UTC）", 2, utc.totalCount)
        assertEquals("总分钟不受时区分组影响", 65, sh.totalMinutes)
        assertEquals("总分钟不受时区分组影响", 65, utc.totalMinutes)
    }

    @Test
    fun compute_emptySessions_returnsSevenZeroDaysEndingToday() {
        val stats = StatsCalculator.compute(emptyList(), today, shanghai)

        assertEquals("空数据今日 0 条", 0, stats.todayCount)
        assertEquals("空数据今日 0 分钟", 0, stats.todayMinutes)
        assertEquals("空数据总计 0 条", 0, stats.totalCount)
        assertEquals("空数据总计 0 分钟", 0, stats.totalMinutes)
        assertEquals("空数据本周 0 分钟", 0, stats.weekMinutes)
        assertEquals("空数据仍有 7 天窗口", 7, stats.week.size)
        assertEquals(
            "空数据窗口应为 today-6 .. today",
            (6 downTo 0).map { today.minusDays(it.toLong()) },
            stats.week.map { it.date },
        )
        assertTrue("没有记录时 7 天都应为 0", stats.week.all { it.focusCount == 0 && it.focusMinutes == 0 })
    }

    @Test
    fun recent_sortsByEndAtDescending_andTakesLimit() {
        // 故意让 startAt 顺序与 endAt 顺序相反：必须按 endAt 排
        val a = record(id = 1, startAt = 1_000L, endAt = 5_000L)
        val b = record(id = 2, startAt = 4_900L, endAt = 4_000L)
        val c = record(id = 3, startAt = 2_000L, endAt = 3_000L)
        val d = record(id = 4, startAt = 3_500L, endAt = 2_000L)
        val all = listOf(a, b, c, d)

        assertEquals(
            "按 endAt 从大到小，而不是按 startAt",
            listOf(1L, 2L, 3L, 4L),
            StatsCalculator.recent(all, limit = 10).map { it.id },
        )
        assertEquals("只取前 2 条", listOf(1L, 2L), StatsCalculator.recent(all, limit = 2).map { it.id })
        assertEquals("limit 大于条数时全部返回", 4, StatsCalculator.recent(all, limit = 99).size)
        assertEquals("排序不改变原列表顺序", listOf(1L, 2L, 3L, 4L), all.map { it.id })
    }

    @Test
    fun recent_defaultLimitIs20_andOngoingUsesStartAt() {
        val many = (1..25).map { i ->
            record(id = i.toLong(), startAt = i * 1_000L, endAt = i * 1_000L + 500L, result = "COMPLETED")
        }
        val limited = StatsCalculator.recent(many)

        assertEquals("默认最多 20 条", 20, limited.size)
        assertEquals("最新的一条在最前", 25L, limited.first().id)
        assertEquals("截掉最早的 5 条", 6L, limited.last().id)

        // 进行中的记录没有 endAt，用 startAt 参与倒序（最新开始的排最前）
        val ongoing = record(id = 100L, startAt = 9_000L, endAt = null, result = null)
        val mixed = listOf(
            record(id = 1L, startAt = 1_000L, endAt = 5_000L),
            ongoing,
            record(id = 2L, startAt = 4_900L, endAt = 4_000L),
        )
        assertEquals(
            "进行中的记录（endAt=null）按 startAt 排在最新",
            listOf(100L, 1L, 2L),
            StatsCalculator.recent(mixed, limit = 3).map { it.id },
        )
    }
}

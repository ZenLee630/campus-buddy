package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * DateText 单元测试：倒计时、日期标签、短日期时间、时钟、周几。
 * 时间戳固定，且显式传入 Asia/Shanghai，避免依赖运行机器的默认时区。
 */
class DateTextTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    // ---------- timerText ----------

    @Test
    fun timerText_formatsRemainingWithCeilingSeconds() {
        assertEquals("25 分钟 → 25:00", "25:00", DateText.timerText(1_500_000L))
        assertEquals("24:59（向上取整，不提前显示 24:59 以下）", "24:59", DateText.timerText(1_499_000L))
        assertEquals("0 → 00:00", "00:00", DateText.timerText(0L))
        assertEquals("负数 → 00:00", "00:00", DateText.timerText(-1_000L))
        assertEquals("61 秒 → 01:01", "01:01", DateText.timerText(61_000L))

        // 不足 1 秒向上取整：只要还剩时间就不显示 00:00
        assertEquals("1 毫秒 → 00:01", "00:01", DateText.timerText(1L))
        assertEquals("999 毫秒 → 00:01", "00:01", DateText.timerText(999L))
        assertEquals("59.001 秒 → 01:00", "01:00", DateText.timerText(59_001L))
        assertEquals("59 秒 → 00:59", "00:59", DateText.timerText(59_000L))
    }

    // ---------- dateLabel ----------

    @Test
    fun dateLabel_formatsMonthDayAndChineseWeekday() {
        assertEquals("周二", "12月22日 · 周二", DateText.dateLabel(LocalDate.of(2026, 12, 22)))
        assertEquals("周一", "12月21日 · 周一", DateText.dateLabel(LocalDate.of(2026, 12, 21)))
        assertEquals("跨年 1 月 1 日 → 周五", "1月1日 · 周五", DateText.dateLabel(LocalDate.of(2027, 1, 1)))
        // 个位数月/日不补零
        assertEquals("个位数日期不补零 → 1月5日 · 周二", "1月5日 · 周二", DateText.dateLabel(LocalDate.of(2027, 1, 5)))
    }

    // ---------- shortDateTime / clock ----------

    @Test
    fun shortDateTime_formatsInExplicitZone() {
        // 2026-12-22 18:39:00 Asia/Shanghai = 2026-12-22T10:39:00Z
        val ts = 1_797_935_940_000L
        assertEquals("上海时区应显示 12/22 18:39", "12/22 18:39", DateText.shortDateTime(ts, shanghai))
        assertEquals("同一时间戳按 UTC 显示 10:39", "12/22 10:39", DateText.shortDateTime(ts, ZoneId.of("UTC")))

        // 2026-12-22 07:30:00 Asia/Shanghai = 2026-12-21T23:30:00Z
        // 跨 UTC 日界线：按上海时区是 12/22，按 UTC 是 12/21
        val crossDay = 1_797_895_800_000L
        assertEquals("跨日界线应按传入时区分组 → 12/22 07:30", "12/22 07:30", DateText.shortDateTime(crossDay, shanghai))
        assertEquals("同一时间戳按 UTC 显示 12/21 23:30", "12/21 23:30", DateText.shortDateTime(crossDay, ZoneId.of("UTC")))

        // 2026-01-05 08:05:00 Asia/Shanghai = 2026-01-05T00:05:00Z：月/日/时/分都补零
        val padded = 1_767_571_500_000L
        assertEquals("月日时分都应补零 → 01/05 08:05", "01/05 08:05", DateText.shortDateTime(padded, shanghai))
    }

    @Test
    fun clock_formatsHourAndMinuteInExplicitZone() {
        // 2026-12-22 18:39:00 Asia/Shanghai = 2026-12-22T10:39:00Z
        val ts = 1_797_935_940_000L
        assertEquals("上海时区应显示 18:39", "18:39", DateText.clock(ts, shanghai))
        assertEquals("同一时间戳按 UTC 显示 10:39", "10:39", DateText.clock(ts, ZoneId.of("UTC")))

        // 2026-01-05 08:05:00 Asia/Shanghai = 2026-01-05T00:05:00Z
        val padded = 1_767_571_500_000L
        assertEquals("时和分都应补零 → 08:05", "08:05", DateText.clock(padded, shanghai))

        // 午夜 00:00：2026-12-22 00:00 Asia/Shanghai = 2026-12-21T16:00:00Z
        val midnight = 1_797_868_800_000L
        assertEquals("午夜应显示 00:00", "00:00", DateText.clock(midnight, shanghai))
    }

    // ---------- weekShort ----------

    @Test
    fun weekShort_mapsMondayThroughSunday() {
        val monday = LocalDate.of(2026, 12, 21) // 周一
        val expected = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        expected.forEachIndexed { index, label ->
            assertEquals(
                "2026-12-${21 + index} 应显示 $label",
                label,
                DateText.weekShort(monday.plusDays(index.toLong())),
            )
        }
    }
}

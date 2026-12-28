package com.focuspet.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 日期 / 时间 / 分钟数的展示格式（纯 Kotlin，方便单测与复用）。 */
object DateText {
    private val WEEK_CN = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun today(zone: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDate.now(zone)

    fun dateKey(ts: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(ts).atZone(zone).toLocalDate().toString()

    /** 「12月22日 · 周二」 */
    fun dateLabel(date: LocalDate): String =
        "${date.monthValue}月${date.dayOfMonth}日 · ${WEEK_CN[date.dayOfWeek.value - 1]}"

    /** 「12/22 18:39」 */
    fun shortDateTime(ts: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(ts).atZone(zone)
        return "%02d/%02d %02d:%02d".format(t.monthValue, t.dayOfMonth, t.hour, t.minute)
    }

    /** 「18:39」 */
    fun clock(ts: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(ts).atZone(zone)
        return "%02d:%02d".format(t.hour, t.minute)
    }

    fun weekShort(date: LocalDate): String = WEEK_CN[date.dayOfWeek.value - 1]

    /** 秒 → 「25:00」 */
    fun timerText(remainingMs: Long): String {
        val sec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L).toInt()
        return "%02d:%02d".format(sec / 60, sec % 60)
    }

    /** 分钟 → 「25 分钟」 */
    fun minutesText(min: Int): String = "$min 分钟"
}

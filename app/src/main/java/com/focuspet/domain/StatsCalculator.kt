package com.focuspet.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class DailyStat(val date: LocalDate, val focusCount: Int, val focusMinutes: Int)

data class FocusStats(
    val todayCount: Int = 0,
    val todayMinutes: Int = 0,
    val week: List<DailyStat> = emptyList(),
    val weekMinutes: Int = 0,
    val totalCount: Int = 0,
    val totalMinutes: Int = 0,
)

/** 本地统计（全离线）：只统计 FOCUS 且 COMPLETED 的记录；按本地自然日分组。 */
object StatsCalculator {
    fun compute(sessions: List<FocusSession>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): FocusStats {
        val done = sessions.filter { it.kind == "FOCUS" && it.result == "COMPLETED" }
        val byDate = done.groupBy { Instant.ofEpochMilli(it.endAt ?: it.startAt).atZone(zone).toLocalDate() }
        val week = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val list = byDate[d].orEmpty()
            DailyStat(d, list.size, list.sumOf { it.plannedMin })
        }
        val todayList = byDate[today].orEmpty()
        return FocusStats(
            todayCount = todayList.size,
            todayMinutes = todayList.sumOf { it.plannedMin },
            week = week,
            weekMinutes = week.sumOf { it.focusMinutes },
            totalCount = done.size,
            totalMinutes = done.sumOf { it.plannedMin },
        )
    }

    /** 最近 N 条记录（按结束时间倒序；进行中的排最前）。 */
    fun recent(sessions: List<FocusSession>, limit: Int = 20): List<FocusSession> =
        sessions.sortedByDescending { it.endAt ?: it.startAt }.take(limit)
}

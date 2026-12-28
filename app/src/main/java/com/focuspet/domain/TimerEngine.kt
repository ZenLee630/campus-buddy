package com.focuspet.domain

import kotlinx.serialization.Serializable

enum class TimerPhase { IDLE, FOCUSING, PAUSED, BREAKING }

enum class TimerKind { FOCUS, SHORT_BREAK, LONG_BREAK }

/**
 * 计时状态机（纯 Kotlin，无 Android 依赖，方便单测）。
 *
 * 关键设计：不存「剩余秒数」，只存开始时间戳 startedAt 与暂停前已累计的 elapsedBeforePauseMs，
 * 剩余时间永远用 now 现算——切后台、锁屏、杀进程都不会把时间算丢。
 *
 * 状态流转（对应草案 4.1）：
 *   Idle --start(FOCUS)--> Focusing --pause--> Paused --resume--> Focusing
 *   Focusing --abandon--> Idle（记 ABANDONED，心情 -5）
 *   Focusing --到点/补记--> Idle（记 COMPLETED，经验 +10、心情 +2、轮次 +1）
 *   Idle --start(SHORT/LONG_BREAK)--> Breaking --到点--> Idle
 *   Breaking --abandon--> Idle（记 ABANDONED，不扣心情）
 */
@Serializable
data class TimerState(
    val phase: TimerPhase = TimerPhase.IDLE,
    val kind: TimerKind = TimerKind.FOCUS,
    val plannedMs: Long = 0L,
    val startedAt: Long = 0L,
    /** 暂停前已经走过的毫秒数。 */
    val elapsedBeforePauseMs: Long = 0L,
    /** 本次计时最初的开始时间（写记录用），暂停/继续不会改它。 */
    val originStartAt: Long = 0L,
) {
    val isRunning: Boolean get() = phase == TimerPhase.FOCUSING || phase == TimerPhase.BREAKING
    val isActive: Boolean get() = phase != TimerPhase.IDLE
    val isFocus: Boolean get() = kind == TimerKind.FOCUS
}

object TimerEngine {
    /** 已走过的毫秒数（现算）。 */
    fun elapsed(state: TimerState, now: Long): Long = when (state.phase) {
        TimerPhase.IDLE -> 0L
        TimerPhase.PAUSED -> state.elapsedBeforePauseMs
        else -> state.elapsedBeforePauseMs + (now - state.startedAt).coerceAtLeast(0L)
    }

    /** 剩余毫秒数（现算，不为负）。 */
    fun remaining(state: TimerState, now: Long): Long =
        (state.plannedMs - elapsed(state, now)).coerceAtLeast(0L)

    fun isFinished(state: TimerState, now: Long): Boolean =
        state.isRunning && elapsed(state, now) >= state.plannedMs

    /** 进度 0f..1f（用于进度条）。 */
    fun progress(state: TimerState, now: Long): Float {
        if (state.plannedMs <= 0L) return 0f
        return (elapsed(state, now).toFloat() / state.plannedMs.toFloat()).coerceIn(0f, 1f)
    }

    fun start(state: TimerState, kind: TimerKind, plannedMs: Long, now: Long): TimerState = TimerState(
        phase = if (kind == TimerKind.FOCUS) TimerPhase.FOCUSING else TimerPhase.BREAKING,
        kind = kind,
        plannedMs = plannedMs,
        startedAt = now,
        elapsedBeforePauseMs = 0L,
        originStartAt = now,
    )

    fun pause(state: TimerState, now: Long): TimerState {
        if (!state.isRunning) return state
        return state.copy(
            phase = TimerPhase.PAUSED,
            elapsedBeforePauseMs = elapsed(state, now),
            startedAt = 0L,
        )
    }

    fun resume(state: TimerState, now: Long): TimerState {
        if (state.phase != TimerPhase.PAUSED) return state
        return state.copy(
            phase = if (state.kind == TimerKind.FOCUS) TimerPhase.FOCUSING else TimerPhase.BREAKING,
            startedAt = now,
        )
    }

    /** 放弃：回到待机，不计完成。 */
    fun abandon(state: TimerState): TimerState = TimerState(phase = TimerPhase.IDLE)

    /** 番茄完成：回待机（轮次由 GrowthRules 累加到 PetState.roundCount）。 */
    fun finishFocus(state: TimerState): TimerState = TimerState(phase = TimerPhase.IDLE)

    /** 休息完成：回待机。 */
    fun finishBreak(state: TimerState): TimerState = TimerState(phase = TimerPhase.IDLE)

    /** 完成 N 个番茄后建议的休息：每 4 个建议长休，否则短休。 */
    fun nextBreakKind(afterCompletedRounds: Int): TimerKind =
        if (afterCompletedRounds > 0 && afterCompletedRounds % 4 == 0) TimerKind.LONG_BREAK else TimerKind.SHORT_BREAK
}

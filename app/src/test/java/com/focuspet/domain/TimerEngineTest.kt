package com.focuspet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TimerEngine 单元测试（v3.2：TimerState / start 不再有 intent）。
 * 全部使用固定时间戳 t0 + 显式 now 推进，不依赖真实时钟。
 */
class TimerEngineTest {

    private val t0 = 1_700_000_000_000L
    private val focusMs = 25 * 60 * 1000L
    private val shortBreakMs = 5 * 60 * 1000L
    private val longBreakMs = 15 * 60 * 1000L

    private fun startFocus() = TimerEngine.start(TimerState(), TimerKind.FOCUS, focusMs, t0)

    // ---------- start ----------

    @Test
    fun startFocus_entersFocusing_andRecordsFields() {
        val state = TimerEngine.start(TimerState(), TimerKind.FOCUS, focusMs, t0)

        assertEquals("FOCUS 应进入 FOCUSING", TimerPhase.FOCUSING, state.phase)
        assertEquals("kind 应保留", TimerKind.FOCUS, state.kind)
        assertEquals("plannedMs 应原样记录", focusMs, state.plannedMs)
        assertEquals("originStartAt 应记录本次开始时间", t0, state.originStartAt)
        assertEquals("startedAt 应记录本次开始时间", t0, state.startedAt)
        assertEquals("elapsedBeforePauseMs 初始为 0", 0L, state.elapsedBeforePauseMs)
        assertTrue("FOCUSING 属于运行中", state.isRunning)
        assertTrue("FOCUSING 属于进行中", state.isActive)
        assertTrue("FOCUS 是专注", state.isFocus)
    }

    @Test
    fun startBreak_entersBreaking_andRecordsFields() {
        for (kind in listOf(TimerKind.SHORT_BREAK, TimerKind.LONG_BREAK)) {
            val planned = if (kind == TimerKind.SHORT_BREAK) shortBreakMs else longBreakMs
            val state = TimerEngine.start(TimerState(), kind, planned, t0)

            assertEquals("$kind 应进入 BREAKING", TimerPhase.BREAKING, state.phase)
            assertEquals("kind 应保留", kind, state.kind)
            assertEquals("plannedMs 应原样记录", planned, state.plannedMs)
            assertEquals("originStartAt 应记录本次开始时间", t0, state.originStartAt)
            assertEquals("startedAt 应记录本次开始时间", t0, state.startedAt)
            assertEquals("elapsedBeforePauseMs 初始为 0", 0L, state.elapsedBeforePauseMs)
            assertTrue("休息计时也算运行中", state.isRunning)
            assertTrue("休息计时也算进行中", state.isActive)
            assertFalse("休息计时不是专注", state.isFocus)
        }
    }

    // ---------- elapsed / remaining ----------

    @Test
    fun elapsedAndRemaining_whileRunning_areComputedFromNow() {
        val state = startFocus()

        assertEquals("刚开始 elapsed 为 0", 0L, TimerEngine.elapsed(state, t0))
        assertEquals("刚开始 remaining 等于计划时长", focusMs, TimerEngine.remaining(state, t0))
        assertEquals("跑了 60 秒", 60_000L, TimerEngine.elapsed(state, t0 + 60_000L))
        assertEquals("剩余 = 计划 - 已过", focusMs - 60_000L, TimerEngine.remaining(state, t0 + 60_000L))
        assertEquals("到点 elapsed 等于计划", focusMs, TimerEngine.elapsed(state, t0 + focusMs))
        assertEquals("到点 remaining 为 0", 0L, TimerEngine.remaining(state, t0 + focusMs))
        assertEquals("超时后 elapsed 继续累计", focusMs + 5_000L, TimerEngine.elapsed(state, t0 + focusMs + 5_000L))
        assertEquals("超时后 remaining 不为负", 0L, TimerEngine.remaining(state, t0 + focusMs + 5_000L))
        assertEquals("now 早于 startedAt 时 elapsed 不为负", 0L, TimerEngine.elapsed(state, t0 - 5_000L))
        assertEquals("now 早于 startedAt 时 remaining 仍为计划时长", focusMs, TimerEngine.remaining(state, t0 - 5_000L))
    }

    @Test
    fun pause_freezesElapsedAndRemaining() {
        val running = startFocus()
        val paused = TimerEngine.pause(running, t0 + 60_000L)

        assertEquals("暂停进入 PAUSED", TimerPhase.PAUSED, paused.phase)
        assertEquals("暂停时把已走时间存进 elapsedBeforePauseMs", 60_000L, paused.elapsedBeforePauseMs)
        assertEquals("暂停时保留原始开始时间", t0, paused.originStartAt)
        assertEquals("暂停不清空 kind / plannedMs", focusMs, paused.plannedMs)
        assertEquals("暂停不清空 kind", TimerKind.FOCUS, paused.kind)
        assertFalse("暂停不算运行中", paused.isRunning)
        assertTrue("暂停仍算进行中", paused.isActive)
        assertEquals("暂停时 elapsed = 已累计", 60_000L, TimerEngine.elapsed(paused, t0 + 60_000L))
        assertEquals("暂停期间时间冻结", 60_000L, TimerEngine.elapsed(paused, t0 + 600_000L))
        assertEquals("暂停期间 remaining 冻结", focusMs - 60_000L, TimerEngine.remaining(paused, t0 + 600_000L))
    }

    @Test
    fun resume_continuesFromRemaining_ignoringPausedTime() {
        val running = startFocus()
        val paused = TimerEngine.pause(running, t0 + 60_000L)
        val resumedAt = t0 + 160_000L // 暂停了 100 秒
        val resumed = TimerEngine.resume(paused, resumedAt)

        assertEquals("继续后回到 FOCUSING", TimerPhase.FOCUSING, resumed.phase)
        assertEquals("重新以 now 作为 startedAt", resumedAt, resumed.startedAt)
        assertEquals("保留暂停前累计", 60_000L, resumed.elapsedBeforePauseMs)
        assertEquals("originStartAt 不变", t0, resumed.originStartAt)
        assertEquals("刚继续时 elapsed 不跳", 60_000L, TimerEngine.elapsed(resumed, resumedAt))
        assertEquals("刚继续时 remaining 从剩余接着走", focusMs - 60_000L, TimerEngine.remaining(resumed, resumedAt))
        assertEquals("继续后再跑 30 秒", 90_000L, TimerEngine.elapsed(resumed, resumedAt + 30_000L))
        assertEquals("继续后再跑 30 秒后的 remaining", focusMs - 90_000L, TimerEngine.remaining(resumed, resumedAt + 30_000L))
    }

    @Test
    fun totalElapsedAcrossPause_countsOnlyActiveTime() {
        // 跑 40s → 暂停 120s → 再跑 20s：总耗时 60s，不是 180s
        val paused = TimerEngine.pause(startFocus(), t0 + 40_000L)
        val resumed = TimerEngine.resume(paused, t0 + 160_000L)
        val end = t0 + 180_000L

        assertEquals("总耗时只算专注时间，不含暂停", 60_000L, TimerEngine.elapsed(resumed, end))
        assertEquals("剩余 = 25 分钟 - 60 秒", focusMs - 60_000L, TimerEngine.remaining(resumed, end))
        assertEquals(
            "进度应等于 60s / 25min",
            60_000.0 / focusMs.toDouble(),
            TimerEngine.progress(resumed, end).toDouble(),
            1e-6,
        )
    }

    @Test
    fun pauseAndResume_areNoOpsInWrongPhase() {
        val idle = TimerState()
        assertEquals("IDLE 调 pause 应原样返回", idle, TimerEngine.pause(idle, t0))

        val running = startFocus()
        assertEquals("运行中调 resume 应原样返回", running, TimerEngine.resume(running, t0 + 1_000L))

        val paused = TimerEngine.pause(running, t0 + 1_000L)
        assertEquals("已暂停再 pause 应原样返回", paused, TimerEngine.pause(paused, t0 + 2_000L))
    }

    @Test
    fun pauseAndResume_breakTimer_returnsToBreaking() {
        val breaking = TimerEngine.start(TimerState(), TimerKind.LONG_BREAK, longBreakMs, t0)
        val paused = TimerEngine.pause(breaking, t0 + 30_000L)

        assertEquals("休息也能暂停", TimerPhase.PAUSED, paused.phase)
        assertEquals("休息暂停期间冻结", 30_000L, TimerEngine.elapsed(paused, t0 + 300_000L))

        val resumed = TimerEngine.resume(paused, t0 + 300_000L)
        assertEquals("休息计时继续后回到 BREAKING", TimerPhase.BREAKING, resumed.phase)
        assertEquals("休息计时继续后 elapsed 接着走", 45_000L, TimerEngine.elapsed(resumed, t0 + 315_000L))
        assertEquals("休息计时 remaining 正确", longBreakMs - 45_000L, TimerEngine.remaining(resumed, t0 + 315_000L))
        assertFalse("休息继续后仍不是专注", resumed.isFocus)
    }

    // ---------- isFinished / progress ----------

    @Test
    fun isFinished_trueOnlyWhenRunningAndElapsedReachesPlanned() {
        val running = startFocus()

        assertFalse("差 1ms 不算完成", TimerEngine.isFinished(running, t0 + focusMs - 1))
        assertTrue("恰好到点算完成", TimerEngine.isFinished(running, t0 + focusMs))
        assertTrue("超时也算完成", TimerEngine.isFinished(running, t0 + focusMs + 1_000L))
        assertFalse("IDLE 不算完成", TimerEngine.isFinished(TimerState(), t0 + focusMs))

        val pausedBeforeEnd = TimerEngine.pause(running, t0 + 60_000L)
        assertFalse("暂停中即使 now 超过计划点也不算完成", TimerEngine.isFinished(pausedBeforeEnd, t0 + focusMs + 1))

        val pausedAtEnd = TimerEngine.pause(running, t0 + focusMs)
        assertFalse("到点瞬间暂停（非运行中）不算完成", TimerEngine.isFinished(pausedAtEnd, t0 + focusMs))
    }

    @Test
    fun progress_isZeroToOne_andClamped() {
        val running = startFocus()

        assertEquals("刚开始进度 0", 0.0, TimerEngine.progress(running, t0).toDouble(), 1e-6)
        assertEquals("半程进度 0.5", 0.5, TimerEngine.progress(running, t0 + focusMs / 2).toDouble(), 1e-6)
        assertEquals("到点进度 1", 1.0, TimerEngine.progress(running, t0 + focusMs).toDouble(), 1e-6)
        assertEquals("超时后进度钳到 1，不越界", 1.0, TimerEngine.progress(running, t0 + focusMs * 2).toDouble(), 1e-6)
        assertEquals("now 早于开始时间时进度钳到 0", 0.0, TimerEngine.progress(running, t0 - 10_000L).toDouble(), 1e-6)
        assertEquals("IDLE 进度为 0", 0.0, TimerEngine.progress(TimerState(), t0).toDouble(), 1e-6)
        assertEquals(
            "plannedMs=0 时进度为 0（不除零）",
            0.0,
            TimerEngine.progress(TimerState(phase = TimerPhase.FOCUSING, plannedMs = 0L), t0).toDouble(),
            1e-6,
        )

        val paused = TimerEngine.pause(running, t0 + 60_000L)
        assertEquals(
            "暂停时进度冻结在 60s 处",
            60_000.0 / focusMs.toDouble(),
            TimerEngine.progress(paused, t0 + 600_000L).toDouble(),
            1e-6,
        )
    }

    // ---------- abandon / finish ----------

    @Test
    fun abandon_finishFocus_finishBreak_allReturnToIdle() {
        val running = startFocus()
        val paused = TimerEngine.pause(running, t0 + 1_000L)
        val breaking = TimerEngine.start(TimerState(), TimerKind.SHORT_BREAK, shortBreakMs, t0)

        val transitions = listOf(
            "放弃专注" to TimerEngine.abandon(running),
            "放弃暂停中的专注" to TimerEngine.abandon(paused),
            "放弃休息" to TimerEngine.abandon(breaking),
            "完成专注" to TimerEngine.finishFocus(running),
            "完成休息" to TimerEngine.finishBreak(breaking),
        )
        transitions.forEach { (label, next) ->
            assertEquals("$label 后应回 IDLE", TimerPhase.IDLE, next.phase)
            assertFalse("$label 后不再是运行中", next.isRunning)
            assertFalse("$label 后不再进行中", next.isActive)
            assertEquals("$label 后应清空计时状态（回到默认 IDLE）", TimerState(), next)
            assertEquals("$label 后 elapsed 为 0", 0L, TimerEngine.elapsed(next, t0 + 1_000_000L))
        }
    }

    // ---------- nextBreakKind ----------

    @Test
    fun nextBreakKind_suggestsLongBreakEveryFourRounds() {
        assertEquals("0 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(0))
        assertEquals("1 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(1))
        assertEquals("2 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(2))
        assertEquals("3 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(3))
        assertEquals("4 轮 → 长休", TimerKind.LONG_BREAK, TimerEngine.nextBreakKind(4))
        assertEquals("5 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(5))
        assertEquals("6 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(6))
        assertEquals("7 轮 → 短休", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(7))
        assertEquals("8 轮 → 长休", TimerKind.LONG_BREAK, TimerEngine.nextBreakKind(8))
        assertEquals("12 轮 → 长休", TimerKind.LONG_BREAK, TimerEngine.nextBreakKind(12))
        assertEquals("负数按短休兜底", TimerKind.SHORT_BREAK, TimerEngine.nextBreakKind(-4))
    }
}

package com.studytimer.app.domain.model

import com.studytimer.app.data.db.ActiveTimerStateEntity
import com.studytimer.app.data.db.CompletionDraftEntity
import com.studytimer.app.domain.timer.EngineEffect
import com.studytimer.app.domain.timer.TimerCommand
import com.studytimer.app.domain.timer.TimerEngine
import com.studytimer.app.i18n.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTimerNotificationTest {
    private val engine = TimerEngine()
    private val policy = TimerPolicy(
        focusDurationMs = 120_000L,
        shortBreakDurationMs = 60_000L,
        longBreakDurationMs = 180_000L,
        longBreakInterval = 2,
        customCountdownDurationMs = 90_000L,
        autoStartBreak = true,
    )

    private fun at(delta: Long) = ClockSample(10_000L + delta, 1_700_000_000_000L + delta, 1)

    private fun start(mode: TimerMode) = engine.reduce(
        ActiveTimerState.initial(mode, policy).copy(subjectId = "math"),
        TimerCommand.Start, at(0), policy,
    ).state

    @Test
    fun stopwatchUsesSystemClockWithoutInventingAProgressTarget() {
        val state = start(TimerMode.STOPWATCH)
        val spec = OngoingTimerNotificationResolver.resolve(state, at(8_000), policy, "高数")!!
        assertTrue(spec.title.startsWith("高数 · "))
        assertTrue(spec.hasSubject)
        assertNull(spec.progress)
        assertFalse(spec.chronometerCountDown)
        assertEquals(at(0).wallClockMs, spec.chronometerBaseWallMs)
        assertFalse(OngoingTimerNotificationResolver.resolve(state, at(0), policy, "  ")!!.hasSubject)
    }

    @Test
    fun countdownPauseAndResumeExcludePausedTimeAndStopAtZero() {
        val state = start(TimerMode.CUSTOM_COUNTDOWN)
        val first = OngoingTimerNotificationResolver.resolve(state, at(20_000), policy)!!
        assertEquals(at(90_000).wallClockMs, first.chronometerBaseWallMs)
        assertEquals(listOf(90_000), first.progress!!.lengths)
        assertEquals(20_000, first.progress.valueAt(at(20_000).elapsedRealtimeMs))
        val paused = engine.reduce(state, TimerCommand.Pause, at(20_000), policy).state
        val frozen = OngoingTimerNotificationResolver.resolve(paused, at(45_000), policy)!!
        assertNull(frozen.progress)
        assertFalse(frozen.useChronometer)
        assertTrue(frozen.statusText.contains("01:10"))
        val resumed = engine.reduce(paused, TimerCommand.Resume, at(45_000), policy).state
        val bar = OngoingTimerNotificationResolver.resolve(resumed, at(55_000), policy)!!.progress!!
        assertEquals(30_000, bar.valueAt(at(55_000).elapsedRealtimeMs))
        assertEquals(at(115_000).elapsedRealtimeMs, bar.endElapsedMs)
        assertEquals(90_000, bar.valueAt(at(130_000).elapsedRealtimeMs))
        assertNull(OngoingTimerNotificationResolver.resolve(resumed, at(130_000), policy)!!.progress)
    }

    @Test
    fun pomodoroUsesRealPhasesAndLocalizedNextDuration() {
        val focus = start(TimerMode.POMODORO)
        val previous = Language.current
        try {
            Language.current = Language.CHINESE
            val first = OngoingTimerNotificationResolver.resolve(focus, at(0), policy)!!
            assertEquals(listOf(120_000, 60_000, 120_000, 180_000), first.progress!!.lengths)
            assertTrue(first.statusText.contains("短休息 01:00"))
            val rest = engine.reduce(focus, TimerCommand.Reconcile, at(125_000), policy).state
            val second = OngoingTimerNotificationResolver.resolve(rest, at(125_000), policy)!!
            assertEquals(1, second.progress!!.segment)
            assertEquals(125_000, second.progress.valueAt(at(125_000).elapsedRealtimeMs))
            assertTrue(second.statusText.contains("专注 02:00"))
            assertEquals(listOf(OngoingNotificationAction.PAUSE), second.actions)
            Language.current = Language.ENGLISH
            val last = focus.copy(completedFocusCountInCycle = 1)
            val spec = OngoingTimerNotificationResolver.resolve(last, at(5_000), policy)!!
            assertTrue(spec.statusText.contains("Long break 03:00"))
            assertEquals(185_000, spec.progress!!.valueAt(at(5_000).elapsedRealtimeMs))
            val longBreak = engine.reduce(last, TimerCommand.Reconcile, at(125_000), policy).state
            assertEquals(3, OngoingTimerNotificationResolver.resolve(longBreak, at(125_000), policy)!!.progress!!.segment)
        } finally {
            Language.current = previous
        }
    }

    @Test
    fun changingPresetKeepsTheCurrentSegmentLength() {
        val focus = start(TimerMode.POMODORO)
        val changed = policy.copy(focusDurationMs = 300_000L)
        val bar = OngoingTimerNotificationResolver.resolve(focus, at(10_000), changed)!!.progress!!
        assertEquals(listOf(120_000, 60_000, 300_000, 180_000), bar.lengths)
        assertEquals(10_000, bar.valueAt(at(10_000).elapsedRealtimeMs))
    }

    @Test
    fun selectedSubjectSurvivesPersistenceAndCompletionForEachMode() {
        TimerMode.entries.forEach { mode ->
            val state = ActiveTimerStateEntity.fromDomain(start(mode)).toDomain()
            assertEquals("math", state.subjectId)
            val command = if (mode == TimerMode.STOPWATCH) TimerCommand.FinishEarly else TimerCommand.Reconcile
            val result = engine.reduce(state, command, at(120_000), policy)
            val draft = result.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
            assertEquals("math", CompletionDraftEntity.fromDomain(draft).toDomain().subjectId)
        }
    }
}

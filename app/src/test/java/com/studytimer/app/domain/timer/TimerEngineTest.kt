package com.studytimer.app.domain.timer

import com.studytimer.app.domain.model.ActiveTimerState
import com.studytimer.app.domain.model.ClockSample
import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.OneSessionOverride
import com.studytimer.app.domain.model.OneSessionStage
import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.model.PomodoroPreset
import com.studytimer.app.domain.model.PomodoroTiming
import com.studytimer.app.domain.model.TimerPreset
import com.studytimer.app.domain.model.RecoveryNotice
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPhase
import com.studytimer.app.domain.model.TimerPolicy
import com.studytimer.app.domain.model.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerEngineTest {

    private var idSeq = 0
    private val engine = TimerEngine { "seg-${++idSeq}" }
    private val defaultPolicy = TimerPolicy() // 25/5/15, interval 4, auto-starts OFF

    @Test
    fun pomodoroFullFourFocusCycleQueuesLongBreakAndResets() {
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        var elapsed = 10_000L
        var wall = 1_700_000_000_000L

        for (cycle in 1..4) {
            assertEquals(TimerPhase.FOCUS, state.phase)
            val started = engine.reduce(state, TimerCommand.Start, ClockSample(elapsed, wall, 1), defaultPolicy)
            state = started.state
            val segId = state.segmentId!!
            val alarm = started.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
            assertEquals(elapsed + defaultPolicy.focusDurationMs, alarm.triggerAtElapsedMs)
            assertEquals(segId, alarm.segmentId)

            elapsed += defaultPolicy.focusDurationMs
            wall += defaultPolicy.focusDurationMs
            val completed = engine.reduce(
                state,
                TimerCommand.AlarmFired(segId, state.generation),
                ClockSample(elapsed, wall, 1),
                defaultPolicy,
            )
            state = completed.state
            val draft = completed.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
            assertEquals(segId, draft.completionId)
            assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
            assertEquals(defaultPolicy.focusDurationMs, draft.actualDurationMs)
            assertEquals(cycle, state.completedFocusCountInCycle)

            val expectedBreak = if (cycle == 4) TimerPhase.LONG_BREAK else TimerPhase.SHORT_BREAK
            assertEquals(expectedBreak, state.phase)
            assertEquals(TimerStatus.IDLE, state.status)

            // Run the break to completion (no draft produced)
            val breakStart = engine.reduce(state, TimerCommand.Start, ClockSample(elapsed, wall, 1), defaultPolicy)
            state = breakStart.state
            val breakDur = defaultPolicy.durationFor(expectedBreak)
            elapsed += breakDur
            wall += breakDur
            val breakDone = engine.reduce(
                state,
                TimerCommand.AlarmFired(state.segmentId!!, state.generation),
                ClockSample(elapsed, wall, 1),
                defaultPolicy,
            )
            state = breakDone.state
            assertTrue(breakDone.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())
            assertEquals(TimerPhase.FOCUS, state.phase)
            assertEquals(if (cycle == 4) 0 else cycle, state.completedFocusCountInCycle)
        }
    }

    @Test
    fun finishEarlySavesActualDurationAndDoesNotIncrementLongBreakCounter() {
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        val t0 = ClockSample(1_000L, 1_700_000_000_000L, 1)
        state = engine.reduce(state, TimerCommand.Start, t0, defaultPolicy).state
        val segId = state.segmentId!!

        val elapsedWorked = 8L * 60_000L
        val t1 = ClockSample(1_000L + elapsedWorked, 1_700_000_000_000L + elapsedWorked, 1)
        val finished = engine.reduce(state, TimerCommand.FinishEarly, t1, defaultPolicy)

        assertEquals(TimerStatus.IDLE, finished.state.status)
        assertEquals(0, finished.state.completedFocusCountInCycle)
        assertTrue(finished.effects.any { it is EngineEffect.CancelAlarm })

        val draft = finished.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(segId, draft.completionId)
        assertEquals(CompletionStatus.FINISHED_EARLY, draft.completionStatus)
        assertEquals(elapsedWorked, draft.actualDurationMs)
    }

    @Test
    fun pauseResumeResetSkipAndStopCycleWorkCleanly() {
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        val started = engine.reduce(state, TimerCommand.Start, ClockSample(10_000L, 100_000L, 1), defaultPolicy)
        state = started.state
        val firstGen = state.generation

        // Pause after 5 minutes
        val paused = engine.reduce(state, TimerCommand.Pause, ClockSample(310_000L, 400_000L, 1), defaultPolicy)
        state = paused.state
        assertEquals(TimerStatus.PAUSED, state.status)
        assertEquals(20L * 60_000L, state.remainingAtAnchorMs)
        assertTrue(paused.effects.any { it is EngineEffect.CancelAlarm })
        assertTrue(state.generation > firstGen)

        // Resume 2 minutes later
        val resumed = engine.reduce(state, TimerCommand.Resume, ClockSample(430_000L, 520_000L, 1), defaultPolicy)
        state = resumed.state
        assertEquals(TimerStatus.RUNNING, state.status)
        val alarm = resumed.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
        assertEquals(430_000L + 20L * 60_000L, alarm.triggerAtElapsedMs)

        // Skip during running Focus is a strict no-op (break-only skip contract)
        val skipDuringFocus = engine.reduce(state, TimerCommand.SkipPhase, ClockSample(440_000L, 530_000L, 1), defaultPolicy)
        assertEquals(state, skipDuringFocus.state)
        assertTrue(skipDuringFocus.effects.isEmpty())

        // Reset Focus works cleanly
        val resetFocus = engine.reduce(state, TimerCommand.Reset, ClockSample(442_000L, 532_000L, 1), defaultPolicy)
        assertEquals(TimerStatus.IDLE, resetFocus.state.status)
        assertEquals(TimerPhase.FOCUS, resetFocus.state.phase)
        assertTrue(resetFocus.effects.any { it is EngineEffect.CancelAlarm })

        // Stop cycle clears count and phase
        val withProgress = state.copy(completedFocusCountInCycle = 3, phase = TimerPhase.SHORT_BREAK)
        val stopped = engine.reduce(withProgress, TimerCommand.StopCycle, ClockSample(450_000L, 540_000L, 1), defaultPolicy)
        assertEquals(TimerPhase.FOCUS, stopped.state.phase)
        assertEquals(0, stopped.state.completedFocusCountInCycle)
        assertEquals(TimerStatus.IDLE, stopped.state.status)
    }

    @Test
    fun stopwatchTracksAccuratelyWithoutSchedulingAlarms() {
        var state = ActiveTimerState.initial(TimerMode.STOPWATCH, defaultPolicy)
        val start = engine.reduce(state, TimerCommand.Start, ClockSample(5_000L, 500_000L, 3), defaultPolicy)
        state = start.state
        assertTrue(start.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().isEmpty())

        val midDisplay = engine.computeDisplay(state, ClockSample(65_000L, 560_000L, 3), defaultPolicy)
        assertEquals(60_000L, midDisplay.displayMs)

        val paused = engine.reduce(state, TimerCommand.Pause, ClockSample(65_000L, 560_000L, 3), defaultPolicy)
        state = paused.state
        assertEquals(60_000L, state.accumulatedElapsedMs)

        val resumed = engine.reduce(state, TimerCommand.Resume, ClockSample(100_000L, 595_000L, 3), defaultPolicy)
        state = resumed.state
        assertTrue(resumed.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().isEmpty())

        val finished = engine.reduce(state, TimerCommand.FinishEarly, ClockSample(130_000L, 625_000L, 3), defaultPolicy)
        val draft = finished.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(90_000L, draft.actualDurationMs)
        assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
        assertEquals(TimerMode.STOPWATCH, draft.mode)
    }

    @Test
    fun sameBootIgnoresWallClockJumpsAndReanchorsOnCheckpoint() {
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        state = engine.reduce(state, TimerCommand.Start, ClockSample(10_000L, 1_000_000L, 5), defaultPolicy).state

        // Wall clock jumps +3 hours while elapsedRealtime only advances 2 minutes on same boot
        val jumpedSample = ClockSample(10_000L + 120_000L, 1_000_000L + 10_800_000L, 5)
        val display = engine.computeDisplay(state, jumpedSample, defaultPolicy)
        assertEquals(23L * 60_000L, display.displayMs)

        // Foreground reconcile re-anchors wallClockMs while preserving exact monotonic remaining
        val reconciled = engine.reduce(state, TimerCommand.Reconcile, jumpedSample, defaultPolicy)
        assertEquals(TimerStatus.RUNNING, reconciled.state.status)
        assertEquals(23L * 60_000L, reconciled.state.remainingAtAnchorMs)
        assertEquals(jumpedSample.wallClockMs, reconciled.state.anchorWallClockMs)
    }

    @Test
    fun rebootClampsRemainingEvenWithPartialBackwardClockShiftAndPausesOnNegativeDelta() {
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        val t0 = ClockSample(50_000L, 2_000_000L, 10)
        state = engine.reduce(state, TimerCommand.Start, t0, defaultPolicy).state

        // Reboot (bootCount 10 -> 11), wall clock advanced only 1m even though 5m may have passed:
        // remaining is clamped strictly <= remainingAtAnchorMs (25m), yielding 24m.
        val rebootForward = ClockSample(5_000L, 2_000_000L + 60_000L, 11)
        val recovered = engine.reduce(state, TimerCommand.Reconcile, rebootForward, defaultPolicy)
        assertEquals(TimerStatus.RUNNING, recovered.state.status)
        assertEquals(24L * 60_000L, recovered.state.remainingAtAnchorMs)
        assertTrue(recovered.state.remainingAtAnchorMs <= state.remainingAtAnchorMs)
        val rescheduled = recovered.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
        assertEquals(5_000L + 24L * 60_000L, rescheduled.triggerAtElapsedMs)

        // Reboot with clearly unreliable backward wall clock (wallNow < anchorWall): pause + notice.
        val rebootBackward = ClockSample(3_000L, 1_900_000L, 12)
        val skewPaused = engine.reduce(recovered.state, TimerCommand.Reconcile, rebootBackward, defaultPolicy)
        assertEquals(TimerStatus.PAUSED, skewPaused.state.status)
        assertEquals(RecoveryNotice.CLOCK_SKEW_PAUSED, skewPaused.state.recoveryNotice)
        assertEquals(24L * 60_000L, skewPaused.state.remainingAtAnchorMs)
        assertTrue(skewPaused.effects.any { it is EngineEffect.CancelAlarm })
    }

    @Test
    fun unavailableBootCountOrMonotonicRegressionUsesConservativeFallback() {
        var state = ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, defaultPolicy.copy(customCountdownDurationMs = 10L * 60_000L))
        state = engine.reduce(state, TimerCommand.Start, ClockSample(100_000L, 5_000_000L, null), defaultPolicy.copy(customCountdownDurationMs = 10L * 60_000L)).state

        // Boot count null + forward wall delta of 4m -> 6m left
        val nullBootRecovery = engine.reduce(
            state,
            TimerCommand.Reconcile,
            ClockSample(50_000L, 5_000_000L + 4L * 60_000L, null),
            defaultPolicy.copy(customCountdownDurationMs = 10L * 60_000L),
        )
        assertEquals(TimerStatus.RUNNING, nullBootRecovery.state.status)
        assertEquals(6L * 60_000L, nullBootRecovery.state.remainingAtAnchorMs)

        // Same bootCount but monotonic sample regressed + negative wall delta -> pauses safely
        val startedWithBoot = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy),
            TimerCommand.Start,
            ClockSample(100_000L, 5_000_000L, 4),
            defaultPolicy,
        ).state
        val regressed = engine.reduce(
            startedWithBoot,
            TimerCommand.Reconcile,
            ClockSample(20_000L, 4_999_000L, 4),
            defaultPolicy,
        )
        assertEquals(TimerStatus.PAUSED, regressed.state.status)
        assertEquals(RecoveryNotice.CLOCK_SKEW_PAUSED, regressed.state.recoveryNotice)
    }

    @Test
    fun staleDuplicateOrEarlyAlarmsCannotCompleteWrongOrUndueSegment() {
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        val started = engine.reduce(state, TimerCommand.Start, ClockSample(10_000L, 1_000_000L, 1), defaultPolicy)
        state = started.state
        val seg1 = state.segmentId!!
        val gen1 = state.generation

        // 1. Alarm fires early (only 10m elapsed of 25m) -> must NOT complete, reschedules remaining 15m
        val early = engine.reduce(
            state,
            TimerCommand.AlarmFired(seg1, gen1),
            ClockSample(10_000L + 10L * 60_000L, 1_000_000L + 10L * 60_000L, 1),
            defaultPolicy,
        )
        assertEquals(TimerStatus.RUNNING, early.state.status)
        assertEquals(15L * 60_000L, early.state.remainingAtAnchorMs)
        assertTrue(early.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())

        // 2. User pauses and resumes (generation advances) -> old gen1 alarm is rejected as stale
        val paused = engine.reduce(early.state, TimerCommand.Pause, ClockSample(10_000L + 11L * 60_000L, 1_000_000L + 11L * 60_000L, 1), defaultPolicy).state
        val staleWhilePaused = engine.reduce(
            paused,
            TimerCommand.AlarmFired(seg1, gen1),
            ClockSample(10_000L + 30L * 60_000L, 1_000_000L + 30L * 60_000L, 1),
            defaultPolicy,
        )
        assertEquals(paused, staleWhilePaused.state)
        assertTrue(staleWhilePaused.effects.isEmpty())

        val resumed = engine.reduce(paused, TimerCommand.Resume, ClockSample(10_000L + 12L * 60_000L, 1_000_000L + 12L * 60_000L, 1), defaultPolicy).state
        val staleAfterResume = engine.reduce(
            resumed,
            TimerCommand.AlarmFired(seg1, gen1),
            ClockSample(10_000L + 40L * 60_000L, 1_000_000L + 40L * 60_000L, 1),
            defaultPolicy,
        )
        assertEquals(resumed, staleAfterResume.state)
        assertTrue(staleAfterResume.effects.isEmpty())

        // 3. Reset & start new segment -> old seg1 cannot complete seg2
        val reset = engine.reduce(resumed, TimerCommand.Reset, ClockSample(10_000L + 13L * 60_000L, 1_000_000L + 13L * 60_000L, 1), defaultPolicy).state
        val seg2State = engine.reduce(reset, TimerCommand.Start, ClockSample(10_000L + 14L * 60_000L, 1_000_000L + 14L * 60_000L, 1), defaultPolicy).state
        val wrongSeg = engine.reduce(
            seg2State,
            TimerCommand.AlarmFired(seg1, seg2State.generation),
            ClockSample(10_000L + 60L * 60_000L, 1_000_000L + 60L * 60_000L, 1),
            defaultPolicy,
        )
        assertEquals(seg2State, wrongSeg.state)
        assertTrue(wrongSeg.effects.isEmpty())
    }

    @Test
    fun boundedCatchUpWithBothAutoStartsNeverFabricatesHistoricFocusSessions() {
        val autoPolicy = defaultPolicy.copy(
            autoStartBreak = true,
            autoStartNextFocus = true,
            autoStartLiveGraceMs = 5_000L,
        )

        // Case A: Focus overdue by 2m (< 5m short break) -> 1 draft, starts short break with 3m left
        var state = ActiveTimerState.initial(TimerMode.POMODORO, autoPolicy)
        state = engine.reduce(state, TimerCommand.Start, ClockSample(1_000L, 1_000_000L, 1), autoPolicy).state
        val shortOverrun = engine.reduce(
            state,
            TimerCommand.Reconcile,
            ClockSample(1_000L + 27L * 60_000L, 1_000_000L + 27L * 60_000L, 1),
            autoPolicy,
        )
        assertEquals(1, shortOverrun.effects.filterIsInstance<EngineEffect.PersistDraft>().size)
        assertEquals(TimerPhase.SHORT_BREAK, shortOverrun.state.phase)
        assertEquals(TimerStatus.RUNNING, shortOverrun.state.status)
        assertEquals(3L * 60_000L, shortOverrun.state.remainingAtAnchorMs)

        // Case B: Focus overdue by 2 hours (covers focus + break + multiple hypothetical cycles)
        // -> emits ONLY 1 draft (the started focus), stops in IDLE on next FOCUS; never fabricates sessions.
        val longOverrun = engine.reduce(
            state,
            TimerCommand.Reconcile,
            ClockSample(1_000L + 145L * 60_000L, 1_000_000L + 145L * 60_000L, 1),
            autoPolicy,
        )
        val drafts = longOverrun.effects.filterIsInstance<EngineEffect.PersistDraft>()
        assertEquals(1, drafts.size)
        assertEquals(state.segmentId, drafts.single().draft.completionId)
        assertEquals(TimerPhase.FOCUS, longOverrun.state.phase)
        assertEquals(TimerStatus.IDLE, longOverrun.state.status)
        assertNull(longOverrun.state.segmentId)

        // Case C: Break overdue by 10m (> 5s live grace) with autoStartNextFocus ON -> stops IDLE on FOCUS
        val breakState = shortOverrun.state // 3m left at t = 1_000 + 27m
        val delayedBreakDone = engine.reduce(
            breakState,
            TimerCommand.Reconcile,
            ClockSample(1_000L + 40L * 60_000L, 1_000_000L + 40L * 60_000L, 1),
            autoPolicy,
        )
        assertEquals(TimerPhase.FOCUS, delayedBreakDone.state.phase)
        assertEquals(TimerStatus.IDLE, delayedBreakDone.state.status)
        assertTrue(delayedBreakDone.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())

        // Case D: Break completing within live grace (1s overrun) with autoStartNextFocus ON -> starts fresh FOCUS
        val timelyBreakDone = engine.reduce(
            breakState,
            TimerCommand.Reconcile,
            ClockSample(1_000L + 30L * 60_000L + 1_000L, 1_000_000L + 30L * 60_000L + 1_000L, 1),
            autoPolicy,
        )
        assertEquals(TimerPhase.FOCUS, timelyBreakDone.state.phase)
        assertEquals(TimerStatus.RUNNING, timelyBreakDone.state.status)
        assertEquals(autoPolicy.focusDurationMs, timelyBreakDone.state.remainingAtAnchorMs)
        assertNotNull(timelyBreakDone.state.segmentId)
    }

    @Test
    fun stopwatchRebootBackwardClockPausesWithoutLosingAccumulatedTime() {
        var state = ActiveTimerState.initial(TimerMode.STOPWATCH, defaultPolicy)
        state = engine.reduce(state, TimerCommand.Start, ClockSample(10_000L, 2_000_000L, 5), defaultPolicy).state
        // Same-boot checkpoint at +2m
        state = engine.reduce(state, TimerCommand.Reconcile, ClockSample(130_000L, 2_120_000L, 5), defaultPolicy).state
        assertEquals(120_000L, state.accumulatedElapsedMs)

        // Reboot with backward wall clock -> pauses safely keeping 2m accumulated
        val skew = engine.reduce(state, TimerCommand.Reconcile, ClockSample(2_000L, 2_000_000L, 6), defaultPolicy)
        assertEquals(TimerStatus.PAUSED, skew.state.status)
        assertEquals(RecoveryNotice.CLOCK_SKEW_PAUSED, skew.state.recoveryNotice)
        assertEquals(120_000L, skew.state.accumulatedElapsedMs)
    }

    @Test
    fun customCountdownSupportsDurationChangeNaturalCompletionAndFinishEarly() {
        val customPolicy = defaultPolicy.copy(customCountdownDurationMs = 10L * 60_000L)
        var state = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        state = engine.reduce(state, TimerCommand.SelectMode(TimerMode.CUSTOM_COUNTDOWN), ClockSample(1_000L, 1_000_000L, 1), customPolicy).state
        assertEquals(10L * 60_000L, state.plannedDurationMs)

        // Natural completion
        val started = engine.reduce(state, TimerCommand.Start, ClockSample(1_000L, 1_000_000L, 1), customPolicy).state
        val completed = engine.reduce(
            started,
            TimerCommand.AlarmFired(started.segmentId!!, started.generation),
            ClockSample(1_000L + 10L * 60_000L, 1_000_000L + 10L * 60_000L, 1),
            customPolicy,
        )
        val naturalDraft = completed.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(TimerMode.CUSTOM_COUNTDOWN, naturalDraft.mode)
        assertEquals(CompletionStatus.COMPLETED, naturalDraft.completionStatus)
        assertEquals(10L * 60_000L, naturalDraft.actualDurationMs)

        // Finish Early
        val started2 = engine.reduce(completed.state, TimerCommand.Start, ClockSample(700_000L, 1_700_000L, 1), customPolicy).state
        val early = engine.reduce(started2, TimerCommand.FinishEarly, ClockSample(880_000L, 1_880_000L, 1), customPolicy)
        val earlyDraft = early.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(CompletionStatus.FINISHED_EARLY, earlyDraft.completionStatus)
        assertEquals(180_000L, earlyDraft.actualDurationMs)
    }

    @Test
    fun skipPhaseIsNoOpForFocusAndWorksForIdleRunningAndPausedBreaks() {
        val sample = ClockSample(10_000L, 1_000_000L, 1)

        // 1. Focus IDLE, RUNNING, PAUSED -> SkipPhase is always a no-op
        val idleFocus = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        assertEquals(idleFocus, engine.reduce(idleFocus, TimerCommand.SkipPhase, sample, defaultPolicy).state)

        val runningFocus = engine.reduce(idleFocus, TimerCommand.Start, sample, defaultPolicy).state
        val skipRunningFocus = engine.reduce(runningFocus, TimerCommand.SkipPhase, ClockSample(20_000L, 1_010_000L, 1), defaultPolicy)
        assertEquals(runningFocus, skipRunningFocus.state)
        assertTrue(skipRunningFocus.effects.isEmpty())

        val pausedFocus = engine.reduce(runningFocus, TimerCommand.Pause, ClockSample(30_000L, 1_020_000L, 1), defaultPolicy).state
        val skipPausedFocus = engine.reduce(pausedFocus, TimerCommand.SkipPhase, ClockSample(35_000L, 1_025_000L, 1), defaultPolicy)
        assertEquals(pausedFocus, skipPausedFocus.state)
        assertTrue(skipPausedFocus.effects.isEmpty())

        // 2. Queued (IDLE) short break -> SkipPhase advances to FOCUS and keeps cycle progress
        val idleShortBreak = idleFocus.copy(
            phase = TimerPhase.SHORT_BREAK,
            plannedDurationMs = defaultPolicy.shortBreakDurationMs,
            remainingAtAnchorMs = defaultPolicy.shortBreakDurationMs,
            completedFocusCountInCycle = 2,
        )
        val skippedIdleBreak = engine.reduce(idleShortBreak, TimerCommand.SkipPhase, sample, defaultPolicy)
        assertEquals(TimerPhase.FOCUS, skippedIdleBreak.state.phase)
        assertEquals(TimerStatus.IDLE, skippedIdleBreak.state.status)
        assertEquals(2, skippedIdleBreak.state.completedFocusCountInCycle)
        assertTrue(skippedIdleBreak.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())

        // 3. RUNNING short break -> SkipPhase cancels alarm and advances to FOCUS
        val runningShortBreak = engine.reduce(idleShortBreak, TimerCommand.Start, sample, defaultPolicy).state
        val skippedRunningBreak = engine.reduce(runningShortBreak, TimerCommand.SkipPhase, ClockSample(40_000L, 1_030_000L, 1), defaultPolicy)
        assertEquals(TimerPhase.FOCUS, skippedRunningBreak.state.phase)
        assertEquals(TimerStatus.IDLE, skippedRunningBreak.state.status)
        assertTrue(skippedRunningBreak.effects.any { it is EngineEffect.CancelAlarm })

        // 4. PAUSED long break -> SkipPhase advances to FOCUS and resets cycle count to 0
        val idleLongBreak = idleFocus.copy(
            phase = TimerPhase.LONG_BREAK,
            plannedDurationMs = defaultPolicy.longBreakDurationMs,
            remainingAtAnchorMs = defaultPolicy.longBreakDurationMs,
            completedFocusCountInCycle = 4,
        )
        val runningLongBreak = engine.reduce(idleLongBreak, TimerCommand.Start, sample, defaultPolicy).state
        val pausedLongBreak = engine.reduce(runningLongBreak, TimerCommand.Pause, ClockSample(70_000L, 1_060_000L, 1), defaultPolicy).state
        val skippedPausedLongBreak = engine.reduce(pausedLongBreak, TimerCommand.SkipPhase, ClockSample(80_000L, 1_070_000L, 1), defaultPolicy)
        assertEquals(TimerPhase.FOCUS, skippedPausedLongBreak.state.phase)
        assertEquals(TimerStatus.IDLE, skippedPausedLongBreak.state.status)
        assertEquals(0, skippedPausedLongBreak.state.completedFocusCountInCycle)
        assertTrue(skippedPausedLongBreak.effects.any { it is EngineEffect.CancelAlarm })
        assertTrue(skippedPausedLongBreak.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())
    }

    @Test
    fun finishEarlyAndStopwatchAfterSameBootBackwardWallClockKeepOrderedTimestampsAndExactDuration() {
        val startWall = 1_700_000_000_000L
        val workedMs = 5L * 60_000L
        val backwardWall = startWall - 3_600_000L // Wall clock moved backward by 1 hour on same boot

        // 1. Pomodoro Focus Finish Early after backward wall-clock edit
        val focusStart = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy),
            TimerCommand.Start,
            ClockSample(10_000L, startWall, 7),
            defaultPolicy,
        ).state
        val focusFinished = engine.reduce(
            focusStart,
            TimerCommand.FinishEarly,
            ClockSample(10_000L + workedMs, backwardWall, 7),
            defaultPolicy,
        )
        val focusDraft = focusFinished.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(CompletionStatus.FINISHED_EARLY, focusDraft.completionStatus)
        assertEquals(workedMs, focusDraft.actualDurationMs)
        assertEquals(startWall, focusDraft.startedAtWallMs)
        assertEquals(startWall + workedMs, focusDraft.endedAtWallMs)
        assertTrue(focusDraft.endedAtWallMs >= focusDraft.startedAtWallMs)

        // 2. Stopwatch Finish after backward wall-clock edit
        val swStart = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, defaultPolicy),
            TimerCommand.Start,
            ClockSample(20_000L, startWall, 7),
            defaultPolicy,
        ).state
        val swFinished = engine.reduce(
            swStart,
            TimerCommand.FinishEarly,
            ClockSample(20_000L + workedMs, backwardWall, 7),
            defaultPolicy,
        )
        val swDraft = swFinished.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(CompletionStatus.COMPLETED, swDraft.completionStatus)
        assertEquals(workedMs, swDraft.actualDurationMs)
        assertEquals(startWall, swDraft.startedAtWallMs)
        assertEquals(startWall + workedMs, swDraft.endedAtWallMs)
        assertTrue(swDraft.endedAtWallMs >= swDraft.startedAtWallMs)

        // 3. Natural Focus completion after backward wall-clock edit keeps ordered timestamps too
        val naturalStart = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy),
            TimerCommand.Start,
            ClockSample(30_000L, startWall, 7),
            defaultPolicy,
        ).state
        val naturalDone = engine.reduce(
            naturalStart,
            TimerCommand.AlarmFired(naturalStart.segmentId!!, naturalStart.generation),
            ClockSample(30_000L + defaultPolicy.focusDurationMs, backwardWall, 7),
            defaultPolicy,
        )
        val naturalDraft = naturalDone.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(defaultPolicy.focusDurationMs, naturalDraft.actualDurationMs)
        assertEquals(startWall, naturalDraft.startedAtWallMs)
        assertEquals(startWall + defaultPolicy.focusDurationMs, naturalDraft.endedAtWallMs)
        assertTrue(naturalDraft.endedAtWallMs >= naturalDraft.startedAtWallMs)
    }

    @Test
    fun policyAndPresetChangesNeverDisturbRunningOrPausedSegmentAndApplyToNextPhase() {
        val shortPolicy = TimerPolicy(
            focusDurationMs = 1L * 60_000L,
            shortBreakDurationMs = 1L * 60_000L,
            longBreakDurationMs = 3L * 60_000L,
            longBreakInterval = 2,
            customCountdownDurationMs = 2L * 60_000L,
        )

        // Start a 25m focus under defaultPolicy
        val t0 = ClockSample(10_000L, 1_000_000L, 1)
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy),
            TimerCommand.Start,
            t0,
            defaultPolicy,
        ).state

        // Changing policy/preset while RUNNING must be a strict no-op
        val whileRunning = engine.reduce(started, TimerCommand.ApplyPolicyToIdle(shortPolicy), ClockSample(40_000L, 1_030_000L, 1), shortPolicy)
        assertEquals(started, whileRunning.state)
        assertTrue(whileRunning.effects.isEmpty())
        assertEquals(25L * 60_000L, whileRunning.state.plannedDurationMs)

        // Pause after 5m -> 20m remaining; changing policy while PAUSED must also be a strict no-op
        val paused = engine.reduce(started, TimerCommand.Pause, ClockSample(310_000L, 1_300_000L, 1), shortPolicy).state
        assertEquals(20L * 60_000L, paused.remainingAtAnchorMs)
        val whilePaused = engine.reduce(paused, TimerCommand.ApplyPolicyToIdle(shortPolicy), ClockSample(320_000L, 1_310_000L, 1), shortPolicy)
        assertEquals(paused, whilePaused.state)
        assertTrue(whilePaused.effects.isEmpty())

        // Resume and complete original 25m segment under new shortPolicy -> draft still records full 25m,
        // and the NEXT phase (Short Break) immediately uses the new 1m short break duration!
        val resumed = engine.reduce(paused, TimerCommand.Resume, ClockSample(330_000L, 1_320_000L, 1), shortPolicy).state
        val resumeAlarm = engine.reduce(paused, TimerCommand.Resume, ClockSample(330_000L, 1_320_000L, 1), shortPolicy)
            .effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
        assertEquals(330_000L + 20L * 60_000L, resumeAlarm.triggerAtElapsedMs)

        val completed = engine.reduce(
            resumed,
            TimerCommand.AlarmFired(resumed.segmentId!!, resumed.generation),
            ClockSample(330_000L + 20L * 60_000L, 1_320_000L + 20L * 60_000L, 1),
            shortPolicy,
        )
        val draft = completed.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(25L * 60_000L, draft.actualDurationMs)
        assertEquals(TimerPhase.SHORT_BREAK, completed.state.phase)
        assertEquals(1L * 60_000L, completed.state.plannedDurationMs)
        assertEquals(1L * 60_000L, completed.state.remainingAtAnchorMs)
    }

    @Test
    fun idleDisplayAndActualStartAlwaysAgreeAfterPolicyOrPresetSwitch() {
        val idle25 = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
        val oneMinPolicy = defaultPolicy.copy(focusDurationMs = 1L * 60_000L)

        // Even before ApplyPolicyToIdle persists, computeDisplay agrees with effective policy (1m)
        val display = engine.computeDisplay(idle25, ClockSample(5_000L, 500_000L, 1), oneMinPolicy)
        assertEquals(1L * 60_000L, display.displayMs)

        // Start uses exact same 1m duration and schedules alarm at elapsed + 1m
        val started = engine.reduce(idle25, TimerCommand.Start, ClockSample(5_000L, 500_000L, 1), oneMinPolicy)
        assertEquals(1L * 60_000L, started.state.plannedDurationMs)
        assertEquals(1L * 60_000L, started.state.remainingAtAnchorMs)
        val alarm = started.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
        assertEquals(5_000L + 1L * 60_000L, alarm.triggerAtElapsedMs)
    }

    @Test
    fun loweringLongBreakIntervalMidCycleTriggersLongBreakWithoutSkipping() {
        val stateAfterTwo = ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy)
            .copy(completedFocusCountInCycle = 2)
        val startedThird = engine.reduce(stateAfterTwo, TimerCommand.Start, ClockSample(1_000L, 1_000_000L, 1), defaultPolicy).state

        // User lowers longBreakInterval from 4 to 2 while Focus #3 is running
        val shorterCadence = defaultPolicy.copy(longBreakInterval = 2, longBreakDurationMs = 3L * 60_000L)
        val completedThird = engine.reduce(
            startedThird,
            TimerCommand.AlarmFired(startedThird.segmentId!!, startedThird.generation),
            ClockSample(1_000L + defaultPolicy.focusDurationMs, 1_000_000L + defaultPolicy.focusDurationMs, 1),
            shorterCadence,
        )
        assertEquals(TimerPhase.LONG_BREAK, completedThird.state.phase)
        assertEquals(3L * 60_000L, completedThird.state.plannedDurationMs)
    }

    @Test
    fun queuedAlarmAfterBulkEraseResetCannotResurrectDraftOrSession() {
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy),
            TimerCommand.Start,
            ClockSample(10_000L, 1_000_000L, 1),
            defaultPolicy,
        ).state
        val oldSegId = started.segmentId!!
        val oldGen = started.generation

        // Simulate bulk erase reset inside Room transaction: IDLE + null segmentId + bumped generation
        val afterBulkErase = ActiveTimerState.initial(mode = started.mode, policy = defaultPolicy)
            .copy(generation = oldGen + 1L)

        // Previously queued alarm fires at the old deadline -> strict no-op, zero drafts created
        val staleDelivery = engine.reduce(
            afterBulkErase,
            TimerCommand.AlarmFired(oldSegId, oldGen),
            ClockSample(10_000L + defaultPolicy.focusDurationMs, 1_000_000L + defaultPolicy.focusDurationMs, 1),
            defaultPolicy,
        )
        assertEquals(afterBulkErase, staleDelivery.state)
        assertTrue(staleDelivery.effects.isEmpty())
    }

    @Test
    fun freshInstallDefaultsToOpenEndedFocusWhilePersistedPomodoroResumesIntact() {
        val fresh = ActiveTimerState.initial(policy = defaultPolicy)
        assertEquals(TimerMode.STOPWATCH, fresh.mode)
        assertEquals(TimerPhase.STOPWATCH, fresh.phase)
        assertEquals(TimerStatus.IDLE, fresh.status)
        assertEquals(0L, engine.computeDisplay(fresh, ClockSample(1_000L, 100_000L, 1), defaultPolicy).displayMs)

        // Existing persisted running Pomodoro row from v0.1.0 upgrade continues identically
        val runningPomodoro = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, defaultPolicy),
            TimerCommand.Start,
            ClockSample(10_000L, 1_000_000L, 1),
            defaultPolicy,
        ).state
        val reconciled = engine.reduce(
            runningPomodoro,
            TimerCommand.Reconcile,
            ClockSample(10_000L + 60_000L, 1_000_000L + 60_000L, 1),
            defaultPolicy,
        )
        assertEquals(TimerMode.POMODORO, reconciled.state.mode)
        assertEquals(TimerPhase.FOCUS, reconciled.state.phase)
        assertEquals(TimerStatus.RUNNING, reconciled.state.status)
        assertEquals(24L * 60_000L, reconciled.state.remainingAtAnchorMs)
    }

    @Test
    fun openEndedFocusManualTimedBreakPreservesStudyTimeAndExcludesBreakFromSavedDraft() {
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 2)
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, defaultPolicy),
            TimerCommand.Start,
            t0,
            defaultPolicy,
        ).state

        // Study 10 minutes, then take a 5-minute manual timed break
        val tBreakStart = ClockSample(10_000L + 10L * 60_000L, 1_700_000_000_000L + 10L * 60_000L, 2)
        val onBreak = engine.reduce(
            started,
            TimerCommand.StartOpenBreak(durationMs = 5L * 60_000L),
            tBreakStart,
            defaultPolicy,
        )
        assertEquals(TimerMode.STOPWATCH, onBreak.state.mode)
        assertEquals(TimerPhase.SHORT_BREAK, onBreak.state.phase)
        assertEquals(TimerStatus.RUNNING, onBreak.state.status)
        assertEquals(10L * 60_000L, onBreak.state.accumulatedElapsedMs)
        assertEquals(5L * 60_000L, onBreak.state.remainingAtAnchorMs)
        val breakAlarm = onBreak.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
        assertEquals(tBreakStart.elapsedRealtimeMs + 5L * 60_000L, breakAlarm.triggerAtElapsedMs)

        // Break finishes naturally after 5 minutes -> no draft saved, returns to PAUSED open-ended Focus with 10m intact
        val tBreakEnd = ClockSample(tBreakStart.elapsedRealtimeMs + 5L * 60_000L, tBreakStart.wallClockMs + 5L * 60_000L, 2)
        val breakDone = engine.reduce(
            onBreak.state,
            TimerCommand.AlarmFired(onBreak.state.segmentId!!, onBreak.state.generation),
            tBreakEnd,
            defaultPolicy,
        )
        assertTrue(breakDone.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())
        assertTrue(breakDone.effects.any { it is EngineEffect.ShowCompletionNotification })
        assertEquals(TimerMode.STOPWATCH, breakDone.state.mode)
        assertEquals(TimerPhase.STOPWATCH, breakDone.state.phase)
        assertEquals(TimerStatus.PAUSED, breakDone.state.status)
        assertEquals(10L * 60_000L, breakDone.state.accumulatedElapsedMs)

        // Resume open-ended Focus for 4 more minutes, then Finish -> saves exact 14m (excluding the 5m break!)
        val tResume = ClockSample(tBreakEnd.elapsedRealtimeMs + 30_000L, tBreakEnd.wallClockMs + 30_000L, 2)
        val resumed = engine.reduce(breakDone.state, TimerCommand.Resume, tResume, defaultPolicy)
        assertTrue(resumed.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().isEmpty())
        assertEquals(TimerPhase.STOPWATCH, resumed.state.phase)
        assertEquals(TimerStatus.RUNNING, resumed.state.status)

        val tFinish = ClockSample(tResume.elapsedRealtimeMs + 4L * 60_000L, tResume.wallClockMs + 4L * 60_000L, 2)
        val finished = engine.reduce(resumed.state, TimerCommand.FinishEarly, tFinish, defaultPolicy)
        val draft = finished.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(TimerMode.STOPWATCH, draft.mode)
        assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
        assertEquals(14L * 60_000L, draft.actualDurationMs)
    }

    @Test
    fun skippingOpenEndedBreakCancelsAlarmAndRestoresPausedStudyProgress() {
        val t0 = ClockSample(1_000L, 1_700_000_000_000L, 4)
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, defaultPolicy),
            TimerCommand.Start,
            t0,
            defaultPolicy,
        ).state
        val onBreak = engine.reduce(
            started,
            TimerCommand.StartOpenBreak(durationMs = 5L * 60_000L),
            ClockSample(1_000L + 3L * 60_000L, 1_700_000_000_000L + 3L * 60_000L, 4),
            defaultPolicy,
        ).state

        val skipped = engine.reduce(
            onBreak,
            TimerCommand.SkipPhase,
            ClockSample(1_000L + 4L * 60_000L, 1_700_000_000_000L + 4L * 60_000L, 4),
            defaultPolicy,
        )
        assertTrue(skipped.effects.any { it is EngineEffect.CancelAlarm })
        assertTrue(skipped.effects.filterIsInstance<EngineEffect.PersistDraft>().isEmpty())
        assertEquals(TimerMode.STOPWATCH, skipped.state.mode)
        assertEquals(TimerPhase.STOPWATCH, skipped.state.phase)
        assertEquals(TimerStatus.PAUSED, skipped.state.status)
        assertEquals(3L * 60_000L, skipped.state.accumulatedElapsedMs)
    }

    @Test
    fun pausingAndResumingDuringOpenEndedBreakPreservesExactStudyAccumulation() {
        val t0 = ClockSample(5_000L, 1_700_000_000_000L, 8)
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, defaultPolicy),
            TimerCommand.Start,
            t0,
            defaultPolicy,
        ).state
        // Focus for 12m
        val onBreak = engine.reduce(
            started,
            TimerCommand.StartOpenBreak(durationMs = 10L * 60_000L),
            ClockSample(5_000L + 12L * 60_000L, 1_700_000_000_000L + 12L * 60_000L, 8),
            defaultPolicy,
        ).state
        // Pause break after 3m (7m break left) -> accumulatedElapsedMs MUST stay 12m, NOT 3m!
        val pausedBreak = engine.reduce(
            onBreak,
            TimerCommand.Pause,
            ClockSample(5_000L + 15L * 60_000L, 1_700_000_000_000L + 15L * 60_000L, 8),
            defaultPolicy,
        ).state
        assertEquals(TimerPhase.SHORT_BREAK, pausedBreak.phase)
        assertEquals(TimerStatus.PAUSED, pausedBreak.status)
        assertEquals(7L * 60_000L, pausedBreak.remainingAtAnchorMs)
        assertEquals(12L * 60_000L, pausedBreak.accumulatedElapsedMs)

        // Resume break and complete remaining 7m -> returns to paused Focus with exact 12m study time
        val resumedBreak = engine.reduce(
            pausedBreak,
            TimerCommand.Resume,
            ClockSample(5_000L + 16L * 60_000L, 1_700_000_000_000L + 16L * 60_000L, 8),
            defaultPolicy,
        ).state
        val breakCompleted = engine.reduce(
            resumedBreak,
            TimerCommand.AlarmFired(resumedBreak.segmentId!!, resumedBreak.generation),
            ClockSample(5_000L + 23L * 60_000L, 1_700_000_000_000L + 23L * 60_000L, 8),
            defaultPolicy,
        )
        assertEquals(TimerPhase.STOPWATCH, breakCompleted.state.phase)
        assertEquals(TimerStatus.PAUSED, breakCompleted.state.status)
        assertEquals(12L * 60_000L, breakCompleted.state.accumulatedElapsedMs)
    }

    @Test
    fun pomodoroOneSessionOverrideAppliesToFocusAndImmediateBreakThenRevertsEvenWithAutoStart() {
        val savedAutoPolicy = defaultPolicy.copy(
            focusDurationMs = 25L * 60_000L,
            shortBreakDurationMs = 5L * 60_000L,
            longBreakDurationMs = 15L * 60_000L,
            autoStartBreak = true,
            autoStartNextFocus = true,
        )
        val oneSession = OneSessionOverride(
            mode = TimerMode.POMODORO,
            stage = OneSessionStage.ARMED,
            config = TimerConfig(
                focusMinutes = 50,
                shortBreakMinutes = 10,
                longBreakMinutes = 20,
                longBreakInterval = 4,
                autoStartBreak = true,
                autoStartNextFocus = true,
            ),
        )

        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val idle = ActiveTimerState.initial(TimerMode.POMODORO, savedAutoPolicy)

        // 1. Start one-session Pomodoro -> runs 50m Focus, stage becomes FOCUS_RUNNING
        val started = engine.reduceWithSessionOverride(idle, TimerCommand.Start, t0, savedAutoPolicy, oneSession)
        assertEquals(50L * 60_000L, started.state.plannedDurationMs)
        assertEquals(OneSessionStage.FOCUS_RUNNING, started.nextOverride?.stage)

        // 2. Simulate process death recovery: persisted override is reloaded when 50m alarm fires.
        // Immediate break MUST use override 10m (not saved 5m!), stage advances to BREAK_QUEUED.
        val tFocusDone = ClockSample(t0.elapsedRealtimeMs + 50L * 60_000L, t0.wallClockMs + 50L * 60_000L, 1)
        val focusDone = engine.reduceWithSessionOverride(
            started.state,
            TimerCommand.AlarmFired(started.state.segmentId!!, started.state.generation),
            tFocusDone,
            savedAutoPolicy,
            started.nextOverride,
        )
        assertEquals(TimerPhase.SHORT_BREAK, focusDone.state.phase)
        assertEquals(TimerStatus.RUNNING, focusDone.state.status)
        assertEquals(10L * 60_000L, focusDone.state.plannedDurationMs)
        assertEquals(OneSessionStage.BREAK_QUEUED, focusDone.nextOverride?.stage)

        // 3. Immediate 10m break finishes within live grace with autoStartNextFocus ON ->
        // next Focus MUST auto-start at SAVED 25m (NOT leaked 50m!) and override MUST be null.
        val tBreakDone = ClockSample(tFocusDone.elapsedRealtimeMs + 10L * 60_000L, tFocusDone.wallClockMs + 10L * 60_000L, 1)
        val breakDone = engine.reduceWithSessionOverride(
            focusDone.state,
            TimerCommand.AlarmFired(focusDone.state.segmentId!!, focusDone.state.generation),
            tBreakDone,
            savedAutoPolicy,
            focusDone.nextOverride,
        )
        assertNull(breakDone.nextOverride)
        assertEquals(TimerPhase.FOCUS, breakDone.state.phase)
        assertEquals(TimerStatus.RUNNING, breakDone.state.status)
        assertEquals(25L * 60_000L, breakDone.state.plannedDurationMs)
        assertEquals(25L * 60_000L, breakDone.state.remainingAtAnchorMs)
        val nextFocusAlarm = breakDone.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().single()
        assertEquals(tBreakDone.elapsedRealtimeMs + 25L * 60_000L, nextFocusAlarm.triggerAtElapsedMs)
    }

    @Test
    fun pomodoroOneSessionOverrideClearsOnFinishEarlySkipBreakResetAndDelayedOverrun() {
        val savedPolicy = defaultPolicy // 25/5/15, auto-starts OFF
        val oneSession = OneSessionOverride(
            mode = TimerMode.POMODORO,
            stage = OneSessionStage.ARMED,
            config = TimerConfig(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 20, longBreakInterval = 4),
        )
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val idle = ActiveTimerState.initial(TimerMode.POMODORO, savedPolicy)

        // A. FinishEarly during 50m focus -> clears override and reverts IDLE Focus to saved 25m
        val startedA = engine.reduceWithSessionOverride(idle, TimerCommand.Start, t0, savedPolicy, oneSession)
        val finishedEarly = engine.reduceWithSessionOverride(
            startedA.state,
            TimerCommand.FinishEarly,
            ClockSample(t0.elapsedRealtimeMs + 12L * 60_000L, t0.wallClockMs + 12L * 60_000L, 1),
            savedPolicy,
            startedA.nextOverride,
        )
        assertNull(finishedEarly.nextOverride)
        assertEquals(25L * 60_000L, finishedEarly.state.plannedDurationMs)

        // B. Reset during 50m focus -> clears override and reverts IDLE Focus to saved 25m
        val resetA = engine.reduceWithSessionOverride(
            startedA.state,
            TimerCommand.Reset,
            ClockSample(t0.elapsedRealtimeMs + 5L * 60_000L, t0.wallClockMs + 5L * 60_000L, 1),
            savedPolicy,
            startedA.nextOverride,
        )
        assertNull(resetA.nextOverride)
        assertEquals(25L * 60_000L, resetA.state.plannedDurationMs)

        // C. Focus completes -> Break queued at 10m -> SkipPhase clears override and sets next Focus to saved 25m
        val focusDone = engine.reduceWithSessionOverride(
            startedA.state,
            TimerCommand.AlarmFired(startedA.state.segmentId!!, startedA.state.generation),
            ClockSample(t0.elapsedRealtimeMs + 50L * 60_000L, t0.wallClockMs + 50L * 60_000L, 1),
            savedPolicy,
            startedA.nextOverride,
        )
        assertEquals(10L * 60_000L, focusDone.state.plannedDurationMs)
        assertEquals(OneSessionStage.BREAK_QUEUED, focusDone.nextOverride?.stage)

        val skippedBreak = engine.reduceWithSessionOverride(
            focusDone.state,
            TimerCommand.SkipPhase,
            ClockSample(t0.elapsedRealtimeMs + 51L * 60_000L, t0.wallClockMs + 51L * 60_000L, 1),
            savedPolicy.copy(autoStartNextFocus = true),
            focusDone.nextOverride,
        )
        assertNull(skippedBreak.nextOverride)
        assertEquals(TimerPhase.FOCUS, skippedBreak.state.phase)
        assertEquals(TimerStatus.RUNNING, skippedBreak.state.status)
        assertEquals(25L * 60_000L, skippedBreak.state.plannedDurationMs)

        // D. Delayed overrun past an auto-started break -> clears override and lands IDLE on saved 25m Focus
        val autoBreakOverride = oneSession.copy(config = oneSession.config.copy(autoStartBreak = true))
        val startedD = engine.reduceWithSessionOverride(idle, TimerCommand.Start, t0, savedPolicy.copy(autoStartBreak = true), autoBreakOverride)
        val hugeOverrun = engine.reduceWithSessionOverride(
            startedD.state,
            TimerCommand.Reconcile,
            ClockSample(t0.elapsedRealtimeMs + 120L * 60_000L, t0.wallClockMs + 120L * 60_000L, 1),
            savedPolicy.copy(autoStartBreak = true),
            startedD.nextOverride,
        )
        assertNull(hugeOverrun.nextOverride)
        assertEquals(TimerPhase.FOCUS, hugeOverrun.state.phase)
        assertEquals(TimerStatus.IDLE, hugeOverrun.state.status)
        assertEquals(25L * 60_000L, hugeOverrun.state.plannedDurationMs)
    }

    @Test
    fun countdownOneSessionOverrideConsumesOnceAndNeverLeaksAcrossModesOrLaterRuns() {
        val savedPolicy = defaultPolicy.copy(customCountdownDurationMs = 30L * 60_000L)
        val countdownOverride = OneSessionOverride(
            mode = TimerMode.CUSTOM_COUNTDOWN,
            stage = OneSessionStage.ARMED,
            config = TimerConfig(focusMinutes = 50, shortBreakMinutes = 10, customCountdownMinutes = 45),
        )
        val t0 = ClockSample(5_000L, 1_700_000_000_000L, 1)
        val idleCountdown = ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, savedPolicy)

        // 1. Mode switch while IDLE (Countdown -> Pomodoro) clears override so Pomodoro keeps saved 25m
        val switchedToPomo = engine.reduceWithSessionOverride(
            idleCountdown,
            TimerCommand.SelectMode(TimerMode.POMODORO),
            t0,
            savedPolicy,
            countdownOverride,
        )
        assertNull(switchedToPomo.nextOverride)
        assertEquals(TimerMode.POMODORO, switchedToPomo.state.mode)
        assertEquals(25L * 60_000L, switchedToPomo.state.plannedDurationMs)

        // 2. Start 45m one-session Countdown -> completes -> clears override and next IDLE countdown reverts to saved 30m
        val started = engine.reduceWithSessionOverride(idleCountdown, TimerCommand.Start, t0, savedPolicy, countdownOverride)
        assertEquals(45L * 60_000L, started.state.plannedDurationMs)
        assertEquals(OneSessionStage.FOCUS_RUNNING, started.nextOverride?.stage)

        val completed = engine.reduceWithSessionOverride(
            started.state,
            TimerCommand.AlarmFired(started.state.segmentId!!, started.state.generation),
            ClockSample(t0.elapsedRealtimeMs + 45L * 60_000L, t0.wallClockMs + 45L * 60_000L, 1),
            savedPolicy,
            started.nextOverride,
        )
        assertNull(completed.nextOverride)
        assertEquals(TimerStatus.IDLE, completed.state.status)
        assertEquals(30L * 60_000L, completed.state.plannedDurationMs)

        // 3. FinishEarly & Reset on one-session Countdown also clear override immediately
        val finishedEarly = engine.reduceWithSessionOverride(
            started.state,
            TimerCommand.FinishEarly,
            ClockSample(t0.elapsedRealtimeMs + 10L * 60_000L, t0.wallClockMs + 10L * 60_000L, 1),
            savedPolicy,
            started.nextOverride,
        )
        assertNull(finishedEarly.nextOverride)
        assertEquals(30L * 60_000L, finishedEarly.state.plannedDurationMs)

        val reset = engine.reduceWithSessionOverride(
            started.state,
            TimerCommand.Reset,
            ClockSample(t0.elapsedRealtimeMs + 10L * 60_000L, t0.wallClockMs + 10L * 60_000L, 1),
            savedPolicy,
            started.nextOverride,
        )
        assertNull(reset.nextOverride)
        assertEquals(30L * 60_000L, reset.state.plannedDurationMs)

        // 4. Arming a one-session 45m Countdown while a saved 30m Countdown is already running
        // leaves the running 30m countdown untouched, keeps 45m armed for the next countdown,
        // and clears it once that 45m countdown completes!
        val runningSaved30 = engine.reduceWithSessionOverride(idleCountdown, TimerCommand.Start, t0, savedPolicy, null).state
        val firstDone = engine.reduceWithSessionOverride(
            runningSaved30,
            TimerCommand.AlarmFired(runningSaved30.segmentId!!, runningSaved30.generation),
            ClockSample(t0.elapsedRealtimeMs + 30L * 60_000L, t0.wallClockMs + 30L * 60_000L, 1),
            savedPolicy,
            countdownOverride, // ARMED while first countdown was running
        )
        assertEquals(OneSessionStage.ARMED, firstDone.nextOverride?.stage)
        assertEquals(45L * 60_000L, firstDone.state.plannedDurationMs)

        val secondStart = engine.reduceWithSessionOverride(
            firstDone.state,
            TimerCommand.Start,
            ClockSample(t0.elapsedRealtimeMs + 31L * 60_000L, t0.wallClockMs + 31L * 60_000L, 1),
            savedPolicy,
            firstDone.nextOverride,
        )
        assertEquals(45L * 60_000L, secondStart.state.plannedDurationMs)
        assertEquals(OneSessionStage.FOCUS_RUNNING, secondStart.nextOverride?.stage)
        val secondDone = engine.reduceWithSessionOverride(
            secondStart.state,
            TimerCommand.AlarmFired(secondStart.state.segmentId!!, secondStart.state.generation),
            ClockSample(t0.elapsedRealtimeMs + 76L * 60_000L, t0.wallClockMs + 76L * 60_000L, 1),
            savedPolicy,
            secondStart.nextOverride,
        )
        assertNull(secondDone.nextOverride)
        assertEquals(30L * 60_000L, secondDone.state.plannedDurationMs)
    }

    @Test
    fun globalAutoStartSwitchesOverrideAllPresetsWhileNullPreservesUpgradedBehavior() {
        val presetOff = PomodoroPreset(
            id = "p-off",
            name = "Deep Work",
            timing = PomodoroTiming(focusMinutes = 50, shortBreakMinutes = 10),
            legacyAutoStartBreak = false,
            legacyAutoStartNextFocus = false,
        )
        val presetOn = PomodoroPreset(
            id = "p-on",
            name = "Flow",
            timing = PomodoroTiming(focusMinutes = 40, shortBreakMinutes = 8),
            legacyAutoStartBreak = true,
            legacyAutoStartNextFocus = true,
        )

        // Before user sets global switches (null), upgraded user's active preset behavior is preserved
        val upgraded = TimerPreferencesSnapshot(
            baseConfig = TimerConfig(autoStartBreak = false, autoStartNextFocus = false),
            pomodoroPresets = listOf(presetOff, presetOn),
            activePomodoroPresetId = presetOn.id,
            globalAutoStartBreak = null,
            globalAutoStartNextFocus = null,
        )
        assertTrue(upgraded.effectiveAutoStartBreak)
        assertTrue(upgraded.effectiveAutoStartNextFocus)
        assertTrue(upgraded.savedPolicy.autoStartBreak)
        assertTrue(upgraded.savedPolicy.autoStartNextFocus)

        // Once global switches are set, they apply regardless of active preset OR one-session override
        val globalOn = upgraded.copy(
            activePomodoroPresetId = presetOff.id,
            globalAutoStartBreak = true,
            globalAutoStartNextFocus = true,
            oneSessionOverride = OneSessionOverride(
                mode = TimerMode.POMODORO,
                config = TimerConfig(focusMinutes = 30, shortBreakMinutes = 5, autoStartBreak = false, autoStartNextFocus = false),
            ),
        )
        assertTrue(globalOn.effectiveAutoStartBreak)
        assertTrue(globalOn.effectiveAutoStartNextFocus)
        assertTrue(globalOn.savedPolicy.autoStartBreak)
        assertTrue(globalOn.effectivePolicyFor(TimerMode.POMODORO).autoStartBreak)
        assertTrue(globalOn.effectivePolicyFor(TimerMode.POMODORO).autoStartNextFocus)
    }

    @Test
    fun focusNaturalTimedBreakResumesSameCountUpWhenAutoNextOnAndNeverFabricatesOnDelayedRecovery() {
        val autoNextPolicy = defaultPolicy.copy(autoStartNextFocus = true)
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val started = engine.reduce(ActiveTimerState.initial(TimerMode.STOPWATCH, autoNextPolicy), TimerCommand.Start, t0, autoNextPolicy).state
        // Focus for 15 minutes, then start a 5-minute timed break
        val tBreakStart = ClockSample(t0.elapsedRealtimeMs + 15L * 60_000L, t0.wallClockMs + 15L * 60_000L, 1)
        val onBreak = engine.reduce(started, TimerCommand.StartOpenBreak(5L * 60_000L), tBreakStart, autoNextPolicy).state
        assertEquals(TimerPhase.SHORT_BREAK, onBreak.phase)
        assertEquals(15L * 60_000L, onBreak.accumulatedElapsedMs)

        // 1. Natural break completion within live grace -> resumes SAME count-up Focus (RUNNING, exact 15m study preserved!)
        val tBreakDone = ClockSample(tBreakStart.elapsedRealtimeMs + 5L * 60_000L + 1_000L, tBreakStart.wallClockMs + 5L * 60_000L + 1_000L, 1)
        val resumed = engine.reduce(
            onBreak,
            TimerCommand.AlarmFired(onBreak.segmentId!!, onBreak.generation),
            tBreakDone,
            autoNextPolicy,
        )
        assertEquals(TimerMode.STOPWATCH, resumed.state.mode)
        assertEquals(TimerPhase.STOPWATCH, resumed.state.phase)
        assertEquals(TimerStatus.RUNNING, resumed.state.status)
        assertEquals(15L * 60_000L, resumed.state.accumulatedElapsedMs)
        assertEquals(t0.wallClockMs, resumed.state.startedWallClockMs)
        assertEquals(tBreakDone.elapsedRealtimeMs, resumed.state.anchorElapsedRealtimeMs)
        assertTrue(resumed.effects.any { it is EngineEffect.ShowCompletionNotification && it.nextPhase == TimerPhase.STOPWATCH })

        // 2. Delayed recovery 20 minutes past break end (> live grace) -> MUST land PAUSED with exact 15m, zero fabricated study time!
        val tDelayed = ClockSample(tBreakStart.elapsedRealtimeMs + 25L * 60_000L, tBreakStart.wallClockMs + 25L * 60_000L, 1)
        val delayed = engine.reduce(onBreak, TimerCommand.Reconcile, tDelayed, autoNextPolicy)
        assertEquals(TimerMode.STOPWATCH, delayed.state.mode)
        assertEquals(TimerPhase.STOPWATCH, delayed.state.phase)
        assertEquals(TimerStatus.PAUSED, delayed.state.status)
        assertEquals(15L * 60_000L, delayed.state.accumulatedElapsedMs)
    }

    @Test
    fun naturalCountdownCanAutoStartShortBreakThenTransferToCountUpFocusWithoutFabrication() {
        val policyBoth = defaultPolicy.copy(
            customCountdownDurationMs = 20L * 60_000L,
            shortBreakDurationMs = 5L * 60_000L,
            autoStartBreak = true,
            autoStartNextFocus = true,
        )
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, policyBoth),
            TimerCommand.Start,
            t0,
            policyBoth,
        ).state

        // 1. Natural Countdown completion -> persists COMPLETED draft and auto-starts configured 5m SHORT_BREAK
        val tCountdownDone = ClockSample(t0.elapsedRealtimeMs + 20L * 60_000L, t0.wallClockMs + 20L * 60_000L, 1)
        val intoBreak = engine.reduce(
            started,
            TimerCommand.AlarmFired(started.segmentId!!, started.generation),
            tCountdownDone,
            policyBoth,
        )
        val draft = intoBreak.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(TimerMode.CUSTOM_COUNTDOWN, draft.mode)
        assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
        assertEquals(20L * 60_000L, draft.actualDurationMs)
        assertEquals(TimerMode.CUSTOM_COUNTDOWN, intoBreak.state.mode)
        assertEquals(TimerPhase.SHORT_BREAK, intoBreak.state.phase)
        assertEquals(TimerStatus.RUNNING, intoBreak.state.status)
        assertEquals(5L * 60_000L, intoBreak.state.plannedDurationMs)
        assertEquals(5L * 60_000L, intoBreak.state.remainingAtAnchorMs)

        // 2. Break completes naturally within live grace with autoStartNextFocus ON -> transfers to running count-up Focus!
        val tBreakDone = ClockSample(tCountdownDone.elapsedRealtimeMs + 5L * 60_000L, tCountdownDone.wallClockMs + 5L * 60_000L, 1)
        val transferred = engine.reduce(
            intoBreak.state,
            TimerCommand.AlarmFired(intoBreak.state.segmentId!!, intoBreak.state.generation),
            tBreakDone,
            policyBoth,
        )
        assertEquals(TimerMode.STOPWATCH, transferred.state.mode)
        assertEquals(TimerPhase.STOPWATCH, transferred.state.phase)
        assertEquals(TimerStatus.RUNNING, transferred.state.status)
        assertEquals(0L, transferred.state.accumulatedElapsedMs)
        assertEquals(tBreakDone.elapsedRealtimeMs, transferred.state.anchorElapsedRealtimeMs)
        assertTrue(transferred.effects.any { it is EngineEffect.CancelAlarm })

        // 3. Delayed recovery past Countdown AND its entire 5m break -> IDLE STOPWATCH, zero fabricated sessions!
        val tVeryLate = ClockSample(t0.elapsedRealtimeMs + 40L * 60_000L, t0.wallClockMs + 40L * 60_000L, 1)
        val veryLate = engine.reduce(started, TimerCommand.Reconcile, tVeryLate, policyBoth)
        assertEquals(1, veryLate.effects.filterIsInstance<EngineEffect.PersistDraft>().size) // Only the real Countdown draft!
        assertEquals(TimerMode.STOPWATCH, veryLate.state.mode)
        assertEquals(TimerPhase.STOPWATCH, veryLate.state.phase)
        assertEquals(TimerStatus.IDLE, veryLate.state.status)
        assertEquals(0L, veryLate.state.accumulatedElapsedMs)

        // 4. Delayed recovery past Countdown's break (> live grace) -> IDLE STOPWATCH, never fabricates running Focus!
        val tLateBreak = ClockSample(tCountdownDone.elapsedRealtimeMs + 15L * 60_000L, tCountdownDone.wallClockMs + 15L * 60_000L, 1)
        val lateBreak = engine.reduce(intoBreak.state, TimerCommand.Reconcile, tLateBreak, policyBoth)
        assertEquals(TimerMode.STOPWATCH, lateBreak.state.mode)
        assertEquals(TimerPhase.STOPWATCH, lateBreak.state.phase)
        assertEquals(TimerStatus.IDLE, lateBreak.state.status)

        // 5. Countdown break finishes with autoStartNextFocus OFF -> returns cleanly to IDLE CUSTOM_COUNTDOWN
        val breakOff = engine.reduce(
            intoBreak.state,
            TimerCommand.AlarmFired(intoBreak.state.segmentId!!, intoBreak.state.generation),
            tBreakDone,
            policyBoth.copy(autoStartNextFocus = false),
        )
        assertEquals(TimerMode.CUSTOM_COUNTDOWN, breakOff.state.mode)
        assertEquals(TimerPhase.CUSTOM_COUNTDOWN, breakOff.state.phase)
        assertEquals(TimerStatus.IDLE, breakOff.state.status)
        assertEquals(20L * 60_000L, breakOff.state.plannedDurationMs)
    }

    @Test
    fun explicitFinishRemainsTerminalAndPolicyChangesLeaveActiveAnchorsUntouched() {
        val policyBoth = defaultPolicy.copy(autoStartBreak = true, autoStartNextFocus = true)
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val started = engine.reduce(
            ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, policyBoth),
            TimerCommand.Start,
            t0,
            policyBoth,
        ).state

        // Changing policy/auto-start settings while RUNNING MUST NOT touch anchors, remaining, segmentId, or generation!
        val updatedPolicy = policyBoth.copy(
            customCountdownDurationMs = 90L * 60_000L,
            autoStartBreak = false,
            autoStartNextFocus = false,
        )
        val afterPolicyUpdate = engine.reduce(started, TimerCommand.ApplyPolicyToIdle(updatedPolicy), t0, updatedPolicy)
        assertEquals(started, afterPolicyUpdate.state)
        assertTrue(afterPolicyUpdate.effects.isEmpty())

        // Explicit FinishEarly on Countdown stays strictly terminal (IDLE, no auto-started break!) even with autoStartBreak ON
        val tMid = ClockSample(t0.elapsedRealtimeMs + 5L * 60_000L, t0.wallClockMs + 5L * 60_000L, 1)
        val finished = engine.reduce(started, TimerCommand.FinishEarly, tMid, policyBoth)
        assertEquals(TimerMode.CUSTOM_COUNTDOWN, finished.state.mode)
        assertEquals(TimerPhase.CUSTOM_COUNTDOWN, finished.state.phase)
        assertEquals(TimerStatus.IDLE, finished.state.status)
        assertTrue(finished.effects.any { it is EngineEffect.CancelAlarm })
        assertTrue(finished.effects.none { it is EngineEffect.ScheduleAlarm })
    }

    @Test
    fun countdownOneSessionOverrideOverlaysOnlyCountdownDurationAndUsesSavedPomodoroShortBreak() {
        // Saved Pomodoro preset sets 12m short break; Countdown default is 30m; autoStartBreak ON.
        val savedPolicy = defaultPolicy.copy(
            focusDurationMs = 50L * 60_000L,
            shortBreakDurationMs = 12L * 60_000L,
            longBreakDurationMs = 20L * 60_000L,
            customCountdownDurationMs = 30L * 60_000L,
            autoStartBreak = true,
            autoStartNextFocus = false,
        )
        // Countdown one-session override carries stale 5m shortBreakMinutes from an older config,
        // plus one-off 18m countdown duration.
        val staleCountdownOverride = OneSessionOverride(
            mode = TimerMode.CUSTOM_COUNTDOWN,
            stage = OneSessionStage.ARMED,
            config = TimerConfig(
                focusMinutes = 25,
                shortBreakMinutes = 5,
                longBreakMinutes = 15,
                longBreakInterval = 4,
                customCountdownMinutes = 18,
            ),
        )
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val idle = ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, savedPolicy)

        // Start 18m one-off Countdown -> planned is 18m, stage becomes FOCUS_RUNNING
        val started = engine.reduceWithSessionOverride(idle, TimerCommand.Start, t0, savedPolicy, staleCountdownOverride)
        assertEquals(18L * 60_000L, started.state.plannedDurationMs)

        // Queue an ARMED one-off Countdown override (stale shortBreakMinutes = 3m, countdown = 22m)
        // while the 18m Countdown is still running -> postSessionFallbackPolicy equals effectivePolicy!
        val queuedArmedOverride = OneSessionOverride(
            mode = TimerMode.CUSTOM_COUNTDOWN,
            stage = OneSessionStage.ARMED,
            config = TimerConfig(
                focusMinutes = 25,
                shortBreakMinutes = 3,
                longBreakMinutes = 15,
                longBreakInterval = 4,
                customCountdownMinutes = 22,
            ),
        )
        val tDone = ClockSample(t0.elapsedRealtimeMs + 18L * 60_000L, t0.wallClockMs + 18L * 60_000L, 1)
        val completed = engine.reduceWithSessionOverride(
            started.state,
            TimerCommand.AlarmFired(started.state.segmentId!!, started.state.generation),
            tDone,
            savedPolicy,
            queuedArmedOverride,
        )

        // Auto-started SHORT_BREAK MUST use saved Pomodoro short break (12m), NEVER stale 3m/5m from Countdown override!
        assertEquals(TimerPhase.SHORT_BREAK, completed.state.phase)
        assertEquals(TimerStatus.RUNNING, completed.state.status)
        assertEquals(12L * 60_000L, completed.state.plannedDurationMs)
        assertEquals(12L * 60_000L, completed.state.remainingAtAnchorMs)

        // Also verify normal FOCUS_RUNNING override completion uses saved 12m short break and clears override
        val completedNormal = engine.reduceWithSessionOverride(
            started.state,
            TimerCommand.AlarmFired(started.state.segmentId!!, started.state.generation),
            tDone,
            savedPolicy,
            started.nextOverride,
        )
        assertNull(completedNormal.nextOverride)
        assertEquals(TimerPhase.SHORT_BREAK, completedNormal.state.phase)
        assertEquals(12L * 60_000L, completedNormal.state.plannedDurationMs)
    }
}

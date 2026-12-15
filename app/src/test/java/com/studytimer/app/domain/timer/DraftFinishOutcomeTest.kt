package com.studytimer.app.domain.timer

import com.studytimer.app.domain.model.ActiveTimerState
import com.studytimer.app.domain.model.ClockSample
import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.OneSessionOverride
import com.studytimer.app.domain.model.OneSessionStage
import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPhase
import com.studytimer.app.domain.model.TimerPolicy
import com.studytimer.app.domain.model.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftFinishOutcomeTest {

    private var seq = 0
    private val engine = TimerEngine { "draft-seg-${++seq}" }
    private val policy = TimerPolicy()

    @Test
    fun finishAndSaveReturnsExactCreatedDraftIdForActiveOrPausedStudyAcrossAllModes() {
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val tWorked = ClockSample(10_000L + 90_000L, 1_700_000_090_000L, 1)

        // 1. Open-ended Focus (STOPWATCH) running
        val swRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, policy),
            TimerCommand.Start,
            t0,
            policy,
        ).state
        val swFinish = engine.reduce(swRunning, TimerCommand.FinishEarly, tWorked, policy)
        assertEquals(
            swRunning.segmentId,
            resolveExplicitSaveDraftId(swRunning, swFinish.effects, wasDraftInserted = true),
        )

        // 2. Pomodoro Focus paused
        val pomoRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, policy),
            TimerCommand.Start,
            t0,
            policy,
        ).state
        val pomoPaused = engine.reduce(pomoRunning, TimerCommand.Pause, tWorked, policy).state
        val pomoFinish = engine.reduce(pomoPaused, TimerCommand.FinishEarly, tWorked, policy)
        assertEquals(
            pomoPaused.segmentId,
            resolveExplicitSaveDraftId(pomoPaused, pomoFinish.effects, wasDraftInserted = true),
        )

        // 3. Countdown running
        val cdRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, policy),
            TimerCommand.Start,
            t0,
            policy,
        ).state
        val cdFinish = engine.reduce(cdRunning, TimerCommand.FinishEarly, tWorked, policy)
        assertEquals(
            cdRunning.segmentId,
            resolveExplicitSaveDraftId(cdRunning, cdFinish.effects, wasDraftInserted = true),
        )
    }

    @Test
    fun finishAndSaveReturnsNullForZeroElapsedBreakOrAlreadyCompletedRace() {
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)

        // 1. Zero-elapsed Focus finish -> no draft emitted -> null (must not open preexisting draft)
        val swStarted = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, policy),
            TimerCommand.Start,
            t0,
            policy,
        ).state
        val swZeroFinish = engine.reduce(swStarted, TimerCommand.FinishEarly, t0, policy)
        assertNull(resolveExplicitSaveDraftId(swStarted, swZeroFinish.effects, wasDraftInserted = false))

        // 2. Break phase -> never emits a study draft -> null
        val breakState = ActiveTimerState.initial(TimerMode.POMODORO, policy).copy(
            phase = TimerPhase.SHORT_BREAK,
            plannedDurationMs = policy.shortBreakDurationMs,
            remainingAtAnchorMs = policy.shortBreakDurationMs,
        )
        val breakRunning = engine.reduce(breakState, TimerCommand.Start, t0, policy).state
        val breakFinish = engine.reduce(
            breakRunning,
            TimerCommand.FinishEarly,
            ClockSample(40_000L, 1_700_000_030_000L, 1),
            policy,
        )
        assertNull(resolveExplicitSaveDraftId(breakRunning, breakFinish.effects, wasDraftInserted = true))

        // 3. Race: timer already transitioned to IDLE before Finish & Save ran -> null
        val idleAfterAlarm = ActiveTimerState.initial(TimerMode.POMODORO, policy)
        val lateFinish = engine.reduce(idleAfterAlarm, TimerCommand.FinishEarly, t0, policy)
        assertNull(resolveExplicitSaveDraftId(idleAfterAlarm, lateFinish.effects, wasDraftInserted = false))

        // 4. Race: draft already existed in DB (insertIgnore returned ignored / false) -> null
        val cdRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.CUSTOM_COUNTDOWN, policy),
            TimerCommand.Start,
            t0,
            policy,
        ).state
        val cdFinish = engine.reduce(
            cdRunning,
            TimerCommand.FinishEarly,
            ClockSample(70_000L, 1_700_000_060_000L, 1),
            policy,
        )
        assertNull(resolveExplicitSaveDraftId(cdRunning, cdFinish.effects, wasDraftInserted = false))
    }

    @Test
    fun finishAndSaveAtNaturalDeadlineRacePreservesCompletedStatusAndReturnsExactDraftId() {
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val shortPolicy = policy.copy(focusDurationMs = 60_000L)
        val pomoRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, shortPolicy),
            TimerCommand.Start,
            t0,
            shortPolicy,
        ).state

        // User taps Finish & Save 5ms after natural completion before alarm fired
        val tJustOverdue = ClockSample(70_005L, 1_700_000_060_005L, 1)
        val finishAtWire = engine.reduce(pomoRunning, TimerCommand.FinishEarly, tJustOverdue, shortPolicy)
        val draft = finishAtWire.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
        assertEquals(60_000L, draft.actualDurationMs)
        assertEquals(
            pomoRunning.segmentId,
            resolveExplicitSaveDraftId(pomoRunning, finishAtWire.effects, wasDraftInserted = true),
        )
    }

    @Test
    fun finishAtDeadlineWithAutoStartBreakPreservesNaturalDraftEffectsRunningBreakAndOverride() {
        val autoPolicy = policy.copy(
            focusDurationMs = 60_000L,
            shortBreakDurationMs = 5L * 60_000L,
            autoStartBreak = true,
        )
        val oneSession = OneSessionOverride(
            mode = TimerMode.POMODORO,
            stage = OneSessionStage.ARMED,
            config = TimerConfig(
                focusMinutes = 1,
                shortBreakMinutes = 3,
                longBreakMinutes = 10,
                longBreakInterval = 4,
                autoStartBreak = true,
            ),
        )
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val started = engine.reduceWithSessionOverride(
            ActiveTimerState.initial(TimerMode.POMODORO, autoPolicy),
            TimerCommand.Start,
            t0,
            autoPolicy,
            oneSession,
        )
        val focusState = started.state
        val focusTarget = TimerActionTarget.fromState(focusState)!!

        // User taps Finish & Save 100ms past the 1m focus deadline while autoStartBreak is ON.
        val tJustOverdue = ClockSample(70_100L, 1_700_000_060_100L, 1)
        val res = engine.reduceWithSessionOverride(
            focusState,
            TimerCommand.FinishStudy(focusTarget),
            tJustOverdue,
            autoPolicy,
            started.nextOverride,
        )

        // Must preserve the reconciled natural focus draft, notification, break alarm, RUNNING break, and BREAK_QUEUED override!
        val draft = res.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(focusState.segmentId, draft.completionId)
        assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
        assertEquals(60_000L, draft.actualDurationMs)
        assertEquals(
            focusState.segmentId,
            resolveExplicitSaveDraftId(focusState, res.effects, wasDraftInserted = true),
        )
        assertEquals(TimerPhase.SHORT_BREAK, res.state.phase)
        assertEquals(TimerStatus.RUNNING, res.state.status)
        assertEquals(3L * 60_000L, res.state.plannedDurationMs)
        assertEquals(1, res.state.completedFocusCountInCycle)
        assertEquals(OneSessionStage.BREAK_QUEUED, res.nextOverride?.stage)
        assertEquals(1, res.effects.filterIsInstance<EngineEffect.ScheduleAlarm>().size)
        assertEquals(1, res.effects.filterIsInstance<EngineEffect.ShowCompletionNotification>().size)
    }

    @Test
    fun staleFinishStudyTargetIsRejectedWithoutSkippingBreakOrFinishingDifferentTimer() {
        val autoPolicy = policy.copy(focusDurationMs = 60_000L, autoStartBreak = true)
        val t0 = ClockSample(10_000L, 1_700_000_000_000L, 1)
        val focusRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.POMODORO, autoPolicy),
            TimerCommand.Start,
            t0,
            autoPolicy,
        ).state
        val staleFocusTarget = TimerActionTarget.fromState(focusRunning)!!

        // Alarm beats the UI tap and transitions timer into a running SHORT_BREAK
        val tDone = ClockSample(70_000L, 1_700_000_060_000L, 1)
        val breakRunning = engine.reduce(
            focusRunning,
            TimerCommand.AlarmFired(focusRunning.segmentId!!, focusRunning.generation),
            tDone,
            autoPolicy,
        ).state
        assertEquals(TimerPhase.SHORT_BREAK, breakRunning.phase)
        assertEquals(TimerStatus.RUNNING, breakRunning.status)

        // Stale UI FinishStudy targeting the prior Focus segment must be a strict no-op (must NOT skip the break!)
        val staleResult = engine.reduce(
            breakRunning,
            TimerCommand.FinishStudy(staleFocusTarget),
            ClockSample(71_000L, 1_700_000_061_000L, 1),
            autoPolicy,
        )
        assertEquals(breakRunning, staleResult.state)
        assertEquals(emptyList<EngineEffect>(), staleResult.effects)
        assertNull(resolveExplicitSaveDraftId(breakRunning, staleResult.effects, wasDraftInserted = false))

        // Stale UI FinishStudy targeting an older generation after user restarted a new Focus must also be a strict no-op
        val reset = engine.reduce(focusRunning, TimerCommand.Reset, ClockSample(20_000L, 1_700_000_010_000L, 1), autoPolicy).state
        val newFocusRunning = engine.reduce(reset, TimerCommand.Start, ClockSample(25_000L, 1_700_000_015_000L, 1), autoPolicy).state
        val staleNewFocusResult = engine.reduce(
            newFocusRunning,
            TimerCommand.FinishStudy(staleFocusTarget),
            ClockSample(40_000L, 1_700_000_030_000L, 1),
            autoPolicy,
        )
        assertEquals(newFocusRunning, staleNewFocusResult.state)
        assertEquals(emptyList<EngineEffect>(), staleNewFocusResult.effects)
    }

    @Test
    fun postBreakPausedCountUpFocusWithNullSegmentIdMatchesTargetAndFinishesCleanly() {
        val t0 = ClockSample(5_000L, 1_700_000_000_000L, 2)
        val swRunning = engine.reduce(
            ActiveTimerState.initial(TimerMode.STOPWATCH, policy),
            TimerCommand.Start,
            t0,
            policy,
        ).state
        // Study 5m, take 2m break, then skip/finish break -> PAUSED count-up Focus with segmentId == null!
        val onBreak = engine.reduce(
            swRunning,
            TimerCommand.StartOpenBreak(2L * 60_000L),
            ClockSample(5_000L + 5L * 60_000L, 1_700_000_000_000L + 5L * 60_000L, 2),
            policy,
        ).state
        val pausedAfterBreak = engine.reduce(
            onBreak,
            TimerCommand.SkipPhase,
            ClockSample(5_000L + 6L * 60_000L, 1_700_000_000_000L + 6L * 60_000L, 2),
            policy,
        ).state
        assertNull(pausedAfterBreak.segmentId)
        assertEquals(TimerStatus.PAUSED, pausedAfterBreak.status)
        assertEquals(5L * 60_000L, pausedAfterBreak.accumulatedElapsedMs)

        val target = TimerActionTarget.fromState(pausedAfterBreak)!!
        val finished = engine.reduce(
            pausedAfterBreak,
            TimerCommand.FinishStudy(target),
            ClockSample(5_000L + 7L * 60_000L, 1_700_000_000_000L + 7L * 60_000L, 2),
            policy,
        )
        val draft = finished.effects.filterIsInstance<EngineEffect.PersistDraft>().single().draft
        assertEquals(5L * 60_000L, draft.actualDurationMs)
        assertEquals(CompletionStatus.COMPLETED, draft.completionStatus)
        assertEquals(
            draft.completionId,
            resolveExplicitSaveDraftId(pausedAfterBreak, finished.effects, wasDraftInserted = true),
        )
    }
}

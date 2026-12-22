package com.studytimer.app.domain.timer

import com.studytimer.app.domain.model.ActiveTimerState
import com.studytimer.app.domain.model.ClockSample
import com.studytimer.app.domain.model.StudyAudioSettings
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPolicy
import com.studytimer.app.domain.model.TimerStatus
import com.studytimer.app.domain.model.didStartBreak
import com.studytimer.app.domain.model.shouldKeepScreenOn
import org.junit.Assert.*
import org.junit.Test

class TimerFeedbackTest {
    private var seq = 0
    private val engine = TimerEngine { "segment-${++seq}" }
    private val policy = TimerPolicy(autoStartBreak = true)
    private val audio = StudyAudioSettings(trackId = "track", enabled = true)
    private fun time(offset: Long) = ClockSample(10000L + offset, 1700000000000L + offset, 1)
    private fun running(mode: TimerMode) =
        engine.reduce(ActiveTimerState.initial(mode, policy), TimerCommand.Start, time(0), policy).state

    @Test fun allModesPauseResumeThenFinishOnce() {
        for (mode in TimerMode.entries) {
            val active = running(mode)
            val paused = engine.reduce(active, TimerCommand.Pause, time(1000), policy).state
            val resumed = engine.reduce(paused, TimerCommand.Resume, time(2000), policy).state
            val command = TimerCommand.FinishStudy(requireNotNull(TimerActionTarget.fromState(resumed)))
            val result = engine.reduce(resumed, command, time(4000), policy)
            val draftId = resolveExplicitSaveDraftId(resumed, result.effects, true)
            assertTrue(shouldPlayManualFinish(command, draftId, result.effects))
            assertFalse(shouldPlayManualFinish(command, null, result.effects))
            assertEquals(TimerStatus.IDLE, result.state.status)
            assertTrue(engine.reduce(result.state, command, time(5000), policy).effects.isEmpty())
            for ((state, expected) in listOf(active to true, paused to false, resumed to true, result.state to false)) {
                assertEquals(expected, audio.shouldPlay(state.status, state.phase))
                assertEquals(expected, shouldKeepScreenOn(true, state.status, true))
                assertFalse(shouldKeepScreenOn(false, state.status, true))
                assertFalse(shouldKeepScreenOn(true, state.status, false))
                assertFalse(audio.copy(enabled = false).shouldPlay(state.status, state.phase))
            }
        }
    }

    @Test fun finishAtDeadlineDoesNotDuplicateNaturalAlertOrPlayMusicOnBreak() {
        for (mode in listOf(TimerMode.POMODORO, TimerMode.CUSTOM_COUNTDOWN)) {
            val active = running(mode)
            val command = TimerCommand.FinishStudy(requireNotNull(TimerActionTarget.fromState(active)))
            val result = engine.reduce(active, command, time(active.plannedDurationMs), policy)
            val id = resolveExplicitSaveDraftId(active, result.effects, true)
            assertNotNull(id)
            assertEquals(1, result.effects.filterIsInstance<EngineEffect.ShowCompletionNotification>().size)
            assertFalse(shouldPlayManualFinish(command, id, result.effects))
            assertTrue(didStartBreak(active, result.state))
            assertFalse(audio.shouldPlay(result.state.status, result.state.phase))
            val end = engine.reduce(result.state, TimerCommand.Reconcile,
                time(active.plannedDurationMs + result.state.plannedDurationMs), policy)
            assertEquals(result.state.phase, end.effects.filterIsInstance<EngineEffect.ShowCompletionNotification>()
                .single().completedPhase)
        }
    }

    @Test fun stopwatchBreakIsNotAStudyFinishAndResumeIsNotANewBreak() {
        val study = running(TimerMode.STOPWATCH)
        val start = engine.reduce(study, TimerCommand.StartOpenBreak(60000), time(1000), policy)
        assertTrue(didStartBreak(study, start.state))
        assertFalse(audio.shouldPlay(start.state.status, start.state.phase))
        val paused = engine.reduce(start.state, TimerCommand.Pause, time(2000), policy).state
        val resumed = engine.reduce(paused, TimerCommand.Resume, time(3000), policy).state
        assertFalse(didStartBreak(paused, resumed))
        val end = engine.reduce(resumed, TimerCommand.Reconcile, time(62000), policy)
        assertEquals(1, end.effects.filterIsInstance<EngineEffect.ShowCompletionNotification>().size)
        assertFalse(end.effects.any { it is EngineEffect.PersistDraft })
    }
}

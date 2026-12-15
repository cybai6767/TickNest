package com.studytimer.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BreakCueTest {
    @Test
    fun startsForAnActualBreakButNotForQueueOrResume() {
        val focus = ActiveTimerState.initial(TimerMode.POMODORO).copy(status = TimerStatus.RUNNING)
        val queued = focus.copy(phase = TimerPhase.SHORT_BREAK, status = TimerStatus.IDLE)
        val running = queued.copy(status = TimerStatus.RUNNING)
        assertFalse(didStartBreak(focus, queued))
        assertTrue(didStartBreak(focus, running))
        assertTrue(didStartBreak(queued, running))
        assertFalse(didStartBreak(running.copy(status = TimerStatus.PAUSED), running))
        assertFalse(didStartBreak(running, running))
    }
}

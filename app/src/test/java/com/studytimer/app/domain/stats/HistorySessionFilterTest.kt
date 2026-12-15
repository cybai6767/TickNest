package com.studytimer.app.domain.stats

import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorySessionFilterTest {

    private fun makeSession(
        id: String,
        mode: TimerMode,
        isManual: Boolean = false,
    ): StudySession = StudySession(
        id = id,
        mode = mode,
        completionStatus = CompletionStatus.COMPLETED,
        startedAtWallMs = 10_000L,
        endedAtWallMs = 70_000L,
        plannedDurationMs = 60_000L,
        durationMs = 60_000L,
        subjectId = "sub-1",
        topic = null,
        notes = null,
        isManualEntry = isManual,
    )

    @Test
    fun badgeLabelsMapFocusPomodoroCountdownAndManualCleanly() {
        assertEquals("Focus", HistorySessionFilter.badgeLabelFor(makeSession("1", TimerMode.STOPWATCH)))
        assertEquals("Pomodoro", HistorySessionFilter.badgeLabelFor(makeSession("2", TimerMode.POMODORO)))
        assertEquals("Countdown", HistorySessionFilter.badgeLabelFor(makeSession("3", TimerMode.CUSTOM_COUNTDOWN)))
        assertEquals("Manual", HistorySessionFilter.badgeLabelFor(makeSession("4", TimerMode.CUSTOM_COUNTDOWN, isManual = true)))
        assertEquals("Manual", HistorySessionFilter.badgeLabelFor(makeSession("5", TimerMode.STOPWATCH, isManual = true)))
    }

    @Test
    fun modeFilterSeparatesTimedModesAndManualEntriesWithoutOverlap() {
        val focus = makeSession("f", TimerMode.STOPWATCH, isManual = false)
        val pomo = makeSession("p", TimerMode.POMODORO, isManual = false)
        val countdown = makeSession("c", TimerMode.CUSTOM_COUNTDOWN, isManual = false)
        val manual = makeSession("m", TimerMode.CUSTOM_COUNTDOWN, isManual = true)
        val all = listOf(focus, pomo, countdown, manual)

        assertEquals(all, HistorySessionFilter.filter(all, HistoryModeFilter.ALL))
        assertEquals(listOf(focus), HistorySessionFilter.filter(all, HistoryModeFilter.FOCUS))
        assertEquals(listOf(pomo), HistorySessionFilter.filter(all, HistoryModeFilter.POMODORO))
        assertEquals(listOf(countdown), HistorySessionFilter.filter(all, HistoryModeFilter.COUNTDOWN))
        assertEquals(listOf(manual), HistorySessionFilter.filter(all, HistoryModeFilter.MANUAL))
    }
}

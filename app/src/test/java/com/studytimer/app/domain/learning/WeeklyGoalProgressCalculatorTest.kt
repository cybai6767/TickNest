package com.studytimer.app.domain.learning

import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyGoalProgressCalculatorTest {

    @Test
    fun computeActualWeeklyMinutesSumsOnlySessionsInsideWeekRange() {
        val weekStart = 1_700_000_000_000L
        val weekEnd = weekStart + 7L * 24L * 60L * 60L * 1000L

        val sessions = listOf(
            StudySession(
                id = "s-before",
                mode = TimerMode.POMODORO,
                completionStatus = CompletionStatus.COMPLETED,
                startedAtWallMs = weekStart - 25L * 60_000L,
                endedAtWallMs = weekStart - 1L,
                plannedDurationMs = 25L * 60_000L,
                durationMs = 25L * 60_000L,
                subjectId = null,
                topic = null,
                notes = null,
            ),
            StudySession(
                id = "s-in-1",
                mode = TimerMode.POMODORO,
                completionStatus = CompletionStatus.COMPLETED,
                startedAtWallMs = weekStart + 1_000L,
                endedAtWallMs = weekStart + 25L * 60_000L,
                plannedDurationMs = 25L * 60_000L,
                durationMs = 25L * 60_000L,
                subjectId = null,
                topic = "Algorithms",
                notes = null,
            ),
            StudySession(
                id = "s-in-2",
                mode = TimerMode.STOPWATCH,
                completionStatus = CompletionStatus.COMPLETED,
                startedAtWallMs = weekStart + 3_600_000L,
                endedAtWallMs = weekStart + 3_600_000L + 40L * 60_000L,
                plannedDurationMs = 0L,
                durationMs = 40L * 60_000L,
                subjectId = null,
                topic = "Networks",
                notes = null,
            ),
            StudySession(
                id = "s-after",
                mode = TimerMode.CUSTOM_COUNTDOWN,
                completionStatus = CompletionStatus.COMPLETED,
                startedAtWallMs = weekEnd,
                endedAtWallMs = weekEnd + 15L * 60_000L,
                plannedDurationMs = 15L * 60_000L,
                durationMs = 15L * 60_000L,
                subjectId = null,
                topic = null,
                notes = null,
            ),
        )

        val actualMinutes = computeActualWeeklyMinutes(sessions, weekStart, weekEnd)
        assertEquals(65, actualMinutes)
    }

    @Test
    fun defaultCalculatorReturnsNotImplementedWithoutBreakingSuite() {
        val calculator: WeeklyGoalProgressCalculator = DefaultWeeklyGoalProgressCalculator()
        val result = calculator.calculate(
            WeeklyGoalInput(actualWeeklyMinutes = 65, targetWeeklyMinutes = 300)
        )
        assertTrue(result is WeeklyGoalProgress.NotImplemented)
        assertEquals(65, (result as WeeklyGoalProgress.NotImplemented).actualWeeklyMinutes)
    }
}

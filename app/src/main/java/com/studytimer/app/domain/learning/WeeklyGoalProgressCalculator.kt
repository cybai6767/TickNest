package com.studytimer.app.domain.learning

import com.studytimer.app.domain.model.StudySession

/**
 * Reserved owner learning seam for calculating weekly study-goal progress.
 *
 * Regular weekly study totals are computed independently via [computeActualWeeklyMinutes]
 * so the app's Statistics screen and default unit test suite remain green until the owner
 * implements [WeeklyGoalProgressCalculator].
 */
data class WeeklyGoalInput(
    val actualWeeklyMinutes: Int,
    val targetWeeklyMinutes: Int,
)

sealed interface WeeklyGoalProgress {
    data class NotImplemented(val actualWeeklyMinutes: Int) : WeeklyGoalProgress

    data class Computed(
        val actualWeeklyMinutes: Int,
        val targetWeeklyMinutes: Int,
        val percentComplete: Int,
        val remainingMinutes: Int,
        val isGoalMet: Boolean,
    ) : WeeklyGoalProgress
}

interface WeeklyGoalProgressCalculator {
    fun calculate(input: WeeklyGoalInput): WeeklyGoalProgress
}

/**
 * Safe placeholder implementation shipped until the owner completes the learning exercise.
 */
class DefaultWeeklyGoalProgressCalculator : WeeklyGoalProgressCalculator {
    override fun calculate(input: WeeklyGoalInput): WeeklyGoalProgress =
        WeeklyGoalProgress.NotImplemented(actualWeeklyMinutes = input.actualWeeklyMinutes.coerceAtLeast(0))
}

/**
 * Computes actual completed study minutes within [weekStartWallMs, weekEndWallMs) directly
 * from saved [StudySession] records, independent of the weekly goal progress calculation.
 */
fun computeActualWeeklyMinutes(
    sessions: List<StudySession>,
    weekStartWallMs: Long,
    weekEndWallMs: Long,
): Int {
    if (weekEndWallMs <= weekStartWallMs) return 0
    val totalMs = sessions
        .asSequence()
        .filter { it.endedAtWallMs in weekStartWallMs until weekEndWallMs }
        .sumOf { it.durationMs.coerceAtLeast(0L) }
    return (totalMs / 60_000L).toInt()
}

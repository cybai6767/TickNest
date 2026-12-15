// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.goals

import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.i18n.dateFormatForLanguage
import com.studytimer.app.i18n.localized
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DailyStudyTargetProgress(
    val targetMinutes: Int,
    val completedDurationMs: Long,
    val progressFraction: Float,
    val remainingMs: Long,
    val isReached: Boolean,
    val dateLabel: String,
)

sealed interface DailyTargetValidationResult {
    data class Valid(val targetMinutes: Int) : DailyTargetValidationResult
    data class Invalid(val message: String) : DailyTargetValidationResult
}

/**
 * Pure Kotlin calculator for the optional daily study target.
 *
 * - Sums all saved sessions across ALL subjects and ALL modes whose local completion date
 *   (`endedAtWallMs` in [zoneId]) falls inside today's DST-safe half-open local calendar day
 *   `[today.atStartOfDay(zoneId), today.plusDays(1).atStartOfDay(zoneId))`.
 */
object DailyStudyTargetCalculator {
    const val MIN_TARGET_MINUTES = 5
    const val MAX_TARGET_MINUTES = 720 // 12 hours max

    private val DATE_LABEL_FORMAT: DateTimeFormatter by dateFormatForLanguage("EEE, MMM d", "M月d日 EEE")

    fun validateTargetMinutes(
        hoursText: String,
        minutesText: String,
    ): DailyTargetValidationResult {
        val hRaw = hoursText.trim()
        val mRaw = minutesText.trim()
        val hours = if (hRaw.isEmpty()) 0 else hRaw.toIntOrNull()
            ?: return DailyTargetValidationResult.Invalid(localized("Enter valid whole hours.", "小时数须为整数。"))
        val mins = if (mRaw.isEmpty()) 0 else mRaw.toIntOrNull()
            ?: return DailyTargetValidationResult.Invalid(localized("Enter valid whole minutes.", "分钟数须为整数。"))
        if (hours < 0 || mins < 0 || mins >= 60) {
            return DailyTargetValidationResult.Invalid(localized("Minutes must be between 0 and 59.", "分钟数须在 0 到 59 之间。"))
        }
        if (hours > 12) {
            return DailyTargetValidationResult.Invalid(localized("Hours must be between 0 and 12.", "小时数须在 0 到 12 之间。"))
        }
        val total = hours.toLong() * 60 + mins
        if (total < MIN_TARGET_MINUTES) {
            return DailyTargetValidationResult.Invalid(localized("Daily target must be at least $MIN_TARGET_MINUTES minutes.", "每日目标至少为 ${MIN_TARGET_MINUTES} 分钟。"))
        }
        if (total > MAX_TARGET_MINUTES) {
            return DailyTargetValidationResult.Invalid(localized("Daily target cannot exceed 12 hours.", "每日目标不能超过 12 小时。"))
        }
        return DailyTargetValidationResult.Valid(total.toInt())
    }

    /** Counts consecutive local days meeting the current target, including today once reached. */
    fun currentStreak(
        targetMinutes: Int,
        sessions: List<StudySession>,
        nowWallMs: Long,
        zoneId: ZoneId,
    ): Int {
        if (targetMinutes <= 0) return 0
        val targetMs = targetMinutes * 60_000L
        val today = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate()
        val totals = sessions.asSequence().filter { it.endedAtWallMs <= nowWallMs }
            .groupingBy { Instant.ofEpochMilli(it.endedAtWallMs).atZone(zoneId).toLocalDate() }
            .fold(0L) { total, session -> total + session.durationMs.coerceIn(0, targetMs) }
        var day = if ((totals[today] ?: 0) >= targetMs) today else today.minusDays(1)
        var count = 0
        while ((totals[day] ?: 0) >= targetMs) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun calculate(
        targetMinutes: Int?,
        sessions: List<StudySession>,
        nowWallMs: Long,
        zoneId: ZoneId,
    ): DailyStudyTargetProgress? {
        if (targetMinutes == null || targetMinutes <= 0) return null
        val today = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate()
        val startMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val completedMs = sessions
            .asSequence()
            .filter { it.endedAtWallMs >= startMs && it.endedAtWallMs < endMs }
            .sumOf { it.durationMs.coerceAtLeast(0L) }

        val targetMs = targetMinutes.toLong() * 60_000L
        val remainingMs = (targetMs - completedMs).coerceAtLeast(0L)
        val fraction = if (targetMs > 0L) {
            (completedMs.toFloat() / targetMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        return DailyStudyTargetProgress(
            targetMinutes = targetMinutes,
            completedDurationMs = completedMs,
            progressFraction = fraction,
            remainingMs = remainingMs,
            isReached = completedMs >= targetMs,
            dateLabel = today.format(DATE_LABEL_FORMAT),
        )
    }
}

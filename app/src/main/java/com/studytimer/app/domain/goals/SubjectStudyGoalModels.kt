// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.goals

import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.i18n.dateFormatForLanguage
import com.studytimer.app.i18n.localized
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

enum class GoalDurationUnit {
    DAYS,
    MONTHS;

    companion object {
        fun fromStored(raw: String?): GoalDurationUnit? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

enum class GoalDurationPreset(
    private val english: String,
    private val chinese: String,
) {
    ONE_DAY("1 day", "1 天"),
    SEVEN_DAYS("7 days", "7 天"),
    ONE_MONTH("1 month", "1 个月"),
    THREE_MONTHS("3 months", "3 个月"),
    CUSTOM_DAYS("Custom", "自定义");

    val label: String get() = localized(english, chinese)

    companion object {
        fun fromGoal(goal: SubjectStudyGoal): GoalDurationPreset = when (goal.durationUnit) {
            GoalDurationUnit.DAYS -> when (goal.durationValue) {
                1 -> ONE_DAY
                7 -> SEVEN_DAYS
                else -> CUSTOM_DAYS
            }
            GoalDurationUnit.MONTHS -> when (goal.durationValue) {
                1 -> ONE_MONTH
                3 -> THREE_MONTHS
                else -> CUSTOM_DAYS
            }
        }
    }
}

/**
 * Offline subject study goal.
 * - New / `v2` goals persist an exact epoch-millisecond [endAtWallMs] computed at creation (or edit)
 *   as `createdAtWallMs` plus the chosen calendar days/months at the same local clock time, keeping
 *   expiry and session matching stable across time-zone changes.
 * - Legacy `v1` 7-day goals have `endAtWallMs == null` and preserve their exact original
 *   calendar-day boundaries (`[max(startDate 00:00, createdAtWallMs), startDate + 7 days 00:00)`).
 */
data class SubjectStudyGoal(
    val id: String,
    val subjectId: String,
    val targetDurationMinutes: Int,
    val startDateIso: String,
    val createdAtWallMs: Long,
    val durationUnit: GoalDurationUnit = GoalDurationUnit.DAYS,
    val durationValue: Int = 7,
    val endAtWallMs: Long? = null,
)

data class SubjectStudyGoalProgress(
    val goal: SubjectStudyGoal,
    val subject: Subject,
    val startDate: LocalDate,
    val endDateInclusive: LocalDate,
    val durationLabel: String,
    val windowLabel: String,
    val startedTimeLabel: String,
    val timeRemainingLabel: String,
    val targetDurationMs: Long,
    val loggedDurationMs: Long,
    val remainingDurationMs: Long,
    val matchingSessionCount: Int,
    val progressFraction: Float,
    val percentComplete: Int,
    val isGoalMet: Boolean,
    val daysRemaining: Int,
    val isWindowExpired: Boolean,
)

sealed interface SubjectStudyGoalValidationResult {
    data class Valid(
        val subjectId: String,
        val targetDurationMinutes: Int,
        val durationUnit: GoalDurationUnit,
        val durationValue: Int,
    ) : SubjectStudyGoalValidationResult

    data class Invalid(
        val subjectError: String? = null,
        val windowError: String? = null,
        val durationError: String? = null,
    ) : SubjectStudyGoalValidationResult
}

object SubjectStudyGoalValidator {
    const val LEGACY_WINDOW_DAYS = 7L
    const val MIN_CUSTOM_DAYS = 1
    const val MAX_CUSTOM_DAYS = 365
    const val MIN_TARGET_MINUTES = 1
    const val MAX_ABSOLUTE_TARGET_MINUTES = MAX_CUSTOM_DAYS * 24 * 60 // 365 full days

    fun isGoalExpired(
        goal: SubjectStudyGoal,
        nowWallMs: Long,
        zoneId: ZoneId,
    ): Boolean {
        val explicitEnd = goal.endAtWallMs
        if (explicitEnd != null) {
            return nowWallMs >= explicitEnd
        }
        val today = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate()
        val startDate = runCatching { LocalDate.parse(goal.startDateIso) }.getOrNull() ?: return true
        val endDateInclusive = startDate.plusDays(LEGACY_WINDOW_DAYS - 1L)
        return today.isAfter(endDateInclusive)
    }

    fun maxTargetHoursFor(unit: GoalDurationUnit, value: Int): Int = when (unit) {
        GoalDurationUnit.DAYS -> value.coerceIn(MIN_CUSTOM_DAYS, MAX_CUSTOM_DAYS) * 24
        GoalDurationUnit.MONTHS -> when (value) {
            1 -> 31 * 24
            3 -> 92 * 24
            else -> (value.coerceIn(1, 12) * 31) * 24
        }
    }

    fun durationLabel(unit: GoalDurationUnit, value: Int): String = when (unit) {
        GoalDurationUnit.DAYS -> if (value == 1) localized("1 day", "1 天") else localized("$value days", "${value} 天")
        GoalDurationUnit.MONTHS -> if (value == 1) localized("1 month", "1 个月") else localized("$value months", "${value} 个月")
    }

    fun resolveDurationSpec(
        preset: GoalDurationPreset,
        customDaysText: String,
    ): Pair<GoalDurationUnit, Int>? = when (preset) {
        GoalDurationPreset.ONE_DAY -> GoalDurationUnit.DAYS to 1
        GoalDurationPreset.SEVEN_DAYS -> GoalDurationUnit.DAYS to 7
        GoalDurationPreset.ONE_MONTH -> GoalDurationUnit.MONTHS to 1
        GoalDurationPreset.THREE_MONTHS -> GoalDurationUnit.MONTHS to 3
        GoalDurationPreset.CUSTOM_DAYS -> {
            val parsed = customDaysText.trim().toIntOrNull()
            if (parsed != null && parsed in MIN_CUSTOM_DAYS..MAX_CUSTOM_DAYS) {
                GoalDurationUnit.DAYS to parsed
            } else {
                null
            }
        }
    }

    fun validate(
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset = GoalDurationPreset.SEVEN_DAYS,
        customDaysText: String = "",
        subjects: List<Subject>,
        existingGoals: List<SubjectStudyGoal>,
        editingGoalId: String? = null,
        nowWallMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SubjectStudyGoalValidationResult {
        val chosenSubject = subjectId?.let { id -> subjects.firstOrNull { it.id == id } }
        val hasActiveDuplicate = chosenSubject != null && existingGoals.any { existing ->
            existing.subjectId == chosenSubject.id &&
                existing.id != editingGoalId &&
                !isGoalExpired(existing, nowWallMs, zoneId)
        }
        val subjectError = when {
            chosenSubject == null -> localized("Choose a subject for this goal.", "请选择目标科目。")
            hasActiveDuplicate ->
                localized("An active goal for ${chosenSubject.name} already exists.", "「${chosenSubject.name}」已有进行中的目标。")
            else -> null
        }

        val resolvedDuration = resolveDurationSpec(durationPreset, customDaysText)
        val windowError = if (resolvedDuration == null) {
            localized("Enter a whole number of days between $MIN_CUSTOM_DAYS and $MAX_CUSTOM_DAYS.", "请输入 ${MIN_CUSTOM_DAYS} 到 ${MAX_CUSTOM_DAYS} 之间的整数天数。")
        } else {
            null
        }

        val maxHours = resolvedDuration?.let { (unit, value) -> maxTargetHoursFor(unit, value) } ?: (7 * 24)
        val maxMinutes = maxHours * 60
        val periodLabel = resolvedDuration?.let { (unit, value) -> durationLabel(unit, value) } ?: localized("selected period", "所选周期")

        val hoursTrimmed = hoursText.trim()
        val minutesTrimmed = minutesText.trim()
        val parsedHours = if (hoursTrimmed.isEmpty()) 0 else hoursTrimmed.toIntOrNull()
        val parsedMinutes = if (minutesTrimmed.isEmpty()) 0 else minutesTrimmed.toIntOrNull()

        val durationError = when {
            parsedHours == null || parsedMinutes == null ->
                localized("Enter whole numbers for hours and minutes.", "小时和分钟须为整数。")
            parsedHours < 0 || parsedMinutes < 0 ->
                localized("Hours and minutes cannot be negative.", "小时和分钟不能为负数。")
            parsedMinutes >= 60 ->
                localized("Minutes must be between 0 and 59.", "分钟数须在 0 到 59 之间。")
            parsedHours > maxHours ->
                localized("Keep a $periodLabel target within $maxHours hours.", "${periodLabel}内的目标时长不能超过 ${maxHours} 小时。")
            else -> {
                val total = parsedHours * 60 + parsedMinutes
                when {
                    total < MIN_TARGET_MINUTES -> localized("Enter at least 1 minute.", "请至少输入 1 分钟。")
                    total > maxMinutes -> localized("Keep a $periodLabel target within $maxHours hours.", "${periodLabel}内的目标时长不能超过 ${maxHours} 小时。")
                    else -> null
                }
            }
        }

        if (
            subjectError != null ||
            windowError != null ||
            durationError != null ||
            chosenSubject == null ||
            resolvedDuration == null ||
            parsedHours == null ||
            parsedMinutes == null
        ) {
            return SubjectStudyGoalValidationResult.Invalid(
                subjectError = subjectError,
                windowError = windowError,
                durationError = durationError,
            )
        }

        return SubjectStudyGoalValidationResult.Valid(
            subjectId = chosenSubject.id,
            targetDurationMinutes = parsedHours * 60 + parsedMinutes,
            durationUnit = resolvedDuration.first,
            durationValue = resolvedDuration.second,
        )
    }
}

/**
 * Evaluates subject study goals against actual saved [StudySession] records using completion-time
 * attribution (`endedAtWallMs`).
 *
 * - New / `v2` goals count `[createdAtWallMs, endAtWallMs)` where `endAtWallMs` is stored as an
 *   exact instant (creation local date-time + selected calendar days/months via `ZonedDateTime`,
 *   handling month-end clamping and DST transitions while staying stable across zone changes).
 * - Legacy `v1` 7-day goals (`endAtWallMs == null`) preserve their exact original local-day window
 *   `[max(startDate 00:00, createdAtWallMs), startDate + 7 days 00:00)`.
 * - Unsaved completion drafts are never passed to or counted by this calculator.
 */
object SubjectStudyGoalCalculator {

    private val WINDOW_DATE_FORMAT: DateTimeFormatter by dateFormatForLanguage("MMM d", "M月d日")

    private val WINDOW_DATE_YEAR_FORMAT: DateTimeFormatter by dateFormatForLanguage("MMM d, uuuu", "uuuu年M月d日")

    private val START_TIME_FORMAT: DateTimeFormatter by dateFormatForLanguage("HH:mm", "HH:mm")

    /**
     * Computes the exact expiry epoch timestamp from [createdAtWallMs] at the same local clock time
     * [durationValue] calendar days or months later in [zoneId], handling month-end clamping and DST.
     */
    fun computeEndAtWallMs(
        createdAtWallMs: Long,
        durationUnit: GoalDurationUnit,
        durationValue: Int,
        zoneId: ZoneId,
    ): Long {
        val startZdt = Instant.ofEpochMilli(createdAtWallMs).atZone(zoneId)
        val endZdt = when (durationUnit) {
            GoalDurationUnit.DAYS -> startZdt.plusDays(durationValue.toLong())
            GoalDurationUnit.MONTHS -> startZdt.plusMonths(durationValue.toLong())
        }
        return endZdt.toInstant().toEpochMilli()
    }

    /**
     * Applies an edit to [existing], recalculating expiry strictly from the original
     * `existing.createdAtWallMs` (NEVER from edit time) whenever the duration changes.
     * - Preserves legacy `v1` (`endAtWallMs == null`) dates untouched if duration remains 7 days.
     * - Preserves stored stable `endAtWallMs` untouched if duration is unchanged on a `v2` goal.
     */
    fun applyEdit(
        existing: SubjectStudyGoal,
        subjectId: String,
        targetDurationMinutes: Int,
        durationUnit: GoalDurationUnit,
        durationValue: Int,
        zoneId: ZoneId,
    ): SubjectStudyGoal {
        val durationUnchanged = existing.durationUnit == durationUnit && existing.durationValue == durationValue
        val resolvedEndAtWallMs = when {
            existing.endAtWallMs == null && durationUnit == GoalDurationUnit.DAYS && durationValue == 7 -> null
            existing.endAtWallMs != null && durationUnchanged -> existing.endAtWallMs
            else -> computeEndAtWallMs(existing.createdAtWallMs, durationUnit, durationValue, zoneId)
        }
        return existing.copy(
            subjectId = subjectId,
            targetDurationMinutes = targetDurationMinutes,
            durationUnit = durationUnit,
            durationValue = durationValue,
            endAtWallMs = resolvedEndAtWallMs,
        )
    }

    fun formatInstantWindow(
        startWallMs: Long,
        endWallMs: Long,
        zoneId: ZoneId,
    ): String {
        val startZdt = Instant.ofEpochMilli(startWallMs).atZone(zoneId)
        val endZdt = Instant.ofEpochMilli(endWallMs).atZone(zoneId)
        val sameYear = startZdt.year == endZdt.year
        val dateFmt = if (sameYear) WINDOW_DATE_FORMAT else WINDOW_DATE_YEAR_FORMAT
        val startStr = localized("${startZdt.format(dateFmt)}, ${startZdt.format(START_TIME_FORMAT)}", "${startZdt.format(dateFmt)} ${startZdt.format(START_TIME_FORMAT)}")
        val endStr = localized("${endZdt.format(dateFmt)}, ${endZdt.format(START_TIME_FORMAT)}", "${endZdt.format(dateFmt)} ${endZdt.format(START_TIME_FORMAT)}")
        return "$startStr – $endStr"
    }

    fun formatWindowPreview(
        anchorWallMs: Long,
        preset: GoalDurationPreset,
        customDaysText: String,
        zoneId: ZoneId,
        existingGoal: SubjectStudyGoal? = null,
    ): String? {
        val spec = SubjectStudyGoalValidator.resolveDurationSpec(preset, customDaysText) ?: return null
        val (unit, value) = spec
        if (existingGoal != null) {
            if (existingGoal.endAtWallMs == null && unit == GoalDurationUnit.DAYS && value == 7) {
                val startDate = runCatching { LocalDate.parse(existingGoal.startDateIso) }.getOrNull()
                if (startDate != null) {
                    val endIncl = startDate.plusDays(SubjectStudyGoalValidator.LEGACY_WINDOW_DAYS - 1L)
                    val startTime = Instant.ofEpochMilli(existingGoal.createdAtWallMs).atZone(zoneId).format(START_TIME_FORMAT)
                    return localized("${startDate.format(WINDOW_DATE_FORMAT)} – ${endIncl.format(WINDOW_DATE_FORMAT)} (from $startTime)", "${startDate.format(WINDOW_DATE_FORMAT)} 至 ${endIncl.format(WINDOW_DATE_FORMAT)}（${startTime} 开始）")
                }
            }
            val durationUnchanged = existingGoal.durationUnit == unit && existingGoal.durationValue == value
            if (existingGoal.endAtWallMs != null && durationUnchanged) {
                return formatInstantWindow(existingGoal.createdAtWallMs, existingGoal.endAtWallMs, zoneId)
            }
        }
        val endWallMs = computeEndAtWallMs(anchorWallMs, unit, value, zoneId)
        return formatInstantWindow(anchorWallMs, endWallMs, zoneId)
    }

    fun evaluate(
        goals: List<SubjectStudyGoal>,
        sessions: List<StudySession>,
        subjects: List<Subject>,
        nowWallMs: Long,
        zoneId: ZoneId,
    ): List<SubjectStudyGoalProgress> {
        if (goals.isEmpty()) return emptyList()
        val subjectsById = subjects.associateBy { it.id }
        val today = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate()

        return goals.mapNotNull { goal ->
            val subject = subjectsById[goal.subjectId] ?: return@mapNotNull null
            val startDate = runCatching { LocalDate.parse(goal.startDateIso) }.getOrNull()
                ?: Instant.ofEpochMilli(goal.createdAtWallMs).atZone(zoneId).toLocalDate()

            val effectiveStartWallMs: Long
            val windowEndExclusiveWallMs: Long
            val endDateInclusive: LocalDate
            val isExpired: Boolean
            val daysRemaining: Int
            val timeRemainingLabel: String
            val windowLabel: String

            val explicitEnd = goal.endAtWallMs
            val startedTimeLabel = Instant.ofEpochMilli(goal.createdAtWallMs)
                .atZone(zoneId)
                .format(START_TIME_FORMAT)

            if (explicitEnd != null) {
                effectiveStartWallMs = goal.createdAtWallMs
                windowEndExclusiveWallMs = explicitEnd
                val endZdt = Instant.ofEpochMilli(explicitEnd).atZone(zoneId)
                endDateInclusive = endZdt.toLocalDate()
                isExpired = nowWallMs >= explicitEnd
                val remainingWindowMs = (explicitEnd - nowWallMs).coerceAtLeast(0L)
                daysRemaining = if (isExpired) {
                    0
                } else {
                    ceil(remainingWindowMs.toDouble() / 86_400_000.0).toInt().coerceAtLeast(1)
                }
                timeRemainingLabel = if (isExpired) {
                    localized("Ended", "已结束")
                } else {
                    formatRemainingWindow(remainingWindowMs)
                }
                windowLabel = formatInstantWindow(goal.createdAtWallMs, explicitEnd, zoneId)
            } else {
                // Legacy v1 7-day calendar window preserved verbatim
                val endDateExclusive = startDate.plusDays(SubjectStudyGoalValidator.LEGACY_WINDOW_DAYS)
                endDateInclusive = endDateExclusive.minusDays(1L)
                val windowStartWallMs = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
                effectiveStartWallMs = maxOf(windowStartWallMs, goal.createdAtWallMs)
                windowEndExclusiveWallMs = endDateExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
                isExpired = today.isAfter(endDateInclusive)
                daysRemaining = if (isExpired) {
                    0
                } else {
                    (ChronoUnit.DAYS.between(today, endDateInclusive).coerceAtLeast(0L) + 1L)
                        .toInt()
                        .coerceAtMost(SubjectStudyGoalValidator.LEGACY_WINDOW_DAYS.toInt())
                }
                timeRemainingLabel = if (isExpired) localized("Ended", "已结束") else localized("${daysRemaining}d left", "还剩 ${daysRemaining} 天")
                windowLabel = localized("${startDate.format(WINDOW_DATE_FORMAT)} – ${endDateInclusive.format(WINDOW_DATE_FORMAT)} (from $startedTimeLabel)", "${startDate.format(WINDOW_DATE_FORMAT)} 至 ${endDateInclusive.format(WINDOW_DATE_FORMAT)}（${startedTimeLabel} 开始）")
            }

            var loggedMs = 0L
            var matchCount = 0
            for (session in sessions) {
                if (
                    session.subjectId == goal.subjectId &&
                    session.endedAtWallMs >= effectiveStartWallMs &&
                    session.endedAtWallMs < windowEndExclusiveWallMs
                ) {
                    loggedMs += session.durationMs.coerceAtLeast(0L)
                    matchCount += 1
                }
            }

            val targetMs = goal.targetDurationMinutes.coerceAtLeast(1).toLong() * 60_000L
            val remainingMs = (targetMs - loggedMs).coerceAtLeast(0L)
            val fraction = (loggedMs.toDouble() / targetMs.toDouble()).toFloat().coerceIn(0f, 1f)
            val percent = ((loggedMs.toDouble() / targetMs.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            val isGoalMet = loggedMs >= targetMs
            val durationLabel = SubjectStudyGoalValidator.durationLabel(goal.durationUnit, goal.durationValue)

            SubjectStudyGoalProgress(
                goal = goal,
                subject = subject,
                startDate = startDate,
                endDateInclusive = endDateInclusive,
                durationLabel = durationLabel,
                windowLabel = windowLabel,
                startedTimeLabel = startedTimeLabel,
                timeRemainingLabel = timeRemainingLabel,
                targetDurationMs = targetMs,
                loggedDurationMs = loggedMs,
                remainingDurationMs = remainingMs,
                matchingSessionCount = matchCount,
                progressFraction = fraction,
                percentComplete = percent,
                isGoalMet = isGoalMet,
                daysRemaining = daysRemaining,
                isWindowExpired = isExpired,
            )
        }.sortedWith(
            compareBy<SubjectStudyGoalProgress> { it.isWindowExpired }
                .thenBy { it.isGoalMet }
                .thenByDescending { it.goal.createdAtWallMs }
        )
    }

    private fun formatRemainingWindow(remainingMs: Long): String {
        val totalMinutes = (remainingMs / 60_000L).coerceAtLeast(1L)
        val totalHours = totalMinutes / 60L
        val days = totalHours / 24L
        val remHours = totalHours % 24L
        val remMins = totalMinutes % 60L
        return when {
            days > 0L && remHours > 0L -> localized("${days}d ${remHours}h left", "还剩 ${days} 天 ${remHours} 小时")
            days > 0L -> localized("${days}d left", "还剩 ${days} 天")
            totalHours > 0L && remMins > 0L -> localized("${totalHours}h ${remMins}m left", "还剩 ${totalHours} 小时 ${remMins} 分钟")
            totalHours > 0L -> localized("${totalHours}h left", "还剩 ${totalHours} 小时")
            else -> localized("${totalMinutes}m left", "还剩 ${totalMinutes} 分钟")
        }
    }
}

/**
 * Compact pure-Kotlin serializer for persisting [SubjectStudyGoal] records in Preferences DataStore.
 * Supports seamless coexistence of `v1` legacy 7-day records and `v2` flexible-duration records.
 */
object SubjectStudyGoalCodec {
    private const val FIELD_DELIM = "|"
    private const val ROW_DELIM = "\n"

    fun encode(goals: List<SubjectStudyGoal>): String =
        goals.joinToString(ROW_DELIM) { g ->
            val safeId = g.id.replace(FIELD_DELIM, "").replace(ROW_DELIM, "")
            val safeSubjectId = g.subjectId.replace(FIELD_DELIM, "").replace(ROW_DELIM, "")
            if (g.endAtWallMs == null) {
                listOf(
                    "v1",
                    safeId,
                    safeSubjectId,
                    g.targetDurationMinutes.toString(),
                    g.startDateIso,
                    g.createdAtWallMs.toString(),
                ).joinToString(FIELD_DELIM)
            } else {
                listOf(
                    "v2",
                    safeId,
                    safeSubjectId,
                    g.targetDurationMinutes.toString(),
                    g.startDateIso,
                    g.createdAtWallMs.toString(),
                    g.durationUnit.name,
                    g.durationValue.toString(),
                    g.endAtWallMs.toString(),
                ).joinToString(FIELD_DELIM)
            }
        }

    fun decode(raw: String?): List<SubjectStudyGoal> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split(FIELD_DELIM)
            when {
                parts.size == 6 && parts[0] == "v1" -> {
                    val id = parts[1].takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val subjectId = parts[2].takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val minutes = parts[3].toIntOrNull()?.takeIf {
                        it in SubjectStudyGoalValidator.MIN_TARGET_MINUTES..SubjectStudyGoalValidator.MAX_ABSOLUTE_TARGET_MINUTES
                    } ?: return@mapNotNull null
                    val startIso = parts[4].takeIf {
                        runCatching { LocalDate.parse(it) }.isSuccess
                    } ?: return@mapNotNull null
                    val createdAt = parts[5].toLongOrNull() ?: return@mapNotNull null
                    SubjectStudyGoal(
                        id = id,
                        subjectId = subjectId,
                        targetDurationMinutes = minutes,
                        startDateIso = startIso,
                        createdAtWallMs = createdAt,
                        durationUnit = GoalDurationUnit.DAYS,
                        durationValue = 7,
                        endAtWallMs = null,
                    )
                }

                parts.size == 9 && parts[0] == "v2" -> {
                    val id = parts[1].takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val subjectId = parts[2].takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val minutes = parts[3].toIntOrNull()?.takeIf {
                        it in SubjectStudyGoalValidator.MIN_TARGET_MINUTES..SubjectStudyGoalValidator.MAX_ABSOLUTE_TARGET_MINUTES
                    } ?: return@mapNotNull null
                    val startIso = parts[4].takeIf {
                        runCatching { LocalDate.parse(it) }.isSuccess
                    } ?: return@mapNotNull null
                    val createdAt = parts[5].toLongOrNull() ?: return@mapNotNull null
                    val unit = GoalDurationUnit.fromStored(parts[6]) ?: return@mapNotNull null
                    val durationVal = parts[7].toIntOrNull()?.takeIf {
                        when (unit) {
                            GoalDurationUnit.DAYS -> it in SubjectStudyGoalValidator.MIN_CUSTOM_DAYS..SubjectStudyGoalValidator.MAX_CUSTOM_DAYS
                            GoalDurationUnit.MONTHS -> it in 1..12
                        }
                    } ?: return@mapNotNull null
                    val endAt = parts[8].toLongOrNull()?.takeIf { it > createdAt } ?: return@mapNotNull null
                    SubjectStudyGoal(
                        id = id,
                        subjectId = subjectId,
                        targetDurationMinutes = minutes,
                        startDateIso = startIso,
                        createdAtWallMs = createdAt,
                        durationUnit = unit,
                        durationValue = durationVal,
                        endAtWallMs = endAt,
                    )
                }

                else -> null
            }
        }.toList()
    }
}

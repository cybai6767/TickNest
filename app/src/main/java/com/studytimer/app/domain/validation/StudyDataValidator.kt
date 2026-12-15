// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.validation

import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.i18n.localized
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

sealed interface SubjectValidationResult {
    data class Valid(val normalizedName: String) : SubjectValidationResult
    data class Invalid(val message: String) : SubjectValidationResult
}

sealed interface SessionValidationResult {
    data class Valid(
        val durationMs: Long,
        val startedAtWallMs: Long,
        val endedAtWallMs: Long,
        val plannedDurationMs: Long,
        val topic: String?,
        val notes: String?,
    ) : SessionValidationResult

    data class Invalid(
        val durationError: String? = null,
        val dateError: String? = null,
        val timeError: String? = null,
        val topicError: String? = null,
        val notesError: String? = null,
    ) : SessionValidationResult {
        val summaryMessage: String
            get() = listOfNotNull(durationError, dateError, timeError, topicError, notesError)
                .firstOrNull()
                ?: localized("Please check the entered session details.", "请检查学习记录的内容。")
    }
}

object StudyDataValidator {
    const val MAX_SUBJECT_NAME_LENGTH = 60
    const val MIN_DURATION_MINUTES = 1
    const val MAX_DURATION_MINUTES = 720
    const val MAX_TOPIC_LENGTH = 120
    const val MAX_NOTES_LENGTH = 1000
    const val FUTURE_GRACE_MS = 5L * 60_000L

    private val STRICT_DATE_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

    private val STRICT_TIME_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)

    private val EARLIEST_VALID_DATE: LocalDate = LocalDate.of(2000, 1, 1)

    val SUBJECT_PALETTE: List<Long> = listOf(
        0xFF6C8CFFL, // Indigo
        0xFF4ADE80L, // Emerald
        0xFFF59E0BL, // Amber
        0xFFFB7185L, // Rose
        0xFF2DD4BFL, // Teal
        0xFFA78BFAL, // Violet
        0xFF38BDF8L, // Sky
        0xFFFB923CL, // Coral
    )

    fun pickSubjectColor(existingCount: Int): Long =
        SUBJECT_PALETTE[existingCount.coerceAtLeast(0) % SUBJECT_PALETTE.size]

    fun validateSubjectName(
        rawName: String,
        existingSubjects: List<Subject>,
        excludeSubjectId: String? = null,
    ): SubjectValidationResult {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return SubjectValidationResult.Invalid(localized("Subject name cannot be empty.", "科目名称不能为空。"))
        }
        if (trimmed.length > MAX_SUBJECT_NAME_LENGTH) {
            return SubjectValidationResult.Invalid(
                localized("Subject name must be $MAX_SUBJECT_NAME_LENGTH characters or fewer.", "科目名称最多 ${MAX_SUBJECT_NAME_LENGTH} 个字符。")
            )
        }
        val duplicate = existingSubjects.any { existing ->
            existing.id != excludeSubjectId &&
                existing.name.trim().equals(trimmed, ignoreCase = true)
        }
        if (duplicate) {
            return SubjectValidationResult.Invalid(localized("A subject named \"$trimmed\" already exists.", "已有科目「${trimmed}」。"))
        }
        return SubjectValidationResult.Valid(normalizedName = trimmed)
    }

    fun resolveValidSubjectId(
        candidateSubjectId: String?,
        existingSubjects: List<Subject>,
    ): String? {
        if (candidateSubjectId.isNullOrBlank()) return null
        return candidateSubjectId.takeIf { id -> existingSubjects.any { it.id == id } }
    }

    /**
     * Validates a brand-new manual study session entry.
     */
    fun validateSessionInput(
        durationMinutesText: String,
        dateIso: String,
        timeHm: String,
        topic: String,
        notes: String,
        nowWallMs: Long,
        zoneId: ZoneId,
    ): SessionValidationResult {
        val (durationMinutes, durationError) = parseDurationMinutes(durationMinutesText)
        val (parsedDate, initialDateError) = parseDate(dateIso)
        val (parsedTime, initialTimeError) = parseTime(timeHm)
        val (normalizedTopic, topicError) = validateTopic(topic)
        val (normalizedNotes, notesError) = validateNotes(notes)

        var dateError = initialDateError
        var timeError = initialTimeError
        var endedAtWallMs: Long? = null

        if (parsedDate != null && parsedTime != null && dateError == null && timeError == null) {
            val candidateEnd = LocalDateTime.of(parsedDate, parsedTime)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            if (candidateEnd > nowWallMs + FUTURE_GRACE_MS) {
                val today = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate()
                if (parsedDate.isAfter(today)) {
                    dateError = localized("Session date cannot be in the future.", "学习日期不能晚于今天。")
                } else {
                    timeError = localized("Session time cannot be in the future.", "学习时间不能晚于当前时间。")
                }
            } else {
                endedAtWallMs = candidateEnd
            }
        }

        if (
            durationError != null ||
            dateError != null ||
            timeError != null ||
            topicError != null ||
            notesError != null ||
            durationMinutes == null ||
            endedAtWallMs == null
        ) {
            return SessionValidationResult.Invalid(
                durationError = durationError,
                dateError = dateError,
                timeError = timeError,
                topicError = topicError,
                notesError = notesError,
            )
        }

        val durationMs = durationMinutes * 60_000L
        return SessionValidationResult.Valid(
            durationMs = durationMs,
            startedAtWallMs = endedAtWallMs - durationMs,
            endedAtWallMs = endedAtWallMs,
            plannedDurationMs = durationMs,
            topic = normalizedTopic,
            notes = normalizedNotes,
        )
    }

    /**
     * Validates an edit to an existing [StudySession], preserving exact recorded duration and
     * timestamps whenever the user did not intentionally modify them.
     *
     * - Metadata-only edit (`newDurationMinutesText == null && newDateIso == null && newTimeHm == null`):
     *   preserves [StudySession.durationMs], [StudySession.startedAtWallMs],
     *   [StudySession.endedAtWallMs], and [StudySession.plannedDurationMs] bit-for-bit,
     *   including <1m, >12h, paused, or non-round-trippable sessions.
     * - Duration-only edit: preserves exact [StudySession.endedAtWallMs] (including seconds/millis)
     *   and recomputes `startedAtWallMs = endedAtWallMs - newDurationMs`.
     * - End date/time-only edit: preserves exact [StudySession.durationMs] (and exact time-of-day
     *   seconds/nanos if only the date changed) and recomputes `startedAtWallMs = newEndedAtWallMs - durationMs`.
     * - Timed sessions always retain their original [StudySession.plannedDurationMs].
     */
    fun validateSessionEdit(
        existing: StudySession,
        newDurationMinutesText: String?,
        newDateIso: String?,
        newTimeHm: String?,
        topic: String,
        notes: String,
        nowWallMs: Long,
        zoneId: ZoneId,
    ): SessionValidationResult {
        val (normalizedTopic, topicError) = validateTopic(topic)
        val (normalizedNotes, notesError) = validateNotes(notes)

        val durationEdited = newDurationMinutesText != null
        val dateEdited = newDateIso != null
        val timeEdited = newTimeHm != null
        val timingEdited = durationEdited || dateEdited || timeEdited

        if (!timingEdited) {
            if (topicError != null || notesError != null) {
                return SessionValidationResult.Invalid(
                    topicError = topicError,
                    notesError = notesError,
                )
            }
            return SessionValidationResult.Valid(
                durationMs = existing.durationMs,
                startedAtWallMs = existing.startedAtWallMs,
                endedAtWallMs = existing.endedAtWallMs,
                plannedDurationMs = existing.plannedDurationMs,
                topic = normalizedTopic,
                notes = normalizedNotes,
            )
        }

        var durationError: String? = null
        val resolvedDurationMs: Long = if (durationEdited) {
            val (mins, err) = parseDurationMinutes(newDurationMinutesText)
            durationError = err
            if (mins != null) mins * 60_000L else existing.durationMs
        } else {
            existing.durationMs
        }

        var dateError: String? = null
        var timeError: String? = null
        val resolvedEndedAtWallMs: Long = if (dateEdited || timeEdited) {
            val existingZoned = Instant.ofEpochMilli(existing.endedAtWallMs).atZone(zoneId)
            val parsedDate: LocalDate? = if (dateEdited) {
                val (d, err) = parseDate(newDateIso)
                dateError = err
                d
            } else {
                existingZoned.toLocalDate()
            }
            val parsedTime: LocalTime? = if (timeEdited) {
                val (t, err) = parseTime(newTimeHm)
                timeError = err
                t
            } else {
                // Preserve exact recorded seconds & nanos when only the date is changed.
                existingZoned.toLocalTime()
            }

            if (parsedDate != null && parsedTime != null && dateError == null && timeError == null) {
                val candidateEnd = LocalDateTime.of(parsedDate, parsedTime)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
                if (candidateEnd > nowWallMs + FUTURE_GRACE_MS) {
                    val today = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate()
                    if (dateEdited && parsedDate.isAfter(today)) {
                        dateError = localized("Session date cannot be in the future.", "学习日期不能晚于今天。")
                    } else if (timeEdited) {
                        timeError = localized("Session time cannot be in the future.", "学习时间不能晚于当前时间。")
                    } else {
                        dateError = localized("Session date & time cannot be in the future.", "学习日期和时间不能晚于现在。")
                    }
                    existing.endedAtWallMs
                } else {
                    candidateEnd
                }
            } else {
                existing.endedAtWallMs
            }
        } else {
            existing.endedAtWallMs
        }

        if (
            durationError != null ||
            dateError != null ||
            timeError != null ||
            topicError != null ||
            notesError != null
        ) {
            return SessionValidationResult.Invalid(
                durationError = durationError,
                dateError = dateError,
                timeError = timeError,
                topicError = topicError,
                notesError = notesError,
            )
        }

        val recomputedStartWallMs = resolvedEndedAtWallMs - resolvedDurationMs
        val resolvedPlannedMs = if (existing.isManualEntry) {
            resolvedDurationMs
        } else {
            existing.plannedDurationMs
        }

        return SessionValidationResult.Valid(
            durationMs = resolvedDurationMs,
            startedAtWallMs = recomputedStartWallMs,
            endedAtWallMs = resolvedEndedAtWallMs,
            plannedDurationMs = resolvedPlannedMs,
            topic = normalizedTopic,
            notes = normalizedNotes,
        )
    }

    private fun parseDurationMinutes(text: String): Pair<Int?, String?> {
        val trimmed = text.trim()
        val minutes = trimmed.toIntOrNull()
        val error = when {
            trimmed.isEmpty() -> localized("Enter a duration in minutes.", "请输入学习时长（分钟）。")
            minutes == null -> localized("Duration must be a whole number of minutes.", "学习时长须为整数分钟。")
            minutes < MIN_DURATION_MINUTES -> localized("Duration must be at least $MIN_DURATION_MINUTES minute.", "学习时长至少为 ${MIN_DURATION_MINUTES} 分钟。")
            minutes > MAX_DURATION_MINUTES -> localized("Duration cannot exceed $MAX_DURATION_MINUTES minutes (12 hours).", "学习时长不能超过 ${MAX_DURATION_MINUTES} 分钟（12 小时）。")
            else -> null
        }
        return minutes to error
    }

    private fun parseDate(dateIso: String): Pair<LocalDate?, String?> {
        val trimmed = dateIso.trim()
        val parsed = try {
            LocalDate.parse(trimmed, STRICT_DATE_FORMAT)
        } catch (_: DateTimeParseException) {
            null
        }
        val error = when {
            trimmed.isEmpty() -> localized("Enter a date (YYYY-MM-DD).", "请输入日期（年-月-日）。")
            parsed == null -> localized("Use a valid date in YYYY-MM-DD format.", "请输入有效日期，格式为 YYYY-MM-DD。")
            parsed.isBefore(EARLIEST_VALID_DATE) -> localized("Date must be in year 2000 or later.", "年份不能早于 2000 年。")
            else -> null
        }
        return parsed to error
    }

    private fun parseTime(timeHm: String): Pair<LocalTime?, String?> {
        val trimmed = timeHm.trim()
        val parsed = try {
            LocalTime.parse(trimmed, STRICT_TIME_FORMAT)
        } catch (_: DateTimeParseException) {
            null
        }
        val error = when {
            trimmed.isEmpty() -> localized("Enter an end time (HH:mm).", "请输入结束时间（时:分）。")
            parsed == null -> localized("Use a valid 24-hour time in HH:mm format.", "请按 24 小时制输入有效时间，格式为 HH:mm。")
            else -> null
        }
        return parsed to error
    }

    private fun validateTopic(topic: String): Pair<String?, String?> {
        val normalized = topic.trim().takeIf { it.isNotEmpty() }
        val error = if ((normalized?.length ?: 0) > MAX_TOPIC_LENGTH) {
            localized("Topic must be $MAX_TOPIC_LENGTH characters or fewer.", "学习内容最多 ${MAX_TOPIC_LENGTH} 个字符。")
        } else {
            null
        }
        return normalized to error
    }

    private fun validateNotes(notes: String): Pair<String?, String?> {
        val normalized = notes.trim().takeIf { it.isNotEmpty() }
        val error = if ((normalized?.length ?: 0) > MAX_NOTES_LENGTH) {
            localized("Notes must be $MAX_NOTES_LENGTH characters or fewer.", "备注最多 ${MAX_NOTES_LENGTH} 个字符。")
        } else {
            null
        }
        return normalized to error
    }

    fun formatDateInput(wallMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(wallMs).atZone(zoneId).toLocalDate().format(STRICT_DATE_FORMAT)

    fun formatTimeInput(wallMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(wallMs).atZone(zoneId).toLocalTime().format(STRICT_TIME_FORMAT)
}

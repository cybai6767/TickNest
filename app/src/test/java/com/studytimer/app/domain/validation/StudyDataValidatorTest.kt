package com.studytimer.app.domain.validation

import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class StudyDataValidatorTest {

    private val existingSubjects = listOf(
        Subject(id = "sub-1", name = "Calculus", colorHex = 0xFF6C8CFFL, createdAtWallMs = 1_000L),
        Subject(id = "sub-2", name = "Operating Systems", colorHex = 0xFF4ADE80L, createdAtWallMs = 2_000L),
    )

    @Test
    fun subjectValidationRejectsBlankTooLongAndCaseInsensitiveDuplicates() {
        val blank = StudyDataValidator.validateSubjectName("   ", existingSubjects)
        assertTrue(blank is SubjectValidationResult.Invalid)
        assertTrue((blank as SubjectValidationResult.Invalid).message.contains("empty", ignoreCase = true))

        val tooLong = StudyDataValidator.validateSubjectName("A".repeat(61), existingSubjects)
        assertTrue(tooLong is SubjectValidationResult.Invalid)

        val duplicate = StudyDataValidator.validateSubjectName("  calculus  ", existingSubjects)
        assertTrue(duplicate is SubjectValidationResult.Invalid)
        assertTrue((duplicate as SubjectValidationResult.Invalid).message.contains("already exists", ignoreCase = true))

        val valid = StudyDataValidator.validateSubjectName("  Algorithms  ", existingSubjects)
        assertEquals(SubjectValidationResult.Valid("Algorithms"), valid)
    }

    @Test
    fun subjectRenameAllowsOwnCaseChangeButRejectsOtherSubjectDuplicate() {
        val selfCaseChange = StudyDataValidator.validateSubjectName(
            rawName = "CALCULUS",
            existingSubjects = existingSubjects,
            excludeSubjectId = "sub-1",
        )
        assertEquals(SubjectValidationResult.Valid("CALCULUS"), selfCaseChange)

        val collisionWithOther = StudyDataValidator.validateSubjectName(
            rawName = "operating systems",
            existingSubjects = existingSubjects,
            excludeSubjectId = "sub-1",
        )
        assertTrue(collisionWithOther is SubjectValidationResult.Invalid)
    }

    @Test
    fun resolveValidSubjectIdClearsDeletedOrBlankSubjectReferences() {
        assertEquals("sub-1", StudyDataValidator.resolveValidSubjectId("sub-1", existingSubjects))
        assertNull(StudyDataValidator.resolveValidSubjectId("deleted-id", existingSubjects))
        assertNull(StudyDataValidator.resolveValidSubjectId("   ", existingSubjects))
        assertNull(StudyDataValidator.resolveValidSubjectId(null, existingSubjects))
    }

    @Test
    fun sessionValidationAcceptsValidManualEntryAndComputesOrderedTimestamps() {
        val zone = ZoneOffset.UTC
        val nowWall = LocalDateTime.of(2026, 11, 29, 14, 0).toInstant(zone).toEpochMilli()

        val result = StudyDataValidator.validateSessionInput(
            durationMinutesText = "45",
            dateIso = "2026-11-29",
            timeHm = "13:30",
            topic = "  Dynamic Programming  ",
            notes = "   ",
            nowWallMs = nowWall,
            zoneId = zone,
        )

        assertTrue(result is SessionValidationResult.Valid)
        val valid = result as SessionValidationResult.Valid
        assertEquals(45L * 60_000L, valid.durationMs)
        assertEquals(
            LocalDateTime.of(2026, 11, 29, 13, 30).toInstant(zone).toEpochMilli(),
            valid.endedAtWallMs,
        )
        assertEquals(valid.endedAtWallMs - valid.durationMs, valid.startedAtWallMs)
        assertEquals("Dynamic Programming", valid.topic)
        assertNull(valid.notes)
    }

    @Test
    fun sessionValidationRejectsInvalidDurationDateTimeFutureAndOverlongFields() {
        val zone = ZoneOffset.UTC
        val nowWall = LocalDateTime.of(2026, 11, 29, 14, 0).toInstant(zone).toEpochMilli()

        val badDuration = StudyDataValidator.validateSessionInput(
            durationMinutesText = "0",
            dateIso = "2026-11-29",
            timeHm = "13:00",
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Invalid
        assertNotNull(badDuration.durationError)

        val hugeDuration = StudyDataValidator.validateSessionInput(
            durationMinutesText = "721",
            dateIso = "2026-11-29",
            timeHm = "13:00",
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Invalid
        assertNotNull(hugeDuration.durationError)

        // Invalid calendar day (Feb 30) and invalid hour (25:00)
        val badCalendar = StudyDataValidator.validateSessionInput(
            durationMinutesText = "25",
            dateIso = "2026-02-30",
            timeHm = "25:00",
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Invalid
        assertNotNull(badCalendar.dateError)
        assertNotNull(badCalendar.timeError)

        // Future timestamp beyond 5-minute grace rejected
        val futureTime = StudyDataValidator.validateSessionInput(
            durationMinutesText = "25",
            dateIso = "2026-11-29",
            timeHm = "15:00",
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Invalid
        assertNotNull(futureTime.timeError)

        // Future date rejected
        val futureDate = StudyDataValidator.validateSessionInput(
            durationMinutesText = "25",
            dateIso = "2026-11-30",
            timeHm = "09:00",
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Invalid
        assertNotNull(futureDate.dateError)

        // Overlong topic & notes rejected
        val overlong = StudyDataValidator.validateSessionInput(
            durationMinutesText = "30",
            dateIso = "2026-11-29",
            timeHm = "13:00",
            topic = "T".repeat(121),
            notes = "N".repeat(1001),
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Invalid
        assertNotNull(overlong.topicError)
        assertNotNull(overlong.notesError)
    }

    @Test
    fun metadataOnlyEditPreservesExactSubMinuteStopwatchTimingBitForBit() {
        // Exact Pixel 7 repro values: 4.479s stopwatch session edited for Topic only
        val existing = StudySession(
            id = "sw-repro-1",
            mode = TimerMode.STOPWATCH,
            completionStatus = CompletionStatus.COMPLETED,
            startedAtWallMs = 1_795_917_758_890L,
            endedAtWallMs = 1_795_917_763_369L,
            plannedDurationMs = 0L,
            durationMs = 4_479L,
            subjectId = null,
            topic = null,
            notes = null,
            isManualEntry = false,
        )

        val result = StudyDataValidator.validateSessionEdit(
            existing = existing,
            newDurationMinutesText = null,
            newDateIso = null,
            newTimeHm = null,
            topic = "Linear Algebra",
            notes = "Quick proof review",
            nowWallMs = 1_795_917_800_000L,
            zoneId = ZoneOffset.UTC,
        ) as SessionValidationResult.Valid

        assertEquals(4_479L, result.durationMs)
        assertEquals(1_795_917_758_890L, result.startedAtWallMs)
        assertEquals(1_795_917_763_369L, result.endedAtWallMs)
        assertEquals(0L, result.plannedDurationMs)
        assertEquals("Linear Algebra", result.topic)
        assertEquals("Quick proof review", result.notes)
    }

    @Test
    fun metadataOnlyEditPreservesOverTwelveHourPausedAndNonRoundTrippableSessions() {
        val zone = ZoneOffset.UTC
        val nowWall = LocalDateTime.of(2026, 11, 29, 14, 0).toInstant(zone).toEpochMilli()

        // 14-hour session with 2 hours of paused wall gap and pre-2000 skewed timestamp
        val longDurationMs = 14L * 60L * 60L * 1000L + 12_345L
        val pre2000End = LocalDateTime.of(1998, 6, 15, 10, 11, 12).toInstant(zone).toEpochMilli() + 789L
        val pausedStart = pre2000End - longDurationMs - 2L * 60L * 60L * 1000L
        val existing = StudySession(
            id = "long-paused-1",
            mode = TimerMode.POMODORO,
            completionStatus = CompletionStatus.FINISHED_EARLY,
            startedAtWallMs = pausedStart,
            endedAtWallMs = pre2000End,
            plannedDurationMs = 25L * 60_000L,
            durationMs = longDurationMs,
            subjectId = "sub-1",
            topic = "Old topic",
            notes = null,
            isManualEntry = false,
        )

        val result = StudyDataValidator.validateSessionEdit(
            existing = existing,
            newDurationMinutesText = null,
            newDateIso = null,
            newTimeHm = null,
            topic = "Updated topic",
            notes = "Added notes",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Valid

        assertEquals(longDurationMs, result.durationMs)
        assertEquals(pausedStart, result.startedAtWallMs)
        assertEquals(pre2000End, result.endedAtWallMs)
        assertEquals(25L * 60_000L, result.plannedDurationMs)
        assertEquals("Updated topic", result.topic)
        assertEquals("Added notes", result.notes)
    }

    @Test
    fun intentionalDurationOnlyEditPreservesExactEndTimeAndTimedPlannedDuration() {
        val zone = ZoneOffset.UTC
        val exactEnd = LocalDateTime.of(2026, 11, 29, 13, 42, 37).toInstant(zone).toEpochMilli() + 654L
        val existingTimed = StudySession(
            id = "pomo-1",
            mode = TimerMode.POMODORO,
            completionStatus = CompletionStatus.FINISHED_EARLY,
            startedAtWallMs = exactEnd - 10L * 60_000L,
            endedAtWallMs = exactEnd,
            plannedDurationMs = 25L * 60_000L,
            durationMs = 10L * 60_000L,
            subjectId = null,
            topic = null,
            notes = null,
            isManualEntry = false,
        )

        val edited = StudyDataValidator.validateSessionEdit(
            existing = existingTimed,
            newDurationMinutesText = "18",
            newDateIso = null,
            newTimeHm = null,
            topic = "Graphs",
            notes = "",
            nowWallMs = exactEnd + 60_000L,
            zoneId = zone,
        ) as SessionValidationResult.Valid

        assertEquals(18L * 60_000L, edited.durationMs)
        assertEquals(exactEnd, edited.endedAtWallMs) // Exact seconds & millis preserved!
        assertEquals(exactEnd - 18L * 60_000L, edited.startedAtWallMs)
        assertEquals(25L * 60_000L, edited.plannedDurationMs) // Timed session planned time retained!
    }

    @Test
    fun intentionalDateOrTimeOnlyEditPreservesExactDurationAndRecomputesStart() {
        val zone = ZoneOffset.UTC
        val nowWall = LocalDateTime.of(2026, 11, 29, 16, 0).toInstant(zone).toEpochMilli()
        val exactEnd = LocalDateTime.of(2026, 11, 29, 13, 42, 37).toInstant(zone).toEpochMilli() + 479L
        val existing = StudySession(
            id = "sw-exact-2",
            mode = TimerMode.STOPWATCH,
            completionStatus = CompletionStatus.COMPLETED,
            startedAtWallMs = exactEnd - 4_479L,
            endedAtWallMs = exactEnd,
            plannedDurationMs = 0L,
            durationMs = 4_479L,
            subjectId = null,
            topic = null,
            notes = null,
            isManualEntry = false,
        )

        // Date-only change: preserves exact 4479ms duration AND exact 13:42:37.479 time-of-day!
        val dateOnly = StudyDataValidator.validateSessionEdit(
            existing = existing,
            newDurationMinutesText = null,
            newDateIso = "2026-11-28",
            newTimeHm = null,
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Valid

        val expectedNewEnd = LocalDateTime.of(2026, 11, 28, 13, 42, 37).toInstant(zone).toEpochMilli() + 479L
        assertEquals(4_479L, dateOnly.durationMs)
        assertEquals(expectedNewEnd, dateOnly.endedAtWallMs)
        assertEquals(expectedNewEnd - 4_479L, dateOnly.startedAtWallMs)
        assertEquals(0L, dateOnly.plannedDurationMs)

        // Time-only change on a >12h timed session: preserves exact 13h duration and original date!
        val thirteenHoursMs = 13L * 60L * 60L * 1000L + 5_000L
        val timedLong = existing.copy(
            id = "long-timed-2",
            mode = TimerMode.CUSTOM_COUNTDOWN,
            plannedDurationMs = 60L * 60_000L,
            durationMs = thirteenHoursMs,
            startedAtWallMs = exactEnd - thirteenHoursMs,
        )
        val timeOnly = StudyDataValidator.validateSessionEdit(
            existing = timedLong,
            newDurationMinutesText = null,
            newDateIso = null,
            newTimeHm = "15:10",
            topic = "",
            notes = "",
            nowWallMs = nowWall,
            zoneId = zone,
        ) as SessionValidationResult.Valid

        val expectedTimeEnd = LocalDateTime.of(2026, 11, 29, 15, 10, 0).toInstant(zone).toEpochMilli()
        assertEquals(thirteenHoursMs, timeOnly.durationMs)
        assertEquals(expectedTimeEnd, timeOnly.endedAtWallMs)
        assertEquals(expectedTimeEnd - thirteenHoursMs, timeOnly.startedAtWallMs)
        assertEquals(60L * 60_000L, timeOnly.plannedDurationMs)
    }
}

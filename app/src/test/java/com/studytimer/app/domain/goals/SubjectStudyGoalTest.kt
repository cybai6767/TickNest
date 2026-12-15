package com.studytimer.app.domain.goals

import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class SubjectStudyGoalTest {

    private val math = Subject(id = "sub-math", name = "Mathematics", colorHex = 0xFFE0A458L, createdAtWallMs = 1_000L)
    private val phys = Subject(id = "sub-phys", name = "Physics", colorHex = 0xFF89BE97L, createdAtWallMs = 2_000L)

    private fun session(
        id: String,
        subjectId: String?,
        endedAtWallMs: Long,
        durationMs: Long,
        status: CompletionStatus = CompletionStatus.COMPLETED,
        isManual: Boolean = false,
    ): StudySession = StudySession(
        id = id,
        mode = TimerMode.STOPWATCH,
        completionStatus = status,
        startedAtWallMs = endedAtWallMs - durationMs,
        endedAtWallMs = endedAtWallMs,
        plannedDurationMs = durationMs,
        durationMs = durationMs,
        subjectId = subjectId,
        topic = null,
        notes = null,
        isManualEntry = isManual,
    )

    @Test
    fun validatorSupportsAllPresetsCustomDaysAndRejectsInvalidInputs() {
        val zone = ZoneOffset.UTC
        val activeNow = LocalDateTime.of(2026, 12, 1, 12, 0).toInstant(zone).toEpochMilli()
        val afterExpiryNow = LocalDateTime.of(2026, 12, 6, 10, 0).toInstant(zone).toEpochMilli()

        val mathGoal = SubjectStudyGoal(
            id = "g1",
            subjectId = math.id,
            targetDurationMinutes = 180,
            startDateIso = "2026-11-29",
            createdAtWallMs = LocalDateTime.of(2026, 11, 29, 10, 0).toInstant(zone).toEpochMilli(),
            durationUnit = GoalDurationUnit.DAYS,
            durationValue = 7,
            endAtWallMs = LocalDateTime.of(2026, 12, 6, 10, 0).toInstant(zone).toEpochMilli(),
        )

        // Valid presets: 1 day, 7 days, 1 month, 3 months, Custom 14 days
        val oneDay = SubjectStudyGoalValidator.validate(
            subjectId = phys.id,
            hoursText = "2",
            minutesText = "30",
            durationPreset = GoalDurationPreset.ONE_DAY,
            customDaysText = "",
            subjects = listOf(math, phys),
            existingGoals = listOf(mathGoal),
            nowWallMs = activeNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Valid
        assertEquals(GoalDurationUnit.DAYS, oneDay.durationUnit)
        assertEquals(1, oneDay.durationValue)
        assertEquals(150, oneDay.targetDurationMinutes)

        val oneMonth = SubjectStudyGoalValidator.validate(
            subjectId = phys.id,
            hoursText = "40",
            minutesText = "0",
            durationPreset = GoalDurationPreset.ONE_MONTH,
            customDaysText = "",
            subjects = listOf(math, phys),
            existingGoals = listOf(mathGoal),
            nowWallMs = activeNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Valid
        assertEquals(GoalDurationUnit.MONTHS, oneMonth.durationUnit)
        assertEquals(1, oneMonth.durationValue)
        assertEquals(2400, oneMonth.targetDurationMinutes)

        val threeMonths = SubjectStudyGoalValidator.validate(
            subjectId = phys.id,
            hoursText = "200",
            minutesText = "0",
            durationPreset = GoalDurationPreset.THREE_MONTHS,
            customDaysText = "",
            subjects = listOf(math, phys),
            existingGoals = listOf(mathGoal),
            nowWallMs = activeNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Valid
        assertEquals(GoalDurationUnit.MONTHS, threeMonths.durationUnit)
        assertEquals(3, threeMonths.durationValue)

        val custom14 = SubjectStudyGoalValidator.validate(
            subjectId = phys.id,
            hoursText = "10",
            minutesText = "15",
            durationPreset = GoalDurationPreset.CUSTOM_DAYS,
            customDaysText = "14",
            subjects = listOf(math, phys),
            existingGoals = listOf(mathGoal),
            nowWallMs = activeNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Valid
        assertEquals(GoalDurationUnit.DAYS, custom14.durationUnit)
        assertEquals(14, custom14.durationValue)
        assertEquals(615, custom14.targetDurationMinutes)

        // Invalid custom days: blank, 0, negative, non-numeric, > 365
        for (bad in listOf("", "0", "-5", "abc", "366")) {
            val res = SubjectStudyGoalValidator.validate(
                subjectId = phys.id,
                hoursText = "2",
                minutesText = "0",
                durationPreset = GoalDurationPreset.CUSTOM_DAYS,
                customDaysText = bad,
                subjects = listOf(math, phys),
                existingGoals = emptyList(),
                nowWallMs = activeNow,
                zoneId = zone,
            ) as SubjectStudyGoalValidationResult.Invalid
            assertNotNull("Expected windowError for customDays='$bad'", res.windowError)
        }

        // Target hours exceeding 1-day capacity (25h in 1 day) -> rejected
        val tooManyHoursForOneDay = SubjectStudyGoalValidator.validate(
            subjectId = phys.id,
            hoursText = "25",
            minutesText = "0",
            durationPreset = GoalDurationPreset.ONE_DAY,
            customDaysText = "",
            subjects = listOf(math, phys),
            existingGoals = emptyList(),
            nowWallMs = activeNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Invalid
        assertNotNull(tooManyHoursForOneDay.durationError)

        // Duplicate ACTIVE goal blocked; fresh goal AFTER exact expiry timestamp (Dec 6 10:00) allowed!
        val dupActive = SubjectStudyGoalValidator.validate(
            subjectId = math.id,
            hoursText = "2",
            minutesText = "0",
            durationPreset = GoalDurationPreset.SEVEN_DAYS,
            customDaysText = "",
            subjects = listOf(math, phys),
            existingGoals = listOf(mathGoal),
            nowWallMs = activeNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Invalid
        assertNotNull(dupActive.subjectError)

        val freshAfterExpiry = SubjectStudyGoalValidator.validate(
            subjectId = math.id,
            hoursText = "3",
            minutesText = "0",
            durationPreset = GoalDurationPreset.ONE_MONTH,
            customDaysText = "",
            subjects = listOf(math, phys),
            existingGoals = listOf(mathGoal),
            nowWallMs = afterExpiryNow,
            zoneId = zone,
        ) as SubjectStudyGoalValidationResult.Valid
        assertEquals(math.id, freshAfterExpiry.subjectId)
        assertEquals(GoalDurationUnit.MONTHS, freshAfterExpiry.durationUnit)
    }

    @Test
    fun exactEndTimeHandlesMonthEndDstAndRemainsStableAcrossTimeZoneChanges() {
        val nyZone = ZoneId.of("America/New_York")
        val tokyoZone = ZoneId.of("Asia/Tokyo")

        // 1. Month-end clamping: Jan 31, 2026 14:30 UTC + 1 month -> Feb 28, 2026 14:30 UTC
        val jan31 = LocalDateTime.of(2026, 1, 31, 14, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val end1m = SubjectStudyGoalCalculator.computeEndAtWallMs(jan31, GoalDurationUnit.MONTHS, 1, ZoneOffset.UTC)
        assertEquals(LocalDateTime.of(2026, 2, 28, 14, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), end1m)

        // 3 months from Jan 31 -> Apr 30, 2026 14:30 UTC
        val end3m = SubjectStudyGoalCalculator.computeEndAtWallMs(jan31, GoalDurationUnit.MONTHS, 3, ZoneOffset.UTC)
        assertEquals(LocalDateTime.of(2026, 4, 30, 14, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), end3m)

        // Leap year: Jan 31, 2028 14:30 UTC + 1 month -> Feb 29, 2028 14:30 UTC
        val jan31Leap = LocalDateTime.of(2028, 1, 31, 14, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val endLeap = SubjectStudyGoalCalculator.computeEndAtWallMs(jan31Leap, GoalDurationUnit.MONTHS, 1, ZoneOffset.UTC)
        assertEquals(LocalDateTime.of(2028, 2, 29, 14, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), endLeap)

        // 2. DST spring-forward in NY: Mar 7, 2026 14:30 EST + 1 day -> Mar 8, 2026 14:30 EDT (23 real hours!)
        val mar7Ny = LocalDateTime.of(2026, 3, 7, 14, 30).atZone(nyZone).toInstant().toEpochMilli()
        val mar8NyExpected = LocalDateTime.of(2026, 3, 8, 14, 30).atZone(nyZone).toInstant().toEpochMilli()
        val endSpring = SubjectStudyGoalCalculator.computeEndAtWallMs(mar7Ny, GoalDurationUnit.DAYS, 1, nyZone)
        assertEquals(mar8NyExpected, endSpring)
        assertEquals(23L * 3_600_000L, endSpring - mar7Ny)

        // 3. DST fall-back in NY: Oct 31, 2026 14:30 EDT + 1 day -> Nov 1, 2026 14:30 EST (25 real hours!)
        val oct31Ny = LocalDateTime.of(2026, 10, 31, 14, 30).atZone(nyZone).toInstant().toEpochMilli()
        val nov1NyExpected = LocalDateTime.of(2026, 11, 1, 14, 30).atZone(nyZone).toInstant().toEpochMilli()
        val endFall = SubjectStudyGoalCalculator.computeEndAtWallMs(oct31Ny, GoalDurationUnit.DAYS, 1, nyZone)
        assertEquals(nov1NyExpected, endFall)
        assertEquals(25L * 3_600_000L, endFall - oct31Ny)

        // 4. Stable stored endAtWallMs across timezone change (created in NY, evaluated later in Tokyo!)
        val goal = SubjectStudyGoal(
            id = "g-tz",
            subjectId = math.id,
            targetDurationMinutes = 60,
            startDateIso = "2026-03-07",
            createdAtWallMs = mar7Ny,
            durationUnit = GoalDurationUnit.DAYS,
            durationValue = 1,
            endAtWallMs = endSpring,
        )
        val oneMinBeforeEnd = endSpring - 60_000L
        val atExactEnd = endSpring
        val sessions = listOf(
            session("s-before-create", math.id, mar7Ny - 1L, 30L * 60_000L), // excluded
            session("s-just-inside", math.id, oneMinBeforeEnd, 25L * 60_000L), // included
            session("s-at-exact-end", math.id, atExactEnd, 20L * 60_000L), // excluded: half-open [start, end)
        )

        val evalNy = SubjectStudyGoalCalculator.evaluate(listOf(goal), sessions, listOf(math), oneMinBeforeEnd, nyZone).single()
        val evalTokyo = SubjectStudyGoalCalculator.evaluate(listOf(goal), sessions, listOf(math), oneMinBeforeEnd, tokyoZone).single()
        assertEquals(25L * 60_000L, evalNy.loggedDurationMs)
        assertEquals(25L * 60_000L, evalTokyo.loggedDurationMs)
        assertFalse(evalNy.isWindowExpired)
        assertFalse(evalTokyo.isWindowExpired)

        // At exact endAtWallMs in either timezone -> expired!
        val expiredTokyo = SubjectStudyGoalCalculator.evaluate(listOf(goal), sessions, listOf(math), atExactEnd, tokyoZone).single()
        assertTrue(expiredTokyo.isWindowExpired)
    }

    @Test
    fun editRecalculatesExpiryFromOriginalStartNotFromEditTime() {
        val zone = ZoneOffset.UTC
        val originalStart = LocalDateTime.of(2026, 11, 1, 10, 0).toInstant(zone).toEpochMilli()
        val originalEnd7d = SubjectStudyGoalCalculator.computeEndAtWallMs(originalStart, GoalDurationUnit.DAYS, 7, zone)
        val original = SubjectStudyGoal(
            id = "g-edit",
            subjectId = math.id,
            targetDurationMinutes = 120,
            startDateIso = "2026-11-01",
            createdAtWallMs = originalStart,
            durationUnit = GoalDurationUnit.DAYS,
            durationValue = 7,
            endAtWallMs = originalEnd7d,
        )

        // User edits on Nov 5 (4 days later) to change duration from 7 days -> 1 month.
        // Expiry MUST be Dec 1 10:00 (1 month from Nov 1 10:00), NOT Dec 5!
        val edited = SubjectStudyGoalCalculator.applyEdit(
            existing = original,
            subjectId = math.id,
            targetDurationMinutes = 300,
            durationUnit = GoalDurationUnit.MONTHS,
            durationValue = 1,
            zoneId = zone,
        )
        assertEquals(original.createdAtWallMs, edited.createdAtWallMs)
        assertEquals(original.startDateIso, edited.startDateIso)
        assertEquals(
            LocalDateTime.of(2026, 12, 1, 10, 0).toInstant(zone).toEpochMilli(),
            edited.endAtWallMs,
        )
    }

    @Test
    fun legacyV1SevenDayGoalPreservesExactOriginalDatesProgressAndCodecMigration() {
        val zone = ZoneOffset.UTC
        val createdAt = LocalDateTime.of(2026, 11, 29, 14, 0).toInstant(zone).toEpochMilli()
        val legacyLine = "v1|g-legacy|sub-math|120|2026-11-29|$createdAt"

        val decoded = SubjectStudyGoalCodec.decode(legacyLine).single()
        assertNull(decoded.endAtWallMs)
        assertEquals(GoalDurationUnit.DAYS, decoded.durationUnit)
        assertEquals(7, decoded.durationValue)

        // Legacy v1 window ends at start of Dec 6 (Nov 29 .. Dec 5 inclusive, NOT Dec 6 14:00!)
        val dec5Late = LocalDateTime.of(2026, 12, 5, 23, 59).toInstant(zone).toEpochMilli()
        val dec6Morning = LocalDateTime.of(2026, 12, 6, 9, 0).toInstant(zone).toEpochMilli()
        val sessions = listOf(
            session("s-before", math.id, createdAt - 1L, 30L * 60_000L), // excluded
            session("s-dec5", math.id, dec5Late, 45L * 60_000L, isManual = true), // included
            session("s-dec6", math.id, dec6Morning, 40L * 60_000L), // excluded for legacy v1!
        )
        val evalActive = SubjectStudyGoalCalculator.evaluate(listOf(decoded), sessions, listOf(math), dec5Late, zone).single()
        assertFalse(evalActive.isWindowExpired)
        assertEquals(45L * 60_000L, evalActive.loggedDurationMs)

        val evalExpired = SubjectStudyGoalCalculator.evaluate(listOf(decoded), sessions, listOf(math), dec6Morning, zone).single()
        assertTrue(evalExpired.isWindowExpired)
        assertEquals(45L * 60_000L, evalExpired.loggedDurationMs)

        // Coexistence in Codec: v1 legacy + v2 new goals round-trip cleanly together
        val v2Goal = SubjectStudyGoal(
            id = "g-v2",
            subjectId = phys.id,
            targetDurationMinutes = 600,
            startDateIso = "2026-11-30",
            createdAtWallMs = dec6Morning,
            durationUnit = GoalDurationUnit.MONTHS,
            durationValue = 3,
            endAtWallMs = SubjectStudyGoalCalculator.computeEndAtWallMs(dec6Morning, GoalDurationUnit.MONTHS, 3, zone),
        )
        val encodedBoth = SubjectStudyGoalCodec.encode(listOf(decoded, v2Goal))
        assertEquals(listOf(decoded, v2Goal), SubjectStudyGoalCodec.decode(encodedBoth))
        assertEquals(emptyList<SubjectStudyGoal>(), SubjectStudyGoalCodec.decode("corrupt|line\n"))
        assertEquals(emptyList<SubjectStudyGoal>(), SubjectStudyGoalCodec.decode(null))
    }

    @Test
    fun windowPreviewPreservesStoredV2EndAcrossTimeZoneDstDifferenceWhenDurationUnchanged() {
        val nyZone = ZoneId.of("America/New_York")
        // Created on Mar 7 2026 14:30 EST (= 19:30 UTC). +1 day in NY crosses spring-forward DST ->
        // stored endAtWallMs is Mar 8 2026 14:30 EDT (= 18:30 UTC, 23 real hours later).
        val createdAt = LocalDateTime.of(2026, 3, 7, 14, 30).atZone(nyZone).toInstant().toEpochMilli()
        val storedEnd = SubjectStudyGoalCalculator.computeEndAtWallMs(createdAt, GoalDurationUnit.DAYS, 1, nyZone)
        val goal = SubjectStudyGoal(
            id = "g-v2-dst",
            subjectId = math.id,
            targetDurationMinutes = 60,
            startDateIso = "2026-03-07",
            createdAtWallMs = createdAt,
            durationUnit = GoalDurationUnit.DAYS,
            durationValue = 1,
            endAtWallMs = storedEnd,
        )

        // Viewing Edit later in UTC (no DST) with unchanged 1-day duration MUST show the stored
        // 18:30 UTC deadline (matching applyEdit/evaluate), NOT recompute 19:30 UTC!
        val previewUnchanged = SubjectStudyGoalCalculator.formatWindowPreview(
            anchorWallMs = goal.createdAtWallMs,
            preset = GoalDurationPreset.ONE_DAY,
            customDaysText = "",
            zoneId = ZoneOffset.UTC,
            existingGoal = goal,
        )
        assertEquals(
            SubjectStudyGoalCalculator.formatInstantWindow(createdAt, storedEnd, ZoneOffset.UTC),
            previewUnchanged,
        )
        assertEquals("Mar 7, 19:30 – Mar 8, 18:30", previewUnchanged)

        // Changing duration to 7 days recalculates from original createdAt in the current zone
        val previewChanged = SubjectStudyGoalCalculator.formatWindowPreview(
            anchorWallMs = goal.createdAtWallMs,
            preset = GoalDurationPreset.SEVEN_DAYS,
            customDaysText = "",
            zoneId = ZoneOffset.UTC,
            existingGoal = goal,
        )
        assertEquals("Mar 7, 19:30 – Mar 14, 19:30", previewChanged)
    }
}

package com.studytimer.app.domain.companion

import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class StudyCompanionProviderTest {

    private val provider: StudyCompanionProvider = LocalStudyCompanionProvider()

    private fun session(
        id: String,
        endedAtWallMs: Long,
        durationMs: Long,
        subjectId: String? = null,
    ): StudySession = StudySession(
        id = id,
        mode = TimerMode.POMODORO,
        completionStatus = CompletionStatus.COMPLETED,
        startedAtWallMs = endedAtWallMs - durationMs,
        endedAtWallMs = endedAtWallMs,
        plannedDurationMs = durationMs,
        durationMs = durationMs,
        subjectId = subjectId,
        topic = null,
        notes = null,
        isManualEntry = false,
    )

    @Test
    fun studyPlanAlwaysMatchesTimeBudgetAndEndsOnFocusAcrossWideDurations() {
        val configs = listOf(
            TimerConfig.CLASSIC_DEFAULT, // 25/5/15 every 4
            TimerConfig(focusMinutes = 1, shortBreakMinutes = 1, longBreakMinutes = 3, longBreakInterval = 2),
            TimerConfig(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 20, longBreakInterval = 3),
        )
        val budgets = listOf(1, 5, 15, 25, 30, 35, 45, 60, 90, 120, 180, 240)

        for (cfg in configs) {
            for (budget in budgets) {
                val res = provider.buildStudyPlan(
                    StudyPlanRequest(
                        availableMinutesText = budget.toString(),
                        subjectName = "Algorithms",
                        preferredConfig = cfg,
                    )
                )
                assertTrue("Expected Valid for budget=$budget cfg=$cfg", res is StudyPlanResult.Valid)
                val plan = (res as StudyPlanResult.Valid).plan
                assertEquals("Budget mismatch for $budget", budget, plan.totalMinutes)
                assertEquals(budget, plan.blocks.sumOf { it.durationMinutes })
                assertEquals(budget, plan.totalFocusMinutes + plan.totalBreakMinutes)
                assertTrue(plan.blocks.isNotEmpty())
                assertEquals(PlanBlockKind.FOCUS, plan.blocks.first().kind)
                assertEquals(PlanBlockKind.FOCUS, plan.blocks.last().kind)
                assertTrue(plan.blocks.all { it.durationMinutes >= 1 })
            }
        }
    }

    @Test
    fun shortInputsProduceSingleFocusBlockAndInvalidInputsReturnInlineErrors() {
        val shortPlan = (provider.buildStudyPlan(
            StudyPlanRequest(availableMinutesText = "12", subjectName = null)
        ) as StudyPlanResult.Valid).plan
        assertEquals(1, shortPlan.blocks.size)
        assertEquals(12, shortPlan.blocks.single().durationMinutes)
        assertEquals(PlanBlockKind.FOCUS, shortPlan.blocks.single().kind)
        assertEquals(0, shortPlan.totalBreakMinutes)

        val tinyPlan = (provider.buildStudyPlan(
            StudyPlanRequest(availableMinutesText = "5")
        ) as StudyPlanResult.Valid).plan
        assertEquals(5, tinyPlan.totalMinutes)
        assertNotNull(tinyPlan.advisoryNote)

        val invalidZero = provider.buildStudyPlan(StudyPlanRequest(availableMinutesText = "0")) as StudyPlanResult.Invalid
        assertNotNull(invalidZero.minutesError)
        assertNull(invalidZero.sectionsError)

        val invalidBlank = provider.buildStudyPlan(StudyPlanRequest(availableMinutesText = "   ")) as StudyPlanResult.Invalid
        assertNotNull(invalidBlank.minutesError)

        val invalidTooLong = provider.buildStudyPlan(StudyPlanRequest(availableMinutesText = "481")) as StudyPlanResult.Invalid
        assertNotNull(invalidTooLong.minutesError)

        val invalidSections = provider.buildStudyPlan(
            StudyPlanRequest(availableMinutesText = "60", sectionCountText = "0")
        ) as StudyPlanResult.Invalid
        assertNull(invalidSections.minutesError)
        assertNotNull(invalidSections.sectionsError)
    }

    @Test
    fun sectionDistributionCoversAllSectionsBalancedAcrossFocusBlocks() {
        // 90m with 25/5 -> 3 focus blocks (25 + 5 + 25 + 5 + 30 = 90)
        // Case A: 5 sections across 3 focus blocks -> Sections 1–2, Sections 3–4, Section 5
        val moreSections = (provider.buildStudyPlan(
            StudyPlanRequest(
                availableMinutesText = "90",
                subjectName = "Calculus",
                sectionCountText = "5",
            )
        ) as StudyPlanResult.Valid).plan
        val focusAssignmentsA = moreSections.blocks
            .filter { it.kind == PlanBlockKind.FOCUS }
            .map { it.sectionAssignment }
        assertEquals(listOf("Sections 1–2", "Sections 3–4", "Section 5"), focusAssignmentsA)

        // Case B: 2 sections across 3 focus blocks -> Section 1 (Part 1/2), Section 1 (Part 2/2), Section 2
        val fewerSections = (provider.buildStudyPlan(
            StudyPlanRequest(
                availableMinutesText = "90",
                subjectName = "Calculus",
                sectionCountText = "2",
            )
        ) as StudyPlanResult.Valid).plan
        val focusAssignmentsB = fewerSections.blocks
            .filter { it.kind == PlanBlockKind.FOCUS }
            .map { it.sectionAssignment }
        assertEquals(
            listOf("Section 1 (Part 1/2)", "Section 1 (Part 2/2)", "Section 2"),
            focusAssignmentsB,
        )
    }

    @Test
    fun summaryCoversEmptyHistoryRecentGapAndNormalStudyWeekFromRealSessions() {
        val zone = ZoneOffset.UTC
        val nowWall = LocalDateTime.of(2026, 11, 29, 15, 0).toInstant(zone).toEpochMilli()
        val subjects = listOf(
            Subject(id = "algo", name = "Algorithms", colorHex = 0xFF6C8CFFL, createdAtWallMs = 1_000L),
        )

        // 1. Empty history
        val emptySummary = provider.summarizeHistory(
            CompanionSummaryRequest(emptyList(), subjects, nowWall, zone)
        )
        assertEquals(CompanionGuidanceKind.EMPTY_HISTORY, emptySummary.guidanceKind)
        assertEquals(0, emptySummary.thisWeekActualMinutes)
        assertEquals(0, emptySummary.activeDaysThisWeek)
        assertNull(emptySummary.daysSinceLastSession)

        // 2. Recent gap (last session 5 days ago -> Nov 24)
        val fiveDaysAgo = LocalDateTime.of(2026, 11, 24, 10, 0).toInstant(zone).toEpochMilli()
        val gapSummary = provider.summarizeHistory(
            CompanionSummaryRequest(
                sessions = listOf(session("old-1", fiveDaysAgo, 25L * 60_000L, subjectId = "algo")),
                subjects = subjects,
                nowWallMs = nowWall,
                zoneId = zone,
            )
        )
        assertEquals(CompanionGuidanceKind.RECENT_GAP, gapSummary.guidanceKind)
        assertEquals(5L, gapSummary.daysSinceLastSession)
        assertEquals(25, gapSummary.thisWeekActualMinutes)

        // 3. Normal active study week (Nov 28 + Nov 29)
        val yesterday = LocalDateTime.of(2026, 11, 28, 11, 0).toInstant(zone).toEpochMilli()
        val today = LocalDateTime.of(2026, 11, 29, 13, 0).toInstant(zone).toEpochMilli()
        val activeSummary = provider.summarizeHistory(
            CompanionSummaryRequest(
                sessions = listOf(
                    session("s1", yesterday, 30L * 60_000L, subjectId = "algo"),
                    session("s2", today, 20L * 60_000L, subjectId = "algo"),
                ),
                subjects = subjects,
                nowWallMs = nowWall,
                zoneId = zone,
            )
        )
        assertEquals(CompanionGuidanceKind.ACTIVE_WEEK, activeSummary.guidanceKind)
        assertEquals(50, activeSummary.thisWeekActualMinutes)
        assertEquals(2, activeSummary.activeDaysThisWeek)
        assertEquals(20L * 60_000L, activeSummary.todayDurationMs)
        assertEquals(25L * 60_000L, activeSummary.averageWeekSessionMs)
        assertEquals("Algorithms", activeSummary.topSubjectName)
        assertEquals(0L, activeSummary.daysSinceLastSession)
    }
}

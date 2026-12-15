package com.studytimer.app.domain.export

import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class StudyDataExporterTest {

    @Test
    fun exportsVersionedJsonWithExactFieldsEscapingAndDeterministicOrder() {
        val zone = ZoneOffset.UTC
        val exportedAt = LocalDateTime.of(2026, 11, 29, 14, 30, 0).toInstant(zone).toEpochMilli()

        val subjects = listOf(
            Subject(
                id = "sub-b",
                name = "Systems \"Low-Level\"\\OS",
                colorHex = 0xFF4ADE80L,
                createdAtWallMs = 1_700_000_002_000L,
            ),
            Subject(
                id = "sub-a",
                name = "Algorithms",
                colorHex = 0xFF6C8CFFL,
                createdAtWallMs = 1_700_000_001_000L,
            ),
        )
        val sessions = listOf(
            StudySession(
                id = "sess-older",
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
            ),
            StudySession(
                id = "sess-newer",
                mode = TimerMode.POMODORO,
                completionStatus = CompletionStatus.FINISHED_EARLY,
                startedAtWallMs = exportedAt - 15L * 60_000L,
                endedAtWallMs = exportedAt - 60_000L,
                plannedDurationMs = 25L * 60_000L,
                durationMs = 14L * 60_000L,
                subjectId = "sub-b",
                topic = "Line 1\nLine 2\t\"quoted\"",
                notes = "Backslash \\ preserved",
                isManualEntry = true,
            ),
        )

        val snap = StudyDataExporter.exportToJson(
            subjects = subjects,
            sessions = sessions,
            exportedAtWallMs = exportedAt,
            appPackage = "com.studytimer.app",
            appVersionName = "0.1.0",
            zoneId = zone,
        )

        assertEquals(1, snap.schemaVersion)
        assertEquals(2, snap.subjectCount)
        assertEquals(2, snap.sessionCount)
        assertEquals("studytimer-export-2026-11-29.json", snap.suggestedFileName)

        val json = snap.jsonContent
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"exportedAtWallMs\": $exportedAt"))
        assertTrue(json.contains("\"exportedAtIsoUtc\": \"2026-11-29T14:30:00Z\""))
        assertTrue(json.contains("\"durationMs\": 4479"))
        assertTrue(json.contains("\"startedAtWallMs\": 1795917758890"))
        assertTrue(json.contains("\"endedAtWallMs\": 1795917763369"))
        assertTrue(json.contains("\"completionStatus\": \"FINISHED_EARLY\""))
        assertTrue(json.contains("\"isManualEntry\": true"))
        assertTrue(json.contains("\"isManualEntry\": false"))
        // Proper JSON escaping
        assertTrue(json.contains("Systems \\\"Low-Level\\\"\\\\OS"))
        assertTrue(json.contains("Line 1\\nLine 2\\t\\\"quoted\\\""))
        assertTrue(json.contains("Backslash \\\\ preserved"))
        // Alphabetical subjects (Algorithms before Systems) & newest-first sessions
        assertTrue(json.indexOf("\"id\": \"sub-a\"") < json.indexOf("\"id\": \"sub-b\""))
        assertTrue(json.indexOf("\"id\": \"sess-newer\"") < json.indexOf("\"id\": \"sess-older\""))
    }

    @Test
    fun emptyExportProducesValidZeroCountJsonArchive() {
        val zone = ZoneOffset.UTC
        val exportedAt = LocalDateTime.of(2026, 11, 29, 0, 0, 0).toInstant(zone).toEpochMilli()
        val snap = StudyDataExporter.exportToJson(
            subjects = emptyList(),
            sessions = emptyList(),
            exportedAtWallMs = exportedAt,
            zoneId = zone,
        )
        assertEquals(0, snap.subjectCount)
        assertEquals(0, snap.sessionCount)
        assertTrue(snap.jsonContent.contains("\"subjects\": []"))
        assertTrue(snap.jsonContent.contains("\"sessions\": []"))
    }
}

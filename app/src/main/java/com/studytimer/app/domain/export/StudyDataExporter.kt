package com.studytimer.app.domain.export

import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class StudyDataExportSnapshot(
    val schemaVersion: Int,
    val jsonContent: String,
    val sessionCount: Int,
    val subjectCount: Int,
    val suggestedFileName: String,
)

/**
 * Pure Kotlin serializer producing a versioned, readable UTF-8 JSON archive of saved
 * [Subject] and [StudySession] records with exact timestamps, durations, stable IDs,
 * completion status, subject linkage, optional topic/notes, and manual-entry flag.
 */
object StudyDataExporter {
    const val SCHEMA_VERSION = 1

    private val FILE_DATE_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.US)

    fun defaultFileName(nowWallMs: Long, zoneId: ZoneId): String {
        val datePart = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate().format(FILE_DATE_FORMAT)
        return "studytimer-export-$datePart.json"
    }

    fun exportToJson(
        subjects: List<Subject>,
        sessions: List<StudySession>,
        exportedAtWallMs: Long,
        appPackage: String = "com.studytimer.app",
        appVersionName: String = "0.1.0",
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): StudyDataExportSnapshot {
        val sortedSubjects = subjects.sortedWith(
            compareBy<Subject> { it.name.lowercase(Locale.US) }.thenBy { it.id }
        )
        val sortedSessions = sessions.sortedWith(
            compareByDescending<StudySession> { it.endedAtWallMs }.thenBy { it.id }
        )
        val subjectsById = sortedSubjects.associateBy { it.id }
        val exportedIsoUtc = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(exportedAtWallMs))

        val sb = StringBuilder(2048)
        sb.append("{\n")
        sb.append("  \"schemaVersion\": ").append(SCHEMA_VERSION).append(",\n")
        sb.append("  \"appPackage\": ").append(jsonString(appPackage)).append(",\n")
        sb.append("  \"appVersionName\": ").append(jsonString(appVersionName)).append(",\n")
        sb.append("  \"exportedAtWallMs\": ").append(exportedAtWallMs).append(",\n")
        sb.append("  \"exportedAtIsoUtc\": ").append(jsonString(exportedIsoUtc)).append(",\n")
        sb.append("  \"subjectCount\": ").append(sortedSubjects.size).append(",\n")
        sb.append("  \"sessionCount\": ").append(sortedSessions.size).append(",\n")

        sb.append("  \"subjects\": [")
        if (sortedSubjects.isNotEmpty()) sb.append('\n')
        sortedSubjects.forEachIndexed { idx, subject ->
            sb.append("    {\n")
            sb.append("      \"id\": ").append(jsonString(subject.id)).append(",\n")
            sb.append("      \"name\": ").append(jsonString(subject.name)).append(",\n")
            sb.append("      \"colorHex\": ").append(jsonString(formatColorHex(subject.colorHex))).append(",\n")
            sb.append("      \"createdAtWallMs\": ").append(subject.createdAtWallMs).append('\n')
            sb.append("    }")
            if (idx < sortedSubjects.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (sortedSubjects.isNotEmpty()) "  ],\n" else "],\n")

        sb.append("  \"sessions\": [")
        if (sortedSessions.isNotEmpty()) sb.append('\n')
        sortedSessions.forEachIndexed { idx, session ->
            val resolvedSubjectName = session.subjectId?.let { subjectsById[it]?.name }
            sb.append("    {\n")
            sb.append("      \"id\": ").append(jsonString(session.id)).append(",\n")
            sb.append("      \"mode\": ").append(jsonString(session.mode.name)).append(",\n")
            sb.append("      \"completionStatus\": ").append(jsonString(session.completionStatus.name)).append(",\n")
            sb.append("      \"startedAtWallMs\": ").append(session.startedAtWallMs).append(",\n")
            sb.append("      \"endedAtWallMs\": ").append(session.endedAtWallMs).append(",\n")
            sb.append("      \"plannedDurationMs\": ").append(session.plannedDurationMs).append(",\n")
            sb.append("      \"durationMs\": ").append(session.durationMs).append(",\n")
            sb.append("      \"subjectId\": ").append(jsonNullableString(session.subjectId)).append(",\n")
            sb.append("      \"subjectName\": ").append(jsonNullableString(resolvedSubjectName)).append(",\n")
            sb.append("      \"topic\": ").append(jsonNullableString(session.topic)).append(",\n")
            sb.append("      \"notes\": ").append(jsonNullableString(session.notes)).append(",\n")
            sb.append("      \"isManualEntry\": ").append(session.isManualEntry).append('\n')
            sb.append("    }")
            if (idx < sortedSessions.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (sortedSessions.isNotEmpty()) "  ]\n" else "]\n")
        sb.append("}\n")

        return StudyDataExportSnapshot(
            schemaVersion = SCHEMA_VERSION,
            jsonContent = sb.toString(),
            sessionCount = sortedSessions.size,
            subjectCount = sortedSubjects.size,
            suggestedFileName = defaultFileName(exportedAtWallMs, zoneId),
        )
    }

    private fun formatColorHex(argb: Long): String =
        String.format(Locale.US, "#%08X", argb and 0xFFFFFFFFL)

    private fun jsonNullableString(value: String?): String =
        if (value == null) "null" else jsonString(value)

    private fun jsonString(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }
}

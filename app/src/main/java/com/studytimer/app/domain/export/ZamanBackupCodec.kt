// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.export

import com.studytimer.app.domain.goals.DailyStudyTargetCalculator
import com.studytimer.app.domain.goals.GoalDurationUnit
import com.studytimer.app.domain.goals.SubjectStudyGoal
import com.studytimer.app.domain.goals.SubjectStudyGoalValidator
import com.studytimer.app.domain.model.AccentPalette
import com.studytimer.app.domain.model.AlertSettings
import com.studytimer.app.domain.model.AppearanceSettings
import com.studytimer.app.domain.model.BreakSound
import com.studytimer.app.domain.model.ClockBackgroundFraming
import com.studytimer.app.domain.model.ClockBackgroundStyle
import com.studytimer.app.domain.model.ClockFontStyle
import com.studytimer.app.domain.model.ClockImage
import com.studytimer.app.domain.model.CompletionSound
import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.CountdownPreset
import com.studytimer.app.domain.model.PomodoroPreset
import com.studytimer.app.domain.model.PomodoroTiming
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.ThemeMode
import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.domain.validation.StudyDataValidator
import com.studytimer.app.domain.validation.TimerPresetValidator
import com.studytimer.app.i18n.localized
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

data class PortableCustomSound(
    val displayName: String,
    val extension: String,
    val bytes: ByteArray,
)

data class PortableBackupMedia(
    val clockPhotoBytes: ByteArray? = null,
    val customSound: PortableCustomSound? = null,
)

data class PortableBackupSettings(
    val baseConfig: TimerConfig,
    val globalAutoStartBreak: Boolean?,
    val globalAutoStartNextFocus: Boolean?,
    val pomodoroPresets: List<PomodoroPreset>,
    val activePomodoroPresetId: String?,
    val countdownPresets: List<CountdownPreset>,
    val activeCountdownPresetId: String?,
    val lastSelectedSubjectId: String?,
    val dailyStudyTargetMinutes: Int? = null,
    val statsPeriodMode: StatsPeriodMode = StatsPeriodMode.CALENDAR,
    val appearance: AppearanceSettings,
    val alerts: AlertSettings,
)

data class ZamanBackupPayload(
    val subjects: List<Subject>,
    val sessions: List<StudySession>,
    val goals: List<SubjectStudyGoal>,
    val preferences: TimerPreferencesSnapshot,
    val appearance: AppearanceSettings,
    val alerts: AlertSettings,
    val lastSelectedSubjectId: String?,
    val dailyStudyTargetMinutes: Int? = null,
    val statsPeriodMode: StatsPeriodMode = StatsPeriodMode.CALENDAR,
    val media: PortableBackupMedia = PortableBackupMedia(),
)

data class ZamanBackupExportResult(
    val schemaVersion: Int,
    val jsonContent: String,
    val suggestedFileName: String,
    val subjectCount: Int,
    val sessionCount: Int,
    val goalCount: Int,
    val pomodoroPresetCount: Int,
    val countdownPresetCount: Int,
    val includesClockPhoto: Boolean,
    val includesCustomSound: Boolean,
)

data class ValidatedZamanBackup(
    val schemaVersion: Int,
    val exportedAtWallMs: Long?,
    val subjects: List<Subject>,
    val sessions: List<StudySession>,
    val goals: List<SubjectStudyGoal>,
    val settings: PortableBackupSettings?,
    val media: PortableBackupMedia,
) {
    val summaryLine: String
        get() {
            val parts = mutableListOf(
                localized("${subjects.size} subject(s)", "${subjects.size} 个科目"),
                localized("${sessions.size} saved session(s)", "${sessions.size} 条学习记录"),
            )
            if (goals.isNotEmpty()) parts += localized("${goals.size} study goal(s)", "${goals.size} 个学习目标")
            settings?.let { s ->
                val presetCount = s.pomodoroPresets.size + s.countdownPresets.size
                if (presetCount > 0) parts += localized("$presetCount preset(s)", "${presetCount} 个预设")
                parts += localized("settings", "设置")
            }
            if (media.clockPhotoBytes != null) parts += localized("clock photo", "时钟背景")
            if (media.customSound != null) parts += localized("custom sound", "自定义提示音")
            return parts.joinToString(localized(", ", "，"))
        }
}

sealed interface BackupParseResult {
    data class Valid(val backup: ValidatedZamanBackup) : BackupParseResult
    data class Invalid(val message: String) : BackupParseResult
}

/**
 * Pure Kotlin, zero-dependency versioned portable backup encoder and strict validator (`schemaVersion = 2`,
 * backward-compatible with legacy `schemaVersion = 1` exports).
 *
 * Logical scope:
 * - Subjects, saved sessions (exact millisecond timestamps & stable IDs), study goals (v1 & v2),
 *   portable settings (base config, global auto-start switches, split Pomodoro & Countdown presets,
 *   appearance, alert choices), and bounded optional custom media (clock photo & custom alert audio).
 * - Intentionally omits runtime alarm schedules, OS permission grants, active running timer anchors,
 *   temporary one-session overrides, and unsaved completion drafts.
 */
object ZamanBackupCodec {
    const val SCHEMA_VERSION = 2
    const val FORMAT_ID = "zaman-backup"

    const val MAX_BACKUP_BYTES = 20L * 1024L * 1024L
    const val MAX_CLOCK_PHOTO_BYTES = ClockImage.MAX_BYTES
    const val MAX_CUSTOM_SOUND_BYTES = 10 * 1024 * 1024
    const val MAX_SUBJECTS = 5_000
    const val MAX_SESSIONS = 100_000
    const val MAX_GOALS = 5_000
    const val MAX_PRESETS_PER_MODE = 500
    private const val MAX_JSON_DEPTH = 32

    val ALLOWED_SOUND_EXTENSIONS = setOf("mp3", "ogg", "wav", "m4a", "flac", "aac", "opus")

    private val FILE_DATE_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.US)

    fun defaultFileName(nowWallMs: Long, zoneId: ZoneId): String {
        val datePart = Instant.ofEpochMilli(nowWallMs).atZone(zoneId).toLocalDate().format(FILE_DATE_FORMAT)
        return "ticknest-backup-$datePart.json"
    }

    fun encode(
        payload: ZamanBackupPayload,
        exportedAtWallMs: Long,
        appPackage: String = "com.studytimer.app",
        appVersionName: String = "0.1.0",
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ZamanBackupExportResult {
        val sortedSubjects = payload.subjects.sortedWith(
            compareBy<Subject> { it.name.lowercase(Locale.US) }.thenBy { it.id }
        )
        val sortedSessions = payload.sessions.sortedWith(
            compareByDescending<StudySession> { it.endedAtWallMs }.thenBy { it.id }
        )
        val subjectsById = sortedSubjects.associateBy { it.id }
        val sortedGoals = payload.goals.filter { subjectsById.containsKey(it.subjectId) }
            .sortedByDescending { it.createdAtWallMs }

        val validLastSubjectId = payload.lastSelectedSubjectId?.takeIf { subjectsById.containsKey(it) }
        val exportedIsoUtc = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(exportedAtWallMs))
        val b64 = Base64.getEncoder()

        val photoBytes = payload.media.clockPhotoBytes?.takeIf { it.isNotEmpty() && it.size <= MAX_CLOCK_PHOTO_BYTES }
        val soundAsset = payload.media.customSound?.takeIf {
            it.bytes.isNotEmpty() &&
                it.bytes.size <= MAX_CUSTOM_SOUND_BYTES &&
                it.extension.lowercase(Locale.US) in ALLOWED_SOUND_EXTENSIONS
        }

        val sb = StringBuilder(4096)
        sb.append("{\n")
        sb.append("  \"schemaVersion\": ").append(SCHEMA_VERSION).append(",\n")
        sb.append("  \"format\": ").append(jsonString(FORMAT_ID)).append(",\n")
        sb.append("  \"appPackage\": ").append(jsonString(appPackage)).append(",\n")
        sb.append("  \"appVersionName\": ").append(jsonString(appVersionName)).append(",\n")
        sb.append("  \"exportedAtWallMs\": ").append(exportedAtWallMs).append(",\n")
        sb.append("  \"exportedAtIsoUtc\": ").append(jsonString(exportedIsoUtc)).append(",\n")
        sb.append("  \"subjectCount\": ").append(sortedSubjects.size).append(",\n")
        sb.append("  \"sessionCount\": ").append(sortedSessions.size).append(",\n")
        sb.append("  \"goalCount\": ").append(sortedGoals.size).append(",\n")

        // subjects
        sb.append("  \"subjects\": [")
        if (sortedSubjects.isNotEmpty()) sb.append('\n')
        sortedSubjects.forEachIndexed { idx, s ->
            sb.append("    {\n")
            sb.append("      \"id\": ").append(jsonString(s.id)).append(",\n")
            sb.append("      \"name\": ").append(jsonString(s.name)).append(",\n")
            sb.append("      \"colorHex\": ").append(jsonString(formatColorHex(s.colorHex))).append(",\n")
            sb.append("      \"createdAtWallMs\": ").append(s.createdAtWallMs).append('\n')
            sb.append("    }")
            if (idx < sortedSubjects.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (sortedSubjects.isNotEmpty()) "  ],\n" else "],\n")

        // sessions
        sb.append("  \"sessions\": [")
        if (sortedSessions.isNotEmpty()) sb.append('\n')
        sortedSessions.forEachIndexed { idx, s ->
            val resolvedSubjectId = s.subjectId?.takeIf { subjectsById.containsKey(it) }
            val resolvedSubjectName = resolvedSubjectId?.let { subjectsById[it]?.name }
            sb.append("    {\n")
            sb.append("      \"id\": ").append(jsonString(s.id)).append(",\n")
            sb.append("      \"mode\": ").append(jsonString(s.mode.name)).append(",\n")
            sb.append("      \"completionStatus\": ").append(jsonString(s.completionStatus.name)).append(",\n")
            sb.append("      \"startedAtWallMs\": ").append(s.startedAtWallMs).append(",\n")
            sb.append("      \"endedAtWallMs\": ").append(s.endedAtWallMs).append(",\n")
            sb.append("      \"plannedDurationMs\": ").append(s.plannedDurationMs).append(",\n")
            sb.append("      \"durationMs\": ").append(s.durationMs).append(",\n")
            sb.append("      \"subjectId\": ").append(jsonNullableString(resolvedSubjectId)).append(",\n")
            sb.append("      \"subjectName\": ").append(jsonNullableString(resolvedSubjectName)).append(",\n")
            sb.append("      \"topic\": ").append(jsonNullableString(s.topic)).append(",\n")
            sb.append("      \"notes\": ").append(jsonNullableString(s.notes)).append(",\n")
            sb.append("      \"isManualEntry\": ").append(s.isManualEntry).append('\n')
            sb.append("    }")
            if (idx < sortedSessions.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (sortedSessions.isNotEmpty()) "  ],\n" else "],\n")

        // goals
        sb.append("  \"goals\": [")
        if (sortedGoals.isNotEmpty()) sb.append('\n')
        sortedGoals.forEachIndexed { idx, g ->
            sb.append("    {\n")
            sb.append("      \"id\": ").append(jsonString(g.id)).append(",\n")
            sb.append("      \"subjectId\": ").append(jsonString(g.subjectId)).append(",\n")
            sb.append("      \"targetDurationMinutes\": ").append(g.targetDurationMinutes).append(",\n")
            sb.append("      \"startDateIso\": ").append(jsonString(g.startDateIso)).append(",\n")
            sb.append("      \"createdAtWallMs\": ").append(g.createdAtWallMs).append(",\n")
            sb.append("      \"durationUnit\": ").append(jsonString(g.durationUnit.name)).append(",\n")
            sb.append("      \"durationValue\": ").append(g.durationValue).append(",\n")
            sb.append("      \"endAtWallMs\": ").append(g.endAtWallMs?.toString() ?: "null").append('\n')
            sb.append("    }")
            if (idx < sortedGoals.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (sortedGoals.isNotEmpty()) "  ],\n" else "],\n")

        // settings
        val base = payload.preferences.baseConfig
        sb.append("  \"settings\": {\n")
        sb.append("    \"baseConfig\": {\n")
        sb.append("      \"focusMinutes\": ").append(base.focusMinutes).append(",\n")
        sb.append("      \"shortBreakMinutes\": ").append(base.shortBreakMinutes).append(",\n")
        sb.append("      \"longBreakMinutes\": ").append(base.longBreakMinutes).append(",\n")
        sb.append("      \"longBreakInterval\": ").append(base.longBreakInterval).append(",\n")
        sb.append("      \"customCountdownMinutes\": ").append(base.customCountdownMinutes).append('\n')
        sb.append("    },\n")
        sb.append("    \"globalAutoStartBreak\": ").append(payload.preferences.globalAutoStartBreak?.toString() ?: "null").append(",\n")
        sb.append("    \"globalAutoStartNextFocus\": ").append(payload.preferences.globalAutoStartNextFocus?.toString() ?: "null").append(",\n")

        val pomoPresets = payload.preferences.pomodoroPresets
        sb.append("    \"pomodoroPresets\": [")
        if (pomoPresets.isNotEmpty()) sb.append('\n')
        pomoPresets.forEachIndexed { idx, p ->
            sb.append("      {\n")
            sb.append("        \"id\": ").append(jsonString(p.id)).append(",\n")
            sb.append("        \"name\": ").append(jsonString(p.name)).append(",\n")
            sb.append("        \"focusMinutes\": ").append(p.timing.focusMinutes).append(",\n")
            sb.append("        \"shortBreakMinutes\": ").append(p.timing.shortBreakMinutes).append(",\n")
            sb.append("        \"longBreakMinutes\": ").append(p.timing.longBreakMinutes).append(",\n")
            sb.append("        \"longBreakInterval\": ").append(p.timing.longBreakInterval).append('\n')
            sb.append("      }")
            if (idx < pomoPresets.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (pomoPresets.isNotEmpty()) "    ],\n" else "],\n")
        sb.append("    \"activePomodoroPresetId\": ").append(jsonNullableString(payload.preferences.activePomodoroPresetId)).append(",\n")

        val cdPresets = payload.preferences.countdownPresets
        sb.append("    \"countdownPresets\": [")
        if (cdPresets.isNotEmpty()) sb.append('\n')
        cdPresets.forEachIndexed { idx, p ->
            sb.append("      {\n")
            sb.append("        \"id\": ").append(jsonString(p.id)).append(",\n")
            sb.append("        \"name\": ").append(jsonString(p.name)).append(",\n")
            sb.append("        \"minutes\": ").append(p.minutes).append('\n')
            sb.append("      }")
            if (idx < cdPresets.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(if (cdPresets.isNotEmpty()) "    ],\n" else "],\n")
        sb.append("    \"activeCountdownPresetId\": ").append(jsonNullableString(payload.preferences.activeCountdownPresetId)).append(",\n")
        sb.append("    \"lastSelectedSubjectId\": ").append(jsonNullableString(validLastSubjectId)).append(",\n")
        sb.append("    \"dailyStudyTargetMinutes\": ").append(payload.dailyStudyTargetMinutes?.toString() ?: "null").append(",\n")
        sb.append("    \"statsPeriodMode\": ").append(jsonString(payload.statsPeriodMode.name)).append(",\n")

        val app = payload.appearance
        sb.append("    \"appearance\": {\n")
        sb.append("      \"themeMode\": ").append(jsonString(app.themeMode.name)).append(",\n")
        sb.append("      \"accentPalette\": ").append(jsonString(app.accentPalette.name)).append(",\n")
        sb.append("      \"keepScreenOnWhileRunning\": ").append(app.keepScreenOnWhileRunning).append(",\n")
        sb.append("      \"clockFontStyle\": ").append(jsonString(app.clockFontStyle.name)).append(",\n")
        sb.append("      \"clockBackgroundStyle\": ").append(jsonString(app.clockBackgroundStyle.name)).append(",\n")
        sb.append("      \"pipOnHomeFromFullScreenEnabled\": ").append(app.pipOnHomeFromFullScreenEnabled).append(",\n")
        sb.append("      \"startInFullScreenEnabled\": ").append(app.startInFullScreenEnabled).append(",\n")
        sb.append("      \"showStudyStreak\": ").append(app.showStudyStreak).append(",\n")
        sb.append("      \"animateClockBackground\": ").append(app.animateClockBackground).append(",\n")
        sb.append("      \"clockBackgroundFraming\": ").append(jsonString(app.clockBackgroundFraming.encode())).append(",\n")
        sb.append("      \"quickPauseEnabled\": ").append(app.quickPauseEnabled).append('\n')
        sb.append("    },\n")

        val alerts = payload.alerts
        sb.append("    \"alerts\": {\n")
        sb.append("      \"completionSound\": ").append(jsonString(alerts.completionSound.name)).append(",\n")
        sb.append("      \"breakStartSound\": ").append(jsonString(alerts.breakStartSound.name)).append(",\n")
        sb.append("      \"breakEndSound\": ").append(jsonString(alerts.breakEndSound.name)).append(",\n")
        sb.append("      \"vibrationEnabled\": ").append(alerts.vibrationEnabled).append('\n')
        sb.append("    }\n")
        sb.append("  },\n")

        // media
        sb.append("  \"media\": {\n")
        if (photoBytes != null) {
            sb.append("    \"clockBackgroundPhoto\": {\n")
            val imageType = if (ClockImage.isGif(photoBytes)) "image/gif" else "image/jpeg"
            sb.append("      \"mimeType\": ").append(jsonString(imageType)).append(",\n")
            sb.append("      \"byteSize\": ").append(photoBytes.size).append(",\n")
            sb.append("      \"base64Data\": ").append(jsonString(b64.encodeToString(photoBytes))).append('\n')
            sb.append("    },\n")
        } else {
            sb.append("    \"clockBackgroundPhoto\": null,\n")
        }
        if (soundAsset != null) {
            sb.append("    \"customAlertSound\": {\n")
            sb.append("      \"displayName\": ").append(jsonString(soundAsset.displayName)).append(",\n")
            sb.append("      \"extension\": ").append(jsonString(soundAsset.extension.lowercase(Locale.US))).append(",\n")
            sb.append("      \"byteSize\": ").append(soundAsset.bytes.size).append(",\n")
            sb.append("      \"base64Data\": ").append(jsonString(b64.encodeToString(soundAsset.bytes))).append('\n')
            sb.append("    }\n")
        } else {
            sb.append("    \"customAlertSound\": null\n")
        }
        sb.append("  }\n")
        sb.append("}\n")

        return ZamanBackupExportResult(
            schemaVersion = SCHEMA_VERSION,
            jsonContent = sb.toString(),
            suggestedFileName = defaultFileName(exportedAtWallMs, zoneId),
            subjectCount = sortedSubjects.size,
            sessionCount = sortedSessions.size,
            goalCount = sortedGoals.size,
            pomodoroPresetCount = pomoPresets.size,
            countdownPresetCount = cdPresets.size,
            includesClockPhoto = photoBytes != null,
            includesCustomSound = soundAsset != null,
        )
    }

    fun parseAndValidate(rawJson: String): BackupParseResult {
        if (rawJson.isBlank()) {
            return BackupParseResult.Invalid(localized("Backup file is empty.", "备份文件为空。"))
        }
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            return BackupParseResult.Invalid(localized("Backup file exceeds the 20 MB safety limit.", "备份文件不能超过 20 MB。"))
        }

        val rootVal = try {
            StrictJsonParser(rawJson).parse()
        } catch (e: JsonParseException) {
            return BackupParseResult.Invalid(localized("Backup file is not valid JSON: ${e.message}", "备份的 JSON 格式有误。${e.message}"))
        }
        val root = rootVal as? JsonValue.Obj
            ?: return BackupParseResult.Invalid(localized("Backup file must be a JSON object.", "备份文件必须是 JSON 对象。"))

        val schemaVersion = root.reqInt("schemaVersion")
            ?: return BackupParseResult.Invalid(localized("Missing or invalid schemaVersion.", "备份版本号缺失或无效。"))
        if (schemaVersion !in 1..SCHEMA_VERSION) {
            return BackupParseResult.Invalid(localized("Unsupported backup schemaVersion $schemaVersion (supported: 1–$SCHEMA_VERSION).", "不支持备份版本 ${schemaVersion}，支持的版本为 1 至 ${SCHEMA_VERSION}。"))
        }

        val exportedAtWallMs = root.optLong("exportedAtWallMs")
        if (exportedAtWallMs != null && exportedAtWallMs < 0L) {
            return BackupParseResult.Invalid(localized("Invalid exportedAtWallMs timestamp.", "备份导出时间无效。"))
        }

        // 1. Validate subjects
        val subjectsArr = root.reqArr("subjects")
            ?: return BackupParseResult.Invalid(localized("Missing or invalid 'subjects' array.", "科目列表缺失或无效。"))
        if (subjectsArr.size > MAX_SUBJECTS) {
            return BackupParseResult.Invalid(localized("Backup contains more than $MAX_SUBJECTS subjects.", "备份中的科目超过 ${MAX_SUBJECTS} 个。"))
        }
        val subjects = mutableListOf<Subject>()
        val subjectIds = HashSet<String>()
        val subjectNamesLower = HashSet<String>()
        for ((idx, item) in subjectsArr.withIndex()) {
            val obj = item as? JsonValue.Obj
                ?: return BackupParseResult.Invalid(localized("Subject #$idx is not an object.", "第 ${idx} 项科目格式有误。"))
            val id = obj.reqNonBlankString("id")
                ?: return BackupParseResult.Invalid(localized("Subject #$idx has missing or blank id.", "第 ${idx} 项科目缺少编号。"))
            if (!subjectIds.add(id)) {
                return BackupParseResult.Invalid(localized("Duplicate subject id '$id'.", "科目编号「${id}」重复。"))
            }
            val name = obj.reqNonBlankString("name")?.trim()
                ?: return BackupParseResult.Invalid(localized("Subject '$id' has missing or blank name.", "科目「${id}」缺少名称。"))
            if (name.length > StudyDataValidator.MAX_SUBJECT_NAME_LENGTH) {
                return BackupParseResult.Invalid(localized("Subject '$name' exceeds max name length.", "科目「${name}」名称过长。"))
            }
            if (!subjectNamesLower.add(name.lowercase(Locale.US))) {
                return BackupParseResult.Invalid(localized("Duplicate subject name '$name'.", "科目名称「${name}」重复。"))
            }
            val colorRaw = obj.reqNonBlankString("colorHex")
                ?: return BackupParseResult.Invalid(localized("Subject '$name' has missing colorHex.", "科目「${name}」缺少颜色。"))
            val colorHex = parseColorHex(colorRaw)
                ?: return BackupParseResult.Invalid(localized("Subject '$name' has invalid colorHex '$colorRaw'.", "科目「${name}」的颜色值「${colorRaw}」无效。"))
            val createdAt = obj.reqLong("createdAtWallMs")
                ?: return BackupParseResult.Invalid(localized("Subject '$name' has invalid createdAtWallMs.", "科目「${name}」的创建时间无效。"))
            if (createdAt < 0L) {
                return BackupParseResult.Invalid(localized("Subject '$name' has negative createdAtWallMs.", "科目「${name}」的创建时间不能为负数。"))
            }
            subjects += Subject(id = id, name = name, colorHex = colorHex, createdAtWallMs = createdAt)
        }

        // 2. Validate sessions (exact ms timestamps, stable IDs, valid subject references)
        val sessionsArr = root.reqArr("sessions")
            ?: return BackupParseResult.Invalid(localized("Missing or invalid 'sessions' array.", "学习记录列表缺失或无效。"))
        if (sessionsArr.size > MAX_SESSIONS) {
            return BackupParseResult.Invalid(localized("Backup contains more than $MAX_SESSIONS sessions.", "备份中的学习记录超过 ${MAX_SESSIONS} 条。"))
        }
        val sessions = mutableListOf<StudySession>()
        val sessionIds = HashSet<String>()
        for ((idx, item) in sessionsArr.withIndex()) {
            val obj = item as? JsonValue.Obj
                ?: return BackupParseResult.Invalid(localized("Session #$idx is not an object.", "第 ${idx} 条学习记录格式有误。"))
            val id = obj.reqNonBlankString("id")
                ?: return BackupParseResult.Invalid(localized("Session #$idx has missing or blank id.", "第 ${idx} 条学习记录缺少编号。"))
            if (!sessionIds.add(id)) {
                return BackupParseResult.Invalid(localized("Duplicate session id '$id'.", "学习记录编号「${id}」重复。"))
            }
            val modeRaw = obj.reqNonBlankString("mode")
                ?: return BackupParseResult.Invalid(localized("Session '$id' missing mode.", "记录「${id}」缺少计时模式。"))
            val mode = runCatching { TimerMode.valueOf(modeRaw) }.getOrNull()
                ?: return BackupParseResult.Invalid(localized("Session '$id' has unknown mode '$modeRaw'.", "记录「${id}」的计时模式「${modeRaw}」无法识别。"))
            val statusRaw = obj.reqNonBlankString("completionStatus")
                ?: return BackupParseResult.Invalid(localized("Session '$id' missing completionStatus.", "记录「${id}」缺少完成状态。"))
            val status = runCatching { CompletionStatus.valueOf(statusRaw) }.getOrNull()
                ?: return BackupParseResult.Invalid(localized("Session '$id' has unknown completionStatus '$statusRaw'.", "记录「${id}」的完成状态「${statusRaw}」无法识别。"))
            val startedAt = obj.reqLong("startedAtWallMs")
                ?: return BackupParseResult.Invalid(localized("Session '$id' invalid startedAtWallMs.", "记录「${id}」的开始时间无效。"))
            val endedAt = obj.reqLong("endedAtWallMs")
                ?: return BackupParseResult.Invalid(localized("Session '$id' invalid endedAtWallMs.", "记录「${id}」的结束时间无效。"))
            if (startedAt < 0L || endedAt < startedAt) {
                return BackupParseResult.Invalid(localized("Session '$id' has invalid start/end timestamps.", "记录「${id}」的起止时间有误。"))
            }
            val plannedMs = obj.reqLong("plannedDurationMs")
                ?: return BackupParseResult.Invalid(localized("Session '$id' invalid plannedDurationMs.", "记录「${id}」的计划时长无效。"))
            val durationMs = obj.reqLong("durationMs")
                ?: return BackupParseResult.Invalid(localized("Session '$id' invalid durationMs.", "记录「${id}」的时长无效。"))
            if (plannedMs < 0L || durationMs < 0L) {
                return BackupParseResult.Invalid(localized("Session '$id' has negative duration.", "记录「${id}」的时长不能为负数。"))
            }
            val subjectId = obj.optNullableString("subjectId")?.takeIf { it.isNotBlank() }
            if (subjectId != null && subjectId !in subjectIds) {
                return BackupParseResult.Invalid(localized("Session '$id' references unknown subjectId '$subjectId'.", "记录「${id}」关联的科目「${subjectId}」不存在。"))
            }
            val topic = obj.optNullableString("topic")?.trim()?.takeIf { it.isNotEmpty() }
            val notes = obj.optNullableString("notes")?.trim()?.takeIf { it.isNotEmpty() }
            val isManual = obj.reqBool("isManualEntry")
                ?: return BackupParseResult.Invalid(localized("Session '$id' invalid isManualEntry.", "记录「${id}」的手动补录标记无效。"))

            sessions += StudySession(
                id = id,
                mode = mode,
                completionStatus = status,
                startedAtWallMs = startedAt,
                endedAtWallMs = endedAt,
                plannedDurationMs = plannedMs,
                durationMs = durationMs,
                subjectId = subjectId,
                topic = topic,
                notes = notes,
                isManualEntry = isManual,
            )
        }

        // 3. Validate goals (optional in v1, present in v2)
        val goals = mutableListOf<SubjectStudyGoal>()
        val goalsRaw = root.fields["goals"]
        if (goalsRaw != null && goalsRaw !is JsonValue.Null) {
            val goalsArr = (goalsRaw as? JsonValue.Arr)?.items
                ?: return BackupParseResult.Invalid(localized("'goals' must be an array.", "学习目标必须是列表。"))
            if (goalsArr.size > MAX_GOALS) {
                return BackupParseResult.Invalid(localized("Backup contains more than $MAX_GOALS study goals.", "备份中的学习目标超过 ${MAX_GOALS} 个。"))
            }
            val goalIds = HashSet<String>()
            for ((idx, item) in goalsArr.withIndex()) {
                val obj = item as? JsonValue.Obj
                    ?: return BackupParseResult.Invalid(localized("Goal #$idx is not an object.", "第 ${idx} 项学习目标格式有误。"))
                val id = obj.reqNonBlankString("id")
                    ?: return BackupParseResult.Invalid(localized("Goal #$idx missing id.", "第 ${idx} 项学习目标缺少编号。"))
                if (!goalIds.add(id)) {
                    return BackupParseResult.Invalid(localized("Duplicate goal id '$id'.", "学习目标编号「${id}」重复。"))
                }
                val subjectId = obj.reqNonBlankString("subjectId")
                    ?: return BackupParseResult.Invalid(localized("Goal '$id' missing subjectId.", "目标「${id}」缺少科目编号。"))
                if (subjectId !in subjectIds) {
                    return BackupParseResult.Invalid(localized("Goal '$id' references unknown subjectId '$subjectId'.", "目标「${id}」关联的科目「${subjectId}」不存在。"))
                }
                val targetMin = obj.reqInt("targetDurationMinutes")
                    ?: return BackupParseResult.Invalid(localized("Goal '$id' invalid targetDurationMinutes.", "目标「${id}」的学习时长无效。"))
                if (targetMin !in SubjectStudyGoalValidator.MIN_TARGET_MINUTES..SubjectStudyGoalValidator.MAX_ABSOLUTE_TARGET_MINUTES) {
                    return BackupParseResult.Invalid(localized("Goal '$id' targetDurationMinutes out of bounds.", "目标「${id}」的学习时长超出范围。"))
                }
                val startIso = obj.reqNonBlankString("startDateIso")
                    ?: return BackupParseResult.Invalid(localized("Goal '$id' missing startDateIso.", "目标「${id}」缺少开始日期。"))
                if (runCatching { LocalDate.parse(startIso) }.isFailure) {
                    return BackupParseResult.Invalid(localized("Goal '$id' invalid startDateIso '$startIso'.", "目标「${id}」的开始日期「${startIso}」无效。"))
                }
                val createdAt = obj.reqLong("createdAtWallMs")
                    ?: return BackupParseResult.Invalid(localized("Goal '$id' invalid createdAtWallMs.", "目标「${id}」的创建时间无效。"))
                if (createdAt < 0L) {
                    return BackupParseResult.Invalid(localized("Goal '$id' negative createdAtWallMs.", "目标「${id}」的创建时间不能为负数。"))
                }
                val unitRaw = obj.optNullableString("durationUnit") ?: GoalDurationUnit.DAYS.name
                val unit = GoalDurationUnit.fromStored(unitRaw)
                    ?: return BackupParseResult.Invalid(localized("Goal '$id' invalid durationUnit '$unitRaw'.", "目标「${id}」的周期单位「${unitRaw}」无效。"))
                val durVal = obj.optInt("durationValue") ?: 7
                val validDur = when (unit) {
                    GoalDurationUnit.DAYS -> durVal in SubjectStudyGoalValidator.MIN_CUSTOM_DAYS..SubjectStudyGoalValidator.MAX_CUSTOM_DAYS
                    GoalDurationUnit.MONTHS -> durVal in 1..12
                }
                if (!validDur) {
                    return BackupParseResult.Invalid(localized("Goal '$id' invalid durationValue $durVal for $unit.", "目标「${id}」的周期值 ${durVal} 无效（单位 ${unit}）。"))
                }
                val endAt = obj.optLong("endAtWallMs")
                if (endAt != null && endAt <= createdAt) {
                    return BackupParseResult.Invalid(localized("Goal '$id' endAtWallMs must be after createdAtWallMs.", "目标「${id}」的结束时间必须晚于创建时间。"))
                }
                goals += SubjectStudyGoal(
                    id = id,
                    subjectId = subjectId,
                    targetDurationMinutes = targetMin,
                    startDateIso = startIso,
                    createdAtWallMs = createdAt,
                    durationUnit = unit,
                    durationValue = durVal,
                    endAtWallMs = endAt,
                )
            }
        }

        // 4. Validate media BEFORE resolving settings so missing media triggers safe fallback
        val media = when (val mediaRes = parseMedia(root.fields["media"])) {
            is MediaParseResult.Ok -> mediaRes.media
            is MediaParseResult.Err -> return BackupParseResult.Invalid(mediaRes.message)
        }

        // 5. Validate settings (optional in v1, expected in v2)
        val settingsRaw = root.fields["settings"]
        val settings: PortableBackupSettings? = if (settingsRaw == null || settingsRaw is JsonValue.Null) {
            null
        } else {
            val sObj = settingsRaw as? JsonValue.Obj
                ?: return BackupParseResult.Invalid(localized("'settings' must be an object.", "备份中的设置格式有误。"))
            when (val res = parseSettings(sObj, subjectIds, media)) {
                is SettingsParseResult.Ok -> res.settings
                is SettingsParseResult.Err -> return BackupParseResult.Invalid(res.message)
            }
        }

        return BackupParseResult.Valid(
            ValidatedZamanBackup(
                schemaVersion = schemaVersion,
                exportedAtWallMs = exportedAtWallMs,
                subjects = subjects,
                sessions = sessions,
                goals = goals,
                settings = settings,
                media = media,
            )
        )
    }

    private sealed interface MediaParseResult {
        data class Ok(val media: PortableBackupMedia) : MediaParseResult
        data class Err(val message: String) : MediaParseResult
    }

    private fun parseMedia(raw: JsonValue?): MediaParseResult {
        if (raw == null || raw is JsonValue.Null) return MediaParseResult.Ok(PortableBackupMedia())
        val obj = raw as? JsonValue.Obj ?: return MediaParseResult.Err(localized("'media' must be an object.", "备份中的媒体信息格式有误。"))
        val decoder = Base64.getDecoder()

        val photoVal = obj.fields["clockBackgroundPhoto"]
        val photoBytes: ByteArray? = if (photoVal == null || photoVal is JsonValue.Null) {
            null
        } else {
            val pObj = photoVal as? JsonValue.Obj
                ?: return MediaParseResult.Err(localized("'clockBackgroundPhoto' must be an object.", "时钟背景格式有误。"))
            val b64Str = pObj.reqNonBlankString("base64Data")
                ?: return MediaParseResult.Err(localized("'clockBackgroundPhoto' missing base64Data.", "时钟背景缺少图片数据。"))
            val decoded = try {
                decoder.decode(b64Str)
            } catch (_: IllegalArgumentException) {
                return MediaParseResult.Err(localized("'clockBackgroundPhoto' contains invalid base64 data.", "时钟背景数据无效。"))
            }
            if (decoded.isEmpty() || decoded.size > MAX_CLOCK_PHOTO_BYTES) {
                return MediaParseResult.Err(localized("'clockBackgroundPhoto' size is out of bounds (max 4 MB).", "时钟背景大小超出范围（上限 4 MB）。"))
            }
            decoded
        }

        val soundVal = obj.fields["customAlertSound"]
        val customSound: PortableCustomSound? = if (soundVal == null || soundVal is JsonValue.Null) {
            null
        } else {
            val aObj = soundVal as? JsonValue.Obj
                ?: return MediaParseResult.Err(localized("'customAlertSound' must be an object.", "自定义提示音格式有误。"))
            val displayName = aObj.reqNonBlankString("displayName")?.trim()?.take(48)
                ?: return MediaParseResult.Err(localized("'customAlertSound' missing displayName.", "自定义提示音缺少名称。"))
            val ext = aObj.reqNonBlankString("extension")?.trim()?.lowercase(Locale.US)
                ?: return MediaParseResult.Err(localized("'customAlertSound' missing extension.", "自定义提示音缺少扩展名。"))
            if (ext !in ALLOWED_SOUND_EXTENSIONS) {
                return MediaParseResult.Err(localized("'customAlertSound' extension '$ext' is not supported.", "不支持「${ext}」格式的自定义提示音。"))
            }
            val b64Str = aObj.reqNonBlankString("base64Data")
                ?: return MediaParseResult.Err(localized("'customAlertSound' missing base64Data.", "自定义提示音缺少音频数据。"))
            val decoded = try {
                decoder.decode(b64Str)
            } catch (_: IllegalArgumentException) {
                return MediaParseResult.Err(localized("'customAlertSound' contains invalid base64 data.", "自定义提示音数据无效。"))
            }
            if (decoded.isEmpty() || decoded.size > MAX_CUSTOM_SOUND_BYTES) {
                return MediaParseResult.Err(localized("'customAlertSound' size is out of bounds (max 10 MB).", "自定义提示音大小超出范围（上限 10 MB）。"))
            }
            PortableCustomSound(displayName = displayName, extension = ext, bytes = decoded)
        }

        return MediaParseResult.Ok(
            PortableBackupMedia(clockPhotoBytes = photoBytes, customSound = customSound)
        )
    }

    private sealed interface SettingsParseResult {
        data class Ok(val settings: PortableBackupSettings) : SettingsParseResult
        data class Err(val message: String) : SettingsParseResult
    }

    private fun parseSettings(
        sObj: JsonValue.Obj,
        subjectIds: Set<String>,
        media: PortableBackupMedia,
    ): SettingsParseResult {
        val baseObj = sObj.fields["baseConfig"] as? JsonValue.Obj
            ?: return SettingsParseResult.Err(localized("'settings.baseConfig' missing or invalid.", "基础计时设置缺失或无效。"))
        val focus = baseObj.reqInt("focusMinutes")
            ?.takeIf { it in TimerPresetValidator.MIN_FOCUS_MINUTES..TimerPresetValidator.MAX_FOCUS_MINUTES }
            ?: return SettingsParseResult.Err(localized("Invalid baseConfig.focusMinutes.", "默认专注时长无效。"))
        val shortBreak = baseObj.reqInt("shortBreakMinutes")
            ?.takeIf { it in TimerPresetValidator.MIN_SHORT_BREAK_MINUTES..TimerPresetValidator.MAX_SHORT_BREAK_MINUTES }
            ?: return SettingsParseResult.Err(localized("Invalid baseConfig.shortBreakMinutes.", "默认短休息时长无效。"))
        val longBreak = baseObj.reqInt("longBreakMinutes")
            ?.takeIf { it in TimerPresetValidator.MIN_LONG_BREAK_MINUTES..TimerPresetValidator.MAX_LONG_BREAK_MINUTES }
            ?: return SettingsParseResult.Err(localized("Invalid baseConfig.longBreakMinutes.", "默认长休息时长无效。"))
        val interval = baseObj.reqInt("longBreakInterval")
            ?.takeIf { it in TimerPresetValidator.MIN_LONG_BREAK_INTERVAL..TimerPresetValidator.MAX_LONG_BREAK_INTERVAL }
            ?: return SettingsParseResult.Err(localized("Invalid baseConfig.longBreakInterval.", "默认长休息间隔无效。"))
        val countdown = baseObj.reqInt("customCountdownMinutes")
            ?.takeIf { it in TimerPresetValidator.MIN_COUNTDOWN_MINUTES..TimerPresetValidator.MAX_COUNTDOWN_MINUTES }
            ?: return SettingsParseResult.Err(localized("Invalid baseConfig.customCountdownMinutes.", "默认倒计时时长无效。"))

        val globalAutoBreak = sObj.optBool("globalAutoStartBreak")
        val globalAutoNext = sObj.optBool("globalAutoStartNextFocus")
        val baseConfig = TimerConfig(
            focusMinutes = focus,
            shortBreakMinutes = shortBreak,
            longBreakMinutes = longBreak,
            longBreakInterval = interval,
            customCountdownMinutes = countdown,
            autoStartBreak = globalAutoBreak ?: false,
            autoStartNextFocus = globalAutoNext ?: false,
        )

        // Pomodoro presets
        val pomoArr = sObj.reqArr("pomodoroPresets")
            ?: return SettingsParseResult.Err(localized("Missing 'settings.pomodoroPresets'.", "缺少番茄钟预设。"))
        if (pomoArr.size > MAX_PRESETS_PER_MODE) {
            return SettingsParseResult.Err(localized("Too many Pomodoro presets (max $MAX_PRESETS_PER_MODE).", "番茄钟预设不能超过 ${MAX_PRESETS_PER_MODE} 个。"))
        }
        val pomoPresets = mutableListOf<PomodoroPreset>()
        val pomoIds = HashSet<String>()
        val pomoNames = HashSet<String>()
        for ((idx, item) in pomoArr.withIndex()) {
            val pObj = item as? JsonValue.Obj
                ?: return SettingsParseResult.Err(localized("Pomodoro preset #$idx is not an object.", "第 ${idx} 项番茄钟预设格式有误。"))
            val id = pObj.reqNonBlankString("id") ?: return SettingsParseResult.Err(localized("Pomodoro preset #$idx missing id.", "第 ${idx} 项番茄钟预设缺少编号。"))
            if (!pomoIds.add(id)) return SettingsParseResult.Err(localized("Duplicate Pomodoro preset id '$id'.", "番茄钟预设编号「${id}」重复。"))
            val name = pObj.reqNonBlankString("name")?.trim()
                ?: return SettingsParseResult.Err(localized("Pomodoro preset '$id' missing name.", "番茄钟预设「${id}」缺少名称。"))
            if (name.length > TimerPresetValidator.MAX_PRESET_NAME_LENGTH ||
                name.equals(TimerPresetValidator.RESERVED_DEFAULT_NAME, ignoreCase = true) ||
                !pomoNames.add(name.lowercase(Locale.US))
            ) {
                return SettingsParseResult.Err(localized("Invalid or duplicate Pomodoro preset name '$name'.", "番茄钟预设名称「${name}」无效或重复。"))
            }
            val pFocus = pObj.reqInt("focusMinutes")
                ?.takeIf { it in TimerPresetValidator.MIN_FOCUS_MINUTES..TimerPresetValidator.MAX_FOCUS_MINUTES }
                ?: return SettingsParseResult.Err(localized("Pomodoro preset '$name' invalid focusMinutes.", "预设「${name}」的专注时长无效。"))
            val pShort = pObj.reqInt("shortBreakMinutes")
                ?.takeIf { it in TimerPresetValidator.MIN_SHORT_BREAK_MINUTES..TimerPresetValidator.MAX_SHORT_BREAK_MINUTES }
                ?: return SettingsParseResult.Err(localized("Pomodoro preset '$name' invalid shortBreakMinutes.", "预设「${name}」的短休息时长无效。"))
            val pLong = pObj.reqInt("longBreakMinutes")
                ?.takeIf { it in TimerPresetValidator.MIN_LONG_BREAK_MINUTES..TimerPresetValidator.MAX_LONG_BREAK_MINUTES }
                ?: return SettingsParseResult.Err(localized("Pomodoro preset '$name' invalid longBreakMinutes.", "预设「${name}」的长休息时长无效。"))
            val pInt = pObj.reqInt("longBreakInterval")
                ?.takeIf { it in TimerPresetValidator.MIN_LONG_BREAK_INTERVAL..TimerPresetValidator.MAX_LONG_BREAK_INTERVAL }
                ?: return SettingsParseResult.Err(localized("Pomodoro preset '$name' invalid longBreakInterval.", "预设「${name}」的长休息间隔无效。"))
            pomoPresets += PomodoroPreset(id, name, PomodoroTiming(pFocus, pShort, pLong, pInt))
        }
        val activePomoId = sObj.optNullableString("activePomodoroPresetId")?.takeIf { it.isNotBlank() }
        if (activePomoId != null && activePomoId !in pomoIds) {
            return SettingsParseResult.Err(localized("activePomodoroPresetId '$activePomoId' does not exist in pomodoroPresets.", "当前选择的番茄钟预设「${activePomoId}」不存在。"))
        }

        // Countdown presets
        val cdArr = sObj.reqArr("countdownPresets")
            ?: return SettingsParseResult.Err(localized("Missing 'settings.countdownPresets'.", "缺少倒计时预设。"))
        if (cdArr.size > MAX_PRESETS_PER_MODE) {
            return SettingsParseResult.Err(localized("Too many Countdown presets (max $MAX_PRESETS_PER_MODE).", "倒计时预设不能超过 ${MAX_PRESETS_PER_MODE} 个。"))
        }
        val cdPresets = mutableListOf<CountdownPreset>()
        val cdIds = HashSet<String>()
        val cdNames = HashSet<String>()
        for ((idx, item) in cdArr.withIndex()) {
            val cObj = item as? JsonValue.Obj
                ?: return SettingsParseResult.Err(localized("Countdown preset #$idx is not an object.", "第 ${idx} 项倒计时预设格式有误。"))
            val id = cObj.reqNonBlankString("id") ?: return SettingsParseResult.Err(localized("Countdown preset #$idx missing id.", "第 ${idx} 项倒计时预设缺少编号。"))
            if (!cdIds.add(id)) return SettingsParseResult.Err(localized("Duplicate Countdown preset id '$id'.", "倒计时预设编号「${id}」重复。"))
            val name = cObj.reqNonBlankString("name")?.trim()
                ?: return SettingsParseResult.Err(localized("Countdown preset '$id' missing name.", "倒计时预设「${id}」缺少名称。"))
            if (name.length > TimerPresetValidator.MAX_PRESET_NAME_LENGTH ||
                name.equals(TimerPresetValidator.RESERVED_DEFAULT_NAME, ignoreCase = true) ||
                !cdNames.add(name.lowercase(Locale.US))
            ) {
                return SettingsParseResult.Err(localized("Invalid or duplicate Countdown preset name '$name'.", "倒计时预设名称「${name}」无效或重复。"))
            }
            val mins = cObj.reqInt("minutes")
                ?.takeIf { it in TimerPresetValidator.MIN_COUNTDOWN_MINUTES..TimerPresetValidator.MAX_COUNTDOWN_MINUTES }
                ?: return SettingsParseResult.Err(localized("Countdown preset '$name' invalid minutes.", "预设「${name}」的倒计时时长无效。"))
            cdPresets += CountdownPreset(id, name, mins)
        }
        val activeCdId = sObj.optNullableString("activeCountdownPresetId")?.takeIf { it.isNotBlank() }
        if (activeCdId != null && activeCdId !in cdIds) {
            return SettingsParseResult.Err(localized("activeCountdownPresetId '$activeCdId' does not exist in countdownPresets.", "当前选择的倒计时预设「${activeCdId}」不存在。"))
        }

        val lastSubjectId = sObj.optNullableString("lastSelectedSubjectId")?.takeIf { it.isNotBlank() }
        if (lastSubjectId != null && lastSubjectId !in subjectIds) {
            return SettingsParseResult.Err(localized("lastSelectedSubjectId '$lastSubjectId' does not exist in subjects.", "上次选择的科目「${lastSubjectId}」不存在。"))
        }
        val dailyTargetRaw = sObj.fields["dailyStudyTargetMinutes"]
        val dailyTargetMinutes: Int? = if (dailyTargetRaw == null || dailyTargetRaw is JsonValue.Null) {
            null
        } else {
            val mins = sObj.optInt("dailyStudyTargetMinutes")
                ?: return SettingsParseResult.Err(localized("Invalid settings.dailyStudyTargetMinutes.", "每日目标时长无效。"))
            if (mins !in DailyStudyTargetCalculator.MIN_TARGET_MINUTES..DailyStudyTargetCalculator.MAX_TARGET_MINUTES) {
                return SettingsParseResult.Err(localized("settings.dailyStudyTargetMinutes out of bounds.", "每日目标时长超出范围。"))
            }
            mins
        }
        val statsPeriodModeRaw = sObj.fields["statsPeriodMode"]
        val statsPeriodMode: StatsPeriodMode = when (statsPeriodModeRaw) {
            null, is JsonValue.Null -> StatsPeriodMode.CALENDAR
            is JsonValue.Str -> StatsPeriodMode.fromStored(statsPeriodModeRaw.value, fallback = StatsPeriodMode.CALENDAR)
            else -> return SettingsParseResult.Err(localized("Invalid settings.statsPeriodMode.", "统计周期设置无效。"))
        }

        // Appearance (safe fallback if CUSTOM_PHOTO is selected without embedded photo bytes)
        val appObj = sObj.fields["appearance"] as? JsonValue.Obj
            ?: return SettingsParseResult.Err(localized("'settings.appearance' missing or invalid.", "外观设置缺失或无效。"))
        val themeMode = ThemeMode.fromStored(appObj.optNullableString("themeMode"))
        val accentPalette = AccentPalette.fromStored(appObj.optNullableString("accentPalette"))
        val keepScreenOn = appObj.optBool("keepScreenOnWhileRunning") ?: false
        val clockFont = ClockFontStyle.fromStored(appObj.optNullableString("clockFontStyle"))
        val rawBg = ClockBackgroundStyle.fromStored(appObj.optNullableString("clockBackgroundStyle"))
        val hasPhoto = media.clockPhotoBytes != null
        val safeBg = if (rawBg == ClockBackgroundStyle.CUSTOM_PHOTO && !hasPhoto) {
            ClockBackgroundStyle.WARM_INK
        } else {
            rawBg
        }
        val pipEnabled = appObj.optBool("pipOnHomeFromFullScreenEnabled") ?: true
        val startFullScreen = appObj.optBool("startInFullScreenEnabled") ?: false
        val appearance = AppearanceSettings(
            themeMode = themeMode,
            accentPalette = accentPalette,
            keepScreenOnWhileRunning = keepScreenOn,
            clockFontStyle = clockFont,
            clockBackgroundStyle = safeBg,
            clockBackgroundFraming = ClockBackgroundFraming.decode(appObj.optNullableString("clockBackgroundFraming")),
            hasCustomClockBackground = hasPhoto,
            pipOnHomeFromFullScreenEnabled = pipEnabled,
            startInFullScreenEnabled = startFullScreen,
            quickPauseEnabled = appObj.optBool("quickPauseEnabled") ?: false,
            showStudyStreak = appObj.optBool("showStudyStreak") ?: false,
            animateClockBackground = appObj.optBool("animateClockBackground") ?: true,
        )

        // Alerts (safe fallback if CUSTOM is selected without embedded sound bytes)
        val alertObj = sObj.fields["alerts"] as? JsonValue.Obj
            ?: return SettingsParseResult.Err(localized("'settings.alerts' missing or invalid.", "提醒设置缺失或无效。"))
        val rawSound = CompletionSound.fromStored(alertObj.optNullableString("completionSound"))
        val hasSound = media.customSound != null
        val safeSound = if (rawSound == CompletionSound.CUSTOM && !hasSound) {
            CompletionSound.SYSTEM_DEFAULT
        } else {
            rawSound
        }
        val vibration = alertObj.optBool("vibrationEnabled") ?: true
        val alerts = AlertSettings(
            completionSound = safeSound,
            vibrationEnabled = vibration,
            breakStartSound = BreakSound.fromStored(alertObj.optNullableString("breakStartSound"), BreakSound.SILENT),
            breakEndSound = BreakSound.fromStored(alertObj.optNullableString("breakEndSound"), BreakSound.DEFAULT),
            customSoundDisplayName = media.customSound?.displayName,
        )

        return SettingsParseResult.Ok(
            PortableBackupSettings(
                baseConfig = baseConfig,
                globalAutoStartBreak = globalAutoBreak,
                globalAutoStartNextFocus = globalAutoNext,
                pomodoroPresets = pomoPresets,
                activePomodoroPresetId = activePomoId,
                countdownPresets = cdPresets,
                activeCountdownPresetId = activeCdId,
                lastSelectedSubjectId = lastSubjectId,
                dailyStudyTargetMinutes = dailyTargetMinutes,
                statsPeriodMode = statsPeriodMode,
                appearance = appearance,
                alerts = alerts,
            )
        )
    }

    private fun parseColorHex(raw: String): Long? {
        val cleaned = raw.trim().removePrefix("#")
        if (cleaned.length != 8 && cleaned.length != 6) return null
        val parsed = cleaned.toLongOrNull(16) ?: return null
        return if (cleaned.length == 6) (0xFF000000L or parsed) else parsed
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
                else -> if (ch.code < 0x20) append(String.format(Locale.US, "\\u%04x", ch.code)) else append(ch)
            }
        }
        append('"')
    }

    // --- Minimal strict bounded recursive-descent JSON parser (exact Long integers, zero dependencies) ---

    private sealed interface JsonValue {
        data class Obj(val fields: Map<String, JsonValue>) : JsonValue
        data class Arr(val items: List<JsonValue>) : JsonValue
        data class Str(val value: String) : JsonValue
        data class Num(val raw: String) : JsonValue
        data class Bool(val value: Boolean) : JsonValue
        data object Null : JsonValue
    }

    private fun JsonValue.Obj.reqNonBlankString(key: String): String? =
        (fields[key] as? JsonValue.Str)?.value?.takeIf { it.isNotBlank() }

    private fun JsonValue.Obj.optNullableString(key: String): String? = when (val v = fields[key]) {
        null, JsonValue.Null -> null
        is JsonValue.Str -> v.value
        else -> null
    }

    private fun JsonValue.Obj.reqLong(key: String): Long? =
        (fields[key] as? JsonValue.Num)?.raw?.toLongOrNull()

    private fun JsonValue.Obj.optLong(key: String): Long? = when (val v = fields[key]) {
        null, JsonValue.Null -> null
        is JsonValue.Num -> v.raw.toLongOrNull()
        else -> null
    }

    private fun JsonValue.Obj.reqInt(key: String): Int? =
        (fields[key] as? JsonValue.Num)?.raw?.toIntOrNull()

    private fun JsonValue.Obj.optInt(key: String): Int? = when (val v = fields[key]) {
        null, JsonValue.Null -> null
        is JsonValue.Num -> v.raw.toIntOrNull()
        else -> null
    }

    private fun JsonValue.Obj.reqBool(key: String): Boolean? =
        (fields[key] as? JsonValue.Bool)?.value

    private fun JsonValue.Obj.optBool(key: String): Boolean? = when (val v = fields[key]) {
        null, JsonValue.Null -> null
        is JsonValue.Bool -> v.value
        else -> null
    }

    private fun JsonValue.Obj.reqArr(key: String): List<JsonValue>? =
        (fields[key] as? JsonValue.Arr)?.items

    private class JsonParseException(message: String) : Exception(message)

    private class StrictJsonParser(private val src: String) {
        private var pos = 0

        fun parse(): JsonValue {
            skipWhitespace()
            val value = parseValue(0)
            skipWhitespace()
            if (pos != src.length) throw JsonParseException(localized("Unexpected trailing characters at offset $pos.", "第 ${pos} 位有多余字符。"))
            return value
        }

        private fun parseValue(depth: Int): JsonValue {
            if (depth > MAX_JSON_DEPTH) throw JsonParseException(localized("JSON nesting exceeds limit.", "JSON 嵌套层级过多。"))
            skipWhitespace()
            if (pos >= src.length) throw JsonParseException(localized("Unexpected end of input.", "内容意外结束。"))
            return when (src[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true", JsonValue.Bool(true))
                'f' -> parseLiteral("false", JsonValue.Bool(false))
                'n' -> parseLiteral("null", JsonValue.Null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw JsonParseException(localized("Unexpected character '${src[pos]}' at offset $pos.", "第 ${pos} 位有无效字符「${src[pos]}」。"))
            }
        }

        private fun parseObject(depth: Int): JsonValue.Obj {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, JsonValue>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return JsonValue.Obj(map)
            }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') {
                    throw JsonParseException(localized("Expected object key at offset $pos.", "第 ${pos} 位缺少字段名。"))
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') {
                    throw JsonParseException(localized("Expected ':' after key '$key' at offset $pos.", "第 ${pos} 位的字段「${key}」后缺少冒号。"))
                }
                pos++
                val value = parseValue(depth)
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) throw JsonParseException(localized("Unterminated object.", "对象未结束。"))
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonValue.Obj(map)
                    }
                    else -> throw JsonParseException(localized("Expected ',' or '}' at offset $pos.", "第 ${pos} 位缺少逗号或右花括号。"))
                }
            }
        }

        private fun parseArray(depth: Int): JsonValue.Arr {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<JsonValue>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return JsonValue.Arr(list)
            }
            while (true) {
                list += parseValue(depth)
                skipWhitespace()
                if (pos >= src.length) throw JsonParseException(localized("Unterminated array.", "数组未结束。"))
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonValue.Arr(list)
                    }
                    else -> throw JsonParseException(localized("Expected ',' or ']' at offset $pos.", "第 ${pos} 位缺少逗号或右方括号。"))
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw JsonParseException(localized("Unterminated escape sequence.", "转义序列不完整。"))
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw JsonParseException(localized("Invalid unicode escape.", "Unicode 转义无效。"))
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw JsonParseException(localized("Invalid unicode hex '$hex'.", "Unicode 十六进制值「${hex}」无效。"))
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw JsonParseException(localized("Invalid escape '\\$esc'.", "转义字符「${esc}」无效。"))
                        }
                    }
                    else -> {
                        if (ch.code < 0x20) throw JsonParseException(localized("Unescaped control character in string.", "字符串中存在未转义的控制字符。"))
                        sb.append(ch)
                    }
                }
            }
            throw JsonParseException(localized("Unterminated string.", "字符串未结束。"))
        }

        private fun parseNumber(): JsonValue.Num {
            val start = pos
            if (src[pos] == '-') pos++
            if (pos >= src.length || src[pos] !in '0'..'9') {
                throw JsonParseException(localized("Invalid number at offset $start.", "第 ${start} 位的数字无效。"))
            }
            if (src[pos] == '0') {
                pos++
            } else {
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && src[pos] == '.') {
                pos++
                if (pos >= src.length || src[pos] !in '0'..'9') throw JsonParseException(localized("Invalid fraction at offset $pos.", "第 ${pos} 位的小数无效。"))
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                if (pos >= src.length || src[pos] !in '0'..'9') throw JsonParseException(localized("Invalid exponent at offset $pos.", "第 ${pos} 位的指数无效。"))
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            return JsonValue.Num(src.substring(start, pos))
        }

        private fun parseLiteral(expected: String, result: JsonValue): JsonValue {
            if (!src.startsWith(expected, pos)) {
                throw JsonParseException(localized("Expected '$expected' at offset $pos.", "第 ${pos} 位应为「${expected}」。"))
            }
            pos += expected.length
            return result
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos] in charArrayOf(' ', '\t', '\n', '\r')) {
                pos++
            }
        }
    }
}

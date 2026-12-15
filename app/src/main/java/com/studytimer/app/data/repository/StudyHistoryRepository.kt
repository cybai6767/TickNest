// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.studytimer.app.data.db.StudySessionEntity
import com.studytimer.app.data.db.StudyTimerDatabase
import com.studytimer.app.data.db.SubjectEntity
import com.studytimer.app.data.os.ClockProvider
import com.studytimer.app.data.prefs.UserPreferencesRepository
import com.studytimer.app.domain.goals.GoalDurationPreset
import com.studytimer.app.domain.goals.SubjectStudyGoal
import com.studytimer.app.domain.goals.SubjectStudyGoalCalculator
import com.studytimer.app.domain.goals.SubjectStudyGoalValidationResult
import com.studytimer.app.domain.goals.SubjectStudyGoalValidator
import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.domain.validation.SessionValidationResult
import com.studytimer.app.domain.validation.StudyDataValidator
import com.studytimer.app.domain.validation.SubjectValidationResult
import com.studytimer.app.i18n.localized
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SubjectMutationResult {
    data class Success(val subject: Subject) : SubjectMutationResult
    data class Error(val message: String) : SubjectMutationResult
}

sealed interface GoalMutationResult {
    data class Success(val goal: SubjectStudyGoal) : GoalMutationResult
    data class ValidationFailure(val invalid: SubjectStudyGoalValidationResult.Invalid) : GoalMutationResult
    data class Error(val message: String) : GoalMutationResult
}

sealed interface SessionMutationResult {
    data class Success(val session: StudySession) : SessionMutationResult
    data class ValidationFailure(val invalid: SessionValidationResult.Invalid) : SessionMutationResult
    data class Error(val message: String) : SessionMutationResult
}

class StudyHistoryRepository(
    private val database: StudyTimerDatabase,
    private val preferences: UserPreferencesRepository,
    val clockProvider: ClockProvider,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    private val mutex = Mutex()

    val sessionsFlow: Flow<List<StudySession>> = database.studySessionDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val subjectsFlow: Flow<List<Subject>> = database.subjectDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val lastSelectedSubjectIdFlow: Flow<String?> = preferences.lastSelectedSubjectIdFlow

    val subjectGoalsFlow: Flow<List<SubjectStudyGoal>> = preferences.subjectGoalsFlow

    val showStudyStreakFlow: Flow<Boolean> = preferences.appearanceSettingsFlow.map { it.showStudyStreak }
    val dailyStudyTargetMinutesFlow: Flow<Int?> = preferences.dailyStudyTargetMinutesFlow

    val statsPeriodModeFlow: Flow<StatsPeriodMode> = preferences.statsPeriodModeFlow

    suspend fun setDailyStudyTargetMinutes(minutes: Int?) {
        preferences.setDailyStudyTargetMinutes(minutes)
    }

    suspend fun addSubject(rawName: String): SubjectMutationResult = mutex.withLock {
        val nowWall = clockProvider.sample().wallClockMs
        try {
            database.withTransaction {
                val existing = database.subjectDao().getAll().map { it.toDomain() }
                when (val check = StudyDataValidator.validateSubjectName(rawName, existing)) {
                    is SubjectValidationResult.Invalid -> SubjectMutationResult.Error(check.message)
                    is SubjectValidationResult.Valid -> {
                        val subject = Subject(
                            id = idGenerator(),
                            name = check.normalizedName,
                            colorHex = StudyDataValidator.pickSubjectColor(existing.size),
                            createdAtWallMs = nowWall,
                        )
                        database.subjectDao().insert(SubjectEntity.fromDomain(subject))
                        SubjectMutationResult.Success(subject)
                    }
                }
            }
        } catch (_: SQLiteConstraintException) {
            SubjectMutationResult.Error(localized("A subject with that name already exists.", "已有同名科目。"))
        }
    }

    suspend fun renameSubject(subjectId: String, rawName: String): SubjectMutationResult = mutex.withLock {
        try {
            database.withTransaction {
                val existing = database.subjectDao().getAll().map { it.toDomain() }
                val target = existing.firstOrNull { it.id == subjectId }
                    ?: return@withTransaction SubjectMutationResult.Error(localized("Subject no longer exists.", "该科目已不存在。"))
                when (val check = StudyDataValidator.validateSubjectName(rawName, existing, excludeSubjectId = subjectId)) {
                    is SubjectValidationResult.Invalid -> SubjectMutationResult.Error(check.message)
                    is SubjectValidationResult.Valid -> {
                        database.subjectDao().rename(subjectId, check.normalizedName)
                        SubjectMutationResult.Success(target.copy(name = check.normalizedName))
                    }
                }
            }
        } catch (_: SQLiteConstraintException) {
            SubjectMutationResult.Error(localized("A subject with that name already exists.", "已有同名科目。"))
        }
    }

    suspend fun countSessionsForSubject(subjectId: String): Int =
        database.studySessionDao().countBySubjectId(subjectId)

    /**
     * Deletes a subject. Existing [study_sessions] rows are preserved with `subjectId = NULL`
     * via the Room v1 `ForeignKey.SET_NULL` constraint.
     */
    suspend fun deleteSubject(subjectId: String): Boolean = mutex.withLock {
        val deleted = database.withTransaction {
            database.subjectDao().deleteById(subjectId) > 0
        }
        if (deleted) {
            if (preferences.currentLastSelectedSubjectId() == subjectId) {
                preferences.setLastSelectedSubjectId(null)
            }
            preferences.deleteSubjectGoalsForSubject(subjectId)
        }
        deleted
    }

    suspend fun addManualSession(
        durationMinutesText: String,
        dateIso: String,
        timeHm: String,
        subjectId: String?,
        topic: String,
        notes: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SessionMutationResult = mutex.withLock {
        val nowWall = clockProvider.sample().wallClockMs
        val validation = StudyDataValidator.validateSessionInput(
            durationMinutesText = durationMinutesText,
            dateIso = dateIso,
            timeHm = timeHm,
            topic = topic,
            notes = notes,
            nowWallMs = nowWall,
            zoneId = zoneId,
        )
        if (validation is SessionValidationResult.Invalid) {
            return@withLock SessionMutationResult.ValidationFailure(validation)
        }
        val valid = validation as SessionValidationResult.Valid

        val created = database.withTransaction {
            val subjects = database.subjectDao().getAll().map { it.toDomain() }
            val resolvedSubjectId = StudyDataValidator.resolveValidSubjectId(subjectId, subjects)
            val session = StudySession(
                id = idGenerator(),
                mode = TimerMode.CUSTOM_COUNTDOWN,
                completionStatus = CompletionStatus.COMPLETED,
                startedAtWallMs = valid.startedAtWallMs,
                endedAtWallMs = valid.endedAtWallMs,
                plannedDurationMs = valid.durationMs,
                durationMs = valid.durationMs,
                subjectId = resolvedSubjectId,
                topic = valid.topic,
                notes = valid.notes,
                isManualEntry = true,
            )
            database.studySessionDao().insertIgnore(StudySessionEntity.fromDomain(session))
            session
        }
        preferences.setLastSelectedSubjectId(created.subjectId)
        SessionMutationResult.Success(created)
    }

    suspend fun updateSession(
        sessionId: String,
        newDurationMinutesText: String?,
        newDateIso: String?,
        newTimeHm: String?,
        subjectId: String?,
        topic: String,
        notes: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SessionMutationResult = mutex.withLock {
        val nowWall = clockProvider.sample().wallClockMs

        val result = database.withTransaction {
            val existingEntity = database.studySessionDao().getById(sessionId)
                ?: return@withTransaction SessionMutationResult.Error(localized("Session no longer exists.", "该学习记录已不存在。"))
            val existing = existingEntity.toDomain()

            val validation = StudyDataValidator.validateSessionEdit(
                existing = existing,
                newDurationMinutesText = newDurationMinutesText,
                newDateIso = newDateIso,
                newTimeHm = newTimeHm,
                topic = topic,
                notes = notes,
                nowWallMs = nowWall,
                zoneId = zoneId,
            )
            if (validation is SessionValidationResult.Invalid) {
                return@withTransaction SessionMutationResult.ValidationFailure(validation)
            }
            val valid = validation as SessionValidationResult.Valid

            val subjects = database.subjectDao().getAll().map { it.toDomain() }
            val resolvedSubjectId = StudyDataValidator.resolveValidSubjectId(subjectId, subjects)
            val next = existing.copy(
                startedAtWallMs = valid.startedAtWallMs,
                endedAtWallMs = valid.endedAtWallMs,
                plannedDurationMs = valid.plannedDurationMs,
                durationMs = valid.durationMs,
                subjectId = resolvedSubjectId,
                topic = valid.topic,
                notes = valid.notes,
            )
            database.studySessionDao().update(StudySessionEntity.fromDomain(next))
            SessionMutationResult.Success(next)
        }

        if (result is SessionMutationResult.Success && result.session.subjectId != null) {
            preferences.setLastSelectedSubjectId(result.session.subjectId)
        }
        result
    }

    suspend fun deleteSession(sessionId: String): Boolean = mutex.withLock {
        database.withTransaction {
            database.studySessionDao().deleteById(sessionId) > 0
        }
    }

    suspend fun addSubjectGoal(
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset = GoalDurationPreset.SEVEN_DAYS,
        customDaysText: String = "",
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): GoalMutationResult = mutex.withLock {
        val nowWall = clockProvider.sample().wallClockMs
        val subjects = database.subjectDao().getAll().map { it.toDomain() }
        val existingGoals = preferences.currentSubjectGoals()
        when (
            val check = SubjectStudyGoalValidator.validate(
                subjectId = subjectId,
                hoursText = hoursText,
                minutesText = minutesText,
                durationPreset = durationPreset,
                customDaysText = customDaysText,
                subjects = subjects,
                existingGoals = existingGoals,
                nowWallMs = nowWall,
                zoneId = zoneId,
            )
        ) {
            is SubjectStudyGoalValidationResult.Invalid -> GoalMutationResult.ValidationFailure(check)
            is SubjectStudyGoalValidationResult.Valid -> {
                val startIso = Instant.ofEpochMilli(nowWall).atZone(zoneId).toLocalDate().toString()
                val endAtWallMs = SubjectStudyGoalCalculator.computeEndAtWallMs(
                    createdAtWallMs = nowWall,
                    durationUnit = check.durationUnit,
                    durationValue = check.durationValue,
                    zoneId = zoneId,
                )
                val created = preferences.addSubjectGoal(
                    subjectId = check.subjectId,
                    targetDurationMinutes = check.targetDurationMinutes,
                    startDateIso = startIso,
                    createdAtWallMs = nowWall,
                    durationUnit = check.durationUnit,
                    durationValue = check.durationValue,
                    endAtWallMs = endAtWallMs,
                )
                GoalMutationResult.Success(created)
            }
        }
    }

    suspend fun updateSubjectGoal(
        goalId: String,
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset = GoalDurationPreset.SEVEN_DAYS,
        customDaysText: String = "",
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): GoalMutationResult = mutex.withLock {
        val nowWall = clockProvider.sample().wallClockMs
        val subjects = database.subjectDao().getAll().map { it.toDomain() }
        val existingGoals = preferences.currentSubjectGoals()
        val existing = existingGoals.firstOrNull { it.id == goalId }
            ?: return@withLock GoalMutationResult.Error(localized("Study goal no longer exists.", "该学习目标已不存在。"))
        when (
            val check = SubjectStudyGoalValidator.validate(
                subjectId = subjectId,
                hoursText = hoursText,
                minutesText = minutesText,
                durationPreset = durationPreset,
                customDaysText = customDaysText,
                subjects = subjects,
                existingGoals = existingGoals,
                editingGoalId = goalId,
                nowWallMs = nowWall,
                zoneId = zoneId,
            )
        ) {
            is SubjectStudyGoalValidationResult.Invalid -> GoalMutationResult.ValidationFailure(check)
            is SubjectStudyGoalValidationResult.Valid -> {
                val updated = SubjectStudyGoalCalculator.applyEdit(
                    existing = existing,
                    subjectId = check.subjectId,
                    targetDurationMinutes = check.targetDurationMinutes,
                    durationUnit = check.durationUnit,
                    durationValue = check.durationValue,
                    zoneId = zoneId,
                )
                val ok = preferences.updateSubjectGoal(updated)
                if (ok) {
                    GoalMutationResult.Success(updated)
                } else {
                    GoalMutationResult.Error(localized("Study goal no longer exists.", "该学习目标已不存在。"))
                }
            }
        }
    }

    suspend fun deleteSubjectGoal(goalId: String): Boolean = mutex.withLock {
        preferences.deleteSubjectGoal(goalId)
    }
}

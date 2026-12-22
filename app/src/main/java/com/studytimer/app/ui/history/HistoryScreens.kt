// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studytimer.app.R
import com.studytimer.app.data.repository.GoalMutationResult
import com.studytimer.app.data.repository.SessionMutationResult
import com.studytimer.app.data.repository.SubjectMutationResult
import com.studytimer.app.domain.goals.DailyStudyTargetProgress
import com.studytimer.app.domain.goals.DailyTargetValidationResult
import com.studytimer.app.domain.goals.GoalDurationPreset
import com.studytimer.app.domain.goals.GoalDurationUnit
import com.studytimer.app.domain.goals.SubjectStudyGoalCalculator
import com.studytimer.app.domain.goals.SubjectStudyGoalProgress
import com.studytimer.app.domain.goals.SubjectStudyGoalValidator
import com.studytimer.app.domain.model.CompletionStatus
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.stats.HistoryModeFilter
import com.studytimer.app.domain.stats.HistorySessionFilter
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.domain.stats.StatsRange
import com.studytimer.app.domain.validation.SessionValidationResult
import com.studytimer.app.domain.validation.StudyDataValidator
import com.studytimer.app.i18n.dateFormatForLanguage
import com.studytimer.app.i18n.localized
import com.studytimer.app.ui.theme.StudyColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

@Composable
fun StatsOverviewScreen(
    uiState: HistoryUiState,
    onSelectRange: (com.studytimer.app.domain.stats.StatsRange) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSubjects: () -> Unit,
    onSaveDailyTarget: (hoursText: String, minutesText: String, onResult: (DailyTargetValidationResult) -> Unit) -> Unit,
    onClearDailyTarget: () -> Unit,
    onAddSubjectGoal: (
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset,
        customDaysText: String,
        onResult: (GoalMutationResult) -> Unit,
    ) -> Unit,
    onUpdateSubjectGoal: (
        goalId: String,
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset,
        customDaysText: String,
        onResult: (GoalMutationResult) -> Unit,
    ) -> Unit,
    onDeleteSubjectGoal: (goalId: String) -> Unit,
    onAddManualSession: (
        durationMinutesText: String,
        dateIso: String,
        timeHm: String,
        subjectId: String?,
        topic: String,
        notes: String,
        onResult: (SessionMutationResult) -> Unit,
    ) -> Unit,
    onUpdateSession: (
        sessionId: String,
        newDurationMinutesText: String?,
        newDateIso: String?,
        newTimeHm: String?,
        subjectId: String?,
        topic: String,
        notes: String,
        onResult: (SessionMutationResult) -> Unit,
    ) -> Unit,
    onDeleteSession: (sessionId: String) -> Unit,
) {
    var showManualEntry by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<StudySession?>(null) }
    var deletingSession by remember { mutableStateOf<StudySession?>(null) }
    var showStudyGoalsSheet by rememberSaveable { mutableStateOf(false) }
    var showDailyTargetDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(StudyColors.Canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.ui_stats),
                    style = MaterialTheme.typography.headlineSmall,
                    color = StudyColors.TextPrimary,
                )
                OutlinedButton(
                    onClick = onOpenSubjects,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ui_subjects, uiState.subjects.size), maxLines = 1)
                }
            }
        }

        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = { showManualEntry = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = StudyColors.FocusAccentDim,
                        contentColor = StudyColors.TextPrimary,
                    ),
                    border = BorderStroke(1.dp, StudyColors.FocusAccent.copy(alpha = 0.32f)),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ui_log_a_session), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val goalsLabel = if (uiState.subjectGoals.isEmpty()) {
                    stringResource(R.string.ui_study_goals)
                } else {
                    stringResource(R.string.ui_study_goals_2, uiState.subjectGoals.size)
                }
                OutlinedButton(
                    onClick = { showStudyGoalsSheet = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(goalsLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        item(key = "range_selector") {
            StatsRangeSelector(
                selectedRange = uiState.selectedRange,
                periodMode = uiState.statsPeriodMode,
                onSelectRange = onSelectRange,
            )
        }

        item(key = "stats_summary") {
            StatsSummarySection(
                stats = uiState.stats,
                weeklyGoalProgress = uiState.weeklyGoalProgress,
            )
        }

        val dailyTarget = uiState.dailyTargetProgress
        if (uiState.selectedRange == StatsRange.TODAY && dailyTarget != null) {
            item(key = "daily_target") {
                DailyStudyTargetReadout(
                    progress = dailyTarget,
                    clarifyToday = uiState.statsPeriodMode == StatsPeriodMode.ROLLING,
                )
            }
        }

        uiState.studyStreak?.let { streak ->
            item(key = "study_streak") {
                val label = when (streak) {
                    0 -> stringResource(R.string.ui_meet_your_daily_target_to_start_a)
                    1 -> stringResource(R.string.ui_1_day_study_streak)
                    else -> stringResource(R.string.ui_day_study_streak, streak)
                }
                Text(label, style = MaterialTheme.typography.titleMedium, color = StudyColors.TextPrimary)
            }
        }

        item(key = "stats_charts") {
            StatsChartCard(stats = uiState.stats)
        }

        item(key = "subject_breakdown") {
            SubjectBreakdownCard(
                items = uiState.stats.subjectBreakdown,
                rangeLabel = uiState.stats.rangeLabel,
                dailyAverageMs = uiState.stats.averageDailyDurationMs.takeUnless { uiState.stats.range == StatsRange.TODAY },
            )
        }

        item(key = "recent_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.ui_recent_sessions),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                TextButton(onClick = onOpenHistory) {
                    Text(stringResource(R.string.ui_see_all), color = StudyColors.FocusAccent)
                }
            }
        }

        val rangeRecentSessions = uiState.stats.recentSessions
        if (uiState.sessions.isEmpty()) {
            item(key = "empty_recent") {
                EmptyStateCard(
                    title = stringResource(R.string.ui_no_saved_sessions_yet),
                    message = stringResource(R.string.ui_save_a_finished_timer_session_or_log),
                    actionLabel = stringResource(R.string.ui_log_a_session),
                    onAction = { showManualEntry = true },
                )
            }
        } else if (rangeRecentSessions.isEmpty()) {
            item(key = "empty_recent_range") {
                EmptyStateCard(
                    title = stringResource(R.string.ui_no_sessions_in, uiState.stats.rangeLabel),
                    message = stringResource(R.string.ui_switch_the_range_above_or_view_all),
                    actionLabel = stringResource(R.string.ui_see_all),
                    onAction = onOpenHistory,
                )
            }
        } else {
            items(rangeRecentSessions.take(3), key = { it.id }) { session ->
                SessionHistoryCard(
                    session = session,
                    subject = session.subjectId?.let { uiState.subjectsById[it] },
                    onEdit = { editingSession = session },
                    onDelete = { deletingSession = session },
                )
            }
        }


    }

    if (showManualEntry) {
        SessionEditorSheet(
            existingSession = null,
            subjects = uiState.subjects,
            lastSelectedSubjectId = uiState.lastSelectedSubjectId,
            onDismiss = { showManualEntry = false },
            onSubmitManual = { durationText, dateIso, timeHm, subjectId, topic, notes, onResult ->
                onAddManualSession(durationText, dateIso, timeHm, subjectId, topic, notes) { result ->
                    onResult(result)
                    if (result is SessionMutationResult.Success) {
                        showManualEntry = false
                    }
                }
            },
            onSubmitEdit = { _, _, _, _, _, _, _ -> },
        )
    }

    editingSession?.let { target ->
        SessionEditorSheet(
            existingSession = target,
            subjects = uiState.subjects,
            lastSelectedSubjectId = uiState.lastSelectedSubjectId,
            onDismiss = { editingSession = null },
            onSubmitManual = { _, _, _, _, _, _, _ -> },
            onSubmitEdit = { newDuration, newDate, newTime, subjectId, topic, notes, onResult ->
                onUpdateSession(target.id, newDuration, newDate, newTime, subjectId, topic, notes) { result ->
                    onResult(result)
                    if (result is SessionMutationResult.Success) {
                        editingSession = null
                    }
                }
            },
        )
    }

    deletingSession?.let { target ->
        DeleteSessionConfirmDialog(
            session = target,
            onDismiss = { deletingSession = null },
            onConfirm = {
                onDeleteSession(target.id)
                deletingSession = null
            },
        )
    }

    if (showStudyGoalsSheet && !showDailyTargetDialog) {
        StudyGoalsSheet(
            goals = uiState.subjectGoals,
            subjects = uiState.subjects,
            dailyTargetProgress = uiState.dailyTargetProgress,
            onOpenSubjects = {
                showStudyGoalsSheet = false
                onOpenSubjects()
            },
            onAddGoal = onAddSubjectGoal,
            onUpdateGoal = onUpdateSubjectGoal,
            onDeleteGoal = onDeleteSubjectGoal,
            onDismiss = { showStudyGoalsSheet = false },
            onEditDailyTarget = { showDailyTargetDialog = true },
        )
    }

    if (showDailyTargetDialog) {
        DailyStudyTargetDialog(
            currentTargetMinutes = uiState.dailyStudyTargetMinutes,
            onSave = { h, m, onResult ->
                onSaveDailyTarget(h, m) { res ->
                    onResult(res)
                    if (res is DailyTargetValidationResult.Valid) {
                        showDailyTargetDialog = false
                    }
                }
            },
            onClear = {
                onClearDailyTarget()
                showDailyTargetDialog = false
            },
            onDismiss = { showDailyTargetDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionHistoryScreen(
    uiState: HistoryUiState,
    onBack: () -> Unit,
    onUpdateSession: (
        sessionId: String,
        newDurationMinutesText: String?,
        newDateIso: String?,
        newTimeHm: String?,
        subjectId: String?,
        topic: String,
        notes: String,
        onResult: (SessionMutationResult) -> Unit,
    ) -> Unit,
    onDeleteSession: (sessionId: String) -> Unit,
) {
    var editingSession by remember { mutableStateOf<StudySession?>(null) }
    var deletingSession by remember { mutableStateOf<StudySession?>(null) }
    var selectedModeFilter by rememberSaveable { mutableStateOf(HistoryModeFilter.ALL) }
    val filteredSessions = remember(uiState.sessions, selectedModeFilter) {
        HistorySessionFilter.filter(uiState.sessions, selectedModeFilter)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudyColors.Canvas),
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.ui_history), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = StudyColors.Surface,
                titleContentColor = StudyColors.TextPrimary,
                navigationIconContentColor = StudyColors.TextPrimary,
            ),
        )

        if (uiState.sessions.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(HistoryModeFilter.entries, key = { it.name }) { modeFilter ->
                    FilterChip(
                        selected = selectedModeFilter == modeFilter,
                        onClick = { selectedModeFilter = modeFilter },
                        label = { Text(modeFilter.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudyColors.FocusAccentDim,
                            selectedLabelColor = StudyColors.TextPrimary,
                            containerColor = StudyColors.Surface,
                            labelColor = StudyColors.TextSecondary,
                        ),
                    )
                }
            }
        }

        if (uiState.sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                EmptyStateCard(
                    title = stringResource(R.string.ui_no_saved_sessions_yet),
                    message = stringResource(R.string.ui_sessions_saved_from_focus_or_added_manually),
                    actionLabel = stringResource(R.string.ui_back_to_stats),
                    onAction = onBack,
                )
            }
        } else if (filteredSessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                EmptyStateCard(
                    title = stringResource(R.string.ui_no_sessions, selectedModeFilter.label),
                    message = stringResource(R.string.ui_no_saved_sessions_match_the_filter, selectedModeFilter.label),
                    actionLabel = stringResource(R.string.ui_show_all),
                    onAction = { selectedModeFilter = HistoryModeFilter.ALL },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filteredSessions, key = { it.id }) { session ->
                    SessionHistoryCard(
                        session = session,
                        subject = session.subjectId?.let { uiState.subjectsById[it] },
                        onEdit = { editingSession = session },
                        onDelete = { deletingSession = session },
                    )
                }
            }
        }
    }



    editingSession?.let { target ->
        SessionEditorSheet(
            existingSession = target,
            subjects = uiState.subjects,
            lastSelectedSubjectId = uiState.lastSelectedSubjectId,
            onDismiss = { editingSession = null },
            onSubmitManual = { _, _, _, _, _, _, _ -> },
            onSubmitEdit = { newDuration, newDate, newTime, subjectId, topic, notes, onResult ->
                onUpdateSession(target.id, newDuration, newDate, newTime, subjectId, topic, notes) { result ->
                    onResult(result)
                    if (result is SessionMutationResult.Success) {
                        editingSession = null
                    }
                }
            },
        )
    }

    deletingSession?.let { target ->
        DeleteSessionConfirmDialog(
            session = target,
            onDismiss = { deletingSession = null },
            onConfirm = {
                onDeleteSession(target.id)
                deletingSession = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectsScreen(
    uiState: HistoryUiState,
    onBack: () -> Unit,
    onAddSubject: (rawName: String, onResult: (SubjectMutationResult) -> Unit) -> Unit,
    onRenameSubject: (subjectId: String, rawName: String, onResult: (SubjectMutationResult) -> Unit) -> Unit,
    onCountSessionsForSubject: (subjectId: String, onCount: (Int) -> Unit) -> Unit,
    onDeleteSubject: (subjectId: String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var renamingSubject by remember { mutableStateOf<Subject?>(null) }
    var deletingSubject by remember { mutableStateOf<Subject?>(null) }
    var deletingAffectedCount by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudyColors.Canvas),
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.ui_subjects_2), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                }
            },
            actions = {
                TextButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.ui_add), color = StudyColors.FocusAccent)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = StudyColors.Surface,
                titleContentColor = StudyColors.TextPrimary,
                navigationIconContentColor = StudyColors.TextPrimary,
            ),
        )

        if (uiState.subjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                EmptyStateCard(
                    title = stringResource(R.string.ui_no_subjects_yet),
                    message = stringResource(R.string.ui_create_subjects_to_label_sessions_during_quick),
                    actionLabel = stringResource(R.string.ui_add_subject),
                    onAction = { showAddDialog = true },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(uiState.subjects, key = { it.id }) { subject ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StudyColors.Surface,
                        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(subject.colorHex))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = subject.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = StudyColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { renamingSubject = subject }) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.ui_rename_subject),
                                    tint = StudyColors.TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    deletingSubject = subject
                                    deletingAffectedCount = null
                                    onCountSessionsForSubject(subject.id) { count ->
                                        deletingAffectedCount = count
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.ui_delete_subject),
                                    tint = StudyColors.DangerAccent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        SubjectNameDialog(
            title = stringResource(R.string.ui_add_subject),
            initialName = "",
            confirmLabel = stringResource(R.string.ui_add),
            onDismiss = { showAddDialog = false },
            onSubmit = { name, onError ->
                onAddSubject(name) { result ->
                    when (result) {
                        is SubjectMutationResult.Success -> showAddDialog = false
                        is SubjectMutationResult.Error -> onError(result.message)
                    }
                }
            },
        )
    }

    renamingSubject?.let { target ->
        SubjectNameDialog(
            title = stringResource(R.string.ui_rename_subject_2),
            initialName = target.name,
            confirmLabel = stringResource(R.string.ui_save),
            onDismiss = { renamingSubject = null },
            onSubmit = { name, onError ->
                onRenameSubject(target.id, name) { result ->
                    when (result) {
                        is SubjectMutationResult.Success -> renamingSubject = null
                        is SubjectMutationResult.Error -> onError(result.message)
                    }
                }
            },
        )
    }

    deletingSubject?.let { target ->
        val countText = when (val c = deletingAffectedCount) {
            null -> stringResource(R.string.ui_any_saved_sessions_using_this_subject_will)
            0 -> stringResource(R.string.ui_no_saved_sessions_currently_use_this_subject)
            1 -> stringResource(R.string.ui_1_saved_session_uses_this_subject_it)
            else -> stringResource(R.string.ui_saved_sessions_use_this_subject_they_will, c)
        }
        AlertDialog(
            onDismissRequest = { deletingSubject = null },
            containerColor = StudyColors.Surface,
            titleContentColor = StudyColors.TextPrimary,
            textContentColor = StudyColors.TextSecondary,
            title = { Text(stringResource(R.string.ui_delete_subject_2)) },
            text = {
                Text(stringResource(R.string.ui_delete_2, target.name, countText))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSubject(target.id)
                        deletingSubject = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.DangerAccent,
                        contentColor = StudyColors.OnDangerAccent,
                    ),
                ) {
                    Text(stringResource(R.string.ui_delete), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSubject = null }) {
                    Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SubjectNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (rawName: String, onError: (String) -> Unit) -> Unit,
) {
    var name by rememberSaveable(title, initialName) { mutableStateOf(initialName) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudyColors.Surface,
        titleContentColor = StudyColors.TextPrimary,
        textContentColor = StudyColors.TextSecondary,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.ui_subject_name)) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = {
                        val msg = errorMessage
                        if (msg != null) {
                            Text(msg, color = StudyColors.DangerAccent)
                        } else {
                            Text("${name.trim().length}/${StudyDataValidator.MAX_SUBJECT_NAME_LENGTH}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(name) { err -> errorMessage = err }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudyColors.FocusAccent,
                    contentColor = StudyColors.OnFocusAccent,
                ),
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun SessionHistoryCard(
    session: StudySession,
    subject: Subject?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatReadableDuration(session.durationMs),
                        style = MaterialTheme.typography.titleMedium,
                        color = StudyColors.TextPrimary,
                    )
                    Text(
                        text = formatSessionDateTime(session.endedAtWallMs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextSecondary,
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.ui_edit_session),
                        tint = StudyColors.TextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.ui_delete_session),
                        tint = StudyColors.DangerAccent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // Metadata chips row (Subject + Source/Status)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (subject != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(subject.colorHex).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(subject.colorHex).copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(subject.colorHex))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = subject.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = StudyColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp),
                            )
                        }
                    }
                }

                val sourceLabel = HistorySessionFilter.badgeLabelFor(session)
                TagBadge(text = sourceLabel)

                if (session.completionStatus == CompletionStatus.FINISHED_EARLY) {
                    TagBadge(text = stringResource(R.string.ui_early), textColor = StudyColors.WarningAccent)
                }
            }

            if (!session.topic.isNullOrBlank()) {
                Text(
                    text = session.topic,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = StudyColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!session.notes.isNullOrBlank()) {
                Text(
                    text = session.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TagBadge(
    text: String,
    textColor: Color = StudyColors.TextSecondary,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = StudyColors.SurfaceElevated,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = StudyColors.TextPrimary)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = StudyColors.TextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = StudyColors.FocusAccentDim,
                    contentColor = StudyColors.TextPrimary,
                ),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun DeleteSessionConfirmDialog(
    session: StudySession,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudyColors.Surface,
        titleContentColor = StudyColors.TextPrimary,
        textContentColor = StudyColors.TextSecondary,
        title = { Text(stringResource(R.string.ui_delete_session_2)) },
        text = {
            Text(
                stringResource(R.string.ui_delete_this_session_from, formatReadableDuration(session.durationMs)) +
                    stringResource(R.string.ui_confirm_delete_session_time, formatSessionDateTime(session.endedAtWallMs))
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudyColors.DangerAccent,
                    contentColor = StudyColors.OnDangerAccent,
                ),
            ) {
                Text(stringResource(R.string.ui_delete), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionEditorSheet(
    existingSession: StudySession?,
    subjects: List<Subject>,
    lastSelectedSubjectId: String?,
    onDismiss: () -> Unit,
    onSubmitManual: (
        durationMinutesText: String,
        dateIso: String,
        timeHm: String,
        subjectId: String?,
        topic: String,
        notes: String,
        onResult: (SessionMutationResult) -> Unit,
    ) -> Unit,
    onSubmitEdit: (
        newDurationMinutesText: String?,
        newDateIso: String?,
        newTimeHm: String?,
        subjectId: String?,
        topic: String,
        notes: String,
        onResult: (SessionMutationResult) -> Unit,
    ) -> Unit,
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val isEditing = existingSession != null
    val initialWallMs = remember(existingSession) {
        existingSession?.endedAtWallMs ?: System.currentTimeMillis()
    }
    val initialMinutes = remember(existingSession) {
        if (existingSession == null) {
            "25"
        } else {
            val wholeMinutes = (existingSession.durationMs / 60_000L).toInt()
            if (wholeMinutes in 1..StudyDataValidator.MAX_DURATION_MINUTES) {
                wholeMinutes.toString()
            } else {
                ceil(existingSession.durationMs / 60_000.0)
                    .toInt()
                    .coerceIn(1, StudyDataValidator.MAX_DURATION_MINUTES)
                    .toString()
            }
        }
    }
    val validRecentId = remember(subjects, lastSelectedSubjectId) {
        lastSelectedSubjectId?.takeIf { id -> subjects.any { it.id == id } }
    }
    val initialSubjectId = remember(existingSession, subjects, validRecentId) {
        if (existingSession != null) {
            existingSession.subjectId?.takeIf { id -> subjects.any { it.id == id } }
        } else {
            validRecentId
        }
    }

    val sheetKey = existingSession?.id ?: "manual_new"
    var durationText by rememberSaveable(sheetKey) { mutableStateOf(initialMinutes) }
    var dateIso by rememberSaveable(sheetKey) { mutableStateOf(StudyDataValidator.formatDateInput(initialWallMs, zoneId)) }
    var timeHm by rememberSaveable(sheetKey) { mutableStateOf(StudyDataValidator.formatTimeInput(initialWallMs, zoneId)) }

    // Explicit opt-in timing override flags for editing existing sessions (both OFF by default).
    var changeDuration by rememberSaveable(sheetKey) { mutableStateOf(false) }
    var changeDateTime by rememberSaveable(sheetKey) { mutableStateOf(false) }
    var dateEdited by rememberSaveable(sheetKey) { mutableStateOf(false) }
    var timeEdited by rememberSaveable(sheetKey) { mutableStateOf(false) }

    var selectedSubjectId by rememberSaveable(sheetKey) { mutableStateOf(initialSubjectId) }
    var topic by rememberSaveable(sheetKey) { mutableStateOf(existingSession?.topic.orEmpty()) }
    var notes by rememberSaveable(sheetKey) { mutableStateOf(existingSession?.notes.orEmpty()) }

    var validationErrors by remember { mutableStateOf<SessionValidationResult.Invalid?>(null) }
    var generalError by remember { mutableStateOf<String?>(null) }

    val effectiveSubjectId = selectedSubjectId?.takeIf { id -> subjects.any { it.id == id } }
    val orderedSubjects = remember(subjects, validRecentId) {
        if (validRecentId == null) {
            subjects
        } else {
            val recent = subjects.firstOrNull { it.id == validRecentId }
            val rest = subjects.filterNot { it.id == validRecentId }
            if (recent != null) listOf(recent) + rest else subjects
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudyColors.Surface,
        contentColor = StudyColors.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (!isEditing) stringResource(R.string.ui_log_a_session) else stringResource(R.string.ui_edit_session_2),
                style = MaterialTheme.typography.headlineSmall,
                color = StudyColors.TextPrimary,
            )

            generalError?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
            }

            if (existingSession != null) {
                // Truthful recorded timing display (exact duration + start/end timestamps)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudyColors.SurfaceElevated,
                    border = BorderStroke(1.dp, StudyColors.BorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ui_recorded_timing),
                            style = MaterialTheme.typography.labelLarge,
                            color = StudyColors.TextSecondary,
                        )
                        Text(
                            text = formatExactDuration(existingSession.durationMs),
                            style = MaterialTheme.typography.titleMedium,
                            color = StudyColors.TextPrimary,
                        )
                        Text(
                            text = formatExactDateTimeRange(
                                startWallMs = existingSession.startedAtWallMs,
                                endWallMs = existingSession.endedAtWallMs,
                                zoneId = zoneId,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudyColors.TextSecondary,
                        )
                        val wallSpanMs = existingSession.endedAtWallMs - existingSession.startedAtWallMs
                        if (wallSpanMs > existingSession.durationMs + 1_000L) {
                            Text(
                                text = stringResource(R.string.ui_includes_paused_time_exact_timing_is_preserved),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudyColors.TextMuted,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.ui_exact_duration_and_timestamps_are_preserved_unless),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudyColors.TextMuted,
                            )
                        }
                    }
                }

                // Explicit opt-in timing override toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = changeDuration,
                        onClick = {
                            changeDuration = !changeDuration
                            if (!changeDuration) {
                                durationText = initialMinutes
                                validationErrors = validationErrors?.copy(durationError = null)
                            }
                        },
                        label = { Text(if (changeDuration) stringResource(R.string.ui_changing_duration) else stringResource(R.string.ui_change_duration), maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudyColors.FocusAccentDim,
                            selectedLabelColor = StudyColors.TextPrimary,
                        ),
                    )
                    FilterChip(
                        selected = changeDateTime,
                        onClick = {
                            changeDateTime = !changeDateTime
                            if (!changeDateTime) {
                                dateIso = StudyDataValidator.formatDateInput(initialWallMs, zoneId)
                                timeHm = StudyDataValidator.formatTimeInput(initialWallMs, zoneId)
                                dateEdited = false
                                timeEdited = false
                                validationErrors = validationErrors?.copy(dateError = null, timeError = null)
                            }
                        },
                        label = { Text(if (changeDateTime) stringResource(R.string.ui_changing_date_time) else stringResource(R.string.ui_change_date_time), maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudyColors.FocusAccentDim,
                            selectedLabelColor = StudyColors.TextPrimary,
                        ),
                    )
                }
            }

            if (!isEditing || changeDuration) {
                OutlinedTextField(
                    value = durationText,
                    onValueChange = {
                        durationText = it.filter { ch -> ch.isDigit() }
                        validationErrors = validationErrors?.copy(durationError = null)
                        generalError = null
                    },
                    label = { Text(if (isEditing) stringResource(R.string.ui_new_duration_minutes) else stringResource(R.string.ui_duration_minutes_2)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = validationErrors?.durationError != null,
                    supportingText = {
                        val err = validationErrors?.durationError
                        if (err != null) {
                            Text(err, color = StudyColors.DangerAccent)
                        } else if (isEditing) {
                            Text(stringResource(R.string.ui_1_min_preserves_exact_end_time, StudyDataValidator.MAX_DURATION_MINUTES))
                        } else {
                            Text(stringResource(R.string.ui_1_minutes, StudyDataValidator.MAX_DURATION_MINUTES))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!isEditing || changeDateTime) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = dateIso,
                        onValueChange = {
                            dateIso = it
                            dateEdited = true
                            validationErrors = validationErrors?.copy(dateError = null)
                            generalError = null
                        },
                        label = { Text(stringResource(R.string.ui_date_yyyy_mm_dd)) },
                        singleLine = true,
                        isError = validationErrors?.dateError != null,
                        supportingText = {
                            validationErrors?.dateError?.let { Text(it, color = StudyColors.DangerAccent) }
                        },
                        modifier = Modifier.weight(1.25f),
                    )
                    OutlinedTextField(
                        value = timeHm,
                        onValueChange = {
                            timeHm = it
                            timeEdited = true
                            validationErrors = validationErrors?.copy(timeError = null)
                            generalError = null
                        },
                        label = { Text(stringResource(R.string.ui_end_hh_mm)) },
                        singleLine = true,
                        isError = validationErrors?.timeError != null,
                        supportingText = {
                            validationErrors?.timeError?.let { Text(it, color = StudyColors.DangerAccent) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                var showNativeDatePicker by remember { mutableStateOf(false) }
                // Quick date/time fill helpers + native calendar picker (rejects future dates)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "pick_date") {
                        OutlinedButton(
                            onClick = { showNativeDatePicker = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.ui_calendar))
                        }
                    }
                    item(key = "today") {
                        OutlinedButton(
                            onClick = {
                                val today = LocalDate.now(zoneId)
                                dateIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                dateEdited = true
                                validationErrors = validationErrors?.copy(dateError = null)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) { Text(stringResource(R.string.ui_today)) }
                    }
                    item(key = "yesterday") {
                        OutlinedButton(
                            onClick = {
                                val yesterday = LocalDate.now(zoneId).minusDays(1)
                                dateIso = yesterday.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                dateEdited = true
                                validationErrors = validationErrors?.copy(dateError = null)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) { Text(stringResource(R.string.ui_yesterday)) }
                    }
                    item(key = "now") {
                        OutlinedButton(
                            onClick = {
                                val now = System.currentTimeMillis()
                                timeHm = StudyDataValidator.formatTimeInput(now, zoneId)
                                timeEdited = true
                                validationErrors = validationErrors?.copy(timeError = null)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) { Text(stringResource(R.string.ui_now)) }
                    }
                }
                if (showNativeDatePicker) {
                    val todayLocal = LocalDate.now(zoneId)
                    val todayUtcEndMs = todayLocal.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() - 1L
                    val parsedInitialDate = runCatching { LocalDate.parse(dateIso.trim()) }.getOrNull()
                        ?.takeIf { !it.isAfter(todayLocal) } ?: todayLocal
                    val initialUtcMs = parsedInitialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    val datePickerState = rememberDatePickerState(
                        initialSelectedDateMillis = initialUtcMs,
                        selectableDates = object : SelectableDates {
                            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                                utcTimeMillis <= todayUtcEndMs
                            override fun isSelectableYear(year: Int): Boolean =
                                year <= todayLocal.year
                        },
                    )
                    DatePickerDialog(
                        onDismissRequest = { showNativeDatePicker = false },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    datePickerState.selectedDateMillis?.let { millis ->
                                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                                        if (!picked.isAfter(todayLocal)) {
                                            dateIso = picked.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                            dateEdited = true
                                            validationErrors = validationErrors?.copy(dateError = null)
                                        }
                                    }
                                    showNativeDatePicker = false
                                },
                            ) { Text(stringResource(R.string.ui_select)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showNativeDatePicker = false }) { Text(stringResource(R.string.ui_cancel)) }
                        },
                    ) {
                        DatePicker(state = datePickerState)
                    }
                }
            }

            if (orderedSubjects.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.ui_subject_optional),
                    style = MaterialTheme.typography.labelLarge,
                    color = StudyColors.TextSecondary,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "none") {
                        FilterChip(
                            selected = effectiveSubjectId == null,
                            onClick = { selectedSubjectId = null },
                            label = { Text(stringResource(R.string.ui_none), maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudyColors.FocusAccentDim,
                                selectedLabelColor = StudyColors.TextPrimary,
                            ),
                        )
                    }
                    items(orderedSubjects, key = { it.id }) { subject ->
                        FilterChip(
                            selected = effectiveSubjectId == subject.id,
                            onClick = { selectedSubjectId = subject.id },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(subject.colorHex))
                                )
                            },
                            label = {
                                Text(
                                    text = subject.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudyColors.FocusAccentDim,
                                selectedLabelColor = StudyColors.TextPrimary,
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = topic,
                onValueChange = {
                    topic = it
                    validationErrors = validationErrors?.copy(topicError = null)
                },
                label = { Text(stringResource(R.string.ui_topic_optional)) },
                singleLine = true,
                isError = validationErrors?.topicError != null,
                supportingText = {
                    validationErrors?.topicError?.let { Text(it, color = StudyColors.DangerAccent) }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = {
                    notes = it
                    validationErrors = validationErrors?.copy(notesError = null)
                },
                label = { Text(stringResource(R.string.ui_notes_optional)) },
                minLines = 2,
                maxLines = 4,
                isError = validationErrors?.notesError != null,
                supportingText = {
                    validationErrors?.notesError?.let { Text(it, color = StudyColors.DangerAccent) }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
                }
                Button(
                    onClick = {
                        val handleResult: (SessionMutationResult) -> Unit = { result ->
                            when (result) {
                                is SessionMutationResult.Success -> Unit
                                is SessionMutationResult.ValidationFailure -> {
                                    validationErrors = result.invalid
                                    generalError = null
                                }
                                is SessionMutationResult.Error -> {
                                    generalError = result.message
                                }
                            }
                        }
                        if (!isEditing) {
                            onSubmitManual(
                                durationText,
                                dateIso,
                                timeHm,
                                effectiveSubjectId,
                                topic,
                                notes,
                                handleResult,
                            )
                        } else {
                            onSubmitEdit(
                                if (changeDuration) durationText else null,
                                if (changeDateTime && dateEdited) dateIso else null,
                                if (changeDateTime && timeEdited) timeHm else null,
                                effectiveSubjectId,
                                topic,
                                notes,
                                handleResult,
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.FocusAccent,
                        contentColor = StudyColors.OnFocusAccent,
                    ),
                ) {
                    Text(
                        text = if (!isEditing) stringResource(R.string.ui_save_session) else stringResource(R.string.ui_update_session),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

fun formatReadableDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    if (totalSeconds < 60L) {
        return localized("${totalSeconds}s", "${totalSeconds}秒")
    }
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> localized("${hours}h ${minutes}m", "${hours}小时${minutes}分钟")
        hours > 0L -> localized("${hours}h", "${hours}小时")
        else -> localized("${minutes}m", "${minutes}分钟")
    }
}

fun formatExactDuration(durationMs: Long): String {
    val safeMs = durationMs.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> String.format(Locale.US, localized("%dh %02dm %02ds", "%d小时 %02d分 %02d秒"), hours, minutes, seconds)
        minutes > 0L -> String.format(Locale.US, localized("%dm %02ds", "%d分 %02d秒"), minutes, seconds)
        else -> {
            val tenths = (safeMs % 1000L) / 100L
            if (tenths > 0L) localized("${seconds}.${tenths}s", "${seconds}.${tenths}秒") else localized("${seconds}s", "${seconds}秒")
        }
    }
}

private val SESSION_DATE_TIME_FORMATTER: DateTimeFormatter by dateFormatForLanguage("EEE, MMM d • HH:mm", "M月d日 EEE • HH:mm")

private val EXACT_DATE_TIME_FORMATTER: DateTimeFormatter by dateFormatForLanguage("EEE, MMM d, uuuu • HH:mm:ss", "uuuu年M月d日 EEE • HH:mm:ss")

private val EXACT_TIME_FORMATTER: DateTimeFormatter by dateFormatForLanguage("HH:mm:ss", "HH:mm:ss")

fun formatSessionDateTime(wallMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(wallMs).atZone(zoneId).format(SESSION_DATE_TIME_FORMATTER)

fun formatExactDateTimeRange(
    startWallMs: Long,
    endWallMs: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val startZoned = Instant.ofEpochMilli(startWallMs).atZone(zoneId)
    val endZoned = Instant.ofEpochMilli(endWallMs).atZone(zoneId)
    return if (startZoned.toLocalDate() == endZoned.toLocalDate()) {
        "${startZoned.format(EXACT_DATE_TIME_FORMATTER)} → ${endZoned.format(EXACT_TIME_FORMATTER)}"
    } else {
        "${startZoned.format(EXACT_DATE_TIME_FORMATTER)} → ${endZoned.format(EXACT_DATE_TIME_FORMATTER)}"
    }
}

@Composable
private fun DailyTargetInlineEntry(
    progress: DailyStudyTargetProgress?,
    onEditClick: () -> Unit,
) {
    val hasTarget = progress != null
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudyColors.SurfaceElevated,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_daily_target),
                        style = MaterialTheme.typography.titleMedium,
                        color = StudyColors.TextPrimary,
                    )
                    Text(
                        text = if (hasTarget) {
                            val targetLabel = formatReadableDuration(progress.targetMinutes.toLong() * 60_000L)
                            val doneLabel = if (progress.completedDurationMs == 0L) stringResource(R.string.ui_zero_minutes) else formatReadableDuration(progress.completedDurationMs)
                            stringResource(R.string.ui_daily_progress, doneLabel, targetLabel)
                        } else {
                            stringResource(R.string.ui_optional_not_set)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (hasTarget) StudyColors.TextSecondary else StudyColors.TextMuted,
                    )
                }
                TextButton(onClick = onEditClick) {
                    Text(if (hasTarget) stringResource(R.string.ui_edit) else stringResource(R.string.ui_set), color = StudyColors.FocusAccent)
                }
            }
            if (hasTarget) {
                val statusColor = if (progress.isReached) StudyColors.BreakAccent else StudyColors.FocusAccent
                LinearProgressIndicator(
                    progress = { progress.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .padding(top = 4.dp),
                    color = statusColor,
                    trackColor = StudyColors.SurfaceMuted,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyGoalsSheet(
    goals: List<SubjectStudyGoalProgress>,
    subjects: List<Subject>,
    dailyTargetProgress: DailyStudyTargetProgress?,
    onOpenSubjects: () -> Unit,
    onAddGoal: (
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset,
        customDaysText: String,
        onResult: (GoalMutationResult) -> Unit,
    ) -> Unit,
    onUpdateGoal: (
        goalId: String,
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset,
        customDaysText: String,
        onResult: (GoalMutationResult) -> Unit,
    ) -> Unit,
    onDeleteGoal: (goalId: String) -> Unit,
    onDismiss: () -> Unit,
    onEditDailyTarget: () -> Unit,
) {
    var creatingGoal by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SubjectStudyGoalProgress?>(null) }
    var deletingGoal by remember { mutableStateOf<SubjectStudyGoalProgress?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudyColors.Surface,
        contentColor = StudyColors.TextPrimary,
    ) {
        when {
            creatingGoal -> {
                StudyGoalEditorForm(
                    existingGoal = null,
                    subjects = subjects,
                    onCancel = { creatingGoal = false },
                    onSubmit = { subjectId, hoursText, minutesText, preset, customDaysText, onResult ->
                        onAddGoal(subjectId, hoursText, minutesText, preset, customDaysText) { res ->
                            onResult(res)
                            if (res is GoalMutationResult.Success) {
                                creatingGoal = false
                            }
                        }
                    },
                )
            }

            editingGoal != null -> {
                val target = editingGoal!!
                StudyGoalEditorForm(
                    existingGoal = target,
                    subjects = subjects,
                    onCancel = { editingGoal = null },
                    onSubmit = { subjectId, hoursText, minutesText, preset, customDaysText, onResult ->
                        onUpdateGoal(target.goal.id, subjectId, hoursText, minutesText, preset, customDaysText) { res ->
                            onResult(res)
                            if (res is GoalMutationResult.Success) {
                                editingGoal = null
                            }
                        }
                    },
                )
            }

            else -> {
                val activeGoals = remember(goals) { goals.filterNot { it.isWindowExpired } }
                val endedGoals = remember(goals) { goals.filter { it.isWindowExpired } }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.ui_study_goals),
                            style = MaterialTheme.typography.headlineSmall,
                            color = StudyColors.TextPrimary,
                        )
                        FilledTonalButton(
                            onClick = {
                                if (subjects.isEmpty()) {
                                    onOpenSubjects()
                                } else {
                                    creatingGoal = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = StudyColors.FocusAccentDim,
                                contentColor = StudyColors.TextPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (subjects.isEmpty()) stringResource(R.string.ui_add_subject_2) else stringResource(R.string.ui_new_goal))
                        }
                    }

                    // Daily Target inline entry (distinct from dated subject goals)
                    DailyTargetInlineEntry(
                        progress = dailyTargetProgress,
                        onEditClick = onEditDailyTarget,
                    )

                    if (goals.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudyColors.SurfaceElevated,
                            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.ui_no_study_goals_yet),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StudyColors.TextPrimary,
                                )
                                Text(
                                    text = if (subjects.isEmpty()) {
                                        stringResource(R.string.ui_create_a_subject_first_then_set_a)
                                    } else {
                                        stringResource(R.string.ui_set_a_subject_target_for_1_day)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudyColors.TextSecondary,
                                )
                            }
                        }
                    } else {
                        if (activeGoals.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.ui_current, activeGoals.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = StudyColors.TextSecondary,
                            )
                            activeGoals.forEach { item ->
                                StudyGoalProgressRow(
                                    item = item,
                                    onEdit = { editingGoal = item },
                                    onDelete = { deletingGoal = item },
                                )
                            }
                        }

                        if (endedGoals.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.ui_ended, endedGoals.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = StudyColors.TextMuted,
                            )
                            endedGoals.forEach { item ->
                                StudyGoalProgressRow(
                                    item = item,
                                    onEdit = { editingGoal = item },
                                    onDelete = { deletingGoal = item },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deletingGoal?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingGoal = null },
            containerColor = StudyColors.Surface,
            titleContentColor = StudyColors.TextPrimary,
            textContentColor = StudyColors.TextSecondary,
            title = { Text(stringResource(R.string.ui_delete_study_goal)) },
            text = {
                Text(stringResource(R.string.ui_remove_the_target_for_your_saved_study, target.durationLabel, target.subject.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteGoal(target.goal.id)
                        deletingGoal = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.DangerAccent,
                        contentColor = StudyColors.OnDangerAccent,
                    ),
                ) {
                    Text(stringResource(R.string.ui_delete), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGoal = null }) {
                    Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun StudyGoalProgressRow(
    item: SubjectStudyGoalProgress,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusText = when {
        item.isGoalMet -> stringResource(R.string.ui_goal_met)
        item.remainingDurationMs > 0L -> stringResource(R.string.ui_remaining_time, formatReadableDuration(item.remainingDurationMs))
        else -> stringResource(R.string.ui_goal_met)
    }
    val windowMeta = "${item.durationLabel} · ${item.windowLabel} · ${item.timeRemainingLabel}"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudyColors.SurfaceElevated,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(item.subject.colorHex))
                    )
                    Column {
                        Text(
                            text = item.subject.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = StudyColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = windowMeta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudyColors.TextMuted,
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.ui_edit_goal_for, item.subject.name),
                            tint = StudyColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.ui_delete_goal_for, item.subject.name),
                            tint = StudyColors.DangerAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (item.isGoalMet) StudyColors.BreakAccent else StudyColors.FocusAccent,
                trackColor = StudyColors.SurfaceMuted,
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${formatReadableDuration(item.loggedDurationMs)} / ${formatReadableDuration(item.targetDurationMs)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = StudyColors.TextPrimary,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.isGoalMet) StudyColors.BreakAccent else StudyColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun StudyGoalEditorForm(
    existingGoal: SubjectStudyGoalProgress?,
    subjects: List<Subject>,
    onCancel: () -> Unit,
    onSubmit: (
        subjectId: String?,
        hoursText: String,
        minutesText: String,
        durationPreset: GoalDurationPreset,
        customDaysText: String,
        onResult: (GoalMutationResult) -> Unit,
    ) -> Unit,
) {
    val isEdit = existingGoal != null
    val initialMinutes = existingGoal?.goal?.targetDurationMinutes ?: 180
    val initialPreset = existingGoal?.goal?.let { GoalDurationPreset.fromGoal(it) } ?: GoalDurationPreset.SEVEN_DAYS
    val initialCustomDays = existingGoal?.goal?.let { g ->
        if (g.durationUnit == GoalDurationUnit.DAYS && g.durationValue != 1 && g.durationValue != 7) {
            g.durationValue.toString()
        } else {
            "14"
        }
    } ?: "14"

    val formKey = existingGoal?.goal?.id ?: "new_goal"
    var selectedSubjectId by rememberSaveable(formKey) {
        mutableStateOf(existingGoal?.goal?.subjectId ?: subjects.firstOrNull()?.id)
    }
    var selectedPreset by rememberSaveable(formKey) {
        mutableStateOf(initialPreset)
    }
    var customDaysText by rememberSaveable(formKey) {
        mutableStateOf(initialCustomDays)
    }
    var hoursText by rememberSaveable(formKey) {
        mutableStateOf((initialMinutes / 60).toString())
    }
    var minutesText by rememberSaveable(formKey) {
        mutableStateOf((initialMinutes % 60).toString())
    }
    var subjectError by remember { mutableStateOf<String?>(null) }
    var windowError by remember { mutableStateOf<String?>(null) }
    var durationError by remember { mutableStateOf<String?>(null) }

    val zoneId = remember { ZoneId.systemDefault() }
    val anchorWallMs = remember(existingGoal?.goal?.id) {
        existingGoal?.goal?.createdAtWallMs ?: System.currentTimeMillis()
    }
    val previewWindow = remember(anchorWallMs, selectedPreset, customDaysText, zoneId, existingGoal?.goal) {
        SubjectStudyGoalCalculator.formatWindowPreview(
            anchorWallMs = anchorWallMs,
            preset = selectedPreset,
            customDaysText = customDaysText,
            zoneId = zoneId,
            existingGoal = existingGoal?.goal,
        )
    }
    val quickHourPresets = remember(selectedPreset) {
        when (selectedPreset) {
            GoalDurationPreset.ONE_DAY -> listOf(1, 2, 4, 6)
            GoalDurationPreset.SEVEN_DAYS -> listOf(1, 3, 5, 10)
            GoalDurationPreset.ONE_MONTH -> listOf(10, 20, 40, 60)
            GoalDurationPreset.THREE_MONTHS -> listOf(30, 60, 100, 150)
            GoalDurationPreset.CUSTOM_DAYS -> listOf(2, 5, 10, 20)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isEdit) stringResource(R.string.ui_edit_study_goal) else stringResource(R.string.ui_new_study_goal),
            style = MaterialTheme.typography.headlineSmall,
            color = StudyColors.TextPrimary,
        )

        Text(
            text = stringResource(R.string.ui_subject),
            style = MaterialTheme.typography.labelLarge,
            color = StudyColors.TextSecondary,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(subjects, key = { it.id }) { subject ->
                FilterChip(
                    selected = selectedSubjectId == subject.id,
                    onClick = {
                        selectedSubjectId = subject.id
                        subjectError = null
                    },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(subject.colorHex))
                        )
                    },
                    label = {
                        Text(
                            text = subject.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 180.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudyColors.FocusAccentDim,
                        selectedLabelColor = StudyColors.TextPrimary,
                        containerColor = StudyColors.SurfaceElevated,
                        labelColor = StudyColors.TextSecondary,
                    ),
                )
            }
        }
        subjectError?.let { err ->
            Text(text = err, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
        }

        Text(
            text = stringResource(R.string.ui_goal_window),
            style = MaterialTheme.typography.labelLarge,
            color = StudyColors.TextSecondary,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(GoalDurationPreset.entries, key = { it.name }) { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = {
                        selectedPreset = preset
                        windowError = null
                        durationError = null
                    },
                    label = { Text(preset.label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudyColors.FocusAccentDim,
                        selectedLabelColor = StudyColors.TextPrimary,
                        containerColor = StudyColors.SurfaceElevated,
                        labelColor = StudyColors.TextSecondary,
                    ),
                )
            }
        }

        if (selectedPreset == GoalDurationPreset.CUSTOM_DAYS) {
            OutlinedTextField(
                value = customDaysText,
                onValueChange = {
                    customDaysText = it.filter(Char::isDigit)
                    windowError = null
                    durationError = null
                },
                label = { Text(stringResource(R.string.ui_custom_days_1_365)) },
                singleLine = true,
                isError = windowError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        windowError?.let { err ->
            Text(text = err, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
        }

        if (previewWindow != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudyColors.SurfaceElevated,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isEdit) {
                        stringResource(R.string.ui_date_bounds_from_original_start, previewWindow)
                    } else {
                        stringResource(R.string.ui_date_bounds, previewWindow)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.ui_study_target),
            style = MaterialTheme.typography.labelLarge,
            color = StudyColors.TextSecondary,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(quickHourPresets, key = { it }) { hrs ->
                FilterChip(
                    selected = hoursText == hrs.toString() && (minutesText == "0" || minutesText.isBlank()),
                    onClick = {
                        hoursText = hrs.toString()
                        minutesText = "0"
                        durationError = null
                    },
                    label = { Text(stringResource(R.string.ui_duration_hours, hrs)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudyColors.FocusAccentDim,
                        selectedLabelColor = StudyColors.TextPrimary,
                        containerColor = StudyColors.SurfaceElevated,
                        labelColor = StudyColors.TextSecondary,
                    ),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = hoursText,
                onValueChange = { hoursText = it.filter(Char::isDigit); durationError = null },
                label = { Text(stringResource(R.string.ui_hours)) },
                singleLine = true,
                isError = durationError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = minutesText,
                onValueChange = { minutesText = it.filter(Char::isDigit); durationError = null },
                label = { Text(stringResource(R.string.ui_minutes_0_59)) },
                singleLine = true,
                isError = durationError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        durationError?.let { err ->
            Text(text = err, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.ui_back))
            }
            Button(
                onClick = {
                    onSubmit(selectedSubjectId, hoursText, minutesText, selectedPreset, customDaysText) { result ->
                        when (result) {
                            is GoalMutationResult.Success -> Unit
                            is GoalMutationResult.ValidationFailure -> {
                                subjectError = result.invalid.subjectError
                                windowError = result.invalid.windowError
                                durationError = result.invalid.durationError
                            }
                            is GoalMutationResult.Error -> {
                                durationError = result.message
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1.2f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudyColors.FocusAccent,
                    contentColor = StudyColors.OnFocusAccent,
                ),
            ) {
                Text(if (isEdit) stringResource(R.string.ui_save_goal) else stringResource(R.string.ui_add_goal), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DailyStudyTargetReadout(
    progress: DailyStudyTargetProgress,
    clarifyToday: Boolean = false,
) {
    val targetLabel = formatReadableDuration(progress.targetMinutes.toLong() * 60_000L)
    val doneLabel = formatReadableDuration(progress.completedDurationMs)
    val statusColor = if (progress.isReached) StudyColors.BreakAccent else StudyColors.FocusAccent
    val prefix = if (clarifyToday) stringResource(R.string.ui_today_s_daily_target) else stringResource(R.string.ui_daily_target_2)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (progress.isReached) {
                stringResource(R.string.ui_reached, prefix, doneLabel, targetLabel)
            } else {
                "$prefix · $doneLabel / $targetLabel"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = StudyColors.TextPrimary,
        )
        LinearProgressIndicator(
            progress = { progress.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = statusColor,
            trackColor = StudyColors.SurfaceMuted,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun DailyStudyTargetDialog(
    currentTargetMinutes: Int?,
    onSave: (hoursText: String, minutesText: String, onResult: (DailyTargetValidationResult) -> Unit) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val initHours = ((currentTargetMinutes ?: 60) / 60).toString()
    val initMinutes = ((currentTargetMinutes ?: 60) % 60).toString()
    var hoursText by rememberSaveable { mutableStateOf(initHours) }
    var minutesText by rememberSaveable { mutableStateOf(initMinutes) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val presets = listOf(stringResource(R.string.ui_30m) to 30, stringResource(R.string.ui_1h) to 60, stringResource(R.string.ui_2h) to 120, stringResource(R.string.ui_3h) to 180)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudyColors.SurfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.ui_daily_study_target),
                style = MaterialTheme.typography.titleLarge,
                color = StudyColors.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.ui_counts_all_saved_sessions_today_across_subjects),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets, key = { it.second }) { (label, mins) ->
                        val curTotal = (hoursText.toIntOrNull() ?: 0) * 60 + (minutesText.toIntOrNull() ?: 0)
                        FilterChip(
                            selected = curTotal == mins,
                            onClick = {
                                hoursText = (mins / 60).toString()
                                minutesText = (mins % 60).toString()
                                errorText = null
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudyColors.FocusAccentDim,
                                selectedLabelColor = StudyColors.TextPrimary,
                                containerColor = StudyColors.Surface,
                                labelColor = StudyColors.TextSecondary,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter(Char::isDigit).take(2); errorText = null },
                        label = { Text(stringResource(R.string.ui_hours)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter(Char::isDigit).take(2); errorText = null },
                        label = { Text(stringResource(R.string.ui_min)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                errorText?.let { err ->
                    Text(text = err, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
                }
                if (currentTargetMinutes != null) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.ui_turn_off_daily_target), color = StudyColors.TextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(hoursText, minutesText) { res ->
                        if (res is DailyTargetValidationResult.Invalid) {
                            errorText = res.message
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudyColors.FocusAccent,
                    contentColor = StudyColors.Canvas,
                ),
            ) {
                Text(stringResource(R.string.ui_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
            }
        },
    )
}

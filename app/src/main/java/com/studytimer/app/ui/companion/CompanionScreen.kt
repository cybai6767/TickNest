// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.ui.companion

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studytimer.app.R
import com.studytimer.app.domain.companion.CompanionSummary
import com.studytimer.app.domain.companion.PlanBlockKind
import com.studytimer.app.domain.companion.StudyPlan
import com.studytimer.app.domain.companion.StudyPlanResult
import com.studytimer.app.ui.history.formatReadableDuration
import com.studytimer.app.ui.theme.StudyColors

@Composable
fun CompanionScreen(
    uiState: CompanionUiState,
    onBuildPlan: (availableMinutesText: String, subjectId: String?, sectionCountText: String) -> StudyPlanResult,
    onClearPlan: () -> Unit,
    onOpenFocus: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var minutesText by rememberSaveable { mutableStateOf("60") }
    var selectedSubjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var sectionsText by rememberSaveable { mutableStateOf("") }
    var validationErrors by remember { mutableStateOf<StudyPlanResult.Invalid?>(null) }

    val effectiveSubjectId = selectedSubjectId?.takeIf { id -> uiState.subjects.any { it.id == id } }
    val quickDurations = remember { listOf(25, 45, 60, 90, 120) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudyColors.Canvas)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + honest offline badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.ui_back_to_statistics),
                            tint = StudyColors.TextPrimary,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.ui_study_planner),
                    style = MaterialTheme.typography.headlineSmall,
                    color = StudyColors.TextPrimary,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = StudyColors.SurfaceElevated,
                border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            ) {
                Text(
                    text = if (uiState.isLocalOnly) stringResource(R.string.ui_local_offline) else uiState.providerName,
                    style = MaterialTheme.typography.labelLarge,
                    color = StudyColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // 1. Recent & Weekly Accountability Summary Card
        AccountabilitySummaryCard(
            summary = uiState.summary,
            hasActiveTimer = uiState.hasActiveTimer,
            onOpenFocus = onOpenFocus,
        )

        // 2. Local Study Block Planner Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.ui_plan_a_study_block),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                Text(
                    text = stringResource(R.string.ui_uses_your_active_timing_rhythm_min_to, uiState.effectiveConfig.focusMinutes, uiState.effectiveConfig.shortBreakMinutes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                )

                // Quick time pills
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(quickDurations, key = { it }) { mins ->
                        FilterChip(
                            selected = minutesText == mins.toString(),
                            onClick = {
                                minutesText = mins.toString()
                                validationErrors = validationErrors?.copy(minutesError = null)
                            },
                            label = { Text(stringResource(R.string.ui_short_minutes, mins), maxLines = 1) },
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
                        value = minutesText,
                        onValueChange = { input ->
                            minutesText = input.filter { it.isDigit() }
                            validationErrors = validationErrors?.copy(minutesError = null)
                        },
                        label = { Text(stringResource(R.string.ui_available_min)) },
                        singleLine = true,
                        isError = validationErrors?.minutesError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = sectionsText,
                        onValueChange = { input ->
                            sectionsText = input.filter { it.isDigit() }
                            validationErrors = validationErrors?.copy(sectionsError = null)
                        },
                        label = { Text(stringResource(R.string.ui_sections_opt)) },
                        singleLine = true,
                        isError = validationErrors?.sectionsError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                validationErrors?.minutesError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
                }
                validationErrors?.sectionsError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodyMedium, color = StudyColors.DangerAccent)
                }

                if (uiState.subjects.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.ui_subject_optional),
                        style = MaterialTheme.typography.labelLarge,
                        color = StudyColors.TextSecondary,
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "companion_subject_none") {
                            FilterChip(
                                selected = effectiveSubjectId == null,
                                onClick = { selectedSubjectId = null },
                                label = { Text(stringResource(R.string.ui_none), maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudyColors.FocusAccentDim,
                                    selectedLabelColor = StudyColors.TextPrimary,
                                    containerColor = StudyColors.SurfaceElevated,
                                    labelColor = StudyColors.TextSecondary,
                                ),
                            )
                        }
                        items(uiState.subjects, key = { it.id }) { subject ->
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
                                    containerColor = StudyColors.SurfaceElevated,
                                    labelColor = StudyColors.TextSecondary,
                                ),
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        when (val res = onBuildPlan(minutesText, effectiveSubjectId, sectionsText)) {
                            is StudyPlanResult.Valid -> validationErrors = null
                            is StudyPlanResult.Invalid -> validationErrors = res
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.FocusAccent,
                        contentColor = StudyColors.OnFocusAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_build_local_plan), fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3. Generated Plan Card
        uiState.currentPlan?.let { plan ->
            GeneratedPlanCard(
                plan = plan,
                hasActiveTimer = uiState.hasActiveTimer,
                onClear = onClearPlan,
                onOpenFocus = onOpenFocus,
            )
        }
    }
}

@Composable
private fun AccountabilitySummaryCard(
    summary: CompanionSummary,
    hasActiveTimer: Boolean,
    onOpenFocus: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.ui_recent_weekly_summary),
                style = MaterialTheme.typography.labelLarge,
                color = StudyColors.TextSecondary,
            )
            Text(
                text = summary.headline,
                style = MaterialTheme.typography.titleMedium,
                color = StudyColors.TextPrimary,
            )
            Text(
                text = summary.guidanceText,
                style = MaterialTheme.typography.bodyMedium,
                color = StudyColors.TextSecondary,
            )

            HorizontalDivider(color = StudyColors.BorderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SummaryStatColumn(
                    label = stringResource(R.string.ui_today),
                    value = if (summary.todayDurationMs == 0L) stringResource(R.string.ui_zero_minutes) else formatReadableDuration(summary.todayDurationMs),
                )
                SummaryStatColumn(
                    label = stringResource(R.string.ui_this_week),
                    value = if (summary.thisWeekDurationMs == 0L) stringResource(R.string.ui_zero_minutes) else formatReadableDuration(summary.thisWeekDurationMs),
                )
                SummaryStatColumn(
                    label = stringResource(R.string.ui_active_days),
                    value = "${summary.activeDaysThisWeek}/7",
                )
                SummaryStatColumn(
                    label = stringResource(R.string.ui_last_session),
                    value = when (val d = summary.daysSinceLastSession) {
                        null -> stringResource(R.string.ui_none)
                        0L -> stringResource(R.string.ui_today)
                        1L -> stringResource(R.string.ui_yesterday)
                        else -> stringResource(R.string.ui_days_ago, d)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (hasActiveTimer) {
                        stringResource(R.string.ui_your_active_timer_stays_untouched)
                    } else {
                        stringResource(R.string.ui_ready_when_you_are)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextMuted,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenFocus,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.ui_go_to_focus))
                }
            }
        }
    }
}

@Composable
private fun SummaryStatColumn(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = StudyColors.TextMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = StudyColors.TextPrimary)
    }
}

@Composable
private fun GeneratedPlanCard(
    plan: StudyPlan,
    hasActiveTimer: Boolean,
    onClear: () -> Unit,
    onOpenFocus: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.FocusAccent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_suggested_plan_m, plan.totalMinutes),
                        style = MaterialTheme.typography.titleMedium,
                        color = StudyColors.TextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.ui_plan_summary, plan.focusBlockCount, plan.totalFocusMinutes, plan.totalBreakMinutes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextSecondary,
                    )
                }
                TextButton(onClick = onClear) {
                    Text(stringResource(R.string.ui_clear), color = StudyColors.TextSecondary)
                }
            }

            plan.advisoryNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextMuted,
                )
            }

            HorizontalDivider(color = StudyColors.BorderSubtle)

            plan.blocks.forEach { block ->
                val isFocus = block.kind == PlanBlockKind.FOCUS
                val badgeBg = if (isFocus) StudyColors.FocusAccentDim else StudyColors.BreakAccentDim
                val badgeFg = if (isFocus) StudyColors.FocusAccent else StudyColors.BreakAccent

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBg,
                    ) {
                        Text(
                            text = stringResource(R.string.ui_block_minutes, block.durationMinutes),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${block.index}. ${block.label}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = StudyColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        block.sectionAssignment?.let { section ->
                            Text(
                                text = section,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudyColors.TextSecondary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = StudyColors.BorderSubtle)

            Text(
                text = if (hasActiveTimer) {
                    stringResource(R.string.ui_local_guide_only_opening_focus_keeps_your)
                } else {
                    stringResource(R.string.ui_local_guide_only_opening_focus_keeps_your_2)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = StudyColors.TextMuted,
            )

            OutlinedButton(
                onClick = onOpenFocus,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.ui_open_focus_timer))
            }
        }
    }
}

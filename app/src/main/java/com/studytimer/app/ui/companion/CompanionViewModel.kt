// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.ui.companion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studytimer.app.data.repository.StudyHistoryRepository
import com.studytimer.app.data.repository.TimerRepository
import com.studytimer.app.domain.companion.CompanionGuidanceKind
import com.studytimer.app.domain.companion.CompanionSummary
import com.studytimer.app.domain.companion.CompanionSummaryRequest
import com.studytimer.app.domain.companion.StudyCompanionProvider
import com.studytimer.app.domain.companion.StudyPlan
import com.studytimer.app.domain.companion.StudyPlanRequest
import com.studytimer.app.domain.companion.StudyPlanResult
import com.studytimer.app.domain.model.ActiveTimerState
import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.Subject
import com.studytimer.app.domain.model.TimerConfig
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.model.TimerStatus
import com.studytimer.app.i18n.localized
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private data class CompanionClockContext(
    val wallClockMs: Long,
    val zoneId: ZoneId,
)

data class CompanionUiState(
    val providerName: String = localized("Local Study Planner", "本地学习计划"),
    val isLocalOnly: Boolean = true,
    val subjects: List<Subject> = emptyList(),
    val effectiveConfig: TimerConfig = TimerConfig.CLASSIC_DEFAULT,
    val hasActiveTimer: Boolean = false,
    val summary: CompanionSummary = CompanionSummary(
        guidanceKind = CompanionGuidanceKind.EMPTY_HISTORY,
        headline = localized("No study sessions recorded yet", "还没有学习记录"),
        guidanceText = localized("Start a single 25-minute block on Focus or build a local plan below.", "先专注 25 分钟，或在下方安排学习计划。"),
        todayDurationMs = 0L,
        thisWeekDurationMs = 0L,
        thisWeekActualMinutes = 0,
        thisWeekSessionCount = 0,
        activeDaysThisWeek = 0,
        averageWeekSessionMs = 0L,
        topSubjectName = null,
        daysSinceLastSession = null,
    ),
    val currentPlan: StudyPlan? = null,
)

class CompanionViewModel(
    private val historyRepository: StudyHistoryRepository,
    private val timerRepository: TimerRepository,
    private val provider: StudyCompanionProvider,
) : ViewModel() {

    private val clockContextFlow = MutableStateFlow(currentClockContext())
    private val currentPlanEntryFlow = MutableStateFlow<Pair<String?, StudyPlan>?>(null)

    val uiState: StateFlow<CompanionUiState> = combine(
        historyRepository.sessionsFlow,
        historyRepository.subjectsFlow,
        timerRepository.preferencesSnapshotFlow,
        timerRepository.activeTimerStateFlow,
        clockContextFlow,
        currentPlanEntryFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val sessions = values[0] as List<StudySession>
        @Suppress("UNCHECKED_CAST")
        val subjects = values[1] as List<Subject>
        val prefs = values[2] as TimerPreferencesSnapshot
        val activeTimer = values[3] as ActiveTimerState
        val clockCtx = values[4] as CompanionClockContext
        @Suppress("UNCHECKED_CAST")
        val planEntry = values[5] as Pair<String?, StudyPlan>?
        val plan = if (planEntry != null) {
            val (planSubjectId, candidatePlan) = planEntry
            if (planSubjectId != null && subjects.none { it.id == planSubjectId }) {
                currentPlanEntryFlow.value = null
                null
            } else {
                candidatePlan
            }
        } else {
            null
        }

        val summary = provider.summarizeHistory(
            CompanionSummaryRequest(
                sessions = sessions,
                subjects = subjects,
                nowWallMs = clockCtx.wallClockMs,
                zoneId = clockCtx.zoneId,
            )
        )

        CompanionUiState(
            providerName = provider.providerName,
            isLocalOnly = provider.isLocalOnly,
            subjects = subjects,
            effectiveConfig = prefs.effectiveConfig,
            hasActiveTimer = activeTimer.status != TimerStatus.IDLE,
            summary = summary,
            currentPlan = plan,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CompanionUiState(
            providerName = provider.providerName,
            isLocalOnly = provider.isLocalOnly,
        ),
    )

    fun refreshClockContext() {
        clockContextFlow.value = currentClockContext()
    }

    fun buildPlan(
        availableMinutesText: String,
        subjectId: String?,
        sectionCountText: String,
    ): StudyPlanResult {
        val current = uiState.value
        val subjectName = subjectId?.let { id -> current.subjects.firstOrNull { it.id == id }?.name }
        val result = provider.buildStudyPlan(
            StudyPlanRequest(
                availableMinutesText = availableMinutesText,
                subjectName = subjectName,
                sectionCountText = sectionCountText,
                preferredConfig = current.effectiveConfig,
            )
        )
        if (result is StudyPlanResult.Valid) {
            val validSubId = subjectId?.takeIf { id -> current.subjects.any { it.id == id } }
            currentPlanEntryFlow.value = validSubId to result.plan
        }
        return result
    }

    fun clearPlan() {
        currentPlanEntryFlow.value = null
    }

    private fun currentClockContext(): CompanionClockContext = CompanionClockContext(
        wallClockMs = historyRepository.clockProvider.sample().wallClockMs,
        zoneId = ZoneId.systemDefault(),
    )

    companion object {
        fun factory(
            historyRepository: StudyHistoryRepository,
            timerRepository: TimerRepository,
            provider: StudyCompanionProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CompanionViewModel(
                    historyRepository = historyRepository,
                    timerRepository = timerRepository,
                    provider = provider,
                ) as T
        }
    }
}

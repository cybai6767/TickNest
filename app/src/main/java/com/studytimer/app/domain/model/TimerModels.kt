// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.model

enum class TimerMode {
    POMODORO,
    CUSTOM_COUNTDOWN,
    STOPWATCH,
}

enum class TimerPhase {
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK,
    CUSTOM_COUNTDOWN,
    STOPWATCH,
}

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
}

enum class CompletionStatus {
    COMPLETED,
    FINISHED_EARLY,
}

enum class RecoveryNotice {
    NONE,
    CLOCK_SKEW_PAUSED,
}

data class ClockSample(
    val elapsedRealtimeMs: Long,
    val wallClockMs: Long,
    val bootCount: Int?,
)

data class TimerPolicy(
    val focusDurationMs: Long = 25L * 60L * 1000L,
    val shortBreakDurationMs: Long = 5L * 60L * 1000L,
    val longBreakDurationMs: Long = 15L * 60L * 1000L,
    val longBreakInterval: Int = 4,
    val customCountdownDurationMs: Long = 30L * 60L * 1000L,
    val autoStartBreak: Boolean = false,
    val autoStartNextFocus: Boolean = false,
    val autoStartLiveGraceMs: Long = 5_000L,
) {
    fun durationFor(phase: TimerPhase): Long = when (phase) {
        TimerPhase.FOCUS -> focusDurationMs
        TimerPhase.SHORT_BREAK -> shortBreakDurationMs
        TimerPhase.LONG_BREAK -> longBreakDurationMs
        TimerPhase.CUSTOM_COUNTDOWN -> customCountdownDurationMs
        TimerPhase.STOPWATCH -> 0L
    }
}

data class ActiveTimerState(
    val mode: TimerMode,
    val phase: TimerPhase,
    val status: TimerStatus,
    val segmentId: String?,
    val generation: Long,
    val plannedDurationMs: Long,
    val remainingAtAnchorMs: Long,
    val accumulatedElapsedMs: Long,
    val anchorElapsedRealtimeMs: Long,
    val anchorWallClockMs: Long,
    val anchorBootCount: Int?,
    val startedWallClockMs: Long?,
    val completedFocusCountInCycle: Int,
    val recoveryNotice: RecoveryNotice,
    val subjectId: String? = null,
) {
    companion object {
        fun initial(
            mode: TimerMode = TimerMode.STOPWATCH,
            policy: TimerPolicy = TimerPolicy(),
        ): ActiveTimerState {
            val phase = defaultPhaseFor(mode)
            val planned = policy.durationFor(phase)
            return ActiveTimerState(
                mode = mode,
                phase = phase,
                status = TimerStatus.IDLE,
                segmentId = null,
                generation = 0L,
                plannedDurationMs = planned,
                remainingAtAnchorMs = planned,
                accumulatedElapsedMs = 0L,
                anchorElapsedRealtimeMs = 0L,
                anchorWallClockMs = 0L,
                anchorBootCount = null,
                startedWallClockMs = null,
                completedFocusCountInCycle = 0,
                recoveryNotice = RecoveryNotice.NONE,
            )
        }

        fun defaultPhaseFor(mode: TimerMode): TimerPhase = when (mode) {
            TimerMode.POMODORO -> TimerPhase.FOCUS
            TimerMode.CUSTOM_COUNTDOWN -> TimerPhase.CUSTOM_COUNTDOWN
            TimerMode.STOPWATCH -> TimerPhase.STOPWATCH
        }
    }
}

data class CompletionDraft(
    val completionId: String,
    val mode: TimerMode,
    val phase: TimerPhase,
    val completionStatus: CompletionStatus,
    val startedAtWallMs: Long,
    val endedAtWallMs: Long,
    val plannedDurationMs: Long,
    val actualDurationMs: Long,
    val createdAtWallMs: Long,
    val subjectId: String? = null,
)

data class StudySession(
    val id: String,
    val mode: TimerMode,
    val completionStatus: CompletionStatus,
    val startedAtWallMs: Long,
    val endedAtWallMs: Long,
    val plannedDurationMs: Long,
    val durationMs: Long,
    val subjectId: String?,
    val topic: String?,
    val notes: String?,
    val isManualEntry: Boolean = false,
)

data class Subject(
    val id: String,
    val name: String,
    val colorHex: Long,
    val createdAtWallMs: Long,
)

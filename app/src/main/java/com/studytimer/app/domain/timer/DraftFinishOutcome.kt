package com.studytimer.app.domain.timer

import com.studytimer.app.domain.model.ActiveTimerState
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPhase
import com.studytimer.app.domain.model.TimerStatus

/**
 * Snapshot identifying the exact active or paused timer the user pressed an action against.
 *
 * Uses `(mode, phase, generation, segmentId)` rather than `segmentId` alone because count-up
 * Focus (`TimerMode.STOPWATCH`) can validly be `PAUSED` with `segmentId == null` after returning
 * from a manual timed break.
 */
data class TimerActionTarget(
    val mode: TimerMode,
    val phase: TimerPhase,
    val generation: Long,
    val segmentId: String?,
) {
    fun matches(state: ActiveTimerState): Boolean =
        state.status != TimerStatus.IDLE &&
            state.mode == mode &&
            state.phase == phase &&
            state.generation == generation &&
            state.segmentId == segmentId

    companion object {
        fun fromState(state: ActiveTimerState): TimerActionTarget? =
            if (state.status == TimerStatus.IDLE) {
                null
            } else {
                TimerActionTarget(
                    mode = state.mode,
                    phase = state.phase,
                    generation = state.generation,
                    segmentId = state.segmentId,
                )
            }
    }
}

/**
 * Resolves the exact newly created completion draft ID for an explicit Finish & Save action.
 *
 * Returns a non-null `completionId` ONLY when:
 * - the timer was actively running or paused in a study phase (never IDLE, never a break phase),
 * - the command emitted a [EngineEffect.PersistDraft] for that segment, AND
 * - the database freshly inserted that draft (`wasDraftInserted == true`), preventing transition
 *   races, zero-elapsed finishes, or preexisting inbox drafts from opening the editor falsely.
 */
fun resolveExplicitSaveDraftId(
    previousState: ActiveTimerState,
    effects: List<EngineEffect>,
    wasDraftInserted: Boolean,
): String? {
    if (!wasDraftInserted) return null
    if (previousState.status == TimerStatus.IDLE) return null
    if (previousState.phase == TimerPhase.SHORT_BREAK || previousState.phase == TimerPhase.LONG_BREAK) {
        return null
    }
    val draft = effects.filterIsInstance<EngineEffect.PersistDraft>().singleOrNull()?.draft
        ?: return null
    return draft.completionId
}

// A finish tap at the deadline may already have produced a natural alert.
internal fun shouldPlayManualFinish(
    command: TimerCommand,
    createdDraftId: String?,
    effects: List<EngineEffect>,
): Boolean = createdDraftId != null &&
    (command is TimerCommand.FinishStudy || command == TimerCommand.FinishEarly) &&
    effects.none { it is EngineEffect.ShowCompletionNotification }

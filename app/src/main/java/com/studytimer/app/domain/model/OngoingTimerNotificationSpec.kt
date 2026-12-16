// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.model

import com.studytimer.app.domain.timer.TimerActionTarget
import com.studytimer.app.domain.timer.TimerEngine
import com.studytimer.app.domain.validation.TimerPresetValidator
import com.studytimer.app.i18n.localized
import java.util.Locale

enum class OngoingNotificationAction {
    PAUSE,
    RESUME,
    FINISH,
}

data class OngoingTimerNotificationSpec(
    val title: String,
    val statusText: String,
    val useChronometer: Boolean,
    val chronometerCountDown: Boolean,
    val chronometerBaseWallMs: Long,
    val actions: List<OngoingNotificationAction>,
    val target: TimerActionTarget,
    val progress: TimerProgress?,
    val hasSubject: Boolean,
)

/** Each length is in milliseconds. The clock advances only within the active segment. */
data class TimerProgress(
    val lengths: List<Int>,
    val segment: Int,
    val endElapsedMs: Long,
) {
    fun valueAt(elapsedMs: Long): Int {
        val length = lengths[segment]
        val remaining = (endElapsedMs - elapsedMs).coerceIn(0L, length.toLong())
        return lengths.take(segment).sum() + length - remaining.toInt()
    }
}

/**
 * Pure Kotlin projection from persisted [ActiveTimerState] + [ClockSample] into a quiet,
 * ongoing notification specification.
 *
 * - Returns `null` when [TimerStatus.IDLE] so any active ongoing notification is cleared.
 * - Uses OS-driven chronometer timestamps (`nowWallMs +/- remaining/elapsed`) while RUNNING so
 *   the displayed clock advances even without progress bar refreshes.
 * - Exposes `Pause` while RUNNING, `Resume` while PAUSED, and `Finish` strictly on study phases
 *   (`STOPWATCH`, `FOCUS`, `CUSTOM_COUNTDOWN`) — never on breaks.
 * - Embeds the exact [TimerActionTarget] so stale taps from an older phase/generation are safely
 *   ignored.
 */
object OngoingTimerNotificationResolver {

    fun resolve(
        state: ActiveTimerState,
        sample: ClockSample,
        policy: TimerPolicy = TimerPolicy(),
        subjectName: String? = null,
    ): OngoingTimerNotificationSpec? {
        if (state.status == TimerStatus.IDLE) return null
        val target = TimerActionTarget.fromState(state) ?: return null

        val isStudyPhase = state.phase == TimerPhase.STOPWATCH ||
            state.phase == TimerPhase.FOCUS ||
            state.phase == TimerPhase.CUSTOM_COUNTDOWN

        val title = when (state.mode) {
            TimerMode.STOPWATCH -> when (state.phase) {
                TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> localized("Focus · Break", "正计时 · 休息")
                else -> localized("Focus", "正计时")
            }
            TimerMode.POMODORO -> when (state.phase) {
                TimerPhase.FOCUS -> localized("Pomodoro · Focus", "番茄钟 · 专注")
                TimerPhase.SHORT_BREAK -> localized("Pomodoro · Short Break", "番茄钟 · 短休息")
                TimerPhase.LONG_BREAK -> localized("Pomodoro · Long Break", "番茄钟 · 长休息")
                else -> localized("Pomodoro", "番茄钟")
            }
            TimerMode.CUSTOM_COUNTDOWN -> when (state.phase) {
                TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> localized("Countdown · Break", "倒计时 · 休息")
                else -> localized("Countdown", "倒计时")
            }
        }

        val isCountUp = state.phase == TimerPhase.STOPWATCH
        val display = TimerEngine().computeDisplay(state, sample, policy)
        val running = state.status == TimerStatus.RUNNING
        val subject = subjectName?.trim()?.takeIf { it.isNotEmpty() }
        val rounds = policy.longBreakInterval.coerceIn(1, TimerPresetValidator.MAX_LONG_BREAK_INTERVAL)
        val round = when (state.phase) {
            TimerPhase.FOCUS -> state.completedFocusCountInCycle + 1
            TimerPhase.LONG_BREAK -> rounds
            else -> state.completedFocusCountInCycle
        }.coerceIn(1, rounds)
        val pomodoro = state.mode == TimerMode.POMODORO
        val progress = if (running && !isCountUp && display.displayMs > 0L) {
            val segment = if (pomodoro) (round - 1) * 2 + (if (isStudyPhase) 0 else 1) else 0
            val count = if (pomodoro) rounds * 2 else 1
            val lengths = List(count) { index ->
                // Changing a preset mid-session must not resize the active segment.
                val ms = when {
                    index == segment -> state.plannedDurationMs
                    index % 2 == 0 -> policy.focusDurationMs
                    index == count - 1 -> policy.longBreakDurationMs
                    else -> policy.shortBreakDurationMs
                }
                ms.coerceIn(1L, (Int.MAX_VALUE / count).toLong()).toInt()
            }
            TimerProgress(lengths, segment, sample.elapsedRealtimeMs + display.displayMs)
        } else null

        val chronometerBaseWallMs = if (isCountUp) {
            sample.wallClockMs - display.displayMs
        } else {
            sample.wallClockMs + display.displayMs
        }

        val statusText = when {
            !running -> localized("Paused · ${formatClock(display.displayMs)}", "已暂停 · ${formatClock(display.displayMs)}")
            pomodoro -> {
                val next = when {
                    !isStudyPhase -> TimerPhase.FOCUS
                    round == rounds -> TimerPhase.LONG_BREAK
                    else -> TimerPhase.SHORT_BREAK
                }
                val nextLabel = when (next) {
                    TimerPhase.LONG_BREAK -> localized("Long break", "长休息")
                    TimerPhase.SHORT_BREAK -> localized("Short break", "短休息")
                    else -> localized("Focus", "专注")
                }
                val duration = formatClock(policy.durationFor(next))
                localized("Round $round/$rounds · Next: $nextLabel $duration", "第 $round/$rounds 轮 · 接下来$nextLabel $duration")
            }
            isStudyPhase -> localized("In progress", "学习中")
            else -> localized("Break in progress", "休息中")
        }

        val actions = buildList {
            if (running) add(OngoingNotificationAction.PAUSE) else add(OngoingNotificationAction.RESUME)
            if (isStudyPhase) add(OngoingNotificationAction.FINISH)
        }

        return OngoingTimerNotificationSpec(
            title = if (subject == null) title else "$subject · $title",
            hasSubject = subject != null,
            progress = progress,
            statusText = statusText,
            useChronometer = running,
            chronometerCountDown = !isCountUp,
            chronometerBaseWallMs = chronometerBaseWallMs,
            actions = actions,
            target = target,
        )
    }

    private fun formatClock(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Produces a unique `Intent.data` URI keyed by `(action, mode, phase, generation, segmentId)`
     * so Android's `PendingIntent` pool (`Intent.filterEquals`, which ignores extras) never reuses
     * or overwrites an earlier notification action's target across sessions or phases.
     */
    fun actionDataUriString(
        action: OngoingNotificationAction,
        target: TimerActionTarget,
    ): String {
        val seg = target.segmentId?.takeIf { it.isNotBlank() } ?: "none"
        return "zaman-timer://action/${action.name}/${target.mode.name}/${target.phase.name}/${target.generation}/$seg"
    }
}

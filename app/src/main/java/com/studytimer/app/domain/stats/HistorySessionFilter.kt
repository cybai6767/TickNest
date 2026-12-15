// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.stats

import com.studytimer.app.domain.model.StudySession
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.i18n.localized

enum class HistoryModeFilter(
    private val english: String,
    private val chinese: String,
) {
    ALL("All", "全部"),
    FOCUS("Focus", "正计时"),
    POMODORO("Pomodoro", "番茄钟"),
    COUNTDOWN("Countdown", "倒计时"),
    MANUAL("Manual", "手动补录");

    val label: String get() = localized(english, chinese)
}

/**
 * Pure Kotlin session source/mode badge labeling and history filtering.
 * Keeps manual entries distinct from timed Countdown sessions.
 */
object HistorySessionFilter {

    fun badgeLabelFor(session: StudySession): String = when {
        session.isManualEntry -> localized("Manual", "手动补录")
        session.mode == TimerMode.STOPWATCH -> localized("Focus", "正计时")
        session.mode == TimerMode.POMODORO -> localized("Pomodoro", "番茄钟")
        session.mode == TimerMode.CUSTOM_COUNTDOWN -> localized("Countdown", "倒计时")
        else -> localized("Focus", "正计时")
    }

    fun filter(
        sessions: List<StudySession>,
        modeFilter: HistoryModeFilter,
    ): List<StudySession> = when (modeFilter) {
        HistoryModeFilter.ALL -> sessions
        HistoryModeFilter.FOCUS -> sessions.filter { !it.isManualEntry && it.mode == TimerMode.STOPWATCH }
        HistoryModeFilter.POMODORO -> sessions.filter { !it.isManualEntry && it.mode == TimerMode.POMODORO }
        HistoryModeFilter.COUNTDOWN -> sessions.filter { !it.isManualEntry && it.mode == TimerMode.CUSTOM_COUNTDOWN }
        HistoryModeFilter.MANUAL -> sessions.filter { it.isManualEntry }
    }
}

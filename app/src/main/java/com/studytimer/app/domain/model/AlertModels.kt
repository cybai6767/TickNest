// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.model

import com.studytimer.app.i18n.localized

enum class CompletionSound(
    private val english: String,
    private val chinese: String,
) {
    SYSTEM_DEFAULT("Phone default", "系统默认"),
    GENTLE_CHIME("Chime", "清脆铃声"),
    SOFT_BELL("Soft Bell", "轻柔铃声"),
    CUSTOM("Custom", "自定义"),
    SILENT("Silent", "静音");

    val label: String get() = localized(english, chinese)

    companion object {
        fun fromStored(raw: String?): CompletionSound =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM_DEFAULT
    }
}

internal enum class TimerCue { STUDY_END, BREAK_START, BREAK_END }

internal fun AlertSettings.forCue(cue: TimerCue): AlertSettings = when (cue) {
    TimerCue.STUDY_END -> this
    TimerCue.BREAK_START -> copy(completionSound = breakStartSound.completionSound(completionSound))
    TimerCue.BREAK_END -> copy(completionSound = breakEndSound.completionSound(completionSound))
}

// A study completion and an automatic break start are one transition.
internal fun AlertSettings.forCompletion(phase: TimerPhase, breakStarted: Boolean): AlertSettings = when {
    phase.isBreak() -> forCue(TimerCue.BREAK_END)
    breakStarted && completionSound == CompletionSound.SILENT -> forCue(TimerCue.BREAK_START)
    else -> forCue(TimerCue.STUDY_END)
}

internal data class ForegroundCue(val sound: Boolean, val vibration: Boolean)

internal fun AlertSettings.foregroundCue(
    interruptionsAllowed: Boolean,
    phoneAllowsSound: Boolean,
    phoneAllowsVibration: Boolean,
): ForegroundCue = ForegroundCue(
    sound = interruptionsAllowed && phoneAllowsSound && completionSound != CompletionSound.SILENT,
    vibration = interruptionsAllowed && phoneAllowsVibration && vibrationEnabled,
)

enum class BreakSound(
    private val english: String,
    private val chinese: String,
) {
    DEFAULT("Same as study ends", "与学习结束时相同"),
    SILENT("Silent", "静音"),
    CHIME("Chime", "清脆铃声"),
    BELL("Soft bell", "轻柔铃声");

    val label: String get() = localized(english, chinese)

    fun completionSound(default: CompletionSound): CompletionSound = when (this) {
        DEFAULT -> default
        SILENT -> CompletionSound.SILENT
        CHIME -> CompletionSound.GENTLE_CHIME
        BELL -> CompletionSound.SOFT_BELL
    }

    companion object {
        fun fromStored(value: String?, default: BreakSound): BreakSound =
            entries.firstOrNull { it.name == value } ?: default
    }
}

fun TimerPhase.isBreak(): Boolean = this == TimerPhase.SHORT_BREAK || this == TimerPhase.LONG_BREAK

fun didStartBreak(previous: ActiveTimerState, next: ActiveTimerState): Boolean =
    next.phase.isBreak() && next.status == TimerStatus.RUNNING &&
        (next.phase != previous.phase || previous.status == TimerStatus.IDLE)

data class StudyAudioSettings(
    val trackId: String? = null,
    val trackName: String? = null,
    val enabled: Boolean = false,
    val volumePercent: Int = 30,
) {
    fun shouldPlay(status: TimerStatus, phase: TimerPhase): Boolean =
        enabled && trackId != null && status == TimerStatus.RUNNING && !phase.isBreak()
}

// Older imports could save a track without ever writing the switch.
internal fun studyAudioEnabled(trackId: String?, saved: Boolean?): Boolean =
    !trackId.isNullOrBlank() && saved != false

data class AlertSettings(
    val completionSound: CompletionSound = CompletionSound.SYSTEM_DEFAULT,
    val vibrationEnabled: Boolean = true,
    val customSoundFileName: String? = null,
    val customSoundDisplayName: String? = null,
    val customSoundRevision: Long = 0L,
    val breakStartSound: BreakSound = BreakSound.SILENT,
    val breakEndSound: BreakSound = BreakSound.DEFAULT,
    val studyAudio: StudyAudioSettings = StudyAudioSettings(),
) {
    val hasCustomSound: Boolean
        get() = !customSoundFileName.isNullOrBlank() && customSoundRevision > 0L
}

data class NotificationChannelSpec(
    val channelId: String,
    val name: String,
    val description: String,
    val sound: CompletionSound,
    val vibrationEnabled: Boolean,
    val highPriority: Boolean,
    val customSoundFileName: String? = null,
)

/**
 * Maps each (sound, vibration) pair to an immutable, stable Android NotificationChannel ID.
 * - Preserves the Slice 1 `"timer_completions"` and all built-in channel IDs untouched so upgrades
 *   retain prior channel settings and user overrides.
 * - Uses revisioned channel IDs (`timer_completions_custom_v{rev}_vib|_novib`) for user-imported
 *   local sounds because Android NotificationChannel sounds are immutable once created.
 * - Falls back safely to `SYSTEM_DEFAULT` if `CUSTOM` is selected without an imported file so
 *   visual completion notifications never fail.
 */
object AlertChannelResolver {
    const val DEFAULT_CHANNEL_ID = "timer_completions"
    const val ONGOING_TIMER_CHANNEL_ID = "timer_ongoing_status"

    fun customChannelId(revision: Long, vibrationEnabled: Boolean): String =
        if (vibrationEnabled) {
            "timer_completions_custom_v${revision}_vib"
        } else {
            "timer_completions_custom_v${revision}_novib"
        }

    fun resolve(settings: AlertSettings): NotificationChannelSpec {
        val vib = settings.vibrationEnabled
        val effectiveSound = if (settings.completionSound == CompletionSound.CUSTOM && !settings.hasCustomSound) {
            CompletionSound.SYSTEM_DEFAULT
        } else {
            settings.completionSound
        }
        val channelId = when (effectiveSound) {
            CompletionSound.SYSTEM_DEFAULT -> if (vib) DEFAULT_CHANNEL_ID else "timer_completions_default_novib"
            CompletionSound.GENTLE_CHIME -> if (vib) "timer_completions_chime_vib" else "timer_completions_chime_novib"
            CompletionSound.SOFT_BELL -> if (vib) "timer_completions_bell_vib" else "timer_completions_bell_novib"
            CompletionSound.CUSTOM -> customChannelId(settings.customSoundRevision, vib)
            CompletionSound.SILENT -> if (vib) "timer_completions_silent_vib" else "timer_completions_silent_novib"
        }
        val customLabel = settings.customSoundDisplayName?.takeIf { it.isNotBlank() } ?: localized("Custom", "自定义")
        val name = when {
            effectiveSound == CompletionSound.SYSTEM_DEFAULT && vib ->
                localized("Timer Completions", "计时结束")
            effectiveSound == CompletionSound.SILENT && !vib ->
                localized("Timer Completions (Silent)", "计时结束（静音）")
            effectiveSound == CompletionSound.CUSTOM -> {
                val vibLabel = if (vib) localized("Vibrate", "振动") else localized("No Vibrate", "不振动")
                localized("Timer Completions ($customLabel, $vibLabel)", "计时结束（${customLabel}，${vibLabel}）")
            }
            else -> {
                val vibLabel = if (vib) localized("Vibrate", "振动") else localized("No Vibrate", "不振动")
                localized("Timer Completions (${effectiveSound.label}, $vibLabel)", "计时结束（${effectiveSound.label}，${vibLabel}）")
            }
        }
        val description = when {
            effectiveSound == CompletionSound.SILENT && !vib ->
                localized("Visual completion alerts without sound or vibration.", "计时结束时仅显示通知。")
            effectiveSound == CompletionSound.SILENT ->
                localized("Silent completion alerts with vibration.", "计时结束时仅振动。")
            effectiveSound == CompletionSound.CUSTOM && vib ->
                localized("Completion alerts with custom sound ($customLabel) and vibration.", "计时结束时播放自定义提示音（${customLabel}）并振动。")
            effectiveSound == CompletionSound.CUSTOM ->
                localized("Completion alerts with custom sound ($customLabel) without vibration.", "计时结束时播放自定义提示音（${customLabel}），不振动。")
            vib ->
                localized("Completion alerts with ${effectiveSound.label.lowercase()} sound and vibration.", "计时结束时播放${effectiveSound.label.lowercase()}并振动。")
            else ->
                localized("Completion alerts with ${effectiveSound.label.lowercase()} sound without vibration.", "计时结束时播放${effectiveSound.label.lowercase()}，不振动。")
        }
        val highPriority = effectiveSound != CompletionSound.SILENT || vib
        return NotificationChannelSpec(
            channelId = channelId,
            name = name,
            description = description,
            sound = effectiveSound,
            vibrationEnabled = vib,
            highPriority = highPriority,
            customSoundFileName = if (effectiveSound == CompletionSound.CUSTOM) settings.customSoundFileName else null,
        )
    }

    /**
     * Returns a stable named `android.resource://<pkg>/raw/<name>` URI string for bundled tones
     * (never numeric `R.raw.*` IDs, which AAPT can reassign across APK updates).
     */
    fun bundledSoundUriString(packageName: String, sound: CompletionSound): String? = when (sound) {
        CompletionSound.GENTLE_CHIME -> "android.resource://$packageName/raw/chime_gentle"
        CompletionSound.SOFT_BELL -> "android.resource://$packageName/raw/bell_soft"
        CompletionSound.SYSTEM_DEFAULT, CompletionSound.CUSTOM, CompletionSound.SILENT -> null
    }
}

package com.studytimer.app.data.os

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import com.studytimer.app.StudyTimerApplication
import com.studytimer.app.domain.model.AlertSettings
import com.studytimer.app.domain.model.CompletionSound
import com.studytimer.app.domain.model.foregroundCue
import com.studytimer.app.i18n.localized

internal class ForegroundTimerAlerts(private val context: Context) {
    private val player = AlertSoundPreviewPlayer(context)

    fun isActive(): Boolean =
        (context.applicationContext as StudyTimerApplication).timerUiResumed &&
            context.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false

    fun stop() = player.stop()

    // On the main thread. The in-app cue is independent of notification permission.
    fun play(settings: AlertSettings, testing: Boolean = false) {
        player.stop()
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val mode = audio.ringerMode
        val allowed = context.getSystemService(NotificationManager::class.java)
            ?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        val cue = settings.foregroundCue(
            interruptionsAllowed = allowed,
            phoneAllowsSound = mode == AudioManager.RINGER_MODE_NORMAL &&
                audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) > 0 &&
                !audio.isStreamMute(AudioManager.STREAM_NOTIFICATION),
            phoneAllowsVibration = mode == AudioManager.RINGER_MODE_NORMAL || mode == AudioManager.RINGER_MODE_VIBRATE,
        )
        if (cue.vibration) {
            val started = runCatching { vibrate() }.getOrDefault(false)
            if (testing && !started) message(localized("Vibration unavailable.", "当前设备无法振动。"))
        }
        if (cue.sound) {
            player.playTimerCue(settings.completionSound, settings.customSoundFileName, ::message)
        } else if (testing) {
            message(when {
                !allowed -> localized("Do Not Disturb is on.", "勿扰模式已开启。")
                mode == AudioManager.RINGER_MODE_SILENT -> localized("Phone is silent.", "手机处于静音模式。")
                settings.completionSound == CompletionSound.SILENT ->
                    localized("This tone is set to silent.", "此项提示音已设为静音。")
                else -> localized("Check ringer mode and notification volume.", "请检查响铃模式和通知音量。")
            })
        }
    }

    private fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    @Suppress("DEPRECATION")
    private fun vibrate(): Boolean {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return false
        val effect = VibrationEffect.createWaveform(timerVibrationPattern(), -1)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_NOTIFICATION).build())
        } else {
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        }
        return true
    }
}

internal fun timerVibrationPattern() = longArrayOf(0L, 250L, 120L, 250L)

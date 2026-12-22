// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.data.os

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.IBinder
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.studytimer.app.MainActivity
import com.studytimer.app.R
import com.studytimer.app.StudyTimerApplication
import com.studytimer.app.domain.model.TimerStatus
import com.studytimer.app.i18n.localized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Runs only after the user turns on a local loop during a study session. */
class StudyAudioService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager by lazy { getSystemService(AudioManager::class.java) }
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(audioAttributes)
        .setWillPauseWhenDucked(true)
        .setAcceptsDelayedFocusGain(true)
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> {
                    hasFocus = true
                    focusSuspended = false
                    syncPlayback()
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    hasFocus = false
                    focusSuspended = true
                    pausePlayer()
                }
                else -> {
                    focusSuspended = true
                    pausePlayer()
                }
            }
        }
        .build()

    private var player: MediaPlayer? = null
    private var prepared = false
    private var playingRequested = false
    private var hasFocus = false
    private var focusSuspended = false
    private var volume = 0.3f
    private var trackId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as StudyTimerApplication
        scope.launch {
            combine(app.timerRepository.activeTimerStateFlow, app.preferencesRepository.alertSettingsFlow) { timer, alerts ->
                timer to alerts.studyAudio
            }.collect { (timer, audio) ->
                if (!audio.enabled || audio.trackId == null || timer.status == TimerStatus.IDLE) {
                    stopSelf()
                    return@collect
                }
                playingRequested = audio.shouldPlay(timer.status, timer.phase)
                if (trackId != audio.trackId) loadTrack(audio.trackId)
                volume = audio.volumePercent / 100f
                if (prepared) player?.setVolume(volume, volume)
                syncPlayback()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, channelName, NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, StudyAudioService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        startForeground(
            NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_ticknest_silhouette)
                .setContentTitle(localized("TickNest background audio", "时巢背景音"))
                .setContentText(localized("Plays during study time", "学习时播放"))
                .setContentIntent(open)
                .addAction(0, localized("Turn off", "关闭"), stop)
                .setSilent(true)
                .setOngoing(true)
                .build(),
        )
        if (intent?.action == STOP) {
            playingRequested = false
            syncPlayback()
            scope.launch {
                (application as StudyTimerApplication).preferencesRepository.setStudyAudioEnabled(false)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun loadTrack(id: String) {
        player?.release()
        prepared = false
        trackId = id
        val media = MediaPlayer()
        player = media
        try {
            media.setAudioAttributes(audioAttributes)
            media.setDataSource(StudyAudioStorage.trackFile(this, id).absolutePath)
            media.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            media.isLooping = true
            media.setOnPreparedListener {
                if (player === it) {
                    prepared = true
                    it.setVolume(volume, volume)
                    syncPlayback()
                }
            }
            media.setOnErrorListener { failed, _, _ ->
                if (player === failed) playbackFailed()
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            playbackFailed()
        }
    }

    private fun playbackFailed() {
        prepared = false
        playingRequested = false
        Toast.makeText(this, localized("Can't play the study audio. Import the file again.",
            "学习背景音无法播放，请重新导入音频。"), Toast.LENGTH_LONG).show()
        stopSelf()
    }

    private fun pausePlayer() {
        if (prepared && player?.isPlaying == true) player?.pause()
    }

    private fun syncPlayback() {
        if (!playingRequested) {
            pausePlayer()
            manager.abandonAudioFocusRequest(focusRequest)
            hasFocus = false
            focusSuspended = false
        } else if (prepared && !focusSuspended) {
            if (!hasFocus) {
                when (manager.requestAudioFocus(focusRequest)) {
                    AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> hasFocus = true
                    AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> focusSuspended = true
                    else -> Toast.makeText(this, localized("Audio is unavailable. Pause and resume to retry.",
                        "暂时无法获取音频焦点，暂停后继续可重试。"), Toast.LENGTH_SHORT).show()
                }
            }
            if (hasFocus) runCatching {
                if (player?.isPlaying == false) player?.start()
            }.onFailure { playbackFailed() }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        manager.abandonAudioFocusRequest(focusRequest)
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        internal const val CHANNEL_ID = "zaman_study_audio"
        internal val channelName get() = localized("Study background audio", "学习背景音")
        private const val NOTIFICATION_ID = 3351
        private const val STOP = "com.studytimer.app.stop_study_audio"
    }
}

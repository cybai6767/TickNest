// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.data.os

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.studytimer.app.MainActivity
import com.studytimer.app.R
import com.studytimer.app.domain.model.ActiveTimerState
import com.studytimer.app.domain.model.AlertChannelResolver
import com.studytimer.app.domain.model.AlertSettings
import com.studytimer.app.domain.model.ClockSample
import com.studytimer.app.domain.model.CompletionSound
import com.studytimer.app.domain.model.NotificationChannelSpec
import com.studytimer.app.domain.model.OngoingNotificationAction
import com.studytimer.app.domain.model.OngoingTimerNotificationResolver
import com.studytimer.app.domain.model.TimerPhase
import com.studytimer.app.domain.model.TimerPolicy
import com.studytimer.app.domain.model.TimerProgress
import com.studytimer.app.i18n.localized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface TimerNotifier {
    fun playManualFinish(settings: AlertSettings) {}
    fun ensureChannels(settings: AlertSettings = AlertSettings())
    fun deleteObsoleteCustomChannels(revision: Long) {}
    fun showCompletionNotification(
        completedPhase: TimerPhase,
        nextPhase: TimerPhase?,
        completionId: String,
        alertSettings: AlertSettings = AlertSettings(),
    )
    fun showBreakStarted(phase: TimerPhase, id: String, alertSettings: AlertSettings) {}
    fun syncOngoingTimerNotification(
        state: ActiveTimerState,
        sample: ClockSample,
        policy: TimerPolicy,
        subjectName: String?,
    ) {}
    fun clearOngoingTimerNotification() {}
}

class TimerNotificationHelper(context: Context, private val scope: CoroutineScope? = null) : TimerNotifier {
    private var progressJob: Job? = null
    private val context = context.applicationContext
    private val foreground = ForegroundTimerAlerts(this.context)
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Only update existing channel metadata. Keep the user's sound and importance settings. */
    fun refreshChannelLabels(settings: AlertSettings) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = manager.notificationChannels.associateBy { it.id }
        fun update(id: String, label: String, details: String? = null) {
            val channel = channels[id] ?: return
            if (channel.name.toString() == label && channel.description == details) return
            channel.name = label
            channel.description = details
            manager.createNotificationChannel(channel)
        }
        for (sound in CompletionSound.entries) {
            if (sound == CompletionSound.CUSTOM && !settings.hasCustomSound) continue
            for (vibrate in listOf(false, true)) {
                val spec = AlertChannelResolver.resolve(
                    settings.copy(completionSound = sound, vibrationEnabled = vibrate),
                )
                update(spec.channelId, spec.name, spec.description)
            }
        }
        update(AlertChannelResolver.ONGOING_TIMER_CHANNEL_ID, ongoingName, ongoingDescription)
        update(StudyAudioService.CHANNEL_ID, StudyAudioService.channelName)
    }

    override fun ensureChannels(settings: AlertSettings) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val (spec, soundUri) = resolveVerifiedChannelAndSound(settings)

        if (spec.sound == CompletionSound.CUSTOM && soundUri != null) {
            CustomSoundStorage.grantSystemReadPermission(context, soundUri)
        }

        // Never delete or recreate an existing channel so user/system overrides stay intact.
        if (manager.getNotificationChannel(spec.channelId) != null) return

        val importance = if (spec.highPriority) {
            NotificationManager.IMPORTANCE_HIGH
        } else {
            NotificationManager.IMPORTANCE_DEFAULT
        }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(spec.channelId, spec.name, importance).apply {
            description = spec.description
            enableVibration(spec.vibrationEnabled)
            if (spec.vibrationEnabled) {
                vibrationPattern = timerVibrationPattern()
            }
            if (soundUri == null) {
                setSound(null, null)
            } else {
                setSound(soundUri, audioAttributes)
            }
        }
        manager.createNotificationChannel(channel)
    }

    override fun deleteObsoleteCustomChannels(revision: Long) {
        if (revision <= 0L) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // Delete ONLY obsolete custom sound channels; built-in channels are never deleted.
        runCatching { manager.deleteNotificationChannel(AlertChannelResolver.customChannelId(revision, true)) }
        runCatching { manager.deleteNotificationChannel(AlertChannelResolver.customChannelId(revision, false)) }
    }

    override fun showCompletionNotification(
        completedPhase: TimerPhase,
        nextPhase: TimerPhase?,
        completionId: String,
        alertSettings: AlertSettings,
    ) = postTimerAlert(completedPhase, nextPhase, completionId, alertSettings, breakStarted = false)

    override fun showBreakStarted(phase: TimerPhase, id: String, alertSettings: AlertSettings) =
        postTimerAlert(phase, null, id, alertSettings, breakStarted = true)

    private fun postTimerAlert(
        completedPhase: TimerPhase,
        nextPhase: TimerPhase?,
        completionId: String,
        alertSettings: AlertSettings,
        breakStarted: Boolean,
    ) {
        val title = if (breakStarted) localized("Break started", "开始休息") else when (completedPhase) {
            TimerPhase.FOCUS -> localized("Focus session complete", "专注结束")
            TimerPhase.SHORT_BREAK -> localized("Short break complete", "短休息结束")
            TimerPhase.LONG_BREAK -> localized("Long break complete", "长休息结束")
            TimerPhase.CUSTOM_COUNTDOWN -> localized("Countdown complete", "倒计时结束")
            TimerPhase.STOPWATCH -> localized("Session complete", "计时结束")
        }
        val body = when {
            breakStarted -> localized("Your break timer is running.", "正在为你计时休息。")
            completedPhase == TimerPhase.FOCUS && nextPhase == TimerPhase.LONG_BREAK ->
                localized("Ready to save your session and take a long break.", "可以保存学习记录，休息一会儿了。")
            completedPhase == TimerPhase.FOCUS && nextPhase == TimerPhase.SHORT_BREAK ->
                localized("Ready to save your session and take a short break.", "可以保存学习记录，稍作休息了。")
            completedPhase == TimerPhase.CUSTOM_COUNTDOWN && nextPhase == TimerPhase.SHORT_BREAK ->
                localized("Countdown complete — short break started.", "倒计时结束，已开始短休息。")
            completedPhase == TimerPhase.CUSTOM_COUNTDOWN ->
                localized("Open TickNest to save or discard your session.", "打开时巢，保存或丢弃这次记录。")
            nextPhase == TimerPhase.STOPWATCH ->
                localized("Break complete — Focus ready.", "休息结束，可以继续学习了。")
            else -> localized("Ready for your next focus session.", "可以开始下一轮专注了。")
        }

        if (foreground.isActive()) {
            // Recheck after dispatch: the user may have locked the screen or pressed Home.
            mainHandler.post {
                val inApp = foreground.isActive()
                if (inApp) playForegroundCue(alertSettings)
                if (notificationsEnabled()) {
                    postAlert(completionId.hashCode(), title, body, alertSettings, silent = inApp)
                }
            }
        } else if (notificationsEnabled()) {
            // Complete the post before a background alarm receiver finishes goAsync().
            postAlert(completionId.hashCode(), title, body, alertSettings)
        }
    }

    override fun playManualFinish(settings: AlertSettings) {
        mainHandler.post { if (foreground.isActive()) playForegroundCue(settings) }
    }

    fun testForegroundCue(settings: AlertSettings) = playForegroundCue(settings, testing = true)

    fun stopTestCue() = foreground.stop()

    fun alertChannelId(settings: AlertSettings): String {
        ensureChannels(settings)
        return resolveVerifiedChannelAndSound(settings).first.channelId
    }

    fun sendTestNotification(settings: AlertSettings): String? {
        if (!notificationsEnabled()) return localized("Enable notifications to test a background alert.", "请先开启通知，再测试后台提醒。")

        ensureChannels(settings)
        val (spec, uri) = resolveVerifiedChannelAndSound(settings)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager?.getNotificationChannel(spec.channelId)
        if (channel?.importance == NotificationManager.IMPORTANCE_NONE) {
            return localized("This timer notification category is blocked in Android settings.", "已在 Android 设置中关闭此类计时通知。")
        }

        val posted = postAlert(
            TEST_ALERT_ID,
            localized("TickNest test notification", "时巢测试通知"),
            localized("Timer alerts use this notification category.", "计时提醒将通过此通知类别发送。"),
            settings,
        )
        return when {
            !posted -> localized("Android notifications are unavailable.", "系统通知不可用。")
            settings.completionSound == CompletionSound.CUSTOM && spec.sound != CompletionSound.CUSTOM ->
                localized("Import the missing study tone again.", "自定义提示音文件缺失，请重新导入。")
            spec.sound == CompletionSound.SYSTEM_DEFAULT && uri != null &&
                RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION) == null ->
                localized("No default notification tone is set.", "手机未设置默认通知音。")
            spec.sound != CompletionSound.SILENT &&
                (channel == null || channel.sound == null || channel.importance < NotificationManager.IMPORTANCE_DEFAULT) ->
                localized("Android has muted this timer notification category.", "此类计时通知已被系统静音。")
            spec.vibrationEnabled && (channel?.shouldVibrate() != true ||
                channel.importance < NotificationManager.IMPORTANCE_DEFAULT) ->
                localized("Check vibration in the notification category.", "请检查此通知类别的振动开关和重要程度。")
            else -> null
        }
    }

    private fun notificationsEnabled(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun playForegroundCue(settings: AlertSettings, testing: Boolean = false) {
        val spec = resolveVerifiedChannelAndSound(settings).first
        foreground.play(settings.copy(completionSound = spec.sound), testing)
    }

    private fun postAlert(
        id: Int,
        title: String,
        body: String,
        settings: AlertSettings,
        silent: Boolean = false,
    ): Boolean {
        ensureChannels(settings)
        val spec = resolveVerifiedChannelAndSound(settings).first

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            2001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, spec.channelId)
            .setSmallIcon(R.drawable.ic_ticknest_silhouette)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(
                if (spec.highPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        if (silent || (spec.sound == CompletionSound.SILENT && !spec.vibrationEnabled)) {
            builder.setSilent(true)
        }

        return try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
            true
        } catch (_: SecurityException) {
            // Permission revoked concurrently: never block timer completion or draft persistence.
            false
        }
    }

    private fun resolveVerifiedChannelAndSound(settings: AlertSettings): Pair<NotificationChannelSpec, Uri?> {
        val candidate = AlertChannelResolver.resolve(settings)
        if (candidate.sound == CompletionSound.CUSTOM) {
            val customUri = CustomSoundStorage.contentUriFor(context, candidate.customSoundFileName)
            if (customUri != null) {
                return candidate to customUri
            }
            // If imported file is missing at runtime, fall back gracefully so visual notifications still post.
            val fallbackSpec = AlertChannelResolver.resolve(
                settings.copy(completionSound = CompletionSound.SYSTEM_DEFAULT)
            )
            return fallbackSpec to RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
        return candidate to resolveBuiltInSoundUri(candidate.sound)
    }

    private fun resolveBuiltInSoundUri(sound: CompletionSound): Uri? = when (sound) {
        CompletionSound.SYSTEM_DEFAULT ->
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        CompletionSound.GENTLE_CHIME, CompletionSound.SOFT_BELL ->
            AlertChannelResolver.bundledSoundUriString(context.packageName, sound)?.let(Uri::parse)
        CompletionSound.CUSTOM, CompletionSound.SILENT -> null
    }

    private val ongoingName get() = localized("Active Timer", "计时中")
    private val ongoingDescription
        get() = localized(
            "Quiet ongoing status and quick Pause/Resume/Finish controls for an active timer.",
            "静默显示计时状态，可快速暂停、继续或结束。",
        )

    private fun ensureOngoingChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(AlertChannelResolver.ONGOING_TIMER_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            AlertChannelResolver.ONGOING_TIMER_CHANNEL_ID,
            ongoingName,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = ongoingDescription
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    @Synchronized
    override fun clearOngoingTimerNotification() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            NotificationManagerCompat.from(context).cancel(ONGOING_NOTIFICATION_TAG, ONGOING_NOTIFICATION_ID)
        }
    }

    @Synchronized
    override fun syncOngoingTimerNotification(
        state: ActiveTimerState,
        sample: ClockSample,
        policy: TimerPolicy,
        subjectName: String?,
    ) {
        progressJob?.cancel()
        progressJob = null
        val spec = OngoingTimerNotificationResolver.resolve(state, sample, policy, subjectName)
        if (spec == null) {
            clearOngoingTimerNotification()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                clearOngoingTimerNotification()
                return
            }
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            clearOngoingTimerNotification()
            return
        }

        ensureOngoingChannel()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            2003,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, AlertChannelResolver.ONGOING_TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ticknest_silhouette)
            .setContentTitle(spec.title)
            .setContentText(spec.statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(if (spec.hasSubject) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)

        if (spec.useChronometer) {
            builder
                .setUsesChronometer(true)
                .setChronometerCountDown(spec.chronometerCountDown)
                .setWhen(spec.chronometerBaseWallMs)
                .setShowWhen(true)
        } else {
            builder
                .setUsesChronometer(false)
                .setShowWhen(false)
        }

        spec.actions.forEach { action ->
            val label = when (action) {
                OngoingNotificationAction.PAUSE -> localized("Pause", "暂停")
                OngoingNotificationAction.RESUME -> localized("Resume", "继续")
                OngoingNotificationAction.FINISH -> localized("Finish", "结束")
            }
            builder.addAction(0, label, timerActionPendingIntent(context, action, spec.target))
        }

        if (spec.useChronometer && spec.chronometerCountDown &&
            (spec.progress == null || spec.progress.endElapsedMs <= SystemClock.elapsedRealtime())
        ) {
            clearOngoingTimerNotification()
            return
        }
        val live = spec.useChronometer && canShowLiveUpdates()
        val progress = spec.progress.takeIf { live }
        // SystemUI can render the running chronometer when shortCriticalText is unset.
        if (live) builder.setRequestPromotedOngoing(true)
        if (!publish(builder, progress)) {
            if (live && (progress == null || progress.endElapsedMs > SystemClock.elapsedRealtime())) {
                publish(builder.setStyle(null).setRequestPromotedOngoing(false), null)
            }
            return
        }
        if (progress != null) refreshProgress(builder, progress)
    }

    fun canShowLiveUpdates(): Boolean = Build.VERSION.SDK_INT >= 36 &&
        runCatching { NotificationManagerCompat.from(context).canPostPromotedNotifications() }.getOrDefault(false)

    private fun publish(builder: NotificationCompat.Builder, progress: TimerProgress?): Boolean {
        return try {
            if (progress != null && Build.VERSION.SDK_INT >= 36) {
                val now = SystemClock.elapsedRealtime()
                if (now >= progress.endElapsedMs) return false
                val segments = progress.lengths.mapIndexed { index, length ->
                    val color = if (index % 2 == 0) 0xFFE17A45.toInt() else 0xFF539D92.toInt()
                    NotificationCompat.ProgressStyle.Segment(length).setColor(color)
                }
                builder.setStyle(
                    NotificationCompat.ProgressStyle()
                        .setProgressSegments(segments)
                        .setProgress(progress.valueAt(now)),
                )
                builder.setTimeoutAfter(progress.endElapsedMs - now)
            }
            NotificationManagerCompat.from(context).notify(ONGOING_NOTIFICATION_TAG, ONGOING_NOTIFICATION_ID, builder.build())
            true
        } catch (_: SecurityException) {
            // Notification permission can be revoked between progress updates.
            false
        } catch (_: IllegalArgumentException) {
            // Fall back to the standard template if a vendor rejects ProgressStyle.
            false
        }
    }

    // Only the bar needs periodic updates. Never wake the phone or write timer state for it.
    private fun refreshProgress(builder: NotificationCompat.Builder, progress: TimerProgress) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val period = (progress.lengths[progress.segment] / 100L).coerceIn(5_000L, 30_000L)
        progressJob = scope?.launch {
            while (progress.endElapsedMs - SystemClock.elapsedRealtime() > period) {
                delay(period)
                synchronized(this@TimerNotificationHelper) {
                    // A pause, new phase or dismissal must never be undone by an old refresh.
                    if (!isActive || !canShowLiveUpdates()) return@launch
                    val visible = runCatching {
                        manager.activeNotifications.any {
                            it.id == ONGOING_NOTIFICATION_ID && it.tag == ONGOING_NOTIFICATION_TAG
                        }
                    }.getOrDefault(false)
                    if (!visible || !publish(builder, progress)) return@launch
                }
            }
        }
    }

    companion object {
        private const val TEST_ALERT_ID = 2004
        const val ONGOING_NOTIFICATION_TAG = "zaman_ongoing_timer"
        const val ONGOING_NOTIFICATION_ID = 2002
    }
}

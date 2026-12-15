package com.studytimer.app.data.os

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.studytimer.app.StudyTimerApplication
import com.studytimer.app.domain.model.OngoingNotificationAction
import com.studytimer.app.domain.model.OngoingTimerNotificationResolver
import com.studytimer.app.domain.model.TimerMode
import com.studytimer.app.domain.model.TimerPhase
import com.studytimer.app.domain.timer.TimerActionTarget
import kotlinx.coroutines.launch

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AndroidAlarmScheduler.ACTION_TIMER_COMPLETE) return
        val segmentId = intent.getStringExtra(AndroidAlarmScheduler.EXTRA_SEGMENT_ID) ?: return
        val generation = intent.getLongExtra(AndroidAlarmScheduler.EXTRA_GENERATION, -1L)
        if (generation < 0L) return

        val app = context.applicationContext as? StudyTimerApplication ?: return
        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                app.timerRepository.handleAlarm(segmentId = segmentId, generation = generation)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class TimerBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val app = context.applicationContext as? StudyTimerApplication ?: return
        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                app.timerRepository.reconcile()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ExactAlarmPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
            return
        }
        val app = context.applicationContext as? StudyTimerApplication ?: return
        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                app.timerRepository.reevaluateAlarmScheduling()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class TimerNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TIMER_NOTIFICATION_ACTION) return
        val actionRaw = intent.getStringExtra(EXTRA_ACTION) ?: return
        val modeRaw = intent.getStringExtra(EXTRA_MODE) ?: return
        val phaseRaw = intent.getStringExtra(EXTRA_PHASE) ?: return
        val generation = intent.getLongExtra(EXTRA_GENERATION, -1L)
        if (generation < 0L) return
        val segmentId = intent.getStringExtra(EXTRA_SEGMENT_ID)?.takeIf { it.isNotBlank() }

        val action = runCatching { OngoingNotificationAction.valueOf(actionRaw) }.getOrNull() ?: return
        val mode = runCatching { TimerMode.valueOf(modeRaw) }.getOrNull() ?: return
        val phase = runCatching { TimerPhase.valueOf(phaseRaw) }.getOrNull() ?: return
        val target = TimerActionTarget(
            mode = mode,
            phase = phase,
            generation = generation,
            segmentId = segmentId,
        )

        val app = context.applicationContext as? StudyTimerApplication ?: return
        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                app.timerRepository.handleNotificationAction(action = action, expectedTarget = target)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TIMER_NOTIFICATION_ACTION = "com.studytimer.app.action.TIMER_NOTIFICATION_ACTION"
        const val EXTRA_ACTION = "extra_timer_action"
        const val EXTRA_MODE = "extra_timer_mode"
        const val EXTRA_PHASE = "extra_timer_phase"
        const val EXTRA_GENERATION = "extra_timer_generation"
        const val EXTRA_SEGMENT_ID = "extra_timer_segment_id"
    }
}


internal fun timerActionPendingIntent(
    context: Context,
    action: OngoingNotificationAction,
    target: TimerActionTarget,
): PendingIntent {
    val intent = Intent(context, TimerNotificationActionReceiver::class.java).apply {
        this.action = TimerNotificationActionReceiver.ACTION_TIMER_NOTIFICATION_ACTION
        data = Uri.parse(OngoingTimerNotificationResolver.actionDataUriString(action, target))
        putExtra(TimerNotificationActionReceiver.EXTRA_ACTION, action.name)
        putExtra(TimerNotificationActionReceiver.EXTRA_MODE, target.mode.name)
        putExtra(TimerNotificationActionReceiver.EXTRA_PHASE, target.phase.name)
        putExtra(TimerNotificationActionReceiver.EXTRA_GENERATION, target.generation)
        putExtra(TimerNotificationActionReceiver.EXTRA_SEGMENT_ID, target.segmentId)
    }
    return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
}

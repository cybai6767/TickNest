package com.studytimer.app.data.os

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

enum class AlarmSchedulePrecision {
    EXACT,
    INEXACT_FALLBACK,
}

interface AlarmScheduler {
    fun canScheduleExactAlarms(): Boolean
    fun schedule(triggerAtElapsedMs: Long, segmentId: String, generation: Long): AlarmSchedulePrecision
    fun cancel()
}

class AndroidAlarmScheduler(private val context: Context) : AlarmScheduler {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExactAlarms(): Boolean {
        if (alarmManager == null) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun schedule(
        triggerAtElapsedMs: Long,
        segmentId: String,
        generation: Long,
    ): AlarmSchedulePrecision {
        val am = alarmManager ?: return AlarmSchedulePrecision.INEXACT_FALLBACK
        val pi = createPendingIntent(segmentId = segmentId, generation = generation)

        if (canScheduleExactAlarms()) {
            try {
                am.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedMs,
                    pi,
                )
                return AlarmSchedulePrecision.EXACT
            } catch (_: SecurityException) {
                // Exact-alarm permission revoked concurrently with the check: degrade gracefully.
            }
        }

        am.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtElapsedMs,
            pi,
        )
        return AlarmSchedulePrecision.INEXACT_FALLBACK
    }

    override fun cancel() {
        val am = alarmManager ?: return
        val existing = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, TimerAlarmReceiver::class.java).setAction(ACTION_TIMER_COMPLETE),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing != null) {
            am.cancel(existing)
            existing.cancel()
        }
    }

    private fun createPendingIntent(segmentId: String, generation: Long): PendingIntent {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = ACTION_TIMER_COMPLETE
            putExtra(EXTRA_SEGMENT_ID, segmentId)
            putExtra(EXTRA_GENERATION, generation)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_TIMER_COMPLETE = "com.studytimer.app.action.TIMER_COMPLETE"
        const val EXTRA_SEGMENT_ID = "extra_segment_id"
        const val EXTRA_GENERATION = "extra_generation"
        private const val REQUEST_CODE = 1001
    }
}

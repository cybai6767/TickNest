package com.studytimer.app.data.os

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.studytimer.app.domain.model.ClockSample

interface ClockProvider {
    fun sample(): ClockSample
}

class AndroidClockProvider(private val context: Context) : ClockProvider {
    override fun sample(): ClockSample {
        val bootCount = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
        } catch (_: Throwable) {
            null
        }
        return ClockSample(
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            wallClockMs = System.currentTimeMillis(),
            bootCount = bootCount,
        )
    }
}

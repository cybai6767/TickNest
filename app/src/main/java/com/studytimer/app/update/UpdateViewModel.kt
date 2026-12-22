package com.studytimer.app.update

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal enum class UpdateStep { IDLE, CHECKING, CURRENT, OFFLINE, OFFER, DOWNLOADING, READY, FAILED, INVALID }

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    var automatic by mutableStateOf(prefs.getBoolean("automatic", true))
        private set
    internal var step by mutableStateOf(UpdateStep.IDLE)
        private set
    internal var release by mutableStateOf<Release?>(null)
        private set
    internal var progress by mutableIntStateOf(0)
        private set
    private var job: Job? = null
    private var apk: File? = null
    private var backgroundCheck = false

    init {
        val elapsed = System.currentTimeMillis() - prefs.getLong("last_success", 0)
        if (automatic && elapsed !in 0 until CHECK_INTERVAL_MS) checkUpdates(automaticCheck = true)
    }

    fun changeAutomatic(enabled: Boolean) {
        automatic = enabled
        prefs.edit { putBoolean("automatic", enabled) }
        if (!enabled && backgroundCheck && step == UpdateStep.CHECKING) dismiss()
    }

    fun checkUpdates(automaticCheck: Boolean = false) {
        if (job?.isActive == true) return
        backgroundCheck = automaticCheck
        step = UpdateStep.CHECKING
        job = viewModelScope.launch {
            try {
                release = withContext(Dispatchers.IO) { latestRelease() }
                prefs.edit { putLong("last_success", System.currentTimeMillis()) }
                step = when {
                    release != null -> UpdateStep.OFFER
                    automaticCheck -> UpdateStep.IDLE
                    else -> UpdateStep.CURRENT
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                step = if (automaticCheck) UpdateStep.IDLE else UpdateStep.OFFLINE
            }
        }
    }

    internal fun download() {
        val update = release ?: return
        if (job?.isActive == true) return
        step = UpdateStep.DOWNLOADING
        progress = 0
        job = viewModelScope.launch {
            try {
                apk = withContext(Dispatchers.IO) {
                    downloadUpdate(getApplication(), update) { progress = it }
                }
                step = UpdateStep.READY
            } catch (e: CancellationException) {
                throw e
            } catch (_: InvalidUpdate) {
                step = UpdateStep.INVALID
            } catch (_: Exception) {
                step = UpdateStep.FAILED
            }
        }
    }

    internal suspend fun verifiedApk(): File? {
        val file = apk ?: return null
        val update = release ?: return null
        val valid = withContext(Dispatchers.IO) {
            runCatching { verified(getApplication(), file, update) }.getOrDefault(false)
        }
        if (!valid) step = UpdateStep.INVALID
        return file.takeIf { valid }
    }

    internal fun dismiss() {
        job?.cancel()
        job = null
        release = null
        apk = null
        step = UpdateStep.IDLE
    }
}

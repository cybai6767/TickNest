// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studytimer.app.BuildConfig
import com.studytimer.app.data.os.CustomSoundImportResult
import com.studytimer.app.data.os.CustomSoundStorage
import com.studytimer.app.data.os.StudyAudioStorage
import com.studytimer.app.data.repository.BackupRestoreResult
import com.studytimer.app.data.repository.TimerRepository
import com.studytimer.app.domain.export.BackupParseResult
import com.studytimer.app.domain.export.ValidatedZamanBackup
import com.studytimer.app.domain.export.ZamanBackupCodec
import com.studytimer.app.domain.model.AccentPalette
import com.studytimer.app.domain.model.AlertSettings
import com.studytimer.app.domain.model.AppearanceSettings
import com.studytimer.app.domain.model.BreakSound
import com.studytimer.app.domain.model.CompletionSound
import com.studytimer.app.domain.model.ThemeMode
import com.studytimer.app.domain.model.TimerPreferencesSnapshot
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.i18n.localized
import com.studytimer.app.i18n.userMessageOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface DataOperationStatus {
    data object Idle : DataOperationStatus
    data class Success(val message: String) : DataOperationStatus
    data class Info(val message: String) : DataOperationStatus
    data class Error(val message: String) : DataOperationStatus
}

data class SettingsUiState(
    val preferences: TimerPreferencesSnapshot = TimerPreferencesSnapshot(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val alertSettings: AlertSettings = AlertSettings(),
    val statsPeriodMode: StatsPeriodMode = StatsPeriodMode.ROLLING,
    val isImportingSound: Boolean = false,
    val soundImportStatus: DataOperationStatus = DataOperationStatus.Idle,
    val isDataOperationRunning: Boolean = false,
    val dataOperationStatus: DataOperationStatus = DataOperationStatus.Idle,
    val pendingBackupRestore: ValidatedZamanBackup? = null,
)

class SettingsViewModel(
    private val timerRepository: TimerRepository,
) : ViewModel() {

    private val dataOperationRunningFlow = MutableStateFlow(false)
    private val dataOperationStatusFlow = MutableStateFlow<DataOperationStatus>(DataOperationStatus.Idle)
    private val pendingBackupRestoreFlow = MutableStateFlow<ValidatedZamanBackup?>(null)
    private val soundImportingFlow = MutableStateFlow(false)
    private val soundImportStatusFlow = MutableStateFlow<DataOperationStatus>(DataOperationStatus.Idle)

    private val opsFlow = combine(
        dataOperationRunningFlow,
        dataOperationStatusFlow,
        pendingBackupRestoreFlow,
        soundImportingFlow,
        soundImportStatusFlow,
    ) { dataRunning, dataStatus, pendingRestore, soundRunning, soundStatus ->
        OpsTuple(dataRunning, dataStatus, pendingRestore, soundRunning, soundStatus)
    }

    private data class OpsTuple(
        val dataRunning: Boolean,
        val dataStatus: DataOperationStatus,
        val pendingRestore: ValidatedZamanBackup?,
        val soundRunning: Boolean,
        val soundStatus: DataOperationStatus,
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        timerRepository.preferencesSnapshotFlow,
        timerRepository.appearanceSettingsFlow,
        timerRepository.alertSettingsFlow,
        timerRepository.statsPeriodModeFlow,
        opsFlow,
    ) { prefs, appearance, alerts, statsPeriodMode, ops ->
        SettingsUiState(
            preferences = prefs,
            appearance = appearance,
            alertSettings = alerts,
            statsPeriodMode = statsPeriodMode,
            isImportingSound = ops.soundRunning,
            soundImportStatus = ops.soundStatus,
            isDataOperationRunning = ops.dataRunning,
            dataOperationStatus = ops.dataStatus,
            pendingBackupRestore = ops.pendingRestore,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(),
    )

    fun updateGlobalAutoTransitions(autoStartBreak: Boolean, autoStartNextFocus: Boolean) {
        viewModelScope.launch {
            timerRepository.updateBaseAutoTransitions(
                autoStartBreak = autoStartBreak,
                autoStartNextFocus = autoStartNextFocus,
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            timerRepository.setThemeMode(mode)
        }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch {
            timerRepository.setAccentPalette(palette)
        }
    }

    fun setPipOnHomeFromFullScreen(enabled: Boolean) {
        viewModelScope.launch {
            timerRepository.setPipOnHomeFromFullScreen(enabled)
        }
    }

    fun setStartInFullScreen(enabled: Boolean) {
        viewModelScope.launch {
            timerRepository.setStartInFullScreen(enabled)
        }
    }

    fun setQuickPause(enabled: Boolean) {
        viewModelScope.launch {
            timerRepository.setQuickPause(enabled)
        }
    }

    fun setStatsPeriodMode(mode: StatsPeriodMode) {
        viewModelScope.launch {
            timerRepository.setStatsPeriodMode(mode)
        }
    }

    fun importStudyAudio(context: Context, uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val app = context.applicationContext
            val track = StudyAudioStorage.import(app, uri)
            if (track == null) {
                onResult(false)
                return@launch
            }
            val previous = timerRepository.currentStudyAudio().trackId
            val saved = runCatching { timerRepository.setStudyAudioTrack(track.id, track.name) }.isSuccess
            val obsolete = if (saved) previous else track.id
            obsolete?.let { id -> withContext(Dispatchers.IO) { StudyAudioStorage.trackFile(app, id).delete() } }
            onResult(saved)
        }
    }

    fun removeStudyAudio(context: Context) {
        viewModelScope.launch {
            val previous = timerRepository.currentStudyAudio().trackId
            timerRepository.setStudyAudioTrack(null, null)
            previous?.let { id ->
                withContext(Dispatchers.IO) { StudyAudioStorage.trackFile(context.applicationContext, id).delete() }
            }
        }
    }

    fun setStudyAudioEnabled(enabled: Boolean) {
        viewModelScope.launch { timerRepository.setStudyAudioEnabled(enabled) }
    }

    fun setStudyAudioVolume(percent: Int) {
        viewModelScope.launch { timerRepository.setStudyAudioVolume(percent) }
    }

    fun setBreakSound(forStart: Boolean, sound: BreakSound) {
        viewModelScope.launch { timerRepository.setBreakSound(forStart, sound) }
    }

    fun setAnimateClockBackground(animate: Boolean) {
        viewModelScope.launch { timerRepository.setAnimateClockBackground(animate) }
    }

    fun setShowStudyStreak(show: Boolean) {
        viewModelScope.launch { timerRepository.setShowStudyStreak(show) }
    }

    fun setCompletionSound(sound: CompletionSound) {
        soundImportStatusFlow.value = DataOperationStatus.Idle
        viewModelScope.launch {
            timerRepository.setCompletionSound(sound)
        }
    }

    fun setCompletionVibration(enabled: Boolean) {
        viewModelScope.launch {
            timerRepository.setCompletionVibration(enabled)
        }
    }

    fun importCustomSound(context: Context, sourceUri: Uri, onImported: (fileName: String) -> Unit = {}) {
        if (soundImportingFlow.value) return
        val appContext = context.applicationContext
        soundImportingFlow.value = true
        soundImportStatusFlow.value = DataOperationStatus.Idle
        viewModelScope.launch {
            try {
                CustomSoundStorage.soundOpMutex.withLock {
                    val current = timerRepository.currentAlertSettings()
                    val previousFileName = current.customSoundFileName
                    val previousRevision = current.customSoundRevision
                    val nextRev = previousRevision + 1L

                    when (
                        val result = CustomSoundStorage.stageImportFromUri(
                            context = appContext,
                            sourceUri = sourceUri,
                            nextRevision = nextRev,
                        )
                    ) {
                        is CustomSoundImportResult.Success -> {
                            try {
                                timerRepository.commitCustomCompletionSound(
                                    fileName = result.fileName,
                                    displayName = result.displayName,
                                    revision = result.revision,
                                    previousRevision = previousRevision,
                                )
                            } catch (commitError: Throwable) {
                                withContext(Dispatchers.IO) {
                                    CustomSoundStorage.deleteSoundFile(appContext, result.fileName)
                                }
                                throw commitError
                            }
                            if (!previousFileName.isNullOrBlank() && previousFileName != result.fileName) {
                                withContext(Dispatchers.IO) {
                                    CustomSoundStorage.deleteSoundFile(appContext, previousFileName)
                                }
                            }
                            val wasReplacing = !previousFileName.isNullOrBlank()
                            soundImportStatusFlow.value = DataOperationStatus.Success(
                                if (wasReplacing) {
                                    localized("Replaced imported sound with \"${result.displayName}\".", "已将提示音换为「${result.displayName}」。")
                                } else {
                                    localized("Imported \"${result.displayName}\" for completion alerts.", "已导入「${result.displayName}」作为结束提示音。")
                                }
                            )
                            onImported(result.fileName)
                        }
                        is CustomSoundImportResult.Error -> {
                            soundImportStatusFlow.value = DataOperationStatus.Error(result.message)
                        }
                    }
                }
            } catch (t: Throwable) {
                val msg = t.userMessageOrNull() ?: localized("Unable to import audio clip.", "无法导入音频。")
                soundImportStatusFlow.value = DataOperationStatus.Error(msg)
            } finally {
                soundImportingFlow.value = false
            }
        }
    }

    fun removeCustomSound(context: Context) {
        if (soundImportingFlow.value) return
        val appContext = context.applicationContext
        soundImportingFlow.value = true
        viewModelScope.launch {
            try {
                CustomSoundStorage.soundOpMutex.withLock {
                    val current = timerRepository.currentAlertSettings()
                    val previousFileName = current.customSoundFileName
                    val previousDisplayName = current.customSoundDisplayName?.takeIf { it.isNotBlank() }
                    val previousRevision = current.customSoundRevision
                    timerRepository.clearCustomCompletionSound(previousRevision = previousRevision)
                    if (!previousFileName.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            CustomSoundStorage.deleteSoundFile(appContext, previousFileName)
                        }
                    }
                    soundImportStatusFlow.value = DataOperationStatus.Info(
                        if (previousDisplayName != null) {
                            localized("Removed \"$previousDisplayName\".", "已移除「${previousDisplayName}」。")
                        } else {
                            localized("Removed imported sound.", "已移除导入的提示音。")
                        }
                    )
                }
            } catch (t: Throwable) {
                val msg = t.userMessageOrNull() ?: localized("Unable to remove imported sound.", "无法移除导入的提示音。")
                soundImportStatusFlow.value = DataOperationStatus.Error(msg)
            } finally {
                soundImportingFlow.value = false
            }
        }
    }

    fun suggestedBackupFileName(): String = ZamanBackupCodec.defaultFileName(
        nowWallMs = timerRepository.clockProvider.sample().wallClockMs,
        zoneId = ZoneId.systemDefault(),
    )

    fun onBackupSaveCancelled() {
        if (dataOperationRunningFlow.value) return
        dataOperationStatusFlow.value = DataOperationStatus.Info(localized("Backup save cancelled.", "已取消保存备份。"))
    }

    fun onBackupPickerCancelled() {
        if (dataOperationRunningFlow.value) return
        dataOperationStatusFlow.value = DataOperationStatus.Info(localized("Restore cancelled. Existing data unchanged.", "已取消恢复，原有数据已保留。"))
    }

    fun savePortableBackupToUri(context: Context, uri: Uri) {
        if (dataOperationRunningFlow.value) return
        val appContext = context.applicationContext
        dataOperationRunningFlow.value = true
        dataOperationStatusFlow.value = DataOperationStatus.Idle
        viewModelScope.launch {
            try {
                val snapshot = timerRepository.createPortableBackupSnapshot(
                    context = appContext,
                    appPackage = BuildConfig.APPLICATION_ID,
                    appVersionName = BuildConfig.VERSION_NAME,
                )
                withContext(Dispatchers.IO) {
                    val stream = appContext.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException(localized("Destination could not be opened for writing.", "无法写入所选位置。"))
                    stream.use { out ->
                        out.write(snapshot.jsonContent.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
                val extras = buildList {
                    if (snapshot.goalCount > 0) add(localized("${snapshot.goalCount} goal(s)", "${snapshot.goalCount} 个目标"))
                    val presetTotal = snapshot.pomodoroPresetCount + snapshot.countdownPresetCount
                    if (presetTotal > 0) add(localized("$presetTotal preset(s)", "${presetTotal} 个预设"))
                    if (snapshot.includesClockPhoto) add(localized("clock photo", "时钟背景"))
                    if (snapshot.includesCustomSound) add(localized("custom sound", "自定义提示音"))
                }.joinToString(localized(", ", "，"))
                val suffix = if (extras.isNotEmpty()) localized(", $extras", "，${extras}") else ""
                dataOperationStatusFlow.value = DataOperationStatus.Success(
                    localized("Saved backup (v${snapshot.schemaVersion}): ${snapshot.subjectCount} subject(s), ${snapshot.sessionCount} session(s)$suffix.", "已保存备份（版本 ${snapshot.schemaVersion}），共 ${snapshot.subjectCount} 个科目、${snapshot.sessionCount} 条学习记录${suffix}。")
                )
            } catch (t: Throwable) {
                val reason = t.userMessageOrNull() ?: localized("Unable to write backup file.", "无法写入备份文件。")
                dataOperationStatusFlow.value = DataOperationStatus.Error(localized("Backup failed: $reason", "备份失败：${reason}"))
            } finally {
                dataOperationRunningFlow.value = false
            }
        }
    }

    /**
     * Reads and validates the user-selected backup file with a strict byte ceiling BEFORE any state
     * change. Only valid backups open the explicit confirmation dialog; corrupt/oversized files are
     * rejected cleanly with existing app data untouched.
     */
    fun inspectBackupForRestore(context: Context, uri: Uri) {
        if (dataOperationRunningFlow.value) return
        val appContext = context.applicationContext
        dataOperationRunningFlow.value = true
        dataOperationStatusFlow.value = DataOperationStatus.Idle
        pendingBackupRestoreFlow.value = null
        viewModelScope.launch {
            try {
                val rawJson = withContext(Dispatchers.IO) {
                    val input = appContext.contentResolver.openInputStream(uri)
                        ?: throw IOException(localized("Could not open the selected backup file.", "无法打开所选备份。"))
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    input.use { stream ->
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > ZamanBackupCodec.MAX_BACKUP_BYTES) {
                                throw IOException(localized("Backup file exceeds the 20 MB safety limit.", "备份文件不能超过 20 MB。"))
                            }
                            out.write(buf, 0, read)
                        }
                    }
                    out.toString(Charsets.UTF_8.name())
                }
                when (val result = ZamanBackupCodec.parseAndValidate(rawJson)) {
                    is BackupParseResult.Valid -> {
                        pendingBackupRestoreFlow.value = result.backup
                    }
                    is BackupParseResult.Invalid -> {
                        dataOperationStatusFlow.value = DataOperationStatus.Error(
                            localized("Invalid backup: ${result.message} Existing data unchanged.", "备份无效：${result.message} 原有数据已保留。")
                        )
                    }
                }
            } catch (t: Throwable) {
                val reason = t.userMessageOrNull() ?: localized("Unable to read backup file.", "无法读取备份文件。")
                dataOperationStatusFlow.value = DataOperationStatus.Error(
                    localized("Restore cancelled: $reason Existing data unchanged.", "已取消恢复：${reason} 原有数据已保留。")
                )
            } finally {
                dataOperationRunningFlow.value = false
            }
        }
    }

    fun cancelPendingRestore() {
        pendingBackupRestoreFlow.value = null
        dataOperationStatusFlow.value = DataOperationStatus.Info(localized("Restore cancelled. Existing data unchanged.", "已取消恢复，原有数据已保留。"))
    }

    fun confirmPendingRestore(context: Context) {
        if (dataOperationRunningFlow.value) return
        val backup = pendingBackupRestoreFlow.value ?: return
        val appContext = context.applicationContext
        dataOperationRunningFlow.value = true
        dataOperationStatusFlow.value = DataOperationStatus.Idle
        pendingBackupRestoreFlow.value = null
        viewModelScope.launch {
            try {
                when (val result = timerRepository.restorePortableBackup(appContext, backup)) {
                    is BackupRestoreResult.Success -> {
                        val summary = result.summary
                        val extras = buildList {
                            if (summary.goalsRestored > 0) add(localized("${summary.goalsRestored} goal(s)", "${summary.goalsRestored} 个目标"))
                            if (summary.settingsRestored) add(localized("settings", "设置"))
                            if (summary.clockPhotoRestored) add(localized("clock photo", "时钟背景"))
                            if (summary.customSoundRestored) add(localized("custom sound", "自定义提示音"))
                        }.joinToString(localized(", ", "，"))
                        val suffix = if (extras.isNotEmpty()) localized(", $extras", "，${extras}") else ""
                        dataOperationStatusFlow.value = DataOperationStatus.Success(
                            localized("Restored backup (v${summary.schemaVersion}): ${summary.subjectsRestored} subject(s), ${summary.sessionsRestored} session(s)$suffix.", "已恢复备份（版本 ${summary.schemaVersion}），共 ${summary.subjectsRestored} 个科目、${summary.sessionsRestored} 条学习记录${suffix}。")
                        )
                    }
                    is BackupRestoreResult.FailedPreserved -> {
                        dataOperationStatusFlow.value = DataOperationStatus.Error(
                            localized("Restore failed before commit: ${result.message} Existing data preserved.", "恢复失败：${result.message} 原有数据已保留。")
                        )
                    }
                    is BackupRestoreResult.PartialFailureRetryable -> {
                        // Keep the validated backup staged in memory so the user can retry immediately without duplicates.
                        pendingBackupRestoreFlow.value = backup
                        dataOperationStatusFlow.value = DataOperationStatus.Error(result.message)
                    }
                }
            } catch (t: Throwable) {
                val reason = t.userMessageOrNull() ?: localized("Unable to restore backup.", "无法恢复备份。")
                dataOperationStatusFlow.value = DataOperationStatus.Error(
                    localized("Restore interrupted: $reason Re-select the backup file to retry cleanly without duplicates.", "恢复中断：${reason} 请重新选择备份文件重试，不会产生重复记录。")
                )
            } finally {
                dataOperationRunningFlow.value = false
            }
        }
    }

    fun eraseAllStudyData() {
        if (dataOperationRunningFlow.value) return
        dataOperationRunningFlow.value = true
        dataOperationStatusFlow.value = DataOperationStatus.Idle
        viewModelScope.launch {
            try {
                val res = timerRepository.eraseAllStudyData()
                dataOperationStatusFlow.value = DataOperationStatus.Success(
                    localized("Erased ${res.sessionsDeleted} session(s), ${res.subjectsDeleted} subject(s), and ${res.draftsDeleted} pending draft(s). Timer reset; preferences kept.", "已删除 ${res.sessionsDeleted} 条学习记录、${res.subjectsDeleted} 个科目和 ${res.draftsDeleted} 条草稿。计时已重置，设置已保留。")
                )
            } catch (t: Throwable) {
                val reason = t.userMessageOrNull() ?: localized("Unable to erase study data.", "无法清除学习数据。")
                dataOperationStatusFlow.value = DataOperationStatus.Error(localized("Erase failed: $reason", "清除失败：${reason}"))
            } finally {
                dataOperationRunningFlow.value = false
            }
        }
    }

    companion object {
        fun factory(timerRepository: TimerRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(timerRepository = timerRepository) as T
            }
    }
}

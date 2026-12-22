// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.ui.settings

import com.studytimer.app.BuildConfig
import com.studytimer.app.i18n.localized
import com.studytimer.app.update.UpdateStep
import com.studytimer.app.update.UpdateViewModel
import com.studytimer.app.update.openReleases

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.studytimer.app.R
import com.studytimer.app.data.os.AlertSoundPreviewPlayer
import com.studytimer.app.data.os.TimerNotificationHelper
import com.studytimer.app.domain.model.AccentPalette
import com.studytimer.app.domain.model.BreakSound
import com.studytimer.app.domain.model.TimerCue
import com.studytimer.app.domain.model.forCue
import com.studytimer.app.domain.model.CompletionSound
import com.studytimer.app.domain.model.StudyAudioSettings
import com.studytimer.app.domain.model.ThemeMode
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.i18n.Language
import com.studytimer.app.i18n.selectLanguage
import com.studytimer.app.ui.openAppNotificationSettings
import com.studytimer.app.ui.theme.StudyColors
import com.studytimer.app.ui.theme.accentPreviewColor

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SettingsScreen(
    updates: UpdateViewModel,
    notificationsEnabled: Boolean,
    onManageNotifications: () -> Unit,
    uiState: SettingsUiState,
    onUpdateGlobalAutoTransitions: (autoStartBreak: Boolean, autoStartNextFocus: Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPalette: (AccentPalette) -> Unit,
    onSetPipOnHomeFromFullScreen: (Boolean) -> Unit,
    onSetStartInFullScreen: (Boolean) -> Unit,
    onSetQuickPause: (Boolean) -> Unit,
    onSetStatsPeriodMode: (StatsPeriodMode) -> Unit,
    onSetCompletionSound: (CompletionSound) -> Unit,
    onSetBreakSound: (Boolean, BreakSound) -> Unit,
    onSetShowStudyStreak: (Boolean) -> Unit,
    onSetAnimateClockBackground: (Boolean) -> Unit,
    onImportStudyAudio: (Context, Uri, (Boolean) -> Unit) -> Unit,
    onRemoveStudyAudio: (Context) -> Unit,
    onSetStudyAudioEnabled: (Boolean) -> Unit,
    onSetStudyAudioVolume: (Int) -> Unit,
    onSetCompletionVibration: (Boolean) -> Unit,
    onImportCustomSound: (Context, Uri, (String) -> Unit) -> Unit,
    onRemoveCustomSound: (Context) -> Unit,
    onSuggestedBackupFileName: () -> String,
    onSaveBackupToUri: (Context, Uri) -> Unit,
    onBackupSaveCancelled: () -> Unit,
    onInspectBackupForRestore: (Context, Uri) -> Unit,
    onBackupPickerCancelled: () -> Unit,
    onConfirmPendingRestore: (Context) -> Unit,
    onCancelPendingRestore: () -> Unit,
    onEraseAllStudyData: () -> Unit,
) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val previewPlayer = remember(context) { AlertSoundPreviewPlayer(context) }
    val timerNotifier = remember(context) { TimerNotificationHelper(context) }
    var previewError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(previewPlayer, timerNotifier) {
        onDispose {
            previewPlayer.stop()
            timerNotifier.stopTestCue()
        }
    }

    var liveUpdatesAllowed by remember(notificationsEnabled) { mutableStateOf(timerNotifier.canShowLiveUpdates()) }

    val soundPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            previewError = null
            onImportCustomSound(context, uri) { fileName ->
                previewPlayer.playPreview(
                    sound = CompletionSound.CUSTOM,
                    customSoundFileName = fileName,
                    onError = { err -> previewError = err },
                )
            }
        }
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            onSaveBackupToUri(context, uri)
        } else {
            onBackupSaveCancelled()
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onInspectBackupForRestore(context, uri)
        } else {
            onBackupPickerCancelled()
        }
    }

    var showEraseAllDialog by remember { mutableStateOf(false) }
    var showRemoveSoundDialog by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        liveUpdatesAllowed = timerNotifier.canShowLiveUpdates()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        previewPlayer.stop()
        timerNotifier.stopTestCue()
    }

    val prefs = uiState.preferences
    val appearance = uiState.appearance
    val alerts = uiState.alertSettings
    var testingCue by remember { mutableStateOf<TimerCue?>(null) }
    testingCue?.let { selected ->
        val testSettings = alerts.forCue(selected)
        fun stopTest() {
            previewPlayer.stop()
            timerNotifier.stopTestCue()
        }
        fun closeTest() {
            stopTest()
            testingCue = null
        }
        AlertDialog(
            onDismissRequest = ::closeTest,
            title = { Text(stringResource(R.string.ui_test_notification)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TimerCue.entries.forEach { cue ->
                        val label = when (cue) {
                            TimerCue.STUDY_END -> R.string.ui_study_ends
                            TimerCue.BREAK_START -> R.string.ui_break_starts
                            TimerCue.BREAK_END -> R.string.ui_break_ends
                        }
                        FilterChip(
                            selected = cue == selected,
                            onClick = { stopTest(); testingCue = cue },
                            label = { Text(stringResource(label) + " · " + alerts.forCue(cue).completionSound.label) },
                        )
                    }
                    Text(
                        if (alerts.vibrationEnabled) localized("Vibration on", "振动已开启")
                        else localized("Vibration off", "振动已关闭"),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            stopTest()
                            timerNotifier.testForegroundCue(testSettings)
                        },
                    ) { Text(localized("Test in app", "测试前台提醒")) }
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = notificationsEnabled,
                        onClick = {
                            stopTest()
                            timerNotifier.sendTestNotification(testSettings)?.let { message ->
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        },
                    ) { Text(localized("Send test notification", "测试后台通知")) }
                    TextButton(onClick = {
                        stopTest()
                        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, timerNotifier.alertChannelId(testSettings))
                        runCatching { context.startActivity(intent) }
                            .onFailure { openAppNotificationSettings(context) }
                    }) { Text(localized("Notification category settings", "查看系统通知类别设置")) }
                }
            },
            confirmButton = {
                TextButton(onClick = ::closeTest) { Text(localized("Done", "完成")) }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudyColors.Canvas)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.ui_settings), style = MaterialTheme.typography.headlineSmall, color = StudyColors.TextPrimary)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.ui_language),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Language.entries.forEachIndexed { index, language ->
                        SegmentedButton(
                            selected = Language.current == language,
                            onClick = { context.findActivity()?.selectLanguage(language) },
                            shape = SegmentedButtonDefaults.itemShape(index, Language.entries.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = StudyColors.FocusAccentDim,
                                activeContentColor = StudyColors.TextPrimary,
                                inactiveContainerColor = StudyColors.SurfaceElevated,
                                inactiveContentColor = StudyColors.TextSecondary,
                                activeBorderColor = StudyColors.FocusAccent,
                                inactiveBorderColor = StudyColors.BorderSubtle,
                            ),
                        ) {
                            Text(language.nativeName)
                        }
                    }
                }
            }
        }

        // 1. Global Auto-Start Transitions card (near top, applies across all presets & modes)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.ui_timer_transitions),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                SettingsToggleRow(
                    title = stringResource(R.string.ui_auto_start_breaks),
                    subtitle = stringResource(R.string.ui_after_pomodoro_focus_or_countdown_ends),
                    checked = prefs.effectiveAutoStartBreak,
                    onCheckedChange = { checked ->
                        onUpdateGlobalAutoTransitions(checked, prefs.effectiveAutoStartNextFocus)
                    },
                )
                HorizontalDivider(color = StudyColors.BorderSubtle)
                SettingsToggleRow(
                    title = stringResource(R.string.ui_auto_start_next_focus),
                    subtitle = stringResource(R.string.ui_after_breaks_resumes_focus_or_starts_next),
                    checked = prefs.effectiveAutoStartNextFocus,
                    onCheckedChange = { checked ->
                        onUpdateGlobalAutoTransitions(prefs.effectiveAutoStartBreak, checked)
                    },
                )

            }
        }

        SettingsCard {
            SettingsToggleRow(
                title = stringResource(R.string.ui_notifications),
                subtitle = null,
                checked = notificationsEnabled,
                onCheckedChange = { onManageNotifications() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { openAppNotificationSettings(context) },
                ) { Text(stringResource(R.string.ui_android_settings)) }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        previewPlayer.stop()
                        testingCue = TimerCue.STUDY_END
                    },
                ) { Text(stringResource(R.string.ui_test_notification)) }
            }
            if (Build.VERSION.SDK_INT >= 36 && notificationsEnabled) {
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        runCatching { context.startActivity(intent) }
                            .onFailure { openAppNotificationSettings(context) }
                    },
                ) {
                    Text(stringResource(if (liveUpdatesAllowed) R.string.ui_live_updates_allowed else R.string.ui_live_updates_blocked))
                }
            }
        }

        // 3. Timer Alerts (Built-in previews, local sound import, and vibration)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.ui_study_ends),
                        style = MaterialTheme.typography.titleMedium,
                        color = StudyColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    PreviewToneButton(
                        enabled = alerts.completionSound != CompletionSound.SILENT,
                        onClick = {
                            previewError = null
                            previewPlayer.playPreview(
                                sound = alerts.completionSound,
                                customSoundFileName = alerts.customSoundFileName,
                                onError = { err -> previewError = err },
                            )
                        },
                    )
                }

                val soundChoices = remember(alerts.hasCustomSound) {
                    buildList {
                        add(CompletionSound.SYSTEM_DEFAULT)
                        add(CompletionSound.GENTLE_CHIME)
                        add(CompletionSound.SOFT_BELL)
                        if (alerts.hasCustomSound) add(CompletionSound.CUSTOM)
                        add(CompletionSound.SILENT)
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(soundChoices, key = { it.name }) { sound ->
                        val chipLabel = if (sound == CompletionSound.CUSTOM) {
                            alerts.customSoundDisplayName?.take(20) ?: stringResource(R.string.ui_custom)
                        } else {
                            sound.label
                        }
                        FilterChip(
                            selected = alerts.completionSound == sound,
                            onClick = {
                                previewError = null
                                onSetCompletionSound(sound)
                                if (sound != CompletionSound.SILENT) {
                                    previewPlayer.playPreview(
                                        sound = sound,
                                        customSoundFileName = alerts.customSoundFileName,
                                        onError = { err -> previewError = err },
                                    )
                                } else {
                                    previewPlayer.stop()
                                }
                            },
                            label = { Text(chipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudyColors.FocusAccentDim,
                                selectedLabelColor = StudyColors.TextPrimary,
                                containerColor = StudyColors.SurfaceElevated,
                                labelColor = StudyColors.TextSecondary,
                            ),
                        )
                    }
                }

                val importedSoundName = alerts.customSoundDisplayName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_custom_sound)
                if (alerts.hasCustomSound) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudyColors.SurfaceElevated,
                        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    tint = StudyColors.FocusAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = importedSoundName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = StudyColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = stringResource(R.string.ui_imported_sound_storage),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudyColors.TextSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        soundPickerLauncher.launch(arrayOf("audio/*"))
                                    },
                                    enabled = !uiState.isImportingSound,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = if (uiState.isImportingSound) stringResource(R.string.ui_importing) else stringResource(R.string.ui_replace_sound),
                                        maxLines = 1,
                                    )
                                }
                                TextButton(
                                    onClick = { showRemoveSoundDialog = true },
                                    enabled = !uiState.isImportingSound,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .semantics { contentDescription = resources.getString(R.string.ui_remove, importedSoundName) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = StudyColors.DangerAccent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.ui_remove, importedSoundName),
                                        color = StudyColors.DangerAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            soundPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        enabled = !uiState.isImportingSound,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.isImportingSound) stringResource(R.string.ui_importing) else stringResource(R.string.ui_import_local_sound))
                    }
                }

                when (val status = uiState.soundImportStatus) {
                    DataOperationStatus.Idle -> Unit
                    is DataOperationStatus.Success -> Unit
                    is DataOperationStatus.Info -> Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextSecondary,
                    )
                    is DataOperationStatus.Error -> Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.DangerAccent,
                    )
                }

                HorizontalDivider(color = StudyColors.BorderSubtle)

                SettingsToggleRow(
                    title = stringResource(R.string.ui_vibrate_with_timer_alerts),
                    subtitle = localized("Applies to study and break alerts, including silent tones.",
                        "适用于学习和休息提醒，提示音设为静音时也可振动。"),
                    checked = alerts.vibrationEnabled,
                    onCheckedChange = onSetCompletionVibration,
                )
                val studySoundLabel = if (alerts.completionSound == CompletionSound.CUSTOM) {
                    importedSoundName
                } else {
                    stringResource(R.string.ui_study_tone, alerts.completionSound.label)
                }
                BreakSoundPicker(
                    title = stringResource(R.string.ui_break_starts),
                    studySoundLabel = studySoundLabel,
                    selected = alerts.breakStartSound,
                ) { sound ->
                    onSetBreakSound(true, sound)
                    previewError = null
                    previewPlayer.playPreview(
                        sound.completionSound(alerts.completionSound),
                        alerts.customSoundFileName,
                    ) { previewError = it }
                }
                Text(
                    localized("When a break starts automatically, one alert plays. The study tone takes priority.",
                        "学习结束后自动休息时只提醒一次，优先播放学习结束提示音。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = StudyColors.TextSecondary,
                )
                BreakSoundPicker(
                    title = stringResource(R.string.ui_break_ends),
                    studySoundLabel = studySoundLabel,
                    selected = alerts.breakEndSound,
                ) { sound ->
                    onSetBreakSound(false, sound)
                    previewError = null
                    previewPlayer.playPreview(
                        sound.completionSound(alerts.completionSound),
                        alerts.customSoundFileName,
                    ) { previewError = it }
                }
                previewError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.DangerAccent,
                    )
                }
            }
        }

        StudyAudioCard(
            settings = uiState.alertSettings.studyAudio,
            previewPlayer = previewPlayer,
            onImport = { uri, onResult -> onImportStudyAudio(context, uri, onResult) },
            onRemove = { onRemoveStudyAudio(context) },
            onSetEnabled = onSetStudyAudioEnabled,
            onSetVolume = onSetStudyAudioVolume,
        )

        SettingsCard(stringResource(R.string.ui_clock_controls)) {
            val deviceSupportsPip = remember(context) {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
            }
            SettingsToggleRow(
                title = stringResource(R.string.ui_start_sessions_in_full_screen),
                subtitle = stringResource(R.string.ui_open_full_screen_clock_on_start),
                checked = appearance.startInFullScreenEnabled,
                onCheckedChange = onSetStartInFullScreen,
            )
            SettingsToggleRow(
                title = stringResource(R.string.ui_quick_pause),
                subtitle = stringResource(R.string.ui_tap_the_clock_to_pause_or_resume_2),
                checked = appearance.quickPauseEnabled,
                onCheckedChange = onSetQuickPause,
            )
            SettingsToggleRow(
                title = stringResource(R.string.ui_animate_gif_backgrounds),
                subtitle = stringResource(R.string.ui_turn_off_to_show_a_still_frame),
                checked = appearance.animateClockBackground,
                onCheckedChange = onSetAnimateClockBackground,
            )
            SettingsToggleRow(
                title = stringResource(R.string.ui_picture_in_picture_from_full_screen),
                subtitle = if (deviceSupportsPip) {
                    stringResource(R.string.ui_floating_timer_when_pressing_home_from_full)
                } else {
                    stringResource(R.string.ui_picture_in_picture_is_not_supported_on)
                },
                checked = deviceSupportsPip && appearance.pipOnHomeFromFullScreenEnabled,
                onCheckedChange = { enabled ->
                    if (deviceSupportsPip) onSetPipOnHomeFromFullScreen(enabled)
                },
            )
        }

        // Stats period window preference
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.ui_stats_periods),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    StatsPeriodMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.statsPeriodMode == mode,
                            onClick = { onSetStatsPeriodMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = StatsPeriodMode.entries.size,
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = StudyColors.FocusAccentDim,
                                activeContentColor = StudyColors.TextPrimary,
                                inactiveContainerColor = StudyColors.SurfaceElevated,
                                inactiveContentColor = StudyColors.TextSecondary,
                                activeBorderColor = StudyColors.FocusAccent,
                                inactiveBorderColor = StudyColors.BorderSubtle,
                            ),
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }
                Text(
                    text = when (uiState.statsPeriodMode) {
                        StatsPeriodMode.CALENDAR -> stringResource(R.string.ui_calendar_periods_today_this_week_mon_sun)
                        StatsPeriodMode.ROLLING -> stringResource(R.string.ui_rolling_windows_ending_now_last_24_hours)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                )
                SettingsToggleRow(
                    title = stringResource(R.string.ui_daily_target_streak),
                    subtitle = stringResource(R.string.ui_count_consecutive_days_that_meet_your_current),
                    checked = uiState.appearance.showStudyStreak,
                    onCheckedChange = onSetShowStudyStreak,
                )
            }
        }

        // Appearance card (compact Theme & Accent; clock font/background/awake live in Full Screen)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.ui_appearance),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = appearance.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeMode.entries.size,
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = StudyColors.FocusAccentDim,
                                activeContentColor = StudyColors.TextPrimary,
                                inactiveContainerColor = StudyColors.SurfaceElevated,
                                inactiveContentColor = StudyColors.TextSecondary,
                                activeBorderColor = StudyColors.FocusAccent,
                                inactiveBorderColor = StudyColors.BorderSubtle,
                            ),
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(AccentPalette.entries, key = { it.name }) { palette ->
                        val swatch = accentPreviewColor(palette, isDark = StudyColors.IsDark)
                        FilterChip(
                            selected = appearance.accentPalette == palette,
                            onClick = { onSetAccentPalette(palette) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                            },
                            label = { Text(palette.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudyColors.FocusAccentDim,
                                selectedLabelColor = StudyColors.TextPrimary,
                                containerColor = StudyColors.SurfaceElevated,
                                labelColor = StudyColors.TextSecondary,
                            ),
                        )
                    }
                }

            }
        }

        // Direct Portable Backup, Restore & Erase controls
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.ui_backup_data),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudyColors.TextPrimary,
                )
                Text(
                    text = stringResource(R.string.ui_offline_local_storage_backups_include_data_goals),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = { saveBackupLauncher.launch(onSuggestedBackupFileName()) },
                        enabled = !uiState.isDataOperationRunning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = StudyColors.FocusAccentDim,
                            contentColor = StudyColors.TextPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.ui_save_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            openBackupLauncher.launch(
                                arrayOf("application/json", "text/plain", "*/*")
                            )
                        },
                        enabled = !uiState.isDataOperationRunning,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            stringResource(R.string.ui_restore_backup),
                            color = StudyColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showEraseAllDialog = true },
                    enabled = !uiState.isDataOperationRunning,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudyColors.DangerAccent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.ui_erase_study_data), color = StudyColors.DangerAccent)
                }

                when (val status = uiState.dataOperationStatus) {
                    DataOperationStatus.Idle -> Unit
                    is DataOperationStatus.Success -> Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.BreakAccent,
                    )
                    is DataOperationStatus.Info -> Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextSecondary,
                    )
                    is DataOperationStatus.Error -> Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.DangerAccent,
                    )
                }
            }
        }

        SettingsCard(localized("App updates", "应用更新")) {
            val name = stringResource(R.string.app_name)
            Text("$name  ${BuildConfig.VERSION_NAME}", color = StudyColors.TextPrimary)
            SettingsToggleRow(
                title = localized("Check automatically", "自动检查更新"),
                subtitle = localized("Check GitHub on startup once a day. Downloads require confirmation.",
                    "启动时每天检查一次 GitHub，确认后才会下载。"),
                checked = updates.automatic,
                onCheckedChange = updates::changeAutomatic,
            )
            if (BuildConfig.DEBUG) {
                Text(localized("Dev runs separately. Release updates are only installed by the release app.",
                    "调试版与正式版独立安装。请在正式版中进行覆盖更新。"),
                    style = MaterialTheme.typography.bodyMedium, color = StudyColors.TextSecondary)
            }
            val checking = updates.step == UpdateStep.CHECKING
            Row {
                TextButton(onClick = { updates.checkUpdates() }, enabled = !checking) {
                    Text(if (checking) localized("Checking…", "正在检查…") else localized("Check now", "检查更新"))
                }
                TextButton(onClick = { openReleases(context) }) {
                    Text(localized("Release notes", "更新日志"))
                }
            }
            when (updates.step) {
                UpdateStep.CURRENT -> Text(localized("No newer release.", "暂无更新版本。"), color = StudyColors.TextSecondary)
                UpdateStep.OFFLINE -> Text(localized("Could not reach GitHub. Try again later.",
                    "暂时无法从 GitHub 获取版本信息，请稍后重试。"), color = StudyColors.DangerAccent)
                else -> Unit
            }
        }

        TextButton(
            onClick = {
                val sourceUrl = Uri.parse("https://github.com/cybai6767/TickNest")
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, sourceUrl))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, resources.getString(R.string.ui_no_browser_available), Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(stringResource(R.string.ui_project_on_github))
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }

    val pendingBackup = uiState.pendingBackupRestore
    if (pendingBackup != null) {
        val scopeNote = if (pendingBackup.settings != null) {
            stringResource(R.string.ui_this_replaces_your_current_subjects_saved_sessions, pendingBackup.schemaVersion)
        } else {
            stringResource(R.string.ui_this_legacy_schema_v1_archive_replaces_your)
        }
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isDataOperationRunning) onCancelPendingRestore()
            },
            containerColor = StudyColors.SurfaceElevated,
            title = {
                Text(
                    stringResource(R.string.ui_restore_backup_2),
                    style = MaterialTheme.typography.titleLarge,
                    color = StudyColors.TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.ui_validated_contents, pendingBackup.summaryLine),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextPrimary,
                    )
                    Text(
                        text = scopeNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextSecondary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmPendingRestore(context) },
                    enabled = !uiState.isDataOperationRunning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.FocusAccent,
                        contentColor = StudyColors.Canvas,
                    ),
                ) {
                    Text(stringResource(R.string.ui_restore), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelPendingRestore,
                    enabled = !uiState.isDataOperationRunning,
                ) {
                    Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
                }
            },
        )
    }

    if (showRemoveSoundDialog && alerts.hasCustomSound) {
        val importedSoundName = alerts.customSoundDisplayName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ui_custom_sound)
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isImportingSound) showRemoveSoundDialog = false
            },
            containerColor = StudyColors.SurfaceElevated,
            title = {
                Text(
                    stringResource(R.string.ui_remove_2, importedSoundName),
                    style = MaterialTheme.typography.titleLarge,
                    color = StudyColors.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(R.string.ui_remove_sound_confirmation, importedSoundName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveSoundDialog = false
                        previewPlayer.stop()
                        previewError = null
                        onRemoveCustomSound(context)
                    },
                    enabled = !uiState.isImportingSound,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.DangerAccent,
                        contentColor = StudyColors.TextPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.ui_remove_3), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRemoveSoundDialog = false },
                    enabled = !uiState.isImportingSound,
                ) {
                    Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
                }
            },
        )
    }

    if (showEraseAllDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isDataOperationRunning) showEraseAllDialog = false
            },
            containerColor = StudyColors.SurfaceElevated,
            title = {
                Text(
                    stringResource(R.string.ui_erase_all_study_data),
                    style = MaterialTheme.typography.titleLarge,
                    color = StudyColors.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(R.string.ui_this_permanently_deletes_all_saved_study_sessions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEraseAllDialog = false
                        onEraseAllStudyData()
                    },
                    enabled = !uiState.isDataOperationRunning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudyColors.DangerAccent,
                        contentColor = StudyColors.TextPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.ui_erase_data), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEraseAllDialog = false },
                    enabled = !uiState.isDataOperationRunning,
                ) {
                    Text(stringResource(R.string.ui_cancel), color = StudyColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = StudyColors.TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = StudyColors.TextSecondary)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}


@Composable
private fun SettingsCard(
    title: String? = null,
    titleAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = StudyColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    titleAction?.invoke()
                }
            }
            content()
        }
    }
}

@Composable
private fun BreakSoundPicker(
    title: String,
    studySoundLabel: String,
    selected: BreakSound,
    onSelect: (BreakSound) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = StudyColors.TextPrimary)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(BreakSound.entries, key = { it.name }) { sound ->
            FilterChip(
                selected = sound == selected,
                onClick = { onSelect(sound) },
                label = {
                    Text(
                        if (sound == BreakSound.DEFAULT) studySoundLabel else sound.label,
                        modifier = Modifier.widthIn(max = 240.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StudyColors.FocusAccentDim,
                    selectedLabelColor = StudyColors.TextPrimary,
                    containerColor = StudyColors.SurfaceElevated,
                    labelColor = StudyColors.TextSecondary,
                ),
            )
        }
    }
}


@Composable
private fun PreviewToneButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.ui_preview_tone))
    }
}

@Composable
private fun StudyAudioCard(
    settings: StudyAudioSettings,
    previewPlayer: AlertSoundPreviewPlayer,
    onImport: (Uri, (Boolean) -> Unit) -> Unit,
    onRemove: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onSetVolume: (Int) -> Unit,
) {
    val resources = LocalResources.current
    var volume by remember(settings.volumePercent) { mutableStateOf(settings.volumePercent.toFloat()) }
    var importing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = true
            error = null
            onImport(uri) { success ->
                importing = false
                if (!success) error = resources.getString(R.string.ui_choose_a_supported_audio_file_up_to)
            }
        }
    }

    SettingsCard(
        stringResource(R.string.ui_background_audio),
        titleAction = {
            PreviewToneButton(enabled = settings.trackId != null && !importing, onClick = {
                settings.trackId?.let { id ->
                    error = null
                    previewPlayer.playStudyAudio(id, volume / 100f) { error = it }
                }
            })
        },
    ) {
        Text(
            stringResource(R.string.ui_loop_an_audio_file_during_study_the),
            style = MaterialTheme.typography.bodySmall,
            color = StudyColors.TextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }, enabled = !importing) {
                Text(if (settings.trackId == null) stringResource(R.string.ui_choose_audio) else stringResource(R.string.ui_change_audio))
            }
            if (settings.trackId != null) {
                TextButton(onClick = {
                    previewPlayer.stop()
                    onRemove()
                    error = null
                }, enabled = !importing) { Text(stringResource(R.string.ui_remove_3)) }
            }
        }
        error?.let { Text(it, color = StudyColors.DangerAccent) }
        if (settings.trackId != null) {
            SettingsToggleRow(
                title = stringResource(R.string.ui_loop_during_study),
                subtitle = settings.trackName,
                checked = settings.enabled,
                onCheckedChange = onSetEnabled,
            )
            Text(stringResource(R.string.ui_background_volume, volume.toInt()), style = MaterialTheme.typography.labelMedium)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { onSetVolume(volume.toInt()) },
                valueRange = 0f..100f,
                modifier = Modifier.semantics { contentDescription = resources.getString(R.string.ui_background_volume_2) },
            )
        }
    }
}

package com.studytimer.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

internal fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching { context.startActivity(intent) }
}

internal enum class NotificationAction { NONE, ASK, OPEN_SETTINGS }

internal fun notificationAction(
    missingPermission: Boolean,
    askedBefore: Boolean,
    canAskAgain: Boolean,
    explicit: Boolean,
): NotificationAction = when {
    missingPermission && (!askedBefore || (explicit && canAskAgain)) -> NotificationAction.ASK
    explicit -> NotificationAction.OPEN_SETTINGS
    else -> NotificationAction.NONE
}

internal class NotificationAccess(
    val enabled: Boolean,
    val onTimerStart: () -> Unit,
    val onManage: () -> Unit,
)

private fun Context.needsNotificationPermission() =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

@Composable
internal fun rememberNotificationAccess(onGranted: () -> Unit): NotificationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val preferences = remember(context) { context.getSharedPreferences("notification_prompt", Context.MODE_PRIVATE) }
    fun enabledNow() = !context.needsNotificationPermission() &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    var enabled by remember(context) { mutableStateOf(enabledNow()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { enabled = enabledNow() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        enabled = enabledNow()
        if (granted && enabled) onGranted()
    }

    fun request(explicit: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (explicit) openAppNotificationSettings(context)
            return
        }
        val missing = context.needsNotificationPermission()
        val rationale = missing && activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        when (notificationAction(missing, preferences.getBoolean("asked", false), rationale, explicit)) {
            NotificationAction.ASK -> {
                preferences.edit { putBoolean("asked", true) }
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            NotificationAction.OPEN_SETTINGS -> openAppNotificationSettings(context)
            NotificationAction.NONE -> Unit
        }
    }

    return NotificationAccess(enabled, onTimerStart = { request(false) }, onManage = { request(true) })
}

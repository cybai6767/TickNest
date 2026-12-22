# TickNest｜时巢 · Privacy

TickNest stores sessions, drafts, subjects, goals, settings, and timer state in the app’s private storage on your Android device. Timing and statistics work offline without an account. There are no ads or analytics.

## App updates

From 0.0.3, TickNest uses internet access to check GitHub Releases on startup and when you tap **Check now**. Automatic checks are enabled by default and pause for 24 hours after a successful check. Turn them off in **Settings → App updates**. GitHub receives the network request, including your IP address and the app's user agent. Study records and settings stay on your device. GitHub links open in your browser.

The release app downloads an APK from GitHub only when requested. It verifies the file in private cache and grants the Android installer temporary read access to that file. Android may ask you to allow installations from TickNest and to confirm the update. The Dev app can check releases but does not request installation permission.

## Files and backups

TickNest can keep a GIF clock background and an optional looping study-audio file imported through Android's file picker. Both stay in app-private storage. A portable backup can include the clock GIF. The study-audio file stays on the device and can be selected again after moving to a new phone.

When you choose a clock photo or an alert sound, TickNest copies it into private storage. Android’s file picker gives the app access to the file you choose. For an imported notification sound, TickNest grants Android’s notification player read access to the private copy so it can play the alert.

**Settings → Backup & Data → Save Backup** saves a JSON file to the location you select. It includes saved sessions, subjects, goals, presets, preferences, and supported custom media. The file is unencrypted. If you choose a cloud-backed file provider in the picker, that provider handles the upload under its own settings. Anyone with access to the file can read it. Active timers and drafts are excluded. TickNest opts out of Android’s automatic backup.

**Restore Backup** previews the file before you confirm replacement of your study data. Restoring resets the active timer and clears drafts.

## Notifications and alarms

While the app is open and unlocked, TickNest plays timer cues locally and uses the vibration permission for enabled alerts. Sound and vibration respect the phone's ringer and Do Not Disturb modes. In the background, Android notification channels control these alerts.

On Android 13 and later, notification permission lets TickNest display timer controls and completion alerts. Their visibility on the lock screen follows your Android notification settings. Android’s exact alarm access lets timed sessions finish on schedule in the background. With that access off, Android may deliver the alarm later. After a reboot the app checks whether it needs to reschedule a timer.

On Android 16 and later, a running timer can appear as a Live Update. If you select a subject on the timer screen, its name appears in the notification and is saved with the draft. Android controls visibility on the lock screen. You can turn off Live Updates in system settings and keep regular timer notifications.

## Deletion

You can delete individual sessions and subjects or discard drafts. **Erase Study Data** clears study records and subject goals and stops the timer. It keeps your daily target, timer presets, appearance, and imported media. To remove all private app data, use Android’s **Clear storage** or uninstall TickNest. Delete exported backup files separately wherever you saved them.

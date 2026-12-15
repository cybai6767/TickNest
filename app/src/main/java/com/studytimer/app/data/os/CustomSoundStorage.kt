// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.data.os

import android.content.Context
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.studytimer.app.i18n.localized
import com.studytimer.app.i18n.userMessageOrNull
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

sealed interface CustomSoundImportResult {
    data class Success(
        val fileName: String,
        val displayName: String,
        val revision: Long,
    ) : CustomSoundImportResult

    data class Error(val message: String) : CustomSoundImportResult
}

/**
 * Stores a user-selected local audio clip inside app-private storage (`filesDir/custom_sounds/`)
 * and exposes strictly that file via a non-exported `FileProvider` so Android's SystemUI
 * notification channels can play it without requesting broad external storage permissions.
 *
 * Callers MUST hold [soundOpMutex] across the full read -> stage -> DataStore/channel commit ->
 * old-file cleanup sequence so replacement never deletes the previous sound before the new sound,
 * DataStore entry, and NotificationChannel are all committed.
 */
object CustomSoundStorage {
    private const val DIR_NAME = "custom_sounds"
    private const val MAX_BYTES = 10L * 1024L * 1024L // 10 MB safety ceiling
    private const val MAX_DISPLAY_NAME_CHARS = 48

    private val ALLOWED_EXTENSIONS = setOf("mp3", "ogg", "wav", "m4a", "flac", "aac", "opus")

    /** Serializes all custom sound imports, replacements, and removals process-wide. */
    val soundOpMutex = Mutex()

    fun soundsDir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME)

    fun soundFile(context: Context, fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return null
        val file = File(soundsDir(context), fileName)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun contentUriFor(context: Context, fileName: String?): Uri? {
        val file = soundFile(context, fileName) ?: return null
        val appContext = context.applicationContext
        return runCatching {
            FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.soundprovider",
                file,
            )
        }.getOrNull()
    }

    /**
     * Grants read permission to Android's SystemUI / framework notification sound player so
     * NotificationChannel.setSound(contentUri, ...) can stream the private FileProvider URI.
     */
    fun grantSystemReadPermission(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        listOf("com.android.systemui", "android").forEach { targetPkg ->
            runCatching {
                appContext.grantUriPermission(
                    targetPkg,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    fun deleteSoundFile(context: Context, fileName: String?) {
        val file = soundFile(context, fileName) ?: return
        runCatching { file.delete() }
    }

    /**
     * Copies, validates (requiring a real playable audio track), and atomically commits the
     * replacement clip to `custom_sounds/custom_alert_v{nextRevision}.{ext}` WITHOUT deleting any
     * existing clip. Caller deletes the prior clip ONLY after DataStore & new NotificationChannel
     * creation succeed.
     */
    suspend fun stageImportFromUri(
        context: Context,
        sourceUri: Uri,
        nextRevision: Long,
    ): CustomSoundImportResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val displayName = resolveDisplayName(appContext, sourceUri)
        val ext = resolveSafeExtension(resolver.getType(sourceUri), displayName)

        val dir = soundsDir(appContext)
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext CustomSoundImportResult.Error(localized("Unable to prepare local sound storage.", "无法准备本地音频存储空间。"))
        }

        val targetName = "custom_alert_v${nextRevision}.$ext"
        val tempFile = File(dir, "$targetName.tmp")
        val finalFile = File(dir, targetName)

        try {
            val input = resolver.openInputStream(sourceUri)
                ?: return@withContext CustomSoundImportResult.Error(localized("Could not read the selected audio file.", "无法读取所选音频。"))
            var copiedBytes = 0L
            input.use { src ->
                tempFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        copiedBytes += read
                        if (copiedBytes > MAX_BYTES) {
                            throw IOException(localized("Audio clip is larger than 10 MB.", "音频不能超过 10 MB。"))
                        }
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            if (copiedBytes <= 0L) {
                tempFile.delete()
                return@withContext CustomSoundImportResult.Error(localized("Selected audio file is empty.", "所选音频为空。"))
            }

            if (!hasPlayableAudioTrack(tempFile)) {
                tempFile.delete()
                return@withContext CustomSoundImportResult.Error(localized("Selected file does not contain a playable audio track.", "所选文件没有可播放的音轨。"))
            }

            if (finalFile.exists()) {
                finalFile.delete()
            }
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val contentUri = contentUriFor(appContext, targetName)
                ?: throw IOException(localized("Could not create notification URI for imported sound.", "无法为导入的提示音创建通知链接。"))
            grantSystemReadPermission(appContext, contentUri)

            CustomSoundImportResult.Success(
                fileName = targetName,
                displayName = displayName,
                revision = nextRevision,
            )
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { finalFile.delete() }
            val msg = t.userMessageOrNull()
                ?: localized("Could not import the selected audio file.", "无法导入所选音频。")
            CustomSoundImportResult.Error(msg)
        }
    }

    /**
     * Strictly verifies BOTH:
     * 1. At least one actual `audio/` track is present via [MediaExtractor] (rejects video-only
     *    containers mislabeled as audio or arbitrary non-audio files).
     * 2. [MediaPlayer.prepare] succeeds with positive duration so Android's audio pipeline can
     *    actually decode and play the clip.
     */
    private fun hasPlayableAudioTrack(file: File): Boolean {
        val hasAudioTrack = runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                var foundAudio = false
                for (i in 0 until extractor.trackCount) {
                    val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                    if (mime != null && mime.startsWith("audio/", ignoreCase = true)) {
                        foundAudio = true
                        break
                    }
                }
                foundAudio
            } finally {
                runCatching { extractor.release() }
            }
        }.getOrDefault(false)
        if (!hasAudioTrack) return false

        return runCatching {
            val player = MediaPlayer()
            try {
                player.setDataSource(file.absolutePath)
                player.prepare()
                player.duration > 0
            } finally {
                runCatching { player.release() }
            }
        }.getOrDefault(false)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val raw = queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: localized("Custom Sound", "自定义提示音")
        val cleaned = raw.substringAfterLast('/').trim()
        return cleaned.take(MAX_DISPLAY_NAME_CHARS).ifBlank { localized("Custom Sound", "自定义提示音") }
    }

    private fun resolveSafeExtension(mimeType: String?, displayName: String): String {
        val fromMime = when (mimeType?.lowercase()) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/wav", "audio/x-wav", "audio/vnd.wave" -> "wav"
            "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/aac" -> "aac"
            "audio/opus" -> "opus"
            else -> null
        }
        if (fromMime != null) return fromMime
        val extFromName = displayName.substringAfterLast('.', "").lowercase()
        return if (extFromName in ALLOWED_EXTENSIONS) extFromName else "m4a"
    }

    fun readSoundBytes(context: Context, fileName: String?): ByteArray? {
        val file = soundFile(context, fileName) ?: return null
        val len = file.length()
        if (len <= 0L || len > MAX_BYTES) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    /**
     * Stages and strictly validates raw audio bytes from a portable backup (`MediaExtractor` audio
     * track + `MediaPlayer.prepare()` duration > 0) into `custom_alert_v{nextRevision}.{ext}`
     * WITHOUT deleting any existing sound clip.
     */
    suspend fun stageImportFromBytes(
        context: Context,
        displayName: String,
        extension: String,
        bytes: ByteArray,
        nextRevision: Long,
    ): CustomSoundImportResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val ext = extension.trim().lowercase()
        if (ext !in ALLOWED_EXTENSIONS) {
            return@withContext CustomSoundImportResult.Error(localized("Unsupported audio format '$ext'.", "不支持「${ext}」音频格式。"))
        }
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_BYTES) {
            return@withContext CustomSoundImportResult.Error(localized("Backup audio clip size is out of bounds.", "备份中的音频大小超出限制。"))
        }
        val cleanName = displayName.substringAfterLast('/').trim().take(MAX_DISPLAY_NAME_CHARS)
            .ifBlank { localized("Custom Sound", "自定义提示音") }

        val dir = soundsDir(appContext)
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext CustomSoundImportResult.Error(localized("Unable to prepare local sound storage.", "无法准备本地音频存储空间。"))
        }

        val targetName = "custom_alert_v${nextRevision}.$ext"
        val tempFile = File(dir, "$targetName.tmp")
        val finalFile = File(dir, targetName)
        try {
            tempFile.outputStream().use { out ->
                out.write(bytes)
                out.flush()
            }
            if (!hasPlayableAudioTrack(tempFile)) {
                tempFile.delete()
                return@withContext CustomSoundImportResult.Error(localized("Backup sound does not contain a playable audio track.", "备份中的音频没有可播放的音轨。"))
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            val contentUri = contentUriFor(appContext, targetName)
                ?: throw IOException(localized("Could not create notification URI for restored sound.", "无法为恢复的提示音创建通知链接。"))
            grantSystemReadPermission(appContext, contentUri)
            CustomSoundImportResult.Success(
                fileName = targetName,
                displayName = cleanName,
                revision = nextRevision,
            )
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { finalFile.delete() }
            val msg = t.userMessageOrNull()
                ?: localized("Could not stage backup audio clip.", "无法暂存备份中的音频。")
            CustomSoundImportResult.Error(msg)
        }
    }
}

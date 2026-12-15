// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.data.os

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.studytimer.app.i18n.localized
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class ImportedStudyTrack(val id: String, val name: String)

internal object StudyAudioStorage {
    private const val MAX_BYTES = 32L * 1024 * 1024

    fun trackFile(context: Context, id: String): File =
        File(context.filesDir, "study-audio-$id")

    suspend fun import(context: Context, uri: Uri): ImportedStudyTrack? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val trackId = UUID.randomUUID().toString()
        val file = trackFile(context, trackId)
        var success = false
        try {
            val name = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull()?.trim()?.take(100)?.takeIf { it.isNotBlank() } ?: localized("Local audio", "本地音频")
            val input = resolver.openInputStream(uri) ?: return@withContext null
            input.use { source ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= MAX_BYTES)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                if ((0 until extractor.trackCount).none { index ->
                        extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                    }
                ) return@withContext null
            } finally {
                extractor.release()
            }
            success = true
            ImportedStudyTrack(trackId, name)
        } catch (_: Exception) {
            null
        } finally {
            if (!success) file.delete()
        }
    }
}

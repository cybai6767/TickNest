package com.studytimer.app.domain.model

internal object ClockImage {
    const val MAX_BYTES = 4 * 1024 * 1024

    fun isGif(bytes: ByteArray): Boolean {
        if (bytes.size < 6) return false
        val signature = String(bytes, 0, 6, Charsets.US_ASCII)
        return signature == "GIF87a" || signature == "GIF89a"
    }
}

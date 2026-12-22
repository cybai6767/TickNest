package com.studytimer.app.update

import java.net.URI
import java.io.File
import java.security.MessageDigest

internal const val REPOSITORY = "cybai6767/TickNest"
internal const val RELEASES = "https://github.com/$REPOSITORY/releases"
internal const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L

internal data class Release(val version: String, val notes: String, val apk: ApkAsset?)
internal data class ApkAsset(val url: String, val bytes: Long, val sha256: String) {
    fun matches(file: File): Boolean {
        if (!file.isFile || file.length() != bytes) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHexString() == sha256
    }
}

private val versionPattern = Regex("""(?:0|[1-9][0-9]{0,8})(?:\.(?:0|[1-9][0-9]{0,8})){2}""")

internal fun newerVersion(tag: String, current: String): String? {
    val candidate = tag.removePrefix("v")
    require(versionPattern.matches(candidate) && versionPattern.matches(current))
    val next = candidate.split('.').map(String::toInt)
    val local = current.split('.').map(String::toInt)
    val index = next.indices.firstOrNull { next[it] != local[it] } ?: return null
    return candidate.takeIf { next[index] > local[index] }
}

internal fun checkedAsset(tag: String, name: String, url: String, bytes: Long, digest: String): ApkAsset? {
    val version = tag.removePrefix("v")
    if (!versionPattern.matches(version) || name != "TickNest-$version.apk") return null
    if (url != "$RELEASES/download/$tag/$name" || bytes !in 1..128L * 1024 * 1024) return null
    if (!digest.matches(Regex("sha256:[0-9a-fA-F]{64}"))) return null
    return ApkAsset(url, bytes, digest.substringAfter(':').lowercase())
}

internal fun trustedEndpoint(uri: URI): Boolean =
    uri.scheme == "https" && uri.userInfo == null && uri.port in setOf(-1, 443) &&
        uri.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
            "objects.githubusercontent.com", "github-releases.githubusercontent.com")

internal data class PackageIdentity(
    val id: String,
    val version: String?,
    val code: Long,
    val signers: Set<String>,
    val debuggable: Boolean,
) {
    fun accepts(candidate: PackageIdentity, expectedVersion: String): Boolean =
        !debuggable && !candidate.debuggable && id == candidate.id &&
            candidate.version == expectedVersion && candidate.code > code &&
            signers.isNotEmpty() && signers == candidate.signers
}

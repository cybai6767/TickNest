package com.studytimer.app.update

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.studytimer.app.BuildConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection

// All network and package parsing work runs on Dispatchers.IO.
private fun <T> request(url: String, read: (InputStream) -> T): T {
    var uri = URI(url)
    repeat(5) {
        require(trustedEndpoint(uri))
        val http = uri.toURL().openConnection() as HttpsURLConnection
        try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 10_000
            http.readTimeout = 20_000
            http.useCaches = false
            http.setRequestProperty("User-Agent", "TickNest-Android")
            http.setRequestProperty("Accept-Encoding", "identity")
            when (http.responseCode) {
                200 -> return http.inputStream.use(read)
                301, 302, 303, 307, 308 -> uri = uri.resolve(requireNotNull(http.getHeaderField("Location")))
                else -> throw IOException("HTTP ${http.responseCode}")
            }
        } finally {
            http.disconnect()
        }
    }
    throw IOException("Too many redirects")
}

internal fun latestRelease(): Release? {
    val json = request("https://api.github.com/repos/$REPOSITORY/releases/latest") { input ->
        val data = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(data.size() + count <= 1024 * 1024)
            data.write(buffer, 0, count)
        }
        JSONObject(data.toString("UTF-8"))
    }
    check(!json.getBoolean("draft") && !json.getBoolean("prerelease"))
    val tag = json.getString("tag_name")
    val version = newerVersion(tag, BuildConfig.VERSION_NAME) ?: return null
    val assets = json.getJSONArray("assets")
    val apk = (0 until assets.length()).firstNotNullOfOrNull { index ->
        val asset = assets.getJSONObject(index)
        checkedAsset(tag, asset.optString("name"), asset.optString("browser_download_url"),
            asset.optLong("size"), asset.optString("digest"))
    }
    return Release(version, json.optString("body").take(6000).trim(), apk)
}

internal class InvalidUpdate : Exception()

internal suspend fun downloadUpdate(context: Context, release: Release, progress: (Int) -> Unit): File {
    check(!BuildConfig.DEBUG)
    val asset = requireNotNull(release.apk)
    val directory = File(context.cacheDir, "updates")
    check(directory.isDirectory || directory.mkdirs())
    // Keep at most one completed download, even across version upgrades.
    val target = File(directory, "TickNest.apk")
    if (target.isFile && verified(context, target, release)) return target
    val temp = File.createTempFile("download-", ".apk", directory)
    val coroutine = currentCoroutineContext()
    try {
        request(asset.url) { input ->
            temp.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                var bytes = 0L
                while (true) {
                    coroutine.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    bytes += count
                    if (bytes > asset.bytes) throw InvalidUpdate()
                    output.write(buffer, 0, count)
                    progress((bytes * 100 / asset.bytes).toInt())
                }
            }
        }
        coroutine.ensureActive()
        if (!verified(context, temp, release)) throw InvalidUpdate()
        check(temp.renameTo(target))
        return target
    } finally {
        temp.delete()
    }
}

@Suppress("DEPRECATION")
internal fun verified(context: Context, apk: File, release: Release): Boolean {
    val asset = release.apk ?: return false
    if (BuildConfig.DEBUG || !asset.matches(apk)) return false
    val pm = context.packageManager
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
    val installed = pm.getPackageInfo(context.packageName, flags).identity()
    val candidate = pm.getPackageArchiveInfo(apk.absolutePath, flags)?.identity() ?: return false
    return installed.accepts(candidate, release.version)
}

@Suppress("DEPRECATION")
private fun PackageInfo.identity(): PackageIdentity {
    val certificates = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures
    return PackageIdentity(
        id = packageName,
        version = versionName,
        code = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong(),
        signers = certificates.orEmpty().map { it.toCharsString() }.toSet(),
        debuggable = (applicationInfo?.flags ?: ApplicationInfo.FLAG_DEBUGGABLE) and
            ApplicationInfo.FLAG_DEBUGGABLE != 0,
    )
}

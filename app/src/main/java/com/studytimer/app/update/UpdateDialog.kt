package com.studytimer.app.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.studytimer.app.BuildConfig
import com.studytimer.app.R
import com.studytimer.app.i18n.localized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun openReleases(context: Context) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, RELEASES.toUri())) }
        .onFailure { Toast.makeText(context, R.string.ui_no_browser_available, Toast.LENGTH_SHORT).show() }
}

@Composable
internal fun UpdateDialog(updates: UpdateViewModel) {
    val release = updates.release ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var verifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val step = updates.step
    val browserOnly = BuildConfig.DEBUG || release.apk == null || step == UpdateStep.INVALID
    val installError = localized("Couldn't open the installer. Check installation permissions.",
        "无法打开安装程序，请检查系统安装权限。")

    fun install() {
        if (BuildConfig.DEBUG || verifying || updates.step != UpdateStep.READY) return
        verifying = true
        scope.launch {
            try {
                val file = updates.verifiedApk() ?: return@launch
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.soundprovider", file)
                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    clipData = ClipData.newRawUri("TickNest", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
                updates.dismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                error = installError
            } finally {
                verifying = false
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!BuildConfig.DEBUG && context.packageManager.canRequestPackageInstalls()) install()
        else error = localized("Allow this source to install updates, then try again.",
            "尚未允许时巢安装更新。授权后可以重试。")
    }

    AlertDialog(
        onDismissRequest = { if (!verifying) updates.dismiss() },
        title = { Text(localized("TickNest ${release.version}", "时巢 ${release.version}")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    UpdateStep.DOWNLOADING -> {
                        Text(localized("Downloading", "正在下载") + " ${updates.progress}%")
                        LinearProgressIndicator(progress = { updates.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    UpdateStep.READY -> Text(localized(
                        "Verified. Android may ask you to allow installs from this source. Confirm the update to keep your data.",
                        "安装包已校验。首次安装可能需要允许时巢安装应用。请在系统界面确认更新，原有数据会保留。"))
                    UpdateStep.FAILED -> Text(localized("Download failed. Check your connection and storage.",
                        "下载失败，请检查网络和可用存储空间。"))
                    UpdateStep.INVALID -> Text(localized("Package verification failed. Installation stopped.",
                        "安装包校验失败，已停止安装。请核对版本和签名。"))
                    else -> {
                        if (browserOnly) Text(if (BuildConfig.DEBUG)
                            localized("Dev is separate from the release app.", "调试版独立安装，仅查看正式版更新。")
                        else localized("No verifiable APK is available.", "此版本暂无可校验的安装包。"))
                        Text(release.notes.ifBlank { localized("A new version is available.", "有新版本可用。") })
                    }
                }
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            if (step != UpdateStep.DOWNLOADING) {
                TextButton(enabled = !verifying, onClick = {
                    error = null
                    when {
                        browserOnly -> openReleases(context)
                        step != UpdateStep.READY -> updates.download()
                        else -> try {
                            if (context.packageManager.canRequestPackageInstalls()) install()
                            else permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                "package:${context.packageName}".toUri()))
                        } catch (_: RuntimeException) {
                            error = installError
                        }
                    }
                }) {
                    Text(when {
                        browserOnly -> localized("View on GitHub", "前往 GitHub")
                        verifying -> localized("Verifying…", "正在校验…")
                        step == UpdateStep.READY -> localized("Install update", "覆盖安装")
                        step == UpdateStep.FAILED -> localized("Retry", "重试")
                        else -> localized("Download update", "下载更新")
                    })
                }
            }
        },
        dismissButton = {
            TextButton(onClick = updates::dismiss, enabled = !verifying) {
                Text(if (step == UpdateStep.DOWNLOADING) localized("Cancel", "取消下载") else localized("Later", "稍后"))
            }
        },
    )
}

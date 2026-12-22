package com.rcmiku.music.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rcmiku.music.update.AppUpdateManager
import com.rcmiku.music.update.AvailableUpdate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun AppUpdateDialog(
    update: AvailableUpdate,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val apkSizeMb = if (update.apkSizeBytes > 0L) {
        String.format("%.2f MB", update.apkSizeBytes / (1024f * 1024f))
    } else "未知大小"

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        title = {
            Text("发现新版本 ${update.tagName}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${update.title} · 安装包 $apkSizeMb",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (update.changelog.isNotBlank()) {
                    Text(
                        text = update.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "正在下载：${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isDownloading) {
                TextButton(
                    onClick = {
                        downloadJob?.cancel()
                        downloadJob = null
                        isDownloading = false
                        progress = 0f
                    }
                ) { Text("取消下载") }
            } else {
                Button(
                    enabled = !update.rawDownloadUrl.isNullOrBlank(),
                    onClick = {
                        if (!AppUpdateManager.canRequestPackageInstalls(context)) {
                            Toast.makeText(
                                context,
                                "请先开启“允许安装未知应用”，返回后重试安装",
                                Toast.LENGTH_LONG
                            ).show()
                            AppUpdateManager.openInstallUnknownAppsSettings(context)
                            return@Button
                        }
                        isDownloading = true
                        progress = 0f
                        downloadJob = scope.launch {
                            AppUpdateManager.downloadApk(
                                context = context,
                                update = update,
                                onProgress = { p -> progress = p }
                            ).onSuccess { file ->
                                isDownloading = false
                                AppUpdateManager.installApk(context, file).onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "调起安装器失败：${err.message}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                onDismiss()
                            }.onFailure { err ->
                                isDownloading = false
                                if (err !is kotlinx.coroutines.CancellationException) {
                                    Toast.makeText(
                                        context,
                                        err.message ?: "下载失败，可尝试浏览器打开或填写加速前缀",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }
                ) {
                    Text("立即下载安装")
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                AppUpdateManager.ignoreVersion(context, update.tagName)
                                onDismiss()
                            }
                        }
                    ) { Text("忽略") }
                    TextButton(
                        onClick = {
                            AppUpdateManager.openInBrowser(context, update.htmlUrl)
                            onDismiss()
                        }
                    ) { Text("浏览器打开") }
                }
            }
        }
    )
}

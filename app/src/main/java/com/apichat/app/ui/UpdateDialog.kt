package com.apichat.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apichat.app.BuildConfig
import java.io.File

/** 更新提示：下载进度、安装、失败时用浏览器打开的兜底 */
@Composable
fun UpdateDialog(viewModel: ChatViewModel) {
    val state by viewModel.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val info = state.info

    if (info == null) {
        val message = state.message ?: return
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdate,
            title = { Text("检查更新") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissUpdate) { Text("知道了") }
            }
        )
        return
    }

    if (state.downloading) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("正在下载 v${info.versionName}") },
            text = {
                Column {
                    if (state.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${(state.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "正在连接下载源…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {}
        )
        return
    }

    AlertDialog(
        onDismissRequest = viewModel::dismissUpdate,
        title = { Text("发现新版本 v${info.versionName}") },
        text = {
            Column {
                if (info.notes.isNotBlank()) {
                    Text(
                        text = info.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                state.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "当前版本 v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            when {
                state.readyFile != null -> TextButton(
                    onClick = { installApk(context, state.readyFile!!) }
                ) {
                    Text("安装")
                }

                state.error != null && info.pageUrl.isNotBlank() -> TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl)))
                        }
                    }
                ) {
                    Text("浏览器打开")
                }

                else -> TextButton(onClick = { viewModel.downloadUpdate(context) }) {
                    Text("下载更新")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::dismissUpdate) { Text("稍后") }
        }
    )
}

private fun installApk(context: Context, file: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

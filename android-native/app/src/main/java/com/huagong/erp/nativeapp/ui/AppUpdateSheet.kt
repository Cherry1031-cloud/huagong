package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.BuildConfig
import kotlinx.coroutines.launch

/**
 * Global update dialog: shows when a newer APK is published on the backend.
 * Downloads in-app with progress and then launches the system installer.
 */
@Composable
fun AppUpdateHost() {
    val updater = AppGraph.updater
    val state = updater.state
    val info = state.info ?: return
    val force = info.force
    val scope = rememberCoroutineScope()
    val dismissible = !force && !state.downloading

    Dialog(
        onDismissRequest = { if (dismissible) updater.dismiss() },
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.xl),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(Modifier.padding(AppSpacing.xl)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccentIcon(
                        Icons.Outlined.Download,
                        AppAccent.Blue,
                        size = 46.dp,
                        iconSize = 24.dp,
                        shape = RoundedCornerShape(15.dp)
                    )
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "发现新版本 ${info.versionName}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            buildString {
                                append("当前版本 ${BuildConfig.VERSION_NAME}")
                                if (info.fileSize > 0) append(" · 安装包 ${formatApkSize(info.fileSize)}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.lg))
                if (info.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier
                                .heightIn(max = 200.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(AppSpacing.md)
                        ) {
                            Text(
                                "更新内容",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(info.notes, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.lg))
                }
                if (state.downloading || state.downloaded) {
                    ThinProgress(
                        progress = if (state.downloaded) 1f else state.progress,
                        color = AppAccent.Blue,
                        height = 8.dp
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        if (state.downloaded) "下载完成，点击下方按钮安装"
                        else "正在下载 ${(state.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(AppSpacing.md))
                }
                if (state.error != null) {
                    NoticeCard(state.error!!, Icons.Outlined.Warning, AppAccent.Rose)
                    Spacer(Modifier.height(AppSpacing.md))
                }
                if (force && !state.downloaded) {
                    Text(
                        "当前版本已停止支持，请完成更新后继续使用。",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppAccent.Rose
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                }
                PrimaryButton(
                    text = when {
                        state.downloaded -> "立即安装"
                        state.downloading -> "下载中…"
                        else -> "立即更新"
                    },
                    loading = state.downloading,
                    enabled = !state.downloading,
                    icon = Icons.Outlined.Download,
                    onClick = {
                        if (state.downloaded) {
                            updater.install()
                        } else {
                            scope.launch { updater.download() }
                        }
                    }
                )
                if (!force) {
                    Spacer(Modifier.height(AppSpacing.xs))
                    TextButton(
                        onClick = { updater.dismiss() },
                        enabled = !state.downloading,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(if (state.downloaded) "稍后安装" else "稍后再说")
                    }
                }
            }
        }
    }
}

private fun formatApkSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.2f MB", bytes / 1024.0 / 1024.0)
    else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
}

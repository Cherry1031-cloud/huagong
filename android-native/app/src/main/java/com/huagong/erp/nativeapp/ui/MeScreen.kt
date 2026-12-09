@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.BuildConfig
import com.huagong.erp.nativeapp.data.AppVersion
import com.huagong.erp.nativeapp.data.Profile
import kotlinx.coroutines.launch

@Composable
fun MeScreen(onOpenPayroll: () -> Unit) {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var profile by remember { mutableStateOf<Profile?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var appVersion by remember { mutableStateOf<AppVersion?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            profile = api.profile()
        } catch (e: Exception) {
            error = e.message ?: "加载个人信息失败"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    profile?.realName?.takeIf { it.isNotBlank() }
                        ?: profile?.username
                        ?: session.userName.ifBlank { "用户" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(
                        profile?.username,
                        profile?.deptName,
                        profile?.postName
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (loading) {
                    Spacer(Modifier.height(6.dp))
                    Text("加载中…", style = MaterialTheme.typography.bodySmall)
                }
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        ElevatedCard(onClick = onOpenPayroll, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Payments, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text("我的工资条", modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ChevronRight, contentDescription = null)
            }
        }

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("应用更新", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (updateMessage == null) "当前版本 ${BuildConfig.VERSION_NAME}"
                    else updateMessage!!,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (checkingUpdate) return@Button
                        checkingUpdate = true
                        updateMessage = null
                        scope.launch {
                            try {
                                val info = api.appVersion()
                                if (info.versionCode > BuildConfig.VERSION_CODE) {
                                    appVersion = info
                                } else {
                                    updateMessage = "已是最新版本 ${info.versionName}"
                                }
                            } catch (e: Exception) {
                                updateMessage = e.message ?: "检查更新失败"
                            } finally {
                                checkingUpdate = false
                            }
                        }
                    }
                ) {
                    Text(if (checkingUpdate) "检查中…" else "检查更新")
                }
            }
        }

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("服务器", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text(session.serverUrl, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text("登录账号", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Text(session.userName, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(
                    "版本 ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        appVersion?.let { info ->
            AlertDialog(
                onDismissRequest = { appVersion = null },
                title = { Text("发现新版本 ${info.versionName}") },
                text = {
                    Text(info.notes.ifBlank { "建议升级到最新版本。" })
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (info.downloadUrl.isBlank()) {
                                updateMessage = "服务端未配置 APK 下载地址"
                            } else {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                    )
                                }.onFailure { updateMessage = "无法打开下载地址" }
                            }
                            appVersion = null
                        }
                    ) { Text("下载更新") }
                },
                dismissButton = {
                    TextButton(onClick = { appVersion = null }) { Text(if (info.force) "稍后" else "取消") }
                }
            )
        }

        Button(
            onClick = {
                scope.launch {
                    api.logout()
                    session.clearLogin()
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Outlined.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("退出登录")
        }
    }
}

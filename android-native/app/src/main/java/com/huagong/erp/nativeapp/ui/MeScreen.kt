@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.BuildConfig
import com.huagong.erp.nativeapp.data.Profile
import kotlinx.coroutines.launch

@Composable
fun MeScreen(onOpenPayroll: () -> Unit, onOpenLeave: () -> Unit, onOpenKpi: () -> Unit = {}) {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    val updater = AppGraph.updater
    val updateState = updater.state

    var profile by remember { mutableStateOf<Profile?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var confirmLogout by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }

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

    if (showChangePassword) {
        ChangePasswordScreen(forced = false, onDone = { showChangePassword = false })
        return
    }

    val displayName = profile?.realName?.takeIf { it.isNotBlank() }
        ?: profile?.username
        ?: session.userName.ifBlank { "用户" }
    val avatarText = displayName.take(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // ---- 个人资料头图 ----
        Appear {
            GradientHero {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HeroAvatar(text = avatarText, size = 58)
                        Spacer(Modifier.width(AppSpacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                displayName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                profile?.username ?: session.userName.ifBlank { "-" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f)
                            )
                        }
                        GlassTag("企业成员")
                    }
                    Spacer(Modifier.height(AppSpacing.lg))
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        GlassTag(profile?.deptName?.takeIf { it.isNotBlank() } ?: "未分配部门")
                        GlassTag(profile?.postName?.takeIf { it.isNotBlank() } ?: "未设置岗位")
                    }
                    if (loading) {
                        Spacer(Modifier.height(AppSpacing.sm))
                        Text(
                            "资料加载中…",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    if (error != null) {
                        Spacer(Modifier.height(AppSpacing.xs))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                error!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFD7D7),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { reload++ }) {
                                Text("重试", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        SectionHeader("常用服务", "申请与薪酬自助")

        Appear(delayMillis = 60) {
            AppCard {
                SettingsRow(
                    icon = Icons.Outlined.EventBusy,
                    title = "请假申请",
                    subtitle = "提交请假、查看审批进度",
                    accent = AppAccent.Rose
                ) { onOpenLeave() }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = AppSpacing.lg),
                    thickness = AppSizes.hairline,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                SettingsRow(
                    icon = Icons.Outlined.Analytics,
                    title = "我的绩效",
                    subtitle = "业绩与考勤得分、绩效工资明细",
                    accent = AppAccent.Violet
                ) { onOpenKpi() }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = AppSpacing.lg),
                    thickness = AppSizes.hairline,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                SettingsRow(
                    icon = Icons.Outlined.Payments,
                    title = "我的工资条",
                    subtitle = "查看历史工资与个税",
                    accent = AppAccent.Emerald
                ) { onOpenPayroll() }
            }
        }

        Appear(delayMillis = 120) {
            AppCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !updateState.checking && !updateState.downloading) {
                            scope.launch { updater.checkManual() }
                        }
                        .padding(AppSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccentIcon(Icons.Outlined.Refresh, AppAccent.Blue)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "应用更新",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            updateState.message
                                ?: updateState.error
                                ?: "当前版本 ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState.error != null) AppAccent.Rose
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { scope.launch { updater.checkManual() } },
                        enabled = !updateState.checking && !updateState.downloading
                    ) {
                        Text(if (updateState.checking) "检查中…" else "检查更新")
                    }
                }
            }
        }

        Appear(delayMillis = 160) {
            AppCard {
                Column(Modifier.padding(AppSpacing.lg)) {
                    Text(
                        "账号信息",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    // 正式包不展示服务器地址，只有调试包给实施看。
                    if (BuildConfig.DEBUG) {
                        InfoRow("服务器", session.serverUrl)
                    }
                    InfoRow("登录账号", session.userName.ifBlank { "-" })
                    InfoRow("当前版本", BuildConfig.VERSION_NAME)
                }
                HorizontalDivider(
                    thickness = AppSizes.hairline,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                SettingsRow(
                    icon = Icons.Outlined.Lock,
                    title = "修改登录密码",
                    subtitle = "建议定期更换，保护账号与数据安全",
                    accent = AppAccent.Teal
                ) { showChangePassword = true }
            }
        }

        Spacer(Modifier.height(AppSpacing.xs))

        OutlinedButton(
            onClick = { confirmLogout = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSizes.buttonHeight),
            shape = RoundedCornerShape(AppRadius.md),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.Logout,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text("退出登录", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
        }

        if (confirmLogout) {
            AlertDialog(
                onDismissRequest = { confirmLogout = false },
                title = { Text("退出登录") },
                text = { Text("退出后需要重新输入账号密码登录，确定退出吗？") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmLogout = false
                            scope.launch {
                                api.logout()
                                session.clearLogin()
                            }
                        }
                    ) { Text("确定退出", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmLogout = false }) { Text("取消") }
                }
            )
        }
    }
}

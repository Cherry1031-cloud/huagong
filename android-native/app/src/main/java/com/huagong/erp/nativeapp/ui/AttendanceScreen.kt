package com.huagong.erp.nativeapp.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.ClockRecord
import com.huagong.erp.nativeapp.data.ClockStatus
import com.huagong.erp.nativeapp.data.WifiSnapshot
import com.huagong.erp.nativeapp.util.hasWifiPermissions
import com.huagong.erp.nativeapp.util.readWifi
import com.huagong.erp.nativeapp.util.requiredWifiPermissions
import kotlinx.coroutines.launch

@Composable
fun AttendanceScreen() {
    val context = LocalContext.current
    val api = AppGraph.api
    val scope = rememberCoroutineScope()

    var wifi by remember { mutableStateOf(WifiSnapshot()) }
    var status by remember { mutableStateOf<ClockStatus?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    var pendingType by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        wifi = readWifi(context)
        reload++
    }

    LaunchedEffect(Unit) {
        if (!hasWifiPermissions(context)) {
            permissionLauncher.launch(requiredWifiPermissions())
        }
    }

    LaunchedEffect(reload) {
        wifi = readWifi(context)
        loading = true
        error = null
        try {
            status = api.clockStatus(wifi)
        } catch (e: Exception) {
            error = e.message ?: "加载考勤状态失败"
        } finally {
            loading = false
        }
    }

    fun submitClock(type: String, fieldReason: String?) {
        submitting = true
        dialogError = null
        message = null
        scope.launch {
            try {
                api.clock(type, fieldReason, wifi)
                pendingType = null
                reason = ""
                message = "打卡成功"
                reload++
            } catch (e: Exception) {
                if (pendingType != null) {
                    dialogError = e.message ?: "打卡失败"
                } else {
                    message = e.message ?: "打卡失败"
                }
            } finally {
                submitting = false
            }
        }
    }

    if (loading && status == null) {
        LoadingBox()
        return
    }
    if (error != null && status == null) {
        ErrorBox(error!!) { reload++ }
        return
    }

    val current = status ?: ClockStatus()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item {
            AppCard(Modifier.padding(top = AppSpacing.md)) {
                Column(Modifier.padding(AppSpacing.lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            current.date ?: "今天",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        StatusChip(if (current.workday) "工作日" else "不可打卡")
                    }
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text(
                        when {
                            !current.workday -> current.holidayName ?: "今天是休息日"
                            current.workStart != null && current.workEnd != null ->
                                "上班 ${current.workStart}  ·  下班 ${current.workEnd}" +
                                    (current.flexMinutes?.takeIf { it > 0 }?.let { "  ·  弹性 $it 分钟" } ?: "")
                            else -> "未配置考勤时间"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(AppSpacing.md))
                    Text(
                        "当前网络：${wifi.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "考勤网络：${current.networkLabel ?: current.companyNetworkName ?: "-"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text(
                        if (current.onCompanyNetwork) "已连接公司网络，可直接打卡" else "未连接公司网络，打卡需要填写外勤理由",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (current.onCompanyNetwork) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    if (!hasWifiPermissions(context)) {
                        Spacer(Modifier.height(AppSpacing.sm))
                        TextButton(onClick = { permissionLauncher.launch(requiredWifiPermissions()) }) {
                            Text("授予 Wi-Fi / 定位权限")
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Button(
                    onClick = {
                        if (current.onCompanyNetwork) submitClock("IN", null)
                        else {
                            pendingType = "IN"
                            reason = ""
                            dialogError = null
                        }
                    },
                    enabled = current.workday && current.canClockIn && !submitting,
                    modifier = Modifier.weight(1f).height(AppSizes.buttonHeight)
                ) { Text("上班打卡") }
                OutlinedButton(
                    onClick = {
                        if (current.onCompanyNetwork) submitClock("OUT", null)
                        else {
                            pendingType = "OUT"
                            reason = ""
                            dialogError = null
                        }
                    },
                    enabled = current.workday && current.canClockOut && !submitting,
                    modifier = Modifier.weight(1f).height(AppSizes.buttonHeight)
                ) { Text("下班打卡") }
            }
        }

        if (message != null) {
            item {
                Text(
                    message!!,
                    color = if (message!!.contains("成功")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "今日打卡记录",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { reload++ }) { Text("刷新") }
            }
        }

        if (current.records.isEmpty()) {
            item {
                Text(
                    "暂无打卡记录",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = AppSpacing.lg)
                )
            }
        } else {
            items(current.records, key = { it.id }) { record ->
                ClockRecordRow(record)
            }
        }
        item { Spacer(Modifier.height(AppSpacing.lg)) }
    }

    val type = pendingType
    if (type != null) {
        AlertDialog(
            onDismissRequest = { if (!submitting) pendingType = null },
            title = { Text("外勤打卡") },
            text = {
                Column {
                    Text("当前未连接公司 Wi-Fi，请填写外勤理由。")
                    Spacer(Modifier.height(AppSpacing.md))
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it; dialogError = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("外勤理由（必填）") },
                        minLines = 2,
                        maxLines = 4
                    )
                    if (dialogError != null) {
                        Spacer(Modifier.height(AppSpacing.sm))
                        Text(dialogError!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        if (reason.isBlank()) {
                            dialogError = "请填写外勤理由"
                        } else {
                            submitClock(type, reason.trim())
                        }
                    }
                ) { Text(if (submitting) "提交中…" else "确认打卡") }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { pendingType = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ClockRecordRow(record: ClockRecord) {
    AppCard() {
        Row(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    clockTypeText(record.clockType),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    listOfNotNull(
                        record.clockTime?.replace('T', ' ')?.take(16),
                        record.method,
                        record.wifiSsid
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusChip(record.status ?: "-")
        }
    }
}

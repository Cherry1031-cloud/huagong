@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.WorkLogReport
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WorkLogScreen() {
    val api = AppGraph.api
    var date by remember { mutableStateOf(LocalDate.now()) }
    var report by remember { mutableStateOf<WorkLogReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var selectedOwner by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(date, reload, selectedOwner) {
        loading = true
        error = null
        try {
            report = api.workLogs(date.toString(), selectedOwner?.first)
        } catch (e: Exception) {
            error = e.message ?: "加载工作日志失败"
        } finally {
            loading = false
        }
    }

    if (loading && report == null) {
        LoadingBox()
        return
    }
    if (error != null && report == null) {
        ErrorBox(error!!) { reload++ }
        return
    }

    val data = report
    val summary = data?.summary
    val employees = data?.employees.orEmpty()
    val records = data?.records?.records.orEmpty()
    val leadFollows = data?.leadFollowUps.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            end = AppSpacing.screen,
            top = AppSpacing.sm,
            bottom = AppSpacing.xxl
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item {
            Appear {
                GradientHero {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "工作日志",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTag(date.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)))
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "跟进 ${summary?.followUpCount ?: 0} 条 · 拜访 ${summary?.visitCount ?: 0} 次 · 新客户 ${summary?.newCustomerCount ?: 0} 个",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { date = date.minusDays(1) }) { Text("前一天") }
                Text(
                    date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { date = date.plusDays(1) },
                    enabled = date.isBefore(LocalDate.now())
                ) { Text("后一天") }
            }
        }

        if (summary != null) {
            item {
                Appear(delayMillis = 60) {
                    AppCard {
                        Column(Modifier.padding(AppSpacing.lg)) {
                            Text("当日概览", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(AppSpacing.sm))
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                WorkLogStat("跟进", "${summary.followUpCount}", Modifier.weight(1f))
                                WorkLogStat("拜访", "${summary.visitCount}", Modifier.weight(1f))
                                WorkLogStat("新客户", "${summary.newCustomerCount}", Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(AppSpacing.sm))
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                WorkLogStat("新签合同", "${summary.contractCount}", Modifier.weight(1f))
                                WorkLogStat("合同金额", "¥${"%.0f".format(Locale.US, summary.contractAmount ?: 0.0)}", Modifier.weight(1f))
                                WorkLogStat("收款", "${summary.receiptCount}", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    SectionHeader(
                        if (selectedOwner != null) "当前筛选：${selectedOwner!!.second}" else "员工动态",
                        if (selectedOwner != null) "下方显示该员工当日的线索跟进与客户跟进明细" else "点击员工可查看其当日跟进明细"
                    )
                }
                if (selectedOwner != null) {
                    TextButton(onClick = { selectedOwner = null }) { Text("返回全员") }
                }
            }
        }

        if (employees.isEmpty()) {
            item {
                RichEmptyState(
                    title = "当日暂无员工动态",
                    subtitle = "员工录入跟进、客户、合同、审批或考勤打卡后会显示在这里",
                    icon = Icons.Outlined.Person,
                    accent = AppAccent.Blue
                )
            }
        } else {
            items(employees, key = { it.ownerId ?: it.ownerName ?: "-" }) { item ->
                Appear {
                    PressableCard(
                        contentPadding = PaddingValues(AppSpacing.md),
                        onClick = {
                            val id = item.ownerId
                            if (id != null) {
                                selectedOwner = if (selectedOwner?.first == id) null
                                else Pair(id, item.ownerName ?: "员工")
                            }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentIcon(Icons.Outlined.Person, AppAccent.forKey(item.ownerName ?: "员工"))
                            Spacer(Modifier.width(AppSpacing.md))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.ownerName ?: "未分配",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (item.attendanceIssueCount > 0) {
                                        StatusChip("考勤异常 ${item.attendanceIssueCount}", AppAccent.Rose.copy(alpha = 0.16f))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "跟进 ${item.followUpCount} · 拜访 ${item.visitCount} · 客户 ${item.customerCount} · 新客户 ${item.newCustomerCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "合同 ${item.contractCount}（¥${"%.0f".format(Locale.US, item.contractAmount ?: 0.0)}） · 审批 ${item.approvalCount} · 收款 ${item.receiptCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    buildString {
                                        append("线索跟进 ${item.leadFollowUpCount} · 新增线索 ${item.newLeadCount}")
                                        if (!item.clockIn.isNullOrBlank() || !item.clockOut.isNullOrBlank()) {
                                            append(" · 打卡 ${item.clockIn ?: "--:--"}~${item.clockOut ?: "--:--"}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (leadFollows.isNotEmpty()) {
            item { SectionHeader("线索跟进", "当日录入的线索跟进") }
            items(leadFollows, key = { it.id }) { follow ->
                Appear {
                    PressableCard(contentPadding = PaddingValues(AppSpacing.md)) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    follow.leadName ?: "-",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip("线索", AppAccent.Amber.copy(alpha = 0.16f))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(follow.content ?: "-", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                buildString {
                                    append(follow.ownerName ?: "-")
                                    follow.createdAt?.let { append(" · ${it.replace("T", " ").take(16)}") }
                                    follow.nextFollowTime?.let { append(" · 下次跟进 ${it.replace("T", " ").take(16)}") }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { SectionHeader("跟进记录", "当日录入的客户跟进") }

        if (records.isEmpty()) {
            item {
                RichEmptyState(
                    title = "当日暂无跟进记录",
                    subtitle = "员工在“客户跟进”中录入后显示",
                    icon = Icons.Outlined.Analytics,
                    accent = AppAccent.Indigo
                )
            }
        } else {
            items(records, key = { it.id }) { record ->
                Appear {
                    PressableCard(contentPadding = PaddingValues(AppSpacing.md)) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    record.customerName ?: "-",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip(followUpTypeText(record.type), AppAccent.Blue.copy(alpha = 0.14f))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                record.content ?: "-",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                buildString {
                                    append(record.ownerName ?: "-")
                                    record.createdAt?.let { append(" · ${it.replace("T", " ").take(16)}") }
                                    record.nextTime?.let { append(" · 下次跟进 ${it.replace("T", " ").take(16)}") }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkLogStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(vertical = 4.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun followUpTypeText(type: String?): String = when (type) {
    "PHONE" -> "电话"
    "VISIT" -> "拜访"
    "WECHAT" -> "微信"
    "EMAIL" -> "邮件"
    "OTHER" -> "其他"
    else -> type ?: "跟进"
}

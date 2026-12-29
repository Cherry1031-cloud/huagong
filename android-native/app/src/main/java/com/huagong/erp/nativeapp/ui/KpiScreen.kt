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
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.KpiSummaryItem
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun MyKpiScreen() {
    val api = AppGraph.api
    var month by remember { mutableStateOf(YearMonth.now()) }
    var data by remember { mutableStateOf<KpiSummaryItem?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val currentMonth = YearMonth.now()
    val monthText = month.format(DateTimeFormatter.ofPattern("yyyy-MM"))

    LaunchedEffect(month, reload) {
        loading = true
        error = null
        try {
            data = api.myKpiSummary(monthText)
        } catch (e: Exception) {
            error = e.message ?: "加载绩效失败"
        } finally {
            loading = false
        }
    }

    if (loading && data == null) {
        LoadingBox()
        return
    }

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
            GradientHero(colors = AppGradients.teal) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "我的绩效",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        GlassTag(monthText)
                    }
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text(
                        "业绩 + 过程 + 考勤综合考核，锁定后自动计入工资单",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { month = month.minusMonths(1) }) { Text("上个月") }
                Text(
                    monthText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { month = month.plusMonths(1) },
                    enabled = month.isBefore(currentMonth)
                ) { Text("下个月") }
            }
        }

        error?.let { err ->
            item {
                ErrorBox(err) { reload++ }
            }
        }

        val summary = data
        if (summary == null) {
            if (error == null) {
                item {
                    RichEmptyState(
                        title = "本月绩效暂未生成或锁定",
                        subtitle = "考核由管理员在后台生成绩效并确认后展示；锁定后即计入当月工资",
                        icon = Icons.Outlined.Analytics,
                        accent = AppAccent.Teal
                    )
                }
            }
            return@LazyColumn
        }

        item {
            AppCard {
                Column(Modifier.padding(AppSpacing.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            summary.employeeName ?: "我的考核",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            kpiStatusText(summary.status),
                            AppAccent.forKey(summary.status ?: "CALCULATED").copy(alpha = 0.16f)
                        )
                    }
                    Spacer(Modifier.height(AppSpacing.md))
                    Text(
                        "¥" + String.format(java.util.Locale.US, "%.2f", summary.performanceAmount),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppAccent.Teal
                    )
                    Text(
                        "绩效工资 = 绩效基数 ¥${String.format(java.util.Locale.US, "%.2f", summary.performanceBase)} × 系数 ${summary.coefficient}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
                        Text("总分 ${String.format(java.util.Locale.US, "%.2f", summary.totalScore)}", fontWeight = FontWeight.Medium)
                        Text("等级 ${summary.grade ?: "-"}", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item {
            SectionHeader("考核指标明细", "实际达成与目标对比")
        }

        items(summary.scores, key = { it.metricCode }) { item ->
            AppCard {
                Column(Modifier.padding(AppSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            item.metricName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "得分 ${String.format(java.util.Locale.US, "%.1f", item.score)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AppAccent.Blue
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "实际 ${trimNum(item.actualValue)} / 目标 ${trimNum(item.targetValue)} · 权重 ${"%.2f".format(java.util.Locale.US, item.weight * 100)}% · 加权 ${"%.2f".format(java.util.Locale.US, item.weightedScore)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun trimNum(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(java.util.Locale.US, "%.2f", value)

private fun kpiStatusText(status: String?): String = when (status) {
    "LOCKED" -> "已锁定计入工资"
    "CONFIRMED" -> "已确认"
    "PENDING_APPROVAL" -> "审批中"
    "CALCULATED" -> "已计算待确认"
    else -> status ?: "已生成"
}

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Card
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.DashboardSummary
import com.huagong.erp.nativeapp.data.OfflineQueue
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    val api = AppGraph.api
    val session = AppGraph.session
    var summary by remember { mutableStateOf<DashboardSummary?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            summary = api.dashboard()
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    if (loading && summary == null) {
        LoadingBox()
        return
    }
    if (error != null && summary == null) {
        ErrorBox(error!!) { reload++ }
        return
    }

    val data = summary ?: DashboardSummary()
    val entries = buildList {
        if (session.can("approval:query")) add(WorkbenchEntry("审批", Icons.Outlined.CheckCircle, "approvals"))
        add(WorkbenchEntry("考勤", Icons.Outlined.AccessTime, "attendance"))
        add(WorkbenchEntry("请假", Icons.Outlined.EventBusy, "leave"))
        if (session.can("sal:contract:query")) add(WorkbenchEntry("合同", Icons.Outlined.Description, "contracts"))
        if (session.can("crm:customer:query")) add(WorkbenchEntry("客户", Icons.Outlined.People, "customers"))
        if (session.can("crm:followup:query")) add(WorkbenchEntry("跟进", Icons.Outlined.Person, "followups"))
        if (session.can("fin:receivable:query")) add(WorkbenchEntry("应收", Icons.Outlined.ReceiptLong, "receivables"))
        if (session.can("inv:stock:query")) add(WorkbenchEntry("库存", Icons.Outlined.Inventory2, "stock"))
        if (session.can("sal:contract:create")) add(WorkbenchEntry("报业绩", Icons.Outlined.Description, "performance_report"))
        add(WorkbenchEntry("工资条", Icons.Outlined.Payments, "payroll"))
        add(WorkbenchEntry("通知", Icons.Outlined.Notifications, "notifications"))
        add(WorkbenchEntry("分析", Icons.Outlined.Analytics, "insights"))
        add(WorkbenchEntry("单据", Icons.Outlined.Description, "documents"))
        add(WorkbenchEntry("发票", Icons.Outlined.ReceiptLong, "invoices"))
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (OfflineQueue.count > 0) {
            item {
                val scope = rememberCoroutineScope()
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "有 ${OfflineQueue.count} 条操作待同步",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            OfflineQueue.lastError ?: "恢复网络后将按顺序自动重试",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { scope.launch { AppGraph.api.flushQueue() } }
                        ) { Text("立即重试") }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(top = 14.dp)) {
                Text(
                    "你好，${session.userName.ifBlank { "同事" }}",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "今天也要加油",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (session.cacheHit) {
                    Text(
                        "网络不可用，当前显示离线缓存",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        item {
            StatsCard(
                listOf(
                    "客户总数" to data.customerCount.toString(),
                    "合同总数" to data.contractCount.toString(),
                    "应收余额" to money(data.receivableAmount),
                    "逾期应收" to money(data.overdueAmount)
                )
            )
        }

        item { SectionTitle("工作台") }
        item { WorkbenchCard(entries) { onOpen(it) } }

        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "服务器：${session.serverUrl}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

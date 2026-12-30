@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.DashboardSummary
import com.huagong.erp.nativeapp.data.OfflineQueue
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    val api = AppGraph.api
    val session = AppGraph.session
    var summary by remember { mutableStateOf<DashboardSummary?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var manageQueue by remember { mutableStateOf(false) }
    var unread by remember { mutableIntStateOf(0) }
    var realName by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    suspend fun refresh(showSpinner: Boolean) {
        if (showSpinner) refreshing = true
        try {
            summary = api.dashboard()
            error = null
        } catch (e: Exception) {
            error = e.message ?: "刷新失败"
        } finally {
            refreshing = false
        }
        unread = runCatchingUi { api.unreadNotificationCount() }.getOrDefault(0L)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    LaunchedEffect(Unit) {
        realName = runCatchingUi { api.profile().realName }.getOrNull()
    }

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
        unread = runCatchingUi { api.unreadNotificationCount() }.getOrDefault(0L)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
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
    // 入口列表只在权限或未读数变化时重建，避免每次重组都重新拼装。
    val entries = remember(session.roles, session.permissions, unread) {
        buildList {
            if (session.can("approval:query")) add(WorkbenchEntry("审批", Icons.Outlined.CheckCircle, "approvals"))
            add(WorkbenchEntry("考勤", Icons.Outlined.AccessTime, "attendance"))
            add(WorkbenchEntry("请假", Icons.Outlined.EventBusy, "leave"))
            if (session.can("sal:contract:query")) add(WorkbenchEntry("合同", Icons.Outlined.Description, "contracts"))
            if (session.can("crm:customer:query")) add(WorkbenchEntry("客户", Icons.Outlined.People, "customers"))
            if (session.can("crm:followup:query")) add(WorkbenchEntry("跟进", Icons.Outlined.Person, "followups"))
            if (session.can("crm:lead:query")) add(WorkbenchEntry("线索", Icons.Outlined.Person, "leads"))
            if (session.can("crm:worklog:query")) add(WorkbenchEntry("工作日志", Icons.Outlined.Description, "worklog"))
            if (session.can("fin:receivable:query")) add(WorkbenchEntry("应收", Icons.AutoMirrored.Outlined.ReceiptLong, "receivables"))
            if (session.can("inv:stock:query")) add(WorkbenchEntry("库存", Icons.Outlined.Inventory2, "stock"))
            if (session.can("pur:order:query") && session.can("pur:order:receive")) {
                add(WorkbenchEntry("采购入库", Icons.Outlined.MoveToInbox, "purchase_receive"))
            }
            if (session.can("sal:delivery:query") && session.can("sal:delivery:confirm")) {
                add(WorkbenchEntry("销售出库", Icons.Outlined.LocalShipping, "delivery_confirm"))
            }
            if (session.can("sal:contract:create")) add(WorkbenchEntry("报业绩", Icons.Outlined.Description, "performance_report"))
            add(WorkbenchEntry("工资条", Icons.Outlined.Payments, "payroll"))
            add(WorkbenchEntry("绩效", Icons.Outlined.Analytics, "kpi"))
            add(WorkbenchEntry("通知", Icons.Outlined.Notifications, "notifications", badge = unread))
            if (session.can("sal:contract:query") || session.can("fin:receivable:query")) {
                add(WorkbenchEntry("分析", Icons.Outlined.Analytics, "insights"))
            }
            if (session.can("pur:order:create") || session.can("inv:stockout:create") || session.can("fin:expense:create")) {
                add(WorkbenchEntry("单据", Icons.Outlined.Description, "documents"))
            }
            if (session.can("fin:invoice:query")) {
                add(WorkbenchEntry("发票", Icons.AutoMirrored.Outlined.ReceiptLong, "invoices"))
            }
        }
    }

    val displayName = realName?.takeIf { it.isNotBlank() } ?: session.userName.ifBlank { "同事" }
    val dateText = LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA))

    AppPullToRefresh(
        isRefreshing = refreshing,
        onRefresh = { scope.launch { refresh(showSpinner = true) } },
        modifier = Modifier.fillMaxSize()
    ) {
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
            if (OfflineQueue.count > 0) {
                item {
                    Column {
                        NoticeCard(
                            text = "有 ${OfflineQueue.count} 条操作待同步 · " +
                                (OfflineQueue.lastError ?: "恢复网络后将自动重试"),
                            icon = Icons.Outlined.Warning,
                            accent = AppAccent.Amber,
                            modifier = Modifier.padding(top = AppSpacing.xs)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {
                                scope.launch {
                                    OfflineQueue.markError("正在手动同步待处理操作…")
                                    runCatchingUi { api.flushQueue() }
                                    com.huagong.erp.nativeapp.data.OfflineQueue.refreshCount()
                                }
                            }) { Text("立即重试同步", fontSize = 12.sp) }
                            TextButton(onClick = { manageQueue = true }) {
                                Text("查看/清理", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (error != null && summary != null) {
                item {
                    AppCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                        Column(Modifier.padding(AppSpacing.lg)) {
                            Text(
                                "刷新失败：${error!!}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            TextButton(
                                onClick = { scope.launch { refresh(showSpinner = true) } },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            ) { Text("重试") }
                        }
                    }
                }
            }

            // ---- 渐变欢迎头图 ----
            item {
                GradientHero(contentPadding = PaddingValues(20.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HeroAvatar(text = displayName.take(1), size = 48)
                            Spacer(Modifier.width(AppSpacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "你好，$displayName",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "$dateText · 今天也要加油",
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = 12.sp
                                )
                            }
                            HeroIconButton(
                                icon = Icons.Outlined.Notifications,
                                contentDescription = "通知",
                                onClick = { onOpen("notifications") },
                                badge = unread
                            )
                        }
                        Spacer(Modifier.height(AppSpacing.lg))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassTag(if (session.cacheHit) "离线缓存" else "数据实时同步")
                            Spacer(Modifier.width(AppSpacing.sm))
                            GlassTag(session.roles.firstOrNull()?.let { roleName(it) } ?: "企业成员")
                        }
                    }
                }
            }

            val canCustomers = session.can("crm:customer:query")
            val canContracts = session.can("sal:contract:query")
            val canReceivables = session.can("fin:receivable:query")

            if (canCustomers || canContracts || canReceivables) {
                item {
                    SectionHeader("数据概览", "经营数据实时同步")
                }
            }

            if (canCustomers || canContracts) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        if (canCustomers) {
                            Appear(delayMillis = 40, modifier = Modifier.weight(1f)) {
                                StatTile(
                                    value = data.customerCount.toString(),
                                    label = "客户总数",
                                    icon = Icons.Outlined.People,
                                    accent = AppAccent.Blue,
                                    onClick = { onOpen("customers") }
                                )
                            }
                        }
                        if (canContracts) {
                            Appear(delayMillis = 90, modifier = Modifier.weight(1f)) {
                                StatTile(
                                    value = data.contractCount.toString(),
                                    label = "合同总数",
                                    icon = Icons.Outlined.Description,
                                    accent = AppAccent.Violet,
                                    onClick = { onOpen("contracts") }
                                )
                            }
                        }
                    }
                }
            }

            if (canReceivables) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        Appear(delayMillis = 140, modifier = Modifier.weight(1f)) {
                            StatTile(
                                value = money(data.receivableAmount),
                                label = "应收余额",
                                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                accent = AppAccent.Teal,
                                onClick = { onOpen("receivables") }
                            )
                        }
                        Appear(delayMillis = 190, modifier = Modifier.weight(1f)) {
                            StatTile(
                                value = money(data.overdueAmount),
                                label = "逾期应收",
                                icon = Icons.Outlined.Warning,
                                accent = if ((data.overdueAmount ?: 0.0) > 0) AppAccent.Rose else AppAccent.Slate,
                                caption = if ((data.overdueAmount ?: 0.0) > 0) "需关注" else null,
                                onClick = { onOpen("receivables") }
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader("快捷工作台", "常用功能，一键直达")
            }
            item { WorkbenchCard(entries) { onOpen(it) } }

            item {
                Column(Modifier.padding(top = AppSpacing.sm, bottom = AppSpacing.lg)) {
                    Text(
                        "服务器：${session.serverUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }


    if (manageQueue) {
        var queueItems by remember { mutableStateOf(OfflineQueue.visibleSnapshot()) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                manageQueue = false
                OfflineQueue.refreshCount()
            },
            title = { Text("待同步操作管理") },
            text = {
                Column {
                    Text(
                        "以下操作尚未同步到服务器。若某条已被业务规则拒绝且不再需要提交，可单独移除（移除后不会再补发）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(AppSpacing.md))
                    if (queueItems.isEmpty()) {
                        Text("队列已清空", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        queueItems.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${item.method} /${item.path}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    val preview = item.body?.replace("\n", " ")?.take(90)
                                    if (!preview.isNullOrBlank()) {
                                        Text(
                                            preview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                }
                                TextButton(onClick = {
                                    OfflineQueue.remove(item.id)
                                    OfflineQueue.refreshCount()
                                    queueItems = OfflineQueue.visibleSnapshot()
                                    if (queueItems.isEmpty()) {
                                        OfflineQueue.markError(null)
                                    }
                                }) {
                                    Text("移除", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    manageQueue = false
                    OfflineQueue.refreshCount()
                }) { Text("关闭") }
            }
        )
    }
}

/** 圆形头像：半透明底 + 首字，用于渐变头图。 */
@Composable
fun HeroAvatar(text: String, size: Int = 44, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .size(size.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color.White.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size * 0.4f).sp
        )
    }
}

private fun roleName(raw: String): String = when (raw.uppercase()) {
    "R_SUPER", "SUPER_ADMIN", "TENANT_ADMIN" -> "管理员"
    "R_ADMIN", "ADMIN" -> "管理员"
    "R_MANAGER", "MANAGER" -> "管理者"
    "R_SALES", "SALES" -> "销售"
    "R_FINANCE", "FINANCE" -> "财务"
    "R_WAREHOUSE", "WAREHOUSE" -> "仓管"
    "R_HR", "HR" -> "人事"
    else -> "企业成员"
}

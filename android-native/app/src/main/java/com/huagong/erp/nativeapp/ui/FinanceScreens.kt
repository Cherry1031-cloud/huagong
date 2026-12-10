@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Notification
import com.huagong.erp.nativeapp.data.Receivable
import kotlinx.coroutines.launch

@Composable
fun ReceivablesScreen() {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    var status by rememberSaveable { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Receivable>>(emptyList()) }
    var total by remember { mutableLongStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.receivables(status.ifBlank { null }, page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    LaunchedEffect(status, reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
        } catch (e: Exception) {
            error = e.message ?: "加载应收失败"
        } finally {
            loading = false
        }
    }

    var receiveTarget by remember { mutableStateOf<Receivable?>(null) }
    var receiveAmount by remember { mutableStateOf("") }
    var receiveRemark by remember { mutableStateOf("") }
    var receiveError by remember { mutableStateOf<String?>(null) }
    var receiving by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            listOf(
                "" to "全部",
                "PENDING" to "待收",
                "PARTIAL" to "部分",
                "OVERDUE" to "逾期",
                "PAID" to "已收"
            ).forEach { (value, label) ->
                FilterChip(
                    selected = status == value,
                    onClick = { status = value },
                    label = { Text(label) }
                )
            }
        }

        notice?.let {
            Text(
                it,
                modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无应收记录")
            else -> AppPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        error = null
                        runCatching { fetch(1, replace = true) }
                            .onFailure { error = it.message ?: "刷新失败" }
                        refreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { item ->
                        AppCard() {
                            Column(Modifier.padding(AppSpacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.contractTitle ?: item.contractCode ?: "应收",
                                        modifier = Modifier.weight(1f),
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    StatusChip(
                                        receivableStatusText(item.status),
                                        if (item.status == "OVERDUE") MaterialTheme.colorScheme.errorContainer
                                        else MaterialTheme.colorScheme.primaryContainer
                                    )
                                }
                                Spacer(Modifier.height(AppSpacing.xs))
                                Text(
                                    listOfNotNull(
                                        item.customerName,
                                        item.contractCode,
                                        item.planDate
                                    ).joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(AppSpacing.sm))
                                Row(Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text("应收", style = MaterialTheme.typography.labelSmall)
                                        Text(money(item.amount), fontWeight = FontWeight.SemiBold)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("已收", style = MaterialTheme.typography.labelSmall)
                                        Text(money(item.receivedAmount), fontWeight = FontWeight.SemiBold)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("未收", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            money(item.outstandingAmount),
                                            fontWeight = FontWeight.Bold,
                                            color = if (item.status == "OVERDUE") {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                }
                                if (item.status != "PAID" && session.can("fin:receivable:receive")) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = {
                                            receiveTarget = item
                                            receiveAmount = (item.outstandingAmount ?: 0.0).toString()
                                            receiveRemark = ""
                                            receiveError = null
                                        }) { Text("登记收款") }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = items.size < total,
                            onLoadMore = {
                                if (loadingMore) return@LoadMoreFooter
                                scope.launch {
                                    loadingMore = true
                                    runCatching { fetch(page + 1, replace = false) }
                                        .onFailure { error = it.message ?: "加载更多失败" }
                                    loadingMore = false
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    receiveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!receiving) receiveTarget = null },
            title = { Text("登记收款") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        target.contractTitle ?: target.contractCode ?: "应收",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "未收：${money(target.outstandingAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = receiveAmount,
                        onValueChange = { receiveAmount = it; receiveError = null },
                        label = { Text("收款金额") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = receiveRemark,
                        onValueChange = { receiveRemark = it },
                        label = { Text("备注（可选）") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    receiveError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !receiving,
                    onClick = {
                        val amount = receiveAmount.toDoubleOrNull()
                        val outstanding = target.outstandingAmount ?: 0.0
                        if (amount == null || amount <= 0) {
                            receiveError = "请输入正确的收款金额"
                            return@Button
                        }
                        if (amount > outstanding) {
                            receiveError = "收款金额不能超过未收金额"
                            return@Button
                        }
                        receiving = true
                        receiveError = null
                        scope.launch {
                            try {
                                val result = api.receiveReceivable(target.id, amount, receiveRemark.trim().ifBlank { null })
                                notice = if (result.status == "PENDING_APPROVAL") {
                                    "已提交收款审批，通过后自动入账"
                                } else {
                                    "收款已登记"
                                }
                                receiveTarget = null
                                reload++
                            } catch (e: Exception) {
                                receiveError = e.message ?: "收款失败"
                            } finally {
                                receiving = false
                            }
                        }
                    }
                ) {
                    Text(if (receiving) "提交中…" else "确认收款")
                }
            },
            dismissButton = {
                TextButton(enabled = !receiving, onClick = { receiveTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
fun NotificationsScreen(onOpen: (String) -> Unit, refreshKey: Int = 0) {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Notification>>(emptyList()) }
    var total by remember { mutableLongStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.notifications(page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    LaunchedEffect(refreshKey, reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
        } catch (e: Exception) {
            error = e.message ?: "加载通知失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val unread = items.count { it.readFlag == 0 }
            Text(
                if (unread > 0) "$unread 条未读" else "全部已读",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            TextButton(
                enabled = unread > 0,
                onClick = {
                    scope.launch {
                        runCatching { api.markAllNotificationsRead() }
                        reload++
                    }
                }
            ) { Text("全部已读") }
        }

        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无通知")
            else -> AppPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        error = null
                        runCatching { fetch(1, replace = true) }
                            .onFailure { error = it.message ?: "刷新失败" }
                        refreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { item ->
                        AppCard(Modifier.clickable {
                            if (item.readFlag == 0) {
                                scope.launch {
                                    runCatching { api.markNotificationRead(item.id) }
                                    reload++
                                }
                            }
                            notificationRoute(item)?.let(onOpen)
                        }) {
                            Column(Modifier.padding(AppSpacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.title ?: "通知",
                                        modifier = Modifier.weight(1f),
                                        fontWeight = if (item.readFlag == 0) FontWeight.Bold else FontWeight.Normal,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (item.readFlag == 0) {
                                        StatusChip("未读", MaterialTheme.colorScheme.errorContainer)
                                    }
                                }
                                item.content?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(Modifier.height(AppSpacing.xs))
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                item.createdAt?.let {
                                    Spacer(Modifier.height(AppSpacing.sm))
                                    Text(
                                        it.replace('T', ' ').take(16),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = items.size < total,
                            onLoadMore = {
                                if (loadingMore) return@LoadMoreFooter
                                scope.launch {
                                    loadingMore = true
                                    runCatching { fetch(page + 1, replace = false) }
                                        .onFailure { error = it.message ?: "加载更多失败" }
                                    loadingMore = false
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun receivableStatusText(status: String?): String = when (status) {
    "PENDING" -> "待收"
    "PARTIAL" -> "部分收款"
    "PAID" -> "已收清"
    "OVERDUE" -> "逾期"
    else -> status ?: "-"
}

/** 通知点击后尽量跳到对应业务页；没有对应页时留在通知列表。 */
private fun notificationRoute(item: Notification): String? {
    val key = (item.bizType ?: item.type ?: "").uppercase()
    return when {
        key.contains("APPROVAL") -> "approvals"
        key.contains("RECEIVABLE") -> "receivables"
        key.contains("STOCK") || key.contains("BATCH") -> "stock"
        key.contains("FOLLOW") -> "followups"
        key.contains("CONTRACT") -> "contracts"
        key.contains("INVOICE") -> "invoices"
        key.contains("EXPENSE") || key.contains("PAYMENT") -> "documents"
        else -> null
    }
}

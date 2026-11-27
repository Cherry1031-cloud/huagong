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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Notification
import com.huagong.erp.nativeapp.data.Receivable
import kotlinx.coroutines.launch

@Composable
fun ReceivablesScreen() {
    val api = AppGraph.api
    var status by rememberSaveable { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Receivable>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(status, reload) {
        loading = true
        error = null
        try {
            items = api.receivables(status.ifBlank { null }).records
        } catch (e: Exception) {
            error = e.message ?: "加载应收失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无应收记录")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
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
                            Spacer(Modifier.height(5.dp))
                            Text(
                                listOfNotNull(
                                    item.customerName,
                                    item.contractCode,
                                    item.planDate
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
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
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
fun NotificationsScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Notification>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            items = api.notifications().records
        } catch (e: Exception) {
            error = e.message ?: "加载通知失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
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
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (item.readFlag == 0) {
                                scope.launch {
                                    runCatching { api.markNotificationRead(item.id) }
                                    reload++
                                }
                            }
                        }
                    ) {
                        Column(Modifier.padding(14.dp)) {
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
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            item.createdAt?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    it.replace('T', ' ').take(16),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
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

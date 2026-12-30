@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Notification
import com.huagong.erp.nativeapp.data.Receivable
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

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
        SegmentedPills(
            options = listOf(
                "" to "全部",
                "PENDING" to "待收",
                "PARTIAL" to "部分",
                "OVERDUE" to "逾期",
                "PAID" to "已收"
            ),
            selected = status,
            onSelect = { status = it },
            modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm)
        )

        notice?.let {
            NoticeCard(
                text = it,
                icon = Icons.Outlined.CheckCircle,
                accent = AppAccent.Emerald,
                modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs)
            )
        }

        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = "暂无应收记录",
                    subtitle = if (status.isBlank()) "合同产生应收后会显示在这里" else "当前筛选条件下没有记录",
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    accent = AppAccent.Teal
                )
            }
            else -> AppPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        error = null
                        runCatchingUi { fetch(1, replace = true) }
                            .onFailure { error = it.message ?: "刷新失败" }
                        refreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.screen,
                        end = AppSpacing.screen,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { item ->
                        val accent = when (item.status) {
                            "OVERDUE" -> AppAccent.Rose
                            "PAID" -> AppAccent.Emerald
                            "PARTIAL" -> AppAccent.Amber
                            else -> AppAccent.Blue
                        }
                        Appear {
                            PressableCard(contentPadding = PaddingValues(AppSpacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AccentIcon(
                                        Icons.AutoMirrored.Outlined.ReceiptLong,
                                        accent,
                                        size = 40.dp,
                                        iconSize = 20.dp
                                    )
                                    Spacer(Modifier.width(AppSpacing.sm))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.contractTitle ?: item.contractCode ?: "应收",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            listOfNotNull(
                                                item.customerName,
                                                item.contractCode,
                                                item.planDate
                                            ).joinToString("  ·  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(AppSpacing.xs))
                                    StatusChip(receivableStatusText(item.status), accent.copy(alpha = 0.16f))
                                }

                                Spacer(Modifier.height(AppSpacing.md))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accent.copy(alpha = 0.08f))
                                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("应收", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(money(item.amount), fontWeight = FontWeight.SemiBold)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("已收", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(money(item.receivedAmount), fontWeight = FontWeight.SemiBold)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("未收", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            money(item.outstandingAmount),
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                }
                                val amount = item.amount ?: 0.0
                                if (amount > 0) {
                                    Spacer(Modifier.height(AppSpacing.sm))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ThinProgress(
                                            progress = ((item.receivedAmount ?: 0.0) / amount).toFloat(),
                                            color = accent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(AppSpacing.sm))
                                        Text(
                                            "已收 ${((item.receivedAmount ?: 0.0) / amount * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (item.status != "PAID" && session.can("fin:receivable:receive")) {
                                    Spacer(Modifier.height(AppSpacing.md))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(accent.copy(alpha = 0.14f))
                                                .clickable {
                                                    receiveTarget = item
                                                    receiveAmount = (item.outstandingAmount ?: 0.0).toString()
                                                    receiveRemark = ""
                                                    receiveError = null
                                                }
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Outlined.Payments,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "登记收款",
                                                color = accent,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
                                            )
                                        }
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
                                    runCatchingUi { fetch(page + 1, replace = false) }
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
        FormSheet(
            title = "登记收款",
            subtitle = target.contractTitle ?: target.contractCode ?: "应收",
            icon = Icons.Outlined.Payments,
            accent = AppAccent.Emerald,
            onDismiss = { if (!receiving) receiveTarget = null }
        ) {
            FormSection {
                InfoRow("应收金额", money(target.amount))
                InfoRow("未收金额", money(target.outstandingAmount), AppAccent.Rose)
            }
            Spacer(Modifier.height(AppSpacing.md))
            AppTextField(
                value = receiveAmount,
                onChange = { receiveAmount = it; receiveError = null },
                label = "本次收款金额 *",
                placeholder = "请输入收款金额（元）",
                leadingIcon = Icons.Outlined.Payments,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                accent = AppAccent.Emerald,
                isError = receiveError != null,
                supportingText = receiveError,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(AppSpacing.xs))
            AppTextField(
                value = receiveRemark,
                onChange = { receiveRemark = it },
                label = "备注",
                placeholder = "收款方式、流水号等（选填）",
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                accent = AppAccent.Emerald,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                text = if (receiving) "提交中…" else "确认收款",
                loading = receiving,
                enabled = !receiving,
                onClick = {
                    val amount = receiveAmount.toDoubleOrNull()
                    val outstanding = target.outstandingAmount ?: 0.0
                    if (amount == null || amount <= 0) {
                        receiveError = "请输入正确的收款金额"
                        return@PrimaryButton
                    }
                    if (amount > outstanding) {
                        receiveError = "收款金额不能超过未收金额"
                        return@PrimaryButton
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
            )
        }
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

    var unreadCount by remember { mutableStateOf(0L) }

    LaunchedEffect(refreshKey, reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
            unreadCount = runCatchingUi { api.unreadNotificationCount() }
                .getOrDefault(items.count { it.readFlag == 0 }.toLong())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (items.isEmpty()) error = e.message ?: "加载通知失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        val unread = maxOf(unreadCount, items.count { it.readFlag == 0 }.toLong())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (unread > 0) "$unread 条未读消息" else "全部已读",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                enabled = unread > 0,
                onClick = {
                    scope.launch {
                        val res = runCatchingUi { api.markAllNotificationsRead() }
                        if (res.isSuccess) {
                            items = items.map { it.copy(readFlag = 1) }
                            unreadCount = 0L
                        }
                    }
                }
            ) { Text("全部已读") }
        }

        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = "暂无通知",
                    subtitle = "审批、应收、库存等提醒会出现在这里",
                    icon = Icons.Outlined.Notifications,
                    accent = AppAccent.Blue
                )
            }
            else -> AppPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        error = null
                        runCatchingUi { fetch(1, replace = true) }
                            .onFailure { error = it.message ?: "刷新失败" }
                        refreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.screen,
                        end = AppSpacing.screen,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { item ->
                        val isUnread = item.readFlag == 0
                        val accent = if (isUnread) AppAccent.Blue else AppAccent.Slate
                        Appear {
                            PressableCard(
                                onClick = {
                                    if (item.readFlag == 0) {
                                        items = items.map { if (it.id == item.id) it.copy(readFlag = 1) else it }
                                        unreadCount = (unread - 1).coerceAtLeast(0L)
                                        scope.launch {
                                            runCatchingUi { api.markNotificationRead(item.id) }
                                        }
                                    }
                                    notificationRoute(item)?.let(onOpen)
                                },
                                borderColor = if (isUnread) {
                                    accent.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                }
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        AccentIcon(
                                            Icons.Outlined.Notifications,
                                            accent,
                                            size = 40.dp,
                                            iconSize = 20.dp
                                        )
                                        if (isUnread) {
                                            Box(
                                                Modifier
                                                    .size(9.dp)
                                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                                    .background(AppAccent.Rose)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(AppSpacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.title ?: "通知",
                                            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        item.content?.takeIf { it.isNotBlank() }?.let {
                                            Spacer(Modifier.height(2.dp))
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
                                    runCatchingUi { fetch(page + 1, replace = false) }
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

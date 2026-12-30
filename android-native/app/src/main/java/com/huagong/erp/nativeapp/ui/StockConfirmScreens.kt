package com.huagong.erp.nativeapp.ui

import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.IdName
import com.huagong.erp.nativeapp.data.PurchaseOrderRow
import com.huagong.erp.nativeapp.data.SalesDeliveryRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal

private fun formatQty(value: Double?): String {
    if (value == null) return "0"
    return BigDecimal(value.toString()).stripTrailingZeros().toPlainString()
}

private fun positiveQty(raw: String): Boolean {
    val value = raw.trim().toBigDecimalOrNull() ?: return false
    return value > BigDecimal.ZERO
}

// ---------------- 采购入库确认 ----------------

@Composable
fun PurchaseReceiveScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var status by remember { mutableStateOf("CONFIRMED") }
    var orders by remember { mutableStateOf<List<PurchaseOrderRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var total by remember { mutableLongStateOf(0L) }
    var page by remember { mutableIntStateOf(1) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    var target by remember { mutableStateOf<PurchaseOrderRow?>(null) }
    var warehouses by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var selectedWarehouse by remember { mutableStateOf<IdName?>(null) }
    var warehouseMenu by remember { mutableStateOf(false) }
    var warehousesLoading by remember { mutableStateOf(false) }
    var qtyInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    fun openReceive(order: PurchaseOrderRow) {
        target = order
        selectedWarehouse = null
        qtyInputs = order.items.associate { line ->
            val remaining = (line.quantity ?: 0.0) - (line.receivedQuantity ?: 0.0)
            line.id to formatQty(remaining)
        }
        dialogError = null
    }

    LaunchedEffect(target?.id) {
        val current = target ?: return@LaunchedEffect
        warehousesLoading = true
        try {
            val list = api.warehouseOptions()
            warehouses = list
            if (selectedWarehouse == null) selectedWarehouse = list.firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dialogError = "加载仓库失败：" + (e.message ?: "请重试")
        } finally {
            warehousesLoading = false
        }
    }

    suspend fun fetchList(targetPage: Int = 1, replace: Boolean = true) {
        val data = api.purchaseOrdersByStatus(status, page = targetPage)
        orders = if (replace) data.records else orders + data.records
        page = targetPage
        total = data.total
    }

    LaunchedEffect(status, reload) {
        loading = true
        error = null
        try {
            fetchList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "加载采购单失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedPills(
                options = listOf("CONFIRMED" to "待入库", "PARTIALLY_RECEIVED" to "部分入库"),
                selected = status,
                onSelect = { status = it },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                "共 $total 单",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when {
            loading && orders.isEmpty() -> SkeletonListBox()
            error != null && orders.isEmpty() -> ErrorBox(error!!) { reload++ }
            orders.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RichEmptyState(
                        title = "暂无待入库采购单",
                        subtitle = "已确认且未收齐的采购订单会出现在这里",
                        icon = Icons.Outlined.MoveToInbox,
                        accent = AppAccent.Teal,
                        actionLabel = "刷新",
                        onAction = { reload++ }
                    )
            }
            else -> AppPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        runCatchingUi { fetchList() }
                            .onFailure { Toast.makeText(context, it.message ?: "刷新失败", Toast.LENGTH_SHORT).show() }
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
                    item {
                        GradientHero(colors = AppGradients.teal) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "采购入库确认",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.height(AppSpacing.xs))
                                    Text(
                                        "默认全部剩余数量入库，可改数量与仓库",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                GlassTag("老板快捷操作")
                            }
                        }
                    }
                    items(orders, key = { it.id }) { order ->
                        PressableCard(onClick = { openReceive(order) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    order.code ?: order.id,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip(
                                    text = if (order.status == "PARTIALLY_RECEIVED") "部分入库" else "待入库",
                                    color = if (order.status == "PARTIALLY_RECEIVED") AppAccent.Amber.copy(alpha = 0.18f)
                                    else AppAccent.Teal.copy(alpha = 0.18f)
                                )
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(
                                "供应商：" + (order.supplierName ?: "-"),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "下单 ${order.orderDate ?: "-"}  ·  预计到货 ${order.expectedDate ?: "-"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(AppSpacing.sm))
                            order.items.take(3).forEach { line ->
                                val remain = (line.quantity ?: 0.0) - (line.receivedQuantity ?: 0.0)
                                Text(
                                    "${line.productName ?: "商品"}：剩 ${formatQty(remain)} ${line.unit ?: ""}（共 ${formatQty(line.quantity)}）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (order.items.size > 3) {
                                Text(
                                    "等 ${order.items.size} 项明细",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(AppSpacing.md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    money(order.totalAmount),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(onClick = { openReceive(order) }) {
                                    Text("确认入库")
                                }
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = orders.size < total,
                            onLoadMore = {
                                if (!loadingMore) {
                                    scope.launch {
                                        loadingMore = true
                                        try {
                                            fetchList(page + 1, replace = false)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(context, e.message ?: "加载更多失败", android.widget.Toast.LENGTH_SHORT).show()
                                        } finally {
                                            loadingMore = false
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    val current = target
    if (current != null) {
        AlertDialog(
            onDismissRequest = { if (!submitting) target = null },
            title = { Text("确认采购入库") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Text(
                        current.code ?: current.id,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    // Warehouse selector
                    Box {
                        OutlinedButton(
                            onClick = { warehouseMenu = true },
                            enabled = !warehousesLoading && !submitting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                selectedWarehouse?.name ?: if (warehousesLoading) "加载仓库中..." else "选择入库仓库",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        DropdownMenu(
                            expanded = warehouseMenu,
                            onDismissRequest = { warehouseMenu = false }
                        ) {
                            warehouses.forEach { wh ->
                                DropdownMenuItem(
                                    text = { Text(wh.name ?: wh.code ?: wh.id) },
                                    onClick = {
                                        selectedWarehouse = wh
                                        warehouseMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("本次入库数量（默认全部剩余）", style = MaterialTheme.typography.labelLarge)
                        TextButton(
                            enabled = !submitting,
                            onClick = {
                                qtyInputs = current.items.associate { line ->
                                    val remaining = (line.quantity ?: 0.0) - (line.receivedQuantity ?: 0.0)
                                    line.id to formatQty(remaining)
                                }
                            }
                        ) { Text("全部剩余") }
                    }
                    current.items.forEach { line ->
                        val remaining = (line.quantity ?: 0.0) - (line.receivedQuantity ?: 0.0)
                        OutlinedTextField(
                            value = qtyInputs[line.id] ?: "",
                            onValueChange = { input ->
                                if (input.all { ch -> ch.isDigit() || ch == '.' }) {
                                    qtyInputs = qtyInputs + (line.id to input)
                                }
                            },
                            label = { Text("${line.productName ?: "商品"}（剩 ${formatQty(remaining)}）") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            enabled = !submitting,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    dialogError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !submitting,
                    onClick = {
                        val wh = selectedWarehouse
                        if (wh == null) {
                            dialogError = "请先选择入库仓库"
                            return@Button
                        }
                        val quantities = current.items.mapNotNull { line ->
                            val raw = (qtyInputs[line.id] ?: "").trim()
                            if (positiveQty(raw)) line.id to raw else null
                        }
                        if (quantities.isEmpty()) {
                            dialogError = "至少填写一行大于 0 的入库数量"
                            return@Button
                        }
                        scope.launch {
                            submitting = true
                            dialogError = null
                            try {
                                api.receivePurchaseOrder(current.id, wh.id, quantities)
                                target = null
                                Toast.makeText(context, "采购入库成功", Toast.LENGTH_SHORT).show()
                                reload++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                dialogError = e.message ?: "入库失败，请重试"
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) { Text(if (submitting) "处理中..." else "确认入库") }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { target = null }) { Text("取消") }
            }
        )
    }
}

// ---------------- 销售出库确认 ----------------

@Composable
fun SalesDeliveryConfirmScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var tab by remember { mutableStateOf("DRAFT") }
    var rows by remember { mutableStateOf<List<SalesDeliveryRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var total by remember { mutableLongStateOf(0L) }
    var page by remember { mutableIntStateOf(1) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    var confirmTarget by remember { mutableStateOf<SalesDeliveryRow?>(null) }
    var shipTarget by remember { mutableStateOf<SalesDeliveryRow?>(null) }
    var logisticsCompany by remember { mutableStateOf("") }
    var trackingNo by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    // Server-side logisticsStatus filter so unshipped orders beyond page 1 are never missed.
    val visibleRows = rows

    suspend fun fetchList(targetPage: Int = 1, replace: Boolean = true) {
        val data = api.salesDeliveriesByStatus(
            status = if (tab == "DRAFT") "DRAFT" else "CONFIRMED",
            logisticsStatus = if (tab == "CONFIRMED") "PENDING" else null,
            page = targetPage
        )
        rows = if (replace) data.records else rows + data.records
        page = targetPage
        total = data.total
    }

    LaunchedEffect(tab, reload) {
        loading = true
        error = null
        try {
            fetchList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "加载出库单失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedPills(
                options = listOf("DRAFT" to "待出库确认", "CONFIRMED" to "待登记发货"),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                "共 $total 单",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when {
            loading && rows.isEmpty() -> SkeletonListBox()
            error != null && rows.isEmpty() -> ErrorBox(error!!) { reload++ }
            visibleRows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RichEmptyState(
                        title = if (tab == "DRAFT") "暂无待确认出库单" else "暂无待发货单据",
                        subtitle = if (tab == "DRAFT") "销售创建的出库草稿在这里确认出库" else "已出库的单据都可以在这里登记物流发货",
                        icon = Icons.Outlined.LocalShipping,
                        accent = AppAccent.Blue,
                        actionLabel = "刷新",
                        onAction = { reload++ }
                    )
            }
            else -> AppPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        runCatchingUi { fetchList() }
                            .onFailure { Toast.makeText(context, it.message ?: "刷新失败", Toast.LENGTH_SHORT).show() }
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
                    item {
                        GradientHero(colors = AppGradients.primary) {
                            Column {
                                Text(
                                    "销售出库确认",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(Modifier.height(AppSpacing.xs))
                                Text(
                                    "确认出库扣库存；出库后可登记物流发货",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                    items(visibleRows, key = { it.id }) { item ->
                        PressableCard(onClick = {
                            if (item.status == "DRAFT") { confirmTarget = item; dialogError = null }
                            else {
                                shipTarget = item
                                logisticsCompany = item.logisticsCompany ?: ""
                                trackingNo = item.trackingNo ?: ""
                            }
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.code ?: item.id,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip(
                                    text = if (item.status == "DRAFT") "待确认出库" else "已出库",
                                    color = if (item.status == "DRAFT") AppAccent.Amber.copy(alpha = 0.18f)
                                    else AppAccent.Emerald.copy(alpha = 0.18f)
                                )
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text("合同：" + (item.contractCode ?: "-"), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "仓库：" + (item.warehouseName ?: "-") + "  ·  " + (item.deliveryDate ?: "-"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(AppSpacing.sm))
                            item.items.take(3).forEach { line ->
                                Text(
                                    "${line.productName ?: "商品"} × ${formatQty(line.quantity)} ${line.unit ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(AppSpacing.md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    money(item.totalAmount),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (item.status == "DRAFT") {
                                    Button(onClick = { confirmTarget = item; dialogError = null }) { Text("确认出库") }
                                } else if (AppGraph.session.can("sal:delivery:update")) {
                                    OutlinedButton(onClick = {
                                        shipTarget = item
                                        logisticsCompany = item.logisticsCompany ?: ""
                                        trackingNo = item.trackingNo ?: ""
                                        dialogError = null
                                    }) { Text("登记发货") }
                                }
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = rows.size < total,
                            onLoadMore = {
                                if (!loadingMore) {
                                    scope.launch {
                                        loadingMore = true
                                        try {
                                            fetchList(page + 1, replace = false)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(context, e.message ?: "加载更多失败", android.widget.Toast.LENGTH_SHORT).show()
                                        } finally {
                                            loadingMore = false
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Confirm outbound dialog
    confirmTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { if (!submitting) confirmTarget = null },
            title = { Text("确认出库") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("出库单：" + (item.code ?: item.id), fontWeight = FontWeight.SemiBold)
                    Text("仓库：" + (item.warehouseName ?: "-"), style = MaterialTheme.typography.bodySmall)
                    Text("共 ${formatQty(item.totalQuantity)} 件", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "确认后将扣减库存并过账成本与收入应收，请核对仓库和数量。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    dialogError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !submitting,
                    onClick = {
                        scope.launch {
                            submitting = true
                            dialogError = null
                            try {
                                api.confirmSalesDelivery(item.id)
                                confirmTarget = null
                                Toast.makeText(context, "出库确认成功", Toast.LENGTH_SHORT).show()
                                reload++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                dialogError = e.message ?: "出库确认失败"
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) { Text(if (submitting) "处理中..." else "确认出库") }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { confirmTarget = null }) { Text("取消") }
            }
        )
    }

    // Ship registration dialog
    shipTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { if (!submitting) shipTarget = null },
            title = { Text("登记物流发货") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    Text(item.code ?: item.id, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = logisticsCompany,
                        onValueChange = { logisticsCompany = it },
                        label = { Text("物流公司（选填，如顺丰）") },
                        singleLine = true,
                        enabled = !submitting,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = trackingNo,
                        onValueChange = { trackingNo = it },
                        label = { Text("运单号（选填）") },
                        singleLine = true,
                        enabled = !submitting,
                        modifier = Modifier.fillMaxWidth()
                    )
                    dialogError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !submitting,
                    onClick = {
                        scope.launch {
                            submitting = true
                            dialogError = null
                            try {
                                api.shipSalesDelivery(item.id, logisticsCompany, trackingNo)
                                shipTarget = null
                                Toast.makeText(context, "已登记发货", Toast.LENGTH_SHORT).show()
                                reload++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                dialogError = e.message ?: "登记发货失败"
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) { Text(if (submitting) "处理中..." else "确认发货") }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { shipTarget = null }) { Text("取消") }
            }
        )
    }
}

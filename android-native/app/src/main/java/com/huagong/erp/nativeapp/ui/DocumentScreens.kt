package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.IdName
import com.huagong.erp.nativeapp.data.Product
import kotlinx.coroutines.launch

/** Minimal mobile draft entry for purchase orders, stock-outs and expenses. */
@Composable
fun DocumentDraftScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var suppliers by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var warehouses by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }

    var poSupplier by remember { mutableStateOf<IdName?>(null) }
    var poProduct by remember { mutableStateOf<Product?>(null) }
    var poQuantity by remember { mutableStateOf("1") }
    var poPrice by remember { mutableStateOf("") }

    var soWarehouse by remember { mutableStateOf<IdName?>(null) }
    var soProduct by remember { mutableStateOf<Product?>(null) }
    var soQuantity by remember { mutableStateOf("1") }

    var expenseTitle by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var expenseRemark by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        runCatching { suppliers = api.suppliers() }
        runCatching { warehouses = api.warehouses() }
        runCatching { products = api.products().records }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item {
            Text("单据草稿", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "移动端只创建草稿，确认与审批请在网页端完成。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            SelectCard("采购订单草稿") {
                EntitySelect("供应商", suppliers.map { it.id to (it.name ?: it.code ?: "-") },
                    poSupplier?.id) { id -> poSupplier = suppliers.firstOrNull { it.id == id } }
                EntitySelect("产品", products.map { it.id to (it.name ?: it.code ?: "-") },
                    poProduct?.id) { id -> poProduct = products.firstOrNull { it.id == id } }
                OutlinedTextField(poQuantity, { poQuantity = it }, label = { Text("数量") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(poPrice, { poPrice = it }, label = { Text("单价（可选）") },
                    modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val supplier = poSupplier ?: return@Button
                    val product = poProduct ?: return@Button
                    scope.launch {
                        runCatching {
                            api.createPurchaseDraft(supplier.id, product.id, poQuantity, poPrice)
                        }.onSuccess { message = "采购订单草稿已创建：$it" }
                            .onFailure { message = it.message }
                    }
                }) { Text("保存草稿") }
            }
        }
        item {
            SelectCard("销售出库草稿") {
                EntitySelect("仓库", warehouses.map { it.id to (it.name ?: it.code ?: "-") },
                    soWarehouse?.id) { id -> soWarehouse = warehouses.firstOrNull { it.id == id } }
                EntitySelect("产品", products.map { it.id to (it.name ?: it.code ?: "-") },
                    soProduct?.id) { id -> soProduct = products.firstOrNull { it.id == id } }
                OutlinedTextField(soQuantity, { soQuantity = it }, label = { Text("数量") },
                    modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val warehouse = soWarehouse ?: return@Button
                    val product = soProduct ?: return@Button
                    scope.launch {
                        runCatching { api.createStockOutDraft(warehouse.id, product.id, soQuantity) }
                            .onSuccess { message = "销售出库草稿已创建：$it" }
                            .onFailure { message = it.message }
                    }
                }) { Text("保存草稿") }
            }
        }
        item {
            SelectCard("费用报销草稿") {
                OutlinedTextField(expenseTitle, { expenseTitle = it }, label = { Text("报销事由") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(expenseAmount, { expenseAmount = it }, label = { Text("金额") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(expenseRemark, { expenseRemark = it }, label = { Text("备注") },
                    modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    scope.launch {
                        runCatching { api.createExpenseDraft(expenseTitle, expenseAmount, expenseRemark) }
                            .onSuccess { message = "报销草稿已创建：$it" }
                            .onFailure { message = it.message }
                    }
                }) { Text("保存草稿") }
            }
        }
        item {
            message?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SelectCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun EntitySelect(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == selectedId }?.second ?: "请选择$label"
    Column {
        TextButton(onClick = { open = true }) { Text("$label：$selected") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.take(100).forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    open = false
                    onSelect(id)
                })
            }
        }
    }
}

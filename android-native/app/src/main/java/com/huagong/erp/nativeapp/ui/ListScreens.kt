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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Contract
import com.huagong.erp.nativeapp.data.Customer
import com.huagong.erp.nativeapp.data.Payroll
import com.huagong.erp.nativeapp.data.Stock

@Composable
fun CustomersScreen() {
    val api = AppGraph.api
    var keyword by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            items = api.customers(keyword).records
        } catch (e: Exception) {
            error = e.message ?: "加载客户失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBar(keyword, { keyword = it }, { reload++ })
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无客户")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { customer ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    customer.name ?: "-",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                StatusChip(customer.level ?: "未分级")
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                listOfNotNull(
                                    customer.code,
                                    customer.phone,
                                    customer.ownerName
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            customer.address?.takeIf { it.isNotBlank() }?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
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

@Composable
fun ContractsScreen() {
    val api = AppGraph.api
    var keyword by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Contract>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            items = api.contracts(keyword).records
        } catch (e: Exception) {
            error = e.message ?: "加载合同失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBar(keyword, { keyword = it }, { reload++ })
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无合同")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { contract ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    contract.title ?: contract.code ?: "-",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                StatusChip(contract.status ?: "-")
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                listOfNotNull(
                                    contract.code,
                                    contract.customerName,
                                    contract.signDate
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                money(contract.totalAmount),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
fun StockScreen() {
    val api = AppGraph.api
    var keyword by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Stock>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            items = api.stocks(keyword).records
        } catch (e: Exception) {
            error = e.message ?: "加载库存失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBar(keyword, { keyword = it }, { reload++ })
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无库存数据")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { stock ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                stock.productName ?: "-",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                listOfNotNull(
                                    stock.productCode,
                                    stock.spec,
                                    stock.warehouseName
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "库存 ${stock.quantity ?: 0.0} ${stock.unit ?: ""}",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
fun PayrollScreen() {
    val api = AppGraph.api
    var items by remember { mutableStateOf<List<Payroll>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            items = api.myPayrolls().records
        } catch (e: Exception) {
            error = e.message ?: "加载工资条失败"
        } finally {
            loading = false
        }
    }

    when {
        loading -> LoadingBox()
        error != null -> ErrorBox(error!!) { reload++ }
        items.isEmpty() -> EmptyBox("暂无工资条")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.id }) { payroll ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                payroll.period ?: "-",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusChip(payroll.status ?: "-")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "实发 ${money(payroll.netAmount)}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "应发 ${money(payroll.grossAmount)}  ·  提成 ${money(payroll.commissionAmount)}  ·  出勤 ${payroll.attendanceDays ?: 0.0} 天",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SearchBar(value: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text("搜索") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        trailingIcon = {
            IconButton(onClick = onSearch) {
                Icon(Icons.Default.Search, contentDescription = "搜索")
            }
        }
    )
}

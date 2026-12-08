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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Company
import com.huagong.erp.nativeapp.data.ContractBody
import com.huagong.erp.nativeapp.data.ContractItemBody
import com.huagong.erp.nativeapp.data.Customer
import com.huagong.erp.nativeapp.data.Product
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun PerformanceReportScreen(onDone: () -> Unit) {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var customers by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var companies by remember { mutableStateOf<List<Company>>(emptyList()) }
    var customer by remember { mutableStateOf<Customer?>(null) }
    var product by remember { mutableStateOf<Product?>(null) }
    var company by remember { mutableStateOf<Company?>(null) }
    var quantity by remember { mutableStateOf("1") }
    var unitPrice by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        customers = runCatching { api.customers().records }.getOrDefault(emptyList())
        products = runCatching { api.products().records }.getOrDefault(emptyList())
        companies = runCatching { api.companies() }.getOrDefault(emptyList())
        company = companies.firstOrNull { it.isDefault } ?: companies.firstOrNull()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("业绩上报", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "每张单子可以选择归属公司；提交后生成草稿合同，可在网页端继续完善。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectRow("客户", customer?.name ?: "请选择") { picker = "customer" }
                SelectRow("产品", product?.name ?: "请选择") { picker = "product" }
                SelectRow("归属公司", company?.name ?: "请选择") { picker = "company" }
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("数量") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = unitPrice,
                    onValueChange = { unitPrice = it },
                    label = { Text("单价") },
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = !saving && customer != null && product != null && company != null,
                    onClick = {
                        val quantityValue = quantity.toDoubleOrNull()
                        val priceValue = unitPrice.toDoubleOrNull()
                        if (quantityValue == null || quantityValue <= 0 || priceValue == null) {
                            error = "请填写正确的数量和单价"
                            return@Button
                        }
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                val today = LocalDate.now().format(DateTimeFormatter.ISO_DATE)
                                api.createContract(
                                    ContractBody(
                                        customerId = customer!!.id,
                                        title = "手机上报-${customer!!.name ?: "客户"}-$today",
                                        companyId = company!!.id,
                                        items = listOf(
                                            ContractItemBody(
                                                productId = product!!.id,
                                                productName = product!!.name ?: "产品",
                                                unit = product!!.unit,
                                                quantity = quantityValue,
                                                unitPrice = priceValue
                                            )
                                        )
                                    )
                                )
                                onDone()
                            } catch (e: Exception) {
                                error = e.message ?: "提交失败"
                            } finally {
                                saving = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (saving) "提交中…" else "提交业绩")
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (picker != null) {
        val title = when (picker) {
            "customer" -> "选择客户"
            "product" -> "选择产品"
            else -> "选择公司"
        }
        val options: List<Pair<String, () -> Unit>> = when (picker) {
            "customer" -> customers.map { item -> (item.name ?: item.id) to { customer = item; picker = null } }
            "product" -> products.map { item -> (item.name ?: item.id) to { product = item; unitPrice = item.salePrice?.toString() ?: ""; picker = null } }
            else -> companies.map { item -> (item.name ?: item.code ?: item.id) to { company = item; picker = null } }
        }
        AlertDialog(
            onDismissRequest = { picker = null },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { (label, action) ->
                        Text(
                            label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { action() }
                                .padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picker = null }) { Text("关闭") } }
        )
    }
}

@Composable
private fun SelectRow(label: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

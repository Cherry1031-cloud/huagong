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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Company
import com.huagong.erp.nativeapp.data.ContractBody
import com.huagong.erp.nativeapp.data.ContractItemBody
import com.huagong.erp.nativeapp.data.Customer
import com.huagong.erp.nativeapp.data.CustomerBody
import com.huagong.erp.nativeapp.data.LeaveBody
import com.huagong.erp.nativeapp.data.LeaveRequestView
import com.huagong.erp.nativeapp.data.LeaveType
import com.huagong.erp.nativeapp.data.Product
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun CustomerCreateDialog(onDismiss: () -> Unit, onCreated: () -> Unit) {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("B") }
    var remark by remember { mutableStateOf("") }
    var companies by remember { mutableStateOf<List<Company>>(emptyList()) }
    var company by remember { mutableStateOf<Company?>(null) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        companies = runCatching { api.companies() }.getOrDefault(emptyList())
        company = companies.firstOrNull { it.id == session.companyId }
            ?: companies.firstOrNull { it.isDefault }
            ?: companies.firstOrNull()
    }

    FormSheet(title = "新增客户", onDismiss = onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("客户名称 *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("联系电话") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("地址") },
            modifier = Modifier.fillMaxWidth()
        )
        FormPickerRow("客户等级", level) { picker = "level" }
        if (companies.size > 1) {
            FormPickerRow("归属公司", company?.name ?: "不指定") { picker = "company" }
        }
        OutlinedTextField(
            value = remark,
            onValueChange = { remark = it },
            label = { Text("备注") },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(AppSpacing.sm))
            Button(
                enabled = name.isNotBlank() && !saving,
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            api.createCustomer(
                                CustomerBody(
                                    name = name.trim(),
                                    level = level,
                                    phone = phone.trim().ifBlank { null },
                                    address = address.trim().ifBlank { null },
                                    companyId = company?.id,
                                    remark = remark.trim().ifBlank { null }
                                )
                            )
                            onCreated()
                            onDismiss()
                        } catch (e: Exception) {
                            error = e.message ?: "保存失败"
                        } finally {
                            saving = false
                        }
                    }
                }
            ) {
                Text(if (saving) "保存中…" else "保存")
            }
        }
    }

    if (picker != null) {
        val options = when (picker) {
            "level" -> listOf("A" to { level = "A" }, "B" to { level = "B" }, "C" to { level = "C" })
            else -> companies.map { item -> (item.name ?: item.code ?: item.id) to { company = item } }
        }
        OptionPicker(
            title = if (picker == "level") "客户等级" else "归属公司",
            options = options,
            onDismiss = { picker = null }
        )
    }
}

@Composable
fun ContractCreateDialog(onDismiss: () -> Unit, onCreated: () -> Unit) {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    var customers by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var companies by remember { mutableStateOf<List<Company>>(emptyList()) }
    var customer by remember { mutableStateOf<Customer?>(null) }
    var product by remember { mutableStateOf<Product?>(null) }
    var company by remember { mutableStateOf<Company?>(null) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        customers = runCatching { api.customers().records }.getOrDefault(emptyList())
        products = runCatching { api.products().records }.getOrDefault(emptyList())
        companies = runCatching { api.companies() }.getOrDefault(emptyList())
        company = companies.firstOrNull { it.id == session.companyId }
            ?: companies.firstOrNull { it.isDefault }
            ?: companies.firstOrNull()
    }

    FormSheet(title = "新增合同", onDismiss = onDismiss) {
        FormPickerRow("客户 *", customer?.name ?: "请选择") { picker = "customer" }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("合同主题 *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FormPickerRow("产品", product?.name ?: "不指定产品") { picker = "product" }
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text("合同金额 *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (companies.size > 1) {
            FormPickerRow("归属公司", company?.name ?: "不指定") { picker = "company" }
        }
        Text(
            "提交后生成草稿合同，可在网页端继续完善并提交审批。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(AppSpacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(AppSpacing.sm))
            Button(
                enabled = customer != null && title.isNotBlank() && amount.toDoubleOrNull() != null && !saving,
                onClick = {
                    val price = amount.toDoubleOrNull()
                    if (price == null || price <= 0) {
                        error = "请填写正确的合同金额"
                        return@Button
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            api.createContract(
                                ContractBody(
                                    customerId = customer!!.id,
                                    title = title.trim(),
                                    companyId = company?.id,
                                    items = listOf(
                                        ContractItemBody(
                                            productId = product?.id,
                                            productName = product?.name ?: "合同标的",
                                            unit = product?.unit,
                                            quantity = 1.0,
                                            unitPrice = price
                                        )
                                    )
                                )
                            )
                            onCreated()
                            onDismiss()
                        } catch (e: Exception) {
                            error = e.message ?: "保存失败"
                        } finally {
                            saving = false
                        }
                    }
                }
            ) {
                Text(if (saving) "保存中…" else "保存")
            }
        }
    }

    if (picker != null) {
        val options = when (picker) {
            "customer" -> customers.map { item -> (item.name ?: item.id) to { customer = item } }
            "product" -> products.map { item ->
                (item.name ?: item.id) to {
                    product = item
                    if (amount.isBlank()) amount = item.salePrice?.toString() ?: ""
                }
            }
            else -> companies.map { item -> (item.name ?: item.code ?: item.id) to { company = item } }
        }
        OptionPicker(
            title = when (picker) {
                "customer" -> "选择客户"
                "product" -> "选择产品"
                else -> "归属公司"
            },
            options = options,
            onDismiss = { picker = null }
        )
    }
}

@Composable
fun LeaveScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var types by remember { mutableStateOf<List<LeaveType>>(emptyList()) }
    var requests by remember { mutableStateOf<List<LeaveRequestView>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var type by remember { mutableStateOf<LeaveType?>(null) }
    var startDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var endDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var halfDay by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var cancelTarget by remember { mutableStateOf<LeaveRequestView?>(null) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            types = api.leaveTypes()
            requests = api.myLeaveRequests().records
            if (type == null) type = types.firstOrNull()
        } catch (e: Exception) {
            error = e.message ?: "加载请假数据失败"
        } finally {
            loading = false
        }
    }

    if (loading && requests.isEmpty()) {
        LoadingBox()
        return
    }
    if (error != null && requests.isEmpty()) {
        ErrorBox(error!!) { reload++ }
        return
    }

    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item {
            AppCard(Modifier.padding(top = AppSpacing.md)) {
                Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("请假申请", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    FormPickerRow(
                        "请假类型 *",
                        type?.let { "${it.name ?: it.code ?: "类型"}  剩余 ${it.remainingDays ?: "-"} 天" }
                            ?: "请选择"
                    ) { picker = "type" }
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("开始日期") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("结束日期") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FormPickerRow(
                        "时长",
                        when (halfDay) {
                            "AM" -> "上午半天"
                            "PM" -> "下午半天"
                            else -> "全天"
                        }
                    ) { picker = "halfDay" }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("请假理由 *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(
                        enabled = !saving && type != null && reason.isNotBlank(),
                        onClick = {
                            val typeId = type?.id?.toLongOrNull()
                            if (typeId == null) {
                                formError = "请假类型无效"
                                return@Button
                            }
                            val start = runCatching { LocalDate.parse(startDate.trim()) }.getOrNull()
                            val end = runCatching { LocalDate.parse(endDate.trim()) }.getOrNull()
                            if (start == null || end == null) {
                                formError = "日期格式应为 yyyy-MM-dd"
                                return@Button
                            }
                            if (end.isBefore(start)) {
                                formError = "结束日期不能早于开始日期"
                                return@Button
                            }
                            saving = true
                            formError = null
                            scope.launch {
                                try {
                                    api.submitLeave(
                                        LeaveBody(
                                            typeId = typeId,
                                            startDate = start.toString(),
                                            endDate = end.toString(),
                                            halfDay = halfDay,
                                            reason = reason.trim()
                                        )
                                    )
                                    reason = ""
                                    halfDay = null
                                    reload++
                                } catch (e: Exception) {
                                    formError = e.message ?: "提交失败"
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (saving) "提交中…" else "提交请假")
                    }
                }
            }
        }

        item { SectionTitle("我的请假记录") }

        if (requests.isEmpty()) {
            item { Text("暂无请假记录", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(requests) { item ->
                AppCard() {
                    Column(Modifier.padding(AppSpacing.lg)) {
                        Row {
                            Text(
                                item.typeName ?: item.code ?: "请假",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold
                            )
                            StatusChip(
                                leaveStatusText(item.status),
                                if (item.status == "APPROVED") MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "${item.startDate ?: "-"} 至 ${item.endDate ?: "-"}  ·  ${item.days ?: 0} 天",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!item.reason.isNullOrBlank()) {
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(item.reason, style = MaterialTheme.typography.bodySmall)
                        }
                        if (item.status == "PENDING") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { cancelTarget = item }) { Text("撤销") }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }

    if (picker != null) {
        val options = when (picker) {
            "type" -> types.map { item ->
                ("${item.name ?: item.code ?: "类型"}  剩余 ${item.remainingDays ?: "-"} 天") to { type = item }
            }
            else -> listOf(
                "全天" to { halfDay = null },
                "上午半天" to { halfDay = "AM" },
                "下午半天" to { halfDay = "PM" }
            )
        }
        OptionPicker(
            title = if (picker == "type") "请假类型" else "请假时长",
            options = options,
            onDismiss = { picker = null }
        )
    }

    cancelTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("撤销请假") },
            text = { Text("确认撤销这条请假申请？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        cancelTarget = null
                        scope.launch {
                            try {
                                api.cancelLeave(item.id)
                                reload++
                            } catch (e: Exception) {
                                formError = e.message ?: "撤销失败"
                            }
                        }
                    }
                ) { Text("确认撤销") }
            },
            dismissButton = { TextButton(onClick = { cancelTarget = null }) { Text("取消") } }
        )
    }
}

private fun leaveStatusText(status: String?): String = when (status) {
    "PENDING" -> "待审批"
    "APPROVED" -> "已通过"
    "REJECTED" -> "已驳回"
    "CANCELLED" -> "已撤销"
    else -> status ?: "-"
}

@Composable
fun OptionPicker(
    title: String,
    options: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (label, action) ->
                    Text(
                        label,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                action()
                                onDismiss()
                            }
                            .padding(vertical = AppSpacing.md)
                    )
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun FormPickerRow(label: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = AppSpacing.xs))
        HorizontalDivider(Modifier.padding(top = AppSpacing.sm))
    }
}

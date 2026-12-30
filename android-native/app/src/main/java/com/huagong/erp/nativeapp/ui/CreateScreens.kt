package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        companies = runCatchingUi { api.companies() }.getOrDefault(emptyList())
        company = companies.firstOrNull { it.id == session.companyId }
            ?: companies.firstOrNull { it.isDefault }
            ?: companies.firstOrNull()
    }

    FormSheet(
        title = "新增客户",
        subtitle = "填写基础资料，保存后即可查看详情与附件",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            AppTextField(
                value = name,
                onChange = { name = it },
                label = "客户名称 *",
                placeholder = "请输入客户名称或公司全称",
                leadingIcon = Icons.Outlined.Person,
                modifier = Modifier.fillMaxWidth()
            )
            AppTextField(
                value = phone,
                onChange = { phone = it },
                label = "联系电话",
                placeholder = "手机号或座机号",
                leadingIcon = Icons.Outlined.Phone,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            AppTextField(
                value = address,
                onChange = { address = it },
                label = "地址",
                placeholder = "请输入详细地址（选填）",
                leadingIcon = Icons.Outlined.Place,
                modifier = Modifier.fillMaxWidth()
            )
            FormPickerRow("客户等级", level, accent = AppAccent.Amber) { picker = "level" }
            if (companies.size > 1) {
                FormPickerRow("归属公司", company?.name ?: "不指定") { picker = "company" }
            }
            AppTextField(
                value = remark,
                onChange = { remark = it },
                label = "备注",
                placeholder = "补充说明（选填）",
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Spacer(Modifier.height(AppSpacing.xs))
            PrimaryButton(
                text = if (saving) "保存中…" else "保存客户",
                loading = saving,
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
            )
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("取消") }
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
        customers = runCatchingUi { api.customers().records }.getOrDefault(emptyList())
        products = runCatchingUi { api.products().records }.getOrDefault(emptyList())
        companies = runCatchingUi { api.companies() }.getOrDefault(emptyList())
        company = companies.firstOrNull { it.id == session.companyId }
            ?: companies.firstOrNull { it.isDefault }
            ?: companies.firstOrNull()
    }

    FormSheet(
        title = "新增合同",
        subtitle = "提交后生成草稿合同，可在网页端继续完善",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            FormPickerRow(
                label = "客户 *",
                value = customer?.name,
                placeholder = "请选择客户"
            ) { picker = "customer" }
            AppTextField(
                value = title,
                onChange = { title = it },
                label = "合同主题 *",
                placeholder = "例如：XX 公司年度采购合同",
                modifier = Modifier.fillMaxWidth()
            )
            FormPickerRow(
                label = "产品",
                value = product?.name,
                placeholder = "不指定产品",
                accent = AppAccent.Teal
            ) { picker = "product" }
            AppTextField(
                value = amount,
                onChange = { amount = it },
                label = "合同金额 *",
                placeholder = "请输入合同金额（元）",
                leadingIcon = Icons.Outlined.Payments,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Spacer(Modifier.height(AppSpacing.xs))
            PrimaryButton(
                text = if (saving) "保存中…" else "保存合同",
                loading = saving,
                enabled = customer != null && title.isNotBlank() && amount.toDoubleOrNull() != null && !saving,
                onClick = {
                    val price = amount.toDoubleOrNull()
                    if (price == null || price <= 0) {
                        error = "请填写正确的合同金额"
                        return@PrimaryButton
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
            )
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("取消") }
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
    var saving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var leaveNotice by remember { mutableStateOf<String?>(null) }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = AppSpacing.screen,
            end = AppSpacing.screen,
            top = AppSpacing.sm,
            bottom = AppSpacing.xxl
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item {
            Appear {
                GradientHero(colors = AppGradients.violet) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "请假申请",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTag("审批通过后自动同步考勤")
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "提前安排工作，安心休假",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                        type?.let { selected ->
                            Spacer(Modifier.height(AppSpacing.md))
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                GlassTag("${selected.name ?: selected.code ?: "假期"} 剩余 ${selected.remainingDays ?: "-"} 天")
                                halfDay?.let {
                                    GlassTag(
                                        when (it) {
                                            "AM" -> "上午半天"
                                            "PM" -> "下午半天"
                                            else -> "全天"
                                        }
                                    )
                                } ?: GlassTag("全天")
                            }
                        }
                    }
                }
            }
        }

        item {
            Appear(delayMillis = 60) {
                AppCard {
                    Column(
                        Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        AppFieldLabel("请假类型 *")
                        if (types.isEmpty()) {
                            Text(
                                "暂无可选请假类型",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                types.forEach { item ->
                                    val selected = type?.id == item.id
                                    val accent = AppAccent.Violet
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (selected) accent.copy(alpha = 0.14f)
                                                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable { type = item }
                                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
                                    ) {
                                        Text(
                                            item.name ?: item.code ?: "假期",
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            "剩余 ${item.remainingDays ?: "-"} 天",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        AppDateField(
                            label = "开始日期 *",
                            value = startDate,
                            onValueChange = { picked ->
                                startDate = picked
                                formError = null
                                val s = runCatching { LocalDate.parse(picked) }.getOrNull()
                                val e = runCatching { LocalDate.parse(endDate) }.getOrNull()
                                if (s != null && e != null && e.isBefore(s)) {
                                    endDate = picked
                                }
                            },
                            accent = AppAccent.Violet,
                            modifier = Modifier.fillMaxWidth()
                        )
                        AppDateField(
                            label = "结束日期 *",
                            value = endDate,
                            onValueChange = { picked ->
                                endDate = picked
                                formError = null
                                val s = runCatching { LocalDate.parse(startDate) }.getOrNull()
                                val e = runCatching { LocalDate.parse(picked) }.getOrNull()
                                if (s != null && e != null && e.isBefore(s)) {
                                    startDate = picked
                                }
                            },
                            accent = AppAccent.Violet,
                            modifier = Modifier.fillMaxWidth()
                        )

                        AppFieldLabel("请假时长")
                        AppChoiceChips(
                            options = listOf(
                                "" to "全天",
                                "AM" to "上午半天",
                                "PM" to "下午半天"
                            ),
                            selected = halfDay ?: "",
                            onSelect = { halfDay = it.ifEmpty { null } },
                            accent = AppAccent.Violet
                        )

                        AppTextField(
                            value = reason,
                            onChange = { reason = it },
                            label = "请假理由 *",
                            placeholder = "请简要说明请假原因",
                            singleLine = false,
                            minLines = 3,
                            maxLines = 5,
                            accent = AppAccent.Violet,
                            modifier = Modifier.fillMaxWidth()
                        )
                        formError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                        leaveNotice?.let {
                            Text(it, color = AppAccent.Emerald, fontSize = 12.sp)
                        }
                        PrimaryButton(
                            text = if (saving) "提交中…" else "提交请假",
                            icon = Icons.AutoMirrored.Outlined.Send,
                            loading = saving,
                            enabled = !saving && type != null && reason.isNotBlank(),
                            onClick = {
                                val typeId = type?.id?.toLongOrNull()
                                if (typeId == null) {
                                    formError = "请假类型无效"
                                    return@PrimaryButton
                                }
                                val start = runCatching { LocalDate.parse(startDate.trim()) }.getOrNull()
                                val end = runCatching { LocalDate.parse(endDate.trim()) }.getOrNull()
                                if (start == null || end == null) {
                                    formError = "日期格式应为 yyyy-MM-dd"
                                    return@PrimaryButton
                                }
                                if (end.isBefore(start)) {
                                    formError = "结束日期不能早于开始日期"
                                    return@PrimaryButton
                                }
                                saving = true
                                formError = null
                                scope.launch {
                                    try {
                                        val submitted = api.submitLeave(
                                            LeaveBody(
                                                typeId = typeId,
                                                startDate = start.toString(),
                                                endDate = end.toString(),
                                                halfDay = halfDay,
                                                reason = reason.trim()
                                            )
                                        )
                                        leaveNotice = if (submitted.status == "APPROVED") "请假已自动通过并生效" else "请假申请已提交，等待老板审批"
                                        reason = ""
                                        halfDay = null
                                        reload++
                                    } catch (e: Exception) {
                                        formError = e.message ?: "提交失败"
                                    } finally {
                                        saving = false
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        item {
            SectionHeader("我的请假记录", if (requests.isEmpty()) "暂无记录" else "共 ${requests.size} 条")
        }

        if (requests.isEmpty()) {
            item {
                AppCard {
                    RichEmptyState(
                        title = "暂无请假记录",
                        subtitle = "提交后审批进度会显示在这里",
                        icon = Icons.Outlined.EventBusy,
                        accent = AppAccent.Violet
                    )
                }
            }
        } else {
            items(requests, key = { it.id }) { item ->
                val accent = leaveAccent(item.status)
                Appear {
                    PressableCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(AppSpacing.md)) {
                        Row(verticalAlignment = Alignment.Top) {
                            AccentIcon(Icons.Outlined.EventBusy, accent)
                            Spacer(Modifier.width(AppSpacing.md))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.typeName ?: item.code ?: "请假",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusChip(leaveStatusText(item.status), accent.copy(alpha = 0.16f))
                                }
                                Spacer(Modifier.height(2.dp))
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { cancelTarget = item }) { Text("撤销") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.lg)) }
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

private fun leaveAccent(status: String?): Color = when (status) {
    "PENDING" -> AppAccent.Amber
    "APPROVED" -> AppAccent.Emerald
    "REJECTED" -> AppAccent.Rose
    else -> AppAccent.Slate
}

@Composable
fun OptionPicker(
    title: String,
    options: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit
) {
    FormSheet(title = title, subtitle = "点击选择", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            options.forEach { (label, action) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable {
                            action()
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AppAccent.Blue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label.take(1),
                            color = AppAccent.Blue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FormPickerRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    placeholder: String = "请选择",
    accent: Color = AppAccent.Blue,
    onClick: () -> Unit
) {
    AppSelectField(
        label = label,
        value = value,
        onClick = onClick,
        modifier = modifier,
        placeholder = placeholder,
        accent = accent
    )
}

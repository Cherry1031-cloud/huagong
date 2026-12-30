package com.huagong.erp.nativeapp.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Attachment
import com.huagong.erp.nativeapp.data.IdName
import com.huagong.erp.nativeapp.data.MyExpenseItem
import com.huagong.erp.nativeapp.data.Product
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

@Composable
fun DocumentDraftScreen() {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    val canPo = session.can("pur:order:create")
    val canSo = session.can("inv:stockout:create")
    val canExpense = session.can("fin:expense:create")

    var mode by remember { mutableStateOf(if (canExpense) "mine" else "create") }
    var suppliers by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var warehouses by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageError by remember { mutableStateOf(false) }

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
    var expenseCategory by remember { mutableStateOf("差旅") }
    var expenseDate by remember { mutableStateOf(LocalDate.now().toString()) }

    var poSaving by remember { mutableStateOf(false) }
    var soSaving by remember { mutableStateOf(false) }
    var expenseSaving by remember { mutableStateOf(false) }

    fun notify(text: String, isError: Boolean) {
        message = text
        messageError = isError
    }

    LaunchedEffect(Unit) {
        if (canPo) runCatchingUi { suppliers = api.suppliers() }
        if (canSo) runCatchingUi { warehouses = api.warehouses() }
        if (canPo || canSo) runCatchingUi { products = api.products().records }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(
                start = AppSpacing.screen,
                end = AppSpacing.screen,
                top = AppSpacing.sm
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            GradientHero(colors = AppGradients.teal) {
                Column {
                    Text(
                        "单据与报销",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        "报销可在手机上提交审批、上传票据；采购与其他出入库保存草稿后可在后台确认。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }
            SegmentedPills(
                options = listOf("mine" to "我的报销单", "create" to "新建单据"),
                selected = mode,
                onSelect = { mode = it }
            )
        }

        message?.let { text ->
            Box(Modifier.padding(horizontal = AppSpacing.screen)) {
                NoticeCard(
                    text = text,
                    icon = if (messageError) Icons.Outlined.Warning else Icons.Outlined.CheckCircle,
                    accent = if (messageError) AppAccent.Rose else AppAccent.Emerald
                )
            }
        }

        if (mode == "mine") {
            MyExpensesPanel(
                enabled = canExpense,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = AppSpacing.screen,
                    end = AppSpacing.screen,
                    top = AppSpacing.xs,
                    bottom = AppSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                if (!canPo && !canSo && !canExpense) {
                    item {
                        NoticeCard("当前账号没有单据创建权限", Icons.Outlined.Warning, AppAccent.Slate)
                    }
                }

                if (canExpense) item {
                    SelectCard(
                        title = "新建费用报销单",
                        icon = Icons.Outlined.Payments,
                        accent = AppAccent.Amber
                    ) {
                        AppTextField(
                            value = expenseTitle,
                            onChange = { expenseTitle = it },
                            label = "报销事由 *",
                            placeholder = "例如：12月出差交通住宿费",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column {
                            Text(
                                "费用类别",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = AppSpacing.xs)
                            )
                            AppChoiceChips(
                                options = listOf(
                                    "差旅" to "差旅",
                                    "交通" to "交通",
                                    "招待" to "招待",
                                    "办公" to "办公",
                                    "其他" to "其他"
                                ),
                                selected = expenseCategory,
                                onSelect = { expenseCategory = it },
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                accent = AppAccent.Amber
                            )
                        }
                        AppDateField(
                            label = "费用发生日期",
                            value = expenseDate,
                            onValueChange = { expenseDate = it },
                            accent = AppAccent.Amber,
                            modifier = Modifier.fillMaxWidth()
                        )
                        AppTextField(
                            value = expenseAmount,
                            onChange = { expenseAmount = it },
                            label = "金额（元） *",
                            placeholder = "请输入报销金额",
                            leadingIcon = Icons.Outlined.Payments,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            accent = AppAccent.Amber,
                            modifier = Modifier.fillMaxWidth()
                        )
                        AppTextField(
                            value = expenseRemark,
                            onChange = { expenseRemark = it },
                            label = "备注",
                            placeholder = "补充说明（选填）",
                            singleLine = false,
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(AppSpacing.xs))
                        PrimaryButton(
                            text = "保存报销草稿（可在“我的报销单”提交审批）",
                            loading = expenseSaving,
                            enabled = !expenseSaving && expenseTitle.isNotBlank() && expenseAmount.isNotBlank(),
                            onClick = {
                                val amt = expenseAmount.toDoubleOrNull()
                                if (amt == null || amt <= 0) {
                                    notify("请输入正确的报销金额", true)
                                    return@PrimaryButton
                                }
                                expenseSaving = true
                                scope.launch {
                                    try {
                                        val id = api.createExpenseDraft(
                                            expenseTitle.trim(), expenseAmount.trim(),
                                            expenseRemark.trim(), expenseCategory, expenseDate
                                        )
                                        expenseTitle = ""
                                        expenseAmount = ""
                                        expenseRemark = ""
                                        notify("报销草稿已保存，上传票据后可提交审批", false)
                                        mode = "mine"
                                    } catch (e: Exception) {
                                        notify(e.message ?: "保存失败", true)
                                    } finally {
                                        expenseSaving = false
                                    }
                                }
                            }
                        )
                    }
                }

                if (canPo) item {
                    SelectCard(
                        title = "采购订单草稿",
                        icon = Icons.Outlined.Description,
                        accent = AppAccent.Blue
                    ) {
                        EntitySelect(
                            label = "供应商",
                            options = suppliers.map { it.id to (it.name ?: it.code ?: "-") },
                            selectedId = poSupplier?.id
                        ) { id -> poSupplier = suppliers.firstOrNull { it.id == id } }
                        EntitySelect(
                            label = "产品",
                            options = products.map { it.id to (it.name ?: it.code ?: "-") },
                            selectedId = poProduct?.id
                        ) { id -> poProduct = products.firstOrNull { it.id == id } }
                        AppTextField(
                            value = poQuantity,
                            onChange = { poQuantity = it },
                            label = "数量",
                            placeholder = "请输入采购数量",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        AppTextField(
                            value = poPrice,
                            onChange = { poPrice = it },
                            label = "单价（可选）",
                            placeholder = "请输入采购单价",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(AppSpacing.xs))
                        PrimaryButton(
                            text = "保存采购草稿",
                            loading = poSaving,
                            enabled = !poSaving && poSupplier != null && poProduct != null,
                            onClick = {
                                val supplier = poSupplier ?: return@PrimaryButton
                                val product = poProduct ?: return@PrimaryButton
                                poSaving = true
                                scope.launch {
                                    try {
                                        api.createPurchaseDraft(supplier.id, product.id, poQuantity, poPrice)
                                        notify("采购订单草稿已创建，可在后台确认或提交审批", false)
                                    } catch (e: Exception) {
                                        notify(e.message ?: "保存失败", true)
                                    } finally {
                                        poSaving = false
                                    }
                                }
                            }
                        )
                    }
                }

                if (canSo) item {
                    SelectCard(
                        title = "其他出库草稿",
                        icon = Icons.Outlined.Inventory2,
                        accent = AppAccent.Teal
                    ) {
                        Text(
                            "用于内部领用、样品赠送等非合同出库，不关联销售合同已发货数量；客户销售发货请在电脑后台「销售管理 → 销售出库」操作。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        EntitySelect(
                            label = "仓库",
                            options = warehouses.map { it.id to (it.name ?: it.code ?: "-") },
                            selectedId = soWarehouse?.id
                        ) { id -> soWarehouse = warehouses.firstOrNull { it.id == id } }
                        EntitySelect(
                            label = "产品",
                            options = products.map { it.id to (it.name ?: it.code ?: "-") },
                            selectedId = soProduct?.id
                        ) { id -> soProduct = products.firstOrNull { it.id == id } }
                        AppTextField(
                            value = soQuantity,
                            onChange = { soQuantity = it },
                            label = "数量",
                            placeholder = "请输入出库数量",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(AppSpacing.xs))
                        PrimaryButton(
                            text = "保存其他出库草稿",
                            loading = soSaving,
                            enabled = !soSaving && soWarehouse != null && soProduct != null,
                            onClick = {
                                val warehouse = soWarehouse ?: return@PrimaryButton
                                val product = soProduct ?: return@PrimaryButton
                                soSaving = true
                                scope.launch {
                                    try {
                                        api.createStockOutDraft(warehouse.id, product.id, soQuantity)
                                        notify("其他出库草稿已创建，可在库存模块确认", false)
                                    } catch (e: Exception) {
                                        notify(e.message ?: "保存失败", true)
                                    } finally {
                                        soSaving = false
                                    }
                                }
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(AppSpacing.lg)) }
            }
        }
    }
}

@Composable
private fun MyExpensesPanel(enabled: Boolean, modifier: Modifier = Modifier) {
    if (!enabled) {
        Box(Modifier.fillMaxSize().padding(AppSpacing.lg)) {
            NoticeCard("当前账号没有费用报销权限", Icons.Outlined.Warning, AppAccent.Slate)
        }
        return
    }
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var rows by remember { mutableStateOf<List<MyExpenseItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var uploadTarget by remember { mutableStateOf<MyExpenseItem?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var attachments by remember { mutableStateOf<Map<String, List<Attachment>>>(emptyMap()) }
    var hint by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = rows.isEmpty()
        try {
            val page = api.myExpenses(1, 30)
            rows = page.records
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (rows.isEmpty()) error = e.message ?: "加载失败"
            else hint = e.message ?: "刷新失败，显示上次数据"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(reload) {
        load()
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = uploadTarget
        uploadTarget = null
        if (uri != null && target?.id != null) {
            val expenseId = target.id!!
            scope.launch {
                busyId = expenseId
                try {
                    val resolver = context.contentResolver
                    val name = resolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                    } ?: "receipt.bin"
                    val type = resolver.getType(uri) ?: "application/octet-stream"
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取所选文件")
                    api.uploadAttachment("EXPENSE", expenseId, name, type, bytes)
                    attachments = attachments + (expenseId to api.attachments("EXPENSE", expenseId))
                    hint = "票据附件已上传"
                } catch (e: Exception) {
                    hint = e.message ?: "上传附件失败"
                } finally {
                    busyId = null
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "共 ${rows.size} 条最近报销记录",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { reload++ }) { Text("刷新") }
            }
        }
        hint?.let { msg ->
            item { NoticeCard(msg, Icons.Outlined.CheckCircle, AppAccent.Blue) }
        }
        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(AppSpacing.xl), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp))
                }
            }
        } else if (error != null && rows.isEmpty()) {
            item { ErrorBox(error!!) { reload++ } }
        } else if (rows.isEmpty()) {
            item {
                RichEmptyState(
                    title = "暂无报销单",
                    subtitle = "点上方“新建单据”创建报销草稿后，可在这里上传票据并提交老板审批",
                    icon = Icons.Outlined.Payments,
                    accent = AppAccent.Amber
                )
            }
        }

        items(rows, key = { it.id ?: it.code ?: it.title ?: "" }) { item ->
            val id = item.id.orEmpty()
            val status = item.status.orEmpty()
            val accent = when (status) {
                "APPROVED", "PAID" -> AppAccent.Emerald
                "SUBMITTED" -> AppAccent.Amber
                "REJECTED" -> AppAccent.Rose
                else -> AppAccent.Slate
            }
            val statusLabel = when (status) {
                "DRAFT" -> "草稿"
                "SUBMITTED" -> "审批中"
                "APPROVED" -> "已通过"
                "REJECTED" -> "已驳回"
                "PAID" -> "已付款"
                else -> status
            }
            PressableCard(
                contentPadding = PaddingValues(AppSpacing.md),
                onClick = {
                    if (expandedId == id) expandedId = null
                    else {
                        expandedId = id
                        scope.launch {
                            runCatchingUi { attachments = attachments + (id to api.attachments("EXPENSE", id)) }
                        }
                    }
                }
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            item.title ?: item.code ?: "报销单",
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusChip(statusLabel, color = accent.copy(alpha = 0.14f))
                    }
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        "${item.code ?: "-"}  ·  ${item.expenseDate ?: "-"}  ·  ${money(item.totalAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(AppSpacing.sm))

                    if (expandedId == id) {
                        val files = attachments[id].orEmpty()
                        if (files.isEmpty()) {
                            Text(
                                "暂无票据附件，可点击下方“上传票据”拍照/选文件上传",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        files.forEach { f ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    f.name ?: "附件",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatchingUi {
                                            val bytes = api.downloadAttachment(f.fileId ?: return@runCatchingUi)
                                            val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                                            val out = File(dir, f.name ?: "expense-file")
                                            out.writeBytes(bytes)
                                            val uri = FileProvider.getUriForFile(
                                                context, "${context.packageName}.files", out
                                            )
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW).setDataAndType(
                                                    uri, f.contentType ?: "*/*"
                                                ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            )
                                        }
                                    }
                                }) { Text("查看") }
                            }
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isBusy = busyId == id
                        if (status == "DRAFT" || status == "REJECTED") {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = {
                                    uploadTarget = item
                                    pickFile.launch(arrayOf("*/*"))
                                }
                            ) { Text(if (isBusy) "处理中…" else "上传票据") }
                            Spacer(Modifier.size(AppSpacing.xs))
                            Button(
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                onClick = {
                                    busyId = id
                                    scope.launch {
                                        try {
                                            api.submitExpense(id)
                                            hint = "报销单已提交老板审批"
                                            load()
                                        } catch (e: Exception) {
                                            hint = e.message ?: "提交失败"
                                        } finally {
                                            busyId = null
                                        }
                                    }
                                }
                            ) { Text("提交审批") }
                        } else if (status == "SUBMITTED") {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = {
                                    busyId = id
                                    scope.launch {
                                        try {
                                            api.withdrawExpense(id)
                                            hint = "已撤回为草稿，可修改后重新提交"
                                            load()
                                        } catch (e: Exception) {
                                            hint = e.message ?: "撤回失败"
                                        } finally {
                                            busyId = null
                                        }
                                    }
                                }
                            ) { Text("撤回审批") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    AppCard {
        Column(
            Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentIcon(icon, accent, size = 38.dp, iconSize = 20.dp, shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.width(AppSpacing.sm))
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(2.dp))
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
    val selected = options.firstOrNull { it.first == selectedId }?.second
    Box {
        AppSelectField(
            label = label,
            value = selected,
            onClick = { open = true },
            placeholder = "请选择$label",
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.take(100).forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        open = false
                        onSelect(id)
                    }
                )
            }
        }
    }
}

package com.huagong.erp.nativeapp.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import com.huagong.erp.nativeapp.AppGraph
import androidx.core.content.FileProvider
import com.huagong.erp.nativeapp.data.Attachment
import com.huagong.erp.nativeapp.data.Contract
import com.huagong.erp.nativeapp.data.Customer
import com.huagong.erp.nativeapp.data.Payroll
import com.huagong.erp.nativeapp.data.Stock
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun CustomersScreen() {
    val api = AppGraph.api
    var keyword by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var total by remember { mutableLongStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Customer?>(null) }
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var attachmentBusy by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val session = AppGraph.session

    suspend fun loadAttachments(customer: Customer) {
        attachmentBusy = true
        attachmentError = null
        try {
            attachments = api.attachments("CUSTOMER", customer.id)
        } catch (e: Exception) {
            attachmentError = e.message ?: "加载附件失败"
        } finally {
            attachmentBusy = false
        }
    }

    fun openAttachment(attachment: Attachment) {
        val fileId = attachment.fileId ?: return
        scope.launch {
            try {
                val bytes = api.downloadAttachment(fileId)
                val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val file = File(dir, attachment.name ?: "attachment")
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.files", file
                )
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, attachment.contentType ?: "*/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (e: Exception) {
                attachmentError = e.message ?: "打开附件失败"
            }
        }
    }

    fun uploadAttachment(uri: Uri) {
        val customer = selected ?: return
        scope.launch {
            attachmentBusy = true
            attachmentError = null
            try {
                val resolver = context.contentResolver
                val name = resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                } ?: "upload.bin"
                val type = resolver.getType(uri) ?: "application/octet-stream"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("无法读取文件")
                api.uploadAttachment("CUSTOMER", customer.id, name, type, bytes)
                loadAttachments(customer)
            } catch (e: Exception) {
                attachmentError = e.message ?: "上传附件失败"
            } finally {
                attachmentBusy = false
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { uploadAttachment(it) } }

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.customers(keyword, page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
        } catch (e: Exception) {
            error = e.message ?: "加载客户失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBar(keyword, { keyword = it }, { reload++ })
        if (session.can("crm:customer:create")) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen),
                horizontalArrangement = Arrangement.End
            ) {
                Button(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("新增客户")
                }
            }
        }
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无客户")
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
                    items(items, key = { it.id }) { customer ->
                        AppCard(Modifier.clickable {
                            selected = customer
                            scope.launch { loadAttachments(customer) }
                        }) {
                            Column(Modifier.padding(AppSpacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        customer.name ?: "-",
                                        modifier = Modifier.weight(1f),
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    StatusChip(customer.level ?: "未分级")
                                }
                                Spacer(Modifier.height(AppSpacing.xs))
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
                                    Spacer(Modifier.height(AppSpacing.xs))
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(AppSpacing.sm))
                                Text(
                                    "查看详情 / 附件",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = items.size < total,
                            onLoadMore = {
                                if (!loadingMore) {
                                    scope.launch {
                                        loadingMore = true
                                        runCatching { fetch(page + 1, replace = false) }
                                            .onFailure { error = it.message ?: "加载更多失败" }
                                        loadingMore = false
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        CustomerCreateDialog(
            onDismiss = { creating = false },
            onCreated = { reload++ }
        )
    }

    selected?.let { customer ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(customer.name ?: "客户详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("客户编号：${customer.code ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("等级：${customer.level ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("负责人：${customer.ownerName ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("电话：${customer.phone ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("地址：${customer.address ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "状态：${if (customer.status == 0) "停用" else "正常"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("附件", fontWeight = FontWeight.SemiBold)
                    if (attachmentBusy) Text("处理中…", style = MaterialTheme.typography.bodySmall)
                    attachmentError?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (attachments.isEmpty() && !attachmentBusy) {
                        Text("暂无附件", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    attachments.forEach { attachment ->
                        Text(
                            attachment.name ?: "附件",
                            modifier = Modifier.clickable { openAttachment(attachment) },
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickFile.launch(arrayOf("*/*")) }) {
                    Text("上传附件")
                }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text("关闭") }
            }
        )
    }
}

@Composable
fun ContractsScreen() {
    val api = AppGraph.api
    var keyword by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Contract>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var total by remember { mutableLongStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Contract?>(null) }
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var attachmentBusy by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val session = AppGraph.session

    suspend fun loadAttachments(contract: Contract) {
        attachmentBusy = true
        attachmentError = null
        try {
            attachments = api.attachments("CONTRACT", contract.id)
        } catch (e: Exception) {
            attachmentError = e.message ?: "加载附件失败"
        } finally {
            attachmentBusy = false
        }
    }

    fun openAttachment(attachment: Attachment) {
        val fileId = attachment.fileId ?: return
        scope.launch {
            try {
                val bytes = api.downloadAttachment(fileId)
                val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val file = File(dir, attachment.name ?: "attachment")
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.files", file
                )
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, attachment.contentType ?: "*/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (e: Exception) {
                attachmentError = e.message ?: "打开附件失败"
            }
        }
    }

    fun uploadAttachment(uri: Uri) {
        val contract = selected ?: return
        scope.launch {
            attachmentBusy = true
            attachmentError = null
            try {
                val resolver = context.contentResolver
                val name = resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                } ?: "upload.bin"
                val type = resolver.getType(uri) ?: "application/octet-stream"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("无法读取文件")
                api.uploadAttachment("CONTRACT", contract.id, name, type, bytes)
                loadAttachments(contract)
            } catch (e: Exception) {
                attachmentError = e.message ?: "上传附件失败"
            } finally {
                attachmentBusy = false
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { uploadAttachment(it) } }

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.contracts(keyword, page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
        } catch (e: Exception) {
            error = e.message ?: "加载合同失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBar(keyword, { keyword = it }, { reload++ })
        if (session.can("sal:contract:create")) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen),
                horizontalArrangement = Arrangement.End
            ) {
                Button(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("新增合同")
                }
            }
        }
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox("暂无合同")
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
                    items(items, key = { it.id }) { contract ->
                        AppCard(Modifier.clickable {
                            selected = contract
                            scope.launch { loadAttachments(contract) }
                        }) {
                            Column(Modifier.padding(AppSpacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        contract.title ?: contract.code ?: "-",
                                        modifier = Modifier.weight(1f),
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    StatusChip(contractStatusText(contract.status))
                                }
                                Spacer(Modifier.height(AppSpacing.xs))
                                Text(
                                    listOfNotNull(
                                        contract.code,
                                        contract.customerName,
                                        contract.signDate
                                    ).joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(AppSpacing.sm))
                                Text(
                                    money(contract.totalAmount),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(AppSpacing.sm))
                                Text(
                                    "查看详情 / 附件",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = items.size < total,
                            onLoadMore = {
                                if (!loadingMore) {
                                    scope.launch {
                                        loadingMore = true
                                        runCatching { fetch(page + 1, replace = false) }
                                            .onFailure { error = it.message ?: "加载更多失败" }
                                        loadingMore = false
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        ContractCreateDialog(
            onDismiss = { creating = false },
            onCreated = { reload++ }
        )
    }

    selected?.let { contract ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(contract.title ?: contract.code ?: "合同详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("合同编号：${contract.code ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("客户：${contract.customerName ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("签订日期：${contract.signDate ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    Text("状态：${contractStatusText(contract.status)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "合同金额：${money(contract.totalAmount)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("附件", fontWeight = FontWeight.SemiBold)
                    if (attachmentBusy) Text("处理中…", style = MaterialTheme.typography.bodySmall)
                    attachmentError?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (attachments.isEmpty() && !attachmentBusy) {
                        Text("暂无附件", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    attachments.forEach { attachment ->
                        Text(
                            attachment.name ?: "附件",
                            modifier = Modifier.clickable { openAttachment(attachment) },
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickFile.launch(arrayOf("*/*")) }) {
                    Text("上传附件")
                }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text("关闭") }
            }
        )
    }
}

@Composable
fun StockScreen() {
    val api = AppGraph.api
    var keyword by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Stock>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var total by remember { mutableLongStateOf(0) }
    val scope = rememberCoroutineScope()

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.stocks(keyword, page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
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
                    items(items, key = { it.id }) { stock ->
                        AppCard() {
                            Column(Modifier.padding(AppSpacing.lg)) {
                                Text(
                                    stock.productName ?: "-",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(AppSpacing.xs))
                                Text(
                                    listOfNotNull(
                                        stock.productCode,
                                        stock.spec,
                                        stock.warehouseName
                                    ).joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(AppSpacing.sm))
                                Text(
                                    "库存 ${stock.quantity ?: 0.0} ${stock.unit ?: ""}",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            hasMore = items.size < total,
                            onLoadMore = {
                                if (!loadingMore) {
                                    scope.launch {
                                        loadingMore = true
                                        runCatching { fetch(page + 1, replace = false) }
                                            .onFailure { error = it.message ?: "加载更多失败" }
                                        loadingMore = false
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PayrollScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Payroll>>(emptyList()) }
    var total by remember { mutableLongStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.myPayrolls(page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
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
                modifier = Modifier.fillMaxSize().padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                items(items, key = { it.id }) { payroll ->
                    AppCard() {
                        Column(Modifier.padding(AppSpacing.lg)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    payroll.period ?: "-",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                StatusChip(payrollStatusText(payroll.status))
                            }
                            Spacer(Modifier.height(AppSpacing.sm))
                            Text(
                                "实发 ${money(payroll.netAmount)}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(AppSpacing.sm))
                            Text(
                                "应发 ${money(payroll.grossAmount)}  ·  提成 ${money(payroll.commissionAmount)}  ·  出勤 ${payroll.attendanceDays ?: 0.0} 天",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item {
                    LoadMoreFooter(
                        loading = loadingMore,
                        hasMore = items.size < total,
                        onLoadMore = {
                            if (!loadingMore) {
                                scope.launch {
                                    loadingMore = true
                                    runCatching { fetch(page + 1, replace = false) }
                                        .onFailure { error = it.message ?: "加载更多失败" }
                                    loadingMore = false
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchBar(value: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    AppSearchField(
        value = value,
        onChange = onChange,
        onSearch = onSearch,
        modifier = Modifier.padding(horizontal = AppSpacing.screen)
    )
}


private fun contractStatusText(status: String?): String = when (status) {
    "DRAFT" -> "草稿"
    "PENDING" -> "待生效"
    "PENDING_APPROVAL" -> "待审批"
    "ACTIVE" -> "生效执行"
    "COMPLETED" -> "已完成"
    "CLOSED" -> "已关闭"
    else -> status ?: "-"
}

private fun payrollStatusText(status: String?): String = when (status) {
    "DRAFT" -> "待发放"
    "PAID" -> "已发放"
    else -> status ?: "-"
}

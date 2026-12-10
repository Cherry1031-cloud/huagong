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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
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
            attachments = api.attachments("CRM_CUSTOMER", customer.id)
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
                api.uploadAttachment("CRM_CUSTOMER", customer.id, name, type, bytes)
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
        if (session.can("crm:customer:create")) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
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
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { customer ->
                    AppCard(Modifier.clickable {
                        selected = customer
                        scope.launch { loadAttachments(customer) }
                    }) {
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
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "查看/上传附件",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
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
            title = { Text("${customer.name ?: "客户"} · 附件") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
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
            attachments = api.attachments("SALES_CONTRACT", contract.id)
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
                api.uploadAttachment("SALES_CONTRACT", contract.id, name, type, bytes)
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
        if (session.can("sal:contract:create")) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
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
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { contract ->
                    AppCard(Modifier.clickable {
                        selected = contract
                        scope.launch { loadAttachments(contract) }
                    }) {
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
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "查看/上传附件",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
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
            title = { Text("${contract.title ?: contract.code ?: "合同"} · 附件") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    AppCard() {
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
                AppCard() {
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
    AppSearchField(value, onChange, onSearch)
}

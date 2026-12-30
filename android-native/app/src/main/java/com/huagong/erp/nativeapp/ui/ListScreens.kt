package com.huagong.erp.nativeapp.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.huagong.erp.nativeapp.AppGraph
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (total > 0) "共 $total 位客户" else "客户列表",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (session.can("crm:customer:create")) {
                AddPillButton("新增客户") { creating = true }
            }
        }
        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = "暂无客户",
                    subtitle = "新增客户后可在这里查看详情与附件",
                    icon = Icons.Outlined.People,
                    accent = AppAccent.Blue,
                    actionLabel = if (session.can("crm:customer:create")) "新增客户" else null,
                    onAction = { creating = true }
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
                        bottom = AppSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { customer ->
                        val accent = when (customer.level) {
                            "A" -> AppAccent.Amber
                            "B" -> AppAccent.Blue
                            else -> AppAccent.Slate
                        }
                        Appear {
                            PressableCard(
                                onClick = {
                                    selected = customer
                                    scope.launch { loadAttachments(customer) }
                                }
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(accent, accent.copy(alpha = 0.7f))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            (customer.name ?: "客").take(1),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        )
                                    }
                                    Spacer(Modifier.width(AppSpacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                customer.name ?: "-",
                                                modifier = Modifier.weight(1f),
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.width(AppSpacing.xs))
                                            StatusChip(
                                                customer.level ?: "未分级",
                                                accent.copy(alpha = 0.16f)
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            listOfNotNull(
                                                customer.code,
                                                customer.phone,
                                                customer.ownerName
                                            ).joinToString("  ·  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        customer.address?.takeIf { it.isNotBlank() }?.let {
                                            Spacer(Modifier.height(AppSpacing.xs))
                                            Text(
                                                it,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }
                                        Spacer(Modifier.height(AppSpacing.sm))
                                        Text(
                                            "查看详情 / 附件",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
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
                                if (!loadingMore) {
                                    scope.launch {
                                        loadingMore = true
                                        runCatchingUi { fetch(page + 1, replace = false) }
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
        val accent = when (customer.level) {
            "A" -> AppAccent.Amber
            "B" -> AppAccent.Blue
            else -> AppAccent.Slate
        }
        FormSheet(
            title = customer.name ?: "客户详情",
            subtitle = customer.code?.let { "客户编号 $it" },
            icon = Icons.Outlined.People,
            accent = accent,
            onDismiss = { selected = null }
        ) {
            FormSection {
                InfoRow("等级", customer.level ?: "-", accent)
                InfoRow("负责人", customer.ownerName ?: "-")
                InfoRow("电话", customer.phone ?: "-")
                InfoRow("地址", customer.address ?: "-")
                InfoRow("状态", if (customer.status == 0) "停用" else "正常")
            }
            Spacer(Modifier.height(AppSpacing.lg))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "附件",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (attachmentBusy) {
                    Text(
                        "处理中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(AppSpacing.xs))
            attachmentError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (attachments.isEmpty() && !attachmentBusy) {
                Text(
                    "暂无附件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            attachments.forEach { attachment ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { openAttachment(attachment) }
                        .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Description,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text(
                        attachment.name ?: "附件",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                text = "上传附件",
                icon = Icons.Outlined.Add,
                onClick = { pickFile.launch(arrayOf("*/*")) }
            )
            TextButton(
                onClick = { selected = null },
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs)
            ) { Text("关闭") }
        }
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
    var submittingApproval by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (total > 0) "共 $total 份合同" else "合同列表",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (session.can("sal:contract:create")) {
                AddPillButton("新增合同") { creating = true }
            }
        }
        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = "暂无合同",
                    subtitle = "新增合同后可在这里查看金额与附件",
                    icon = Icons.Outlined.Description,
                    accent = AppAccent.Violet,
                    actionLabel = if (session.can("sal:contract:create")) "新增合同" else null,
                    onAction = { creating = true }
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
                        bottom = AppSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { contract ->
                        val accent = contractAccent(contract.status)
                        Appear {
                            PressableCard(
                                onClick = {
                                    selected = contract
                                    scope.launch { loadAttachments(contract) }
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AccentIcon(Icons.Outlined.Description, accent, size = 42.dp, iconSize = 22.dp)
                                    Spacer(Modifier.width(AppSpacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            contract.title ?: contract.code ?: "-",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            listOfNotNull(
                                                contract.code,
                                                contract.customerName,
                                                contract.signDate
                                            ).joinToString("  ·  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(AppSpacing.sm))
                                    StatusChip(contractStatusText(contract.status), accent.copy(alpha = 0.16f))
                                }
                                Spacer(Modifier.height(AppSpacing.md))
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "合同金额",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            money(contract.totalAmount),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                    Text(
                                        "查看详情 / 附件",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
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
                                        runCatchingUi { fetch(page + 1, replace = false) }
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
        val accent = contractAccent(contract.status)
        FormSheet(
            title = contract.title ?: contract.code ?: "合同详情",
            subtitle = contract.code?.let { "合同编号 $it" },
            icon = Icons.Outlined.Description,
            accent = accent,
            onDismiss = { selected = null }
        ) {
            FormSection {
                InfoRow("客户", contract.customerName ?: "-")
                InfoRow("签订日期", contract.signDate ?: "-")
                InfoRow("状态", contractStatusText(contract.status), accent)
                InfoRow("合同金额", money(contract.totalAmount), accent)
            }
            if (contract.status == "DRAFT" && session.can("sal:contract:status")) {
                Spacer(Modifier.height(AppSpacing.lg))
                submitError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(AppSpacing.xs))
                }
                PrimaryButton(
                    text = if (submittingApproval) "提交中…" else "提交审批",
                    icon = Icons.Outlined.Add,
                    loading = submittingApproval,
                    enabled = !submittingApproval,
                    onClick = {
                        scope.launch {
                            submittingApproval = true
                            submitError = null
                            try {
                                api.submitContract(contract.id)
                                selected = null
                                reload++
                            } catch (e: Exception) {
                                submitError = e.message ?: "提交审批失败"
                            } finally {
                                submittingApproval = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(AppSpacing.lg))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "附件",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (attachmentBusy) {
                    Text(
                        "处理中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(AppSpacing.xs))
            attachmentError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (attachments.isEmpty() && !attachmentBusy) {
                Text(
                    "暂无附件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            attachments.forEach { attachment ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { openAttachment(attachment) }
                        .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Description,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text(
                        attachment.name ?: "附件",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                text = "上传附件",
                icon = Icons.Outlined.Add,
                onClick = { pickFile.launch(arrayOf("*/*")) }
            )
            TextButton(
                onClick = { selected = null },
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs)
            ) { Text("关闭") }
        }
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
        if (total > 0) {
            Text(
                "共 $total 条库存记录",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm)
            )
        }
        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = "暂无库存数据",
                    subtitle = "商品入库后库存会显示在这里",
                    icon = Icons.Outlined.Inventory2,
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
                        bottom = AppSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { stock ->
                        Appear {
                            PressableCard(contentPadding = PaddingValues(AppSpacing.md)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AccentIcon(Icons.Outlined.Inventory2, AppAccent.Teal)
                                    Spacer(Modifier.width(AppSpacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stock.productName ?: "-",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            listOfNotNull(
                                                stock.productCode,
                                                stock.spec,
                                                stock.warehouseName
                                            ).joinToString("  ·  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.height(AppSpacing.sm))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AppAccent.Teal.copy(alpha = 0.10f))
                                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "当前库存",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${stock.quantity ?: 0.0} ${stock.unit ?: ""}",
                                        fontWeight = FontWeight.Bold,
                                        color = AppAccent.Teal,
                                        fontSize = 17.sp
                                    )
                                }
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
                                        runCatchingUi { fetch(page + 1, replace = false) }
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
        loading && items.isEmpty() -> SkeletonListBox()
        error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
        items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            RichEmptyState(
                title = "暂无工资条",
                subtitle = "工资单生成后会显示在这里",
                icon = Icons.Outlined.Payments,
                accent = AppAccent.Emerald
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
                    top = AppSpacing.sm,
                    bottom = AppSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                items(items, key = { it.id }) { payroll ->
                    val paid = payroll.status == "PAID"
                    val accent = if (paid) AppAccent.Emerald else AppAccent.Amber
                    Appear {
                        AppCard {
                            Column(Modifier.padding(AppSpacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AccentIcon(Icons.Outlined.Payments, accent, size = 38.dp, iconSize = 20.dp)
                                    Spacer(Modifier.width(AppSpacing.sm))
                                    Text(
                                        payroll.period ?: "-",
                                        modifier = Modifier.weight(1f),
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    StatusChip(payrollStatusText(payroll.status), accent.copy(alpha = 0.16f))
                                }
                                Spacer(Modifier.height(AppSpacing.md))
                                Text(
                                    "实发工资",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    money(payroll.netAmount),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Spacer(Modifier.height(AppSpacing.md))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                Spacer(Modifier.height(AppSpacing.sm))
                                InfoRow("应发工资", money(payroll.grossAmount))
                                InfoRow("提成", money(payroll.commissionAmount))
                                InfoRow(
                                    "绩效工资",
                                    "${money(payroll.performanceAmount)}（系数 ${payroll.performanceCoefficient ?: 0.0}）"
                                )
                                InfoRow(
                                    "出勤天数",
                                    "${payroll.attendanceDays ?: 0.0} / ${payroll.standardDays ?: 0.0} 天"
                                )
                                InfoRow("考勤扣款", money(payroll.attendanceDeduction))
                                if ((payroll.lateDeduction ?: 0.0) > 0.0) {
                                    InfoRow("迟到扣款", money(payroll.lateDeduction))
                                }
                                if ((payroll.lateCount ?: 0) > 0 || (payroll.lateMinutes ?: 0) > 0) {
                                    InfoRow("迟到统计", "${payroll.lateCount ?: 0} 次 / ${payroll.lateMinutes ?: 0} 分钟")
                                }
                                InfoRow("个人所得税", money(payroll.incomeTax))
                                if (payroll.attendanceChanged == true) {
                                    Spacer(Modifier.height(AppSpacing.sm))
                                    NoticeCard(
                                        "考勤数据在工资单生成后已发生变化，建议重新生成后核对",
                                        Icons.Outlined.Warning,
                                        AppAccent.Amber
                                    )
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
                            if (!loadingMore) {
                                scope.launch {
                                    loadingMore = true
                                    runCatchingUi { fetch(page + 1, replace = false) }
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
        modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm)
    )
}

/** 小巧的渐变色“新增”胶囊按钮。 */
@Composable
private fun AddPillButton(text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(AppGradients.primary))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.Add,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

private fun contractAccent(status: String?): Color = when (status) {
    "ACTIVE" -> AppAccent.Emerald
    "PENDING", "PENDING_APPROVAL" -> AppAccent.Amber
    "COMPLETED" -> AppAccent.Blue
    "CLOSED" -> AppAccent.Slate
    else -> AppAccent.Violet
}

private fun contractStatusText(status: String?): String = when (status) {
    "DRAFT" -> "草稿"
    "PENDING" -> "审批中"
    "PENDING_APPROVAL" -> "折扣审批中"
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

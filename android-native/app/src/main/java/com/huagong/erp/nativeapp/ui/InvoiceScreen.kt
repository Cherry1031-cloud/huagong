package com.huagong.erp.nativeapp.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Attachment
import com.huagong.erp.nativeapp.data.InvoiceSummary
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun InvoicesScreen() {
    val api = AppGraph.api
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<InvoiceSummary>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<InvoiceSummary?>(null) }
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var attachmentError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { rows = api.invoices().records }
            .onFailure { error = it.message ?: "加载发票失败" }
    }

    fun openInvoice(invoice: InvoiceSummary) {
        selected = invoice
        attachments = emptyList()
        attachmentError = null
        scope.launch {
            runCatching { attachments = api.attachments("INVOICE", invoice.id) }
                .onFailure { attachmentError = it.message ?: "加载附件失败" }
        }
    }

    fun download(attachment: Attachment) {
        val fileId = attachment.fileId ?: return
        scope.launch {
            runCatching {
                val bytes = api.downloadAttachment(fileId)
                val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val file = File(dir, attachment.name ?: "attachment")
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.files", file
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, attachment.contentType ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            }.onFailure { attachmentError = it.message ?: "下载失败" }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("发票", style = MaterialTheme.typography.titleLarge)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
        items(rows) { invoice ->
            Card(Modifier.fillMaxWidth().clickable { openInvoice(invoice) }) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(invoice.invoiceNo ?: "-", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Text(invoice.status ?: "-", fontSize = 12.sp)
                    }
                    Text(
                        "${invoice.partnerName ?: "-"} · ${invoice.currency ?: "CNY"} ${invoice.totalAmount ?: 0}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    selected?.let { invoice ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("发票 ${invoice.invoiceNo ?: ""}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("对方：${invoice.partnerName ?: "-"}")
                    Text("金额：${invoice.currency ?: "CNY"} ${invoice.totalAmount ?: 0}")
                    Text("状态：${invoice.status ?: "-"}")
                    Text("附件", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    attachmentError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    if (attachments.isEmpty()) {
                        Text("暂无附件", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    attachments.forEach { attachment ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(attachment.name ?: "附件", modifier = Modifier.weight(1f), fontSize = 13.sp)
                            TextButton(onClick = { download(attachment) }) { Text("下载") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selected = null }) { Text("关闭") }
            }
        )
    }
}

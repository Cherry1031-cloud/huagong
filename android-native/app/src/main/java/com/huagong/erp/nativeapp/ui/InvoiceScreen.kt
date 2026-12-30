@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<InvoiceSummary?>(null) }
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var attachmentError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        error = null
        runCatchingUi { rows = api.invoices().records }
            .onFailure { error = it.message ?: "加载发票失败" }
        loading = false
    }

    fun openInvoice(invoice: InvoiceSummary) {
        selected = invoice
        attachments = emptyList()
        attachmentError = null
        scope.launch {
            runCatchingUi { attachments = api.attachments("INVOICE", invoice.id) }
                .onFailure { attachmentError = it.message ?: "加载附件失败" }
        }
    }

    fun download(attachment: Attachment) {
        val fileId = attachment.fileId ?: return
        scope.launch {
            runCatchingUi {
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

    when {
        loading && rows.isEmpty() -> SkeletonListBox()
        error != null && rows.isEmpty() -> ErrorBox(error!!)
        rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            RichEmptyState(
                title = "暂无发票",
                subtitle = "开具或录入发票后会显示在这里",
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                accent = AppAccent.Amber
            )
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.screen,
                end = AppSpacing.screen,
                top = AppSpacing.sm,
                bottom = AppSpacing.xxl
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item {
                Appear {
                    GradientHero(colors = AppGradients.warm) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "发票",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                GlassTag("共 ${rows.size} 张")
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(
                                "查看发票金额、状态和附件",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f)
                            )
                            Spacer(Modifier.height(AppSpacing.md))
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(
                                    "发票金额合计",
                                    color = Color.White.copy(alpha = 0.82f),
                                    fontSize = 11.sp
                                )
                                Text(
                                    money(rows.sumOf { it.totalAmount ?: 0.0 }),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp
                                )
                            }
                        }
                    }
                }
            }
            items(rows, key = { it.id }) { invoice ->
                val accent = if (invoice.status == "VOID") AppAccent.Slate else AppAccent.Emerald
                Appear {
                    PressableCard(onClick = { openInvoice(invoice) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentIcon(
                                Icons.AutoMirrored.Outlined.ReceiptLong,
                                accent,
                                size = 42.dp,
                                iconSize = 22.dp
                            )
                            Spacer(Modifier.width(AppSpacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    invoice.invoiceNo ?: "-",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    invoice.partnerName ?: "-",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${invoice.currency ?: "CNY"} ${invoice.totalAmount ?: 0}",
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Spacer(Modifier.height(4.dp))
                                StatusChip(invoiceStatusText(invoice.status), accent.copy(alpha = 0.16f))
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { invoice ->
        val accent = if (invoice.status == "VOID") AppAccent.Slate else AppAccent.Emerald
        FormSheet(
            title = "发票 ${invoice.invoiceNo ?: ""}",
            subtitle = invoice.partnerName,
            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
            accent = accent,
            onDismiss = { selected = null }
        ) {
            FormSection {
                InfoRow("对方", invoice.partnerName ?: "-")
                InfoRow("金额", "${invoice.currency ?: "CNY"} ${invoice.totalAmount ?: 0}", accent)
                InfoRow("状态", invoiceStatusText(invoice.status), accent)
            }
            Spacer(Modifier.height(AppSpacing.lg))
            Text("附件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(AppSpacing.xs))
            attachmentError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (attachments.isEmpty()) {
                Text(
                    "暂无附件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            attachments.forEach { attachment ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        attachment.name ?: "附件",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = { download(attachment) }) { Text("下载") }
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
            TextButton(
                onClick = { selected = null },
                modifier = Modifier.fillMaxWidth()
            ) { Text("关闭") }
        }
    }
}

private fun invoiceStatusText(status: String?): String = when (status) {
    "NORMAL" -> "正常"
    "VOID" -> "已作废"
    else -> status ?: "-"
}

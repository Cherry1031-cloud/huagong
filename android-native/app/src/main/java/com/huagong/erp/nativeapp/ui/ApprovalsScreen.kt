@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ElevatedCard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import android.content.Intent
import com.huagong.erp.nativeapp.data.Attachment
import java.io.File
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Approval
import kotlinx.coroutines.launch

@Composable
fun ApprovalsScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()

    var status by rememberSaveable { mutableStateOf("PENDING") }
    var items by remember { mutableStateOf<List<Approval>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    var acting by remember { mutableStateOf<Approval?>(null) }
    var detail by remember { mutableStateOf<Approval?>(null) }
    var approveAction by remember { mutableStateOf(true) }
    var comment by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var approvalAttachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    fun openDetail(item: Approval) {
        detail = item
        approvalAttachments = emptyList()
        attachmentError = null
        scope.launch {
            runCatching { approvalAttachments = api.attachments("APPROVAL", item.id) }
                .onFailure { attachmentError = it.message ?: "加载附件失败" }
        }
    }

    fun downloadAttachment(attachment: Attachment) {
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

    LaunchedEffect(status, reload) {
        loading = true
        error = null
        try {
            items = api.approvals(status).records
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = status == "PENDING",
                onClick = { status = "PENDING" },
                label = { Text("待审批") }
            )
            FilterChip(
                selected = status == "",
                onClick = { status = "" },
                label = { Text("全部") }
            )
        }

        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox(if (status == "PENDING") "暂无待审批事项" else "暂无审批记录")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { openDetail(item) }
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    item.title ?: item.bizNo ?: "审批单",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                StatusChip(approvalStatusText(item.status))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                listOfNotNull(
                                    item.bizNo,
                                    item.applicantName,
                                    item.amount?.let { money(it) }
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (item.canApprove && item.status == "PENDING") {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            acting = item
                                            approveAction = true
                                            comment = ""
                                            actionError = null
                                        }
                                    ) { Text("通过") }
                                    OutlinedButton(
                                        onClick = {
                                            acting = item
                                            approveAction = false
                                            comment = ""
                                            actionError = null
                                        }
                                    ) { Text("驳回") }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    val viewed = detail
    if (viewed != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(viewed.title ?: viewed.bizNo ?: "审批详情") },
            text = {
                Column {
                    Text("单号：${viewed.bizNo ?: "-"}")
                    Text("申请人：${viewed.applicantName ?: "-"}")
                    Text("金额：${money(viewed.amount)}")
                    Text("状态：${approvalStatusText(viewed.status)}")
                    val totalSteps = viewed.totalSteps ?: 0
                    if (totalSteps > 0) {
                        Text("进度：${viewed.currentStep ?: 0}/$totalSteps")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("附件", fontWeight = FontWeight.SemiBold)
                    attachmentError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (approvalAttachments.isEmpty()) {
                        Text("暂无附件", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    approvalAttachments.forEach { attachment ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(attachment.name ?: "附件", modifier = Modifier.weight(1f))
                            TextButton(onClick = { downloadAttachment(attachment) }) { Text("下载") }
                        }
                    }
                    if (viewed.tasks.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("审批记录", fontWeight = FontWeight.SemiBold)
                        viewed.tasks.forEach { task ->
                            Text(
                                "第 ${task.stepNo ?: "-"} 步  ${task.approverName ?: task.roleCode ?: "-"}  " +
                                    "${approvalStatusText(task.status)}" +
                                    (task.comment?.takeIf { it.isNotBlank() }?.let { "  $it" } ?: "")
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detail = null }) { Text("关闭") }
            }
        )
    }

    val current = acting
    if (current != null) {
        AlertDialog(
            onDismissRequest = { if (!submitting) acting = null },
            title = { Text(if (approveAction) "通过审批" else "驳回审批") },
            text = {
                Column {
                    Text(current.title ?: current.bizNo ?: "审批单")
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it; actionError = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (approveAction) "审批意见（可选）" else "驳回原因（建议填写）") },
                        minLines = 2,
                        maxLines = 4
                    )
                    if (actionError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(actionError!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        submitting = true
                        actionError = null
                        scope.launch {
                            try {
                                api.decideApproval(current.id, approveAction, comment)
                                acting = null
                                reload++
                            } catch (e: Exception) {
                                actionError = e.message ?: "操作失败"
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) { Text(if (submitting) "提交中…" else if (approveAction) "确认通过" else "确认驳回") }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { acting = null }) { Text("取消") }
            }
        )
    }
}

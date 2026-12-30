@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.huagong.erp.nativeapp.data.Approval
import com.huagong.erp.nativeapp.data.Attachment
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ApprovalsScreen(refreshKey: Int = 0) {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf("TODO") }
    var items by remember { mutableStateOf<List<Approval>>(emptyList()) }
    var total by remember { mutableLongStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    var acting by remember { mutableStateOf<Approval?>(null) }
    var detail by remember { mutableStateOf<Approval?>(null) }
    var withdrawCandidate by remember { mutableStateOf<Approval?>(null) }
    var withdrawing by remember { mutableStateOf(false) }
    var approveAction by remember { mutableStateOf(true) }
    var comment by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var confirmDiscardComment by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var approvalAttachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var attachmentsLoading by remember { mutableStateOf(false) }
    var downloadingFileId by remember { mutableStateOf<String?>(null) }
    var attachmentReload by remember { mutableIntStateOf(0) }
    val context = LocalContext.current

    fun openDetail(item: Approval) {
        detail = item
        approvalAttachments = emptyList()
        attachmentError = null
        attachmentReload++
    }

    LaunchedEffect(detail?.id, attachmentReload) {
        val current = detail ?: return@LaunchedEffect
        attachmentsLoading = true
        attachmentError = null
        try {
            approvalAttachments = api.approvalAttachments(current.id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            attachmentError = e.message ?: "加载附件失败"
        } finally {
            attachmentsLoading = false
        }
    }

    fun downloadAttachment(attachment: Attachment) {
        val fileId = attachment.fileId ?: return
        if (downloadingFileId != null) return
        scope.launch {
            downloadingFileId = fileId
            attachmentError = null
            try {
                val bytes = api.downloadAttachment(fileId)
                val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val safeName = (attachment.name ?: "attachment").replace(Regex("[^A-Za-z0-9._-\\u4e00-\\u9fa5]"), "_")
                val file = File(dir, safeName)
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(
                    context, "${context.packageName}.files", file
                )
                val mime = attachment.contentType ?: "*/*"
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    )
                } catch (viewErr: android.content.ActivityNotFoundException) {
                    // 未安装对应阅读器时提供系统分享兜底
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).apply {
                                type = mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            },
                            "分享附件"
                        )
                    )
                }
            } catch (e: Exception) {
                attachmentError = e.message ?: "附件下载失败，请重试"
            } finally {
                downloadingFileId = null
            }
        }
    }

    suspend fun fetch(targetPage: Int, replace: Boolean) {
        val data = api.approvals(viewType = tab.ifBlank { null }, status = "", page = targetPage)
        if (replace) {
            items = data.records
            page = 1
        } else {
            items = items + data.records
            page = targetPage
        }
        total = data.total
    }

    // Also refresh when an SSE push arrives while the user is already on this screen.
    LaunchedEffect(tab, reload, refreshKey) {
        loading = true
        error = null
        try {
            fetch(1, replace = true)
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---- 筛选项 + 数量 ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedPills(
                options = listOf("TODO" to "待我审批", "MINE" to "我发起的", "" to "全部"),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                "共 $total 条",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = when (tab) {
                        "TODO" -> "暂无待我审批事项"
                        "MINE" -> "暂无我发起的审批"
                        else -> "暂无审批记录"
                    },
                    subtitle = when (tab) {
                        "TODO" -> "需要我审批的单据都已处理完毕"
                        "MINE" -> "你提交的报销、请假、合同审批会出现在这里"
                        else -> "提交或收到的审批会出现在这里"
                    },
                    icon = if (tab == "TODO") Icons.Outlined.CheckCircle else Icons.Outlined.Inbox,
                    accent = if (tab == "TODO") AppAccent.Emerald else AppAccent.Blue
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
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = AppSpacing.screen,
                        end = AppSpacing.screen,
                        top = AppSpacing.xs,
                        bottom = AppSpacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    items(items, key = { it.id }) { item ->
                        val accent = approvalAccent(item.status)
                        Appear {
                            PressableCard(onClick = { openDetail(item) }) {
                                Row(verticalAlignment = Alignment.Top) {
                                    AccentIcon(
                                        Icons.Outlined.Description,
                                        accent,
                                        size = 42.dp,
                                        iconSize = 22.dp
                                    )
                                    Spacer(Modifier.width(AppSpacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.title ?: item.bizNo ?: "审批单",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            listOfNotNull(item.bizNo, item.applicantName)
                                                .joinToString("  ·  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(AppSpacing.sm))
                                    StatusChip(approvalStatusText(item.status), accent.copy(alpha = 0.16f))
                                }
                                if (item.amount != null && item.bizType != "LEAVE_REQUEST" && item.bizType != "ATTENDANCE_APPLY") {
                                    Spacer(Modifier.height(AppSpacing.sm))
                                    Text(
                                        money(item.amount),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                                if (item.canApprove && item.status == "PENDING" && session.can("approval:act")) {
                                    Spacer(Modifier.height(AppSpacing.md))
                                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                        PrimaryButton(
                                            text = "通过",
                                            icon = Icons.Outlined.Done,
                                            onClick = {
                                                acting = item
                                                comment = ""
                                                approveAction = true
                                                comment = ""
                                                actionError = null
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                acting = item
                                                comment = ""
                                                approveAction = false
                                                comment = ""
                                                actionError = null
                                            },
                                            modifier = Modifier.weight(1f).heightIn(min = AppSizes.buttonHeight),
                                            shape = RoundedCornerShape(AppRadius.md),
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                            )
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(AppSpacing.xs))
                                            Text(
                                                "驳回",
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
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

    // ---- 审批详情 ----
    val viewed = detail
    if (viewed != null) {
        val accent = approvalAccent(viewed.status)
        FormSheet(
            title = viewed.title ?: viewed.bizNo ?: "审批详情",
            subtitle = viewed.bizNo,
            icon = Icons.Outlined.Description,
            accent = accent,
            onDismiss = { detail = null }
        ) {
            FormSection {
                InfoRow("申请人", viewed.applicantName ?: "-")
                if (viewed.bizType != "LEAVE_REQUEST" && viewed.bizType != "ATTENDANCE_APPLY") {
                    InfoRow("金额", money(viewed.amount))
                }
                InfoRow("状态", approvalStatusText(viewed.status), accent)
                approvalPayloadEntries(viewed.payload).forEach { (label, value) ->
                    InfoRow(label, value)
                }
                val totalSteps = viewed.totalSteps ?: 0
                if (totalSteps > 0) {
                    InfoRow("进度", "${viewed.currentStep ?: 0} / $totalSteps 步")
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("业务单据附件", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (attachmentsLoading) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
            Spacer(Modifier.height(AppSpacing.xs))
            attachmentError?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { attachmentReload++ }) { Text("重试") }
                }
            }
            if (!attachmentsLoading && approvalAttachments.isEmpty() && attachmentError == null) {
                Text(
                    "暂无关联附件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            approvalAttachments.forEach { attachment ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        attachment.name ?: "附件",
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    TextButton(
                        enabled = downloadingFileId == null,
                        onClick = { downloadAttachment(attachment) }
                    ) {
                        Text(if (downloadingFileId == attachment.fileId) "下载中…" else "打开")
                    }
                }
            }
            if (viewed.tasks.isNotEmpty()) {
                Spacer(Modifier.height(AppSpacing.md))
                Text("审批记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(AppSpacing.sm))
                viewed.tasks.forEachIndexed { index, task ->
                    Row(Modifier.fillMaxWidth()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .padding(top = 4.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(approvalAccent(task.status))
                            )
                            if (index != viewed.tasks.lastIndex) {
                                Box(
                                    Modifier
                                        .padding(vertical = 2.dp)
                                        .width(2.dp)
                                        .height(30.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                        }
                        Spacer(Modifier.width(AppSpacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "第 ${task.stepNo ?: "-"} 步 · ${task.approverName ?: task.roleCode ?: "-"}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                listOfNotNull(
                                    approvalStatusText(task.status),
                                    task.comment?.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(AppSpacing.sm))
                        }
                    }
                }
            }
            if (viewed.canApprove && viewed.status == "PENDING" && session.can("approval:act")) {
                Spacer(Modifier.height(AppSpacing.lg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    OutlinedButton(
                        onClick = {
                            acting = viewed
                            approveAction = false
                            comment = ""
                            actionError = null
                            detail = null
                        },
                        modifier = Modifier.weight(1f).heightIn(min = AppSizes.buttonHeight),
                        shape = RoundedCornerShape(AppRadius.md)
                    ) { Text("驳回", color = MaterialTheme.colorScheme.error) }
                    PrimaryButton(
                        text = "通过",
                        icon = Icons.Outlined.Done,
                        onClick = {
                            acting = viewed
                            approveAction = true
                            comment = ""
                            actionError = null
                            detail = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (viewed.canWithdraw && viewed.status == "PENDING") {
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedButton(
                    onClick = { withdrawCandidate = viewed },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.md)
                ) { Text("撤回申请", color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(AppSpacing.md))
            TextButton(
                onClick = { detail = null },
                modifier = Modifier.fillMaxWidth()
            ) { Text("关闭") }
        }
    }

    // ---- 通过/驳回操作 ----
    val current = acting
    if (current != null) {
        val accent = if (approveAction) AppAccent.Emerald else AppAccent.Rose
        FormSheet(
            title = if (approveAction) "通过审批" else "驳回审批",
            subtitle = current.title ?: current.bizNo ?: "审批单",
            icon = if (approveAction) Icons.Outlined.CheckCircle else Icons.Outlined.Close,
            accent = accent,
            onDismiss = { if (!submitting) { if (comment.isNotBlank()) confirmDiscardComment = true else acting = null } }
        ) {
            AppTextField(
                value = comment,
                onChange = { comment = it; actionError = null },
                modifier = Modifier.fillMaxWidth(),
                label = if (approveAction) "审批意见（选填）" else "驳回原因 *",
                placeholder = if (approveAction) "可补充通过说明" else "请说明驳回原因，便于申请人修改",
                singleLine = false,
                minLines = 3,
                maxLines = 5,
                accent = accent,
                isError = actionError != null,
                supportingText = actionError
            )
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                text = if (approveAction) "确认通过" else "确认驳回",
                loading = submitting,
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
            )
            TextButton(
                onClick = { if (comment.isNotBlank()) confirmDiscardComment = true else acting = null },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs)
            ) { Text("取消") }
        }

        if (confirmDiscardComment) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmDiscardComment = false },
                title = { Text("放弃已输入的审批意见？") },
                text = { Text("你已填写审批意见，关闭后内容不会保留。") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDiscardComment = false
                        comment = ""
                        actionError = null
                        acting = null
                    }) { Text("放弃", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDiscardComment = false }) { Text("继续编辑") }
                }
            )
        }
    }

    // ---- 撤回我发起的审批 ----
    withdrawCandidate?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!withdrawing) withdrawCandidate = null },
            title = { Text("撤回审批申请") },
            text = { Text("确定撤回「${target.title ?: target.bizNo ?: "该申请"}」吗？撤回后相关单据退回草稿/待修改状态。") },
            confirmButton = {
                TextButton(
                    enabled = !withdrawing,
                    onClick = {
                        scope.launch {
                            withdrawing = true
                            try {
                                api.withdrawApprovalInstance(target.id)
                                withdrawCandidate = null
                                detail = null
                                reload++
                                android.widget.Toast.makeText(
                                    context, "已撤回申请", android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(
                                    context, e.message ?: "撤回失败", android.widget.Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                withdrawing = false
                            }
                        }
                    }
                ) { Text(if (withdrawing) "撤回中…" else "确认撤回", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !withdrawing, onClick = { withdrawCandidate = null }) { Text("取消") }
            }
        )
    }
}

private fun approvalPayloadEntries(raw: String?): List<Pair<String, String>> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val obj = org.json.JSONObject(raw)
        val result = mutableListOf<Pair<String, String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key)
            if (value != null && value != org.json.JSONObject.NULL) {
                result.add(key to value.toString())
            }
        }
        result
    }.getOrDefault(emptyList())
}

private fun approvalAccent(status: String?): Color = when (status) {
    "PENDING" -> AppAccent.Amber
    "APPROVED" -> AppAccent.Emerald
    "REJECTED" -> AppAccent.Rose
    else -> AppAccent.Slate
}

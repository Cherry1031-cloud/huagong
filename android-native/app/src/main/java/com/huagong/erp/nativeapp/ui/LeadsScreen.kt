@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Lead
import com.huagong.erp.nativeapp.data.LeadBody
import com.huagong.erp.nativeapp.data.LeadFollow
import kotlinx.coroutines.launch

@Composable
fun LeadsScreen() {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    var leads by remember { mutableStateOf<List<Lead>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var keyword by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var messageError by remember { mutableStateOf(false) }

    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var remark by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    var followLead by remember { mutableStateOf<Lead?>(null) }
    var followRows by remember { mutableStateOf<List<LeadFollow>>(emptyList()) }
    var followLoading by remember { mutableStateOf(false) }
    var followContent by remember { mutableStateOf("") }
    var followError by remember { mutableStateOf<String?>(null) }
    var followSaving by remember { mutableStateOf(false) }

    LaunchedEffect(reload, keyword) {
        loading = true
        error = null
        try {
            leads = api.leads(keyword = keyword.trim().ifBlank { null }).records
        } catch (e: Exception) {
            error = e.message ?: "加载线索失败"
        } finally {
            loading = false
        }
    }

    if (loading && leads.isEmpty()) {
        LoadingBox()
        return
    }
    if (error != null && leads.isEmpty()) {
        ErrorBox(error!!) { reload++ }
        return
    }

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
        item {
            Appear {
                GradientHero(colors = AppGradients.violet) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "线索管理",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTag("共 ${leads.size} 条")
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "记录潜在客户，及时跟进并转为正式客户",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
            }
        }

        item {
            Appear(delayMillis = 40) {
                AppSearchField(
                    value = keyword,
                    onChange = { keyword = it },
                    onSearch = { reload++ },
                    placeholder = "搜索线索名称 / 联系人 / 电话"
                )
            }
        }

        message?.let { text ->
            item {
                NoticeCard(
                    text = text,
                    icon = if (messageError) Icons.Outlined.Warning else Icons.Outlined.CheckCircle,
                    accent = if (messageError) AppAccent.Rose else AppAccent.Emerald
                )
            }
        }

        if (session.can("crm:lead:create")) {
            item {
                Appear(delayMillis = 60) {
                    PrimaryButton(
                        text = "新增线索",
                        icon = Icons.Outlined.Add,
                        onClick = {
                            name = ""
                            contact = ""
                            phone = ""
                            remark = ""
                            formError = null
                            showCreate = true
                        }
                    )
                }
            }
        }

        if (leads.isEmpty()) {
            item {
                RichEmptyState(
                    title = "暂无线索",
                    subtitle = "点击“新增线索”录入潜在客户",
                    icon = Icons.Outlined.Person,
                    accent = AppAccent.Indigo
                )
            }
        } else {
            items(leads, key = { it.id }) { lead ->
                Appear {
                    PressableCard(contentPadding = PaddingValues(AppSpacing.md)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentIcon(Icons.Outlined.Person, AppAccent.forKey(lead.name ?: lead.id))
                            Spacer(Modifier.width(AppSpacing.md))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        lead.name ?: "-",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusChip(
                                        leadStatusText(lead.status),
                                        leadStatusAccent(lead.status).copy(alpha = 0.16f)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                val detail = listOfNotNull(
                                    lead.contact?.takeIf { it.isNotBlank() },
                                    lead.phone?.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                if (detail.isNotBlank()) {
                                    Text(
                                        detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val meta = listOfNotNull(
                                    lead.ownerName?.takeIf { it.isNotBlank() }?.let { "负责人 $it" },
                                    lead.nextFollowTime?.takeIf { it.isNotBlank() }?.let { "下次跟进 ${it.replace("T", " ").take(16)}" }
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!lead.remark.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        lead.remark!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(AppSpacing.sm))
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(
                                onClick = {
                                    followLead = lead
                                    followContent = ""
                                    followError = null
                                    followRows = emptyList()
                                    followLoading = true
                                    scope.launch {
                                        runCatchingUi { api.leadFollowUps(lead.id) }
                                            .onSuccess { followRows = it }
                                        followLoading = false
                                    }
                                }
                            ) {
                                Text("跟进记录")
                            }
                            if (lead.status != "CONVERTED" && session.can("crm:lead:convert")) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                api.convertLead(lead.id)
                                                message = "已转为正式客户"
                                                messageError = false
                                                reload++
                                            } catch (e: Exception) {
                                                message = e.message ?: "转客户失败"
                                                messageError = true
                                            }
                                        }
                                    }
                                ) {
                                    Text("转为客户")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    followLead?.let { lead ->
        FormSheet(
            title = "跟进：${lead.name ?: "-"}",
            subtitle = listOfNotNull(
                lead.contact?.takeIf { it.isNotBlank() },
                lead.phone?.takeIf { it.isNotBlank() },
                lead.ownerName?.takeIf { it.isNotBlank() }?.let { "负责人 $it" }
            ).joinToString(" · "),
            icon = Icons.Outlined.Person,
            accent = AppAccent.Violet,
            onDismiss = { if (!followSaving) followLead = null }
        ) {
            FormSection {
                if (followLoading) {
                    Text("加载中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (followRows.isEmpty()) {
                    Text("暂无跟进记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    followRows.forEach { item ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(item.content ?: "-", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                buildString {
                                    append(item.ownerName ?: "-")
                                    item.createdAt?.let { append(" · ${it.replace("T", " ").take(16)}") }
                                    item.nextFollowTime?.let { append(" · 下次 ${it.replace("T", " ").take(16)}") }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
            AppTextField(
                value = followContent,
                onChange = { followContent = it; followError = null },
                label = "跟进内容 *",
                placeholder = "记录沟通情况、客户需求与下一步计划",
                singleLine = false,
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            if (followError != null) {
                Spacer(Modifier.height(AppSpacing.sm))
                Text(followError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
            Spacer(Modifier.height(AppSpacing.md))
            PrimaryButton(
                text = if (followSaving) "保存中…" else "记录跟进",
                loading = followSaving,
                enabled = !followSaving && session.can("crm:lead:update"),
                onClick = {
                    if (followContent.isBlank()) {
                        followError = "请填写跟进内容"
                        return@PrimaryButton
                    }
                    followSaving = true
                    followError = null
                    scope.launch {
                        try {
                            api.addLeadFollowUp(lead.id, followContent.trim())
                            followContent = ""
                            followRows = api.leadFollowUps(lead.id)
                            message = "跟进已记录"
                            messageError = false
                            reload++
                        } catch (e: Exception) {
                            followError = e.message ?: "保存失败"
                        } finally {
                            followSaving = false
                        }
                    }
                }
            )
            TextButton(
                onClick = { followLead = null },
                enabled = !followSaving,
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs)
            ) { Text("关闭") }
        }
    }

    if (showCreate) {
        FormSheet(
            title = "新增线索",
            subtitle = "录入潜在客户信息",
            icon = Icons.Outlined.Person,
            accent = AppAccent.Indigo,
            onDismiss = { if (!saving) showCreate = false }
        ) {
            FormSection {
                AppTextField(
                    value = name,
                    onChange = { name = it; formError = null },
                    label = "线索名称 *",
                    placeholder = "客户姓名或公司名称",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(AppSpacing.sm))
                AppTextField(
                    value = contact,
                    onChange = { contact = it },
                    label = "联系人",
                    placeholder = "联系人姓名（选填）",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(AppSpacing.sm))
                AppTextField(
                    value = phone,
                    onChange = { phone = it },
                    label = "联系电话",
                    placeholder = "手机号或座机号（选填）",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(AppSpacing.sm))
                AppTextField(
                    value = remark,
                    onChange = { remark = it },
                    label = "备注",
                    placeholder = "线索来源、需求说明（选填）",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                if (formError != null) {
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text(formError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                text = if (saving) "保存中…" else "保存线索",
                loading = saving,
                enabled = !saving,
                onClick = {
                    if (name.isBlank()) {
                        formError = "请输入线索名称"
                        return@PrimaryButton
                    }
                    saving = true
                    formError = null
                    scope.launch {
                        try {
                            api.createLead(
                                LeadBody(
                                    name = name.trim(),
                                    contact = contact.trim().ifBlank { null },
                                    phone = phone.trim().ifBlank { null },
                                    remark = remark.trim().ifBlank { null }
                                )
                            )
                            showCreate = false
                            message = "线索已保存"
                            messageError = false
                            reload++
                        } catch (e: Exception) {
                            formError = e.message ?: "保存失败"
                        } finally {
                            saving = false
                        }
                    }
                }
            )
            TextButton(
                onClick = { showCreate = false },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs)
            ) {
                Text("取消")
            }
        }
    }
}

private fun leadStatusText(status: String?): String = when (status) {
    "NEW" -> "新线索"
    "FOLLOWING" -> "跟进中"
    "QUALIFIED" -> "已确认"
    "CONVERTED" -> "已转客户"
    "INVALID" -> "无效"
    else -> status ?: "-"
}

private fun leadStatusAccent(status: String?): Color = when (status) {
    "CONVERTED" -> AppAccent.Emerald
    "QUALIFIED" -> AppAccent.Blue
    "FOLLOWING" -> AppAccent.Amber
    "INVALID" -> AppAccent.Slate
    else -> AppAccent.Indigo
}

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Customer
import com.huagong.erp.nativeapp.data.FollowUp
import kotlinx.coroutines.launch

private val followUpTypes = listOf(
    "PHONE" to "电话",
    "VISIT" to "拜访",
    "WECHAT" to "微信",
    "EMAIL" to "邮件",
    "OTHER" to "其他"
)

@Composable
fun FollowUpsScreen() {
    val api = AppGraph.api
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("TODAY") }
    var items by remember { mutableStateOf<List<FollowUp>>(emptyList()) }
    var customers by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var showCreate by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var customerId by remember { mutableStateOf<String?>(null) }
    var type by remember { mutableStateOf("VISIT") }
    var content by remember { mutableStateOf("") }

    LaunchedEffect(reload, tab) {
        loading = true
        error = null
        try {
            items = api.followUpReminders(tab).records
        } catch (e: Exception) {
            error = e.message ?: "加载跟进失败"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(showCreate) {
        if (showCreate && customers.isEmpty()) {
            customers = runCatching { api.customers().records }.getOrDefault(emptyList())
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = tab == "TODAY", onClick = { tab = "TODAY" }, label = { Text("今日") })
            FilterChip(selected = tab == "OVERDUE", onClick = { tab = "OVERDUE" }, label = { Text("已逾期") })
            Spacer(Modifier.weight(1f))
            Button(onClick = { saveError = null; showCreate = true }) { Text("记跟进") }
        }

        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> EmptyBox(if (tab == "TODAY") "今天没有待跟进" else "没有逾期跟进")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                items(items, key = { it.id }) { item ->
                    AppCard() {
                        Column(Modifier.padding(AppSpacing.lg)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.customerName ?: "-",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                StatusChip(followUpTypeLabel(item.type))
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(item.content, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(
                                listOfNotNull(
                                    item.ownerName,
                                    item.nextTime?.replace("T", " ")?.take(16)
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(AppSpacing.lg)) }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { if (!saving) showCreate = false },
            title = { Text("记录跟进") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Text("客户", style = MaterialTheme.typography.labelLarge)
                    if (customers.isEmpty()) {
                        Text("暂无客户", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(Modifier.height(AppSizes.listPickerHeight).verticalScroll(rememberScrollState())) {
                            customers.forEach { customer ->
                                FilterChip(
                                    selected = customerId == customer.id,
                                    onClick = { customerId = customer.id },
                                    label = { Text(customer.name ?: customer.id) },
                                    modifier = Modifier.padding(vertical = AppSpacing.xs)
                                )
                            }
                        }
                    }
                    Text("方式", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        followUpTypes.forEach { (value, label) ->
                            FilterChip(
                                selected = type == value,
                                onClick = { type = value },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("跟进内容") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    saveError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving && customerId != null && content.isNotBlank(),
                    onClick = {
                        val selected = customerId ?: return@TextButton
                        saving = true
                        saveError = null
                        scope.launch {
                            try {
                                api.createFollowUp(selected, type, content.trim())
                                content = ""
                                customerId = null
                                showCreate = false
                                reload++
                            } catch (e: Exception) {
                                saveError = e.message ?: "保存失败"
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text(if (saving) "保存中…" else "保存") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showCreate = false }) { Text("取消") }
            }
        )
    }
}

private fun followUpTypeLabel(type: String?): String =
    followUpTypes.firstOrNull { it.first == type }?.second ?: "跟进"

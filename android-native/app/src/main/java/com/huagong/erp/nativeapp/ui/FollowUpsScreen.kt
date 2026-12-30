package com.huagong.erp.nativeapp.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var pickerOpen by remember { mutableStateOf(false) }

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
            customers = runCatchingUi { api.customers().records }.getOrDefault(emptyList())
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedPills(
                options = listOf("TODAY" to "今日待跟进", "OVERDUE" to "已逾期"),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(AppGradients.primary))
                    .clickable {
                        saveError = null
                        showCreate = true
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text("记跟进", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        when {
            loading && items.isEmpty() -> SkeletonListBox()
            error != null && items.isEmpty() -> ErrorBox(error!!) { reload++ }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RichEmptyState(
                    title = if (tab == "TODAY") "今天没有待跟进" else "没有逾期跟进",
                    subtitle = if (tab == "TODAY") "记录一次客户跟进，保持联系节奏" else "所有跟进都在计划内",
                    icon = Icons.Outlined.Person,
                    accent = if (tab == "TODAY") AppAccent.Blue else AppAccent.Emerald
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppSpacing.screen,
                    end = AppSpacing.screen,
                    top = AppSpacing.xs,
                    bottom = AppSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                items(items, key = { it.id }) { item ->
                    val accent = AppAccent.forKey(item.type ?: "FOLLOW")
                    Appear {
                        PressableCard(contentPadding = PaddingValues(AppSpacing.md)) {
                            Row(verticalAlignment = Alignment.Top) {
                                AccentIcon(Icons.Outlined.Person, accent)
                                Spacer(Modifier.width(AppSpacing.md))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            item.customerName ?: "-",
                                            modifier = Modifier.weight(1f),
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        StatusChip(followUpTypeLabel(item.type), accent.copy(alpha = 0.16f))
                                    }
                                    Spacer(Modifier.height(4.dp))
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
                    }
                }
            }
        }
    }

    if (showCreate) {
        FormSheet(
            title = "记录跟进",
            subtitle = "记录本次沟通内容与下次跟进计划",
            icon = Icons.Outlined.Person,
            accent = AppAccent.Indigo,
            onDismiss = { if (!saving) showCreate = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                FormPickerRow(
                    label = "客户 *",
                    value = customers.firstOrNull { it.id == customerId }?.name,
                    placeholder = "请选择客户",
                    accent = AppAccent.Indigo
                ) { pickerOpen = true }
                AppFieldLabel("跟进方式")
                AppChoiceChips(
                    options = followUpTypes.map { it.first to it.second },
                    selected = type,
                    onSelect = { type = it },
                    accent = AppAccent.Indigo
                )
                AppTextField(
                    value = content,
                    onChange = { content = it; saveError = null },
                    label = "跟进内容 *",
                    placeholder = "记录本次沟通要点、客户反馈与下一步计划",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 5,
                    accent = AppAccent.Indigo,
                    isError = saveError != null,
                    supportingText = saveError,
                    modifier = Modifier.fillMaxWidth()
                )
                PrimaryButton(
                    text = if (saving) "保存中…" else "保存跟进",
                    loading = saving,
                    enabled = !saving && customerId != null && content.isNotBlank(),
                    onClick = {
                        val selected = customerId ?: return@PrimaryButton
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
                )
            }
        }
    }

    if (pickerOpen) {
        OptionPicker(
            title = "选择客户",
            options = customers.map { customer ->
                (customer.name ?: customer.id) to { customerId = customer.id }
            },
            onDismiss = { pickerOpen = false }
        )
    }
}

private fun followUpTypeLabel(type: String?): String =
    followUpTypes.firstOrNull { it.first == type }?.second ?: "跟进"

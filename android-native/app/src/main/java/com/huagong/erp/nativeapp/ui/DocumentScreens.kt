package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.IdName
import com.huagong.erp.nativeapp.data.Product
import kotlinx.coroutines.launch

/** Minimal mobile draft entry for purchase orders, stock-outs and expenses. */
@Composable
fun DocumentDraftScreen() {
    val api = AppGraph.api
    val session = AppGraph.session
    val scope = rememberCoroutineScope()
    val canPo = session.can("pur:order:create")
    val canSo = session.can("inv:stockout:create")
    val canExpense = session.can("fin:expense:create")
    var suppliers by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var warehouses by remember { mutableStateOf<List<IdName>>(emptyList()) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageError by remember { mutableStateOf(false) }

    var poSupplier by remember { mutableStateOf<IdName?>(null) }
    var poProduct by remember { mutableStateOf<Product?>(null) }
    var poQuantity by remember { mutableStateOf("1") }
    var poPrice by remember { mutableStateOf("") }

    var soWarehouse by remember { mutableStateOf<IdName?>(null) }
    var soProduct by remember { mutableStateOf<Product?>(null) }
    var soQuantity by remember { mutableStateOf("1") }

    var expenseTitle by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var expenseRemark by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (canPo) runCatching { suppliers = api.suppliers() }
        if (canSo) runCatching { warehouses = api.warehouses() }
        if (canPo || canSo) runCatching { products = api.products().records }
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
                GradientHero(colors = AppGradients.teal) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "单据草稿",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTag("移动端草稿")
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "移动端创建草稿，确认与审批请在网页端完成。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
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

        if (!canPo && !canSo && !canExpense) {
            item {
                NoticeCard("当前账号没有单据草稿权限", Icons.Outlined.Warning, AppAccent.Slate)
            }
        }

        if (canPo) item {
            Appear(delayMillis = 60) {
                SelectCard(
                    title = "采购订单草稿",
                    icon = Icons.Outlined.Description,
                    accent = AppAccent.Blue
                ) {
                    EntitySelect(
                        label = "供应商",
                        options = suppliers.map { it.id to (it.name ?: it.code ?: "-") },
                        selectedId = poSupplier?.id
                    ) { id -> poSupplier = suppliers.firstOrNull { it.id == id } }
                    EntitySelect(
                        label = "产品",
                        options = products.map { it.id to (it.name ?: it.code ?: "-") },
                        selectedId = poProduct?.id
                    ) { id -> poProduct = products.firstOrNull { it.id == id } }
                    AppTextField(
                        value = poQuantity,
                        onChange = { poQuantity = it },
                        label = "数量",
                        placeholder = "请输入采购数量",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    AppTextField(
                        value = poPrice,
                        onChange = { poPrice = it },
                        label = "单价（可选）",
                        placeholder = "请输入采购单价",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    PrimaryButton(
                        text = "保存采购草稿",
                        enabled = poSupplier != null && poProduct != null,
                        onClick = {
                            val supplier = poSupplier ?: return@PrimaryButton
                            val product = poProduct ?: return@PrimaryButton
                            scope.launch {
                                runCatching {
                                    api.createPurchaseDraft(supplier.id, product.id, poQuantity, poPrice)
                                }.onSuccess {
                                    message = "采购订单草稿已创建：$it"
                                    messageError = false
                                }.onFailure {
                                    message = it.message ?: "保存失败"
                                    messageError = true
                                }
                            }
                        }
                    )
                }
            }
        }

        if (canSo) item {
            Appear(delayMillis = 110) {
                SelectCard(
                    title = "销售出库草稿",
                    icon = Icons.Outlined.Inventory2,
                    accent = AppAccent.Teal
                ) {
                    EntitySelect(
                        label = "仓库",
                        options = warehouses.map { it.id to (it.name ?: it.code ?: "-") },
                        selectedId = soWarehouse?.id
                    ) { id -> soWarehouse = warehouses.firstOrNull { it.id == id } }
                    EntitySelect(
                        label = "产品",
                        options = products.map { it.id to (it.name ?: it.code ?: "-") },
                        selectedId = soProduct?.id
                    ) { id -> soProduct = products.firstOrNull { it.id == id } }
                    AppTextField(
                        value = soQuantity,
                        onChange = { soQuantity = it },
                        label = "数量",
                        placeholder = "请输入出库数量",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    PrimaryButton(
                        text = "保存出库草稿",
                        enabled = soWarehouse != null && soProduct != null,
                        onClick = {
                            val warehouse = soWarehouse ?: return@PrimaryButton
                            val product = soProduct ?: return@PrimaryButton
                            scope.launch {
                                runCatching { api.createStockOutDraft(warehouse.id, product.id, soQuantity) }
                                    .onSuccess {
                                        message = "销售出库草稿已创建：$it"
                                        messageError = false
                                    }.onFailure {
                                        message = it.message ?: "保存失败"
                                        messageError = true
                                    }
                            }
                        }
                    )
                }
            }
        }

        if (canExpense) item {
            Appear(delayMillis = 160) {
                SelectCard(
                    title = "费用报销草稿",
                    icon = Icons.Outlined.Payments,
                    accent = AppAccent.Amber
                ) {
                    AppTextField(
                        value = expenseTitle,
                        onChange = { expenseTitle = it },
                        label = "报销事由",
                        placeholder = "例如：差旅费、办公用品",
                        modifier = Modifier.fillMaxWidth()
                    )
                    AppTextField(
                        value = expenseAmount,
                        onChange = { expenseAmount = it },
                        label = "金额 *",
                        placeholder = "请输入报销金额（元）",
                        leadingIcon = Icons.Outlined.Payments,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        accent = AppAccent.Amber,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AppTextField(
                        value = expenseRemark,
                        onChange = { expenseRemark = it },
                        label = "备注",
                        placeholder = "补充说明（选填）",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    PrimaryButton(
                        text = "保存报销草稿",
                        enabled = expenseTitle.isNotBlank() && expenseAmount.isNotBlank(),
                        onClick = {
                            scope.launch {
                                runCatching { api.createExpenseDraft(expenseTitle, expenseAmount, expenseRemark) }
                                    .onSuccess {
                                        message = "报销草稿已创建：$it"
                                        messageError = false
                                    }.onFailure {
                                        message = it.message ?: "保存失败"
                                        messageError = true
                                    }
                            }
                        }
                    )
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.lg)) }
    }
}

@Composable
private fun SelectCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    AppCard {
        Column(
            Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentIcon(icon, accent, size = 38.dp, iconSize = 20.dp, shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.width(AppSpacing.sm))
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun EntitySelect(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == selectedId }?.second
    Box {
        AppSelectField(
            label = label,
            value = selected,
            onClick = { open = true },
            placeholder = "请选择$label",
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.take(100).forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        open = false
                        onSelect(id)
                    }
                )
            }
        }
    }
}

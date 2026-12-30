package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Company
import com.huagong.erp.nativeapp.data.ContractBody
import com.huagong.erp.nativeapp.data.ContractItemBody
import com.huagong.erp.nativeapp.data.Customer
import com.huagong.erp.nativeapp.data.Product
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun PerformanceReportScreen(onDone: () -> Unit) {
    val api = AppGraph.api
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var customers by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var products by remember { mutableStateOf<List<Product>>(emptyList()) }
    var companies by remember { mutableStateOf<List<Company>>(emptyList()) }
    var customer by remember { mutableStateOf<Customer?>(null) }
    var product by remember { mutableStateOf<Product?>(null) }
    var company by remember { mutableStateOf<Company?>(null) }
    var quantity by remember { mutableStateOf("1") }
    var unitPrice by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        customers = runCatchingUi { api.customers().records }.getOrDefault(emptyList())
        products = runCatchingUi { api.products().records }.getOrDefault(emptyList())
        companies = runCatchingUi { api.companies() }.getOrDefault(emptyList())
        company = companies.firstOrNull { it.isDefault } ?: companies.firstOrNull()
    }

    val estimatedTotal = (quantity.toDoubleOrNull() ?: 0.0) * (unitPrice.toDoubleOrNull() ?: 0.0)

    fun submitReport(submitNow: Boolean) {
        val quantityValue = quantity.toDoubleOrNull()
        val priceValue = unitPrice.toDoubleOrNull()
        if (quantityValue == null || quantityValue <= 0 || priceValue == null) {
            error = "请填写正确的数量和单价"
            return
        }
        val selectedCustomer = customer ?: return
        val selectedProduct = product ?: return
        val selectedCompany = company ?: return
        saving = true
        error = null
        scope.launch {
            try {
                val today = LocalDate.now().format(DateTimeFormatter.ISO_DATE)
                val contractId = api.createContract(
                    ContractBody(
                        customerId = selectedCustomer.id,
                        title = "手机上报-${selectedCustomer.name ?: "客户"}-$today",
                        companyId = selectedCompany.id,
                        items = listOf(
                            ContractItemBody(
                                productId = selectedProduct.id,
                                productName = selectedProduct.name ?: "产品",
                                unit = selectedProduct.unit,
                                quantity = quantityValue,
                                unitPrice = priceValue
                            )
                        )
                    )
                )
                val canSubmitFlow = AppGraph.session.can("sal:contract:status")
                if (submitNow && canSubmitFlow) {
                    api.submitContract(contractId)
                    onDone()
                } else {
                    android.widget.Toast.makeText(
                        context, "已保存合同草稿（提交审批需审批权限，请联系主管提交）", android.widget.Toast.LENGTH_LONG
                    ).show()
                    onDone()
                }
            } catch (e: Exception) {
                error = e.message ?: "提交失败"
            } finally {
                saving = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Appear {
            GradientHero(colors = AppGradients.primary) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "业绩上报",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        GlassTag("快速提单")
                    }
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        "提交审批后进入老板待办，通过后自动生效；也可先存草稿，稍后在合同详情中提交审批。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.86f)
                    )
                    Spacer(Modifier.height(AppSpacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        GlassTag(customer?.name ?: "未选择客户")
                        GlassTag(product?.name ?: "未选择产品")
                    }
                }
            }
        }

        Appear(delayMillis = 60) {
            AppCard {
                Column(
                    Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Text(
                        "单据信息",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SelectRow("客户 *", customer?.name, placeholder = "请选择客户") { picker = "customer" }
                    SelectRow(
                        "产品 *",
                        product?.name,
                        placeholder = "请选择产品",
                        accent = AppAccent.Teal
                    ) { picker = "product" }
                    SelectRow("归属公司", company?.name, placeholder = "请选择归属公司") { picker = "company" }
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        AppTextField(
                            value = quantity,
                            onChange = { quantity = it; error = null },
                            label = "数量",
                            placeholder = "1",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        AppTextField(
                            value = unitPrice,
                            onChange = { unitPrice = it; error = null },
                            label = "单价",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppAccent.Blue.copy(alpha = 0.10f))
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "预计合同金额",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                money(estimatedTotal),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = AppAccent.Blue
                            )
                        }
                        Text(
                            "数量 × 单价",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }

                    PrimaryButton(
                        text = if (saving) "提交中…" else "提交老板审批",
                        icon = Icons.AutoMirrored.Outlined.Send,
                        loading = saving,
                        enabled = !saving && customer != null && product != null && company != null,
                        onClick = { submitReport(true) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    androidx.compose.material3.OutlinedButton(
                        onClick = { submitReport(false) },
                        enabled = !saving && customer != null && product != null && company != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("仅保存草稿")
                    }
                }
            }
        }
        Spacer(Modifier.height(AppSpacing.xl))
    }

    if (picker != null) {
        val title = when (picker) {
            "customer" -> "选择客户"
            "product" -> "选择产品"
            else -> "选择公司"
        }
        val options: List<Pair<String, () -> Unit>> = when (picker) {
            "customer" -> customers.map { item ->
                (item.name ?: item.id) to {
                    customer = item
                    picker = null
                }
            }
            "product" -> products.map { item ->
                (item.name ?: item.id) to {
                    product = item
                    unitPrice = item.salePrice?.toString() ?: ""
                    picker = null
                }
            }
            else -> companies.map { item ->
                (item.name ?: item.code ?: item.id) to {
                    company = item
                    picker = null
                }
            }
        }
        OptionPicker(title = title, options = options, onDismiss = { picker = null })
    }
}

@Composable
private fun SelectRow(
    label: String,
    value: String?,
    placeholder: String = "请选择",
    accent: Color = AppAccent.Blue,
    onClick: () -> Unit
) {
    AppSelectField(
        label = label,
        value = value,
        onClick = onClick,
        placeholder = placeholder,
        accent = accent
    )
}

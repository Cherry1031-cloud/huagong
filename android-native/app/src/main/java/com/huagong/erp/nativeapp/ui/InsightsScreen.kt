@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.huagong.erp.nativeapp.data.DashboardInsights
import java.util.Locale

@Composable
fun InsightsScreen() {
    val api = AppGraph.api
    val session = AppGraph.session
    var data by remember { mutableStateOf<DashboardInsights?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            data = api.dashboardInsights()
        } catch (e: Exception) {
            error = e.message ?: "加载经营分析失败"
        } finally {
            loading = false
        }
    }

    if (loading && data == null) {
        LoadingBox()
        return
    }
    if (error != null && data == null) {
        ErrorBox(error!!) { reload++ }
        return
    }

    val insight = data ?: DashboardInsights()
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
        // ---- 经营头图 ----
        item {
            Appear {
                GradientHero {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "本月销售",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.weight(1f)
                            )
                            GlassTag("实时经营数据")
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            money(insight.monthSalesAmount),
                            color = Color.White,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(AppSpacing.lg))
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            HeroMetric(
                                label = "本月毛利",
                                value = money(insight.monthGrossProfit),
                                modifier = Modifier.weight(1f)
                            )
                            if (session.can("fin:commission:query")) {
                                HeroMetric(
                                    label = "本月提成",
                                    value = money(insight.monthCommissionAmount),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (session.can("pur:order:query") || session.can("inv:stock:query")) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    if (session.can("pur:order:query")) {
                        Appear(delayMillis = 60, modifier = Modifier.weight(1f)) {
                            StatTile(
                                value = money(insight.monthPurchaseAmount),
                                label = "本月采购",
                                icon = Icons.Outlined.Analytics,
                                accent = AppAccent.Teal
                            )
                        }
                    }
                    if (session.can("inv:stock:query")) {
                        Appear(delayMillis = 100, modifier = Modifier.weight(1f)) {
                            StatTile(
                                value = money(insight.inventoryValue),
                                label = "库存金额",
                                icon = Icons.Outlined.Inventory2,
                                accent = AppAccent.Violet
                            )
                        }
                    }
                }
            }
        }

        // ---- 应收账龄 ----
        if (insight.receivableAging.isNotEmpty()) {
            item { SectionHeader("应收账龄", "按逾期时间拆分的应收余额") }
            item {
                Appear {
                    AppCard {
                        Column(Modifier.padding(AppSpacing.lg)) {
                            val maxAmount = insight.receivableAging.maxOfOrNull { it.amount ?: 0.0 } ?: 0.0
                            insight.receivableAging.forEachIndexed { index, bucket ->
                                val color = when (index) {
                                    0 -> AppAccent.Blue
                                    1 -> AppAccent.Teal
                                    2 -> AppAccent.Amber
                                    else -> AppAccent.Rose
                                }
                                if (index > 0) Spacer(Modifier.height(AppSpacing.md))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        bucket.label ?: "-",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        money(bucket.amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = color
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                val fraction = if (maxAmount > 0) {
                                    ((bucket.amount ?: 0.0) / maxAmount).toFloat()
                                } else 0f
                                ThinProgress(progress = fraction, color = color)
                            }
                        }
                    }
                }
            }
        }

        // ---- 低库存预警 ----
        if (session.can("inv:stock:query") && insight.lowStock.isNotEmpty()) {
            item { SectionHeader("低库存预警", "库存低于安全库存的商品") }
            items(insight.lowStock, key = { it.id ?: "${it.code}-${it.name}" }) { item ->
                PressableCard(contentPadding = PaddingValues(AppSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AccentIcon(Icons.Outlined.Warning, AppAccent.Rose)
                        Spacer(Modifier.width(AppSpacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.name ?: item.code ?: "-",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "当前 ${item.quantity ?: 0.0}  ·  安全库存 ${item.safetyStock ?: 0.0}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusChip("需补货", AppAccent.Rose.copy(alpha = 0.16f))
                    }
                }
            }
        }

        // ---- 销售趋势 ----
        if (insight.salesTrend.isNotEmpty()) {
            item { SectionHeader("销售趋势", "近期各月销售额") }
            item {
                val points = insight.salesTrend.takeLast(8)
                val maxAmount = points.maxOfOrNull { it.amount ?: 0.0 } ?: 0.0
                Appear {
                    AppCard {
                        Column(Modifier.padding(AppSpacing.lg)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(140.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                points.forEachIndexed { index, point ->
                                    val amount = point.amount ?: 0.0
                                    val fraction = if (maxAmount > 0) {
                                        (amount / maxAmount).toFloat().coerceIn(0.06f, 1f)
                                    } else 0.06f
                                    val color = if (index == points.lastIndex) {
                                        AppAccent.Blue
                                    } else {
                                        AppAccent.Blue.copy(alpha = 0.45f)
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        Text(
                                            compactMoney(amount),
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight(fraction)
                                                .width(18.dp)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(color, color.copy(alpha = 0.55f))
                                                    )
                                                )
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            point.month?.takeLast(5) ?: "-",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- 采购趋势（如有） ----
        if (session.can("pur:order:query") && insight.purchaseTrend.isNotEmpty()) {
            item { SectionHeader("采购趋势", "近期各月采购额") }
            items(insight.purchaseTrend.takeLast(6), key = { it.month ?: it.toString() }) { point ->
                AppCard {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(point.month ?: "-", modifier = Modifier.weight(1f))
                        Text(money(point.amount), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
    ) {
        Text(label, color = Color.White.copy(alpha = 0.82f), fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
    }
}

private fun compactMoney(value: Double): String = when {
    value >= 100_000_000 -> String.format(Locale.US, "¥%.1f亿", value / 100_000_000)
    value >= 10_000 -> String.format(Locale.US, "¥%.1f万", value / 10_000)
    else -> "¥" + String.format(Locale.US, "%.0f", value)
}

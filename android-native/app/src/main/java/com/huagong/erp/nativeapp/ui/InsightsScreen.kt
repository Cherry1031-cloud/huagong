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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.DashboardInsights

@Composable
fun InsightsScreen() {
    val api = AppGraph.api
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
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigNumber(money(insight.monthSalesAmount), "本月销售", Modifier.weight(1f))
                BigNumber(money(insight.monthPurchaseAmount), "本月采购", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigNumber(money(insight.monthGrossProfit), "本月毛利", Modifier.weight(1f))
                BigNumber(money(insight.monthCommissionAmount), "本月提成", Modifier.weight(1f))
            }
        }
        item {
            BigNumber(money(insight.inventoryValue), "库存金额", Modifier.fillMaxWidth())
        }

        if (insight.receivableAging.isNotEmpty()) {
            item { SectionTitle("应收账龄") }
            items(insight.receivableAging, key = { it.label ?: it.toString() }) { bucket ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp)) {
                        Text(bucket.label ?: "-", modifier = Modifier.weight(1f))
                        Text(money(bucket.amount), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (insight.lowStock.isNotEmpty()) {
            item { SectionTitle("低库存预警") }
            items(insight.lowStock, key = { it.id ?: "${it.code}-${it.name}" }) { item ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            item.name ?: item.code ?: "-",
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "当前 ${item.quantity ?: 0.0}  ·  安全库存 ${item.safetyStock ?: 0.0}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        if (insight.salesTrend.isNotEmpty()) {
            item { SectionTitle("销售趋势") }
            items(insight.salesTrend, key = { it.month ?: it.toString() }) { point ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                    Text(point.month ?: "-", modifier = Modifier.weight(1f))
                    Text(money(point.amount), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

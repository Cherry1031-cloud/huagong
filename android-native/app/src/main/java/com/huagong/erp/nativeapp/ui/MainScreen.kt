package com.huagong.erp.nativeapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.Company

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val permission: String? = null
)

private val tabs = listOf(
    Tab("home", "首页", Icons.Outlined.Home),
    Tab("approvals", "审批", Icons.Outlined.CheckCircle, "approval:query"),
    Tab("attendance", "考勤", Icons.Outlined.AccessTime),
    Tab("customers", "客户", Icons.Outlined.People, "crm:customer:query"),
    Tab("me", "我的", Icons.Outlined.Person)
)

private fun titleFor(route: String): String = when (route) {
    "home" -> "山东宇硕化工有限公司"
    "approvals" -> "审批中心"
    "attendance" -> "考勤打卡"
    "customers" -> "客户"
    "followups" -> "客户跟进"
    "performance_report" -> "业绩上报"
    "me" -> "我的"
    "contracts" -> "合同"
    "leave" -> "请假"
    "stock" -> "库存"
    "payroll" -> "工资条"
    "receivables" -> "应收"
    "notifications" -> "通知"
    "insights" -> "经营分析"
    "documents" -> "单据草稿"
    "invoices" -> "发票"
    else -> "山东宇硕化工有限公司"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val session = AppGraph.session
    val api = AppGraph.api
    var route by rememberSaveable { mutableStateOf("home") }
    var companies by remember { mutableStateOf<List<Company>>(emptyList()) }
    var companyMenu by remember { mutableStateOf(false) }
    val visibleTabs = tabs.filter { session.can(it.permission) }
    val isTab = visibleTabs.any { it.route == route }
    val currentCompanyName = if (session.companyId == "ALL") {
        "全部公司"
    } else {
        companies.firstOrNull { it.id == session.companyId }?.name ?: "全部公司"
    }

    LaunchedEffect(Unit) {
        runCatching { session.saveUserInfo(api.userInfo()) }
        runCatching { api.companies() }.onSuccess { list ->
            companies = list
            if (session.companyId != "ALL" && list.none { it.id == session.companyId }) {
                session.saveCompany("ALL")
            }
        }
    }

    BackHandler(enabled = !isTab) { route = "home" }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(titleFor(route), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    if (!isTab) {
                        IconButton(onClick = { route = "home" }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    if (companies.size > 1) {
                        Box {
                            TextButton(onClick = { companyMenu = true }) {
                                Text(currentCompanyName)
                            }
                            DropdownMenu(
                                expanded = companyMenu,
                                onDismissRequest = { companyMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("全部公司") },
                                    onClick = {
                                        companyMenu = false
                                        session.saveCompany("ALL")
                                    }
                                )
                                companies.forEach { company ->
                                    DropdownMenuItem(
                                        text = { Text(company.name ?: company.code ?: "公司") },
                                        onClick = {
                                            companyMenu = false
                                            session.saveCompany(company.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (isTab) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    visibleTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { route = tab.route },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (route) {
                "home" -> HomeScreen(onOpen = { route = it })
                "approvals" -> ApprovalsScreen()
                "attendance" -> AttendanceScreen()
                "customers" -> CustomersScreen()
                "followups" -> FollowUpsScreen()
                "performance_report" -> PerformanceReportScreen(onDone = { route = "home" })
                "me" -> MeScreen(
                    onOpenPayroll = { route = "payroll" },
                    onOpenLeave = { route = "leave" }
                )
                "contracts" -> ContractsScreen()
                "leave" -> LeaveScreen()
                "stock" -> StockScreen()
                "payroll" -> PayrollScreen()
                "receivables" -> ReceivablesScreen()
                "notifications" -> NotificationsScreen()
                "insights" -> InsightsScreen()
                "documents" -> DocumentDraftScreen()
                "invoices" -> InvoicesScreen()
            }
        }
    }
}

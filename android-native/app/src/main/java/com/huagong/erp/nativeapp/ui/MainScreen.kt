package com.huagong.erp.nativeapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.huagong.erp.nativeapp.data.Notification
import com.huagong.erp.nativeapp.data.NotificationStreamClient
import kotlinx.coroutines.launch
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
    "home" -> "工作台"
    "approvals" -> "审批中心"
    "attendance" -> "考勤打卡"
    "customers" -> "客户"
    "followups" -> "客户跟进"
    "leads" -> "线索"
    "worklog" -> "工作日志"
    "performance_report" -> "业绩上报"
    "me" -> "我的"
    "contracts" -> "合同"
    "leave" -> "请假"
    "stock" -> "库存"
    "payroll" -> "工资条"
    "kpi" -> "我的绩效"
    "receivables" -> "应收"
    "notifications" -> "通知"
    "insights" -> "经营分析"
    "documents" -> "单据草稿"
    "purchase_receive" -> "采购入库"
    "delivery_confirm" -> "销售出库"
    "invoices" -> "发票"
    else -> "工作台"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val session = AppGraph.session
    val api = AppGraph.api
    var route by rememberSaveable { mutableStateOf("home") }
    var backStack by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    fun navigate(to: String) {
        if (to != route) {
            backStack = backStack + route
            route = to
        }
    }

    fun switchTab(to: String) {
        backStack = emptyList()
        route = to
    }

    fun popOrHome() {
        val prev = backStack.lastOrNull()
        backStack = backStack.dropLast(1)
        route = prev ?: "home"
    }
    var companies by remember { mutableStateOf<List<Company>>(emptyList()) }
    var companyMenu by remember { mutableStateOf(false) }
    var notificationVersion by remember { mutableIntStateOf(0) }
    var unreadCount by remember { mutableStateOf(0L) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val notificationStream = remember(session) { NotificationStreamClient(session) { api.ensureFreshToken() } }
    val visibleTabs = remember(session.roles, session.permissions) { tabs.filter { session.can(it.permission) } }
    val isTab = visibleTabs.any { it.route == route }
    val currentCompanyName = if (session.companyId == "ALL") {
        "全部公司"
    } else {
        companies.firstOrNull { it.id == session.companyId }?.name ?: "全部公司"
    }

    LaunchedEffect(session.userName, session.companyId) {
        com.huagong.erp.nativeapp.data.OfflineQueue.bindScope(session.userName, session.companyId)
    }

    LaunchedEffect(Unit) {
        runCatchingUi { session.saveUserInfo(api.userInfo()) }
        runCatchingUi { api.companies() }.onSuccess { list ->
            companies = list
            if (session.companyId != "ALL" && list.none { it.id == session.companyId }) {
                session.saveCompany("ALL")
            }
        }
        // 打开 App 自动检查新版本，有更新时弹出安装提示
        runCatchingUi { AppGraph.updater.checkAuto() }
    }

    // App 在前台时接后台 SSE，新通知立即用 Snackbar 提示；
    // 退到后台就断开，交给 NotificationWorker 的 15 分钟轮询兜底。
    DisposableEffect(lifecycleOwner, session.isLoggedIn) {
        val onNotification: (Notification) -> Unit = { item ->
            notificationVersion++
            scope.launch {
                snackbarHostState.showSnackbar(item.title ?: item.content ?: "收到一条新通知")
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> notificationStream.start(scope, onNotification)
                Lifecycle.Event.ON_STOP -> notificationStream.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            notificationStream.start(scope, onNotification)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            notificationStream.stop()
        }
    }

    LaunchedEffect(notificationVersion, route) {
        if (route == "notifications") {
            unreadCount = 0L
        } else {
            runCatchingUi { api.unreadNotificationCount() }.onSuccess { unreadCount = it }
        }
    }

    BackHandler(enabled = backStack.isNotEmpty() || !isTab) { popOrHome() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        if (route == "home" && companies.size <= 1) currentCompanyName else titleFor(route),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (!isTab) {
                        IconButton(onClick = { popOrHome() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    if (route != "home" && route != "notifications") {
                        IconButton(onClick = { navigate("notifications") }) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge {
                                            Text(
                                                if (unreadCount > 99) "99+" else unreadCount.toString(),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.Notifications, contentDescription = "消息通知")
                            }
                        }
                    }
                    if (companies.size > 1) {
                        Box {
                            Surface(
                                onClick = { companyMenu = true },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.widthIn(max = 136.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        currentCompanyName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Icon(
                                        Icons.Filled.ArrowDropDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                AppBottomBar(
                    tabs = visibleTabs,
                    current = route,
                    onSelect = { switchTab(it) }
                )
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 28 })
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "route"
            ) { current ->
                when (current) {
                    "home" -> HomeScreen(onOpen = { navigate(it) })
                    "approvals" -> ApprovalsScreen(refreshKey = notificationVersion)
                    "attendance" -> AttendanceScreen(onOpen = { navigate(it) })
                    "customers" -> CustomersScreen()
                    "followups" -> FollowUpsScreen()
                    "leads" -> LeadsScreen()
                    "worklog" -> WorkLogScreen()
                    "performance_report" -> PerformanceReportScreen(onDone = { popOrHome() })
                    "me" -> MeScreen(
                        onOpenPayroll = { navigate("payroll") },
                        onOpenLeave = { navigate("leave") },
                        onOpenKpi = { navigate("kpi") }
                    )
                    "contracts" -> ContractsScreen()
                    "leave" -> LeaveScreen()
                    "stock" -> StockScreen()
                    "payroll" -> PayrollScreen()
                    "kpi" -> MyKpiScreen()
                    "receivables" -> ReceivablesScreen()
                    "notifications" -> NotificationsScreen(
                        onOpen = { navigate(it) },
                        refreshKey = notificationVersion
                    )
                    "insights" -> InsightsScreen()
                    "documents" -> DocumentDraftScreen()
                    "purchase_receive" -> PurchaseReceiveScreen()
                    "delivery_confirm" -> SalesDeliveryConfirmScreen()
                    "invoices" -> InvoicesScreen()
                }
            }
        }
    }

    AppUpdateHost()
}

/** 自定义底部导航：选中项有胶囊底色 + 图标轻微放大，切换更灵动。 */
@Composable
private fun AppBottomBar(tabs: List<Tab>, current: String, onSelect: (String) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = AppSizes.hairline,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm)
                    .padding(top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = current == tab.route
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(220),
                        label = "tabPill"
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(220),
                        label = "tabTint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = tween(220),
                        label = "tabScale"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelect(tab.route) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(pillColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            tab.label,
                            fontSize = 11.sp,
                            color = tint,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

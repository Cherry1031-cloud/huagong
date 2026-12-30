package com.huagong.erp.nativeapp.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huagong.erp.nativeapp.AppGraph
import com.huagong.erp.nativeapp.data.AttendanceApplyBody
import com.huagong.erp.nativeapp.data.AttendanceApplyView
import com.huagong.erp.nativeapp.data.AttendanceDay
import com.huagong.erp.nativeapp.data.AttendanceSummary
import com.huagong.erp.nativeapp.data.ClockRecord
import com.huagong.erp.nativeapp.data.ClockStatus
import com.huagong.erp.nativeapp.data.NextPunch
import com.huagong.erp.nativeapp.data.WifiSnapshot
import com.huagong.erp.nativeapp.util.LocationSnapshot
import com.huagong.erp.nativeapp.util.hasLocationPermission
import com.huagong.erp.nativeapp.util.hasWifiPermissions
import com.huagong.erp.nativeapp.util.readLocation
import com.huagong.erp.nativeapp.util.readWifi
import com.huagong.erp.nativeapp.util.requiredLocationPermissions
import com.huagong.erp.nativeapp.util.requiredWifiPermissions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HEADER_START = Color(0xFF1677FF)
private val HEADER_END = Color(0xFF4096FF)

@Composable
fun AttendanceScreen(onOpen: (String) -> Unit = {}) {
    val context = LocalContext.current
    val api = AppGraph.api
    val scope = rememberCoroutineScope()

    var wifi by remember { mutableStateOf(WifiSnapshot()) }
    var location by remember { mutableStateOf(LocationSnapshot()) }
    var status by remember { mutableStateOf<ClockStatus?>(null) }
    var summary by remember { mutableStateOf<AttendanceSummary?>(null) }
    var calendar by remember { mutableStateOf<List<AttendanceDay>>(emptyList()) }
    var applies by remember { mutableStateOf<List<AttendanceApplyView>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageOk by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun notifyMessage(text: String, ok: Boolean) {
        message = text
        messageOk = ok
        if (ok) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }
    var reload by remember { mutableIntStateOf(0) }

    var now by remember { mutableStateOf(LocalTime.now()) }
    var submitting by remember { mutableStateOf(false) }
    var pendingPunch by remember { mutableStateOf<NextPunch?>(null) }
    var fieldReason by remember { mutableStateOf("") }
    var fieldError by remember { mutableStateOf<String?>(null) }

    var applyType by remember { mutableStateOf<String?>(null) }
    var applyDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var applyStart by remember { mutableStateOf("09:00") }
    var applyEnd by remember { mutableStateOf("18:00") }
    var applyClockType by remember { mutableStateOf("IN") }
    var applySlotNo by remember { mutableStateOf(1) }
    var applyReason by remember { mutableStateOf("") }
    var applyError by remember { mutableStateOf<String?>(null) }
    var applySubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1000)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        reload++
    }

    LaunchedEffect(Unit) {
        if (!hasWifiPermissions(context) || !hasLocationPermission(context)) {
            val needed = (requiredWifiPermissions() + requiredLocationPermissions()).distinct()
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(reload) {
        wifi = readWifi(context)
        location = readLocation(context)
        if (status == null) loading = true
        error = null
        try {
            status = api.clockStatus(wifi, location.latitude, location.longitude)
        } catch (e: Exception) {
            error = e.message ?: "加载考勤状态失败"
        } finally {
            loading = false
        }
        val month = YearMonth.now().toString()
        runCatchingUi { api.attendanceSummary(month) }.onSuccess { summary = it }
        runCatchingUi { api.attendanceCalendar(month) }.onSuccess { calendar = it }
        runCatchingUi { api.myAttendanceApplies() }.onSuccess { applies = it.records }
    }

    fun submitClock(type: String, slotNo: Int?, reason: String?) {
        if (submitting) return
        submitting = true
        fieldError = null
        message = null
        scope.launch {
            try {
                // 打卡前重新读取一次 WiFi 与定位，避免使用页面加载时的过期快照
                val freshWifi = readWifi(context)
                val freshLocation = readLocation(context)
                wifi = freshWifi
                location = freshLocation
                api.clock(
                    type = type,
                    reason = reason,
                    wifi = freshWifi,
                    slotNo = slotNo,
                    latitude = freshLocation.latitude,
                    longitude = freshLocation.longitude,
                    address = freshLocation.address,
                    device = Build.MODEL
                )
                pendingPunch = null
                fieldReason = ""
                notifyMessage(if ("IN" == type) "上班打卡成功，考勤已同步" else "下班打卡成功，辛苦了", true)
                reload++
            } catch (e: Exception) {
                if (pendingPunch != null) {
                    fieldError = e.message ?: "打卡失败"
                } else {
                    notifyMessage(e.message ?: "打卡失败", false)
                }
            } finally {
                submitting = false
            }
        }
    }

    fun onPunchClick() {
        val current = status ?: return
        val next = current.nextPunch ?: return
        if (!current.canPunch || submitting) return
        if (current.onCompanyNetwork) {
            submitClock(next.clockType ?: "IN", next.slotNo, null)
        } else if (!current.fieldEnabled) {
            notifyMessage("当前不在打卡范围，且考勤组未开启外勤打卡", false)
        } else {
            pendingPunch = next
            fieldReason = ""
            fieldError = null
        }
    }

    fun submitApply() {
        val type = applyType ?: return
        if (applyReason.isBlank()) {
            applyError = "请填写申请理由"
            return
        }
        if (!DATE_PATTERN.matches(applyDate)) {
            applyError = "日期格式应为 YYYY-MM-DD"
            return
        }
        if ((type == "MAKEUP" || type == "OVERTIME") && !TIME_PATTERN.matches(applyStart)) {
            applyError = "时间格式应为 HH:mm"
            return
        }
        if (type == "OVERTIME" && !TIME_PATTERN.matches(applyEnd)) {
            applyError = "时间格式应为 HH:mm"
            return
        }
        applySubmitting = true
        applyError = null
        scope.launch {
            try {
                val body = when (type) {
                    "MAKEUP" -> AttendanceApplyBody(
                        applyType = type,
                        applyDate = applyDate,
                        startTime = "${applyDate}T$applyStart:00",
                        slotNo = applySlotNo,
                        clockType = applyClockType,
                        reason = applyReason.trim()
                    )
                    "OVERTIME" -> AttendanceApplyBody(
                        applyType = type,
                        applyDate = applyDate,
                        startTime = "${applyDate}T$applyStart:00",
                        endTime = "${applyDate}T$applyEnd:00",
                        reason = applyReason.trim()
                    )
                    else -> AttendanceApplyBody(
                        applyType = type,
                        applyDate = applyDate,
                        reason = applyReason.trim()
                    )
                }
                val saved = api.submitAttendanceApply(body)
                applyType = null
                applyReason = ""
                notifyMessage(if (saved.status == "APPROVED") "申请已自动通过并生效" else "申请已提交，等待老板审批", true)
                reload++
            } catch (e: Exception) {
                applyError = e.message ?: "提交失败"
            } finally {
                applySubmitting = false
            }
        }
    }

    if (loading && status == null) {
        LoadingBox()
        return
    }
    if (error != null && status == null) {
        ErrorBox(error!!) { reload++ }
        return
    }

    val current = status ?: ClockStatus()
    val next = current.nextPunch
    val dateText = LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = AppSpacing.screen, end = AppSpacing.screen,
            top = AppSpacing.md, bottom = AppSpacing.xxl
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // ---- Header ----
        item {
            Appear {
                GradientHero(contentPadding = PaddingValues(20.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(dateText, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                                Text(
                                    current.groupName ?: "考勤打卡",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                            }
                            GlassTag(todayStatusText(current.todayStatus))
                            Spacer(Modifier.width(AppSpacing.xs))
                            HeroIconButton(
                                icon = Icons.Outlined.Refresh,
                                contentDescription = "刷新",
                                onClick = { reload++ }
                            )
                        }
                        Spacer(Modifier.height(AppSpacing.md))
                        Text(
                            now.format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                            color = Color.White,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            buildString {
                                append(current.shiftName ?: "默认班次")
                                if (current.workStart != null && current.workEnd != null) {
                                    append("  ·  ").append(current.workStart).append("-").append(current.workEnd)
                                }
                                if ((current.flexMinutes ?: 0) > 0) {
                                    append("  ·  弹性 ").append(current.flexMinutes).append(" 分钟")
                                }
                            },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(AppSpacing.sm))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = AppSpacing.sm, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(
                                        if (current.onCompanyNetwork) Color(0xFF7BE38F) else Color(0xFFFFD666),
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    current.onCompanyNetwork && current.locationMatched ->
                                        "已定位到打卡地点：${current.locationLabel ?: ""}"
                                    current.onCompanyNetwork -> "已连接：${current.networkLabel ?: "公司网络"}"
                                    current.locationMatched -> "已定位：${current.locationLabel ?: ""}"
                                    else -> current.networkLabel ?: "未在打卡范围"
                                },
                                color = Color.White.copy(alpha = 0.94f),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // ---- Punch button ----
        item {
            val enabled = current.canPunch && next != null && !submitting
            val ringColor = when {
                !enabled -> MaterialTheme.colorScheme.outlineVariant
                current.onCompanyNetwork -> AppAccent.Blue
                else -> AppAccent.Amber
            }
            val textColor = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            val ringText = if (submitting) "打卡中…" else when {
                next != null && !current.workday -> (if (next.clockType == "IN") "加班上班" else "加班下班")
                next != null -> next.label ?: "打卡"
                else -> "已完成"
            }
            val infinite = rememberInfiniteTransition(label = "punchPulse")
            val pulse by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2000),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pulse"
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Appear {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(184.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            val radius = size.minDimension / 2
                            if (enabled) {
                                drawCircle(
                                    color = ringColor.copy(alpha = 0.20f * (1f - pulse)),
                                    radius = radius * (0.82f + 0.18f * pulse)
                                )
                            }
                            drawCircle(color = ringColor.copy(alpha = 0.12f), radius = radius - 4.dp.toPx())
                            drawCircle(
                                color = ringColor.copy(alpha = if (enabled) 1f else 0.55f),
                                radius = radius - 13.dp.toPx(),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(138.dp)
                                .clip(CircleShape)
                                .background(
                                    if (enabled) {
                                        Brush.linearGradient(listOf(ringColor, ringColor.copy(alpha = 0.78f)))
                                    } else {
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        )
                                    }
                                )
                                .clickable(enabled = enabled) { onPunchClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (submitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        color = textColor,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Text(
                                        ringText,
                                        color = textColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (ringText.length >= 5) 16.sp else 18.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                if (next != null && next.start != null && next.end != null) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        "${next.start}-${next.end}",
                                        fontSize = 11.sp,
                                        color = textColor.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(AppSpacing.sm))
                Text(
                    current.punchHint ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (current.workday && !current.onCompanyNetwork && current.canPunch) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center
                )
                if (message != null) {
                    Spacer(Modifier.height(AppSpacing.md))
                    BannerCard(
                        text = message!!,
                        icon = if (messageOk) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                        accent = if (messageOk) AppAccent.Emerald else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // ---- Quick actions ----
        item {
            AppCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickAction("补卡", Icons.Outlined.Edit, AppAccent.Blue) {
                        applyType = "MAKEUP"
                        applyClockType = "IN"
                        applySlotNo = 1
                        applyStart = "09:00"
                        applyReason = ""
                        applyError = null
                        applyDate = LocalDate.now().toString()
                    }
                    QuickAction("加班", Icons.Outlined.Add, AppAccent.Amber) {
                        applyType = "OVERTIME"
                        applyStart = "18:30"
                        applyEnd = "20:30"
                        applyReason = ""
                        applyError = null
                        applyDate = LocalDate.now().toString()
                    }
                    QuickAction("外出", Icons.Outlined.Place, AppAccent.Teal) {
                        applyType = "OUTING"
                        applyReason = ""
                        applyError = null
                        applyDate = LocalDate.now().toString()
                    }
                    QuickAction("出差", Icons.Outlined.AccessTime, AppAccent.Violet) {
                        applyType = "TRIP"
                        applyReason = ""
                        applyError = null
                        applyDate = LocalDate.now().toString()
                    }
                    QuickAction("请假", Icons.Outlined.EventBusy, AppAccent.Rose) { onOpen("leave") }
                }
            }
        }

        // ---- Today segments ----
        item {
            AppCard {
                Column(Modifier.padding(AppSpacing.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "今日打卡",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (current.todayStatus != null) {
                            val chipTint = when (current.todayStatus) {
                                "NORMAL" -> AppAccent.Emerald
                                "LATE", "EARLY", "LATE_EARLY" -> AppAccent.Amber
                                "MISSING", "ABSENT" -> AppAccent.Rose
                                else -> AppAccent.Slate
                            }
                            StatusChip(todayStatusText(current.todayStatus), color = chipTint.copy(alpha = 0.14f))
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.sm))
                    if (current.segments.isEmpty()) {
                        Text(
                            current.punchHint ?: "今日无需打卡",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        current.segments.forEachIndexed { index, seg ->
                            if (index > 0) {
                                Spacer(Modifier.height(AppSpacing.sm))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    seg.label ?: "第${seg.slotNo}段",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.width(76.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "上班 ${seg.inTime?.let { timePart(it) } ?: "--:--"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "下班 ${seg.outTime?.let { timePart(it) } ?: "--:--"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "${seg.start}-${seg.end}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    StatusChip(segmentStatusText(seg.inStatus, seg.outStatus, seg.complete, seg.missing))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- Monthly summary ----
        item {
            val s = summary
            AppCard {
                Column(Modifier.padding(AppSpacing.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "本月统计",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            YearMonth.now().toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(AppSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        SummaryCell("出勤", "${formatDays(s?.actualDays)}/${s?.shouldDays ?: 0}", AppAccent.Blue, Modifier.weight(1f))
                        SummaryCell("迟到", "${s?.lateCount ?: 0}次", AppAccent.Amber, Modifier.weight(1f))
                        SummaryCell("早退", "${s?.earlyCount ?: 0}次", AppAccent.Orange, Modifier.weight(1f))
                        SummaryCell("缺卡", "${s?.missingCount ?: 0}次", AppAccent.Rose, Modifier.weight(1f))
                        SummaryCell("加班", "${formatHours(s?.overtimeHours ?: 0.0)}h", AppAccent.Violet, Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- Calendar ----
        item {
            CalendarCard(calendar)
        }

        // ---- My applications ----
        if (applies.isNotEmpty()) {
            item {
                AppCard {
                    Column(Modifier.padding(AppSpacing.lg)) {
                        Text(
                            "我的申请",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(AppSpacing.sm))
                        applies.take(6).forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${applyTypeText(item.applyType)} · ${item.applyDate ?: ""}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        listOfNotNull(item.reason, applyStatusText(item.status))
                                            .joinToString("  ·  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                if ("PENDING" == item.status) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            runCatchingUi { api.cancelAttendanceApply(item.id) }
                                            reload++
                                        }
                                    }) { Text("撤销", fontSize = 12.sp) }
                                } else {
                                    StatusChip(applyStatusText(item.status))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- Recent clock records ----
        if (current.records.isNotEmpty()) {
            item {
                SectionHeader("今日打卡记录")
            }
            items(current.records.size, key = { current.records[it].id }) { index ->
                ClockRecordRow(current.records[index])
            }
        }
        item { Spacer(Modifier.height(AppSpacing.lg)) }
    }

    // ---- Field punch sheet ----
    val punch = pendingPunch
    if (punch != null) {
        FormSheet(
            title = "外勤打卡",
            subtitle = punch.label ?: "第${punch.slotNo ?: 1}段",
            icon = Icons.Outlined.Place,
            accent = AppAccent.Amber,
            onDismiss = { if (!submitting) pendingPunch = null }
        ) {
            FormSection {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Outlined.Place,
                        contentDescription = null,
                        tint = AppAccent.Amber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text(
                        if (current.locationMatched) {
                            "已定位到打卡地点：${current.locationLabel ?: ""}，可重新定位后打卡。"
                        } else {
                            "当前未在打卡范围内。定位：${location.label}；Wi-Fi：${wifi.label}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
            AppTextField(
                value = fieldReason,
                onChange = { fieldReason = it; fieldError = null },
                modifier = Modifier.fillMaxWidth(),
                label = if (current.fieldNeedReason) "外勤理由 *" else "外勤理由（选填）",
                placeholder = "请说明外勤事由与去向",
                singleLine = false,
                minLines = 3,
                maxLines = 5,
                accent = AppAccent.Amber,
                isError = fieldError != null,
                supportingText = fieldError
            )
            Spacer(Modifier.height(AppSpacing.md))
            TextButton(
                onClick = {
                    scope.launch {
                        location = readLocation(context)
                        reload++
                    }
                },
                enabled = !submitting
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("重新定位")
            }
            Spacer(Modifier.height(AppSpacing.xs))
            PrimaryButton(
                text = if (submitting) "提交中…" else "确认打卡",
                loading = submitting,
                enabled = !submitting,
                onClick = {
                    if (current.fieldNeedReason && fieldReason.isBlank()) {
                        fieldError = "请填写外勤理由"
                    } else {
                        submitClock(punch.clockType ?: "IN", punch.slotNo, fieldReason.trim().ifBlank { null })
                    }
                }
            )
        }
    }

    // ---- Attendance application sheet ----
    val type = applyType
    if (type != null) {
        val sheetAccent = when (type) {
            "MAKEUP" -> AppAccent.Blue
            "OVERTIME" -> AppAccent.Amber
            "OUTING" -> AppAccent.Teal
            "TRIP" -> AppAccent.Violet
            else -> AppAccent.Blue
        }
        val sheetIcon = when (type) {
            "MAKEUP" -> Icons.Outlined.Edit
            "OVERTIME" -> Icons.Outlined.AccessTime
            "OUTING" -> Icons.Outlined.Place
            "TRIP" -> Icons.Outlined.AccessTime
            else -> Icons.Outlined.EventBusy
        }
        FormSheet(
            title = "${applyTypeText(type)}申请",
            subtitle = "提交后进入审批流程，通过后自动同步考勤",
            icon = sheetIcon,
            accent = sheetAccent,
            onDismiss = { if (!applySubmitting) applyType = null }
        ) {
            AppDateField(
                label = "日期 *",
                value = applyDate,
                onValueChange = { applyDate = it; applyError = null },
                modifier = Modifier.fillMaxWidth(),
                accent = sheetAccent
            )
            if (type == "MAKEUP") {
                Spacer(Modifier.height(AppSpacing.md))
                AppFieldLabel("补卡时段")
                AppChoiceChips(
                    options = listOf("IN" to "上班卡", "OUT" to "下班卡"),
                    selected = applyClockType,
                    onSelect = {
                        applyClockType = it
                        applyStart = if (it == "IN") "09:00" else "18:00"
                    },
                    accent = sheetAccent
                )
                val segs = status?.segments.orEmpty()
                if (segs.size > 1) {
                    Spacer(Modifier.height(AppSpacing.sm))
                    AppFieldLabel("补卡班次段")
                    AppChoiceChips(
                        options = segs.map { it.slotNo.toString() to (it.label ?: "第${it.slotNo}段") },
                        selected = applySlotNo.toString(),
                        onSelect = { applySlotNo = it.toIntOrNull() ?: 1 },
                        accent = sheetAccent
                    )
                }
            }
            if (type == "MAKEUP" || type == "OVERTIME") {
                Spacer(Modifier.height(AppSpacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    AppTimeField(
                        label = if (type == "MAKEUP") "补卡时间 *" else "开始时间 *",
                        value = applyStart,
                        onValueChange = { applyStart = it; applyError = null },
                        modifier = Modifier.weight(1f),
                        accent = sheetAccent
                    )
                    if (type == "OVERTIME") {
                        AppTimeField(
                            label = "结束时间 *",
                            value = applyEnd,
                            onValueChange = { applyEnd = it; applyError = null },
                            modifier = Modifier.weight(1f),
                            accent = sheetAccent
                        )
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
            AppTextField(
                value = applyReason,
                onChange = { applyReason = it; applyError = null },
                modifier = Modifier.fillMaxWidth(),
                label = "申请理由 *",
                placeholder = "请简要说明申请原因",
                singleLine = false,
                minLines = 3,
                maxLines = 5,
                accent = sheetAccent,
                isError = applyError != null,
                supportingText = applyError
            )
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                text = if (applySubmitting) "提交中…" else "提交申请",
                loading = applySubmitting,
                enabled = !applySubmitting,
                onClick = { submitApply() }
            )
            TextButton(
                enabled = !applySubmitting,
                onClick = { applyType = null },
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs)
            ) { Text("取消") }
        }
    }
}

private val DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val TIME_PATTERN = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

@Composable
private fun QuickAction(label: String, icon: ImageVector, accent: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = AppSpacing.xs)
    ) {
        Box(
            modifier = Modifier
                .size(AppSizes.iconContainer)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(AppSizes.iconSm)
            )
        }
        Spacer(Modifier.height(AppSpacing.xs))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SummaryCell(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.09f))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = accent, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CalendarCard(days: List<AttendanceDay>) {
    val month = YearMonth.now()
    val firstOffset = month.atDay(1).dayOfWeek.value - 1
    val map = remember(days) { days.associateBy { it.workDate } }
    val cells: List<LocalDate?> = remember(month) {
        buildList {
            repeat(firstOffset) { add(null) }
            for (d in 1..month.lengthOfMonth()) add(month.atDay(d))
        }
    }
    val normalDays = days.count { it.status == "NORMAL" }
    AppCard {
        Column(Modifier.padding(AppSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${month.monthValue}月出勤日历",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                StatusChip("$normalDays 天正常", AppAccent.Blue.copy(alpha = 0.14f))
            }
            Spacer(Modifier.height(AppSpacing.sm))
            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { index, week ->
                    Text(
                        week,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (index >= 5) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            Spacer(Modifier.height(AppSpacing.xs))
            cells.chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { date ->
                        Box(
                            modifier = Modifier.weight(1f).height(46.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (date != null) {
                                val day = map[date.toString()]
                                val isToday = date == LocalDate.now()
                                val dot = if (day == null) Color.Transparent else dayDotColor(day)
                                val worked = day != null && day.status != "REST" && day.status != "HOLIDAY"
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isToday -> AppAccent.Blue
                                                    worked -> dot.copy(alpha = 0.10f)
                                                    else -> Color.Transparent
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            date.dayOfMonth.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isToday -> Color.White
                                                date.dayOfWeek.value >= 6 -> MaterialTheme.colorScheme.onSurfaceVariant
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .padding(top = 2.dp)
                                            .size(5.dp)
                                            .background(dot, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(AppSpacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                LegendDot("正常", AppAccent.Blue)
                LegendDot("迟到/早退", AppAccent.Amber)
                LegendDot("缺卡", AppAccent.Rose)
                LegendDot("请假", AppAccent.Violet)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun dayDotColor(day: AttendanceDay?): Color {
    if (day == null) return Color.Transparent
    return when (day.status) {
        "NORMAL" -> AppAccent.Blue
        "LATE", "EARLY", "LATE_EARLY", "MISSING" -> AppAccent.Amber
        "ABSENT" -> AppAccent.Rose
        "LEAVE" -> AppAccent.Violet
        "REST", "HOLIDAY" -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.outlineVariant
    }
}

@Composable
private fun ClockRecordRow(record: ClockRecord) {
    val accent = when (record.status) {
        "NORMAL" -> AppAccent.Emerald
        "LATE", "EARLY" -> AppAccent.Amber
        "FIELD" -> AppAccent.Orange
        else -> AppAccent.Blue
    }
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccentIcon(
                Icons.Outlined.AccessTime,
                accent,
                size = 38.dp,
                iconSize = 19.dp,
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(record.slotLabel?.takeIf { it.isNotBlank() }, clockTypeText(record.clockType))
                        .joinToString(" · "),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    listOfNotNull(
                        record.clockTime?.replace('T', ' ')?.take(16),
                        sourceText(record.source ?: record.method),
                        record.wifiSsid,
                        record.address
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(AppSpacing.xs))
            StatusChip(clockStatusText(record.status), accent.copy(alpha = 0.16f))
        }
    }
}

private fun timePart(value: String): String =
    if (value.length >= 16) value.substring(11, 16) else value

private fun todayStatusText(status: String?): String = when (status) {
    "NORMAL" -> "正常"
    "LATE" -> "迟到"
    "EARLY" -> "早退"
    "LATE_EARLY" -> "迟到/早退"
    "MISSING" -> "缺卡"
    "ABSENT" -> "旷工"
    "LEAVE" -> "请假"
    "REST" -> "休息"
    "HOLIDAY" -> "节假日"
    else -> "未打卡"
}

private fun clockStatusText(status: String?): String = when (status) {
    "NORMAL" -> "正常"
    "LATE" -> "迟到"
    "EARLY" -> "早退"
    "FIELD" -> "外勤"
    else -> status ?: "-"
}

private fun formatDays(value: Double?): String {
    val v = value ?: 0.0
    return if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(Locale.US, v)
}

private fun sourceText(source: String?): String = when (source) {
    "WIFI" -> "公司 Wi-Fi"
    "NETWORK" -> "公司网络"
    "LOCATION" -> "定位打卡"
    "FIELD" -> "外勤"
    "MAKEUP" -> "补卡"
    "COMPANY" -> "公司打卡"
    else -> source ?: ""
}

private fun segmentStatusText(inStatus: String?, outStatus: String?, complete: Boolean, missing: Boolean): String = when {
    complete && (inStatus == "LATE" || outStatus == "EARLY") -> "异常"
    complete -> "已完成"
    missing -> "缺卡"
    inStatus != null || outStatus != null -> "进行中"
    else -> "未开始"
}

private fun applyTypeText(type: String?): String = when (type) {
    "MAKEUP" -> "补卡"
    "OVERTIME" -> "加班"
    "OUTING" -> "外出"
    "TRIP" -> "出差"
    else -> "考勤"
}

private fun applyStatusText(status: String?): String = when (status) {
    "PENDING" -> "待审批"
    "APPROVED" -> "已通过"
    "REJECTED" -> "已驳回"
    "CANCELLED" -> "已撤销"
    else -> status ?: "-"
}

private fun formatHours(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

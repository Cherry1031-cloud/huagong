package com.huagong.erp.nativeapp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** 表单字段的统一圆角。 */
private val FieldShape = RoundedCornerShape(14.dp)

/**
 * 表单标签：位于控件上方，自动把末尾 "*" 渲染成红色必填星号。
 * 独立分组的标题（如"请假时长"）也可复用它保持字号统一。
 */
@Composable
fun AppFieldLabel(text: String, modifier: Modifier = Modifier) {
    val trimmed = text.trimEnd()
    val required = trimmed.endsWith("*")
    val clean = if (required) trimmed.dropLast(1).trimEnd() else trimmed
    Row(
        modifier = modifier.padding(start = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            clean,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (required) {
            Text(
                " *",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = AppAccent.Rose
            )
        }
    }
}

/**
 * 美化版单行/多行输入框：
 * 标签在上、圆角填充底色、聚焦时边框和底色渐变为强调色、失焦回到中性色，占位文字柔和。
 */
@Composable
fun AppTextField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    accent: Color = AppAccent.Blue,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    supportingText: String? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val errorColor = MaterialTheme.colorScheme.error
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
            isError -> lerp(base, errorColor, 0.10f)
            focused -> lerp(base, accent, 0.12f)
            else -> base
        },
        label = "fieldBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> errorColor
            focused -> accent
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        label = "fieldBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused || isError) 1.6.dp else 1.dp,
        label = "fieldBorderWidth"
    )
    val textColor = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)

    Column(modifier) {
        if (label != null) AppFieldLabel(label)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(FieldShape)
                .background(bg)
                .border(borderWidth, borderColor, FieldShape)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                readOnly = readOnly,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    lineHeight = 21.sp
                ),
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                cursorBrush = SolidColor(accent),
                interactionSource = interaction,
                decorationBox = { inner ->
                    Row(
                        modifier = Modifier
                            .heightIn(min = if (singleLine) 52.dp else 0.dp)
                            .padding(
                                start = 14.dp,
                                end = if (trailingIcon != null) 6.dp else 14.dp,
                                top = if (singleLine) 0.dp else 13.dp,
                                bottom = if (singleLine) 0.dp else 13.dp
                            ),
                        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
                    ) {
                        if (leadingIcon != null) {
                            Icon(
                                leadingIcon,
                                contentDescription = null,
                                tint = if (focused) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Box(Modifier.weight(1f)) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) {
                                Text(
                                    placeholder,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    maxLines = if (singleLine) 1 else 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                        if (trailingIcon != null) trailingIcon()
                    }
                }
            )
        }
        if (!supportingText.isNullOrBlank()) {
            Text(
                supportingText,
                fontSize = 11.sp,
                color = if (isError) errorColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 5.dp)
            )
        }
    }
}

/**
 * 美化版下拉/选择框：
 * 标签在上，下方圆角选择条带右侧彩色箭头块；未选择显示浅色占位文字，按下有缩放与强调色反馈。
 */
@Composable
fun AppSelectField(
    label: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "请选择",
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    accent: Color = AppAccent.Blue,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.8f),
        label = "selectPress"
    )
    val hasValue = !value.isNullOrBlank()
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val bg by animateColorAsState(
        targetValue = if (pressed) lerp(base, accent, 0.14f) else base,
        label = "selectBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) accent.copy(alpha = 0.85f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        label = "selectBorder"
    )
    Column(modifier) {
        AppFieldLabel(label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(FieldShape)
                .background(bg)
                .border(1.dp, borderColor, FieldShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick
                )
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = if (hasValue) value!! else placeholder,
                modifier = Modifier.weight(1f),
                fontSize = 15.sp,
                fontWeight = if (hasValue) FontWeight.Medium else FontWeight.Normal,
                color = if (hasValue) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    trailingIcon ?: Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * 轻量胶囊选择组（二选一/三选一），与下拉、输入框同风格但更轻。
 */
@Composable
fun AppChoiceChips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AppAccent.Blue
) {
    Row(
        modifier = modifier,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(AppSpacing.sm)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val bg by animateColorAsState(
                targetValue = if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
                label = "chipBg"
            )
            val fg by animateColorAsState(
                targetValue = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "chipFg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(FieldShape)
                    .background(bg)
                    .border(
                        1.dp,
                        if (active) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        FieldShape
                    )
                    .clickable { onSelect(value) }
                    .heightIn(min = 44.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg
                )
            }
        }
    }
}

/** 周一/周二… 中文星期标签。 */
private fun weekdayLabel(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}

/** DatePicker 以 UTC 零点毫秒数表示选中日期，这里与 LocalDate 互转。 */
private fun LocalDate.toUtcMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * 日期选择框：外观与下拉框一致，点击弹出日历选择器，不再手动输入 yyyy-MM-dd。
 * 选中后显示为 "2026-12-23 周三"。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDateField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "请选择日期",
    accent: Color = AppAccent.Blue,
    enabled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val parsed = remember(value) { runCatching { LocalDate.parse(value.trim()) }.getOrNull() }
    val display = parsed?.let { "$it ${weekdayLabel(it)}" }
    val titleText = label.trimEnd().removeSuffix("*").trimEnd()

    AppSelectField(
        label = label,
        value = display,
        onClick = { open = true },
        modifier = modifier,
        placeholder = placeholder,
        trailingIcon = Icons.Outlined.CalendarMonth,
        accent = accent,
        enabled = enabled
    )

    if (open) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = parsed?.toUtcMillis()
        )
        val selectedDate = pickerState.selectedDateMillis?.toUtcLocalDate()
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.toUtcLocalDate()?.let {
                            onValueChange(it.toString())
                        }
                        open = false
                    },
                    enabled = pickerState.selectedDateMillis != null
                ) {
                    Text("确定", fontWeight = FontWeight.SemiBold, color = accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { open = false }) { Text("取消") }
            },
            colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            DatePicker(
                state = pickerState,
                title = {
                    Text(
                        "选择$titleText",
                        modifier = Modifier.padding(start = 24.dp, top = 20.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                headline = {
                    Text(
                        selectedDate?.let {
                            "${it.year}年${it.monthValue}月${it.dayOfMonth}日 ${weekdayLabel(it)}"
                        } ?: placeholder,
                        modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (selectedDate != null) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                showModeToggle = false,
                colors = DatePickerDefaults.colors(
                    selectedDayContainerColor = accent,
                    selectedDayContentColor = Color.White,
                    todayDateBorderColor = accent,
                    todayContentColor = accent
                )
            )
        }
    }
}

/**
 * 时间选择框：点击弹出 24 小时制表盘选择器，不再手动输入 HH:mm。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTimeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "请选择时间",
    accent: Color = AppAccent.Blue,
    enabled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val parsed = remember(value) { runCatching { LocalTime.parse(value.trim()) }.getOrNull() }
    val titleText = label.trimEnd().removeSuffix("*").trimEnd()

    AppSelectField(
        label = label,
        value = value.takeIf { it.isNotBlank() },
        onClick = { open = true },
        modifier = modifier,
        placeholder = placeholder,
        trailingIcon = Icons.Outlined.Schedule,
        accent = accent,
        enabled = enabled
    )

    if (open) {
        val initial = parsed ?: LocalTime.of(9, 0)
        val timeState = rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = true
        )
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "${titleText}（24 小时制）",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    TimePicker(
                        state = timeState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            clockDialSelectedContentColor = Color.White,
                            clockDialUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
                            selectorColor = accent
                        )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { open = false }) { Text("取消") }
                        Spacer(Modifier.width(4.dp))
                        TextButton(
                            onClick = {
                                val text = "${timeState.hour.toString().padStart(2, '0')}:" +
                                    timeState.minute.toString().padStart(2, '0')
                                onValueChange(text)
                                open = false
                            }
                        ) {
                            Text("确定", fontWeight = FontWeight.SemiBold, color = accent)
                        }
                    }
                }
            }
        }
    }
}

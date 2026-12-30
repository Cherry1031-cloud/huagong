package com.huagong.erp.nativeapp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 全局强调色盘，浅色/深色主题下都保持足够的识别度。 */
object AppAccent {
    val Blue = Color(0xFF2F7DF6)
    val Indigo = Color(0xFF6674F4)
    val Teal = Color(0xFF12B5A5)
    val Emerald = Color(0xFF22A55B)
    val Amber = Color(0xFFF59E0B)
    val Orange = Color(0xFFF97316)
    val Rose = Color(0xFFF43F5E)
    val Violet = Color(0xFF8B5CF6)
    val Cyan = Color(0xFF06A6D4)
    val Slate = Color(0xFF64748B)

    private val order = listOf(Blue, Teal, Violet, Amber, Emerald, Rose, Indigo, Orange, Cyan)

    /** 根据名称稳定地分配一个强调色，保证刷新后颜色不变。 */
    fun forKey(key: String): Color = order[(key.hashCode() and 0x7fffffff) % order.size]
}

object AppGradients {
    val primary = listOf(Color(0xFF1557E6), Color(0xFF2F7DF6), Color(0xFF63A4FF))
    val warm = listOf(Color(0xFFF08A24), Color(0xFFF5B041))
    val teal = listOf(Color(0xFF0E9F90), Color(0xFF2CC6B8))
    val violet = listOf(Color(0xFF6D4AE0), Color(0xFF9B7BF5))
    val pink = listOf(Color(0xFFE0447A), Color(0xFFF47CA3))
}

/** 顶部渐变头图，自带装饰光斑，页面主视觉统一用它。 */
@Composable
fun GradientHero(
    modifier: Modifier = Modifier,
    colors: List<Color> = AppGradients.primary,
    corner: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(colors))
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = size.width * 0.44f,
                center = Offset(size.width * 0.95f, -size.height * 0.08f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = size.width * 0.30f,
                center = Offset(size.width * 0.72f, size.height * 1.06f)
            )
            drawCircle(
                color = Color(0xFFBFE0FF).copy(alpha = 0.16f),
                radius = size.width * 0.15f,
                center = Offset(size.width * 0.16f, size.height * 0.98f)
            )
        }
        Box(Modifier.padding(contentPadding), content = content)
    }
}

/** 头图上的半透明胶囊标签。 */
@Composable
fun GlassTag(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * 可点击卡片：按下时轻微缩放 + 水波纹，交互更有反馈。
 */
@Composable
fun PressableCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(AppRadius.lg),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    contentPadding: PaddingValues = PaddingValues(AppSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.972f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.8f),
        label = "cardPress"
    )
    val base = modifier
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .background(containerColor)
        .border(AppSizes.hairline, borderColor, shape)
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = onClick
        )
    } else {
        base
    }
    Column(clickable.padding(contentPadding), content = content)
}

/** 页面元素分批淡入上浮，避免整页生硬弹出。 */
@Composable
fun Appear(delayMillis: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        anim.animateTo(1f, tween(durationMillis = 360))
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = anim.value
            translationY = (1f - anim.value) * 26f
        }
    ) { content() }
}

/** 彩色圆角图标块。 */
@Composable
fun AccentIcon(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    size: Dp = AppSizes.iconContainer,
    iconSize: Dp = AppSizes.iconSm,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = accent)
    }
}

/** 带头图图标和渐变的强调按钮。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val lastClickTs = remember { longArrayOf(0L) }
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && !loading
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btnPress"
    )
    val shape = RoundedCornerShape(AppRadius.md)
    val brush = if (active) {
        Brush.horizontalGradient(
            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary)
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
    val contentColor = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppSizes.buttonHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(brush)
            .clickable(
                enabled = active,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    val now = System.currentTimeMillis()
                    if (now - lastClickTs[0] >= 600L) {
                        lastClickTs[0] = now
                        onClick()
                    }
                }
            )
            .padding(horizontal = AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = contentColor,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(AppSpacing.sm))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = contentColor)
                Spacer(Modifier.width(AppSpacing.sm))
            }
            Text(
                text,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 数据指标卡：图标 + 数值 + 说明，可带点击跳转。 */
@Composable
fun StatTile(
    value: String,
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    caption: String? = null
) {
    PressableCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(AppSpacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccentIcon(icon, accent, size = 34.dp, iconSize = 18.dp, shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.weight(1f))
            if (onClick != null) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.sm))
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = caption == null)
            )
            if (caption != null) {
                Text(caption, style = MaterialTheme.typography.labelSmall, color = accent)
            }
        }
    }
}

/** 描边胶囊分段选择器，横向可滚动，避免筛选项被截断。 */
@Composable
fun SegmentedPills(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val bg by androidx.compose.animation.animateColorAsState(
                targetValue = if (active) AppAccent.Blue else MaterialTheme.colorScheme.surfaceContainerLow,
                label = "pillBg"
            )
            val fg by androidx.compose.animation.animateColorAsState(
                targetValue = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "pillFg"
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .border(
                        AppSizes.hairline,
                        if (active) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(50)
                    )
                    .clickable(onClick = { onSelect(value) })
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/** 细圆角进度条。 */
@Composable
fun ThinProgress(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    animate: Boolean = true
) {
    val target = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = if (animate) target else 1f,
        animationSpec = tween(600),
        label = "progress"
    )
    val fraction = if (animate) animated else target
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(shape)
                    .background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.62f))))
            )
        }
    }
}

/** 有插画感的空状态。 */
@Composable
fun RichEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector = Icons.Outlined.Inbox,
    accent: Color = AppAccent.Blue,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension / 2
                drawCircle(color = accent.copy(alpha = 0.07f), radius = r)
                drawCircle(color = accent.copy(alpha = 0.10f), radius = r * 0.72f)
                drawCircle(
                    color = accent.copy(alpha = 0.14f),
                    radius = r * 0.24f,
                    center = Offset(r * 1.68f, r * 0.42f)
                )
                drawCircle(
                    color = accent.copy(alpha = 0.10f),
                    radius = r * 0.16f,
                    center = Offset(r * 0.28f, r * 1.62f)
                )
            }
            Box(
                Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.72f)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(AppSpacing.md))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(AppSpacing.xs))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(AppSpacing.lg))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.12f))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(actionLabel, color = accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

/** 详情行：左侧标签，右侧值。 */
@Composable
fun InfoRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 76.dp).padding(end = AppSpacing.sm)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            modifier = Modifier.weight(1f)
        )
    }
}

/** 页面顶部的小提示横幅（成功/提醒）。 */
@Composable
fun BannerCard(
    text: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val base = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(AppRadius.md))
        .background(accent.copy(alpha = 0.12f))
    val clickable = if (onClick != null) base.clickable(onClick = onClick) else base
    Row(
        modifier = clickable.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(AppSizes.iconSm))
        Spacer(Modifier.width(AppSpacing.sm))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

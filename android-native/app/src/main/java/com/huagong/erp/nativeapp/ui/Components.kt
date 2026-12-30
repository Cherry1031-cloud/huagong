package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat

@Composable
fun LoadingBox() {
    Column(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = AppAccent.Blue.copy(alpha = 0.18f),
                strokeWidth = 5.dp,
                modifier = Modifier.size(46.dp)
            )
            CircularProgressIndicator(
                color = AppAccent.Blue,
                strokeWidth = 3.dp,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(AppSpacing.md))
        Text(
            "加载中…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AccentIcon(
            Icons.Outlined.ErrorOutline,
            MaterialTheme.colorScheme.error,
            size = 62.dp,
            iconSize = 30.dp,
            shape = androidx.compose.foundation.shape.CircleShape
        )
        Spacer(Modifier.height(AppSpacing.md))
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(AppSpacing.lg))
            OutlinedButton(onClick = onRetry) { Text("重试") }
        }
    }
}

@Composable
fun EmptyBox(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        RichEmptyState(title = text)
    }
}

@Composable
fun StatusChip(
    text: String,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color? = null
) {
    val fg = contentColor ?: when {
        color.alpha < 0.35f -> {
            val base = color.copy(alpha = 1f)
            val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
            if (!darkTheme && base.red > 0.85f && base.green > 0.5f && base.blue < 0.35f) {
                Color(0xFFB45309) // 琥珀/橙色浅底加深文字，避免白底上看不清
            } else {
                base
            }
        }
        color == MaterialTheme.colorScheme.primaryContainer -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        color = color,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

private val moneyFormat = ThreadLocal.withInitial { DecimalFormat("#,##0.00") }

fun money(value: Double?): String {
    if (value == null) return "-"
    return "¥" + moneyFormat.get()!!.format(value)
}

fun approvalStatusText(status: String?): String = when (status) {
    "PENDING" -> "待审批"
    "APPROVED" -> "已通过"
    "REJECTED" -> "已驳回"
    "CANCELLED" -> "已撤销"
    else -> status ?: "-"
}

fun clockTypeText(type: String?): String = when (type) {
    "IN" -> "上班"
    "OUT" -> "下班"
    else -> type ?: "-"
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.md, bottom = AppSpacing.sm),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
fun BigNumber(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            AppSizes.hairline,
            MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(Modifier.padding(AppSpacing.lg)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(AppSpacing.xs))
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SpinnerSmall() {
    CircularProgressIndicator(modifier = Modifier.size(AppSizes.iconSm), strokeWidth = AppSizes.progressStroke)
}


/**
 * 统一下拉刷新容器。
 *
 * 只包列表内容，不包顶部筛选栏/搜索框；避免把筛选栏一起往下拉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        content = content
    )
}

/**
 * 列表底部“加载更多”。
 *
 * 没更多时返回空，不占高度；加载中显示小转圈。
 */
@Composable
fun LoadMoreFooter(
    loading: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit
) {
    if (!hasMore && !loading) return
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(AppSizes.iconSm),
                strokeWidth = AppSizes.progressStroke
            )
        } else {
            TextButton(onClick = onLoadMore) { Text("加载更多") }
        }
    }
}


/** Lightweight placeholder card skeleton for first-page loads (no layout jump or endless spinner). */
@Composable
fun SkeletonListBox() {
    val barColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        repeat(4) {
            Surface(
                shape = RoundedCornerShape(AppRadius.lg),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(AppSpacing.lg)) {
                    Box(
                        Modifier.fillMaxWidth(0.55f).height(16.dp)
                            .background(barColor, RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth(0.85f).height(12.dp)
                            .background(barColor, RoundedCornerShape(6.dp))
                    )
                }
            }
        }
    }
}

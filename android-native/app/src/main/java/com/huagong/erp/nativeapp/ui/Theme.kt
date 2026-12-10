package com.huagong.erp.nativeapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 品牌浅色 M3 色板。
 *
 * 颜色只在这里定义，页面统一读 MaterialTheme.colorScheme.*。
 * 不再在页面里写 Color(0x...)。
 */
private val HuagongColors = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    inversePrimary = Color(0xFFA8C7FA),

    secondary = Color(0xFF00696D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF9CF1F5),
    onSecondaryContainer = Color(0xFF002022),

    tertiary = Color(0xFF8B5000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDB3),
    onTertiaryContainer = Color(0xFF2C1600),

    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF191C20),

    surface = Color(0xFFFBFCFE),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE8EDF4),
    onSurfaceVariant = Color(0xFF5C6675),
    surfaceTint = Color(0xFF0B57D0),

    inverseSurface = Color(0xFF2E3135),
    inverseOnSurface = Color(0xFFEFF1F5),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    outline = Color(0xFF72777F),
    outlineVariant = Color(0xFFD8DEE8),
    scrim = Color(0xFF000000),

    surfaceBright = Color(0xFFFBFCFE),
    surfaceDim = Color(0xFFD8DEE8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF2F5F9),
    surfaceContainerHigh = Color(0xFFE9EEF5),
    surfaceContainerHighest = Color(0xFFE2E8F0)
)

/**
 * 品牌深色 M3 色板。
 *
 * 深色不是简单反色：卡片比背景略亮，保证层次；
 * 主色提亮，保证深色背景上的可读性。
 */
private val HuagongDarkColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF002F6C),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    inversePrimary = Color(0xFF0B57D0),

    secondary = Color(0xFF80D4D8),
    onSecondary = Color(0xFF00363A),
    secondaryContainer = Color(0xFF004F53),
    onSecondaryContainer = Color(0xFF9CF1F5),

    tertiary = Color(0xFFFFB95C),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6B3A00),
    onTertiaryContainer = Color(0xFFFFDDB3),

    background = Color(0xFF0E1216),
    onBackground = Color(0xFFE2E2E6),

    surface = Color(0xFF12161B),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF3A424C),
    onSurfaceVariant = Color(0xFFC1C7CE),
    surfaceTint = Color(0xFFA8C7FA),

    inverseSurface = Color(0xFFE2E2E6),
    inverseOnSurface = Color(0xFF2E3135),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    outline = Color(0xFF8B9198),
    outlineVariant = Color(0xFF3E4650),
    scrim = Color(0xFF000000),

    surfaceBright = Color(0xFF37393D),
    surfaceDim = Color(0xFF0E1216),
    surfaceContainerLowest = Color(0xFF0A0E12),
    surfaceContainerLow = Color(0xFF1A1F25),
    surfaceContainer = Color(0xFF1F252C),
    surfaceContainerHigh = Color(0xFF29313A),
    surfaceContainerHighest = Color(0xFF333C46)
)

/**
 * 统一字体层级。
 *
 * 页面只使用 MaterialTheme.typography.*；
 * 不在页面里写 fontSize = 24.sp / 13.sp 这种散值。
 */
private val HuagongTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)

/**
 * 分级圆角：
 * - 小控件 8dp
 * - 输入框/小卡片 12dp
 * - 大卡片 16dp
 * - Sheet 24dp
 */
private val HuagongShapes = Shapes(
    extraSmall = RoundedCornerShape(AppRadius.xs),
    small = RoundedCornerShape(AppRadius.sm),
    medium = RoundedCornerShape(AppRadius.md),
    large = RoundedCornerShape(AppRadius.lg),
    extraLarge = RoundedCornerShape(AppRadius.xl)
)

/**
 * App 统一主题入口。
 *
 * 保持原函数名不变，避免全项目改调用。
 */
@Composable
fun HuagongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) HuagongDarkColors else HuagongColors,
        typography = HuagongTypography,
        shapes = HuagongShapes,
        content = content
    )
}

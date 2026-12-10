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
import androidx.compose.ui.unit.dp

private val HuagongColors = lightColorScheme(
    primary = Color(0xFF1677FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F1FF),
    onPrimaryContainer = Color(0xFF0B3D91),
    secondary = Color(0xFF00A870),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F7F1),
    onSecondaryContainer = Color(0xFF003B29),
    tertiary = Color(0xFFFF7D00),
    onTertiary = Color.White,
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D2129),
    surfaceVariant = Color(0xFFF2F3F5),
    onSurfaceVariant = Color(0xFF86909C),
    background = Color(0xFFF5F6F7),
    onBackground = Color(0xFF1D2129),
    outline = Color(0xFFE5E6EB),
    error = Color(0xFFF53F3F)
)

private val HuagongDarkColors = darkColorScheme(
    primary = Color(0xFF6AA8FF),
    onPrimary = Color(0xFF002E6E),
    primaryContainer = Color(0xFF103A6E),
    onPrimaryContainer = Color(0xFFD8E8FF),
    secondary = Color(0xFF5AD7A9),
    onSecondary = Color(0xFF003825),
    surface = Color(0xFF1A1D21),
    onSurface = Color(0xFFE5E6EB),
    surfaceVariant = Color(0xFF23272D),
    onSurfaceVariant = Color(0xFFA9B0B8),
    background = Color(0xFF121417),
    onBackground = Color(0xFFE5E6EB),
    outline = Color(0xFF3A3F45),
    error = Color(0xFFFF8A80)
)

private val HuagongShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun HuagongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) HuagongDarkColors else HuagongColors,
        typography = Typography(),
        shapes = HuagongShapes,
        content = content
    )
}

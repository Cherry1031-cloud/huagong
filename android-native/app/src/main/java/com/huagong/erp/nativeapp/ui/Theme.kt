package com.huagong.erp.nativeapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HuagongColors = lightColorScheme(
    primary = Color(0xFF1E4E8C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9F7),
    onPrimaryContainer = Color(0xFF0B2547),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F5F0),
    onSecondaryContainer = Color(0xFF00201D),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFF0F3F7),
    onSurfaceVariant = Color(0xFF5B6572),
    background = Color(0xFFF4F7FA),
    onBackground = Color(0xFF1A1C1E),
    outline = Color(0xFFC5CDD7),
    error = Color(0xFFB3261E)
)

@Composable
fun HuagongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HuagongColors,
        typography = Typography(),
        content = content
    )
}

package com.huagong.erp.nativeapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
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

private val HuagongDarkColors = darkColorScheme(
    primary = Color(0xFF9CC7FF),
    onPrimary = Color(0xFF00325A),
    primaryContainer = Color(0xFF0B3B6B),
    onPrimaryContainer = Color(0xFFD6E7FF),
    secondary = Color(0xFF7FD8CE),
    onSecondary = Color(0xFF003733),
    surface = Color(0xFF121417),
    onSurface = Color(0xFFE2E6EA),
    surfaceVariant = Color(0xFF1D2228),
    onSurfaceVariant = Color(0xFFB8C2CC),
    background = Color(0xFF0E1114),
    onBackground = Color(0xFFE2E6EA),
    outline = Color(0xFF47525E),
    error = Color(0xFFFFB4AB)
)

@Composable
fun HuagongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) HuagongDarkColors else HuagongColors,
        typography = Typography(),
        content = content
    )
}

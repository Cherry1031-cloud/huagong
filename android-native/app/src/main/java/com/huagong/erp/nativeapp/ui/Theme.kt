package com.huagong.erp.nativeapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HuagongColors = lightColorScheme(
    primary = Color(0xFFB45309),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7CC),
    onPrimaryContainer = Color(0xFF3D1F00),
    secondary = Color(0xFF1D4ED8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE7FF),
    onSecondaryContainer = Color(0xFF001A41),
    surface = Color(0xFFFFFBF7),
    background = Color(0xFFF7F5F2),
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

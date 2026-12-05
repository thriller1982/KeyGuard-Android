package com.thriller1982.keyguard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E3A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4F7),
    onPrimaryContainer = Color(0xFF0C1D33),
    secondary = Color(0xFF4A607A),
    onSecondary = Color.White,
    error = Color(0xFFE74C3C),
    background = Color(0xFFF7F9FC),
    surface = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9EC5F8),
    onPrimary = Color(0xFF0C2340),
    primaryContainer = Color(0xFF28466E),
    onPrimaryContainer = Color(0xFFD6E4F7),
    secondary = Color(0xFFB3C7E0),
    onSecondary = Color(0xFF1D3047),
    error = Color(0xFFFF6B6B),
)

@Composable
fun KeyGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

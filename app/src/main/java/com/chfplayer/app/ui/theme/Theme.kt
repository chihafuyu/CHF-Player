package com.chfplayer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFE50914),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF8E0E14),
        onPrimaryContainer = Color.White,
        secondary = Color(0xFFFFB300),
        onSecondary = Color(0xFF231900),
        background = Color(0xFF0A0A10),
        onBackground = Color(0xFFF5F5F7),
        surface = Color(0xFF12121A),
        onSurface = Color(0xFFF5F5F7),
        surfaceVariant = Color(0xFF1D1D29),
        onSurfaceVariant = Color(0xFFB9B9C9),
        outline = Color(0xFF333344),
        error = Color(0xFFFF6B6B),
    )

@Composable
fun CHFTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = Typography(),
        content = content,
    )
}

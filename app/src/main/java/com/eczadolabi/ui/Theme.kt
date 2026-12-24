package com.eczadolabi.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(
    primary = Color(0xFF1B6E53), onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EDE1), onPrimaryContainer = Color(0xFF0B3527),
    secondaryContainer = Color(0xFFD5EDE1), onSecondaryContainer = Color(0xFF0B3527),
    background = Color(0xFFF7F5F0), onBackground = Color(0xFF1C211E),
    surface = Color(0xFFF7F5F0), onSurface = Color(0xFF1C211E),
    onSurfaceVariant = Color(0xFF5F6863),
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFB9C1BC), outlineVariant = Color(0xFFE3E1DA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD3B0), onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF17503D), onPrimaryContainer = Color(0xFFD5EDE1),
    secondaryContainer = Color(0xFF17503D), onSecondaryContainer = Color(0xFFD5EDE1),
    background = Color(0xFF101412), onBackground = Color(0xFFE6E9E6),
    surface = Color(0xFF101412), onSurface = Color(0xFFE6E9E6),
    onSurfaceVariant = Color(0xFFA9B4AE),
    surfaceContainer = Color(0xFF1A201D), surfaceContainerHigh = Color(0xFF1A201D),
    surfaceContainerHighest = Color(0xFF232A26),
    outline = Color(0xFF4A554F), outlineVariant = Color(0xFF2A322E),
)

@Composable
fun EczaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}

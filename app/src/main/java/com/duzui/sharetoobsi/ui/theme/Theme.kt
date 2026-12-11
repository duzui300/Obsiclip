package com.duzui.sharetoobsi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF6350DF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E2FF),
    onPrimaryContainer = Color(0xFF1F1064),
    secondary = Color(0xFF5D5B72),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E0F9),
    onSecondaryContainer = Color(0xFF1A182C),
    surface = Color(0xFFFCFBFF),
    surfaceVariant = Color(0xFFF1EFF9),
    onSurfaceVariant = Color(0xFF474558),
    outlineVariant = Color(0xFFDAD7E6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC3B8FF),
    onPrimary = Color(0xFF2B1C7A),
    primaryContainer = Color(0xFF4735B8),
    onPrimaryContainer = Color(0xFFE9E4FF),
    secondary = Color(0xFFC7C4DC),
    onSecondary = Color(0xFF2F2D42),
    secondaryContainer = Color(0xFF464359),
    onSecondaryContainer = Color(0xFFE3E0F9),
    surface = Color(0xFF131218),
    surfaceVariant = Color(0xFF211F2A),
    onSurfaceVariant = Color(0xFFC8C5D6),
    outlineVariant = Color(0xFF3A3847),
)

@Composable
fun ShareTransTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

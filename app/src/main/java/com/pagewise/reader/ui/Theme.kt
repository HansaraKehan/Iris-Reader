package com.pagewise.reader.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Forest = Color(0xFF2E4A43)
val ForestDark = Color(0xFF1D332D)
val Gold = Color(0xFFF2C14E)
val Cream = Color(0xFFFFF8F1)
val Ember = Color(0xFFFF7A3D)

private val Light = lightColorScheme(
    primary = Forest, onPrimary = Color.White, secondary = Gold, onSecondary = Color(0xFF3B2A00),
    background = Cream, surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFF1E8DC),
    onBackground = Color(0xFF1F1B16), onSurface = Color(0xFF1F1B16), primaryContainer = Color(0xFFD8EADF),
    onPrimaryContainer = Color(0xFF0E2A22), tertiary = Ember,
)
private val Dark = darkColorScheme(
    primary = Color(0xFF9FD3BE), onPrimary = Color(0xFF0E2A22), secondary = Gold, onSecondary = Color(0xFF3B2A00),
    background = Color(0xFF14181A), surface = Color(0xFF1C2124), surfaceVariant = Color(0xFF283035),
    onBackground = Color(0xFFE8E2D9), onSurface = Color(0xFFE8E2D9), primaryContainer = Color(0xFF244438),
    onPrimaryContainer = Color(0xFFD8EADF), tertiary = Ember,
)

@Composable
fun PagewiseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

package com.pagewise.reader.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.pagewise.reader.Graph

data class Accent(val id: String, val label: String, val color: Color)

/** Accent colours the user can pick. Everything in the app is derived from the chosen one. */
val ACCENTS = listOf(
    Accent("teal", "Teal", Color(0xFF0E8C8C)),
    Accent("forest", "Forest", Color(0xFF2E7D4F)),
    Accent("blue", "Blue", Color(0xFF2F6FED)),
    Accent("indigo", "Indigo", Color(0xFF5B5BD6)),
    Accent("violet", "Violet", Color(0xFF8E4EC6)),
    Accent("rose", "Rose", Color(0xFFD6336C)),
    Accent("red", "Red", Color(0xFFD64545)),
    Accent("orange", "Orange", Color(0xFFE8590C)),
    Accent("amber", "Amber", Color(0xFFDB8A00)),
    Accent("brown", "Brown", Color(0xFF8D6E63)),
    Accent("slate", "Slate", Color(0xFF4B6584)),
)

fun accentOf(id: String) = ACCENTS.firstOrNull { it.id == id } ?: ACCENTS[0]

/** Warm highlight colours for streaks and medals; not user-selectable. */
val Flame = Color(0xFFFF7A1A)
val Gold = Color(0xFFF2B72E)
val Good = Color(0xFF2FAE6B)
val Bad = Color(0xFFE5534B)

private fun hsl(h: Float, s: Float, l: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

private fun hueSat(c: Color): Pair<Float, Float> {
    val out = FloatArray(3)
    ColorUtils.colorToHSL(c.toArgb(), out)
    return out[0] to out[1]
}

fun schemeFor(accent: Color, dark: Boolean) = run {
    val (h, s0) = hueSat(accent)
    val s = s0.coerceIn(0.35f, 0.9f)
    if (!dark) lightColorScheme(
        primary = hsl(h, s, 0.38f), onPrimary = Color.White,
        primaryContainer = hsl(h, s * 0.75f, 0.90f), onPrimaryContainer = hsl(h, s, 0.13f),
        secondary = hsl(h, s * 0.35f, 0.40f), onSecondary = Color.White,
        secondaryContainer = hsl(h, s * 0.45f, 0.90f), onSecondaryContainer = hsl(h, s * 0.5f, 0.14f),
        tertiary = Flame, onTertiary = Color.White,
        background = hsl(h, 0.16f, 0.975f), onBackground = hsl(h, 0.10f, 0.10f),
        surface = hsl(h, 0.16f, 0.975f), onSurface = hsl(h, 0.10f, 0.10f),
        surfaceVariant = hsl(h, 0.16f, 0.91f), onSurfaceVariant = hsl(h, 0.10f, 0.30f),
        surfaceTint = hsl(h, s, 0.38f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = hsl(h, 0.20f, 0.96f),
        surfaceContainer = hsl(h, 0.20f, 0.94f), surfaceContainerHigh = hsl(h, 0.20f, 0.92f),
        surfaceContainerHighest = hsl(h, 0.20f, 0.90f),
        outline = hsl(h, 0.08f, 0.46f), outlineVariant = hsl(h, 0.12f, 0.80f),
        error = Bad,
    ) else darkColorScheme(
        primary = hsl(h, s, 0.72f), onPrimary = hsl(h, s, 0.14f),
        primaryContainer = hsl(h, s * 0.6f, 0.26f), onPrimaryContainer = hsl(h, s, 0.90f),
        secondary = hsl(h, s * 0.4f, 0.74f), onSecondary = hsl(h, s * 0.4f, 0.16f),
        secondaryContainer = hsl(h, s * 0.3f, 0.24f), onSecondaryContainer = hsl(h, s * 0.4f, 0.88f),
        tertiary = Flame, onTertiary = Color(0xFF3A1500),
        background = hsl(h, 0.10f, 0.07f), onBackground = hsl(h, 0.08f, 0.92f),
        surface = hsl(h, 0.10f, 0.07f), onSurface = hsl(h, 0.08f, 0.92f),
        surfaceVariant = hsl(h, 0.10f, 0.20f), onSurfaceVariant = hsl(h, 0.08f, 0.76f),
        surfaceTint = hsl(h, s, 0.72f),
        surfaceContainerLowest = hsl(h, 0.10f, 0.05f), surfaceContainerLow = hsl(h, 0.10f, 0.09f),
        surfaceContainer = hsl(h, 0.10f, 0.11f), surfaceContainerHigh = hsl(h, 0.10f, 0.15f),
        surfaceContainerHighest = hsl(h, 0.10f, 0.19f),
        outline = hsl(h, 0.06f, 0.56f), outlineVariant = hsl(h, 0.08f, 0.28f),
        error = Color(0xFFFF8A80),
    )
}

/** The app palette: the user's accent plus system (or forced) light/dark. Used by every screen, including the reader chrome. */
@Composable
fun PagewiseTheme(content: @Composable () -> Unit) {
    val p = Graph.prefs
    val dark = when (p.themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val scheme = schemeFor(accentOf(p.accent).color, dark)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** For widgets / notifications that live outside Compose. */
fun accentArgb(dark: Boolean): Int = schemeFor(accentOf(Graph.prefs.accent).color, dark).primary.toArgb()

package com.pagewise.reader.reader

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.pagewise.reader.data.Prefs

data class RTheme(val id: String, val label: String, val bg: Color, val fg: Color, val link: Color, val dark: Boolean)

val RTHEMES = listOf(
    RTheme("auto", "Auto", Color(0xFFFFFFFF), Color(0xFF1B1B1B), Color(0xFF1A5FB4), false),
    RTheme("light", "Light", Color(0xFFFFFFFF), Color(0xFF1B1B1B), Color(0xFF1A5FB4), false),
    RTheme("sepia", "Sepia", Color(0xFFF4ECD8), Color(0xFF5B4636), Color(0xFF8A4B14), false),
    RTheme("dark", "Dark", Color(0xFF1E1E1E), Color(0xFFD6D6D6), Color(0xFF7FB2F0), true),
    RTheme("oled", "OLED", Color(0xFF000000), Color(0xFFBDBDBD), Color(0xFF6FA3E0), true),
    RTheme("amber", "Amber", Color(0xFF2B1B0E), Color(0xFFE8A857), Color(0xFFFFC46B), true),
    RTheme("night", "Night red", Color(0xFF120000), Color(0xFFB33A3A), Color(0xFFD35F5F), true),
    RTheme("charcoal", "Charcoal", Color(0xFF2A2A2E), Color(0xFFC9C9C9), Color(0xFF86B6F0), true),
)

fun systemDark(): Boolean =
    (com.pagewise.reader.Graph.app.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES

/** Resolves "auto" to the light or dark theme following the system setting. */
fun rtheme(id: String): RTheme {
    val key = if (id == "auto") (if (systemDark()) "dark" else "light") else id
    return RTHEMES.firstOrNull { it.id == key } ?: RTHEMES[1]
}

fun Color.hex() = String.format("#%06X", toArgb() and 0xFFFFFF)

fun fontCss(f: String) = when (f) {
    "serif" -> "Georgia,'Noto Serif','Droid Serif',serif"
    "sans" -> "Roboto,'Noto Sans',sans-serif"
    "mono" -> "'Courier New','Droid Sans Mono',monospace"
    else -> "system-ui,sans-serif"
}

fun textureAssets(ctx: Context): List<String> =
    runCatching { ctx.assets.list("textures")?.filter { it.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "webp") }?.sorted() }
        .getOrNull().orEmpty()

private fun noiseSvg(dark: Boolean, a: Float): String {
    val c = if (dark) "0.9 0.9 0.9" else "0.35 0.27 0.18"
    val (r, g, b) = c.split(" ")
    val svg = "<svg xmlns='http://www.w3.org/2000/svg' width='220' height='220'><filter id='n'>" +
        "<feTurbulence type='fractalNoise' baseFrequency='0.85' numOctaves='3' stitchTiles='stitch'/>" +
        "<feColorMatrix values='0 0 0 0 $r  0 0 0 0 $g  0 0 0 0 $b  0 0 0 $a 0'/></filter>" +
        "<rect width='100%' height='100%' filter='url(#n)'/></svg>"
    return "url(\"data:image/svg+xml;utf8,${Uri.encode(svg)}\")"
}

/** Returns (css background-image value or "", whether to size it as 'cover'). */
fun textureCss(p: Prefs, t: RTheme): Pair<String, Boolean> {
    val s = p.textureStrength.coerceIn(0f, 1f)
    return when {
        p.texture == "none" -> "" to false
        p.texture == "paper" -> noiseSvg(t.dark, 0.10f + 0.40f * s) to false
        p.texture == "linen" -> {
            val c = if (t.dark) "255,255,255" else "0,0,0"
            val a = 0.02f + 0.07f * s
            ("repeating-linear-gradient(0deg,rgba($c,$a) 0px,rgba($c,$a) 1px,transparent 1px,transparent 3px)," +
                "repeating-linear-gradient(90deg,rgba($c,$a) 0px,rgba($c,$a) 1px,transparent 1px,transparent 3px)") to false
        }
        p.texture == "parchment" -> {
            val v = if (t.dark) "0,0,0" else "110,70,20"
            val a = 0.10f + 0.35f * s
            ("radial-gradient(ellipse at center,rgba(0,0,0,0) 45%,rgba($v,$a) 100%)," + noiseSvg(t.dark, 0.08f + 0.25f * s)) to false
        }
        p.texture.startsWith("tex:") -> {
            val file = p.texture.removePrefix("tex:")
            val c = t.bg
            val rgb = "${(c.red * 255).toInt()},${(c.green * 255).toInt()},${(c.blue * 255).toInt()}"
            val tint = 0.25f + (1f - s) * 0.6f
            "linear-gradient(rgba($rgb,$tint),rgba($rgb,$tint)),url(https://epub.local/__tex/${Uri.encode(file)})" to true
        }
        else -> "" to false
    }
}

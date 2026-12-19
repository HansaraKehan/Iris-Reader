package com.pagewise.reader.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import com.pagewise.reader.data.Prefs
import kotlin.random.Random

/** Paper colour plus the chosen texture, painted behind every page (and behind the back of a curling page). */
class PageBg(ctx: Context, p: Prefs, val theme: RTheme, w: Int, h: Int) {
    private val fill = Paint().apply { color = theme.bg.toArgb() }
    private val tile = Paint(Paint.FILTER_BITMAP_FLAG)
    private var cover: Bitmap? = null
    private var coverTint: Paint? = null
    private var vignette: Paint? = null
    private val strength = p.textureStrength.coerceIn(0f, 1f)
    private val w = w
    private val h = h

    init {
        val dark = theme.dark
        when {
            p.texture == "paper" -> tile.shader = BitmapShader(noise(dark, 0.05f + 0.20f * strength), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            p.texture == "linen" -> tile.shader = BitmapShader(linen(dark, 0.03f + 0.10f * strength), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            p.texture == "parchment" -> {
                tile.shader = BitmapShader(noise(dark, 0.05f + 0.16f * strength), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                val edge = if (dark) Color.argb((70 + 120 * strength).toInt(), 0, 0, 0) else Color.argb((40 + 110 * strength).toInt(), 110, 70, 20)
                vignette = Paint().apply { shader = RadialGradient(w / 2f, h / 2f, maxOf(w, h) * 0.75f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, edge), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP) }
            }
            p.texture.startsWith("tex:") -> runCatching {
                cover = ctx.assets.open("textures/" + p.texture.removePrefix("tex:")).use { BitmapFactory.decodeStream(it) }
                val a = ((0.25f + (1f - strength) * 0.6f) * 255).toInt()
                coverTint = Paint().apply { color = (theme.bg.toArgb() and 0xFFFFFF) or (a shl 24) }
            }
        }
    }

    private fun noise(dark: Boolean, maxA: Float): Bitmap {
        val n = 160
        val r = Random(7)
        val px = IntArray(n * n)
        val base = if (dark) 255 else 90
        for (i in px.indices) { val a = (r.nextFloat() * maxA * 255).toInt(); px[i] = Color.argb(a, base, if (dark) 255 else 70, if (dark) 255 else 40) }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    private fun linen(dark: Boolean, a: Float): Bitmap {
        val n = 4
        val px = IntArray(n * n)
        val c = Color.argb((a * 255).toInt(), if (dark) 255 else 0, if (dark) 255 else 0, if (dark) 255 else 0)
        for (y in 0 until n) for (x in 0 until n) if (x == 0 || y == 0) px[y * n + x] = c
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    fun draw(c: Canvas, w: Int, h: Int) {
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
        cover?.let { b ->
            val s = maxOf(w.toFloat() / b.width, h.toFloat() / b.height)
            c.save(); c.scale(s, s); c.drawBitmap(b, 0f, 0f, null); c.restore()
            coverTint?.let { c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), it) }
        }
        if (tile.shader != null) c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), tile)
        vignette?.let { c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), it) }
    }
}

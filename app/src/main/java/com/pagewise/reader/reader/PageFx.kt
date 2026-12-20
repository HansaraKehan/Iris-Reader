package com.pagewise.reader.reader

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Page-turn animations. [p] runs from -1 (previous page fully in) through 0 (resting) to +1 (next page fully in). */
object PageFx {
    val KINDS = listOf("curl" to "Page curl", "slide" to "Slide", "cover" to "Cover", "fade" to "Fade", "none" to "None")

    private val paint = Paint()

    private fun shade(c: Canvas, x0: Float, x1: Float, h: Float, a0: Int, a1: Int) {
        if (x1 <= x0) return
        paint.shader = LinearGradient(x0, 0f, x1, 0f, Color.argb(a0, 0, 0, 0), Color.argb(a1, 0, 0, 0), Shader.TileMode.CLAMP)
        c.drawRect(x0, 0f, x1, h, paint)
        paint.shader = null
    }

    fun draw(c: Canvas, w: Int, h: Int, p: Float, cur: Int, count: Int, kind: String, density: Float, backTint: Int, x0: Float, y0: Float, fy: Float, page: (Canvas, Int) -> Unit) {
        val t = min(1f, abs(p))
        val dir = if (p >= 0f) 1 else -1
        val other = cur + dir
        if (t <= 0.001f || other !in 0 until count || kind == "none") { page(c, cur); return }
        val W = w.toFloat(); val H = h.toFloat()
        val sw = 22f * density
        when (kind) {
            "slide" -> {
                c.save(); c.translate(-dir * t * W, 0f); page(c, cur); c.restore()
                c.save(); c.translate(dir * (1f - t) * W, 0f); page(c, other); c.restore()
            }
            "fade" -> {
                page(c, cur)
                c.saveLayerAlpha(0f, 0f, W, H, (t * 255).toInt())
                page(c, other)
                c.restore()
            }
            "curl" -> if (dir > 0) curl(c, W, H, t, cur, other, x0, y0, fy, density, backTint, page) else cover(c, W, H, t, dir, cur, other, sw, page)
            else -> cover(c, W, H, t, dir, cur, other, sw, page)
        }
    }

    /**
     * Page curl that follows the finger. The corner being held is the one nearest where the finger went down
     * (top, middle or bottom of the right edge); the fold is the perpendicular bisector between that corner and the finger,
     * so holding a corner gives a diagonal curl and holding the middle gives a straight fold.
     */
    private fun curl(c: Canvas, W: Float, H: Float, t: Float, cur: Int, other: Int, x0: Float, y0: Float, fy: Float, density: Float, backTint: Int, page: (Canvas, Int) -> Unit) {
        val hc = when { y0 < H * 0.33f -> 0f; y0 > H * 0.67f -> H; else -> H / 2f }
        val cx = W; val cy = hc
        val fx = x0 - t * (x0 + W)
        var fyy = if (hc == H / 2f) H / 2f + (fy - y0) * 0.25f else fy
        fyy += (hc - fyy) * t * t
        fyy = fyy.coerceIn(0f, H)
        val dx = fx - cx; val dy = fyy - cy
        val len = kotlin.math.hypot(dx, dy)
        if (len < 2f) { page(c, cur); return }
        val nx = dx / len; val ny = dy / len
        val mx = (cx + fx) / 2f; val my = (cy + fyy) / 2f
        val px = -ny; val py = nx
        val big = 4f * (W + H)
        fun half(sign: Float) = android.graphics.Path().apply {
            moveTo(mx + px * big, my + py * big); lineTo(mx - px * big, my - py * big)
            lineTo(mx - px * big + sign * nx * big, my - py * big + sign * ny * big)
            lineTo(mx + px * big + sign * nx * big, my + py * big + sign * ny * big); close()
        }
        val sw = 26f * density
        page(c, other)
        // shadow on the page underneath, next to the fold
        c.save(); c.clipPath(half(-1f))
        paint.shader = LinearGradient(mx, my, mx - nx * sw * 1.6f, my - ny * sw * 1.6f, Color.argb(110, 0, 0, 0), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, paint); paint.shader = null; c.restore()
        // the part of the page that has not been lifted
        c.save(); c.clipPath(half(1f)); page(c, cur); c.restore()
        // the lifted part, mirrored across the fold, showing the paper back
        val a = 1f - 2f * nx * nx; val b = -2f * nx * ny; val d = 1f - 2f * ny * ny
        val mn = mx * nx + my * ny
        val m = android.graphics.Matrix()
        m.setValues(floatArrayOf(a, b, 2f * mn * nx, b, d, 2f * mn * ny, 0f, 0f, 1f))
        c.save(); c.clipPath(half(1f)); c.clipRect(0f, 0f, W, H)
        c.concat(m)
        page(c, cur)
        paint.color = backTint; c.drawRect(0f, 0f, W, H, paint)
        paint.shader = LinearGradient(mx, my, mx - nx * sw * 2.2f, my - ny * sw * 2.2f, Color.argb(95, 0, 0, 0), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, paint); paint.shader = null
        c.restore()
    }

    private fun cover(c: Canvas, W: Float, H: Float, t: Float, dir: Int, cur: Int, other: Int, sw: Float, page: (Canvas, Int) -> Unit) {
        if (dir > 0) {
            page(c, other)
            paint.color = Color.argb((60 * (1f - t)).toInt(), 0, 0, 0); c.drawRect(0f, 0f, W, H, paint)
            val x = -t * W
            c.save(); c.translate(x, 0f); page(c, cur); c.restore()
            shade(c, W + x, W + x + sw, H, 110, 0)
        } else {
            page(c, cur)
            paint.color = Color.argb((60 * (1f - t)).toInt(), 0, 0, 0); c.drawRect(0f, 0f, W, H, paint)
            val x = -(1f - t) * W
            c.save(); c.translate(x, 0f); page(c, other); c.restore()
            shade(c, W + x, W + x + sw, H, 110, 0)
        }
    }
}

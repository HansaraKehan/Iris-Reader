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

    fun draw(c: Canvas, w: Int, h: Int, p: Float, cur: Int, count: Int, kind: String, density: Float, backTint: Int, page: (Canvas, Int) -> Unit) {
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
            "curl" -> if (dir > 0) {
                val fold = W * (1f - t)
                page(c, other)
                shade(c, fold, min(W, fold + sw * 1.4f), H, 90, 0)
                c.save(); c.clipRect(0f, 0f, fold, H); page(c, cur); c.restore()
                val left = max(0f, 2f * fold - W)
                if (fold > left) {
                    c.save()
                    c.clipRect(left, 0f, fold, H)
                    c.translate(2f * fold, 0f); c.scale(-1f, 1f)
                    page(c, cur)
                    c.restore()
                    paint.color = backTint; c.drawRect(left, 0f, fold, H, paint)      // paper back, text faintly showing through
                    shade(c, max(left, fold - sw * 1.6f), fold, H, 0, 70)
                    paint.color = Color.argb(60, 0, 0, 0); c.drawRect(fold - 1.2f * density, 0f, fold, H, paint)
                }
            } else cover(c, W, H, t, dir, cur, other, sw, page)
            else -> cover(c, W, H, t, dir, cur, other, sw, page)
        }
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

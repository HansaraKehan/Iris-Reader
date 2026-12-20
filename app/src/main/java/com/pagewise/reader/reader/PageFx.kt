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
            "curl" -> curl(c, W, H, t, dir, cur, x0, y0, fy, density, backTint or (0xFF shl 24), page)
            else -> cover(c, W, H, t, dir, cur, other, sw, page)
        }
    }

    // ------------------------------------------------------------------------------------------
    // Page curl: the sheet is bent around a cylinder lying along the fold, like a real page lifted by a finger.
    // The fold leans towards the corner that is held, so the top, middle and bottom of the edge curl differently.
    // The roll geometry follows the approach used by the Liseur reader (MIT licence, github.com/chmouel/liseur).
    // ------------------------------------------------------------------------------------------
    private const val COLS = 56
    private const val ROWS = 28
    private val vx = FloatArray((COLS + 1) * (ROWS + 1) * 2)
    private val cFront = IntArray((COLS + 1) * (ROWS + 1))
    private val cBack = IntArray((COLS + 1) * (ROWS + 1))
    private val cPaper = IntArray((COLS + 1) * (ROWS + 1))
    private val cLight = IntArray((COLS + 1) * (ROWS + 1))
    private val meshPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPath = android.graphics.Path()
    private val tile: android.graphics.Bitmap = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    private const val CREASE = 0.45f
    private const val BACK_SHADE = 0.78f
    private const val PAPER_ALPHA = 0.92f
    private const val GRAB_TILT = (12.0 * Math.PI / 180.0).toFloat()
    private const val DRAG_TILT = (25.0 * Math.PI / 180.0).toFloat()
    private const val MAX_TILT = (28.0 * Math.PI / 180.0).toFloat()
    private const val PI_F = Math.PI.toFloat()

    fun radiusPx(density: Float) = 40f * density

    fun tilt(grabY: Float, dy: Float, h: Float): Float {
        if (h <= 0f) return 0f
        return (((grabY / h - 0.5f) * 2f * GRAB_TILT) + (dy / h) * DRAG_TILT).coerceIn(-MAX_TILT, MAX_TILT)
    }

    /** Travel at which the whole page has left the screen. */
    fun clearTravel(w: Float, h: Float, grabY: Float, tilt: Float, r: Float): Float {
        val cosP = kotlin.math.cos(tilt); val tanP = kotlin.math.tan(tilt)
        val overhang = max(grabY * tanP, (grabY - h) * tanP)
        val distance = (w + overhang) * cosP + 2f * r
        return cosP * (2f * distance - PI_F * r) + 1f
    }

    /** Travel of the page edge when the fold has moved [ed] pixels in from the edge. */
    fun travelForFold(ed: Float, r: Float): Float {
        if (ed <= 0f) return 0f
        return if (ed >= PI_F * r) 2f * ed - PI_F * r else ed - r * kotlin.math.sin(ed / r)
    }

    private fun edgeDistance(travel: Float, r: Float): Float {
        if (travel <= 0f) return 0f
        val half = PI_F * r
        if (travel >= half) return (half + travel) / 2f
        var lo = 0f; var hi = half
        repeat(22) { val mid = (lo + hi) / 2f; if (mid - r * kotlin.math.sin(mid / r) < travel) lo = mid else hi = mid }
        return (lo + hi) / 2f
    }

    private fun tinted(base: Int, alpha: Float, b: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        val k = b.coerceIn(0f, 1f)
        return (a shl 24) or ((((base shr 16) and 255) * k + 0.5f).toInt() shl 16) or ((((base shr 8) and 255) * k + 0.5f).toInt() shl 8) or (((base and 255) * k + 0.5f).toInt())
    }

    private var snapOwner: Any? = null
    private val snaps = HashMap<Int, android.graphics.Bitmap>()
    private fun snapshot(idx: Int, w: Int, h: Int, page: (Canvas, Int) -> Unit): android.graphics.Bitmap {
        if (snapOwner !== page) { snaps.clear(); snapOwner = page }
        if (snaps.size > 3) snaps.keys.firstOrNull { it != idx }?.let { snaps.remove(it) }
        snaps[idx]?.let { if (it.width == w && it.height == h) return it }
        val bm = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        page(Canvas(bm), idx)
        snaps[idx] = bm
        return bm
    }

    private fun curl(c: Canvas, W: Float, H: Float, t: Float, dir: Int, cur: Int, x0: Float, y0: Float, fy: Float, density: Float, paperColor: Int, page: (Canvas, Int) -> Unit) {
        val r0 = radiusPx(density)
        val grabY = y0.coerceIn(0f, H)
        val tl = tilt(grabY, fy - y0, H)
        val clear = clearTravel(W, H, grabY, tl, r0)
        val top = if (dir > 0) cur else cur - 1
        val under = if (dir > 0) cur + 1 else cur
        val travel = (if (dir > 0) t else 1f - t) * clear
        page(c, under)
        if (travel <= 0.5f) { c.drawBitmap(snapshot(top, W.toInt(), H.toInt(), page), 0f, 0f, null); return }
        if (travel >= clear - 1f) return
        val bm = snapshot(top, W.toInt(), H.toInt(), page)

        val progress = (travel / W).coerceIn(0f, 1f)
        val r = r0 * (1f + 1.2f * kotlin.math.sin(PI_F * progress))
        val ramp = min(1f, travel / (0.25f * W))
        val phi = tl * ramp
        val cosP = kotlin.math.cos(phi); val sinP = kotlin.math.sin(phi)
        val ed = edgeDistance(travel / cosP, r)
        val foldU = W - ed / cosP
        val half = PI_F * r
        val quarter = half / 2f
        val edgeTheta = ed / r
        val lift = min(1f, edgeTheta / (PI_F / 2f))
        val silhouette = r * kotlin.math.sin(min(edgeTheta, PI_F / 2f))

        var i = 0
        for (row in 0..ROWS) {
            val y = H * row / ROWS
            for (col in 0..COLS) {
                val u = W * col / COLS
                val d = (u - foldU) * cosP + (y - grabY) * sinP
                var u2 = u; var y2 = y; var theta = 0f
                if (d > 0f) {
                    theta = d / r
                    val shift = if (theta < PI_F) r * kotlin.math.sin(theta) - d else half - 2f * d
                    u2 = u + cosP * shift; y2 = y + sinP * shift
                    y2 += (y2 - grabY) * (r * (1f - kotlin.math.cos(min(theta, PI_F)))) / (W * 5f)
                }
                vx[i * 2] = u2; vx[i * 2 + 1] = y2
                val onFront = d <= quarter
                cFront[i] = if (onFront) tinted(Color.WHITE, 1f, 1f - CREASE * (1f - kotlin.math.cos(theta))) else 0
                cBack[i] = if (onFront) 0 else Color.WHITE
                cPaper[i] = if (onFront) 0 else {
                    val over = min(1f, (theta - PI_F / 2f) / (PI_F / 2f))
                    tinted(paperColor, PAPER_ALPHA, BACK_SHADE + (1f - BACK_SHADE) * over)
                }
                val ridge = kotlin.math.sin(theta.coerceIn(0f, PI_F))
                cLight[i] = tinted(Color.WHITE, 0.12f * ridge * ridge, 1f)
                i++
            }
        }
        // soft shadow cast on the page underneath
        val nx = cosP; val ny = sinP
        val reach = silhouette + r * 0.6f
        if (lift > 0f && reach > 0f) {
            val sx = foldU + nx * silhouette; val sy = grabY + ny * silhouette
            val diag = W + H
            val tx = -ny; val ty = nx
            shadowPath.rewind()
            shadowPath.moveTo(sx + tx * diag, sy + ty * diag); shadowPath.lineTo(sx - tx * diag, sy - ty * diag)
            shadowPath.lineTo(sx - tx * diag + nx * reach, sy - ty * diag + ny * reach)
            shadowPath.lineTo(sx + tx * diag + nx * reach, sy + ty * diag + ny * reach); shadowPath.close()
            shadowPaint.shader = LinearGradient(sx, sy, sx + nx * reach, sy + ny * reach, Color.argb((0.30f * lift * 255).toInt(), 0, 0, 0), 0, Shader.TileMode.CLAMP)
            c.drawPath(shadowPath, shadowPaint); shadowPaint.shader = null
        }
        c.drawBitmapMesh(bm, COLS, ROWS, vx, 0, cFront, 0, meshPaint)
        c.drawBitmapMesh(bm, COLS, ROWS, vx, 0, cBack, 0, meshPaint)
        c.drawBitmapMesh(tile, COLS, ROWS, vx, 0, cPaper, 0, meshPaint)
        c.drawBitmapMesh(tile, COLS, ROWS, vx, 0, cLight, 0, meshPaint)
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

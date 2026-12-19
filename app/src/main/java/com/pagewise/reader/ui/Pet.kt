package com.pagewise.reader.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import com.pagewise.reader.data.Mood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

val PET_KINDS = listOf("cat", "dog", "bunny", "panda")

private class Skin(val base: Color, val light: Color, val dark: Color, val ear: Color, val inner: Color, val limb: Color)

private fun skin(kind: String) = when (kind) {
    "dog" -> Skin(Color(0xFFD9A066), Color(0xFFF3CFA3), Color(0xFF9C6431), Color(0xFF8A5528), Color(0xFFE9B48C), Color(0xFFCB9158))
    "bunny" -> Skin(Color(0xFFF6F1F8), Color(0xFFFFFFFF), Color(0xFFC4B8D0), Color(0xFFF6F1F8), Color(0xFFFFB7CC), Color(0xFFF0E9F4))
    "panda" -> Skin(Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFC9CCD2), Color(0xFF2B2D33), Color(0xFF4A4D55), Color(0xFF2B2D33))
    else -> Skin(Color(0xFFF4A860), Color(0xFFFFD6A5), Color(0xFFC26A22), Color(0xFFF4A860), Color(0xFFFFB3B8), Color(0xFFF4A860))
}

/** A glossy ball: highlight up-left, dark rim down-right. This is what makes everything read as 3D. */
private fun DrawScope.ball(c: Offset, rx: Float, ry: Float, light: Color, base: Color, dark: Color) {
    val r = max(rx, ry)
    val brush = Brush.radialGradient(
        colorStops = arrayOf(0f to light, 0.45f to base, 1f to dark),
        center = Offset(c.x - rx * 0.32f, c.y - ry * 0.38f),
        radius = r * 1.55f,
    )
    drawOval(brush, topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2, ry * 2))
}

private fun DrawScope.sparkle(c: Offset, r: Float, color: Color, a: Float) {
    val p = Path().apply {
        moveTo(c.x, c.y - r); quadraticTo(c.x, c.y, c.x + r, c.y); quadraticTo(c.x, c.y, c.x, c.y + r)
        quadraticTo(c.x, c.y, c.x - r, c.y); quadraticTo(c.x, c.y, c.x, c.y - r); close()
    }
    drawPath(p, color.copy(alpha = a.coerceIn(0f, 1f)))
}

/**
 * Pet with shaded, glossy 3D-style body parts and small animations:
 * ecstatic = jumps with squash and stretch and throws sparkles, happy = waves and wags,
 * neutral = breathes and blinks, sad = slumps with drooping ears and a falling tear.
 */
@Composable
fun Pet(kind: String, mood: Mood, size: Dp, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "pet")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val slow by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(6600, easing = LinearEasing), RepeatMode.Restart), label = "s")
    Canvas(modifier.size(size)) { drawPet(kind, mood, t, slow) }
}

private fun DrawScope.drawPet(kind: String, mood: Mood, t: Float, slow: Float) {
    val u = size.minDimension / 100f
    val sk = skin(kind)
    val ph = (t * 2 * PI).toFloat()
    val s = sin(ph)
    val hop = if (mood == Mood.ECSTATIC) abs(sin(ph)) else 0f           // 0 on the ground, 1 at the top
    val dy = when (mood) {
        Mood.ECSTATIC -> -hop * 13f * u
        Mood.HAPPY -> -abs(s) * 2f * u
        Mood.NEUTRAL -> 0f
        Mood.SAD -> 3.5f * u
    }
    val sx = when (mood) { Mood.ECSTATIC -> 1f + (1f - hop) * 0.06f - hop * 0.05f; Mood.NEUTRAL -> 1f + 0.012f * s; else -> 1f }
    val sy = when (mood) { Mood.ECSTATIC -> 1f - (1f - hop) * 0.07f + hop * 0.06f; Mood.NEUTRAL -> 1f - 0.012f * s; else -> 1f }
    val blink = slow in 0.46f..0.49f || slow in 0.9f..0.93f

    // ground shadow shrinks while the pet is in the air
    val shW = 30f * u * (1f - hop * 0.35f)
    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent), Offset(50f * u, 93f * u), shW),
        topLeft = Offset(50f * u - shW, 93f * u - 5f * u), size = Size(shW * 2, 10f * u),
    )

    scale(sx, sy, pivot = Offset(50f * u, 92f * u)) {
        val by = 72f * u + dy * 0.6f      // body centre
        val hy = 44f * u + dy             // head centre

        // tail
        val tailSwing = when (mood) { Mood.HAPPY -> s * 0.5f; Mood.ECSTATIC -> s * 0.7f; Mood.SAD -> -0.15f; else -> s * 0.12f }
        when (kind) {
            "cat", "dog" -> rotate(Math.toDegrees(tailSwing.toDouble()).toFloat(), pivot = Offset(72f * u, by + 6f * u)) {
                val p = Path().apply {
                    moveTo(72f * u, by + 6f * u)
                    cubicTo(90f * u, by + 4f * u, 94f * u, by - 14f * u, if (kind == "cat") 86f * u else 84f * u, by - (if (kind == "cat") 24f else 12f) * u)
                }
                drawPath(p, sk.dark, style = Stroke(9f * u, cap = StrokeCap.Round))
                drawPath(p, sk.base, style = Stroke(6.5f * u, cap = StrokeCap.Round))
            }
            "bunny" -> ball(Offset(76f * u, by + 8f * u), 7f * u, 7f * u, Color.White, sk.base, sk.dark)
            else -> ball(Offset(75f * u, by + 8f * u), 6f * u, 6f * u, Color(0xFF55585F), sk.ear, Color.Black)
        }

        // legs / feet
        val footC = if (kind == "panda") sk.limb else sk.base
        ball(Offset(38f * u, 88f * u + dy * 0.1f), 10f * u, 6.5f * u, if (kind == "panda") Color(0xFF55585F) else sk.light, footC, if (kind == "panda") Color.Black else sk.dark)
        ball(Offset(62f * u, 88f * u + dy * 0.1f), 10f * u, 6.5f * u, if (kind == "panda") Color(0xFF55585F) else sk.light, footC, if (kind == "panda") Color.Black else sk.dark)

        // body + belly
        ball(Offset(50f * u, by), 25f * u, 22f * u, sk.light, sk.base, sk.dark)
        drawOval(
            Brush.radialGradient(listOf(Color.White.copy(alpha = if (kind == "bunny") 0.9f else 0.6f), Color.Transparent), Offset(50f * u, by + 3f * u), 15f * u),
            topLeft = Offset(50f * u - 14f * u, by - 10f * u), size = Size(28f * u, 26f * u),
        )

        // arms (behind head, in front of body)
        val armBase = if (kind == "panda") sk.limb else sk.base
        val armLight = if (kind == "panda") Color(0xFF55585F) else sk.light
        val armDark = if (kind == "panda") Color.Black else sk.dark
        val rAngle = when (mood) { Mood.ECSTATIC -> -150f + 25f * s; Mood.HAPPY -> -125f + 30f * s; Mood.SAD -> -12f; else -> -18f }
        val lAngle = when (mood) { Mood.ECSTATIC -> 150f - 25f * s; Mood.SAD -> 12f; else -> 18f }
        val shoulderY = by - 8f * u
        rotate(rAngle, pivot = Offset(72f * u, shoulderY)) { ball(Offset(76f * u, shoulderY + 12f * u), 6.5f * u, 12f * u, armLight, armBase, armDark) }
        rotate(lAngle, pivot = Offset(28f * u, shoulderY)) { ball(Offset(24f * u, shoulderY + 12f * u), 6.5f * u, 12f * u, armLight, armBase, armDark) }

        // ears sit behind the head
        val wig = if (mood == Mood.HAPPY || mood == Mood.ECSTATIC) s * 5f else 0f
        val droop = if (mood == Mood.SAD) 1f else 0f
        when (kind) {
            "cat" -> {
                for (side in listOf(-1, 1)) {
                    val cx = 50f * u + side * 17f * u
                    rotate(side * (4f + wig - droop * 14f), pivot = Offset(cx, hy - 10f * u)) {
                        val p = Path().apply { moveTo(cx - 10f * u, hy - 12f * u); lineTo(cx + side * 2f * u, hy - 36f * u + droop * 8f * u); lineTo(cx + 10f * u, hy - 12f * u); close() }
                        drawPath(p, Brush.linearGradient(listOf(sk.light, sk.base, sk.dark), Offset(cx - 10f * u, hy - 36f * u), Offset(cx + 10f * u, hy - 10f * u)))
                        val q = Path().apply { moveTo(cx - 5f * u, hy - 14f * u); lineTo(cx + side * 1.5f * u, hy - 29f * u + droop * 6f * u); lineTo(cx + 5f * u, hy - 14f * u); close() }
                        drawPath(q, sk.inner)
                    }
                }
            }
            "dog" -> {
                for (side in listOf(-1, 1)) {
                    val cx = 50f * u + side * 24f * u
                    rotate(side * (10f + wig * 1.3f - droop * 8f), pivot = Offset(cx, hy - 14f * u)) {
                        ball(Offset(cx + side * 3f * u, hy - 3f * u + droop * 3f * u), 8f * u, 15f * u, Color(0xFFB57842), sk.ear, Color(0xFF55321A))
                    }
                }
            }
            "bunny" -> {
                for (side in listOf(-1, 1)) {
                    val cx = 50f * u + side * 11f * u
                    val tilt = side * (6f + wig * 0.8f) + if (droop > 0) side * 28f else 0f
                    rotate(tilt, pivot = Offset(cx, hy - 14f * u)) {
                        val top = hy - 46f * u + droop * 10f * u
                        ball(Offset(cx, (top + hy - 10f * u) / 2f), 7.5f * u, (hy - 10f * u - top) / 2f, Color.White, sk.base, sk.dark)
                        ball(Offset(cx, (top + hy - 10f * u) / 2f + 2f * u), 3.8f * u, (hy - 10f * u - top) / 2f - 5f * u, Color(0xFFFFD3E0), sk.inner, Color(0xFFE88BAA))
                    }
                }
            }
            else -> {
                for (side in listOf(-1, 1)) {
                    ball(Offset(50f * u + side * 20f * u, hy - 17f * u + droop * 3f * u), 8f * u, 8f * u, Color(0xFF5A5D66), sk.ear, Color.Black)
                }
            }
        }

        // head
        val tilt = if (mood == Mood.SAD) 5f else if (mood == Mood.HAPPY) s * 2f else 0f
        rotate(tilt, pivot = Offset(50f * u, hy + 18f * u)) {
            ball(Offset(50f * u, hy), 26f * u, 23f * u, sk.light, sk.base, sk.dark)

            // panda eye patches / dog muzzle / cat stripes
            when (kind) {
                "panda" -> for (side in listOf(-1, 1)) {
                    rotate(side * -22f, pivot = Offset(50f * u + side * 11f * u, hy - 1f * u)) {
                        ball(Offset(50f * u + side * 11f * u, hy - 1f * u), 6.5f * u, 8.5f * u, Color(0xFF55585F), sk.ear, Color.Black)
                    }
                }
                "cat" -> for (i in -1..1) drawLine(sk.dark.copy(alpha = 0.75f), Offset(50f * u + i * 5f * u, hy - 22f * u), Offset(50f * u + i * 4.2f * u, hy - 14f * u), 2.2f * u, StrokeCap.Round)
                "dog" -> {
                    ball(Offset(50f * u, hy + 9f * u), 13f * u, 10f * u, Color(0xFFFFF1DE), Color(0xFFF7DDBB), Color(0xFFD9B488))
                    ball(Offset(33f * u, hy - 6f * u), 6f * u, 7.5f * u, Color(0xFFB57842), sk.ear, Color(0xFF55321A))
                }
            }
            if (kind == "bunny" || kind == "cat" || kind == "panda") {
                ball(Offset(50f * u, hy + 9f * u), 11f * u, 8f * u, Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.55f), Color.Transparent)
            }

            // eyes
            val eyeY = hy - 1f * u
            for (side in listOf(-1, 1)) {
                val ex = 50f * u + side * 11f * u
                when {
                    mood == Mood.ECSTATIC || blink -> {
                        val p = Path().apply {
                            if (mood == Mood.ECSTATIC) { moveTo(ex - 5f * u, eyeY + 2f * u); quadraticTo(ex, eyeY - 6f * u, ex + 5f * u, eyeY + 2f * u) }
                            else { moveTo(ex - 5f * u, eyeY); quadraticTo(ex, eyeY + 3f * u, ex + 5f * u, eyeY) }
                        }
                        drawPath(p, Color(0xFF22201F), style = Stroke(2.6f * u, cap = StrokeCap.Round))
                    }
                    else -> {
                        val ry = if (mood == Mood.SAD) 6.8f * u else 6f * u
                        ball(Offset(ex, eyeY), 5.2f * u, ry, Color(0xFF55545A), Color(0xFF1C1A1D), Color.Black)
                        drawCircle(Color.White, 1.9f * u, Offset(ex - 1.6f * u, eyeY - 2.2f * u))
                        drawCircle(Color.White.copy(alpha = 0.8f), 0.9f * u, Offset(ex + 1.8f * u, eyeY + 1.8f * u))
                        if (mood == Mood.SAD) drawLine(Color(0xFF22201F), Offset(ex - side * 6f * u, eyeY - 9f * u + 3.4f * u * side * -1f), Offset(ex + side * 5f * u, eyeY - 10f * u - 3f * u * side * -1f), 2f * u, StrokeCap.Round)
                    }
                }
            }
            // cheeks
            for (side in listOf(-1, 1)) {
                drawOval(
                    Brush.radialGradient(listOf(Color(0xFFFF7E9D).copy(alpha = if (mood == Mood.SAD) 0.25f else 0.55f), Color.Transparent), Offset(50f * u + side * 19f * u, hy + 7f * u), 6.5f * u),
                    topLeft = Offset(50f * u + side * 19f * u - 6.5f * u, hy + 7f * u - 4.5f * u), size = Size(13f * u, 9f * u),
                )
            }
            // nose + mouth
            val nY = hy + 6f * u
            ball(Offset(50f * u, nY), 3.4f * u, 2.6f * u, Color(0xFF6B5A5E), if (kind == "cat") Color(0xFFFF8FA3) else Color(0xFF2A2528), Color(0xFF120F11))
            val mouth = Path()
            when (mood) {
                Mood.ECSTATIC -> {
                    mouth.moveTo(43f * u, nY + 4f * u); mouth.quadraticTo(50f * u, nY + 15f * u, 57f * u, nY + 4f * u); mouth.close()
                    drawPath(mouth, Color(0xFF7A1F2B))
                    drawOval(Color(0xFFFF8FA3), Offset(46f * u, nY + 8f * u), Size(8f * u, 4.5f * u))
                }
                Mood.HAPPY -> {
                    mouth.moveTo(44f * u, nY + 4.5f * u); mouth.quadraticTo(47f * u, nY + 9f * u, 50f * u, nY + 4f * u); mouth.quadraticTo(53f * u, nY + 9f * u, 56f * u, nY + 4.5f * u)
                    drawPath(mouth, Color(0xFF2A2528), style = Stroke(1.9f * u, cap = StrokeCap.Round))
                }
                Mood.NEUTRAL -> drawLine(Color(0xFF2A2528), Offset(46.5f * u, nY + 6f * u), Offset(53.5f * u, nY + 6f * u), 1.9f * u, StrokeCap.Round)
                Mood.SAD -> {
                    mouth.moveTo(44.5f * u, nY + 9f * u); mouth.quadraticTo(50f * u, nY + 3.5f * u, 55.5f * u, nY + 9f * u)
                    drawPath(mouth, Color(0xFF2A2528), style = Stroke(1.9f * u, cap = StrokeCap.Round))
                }
            }
        }

        // extras: sparkles for ecstatic, a tear for sad
        if (mood == Mood.ECSTATIC) {
            for (i in 0 until 4) {
                val a = ((t + i * 0.25f) % 1f)
                val ang = (i * 90f + 45f) * (PI / 180f).toFloat()
                val rad = (26f + 12f * a) * u
                sparkle(Offset(50f * u + kotlin.math.cos(ang) * rad, hy - 6f * u + kotlin.math.sin(ang) * rad * 0.8f), (2.5f + 3.5f * (1f - a)) * u, Gold, 1f - a)
            }
        }
        if (mood == Mood.SAD) {
            val a = (t * 1f) % 1f
            val ty = hy + 6f * u + a * 22f * u
            val p = Path().apply {
                moveTo(39f * u, ty - 3.5f * u); quadraticTo(36.2f * u, ty + 1f * u, 39f * u, ty + 2.4f * u); quadraticTo(41.8f * u, ty + 1f * u, 39f * u, ty - 3.5f * u); close()
            }
            drawPath(p, Color(0xFF6EC1FF).copy(alpha = (1f - a * 0.7f)))
        }
    }
}

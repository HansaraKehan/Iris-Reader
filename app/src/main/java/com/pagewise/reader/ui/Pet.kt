package com.pagewise.reader.ui

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pagewise.reader.data.Mood

val PET_KINDS = listOf("cat", "dog", "bunny", "panda")

/** A little pet drawn with vector shapes; its face follows [mood]. */
@Composable
fun Pet(kind: String, mood: Mood, size: Dp = 110.dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "pet")
    val speed = when (mood) { Mood.ECSTATIC -> 380; Mood.HAPPY -> 650; Mood.NEUTRAL -> 1100; Mood.SAD -> 1800 }
    val amp = when (mood) { Mood.ECSTATIC -> 7f; Mood.HAPPY -> 4f; Mood.NEUTRAL -> 2f; Mood.SAD -> 1f }
    val bob by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(speed, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob"
    )
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 100f
        translate(0f, -bob * amp * k) {
            drawPet(kind, mood, k)
        }
    }
}

private fun DrawScope.drawPet(kind: String, mood: Mood, k: Float) {
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    fun sz(w: Float, h: Float) = Size(w * k, h * k)
    val fur = when (kind) {
        "cat" -> Color(0xFFF4A259)
        "dog" -> Color(0xFFD9A066)
        "bunny" -> Color(0xFFF7E9EC)
        else -> Color(0xFFFFFFFF)
    }
    val dark = Color(0xFF3A2E2A)
    val pink = Color(0xFFFFB7C5)
    val line = if (kind == "panda") Color.White else dark

    // ears (behind the head)
    when (kind) {
        "cat" -> {
            for (s in listOf(-1f, 1f)) {
                val p = Path().apply {
                    moveTo(50f * k + s * 28f * k, 38f * k); lineTo(50f * k + s * 20f * k, 8f * k); lineTo(50f * k + s * 4f * k, 28f * k); close()
                }
                drawPath(p, fur)
                val q = Path().apply {
                    moveTo(50f * k + s * 24f * k, 33f * k); lineTo(50f * k + s * 19f * k, 15f * k); lineTo(50f * k + s * 9f * k, 28f * k); close()
                }
                drawPath(q, pink)
            }
        }
        "dog" -> {
            drawOval(Color(0xFF8B5E3C), o(8f, 26f), sz(22f, 40f))
            drawOval(Color(0xFF8B5E3C), o(70f, 26f), sz(22f, 40f))
        }
        "bunny" -> {
            for (x in listOf(27f, 57f)) {
                drawOval(fur, o(x, -2f), sz(16f, 44f))
                drawOval(pink, o(x + 4f, 6f), sz(8f, 30f))
            }
        }
        else -> {
            drawCircle(dark, 11f * k, o(24f, 32f))
            drawCircle(dark, 11f * k, o(76f, 32f))
        }
    }

    // head
    drawCircle(fur, 33f * k, o(50f, 60f))
    if (kind == "dog") drawOval(Color(0xFFF2D7B0), o(33f, 62f), sz(34f, 28f))
    if (kind == "panda") {
        drawOval(dark, o(27f, 50f), sz(18f, 22f))
        drawOval(dark, o(55f, 50f), sz(18f, 22f))
    }

    // eyes
    val ey = 58f
    for (x in listOf(37f, 63f)) {
        when (mood) {
            Mood.ECSTATIC, Mood.HAPPY -> {
                val p = Path().apply {
                    moveTo((x - 5f) * k, (ey + 2f) * k)
                    quadraticTo(x * k, (ey - 7f) * k, (x + 5f) * k, (ey + 2f) * k)
                }
                drawPath(p, line, style = Stroke(3f * k, cap = StrokeCap.Round))
            }
            Mood.NEUTRAL -> drawCircle(line, 3.4f * k, o(x, ey))
            Mood.SAD -> {
                drawCircle(line, 3.4f * k, o(x, ey + 1f))
                // worried brows
                val dir = if (x < 50f) 1f else -1f
                drawLine(line, o(x - 6f * dir, ey - 9f), o(x + 6f * dir, ey - 12f), 2.4f * k, StrokeCap.Round)
                // tear
                val tear = Path().apply {
                    moveTo(x * k, (ey + 6f) * k)
                    quadraticTo((x + 3.2f) * k, (ey + 12f) * k, x * k, (ey + 15f) * k)
                    quadraticTo((x - 3.2f) * k, (ey + 12f) * k, x * k, (ey + 6f) * k)
                }
                if (x > 50f) drawPath(tear, Color(0xFF6EC1FF))
            }
        }
    }

    // nose + mouth
    if (kind == "cat" || kind == "dog") drawOval(dark, o(46f, 66f), sz(8f, 5.5f)) else drawCircle(pink, 2.6f * k, o(50f, 67f))
    val my = 73f
    when (mood) {
        Mood.ECSTATIC -> {
            val p = Path().apply {
                moveTo(41f * k, my * k)
                quadraticTo(50f * k, (my + 15f) * k, 59f * k, my * k)
                close()
            }
            drawPath(p, Color(0xFF7A2E3A))
            drawOval(pink, o(45.5f, my + 5f), sz(9f, 5f))
        }
        Mood.HAPPY -> {
            val p = Path().apply { moveTo(42f * k, my * k); quadraticTo(50f * k, (my + 9f) * k, 58f * k, my * k) }
            drawPath(p, line, style = Stroke(2.6f * k, cap = StrokeCap.Round))
        }
        Mood.NEUTRAL -> drawLine(line, o(44f, my + 2f), o(56f, my + 2f), 2.6f * k, StrokeCap.Round)
        Mood.SAD -> {
            val p = Path().apply { moveTo(42f * k, (my + 6f) * k); quadraticTo(50f * k, (my - 3f) * k, 58f * k, (my + 6f) * k) }
            drawPath(p, line, style = Stroke(2.6f * k, cap = StrokeCap.Round))
        }
    }
    // blush
    if (mood == Mood.HAPPY || mood == Mood.ECSTATIC) {
        drawCircle(Color(0x66FF7A8A), 5.5f * k, o(30f, 70f))
        drawCircle(Color(0x66FF7A8A), 5.5f * k, o(70f, 70f))
    }
}

package com.pagewise.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.data.Stats

enum class Tier(val label: String, val light: Color, val base: Color, val dark: Color, val face1: Color, val face2: Color) {
    BRONZE("Bronze", Color(0xFFFFD2A8), Color(0xFFE0833A), Color(0xFF8A3E12), Color(0xFF6A2A0A), Color(0xFFD9722B)),
    SILVER("Silver", Color(0xFFFFFFFF), Color(0xFFCFE0F2), Color(0xFF7C93AE), Color(0xFF3F5F86), Color(0xFFA9C8E8)),
    GOLD("Gold", Color(0xFFFFF4C2), Color(0xFFFFCB3D), Color(0xFFB27408), Color(0xFF8A5200), Color(0xFFF2B01E)),
    PLATINUM("Platinum", Color(0xFFF6F0FF), Color(0xFFC2A8FF), Color(0xFF5A3FD0), Color(0xFF2B1A86), Color(0xFF8F6CFF)),
}

data class Badge(val icon: ImageVector, val name: String, val desc: String, val progress: Float, val group: String, val tier: Tier) {
    val earned get() = progress >= 1f
}

fun badgesFor(s: Stats): List<Badge> {
    val hours = s.totalSec / 3600f
    val time = listOf(
        Triple(1, Icons.Outlined.Spa, Tier.BRONZE to "First Hour"),
        Triple(5, Icons.Outlined.AutoStories, Tier.BRONZE to "Page Turner"),
        Triple(10, Icons.Outlined.Timer, Tier.SILVER to "Ten Hours"),
        Triple(25, Icons.Outlined.Schedule, Tier.SILVER to "Bookworm"),
        Triple(50, Icons.Outlined.WorkspacePremium, Tier.GOLD to "Deep Reader"),
        Triple(100, Icons.Outlined.Diamond, Tier.PLATINUM to "Library Legend"),
    ).map { (h, ic, tn) -> Badge(ic, tn.second, "Read for $h hour${if (h > 1) "s" else ""} in total", hours / h, "Reading time", tn.first) }
    val cons = listOf(
        Triple(3, Icons.Outlined.Bolt, Tier.BRONZE to "Warming Up"),
        Triple(7, Icons.Outlined.LocalFireDepartment, Tier.SILVER to "Week Warrior"),
        Triple(14, Icons.Outlined.Nightlight, Tier.SILVER to "Fortnight Focus"),
        Triple(30, Icons.Outlined.EmojiEvents, Tier.GOLD to "Month Master"),
        Triple(60, Icons.Outlined.MilitaryTech, Tier.GOLD to "Unstoppable"),
        Triple(100, Icons.Outlined.Star, Tier.PLATINUM to "Centurion"),
    ).map { (d, ic, tn) -> Badge(ic, tn.second, "Reach a $d-day reading streak", s.bestStreak.toFloat() / d, "Consistency", tn.first) }
    val more = listOf(
        Badge(Icons.Outlined.DoneAll, "Finisher", "Finish your first book", s.finishedBooks / 1f, "Milestones", Tier.BRONZE),
        Badge(Icons.Outlined.DoneAll, "Shelf Cleaner", "Finish 5 books", s.finishedBooks / 5f, "Milestones", Tier.GOLD),
        Badge(Icons.Outlined.Translate, "Curious Mind", "Look up 25 words", s.wordCount / 25f, "Milestones", Tier.SILVER),
        Badge(Icons.Outlined.Translate, "Lexicon", "Look up 150 words", s.wordCount / 150f, "Milestones", Tier.GOLD),
    )
    return time + cons + more
}

private fun shapePath(group: String, cx: Float, cy: Float, r: Float): androidx.compose.ui.graphics.Path {
    val p = androidx.compose.ui.graphics.Path()
    val n = 180
    for (i in 0..n) {
        val th = (i.toFloat() / n) * 2f * Math.PI.toFloat() - Math.PI.toFloat() / 2f
        val k = when (group) {
            "Consistency" -> {                       // rounded hexagon
                val sector = Math.PI.toFloat() / 3f
                val a = ((th + Math.PI.toFloat() / 2f) % sector) - sector / 2f
                (Math.cos((sector / 2f).toDouble()) / Math.cos(a.toDouble())).toFloat() * 1.02f
            }
            "Milestones" -> 0.9f + 0.1f * Math.abs(Math.cos(th * 8.0)).toFloat()     // sixteen-point burst
            else -> 0.955f + 0.045f * Math.cos(th * 14.0).toFloat()                   // scalloped coin
        }
        val x = cx + r * k * Math.cos(th.toDouble()).toFloat()
        val y = cy + r * k * Math.sin(th.toDouble()).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

/** A metal medal: sweep-lit rim, deep coloured face, gloss and a stamped icon. Shape depends on the badge group. */
@Composable
fun Medal(b: Badge, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val locked = !b.earned
    val t = b.tier
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val r = this.size.minDimension / 2 * 0.9f
            val wash = Color(0xFF8A8F98)
            fun tone(x: Color) = if (locked) androidx.compose.ui.graphics.lerp(x, wash, 0.5f) else x
            val rimColors = listOf(t.light, t.base, t.dark, t.base, t.light, t.base, t.dark, t.light).map { tone(it) }
            if (!locked) drawCircle(Brush.radialGradient(listOf(t.base.copy(alpha = 0.38f), Color.Transparent), c, r * 1.12f), r * 1.12f, c)
            val shape = shapePath(b.group, c.x, c.y, r)
            // shadow
            drawPath(shapePath(b.group, c.x, c.y + r * 0.05f, r), Color.Black.copy(alpha = 0.28f))
            drawPath(shape, Brush.sweepGradient(rimColors, c))
            // bevel: a darker band just inside the rim
            drawPath(shapePath(b.group, c.x, c.y, r * 0.88f), Brush.linearGradient(listOf(tone(t.dark), tone(t.light)), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)))
            val fr = r * 0.74f
            val f1 = tone(t.face1)
            val f2 = tone(t.face2)
            drawCircle(Brush.radialGradient(listOf(f2, f1), Offset(c.x - fr * 0.3f, c.y - fr * 0.4f), fr * 1.5f), fr, c)
            // cut-gem facets: eight triangles around the centre, alternately lit and shaded, with a bright table in the middle
            for (k in 0 until 8) {
                val a0 = k * Math.PI / 4 - Math.PI / 8; val a1 = a0 + Math.PI / 4
                val tri = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + fr * 0.97f * Math.cos(a0).toFloat(), c.y + fr * 0.97f * Math.sin(a0).toFloat())
                    lineTo(c.x + fr * 0.97f * Math.cos(a1).toFloat(), c.y + fr * 0.97f * Math.sin(a1).toFloat()); close()
                }
                drawPath(tri, if (k % 2 == 0) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.16f))
            }
            val table = androidx.compose.ui.graphics.Path().apply {
                for (k in 0 until 8) {
                    val an = k * Math.PI / 4 - Math.PI / 8
                    val x = c.x + fr * 0.5f * Math.cos(an).toFloat(); val y = c.y + fr * 0.5f * Math.sin(an).toFloat()
                    if (k == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(table, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.04f)), Offset(c.x - fr * 0.5f, c.y - fr * 0.5f), Offset(c.x + fr * 0.5f, c.y + fr * 0.5f)))
            drawPath(table, Color.White.copy(alpha = 0.35f), style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.012f))
            val ring = t.light.copy(alpha = if (locked) 0.35f else 0.8f)
            drawCircle(ring, fr * 0.93f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.025f))
            drawCircle(ring.copy(alpha = ring.alpha * 0.4f), fr * 0.8f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.015f))
            // gloss
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (locked) 0.12f else 0.32f), Color.Transparent), Offset(c.x - fr * 0.35f, c.y - fr * 0.6f), fr * 0.9f), fr, c)
            // sparkle on the two top tiers
            if (!locked && (t == Tier.GOLD || t == Tier.PLATINUM)) {
                val sp = Offset(c.x + r * 0.62f, c.y - r * 0.66f); val q = r * 0.2f
                val star = androidx.compose.ui.graphics.Path().apply {
                    moveTo(sp.x, sp.y - q); quadraticBezierTo(sp.x, sp.y, sp.x + q, sp.y); quadraticBezierTo(sp.x, sp.y, sp.x, sp.y + q)
                    quadraticBezierTo(sp.x, sp.y, sp.x - q, sp.y); quadraticBezierTo(sp.x, sp.y, sp.x, sp.y - q); close()
                }
                drawPath(star, Color.White.copy(alpha = 0.95f))
            }
        }
        val isz = size * 0.38f
        if (!locked) Icon(b.icon, null, tint = Color.Black.copy(alpha = 0.35f), modifier = Modifier.size(isz).padding(top = 2.dp))
        Icon(b.icon, null, tint = if (locked) Color.White.copy(alpha = 0.55f) else Color.White, modifier = Modifier.size(isz))
        if (locked) Box(
            Modifier.align(Alignment.BottomEnd).size(size * 0.3f).background(Color(0xFF3B4049), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Lock, "Locked", tint = Color.White, modifier = Modifier.size(size * 0.17f)) }
    }
}

@Composable
fun BadgesSection(s: Stats) {
    val all = badgesFor(s)
    var detail by remember { mutableStateOf<Badge?>(null) }
    detail?.let { BadgeDialog(it) { detail = null } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Badges", Modifier.weight(1f))
            Text("${all.count { it.earned }} of ${all.size}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        // earned first, then the closest ones to unlock
        val sorted = all.sortedWith(compareByDescending<Badge> { it.earned }.thenByDescending { it.progress })
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(sorted) { b ->
                Column(Modifier.width(98.dp).clickable { detail = b }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Medal(b, 68.dp)
                    Text(
                        b.name, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                        color = if (b.earned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (b.earned) Text(b.tier.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    else {
                        LinearProgressIndicator(
                            progress = { b.progress.coerceIn(0f, 1f) }, modifier = Modifier.width(64.dp).padding(top = 4.dp),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        Text(b.desc, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeDialog(b: Badge, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Medal(b, 150.dp)
                Text(b.name, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, modifier = Modifier.padding(top = 8.dp))
                Text(
                    if (b.earned) "${b.tier.label}  ·  Unlocked" else "${b.tier.label}  ·  Locked",
                    color = if (b.earned) cs.primary else cs.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                )
                Text("To earn it", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Text(b.desc, fontSize = 16.sp, textAlign = TextAlign.Center)
                if (!b.earned) {
                    LinearProgressIndicator(progress = { b.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), trackColor = cs.surfaceContainerHighest)
                    Text("${(b.progress.coerceIn(0f, 1f) * 100).toInt()}% there", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    }
}

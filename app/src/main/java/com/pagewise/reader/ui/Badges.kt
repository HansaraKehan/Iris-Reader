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

enum class Tier(val label: String, val light: Color, val base: Color, val dark: Color) {
    BRONZE("Bronze", Color(0xFFF0B27A), Color(0xFFCD7F32), Color(0xFF8A4F1B)),
    SILVER("Silver", Color(0xFFF4F6F8), Color(0xFFB8C0C9), Color(0xFF7C8793)),
    GOLD("Gold", Color(0xFFFFE08A), Color(0xFFF2B72E), Color(0xFFB07A00)),
    PLATINUM("Platinum", Color(0xFFE3F6FF), Color(0xFF7FD3F0), Color(0xFF3A8FB0)),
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

/** A medal drawn with gradients so it looks like a raised coin, with the badge icon stamped on it. */
@Composable
fun Medal(b: Badge, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val locked = !b.earned
    val t = b.tier
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val r = this.size.minDimension / 2 * 0.94f
            val rimA = if (locked) Color(0xFFB9BDC4) else t.light
            val rimB = if (locked) Color(0xFF8A9099) else t.dark
            // soft drop shadow
            drawCircle(Color.Black.copy(alpha = 0.18f), r, c + Offset(0f, r * 0.08f))
            // rim
            drawCircle(Brush.linearGradient(listOf(rimA, rimB), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r, c)
            // face
            val fl = if (locked) Color(0xFFE3E5E9) else t.light
            val fb = if (locked) Color(0xFFC9CCD2) else t.base
            drawCircle(
                Brush.radialGradient(
                    listOf(fl, fb, if (locked) Color(0xFFA9ADB5) else t.dark),
                    Offset(c.x - r * 0.35f, c.y - r * 0.4f), r * 1.5f,
                ), r * 0.78f, c,
            )
            // inner ring + gloss
            drawCircle(Color.White.copy(alpha = 0.35f), r * 0.78f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.04f))
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(c.x - r * 0.3f, c.y - r * 0.5f), r * 0.55f), r * 0.78f, c)
        }
        Icon(
            b.icon, null,
            tint = if (locked) Color(0xFF6E737C).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.97f),
            modifier = Modifier.size(size * 0.4f),
        )
        if (locked) Box(
            Modifier.align(Alignment.BottomEnd).size(size * 0.34f).background(Color(0xFF4B505A), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Lock, "Locked", tint = Color.White, modifier = Modifier.size(size * 0.2f)) }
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

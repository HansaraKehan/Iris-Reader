package com.pagewise.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.data.Stats

data class Badge(val icon: String, val name: String, val desc: String, val progress: Float, val group: String) {
    val earned get() = progress >= 1f
}

fun badgesFor(s: Stats): List<Badge> {
    val hours = s.totalSec / 3600f
    val time = listOf(
        Triple(1, "🌱", "First Hour"), Triple(5, "📖", "Page Turner"), Triple(10, "🥉", "Ten Hours"),
        Triple(25, "🐛", "Bookworm"), Triple(50, "🥈", "Deep Reader"), Triple(100, "👑", "Library Legend"),
    ).map { (h, i, n) -> Badge(i, n, "Read for $h hour${if (h > 1) "s" else ""} in total", hours / h, "Reading time") }
    val cons = listOf(
        Triple(3, "✨", "Warming Up"), Triple(7, "🔥", "Week Warrior"), Triple(14, "⚡", "Fortnight Focus"),
        Triple(30, "🏆", "Month Master"), Triple(60, "💎", "Unstoppable"), Triple(100, "🌟", "Centurion"),
    ).map { (d, i, n) -> Badge(i, n, "Reach a $d-day reading streak", s.bestStreak.toFloat() / d, "Consistency") }
    return time + cons
}

@Composable
fun BadgesSection(s: Stats) {
    val all = badgesFor(s)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Badges", Modifier.weight(1f))
            Text("${all.count { it.earned }}/${all.size}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        // earned first, then the closest ones to unlock
        val sorted = all.sortedWith(compareByDescending<Badge> { it.earned }.thenByDescending { it.progress })
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(sorted) { BadgeTile(it) }
        }
    }
}

@Composable
private fun BadgeTile(b: Badge) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (b.earned) Gold.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.width(112.dp).then(if (b.earned) Modifier.border(2.dp, Gold, RoundedCornerShape(18.dp)) else Modifier),
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(52.dp).background(if (b.earned) Gold else MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(b.icon, fontSize = 26.sp, modifier = Modifier.alpha(if (b.earned) 1f else 0.35f)) }
            Text(b.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
            Text(b.desc, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp, minLines = 3, maxLines = 3,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            if (!b.earned) {
                LinearProgressIndicator(
                    progress = { b.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).padding(top = 0.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            } else Text("Earned", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8A5A00))
        }
    }
}

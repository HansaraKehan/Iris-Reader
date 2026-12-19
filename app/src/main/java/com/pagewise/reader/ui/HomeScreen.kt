package com.pagewise.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Book
import com.pagewise.reader.data.Mood
import com.pagewise.reader.data.Stats
import com.pagewise.reader.data.Status
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(st: AppState, onOpen: (Book) -> Unit, onFilter: (Status?) -> Unit, onAdd: () -> Unit) {
    val stats = st.stats
    LazyColumn(
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Text("Iris Reader", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 18.dp))
        }
        item { Bookshelf(st.books, onOpen, onAdd) }
        item { CountChips(st.books, onFilter) }
        if (stats != null) {
            item { MotivationCard(stats) }
            item { BadgesSection(stats) }
            item { GeneralStats(stats) }
        }
    }
}

@Composable
private fun Bookshelf(books: List<Book>, onOpen: (Book) -> Unit, onAdd: () -> Unit) {
    val shelfBg = Brush.verticalGradient(listOf(Color(0xFF4A3324), Color(0xFF2A1C13)))
    val plank = Brush.verticalGradient(listOf(Color(0xFF8A5E3C), Color(0xFF5E3F27), Color(0xFF3B281C)))
    Column(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(24.dp))
            .background(shelfBg, RoundedCornerShape(24.dp)),
    ) {
        if (books.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📚", fontSize = 44.sp)
                Text("Your shelf is empty", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp))
                Text("Add EPUB or PDF books to begin.", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 12.dp))
                Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF3B2A00))) { Text("Add books") }
            }
        } else {
            // newest-read first; the first one is the big highlighted "continue" book
            LazyRow(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 0.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                itemsIndexed(books, key = { _, b -> b.id }) { i, b ->
                    if (i == 0) Featured(b, onOpen) else Column(Modifier.clickable { onOpen(b) }) {
                        Cover(b, Modifier.width(100.dp).aspectRatio(2f / 3f).shadow(6.dp, RoundedCornerShape(8.dp)))
                    }
                }
                item { Box(Modifier.width(80.dp).height(150.dp).clickable { onAdd() }, contentAlignment = Alignment.Center) { Text("＋", color = Gold, fontSize = 34.sp) } }
            }
        }
        Box(Modifier.fillMaxWidth().height(16.dp).background(plank, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)))
    }
}

@Composable
private fun Featured(b: Book, onOpen: (Book) -> Unit) {
    Row(Modifier.clickable { onOpen(b) }, verticalAlignment = Alignment.Bottom) {
        Cover(
            b,
            Modifier.width(150.dp).aspectRatio(2f / 3f)
                .shadow(18.dp, RoundedCornerShape(8.dp), ambientColor = Gold, spotColor = Gold)
                .border(2.dp, Gold, RoundedCornerShape(8.dp)),
        )
        Column(Modifier.width(150.dp).padding(start = 14.dp, bottom = 10.dp)) {
            Text(
                if (b.lastRead > 0) "CONTINUE" else "START", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp,
                modifier = Modifier.background(Gold.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Text(b.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            if (b.author.isNotBlank()) Text(b.author, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${(b.progress * 100).toInt()}% · ${fmtDur(b.seconds)}", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            Button(
                onClick = { onOpen(b) }, modifier = Modifier.padding(top = 10.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF3B2A00)),
            ) { Text("Read", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun CountChips(books: List<Book>, onFilter: (Status?) -> Unit) {
    val items = listOf(
        Triple("Reading", books.count { it.status == Status.READING }, Status.READING),
        Triple("To read", books.count { it.status == Status.TO_READ }, Status.TO_READ),
        Triple("Finished", books.count { it.status == Status.FINISHED }, Status.FINISHED),
        Triple("All", books.size, null),
    )
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, n, status) ->
            Surface(
                Modifier.weight(1f).clickable { onFilter(status) },
                shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$n", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                }
            }
        }
    }
}

private fun petMessage(pet: String, s: Stats): String {
    val name = pet.replaceFirstChar { it.uppercase() }
    return when (s.mood) {
        Mood.ECSTATIC -> "$name is over the moon! You're reading more and showing up almost every day."
        Mood.HAPPY -> "$name is happy. Nice rhythm — keep it going."
        Mood.NEUTRAL -> "$name is waiting. A little more reading each day keeps $name cheerful."
        Mood.SAD -> if (s.streak == 0) "$name misses you. Read for just a minute today to start a streak." else "$name is a bit sad. A longer session will cheer $name up."
    }
}

@Composable
private fun MotivationCard(s: Stats) {
    val prefs = Graph.prefs
    val goal = prefs.dailyGoalMin.coerceAtLeast(1) * 60
    Column(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Forest, ForestDark)), RoundedCornerShape(28.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pet(prefs.pet, s.mood, 104.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (s.streak > 0) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("🔥", fontSize = 30.sp)
                        Text("${s.streak}", color = Gold, fontWeight = FontWeight.Black, fontSize = 56.sp, lineHeight = 56.sp, modifier = Modifier.padding(start = 4.dp))
                    }
                    Text(if (s.streak == 1) "day streak" else "day streak", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                } else {
                    Text("Start a streak today", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 28.sp)
                }
                Text("Best: ${s.bestStreak} days", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
            }
        }
        Text(petMessage(prefs.pet, s), color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))

        val growth = s.growthPct
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val up = (growth ?: 0) >= 0
            Pill(
                when {
                    growth == null && s.weekSec > 0 -> "▲ New this week"
                    growth == null -> "No reading yet"
                    up -> "▲ ${growth}% vs last week"
                    else -> "▼ ${-growth}% vs last week"
                },
                if (up) Color(0xFF6FD08C) else Color(0xFFFF9B8A),
            )
            Pill("${s.daysRead7}/7 days", Gold)
            Pill(fmtDur(s.weekSec) + " this week", Color.White)
        }

        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Today ${fmtDur(s.todaySec)} / ${prefs.dailyGoalMin}m", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (s.todaySec >= goal) Text("Goal reached ✓", color = Color(0xFF6FD08C), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { (s.todaySec.toFloat() / goal).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp),
            color = Gold, trackColor = Color.White.copy(alpha = 0.18f), strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
        )

        Text("Last 13 weeks", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
        StreakGrid(s, goal)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text("Less ", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
            listOf(0.12f, 0.35f, 0.65f, 1f).forEach { a ->
                Box(Modifier.padding(horizontal = 1.5.dp).size(10.dp).background(if (a == 0.12f) Color.White.copy(alpha = a) else Gold.copy(alpha = a), RoundedCornerShape(2.dp)))
            }
            Text(" More", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun StreakGrid(s: Stats, goalSec: Int) {
    val weeks = 13
    val today = LocalDate.now()
    val start = today.minusDays((weeks - 1) * 7L + (today.dayOfWeek.value - 1))
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.87f)) {
        val gap = 3.dp.toPx()
        val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
        val gridW = cell * weeks + gap * (weeks - 1)
        val x0 = (size.width - gridW) / 2f
        for (c in 0 until weeks) for (r in 0 until 7) {
            val d = start.plusDays(c * 7L + r)
            if (d.isAfter(today)) continue
            val sec = s.secByDay[d] ?: 0
            val color = when {
                sec < 60 -> Color.White.copy(alpha = 0.12f)
                sec < goalSec / 2 -> Gold.copy(alpha = 0.35f)
                sec < goalSec -> Gold.copy(alpha = 0.65f)
                else -> Gold
            }
            val tl = Offset(x0 + c * (cell + gap), r * (cell + gap))
            drawRoundRect(color, tl, Size(cell, cell), CornerRadius(cell * 0.25f))
            if (d == today) drawRoundRect(Color.White, tl, Size(cell, cell), CornerRadius(cell * 0.25f), style = Stroke(1.6.dp.toPx()))
        }
    }
}

@Composable
private fun GeneralStats(s: Stats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Your reading")
        val tiles = listOf(
            Triple("Today", fmtDur(s.todaySec), "⏱"), Triple("This week", fmtDur(s.weekSec), "📅"),
            Triple("Daily average (30d)", fmtDur(s.avg30Sec), "📈"), Triple("Best day", fmtDur(s.bestDaySec), "🏅"),
            Triple("Total time", fmtDur(s.totalSec), "⌛"), Triple("Books finished", "${s.finishedBooks}", "✅"),
            Triple("Days read (30d)", "${s.daysRead30}", "🗓"), Triple("Words looked up", "${s.wordCount}", "🔤"),
        )
        tiles.chunked(2).forEach { row ->
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, value, icon) ->
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(icon, fontSize = 22.sp)
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        WeekBars(s)
    }
}

@Composable
private fun WeekBars(s: Stats) {
    val max = (s.last7.maxOfOrNull { it.second } ?: 0).coerceAtLeast(60)
    val bar = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Surface(Modifier.padding(horizontal = 12.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(14.dp)) {
            Text("Last 7 days", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().height(110.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                s.last7.forEach { (d, sec) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Text(if (sec >= 60) fmtDur(sec) else "", fontSize = 9.sp)
                        Box(
                            Modifier.width(22.dp).height((70f * sec / max).coerceAtLeast(4f).dp)
                                .background(if (sec >= 60) bar else dim, RoundedCornerShape(6.dp)),
                        )
                        Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2), fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

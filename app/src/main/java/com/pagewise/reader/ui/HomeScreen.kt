package com.pagewise.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingFlat
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Book
import com.pagewise.reader.data.MIN_DAY_SEC
import com.pagewise.reader.data.Mood
import com.pagewise.reader.data.Stats
import com.pagewise.reader.data.Status
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.max
import java.time.format.TextStyle as DTStyle

@Composable
fun HomeScreen(st: AppState, onOpen: (Book) -> Unit, onFilter: (Status?) -> Unit, onAdd: () -> Unit, onWords: () -> Unit = {}) {
    val books = st.books
    val s = st.stats
    val last = books.firstOrNull { it.lastRead > 0 && !it.finished } ?: books.firstOrNull { it.lastRead > 0 }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(greeting(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Iris Reader", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                }
                IconButton(onClick = onAdd) { Icon(Icons.Outlined.Add, "Add books") }
            }
        }
        item { if (last != null) ContinueCard(last, onOpen) else EmptyHero(onAdd) }
        if (books.size > 1 || (books.size == 1 && last == null)) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Your books")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(books.take(14), key = { it.id }) { b ->
                        Column(Modifier.width(104.dp).clickable { onOpen(b) }) {
                            Cover(b, Modifier.size(104.dp, 156.dp).shadow(6.dp, RoundedCornerShape(8.dp)))
                            Text(b.title, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
        item { CountChips(books, onFilter) }
        if (s != null) {
            item { MotivationCard(s) }
            item { ActivityPager(s) }
            item { BadgesSection(s) }
            if (st.words.isNotEmpty()) item { WordsReviewCard(st.words, onWords) }
            item { MoreStats(s, books) }
            item { TimeByBook(books) }
        }
    }
}

private fun greeting(): String {
    val h = java.time.LocalTime.now().hour
    return when { h < 5 -> "Late night reading"; h < 12 -> "Good morning"; h < 18 -> "Good afternoon"; else -> "Good evening" }
}

@Composable
private fun ContinueCard(b: Book, onOpen: (Book) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { onOpen(b) },
        shape = RoundedCornerShape(28.dp), color = Color.Transparent,
    ) {
        Row(
            Modifier.background(Brush.linearGradient(listOf(cs.primaryContainer, lerp(cs.primaryContainer, cs.surfaceContainerHigh, 0.7f)))).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Cover(b, Modifier.size(118.dp, 177.dp).shadow(14.dp, RoundedCornerShape(10.dp)), showProgress = false)
            Column(Modifier.weight(1f).height(177.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("CONTINUE READING", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.primary, letterSpacing = 1.sp)
                    Text(b.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, color = cs.onPrimaryContainer, modifier = Modifier.padding(top = 4.dp))
                    if (b.author.isNotBlank()) Text(b.author, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onPrimaryContainer.copy(alpha = 0.75f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(progress = { b.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = cs.primary, trackColor = cs.onPrimaryContainer.copy(alpha = 0.15f))
                    Text("${(b.progress * 100).toInt()}%  ·  ${fmtDur(b.seconds)} read  ·  ${ago(b.lastRead)}", fontSize = 12.sp, color = cs.onPrimaryContainer.copy(alpha = 0.8f))
                    Button(onClick = { onOpen(b) }, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Continue")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHero(onAdd: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBubble(Icons.Outlined.AutoStories, 56.dp)
            Text("Add your first book", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("EPUB and PDF files work. Your reading, streak and words will show up here.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            Button(onClick = onAdd) { Text("Add books") }
        }
    }
}

@Composable
private fun CountChips(books: List<Book>, onFilter: (Status?) -> Unit) {
    data class C(val icon: ImageVector, val label: String, val n: Int, val s: Status?)
    val items = listOf(
        C(Icons.Outlined.AutoStories, "Reading", books.count { it.status == Status.READING }, Status.READING),
        C(Icons.Outlined.Bookmark, "To read", books.count { it.status == Status.TO_READ }, Status.TO_READ),
        C(Icons.Outlined.DoneAll, "Finished", books.count { it.status == Status.FINISHED }, Status.FINISHED),
        C(Icons.Outlined.LibraryBooks, "All", books.size, null),
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { c ->
            Surface(Modifier.weight(1f).clickable { onFilter(c.s) }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(c.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text("${c.n}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(c.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Motivation card
// ---------------------------------------------------------------------------------------------

@Composable
private fun MotivationCard(s: Stats) {
    val cs = MaterialTheme.colorScheme
    val goal = Graph.prefs.dailyGoalMin * 60
    val (title, sub) = when (s.mood) {
        Mood.ECSTATIC -> "You are on fire" to "Reading time is up${s.growthPct?.let { " $it%" } ?: ""} on last week and you read on ${s.daysRead7} of the last 7 days."
        Mood.HAPPY -> "Lovely rhythm" to "You read on ${s.daysRead7} of the last 7 days. Keep the streak alive."
        Mood.NEUTRAL -> "Keep it going" to "A few minutes today gets your pet smiling again."
        Mood.SAD -> "Your pet misses you" to "Read for a few minutes today to cheer it up and start a new streak."
    }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(28.dp), color = Color.Transparent) {
        Column(
            Modifier.background(Brush.verticalGradient(listOf(cs.primaryContainer, cs.surfaceContainerHigh))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pet(Graph.prefs.pet, s.mood, 112.dp)
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = cs.onPrimaryContainer)
                    Text(sub, fontSize = 13.sp, color = cs.onPrimaryContainer.copy(alpha = 0.8f), modifier = Modifier.padding(top = 2.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = cs.surface.copy(alpha = 0.75f)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.LocalFireDepartment, null, tint = Flame, modifier = Modifier.size(22.dp))
                            Text("  STREAK", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, letterSpacing = 1.sp)
                        }
                        Text(
                            "${s.streak}",
                            style = TextStyle(brush = Brush.verticalGradient(listOf(Gold, Flame)), fontSize = 52.sp, fontWeight = FontWeight.Black, lineHeight = 56.sp),
                        )
                        Text("day streak", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
                        Text("Best ${s.bestStreak}", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                }
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = cs.surface.copy(alpha = 0.75f)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, null, tint = cs.primary, modifier = Modifier.size(22.dp))
                            Text("  THIS WEEK", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, letterSpacing = 1.sp)
                        }
                        val (big, small) = bigTime(s.weekSec)
                        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
                            Text(big, fontSize = 44.sp, fontWeight = FontWeight.Black, color = cs.primary, lineHeight = 52.sp)
                            Text(small, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cs.primary, modifier = Modifier.padding(start = 3.dp, bottom = 8.dp))
                        }
                        val g = s.growthPct
                        val gi: ImageVector
                        val gc: Color
                        val gt: String
                        when {
                            g == null -> { gi = Icons.Outlined.TrendingFlat; gc = cs.onSurfaceVariant; gt = "No data for last week" }
                            g > 0 -> { gi = Icons.Outlined.TrendingUp; gc = Good; gt = "+$g% vs last week" }
                            g < 0 -> { gi = Icons.Outlined.TrendingDown; gc = Bad; gt = "$g% vs last week" }
                            else -> { gi = Icons.Outlined.TrendingFlat; gc = cs.onSurfaceVariant; gt = "Same as last week" }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(gi, null, tint = gc, modifier = Modifier.size(16.dp))
                            Text(" $gt", fontSize = 12.sp, color = gc, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text("Today", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${fmtDur(s.todaySec)} of ${Graph.prefs.dailyGoalMin}m goal", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                LinearProgressIndicator(
                    progress = { (s.todaySec.toFloat() / goal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = if (s.todaySec >= goal) Good else cs.primary, trackColor = cs.onPrimaryContainer.copy(alpha = 0.14f),
                )
            }
        }
    }
}

private fun bigTime(sec: Int): Pair<String, String> {
    val m = sec / 60
    return if (m >= 60) "${m / 60}" to "h ${"%02d".format(m % 60)}m" else "$m" to "m"
}

// ---------------------------------------------------------------------------------------------
// Swipeable activity card: streak matrix  <->  reading-time chart
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActivityPager(s: Stats) {
    val cs = MaterialTheme.colorScheme
    val pager = rememberPagerState { 2 }
    var weekly by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(24.dp), color = cs.surfaceContainer) {
        Column(Modifier.padding(vertical = 14.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBubble(if (pager.currentPage == 0) Icons.Outlined.CalendarMonth else Icons.Outlined.BarChart, 34.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(if (pager.currentPage == 0) "Reading streak" else if (weekly) "Weekly reading time" else "Daily reading time", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Swipe for ${if (pager.currentPage == 0) "reading time" else "your streak"}", fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
                if (pager.currentPage == 1) Segmented(listOf("day" to "Daily", "week" to "Weekly"), if (weekly) "week" else "day", { weekly = it == "week" }, Modifier.width(150.dp))
            }
            HorizontalPager(pager, Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1) { page ->
                Box(Modifier.padding(horizontal = 16.dp)) { if (page == 0) StreakPage(s) else TimeChartPage(s, weekly) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
                repeat(2) { i ->
                    Box(Modifier.padding(3.dp).size(if (pager.currentPage == i) 18.dp else 6.dp, 6.dp).clip(CircleShape).background(if (pager.currentPage == i) cs.primary else cs.outlineVariant))
                }
            }
        }
    }
}

private fun level(sec: Int, goalSec: Int) = when {
    sec < MIN_DAY_SEC -> 0
    sec < goalSec * 0.25 -> 1
    sec < goalSec * 0.5 -> 2
    sec < goalSec -> 3
    else -> 4
}

@Composable
private fun StreakPage(s: Stats) {
    val cs = MaterialTheme.colorScheme
    val goalSec = Graph.prefs.dailyGoalMin * 60
    val today = LocalDate.now()
    val weeks = 15
    val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    val empty = lerp(cs.surfaceContainerHighest, cs.onSurface, 0.10f)
    val marks = listOf(0.38f, 0.58f, 0.80f, 1f).map { lerp(cs.surfaceContainer, cs.primary, it) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val labelW = 16.dp
            val gap = 3.dp
            val cell: Dp = (maxWidth - labelW - gap * (weeks - 1)) / weeks
            val dens = LocalDensity.current
            Row {
                Column(Modifier.width(labelW), verticalArrangement = Arrangement.spacedBy(gap)) {
                    listOf("M", "", "W", "", "F", "", "S").forEach { Box(Modifier.height(cell), contentAlignment = Alignment.CenterStart) { Text(it, fontSize = 9.sp, color = cs.onSurfaceVariant) } }
                }
                Canvas(
                    Modifier.weight(1f).height(cell * 7 + gap * 6)
                        .pointerInput(weeks, start) {
                            detectTapGestures { p ->
                                val cw = with(dens) { (cell + gap).toPx() }
                                val col = (p.x / cw).toInt()
                                val row = (p.y / cw).toInt()
                                if (col in 0 until weeks && row in 0..6) {
                                    val d = start.plusDays((col * 7 + row).toLong())
                                    if (!d.isAfter(today)) picked = if (picked == d) null else d
                                }
                            }
                        },
                ) {
                    val c = cell.toPx(); val g = gap.toPx()
                    for (w in 0 until weeks) for (r in 0..6) {
                        val d = start.plusDays((w * 7 + r).toLong())
                        if (d.isAfter(today)) continue
                        val sec = s.secByDay[d] ?: 0
                        val lv = level(sec, goalSec)
                        val col = if (lv == 0) empty else marks[lv - 1]
                        val tl = Offset(w * (c + g), r * (c + g))
                        drawRoundRect(col, tl, Size(c, c), CornerRadius(c * 0.28f))
                        if (d == today) drawRoundRect(cs.onSurface, tl, Size(c, c), CornerRadius(c * 0.28f), style = Stroke(1.6.dp.toPx()))
                        if (d == picked) drawRoundRect(cs.tertiary, tl, Size(c, c), CornerRadius(c * 0.28f), style = Stroke(2.dp.toPx()))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val p = picked
            Text(
                if (p != null) "${p.format(DateTimeFormatter.ofPattern("EEE d MMM"))}  ·  ${fmtDur(s.secByDay[p] ?: 0)}" else "Tap a day to see its reading time",
                fontSize = 12.sp, fontWeight = if (p != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (p != null) cs.onSurface else cs.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            Text("Less ", fontSize = 10.sp, color = cs.onSurfaceVariant)
            (listOf(empty) + marks).forEach { Box(Modifier.padding(horizontal = 1.5.dp).size(11.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
            Text(" More", fontSize = 10.sp, color = cs.onSurfaceVariant)
        }
        val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val days = (0..6).map { mon.plusDays(it.toLong()) }
        val mx = max(goalSec, days.maxOf { s.secByDay[it] ?: 0 }).toFloat()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { d ->
                val sec = s.secByDay[d] ?: 0
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (sec >= 60) "${sec / 60}m" else if (d.isAfter(today)) "" else "–", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (sec >= 60) cs.onSurface else cs.onSurfaceVariant)
                    Box(Modifier.padding(vertical = 3.dp).width(14.dp).height(38.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(empty))
                        Box(Modifier.fillMaxWidth().height(maxOf(38.dp * (sec / mx), if (sec >= 60) 4.dp else 0.dp)).clip(RoundedCornerShape(4.dp)).background(cs.primary))
                    }
                    Text(d.dayOfWeek.getDisplayName(DTStyle.NARROW, Locale.getDefault()), fontSize = 10.sp, color = if (d == today) cs.primary else cs.onSurfaceVariant, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

private data class Bar(val label: String, val sec: Int, val caption: String)

@Composable
private fun TimeChartPage(s: Stats, weekly: Boolean) {
    val cs = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val goal = Graph.prefs.dailyGoalMin * 60
    val bars: List<Bar> = if (!weekly) {
        (13 downTo 0).map { i ->
            val d = today.minusDays(i.toLong())
            Bar(if (i == 0) "T" else "${d.dayOfMonth}", s.secByDay[d] ?: 0, d.format(DateTimeFormatter.ofPattern("EEE d MMM")))
        }
    } else {
        val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        (11 downTo 0).map { i ->
            val w = mon.minusWeeks(i.toLong())
            val sec = (0..6).sumOf { s.secByDay[w.plusDays(it.toLong())] ?: 0 }
            Bar(if (i == 0) "Now" else w.format(DateTimeFormatter.ofPattern("d/M")), sec, "Week of " + w.format(DateTimeFormatter.ofPattern("d MMM")))
        }
    }
    var sel by remember(weekly) { mutableStateOf(bars.lastIndex) }
    val ref = if (weekly) goal * 7 else goal
    val mx = max(bars.maxOf { it.sec }, ref).toFloat()
    val total = bars.sumOf { it.sec }
    val active = bars.count { it.sec >= MIN_DAY_SEC }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(fmtDur(bars[sel].sec), fontWeight = FontWeight.Black, fontSize = 30.sp, color = cs.primary)
                Text(bars[sel].caption, fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total ${fmtDur(total)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Average ${fmtDur(total / bars.size)} ${if (weekly) "/ week" else "/ day"}", fontSize = 12.sp, color = cs.onSurfaceVariant)
                Text("$active active ${if (weekly) "weeks" else "days"}", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
        }
        val barArea = 120.dp
        val track = lerp(cs.surfaceContainerHighest, cs.onSurface, 0.07f)
        Row(Modifier.fillMaxWidth().height(barArea + 18.dp), horizontalArrangement = Arrangement.spacedBy(if (weekly) 6.dp else 4.dp), verticalAlignment = Alignment.Bottom) {
            bars.forEachIndexed { i, b ->
                Column(Modifier.weight(1f).clickable { sel = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(barArea), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(track))
                        Box(Modifier.fillMaxWidth().height(barArea * (b.sec / mx).coerceIn(0f, 1f)).clip(RoundedCornerShape(5.dp)).background(if (i == sel) cs.primary else cs.primary.copy(alpha = 0.6f)))
                        val goalFrac = ref / mx
                        if (goalFrac in 0.05f..1f) Box(Modifier.fillMaxWidth().padding(bottom = barArea * goalFrac).height(1.5.dp).background(cs.tertiary.copy(alpha = 0.85f)).align(Alignment.BottomCenter))
                    }
                    Text(b.label, fontSize = 9.sp, maxLines = 1, color = if (i == sel) cs.primary else cs.onSurfaceVariant, fontWeight = if (i == sel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Text("Orange line = ${if (weekly) "weekly" else "daily"} goal (${fmtDur(ref)})", fontSize = 11.sp, color = cs.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------------------------
// Other stats (Liseur-style overview tiles), then time per book
// ---------------------------------------------------------------------------------------------

@Composable
private fun MoreStats(s: Stats, books: List<Book>) {
    val today = LocalDate.now()
    val monthSec = s.secByDay.filterKeys { it.year == today.year && it.month == today.month }.values.sum()
    val activeDays = s.secByDay.count { it.value >= MIN_DAY_SEC }
    val avgActive = if (activeDays == 0) 0 else (s.totalSec / activeDays).toInt()
    val byDow = s.secByDay.entries.groupBy { it.key.dayOfWeek }.mapValues { e -> e.value.sumOf { it.value } }
    val fav = byDow.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key?.getDisplayName(DTStyle.FULL, Locale.getDefault()) ?: "None yet"
    val tiles = listOf(
        Triple(Icons.Outlined.Schedule, fmtDur(s.totalSec), "Total reading time"),
        Triple(Icons.Outlined.Today, fmtDur(s.todaySec), "Read today"),
        Triple(Icons.Outlined.CalendarMonth, fmtDur(monthSec), "This month"),
        Triple(Icons.Outlined.Speed, fmtDur(avgActive), "Average per reading day"),
        Triple(Icons.Outlined.EmojiEvents, fmtDur(s.bestDaySec), "Longest day"),
        Triple(Icons.Outlined.LocalFireDepartment, "${s.bestStreak} days", "Longest streak"),
        Triple(Icons.Outlined.TrackChanges, "${s.daysRead30} of 30", "Days read, last 30"),
        Triple(Icons.Outlined.Event, fav, "Favourite day"),
        Triple(Icons.Outlined.DoneAll, "${s.finishedBooks}", "Books finished"),
        Triple(Icons.Outlined.AutoStories, "${books.count { it.status == Status.READING }}", "Books in progress"),
        Triple(Icons.Outlined.Translate, "${s.wordCount}", "Words looked up"),
        Triple(Icons.Outlined.LibraryBooks, "${books.size}", "Books in library"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Overview")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (ic, v, l) -> StatTile(ic, v, l, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TimeByBook(books: List<Book>) {
    val top = books.filter { it.seconds > 0 }.sortedByDescending { it.seconds }.take(5)
    if (top.isEmpty()) return
    val mx = top.first().seconds.toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Time by book")
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                top.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Cover(b, Modifier.size(34.dp, 50.dp), showProgress = false)
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(b.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(fmtDur(b.seconds), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                            }
                            LinearProgressIndicator(
                                progress = { (b.seconds / mx).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(5.dp).clip(CircleShape),
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Home card in the style of Liseur's "Words to review", with every meaning split into its parts. */
@Composable
private fun WordsReviewCard(words: List<com.pagewise.reader.data.Word>, onAll: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var i by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val shown = words.take(8)
    val w = shown[i.coerceIn(0, shown.size - 1)]
    Surface(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = cs.surfaceContainer) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Words to review", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text("See all", color = cs.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onAll).padding(4.dp))
            }
            Text(w.word, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, color = cs.primary)
            MeaningView(w)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${i + 1} / ${shown.size}", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                androidx.compose.material3.FilledTonalButton(onClick = { i = (i + 1) % shown.size }) { Text("Next word") }
            }
        }
    }
}

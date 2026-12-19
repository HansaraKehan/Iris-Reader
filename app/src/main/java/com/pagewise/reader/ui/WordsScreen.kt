package com.pagewise.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.data.Word
import com.pagewise.reader.dict.TextClean

/** Meaning text as it is shown: tags and entities removed, one definition per line. */
@Composable
private fun MeaningText(w: Word, maxLines: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val clean = remember(w.meaning, w.word) { TextClean.meaning(w.meaning, w.word) }
    if (clean.isBlank()) {
        Text("No meaning saved yet", fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = modifier)
        return
    }
    val lines = clean.lines()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(lines.first(), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = if (maxLines > 1) 2 else 1, overflow = TextOverflow.Ellipsis)
        if (maxLines > 1 && lines.size > 1) Text(
            lines.drop(1).joinToString("\n"), fontSize = 13.sp, color = cs.onSurfaceVariant,
            maxLines = maxLines - 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp,
        )
    }
}

@Composable
fun WordsScreen(words: List<Word>, onDelete: (Word) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var list by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf("priority") }
    var open by remember { mutableStateOf<String?>(null) }
    val shown = when (sort) {
        "latest" -> words.sortedByDescending { it.lastTs }
        "count" -> words.sortedWith(compareByDescending<Word> { it.count }.thenByDescending { it.lastTs })
        else -> words
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (list) 0.dp else 10.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Words to review", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                        Text("${words.size} saved  ·  latest and most searched first", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                    IconButton(onClick = { list = !list }) { Icon(if (list) Icons.Outlined.GridView else Icons.Outlined.ViewList, if (list) "Card view" else "List view") }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("priority" to "Priority", "latest" to "Latest", "count" to "Most searched").forEach { (id, l) ->
                        FilterChip(selected = sort == id, onClick = { sort = id }, label = { Text(l) })
                    }
                }
            }
        }
        if (words.isEmpty()) item {
            Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconBubble(Icons.Outlined.Translate, 52.dp)
                    Text("No words yet", fontWeight = FontWeight.Bold)
                    Text("Press and hold a word while reading. Looked-up words are collected here with their meanings.", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
            }
        }
        items(shown, key = { it.word }) { w ->
            val expanded = open == w.word
            if (list) {
                Column(Modifier.fillMaxWidth().clickable { open = if (expanded) null else w.word }.padding(vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.word, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (w.count > 1) CountPill(w.count)
                        Text("  " + ago(w.lastTs), fontSize = 11.sp, color = cs.onSurfaceVariant)
                    }
                    MeaningText(w, if (expanded) 12 else 1, Modifier.padding(top = 2.dp))
                    if (expanded) Detail(w, onDelete)
                }
                HorizontalDivider(color = cs.outlineVariant)
            } else {
                Surface(Modifier.clickable { open = if (expanded) null else w.word }, shape = RoundedCornerShape(22.dp), color = cs.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.word, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = cs.primary, modifier = Modifier.weight(1f))
                            if (w.count > 1) CountPill(w.count)
                        }
                        MeaningText(w, if (expanded) 14 else 5, Modifier.padding(top = 6.dp))
                        if (expanded || w.context.isNotBlank()) Detail(w, onDelete, expanded)
                    }
                }
            }
        }
    }
}

@Composable
private fun CountPill(n: Int) {
    Row(
        Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Repeat, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(" $n", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun Detail(w: Word, onDelete: (Word) -> Unit, showActions: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    if (w.context.isNotBlank()) Text(
        "“${w.context}”", fontStyle = FontStyle.Italic, fontSize = 12.sp, maxLines = if (showActions) 4 else 2, overflow = TextOverflow.Ellipsis,
        color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Text(
            listOf(w.book, w.dict, ago(w.lastTs)).filter { it.isNotBlank() }.joinToString("  ·  "), fontSize = 11.sp,
            color = cs.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (showActions) IconButton(onClick = { onDelete(w) }) { Icon(Icons.Outlined.Delete, "Remove", Modifier.size(20.dp), tint = cs.onSurfaceVariant) }
    }
}

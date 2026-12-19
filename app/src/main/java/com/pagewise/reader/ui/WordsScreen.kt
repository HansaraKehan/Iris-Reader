package com.pagewise.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.data.Word

@Composable
fun WordsScreen(words: List<Word>, onDelete: (Word) -> Unit) {
    var list by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(if (list) 0.dp else 10.dp)) {
        item {
            Column(Modifier.padding(bottom = 8.dp)) {
                Text("Words to review", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
                Text(
                    "Latest and most-searched words first. Updates automatically.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !list, onClick = { list = false }, label = { Text("Cards") })
                    FilterChip(selected = list, onClick = { list = true }, label = { Text("List") })
                }
            }
        }
        if (words.isEmpty()) item {
            Text("Long-press any word while reading to look it up. Looked-up words are collected here.", modifier = Modifier.padding(16.dp))
        }
        items(words, key = { it.word }) { w ->
            if (list) {
                val expanded = open == w.word
                Column(Modifier.fillMaxWidth().clickable { open = if (expanded) null else w.word }.padding(vertical = 8.dp, horizontal = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.word, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (w.count > 1) Text("×${w.count}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("  " + ago(w.lastTs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                    }
                    Text(
                        w.meaning.ifBlank { "(no meaning saved)" }, fontSize = 13.sp, maxLines = if (expanded) 12 else 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                    if (expanded) Detail(w, onDelete)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            } else {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.word, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                            if (w.count > 1) Text(
                                "×${w.count}", color = Color(0xFF3B2A00), fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                modifier = Modifier.background(Gold, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Text(w.meaning.ifBlank { "(no meaning saved)" }, modifier = Modifier.padding(top = 6.dp), maxLines = 6, overflow = TextOverflow.Ellipsis)
                        Detail(w, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(w: Word, onDelete: (Word) -> Unit) {
    if (w.context.isNotBlank()) Text(
        "“${w.context}”", fontStyle = FontStyle.Italic, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(top = 8.dp),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            listOf(w.book, w.dict, ago(w.lastTs)).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = { onDelete(w) }) { Text("Remove", fontSize = 12.sp) }
    }
}

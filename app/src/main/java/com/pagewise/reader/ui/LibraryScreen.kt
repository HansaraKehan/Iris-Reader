package com.pagewise.reader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.data.Book
import com.pagewise.reader.data.Status

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    st: AppState, filter: Status?, onFilter: (Status?) -> Unit,
    onOpen: (Book) -> Unit, onAdd: () -> Unit, onScan: () -> Unit,
    onToggleFinished: (Book) -> Unit, onDelete: (Book) -> Unit,
) {
    var menu by remember { mutableStateOf<Book?>(null) }
    val shown = st.books.filter { filter == null || it.status == filter }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(106.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Library", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf<Pair<String, Status?>>("All" to null, "Reading" to Status.READING, "To read" to Status.TO_READ, "Finished" to Status.FINISHED).forEach { (l, s) ->
                        FilterChip(selected = filter == s, onClick = { onFilter(s) }, label = { Text(l) })
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAdd) { Text("Add books") }
                    OutlinedButton(onClick = onScan) { Text("Scan folder") }
                }
            }
        }
        if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Nothing here yet.", modifier = Modifier.padding(24.dp))
        }
        items(shown, key = { it.id }) { b ->
            Column(Modifier.combinedClickable(onClick = { onOpen(b) }, onLongClick = { menu = b })) {
                Cover(b, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                Text(b.title, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                Text("${(b.progress * 100).toInt()}%", fontSize = 11.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
    }
    menu?.let { b ->
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    TextButton(onClick = { onToggleFinished(b); menu = null }) { Text(if (b.finished) "Mark as not finished" else "Mark as finished") }
                    TextButton(onClick = { onDelete(b); menu = null }) { Text("Remove from library") }
                }
            },
            confirmButton = { TextButton(onClick = { menu = null }) { Text("Cancel") } },
        )
    }
}

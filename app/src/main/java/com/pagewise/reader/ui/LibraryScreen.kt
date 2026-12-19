package com.pagewise.reader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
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
    val cs = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf<Book?>(null) }
    var grid by remember { mutableStateOf(true) }
    val shown = st.books.filter { filter == null || it.status == filter }
    LazyVerticalGrid(
        columns = if (grid) GridCells.Adaptive(108.dp) else GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 16.dp else 10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Library", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                        Text("${shownCount(st, filter)} of ${st.books.size} books", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                    IconButton(onClick = { grid = !grid }) { Icon(if (grid) Icons.Outlined.ViewList else Icons.Outlined.GridView, if (grid) "List view" else "Grid view") }
                    IconButton(onClick = onScan) { Icon(Icons.Outlined.FolderOpen, "Scan folder") }
                    IconButton(onClick = onAdd) { Icon(Icons.Outlined.Add, "Add books") }
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf<Triple<String, Status?, ImageVector>>(
                        Triple("All", null, Icons.Outlined.LibraryBooks), Triple("Reading", Status.READING, Icons.Outlined.AutoStories),
                        Triple("To read", Status.TO_READ, Icons.Outlined.Bookmark), Triple("Done", Status.FINISHED, Icons.Outlined.DoneAll),
                    ).forEach { (l, s, ic) ->
                        FilterChip(selected = filter == s, onClick = { onFilter(s) }, label = { Text(l) }, leadingIcon = { Icon(ic, null, Modifier.size(16.dp)) })
                    }
                }
            }
        }
        if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconBubble(Icons.Outlined.LibraryBooks, 52.dp)
                    Text("Nothing here yet", fontWeight = FontWeight.Bold)
                    Text("Add EPUB or PDF files, or scan a folder.", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
            }
        }
        items(shown, key = { it.id }) { b ->
            if (grid) {
                Column(Modifier.combinedClickable(onClick = { onOpen(b) }, onLongClick = { menu = b })) {
                    Cover(b, Modifier.fillMaxWidth().aspectRatio(2f / 3f).shadow(6.dp, RoundedCornerShape(8.dp)))
                    Text(b.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    Text(if (b.finished) "Finished" else "${(b.progress * 100).toInt()}%", fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
            } else {
                Surface(Modifier.combinedClickable(onClick = { onOpen(b) }, onLongClick = { menu = b }), shape = RoundedCornerShape(18.dp), color = cs.surfaceContainer) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(b, Modifier.size(52.dp, 78.dp), showProgress = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(b.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (b.author.isNotBlank()) Text(b.author, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            LinearProgressIndicator(progress = { if (b.finished) 1f else b.progress }, Modifier.fillMaxWidth().padding(top = 4.dp).clip(CircleShape), trackColor = cs.surfaceContainerHighest)
                            Text("${b.fmt.uppercase()}  ·  ${if (b.finished) "Finished" else "${(b.progress * 100).toInt()}%"}  ·  ${fmtDur(b.seconds)} read", fontSize = 11.sp, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    menu?.let { b ->
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    TextButton(onClick = { onToggleFinished(b); menu = null }) {
                        Icon(Icons.Outlined.DoneAll, null, Modifier.size(18.dp)); Text(if (b.finished) "  Mark as not finished" else "  Mark as finished")
                    }
                    TextButton(onClick = { onDelete(b); menu = null }) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Text("  Remove from library")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menu = null }) { Text("Cancel") } },
        )
    }
}

private fun shownCount(st: AppState, f: Status?) = st.books.count { f == null || it.status == f }

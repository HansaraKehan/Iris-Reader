package com.pagewise.reader.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.enableEdgeToEdge
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Word
import com.pagewise.reader.dict.TextClean

/** A dictionary entry shown in parts: word, pronunciations, part of speech, numbered meanings, examples. Never truncated. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeaningView(w: Word, compact: Boolean = false, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val e = remember(w.meaning, w.word) { TextClean.parse(w.meaning, w.word) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
        if (e.phonetics.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            e.phonetics.forEach {
                Text(
                    it, fontSize = 14.sp, color = cs.onSecondaryContainer,
                    modifier = Modifier.background(cs.secondaryContainer, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        if (e.isEmpty) {
            Text(
                if (w.meaning.isBlank()) "No meaning saved yet" else TextClean.meaning(w.meaning, w.word),
                fontSize = 16.sp, lineHeight = 23.sp, color = if (w.meaning.isBlank()) cs.onSurfaceVariant else cs.onSurface,
            )
            return@Column
        }
        var n = 0
        e.groups.forEach { g ->
            if (g.pos.isNotBlank()) Text(
                g.pos, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer,
                modifier = Modifier.background(cs.primaryContainer, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
            g.senses.forEach { s ->
                n++
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("$n", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = cs.primary, modifier = Modifier.width(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.text, fontSize = 16.sp, lineHeight = 23.sp, color = cs.onSurface)
                        s.examples.forEach { ex ->
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                Box(Modifier.width(3.dp).fillMaxHeight().background(cs.primary.copy(alpha = 0.45f), RoundedCornerShape(2.dp)))
                                Text(ex.trim('"', '“', '”'), fontSize = 14.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        e.notes.forEach { Text(it, fontSize = 13.sp, color = cs.onSurfaceVariant, lineHeight = 18.sp) }
    }
}

/** Opened from the widget or a notification: the whole saved entry for one word. */
class WordDetailActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val word = intent.getStringExtra("word") ?: ""
        val w = runCatching { Graph.repo.words().firstOrNull { it.word.equals(word, true) } }.getOrNull()
        setContent {
            PagewiseTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Text(w?.word ?: word, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { finish() }) { Icon(Icons.Outlined.Close, "Close") }
                        }
                        if (w == null) Text("This word is no longer saved.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                listOf(if (w.count > 1) "${w.count} lookups" else "1 lookup", w.book, w.dict).filter { it.isNotBlank() }.joinToString("  ·  "),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            MeaningView(w)
                            if (w.context.isNotBlank()) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                    Text("From the book", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("“${w.context}”", fontStyle = FontStyle.Italic, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

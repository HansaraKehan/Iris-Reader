package com.pagewise.reader.reader

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Book
import com.pagewise.reader.ui.ReadingSettingsSheet
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

class PWord(val text: String, val l: Float, val t: Float, val r: Float, val b: Float)

class PdfTextIndex(private val file: File) {
    private var doc: PDDocument? = null
    private val cache = HashMap<Int, List<PWord>>()

    @Synchronized
    fun words(page: Int): List<PWord> = cache.getOrPut(page) {
        val d = doc ?: PDDocument.load(file).also { doc = it }
        val out = ArrayList<PWord>()
        val s = object : PDFTextStripper() {
            override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                val sb = StringBuilder()
                var l = 0f; var t = 0f; var r = 0f; var b = 0f
                var prevRight = Float.NaN
                fun flush() {
                    if (sb.isNotEmpty()) out += PWord(sb.toString(), l, t, r, b)
                    sb.setLength(0)
                }
                for (tp in textPositions) {
                    val u = tp.unicode ?: continue
                    if (u.isBlank()) { flush(); prevRight = Float.NaN; continue }
                    val x = tp.xDirAdj
                    val h = tp.heightDir
                    if (!prevRight.isNaN() && x - prevRight > max(1f, h * 0.25f)) flush()
                    if (sb.isEmpty()) { l = x; t = tp.yDirAdj - h; b = tp.yDirAdj; r = x }
                    sb.append(u)
                    r = x + tp.widthDirAdj
                    t = min(t, tp.yDirAdj - h); b = max(b, tp.yDirAdj)
                    prevRight = r
                }
                flush()
            }
        }
        s.sortByPosition = true
        s.startPage = page + 1
        s.endPage = page + 1
        s.getText(d)
        out
    }

    @Synchronized
    fun close() { runCatching { doc?.close() }; doc = null }
}

class PdfSelection(val page: Int, val sentence: List<Rect>, val word: Rect)

private val TERMINATORS = ".!?…。！？"

private fun endsSentence(w: String): Boolean {
    val t = w.trimEnd('"', '\'', '”', '’', ')', ']', '»')
    return t.isNotEmpty() && TERMINATORS.indexOf(t.last()) >= 0 && !(t.length <= 3 && t.first().isUpperCase() && t.length > 1)
}

/** Finds the word at (x, y) in PDF points plus the sentence around it. */
fun pickWord(words: List<PWord>, x: Float, y: Float): Triple<String, String, Pair<List<PWord>, PWord>>? {
    var best = -1
    var bestD = Float.MAX_VALUE
    words.forEachIndexed { i, w ->
        val dx = if (x < w.l) w.l - x else if (x > w.r) x - w.r else 0f
        val dy = if (y < w.t) w.t - y else if (y > w.b) y - w.b else 0f
        val d = dx * dx + dy * dy
        if (d < bestD) { bestD = d; best = i }
    }
    if (best < 0 || bestD > 14f * 14f) return null
    val clean = words[best].text.trim { !it.isLetterOrDigit() }
    if (clean.isEmpty()) return null
    var s = best
    var n = 0
    while (s > 0 && n < 90 && !endsSentence(words[s - 1].text)) { s--; n++ }
    var e = best
    n = 0
    while (e < words.size - 1 && n < 90 && !endsSentence(words[e].text)) { e++; n++ }
    val sent = words.subList(s, e + 1)
    return Triple(clean, sent.joinToString(" ") { it.text }, sent to words[best])
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfReader(act: ReaderActivity, book: Book, onReflow: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember { File(book.path) }
    val renderer = remember { runCatching { PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull() }
    if (renderer == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Can't open this PDF") }
        return
    }
    val mutex = remember { Mutex() }
    val textIndex = remember { PdfTextIndex(file) }
    DisposableEffect(Unit) { onDispose { renderer.close(); textIndex.close() } }

    val prefs = Graph.prefs
    val theme = rtheme(prefs.theme)
    val count = renderer.pageCount
    val pager = rememberPagerState(initialPage = (book.pos.toIntOrNull() ?: 0).coerceIn(0, max(0, count - 1)), pageCount = { count })
    val lookup = remember { LookupController(act, scope, book.title) }
    var container by remember { mutableStateOf(IntSize.Zero) }
    var ui by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<PdfSelection?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(lookup) { lookup.onClosed = { selection = null } }

    // save position
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { p ->
            act.touch()
            lookup.close(); selection = null
            withContext(Dispatchers.IO) {
                Graph.repo.saveProgress(book.id, if (count > 1) p.toFloat() / (count - 1) else 1f, p.toString(), book.finished || p >= count - 1)
            }
        }
    }
    DisposableEffect(Unit) {
        act.keyHandler = { code ->
            when (code) {
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> { scope.launch { pager.animateScrollToPage(min(count - 1, pager.currentPage + 1)) }; true }
                android.view.KeyEvent.KEYCODE_VOLUME_UP -> { scope.launch { pager.animateScrollToPage(max(0, pager.currentPage - 1)) }; true }
                else -> false
            }
        }
        onDispose { act.keyHandler = null }
    }

    val matrix: ColorFilter? = when (theme.id) {
        "dark", "oled", "night", "charcoal" -> ColorFilter.colorMatrix(
            ColorMatrix(floatArrayOf(-0.9f, 0f, 0f, 0f, 235f, 0f, -0.9f, 0f, 0f, 235f, 0f, 0f, -0.9f, 0f, 235f, 0f, 0f, 0f, 1f, 0f))
        )
        "sepia", "amber" -> ColorFilter.colorMatrix(
            ColorMatrix(floatArrayOf(0.95f, 0f, 0f, 0f, 0f, 0f, 0.88f, 0f, 0f, 0f, 0f, 0f, 0.72f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
        )
        else -> null
    }

    Box(
        Modifier.fillMaxSize().background(theme.bg).onGloballyPositioned {
            container = it.size; lookup.container = it.size; lookup.containerOrigin = it.positionInWindow()
        }
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { p ->
            val boxSize = remember { mutableStateOf(IntSize.Zero) }
            val data by produceState<Triple<Bitmap, Float, Float>?>(null, p, container.width) {
                if (container.width == 0) return@produceState
                value = withContext(Dispatchers.IO) {
                    mutex.withLock {
                        renderer.openPage(p).use { pg ->
                            val w = min(container.width * 3 / 2, 2200)
                            val h = (w.toFloat() * pg.height / pg.width).toInt()
                            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            AndroidCanvas(bm).drawColor(android.graphics.Color.WHITE)
                            pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            Triple(bm, pg.width.toFloat(), pg.height.toFloat())
                        }
                    }
                }
            }
            Box(
                Modifier.fillMaxSize().onGloballyPositioned { boxSize.value = it.size }
                    .pointerInput(p, data) {
                        detectTapGestures(
                            onTap = { off ->
                                if (lookup.state != null) { lookup.close(); return@detectTapGestures }
                                val f = off.x / size.width
                                when {
                                    prefs.tapZones && f < 0.25f -> scope.launch { pager.animateScrollToPage(max(0, p - 1)) }
                                    prefs.tapZones && f > 0.75f -> scope.launch { pager.animateScrollToPage(min(count - 1, p + 1)) }
                                    else -> ui = !ui
                                }
                            },
                            onLongPress = { off ->
                                val d = data ?: return@detectTapGestures
                                val bmW = d.first.width.toFloat()
                                val bmH = d.first.height.toFloat()
                                val sc = min(size.width / bmW, size.height / bmH)
                                val offX = (size.width - bmW * sc) / 2f
                                val offY = (size.height - bmH * sc) / 2f
                                val k = bmW / d.second * sc          // pdf points -> screen px
                                val px = (off.x - offX) / k
                                val py = (off.y - offY) / k
                                scope.launch {
                                    val words = withContext(Dispatchers.IO) { runCatching { textIndex.words(p) }.getOrDefault(emptyList()) }
                                    val hit = pickWord(words, px, py)
                                    if (hit == null) {
                                        android.widget.Toast.makeText(ctx, "No selectable text here", android.widget.Toast.LENGTH_SHORT).show()
                                        return@launch
                                    }
                                    fun r(w: PWord) = Rect(w.l * k + offX, w.t * k + offY, w.r * k + offX, w.b * k + offY)
                                    val sentenceRects = hit.third.first.map { r(it) }
                                    val wr = r(hit.third.second)
                                    val union = Rect(
                                        sentenceRects.minOf { it.left }, sentenceRects.minOf { it.top },
                                        sentenceRects.maxOf { it.right }, sentenceRects.maxOf { it.bottom },
                                    )
                                    selection = PdfSelection(p, sentenceRects, wr)
                                    ui = false
                                    lookup.lookup(hit.first, hit.second, union)
                                }
                            },
                        )
                    }
            ) {
                val d = data
                if (d != null) {
                    Image(
                        bitmap = d.first.asImageBitmap(), contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit, colorFilter = matrix,
                    )
                    val sel = selection
                    if (sel != null && sel.page == p) {
                        Canvas(Modifier.fillMaxSize()) {
                            sel.sentence.forEach { drawRect(Color(0x33FFCD40), it.topLeft, it.size) }
                            drawRect(Color(0x73FFAA00), sel.word.topLeft, sel.word.size)
                        }
                    }
                }
            }
        }

        if (prefs.showFooter && !ui) {
            Text(
                "${pager.currentPage + 1} / $count", color = theme.fg.copy(alpha = 0.55f), fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(6.dp),
            )
        }
        if (ui) {
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().background(theme.bg.copy(alpha = 0.96f)).statusBarsPadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.IconButton(onClick = { act.finish() }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = theme.fg) }
                Text(book.title, color = theme.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (onReflow != null) androidx.compose.material3.IconButton(onClick = { onReflow() }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.TextFields, "Text pages", tint = theme.fg) }
                androidx.compose.material3.IconButton(onClick = { showSettings = true }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Palette, "Settings", tint = theme.fg) }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(theme.bg.copy(alpha = 0.96f))
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Page ${pager.currentPage + 1} of $count", color = theme.fg.copy(alpha = 0.7f), fontSize = 12.sp)
                var drag by remember { mutableStateOf<Float?>(null) }
                Slider(
                    value = drag ?: pager.currentPage.toFloat(),
                    onValueChange = { drag = it },
                    onValueChangeFinished = { drag?.let { v -> scope.launch { pager.scrollToPage(v.toInt().coerceIn(0, count - 1)) } }; drag = null },
                    valueRange = 0f..max(1, count - 1).toFloat(),
                )
            }
        }
        LookupPanel(lookup, container, theme.bg, theme.fg, Modifier.align(Alignment.TopStart))
    }
    if (showSettings) ReadingSettingsSheet(onDismiss = { showSettings = false })
}

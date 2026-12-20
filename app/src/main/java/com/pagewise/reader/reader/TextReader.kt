package com.pagewise.reader.reader

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Book
import com.pagewise.reader.epub.EpubBook
import com.pagewise.reader.ui.ReadingSettingsSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.abs

private data class LayoutKey(val w: Int, val h: Int, val px: Float, val lh: Float, val font: String, val justify: Boolean, val color: Int)
private class TocEntry(val label: String, val chapter: Int, val depth: Int)

@OptIn(DelicateCoroutinesApi::class)
@Composable
fun TextReader(act: ReaderActivity, book: Book, onOriginal: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = Graph.prefs
    val cs = MaterialTheme.colorScheme
    val theme = rtheme(prefs.theme)
    val dens = LocalDensity.current.density

    // ---------- 1. extract text ----------
    var chapters by remember { mutableStateOf<List<TextChapter>?>(null) }
    var toc by remember { mutableStateOf<List<com.pagewise.reader.epub.TocItem>>(emptyList()) }
    var extract by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf<String?>(null) }
    val epubHolder = remember { arrayOfNulls<EpubBook>(1) }
    val imgCache = remember { HashMap<String, android.graphics.Bitmap>() }
    val imageLoader: (String) -> android.graphics.Bitmap? = { path ->
        synchronized(imgCache) {
            imgCache[path] ?: runCatching {
                val bytes = (if (path.startsWith("/")) java.io.File(path).readBytes() else epubHolder[0]?.read(path)) ?: return@runCatching null
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                var ss = 1
                while (maxOf(o.outWidth, o.outHeight) / ss > 1600) ss *= 2
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = ss })
            }.getOrNull()?.also { imgCache[path] = it }
        }
    }
    DisposableEffect(Unit) { onDispose { runCatching { epubHolder[0]?.close() } } }
    LaunchedEffect(book.id) {
        withContext(Dispatchers.IO) {
            runCatching {
                if (book.fmt == "epub") {
                    val e = EpubBook(File(book.path))
                    epubHolder[0] = e
                    chapters = Reflow.epub(e); toc = e.toc.toList()
                } else chapters = Reflow.pdf(ctx, book) { extract = it }
            }.onFailure { failed = it.message ?: "Could not read this file" }
        }
        val c = chapters
        if (c != null && c.sumOf { it.chars } < 200 && book.fmt == "pdf" && onOriginal != null) {
            Toast.makeText(ctx, "No selectable text in this PDF. Showing original pages.", Toast.LENGTH_LONG).show()
            onOriginal()
        }
    }

    // ---------- 2. layout ----------
    var size by remember { mutableStateOf(IntSize.Zero) }
    var paged by remember { mutableStateOf<PagedBook?>(null) }
    var cur by remember { mutableIntStateOf(0) }
    var anchor by remember {
        val p = book.pos
        mutableStateOf(if (p.startsWith("r")) p.drop(1).split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to (it.getOrNull(1)?.toIntOrNull() ?: 0) } else null)
    }
    val mPx = (prefs.margin * dens).toInt()
    val topPx = (30 * dens).toInt()
    val botPx = (46 * dens).toInt()
    val textPx = 18f * dens * prefs.fontSize / 100f
    val tf = when (prefs.font) { "sans" -> Typeface.SANS_SERIF; "mono" -> Typeface.MONOSPACE; "system" -> Typeface.DEFAULT; else -> Typeface.SERIF }
    val key = LayoutKey(size.width - 2 * mPx, size.height - topPx - botPx, textPx, prefs.lineHeight, prefs.font, prefs.justify, theme.fg.toArgb())
    LaunchedEffect(key, chapters) {
        val chs = chapters ?: return@LaunchedEffect
        if (size == IntSize.Zero || key.w < 100 || key.h < 100) return@LaunchedEffect
        if (paged != null) delay(150)
        val st = PageStyle(key.w, key.h, key.px, key.lh, tf, key.color, key.justify, imageLoader)
        val pb = withContext(Dispatchers.Default) { Paginator.build(chs, st) }
        val a = anchor ?: pb.anchorForFraction(book.progress)
        paged = pb
        cur = pb.pageOf(a.first, a.second)
        anchor = pb.anchorOf(cur)
    }

    // ---------- 3. state ----------
    val lookup = remember { LookupController(act, scope, book.title) }
    var hl by remember { mutableStateOf<Highlight?>(null) }
    var ui by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var hud by remember { mutableStateOf<Int?>(null) }
    val pv = remember { mutableFloatStateOf(0f) }
    var turning by remember { mutableStateOf(false) }
    var reachedEnd by remember { mutableStateOf(false) }
    var everEnded by remember { mutableStateOf(book.finished) }
    var saveJob by remember { mutableStateOf<Job?>(null) }
    var footerTick by remember { mutableIntStateOf(0) }
    var bhud by remember { mutableStateOf<String?>(null) }
    val curlX0 = remember { mutableFloatStateOf(0f) }
    val curlY0 = remember { mutableFloatStateOf(0f) }
    val curlY = remember { mutableFloatStateOf(0f) }
    var sel by remember { mutableStateOf<SelMenu?>(null) }

    // One slider position s in 0..1: the top 80% is normal brightness, the bottom 20% dims the screen further.
    fun adjustBrightness(delta: Float) {
        val s0 = if (prefs.dim > 0f) 0.2f - prefs.dim / 0.85f * 0.2f
        else {
            val b = if (prefs.brightness < 0f) runCatching { android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f) else prefs.brightness
            0.2f + ((b - 0.02f) / 0.98f).coerceIn(0f, 1f) * 0.8f
        }
        val s = (s0 + delta).coerceIn(0f, 1f)
        if (s >= 0.2f) { prefs.brightness = 0.02f + (s - 0.2f) / 0.8f * 0.98f; prefs.dim = 0f }
        else { prefs.brightness = 0.01f; prefs.dim = (0.2f - s) / 0.2f * 0.85f }
        act.applyWindowPrefs()
        bhud = if (prefs.dim > 0f) "Dimmed ${(prefs.dim / 0.85f * 100).toInt()}%" else "Brightness ${(prefs.brightness * 100).toInt()}%"
    }

    fun progressNow(): Float {
        val pb = paged ?: return book.progress
        if (reachedEnd) return 1f
        val a = anchor ?: return book.progress
        return pb.fraction(a.first, a.second)
    }

    fun save() {
        val a = anchor ?: return
        val pr = progressNow()
        val fin = everEnded || reachedEnd
        GlobalScope.launch(Dispatchers.IO) { Graph.repo.saveProgress(book.id, pr, "r${a.first}:${a.second}", fin) }
    }

    fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(500); save() }
    }

    fun commit(dir: Int) {
        val pb = paged ?: return
        cur = (cur + dir).coerceIn(0, pb.pageCount - 1)
        pv.floatValue = 0f
        anchor = pb.anchorOf(cur)
        reachedEnd = cur == pb.pageCount - 1
        if (reachedEnd) everEnded = true
        act.touch(); footerTick++
        scheduleSave()
    }

    fun turn(dir: Int) {
        val pb = paged ?: return
        if (turning) return
        lookup.close(); hl = null
        if (cur + dir !in 0 until pb.pageCount) {
            if (dir > 0) { reachedEnd = true; everEnded = true; ui = true; scheduleSave(); Toast.makeText(ctx, "End of book", Toast.LENGTH_SHORT).show() }
            return
        }
        if (prefs.pageAnim == "none") { commit(dir); return }
        curlX0.floatValue = size.width * 0.97f; curlY0.floatValue = size.height * 0.9f; curlY.floatValue = size.height * 0.86f
        turning = true
        scope.launch {
            animate(pv.floatValue, dir.toFloat(), animationSpec = tween(prefs.pageAnimMs, easing = FastOutSlowInEasing)) { v, _ -> pv.floatValue = v }
            commit(dir)
            turning = false
        }
    }

    fun jumpTo(chapter: Int, off: Int) {
        val pb = paged ?: return
        lookup.close(); hl = null
        cur = pb.pageOf(chapter, off); anchor = pb.anchorOf(cur); reachedEnd = cur == pb.pageCount - 1; act.touch(); footerTick++; scheduleSave()
    }

    DisposableEffect(Unit) {
        act.keyHandler = { code ->
            if (!prefs.volumeKeys) false else when (code) {
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> { turn(1); true }
                android.view.KeyEvent.KEYCODE_VOLUME_UP -> { turn(-1); true }
                else -> false
            }
        }
        onDispose { act.keyHandler = null; save() }
    }
    LaunchedEffect(lookup) { lookup.onClosed = { hl = null } }

    // ---------- 4. long-press lookup ----------
    fun lookupAt(pos: Offset) {
        val pb = paged ?: return
        val ch = pb.chapterOf(cur)
        val cl = pb.chapters[ch]
        val local = cur - pb.firstPage[ch]
        val layout = cl.layout
        val start = cl.pageStart[local]; val end = cl.endLine(local)
        val top = layout.getLineTop(start)
        val lx = pos.x - mPx; val ly = pos.y - topPx
        if (lx < -24 * dens || lx > pb.style.widthPx + 24 * dens || ly < 0 || ly + top > layout.getLineBottom(end - 1)) return
        val line = layout.getLineForVertical((ly + top).toInt()).coerceIn(start, end - 1)
        val off = layout.getOffsetForHorizontal(line, lx.coerceIn(0f, pb.style.widthPx.toFloat()))
        val text = cl.text
        val len = text.length
        fun isW(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '-'
        var i = off.coerceIn(0, len - 1)
        if (!isW(text[i]) && i > 0 && isW(text[i - 1])) i--
        if (!isW(text[i])) return
        var s = i; while (s > 0 && isW(text[s - 1])) s--
        var e = i + 1; while (e < len && isW(text[e])) e++
        while (s < e && !text[s].isLetterOrDigit()) s++
        while (e > s && !text[e - 1].isLetterOrDigit()) e--
        if (e <= s) return
        var ss = s
        while (ss > 0) {
            val c = text[ss - 1]
            if (c == '\n') break
            if ((c == '.' || c == '!' || c == '?' || c == '…') && text[ss].isWhitespace()) break
            ss--
        }
        while (ss < s && text[ss].isWhitespace()) ss++
        var se = e
        while (se < len) {
            val c = text[se]
            if (c == '\n') break
            se++
            if ((c == '.' || c == '!' || c == '?' || c == '…') && (se >= len || text[se].isWhitespace() || text[se] in "\"”’)")) break
        }
        if (se - ss > 500) { ss = maxOf(ss, s - 200); se = minOf(se, e + 250) }
        val word = text.subSequence(s, e).toString()
        val sentence = text.subSequence(ss, se).toString().replace('\n', ' ').trim()
        val fl = layout.getLineForOffset(ss).coerceIn(start, end - 1)
        val ll = layout.getLineForOffset(maxOf(ss, se - 1)).coerceIn(start, end - 1)
        val rect = Rect(
            mPx.toFloat(), (layout.getLineTop(fl) - top + topPx).toFloat(),
            (size.width - mPx).toFloat(), (layout.getLineBottom(ll) - top + topPx).toFloat(),
        )
        ui = false
        hl = Highlight(ch, ss, se, s, e)
        act.touch()
        if (prefs.holdAction == "menu") sel = SelMenu(word, sentence, rect, false, ch, ss, se, s, e) else lookup.lookup(word, sentence, rect)
    }

    // ---------- 5. drawing helpers ----------
    val primary = cs.primary.toArgb()
    val sFill = remember(primary) { Paint().apply { color = (primary and 0xFFFFFF) or (0x33 shl 24) } }
    val wFill = remember(primary) { Paint().apply { color = (primary and 0xFFFFFF) or (0x77 shl 24) } }
    val scratch = remember { Path() }
    val bg = remember(theme.id, prefs.texture, prefs.textureStrength, size) { PageBg(ctx, prefs, theme, maxOf(1, size.width), maxOf(1, size.height)) }
    val backTint = (theme.bg.toArgb() and 0xFFFFFF) or (0x8C shl 24)
    val drawPage: (android.graphics.Canvas, Int) -> Unit = { c, idx ->
        bg.draw(c, size.width, size.height)
        val pb = paged
        if (pb != null && idx in 0 until pb.pageCount) {
            val ch = pb.chapterOf(idx)
            c.save(); c.translate(mPx.toFloat(), topPx.toFloat())
            drawPageText(c, pb.chapters[ch], idx - pb.firstPage[ch], pb.style.widthPx, sFill, wFill, hl?.takeIf { it.chapter == ch }, scratch)
            c.restore()
        }
    }

    // ---------- 6. UI ----------
    Box(
        Modifier.fillMaxSize().background(theme.bg).onSizeChanged { size = it; lookup.container = it }
            .onGloballyPositioned { lookup.containerOrigin = it.positionInWindow() }
    ) {
        Box(Modifier.fillMaxSize()
            .pointerInput(mPx, topPx) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    act.touch()
                    val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var res = 0
                        while (res == 0) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.size >= 2 && ev.changes.count { it.pressed } >= 2) res = 3
                            else {
                                val ch = ev.changes[0]
                                if (ch.changedToUpIgnoreConsumed()) res = 1
                                else if ((ch.position - down.position).getDistance() > slop) res = 2
                            }
                        }
                        res
                    }
                    fun pinchStart() { hud = prefs.fontSize }
                    when (first) {
                        null -> {
                            if (!turning) lookupAt(down.position)
                            do { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() } } while (ev.changes.any { it.pressed })
                        }
                        1 -> {
                            val x = down.position.x / size.width
                            when {
                                sel != null -> { sel = null; hl = null }
                                lookup.state != null -> { lookup.close(); hl = null }
                                ui -> ui = false
                                prefs.tapZones && x < 0.28f -> turn(-1)
                                prefs.tapZones && x > 0.72f -> turn(1)
                                else -> ui = !ui
                            }
                        }
                        2 -> {
                            if (turning) return@awaitEachGesture
                            lookup.close(); hl = null; ui = false; sel = null
                            val vt = VelocityTracker()
                            vt.addPosition(down.uptimeMillis, down.position)
                            var dx = 0f
                            var pinched = false
                            val pb = paged
                            val curl = prefs.pageAnim == "curl"
                            var mode = if (down.position.x < size.width * 0.11f) 0 else 1   // left edge: vertical swipe = brightness
                            var prevY = down.position.y
                            curlX0.floatValue = down.position.x; curlY0.floatValue = down.position.y; curlY.floatValue = down.position.y
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.count { it.pressed } >= 2) { pinched = true; break }
                                val ch = ev.changes[0]
                                vt.addPosition(ch.uptimeMillis, ch.position)
                                dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                if (mode == 0 && (abs(dx) > slop || abs(dy) > slop)) mode = if (abs(dy) > abs(dx)) 2 else 1
                                if (mode == 2) {
                                    adjustBrightness(-(ch.position.y - prevY) / size.height * 1.1f); prevY = ch.position.y
                                    ch.consume(); if (!ch.pressed) break; continue
                                }
                                if (mode == 0) { if (!ch.pressed) break; continue }
                                curlY.floatValue = ch.position.y
                                var p = if (curl) {
                                    val rr = PageFx.radiusPx(dens); val ww = size.width.toFloat(); val hh = size.height.toFloat()
                                    val tl = PageFx.tilt(down.position.y, ch.position.y - down.position.y, hh)
                                    val clear = PageFx.clearTravel(ww, hh, down.position.y, tl, rr)
                                    if (dx <= 0f) PageFx.travelForFold(-dx, rr) / clear
                                    else -(1f - PageFx.travelForFold(ww + 2f * rr - dx, rr) / clear).coerceIn(0f, 1f)
                                } else (-dx / size.width)
                                p = p.coerceIn(-1f, 1f)
                                val dir = if (dx <= 0f) 1 else -1
                                if (pb == null || cur + dir !in 0 until pb.pageCount) p *= 0.15f
                                pv.floatValue = if (prefs.pageAnim == "none") 0f else p
                                ch.consume()
                                if (!ch.pressed) break
                            }
                            if (mode == 2) {
                                scope.launch { delay(900); bhud = null }
                            } else                             if (pinched) {
                                pv.floatValue = 0f
                                if (prefs.pinchZoom) { pinchStart(); pinchLoop(prefs.fontSize) { hud = it } }
                            } else {
                                val vx = vt.calculateVelocity().x
                                val p = if (prefs.pageAnim == "none") (-dx / size.width) else pv.floatValue
                                val dir = if (dx <= 0f) 1 else -1
                                val can = pb != null && cur + dir in 0 until pb.pageCount
                                val go = can && ((if (prefs.pageAnim == "curl") abs(dx) > size.width * 0.3f else abs(p) > 0.28f) || (abs(vx) > 1100f && (vx < 0) == (dir > 0)))
                                if (go) {
                                    turning = true
                                    val from = pv.floatValue
                                    scope.launch {
                                        if (prefs.pageAnim != "none")
                                            animate(from, dir.toFloat(), animationSpec = tween((prefs.pageAnimMs * (1f - abs(from))).toInt().coerceAtLeast(90), easing = FastOutSlowInEasing)) { v, _ -> pv.floatValue = v }
                                        commit(dir); turning = false
                                    }
                                } else if (pv.floatValue != 0f) {
                                    val f0 = pv.floatValue
                                    scope.launch { animate(f0, 0f, animationSpec = tween(160)) { v, _ -> pv.floatValue = v } }
                                }
                            }
                        }
                        3 -> {
                            lookup.close(); hl = null; ui = false
                            if (prefs.pinchZoom) { pinchStart(); pinchLoop(prefs.fontSize) { hud = it } }
                        }
                    }
                    // commit the font size chosen by the pinch
                    val h = hud
                    if (h != null) {
                        if (h != prefs.fontSize) prefs.fontSize = h
                        scope.launch { delay(900); if (hud == h) hud = null }
                    }
                }
            }
        ) {
            if (paged != null) {
                Canvas(Modifier.fillMaxSize()) {
                    drawIntoCanvas { cv ->
                        PageFx.draw(cv.nativeCanvas, size.width.toInt(), size.height.toInt(), pv.floatValue, cur, paged!!.pageCount, prefs.pageAnim, dens, backTint, curlX0.floatValue, curlY0.floatValue, curlY.floatValue, drawPage)
                    }
                }
            }
        }

        // loading / error
        if (paged == null) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (failed != null) Text("Can't open this book\n${failed}", color = theme.fg)
                else {
                    CircularProgressIndicator(color = cs.primary)
                    Text(if (book.fmt == "pdf" && extract > 0f) "Extracting text  ${(extract * 100).toInt()}%" else "Preparing pages", color = theme.fg.copy(alpha = 0.8f), fontSize = 13.sp)
                }
            }
        }

        // footer
        val pb = paged
        if (pb != null && prefs.showFooter && !ui) {
            footerTick.let {}
            val ch = pb.chapterOf(cur)
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = (prefs.margin).dp, vertical = 12.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(pb.chapters[ch].chapter.title, color = theme.fg.copy(alpha = 0.5f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${cur + 1} / ${pb.pageCount}   ${(progressNow() * 100).toInt()}%", color = theme.fg.copy(alpha = 0.5f), fontSize = 11.sp)
            }
        }

        // chrome
        if (ui && pb != null) {
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().background(theme.bg.copy(alpha = 0.97f)).statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { act.finish() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = theme.fg) }
                Text(book.title, color = theme.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (onOriginal != null) IconButton(onClick = { prefs.pdfOriginal = true; onOriginal() }) { Icon(Icons.Outlined.PictureAsPdf, "Original pages", tint = theme.fg) }
                IconButton(onClick = { showToc = true }) { Icon(Icons.Outlined.Menu, "Contents", tint = theme.fg) }
                IconButton(onClick = { showSettings = true }) { Icon(Icons.Outlined.TextFields, "Text settings", tint = theme.fg) }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(theme.bg.copy(alpha = 0.97f)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Row {
                    Text(pb.chapters[pb.chapterOf(cur)].chapter.title, color = theme.fg.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("Page ${cur + 1} of ${pb.pageCount}", color = theme.fg.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                var drag by remember { mutableStateOf<Float?>(null) }
                Slider(
                    value = drag ?: progressNow(), onValueChange = { drag = it },
                    onValueChangeFinished = { drag?.let { val a = pb.anchorForFraction(it); jumpTo(a.first, a.second) }; drag = null },
                )
            }
        }

        // pinch HUD
        hud?.let { h ->
            Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(18.dp), color = cs.inverseSurface.copy(alpha = 0.92f)) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Aa", color = cs.inverseOnSurface, fontSize = (14 + (h - 60) / 12).sp, fontWeight = FontWeight.Bold)
                    Text("$h%", color = cs.inverseOnSurface, fontSize = 13.sp)
                }
            }
        }

        bhud?.let { t ->
            Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(18.dp), color = cs.inverseSurface.copy(alpha = 0.92f)) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Brightness6, null, tint = cs.inverseOnSurface)
                    Text("  $t", color = cs.inverseOnSurface, fontSize = 14.sp)
                }
            }
        }

        LookupPanel(lookup, size, theme.bg, theme.fg, Modifier.align(Alignment.TopStart))

        sel?.let { m ->
            SelectionBar(
                m, size,
                onToggle = {
                    val n = m.copy(sentenceMode = !m.sentenceMode)
                    sel = n
                    hl = if (n.sentenceMode) Highlight(m.ch, m.ss, m.se, m.ss, m.se) else Highlight(m.ch, m.ss, m.se, m.s, m.e)
                },
                onDict = { sel = null; lookup.lookup(m.word, m.sentence, m.rect) },
            )
        }
    }

    if (showToc && paged != null) {
        val pb = paged!!
        val entries = remember(toc, chapters) {
            val chs = chapters.orEmpty()
            val mapped = toc.map { t -> TocEntry(t.label, chs.indexOfFirst { it.spine >= t.spineIndex }.let { if (it < 0) chs.lastIndex else it }, t.depth) }
            if (mapped.isEmpty() || book.fmt != "epub") chs.mapIndexed { i, c -> TocEntry(c.title, i, 0) } else mapped
        }
        AlertDialog(
            onDismissRequest = { showToc = false },
            confirmButton = { TextButton(onClick = { showToc = false }) { Text("Close") } },
            title = { Text("Contents") },
            text = {
                LazyColumn {
                    itemsIndexed(entries) { _, t ->
                        Text(
                            t.label,
                            modifier = Modifier.fillMaxWidth().clickable { showToc = false; jumpTo(t.chapter, 0) }.padding(start = (t.depth * 14).dp, top = 10.dp, bottom = 10.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )
    }
    if (showSettings) ReadingSettingsSheet(onDismiss = { showSettings = false })
}

/** Tracks two fingers; reports the font size (percent, snapped to 5) that matches how far they moved apart or together. */
private suspend fun AwaitPointerEventScope.pinchLoop(startSize: Int, onSize: (Int) -> Unit) {
    var startSpan = -1f
    while (true) {
        val ev = awaitPointerEvent()
        val pts = ev.changes.filter { it.pressed }
        if (pts.size < 2) break
        val span = (pts[0].position - pts[1].position).getDistance()
        if (startSpan < 0f) startSpan = maxOf(span, 24f)
        val r = span / startSpan
        val target = if (abs(r - 1f) < 0.06f) startSize else ((startSize * r) / 5f).toInt() * 5
        onSize(target.coerceIn(60, 300))
        ev.changes.forEach { it.consume() }
    }
}

private data class SelMenu(val word: String, val sentence: String, val rect: Rect, val sentenceMode: Boolean, val ch: Int, val ss: Int, val se: Int, val s: Int, val e: Int)

/** Floating actions shown on press-and-hold when dictionary lookup is switched off. */
@Composable
private fun SelectionBar(m: SelMenu, container: IntSize, onToggle: () -> Unit, onDict: () -> Unit) {
    val ctx = LocalContext.current
    val d = LocalDensity.current
    val text = if (m.sentenceMode) m.sentence else m.word
    val w = with(d) { 252.dp.roundToPx() }
    val h = with(d) { 52.dp.roundToPx() }
    val gap = with(d) { 14.dp.roundToPx() }
    val x = ((m.rect.left + m.rect.right) / 2f - w / 2f).toInt().coerceIn(8, maxOf(8, container.width - w - 8))
    val y = if (m.rect.top - h - gap > 0) (m.rect.top - h - gap).toInt() else (m.rect.bottom + gap).toInt()
    fun safe(block: () -> Unit) { runCatching(block).onFailure { Toast.makeText(ctx, "Nothing can handle that", Toast.LENGTH_SHORT).show() } }
    Surface(
        Modifier.offset { IntOffset(x, y) }.absorbTouches(), shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 10.dp,
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val tint = MaterialTheme.colorScheme.inverseOnSurface
            IconButton(onClick = {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
                Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Outlined.ContentCopy, "Copy", tint = tint) }
            IconButton(onClick = onDict) { Icon(Icons.Outlined.Translate, "Dictionary", tint = tint) }
            IconButton(onClick = {
                safe {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, text).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }) { Icon(Icons.Outlined.Search, "Search the web", tint = tint) }
            IconButton(onClick = {
                safe {
                    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                    ctx.startActivity(android.content.Intent.createChooser(i, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }) { Icon(Icons.Outlined.Share, "Share", tint = tint) }
            IconButton(onClick = onToggle) { Icon(Icons.Outlined.UnfoldMore, if (m.sentenceMode) "Word only" else "Whole sentence", tint = tint) }
        }
    }
}

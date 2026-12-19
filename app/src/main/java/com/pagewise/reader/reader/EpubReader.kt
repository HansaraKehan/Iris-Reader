package com.pagewise.reader.reader

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Book
import com.pagewise.reader.epub.EpubBook
import com.pagewise.reader.ui.ReadingSettingsSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

class EpubController(
    val act: ReaderActivity,
    val book: Book,
    val epub: EpubBook,
    val lookup: LookupController,
    private val js: String,
    private val scope: CoroutineScope,
) {
    lateinit var web: WebView
    var spine by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var pages by mutableIntStateOf(1)
    var ready by mutableStateOf(false)
    var ui by mutableStateOf(false)
    private var pFrac = 0f
    private var pAnchor: String? = null
    private var saveJob: Job? = null
    private var reachedEnd = false
    private val main = Handler(Looper.getMainLooper())
    val density = act.resources.displayMetrics.density

    fun post(r: () -> Unit) { main.post(r) }

    fun restore() {
        val p = book.pos.split(":")
        load(p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toFloatOrNull() ?: 0f)
    }

    fun load(index: Int, frac: Float = 0f, anchor: String? = null) {
        spine = index.coerceIn(0, epub.spine.lastIndex)
        pFrac = frac; pAnchor = anchor
        ready = false
        lookup.close()
        web.loadUrl("https://epub.local/book/" + Uri.encode(epub.spine[spine], "/"))
    }

    fun cfgJson(): String {
        val p = Graph.prefs
        val t = rtheme(p.theme)
        val (tex, cover) = textureCss(p, t)
        return JSONObject().apply {
            put("bg", t.bg.hex()); put("fg", t.fg.hex()); put("link", t.link.hex())
            put("font", fontCss(p.font)); put("size", p.fontSize); put("lh", p.lineHeight.toDouble())
            put("margin", p.margin); put("marginV", 30); put("paged", p.pagedMode)
            put("texture", tex); put("texCover", cover); put("tapZones", p.tapZones)
        }.toString()
    }

    fun applyCfg() {
        if (::web.isInitialized) {
            web.setBackgroundColor(rtheme(Graph.prefs.theme).bg.toArgb())
            web.evaluateJavascript("if(window.pwApply)pwApply(${cfgJson()})", null)
        }
    }

    fun onPageFinished(url: String?) {
        if (url == null || !url.startsWith("https://epub.local/book/")) return
        web.evaluateJavascript(js, null)
        val a = pAnchor?.let { JSONObject.quote(it) } ?: "null"
        web.evaluateJavascript("pwApply(${cfgJson()});pwStart($pFrac,$a)", null)
    }

    fun edge(dir: Int) {
        if (dir > 0) {
            if (spine < epub.spine.lastIndex) load(spine + 1, 0f)
            else { reachedEnd = true; ui = true; scheduleSave(); Toast.makeText(act, "End of book", Toast.LENGTH_SHORT).show() }
        } else if (spine > 0) load(spine - 1, 1f)
    }

    fun next() { if (::web.isInitialized) web.evaluateJavascript("pwNext()", null) }
    fun prev() { if (::web.isInitialized) web.evaluateJavascript("pwPrev()", null) }

    fun progress(): Float {
        val frac = if (pages > 0) page.toFloat() / pages else 0f
        return ((spine + frac) / epub.spine.size).coerceIn(0f, 1f)
    }

    fun onPos(p: Int, n: Int) {
        page = p; pages = n
        act.touch()
        if (spine == epub.spine.lastIndex && p >= n - 1) reachedEnd = true
        scheduleSave()
    }

    fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(600)
            flush()
        }
    }

    suspend fun flush() = withContext(Dispatchers.IO) {
        val frac = if (pages > 0) page.toFloat() / pages else 0f
        Graph.repo.saveProgress(book.id, if (reachedEnd) 1f else progress(), "$spine:$frac", book.finished || reachedEnd)
    }

    fun goToc(i: com.pagewise.reader.epub.TocItem) {
        if (i.spineIndex == spine && i.anchor != null) web.evaluateJavascript("pwGoAnchor(${JSONObject.quote(i.anchor)})", null)
        else load(i.spineIndex, 0f, i.anchor)
    }

    fun chapterTitle(): String =
        epub.toc.lastOrNull { it.spineIndex <= spine }?.label ?: ""

    fun seek(v: Float) {
        val t = v * epub.spine.size
        val idx = t.toInt().coerceIn(0, epub.spine.lastIndex)
        load(idx, (t - idx).coerceIn(0f, 0.999f))
    }
}

class EpubBridge(private val c: EpubController) {
    @JavascriptInterface fun onPos(page: Int, pages: Int) = c.post { c.onPos(page, pages) }
    @JavascriptInterface fun onReady(pages: Int) = c.post { c.ready = true; c.pages = pages }
    @JavascriptInterface fun onEdge(dir: Int) = c.post { c.edge(dir) }
    @JavascriptInterface fun onSwipe(dir: Int) = c.post { c.lookup.close() }
    @JavascriptInterface fun onTap(zone: Int) = c.post {
        if (c.lookup.state != null) { c.lookup.close(); c.web.evaluateJavascript("pwClear()", null); if (zone == 0) return@post }
        if (zone == 0) c.ui = !c.ui else c.ui = false
    }

    @JavascriptInterface
    fun onLookup(word: String, sentence: String, sl: Double, st: Double, sr: Double, sb: Double, wl: Double, wt: Double, wr: Double, wb: Double) = c.post {
        val d = c.density
        c.ui = false
        c.lookup.lookup(word, sentence, Rect((sl * d).toFloat(), (st * d).toFloat(), (sr * d).toFloat(), (sb * d).toFloat()))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubReader(act: ReaderActivity, book: Book) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val epub = remember { runCatching { EpubBook(File(book.path)) }.getOrNull() }
    if (epub == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Can't open this EPUB") }
        return
    }
    DisposableEffect(Unit) { onDispose { runCatching { epub.close() } } }

    val js = remember { ctx.assets.open("reader.js").bufferedReader().readText() }
    val lookup = remember { LookupController(act, scope, book.title) }
    val ctl = remember { EpubController(act, book, epub, lookup, js, scope) }
    val prefs = Graph.prefs
    val theme = rtheme(prefs.theme)
    var container by remember { mutableStateOf(IntSize.Zero) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    // volume keys turn pages
    DisposableEffect(Unit) {
        act.keyHandler = { code ->
            when (code) {
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> { ctl.next(); true }
                android.view.KeyEvent.KEYCODE_VOLUME_UP -> { ctl.prev(); true }
                else -> false
            }
        }
        onDispose { act.keyHandler = null; runCatching { scope.launch { ctl.flush() } } }
    }
    DisposableEffect(Unit) { onDispose { runCatching { ctl.web.destroy() } } }

    // re-apply when any reading setting changes
    val key = listOf(prefs.theme, prefs.font, prefs.fontSize, prefs.lineHeight, prefs.margin, prefs.texture, prefs.textureStrength, prefs.pagedMode, prefs.tapZones)
    LaunchedEffect(key) { if (ctl.ready) ctl.applyCfg() }

    Box(
        Modifier
            .fillMaxSize()
            .background(theme.bg)
            .onGloballyPositioned {
                container = it.size
                lookup.container = it.size
                lookup.containerOrigin = it.positionInWindow()
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    ctl.web = this
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    settings.textZoom = 100
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    setBackgroundColor(theme.bg.toArgb())
                    isLongClickable = false
                    setOnLongClickListener { true }
                    isHapticFeedbackEnabled = false
                    addJavascriptInterface(EpubBridge(ctl), "PWB")
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                            val u = req.url
                            val empty = WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            if (u.host != "epub.local") return empty
                            val path = u.path ?: return empty
                            return when {
                                path.startsWith("/__tex/") -> runCatching {
                                    val n = path.removePrefix("/__tex/")
                                    val bytes = c.assets.open("textures/$n").readBytes()
                                    WebResourceResponse(if (n.endsWith("png")) "image/png" else "image/jpeg", null, ByteArrayInputStream(bytes))
                                }.getOrDefault(empty)
                                path.startsWith("/book/") -> {
                                    val rel = path.removePrefix("/book/")
                                    val bytes = epub.read(rel)
                                        ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                                    val mime = epub.mime(rel)
                                    val text = mime.startsWith("text") || mime.contains("xml") || mime.contains("javascript")
                                    WebResourceResponse(mime, if (text) "utf-8" else null, ByteArrayInputStream(bytes))
                                }
                                else -> empty
                            }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                            val u = req.url
                            if (u.host == "epub.local" && u.path?.startsWith("/book/") == true) {
                                val idx = epub.spineIndexOf(u.path!!.removePrefix("/book/"))
                                if (idx >= 0) {
                                    if (idx == ctl.spine && u.fragment != null) ctl.web.evaluateJavascript("pwGoAnchor(${JSONObject.quote(u.fragment!!)})", null)
                                    else ctl.post { ctl.load(idx, 0f, u.fragment) }
                                }
                            }
                            return true
                        }

                        override fun onPageFinished(view: WebView, url: String?) = ctl.onPageFinished(url)
                    }
                    ctl.restore()
                }
            },
            onRelease = { },
        )

        // footer
        if (prefs.showFooter && !ctl.ui) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 6.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    ctl.chapterTitle(), color = theme.fg.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                val pct = (ctl.progress() * 100).toInt()
                val pg = if (prefs.pagedMode) "${ctl.page + 1}/${ctl.pages}  ·  " else ""
                Text("$pg$pct%", color = theme.fg.copy(alpha = 0.55f), fontSize = 11.sp)
            }
        }

        // top + bottom chrome
        if (ctl.ui) {
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().background(theme.bg.copy(alpha = 0.96f)).statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("←", color = theme.fg, fontSize = 22.sp, modifier = Modifier.clickable { act.finish() }.padding(12.dp))
                    Text(book.title, color = theme.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("☰", color = theme.fg, fontSize = 20.sp, modifier = Modifier.clickable { showToc = true }.padding(12.dp))
                    Text("Aa", color = theme.fg, fontSize = 18.sp, modifier = Modifier.clickable { showSettings = true }.padding(12.dp))
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(theme.bg.copy(alpha = 0.96f))
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(ctl.chapterTitle(), color = theme.fg.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                var drag by remember { mutableStateOf<Float?>(null) }
                Slider(
                    value = drag ?: ctl.progress(),
                    onValueChange = { drag = it },
                    onValueChangeFinished = { drag?.let { ctl.seek(it) }; drag = null },
                )
            }
        }

        LookupPanel(lookup, container, theme.bg, theme.fg, Modifier.align(Alignment.TopStart))
    }

    LaunchedEffect(lookup) { lookup.onClosed = { ctl.web.evaluateJavascript("pwClear()", null) } }

    if (showToc) {
        AlertDialog(
            onDismissRequest = { showToc = false },
            confirmButton = { TextButton(onClick = { showToc = false }) { Text("Close") } },
            title = { Text("Contents") },
            text = {
                if (epub.toc.isEmpty()) Text("This book has no table of contents.")
                else LazyColumn {
                    itemsIndexed(epub.toc) { _, t ->
                        Text(
                            t.label,
                            modifier = Modifier.fillMaxWidth().clickable { showToc = false; ctl.goToc(t) }
                                .padding(start = (t.depth * 14).dp, top = 9.dp, bottom = 9.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )
    }
    if (showSettings) ReadingSettingsSheet(onDismiss = { showSettings = false })
}

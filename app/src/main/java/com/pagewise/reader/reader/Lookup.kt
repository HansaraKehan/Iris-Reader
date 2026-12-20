package com.pagewise.reader.reader

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect as AndroidRect
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.view.ScaleGestureDetector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pagewise.reader.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

class LookupState(
    val word: String,
    val sentence: String,
    val anchor: Rect?,                 // sentence bounds in container pixels
    val results: List<DictResult>?,    // null while loading
    val noDictionary: Boolean = false,
)

typealias DictResult = com.pagewise.reader.dict.DictResult

/** Where to put a floating window so it never covers the selected sentence. Returns (top, height) in px. */
fun placePanel(anchor: Rect?, container: IntSize, maxH: Int, minH: Int, gap: Int): Pair<Int, Int> {
    if (anchor == null) return (container.height - maxH) to maxH
    val above = anchor.top.toInt() - gap
    val below = container.height - anchor.bottom.toInt() - gap
    return when {
        below >= maxH -> (anchor.bottom.toInt() + gap) to maxH
        above >= maxH -> (anchor.top.toInt() - gap - maxH) to maxH
        below >= above -> {
            val h = below.coerceAtLeast(minH).coerceAtMost(maxH)
            (anchor.bottom.toInt() + gap).coerceAtMost(container.height - h) to h
        }
        else -> {
            val h = above.coerceAtLeast(minH).coerceAtMost(maxH)
            (anchor.top.toInt() - gap - h).coerceAtLeast(0) to h
        }
    }
}

class LookupController(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val bookTitle: String,
) {
    var state by mutableStateOf<LookupState?>(null)
        private set
    var container = IntSize.Zero
    var containerOrigin = Offset.Zero
    var onClosed: (() -> Unit)? = null

    fun close() {
        if (state != null) { state = null; onClosed?.invoke() }
    }

    fun lookup(word: String, sentence: String, anchor: Rect?) {
        val prefs = Graph.prefs
        val ids = listOf(prefs.dictA, prefs.dictB).filter { it.isNotBlank() }.distinct()
        val external = prefs.lookupMode == "external" && listOf(prefs.extAppA, prefs.extAppB).any { it.isNotBlank() }
        if (external) {
            state = null
            launchExternal(word, anchor)
            scope.launch { saveWord(word, sentence, ids) }
            return
        }
        state = LookupState(word, sentence, anchor, null, noDictionary = ids.isEmpty())
        scope.launch {
            val res = ids.mapNotNull { Graph.dicts.lookup(it, word) }
            state = LookupState(word, sentence, anchor, res, noDictionary = ids.isEmpty())
            saveWord(word, sentence, ids, res)
        }
    }

    /** A link inside a dictionary entry: look that word up, keeping the panel where it is. */
    fun follow(word: String) {
        val s = state ?: return
        state = LookupState(word, s.sentence, s.anchor, null)
        scope.launch {
            val ids = listOf(Graph.prefs.dictA, Graph.prefs.dictB).filter { it.isNotBlank() }.distinct()
            state = LookupState(word, s.sentence, s.anchor, ids.mapNotNull { Graph.dicts.lookup(it, word) })
        }
    }

    private suspend fun saveWord(word: String, sentence: String, ids: List<String>, known: List<DictResult>? = null) {
        val res = known ?: ids.mapNotNull { Graph.dicts.lookup(it, word) }
        val first = res.firstOrNull { it.html != null }
        val meaning = first?.html?.let { com.pagewise.reader.dict.TextClean.meaning(it, word) } ?: ""
        withContext(Dispatchers.IO) {
            Graph.repo.recordLookup(word, meaning, first?.dictName ?: "", sentence.take(400), bookTitle)
        }
        com.pagewise.reader.work.WordsWidget.refresh(activity)
    }

    // ---------- external dictionary apps in floating windows ----------
    private fun launchExternal(word: String, anchor: Rect?) {
        val prefs = Graph.prefs
        val apps = listOf(prefs.extAppA, prefs.extAppB).filter { it.isNotBlank() }.distinct()
        val maxH = (container.height * prefs.panelHeightPct / 100f).toInt()
        val (top, h) = placePanel(anchor, container, maxH, (140 * activity.resources.displayMetrics.density).toInt(), 12)
        val screenW = activity.resources.displayMetrics.widthPixels
        val slotH = h / apps.size
        apps.forEachIndexed { i, pkg ->
            val y = containerOrigin.y.toInt() + top + i * slotH
            if (!ExternalDict.launch(activity, pkg, word, y, slotH, screenW, i)) {
                Toast.makeText(activity, "Can't open $pkg", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

object ExternalDict {
    data class AppInfo(val pkg: String, val label: String)

    /** Installed apps that can show a word: ColorDict-style, PROCESS_TEXT, or SEARCH handlers. */
    fun installed(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val set = LinkedHashMap<String, AppInfo>()
        fun add(i: Intent) {
            pm.queryIntentActivities(i, 0).forEach {
                val p = it.activityInfo.packageName
                if (p != ctx.packageName) set[p] = AppInfo(p, it.loadLabel(pm).toString())
            }
        }
        add(Intent("colordict.intent.action.SEARCH"))
        add(Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain"))
        return set.values.sortedBy { it.label.lowercase() }
    }

    fun launch(activity: Activity, pkg: String, word: String, y: Int, h: Int, screenW: Int, slot: Int): Boolean {
        val pm = activity.packageManager
        var intent: Intent = Intent("colordict.intent.action.SEARCH").setPackage(pkg)
        if (intent.resolveActivity(pm) != null) {
            intent.putExtra("EXTRA_QUERY", word)
                .putExtra("EXTRA_FULLSCREEN", false)
                .putExtra("EXTRA_HEIGHT", h)
                .putExtra("EXTRA_GRAVITY", Gravity.TOP)
                .putExtra("EXTRA_MARGIN_TOP", y)
        } else {
            intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setPackage(pkg)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, word)
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            if (intent.resolveActivity(pm) == null) {
                intent = Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, word)
                if (intent.resolveActivity(pm) == null) return false
            }
        }
        val extra = if (slot > 0) Intent.FLAG_ACTIVITY_MULTIPLE_TASK else 0
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or extra)
        // Freeform-capable devices honour these bounds; others just open the app normally.
        val opts = runCatching { ActivityOptions.makeBasic().setLaunchBounds(AndroidRect(0, y, screenW, y + h)).toBundle() }.getOrNull()
        return runCatching { activity.startActivity(intent, opts); true }.getOrDefault(false)
    }
}

fun Modifier.absorbTouches(): Modifier = this.pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent() } } }

/** Popup colours from the user's popup settings: theme, background override and text contrast. */
fun popupColors(readerBg: Color, readerFg: Color): Pair<Color, Color> {
    val p = Graph.prefs
    val dark = systemDark()
    var bg = when (p.popupTheme) {
        "auto" -> if (dark) Color(0xFF1F2124) else Color(0xFFFFFFFF)
        "light" -> Color(0xFFFFFFFF)
        "dark" -> Color(0xFF1F2124)
        "sepia" -> Color(0xFFF4ECD8)
        "black" -> Color(0xFF000000)
        else -> readerBg
    }
    when (p.popupBg) {
        "white" -> bg = Color(0xFFFFFFFF)
        "cream" -> bg = Color(0xFFFFF8E7)
        "mist" -> bg = Color(0xFFE9EEF2)
        "graphite" -> bg = Color(0xFF2B2F36)
        "black" -> bg = Color(0xFF000000)
    }
    val light = (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) > 0.55f
    val extreme = if (light) Color.Black else Color.White
    val soft = androidx.compose.ui.graphics.lerp(extreme, bg, 0.38f)
    val fg = androidx.compose.ui.graphics.lerp(soft, extreme, (p.popupContrast / 100f).coerceIn(0f, 1f))
    return bg to fg
}

@Composable
fun LookupPanel(
    ctl: LookupController,
    container: IntSize,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    val st = ctl.state ?: return
    val prefs = Graph.prefs
    val density = LocalDensity.current
    val maxH = (container.height * prefs.panelHeightPct / 100f).toInt()
    val (top, h) = placePanel(st.anchor, container, maxH, with(density) { 150.dp.roundToPx() }, with(density) { 14.dp.roundToPx() })
    val (panelBg, panelFg) = popupColors(bg, fg)
    val widthPx = (container.width * prefs.popupWidthPct / 100f).toInt()

    Surface(
        modifier = modifier
            .offset { IntOffset((container.width - widthPx) / 2, top) }
            .width(with(density) { widthPx.toDp() })
            .height(with(density) { h.toDp() })
            .absorbTouches(),
        shape = RoundedCornerShape(20.dp),
        color = panelBg,
        shadowElevation = 14.dp,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 2.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(st.word, color = panelFg, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.weight(1f), maxLines = 1)
                IconButton(onClick = { prefs.popupScale = (prefs.popupScale - 10).coerceAtLeast(60) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.ZoomOut, "Smaller text", tint = panelFg.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { prefs.popupScale = (prefs.popupScale + 10).coerceAtMost(300) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.ZoomIn, "Larger text", tint = panelFg.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { ctl.close() }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Close, "Close", tint = panelFg, modifier = Modifier.size(22.dp))
                }
            }
            HorizontalDivider(color = panelFg.copy(alpha = 0.12f))
            when {
                st.results == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(modifier = Modifier.size(28.dp), color = panelFg) }
                st.noDictionary -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("No dictionary selected.\nAdd one in Settings, Dictionaries.", color = panelFg.copy(alpha = 0.8f))
                }
                else -> Column(Modifier.fillMaxSize()) {
                    st.results.forEachIndexed { i, r ->
                        if (i > 0) HorizontalDivider(color = panelFg.copy(alpha = 0.18f), thickness = 2.dp)
                        DictPane(
                            r, panelBg, panelFg, ctl::follow,
                            Modifier.weight(1f).fillMaxWidth(),
                            showName = st.results.size > 1,
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun DictPane(res: DictResult, bg: Color, fg: Color, onWord: (String) -> Unit, modifier: Modifier, showName: Boolean) {
    Column(modifier) {
        if (showName) Text(res.dictName, color = fg.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp))
        if (res.html == null) {
            Text("No entry in ${res.dictName}", color = fg.copy(alpha = 0.6f), modifier = Modifier.padding(16.dp))
        } else {
            val key = res.dictId + res.html.hashCode() + bg.hashCode() + fg.hashCode()
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.setSupportZoom(false)
                        settings.textZoom = Graph.prefs.popupScale
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        // pinch to scale the text; the size is remembered
                        val sgd = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(d: ScaleGestureDetector): Boolean {
                                settings.textZoom = (settings.textZoom * d.scaleFactor).toInt().coerceIn(60, 300)
                                return true
                            }

                            override fun onScaleEnd(d: ScaleGestureDetector) { Graph.prefs.popupScale = settings.textZoom }
                        })
                        setOnTouchListener { v, ev ->
                            sgd.onTouchEvent(ev)
                            if (sgd.isInProgress) { v.parent?.requestDisallowInterceptTouchEvent(true); true } else false
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                                val u = req.url
                                if (u.host != "dict.local") return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                val id = u.pathSegments.firstOrNull() ?: return null
                                val rel = Uri.decode(u.path.orEmpty().removePrefix("/$id/"))
                                val r = Graph.dicts.resource(id, rel) ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                                return WebResourceResponse(r.first, if (r.first.startsWith("text") || r.first.contains("javascript")) "utf-8" else null, ByteArrayInputStream(r.second))
                            }

                            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                                val u = req.url.toString()
                                when {
                                    u.startsWith("entry://") -> onWord(Uri.decode(u.removePrefix("entry://").substringBefore('#')).trim('/'))
                                    u.startsWith("sound://") -> playSound(view.context, res.dictId, Uri.decode(u.removePrefix("sound://")).trimStart('/'))
                                    u.startsWith("https://dict.local/") -> return false
                                }
                                return true
                            }
                        }
                    }
                },
                update = { web ->
                    if (web.tag != key) {
                        web.tag = key
                        val page = Graph.dicts.page(res.dictId, res.html, bg.hex(), fg.hex(), bg.luminance() < 0.5f)
                        web.loadDataWithBaseURL("https://dict.local/${res.dictId}/", page, "text/html", "utf-8", null)
                    }
                    val z = Graph.prefs.popupScale
                    if (web.settings.textZoom != z) web.settings.textZoom = z
                },
                onRelease = { it.destroy() },
            )
        }
    }
}

private fun playSound(ctx: Context, dictId: String, name: String) {
    val r = Graph.dicts.resource(dictId, name) ?: return
    runCatching {
        val f = File(ctx.cacheDir, "snd_" + name.hashCode() + "." + name.substringAfterLast('.', "mp3"))
        f.writeBytes(r.second)
        MediaPlayer().apply {
            setDataSource(f.path)
            setOnCompletionListener { it.release() }
            prepare(); start()
        }
    }
}

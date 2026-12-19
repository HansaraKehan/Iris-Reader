package com.pagewise.reader.reader

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Book
import com.pagewise.reader.ui.PagewiseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ReaderActivity : ComponentActivity() {
    var keyHandler: ((Int) -> Boolean)? = null
    private var book: Book? = null
    private var lastAct = 0L
    private var pendingSec = 0
    private var resumed = false
    private var ticker: Job? = null

    /** Call on any reading interaction: reading time only counts while the user is actively turning pages. */
    fun touch() { lastAct = SystemClock.elapsedRealtime() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra("id")
        val b = id?.let { Graph.repo.book(it) }
        if (b == null) { finish(); return }
        book = b
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        applyWindowPrefs()
        setContent {
            PagewiseTheme {
                if (b.fmt == "epub") TextReader(this, b)
                else {
                    var original by remember { mutableStateOf(Graph.prefs.pdfOriginal) }
                    if (original) PdfReader(this, b, onReflow = { Graph.prefs.pdfOriginal = false; original = false })
                    else TextReader(this, b, onOriginal = { original = true })
                }
            }
        }
    }

    fun applyWindowPrefs() {
        val p = Graph.prefs
        window.attributes = window.attributes.apply { screenBrightness = if (p.brightness < 0) -1f else p.brightness.coerceIn(0.02f, 1f) }
        if (p.keepScreenOn) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        touch()
        applyWindowPrefs()
        ticker?.cancel()
        ticker = lifecycleScope.launch {
            while (isActive) {
                delay(5000)
                if (resumed && SystemClock.elapsedRealtime() - lastAct < 180_000) {
                    pendingSec += 5
                    if (pendingSec >= 30) flushTime()
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        ticker?.cancel()
        flushTime()
    }

    private fun flushTime() {
        val s = pendingSec
        val id = book?.id ?: return
        if (s <= 0) return
        pendingSec = 0
        lifecycleScope.launch(Dispatchers.IO) { Graph.repo.addSeconds(id, s) }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        if (keyHandler?.invoke(keyCode) == true) true else super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) && keyHandler != null) true
        else super.onKeyUp(keyCode, event)
}

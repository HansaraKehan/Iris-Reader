package com.pagewise.reader

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.pagewise.reader.data.Book
import com.pagewise.reader.data.Library
import com.pagewise.reader.data.Status
import com.pagewise.reader.reader.ReaderActivity
import com.pagewise.reader.ui.AppState
import com.pagewise.reader.ui.HomeScreen
import com.pagewise.reader.ui.LibraryScreen
import com.pagewise.reader.ui.PagewiseTheme
import com.pagewise.reader.ui.SettingsScreen
import com.pagewise.reader.ui.WordsScreen
import com.pagewise.reader.work.WordsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val state = AppState()
    private var tabRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        // refresh books/stats/words now and every few seconds while the app is on screen
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) { reload(); delay(10_000) }
            }
        }
        setContent { PagewiseTheme { Root() } }
    }

    override fun onStop() {
        super.onStop()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { com.pagewise.reader.data.Backup.autoSave(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        i.getStringExtra("tab")?.let { tabRequest = it }
        if (i.action == Intent.ACTION_VIEW && i.data != null) {
            val uri = i.data!!
            i.data = null
            lifecycleScope.launch {
                val b = Library.import(this@MainActivity, Graph.repo, uri)
                reload()
                if (b != null) open(b) else Toast.makeText(this@MainActivity, "Can't open that file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun reload() {
        val (b, s, w) = withContext(Dispatchers.IO) { Triple(Graph.repo.books(), Graph.repo.stats(), Graph.repo.words()) }
        state.books = b; state.stats = s; state.words = w; state.loaded = true
        WordsWidget.refresh(this)
    }

    private fun open(b: Book) {
        startActivity(Intent(this, ReaderActivity::class.java).putExtra("id", b.id))
    }

    @Composable
    private fun Root() {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var filter by remember { mutableStateOf<Status?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(tabRequest) {
            when (tabRequest) { "words" -> tab = 2; "library" -> tab = 1; "home" -> tab = 0 }
            tabRequest = null
        }

        val pickBooks = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) scope.launch {
                val n = uris.count { Library.import(this@MainActivity, Graph.repo, it) != null }
                Toast.makeText(this@MainActivity, "Added $n book" + if (n == 1) "" else "s", Toast.LENGTH_SHORT).show()
                reload()
            }
        }
        val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) scope.launch {
                Toast.makeText(this@MainActivity, "Scanning…", Toast.LENGTH_SHORT).show()
                val n = Library.scanTree(this@MainActivity, Graph.repo, uri)
                Toast.makeText(this@MainActivity, "Added $n book" + if (n == 1) "" else "s", Toast.LENGTH_SHORT).show()
                reload()
            }
        }
        val addBooks = { pickBooks.launch(arrayOf("application/epub+zip", "application/pdf", "application/octet-stream")) }
        val scan = { pickFolder.launch(null) }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar {
                    listOf(
                        Triple(Icons.Outlined.Home, "Home", 0), Triple(Icons.Outlined.LibraryBooks, "Library", 1),
                        Triple(Icons.Outlined.Translate, "Words", 2), Triple(Icons.Outlined.Settings, "Settings", 3),
                    ).forEach { (icon, label, i) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, label) }, label = { Text(label) })
                    }
                }
            },
        ) { pad ->
            val m = Modifier.padding(pad)
            androidx.compose.foundation.layout.Box(m) {
                when (tab) {
                    0 -> HomeScreen(state, onOpen = ::open, onFilter = { filter = it; tab = 1 }, onAdd = addBooks, onWords = { tab = 2 })
                    1 -> LibraryScreen(
                        state, filter, { filter = it }, ::open, addBooks, scan,
                        onToggleFinished = { b -> scope.launch { withContext(Dispatchers.IO) { Graph.repo.markFinished(b.id, !b.finished) }; reload() } },
                        onDelete = { b -> scope.launch { withContext(Dispatchers.IO) { Library.delete(this@MainActivity, Graph.repo, b) }; reload() } },
                    )
                    2 -> WordsScreen(state.words) { w -> scope.launch { withContext(Dispatchers.IO) { Graph.repo.deleteWord(w.word) }; reload() } }
                    else -> SettingsScreen(addBooks, scan) { scope.launch { reload() } }
                }
            }
        }
    }
}

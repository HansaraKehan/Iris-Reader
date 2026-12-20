@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pagewise.reader.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pagewise.reader.Graph
import com.pagewise.reader.data.Backup
import com.pagewise.reader.data.Mood
import com.pagewise.reader.dict.DictInfo
import com.pagewise.reader.reader.ExternalDict
import com.pagewise.reader.reader.PageFx
import com.pagewise.reader.reader.RTHEMES
import com.pagewise.reader.reader.ReaderActivity
import com.pagewise.reader.reader.popupColors
import com.pagewise.reader.reader.rtheme
import com.pagewise.reader.reader.textureAssets
import com.pagewise.reader.work.WordNotifyWorker
import com.pagewise.reader.work.WordsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Reading options (shared by the Settings pages and the in-reader sheet)
// ---------------------------------------------------------------------------------------------

@Composable
fun ThemePicker() {
    val p = Graph.prefs
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(RTHEMES) { t ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { p.theme = t.id }) {
                val shown = rtheme(t.id)
                Box(
                    Modifier.size(50.dp).background(shown.bg, CircleShape).border(ringed(p.theme == t.id), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("Aa", color = shown.fg, fontWeight = FontWeight.Bold) }
                Text(t.label, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun TextSettingsContent() {
    val p = Graph.prefs
    ThemePicker()
    ChoiceRow("Font", listOf("serif" to "Serif", "sans" to "Sans", "mono" to "Mono", "system" to "System"), p.font) { p.font = it }
    SliderRow("Font size", p.fontSize.toFloat(), 60f..300f, "${p.fontSize}%", steps = 47) { p.fontSize = (it / 5).toInt() * 5 }
    SliderRow("Line spacing", p.lineHeight, 1.1f..2.2f, "%.2f".format(p.lineHeight)) { p.lineHeight = (it * 20).toInt() / 20f }
    SliderRow("Side margin", p.margin.toFloat(), 6f..60f, "${p.margin}", steps = 53) { p.margin = it.toInt() }
    SwitchRow("Justify text", p.justify) { p.justify = it }
}

@Composable
fun TextureSettingsContent() {
    val p = Graph.prefs
    val ctx = LocalContext.current
    val texts = remember { textureAssets(ctx) }
    val opts = listOf("none" to "None", "paper" to "Paper", "linen" to "Linen", "parchment" to "Parchment") +
        texts.map { "tex:$it" to it.substringBeforeLast('.').removePrefix("librera_").replace('_', ' ').take(18) }
    ChoiceRow("Page texture", opts, p.texture) { p.texture = it }
    if (p.texture != "none") SliderRow("Texture strength", p.textureStrength, 0f..1f, "${(p.textureStrength * 100).toInt()}%") { p.textureStrength = it }
}

@Composable
fun PageTurnContent() {
    val p = Graph.prefs
    ChoiceRow("Page turn animation", PageFx.KINDS, p.pageAnim) { p.pageAnim = it }
    if (p.pageAnim != "none") SliderRow("Animation speed", p.pageAnimMs.toFloat(), 120f..700f, "${p.pageAnimMs} ms") { p.pageAnimMs = (it / 20).toInt() * 20 }
    SwitchRow("Tap screen edges to turn pages", p.tapZones, "Left edge goes back, right edge goes forward") { p.tapZones = it }
    SwitchRow("Pinch to change text size", p.pinchZoom, "Spread or pinch two fingers on the page") { p.pinchZoom = it }
    SwitchRow("Volume keys turn pages", p.volumeKeys) { p.volumeKeys = it }
}

@Composable
fun DisplayContent() {
    val p = Graph.prefs
    val ctx = LocalContext.current
    SwitchRow("Keep screen on while reading", p.keepScreenOn) { p.keepScreenOn = it }
    SwitchRow("Show page footer", p.showFooter, "Chapter, page number and progress") { p.showFooter = it }
    SwitchRow("Use system brightness", p.brightness < 0f, "Swipe up or down along the left edge of a page to change it") { p.brightness = if (it) -1f else 0.6f; if (it) p.dim = 0f }
    if (p.brightness >= 0f) SliderRow("Brightness", p.brightness, 0.01f..1f, "${(p.brightness * 100).toInt()}%") { p.brightness = it }
    SliderRow("Extra dimming", p.dim, 0f..0.85f, if (p.dim <= 0f) "Off" else "${(p.dim / 0.85f * 100).toInt()}%") { p.dim = it; if (it > 0f && p.brightness < 0f) p.brightness = 0.01f }
    SwitchRow("PDF: show original pages", p.pdfOriginal, "Off reflows PDF text into pages that fit the screen") { p.pdfOriginal = it }
    LaunchedEffect(p.brightness, p.dim, p.keepScreenOn) { (ctx as? ReaderActivity)?.applyWindowPrefs() }
}

/** Quick sheet inside the reader. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingSettingsSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            TextSettingsContent()
            PageTurnContent()
            TextureSettingsContent()
            DisplayContent()
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Settings hub
// ---------------------------------------------------------------------------------------------

@Composable
private fun HubRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, 42.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(title.uppercase(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp))
    content()
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
/** Places to find dictionary files: name, what it offers, address. */
private val DICT_SOURCES = listOf(
    Triple("FreeDict", "Free bilingual dictionaries in StarDict format", "https://freedict.org/downloads/"),
    Triple("FreeMdict forum", "Community-shared MDict (.mdx/.mdd) dictionaries", "https://forum.freemdict.com/"),
    Triple("StarDict project", "About the StarDict format and where its dictionaries come from", "https://stardict-4.sourceforge.net/index_en.php"),
)

@Composable
fun SettingsScreen(onAddBooks: () -> Unit, onScan: () -> Unit, onChanged: () -> Unit) {
    val p = Graph.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = page != "") { page = "" }

    val dictPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            val before = withContext(Dispatchers.IO) { Graph.dicts.list().map { it.id }.toSet() }
            val n = runCatching { Graph.dicts.import(uris) }.getOrDefault(0)
            val fresh = withContext(Dispatchers.IO) { Graph.dicts.list().map { it.id }.filter { it !in before } }
            if (fresh.isNotEmpty()) {
                // newly added dictionaries become the active ones: newest first, the previous first one moves to second
                val old = p.dictA
                p.dictA = fresh[0]
                p.dictB = if (fresh.size > 1) fresh[1] else if (old.isNotBlank() && old != fresh[0]) old else p.dictB
            }
            val msg = when { n == 0 -> "No dictionary found in those files"; n == 1 -> "Added 1 dictionary"; else -> "Added $n dictionaries" }
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            val found = Backup.restoreFromFolder(ctx, uri)
            p.backupTree = uri.toString()
            Backup.autoSave(ctx)
            Toast.makeText(ctx, if (found) "Found a backup there and restored it. Restart the app to apply settings." else "Hidden backup file created", Toast.LENGTH_LONG).show()
        }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch { Toast.makeText(ctx, if (Backup.export(ctx, uri)) "Backup saved" else "Could not save", Toast.LENGTH_SHORT).show() }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val ok = Backup.restore(ctx, uri)
            Toast.makeText(ctx, if (ok) "Restored. Re-add your books to get their progress back, and restart the app for settings." else "That is not an Iris Reader backup", Toast.LENGTH_LONG).show()
            onChanged()
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        p.notifEnabled = ok
        WordNotifyWorker.schedule(ctx)
        if (!ok) Toast.makeText(ctx, "Notifications are blocked for Iris Reader", Toast.LENGTH_SHORT).show()
    }
    val dictVersion = Graph.dicts.version
    val dicts by produceState(emptyList<DictInfo>(), dictVersion) {
        value = withContext(Dispatchers.IO) {
            Graph.dicts.list().forEach { Graph.dicts.get(it.id) }
            Graph.dicts.list()
        }
    }
    val apps by produceState(emptyList<ExternalDict.AppInfo>()) { value = withContext(Dispatchers.IO) { ExternalDict.installed(ctx) } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val title = when (page) {
            "appearance" -> "Appearance"; "reading" -> "Text and pages"; "turning" -> "Page turning"; "display" -> "Screen"
            "dict" -> "Dictionaries"; "lookup" -> "Word lookup"; "popup" -> "Meaning window"; "stats" -> "Goals and pet"
            "words" -> "Words, widget and notifications"; "backup" -> "Backup and restore"; "library" -> "Library"; "about" -> "About"; else -> "Settings"
        }
        Row(Modifier.fillMaxWidth().padding(start = if (page == "") 20.dp else 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page != "") IconButton(onClick = { page = "" }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = if (page == "") 28.sp else 21.sp)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            when (page) {
                "" -> {
                    Group("Look") {
                        HubRow(Icons.Outlined.Palette, "Appearance", "${accentOf(p.accent).label} accent, ${when (p.themeMode) { "light" -> "light"; "dark" -> "dark"; else -> "follows system" }}") { page = "appearance" }
                    }
                    Group("Reading") {
                        HubRow(Icons.Outlined.TextFields, "Text and pages", "${p.fontSize}% ${p.font}, ${p.texture.removePrefix("tex:").take(14)} texture") { page = "reading" }
                        HubRow(Icons.Outlined.TouchApp, "Page turning", "${PageFx.KINDS.first { it.first == p.pageAnim }.second}, tap and pinch") { page = "turning" }
                        HubRow(Icons.Outlined.MenuBook, "Screen", "Brightness, footer, PDF mode") { page = "display" }
                    }
                    Group("Dictionary") {
                        HubRow(Icons.Outlined.Translate, "Dictionaries", "${dicts.size} installed (StarDict, MDict)") { page = "dict" }
                        HubRow(Icons.Outlined.Search, "Word lookup", if (p.lookupMode == "external") "Other dictionary app" else "Built-in dictionary") { page = "lookup" }
                        HubRow(Icons.Outlined.ZoomIn, "Meaning window", "Size, text scale, theme, contrast") { page = "popup" }
                    }
                    Group("Motivation") {
                        HubRow(Icons.Outlined.Flag, "Goals and pet", "${p.dailyGoalMin} min a day, ${p.pet}") { page = "stats" }
                        HubRow(Icons.Outlined.Notifications, "Words, widget and notifications", if (p.notifEnabled) "Notification every ${p.notifHours} h" else "Notifications off") { page = "words" }
                    }
                    Group("Library") {
                        HubRow(Icons.Outlined.LibraryBooks, "Library", "Add books, scan a folder") { page = "library" }
                        HubRow(Icons.Outlined.Upload, "Backup and restore", if (p.backupTree.isNotBlank()) "Hidden backup file is on" else "Keep streaks, badges and stats safe") { page = "backup" }
                        HubRow(Icons.Outlined.Info, "About", "Iris Reader") { page = "about" }
                    }
                }
                "appearance" -> {
                    Text("Colour mode", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontWeight = FontWeight.SemiBold)
                    Segmented(listOf("system" to "System", "light" to "Light", "dark" to "Dark"), p.themeMode, { p.themeMode = it }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
                    Note("System switches between light and dark automatically.")
                    Text("Accent colour", Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), fontWeight = FontWeight.SemiBold)
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ACCENTS.forEach { a ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { p.accent = a.id }) {
                                Box(Modifier.size(46.dp).background(a.color, CircleShape).border(ringed(p.accent == a.id), CircleShape), contentAlignment = Alignment.Center) {
                                    if (p.accent == a.id) Icon(Icons.Outlined.Check, null, tint = Color.White)
                                }
                                Text(a.label, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                    Note("The accent colour is used for every screen, card, chart and badge in the app.")
                }
                "reading" -> { TextSettingsContent(); TextureSettingsContent() }
                "turning" -> PageTurnContent()
                "display" -> DisplayContent()
                "dict" -> {
                    Note("Supports StarDict (.ifo .idx .dict or .dict.dz .syn) and MDict (.mdx .mdd with css and js). Pick the files together, or a .zip.")
                    Button(onClick = { dictPicker.launch(arrayOf("*/*")) }, modifier = Modifier.padding(16.dp, 8.dp)) {
                        Icon(Icons.Outlined.Upload, null, Modifier.size(18.dp)); Text("  Import dictionary")
                    }
                    if (dicts.isEmpty()) Note("No dictionaries yet.")
                    Group("Get dictionaries") {
                        Note("These open in your browser. Download the file, then tap Import dictionary above and pick it. Zip files are fine, and the new dictionary becomes your first one.")
                        DICT_SOURCES.forEach { (title, summary, url) ->
                            HubRow(Icons.Outlined.Search, title, summary) {
                                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    .onFailure { Toast.makeText(ctx, "No browser found", Toast.LENGTH_SHORT).show() }
                            }
                        }
                        Note("Many dictionaries are copyrighted. Only download ones you are allowed to use.")
                    }
                    dicts.forEach { d ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(Icons.Outlined.Translate, 36.dp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(d.name, fontWeight = FontWeight.SemiBold)
                                Text(d.type, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                if (p.dictA == d.id) p.dictA = ""
                                if (p.dictB == d.id) p.dictB = ""
                                Graph.dicts.remove(d.id)
                            }) { Icon(Icons.Outlined.Delete, "Delete") }
                        }
                    }
                    val dictOpts = listOf("" to "None") + dicts.map { it.id to it.name.take(24) }
                    ChoiceRow("First dictionary", dictOpts, p.dictA) { p.dictA = it }
                    ChoiceRow("Second dictionary (shown together with the first)", dictOpts, p.dictB) { p.dictB = it }
                }
                "backup" -> {
                    Note("Your reading time, streaks, badges, saved words and book progress are kept in a small backup. Books themselves are not included: add the same book files again and their progress comes back.")
                    SwitchRow("Google Drive backup", true, "Android backs this app's data up to your Google account automatically (needs Backup turned on in phone settings) and restores it after reinstalling") {}
                    HubRow(Icons.Outlined.FolderOpen, "Hidden backup file", if (p.backupTree.isBlank()) "Choose a folder; a hidden file is kept up to date there" else "On. Tap to change the folder") { treePicker.launch(null) }
                    if (p.backupTree.isNotBlank()) {
                        if (p.backupTime > 0) Note("Last saved " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(p.backupTime)))
                        HubRow(Icons.Outlined.Check, "Save now", "Update the hidden file") { scope.launch { Backup.autoSave(ctx); Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show() } }
                        HubRow(Icons.Outlined.Delete, "Turn off hidden backup", "The file stays in the folder") { p.backupTree = "" }
                    }
                    HubRow(Icons.Outlined.Upload, "Export to a file", "Save anywhere, including Google Drive") { exportPicker.launch("iris-reader-backup.json") }
                    HubRow(Icons.Outlined.FolderOpen, "Import from a file", "Restore a saved backup") { importPicker.launch(arrayOf("application/json", "*/*")) }
                }
                "lookup" -> {
                    Note("What happens when you press and hold a word.")
                    SwitchRow("Dictionary lookup on press and hold", p.holdAction == "dictionary", if (p.holdAction == "dictionary") "Opens the meaning straight away, no menu" else "Off: a menu with copy, share, web search and dictionary appears instead") { p.holdAction = if (it) "dictionary" else "menu" }
                    ChoiceRow("Dictionary", listOf("builtin" to "Built-in dictionary", "external" to "Other dictionary app"), p.lookupMode) { p.lookupMode = it }
                    if (p.lookupMode == "external") {
                        val appOpts = listOf("" to "None") + apps.map { it.pkg to it.label.take(24) }
                        if (apps.isEmpty()) Note("No compatible dictionary apps found (ColorDict-style or text-processing apps).")
                        ChoiceRow("First app", appOpts, p.extAppA) { p.extAppA = it }
                        ChoiceRow("Second app (optional, opens beside the first)", appOpts, p.extAppB) { p.extAppB = it }
                        Note("Floating windows depend on the dictionary app and your phone. Apps that don't support them open normally.")
                    }
                    SliderRow("Window height", p.panelHeightPct.toFloat(), 25f..65f, "${p.panelHeightPct}% of screen", steps = 7) { p.panelHeightPct = it.toInt() }
                }
                "popup" -> {
                    val t = rtheme(p.theme)
                    val (pbg, pfg) = popupColors(t.bg, t.fg)
                    Surface(Modifier.padding(16.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = pbg, shadowElevation = 4.dp) {
                        Column(Modifier.padding(16.dp)) {
                            Text("serendipity", color = pfg, fontWeight = FontWeight.Bold, fontSize = (19 * p.popupScale / 100f).sp)
                            Text("noun  ·  the happy chance of finding something good without looking for it.", color = pfg, fontSize = (14 * p.popupScale / 100f).sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    Note("Pinch inside the meaning window while reading to scale it. The size is remembered.")
                    SliderRow("Window width", p.popupWidthPct.toFloat(), 55f..100f, "${p.popupWidthPct}%", steps = 8) { p.popupWidthPct = it.toInt() }
                    SliderRow("Window height", p.panelHeightPct.toFloat(), 25f..65f, "${p.panelHeightPct}% of screen", steps = 7) { p.panelHeightPct = it.toInt() }
                    SliderRow("Text scale", p.popupScale.toFloat(), 60f..300f, "${p.popupScale}%") { p.popupScale = (it / 5).toInt() * 5 }
                    ChoiceRow("Theme", listOf("reader" to "Same as book", "auto" to "System", "light" to "Light", "dark" to "Dark", "sepia" to "Sepia", "black" to "Black"), p.popupTheme) { p.popupTheme = it }
                    SliderRow("Text contrast", p.popupContrast.toFloat(), 0f..100f, "${p.popupContrast}%") { p.popupContrast = it.toInt() }
                    ChoiceRow("Background", listOf("default" to "From theme", "white" to "White", "cream" to "Cream", "mist" to "Mist", "graphite" to "Graphite", "black" to "Black"), p.popupBg) { p.popupBg = it }
                }
                "stats" -> {
                    SliderRow("Daily reading goal", p.dailyGoalMin.toFloat(), 5f..120f, "${p.dailyGoalMin} min", steps = 22) { p.dailyGoalMin = (it / 5).toInt() * 5 }
                    Text("Pet", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontWeight = FontWeight.SemiBold)
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PET_KINDS.forEach { k ->
                            Box(
                                Modifier.size(76.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape).border(ringed(p.pet == k), CircleShape).clickable { p.pet = k },
                                contentAlignment = Alignment.Center,
                            ) { Pet(k, Mood.HAPPY, 62.dp) }
                        }
                    }
                    Note("Your pet is happy when your weekly reading time grows and you read on most days, and sad when you skip days.")
                }
                "words" -> {
                    Group("Notifications") {
                        SwitchRow("Show a saved word and its meaning", p.notifEnabled, "Most searched and latest words come first") { on ->
                            if (on && Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else { p.notifEnabled = on; WordNotifyWorker.schedule(ctx) }
                        }
                        if (p.notifEnabled) {
                            ChoiceRow("Every", listOf(1, 2, 3, 6, 12, 24).map { "$it" to "$it h" }, p.notifHours.toString()) { p.notifHours = it.toInt(); WordNotifyWorker.schedule(ctx) }
                            OutlinedButton(
                                onClick = { scope.launch { val ok = withContext(Dispatchers.IO) { WordNotifyWorker.post(ctx) }; if (!ok) Toast.makeText(ctx, "Nothing to show yet. Look up some words first.", Toast.LENGTH_SHORT).show() } },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) { Text("Send a test notification") }
                        }
                    }
                    Group("Widget") {
                        SliderRow("Widget text size", p.widgetFontSp.toFloat(), 10f..24f, "${p.widgetFontSp} sp", steps = 13) { p.widgetFontSp = it.toInt(); WordsWidget.refresh(ctx) }
                        Note("The widget has a solid background: white in light mode and black in dark mode. Add it from your home screen: long-press, Widgets, Iris Reader. You can also change its text size with the A- and A+ buttons on the widget.")
                    }
                }
                "library" -> {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onAddBooks) { Icon(Icons.Outlined.AutoStories, null, Modifier.size(18.dp)); Text("  Add books") }
                        OutlinedButton(onClick = onScan) { Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp)); Text("  Scan folder") }
                    }
                    Note("EPUB and PDF. Books you open are copied into the app so they keep working if the original moves.")
                }
                else -> {
                    val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
                    Text("Iris Reader $ver", Modifier.padding(16.dp), fontWeight = FontWeight.SemiBold)
                    Note("A lightweight EPUB and PDF reader with built-in StarDict and MDict dictionaries, reading statistics, streaks and a word review list.")
                }
            }
        }
    }
    LaunchedEffect(dictVersion) { WordsWidget.refresh(ctx); onChanged() }
}

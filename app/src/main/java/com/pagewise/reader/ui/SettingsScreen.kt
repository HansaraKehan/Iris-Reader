package com.pagewise.reader.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pagewise.reader.Graph
import com.pagewise.reader.dict.DictInfo
import com.pagewise.reader.reader.ExternalDict
import com.pagewise.reader.reader.RTHEMES
import com.pagewise.reader.reader.ReaderActivity
import com.pagewise.reader.reader.textureAssets
import com.pagewise.reader.work.WordNotifyWorker
import com.pagewise.reader.work.WordsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reading options, shared by the Settings tab and the in-reader sheet. */
@Composable
fun ReadingSettingsContent() {
    val p = Graph.prefs
    val ctx = LocalContext.current
    Text("Theme", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(RTHEMES) { t ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { p.theme = t.id }) {
                Box(
                    Modifier.size(46.dp).background(t.bg, CircleShape).border(ringed(p.theme == t.id), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("Aa", color = t.fg, fontWeight = FontWeight.Bold) }
                Text(t.label, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
    SwitchRow("Page flipping (one column)", p.pagedMode, "Off = continuous scroll") { p.pagedMode = it }
    ChoiceRow("Font", listOf("serif" to "Serif", "sans" to "Sans", "mono" to "Mono", "system" to "System"), p.font) { p.font = it }
    SliderRow("Font size", p.fontSize.toFloat(), 60f..220f, "${p.fontSize}%", steps = 31) { p.fontSize = (it / 5).toInt() * 5 }
    SliderRow("Line spacing", p.lineHeight, 1.1f..2.2f, "%.2f".format(p.lineHeight)) { p.lineHeight = (it * 20).toInt() / 20f }
    SliderRow("Side margin", p.margin.toFloat(), 6f..60f, "${p.margin}", steps = 53) { p.margin = it.toInt() }

    val texts = remember { textureAssets(ctx) }
    val opts = listOf("none" to "None", "paper" to "Paper", "linen" to "Linen", "parchment" to "Parchment") +
        texts.map { "tex:$it" to it.substringBeforeLast('.').removePrefix("librera_").replace('_', ' ').take(18) }
    ChoiceRow("Page texture", opts, p.texture) { p.texture = it }
    if (p.texture != "none") SliderRow("Texture strength", p.textureStrength, 0f..1f, "${(p.textureStrength * 100).toInt()}%") { p.textureStrength = it }

    SwitchRow("Tap screen edges to turn pages", p.tapZones) { p.tapZones = it }
    SwitchRow("Keep screen on", p.keepScreenOn) { p.keepScreenOn = it }
    SwitchRow("Show page footer", p.showFooter) { p.showFooter = it }
    SwitchRow("Use system brightness", p.brightness < 0f) { p.brightness = if (it) -1f else 0.6f }
    if (p.brightness >= 0f) SliderRow("Brightness", p.brightness, 0.02f..1f, "${(p.brightness * 100).toInt()}%") { p.brightness = it }
    LaunchedEffect(p.brightness, p.keepScreenOn) { (ctx as? ReaderActivity)?.applyWindowPrefs() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingSettingsSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            ReadingSettingsContent()
        }
    }
}

@Composable
fun SettingsScreen(onAddBooks: () -> Unit, onScan: () -> Unit, onChanged: () -> Unit) {
    val p = Graph.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val dictPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            val n = runCatching { Graph.dicts.import(uris) }.getOrDefault(0)
            val msg = when { n == 0 -> "No dictionary found in those files"; n == 1 -> "Added 1 dictionary"; else -> "Added $n dictionaries" }
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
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
            Graph.dicts.list().forEach { Graph.dicts.get(it.id) }   // opens each once so its real name is known
            Graph.dicts.list()
        }
    }
    val apps by produceState(emptyList<ExternalDict.AppInfo>()) { value = withContext(Dispatchers.IO) { ExternalDict.installed(ctx) } }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Text("Settings", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, modifier = Modifier.padding(start = 16.dp, top = 12.dp))

        SettingsHeader("Reading")
        ReadingSettingsContent()

        SettingsHeader("Dictionaries")
        Text(
            "Supports StarDict (.ifo .idx .dict/.dict.dz .syn) and MDict (.mdx .mdd plus css/js). Pick the files together, or a .zip.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { dictPicker.launch(arrayOf("*/*")) }) { Text("Import dictionary") }
        }
        if (dicts.isEmpty()) Text("No dictionaries yet.", modifier = Modifier.padding(horizontal = 16.dp))
        dicts.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.name, fontWeight = FontWeight.SemiBold)
                    Text(d.type, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                TextButton(onClick = {
                    if (p.dictA == d.id) p.dictA = ""
                    if (p.dictB == d.id) p.dictB = ""
                    Graph.dicts.remove(d.id)
                }) { Text("Delete") }
            }
        }
        val dictOpts = listOf("" to "None") + dicts.map { it.id to it.name.take(24) }
        ChoiceRow("First dictionary", dictOpts, p.dictA) { p.dictA = it }
        ChoiceRow("Second dictionary (shown together with the first)", dictOpts, p.dictB) { p.dictB = it }

        SettingsHeader("Word lookup (press and hold a word)")
        ChoiceRow(null, listOf("builtin" to "Built-in dictionary", "external" to "Other dictionary app"), p.lookupMode) { p.lookupMode = it }
        if (p.lookupMode == "external") {
            val appOpts = listOf("" to "None") + apps.map { it.pkg to it.label.take(24) }
            if (apps.isEmpty()) Text("No compatible dictionary apps found (ColorDict-style or text-processing apps).", fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
            ChoiceRow("First app", appOpts, p.extAppA) { p.extAppA = it }
            ChoiceRow("Second app (optional, opens beside the first)", appOpts, p.extAppB) { p.extAppB = it }
            Text(
                "Floating windows depend on the dictionary app and your phone. Apps that don't support them open normally.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        SliderRow("Floating window height", p.panelHeightPct.toFloat(), 25f..65f, "${p.panelHeightPct}% of screen", steps = 7) { p.panelHeightPct = it.toInt() }

        SettingsHeader("Goals and pet")
        SliderRow("Daily reading goal", p.dailyGoalMin.toFloat(), 5f..120f, "${p.dailyGoalMin} min", steps = 22) { p.dailyGoalMin = (it / 5).toInt() * 5 }
        Text("Pet", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PET_KINDS.forEach { k ->
                Box(
                    Modifier.size(72.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).border(ringed(p.pet == k), CircleShape).clickable { p.pet = k },
                    contentAlignment = Alignment.Center,
                ) { Pet(k, com.pagewise.reader.data.Mood.HAPPY, 54.dp) }
            }
        }

        SettingsHeader("Word notifications")
        SwitchRow("Show a saved word and its meaning", p.notifEnabled, "Most-searched and latest words come first") { on ->
            if (on && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else { p.notifEnabled = on; WordNotifyWorker.schedule(ctx) }
        }
        if (p.notifEnabled) {
            ChoiceRow("Every", listOf(1, 2, 3, 6, 12, 24).map { "$it" to "$it h" }, p.notifHours.toString()) {
                p.notifHours = it.toInt(); WordNotifyWorker.schedule(ctx)
            }
            OutlinedButton(
                onClick = { scope.launch { val ok = withContext(Dispatchers.IO) { WordNotifyWorker.post(ctx) }; if (!ok) Toast.makeText(ctx, "Nothing to show yet — look up some words first", Toast.LENGTH_SHORT).show() } },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text("Send a test notification") }
        }
        Text(
            "Home-screen widget: long-press your home screen → Widgets → Iris Reader.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), modifier = Modifier.padding(16.dp, 8.dp),
        )

        SettingsHeader("Library")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAddBooks) { Text("Add books") }
            OutlinedButton(onClick = onScan) { Text("Scan folder") }
        }

        SettingsHeader("About")
        val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
        Text("Iris Reader $ver", modifier = Modifier.padding(horizontal = 16.dp))
    }
    LaunchedEffect(dictVersion) { WordsWidget.refresh(ctx); onChanged() }
}

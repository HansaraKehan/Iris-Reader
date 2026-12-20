package com.pagewise.reader.dict

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

interface Dict : AutoCloseable {
    val id: String
    val name: String
    fun lookup(word: String): List<String>           // html fragments, one per matching entry
    fun resource(path: String): Pair<String, ByteArray>?
}

data class DictInfo(val id: String, val name: String, val type: String)

data class DictResult(val dictId: String, val dictName: String, val html: String?)

fun mimeOf(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
    "css" -> "text/css"
    "js" -> "application/javascript"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "svg" -> "image/svg+xml"
    "webp" -> "image/webp"
    "mp3" -> "audio/mpeg"
    "ogg", "oga" -> "audio/ogg"
    "wav" -> "audio/wav"
    "spx" -> "audio/ogg"
    "ttf" -> "font/ttf"
    "otf" -> "font/otf"
    "woff" -> "font/woff"
    "woff2" -> "font/woff2"
    "html", "htm" -> "text/html"
    else -> "application/octet-stream"
}

/** Sidecar files (style.css, script.js, images…) sitting next to the dictionary files. */
fun fileResource(dir: File, path: String): Pair<String, ByteArray>? {
    val rel = path.trimStart('/').replace('\\', '/')
    if (rel.isEmpty() || rel.contains("..")) return null
    val f = File(dir, rel)
    if (f.isFile) return mimeOf(rel) to f.readBytes()
    // case-insensitive fallback in the dictionary folder
    val match = dir.walkTopDown().firstOrNull { it.isFile && it.relativeTo(dir).path.replace('\\', '/').equals(rel, true) }
    return match?.let { mimeOf(rel) to it.readBytes() }
}

class DictManager(private val ctx: Context) {
    private val root = File(ctx.filesDir, "dicts").apply { mkdirs() }
    private val open = HashMap<String, Dict?>()
    var version by mutableIntStateOf(0)
        private set

    fun list(): List<DictInfo> {
        val out = ArrayList<DictInfo>()
        root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.forEach { d ->
            val files = d.listFiles() ?: return@forEach
            val type = when {
                files.any { it.name.endsWith(".ifo") } -> "StarDict"
                files.any { it.name.endsWith(".mdx", true) } -> "MDict"
                else -> return@forEach
            }
            out += DictInfo(d.name, nameCache[d.name] ?: d.name, type)
        }
        return out
    }

    private val nameCache = HashMap<String, String>()

    @Synchronized
    fun get(id: String): Dict? {
        if (id.isBlank()) return null
        if (open.containsKey(id)) return open[id]
        val d = File(root, id)
        val dict: Dict? = runCatching {
            val files = d.listFiles() ?: return@runCatching null
            val ifo = files.firstOrNull { it.name.endsWith(".ifo") }
            val mdx = files.firstOrNull { it.name.endsWith(".mdx", true) }
            when {
                ifo != null -> StarDict(d, ifo)
                mdx != null -> MdxDict(d, mdx, files.filter { it.name.endsWith(".mdd", true) }.sortedBy { it.name })
                else -> null
            }
        }.getOrNull()
        open[id] = dict
        dict?.let { nameCache[id] = it.name }
        return dict
    }

    @Synchronized
    fun remove(id: String) {
        open.remove(id)?.close()
        File(root, id).deleteRecursively()
        version++
    }

    /** Copy picked files into dictionary folders. A .zip is unpacked. Returns how many dictionaries were added. */
    suspend fun import(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        class Picked(val name: String, val uri: Uri)
        val picked = uris.map { u ->
            val n = ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: u.lastPathSegment?.substringAfterLast('/') ?: "file"
            Picked(n, u)
        }
        var added = 0
        // zips first
        for (p in picked.filter { it.name.endsWith(".zip", true) }) {
            val folder = uniqueDir(p.name.substringBeforeLast('.'))
            ctx.contentResolver.openInputStream(p.uri)?.use { ins ->
                ZipInputStream(ins).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        if (!e.isDirectory) {
                            val out = File(folder, e.name.substringAfterLast('/'))
                            out.outputStream().use { z.copyTo(it) }
                        }
                        e = z.nextEntry
                    }
                }
            }
            added++
        }
        val loose = picked.filterNot { it.name.endsWith(".zip", true) }
        if (loose.isNotEmpty()) {
            val primaries = loose.filter { it.name.endsWith(".ifo") || it.name.endsWith(".mdx", true) }
            fun stem(n: String): String {
                var s = n
                for (ext in listOf(".dict.dz", ".idx.gz", ".mdx", ".mdd", ".ifo", ".idx", ".dict", ".syn", ".css", ".js")) {
                    if (s.endsWith(ext, true)) { s = s.dropLast(ext.length); break }
                }
                return s.replace(Regex("\\.\\d+$"), "")
            }
            val folders = HashMap<String, File>()
            for (pr in primaries) folders[stem(pr.name)] = uniqueDir(stem(pr.name)).also { added++ }
            val fallback = folders.values.firstOrNull() ?: uniqueDir(stem(loose.first().name)).also { added++ }
            for (p in loose) {
                val dest = folders[stem(p.name)] ?: fallback
                ctx.contentResolver.openInputStream(p.uri)?.use { ins -> File(dest, p.name).outputStream().use { ins.copyTo(it) } }
            }
        }
        version++
        added
    }

    private fun uniqueDir(base: String): File {
        val clean = base.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_").ifBlank { "dictionary" }
        var f = File(root, clean)
        var i = 2
        while (f.exists()) f = File(root, "$clean-${i++}")
        f.mkdirs()
        return f
    }

    // ---------- lookup ----------
    fun variants(word: String): List<String> {
        val w = word.trim().trim('\'', '’', '-', '.', ',', ';', ':', '"', '“', '”')
        val l = w.lowercase()
        val out = LinkedHashSet<String>()
        out += w; out += l
        if (l.endsWith("'s") || l.endsWith("’s")) out += l.dropLast(2)
        if (l.endsWith("ies") && l.length > 4) out += l.dropLast(3) + "y"
        if (l.endsWith("es") && l.length > 3) { out += l.dropLast(2); out += l.dropLast(1) }
        if (l.endsWith("s") && l.length > 3) out += l.dropLast(1)
        if (l.endsWith("ed") && l.length > 3) {
            out += l.dropLast(2); out += l.dropLast(1)
            if (l.length > 4 && l[l.length - 3] == l[l.length - 4]) out += l.dropLast(3)
        }
        if (l.endsWith("ing") && l.length > 4) {
            out += l.dropLast(3); out += l.dropLast(3) + "e"
            if (l.length > 5 && l[l.length - 4] == l[l.length - 5]) out += l.dropLast(4)
        }
        if (l.endsWith("ly") && l.length > 4) out += l.dropLast(2)
        if (l.endsWith("er") && l.length > 4) { out += l.dropLast(2); out += l.dropLast(1) }
        if (l.endsWith("est") && l.length > 5) out += l.dropLast(3)
        return out.toList()
    }

    suspend fun lookup(id: String, word: String): DictResult? = withContext(Dispatchers.IO) {
        val d = get(id) ?: return@withContext null
        for (v in variants(word)) {
            val r = runCatching { d.lookup(v) }.getOrDefault(emptyList())
            if (r.isNotEmpty()) return@withContext DictResult(d.id, d.name, r.joinToString("<hr class=\"pw-sep\">"))
        }
        DictResult(d.id, d.name, null)
    }

    fun resource(id: String, path: String): Pair<String, ByteArray>? = runCatching { get(id)?.resource(path) }.getOrNull()

    /** Wraps a dictionary's HTML in a page that uses the reader's colours; the dictionary's own css/js still apply. */
    fun page(dictId: String, body: String, bg: String, fg: String, dark: Boolean = false): String {
        val d = get(dictId)
        val dir = File(root, dictId)
        val css = dir.listFiles()?.filter { it.name.endsWith(".css", true) }?.joinToString("") {
            "<link rel=\"stylesheet\" href=\"${Uri.encode(it.name)}\">"
        } ?: ""
        val js = dir.listFiles()?.filter { it.name.endsWith(".js", true) }?.joinToString("") {
            "<script src=\"${Uri.encode(it.name)}\"></script>"
        } ?: ""
        fun inv(h: String) = runCatching { String.format("#%06X", 0xFFFFFF - h.removePrefix("#").toInt(16)) }.getOrDefault("#000000")
        // Dark: the page is drawn light and inverted as a whole, so its own colours stay readable. The body colour is the exact
        // inverse of the wanted background, so after inversion it matches the window precisely.
        val themeCss = if (dark)
            "html{background:$bg !important;min-height:100%}body{margin:0;padding:10px 12px;min-height:100vh;box-sizing:border-box;background:${inv(bg)} !important;color:${inv(fg)};filter:invert(1) hue-rotate(180deg);font:16px/1.45 sans-serif;word-wrap:break-word}img,video,svg,canvas{filter:invert(1) hue-rotate(180deg)}body>*,body>*>*{background:transparent !important}"
        else
            "html,body{background:$bg !important}body{margin:0;padding:10px 12px;color:$fg;font:16px/1.45 sans-serif;word-wrap:break-word}body>*,body>*>*{background:transparent !important}"
        val extra = if (d is MdxDict && css.isEmpty()) "<link rel=\"stylesheet\" href=\"style.css\" onerror=\"this.remove()\">" else ""
        return """<!DOCTYPE html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>$themeCss
a{color:#4a90d9}img{max-width:100%}.pw-ph{opacity:.7;margin-bottom:4px}hr.pw-sep{border:0;border-top:1px solid rgba(128,128,128,.4);margin:10px 0}</style>
$css$extra$js</head><body>$body</body></html>"""
    }

    fun plain(html: String): String = TextClean.meaning(html)
}

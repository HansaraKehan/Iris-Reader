package com.pagewise.reader.epub

import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.Closeable
import java.util.zip.ZipFile

data class TocItem(val label: String, val spineIndex: Int, val anchor: String?, val depth: Int)

class EpubBook(private val file: File) : Closeable {
    private val zip = ZipFile(file)
    private val names = HashMap<String, String>() // lowercase -> real entry name
    var title = ""
    var author = ""
    var coverPath: String? = null
    val spine = ArrayList<String>()
    val toc = ArrayList<TocItem>()

    init {
        zip.entries().asSequence().forEach { names[it.name.lowercase()] = it.name }
        parse()
    }

    fun read(path: String): ByteArray? {
        val real = names[path.lowercase()] ?: return null
        return zip.getInputStream(zip.getEntry(real)).use { it.readBytes() }
    }

    /** First picture found in the opening pages; used when the package names no cover. */
    fun firstImage(): String? {
        val img = Regex("(?is)(?:src|xlink:href)\\s*=\\s*[\"']([^\"']+\\.(?:jpe?g|png|gif|webp))(?:\\?[^\"']*)?[\"']")
        for (p in spine.take(3)) {
            val html = readText(p) ?: continue
            for (m in img.findAll(html)) {
                val path = resolve(dirOf(p), m.groupValues[1])
                if (read(path) != null) return path
            }
        }
        return names.values.firstOrNull { it.contains("cover", true) && Regex("(?i)\\.(jpe?g|png|webp)$").containsMatchIn(it) }
    }

    private fun readText(path: String) = read(path)?.toString(Charsets.UTF_8)

    private fun dirOf(p: String) = if (p.contains('/')) p.substringBeforeLast('/') + "/" else ""

    private fun resolve(base: String, href: String): String {
        val clean = Uri.decode(href.substringBefore('#').substringBefore('?'))
        val parts = ArrayList<String>()
        (base + clean).split('/').forEach { s ->
            when (s) { "", "." -> {}; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts += s }
        }
        return parts.joinToString("/")
    }

    private class Item(val id: String, val href: String, val type: String, val props: String)

    private fun parse() {
        val container = readText("META-INF/container.xml") ?: throw IllegalStateException("Not an EPUB")
        val opfPath = Regex("full-path=\"([^\"]+)\"").find(container)?.groupValues?.get(1) ?: throw IllegalStateException("No OPF")
        val opfDir = dirOf(opfPath)
        val opf = readText(opfPath) ?: throw IllegalStateException("OPF missing")

        val items = HashMap<String, Item>()
        val spineIds = ArrayList<String>()
        var tocId: String? = null
        var coverMetaId: String? = null
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(opf.reader())
        var ev = p.eventType
        var inMeta = false
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                val n = p.name.substringAfter(':')
                when (n) {
                    "metadata" -> inMeta = true
                    "title" -> if (inMeta && title.isEmpty()) title = runCatching { p.nextText() }.getOrDefault("").trim()
                    "creator" -> if (inMeta && author.isEmpty()) author = runCatching { p.nextText() }.getOrDefault("").trim()
                    "meta" -> if (p.getAttributeValue(null, "name") == "cover") coverMetaId = p.getAttributeValue(null, "content")
                    "item" -> {
                        val id = p.getAttributeValue(null, "id") ?: ""
                        items[id] = Item(id, p.getAttributeValue(null, "href") ?: "", p.getAttributeValue(null, "media-type") ?: "", p.getAttributeValue(null, "properties") ?: "")
                    }
                    "spine" -> tocId = p.getAttributeValue(null, "toc")
                    "itemref" -> p.getAttributeValue(null, "idref")?.let { spineIds += it }
                }
            } else if (ev == XmlPullParser.END_TAG && p.name.substringAfter(':') == "metadata") inMeta = false
            ev = try { p.next() } catch (e: Exception) { XmlPullParser.END_DOCUMENT }
        }
        spineIds.forEach { id -> items[id]?.let { spine += resolve(opfDir, it.href) } }
        if (spine.isEmpty()) throw IllegalStateException("Empty spine")

        val cover = items.values.firstOrNull { "cover-image" in it.props.split(' ') }
            ?: coverMetaId?.let { items[it] }
            ?: items.values.firstOrNull { it.type.startsWith("image/") && it.id.contains("cover", true) }
        coverPath = cover?.let { resolve(opfDir, it.href) }

        // TOC: EPUB3 nav first, then NCX
        val nav = items.values.firstOrNull { "nav" in it.props.split(' ') }
        if (nav != null) parseNav(resolve(opfDir, nav.href))
        if (toc.isEmpty()) {
            val ncx = tocId?.let { items[it] } ?: items.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
            if (ncx != null) parseNcx(resolve(opfDir, ncx.href))
        }
        if (title.isEmpty()) title = file.nameWithoutExtension
    }

    private fun strip(s: String) = s.replace(Regex("<[^>]*>"), "").replace("&amp;", "&").replace("&nbsp;", " ")
        .replace("&lt;", "<").replace("&gt;", ">").replace(Regex("\\s+"), " ").trim()

    private fun addToc(label: String, base: String, href: String, depth: Int) {
        val path = resolve(base, href)
        val idx = spine.indexOfFirst { it.equals(path, true) }
        if (idx >= 0 && label.isNotBlank()) toc += TocItem(label, idx, href.substringAfter('#', "").ifEmpty { null }, depth)
    }

    private fun parseNav(path: String) {
        val html = readText(path) ?: return
        val base = dirOf(path)
        val section = Regex("<nav[^>]*epub:type=\"toc\"[^>]*>(.*?)</nav>", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)
            ?: Regex("<nav[^>]*>(.*?)</nav>", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1) ?: return
        var depth = 0
        Regex("<ol\\b|</ol>|<a\\b[^>]*href=\"([^\"]*)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL).findAll(section).forEach { m ->
            when {
                m.value.startsWith("<ol") -> depth++
                m.value.startsWith("</ol") -> depth--
                else -> addToc(strip(m.groupValues[2]), base, m.groupValues[1], (depth - 1).coerceAtLeast(0))
            }
        }
    }

    private fun parseNcx(path: String) {
        val xml = readText(path) ?: return
        val base = dirOf(path)
        var depth = 0
        Regex("<navPoint\\b|</navPoint>|<text>(.*?)</text>|<content[^>]*src=\"([^\"]*)\"", RegexOption.DOT_MATCHES_ALL).findAll(xml).let { seq ->
            var label = ""
            seq.forEach { m ->
                when {
                    m.value.startsWith("<navPoint") -> depth++
                    m.value.startsWith("</navPoint") -> depth--
                    m.value.startsWith("<text>") -> label = strip(m.groupValues[1])
                    else -> addToc(label, base, m.groupValues[2], (depth - 1).coerceAtLeast(0))
                }
            }
        }
    }

    fun spineIndexOf(path: String): Int = spine.indexOfFirst { it.equals(path, true) }

    fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "xhtml", "xht" -> "application/xhtml+xml"
        "html", "htm" -> "text/html"
        "xml", "ncx" -> "application/xml"
        "css" -> "text/css"
        "js" -> "application/javascript"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "webp" -> "image/webp"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }

    override fun close() = zip.close()
}

package com.pagewise.reader.reader

import android.content.Context
import android.net.Uri
import com.pagewise.reader.data.Book
import com.pagewise.reader.dict.TextClean
import com.pagewise.reader.epub.EpubBook
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/** level 0 = body paragraph, 1..3 = heading size. [image] is a path inside the EPUB when the block is a picture. */
class Block(val text: String, val level: Int, val image: String? = null)

/** One spine item (EPUB) or a chapter / run of pages (PDF), reduced to plain text blocks. */
class TextChapter(val title: String, val spine: Int, val blocks: List<Block>) {
    val chars: Int by lazy { blocks.sumOf { it.text.length + 1 } }
}

object Reflow {
    private val tag = Regex("<(/?)([a-zA-Z][a-zA-Z0-9]*)\\b[^>]*>")
    private val drop = Regex("(?is)<(script|style|head|noscript)\\b[^>]*>.*?</\\1\\s*>|<!--.*?-->")
    private val svg = Regex("(?is)<svg\\b.*?</svg>")
    private val hrefAttr = Regex("(?i)\\b(?:src|xlink:href|href)\\s*=\\s*[\"']([^\"']+)[\"']")
    private val headingClass = Regex("(?i)class\\s*=\\s*[\"'][^\"']*\\b(chapter|chapitre|chap|title|heading|subtitle|part|book)\\b")
    private val blockTags = setOf("p", "div", "li", "tr", "blockquote", "section", "article", "ul", "ol", "table", "hr", "figure", "figcaption", "pre", "dd", "dt", "body", "aside", "header", "footer")
    private val wsRun = Regex("\\s+")
    private val endPunct = Regex("[.,;:!?\"”’)]$")

    fun resolve(base: String, src: String): String {
        val s = Uri.decode(src.substringBefore('#').substringBefore('?'))
        val dir = base.substringBeforeLast('/', "")
        val full = if (s.startsWith("/")) s.drop(1) else if (dir.isEmpty()) s else "$dir/$s"
        val parts = ArrayList<String>()
        for (p in full.split('/')) when (p) {
            "", "." -> {}
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else -> parts += p
        }
        return parts.joinToString("/")
    }

    fun htmlToBlocks(html: String, base: String = ""): List<Block> {
        val body = html.substringAfter("<body", html).let { if (it === html) it else it.substringAfter('>') }
        // SVG cover pages: keep the picture, drop the rest of the SVG
        var src = svg.replace(body) { m ->
            hrefAttr.find(m.value.substringAfter("<image", ""))?.let { "<img src=\"${it.groupValues[1]}\">" } ?: " "
        }
        src = drop.replace(src, " ")
        val out = ArrayList<Block>()
        val cur = StringBuilder()
        var level = 0
        var classHeading = false
        fun flush(lv: Int = level) {
            val t = wsRun.replace(TextClean.decode(cur.toString()).replace('\u00A0', ' '), " ").trim()
            cur.setLength(0)
            if (t.isNotEmpty()) out += Block(t.replace(" \n ", "\n").replace(" \n", "\n").replace("\n ", "\n"), lv)
        }
        var last = 0
        for (m in tag.findAll(src)) {
            cur.append(src, last, m.range.first)
            last = m.range.last + 1
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            when {
                name.length == 2 && name[0] == 'h' && name[1] in '1'..'6' -> {
                    if (!closing) { flush(); level = minOf(name[1] - '0', 3) } else { flush(level); level = 0 }
                }
                name == "br" -> cur.append('\n')
                name == "img" || name == "image" -> {
                    flush()
                    hrefAttr.find(m.value)?.let { out += Block("\uFFFC", 0, image = resolve(base, it.groupValues[1])) }
                }
                name == "li" && !closing -> { flush(); cur.append("• ") }
                name in blockTags -> {
                    if (!closing && (name == "p" || name == "div") && headingClass.containsMatchIn(m.value)) {
                        flush(); level = if (out.none { it.image == null }) 1 else 2; classHeading = true
                    } else {
                        flush()
                        if (classHeading && closing) { level = 0; classHeading = false }
                    }
                }
                else -> {}
            }
        }
        cur.append(src, last, src.length)
        flush()
        return out
    }

    fun epub(epub: EpubBook): List<TextChapter> {
        val out = ArrayList<TextChapter>()
        epub.spine.forEachIndexed { i, path ->
            val bytes = epub.read(path) ?: return@forEachIndexed
            val raw = htmlToBlocks(String(bytes, Charsets.UTF_8), path)
            if (raw.none { it.image != null } && raw.sumOf { it.text.length } < 2) return@forEachIndexed
            // a short first line without sentence punctuation is almost always the chapter heading
            val blocks = raw.toMutableList()
            val fi = blocks.indexOfFirst { it.image == null }
            if (fi >= 0) {
                val b = blocks[fi]
                if (b.level == 0 && b.text.length <= 60 && !endPunct.containsMatchIn(b.text) && blocks.size > 2) blocks[fi] = Block(b.text, 1)
            }
            val title = epub.toc.lastOrNull { it.spineIndex <= i }?.label
                ?: blocks.firstOrNull { it.level in 1..2 }?.text
                ?: if (blocks.all { it.image != null } && out.isEmpty()) "Cover" else "Section ${out.size + 1}"
            out += TextChapter(title.take(80), i, blocks)
        }
        return out
    }

    // ---------------- PDF ----------------

    private fun cacheFile(ctx: Context, b: Book) = File(ctx.filesDir, "reflow").apply { mkdirs() }.let { File(it, b.id + ".v3.txt") }

    private const val PARA = "\u0001"
    private const val PAGE = "\u0002"

    /**
     * Text of the whole PDF. Chapters come from the PDF outline when it has one, otherwise 40-page parts.
     * Sentences that run across a page or part boundary are joined, so nothing is cut in the middle.
     * Cached on disk after the first time.
     */
    fun pdf(ctx: Context, b: Book, onProgress: (Float) -> Unit): List<TextChapter> {
        val cf = cacheFile(ctx, b)
        if (cf.exists()) runCatching { return load(cf) }
        val out = ArrayList<TextChapter>()
        PDDocument.load(File(b.path)).use { doc ->
            val n = doc.numberOfPages
            // chapter starts (1-based page numbers) from the outline
            val starts = sortedMapOf<Int, String>()
            runCatching {
                var item = doc.documentCatalog.documentOutline?.firstChild
                while (item != null) {
                    val node = item
                    val pg = runCatching { node.findDestinationPage(doc) }.getOrNull()
                    if (pg != null) {
                        val idx = doc.pages.indexOf(pg)
                        if (idx >= 0 && !starts.containsKey(idx + 1)) starts[idx + 1] = (node.title ?: "").trim().take(80)
                    }
                    item = node.nextSibling
                }
            }
            if (starts.size < 2) { starts.clear(); var p = 1; while (p <= n) { starts[p] = if (p == 1) "Start" else "Page $p"; p += 40 } }
            if (!starts.containsKey(1)) starts[1] = "Start"
            val bounds = starts.keys.toList()
            var carry: Block? = null          // unfinished paragraph from the previous part
            for ((ci, from) in bounds.withIndex()) {
                val to = if (ci + 1 < bounds.size) bounds[ci + 1] - 1 else n
                val st = PDFTextStripper()
                st.setSortByPosition(true); st.setStartPage(from); st.setEndPage(to)
                st.setParagraphEnd(PARA); st.setPageEnd(PAGE); st.setLineSeparator("\n")
                val raw = runCatching { st.getText(doc) }.getOrDefault("")
                val blocks = pdfParagraphs(raw).toMutableList()
                if (carry != null) {
                    if (blocks.isNotEmpty() && blocks[0].level == 0 && !endsSentence(carry.text)) blocks[0] = Block(carry.text + " " + blocks[0].text, 0)
                    else blocks.add(0, carry)
                    carry = null
                }
                // do not leave a sentence hanging at the end of a chapter: move it to the next one
                if (blocks.size > 1 && ci + 1 < bounds.size && !endsSentence(blocks.last().text)) carry = blocks.removeAt(blocks.lastIndex)
                if (blocks.isNotEmpty()) {
                    val first = blocks[0]
                    if (first.level == 0 && first.text.length <= 60 && !endsSentence(first.text) && blocks.size > 2) blocks[0] = Block(first.text, 1)
                    out += TextChapter(starts[from]?.ifBlank { null } ?: "Pages $from–$to", from, blocks)
                }
                onProgress(to.toFloat() / n)
            }
            if (carry != null && out.isNotEmpty()) {
                val l = out.removeAt(out.lastIndex)
                out += TextChapter(l.title, l.spine, l.blocks + carry)
            }
        }
        if (out.sumOf { it.chars } > 200) runCatching { save(cf, out) }
        return out
    }

    private fun endsSentence(t: String) = t.isNotEmpty() && t.trimEnd().last() in ".!?:;\"”’)…"

    private fun pdfParagraphs(raw: String): List<Block> {
        val out = ArrayList<Block>()
        val cur = StringBuilder()
        fun flush() { val t = cur.toString().trim(); cur.setLength(0); if (t.isNotEmpty()) out += Block(t.replace(wsRun, " "), 0) }
        // lines separated by PARA are paragraphs in the PDF's own layout; PAGE breaks never end a paragraph by themselves
        val text = raw.replace("\r", "").replace(PAGE, "\n")
        val maxLen = text.split('\n').maxOfOrNull { it.length } ?: 0
        for (para in text.split(PARA)) {
            val lines = para.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            for ((i, l) in lines.withIndex()) {
                if (cur.isNotEmpty()) {
                    if (cur.endsWith("-") && cur.length > 1 && cur[cur.length - 2].isLetter()) cur.setLength(cur.length - 1) else cur.append(' ')
                }
                cur.append(l)
                val short = l.length < maxLen * 0.5
                if (i < lines.lastIndex && short && endsSentence(l)) flush()
            }
            // the PDF says the paragraph ended here; only believe it if the text really finished a sentence,
            // otherwise it is a page break in the middle of a sentence
            if (endsSentence(cur.toString())) flush()
        }
        flush()
        return out
    }

    private fun save(f: File, chs: List<TextChapter>) {
        f.bufferedWriter().use { w ->
            for (c in chs) {
                w.write("C\t${c.spine}\t${c.title.replace('\t', ' ')}\n")
                for (b in c.blocks) w.write("B\t${b.level}\t${b.text.replace("\n", "\u2028")}\n")
            }
        }
    }

    private fun load(f: File): List<TextChapter> {
        val out = ArrayList<TextChapter>()
        var title = ""; var spine = 0; var blocks = ArrayList<Block>()
        fun end() { if (blocks.isNotEmpty()) out += TextChapter(title, spine, blocks); blocks = ArrayList() }
        f.forEachLine { l ->
            val p = l.split('\t', limit = 3)
            if (p.size < 3) return@forEachLine
            if (p[0] == "C") { end(); spine = p[1].toIntOrNull() ?: 0; title = p[2] } else blocks += Block(p[2].replace('\u2028', '\n'), p[1].toIntOrNull() ?: 0)
        }
        end()
        require(out.isNotEmpty())
        return out
    }
}

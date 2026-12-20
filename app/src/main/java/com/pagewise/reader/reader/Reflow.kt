package com.pagewise.reader.reader

import android.content.Context
import android.net.Uri
import com.pagewise.reader.data.Book
import com.pagewise.reader.dict.TextClean
import com.pagewise.reader.epub.EpubBook
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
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

    private fun cacheFile(ctx: Context, b: Book) = File(ctx.filesDir, "reflow").apply { mkdirs() }.let { File(it, b.id + ".v4.txt") }

    private class PLine(val page: Int, val x: Float, val y: Float, val w: Float, val size: Float, val bold: Boolean, val text: String)

    /** Collects every line of the PDF with its position and font size, so headings can be told from body text. */
    private class LineCollector : PDFTextStripper() {
        val lines = ArrayList<PLine>()
        private val buf = StringBuilder()
        private val pos = ArrayList<TextPosition>()
        init { sortByPosition = true }
        override fun writeString(text: String, textPositions: MutableList<TextPosition>) { buf.append(text); pos.addAll(textPositions) }
        override fun writeWordSeparator() { buf.append(' ') }
        override fun writeLineSeparator() { flushLine() }
        override fun writeParagraphEnd() { flushLine() }
        override fun writePageEnd() { flushLine() }
        private fun flushLine() {
            val t = buf.toString().trim()
            if (t.isNotEmpty() && pos.isNotEmpty()) {
                val sizes = pos.map { it.fontSizeInPt }.sorted()
                val size = sizes[sizes.size / 2]
                val bold = pos.count { (it.font?.name ?: "").lowercase().let { n -> "bold" in n || "black" in n || "heavy" in n } } * 2 > pos.size
                val x = pos.minOf { it.xDirAdj }
                val x2 = pos.maxOf { it.xDirAdj + it.widthDirAdj }
                lines += PLine(currentPageNo, x, pos.first().yDirAdj, x2 - x, size, bold, t)
            }
            buf.setLength(0); pos.clear()
        }
    }

    private val chapterWord = Regex("^(chapter|part|book|section|prologue|epilogue|preface|introduction|foreword|prelude|interlude|appendix|contents|acknowledg)", RegexOption.IGNORE_CASE)
    private fun isCaps(t: String): Boolean { val l = t.filter { it.isLetter() }; return l.length >= 3 && l.all { it.isUpperCase() } }
    private fun norm(t: String) = t.lowercase().replace(Regex("\\d+"), "0").trim()

    /** Saves the pictures of one page and returns their paths. */
    private fun pageImages(ctx: Context, b: Book, doc: PDDocument, pageIdx: Int, textLines: Int): List<String> {
        val out = ArrayList<String>()
        runCatching {
            val dir = File(ctx.filesDir, "reflow/${b.id}").apply { mkdirs() }
            var k = 0
            fun scan(res: PDResources?, depth: Int) {
                if (res == null || k >= 4) return
                for (name in res.xObjectNames) {
                    if (k >= 4) return
                    val x = runCatching { res.getXObject(name) }.getOrNull() ?: continue
                    if (x is PDImageXObject) {
                        if (x.width < 120 || x.height < 120) continue
                        if (textLines >= 5 && x.width.toLong() * x.height > 1_500_000L) continue      // a scan behind real text
                        val f = File(dir, "p${pageIdx}_$k.jpg")
                        if (!f.exists()) {
                            var bm = x.image ?: continue
                            val m = maxOf(bm.width, bm.height)
                            if (m > 1400) bm = android.graphics.Bitmap.createScaledBitmap(bm, bm.width * 1400 / m, bm.height * 1400 / m, true)
                            f.outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }
                        }
                        out += f.path; k++
                    } else if (x is PDFormXObject && depth < 2) scan(x.resources, depth + 1)
                }
            }
            scan(doc.getPage(pageIdx).resources, 0)
        }
        return out
    }

    private const val PARA = "\u0001"

    fun pdf(ctx: Context, b: Book, onProgress: (Float) -> Unit): List<TextChapter> {
        val cf = cacheFile(ctx, b)
        if (cf.exists()) runCatching { return load(cf) }
        val out = ArrayList<TextChapter>()
        PDDocument.load(File(b.path)).use { doc ->
            val n = doc.numberOfPages
            // 1. all lines with positions and fonts
            val col = LineCollector()
            col.setStartPage(1); col.setEndPage(n)
            runCatching { col.getText(doc) }
            var lines: List<PLine> = col.lines
            onProgress(0.35f)

            // 2. body font size, margin and line pitch
            val bySize = HashMap<Float, Int>()
            lines.forEach { bySize.merge((Math.round(it.size * 2f) / 2f), it.text.length) { a, c -> a + c } }
            val body = bySize.maxByOrNull { it.value }?.key ?: 12f
            val bodyLines = lines.filter { kotlin.math.abs(it.size - body) <= 0.6f }
            val margin = bodyLines.groupingBy { Math.round(it.x / 2f) * 2f }.eachCount().maxByOrNull { it.value }?.key ?: 0f
            val widths = bodyLines.map { it.w }.sorted()
            val maxW = if (widths.isEmpty()) 0f else widths[(widths.size * 0.95f).toInt().coerceAtMost(widths.size - 1)]
            val pitches = ArrayList<Float>()
            for (i in 1 until bodyLines.size) if (bodyLines[i].page == bodyLines[i - 1].page) {
                val d = bodyLines[i].y - bodyLines[i - 1].y
                if (d > body * 0.6f && d < body * 3f) pitches += d
            }
            pitches.sort()
            val pitch = if (pitches.isEmpty()) body * 1.3f else pitches[pitches.size / 2]

            // 3. running headers, footers and page numbers repeat on many pages: drop them
            val pages = lines.groupBy { it.page }
            val counts = HashMap<String, Int>()
            for ((_, ls) in pages) { setOf(ls.first(), ls.last()).forEach { counts.merge(norm(it.text), 1) { a, c -> a + c } } }
            val limit = maxOf(3, (pages.size * 0.2f).toInt())
            lines = lines.filter { l ->
                val pg = pages[l.page]!!
                val edge = l === pg.first() || l === pg.last()
                !(edge && (counts[norm(l.text)] ?: 0) >= limit && pages.size >= 6) && !(edge && l.text.length <= 6 && l.text.all { it.isDigit() || it == '-' || it == ' ' })
            }
            val byPage = lines.groupBy { it.page }

            // 4. chapters from the outline, otherwise 40-page parts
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

            var carry: Block? = null
            for ((ci, from) in bounds.withIndex()) {
                val to = if (ci + 1 < bounds.size) bounds[ci + 1] - 1 else n
                val blocks = ArrayList<Block>()
                val cur = StringBuilder()
                val pending = ArrayList<String>()
                val head = StringBuilder(); var headLevel = 0
                fun flushHead() { if (head.isNotEmpty()) { blocks += Block(head.toString().trim(), headLevel); head.setLength(0) } }
                fun flushPara() {
                    val t = cur.toString().trim(); cur.setLength(0)
                    if (t.isNotEmpty()) blocks += Block(t.replace(wsRun, " "), 0)
                    pending.forEach { blocks += Block("\uFFFC", 0, image = it) }; pending.clear()
                }
                var prev: PLine? = null
                for (pg in from..to) {
                    val ls = byPage[pg] ?: emptyList()
                    pending += pageImages(ctx, b, doc, pg - 1, ls.size)
                    if (ls.isEmpty()) { flushPara(); prev = null; continue }
                    for (l in ls) {
                        val big = l.size >= body * 1.22f
                        val chap = chapterWord.containsMatchIn(l.text) && isCaps(l.text) && l.text.length <= 90
                        val afterHead = head.isNotEmpty() && isCaps(l.text) && l.text.length <= 90 && l.page == (prev?.page ?: -1)
                        val shortBold = l.bold && l.text.length <= 70 && !endsSentence(l.text) && kotlin.math.abs(l.size - body) <= 0.6f
                        if (big || chap || afterHead || shortBold) {
                            if (head.isNotEmpty() && big && headLevel > 0 && (if (l.size >= body * 1.5f) 1 else 2) != headLevel) flushHead()
                            if (head.isEmpty()) {
                                flushPara()
                                headLevel = if (l.size >= body * 1.5f || chap) 1 else 2
                            }
                            if (head.isNotEmpty()) head.append('\n')
                            head.append(l.text)
                            prev = l; continue
                        }
                        flushHead()
                        val gap = if (prev != null && prev.page == l.page) l.y - prev.y else 0f
                        val indent = l.x > margin + body * 0.8f
                        val newPara = indent || gap > pitch * 1.55f
                        if (cur.isNotEmpty() && newPara && endsSentence(cur.toString())) flushPara()
                        if (cur.isNotEmpty()) {
                            if (cur.endsWith("-") && cur.length > 1 && cur[cur.length - 2].isLetter()) cur.setLength(cur.length - 1) else cur.append(' ')
                        }
                        cur.append(l.text)
                        if (l.w < maxW * 0.55f && endsSentence(l.text)) flushPara()
                        prev = l
                    }
                }
                flushHead(); flushPara()
                if (carry != null) {
                    if (blocks.isNotEmpty() && blocks[0].level == 0 && blocks[0].image == null && !endsSentence(carry.text)) blocks[0] = Block(carry.text + " " + blocks[0].text, 0)
                    else blocks.add(0, carry)
                    carry = null
                }
                // do not leave a sentence hanging at the end of a chapter: move it to the next one
                if (blocks.size > 1 && ci + 1 < bounds.size && blocks.last().image == null && blocks.last().level == 0 && !endsSentence(blocks.last().text)) carry = blocks.removeAt(blocks.lastIndex)
                if (blocks.isNotEmpty()) {
                    val title = blocks.firstOrNull { it.level in 1..2 }?.text?.lines()?.joinToString(" ")?.take(80)
                    out += TextChapter(starts[from]?.ifBlank { null } ?: title ?: "Pages $from–$to", from, blocks)
                }
                onProgress(0.35f + 0.65f * to / n)
            }
            if (carry != null && out.isNotEmpty()) {
                val l = out.removeAt(out.lastIndex)
                out += TextChapter(l.title, l.spine, l.blocks + carry)
            }
        }
        if (out.sumOf { it.chars } > 200 || out.any { c -> c.blocks.any { it.image != null } }) runCatching { save(cf, out) }
        return out
    }

    private fun endsSentence(t: String) = t.isNotEmpty() && t.trimEnd().last() in ".!?:;\"”’)…"

    private fun save(f: File, chs: List<TextChapter>) {
        f.bufferedWriter().use { w ->
            for (c in chs) {
                w.write("C\t${c.spine}\t${c.title.replace('\t', ' ').replace('\n', ' ')}\n")
                for (b in c.blocks) {
                    if (b.image != null) w.write("I\t0\t${b.image}\n")
                    else w.write("B\t${b.level}\t${b.text.replace("\n", "\u2028")}\n")
                }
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
            when (p[0]) {
                "C" -> { end(); spine = p[1].toIntOrNull() ?: 0; title = p[2] }
                "I" -> blocks += Block("\uFFFC", 0, image = p[2])
                else -> blocks += Block(p[2].replace('\u2028', '\n'), p[1].toIntOrNull() ?: 0)
            }
        }
        end()
        require(out.isNotEmpty())
        return out
    }
}

package com.pagewise.reader.reader

import android.content.Context
import com.pagewise.reader.data.Book
import com.pagewise.reader.dict.TextClean
import com.pagewise.reader.epub.EpubBook
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/** level 0 = body paragraph, 1..3 = heading size. */
class Block(val text: String, val level: Int)

/** One spine item (EPUB) or a run of pages (PDF), reduced to plain text blocks. */
class TextChapter(val title: String, val spine: Int, val blocks: List<Block>) {
    val chars: Int by lazy { blocks.sumOf { it.text.length + 1 } }
}

object Reflow {
    private val tag = Regex("<(/?)([a-zA-Z][a-zA-Z0-9]*)\\b[^>]*>")
    private val drop = Regex("(?is)<(script|style|head|svg|noscript)\\b[^>]*>.*?</\\1\\s*>|<!--.*?-->")
    private val blockTags = setOf("p", "div", "li", "tr", "blockquote", "section", "article", "ul", "ol", "table", "hr", "figure", "figcaption", "pre", "dd", "dt", "body", "aside", "header", "footer")
    private val wsRun = Regex("\\s+")

    fun htmlToBlocks(html: String): List<Block> {
        val body = html.substringAfter("<body", html).let { if (it === html) it else it.substringAfter('>') }
        val src = drop.replace(body, " ")
        val out = ArrayList<Block>()
        val cur = StringBuilder()
        var level = 0
        var inBlockquote = 0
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
                name == "li" && !closing -> { flush(); cur.append("• ") }
                name in blockTags -> flush()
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
            val blocks = htmlToBlocks(String(bytes, Charsets.UTF_8))
            if (blocks.sumOf { it.text.length } < 2) return@forEachIndexed
            val title = epub.toc.lastOrNull { it.spineIndex <= i }?.label
                ?: blocks.firstOrNull { it.level in 1..2 }?.text ?: "Section ${out.size + 1}"
            out += TextChapter(title.take(80), i, blocks)
        }
        return out
    }

    // ---------------- PDF ----------------

    private fun cacheFile(ctx: Context, b: Book) = File(ctx.filesDir, "reflow").apply { mkdirs() }.let { File(it, b.id + ".v2.txt") }

    /** PDF text per run of 6 pages; line-wrapped text is re-joined into paragraphs. Cached on disk after the first time. */
    fun pdf(ctx: Context, b: Book, onProgress: (Float) -> Unit): List<TextChapter> {
        val cf = cacheFile(ctx, b)
        if (cf.exists()) runCatching { return load(cf) }
        val out = ArrayList<TextChapter>()
        PDDocument.load(File(b.path)).use { doc ->
            val n = doc.numberOfPages
            val step = 6
            var p = 1
            while (p <= n) {
                val e = minOf(n, p + step - 1)
                val st = PDFTextStripper()
                st.setSortByPosition(true); st.setStartPage(p); st.setEndPage(e); st.setParagraphEnd("\n\n"); st.setLineSeparator("\n")
                val raw = runCatching { st.getText(doc) }.getOrDefault("")
                val blocks = pdfParagraphs(raw)
                if (blocks.isNotEmpty()) out += TextChapter(if (e == p) "Page $p" else "Pages $p–$e", p, blocks)
                onProgress(e.toFloat() / n)
                p = e + 1
            }
        }
        if (out.sumOf { it.chars } > 200) runCatching { save(cf, out) }
        return out
    }

    private fun pdfParagraphs(raw: String): List<Block> {
        val lines = raw.replace("\r", "").split('\n')
        val out = ArrayList<Block>()
        val cur = StringBuilder()
        val maxLen = lines.maxOfOrNull { it.length } ?: 0
        fun flush() { val t = cur.toString().trim(); cur.setLength(0); if (t.isNotEmpty()) out += Block(t.replace(wsRun, " "), 0) }
        var prevShort = false
        for (l0 in lines) {
            val l = l0.trim()
            if (l.isEmpty()) { flush(); prevShort = false; continue }
            if (cur.isNotEmpty()) {
                if (cur.endsWith("-") && cur.length > 1 && cur[cur.length - 2].isLetter()) cur.setLength(cur.length - 1)
                else cur.append(' ')
            }
            cur.append(l)
            val endsSentence = l.last() in ".!?:\"”’;"
            prevShort = l.length < maxLen * 0.55
            if (prevShort && endsSentence) flush()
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

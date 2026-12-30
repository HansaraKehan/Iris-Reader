package com.pagewise.reader.reader

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.graphics.drawable.BitmapDrawable
import android.text.style.AbsoluteSizeSpan
import android.text.style.ImageSpan
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan

class PageStyle(
    val widthPx: Int, val heightPx: Int, val textPx: Float, val lineMult: Float,
    val typeface: Typeface, val color: Int, val justify: Boolean,
    val images: (String) -> android.graphics.Bitmap? = { null },
)

/** A chapter laid out once at the page width; pages are just line ranges of it. */
class ChapterLayout(
    val chapter: TextChapter,
    val text: CharSequence,
    val layout: StaticLayout,
    val pageStart: IntArray,
    val justify: Boolean = false,
) {
    val pages get() = pageStart.size
    fun endLine(p: Int) = if (p + 1 < pageStart.size) pageStart[p + 1] else layout.lineCount
    fun startOffset(p: Int) = layout.getLineStart(pageStart[p])
    fun endOffset(p: Int) = layout.getLineEnd(endLine(p) - 1)
    fun pageOfOffset(off: Int): Int {
        val line = layout.getLineForOffset(off.coerceIn(0, text.length))
        var p = 0
        for (i in pageStart.indices) if (pageStart[i] <= line) p = i
        return p
    }

    private class JustInfo(val firstVis: Int, val visEnd: Int, val spaceCount: Int, val extra: Float, val targetRight: Float)

    /**
     * When StaticLayout uses JUSTIFICATION_MODE_INTER_WORD, some Android builds expand word
     * spaces during draw() while getPrimaryHorizontal()/getLineRight()/getOffsetForHorizontal()
     * and getSelectionPath() still report unjustified coordinates. Compare getLineRight() to
     * getParagraphRight() so we only compensate when the platform didn't already apply it.
     */
    private fun lineJustification(line: Int): JustInfo? {
        if (!justify || Build.VERSION.SDK_INT < 26) return null
        if (line < 0 || line >= layout.lineCount - 1) return null
        val lEnd = layout.getLineEnd(line)
        if (lEnd <= 0 || lEnd >= text.length || text[lEnd - 1] == '\n') return null
        if (layout.getParagraphAlignment(line) != Layout.Alignment.ALIGN_NORMAL) return null
        val lStart = layout.getLineStart(line)
        val visEnd = layout.getLineVisibleEnd(line)
        var firstVis = lStart
        while (firstVis < visEnd && text[firstVis] == ' ') firstVis++
        if (visEnd <= firstVis) return null
        var spaces = 0
        for (i in firstVis until visEnd) if (text[i] == ' ') spaces++
        if (spaces == 0) return null
        val targetRight = layout.getParagraphRight(line).toFloat()
        val unjEnd = if (visEnd < lEnd) layout.getPrimaryHorizontal(visEnd) else layout.getLineRight(line)
        val extra = targetRight - unjEnd
        if (extra <= 0.5f) return null
        return JustInfo(firstVis, visEnd, spaces, extra, targetRight)
    }

    private fun visualX(off: Int, info: JustInfo): Float {
        val c = off.coerceIn(info.firstVis, info.visEnd)
        if (c >= info.visEnd) return info.targetRight
        var spaces = 0
        for (i in info.firstVis until c) if (text[i] == ' ') spaces++
        return layout.getPrimaryHorizontal(c) + info.extra * spaces / info.spaceCount
    }

    fun offsetForHorizontal(line: Int, x: Float): Int {
        val info = lineJustification(line) ?: return layout.getOffsetForHorizontal(line, x)
        var spaces = 0
        if (x <= layout.getPrimaryHorizontal(info.firstVis)) return info.firstVis
        for (i in info.firstVis until info.visEnd) {
            val isSpace = text[i] == ' '
            val nextSpaces = if (isSpace) spaces + 1 else spaces
            val nextX = if (i + 1 >= info.visEnd) info.targetRight
            else layout.getPrimaryHorizontal(i + 1) + info.extra * nextSpaces / info.spaceCount
            if (x < nextX) return i
            spaces = nextSpaces
        }
        return (info.visEnd - 1).coerceAtLeast(info.firstVis)
    }

    fun fillSelectionPath(start: Int, end: Int, path: Path) {
        path.rewind()
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(0, text.length)
        if (e <= s) return
        if (!justify || Build.VERSION.SDK_INT < 26) {
            layout.getSelectionPath(s, e, path)
            return
        }
        val firstLine = layout.getLineForOffset(s)
        val lastLine = layout.getLineForOffset((e - 1).coerceAtLeast(s))
        for (line in firstLine..lastLine) {
            val visEnd = layout.getLineVisibleEnd(line)
            val lStart = maxOf(s, layout.getLineStart(line))
            val lEnd = minOf(e, visEnd)
            if (lEnd <= lStart) continue
            val info = lineJustification(line)
            val top = layout.getLineTop(line).toFloat()
            val bot = layout.getLineBottom(line).toFloat()
            val x0 = if (info != null) visualX(lStart, info) else layout.getPrimaryHorizontal(lStart)
            val x1 = if (info != null) visualX(lEnd, info)
                else if (lEnd >= visEnd) layout.getLineRight(line)
                else layout.getPrimaryHorizontal(lEnd)
            path.addRect(minOf(x0, x1), top, maxOf(x0, x1), bot, Path.Direction.CW)
        }
    }
}

class PagedBook(val chapters: List<ChapterLayout>, val style: PageStyle) {
    val firstPage = IntArray(chapters.size)
    val pageCount: Int
    val charsBefore = LongArray(chapters.size + 1)

    init {
        var n = 0
        for (i in chapters.indices) { firstPage[i] = n; n += chapters[i].pages; charsBefore[i + 1] = charsBefore[i] + chapters[i].text.length }
        pageCount = maxOf(1, n)
    }

    val totalChars get() = charsBefore.last().coerceAtLeast(1)

    fun chapterOf(page: Int): Int {
        var c = 0
        for (i in chapters.indices) if (firstPage[i] <= page) c = i
        return c
    }

    fun local(page: Int) = page - firstPage[chapterOf(page)]

    /** Layout-independent position: (chapter index, char offset in that chapter) of the top of a page. */
    fun anchorOf(page: Int): Pair<Int, Int> {
        val c = chapterOf(page)
        return c to chapters[c].startOffset(page - firstPage[c])
    }

    fun pageOf(chapter: Int, offset: Int): Int {
        val c = chapter.coerceIn(0, chapters.lastIndex)
        return firstPage[c] + chapters[c].pageOfOffset(offset)
    }

    fun fraction(chapter: Int, offset: Int): Float =
        ((charsBefore[chapter.coerceIn(0, chapters.lastIndex)] + offset).toFloat() / totalChars).coerceIn(0f, 1f)

    fun anchorForFraction(f: Float): Pair<Int, Int> {
        val target = (f.coerceIn(0f, 1f) * totalChars).toLong()
        var c = 0
        for (i in chapters.indices) if (charsBefore[i] <= target) c = i
        return c to (target - charsBefore[c]).toInt().coerceIn(0, chapters[c].text.length)
    }
}

object Paginator {
    fun build(chs: List<TextChapter>, st: PageStyle): PagedBook {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = st.textPx; typeface = st.typeface; color = st.color }
        val out = chs.map { layoutChapter(it, st, paint) }
        return PagedBook(out, st)
    }

    private fun layoutChapter(ch: TextChapter, st: PageStyle, paint: TextPaint): ChapterLayout {
        val sb = SpannableStringBuilder()
        val indent = (st.textPx * 1.4f).toInt()
        ch.blocks.forEachIndexed { i, b ->
            if (sb.isNotEmpty()) sb.append('\n')
            val start = sb.length
            if (b.image != null) {
                val bmp = st.images(b.image)
                if (bmp != null && bmp.width >= 48 && bmp.height >= 48) {
                    val sc = minOf(st.widthPx.toFloat() / bmp.width, st.heightPx * 0.9f / bmp.height, 2f)
                    val d = BitmapDrawable(null as android.content.res.Resources?, bmp)
                    d.setBounds(0, 0, (bmp.width * sc).toInt().coerceAtLeast(1), (bmp.height * sc).toInt().coerceAtLeast(1))
                    sb.append('\uFFFC')
                    sb.setSpan(ImageSpan(d, ImageSpan.ALIGN_BASELINE), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (sb.isNotEmpty()) sb.delete(sb.length - 1, sb.length)   // undo the separator of a skipped picture
            } else if (b.level > 0) {
                if (start > 0) { sb.append('\n') }
                val s2 = sb.length
                sb.append(b.text)
                val e = sb.length
                val scale = when (b.level) { 1 -> 1.7f; 2 -> 1.4f; else -> 1.18f }
                sb.setSpan(AbsoluteSizeSpan((st.textPx * scale).toInt()), s2, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), s2, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), s2, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.append('\n')   // blank line after the heading
            } else {
                sb.append(b.text)
                if (!b.text.startsWith("•") && i > 0 && ch.blocks[i - 1].level == 0)
                    sb.setSpan(LeadingMarginSpan.Standard(indent, 0), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (sb.isEmpty()) sb.append(" ")
        val b = StaticLayout.Builder.obtain(sb, 0, sb.length, paint, st.widthPx)
            .setLineSpacing(0f, st.lineMult).setIncludePad(false)
            .setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL)
        if (st.justify && Build.VERSION.SDK_INT >= 26) b.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        val layout = b.build()
        val starts = ArrayList<Int>()
        var top = 0
        var startLine = 0
        for (i in 0 until layout.lineCount) {
            if (i == startLine) { top = layout.getLineTop(i); starts += i; continue }
            if (layout.getLineBottom(i) - top > st.heightPx) {
                startLine = i; top = layout.getLineTop(i); starts += i
            }
        }
        return ChapterLayout(ch, sb, layout, starts.toIntArray(), st.justify)
    }
}

class Highlight(val chapter: Int, val sStart: Int, val sEnd: Int, val wStart: Int, val wEnd: Int)

/** Draws page [p] of [cl] with its top-left at the canvas origin. */
fun drawPageText(c: Canvas, cl: ChapterLayout, p: Int, width: Int, sentenceFill: Paint?, wordFill: Paint?, hl: Highlight?, scratch: Path) {
    val layout = cl.layout
    val start = cl.pageStart[p]
    val end = cl.endLine(p)
    val top = layout.getLineTop(start)
    val bottom = layout.getLineBottom(end - 1)
    c.save()
    c.clipRect(0f, 0f, width.toFloat(), (bottom - top).toFloat())
    c.translate(0f, -top.toFloat())
    if (hl != null && sentenceFill != null && wordFill != null) {
        cl.fillSelectionPath(hl.sStart, hl.sEnd, scratch); c.drawPath(scratch, sentenceFill)
        cl.fillSelectionPath(hl.wStart, hl.wEnd, scratch); c.drawPath(scratch, wordFill)
    }
    layout.draw(c)
    c.restore()
}

package com.pagewise.reader.dict

import java.io.File
import java.io.RandomAccessFile
import java.util.zip.Inflater

/** Random access into .dict or .dict.dz (dictzip) files. */
class DictData(file: File, private val dz: Boolean) : AutoCloseable {
    private val raf = RandomAccessFile(file, "r")
    private var chunkLen = 0
    private var chunkOffs = LongArray(0)
    private val cache = object : LinkedHashMap<Int, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, ByteArray>?) = size > 8
    }

    init {
        if (dz) parseDictzip()
    }

    private fun le16(b: ByteArray, p: Int) = (b[p].toInt() and 0xff) or ((b[p + 1].toInt() and 0xff) shl 8)

    private fun parseDictzip() {
        val n = minOf(raf.length(), 80_000L).toInt()
        val b = ByteArray(n)
        raf.seek(0); raf.readFully(b)
        val flg = b[3].toInt()
        var pos = 10
        var sizes = IntArray(0)
        if (flg and 4 != 0) {
            val xlen = le16(b, pos); pos += 2
            var sp = pos
            val end = pos + xlen
            while (sp + 4 <= end) {
                val len = le16(b, sp + 2)
                if (b[sp] == 'R'.code.toByte() && b[sp + 1] == 'A'.code.toByte()) {
                    chunkLen = le16(b, sp + 6)
                    val cnt = le16(b, sp + 8)
                    sizes = IntArray(cnt) { le16(b, sp + 10 + it * 2) }
                }
                sp += 4 + len
            }
            pos = end
        }
        if (flg and 8 != 0) { while (b[pos].toInt() != 0) pos++; pos++ }
        if (flg and 16 != 0) { while (b[pos].toInt() != 0) pos++; pos++ }
        if (flg and 2 != 0) pos += 2
        chunkOffs = LongArray(sizes.size + 1)
        var o = pos.toLong()
        for (i in sizes.indices) { chunkOffs[i] = o; o += sizes[i] }
        chunkOffs[sizes.size] = o
        require(chunkLen > 0 && sizes.isNotEmpty()) { "Not a dictzip file" }
    }

    private fun chunk(i: Int): ByteArray = cache.getOrPut(i) {
        val clen = (chunkOffs[i + 1] - chunkOffs[i]).toInt()
        val inp = ByteArray(clen)
        raf.seek(chunkOffs[i]); raf.readFully(inp)
        val inf = Inflater(true)
        inf.setInput(inp)
        val out = ByteArray(chunkLen)
        var n = 0
        while (n < out.size) {
            val r = inf.inflate(out, n, out.size - n)
            if (r == 0) break
            n += r
        }
        inf.end()
        if (n == out.size) out else out.copyOf(n)
    }

    @Synchronized
    fun read(off: Long, size: Int): ByteArray {
        if (!dz) {
            raf.seek(off)
            return ByteArray(size).also { raf.readFully(it) }
        }
        val out = ByteArray(size)
        var done = 0
        var pos = off
        while (done < size) {
            val ci = (pos / chunkLen).toInt()
            val inner = (pos % chunkLen).toInt()
            val c = chunk(ci)
            val take = minOf(size - done, c.size - inner)
            if (take <= 0) break
            System.arraycopy(c, inner, out, done, take)
            done += take; pos += take
        }
        return if (done == size) out else out.copyOf(done)
    }

    override fun close() = raf.close()
}

class StarDict(private val dir: File, private val ifo: File) : Dict {
    override val id: String = dir.name
    override var name: String = dir.name
    private val base = ifo.path.removeSuffix(".ifo")
    private var sameType = ""
    private var offBytes = 4
    private lateinit var idx: ByteArray
    private var starts = IntArray(0)
    private var count = 0
    private var syn: ByteArray? = null
    private var synStarts = IntArray(0)
    private var synCount = 0
    private lateinit var data: DictData

    init {
        val props = HashMap<String, String>()
        ifo.readLines().forEach { l -> val i = l.indexOf('='); if (i > 0) props[l.substring(0, i).trim()] = l.substring(i + 1).trim() }
        props["bookname"]?.takeIf { it.isNotBlank() }?.let { name = it }
        sameType = props["sametypesequence"] ?: ""
        if (props["idxoffsetbits"] == "64") offBytes = 8
        idx = File("$base.idx").takeIf { it.exists() }?.readBytes()
            ?: File("$base.idx.gz").takeIf { it.exists() }?.let { java.util.zip.GZIPInputStream(it.inputStream()).readBytes() }
            ?: throw IllegalStateException("missing .idx")
        starts = IntArray(props["wordcount"]?.toIntOrNull() ?: 1024)
        var p = 0
        while (p < idx.size) {
            var e = p
            while (e < idx.size && idx[e].toInt() != 0) e++
            if (count == starts.size) starts = starts.copyOf(count * 2)
            starts[count++] = p
            p = e + 1 + offBytes + 4
        }
        val dict = File("$base.dict")
        data = if (dict.exists()) DictData(dict, false) else DictData(File("$base.dict.dz"), true)
        File("$base.syn").takeIf { it.exists() }?.let { f ->
            val s = f.readBytes()
            syn = s
            synStarts = IntArray(1024)
            var q = 0
            while (q < s.size) {
                var e = q
                while (e < s.size && s[e].toInt() != 0) e++
                if (synCount == synStarts.size) synStarts = synStarts.copyOf(synCount * 2)
                synStarts[synCount++] = q
                q = e + 1 + 4
            }
        }
    }

    private fun lower(b: Int) = if (b in 65..90) b + 32 else b

    /** Compare table word at [start] with needle, ASCII case-insensitive (StarDict ordering). */
    private fun cmp(buf: ByteArray, start: Int, needle: ByteArray): Int {
        var i = 0
        while (true) {
            val a = if (start + i < buf.size) buf[start + i].toInt() and 0xff else 0
            val aEnd = a == 0
            val bEnd = i >= needle.size
            if (aEnd && bEnd) return 0
            if (aEnd) return -1
            if (bEnd) return 1
            val x = lower(a)
            val y = lower(needle[i].toInt() and 0xff)
            if (x != y) return x - y
            i++
        }
    }

    private fun wordOf(buf: ByteArray, start: Int): String {
        var e = start
        while (e < buf.size && buf[e].toInt() != 0) e++
        return String(buf, start, e - start, Charsets.UTF_8)
    }

    private fun readInt(b: ByteArray, p: Int) =
        ((b[p].toInt() and 0xff) shl 24) or ((b[p + 1].toInt() and 0xff) shl 16) or ((b[p + 2].toInt() and 0xff) shl 8) or (b[p + 3].toInt() and 0xff)

    private fun readOff(p: Int): Long {
        var v = 0L
        for (i in 0 until offBytes) v = (v shl 8) or (idx[p + i].toLong() and 0xff)
        return v
    }

    private fun matches(buf: ByteArray, sts: IntArray, n: Int, needle: ByteArray): List<Int> {
        var lo = 0
        var hi = n - 1
        var hit = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = cmp(buf, sts[mid], needle)
            if (c == 0) { hit = mid; break } else if (c < 0) lo = mid + 1 else hi = mid - 1
        }
        if (hit < 0) return emptyList()
        var a = hit
        var b = hit
        while (a > 0 && cmp(buf, sts[a - 1], needle) == 0) a--
        while (b < n - 1 && cmp(buf, sts[b + 1], needle) == 0) b++
        return (a..b).toList()
    }

    override fun lookup(word: String): List<String> {
        val needle = word.toByteArray(Charsets.UTF_8)
        val entries = LinkedHashSet<Int>()
        matches(idx, starts, count, needle).forEach { entries += it }
        val s = syn
        if (s != null) {
            matches(s, synStarts, synCount, needle).forEach { si ->
                var e = synStarts[si]
                while (s[e].toInt() != 0) e++
                val target = readInt(s, e + 1)
                if (target in 0 until count) entries += target
            }
        }
        val out = ArrayList<String>()
        for (i in entries) {
            val st = starts[i]
            var e = st
            while (idx[e].toInt() != 0) e++
            val off = readOff(e + 1)
            val size = readInt(idx, e + 1 + offBytes)
            val raw = runCatching { data.read(off, size) }.getOrNull() ?: continue
            out += render(raw)
        }
        return out
    }

    private fun render(raw: ByteArray): String {
        val sb = StringBuilder()
        var p = 0
        var k = 0
        while (p < raw.size) {
            val t: Char
            if (sameType.isNotEmpty()) {
                if (k >= sameType.length) break
                t = sameType[k]
            } else {
                t = raw[p].toInt().toChar(); p++
            }
            val last = sameType.isNotEmpty() && k == sameType.length - 1
            val bytes: ByteArray
            if (t.isLowerCase()) {
                var e = p
                if (last) e = raw.size else while (e < raw.size && raw[e].toInt() != 0) e++
                bytes = raw.copyOfRange(p, e)
                p = e + 1
            } else {
                if (last) { bytes = raw.copyOfRange(p, raw.size); p = raw.size } else {
                    val sz = readInt(raw, p); p += 4
                    bytes = raw.copyOfRange(p, minOf(p + sz, raw.size)); p += sz
                }
            }
            k++
            val text = String(bytes, Charsets.UTF_8).trimEnd('\u0000')
            when (t) {
                'm', 'l', 'g' -> sb.append("<div>").append(escape(text).replace("\n", "<br>")).append("</div>")
                't', 'y' -> sb.append("<div class=\"pw-ph\">/").append(escape(text)).append("/</div>")
                'x' -> sb.append("<div>").append(xdxf(text)).append("</div>")
                'h', 'w', 'k' -> sb.append(text)
                else -> {}
            }
        }
        return sb.toString()
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun xdxf(s: String): String = s
        .replace(Regex("<k>.*?</k>", RegexOption.DOT_MATCHES_ALL), "")
        .replace("<ex>", "<i>").replace("</ex>", "</i>")
        .replace("<tr>", "<span class=\"pw-ph\">[").replace("</tr>", "]</span>")
        .replace("<kref>", "<b>").replace("</kref>", "</b>")
        .replace("<def>", "<div>").replace("</def>", "</div>")
        .replace(Regex("</?(xdxf|ar|co|pos|abr|dtrn)[^>]*>"), " ")

    override fun resource(path: String): Pair<String, ByteArray>? = fileResource(dir, path)

    override fun close() {
        data.close()
    }
}

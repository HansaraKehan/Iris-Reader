package com.pagewise.reader.dict

import org.anarres.lzo.LzoAlgorithm
import org.anarres.lzo.LzoLibrary
import org.anarres.lzo.lzo_uintp
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.util.zip.Inflater

/**
 * Reader for MDict .mdx / .mdd files, format versions 1.x and 2.x (not encrypted).
 * Keys are held in memory; record blocks are read and decompressed on demand.
 */
class MdxFile(private val file: File, private val isMdd: Boolean) : AutoCloseable {
    private val raf = RandomAccessFile(file, "r")
    var title = ""
    var stylesheet = ""
    private var version = 2.0
    private var numW = 8
    private lateinit var charset: Charset
    private var utf16 = false

    private class Key(@JvmField val key: String, @JvmField val off: Long)

    private lateinit var keys: Array<Key>
    private var sortedOffs = LongArray(0)
    private var recComp = LongArray(0)
    private var recDecStart = LongArray(0)
    private var recFileOff = LongArray(0)
    private var recDecSize = LongArray(0)
    private val cache = object : LinkedHashMap<Int, ByteArray>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, ByteArray>?) = size > 6
    }

    init {
        load()
    }

    private fun be(b: ByteArray, p: Int, w: Int): Long {
        var v = 0L
        for (i in 0 until w) v = (v shl 8) or (b[p + i].toLong() and 0xff)
        return v
    }

    private fun readAt(pos: Long, len: Int): ByteArray {
        val b = ByteArray(len)
        raf.seek(pos); raf.readFully(b)
        return b
    }

    private fun decompress(b: ByteArray, off: Int, len: Int, decompSize: Int): ByteArray {
        val type = b[off].toInt() and 0xff
        val start = off + 8
        val clen = len - 8
        return when (type) {
            0 -> b.copyOfRange(start, start + clen)
            2 -> {
                val inf = Inflater()
                inf.setInput(b, start, clen)
                val out = ByteArray(decompSize)
                var n = 0
                while (n < decompSize) {
                    val r = inf.inflate(out, n, decompSize - n)
                    if (r == 0 && (inf.finished() || inf.needsInput())) break
                    n += r
                }
                inf.end()
                out
            }
            1 -> {
                val dec = LzoLibrary.getInstance().newDecompressor(LzoAlgorithm.LZO1X, null)
                val out = ByteArray(decompSize)
                val outLen = lzo_uintp()
                outLen.value = decompSize
                dec.decompress(b, start, clen, out, 0, outLen)
                out
            }
            else -> throw IOException("Unknown MDict compression $type")
        }
    }

    private fun load() {
        val hl = be(readAt(0, 4), 0, 4).toInt()
        val head = String(readAt(4, hl), Charsets.UTF_16LE)
        val attrs = HashMap<String, String>()
        Regex("(\\w+)=\"(.*?)\"", RegexOption.DOT_MATCHES_ALL).findAll(head).forEach { attrs[it.groupValues[1]] = it.groupValues[2] }
        title = (attrs["Title"] ?: "").replace(Regex("<[^>]*>"), "").trim()
        stylesheet = attrs["StyleSheet"] ?: ""
        version = attrs["GeneratedByEngineVersion"]?.toDoubleOrNull() ?: 2.0
        if (version >= 3.0) throw IOException("MDict v3 files are not supported")
        numW = if (version >= 2.0) 8 else 4
        val enc = when (val e = attrs["Encrypted"]?.trim()) {
            null, "", "No", "no", "0" -> 0
            "Yes", "yes" -> 1
            else -> e.toIntOrNull() ?: 0
        }
        if (enc != 0) throw IOException("Encrypted dictionaries are not supported")
        val encName = attrs["Encoding"]?.trim().orEmpty()
        utf16 = isMdd || encName.equals("UTF-16", true) || encName.equals("UTF-16LE", true)
        charset = when {
            utf16 -> Charsets.UTF_16LE
            encName.isEmpty() || encName.equals("UTF-8", true) -> Charsets.UTF_8
            encName.equals("GBK", true) || encName.equals("GB2312", true) || encName.equals("GB18030", true) -> Charset.forName("GB18030")
            encName.equals("Big5", true) || encName.equals("BIG5", true) -> Charset.forName("Big5")
            else -> runCatching { Charset.forName(encName) }.getOrDefault(Charsets.UTF_8)
        }

        var pos = 4L + hl + 4
        // key section header
        val khSize = if (version >= 2.0) 40 else 16
        val kh = readAt(pos, khSize)
        pos += khSize
        if (version >= 2.0) pos += 4
        val numKeyBlocks = be(kh, 0, numW)
        val keyInfoDecomp: Long
        val keyInfoSize: Long
        val keyBlocksSize: Long
        if (version >= 2.0) {
            keyInfoDecomp = be(kh, 16, numW); keyInfoSize = be(kh, 24, numW); keyBlocksSize = be(kh, 32, numW)
        } else {
            keyInfoDecomp = 0; keyInfoSize = be(kh, 8, numW); keyBlocksSize = be(kh, 12, numW)
        }
        val infoRaw = readAt(pos, keyInfoSize.toInt())
        pos += keyInfoSize
        val info = if (version >= 2.0) decompress(infoRaw, 0, infoRaw.size, keyInfoDecomp.toInt()) else infoRaw

        // key block info -> (compressed, decompressed) sizes
        val blkComp = ArrayList<Int>()
        val blkDecomp = ArrayList<Int>()
        val bw = if (version >= 2.0) 2 else 1
        val term = if (version >= 2.0) 1 else 0
        val unit = if (utf16) 2 else 1
        var i = 0
        while (i < info.size) {
            i += numW // entries in block
            val headSize = be(info, i, bw).toInt(); i += bw
            i += (headSize + term) * unit
            val tailSize = be(info, i, bw).toInt(); i += bw
            i += (tailSize + term) * unit
            blkComp += be(info, i, numW).toInt(); i += numW
            blkDecomp += be(info, i, numW).toInt(); i += numW
        }
        if (blkComp.size.toLong() != numKeyBlocks) throw IOException("Corrupt key info")

        val kb = readAt(pos, keyBlocksSize.toInt())
        pos += keyBlocksSize
        val list = ArrayList<Key>()
        var kp = 0
        for (b in blkComp.indices) {
            val blk = decompress(kb, kp, blkComp[b], blkDecomp[b])
            kp += blkComp[b]
            var s = 0
            while (s < blk.size) {
                val id = be(blk, s, numW)
                var e = s + numW
                if (utf16) { while (e + 1 < blk.size && !(blk[e].toInt() == 0 && blk[e + 1].toInt() == 0)) e += 2 }
                else { while (e < blk.size && blk[e].toInt() != 0) e++ }
                val text = String(blk, s + numW, e - (s + numW), charset)
                list += Key(text.trim(), id)
                s = e + unit
            }
        }
        // record section
        val rh = readAt(pos, numW * 4)
        pos += numW * 4
        val numRec = be(rh, 0, numW).toInt()
        val recInfoSize = be(rh, numW * 2, numW).toInt()
        val ri = readAt(pos, recInfoSize)
        pos += recInfoSize
        recComp = LongArray(numRec); recDecSize = LongArray(numRec)
        recDecStart = LongArray(numRec); recFileOff = LongArray(numRec)
        var dec = 0L
        var fo = pos
        for (r in 0 until numRec) {
            recComp[r] = be(ri, r * numW * 2, numW)
            recDecSize[r] = be(ri, r * numW * 2 + numW, numW)
            recDecStart[r] = dec; recFileOff[r] = fo
            dec += recDecSize[r]; fo += recComp[r]
        }

        sortedOffs = LongArray(list.size) { list[it].off }.also { it.sort() }
        val norm = if (isMdd) { k: String -> k.lowercase() } else { k: String -> k.lowercase() }
        keys = list.map { Key(norm(it.key), it.off) }.toTypedArray()
        keys.sortWith { a, b -> a.key.compareTo(b.key) }
    }

    private fun block(i: Int): ByteArray = synchronized(cache) {
        cache.getOrPut(i) {
            val raw = readAt(recFileOff[i], recComp[i].toInt())
            decompress(raw, 0, raw.size, recDecSize[i].toInt())
        }
    }

    private fun recordAt(off: Long): ByteArray {
        var lo = 0
        var hi = recDecStart.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (recDecStart[mid] <= off) lo = mid else hi = mid - 1
        }
        val b = block(lo)
        val local = (off - recDecStart[lo]).toInt()
        // next greater offset
        var l = 0
        var h = sortedOffs.size
        while (l < h) { val m = (l + h) ushr 1; if (sortedOffs[m] <= off) l = m + 1 else h = m }
        val blockEnd = recDecStart[lo] + b.size
        val next = if (l < sortedOffs.size) minOf(sortedOffs[l], blockEnd) else blockEnd
        val end = (next - recDecStart[lo]).toInt().coerceIn(local, b.size)
        return b.copyOfRange(local, end)
    }

    /** All raw records stored under [key] (case-insensitive). */
    fun records(key: String): List<ByteArray> {
        val k = key.lowercase().trim()
        var lo = 0
        var hi = keys.size - 1
        var hit = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = keys[mid].key.compareTo(k)
            if (c == 0) { hit = mid; break } else if (c < 0) lo = mid + 1 else hi = mid - 1
        }
        if (hit < 0) return emptyList()
        var a = hit
        var b = hit
        while (a > 0 && keys[a - 1].key == k) a--
        while (b < keys.size - 1 && keys[b + 1].key == k) b++
        return (a..b).mapNotNull { runCatching { recordAt(keys[it].off) }.getOrNull() }
    }

    fun text(rec: ByteArray): String {
        var s = String(rec, charset)
        s = s.trimEnd('\u0000', '\r', '\n')
        return s
    }

    override fun close() = raf.close()
}

class MdxDict(private val dir: File, mdx: File, mdds: List<File>) : Dict {
    override val id: String = dir.name
    override var name: String = dir.name
    private val main = MdxFile(mdx, false)
    private val res = mdds.mapNotNull { runCatching { MdxFile(it, true) }.getOrNull() }

    init {
        if (main.title.isNotBlank() && !main.title.equals("Title (No HTML code allowed)", true)) name = main.title
    }

    override fun lookup(word: String): List<String> {
        val out = ArrayList<String>()
        for (r in main.records(word)) {
            var t = main.text(r)
            var guard = 0
            while (t.startsWith("@@@LINK=") && guard++ < 4) {
                val target = t.removePrefix("@@@LINK=").trim()
                t = main.records(target).firstOrNull()?.let { main.text(it) } ?: ""
            }
            if (t.isNotBlank()) out += t
        }
        return out
    }

    override fun resource(path: String): Pair<String, ByteArray>? {
        fileResource(dir, path)?.let { return it }
        val clean = path.trimStart('/')
        val keys = listOf("\\" + clean.replace('/', '\\'), clean.replace('/', '\\'), "/$clean")
        for (m in res) for (k in keys) {
            val rec = m.records(k).firstOrNull() ?: continue
            return mimeOf(clean) to rec
        }
        return null
    }

    override fun close() {
        main.close(); res.forEach { it.close() }
    }
}

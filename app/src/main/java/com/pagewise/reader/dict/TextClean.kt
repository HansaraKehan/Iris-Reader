package com.pagewise.reader.dict

/** Turns dictionary HTML (MDX entries especially) into short, readable plain text. Safe to run on text that is already plain. */
object TextClean {
    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "ensp" to " ", "emsp" to " ",
        "thinsp" to " ", "ndash" to "–", "mdash" to "—", "hellip" to "…", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“",
        "rdquo" to "”", "middot" to "·", "bull" to "•", "copy" to "©", "reg" to "®", "trade" to "™", "deg" to "°",
        "times" to "×", "laquo" to "«", "raquo" to "»", "rarr" to "→", "larr" to "←", "eacute" to "é", "egrave" to "è",
        "agrave" to "à", "aacute" to "á", "uuml" to "ü", "ouml" to "ö", "auml" to "ä", "ccedil" to "ç", "ntilde" to "ñ",
        "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ecirc" to "ê", "acirc" to "â", "ocirc" to "ô", "szlig" to "ß",
    )

    private val entity = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]{1,8});")

    fun decode(s: String): String {
        if (!s.contains('&')) return s
        return entity.replace(s) { m ->
            val g = m.groupValues[1]
            when {
                g.startsWith("#x") || g.startsWith("#X") -> g.substring(2).toIntOrNull(16)?.let { cp(it) } ?: m.value
                g.startsWith("#") -> g.substring(1).toIntOrNull()?.let { cp(it) } ?: m.value
                else -> named[g] ?: named[g.lowercase()] ?: m.value
            }
        }
    }

    private fun cp(i: Int) = if (i in 1..0x10FFFF) String(Character.toChars(i)) else ""

    private val dropBlocks = Regex("(?is)<(script|style|head|title|svg|audio|video|object|noscript)\\b[^>]*>.*?</\\1\\s*>")
    private val comments = Regex("(?s)<!--.*?-->")
    private val soundLinks = Regex("(?is)<a\\b[^>]*href\\s*=\\s*[\"']?(sound|snd|file)[^>]*>.*?</a>")
    private val images = Regex("(?is)<img\\b[^>]*>")
    private val blockEnd = Regex("(?i)</(p|div|li|tr|h[1-6]|dt|dd|ul|ol|table|section|blockquote|pre)\\s*>|<br\\s*/?>|<hr\\b[^>]*>")
    private val liOpen = Regex("(?i)<li\\b[^>]*>")
    private val inlineKeep = Regex("(?i)</?(b|i|em|strong|u|sup|sub|small|big|tt|code)\\b[^>]*>")
    private val anyTag = Regex("<[^>]*>")
    private val ws = Regex("[ \\t\\u00A0\\u2000-\\u200B\\u202F\\u3000]+")
    private val symbolsOnly = Regex("^[\\p{Punct}\\s•·|–—]*$")

    /** All-purpose HTML to text: one line per block, no tags, no entities. */
    fun htmlToText(html: String): String {
        var s = html
        if (!s.contains('<') && !s.contains('&')) return tidy(s)
        s = comments.replace(s, " ")
        s = dropBlocks.replace(s, " ")
        s = soundLinks.replace(s, " ")
        s = images.replace(s, " ")
        s = liOpen.replace(s, "\n• ")
        s = blockEnd.replace(s, "\n")
        s = inlineKeep.replace(s, "")
        s = anyTag.replace(s, " ")
        s = decode(s)
        return tidy(s)
    }

    private fun tidy(raw: String): String {
        val out = ArrayList<String>()
        for (line0 in raw.split('\n')) {
            var l = ws.replace(line0.replace("\r", ""), " ").trim()
            l = l.replace(" ,", ",").replace(" .", ".").replace(" ;", ";").replace(" :", ":")
                .replace("( ", "(").replace(" )", ")").replace("[ ", "[").replace(" ]", "]").replace(" ?", "?").replace(" !", "!")
            l = l.replace("•  ", "• ")
            if (l.isEmpty() || symbolsOnly.matches(l)) continue
            if (out.isNotEmpty() && out.last() == l) continue
            out += l
        }
        return out.joinToString("\n")
    }

    /**
     * Dictionary entry to the text we store and show in Words, the widget and notifications.
     * Drops the repeated headword line and caps the length at a line boundary where possible.
     */
    fun meaning(html: String, headword: String = "", max: Int = 2400): String {
        val lines = htmlToText(html).split('\n').toMutableList()
        val hw = headword.trim().lowercase()
        if (hw.isNotEmpty()) {
            while (lines.isNotEmpty() && lines.first().lowercase().trim('•', ' ', '·') == hw) lines.removeAt(0)
            if (lines.isNotEmpty() && lines.first().lowercase().startsWith("$hw ") && lines.first().length < hw.length + 30) {
                // "word /wɜːd/" style heading with the phonetic: keep, it is useful
            }
        }
        val sb = StringBuilder()
        for (l in lines) {
            if (sb.length + l.length + 1 > max) {
                if (sb.isEmpty()) sb.append(l.take(max).trimEnd()).append('…')
                break
            }
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(l)
        }
        return sb.toString()
    }

    /** Short single-paragraph version for notifications and small widgets: lines joined with " · ". */
    fun oneLine(text: String, max: Int = 160): String {
        val j = meaning(text, max = max * 2).lines().joinToString("  ·  ")
        return if (j.length <= max) j else j.take(max).trimEnd() + "…"
    }

    // ------------------------------------------------------------------------------------------
    // Structured entry: headword, pronunciations, part of speech, numbered senses and examples
    // ------------------------------------------------------------------------------------------

    class Sense(val text: String, val examples: List<String>)
    class Group(val pos: String, val senses: List<Sense>)
    class Entry(val headword: String, val phonetics: List<String>, val groups: List<Group>, val notes: List<String>) {
        val isEmpty get() = groups.isEmpty() && notes.isEmpty()
        val senseCount get() = groups.sumOf { it.senses.size }
    }

    private val cefrLine = Regex("(?i)^(oxford\\s*)?\\d{0,5}\\s*(cefr\\s*)?[abc][12]$|^\\d{3,5}$|^(oxford\\s*)?\\d{3,5}\\s*(cefr\\s*)?[abc][12]\\s*$")
    private val capsLabel = Regex("^[A-Z][A-Z &/'-]{4,}$")
    private val phon = Regex("/[^/\\n]{2,40}/")
    private val posLine = Regex("(?i)^(noun|verb|adjective|adverb|preposition|conjunction|pronoun|exclamation|interjection|determiner|modal verb|auxiliary verb|phrasal verb|prefix|suffix|abbreviation|number|n|v|adj|adv|prep|conj|pron|exclam|det)\\.?(\\s*[\\[(].{0,40}[\\])])*(\\s*(,|/|and)\\s*(noun|verb|adjective|adverb|n|v|adj|adv)\\.?)*\\s*$")
    private val numbered = Regex("^(\\d{1,2})[.)]?\\s+(.+)$")
    private val noteStart = Regex("(?i)^(compare|see also|see|synonym|opposite|note|idioms?|idm|phr v|origin|word family)\\b.*")
    private val bullet = Regex("^[•\\-–*▪]\\s*")

    private fun posName(s: String): String {
        val l = s.lowercase().trimEnd('.')
        return when (l.substringBefore(' ').substringBefore('[').substringBefore('(').trim()) {
            "n" -> "noun"; "v" -> "verb"; "adj" -> "adjective"; "adv" -> "adverb"; "prep" -> "preposition"
            "conj" -> "conjunction"; "pron" -> "pronoun"; "exclam" -> "exclamation"; "det" -> "determiner"
            else -> s.trim().trimEnd('.')
        }
    }

    fun parse(text: String, headword: String = ""): Entry {
        val hw = headword.trim().lowercase()
        val lines = meaning(text, headword, 100_000).split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val phonetics = ArrayList<String>()
        val notes = ArrayList<String>()
        val groups = ArrayList<Group>()
        var pos = ""
        var senses = ArrayList<Sense>()
        var curText: String? = null
        var curEx = ArrayList<String>()
        fun flushSense() { curText?.let { senses.add(Sense(it, curEx.toList())) }; curText = null; curEx = ArrayList() }
        fun flushGroup() { flushSense(); if (senses.isNotEmpty()) groups.add(Group(pos, senses.toList())); senses = ArrayList() }

        for (raw in lines) {
            var l = raw
            val plain = l.replace("·", "").replace("•", "").trim().lowercase()
            if (hw.isNotEmpty() && (plain == hw || plain.replace(" ", "") == hw.replace(" ", ""))) continue    // ward·robe
            if (cefrLine.matches(l) || capsLabel.matches(l)) continue
            if (l.length <= 3 && !l.any { it.isLetter() }) continue
            val ph = phon.findAll(l).map { it.value }.toList()
            if (ph.isNotEmpty() && l.length < 90 && senses.isEmpty() && curText == null) {
                val label = Regex("(?i)\\b(BrE|NAmE|UK|US|AmE)\\b").findAll(l).map { it.value }.toList()
                ph.forEachIndexed { i, p -> phonetics.add(((label.getOrNull(i)?.let { "$it " }) ?: "") + p) }
                continue
            }
            if (posLine.matches(l)) { flushGroup(); pos = posName(l); continue }
            if (noteStart.matches(l)) { flushSense(); notes.add(l); continue }
            val isBullet = bullet.containsMatchIn(l)
            l = bullet.replace(l, "")
            val m = numbered.matchEntire(l)
            when {
                m != null && !isBullet -> { flushSense(); curText = m.groupValues[2] }
                isBullet && curText != null -> curEx.add(l)
                curText == null -> curText = l
                else -> curEx.add(l)       // plain line after a definition is usually its example sentence
            }
        }
        flushGroup()
        return Entry(headword, phonetics.distinct(), groups, notes)
    }

    /** "noun · a large cupboard for clothes; the clothes a person owns" for widget and notifications. */
    fun brief(text: String, headword: String = "", max: Int = 160): String {
        val e = parse(text, headword)
        if (e.isEmpty) return oneLine(text, max)
        val g = e.groups.firstOrNull() ?: return oneLine(text, max)
        val body = g.senses.take(2).joinToString("; ") { it.text.trimEnd('.', ';') }
        val s = (if (g.pos.isNotBlank()) g.pos.take(4).trimEnd('.') + ". " else "") + body
        return if (s.length <= max) s else s.take(max).trimEnd() + "…"
    }
}

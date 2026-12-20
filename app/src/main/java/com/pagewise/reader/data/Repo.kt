package com.pagewise.reader.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Status { READING, TO_READ, FINISHED }
enum class Mood { ECSTATIC, HAPPY, NEUTRAL, SAD }

data class Book(
    val id: String, val path: String, val title: String, val author: String, val fmt: String,
    val cover: String, val progress: Float, val pos: String, val added: Long,
    val lastRead: Long, val finished: Boolean, val seconds: Long,
) {
    val status: Status
        get() = when {
            finished -> Status.FINISHED
            lastRead > 0 || progress > 0f -> Status.READING
            else -> Status.TO_READ
        }
}

data class Word(
    val word: String, val meaning: String, val dict: String, val context: String, val book: String,
    val count: Int, val firstTs: Long, val lastTs: Long,
) {
    /** Latest and repeatedly searched words come first. */
    val score: Double
        get() {
            val days = ((System.currentTimeMillis() - lastTs) / 86_400_000.0).coerceAtLeast(0.0)
            return count * 1.0 + 8.0 / (1.0 + days * 1.5)
        }
}

data class Stats(
    val streak: Int, val bestStreak: Int,
    val todaySec: Int, val weekSec: Int, val prevWeekSec: Int,
    val daysRead7: Int, val daysRead30: Int,
    val totalSec: Long, val avg30Sec: Int, val bestDaySec: Int,
    val secByDay: Map<LocalDate, Int>, val last7: List<Pair<LocalDate, Int>>,
    val finishedBooks: Int, val wordCount: Int,
    val mood: Mood, val growthPct: Int?,
)

const val MIN_DAY_SEC = 60

class Repo(ctx: Context) {
    private val helper = object : SQLiteOpenHelper(ctx, "pagewise.db", null, 1) {
        override fun onCreate(d: SQLiteDatabase) {
            d.execSQL(
                "CREATE TABLE books(id TEXT PRIMARY KEY, path TEXT, title TEXT, author TEXT, fmt TEXT, cover TEXT," +
                    " progress REAL DEFAULT 0, pos TEXT DEFAULT '', added INTEGER, last_read INTEGER DEFAULT 0," +
                    " finished INTEGER DEFAULT 0, seconds INTEGER DEFAULT 0)"
            )
            d.execSQL("CREATE TABLE daily(day TEXT, book_id TEXT, seconds INTEGER, PRIMARY KEY(day, book_id))")
            d.execSQL(
                "CREATE TABLE words(word TEXT PRIMARY KEY, meaning TEXT, dict TEXT, context TEXT, book TEXT," +
                    " count INTEGER, first_ts INTEGER, last_ts INTEGER)"
            )
        }

        override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}
    }
    private val db: SQLiteDatabase get() = helper.writableDatabase

    // ---------- books ----------
    private fun rowToBook(c: android.database.Cursor) = Book(
        c.getString(0), c.getString(1), c.getString(2), c.getString(3) ?: "", c.getString(4), c.getString(5) ?: "",
        c.getFloat(6), c.getString(7) ?: "", c.getLong(8), c.getLong(9), c.getInt(10) == 1, c.getLong(11),
    )

    private val bookCols = "id,path,title,author,fmt,cover,progress,pos,added,last_read,finished,seconds"

    @Synchronized
    fun books(): List<Book> {
        val out = ArrayList<Book>()
        db.rawQuery("SELECT $bookCols FROM books ORDER BY last_read DESC, added DESC", null).use {
            while (it.moveToNext()) out += rowToBook(it)
        }
        return out
    }

    @Synchronized
    fun book(id: String): Book? =
        db.rawQuery("SELECT $bookCols FROM books WHERE id=?", arrayOf(id)).use { if (it.moveToFirst()) rowToBook(it) else null }

    @Synchronized
    fun hasBook(id: String) = book(id) != null

    @Synchronized
    fun insertBook(b: Book) {
        val v = ContentValues().apply {
            put("id", b.id); put("path", b.path); put("title", b.title); put("author", b.author)
            put("fmt", b.fmt); put("cover", b.cover); put("progress", b.progress); put("pos", b.pos)
            put("added", b.added); put("last_read", b.lastRead); put("finished", if (b.finished) 1 else 0)
            put("seconds", b.seconds)
        }
        db.insertWithOnConflict("books", null, v, SQLiteDatabase.CONFLICT_IGNORE)
    }

    @Synchronized
    fun setCover(id: String, path: String) { db.execSQL("UPDATE books SET cover=? WHERE id=?", arrayOf<Any>(path, id)) }

    @Synchronized
    fun deleteBook(id: String) {
        db.delete("books", "id=?", arrayOf(id))
    }

    @Synchronized
    fun saveProgress(id: String, progress: Float, pos: String, finished: Boolean) {
        val v = ContentValues().apply {
            put("progress", progress); put("pos", pos); put("last_read", System.currentTimeMillis())
            put("finished", if (finished) 1 else 0)
        }
        db.update("books", v, "id=?", arrayOf(id))
    }

    @Synchronized
    fun markFinished(id: String, finished: Boolean) {
        val v = ContentValues().apply { put("finished", if (finished) 1 else 0); if (finished) put("progress", 1f) }
        db.update("books", v, "id=?", arrayOf(id))
    }

    @Synchronized
    fun addSeconds(bookId: String, sec: Int) {
        if (sec <= 0) return
        val day = LocalDate.now().toString()
        val upd = db.compileStatement("UPDATE daily SET seconds=seconds+? WHERE day=? AND book_id=?")
        upd.bindLong(1, sec.toLong()); upd.bindString(2, day); upd.bindString(3, bookId)
        val changed = upd.executeUpdateDelete()
        if (changed == 0) {
            db.execSQL("INSERT INTO daily(day,book_id,seconds) VALUES(?,?,?)", arrayOf<Any>(day, bookId, sec))
        }
        db.execSQL("UPDATE books SET seconds=seconds+? WHERE id=?", arrayOf<Any>(sec, bookId))
    }

    // ---------- backup support ----------
    private fun ensureState() = db.execSQL(
        "CREATE TABLE IF NOT EXISTS bstate(id TEXT PRIMARY KEY, title TEXT, progress REAL, pos TEXT, last_read INTEGER, finished INTEGER, seconds INTEGER, added INTEGER)"
    )

    /** Everything worth keeping across a reinstall, as JSON. */
    @Synchronized
    fun exportJson(prefs: Map<String, Any?>): org.json.JSONObject {
        ensureState()
        val o = org.json.JSONObject().put("app", "iris-reader").put("version", 1).put("time", System.currentTimeMillis())
        val bs = org.json.JSONArray()
        val seen = HashSet<String>()
        db.rawQuery("SELECT id,title,progress,pos,last_read,finished,seconds,added FROM books", null).use {
            while (it.moveToNext()) { seen += it.getString(0); bs.put(stateRow(it)) }
        }
        db.rawQuery("SELECT id,title,progress,pos,last_read,finished,seconds,added FROM bstate", null).use {
            while (it.moveToNext()) if (it.getString(0) !in seen) bs.put(stateRow(it))
        }
        o.put("books", bs)
        val da = org.json.JSONArray()
        db.rawQuery("SELECT day,book_id,seconds FROM daily", null).use {
            while (it.moveToNext()) da.put(org.json.JSONArray().put(it.getString(0)).put(it.getString(1)).put(it.getLong(2)))
        }
        o.put("daily", da)
        val wa = org.json.JSONArray()
        db.rawQuery("SELECT word,meaning,dict,context,book,count,first_ts,last_ts FROM words", null).use {
            while (it.moveToNext()) wa.put(
                org.json.JSONObject().put("word", it.getString(0)).put("meaning", it.getString(1) ?: "").put("dict", it.getString(2) ?: "")
                    .put("context", it.getString(3) ?: "").put("book", it.getString(4) ?: "").put("count", it.getInt(5))
                    .put("first", it.getLong(6)).put("last", it.getLong(7))
            )
        }
        o.put("words", wa)
        val pj = org.json.JSONObject()
        prefs.forEach { (k, v) ->
            val t = when (v) { is String -> "s"; is Boolean -> "b"; is Int -> "i"; is Float -> "f"; is Long -> "l"; else -> null }
            if (t != null && k != "backupTree") pj.put(k, org.json.JSONObject().put("t", t).put("v", if (v is Float) v.toDouble() else v))
        }
        o.put("prefs", pj)
        return o
    }

    private fun stateRow(c: android.database.Cursor) = org.json.JSONObject().put("id", c.getString(0)).put("title", c.getString(1) ?: "")
        .put("progress", c.getDouble(2)).put("pos", c.getString(3) ?: "").put("last", c.getLong(4)).put("finished", c.getInt(5))
        .put("seconds", c.getLong(6)).put("added", c.getLong(7))

    /** Merges a backup into this database. Reading time keeps the larger value per day, words the larger count. Returns the prefs to apply. */
    @Synchronized
    fun importJson(o: org.json.JSONObject): org.json.JSONObject {
        ensureState()
        db.beginTransaction()
        try {
            o.optJSONArray("books")?.let { a ->
                for (i in 0 until a.length()) {
                    val b = a.getJSONObject(i)
                    val v = ContentValues().apply {
                        put("id", b.getString("id")); put("title", b.optString("title")); put("progress", b.optDouble("progress", 0.0))
                        put("pos", b.optString("pos")); put("last_read", b.optLong("last")); put("finished", b.optInt("finished"))
                        put("seconds", b.optLong("seconds")); put("added", b.optLong("added"))
                    }
                    db.insertWithOnConflict("bstate", null, v, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            o.optJSONArray("daily")?.let { a ->
                for (i in 0 until a.length()) {
                    val r = a.getJSONArray(i)
                    val day = r.getString(0); val bid = r.getString(1); val sec = r.getLong(2)
                    val n = db.compileStatement("UPDATE daily SET seconds=MAX(seconds,?) WHERE day=? AND book_id=?").apply {
                        bindLong(1, sec); bindString(2, day); bindString(3, bid)
                    }.executeUpdateDelete()
                    if (n == 0) db.execSQL("INSERT INTO daily(day,book_id,seconds) VALUES(?,?,?)", arrayOf<Any>(day, bid, sec))
                }
            }
            o.optJSONArray("words")?.let { a ->
                for (i in 0 until a.length()) {
                    val w = a.getJSONObject(i)
                    val word = w.getString("word"); val cnt = w.optInt("count", 1); val first = w.optLong("first"); val last = w.optLong("last")
                    val n = db.compileStatement("UPDATE words SET count=MAX(count,?), last_ts=MAX(last_ts,?), first_ts=MIN(first_ts,?) WHERE word=?").apply {
                        bindLong(1, cnt.toLong()); bindLong(2, last); bindLong(3, first); bindString(4, word)
                    }.executeUpdateDelete()
                    if (n == 0) db.execSQL(
                        "INSERT INTO words(word,meaning,dict,context,book,count,first_ts,last_ts) VALUES(?,?,?,?,?,?,?,?)",
                        arrayOf<Any>(word, w.optString("meaning"), w.optString("dict"), w.optString("context"), w.optString("book"), cnt, first, last),
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        applyAllStates()
        return o.optJSONObject("prefs") ?: org.json.JSONObject()
    }

    /** Puts saved progress back on books that are in the library. */
    @Synchronized
    fun applyAllStates() {
        ensureState()
        db.execSQL(
            "UPDATE books SET progress=(SELECT progress FROM bstate s WHERE s.id=books.id), pos=(SELECT pos FROM bstate s WHERE s.id=books.id)," +
                " last_read=(SELECT last_read FROM bstate s WHERE s.id=books.id), finished=(SELECT finished FROM bstate s WHERE s.id=books.id)," +
                " seconds=(SELECT seconds FROM bstate s WHERE s.id=books.id) WHERE id IN (SELECT id FROM bstate) AND last_read=0 AND progress=0"
        )
    }

    /** After a reinstall, library rows may point at files that no longer exist. Keep their progress aside and drop the rows. */
    @Synchronized
    fun pruneMissingBooks() {
        ensureState()
        for (b in books()) {
            if (java.io.File(b.path).exists()) continue
            val v = ContentValues().apply {
                put("id", b.id); put("title", b.title); put("progress", b.progress); put("pos", b.pos); put("last_read", b.lastRead)
                put("finished", if (b.finished) 1 else 0); put("seconds", b.seconds); put("added", b.added)
            }
            db.insertWithOnConflict("bstate", null, v, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("books", "id=?", arrayOf(b.id))
        }
    }

    // ---------- words ----------
    @Synchronized
    fun recordLookup(word: String, meaning: String, dict: String, context: String, book: String) {
        val w = word.trim().lowercase()
        if (w.isEmpty()) return
        val now = System.currentTimeMillis()
        val exists = db.rawQuery("SELECT count FROM words WHERE word=?", arrayOf(w)).use { it.moveToFirst() }
        if (exists) {
            val v = ContentValues().apply {
                put("last_ts", now)
                if (meaning.isNotBlank()) { put("meaning", meaning); put("dict", dict) }
                if (context.isNotBlank()) put("context", context)
                if (book.isNotBlank()) put("book", book)
            }
            db.update("words", v, "word=?", arrayOf(w))
            db.execSQL("UPDATE words SET count=count+1 WHERE word=?", arrayOf<Any>(w))
        } else {
            val v = ContentValues().apply {
                put("word", w); put("meaning", meaning); put("dict", dict); put("context", context)
                put("book", book); put("count", 1); put("first_ts", now); put("last_ts", now)
            }
            db.insert("words", null, v)
        }
    }

    @Synchronized
    fun words(): List<Word> {
        val out = ArrayList<Word>()
        db.rawQuery("SELECT word,meaning,dict,context,book,count,first_ts,last_ts FROM words", null).use {
            while (it.moveToNext()) out += Word(
                it.getString(0), it.getString(1) ?: "", it.getString(2) ?: "", it.getString(3) ?: "",
                it.getString(4) ?: "", it.getInt(5), it.getLong(6), it.getLong(7)
            )
        }
        return out.sortedByDescending { it.score }
    }

    fun topWords(n: Int) = words().take(n)

    @Synchronized
    fun deleteWord(word: String) {
        db.delete("words", "word=?", arrayOf(word))
    }

    // ---------- stats ----------
    @Synchronized
    fun stats(): Stats {
        val secByDay = HashMap<LocalDate, Int>()
        db.rawQuery("SELECT day, SUM(seconds) FROM daily GROUP BY day", null).use {
            while (it.moveToNext()) runCatching { secByDay[LocalDate.parse(it.getString(0))] = it.getInt(1) }
        }
        val today = LocalDate.now()
        fun sec(d: LocalDate) = secByDay[d] ?: 0
        fun read(d: LocalDate) = sec(d) >= MIN_DAY_SEC

        // current streak: counts back from today, or from yesterday if today isn't read yet
        var streak = 0
        var d = if (read(today)) today else today.minusDays(1)
        while (read(d)) { streak++; d = d.minusDays(1) }

        // best streak
        var best = 0
        if (secByDay.isNotEmpty()) {
            val days = secByDay.filterValues { it >= MIN_DAY_SEC }.keys.sorted()
            var run = 0
            var prev: LocalDate? = null
            for (x in days) {
                run = if (prev != null && ChronoUnit.DAYS.between(prev, x) == 1L) run + 1 else 1
                if (run > best) best = run
                prev = x
            }
        }

        val last7 = (6 downTo 0).map { today.minusDays(it.toLong()).let { x -> x to sec(x) } }
        val weekSec = last7.sumOf { it.second }
        val prevWeek = (7..13).sumOf { sec(today.minusDays(it.toLong())) }
        val days7 = last7.count { it.second >= MIN_DAY_SEC }
        val days30 = (0..29).count { read(today.minusDays(it.toLong())) }
        val sum30 = (0..29).sumOf { sec(today.minusDays(it.toLong())) }

        val growth: Double = when {
            prevWeek > 0 -> (weekSec - prevWeek).toDouble() / prevWeek
            weekSec > 0 -> 1.0
            else -> 0.0
        }
        val score = days7 * 10 + growth.coerceIn(-1.0, 1.0) * 15
        val mood = when {
            score >= 60 -> Mood.ECSTATIC
            score >= 38 -> Mood.HAPPY
            score >= 15 -> Mood.NEUTRAL
            else -> Mood.SAD
        }
        val finished = db.rawQuery("SELECT COUNT(*) FROM books WHERE finished=1", null).use { it.moveToFirst(); it.getInt(0) }
        val wc = db.rawQuery("SELECT COUNT(*) FROM words", null).use { it.moveToFirst(); it.getInt(0) }

        return Stats(
            streak, best, sec(today), weekSec, prevWeek, days7, days30,
            secByDay.values.sumOf { it.toLong() }, sum30 / 30, secByDay.values.maxOrNull() ?: 0,
            secByDay, last7, finished, wc, mood,
            if (prevWeek > 0) (growth * 100).toInt() else null,
        )
    }
}

package com.pagewise.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.pagewise.reader.epub.EpubBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

object Library {
    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Copies the file into app storage, reads title/author/cover, and registers it. Returns the book (new or existing). */
    suspend fun import(ctx: Context, repo: Repo, uri: Uri): Book? = withContext(Dispatchers.IO) {
        var name = "book"
        var size = 0L
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) { name = it.getString(0) ?: name; size = it.getLong(1) }
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext != "epub" && ext != "pdf") return@withContext null
        val id = md5("$name:$size")
        repo.book(id)?.let { return@withContext it }

        val dir = File(ctx.filesDir, "books").apply { mkdirs() }
        val dest = File(dir, "$id.$ext")
        ctx.contentResolver.openInputStream(uri)?.use { i -> dest.outputStream().use { i.copyTo(it) } } ?: return@withContext null

        var title = name.substringBeforeLast('.')
        var author = ""
        val coverFile = File(File(ctx.filesDir, "covers").apply { mkdirs() }, "$id.jpg")
        if (ext == "epub") runCatching { EpubBook(dest).use { e -> if (e.title.isNotBlank()) title = e.title; author = e.author } }
        val cover = makeCover(dest, ext, coverFile)
        val b = Book(id, dest.path, title, author, ext, cover, 0f, "", System.currentTimeMillis(), 0, false, 0)
        repo.insertBook(b)
        runCatching { repo.applyAllStates() }
        repo.book(id) ?: b
    }

    /** Writes a cover thumbnail for the book and returns its path, or "" when none can be made. */
    fun makeCover(dest: File, ext: String, coverFile: File): String {
        var cover = ""
        runCatching {
            if (ext == "epub") {
                EpubBook(dest).use { e ->
                    val bytes = e.coverPath?.let { cp -> e.read(cp) } ?: e.firstImage()?.let { e.read(it) }
                    if (bytes != null) {
                        val o = BitmapFactory.Options().apply { inSampleSize = 2 }
                        val bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                        if (bm != null) { save(scale(bm, 420), coverFile); cover = coverFile.path }
                    }
                }
            } else {
                ParcelFileDescriptor.open(dest, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        if (r.pageCount > 0) r.openPage(0).use { pg ->
                            val w = 420
                            val h = (w.toFloat() * pg.height / pg.width).toInt()
                            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            Canvas(bm).drawColor(Color.WHITE)
                            pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            save(bm, coverFile); cover = coverFile.path
                        }
                    }
                }
            }
        }
        return cover
    }

    /** Books added before covers worked, or whose cover file went missing, get another try. */
    fun refreshCovers(ctx: Context, repo: Repo) {
        for (b in repo.books()) {
            if (b.cover.isNotBlank() && File(b.cover).exists()) continue
            val f = File(b.path)
            if (!f.exists()) continue
            val cf = File(File(ctx.filesDir, "covers").apply { mkdirs() }, "${b.id}.jpg")
            val c = makeCover(f, b.fmt, cf)
            if (c.isNotBlank()) repo.setCover(b.id, c)
        }
    }

    private fun scale(b: Bitmap, w: Int): Bitmap {
        if (b.width <= w) return b
        return Bitmap.createScaledBitmap(b, w, (b.height.toFloat() * w / b.width).toInt(), true)
    }

    private fun save(b: Bitmap, f: File) = f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }

    /** Imports every .epub/.pdf under a folder the user picked. */
    suspend fun scanTree(ctx: Context, repo: Repo, tree: Uri): Int = withContext(Dispatchers.IO) {
        var n = 0
        fun walk(d: DocumentFile) {
            d.listFiles().forEach { f ->
                if (f.isDirectory) walk(f)
                else {
                    val ext = f.name?.substringAfterLast('.', "")?.lowercase()
                    if (ext == "epub" || ext == "pdf") {
                        val id = md5("${f.name}:${f.length()}")
                        if (!repo.hasBook(id)) {
                            val imported = kotlinx.coroutines.runBlocking { import(ctx, repo, f.uri) }
                            if (imported != null) n++
                        }
                    }
                }
            }
        }
        DocumentFile.fromTreeUri(ctx, tree)?.let { walk(it) }
        n
    }

    fun delete(ctx: Context, repo: Repo, b: Book) {
        File(b.path).delete()
        if (b.cover.isNotBlank()) File(b.cover).delete()
        repo.deleteBook(b.id)
    }
}

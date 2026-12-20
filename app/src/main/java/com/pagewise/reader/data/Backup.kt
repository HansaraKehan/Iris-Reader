package com.pagewise.reader.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.pagewise.reader.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Reading data (time per day, streaks, badges, words, book progress and settings) can leave the app in three ways:
 *  1. Android Auto Backup to the user's Google Drive (see res/xml/backup_rules.xml), restored by Android on reinstall.
 *  2. A hidden ".iris-backup.json" kept up to date in a folder the user picks; survives uninstalling.
 *  3. Manual export and import of a file (the system picker can save it to Google Drive).
 */
object Backup {
    const val HIDDEN_NAME = ".iris-backup.json"

    private fun json(): String = Graph.repo.exportJson(Graph.prefs.all()).toString()

    /** Writes the backup into the chosen folder, if one is set. Safe to call often. */
    suspend fun autoSave(ctx: Context) = withContext(Dispatchers.IO) {
        val tree = Graph.prefs.backupTree
        if (tree.isBlank()) return@withContext
        runCatching {
            val treeUri = Uri.parse(tree)
            val doc = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
            val file = findChild(ctx, treeUri, DocumentsContract.getTreeDocumentId(treeUri), HIDDEN_NAME)
                ?: DocumentsContract.createDocument(ctx.contentResolver, doc, "application/json", HIDDEN_NAME)
            if (file != null) {
                ctx.contentResolver.openOutputStream(file, "wt")?.use { it.write(json().toByteArray()) }
                Graph.prefs.backupTime = System.currentTimeMillis()
            }
        }
    }

    private fun findChild(ctx: Context, tree: Uri, parentId: String, name: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        ctx.contentResolver.query(
            children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c ->
            while (c.moveToNext()) if (c.getString(1) == name) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
        }
        return null
    }

    /** Reads the hidden file back from the chosen folder. */
    suspend fun restoreFromFolder(ctx: Context, tree: Uri): Boolean = withContext(Dispatchers.IO) {
        val f = findChild(ctx, tree, DocumentsContract.getTreeDocumentId(tree), HIDDEN_NAME) ?: return@withContext false
        restore(ctx, f)
    }

    suspend fun export(ctx: Context, to: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { ctx.contentResolver.openOutputStream(to, "wt")?.use { it.write(json().toByteArray()) } != null }.getOrDefault(false)
    }

    suspend fun restore(ctx: Context, from: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val text = ctx.contentResolver.openInputStream(from)?.use { it.readBytes().decodeToString() } ?: return@runCatching false
            val o = JSONObject(text)
            if (o.optString("app") != "iris-reader") return@runCatching false
            val prefs = Graph.repo.importJson(o)
            Graph.prefs.restore(prefs)
            true
        }.getOrDefault(false)
    }
}

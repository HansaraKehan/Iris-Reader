package com.pagewise.reader.work

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import com.pagewise.reader.Graph
import com.pagewise.reader.MainActivity
import com.pagewise.reader.R
import com.pagewise.reader.dict.TextClean
import java.util.concurrent.TimeUnit

/** Periodically shows one saved word with its meaning. Latest and most-searched words come first. */
class WordNotifyWorker(private val ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        if (Graph.prefs.notifEnabled) post(ctx)
        return Result.success()
    }

    companion object {
        const val CHANNEL = "words"
        private const val WORK = "word_notify"

        fun schedule(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            if (!Graph.prefs.notifEnabled) { wm.cancelUniqueWork(WORK); return }
            val hours = Graph.prefs.notifHours.coerceAtLeast(1).toLong()
            val req = PeriodicWorkRequestBuilder<WordNotifyWorker>(hours, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        /** Returns false if there was nothing to show or notifications are blocked. */
        fun post(ctx: Context): Boolean {
            val nm = NotificationManagerCompat.from(ctx)
            if (!nm.areNotificationsEnabled()) return false
            val words = Graph.repo.topWords(10).filter { it.meaning.isNotBlank() }
            if (words.isEmpty()) return false
            val i = Graph.prefs.notifCursor % words.size
            Graph.prefs.notifCursor = i + 1
            val w = words[i]
            val open = PendingIntent.getActivity(
                ctx, 1,
                Intent(ctx, com.pagewise.reader.ui.WordDetailActivity::class.java).putExtra("word", w.word).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(w.word)
                .setContentText(TextClean.brief(w.meaning, w.word, 120))
                .setColor(com.pagewise.reader.ui.accentArgb(false))
                .setStyle(NotificationCompat.BigTextStyle().bigText(TextClean.brief(w.meaning, w.word, 480) + if (w.context.isNotBlank()) "\n\n“${w.context.take(200)}”" else ""))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            return runCatching { nm.notify(4242, n); true }.getOrDefault(false)
        }
    }
}

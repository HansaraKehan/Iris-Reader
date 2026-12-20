package com.pagewise.reader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.pagewise.reader.data.Prefs
import com.pagewise.reader.data.Repo
import com.pagewise.reader.dict.DictManager
import com.pagewise.reader.work.WordNotifyWorker
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

object Graph {
    lateinit var app: Application
    lateinit var prefs: Prefs
    lateinit var repo: Repo
    lateinit var dicts: DictManager
}

class PagewiseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.app = this
        Graph.prefs = Prefs(this)
        Graph.repo = Repo(this)
        Graph.dicts = DictManager(this)
        PDFBoxResourceLoader.init(this)
        Thread { runCatching { Graph.repo.pruneMissingBooks() }; runCatching { com.pagewise.reader.data.Library.refreshCovers(this, Graph.repo) } }.start()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(WordNotifyWorker.CHANNEL, "Word reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
        WordNotifyWorker.schedule(this)
    }
}

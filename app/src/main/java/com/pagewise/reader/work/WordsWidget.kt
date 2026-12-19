package com.pagewise.reader.work

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.pagewise.reader.Graph
import com.pagewise.reader.MainActivity
import com.pagewise.reader.R
import com.pagewise.reader.data.Word

class WordsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, mgr, it) }
    }

    companion object {
        private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).putExtra("tab", "words").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_words)
            val svc = Intent(ctx, WordsWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            rv.setRemoteAdapter(R.id.widget_list, svc)
            rv.setEmptyView(R.id.widget_list, R.id.widget_empty)
            val pi = openApp(ctx)
            rv.setOnClickPendingIntent(R.id.widget_root, pi)
            rv.setOnClickPendingIntent(R.id.widget_empty, pi)
            rv.setPendingIntentTemplate(R.id.widget_list, pi)
            mgr.updateAppWidget(id, rv)
        }

        /** Call after the word list changes. */
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, WordsWidget::class.java))
            if (ids.isNotEmpty()) mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }
    }
}

class WordsWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val ctx: Context) : RemoteViewsFactory {
        private var items: List<Word> = emptyList()

        override fun onCreate() {}
        override fun onDataSetChanged() { items = Graph.repo.topWords(20) }
        override fun onDestroy() {}
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews {
            val w = items.getOrNull(position) ?: return RemoteViews(ctx.packageName, R.layout.widget_item)
            return RemoteViews(ctx.packageName, R.layout.widget_item).apply {
                val times = if (w.count > 1) "  ×${w.count}" else ""
                setTextViewText(R.id.w_word, w.word + times)
                setTextViewText(R.id.w_meaning, w.meaning.ifBlank { "(no meaning saved)" })
                val fill = Intent().putExtra("tab", "words")
                setOnClickFillInIntent(R.id.w_word, fill)
                setOnClickFillInIntent(R.id.w_meaning, fill)
            }
        }
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = (items.getOrNull(position)?.word?.hashCode() ?: position).toLong()
        override fun hasStableIds() = true
    }
}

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
import com.pagewise.reader.dict.TextClean

class WordsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, mgr, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val d = when (intent.action) { ACTION_BIGGER -> 1; ACTION_SMALLER -> -1; else -> 0 }
        if (d != 0) {
            Graph.prefs.widgetFontSp = (Graph.prefs.widgetFontSp + d).coerceIn(10, 24)
            val mgr = AppWidgetManager.getInstance(context)
            mgr.getAppWidgetIds(ComponentName(context, WordsWidget::class.java)).forEach { update(context, mgr, it) }
            refresh(context)
        }
    }

    companion object {
        const val ACTION_BIGGER = "com.irisreader.app.WIDGET_BIGGER"
        const val ACTION_SMALLER = "com.irisreader.app.WIDGET_SMALLER"

        private fun isNight(ctx: Context) =
            (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

        private fun action(ctx: Context, a: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, WordsWidget::class.java).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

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
            rv.setTextColor(R.id.widget_title, com.pagewise.reader.ui.accentArgb(isNight(ctx)))
            rv.setTextViewTextSize(R.id.widget_title, android.util.TypedValue.COMPLEX_UNIT_SP, Graph.prefs.widgetFontSp + 1f)
            rv.setOnClickPendingIntent(R.id.w_minus, action(ctx, ACTION_SMALLER, 11))
            rv.setOnClickPendingIntent(R.id.w_plus, action(ctx, ACTION_BIGGER, 12))
            val pi = openApp(ctx)
            rv.setOnClickPendingIntent(R.id.widget_root, pi)
            rv.setOnClickPendingIntent(R.id.widget_empty, pi)
            rv.setPendingIntentTemplate(
                R.id.widget_list,
                PendingIntent.getActivity(
                    ctx, 1, Intent(ctx, com.pagewise.reader.ui.WordDetailActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
                ),
            )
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
                val fs = Graph.prefs.widgetFontSp.toFloat()
                val night = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
                val times = if (w.count > 1) "   ${w.count} lookups" else ""
                setTextViewText(R.id.w_word, w.word + times)
                setTextColor(R.id.w_word, com.pagewise.reader.ui.accentArgb(night))
                setTextViewTextSize(R.id.w_word, android.util.TypedValue.COMPLEX_UNIT_SP, fs + 2f)
                setTextViewText(R.id.w_meaning, TextClean.brief(w.meaning, w.word, 220).ifBlank { "No meaning saved" })
                setTextViewTextSize(R.id.w_meaning, android.util.TypedValue.COMPLEX_UNIT_SP, fs)
                val fill = Intent().putExtra("word", w.word)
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

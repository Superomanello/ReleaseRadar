package ru.releaseradar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ReleaseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { id ->
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            Scheduler.enqueueCheck(context)
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ru.releaseradar.WIDGET_REFRESH"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, ReleaseWidgetProvider::class.java)
            )
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            id: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.release_widget)

            val today = java.time.LocalDate.now()
            val todayText = today.toString()
            val yesterdayText = today.minusDays(1).toString()
            val stored = Store.loadReleases(context)

            val recent = stored
                .filter { it.date != null && it.date in yesterdayText..todayText }
                .sortedByDescending { it.date }
            val upcoming = stored
                .filter { it.date != null && it.date > todayText }
                .sortedBy { it.date }
            val releases = (recent + upcoming).take(5)
            val res = Locales.wrap(context)

            val body = if (releases.isEmpty()) {
                res.getString(R.string.widget_empty)
            } else {
                releases.joinToString("\n") { release ->
                    val date = release.date?.let { " · $it" } ?: ""
                    "${release.artist} - ${release.title}$date"
                }
            }

            views.setTextViewText(R.id.widget_title, res.getString(R.string.widget_title))
            views.setTextViewText(R.id.widget_body, body)

            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)

            val refresh = PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, ReleaseWidgetProvider::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh, refresh)

            manager.updateAppWidget(id, views)
        }
    }
}

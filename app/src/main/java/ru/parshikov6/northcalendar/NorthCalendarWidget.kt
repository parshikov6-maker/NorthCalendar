package ru.parshikov6.northcalendar

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONArray
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class NorthCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateOne(context, manager, it) }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NorthCalendarWidget::class.java))
            ids.forEach { updateOne(context, manager, it) }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_north_calendar)
            val prefs = context.getSharedPreferences("north_calendar_local", Context.MODE_PRIVATE)
            val array = runCatching { JSONArray(prefs.getString("tasks", "[]")) }.getOrNull() ?: JSONArray()
            val today = LocalDate.now()
            val dateText = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("ru")))
            val upcoming = buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val date = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                    if (!item.optBoolean("done") && !date.isBefore(today)) {
                        add(date to (item.optString("time") to item.optString("title")))
                    }
                }
            }.sortedWith(compareBy<Pair<LocalDate, Pair<String, String>>> { it.first }.thenBy { it.second.first })
            views.setTextViewText(R.id.widget_date, dateText.replaceFirstChar { it.titlecase(Locale("ru")) })
            views.setTextViewText(R.id.widget_count, "Дел: ${upcoming.size}")
            val lines = upcoming.take(3).joinToString("\n") { (date, details) ->
                val day = if (date == today) "Сегодня" else date.format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
                "$day · ${details.first}  ${details.second}"
            }.ifBlank { "Планов пока нет" }
            views.setTextViewText(R.id.widget_tasks, lines)
            val open = Intent(context, MainActivity::class.java)
            val click = android.app.PendingIntent.getActivity(context, id, open,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
            views.setOnClickPendingIntent(R.id.widget_root, click)
            manager.updateAppWidget(id, views)
        }
    }
}

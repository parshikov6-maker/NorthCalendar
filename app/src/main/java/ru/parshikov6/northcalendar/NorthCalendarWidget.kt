package ru.parshikov6.northcalendar

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONArray
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class CalendarWidgetKind { TODAY, MONTH, WEEK, UPCOMING, LIST }

internal object CalendarWidgetRenderer {
    fun refreshAll(context: Context) {
        updateProvider(context, TodayCalendarWidget::class.java, CalendarWidgetKind.TODAY)
        updateProvider(context, MonthCalendarWidget::class.java, CalendarWidgetKind.MONTH)
        updateProvider(context, WeekCalendarWidget::class.java, CalendarWidgetKind.WEEK)
        updateProvider(context, UpcomingCalendarWidget::class.java, CalendarWidgetKind.UPCOMING)
        updateProvider(context, TaskListCalendarWidget::class.java, CalendarWidgetKind.LIST)
    }

    private fun updateProvider(context: Context, provider: Class<out AppWidgetProvider>, kind: CalendarWidgetKind) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, provider))
        ids.forEach { id -> updateOne(context, manager, id, kind) }
    }

    fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray, kind: CalendarWidgetKind) {
        ids.forEach { updateOne(context, manager, it, kind) }
    }

    private fun updateOne(context: Context, manager: AppWidgetManager, id: Int, kind: CalendarWidgetKind) {
        val views = RemoteViews(context.packageName, R.layout.widget_north_calendar)
        val prefs = context.getSharedPreferences("north_calendar_local", Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString("tasks", "[]")) }.getOrNull() ?: JSONArray()
        val today = LocalDate.now()
        data class Item(val id: Long, val date: LocalDate, val time: String, val title: String, val done: Boolean, val recurrence: String, val projectId: Long?, val parentTaskId: Long?)
        val all = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                if (item.optBoolean("inInbox", false)) continue
                add(Item(item.optLong("id", i.toLong()), date, item.optString("time"), item.optString("title"), item.optBoolean("done"), item.optString("recurrence", "NONE"), item.optLong("projectId", -1L).takeIf { it >= 0L }, item.optLong("parentTaskId", -1L).takeIf { it >= 0L }))
            }
        }
        val upcoming = all.filter { !it.done && !it.date.isBefore(today) }
            .sortedWith(compareBy<Item> { it.date }.thenBy { it.time })
        val title: String
        val subtitle: String
        val lines: String
        when (kind) {
            CalendarWidgetKind.TODAY -> {
                val dayTasks = all.filter { it.date == today && !it.title.isBlank() }
                    .sortedWith(compareBy<Item> { it.time.isBlank() }.thenBy { it.time })
                val overdue = all.filter { !it.done && it.date.isBefore(today) }
                    .sortedWith(compareBy<Item> { it.date }.thenBy { it.time })
                val completed = dayTasks.count { it.done }
                val active = dayTasks.count { !it.done }
                title = "Мой день"
                subtitle = "$active дел · $completed выполнено" + if (overdue.isNotEmpty()) " · ${overdue.size} просрочено" else ""
                lines = ""
                views.setViewVisibility(R.id.widget_tasks, android.view.View.GONE)
                views.setViewVisibility(R.id.widget_task_rows, android.view.View.VISIBLE)
                views.setViewVisibility(R.id.widget_add_task, android.view.View.VISIBLE)
                views.removeAllViews(R.id.widget_task_rows)
                val visible = overdue.take(2).map { it to true } + dayTasks.take(6).map { it to false }
                if (visible.isEmpty()) {
                    val empty = RemoteViews(context.packageName, R.layout.widget_task_row)
                    empty.setTextViewText(R.id.widget_task_row, "На сегодня задач нет. День свободен!")
                    views.addView(R.id.widget_task_rows, empty)
                } else {
                    visible.forEach { (item, isOverdue) ->
                        val row = RemoteViews(context.packageName, R.layout.widget_task_row)
                        val time = item.time.takeIf { it.isNotBlank() }?.let { "$it  " } ?: ""
                        val prefix = if (isOverdue) "! " else if (item.done) "✓ " else "○ "
                        val label = (if (isOverdue) "Просрочено · " else "") + time + item.title
                        row.setTextViewText(R.id.widget_task_row, prefix + label)
                        row.setTextColor(R.id.widget_task_row, if (item.done) android.graphics.Color.rgb(145, 150, 158) else android.graphics.Color.WHITE)
                        if (!item.done) {
                            val action = Intent(context, TaskWidgetActionReceiver::class.java).apply {
                                this.action = "ru.parshikov6.northcalendar.WIDGET_COMPLETE"
                                data = android.net.Uri.parse("northcalendar://widget/task/" + item.id)
                                putExtra("task_id", item.id)
                            }
                            val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                                if (android.os.Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0
                            val pending = android.app.PendingIntent.getBroadcast(context, item.id.hashCode(), action, flags)
                            row.setOnClickPendingIntent(R.id.widget_task_row, pending)
                        }
                        views.addView(R.id.widget_task_rows, row)
                    }
                }
            }
            CalendarWidgetKind.MONTH -> {
                val month = YearMonth.from(today)
                title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru")))
                    .replaceFirstChar { it.titlecase(Locale("ru")) }
                subtitle = "Пн  Вт  Ср  Чт  Пт  Сб  Вс"
                val offset = month.atDay(1).dayOfWeek.value - 1
                val cells = ((offset + month.lengthOfMonth() + 6) / 7) * 7
                val marked = upcoming.filter { YearMonth.from(it.date) == month }.map { it.date.dayOfMonth }.toSet()
                lines = (0 until cells).chunked(7).joinToString("\n") { week ->
                    week.joinToString("  ") { cell ->
                        val day = cell - offset + 1
                        if (day in 1..month.lengthOfMonth()) {
                            val label = if (day in marked) "•$day" else day.toString()
                            label.padStart(3, ' ')
                        } else "   "
                    }
                }
            }
            CalendarWidgetKind.WEEK -> {
                val start = today.with(java.time.DayOfWeek.MONDAY)
                val end = start.plusDays(6)
                title = "Эта неделя"
                subtitle = start.format(DateTimeFormatter.ofPattern("d MMM", Locale("ru"))) +
                    " — " + end.format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
                lines = upcoming.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
                    .take(6).joinToString("\n") { item ->
                        val day = item.date.format(DateTimeFormatter.ofPattern("EEE d", Locale("ru")))
                        "$day · ${item.time}  ${item.title}"
                    }.ifBlank { "На этой неделе задач нет" }
            }
            CalendarWidgetKind.UPCOMING -> {
                title = "Ближайшие события"
                subtitle = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("ru")))
                    .replaceFirstChar { it.titlecase(Locale("ru")) }
                lines = upcoming.take(3).joinToString("\n") { item ->
                    val day = if (item.date == today) "Сегодня" else item.date.format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
                    "$day · ${item.time}  ${item.title}"
                }.ifBlank { "Планов пока нет" }
            }
            CalendarWidgetKind.LIST -> {
                title = "Список дел"
                subtitle = "${upcoming.size} активных задач"
                lines = upcoming.take(8).joinToString("\n") { item ->
                    val day = if (item.date == today) "Сегодня" else item.date.format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
                    "○ $day  ${item.time}  ${item.title}"
                }.ifBlank { "Все дела выполнены" }
            }
        }
        val (background, seasonAccent) = when (today.monthValue) {
            12, 1, 2 -> R.drawable.widget_winter_bg to android.graphics.Color.rgb(183, 203, 215)
            3, 4, 5 -> R.drawable.widget_spring_bg to android.graphics.Color.rgb(168, 190, 145)
            6, 7, 8 -> R.drawable.widget_summer_bg to android.graphics.Color.rgb(224, 182, 108)
            else -> R.drawable.widget_autumn_bg to android.graphics.Color.rgb(194, 138, 97)
        }
        views.setInt(R.id.widget_root, "setBackgroundResource", background)
        views.setTextColor(R.id.widget_count, seasonAccent)
        views.setTextViewText(R.id.widget_date, title)
        views.setTextViewText(R.id.widget_count, subtitle)
        views.setTextViewText(R.id.widget_tasks, lines)
        if (kind != CalendarWidgetKind.TODAY) {
            views.setViewVisibility(R.id.widget_tasks, android.view.View.VISIBLE)
            views.setViewVisibility(R.id.widget_task_rows, android.view.View.GONE)
            views.setViewVisibility(R.id.widget_add_task, android.view.View.GONE)
        }
        val open = Intent(context, MainActivity::class.java)
        val click = android.app.PendingIntent.getActivity(context, id, open,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
        views.setOnClickPendingIntent(R.id.widget_root, click)
        if (kind == CalendarWidgetKind.TODAY) {
            val addIntent = Intent(context, MainActivity::class.java).apply {
                action = "ru.parshikov6.northcalendar.WIDGET_ADD_TASK"
                putExtra("widget_add_task", true)
                data = android.net.Uri.parse("northcalendar://widget/add-task")
            }
            val addClick = android.app.PendingIntent.getActivity(context, 91051, addIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
            views.setOnClickPendingIntent(R.id.widget_add_task, addClick)
        }
        manager.updateAppWidget(id, views)
    }
}

class NorthCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        CalendarWidgetRenderer.onUpdate(context, manager, ids, CalendarWidgetKind.UPCOMING)
    companion object { fun refresh(context: Context) = CalendarWidgetRenderer.refreshAll(context) }
}
class TodayCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        CalendarWidgetRenderer.onUpdate(context, manager, ids, CalendarWidgetKind.TODAY)
}
class MonthCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        CalendarWidgetRenderer.onUpdate(context, manager, ids, CalendarWidgetKind.MONTH)
}
class WeekCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        CalendarWidgetRenderer.onUpdate(context, manager, ids, CalendarWidgetKind.WEEK)
}
class UpcomingCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        CalendarWidgetRenderer.onUpdate(context, manager, ids, CalendarWidgetKind.UPCOMING)
}
class TaskListCalendarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        CalendarWidgetRenderer.onUpdate(context, manager, ids, CalendarWidgetKind.LIST)
}

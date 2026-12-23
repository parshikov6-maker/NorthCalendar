package ru.parshikov6.northcalendar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Handles completion taps from the My Day home-screen widget. */
class TaskWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "ru.parshikov6.northcalendar.WIDGET_COMPLETE") return
        val taskId = intent.getLongExtra("task_id", -1L)
        if (taskId < 0L) return

        val prefs = context.getSharedPreferences("north_calendar_local", Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString("tasks", "[]")) }.getOrNull() ?: JSONArray()
        val objects = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        val target = objects.firstOrNull { it.optLong("id", -1L) == taskId } ?: return
        if (target.optBoolean("done")) return

        val updated = JSONArray()
        objects.forEach { item ->
            if (item.optLong("id", -1L) == taskId) item.put("done", true)
            updated.put(item)
        }

        val recurrence = target.optString("recurrence", "NONE")
        val date = runCatching { LocalDate.parse(target.optString("date")) }.getOrNull()
        if (date != null) {
            fun advance(value: LocalDate): LocalDate? = when (recurrence) {
                "DAILY" -> value.plusDays(1)
                "WEEKLY" -> value.plusWeeks(1)
                "MONTHLY" -> value.plusMonths(1)
                "YEARLY" -> value.plusYears(1)
                else -> null
            }
            var nextDate = advance(date)
            val today = LocalDate.now()
            while (nextDate != null && !nextDate.isAfter(today)) nextDate = advance(nextDate)
            if (nextDate != null) {
                val title = target.optString("title")
                val projectId = target.optLong("projectId", -1L)
                val parentId = target.optLong("parentTaskId", -1L)
                val exists = objects.any {
                    it.optLong("id", -1L) != taskId &&
                        !it.optBoolean("done") &&
                        it.optString("title") == title &&
                        it.optString("date") == nextDate.toString() &&
                        it.optLong("projectId", -1L) == projectId &&
                        it.optLong("parentTaskId", -1L) == parentId
                }
                if (!exists) {
                    val nextId = maxOf(System.currentTimeMillis(),
                        (objects.maxOfOrNull { it.optLong("id", 0L) } ?: 0L) + 1L)
                    val next = JSONObject(target.toString())
                        .put("id", nextId)
                        .put("date", nextDate.toString())
                        .put("done", false)
                    updated.put(next)
                }
            }
        }

        prefs.edit().putString("tasks", updated.toString()).apply()
        val tasks = buildList {
            for (i in 0 until updated.length()) {
                val item = updated.optJSONObject(i) ?: continue
                val taskDate = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                add(CalendarTask(
                    id = item.optLong("id", i.toLong()),
                    title = item.optString("title"),
                    date = taskDate,
                    time = item.optString("time"),
                    done = item.optBoolean("done"),
                    recurrence = item.optString("recurrence", "NONE"),
                    description = item.optString("description", ""),
                    projectId = item.optLong("projectId", -1L).takeIf { it >= 0L },
                    parentTaskId = item.optLong("parentTaskId", -1L).takeIf { it >= 0L },
                    priority = item.optInt("priority", 0),
                    inInbox = item.optBoolean("inInbox", false)
                ))
            }
        }
        TaskReminders.refresh(context, tasks)
    }
}

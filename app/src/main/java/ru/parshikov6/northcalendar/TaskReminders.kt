package ru.parshikov6.northcalendar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

internal object TaskReminders {
    private const val CHANNEL_ID = "north_calendar_tasks"
    private const val ACTION_REMIND = "ru.parshikov6.northcalendar.REMIND_TASK"

    fun refresh(context: Context, tasks: List<CalendarTask>) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        tasks.forEach { task ->
            val old = pendingIntent(context, task.id, task.title, task.recurrence, create = false)
            if (old != null) alarm.cancel(old)
            if (!task.done && task.time.matches(Regex("\\d{2}:\\d{2}"))) {
                nextDateTime(task.date, task.time, task.recurrence)?.let { dateTime ->
                    val millis = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    if (millis > System.currentTimeMillis()) {
                        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis,
                            pendingIntent(context, task.id, task.title, task.recurrence, create = true)!!)
                    }
                }
            }
        }
        NorthCalendarWidget.refresh(context)
    }

    private fun nextDateTime(date: LocalDate, time: String, recurrence: String): LocalDateTime? {
        val localTime = runCatching { LocalTime.parse(time) }.getOrNull() ?: return null
        var next = LocalDateTime.of(date, localTime)
        val now = LocalDateTime.now()
        if (recurrence == "NONE") return next.takeIf { it.isAfter(now) }
        while (!next.isAfter(now)) {
            next = when (recurrence) {
                "DAILY" -> next.plusDays(1)
                "WEEKLY" -> next.plusWeeks(1)
                "MONTHLY" -> next.plusMonths(1)
                "YEARLY" -> next.plusYears(1)
                else -> return null
            }
        }
        return next
    }

    private fun pendingIntent(context: Context, id: Long, title: String, recurrence: String, create: Boolean): PendingIntent? {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra("task_id", id)
            putExtra("task_title", title)
            putExtra("recurrence", recurrence)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, flags or if (create) 0 else PendingIntent.FLAG_NO_CREATE)
    }

    fun showNotification(context: Context, id: Long, title: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Напоминания North Calendar", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("North Calendar")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(id.hashCode(), notification)
    }

    fun rescheduleStored(context: Context) {
        val prefs = context.getSharedPreferences("north_calendar_local", Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString("tasks", "[]")) }.getOrNull() ?: JSONArray()
        val tasks = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                add(CalendarTask(item.optLong("id"), item.optString("title"), date, item.optString("time"),
                    item.optBoolean("done"), item.optString("recurrence", "NONE")))
            }
        }
        refresh(context, tasks)
    }
}

class TaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("task_id", -1L)
        val title = intent.getStringExtra("task_title") ?: return
        val recurrence = intent.getStringExtra("recurrence") ?: "NONE"
        if (id < 0) return
        TaskReminders.showNotification(context, id, title)
        if (recurrence != "NONE") TaskReminders.rescheduleStored(context)
    }
}

class RestoreRemindersReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            TaskReminders.rescheduleStored(context)
        }
    }
}

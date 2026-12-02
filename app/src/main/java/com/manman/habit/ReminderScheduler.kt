package com.manman.habit

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_ID = "manman_gentle_reminder"
    const val ACTION_HABIT_REMINDER = "com.manman.habit.ACTION_HABIT_REMINDER"
    const val EXTRA_REMINDER_KEY = "extra_reminder_key"
    const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
    const val EXTRA_REMINDER_BODY = "extra_reminder_body"
    const val EXTRA_REMINDER_TIME = "extra_reminder_time"

    private const val PREFS_ALARMS = "manman_alarm_keys"
    private const val KEY_ACTIVE_CODES = "active_request_codes"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "慢漫溫柔習慣提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "在您自訂的時間溫柔提醒今日習慣打卡"
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun syncAllReminders(context: Context) {
        ensureNotificationChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarmPrefs = context.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)

        // Cancel all previously registered alarms first
        val oldCodes = alarmPrefs.getStringSet(KEY_ACTIVE_CODES, emptySet()) ?: emptySet()
        for (codeStr in oldCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_HABIT_REMINDER
            }
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        val newCodes = HashSet<String>()
        try {
            val root = JSONObject(HabitStore.getStateJson(context))

            // 1. Daily global optional reminder
            val dailyObj = root.optJSONObject("reminder")
            if (dailyObj != null && dailyObj.optBoolean("enabled", false)) {
                val timeStr = dailyObj.optString("time", "20:30")
                val code = 10001
                if (scheduleSingleDailyAlarm(
                        context,
                        alarmManager,
                        code,
                        "daily",
                        "🌿 慢漫・今日溫柔提醒",
                        "慢一點沒關係，來看看今天想完成哪個小習慣吧！",
                        timeStr
                    )
                ) {
                    newCodes.add(code.toString())
                }
            }

            // 2. Per-habit optional reminders
            val habits = root.optJSONArray("habits") ?: JSONArray()
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                val enabled = h.optBoolean("reminderEnabled", false)
                val timeStr = h.optString("reminderTime", "")
                val habitId = h.optString("id", "")
                val habitName = h.optString("name", "慢漫習慣")
                if (enabled && timeStr.contains(":") && habitId.isNotEmpty()) {
                    val code = 20000 + (habitId.hashCode() and 0x7FFF)
                    if (scheduleSingleDailyAlarm(
                            context,
                            alarmManager,
                            code,
                            habitId,
                            "🌱 慢漫提醒：$habitName",
                            "現在是為自己留一點時間的時刻，標準完成或微完成都很好。",
                            timeStr
                        )
                    ) {
                        newCodes.add(code.toString())
                    }
                }
            }
        } catch (_: Exception) {
        }

        alarmPrefs.edit().putStringSet(KEY_ACTIVE_CODES, newCodes).apply()
    }

    fun scheduleSingleDailyAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        key: String,
        title: String,
        body: String,
        timeStr: String
    ): Boolean {
        val parts = timeStr.split(":")
        if (parts.size != 2) return false
        val hour = parts[0].toIntOrNull() ?: return false
        val minute = parts[1].toIntOrNull() ?: return false
        if (hour !in 0..23 || minute !in 0..59) return false

        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis + 1000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_HABIT_REMINDER
            putExtra(EXTRA_REMINDER_KEY, key)
            putExtra(EXTRA_REMINDER_TITLE, title)
            putExtra(EXTRA_REMINDER_BODY, body)
            putExtra(EXTRA_REMINDER_TIME, timeStr)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.timeInMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.timeInMillis, pi)
            }
            return true
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.timeInMillis, pi)
            return true
        } catch (_: Exception) {
            return false
        }
    }
}

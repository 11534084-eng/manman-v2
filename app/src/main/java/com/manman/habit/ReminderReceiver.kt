package com.manman.habit

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.syncAllReminders(context)
            StepTrackerService.syncServiceState(context)
            return
        }

        if (action == ReminderScheduler.ACTION_HABIT_REMINDER) {
            val key = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_KEY) ?: "daily"
            val title = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_TITLE) ?: "🌿 慢漫習慣提醒"
            val body = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_BODY) ?: "慢一點沒關係，來記錄今天的小習慣吧！"

            ReminderScheduler.ensureNotificationChannel(context)

            val canNotify = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

            if (canNotify) {
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openPi = PendingIntent.getActivity(
                    context,
                    key.hashCode(),
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .build()

                try {
                    NotificationManagerCompat.from(context).notify(key.hashCode(), notification)
                } catch (_: SecurityException) {
                }
            }

            // Reschedule for tomorrow
            ReminderScheduler.syncAllReminders(context)
        }
    }
}

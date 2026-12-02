package com.manman.habit

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.text.NumberFormat
import java.util.Locale

class StepTrackerService : Service(), SensorEventListener {

    companion object {
        const val CHANNEL_ID = "manman_live_steps"
        const val NOTIFICATION_ID = 34021
        const val ACTION_START_OR_UPDATE = "com.manman.habit.ACTION_STEP_SERVICE_UPDATE"
        const val ACTION_STOP = "com.manman.habit.ACTION_STEP_SERVICE_STOP"

        fun hasStepPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "慢漫・通知列即時步數",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "在通知列即時顯示今日累積步數與目標進度條"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun buildStepNotification(context: Context, summary: HabitStore.StepSummary): Notification {
            ensureChannel(context)
            val fmt = NumberFormat.getIntegerInstance(Locale.US)
            val stepsFmt = fmt.format(summary.todaySteps)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openPi)

            if (summary.goal > 0) {
                val goalFmt = fmt.format(summary.goal)
                val pct = ((summary.todaySteps.toDouble() / summary.goal.toDouble()) * 100.0)
                    .toInt()
                    .coerceIn(0, 999)
                builder
                    .setContentTitle("👟 今日步數：$stepsFmt / $goalFmt 步（$pct%）")
                    .setContentText("目標進度持續更新中 · 點擊開啟慢漫")
                    .setProgress(summary.goal, summary.todaySteps.coerceAtMost(summary.goal), false)
            } else {
                builder
                    .setContentTitle("👟 今日步數：$stepsFmt 步")
                    .setContentText("未設定每日目標 · 點擊開啟慢漫查看")
                    .setProgress(0, 0, false)
            }

            return builder.build()
        }

        fun refreshNotificationAndWidgets(context: Context) {
            val summary = HabitStore.getStepSummary(context)
            HabitWidgetProvider.updateAllWidgets(context)
            StepWidgetProvider.updateAllWidgets(context)

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (summary.notificationEnabled && hasStepPermission(context)) {
                val canPost = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                if (canPost) {
                    nm.notify(NOTIFICATION_ID, buildStepNotification(context, summary))
                }
            } else {
                nm.cancel(NOTIFICATION_ID)
            }
        }

        fun syncServiceState(context: Context) {
            val summary = HabitStore.getStepSummary(context)
            if (summary.notificationEnabled && hasStepPermission(context)) {
                val intent = Intent(context, StepTrackerService::class.java).apply {
                    action = ACTION_START_OR_UPDATE
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                } catch (_: Exception) {
                    refreshNotificationAndWidgets(context)
                }
            } else {
                val stopIntent = Intent(context, StepTrackerService::class.java).apply {
                    action = ACTION_STOP
                }
                try {
                    context.stopService(stopIntent)
                } catch (_: Exception) {
                }
                refreshNotificationAndWidgets(context)
            }
        }
    }

    private var sensorManager: SensorManager? = null
    private var sensorRegistered = false

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !hasStepPermission(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val summary = HabitStore.getStepSummary(this)
        if (!summary.notificationEnabled) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            startForeground(NOTIFICATION_ID, buildStepNotification(this, summary))
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }

        registerStepSensorIfNeeded()
        return START_STICKY
    }

    private fun registerStepSensorIfNeeded() {
        if (sensorRegistered || !hasStepPermission(this)) return
        val sm = sensorManager ?: return
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (counter != null) {
            sensorRegistered = sm.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL)
            return
        }
        val detector = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        if (detector != null) {
            sensorRegistered = sm.registerListener(this, detector, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val ev = event ?: return
        when (ev.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val raw = ev.values.firstOrNull()?.toLong() ?: return
                HabitStore.recordCumulativeSensorSteps(this, raw)
                refreshNotificationAndWidgets(this)
            }
            Sensor.TYPE_STEP_DETECTOR -> {
                val count = ev.values.size.coerceAtLeast(1)
                HabitStore.incrementDetectorSteps(this, count)
                refreshNotificationAndWidgets(this)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        if (sensorRegistered) {
            sensorManager?.unregisterListener(this)
            sensorRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

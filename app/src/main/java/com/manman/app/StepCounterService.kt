package com.manman.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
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

class StepCounterService : Service(), SensorEventListener {

    companion object {
        const val CHANNEL_ID = "manman_step_channel"
        const val NOTIF_ID = 2501
        const val ACTION_STEPS_UPDATED = "com.manman.app.ACTION_STEPS_UPDATED"
        const val EXTRA_STEPS = "extra_steps"
        const val ACTION_UPDATE_NOTIFICATION = "com.manman.app.ACTION_UPDATE_NOTIFICATION"
    }

    private var sensorManager: SensorManager? = null
    private var stepCounterSensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (stepCounterSensor != null) {
            sensorManager?.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            stepDetectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            stepDetectorSensor?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val hasActivityPerm = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
                if (hasActivityPerm) {
                    startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        StepWidgetProvider.refreshAll(this)
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val newSteps = when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> StepPrefs.updateFromTotalCounter(this, event.values[0])
            Sensor.TYPE_STEP_DETECTOR -> StepPrefs.addSteps(this, 1)
            else -> return
        }
        updateNotification()
        StepWidgetProvider.refreshAll(this)
        val broadcast = Intent(ACTION_STEPS_UPDATED).apply {
            setPackage(packageName)
            putExtra(EXTRA_STEPS, newSteps)
        }
        sendBroadcast(broadcast)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        sensorManager?.unregisterListener(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "慢漫步數常駐通知",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "於通知列溫柔顯示今日累積步數"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val steps = StepPrefs.getTodaySteps(this)
        val goal = StepPrefs.getStepGoal(this)
        val fmtSteps = NumberFormat.getNumberInstance(Locale.US).format(steps)
        val contentText = if (goal > 0) {
            val pct = ((steps.toFloat() / goal.toFloat()) * 100f).toInt().coerceAtMost(999)
            val fmtGoal = NumberFormat.getNumberInstance(Locale.US).format(goal)
            "目標 $fmtGoal 步 · 已達成 $pct%"
        } else {
            "慢慢走，每一步都算數"
        }

        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_manman)
            .setContentTitle("今日步數：$fmtSteps 步")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification())
    }
}

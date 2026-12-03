package com.manman.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (StepPrefs.isNotifEnabled(context)) {
                val hasActivityPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACTIVITY_RECOGNITION
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                if (hasActivityPerm) {
                    try {
                        val serviceIntent = Intent(context, StepCounterService::class.java)
                        ContextCompat.startForegroundService(context, serviceIntent)
                    } catch (_: Exception) {
                    }
                }
            }
            StepWidgetProvider.refreshAll(context)
            HabitWidgetProvider.refreshAll(context)
        }
    }
}

package com.manman.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (StepPrefs.isNotifEnabled(context)) {
                try {
                    val serviceIntent = Intent(context, StepCounterService::class.java)
                    ContextCompat.startForegroundService(context, serviceIntent)
                } catch (_: Exception) {
                }
            }
            StepWidgetProvider.refreshAll(context)
        }
    }
}

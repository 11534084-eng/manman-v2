package com.manman.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.text.NumberFormat
import java.util.Locale

class StepWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, StepWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val steps = StepPrefs.getTodaySteps(context)
            val goal = StepPrefs.getStepGoal(context)
            val formattedSteps = NumberFormat.getNumberInstance(Locale.US).format(steps)

            val views = RemoteViews(context.packageName, R.layout.widget_steps)
            views.setTextViewText(R.id.widget_steps_value, formattedSteps)

            if (goal > 0) {
                val pct = ((steps.toFloat() / goal.toFloat()) * 100f).toInt().coerceAtMost(999)
                views.setTextViewText(
                    R.id.widget_step_badge,
                    if (pct >= 100) "已達標✨" else "$pct%"
                )
                views.setViewVisibility(R.id.widget_step_progress, View.VISIBLE)
                views.setProgressBar(R.id.widget_step_progress, 100, pct.coerceIn(0, 100), false)
            } else {
                views.setTextViewText(R.id.widget_step_badge, "慢步")
                views.setViewVisibility(R.id.widget_step_progress, View.GONE)
            }

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

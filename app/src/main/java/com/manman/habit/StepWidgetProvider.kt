package com.manman.habit

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import java.text.NumberFormat
import java.util.Locale

class StepWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_STEPS = "com.manman.habit.ACTION_REFRESH_STEPS"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidgetProvider::class.java))
            for (id in ids) {
                updateSingleWidget(context, manager, id)
            }
        }

        fun updateSingleWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_steps_4x1)
            val summary = HabitStore.getStepSummary(context)
            val fmt = NumberFormat.getIntegerInstance(Locale.US)

            views.setTextViewText(R.id.step_widget_count, "${fmt.format(summary.todaySteps)} 步")

            if (summary.goal > 0) {
                val pct = ((summary.todaySteps.toDouble() / summary.goal.toDouble()) * 100.0)
                    .toInt()
                    .coerceIn(0, 999)
                views.setViewVisibility(R.id.step_widget_goal_text, View.VISIBLE)
                views.setTextViewText(
                    R.id.step_widget_goal_text,
                    "/ ${fmt.format(summary.goal)} 步 ($pct%)"
                )
                views.setViewVisibility(R.id.step_widget_progress, View.VISIBLE)
                views.setProgressBar(
                    R.id.step_widget_progress,
                    summary.goal,
                    summary.todaySteps.coerceAtMost(summary.goal),
                    false
                )
            } else {
                views.setViewVisibility(R.id.step_widget_goal_text, View.GONE)
                views.setViewVisibility(R.id.step_widget_progress, View.GONE)
            }

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context,
                50000 + appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.step_widget_root, openPi)

            val refreshIntent = Intent(context, StepWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_STEPS
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                60000 + appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_step_widget_refresh, refreshPi)

            manager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_STEPS) {
            StepTrackerService.syncServiceState(context)
            updateAllWidgets(context)
            HabitWidgetProvider.updateAllWidgets(context)
            val summary = HabitStore.getStepSummary(context)
            val fmt = NumberFormat.getIntegerInstance(Locale.US)
            Toast.makeText(context, "👟 今日已同步：${fmt.format(summary.todaySteps)} 步", Toast.LENGTH_SHORT).show()
        }
    }
}

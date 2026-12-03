package com.manman.app

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class HabitWidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContentView(R.layout.activity_widget_config)

        val habits = HabitPrefs.getHabits(this)
        val listView = findViewById<ListView>(R.id.config_habit_list)
        val cancelBtn = findViewById<TextView>(R.id.config_cancel_btn)

        if (habits.isEmpty()) {
            val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, listOf("目前尚無習慣（可先加入桌面，稍後於 App 新增）"))
            listView.adapter = adapter
            listView.setOnItemClickListener { _, _, _, _ ->
                finishWithSelection(null)
            }
        } else {
            val labels = habits.map { h ->
                val icon = if (h.photoId.isNotEmpty()) "🖼️" else HabitPrefs.themeEmoji(h.themeId)
                "$icon ${h.name}（今日 ${h.todayCount} 次）"
            }
            listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
            listView.setOnItemClickListener { _, _, position, _ ->
                finishWithSelection(habits[position].id)
            }
        }

        cancelBtn.setOnClickListener { finish() }
    }

    private fun finishWithSelection(habitId: String?) {
        if (habitId != null) {
            HabitPrefs.setBoundHabitId(this, appWidgetId, habitId)
        }
        val manager = AppWidgetManager.getInstance(this)
        HabitWidgetProvider.updateWidget(this, manager, appWidgetId)

        val resultIntent = Intent().apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }
}

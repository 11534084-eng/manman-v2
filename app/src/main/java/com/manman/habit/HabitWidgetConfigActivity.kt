package com.manman.habit

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class HabitWidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        setContentView(R.layout.activity_widget_config)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val root = JSONObject(HabitStore.getStateJson(this))
        val habits = root.optJSONArray("habits") ?: JSONArray()

        val ids = mutableListOf<String>()
        val labels = mutableListOf<String>()

        for (i in 0 until habits.length()) {
            val h = habits.getJSONObject(i)
            val id = h.optString("id")
            val name = h.optString("name")
            val pinned = if (h.optBoolean("pinned", false)) "📌 " else ""
            ids.add(id)
            labels.add("$pinned$name")
        }

        val listView = findViewById<ListView>(R.id.list_habits)
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
        listView.setOnItemClickListener { _, _, position, _ ->
            val selectedId = ids[position]
            HabitStore.bindWidgetToHabit(this, appWidgetId, selectedId)
            val manager = AppWidgetManager.getInstance(this)
            HabitWidgetProvider.updateSingleWidget(this, manager, appWidgetId)

            val resultValue = Intent().apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            setResult(Activity.RESULT_OK, resultValue)
            finish()
        }
    }
}

package com.manman.habit

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object HabitStore {
    private const val PREFS_NAME = "manman_v2_prefs"
    private const val KEY_STATE_JSON = "state_json"
    private const val KEY_WIDGET_PREFIX = "widget_habit_"

    fun defaultStateJson(): String {
        val root = JSONObject()
        val habits = JSONArray()

        fun addHabit(id: String, name: String, art: String, pinned: Boolean, memo: String) {
            val h = JSONObject()
            h.put("id", id)
            h.put("name", name)
            h.put("art", art)
            h.put("customImg", "")
            h.put("pinned", pinned)
            h.put("memo", memo)
            habits.put(h)
        }

        addHabit("h_water", "喝一杯溫開水", "water", true, "")
        addHabit("h_read", "睡前靜心閱讀", "reading", true, "")
        addHabit("h_exercise", "伸展散步 15 分鐘", "exercise", false, "")
        addHabit("h_write", "寫三句感恩日記", "writing", false, "")
        addHabit("h_smooth", "晨間順暢深呼吸", "smooth", false, "")

        root.put("habits", habits)
        root.put("logs", JSONArray())
        root.put("quoteIndex", 0)
        return root.toString()
    }

    fun getStateJson(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_STATE_JSON, null) ?: defaultStateJson().also {
            prefs.edit().putString(KEY_STATE_JSON, it).apply()
        }
    }

    fun saveStateJson(context: Context, jsonStr: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, jsonStr).apply()
    }

    fun bindWidgetToHabit(context: Context, appWidgetId: Int, habitId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_WIDGET_PREFIX + appWidgetId, habitId).apply()
    }

    fun getWidgetHabitId(context: Context, appWidgetId: Int): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_WIDGET_PREFIX + appWidgetId, null)
    }

    fun removeWidgetBinding(context: Context, appWidgetId: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_WIDGET_PREFIX + appWidgetId).apply()
    }

    fun recordCheckInFromWidget(context: Context, habitId: String, type: String): Boolean {
        return try {
            val root = JSONObject(getStateJson(context))
            val habits = root.optJSONArray("habits") ?: JSONArray()
            val logs = root.optJSONArray("logs") ?: JSONArray()

            var memo = ""
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                if (h.optString("id") == habitId) {
                    memo = h.optString("memo", "").take(10)
                    break
                }
            }

            val now = Date()
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)

            val entry = JSONObject()
            entry.put("id", "log_" + System.currentTimeMillis())
            entry.put("habitId", habitId)
            entry.put("date", dateStr)
            entry.put("time", timeStr)
            entry.put("type", type)
            entry.put("memo", memo)

            logs.put(entry)
            root.put("logs", logs)
            saveStateJson(context, root.toString())
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getTodayStr(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }
}

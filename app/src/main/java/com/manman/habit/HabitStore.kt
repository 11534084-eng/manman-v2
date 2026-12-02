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

    fun clamp10(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        val sb = StringBuilder()
        var count = 0
        var i = 0
        while (i < text.length && count < 10) {
            val cp = text.codePointAt(i)
            sb.appendCodePoint(cp)
            i += Character.charCount(cp)
            count++
        }
        return sb.toString()
    }

    fun countCodePoints(text: String?): Int {
        if (text.isNullOrEmpty()) return 0
        return text.codePointCount(0, text.length)
    }

    fun defaultStateJson(): String {
        val root = JSONObject()
        val habits = JSONArray()

        fun addHabit(id: String, name: String, art: String, memo: String) {
            val h = JSONObject()
            h.put("id", id)
            h.put("name", name)
            h.put("art", art)
            h.put("customImg", "")
            h.put("memo", memo)
            habits.put(h)
        }

        addHabit("h_water", "喝一杯溫開水", "water", "")
        addHabit("h_read", "睡前靜心閱讀", "reading", "")
        addHabit("h_exercise", "伸展散步 15 分鐘", "exercise", "")
        addHabit("h_write", "寫三句感恩日記", "writing", "")
        addHabit("h_smooth", "晨間順暢深呼吸", "smooth", "")

        root.put("habits", habits)
        root.put("logs", JSONArray())
        root.put("savedImages", JSONArray())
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

    fun getHabitNameAndMemo(context: Context, habitId: String): Pair<String, String> {
        return try {
            val root = JSONObject(getStateJson(context))
            val habits = root.optJSONArray("habits") ?: JSONArray()
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                if (h.optString("id") == habitId) {
                    return Pair(h.optString("name", "慢漫習慣"), clamp10(h.optString("memo", "")))
                }
            }
            Pair("慢漫習慣", "")
        } catch (e: Exception) {
            Pair("慢漫習慣", "")
        }
    }

    fun updateHabitDraftMemo(context: Context, habitId: String, newMemo: String): Boolean {
        return try {
            val root = JSONObject(getStateJson(context))
            val habits = root.optJSONArray("habits") ?: JSONArray()
            val clean = clamp10(newMemo.trim())
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                if (h.optString("id") == habitId) {
                    h.put("memo", clean)
                    saveStateJson(context, root.toString())
                    return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    fun getQuickMemoChips(context: Context, habitId: String): List<String> {
        val result = LinkedHashSet<String>()
        try {
            val root = JSONObject(getStateJson(context))
            val logs = root.optJSONArray("logs") ?: JSONArray()
            // 1. Prioritize recent memos from this specific habit
            for (i in logs.length() - 1 downTo 0) {
                val l = logs.getJSONObject(i)
                if (l.optString("habitId") == habitId) {
                    val m = clamp10(l.optString("memo", "").trim())
                    if (m.isNotEmpty()) result.add(m)
                }
                if (result.size >= 4) break
            }
            // 2. Add recent memos from other habits
            for (i in logs.length() - 1 downTo 0) {
                if (result.size >= 6) break
                val l = logs.getJSONObject(i)
                val m = clamp10(l.optString("memo", "").trim())
                if (m.isNotEmpty()) result.add(m)
            }
        } catch (_: Exception) {}

        // 3. Fill remaining slots with gentle everyday quick-select chips
        val defaults = listOf("剛起床", "精神不錯", "微累慢走", "睡前放鬆", "喝完一杯", "順暢舒心")
        for (d in defaults) {
            if (result.size >= 6) break
            result.add(d)
        }
        return result.take(6)
    }

    fun recordCheckInFromWidget(context: Context, habitId: String, type: String, overrideMemo: String? = null): Boolean {
        return try {
            val root = JSONObject(getStateJson(context))
            val habits = root.optJSONArray("habits") ?: JSONArray()
            val logs = root.optJSONArray("logs") ?: JSONArray()

            var memo = ""
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                if (h.optString("id") == habitId) {
                    if (overrideMemo != null) {
                        memo = clamp10(overrideMemo.trim())
                        h.put("memo", memo)
                    } else {
                        memo = clamp10(h.optString("memo", ""))
                    }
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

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

    data class StepSummary(
        val date: String,
        val todaySteps: Int,
        val goal: Int,
        val notificationEnabled: Boolean
    )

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

    private fun defaultStepsObject(): JSONObject {
        val today = getTodayStr()
        val history = JSONObject()
        history.put(today, 0)
        return JSONObject().apply {
            put("date", today)
            put("todaySteps", 0)
            put("goal", 0) // 0 = no goal set (display total steps only)
            put("notificationEnabled", true)
            put("lastRawSensor", -1L)
            put("dailyHistory", history)
        }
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
            h.put("reminderEnabled", false)
            h.put("reminderTime", "")
            habits.put(h)
        }

        addHabit("h_water", "喝一杯溫開水", "water", "")
        addHabit("h_read", "睡前靜心閱讀", "reading", "")
        addHabit("h_exercise", "伸展散步 15 分鐘", "exercise", "")
        addHabit("h_write", "寫三句感恩日記", "writing", "")
        addHabit("h_smooth", "晨間順暢深呼吸", "smooth", "")

        val reminder = JSONObject()
        reminder.put("enabled", false)
        reminder.put("time", "20:30")

        root.put("habits", habits)
        root.put("logs", JSONArray())
        root.put("savedImages", JSONArray())
        root.put("reminder", reminder)
        root.put("steps", defaultStepsObject())
        root.put("quoteIndex", 0)
        return root.toString()
    }

    private fun ensureStepsNormalized(root: JSONObject) {
        val today = getTodayStr()
        val steps = root.optJSONObject("steps") ?: defaultStepsObject().also { root.put("steps", it) }
        val storedDate = steps.optString("date", today)
        val history = steps.optJSONObject("dailyHistory") ?: JSONObject().also { steps.put("dailyHistory", it) }

        if (storedDate != today) {
            val prevSteps = steps.optInt("todaySteps", 0).coerceAtLeast(0)
            if (storedDate.isNotEmpty()) {
                history.put(storedDate, prevSteps)
            }
            steps.put("date", today)
            steps.put("todaySteps", 0)
            history.put(today, 0)
        } else {
            val cur = steps.optInt("todaySteps", 0).coerceAtLeast(0)
            history.put(today, cur)
        }

        if (!steps.has("goal")) steps.put("goal", 0)
        if (!steps.has("notificationEnabled")) steps.put("notificationEnabled", true)
        if (!steps.has("lastRawSensor")) steps.put("lastRawSensor", -1L)
    }

    fun sanitizeStateJson(jsonStr: String): String {
        return try {
            val root = JSONObject(jsonStr)
            val habits = root.optJSONArray("habits") ?: JSONArray()
            val validIds = HashSet<String>()
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                val id = h.optString("id")
                if (id.isNotEmpty()) validIds.add(id)
            }
            val logs = root.optJSONArray("logs") ?: JSONArray()
            val cleanLogs = JSONArray()
            for (i in 0 until logs.length()) {
                val l = logs.getJSONObject(i)
                if (validIds.contains(l.optString("habitId"))) {
                    cleanLogs.put(l)
                }
            }
            root.put("logs", cleanLogs)
            ensureStepsNormalized(root)
            root.toString()
        } catch (e: Exception) {
            jsonStr
        }
    }

    @Synchronized
    fun getStateJson(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return defaultStateJson().also {
            prefs.edit().putString(KEY_STATE_JSON, it).apply()
        }
        val cleaned = sanitizeStateJson(raw)
        if (cleaned != raw) {
            prefs.edit().putString(KEY_STATE_JSON, cleaned).apply()
        }
        return cleaned
    }

    @Synchronized
    fun saveStateJson(context: Context, jsonStr: String) {
        val cleaned = try {
            val incoming = JSONObject(jsonStr)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existingRaw = prefs.getString(KEY_STATE_JSON, null)
            if (existingRaw != null) {
                val existing = JSONObject(existingRaw)
                val exSteps = existing.optJSONObject("steps")
                val inSteps = incoming.optJSONObject("steps")
                if (exSteps != null && inSteps != null) {
                    // Preserve native sensor's most up-to-date step counter and raw baseline
                    val exDate = exSteps.optString("date", getTodayStr())
                    val inDate = inSteps.optString("date", getTodayStr())
                    if (exDate == inDate) {
                        val maxSteps = maxOf(exSteps.optInt("todaySteps", 0), inSteps.optInt("todaySteps", 0))
                        inSteps.put("todaySteps", maxSteps)
                    }
                    inSteps.put("lastRawSensor", exSteps.optLong("lastRawSensor", -1L))
                }
            }
            sanitizeStateJson(incoming.toString())
        } catch (_: Exception) {
            sanitizeStateJson(jsonStr)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, cleaned).apply()
    }

    @Synchronized
    fun getStepSummary(context: Context): StepSummary {
        return try {
            val root = JSONObject(getStateJson(context))
            val steps = root.optJSONObject("steps") ?: defaultStepsObject()
            StepSummary(
                date = steps.optString("date", getTodayStr()),
                todaySteps = steps.optInt("todaySteps", 0).coerceAtLeast(0),
                goal = steps.optInt("goal", 0).coerceAtLeast(0),
                notificationEnabled = steps.optBoolean("notificationEnabled", true)
            )
        } catch (_: Exception) {
            StepSummary(getTodayStr(), 0, 0, true)
        }
    }

    @Synchronized
    fun recordCumulativeSensorSteps(context: Context, rawCumulativeSteps: Long): StepSummary {
        val root = JSONObject(getStateJson(context))
        ensureStepsNormalized(root)
        val steps = root.getJSONObject("steps")
        val today = getTodayStr()
        val lastRaw = steps.optLong("lastRawSensor", -1L)
        var todaySteps = steps.optInt("todaySteps", 0).coerceAtLeast(0)

        if (lastRaw < 0L) {
            // First hardware sensor reading recorded today
            steps.put("lastRawSensor", rawCumulativeSteps)
        } else if (rawCumulativeSteps >= lastRaw) {
            val delta = (rawCumulativeSteps - lastRaw).toInt().coerceAtLeast(0)
            todaySteps += delta
            steps.put("lastRawSensor", rawCumulativeSteps)
        } else {
            // Device rebooted (counter reset to 0)
            val delta = rawCumulativeSteps.toInt().coerceAtLeast(0)
            todaySteps += delta
            steps.put("lastRawSensor", rawCumulativeSteps)
        }

        steps.put("date", today)
        steps.put("todaySteps", todaySteps)
        val history = steps.optJSONObject("dailyHistory") ?: JSONObject().also { steps.put("dailyHistory", it) }
        history.put(today, todaySteps)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()

        return StepSummary(
            date = today,
            todaySteps = todaySteps,
            goal = steps.optInt("goal", 0).coerceAtLeast(0),
            notificationEnabled = steps.optBoolean("notificationEnabled", true)
        )
    }

    @Synchronized
    fun incrementDetectorSteps(context: Context, delta: Int = 1): StepSummary {
        val root = JSONObject(getStateJson(context))
        ensureStepsNormalized(root)
        val steps = root.getJSONObject("steps")
        val today = getTodayStr()
        val todaySteps = (steps.optInt("todaySteps", 0) + delta).coerceAtLeast(0)
        steps.put("date", today)
        steps.put("todaySteps", todaySteps)
        val history = steps.optJSONObject("dailyHistory") ?: JSONObject().also { steps.put("dailyHistory", it) }
        history.put(today, todaySteps)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()

        return StepSummary(
            date = today,
            todaySteps = todaySteps,
            goal = steps.optInt("goal", 0).coerceAtLeast(0),
            notificationEnabled = steps.optBoolean("notificationEnabled", true)
        )
    }

    @Synchronized
    fun setStepGoal(context: Context, newGoal: Int): StepSummary {
        val root = JSONObject(getStateJson(context))
        ensureStepsNormalized(root)
        val steps = root.getJSONObject("steps")
        val safeGoal = newGoal.coerceAtLeast(0)
        steps.put("goal", safeGoal)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
        return getStepSummary(context)
    }

    @Synchronized
    fun setStepNotificationEnabled(context: Context, enabled: Boolean): StepSummary {
        val root = JSONObject(getStateJson(context))
        ensureStepsNormalized(root)
        val steps = root.getJSONObject("steps")
        steps.put("notificationEnabled", enabled)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
        return getStepSummary(context)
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
            for (i in logs.length() - 1 downTo 0) {
                val l = logs.getJSONObject(i)
                if (l.optString("habitId") == habitId) {
                    val m = clamp10(l.optString("memo", "").trim())
                    if (m.isNotEmpty()) result.add(m)
                }
                if (result.size >= 4) break
            }
            for (i in logs.length() - 1 downTo 0) {
                if (result.size >= 6) break
                val l = logs.getJSONObject(i)
                val m = clamp10(l.optString("memo", "").trim())
                if (m.isNotEmpty()) result.add(m)
            }
        } catch (_: Exception) {}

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
            var found = false
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                if (h.optString("id") == habitId) {
                    found = true
                    if (overrideMemo != null) {
                        memo = clamp10(overrideMemo.trim())
                        h.put("memo", memo)
                    } else {
                        memo = clamp10(h.optString("memo", ""))
                    }
                    break
                }
            }
            if (!found) return false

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

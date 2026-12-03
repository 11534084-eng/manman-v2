package com.manman.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class WidgetHabit(
    val id: String,
    val name: String,
    val themeId: String,
    val photoId: String,
    val todayCount: Int
)

object HabitPrefs {
    private const val PREF_NAME = "manman_habit_widget_prefs"
    private const val KEY_HABITS_JSON = "synced_habits_json"
    private const val KEY_COUNTS_DATE = "counts_date"
    private const val KEY_COUNTS_JSON = "counts_json"
    private const val KEY_PENDING_LOGS = "pending_widget_logs"
    private const val KEY_WIDGET_BIND_PREFIX = "widget_bind_"
    private const val PHOTOS_DIR = "habit_photos"

    const val ACTION_WIDGET_CHECKIN = "com.manman.app.ACTION_WIDGET_CHECKIN"

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun nowTimeHHmm(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun defaultHabitsArray(): JSONArray {
        return JSONArray().apply {
            put(JSONObject().apply {
                put("id", "h_default_1")
                put("name", "喝一杯溫水")
                put("themeId", "dawn")
                put("photoId", "")
            })
            put(JSONObject().apply {
                put("id", "h_default_2")
                put("name", "伸展五分鐘")
                put("themeId", "forest")
                put("photoId", "")
            })
            put(JSONObject().apply {
                put("id", "h_default_3")
                put("name", "睡前深呼吸")
                put("themeId", "night")
                put("photoId", "")
            })
        }
    }

    @Synchronized
    private fun ensureTodayCounts(context: Context) {
        val p = prefs(context)
        val today = todayKey()
        if (p.getString(KEY_COUNTS_DATE, null) != today) {
            p.edit()
                .putString(KEY_COUNTS_DATE, today)
                .putString(KEY_COUNTS_JSON, "{}")
                .apply()
        }
    }

    @Synchronized
    fun syncFromWeb(context: Context, payloadJson: String) {
        try {
            val root = JSONObject(payloadJson)
            val habitsArr = root.optJSONArray("habits") ?: JSONArray()
            val countsObj = root.optJSONObject("todayCounts") ?: JSONObject()
            val dateStr = root.optString("date", todayKey())

            // Preserve any pending widget logs not yet consumed by WebView so counts never jump backward
            val pendingRaw = prefs(context).getString(KEY_PENDING_LOGS, "[]") ?: "[]"
            val pendingArr = try { JSONArray(pendingRaw) } catch (_: Exception) { JSONArray() }
            for (i in 0 until pendingArr.length()) {
                val log = pendingArr.optJSONObject(i) ?: continue
                if (log.optString("date") == dateStr) {
                    val hid = log.optString("habitId")
                    if (hid.isNotEmpty()) {
                        countsObj.put(hid, countsObj.optInt(hid, 0) + 1)
                    }
                }
            }

            prefs(context).edit()
                .putString(KEY_HABITS_JSON, habitsArr.toString())
                .putString(KEY_COUNTS_DATE, dateStr)
                .putString(KEY_COUNTS_JSON, countsObj.toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun getHabits(context: Context): List<WidgetHabit> {
        ensureTodayCounts(context)
        val p = prefs(context)
        val rawHabits = p.getString(KEY_HABITS_JSON, null)
        val arr = try {
            if (rawHabits != null) JSONArray(rawHabits) else defaultHabitsArray()
        } catch (_: Exception) {
            defaultHabitsArray()
        }
        val countsObj = try {
            JSONObject(p.getString(KEY_COUNTS_JSON, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }

        val list = mutableListOf<WidgetHabit>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isEmpty()) continue
            list.add(
                WidgetHabit(
                    id = id,
                    name = obj.optString("name", "慢漫習慣"),
                    themeId = obj.optString("themeId", "dawn"),
                    photoId = obj.optString("photoId", ""),
                    todayCount = countsObj.optInt(id, 0)
                )
            )
        }
        return list
    }

    fun getBoundHabitId(context: Context, appWidgetId: Int): String? {
        return prefs(context).getString(KEY_WIDGET_BIND_PREFIX + appWidgetId, null)
    }

    fun setBoundHabitId(context: Context, appWidgetId: Int, habitId: String) {
        prefs(context).edit().putString(KEY_WIDGET_BIND_PREFIX + appWidgetId, habitId).apply()
    }

    fun removeBoundHabit(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove(KEY_WIDGET_BIND_PREFIX + appWidgetId).apply()
    }

    fun resolveHabitForWidget(context: Context, appWidgetId: Int): WidgetHabit? {
        val habits = getHabits(context)
        if (habits.isEmpty()) return null
        val boundId = getBoundHabitId(context, appWidgetId)
        if (boundId != null) {
            val match = habits.firstOrNull { it.id == boundId }
            if (match != null) return match
        }
        val fallback = habits.first()
        setBoundHabitId(context, appWidgetId, fallback.id)
        return fallback
    }

    fun cycleHabitForWidget(context: Context, appWidgetId: Int): WidgetHabit? {
        val habits = getHabits(context)
        if (habits.isEmpty()) return null
        val currentId = getBoundHabitId(context, appWidgetId)
        val idx = habits.indexOfFirst { it.id == currentId }
        val next = habits[(idx + 1) % habits.size]
        setBoundHabitId(context, appWidgetId, next.id)
        return next
    }

    @Synchronized
    fun recordWidgetCheckIn(
        context: Context,
        habitId: String,
        type: String,
        rawNote: String = ""
    ): WidgetHabit? {
        ensureTodayCounts(context)
        val habits = getHabits(context)
        val habit = habits.firstOrNull { it.id == habitId } ?: habits.firstOrNull() ?: return null
        val today = todayKey()
        val timeStr = nowTimeHHmm()
        val nowMs = System.currentTimeMillis()
        val cleanNote = rawNote.trim().take(10)

        val p = prefs(context)
        val countsObj = try {
            JSONObject(p.getString(KEY_COUNTS_JSON, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        val newCount = countsObj.optInt(habit.id, 0) + 1
        countsObj.put(habit.id, newCount)

        val pendingArr = try {
            JSONArray(p.getString(KEY_PENDING_LOGS, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val logObj = JSONObject().apply {
            put("id", "wlog_${nowMs}_${UUID.randomUUID().toString().take(5)}")
            put("habitId", habit.id)
            put("habitName", habit.name)
            put("date", today)
            put("time", timeStr)
            put("ts", nowMs)
            put("type", if (type == "micro") "micro" else "standard")
            put("note", cleanNote)
        }
        pendingArr.put(logObj)

        p.edit()
            .putString(KEY_COUNTS_DATE, today)
            .putString(KEY_COUNTS_JSON, countsObj.toString())
            .putString(KEY_PENDING_LOGS, pendingArr.toString())
            .apply()

        return habit.copy(todayCount = newCount)
    }

    @Synchronized
    fun consumePendingWidgetLogs(context: Context): String {
        val p = prefs(context)
        val raw = p.getString(KEY_PENDING_LOGS, "[]") ?: "[]"
        if (raw != "[]") {
            p.edit().putString(KEY_PENDING_LOGS, "[]").apply()
        }
        return raw
    }

    fun getPhotoFile(context: Context, photoId: String): File {
        val safeId = photoId.replace(Regex("[^A-Za-z0-9_\-]"), "")
        val dir = File(context.filesDir, PHOTOS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$safeId.jpg")
    }

    fun savePhotoDataUrl(context: Context, photoId: String, dataUrl: String): Boolean {
        if (photoId.isBlank() || dataUrl.isBlank()) return false
        return try {
            val base64Part = dataUrl.substringAfter("base64,", dataUrl)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val file = getPhotoFile(context, photoId)
            file.writeBytes(bytes)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun deletePhoto(context: Context, photoId: String) {
        if (photoId.isBlank()) return
        try {
            val f = getPhotoFile(context, photoId)
            if (f.exists()) f.delete()
        } catch (_: Exception) {
        }
    }

    fun themeEmoji(themeId: String): String = when (themeId) {
        "dawn" -> "🌅"
        "forest" -> "🌲"
        "tea" -> "🍵"
        "ocean" -> "🌊"
        "sun" -> "☀️"
        "night" -> "🌙"
        "sakura" -> "🌸"
        else -> "🌿"
    }

    fun themeDrawableRes(themeId: String): Int = when (themeId) {
        "dawn" -> R.drawable.theme_dawn
        "forest" -> R.drawable.theme_forest
        "tea" -> R.drawable.theme_tea
        "ocean" -> R.drawable.theme_ocean
        "sun" -> R.drawable.theme_sun
        "night" -> R.drawable.theme_night
        "sakura" -> R.drawable.theme_sakura
        else -> R.drawable.theme_dawn
    }
}

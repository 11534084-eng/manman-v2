package com.manman.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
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
    private const val KEY_SAVED_PHOTOS_META = "saved_photos_meta_json"
    private const val PHOTOS_DIR = "habit_photos"
    private const val MAX_SAVED_PHOTOS = 12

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
        val safeId = photoId.replace(Regex("[^A-Za-z0-9_-]"), "")
        val dir = File(context.filesDir, PHOTOS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$safeId.jpg")
    }

    @Synchronized
    private fun registerPhotoMeta(context: Context, photoId: String, createdAt: Long) {
        val p = prefs(context)
        val arr = try {
            JSONArray(p.getString(KEY_SAVED_PHOTOS_META, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val next = JSONArray()
        next.put(JSONObject().apply {
            put("id", photoId)
            put("createdAt", createdAt)
        })
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isEmpty() || id == photoId) continue
            if (next.length() < MAX_SAVED_PHOTOS) {
                next.put(item)
            } else {
                try {
                    val oldFile = getPhotoFile(context, id)
                    if (oldFile.exists()) oldFile.delete()
                } catch (_: Exception) {
                }
            }
        }
        p.edit().putString(KEY_SAVED_PHOTOS_META, next.toString()).apply()
    }

    @Synchronized
    fun savePhotoFromUri(context: Context, uri: Uri): Pair<String, String>? {
        return try {
            // 1. Decode image bounds first to avoid OOM on high-res photos
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            val targetMax = 720
            while (boundsOpts.outWidth / sampleSize > targetMax * 2 ||
                boundsOpts.outHeight / sampleSize > targetMax * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            // 2. Scale cleanly to max 720px width
            val scaled: Bitmap = if (decoded.width > targetMax) {
                val ratio = targetMax.toFloat() / decoded.width.toFloat()
                val newH = (decoded.height * ratio).toInt().coerceAtLeast(1)
                val matrix = Matrix().apply { postScale(ratio, ratio) }
                val bmp = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (bmp !== decoded) decoded.recycle()
                bmp
            } else {
                decoded
            }

            // 3. Compress to JPEG & write permanently to App internal storage
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            scaled.recycle()
            val jpegBytes = baos.toByteArray()

            val now = System.currentTimeMillis()
            val photoId = "ph_${now}_${UUID.randomUUID().toString().take(4)}"
            val outFile = getPhotoFile(context, photoId)
            outFile.writeBytes(jpegBytes)
            registerPhotoMeta(context, photoId, now)

            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            val dataUrl = "data:image/jpeg;base64,$b64"
            Pair(photoId, dataUrl)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun savePhotoDataUrl(context: Context, photoId: String, dataUrl: String): Boolean {
        if (photoId.isBlank() || dataUrl.isBlank()) return false
        return try {
            val base64Part = dataUrl.substringAfter("base64,", dataUrl)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val file = getPhotoFile(context, photoId)
            file.writeBytes(bytes)
            registerPhotoMeta(context, photoId, System.currentTimeMillis())
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun getSavedPhotosJson(context: Context): String {
        val p = prefs(context)
        val arr = try {
            JSONArray(p.getString(KEY_SAVED_PHOTOS_META, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val result = JSONArray()
        val validMeta = JSONArray()
        val seenIds = mutableSetOf<String>()

        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isEmpty() || id in seenIds) continue
            val f = getPhotoFile(context, id)
            if (f.exists() && f.length() > 0) {
                seenIds.add(id)
                validMeta.put(item)
                val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                result.put(JSONObject().apply {
                    put("id", id)
                    put("createdAt", item.optLong("createdAt", f.lastModified()))
                    put("dataUrl", "data:image/jpeg;base64,$b64")
                })
            }
        }

        // Also scan habit_photos directory in case files exist without meta entry
        val dir = File(context.filesDir, PHOTOS_DIR)
        if (dir.exists()) {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
            for (f in files) {
                if (!f.isFile || !f.name.endsWith(".jpg")) continue
                val id = f.name.removeSuffix(".jpg")
                if (id in seenIds || result.length() >= MAX_SAVED_PHOTOS) continue
                seenIds.add(id)
                validMeta.put(JSONObject().apply {
                    put("id", id)
                    put("createdAt", f.lastModified())
                })
                val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                result.put(JSONObject().apply {
                    put("id", id)
                    put("createdAt", f.lastModified())
                    put("dataUrl", "data:image/jpeg;base64,$b64")
                })
            }
        }

        p.edit().putString(KEY_SAVED_PHOTOS_META, validMeta.toString()).apply()
        return result.toString()
    }

    @Synchronized
    fun deletePhoto(context: Context, photoId: String) {
        if (photoId.isBlank()) return
        try {
            val f = getPhotoFile(context, photoId)
            if (f.exists()) f.delete()
            val p = prefs(context)
            val arr = try {
                JSONArray(p.getString(KEY_SAVED_PHOTOS_META, "[]") ?: "[]")
            } catch (_: Exception) {
                JSONArray()
            }
            val next = JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("id") != photoId) {
                    next.put(item)
                }
            }
            p.edit().putString(KEY_SAVED_PHOTOS_META, next.toString()).apply()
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

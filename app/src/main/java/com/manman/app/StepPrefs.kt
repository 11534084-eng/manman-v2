package com.manman.app

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StepPrefs {
    private const val PREF_NAME = "manman_native_prefs"
    private const val KEY_TODAY_DATE = "today_date"
    private const val KEY_TODAY_STEPS = "today_steps"
    private const val KEY_SENSOR_BASELINE = "sensor_baseline"
    private const val KEY_STEP_GOAL = "step_goal"
    private const val KEY_NOTIF_ENABLED = "step_notif_enabled"
    private const val KEY_HISTORY_JSON = "step_history_json"
    private const val KEY_IS_PRO = "is_pro_user"

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun ensureToday(context: Context) {
        val p = prefs(context)
        val today = todayKey()
        val savedDate = p.getString(KEY_TODAY_DATE, null)
        if (savedDate != today) {
            p.edit()
                .putString(KEY_TODAY_DATE, today)
                .putInt(KEY_TODAY_STEPS, 0)
                .putFloat(KEY_SENSOR_BASELINE, -1f)
                .apply()
            saveHistoryEntry(context, today, 0)
        }
    }

    @Synchronized
    fun getTodaySteps(context: Context): Int {
        ensureToday(context)
        return prefs(context).getInt(KEY_TODAY_STEPS, 0)
    }

    @Synchronized
    fun updateFromTotalCounter(context: Context, totalSinceBoot: Float): Int {
        ensureToday(context)
        val p = prefs(context)
        val today = todayKey()
        var baseline = p.getFloat(KEY_SENSOR_BASELINE, -1f)
        val currentStored = p.getInt(KEY_TODAY_STEPS, 0)

        if (baseline < 0f || totalSinceBoot < baseline) {
            baseline = totalSinceBoot - currentStored.toFloat()
            p.edit().putFloat(KEY_SENSOR_BASELINE, baseline).apply()
        }

        val steps = (totalSinceBoot - baseline).toInt().coerceAtLeast(currentStored)
        p.edit().putInt(KEY_TODAY_STEPS, steps).apply()
        saveHistoryEntry(context, today, steps)
        return steps
    }

    @Synchronized
    fun addSteps(context: Context, delta: Int): Int {
        ensureToday(context)
        val p = prefs(context)
        val today = todayKey()
        val updated = (p.getInt(KEY_TODAY_STEPS, 0) + delta).coerceAtLeast(0)
        val baseline = p.getFloat(KEY_SENSOR_BASELINE, -1f)
        val editor = p.edit().putInt(KEY_TODAY_STEPS, updated)
        if (baseline >= 0f) {
            editor.putFloat(KEY_SENSOR_BASELINE, baseline - delta.toFloat())
        }
        editor.apply()
        saveHistoryEntry(context, today, updated)
        return updated
    }

    private fun saveHistoryEntry(context: Context, dateKey: String, steps: Int) {
        val p = prefs(context)
        val raw = p.getString(KEY_HISTORY_JSON, "{}") ?: "{}"
        val obj = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
        obj.put(dateKey, steps)
        p.edit().putString(KEY_HISTORY_JSON, obj.toString()).apply()
    }

    fun getHistoryJson(context: Context): String {
        ensureToday(context)
        return prefs(context).getString(KEY_HISTORY_JSON, "{}") ?: "{}"
    }

    fun getStepGoal(context: Context): Int = prefs(context).getInt(KEY_STEP_GOAL, 0)

    fun setStepGoal(context: Context, goal: Int) {
        prefs(context).edit().putInt(KEY_STEP_GOAL, goal.coerceAtLeast(0)).apply()
    }

    fun isNotifEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_ENABLED, false)

    fun setNotifEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NOTIF_ENABLED, enabled).apply()
    }

    fun isPro(context: Context): Boolean = prefs(context).getBoolean(KEY_IS_PRO, false)

    fun setPro(context: Context, pro: Boolean) {
        prefs(context).edit().putBoolean(KEY_IS_PRO, pro).apply()
    }
}

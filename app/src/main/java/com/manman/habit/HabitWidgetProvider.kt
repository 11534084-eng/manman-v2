package com.manman.habit

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

class HabitWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_CHECKIN_STANDARD = "com.manman.habit.ACTION_CHECKIN_STANDARD"
        const val ACTION_CHECKIN_MICRO = "com.manman.habit.ACTION_CHECKIN_MICRO"
        const val EXTRA_HABIT_ID = "extra_habit_id"
        const val EXTRA_WIDGET_ID = "extra_widget_id"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, HabitWidgetProvider::class.java))
            for (id in ids) {
                updateSingleWidget(context, manager, id)
            }
        }

        fun updateSingleWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_habit_4x2)

            val root = try {
                JSONObject(HabitStore.getStateJson(context))
            } catch (e: Exception) {
                JSONObject(HabitStore.defaultStateJson())
            }
            val habits = root.optJSONArray("habits") ?: JSONArray()
            val logs = root.optJSONArray("logs") ?: JSONArray()

            val boundId = HabitStore.getWidgetHabitId(context, appWidgetId)
            var habit: JSONObject? = null
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                if (boundId != null && h.optString("id") == boundId) {
                    habit = h
                    break
                }
            }
            if (habit == null) {
                for (i in 0 until habits.length()) {
                    val h = habits.getJSONObject(i)
                    if (h.optBoolean("pinned", false)) {
                        habit = h
                        break
                    }
                }
            }
            if (habit == null && habits.length() > 0) {
                habit = habits.getJSONObject(0)
            }

            if (habit != null) {
                val habitId = habit.optString("id")
                val habitName = habit.optString("name", "慢漫習慣")
                val artKey = habit.optString("art", "sprout")
                val customImg = habit.optString("customImg", "")
                val draftMemo = habit.optString("memo", "").take(10)

                views.setTextViewText(R.id.widget_habit_name, habitName)

                var loadedCustom = false
                if (customImg.startsWith("data:image")) {
                    try {
                        val b64 = customImg.substringAfter(",")
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (bmp != null) {
                            views.setImageViewBitmap(R.id.widget_bg_image, bmp)
                            loadedCustom = true
                        }
                    } catch (_: Exception) {
                    }
                }
                if (!loadedCustom) {
                    val resId = when (artKey) {
                        "tree" -> R.drawable.art_tree
                        "water" -> R.drawable.art_water
                        "exercise" -> R.drawable.art_exercise
                        "reading" -> R.drawable.art_reading
                        "writing" -> R.drawable.art_writing
                        "smooth" -> R.drawable.art_smooth
                        else -> R.drawable.art_sprout
                    }
                    views.setImageViewResource(R.id.widget_bg_image, resId)
                }

                val today = HabitStore.getTodayStr()
                var todayCount = 0
                var latestTime = ""
                var latestMemo = ""
                for (i in 0 until logs.length()) {
                    val l = logs.getJSONObject(i)
                    if (l.optString("habitId") == habitId && l.optString("date") == today) {
                        todayCount++
                        latestTime = l.optString("time", "")
                        latestMemo = l.optString("memo", "")
                    }
                }

                val statusText = if (todayCount > 0) {
                    "今日 ${todayCount} 次 · $latestTime"
                } else {
                    "今日尚未打卡"
                }
                views.setTextViewText(R.id.widget_status_badge, statusText)

                val displayMemo = when {
                    latestMemo.isNotEmpty() -> "備註：$latestMemo"
                    draftMemo.isNotEmpty() -> "待記：$draftMemo"
                    else -> ""
                }
                if (displayMemo.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_memo_line, View.VISIBLE)
                    views.setTextViewText(R.id.widget_memo_line, displayMemo)
                } else {
                    views.setViewVisibility(R.id.widget_memo_line, View.GONE)
                }

                val openIntent = Intent(context, MainActivity::class.java)
                val openPi = PendingIntent.getActivity(
                    context,
                    appWidgetId * 10,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, openPi)

                val stdIntent = Intent(context, HabitWidgetProvider::class.java).apply {
                    action = ACTION_CHECKIN_STANDARD
                    putExtra(EXTRA_HABIT_ID, habitId)
                    putExtra(EXTRA_WIDGET_ID, appWidgetId)
                }
                val stdPi = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 1,
                    stdIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.btn_widget_standard, stdPi)

                val microIntent = Intent(context, HabitWidgetProvider::class.java).apply {
                    action = ACTION_CHECKIN_MICRO
                    putExtra(EXTRA_HABIT_ID, habitId)
                    putExtra(EXTRA_WIDGET_ID, appWidgetId)
                }
                val microPi = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 2,
                    microIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.btn_widget_micro, microPi)
            }

            manager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, id)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            HabitStore.removeWidgetBinding(context, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_CHECKIN_STANDARD || action == ACTION_CHECKIN_MICRO) {
            val habitId = intent.getStringExtra(EXTRA_HABIT_ID) ?: return
            val type = if (action == ACTION_CHECKIN_STANDARD) "standard" else "micro"
            if (HabitStore.recordCheckInFromWidget(context, habitId, type)) {
                updateAllWidgets(context)
                val msg = if (type == "standard") "✓ 已記錄標準完成" else "🌱 已記錄微完成"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

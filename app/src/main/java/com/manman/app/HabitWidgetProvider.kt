package com.manman.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.widget.RemoteViews
import android.widget.Toast

class HabitWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (id in appWidgetIds) {
            HabitPrefs.removeBoundHabit(context, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val habitId = intent.getStringExtra(EXTRA_HABIT_ID) ?: ""

        when (action) {
            ACTION_CHECKIN_STD -> {
                val updated = HabitPrefs.recordWidgetCheckIn(context, habitId, "standard")
                if (updated != null) {
                    Toast.makeText(context, "已完成「${updated.name}」✓", Toast.LENGTH_SHORT).show()
                    notifyAppAndRefreshAll(context)
                }
            }
            ACTION_CHECKIN_MICRO -> {
                val updated = HabitPrefs.recordWidgetCheckIn(context, habitId, "micro")
                if (updated != null) {
                    Toast.makeText(context, "微完成「${updated.name}」🌱", Toast.LENGTH_SHORT).show()
                    notifyAppAndRefreshAll(context)
                }
            }
            ACTION_SWITCH_HABIT -> {
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    HabitPrefs.cycleHabitForWidget(context, appWidgetId)
                    updateWidget(context, AppWidgetManager.getInstance(context), appWidgetId)
                }
            }
        }
    }

    companion object {
        const val ACTION_CHECKIN_STD = "com.manman.app.WIDGET_ACTION_CHECKIN_STD"
        const val ACTION_CHECKIN_MICRO = "com.manman.app.WIDGET_ACTION_CHECKIN_MICRO"
        const val ACTION_SWITCH_HABIT = "com.manman.app.WIDGET_ACTION_SWITCH_HABIT"
        const val EXTRA_HABIT_ID = "extra_habit_id"

        fun notifyAppAndRefreshAll(context: Context) {
            refreshAll(context)
            val broadcast = Intent(HabitPrefs.ACTION_WIDGET_CHECKIN).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(broadcast)
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, HabitWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val habit = HabitPrefs.resolveHabitForWidget(context, appWidgetId)
            val views = RemoteViews(context.packageName, R.layout.widget_habit_4x2)

            if (habit == null) {
                views.setTextViewText(R.id.habit_widget_name, "🌿 尚無習慣")
                views.setTextViewText(R.id.habit_widget_count, "點我新增")
                val bmp = buildRoundedBgBitmap(context, "dawn", "")
                if (bmp != null) views.setImageViewBitmap(R.id.habit_widget_bg_image, bmp)
                val openIntent = Intent(context, MainActivity::class.java)
                val openPending = PendingIntent.getActivity(
                    context,
                    appWidgetId * 10 + 1,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.habit_widget_root, openPending)
                views.setOnClickPendingIntent(R.id.habit_widget_btn_std, openPending)
                views.setOnClickPendingIntent(R.id.habit_widget_btn_micro, openPending)
                appWidgetManager.updateAppWidget(appWidgetId, views)
                return
            }

            val prefix = if (habit.photoId.isNotEmpty()) "🖼️" else HabitPrefs.themeEmoji(habit.themeId)
            views.setTextViewText(R.id.habit_widget_name, "$prefix ${habit.name}")
            views.setTextViewText(R.id.habit_widget_count, "今日 ${habit.todayCount} 次")

            val bgBitmap = buildRoundedBgBitmap(context, habit.themeId, habit.photoId)
            if (bgBitmap != null) {
                views.setImageViewBitmap(R.id.habit_widget_bg_image, bgBitmap)
            }

            // Tap root -> open app
            val openIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.habit_widget_root, openPending)

            // Bottom-left: ✓ 完成 (standard)
            val stdIntent = Intent(context, HabitWidgetProvider::class.java).apply {
                action = ACTION_CHECKIN_STD
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_HABIT_ID, habit.id)
            }
            val stdPending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 2,
                stdIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.habit_widget_btn_std, stdPending)

            // Bottom-right: 🌱 微完成 (micro)
            val microIntent = Intent(context, HabitWidgetProvider::class.java).apply {
                action = ACTION_CHECKIN_MICRO
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_HABIT_ID, habit.id)
            }
            val microPending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                microIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.habit_widget_btn_micro, microPending)

            // Top-right: ✎ Quick 10-char memo dialog
            val memoIntent = Intent(context, WidgetMemoActivity::class.java).apply {
                putExtra(EXTRA_HABIT_ID, habit.id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val memoPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 4,
                memoIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.habit_widget_memo_btn, memoPending)

            // Top-right: ⇄ Switch habit
            val switchIntent = Intent(context, HabitWidgetProvider::class.java).apply {
                action = ACTION_SWITCH_HABIT
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val switchPending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 5,
                switchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.habit_widget_switch_btn, switchPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildRoundedBgBitmap(
            context: Context,
            themeId: String,
            photoId: String
        ): Bitmap? {
            return try {
                val src: Bitmap? = if (photoId.isNotEmpty()) {
                    val file = HabitPrefs.getPhotoFile(context, photoId)
                    if (file.exists()) {
                        BitmapFactory.decodeFile(file.absolutePath)
                    } else null
                } else null

                val base = src ?: BitmapFactory.decodeResource(
                    context.resources,
                    HabitPrefs.themeDrawableRes(themeId)
                ) ?: return null

                val targetW = 720
                val targetH = 360
                val radiusPx = 44f

                val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val clipPath = Path().apply {
                    addRoundRect(
                        RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()),
                        radiusPx,
                        radiusPx,
                        Path.Direction.CW
                    )
                }
                canvas.clipPath(clipPath)

                // Center-crop scale
                val scale = maxOf(
                    targetW.toFloat() / base.width.toFloat(),
                    targetH.toFloat() / base.height.toFloat()
                )
                val drawW = base.width * scale
                val drawH = base.height * scale
                val left = (targetW - drawW) / 2f
                val top = (targetH - drawH) / 2f

                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(base, null, RectF(left, top, left + drawW, top + drawH), paint)
                if (base !== out) {
                    base.recycle()
                }
                out
            } catch (_: Exception) {
                null
            }
        }
    }
}

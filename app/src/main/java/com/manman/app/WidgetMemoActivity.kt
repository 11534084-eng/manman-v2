package com.manman.app

import android.os.Bundle
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class WidgetMemoActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_widget_memo)

        val habitId = intent.getStringExtra(HabitWidgetProvider.EXTRA_HABIT_ID) ?: ""
        val habits = HabitPrefs.getHabits(this)
        val habit = habits.firstOrNull { it.id == habitId } ?: habits.firstOrNull()

        if (habit == null) {
            Toast.makeText(this, "請先在慢漫 App 新增習慣喔", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val titleView = findViewById<TextView>(R.id.memo_habit_title)
        val inputView = findViewById<EditText>(R.id.memo_edit_input)
        val stdBtn = findViewById<TextView>(R.id.memo_btn_std)
        val microBtn = findViewById<TextView>(R.id.memo_btn_micro)
        val cancelBtn = findViewById<TextView>(R.id.memo_btn_cancel)

        val icon = if (habit.photoId.isNotEmpty()) "🖼️" else HabitPrefs.themeEmoji(habit.themeId)
        titleView.text = "$icon ${habit.name} · 備註打卡"

        fun submit(type: String) {
            val note = inputView.text.toString().trim().take(10)
            val updated = HabitPrefs.recordWidgetCheckIn(this, habit.id, type, note)
            if (updated != null) {
                val label = if (type == "micro") "微完成「${updated.name}」🌱" else "已完成「${updated.name}」✓"
                Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
                HabitWidgetProvider.notifyAppAndRefreshAll(this)
            }
            finish()
        }

        stdBtn.setOnClickListener { submit("standard") }
        microBtn.setOnClickListener { submit("micro") }
        cancelBtn.setOnClickListener { finish() }
    }
}

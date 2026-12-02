package com.manman.habit

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class WidgetMemoActivity : AppCompatActivity() {

    private var habitId: String = ""
    private lateinit var editMemo: EditText
    private lateinit var txtCounter: TextView
    private lateinit var btnClear: TextView
    private var isNormalizing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_widget_memo)

        habitId = intent.getStringExtra(HabitWidgetProvider.EXTRA_HABIT_ID) ?: ""
        if (habitId.isEmpty()) {
            finish()
            return
        }

        val (habitName, currentMemo) = HabitStore.getHabitNameAndMemo(this, habitId)

        findViewById<TextView>(R.id.memo_dialog_habit_title).text = "✏️ $habitName"
        editMemo = findViewById(R.id.edit_widget_memo)
        txtCounter = findViewById(R.id.txt_memo_counter)
        btnClear = findViewById(R.id.btn_clear_widget_memo)

        // Tap outside card to close cleanly back to home screen
        findViewById<FrameLayout>(R.id.floating_backdrop).setOnClickListener {
            finish()
        }
        findViewById<TextView>(R.id.btn_close_memo_dialog).setOnClickListener {
            finish()
        }

        editMemo.setText(currentMemo)
        editMemo.setSelection(editMemo.text?.length ?: 0)
        updateCounterUi(currentMemo)

        editMemo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isNormalizing) return
                val raw = s?.toString() ?: ""
                val clamped = HabitStore.clamp10(raw)
                if (clamped != raw) {
                    isNormalizing = true
                    editMemo.setText(clamped)
                    editMemo.setSelection(clamped.length)
                    isNormalizing = false
                }
                updateCounterUi(clamped)
            }
        })

        btnClear.setOnClickListener {
            editMemo.setText("")
            updateCounterUi("")
        }

        setupQuickSelectChips()

        // Action 1: Save draft memo only
        findViewById<TextView>(R.id.btn_memo_save_only).setOnClickListener {
            val text = HabitStore.clamp10(editMemo.text?.toString()?.trim())
            HabitStore.updateHabitDraftMemo(this, habitId, text)
            HabitWidgetProvider.updateAllWidgets(this)
            val msg = if (text.isEmpty()) "已清除桌面備註" else "已儲存桌面備註：$text"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            finish()
        }

        // Action 2: Save memo + Standard check-in
        findViewById<TextView>(R.id.btn_memo_checkin_std).setOnClickListener {
            val text = HabitStore.clamp10(editMemo.text?.toString()?.trim())
            if (HabitStore.recordCheckInFromWidget(this, habitId, "standard", text)) {
                HabitWidgetProvider.updateAllWidgets(this)
                val suffix = if (text.isNotEmpty()) "（$text）" else ""
                Toast.makeText(this, "✓ 已完成標準打卡$suffix", Toast.LENGTH_SHORT).show()
            }
            finish()
        }

        // Action 3: Save memo + Micro check-in
        findViewById<TextView>(R.id.btn_memo_checkin_micro).setOnClickListener {
            val text = HabitStore.clamp10(editMemo.text?.toString()?.trim())
            if (HabitStore.recordCheckInFromWidget(this, habitId, "micro", text)) {
                HabitWidgetProvider.updateAllWidgets(this)
                val suffix = if (text.isNotEmpty()) "（$text）" else ""
                Toast.makeText(this, "🌱 已完成微打卡$suffix", Toast.LENGTH_SHORT).show()
            }
            finish()
        }

        // Auto-focus & pop up soft keyboard smoothly
        editMemo.requestFocus()
        editMemo.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(editMemo, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }

    private fun updateCounterUi(text: String) {
        val len = HabitStore.countCodePoints(text)
        txtCounter.text = "$len/10"
        btnClear.visibility = if (len > 0) View.VISIBLE else View.GONE
    }

    private fun setupQuickSelectChips() {
        val chips = HabitStore.getQuickMemoChips(this, habitId)
        val row1 = findViewById<LinearLayout>(R.id.quick_chips_row1)
        val row2 = findViewById<LinearLayout>(R.id.quick_chips_row2)
        row1.removeAllViews()
        row2.removeAllViews()

        val padH = dpToPx(11)
        val padV = dpToPx(6)
        val marginEnd = dpToPx(6)

        chips.forEachIndexed { index, label ->
            val tv = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(0xFF234D34.toInt())
                background = ContextCompat.getDrawable(this@WidgetMemoActivity, R.drawable.floating_chip_bg)
                gravity = Gravity.CENTER
                setPadding(padH, padV, padH, padV)
                isClickable = true
                setOnClickListener {
                    val clamped = HabitStore.clamp10(label)
                    editMemo.setText(clamped)
                    editMemo.setSelection(clamped.length)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, marginEnd, 0)
            }
            if (index < 3) row1.addView(tv, lp) else row2.addView(tv, lp)
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}

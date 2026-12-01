package com.lighttodo.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.lighttodo.app.R
import java.time.LocalDate
import java.time.YearMonth

/**
 * iOS 风格的滚轮选择器（时间 / 日期）。
 *
 * 为什么要自己写：系统的 TimePickerDialog 是表盘式、DatePickerDialog 是日历式，和 iOS 差得远。
 * 这里用 2~3 个 NumberPicker 拼成纯滚轮，弹层里只有「取消 / 标题 / 完成」一行文字按钮，
 * 选中项靠居中位置体现、不画分隔线——和 iOS 的 UIDatePicker 一致。
 * 调用方只关心结果，样式全部收敛在这里。
 */
object IosPicker {

    /** 滚轮里文字的号数（sp），对齐 iOS 滚轮的观感。 */
    private const val ITEM_TEXT_SP = 21f

    /** 时间滚轮：小时 + 分钟，24 小时制。 */
    fun showTime(
        activity: Activity,
        title: CharSequence,
        hour: Int,
        minute: Int,
        onPick: (hour: Int, minute: Int) -> Unit
    ) {
        val hourPicker = wheel(activity, 0, 23) { "%02d".format(it) }
        val minutePicker = wheel(activity, 0, 59) { "%02d".format(it) }
        hourPicker.value = hour.coerceIn(0, 23)
        minutePicker.value = minute.coerceIn(0, 59)
        show(activity, title, listOf(hourPicker to 1f, minutePicker to 1f)) {
            onPick(hourPicker.value, minutePicker.value)
        }
    }

    /** 日期滚轮：年 + 月 + 日，不允许选到 [minDate] 之前。 */
    fun showDate(
        activity: Activity,
        title: CharSequence,
        minDate: LocalDate,
        date: LocalDate,
        onPick: (LocalDate) -> Unit
    ) {
        val startYear = minDate.year
        val endYear = startYear + 10
        // 年这一列文字更长（带「年」字），给它多一点权重
        val yearPicker = wheel(activity, startYear, endYear, 1.25f) { "${it}年" }
        val monthPicker = wheel(activity, 1, 12) { "${it}月" }
        val dayPicker = wheel(activity, 1, 31) { "${it}日" }

        yearPicker.value = date.year.coerceIn(startYear, endYear)
        monthPicker.value = date.monthValue.coerceIn(1, 12)
        dayPicker.value = date.dayOfMonth.coerceIn(1, 31)

        // 日数跟着年月变：2 月只有 28/29 天，小月 30 天
        fun syncDays() {
            val days = YearMonth.of(yearPicker.value, monthPicker.value).lengthOfMonth()
            if (dayPicker.maxValue != days) {
                val keep = dayPicker.value.coerceAtMost(days)
                setRange(dayPicker, 1, days) { "${it}日" }
                dayPicker.value = keep
            }
        }
        // 滚轮还在惯性滑动时改范围会踩到 NumberPicker 的内部下标（见 setRange 注释），
        // 所以在下一帧再改，避开 computeScroll → setValueInternal 的那一段。
        val onChange = NumberPicker.OnValueChangeListener { _, _, _ -> dayPicker.post { syncDays() } }
        yearPicker.setOnValueChangedListener(onChange)
        monthPicker.setOnValueChangedListener(onChange)
        syncDays()
        dayPicker.value = date.dayOfMonth.coerceAtMost(dayPicker.maxValue)

        show(activity, title, listOf(yearPicker to 1.25f, monthPicker to 1f, dayPicker to 1f)) {
            val days = YearMonth.of(yearPicker.value, monthPicker.value).lengthOfMonth()
            // 这里只负责把三列读成日期；「不能早于今天」由调用方判断并给出提示，
            // 悄悄改掉用户选的值反而会让人一头雾水。
            onPick(
                LocalDate.of(
                    yearPicker.value,
                    monthPicker.value,
                    dayPicker.value.coerceAtMost(days)
                )
            )
        }
    }

    // ---------- 内部实现 ----------

    private fun wheel(
        context: Context,
        min: Int,
        max: Int,
        weight: Float = 1f,
        format: (Int) -> String
    ): NumberPicker {
        val picker = NumberPicker(context)
        picker.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        picker.wrapSelectorWheel = true
        setRange(picker, min, max, format)
        hideDividers(picker)
        styleSelectedText(context, picker)
        picker.tag = weight
        return picker
    }

    /** 设置范围并刷新显示文字（displayedValues 的长度必须与取值范围一致）。 */
    private fun setRange(picker: NumberPicker, min: Int, max: Int, format: (Int) -> String) {
        val safeMax = max.coerceAtLeast(min)
        // 必须先把自定义显示文字清空：setMaxValue 内部会拿「旧的」数组按新范围取下标，
        // 长度从 31 缩到 28 时会直接抛 ArrayIndexOutOfBoundsException（length=30; index=30）。
        picker.displayedValues = null
        picker.minValue = min
        picker.maxValue = safeMax
        picker.displayedValues = Array(safeMax - min + 1) { format(min + it) }
        if (picker.value > safeMax || picker.value < min) picker.value = min
    }

    private fun show(
        activity: Activity,
        title: CharSequence,
        entries: List<Pair<NumberPicker, Float>>,
        onDone: () -> Unit
    ) {
        val content = activity.layoutInflater.inflate(R.layout.dialog_ios_picker, null)
        content.findViewById<TextView>(R.id.picker_title).text = title
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        entries.forEach { (picker, weight) ->
            picker.setPadding(0, 0, 0, 0)
            row.addView(
                picker,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight)
            )
        }
        content.findViewById<LinearLayout>(R.id.picker_container).addView(
            row,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val dialog = Dialog(activity)
        dialog.setContentView(content)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        // 和 App 里其它弹层一致：背后压一层暗色，弹层本体缩放淡入
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setDimAmount(0.32f)
        dialog.applyIosAnimation()
        content.findViewById<View>(R.id.picker_cancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.picker_done).setOnClickListener {
            onDone()
            dialog.dismiss()
        }
        dialog.show()
        dialog.window?.setLayout(
            minOf(
                (activity.resources.displayMetrics.widthPixels * 0.86f).toInt(),
                dp(activity, 320f)
            ),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    /** 选中行的文字样式：iOS 滚轮是大号深色字，这里通过反射拿 NumberPicker 内部的 EditText。 */
    private fun styleSelectedText(context: Context, picker: NumberPicker) {
        runCatching {
            val field = NumberPicker::class.java.getDeclaredField("mInputText")
            field.isAccessible = true
            val text = field.get(picker) as TextView
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, ITEM_TEXT_SP)
            text.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            text.typeface = Typeface.DEFAULT
            text.setBackgroundColor(Color.TRANSPARENT)
            text.setPadding(0, 0, 0, 0)
        }
    }

    /** iOS 的滚轮没有上下两条分隔线，把系统画的那两条去掉；反射失败就保留系统样式，不影响功能。 */
    private fun hideDividers(picker: NumberPicker) {
        runCatching {
            val field = NumberPicker::class.java.getDeclaredField("mSelectionDivider")
            field.isAccessible = true
            field.set(picker, null)
        }
        runCatching {
            val field = NumberPicker::class.java.getDeclaredField("mSelectionDividerHeight")
            field.isAccessible = true
            field.set(picker, 0)
        }
    }

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}

package com.lighttodo.app.ui

import android.app.Activity
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.lighttodo.app.R
import java.time.LocalDate
import java.time.YearMonth

/**
 * iOS 风格的滚轮选择器（时间 / 日期）。
 *
 * 为什么自己写：系统的 TimePickerDialog 是表盘、DatePickerDialog 是日历，都不像 iOS；
 * 而 NumberPicker 是平的列表，没有 3D 弯折、边缘淡出和吸附触感。
 * 所以滚轮本体换成自绘的 [WheelView]，这里只负责拼列、拼单位、拼「取消 / 标题 / 完成」。
 *
 * 对齐 UIDatePicker 的几个细节：
 * - 高亮条由布局提供（一条横跨所有列的灰色圆角带），不在每一列各画一条，否则列与列之间会露出接缝。
 * - 时间用汉字单位「时 / 分」贴在数字右侧，和 iOS 的「16 时 04 分」一致。
 * - 滚轮不循环：iOS 滚到头就停住并回弹，不会从 23 跳回 0。
 */
object IosPicker {

    /** 时间滚轮：小时 + 分钟，24 小时制；两列之间插「时」「分」两个不滚动的单位。 */
    fun showTime(
        activity: Activity,
        title: CharSequence,
        hour: Int,
        minute: Int,
        onPick: (hour: Int, minute: Int) -> Unit
    ) {
        // 单位写进每一行的文字里（「14 时」），整行一起倾斜、一起淡出，和 iOS 的滚轮一样；
        // 单独一列不滚动的「时 / 分」是网页控件的样子，不是 iOS。
        val hourUnit = activity.getString(R.string.picker_unit_hour)
        val minuteUnit = activity.getString(R.string.picker_unit_minute)
        val hourWheel = WheelView(activity).apply { setLabels((0..23).map { "$it $hourUnit" }) }
        val minuteWheel = WheelView(activity).apply { setLabels((0..59).map { "$it $minuteUnit" }) }
        hourWheel.setValue(hour.coerceIn(0, 23))
        minuteWheel.setValue(minute.coerceIn(0, 59))

        show(
            activity = activity,
            title = title,
            columns = listOf(hourWheel to 1f, minuteWheel to 1f)
        ) { onPick(hourWheel.value, minuteWheel.value) }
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
        val yearWheel = WheelView(activity).apply { setLabels((startYear..endYear).map { "${it}年" }) }
        val monthWheel = WheelView(activity).apply { setLabels((1..12).map { "${it}月" }) }
        val dayWheel = WheelView(activity).apply { setLabels((1..31).map { "${it}日" }) }

        yearWheel.setValue(date.year.coerceIn(startYear, endYear) - startYear)
        monthWheel.setValue(date.monthValue - 1)
        dayWheel.setValue(date.dayOfMonth - 1)

        fun monthDays(): Int =
            YearMonth.of(startYear + yearWheel.value, monthWheel.value + 1).lengthOfMonth()

        // 日数跟着年月变：2 月只有 28/29 天，小月 30 天。滚轮长度变了就整列换文字，
        // setLabels 会把下标收进新范围，不会出现「3 月 31 日 → 2 月 31 日」这种越界。
        fun syncDays() {
            val days = monthDays()
            if (dayWheel.labels.size != days) dayWheel.setLabels((1..days).map { "${it}日" })
        }
        val onChange: (Int) -> Unit = { syncDays() }
        yearWheel.onValueChanged = onChange
        monthWheel.onValueChanged = onChange
        syncDays()

        // 三列等宽：iOS 的日期滚轮就是三等分，年列并不会更宽（22sp 的「2026年」约 70dp，
        // 单列 100dp 装得下），给年列加权反而让「月 / 日」整体右偏、和高亮带对不齐。
        show(activity, title, listOf(yearWheel to 1f, monthWheel to 1f, dayWheel to 1f)) {
            val days = monthDays()
            // 这里只负责把三列读成日期；「不能早于今天」由调用方判断并提示，
            // 悄悄改掉用户选的值反而会让人一头雾水
            onPick(
                LocalDate.of(
                    startYear + yearWheel.value,
                    monthWheel.value + 1,
                    (dayWheel.value + 1).coerceAtMost(days)
                )
            )
        }
    }

    // ---------- 内部实现 ----------

    private fun show(
        activity: Activity,
        title: CharSequence,
        columns: List<Pair<View, Float>>,
        onDone: () -> Unit
    ) {
        val content = activity.layoutInflater.inflate(R.layout.dialog_ios_picker, null)
        content.findViewById<TextView>(R.id.picker_title).text = title

        val row = content.findViewById<LinearLayout>(R.id.picker_row)
        columns.forEach { (view, weight) ->
            val params = if (weight > 0f) {
                // 滚轮列按权重分宽，文字在列内居中
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight)
            } else {
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            row.addView(view, params)
        }

        // 选择类弹层统一用底部 sheet（spec §5）：从底部弹起、把手可下拉跟手关闭、
        // 遮罩随位移淡出。这里只负责拼内容，弹出/收起/手势都交给 IosSheet。
        val sheet = IosSheet.show(activity, content)
        content.findViewById<View>(R.id.picker_cancel).setOnClickListener {
            sheet.dismissAnimated()
        }
        content.findViewById<View>(R.id.picker_done).setOnClickListener {
            onDone()
            sheet.dismissAnimated()
        }
    }
}

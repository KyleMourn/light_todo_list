package com.lighttodo.app.reminder

import com.lighttodo.app.data.Reminder
import com.lighttodo.app.data.RepeatType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 提醒时刻的纯计算：不依赖 Android，可单测。
 */
object ReminderSchedule {

    /**
     * 下一次「提醒时刻」（用户设置的那个时刻，不含提前量）毫秒时间戳；
     * 已经没有未来时刻时返回 null（只有 DATE 会这样）。
     */
    fun nextTrigger(
        reminder: Reminder,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val minutes = reminder.timeMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val time = LocalTime.of(minutes / 60, minutes % 60)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (reminder.repeat) {
            RepeatType.ONCE -> {
                val todayAt = today.atTime(time).atZone(zone).toInstant().toEpochMilli()
                if (todayAt > now) {
                    todayAt
                } else {
                    today.plusDays(1).atTime(time).atZone(zone).toInstant().toEpochMilli()
                }
            }

            RepeatType.WEEKLY -> {
                val days = if (reminder.weekdays.isEmpty()) ALL_DAYS else reminder.weekdays
                var result: Long? = null
                for (offset in 0..7) {
                    val day = today.plusDays(offset.toLong())
                    if (day.dayOfWeek.value !in days) {
                        continue
                    }
                    val at = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
                    if (at > now) {
                        result = at
                        break
                    }
                }
                result
            }

            RepeatType.DATE -> {
                val day = LocalDate.ofEpochDay(reminder.dateEpochDay.coerceAtLeast(0L))
                val at = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
                if (at > now) at else null
            }
        }
    }

    /**
     * 提醒是否已经作废（卡片上要标红的唯一判据）。
     *
     * 只有「指定某一天」会走到这里：一次性提醒在 nextTrigger 里会自动滚到次日，
     * 每周重复的本来就会再来一次 —— 把这两种标红只会天天红，反而看不出真问题。
     */
    fun isExpired(
        reminder: Reminder,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (reminder.repeat != RepeatType.DATE) {
            return false
        }
        val minutes = reminder.timeMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val day = LocalDate.ofEpochDay(reminder.dateEpochDay.coerceAtLeast(0L))
        val at = day.atTime(LocalTime.of(minutes / 60, minutes % 60))
            .atZone(zone).toInstant().toEpochMilli()
        return at <= now
    }

    /** 闹钟实际响铃时刻 = 提醒时刻 - 提前量（advanceMinutes <= 0 时就是提醒时刻本身）。 */
    fun alarmAt(triggerAt: Long, advanceMinutes: Int): Long =
        if (advanceMinutes <= 0) triggerAt else triggerAt - advanceMinutes * 60_000L

    /** 卡片/列表上展示的提醒文案，例如「提前10分·每周一 08:30」。 */
    fun summary(reminder: Reminder, now: Long = System.currentTimeMillis()): String {
        val zone = ZoneId.systemDefault()
        val minutes = reminder.timeMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val time = LocalTime.of(minutes / 60, minutes % 60)
        val clock = String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
        val body = when (reminder.repeat) {
            RepeatType.ONCE -> {
                val trigger = nextTrigger(reminder, now, zone)
                if (trigger == null) {
                    EXPIRED
                } else {
                    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                    val day = Instant.ofEpochMilli(trigger).atZone(zone).toLocalDate()
                    when (ChronoUnit.DAYS.between(today, day)) {
                        0L -> "今天 " + clock
                        1L -> "明天 " + clock
                        2L -> "后天 " + clock
                        else -> monthDay(day) + " " + clock
                    }
                }
            }

            RepeatType.WEEKLY -> {
                val days = if (reminder.weekdays.isEmpty()) ALL_DAYS else reminder.weekdays
                val sorted = days.sorted()
                when {
                    sorted.size >= 7 -> "每天 " + clock
                    sorted.size == 1 -> "每" + weekName(sorted[0]) + " " + clock
                    else -> sorted.mapIndexed { index, day ->
                        if (index == 0) weekName(day) else weekShort(day)
                    }.joinToString("/") + " " + clock
                }
            }

            RepeatType.DATE -> {
                val day = LocalDate.ofEpochDay(reminder.dateEpochDay.coerceAtLeast(0L))
                val at = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
                if (at <= now) EXPIRED else monthDay(day) + " " + clock
            }
        }
        return if (reminder.advanceMinutes > 0) {
            "提前" + reminder.advanceMinutes + "分·" + body
        } else {
            body
        }
    }

    private fun monthDay(day: LocalDate): String =
        String.format(Locale.US, "%02d-%02d", day.monthValue, day.dayOfMonth)

    private fun weekName(day: Int): String = WEEK_FULL[day.coerceIn(1, 7)]

    private fun weekShort(day: Int): String = WEEK_SHORT[day.coerceIn(1, 7)]

    private const val MINUTES_PER_DAY = 24 * 60
    private const val EXPIRED = "已过期"
    private val ALL_DAYS: Set<Int> = (1..7).toSet()
    private val WEEK_FULL = arrayOf("", "周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val WEEK_SHORT = arrayOf("", "一", "二", "三", "四", "五", "六", "日")
}

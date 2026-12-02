package com.lighttodo.app.reminder

import com.lighttodo.app.data.Reminder

/**
 * 卡片详情页铃铛的四种视觉状态。纯数据判定，不依赖 Android，方便单测。
 *
 * 与提醒投递无关：只影响列表行尾那个 20dp 铃铛的颜色，不影响闹钟/通知。
 */
enum class AlarmTone {
    /** 不显示铃铛：没有提醒，或这条待办已完成。 */
    NONE,

    /** 常规态：蓝色。 */
    ACTIVE,

    /** 即将到点：红色。窗口从「实际响铃时刻」往前 15 分钟开始（提前提醒按提前后的时刻算）。 */
    SOON,

    /** 已经过去：灰色。ONCE / DATE 到点响过会自动 enabled=false，铃铛留着变灰而不是消失。 */
    PAST,
}

object ReminderTone {

    /** 红色窗口：响铃前 15 分钟。 */
    const val SOON_WINDOW_MS = 15 * 60_000L

    fun of(reminder: Reminder?, done: Boolean, now: Long = System.currentTimeMillis()): AlarmTone {
        if (reminder == null || done) {
            return AlarmTone.NONE
        }
        // 已关闭 = 到点响过后被 advanceNext 关掉（手动关提醒是把整条 reminder 清成 null，走不到这里）。
        if (!reminder.enabled) {
            return AlarmTone.PAST
        }
        // nextTriggerAt 是调度真正使用的时刻；旧的/手工写的数据没有它时退化成现算。
        val stored = reminder.nextTriggerAt
        val trigger = if (stored > 0L) {
            stored
        } else {
            ReminderSchedule.nextTrigger(reminder, now) ?: return AlarmTone.PAST
        }
        if (trigger <= now) {
            // 重复提醒响过之后 nextTriggerAt 会前移，所以正常只会是 DATE 过期或漏响的残留。
            return AlarmTone.PAST
        }
        val alarmAt = ReminderSchedule.alarmAt(trigger, reminder.advanceMinutes)
        return if (now >= alarmAt - SOON_WINDOW_MS) AlarmTone.SOON else AlarmTone.ACTIVE
    }
}

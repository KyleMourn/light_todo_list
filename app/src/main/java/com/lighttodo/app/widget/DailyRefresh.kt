package com.lighttodo.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lighttodo.app.reminder.ReminderScheduler
import com.lighttodo.app.util.AppLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 每天零点过 5 分重画所有卡片。
 *
 * 为什么需要：卡片上的「今天 19:50 / 明天 08:00 / 已过期」都是相对「现在」算出来的字符串，
 * 系统只在尺寸变化、数据变化、深浅色切换时才叫醒小组件。App 不开、卡片不重绘，第二天早上
 * 卡片上挂的还是昨天的「今天」。所以这里用一次性闹钟在跨天之后主动 updateAll 一遍，
 * 响完自己排下一次（时间/时区被改也靠重新排来收敛，不依赖 repeating 的漂移）。
 *
 * 不用 WorkManager：为这一件事引依赖要付包体与构建时间（见 v1.2.0 的依赖瘦身），
 * AlarmManager 就够，而且不需要精确闹钟权限。
 */
object DailyRefresh {

    /** 零点过 5 分再刷：既能覆盖跨天，又不会和用户 00:00 整点的其它闹钟挤在一起。 */
    private const val HOUR = 0
    private const val MINUTE = 5

    /**
     * 允许的触发窗口。
     *
     * setWindow 的窗口 >= 10 分钟时无需 SCHEDULE_EXACT_ALARM 权限（Android 12 起），
     * 而跨天文案差十几分钟对用户没影响，所以宁可不申请精确闹钟权限。
     */
    private const val WINDOW_MS = 15 * 60 * 1000L

    private const val TAG = "LightTodoRefresh"

    /** 排下一次零点刷新；重复调用只会覆盖同一个 PendingIntent，不会堆闹钟。 */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val at = nextFireAt(System.currentTimeMillis())
        runCatching {
            manager.setWindow(AlarmManager.RTC, at, WINDOW_MS, pendingIntent(context))
        }.onFailure { AppLog.w(TAG, "零点刷新的闹钟排不上：" + it.message) }
    }

    /** 下一次触发时刻（毫秒）。纯计算，便于日志核对。 */
    fun nextFireAt(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val at = fireAt(today, zone)
        return if (at > now) at else fireAt(today.plusDays(1), zone)
    }

    private fun fireAt(day: LocalDate, zone: ZoneId): Long =
        day.atTime(LocalTime.of(HOUR, MINUTE)).atZone(zone).toInstant().toEpochMilli()

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, DailyRefreshReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/**
 * 闹钟的落点：重画卡片 + 重排提醒 + 排下一天。
 *
 * 重排提醒放这里是因为跨天也意味着「一次性提醒该滚到明天」「指定日期的提醒该作废」，
 * 这两件事和卡片文案是同一个时刻点，分两个闹钟只会让两者短暂不一致。
 */
class DailyRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        Thread {
            runCatching { WidgetUpdater.updateAll(appContext) }
                .onFailure { AppLog.w(TAG, "跨天重画卡片失败", it) }
            runCatching { ReminderScheduler.rescheduleAll(appContext) }
                .onFailure { AppLog.w(TAG, "跨天重排提醒失败", it) }
            DailyRefresh.schedule(appContext)
            pending.finish()
        }.apply {
            name = "daily-refresh"
            isDaemon = true
        }.start()
    }

    private companion object {
        const val TAG = "LightTodoRefresh"
    }
}

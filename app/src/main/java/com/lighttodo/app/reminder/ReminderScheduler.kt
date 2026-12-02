package com.lighttodo.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.lighttodo.app.data.TodoItem
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.util.AppLog
import com.lighttodo.app.widget.DualWidgetReceiver
import com.lighttodo.app.widget.TodoWidgetReceiver
import kotlinx.coroutines.runBlocking

/**
 * 闹钟的唯一调度入口。
 *
 * TodoRepository.commit(...) 落盘后会对每条待办调用 [sync]，
 * 所以增/删/改/勾选/改提醒等所有写路径都会自动维护闹钟，界面层不用自己登记。
 * 这里只碰 AlarmManager / 通知，不会回调 TodoRepository 的写方法，因此不存在递归。
 */
object ReminderScheduler {

    private const val TAG = "LightTodoReminder"

    /** 「保留刚响过的通知」标记存放处（跨进程存活：闹钟在广播里跑）。 */
    private const val PREFS_REMINDER = "reminder_state"

    /**
     * 让某条待办的闹钟与它的当前状态一致：
     * 没有提醒 / 已关闭 / 已完成 → 全部取消；否则登记「提前」与「准点」两条闹钟。
     */
    fun sync(context: Context, listId: Int, item: TodoItem) {
        val reminder = item.reminder
        if (reminder == null || !reminder.enabled || item.done) {
            if (consumeKeepNotification(context, listId, item.id)) {
                // 刚响过的提醒被推进/关闭/勾选：保留已发出的通知（它可能正在「上岛」），只撤闹钟。
                // 否则 Real-time update 会被这条待办自己的 commit 秒撤。
                cancelAlarms(context, listId, item.id)
            } else {
                cancel(context, listId, item.id)
            }
            return
        }
        val now = System.currentTimeMillis()
        val stored = reminder.nextTriggerAt
        val triggerAt = if (stored > now) {
            stored
        } else {
            ReminderSchedule.nextTrigger(reminder, now) ?: 0L
        }
        if (triggerAt <= 0L) {
            cancel(context, listId, item.id)
            return
        }
        // 提醒仍然有效：清掉可能残留的「保留通知」标记，避免下次勾选完成时通知撤不掉。
        consumeKeepNotification(context, listId, item.id)
        // 先清掉旧的两条，避免用户改了提前量之后残留旧闹钟。
        // 只撤闹钟、不动通知：重排下一次提醒时不该顺手抹掉正在「上岛」的实时更新。
        cancelAlarms(context, listId, item.id)
        val advanceMinutes = reminder.advanceMinutes
        if (advanceMinutes > 0) {
            val advanceAt = ReminderSchedule.alarmAt(triggerAt, advanceMinutes)
            // 提前量已经过去（例如刚设置时离提醒只剩 10 分钟）就不再补响
            if (advanceAt > now) {
                setAlarm(context, listId, item.id, ReminderReceiver.STAGE_ADVANCE, advanceAt)
            }
        }
        if (advanceMinutes <= 0 || reminder.advanceAlsoOnTime) {
            setAlarm(context, listId, item.id, ReminderReceiver.STAGE_ON_TIME, triggerAt)
        }
        // 铃铛变红的那一刻（实际响铃前 15 分钟）：只用来刷新卡片与详情页，不发通知。
        // 不登记它的话，界面上「15 分钟内变红」只有打开 App 时才会重算，盯桌面永远不变。
        val soonAt = ReminderSchedule.alarmAt(triggerAt, advanceMinutes) - ReminderTone.SOON_WINDOW_MS
        if (soonAt > now) {
            setAlarm(context, listId, item.id, ReminderReceiver.STAGE_SOON, soonAt)
        }
    }

    /** 取消某条待办的全部闹钟与通知。 */
    fun cancel(context: Context, listId: Int, todoId: Long) {
        cancelAlarms(context, listId, todoId)
        ReminderNotifier.cancel(context, listId, todoId)
    }

    /**
     * 标记「这条待办的通知要留着」：闹钟响、发出实时更新之后调用。
     * 之后由 [sync] 消费一次——第一次遇到它被取消/推进时只撤闹钟、保留通知。
     */
    fun markKeepNotification(context: Context, listId: Int, todoId: Long) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_REMINDER, Context.MODE_PRIVATE)
                .edit().putBoolean(keepKey(listId, todoId), true).apply()
        }
    }

    /** 读取并清除「保留通知」标记；返回 true 表示这次应该只撤闹钟。 */
    private fun consumeKeepNotification(context: Context, listId: Int, todoId: Long): Boolean {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_REMINDER, Context.MODE_PRIVATE)
        val key = keepKey(listId, todoId)
        val kept = prefs.getBoolean(key, false)
        if (kept) {
            prefs.edit().remove(key).apply()
        }
        return kept
    }

    private fun keepKey(listId: Int, todoId: Long): String = "keep_" + listId + "_" + todoId

    /**
     * 清掉某个列表攒下的全部「保留通知」标记（删卡片时调用）。
     *
     * 为什么必须清：这些标记只由 [sync] 消费一次，卡片被删之后该列表再也不会走 sync，
     * 标记就永远留在 reminder_state 里；同一个 appWidgetId 一旦被系统重新分配，
     * 残留标记会让新卡片第一次「勾选完成」时被误判成「刚响过的提醒」而撤不掉通知。
     * 前缀自带分隔下划线（keep_5_ 不会命中 keep_55_），所以按前缀删是精确的。
     */
    fun clearKeepFlags(context: Context, listId: Int) {
        runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_REMINDER, Context.MODE_PRIVATE)
            val prefix = "keep_" + listId + "_"
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
            editor.apply()
        }
    }

    /** 只撤闹钟，保留已经发出去的通知（重排提醒时用）。 */
    private fun cancelAlarms(context: Context, listId: Int, todoId: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (manager != null) {
            for (stage in intArrayOf(
                ReminderReceiver.STAGE_ON_TIME,
                ReminderReceiver.STAGE_ADVANCE,
                ReminderReceiver.STAGE_SNOOZE,
                ReminderReceiver.STAGE_SOON
            )) {
                val pending = pendingIntent(context, listId, todoId, stage, 0L)
                runCatching { manager.cancel(pending) }
                runCatching { pending.cancel() }
            }
        }
    }

    /**
     * 「稍后提醒」：登记一条 [delayMs] 之后响的一次性闹钟。
     *
     * 必须用独立的 [ReminderReceiver.STAGE_SNOOZE]，绝不能再用 STAGE_ON_TIME：
     * 否则到期会被当成「准点」处理，一次性提醒（ONCE）会被顺延到明天。
     * 稍后提醒只重发一次通知，不推进 nextTriggerAt、不套用 ONCE 的顺延逻辑。
     */
    fun snooze(context: Context, listId: Int, todoId: Long, delayMs: Long) {
        setAlarm(
            context,
            listId,
            todoId,
            ReminderReceiver.STAGE_SNOOZE,
            System.currentTimeMillis() + delayMs
        )
    }

    /**
     * 开机 / 改时间 / 改时区 / 覆盖安装之后重算所有卡片的提醒。
     * 列表 id 只能从两个小组件 Provider 的实例枚举（App 没有别的来源）。
     */
    fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = (
            manager.getAppWidgetIds(ComponentName(appContext, TodoWidgetReceiver::class.java)).toList() +
                manager.getAppWidgetIds(ComponentName(appContext, DualWidgetReceiver::class.java)).toList()
            ).distinct()
        val repo = TodoRepository.get(appContext)
        val now = System.currentTimeMillis()
        ids.forEach { listId ->
            repo.snapshot(listId).forEach { item ->
                val reminder = item.reminder
                val next = if (reminder == null || !reminder.enabled || item.done) {
                    null
                } else {
                    ReminderSchedule.nextTrigger(reminder, now)
                }
                if (reminder != null && next != null && next != reminder.nextTriggerAt) {
                    // 落盘会走 commit 的统一钩子，钩子里已经 sync 过这一条
                    runCatching { runBlocking { repo.setReminderNextTrigger(listId, item.id, next) } }
                } else {
                    sync(appContext, listId, item)
                }
            }
        }
    }

    /** 是否允许登记精确闹钟（SDK<31 恒为 true）。 */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true
        }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return manager.canScheduleExactAlarms()
    }

    /** 引导用户去开「闹钟和提醒」权限的 Intent（SDK<31 退到应用详情页）。 */
    fun exactPermissionIntent(context: Context): Intent {
        val uri = Uri.parse("package:" + context.packageName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(uri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(uri)
        }
    }

    /**
     * 闹钟 PendingIntent 的 requestCode：固定 0。
     *
     * 为什么不再按 (listId, todoId, stage) 算一个唯一的号：PendingIntent 的 identity 是
     * requestCode + action + data + component。只要把 Long 的 todoId 压进 Int，就一定存在两条
     * 不同的待办落到同一个号上；号一撞、data 又相同，后登记的那条闹钟就把前一条覆盖掉，
     * 其中一个提醒静默消失。真正的唯一性交给 [pendingIntent] 写进 Intent 的 data URI
     * （lighttodo://reminder/<listId>/<todoId>/<stage>），那是一串可以做到真正唯一的字符串键。
     * 号固定成常量后，「同一条待办同一个阶段」反复 sync 仍拿到同一个 PendingIntent，
     * [cancelAlarms] 取消时也永远取得到它要撤的那一条。
     */
    private const val ALARM_REQUEST_CODE = 0

    private fun setAlarm(context: Context, listId: Int, todoId: Long, stage: Int, at: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = pendingIntent(context, listId, todoId, stage, at)
        runCatching {
            if (canScheduleExact(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                // 没有精确闹钟权限时降级为非精确（依然会响，只是可能晚几分钟）
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }.onFailure { AppLog.w(TAG, "登记闹钟失败 list=" + listId + " todo=" + todoId + " stage=" + stage, it) }
    }

    private fun pendingIntent(
        context: Context,
        listId: Int,
        todoId: Long,
        stage: Int,
        triggerAt: Long
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_REMINDER)
            // data 参与 PendingIntent 的 identity：不同 (list, todo, stage) 各自一条。
            // requestCode 固定成常量之后，唯一性全部由这条 Uri 承担。
            .setData(Uri.parse("lighttodo://reminder/" + listId + "/" + todoId + "/" + stage))
            .putExtra(ReminderReceiver.EXTRA_LIST_ID, listId)
            .putExtra(ReminderReceiver.EXTRA_TODO_ID, todoId)
            .putExtra(ReminderReceiver.EXTRA_STAGE, stage)
            .putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

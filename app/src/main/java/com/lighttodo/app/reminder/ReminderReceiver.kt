package com.lighttodo.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lighttodo.app.data.Reminder
import com.lighttodo.app.data.RepeatType
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.util.AppLog
import com.lighttodo.app.widget.WidgetUpdater
import kotlinx.coroutines.runBlocking

/**
 * 闹钟到点后的落点：发通知，并推进下一次提醒。
 *
 * 广播里不做磁盘/JSON 操作，统一 goAsync() + 工作线程，做完再 finish()。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val listId = intent.getIntExtra(EXTRA_LIST_ID, 0)
        val todoId = intent.getLongExtra(EXTRA_TODO_ID, 0L)
        if (listId <= 0 || todoId <= 0L) {
            return
        }

        val appContext = context.applicationContext
        val pending = goAsync()
        Thread {
            runCatching { handle(appContext, action, listId, todoId, intent) }
                .onFailure {
                    AppLog.w(TAG, "处理提醒失败 action=" + action + " list=" + listId + " todo=" + todoId, it)
                }
            pending.finish()
        }.apply {
            name = "reminder-" + listId + "-" + todoId
            isDaemon = true
        }.start()
    }

    private fun handle(context: Context, action: String, listId: Int, todoId: Long, intent: Intent) {
        val repo = TodoRepository.get(context)
        val item = repo.snapshot(listId).firstOrNull { it.id == todoId }
        val reminder = item?.reminder
        // 条目被删 / 已完成 / 提醒被关掉：取消并返回
        if (item == null || item.done || reminder == null || !reminder.enabled) {
            ReminderScheduler.cancel(context, listId, todoId)
            return
        }
        when (action) {
            ACTION_SNOOZE -> ReminderScheduler.snooze(context, listId, todoId, SNOOZE_MS)

            ACTION_DONE -> {
                // setDone 的 commit 钩子已经会取消闹钟，这里再显式取消一次通知
                runBlocking { repo.setDone(listId, todoId, true) }
                ReminderScheduler.cancel(context, listId, todoId)
            }

            ACTION_REMINDER -> {
                when (intent.getIntExtra(EXTRA_STAGE, STAGE_ON_TIME)) {
                    // 铃铛进入 15 分钟红色窗口的那一刻：只刷新界面，不发通知、不推进
                    STAGE_SOON -> refreshTone(context, listId, todoId)
                    // 稍后提醒到期：只重发通知，不推进 nextTriggerAt、不重排
                    STAGE_SNOOZE -> handleSnooze(context, listId, todoId, item.title, reminder)
                    else -> handleAlarm(context, repo, listId, todoId, item.title, reminder, intent)
                }
            }

            else -> Unit
        }
    }

    private fun handleAlarm(
        context: Context,
        repo: TodoRepository,
        listId: Int,
        todoId: Long,
        title: String,
        reminder: Reminder,
        intent: Intent
    ) {
        val stage = intent.getIntExtra(EXTRA_STAGE, STAGE_ON_TIME)
        val firedAt = intent.getLongExtra(EXTRA_TRIGGER_AT, 0L).takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val isAdvance = stage == STAGE_ADVANCE

        // 标记：这条通知要保留，别被随后「推进下一次提醒」触发的 sync 撤掉
        ReminderScheduler.markKeepNotification(context, listId, todoId)
        ReminderNotifier.notify(
            context,
            listId,
            todoId,
            title,
            isAdvance,
            reminder.advanceMinutes,
            firedAt,
            reminder.delivery
        )

        if (isAdvance && reminder.advanceAlsoOnTime) {
            // 提前响、准点还要响：准点那条闹钟仍在，不能推进 nextTriggerAt（推进会被 sync 撤掉），
            // 只重排一次让闹钟状态与数据保持一致。
            repo.snapshot(listId).firstOrNull { it.id == todoId }
                ?.let { ReminderScheduler.sync(context, listId, it) }
            WidgetUpdater.update(context, listId)
            return
        }
        // 走到这里有两种情况：
        // 1) 准点响完；
        // 2) 提前响且 advanceAlsoOnTime=false —— 准点那条本来就没登记。
        // 情况 2 若像以前那样直接 return，nextTriggerAt 会永远停在已经响过的那一轮，
        // 用户不再操作 App 就再也不会响（循环提醒静默失效）。
        // 基准取 max(本次响铃时刻, 本轮提醒时刻)+1000，保证严格跳到下一轮。
        advanceNext(
            context,
            repo,
            listId,
            todoId,
            reminder,
            maxOf(firedAt, reminder.nextTriggerAt) + 1000L
        )
    }

    /** 提前/准点响过之后：推进 nextTriggerAt 并重排下一次；没有下一次就关掉提醒。 */
    private fun advanceNext(
        context: Context,
        repo: TodoRepository,
        listId: Int,
        todoId: Long,
        reminder: Reminder,
        base: Long
    ) {
        // base 已经是「本次提醒时刻 + 1000ms」，严格从这一轮之后找下一次
        // ONCE 只该响这一次：响完直接把提醒关掉，不再滚到明天（历史 bug：同一条会连响两天）
        val next = if (reminder.repeat == RepeatType.ONCE) {
            null
        } else {
            ReminderSchedule.nextTrigger(reminder, base)
        }
        if (next == null) {
            runBlocking { repo.setReminder(listId, todoId, reminder.copy(enabled = false)) }
        } else {
            runBlocking { repo.setReminderNextTrigger(listId, todoId, next) }
            repo.snapshot(listId).firstOrNull { it.id == todoId }
                ?.let { ReminderScheduler.sync(context, listId, it) }
        }
        // 响过之后铃铛要么变灰（ONCE/DATE 关掉提醒）要么回到蓝色（重复提醒已前移），
        // 桌面卡片不会自己重画，这里推一次。
        WidgetUpdater.update(context, listId)
    }

    /**
     * 稍后提醒到期：只重发一次通知。
     * 不推进 nextTriggerAt、不重排——原本的下一次闹钟（若还没到点）保持不动，
     * 这样 ONCE 的一次性提醒不会被拖到明天，循环提醒的节奏也不会被打乱。
     */
    /** 铃铛进入红色窗口：只把卡片和闹钟刷新一遍，静默无感。 */
    private fun refreshTone(context: Context, listId: Int, todoId: Long) {
        WidgetUpdater.update(context, listId)
        // 重排一次：这次的 STAGE_SOON 已经过期，sync 不会再登记它；其它闹钟顺便对齐最新数据。
        TodoRepository.get(context).snapshot(listId).firstOrNull { it.id == todoId }
            ?.let { ReminderScheduler.sync(context, listId, it) }
    }

    private fun handleSnooze(
        context: Context,
        listId: Int,
        todoId: Long,
        title: String,
        reminder: Reminder
    ) {
        ReminderScheduler.markKeepNotification(context, listId, todoId)
        ReminderNotifier.notify(
            context,
            listId,
            todoId,
            title,
            false,
            reminder.advanceMinutes,
            System.currentTimeMillis(),
            reminder.delivery
        )
    }

    companion object {
        private const val TAG = "LightTodoReminder"

        const val ACTION_REMINDER = "com.lighttodo.app.action.REMINDER"
        const val ACTION_SNOOZE = "com.lighttodo.app.action.REMINDER_SNOOZE"
        const val ACTION_DONE = "com.lighttodo.app.action.REMINDER_DONE"

        const val EXTRA_LIST_ID = "list_id"
        const val EXTRA_TODO_ID = "todo_id"
        const val EXTRA_STAGE = "reminder_stage"
        const val EXTRA_TRIGGER_AT = "reminder_trigger_at"

        /** 0 = 准点，1 = 提前，2 = 稍后提醒到期（只重发通知，不算准点），3 = 铃铛变红。 */
        const val STAGE_ON_TIME = 0
        const val STAGE_ADVANCE = 1
        const val STAGE_SNOOZE = 2

        /**
         * 铃铛从蓝变红的那一刻（实际响铃前 15 分钟）。
         *
         * 到点只刷新卡片与详情页，不发通知、不推进下一次 —— 颜色是「时间到了自己变」的，
         * 光靠打开 App 时重算是看不到它变的。
         */
        const val STAGE_SOON = 3

        /** 「稍后提醒」推迟的时长。 */
        const val SNOOZE_MS = 10 * 60 * 1000L
    }
}

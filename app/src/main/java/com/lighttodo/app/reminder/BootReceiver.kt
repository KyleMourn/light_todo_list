package com.lighttodo.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

import com.lighttodo.app.util.AppLog
import com.lighttodo.app.widget.DailyRefresh

/**
 * 开机、改时间、改时区、覆盖安装之后把所有提醒重算一遍。
 * 广播里不做重活：goAsync() + 工作线程。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Unit

            else -> return
        }
        val appContext = context.applicationContext
        val action = intent.action
        val pending = goAsync()
        Thread {
            runCatching { ReminderScheduler.rescheduleAll(appContext) }
                .onFailure { AppLog.w(TAG, "重排提醒失败 action=" + action, it) }
            // 闹钟在重启/改时间/改时区后可能已经对不上本地零点，这里重排一次
            DailyRefresh.schedule(appContext)
            pending.finish()
        }.apply {
            name = "reminder-reschedule"
            isDaemon = true
        }.start()
    }

    companion object {
        private const val TAG = "LightTodoReminder"
    }
}

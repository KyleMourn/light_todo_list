package com.lighttodo.app.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

import com.lighttodo.app.util.AppLog

/**
 * 用户在系统设置里授予 / 收回「闹钟和提醒」（精确闹钟）权限时，系统会发这条广播。
 *
 * 为什么需要它：没有精确闹钟权限时 [ReminderScheduler.setAlarm] 会降级成
 * setAndAllowWhileIdle，这类闹钟即使在之后拿到权限也不会自动升级，会一直晚几分钟。
 * 收到广播后重排一次，正在等待的提醒就会换上精确闹钟（M3）；权限被收回时同样重排，
 * 统一走降级路径。
 *
 * 广播里不做重活：goAsync() + 工作线程，与 BootReceiver 保持一致。
 */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
            return
        }
        val appContext = context.applicationContext
        val action = intent.action
        val pending = goAsync()
        Thread {
            runCatching { ReminderScheduler.rescheduleAll(appContext) }
                .onFailure { AppLog.w(TAG, "精确闹钟权限变化后重排失败 action=" + action, it) }
            pending.finish()
        }.apply {
            name = "reminder-exact-permission"
            isDaemon = true
        }.start()
    }

    companion object {
        private const val TAG = "LightTodoReminder"
    }
}

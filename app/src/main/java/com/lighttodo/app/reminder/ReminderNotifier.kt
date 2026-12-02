package com.lighttodo.app.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.lighttodo.app.EditTodoActivity
import com.lighttodo.app.R
import com.lighttodo.app.data.DeliveryType
import com.lighttodo.app.util.AppLog

/**
 * 提醒通知。
 *
 * 普通分支走 NotificationCompat；Android 16（API 36）的「实时更新/上岛」
 * 分支走系统 Notification.Builder，任何异常都降级为普通通知。
 */
object ReminderNotifier {

    const val CHANNEL_ID = "todo_reminder"

    /**
     * 静默渠道：只给「两者都有」时上岛的那条用。
     * API 26+ 之后声音/振动挂在渠道上（Notification.Builder 没有 setSilent），
     * 要做到「两次展示、只响一次」必须换一个不出声的渠道；重要性仍是 HIGH，
     * 因为 IMPORTANCE_MIN 的渠道会让通知失去上岛资格。
     */
    private const val CHANNEL_ID_SILENT = "todo_reminder_silent"

    private const val TAG = "LightTodoReminder"
    private const val TITLE = "轻待办 · 提醒"
    private const val ACTION_SNOOZE_TEXT = "稍后 10 分钟"
    private const val ACTION_DONE_TEXT = "完成"
    private const val PROMOTED_TIMEOUT_MS = 3_600_000L

    /**
     * 通知在 NotificationManager 里的键是「tag + id」，区分不同待办与不同动作的是 tag。
     *
     * 为什么不再把 (listId, todoId) 压成一个 Int 当通知 id：闹钟还能靠 Intent 的 data URI
     * 兜住唯一性，通知只有 id 这一层——两条待办算出同一个号，就是后发的把先发的整条顶掉，
     * 提醒静默消失。tag 是字符串，直接拼 listId + todoId、不做任何压缩，天然不会撞；
     * [cancel] 用同一个 tag 就必然撤回自己发的那一条。
     * tag 里不带 stage：同一待办的提前/准点两条提醒本来就该相互覆盖、不堆叠。
     */
    private const val NOTIFICATION_ID = 1

    /** 通知里点击入口（正文/稍后/完成）的 requestCode：固定 0，唯一性交给各自的 data URI。 */
    private const val PENDING_REQUEST_CODE = 0

    private fun tagOf(listId: Int, todoId: Long): String = "lt_reminder_" + listId + "_" + todoId

    /**
     * 实时活动那条单独用一个 tag：和通知栏那条同 tag 的话，后发的会把先发的整条顶掉，
     * 「两者都有」就退化成只剩一条。
     */
    private fun islandTagOf(listId: Int, todoId: Long): String = tagOf(listId, todoId) + "_island"

    /**
     * 提升实时活动的开关（本机 CPH2747 / ColorOS 16 / sdk_full=36.0 实测结论）：
     * 只有 extras 里的 android.requestPromotedOngoing=true 会让系统给这条通知加上
     * FLAG_PROMOTED_ONGOING，并在 systemui 里生成我们包的 LiveAlert（胶囊/流体云）；
     * 改下发 android.colorized=true 时，该标记和 LiveAlert 条目会一起消失，胶囊不出现。
     * 能不能上岛与 Builder#setRequestPromotedOngoing 这个方法是否存在无关，所以这里只用 extras、
     * 从不调用 setter（36.0 上直接调用还会抛 NoSuchMethodError）。
     */
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    /** 渠道：高优先级，名称「待办提醒」。 */
    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "待办提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "待办到点提醒"
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
        // 静默副本：除声音/振动外与主渠道完全一致
        val silentChannel = NotificationChannel(
            CHANNEL_ID_SILENT,
            "待办提醒（静默）",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "实时活动用的静默提醒"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(silentChannel)
    }

    /**
     * 发提醒通知。同一条待办固定用同一个 tag（[tagOf]），
     * 所以提前/准点两条通知会相互覆盖、不会堆叠，[cancel] 也能按同一个 tag 精确撤回。
     */
    fun notify(
        context: Context,
        listId: Int,
        todoId: Long,
        title: String,
        isAdvance: Boolean,
        advanceMinutes: Int,
        at: Long,
        delivery: DeliveryType = DeliveryType.BOTH
    ) {
        runCatching {
            ensureChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val tag = tagOf(listId, todoId)
            val islandTag = islandTagOf(listId, todoId)
            val contentIntent = contentIntent(context, listId, todoId)
            val snoozeIntent = actionIntent(
                context, listId, todoId, ReminderReceiver.ACTION_SNOOZE, "snooze"
            )
            val doneIntent = actionIntent(
                context, listId, todoId, ReminderReceiver.ACTION_DONE, "done"
            )

            val canPromote = Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()
            // 该发哪几条：ISLAND 只上岛，NOTIFICATION 只进通知栏，BOTH 两条都发。
            val wantsIsland = delivery == DeliveryType.ISLAND || delivery == DeliveryType.BOTH
            val wantsShade = delivery == DeliveryType.NOTIFICATION || delivery == DeliveryType.BOTH
            AppLog.i(
                TAG,
                "notify tag=" + tag + " delivery=" + delivery + " sdk=" + Build.VERSION.SDK_INT +
                    " canPromote=" + canPromote
            )

            // 先发实时活动那条；BOTH 时它静默，声音/振动只由通知栏那条出，避免同一次提醒响两遍
            var islandPosted = false
            if (wantsIsland && canPromote) {
                val promoted = runCatching {
                    buildPromoted(
                        context, title, isAdvance, advanceMinutes, at,
                        contentIntent, snoozeIntent, doneIntent,
                        silent = delivery == DeliveryType.BOTH
                    )
                }.onFailure { AppLog.w(TAG, "buildPromoted 失败", it) }.getOrNull()
                islandPosted = promoted != null && runCatching {
                    manager.notify(islandTag, NOTIFICATION_ID, promoted)
                }
                    .onFailure { AppLog.w(TAG, "promoted notify 失败", it) }
                    .isSuccess
                if (islandPosted) {
                    logPromotion(manager, islandTag)
                }
            }
            // 「只上岛」但系统没放行实时活动（或发送失败）时不能一声不响：退化成普通通知
            val postShade = wantsShade || (wantsIsland && !islandPosted)
            if (!postShade) {
                return
            }
            manager.notify(
                tag,
                NOTIFICATION_ID,
                buildCompat(
                    context, title, isAdvance, advanceMinutes, at,
                    contentIntent, snoozeIntent, doneIntent
                )
            )
            logPromotion(manager, tag)
        }.onFailure { AppLog.w(TAG, "发通知失败 list=" + listId + " todo=" + todoId, it) }
    }

    fun cancel(context: Context, listId: Int, todoId: Long) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        // 与 [notify] 用同一组 tag：通知栏一条、实时活动一条，两条都要撤，
        // 否则「提醒关掉了，胶囊还挂在状态栏上」。
        runCatching { manager.cancel(tagOf(listId, todoId), NOTIFICATION_ID) }
        runCatching { manager.cancel(islandTagOf(listId, todoId), NOTIFICATION_ID) }
    }

    private fun buildCompat(
        context: Context,
        title: String,
        isAdvance: Boolean,
        advanceMinutes: Int,
        at: Long,
        contentIntent: PendingIntent,
        snoozeIntent: PendingIntent,
        doneIntent: PendingIntent
    ): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(TITLE)
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setContentIntent(contentIntent)
            .setWhen(at)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, ACTION_SNOOZE_TEXT, snoozeIntent)
            .addAction(0, ACTION_DONE_TEXT, doneIntent)
        if (isAdvance) {
            builder.setSubText("提前 " + advanceMinutes + " 分钟提醒")
        }
        return builder.build()
    }

    /**
     * Android 16 实时更新（上岛）：必须只设 contentTitle、不能用 customContentView、
     * 渠道不能是 IMPORTANCE_MIN；这里额外要求 ongoing + 超时自动收起。
     * 需要 compileSdk 36（Notification.Builder#setRequestPromotedOngoing /
     * NotificationManager#canPostPromotedNotifications 都是 API 36 才有的）。
     */
    private fun buildPromoted(
        context: Context,
        title: String,
        isAdvance: Boolean,
        advanceMinutes: Int,
        at: Long,
        contentIntent: PendingIntent,
        snoozeIntent: PendingIntent,
        doneIntent: PendingIntent,
        silent: Boolean
    ): Notification {
        val icon = Icon.createWithResource(context, R.drawable.ic_launcher)
        // 静默那条走静默渠道：声音/振动在渠道上，单条通知改不了
        val builder = Notification.Builder(context, if (silent) CHANNEL_ID_SILENT else CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(TITLE)
            .setContentText(title)
            .setStyle(Notification.BigTextStyle().bigText(title))
            .setContentIntent(contentIntent)
            .setWhen(at)
            .setShowWhen(true)
            .setOngoing(true)
            // 状态栏实时活动（胶囊/流体云）里显示的短文本；不设的话系统可能没有可展示的一句话
            .setShortCriticalText(shortCriticalText(title))
            .setTimeoutAfter(PROMOTED_TIMEOUT_MS)
            .addAction(Notification.Action.Builder(icon, ACTION_SNOOZE_TEXT, snoozeIntent).build())
            .addAction(Notification.Action.Builder(icon, ACTION_DONE_TEXT, doneIntent).build())
        if (isAdvance) {
            builder.setSubText("提前 " + advanceMinutes + " 分钟提醒")
        }
        val notification = builder.build()
        // 为什么只下发这一个 extras（本机 CPH2747 / 36.0 实测）：requestPromotedOngoing=true 时
        // NotificationRecord 的 flags 带上 PROMOTED_ONGOING，systemui 里出现我们包的 LiveAlertModel
        //（liveDuration、ENTRY_STATUS_BAR / ENTRY_NOTIFICATION），状态栏胶囊稳定可见；
        // 换成 colorized=true 后 flags 只剩 ONGOING_EVENT，LiveAlertModel 与胶囊一起消失。
        if (Build.VERSION.SDK_INT >= 36) {
            notification.extras.putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
        }
        return notification
    }

    /**
     * 状态栏胶囊只显示「图标 + 一行约 7 个字」，直接把长标题塞进去会被系统前后截断成不可读的残片。
     * 这里按字符裁到 7 个（CJK 一个字算一个），超长补省略号；系统自带的前后缀不在此处预留。
     */
    private fun shortCriticalText(title: String): String {
        val maxChars = 7
        val text = title.trim()
        return if (text.length <= maxChars) text else text.substring(0, maxChars) + "…"
    }

    /**
     * 真机核对用：系统是否真的把这条通知当成「实时更新」（上岛）。
     *
     * 本方法跑在 ReminderReceiver 的广播工作线程上，该线程的生命周期挂在 goAsync() 的
     * finish() 上（上限约 10s）。所以这里只做一次非阻塞查询，绝不 Thread.sleep：
     * 系统是异步 post 的，查不到就只记一条日志，不能把 finish() 往后拖。
     */
    private fun logPromotion(manager: NotificationManager, tag: String) {
        if (Build.VERSION.SDK_INT < 36) {
            return
        }
        runCatching {
            // 按 tag 找回刚发的那条：tag 才是区分待办的键，NotificationRecord 的 id 只是常量
            val posted = manager.activeNotifications.firstOrNull { it.tag == tag }?.notification
            if (posted == null) {
                AppLog.i(TAG, "通知 tag=" + tag + " 未出现在 activeNotifications（不阻塞等待）")
                return
            }
            val promoted = posted.flags and Notification.FLAG_PROMOTED_ONGOING != 0
            AppLog.i(
                TAG,
                "通知 tag=" + tag + " hasPromotableCharacteristics=" + posted.hasPromotableCharacteristics() +
                    " promoted=" + promoted + " flags=0x" + Integer.toHexString(posted.flags)
            )
        }
    }

    private fun contentIntent(context: Context, listId: Int, todoId: Long): PendingIntent {
        val intent = Intent(context, EditTodoActivity::class.java)
            // data 参与 PendingIntent 的 identity。requestCode 固定成常量后，不同待办的
            //「点通知进编辑页」全靠这条 Uri 区分；否则 FLAG_UPDATE_CURRENT 会让后一条
            // 把前一条的 extras 覆盖掉，点任何通知都进同一条待办。
            .setData(Uri.parse("lighttodo://todo/" + listId + "/" + todoId))
            .putExtra(EditTodoActivity.EXTRA_LIST_ID, listId)
            .putExtra(EditTodoActivity.EXTRA_TODO_ID, todoId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context,
            PENDING_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * 通知动作（稍后/完成）的 PendingIntent。
     *
     * requestCode 固定，唯一性来自 data（lighttodo://reminder/<listId>/<todoId>/<slot>）：
     * 不同待办、以及同一条待办的稍后与完成，action 与 data 都不同，不会互相顶掉。
     */
    private fun actionIntent(
        context: Context,
        listId: Int,
        todoId: Long,
        action: String,
        slot: String
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("lighttodo://reminder/" + listId + "/" + todoId + "/" + slot))
            .putExtra(ReminderReceiver.EXTRA_LIST_ID, listId)
            .putExtra(ReminderReceiver.EXTRA_TODO_ID, todoId)
        return PendingIntent.getBroadcast(
            context,
            PENDING_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

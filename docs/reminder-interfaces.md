# 提醒功能 · 冻结接口（v1）

> 本文件由 lead 维护，是三个并行工作流的唯一契约。改名 = 破坏其他两个工作流。

## 技术栈与硬约束
- 仓库 `D:\code\DSH\小组件软件开发`，Android App「轻待办」。
- Kotlin 1.9.24 / AGP 8.5.2 / minSdk 26 / compileSdk•targetSdk 本轮升到 36。
- 原生 View + RemoteViews（**不引入 Glance**）；SharedPreferences + 手写 JSON；**不新增第三方依赖**。
- 源码改动一律用 ops 文件工具（ops_read_files / ops_edit_file / tools.write），**禁止 shell 文本替换**（中文会按 GBK 读坏）。
- 队友**不要**运行 gradle / 不要装 SDK / 不要 adb —— 构建与真机由 lead 负责。
- 注释中文，风格与现有代码一致。

## 数据层

### app/src/main/java/com/lighttodo/app/data/Reminder.kt
```kotlin
enum class RepeatType { ONCE, WEEKLY, DATE }

data class Reminder(
    val timeMinutes: Int = 480,             // 一天内分钟数 0..1439
    val repeat: RepeatType = RepeatType.ONCE,
    val weekdays: Set<Int> = emptySet(),    // 1=周一 .. 7=周日（java.time.DayOfWeek.value）
    val dateEpochDay: Long = 0L,            // repeat=DATE 时用 LocalDate.toEpochDay()
    val advanceMinutes: Int = 0,            // 0 = 不提前
    val advanceAlsoOnTime: Boolean = false, // true=提前响且准点也响；false=只提前响一次
    val enabled: Boolean = true,
    val nextTriggerAt: Long = 0L            // 下次「提醒时刻」（不含提前量）毫秒；0=未计算
) {
    fun encode(): org.json.JSONObject
    companion object { fun decode(o: org.json.JSONObject?): Reminder? }
}
```
JSON 键名固定：timeMinutes / repeat / weekdays / dateEpochDay / advanceMinutes / advanceAlsoOnTime / enabled / nextTriggerAt。

### TodoItem
追加一个参数（放末尾）：`val reminder: Reminder? = null`。其余字段与默认值不变。

### TodoRepository 新增方法（不得改既有签名）
```kotlin
suspend fun setReminder(listId: Int, id: Long, reminder: Reminder?)
suspend fun setReminderNextTrigger(listId: Int, id: Long, nextTriggerAt: Long)
```
- encode/decode 增加 `reminder` 键；旧数据缺该键 → null（天然兼容）。
- `setReminder` **不要**改 updatedAt（避免打乱排序）。
- **统一调度钩子**：在私有 `commit(listId, list)` 落盘之后，对 list 里每一条调用
  `ReminderScheduler.sync(appContext, listId, item)`（没有提醒的条目由 sync 内部自行 cancel）。
  这样所有写路径（增/删/改/勾选）都会自动维护闹钟，无需改 TodoWidgetReceiver。

## 调度层 app/src/main/java/com/lighttodo/app/reminder/

### ReminderSchedule.kt（纯计算，无 Android 依赖，可单测）
```kotlin
object ReminderSchedule {
    fun nextTrigger(reminder: Reminder, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long?
    fun alarmAt(triggerAt: Long, advanceMinutes: Int): Long
    fun summary(reminder: Reminder, now: Long = System.currentTimeMillis()): String
}
```
- nextTrigger：ONCE = 今天/明天该时刻；WEEKLY = 下一个命中 weekdays 的那天该时刻（weekdays 为空按每天）；DATE = dateEpochDay 那天该时刻，已过则 null。
- alarmAt = triggerAt - advanceMinutes*60000（advanceMinutes<=0 时等于 triggerAt）。
- summary 格式：提前量>0 时前缀 `提前{N}分·`；ONCE：今天/明天/后天 HH:mm，更远 MM-DD HH:mm；WEEKLY：全选 7 天→`每天 HH:mm`，单天→`每周一 08:30`，多天→`周一/三/五 08:30`；DATE：MM-DD HH:mm。

### ReminderScheduler.kt
```kotlin
object ReminderScheduler {
    fun sync(context: Context, listId: Int, item: TodoItem)
    fun cancel(context: Context, listId: Int, todoId: Long)
    fun rescheduleAll(context: Context)
    fun canScheduleExact(context: Context): Boolean
    fun exactPermissionIntent(context: Context): android.content.Intent
    fun requestCode(listId: Int, todoId: Long, advance: Boolean): Int
}
```
- `requestCode = ((listId.coerceAtLeast(0) * 200_000) + ((todoId % 100_000).toInt() * 2) + if (advance) 1 else 0) and 0x7FFFFFFF`。
- 用 `AlarmManager.setExactAndAllowWhileIdle`；无精确权限时降级 `setAndAllowWhileIdle`（UI 负责引导用户开权限）。
- item 为空 / reminder 为空 / enabled=false / done=true → cancel 全部。
- 需要「提前」与「准点」两条闹钟：提前只在 advanceMinutes>0 时登记；advanceAlsoOnTime=false 时准点这条不登记。
- PendingIntent target = ReminderReceiver，action=ACTION_REMINDER，extras 见下；FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE。
- rescheduleAll：遍历 TodoWidgetReceiver + DualWidgetReceiver 的 appWidgetId（用 AppWidgetManager.getAppWidgetIds + ComponentName），对每条 reminder 重算 nextTriggerAt 并 sync。

### ReminderReceiver.kt（BroadcastReceiver）
常量：`ACTION_REMINDER="com.lighttodo.app.action.REMINDER"`、`ACTION_SNOOZE="com.lighttodo.app.action.REMINDER_SNOOZE"`、`ACTION_DONE="com.lighttodo.app.action.REMINDER_DONE"`
extras：`EXTRA_LIST_ID="list_id"`、`EXTRA_TODO_ID="todo_id"`、`EXTRA_STAGE="reminder_stage"`（0=准点，1=提前，2=稍后提醒到期）、`EXTRA_TRIGGER_AT="reminder_trigger_at"`
行为（onReceive + goAsync + 工作线程）：
1. 读该条 TodoItem；不存在 / done / 无提醒 / 未启用 → cancel 并返回。
2. 提前那次：发通知（isAdvance=true）；若 advanceAlsoOnTime=false 则不登记准点，但**同样要推进 nextTriggerAt**——否则这条提醒响过一次后再没有任何人重排它，循环提醒会静默失效。
3. 准点那次（以及「提前且 advanceAlsoOnTime=false」那次）：发通知；然后用 `ReminderSchedule.nextTrigger`（起点用 `max(本次响铃时刻, 本轮提醒时刻) + 1000`，保证严格跳到下一轮）算下一次 → 有则 `setReminderNextTrigger` + sync；无则把提醒置为 enabled=false 并落盘。
4. ACTION_SNOOZE → 用 `ReminderScheduler.snooze` 登记 10 分钟后的一次性闹钟，stage=2（STAGE_SNOOZE）。到期只重发一次通知，**不推进 nextTriggerAt、不重排**——否则一次性提醒（ONCE）会被顺延到明天。
5. ACTION_DONE → 该条置 done=true（走 TodoRepository）并 cancel。

### ReminderNotifier.kt
```kotlin
object ReminderNotifier {
    const val CHANNEL_ID = "todo_reminder"
    fun ensureChannel(context: Context)
    fun notify(context: Context, listId: Int, todoId: Long, title: String, isAdvance: Boolean, advanceMinutes: Int, at: Long)
    fun cancel(context: Context, listId: Int, todoId: Long)
}
```
- 渠道 IMPORTANCE_HIGH，名称「待办提醒」。
- 通知 id = `requestCode(listId, todoId, advance=false)`。
- contentTitle「轻待办 · 提醒」；contentText = 待办内容；提前时 setSubText("提前 N 分钟提醒")。
- contentIntent → EditTodoActivity（EXTRA_LIST_ID / EXTRA_TODO_ID）。
- 动作：「稍后 10 分钟」→ ACTION_SNOOZE；「完成」→ ACTION_DONE（都用 PendingIntent.getBroadcast）。
- **上岛（Android 16 Live Updates）**：`Build.VERSION.SDK_INT >= 36` 时用 `Notification.Builder` +
  `Notification.BigTextStyle` + `setOngoing(true)` + `setTimeoutAfter(3600_000L)`；
  发出的通知不得有 customContentView、渠道不能是 IMPORTANCE_MIN、必须设 contentTitle。
- **提升判据（CPH2747 / ColorOS 16 / `ro.build.version.sdk_full=36.0`，2026-11-30 两次对照实验实测）**：
  `Build.VERSION.SDK_INT >= 36` 时唯一要做的是给通知 extras 塞 `android.requestPromotedOngoing=true`。
  实测这样系统会加上 `flags=ONGOING_EVENT|PROMOTED_ONGOING`，并把通知收进 SystemUI 的 `LiveAlertModel`
  （`entranceType: ENTRY_STATUS_BAR` / `ENTRY_NOTIFICATION`、`sourceType: SOURCE_NOTIFICATION`、`liveDuration: true`、
  `capsuleTimeOut: 300000`），状态栏才会出现胶囊。
  - **绝不**下发 `android.colorized=true`：同一台机器上它会让 `PROMOTED_ONGOING` 标记整条消失
    （flags 退回只剩 `ONGOING_EVENT`，`LiveAlertModel` 里查无此条，胶囊彻底不出现）。
    网上「36.0 GA 只认 colorized」的说法对 ColorOS 16 不成立。
  - **不要拿方法存在性判模型**：本机 framework.jar 里就有 `setRequestPromotedOngoing`，反射探测返回 true，
    但它与提升模型无关；下发 extras 就够，也不需要直接调用该方法（36.0 真机上直接调会 `NoSuchMethodError`）。
  - `NotificationManager#canPostPromotedNotifications` 自 API 36 就有，但用户在系统里关掉实时活动时它也返回 false，
    **不能**拿它判定模型。
- **胶囊只显示一行短文本**：`setShortCriticalText(shortCriticalText(title))` 先把标题裁到 7 字再补「…」，
  裁剪结果可在 `dumpsys notification` 里看到：`android.shortCriticalText=String (这是一条非常长…)`。
  这样做是为了可读性——直接把整条标题交给系统时，它会渲染成横向滚动跑马灯，单帧截图只看得到某一段（像乱码）。
  注意：**短文本不是可见性的开关**，真正决定胶囊出不出现的是上面的 `requestPromotedOngoing`。
  实测（都下发 `requestPromotedOngoing`）：长标题时 3 帧都在、短文本时 9 分钟 25 帧 + 7 分钟 18 帧全都在。
- 状态栏中央的胶囊槽位里，本应用的胶囊与充电功率胶囊**可以并存**：`dumpsys battery unplug` / `reset` 前后各采样，
  拔电时充电胶囊消失、我们的胶囊原位不动，恢复充电后两者同时显示 —— 不是「先到先得」的独占槽位。
- 降级：SDK<36、或 `NotificationManager.canPostPromotedNotifications()` 为 false、或抛异常 → 普通 BigTextStyle 通知 + setAutoCancel(true)。
- 全部用 `androidx.core.app.NotificationCompat` 做兼容，仅上岛分支走 `Notification.Builder`。

### BootReceiver.kt
接收 BOOT_COMPLETED / TIME_SET / TIMEZONE_CHANGED / MY_PACKAGE_REPLACED → `ReminderScheduler.rescheduleAll`。

## AndroidManifest（由 data-core 统一改）
权限：POST_NOTIFICATIONS、SCHEDULE_EXACT_ALARM、USE_EXACT_ALARM、RECEIVE_BOOT_COMPLETED。
receiver：`.reminder.ReminderReceiver`（exported=false）、`.reminder.BootReceiver`（exported=false + 上述 intent-filter）、`.reminder.ExactAlarmPermissionReceiver`（exported=false + `android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`，用户事后授予/收回精确闹钟权限时重排，把降级的非精确闹钟升级成精确闹钟）。
activity：`<activity android:name=".ReminderSettingsActivity" android:exported="false" />`（界面由 ui-detail 实现，这里只登记）。

## 界面层（ui-detail）
- 新建 `ReminderSettingsActivity`（extras：`EXTRA_LIST_ID="list_id"`、`EXTRA_TODO_ID="todo_id"`，与 CardDetailActivity 保持一致）。
- CardDetailActivity 行内实际是 3 槽：[0]=circle（44dp 点击区包 20dp 视觉圆环）、[1]=body、[2]=alarm（20dp 只读指示，不接收点击）；完成/删除/置顶走右滑、左滑、长按菜单。`buildRowView()`（CardDetailActivity.kt:521-565）与 `RowHolder`（:508-513）的索引必须同步。
- EditTodoActivity 顶部加提醒入口。
- 所有改动即时生效：`repo.setReminder` → `ReminderScheduler.sync` → `WidgetUpdater.updateAll/refreshNow`。

## 卡片层（widget-card）
- `widget_row.xml` 加 `TextView id=alarm`（wrap_content），`TodoWidgetService.getViewAt` 里按 `ReminderSchedule.summary` 填文本、字号 `config.fontSizeSp - 2`、颜色 `config.doneTextColor`，无提醒时 GONE。

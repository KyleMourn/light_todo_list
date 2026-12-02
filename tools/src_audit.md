# 轻待办（com.lighttodo.app）提醒 / 闹钟链路源码审计

> **纯只读审计**：未连接设备、未执行 adb、未修改任何源码。
> 行号全部以**当前工作区源码**为准（分支 `main`；`reminder/*.kt` 与 `data/Reminder.kt` 相对 HEAD 无本地改动，行号可直接定位）。
> 审计对象：`app/src/main/java/com/lighttodo/app/reminder/`、`data/`、`widget/`、`ReminderSettingsActivity.kt`、`LightTodoApp.kt`、`MainActivity.kt`、`app/src/main/AndroidManifest.xml`。
> 真机前提（lead 提供，本审计直接采信并用于对齐因果链）：SCHEDULE_EXACT_ALARM 未授权（appop=default）→ `canScheduleExactAlarms()=false` → 走 `setAndAllowWhileIdle`；实测窗口动态（1h / 32m / 6m34s / 58s）；`origWhen` 与 DB `reminderNextTriggerAt` 一致；**ONCE 到点后被顺延到次日**（12-02 00:55 → 12-03 00:55）。

---

## 0. 结论摘要（TL;DR）

| # | 问题 | 结论 | 关键行 |
| --- | --- | --- | --- |
| 1 | 登记/取消分支与入口 | `sync` 是唯一登记入口（含 3 个 stage），`cancel`/`cancelAlarms` 是取消；`rescheduleAll` **共 4 个入口，全部来自系统事件**，App 启动与小组件刷新**都不会**重排 | ReminderScheduler.kt:37 / :79 / :130 / :166 |
| 2 | ONCE 到点顺延次日 | **确实会**：`advanceNext` 用 `max(响铃时刻, 本轮 nextTriggerAt)+1000ms` 作基准重算，`nextTrigger` 的 ONCE 分支超过今天时刻就无条件 `plusDays(1)`；`enabled` **不被改动** | ReminderReceiver.kt:110-117 / :130 / ReminderSchedule.kt:32-36 |
| 3 | 最小修复 | 单点改 `ReminderReceiver.kt:130`：ONCE 不再求下一次；副作用是「ONCE 响完提醒开关自动关闭」 | 见第 4 节 |
| 4 | WEEKLY 语义 | DB 存**逗号分隔数字串**（非 JSON）；空集=每天；扫 0..7 天找第一个未来选中日；非法值被过滤后可能**退化成每天** | TodoEntity.kt:30 / :98 / ReminderSchedule.kt:39-54 |
| 5 | DATE 语义 | 过点返回 `null`（**不像 ONCE 那样顺延**）；响完一轮会把 `enabled` 置 false；未响过的过期 DATE 会留下「enabled=true + 过期 nextTriggerAt」的残留 | ReminderSchedule.kt:56-60 / ReminderReceiver.kt:131-132 |
| 6 | snooze | 点按钮与到点**分两条链**；10 分钟来自 `ReminderReceiver.SNOOZE_MS = 10 * 60 * 1000L`（唯一来源）；登记独立 `STAGE_SNOOZE` 闹钟；**不写库、不改 nextTriggerAt、不推进、不再次顺延** | ReminderReceiver.kt:50 / :59-61 / :145-161 / :182；ReminderScheduler.kt:152-159 |
| 7 | DONE | 通知「完成」= `setDone(true)` + `cancel`；与 App 内勾选**共用同一个 commit→sync 调度钩子**（但入口函数不同：`setDone` vs `toggle`）；「done=1 且闹钟仍在册」在源码里不可能长期成立，真机现象需按「外部改库」或「钩子异常被 `runCatching` 吞掉且 release 无日志」解释 | ReminderReceiver.kt:52-56；TodoRepository.kt:82-96 / :223-231 |
| 8 | 撤销提醒 | 关开关 → `setReminder(null)` → commit 钩子 → `cancel`（撤闹钟 **+ 撤通知**）；唯一例外是「刚响过」的 keep 标记存在时**保留通知一次** | ReminderSettingsActivity.kt:441-452；ReminderScheduler.kt:39-47 |
| 9 | 风险点 | 见第 5 节（11 条，逐条标「源码可判定 / 需真机验证」） | — |

---

## 1. 概览：数据模型与角色分工

| 角色 | 文件 | 职责 |
| --- | --- | --- |
| 调度器 | `reminder/ReminderScheduler.kt`（261 行） | 把一条待办的提醒翻译成 0~3 条 AlarmManager 闹钟；撤闹钟；重排 |
| 纯计算 | `reminder/ReminderSchedule.kt`（149 行） | `nextTrigger` / `isExpired` / `alarmAt` / `summary`，无副作用 |
| 接收器 | `reminder/ReminderReceiver.kt`（184 行） | 闹钟到点、通知「稍后」「完成」的唯一广播落点 |
| 通知 | `reminder/ReminderNotifier.kt`（287 行） | 发/撤通知，tag=`lt_reminder_<listId>_<todoId>`，id=1 |
| 数据 | `data/Reminder.kt`（117 行）/ `data/TodoEntity.kt` / `data/TodoRepository.kt`（362 行） | 提醒定义、Room 映射、**统一调度钩子** |
| 系统事件 | `reminder/BootReceiver.kt` / `reminder/ExactAlarmPermissionReceiver.kt` / `widget/DailyRefresh.kt` | 触发 `rescheduleAll` |
| 界面 | `ReminderSettingsActivity.kt`（553 行） | 改动即时落库 + 即时 sync |

**核心不变式**：一条待办在 AlarmManager 里最多 3 条闹钟，全部广播到 `ReminderReceiver`，action 固定 `com.lighttodo.app.action.REMINDER`，用 extras 里的 `reminder_stage` 区分用途：

- `STAGE_ON_TIME = 0`：`ReminderReceiver.kt:177`，准点响
- `STAGE_ADVANCE = 1`：`ReminderReceiver.kt:178`，提前响
- `STAGE_SNOOZE = 2`：`ReminderReceiver.kt:179`，稍后响

PendingIntent 的 identity 是 `requestCode + action + data + component`，本项目把 requestCode 固定成 `ALARM_REQUEST_CODE = 0`（`ReminderScheduler.kt:223`），唯一性全部由 data URI 承担：

```
lighttodo://reminder/<listId>/<todoId>/<stage>      // 闹钟，ReminderScheduler.kt:249
lighttodo://reminder/<listId>/<todoId>/snooze       // 通知「稍后」，ReminderNotifier.kt:277
lighttodo://reminder/<listId>/<todoId>/done         // 通知「完成」，ReminderNotifier.kt:277
lighttodo://todo/<listId>/<todoId>                  // 点通知进编辑页，ReminderNotifier.kt:250
```

---

## 2. 登记与取消路径（含调用图）

### 2.1 唯一的登记函数 `sync`

`ReminderScheduler.sync(context, listId, item)`（`ReminderScheduler.kt:37-76`）是整个提醒链路的**唯一登记入口**，三分支：

1. **该撤**（`:39-48`）：`reminder == null || !reminder.enabled || item.done` → 看 keep 标记决定「只撤闹钟」还是「撤闹钟+撤通知」。
2. **算落点**（`:49-59`）：`triggerAt = if (stored > now) stored else nextTrigger(reminder, now) ?: 0L`；`triggerAt <= 0` → `cancel` 返回。
3. **先清后登**（`:61-75`）：`cancelAlarms` 清掉三个 stage 的旧闹钟，`advanceMinutes > 0` 且提前时刻还没过 → 登 `STAGE_ADVANCE`；`advanceMinutes <= 0 || advanceAlsoOnTime` → 登 `STAGE_ON_TIME`。

关键代码（`ReminderScheduler.kt:49-75`）：

```kotlin
val now = System.currentTimeMillis()
val stored = reminder.nextTriggerAt
val triggerAt = if (stored > now) {
    stored                        // :52  存活的 nextTriggerAt 直接沿用，不重算
} else {
    ReminderSchedule.nextTrigger(reminder, now) ?: 0L   // :54
}
if (triggerAt <= 0L) { cancel(context, listId, item.id); return }   // :56-59
consumeKeepNotification(context, listId, item.id)                   // :61 清残留 keep 标记
cancelAlarms(context, listId, item.id)                              // :64 只撤闹钟、不动通知
val advanceMinutes = reminder.advanceMinutes
if (advanceMinutes > 0) {
    val advanceAt = ReminderSchedule.alarmAt(triggerAt, advanceMinutes)
    if (advanceAt > now) { setAlarm(context, listId, item.id, ReminderReceiver.STAGE_ADVANCE, advanceAt) }  // :69-71
}
if (advanceMinutes <= 0 || reminder.advanceAlsoOnTime) {
    setAlarm(context, listId, item.id, ReminderReceiver.STAGE_ON_TIME, triggerAt)                          // :73-75
}
```

> 注意 `:52`：只要 DB 里的 `nextTriggerAt` 还没过期，**它就完全决定闹钟时刻**，不会被 `timeMinutes` 重算。这正是真机 `origWhen == reminderNextTriggerAt` 的原因。

**谁在调用 `sync`（`全部调用点`）：**

| 调用点 | 场景 |
| --- | --- |
| `TodoRepository.kt:229-231` | **commit 统一钩子**：任何写路径（增/删/改/勾选/改提醒/推进 nextTriggerAt）落盘后逐条 sync —— 这是绝大多数登记的来源 |
| `ReminderScheduler.kt:187` | `rescheduleAll` 自己（落点没变时） |
| `ReminderSettingsActivity.kt:448` | 提醒设置页每次改动后**显式再 sync 一次**（与 commit 钩子重复，但幂等） |
| `ReminderReceiver.kt:101` | 提前响 + `advanceAlsoOnTime` 时只重排、不推进 |
| `ReminderReceiver.kt:136` | `advanceNext` 写完新的 `nextTriggerAt` 后重排 |

### 2.2 `rescheduleAll` 的全部入口（4 处，全部是系统事件）

```
BOOT_COMPLETED / TIME_SET / TIMEZONE_CHANGED / MY_PACKAGE_REPLACED
        -> BootReceiver.onReceive            BootReceiver.kt:16-38   -> rescheduleAll  (:29)
android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        -> ExactAlarmPermissionReceiver      ExactAlarmPermissionReceiver.kt:22-37 -> rescheduleAll (:30)
闹钟到点（跨天 00:05，setWindow 15min 窗口）
        -> DailyRefreshReceiver.onReceive    DailyRefresh.kt:77-91    -> rescheduleAll  (:83)
        -> DailyRefresh.schedule             DailyRefresh.kt:43-49    （排下一次跨天）
```

**题目里假设的另外两个入口，源码证据均不支持：**

- **App 启动不重排**：`LightTodoApp.kt:13-20` 只做 `UiModeObserver.register + DailyRefresh.schedule`；`MainActivity.kt:65` 是 `WidgetUpdater.updateAll(this)`，**只重画卡片**。
- **小组件刷新不重排**：`TodoWidgetReceiver.onUpdate`（`TodoWidgetReceiver.kt:25-27`）与 `DualWidgetReceiver.onUpdate`（`DualWidgetReceiver.kt:16-22`）都只调 `WidgetRenderer.update`。`rescheduleAll` 在 `TodoWidgetReceiver.kt:43` 只是注释里被提到。
- **唯一的「刷新触发重排」**是跨天闹钟 `DailyRefreshReceiver`（`DailyRefresh.kt:83`），它不是 APPWIDGET_UPDATE，而是 `DailyRefresh` 自己用 `setWindow` 排的独立闹钟（`DailyRefresh.kt:38 / :47`，窗口 15 分钟 ≥ 10 分钟所以不需要 SCHEDULE_EXACT_ALARM）。

### 2.3 非精确 vs 精确：完整判据与两条路径

`ReminderScheduler.setAlarm`（`ReminderScheduler.kt:225-236`）是唯一的登记落点：

```kotlin
private fun setAlarm(context: Context, listId: Int, todoId: Long, stage: Int, at: Long) {
    val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pending = pendingIntent(context, listId, todoId, stage, at)
    runCatching {
        if (canScheduleExact(context)) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)   // :230 精确路径
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)        // :233 非精确路径
        }
    }.onFailure { AppLog.w(TAG, ...) }                                                // :235
}
```

判据 `canScheduleExact`（`ReminderScheduler.kt:194-200`）：

```kotlin
fun canScheduleExact(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true          // :195-197 SDK<31 恒 true
    val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return manager.canScheduleExactAlarms()                                 // :199
}
```

两条路径的差异（**只有一处差异**，其余完全共用）：

| 维度 | `setExactAndAllowWhileIdle`（:230） | `setAndAllowWhileIdle`（:233） |
| --- | --- | --- |
| 触发时刻 | 精确到毫秒 | 由系统调度，**可能显著晚于 `at`**；实测 windowLength=3600000（1h），观测到 1h/32m/6m34s/58s |
| `origWhen` | = `at` | 同样 = `at`（真机 dumpsys 已证） |
| PendingIntent / extras / stage | 完全相同 | 完全相同 |
| 是否幂等可换 | 若之后拿到权限，**已登记的非精确闹钟不会自动升级**，必须重排一次 | `ExactAlarmPermissionReceiver`（:22-37）就是为这件事存在 |

精确权限的引导与申请：

- 声明：`AndroidManifest.xml:8-9` 同时申请 `SCHEDULE_EXACT_ALARM` 与 `USE_EXACT_ALARM`。
- 引导 UI：`ReminderScheduler.exactPermissionIntent`（`:203-210`）→ `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`；被 `ReminderSettingsActivity.guidePermissions`（`:456-505`）在用户打开提醒开关时调用（`:150-157`）。

### 2.4 取消的三条路径

| 路径 | 触发 | 影响范围 | 代码 |
| --- | --- | --- | --- |
| `cancel` | 「该撤」且没有 keep 标记 | 三个 stage 闹钟 + 通知 | `ReminderScheduler.kt:79-82` → `:130-143` + `ReminderNotifier.cancel`（`ReminderNotifier.kt:128-133`） |
| `cancelAlarms` | 重排前清旧、`sync` 时存在 keep 标记 | 只三个 stage 闹钟，**通知保留** | `ReminderScheduler.kt:130-143` |
| 逐条 `cancel` | 删除待办 / 删除卡片 | 同上（每条一次） | `TodoRepository.kt:174-183` / `TodoWidgetReceiver.kt:52-76` |

`cancelAlarms` 的完整覆盖（`ReminderScheduler.kt:130-143`）：

```kotlin
private fun cancelAlarms(context: Context, listId: Int, todoId: Long) {
    val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    if (manager != null) {
        for (stage in intArrayOf(
            ReminderReceiver.STAGE_ON_TIME,
            ReminderReceiver.STAGE_ADVANCE,
            ReminderReceiver.STAGE_SNOOZE
        )) {
            val pending = pendingIntent(context, listId, todoId, stage, 0L)   // triggerAt 只影响 extras，不影响 identity
            runCatching { manager.cancel(pending) }
            runCatching { pending.cancel() }
        }
    }
}
```

> 因为登记侧也只有这三个 stage（`:70` / `:74` / `:157`），**取消集合与登记集合完全一致，无遗漏的 stage**。

### 2.5 keep 标记（「保留已发通知」）机制

同一个 pending 在两处被消费：

- 写：`markKeepNotification`（`ReminderScheduler.kt:88-94`），由 `ReminderReceiver.kt:86`（准点/提前响）与 `:152`（稍后响）调用，落进 SharedPreferences 文件 `reminder_state`，key = `keep_<listId>_<todoId>`（`:108`）。
- 读后即删：`consumeKeepNotification`（`:97-106`），`sync` 在「该撤」分支（`:40`）与「有效」分支（`:61`）各消费一次。
- 批量清：`clearKeepFlags`（`:118-127`），只在删卡片时调用（`TodoWidgetReceiver.kt:67`），按前缀 `keep_<listId>_` 删。

设计意图（源码注释 `:41-42`）：闹钟响完会立刻推进 `nextTriggerAt`，而推进走 commit 钩子会 sync 这条待办；如果没有 keep 标记，刚发出去的通知会被自己的 commit 秒撤。

---

## 3. 逐条问题回答

### Q1 登记 / 取消的所有分支与触发时机

**登记**只有一个函数 `sync`（见 2.1），`rescheduleAll` 是它的批量驱动（见 2.2）。

**取消**只有三条路径（见 2.4）。

**触发时机汇总表：**

| 时机 | 代码位置 | 行为 |
| --- | --- | --- |
| 任何一次落库（增/删/改/勾选/改提醒/推进 nextTriggerAt） | `TodoRepository.kt:229-231` | 对新列表逐条 `sync` |
| 开机 / 改时间 / 改时区 / 覆盖安装 | `BootReceiver.kt:16-38` → `:29` | `rescheduleAll` 后重排跨天刷新 |
| 精确闹钟权限开/关 | `ExactAlarmPermissionReceiver.kt:22-37` → `:30` | `rescheduleAll`（把已登记的非精确换成精确） |
| 跨天（本地 00:05 ± 15min） | `DailyRefresh.kt:43-49` / `:77-91` → `:83` | `WidgetUpdater.updateAll` + `rescheduleAll` + 排下一次 |
| 闹钟到点（准点/提前/稍后） | `ReminderReceiver.kt:40-69` | 发通知 + 推进（稍后不推进） |
| 通知「完成」 | `ReminderReceiver.kt:52-56` | `setDone(true)` + `cancel` |
| 通知「稍后」 | `ReminderReceiver.kt:50` | 登一条 `STAGE_SNOOZE` 闹钟 |
| 提醒设置页任一改动 | `ReminderSettingsActivity.kt:441-452` | 落库（走钩子）+ 显式再 sync |
| 删除待办 | `TodoRepository.kt:174-183` | 先 `cancel` 再落库 |
| 删除桌面卡片 | `TodoWidgetReceiver.kt:52-76` | 逐条 `cancel` + `clearKeepFlags` |
| **App 启动** | `LightTodoApp.kt:19` | 只排跨天刷新，**不重排提醒** |
| **小组件刷新（APPWIDGET_UPDATE）** | `TodoWidgetReceiver.kt:25-27` | 只重画，**不重排提醒** |

**非精确 vs 精确的判据**：见 2.3（`ReminderScheduler.kt:194-200` 判据；`:229-233` 两条路径）。

### Q2 ONCE 到点后为什么被顺延到次日（逐步因果链）

**结论：会顺延，而且与精确/非精确无关，是纯逻辑行为；`enabled` 不被改动。**

因果链（每一步给出精确行与表达式）：

1. **登记时**只登记准点那一条。`advanceMinutes = 0` → `ReminderScheduler.kt:66` 的 `if (advanceMinutes > 0)` 不成立；`:73` 的 `advanceMinutes <= 0` 成立 → `:74` 登记 `STAGE_ON_TIME = triggerAt`（= 今天/明天的那个时刻）。
2. **到点**：`ReminderReceiver.onReceive`（`:18-38`）判 action = `ACTION_REMINDER`、stage 缺省 `STAGE_ON_TIME` → `:63` 调 `handleAlarm`。
3. **handleAlarm**（`:71-118`）：`:80` 取 stage（=0）；`:81-82` 取 `firedAt = extra(reminder_trigger_at)`（即上次登记时写进 PendingIntent 的 `at`，也是 DB 里那个 `nextTriggerAt`）；`:83` `isAdvance = false`；`:86-95` 标记 keep + 发通知。
4. **早退条件不成立**：`:97` `if (isAdvance && reminder.advanceAlsoOnTime)` —— `isAdvance=false`，跳过。
5. **进入 advanceNext**（`:110-117`），基准表达式是：

```kotlin
advanceNext(context, repo, listId, todoId, reminder,
    maxOf(firedAt, reminder.nextTriggerAt) + 1000L)      // ReminderReceiver.kt:116
```

6. **重算下一次**（`:130`）：`val next = ReminderSchedule.nextTrigger(reminder, base)`，其中 `base` = 本次响铃时刻 + 1000ms。
7. **顺延发生在 ONCE 分支的 `else` 里**（`ReminderSchedule.kt:30-37`）：

```kotlin
RepeatType.ONCE -> {
    val todayAt = today.atTime(time).atZone(zone).toInstant().toEpochMilli()   // :31
    if (todayAt > now) {
        todayAt                                                              // :33
    } else {
        today.plusDays(1).atTime(time).atZone(zone).toInstant().toEpochMilli()  // :35  <<< 顺延次日
    }
}
```

  关键：这里传入的 `now` 其实是 `base`（`handleAlarm` 传下来的），也就是**本次提醒时刻 + 1 秒**。于是 `todayAt`（今天的同一时刻）必然 `<= base`，**永远走 `:35` 的 `plusDays(1)`**。
  用真机例子代入：12-02 00:55 触发，`base = 12-02 00:55:01`，`today = 12-02`，`todayAt = 12-02 00:55:00 <= base` → 返回 `12-03 00:55:00`。**与真机观测（闹钟变成 12-03 00:55）完全一致。**
8. **落库**（`:134`）：`repo.setReminderNextTrigger(listId, todoId, next)` → `TodoRepository.kt:201-215` → `commit`（`:223-232`）→ 钩子 `sync`。
9. **重排**：`sync` 里 `stored = 12-03 00:55 > now` → `:52` 取 `stored` → `:64` 撤旧 → `:74` 登记 12-03 00:55。

**关于 `enabled`：未被改动。** 全项目只有一处写 `enabled`：

```kotlin
if (next == null) {
    runBlocking { repo.setReminder(listId, todoId, reminder.copy(enabled = false)) }   // ReminderReceiver.kt:132
} else {
    runBlocking { repo.setReminderNextTrigger(listId, todoId, next) }                 // :134
}
```

ONCE 的 `nextTrigger` **永不返回 null**（`:32-36` 两个分支都返回非空），所以 ONCE 永远走 `:134`，`enabled` 保持 true。**只有过期 DATE 才会走 `:132` 把 `enabled` 置 false。**

**同一缺陷的放大版本（源码可判定）**：ONCE + `advanceMinutes > 0` 且 `advanceAlsoOnTime = false` 时，准点那条根本没登记（`ReminderScheduler.kt:73` 条件不成立），提前那条响完走 `:110-117` 把 `nextTriggerAt` 推到**次日**，于是次日又会提前响一次 —— **一次性提醒会连响两天**。

### Q3 最小修复建议

**修复点：唯一一行，`ReminderReceiver.kt:130`。**

```kotlin
// 现状（ReminderReceiver.kt:130）
val next = ReminderSchedule.nextTrigger(reminder, base)

// 建议改为：一次性提醒响完即终止，不再求「下一次」
val next = if (reminder.repeat == RepeatType.ONCE) null else ReminderSchedule.nextTrigger(reminder, base)
```

（需要在 `ReminderReceiver.kt` 增加 `import com.lighttodo.app.data.RepeatType`；`Reminder` 本身已在同文件的 import 里。）

**为什么改这里而不是改 `nextTrigger`**：`ReminderSchedule.nextTrigger` 有 4 个调用点，全都依赖「ONCE 过点会滚到明天」这一行为：

| 调用点 | 依赖 |
| --- | --- |
| `ReminderSettingsActivity.kt:301` | 用户保存提醒时算 `nextTriggerAt`；若过点返回 null → `?: 0L` → `nextTriggerAt = 0` → `sync` 的 `:56-58` 直接 `cancel`，**用户选了已过去的时刻会静默没有提醒** |
| `ReminderScheduler.kt:54` | `sync` 的兜底落点 |
| `ReminderScheduler.kt:181` | `rescheduleAll` 的重算 |
| `ReminderReceiver.kt:130` | 本次要修的推进 |

所以动 `nextTrigger` 会同时打破前三个，属于**大改**；只改 `:130` 是**最小且语义局部**的修复。

**修复后的实际行为（逐步推演）：**

1. ONCE 准点响（`:87-95` 发通知 + `:86` 打 keep 标记）→ `:130` 得 `next = null` → `:132` `repo.setReminder(..., copy(enabled = false))`。
2. 该 `setReminder` 走 commit → 钩子 `sync`（`TodoRepository.kt:229-231`）→ `ReminderScheduler.kt:39` 命中「该撤」→ `:40` `consumeKeepNotification` 返回 true → `:43` **只撤闹钟、保留通知**（正是期望：通知不该被自己的提交秒撤）。
3. keep 标记被消费掉；此后任何一次 commit（例如用户点通知进详情页勾选完成）→ `:40` 返回 false → `:45` `cancel` 撤闹钟 + 撤通知。

**副作用（必须与产品确认）：**

| 副作用 | 依据 | 说明 |
| --- | --- | --- |
| 提醒开关被自动关闭 | `:132` 写 `enabled = false` | 卡片铃铛消失（`TodoItem.kt:78 hasActiveReminder()` 要求 `r.enabled && !done`）；提醒设置页再打开时显示为「未开启」，用户想再来一次必须手动重开。这是「一次性」最自然的语义，但确实改变了 UI 状态 |
| 不会再有「明天的幽灵提醒」 | `:130` 改后 ONCE 不再产生新落点 | 跨重启/改时区后 `BootReceiver` → `rescheduleAll` 遍历到它时 `ReminderScheduler.kt:178` `!reminder.enabled → next = null` → `:187` `sync` → `:39` 撤掉残余闹钟，**行为与修复前一致且更干净** |
| WEEKLY / DATE 完全不受影响 | `:130` 只对 `ONCE` 短路 | `WEEKLY` 仍按周滚动，`DATE` 仍按原逻辑（null → `:132`） |
| 提前量场景也随之修好 | 见 Q2 末的「放大版本」 | ONCE + advance 不再连响两天 |

**若产品要求「ONCE 响完仍保留提醒定义（开关不变）」**，则不能只改一行：需要把「一次性已消费」从 `enabled` 里独立出来（例如新增列或约定 `nextTriggerAt == 0L` 表示已消费），并同步改 `hasActiveReminder()`、`ReminderSettingsActivity.kt:289-302`、`ReminderScheduler.kt:39`。那属于**功能改动**，不属于最小修复。

### Q4 WEEKLY 语义

**存储格式：逗号分隔的数字串，不是 JSON 数组。**

- Room 列定义与注释：`data/TodoEntity.kt:30-31`：

```kotlin
/** 逗号分隔的星期序号（1=周一 .. 7=周日）；null 表示提醒不存在，空串表示每天。 */
val reminderWeekdays: String? = null,
```

- 写：`data/TodoEntity.kt:98` `reminder?.weekdays?.sorted()?.joinToString(",")`。
- 读：`data/TodoEntity.kt:67-71`：

```kotlin
val days = reminderWeekdays.orEmpty()
    .split(',')
    .mapNotNull { it.trim().toIntOrNull() }
    .filter { it in 1..7 }
    .toSet()
```

- **JSON 数组只存在于另一条路径**：旧 SharedPreferences 迁移用的 `Reminder.encode()`（`data/Reminder.kt:43-51`，`KEY_WEEKDAYS` 是 `JSONArray`）与 `decode()`（`data/Reminder.kt:82-116`，其中 weekdays 的 JSONArray 解析在 `:94-103`）。当前 Room 主线不经过它们。
- 内存表示是 `Set<Int>`（`data/Reminder.kt:34`），1=周一 .. 7=周日。

**落点计算**（`ReminderSchedule.kt:39-54`）：

```kotlin
RepeatType.WEEKLY -> {
    val days = if (reminder.weekdays.isEmpty()) ALL_DAYS else reminder.weekdays   // :40 空集 = 每天
    var result: Long? = null
    for (offset in 0..7) {                                                       // :42 今天起最多看 8 天
        val day = today.plusDays(offset.toLong())
        if (day.dayOfWeek.value !in days) continue                               // :44-46
        val at = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
        if (at > now) { result = at; break }                                     // :47-51 第一个未来落点
    }
    result
}
```

- `time` 由 `timeMinutes` 决定（`:26-27`，`LocalTime.of(minutes / 60, minutes % 60)`，先 `coerceIn(0, 1439)`）。
- **跨周**：循环上界 7 天，刚好覆盖「今天已过 → 下周同一天」。例：选中周三，今天周三 09:00 而 `timeMinutes` = 08:00 → 今天 08:00 已过 → 命中 `offset = 7` 的下周三 08:00。**不会漏到 8 天以外**。
- **weekdays 为空（或 DB 空串）** → `ALL_DAYS`（`:146` `(1..7).toSet()`）→ **每天都响**。
- **非法值兜底**：`TodoEntity.kt:70` 的 `filter { it in 1..7 }` 会把 `0` / `8` / 非数字**整条丢掉**；如果丢完变成空集，语义从「非法星期」**静默变成每天**。这是兜底方向上的一个真实歧义（`Reminder.sanitized()` `data/Reminder.kt:56` 也是同样过滤）。UI 侧不会产生空集：`ReminderSettingsActivity.kt:383-396` 禁止取消最后一天。
- `isExpired` 对 WEEKLY 恒 false（`ReminderSchedule.kt:75-77`），所以 WEEKLY 永远不会在卡片上标红。
- 提前量对 WEEKLY 同样生效（`ReminderScheduler.kt:66-75`）：会登记「本轮提前」与（若 `advanceAlsoOnTime`）「本轮准点」两条。

### Q5 DATE 语义

**落点**（`ReminderSchedule.kt:56-60`）：

```kotlin
RepeatType.DATE -> {
    val day = LocalDate.ofEpochDay(reminder.dateEpochDay.coerceAtLeast(0L))       // :57
    val at = day.atTime(time).atZone(zone).toInstant().toEpochMilli()            // :58
    if (at > now) at else null                                                  // :59 过点 => null
}
```

- `dateEpochDay` 是 `LocalDate.toEpochDay()` 的绝对值（`data/Reminder.kt:35`，默认 0L = 1970-01-01），不是「距离今天的天数」。
- **过了当天不像 ONCE 一样顺延**：返回 `null`（对照 `:35` 的 `plusDays(1)`）。

**null 的两条后果：**

1. **保存时就已经过期**（用户选了过去的日期）：`ReminderSettingsActivity.kt:412-427 pickDate` 不允许选过去，但存在边界（选今天 + 已过的时刻）：`buildReminder()`（`:289-302`）用 `?: 0L` 把 `nextTriggerAt` 写成 0 → `sync` 的 `:51` `stored = 0` → `:54` 再算仍 null → `:56-58` `cancel`。`enabled` 仍是 true（库里留着一条永远不会响的提醒）。
2. **到点响过之后**：`handleAlarm` → `advanceNext`（`ReminderReceiver.kt:130`）得 `next = null` → `:132` `repo.setReminder(listId, todoId, reminder.copy(enabled = false))` → **这是全项目唯一把 `enabled` 改成 false 的地方**。

**残留状态（源码可判定，不是 bug 但要知道）：** 未响过的过期 DATE 会留在库里：`reminderEnabled = true` + 已经过去的 `reminderNextTriggerAt`。此时：

- 卡片铃铛仍显示（`TodoItem.kt:78` 只看 `enabled && !done`），
- 卡片同时**标红**——`ReminderSchedule.isExpired`（`:70-83`）**明确只对 DATE 返回 true**（`:75-77` 对非 DATE 直接 false，注释 `:67-68` 说明了原因：ONCE 会滚到次日、WEEKLY 本来就会再来）。
- `rescheduleAll` 遇到它：`:181` `next = null` → `:183` 条件不成立 → `:187` `sync` → `:39` 不命中（enabled 仍 true）→ `:54` null → `:56-58` `cancel`。**闹钟与通知被撤掉，但 DB 里的 `enabled` 与过期的 `nextTriggerAt` 保持不动**（`setReminderNextTrigger` 只在 `next != null` 时被调用）。

### Q6 snooze（稍后提醒）

**两个触发源，两条不同的处理链：**

| 触发源 | Intent | 处理 |
| --- | --- | --- |
| 用户点通知上的「稍后 10 分钟」 | `action = com.lighttodo.app.action.REMINDER_SNOOZE`，`data = lighttodo://reminder/<l>/<t>/snooze`（`ReminderNotifier.kt:92-94` / `:268-286`） | `ReminderReceiver.kt:50` `ReminderScheduler.snooze(..., SNOOZE_MS)` |
| 已登记的 snooze 闹钟到点 | `action = ...action.REMINDER` + `reminder_stage = STAGE_SNOOZE = 2` | `ReminderReceiver.kt:59-61` → `handleSnooze` |

**默认 10 分钟的唯一来源**：

```kotlin
const val SNOOZE_MS = 10 * 60 * 1000L        // ReminderReceiver.kt:182
```

界面文案是另一个常量 `ReminderNotifier.ACTION_SNOOZE_TEXT = "稍后 10 分钟"`，**两者没有任何关联校验** —— 改 `SNOOZE_MS` 而忘改文案就会不一致（脆弱点，源码可判定）。

**登记方式**（`ReminderScheduler.kt:152-159`）：

```kotlin
fun snooze(context: Context, listId: Int, todoId: Long, delayMs: Long) {
    setAlarm(
        context, listId, todoId,
        ReminderReceiver.STAGE_SNOOZE,
        System.currentTimeMillis() + delayMs     // :158 以「点击那一刻」而不是原提醒时刻为基准
    )
}
```

→ 走 `setAlarm`（`:225-236`）：**没有精确闹钟权限时同样降级成 `setAndAllowWhileIdle`**，所以「稍后 10 分钟」实际是「≥ 10 分钟、可能差几分钟或更多」（需真机验证偏移分布）。

**是否改写 `reminderNextTriggerAt`：不改。** 证据是「snooze 链路里没有任何写库调用」：

| 代码 | 是否写库 |
| --- | --- |
| `ReminderReceiver.kt:50` → `ReminderScheduler.snooze`（`:152-159`） | 只 `setAlarm`，**不碰 repo** |
| `ReminderReceiver.kt:145-162 handleSnooze`（到点） | 只 `markKeepNotification` + `ReminderNotifier.notify`，**不碰 repo、不调 `sync`** |

对照：真正会写库的是 `handleAlarm` 里的 `advanceNext`（`:132` / `:134`），而 snooze 到点走的是 `handleSnooze`，**根本不到 `advanceNext`**。源码注释 `ReminderScheduler.kt:148-150` 与 `ReminderReceiver.kt:142-143` 明确写了这个设计意图：

```kotlin
// ReminderScheduler.kt:148-150
// 必须用独立的 ReminderReceiver.STAGE_SNOOZE，绝不能再用 STAGE_ON_TIME：
// 否则到期会被当成「准点」处理，一次性提醒（ONCE）会被顺延到明天。
// 稍后提醒只重发一次通知，不推进 nextTriggerAt、不套用 ONCE 的顺延逻辑。
```

**连续 snooze：** 每次点击都在 `:158` 重新 `setAlarm(STAGE_SNOOZE, now + 10min)`。因为 identity（`requestCode=0 + action + data + component`）完全相同，`FLAG_UPDATE_CURRENT`（`ReminderScheduler.kt:258`）会**就地覆盖**同一条闹钟 → **不会堆叠**，10 分钟从**最后一次点击**重新起算。snooze 到点后只重发通知，通知上按钮还在 → 理论上可无限 snooze。

**到点后是否再次顺延：不会。** `ReminderReceiver.kt:59` 在 `ACTION_REMINDER` 分支里先判 stage：`== STAGE_SNOOZE` → `:61` `handleSnooze`，**与 `handleAlarm` 互斥**，因此不可能触达 `advanceNext`。

**一个反直觉的小细节（源码可判定）**：如果点击「稍后」时该待办已被删除/已完成/提醒已关闭，`handle` 会在 `:45-48` 提前返回并 `cancel` —— 也就是这次点击**不会登记 snooze，反而把通知和闹钟一起撤掉**。

### Q7 DONE（通知「完成」）

**通知按钮**：`ReminderNotifier.kt:95-97` `actionIntent(..., ACTION_DONE, "done")` → `action = com.lighttodo.app.action.REMINDER_DONE`，`data = lighttodo://reminder/<l>/<t>/done`（`:277`）。

**处理**（`ReminderReceiver.kt:52-56`）：

```kotlin
ACTION_DONE -> {
    // setDone 的 commit 钩子已经会取消闹钟，这里再显式取消一次通知
    runBlocking { repo.setDone(listId, todoId, true) }        // :54
    ReminderScheduler.cancel(context, listId, todoId)         // :55
}
```

逐步：

1. `TodoRepository.setDone`（`:82-96`）把 `done = true` 并清 `order`，走 `commit`（`:223-232`）。
2. commit 钩子对**新列表每一条**跑 `sync`（`:229-231`）→ 这一条命中 `ReminderScheduler.kt:39`「该撤」→ 若 `consumeKeepNotification` 为 true（闹钟刚响过，`ReminderReceiver.kt:86` 打了标记）→ `:43` **只撤闹钟、保留通知**。
3. `:55` 的 `cancel` → `ReminderScheduler.kt:79-82` → `ReminderNotifier.cancel`（`ReminderNotifier.kt:128-133`，`manager.cancel(tag, 1)`）把通知撤掉。

**净效果**：done=1、闹钟全撤、通知撤、卡片铃铛消失（`TodoItem.kt:78`）。

**与「在 App 里勾选完成」是不是同一条路径？**

| 入口 | 函数 | 落库 | 钩子 sync | 结果 |
| --- | --- | --- | --- | --- |
| 通知「完成」 | `setDone(listId, id, true)`（`TodoRepository.kt:82`） | `copy(done = true, ...)` | ✅ 同一钩子 | done=true → sync 撤闹钟；再显式 cancel 撤通知 |
| App 内勾选 | `toggle(listId, id)`（`:98`）→ `TodoItem.kt:64 toggleDone` | `copy(done = !it.done, ...)` | ✅ **同一个钩子** | done 由 false→true 后 sync 命中「该撤」 |
| 小组件内勾选 | `TodoWidgetReceiver.kt:168` `runBlocking { TodoRepository.get(appContext).toggle(listId, todoId) }` | 同上 | ✅ 同上 | 同上 |
| 卡片详情页勾选 | `CardDetailActivity.kt:174` / `:603` / `:617` `repo.toggle(...)` | 同上 | ✅ 同上 | 同上 |

结论：**调度路径完全相同（都是 commit → 钩子 → `sync` 的 `item.done` 判据），但入口函数不同**（通知用 `setDone(true)`，App 内用 `toggle`）。差别只在：

- 通知路径会**额外**显式 `cancel` 一次（`:55`），保证通知被撤；App 路径靠 `sync` 的 `:45` `cancel`。
- App 路径通常**没有** keep 标记（除非刚响过），所以走 `:45` 撤闹钟 + 撤通知。

**「done=1 但闹钟仍在册」在源码里可能吗？** —— 交付代码里**不可能长期成立**，因为：

- `sync` 的第一条判据就包含 `item.done`（`ReminderScheduler.kt:39`），任何一次 commit 都会把这条的三个 stage 全撤（`:130-143`）；
- `rescheduleAll` 也把 done 视作 null（`:178`）→ `:187` sync → 同样撤。

但仍存在**四个可解释真机现象的窗口**（按可能性排序）：

1. **done 不是通过 commit 写的**（最可能）：真机上用 `run-as` / 测试脚本直接 `UPDATE todos SET done = 1`、或从备份恢复 DB，绕过了钩子。源码里所有 done 写路径都过 commit（`TodoRepository.kt:87-93` / `:102`）。**需真机验证**：读那条 REMINDER 闹钟的 data（含 listId/todoId/stage）与 `origWhen`，与该待办 DB 里的 `reminderNextTriggerAt` 对账。
2. **sync 抛异常被 `runCatching` 静默吞掉**：`TodoRepository.kt:229-231` 是 `runCatching { ReminderScheduler.sync(...) }`，而唯一的日志 `AppLog` 在 release 被 R8 删掉（另一 teammate 实测设备 grep `LightTodoReminder` 计数为 0）。一旦 `sync` 抛异常：**闹钟残留、无任何日志**。
3. **commit 在 `dao.replaceList` 处抛异常**：`TodoRepository.kt:225` 在 `:226`（更新内存）与 `:229-231`（维护闹钟）之前；落库失败则闹钟完全没被维护。
4. **闹钟不是这条待办的**：tag 与 data 都带 todoId，理论上不会串；但 `AlarmManager` 里同一 uid 有多条 action 相同的 REMINDER（提前/准点/稍后），对账时必须比对 data 里的 stage 与 todoId，不能只看 action。

### Q8 撤销提醒（关掉某条待办的提醒开关）

**会取消已登记闹钟，也会撤掉已发通知**，路径如下：

1. 开关回调 `ReminderSettingsActivity.kt:150-157`：

```kotlin
switchEnabled.onCheckedChange = { checked ->
    if (!suppress) {
        enabled = checked
        if (checked) guidePermissions()
        refreshAll()
        persist()                    // :155
    }
}
```

2. `persist()`（`:441-452`）：`val value = if (enabled) buildReminder() else null` → `repo.setReminder(listId, todoId, null)` → 走 commit 钩子。
3. `sync`（`ReminderScheduler.kt:37-48`）：`reminder == null` 命中 `:39` → `:40` 若 `consumeKeepNotification` 为 true 则 `:43` 只撤闹钟，否则 `:45` `cancel`（`:79-82`）= 三个 stage 闹钟 + `ReminderNotifier.cancel`。
4. 同文件 `:448` 还会**显式再 sync 一次**（与钩子重复，幂等）。

「清除提醒」按钮（`:252-260`）走的是同一条 `persist()`（`enabled = false`）→ 结果相同。

**例外（会保留通知一次）**：如果这条待办**刚刚响过**（`markKeepNotification` 已写入，且还没被消费），则 `:40-43` 只撤闹钟、**保留已发通知**，同时把 keep 标记消费掉。用户会看到「关了提醒但通知还在」，直到下一次 commit/重排（那时标记已被消费 → `:45` 撤通知）。这是刻意设计（注释 `:41-42`），不是泄漏，但**与 T5 验收标准「通知被撤销」存在时序上的不一致**，测试时应等待或再触发一次写操作。

**另外两条撤销路径**（不在开关上）：

- 删除待办：`TodoRepository.kt:174-183` 先 `cancel` 再落库（注释 `:161-173` 解释了为什么不能靠钩子兜底：被删条目不在新列表里）。
- 删除桌面卡片：`TodoWidgetReceiver.kt:52-76` 对每个 listId 的每条 `cancel`，再 `clearKeepFlags`（`:67`）。

### Q9 风险点清单

见第 5 节表格。

---

## 4. 最小修复建议（汇总）

| 优先级 | 位置 | 现状 | 建议 | 副作用 |
| --- | --- | --- | --- | --- |
| P0 | `app/src/main/java/com/lighttodo/app/reminder/ReminderReceiver.kt:130` | `val next = ReminderSchedule.nextTrigger(reminder, base)` | `val next = if (reminder.repeat == RepeatType.ONCE) null else ReminderSchedule.nextTrigger(reminder, base)`（并补 `import com.lighttodo.app.data.RepeatType`） | ONCE 响完自动 `enabled = false`（铃铛消失、需手动重开）；WEEKLY/DATE 不受影响；跨重启/时区变化后由 `rescheduleAll` 清掉残余闹钟，不再出现「昨天的 ONCE 明天又响」 |
| P1 | `TodoRepository.kt:229-231` | `runCatching { ReminderScheduler.sync(...) }` 静默吞异常，且 `AppLog` 在 release 被删 | 至少把失败计数暴露给调用方/把 `AppLog` 换成 release 也保留的日志（或 `Timber` 类方案）；否则闹钟残留完全不可观测 | 无行为变化，只是可观测性 |
| P1 | `ReminderReceiver.kt:182` vs `ReminderNotifier.kt:ACTION_SNOOZE_TEXT` | 10 分钟有两个独立来源，无校验 | 用 `SNOOZE_MS` 生成文案，例如 `"稍后 " + (SNOOZE_MS / 60000) + " 分钟"` | 纯文案 |
| P2 | `ReminderSchedule.kt:40` / `TodoEntity.kt:70` | 非法 weekdays 被过滤后可能变成空集 = 每天 | 区分「空集（用户选每天）」与「过滤后为空（脏数据）」，脏数据应视为无效提醒而不是每天 | 需要新增判据，属小功能改动 |
| P2 | `ReminderScheduler.kt:166-191` | 列表来源只有「现存小组件实例」 | 若存在「DB 有数据但无对应卡片实例」的孤儿 listId，其提醒既不会被重排也不会被撤销；可考虑把已登记闹钟的 listId 也纳入枚举 | 需先确认真机上是否存在该状态 |
| P3（文档） | `docs/reminder-interfaces.md:75` / `:101` | 仍是旧契约（requestCode 公式、通知 id=requestCode） | 与现行源码不一致（现为 `ALARM_REQUEST_CODE = 0` + data URI、通知 id 固定 1 + tag），需更新，否则后续会照旧契约改错 | 无代码影响 |

---

## 5. 风险点表

| # | 风险 | 源码依据 | 判定 | 影响 / 说明 |
| --- | --- | --- | --- | --- |
| R1 | 非精确闹钟延迟**没有源码级上限** | `ReminderScheduler.kt:233` `setAndAllowWhileIdle`；`:229` 精确分支未走 | **源码可判定（无上限）**；具体延迟分布**需真机验证** | 真机 dumpsys 显示 `windowLength = 3600000`（1h），观测到 1h/32m/6m34s/58s。源码保证「会响」，不保证「准时」 |
| R2 | Doze / 待机进一步拉长 | `:233` 用 `setAndAllowWhileIdle`（不是 `setExactAndAllowWhileIdle`） | **源码可判定** | `AllowWhileIdle` 保证 Doze 下仍能触发，但由系统按 idle 策略调度；真机 dump 里的 `policyWhenElapsed: app_standby=... device_idle=...`（`tools/alarm_now.txt:530`）已显示 standby 与 idle 各自的偏移量 |
| R3 | PendingIntent 复用 / 冲突 | `ReminderScheduler.kt:223` requestCode 固定 0；identity = requestCode+action+data+component（注释 `:213-222`）；data 带 (listId, todoId, stage)（`:249`） | **源码可判定：无冲突** | 三个闹钟 stage 的 data 互不相同；通知的 `snooze`/`done` slot 与闹钟的 `2` 也不同，且 action 不同；contentIntent 是 `getActivity` 且 data 是 `lighttodo://todo/…`。**唯一注意点**：同一 (todo, stage) 重新登记会覆盖而不是新增（这正是设计意图） |
| R4 | `rescheduleAll` 重复登记 / 堆闹钟 | `:64` 先 `cancelAlarms` 再 `:70/:74` 登记；同一 identity → 覆盖 | **源码可判定：不会堆叠** | 但每次重排都会产生一对「cancel + set」，真机 `tools/alarm_full.txt:1521-1559` 里成对的 `Reason=pi_cancelled`（REMINDER 与 DailyRefreshReceiver 同时刻）正是这个模式 |
| R5 | AlarmManager 泄漏：枚举不到 = 撤不掉 | `ReminderScheduler.kt:169-172` 只枚举两个小组件 Provider 的实例；`TodoWidgetReceiver.kt:42-46` 注释承认「卡片删掉后 rescheduleAll 永远走不到」 | **源码可判定（结构性缺口）**；是否真实发生**需真机验证** | 若 DB 中存在 listId 已不在 `getAppWidgetIds` 里的条目（数据恢复、onDeleted 未跑完、卡片被系统清除），其提醒**不会被重排**，遗留闹钟也**不会被撤销**。删除卡片路径靠 `onDeleted` 兜底（`:60-74` 异步线程 + `goAsync`），进程若在那之前被杀则可能没跑完 |
| R6 | `cancelAlarms` 吞异常 | `ReminderScheduler.kt:139-140` 两个 `runCatching` 无日志 | **源码可判定** | `AlarmManager.cancel` 极少抛，但一旦抛就静默残留 |
| R7 | commit 钩子吞异常 + release 无日志 | `TodoRepository.kt:229-231` `runCatching`；`AppLog` 仅在 `BuildConfig.DEBUG` 输出（另一 teammate 实测 release grep 为 0） | **源码可判定** | 这是「源码看起来对、现实中闹钟残留」的最合理解释之一（见 Q7 窗口 2） |
| R8 | 跨天重排本身可能晚 15 分钟 | `DailyRefresh.kt:38` `WINDOW_MS = 15 * 60 * 1000L`；`:47` `setWindow` | **源码可判定** | 「ONCE 滚到明天」「DATE 作废」这两件事最多晚 15 分钟发生；期间卡片文案与实际落点短暂不一致（注释 `:70-73` 已承认这个取舍） |
| R9 | 提前提醒可能静默少响一次 | `ReminderScheduler.kt:69` `if (advanceAt > now)` | **源码可判定** | 用户设置提醒时若离提醒时刻已不足 `advanceMinutes`，提前那条**不登记**（注释 `:68` 说明是有意的），用户不会被告知 |
| R10 | 时区变化 / 改时间后的落点 | `BootReceiver.kt:18-21` 接收 `TIME_CHANGED / TIMEZONE_CHANGED` → `:29` `rescheduleAll`；`ReminderSchedule.kt:24` `zone = ZoneId.systemDefault()` | **源码可判定（会按新时区重算）**；「广播到达时 `ZoneId` 是否已切换」**需真机验证** | 注意 `nextTriggerAt` 是绝对毫秒。改时间后若原时刻已过，ONCE 会被 `:35` 推到**次日**（Q2 同一逻辑）—— 用户「只是想校准时间」却可能丢掉当天的提醒 |
| R11 | keep 标记与通知撤销的时序 | `ReminderScheduler.kt:40-46` / `:97-106` / `ReminderReceiver.kt:86` | **源码可判定** | 「关提醒」后通知可能还留一次（见 Q8 例外）。T5 验收若在同一瞬间读通知状态，会得到「通知仍在」的假失败 |
| R12 | ONCE 顺延缺陷（本次核心） | `ReminderReceiver.kt:110-117` / `ReminderSchedule.kt:32-36` | **源码可判定** | 真机已复现（12-02 00:55 → 12-03 00:55）。与精确/非精确权限无关；ONCE + `advanceMinutes > 0 && !advanceAlsoOnTime` 会连响两天 |

---

## 6. 未决问题（需真机或产品确认）

1. **真机「todo1 done=1 且闹钟仍在册」的成因**：需读该 REMINDER 闹钟的 data（`lighttodo://reminder/<l>/<t>/<stage>`）与 `origWhen`，与 `todos` 表中该行的 `done`/`reminderNextTriggerAt` 对账。若两者一致，则 done 极可能是**外部改库**（绕过 `TodoRepository.commit` 钩子）或钩子异常被吞（R7）。
2. **TIMEZONE_CHANGED 到达时 `ZoneId.systemDefault()` 是否已是新时区**：决定 `rescheduleAll` 重算用的是旧还是新时区。
3. **本机 Doze / 省电模式下 `setAndAllowWhileIdle` 的实际延迟分布**：需要长时间、多次观测（现有证据只有 4 个点：1h / 32m / 6m34s / 58s）。
4. **snooze 的实测延迟**：同样走非精确路径，`10 分钟` 是否经常变成 15~40 分钟。
5. **删除卡片时异步撤销的可靠性**：`TodoWidgetReceiver.kt:60-74` 的线程是否总能在进程被杀前跑完 `pending.finish()`。
6. **孤儿 listId 是否真实存在**（R5）：检查 DB 中是否有 listId 不在 `getAppWidgetIds` 返回集合里的行。
7. **产品语义确认**：ONCE 响完是否应关闭提醒开关（修复 A 的副作用）？还是应保留定义、仅在当天不再响？
8. **`docs/reminder-interfaces.md` 的旧契约是否需要同步修订**（`:75` / `:101`）。

---

## 附录 A：本次审计用到的关键常量速查

| 常量 | 值 | 位置 |
| --- | --- | --- |
| `ALARM_REQUEST_CODE` | `0` | `ReminderScheduler.kt:223` |
| `SNOOZE_MS` | `10 * 60 * 1000L` | `ReminderReceiver.kt:182` |
| `STAGE_ON_TIME / STAGE_ADVANCE / STAGE_SNOOZE` | `0 / 1 / 2` | `ReminderReceiver.kt:177-179` |
| `NOTIFICATION_ID` | `1` | `ReminderNotifier.kt` |
| `PENDING_REQUEST_CODE` | `0` | `ReminderNotifier.kt:45` |
| `PROMOTED_TIMEOUT_MS` | `3_600_000L` | `ReminderNotifier.kt` |
| `WINDOW_MS`（跨天） | `15 * 60 * 1000L` | `DailyRefresh.kt:38` |
| 跨天时刻 | `00:05` | `DailyRefresh.kt:29-30` |
| `ALL_DAYS` | `(1..7).toSet()` | `ReminderSchedule.kt:146` |
| `MAX_ADVANCE_MINUTES` | `7 * 24 * 60` | `data/Reminder.kt:75` |
| `DEFAULT_TIME`（提醒设置默认） | `8 * 60` | `ReminderSettingsActivity.kt:537-552` |

## 附录 B：一句话回答（给 lead）

- **Q2**：ONCE 到点会顺延次日，原因是 `ReminderReceiver.kt:116` 以「本次响铃时刻 + 1000ms」为基准重算，而 `ReminderSchedule.kt:35` 的 ONCE 分支在该基准下今天的时刻必然已过，于是无条件 `plusDays(1)`；`enabled` 全程保持 true（只有过期 DATE 会在 `ReminderReceiver.kt:132` 被置 false）。
- **Q6**：snooze 走独立 `STAGE_SNOOZE=2` 闹钟且 10 分钟是 `ReminderReceiver.kt:182` 的 `SNOOZE_MS = 10 * 60 * 1000L`，到点由 `handleSnooze` 只重发通知，**全程不写库、不改 reminderNextTriggerAt、不触发 ONCE 顺延**。

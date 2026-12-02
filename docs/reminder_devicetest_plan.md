# 轻待办（com.lighttodo.app）提醒链路真机复验清单

> 本文档只规定复验操作与判定口径，**不预置任何测量数据**；所有「结论」栏一律留空，由复验者现场填写。
> 结论栏取值：未执行 / 通过 / 失败 / 未覆盖。

## 1. 环境

| 项 | 值 |
| --- | --- |
| 设备型号 | CPH2747 |
| 系统 | ColorOS / Android 16 类 |
| USB 序列号 | 3B166100MZC00000 |
| 屏幕 | 1272 x 2772，density 560 |
| 应用包名 | com.lighttodo.app |
| 版本 | versionName 1.3.3 / versionCode 7 |
| 已授予权限 | USE_EXACT_ALARM、POST_NOTIFICATIONS、RECEIVE_BOOT_COMPLETED |

下文命令块统一先设 `SN=3B166100MZC00000`，用 `-s $SN` 固定目标设备（多设备环境必需）。

## 2. 取证命令

通用约定：每条用例执行前先取一次「基准快照」，触发 / 撤销后再取一次，用于前后对比。

### 2.1 拉取数据库（WAL 模式必须连带 -wal / -shm）

```bash
SN=3B166100MZC00000
mkdir -p evidence/db && cd evidence/db
adb -s $SN exec-out run-as com.lighttodo.app cat databases/light_todo.db     > light_todo.db
adb -s $SN exec-out run-as com.lighttodo.app cat databases/light_todo.db-wal > light_todo.db-wal
adb -s $SN exec-out run-as com.lighttodo.app cat databases/light_todo.db-shm > light_todo.db-shm
ls -l
```

要点：三个文件必须落在同一目录且保持原始文件名（`light_todo.db`、`light_todo.db-wal`、`light_todo.db-shm`），否则 sqlite3 读不到仍停留在 WAL 中、尚未 checkpoint 的记录。

### 2.2 查询 todos 表的提醒字段

```bash
sqlite3 light_todo.db "SELECT _id, reminderEnabled, reminderRepeat, reminderTimeMinutes, reminderWeekdays, reminderDateEpochDay, reminderNextTriggerAt FROM todos;"
```

单条定位（把 `<id>` 换成实际 _id）：

```bash
sqlite3 light_todo.db "SELECT _id, reminderEnabled, reminderRepeat, reminderTimeMinutes, reminderWeekdays, reminderDateEpochDay, reminderNextTriggerAt FROM todos WHERE _id=<id>;"
```

字段参考释义（最终以源码为准）：`reminderEnabled` 提醒开关；`reminderRepeat` 重复类型（ONCE / WEEKLY / DATE）；`reminderTimeMinutes` 当天提醒时刻（分钟数）；`reminderWeekdays` 每周重复所选的星期；`reminderDateEpochDay` 指定日期（epoch day）；`reminderNextTriggerAt` 下次触发时间。

> 本地需安装 sqlite3，或改用任意 SQLite 客户端打开同一组文件。

### 2.3 待发闹钟（REMINDER）

```bash
adb -s $SN shell dumpsys alarm > evidence/alarm.txt
grep -n -A 8 'com.lighttodo.app.action.REMINDER' evidence/alarm.txt
```

要点：在主机侧抓全量输出再过滤（设备端不一定有 grep），并保留全量文件，用于「触发前 / 触发后 / 撤销后」三次快照对比。snooze 链路（T2）另外取含 `STAGE_SNOOZE` 的条目对比：

```bash
grep -n -A 8 'STAGE_SNOOZE' evidence/alarm.txt
```

> dumpsys 输出中 tag 的确切拼写以实际为准，上面按 action 名做匹配。

### 2.4 通知

```bash
adb -s $SN shell dumpsys notification --noredact > evidence/notif.txt
grep -n -A 30 'pkg=com.lighttodo.app' evidence/notif.txt
```

### 2.5 进程被杀 / 退出原因

```bash
adb -s $SN shell dumpsys activity exit-info com.lighttodo.app
adb -s $SN shell ps -A | grep -i lighttodo
```

关注 `reason=13 (OTHER KILLS BY SYSTEM)` 及其时间戳，用于 T6 对齐 2026-12-01 16:04 那次「闹钟根本没响」的疑似回归。

### 2.6 触发系统事件（T7）

```bash
adb -s $SN reboot                      # BOOT_COMPLETED
adb -s $SN install -r app-release.apk  # MY_PACKAGE_REPLACED（覆盖安装）
```

TIME_SET / TIMEZONE_CHANGED：在「设置 → 日期与时间」手动修改时间、切换时区（或关闭再开启自动同步）触发；改完立刻复查 dumpsys alarm。

### 2.7 日志留档

```bash
adb -s $SN logcat -d -v time > evidence/logcat_<用例编号>.txt
```

## 3. 测试项

### T1 单次（ONCE）提醒准时触发

| 项 | 内容 |
| --- | --- |
| 编号 | T1 |
| 测试目标 | 待办设为单次提醒后，系统闹钟被正确登记，并在设定时刻准点弹出通知 |
| 前置条件 | 环境见第 1 节；USE_EXACT_ALARM / POST_NOTIFICATIONS 已授予；设备时间已核对；记录现有待办基线 |
| 操作步骤 | 1. 新建待办，提醒方式选「单次」，时间设为当前时间 + 2 分钟，保存。<br>2. 立即执行 2.1（拉库）与 2.2 查询、2.3 取闹钟快照，记录该待办的 reminderRepeat / reminderNextTriggerAt 与 REMINDER 登记项。<br>3. 锁屏静置，等待到点。<br>4. 到点后执行 2.4 查通知、2.3 再取一次闹钟快照。 |
| 通过标准 | 步骤 2 中 dumpsys alarm 出现该待办的 REMINDER 待发闹钟，触发时刻与 reminderNextTriggerAt 一致；到点 ±1 分钟内通知栏出现对应提醒，通知内容与待办标题一致；触发后该单次闹钟不再重复登记 |
| 结论 |  |

### T2 通知「稍后 10 分钟」snooze

| 项 | 内容 |
| --- | --- |
| 编号 | T2 |
| 测试目标 | 点通知上的「稍后 10 分钟」后约 10 分钟重新发通知，且不推进 nextTriggerAt（源码 ReminderScheduler.snooze 使用独立 STAGE_SNOOZE） |
| 前置条件 | T1 已走通且已收到通知；snooze 前记录基线：reminderNextTriggerAt 与 dumpsys alarm 中的 REMINDER 闹钟项 |
| 操作步骤 | 1. 从通知栏点「稍后 10 分钟」。<br>2. 立即执行 2.3，查找含 STAGE_SNOOZE 的待发闹钟；执行 2.2 复查 reminderNextTriggerAt。<br>3. 静置等待 10 分钟。<br>4. 再次执行 2.4 与 2.2。 |
| 通过标准 | 步骤 2 出现独立的 snooze 待发闹钟（tag 含 STAGE_SNOOZE），触发时刻约为点击时刻 + 10 分钟；本次点击**未**改写 reminderNextTriggerAt（与基线一致）；步骤 4 在点击后 10 分钟 ±1 分钟内重新收到同一待办的通知 |
| 结论 |  |

### T3 每周（WEEKLY）重复

| 项 | 内容 |
| --- | --- |
| 编号 | T3 |
| 测试目标 | 选任意星期几后 nextTriggerAt 落在下一个选中的星期几；跨天后按新一天重新计算 |
| 前置条件 | 记录当前系统日期、时间与星期；准备一条可反复修改的待办 |
| 操作步骤 | 1. 新建或编辑待办，提醒方式选「每周」，勾选若干星期几（至少含一个非当天的星期几），设定时间并保存。<br>2. 执行 2.2 记录 reminderRepeat / reminderWeekdays / reminderNextTriggerAt；执行 2.3 记录闹钟时刻。<br>3. 修改系统日期跨过一天（或跨过所选星期几），触发一次重排（见 2.6 的 TIME_SET 方式）。<br>4. 再次执行 2.2 与 2.3。 |
| 通过标准 | reminderRepeat 为 WEEKLY 且 reminderWeekdays 与勾选项一致；reminderNextTriggerAt 落在「下一个选中的星期几」的设定时刻上且不早于当前时间；跨天重排后仍落在所选星期几，星期几不偏移、时刻不变 |
| 结论 |  |

### T4 指定日期（DATE）提醒

| 项 | 内容 |
| --- | --- |
| 编号 | T4 |
| 测试目标 | 选未来日期后 nextTriggerAt 等于那天的时间；过期后不再重复 |
| 前置条件 | 设备时间正确；选定未来日期 D 与时刻 T |
| 操作步骤 | 1. 新建待办，提醒方式选「指定日期」，日期选 D、时间选 T，保存。<br>2. 执行 2.2 记录 reminderRepeat / reminderDateEpochDay / reminderNextTriggerAt；执行 2.3 记录闹钟时刻。<br>3. 等待，或按 2.6 把时间调到 D 当天的 T 时刻附近，观察是否触发。<br>4. 触发后再次执行 2.2 与 2.3，确认是否仍残留待发闹钟。 |
| 通过标准 | reminderDateEpochDay 对应所选日期 D，reminderNextTriggerAt 等于 D 当天 T 时刻；到点 ±1 分钟内触发一次通知；触发 / 过期后不再重复触发，且 dumpsys alarm 中不再有该待办的 REMINDER 待发闹钟 |
| 结论 |  |

### T5 清除 / 关闭提醒的撤销路径

| 项 | 内容 |
| --- | --- |
| 编号 | T5 |
| 测试目标 | 关闭开关或点「清除提醒」后，DB 中 reminderEnabled 变 NULL、系统待发 REMINDER 闹钟消失、已发出的通知被撤 |
| 前置条件 | 存在一条已登记提醒的待办；先记录基线：reminderEnabled 值、dumpsys alarm 中的 REMINDER 项、通知栏中的对应通知 |
| 操作步骤 | 1. 在编辑页关闭提醒开关并保存。<br>2. 执行 2.2 查 reminderEnabled；执行 2.3 查待发闹钟；执行 2.4 查通知。<br>3. 重新开启提醒并保存，再点「清除提醒」，重复步骤 2。<br>4. 对「通知已发出后再撤销」的场景，重复步骤 2 查通知是否被撤回。 |
| 通过标准 | reminderEnabled 变为 NULL；dumpsys alarm 中该待办的 com.lighttodo.app.action.REMINDER 待发闹钟消失；已发出的对应通知被撤销（2.4 输出中不再出现该通知记录） |
| 结论 |  |

### T6 进程被杀 / OEM 后台清理后的可靠性

| 项 | 内容 |
| --- | --- |
| 编号 | T6 |
| 测试目标 | 进程被系统杀死（OEM 后台清理）后，已登记的提醒仍能按时触发；对齐 2026-12-01 16:04 那次「闹钟根本没响」的疑似回归 |
| 前置条件 | 准备一条 5～10 分钟后触发的 ONCE 提醒；记录基线：应用 pid、dumpsys alarm 中的 REMINDER 闹钟项、reminderNextTriggerAt |
| 操作步骤 | 1. 按 2.5 执行 ps，记录应用 pid。<br>2. 杀死进程：从最近任务划掉、走 ColorOS 后台清理，或 `adb shell am kill com.lighttodo.app`。<br>3. 执行 2.5 的 exit-info 取 reason 与时间戳，ps 确认进程已不存在。<br>4. 执行 2.3，确认 REMINDER 闹钟是否仍在。<br>5. 静置到提醒时刻，执行 2.4 观察通知，并留档 logcat（2.7）。 |
| 通过标准 | exit-info 中出现 reason=13 (OTHER KILLS BY SYSTEM) 且其时间早于提醒时刻；进程被杀后 dumpsys alarm 中该 REMINDER 闹钟仍存在；到点 ±1 分钟内正常收到通知。若未收到则判为回归：必须附 exit-info 原文、杀进程前后 alarm 快照对比与 logcat |
| 结论 |  |

### T7 开机 / 改时间 / 覆盖安装后的重排

| 项 | 内容 |
| --- | --- |
| 编号 | T7 |
| 测试目标 | BootReceiver 收到 BOOT_COMPLETED / TIME_SET / TIMEZONE_CHANGED / MY_PACKAGE_REPLACED 后调用 ReminderScheduler.rescheduleAll，重排全部待发提醒 |
| 前置条件 | 存在至少一条跨时刻的待发提醒（如 WEEKLY 或 DATE）；记录重排前的 reminderNextTriggerAt 与 alarm 快照 |
| 操作步骤 | 1. 分别触发四种事件：`adb reboot`（BOOT_COMPLETED）、系统设置手动改时间（TIME_SET）、切换时区（TIMEZONE_CHANGED）、`adb install -r`（MY_PACKAGE_REPLACED）。<br>2. 每次事件后（开机需等系统启动完成）执行 2.2 与 2.3，记录重排结果。<br>3. 开机场景额外等待提醒时刻，验证是否真能触发。<br>4. 留档每次事件的 logcat（2.7）。 |
| 通过标准 | 四种事件后均观察到 rescheduleAll 的重排结果：dumpsys alarm 中重新出现全部待发 REMINDER 闹钟，时刻与 DB 中 reminderNextTriggerAt 一致且不早于当前时间；开机后原提醒仍能按时触发，不丢失、不重复 |
| 结论 |  |

## 4. 汇总

| 编号 | 测试项 | 结论 |
| --- | --- | --- |
| T1 | 单次（ONCE）提醒准时触发 |  |
| T2 | 「稍后 10 分钟」snooze（独立 STAGE_SNOOZE，不推进 nextTriggerAt） |  |
| T3 | 每周（WEEKLY）重复与跨天重算 |  |
| T4 | 指定日期（DATE）提醒与过期不重复 |  |
| T5 | 清除 / 关闭提醒的撤销路径 |  |
| T6 | 进程被杀 / OEM 后台清理后的可靠性（reason=13） |  |
| T7 | 开机 / 改时间 / 覆盖安装后的重排 |  |

## 5. 复验约定与留档

1. 结论栏取值仅限「未执行 / 通过 / 失败 / 未覆盖」；没跑到就填「未执行」，不填推测结果。
2. 每条用例至少留档：DB 查询输出、dumpsys alarm 快照（前后各一次）、dumpsys notification 输出、logcat 片段。
3. 判定失败时必须附原始输出，不用概括性描述替代证据。
4. 本清单不预置任何测量数据（时间戳、计数、耗时等），全部由复验者现场填写。
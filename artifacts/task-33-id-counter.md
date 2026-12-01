# task-33 修复自证：待办 id 不再复用

任务：`app/src/main/java/com/lighttodo/app/data/TodoRepository.kt` 原第 58 行
`id = (current.maxOfOrNull { it.id } ?: 0L) + 1L` 会复用被删条目的 id。
只用 ops 文件工具改（ops_edit_file），未跑 gradle / 未装 SDK / 未用 adb。

## 1. 改后代码与行号（改后文件共 352 行）

- `data/TodoRepository.kt:40-41` 新增 `idLock`（保护计数器读改写）
- `data/TodoRepository.kt:60-63` 新增理由注释，`id = nextId()`
- `data/TodoRepository.kt:239` `keyOf` 改用 `LIST_KEY_PREFIX` 常量拼接
- `data/TodoRepository.kt:241-261` 新增 `nextId()`：读计数器 → 与现有数据最大 id 取大 → +1 → commit 落盘
- `data/TodoRepository.kt:263-277` 新增 `maxExistingTodoId()`：扫描 `list_*` 与旧键 `items_json` 求最大 id
- `data/TodoRepository.kt:331-340` 新增常量 `LIST_KEY_PREFIX = "list_"`、`KEY_NEXT_ID = "next_todo_id"`

## 2. 计数器存在哪、进程被杀会不会回退

- 存放：`light_todo` 这份 SharedPreferences（与列表数据同一份，`PREFS_NAME = "light_todo"`），
  键 `next_todo_id`（Long），语义是「已发出的最大 id」。
- 落盘方式：`prefs.edit().putLong(KEY_NEXT_ID, next).commit()` —— 同步写盘。
  刻意不用 `apply()`：apply 是异步的，取号后进程立刻被杀时计数器可能还没落盘。
- 进程被杀/重启：`TodoRepository` 是单例，重启后会重新读 prefs，计数器不会回退。
- 双重保险：即使计数器丢失（清理数据之外的情况，例如被旧版本 prefs 覆盖），
  `nextId()` 每次都与 `maxExistingTodoId()` 取大，只从「现有数据事实」重新推导，
  不会发回已经用过的 id。

## 3. 为什么调用方不用改签名

- `TodoItem.id` 仍是 `val id: Long`（`data/TodoItem.kt:15`），全链路 Long 不变：
  `EditTodoActivity.EXTRA_TODO_ID`（getLongExtra）、`ReminderScheduler.requestCode(listId: Int, todoId: Long, advance: Boolean)`、
  `ReminderSettingsActivity.EXTRA_TODO_ID`、`ReminderReceiver.EXTRA_TODO_ID`、PendingIntent requestCode 全部按 Long 传。
- `add(listId, title, column)` 的签名与返回类型未动（仍不返回 id），唯一调用方
  `CardDetailActivity.kt:440` `mutate { repo.add(listId, text, selectedColumn) }` 不受影响。
- 返回值仍 > 0：`0L` 在这套代码里是「没有选中条目」的哨兵值
  （`ReminderSettingsActivity.kt:98` 判 `todoId > 0L`、`ReminderReceiver.kt:22` 判 `todoId <= 0L`），
  计数器从 max(现存最大 id, 0)+1 起步，永远 >= 1。
- 旧数据无需迁移：decode 仍读 `id` 键（`data/TodoRepository.kt:312`），老条目 id 原样保留。

## 4. 全仓「没有第二处生成 id」的自查证据

- `ops_grep("^\\s*id\\s*=", glob=app/src/main/java/**/*.kt)` 只有两处命中：
  `data/TodoRepository.kt:63`（新增，`nextId()`）与 `data/TodoRepository.kt:312`（decode 读盘，不是生成）。
- `ops_grep("nextId|UUID|randomUUID|nanoTime|AtomicLong|id ?= ?.*\\+ ?1")` 全仓只有旧的那一行（已被替换）。
- `ops_grep("TodoItem(", glob=**/*.kt)`：构造点只有 `data/TodoRepository.kt:62`（add）与 `:312`（decode）；
  `data/TodoItem.kt:14` 是声明本身。
- 修正：我最初把 `maxExistingTodoId()` 写成 `(key, value)` 两参解构 + `value is String` 过滤，
  虽然能编译，但解构里重名 `value` 对智能转换不友好，已改成按 key 过滤 + `mapNotNull { it as? String }`
  （计数器键是 Long 会被自然滤掉），并加中文注释说明为什么不用判类型。

## 5. 验证方式与局限（合规声明）

- 按硬约束没有跑 gradle、没有安装 SDK、没有用 adb，因此**这不是编译/运行验证**，是静态复读 + 算法模拟。
- 已用 ops_read_files 逐段复读改后文件（第 36-69、239-281、318-353 行），确认括号配对、缩进与 KDoc 完整。
- 算法模拟（TS 镜像 `nextId()` 取值逻辑）：
  1) list_1 = [id 1,2,3] → 新增得 4；
  2) 删掉 id 4 后再新增得 5（旧实现会给 4）；
  3) 模拟进程重启（只留持久化值与数据）后再新增得 6；
  4) 升级安装场景：老数据里 id 已到 9、计数器未写过 → 新增得 10（不会撞 1..9）。
- 未验证项：Kotlin 编译（无 SDK）、真机行为。

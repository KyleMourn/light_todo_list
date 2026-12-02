# 轻待办 LightTodo

> 把待办放到桌面上：不用打开 App，点一下圆圈就勾掉。

轻待办是一个 Android 桌面小组件待办应用，由**桌面卡片**和**配套 App**两部分组成。每张桌面卡片就是一份独立清单：卡片上直接勾选、改名、新建，改完 1-2 秒内落盘并同步回 App。App 首页只做卡片预览，点进去才进入这份清单的详情与外观设置。提醒到点走系统通知，在支持的系统上还能显示为状态栏流体云胶囊。

**最新版**：[v1.3.6 Release](https://github.com/KyleMourn/light_todo_list/releases/latest)（APK 见 Release 附件）· Android 8.0+（minSdk 26）

## 功能亮点

### 桌面卡片：待办就在眼前

- **一卡一清单**：桌面上可以放多张卡片，每张互不干扰；卡片有单栏、双栏两种版式。
- **点哪儿都有用**：点圆圈 = 勾选 / 取消，点文字 = 编辑这一条，点空白 = 新建，点行尾铃铛 = 设置这条的提醒，点标题 = 该卡片的外观设置。
- **随卡片大小自适应**：按实际尺寸算能放几行，超出时先扣一行放「还有 N 条…」，剩下的条目可以上下滚动查看，静止时不会露出半行。
- **跨天自动刷新**：每天零点后重画一次，卡片上的「今天 / 明天 / 已过期」不会停在昨天；已过期的定点提醒会标红。
- **深浅色与壁纸取色**：默认跟随系统深浅色，Android 12+ 可从壁纸取底色；也可以给每个实例单独指定背景色、正文色、已完成颜色、字号（11-20sp）和行距（0-12dp）。
- **行尾铃铛三态**：蓝色 = 离响铃还有 15 分钟以上，红色 = 15 分钟内，灰色 = 已响过或已关闭，一眼看出哪条快到了。

### 提醒：到点不遗漏

- 支持**一次性**、**指定日期**、**每周重复**，以及提前 N 分钟（含自定义提前量）。
- **送达方式可选**：系统通知栏 / 状态栏流体云胶囊 / 两者都有；系统不支持实时活动时自动退回普通通知，不会「选了流体云却一声不响」。
- 通知栏自带「稍后 10 分钟」和「完成」两个动作，不用打开 App 就能处理。
- 可自定义提醒铃声；一次性提醒响过即关闭，不会偷偷顺延到次日。
- 开机、改时间、改时区、覆盖安装后都会自动重排闹钟。

### 首页与清单详情

- **首页**是桌面卡片列表：显示卡片名、条数、前三条预览（双栏卡片左右各三条，已完成灰色加删除线），右侧用胶囊标注版式。
- **清单详情**里能做完整操作：点圆圈或整行切换完成（已完成自动沉底）、点文字编辑、点行尾铃铛设提醒、右滑完成、左滑删除、长按拖动排序。
- 单条编辑边打字边保存（400ms 防抖，离开页面再兜底提交），没有「保存」按钮。

### iOS 风格界面与交互

- 自绘的开关、单选、滑杆、滚轮选择器，分组卡片式设置页（inset grouped + 发丝线）。
- 跟手返回手势、底部 sheet、圆环式勾选动画，动效数值统一收在 docs/apple-ui-spec.md。

### 数据与可靠性

- Room（SQLite）持久化，旧版 SharedPreferences / JSON 数据在升级时自动迁移，迁移幂等。
- 待办 id 只增不减、不复用，提醒和通知都靠 id 定位，删掉再建不会撞车。
- 无账号、无网络请求、无广告，数据全部留在本机。

## 截图

> 截图取自 v1.1.0：液态玻璃已在 v1.2.0 移除，外观页也已按 iOS「设置」重做，这里只作历史对照。

| 首页（含类型标签） | 外观页（双栏预览） |
| --- | --- |
| ![首页](docs/screenshots/app-home.png) | ![外观](docs/screenshots/appearance-preview.png) |

| 桌面双栏卡片（液态玻璃） | 经典卡片玻璃底细节 |
| --- | --- |
| ![双栏玻璃](docs/screenshots/dual-glass.png) | ![玻璃细节](docs/screenshots/glass-card.png) |

## 使用说明

### 安装

1. 到 [Releases](https://github.com/KyleMourn/light_todo_list/releases) 下载最新 APK（app-debug.apk）。
2. 手机上允许「安装未知来源应用」后点击安装；或连接电脑执行 ~~~adb install -r app-debug.apk~~~。
3. 系统要求 Android 8.0 及以上。

### 添加桌面小组件

桌面长按空白处 → 小组件 → 找到「轻待办」→ 把预览拖到桌面。可以重复添加多张，建议先放一张单栏再试双栏，两种版式可以混用。

### 常用操作

| 位置 | 操作 | 结果 |
| --- | --- | --- |
| 桌面卡片 | 点圆圈 | 勾选 / 取消完成 |
| 桌面卡片 | 点文字 | 打开该条待办的编辑页 |
| 桌面卡片 | 点空白区域 | 新建待办并聚焦输入框 |
| 桌面卡片 | 点行尾铃铛 | 打开该条待办的提醒设置 |
| 桌面卡片 | 点标题 | 打开这张卡片的外观设置 |
| 桌面卡片 | 上下滑动 | 查看超出可视区的条目 |
| 首页 | 点某张卡片 | 进入该清单详情 |
| 清单详情 | 点圆圈 / 整行 | 切换完成，已完成沉底 |
| 清单详情 | 右滑 / 左滑 | 标记完成 / 删除 |
| 清单详情 | 长按拖动 | 调整顺序 |
| 外观设置 | 拖滑块、点色块、勾选 | 立即生效并刷新桌面卡片 |

### 权限说明

- **通知**（Android 13+ 需手动授予）：提醒到点弹通知。
- **闹钟和提醒 / 精确闹钟**：准点触发；未授权时会晚 0-3.5 分钟，提醒设置页会引导去授权。
- **电池优化白名单**（建议开启）：ColorOS 等系统会限制后台，桌面卡片重绘可能变慢。

### 设置提醒

在清单详情或桌面卡片上点行尾铃铛，进入该条待办的提醒设置：选时间、重复方式、提前量、铃声与送达方式。保存后立刻排入系统闹钟，卡片行尾的铃铛会按时间变色。

## 构建

要求 JDK 21、Gradle 8.7、Android SDK 36（compileSdk 36 / targetSdk 36 / minSdk 26）。仓库不提交 gradle wrapper，按下表设置环境变量即可复现构建：

~~~powershell
$root = '<项目根>'
$env:JAVA_HOME        = 'C:\Program Files\Android\openjdk\jdk-21.0.8'
$env:GRADLE_USER_HOME = "$root\.gradle-home"
$env:ANDROID_HOME     = "$root\.android-sdk"
& "$root\.tools\gradle-8.7in\gradle.bat" -p $root :app:assembleDebug --console=plain
# 产物：appuild\outputspk\debugpp-debug.apk
~~~

也可以用 Android Studio：Open 选项目根目录 → Sync → Run（首次会自动补齐 wrapper），或命令行执行 ~~~gradle wrapper --gradle-version 8.7~~~。项目路径含中文时，gradle.properties 里的 android.overridePathCheck=true 是必需的（AGP 默认拦截非 ASCII 路径）。

## 版本记录

| 版本 | 主要内容 |
| --- | --- |
| v1.3.6 | 桌面卡片行尾由文字改成铃铛图标，点它直达这条待办的提醒页 |
| v1.3.5 | 卡片行铃铛三态：蓝（15 分钟外）/ 红（15 分钟内）/ 灰（已响过） |
| v1.3.4 | 提醒送达方式可选通知栏 / 流体云 / 两者都有；一次性提醒响后不再顺延 |
| v1.3.3 | 存储层换 Room；首页卡片行预览；卡片背景页与壁纸取色联动收口 |
| v1.3.2 | 跨天自动刷新；定点提醒逾期标红 |
| v1.3.1 | 修双栏视口只排得下两行、行距与字距 |
| v1.3.0 | 跟随系统深浅色，Android 12+ 壁纸取色 |
| v1.2.0 | 按 iOS「设置」重做外观页；提醒全链路；移除液态玻璃 |
| v1.1.0 | 液态玻璃卡片版式（v1.2.0 已移除，仅存档） |

各版本的构建环境与真机验证记录见文末「测试环境与验证记录」。

## 项目结构

~~~
app/src/main/java/com/lighttodo/app/
  MainActivity.kt               首页：桌面卡片列表（标题 / 条数 / 前三条预览）
  CardDetailActivity.kt         单张卡片的清单页：增删改、滑动、拖动排序、外观入口
  EditTodoActivity.kt           单条待办编辑（400ms 防抖自动保存）
  WidgetSettingsActivity.kt     外观设置：字号 / 行距 / 颜色 / 标题 / 深浅色 / 壁纸
  ReminderSettingsActivity.kt   提醒设置：时间 / 重复 / 提前量 / 铃声 / 送达方式
  data/                         TodoItem / TodoEntity / TodoDao / TodoDatabase / TodoRepository / Reminder
  widget/                       RemoteViews 渲染、卡片度量、单栏与双栏 Receiver、每日刷新、铃铛位图
  reminder/                     提醒调度、到点广播、通知（通知栏 + 流体云）、开机重排、铃铛配色
  ui/                           自绘 iOS 控件（开关 / 单选 / 滑杆 / 滚轮 / 返回手势 / sheet）
  util/AppLog.kt                全项目唯一日志出口
app/src/main/res/               layout / xml（小组件信息）/ values / drawable
docs/                           Apple 风规格、提醒接口契约、真机测试计划、截图
~~~

## 设计取舍与已知限制

| 项 | 做法 | 原因 |
| --- | --- | --- |
| 一卡一清单 | 一个桌面卡片 = 一份清单，不做清单切换 | 点击落点简单，不需要额外的清单选择器 |
| 刷新 | 数据变更时刷新；每日零点后统一重画（updatePeriodMillis=0） | 省电；系统轮询最短 30 分钟，不保证准时 |
| 配色 | 默认跟随系统深浅色，可选壁纸取色；每个实例可单独改字号/行距/颜色 | 深浅壁纸都读得清，同时保留个性化 |
| 存储 | Room（SQLite），对外仍只有一个 TodoRepository | 事务与迁移更稳，调用点不用改 |
| 列表 | 适配器交出全部条目，滚动交给桌面宿主；视口高度对齐整行 | 静止时不露半行，滚动能看全部 |
| 发布 | 只出 debug APK，不做签名与商店素材 | 个人自用验证版 |

已知限制：

- ColorOS 等桌面会把小组件重绘节流几十秒：数据其实已经落盘，只是卡片重画慢；重启或重装后首次绑定是即时的。
- 没授予「闹钟和提醒」时，提醒可能晚 0-3.5 分钟。
- 双栏卡片升级后若出现右栏圆圈与铃铛错位，删掉卡片重新添加即可（桌面复用了升级前的行视图）。
- 流体云胶囊依赖系统支持（实测 CPH2747 / ColorOS 16 可用）；系统不允许实时活动时自动退回普通通知。


## 测试环境与验证记录

> 以下保留各版本的构建环境与真机验证记录，供复盘查证；日常使用不需要阅读。


### 二、环境要求（本次实际验证过的组合）

| 组件 | 版本 / 路径 |
|---|---|
| JDK | 21.0.8（Android Studio 自带 JBR 是 JDK 25，Gradle 8.7 不兼容） |
| Gradle | 8.7（`gradle.bat`，非 wrapper） |
| AGP / Kotlin | 8.5.2 / 1.9.24 |
| Android SDK Platform | 34（首次构建由 AGP 自动下载） |
| Build-Tools | 34.0.0 |
| 运行环境 | 模拟器 API 37（google_apis_playstore x86_64） |

需要用到的环境变量：

```powershell
$env:JAVA_HOME      = 'C:\Program Files\Android\openjdk\jdk-21.0.8'
$env:GRADLE_USER_HOME = '<项目根>\.gradle-home'     # 避免写系统盘 .gradle
$env:ANDROID_HOME   = '<项目根>\.android-sdk'        # 只放 licenses + platform-tools，platform/build-tools 由 AGP 下载
$env:ANDROID_USER_HOME = '<项目根>\.android'         # emulator/AVD 数据
```

> 项目路径含中文时，`gradle.properties` 里的 `android.overridePathCheck=true` 是必需的（AGP 默认直接拦截非 ASCII 路径）。


### 三、构建与运行

命令行构建（已验证通过）：

```powershell
$root = '<项目根>'
$env:JAVA_HOME = 'C:\Program Files\Android\openjdk\jdk-21.0.8'
$env:GRADLE_USER_HOME = "$root\.gradle-home"
$env:ANDROID_HOME = "$root\.android-sdk"
& "$root\.tools\gradle-8.7\bin\gradle.bat" -p $root :app:assembleDebug --console=plain
# 产物：app\build\outputs\apk\debug\app-debug.apk
```

安装与添加小组件：

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.lighttodo.app/.MainActivity
# 桌面长按空白处 → 小组件 → 轻待办 → 长按预览拖到桌面
```

Android Studio 路线：**Open** 选项目根目录 → Sync → Run。仓库没有提交 `gradle/wrapper/`，Android Studio 会自动补齐，或命令行执行 `gradle wrapper --gradle-version 8.7`。


### 四、验收清单（真机实测结果）

测试机型：OnePlus CPH2747（Android 16 / ColorOS 16，1272×2772）。模拟器 API 37 上也跑过同样流程。

- [x] App 启动显示空状态（模拟器与真机均验证）
- [x] 添加 3 条待办 → 列表出现，未完成排在上面
- [x] 桌面小组件显示这些待办，按「未完成在前、已完成沉底」排序
- [x] 点小组件里某一条 → 数据落盘（`run-as` 读 `shared_prefs/light_todo.xml` 确认 `done` 翻转）
- [x] 在 App 内勾选 → 小组件数据同步（真机）
- [x] 点小组件卡片空白处（含隐藏标题后的底部区域）→ 拉起 App 且输入框聚焦（模拟器验证；真机进入的是同一入口）
- [x] 从最近任务划掉 App 再打开 → 数据还在
- [x] 重启手机 → 小组件仍显示真实内容且可点（真机 adb reboot 验证，无占位、无需先打开 App）
- [x] 在 App 内删除 → 小组件同步（代码路径与勾选一致，未单独回归）
- [x] 每个实例独立外观：两组实例分别设成「20sp / 行距 12dp / 隐藏标题 / 深色」与「13sp / 行距 4dp / 显示标题」，互不影响（真机 #16 / #17 验证）
- [x] 调字号 / 行距 / 颜色 / 隐藏标题 → 保存后桌面即时生效，并写入 `shared_prefs/light_todo_widget_cfg.xml`（`cfg_<id>`）
- [x] 隐藏标题后点卡片下部空白区域 → 仍能拉起 App 新建（真机 #16 验证；点击目标是卡片正文，不再依赖底部入口行）
- [x] 点未隐藏的标题「待办清单」→ 直达该实例的外观设置页（真机 #17 验证）
- [x] 一卡一清单：卡片 #16 与 #17 内容互相独立（#16 有 5 条、#17 为空）
- [x] App 首页 = 卡片列表（标题/条数/前三条预览，已完成灰色+删除线），点卡片进详情；详情里能增删改 + 进「外观」
- [x] 小组件点圆圈 → 只切换完成；点文字 → 打开该条待办的编辑页
- [x] 编辑页改字后自动保存并刷新卡片（真机把一条改成 "2024"，桌面 1–2 秒内同步）
- [x] 外观设置改成即时生效：拖完滑块 / 点色块 / 勾选标题就应用，无需点保存
- [ ] 拉伸到 2×2 → 未完成自动验证（ColorOS 的缩放把手用 adb 拖拽没命中，需手动拖一次）；代码已按 `LocalSize` 自适应，`minResizeWidth/Height` 已放到 110dp 允许 2×2
- [ ] 4×2 → 4×3 / 4×4 拉伸后字号不变 → 同上，需手动拖一次确认
- [x] 提醒 ONCE 到点准时弹通知（真机 CPH2747，通知 `when` 与 DB `reminderNextTriggerAt` 完全相等，见四之二十三）
- [x] 提醒 ONCE 触发后自动关闭（v1.3.4 已修：`ReminderReceiver.advanceNext` 对 ONCE 直接置 `enabled=false`，真机两次触发后 DB 实测 `reminderEnabled` 1→0，见四之二十四第 3 节）
- [x] 提醒 snooze 登记独立闹钟且不推进下一次时刻（真机两次复现；10 分钟后重发因外部覆盖安装未覆盖）
- [x] 提醒 WEEKLY 到点触发并顺延 +7 天（真机 12-02 08:40 → 12-09 08:40）
- [x] 撤销提醒（关开关 / 清空提醒列）都会取消在册闹钟并清空下一次时刻（真机差分验证）

> 真机上发现的**刷新延迟**：点小组件后数据立即落盘，Glance 也会用新数据重新渲染并 `updateAppWidget`（logcat 可见 `updateAppWidgetIds`），但 ColorOS 桌面会延迟几十秒才重绘。模拟器上延迟 1–3 秒。这不是数据或渲染问题，是 OEM 桌面的小组件刷新节流；重启/重装后首次绑定是即时的。


#### 四之一、小组件尺寸适配（已修）

- 原来固定 `MAX_ITEMS = 5` 行，在真机 4×2（实际约 110–130dp 高）上会把最后一行裁掉。
- 改为按 `LocalSize` 动态算行数，并把 `sizeMode` 覆盖成 `SizeMode.Exact`——默认的 `SizeMode.Single` 只会给出最小尺寸（110dp），行数会算少。
- 行高 26dp、标题栏+底部入口 72dp 为估算值；超出部分显示「还有 N 条…」。


#### 四之三、一卡一清单（每张桌面卡片各自独立）

- 数据按卡片隔离：一个桌面小组件实例（appWidgetId）就是一个清单，存储键 `list_<appWidgetId>`。
- 旧版本那份全局列表（`items_json`）会在首次运行时自动迁移到第一个实例，迁移后删掉旧键。
- **App 首页**：列出桌面上所有「轻待办」卡片，每行显示 `卡片 #id`、`N 条待办 · M 条未完成`、前三条待办（已完成与未完成混排，已完成灰色+删除线；双栏卡片是左右两栏各取三条，见四之二十）；点进去才是这张卡的待办编辑与「外观」入口。
- **卡片详情页**：点圆圈或整行切换完成/取消完成（已完成沉底）、点文字进单条编辑、点右侧铃铛进这条待办的提醒设置（没设提醒时不显示铃铛）、右滑切换完成、左滑删除、长按拖动排序、顶部「外观」进该实例的配色/字号设置。
- **小组件上的点击**：圆圈只负责完成/取消；点文字打开这条待办的编辑页；点空白处新建。
- 每条写操作（新增/勾选/改名/删除/改外观）完成后立刻刷新对应那张卡片，不再有「保存」按钮；单条编辑是 400ms 防抖自动保存，离开页面时再兜底提交一次。
- 刷新链路：`WidgetUpdater.refreshNow(context, listId)` 先按 id 精确更新，再 `updateAll` 兜底一遍；小组件回调里 await，避免广播返回后进程被回收丢刷新。

#### 四之三、外观设置（per-instance）

每个小组件实例有独立的配置，存在 `light_todo_widget_cfg` 里，键是 `cfg_<appWidgetId>`：

| 项 | 范围 / 取值 | 默认 |
|---|---|---|
| 字号 | 11–20sp，步进 1 | 13sp |
| 行间距 | 0–12dp，步进 1 | 4dp |
| 正文颜色 | 12 色预设 + HEX 输入（6/8 位） | `#FFE6E6EC` |
| 已完成颜色 | 同上 | `#FF9C9CA8` |
| 卡片背景色 | 同上 | `#FF23232A` |
| 顶部标题 | 显示 / 隐藏 | 显示 |

入口有两个：

1. **App 内主入口**：标题下的「小组件外观设置 ›」→ 实例列表（显示每个实例当前字号/行距/标题状态）→ 点某个实例进编辑页。ColorOS 长按小组件只会弹系统菜单，插不了自定义项，所以主入口放在 App 里。
2. **小组件次入口**：点标题「待办清单」（标题未隐藏时生效）直接进当前实例的编辑页。

编辑页里拖完滑块 / 点色块 / 勾选标题就立即落盘并刷新这张卡片（不需要点保存）；删除实例时 `onDeleted` 会删掉对应 `cfg_<id>`。

适配细节：

- 行数按 `LocalSize` 实时算（`(高 - chrome) / 行高`），行高 = `字号 × 1.45 + 行距`，不写死条数。
- 字号只来自配置，不随尺寸二次缩放——所以拉伸到 4×3 / 4×4 时字号不会变，只是条数变多。
- 有溢出时先扣一行给「还有 N 条…」，避免贴底被裁。
- 2×2 也能放下至少 1 条；不再保留固定「＋新建待办」行，点卡片任意空白处即可新建。


#### 四之四、显示密度与返回栈（v3）

一、密度
- 行高系数从 1.45 降到 **1.2**：`rowHeightDp = fontSizeSp * 1.2 + rowSpacingDp`，同样高度多放 1–2 行。
- 卡片外边距全部移到子视图内部（标题 8dp、列表左右 6dp），**卡片最顶/最底/左右边缘都落在可点击区域上**，没有点不到的死区。
- 标题行贴卡片顶边、**右对齐**（`gravity=end`），`＋` 在最右侧；标题只占 `fontSizeSp * 1.25 + 2dp`。
- 隐藏标题时改用 `layout/widget_card_notitle.xml`：顶部只留 **8dp** 的点击带（点它进卡片界面），内容整体上移。
- `targetCellWidth` 改为 2，避免 4 格默认尺寸被桌面缩放到 2 格时整体位移/缩放。

二、点击分区
| 位置 | 动作 |
|---|---|
| 标题行 / 隐藏时的 8dp 顶带 | 进该卡片详情页 |
| 每行圆圈 | 切换完成状态 |
| 每行文字 | 编辑这一条 |
| 列表空白（含卡片最底部） | 进详情页并聚焦输入框 |
| 标题右侧 `＋` | 同上 |

三、返回栈
从桌面卡片直接进入的页面，会先用 `startActivities` 补出「首页 → 卡片详情」两层，再压目标页：

```
桌面 → 卡片详情 → 编辑待办     返回：编辑 → 卡片详情 → 首页 → 桌面
桌面 → 卡片详情                返回：卡片详情 → 首页 → 桌面
```

之前是 `FLAG_ACTIVITY_NEW_TASK` 单发，App 没在运行时目标页会成为根页面，一按返回就退回桌面；现在不会。

#### 四之四、ListView 方案（v4）

- 卡片内用 `ListView` 滚动（`RemoteViewsService` + `RemoteViewsFactory`，见 `widget/TodoWidgetService.kt`），行布局 `res/layout/widget_row.xml`。
- 行内点击必须 `setPendingIntentTemplate` + `setOnClickFillInIntent`，模板 PendingIntent 必须带 `FLAG_MUTABLE`；**绝不能**对 ListView 调 `setOnClickPendingIntent`，否则桌面直接显示「载入窗口小部件时出现问题」（logcat: `Don't call setOnClickListener for an AdapterView`）。
- 点击分区：圆圈=勾选、文字=编辑、行内其余区域=新建（由 fillInIntent 的 `item_action=add` 承担）。
- 排序：`sortForDisplay(items, newestFirst)`，顺序为「置顶 → 未完成 → 最后修改时间（正/倒序）→ id」；`updatedAt` 在改文字/勾选时刷新，新建取创建时间。
- 置顶：App 卡片详情页每行的 ☆/★。
- 已知限制：刷新列表后 ListView 会保留上次滚动位置，新排序的头部可能被滚出视口，需手动上滑。

#### 四之五、v5：动作排序、图钉、预览图、液态玻璃

- 排序补了 `movedAt`：勾选/取消完成时写入当前时间，`sortForDisplay` 在「置顶 → 未完成/已完成」之后先比 `movedAt` 倒序。效果：刚取消完成 → 未完成组第一条；刚完成 → 已完成组第一条，且不受「最新/最早在前」开关影响。
- 置顶图标从 ★/☆ 换成矢量图钉（`res/drawable/ic_pin_on.xml`、`ic_pin_off.xml`）。
- 标题左边距 `TITLE_PADDING_START_DP = 14f`（代码里 `setViewPadding`，改 XML 不生效）。
- 小组件选择器预览：`todo_widget_info.xml` 的 `previewLayout` 指向 `res/layout/widget_preview.xml`，长按桌面 → 卡片 → 轻待办可看到示意内容。
- 液态玻璃：外观页勾选「液态玻璃效果」，卡片改用 `res/drawable/widget_bg_glass.xml`（半透明深底 + 顶部高光渐变 + 1dp 亮边）。RemoteViews 拿不到壁纸像素，没有真正的背景模糊，这是可行的近似；需要更强可读性就关掉它用纯色底。

#### 四之六、v6：名称统一、显示已完成、界面改版

- 「卡片名称」与「小组件顶部标题」合并为一个字段 `cardName`：App 首页卡片标题、详情页标题、小组件顶部都用它，留空则回退「卡片 #id」。旧配置里的 `headerTitle` 仍会读入（优先 `cardName`，为空时用 `headerTitle`），写盘时两者同值，兼容老数据。
- 改名入口：卡片详情页**长按标题**弹「卡片名称」对话框；外观页不再有名称输入框。
- 新增「显示已完成的待办」开关：关掉后小组件只列未完成项（App 详情页仍显示全部），配置键 `showDone`。
- 外观页改版：顶栏「← 外观 · 卡片名 · 改动即时生效」，预览放进深色底托（玻璃效果可辨），勾选项依次为「隐藏顶部「卡片名」标题」「显示已完成的待办」「液态玻璃效果」。
- 卡片详情页改版：返回箭头 + 卡片名 + 「外观」胶囊按钮；输入框圆角 + 「添加」胶囊；每行是圆角卡片（圆圈 / 文字 / 图钉 / 删除）。

#### 四之七、v7：外观页交互修正

- 行间距滑杆现在会实时刷新预览（`refreshPreview()` 里 `preview.setLineSpacing(dp(rowSpacingDp), 1f)`）；此前 onChange 只改配置不重绘。
- 颜色选择改为「只用色块」：去掉 HEX 输入框，选中色块加 `3dp` 品牌色描边环并放大约 1.12×，未选中是 1dp 半透明白边。
- 背景色支持透明：色板新增「透明」「半透明白」两项；另有「背景透明度」滑杆（0–100%，写回 alpha 通道）。开启液态玻璃时颜色/透明度被玻璃底覆盖，需先关玻璃。
- 「完成」按钮已删除——每次改动（滑杆、色块、开关、单选）立即写盘并刷新卡片。
- 小组件文字尺寸单位由 sp 改为 dp，避免系统字体缩放参与；字号仍只来自卡片配置。

#### 四之八、v8：拖拽排序、沉底开关、粗体、长文本

- **长文本不再省略号**：`widget_row.xml` 里的 label 去掉 `maxLines=1` / `ellipsize="end"`，改为自动换行、完整显示；圆圈随首行顶部对齐（`gravity=top` + 2dp padding）。
  - 原本想做「行内横向滑动」，实测**不可行**：`RemoteViews` 只接受带 `@RemoteView` 的 View，`HorizontalScrollView` 不在其中，放进集合行后桌面会把整行回退成「无法添加微件」（logcat：`AppWidgetHostView: getErrorView … RemoteCollectionItemsAdapter.getView`）。因此改用换行展示，超过卡片高度时上下滚动列表查看；点文字仍可进编辑页看全文。
- **详情页拖拽排序**：`CardDetailActivity` 从 `ScrollView + LinearLayout` 改为 `RecyclerView + ItemTouchHelper`。长按任意行（圆圈/文字/图钉/删除都行）开始拖动，上下拖动换位，松手写盘。
  - 新增 `TodoItem.order`（Long，0 表示「没手动排过」）与 `TodoRepository.applyOrder(listId, orderedIds, unpinId)`，order 按 `(index+1)*1000` 重排。
  - 拖动的是置顶项时，落盘会把该条 `pinned` 一并置 false —— 拖到哪儿就留在哪儿，不会被置顶规则再顶回顶部。
  - `sortForDisplay` 新顺序：置顶 → （可选）已完成沉底 → 手动 order → `movedAt` 倒序 → 最新/最早 → id。
- **「已完成的待办沉到底部」开关**（配置键 `sinkDone`，默认开）：关掉后已完成项按 order 留在原位，不再被压到末尾。
- **「文字加粗」开关**（配置键 `bold`，默认关）：行文字与顶部标题都加粗。`RemoteViews` 没有 `setTextViewTextStyle`（编译期直接 unresolved），改用 `SpannableString` + `StyleSpan(Typeface.BOLD)`。
- **色板描边不再被裁**：色块容器左右各留 6dp 内边距，外层 `HorizontalScrollView` 设 `clipToPadding=false`，选中第一个色块时 3dp 描边环完整可见。
  - 顺带修掉一个逻辑坑：文字颜色/已完成颜色的色板不再提供「全透明」色块（之前选中它会让文字直接看不见），卡片背景色仍保留透明选项。
- 外观页字号标签恢复 `sp` 后缀（`字号：17sp`）。


#### 四之九、v9：下沉/上浮动画与点击延迟

- **详情页动画**：`CardDetailActivity` 的 `submit()` 由 `notifyDataSetChanged()` 改为 `DiffUtil` 派发更新（`areItemsTheSame` 比 id、`areContentsTheSame` 比整个 `TodoItem`），配合 `RowItemAnimator : DefaultItemAnimator`（`supportsChangeAnimations = true`），勾选后该行先变更样式、再以位移滑到「已完成」区，取消勾选反向回弹；`animMs = 0` 时直接 `itemAnimator = null`，瞬间到位。
  - 时长由 `WidgetConfig.animMs` 决定（0–600ms，默认 220），四个时长（add/remove/move/change）统一取值，才会「位移 + 淡入」同时变快变慢。
- **外观页新增「动画」滑杆**（`animMs`，0 显示「动画：关闭」）：写在字号/行间距之下，松手即写盘并刷新卡片。
- **卡片动画**：RemoteViews 做不到逐行动画，改为整卡淡入——`WidgetRenderer.render(context, id, fadeMs)` 在 `SDK >= 31` 且 `fadeMs > 0` 时先 `setFloat(R.id.card_root, "setAlpha", 0.45f)` 再下发，随后按 `[0.66, 0.84, 1.0]` 分三步补发（每步 `max(fadeMs/4, 24)` ms）。低于 Android 12 或 `animMs = 0` 自动退化为即时重排。
  - 代价：`animMs > 0` 时桌面会多次重绑集合（实测 220ms 时在 +71/+129/+188ms 各一次），也就是「淡入」本身；如果 OEM 桌面吞掉这些帧，效果会退化成「直接出现」，数据与顺序仍正确。
- **点击延迟测量**：新增 `LightTodoPerf` 日志（`toggleAsync` 写盘段 + dispatch 段；`TodoViewsFactory.onDataSetChanged` 的 `sinceToggle`）。
  - 实测（OnePlus CPH2747 / ColorOS，卡片 20）：`write` 1–8ms、`dispatch` 2–9ms，点击后约 11ms 桌面就开始重新绑定集合 → **延迟不在落盘，而在桌面重排/重绘**。
  - 隐藏标题、`animMs=0` 时最省：`write` 0–1ms、`dispatch` 3ms、集合只重绑一次（`sinceToggle=1–2ms`）。
  - 连续快速点 5 次：5 次 toggle 全部落盘，最终状态为奇数次翻转（不丢事件、不串行阻塞）。
- 取舍：**没有做乐观更新**（先改 UI 再等写盘），避免「界面显示已完成但实际没写进去」的不一致；优化集中在减少不必要重绘（`refreshRows` 只 notify 集合）与把耗时分段量化。


#### 四之十、v10：双栏卡片、改名弹窗、详情页提示

- **锁屏卡片**：Android 5.0 起系统移除了第三方应用往锁屏添加 AppWidget 的公开 API（`AppWidgetHost` 只有一个，锁屏由系统/厂商自己托管），因此「锁屏放卡片」无法实现；2×1 尺寸也因此没有补做（桌面端可把经典卡片手动缩到 2×1）。
- **双栏卡片**：新增第二个 Provider「轻待办 · 双栏」（`DualWidgetReceiver` + `todo_widget_info_dual.xml`，最小 4×2），经典 Provider 的 label 改为「轻待办 · 经典」。
  - `TodoItem.column`（0 左 / 1 右）+ `WidgetConfig.dual/leftTitle/rightTitle`；两栏各一套 `TodoViewsFactory`（`adapterIntent` 的 data URI 带 `?column=N`），集合各用 `rows_left` / `rows_right`，`refreshRows` 双栏时同时 notify 两个 id。
  - App 详情页顶部出现「左栏 / 右栏」胶囊（仅双栏卡片显示），在哪个栏的输入框添加，条目就归到哪一栏。
  - 踩坑：`widget_dual.xml` 中缝原来用裸 `<View>`，桌面报 `InflateException: Class not allowed to be inflated android.view.View` → 换成同样式的 `TextView` 即可；RemoteViews 的白名单比想象中更窄。
  - 双栏预览图单独做了 `widget_preview_dual.xml`（左右两列 + 中缝示意图），添加卡片时第 2 页不再是经典样式的截图。
- **详情页标题提示**：标题右侧 10sp 次要色小字「长按标题可修改卡片名称」；标题过长时自身 `ellipsize=end`，不会挤掉提示。
- **改名弹窗改自绘**：不再用系统 `AlertDialog`，换成 `dialog_rename_card.xml`（白底 20dp 圆角 + 圆角输入框 + 品牌色「保存」胶囊 + 文字「取消」），说明行按 `listId` 动态格式化为「留空则显示「卡片 #25」」。
- 工程教训：**不要用 PowerShell 做源码文本替换**。本轮 `(Get-Content -Raw).Replace(...) | Set-Content -Encoding utf8` 把 `WidgetRenderer.kt` 的 UTF-8 中文按 GBK 读坏，注释变乱码、换行被吞、注释与代码拼行，`Class not allowed` 之外的编译错误一堆；由于仓库没有 git，只能整文件重写。以后一律用 edit/write 工具改源码。


#### 四之十一、v10.1

1. 首页支持双栏卡片：`MainActivity.listIds()` 同时取 `TodoWidgetReceiver` 与 `DualWidgetReceiver` 的 appWidgetId（`distinct().sorted()`），每张卡片右侧用胶囊标注类型（经典 / 双栏，`bg_type_chip.xml`）。
2. 外观页预览支持双栏：`WidgetSettingsActivity` 的预览由单个 TextView 改为「左列 + 中缝 + 右列」结构，`config.dual` 为真时展示两列各自的「栏名 + 示例条目」。
3. 双栏卡片每栏都有自己的入口：点栏内「+」、栏内空白（空态铺满整栏）、或任意一条待办，都会带上 `EXTRA_COLUMN` 进入 `CardDetailActivity`，详情页自动选中对应栏。
4. 栏名可改：详情页「左栏 / 右栏」胶囊长按 → 与改卡片名同一套圆角弹窗（标题为「修改栏名称」）；RemoteViews 不支持长按，所以桌面卡片上没有长按入口，改名请在 App 内完成。
5. 圆圈与热区放大：详情页圆圈 24sp + 最小 44×40dp + 8dp 内边距；桌面行圆圈在字号基础上 +5dp 并加左右内边距，点起来更容易命中。
6. 踩坑：给「包着 AdapterView 的容器」设 `setOnClickPendingIntent` 会让整份 RemoteViews 的点击失效（视觉上仍能显示，因为行视图由 RemoteViewsService 单独刷新）；栏内空白入口应交给叶子控件（标题、加号、空态）承担。

#### 四之十二、v1.1.0（versionCode 2）

1. 多行待办不再被裁：`widget_row.xml` 的 `label` 去掉 `includeFontPadding="false"` 并加 1dp 底部内边距，圆点是单行所以保留该属性用于对齐。
2. 液态玻璃重写为 Apple Liquid Glass 风格（`widget_bg_glass.xml`，22dp 圆角五层）：暗底 + 冷白磨砂 + 顶部镜面高光 + 底部渐暗 + 1dp 亮边。原来的 16dp 圆角、单层半透明白已废弃。
3. 玻璃卡片内容内缩：`WidgetRenderer` 里玻璃时标题行左右 +4dp、顶部 +6dp，列表左右 +4dp、底部 +12dp；双栏的左右栏各自内缩（左 10/8/2、右 6/8/8，底部 12dp）。这样最后一行停在圆角上方的留白里，不再压到卡片边缘。
4. 踩坑记录：`RemoteViews` 只能反射调用带 `@RemotableViewMethod` 的方法。用 `setBoolean(R.id.rows, "setClipToPadding", false)` 会让**整份** RemoteViews 应用失败，桌面直接显示「载入窗口小部件时出现问题」；列表的裁切行为只能靠布局里的 `android:clipToPadding` 决定。
5. 教训：`<item>` 的 `android:top/bottom` 不接受百分比（AAPT 报 `'55%' is incompatible with attribute bottom (attr) dimension`），分层只能靠渐变自身的衰减。


#### 四之十三、提醒上岛与流体云（CPH2747 / ColorOS 16 实测）

完整证据见 `artifacts/fluid-cloud-chip-findings.md`，代码侧结论见 `docs/reminder-interfaces.md`。要点：

1. 提升开关是 extras `android.requestPromotedOngoing=true`（`Build.VERSION.SDK_INT >= 36` 时下发）：系统才会加 `FLAG_PROMOTED_ONGOING`、在 SystemUI 建 `LiveAlertModel`，状态栏才出现胶囊。
2. 别下发 `android.colorized=true`：同一台机器上它会让 `PROMOTED_ONGOING` 标记与 `LiveAlertModel` 条目一起消失，胶囊完全不出现；网上「Android 16 GA 只认 colorized」对 ColorOS 16 不成立。也别拿 `setRequestPromotedOngoing` 方法是否存在来判平台——本机 framework.jar 里就有，反射探测为 true，与提升模型无关。
3. 胶囊只显示一行约 7 个字：`setShortCriticalText(shortCriticalText(title))` 裁到 7 字补「…」。长标题会被系统做成横向滚动跑马灯，单帧截图像乱码且胶囊间歇不可见。

调试坑：`ReminderReceiver` 是 `exported="false"`，shell 发的 `am broadcast` 会在 enqueue 阶段被丢弃（`am` 仍打印 `Broadcast completed: result=0`），重排闹钟要用 `am start`；判断胶囊是否出现只能靠状态栏截图，`showPrimaryOngoingActivityChip` 一直是 `false` 却真有胶囊。


#### 四之十四、v1.2.0（versionCode 3）

1. **删除液态玻璃**：`widget_bg_glass.xml` 与配置 / 渲染分支一并移除，外观页不再有该开关（四之十二第 2 条仅作历史记录）。
2. **外观页按 iOS「设置」重做**：inset grouped 分组卡片、小节标题左边缘 32dp、1px 发丝线；自绘 `IosSwitch` / `IosRadioButton` / `IosSlider` / `IosPicker`，数值口径见 `docs/apple-ui-spec.md`。
3. **提醒**：数据层 + 调度 + 通知 + 设置页全链路；卡片行尾显示提醒摘要，到点通知在 Android 16+ 上岛。
4. **预览与卡片同源**：尺寸 / 字号 / 行高 / 视口系数全部取自 `widget/CardStyle.kt`；预览的「外框显示尺寸」与「测量尺寸」拆成两个函数（外框可夹紧、测量必须用桌面真值，修 task-17 A-4）。
5. **依赖瘦身**：移除 `androidx.glance:glance-appwidget` 与 `androidx.compose.runtime` —— 运行时一直走 RemoteViews，全仓已无 Glance / Compose 导入。


#### 四之十五、v1.3.0（versionCode 4）

1. **小组件跟随系统深浅色**：新增 `widget/WidgetPalette.kt` 作为卡片取色的唯一入口 —— 优先级是「用户自定义色 > `values` / `values-night` 令牌色 > 可选壁纸底色」。桌面渲染、列表项（`TodoWidgetService`）与 App 内预览三处共用，不再各自去读 `config.textColor`。
2. **Android 12+ 壁纸取色**：用 `WallpaperManager.getWallpaperColors(FLAG_SYSTEM)` 的主色，按 `WALLPAPER_TINT_RATIO = 0.18` 掺进底色，只动底色不动文字；掺完做一次亮度差校验（小于 0.30 就放弃壁纸色）。取不到壁纸色（低版本 / 壁纸色为空 / ROM 不给）时静默回落到令牌色。不引入 Material You 依赖。
3. **配置迁移**：`WidgetConfig` 新增 `useSystemColors`（默认 true）与 `useWallpaperColor`。老实例没有这两个键 → 升级后自动跟随系统（刻意的行为变更）；用户点过任一色块即置 false，之后不再被系统切换覆盖。
4. **切深浅色即时生效**：`LightTodoApp` 在 `onCreate` 注册 `ACTION_CONFIGURATION_CHANGED`（manifest 静态注册从 API 26 起收不到这条广播，`AppWidgetProvider.onUpdate` 也不保证被调用），收到后 `WidgetUpdater.updateAll`。注册失败只记一条日志，不阻塞其它功能。
5. 版本号 `versionCode 4` / `versionName "1.3.0"`。


#### 四之十六、v1.3.1（versionCode 5）

修 v1.3.0 在真机上暴露的桌面卡片问题，全在 `widget/` 下，不动数据层：

1. **右栏长待办只露一半 / 双栏底部被裁**：可用高度原来乘了一个 `VIEWPORT_SAFETY = 0.76`。那个系数是「把 `OPTION_APPWIDGET_MAX_HEIGHT`（格子外框）当卡片高度」时的补偿；改用 `MIN_HEIGHT` 之后两者本来就是同一块地方，系数等于白扔 24% 高度（本机右栏 7 条只排得下 2 条）。删掉后可用高度 433px，右栏排 4 条整行、底边无裁切。
2. **高度必须由整卡 RemoteViews 带走**：`partiallyUpdateAppWidget` 在 ColorOS 桌面会被整份丢弃（logcat 能看见发了、屏幕没变）。所以算好的列表高度改为落盘（`WidgetViewport`，prefs 名 `widget_viewport`），由 `WidgetRenderer.bakeViewport` 烘进每次整卡下发；高度变化时**延后 300ms 重发整卡**（`TodoWidgetService.scheduleFullRender`）—— 直接在 `onDataSetChanged` 里 `updateAppWidget` 会让宿主 inflate 与数据变更通知打架，两栏都变成空列表（只剩「点这里添加」）。
3. **字间距**：`widget_row.xml` 的 label 收紧到 `letterSpacing="-0.02"`（`setLetterSpacing` 不是 `@RemotableViewMethod`，只能写在 XML 里）；`CardStyle.ROW_LETTER_SPACING` 给预览用，App 内预览同步设置，折行宽度才与桌面一致。
4. **真机复验**（CPH2747 / ColorOS 16，cell 336×157dp、density 3.5）：清空视口记忆后冷启动 → 先按 0 下发、300ms 后重发（日志 `bake left=433 right=426`），右栏 4 条整行；把卡片拉大到 388×295dp 时右栏排 7 条、缩回 157dp 后回到 4 条，往返都即时生效。
5. 版本号 `versionCode 5` / `versionName "1.3.1"`。


#### 四之十七、v1.3.2（versionCode 6）

1. **跨天自动刷新**：卡片上的「今天 19:50 / 明天 08:00 / 已过期」是相对当前时刻算出来的字符串，而系统只在尺寸变化、数据变化、深浅色切换时才叫醒小组件 —— App 不开，第二天早上卡片挂的还是昨天的「今天」。新增 `widget/DailyRefresh.kt`：AlarmManager 一次性闹钟排在**本地零点后 5 分**，响完做三件事（重画所有卡片、重排提醒、排下一天）。用 `setWindow(..., 15 分钟)` 而不是精确闹钟：窗口 ≥ 10 分钟不需要 `SCHEDULE_EXACT_ALARM`，跨天文案差十几分钟对用户没影响。不引 WorkManager（v1.2.0 的依赖瘦身结论不变）。三个入口都会排一次（`LightTodoApp.onCreate`、`BootReceiver` 的开机/改时间/改时区/覆盖安装、闹钟自己），重复排只会覆盖同一个 PendingIntent，不会堆闹钟。
2. **逾期标红**：`ReminderSchedule.isExpired()` 判定「指定某一天」的提醒是否已过点且未完成 —— 一次性提醒会自动滚到次日、每周重复的本来就会再来，这两种标红只会天天红，反而看不出真问题。命中时行尾摘要（`已过期` 或 `提前10分·已过期`）由次要色改成 `text_danger`（浅色 #FF3B30 / 深色 #FF453A）；`WidgetColors` 增加 `overdue` 字段，桌面渲染与外观页预览共用同一判据。
3. 版本号 `versionCode 6` / `versionName "1.3.2"`。


#### 四之十八、v1.3.3：存储层换 Room

- 待办从「SharedPreferences + 手写 JSON」搬到 Room（SQLite）：新增 `data/TodoEntity.kt`、`data/TodoDao.kt`、`data/TodoDatabase.kt`；`TodoRepository` 的公开 API 一行没改，桌面小组件、首页、详情页、提醒调度都不用动。
- 表 `todos` 主键 `(listId, id)` —— 一张桌面卡片 = 一个列表；提醒摊平成一组可空列，全部为 null 表示这条没有提醒。另有 `meta` 表存 `next_todo_id`。
- 迁移：`TodoRepository` 构造时把旧 `list_<appWidgetId>` 键里的 JSON 逐条写进 `todos`（目标列表已有数据就跳过，幂等），搬完删旧键；更早的全局 `items_json` 仍由 `migrateLegacyIfNeeded(appWidgetId)` 兜底落给当前卡片。旧键只在迁移时读，所有写路径都已经走库。
- 待办 id 计数器跟着进库：`max(计数器, MAX(id)) + 1`，只增不减 —— 删掉的 id 不会被复用（提醒闹钟与通知按 id 定位）。
- 读仍然同步：`TodoDatabase` 打开 `allowMainThreadQueries()`。数据量是「一张卡片几十条」，单次查询毫秒级，比给全部调用点套一层异步更可控。
- 构建：KSP `1.9.24-1.0.20` + Room `2.6.1`（`ksp("androidx.room:room-compiler")`），没有启用 kapt。
- 验证据真机：升级安装后旧数据 9 条完整迁移（`todos` 表 `listId=29` 9 行，`ONCE`/`DATE` 提醒保留）；新增一条拿到 id 902、计数器写 902；滑动删除后回到 9 行且计数器不回退；桌面卡片渲染与迁移前逐行一致。



#### 四之十九、关于「可滚动列表」的实测结论（无代码改动）

一直挂在「七、下一步」第 3 条上的「可滚动列表」，核实下来是**早就有、只是没人验证过**：

- 适配器从来不做截断 —— `TodoViewsFactory.onDataSetChanged` 把过滤、排序后的**全部**条目放进 `items`，超出视口的部分本来就该滑出来看；v1.3.1 做的只是把**视口高度**对齐到整行（`CardStyle.fitRows` 逐行累加，`WidgetViewport` 把结果烘进整卡 RemoteViews），让「静止时不露半行」与「滚动看全部」两件事同时成立。
- 真机实测（CPH2747 / ColorOS 16，卡片 #29 双栏，右栏 9 条、视口 426px 只放得下 4 条）：在右栏内上滑 `input swipe 900 700 900 380 400` → 左栏不动，右栏从「右栏长待办 / 缩小字间距 / 修双栏显示不全 bug / 加定点提醒功能上岛」滚到「缩小字间距（半行，正在滑动中）/ 修双栏 / 加定点提醒 / 录祝福视频 / 桌宠 / 测试wcx」，即第 2–7 条；滚动由宿主原生完成，App 不参与。
- 因此这一条不需要新代码：截断只发生在**行内文字**（`setMaxLines` + 省略号）与**视口对齐整行**，不会丢弃待办。
- 另外两项：「多清单」按取舍表不做（一张卡片 = 一个清单）；「条目点击进详情」现有三种落点（圆圈=勾选、文字=该条的编辑页、整行其余=新建），点卡片标题进卡片页。


#### 四之二十、首页卡片行的预览（分栏 + 跟随卡片设置）

首页的卡片行最早不管经典还是双栏，预览都是「单列、最多两条未完成」：勾掉的条目从列表页消失，顺序也和卡片里的排序开关无关。现在改成：单列最多三条、双栏左右两栏各最多三条，并且**完全跟随卡片自己的设置** —— 是否显示已完成、已完成是否沉底、排序方向。双栏卡片在桌面上是左右两栏，列表页却把它们按一条竖线堆下来 —— 同一张卡在 App 里和桌面上长得不一样，用户在列表页看不出某条待办到底在哪一栏，点进去之前只能猜。改动只在 `MainActivity.buildRow` 的预览段，桌面渲染、外观页预览、数据层都没动：

1. **按真实归属分栏**：`config.dual` 为真时，条目按 `TodoItem.column` 分成两组（`0` / 非 `1` 进左栏，`1` 进右栏），与 `TodoWidgetService` 的过滤口径一致，所以列表页的分栏就是桌面上的分栏。
2. **每侧最多三条**：`PREVIEW_ITEMS = 3`，双栏是每栏各自三条、经典是单列三条；并排之后总高度仍是一条预览的高度，行不会被撑高。某栏没有条目就只显示栏名，另一栏照常显示 —— 空栏不占位、也不留空白块。
3. **预览跟随卡片设置**：不自己拼顺序，而是把卡片里的三个开关原样喂给同一套管线 —— 先 `val visible = if (config.showDone) items else items.filter { !it.done }`，再 `sortForDisplay(visible, newestFirst, config.sinkDone)`（`newestFirst = config.sortMode == WidgetConfig.SORT_NEWEST_FIRST`）。这与 `TodoWidgetService.onDataSetChanged`（:83-91）和 `CardDetailActivity`（:461-467）一字不差，所以列表页的前三条就是点进去后列表最上面的前三条：关掉「显示已完成」→ 已完成不再出现在预览里；打开「已完成沉底」→ 勾掉的条目沉到列表末尾、不会挤占前三；切到「最早在前」→ 顺序整体反过来。从设置页返回首页时 `onResume` 会重新渲染，改完立刻生效。
4. **已完成用颜色 + 删除线区分**：显示已完成时，它和未完成一样列出来，只是用 `text_tertiary` + `Paint.STRIKE_THRU_TEXT_FLAG`（灰色 + 删除线），未完成仍是 `text_secondary`。经典单列与双栏的两栏共用 `previewItem()` 这一个入口，颜色与删除线只有一处定义，不会两处走样。
5. **栏小标题**：左 / 右两列各起一个小标题，取 `config.leftTitle` / `rightTitle`，留空回退 `column_left` / `column_right`（与桌面卡片同一套回退规则）。字号 `text_caption` + `text_tertiary`，比条目更轻，不与第一行的卡片名抢视觉重量。
6. **中缝与桌面同源**：宽度 `CardStyle.DUAL_DIVIDER_WIDTH_DP`（1dp）、颜色 `CardStyle.dividerColor(getColor(R.color.text_primary))`（文字色 20% 不透明度），左右各留 `space_8`。深色卡片上是浅线、浅色卡片上是深线，与 `WidgetRenderer.buildDual` 一致，不另起一套颜色。
7. **底部合计一行**：`还有 N 项` 仍是一条，N = **当前可见条目数** − 预览已展示数：关掉「显示已完成」后，已完成条目既不出现在预览里、也不计入 N。不按栏各算一条，避免同一张卡出现两行提示。第一行的「9 项 · 8 项未完成」保持卡片事实口径（全部条目 / 全部未完成），不随显示设置变化。
8. **取舍：不做像素级还原**。这一行只回答「哪条在哪栏、还剩几条」，不按桌面上报的真值像素测量折行与行数 —— 那是外观页预览（`WidgetSettingsActivity.buildPreviewCard`）的职责，那里才需要知道卡片实际多高、每栏排得下几行。


#### 四之二十一、详情页交互修复：点圆圈、点铃铛（v1.3.3 后续）

三个问题的根因都在行内点击落点，不在数据层：

- 点圆圈没反应：`setOnClickListener(null)` 也会把 View 重新标成 clickable，44dp 圆环于是变成「吃掉点击但没人接」的死区。
- 完成后取消不了：能取消完成的只有右滑，点圆圈/点整行都不生效，用户看到的就是「完成后点不动」。
- 点铃铛没反应：铃铛 ImageView 从来没挂监听，点击冒泡到整行，反而把这条切成完成。

现在的落点约定（`CardDetailActivity.bindRow`）：

- 圆环自己挂点击 → 切换完成，并吃掉这次事件，整行不会再切一次；长按仍是拖动。
- 整行可点 → 切换完成；点正文 → 进单条编辑；点 44dp 铃铛区 → 进 `ReminderSettingsActivity`（带 `list_id` + `todo_id`）。
- 铃铛只在「已启用且未完成」时显示，没提醒时整块 GONE，那个位置还原成正文/行空白。
- 按压反馈用新加的 `drawable/bg_tap_circle`（`fill_hover` 圆形，不用径向涟漪），实测按下时像素由 255 变 (238,238,240)。
- 切换完成/判断铃铛的纯逻辑抽到 `TodoItem.kt` 的 `List<TodoItem>.toggleDone(id, now)` 与 `TodoItem.hasActiveReminder()`，供离线单测直接调用。

离线单测（无网、无 JUnit，用 Android Studio 自带 kotlinc + `android.jar`）：

```bash
bash tools/test_row_logic.sh   # 16 条断言，全 PASS 才算过
```

真机 CPH2747 实测：点圆圈 → 完成并沉底、铃铛消失；再点 → 回到未完成并排到最前、铃铛复现；点铃铛 → 进提醒页（标题「提醒」、今天 08:00）；无提醒行点原铃铛位置落在正文/行空白上（正文进编辑、行空白切完成）；logcat 无异常。


#### 四之二十二、卡片背景页联动：跟壁纸就收起色块，选色就关壁纸（v1.3.3 后续）

「卡片背景」页原本三块各干各的：跟壁纸的开关、色块、背景透明度。于是留下两个哑状态 —— 跟壁纸亮着时点色块没反应，透明度拉了没变化。现在按取色链路的顺序收口：

- **跟壁纸亮着 → 「卡片背景色」连同它上方的分隔线一起向上收起**（`WidgetSettingsActivity.updateCardColorFold`，220ms + `IosMotion.EASE`）：高度压到 0 与淡出同时进行，下面的「背景透明度」行跟着上移；关掉开关对称展开。目标高度现场用 `measure` 量一次（`cardColorFoldHeight`），不缓存，换字号/密度不会错位。跟壁纸时色块本就不参与取色（见 `docs/apple-ui-spec.md` §6），收起来比留一个按了没效果的色块更诚实。
- **本页选色 → 同一次 `config.copy` 里同时写 `useWallpaperColor = false` 与 `useSystemColors = false`**：选色等于宣布自己定底色，不允许停在「选了色但底色仍是壁纸色」。已选的背景色不清空，等壁纸开关关掉后立刻生效。
- **背景透明度真正生效**：`WidgetPalette.withAlpha(base, config.backgroundColor)` 把 alpha 搬到最终底色上（令牌色或壁纸掺色之后的那个），RGB 仍按原取色规则，跟随系统时拉透明度不再空转。
- 折叠只认 `useWallpaperColor`：开关亮着就收起；API < 31 没有壁纸开关，色块行常显。
- **关「跟随系统深浅色」时同时关掉壁纸取色**（外观页开关，同一次 `copy` 里写 `useWallpaperColor = false`）：壁纸色是掺在令牌底色上的最后一层，`WidgetPalette.resolve` 在 `useSystemColors == false` 时直接返回自定义色，壁纸色没有落点。不一起关的话，「卡片背景」页会停在「壁纸开关灰着却仍是开 + 色块行还收着」的死状态 —— 那一页既看不到色块也没法选色。进页时也会做一次同样的归一化，兜住老配置。
- 系统动画缩放为 0（`IosMotion.duration` 返回 0）时直接落终态，不留半截高度。


#### 四之二十三、提醒链路的真机复验与源码审计（v1.3.3 后续）

2026-12-02 在 CPH2747（ColorOS / Android 16，versionCode 7）上按 `docs/reminder_devicetest_plan.md` 对 T1–T7 做了真机复验，并对 `reminder/`、`data/` 做了只读源码审计。完整证据：`tools/ev_t1/RESULTS.md`（结论表）、`tools/ev_t1/rv/`（原始 dump / logcat / DB 快照）、`tools/src_audit.md`（逐行审计 + R1–R12 风险表）。

##### 1. 结论表

| 用例 | 结论 | 要点 |
| --- | --- | --- |
| T1 ONCE 到点 | 准时触发 **通过** / 触发后「单次闹钟不再重复登记」**失败** | 通知 `when=1796169660000` 与布防时 DB `reminderNextTriggerAt` **完全相等**；但 id=1、id=4 两条 ONCE 响完都被改到**次日** 12-03 08:00 / 08:01 并重新登记 |
| T2 稍后 10 分钟 | **部分** | snooze 独立闹钟在册、`origWhen ≈ 点击+600s`、且**不推进** `nextTriggerAt`（两次独立复现通过）；「10 分钟后重发」因外部覆盖安装杀进程而未观测到 |
| T3 WEEKLY | **通过** | 08:40:00 准时弹出通知；触发后顺延到 **12-09 08:40:00**（+7 天）并重排 |
| T4 DATE | 布防 **通过** / 到点通知 **未覆盖** | `DATE epochDay=20789 08:43:00` 正确登记；到点未观测到通知，事后无 REMINDER 闹钟、`nextTriggerAt` 不再推进（与「一次性」语义一致） |
| T5 撤销提醒 | **通过**（差分法） | `enabled=0` 与「提醒列全 NULL」两种撤销都会取消在册闹钟并把 `nextTriggerAt` 归 0 |
| T6 进程被杀 | 闹钟跨进程死亡存活 **通过** / 「触发时进程是死的」**未覆盖** | 两次 `run-as kill -9` 后 REMINDER 闹钟仍在册；但进程在 20–44 ms 内被机主侧拉起，死亡前提维持不住 |
| T7 时间/时区/重装 | **未执行** | 窗口内设备被外部覆盖安装 ≥5 次（07:46:01 / 07:59:54 / 08:03:33 / 08:17:12 / 08:37:41），`install -r` 无法作为受控输入 |

##### 2. 必须修的一处：ONCE 到点被顺延到次日

复验确认 T1 的「触发后单次闹钟不再重复登记」不成立：一条 ONCE 提醒响过之后会**自动顺延到第二天同一时刻**，提醒开关保持开启，用户不碰它也永远不会关。因果链在源码里是闭合的：

- `ReminderReceiver.kt:116` 把基准算成 `maxOf(firedAt, reminder.nextTriggerAt) + 1000L`（= 本次响铃时刻 + 1 秒），传给 `advanceNext`；
- `ReminderReceiver.kt:130` 用它调 `ReminderSchedule.nextTrigger(reminder, base)`；
- `ReminderSchedule.kt:30-36` 的 `ONCE` 分支在「今天的该时刻 <= base」时**无条件** `today.plusDays(1)`（`:35`），而 base 已经等于响铃时刻，所以必然落到次日；
- `enabled` 全程不变：全项目唯一把它置 false 的地方是 `ReminderReceiver.kt:132`，只在 `nextTrigger` 返回 `null` 时触发，而 ONCE 永不返回 `null`。

真机证据：`tools/ev_t1/rv/T1C/10_notif_live.txt`（`tag=lt_reminder_29_4 ... when=1796169660000`）与 `tools/ev_t1/rv/T1C/20_alarm_after.txt`（同一 id 变成 `origWhen=1796256060000` = 12-03 08:01、`window=+1h0m0s0ms`）。

最小修复是**单点**改 `ReminderReceiver.kt:130` 为 `val next = if (reminder.repeat == RepeatType.ONCE) null else ReminderSchedule.nextTrigger(reminder, base)`（另加 `import com.lighttodo.app.data.RepeatType`）。副作用要说清楚：ONCE 响过之后提醒会自动关闭、铃铛消失，用户需要手动重开一次。**不能反过来改 `nextTrigger`** —— 它另外 3 个调用点（`ReminderSettingsActivity.kt:301`、`ReminderScheduler.kt:54`、`:181`）都依赖「过点滚到明天」这个行为来预填下次时刻。

同源的放大版：ONCE 且 `advanceMinutes > 0`、`advanceAlsoOnTime=false` 时，准点那条闹钟在 `ReminderScheduler.kt:73` 根本不会登记，提前那条响完又滚到次日，表现为**连响两天**。

##### 3. 另一处语义陷阱：`force-stop` 会把闹钟全清光

`am force-stop` 会经 `AlarmManagerService.removeForStoppedUid()` 清掉该 uid 的**全部**闹钟（含 stage=2 的 snooze），而 `run-as kill -9` 不会。因此：

- 「闹钟是否在册」只能在**同一个推送流程内的两次差分**里比较，跨流程比对会得出错误结论（复验期间 T2A/T2B 的 snooze 闹钟消失就是这么来的）；
- 任何一次 commit（勾选完成、改提醒、撤销）都会走 `sync → cancelAlarms`，而 `ReminderScheduler.kt:130-160` 的 `cancelAlarms` 遍历 stage 0/1/2 用同一 data URI 取消，所以**snooze 闹钟会被顺带取消**；
- 复验脚本 `tools/ev_t1/t_pushback.sh` 自带 force-stop（这是改库前的必要动作），这也解释了为什么「布防后闹钟没到点就消失」不能判成 App 的 bug。

##### 4. 未授权精确闹钟时，窗口长度是动态的

App 未拿到 `SCHEDULE_EXACT_ALARM`（`canScheduleExact()=false`，`dumpsys alarm` 的 `exactAllowReason=policy_permission`）时走 `setAndAllowWhileIdle`，同一 App、同一权限状态下实测到的 `windowLength` 各不相同：**+19s / +1m4s / +1m16s / +6m34s / +32m / +1h** 都出现过，`maxWhenElapsed` 也随之变化。闹钟仍会到点触发（T1 在裁剪窗口内 44.6 s 后派发、T3 在窗口内准时出通知），但「到点」在小米/OPPO 这类机型上只能按 `origWhen + window` 区间理解，验收时不能拿「秒级准时」当硬指标。

配套核对：`origWhen` 与 DB 的 `reminderNextTriggerAt` 始终一致，说明「登记时刻」这一层没问题，抖动全部来自系统的派发窗口。

##### 5. 顺带修掉的数据事故（与提醒无关，但必须记）

复验期间发现设备上的 `light_todo.db` 变成空库（todos 0 行、`meta.next_todo_id=1`），根因和恢复过程：

- 直接原因：改库脚本把库文件覆盖进 `databases/` 时 App 仍在运行，`TodoRepository` 拿着旧的内存态在**下一次 commit 时把旧列表写回**，用户 9 条数据被覆盖。改库前必须 `am force-stop`（`t_pushback.sh` 已有该步骤）。
- 放大原因：`TodoDatabase.kt` 里 `setJournalMode(JournalMode.TRUNCATE)`（防 WAL 丢数据的注释）**还只存在于工作区未提交**（`git diff` 可见），线上 APK 是未修版，实测设备侧 `journal_mode=delete`；也就是那次「数据只剩 WAL」的事故修复**尚未进包**。
- 恢复：用掉线前的 00:19:42 快照（`tools/ev_t1/db_base_001942/light_todo.db` + 416152 B 的 `-wal`，`journal_mode=wal`）`VACUUM INTO` 出干净单文件 → `tools/ev_t1/restore/light_todo.db`，再推回设备；回读 `todos=30` 行（listId=29 共 9 行）、`meta.next_todo_id=902`、`room_master_table=(42,'ffcce433b3ee3b0635a246cdf0961f11')`，md5 `474cf4c02f8fb11db9fd715fb88cabe8`。推回后广播一次刷新，logcat 出现 `LightTodo: render id=29 n=9 done=2`、`LightTodoFit: id=29 col=1 n=7 fit=4`，桌面卡片恢复 9 条（左 2 右 7）。
- 教训：读设备库要把 `light_todo.db`、`-wal`、`-shm` **三件套**一起拉（本次最初误把 60 B 的 `-shm` 当主库，才误判成「表在、0 行」）。

##### 6. 未覆盖项（如实记录）

1. T2 的「10 分钟后重发」—— 外部覆盖安装于设备 08:17:13 杀进程并清掉 snooze 闹钟（`tools/ev_t1/rv/T2B/33_exit.txt`、`20b_alarm_end.txt`）。
2. T4 的「到点弹通知」—— 窗口内我方 08:41:30 有一次 force-stop，08:43 到点时进程状态不确定（`14_t4_after_notif_rows.txt` 为空）。
3. T5 的「撤销后已在通知栏的通知是否立即消失」—— 测试时通知不在册。
4. T6 的「触发时进程处于死亡态」—— 机主反复拉起进程（20–44 ms 内）。
5. T7 的 `install -r` 重排、`reboot`、`TIME_SET/TIMEZONE` —— 外部安装不可控 + 时间预算耗尽。

##### 7. 可直接复用的工具

`tools/ev_t1/rv/` 下：`x_guard.py`（库结构校验：≥30 行 / listId=29 ≥9 行 / 测试行存在 / id 计数不倒退）、`x_arm.sh`（拉库→校验→改库→推库→校验→广播重排→快照）、`x_push.sh`、`x_t5c.sh`（撤销差分）、`x_t34fire.sh`（真实到点）、`x_wait.sh`、`x_revoke.py`。`tools/src_audit.md` 第 5 节的 R1–R12 风险表可直接当回归清单用。

#### 四之二十四、提醒送达方式：通知栏 / 流体云 / 两者都有（v1.3.4）

现象（2026-12-02）：设了 12:12 的提醒，到点只有状态栏的流体云胶囊、通知栏里没有这条通知；同一条 ONCE 提醒响过之后还自动跳到了「明天 12:12」。

##### 1. 根因：实时活动那条通知不进通知栏

CPH2747 / ColorOS 16（sdk_full=36.0）实测：通知带上 extras `android.requestPromotedOngoing=true` 被提升成实时活动（`FLAG_PROMOTED_ONGOING`）之后，systemui 只在状态栏画 LiveAlert 胶囊，**不再往通知栏落条目**。旧实现是「能上岛就只发上岛那一条」，于是「只有流体云、没有通知」——不是权限问题，是二选一的逻辑本身。

##### 2. 改法

- `data/Reminder.kt`：新增 `enum class DeliveryType { NOTIFICATION, ISLAND, BOTH }`，字段 `delivery`（JSON 键 `delivery`，缺省 `BOTH`）。
- `reminder/ReminderNotifier.kt`：`notify(...)` 增加 `delivery`。`BOTH` 发两条——通知栏一条（`buildCompat`，正常发声）＋实时活动一条（`buildPromoted`，走静默渠道 `todo_reminder_silent` 所以不发声），两条 tag 分开（`lt_reminder_<listId>_<todoId>` 与 `..._island`），互不覆盖；`cancel()` 两条都撤。
- `ISLAND` 但系统没放行实时活动（`canPostPromotedNotifications()=false`）或发送失败时，自动退化成普通通知——不允许「选了流体云却一声不响」。
- `ReminderSettingsActivity` + `activity_reminder_settings.xml`：新增「提醒方式」小节（三行 iOS 勾选行，默认「两者都有」）；系统不允许实时活动时下面显示一行说明。
- `data/TodoEntity.kt` 新增 `reminderDelivery` 列；`data/TodoDatabase.kt` v1→2 + `MIGRATION_1_2`：`ALTER TABLE todos ADD COLUMN reminderDelivery TEXT`，老数据读出按 `BOTH` 补齐。

##### 3. ONCE 顺延修复（对应四之二十三 §2）

`ReminderReceiver.advanceNext` 改为 `val next = if (reminder.repeat == RepeatType.ONCE) null else ReminderSchedule.nextTrigger(reminder, base)`：ONCE 响过即 `enabled=false` 关闭提醒，不再滚到明天。`nextTrigger` 本身未动（另外 3 个调用点依赖「过点滚到明天」预填下次时刻）。

##### 4. 验收

| 项 | 做法 | 结果（CPH2747 / ColorOS 16，2026-12-02 实测） |
| --- | --- | --- |
| 两者都有 | 选「两者都有」，ONCE 12:37 到点 | **通过**。通知栏「轻待办 · 提醒 / 1」+「稍后 10 分钟 / 完成」，该条 `flags=AUTO_CANCEL`、渠道 `todo_reminder`（有声）；状态栏同时有胶囊（`tag=lt_reminder_29_923_island`，`channel=todo_reminder_silent`，`flags=ONGOING_EVENT|PROMOTED_ONGOING`）。两条 tag 互不覆盖，只有通知栏那条发声 |
| 仅通知 | 选「系统通知」 | **未单独跑一轮**：该分支只走 `buildCompat`、跳过 `buildPromoted`，与「两者都有」中已验的通知栏那条同一代码路径 |
| 仅流体云 | 选「流体云」，ONCE 12:45 到点 | **通过**。只有 `_island` 那条被重新 post（胶囊显示 ✓ + 标题首字），通知栏没有新增条目（12:37 旧条目时间不动）；系统不允许实时活动时退回普通通知的分支未触发 |
| ONCE 不复响 | 一次性提醒响过 | **通过**。响过之后 `todos.reminderEnabled` 由 1 变 0，不再滚到明天（两次触发后 DB 均实测） |
| 迁移 | 旧库覆盖安装后打开 | **通过**。`user_version=2`、`todos` 多出 `reminderDelivery` 列；旧提醒原时间保留、送达方式显示「两者都有」 |
**实测细节**：静默那条落在渠道 `todo_reminder_silent`（`IMPORTANCE_HIGH` + `sound=null`、无振动），所以「两者都有」展示两次也不会响两遍。

**已知限制（不是本次改动引入）**：本机没有授予「精确闹钟」，`dumpsys alarm` 里提醒的 `window` 实测 +2m13s515ms / +3m35s30ms，到点会晚 0–3.5 分钟。要准点必须去系统设置允许本应用的「闹钟和提醒」——提醒设置页在未授权时本来就会引导。


#### 四之二十五、卡片行的铃铛三态：蓝 / 红 / 灰（v1.3.5）

##### 1. 现象与诉求

卡片详情页原来只要「有提醒」就画一颗品牌蓝铃铛（`R.drawable.ic_alarm_on`），颜色和时间无关。诉求：离提醒 15 分钟变红、过了变灰。

##### 2. 判定（`reminder/ReminderTone.kt`）

新增 `enum class AlarmTone { NONE, ACTIVE, SOON, PAST }` 与 `object ReminderTone.of(reminder, done, now)`：

- `done || reminder == null` → `NONE`：整块 `GONE`，不占宽度、不接收点击（与旧行为一致）。
- `!reminder.enabled` → `PAST`：ONCE / DATE 到点响过后由 `ReminderReceiver.advanceNext` 置 `enabled=false`，铃铛留着变灰；手动关提醒是把整条 `reminder` 清成 `null`，走 `NONE`，所以「灰」只代表响过/作废。
- 基准时刻取 `reminder.nextTriggerAt`（<=0 时退回 `ReminderSchedule.nextTrigger`）；**红色窗口以实际响铃时刻 `ReminderSchedule.alarmAt(trigger, advanceMinutes)` 往前 15 分钟**——开了「提前 10 分钟」的待办，红窗从 09:35 开始（09:50 响铃），不是 09:45。
- `trigger <= now` → `PAST`（DATE 过期或漏响的残留）；重复提醒响过后 `nextTriggerAt` 已前移，会回到 `ACTIVE`。

配色：`brand` 蓝 / `text_danger` 红 / `text_secondary` 灰。向量图里写死了品牌色，运行时要改色只能靠 `ImageView.imageTintList`（tint 用 SRC_IN 整块替换，描边和填充一起变色）。

##### 3. 时间流逝怎么刷新

颜色只跟「现在」有关，`TodoItem` 本身没变，`DiffUtil` 不会触发重绑。所以页面在 `onResume` 起一个 20 秒的 `alarmTicker`，只重画可见行的铃铛，`onPause` 移除；`bindRow` 与它共用 `TodoAdapter.applyAlarmVisual`，没有第二条绘制路径。

##### 4. 验收（CPH2747 / ColorOS 16，2026-12-02 实测）

| 项 | 做法 | 结果 |
| --- | --- | --- |
| 蓝 | 提醒「明天 12:45」 | **通过**：铃铛 `#007AFF` |
| 灰（已响过） | ONCE 12:45 响过、`reminderEnabled=0` | **通过**：铃铛 `text_secondary`，行还在、点进去可直接重开 |
| 红 | 一次性 13:25，13:15 打开卡片 | **通过**：铃铛 `#FF3B30` |
| 已完成 | 勾选该行 | **通过**：铃铛整块隐藏 |

**关于 20 秒 ticker**：上面四种状态都是「进页面那一刻」实测的；「停在页面上不动、到点后红变灰」这一步没能在真机上抓到截图（测试机当时锁屏，卡片页被切到后台，ticker 按设计在 `onPause` 移除）。代码路径与 `bindRow` 共用同一个 `applyAlarmVisual`，回到前台时 `onResume` 会立即再算一次，所以不会停在过期颜色上。


#### 四之二十六、桌面卡片：行尾铃铛图标 + 点它直奔提醒页（v1.3.6）

##### 1. 起因

卡片行尾原来写的是提醒时间文字（`ReminderSchedule.summary`，形如「明天 08:01」），字号跟正文一样大，很占地方。改成和卡片详情页一致的铃铛图标：蓝色＝离响铃还有 15 分钟以上、红色＝15 分钟内、灰色＝已过期；点这一小块直接进这条待办的提醒页（不再走整行的「编辑标题」）。

##### 2. 改法

- **图标位图**：新增 `app/src/main/java/com/lighttodo/app/widget/AlarmMark.kt`。RemoteViews 只有 `setImageViewBitmap`，拿不到 View 去 `setTint`，所以用 `drawable/ic_alarm_on` 的 mutate + setTint 直接画进 ARGB_8888 位图；按 `sizePx|color|densityDpi` 缓存（超 16 张清空），与 `CircleMark` 同一套路。
- **颜色同源**：`WidgetColors` 增加第五个颜色 `brand`（`WidgetPalette` 的自定义配色分支与令牌分支都填 `R.color.brand`，注释写明它只给普通状态的铃铛用，不参与标题/圆圈着色）。`TodoWidgetService.alarmBitmap(tone, colors)` 按 `AlarmTone` 取色：SOON→`overdue`、PAST→`done`、其余→`brand`；判定仍是详情页那一个 `ReminderTone.of(item.reminder, item.done)`，不存第二套逻辑。
- **布局**：`widget_row.xml` 里 `R.id.alarm` 由 TextView 换成 ImageView（wrap_content、layout_gravity=top、paddingStart space_4、paddingTop space_2、fitCenter、默认 gone）。
- **宽度预算**：`CardStyle` 的 `ALARM_SIZE_DELTA/ALARM_MIN_SIZE` 换成 `ALARM_ICON_DELTA=2` / `ALARM_ICON_MIN_DP=10`；`alarmWidthPx()` 从「量文字宽」改成「图标宽 + 左内边距」，仍然要求正文至少留 55% 宽——窄卡片（双栏单栏约 110dp）挤不下时这一行就不显示铃铛，宁可只留正文。
- **行高探针**：`fitViewport` 里的 `probeAlarm` 换成 ImageView 并用同一张位图，这样「量出来的折行数」与桌面真实渲染不会分叉。
- **点击落点**：`getViewAt` 里 `setOnClickFillInIntent(R.id.alarm, fillIn("reminder", item.id, item.column))`；`TodoWidgetReceiver` 的 ACTION_ITEM 增加 `"reminder"` 分支，`startCardStack` 直接拉起 `ReminderSettingsActivity` 并带上 `EXTRA_LIST_ID` / `EXTRA_TODO_ID`。
- **应用内外观预览**：`WidgetSettingsActivity` 的 `PreviewRow` 从 `(title, done, alarmText, overdue)` 改成 `(title, done, tone)`，行尾同样用 ImageView + `AlarmMark.bitmap` 画，`previewAlarmFits()` 改用图标宽做预算——「外观」页看到的与桌面上一致。

##### 3. 真机状态（CPH2747 / ColorOS 16，2026-12-02）

| 项 | 结果 |
| --- | --- |
| 应用内「外观」预览 | 右栏行尾铃铛位置正确，蓝/灰两态都对 —— 通过 |
| 桌面卡片左栏 | 圆圈 + 行尾灰铃铛，正常 —— 通过 |
| 桌面卡片右栏 | 升级后出现「圆圈与铃铛位置互换」的错位 —— **未通过，见第 4 节** |
| 点铃铛进提醒页 | 桌面卡片在排查中被移除，未复验 —— 待验 |

##### 4. 右栏错位的排查结论

同一张卡片，长按进入编辑态时右栏渲染是对的、应用内预览也是对的、`aapt2 dump xmltree` 确认 APK 里 `widget_row.xml` 的子 View 顺序是 `circle → label → alarm`；全项目没有 RTL/`layoutDirection` 代码，两个 ListView 用的是同一个 RemoteViews 布局、同一段 `getViewAt`。最省事的解释是 ColorOS 桌面复用了升级前的行视图（`RemoteViews.reapply` 在同一 layoutId 下不会重新 inflate，旧视图树里 id 与新布局错位）；重启桌面、打开 App 触发重绘都没能把它换掉。

处置：桌面上那张卡片删掉重新添加即可（列表行是 launcher 自己 inflate 的，只有新建 host view 才会用新布局）。代码这边不需要为此改动。



### 历史踩坑（留档）

- 小组件基于 RemoteViews，不是 Glance / Compose；v1.2.0 起已彻底移除 Glance 依赖。
- 点击动作类在 release 开启 R8 后会被裁剪，proguard-rules.pro 里保留了对应规则。
- 给包着 AdapterView 的容器设 setOnClickPendingIntent 会让整份 RemoteViews 的点击失效，空白区入口要交给叶子控件。
- 部分 View 方法没有 @RemotableViewMethod，RemoteViews 只能反射调用；写错会让整份布局显示「载入窗口小部件时出现问题」。
- AGP 的 validateSigningDebug 会写 %USERPROFILE%\.android\debug.keystore.lock，沙箱或受限环境需要该路径可写。

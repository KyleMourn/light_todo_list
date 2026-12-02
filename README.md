# 轻待办 LightTodo

把待办钉在桌面上。每张桌面卡片就是一份独立清单——左栏「今天」、右栏「本周」，点一下圆圈就完成，行尾铃铛按提醒状态变蓝变红。

[最新版本](https://github.com/KyleMourn/light_todo_list/releases/latest) · Android 8.0+（minSdk 26） · 当前版本 v1.3.6

## 功能特性

### 桌面小组件

- **一卡一清单**：桌面可以放任意多张卡片，每张卡片有自己独立的清单数据和外观设置，互不干扰。
- **双栏布局**：一张卡片左右分栏（今天 / 本周），栏标题可自定义；窄卡片自动退回单栏。
- **行内直接操作**：点圆圈勾选完成，行尾铃铛点开提醒页，点标题或卡片空白直接拉起 App 并聚焦到这份清单。
- **三态铃铛**：蓝色＝已设提醒、红色＝15 分钟内即将提醒或已逾期、灰色＝提醒已关闭或待办已完成，一眼看清哪条要紧。
- **自动算行**：按卡片的实际高度决定显示几条，放不下的收进「还有 N 条…」。
- **可滚动**：行数超出卡片高度时可以直接在桌面上滑动浏览。
- **配色自适应**：默认跟随系统深浅色与壁纸取色，也可以在 App 里固定成任意颜色。

### 提醒

- **三种重复方式**：单次（ONCE）、每周（WEEKLY，按星期几）、指定日期（DATE）。
- **提前提醒**：可提前 5 分钟到 1 天提醒，并可选择到点再提醒一次。
- **三种送达方式**：只发通知栏、只上「流体云 / 实时活动」、或者两者都发（通知栏带声音，实时活动保持静默）。
- **自定义铃声**：从通知音里挑，或跟随系统默认。
- **稍后提醒**：延迟若干分钟再响，每次都挂独立闹钟，互不覆盖。
- **逾期可见**：到点没完成的待办在卡片上直接标红，不再需要点进去确认。

### 应用内

- **首页卡片墙**：每张卡片显示标题、双栏徽标、N 项 · M 项未完成，以及左右两栏的前三条预览，不用点进去就知道还剩什么。
- **清单详情**：「今天 / 本周」分段切换、顶部直接输入添加、圆圈勾选、已完成自动沉底并变灰、点文字就地编辑、右滑完成、左滑删除、长按拖动排序。
- **iOS 风格交互**：跟手返回手势、底部半屏 sheet、滚轮式选择器、分组内嵌（inset grouped）设置页、发丝分割线与自绘开关。
- **外观设置**：字号、行距、加粗、正文/已完成文字颜色、背景色、是否显示标题、是否显示已完成、排序方式、已完成是否沉底——改一项，桌面卡片和预览立刻同步。
- **即时预览**：外观页顶部的预览卡片和桌面卡片由同一套绘制代码生成，看到的就是最终效果。

### 数据与可靠性

- **Room 持久化**：待办存在数据库里，多实例按 `appWidgetId` 隔离，销毁重加卡片不会串数据。
- **防抖自动保存**：编辑停顿 400ms 自动落盘，不需要点保存。
- **进程被杀不丢**：划掉后台、重启手机后，清单和卡片都还在。
- **跨天自动刷新**：过了零点自动把「今天」翻篇（AlarmManager，无需精确闹钟权限）。
- **id 只增不减**：删除再加不会复用旧 id，避免卡片指向错行。

## 截图

| 首页 | 清单详情 |
| --- | --- |
| ![首页](docs/screenshots/app-home.png) | ![清单详情](docs/screenshots/app-detail.png) |

| 小组件外观设置（含实时预览） |
| --- |
| ![外观设置](docs/screenshots/appearance-preview.png) |

> 桌面卡片与外观页预览使用同一套 `CardStyle` / `WidgetRenderer` 绘制逻辑，预览即桌面效果。

## 安装与使用

### 安装

1. 在 [Releases](https://github.com/KyleMourn/light_todo_list/releases/latest) 下载 `app-debug.apk`。
2. 安装后首次打开 App，桌面卡片上会提示「暂无待办，点这里添加」。
3. 首次添加提醒时，系统会请求通知权限，请允许；部分机型还需要允许「自启动 / 后台弹窗」。

### 添加桌面卡片

1. 回到桌面，长按空白处 → **小组件 / 微件**。
2. 找到「轻待办」→ 长按预览拖到桌面合适位置。
3. 长按卡片可以拉伸改尺寸；默认 2×4，横向拉宽即可获得双栏。
4. 点卡片右上角「+」或卡片空白处进入 App。

### 常用操作

| 想做的事 | 怎么做 |
| --- | --- |
| 添加待办 | 卡片顶部「+」，或在详情页顶部输入框直接回车 |
| 完成 / 取消完成 | 点圆圈 |
| 编辑文字 | 点这条待办的文字 |
| 设置提醒 | 点行尾铃铛 |
| 删除 | 左滑 |
| 快速完成 | 右滑 |
| 调整顺序 | 长按拖动 |
| 改外观 | 详情页右上角「外观」，或点卡片标题 |
| 切单栏 / 双栏 | 外观设置 → 布局 |

### 关于权限

- **通知权限**：提醒送达必需。
- **精确闹钟**：只有选择「到点准时」且系统为 Android 12+ 时才需要，不授权也能用，只是触发时间会有几分钟浮动。
- **电池优化**：建议把轻待办加入白名单，否则部分系统会在后台冻结闹钟。

## 从源码构建

仓库不附带 Gradle Wrapper，需要本机自备 Gradle 8.7 与 JDK 21。

```bash
# 环境
export JAVA_HOME="C:\\Program Files\\Android\\openjdk\\jdk-21.0.8"
export ANDROID_HOME="<你的 Android SDK>"
export GRADLE_USER_HOME="<仓库根>\\.gradle-home"

# 构建
gradle -p . :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 安装
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

技术栈：Kotlin 1.9.24 · AGP 8.5.2 · compileSdk / targetSdk 36 · minSdk 26 · Room 2.6.1（KSP）· 桌面卡片纯 RemoteViews 手绘（不使用 Glance / Compose）。

## 版本记录

| 版本 | 主要变化 |
| --- | --- |
| v1.3.6 | 卡片行尾铃铛改成图标按钮并可直接点进提醒页；铃铛按「蓝 / 红 / 灰」三态着色；外观页预览与卡片同源 |
| v1.3.5 | 铃铛三态：未设置灰、临近或逾期红、正常蓝；返回前台后续刷 |
| v1.3.4 | 提醒送达方式可选通知栏 / 流体云 / 两者；单次提醒触发后自动关闭；数据库升级到 v2 |
| v1.3.3 | 存储层换 Room；卡片列表支持原生滚动；首页显示两栏预览；卡片背景跟随壁纸收起色块 |
| v1.3.2 | 零点跨天自动刷新；逾期待办标红 |
| v1.3.1 | 去掉 viewport 安全系数，列表高度按实测落盘；字距收紧 |
| v1.3.0 | 统一取色入口 WidgetPalette；壁纸主色按 18% 掺入底色；系统深浅色切换自动重绘 |
| v1.2.0 | 删除液态玻璃背景；外观页按 iOS「设置」重做；提醒全链路打通；移除 Glance 依赖 |
| v1.1.0 | 多行不裁切；Apple Liquid Glass 五层背景；RemoteViews 反射限制踩坑记录 |

## 项目结构

```
app/src/main/java/com/lighttodo/app/
├── MainActivity.kt              首页卡片墙
├── CardDetailActivity.kt        清单详情（双栏 / 分段、勾选、滑动、排序）
├── EditTodoActivity.kt          待办编辑
├── WidgetSettingsActivity.kt    小组件外观设置
├── ReminderSettingsActivity.kt  提醒设置
├── data/                        TodoItem / TodoRepository / TodoEntity / TodoDao / TodoDatabase / Reminder
├── widget/                      WidgetRenderer / TodoWidgetReceiver / DualWidgetReceiver /
│                                WidgetConfig / WidgetUpdater / WidgetPalette / CardStyle /
│                                CardMetrics / CardBoundary / CircleMark / AlarmMark / DailyRefresh
├── reminder/                    提醒调度、通知与实时活动、铃声
├── ui/                          iOS 风控件（IosSwitch / IosRadioButton / IosSlider / IosPicker /
│                                IosBackGesture / IosSheet / WheelView 等）
└── util/AppLog.kt

app/src/main/res/
├── layout/    activity_main.xml, widget_card.xml, widget_row.xml …
├── drawable/  圆圈、铃铛、卡片背景等
└── xml/       todo_widget_info.xml

docs/
├── apple-ui-spec.md              Apple 风交互与视觉规范
├── reminder-interfaces.md        提醒相关接口说明
└── screenshots/                  README 配图
```

## 设计取舍与已知限制

- **不用 Glance**：桌面卡片全部用 RemoteViews 手绘，避免 Compose 编译器依赖与反射限制；代价是布局能力受限，圆环、勾选、铃铛都要自己画。
- **刷新依赖宿主**：数据变更后会主动 `updateAll`，但桌面何时重绘由 Launcher 决定。ColorOS 上实测可能延迟几十秒（数据已落盘，只是没重画），模拟器通常 1–3 秒。
- **卡片尺寸信息滞后**：部分 Launcher 在拉伸后提供给小组件的 options 仍是旧值，导致短时间内显示行数偏少。
- **2×2 尺寸**：横向空间不足时自动退回单栏，纵向会被裁切，建议至少 2×4。
- **单机应用**：没有账号、云同步和多人协作，数据只在本地。
- **不做发布配置**：仓库只提供 debug 构建，未配置签名与混淆。

---

## 测试环境与验证记录

以下为开发过程中实际验证过的环境、清单与结论，按版本演进排列，供复现参考。

### 一、测试环境

| 项目 | 版本 |
| --- | --- |
| 真机 | OnePlus 8T（KB2000），Android 17 / LineageOS 系，1080×2400，density 450 |
| 真机（早期） | CPH2747，Android 16 / ColorOS 16，1272×2772 |
| 模拟器 | Android Emulator，API 37 |
| JDK | 21.0.8（JBR JDK 25 与 Gradle 8.7 不兼容，需指定 21） |
| Gradle | 8.7（`gradle.bat`，非 wrapper） |
| AGP / Kotlin | 8.5.2 / 1.9.24 |
| SDK | Platform 36 / Build-Tools 34.0.0 |

环境变量要点：

```
JAVA_HOME=C:\Program Files\Android\openjdk\jdk-21.0.8
GRADLE_USER_HOME=<仓库根>\.gradle-home
ANDROID_HOME=<仓库根>\.android-sdk
ANDROID_USER_HOME=<仓库根>\.android
```

中文路径必须加 `android.overridePathCheck=true`；`ANDROID_USER_HOME` 放在含中文的路径下会触发 `AndroidLocationsBuildService.AndroidDirectoryCreator` 报错，建议指向系统临时目录。

### 二、验收清单（真机实测）

已通过：

- 空状态提示、添加 3 条后未完成在前
- 小组件排序与 App 内一致
- 点小组件圆圈落盘、App 勾选同步到桌面
- 点空白处拉起 App 并聚焦到对应清单
- 划掉进程后数据仍在；重启手机后小组件可用
- 多实例独立外观、字号行距颜色即时生效
- 一卡一清单、首页卡片两栏预览
- 圆圈勾选 / 点文字编辑 / 400ms 自动保存
- 单次提醒准点触发、触发后自动关闭、稍后提醒独立闹钟
- 每周提醒 +7 天、撤销提醒取消闹钟
- 双栏（今天 / 本周）分栏渲染、标题自定义

未通过 / 未验：

- 2×2 与 4×2 → 4×3 / 4×4 拉伸需要手动拖，部分 Launcher 拉伸后 options 滞后
- 桌面刷新延迟：ColorOS 上可能几十秒后才重绘（数据已落盘），模拟器 1–3 秒

### 三、小组件尺寸适配

- 按 `LocalSize` 动态计算可显示行数，使用 `SizeMode.Exact`。
- 行高 = 字号 × 1.45 + 行距；标题栏与底部留白合计 72dp。
- 超出显示「还有 N 条…」，字号不随卡片尺寸二次缩放。

### 四、多实例与外观

- 数据按 `appWidgetId` 隔离，键名 `list_<id>`；旧版全局 `items_json` 会迁移到第一个实例。
- 配置键 `cfg_<appWidgetId>`，字段包含 `fontSizeSp` / `textColor` / `doneTextColor` / `backgroundColor` / `rowSpacingDp` / `showTitle` / `cardName` / `headerTitle` / `showDone` / `sortMode` / `sinkDone` / `bold` / `animMs` / `leftTitle` / `rightTitle` / `dual` / `useSystemColors` / `useWallpaperColor`。
- 字号 11–20sp 默认 13，行距 0–12dp 默认 4，正文默认 #FFE6E6EC，已完成默认 #FF9C9CA8，背景默认 #FF23232A。
- 入口：App 内「小组件外观设置 ›」、清单详情右上角「外观」、点卡片标题。

### 五、提醒送达与铃铛状态

- `DeliveryType`：`NOTIFICATION` / `ISLAND` / `BOTH`；BOTH 会发两条，通知栏走有声渠道，实时活动走静默渠道 `todo_reminder_silent`。
- 通知 tag：`lt_reminder_<listId>_<todoId>` 与 `..._island`；流体云不可用时自动退回通知栏。
- `ReminderTone`：待办已完成 → 灰；提醒关闭 → 灰；已逾期 → 红；距「提前提醒时刻」不足 15 分钟 → 红；其余 → 蓝。
- `TodoEntity` 增加 `reminderDelivery` 字段，数据库 v1→v2 通过 `MIGRATION_1_2` 执行 `ALTER TABLE`。

### 六、关键问题与修复

| 问题 | 处理 |
| --- | --- |
| 液态玻璃背景与 RemoteViews 反射限制 | v1.2.0 整体移除，改为纯色卡片 + 自绘圆角 |
| Glance 依赖 Compose 编译器 | v1.2.0 移除 Glance 与 compose.runtime |
| 桌面点击无响应 | 点击动作类需 proguard keep，ActionCallback 包名要与清单一致 |
| 数据读不到 | 必须在 `provideContent` 的 lambda 内读库 |
| 刷新不生效 | `updatePeriodMillis` 最小 30 分钟，改为数据变更时主动 `updateAll` |
| ColorOS 后台限制 | 引导用户加电池白名单；零点刷新用 `setWindow` 不需精确闹钟权限 |
| debug 签名锁文件写入失败 | AGP 的 `validateSigningDebug` 会写 `%USERPROFILE%\.android\debug.keystore.lock`，CI/沙箱下需放行该目录 |

### 七、下一步

- 已完成的规划项：Room 迁移、深色模式、滚动与点击、跨天刷新。
- 暂不做：正式发布签名、混淆、云同步。

### 八、已知问题

- ColorOS 复用旧行视图时，双栏右侧可能出现铃铛错位，删除卡片重加可恢复。
- 部分 Launcher 在卡片拉伸后仍返回旧的 `minHeight`，表现为卡片下半部空白，等待宿主刷新即可。

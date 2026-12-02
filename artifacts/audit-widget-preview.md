# 只读复查：小组件排版/预览一致性与动效实现（task-17）

复核人：ui-verify-2　日期：2026-11-30　范围：只读，未修改任何生产代码，未运行 gradle/adb。

基线 revision：
- app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt → 0754146aad03926c31134d7f5fe58be16c52c3064bb3f0bd14f71d5243c09bb8（1362 行）
- app/src/main/java/com/lighttodo/app/widget/TodoWidgetService.kt → 68e3aee324fad37fe2bc37966d5cb098885378d8b74baf80a7d629558c1a6b72（446 行）
- docs/apple-ui-spec.md → 53eb738b839ace39c7dbabf8c31ede4ee66504508dec369c88bdddb8d0e6a8bb（44 行）

---

## A. 预览（WidgetSettingsActivity）与桌面卡片（TodoWidgetService）逐项同源核对

### 同源（逐项核对一致）

- 字号来源：三处共用 `config.fontSizeSp`。卡片下发 `TodoWidgetService.kt:110`（COMPLEX_UNIT_DIP）、探针 `TodoWidgetService.kt:278`（`fontSizeSp * dm.density`）、预览 `WidgetSettingsActivity.kt:1205`（COMPLEX_UNIT_DIP）。一致。
- 圆圈：字号 = fontSizeSp + 5、下限 16；右间距 6dp。卡片 `TodoWidgetService.kt:104,106,267,314,316` ↔ 预览 `WidgetSettingsActivity.kt:1116,1119,1160-1164`；常量同源 `CardStyle.kt:67-71`。一致。
- 行尾摘要：字号 = fontSizeSp − 2、下限 8；左内边距 4dp。卡片 `TodoWidgetService.kt:126,214,217` ↔ 预览 `WidgetSettingsActivity.kt:1140,1144,1168-1172`；常量 `CardStyle.kt:74-78`。一致（`TodoWidgetService.kt:126` 未写 coerceAtLeast，但 MIN_FONT_SP=11 → 9，恒定 ≥8，不触发）。
- 列表内边距：同一入口 `CardStyle.pad(column)` —— `TodoWidgetService.kt:264`、`WidgetRenderer.kt:221,274-275`、`WidgetSettingsActivity.kt:992,1050`。一致。
- 行宽：listWidth − listPadH（双栏再 `(width−1dp)/2`）—— `TodoWidgetService.kt:262,344` ↔ `WidgetSettingsActivity.kt:1004-1007`。一致。
- 摘要放不下判据：remain ≥ labelWidth × 0.45 —— `TodoWidgetService.kt:196-198` ↔ `WidgetSettingsActivity.kt:1172-1173`。一致。
- 行高测量开关：includeFontPadding=false + isFallbackLineSpacing=false（API 28+）—— `TodoWidgetService.kt:326-330` ↔ `WidgetSettingsActivity.kt:1207,1211-1213`。一致。
- 视口规则：系数 0.76；只铺完整行；有挤掉时高度 = used + listTop，全放下时 = available —— `TodoWidgetService.kt:290,392-393` ↔ `WidgetSettingsActivity.kt:945,1089-1092`（`CardStyle.kt:91,109`）。一致。

### 不一致（按严重度）

- **A-1（高）· 单元格尺寸取值口径不同** — `TodoWidgetService.kt:244-245` 用 `firstPositive(minH, maxH)` / `firstPositive(minW, maxW)`；`WidgetSettingsActivity.kt:907-914` 用 `maxOf(minH, maxH)` / `maxOf(minW, maxW)`。触发条件：launcher 上报的 MIN≠MAX（MIN=当前格内容区、MAX=含宿主留白的单元格）时，预览外框比卡片排版尺寸偏大/偏宽，两边同乘 0.76 后可用高度与折行宽度都不同 → 预览可能比桌面多显示一行、长标题折行位置不同。建议：预览改用与卡片相同的 firstPositive 取值。置信度：高（代码事实）；实际偏差取决于 launcher 是否上报 MIN≠MAX，未在真机验证。
- **A-2（高）· header 估算用了 scaledDensity，卡片用 density** — 卡片 `TodoWidgetService.kt:278`（`textSize = config.fontSizeSp * dm.density`）+ `:284`（`dp(8f) + (textSize*1.1f).toInt()`）；预览 `WidgetSettingsActivity.kt:937`（`config.fontSizeSp * scaledDensity`）+ `:938`。触发条件：系统字体缩放 ≠ 1.0（fontScale=1.3 时 `:938` 的 1.1×字号项偏大约 30%）。后果：预览 headerPx 偏大 → 可用高度偏小 → 预览比桌面少一行；`WidgetSettingsActivity.kt:935` 注释「与 fitViewport 逐字一致」不成立。建议：预览第 937 行改用 `resources.displayMetrics.density`。置信度：高。
- **A-3（中）· 同值双份常量，靠人工同步** — `CardStyle.kt:84` MAX_LABEL_LINES=12 与 `CardStyle.kt:102` PREVIEW_MAX_LABEL_LINES=12；`CardStyle.kt:91` VIEWPORT_SAFETY=0.76f 与 `CardStyle.kt:109` PREVIEW_VIEWPORT_SAFETY=0.76f。触发条件：任一处单独改动（`TodoWidgetService.kt:340` 用前者、`WidgetSettingsActivity.kt:978` 用后者；`TodoWidgetService.kt:290` 与 `WidgetSettingsActivity.kt:945` 同理）即产生预览/桌面行数与行数上限漂移。建议：PREVIEW_* 直接引用卡片侧常量（或只留一份）。置信度：高（结构缺陷）；当前数值同值，无即时行为差异。
- **A-4（中）· 预览行宽/高度被额外夹紧** — `WidgetSettingsActivity.kt:927` `coerceIn(dimen(space_32)*3, availW)`（96dp..屏宽−40dp）与 `:928` `coerceAtLeast(dimen(space_32)*2)`（64dp）；卡片侧 `TodoWidgetService.kt:255-260` 不做任何夹紧。触发条件：窄屏或单元格尺寸小于 96dp/64dp（含预览期间 options 缺失走 DEFAULT_PREVIEW_* 的情况）。后果：预览外框与卡片排版尺寸不同，结论同 A-1。建议：至少把「已夹紧」这一事实写进注释，或让预览只夹紧外框而不夹紧用于测量的尺寸。置信度：中。
- **A-5（低）· 行距奇数 dp 时两侧取整不同** — 卡片 `TodoWidgetService.kt:335,338`：`rowPadV = dp(S/2)*2 + dp(2)*2`；预览 `WidgetSettingsActivity.kt:976`：`rowPadPx = dpf(S) + dimen(space_2)*2`（= `:960` 的 `dpf(S)`）。触发条件：`rowSpacingDp` 为奇数（1..12 的奇数值均可在设置页选到，`WidgetConfig.kt:61-62`）时每行相差约 1px。默认 S=4（`WidgetConfig.kt:70`）为偶数，无差异。建议：统一成同一表达式。置信度：中。

## B. 动效：config.animMs 唯一时长来源 / 缓动曲线 / 硬编码时长

### animMs 链路（卡片动效，合规）

设置页写入 `WidgetSettingsActivity.kt:315-320` → `WidgetConfig.animMs`（声明 `WidgetConfig.kt:29`，落盘 `:52`，读回 `:119`，范围 0..600 `WidgetConfig.kt:63-64`，默认 220 `WidgetConfig.kt:71`）→ 勾选广播 `TodoWidgetReceiver.kt:135-137` → `WidgetRenderer.render(context, id, fadeMs)`（`WidgetRenderer.kt:88`，仅 API≥31 才淡入 `:102-103`，`:113`）→ `Schedule.fadeIn` 每步 `fadeMs / (STEPS.size + 1)`（`WidgetRenderer.kt:124,127`）。卡片链路上未发现写死的毫秒值（只有 `coerceAtLeast(24)` 下限，`WidgetRenderer.kt:127`）。列表项动画 `CardDetailActivity.kt:223-246` 亦由 `config.animMs` 驱动四个 duration。→ 结论：卡片/列表动效时长与 `animMs` 同源，**未发现问题**。

### 缓动曲线（符合 §5）

`IosSwitch.kt:173`、`IosRadioButton.kt:96`、`IosSlider.kt:217`、`WidgetSettingsActivity.kt:1323` 均为 `PathInterpolator(0.25f, 0.1f, 0.25f, 1f)`，属于 §5（`docs/apple-ui-spec.md:37`）允许的两种之一。未发现 `(0.42,0,0.58,1)` 用法（允许但未使用）。

### 残留问题

- **B-1（中）· 非合规插值器残留** — `IosSlider.kt:112-114`：`slideAnimator` 使用 `DecelerateInterpolator()`（duration = `SLIDE_MS`=120，`IosSlider.kt:214`）。触发条件：拖动滑块的滑动动画帧。与 `docs/apple-ui-spec.md:37` 指定的两种 cubic-bezier 均不同。建议：换成同一 `EASE`（`IosSlider.kt:217`）或 spec 明确允许 decelerate。置信度：高（代码事实），是否算违规取决于 spec 是否覆盖自绘滑块。
- **B-2（中）· 若 §5 按字面「任何地方不得写死毫秒」执行，则以下均为写死时长**（编号=文件:行）— `WidgetSettingsActivity.kt:1320` PAGE_ANIM_MS=180（使用点 `:845`）、`IosSwitch.kt:170` TOGGLE_MS=200（`:81`）、`IosRadioButton.kt:93` ANIM_MS=200（`:68`）、`IosSlider.kt:214` SLIDE_MS=120（`:113`）、`IosSwitch.kt:95` 与 `IosSlider.kt:127` 按压 90/120、`WidgetSettingsActivity.kt:1235` `postDelayed(applyLater, 260L)`、`app/src/main/res/anim/*.xml`（dialog_in 200、dialog_out 140、fade_in/out 220、slide_* 260）。触发条件：任意一次页面转场/开关/弹层动画。建议：由 lead 判定 §5 适用范围——若「所有动效」则这些都应改为读 `WidgetConfig.DEFAULT_ANIM_MS`/实例配置；若仅卡片动效，则在 spec 中写明例外。置信度：高（事实），定性待 lead。
- **B-3（低）· 卡片淡入无缓动，属平台限制** — `WidgetRenderer.kt:124` 用固定步进 alpha 0.66/0.84/1（起点 `FADE_START`=0.45，`:123`），RemoteViews 无法下发插值器，只能是阶梯式；§5「缓动统一」在卡片链路无法成立。建议：在 spec 注明该例外，避免后续按字面「整改」。置信度：高。

## C. minSdk=26 上的 API 可用性风险（含 desugaring 盲区、@ApiSince 方法）

### 构建口径

- `app/build.gradle.kts:8` compileSdk=36、`:12` minSdk=26、`:13` targetSdk=36、`:34-41` Java 17 / jvmTarget 17；根 `build.gradle.kts:2-3` AGP 8.5.2 / Kotlin 1.9.24。
- **未启用 coreLibraryDesugaring**：对全仓 `*.gradle` / `*.gradle.kts` / `gradle.properties` 搜 `desugar|coreLibraryDesugaring` 无命中（ops_grep status=completed）。
- 依赖含 `glance-appwidget 1.1.0`，但 `app/src/main` 内仅 3 处注释提及 Glance（`app/src/main/java/com/lighttodo/app/widget/TodoWidgetReceiver.kt:19`、`app/src/main/java/com/lighttodo/app/widget/WidgetRenderer.kt:21`、`app/src/main/java/com/lighttodo/app/widget/WidgetUpdater.kt:6`），无任何 import —— 运行时全部走 RemoteViews。

### desugaring 盲区核对：无

- `java.time` 在 minSdk=26 原生可用，故以下用法不依赖 desugaring：`app/src/main/java/com/lighttodo/app/reminder/ReminderSchedule.kt:5-9`（Instant/LocalDate/LocalTime/ZoneId/ChronoUnit）与 `:82`；`app/src/main/java/com/lighttodo/app/ReminderSettingsActivity.kt:35-37`；`app/src/main/java/com/lighttodo/app/ui/IosPicker.kt:19-20`、`:73`/`:89`（YearMonth.of(...).lengthOfMonth()）。
- 未使用任何需要 desugaring 的 API：`List.of / Map.of / Set.of / copyOf / Stream. / Collectors. / Optional / requireNonNullElse / .strip( / .repeat( / datesUntil` 全仓搜无命中（命中的 `toList()`/`isEmpty()` 均为 Kotlin stdlib）。

### SDK_INT 守卫（逐处先判断后调用）

- `app/src/main/java/com/lighttodo/app/widget/TodoWidgetService.kt:139` —— setViewLayoutHeight（API 31）仅在 `SDK_INT >= S` 时调用；`:412` 在 `< S` 直接 return，挡住 `:429`。
- `app/src/main/java/com/lighttodo/app/widget/TodoWidgetService.kt:326` —— isFallbackLineSpacing（API 28）在 `>= P` 分支内。
- `app/src/main/java/com/lighttodo/app/widget/WidgetRenderer.kt:102` —— setFloat("setAlpha")（API 31）在 `>= S` 时才启用淡入；`:404-405`、`:458-459` FLAG_IMMUTABLE（API 23）带 `>= M` 守卫；`:418-422` 模板 PendingIntent 在 `>= S` 用 FLAG_MUTABLE、否则 FLAG_IMMUTABLE。
- `app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt:1211` —— isFallbackLineSpacing 在 `>= P` 分支内。
- `app/src/main/java/com/lighttodo/app/reminder/ReminderScheduler.kt:176-191` —— canScheduleExactAlarms / ACTION_REQUEST_SCHEDULE_EXACT_ALARM（API 31）在 `>= S` 分支内，`< S` 恒 true。
- `app/src/main/java/com/lighttodo/app/reminder/ReminderNotifier.kt:77` —— canPostPromotedNotifications（API 36）带 `>= 36` 判断；`:188` 在 `< 36` 直接 return，挡住 `:200 hasPromotableCharacteristics`；`:167 setShortCriticalText` 与 `:176 EXTRA_REQUEST_PROMOTED_ONGOING` 均在 API 36 分支内。
- `app/src/main/java/com/lighttodo/app/ReminderSettingsActivity.kt:473` —— POST_NOTIFICATIONS 运行时请求在 `>= TIRAMISU`；`:480`、`:524-526` —— ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS / canPostPromotedNotifications 在 `>= 36` 分支内。
- `app/src/main/java/com/lighttodo/app/MainActivity.kt:202` —— requestPinAppWidget（API 26）带 `>= O` 守卫；minSdk=26 使之恒真，冗余但无害。
- `app/src/main/AndroidManifest.xml:6,8,9` 的 POST_PROMOTED_NOTIFICATIONS(API 36)、USE_EXACT_ALARM(API 33)、SCHEDULE_EXACT_ALARM(API 31) 属声明式权限，旧系统忽略，不构成崩溃风险。

### RemoteViews / 组件安全

- 所有 set* 调用（`app/src/main/java/com/lighttodo/app/widget/TodoWidgetService.kt:99-153`、`app/src/main/java/com/lighttodo/app/widget/WidgetRenderer.kt:103-383`）均落在 RemoteViews 白名单内（setViewVisibility / setTextViewText / setTextColor / setTextViewTextSize / setViewPadding / setInt / setOnClickFillInIntent / setOnClickPendingIntent / setPendingIntentTemplate / setRemoteAdapter / setEmptyView / setFloat / setViewLayoutHeight）。
- 全仓无 `Context.registerReceiver` 调用（ops_grep 无命中），故不存在 API 34 的 RECEIVER_EXPORTED 强制要求。
- `app/src/main/res/xml/todo_widget_info.xml:12-13` 与 `app/src/main/res/xml/todo_widget_info_dual.xml:12-13` 的 targetCellWidth/Height（API 31+）在旧桌面被忽略，非致命；minWidth/minHeight=110dp 与 `app/src/main/java/com/lighttodo/app/widget/CardStyle.kt:112-113` 的 250×110 兜底量级一致。

**C 结论：未发现 minSdk=26 上的 API 越界调用；未启用 desugaring 也未造成盲区（java.time 原生可用、无 Java 8+ 集合/流 API 使用）。置信度：高（静态代码 + 构建配置）。**

## D. 回执摘要

1. app/src/main/java/com/lighttodo/app/widget/TodoWidgetService.kt:244-245 ↔ app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt:907-914 — 尺寸取值口径不同（firstPositive vs maxOf）— launcher 上报 MIN≠MAX — 预览改用 firstPositive — 高
2. app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt:937-938 — header 估算用 scaledDensity，卡片用 density（TodoWidgetService.kt:278,284）— fontScale≠1.0 — 改用 density — 高
3. app/src/main/java/com/lighttodo/app/widget/CardStyle.kt:84,102（同 :91,109）— 同值双份常量，人工同步 — 任一处单独改动 — PREVIEW_* 引用卡片侧常量 — 高（当前无差异）
4. app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt:927-929 — 预览尺寸被额外 coerceIn/coerceAtLeast，卡片无 — 窄屏或 options 缺失走 250×110 兜底 — 只夹外框或注释说明 — 中
5. app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt:1074 ↔ TodoWidgetService.kt:384-388 — 首行超限时 break 判据不同 — 首行高度 > 可用高度 — 统一判据 — 中
6. app/src/main/java/com/lighttodo/app/widget/TodoWidgetService.kt:335,338 ↔ WidgetSettingsActivity.kt:960,976 — 奇数 rowSpacingDp 时行内边距差 1px — rowSpacingDp∈{1,3,5,7,9,11} — 统一表达式 — 中
7. app/src/main/java/com/lighttodo/app/ui/IosSlider.kt:112-114 — DecelerateInterpolator 非 spec 两种曲线 — 拖动滑块滑动动画 — 统一 EASE — 高（事实）
8. app/src/main/java/com/lighttodo/app/WidgetSettingsActivity.kt:1320 / ui/IosSwitch.kt:170 / ui/IosRadioButton.kt:93 / ui/IosSlider.kt:214 / WidgetSettingsActivity.kt:1235 / app/src/main/res/anim/*.xml — 写死毫秒（§5 按字面即违规）— 页面/开关/弹层动画 — 由 lead 界定 §5 适用范围或改读 animMs — 高（事实）
9. app/src/main/java/com/lighttodo/app/widget/WidgetRenderer.kt:124 — 卡片淡入为阶梯 alpha、无缓动（RemoteViews 限制）— API≥31 淡入 — spec 注明例外 — 高
10. 字号/圆圈/摘要/列表内边距/行宽同源；animMs 为卡片与列表项动效唯一时长来源；C 节 API 守卫与 desugaring — 未发现问题 — — — 高
11. 未查 — 真机/模拟器实测（禁跑 gradle/adb）、fontScale≠1 与 MIN≠MAX 的实际 launcher 行为、glance-appwidget 依赖是否可清理 — — — —

## E. 整改状态（2026-12-01，v1.2.0 收尾）

| 回执 | 状态 | 落点 |
| --- | --- | --- |
| 1 尺寸取值口径 firstPositive vs maxOf | 已修 | `WidgetSettingsActivity.firstPositive`（MIN 优先）+ `previewCellDp()` |
| 2 header 用 scaledDensity | 已修 | `previewListAreaPx()` 改用 `resources.displayMetrics.density` |
| 3 同值双份常量 | 已修 | `CardStyle.PREVIEW_*` 直接引用卡片侧常量 |
| 4 预览额外夹紧（A-4） | 已修 | 拆 `previewCardSizePx()`（外框，可夹紧）与 `previewMeasureSizePx()`（测量，不夹紧） |
| 5 首行超限 break 判据不同 | 已修 | 判据收敛到 `CardStyle.fitRows()`，卡片侧与预览侧共用同一循环；`fit == 0` 时两边各自的处理写在各调用点注释里 |
| 6 奇数 rowSpacingDp 行内边距差 1px | 已修 | 两侧统一 `dp(rowSpacingDp / 2) * 2` |
| 7 IosSlider 用 DecelerateInterpolator | 已修 | 滑块回弹统一 `PathInterpolator(0.25f, 0.1f, 0.25f, 1f)` |
| 8 写死毫秒（§5 按字面即违规） | 已修 | 新增 `ui/IosMotion.kt` 作唯一来源（`EASE` / `TOGGLE_MS` / `SLIDE_MS` / `PAGE_MS`），`IosSwitch` `IosRadioButton` `IosSlider` 与页面转场改为引用；§5 同时补上「XML 动画时长只能留在 XML」的适用边界 |
| 9 淡入为阶梯 alpha、无缓动 | 已记录为文档例外 | `docs/apple-ui-spec.md` §5 末尾「平台例外（RemoteViews）」 |
| 11 三项未查 | 部分完成 | `glance-appwidget` / compose 依赖已删除且编译通过；真机实测、fontScale≠1、MIN≠MAX 的 launcher 行为仍未做 |

| 12 桌面小组件固定深色、不跟随系统深浅色（task-17 A-5） | 已修 | v1.3.0：新增 `widget/WidgetPalette.kt` 作唯一取色入口（用户自定义色 > 令牌色 > Android 12+ 壁纸色），桌面渲染 / 列表项 / 预览三处共用；`LightTodoApp` 注册 `ACTION_CONFIGURATION_CHANGED` 后即时刷新。真机 `cmd uimode night no` / `yes` 双向截图：artifacts/shot/v130_home_light.png（白底黑字）、v130_home_dark.png（黑底白字），均无需重开 App |

验证方式：`:app:compileDebugKotlin` 通过（2026-12-01，EXIT=0；第 8 条整改后重跑仍 EXIT=0，见 .agent-tmp/build22.log）。**桌面视觉等价仍需一次真机对照**——本轮只统一了判据，没有在设备上重跑拉伸与字号用例。

## F. 空状态：预览不再自造待办（2026-12-02）

**现象**：这张卡 0 条待办时，桌面上只有一行提示（`RemoteViews.setEmptyView`），外观页预览却画出 2~3 条内置待办（`SAMPLE_LEFT` / `SAMPLE_RIGHT` / `SAMPLE_ALARM`，文案「买牛奶 / 写周报 / 给妈妈打电话 / 交房租 / 预约体检 / 取快递」）。用户看到的就是「预览凭空多出几条桌面上根本不存在的待办」。

**根因**：`WidgetSettingsActivity.previewRows()`（:1551）在可见列表为空时回退到内置样例行；而桌面渲染路径 `WidgetRenderer` 从来没有样例数据，空列表直接交给 `setEmptyView`。两条路径的空态行为从一开始就不一致——预览是在「演示卡片长什么样」，桌面是在「如实报告 0 条」。

**改法**：空态从「预览自己发明」改成「照抄桌面」。

- 桌面真值·经典：`widget_card.xml:68` / `widget_card_notitle.xml:36` 的 `empty_text` → `strings.xml:37` 的 `widget_empty`（暂无待办，点这里添加）；内边距取 `CardStyle.EMPTY_*`（8/2/8）；`WidgetRenderer` 只下发颜色 `colors.text` 与内边距，**不下发字号**（用布局默认 14sp）。
- 桌面真值·双栏：`widget_dual.xml:75`（左）/ `:151`（右）的 `empty_left` / `empty_right` → `strings.xml:38` 的 `widget_empty_add`（点这里添加）；内边距新增 `CardStyle.DUAL_EMPTY_*`（`CardStyle.kt:61-63`，10/6/6，同一组常量在 `WidgetRenderer.kt:383-385`、`:390-392` 下发）；颜色 `colors.done`，字号 `setTextViewTextSize(DIP, fontSizeSp)`。
- 预览侧：新增 `previewEmpty(column)`（`WidgetSettingsActivity.kt:1330`），文案 / 颜色 / 字号 / 内边距全部取上面同一份资源与常量；`previewColumn`（:1359）在标题行之后 `if (rows.isEmpty())` 直接挂这一行并 return（:1400-1405）；`previewRows`（:1551）删掉样例回退，空表就返回空表。

**真机对照**（OnePlus CPH2747，560 dpi = 3.5 px/dp；卡 #29 为双栏、0 条待办）：

| 指标 | 桌面小组件 | 应用内预览 | 归一化（×0.943） |
| --- | --- | --- | --- |
| 卡片宽×高 | 312.3×146.6 dp | 331.4×153.1 dp | — |
| 标题文字 top | 8.57 dp | 9.43 dp | 8.89 dp |
| 空状态文字 top | 31.14 dp | 33.71 dp | 31.79 dp |
| 空状态文字 left | 10.00 dp | 10.86 dp | 10.24 dp |
| 空状态文字 ink 高度 | 12.0 dp | 12.86 dp | 12.13 dp |
| 空状态文字宽度 | 62.86 dp | 67.71 dp | 63.85 dp |

归一化原因（不是排版 bug）：ColorOS 把 RemoteViews 画在 options 上报的 336 dp 单元格内、左右共留 24 dp 宿主内边距，桌面因此只有 312.3 dp；预览用的是整格 336 dp（再被页面夹到 331.4 dp）。按 312.3 / 331.4 = 0.943 归一化后残留 ≤0.9 dp（≈3 px），全部来自字体栅格化。

**截图**：`artifacts/shot/v140_widget_empty_desktop.png`（桌面，0 条待办）、`artifacts/shot/v140_widget_empty_preview.png`（同一张卡的外观页，同样 0 条待办）、`artifacts/shot/preview_vs_widget_empty.png`（两图按同宽叠放，上=桌面、下=预览）。

**验证**：`:app:compileDebugKotlin` EXIT=0（.agent-tmp/compile.log）、`:app:assembleDebug` EXIT=0，`adb install -r` 后真机截图如上；`grep -r 'SAMPLE_\|买牛奶\|写周报\|给妈妈打电话\|交房租\|预约体检\|取快递' app/src/**/*.kt` 已无命中，`widget_empty` 只剩 1 处 Kotlin + 4 处布局 + 2 处 strings 引用。

**未做**：经典（单栏）卡片的真机对照——这台设备桌面只挂了双栏实例，加一张经典卡片要动用户的桌面布局；经典分支只做了代码级逐项对齐（同一 string、同一 `EMPTY_*` 内边距、同一 `colors.text`、同样不设字号）。

**核对时的设备状态**：对照截图拍摄时卡 #29 确实是 0 条待办——07:14:57 用 `run-as cat` 只读导出的 `databases/light_todo.db` 里 `todos` 表 0 行、`meta.next_todo_id=1`（快照留在 `.agent-tmp/db_backup_071457.db`），所以两张图是同一时刻的真实空态。之后（约 07:19）设备上的数据变为 30 条历史待办、07:20:38 还发生了一次不是本次会话发起的重装；本次会话只做了 `adb install -r`、`screencap`、`run-as cat` 导出，没有写入、删除或恢复任何数据库。

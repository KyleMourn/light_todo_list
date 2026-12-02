# 苹果化自绘图元规范（可落地数值 · v1）

本文件由 lead 维护，是「自绘图元如何复刻 iOS」的唯一数值口径。任何页面凡自绘分组标题、
分隔线、圆角、行高，一律按本文件取值，不要再各自发明。

## 1. 分组与小节标题
- 设置/列表类页面 = 若干 `分组卡片`：浅色白底（深色 #1C1C1E）、**圆角 10dp**、
  左右各 16dp 外边距、**不加阴影**（iOS inset grouped 不用阴影）。
- **小节标题（group header）**：字号 **12sp**、`android:letterSpacing="0.06"`（代码里
  `letterSpacing = 0.06f`）、字重 **500**（`Typeface.create(tf, Typeface.NORMAL)` 不够时用
  500 不可得则用 BOLD 会导致过重，改用 NORMAL + 字距即可）、颜色 `text_secondary`。
- iOS 的 grouped 表头是 13pt **全大写 + 字距**；中文无大小写，**用 12sp + 字距表达同一层级**。
- 位置：位于卡片上方，**左边缘 = 32dp**（页面 16dp + 卡内 16dp），即与「卡片内容的起点」对齐。
  行首有图标时，图标起点就是卡片内容起点；标题**不**跟着图标后面的文字再往右移。
  - 真机实测（OnePlus KB2000，3x 屏 = 1dp/3px）：
    · 首页：卡片左边缘 x=48px(16dp)，卡内圆点/内容起点 x=96px(32dp)，而分组标题「我的卡片」
      墨迹落在 x=58px(≈16dp) —— 曾是没有缩进的违规处，**已修（task-21：缩进 16dp → 32dp）**。
    · 首页复测（OnePlus CPH2747，560dpi ≈ 3.5px/dp）：分组标题「我的卡片」墨迹 x=114px(32.6dp)，
      卡片行前导元素起点 x=112px(32dp) —— 两者对齐，合规。
    · 外观页：分组标题「预览/文字/内容」墨迹 x=96px(32dp)，与卡片内容起点一致 —— 这是正确基准。
    · 提醒页：「重复」墨迹 x=103px(≈32dp) —— 正确。
  - 也就是说：标题既不跟卡片外边缘对齐（16dp 太左），也不跟行内图标后面的文字对齐（太右），
    而是跟卡片内容起点（32dp）对齐。
- **禁止**：小节标题用 13sp 且无字距/无字重差异 —— 那会使它比卡内 17sp 正文弱得没有层级，
  看起来像说明文字（当前实现的缺陷）。

## 2. 发丝分隔线（hairline）
- 厚度 = **1px**（`TypedValue.applyDimension(COMPLEX_UNIT_PX, 1f, dm)` 或直接 `1` px）。
  **不要用 1dp**：3x 屏上 1dp = 3px，比 iOS 的 1/3pt 粗 3 倍，是「不像 iOS」的主要来源之一。
- 颜色：`R.color.divider`（浅色 rgba(60,60,67,0.33) / 深色 rgba(84,84,88,0.6)）。
- 起始缩进：与卡内文字左边缘对齐；行首有图标时 = 卡内 padding + 图标宽 + 12dp。
- **分组卡片内最后一行下方不画线**；分组之间也不画线。

## 3. 文字层级（现有 tokens，勿新增）
- `text_title1` 28sp 大标题（首页滚动前）/ `text_headline` 17sp 导航栏标题（`Text.NavTitle`）与导航动作（`Text.NavAction`，brand 色，如「编辑」「完成」）
- `text_headline` 17sp 卡片/列表主文本 / `text_body` 17sp 行名称
- **导航标题 17sp（v2 改）**：v1 用 22sp，实际比 iOS 的 17pt nav title 大一档，压在 44dp 栏里显得挤；
  首页大标题仍用 28sp，但它在滚动区间里会淡出并让位给 17sp 的导航标题（见 §8 大标题折叠）。
- `text_footnote` 13sp 次要说明 / `text_caption` 12sp 小节标题与最小说明
- 行内结构：`名称(text_body) + 弹簧 + 当前值(text_body, text_secondary) + ›(text_body, text_tertiary)`
- **不要新增 sp 字号**；层级一律用上表 + 颜色 + 字距组合表达。

## 4. 圆角与内边距
- **圆角令牌按「用在哪」命名（v2 改名，旧 `radius_sm/md/lg/xl` 已删除）**：
  | 令牌 | 值 | 用在哪 |
  |---|---|---|
  | `radius_card` | 10dp | 分组卡片、卡内行（`bg_card`/`bg_row`/`bg_check_row`） |
  | `radius_control` | 12dp | 输入框（`bg_input`）、分段控件（`bg_segment_*` 除外，它是 pill） |
  | `radius_alert` | 14dp | 居中确认弹窗（`bg_dialog`，iOS alert 观感，v1 的 20dp 偏圆） |
  | `radius_sheet` | 12dp | 底部 sheet 顶部两角（`bg_sheet`） |
  | `radius_large` | 16dp | 大卡片、App 内小组件预览 |
  | `radius_pill` | 100dp | 胶囊按钮、色块、开关轨道、sheet 把手 |
  上一轮的 `radius_sm`(10dp) 注释写「小标签」却拿来当卡片圆角，语义与用法错位，改值时无法判断
  会影响谁；这次按用途改名，**新代码不要再用 sm/md/lg 这类按大小的命名**。
- 内边距：分组卡片 10dp 圆角；卡内左右 padding 16dp（`card_padding_h`）；单行最小高度 56dp；
  **行上下 padding 11dp（`row_padding_v`，v2 新增令牌）**。
- 底部 sheet：顶部两角 12dp、把手 36×4dp（`bg_sheet_handle`，fill_tertiary）、`space_24` 高把手区、
  底部 padding = `space_8` + 系统栏 inset。面板必须贴屏幕底、横向铺满（见 §8）。
- **页面左右留白也一律 16dp**（`card_padding_h`）：卡片是 MATCH_PARENT，页面留白就是卡片外边距。
  `page_padding_h`(20dp) 只允许出现在「卡片不是满宽」的地方；页面根容器改用 20dp 会让该页所有
  行内文字比别的页多缩进 4dp（编辑页曾经如此，与其他页不齐）。
- 按钮/输入框沿用现有 `bg_*` drawable，不要改圆角体系。

## 5. 自绘控件的插值（已定，勿改）
- 缓动必须用 `PathInterpolator(0.42f, 0f, 0.58f, 1f)`（ease-in-out）或 `(0.25f,0.1f,0.25f,1f)`（≈ ease），
  或 v2 新增的 `IosSpring`（欠阻尼弹簧的闭式解，见 §8）。**不允许其他插值器**（`DecelerateInterpolator`
  这类系统曲线已全部退役）。
- 开关 / 单选 / 滑块 / 滚轮吸附一律用弹簧（`TOGGLE_SPRING` / `SLIDE_SPRING` / `WHEEL_SPRING`），
  匀速 ease 只剩页面转场、淡入淡出、按压收缩这类不需要回弹的场合（v1 全部用 200ms ease，少了
  iOS 那种「到位后再轻轻一顿」的手感）。
- 时长分两类，别混为一谈：
  1. **卡片动效**（桌面小组件的淡入 / 列表项进出）**必须**由 `config.animMs` 驱动 —— 它同时是用户可见的设置项，不得写死。
  2. **App 内 UI 动效**（页面转场、开关/单选/滑块的插值动画）统一取 `ui/IosMotion.kt` 的 `PAGE_MS` / `TOGGLE_MS` / `SLIDE_MS` 与 `EASE`（单一来源，别再各写一份），取值按 iOS 观感：转场 180–260ms、控件切换 200ms、按压反馈 90/120ms。这些值**不再逐个改读 animMs** —— 把设置页的「卡片动效时长」当成全 App 动画总开关，会让控件手感随用户设置漂移。
  3. **非动效的延时不算动效**：如落盘防抖 `postDelayed(applyLater, 260L)`，与本节无关。
- 新写动效时不要新增裸字面量，也不要再抄一份缓动曲线：新时长加到 `IosMotion` 并注明它是「iOS 观感取值」。
- **平台例外（RemoteViews）**：桌面小组件的淡入只能是阶梯式 alpha（`WidgetRenderer.kt` 从 `FADE_START` 起 0.66 / 0.84 / 1），`RemoteViews` 无法下发插值器，本节的插值器要求对它不适用；也不要为此改成整卡重下发。
- **XML 动画的时长留在 XML**：`res/anim/*.xml`（dialog 200/140ms、fade 220ms、slide 260ms）是动画资源，引用不到 Kotlin 常量。它们与 `IosMotion.PAGE_MS`(180ms) 定位不同（activity 转场 vs 外观页内子页切换），不要强行并成同一个数，改一侧时手动对齐另一侧。

## 6. 小组件取色规则（v1.3.0）
- **唯一入口**：卡片上的任何颜色都来自 `widget/WidgetPalette.kt` 的 `WidgetPalette.resolve(context, config)`，返回 `WidgetColors(background, text, done)`。桌面渲染（`WidgetRenderer`）、列表项（`TodoWidgetService`）、App 内预览（`WidgetSettingsActivity.previewColors`）三处共用，**不要再各自读 `config.textColor`** —— 三处各读一份正是 v1.2.0 之前桌面卡片与预览不同步的原因。
- **优先级**：`useSystemColors == false` → 用用户选的 `config.textColor / doneTextColor / backgroundColor`；否则读 `values` / `values-night` 的令牌色（`card_bg` / `text_primary` / `text_secondary`）。用户点过任一色块写回时必须同时置 `useSystemColors = false`，否则会被系统色盖掉。
- **壁纸取色**（`useWallpaperColor`，仅 Android 12+）：主色按 `WALLPAPER_TINT_RATIO = 0.18` 混进**底色**，文字色不掺。混完用 WCAG 相对亮度差校验，小于 `MIN_LUMINANCE_GAP = 0.30` 就放弃壁纸色、回落到令牌色 —— 壁纸是亮色时白字会糊，这一条是硬门槛。取不到壁纸色（壁纸色为空 / ROM 不给 / 低版本）静默回落，不弹任何提示。
- **透明度**：`config.backgroundColor` 的 alpha 在取色结果之上统一生效（`WidgetPalette.withAlpha`），令牌底色与壁纸掺色都适用；RGB 仍按上面的优先级，别把用户选色的 RGB 带进跟随系统分支。
- **「卡片背景」页的联动**：`useWallpaperColor == true` 时 `WidgetSettingsActivity` 把色块行连同上方分隔线一起收起（220ms `IosMotion.EASE`，高度与透明度同步）；在本页选色时同一次 `copy` 里置 `useWallpaperColor = false`、`useSystemColors = false`，已选颜色保留。反过来，外观页关掉「跟随系统深浅色」时必须同时置 `useWallpaperColor = false`（进「卡片背景」页时再做一次归一化兜老配置）：壁纸色只在令牌底色上才有落点，否则页面会停在开关灰着却是开的死状态。
- **分隔线**只由文字色推导：`CardStyle.dividerColor(colors.text)`。别为深浅色另加一套 divider 令牌。
- **配置默认值**：`useSystemColors` 默认 `true`、`useWallpaperColor` 默认 `false`。老实例没有这两个键 → 读出来就是跟随系统（刻意的行为变更，不是 bug）。
- **切换即时生效**：`LightTodoApp` 在 `onCreate` 注册 `ACTION_CONFIGURATION_CHANGED`（manifest 静态注册从 API 26 起收不到），收到后 `WidgetUpdater.updateAll`。新增的「会受深浅色影响的取色点」不必自己注册监听，统一靠这一条。
## 7. 硬约束
- 源码改动一律用 ops 文件工具（`ops_edit_file`/`ops_write_file`），**禁止 shell 文本替换**（中文会按 GBK 读坏）。
- 注释用中文，写「为什么」不写「是什么」。
- **队友不要跑 gradle、不装 SDK、不用 adb** —— 构建与真机验证由 lead 负责。
- 只改自己任务的 writeScopes 里的文件；需要新 token 时不要动 styles.xml/dimens.xml/colors.xml，
  在布局 XML 里内联属性、或在代码里用已有 token 组合。
- **列表视口高度只有一个来源**：卡片里列表的可用高度由 `TodoWidgetService.fitViewport` 按整行累加算出，再由 `WidgetRenderer.bakeViewport` 烘进整卡 RemoteViews。不要给它乘「安全系数」—— `MIN_HEIGHT` 就是卡片本身（v1.3.1 删掉了 `VIEWPORT_SAFETY = 0.76`，乘它等于白扔 24% 高度）。预览侧 `WidgetSettingsActivity.previewListAreaPx()` 必须用同一份预算，否则预览行数与桌面不一致。
- **RemoteViews 里改不了字距**：`setLetterSpacing` 不是 `@RemotableViewMethod`，值只能写在 `widget_row.xml`。改它必须同步 `CardStyle.ROW_LETTER_SPACING` 与预览 `previewRow()`，否则折行宽度变了会让预览与桌面差一行。
- **临时产物一律写进 `artifacts/`**：`adb exec-out uiautomator dump` / `screencap` 的输出走 shell 重定向时不进沙箱审批，写到仓库根会留下散落文件（已发生过）。截图与 dump 放 `artifacts/shot/`、`artifacts/ui_*.xml`。

## 8. 弹簧与手势（v2 新增）
iOS 的「顺滑」一半来自曲线，一半来自**跟手**。v1 只有固定时长 + 贝塞尔，没有位置反馈、没有
回弹、也没有任何跟手拖拽；v2 把这两块补上，全部收进 `ui/IosMotion.kt` 与两个手势工具类。

### 8.1 IosSpring：欠阻尼弹簧的闭式解
- `class IosSpring(damping: Float, durationMs: Long) : TimeInterpolator`，**零依赖**，不用
  `androidx.dynamicalanimation`（项目零第三方依赖）。
- 公式：`zeta = damping.coerceIn(0.05f, 0.98f)`、`omega = 4f / (zeta * seconds)`、
  `omegaD = omega * sqrt(1 - zeta^2)`，位移
  `raw(t) = 1 - e^(-zeta*omega*t) * (cos(omegaD*t) + zeta*omega/omegaD * sin(omegaD*t))`。
  `getInterpolation` 返回 `raw(t) / raw(1)` —— 不归一化的话动画起点直接是 0.几，控件会「跳一下」。
- **为什么用闭式解**：真弹簧要解微分方程/逐帧积分，而 `ValueAnimator` 只接受 `TimeInterpolator`；
  闭式解给出「位移对时间的解析函数」，既能在任意时刻精确求值，也能被系统统一驱动。
- **看图必须夹紧**：欠阻尼会过冲到 1 以上，画开关滑块 / 单选内圆时一律 `fraction.coerceIn(0f,1f)`
  后再乘距离，否则滑块会冲出轨道（v2 改之前是匀速，没有这个问题）。
- 现用参数（时长同时是动画总长，`duration()` 会按系统动画缩放取 0）：
  | 常量 | 阻尼 | 时长 | 用于 |
  |---|---|---|---|
  | `TOGGLE_SPRING` | 0.72 | 200ms | 开关、单选打点；也是按压抬起的回弹 |
  | `SLIDE_SPRING` | 0.75 | 240ms | 滑块点按轨道归位 |
  | `WHEEL_SPRING` | 0.90 | 200ms | 滚轮吸附（阻尼取高，只为「轻轻一顿」，不能越过一格） |
  | `SHEET_SPRING` | 0.90 | 320ms | sheet 升起 |
  | `ROW_SPRING` | 0.90 | 220ms | 列表行出现/收起（见 8.4） |
- **动效开关**：`IosMotion.animationsEnabled(context)` 读 `Settings.Global.ANIMATOR_DURATION_SCALE`；
  为 0 时 `duration()` 返回 0，`animate()` 直接给终态、`reveal()` 直接可见。别再逐处判断开关。

### 8.2 IosBackGesture：左边缘跟手返回
- `IosBackGesture.attach(activity, onBack)`：在 decorView 末尾叠 16dp 宽透明竖条；只在屏幕**左边缘**
  起手，且同时在 `systemGestureExclusionRects` 里登记屏幕中线上下各 100dp，避免被系统返回手势抢走。
- 跟手：`content.translationX` 跟随手指（不再乘阻尼），并临时抬 `elevation = 8dp` 制造「页面浮起来」。
- 判定：横向位移必须 `dx > slop` 且 `|dx| > |dy|`；竖向起手立即放弃，避免和滚动抢事件。
- 松手：位移超过屏宽 **32%**（`DISMISS_FRACTION`）或速度超过 **700dp/s**（`FLING_DP`）算通过；
  通过则 240ms `EASE_IN_OUT` 推到屏外后 `finish()` + `overridePendingTransition(0,0)`（转场动画由本手势
  接管，不能再让主题叠一层）；不通过用 `IosSpring(0.9f, 260f)` 弹回 0。
- 页面内有子页返回（外观设置）时传 `onBack = { goBack() }`：走页内导航而不是关 Activity。
  **这条路径同样要关主题转场**：`goBack()` 在栈底会 `finish()`，如果只关 Activity 那条分支关了转场，
  手势推走页面后窗口还会再播一次 `slide_out_right`，而且 `content` 的位移会先复位成 0，
  观感是「滑走 → 弹回原位 → 再滑走」两次动画。`complete()` 里统一判 `activity.isFinishing`：
  已完成就 `overridePendingTransition(0,0)`（且不要复位位移，否则会闪一帧完整页面），
  未完成才复位位移给页内新页面用。
- 手势拖走的只是本页 `content`，窗口背景仍是 `bg_page`，所以拖开时露出的是一片页面底色（不是上一页）。
  这是当前取舍：真要露出上一页得把四个二级页做成 `windowIsTranslucent` + 根布局自绘底色，改动面更大。
- 用它的页面：首页之外的四页（卡片详情、编辑待办、外观设置、提醒设置）。**首页不接**（没有返回目标）。

### 8.3 IosSheet：底部 sheet
- `IosSheet.show(activity, content)`：`Dialog` + `R.style.SheetDialog`（透明背景、`windowIsFloating=false`、
  关掉系统 dim，遮罩自己画）。选色、选排序、选重复方式、iOS 滚轮选择器都走这套。
- 结构：全屏 `FrameLayout` = 遮罩（点击关闭）+ 底部面板（`bg_sheet`，贴底铺满）；面板顶部
  24dp 把手区里放 36×4dp 胶囊（`bg_sheet_handle`），底部 padding = `space_8` + 系统栏 inset。
- 升起：遮罩 220ms `EASE` 到 alpha 1；面板 `translationY` 从「面板高，至少屏高 1/4」到 0，用 `SHEET_SPRING`。
- 下拉关闭：在把手区拖拽跟手，`scrim.alpha = 1 - dy / 面板高`（遮罩随位移变淡，不是分段跳变）；
  松手位移超过面板高 1/4 或速度超过 **800dp/s** 就关，否则弹簧归位。系统返回键同样走 `dismissAnimated()`。
- 关闭：面板 220ms `EASE_IN_OUT` 落到屏底 + 遮罩淡出，然后 `dismissNow()`，最后回调 `onDismissed`。
  不要直接 `dismiss()`（会连遮罩一起瞬消）。
- 居中确认弹窗（`AlertDialog`/`bg_dialog`）**保留居中形态**，只统一圆角（`radius_alert` 14dp）与
  `Anim.Dialog` 进出动画；删除确认、重命名这类必须看清上下文的场景不用 sheet。

### 8.4 按压与列表
- `IosMotion.pressable(view, scale=0.96f)`：按下 90ms 缩到 96%，抬起用 `TOGGLE_SPRING` 弹回。
  返回 `false` 保留原 `onClick`。用于：首页卡片行与空态按钮、外观设置所有可点行、编辑页的
  删除行 / 提醒行 / 置顶行。**不要**给可拖拽/可侧滑的 RecyclerView 行加（手势冲突）。
- `IosMotion.reveal(view, index)`：`alpha 0→1` + `translationY 12dp→0`，`ROW_MS` + `EASE`，
  延迟 `index * 30ms` 且上限 180ms（行数多时不会越排越久）。首页卡片渲染走它。
- 列表整体（卡片详情）行增删沿用 RecyclerView 默认 `DefaultItemAnimator`，时长读 `config.animMs`
  —— 它属于「卡片动效」，与 App 内 UI 动效分开（§5）。

### 8.5 首页大标题折叠
- 结构：根 `FrameLayout` = `ScrollView#scroll`（`paddingTop = bar_height`）+ 叠在上层的透明导航栏
  （`nav_title` 初始 alpha 0）。
- `setOnScrollChangeListener` 里 `t = (scrollY / bar_height).coerceIn(0,1)`：导航标题 alpha = t，
  大标题 alpha = 1 - t，且大标题 `translationY = scrollY * 0.35`（视差上移，比单纯淡出更像 iOS）。
- 阈值取 `bar_height`(44dp)：滚过一栏高之前完成交接，不需要额外常量。

### 8.6 XML 动画与 Kotlin 常量的对应
XML 时长改不了运行时开关，只能与 `IosMotion` 手动对齐；动一边必须看另一边：
| XML | 时长/曲线 | Kotlin 侧定位 |
|---|---|---|
| `anim/slide_in_right.xml` | 260ms ease | activity push 的入场（新页从右侧推入） |
| `anim/slide_out_right.xml` | 260ms ease-in-out | activity pop 的出场（当前页向右滑出） |
| `anim/slide_in_left.xml` / `slide_out_left.xml` | 260ms ease / ease-in-out | **已不再被引用**：原用于「被盖住的页左移 30% + 透明到 0.7」的视差，因返回时闪烁被摘掉，文件保留以便回溯 |
| `anim/dialog_in.xml` / `dialog_out.xml` | 200ms / 140ms | 居中 alert，配 `radius_alert` |
| `anim/fade_in.xml` / `fade_out.xml` | 220ms | 遮罩级淡入淡出 |

**只让上层页动**：`Anim.Push` 里 `activityOpenExitAnimation` 与 `activityCloseEnterAnimation` 都是
`@null`。给被盖页做视差会留下一个可复现的闪烁——它在被盖住时停在 -30% / 0.7 的中间态，
返回时系统先把窗口变换复位成 0 / 1，再按 `slide_in_left` 从 -30% / 0.7 补间，于是下层页在
返回头一两帧突然变暗再回正（真机 1272×2772 抓帧复现过）。现在下层页全程静态、满不透明，
只有上层页滑动，露出来的就是已经画好的那一页。

页内子页切换（`WidgetSettingsActivity.setPage`）同理只动位置不动透明度：`setPage` 是先扔掉
旧页再装新页，任何 `alpha = 0` 起步的淡入都必然出现「整屏只剩底色」的一帧，那就是用户说的
「闪一下」。现在是整页横向滑入 6% 屏宽（进入二级页从右、返回从左，方向由 `nextPageFromRight`
决定），180ms `PAGE_MS`。

### 8.7 转场「播两次」的三种成因（v2 第四轮全量排查）
一次页面切换只允许一段位移。以下三种写法都会让两段动画同时开跑，观感是「闪一下 / 跳一下」：
1. **自绘手势之后没关主题转场**：手势已经把页面推出屏外，再让窗口播 `closeExit` 就会
   「滑走 → 弹回原位 → 再滑走」。跟手返回的 `complete()` 里两条分支（`onBack != null` 走页内、
   `onBack == null` 直接 `finish()`）在栈底 `finish()` 时都必须 `overridePendingTransition(0,0)`。
2. **一边 `finish()` 一边 `startActivity()`**：旧页的 `closeExit` 与新页的 `openEnter` 同时跑。
   `CardDetailActivity.onNewIntent` 换卡片就是这种：现在先起新页、再把自己 `finish()` +
   `overridePendingTransition(0,0)`，旧页在新页滑入时保持静止（新页还要用干净 Intent 重建，
   桌面给的 `CLEAR_TOP|NEW_TASK` 会被系统投递回原实例）。
3. **窗口转场与页内视图动画同时跑**：`setPage` 的 6% 位移发生在 `onCreate` 首次装配时，
   会叠在窗口的 push 上；两者方向一致、读作一段加速位移，实测可接受，暂不特殊处理。

排查口径：所有 `finish()` / `startActivity()` 站点成对检查；`Anim.Push` 只有 `slide_out_right`
一条出场动画，任何额外的手绘位移都要配 `overridePendingTransition(0,0)`。

## 9. 文字层的统一（v2 第三轮）
- **字重只用两档**：`sans-serif`（正文）与 `sans-serif-medium`（标题/按钮/大数值）。
  全 App 不再出现 `Typeface.BOLD`：中文 BOLD 笔画会糊，西文数字又比 iOS 的 semibold 重一档。
  外观页「字号」页的大数值（14 sp）、自定义颜色弹层标题、弹层确认按钮已从 BOLD 改成
  `Typeface.create("sans-serif-medium", Typeface.NORMAL)`，与导航栏、小节标题同一档。
- **导航标题只有 17sp 一档**（`Text.NavTitle`）：`Text.PageTitle`(22sp) 已删除，
  只留一个档位，四页的导航栏高度与标题基线才不会各走各的。
- **首页页脚提示**（`R.id.hint`）：左对齐、`paddingStart/End = card_padding_h`（32dp）、
  `marginTop = space_16`、文案 `@string/home_hint_more`（「桌面长按空白处可添加更多卡片」）。
  原来是居中的长句，换行后第二行悬在空格中间，观感与卡片文字完全不对齐。
- **编辑待办页标题框**：`android:inputType="textMultiLine"` + `imeOptions="actionDone"`。
  只用 `text` 时 Android 会顺手 `setSingleLine(true)`，长标题变成一行横向滚动、首尾被裁
  （这是 v1 的真 bug）。TextWatcher 里还要剥掉粘贴进来的 `\n`：标题只存一行，
  否则小组件行会提前断行。
- **分组列表行文字一律对齐 32dp**：提醒页曾把「重复」标题包进卡片里、勾选行又多一层
  内边距（16+16），文字落在 48dp；现在标题在卡外、卡片只留 `paddingBottom`，
  勾选行满宽（iOS 的选中蓝底本就铺满整行）。

## 10. 滑动与提醒入口的文案（v2 第五轮）

- **卡片行右滑 = 切换完成状态**，文案与底色跟着行的当前状态走：
  未完成 → 绿色 `@color/success` + 「完成」（`@string/swipe_done`）；
  已完成 → 橙色 `@color/icon_orange` + 「取消完成」（`@string/swipe_undo`）。
  左滑仍是红色「删除」。之所以要区分：文案写死「完成」时，已完成的行滑下去
  看到的是「完成」、结果却被打回未完成，颜色与文字都在骗人。
- **滑动回调不要用位置取数据**：`onChildDraw` / `onSwiped` 里 `bindingAdapterPosition`
  可能是 `NO_POSITION`（自适应更新期间），此时取 `rows[position]` 会拿到错的行、
  或者取不到，文案就退回默认值。行自己在 `bindRow` 里缓存 `TodoItem`（`RowHolder.item`），
  回调直接用缓存。
- **编辑待办页的提醒摘要**：只判断 `reminder != null` 不够。指定日期过了那个时刻
  就没有下一次（`ReminderSchedule.nextTrigger()` 返回 null），此时 `summary()`
  只能算出「已过期」，于是从没开过闹钟的待办也显示过期。现在的判据是
  「有提醒且 `nextTrigger()` 非空」，否则一律显示 `@string/rem_preview_off`（「未开启提醒」），
  图标同步换成 `ic_alarm_off`。关闭提醒时库里存的是 null（`ReminderSettingsActivity.persist()`），
  所以两种情况都会落到同一个文案。

## 11. 滑动底色的画法与删除时序（v2 第六轮）

滑动时那层红/绿底和「完成」「删除」字样是画在 **RecyclerView 的画布**上（`onChildDraw`），
不是行自己的背景。这带来两个必须守住的规矩：

1. **只给还在列表里的行画底**。左滑删除后这一行已经不在 `adapter.rows` 里，
   如果回收动画期间还继续整块重画，红色会留在画布上擦不掉——下一行上移只盖住一部分，
   观感就是「删除已生效，红色底和『删除』字样又闪一下」。所以画之前先确认 `rows` 里还有这个 id。
2. **左滑删除要先把行从列表里摘掉，再落库删**（`rows.removeAt` + `notifyItemRemoved`）。
   只 `notifyItemChanged` 的话，`ItemTouchHelper` 会把这行播一段「滑回原位」的 recover 动画，
   红底跟着重画一遍，正好叠在上一条的残影上。右滑切完成态不摘行，回收动画保留（红/绿底随位移收回去是正常的）。

空态提示统一由 `syncEmpty()` 判断（读 `adapter.rows`），滑动摘行与数据刷新共用同一处，
否则删到空列表时会出现「列表空了但『先添加一条吧』没出来」的一帧。

## 12. 页内导航的拖动底衬（v2 第七轮）

外观设置是「一个 Activity 装多级页面」：页内导航整页重建，被盖住的上一级在 `setPage` 里就被换掉了。
窗口虽然是半透明的，但拖动时露出来的是窗口外层（卡片详情），不是页内上一级——所以不能只靠
`windowIsTranslucent`，必须给底衬贴一张「上一页」的截图。

- 截图时机：`setPage` 的最开头、`setContentView` 之前截当前窗口（`decor.draw` 到位图，
  先 `drawColor(bg_page)` 补上系统栏区域；截之前把 `content.translationX` 临时归零，
  否则上一步 180ms 滑入没跑完会截到偏移的图）。
- 栈规则：进入下一级 → 压栈一张；返回上一级 → 出栈一张；栈底清空底衬，这时露出窗口外层的
  上一页（卡片详情）才是对的。底衬由 `IosBackGesture.setBackdrop` 贴图，截不到图时退回
  `setOpaqueBehind` 的纯底色兜底。
- 不显式 `recycle()`：底衬 `ImageView` 可能还引用着旧图，回收后再画一帧会抛
  `Canvas: trying to use a recycled bitmap`；断开引用交给 GC 即可（一张整屏 ARGB 约 14MB，
  页内最多两三级，内存可接受）。

## 13. 跟手返回的收尾（v2 第八轮）

拖动过程中露出的底衬是静止的截图，收尾这一段必须「一口气落位」，任何多余的动画都会被看成
「划到快结束抽搐一下」。三条规矩：

1. **上一级不再滑入**：页面已经被手指整页拖走，`setPage` 重建出来的上一级如果还做 6% 屏宽的
   入场位移（方向是由左往右），观感就是「页面滑走后上一页先歪一下再回正」。手势路径给
   `goBack(fromGesture = true)`，由 `suppressPageAnim` 关掉这一档；`‹` 按钮与系统返回键不受影响。
2. **不为「原地不动」补 240ms**：手指已经把页面拖到屏外（`translationX >= screenW`）时，
   `complete()` 里那段从 screenW 到 screenW 的收尾动画等于让画面静止 240ms 再「啪」地换页，
   现在直接走 `settleAtEnd()`。
3. **回弹不许过冲**：`settleBack` 用阻尼 0.9 的弹簧，理论上仍有极小过冲，位移钳到 `>= 0`；
   页面往左抖 1px 在视觉上就是一次「抽」。


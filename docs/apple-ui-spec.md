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
- `text_title1` 28sp 大标题（首页）/ `text_title2` 22sp 导航栏标题
- `text_headline` 17sp 卡片/列表主文本 / `text_body` 17sp 行名称
- `text_footnote` 13sp 次要说明 / `text_caption` 12sp 小节标题与最小说明
- 行内结构：`名称(text_body) + 弹簧 + 当前值(text_body, text_secondary) + ›(text_body, text_tertiary)`
- **不要新增 sp 字号**；层级一律用上表 + 颜色 + 字距组合表达。

## 4. 圆角与内边距
- 分组卡片 圆角 10dp；卡内左右 padding 16dp（`card_padding_h`）；单行最小高度 44dp；行上下 padding 11dp。
- **页面左右留白也一律 16dp**（`card_padding_h`）：卡片是 MATCH_PARENT，页面留白就是卡片外边距。
  `page_padding_h`(20dp) 只允许出现在「卡片不是满宽」的地方；页面根容器改用 20dp 会让该页所有
  行内文字比别的页多缩进 4dp（编辑页曾经如此，与其他页不齐）。
- 按钮/输入框沿用现有 `bg_*` drawable，不要改圆角体系。

## 5. 自绘控件的插值（已定，勿改）
- 缓动必须用 `PathInterpolator(0.42f, 0f, 0.58f, 1f)`（ease-in-out）或 `(0.25f,0.1f,0.25f,1f)`（≈ ease）。**不允许其他插值器**（`DecelerateInterpolator` 这类系统曲线已全部退役）。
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

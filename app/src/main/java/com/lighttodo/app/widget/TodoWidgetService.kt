package com.lighttodo.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.lighttodo.app.R
import com.lighttodo.app.data.TodoItem
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.data.sortForDisplay
import com.lighttodo.app.reminder.ReminderSchedule
import com.lighttodo.app.util.AppLog

/**
 * 卡片内列表的数据源：ListView 集合控件，能在桌面卡片里直接上下滑动查看全部待办。
 *
 * 每个 appWidgetId 一个工厂实例；行内点击用 fillInIntent 把「点哪个控件、对哪条待办」
 * 填进模板 PendingIntent，避免为每一行单独创建 PendingIntent。
 */
class TodoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        TodoViewsFactory(
            applicationContext,
            intent.getIntExtra(WidgetRenderer.EXTRA_WIDGET, 0),
            intent.getIntExtra(WidgetRenderer.EXTRA_COLUMN, 0)
        )
}

class TodoViewsFactory(
    private val context: Context,
    private val appWidgetId: Int,
    private val column: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<TodoItem> = emptyList()
    private var config: WidgetConfig = WidgetConfig()

    /**
     * 取色结果，与 config 一起在 onDataSetChanged 里刷新。
     *
     * 列表项不直接读 config 的颜色：那些字段可能是「跟随系统」状态下的陈旧默认值，
     * 真实颜色由 WidgetPalette 统一解析（含深浅色与壁纸色）。
     */
    private var colors: WidgetColors = WidgetColors(
        WidgetConfig.DEFAULT_BACKGROUND,
        WidgetConfig.DEFAULT_TEXT_COLOR,
        WidgetConfig.DEFAULT_DONE_COLOR,
        // 只是首帧的占位值，真正取色统一走 WidgetPalette.resolve（含深浅色 token）
        0xFFFF3B30.toInt()
    )

    /** 上一轮估算时算出的 label 可用宽度；行尾摘要是否显示也按它判断，保证估算与渲染一致。 */
    private var labelWidthPx = 0

    /**
     * 当前尺寸下每行文字最多折几行（0 表示不限制）。
     *
     * 桌面不会告诉适配器列表区真实有多高，只能按单元格尺寸估；长标题一旦折出十几行，
     * 单行就比整块卡片还高，桌面会在卡片底边把它切开，露出半行字。这里按可用高度算出
     * 每行最多折几行，多出来的用省略号收尾（点开编辑页仍可看全文），保证看到的永远是完整行。
     */
    private var labelMaxLines = 0

    /**
     * 每条待办在被测量时算出的行高（px），与 items 一一对应。
     *
     * 桌面渲染卡片用的是「宿主进程」的字体度量，和这里（应用进程）量出来的会差几像素，
     * 差一点就够让下一条的头顶露出半行。既然量出来的高度由我们说了算，就把每条行的
     * 高度也钉成这个值：列表内容的总高正好等于视口高度，视口边界和行边界严格对齐，
     * 静止时永远不会露出半行。
     */
    private var rowHeights: IntArray = IntArray(0)

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val t0 = android.os.SystemClock.elapsedRealtime()
        config = WidgetConfigStore.load(context, appWidgetId)
        colors = WidgetPalette.resolve(context, config)
        val newestFirst = config.sortMode == WidgetConfig.SORT_NEWEST_FIRST
        val all = TodoRepository.get(context).snapshot(appWidgetId)
        // 双栏卡片每个 ListView 只取自己那一栏；经典卡片 column 恒为 0，等于全量
        val inColumn = if (column == 1) all.filter { it.column == 1 } else all.filter { it.column != 1 }
        // 关掉「显示已完成」时，已完成条目不进列表（数据不删，只是不展示）
        val visible = if (config.showDone) inColumn else inColumn.filter { !it.done }
        // 列表里放全部条目（靠滚动看），另外算一个「停在整行之间」的视口高度写回卡片，
        // 这样静止时最后一行不会被卡片底边切成半行。
        val display = sortForDisplay(visible, newestFirst, config.sinkDone)
        items = display
        applyViewportHeight(fitViewport(display))
        val since = TodoWidgetReceiver.lastToggleAt
        if (since > 0) {
            AppLog.i(
                "LightTodoPerf",
                "factory bind w=$appWidgetId build=${android.os.SystemClock.elapsedRealtime() - t0}ms " +
                    "sinceToggle=${t0 - since}ms"
            )
        }
    }

    override fun onDestroy() = Unit

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews? {
        val item = items.getOrNull(position) ?: return null
        val view = RemoteViews(context.packageName, R.layout.widget_row)
        val size = config.fontSizeSp.toFloat()
        val density = context.resources.displayMetrics.density
        fun dp(value: Float) = (value * density + 0.5f).toInt()

        view.setViewVisibility(R.id.circle, View.VISIBLE)
        view.setTextViewText(R.id.circle, if (item.done) "●" else "○")
        view.setTextColor(R.id.circle, if (item.done) colors.done else colors.text)
        // 圆圈比文字大一号，只留右侧间距：上下再留内边距会把行高顶到 80px，
        // 行高一旦变大，卡片里能放下的行数就少，最后一行就会被列表视口切成半行。
        val circleSize = (size + CardStyle.CIRCLE_SIZE_EXTRA).coerceAtLeast(CardStyle.CIRCLE_MIN_SIZE)
        view.setTextViewTextSize(R.id.circle, TypedValue.COMPLEX_UNIT_DIP, circleSize)
        view.setViewPadding(R.id.circle, 0, 0, dp(CardStyle.CIRCLE_PADDING_END_DP.toFloat()), 0)

        view.setTextViewText(R.id.label, styled(item.title))
        view.setTextColor(R.id.label, if (item.done) colors.done else colors.text)
        view.setTextViewTextSize(R.id.label, TypedValue.COMPLEX_UNIT_DIP, size)
        // 行数上限：setMaxLines 属于 @RemotableViewMethod，RemoteViews 可以反射调用；
        // 配合 XML 里的 ellipsize=end，超长标题只截显示，不会溢出到卡片底边被切成半行。
        if (labelMaxLines > 0) {
            view.setInt(R.id.label, "setMaxLines", labelMaxLines)
        }

        // 行尾提醒摘要：未完成且提醒已启用才显示，只填文字不挂点击（整行原有行为不变）
        // 摘要显不显示与「量行高」共用同一个判据，否则探针和真实渲染折行数不一致（见 alarmFits）。
        if (alarmFits(item)) {
            view.setViewVisibility(R.id.alarm, View.VISIBLE)
            view.setTextViewText(R.id.alarm, ReminderSchedule.summary(item.reminder!!))
            // 提醒已作废（指定某天已过）且还没完成 → 摘要标红，其它情况保持次要色
            val overdue = ReminderSchedule.isExpired(item.reminder!!)
            view.setTextColor(R.id.alarm, if (overdue) colors.overdue else colors.done)
            view.setTextViewTextSize(
                R.id.alarm,
                TypedValue.COMPLEX_UNIT_DIP,
                (config.fontSizeSp - CardStyle.ALARM_SIZE_DELTA).toFloat()
            )
        } else {
            view.setViewVisibility(R.id.alarm, View.GONE)
        }

        val vPad = dp(config.rowSpacingDp / 2f)
        view.setViewPadding(R.id.row, 0, vPad, 0, vPad)
        // 行高钉成测量值：见 rowHeights 的注释，这样视口边界与行边界一致，不会露出半行。
        rowHeights.getOrNull(position)?.let { pinned ->
            // setViewLayoutHeight 是 API 31 才加进 RemoteViews 的方法。minSdk 是 26，老系统上
            // 直接调用会让桌面在渲染这张卡时报 NoSuchMethodError（卡片整块空白），
            // 所以老系统放弃「钉行高」，把滚动交回给列表自己处理。
            if (pinned > 0 && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                view.setViewLayoutHeight(R.id.row, pinned.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            }
        }

        // 行内三个落点：圆圈=勾选、文字=编辑、整行其余部分=新建
        view.setOnClickFillInIntent(
            R.id.circle,
            fillIn("toggle", item.id, item.column)
        )
        view.setOnClickFillInIntent(
            R.id.label,
            fillIn("edit", item.id, item.column)
        )
        view.setOnClickFillInIntent(R.id.row, fillIn("add", item.id, item.column))
        return view
    }

    private fun fillIn(action: String, todoId: Long, itemColumn: Int): Intent =
        Intent()
            .putExtra(WidgetRenderer.EXTRA_ITEM_ACTION, action)
            .putExtra(WidgetRenderer.EXTRA_WIDGET, appWidgetId)
            .putExtra(WidgetRenderer.EXTRA_TODO, todoId)
            .putExtra(WidgetRenderer.EXTRA_COLUMN, itemColumn)

    /**
     * RemoteViews 没有设置字重的现成方法，用带 StyleSpan 的 CharSequence 代替：
     * 只影响字重，不影响字号与行高，换卡片尺寸时观感一致。
     */
    private fun styled(text: String): CharSequence {
        if (!config.bold || text.isEmpty()) {
            return text
        }
        return android.text.SpannableString(text).apply {
            setSpan(
                android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                0,
                text.length,
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    /**
     * 行尾提醒摘要要占的宽度；窄卡片（双栏）里挤不下时返回 0，表示这一行不显示摘要文字。
     *
     * 双栏卡片单栏只有 110dp 上下，日期时间（「11-29 22:09」）比正文还宽；如果硬塞，
     * label 会被压到只剩几个像素，中文变成一字一行竖排。宁可只留正文，也不让文字竖着排。
     */
    private fun alarmWidthPx(
        labelWidth: Int,
        alarmText: String,
        paint: android.text.TextPaint,
        alarmPadding: Int
    ): Int {
        if (labelWidth <= 0 || alarmText.isEmpty()) return 0
        val width = paint.measureText(alarmText).toInt() + alarmPadding
        val remain = labelWidth - width
        // 至少给正文留出三个汉字宽，否则摘要抢走全部空间
        return if (remain >= (labelWidth * 0.45f).toInt()) width else 0
    }

    /**
     * 这一行要不要显示行尾提醒摘要：与渲染时同一套判据（宽度不够就整条不显示）。
     *
     * 量行高时必须用同一个判据。探针若以为摘要占了位，label 会窄一截、多折一行，
     * 量出来的行高就比桌面上真正画出来的高一行；视口跟着变高，卡片底部又会露出半行。
     */
    private fun alarmFits(item: TodoItem): Boolean {
        val reminder = item.reminder ?: return false
        if (!reminder.enabled || item.done) return false
        val density = context.resources.displayMetrics.density
        val paint = android.text.TextPaint().apply {
            isAntiAlias = true
            // 卡片上所有文字都用 DIP（不随系统字号缩放），测量也必须用 density，否则会和实际渲染对不上。
            textSize = (config.fontSizeSp - CardStyle.ALARM_SIZE_DELTA).coerceAtLeast(CardStyle.ALARM_MIN_SIZE) * density
            typeface = if (config.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        }
        val pad = (CardStyle.ALARM_PADDING_START_DP * density + 0.5f).toInt()
        return alarmWidthPx(labelWidthPx, ReminderSchedule.summary(reminder), paint, pad) > 0
    }

    /**
     * 估算「能在卡片里完整放下的整行」占多高，返回列表容器该用的高度（px，0 表示不接管）。
     *
     * 桌面只把「单元格」尺寸交给适配器，宿主给 ListView 的真实高度是拿不到的；而宿主给的
     * 高度通常不是行高的整数倍，静止时最后一行就会被切成半行。这里按 options 估出可用高度，
     * 从第一条开始累加整行、超出就停 —— 返回值正好落在两行之间，于是列表既能上下滚动看全部，
     * 静止时又不会露出半行。
     */
    private fun fitViewport(all: List<TodoItem>): Int {
        labelWidthPx = 0
        labelMaxLines = 0
        rowHeights = IntArray(0)
        val dm = context.resources.displayMetrics
        val density = dm.density
        fun dp(value: Float) = (value * density + 0.5f).toInt()

        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        // MIN_* 是当前这一格给内容的高度，MAX_* 是单元格本身（含宿主留白），
        // 拿 MAX 会把预算算大，最后一行照样被切。
        val wDp = firstPositive(minW, maxW)
        val hDp = firstPositive(minH, maxH)
        // 拿不到尺寸（部分桌面不给 options）就全量显示，交回给列表自己滚动
        if (wDp <= 0 || hDp <= 0) {
            AppLog.i(
                "LightTodoFit",
                "id=$appWidgetId no-options minW=$minW maxW=$maxW minH=$minH maxH=$maxH"
            )
            return 0
        }

        val widthPx = (wDp * density).toInt()
        // options 报的「单元格」尺寸就是卡片布局时的高度：桌面先把 RemoteViews 按单元格
        // 尺寸排版，再把整块按比例缩到卡片里（本机 CPH2747：单元格 336x157dp = 1176x549px，
        // 卡片实测 1093x514px，缩放 0.928）。量到的行高、写回的高度都是排版 px，一起被缩放，
        // 所以这里直接用单元格高度算可用空间，不要再折一次。
        val heightPx = (hDp * density).toInt()
        val listWidth =
            if (config.dual) (widthPx - dp(CardStyle.DUAL_DIVIDER_WIDTH_DP.toFloat())) / 2 else widthPx
        // 列表左右内边距由 CardStyle 统一，与桌面真实渲染下发的那份完全相同
        val listPad = CardStyle.pad(if (column == 1) 1 else 0)
        val listPadH = dp(listPad.rowsStart.toFloat()) + dp(listPad.rowsEnd.toFloat())
        val circlePx =
            dp((config.fontSizeSp + CardStyle.CIRCLE_SIZE_EXTRA).coerceAtLeast(CardStyle.CIRCLE_MIN_SIZE))
        val labelWidth =
            (listWidth - listPadH - circlePx - dp(CardStyle.CIRCLE_PADDING_END_DP.toFloat()))
                .coerceAtLeast(dp(24f))
        labelWidthPx = labelWidth

        val textPaint = android.text.TextPaint().apply {
            isAntiAlias = true
            // 与 getViewAt / probe 行保持同一把尺子：那边用 COMPLEX_UNIT_DIP 下发字号，
            // 1dp = density px；这里若用 scaledDensity，系统字体放大时测量值会虚高（fontScale=1.3 → +30%），
            // 导致标题提前省略号、行尾提醒误判放不下、视口每行少算 1-2 行。
            textSize = config.fontSizeSp * dm.density
            typeface = if (config.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        }

        // 顶部标题行：竖向 padding 8dp + 一行文字；底部再留 4dp 余量，
        // 估算只要偏大一点点，最后一行就会超出去又被切成半行。
        val headerPx = dp(8f) + (textPaint.textSize * 1.1f).toInt()
        val listPadV = dp(2f) + dp(4f)
        // 这里曾经乘一个 0.76 的「安全系数」，因为当时把 MAX_HEIGHT 当成卡片高度 ——
        // 那是格子外框（含宿主留白），比卡片大 31%，按它算出来的视口会伸到卡片外面。
        // 改用 MIN_HEIGHT 之后两者就是同一块地方：本机 options 报 157dp（549px），
        // 卡片里列表区实测 440px，这里算出来 433px，只差几 px。
        // 继续乘 0.76 等于白扔 24% 的高度：右栏 7 条待办只排得下 2 条。
        // 真正防「露半行」的是「按整行累加」出来的视口高度（CardStyle.fitRows），不是打折。
        val available = heightPx - headerPx - listPadV - dp(4f)
        if (available <= 0) return 0

        // 行高用真实的 row 布局量：StaticLayout 估出来的值比桌面实际渲染小 ~10px/行，
        // 差一行就会露出半行。这里 inflate 一份模板（必须挂一个 FrameLayout 才会保留
        // layout_weight 等 LayoutParams），按 getViewAt 完全相同的字号、圆圈尺寸、
        // 内边距设置好，再用列表给子项的宽度去 measure，量到的就是桌面上的真实行高。
        val probeRoot = android.widget.FrameLayout(context)
        val probe = android.view.LayoutInflater.from(context).inflate(R.layout.widget_row, probeRoot, false)
        val probeRow = probe as android.view.ViewGroup
        val probeLabel = probe.findViewById<android.widget.TextView>(R.id.label)
        val probeCircle = probe.findViewById<android.widget.TextView>(R.id.circle)
        val probeAlarm = probe.findViewById<android.widget.TextView>(R.id.alarm)
        probeLabel.setTextSize(
            android.util.TypedValue.COMPLEX_UNIT_DIP,
            config.fontSizeSp.toFloat()
        )
        probeLabel.setLineSpacing(0f, CardStyle.ROW_LINE_SPACING)
        // 单行高度：includeFontPadding=false + lineSpacingMultiplier=1.0 时，行高就是 fontMetrics 的高度。
        val fontMetrics = probeLabel.paint.fontMetrics
        val lineHeightPx = kotlin.math.ceil((fontMetrics.descent - fontMetrics.ascent).toDouble())
            .toInt().coerceAtLeast(1)
        probeCircle.setTextSize(
            android.util.TypedValue.COMPLEX_UNIT_DIP,
            (config.fontSizeSp + CardStyle.CIRCLE_SIZE_EXTRA).coerceAtLeast(CardStyle.CIRCLE_MIN_SIZE)
        )
        probeCircle.setPadding(0, 0, dp(CardStyle.CIRCLE_PADDING_END_DP.toFloat()), 0)
        probeCircle.text = "○"
        probeAlarm.setTextSize(
            android.util.TypedValue.COMPLEX_UNIT_DIP,
            (config.fontSizeSp - CardStyle.ALARM_SIZE_DELTA).coerceAtLeast(CardStyle.ALARM_MIN_SIZE).toFloat()
        )
        // 探针是 App 进程里的普通 TextView：API 28+ 默认开启 fallbackLineSpacing，中文/○ 走
        // 系统 CJK 回退字体时会把回退字体的行距也算进行高，量出来的行高比桌面（launcher 侧的
        // RemoteViews）真正渲染的高 3dp —— 桌面每行因此被钉到 84px，而 App 内预览量到 75px，
        // 从第二行起就出现 9px 的累计错位。关掉它，两侧量到的行高才一致。
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            probeLabel.isFallbackLineSpacing = false
            probeCircle.isFallbackLineSpacing = false
            probeAlarm.isFallbackLineSpacing = false
        }
        // 行间距滑块是加在 row 上的上下 padding，量行高时要一起算进去。
        // 注意 bind 时是 setViewPadding(R.id.row, 0, vPad, 0, vPad)，左右内边距也被清零，
        // 所以这里必须同样清零：留着 XML 的 2dp/3dp，标签会窄 17px 提前换行，
        // 行高估大一行，最后一行就又被切了。
        val vPad = dp(config.rowSpacingDp / 2f)
        // 一条整行最多能折几行：可用高度减去行上下 padding（row 的 S/2 × 2 + label 的 2dp × 2）。
        // 算出来之后探针和真实渲染用同一个上限，量到的行高才和桌面上真正画出来的一致。
        val rowPadV = vPad * 2 + dp(2f) * 2
        labelMaxLines = ((available - rowPadV).coerceAtLeast(lineHeightPx) / lineHeightPx)
            .coerceIn(1, CardStyle.MAX_LABEL_LINES)
        probeLabel.maxLines = labelMaxLines
        probeLabel.ellipsize = android.text.TextUtils.TruncateAt.END
        probeRow.setPadding(0, vPad, 0, vPad)
        val rowWidth = (listWidth - listPadH).coerceAtLeast(dp(40f))
        val widthSpec = android.view.View.MeasureSpec.makeMeasureSpec(
            rowWidth,
            android.view.View.MeasureSpec.EXACTLY
        )
        val heightSpec = android.view.View.MeasureSpec.makeMeasureSpec(
            0,
            android.view.View.MeasureSpec.UNSPECIFIED
        )

        fun rowHeight(item: TodoItem): Int {
            probeLabel.text = item.title
            val reminder = item.reminder
            if (reminder != null && alarmFits(item)) {
                probeAlarm.text = ReminderSchedule.summary(reminder)
                probeAlarm.visibility = android.view.View.VISIBLE
            } else {
                probeAlarm.text = ""
                probeAlarm.visibility = android.view.View.GONE
            }
            probeRow.measure(widthSpec, heightSpec)
            return probeRow.measuredHeight
        }

        // 行高是「量」出来的，不是按 lineH 推的：圆圈字号、label 上下 2dp、row 的 S/2 都会叠进去，
        // 8 行文字实测 452px，不是 8×50=400px。所以先按上面的估算定个上限，再逐行收紧，
        // 直到「最高的一行」也塞得进可用高度 —— 否则这一行会被列表视口从中间切开，露出半行字。
        fun measureAll(): List<Int> {
            probeLabel.maxLines = labelMaxLines
            return all.map { rowHeight(it) }
        }

        var heights = measureAll()
        while (labelMaxLines > 1 && heights.any { it > available }) {
            labelMaxLines--
            heights = measureAll()
        }
        rowHeights = heights.toIntArray()
        // 判据只留一份（CardStyle.fitRows），预览侧调的是同一个函数：
        // 以前两边各写一遍循环，改一处忘另一处就会对同一条待办给出不同答案。
        val (fit, used) = CardStyle.fitRows(available, heights)
        // 装得下就铺满可用高度；装不下就停在最后一条完整行的底部，剩下的条目交给滚动。
        // 高度 = 最后一条整行的底 + 列表自己的上内边距（要和 WidgetRenderer 里设的一致）。
        // 多给一点，视口就会宽到把下一条行头顶出来（实测多给 4dp 时下方多露 13px 的半行）。
        val listTopPx = if (config.dual) dp(listPad.rowsTop.toFloat()) else 0
        val areaPx = if (fit > 0 && fit < all.size) used + listTopPx else available
        AppLog.i(
            "LightTodoFit",
            "id=$appWidgetId minW=$minW maxW=$maxW minH=$minH maxH=$maxH density=$density " +
                "dual=${config.dual} col=$column " +
                "n=${all.size} fit=$fit avail=${available}px used=${used}px area=${areaPx}px header=${headerPx}px " +
                    "maxLines=$labelMaxLines lineH=$lineHeightPx h0=${heights.firstOrNull() ?: 0}px"
        )
        return areaPx
    }

    /**
     * 把算好的高度经「部分更新」写回卡片里的列表容器。
     *
     * 值没变就不发：部分更新会让宿主重新绑一次列表，不设防会「更新 → 重绑 → 再更新」递归下去。
     * 整卡重建时 WidgetRenderer 会清掉记录，让新布局里的默认高度重新被接管。
     */
    private fun applyViewportHeight(areaPx: Int) {
        if (areaPx <= 0) return
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
        val areaId = when {
            !config.dual -> if (config.showTitle) R.id.list_area else R.id.rows
            column == 1 -> R.id.right_area
            else -> R.id.left_area
        }
        // 高度变了就重发整卡：部分更新（partiallyUpdateAppWidget）在 ColorOS 桌面上会被整份
        // 丢掉，只改高度永远落不到屏幕上。整卡 RemoteViews 里带着同一个 setViewLayoutHeight
        // 才会被真正 inflate 出来 —— 那条路径读的就是这里记下的值（WidgetRenderer.bakeViewport）。
        if (WidgetViewport.appliedHeight(context, appWidgetId, column) != areaPx) {
            WidgetViewport.rememberHeight(context, appWidgetId, column, areaPx)
            AppLog.i("LightTodoFit", "apply id=$appWidgetId col=$column area=${areaPx}px via deferred render")
            scheduleFullRender(context, appWidgetId)
            return
        }
        // 值没变：隔一秒重发一次部分更新，防止宿主把上一次的整卡 inflation 顺手盖回来。
        if (!WidgetViewport.shouldApply(appWidgetId, column, areaPx)) return
        AppLog.i("LightTodoFit", "apply id=$appWidgetId col=$column area=${areaPx}px view=0x${Integer.toHexString(areaId)}")
        // 载体布局必须真的含有目标 id：用 widget_row 当载体时，宿主找不到 left_area/right_area，
        // 只会在 logcat 里丢一句 "Possibly notifying updates for nonexistent view Id" 然后什么也不做。
        val carrierId = when {
            !config.dual -> if (config.showTitle) R.layout.widget_card else R.layout.widget_card_notitle
            else -> R.layout.widget_dual
        }
        val partial = RemoteViews(context.packageName, carrierId)
        partial.setViewLayoutHeight(areaId, areaPx.toFloat(), TypedValue.COMPLEX_UNIT_PX)
        AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(appWidgetId, partial)
    }

    /**
     * 延后一次整卡重绘。
     *
     * 不能在这里当场调用 WidgetRenderer.render：这段代码跑在 onDataSetChanged 里
     * （AppWidgetService 的 binder 线程），当场 updateAppWidget 会让宿主正在进行的 inflate
     * 与随后的数据变更通知互相打架 —— 实测两栏都变成空列表，只剩「点这里添加」。
     * 推到主线程、等这次绑定走完再重绘，宿主收到的就是一份干净的新卡。
     */
    private fun scheduleFullRender(context: Context, appWidgetId: Int) {
        val key = appWidgetId.toString()
        synchronized(pendingRender) { if (!pendingRender.add(key)) return }
        val appContext = context.applicationContext
        handler.postDelayed({
            synchronized(pendingRender) { pendingRender.remove(key) }
            runCatching { WidgetRenderer.render(appContext, appWidgetId, 0) }
                .onFailure { AppLog.w("LightTodoFit", "deferred render failed id=$appWidgetId", it) }
        }, RERENDER_DELAY_MS)
    }

    private val handler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    private fun firstPositive(vararg values: Int): Int = values.firstOrNull { it > 0 } ?: 0

    companion object {
        /** 延后重绘的等待时间：要够长，让触发它的那一次绑定先完整走完。 */
        private const val RERENDER_DELAY_MS = 300L
        /** 同一个卡片已经在排队重绘时不重复排队（两栏各自算高度会各排一次）。 */
        private val pendingRender = HashSet<String>()
        // 行距、每行最大折行数等都由 CardStyle 统一：
        // 行渲染（本文件）、桌面真实渲染（WidgetRenderer）、应用内预览（WidgetSettingsActivity）三处共用同一份数值。
    }
    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id ?: 0L

    override fun hasStableIds(): Boolean = true
}
package com.lighttodo.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.lighttodo.app.R
import com.lighttodo.app.data.TodoItem
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.data.sortForDisplay
import com.lighttodo.app.reminder.AlarmTone
import com.lighttodo.app.reminder.ReminderTone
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
        0xFFFF3B30.toInt(),
        // 行尾铃铛的常规蓝：同样只是占位，真值来自 brand token
        0xFF0A84FF.toInt()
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

    /**
     * 每条待办在测量时折了几行（px 行高的姊妹量），与 items 一一对应。
     *
     * 行高被钉死之后，行内文字必须也正好只排这么多行：桌面进程量出来的宽度可能比这里窄
     * 一两像素，同样的标题就会多折一行 —— 多出来的那一行会被钉死的行高从中间切开，
     * 又变成「半行字」。把 maxLines 设成测出来的行数，多出的文字用省略号收尾，
     * 行框里永远不会出现被裁掉一半的字形。
     */
    private var rowLines: IntArray = IntArray(0)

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
        // 列表里放全部条目（靠滚动看）；容器高度由卡片尺寸决定（CardMetrics / CardBoundary），
        // 这里只负责按真实行高把最后一条完整行钉在容器底部。
        val display = sortForDisplay(visible, newestFirst, config.sinkDone)
        // 交给适配器的只有「完整放得下的行」：列表内容的总高不会超过容器，
        // 桌面就没有可裁切的东西 —— 半行在数据层面就不可能存在（见 fitViewport）。
        val shown = fitViewport(display)
        items = display.take(shown)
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
        // 圆圈是自绘位图（CircleMark），不再用 ○ / ● 字形：字形墨迹会落到 TextView 的度量框之外，
        // 行高又是按「量出来的盒子」钉死的，单行条目正好由圆圈决定行高 → 底弧被行框切掉 4~5px。
        // 位图的墨迹 = 位图边界，行高怎么钉都不会再裁。
        val circleColor = if (item.done) colors.done else colors.text
        view.setImageViewBitmap(
            R.id.circle,
            CircleMark.bitmap(
                CircleMark.diameterPx(size, density),
                CircleMark.strokePx(density),
                circleColor,
                item.done,
                context.resources.displayMetrics.densityDpi
            )
        )
        // 只留右侧间距：上下再留内边距会把行高顶大，卡片里能放下的行数就少，
        // 最后一行就会被列表视口切成半行。
        view.setViewPadding(R.id.circle, 0, 0, dp(CardStyle.CIRCLE_PADDING_END_DP.toFloat()), 0)

        view.setTextViewText(R.id.label, styled(item.title))
        view.setTextColor(R.id.label, if (item.done) colors.done else colors.text)
        view.setTextViewTextSize(R.id.label, TypedValue.COMPLEX_UNIT_DIP, size)
        // 行数上限：setMaxLines 属于 @RemotableViewMethod，RemoteViews 可以反射调用；
        // 配合 XML 里的 ellipsize=end，超长标题只截显示，不会溢出到卡片底边被切成半行。
        // 优先级：这条行测出来的行数 > 全局上限。理由见 rowLines 的注释：
        // 行高是按条钉死的，行内行数也必须按条钉死，两边一致才不会把字切一半。
        val maxLines = rowLines.getOrNull(position)?.takeIf { it > 0 } ?: labelMaxLines
        if (maxLines > 0) {
            view.setInt(R.id.label, "setMaxLines", maxLines)
        }

        // 行尾铃铛：颜色判定与应用内卡片详情页完全同源（ReminderTone：15 分钟内红、过点灰、其余蓝），
        // 只画图标不写时间。显不显示与「量行高」共用同一个判据，否则探针和真实渲染折行数不一致。
        val tone = ReminderTone.of(item.reminder, item.done)
        if (tone != AlarmTone.NONE && alarmFits(item)) {
            view.setViewVisibility(R.id.alarm, View.VISIBLE)
            view.setImageViewBitmap(R.id.alarm, alarmBitmap(tone, colors))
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
        // 铃铛单独一个落点：点它直接进这条待办的提醒页，而不是走整行的「编辑标题」。
        view.setOnClickFillInIntent(
            R.id.alarm,
            fillIn("reminder", item.id, item.column)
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

    /** 行尾铃铛位图：颜色 = 详情页那套三态，尺寸跟卡片字号走；同一张图在一次刷新里被多行复用。 */
    private fun alarmBitmap(tone: AlarmTone, colors: WidgetColors): Bitmap {
        val dm = context.resources.displayMetrics
        val color = when (tone) {
            AlarmTone.SOON -> colors.overdue
            AlarmTone.PAST -> colors.done
            else -> colors.brand
        }
        return AlarmMark.bitmap(
            context,
            AlarmMark.sizePx(config.fontSizeSp.toFloat(), dm.density),
            color,
            dm.densityDpi
        )
    }

    /**
     * 行尾铃铛要占的宽度；窄卡片（双栏）里挤不下时返回 0，表示这一行不显示铃铛。
     *
     * 双栏卡片单栏只有 110dp 上下：铃铛虽窄，但一旦把正文挤到只剩几个像素，中文就会
     * 一字一行竖排。所以保留「至少给正文留 55% 宽」这条老规矩，宁可只留正文。
     */
    private fun alarmWidthPx(labelWidth: Int, iconWidth: Int, alarmPadding: Int): Int {
        if (labelWidth <= 0 || iconWidth <= 0) return 0
        val width = iconWidth + alarmPadding
        val remain = labelWidth - width
        // 至少给正文留出三个汉字宽，否则图标抢走全部空间
        return if (remain >= (labelWidth * 0.45f).toInt()) width else 0
    }

    /**
     * 这一行要不要显示行尾铃铛：与渲染时同一套判据（宽度不够就整条不显示）。
     *
     * 量行高时必须用同一个判据。探针若以为铃铛占了位，label 会窄一截、多折一行，
     * 量出来的行高就比桌面上真正画出来的高一行；视口跟着变高，卡片底部又会露出半行。
     */
    private fun alarmFits(item: TodoItem): Boolean {
        if (ReminderTone.of(item.reminder, item.done) == AlarmTone.NONE) return false
        val density = context.resources.displayMetrics.density
        val iconPx = AlarmMark.sizePx(config.fontSizeSp.toFloat(), density)
        val pad = (CardStyle.ALARM_PADDING_START_DP * density + 0.5f).toInt()
        return alarmWidthPx(labelWidthPx, iconPx, pad) > 0
    }

    /**
     * 量出「卡片里能完整看到的整行」并把行边界钉在容器底部，返回容器该用的高度（px，0 表示不接管）。
     *
     * 容器高度只由卡片尺寸决定（CardMetrics），与内容无关；能看几行仍按整行累加
     * （CardBoundary.pin）。两件事分开之后，勾选完成、增删待办、提醒摘要出现或消失
     * 都不会再让容器缩一截 —— 「勾选完成长待办后右栏整体上移」正是容器高度跟着内容走造成的。
     */
    private fun fitViewport(all: List<TodoItem>): Int {
        labelWidthPx = 0
        labelMaxLines = 0
        rowHeights = IntArray(0)
        rowLines = IntArray(0)
        val dm = context.resources.displayMetrics
        val density = dm.density
        fun dp(value: Float) = (value * density + 0.5f).toInt()

        // 尺寸（卡片多大、标题行多高、容器多高、每行多宽）只有一个来源：CardMetrics。
        // 整卡渲染（WidgetRenderer.bakeViewport）和应用内预览调的是同一个函数，
        // 三处不再各减一套内边距、各估一次标题行。
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val layout = CardMetrics.measure(context, config, column, options)
        if (layout == null) {
            AppLog.i(
                "LightTodoFit",
                "id=$appWidgetId no-metrics dual=${config.dual} col=$column raw=$options"
            )
            return 0
        }
        labelWidthPx = layout.labelWidthPx
        // 能排行的带宽：只由卡片尺寸决定，勾选/增删/提醒变化都不会让它变（缺陷的根就在这）。
        val rowBand = layout.rowBandPx
        val listWidth = layout.listWidthPx
        val listPadH = layout.padHpx
        // 圆圈宽度与 getViewAt 下发的位图同源（CircleMark.diameterPx），预算与真实渲染不会分叉。
        val circlePx = CircleMark.diameterPx(config.fontSizeSp.toFloat(), density)

        // 行高用真实的 row 布局量：StaticLayout 估出来的值比桌面实际渲染小 ~10px/行，
        // 差一行就会露出半行。这里 inflate 一份模板（必须挂一个 FrameLayout 才会保留
        // layout_weight 等 LayoutParams），按 getViewAt 完全相同的字号、圆圈尺寸、
        // 内边距设置好，再用列表给子项的宽度去 measure，量到的就是桌面上的真实行高。
        val probeRoot = android.widget.FrameLayout(context)
        val probe = android.view.LayoutInflater.from(context).inflate(R.layout.widget_row, probeRoot, false)
        val probeRow = probe as android.view.ViewGroup
        val probeLabel = probe.findViewById<android.widget.TextView>(R.id.label)
        val probeCircle = probe.findViewById<android.widget.ImageView>(R.id.circle)
        val probeAlarm = probe.findViewById<android.widget.ImageView>(R.id.alarm)
        probeLabel.setTextSize(
            android.util.TypedValue.COMPLEX_UNIT_DIP,
            config.fontSizeSp.toFloat()
        )
        probeLabel.setLineSpacing(0f, CardStyle.ROW_LINE_SPACING)
        // 单行高度：includeFontPadding=false + lineSpacingMultiplier=1.0 时，行高就是 fontMetrics 的高度。
        val fontMetrics = probeLabel.paint.fontMetrics
        val lineHeightPx = kotlin.math.ceil((fontMetrics.descent - fontMetrics.ascent).toDouble())
            .toInt().coerceAtLeast(1)
        // 探针圆圈与 getViewAt 用同一张自绘位图：量出来的行高必须与桌面真正画出来的一致。
        probeCircle.setImageBitmap(
            CircleMark.bitmap(
                circlePx,
                CircleMark.strokePx(density),
                colors.text,
                false,
                dm.densityDpi
            )
        )
        probeCircle.setPadding(0, 0, dp(CardStyle.CIRCLE_PADDING_END_DP.toFloat()), 0)
        // 探针铃铛用与 getViewAt 同一张位图：图标会顶行高，两侧必须一致（内边距沿用 XML 的 4dp/2dp）。
        probeAlarm.setImageBitmap(alarmBitmap(AlarmTone.ACTIVE, colors))
        // 探针是 App 进程里的普通 TextView：API 28+ 默认开启 fallbackLineSpacing，中文/○ 走
        // 系统 CJK 回退字体时会把回退字体的行距也算进行高，量出来的行高比桌面（launcher 侧的
        // RemoteViews）真正渲染的高 3dp —— 桌面每行因此被钉到 84px，而 App 内预览量到 75px，
        // 从第二行起就出现 9px 的累计错位。关掉它，两侧量到的行高才一致。
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            probeLabel.isFallbackLineSpacing = false
        }
        // 行间距滑块是加在 row 上的上下 padding，量行高时要一起算进去。
        // 注意 bind 时是 setViewPadding(R.id.row, 0, vPad, 0, vPad)，左右内边距也被清零，
        // 所以这里必须同样清零：留着 XML 的 2dp/3dp，标签会窄 17px 提前换行，
        // 行高估大一行，最后一行就又被切了。
        val vPad = dp(config.rowSpacingDp / 2f)
        // 一条整行最多能折几行：可用高度减去行上下 padding（row 的 S/2 × 2 + label 的 2dp × 2）。
        // 算出来之后探针和真实渲染用同一个上限，量到的行高才和桌面上真正画出来的一致。
        val rowPadV = vPad * 2 + dp(2f) * 2
        labelMaxLines = ((rowBand - rowPadV).coerceAtLeast(lineHeightPx) / lineHeightPx)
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

        val measuredLines = ArrayList<Int>(all.size)
        fun rowHeight(item: TodoItem): Int {
            probeLabel.text = item.title
            probeLabel.maxLines = labelMaxLines
            // 铃铛尺寸只跟卡片字号走，与条目无关，所以位图可以复用；这里只切显隐。
            probeAlarm.visibility = if (alarmFits(item)) android.view.View.VISIBLE else android.view.View.GONE
            probeRow.measure(widthSpec, heightSpec)
            // 这一行实际折了几行：渲染侧会把 label 的 maxLines 钉成同一个数（见 rowLines）
            measuredLines.add(probeLabel.lineCount)
            return probeRow.measuredHeight
        }

        // 行高是「量」出来的，不是按 lineH 推的：圆圈字号、label 上下 2dp、row 的 S/2 都会叠进去，
        // 8 行文字实测 452px，不是 8×50=400px。所以先按上面的估算定个上限，再逐行收紧，
        // 直到「最高的一行」也塞得进可用高度 —— 否则这一行会被列表视口从中间切开，露出半行字。
        fun measureAll(): List<Int> {
            probeLabel.maxLines = labelMaxLines
            measuredLines.clear()
            return all.map { rowHeight(it) }
        }

        var heights = measureAll()
        while (labelMaxLines > 1 && heights.any { it > rowBand }) {
            labelMaxLines--
            heights = measureAll()
        }
        // 按整行累加定「能看几行」，再把剩下的高度补给最后一条完整行：
        // 容器高度恒等于 layout.areaPx，裁切线正好落在行边界上 —— 静止时不会露出半行，
        // 勾选完成后容器也不再缩（旧实现把「前几行之和」当容器高度，一勾选就整体上移）。
        val pin = CardBoundary.pin(heights, rowBand)
        // 只保留真正要显示的这几行的高度，并保证没有一行高过带宽：
        // 极端尺寸（字号特别大 / 卡片特别矮）连一行都放不下时，仍然只显示一行，
        // 但把它的行高夹到带宽以内 —— 行框不会再被列表视口切成半行字。
        val shown = if (all.isEmpty()) 0 else pin.fit.coerceAtLeast(1)
        // 行高就用量到的自然高度，不再把剩余高度补到最后一行：容器高度已经恒定
        // （bakeViewport 钉的是 areaPx），补高只会让最后一条的点击/度量框莫名变高、
        // 文字下方留一大片空白。剩余空间就空着，那是卡片留白。
        rowHeights = IntArray(shown) { index ->
            val natural = heights.getOrNull(index) ?: rowBand
            natural.coerceIn(1, rowBand)
        }
        rowLines = IntArray(shown) { index -> measuredLines.getOrNull(index) ?: 0 }
        AppLog.i(
            "LightTodoFit",
            "id=$appWidgetId dual=${config.dual} col=$column n=${all.size} shown=$shown " +
                "card=${layout.cardWidthPx}x${layout.cardHeightPx} header=${layout.headerPx} " +
                "area=${layout.areaPx} band=$rowBand fit=${pin.fit} used=${pin.usedPx} " +
                "extra=${pin.extraPx} maxLines=$labelMaxLines lineH=$lineHeightPx " +
                "h0=${heights.firstOrNull() ?: 0}"
        )
        // 返回值 = 这次要交给适配器的行数（不是容器高度：容器高度由 bakeViewport 烘焙）
        return shown
    }



    companion object {
        // 行距、每行最大折行数等都由 CardStyle 统一：
        // 行渲染（本文件）、桌面真实渲染（WidgetRenderer）、应用内预览（WidgetSettingsActivity）三处共用同一份数值。
    }
    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id ?: 0L

    override fun hasStableIds(): Boolean = true
}
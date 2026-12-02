package com.lighttodo.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import kotlin.math.max

/**
 * 卡片排版尺寸的唯一口径（Android 侧）。
 *
 * 一次 [measure] 就把「这张卡在桌面上占多大、顶部标题行多高、列表容器多高、每行能排多宽」
 * 全算出来，返回一份 [Layout]。三处调用方都用它，不再各自推导：
 *  - [WidgetRenderer] 整卡渲染时把 areaPx 烘进 RemoteViews（bakeViewport）；
 *  - [TodoWidgetService] 适配器按同一份尺寸量行高、钉行边界；
 *  - WidgetSettingsActivity 的应用内预览按同一份尺寸画。
 *
 * 之前这三处各减一套内边距/余量、各估一次标题行高度，任何一处改动都会让预览与桌面分叉，
 * 勾选完成后容器底边上移也是从「各算各的」里长出来的。尺寸只留这一个来源。
 */
object CardMetrics {

    /** 一栏的排版尺寸（px）。 */
    data class Layout(
        /** 内边距用的栏号：经典卡片为 [CardStyle.PREVIEW_CLASSIC]，双栏左 0、右 1。 */
        val column: Int,
        val cardWidthPx: Int,
        val cardHeightPx: Int,
        /** 顶部标题行占的高度（含其上面内边距）。 */
        val headerPx: Int,
        val pad: CardStyle.ColumnPad,
        /** 列表左右内边距之和。 */
        val padHpx: Int,
        /** 列表容器该用的高度：只由卡片尺寸决定，与内容无关。 */
        val areaPx: Int,
        /** 列表上内边距。 */
        val listTopPx: Int,
        /** 能排行的带宽（areaPx - listTopPx）。 */
        val rowBandPx: Int,
        /** 一栏的宽度。 */
        val listWidthPx: Int,
        /** 整行的宽度（listWidthPx - padHpx）。 */
        val rowWidthPx: Int,
        /** 标签可用的宽度（扣掉圆圈与圆圈右侧间距）。 */
        val labelWidthPx: Int,
    )

    /**
     * 桌面报上来的单元格尺寸（px）。MIN_* 是当前这一格给内容的大小，MAX_* 是格子外框，
     * 拿 MAX 会把预算算大，所以 MIN 优先、为 0 才退 MAX。两者都缺返回 null。
     */
    fun cellSizePx(context: Context, options: Bundle?): Pair<Int, Int>? {
        if (options == null) return null
        val wDp = firstPositive(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        )
        val hDp = firstPositive(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        )
        if (wDp <= 0 || hDp <= 0) return null
        val density = context.resources.displayMetrics.density
        return (wDp * density).toInt() to (hDp * density).toInt()
    }

    /** 按桌面报的 options 算排版尺寸；拿不到尺寸返回 null（此时不接管容器高度）。 */
    fun measure(
        context: Context,
        config: WidgetConfig,
        column: Int,
        options: Bundle?
    ): Layout? {
        val (widthPx, heightPx) = cellSizePx(context, options) ?: return null
        return measureSize(context, config, column, widthPx, heightPx)
    }

    /**
     * 已知卡片像素尺寸时算排版尺寸（预览侧用它：尺寸可能来自 options，也可能来自 provider 声明）。
     *
     * [column] 只在双栏卡片里有意义（0 左、1 右）；经典卡片一律按 [CardStyle.PREVIEW_CLASSIC]
     * 取内边距——老代码在经典卡片上错用了双栏左栏的 8/2，标签宽度被算窄，折行位置跟着偏。
     */
    fun measureSize(
        context: Context,
        config: WidgetConfig,
        column: Int,
        cardWidthPx: Int,
        cardHeightPx: Int
    ): Layout? {
        if (cardWidthPx <= 0 || cardHeightPx <= 0) return null
        val dm = context.resources.displayMetrics
        val density = dm.density
        fun dp(value: Float) = (value * density + 0.5f).toInt()

        val padColumn = if (config.dual) (if (column == 1) 1 else 0) else CardStyle.PREVIEW_CLASSIC
        val pad = CardStyle.pad(padColumn)
        val padH = dp(pad.rowsStart.toFloat()) + dp(pad.rowsEnd.toFloat())

        val headerPx = headerHeightPx(context, config, pad)
        val areaPx = CardBoundary.areaPx(
            cardHeightPx,
            headerPx,
            dp(CardBoundary.AREA_MARGIN_DP)
        )
        val listTopPx = dp(pad.rowsTop.toFloat())
        val rowBandPx = CardBoundary.rowBandPx(areaPx, listTopPx)
        if (areaPx <= 0 || rowBandPx <= 0) return null

        // 双栏中间那条 1dp 中缝占宽，与 WidgetRenderer.buildDual 一致
        val listWidth =
            if (config.dual) (cardWidthPx - dp(CardStyle.DUAL_DIVIDER_WIDTH_DP.toFloat())) / 2
            else cardWidthPx
        // 圆圈宽度与 getViewAt 下发的位图同源（CircleMark.diameterPx），预算与真实渲染不会分叉。
        val circlePx = CircleMark.diameterPx(config.fontSizeSp.toFloat(), density)
        val labelWidth =
            (listWidth - padH - circlePx - dp(CardStyle.CIRCLE_PADDING_END_DP.toFloat()))
                .coerceAtLeast(dp(24f))

        return Layout(
            column = padColumn,
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            headerPx = headerPx,
            pad = pad,
            padHpx = padH,
            areaPx = areaPx,
            listTopPx = listTopPx,
            rowBandPx = rowBandPx,
            listWidthPx = listWidth,
            rowWidthPx = (listWidth - padH).coerceAtLeast(dp(40f)),
            labelWidthPx = labelWidth,
        )
    }

    /**
     * 顶部标题行占的高度：标题行上内边距 + max(标题文字, 加号)。
     *
     * 用真实 TextView 量，不拿「字号 × 1.1」去猜——猜大的部分会把容器压矮一行，
     * 猜小的部分会让容器比卡片高、最后一行被卡片底边切掉。隐藏标题的经典卡片
     * 保留那条 8dp 的点击细带（widget_card_notitle.xml 的 top_strip）。
     *
     * 两种 includeFontPadding 取值都量一遍取大值：桌面上那份布局若没关 includeFontPadding，
     * 真实标题行会比这里关掉时高；取大值只会让容器略矮（少一行），不会反过来露出半行。
     */
    fun headerHeightPx(context: Context, config: WidgetConfig, pad: CardStyle.ColumnPad): Int {
        val dm = context.resources.displayMetrics
        fun dp(value: Float) = (value * dm.density + 0.5f).toInt()
        if (!config.dual && !config.showTitle) return dp(CardStyle.HIDDEN_TITLE_STRIP_DP.toFloat())
        val titleTop = dp(pad.titleTop.toFloat())
        val titleLine = max(
            textLineHeightPx(context, config.fontSizeSp, config.bold, false),
            textLineHeightPx(context, config.fontSizeSp, config.bold, true)
        )
        // 加号是粗体、字号与标题相同（WidgetRenderer 下发同一份字号），行高可能比标题高一两 px。
        val addLine = max(
            textLineHeightPx(context, config.fontSizeSp, true, false),
            textLineHeightPx(context, config.fontSizeSp, true, true)
        )
        return titleTop + max(titleLine, addLine)
    }

    /** 一行文字的高度（px）：量真实控件，includeFontPadding 由调用方指定。 */
    private fun textLineHeightPx(
        context: Context,
        sizeSp: Int,
        bold: Boolean,
        withFontPadding: Boolean
    ): Int {
        val probe = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeSp.toFloat())
            // 形参名不能与 View.includeFontPadding 同名：局部变量优先于隐式接收者，
            // 赋值会落到 val 形参上（Val cannot be reassigned）。
            includeFontPadding = withFontPadding
            maxLines = 1
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            // 与卡片侧一致：API 28+ 关掉回退字体行距，否则中文回退字体会把行高量高 2-3dp。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isFallbackLineSpacing = false
            text = "汉"
        }
        val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        probe.measure(unspecified, unspecified)
        return max(probe.measuredHeight, 1)
    }

    private fun firstPositive(first: Int, second: Int): Int = if (first > 0) first else second
}

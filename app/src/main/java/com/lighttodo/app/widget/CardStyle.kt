package com.lighttodo.app.widget

/**
 * 卡片度量与配色集中定义。
 *
 * 「桌面真实渲染」（[WidgetRenderer]）、「卡片内列表测量」（[TodoWidgetService]）与
 * 「应用内预览」（WidgetSettingsActivity）三处共用这一份数值：任何一处改动，
 * 另外两处立刻跟着变，从代码上保证像素级一致，不会再各自漂移。
 *
 * 这里只是把原先分散在各文件里的字面量集中成具名常量，数值一个都没有改动。
 */
object CardStyle {

    // ---------- 经典卡片：内边距（dp，对应 RemoteViews.setViewPadding 的 start / top / end / bottom） ----------

    /** 卡片四周的视觉留白（不是死区：留白放在可点击的子视图内部）。 */
    const val H_PADDING_DP = 6

    /** 隐藏标题时，顶部保留一条可点击的细带（进卡片界面），内容紧跟其下。 */
    const val HIDDEN_TITLE_STRIP_DP = 8

    /** 标题行：左 14、上 2、右 6（bottom 固定为 0）。 */
    const val TITLE_START_PADDING_DP = 14
    const val TITLE_TOP_PADDING_DP = 2
    const val TITLE_END_PADDING_DP = 6

    /** 经典卡片列表：左 4、上 0、右 2（bottom 固定为 0）。 */
    const val ROWS_START_PADDING_DP = 4
    const val ROWS_TOP_PADDING_DP = 0
    const val ROWS_END_PADDING_DP = 2

    /** 空状态文案：左 8、上 2、右 8（bottom 固定为 0）。 */
    const val EMPTY_START_PADDING_DP = 8
    const val EMPTY_TOP_PADDING_DP = 2
    const val EMPTY_END_PADDING_DP = 8

    // ---------- 双栏卡片：内边距与中缝 ----------

    /** 双栏左栏：标题 10/8/2，列表 8/2/2（bottom 固定为 0）。 */
    const val DUAL_LEFT_TITLE_START_DP = 10
    const val DUAL_LEFT_TITLE_END_DP = 2
    const val DUAL_LEFT_ROWS_START_DP = 8
    const val DUAL_LEFT_ROWS_END_DP = 2

    /** 双栏右栏：标题 6/8/8，列表 6/2/8（bottom 固定为 0）。 */
    const val DUAL_RIGHT_TITLE_START_DP = 6
    const val DUAL_RIGHT_TITLE_END_DP = 8
    const val DUAL_RIGHT_ROWS_START_DP = 6
    const val DUAL_RIGHT_ROWS_END_DP = 8

    /** 双栏共用的上内边距：标题行 8dp、列表 2dp（与经典卡片不同）。 */
    const val DUAL_TITLE_TOP_PADDING_DP = 8
    const val DUAL_ROWS_TOP_PADDING_DP = 2

    /** 双栏中间那条竖线的宽度（dp）。 */
    const val DUAL_DIVIDER_WIDTH_DP = 1

    /**
     * 中缝颜色：文字色的 20% 不透明度。
     * 浅色/深色卡片上都看得见，不再硬编码白色（L3）。
     */
    fun dividerColor(textColor: Int): Int = (textColor and 0x00FFFFFF) or 0x33000000

    // ---------- 行渲染（卡片内列表的每一行） ----------

    /** 圆圈字号 = 卡片字号 + 5，且不小于 16（与字号同为 dp 浮点值）。 */
    const val CIRCLE_SIZE_EXTRA = 5f
    const val CIRCLE_MIN_SIZE = 16f

    /** 圆圈只留右侧间距；上下再留内边距会把行高顶大，卡片里能放下的行数就少。 */
    const val CIRCLE_PADDING_END_DP = 6

    /** 行尾提醒摘要字号 = 卡片字号 - 2，且不小于 8。 */
    const val ALARM_SIZE_DELTA = 2
    const val ALARM_MIN_SIZE = 8

    /** 行尾提醒摘要的左内边距（与 widget_row.xml 里 alarm 的 paddingStart 一致）。 */
    const val ALARM_PADDING_START_DP = 4

    /** 与 widget_row.xml 里 label 的 android:lineSpacingMultiplier 保持一致。 */
    const val ROW_LINE_SPACING = 1.0f

    /** 每行最多折几行，再多就交给省略号（点开编辑页看全文）。 */
    const val MAX_LABEL_LINES = 12

    /**
     * 单元格高度 → 列表区真实高度的经验系数。本机桌面报 224dp 单元格（672px），卡片实际
     * 170dp（510px），列表区实测 437px，而按 options 算出来是 572px，比值约 0.764。
     * 取 0.76 让静态视口落在真实底边之内，宁可底部留白也不露出半行。
     */
    const val VIEWPORT_SAFETY = 0.76f

    // ---------- 应用内预览（WidgetSettingsActivity） ----------

    // 下面这几个 PREVIEW_* 一律**引用卡片侧的常量**，不再各写一遍数值。
    // 原因：只读复查（task-17）指出两处同值常量靠人工同步，任一处单独改动就会让预览与桌面
    // 的行数、折行宽度悄悄分叉。写成同一份常量后，改一处两边一起变。

    /** previewColumn 的 column 取值：经典卡片（内边距与双栏不同）。 */
    const val PREVIEW_CLASSIC = -1

    /** 预览每栏最多显示几行；实际行数按卡片高度算（previewMaxRows），这里只是上限。 */
    const val PREVIEW_MAX_ROWS = 6

    /** 预览里单行标题最多折几行；与卡片侧 [MAX_LABEL_LINES] 一致。 */
    const val PREVIEW_MAX_LABEL_LINES = MAX_LABEL_LINES

    /**
     * 预览的可用高度系数，与卡片侧 [VIEWPORT_SAFETY] 取同一个值。
     * 桌面 options 报的单元格高度比卡片里列表区的真实高度大，卡片侧乘它修正；
     * 预览乘同一个系数，行数才和桌面对得上。
     */
    const val PREVIEW_VIEWPORT_SAFETY = VIEWPORT_SAFETY

    /** 桌面还没上报尺寸时的兜底卡片尺寸（dp），取经典 provider 声明的单元格大小。 */
    const val DEFAULT_PREVIEW_WIDTH_DP = 250
    const val DEFAULT_PREVIEW_HEIGHT_DP = 110

    /**
     * 一栏的内边距（dp），字段名与 setViewPadding 的参数一一对应：
     * 标题行 (start, top, end)、列表 (start, top, end)，两者的 bottom 在真实渲染里都是 0。
     */
    data class ColumnPad(
        val titleStart: Int,
        val titleTop: Int,
        val titleEnd: Int,
        val rowsStart: Int,
        val rowsTop: Int,
        val rowsEnd: Int,
    )

    /** 经典卡片（column = [PREVIEW_CLASSIC]）。 */
    val CLASSIC_PAD = ColumnPad(
        titleStart = TITLE_START_PADDING_DP,
        titleTop = TITLE_TOP_PADDING_DP,
        titleEnd = TITLE_END_PADDING_DP,
        rowsStart = ROWS_START_PADDING_DP,
        rowsTop = ROWS_TOP_PADDING_DP,
        rowsEnd = ROWS_END_PADDING_DP,
    )

    /** 双栏左栏（column = 0）。 */
    val DUAL_LEFT_PAD = ColumnPad(
        titleStart = DUAL_LEFT_TITLE_START_DP,
        titleTop = DUAL_TITLE_TOP_PADDING_DP,
        titleEnd = DUAL_LEFT_TITLE_END_DP,
        rowsStart = DUAL_LEFT_ROWS_START_DP,
        rowsTop = DUAL_ROWS_TOP_PADDING_DP,
        rowsEnd = DUAL_LEFT_ROWS_END_DP,
    )

    /** 双栏右栏（column = 1）。 */
    val DUAL_RIGHT_PAD = ColumnPad(
        titleStart = DUAL_RIGHT_TITLE_START_DP,
        titleTop = DUAL_TITLE_TOP_PADDING_DP,
        titleEnd = DUAL_RIGHT_TITLE_END_DP,
        rowsStart = DUAL_RIGHT_ROWS_START_DP,
        rowsTop = DUAL_ROWS_TOP_PADDING_DP,
        rowsEnd = DUAL_RIGHT_ROWS_END_DP,
    )

    /**
     * 按栏取内边距：column 传 [PREVIEW_CLASSIC]（-1）= 经典卡片；0 = 双栏左栏；其它（1）= 双栏右栏。
     * 桌面真实渲染下发、卡片内测量、应用内预览三处都走这一个入口。
     */
    fun pad(column: Int): ColumnPad = when (column) {
        1 -> DUAL_RIGHT_PAD
        PREVIEW_CLASSIC -> CLASSIC_PAD
        else -> DUAL_LEFT_PAD
    }

    /**
     * 能完整放下的行数（fit），以及这些行一共占多高（used，px）。
     *
     * 桌面侧（TodoWidgetService.fitViewport）与应用内预览（WidgetSettingsActivity.previewMaxRows）
     * 共用这一条判据——只要 `used + height > availablePx` 就停，**包括第一行就超限的情况，此时返回 0**。
     * 之所以把它抽出来：两边各写一遍循环，改一处忘了另一处，预览与桌面就会对同一条待办
     * 给出「看得见 / 看不见」两种答案（task-17 回执第 5 条）。
     *
     * 拿到 0 时两边的处理**故意不同**，并且都写在各自的调用点：
     * 桌面这时把这一行照常画出来、被列表底部裁掉一截；预览为了不显示一条空栏，至少要画一行。
     */
    fun fitRows(availablePx: Int, rowHeights: List<Int>): Pair<Int, Int> {
        var used = 0
        var fit = 0
        for (height in rowHeights) {
            if (used + height > availablePx) break
            used += height
            fit++
        }
        return fit to used
    }
}

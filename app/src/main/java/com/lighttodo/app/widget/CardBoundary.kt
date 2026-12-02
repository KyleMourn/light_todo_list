package com.lighttodo.app.widget

/**
 * 卡片显示边界的唯一口径（纯计算，不碰 Android）。
 *
 * 要解决的是一类反复出现的缺陷：「列表容器的高度由内容算出来」。
 * 内容一变（勾选完成让行尾提醒摘要消失、标题折行数变化、增删待办），算出来的高度就跟着变，
 * 容器底边于是在卡片里上下漂移：勾选完成一条长待办后右栏整体上移、卡片底部露出一大块空白，
 * 就是这条路径。
 *
 * 现在拆成两步，各自只依赖一个量：
 *  1. 容器高度 [areaPx] 只由「卡片高度 - 顶部标题行 - 固定开销」决定，与内容无关；
 *  2. 能看到几行 [pin] 仍按整行累加（静止时绝不露半行），但把多出来的那点高度补给
 *     「最后一条完整行」——裁切线落在行边界上，容器高度却始终等于 [areaPx]。
 *
 * 于是「看得见几行」与「容器多高」彻底解耦：勾选、增删、改字号只影响前者，
 * 卡片内的边界永远不动。
 */
object CardBoundary {

    /**
     * 从单元格高度里减掉的固定开销（dp）。
     *
     * 取值沿用改版前实测正确的口径：列表上下内边距 2dp + 4dp、底部再留 4dp 余量。
     * 原来这三项散在 TodoWidgetService.fitViewport 里各减一次，现在合并成一个常量，
     * 由 [areaPx] 统一减掉——预览侧（WidgetSettingsActivity）调同一个函数，不会各减一套。
     */
    const val AREA_MARGIN_DP = 10f

    /** 列表容器的高度（px）：只由卡片高度与顶部标题行决定，与内容无关。 */
    fun areaPx(cardHeightPx: Int, headerPx: Int, marginPx: Int): Int =
        (cardHeightPx - headerPx - marginPx).coerceAtLeast(0)

    /** 真正能排行的带宽（px）= 容器高度 - 列表上内边距。 */
    fun rowBandPx(areaPx: Int, listTopPx: Int): Int =
        (areaPx - listTopPx).coerceAtLeast(0)

    /**
     * 钉好高度的一组行。
     *
     * [heights] 与传入的行数等长，只有最后一条完整行可能被撑高；
     * [fit] = 完整放下的行数，[usedPx] = 撑高之前这几行的自然高度之和，[extraPx] = 补给最后一行的量。
     */
    data class Pin(
        val heights: List<Int>,
        val fit: Int,
        val usedPx: Int,
        val extraPx: Int,
    ) {
        /** 是否有行被撑高（= 后面还有装不下的行，列表才需要滚动）。 */
        val extended: Boolean get() = extraPx > 0
    }

    /**
     * 按整行累加算出能完整放下的行数，并把剩下的高度补给最后一条完整行。
     *
     * 为什么补给最后一行、而不是让容器矮一截：列表的可见区被裁在容器底边，
     * 容器若比整行之和高出一截，下一条行的头顶就会露出来（半行）。把最后一条完整行
     * 撑到底边，裁切线正好落在行边界上，看起来就是「这一行本来就到这里」。
     *
     * 全部行都放得下时不做撑高：那说明没有更多内容，底部留白在卡片里是无害的。
     */
    fun pin(rowHeights: List<Int>, rowBandPx: Int): Pin {
        var used = 0
        var fit = 0
        for (height in rowHeights) {
            val h = if (height > 0) height else 0
            if (used + h > rowBandPx) break
            used += h
            fit++
        }
        val room = rowBandPx - used
        val extra = if (fit in 1 until rowHeights.size && room > 0) room else 0
        if (extra == 0) return Pin(rowHeights, fit, used, 0)
        val pinned = rowHeights.toMutableList()
        pinned[fit - 1] = pinned[fit - 1] + extra
        return Pin(pinned, fit, used, extra)
    }
}

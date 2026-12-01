package com.lighttodo.app.widget

/**
 * 记住每个卡片、每一栏上一次写回列表容器的高度。
 *
 * 列表容器的高度是适配器按「能完整放下的整行」算出来的，再经部分更新写回卡片；
 * 部分更新会让宿主重新绑一次列表，如果每次都发就会「更新 → 重绑 → 再更新」递归下去，
 * 所以只有高度真的变了才发。整卡重建时会清空（[forget]），
 * 因为新下发的布局会把高度恢复成默认值。
 */
object WidgetViewport {

    private val heights = HashMap<String, Int>()
    private val appliedAt = HashMap<String, Long>()

    private fun key(appWidgetId: Int, column: Int): String = "$appWidgetId:$column"

    /** 上一次写回的高度；0 表示还没接管过。 */
    fun appliedHeight(appWidgetId: Int, column: Int): Int = heights[key(appWidgetId, column)] ?: 0

    /**
     * 这次要不要真发一次部分更新：值变了就发；值没变也允许每隔一段时间重发，
     * 免得先发的那次被宿主随后的整卡 inflation 盖掉。
     */
    fun shouldApply(appWidgetId: Int, column: Int, px: Int): Boolean {
        val k = key(appWidgetId, column)
        val now = android.os.SystemClock.elapsedRealtime()
        val changed = heights[k] != px
        val stale = now - (appliedAt[k] ?: 0L) > 1000L
        if (!changed && !stale) return false
        heights[k] = px
        appliedAt[k] = now
        return true
    }

    fun rememberHeight(appWidgetId: Int, column: Int, px: Int) {
        heights[key(appWidgetId, column)] = px
    }

    fun forget(appWidgetId: Int) {
        heights.keys.removeAll { it.startsWith("$appWidgetId:") }
        appliedAt.keys.removeAll { it.startsWith("$appWidgetId:") }
    }
}

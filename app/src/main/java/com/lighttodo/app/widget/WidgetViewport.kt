package com.lighttodo.app.widget

import android.content.Context

/**
 * 记住每个卡片、每一栏上一次算好的列表视口高度（px）。
 *
 * 这个高度必须落盘：它由「整卡 RemoteViews」下发（[WidgetRenderer] 里的 bakeViewport），
 * 每次整卡重建都要重新带上。只放内存的话，进程一被系统回收，下一次整卡下发就退回布局里
 * 的 match_parent —— 列表比卡片高，静止时最后一行被底边切成半行（右栏长待办就是这样）。
 *
 * 也不再「整卡重建就清空」：清空之后只能靠部分更新补，而部分更新会被某些桌面整份忽略
 * （实测 ColorOS 桌面如此），高度于是永远补不回来。
 */
object WidgetViewport {

    private const val PREFS = "widget_viewport"

    private val heights = HashMap<String, Int>()
    private val appliedAt = HashMap<String, Long>()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(appWidgetId: Int, column: Int): String = "$appWidgetId:$column"

    /** 上一次算好的高度；0 表示还没算过（进程刚起来、或这张卡是新加的）。 */
    fun appliedHeight(context: Context, appWidgetId: Int, column: Int): Int {
        val k = key(appWidgetId, column)
        heights[k]?.let { return it }
        val px = prefs(context).getInt(k, 0)
        heights[k] = px
        return px
    }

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

    /** 记下这次算好的高度：内存一份给节流用，落盘一份给下一次整卡下发用。 */
    fun rememberHeight(context: Context, appWidgetId: Int, column: Int, px: Int) {
        val k = key(appWidgetId, column)
        heights[k] = px
        prefs(context).edit().putInt(k, px).apply()
    }

    /** 卡片被删掉、或布局换了（经典 ↔ 双栏）时清掉，免得旧布局的高度套到新布局上。 */
    fun forget(context: Context, appWidgetId: Int) {
        heights.keys.removeAll { it.startsWith("$appWidgetId:") }
        appliedAt.keys.removeAll { it.startsWith("$appWidgetId:") }
        val store = prefs(context)
        val editor = store.edit()
        store.all.keys.filter { it.startsWith("$appWidgetId:") }.forEach { editor.remove(it) }
        editor.apply()
    }
}

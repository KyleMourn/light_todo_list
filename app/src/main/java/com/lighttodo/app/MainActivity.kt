package com.lighttodo.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.lighttodo.app.data.TodoItem
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.data.sortForDisplay
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.ui.Nav
import com.lighttodo.app.widget.CardStyle
import com.lighttodo.app.widget.DualWidgetReceiver
import com.lighttodo.app.widget.TodoWidgetReceiver
import com.lighttodo.app.widget.WidgetConfig

/**
 * 首页：每张桌面卡片（appWidgetId）是一个独立清单。
 *
 * 视觉按 iOS 的「分组列表」来做：大标题 + 小标题 + 白色圆角行卡片，
 * 行的结构是「名称 …… 未完成计数 / 右箭头」，行内再跟至多三条待办预览（已完成项灰色 + 删除线）。
 * 所有尺寸与颜色都来自 res/values 的设计令牌（dimens / colors / styles）。
 */
class MainActivity : ComponentActivity() {

    private lateinit var cards: LinearLayout
    private lateinit var empty: LinearLayout
    private lateinit var hint: TextView
    private lateinit var section: TextView
    private lateinit var scroll: ScrollView
    private lateinit var navTitle: TextView
    private lateinit var largeTitle: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        cards = findViewById(R.id.cards)
        empty = findViewById(R.id.empty)
        hint = findViewById(R.id.hint)
        section = findViewById(R.id.section)
        scroll = findViewById(R.id.scroll)
        navTitle = findViewById(R.id.nav_title)
        largeTitle = findViewById(R.id.large_title)
        // 顶部：ScrollView 自己留出导航栏高度，状态栏内边距追加到 ScrollView 与导航栏上；
        // 底部：手势条内边距追加到内容上（content 底 padding 仍是页面令牌）。
        Insets.applyTop(scroll)
        Insets.applyTop(findViewById(R.id.nav_bar))
        Insets.applyBottom(findViewById(R.id.content))
        bindLargeTitle()
        findViewById<TextView>(R.id.empty_action).apply {
            setOnClickListener { requestPinCard() }
            // 胶囊按钮也走 iOS 的按压收缩，和卡片行一致
            com.lighttodo.app.ui.IosMotion.pressable(this)
        }
        // 打开 App 时把所有卡片重画一遍：OEM 桌面有时会缓存旧 RemoteViews
        com.lighttodo.app.widget.WidgetUpdater.updateAll(this)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** 兼容从小组件直接跳来的旧入口：带 listId 就进详情页。 */
    private fun handleIntent(intent: Intent?) {
        val safe = intent ?: return
        val listId = safe.getIntExtra(CardDetailActivity.EXTRA_LIST_ID, 0)
        if (listId > 0) {
            val focus = safe.getBooleanExtra(CardDetailActivity.EXTRA_FOCUS_ADD, false)
            safe.removeExtra(CardDetailActivity.EXTRA_LIST_ID)
            // 压栈转场：新页右侧推入（iOS 导航手感），见 ui/Nav.kt
            Nav.push(
                this,
                Intent(this, CardDetailActivity::class.java)
                    .putExtra(CardDetailActivity.EXTRA_LIST_ID, listId)
                    .putExtra(CardDetailActivity.EXTRA_FOCUS_ADD, focus)
            )
        }
    }

    private fun listIds(): IntArray {
        val manager = AppWidgetManager.getInstance(this)
        // 经典与双栏是两个 Provider，首页要把两边的实例都列出来，否则双栏卡片在 App 里看不到
        val classic = manager.getAppWidgetIds(ComponentName(this, TodoWidgetReceiver::class.java))
        val dual = manager.getAppWidgetIds(ComponentName(this, DualWidgetReceiver::class.java))
        return (classic.toList() + dual.toList()).distinct().sorted().toIntArray()
    }

    private fun render() {
        val repo = TodoRepository.get(this)
        val ids = listIds()
        if (ids.isNotEmpty()) {
            repo.migrateLegacyIfNeeded(ids.first())
        }
        cards.removeAllViews()
        val hasCards = ids.isNotEmpty()
        empty.visibility = if (hasCards) View.GONE else View.VISIBLE
        hint.visibility = if (hasCards) View.VISIBLE else View.GONE
        section.visibility = if (hasCards) View.VISIBLE else View.GONE
        ids.forEachIndexed { index, id ->
            val row = buildRow(repo, id)
            // 行本身的可点区域也要有 iOS 的按下缩放；缩放只动视觉，点击仍走 row 自己的 onClick
            com.lighttodo.app.ui.IosMotion.pressable(row)
            cards.addView(row)
            // 逐行淡入 + 上移，错开 30ms，避免整屏一起出现
            com.lighttodo.app.ui.IosMotion.reveal(row, index)
        }
    }

    /**
     * 大标题折叠（iOS 大标题导航）。
     *
     * 0 → 1 的进度由 ScrollView 的滚动量除以导航栏高度得到：滚过一个导航栏高度后
     * 小标题完全出现、大标题完全淡出。大标题额外向下位移 35% 的滚动量，
     * 产生「被导航栏挡住一部分」的视差，而不是简单地整体平移。
     */
    private fun bindLargeTitle() {
        val span = dimen(R.dimen.bar_height).toFloat().coerceAtLeast(1f)
        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            val t = (scrollY / span).coerceIn(0f, 1f)
            navTitle.alpha = t
            largeTitle.alpha = 1f - t
            largeTitle.translationY = scrollY * 0.35f
        }
    }

    /** 一张卡片 = 一行分组列表项。 */
    private fun buildRow(repo: TodoRepository, listId: Int): View {
        val items = repo.snapshot(listId)
        val undone = items.count { !it.done }
        val config = com.lighttodo.app.widget.WidgetConfigStore.load(this, listId)
        val title = config.cardName.ifBlank { getString(R.string.card_title, listId) }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            foreground = getDrawable(R.drawable.bg_card_ripple)
            minimumHeight = dimen(R.dimen.list_row_min_height)
            setPadding(dimen(R.dimen.card_padding_h), dimen(R.dimen.card_padding_v),
                dimen(R.dimen.card_padding_h), dimen(R.dimen.card_padding_v))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dimen(R.dimen.space_8) }
            isClickable = true
            setOnClickListener {
                Nav.push(
                    this@MainActivity,
                    Intent(this@MainActivity, CardDetailActivity::class.java)
                        .putExtra(CardDetailActivity.EXTRA_LIST_ID, listId)
                )
            }
        }

        // 第一行：名称 ······ 未完成计数 ›（行首不再有圆环，标题直接起头）
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(this).apply {
            text = title
            setTextColor(getColor(R.color.text_primary))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_headline))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(TextView(this).apply {   // 类型小标签：经典 / 双栏
            text = if (config.dual) getString(R.string.type_dual) else getString(R.string.type_classic)
            setTextColor(getColor(R.color.brand))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_caption2))
            setBackgroundResource(R.drawable.bg_type_chip)
            setPadding(dimen(R.dimen.space_8), dimen(R.dimen.space_2), dimen(R.dimen.space_8), dimen(R.dimen.space_2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dimen(R.dimen.space_8) }
        })
        head.addView(TextView(this).apply {  // 值区：n 项 · m 项未完成
            text = if (items.isEmpty()) getString(R.string.card_meta_none)
            else getString(R.string.card_meta, items.size, undone)
            setTextColor(getColor(R.color.text_secondary))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_body))
        })
        head.addView(TextView(this).apply {  // iOS 行尾箭头
            text = "\u203A"
            setTextColor(getColor(R.color.text_tertiary))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_body))
            setPadding(dimen(R.dimen.space_6), 0, 0, 0)
        })
        row.addView(head)

        // 第二段：待办预览 + 折叠提示。这里不另起一套规则，而是照抄卡片自己的设置：
        // 「是否显示已完成」（showDone）、「已完成是否沉底」（sinkDone）、「排序方向」（sortMode）
        // 全部来自 WidgetConfig，并且和桌面卡片（TodoWidgetService）与详情页（CardDetailActivity）
        // 走同一个 sortForDisplay()——列表页看到的前三条，就是点进去后列表最上面的前三条。
        // 默认设置下已完成只是沉底而不是消失，仍用颜色与删除线区分。
        val newestFirst = config.sortMode == WidgetConfig.SORT_NEWEST_FIRST
        // 关掉「显示已完成」时，已完成条目不进预览（数据不删，只是不展示），与卡片里一致
        val visible = if (config.showDone) items else items.filter { !it.done }
        val display = sortForDisplay(visible, newestFirst, config.sinkDone)
        if (config.dual && display.isNotEmpty()) {
            // 每栏只取自己那一栏的前三条：并排之后总高度仍是一条预览的高度，行不会被撑高
            val left = display.filter { it.column != 1 }.take(PREVIEW_ITEMS)
            val right = display.filter { it.column == 1 }.take(PREVIEW_ITEMS)
            row.addView(dualPreview(config, left, right))
            // 「还有 N 项」只数当前可见条目：关掉显示已完成后，已完成条目不再计入
            val rest = display.size - left.size - right.size
            if (rest > 0) row.addView(moreLine(rest))
        } else {
            // 经典卡片：单列三行；这张卡没有可见待办时，这一段和以前一样什么都不画
            val preview = display.take(PREVIEW_ITEMS)
            preview.forEach { item ->
                row.addView(previewItem(item).apply { setPadding(0, dimen(R.dimen.space_6), 0, 0) })
            }
            val rest = display.size - preview.size
            if (rest > 0) row.addView(moreLine(rest))
        }
        return row
    }

    /**
     * 一键把小组件添加到桌面。
     *
     * 经典与双栏是两个 Provider，requestPinAppWidget 一次只能钉一个：
     * 先钉用户手里已有实例的那种（都还没添加时默认经典），不支持再退到另一个；
     * 两个都不支持才提示长按桌面添加。
     */
    private fun requestPinCard() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(AppWidgetManager::class.java)
            if (manager != null && manager.isRequestPinAppWidgetSupported) {
                val classic = ComponentName(this, TodoWidgetReceiver::class.java)
                val dual = ComponentName(this, DualWidgetReceiver::class.java)
                // 与 listIds() 一致：经典 + 双栏都算数，按已有实例决定先钉哪个
                val hasDual = manager.getAppWidgetIds(dual).isNotEmpty()
                val order = if (hasDual) listOf(dual, classic) else listOf(classic, dual)
                order.forEach { provider ->
                    if (manager.requestPinAppWidget(provider, null, null)) {
                        return
                    }
                }
                // 两个 Provider 都钉不上：明确告诉用户为什么，而不是静默什么都不做
                Toast.makeText(this, R.string.hint_pin_unsupported, Toast.LENGTH_LONG).show()
                return
            }
        }
        Toast.makeText(this, R.string.hint_pin_unsupported, Toast.LENGTH_LONG).show()
    }

    /**
     * 双栏卡片的行内预览：左列 + 1dp 中缝 + 右列。
     *
     * 这里只做「哪条待办在哪一栏」的摘要，不还原桌面上的折行与行数 ——
     * 那是外观页预览（WidgetSettingsActivity.buildPreviewCard）的职责，它要按桌面上报的真值像素测量。
     * 中缝宽度与颜色跟 WidgetRenderer.buildDual 同源（1dp、文字色 20% 不透明度），
     * 于是深色卡片上是浅线、浅色卡片上是深线，两种模式都看得见。
     */
    private fun dualPreview(config: WidgetConfig, left: List<TodoItem>, right: List<TodoItem>): LinearLayout {
        // 行首已无圆环：与卡片名、单列预览共用同一条左基准线，只留上间距
        val host = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dimen(R.dimen.space_6), 0, 0)
        }
        host.addView(
            previewColumn(columnTitle(config.leftTitle, R.string.column_left), left),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        host.addView(
            View(this).apply { setBackgroundColor(CardStyle.dividerColor(getColor(R.color.text_primary))) },
            LinearLayout.LayoutParams(dp(CardStyle.DUAL_DIVIDER_WIDTH_DP), LinearLayout.LayoutParams.MATCH_PARENT)
                .apply {
                    marginStart = dimen(R.dimen.space_8)
                    marginEnd = dimen(R.dimen.space_8)
                }
        )
        host.addView(
            previewColumn(columnTitle(config.rightTitle, R.string.column_right), right),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        return host
    }

    /**
     * 预览里的一栏：小标题 + 最多三条待办（已完成与未完成混排，颜色区分）。
     *
     * 栏名走 text_caption / text_tertiary（比条目更轻），条目沿用单列预览的 text_footnote / text_secondary，
     * 两栏结构因此一眼能认出来，又不会抢「卡片名」那一行的视觉重量。
     */
    private fun previewColumn(title: String, items: List<TodoItem>): LinearLayout {
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(TextView(this).apply {
            text = title
            setTextColor(getColor(R.color.text_tertiary))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_caption))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        items.forEach { item ->
            column.addView(previewItem(item).apply { setPadding(0, dimen(R.dimen.space_4), 0, 0) })
        }
        return column
    }

    /**
     * 预览里的一条待办：未完成用 text_secondary，已完成用 text_tertiary + 删除线。
     *
     * 经典单列与双栏的每一栏都走这个入口，颜色与删除线只有一处定义，两处不会走样。
     */
    private fun previewItem(item: TodoItem): TextView = TextView(this).apply {
        text = item.title
        setTextColor(getColor(if (item.done) R.color.text_tertiary else R.color.text_secondary))
        if (item.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_footnote))
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    /** 栏名：设置里改过就用设置的名字，留空回退「左栏 / 右栏」——与桌面卡片同一套回退规则。 */
    private fun columnTitle(custom: String, fallbackRes: Int): String =
        custom.ifBlank { getString(fallbackRes) }

    /** 「还有 N 项」：单列与双栏共用；它只是提示不是内容，所以比条目更淡、更小。 */
    private fun moreLine(rest: Int): TextView = TextView(this).apply {
        text = getString(R.string.card_more, rest)
        setTextColor(getColor(R.color.text_tertiary))
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_caption))
        setPadding(0, dimen(R.dimen.space_6), 0, 0)
    }

    /** dp → px（四舍五入）：中缝宽度等小组件侧的常量是 dp，首页必须用同一口径换算。 */
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun dimen(id: Int): Int = resources.getDimensionPixelSize(id)

    /**
     * 字阶令牌（text_*）写的是 sp，但 resources.getDimension() 已经把 sp 按 scaledDensity
     * 折成了 px；这里再除回去得到「纯 sp 值」，再交给 setTextSize(COMPLEX_UNIT_PX, ...)，
     * 首页文字才会跟着系统「字体大小」缩放（否则等于把 sp 当 px 用，调字体大小没反应）。
     * 尺寸类令牌继续走 dimen()，不要用这个方法。
     */
    private fun sp(id: Int): Float =
        resources.getDimension(id) / resources.displayMetrics.scaledDensity

    private companion object {
        /** 预览最多显示几条待办：经典卡片是总条数，双栏卡片是每栏各自的条数。 */
        const val PREVIEW_ITEMS = 3
    }
}

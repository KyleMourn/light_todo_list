package com.lighttodo.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.ui.Nav
import com.lighttodo.app.widget.DualWidgetReceiver
import com.lighttodo.app.widget.TodoWidgetReceiver

/**
 * 首页：每张桌面卡片（appWidgetId）是一个独立清单。
 *
 * 视觉按 iOS 的「分组列表」来做：大标题 + 小标题 + 白色圆角行卡片，
 * 行的结构是「圆环 / 名称 …… 未完成计数 / 右箭头」，行内再跟两条待办预览。
 * 所有尺寸与颜色都来自 res/values 的设计令牌（dimens / colors / styles）。
 */
class MainActivity : ComponentActivity() {

    private lateinit var cards: LinearLayout
    private lateinit var empty: LinearLayout
    private lateinit var hint: TextView
    private lateinit var section: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        cards = findViewById(R.id.cards)
        empty = findViewById(R.id.empty)
        hint = findViewById(R.id.hint)
        section = findViewById(R.id.section)
        // 整页滚动容器：在布局 padding 之上追加状态栏/手势条内边距
        Insets.applyVertical(findViewById(R.id.content))
        findViewById<TextView>(R.id.empty_action).setOnClickListener { requestPinCard() }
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
        ids.forEach { id -> cards.addView(buildRow(repo, id)) }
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

        // 第一行：圆环 · 名称 ······ 未完成计数 ›
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(View(this).apply {
            setBackgroundResource(if (undone > 0) R.drawable.bg_ring else R.drawable.bg_ring_muted)
            layoutParams = LinearLayout.LayoutParams(dimen(R.dimen.icon_size_sm), dimen(R.dimen.icon_size_sm))
                .apply { marginEnd = dimen(R.dimen.space_12) }
        })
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

        // 第二段：两条未完成待办预览 + 折叠提示
        val preview = items.filter { !it.done }.take(2)
        preview.forEach { item ->
            row.addView(TextView(this).apply {
                text = item.title
                setTextColor(getColor(R.color.text_secondary))
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_footnote))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dimen(R.dimen.icon_size_sm) + dimen(R.dimen.space_12), dimen(R.dimen.space_6), 0, 0)
            })
        }
        val rest = undone - preview.size
        if (rest > 0) {
            row.addView(TextView(this).apply {
                text = getString(R.string.card_more, rest)
                setTextColor(getColor(R.color.text_tertiary))
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp(R.dimen.text_caption))
                setPadding(dimen(R.dimen.icon_size_sm) + dimen(R.dimen.space_12), dimen(R.dimen.space_6), 0, 0)
            })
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

    private fun dimen(id: Int): Int = resources.getDimensionPixelSize(id)

    /**
     * 字阶令牌（text_*）写的是 sp，但 resources.getDimension() 已经把 sp 按 scaledDensity
     * 折成了 px；这里再除回去得到「纯 sp 值」，再交给 setTextSize(COMPLEX_UNIT_PX, ...)，
     * 首页文字才会跟着系统「字体大小」缩放（否则等于把 sp 当 px 用，调字体大小没反应）。
     * 尺寸类令牌继续走 dimen()，不要用这个方法。
     */
    private fun sp(id: Int): Float =
        resources.getDimension(id) / resources.displayMetrics.scaledDensity
}

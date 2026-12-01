package com.lighttodo.app

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lighttodo.app.data.TodoItem
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.data.sortForDisplay
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.ui.Nav
import com.lighttodo.app.ui.applyIosAnimation
import com.lighttodo.app.widget.DualWidgetReceiver
import com.lighttodo.app.widget.TodoWidgetReceiver
import com.lighttodo.app.widget.WidgetConfig
import com.lighttodo.app.widget.WidgetConfigStore
import com.lighttodo.app.widget.WidgetUpdater
import kotlinx.coroutines.launch

/**
 * 单张卡片的详情页：这个清单的待办 + 这张卡片的外观入口。
 *
 * 卡片名称 = 小组件顶部标题，长按标题就能改（外观页里不再重复放一份）。
 * 所有写操作完成后都立即刷新对应小组件，不需要用户再点「保存」。
 *
 * 列表用 RecyclerView，行内只保留「圆环 + 正文 + 提醒指示」，与 iOS 提醒事项一致：
 * 动作交给手势 —— 右滑完成 / 取消完成，左滑删除，长按上下拖动排序（松手后写回顺序）。
 */
class CardDetailActivity : ComponentActivity() {

    private var listId: Int = 0
    private lateinit var repo: TodoRepository
    private lateinit var title: TextView
    private lateinit var input: EditText
    private lateinit var listView: RecyclerView
    private lateinit var empty: TextView
    private lateinit var adapter: TodoAdapter
    private lateinit var dragHelper: ItemTouchHelper
    private var config: WidgetConfig = WidgetConfig()
    private var lastItems: List<TodoItem> = emptyList()

    /** 正在拖动的那条待办的 id：拖动置顶项时要取消置顶。 */
    private var draggingId: Long? = null

    /** 双栏卡片：当前在编辑哪一栏（0=左，1=右）；经典卡片恒为 0。 */
    private var selectedColumn: Int = 0
    private lateinit var columnSwitch: View
    private lateinit var colLeft: TextView
    private lateinit var colRight: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_card_detail)
        Insets.applyVertical(findViewById(R.id.content))

        listId = resolveListId(intent)
        if (listId <= 0) {
            finish()
            return
        }
        repo = TodoRepository.get(this)
        repo.migrateLegacyIfNeeded(listId)
        config = WidgetConfigStore.load(this, listId)

        title = findViewById(R.id.card_title)
        input = findViewById(R.id.input)
        listView = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        columnSwitch = findViewById(R.id.column_switch)
        colLeft = findViewById(R.id.col_left)
        colRight = findViewById(R.id.col_right)

        selectedColumn = intent.getIntExtra(EXTRA_COLUMN, 0).coerceIn(0, 1)
        setUpColumnSwitch()

        bindTitle()
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.add).setOnClickListener { submit() }
        findViewById<View>(R.id.card_settings).setOnClickListener {
            Nav.push(
                this,
                Intent(this, WidgetSettingsActivity::class.java)
                    .putExtra(WidgetSettingsActivity.EXTRA_WIDGET_ID, listId)
            )
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }

        setUpList()

        lifecycleScope.launch {
            repo.flow(listId).collect {
                lastItems = it
                render(it)
            }
        }

        if (intent.getBooleanExtra(EXTRA_FOCUS_ADD, false)) {
            input.requestFocus()
        }
    }

    private fun setUpList() {
        adapter = TodoAdapter()
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter
        applyAnimationSpeed()

        // 滑动时露出的底色：右滑绿（完成）、左滑红（删除）
        val swipeBg = Paint(Paint.ANTI_ALIAS_FLAG)
        val swipeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = dimenF(R.dimen.text_subhead)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            color = getColor(R.color.on_brand)
        }
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            // 拖拽由行自己的长按手势启动，避免和圆圈点击、文字点击互相抢事件
            override fun isLongPressDragEnabled(): Boolean = false

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) {
                    return false
                }
                adapter.moveItem(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return
                val item = adapter.rows[position]
                if (direction == ItemTouchHelper.LEFT) {
                    mutate { repo.delete(listId, item.id) }
                } else {
                    mutate { repo.toggle(listId, item.id) }
                }
                // 滑走的行立刻复位；数据变化回来后由 diff 重新排布
                adapter.notifyItemChanged(position)
            }

            override fun onChildDraw(
                c: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                val itemView = viewHolder.itemView
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0f) {
                    val deleting = dX < 0
                    swipeBg.color = getColor(if (deleting) R.color.text_danger else R.color.success)
                    val radius = dimenF(R.dimen.radius_md)
                    val rect = RectF(
                        itemView.left.toFloat(), itemView.top.toFloat(),
                        itemView.right.toFloat(), itemView.bottom.toFloat()
                    )
                    c.save()
                    c.clipRect(rect)
                    c.drawRoundRect(rect, radius, radius, swipeBg)
                    val label = if (deleting) getString(R.string.action_delete) else getString(R.string.swipe_done)
                    val pad = dimenF(R.dimen.space_20)
                    val textWidth = swipeText.measureText(label)
                    val x = if (deleting) rect.right - pad - textWidth else rect.left + pad
                    val y = rect.centerY() - (swipeText.descent() + swipeText.ascent()) / 2f
                    c.drawText(label, x, y, swipeText)
                    c.restore()
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                persistOrder()
            }
        }
        dragHelper = ItemTouchHelper(callback)
        dragHelper.attachToRecyclerView(listView)
    }

    /**
     * 完成 / 取消完成后的「下沉、上浮」动画速度。
     *
     * 速度来自这张卡片的配置（外观页的滑杆），0 表示完全不动。
     * 位移动画负责「下沉/上浮」，change 动画负责文字样式（删除线、置灰）的淡入淡出。
     */
    private fun applyAnimationSpeed() {
        val durationMs = config.animMs.toLong()
        if (durationMs <= 0L) {
            listView.itemAnimator = null
            return
        }
        val animator = listView.itemAnimator as? RowItemAnimator ?: RowItemAnimator(durationMs).also {
            listView.itemAnimator = it
            listView.itemAnimator?.addDuration = 0L
            listView.itemAnimator?.removeDuration = 0L
        }
        animator.setDurations(durationMs)
    }

    /** RecyclerView 默认动画器：把时长换成配置值，并保留 change（样式变化）动画。 */
    private class RowItemAnimator(durationMs: Long) : androidx.recyclerview.widget.DefaultItemAnimator() {
        init {
            supportsChangeAnimations = true
            setDurations(durationMs)
        }

        fun setDurations(durationMs: Long) {
            addDuration = durationMs
            removeDuration = durationMs
            moveDuration = durationMs
            changeDuration = durationMs
        }
    }


    /** 拖完松手：把当前顺序写进数据。拖动的是置顶项就顺手取消置顶。 */
    private fun persistOrder() {
        val ids = adapter.rows.map { it.id }
        val dragged = draggingId
        draggingId = null
        if (ids.isEmpty()) {
            return
        }
        mutate { repo.applyOrder(listId, ids, dragged) }
    }

    /** 双栏卡片才显示「左栏 / 右栏」，切换后列表只显示该栏的待办。 */
    private fun setUpColumnSwitch() {
        columnSwitch.visibility = if (config.dual) View.VISIBLE else View.GONE
        if (!config.dual) {
            selectedColumn = 0
            return
        }
        colLeft.text = config.leftTitle
        colRight.text = config.rightTitle
        colLeft.setOnClickListener { selectColumn(0) }
        colRight.setOnClickListener { selectColumn(1) }
        // RemoteViews 不支持长按，改名入口放在这里：长按栏名胶囊
        colLeft.setOnLongClickListener {
            showRenameColumnDialog(0)
            true
        }
        colRight.setOnLongClickListener {
            showRenameColumnDialog(1)
            true
        }
        paintColumnChips()
    }

    private fun selectColumn(column: Int) {
        if (selectedColumn == column) return
        selectedColumn = column
        paintColumnChips()
        render(lastItems)
    }

    private fun paintColumnChips() {
        val active = listOf(colLeft, colRight)
        active.forEachIndexed { index, view ->
            val on = index == selectedColumn
            // 只切字色：选中是白底胶囊 + text_primary，未选中是透明 ripple 底 + text_secondary。
            // 未选中也给 bg_control_plain（自带 ripple），否则点上去零反馈。
            view.setTextColor(
                if (on) getColor(R.color.text_primary) else getColor(R.color.text_secondary)
            )
            view.setBackgroundResource(
                if (on) R.drawable.bg_segment_selected else R.drawable.bg_control_plain
            )
        }
    }

    /** 标题由配置里的 cardName 决定；长按弹窗改名。 */
    private fun bindTitle() {
        title.text = config.cardName.ifBlank { getString(R.string.card_title, listId) }
        title.setOnLongClickListener {
            showRenameDialog()
            true
        }
    }

    private fun showRenameDialog() {
        showNameDialog(
            titleRes = R.string.rename_card_title,
            hintText = getString(R.string.hint_card_name_empty, listId),
            current = config.cardName,
            fallbackHint = getString(R.string.card_title, listId)
        ) { name ->
            config = config.copy(cardName = name)
            WidgetConfigStore.save(this, listId, config)
            bindTitle()
            WidgetUpdater.update(this, listId)
        }
    }

    /** 改某一栏的名字（0 左 / 1 右），留空回落到「左栏 / 右栏」。 */
    private fun showRenameColumnDialog(column: Int) {
        val current = if (column == 0) config.leftTitle else config.rightTitle
        val fallback = if (column == 0) WidgetConfig.DEFAULT_LEFT_TITLE else WidgetConfig.DEFAULT_RIGHT_TITLE
        showNameDialog(
            titleRes = R.string.rename_column_title,
            hintText = getString(R.string.hint_column_name_empty),
            current = current,
            fallbackHint = fallback
        ) { name ->
            val finalName = name.ifBlank { fallback }
            config = if (column == 0) config.copy(leftTitle = finalName) else config.copy(rightTitle = finalName)
            WidgetConfigStore.save(this, listId, config)
            colLeft.text = config.leftTitle
            colRight.text = config.rightTitle
            paintColumnChips()
            WidgetUpdater.update(this, listId)
        }
    }

    /** 与 App 其它页面一致的白底圆角改名弹窗，卡片名与栏名共用。 */
    private fun showNameDialog(
        titleRes: Int,
        hintText: String,
        current: String,
        fallbackHint: String,
        onSave: (String) -> Unit
    ) {
        val view = layoutInflater.inflate(R.layout.dialog_rename_card, null)
        val edit = view.findViewById<EditText>(R.id.name_input)
        view.findViewById<TextView>(R.id.name_hint).text = hintText
        view.findViewById<TextView>(R.id.dialog_title).text = getString(titleRes)
        edit.setText(current)
        edit.setSelection(edit.text.length)
        edit.hint = fallbackHint

        val dialog = android.app.Dialog(this)
        dialog.setContentView(view)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0x00000000))
        // iOS 弹层会在背后压一层暗色，让卡片浮起来
        dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setDimAmount(0.32f)
        // 弹层动画：0.94 → 1 缩放淡入 / 140ms 快速淡出
        dialog.applyIosAnimation()

        fun save() {
            val name = edit.text.toString().trim()
            onSave(name)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btn_cancel).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btn_save).setOnClickListener { save() }
        edit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                save()
                true
            } else {
                false
            }
        }

        dialog.show()
        // 弹层宽度：窄屏用 86% 宽，平板 / 横屏不再跟着屏幕一起变宽，改用设计令牌的上限
        dialog.window?.setLayout(
            minOf(
                (resources.displayMetrics.widthPixels * 0.86f).toInt(),
                dimen(R.dimen.dialog_min_width)
            ),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        edit.requestFocus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newId = resolveListId(intent)
        if (newId > 0 && newId != listId) {
            // 换卡片 = 换页：走统一入口，动画仍由 AppTheme 的 windowAnimationStyle 提供
            finish()
            Nav.push(this, intent)
            return
        }
        // 从桌面点「新建」时，页面可能已经在栈里，回到前台后要重新聚焦输入框
        if (intent.getBooleanExtra(EXTRA_FOCUS_ADD, false)) {
            input.requestFocus()
        }
    }

    private fun resolveListId(intent: Intent?): Int {
        val explicit = intent?.getIntExtra(EXTRA_LIST_ID, 0) ?: 0
        if (explicit > 0) {
            return explicit
        }
        // 经典与双栏是两个 Provider：只查经典的话，设备上只装了双栏卡片时会返回 0 并直接 finish()。
        // 与 MainActivity.listIds() 一致，两边实例合并后再兜底。
        val manager = AppWidgetManager.getInstance(this)
        val classic = manager.getAppWidgetIds(ComponentName(this, TodoWidgetReceiver::class.java))
        val dual = manager.getAppWidgetIds(ComponentName(this, DualWidgetReceiver::class.java))
        return (classic.toList() + dual.toList()).distinct().sorted().firstOrNull() ?: 0
    }

    private fun submit() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            return
        }
        input.setText("")
        mutate { repo.add(listId, text, selectedColumn) }
    }

    /** 所有写操作统一走这里：落库 → 立刻刷新这张卡片。 */
    private fun mutate(block: suspend () -> Unit) {
        lifecycleScope.launch {
            block()
            WidgetUpdater.refreshNow(this@CardDetailActivity, listId)
        }
    }

    override fun onResume() {
        super.onResume()
        // 从外观设置返回时排序/名称/动画速度可能变了，重新读一次配置
        config = WidgetConfigStore.load(this, listId)
        bindTitle()
        applyAnimationSpeed()
        if (lastItems.isNotEmpty()) render(lastItems)
    }

    private fun render(items: List<TodoItem>) {
        val newestFirst = config.sortMode == WidgetConfig.SORT_NEWEST_FIRST
        val visible = if (config.dual) {
            items.filter { it.column == selectedColumn }
        } else {
            items
        }
        adapter.submit(sortForDisplay(visible, newestFirst, config.sinkDone))
        empty.visibility = if (visible.isEmpty()) View.VISIBLE else View.GONE
    }

    // ---------- 列表 ----------

    private inner class TodoAdapter : RecyclerView.Adapter<TodoAdapter.RowHolder>() {

        val rows = mutableListOf<TodoItem>()

        fun submit(items: List<TodoItem>) {
            val old = rows.toList()
            if (old == items) return
            // 用 diff 派发更新，才能让 RecyclerView 播位移动画（整表 notifyDataSetChanged 会直接跳变）
            val diff = androidx.recyclerview.widget.DiffUtil.calculateDiff(
                object : androidx.recyclerview.widget.DiffUtil.Callback() {
                    override fun getOldListSize(): Int = old.size
                    override fun getNewListSize(): Int = items.size
                    override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean =
                        old[oldPos].id == items[newPos].id
                    override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                        old[oldPos] == items[newPos]
                }
            )
            rows.clear()
            rows.addAll(items)
            diff.dispatchUpdatesTo(this)
        }

        /** 拖动过程中就地交换，只动数据与单个 item，不重建整页。 */
        fun moveItem(from: Int, to: Int) {
            if (from == to) return
            val moved = rows.removeAt(from)
            rows.add(to, moved)
            notifyItemMoved(from, to)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowHolder =
            RowHolder(buildRowView())

        override fun onBindViewHolder(holder: RowHolder, position: Int) {
            bindRow(holder, rows[position])
        }

        override fun getItemCount(): Int = rows.size

        inner class RowHolder(val row: LinearLayout) : RecyclerView.ViewHolder(row) {
            // 索引必须与 buildRowView() 里的 addView 顺序完全一致
            val circle: FrameLayout = row.getChildAt(0) as FrameLayout
            val body: TextView = row.getChildAt(1) as TextView
            val alarm: ImageView = row.getChildAt(2) as ImageView
        }

        /**
         * 一行 = 一张白色圆角卡片，与 iOS 提醒事项一致：
         * [圆环（44dp 点击区，视觉 20dp）] [正文] [提醒指示 20dp]。
         * 动作不在行内堆按钮：右滑完成、左滑删除、长按拖动。
         * 子视图顺序必须与 RowHolder 的索引一一对应。
         */
        private fun buildRowView(): LinearLayout {
            val row = LinearLayout(this@CardDetailActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                // 整行可点：前景 ripple 与 bg_card 同圆角（只做按压反馈，不改背景色）
                foreground = getDrawable(R.drawable.bg_card_ripple)
                isClickable = true
                minimumHeight = dimen(R.dimen.list_row_min_height)
                setPadding(
                    dimen(R.dimen.space_12), dimen(R.dimen.space_4),
                    dimen(R.dimen.space_12), dimen(R.dimen.space_4)
                )
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                )
            }
            // 0. 圆环：外层 44dp 保住最小点击区，内层 20dp 才是视觉圆环
            val circleBox = FrameLayout(this@CardDetailActivity)
            circleBox.addView(
                View(this@CardDetailActivity),
                FrameLayout.LayoutParams(dimen(R.dimen.icon_size_sm), dimen(R.dimen.icon_size_sm)).apply {
                    gravity = Gravity.CENTER
                }
            )
            row.addView(
                circleBox,
                LinearLayout.LayoutParams(dimen(R.dimen.touch_min), dimen(R.dimen.touch_min)).apply {
                    marginEnd = dimen(R.dimen.space_8)
                }
            )
            // 1. 正文
            row.addView(
                TextView(this@CardDetailActivity),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            // 2. 提醒指示：只表示「这条有没有设提醒」，不接收点击
            //    （20dp 的图标做点击区本来就点不中；设置提醒走编辑页或长按菜单）
            row.addView(
                ImageView(this@CardDetailActivity),
                LinearLayout.LayoutParams(dimen(R.dimen.icon_size_sm), dimen(R.dimen.icon_size_sm)).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    marginStart = dimen(R.dimen.space_8)
                }
            )
            return row
        }

        private fun bindRow(holder: RowHolder, item: TodoItem) {
            holder.row.layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            // 整行可点：点一下 = 切换完成（与原来点圆圈等价），长按开始拖动。
            // 行容器已经挂了 foreground ripple，所以点击反馈会铺满整行，不再只出现在 20dp 圆圈上。
            holder.row.apply {
                setOnClickListener { mutate { repo.toggle(listId, item.id) } }
                setOnLongClickListener { startDrag(holder) }
            }

            // 圆环：视觉圆环是 FrameLayout 的第一个子视图。
            // 这里不再单独挂点击 —— 圆圈区域的事件交给行容器接管，避免同一次点击切换两次完成态。
            holder.circle.apply {
                getChildAt(0).setBackgroundResource(
                    if (item.done) R.drawable.bg_ring_done else R.drawable.bg_ring
                )
                contentDescription = item.title
                isClickable = false
                isLongClickable = false
                setOnClickListener(null)
                setOnLongClickListener(null)
            }

            // 文字：点一下进编辑页改内容
            holder.body.apply {
                text = item.title
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dimenF(R.dimen.text_body))
                setTextColor(
                    getColor(if (item.done) R.color.text_secondary else R.color.text_primary)
                )
                paintFlags = if (item.done) {
                    paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                } else {
                    paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                }
                setPadding(0, dimen(R.dimen.space_4), dimen(R.dimen.space_8), dimen(R.dimen.space_4))
                setOnClickListener {
                    Nav.push(
                        this@CardDetailActivity,
                        Intent(this@CardDetailActivity, EditTodoActivity::class.java)
                            .putExtra(EditTodoActivity.EXTRA_LIST_ID, listId)
                            .putExtra(EditTodoActivity.EXTRA_TODO_ID, item.id)
                    )
                }
                setOnLongClickListener { startDrag(holder) }
            }

            // 提醒指示：有提醒才显示实心铃铛，没有就整块隐藏（不占宽度、不接收点击）
            holder.alarm.apply {
                // 与小组件显示条件一致：只有「已启用且未完成」的提醒才亮铃铛（L5）
                val hasReminder = item.reminder?.let { it.enabled && !item.done } == true
                setImageResource(R.drawable.ic_alarm_on)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = getString(
                    if (hasReminder) R.string.rem_alarm_on else R.string.rem_alarm_off
                )
                visibility = if (hasReminder) View.VISIBLE else View.GONE
            }
        }

        /** 长按任意位置开始拖动；记下这条的 id，松手时若它是置顶项就一并取消置顶。 */
        private fun startDrag(holder: RowHolder): Boolean {
            val position = holder.bindingAdapterPosition
            if (position == RecyclerView.NO_POSITION) return false
            draggingId = rows[position].id
            dragHelper.startDrag(holder)
            return true
        }
    }

    private fun dimen(id: Int): Int = resources.getDimensionPixelSize(id)
    private fun dimenF(id: Int): Float = resources.getDimension(id)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        const val EXTRA_LIST_ID = "list_id"
        const val EXTRA_FOCUS_ADD = "focus_add"

        /** 双栏卡片从桌面点进时带上是哪一栏。 */
        const val EXTRA_COLUMN = "detail_column"
    }
}

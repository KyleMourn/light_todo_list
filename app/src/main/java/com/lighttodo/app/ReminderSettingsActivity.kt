package com.lighttodo.app

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import com.lighttodo.app.ui.IosBackGesture
import com.lighttodo.app.ui.IosPicker
import com.lighttodo.app.ui.IosSwitch
import com.lighttodo.app.ui.applyIosAnimation
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.lighttodo.app.data.DeliveryType
import com.lighttodo.app.data.Reminder
import com.lighttodo.app.data.RepeatType
import com.lighttodo.app.data.TodoItem
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.reminder.ReminderSchedule
import com.lighttodo.app.reminder.ReminderScheduler
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.widget.WidgetUpdater
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 提醒设置页：开关、提醒时间、重复方式、提前量与提前语义，全部即时生效（页面里没有保存按钮）。
 *
 * 任何一次改动都会重新组装 [Reminder] 并落库，随后立刻同步闹钟、刷新小组件；
 * 关掉开关或点「清除提醒」时写 null，等价于彻底取消这条提醒。
 *
 * extras 与 CardDetailActivity 保持一致：list_id / todo_id。
 */
class ReminderSettingsActivity : ComponentActivity() {

    private var listId: Int = 0
    private var todoId: Long = 0L
    private lateinit var repo: TodoRepository
    private var item: TodoItem? = null

    // ---------- 界面状态（与 Reminder 字段一一对应）----------
    private var enabled = false
    private var timeMinutes = DEFAULT_TIME
    private var repeat = RepeatType.ONCE
    private val weekdays = sortedSetOf<Int>()
    private var dateEpochDay = LocalDate.now().toEpochDay()
    private var advanceMinutes = 0
    private var advanceAlsoOnTime = false
    private var delivery = DeliveryType.BOTH

    private lateinit var subtitle: TextView
    private lateinit var preview: TextView
    private lateinit var switchEnabled: IosSwitch
    private lateinit var panel: LinearLayout
    private lateinit var timeValue: TextView
    private lateinit var weekdayBox: LinearLayout
    private lateinit var dateBox: LinearLayout
    private lateinit var dateValue: TextView
    private lateinit var everyday: TextView
    private lateinit var switchAdvance: IosSwitch
    private lateinit var advanceBox: LinearLayout
    private lateinit var advanceInput: EditText
    private lateinit var modeButton: TextView

    /** 重复方式的三行「行 / 标题 / 对勾」，顺序固定 ONCE · WEEKLY · DATE。 */
    private lateinit var repeatRows: List<LinearLayout>
    private lateinit var repeatLabels: List<TextView>
    private lateinit var repeatChecks: List<TextView>

    /** 送达方式的三行「行 / 标题 / 对勾」，顺序固定 NOTIFICATION · ISLAND · BOTH。 */
    private lateinit var deliveryRows: List<LinearLayout>
    private lateinit var deliveryLabels: List<TextView>
    private lateinit var deliveryChecks: List<TextView>

    /** 系统没放行实时活动时的一句说明（不可上岛时选中「流体云」只会退化成通知）。 */
    private lateinit var deliveryHint: TextView

    private val weekdayChips = ArrayList<TextView>()
    private val advanceChips = ArrayList<TextView>()
    private val handler = Handler(Looper.getMainLooper())
    private var customInputJob: Runnable? = null

    /** 回填控件时置 true，屏蔽监听器回调，避免「刷新 -> 回调 -> 再刷新」的死循环。 */
    private var suppress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reminder_settings)
        Insets.applyVerticalWithIme(findViewById(R.id.content))
        // 左边缘跟手返回：和卡片详情、外观页同一套手势
        IosBackGesture.attach(this)

        listId = intent.getIntExtra(EXTRA_LIST_ID, 0)
        todoId = intent.getLongExtra(EXTRA_TODO_ID, 0L)
        repo = TodoRepository.get(this)
        val found = if (listId > 0 && todoId > 0L) {
            repo.snapshot(listId).firstOrNull { it.id == todoId }
        } else {
            null
        }
        if (found == null) {
            finish()
            return
        }
        item = found

        bindViews()
        loadFrom(found.reminder)
        refreshAll()
        // 带着已开启的提醒进来（比如权限被撤销过）也引导一次；旋转屏幕不重复弹
        if (savedInstanceState == null && enabled) {
            guidePermissions()
        }
    }

    // ---------- 控件绑定 ----------

    private fun bindViews() {
        subtitle = findViewById(R.id.rem_subtitle)
        preview = findViewById(R.id.rem_preview)
        switchEnabled = findViewById<IosSwitch>(R.id.rem_switch)
        panel = findViewById(R.id.rem_panel)
        timeValue = findViewById(R.id.rem_time)
        // rem_repeat 现在只是一个普通容器（原 RadioGroup），不需要在代码里持有
        repeatRows = listOf(R.id.rem_repeat_once, R.id.rem_repeat_weekly, R.id.rem_repeat_date)
            .map { findViewById(it) }
        repeatLabels = listOf(R.id.rem_repeat_once_label, R.id.rem_repeat_weekly_label, R.id.rem_repeat_date_label)
            .map { findViewById(it) }
        repeatChecks = listOf(R.id.rem_repeat_once_check, R.id.rem_repeat_weekly_check, R.id.rem_repeat_date_check)
            .map { findViewById(it) }
        deliveryRows = listOf(R.id.rem_delivery_notification, R.id.rem_delivery_island, R.id.rem_delivery_both)
            .map { findViewById(it) }
        deliveryLabels = listOf(
            R.id.rem_delivery_notification_label,
            R.id.rem_delivery_island_label,
            R.id.rem_delivery_both_label
        ).map { findViewById(it) }
        deliveryChecks = listOf(
            R.id.rem_delivery_notification_check,
            R.id.rem_delivery_island_check,
            R.id.rem_delivery_both_check
        ).map { findViewById(it) }
        deliveryHint = findViewById(R.id.rem_delivery_hint)
        weekdayBox = findViewById(R.id.rem_weekday_box)
        dateBox = findViewById(R.id.rem_date_box)
        dateValue = findViewById(R.id.rem_date)
        everyday = findViewById(R.id.rem_everyday)
        switchAdvance = findViewById<IosSwitch>(R.id.rem_advance_switch)
        advanceBox = findViewById(R.id.rem_advance_box)
        advanceInput = findViewById(R.id.rem_advance_input)
        modeButton = findViewById(R.id.rem_advance_mode)

        findViewById<View>(R.id.rem_back).setOnClickListener { finish() }

        // 总开关：开 = 落库一条 enabled 的提醒；关 = 落 null（彻底取消）
        // IosSwitch 只在用户操作时回调 onCheckedChange（代码 setChecked 不会回调），
        // 但仍然保留 suppress 兜底，避免刷新时误触发落库。
        switchEnabled.onCheckedChange = { checked ->
            if (!suppress) {
                enabled = checked
                if (checked) guidePermissions()
                refreshAll()
                persist()
            }
        }

        timeValue.setOnClickListener { pickTime() }

        // 重复方式改成 iOS 勾选行：没有 RadioGroup，点整行即选中，样式统一交给 paintRepeatRows。
        listOf(
            R.id.rem_repeat_once to RepeatType.ONCE,
            R.id.rem_repeat_weekly to RepeatType.WEEKLY,
            R.id.rem_repeat_date to RepeatType.DATE
        ).forEach { (id, type) ->
            findViewById<View>(id).setOnClickListener {
                if (suppress || repeat == type) return@setOnClickListener
                applyRepeat(type)
            }
        }

        // 提醒方式：同样没有 RadioGroup，点整行即选中
        listOf(
            R.id.rem_delivery_notification to DeliveryType.NOTIFICATION,
            R.id.rem_delivery_island to DeliveryType.ISLAND,
            R.id.rem_delivery_both to DeliveryType.BOTH
        ).forEach { (id, type) ->
            findViewById<View>(id).setOnClickListener {
                if (suppress || delivery == type) return@setOnClickListener
                delivery = type
                refreshAll()
                persist()
            }
        }

        // 7 个星期胶囊：多选，至少留一天
        val chipIds = listOf(
            R.id.rem_wd_1, R.id.rem_wd_2, R.id.rem_wd_3, R.id.rem_wd_4,
            R.id.rem_wd_5, R.id.rem_wd_6, R.id.rem_wd_7
        )
        chipIds.forEachIndexed { index, id ->
            val chip = findViewById<TextView>(id)
            weekdayChips.add(chip)
            chip.setOnClickListener { toggleWeekday(index + 1) }
        }

        // 「每天」快捷：已是全选时收回成只选周一
        everyday.setOnClickListener {
            // 已是全选时收回成只选周一，否则一键全选
            val makeEveryday = weekdays.size != 7
            weekdays.clear()
            if (makeEveryday) weekdays.addAll(1..7) else weekdays.add(1)
            repeat = RepeatType.WEEKLY
            refreshAll()
            persist()
        }

        dateValue.setOnClickListener { pickDate() }

        // 提前提醒总开关
        switchAdvance.onCheckedChange = { checked ->
            if (!suppress) {
                advanceMinutes = if (checked) advanceMinutes.coerceAtLeast(MIN_ADVANCE) else 0
                if (!checked) advanceAlsoOnTime = false
                refreshAll()
                persist()
            }
        }

        val presetIds = listOf(
            R.id.rem_adv_5, R.id.rem_adv_10, R.id.rem_adv_15, R.id.rem_adv_30, R.id.rem_adv_60
        )
        presetIds.forEachIndexed { index, id ->
            val chip = findViewById<TextView>(id)
            advanceChips.add(chip)
            chip.setOnClickListener {
                advanceMinutes = ADVANCE_PRESETS[index]
                refreshAll()
                persist()
            }
        }

        // 切换提前语义：只提前一次 <-> 提前 + 准点都提醒
        modeButton.setOnClickListener {
            advanceAlsoOnTime = !advanceAlsoOnTime
            refreshAll()
            persist()
        }

        // 自定义提前量：边输边生效（防抖 600ms），回车 / 失焦也会立即生效
        advanceInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                applyCustomAdvance()
                true
            } else {
                false
            }
        }
        advanceInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) applyCustomAdvance()
        }
        advanceInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (suppress) return
                customInputJob?.let { handler.removeCallbacks(it) }
                val job = Runnable { applyCustomAdvance() }
                customInputJob = job
                handler.postDelayed(job, 600)
            }
        })

        // 清除提醒：开关归零 + 状态复位 + 落 null
        findViewById<View>(R.id.rem_clear).setOnClickListener {
            enabled = false
            advanceMinutes = 0
            advanceAlsoOnTime = false
            delivery = DeliveryType.BOTH
            weekdays.clear()
            repeat = RepeatType.ONCE
            refreshAll()
            persist()
        }
    }

    // ---------- 状态 <-> 控件 ----------

    /** 用已有提醒（可能为 null）初始化界面状态。 */
    private fun loadFrom(reminder: Reminder?) {
        val today = LocalDate.now().toEpochDay()
        if (reminder == null) {
            enabled = false
            timeMinutes = DEFAULT_TIME
            repeat = RepeatType.ONCE
            weekdays.clear()
            dateEpochDay = today
            advanceMinutes = 0
            advanceAlsoOnTime = false
            delivery = DeliveryType.BOTH
            return
        }
        enabled = reminder.enabled
        timeMinutes = reminder.timeMinutes.coerceIn(0, 1439)
        repeat = reminder.repeat
        weekdays.clear()
        weekdays.addAll(reminder.weekdays.filter { it in 1..7 })
        dateEpochDay = reminder.dateEpochDay.coerceAtLeast(today)
        advanceMinutes = reminder.advanceMinutes.coerceIn(0, 1440)
        advanceAlsoOnTime = reminder.advanceAlsoOnTime
        delivery = reminder.delivery
    }

    /** 当前界面状态 -> Reminder（顺带把下次触发时刻算好写进去）。 */
    private fun buildReminder(): Reminder {
        val base = Reminder(
            timeMinutes = timeMinutes.coerceIn(0, 1439),
            repeat = repeat,
            weekdays = if (repeat == RepeatType.WEEKLY) weekdays.toSet() else emptySet(),
            dateEpochDay = if (repeat == RepeatType.DATE) dateEpochDay else 0L,
            advanceMinutes = if (advanceMinutes > 0) advanceMinutes else 0,
            advanceAlsoOnTime = advanceAlsoOnTime && advanceMinutes > 0,
            delivery = delivery,
            enabled = true,
            nextTriggerAt = 0L
        )
        val now = System.currentTimeMillis()
        return base.copy(nextTriggerAt = ReminderSchedule.nextTrigger(base, now) ?: 0L)
    }

    /** 把状态回填到控件；[syncAdvanceInput] 为 false 时不重写输入框（正在打字）。 */
    private fun refreshAll(syncAdvanceInput: Boolean = true) {
        suppress = true

        subtitle.text = item?.title.orEmpty()
        switchEnabled.setChecked(enabled)
        panel.visibility = if (enabled) View.VISIBLE else View.GONE

        // 顶部实时预览
        preview.text = if (enabled) {
            ReminderSchedule.summary(buildReminder(), System.currentTimeMillis())
        } else {
            getString(R.string.rem_preview_off)
        }

        timeValue.text = formatTime(timeMinutes)

        paintRepeatRows(repeat)
        paintDeliveryRows(delivery)
        // 系统没放行实时活动时补一句说明，避免用户选了「流体云」却什么都没看到
        deliveryHint.visibility = if (canPostPromotedSafely()) View.GONE else View.VISIBLE
        weekdayBox.visibility = if (repeat == RepeatType.WEEKLY) View.VISIBLE else View.GONE
        dateBox.visibility = if (repeat == RepeatType.DATE) View.VISIBLE else View.GONE

        weekdayChips.forEachIndexed { index, chip -> paintChip(chip, weekdays.contains(index + 1)) }
        paintChip(everyday, weekdays.size == 7)
        dateValue.text = LocalDate.ofEpochDay(dateEpochDay).format(DATE_FORMAT)

        val advanceOn = advanceMinutes > 0
        switchAdvance.setChecked(advanceOn)
        advanceBox.visibility = if (advanceOn) View.VISIBLE else View.GONE
        advanceChips.forEachIndexed { index, chip ->
            chip.text = getString(R.string.rem_advance_chip, ADVANCE_PRESETS[index])
            paintChip(chip, ADVANCE_PRESETS[index] == advanceMinutes)
        }
        if (syncAdvanceInput) {
            advanceInput.setText(if (advanceOn) advanceMinutes.toString() else "")
        }
        modeButton.visibility = if (advanceOn) View.VISIBLE else View.GONE
        modeButton.text = getString(
            if (advanceAlsoOnTime) R.string.rem_advance_mode_both else R.string.rem_advance_mode_once
        )

        suppress = false
    }

    /** 切重复方式：默认「每周几」全选，指定日期不早于今天，然后落库。 */
    private fun applyRepeat(type: RepeatType) {
        repeat = type
        // 切到「每周几」默认全选，避免一进去就是空选
        if (repeat == RepeatType.WEEKLY && weekdays.isEmpty()) {
            weekdays.addAll(1..7)
        }
        // 指定日期不早于今天
        if (repeat == RepeatType.DATE) {
            val today = LocalDate.now().toEpochDay()
            if (dateEpochDay < today) dateEpochDay = today
        }
        refreshAll()
        persist()
    }

    /** 重复方式的勾选行：选中整行淡蓝底 + 蓝字 + 蓝色对勾，未选只留按压反馈（对齐设置页单选行）。 */
    private fun paintRepeatRows(selected: RepeatType) {
        val order = listOf(RepeatType.ONCE, RepeatType.WEEKLY, RepeatType.DATE)
        repeatRows.forEachIndexed { index, row ->
            val on = order[index] == selected
            row.background = getDrawable(if (on) R.drawable.bg_row_selected else R.drawable.bg_check_row)
            repeatLabels[index].setTextColor(getColor(if (on) R.color.brand else R.color.text_primary))
            repeatChecks[index].visibility = if (on) View.VISIBLE else View.GONE
        }
    }

    /**
     * 送达方式的勾选行：与重复方式同一套样式（选中整行淡蓝底 + 蓝字 + 蓝勾）。
     * 三行顺序固定 NOTIFICATION · ISLAND · BOTH，必须与 bindViews() 的绑定顺序一致。
     */
    private fun paintDeliveryRows(selected: DeliveryType) {
        val order = listOf(DeliveryType.NOTIFICATION, DeliveryType.ISLAND, DeliveryType.BOTH)
        deliveryRows.forEachIndexed { index, row ->
            val on = order[index] == selected
            row.background = getDrawable(if (on) R.drawable.bg_row_selected else R.drawable.bg_check_row)
            deliveryLabels[index].setTextColor(getColor(if (on) R.color.brand else R.color.text_primary))
            deliveryChecks[index].visibility = if (on) View.VISIBLE else View.GONE
        }
    }

    /** 选中的胶囊用淡品牌底 + 品牌字，未选中的用浅灰填充，和首页的类型标签一致。 */
    private fun paintChip(chip: TextView, on: Boolean) {
        chip.setTextColor(getColor(if (on) R.color.brand else R.color.text_secondary))
        chip.background = getDrawable(if (on) R.drawable.bg_type_chip else R.drawable.bg_input)
    }

    // ---------- 交互 ----------

    /** 星期多选：不允许把最后一天也取消掉。 */
    private fun toggleWeekday(day: Int) {
        if (weekdays.contains(day)) {
            if (weekdays.size <= 1) {
                Toast.makeText(this, R.string.rem_weekday_min, Toast.LENGTH_SHORT).show()
                return
            }
            weekdays.remove(day)
        } else {
            weekdays.add(day)
        }
        repeat = RepeatType.WEEKLY
        refreshAll()
        persist()
    }

    private fun pickTime() {
        // iOS 风格滚轮（小时 / 分钟），不再用系统的表盘式 TimePickerDialog
        IosPicker.showTime(
            this,
            getString(R.string.picker_time_title),
            timeMinutes / 60,
            timeMinutes % 60
        ) { hour, minute ->
            timeMinutes = hour * 60 + minute
            refreshAll()
            persist()
        }
    }

    private fun pickDate() {
        // iOS 风格滚轮（年 / 月 / 日），不允许选到今天之前
        val today = LocalDate.now()
        val base = LocalDate.ofEpochDay(dateEpochDay.coerceAtLeast(today.toEpochDay()))
        IosPicker.showDate(this, getString(R.string.picker_date_title), today, base) { picked ->
            if (picked.isBefore(today)) {
                // 滚轮能一直往回滚，选中过去的日子就退回今天并提示，不默默改值
                Toast.makeText(this, R.string.picker_date_too_early, Toast.LENGTH_SHORT).show()
                return@showDate
            }
            dateEpochDay = picked.toEpochDay()
            repeat = RepeatType.DATE
            refreshAll()
            persist()
        }
    }

    private fun applyCustomAdvance() {
        val typed = advanceInput.text.toString().trim()
        val value = (typed.toIntOrNull() ?: 0).coerceIn(0, MAX_ADVANCE)
        if (value == advanceMinutes) return
        advanceMinutes = value
        if (value == 0) advanceAlsoOnTime = false
        refreshAll(syncAdvanceInput = false)
        persist()
    }

    // ---------- 落库 + 同步闹钟 + 刷新小组件 ----------

    private fun persist() {
        val value = if (enabled) buildReminder() else null
        lifecycleScope.launch {
            repo.setReminder(listId, todoId, value)
            // 现取更新后的那条（含 data-core 在落盘时写回的 nextTriggerAt）
            val updated = repo.snapshot(listId).firstOrNull { it.id == todoId }
            if (updated != null) {
                ReminderScheduler.sync(this@ReminderSettingsActivity, listId, updated)
            }
            WidgetUpdater.refreshNow(this@ReminderSettingsActivity, listId)
        }
    }

    // ---------- 权限引导 ----------

    private fun guidePermissions() {
        // 一次只引导一件事，否则三个弹窗会叠在一起
        // 精确闹钟权限：没有它只能降级成不精确提醒
        if (!ReminderScheduler.canScheduleExact(this)) {
            val dialog = AlertDialog.Builder(this)
                .setTitle(R.string.rem_exact_title)
                .setMessage(R.string.rem_exact_message)
                .setPositiveButton(R.string.rem_exact_ok) { _, _ ->
                    runCatching {
                        startActivity(ReminderScheduler.exactPermissionIntent(this))
                    }
                }
                .setNegativeButton(R.string.rem_exact_cancel, null)
                .create()
            // 弹层动画与其它页一致
            dialog.applyIosAnimation()
            dialog.show()
            return
        }
        // Android 13+ 通知权限：没有它提醒响了也看不到
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
            return
        }
        // Android 16 实时更新（上岛）：系统没放行时提醒只能当普通通知
        if (Build.VERSION.SDK_INT >= 36 && !canPostPromoted()) {
            val dialog = AlertDialog.Builder(this)
                .setTitle(R.string.rem_promote_title)
                .setMessage(R.string.rem_promote_message)
                .setPositiveButton(R.string.rem_promote_ok) { _, _ ->
                    runCatching {
                        startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        )
                    }
                }
                .setNegativeButton(R.string.rem_promote_cancel) { _, _ ->
                    // 「暂不」= 不开启提醒：把总开关复位并落库，否则开关停在开启位、下次进页面还会再弹
                    enabled = false
                    refreshAll()
                    persist()
                }
                .create()
            dialog.applyIosAnimation()
            dialog.show()
        }
    }

    /**
     * 通知权限弹窗回来后接着走后面的引导（上岛）。
     * 不续接的话，用户点「允许」仍停留在本页，要退出再进提醒页才会看到第 (c) 步。
     * 只在授予时续接：拒绝时系统不会再弹窗，再调 requestPermissions 会立即返回拒绝而陷入死循环。
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIFICATIONS &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            guidePermissions()
        }
    }

    /** 系统是否允许把本应用的通知提升成实时更新（上岛）。 */
    private fun canPostPromoted(): Boolean {
        val manager = getSystemService(NotificationManager::class.java) ?: return false
        return manager.canPostPromotedNotifications()
    }

    /**
     * [canPostPromoted] 的版本安全检查：canPostPromotedNotifications 是 API 36 才有的方法，
     * 低版本直接调用会抛 NoSuchMethodError，所以任何地方调它都得先过 SDK 门槛。
     */
    private fun canPostPromotedSafely(): Boolean =
        Build.VERSION.SDK_INT >= 36 && canPostPromoted()

    // ---------- 小工具 ----------

    private fun formatTime(minutes: Int): String =
        String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes / 60, minutes % 60)

    companion object {
        const val EXTRA_LIST_ID = "list_id"
        const val EXTRA_TODO_ID = "todo_id"

        private const val REQ_NOTIFICATIONS = 1

        /** 默认提醒时间：早上 8:00。 */
        private const val DEFAULT_TIME = 8 * 60

        /** 提前量的最小值 / 最大值（分钟）。 */
        private const val MIN_ADVANCE = 5
        private const val MAX_ADVANCE = 1440

        private val ADVANCE_PRESETS = intArrayOf(5, 10, 15, 30, 60)
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")
    }
}

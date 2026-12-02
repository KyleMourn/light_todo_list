package com.lighttodo.app

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.lighttodo.app.data.TodoRepository
import com.lighttodo.app.reminder.ReminderSchedule
import com.lighttodo.app.ui.IosBackGesture
import com.lighttodo.app.ui.IosMotion
import com.lighttodo.app.ui.IosSwitch
import com.lighttodo.app.ui.applyIosAnimation
import com.lighttodo.app.ui.Insets
import com.lighttodo.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 单条待办的编辑页：边打字边自动保存并刷新小组件，不需要「保存」按钮。
 */
class EditTodoActivity : ComponentActivity() {

    private var listId: Int = 0
    private var todoId: Long = 0L
    private lateinit var repo: TodoRepository
    private lateinit var edit: EditText
    private lateinit var pinSwitch: IosSwitch
    private var saveJob: Job? = null
    private var lastApplied: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_todo)
        Insets.applyVerticalWithIme(findViewById(R.id.content))
        // 左边缘跟手返回（松手按位移/速度判定，未过门限弹簧弹回）
        IosBackGesture.attach(this)

        listId = intent.getIntExtra(EXTRA_LIST_ID, 0)
        todoId = intent.getLongExtra(EXTRA_TODO_ID, 0L)
        repo = TodoRepository.get(this)

        val item = repo.snapshot(listId).firstOrNull { it.id == todoId }
        if (listId <= 0 || item == null) {
            finish()
            return
        }
        lastApplied = item.title

        findViewById<View>(R.id.back).setOnClickListener { finish() }

        edit = findViewById(R.id.edit)
        edit.setText(item.title)
        edit.setSelection(edit.text.length)
        edit.requestFocus()

        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                // 键盘「完成」不产生换行，但粘贴进来的文本可能带换行：标题只存一行，
                // 否则小组件行会因为 \n 提前断行、后面的文字看不到。
                val raw = s?.toString().orEmpty()
                if (raw.contains('\n')) {
                    val clean = raw.replace("\n", "")
                    edit.setText(clean)
                    edit.setSelection(clean.length)
                    return
                }
                scheduleSave(raw)
            }
        })

        // 顶部提醒入口：点开同一个提醒设置页（extras 与卡片详情保持一致）
        findViewById<View>(R.id.reminder_row).setOnClickListener {
            startActivity(
                Intent(this, ReminderSettingsActivity::class.java)
                    .putExtra(ReminderSettingsActivity.EXTRA_LIST_ID, listId)
                    .putExtra(ReminderSettingsActivity.EXTRA_TODO_ID, todoId)
            )
        }
        // 必须先绑定控件再读取状态：bindPin() 会调用 pinSwitch.setChecked()，
        // 之前把 findViewById 放在 bindPin() 之后，导致启动即 lateinit 未初始化崩溃。
        // 整行都能点：IosSwitch 只有 31dp 高，点在行内其它位置时由行点击把同一个状态切过去。
        // 开关自己处理触摸并回调 onCheckedChange，两条路径最终都走 persistPin 落库。
        pinSwitch = findViewById<IosSwitch>(R.id.pin_switch)
        findViewById<View>(R.id.pin_row).setOnClickListener { applyPin(!pinSwitch.isChecked) }
        pinSwitch.onCheckedChange = { checked -> persistPin(checked) }
        bindReminder()
        bindPin()

        findViewById<TextView>(R.id.delete).apply {
            setOnClickListener { confirmDelete() }
            // 破坏性操作也一样有按下收缩，避免只有卡片行会「动」的割裂感
            IosMotion.pressable(this)
        }
        IosMotion.pressable(findViewById(R.id.reminder_row))
        IosMotion.pressable(findViewById(R.id.pin_row))
    }

    /** 删除是不可逆操作：先弹二次确认，确认后才真正删除并退出。 */
    private fun confirmDelete() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.edit_delete_title)
            .setMessage(R.string.edit_delete_message)
            // negative 在左、positive 在右，正好是「取消 / 删除」
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> performDelete() }
            .create()
        // 弹层统一用应用内的白底圆角卡片与 iOS 弹出动画（0.94 → 1 缩放淡入）
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_dialog)
        dialog.applyIosAnimation()
        dialog.show()
        // 删除是破坏性操作，用危险色文字区分
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(getColor(R.color.text_danger))
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(getColor(R.color.text_secondary))
    }

    /** 确认后的删除：落库 + 刷新小组件 + 退出（与原删除逻辑一致）。 */
    private fun performDelete() {
        lifecycleScope.launch {
            repo.delete(listId, todoId)
            WidgetUpdater.refreshNow(this@EditTodoActivity, listId)
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        // 触发条件：改完标题后 400ms 防抖还没到就按返回（或从最近任务划掉），Activity 紧接着销毁。
        // 为什么必须改作用域：挂在 lifecycleScope 上的收尾写入会随 Activity 一起被取消，
        // 这一次输入就永久丢失（桌面卡片和 App 里都还是旧标题）。
        // 为什么这么修：收尾落库改挂进程级的 finalSaveScope（带 SupervisorJob、从不取消），
        // 并且只把仓库实例、Application Context、id 与标题字符串捕获进协程，不引用 Activity，
        // 于是 Activity 销毁既取消不了这次写入，这次写入也不会长期持有 Activity。
        saveJob?.cancel() // 还在计时的防抖任务属于 lifecycleScope，交给下面这次收尾写入负责
        val repository = repo
        val appContext = applicationContext
        val id = listId
        val todo = todoId
        val value = edit.text.toString().trim()
        // 跟「库里的当前标题」比，而不是跟 lastApplied 比：防抖任务可能已经把 lastApplied
        // 提前写成新值、却在 rename 落盘途中被取消，只看 lastApplied 会把这次丢输入误判成已保存。
        val saved = repository.snapshot(id).firstOrNull { it.id == todo }?.title
        if (value.isEmpty() || value == saved) {
            return
        }
        lastApplied = value
        finalSaveScope.launch {
            withContext(Dispatchers.IO) { repository.rename(id, todo, value) }
            // 刷小组件必须跟落库在同一次收尾写入里跑完：少了它，库里已改而桌面卡片还是旧标题
            WidgetUpdater.update(appContext, id)
        }
    }

    /** 入口上显示当前提醒摘要；没有提醒、或日期已经过去，都显示「未开启提醒」。 */
    private fun bindReminder() {
        val reminder = repo.snapshot(listId).firstOrNull { it.id == todoId }?.reminder
        // 只看「非空」不够：指定日期的提醒过了那个时刻就没有下一次（nextTrigger 返回 null），
        // 此时 summary() 只能算出「已过期」，于是从没开过闹钟的待办也会显示过期。
        val active = reminder?.takeIf { ReminderSchedule.nextTrigger(it, System.currentTimeMillis()) != null }
        findViewById<TextView>(R.id.reminder_text).text =
            if (active != null) ReminderSchedule.summary(active) else getString(R.string.rem_preview_off)
        findViewById<android.widget.ImageView>(R.id.reminder_icon).setImageResource(
            if (active != null) R.drawable.ic_alarm_on else R.drawable.ic_alarm_off
        )
    }

    override fun onResume() {
        super.onResume()
        // 从提醒设置页返回时摘要会变
        bindReminder()
        // 置顶也可能在列表页被拖动取消，回来时以库里的值为准
        bindPin()
    }

    /** 置顶开关跟着数据走：只读展示，改动由开关监听器负责落库。 */
    private fun bindPin() {
        val pinned = repo.snapshot(listId).firstOrNull { it.id == todoId }?.pinned ?: false
        // IosSwitch.setChecked 只是代码设置状态，不会触发 onCheckedChange，所以不需要防回环标记
        pinSwitch.setChecked(pinned)
        setPinIcon(pinned)
    }

    /** 代码切换置顶（整行点击用）：先同步控件状态，再落库。 */
    private fun applyPin(pinned: Boolean) {
        pinSwitch.setChecked(pinned)
        persistPin(pinned)
    }

    /** 置顶状态变化后的统一出口：换图标 + 落库 + 刷新小组件（顺序与原来一致）。 */
    private fun persistPin(pinned: Boolean) {
        setPinIcon(pinned)
        lifecycleScope.launch {
            repo.setPinned(listId, todoId, pinned)
            WidgetUpdater.refreshNow(this@EditTodoActivity, listId)
        }
    }

    private fun setPinIcon(pinned: Boolean) {
        findViewById<android.widget.ImageView>(R.id.pin_icon)
            .setImageResource(if (pinned) R.drawable.ic_pin_on else R.drawable.ic_pin_off)
    }

    private fun scheduleSave(text: String) {
        saveJob?.cancel()
        saveJob = lifecycleScope.launch {
            delay(400)
            flush(text)
        }
    }

    private suspend fun flush(text: String) {
        val value = text.trim()
        if (value.isEmpty() || value == lastApplied) {
            return
        }
        lastApplied = value
        repo.rename(listId, todoId, value)
        WidgetUpdater.refreshNow(this, listId)
    }

    companion object {
        const val EXTRA_LIST_ID = "list_id"
        const val EXTRA_TODO_ID = "todo_id"

        /**
         * 「离开页面时把最后一次输入补落库」专用的进程级作用域。
         *
         * 生命周期：归类加载器/进程管——companion object 每个进程只有一份，任何 Activity 实例的
         * 创建与销毁都动不了它；它带 SupervisorJob 且从不 cancel，所以 launch 出去的协程一定能把
         * rename + WidgetUpdater.update 跑完。之所以需要它：onPause 的那次收尾落库若挂在
         * lifecycleScope 上，Activity 一销毁协程就被取消，最后一次输入会丢。
         * 为什么不会泄漏 Activity：launch 的闭包只捕获 TodoRepository 实例、Application Context
         * 以及 listId/todoId/标题这些值，没有任何 Activity 引用，作用域长期存活也不会把页面留下。
         */
        private val finalSaveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}

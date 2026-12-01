package com.lighttodo.app.data

import android.content.Context
import android.content.SharedPreferences
import com.lighttodo.app.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 待办数据的唯一入口。数据按「卡片」隔离：一个桌面小组件实例 = 一个列表，
 * 列表 id 就是 appWidgetId，存储键为 `list_<id>`。
 *
 * 约定：所有写操作都走这里，写完由调用方刷新对应小组件；
 * 界面层不允许直接读写持久化。
 */
class TodoRepository private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val cache = HashMap<Int, MutableStateFlow<List<TodoItem>>>()

    /**
     * 所有「读当前列表 → 改 → 落盘」的写路径共用一把锁。
     *
     * 没有它时两个并发写（例如桌面卡片上快速连点两次勾选，或勾选与改提醒同时发生）
     * 会各自基于同一份旧列表计算，后提交的那个把前一个的改动整体覆盖掉。
     */
    private val writeLock = Mutex()

    /** 保护 nextId() 的「读计数器 → 取大 → 写回」，避免两条新增并发拿到同一个 id。 */
    private val idLock = Any()

    private fun holder(listId: Int): MutableStateFlow<List<TodoItem>> = synchronized(cache) {
        cache.getOrPut(listId) { MutableStateFlow(readAll(listId)) }
    }

    fun flow(listId: Int): StateFlow<List<TodoItem>> = holder(listId).asStateFlow()

    /** 小组件渲染用：同步拿当前快照，不订阅 Flow。 */
    fun snapshot(listId: Int): List<TodoItem> = holder(listId).value

    suspend fun add(listId: Int, title: String, column: Int = 0): Unit = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val text = title.trim()
            if (text.isEmpty()) {
                return@withContext
            }
            val current = holder(listId).value
            val now = System.currentTimeMillis()
            // 不再复用被删条目的 id：EditTodoActivity 与提醒的 PendingIntent/通知都按 id 定位，
            // 复用会让旧通知、旧闹钟指到这条新待办上。持久化细节见 nextId() 的注释。
            val next = TodoItem(
                id = nextId(),
                title = text,
                done = false,
                createdAt = now,
                updatedAt = now,
                column = column.coerceIn(0, 1)
            )
            commit(listId, current + next)
        }
    }

    suspend fun setDone(listId: Int, id: Long, done: Boolean): Unit = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val now = System.currentTimeMillis()
            commit(
                listId,
                holder(listId).value.map {
                    if (it.id == id) {
                        it.copy(done = done, updatedAt = now, movedAt = now, order = 0L)
                    } else {
                        it
                    }
                }
            )
        }
    }

    suspend fun toggle(listId: Int, id: Long): Unit = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val now = System.currentTimeMillis()
            commit(
                listId,
                holder(listId).value.map {
                    if (it.id == id) {
                        it.copy(done = !it.done, updatedAt = now, movedAt = now, order = 0L)
                    } else {
                        it
                    }
                }
            )
        }
    }

    suspend fun setPinned(listId: Int, id: Long, pinned: Boolean): Unit =
        withContext(Dispatchers.IO) {
        writeLock.withLock {
                commit(
                    listId,
                    holder(listId).value.map { if (it.id == id) it.copy(pinned = pinned) else it }
                )
        }
    }

    /**
     * 拖动排序：按界面上的最终顺序重写 order（1、2、3… 乘 1000，留出插入余量）。
     * [unpinId] 是本次被拖动的那条——拖动置顶项时顺手取消置顶，避免它又被排回顶部。
     */
    suspend fun applyOrder(
        listId: Int,
        orderedIds: List<Long>,
        unpinId: Long? = null
    ): Unit = withContext(Dispatchers.IO) {
        writeLock.withLock {
            if (orderedIds.isEmpty()) {
                return@withContext
            }
            val positions = orderedIds.withIndex()
                .associate { (index, id) -> id to (index + 1).toLong() * ORDER_STEP }
            commit(
                listId,
                holder(listId).value.map { item ->
                    val position = positions[item.id]
                    when {
                        position == null -> item
                        item.id == unpinId -> item.copy(order = position, pinned = false)
                        else -> item.copy(order = position)
                    }
                }
            )
        }
    }

    suspend fun rename(listId: Int, id: Long, title: String): Unit = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val text = title.trim()
            if (text.isEmpty()) {
                return@withContext
            }
            val now = System.currentTimeMillis()
            commit(
                listId,
                holder(listId).value.map {
                    if (it.id == id) it.copy(title = text, updatedAt = now) else it
                }
            )
        }
    }

    /**
     * 删除一条待办。
     *
     * 为什么要先撤销提醒、再落库：提醒的维护挂在 [commit] 的钩子上，而钩子遍历的是 commit
     * 收到的那份**新**列表——被删掉的这条已经不在里面，sync 永远不会为它跑，它在
     * AlarmManager 里的准点/提前/稍后三条闹钟与已经发出去的通知都会留在系统里：闹钟到点
     * 照旧弹「轻待办 · 提醒」，通知点进去指向一条已经不存在的待办。所以在替换列表之前，
     * 先按「删除前」那份快照把这一条撤销掉，再让 commit 去维护剩下的条目。
     *
     * 这里不需要像删卡片那样附加清「保留通知」标记：被删的待办 id 由 [nextId] 单调发放、
     * 永不复用（见 nextId 的注释），留下的 keep_<list>_<id> 没有任何人会再读到，是惰性残留；
     * 而删卡片时的 listId 是系统分配的 appWidgetId，存在被重新分配的可能，所以那边必须清。
     */
    suspend fun delete(listId: Int, id: Long): Unit = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val current = holder(listId).value
            current.firstOrNull { it.id == id }?.let { removed ->
                // cancel = 撤三条闹钟 + 按 tag 撤通知；找不到这条就没闹钟可撤，跳过
                runCatching { ReminderScheduler.cancel(appContext, listId, removed.id) }
            }
            commit(listId, current.filterNot { it.id == id })
        }
    }

    /**
     * 设置/清除某条待办的提醒。
     * 刻意不动 updatedAt，避免打乱「按最后修改时间」排序；
     * 闹钟由 commit 的统一钩子自动维护。
     */
    suspend fun setReminder(listId: Int, id: Long, reminder: Reminder?): Unit =
        withContext(Dispatchers.IO) {
        writeLock.withLock {
                commit(
                    listId,
                    holder(listId).value.map { if (it.id == id) it.copy(reminder = reminder) else it }
                )
        }
    }

    /** 只推进「下次提醒时刻」（闹钟准点响完后调用），同样不改 updatedAt。 */
    suspend fun setReminderNextTrigger(listId: Int, id: Long, nextTriggerAt: Long): Unit =
        withContext(Dispatchers.IO) {
        writeLock.withLock {
                commit(
                    listId,
                    holder(listId).value.map {
                        if (it.id == id && it.reminder != null) {
                            it.copy(reminder = it.reminder.copy(nextTriggerAt = nextTriggerAt))
                        } else {
                            it
                        }
                    }
                )
        }
    }

    /**
     * 只负责落盘与通知；展示顺序由 sortForDisplay(...) 按卡片的排序配置决定。
     *
     * 注意钩子遍历的只有 [list]（落盘后的新列表）：被删掉的条目不在其中，所以删除路径必须
     * 自己在调用 commit 之前撤销那一条的提醒（见 [delete]），不能指望这个钩子兜底。
     */
    private fun commit(listId: Int, list: List<TodoItem>) {
        holder(listId).value = list
        prefs.edit().putString(keyOf(listId), encode(list)).apply()
        // 统一调度钩子：所有写路径（增/删/改/勾选/改提醒）落盘后自动维护闹钟。
        // ReminderScheduler.sync 只碰 AlarmManager 与通知，不回写本仓库，所以不会递归。
        list.forEach { item ->
            runCatching { ReminderScheduler.sync(appContext, listId, item) }
        }
    }

    /**
     * 旧版本只有一个全局列表（键 items_json）。第一次拿到实例 id 时把它搬进该实例，
     * 搬完删掉旧键，避免多个实例重复读到同一份数据。
     */
    fun migrateLegacyIfNeeded(firstListId: Int) {
        if (firstListId <= 0) {
            return
        }
        synchronized(this) {
            if (prefs.getBoolean(KEY_MIGRATED, false)) {
                return
            }
            val legacy = prefs.getString(KEY_LEGACY_ITEMS, null)
            if (!legacy.isNullOrBlank() && prefs.getString(keyOf(firstListId), null) == null) {
                prefs.edit()
                    .putString(keyOf(firstListId), legacy)
                    .remove(KEY_LEGACY_ITEMS)
                    .putBoolean(KEY_MIGRATED, true)
                    .apply()
                synchronized(cache) { cache.remove(firstListId) }
            } else {
                prefs.edit()
                    .remove(KEY_LEGACY_ITEMS)
                    .putBoolean(KEY_MIGRATED, true)
                    .apply()
            }
        }
    }

    private fun keyOf(listId: Int): String = "$LIST_KEY_PREFIX$listId"

    /**
     * 生成一个永不复用的待办 id（全链路按 Long 传，且调用方用 0L 表示「没有选中条目」，
     * 所以必须返回 > 0 的值）。
     *
     * 触发条件：旧实现取「当前列表最大 id + 1」。删掉最大 id 那条（例如删掉最后一条）后再新增，
     * 新待办会重新拿到刚被释放的 id；而 EditTodoActivity 用 id 定位条目、提醒通知与闹钟的
     * PendingIntent requestCode 也按 (listId, todoId) 算，于是旧引用会指向这条新待办
     * （点旧通知打开错的条目、旧闹钟取消不掉新的）。
     *
     * 为什么这么修：把「下一个可用 id」存进同一份 prefs，只增不减；每次取用时再与现有数据里的
     * 最大 id 取大，这样即使计数器写盘丢失（apply 异步、进程被杀）或被旧数据覆盖，也只会从
     * 已有事实重新推导，永远不会退回到已经用过的 id。计数器用 commit() 同步写盘：apply() 是
     * 异步的，进程紧接着被杀时计数器可能没落盘，只靠计数器就会回退。
     */
    private fun nextId(): Long = synchronized(idLock) {
        val persisted = prefs.getLong(KEY_NEXT_ID, 0L)
        val base = maxOf(persisted, maxExistingTodoId())
        val next = base + 1L
        prefs.edit().putLong(KEY_NEXT_ID, next).commit()
        next
    }

    /**
     * 现有数据里出现过的最大待办 id，作为计数器的播种下界。
     *
     * 必须扫描的原因：升级安装的用户 prefs 里已经有 list_<id> 的旧待办（id 从 1 开始），
     * 计数器还没写过时若从 0 起步，第一次新增就会和这些老条目撞 id。旧版全局键 items_json
     * 在被 migrateLegacyIfNeeded 搬走之前也要算进来。列表数量等于桌面卡片数量，
     * 通常只有一两个，所以每次新增都扫一遍的成本可忽略。
     */
    private fun maxExistingTodoId(): Long =
        prefs.all.asSequence()
            .filter { (key, _) -> key.startsWith(LIST_KEY_PREFIX) || key == KEY_LEGACY_ITEMS }
            // 计数器本身是 Long，非 String 的值自然被这里滤掉，不用另外判断类型。
            .mapNotNull { (_, value) -> value as? String }
            .maxOfOrNull { raw -> decode(raw).maxOfOrNull { it.id } ?: 0L }
            ?: 0L

    private fun readAll(listId: Int): List<TodoItem> =
        decode(prefs.getString(keyOf(listId), null))

    private fun encode(list: List<TodoItem>): String {
        val array = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("title", item.title)
                .put("done", item.done)
                .put("createdAt", item.createdAt)
                .put("updatedAt", item.updatedAt)
                .put("pinned", item.pinned)
                .put("movedAt", item.movedAt)
                .put("order", item.order)
                .put("column", item.column)
            // 没有提醒就不写这个键（旧数据天然缺该键，decode 得到 null）
            item.reminder?.let { obj.put("reminder", it.encode()) }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decode(raw: String?): List<TodoItem> {
        if (raw.isNullOrBlank()) {
            return emptyList()
        }
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val obj = array.getJSONObject(index)
                val created = obj.optLong("createdAt")
                TodoItem(
                    id = obj.optLong("id"),
                    title = obj.optString("title"),
                    done = obj.optBoolean("done"),
                    createdAt = created,
                    updatedAt = obj.optLong("updatedAt", created),
                    pinned = obj.optBoolean("pinned", false),
                    movedAt = obj.optLong("movedAt", 0L),
                    order = obj.optLong("order", 0L),
                    column = obj.optInt("column", 0).coerceIn(0, 1),
                    // 缺键 / 脏数据都得到 null，不影响老数据读取
                    reminder = Reminder.decode(obj.optJSONObject("reminder"))
                )
            }.filter { it.title.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "light_todo"
        /** 列表存储键前缀（keyOf 使用）；播种计数器时要按它识别出所有列表键。 */
        private const val LIST_KEY_PREFIX = "list_"
        private const val KEY_LEGACY_ITEMS = "items_json"
        private const val KEY_MIGRATED = "migrated_v2"

        /**
         * 「下一个可用待办 id」的持久化键，语义是「已发出的最大 id」，只增不减。
         * 与列表数据同放 light_todo 这份 prefs，进程被杀/重启后都不会回退。
         */
        private const val KEY_NEXT_ID = "next_todo_id"

        /** 手动排序的步长：写 order 时留出空档，以后要在两条之间插队也有位置可放。 */
        private const val ORDER_STEP = 1000L

        @Volatile
        private var instance: TodoRepository? = null

        fun get(context: Context): TodoRepository =
            instance ?: synchronized(this) {
                instance ?: TodoRepository(context).also { instance = it }
            }
    }
}
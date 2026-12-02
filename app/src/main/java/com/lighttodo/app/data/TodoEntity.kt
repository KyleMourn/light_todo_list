package com.lighttodo.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 待办在 Room 里的一行。
 *
 * 一个桌面卡片（appWidgetId）= 一个列表，所以主键是 (listId, id)：
 * 同一个 id 在不同卡片里互不干扰，列表内部永远唯一（id 由 TodoRepository 单调发放）。
 *
 * 提醒是一组可空列，全部为 null 表示这条没有提醒。
 * 不用 @Embedded 展平是因为 Reminder 是纯 Kotlin 数据类（刻意不带 Room 注解，方便单测），
 * 摊成列后 DAO 里全是普通 SQL，排查问题直接看表就行。
 */
@Entity(tableName = "todos", primaryKeys = ["listId", "id"])
data class TodoEntity(
    val listId: Int,
    val id: Long,
    val title: String,
    val done: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
    val movedAt: Long,
    val order: Long,
    val column: Int,
    val reminderTimeMinutes: Int? = null,
    val reminderRepeat: String? = null,
    /** 逗号分隔的星期序号（1=周一 .. 7=周日）；null 表示提醒不存在，空串表示每天。 */
    val reminderWeekdays: String? = null,
    val reminderDateEpochDay: Long? = null,
    val reminderAdvanceMinutes: Int? = null,
    val reminderAdvanceAlsoOnTime: Boolean? = null,
    /** 送达方式 DeliveryType.name；null 表示迁移前的老数据，读出时按默认「两者都有」处理。 */
    val reminderDelivery: String? = null,
    val reminderEnabled: Boolean? = null,
    val reminderNextTriggerAt: Long? = null
)

/** 计数器所在的元数据表；当前只存 next_todo_id。 */
@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val name: String,
    val value: Long
)

/** 行 → 领域对象；提醒列全为 null 时得到 reminder = null。 */
fun TodoEntity.toTodoItem(): TodoItem = TodoItem(
    id = id,
    title = title,
    done = done,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned,
    movedAt = movedAt,
    order = order,
    column = column.coerceIn(0, 1),
    reminder = reminderOf()
)

private fun TodoEntity.reminderOf(): Reminder? {
    // timeMinutes 与 repeat 都为空时说明这行没有提醒（写入侧保证两者同时为 null）
    if (reminderTimeMinutes == null && reminderRepeat == null) {
        return null
    }
    val repeat = runCatching { RepeatType.valueOf(reminderRepeat ?: RepeatType.ONCE.name) }
        .getOrDefault(RepeatType.ONCE)
    val days = reminderWeekdays.orEmpty()
        .split(',')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 1..7 }
        .toSet()
    return Reminder(
        timeMinutes = reminderTimeMinutes ?: Reminder().timeMinutes,
        repeat = repeat,
        weekdays = days,
        dateEpochDay = reminderDateEpochDay ?: 0L,
        advanceMinutes = reminderAdvanceMinutes ?: 0,
        advanceAlsoOnTime = reminderAdvanceAlsoOnTime ?: false,
        delivery = runCatching { DeliveryType.valueOf(reminderDelivery ?: "") }
            .getOrDefault(DeliveryType.BOTH),
        enabled = reminderEnabled ?: true,
        nextTriggerAt = reminderNextTriggerAt ?: 0L
    ).sanitized()
}

/** 领域对象 → 行；reminder = null 时提醒列全部写 null。 */
fun TodoItem.toEntity(listId: Int): TodoEntity = TodoEntity(
    listId = listId,
    id = id,
    title = title,
    done = done,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned,
    movedAt = movedAt,
    order = order,
    column = column.coerceIn(0, 1),
    reminderTimeMinutes = reminder?.timeMinutes,
    reminderRepeat = reminder?.repeat?.name,
    reminderWeekdays = reminder?.weekdays?.sorted()?.joinToString(","),
    reminderDateEpochDay = reminder?.dateEpochDay,
    reminderAdvanceMinutes = reminder?.advanceMinutes,
    reminderAdvanceAlsoOnTime = reminder?.advanceAlsoOnTime,
    reminderDelivery = reminder?.delivery?.name,
    reminderEnabled = reminder?.enabled,
    reminderNextTriggerAt = reminder?.nextTriggerAt
)

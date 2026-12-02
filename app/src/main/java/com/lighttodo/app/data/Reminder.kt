package com.lighttodo.app.data

import org.json.JSONArray
import org.json.JSONObject

/** 重复方式。 */
enum class RepeatType {
    /** 一次性：只关心「今天/明天」的那个时刻。 */
    ONCE,

    /** 每周固定几天（weekdays 为空表示每天）。 */
    WEEKLY,

    /** 指定某一天。 */
    DATE
}

/**
 * 提醒的送达方式。
 *
 * 背景（CPH2747 / ColorOS 16 实测）：把通知提升成「实时活动」（流体云 / 灵动胶囊）之后，
 * 系统只在状态栏画胶囊，不再往通知栏落条目——只发一条上岛通知就等于「只有流体云、
 * 通知栏什么都没有」。要让两者同时出现必须发两条：一条普通通知进通知栏，
 * 一条 ongoing 通知上岛（后者静默，避免同一次提醒响两遍）。
 */
enum class DeliveryType {
    /** 只发通知栏通知（普通通知，有声音/振动）。 */
    NOTIFICATION,

    /** 只上岛（实时活动 / 流体云），通知栏不留条目。 */
    ISLAND,

    /** 两者都有：通知栏一条发声 + 实时活动一条静默；系统不支持实时活动时自动退化为普通通知。 */
    BOTH
}

/**
 * 一条待办上的提醒设置（纯数据，不依赖 Android，可单测）。
 *
 * timeMinutes：一天内的分钟数 0..1439（480 = 08:00）。
 * weekdays：1=周一 .. 7=周日，与 java.time.DayOfWeek.value 一致。
 * dateEpochDay：repeat=DATE 时用 LocalDate.toEpochDay()。
 * advanceMinutes：提前量，0 表示不提前。
 * advanceAlsoOnTime：true = 提前响且准点也响；false = 只提前响一次。
 * delivery：送达方式（系统通知 / 流体云实时活动 / 两者都有）。
 * nextTriggerAt：下一次「提醒时刻」（不含提前量）的毫秒时间戳，0 = 未计算。
 *
 * JSON 键名固定：timeMinutes / repeat / weekdays / dateEpochDay /
 * advanceMinutes / advanceAlsoOnTime / delivery / enabled / nextTriggerAt。
 */
data class Reminder(
    val timeMinutes: Int = 480,
    val repeat: RepeatType = RepeatType.ONCE,
    val weekdays: Set<Int> = emptySet(),
    val dateEpochDay: Long = 0L,
    val advanceMinutes: Int = 0,
    val advanceAlsoOnTime: Boolean = false,
    val delivery: DeliveryType = DeliveryType.BOTH,
    val enabled: Boolean = true,
    val nextTriggerAt: Long = 0L
) {

    /** 序列化成固定键名的 JSON，供 TodoRepository 手写持久化使用。 */
    fun encode(): JSONObject = JSONObject()
        .put(KEY_TIME_MINUTES, timeMinutes)
        .put(KEY_REPEAT, repeat.name)
        .put(KEY_WEEKDAYS, JSONArray(weekdays.sorted()))
        .put(KEY_DATE_EPOCH_DAY, dateEpochDay)
        .put(KEY_ADVANCE_MINUTES, advanceMinutes)
        .put(KEY_ADVANCE_ALSO_ON_TIME, advanceAlsoOnTime)
        .put(KEY_DELIVERY, delivery.name)
        .put(KEY_ENABLED, enabled)
        .put(KEY_NEXT_TRIGGER_AT, nextTriggerAt)

    /** 收敛越界/脏数据，解码与外部构造之后都能安全使用。 */
    fun sanitized(): Reminder = copy(
        timeMinutes = timeMinutes.coerceIn(0, MINUTES_PER_DAY - 1),
        weekdays = weekdays.filter { it in 1..7 }.toSet(),
        dateEpochDay = dateEpochDay.coerceAtLeast(0L),
        advanceMinutes = advanceMinutes.coerceIn(0, MAX_ADVANCE_MINUTES),
        // 提前量为 0 时「准点也响」没有意义：收敛掉，避免同一语义出现两种不相等的状态
        advanceAlsoOnTime = advanceAlsoOnTime && advanceMinutes > 0,
        nextTriggerAt = nextTriggerAt.coerceAtLeast(0L)
    )

    companion object {
        const val KEY_TIME_MINUTES = "timeMinutes"
        const val KEY_REPEAT = "repeat"
        const val KEY_WEEKDAYS = "weekdays"
        const val KEY_DATE_EPOCH_DAY = "dateEpochDay"
        const val KEY_ADVANCE_MINUTES = "advanceMinutes"
        const val KEY_ADVANCE_ALSO_ON_TIME = "advanceAlsoOnTime"
        const val KEY_DELIVERY = "delivery"
        const val KEY_ENABLED = "enabled"
        const val KEY_NEXT_TRIGGER_AT = "nextTriggerAt"

        private const val MINUTES_PER_DAY = 24 * 60
        private const val MAX_ADVANCE_MINUTES = 7 * 24 * 60

        /**
         * 解析提醒，绝不抛异常：
         * null、完全没有可识别字段（脏数据）→ null；
         * 缺字段 / 越界值 → 用默认值补齐后再收敛到合法区间。
         */
        fun decode(o: JSONObject?): Reminder? {
            if (o == null) {
                return null
            }
            if (!o.has(KEY_TIME_MINUTES) && !o.has(KEY_REPEAT)) {
                return null
            }
            return runCatching {
                val repeat = runCatching {
                    RepeatType.valueOf(o.optString(KEY_REPEAT, RepeatType.ONCE.name))
                }.getOrDefault(RepeatType.ONCE)

                val weekdays = HashSet<Int>()
                val array = o.optJSONArray(KEY_WEEKDAYS)
                if (array != null) {
                    for (index in 0 until array.length()) {
                        val day = array.optInt(index)
                        if (day in 1..7) {
                            weekdays.add(day)
                        }
                    }
                }

                // 旧版本写入的 JSON 没有 delivery 键：缺省当成「两者都有」（与新建默认一致）
                val delivery = runCatching {
                    DeliveryType.valueOf(o.optString(KEY_DELIVERY, DeliveryType.BOTH.name))
                }.getOrDefault(DeliveryType.BOTH)

                Reminder(
                    timeMinutes = o.optInt(KEY_TIME_MINUTES, 480),
                    repeat = repeat,
                    weekdays = weekdays,
                    dateEpochDay = o.optLong(KEY_DATE_EPOCH_DAY, 0L),
                    advanceMinutes = o.optInt(KEY_ADVANCE_MINUTES, 0),
                    advanceAlsoOnTime = o.optBoolean(KEY_ADVANCE_ALSO_ON_TIME, false),
                    delivery = delivery,
                    enabled = o.optBoolean(KEY_ENABLED, true),
                    nextTriggerAt = o.optLong(KEY_NEXT_TRIGGER_AT, 0L)
                ).sanitized()
            }.getOrNull()
        }
    }
}

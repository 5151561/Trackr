package com.trackr.core.domain.tracking

import com.trackr.core.model.ScheduledReminder
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * 计算定时提醒在本次触发时对应的「自动结束追踪」墙钟时间戳（issue #82）。
 *
 * - 当天时段（例如 07:30 -> 08:30）：若当前时刻早于今天的 08:30，返回今天的 08:30；已过则返回 null。
 * - 跨午夜时段（例如 23:30 -> 00:30）：若当前早于今天的 00:30（午夜后），返回今天的 00:30；
 *   若当前已进入或接近开始时间（允许 5 分钟提前容差），返回明天的 00:30；其余时段返回 null。
 */
object ScheduledReminderEndTime {

    /** 允许闹钟早于设定开始时间一点点的容差（分钟） */
    private const val EARLY_TRIGGER_TOLERANCE_MINUTES = 5

    fun calculateEndAtMillis(
        reminder: ScheduledReminder,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): Long? {
        val endHour = reminder.endHour ?: return null
        val endMinute = reminder.endMinute ?: return null
        return calculateEndAtMillis(
            startHour = reminder.hour,
            startMinute = reminder.minute,
            endHour = endHour,
            endMinute = endMinute,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }

    fun calculateEndAtMillis(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): Long? {
        val startTotal = startHour * 60 + startMinute
        val endTotal = endHour * 60 + endMinute
        if (startTotal == endTotal) return null

        val nowLocal = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(timeZone)
        val today = nowLocal.date
        val endTime = LocalTime(endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59))
        val endTodayMillis = LocalDateTime(today, endTime).toInstant(timeZone).toEpochMilliseconds()

        return if (endTotal > startTotal) {
            // 同一天时段
            if (nowMillis < endTodayMillis) endTodayMillis else null
        } else {
            // 跨午夜时段（如 23:30 -> 00:30）
            val nowTotal = nowLocal.hour * 60 + nowLocal.minute
            when {
                nowMillis < endTodayMillis -> endTodayMillis
                nowTotal >= (startTotal - EARLY_TRIGGER_TOLERANCE_MINUTES).coerceAtLeast(0) ->
                    LocalDateTime(today.plus(1, DateTimeUnit.DAY), endTime).toInstant(timeZone).toEpochMilliseconds()
                else -> null
            }
        }
    }
}

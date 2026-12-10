package com.trackr.core.model

import kotlinx.serialization.Serializable

/**
 * 用户设定的定时提醒配置
 */
@Serializable
data class ScheduledReminder(
    val id: String,                                        // 唯一标识 (UUID)
    val enabled: Boolean = true,                           // 是否启用
    val hour: Int,                                         // 小时 (0..23)
    val minute: Int,                                       // 分钟 (0..59)
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5),       // 1=周一 .. 7=周日；若为空集合表示仅触发一次
    val cityId: String,
    val cityName: String,
    val lineId: String,
    val lineName: String,
    val direction: Int,
    val endStopName: String,
    val targetStopId: String,
    val targetStopName: String,
    val targetOrder: Int,
    val totalStops: Int = targetOrder,
    val dataSourceType: DataSourceType = DataSourceType.CUSTOM,
    val mygolbsCityCode: String? = null,
    val autoStartLiveTracking: Boolean = false,            // 到点是否直接开始追踪（前台服务）
    val routeGroupId: String? = null,                      // 非空 = 路线 / 一起等收藏定时提醒（对应 TransitGroup.id）
    val endHour: Int? = null,                              // 自动结束小时 (0..23)，null = 不设结束时间（沿用 3 小时兜底）
    val endMinute: Int? = null                             // 自动结束分钟 (0..59)
) {
    val isOneTime: Boolean
        get() = daysOfWeek.isEmpty()

    val isRouteReminder: Boolean
        get() = !routeGroupId.isNullOrBlank()

    /** 是否设置了有效的自动结束时间（与开始时间相同视为未设置） */
    val hasEndTime: Boolean
        get() = endHour != null && endMinute != null && (endHour != hour || endMinute != minute)

    fun formatTime(): String {
        return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }

    fun formatEndTime(): String? {
        val h = endHour ?: return null
        val m = endMinute ?: return null
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }

    fun formatTimeRange(): String {
        val end = if (hasEndTime) formatEndTime() else null
        return if (end != null) "${formatTime()} - $end" else formatTime()
    }

    fun formatRepeatSummary(): String {
        return when {
            isOneTime -> "仅一次"
            daysOfWeek == setOf(1, 2, 3, 4, 5) -> "工作日 (周一至周五)"
            daysOfWeek == setOf(1, 2, 3, 4, 5, 6, 7) -> "每天"
            daysOfWeek == setOf(6, 7) -> "周末"
            else -> {
                val dayNames = mapOf(
                    1 to "一", 2 to "二", 3 to "三",
                    4 to "四", 5 to "五", 6 to "六", 7 to "日"
                )
                "周" + daysOfWeek.sorted().mapNotNull { dayNames[it] }.joinToString("、")
            }
        }
    }
}

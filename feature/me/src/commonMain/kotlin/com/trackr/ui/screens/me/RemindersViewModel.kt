package com.trackr.ui.screens.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.domain.platform.ReminderAlarms
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TransitGroup
import com.trackr.data.repository.IScheduledReminderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch

/** 从收藏里快速新建定时提醒的可选对象（单线路或路线/一起等） */
sealed interface QuickReminderTarget {
    val key: String
    val title: String
    val subtitle: String
    val dialogSubtitle: String
    val isRoute: Boolean

    data class LineStop(val stop: FavoriteStationLine) : QuickReminderTarget {
        override val key: String get() = FavoriteItem.stopKey(stop.id)
        override val title: String get() = stop.lineName
        override val subtitle: String
            get() = buildString {
                if (stop.endStop.isNotBlank()) append("开往 ${stop.endStop}")
                if (stop.targetStopName.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append("${stop.targetStopName} 上车")
                }
            }
        override val dialogSubtitle: String
            get() = "${stop.lineName}（开往 ${stop.endStop}）· ${stop.targetStopName} 上车"
        override val isRoute: Boolean get() = false
    }

    data class RouteGroup(
        val group: TransitGroup,
        val isWatchTogether: Boolean
    ) : QuickReminderTarget {
        override val key: String get() = FavoriteItem.routeKey(group.id)
        override val title: String get() = group.name
        override val subtitle: String
            get() {
                val firstLeg = group.legs.firstOrNull()
                return if (isWatchTogether) {
                    val lines = firstLeg?.candidateLines.orEmpty().joinToString("、") { it.lineName }
                    listOf(firstLeg?.fromStopName.orEmpty(), if (lines.isNotBlank()) "一起等 $lines" else "")
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                } else {
                    val board = firstLeg?.fromStopName?.takeIf { it.isNotBlank() }?.let { "$it 出发" }.orEmpty()
                    val dest = group.destinationStopName.takeIf { it.isNotBlank() }?.let { "去往 $it" }.orEmpty()
                    listOf(board, dest).filter { it.isNotBlank() }.joinToString(" · ")
                }
            }
        override val dialogSubtitle: String
            get() = if (subtitle.isNotBlank()) "$title · $subtitle" else title
        override val isRoute: Boolean get() = true
    }
}

/** 最近一次即将触发的提醒摘要（用于顶部 Hero 卡片） */
data class NextTriggerInfo(
    val reminder: ScheduledReminder,
    /** 距离触发还有多少分钟（>= 1） */
    val minutesUntil: Int,
    /** 触发日距今天数：0 = 今天，1 = 明天，2..7 = 几天后 */
    val dayOffset: Int,
    /** 触发日的 ISO 星期几（1 = 周一 .. 7 = 周日） */
    val triggerDayOfWeek: Int
)

/** 「定时」一级页签状态 */
data class RemindersUiState(
    val reminders: List<ScheduledReminder> = emptyList(),
    val enabledCount: Int = 0,
    val nextTrigger: NextTriggerInfo? = null,
    val quickTargets: List<QuickReminderTarget> = emptyList(),
    val supportsAutoStart: Boolean = true,
    /** 有开着的「到点自动追踪」但系统没给精确闹钟权限 */
    val showExactAlarmBanner: Boolean = false,
    val userMessages: List<UserMessage> = emptyList()
)

sealed interface RemindersEvent {
    data class ToggleReminder(val id: String, val enabled: Boolean) : RemindersEvent
    data class CreateFromTarget(
        val target: QuickReminderTarget,
        val hour: Int,
        val minute: Int,
        val daysOfWeek: Set<Int>,
        val autoStartTracking: Boolean,
        val endHour: Int?,
        val endMinute: Int?
    ) : RemindersEvent
    data object OpenExactAlarmSettings : RemindersEvent
    data class MessageShown(val id: Long) : RemindersEvent

    /** 导航（由 Route 处理） */
    data class OpenReminder(val id: String) : RemindersEvent
}

class RemindersViewModel(
    private val reminderRepository: IScheduledReminderRepository,
    private val favoritesRepository: FavoritesRepository,
    private val settings: SettingsRepository,
    private val alarms: ReminderAlarms,
    private val notices: MeNotices,
    private val nowProvider: () -> LocalDateTime = {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    }
) : ViewModel() {

    private val exactAlarmAllowed = MutableStateFlow(alarms.canScheduleExact())
    private val clockTick = MutableStateFlow(0L)

    val uiState: StateFlow<RemindersUiState> = combine(
        reminderRepository.reminders,
        favoritesRepository.favoriteItems,
        exactAlarmAllowed,
        notices.messages,
        clockTick
    ) { reminders, favItems, exactAllowed, messages, _ ->
        buildState(reminders, favItems, exactAllowed, messages)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = buildState(
            reminderRepository.reminders.value,
            favoritesRepository.favoriteItems.value,
            exactAlarmAllowed.value,
            notices.messages.value
        )
    )

    /** 由页面 RESUMED 生命周期持有。每次按墙钟重新对齐，前后台切换后不补跑错过的分钟。 */
    internal suspend fun runVisibleClock() {
        onScreenResumed()
        while (true) {
            val now = nowProvider()
            delay(((60L - now.second) * 1_000L - now.nanosecond / 1_000_000).coerceAtLeast(1L))
            clockTick.value += 1
        }
    }

    fun onScreenResumed() {
        exactAlarmAllowed.value = alarms.canScheduleExact()
        clockTick.value += 1
    }

    fun onEvent(event: RemindersEvent) {
        when (event) {
            is RemindersEvent.ToggleReminder -> viewModelScope.launch {
                try {
                    reminderRepository.toggleReminder(event.id, event.enabled)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    notices.post(error.message ?: "提醒更新失败，请重试")
                }
            }
            is RemindersEvent.CreateFromTarget -> createReminder(event)
            RemindersEvent.OpenExactAlarmSettings -> {
                if (!alarms.openExactAlarmSettings()) {
                    notices.post("打不开系统设置。请到系统设置里给追客开「闹钟和提醒」")
                }
            }
            is RemindersEvent.MessageShown -> notices.consume(event.id)
            is RemindersEvent.OpenReminder -> Unit
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun createReminder(event: RemindersEvent.CreateFromTarget) {
        reminderRepository.unavailableReason?.let { notices.post(it); return }
        val autoStart = event.autoStartTracking && alarms.supportsAutoStart
        val endHour = if (autoStart) event.endHour else null
        val endMinute = if (autoStart) event.endMinute else null

        val reminder = when (val target = event.target) {
            is QuickReminderTarget.LineStop -> {
                val stop = target.stop
                ScheduledReminder(
                    id = Uuid.random().toString(),
                    hour = event.hour.coerceIn(0, 23),
                    minute = event.minute.coerceIn(0, 59),
                    daysOfWeek = event.daysOfWeek,
                    cityId = stop.cityId,
                    cityName = stop.cityName,
                    lineId = stop.lineId,
                    lineName = stop.lineName,
                    direction = stop.direction,
                    endStopName = stop.endStop,
                    targetStopId = stop.targetStopId,
                    targetStopName = stop.targetStopName,
                    targetOrder = stop.targetOrder,
                    totalStops = stop.totalStops,
                    dataSourceType = stop.source,
                    mygolbsCityCode = stop.mygolbsCityCode.ifBlank { null },
                    autoStartLiveTracking = autoStart,
                    endHour = endHour,
                    endMinute = endMinute
                )
            }
            is QuickReminderTarget.RouteGroup -> {
                val group = target.group
                val firstLeg = group.legs.firstOrNull() ?: return
                val primary = firstLeg.primaryLine
                val city = settings.selectedCity.value
                val summaryEnd = if (target.isWatchTogether) {
                    firstLeg.candidateLines.joinToString("、") { it.lineName }
                } else {
                    group.destinationStopName.ifBlank { primary?.endStopName.orEmpty() }
                }
                ScheduledReminder(
                    id = Uuid.random().toString(),
                    hour = event.hour.coerceIn(0, 23),
                    minute = event.minute.coerceIn(0, 59),
                    daysOfWeek = event.daysOfWeek,
                    cityId = primary?.cityId?.ifBlank { city.cityId } ?: city.cityId,
                    cityName = primary?.cityName?.ifBlank { city.cityName } ?: city.cityName,
                    lineId = primary?.lineId.orEmpty(),
                    lineName = group.name.ifBlank { primary?.lineName.orEmpty() },
                    direction = primary?.direction ?: 0,
                    endStopName = summaryEnd,
                    targetStopId = firstLeg.fromStopId,
                    targetStopName = firstLeg.fromStopName,
                    targetOrder = primary?.fromStopOrder ?: 0,
                    totalStops = primary?.toStopOrder?.takeIf { it > 0 } ?: (primary?.fromStopOrder ?: 0),
                    dataSourceType = primary?.source ?: DataSourceType.CUSTOM,
                    mygolbsCityCode = primary?.mygolbsCityCode ?: city.mygolbsCityCode,
                    autoStartLiveTracking = autoStart,
                    routeGroupId = group.id,
                    endHour = endHour,
                    endMinute = endMinute
                )
            }
        }

        viewModelScope.launch {
            try {
                reminderRepository.saveReminder(reminder)
                notices.post("已设好定时提醒：${reminderSummary(reminder)}")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                notices.post(error.message ?: "提醒保存失败，请重试")
            }
        }
    }

    private fun buildState(
        reminders: List<ScheduledReminder>,
        favoriteItems: List<FavoriteItem>,
        exactAllowed: Boolean,
        messages: List<UserMessage>
    ): RemindersUiState {
        // 启用的排在前面，按触发时间升序
        val sorted = reminders.sortedWith(
            compareByDescending<ScheduledReminder> { it.enabled }
                .thenBy { it.hour * 60 + it.minute }
                .thenBy { it.lineName }
        )
        val enabledCount = sorted.count { it.enabled }
        val nextTrigger = findNextTrigger(sorted, nowProvider())
        val needsExact = alarms.supportsAutoStart &&
            !exactAllowed &&
            sorted.any { it.enabled && it.autoStartLiveTracking }

        val quickTargets = favoriteItems.mapNotNull { item ->
            when (item) {
                is FavoriteItem.Stop -> QuickReminderTarget.LineStop(item.stop)
                is FavoriteItem.Route -> {
                    if (item.route.isTemporary || item.route.legs.isEmpty()) null
                    else QuickReminderTarget.RouteGroup(
                        group = item.route,
                        isWatchTogether = WatchTogetherRoute.isWatchRoute(item.route)
                    )
                }
                is FavoriteItem.Station -> null
            }
        }

        return RemindersUiState(
            reminders = sorted,
            enabledCount = enabledCount,
            nextTrigger = nextTrigger,
            quickTargets = quickTargets,
            supportsAutoStart = alarms.supportsAutoStart,
            showExactAlarmBanner = needsExact,
            userMessages = messages
        )
    }
}

/** 计算当前时刻之后最近一次即将触发的提醒；没有启用中的提醒时返回 null */
internal fun findNextTrigger(
    reminders: List<ScheduledReminder>,
    now: LocalDateTime
): NextTriggerInfo? {
    val enabled = reminders.filter { it.enabled }
    if (enabled.isEmpty()) return null

    val nowMinutesOfDay = now.hour * 60 + now.minute
    val todayDow = now.dayOfWeek.isoDayNumber // 1=Mon .. 7=Sun

    var best: NextTriggerInfo? = null
    for (reminder in enabled) {
        val targetMinutes = reminder.hour * 60 + reminder.minute
        val candidate = if (reminder.isOneTime) {
            val dayOffset = if (targetMinutes > nowMinutesOfDay) 0 else 1
            val diff = dayOffset * 1440 + targetMinutes - nowMinutesOfDay
            val triggerDow = ((todayDow - 1 + dayOffset) % 7) + 1
            NextTriggerInfo(reminder, diff.coerceAtLeast(1), dayOffset, triggerDow)
        } else {
            var found: NextTriggerInfo? = null
            for (dayOffset in 0..7) {
                val dow = ((todayDow - 1 + dayOffset) % 7) + 1
                if (dow !in reminder.daysOfWeek) continue
                val diff = dayOffset * 1440 + targetMinutes - nowMinutesOfDay
                if (diff > 0) {
                    found = NextTriggerInfo(reminder, diff, dayOffset, dow)
                    break
                }
            }
            found
        }
        if (candidate != null && (best == null || candidate.minutesUntil < best.minutesUntil)) {
            best = candidate
        }
    }
    return best
}

package com.trackr.ui.screens.linedetail

import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.LineTimetable
import com.trackr.core.model.LiveBus
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TrackingSession
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.displayLineName
import com.trackr.core.model.resolveLineCity
import com.trackr.core.model.sanitizePlateOrFleetNo
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal fun buildFollowUpOptions(routes: List<TransitGroup>): List<FollowUpRouteOption> =
    routes
        .filter { !it.isTemporary && it.legs.isNotEmpty() }
        .sortedByDescending { WatchTogetherRoute.isWatchRoute(it) }
        .map(::toFollowUpOption)

private fun toFollowUpOption(group: TransitGroup): FollowUpRouteOption {
    val isWatch = WatchTogetherRoute.isWatchRoute(group)
    val firstLeg = group.legs.firstOrNull()
    val subtitle = if (isWatch) {
        val lines = firstLeg?.candidateLines.orEmpty().joinToString("、") { it.lineName }
        listOf(firstLeg?.fromStopName.orEmpty(), "一起等 $lines").filter { it.isNotBlank() }.joinToString(" · ")
    } else {
        val lines = group.legs.mapNotNull { it.primaryLine?.lineName?.takeIf(String::isNotBlank) }.joinToString(" › ")
        listOf("${group.legs.size} 程", lines).filter { it.isNotBlank() }.joinToString(" · ")
    }
    return FollowUpRouteOption(
        id = group.id,
        name = group.name,
        subtitle = subtitle,
        isWatchTogether = isWatch
    )
}

/**
 * 这份会话里这条线此刻的状态：单线路、路线、一起等里含这条线都算。
 * 一起等排第一的不是这条线时，用 [TrackingSession.watchedLines] 里这条线自己的数据拼一份。
 */
internal fun TrackingSession.stateForLine(lineId: String): TrackingSessionState? {
    if (interrupted || !state.isActive) return null
    if (state.lineId == lineId) return state
    val watched = watchedLines.firstOrNull { it.line.lineId == lineId } ?: return null
    return state.copy(
        lineId = lineId,
        lineName = watched.line.lineName,
        endStopName = watched.line.endStopName,
        targetOrder = watched.line.stopOrder,
        totalStops = watched.line.stopOrder,
        startTrackingOrder = (watched.line.stopOrder - 1).coerceAtLeast(1),
        boardStopOrder = watched.line.stopOrder,
        currentBusId = watched.busId,
        currentBusOrder = watched.busOrder,
        currentBusProgress = watched.busProgress,
        stopsRemaining = watched.stopsRemaining,
        etaSeconds = watched.etaSeconds,
        isBusArrivedAtStop = watched.isArrived
    )
}

internal fun activeFollowUpIdOf(session: TrackingSession?): String? =
    (session?.target as? TrackingTarget.SingleLine)
        ?.nextTarget
        ?.let { next ->
            when (next) {
                is TrackingTarget.WatchTogether -> next.routeGroupId.takeIf { it.isNotBlank() }
                is TrackingTarget.Route -> next.group.id.takeIf { it.isNotBlank() }
                is TrackingTarget.SingleLine -> null
            }
        }

internal fun buildSingleLineTarget(
    city: TransitCity,
    line: BusLineDirection,
    targetStop: BusStop,
    totalStops: Int,
    alertThresholdStops: Int,
    pinnedBus: LiveBus? = null,
    nextTarget: TrackingTarget? = null,
    nextTargetName: String = ""
): TrackingTarget.SingleLine = TrackingTarget.SingleLine(
    cityId = city.cityId,
    cityName = city.cityName,
    lineId = line.lineId,
    lineName = line.displayLineName,
    lineNo = line.lineNo,
    endStopName = line.endStop,
    targetStopId = targetStop.stopId,
    targetStopName = targetStop.name,
    targetOrder = targetStop.order,
    totalStops = totalStops,
    alertThresholdStops = alertThresholdStops,
    source = line.source,
    mygolbsCityCode = city.mygolbsCityCode.orEmpty(),
    direction = line.direction,
    pinnedBusId = pinnedBus?.busId.orEmpty(),
    pinnedPlate = pinnedBus?.let { sanitizePlateOrFleetNo(it.plateOrFleetNo) }.orEmpty(),
    nextTarget = nextTarget,
    nextTargetName = nextTargetName
)

/** 入口指定的那一站：个别数据源站序会重复，能用站 id 区分时优先用站 id */
internal fun entryStopIn(stops: List<BusStop>, order: Int, initialStationId: String?): BusStop? {
    val sameOrder = stops.filter { it.order == order }
    return sameOrder.firstOrNull { it.stopId == initialStationId } ?: sameOrder.firstOrNull()
}

/**
 * 在新站表里找回 [picked] 这一站。站序可能重复（部分数据源的站 id 就是站序），也可能因站表调整整体移动，
 * 所以先比站序 + 站名，再按 id / 唯一的站名找；都找不到才认站序（比如站改了名）。
 */
internal fun sameStopIn(stops: List<BusStop>, picked: BusStop): BusStop? {
    val sameOrder = stops.filter { it.order == picked.order }
    return sameOrder.firstOrNull { it.stopId == picked.stopId && it.name == picked.name }
        ?: sameOrder.firstOrNull { it.name == picked.name }
        ?: stops.firstOrNull { it.stopId == picked.stopId && it.name == picked.name }
        ?: stops.singleOrNull { it.name == picked.name }
        ?: sameOrder.firstOrNull()
}

/**
 * 计算默认选中的候车站：
 * 取「首辆车前面一站」（若车辆已在第 N 站，则看第 N+1 站）；无在途车退回首站。
 * 首车已到终点站时后面没有站，退回起点站走「等下一班」，不能退回首车所在站，
 * 否则每次打开线路页都会选中终点站、走向条滚到最右（issue #9）。
 */
internal fun calculateDefaultStop(detail: BusLineDetail): BusStop? {
    val stops = detail.stops
    if (stops.isEmpty()) return null
    val buses = detail.buses
    if (buses.isEmpty()) return stops.first()

    val leadOrder = buses.maxOfOrNull { it.order } ?: return stops.first()
    if (leadOrder >= stops.maxOf { it.order }) return stops.first()
    return stops.find { it.order == leadOrder + 1 }
        ?: stops.find { it.order == leadOrder }
        ?: stops.first()
}

internal fun nextDepartureFromTimetable(timetable: LineTimetable?, now: String): String? =
    timetable?.let { tb ->
        tb.todayDepartures.firstOrNull { it >= now }
            ?: tb.yesterdayDepartures.firstOrNull { it >= now }
            ?: tb.nextDeparture?.takeIf { it >= now }
    }

internal fun resolveFavoriteId(
    city: TransitCity,
    selectedCity: TransitCity,
    line: BusLineDirection,
    stop: BusStop,
    saved: List<FavoriteStationLine>
): String {
    val id = "${city.cityId}_${line.lineId}_${stop.order}"
    // 补齐城市 ID 后，旧收藏仍按原主键取消和改分组，避免重复收藏。
    if (city.cityId.isBlank()) return id
    if (saved.any { it.id == id }) return id
    return saved.firstOrNull { fav ->
        fav.cityId.isBlank() && fav.source == line.source && fav.lineId == line.lineId &&
            fav.targetOrder == stop.order &&
            resolveLineCity(selectedCity, fav.cityId, fav.cityName, fav.mygolbsCityCode).cityId == city.cityId
    }?.id ?: id
}

internal fun buildFavoriteStationLine(
    id: String,
    city: TransitCity,
    line: BusLineDirection,
    stop: BusStop,
    totalStops: Int
): FavoriteStationLine = FavoriteStationLine(
    id = id,
    cityId = city.cityId,
    cityName = city.cityName,
    lineId = line.lineId,
    // 数据源偶尔只给线路号不给名字：收藏里存兜底后的名字，首页徽标才不会空白（issue #20）
    lineName = line.displayLineName,
    lineNo = line.lineNo,
    direction = line.direction,
    startStop = line.startStop,
    endStop = line.endStop,
    targetStopId = stop.stopId,
    targetStopName = stop.name,
    targetOrder = stop.order,
    totalStops = totalStops,
    wgsLat = stop.wgsLat,
    wgsLng = stop.wgsLng,
    source = line.source,
    mygolbsCityCode = city.mygolbsCityCode.orEmpty()
)

@OptIn(ExperimentalUuidApi::class)
internal fun buildScheduledReminder(
    city: TransitCity,
    line: BusLineDirection,
    stop: BusStop,
    totalStops: Int,
    hour: Int,
    minute: Int,
    daysOfWeek: Set<Int>,
    autoStartTracking: Boolean,
    endHour: Int?,
    endMinute: Int?
): ScheduledReminder = ScheduledReminder(
    id = Uuid.random().toString(),
    hour = hour,
    minute = minute,
    daysOfWeek = daysOfWeek,
    cityId = city.cityId,
    cityName = city.cityName,
    lineId = line.lineId,
    lineName = line.name,
    direction = line.direction,
    endStopName = line.endStop,
    targetStopId = stop.stopId,
    targetStopName = stop.name,
    targetOrder = stop.order,
    totalStops = totalStops,
    dataSourceType = line.source,
    mygolbsCityCode = city.mygolbsCityCode,
    autoStartLiveTracking = autoStartTracking,
    endHour = if (autoStartTracking) endHour else null,
    endMinute = if (autoStartTracking) endMinute else null
)

/** 上海时间的「HH:mm」 */
internal fun shanghaiNowHHmm(): String {
    val t = Clock.System.now().toLocalDateTime(TimeZone.of("Asia/Shanghai")).time
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

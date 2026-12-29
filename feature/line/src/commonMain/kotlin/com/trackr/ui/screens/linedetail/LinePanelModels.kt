package com.trackr.ui.screens.linedetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.domain.arrival.ArrivalDisplay
import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.core.model.sanitizePlateOrFleetNo
import com.trackr.feature.line.resources.Res as LineRes
import com.trackr.feature.line.resources.line_arrived
import com.trackr.feature.line.resources.line_dashboard_all_buses
import com.trackr.feature.line.resources.line_dashboard_eta_min
import com.trackr.feature.line.resources.line_dashboard_eta_now
import com.trackr.feature.line.resources.line_dashboard_live_arrival
import com.trackr.feature.line.resources.line_dashboard_next_chip
import com.trackr.feature.line.resources.line_dashboard_next_chip_first
import com.trackr.feature.line.resources.line_dashboard_status_arrival_info
import com.trackr.feature.line.resources.line_dashboard_status_bus_info
import com.trackr.feature.line.resources.line_dashboard_status_off_hours
import com.trackr.feature.line.resources.line_dashboard_status_updating
import com.trackr.feature.line.resources.line_dashboard_stop_away_one
import com.trackr.feature.line.resources.line_dashboard_stops_away
import com.trackr.feature.line.resources.line_dashboard_stops_count
import com.trackr.feature.line.resources.line_dashboard_timeline_horizontal
import com.trackr.feature.line.resources.line_dashboard_timeline_vertical
import com.trackr.feature.line.resources.line_dashboard_timetable_arrow
import com.trackr.feature.line.resources.line_dashboard_update_failed
import com.trackr.feature.line.resources.line_detail_fare
import com.trackr.feature.line.resources.line_detail_hours
import com.trackr.feature.line.resources.line_detail_stop_count
import com.trackr.feature.line.resources.line_detail_timetable
import com.trackr.feature.line.resources.line_distance_to_station
import com.trackr.feature.line.resources.line_distance_to_wait_station
import com.trackr.feature.line.resources.line_follow_approaching
import com.trackr.feature.line.resources.line_follow_at_stop
import com.trackr.feature.line.resources.line_follow_bus_approaching
import com.trackr.feature.line.resources.line_follow_bus_stopped
import com.trackr.feature.line.resources.line_follow_distance_label
import com.trackr.feature.line.resources.line_follow_eta
import com.trackr.feature.line.resources.line_follow_eta_terminus_label
import com.trackr.feature.line.resources.line_follow_flow_header
import com.trackr.feature.line.resources.line_follow_gone
import com.trackr.feature.line.resources.line_follow_heading
import com.trackr.feature.line.resources.line_follow_next
import com.trackr.feature.line.resources.line_follow_next_label
import com.trackr.feature.line.resources.line_follow_next_none
import com.trackr.feature.line.resources.line_follow_passed
import com.trackr.feature.line.resources.line_follow_speed
import com.trackr.feature.line.resources.line_follow_stops
import com.trackr.feature.line.resources.line_follow_stops_flow
import com.trackr.feature.line.resources.line_follow_title
import com.trackr.feature.line.resources.line_follow_to_terminus
import com.trackr.feature.line.resources.line_follow_track_bus
import com.trackr.feature.line.resources.line_follow_track_bus_hint
import com.trackr.feature.line.resources.line_follow_track_passed
import com.trackr.feature.line.resources.line_follow_tracking_bus
import com.trackr.feature.line.resources.line_follow_tracking_bus_hint
import com.trackr.feature.line.resources.line_follow_unknown_plate
import com.trackr.feature.line.resources.line_list_approaching
import com.trackr.feature.line.resources.line_list_arrive_at
import com.trackr.feature.line.resources.line_list_back
import com.trackr.feature.line.resources.line_list_count
import com.trackr.feature.line.resources.line_list_current_stop
import com.trackr.feature.line.resources.line_list_empty
import com.trackr.feature.line.resources.line_list_entering
import com.trackr.feature.line.resources.line_list_follow
import com.trackr.feature.line.resources.line_list_kind_at_stop
import com.trackr.feature.line.resources.line_list_kind_moving
import com.trackr.feature.line.resources.line_list_kind_passed
import com.trackr.feature.line.resources.line_list_passed
import com.trackr.feature.line.resources.line_list_passed_header
import com.trackr.feature.line.resources.line_list_passed_stop
import com.trackr.feature.line.resources.line_list_title
import com.trackr.feature.line.resources.line_no_prediction
import com.trackr.feature.line.resources.line_rail_back_short
import com.trackr.feature.line.resources.line_station_buses_on_line
import com.trackr.feature.line.resources.line_station_no_buses
import com.trackr.feature.line.resources.line_station_pick_stop
import com.trackr.ui.screens.linedetail.components.FollowTrackAction
import com.trackr.ui.screens.linedetail.components.busFacts
import com.trackr.ui.screens.linedetail.components.followingBusText
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource

/** 车辆列表纯展示模型（Classic `BusListContent` 与 Bento `BusListDashboard` 共用） */
internal data class BusListRowModel(
    val stableKey: String,
    val lineId: String,
    val bus: LiveBus,
    val allowSharedAnchor: Boolean,
    val isPassed: Boolean,
    val isAtStop: Boolean,
    val isPrimaryHero: Boolean,
    val isHighlighted: Boolean,
    val displayPlate: String,
    val speedLabel: String?,
    val speedLabelUpper: String?,
    val showLiveDot: Boolean,
    val subText: String,
    val matrixMetric: String?,
    val statusText: String,
    val expectedArrivalText: String?,
    val followContentDescription: String,
)

internal data class BusListPanelModel(
    val title: String,
    val countText: String,
    val bentoHeaderLabel: String,
    val backContentDescription: String,
    val backShortLabel: String,
    val emptyText: String,
    val passedHeaderLabel: String,
    val passedCountLabel: String,
    val rows: List<BusListRowModel>,
    val incoming: List<BusListRowModel>,
    val passed: List<BusListRowModel>,
    val onBack: () -> Unit,
    val onSelectBus: (LiveBus) -> Unit,
)

@Composable
internal fun rememberBusListPanelModel(
    lineDetail: BusLineDetail,
    selectedStop: BusStop?,
    onBack: () -> Unit,
    onSelectBus: (LiveBus) -> Unit,
): BusListPanelModel {
    val currentOrder = selectedStop?.order ?: 1
    val keyedBuses = remember(lineDetail.buses, currentOrder) {
        busesForStop(lineDetail.buses, currentOrder)
    }
    val currentStopName = selectedStop?.name ?: stringResource(LineRes.string.line_list_current_stop)
    val title = stringResource(LineRes.string.line_list_title, currentStopName)
    val countText = stringResource(LineRes.string.line_list_count, lineDetail.buses.size)
    val backContentDescription = stringResource(LineRes.string.line_list_back)
    val backShortLabel = stringResource(LineRes.string.line_rail_back_short)
    val emptyText = stringResource(LineRes.string.line_list_empty)
    val passedHeaderLabel = stringResource(LineRes.string.line_list_passed_header)
    val followDesc = stringResource(LineRes.string.line_list_follow)
    val kindPassed = stringResource(LineRes.string.line_list_kind_passed)
    val kindAtStop = stringResource(LineRes.string.line_list_kind_at_stop)
    val kindMoving = stringResource(LineRes.string.line_list_kind_moving)
    val passedStopText = stringResource(LineRes.string.line_list_passed_stop)
    val arrivedText = stringResource(LineRes.string.line_arrived)
    val enteringText = stringResource(LineRes.string.line_list_entering)
    val passedBadgeText = stringResource(LineRes.string.line_list_passed)
    val noPredictionText = stringResource(LineRes.string.line_no_prediction)

    val rowModels = mutableListOf<BusListRowModel>()
    var incomingIndex = 0
    for (item in keyedBuses) {
        val bus = item.bus
        val isPassed = bus.order > currentOrder
        val isAtStop = bus.order == currentOrder && bus.isArrived
        val stopsLeft = (currentOrder - bus.order).coerceAtLeast(0)
        val isPrimaryHero = !isPassed && incomingIndex == 0
        if (!isPassed) incomingIndex++
        val cleanPlate = sanitizePlateOrFleetNo(bus.plateOrFleetNo)
        val displayPlate = cleanPlate.ifBlank {
            when {
                isPassed -> kindPassed
                isAtStop -> kindAtStop
                else -> kindMoving
            }
        }
        val subText = when {
            isPassed -> passedStopText
            isAtStop -> arrivedText
            stopsLeft > 0 -> stringResource(LineRes.string.line_list_approaching, stopsLeft, bus.order)
            else -> enteringText
        }
        val etaMinutes = bus.etaSeconds.takeIf { it > 0 }?.let { (it + 59) / 60 }
        val distanceText = RouteProjectionMath.formatDistanceText(if (isPassed) null else bus.distanceToTargetMeters)
        val distanceBadge = if (distanceText.isNotBlank()) {
            stringResource(LineRes.string.line_distance_to_station, distanceText)
        } else {
            ""
        }
        val matrixMetric = when {
            isPassed -> null
            isAtStop -> "NOW"
            etaMinutes != null -> "$etaMinutes MIN"
            else -> null
        }
        val statusText = when {
            isPassed -> passedBadgeText
            isAtStop -> arrivedText
            bus.etaSeconds > 0 -> RouteProjectionMath.formatEtaText(bus.etaSeconds)
            distanceBadge.isNotBlank() -> distanceBadge
            else -> noPredictionText
        }
        val expectedArrivalText = if (!isPassed && !bus.expectedArrivalTimeText.isNullOrEmpty()) {
            stringResource(LineRes.string.line_list_arrive_at, bus.expectedArrivalTimeText.toString())
        } else {
            null
        }
        rowModels += BusListRowModel(
            stableKey = item.stableKey,
            lineId = lineDetail.line.lineId,
            bus = bus,
            allowSharedAnchor = item.allowSharedAnchor,
            isPassed = isPassed,
            isAtStop = isAtStop,
            isPrimaryHero = isPrimaryHero,
            isHighlighted = isAtStop || (!isPassed && stopsLeft <= 1),
            displayPlate = displayPlate,
            speedLabel = if (bus.speedKmh > 0 && !isPassed) "${bus.speedKmh.toInt()} km/h" else null,
            speedLabelUpper = if (bus.speedKmh > 0 && !isPassed) "${bus.speedKmh.toInt()} KM/H" else null,
            showLiveDot = !isPassed && (isPrimaryHero || stopsLeft <= 1),
            subText = subText,
            matrixMetric = matrixMetric,
            statusText = if (matrixMetric == null && isPassed) passedBadgeText
            else if (matrixMetric == null && isAtStop) arrivedText
            else if (matrixMetric == null && distanceBadge.isNotBlank()) distanceBadge
            else if (matrixMetric == null) noPredictionText
            else statusText,
            expectedArrivalText = expectedArrivalText,
            followContentDescription = followDesc,
        )
    }

    val incoming = rowModels.filter { !it.isPassed }
    val passed = rowModels.filter { it.isPassed }
    return BusListPanelModel(
        title = title,
        countText = countText,
        bentoHeaderLabel = "ALL BUSES · $countText",
        backContentDescription = backContentDescription,
        backShortLabel = backShortLabel,
        emptyText = emptyText,
        passedHeaderLabel = passedHeaderLabel,
        passedCountLabel = "${passed.size} BUSES",
        rows = rowModels,
        incoming = incoming,
        passed = passed,
        onBack = onBack,
        onSelectBus = onSelectBus,
    )
}

/** 单车跟随纯展示模型（Classic `BusFollowContent` 与 Bento `BusFollowDashboard` 共用） */
internal data class BusFollowStopModel(
    val order: Int,
    val orderLabel: String,
    val name: String,
    val isPassed: Boolean,
    val isCurrent: Boolean,
    val isNext: Boolean,
    val isFirst: Boolean,
    val isLast: Boolean,
    val isConditionStop: Boolean,
    val statusLabel: String?,
)

internal data class BusFollowTrackModel(
    val action: FollowTrackAction,
    val buttonText: String?,
    val hintText: String,
    val showFollowUp: Boolean,
    val followUpLabel: String,
    val followUpValue: String,
    val followUpSelected: Boolean,
    val onToggleTrackBus: () -> Unit,
    val onOpenFollowUpPicker: () -> Unit,
)

internal data class BusFollowPanelModel(
    val lineId: String,
    val busId: String?,
    val title: String,
    val heading: String,
    val plate: String,
    val backContentDescription: String,
    val backShortLabel: String,
    val goneText: String,
    val busOrder: Int,
    val totalStops: Int,
    val stopsLeft: Int,
    val toTerminusLabel: String,
    val stopsLeftText: String,
    val speedLabel: String,
    val speedValueText: String?,
    val speedValueUpper: String?,
    val etaLabel: String,
    val etaTerminusLabel: String,
    val hasEta: Boolean,
    val etaText: String,
    val etaMetric: String,
    val distanceToWaitText: String?,
    val extraFactsLabel: String?,
    val currentLocationLabel: String,
    val nextStopChipLabel: String?,
    val stopsFlowHeader: String,
    val bentoFlowHeader: String,
    val progressLabel: String,
    val stops: List<BusFollowStopModel>,
    val track: BusFollowTrackModel?,
    val onBack: () -> Unit,
)

@Composable
internal fun rememberBusFollowPanelModel(
    lineDetail: BusLineDetail,
    followedBus: LiveBus?,
    onBack: () -> Unit,
    trackAction: FollowTrackAction? = null,
    onToggleTrackBus: () -> Unit = {},
    followUpRouteName: String? = null,
    hasFollowUpRoutes: Boolean = false,
    onOpenFollowUpPicker: () -> Unit = {},
): BusFollowPanelModel {
    val unknownPlate = stringResource(LineRes.string.line_follow_unknown_plate)
    val cleanPlate = followedBus?.let { sanitizePlateOrFleetNo(it.plateOrFleetNo) }?.ifBlank { null }
    val plate = cleanPlate ?: unknownPlate
    val title = stringResource(LineRes.string.line_follow_title, plate)
    val heading = stringResource(LineRes.string.line_follow_heading, lineDetail.line.endStop)
    val backContentDescription = stringResource(Res.string.action_back)
    val backShortLabel = stringResource(LineRes.string.line_rail_back_short)
    val goneText = stringResource(LineRes.string.line_follow_gone)
    val toTerminusLabel = stringResource(LineRes.string.line_follow_to_terminus)
    val speedLabel = stringResource(LineRes.string.line_follow_speed)
    val etaLabel = stringResource(LineRes.string.line_follow_eta)
    val etaTerminusLabel = stringResource(LineRes.string.line_follow_eta_terminus_label)
    val noPrediction = stringResource(LineRes.string.line_no_prediction)
    val stopsFlowHeader = stringResource(LineRes.string.line_follow_stops_flow)
    val bentoFlowHeader = stringResource(LineRes.string.line_follow_flow_header)
    val atStopLabel = stringResource(LineRes.string.line_follow_at_stop)
    val approachingLabel = stringResource(LineRes.string.line_follow_approaching)
    val nextLabel = stringResource(LineRes.string.line_follow_next)
    val passedLabel = stringResource(LineRes.string.line_follow_passed)
    val stoppedPrefix = stringResource(LineRes.string.line_follow_bus_stopped)
    val approachingPrefix = stringResource(LineRes.string.line_follow_bus_approaching)

    val stopsLeft = if (followedBus != null) (lineDetail.stops.size - followedBus.order).coerceAtLeast(0) else 0
    val stopsLeftText = stringResource(LineRes.string.line_follow_stops, stopsLeft)
    val etaMinutes = followedBus?.etaSeconds?.takeIf { it > 0 }?.let { (it + 59) / 60 }
    val etaText = if (followedBus != null && followedBus.etaSeconds > 0) {
        RouteProjectionMath.formatEtaText(followedBus.etaSeconds)
    } else {
        noPrediction
    }
    val etaMetric = etaMinutes?.let { "$it MIN" } ?: noPrediction
    val rawDistance = RouteProjectionMath.formatDistanceText(followedBus?.distanceToTargetMeters)
    val distanceToWaitText = if (rawDistance.isNotBlank()) {
        stringResource(LineRes.string.line_distance_to_wait_station, rawDistance)
    } else {
        null
    }
    val distanceUpper = rawDistance.replace("公里", "KM").replace("米", "M")
    val distanceFact = if (distanceUpper.isNotBlank()) {
        stringResource(LineRes.string.line_follow_distance_label, distanceUpper)
    } else {
        ""
    }
    val extraFactsLabel = if (followedBus != null) {
        buildList {
            if (followedBus.speedKmh > 0) add("${followedBus.speedKmh.toInt()} KM/H")
            if (distanceFact.isNotBlank()) add(distanceFact)
        }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    } else {
        null
    }
    val currentStop = followedBus?.let { bus -> lineDetail.stops.firstOrNull { it.order == bus.order } }
    val nextStop = followedBus?.let { bus -> lineDetail.stops.firstOrNull { it.order == bus.order + 1 } }
    val statusPrefix = if (followedBus?.isArrived == true) stoppedPrefix else approachingPrefix
    val currentLocationLabel = currentStop?.let { "$statusPrefix · ${it.name}" } ?: statusPrefix

    val stopModels = if (followedBus != null) {
        lineDetail.stops.mapIndexed { index, stop ->
            val isPassed = stop.order < followedBus.order
            val isCurrent = stop.order == followedBus.order
            val isNext = stop.order == followedBus.order + 1
            BusFollowStopModel(
                order = stop.order,
                orderLabel = stop.order.toString().padStart(2, '0'),
                name = stop.name,
                isPassed = isPassed,
                isCurrent = isCurrent,
                isNext = isNext,
                isFirst = index == 0,
                isLast = index == lineDetail.stops.lastIndex,
                isConditionStop = !stop.statusNote.isNullOrEmpty(),
                statusLabel = when {
                    isCurrent -> if (followedBus.isArrived) atStopLabel else approachingLabel
                    isNext -> nextLabel
                    isPassed -> passedLabel
                    else -> null
                },
            )
        }
    } else {
        emptyList()
    }

    val trackModel = trackAction?.let { action ->
        BusFollowTrackModel(
            action = action,
            buttonText = when (action) {
                is FollowTrackAction.Available -> stringResource(LineRes.string.line_follow_track_bus, action.stopName)
                is FollowTrackAction.Tracking -> stringResource(LineRes.string.line_follow_tracking_bus)
                is FollowTrackAction.Passed -> null
            },
            hintText = when (action) {
                is FollowTrackAction.Available -> stringResource(LineRes.string.line_follow_track_bus_hint, action.stopName)
                is FollowTrackAction.Tracking -> stringResource(LineRes.string.line_follow_tracking_bus_hint, action.stopName)
                is FollowTrackAction.Passed -> stringResource(LineRes.string.line_follow_track_passed, action.stopName)
            },
            showFollowUp = hasFollowUpRoutes && action !is FollowTrackAction.Passed,
            followUpLabel = stringResource(LineRes.string.line_follow_next_label),
            followUpValue = followUpRouteName ?: stringResource(LineRes.string.line_follow_next_none),
            followUpSelected = followUpRouteName != null,
            onToggleTrackBus = onToggleTrackBus,
            onOpenFollowUpPicker = onOpenFollowUpPicker,
        )
    }

    return BusFollowPanelModel(
        lineId = lineDetail.line.lineId,
        busId = followedBus?.busId,
        title = title,
        heading = heading,
        plate = plate,
        backContentDescription = backContentDescription,
        backShortLabel = backShortLabel,
        goneText = goneText,
        busOrder = followedBus?.order ?: 0,
        totalStops = lineDetail.stops.size,
        stopsLeft = stopsLeft,
        toTerminusLabel = toTerminusLabel,
        stopsLeftText = stopsLeftText,
        speedLabel = speedLabel,
        speedValueText = followedBus?.speedKmh?.takeIf { it > 0 }?.let { "${it.toInt()} km/h" },
        speedValueUpper = followedBus?.speedKmh?.takeIf { it > 0 }?.let { "${it.toInt()} KM/H" },
        etaLabel = etaLabel,
        etaTerminusLabel = etaTerminusLabel,
        hasEta = followedBus != null && followedBus.etaSeconds > 0,
        etaText = etaText,
        etaMetric = etaMetric,
        distanceToWaitText = distanceToWaitText,
        extraFactsLabel = extraFactsLabel,
        currentLocationLabel = currentLocationLabel,
        nextStopChipLabel = nextStop?.let { "NEXT · ${it.name}" },
        stopsFlowHeader = stopsFlowHeader,
        bentoFlowHeader = bentoFlowHeader,
        progressLabel = "${followedBus?.order ?: 0} / ${lineDetail.stops.size}",
        stops = stopModels,
        track = trackModel,
        onBack = onBack,
    )
}

/**
 * 线路静态运营信息与时刻表入口纯展示模型（Classic `DirectionHeader` 与 Bento `LineDashboardMetaPill` 共用）。
 * 仅依赖静态线路数据与稳定回调，实时车辆轮询时保持相等以便跳过重组。
 */
@Immutable
internal data class LineMetaModel(
    val directionText: String,
    val classicMetaText: String,
    val classicTimetableLabel: String,
    val bentoHoursText: String,
    val bentoFareText: String,
    val bentoStopCountLabel: String,
    val bentoTimetableLabel: String,
    val onOpenTimetable: () -> Unit,
)

@Composable
internal fun rememberLineMetaModel(
    static: LineStatic,
    onOpenTimetable: () -> Unit,
): LineMetaModel {
    val line = static.line
    val directionText = "${line.startStop} → ${line.endStop}"
    val classicMetaText = listOfNotNull(
        stringResource(LineRes.string.line_detail_hours, line.firstTime.ifEmpty { "—" }, line.lastTime.ifEmpty { "—" }),
        line.price.takeIf { it.isNotEmpty() }?.let { stringResource(LineRes.string.line_detail_fare, it) },
        stringResource(LineRes.string.line_detail_stop_count, static.stops.size),
    ).joinToString(" · ")
    val classicTimetableLabel = stringResource(LineRes.string.line_detail_timetable)
    val bentoHoursText = remember(line.firstTime, line.lastTime) {
        "${ArrivalText.clockText(line.firstTime).ifBlank { "—" }}–${ArrivalText.clockText(line.lastTime).ifBlank { "—" }}"
    }
    val bentoFareText = remember(line.price) {
        line.price.removeSuffix("元").let {
            if (it.split('~', '～', '-', '–').all { part -> part.trim().toDoubleOrNull() != null }) "¥$it" else it.ifBlank { "—" }
        }
    }
    val bentoStopCountLabel = stringResource(LineRes.string.line_dashboard_stops_count, static.stops.size)
    val bentoTimetableLabel = stringResource(LineRes.string.line_dashboard_timetable_arrow)

    return LineMetaModel(
        directionText = directionText,
        classicMetaText = classicMetaText,
        classicTimetableLabel = classicTimetableLabel,
        bentoHoursText = bentoHoursText,
        bentoFareText = bentoFareText,
        bentoStopCountLabel = bentoStopCountLabel,
        bentoTimetableLabel = bentoTimetableLabel,
        onOpenTimetable = onOpenTimetable,
    )
}

/**
 * 站点到站统一纯展示模型（Classic `StationArrivalContent` 与 Bento `LineDashboard` 共用同一份
 * [ArrivalState]、[ArrivalDisplay]、最近车辆、全线列表可用态与回调）。
 */
internal data class StationArrivalModel(
    val stopName: String,
    val hasSelectedStop: Boolean,
    val stopOrder: Int,
    val stopStatusNote: String?,
    val transitionKey: String,
    val arrivalState: ArrivalState,
    val display: ArrivalDisplay,
    val isTrackingActive: Boolean,
    val upcomingBus: LiveBus?,
    val approachingBuses: List<LiveBus>,
    val busFacts: List<String>,
    val followingText: String?,
    val busCount: Int,
    val canOpenBusList: Boolean,
    val classicBusListLabel: String,
    val onPickStop: () -> Unit,
    val onOpenBusList: () -> Unit,
    val onToggleCollapsed: (() -> Unit)?,
)

@Composable
internal fun rememberStationArrivalModel(
    static: LineStatic,
    live: LineLive?,
    selectedStop: BusStop?,
    isTrackingActive: Boolean,
    onPickStop: () -> Unit,
    onOpenBusList: () -> Unit,
    now: LocalTime? = null,
    onToggleCollapsed: (() -> Unit)? = null,
): StationArrivalModel {
    val currentOrder = selectedStop?.order ?: 1
    val buses = live?.buses.orEmpty()
    val canOpenBusList = buses.isNotEmpty()
    val approachingBuses = remember(buses, currentOrder) {
        val remaining = buses.toMutableList()
        buildList {
            repeat(3) {
                val next = ArrivalText.nearestBus(currentOrder, remaining) ?: return@buildList
                remaining.remove(next)
                add(next)
            }
        }
    }
    val upcomingBus = approachingBuses.firstOrNull()
    val nowTime = now ?: remember(live?.updatedAtMillis) { stationArrivalNow(live) }
    val arrivalState = remember(static, live, currentOrder, nowTime) {
        stationArrivalState(static, live, currentOrder, nowTime)
    }
    val display = remember(arrivalState, static.line.name, selectedStop?.name) {
        ArrivalText.format(arrivalState, lineName = static.line.name, stopName = selectedStop?.name.orEmpty())
    }
    val facts = remember(upcomingBus) { upcomingBus?.let(::busFacts).orEmpty() }
    val followingText = remember(approachingBuses, currentOrder, arrivalState) {
        if (arrivalState !is ArrivalState.OnTheWay) {
            null
        } else {
            approachingBuses.getOrNull(1)?.let { following -> followingBusText(currentOrder, following) }
        }
    }
    val stopName = selectedStop?.name ?: stringResource(LineRes.string.line_station_pick_stop)
    val classicBusListLabel = if (canOpenBusList) {
        stringResource(LineRes.string.line_station_buses_on_line, buses.size)
    } else {
        stringResource(LineRes.string.line_station_no_buses)
    }

    return StationArrivalModel(
        stopName = stopName,
        hasSelectedStop = selectedStop != null,
        stopOrder = currentOrder,
        stopStatusNote = selectedStop?.statusNote,
        transitionKey = "${static.line.lineId}:${selectedStop?.order}",
        arrivalState = arrivalState,
        display = display,
        isTrackingActive = isTrackingActive,
        upcomingBus = upcomingBus,
        approachingBuses = approachingBuses,
        busFacts = facts,
        followingText = followingText,
        busCount = buses.size,
        canOpenBusList = canOpenBusList,
        classicBusListLabel = classicBusListLabel,
        onPickStop = onPickStop,
        onOpenBusList = onOpenBusList,
        onToggleCollapsed = onToggleCollapsed,
    )
}

/** 线路看板（Bento `LineDashboard`）纯展示模型 */
internal data class LineDashboardModel(
    val statusLabel: String,
    val showLive: Boolean,
    val collapsed: Boolean,
    val eta: String,
    val headline: String,
    val detail: String,
    val stopsAwayLabel: String?,
    val stopName: String,
    val plateDistance: String,
    val nextChips: List<String>,
    val canOpenBusList: Boolean,
    val allBusesLabel: String,
    val timelineLabel: String,
    val meta: LineMetaModel,
    val onToggle: () -> Unit,
    val onPickStop: () -> Unit,
    val onOpenBusList: () -> Unit,
)

@Composable
internal fun rememberLineDashboardModel(
    station: StationArrivalModel,
    meta: LineMetaModel,
    static: LineStatic,
    live: LineLive?,
    hasError: Boolean,
    collapsed: Boolean,
    isHorizontalRail: Boolean,
    onToggle: () -> Unit,
): LineDashboardModel {
    val arrival = station.arrivalState
    val display = station.display
    val dashboardArrival = remember(arrival, static, live) {
        dashboardArrivalFor(arrival = arrival, static = static, live = live)
    }
    val showLive = dashboardArrival.isLive && !hasError
    val eta = when (arrival) {
        is ArrivalState.Arriving -> stringResource(LineRes.string.line_dashboard_eta_now)
        is ArrivalState.OnTheWay -> arrival.minutes?.let {
            stringResource(LineRes.string.line_dashboard_eta_min, it)
        } ?: display.headline
        ArrivalState.Loading -> display.detail
        else -> display.headline
    }
    val stopsAwayLabel = (arrival as? ArrivalState.OnTheWay)?.stopsAway?.let { stops ->
        if (stops == 1) {
            stringResource(LineRes.string.line_dashboard_stop_away_one)
        } else {
            stringResource(LineRes.string.line_dashboard_stops_away, stops)
        }
    }
    val nextMinutes = remember(station.approachingBuses) {
        station.approachingBuses.drop(1).mapNotNull { ArrivalText.minutesOf(it.etaSeconds) }
    }
    val nextChips = nextMinutes.mapIndexed { index, minutes ->
        if (index == 0) {
            stringResource(LineRes.string.line_dashboard_next_chip_first, minutes)
        } else {
            stringResource(LineRes.string.line_dashboard_next_chip, minutes)
        }
    }
    val plateDistance = remember(station.upcomingBus) {
        val nearest = station.upcomingBus
        listOfNotNull(
            nearest?.friendlyPlate,
            nearest?.let { RouteProjectionMath.formatDistanceText(it.distanceToTargetMeters).replace("公里", "KM").replace("米", "M") },
        )
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }
    val statusLabel = when {
        hasError -> stringResource(LineRes.string.line_dashboard_update_failed)
        showLive -> stringResource(LineRes.string.line_dashboard_live_arrival)
        else -> when (val status = dashboardArrival.status) {
            DashboardArrivalStatus.Updating -> stringResource(LineRes.string.line_dashboard_status_updating)
            is DashboardArrivalStatus.OperatingState -> status.state.defaultLabel
            DashboardArrivalStatus.BusInfo -> stringResource(LineRes.string.line_dashboard_status_bus_info)
            DashboardArrivalStatus.OffHours -> stringResource(LineRes.string.line_dashboard_status_off_hours)
            DashboardArrivalStatus.ArrivalInfo -> stringResource(LineRes.string.line_dashboard_status_arrival_info)
        }
    }
    val allBusesLabel = stringResource(LineRes.string.line_dashboard_all_buses, station.busCount)
    val timelineLabel = stringResource(
        if (isHorizontalRail) {
            LineRes.string.line_dashboard_timeline_horizontal
        } else {
            LineRes.string.line_dashboard_timeline_vertical
        }
    )

    return LineDashboardModel(
        statusLabel = statusLabel,
        showLive = showLive,
        collapsed = collapsed,
        eta = eta,
        headline = display.headline,
        detail = display.detail,
        stopsAwayLabel = stopsAwayLabel,
        stopName = station.stopName,
        plateDistance = plateDistance,
        nextChips = nextChips,
        canOpenBusList = station.canOpenBusList,
        allBusesLabel = allBusesLabel,
        timelineLabel = timelineLabel,
        meta = meta,
        onToggle = onToggle,
        onPickStop = station.onPickStop,
        onOpenBusList = station.onOpenBusList,
    )
}

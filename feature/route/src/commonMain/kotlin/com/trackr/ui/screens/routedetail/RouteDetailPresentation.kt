package com.trackr.ui.screens.routedetail

import androidx.compose.runtime.Composable
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CandidateLineRealtimeInfo
import com.trackr.core.model.GroupTrackingSessionState
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_detail_alight_header
import com.trackr.feature.route.resources.route_detail_alight_header_stops
import com.trackr.feature.route.resources.route_detail_alight_unset
import com.trackr.feature.route.resources.route_detail_arriving
import com.trackr.feature.route.resources.route_detail_board_at
import com.trackr.feature.route.resources.route_detail_change_alight_stop
import com.trackr.feature.route.resources.route_detail_choose_boarded_bus
import com.trackr.feature.route.resources.route_detail_connecting
import com.trackr.feature.route.resources.route_detail_leg_tracking
import com.trackr.feature.route.resources.route_detail_line_detail
import com.trackr.feature.route.resources.route_detail_meta_legs
import com.trackr.feature.route.resources.route_detail_meta_transfers
import com.trackr.feature.route.resources.route_detail_meta_walk
import com.trackr.feature.route.resources.route_detail_meta_watch
import com.trackr.feature.route.resources.route_detail_more_lines
import com.trackr.feature.route.resources.route_detail_no_candidates
import com.trackr.feature.route.resources.route_detail_no_realtime
import com.trackr.feature.route.resources.route_detail_ride_stops_to
import com.trackr.feature.route.resources.route_detail_ride_to
import com.trackr.feature.route.resources.route_detail_role_boarding
import com.trackr.feature.route.resources.route_detail_role_transfer
import com.trackr.feature.route.resources.route_detail_role_watch
import com.trackr.feature.route.resources.route_detail_stops_away
import com.trackr.feature.route.resources.route_detail_stops_to
import com.trackr.feature.route.resources.route_detail_transfer_same_stop
import com.trackr.feature.route.resources.route_detail_transfer_walk
import com.trackr.feature.route.resources.route_detail_waiting
import com.trackr.feature.route.resources.route_detail_walk_to
import com.trackr.feature.route.resources.route_detail_watch_ride
import com.trackr.feature.route.resources.route_minutes
import com.trackr.feature.route.resources.route_selected
import com.trackr.feature.route.resources.route_unselected
import org.jetbrains.compose.resources.stringResource

/** 路线详情内容区的纯展示模型（业务判断与文案只计算一次，Classic / Bento 共用）。 */
internal data class RouteDetailContentModel(
    val metaText: String,
    val chainLabel: String,
    val rightTag: String,
    val tracking: RouteTrackingCardModel?,
    val legs: List<RouteLegModel>,
)

internal data class RouteTrackingCardModel(
    val legNumberLabel: String,
    val legCode: String,
    val progressText: String,
    val classicEtaText: String,
    val bentoMetric: String,
    val summaryText: String,
    val targetStopName: String?,
    val stopsRemainingText: String?,
    val boardChoiceLabel: String?,
    val onChooseBoardedBus: (() -> Unit)?,
)

internal data class RouteLegModel(
    val legIndex: Int,
    val legNumber: Int,
    val legCode: String,
    val isFirst: Boolean,
    val isLast: Boolean,
    val isWatchLeg: Boolean,
    val classicBoardTitle: String,
    val fromStopName: String,
    val bentoRoleLabel: String,
    val stopsCountText: String?,
    val candidates: List<RouteCandidateModel>,
    val noCandidatesLabel: String,
    val moreLinesLabel: String,
    val rideText: String,
    val alightHeaderText: String,
    val alightStopText: String,
    val changeAlightStopLabel: String?,
    val onAddLine: () -> Unit,
    val onChangeAlightStop: (() -> Unit)?,
    val transferAfter: RouteTransferModel?,
)

internal data class RouteCandidateModel(
    val lineId: String,
    val lineName: String,
    val selected: Boolean,
    val selectionDescription: String,
    val lineDetailDescription: String,
    val etaText: String,
    val bentoMetric: String?,
    val bentoSubStatus: String,
    val isApproaching: Boolean,
    val onClick: () -> Unit,
    val onOpenLine: () -> Unit,
)

internal data class RouteTransferModel(
    val meters: Int,
    val classicWalkText: String?,
    val bentoLabel: String,
)

internal fun routeDetailDashboardSubtitle(group: TransitGroup): String {
    if (WatchTogetherRoute.isWatchRoute(group)) {
        val count = group.legs.single().candidateLines.size
        return "WATCH TOGETHER · $count LINES"
    }
    val legs = group.legs.size
    val transfers = (legs - 1).coerceAtLeast(0)
    return buildString {
        append(if (legs == 1) "1 LEG" else "$legs LEGS")
        if (transfers > 0) append(" · $transfers TRANSFER")
    }
}

private fun legStopCount(leg: TransitLeg, selectedLineId: String?): Int {
    val line = leg.candidateLines.firstOrNull { it.lineId == selectedLineId } ?: leg.primaryLine ?: return 0
    return (line.toStopOrder - line.fromStopOrder + 1).coerceAtLeast(0)
}

@Composable
internal fun rememberRouteDetailContentModel(
    group: TransitGroup,
    session: GroupTrackingSessionState?,
    realtimeSummaries: Map<String, String>,
    candidateRealtimeMap: Map<String, CandidateLineRealtimeInfo>,
    selectedLineKeys: Map<String, String>,
    selectedLineIdsByLeg: Map<String, Set<String>>,
    boardChoiceSessionId: String?,
    onSelectLine: (Int, String) -> Unit,
    onAddLine: (Int) -> Unit,
    onChangeAlightStop: (Int) -> Unit,
    onOpenLine: (CandidateLine) -> Unit,
    onChooseBoardedBus: (String) -> Unit,
): RouteDetailContentModel {
    val noRealtime = stringResource(RouteRes.string.route_detail_no_realtime)
    val selectedDesc = stringResource(RouteRes.string.route_selected)
    val unselectedDesc = stringResource(RouteRes.string.route_unselected)
    val lineDetailDesc = stringResource(RouteRes.string.route_detail_line_detail)
    val noCandidatesLabel = stringResource(RouteRes.string.route_detail_no_candidates)
    val moreLinesLabel = stringResource(RouteRes.string.route_detail_more_lines)
    val watchRideLabel = stringResource(RouteRes.string.route_detail_watch_ride)
    val changeAlightLabel = stringResource(RouteRes.string.route_detail_change_alight_stop)
    val waitingLabel = stringResource(RouteRes.string.route_detail_waiting)
    val connectingLabel = stringResource(RouteRes.string.route_detail_connecting)
    val arrivingLabel = stringResource(RouteRes.string.route_detail_arriving)
    val alightUnsetLabel = stringResource(RouteRes.string.route_detail_alight_unset)
    val roleWatchLabel = stringResource(RouteRes.string.route_detail_role_watch)
    val roleBoardingLabel = stringResource(RouteRes.string.route_detail_role_boarding)
    val roleTransferLabel = stringResource(RouteRes.string.route_detail_role_transfer)
    val alightHeaderPlain = stringResource(RouteRes.string.route_detail_alight_header)
    val sameStopTransferLabel = stringResource(RouteRes.string.route_detail_transfer_same_stop)

    val metaText = if (WatchTogetherRoute.isWatchRoute(group)) {
        stringResource(RouteRes.string.route_detail_meta_watch, group.legs.single().candidateLines.size)
    } else {
        val walk = group.legs.sumOf { it.walkingDistanceMeters }
        buildList {
            add(stringResource(RouteRes.string.route_detail_meta_legs, group.legs.size))
            if (group.legs.size > 1) {
                add(stringResource(RouteRes.string.route_detail_meta_transfers, group.legs.size - 1))
            }
            if (walk > 0) {
                add(stringResource(RouteRes.string.route_detail_meta_walk, walk))
            }
            if (group.category.displayName.isNotBlank()) {
                add(group.category.displayName)
            }
        }.joinToString(" · ")
    }

    val totalStops = group.legs.sumOf { leg ->
        val legKey = "${group.id}_${leg.legIndex}"
        legStopCount(leg, selectedLineKeys[legKey])
    }
    val firstStop = group.legs.firstOrNull()?.fromStopName.orEmpty()
    val lastStop = group.legs.lastOrNull()?.toStopName.orEmpty()
    val chainLabel = if (firstStop.isNotBlank() && lastStop.isNotBlank()) {
        "$firstStop → $lastStop"
    } else {
        firstStop.ifBlank { group.name }
    }
    val rightTag = buildList {
        if (group.category.displayName.isNotBlank()) add(group.category.displayName)
        if (totalStops > 0) add("$totalStops STOPS")
    }.joinToString(" · ")

    val trackingModel = session?.let { active ->
        val state = active.trackingSessionState
        val etaMinutes = state?.etaSeconds?.takeIf { it > 0 }?.let { (it + 59) / 60 }
        val targetStop = state?.takeIf { it.stopsRemaining >= 0 }
            ?.let { it.boardStopName.ifBlank { it.targetStopName } }
        val stopsRemainingText = if (state != null && targetStop != null) {
            stringResource(RouteRes.string.route_detail_stops_to, state.stopsRemaining, targetStop)
        } else {
            null
        }
        val boardChoiceLabel = boardChoiceSessionId?.let {
            stringResource(RouteRes.string.route_detail_choose_boarded_bus)
        }
        RouteTrackingCardModel(
            legNumberLabel = stringResource(RouteRes.string.route_detail_leg_tracking, active.activeLegIndex + 1),
            legCode = "LEG ${(active.activeLegIndex + 1).toString().padStart(2, '0')} · TRACKING",
            progressText = "${active.activeLegIndex + 1} / ${active.totalLegs}",
            classicEtaText = if (etaMinutes != null) stringResource(RouteRes.string.route_minutes, etaMinutes) else waitingLabel,
            bentoMetric = when {
                etaMinutes != null -> "$etaMinutes MIN"
                state?.stopsRemaining == 0 -> "NOW"
                else -> waitingLabel
            },
            summaryText = state?.statusSummary ?: connectingLabel,
            targetStopName = targetStop,
            stopsRemainingText = stopsRemainingText,
            boardChoiceLabel = boardChoiceLabel,
            onChooseBoardedBus = boardChoiceSessionId?.let { sid -> { onChooseBoardedBus(sid) } },
        )
    }

    val legModels = group.legs.mapIndexed { index, leg ->
        val legKey = "${group.id}_${leg.legIndex}"
        val isWatchLeg = WatchTogetherRoute.isWatchLeg(leg)
        val selectedLineId = selectedLineKeys[legKey]
        val selectedLineIds = selectedLineIdsByLeg[legKey]
        val stopsCount = legStopCount(leg, selectedLineId)
        val canChangeAlight = !isWatchLeg && leg.candidateLines.isNotEmpty()

        val candidates = leg.candidateLines.map { candidate ->
            val info = candidateRealtimeMap["${group.id}_${leg.legIndex}_${candidate.lineId}"]
                ?: candidateRealtimeMap["${candidate.lineId}_${candidate.toStopOrder}"]
            val fallbackEta = realtimeSummaries["${candidate.lineId}_${candidate.toStopOrder}"]
            val selected = when {
                isWatchLeg -> true
                selectedLineIds != null -> candidate.lineId in selectedLineIds
                else -> candidate.lineId == selectedLineId
            }
            val etaMinutes = info?.estimatedMinutes?.takeIf { it in 1 until Int.MAX_VALUE }
            val stopsAway = info?.stopsAway?.takeIf { it in 0 until Int.MAX_VALUE }
            val rawEta = info?.shortChipEta?.takeIf { it.isNotBlank() }
                ?: info?.etaText?.takeIf { it.isNotBlank() }
                ?: fallbackEta
                ?: noRealtime
            val bentoMetric = when {
                stopsAway == 0 -> "NOW"
                etaMinutes != null -> "$etaMinutes MIN"
                else -> null
            }
            val bentoSubStatus = when {
                stopsAway != null && stopsAway > 0 && bentoMetric != null ->
                    stringResource(RouteRes.string.route_detail_stops_away, stopsAway)
                bentoMetric == null -> rawEta
                stopsAway == 0 -> arrivingLabel
                else -> ""
            }
            RouteCandidateModel(
                lineId = candidate.lineId,
                lineName = candidate.lineName,
                selected = selected,
                selectionDescription = if (selected) selectedDesc else unselectedDesc,
                lineDetailDescription = lineDetailDesc,
                etaText = rawEta,
                bentoMetric = bentoMetric,
                bentoSubStatus = bentoSubStatus,
                isApproaching = stopsAway != null && stopsAway <= 2,
                onClick = { if (isWatchLeg) onOpenLine(candidate) else onSelectLine(leg.legIndex, candidate.lineId) },
                onOpenLine = { onOpenLine(candidate) },
            )
        }

        val rideText = when {
            isWatchLeg -> watchRideLabel
            stopsCount > 0 -> stringResource(RouteRes.string.route_detail_ride_stops_to, stopsCount, leg.toStopName)
            else -> stringResource(RouteRes.string.route_detail_ride_to, leg.toStopName)
        }
        val alightHeaderText = when {
            isWatchLeg -> "WATCH · $roleWatchLabel"
            stopsCount > 0 -> "ALIGHT · " + stringResource(RouteRes.string.route_detail_alight_header_stops, stopsCount)
            else -> "ALIGHT · $alightHeaderPlain"
        }
        val transferAfter = if (index < group.legs.lastIndex) {
            val nextLeg = group.legs[index + 1]
            val meters = nextLeg.walkingDistanceMeters
            RouteTransferModel(
                meters = meters,
                classicWalkText = if (meters > 0) {
                    stringResource(RouteRes.string.route_detail_walk_to, meters, nextLeg.fromStopName)
                } else {
                    null
                },
                bentoLabel = "TRANSFER · " + if (meters > 0) {
                    stringResource(RouteRes.string.route_detail_transfer_walk, meters)
                } else {
                    sameStopTransferLabel
                },
            )
        } else {
            null
        }

        RouteLegModel(
            legIndex = leg.legIndex,
            legNumber = index + 1,
            legCode = "LEG ${(index + 1).toString().padStart(2, '0')}",
            isFirst = index == 0,
            isLast = index == group.legs.lastIndex,
            isWatchLeg = isWatchLeg,
            classicBoardTitle = stringResource(RouteRes.string.route_detail_board_at, leg.fromStopName),
            fromStopName = leg.fromStopName,
            bentoRoleLabel = when {
                isWatchLeg -> "WATCH · $roleWatchLabel"
                index == 0 -> "BOARDING · $roleBoardingLabel"
                else -> "TRANSFER · $roleTransferLabel"
            },
            stopsCountText = if (stopsCount > 0) "$stopsCount STOPS" else null,
            candidates = candidates,
            noCandidatesLabel = noCandidatesLabel,
            moreLinesLabel = moreLinesLabel,
            rideText = rideText,
            alightHeaderText = alightHeaderText,
            alightStopText = if (isWatchLeg) watchRideLabel else leg.toStopName.ifBlank { alightUnsetLabel },
            changeAlightStopLabel = if (canChangeAlight) changeAlightLabel else null,
            onAddLine = { onAddLine(leg.legIndex) },
            onChangeAlightStop = if (canChangeAlight) { { onChangeAlightStop(leg.legIndex) } } else null,
            transferAfter = transferAfter,
        )
    }

    return RouteDetailContentModel(
        metaText = metaText,
        chainLabel = chainLabel,
        rightTag = rightTag,
        tracking = trackingModel,
        legs = legModels,
    )
}

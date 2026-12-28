package com.trackr.ui.screens.routeplan

import androidx.compose.runtime.Composable
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.action_start_tracking
import com.trackr.core.model.LegPhase
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_leg_n
import com.trackr.feature.route.resources.route_minutes
import com.trackr.feature.route.resources.route_plan_direct
import com.trackr.feature.route.resources.route_plan_loading
import com.trackr.feature.route.resources.route_plan_retry
import com.trackr.feature.route.resources.route_plan_save_route
import com.trackr.feature.route.resources.route_plan_stops_unit
import com.trackr.feature.route.resources.route_plan_take_line
import com.trackr.feature.route.resources.route_plan_transfers_compact
import com.trackr.feature.route.resources.route_plan_transfer_line
import com.trackr.feature.route.resources.route_scheme_or
import com.trackr.feature.route.resources.route_status_boarded
import com.trackr.ui.screens.favoritesgroup.components.reliableRideStops
import org.jetbrains.compose.resources.stringResource

/** 规划结果面板的纯展示模型（状态分支、追踪判断与文案只计算一次，Classic / Bento 共用）。 */
internal sealed interface RouteResultsModel {
    data class Loading(val label: String) : RouteResultsModel

    data class Error(
        val message: String,
        val retryLabel: String,
        val onRetry: () -> Unit,
    ) : RouteResultsModel

    data class Schemes(
        val tabs: List<RouteSchemeTabModel>,
        val saveLabel: String,
        val saveBentoLabel: String,
        val startTrackingLabel: String,
        val onSaveFavorite: () -> Unit,
    ) : RouteResultsModel
}

internal data class RouteSchemeTabModel(
    val index: Int,
    val classicLabel: String,
    val bentoLabel: String,
    val classicDurationText: String,
    val bentoDurationText: String,
    val classicTransferText: String,
    val bentoMetaText: String,
    val departArriveText: String,
    val summaryText: String,
    val segments: List<PlanSegment>,
    val legs: List<RouteSchemeLegModel>,
    val tracking: RouteSchemeTrackingModel?,
    val onStartTracking: () -> Unit,
)

internal data class RouteSchemeLegModel(
    val legIndex: Int,
    val legNumberLabel: String,
    val primaryBadgeText: String,
    val primaryLineTitle: String,
    val stopsSubtitle: String,
    val rideStops: Int?,
    val rideStopsUnit: String,
    val primaryLine: RouteSchemeLineModel?,
    val otherLines: List<RouteSchemeLineModel>,
    val allLines: List<RouteSchemeLineModel>,
)

internal data class RouteSchemeLineModel(
    val lineName: String,
    val chipLabel: String,
    val isMain: Boolean,
    val onClick: () -> Unit,
)

internal data class RouteSchemeTrackingModel(
    val statusText: String,
    val canConfirmBoarded: Boolean,
    val boardedLabel: String,
    val endLabel: String,
    val onConfirmBoarded: () -> Unit,
    val onStopTracking: () -> Unit,
)

@Composable
internal fun rememberRouteResultsModel(
    state: RoutePlanUiState,
    planNowMillis: Long,
    onEvent: (RoutePlanEvent) -> Unit,
): RouteResultsModel? {
    if (state.isPlanning) {
        return RouteResultsModel.Loading(label = stringResource(RouteRes.string.route_plan_loading))
    }
    val planError = state.planError
    if (planError != null) {
        return RouteResultsModel.Error(
            message = planError,
            retryLabel = stringResource(RouteRes.string.route_plan_retry),
            onRetry = { onEvent(RoutePlanEvent.Retry) },
        )
    }
    if (state.schemeTabs.isEmpty()) return null

    val directLabel = stringResource(RouteRes.string.route_plan_direct)
    val stopsUnit = stringResource(RouteRes.string.route_plan_stops_unit)
    val boardedLabel = stringResource(RouteRes.string.route_status_boarded)
    val endLabel = stringResource(Res.string.action_end)
    val saveLabel = stringResource(Res.string.action_favorite)
    val saveBentoLabel = stringResource(RouteRes.string.route_plan_save_route)
    val startTrackingLabel = stringResource(Res.string.action_start_tracking)

    val tabs = state.schemeTabs.mapIndexed { index, tab ->
        val scheme = tab.scheme
        val bentoLabel = when (tab.label) {
            TAG_FASTEST -> "FASTEST"
            TAG_FEWEST_TRANSFERS -> if (scheme.transferCount == 0) "DIRECT" else "FEW CHANGES"
            TAG_LEAST_WALK -> "LESS WALK"
            else -> tab.label
        }
        val changesText = if (scheme.transferCount == 0) {
            directLabel
        } else {
            stringResource(RouteRes.string.route_plan_transfers_compact, scheme.transferCount)
        }
        val legModels = scheme.group.legs.mapIndexed { legIndex, leg ->
            val legNumberLabel = stringResource(RouteRes.string.route_leg_n, legIndex + 1)
            val primary = leg.primaryLine
            val lineDisplayName = primary?.lineName ?: legNumberLabel
            val lineModels = leg.candidateLines.mapIndexed { lineIndex, line ->
                val isMain = lineIndex == 0
                RouteSchemeLineModel(
                    lineName = line.lineName,
                    chipLabel = if (isMain) line.lineName else stringResource(RouteRes.string.route_scheme_or, line.lineName),
                    isMain = isMain,
                    onClick = { onEvent(RoutePlanEvent.OpenLine(line)) },
                )
            }
            RouteSchemeLegModel(
                legIndex = legIndex,
                legNumberLabel = legNumberLabel,
                primaryBadgeText = lineDisplayName,
                primaryLineTitle = stringResource(
                    if (legIndex == 0) RouteRes.string.route_plan_take_line else RouteRes.string.route_plan_transfer_line,
                    lineDisplayName,
                ),
                stopsSubtitle = "${leg.fromStopName} → ${leg.toStopName}",
                rideStops = reliableRideStops(primary),
                rideStopsUnit = stopsUnit,
                primaryLine = primary?.let { line ->
                    RouteSchemeLineModel(
                        lineName = line.lineName,
                        chipLabel = line.lineName,
                        isMain = true,
                        onClick = { onEvent(RoutePlanEvent.OpenLine(line)) },
                    )
                },
                otherLines = lineModels.drop(1),
                allLines = lineModels,
            )
        }

        val activeSession = state.trackingSession?.takeIf {
            !it.isCompleted && it.groupId == scheme.group.id
        }
        val trackingModel = activeSession?.let { session ->
            RouteSchemeTrackingModel(
                statusText = trackingStatusText(session),
                canConfirmBoarded = trackingPhaseOf(session) == LegPhase.WAITING_BOARD,
                boardedLabel = boardedLabel,
                endLabel = endLabel,
                onConfirmBoarded = { onEvent(RoutePlanEvent.ConfirmBoarded) },
                onStopTracking = { onEvent(RoutePlanEvent.StopTracking) },
            )
        }

        RouteSchemeTabModel(
            index = index,
            classicLabel = tab.label,
            bentoLabel = bentoLabel,
            classicDurationText = stringResource(RouteRes.string.route_minutes, scheme.durationMinutes),
            bentoDurationText = "${scheme.durationMinutes}M",
            classicTransferText = schemeTransferText(scheme),
            bentoMetaText = "$changesText · ${scheme.walkingMeters}M",
            departArriveText = departArriveText(planNowMillis, scheme.durationMinutes),
            summaryText = schemeSummaryText(scheme),
            segments = planSegments(scheme),
            legs = legModels,
            tracking = trackingModel,
            onStartTracking = { onEvent(RoutePlanEvent.StartTracking(scheme)) },
        )
    }

    return RouteResultsModel.Schemes(
        tabs = tabs,
        saveLabel = saveLabel,
        saveBentoLabel = saveBentoLabel,
        startTrackingLabel = startTrackingLabel,
        onSaveFavorite = { onEvent(RoutePlanEvent.OpenSaveDialog) },
    )
}

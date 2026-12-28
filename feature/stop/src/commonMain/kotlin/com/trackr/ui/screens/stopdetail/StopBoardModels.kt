package com.trackr.ui.screens.stopdetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.action_unfavorite
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.domain.arrival.ArrivalDisplay
import com.trackr.feature.stop.resources.Res as StopRes
import com.trackr.feature.stop.resources.stop_add_line
import com.trackr.feature.stop.resources.stop_boarded_kicker
import com.trackr.feature.stop.resources.stop_first_arrives
import com.trackr.feature.stop.resources.stop_line_missing_order_hint
import com.trackr.feature.stop.resources.stop_lines_header_all
import com.trackr.feature.stop.resources.stop_lines_header_count
import com.trackr.feature.stop.resources.stop_lines_header_selecting
import com.trackr.feature.stop.resources.stop_no_lines
import com.trackr.feature.stop.resources.stop_no_lines_badge
import com.trackr.feature.stop.resources.stop_on_board_badge
import com.trackr.feature.stop.resources.stop_pick_lines
import com.trackr.feature.stop.resources.stop_watch_add_chip
import com.trackr.feature.stop.resources.stop_watch_status_auto_board
import com.trackr.ui.motion.LocalSharedOriginRegistry
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.TrackrSharedKey
import org.jetbrains.compose.resources.stringResource

/** 站点看板纯展示模型（Classic / Bento 共用单份状态判断、回调与本地化文案） */
internal data class StopPlatformModel(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

internal data class StopWatchLineModel(
    val lineId: String,
    val lineName: String,
    val endStop: String,
    val arrival: ArrivalDisplay,
    val plate: String,
    val detail: String,
    val stopsAway: Int?,
    val firstArrivesLabel: String,
    val onOpen: (() -> Unit)?,
)

internal data class StopWatchModel(
    val isOnBoard: Boolean,
    val onBoardBadge: String,
    val boardedKicker: String,
    val boardedTitle: String,
    val boardedDetail: String,
    val lineCount: Int,
    val addLineLabel: String,
    val addLineChipLabel: String,
    val autoBoardStatusLabel: String,
    val showTransitCodeButton: Boolean,
    val transitCodeLabel: String,
    val orderedLines: List<StopWatchLineModel>,
    val onAddLine: () -> Unit,
    val onOpenTransitCode: () -> Unit,
)

internal data class StopLinesHeaderModel(
    val selecting: Boolean,
    val underWatch: Boolean,
    val headerLabel: String,
    val showSort: Boolean,
    val sortByArrival: Boolean,
    val onSortChange: (Boolean) -> Unit,
)

internal data class StopLineItemModel(
    val row: StopLineRowUi,
    val selecting: Boolean,
    val checked: Boolean,
    val sharedKey: TrackrSharedKey.LineBadge?,
    val longClickLabel: String,
    val disabledSelectHint: String,
    val favoriteContentDescription: String,
    val onClick: (() -> Unit)?,
    val onLongClick: (() -> Unit)?,
    val onCheckedChange: (() -> Unit)?,
    val onToggleFavorite: () -> Unit,
)

internal data class StopBoardModel(
    val platforms: List<StopPlatformModel>,
    val watch: StopWatchModel?,
    val linesHeader: StopLinesHeaderModel?,
    val rows: List<StopLineItemModel>,
    val emptyBadgeLabel: String,
    val emptyText: String,
    val transferText: String?,
)

@Composable
internal fun rememberStopBoardModel(
    state: StopDetailUiState,
    watch: WatchTogetherUi?,
    onEvent: (StopDetailEvent) -> Unit,
): StopBoardModel {
    val originRegistry = LocalSharedOriginRegistry.current
    val addLineLabel = stringResource(StopRes.string.stop_add_line)
    val addLineChipLabel = stringResource(StopRes.string.stop_watch_add_chip)
    val boardedKicker = stringResource(StopRes.string.stop_boarded_kicker)
    val onBoardBadge = stringResource(StopRes.string.stop_on_board_badge)
    val autoBoardStatusLabel = stringResource(StopRes.string.stop_watch_status_auto_board)
    val transitCodeLabel = stringResource(Res.string.transit_code)
    val noLinesBadge = stringResource(StopRes.string.stop_no_lines_badge)
    val noLinesText = stringResource(StopRes.string.stop_no_lines)
    val longClickLabel = stringResource(StopRes.string.stop_pick_lines)
    val disabledSelectHint = stringResource(StopRes.string.stop_line_missing_order_hint)
    val favLabel = stringResource(Res.string.action_favorite)
    val unfavLabel = stringResource(Res.string.action_unfavorite)
    val underWatch = watch != null && !watch.isOnBoard
    val linesHeaderLabel = when {
        state.rows.isEmpty() -> ""
        state.selecting -> stringResource(StopRes.string.stop_lines_header_selecting)
        underWatch -> stringResource(StopRes.string.stop_lines_header_all)
        else -> stringResource(StopRes.string.stop_lines_header_count, state.rows.size)
    }
    val firstArrivesLabels = watch?.orderedLines.orEmpty().associate { line ->
        line.lineId to stringResource(StopRes.string.stop_first_arrives, line.lineName)
    }

    return remember(
        state.platformLabels,
        state.selectedStopIndex,
        state.rows,
        state.selecting,
        state.selectedLineKeys,
        state.sortByArrival,
        state.showTransitCodeButton,
        state.transferText,
        watch,
        originRegistry,
        addLineLabel,
        addLineChipLabel,
        boardedKicker,
        onBoardBadge,
        autoBoardStatusLabel,
        transitCodeLabel,
        noLinesBadge,
        noLinesText,
        longClickLabel,
        disabledSelectHint,
        favLabel,
        unfavLabel,
        linesHeaderLabel,
        firstArrivesLabels,
        onEvent,
    ) {
        val platforms = state.platformLabels.mapIndexed { index, label ->
            StopPlatformModel(
                label = label,
                selected = state.selectedStopIndex == index,
                onClick = { onEvent(StopDetailEvent.SelectPlatform(index)) },
            )
        }
        val watchModel = watch?.let { activeWatch ->
            StopWatchModel(
                isOnBoard = activeWatch.isOnBoard,
                onBoardBadge = onBoardBadge,
                boardedKicker = boardedKicker,
                boardedTitle = activeWatch.boardedTitle,
                boardedDetail = activeWatch.boardedDetail,
                lineCount = activeWatch.lineCount,
                addLineLabel = addLineLabel,
                addLineChipLabel = addLineChipLabel,
                autoBoardStatusLabel = autoBoardStatusLabel,
                showTransitCodeButton = state.showTransitCodeButton,
                transitCodeLabel = transitCodeLabel,
                orderedLines = activeWatch.orderedLines.map { line ->
                    val openRow = state.rows.firstOrNull { it.lineId == line.lineId && it.lineId.isNotBlank() }
                    StopWatchLineModel(
                        lineId = line.lineId,
                        lineName = line.lineName,
                        endStop = line.endStop,
                        arrival = line.arrival,
                        plate = line.plate,
                        detail = line.detail.ifBlank { line.arrival.detail },
                        stopsAway = line.stopsAway,
                        firstArrivesLabel = firstArrivesLabels[line.lineId].orEmpty(),
                        onOpen = openRow?.let { row -> { onEvent(StopDetailEvent.OpenLine(row)) } },
                    )
                },
                onAddLine = { onEvent(StopDetailEvent.AddLine) },
                onOpenTransitCode = { onEvent(StopDetailEvent.OpenTransitCode) },
            )
        }
        val rowModels = state.rows.map { row ->
            val sharedKey = row.lineId.takeIf { originRegistry?.denseListsEnabled == true && it.isNotBlank() }?.let { lineId ->
                TrackrSharedKey.LineBadge(
                    origin = SharedOrigin.StopDetail,
                    cityId = "",
                    lineId = lineId,
                    stopId = row.stopId,
                    instanceKey = row.key,
                )
            }
            val onClick: (() -> Unit)? = when {
                state.selecting -> if (row.selectable) ({ onEvent(StopDetailEvent.ToggleLine(row.key)) }) else null
                row.lineId.isNotBlank() -> ({ onEvent(StopDetailEvent.OpenLine(row, sharedKey)) })
                else -> null
            }
            val onLongClick: (() -> Unit)? = if (state.selecting) {
                null
            } else {
                ({ onEvent(StopDetailEvent.StartSelectingWith(row.key)) })
            }
            StopLineItemModel(
                row = row,
                selecting = state.selecting,
                checked = row.key in state.selectedLineKeys,
                sharedKey = sharedKey,
                longClickLabel = longClickLabel,
                disabledSelectHint = disabledSelectHint,
                favoriteContentDescription = if (row.isFavorite) unfavLabel else favLabel,
                onClick = onClick,
                onLongClick = onLongClick,
                onCheckedChange = if (row.selectable) ({ onEvent(StopDetailEvent.ToggleLine(row.key)) }) else null,
                onToggleFavorite = { onEvent(StopDetailEvent.ToggleFavorite(row.key)) },
            )
        }
        StopBoardModel(
            platforms = platforms,
            watch = watchModel,
            linesHeader = if (state.rows.isNotEmpty()) {
                StopLinesHeaderModel(
                    selecting = state.selecting,
                    underWatch = underWatch,
                    headerLabel = linesHeaderLabel,
                    showSort = state.rows.size > 1,
                    sortByArrival = state.sortByArrival,
                    onSortChange = { onEvent(StopDetailEvent.SetSortByArrival(it)) },
                )
            } else null,
            rows = rowModels,
            emptyBadgeLabel = noLinesBadge,
            emptyText = noLinesText,
            transferText = if (state.selecting) null else state.transferText,
        )
    }
}

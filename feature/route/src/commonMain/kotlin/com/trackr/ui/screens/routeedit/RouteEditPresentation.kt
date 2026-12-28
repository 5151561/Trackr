package com.trackr.ui.screens.routeedit

import androidx.compose.runtime.Composable
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.group_none
import com.trackr.core.model.GroupColor
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_edit_action_change
import com.trackr.feature.route.resources.route_edit_action_modify
import com.trackr.feature.route.resources.route_edit_action_pick
import com.trackr.feature.route.resources.route_edit_add_transfer_leg
import com.trackr.feature.route.resources.route_edit_adjust_lines
import com.trackr.feature.route.resources.route_edit_alight_label
import com.trackr.feature.route.resources.route_edit_alight_optional_label
import com.trackr.feature.route.resources.route_edit_alight_pick
import com.trackr.feature.route.resources.route_edit_alight_transfer_label
import com.trackr.feature.route.resources.route_edit_alight_unset
import com.trackr.feature.route.resources.route_edit_board_label
import com.trackr.feature.route.resources.route_edit_board_pick
import com.trackr.feature.route.resources.route_edit_board_unset
import com.trackr.feature.route.resources.route_edit_candidates_count
import com.trackr.feature.route.resources.route_edit_candidates_label
import com.trackr.feature.route.resources.route_edit_clear
import com.trackr.feature.route.resources.route_edit_group_label
import com.trackr.feature.route.resources.route_edit_leg_transfer
import com.trackr.feature.route.resources.route_edit_line_direction
import com.trackr.feature.route.resources.route_edit_lines_unset
import com.trackr.feature.route.resources.route_edit_move_down
import com.trackr.feature.route.resources.route_edit_move_up
import com.trackr.feature.route.resources.route_edit_name_kicker_label
import com.trackr.feature.route.resources.route_edit_name_label
import com.trackr.feature.route.resources.route_edit_name_placeholder
import com.trackr.feature.route.resources.route_edit_pick_board_first
import com.trackr.feature.route.resources.route_edit_pick_lines
import com.trackr.feature.route.resources.route_edit_remove_leg
import com.trackr.feature.route.resources.route_edit_remove_line
import com.trackr.feature.route.resources.route_edit_reverse
import com.trackr.feature.route.resources.route_edit_reversing
import com.trackr.feature.route.resources.route_leg_n
import org.jetbrains.compose.resources.stringResource

/** 路线编辑器的纯展示模型（业务判断与文案只计算一次，Classic / Bento 共用）。 */
internal data class RouteEditorModel(
    val routeName: String,
    val routeNameLabel: String,
    val routeNameBentoLabel: String,
    val routeNamePlaceholder: String,
    val clearNameDescription: String,
    val groupSectionBentoLabel: String,
    val hasCustomGroups: Boolean,
    val groups: List<RouteEditGroupChipModel>,
    val legs: List<RouteEditLegModel>,
    val inlineAddLeg: RouteEditInlineAddModel?,
    val onUpdateName: (String) -> Unit,
    val onClearName: () -> Unit,
)

internal data class RouteEditGroupChipModel(
    val id: String?,
    val name: String,
    val selected: Boolean,
    val color: GroupColor?,
    val onClick: () -> Unit,
)

internal data class RouteEditInlineAddModel(
    val label: String,
    val onClick: () -> Unit,
)

internal data class RouteEditFieldModel(
    val label: String,
    val bentoLabel: String,
    val value: String,
    val bentoValue: String,
    val isPlaceholder: Boolean,
    val actionLabel: String,
    val enabled: Boolean,
    val tag: String,
    val onClick: () -> Unit,
)

internal data class RouteEditCandidateLineModel(
    val lineId: String,
    val lineName: String,
    val chipLabel: String,
    val removeDescription: String,
    val onRemove: () -> Unit,
)

internal data class RouteEditLegModel(
    val key: String,
    val index: Int,
    val legNumber: Int,
    val legCode: String,
    val isFirst: Boolean,
    val isLast: Boolean,
    val isReversing: Boolean,
    val classicHeaderTitle: String,
    val bentoRoleLabel: String,
    val reverseLabel: String,
    val reverseEnabled: Boolean,
    val showBentoReverse: Boolean,
    val moveUpLabel: String,
    val moveDownLabel: String,
    val removeLegDescription: String,
    val onMoveUp: (() -> Unit)?,
    val onMoveDown: (() -> Unit)?,
    val onRemoveLeg: (() -> Unit)?,
    val boardStop: RouteEditFieldModel,
    val candidatesTitle: String,
    val pickLinesLabel: String,
    val pickLinesBentoLabel: String,
    val pickLinesEnabled: Boolean,
    val showBentoPickLines: Boolean,
    val linesEmptyHint: String,
    val bentoLinesEmptyHint: String,
    val candidateLines: List<RouteEditCandidateLineModel>,
    val alightStop: RouteEditFieldModel,
    val onReverseDirection: (() -> Unit)?,
    val onPickLines: () -> Unit,
)

@Composable
internal fun rememberRouteEditorModel(
    state: RouteEditUiState,
    inlineAdd: Boolean,
    onEvent: (RouteEditEvent) -> Unit,
): RouteEditorModel {
    val noGroupLabel = stringResource(Res.string.group_none)
    val nameLabel = stringResource(RouteRes.string.route_edit_name_label)
    val nameKickerLabel = stringResource(RouteRes.string.route_edit_name_kicker_label)
    val namePlaceholder = stringResource(RouteRes.string.route_edit_name_placeholder)
    val clearLabel = stringResource(RouteRes.string.route_edit_clear)
    val groupLabel = stringResource(RouteRes.string.route_edit_group_label)
    val transferLabel = stringResource(RouteRes.string.route_edit_leg_transfer)
    val moveUpLabel = stringResource(RouteRes.string.route_edit_move_up)
    val moveDownLabel = stringResource(RouteRes.string.route_edit_move_down)
    val removeLegDesc = stringResource(RouteRes.string.route_edit_remove_leg)
    val boardLabel = stringResource(RouteRes.string.route_edit_board_label)
    val boardUnset = stringResource(RouteRes.string.route_edit_board_unset)
    val boardPick = stringResource(RouteRes.string.route_edit_board_pick)
    val actionPick = stringResource(RouteRes.string.route_edit_action_pick)
    val actionChange = stringResource(RouteRes.string.route_edit_action_change)
    val actionModify = stringResource(RouteRes.string.route_edit_action_modify)
    val candidatesPlain = stringResource(RouteRes.string.route_edit_candidates_label)
    val reversingLabel = stringResource(RouteRes.string.route_edit_reversing)
    val reverseLabel = stringResource(RouteRes.string.route_edit_reverse)
    val pickLinesLabel = stringResource(RouteRes.string.route_edit_pick_lines)
    val adjustLinesLabel = stringResource(RouteRes.string.route_edit_adjust_lines)
    val pickBoardFirst = stringResource(RouteRes.string.route_edit_pick_board_first)
    val linesUnset = stringResource(RouteRes.string.route_edit_lines_unset)
    val alightPlain = stringResource(RouteRes.string.route_edit_alight_label)
    val alightTransfer = stringResource(RouteRes.string.route_edit_alight_transfer_label)
    val alightOptional = stringResource(RouteRes.string.route_edit_alight_optional_label)
    val alightUnset = stringResource(RouteRes.string.route_edit_alight_unset)
    val alightPick = stringResource(RouteRes.string.route_edit_alight_pick)

    val groups = buildList {
        add(
            RouteEditGroupChipModel(
                id = null,
                name = noGroupLabel,
                selected = state.selectedFavoriteGroupId == null,
                color = null,
                onClick = { onEvent(RouteEditEvent.SelectFavoriteGroup(null)) },
            )
        )
        state.favoriteGroups.forEach { fg ->
            add(
                RouteEditGroupChipModel(
                    id = fg.id,
                    name = fg.name,
                    selected = state.selectedFavoriteGroupId == fg.id,
                    color = fg.color,
                    onClick = { onEvent(RouteEditEvent.SelectFavoriteGroup(fg.id)) },
                )
            )
        }
    }

    val totalLegs = state.legs.size
    val legModels = state.legs.mapIndexed { index, leg ->
        val isLast = index == totalLegs - 1
        val isReversing = index == state.reversingLegIndex
        val hasBoard = leg.fromStop != null
        val hasLines = leg.candidateLines.isNotEmpty()
        val hasAlight = leg.toStop != null

        val candidateModels = leg.candidateLines.map { candidate ->
            val chipLabel = if (candidate.endStopName.isNotBlank()) {
                stringResource(RouteRes.string.route_edit_line_direction, candidate.lineName, candidate.endStopName)
            } else {
                candidate.lineName
            }
            RouteEditCandidateLineModel(
                lineId = candidate.lineId,
                lineName = candidate.lineName,
                chipLabel = chipLabel,
                removeDescription = stringResource(RouteRes.string.route_edit_remove_line, candidate.lineName),
                onRemove = { onEvent(RouteEditEvent.RemoveCandidateLine(index, candidate.lineId)) },
            )
        }

        RouteEditLegModel(
            key = leg.key,
            index = index,
            legNumber = index + 1,
            legCode = "LEG ${(index + 1).toString().padStart(2, '0')}",
            isFirst = index == 0,
            isLast = isLast,
            isReversing = isReversing,
            classicHeaderTitle = stringResource(RouteRes.string.route_leg_n, index + 1),
            bentoRoleLabel = when {
                isReversing -> reversingLabel
                index > 0 -> "TRANSFER · $transferLabel"
                else -> "${leg.candidateLines.size} CANDIDATE LINES"
            },
            reverseLabel = if (isReversing) reversingLabel else reverseLabel,
            reverseEnabled = !isReversing,
            showBentoReverse = hasLines && !isReversing,
            moveUpLabel = moveUpLabel,
            moveDownLabel = moveDownLabel,
            removeLegDescription = removeLegDesc,
            onMoveUp = if (index > 0) { { onEvent(RouteEditEvent.MoveLegUp(index)) } } else null,
            onMoveDown = if (!isLast) { { onEvent(RouteEditEvent.MoveLegDown(index)) } } else null,
            onRemoveLeg = if (totalLegs > 1) { { onEvent(RouteEditEvent.RemoveLeg(index)) } } else null,
            boardStop = RouteEditFieldModel(
                label = boardLabel,
                bentoLabel = "BOARDING · $boardLabel",
                value = leg.fromStop?.name ?: boardUnset,
                bentoValue = leg.fromStop?.name ?: boardPick,
                isPlaceholder = !hasBoard,
                actionLabel = if (!hasBoard) actionPick else actionChange,
                enabled = true,
                tag = "btn_pick_board_$index",
                onClick = { onEvent(RouteEditEvent.OpenStopPicker(index)) },
            ),
            candidatesTitle = if (leg.candidateLines.size > 1) {
                stringResource(RouteRes.string.route_edit_candidates_count, leg.candidateLines.size)
            } else {
                candidatesPlain
            },
            pickLinesLabel = if (!hasLines) pickLinesLabel else adjustLinesLabel,
            pickLinesBentoLabel = "+ $pickLinesLabel",
            pickLinesEnabled = hasBoard && !isReversing,
            showBentoPickLines = hasBoard && !isReversing,
            linesEmptyHint = if (!hasBoard) pickBoardFirst else linesUnset,
            bentoLinesEmptyHint = if (isReversing) reversingLabel else pickBoardFirst,
            candidateLines = candidateModels,
            alightStop = RouteEditFieldModel(
                label = if (isLast) alightPlain else alightTransfer,
                bentoLabel = "ALIGHT · " + if (isLast) alightOptional else alightTransfer,
                value = when {
                    hasAlight -> leg.toStop.name
                    isLast -> alightUnset
                    else -> alightPick
                },
                bentoValue = leg.toStop?.name ?: alightPick,
                isPlaceholder = !hasAlight,
                actionLabel = if (!hasAlight) actionPick else actionModify,
                enabled = hasLines,
                tag = "btn_pick_alight_$index",
                onClick = { onEvent(RouteEditEvent.OpenAlightPicker(index)) },
            ),
            onReverseDirection = if (hasLines) { { onEvent(RouteEditEvent.ReverseLegDirection(index)) } } else null,
            onPickLines = { onEvent(RouteEditEvent.OpenLinePicker(index)) },
        )
    }

    val inlineAddModel = if (inlineAdd) {
        RouteEditInlineAddModel(
            label = "+ ADD TRANSFER LEG · " + stringResource(RouteRes.string.route_edit_add_transfer_leg),
            onClick = { onEvent(RouteEditEvent.AddLeg) },
        )
    } else {
        null
    }

    return RouteEditorModel(
        routeName = state.routeName,
        routeNameLabel = nameLabel,
        routeNameBentoLabel = "ROUTE NAME · $nameKickerLabel",
        routeNamePlaceholder = namePlaceholder,
        clearNameDescription = clearLabel,
        groupSectionBentoLabel = "FAVORITE GROUP · $groupLabel",
        hasCustomGroups = state.favoriteGroups.isNotEmpty(),
        groups = groups,
        legs = legModels,
        inlineAddLeg = inlineAddModel,
        onUpdateName = { onEvent(RouteEditEvent.UpdateName(it)) },
        onClearName = { onEvent(RouteEditEvent.UpdateName("")) },
    )
}

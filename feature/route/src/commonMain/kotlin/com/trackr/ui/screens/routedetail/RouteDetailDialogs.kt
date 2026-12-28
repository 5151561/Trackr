package com.trackr.ui.screens.routedetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_add
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.group_none
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.TransitGroup
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_detail_add_line_confirm_count
import com.trackr.feature.route.resources.route_detail_add_line_detected_header
import com.trackr.feature.route.resources.route_detail_add_line_detecting
import com.trackr.feature.route.resources.route_detail_add_line_empty
import com.trackr.feature.route.resources.route_detail_add_line_manual_hint
import com.trackr.feature.route.resources.route_detail_add_line_title
import com.trackr.feature.route.resources.route_detail_add_line_watch_empty
import com.trackr.feature.route.resources.route_detail_add_line_watch_header
import com.trackr.feature.route.resources.route_detail_board_at
import com.trackr.feature.route.resources.route_detail_pick_alight_empty
import com.trackr.feature.route.resources.route_detail_pick_alight_loading
import com.trackr.feature.route.resources.route_detail_pick_alight_stop_order
import com.trackr.feature.route.resources.route_detail_pick_alight_title
import com.trackr.feature.route.resources.route_detail_pick_group
import com.trackr.feature.route.resources.route_detail_save_name
import com.trackr.feature.route.resources.route_detail_save_title
import com.trackr.feature.route.resources.route_selected
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 添加候选线：自动检测同起终点可直达线路供勾选，同时保留手动输入 */
@Composable
internal fun AddLineDialog(
    state: AddLinePickerState,
    onToggleSuggestion: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (selectedCandidates: List<CandidateLine>, manualLineName: String) -> Unit
) {
    var manualName by remember(state.groupId, state.legIndex) { mutableStateOf("") }
    val selectedCandidates = remember(state.suggestions, state.selectedLineIds) {
        state.suggestions
            .filter { it.candidate.lineId in state.selectedLineIds }
            .map { it.candidate }
    }
    val totalToAdd = selectedCandidates.size + if (manualName.isNotBlank()) 1 else 0
    val hasToStop = state.toStopName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(RouteRes.string.route_detail_add_line_title, state.legIndex + 1))
                if (state.fromStopName.isNotBlank()) {
                    val subtitle = if (hasToStop) {
                        "${state.fromStopName} → ${state.toStopName}"
                    } else {
                        stringResource(RouteRes.string.route_detail_board_at, state.fromStopName)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    state.isLoading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("add_line_detecting"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(RouteRes.string.route_detail_add_line_detecting),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    state.suggestions.isNotEmpty() -> {
                        Text(
                            text = if (hasToStop) {
                                stringResource(RouteRes.string.route_detail_add_line_detected_header)
                            } else {
                                stringResource(RouteRes.string.route_detail_add_line_watch_header)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .testTag("list_suggested_lines")
                        ) {
                            items(
                                items = state.suggestions,
                                key = { it.candidate.lineId },
                                contentType = { "suggested_line_row" }
                            ) { suggestion ->
                                val checked = suggestion.candidate.lineId in state.selectedLineIds
                                val detailParts = buildList {
                                    if (suggestion.directionEndStop.isNotBlank()) {
                                        add("往 ${suggestion.directionEndStop}")
                                    }
                                    if (suggestion.rideStops > 0) {
                                        add("坐 ${suggestion.rideStops} 站")
                                    }
                                }.joinToString(" · ")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleSuggestion(suggestion.candidate.lineId) }
                                        .padding(vertical = 4.dp)
                                        .testTag("suggested_line_${suggestion.candidate.lineId}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onToggleSuggestion(suggestion.candidate.lineId) }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = suggestion.candidate.lineName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (detailParts.isNotBlank()) {
                                            Text(
                                                text = detailParts,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = state.error ?: if (hasToStop) {
                                stringResource(RouteRes.string.route_detail_add_line_empty)
                            } else {
                                stringResource(RouteRes.string.route_detail_add_line_watch_empty)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("add_line_empty_hint")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                OutlinedTextField(
                    value = manualName,
                    onValueChange = { manualName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(RouteRes.string.route_detail_add_line_manual_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_add_line")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedCandidates, manualName.trim()) },
                enabled = totalToAdd > 0,
                modifier = Modifier.testTag("btn_confirm_add_line")
            ) {
                Text(
                    text = if (totalToAdd > 1) {
                        stringResource(RouteRes.string.route_detail_add_line_confirm_count, totalToAdd)
                    } else {
                        stringResource(Res.string.action_add)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}

@Composable
internal fun GroupPickerDialog(
    title: String,
    groups: List<FavoriteGroup>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                PickerRow(label = stringResource(Res.string.group_none), selected = selectedId == null) { onPick(null) }
                groups.forEach { group ->
                    PickerRow(label = group.name, selected = selectedId == group.id) { onPick(group.id) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } }
    )
}

@Composable
private fun PickerRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_check),
                contentDescription = stringResource(RouteRes.string.route_selected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 收藏临时方案：只问名字和分组 */
@Composable
internal fun SaveRouteDialog(
    group: TransitGroup,
    favoriteGroups: List<FavoriteGroup>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?) -> Unit
) {
    var name by remember(group.name) { mutableStateOf(group.name) }
    var favoriteGroupId by remember { mutableStateOf(group.customGroupId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(RouteRes.string.route_detail_save_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(RouteRes.string.route_detail_save_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(RouteRes.string.route_detail_pick_group),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Column {
                    PickerRow(label = stringResource(Res.string.group_none), selected = favoriteGroupId == null) { favoriteGroupId = null }
                    favoriteGroups.forEach { group ->
                        PickerRow(label = group.name, selected = favoriteGroupId == group.id) {
                            favoriteGroupId = group.id
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), favoriteGroupId) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("btn_confirm_save_route")
            ) {
                Text(stringResource(Res.string.action_favorite))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}

/** 修改某一程的下车站（issue #63）：列出当前线路上车站之后的全部途经站 */
@Composable
internal fun AlightStopPickerDialog(
    state: AlightStopPickerState,
    onDismiss: () -> Unit,
    onPick: (BusStop) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(RouteRes.string.route_detail_pick_alight_title, state.legIndex + 1))
                if (state.lineName.isNotBlank()) {
                    Text(
                        text = state.lineName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            when {
                state.isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(RouteRes.string.route_detail_pick_alight_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                state.stops.isEmpty() -> {
                    Text(
                        text = state.error ?: stringResource(RouteRes.string.route_detail_pick_alight_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .testTag("list_alight_stops")
                    ) {
                        items(
                            items = state.stops,
                            key = { "${it.order}_${it.stopId}_${it.name}" },
                            contentType = { "alight_stop_row" }
                        ) { stop ->
                            val selected = (state.currentStopOrder > 0 && stop.order == state.currentStopOrder) ||
                                stop.name == state.currentStopName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(stop) }
                                    .heightIn(min = 48.dp)
                                    .padding(vertical = 4.dp)
                                    .testTag("alight_stop_${stop.order}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(RouteRes.string.route_detail_pick_alight_stop_order, stop.order),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stop.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = vectorResource(Res.drawable.ic_check),
                                        contentDescription = stringResource(RouteRes.string.route_selected),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}

@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.routedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.trackr.core.designsystem.component.TrackrBottomActionBar
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.dashboard.DashButton
import com.trackr.core.designsystem.component.dashboard.DashFooter
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashTop
import com.trackr.core.designsystem.resources.Res
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.monoLabel
import com.trackr.ui.components.message.HostMessage
import com.trackr.ui.components.message.UserMessageHost
import com.trackr.core.designsystem.resources.action_add
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_boarded
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.action_delete
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.resources.action_end_tracking
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.action_save
import com.trackr.core.designsystem.resources.action_start_tracking
import com.trackr.core.designsystem.resources.group_none
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_bus
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_more
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_walk
import com.trackr.core.designsystem.resources.ic_warning
import com.trackr.core.designsystem.resources.more_actions
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CandidateLineRealtimeInfo
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.GroupTrackingSessionState
import com.trackr.core.model.LegPhase
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.feature.route.toLineDetailKey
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
import com.trackr.feature.route.resources.route_detail_change_alight_stop
import com.trackr.feature.route.resources.route_detail_change_group
import com.trackr.feature.route.resources.route_detail_connecting
import com.trackr.feature.route.resources.route_detail_delete
import com.trackr.feature.route.resources.route_detail_delete_body
import com.trackr.feature.route.resources.route_detail_delete_title
import com.trackr.feature.route.resources.route_detail_gone
import com.trackr.feature.route.resources.route_detail_leg_tracking
import com.trackr.feature.route.resources.route_detail_line_detail
import com.trackr.feature.route.resources.route_detail_more_lines
import com.trackr.feature.route.resources.route_detail_name
import com.trackr.feature.route.resources.route_detail_next_leg
import com.trackr.feature.route.resources.route_detail_no_candidates
import com.trackr.feature.route.resources.route_detail_no_realtime
import com.trackr.feature.route.resources.route_detail_pick_alight_empty
import com.trackr.feature.route.resources.route_detail_pick_alight_loading
import com.trackr.feature.route.resources.route_detail_pick_alight_stop_order
import com.trackr.feature.route.resources.route_detail_pick_alight_title
import com.trackr.feature.route.resources.route_detail_pick_group
import com.trackr.feature.route.resources.route_detail_reminder
import com.trackr.feature.route.resources.route_detail_rename
import com.trackr.feature.route.resources.route_detail_reverse
import com.trackr.feature.route.resources.route_detail_save_name
import com.trackr.feature.route.resources.route_detail_save_title
import com.trackr.feature.route.resources.route_detail_stops_to
import com.trackr.feature.route.resources.route_detail_title
import com.trackr.feature.route.resources.route_detail_waiting
import com.trackr.feature.route.resources.route_detail_walk_to
import com.trackr.feature.route.resources.route_detail_watch_ride
import com.trackr.feature.route.resources.route_minutes
import com.trackr.feature.route.resources.route_selected
import com.trackr.feature.route.resources.route_unselected
import com.trackr.ui.components.ReminderDialogTarget
import com.trackr.ui.components.ScheduledReminderDialog
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 路线详情页的动作（页面无状态，Route 翻译成 ViewModel 调用与导航） */
sealed interface RouteDetailEvent {
    data object Back : RouteDetailEvent
    data object StartTracking : RouteDetailEvent
    data object ConfirmBoarded : RouteDetailEvent
    data object NextLeg : RouteDetailEvent
    data object StopTracking : RouteDetailEvent
    data class SelectLine(val legIndex: Int, val lineId: String) : RouteDetailEvent
    data class OpenAddLinePicker(val legIndex: Int) : RouteDetailEvent
    data class ToggleSuggestedLine(val lineId: String) : RouteDetailEvent
    data class AddSuggestedLines(val legIndex: Int, val candidates: List<CandidateLine>) : RouteDetailEvent
    data object DismissAddLinePicker : RouteDetailEvent
    data class AddLine(val legIndex: Int, val lineName: String) : RouteDetailEvent
    data class OpenAlightStopPicker(val legIndex: Int) : RouteDetailEvent
    data class SelectAlightStop(val legIndex: Int, val stop: BusStop) : RouteDetailEvent
    data object DismissAlightStopPicker : RouteDetailEvent
    data class OpenLine(val candidate: CandidateLine) : RouteDetailEvent
    data class SaveTemporary(val name: String, val favoriteGroupId: String?) : RouteDetailEvent
    data object CreateReverse : RouteDetailEvent
    data object Delete : RouteDetailEvent
    data class Rename(val name: String) : RouteDetailEvent
    data class MoveToGroup(val favoriteGroupId: String?) : RouteDetailEvent
    data object EditRoute : RouteDetailEvent
    data class OpenChooseBoardedBus(val sessionId: String) : RouteDetailEvent
    data class SaveReminder(
        val hour: Int,
        val minute: Int,
        val daysOfWeek: Set<Int>,
        val autoStartTracking: Boolean,
        val endHour: Int? = null,
        val endMinute: Int? = null
    ) : RouteDetailEvent
}

/**
 * 路线详情（v3 第 22 步）：每程的候选线都列出来，勾上的线一起等；追踪中显示这一程的实时状态。
 * 底部主按钮跟着追踪阶段变：开始追踪 → 我上车了 → 下一程 → 结束。
 */
@Composable
fun RouteDetailScreen(
    group: TransitGroup?,
    activeSession: GroupTrackingSessionState?,
    realtimeSummaries: Map<String, String>,
    candidateRealtimeMap: Map<String, CandidateLineRealtimeInfo>,
    selectedLineKeys: Map<String, String>,
    favoriteGroups: List<FavoriteGroup>,
    message: String?,
    onMessageShown: () -> Unit,
    onEvent: (RouteDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    alightStopPicker: AlightStopPickerState? = null,
    addLinePicker: AddLinePickerState? = null,
    supportsAutoStartReminders: Boolean = true,
    selectedLineIdsByLeg: Map<String, Set<String>> = emptyMap(),
    boardChoiceSessionId: String? = null
) {
    var showMore by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showMoveGroup by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }

    val isWatchRoute = group != null && WatchTogetherRoute.isWatchRoute(group)
    val session = activeSession?.takeIf { it.groupId == group?.id && !it.isCompleted }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            UserMessageHost(
                message = message?.let { HostMessage(key = it, text = it) },
                onResult = { _, _ -> onMessageShown() }
            )
        },
        topBar = {
            TrackrTheme.kit.topBar.Render(bento = {
                DashTop(
                    title = group?.name ?: stringResource(RouteRes.string.route_detail_title),
                    subtitle = group?.let { routeDetailDashboardSubtitle(it) }.orEmpty(),
                    back = { onEvent(RouteDetailEvent.Back) }
                ) {
                    if (group != null && !group.isTemporary) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(role = Role.Button) { showReminder = true }
                                .testTag("btn_route_reminder"),
                            contentAlignment = Alignment.Center
                        ) {
                            TrackrTheme.icons.Timer(
                                contentDescription = stringResource(RouteRes.string.route_detail_reminder),
                                size = 20.dp
                            )
                        }
                        Box {
                            DashIcon(
                                icon = Res.drawable.ic_more,
                                label = stringResource(Res.string.more_actions),
                                onClick = { showMore = true }
                            )
                            DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                                DropdownMenuItem(
                                    text = { Text("编辑路线") },
                                    onClick = { showMore = false; onEvent(RouteDetailEvent.EditRoute) }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(RouteRes.string.route_detail_rename)) },
                                    onClick = { showMore = false; showRename = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(RouteRes.string.route_detail_change_group)) },
                                    onClick = { showMore = false; showMoveGroup = true }
                                )
                                if (!isWatchRoute) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(RouteRes.string.route_detail_reverse)) },
                                        onClick = { showMore = false; onEvent(RouteDetailEvent.CreateReverse) }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(RouteRes.string.route_detail_delete), color = MaterialTheme.colorScheme.error) },
                                    onClick = { showMore = false; showDelete = true }
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.width(44.dp))
                    }
                }
            }, classic = {
                TopAppBar(
                    title = {
                        Text(
                            text = group?.name ?: stringResource(RouteRes.string.route_detail_title),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { onEvent(RouteDetailEvent.Back) }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_back),
                                contentDescription = stringResource(Res.string.action_back)
                            )
                        }
                    },
                    actions = {
                        if (group != null && !group.isTemporary) {
                            IconButton(
                                onClick = { showReminder = true },
                                modifier = Modifier.testTag("btn_route_reminder")
                            ) {
                                TrackrTheme.icons.Timer(
                                    contentDescription = stringResource(RouteRes.string.route_detail_reminder)
                                )
                            }
                            Box {
                                IconButton(onClick = { showMore = true }) {
                                    Icon(
                                        imageVector = vectorResource(Res.drawable.ic_more),
                                        contentDescription = stringResource(Res.string.more_actions)
                                    )
                                }
                                DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                                    DropdownMenuItem(
                                        text = { Text("编辑路线") },
                                        onClick = { showMore = false; onEvent(RouteDetailEvent.EditRoute) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(RouteRes.string.route_detail_rename)) },
                                        onClick = { showMore = false; showRename = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(RouteRes.string.route_detail_change_group)) },
                                        onClick = { showMore = false; showMoveGroup = true }
                                    )
                                    if (!isWatchRoute) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(RouteRes.string.route_detail_reverse)) },
                                            onClick = { showMore = false; onEvent(RouteDetailEvent.CreateReverse) }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(RouteRes.string.route_detail_delete), color = MaterialTheme.colorScheme.error) },
                                        onClick = { showMore = false; showDelete = true }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            })
        },
        bottomBar = {
            if (group != null) {
                TrackrTheme.kit.actionBar.Render(bento = {
                    DashBottomBar(
                        group = group,
                        session = session,
                        onEvent = onEvent,
                        onSave = { showSave = true }
                    )
                }, classic = {
                    BottomBar(
                        group = group,
                        session = session,
                        onEvent = onEvent,
                        onSave = { showSave = true }
                    )
                })
            }
        }
    ) { innerPadding ->
        if (group == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(RouteRes.string.route_detail_gone),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        TrackrTheme.kit.routeLegs.Render(bento = {
            RouteDetailDashboard(
                group = group,
                session = session,
                realtimeSummaries = realtimeSummaries,
                candidateRealtimeMap = candidateRealtimeMap,
                selectedLineKeys = selectedLineKeys,
                selectedLineIdsByLeg = selectedLineIdsByLeg,
                boardChoiceSessionId = boardChoiceSessionId,
                padding = innerPadding,
                onEvent = onEvent
            )
        }, classic = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "meta", contentType = "route_meta") {
                    Text(
                        text = metaText(group),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                if (session != null) {
                    item(key = "tracking", contentType = "route_tracking") {
                        TrackingCard(
                            session = session,
                            boardChoiceSessionId = boardChoiceSessionId,
                            onChooseBoardedBus = { sid -> onEvent(RouteDetailEvent.OpenChooseBoardedBus(sid)) }
                        )
                    }
                }

                group.legs.forEachIndexed { index, leg ->
                    item(key = "leg_${leg.legIndex}", contentType = "route_leg") {
                        val legKey = "${group.id}_${leg.legIndex}"
                        LegBlock(
                            group = group,
                            leg = leg,
                            index = index,
                            isWatchLeg = WatchTogetherRoute.isWatchLeg(leg),
                            selectedLineId = selectedLineKeys[legKey],
                            selectedLineIds = selectedLineIdsByLeg[legKey],
                            infoOf = { candidate ->
                                candidateRealtimeMap["${group.id}_${leg.legIndex}_${candidate.lineId}"]
                                    ?: candidateRealtimeMap["${candidate.lineId}_${candidate.toStopOrder}"]
                            },
                            fallbackEtaOf = { candidate ->
                                realtimeSummaries["${candidate.lineId}_${candidate.toStopOrder}"]
                            },
                            onSelect = { lineId -> onEvent(RouteDetailEvent.SelectLine(leg.legIndex, lineId)) },
                            onAdd = { onEvent(RouteDetailEvent.OpenAddLinePicker(leg.legIndex)) },
                            onChangeAlightStop = { onEvent(RouteDetailEvent.OpenAlightStopPicker(leg.legIndex)) },
                            onOpenLine = { onEvent(RouteDetailEvent.OpenLine(it)) }
                        )
                    }
                    if (index < group.legs.lastIndex) {
                        item(key = "walk_${leg.legIndex}", contentType = "route_walk") {
                            WalkBlock(legs = listOf(leg, group.legs[index + 1]))
                        }
                    }
                }
            }
        })
    }

    if (addLinePicker != null) {
        AddLineDialog(
            state = addLinePicker,
            onToggleSuggestion = { lineId -> onEvent(RouteDetailEvent.ToggleSuggestedLine(lineId)) },
            onDismiss = { onEvent(RouteDetailEvent.DismissAddLinePicker) },
            onConfirm = { selectedCandidates, manualName ->
                if (selectedCandidates.isNotEmpty()) {
                    onEvent(RouteDetailEvent.AddSuggestedLines(addLinePicker.legIndex, selectedCandidates))
                }
                if (manualName.isNotBlank()) {
                    onEvent(RouteDetailEvent.AddLine(addLinePicker.legIndex, manualName))
                }
                onEvent(RouteDetailEvent.DismissAddLinePicker)
            }
        )
    }

    if (showDelete && group != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(RouteRes.string.route_detail_delete_title)) },
            text = { Text(stringResource(RouteRes.string.route_detail_delete_body, group.name)) },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    onEvent(RouteDetailEvent.Delete)
                }) {
                    Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(stringResource(Res.string.action_cancel)) }
            }
        )
    }

    if (showRename && group != null) {
        var name by remember(group.name) { mutableStateOf(group.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(stringResource(RouteRes.string.route_detail_name)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRename = false
                        onEvent(RouteDetailEvent.Rename(name))
                    },
                    enabled = name.isNotBlank()
                ) { Text(stringResource(Res.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text(stringResource(Res.string.action_cancel)) }
            }
        )
    }

    if (showMoveGroup && group != null) {
        GroupPickerDialog(
            title = stringResource(RouteRes.string.route_detail_pick_group),
            groups = favoriteGroups,
            selectedId = group.customGroupId,
            onDismiss = { showMoveGroup = false },
            onPick = { id ->
                showMoveGroup = false
                onEvent(RouteDetailEvent.MoveToGroup(id))
            }
        )
    }

    if (showSave && group != null) {
        SaveRouteDialog(
            group = group,
            favoriteGroups = favoriteGroups,
            onDismiss = { showSave = false },
            onConfirm = { name, favoriteGroupId ->
                showSave = false
                onEvent(RouteDetailEvent.SaveTemporary(name, favoriteGroupId))
            }
        )
    }

    if (showReminder && group != null) {
        val firstLeg = group.legs.firstOrNull()
        val direction = if (isWatchRoute) {
            firstLeg?.candidateLines.orEmpty().joinToString("、") { it.lineName }
                .takeIf { it.isNotBlank() && !group.name.contains(it) }
                .orEmpty()
        } else {
            group.destinationStopName
                .takeIf { it.isNotBlank() && !group.name.contains(it) }
                ?.let { "去往 $it" }
                .orEmpty()
        }
        ScheduledReminderDialog(
            target = ReminderDialogTarget(
                badge = group.name,
                direction = direction,
                stopName = firstLeg?.fromStopName.orEmpty(),
                stopAction = "候车"
            ),
            supportsAutoStart = supportsAutoStartReminders,
            onDismissRequest = { showReminder = false },
            onConfirm = { hour, minute, daysOfWeek, autoStartTracking, endHour, endMinute ->
                showReminder = false
                onEvent(RouteDetailEvent.SaveReminder(hour, minute, daysOfWeek, autoStartTracking, endHour, endMinute))
            }
        )
    }

    if (alightStopPicker != null) {
        AlightStopPickerDialog(
            state = alightStopPicker,
            onDismiss = { onEvent(RouteDetailEvent.DismissAlightStopPicker) },
            onPick = { stop -> onEvent(RouteDetailEvent.SelectAlightStop(alightStopPicker.legIndex, stop)) }
        )
    }
}

/** Dashboard 风格的底部悬浮胶囊操作栏 */
@Composable
private fun DashBottomBar(
    group: TransitGroup,
    session: GroupTrackingSessionState?,
    onEvent: (RouteDetailEvent) -> Unit,
    onSave: () -> Unit
) {
    DashFooter {
        if (session == null) {
            if (group.isTemporary) {
                DashButton(
                    text = stringResource(Res.string.action_favorite),
                    primary = false,
                    dot = false,
                    onClick = onSave
                )
            }
            DashButton(
                text = "START TRACKING · ${stringResource(Res.string.action_start_tracking)}",
                modifier = Modifier.weight(1f),
                onClick = { onEvent(RouteDetailEvent.StartTracking) }
            )
        } else {
            val waiting = session.trackingSessionState?.legPhase != LegPhase.ON_BOARD
            when {
                waiting -> DashButton(
                    text = "I BOARDED · ${stringResource(Res.string.action_boarded)}",
                    modifier = Modifier.weight(1f),
                    onClick = { onEvent(RouteDetailEvent.ConfirmBoarded) }
                )
                session.activeLegIndex < session.totalLegs - 1 -> DashButton(
                    text = stringResource(RouteRes.string.route_detail_next_leg),
                    modifier = Modifier.weight(1f),
                    onClick = { onEvent(RouteDetailEvent.NextLeg) }
                )
                else -> DashButton(
                    text = stringResource(Res.string.action_end_tracking),
                    modifier = Modifier.weight(1f),
                    onClick = { onEvent(RouteDetailEvent.StopTracking) }
                )
            }
            DashButton(
                text = stringResource(Res.string.action_end),
                primary = false,
                dot = false,
                onClick = { onEvent(RouteDetailEvent.StopTracking) }
            )
        }
    }
}

/** 底部操作栏：没追踪时「开始追踪」（临时方案多一个「收藏」）；追踪中按阶段换按钮 */
@Composable
private fun BottomBar(
    group: TransitGroup,
    session: GroupTrackingSessionState?,
    onEvent: (RouteDetailEvent) -> Unit,
    onSave: () -> Unit
) {
    TrackrBottomActionBar {
        if (session == null) {
            if (group.isTemporary) {
                TextButton(onClick = onSave, modifier = Modifier.height(48.dp)) {
                    Text(stringResource(Res.string.action_favorite))
                }
            }
            Button(
                onClick = { onEvent(RouteDetailEvent.StartTracking) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text(stringResource(Res.string.action_start_tracking))
            }
        } else {
            val waiting = session.trackingSessionState?.legPhase != LegPhase.ON_BOARD
            if (waiting) {
                Button(
                    onClick = { onEvent(RouteDetailEvent.ConfirmBoarded) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(stringResource(Res.string.action_boarded))
                }
            } else if (session.activeLegIndex < session.totalLegs - 1) {
                Button(
                    onClick = { onEvent(RouteDetailEvent.NextLeg) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(stringResource(RouteRes.string.route_detail_next_leg))
                }
            } else {
                Button(
                    onClick = { onEvent(RouteDetailEvent.StopTracking) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(stringResource(Res.string.action_end_tracking))
                }
            }
            TextButton(
                onClick = { onEvent(RouteDetailEvent.StopTracking) },
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(Res.string.action_end), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TrackingCard(
    session: GroupTrackingSessionState,
    boardChoiceSessionId: String? = null,
    onChooseBoardedBus: (String) -> Unit = {}
) {
    val surfaceSpec = TrackrTheme.specs.surface
    val inverted = surfaceSpec.useInvertedHeroSurface
    val containerColor = if (inverted) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (inverted) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimaryContainer
    val dotColor = if (inverted) TrackrTheme.colors.inverseAccent else MaterialTheme.colorScheme.primary

    TrackrSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = containerColor,
        contentColor = contentColor,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(RouteRes.string.route_detail_leg_tracking, session.activeLegIndex + 1),
                style = if (inverted) MaterialTheme.typography.monoLabel else MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        val state = session.trackingSessionState
        val etaMinutes = state?.etaSeconds?.takeIf { it > 0 }?.let { (it + 59) / 60 }
        Text(
            text = if (etaMinutes != null) stringResource(RouteRes.string.route_minutes, etaMinutes) else stringResource(RouteRes.string.route_detail_waiting),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
        Text(
            text = state?.statusSummary ?: stringResource(RouteRes.string.route_detail_connecting),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.8f)
        )
        if (state != null && state.stopsRemaining >= 0) {
            Text(
                text = stringResource(RouteRes.string.route_detail_stops_to, state.stopsRemaining, state.boardStopName.ifBlank { state.targetStopName }),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
        }
        if (boardChoiceSessionId != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onChooseBoardedBus(boardChoiceSessionId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("多辆车同时到站，选择上了哪辆")
            }
        }
    }
}

@Composable
private fun LegBlock(
    group: TransitGroup,
    leg: TransitLeg,
    index: Int,
    isWatchLeg: Boolean,
    selectedLineId: String?,
    selectedLineIds: Set<String>? = null,
    infoOf: (CandidateLine) -> CandidateLineRealtimeInfo?,
    fallbackEtaOf: (CandidateLine) -> String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onChangeAlightStop: () -> Unit,
    onOpenLine: (CandidateLine) -> Unit
) {
    TrackrSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row {
            LegMarker(index = index, last = index == group.legs.lastIndex)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(RouteRes.string.route_detail_board_at, leg.fromStopName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (leg.candidateLines.isEmpty()) {
                    Text(
                        text = stringResource(RouteRes.string.route_detail_no_candidates),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                leg.candidateLines.forEach { candidate ->
                    val info = infoOf(candidate)
                    val selected = when {
                        isWatchLeg -> true
                        selectedLineIds != null -> candidate.lineId in selectedLineIds
                        else -> candidate.lineId == selectedLineId
                    }
                    CandidateRow(
                        candidate = candidate,
                        info = info,
                        fallbackEta = fallbackEtaOf(candidate),
                        selected = selected,
                        onClick = { if (isWatchLeg) onOpenLine(candidate) else onSelect(candidate.lineId) },
                        onOpenLine = { onOpenLine(candidate) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier
                        .clickable(onClick = onAdd)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_plus),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(RouteRes.string.route_detail_more_lines),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isWatchLeg) {
                            stringResource(RouteRes.string.route_detail_watch_ride)
                        } else {
                            rideText(leg, selectedLineId)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isWatchLeg && leg.candidateLines.isNotEmpty()) {
                        Text(
                            text = stringResource(RouteRes.string.route_detail_change_alight_stop),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable(onClick = onChangeAlightStop)
                                .padding(start = 8.dp)
                                .testTag("btn_change_alight_${leg.legIndex}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: CandidateLine,
    info: CandidateLineRealtimeInfo?,
    fallbackEta: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onOpenLine: () -> Unit
) {
    val eta = info?.shortChipEta?.takeIf { it.isNotBlank() }
        ?: info?.etaText?.takeIf { it.isNotBlank() }
        ?: fallbackEta
        ?: stringResource(RouteRes.string.route_detail_no_realtime)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_check),
                contentDescription = if (selected) stringResource(RouteRes.string.route_selected) else stringResource(RouteRes.string.route_unselected),
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = candidate.lineName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = eta,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = stringResource(RouteRes.string.route_detail_line_detail),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onOpenLine)
            )
        }
    }
}

@Composable
private fun LegMarker(index: Int, last: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (index == 0) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_bus),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        if (!last) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(28.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}

@Composable
private fun WalkBlock(legs: List<TransitLeg>) {
    val to = legs.getOrNull(1) ?: return
    val meters = to.walkingDistanceMeters
    if (meters <= 0) return
    Row(modifier = Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_walk),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(RouteRes.string.route_detail_walk_to, meters, to.fromStopName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun metaText(group: TransitGroup): String {
    if (WatchTogetherRoute.isWatchRoute(group)) {
        val count = group.legs.single().candidateLines.size
        return "一起等 · $count 条线"
    }
    val walk = group.legs.sumOf { it.walkingDistanceMeters }
    return buildString {
        append("${group.legs.size} 程")
        if (group.legs.size > 1) append(" · 换乘 ${group.legs.size - 1} 次")
        if (walk > 0) append(" · 步行 $walk 米")
        if (group.category.displayName.isNotBlank()) append(" · ${group.category.displayName}")
    }
}

private fun rideText(leg: TransitLeg, selectedLineId: String?): String {
    val line = leg.candidateLines.firstOrNull { it.lineId == selectedLineId } ?: leg.primaryLine
    if (line == null) return "到 ${leg.toStopName} 下车"
    val stops = line.toStopOrder - line.fromStopOrder + 1
    return if (stops > 0) "坐 $stops 站，到 ${leg.toStopName} 下车" else "到 ${leg.toStopName} 下车"
}

/** 添加候选线：自动检测同起终点可直达线路供勾选，同时保留手动输入 */
@Composable
private fun AddLineDialog(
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
private fun GroupPickerDialog(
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

/** 收藏临时方案：只问名字和分组（v3 收藏弹层） */
@Composable
private fun SaveRouteDialog(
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
private fun AlightStopPickerDialog(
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

/**
 * 路线详情 Route：从共享的 [RouteDetailViewModel] 取这条路线和实时状态，把事件翻成 ViewModel 调用 / 导航。
 */
@Composable
fun RouteDetailRoute(
    groupId: String,
    viewModel: RouteDetailViewModel,
    navigator: TrackrNavigator,
    modifier: Modifier = Modifier
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val sessions by viewModel.trackingSessions.collectAsStateWithLifecycle()
    val summaries by viewModel.legRealtimeSummary.collectAsStateWithLifecycle()
    val candidateRealtime by viewModel.candidateRealtimeMap.collectAsStateWithLifecycle()
    val selectedLines by viewModel.selectedLineKeys.collectAsStateWithLifecycle()
    val selectedLinesMulti by viewModel.selectedLineIdsByLeg.collectAsStateWithLifecycle()
    val favoriteGroups by viewModel.favoriteGroups.collectAsStateWithLifecycle()
    val message by viewModel.trackingMessage.collectAsStateWithLifecycle()
    val alightStopPicker by viewModel.alightStopPicker.collectAsStateWithLifecycle()
    val addLinePicker by viewModel.addLinePicker.collectAsStateWithLifecycle()

    val group = groups.firstOrNull { it.id == groupId }
    val session = remember(group, sessions) { viewModel.activeSessionForGroup(group, sessions) }
    val rawSession = remember(group, sessions) { viewModel.activeTrackingSessionForGroup(group, sessions) }
    val boardChoiceSessionId = rawSession?.takeIf { it.boardChoice != null }?.sessionId
    val back = dropUnlessResumed { navigator.popChildPage() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val openLine: (CandidateLine) -> Unit = { candidate ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            navigator.open(candidate.toLineDetailKey())
        }
    }

    RouteDetailScreen(
        group = group,
        activeSession = session,
        realtimeSummaries = summaries,
        candidateRealtimeMap = candidateRealtime,
        selectedLineKeys = selectedLines,
        favoriteGroups = favoriteGroups,
        message = message,
        onMessageShown = { viewModel.clearTrackingMessage() },
        onEvent = { event ->
            when (event) {
                RouteDetailEvent.Back -> back()
                RouteDetailEvent.StartTracking -> group?.let { viewModel.startGroupTracking(it) }
                RouteDetailEvent.ConfirmBoarded -> viewModel.confirmBoarded(group)
                RouteDetailEvent.NextLeg -> viewModel.switchToNextLeg(group)
                RouteDetailEvent.StopTracking -> viewModel.stopGroupTracking(group)
                is RouteDetailEvent.SelectLine -> group?.let {
                    viewModel.toggleCandidateLine(it.id, event.legIndex, event.lineId)
                }
                RouteDetailEvent.EditRoute -> group?.let {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        navigator.open(ScreenKey.RouteEdit(it.id))
                    }
                }
                is RouteDetailEvent.OpenChooseBoardedBus -> {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        navigator.open(ScreenKey.ChooseBoardedBus(event.sessionId))
                    }
                }
                is RouteDetailEvent.OpenAddLinePicker -> group?.let {
                    viewModel.openAddLinePicker(it, event.legIndex)
                }
                is RouteDetailEvent.ToggleSuggestedLine -> viewModel.toggleSuggestedLine(event.lineId)
                is RouteDetailEvent.AddSuggestedLines -> group?.let {
                    viewModel.addCandidateLinesToLeg(it.id, event.legIndex, event.candidates)
                }
                RouteDetailEvent.DismissAddLinePicker -> viewModel.dismissAddLinePicker()
                is RouteDetailEvent.AddLine -> group?.let {
                    val leg = it.legs.getOrNull(event.legIndex)
                    val primary = leg?.primaryLine
                    viewModel.addCandidateLineToLeg(
                        groupId = it.id,
                        legIndex = event.legIndex,
                        candidateLine = CandidateLine(
                            cityId = primary?.cityId ?: "",
                            cityName = primary?.cityName ?: "",
                            lineId = "line_${it.id}_${event.legIndex}_${event.lineName}_${kotlin.random.Random.nextInt(10_000)}",
                            lineName = event.lineName,
                            source = primary?.source ?: com.trackr.core.model.DataSourceType.CUSTOM,
                            direction = primary?.direction ?: 0,
                            fromStopOrder = 0,
                            toStopOrder = 0,
                            startStopName = leg?.fromStopName.orEmpty(),
                            endStopName = leg?.toStopName.orEmpty()
                        )
                    )
                }
                is RouteDetailEvent.OpenAlightStopPicker -> group?.let {
                    viewModel.openAlightStopPicker(it, event.legIndex)
                }
                is RouteDetailEvent.SelectAlightStop -> group?.let {
                    viewModel.updateLegAlightStop(it.id, event.legIndex, event.stop)
                }
                RouteDetailEvent.DismissAlightStopPicker -> viewModel.dismissAlightStopPicker()
                is RouteDetailEvent.OpenLine -> openLine(event.candidate)
                is RouteDetailEvent.SaveTemporary -> group?.let {
                    viewModel.saveTemporaryGroup(it.id, event.name, event.favoriteGroupId)
                }
                RouteDetailEvent.CreateReverse -> group?.let { viewModel.createReverseGroup(it) }
                RouteDetailEvent.Delete -> group?.let {
                    viewModel.deleteGroup(it.id)
                    back()
                }
                is RouteDetailEvent.Rename -> group?.let { viewModel.renameGroup(it.id, event.name) }
                is RouteDetailEvent.MoveToGroup -> group?.let {
                    viewModel.moveGroupToFavoriteGroup(it.id, event.favoriteGroupId)
                }
                is RouteDetailEvent.SaveReminder -> group?.let {
                    viewModel.saveReminder(
                        group = it,
                        hour = event.hour,
                        minute = event.minute,
                        daysOfWeek = event.daysOfWeek,
                        autoStartTracking = event.autoStartTracking,
                        endHour = event.endHour,
                        endMinute = event.endMinute
                    )
                }
            }
        },
        modifier = modifier,
        alightStopPicker = alightStopPicker,
        addLinePicker = addLinePicker,
        supportsAutoStartReminders = viewModel.supportsAutoStartReminders,
        selectedLineIdsByLeg = selectedLinesMulti,
        boardChoiceSessionId = boardChoiceSessionId
    )
}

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.trackr.core.designsystem.component.TrackrActionBar
import com.trackr.core.designsystem.component.TrackrActionButton
import com.trackr.core.designsystem.component.TrackrActionVariant
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrTopBar
import com.trackr.core.designsystem.component.TrackrTopBarAction
import com.trackr.core.designsystem.component.TrackrTopBarMenuItem
import com.trackr.core.designsystem.component.TrackrTopBarNavigation
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.monoLabel
import com.trackr.ui.components.message.HostMessage
import com.trackr.ui.components.message.UserMessageHost
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_boarded
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.action_delete
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.resources.action_end_tracking
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.action_save
import com.trackr.core.designsystem.resources.action_start_tracking
import com.trackr.core.designsystem.resources.ic_bus
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_more
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_walk
import com.trackr.core.designsystem.resources.more_actions
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CandidateLineRealtimeInfo
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.GroupTrackingSessionState
import com.trackr.core.model.LegPhase
import com.trackr.core.model.TransitGroup
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.feature.route.toLineDetailKey
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_detail_change_group
import com.trackr.feature.route.resources.route_detail_delete
import com.trackr.feature.route.resources.route_detail_delete_body
import com.trackr.feature.route.resources.route_detail_delete_title
import com.trackr.feature.route.resources.route_detail_edit
import com.trackr.feature.route.resources.route_detail_gone
import com.trackr.feature.route.resources.route_detail_name
import com.trackr.feature.route.resources.route_detail_next_leg
import com.trackr.feature.route.resources.route_detail_pick_group
import com.trackr.feature.route.resources.route_detail_reminder
import com.trackr.feature.route.resources.route_detail_rename
import com.trackr.feature.route.resources.route_detail_reverse
import com.trackr.feature.route.resources.route_detail_title
import com.trackr.ui.components.ReminderDialogTarget
import com.trackr.ui.components.ScheduledReminderDialog
import kotlinx.coroutines.flow.first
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
 * 路线详情：每程的候选线都列出来，勾上的线一起等；追踪中显示这一程的实时状态。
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
    boardChoiceSessionId: String? = null,
    isDeleting: Boolean = false
) {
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
            val editLabel = stringResource(RouteRes.string.route_detail_edit)
            val renameLabel = stringResource(RouteRes.string.route_detail_rename)
            val changeGroupLabel = stringResource(RouteRes.string.route_detail_change_group)
            val reverseLabel = stringResource(RouteRes.string.route_detail_reverse)
            val deleteLabel = stringResource(RouteRes.string.route_detail_delete)
            val topActions = if (group != null && !group.isTemporary) {
                val menuItems = buildList {
                    add(TrackrTopBarMenuItem(label = editLabel, onClick = { onEvent(RouteDetailEvent.EditRoute) }))
                    add(TrackrTopBarMenuItem(label = renameLabel, onClick = { showRename = true }))
                    add(TrackrTopBarMenuItem(label = changeGroupLabel, onClick = { showMoveGroup = true }))
                    if (!isWatchRoute) {
                        add(TrackrTopBarMenuItem(label = reverseLabel, onClick = { onEvent(RouteDetailEvent.CreateReverse) }))
                    }
                    add(
                        TrackrTopBarMenuItem(
                            label = deleteLabel,
                            isDestructive = true,
                            onClick = { if (!isDeleting) showDelete = true }
                        )
                    )
                }
                val reminderLabel = stringResource(RouteRes.string.route_detail_reminder)
                listOf(
                    TrackrTopBarAction(
                        contentDescription = reminderLabel,
                        modifier = Modifier.testTag("btn_route_reminder"),
                        iconContent = { size -> TrackrTheme.icons.Timer(contentDescription = reminderLabel, size = size) },
                        onClick = { showReminder = true },
                    ),
                    TrackrTopBarAction(
                        icon = Res.drawable.ic_more,
                        contentDescription = stringResource(Res.string.more_actions),
                        menuItems = menuItems,
                    ),
                )
            } else emptyList()
            TrackrTopBar(
                title = group?.name ?: stringResource(RouteRes.string.route_detail_title),
                bentoSubtitle = group?.let { routeDetailDashboardSubtitle(it) }.orEmpty(),
                navigation = TrackrTopBarNavigation(
                    contentDescription = stringResource(Res.string.action_back),
                    onClick = { onEvent(RouteDetailEvent.Back) },
                ),
                actions = topActions,
                reserveBentoActionSlots = 1,
                containerColor = MaterialTheme.colorScheme.surface,
            )
        },
        bottomBar = {
            if (group != null) {
                val buttons = if (session == null) {
                    buildList {
                        if (group.isTemporary) {
                            add(
                                TrackrActionButton(
                                    label = stringResource(Res.string.action_favorite),
                                    variant = TrackrActionVariant.Text,
                                    onClick = { showSave = true },
                                )
                            )
                        }
                        add(
                            TrackrActionButton(
                                label = stringResource(Res.string.action_start_tracking),
                                fillWidth = true,
                                onClick = { onEvent(RouteDetailEvent.StartTracking) },
                            )
                        )
                    }
                } else {
                    val waiting = session.trackingSessionState?.legPhase != LegPhase.ON_BOARD
                    val primaryButton = when {
                        waiting -> TrackrActionButton(
                            label = stringResource(Res.string.action_boarded),
                            fillWidth = true,
                            onClick = { onEvent(RouteDetailEvent.ConfirmBoarded) },
                        )
                        session.activeLegIndex < session.totalLegs - 1 -> TrackrActionButton(
                            label = stringResource(RouteRes.string.route_detail_next_leg),
                            fillWidth = true,
                            onClick = { onEvent(RouteDetailEvent.NextLeg) },
                        )
                        else -> TrackrActionButton(
                            label = stringResource(Res.string.action_end_tracking),
                            fillWidth = true,
                            onClick = { onEvent(RouteDetailEvent.StopTracking) },
                        )
                    }
                    listOf(
                        primaryButton,
                        TrackrActionButton(
                            label = stringResource(Res.string.action_end),
                            variant = TrackrActionVariant.DestructiveText,
                            onClick = { onEvent(RouteDetailEvent.StopTracking) },
                        ),
                    )
                }
                TrackrActionBar(buttons = buttons)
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

        val contentModel = rememberRouteDetailContentModel(
            group = group,
            session = session,
            realtimeSummaries = realtimeSummaries,
            candidateRealtimeMap = candidateRealtimeMap,
            selectedLineKeys = selectedLineKeys,
            selectedLineIdsByLeg = selectedLineIdsByLeg,
            boardChoiceSessionId = boardChoiceSessionId,
            onSelectLine = { legIndex, lineId -> onEvent(RouteDetailEvent.SelectLine(legIndex, lineId)) },
            onAddLine = { legIndex -> onEvent(RouteDetailEvent.OpenAddLinePicker(legIndex)) },
            onChangeAlightStop = { legIndex -> onEvent(RouteDetailEvent.OpenAlightStopPicker(legIndex)) },
            onOpenLine = { candidate -> onEvent(RouteDetailEvent.OpenLine(candidate)) },
            onChooseBoardedBus = { sid -> onEvent(RouteDetailEvent.OpenChooseBoardedBus(sid)) },
        )

        when (TrackrTheme.componentStyle) {
            com.trackr.core.model.ComponentStyle.Bento -> RouteDetailDashboard(
                model = contentModel,
                padding = innerPadding,
            )
            com.trackr.core.model.ComponentStyle.Classic -> RouteDetailClassicList(
                model = contentModel,
                padding = innerPadding,
            )
        }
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

    if (showDelete && group != null && !isDeleting) {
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

@Composable
private fun RouteDetailClassicList(
    model: RouteDetailContentModel,
    padding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "meta", contentType = "route_meta") {
            Text(
                text = model.metaText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        model.tracking?.let { tracking ->
            item(key = "tracking", contentType = "route_tracking") {
                TrackingCard(model = tracking)
            }
        }

        model.legs.forEach { leg ->
            item(key = "leg_${leg.legIndex}", contentType = "route_leg") {
                LegBlock(leg = leg)
            }
            leg.transferAfter?.classicWalkText?.let { walkText ->
                item(key = "walk_${leg.legIndex}", contentType = "route_walk") {
                    WalkBlock(walkText = walkText)
                }
            }
        }
    }
}

@Composable
private fun TrackingCard(
    model: RouteTrackingCardModel,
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
                text = model.legNumberLabel,
                style = if (inverted) MaterialTheme.typography.monoLabel else MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = model.classicEtaText,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
        Text(
            text = model.summaryText,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.8f)
        )
        model.stopsRemainingText?.let { stopsText ->
            Text(
                text = stopsText,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
        }
        val boardChoiceLabel = model.boardChoiceLabel
        val onChoose = model.onChooseBoardedBus
        if (boardChoiceLabel != null && onChoose != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onChoose,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(boardChoiceLabel)
            }
        }
    }
}

@Composable
private fun LegBlock(
    leg: RouteLegModel,
) {
    TrackrSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row {
            LegMarker(index = leg.legNumber - 1, last = leg.isLast)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = leg.classicBoardTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (leg.candidates.isEmpty()) {
                    Text(
                        text = leg.noCandidatesLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                leg.candidates.forEach { candidate ->
                    CandidateRow(candidate = candidate)
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier
                        .clickable(onClick = leg.onAddLine)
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
                        text = leg.moreLinesLabel,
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
                        text = leg.rideText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    val changeLabel = leg.changeAlightStopLabel
                    val onChange = leg.onChangeAlightStop
                    if (changeLabel != null && onChange != null) {
                        Text(
                            text = changeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable(onClick = onChange)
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
    candidate: RouteCandidateModel,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (candidate.selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = candidate.onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_check),
                contentDescription = candidate.selectionDescription,
                tint = if (candidate.selected) {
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
                color = if (candidate.selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = candidate.etaText,
                style = MaterialTheme.typography.bodySmall,
                color = if (candidate.selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = candidate.lineDetailDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = candidate.onOpenLine)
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
private fun WalkBlock(walkText: String) {
    Row(modifier = Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_walk),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = walkText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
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
    val deletingGroupIds by viewModel.deletingGroupIds.collectAsStateWithLifecycle()

    val currentGroup = groups.firstOrNull { it.id == groupId }
    val isDeleting = groupId in deletingGroupIds
    val lastLoadedGroupRef = remember(groupId) {
        object {
            var value: TransitGroup? = null
        }
    }
    if (currentGroup != null) {
        lastLoadedGroupRef.value = currentGroup
    }
    var deleteRequested by remember(groupId) { mutableStateOf(false) }
    var hasPopped by remember(groupId) { mutableStateOf(false) }

    LaunchedEffect(deleteRequested, isDeleting, currentGroup) {
        if (deleteRequested && !isDeleting && currentGroup != null) {
            deleteRequested = false
        }
    }

    // 删除完成后再返回；groups 先移除该路线时保留退出前快照，避免退场瞬间闪现「这条路线已经不在了」。
    val displayGroup = currentGroup
        ?: lastLoadedGroupRef.value?.takeIf { isDeleting || deleteRequested || hasPopped }

    val session = remember(displayGroup, sessions) { viewModel.activeSessionForGroup(displayGroup, sessions) }
    val rawSession = remember(displayGroup, sessions) { viewModel.activeTrackingSessionForGroup(displayGroup, sessions) }
    val boardChoiceSessionId = rawSession?.takeIf { it.boardChoice != null }?.sessionId
    val latestNavigator by rememberUpdatedState(navigator)
    val popOnce: () -> Unit = {
        if (!hasPopped) {
            hasPopped = true
            latestNavigator.popChildPage()
        }
    }
    val back = dropUnlessResumed { popOnce() }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(groupId, viewModel, lifecycleOwner) {
        viewModel.deletedGroupEvents.collect { deletedId ->
            if (deletedId == groupId && !hasPopped) {
                lifecycleOwner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                popOnce()
            }
        }
    }

    val openLine: (CandidateLine) -> Unit = { candidate ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            navigator.open(candidate.toLineDetailKey())
        }
    }

    RouteDetailScreen(
        group = displayGroup,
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
                RouteDetailEvent.StartTracking -> currentGroup?.let { viewModel.startGroupTracking(it) }
                RouteDetailEvent.ConfirmBoarded -> viewModel.confirmBoarded(currentGroup)
                RouteDetailEvent.NextLeg -> viewModel.switchToNextLeg(currentGroup)
                RouteDetailEvent.StopTracking -> viewModel.stopGroupTracking(currentGroup)
                is RouteDetailEvent.SelectLine -> currentGroup?.let {
                    viewModel.toggleCandidateLine(it.id, event.legIndex, event.lineId)
                }
                RouteDetailEvent.EditRoute -> currentGroup?.let {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        navigator.open(ScreenKey.RouteEdit(it.id))
                    }
                }
                is RouteDetailEvent.OpenChooseBoardedBus -> {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        navigator.open(ScreenKey.ChooseBoardedBus(event.sessionId))
                    }
                }
                is RouteDetailEvent.OpenAddLinePicker -> currentGroup?.let {
                    viewModel.openAddLinePicker(it, event.legIndex)
                }
                is RouteDetailEvent.ToggleSuggestedLine -> viewModel.toggleSuggestedLine(event.lineId)
                is RouteDetailEvent.AddSuggestedLines -> currentGroup?.let {
                    viewModel.addCandidateLinesToLeg(it.id, event.legIndex, event.candidates)
                }
                RouteDetailEvent.DismissAddLinePicker -> viewModel.dismissAddLinePicker()
                is RouteDetailEvent.AddLine -> currentGroup?.let {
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
                is RouteDetailEvent.OpenAlightStopPicker -> currentGroup?.let {
                    viewModel.openAlightStopPicker(it, event.legIndex)
                }
                is RouteDetailEvent.SelectAlightStop -> currentGroup?.let {
                    viewModel.updateLegAlightStop(it.id, event.legIndex, event.stop)
                }
                RouteDetailEvent.DismissAlightStopPicker -> viewModel.dismissAlightStopPicker()
                is RouteDetailEvent.OpenLine -> openLine(event.candidate)
                is RouteDetailEvent.SaveTemporary -> currentGroup?.let {
                    viewModel.saveTemporaryGroup(it.id, event.name, event.favoriteGroupId)
                }
                RouteDetailEvent.CreateReverse -> currentGroup?.let { viewModel.createReverseGroup(it) }
                RouteDetailEvent.Delete -> currentGroup?.let {
                    if (!isDeleting && !hasPopped) {
                        deleteRequested = true
                        viewModel.deleteGroup(it.id)
                    }
                }
                is RouteDetailEvent.Rename -> currentGroup?.let { viewModel.renameGroup(it.id, event.name) }
                is RouteDetailEvent.MoveToGroup -> currentGroup?.let {
                    viewModel.moveGroupToFavoriteGroup(it.id, event.favoriteGroupId)
                }
                is RouteDetailEvent.SaveReminder -> currentGroup?.let {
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
        boardChoiceSessionId = boardChoiceSessionId,
        isDeleting = isDeleting
    )
}

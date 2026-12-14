@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.trackr.ui.screens.routeedit

import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackr.core.designsystem.component.TrackrBottomActionBar
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_save
import com.trackr.core.designsystem.resources.group_none
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_bus
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_close
import com.trackr.core.designsystem.resources.ic_delete
import com.trackr.core.designsystem.resources.ic_my_location
import com.trackr.core.designsystem.resources.ic_place
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_search
import com.trackr.core.designsystem.resources.ic_star
import com.trackr.core.designsystem.resources.ic_swap
import com.trackr.core.model.NearbyStop
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.ui.components.message.HostMessage
import com.trackr.ui.components.message.UserMessageHost
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 自建 / 编辑多段路线入口 Route */
@Composable
fun RouteEditRoute(
    viewModel: RouteEditViewModel,
    navigator: TrackrNavigator,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedGroupId) {
        val savedId = state.savedGroupId ?: return@LaunchedEffect
        if (state.isEditing) {
            navigator.popChildPage()
        } else {
            navigator.popChildPage()
            navigator.open(ScreenKey.RouteDetail(savedId))
        }
    }

    RouteEditScreen(
        state = state,
        onEvent = { event ->
            if (event == RouteEditEvent.Back) {
                navigator.popChildPage()
            } else {
                viewModel.onEvent(event)
            }
        },
        modifier = modifier
    )
}

/** 自建 / 编辑多段路线页面（无状态） */
@Composable
fun RouteEditScreen(
    state: RouteEditUiState,
    onEvent: (RouteEditEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val inlineAdd = TrackrTheme.kit.actionBar.addLegInForm
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            UserMessageHost(
                message = state.message?.let { HostMessage(key = it, text = it) },
                onResult = { _, _ -> onEvent(RouteEditEvent.ClearMessage) }
            )
        },
        topBar = {
            TrackrTheme.kit.topBar.Render(bento = {
                DashTop(if (state.isEditing) "编辑路线" else "新建路线", "CUSTOM MULTI-LEG ROUTE",
                    { onEvent(RouteEditEvent.Back) }) { Spacer(Modifier.width(44.dp)) }
            }, classic = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (state.isEditing) "编辑路线" else "新建多段路线",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { onEvent(RouteEditEvent.Back) }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_back),
                                contentDescription = stringResource(Res.string.action_back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            })
        },
        bottomBar = {
            TrackrTheme.kit.actionBar.Render(bento = {
                DashFooter {
                    DashButton(if (state.isSaving) "保存中…" else "SAVE ROUTE · 保存路线",
                        Modifier.weight(1f).testTag("btn_save_route"), enabled = !state.isSaving) { onEvent(RouteEditEvent.Save) }
                }
            }, classic = {
                TrackrBottomActionBar {
                    OutlinedButton(
                        onClick = { onEvent(RouteEditEvent.AddLeg) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_add_leg")
                    ) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_plus),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("添加下一程")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onEvent(RouteEditEvent.Save) },
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_save_route")
                    ) {
                        Text(if (state.isSaving) "保存中…" else stringResource(Res.string.action_save))
                    }
                }
            })
        }
    ) { innerPadding ->
        TrackrTheme.kit.routeEditor.Render(bento = {
            RouteDraft(state, innerPadding, inlineAdd, onEvent)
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
                item(key = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = state.routeName,
                            onValueChange = { onEvent(RouteEditEvent.UpdateName(it)) },
                            label = { Text("路线名称（可选）") },
                            placeholder = { Text("留空自动命名") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_route_name")
                        )

                        if (state.favoriteGroups.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.selectedFavoriteGroupId == null,
                                    onClick = { onEvent(RouteEditEvent.SelectFavoriteGroup(null)) },
                                    label = { Text(stringResource(Res.string.group_none)) }
                                )
                                state.favoriteGroups.forEach { fg ->
                                    FilterChip(
                                        selected = state.selectedFavoriteGroupId == fg.id,
                                        onClick = { onEvent(RouteEditEvent.SelectFavoriteGroup(fg.id)) },
                                        label = { Text(fg.name) }
                                    )
                                }
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = state.legs,
                    key = { _, leg -> leg.key }
                ) { index, leg ->
                    DraftLegCard(
                        index = index,
                        total = state.legs.size,
                        leg = leg,
                        isReversing = state.reversingLegIndex == index,
                        onPickBoardStop = { onEvent(RouteEditEvent.OpenStopPicker(index)) },
                        onPickLines = { onEvent(RouteEditEvent.OpenLinePicker(index)) },
                        onRemoveLine = { lineId -> onEvent(RouteEditEvent.RemoveCandidateLine(index, lineId)) },
                        onReverseDirection = { onEvent(RouteEditEvent.ReverseLegDirection(index)) },
                        onPickAlightStop = { onEvent(RouteEditEvent.OpenAlightPicker(index)) },
                        onMoveUp = { onEvent(RouteEditEvent.MoveLegUp(index)) },
                        onMoveDown = { onEvent(RouteEditEvent.MoveLegDown(index)) },
                        onRemove = { onEvent(RouteEditEvent.RemoveLeg(index)) }
                    )
                }
                if (inlineAdd) addTransferLeg(onEvent)
            }
        })
    }

    when (val sheet = state.sheet) {
        is RouteEditSheet.StopPicker -> StopPickerSheet(
            sheet = sheet,
            onQueryChange = { onEvent(RouteEditEvent.UpdateStopQuery(it)) },
            onPick = { stop -> onEvent(RouteEditEvent.PickBoardStop(sheet.legIndex, stop)) },
            onDismiss = { onEvent(RouteEditEvent.DismissSheet) }
        )
        is RouteEditSheet.LinePicker -> LinePickerSheet(
            sheet = sheet,
            onSelectPlatform = { onEvent(RouteEditEvent.SelectPlatform(it)) },
            onToggleFilterByAlight = { onEvent(RouteEditEvent.SetLinePickerFilterByAlight(it)) },
            onToggleLine = { onEvent(RouteEditEvent.ToggleCandidateLine(it)) },
            onConfirm = { onEvent(RouteEditEvent.ConfirmLinePicker) },
            onDismiss = { onEvent(RouteEditEvent.DismissSheet) }
        )
        is RouteEditSheet.AlightPicker -> AlightPickerSheet(
            sheet = sheet,
            onPick = { option -> onEvent(RouteEditEvent.PickAlightStop(sheet.legIndex, option)) },
            onReverseDirection = { onEvent(RouteEditEvent.ReverseLegDirection(sheet.legIndex)) },
            onClear = { onEvent(RouteEditEvent.ClearAlightStop(sheet.legIndex)) },
            onDismiss = { onEvent(RouteEditEvent.DismissSheet) }
        )
        null -> Unit
    }
}

@Composable
private fun DraftLegCard(
    index: Int,
    total: Int,
    leg: DraftLeg,
    isReversing: Boolean,
    onPickBoardStop: () -> Unit,
    onPickLines: () -> Unit,
    onRemoveLine: (String) -> Unit,
    onReverseDirection: () -> Unit,
    onPickAlightStop: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val isLast = index == total - 1
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft_leg_$index"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "第 ${index + 1} 程",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (index > 0) {
                    TextButton(onClick = onMoveUp, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("上移", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!isLast) {
                    TextButton(onClick = onMoveDown, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("下移", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (total > 1) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_delete),
                            contentDescription = "删除本程",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 1. 上车站
            StepRow(
                label = "上车站",
                value = leg.fromStop?.name ?: "未选上车站",
                placeholder = leg.fromStop == null,
                actionLabel = if (leg.fromStop == null) "选择" else "更换",
                onClick = onPickBoardStop,
                tag = "btn_pick_board_$index"
            )

            // 2. 候选线路（支持多选）
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (leg.candidateLines.size > 1) {
                            "候选线路（${leg.candidateLines.size} 条）"
                        } else {
                            "候选线路"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (leg.candidateLines.isNotEmpty()) {
                        TextButton(
                            onClick = onReverseDirection,
                            enabled = !isReversing,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.testTag("btn_reverse_direction_$index")
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_swap),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isReversing) "换向中…" else "换向")
                        }
                    }
                    TextButton(
                        onClick = onPickLines,
                        enabled = leg.fromStop != null && !isReversing,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.testTag("btn_pick_lines_$index")
                    ) {
                        Text(if (leg.candidateLines.isEmpty()) "选线路" else "调整")
                    }
                }
                if (leg.candidateLines.isEmpty()) {
                    Text(
                        text = if (leg.fromStop == null) "请先选上车站" else "未选线路",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        leg.candidateLines.forEach { candidate ->
                            val chipLabel = if (candidate.endStopName.isNotBlank()) {
                                "${candidate.lineName} · 往 ${candidate.endStopName}"
                            } else {
                                candidate.lineName
                            }
                            InputChip(
                                selected = true,
                                onClick = onPickLines,
                                label = {
                                    Text(
                                        text = chipLabel,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = vectorResource(Res.drawable.ic_close),
                                        contentDescription = "移除 ${candidate.lineName}",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onRemoveLine(candidate.lineId) }
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 3. 下车站
            StepRow(
                label = if (isLast) "下车站" else "换乘下车站",
                value = when {
                    leg.toStop != null -> leg.toStop.name
                    isLast -> "未设"
                    else -> "选择下车站"
                },
                placeholder = leg.toStop == null,
                actionLabel = if (leg.toStop == null) "选择" else "修改",
                enabled = leg.candidateLines.isNotEmpty(),
                onClick = onPickAlightStop,
                tag = "btn_pick_alight_$index"
            )
        }
    }
}

@Composable
private fun StepRow(
    label: String,
    value: String,
    placeholder: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    tag: String,
    enabled: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (placeholder) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (placeholder) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun StopPickerSheet(
    sheet: RouteEditSheet.StopPicker,
    onQueryChange: (String) -> Unit,
    onPick: (DraftStop) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "选择第 ${sheet.legIndex + 1} 程上车站",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = sheet.query,
                onValueChange = onQueryChange,
                placeholder = { Text("搜索公交站名") },
                leadingIcon = {
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (sheet.query.isNotBlank()) {
                    if (sheet.isSearching) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                        }
                    } else if (sheet.error != null) {
                        item {
                            Text(
                                text = sheet.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        items(sheet.searchResults, key = { "${it.stopId}_${it.name}_${it.physicalStId}" }) { stop ->
                            val dir = stopDirectionSummary(stop)
                            val linesText = stop.lines.take(4).joinToString("、") { it.line.name }
                            StopOptionRow(
                                name = stop.name,
                                subtitle = listOf(dir, linesText)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                    .ifBlank { "公交站" },
                                icon = Res.drawable.ic_place,
                                onClick = { onPick(stop.toDraftStop()) }
                            )
                        }
                    }
                } else {
                    if (sheet.favoriteStations.isNotEmpty()) {
                        item {
                            Text(
                                text = "收藏的站",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(sheet.favoriteStations, key = { "fav_${it.id}" }) { fav ->
                            StopOptionRow(
                                name = fav.stopName,
                                subtitle = fav.platformLabel.ifBlank { "收藏站点" },
                                icon = Res.drawable.ic_star,
                                onClick = {
                                    onPick(
                                        DraftStop(
                                            stopId = fav.stopId,
                                            name = fav.stopName,
                                            physicalStId = fav.physicalStId,
                                            namesakeStId = fav.namesakeStId,
                                            wgsLat = fav.wgsLat,
                                            wgsLng = fav.wgsLng
                                        )
                                    )
                                }
                            )
                        }
                    }
                    if (sheet.nearbyStops.isNotEmpty()) {
                        item {
                            Text(
                                text = "附近站点",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }
                        items(sheet.nearbyStops, key = { "near_${it.stopId}_${it.physicalStId}" }) { stop ->
                            val dist = stop.distanceMeters?.let { "距你约 ${it} 米" }.orEmpty()
                            val dir = stopDirectionSummary(stop)
                            val linesText = stop.lines.take(3).joinToString("、") { it.line.name }
                            StopOptionRow(
                                name = stop.name,
                                subtitle = listOf(dist, dir, linesText)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                icon = Res.drawable.ic_my_location,
                                onClick = { onPick(stop.toDraftStop()) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopOptionRow(
    name: String,
    subtitle: String,
    icon: org.jetbrains.compose.resources.DrawableResource,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = vectorResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LinePickerSheet(
    sheet: RouteEditSheet.LinePicker,
    onSelectPlatform: (Int) -> Unit,
    onToggleFilterByAlight: (Boolean) -> Unit,
    onToggleLine: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${sheet.stopName} · 选线路",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onConfirm,
                    enabled = sheet.selectedLineIds.isNotEmpty() && !sheet.isLoading && !sheet.isSwitchingPlatform
                ) {
                    Text("确定（${sheet.selectedLineIds.size}）")
                }
            }

            if (sheet.platforms.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "方向 / 站台",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sheet.platforms.forEachIndexed { idx, _ ->
                            val label = sheet.platformLabels.getOrNull(idx)
                                ?.takeIf { it.isNotBlank() }
                                ?: "站台 ${idx + 1}"
                            FilterChip(
                                selected = idx == sheet.selectedPlatformIndex,
                                onClick = { onSelectPlatform(idx) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("platform_chip_$idx")
                            )
                        }
                    }
                }
            }

            val targetAlight = sheet.targetAlightStopName
            if (!targetAlight.isNullOrBlank() && !sheet.isLoading && !sheet.isSwitchingPlatform) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = sheet.filterByAlightStop,
                        onClick = { onToggleFilterByAlight(true) },
                        label = { Text("可直达 $targetAlight") },
                        modifier = Modifier.testTag("chip_filter_direct_lines")
                    )
                    FilterChip(
                        selected = !sheet.filterByAlightStop,
                        onClick = { onToggleFilterByAlight(false) },
                        label = { Text("全部经停线路") },
                        modifier = Modifier.testTag("chip_filter_all_lines")
                    )
                }
            }

            when {
                sheet.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                }
                sheet.isSwitchingPlatform -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("正在加载该方向线路…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                sheet.error != null -> {
                    Text(
                        text = sheet.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                sheet.filterByAlightStop && sheet.isFilteringDirectLines && !targetAlight.isNullOrBlank() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("正在筛选可直达 $targetAlight 的线路…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {
                    val allLines = sheet.platforms.getOrNull(sheet.selectedPlatformIndex)?.lines.orEmpty()
                    val displayLines = if (sheet.filterByAlightStop && !targetAlight.isNullOrBlank()) {
                        allLines
                            .filter { it.line.lineId in sheet.directLineOrders || it.line.lineId in sheet.selectedLineIds }
                            .sortedWith(
                                compareBy<com.trackr.core.model.NearbyStopLineStatus> { status ->
                                    val orders = sheet.directLineOrders[status.line.lineId]
                                    if (orders != null) (orders.second - orders.first).coerceAtLeast(1) else Int.MAX_VALUE
                                }.thenBy { it.line.name }
                            )
                    } else {
                        allLines
                    }
                    if (displayLines.isEmpty() && sheet.filterByAlightStop && !targetAlight.isNullOrBlank()) {
                        Text(
                            text = "当前站台暂无可直达 $targetAlight 的线路，可切换方向站台或查看「全部经停线路」",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(displayLines, key = { it.line.lineId }) { status ->
                            val checked = status.line.lineId in sheet.selectedLineIds
                            val orders = sheet.directLineOrders[status.line.lineId]
                            val rideStops = orders?.let { (it.second - it.first).coerceAtLeast(1) }
                            val subtitle = buildList {
                                if (status.line.endStop.isNotBlank()) add("往 ${status.line.endStop}")
                                if (rideStops != null) add("坐 $rideStops 站")
                            }.joinToString(" · ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleLine(status.line.lineId) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { onToggleLine(status.line.lineId) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = vectorResource(Res.drawable.ic_bus),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = status.line.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlightPickerSheet(
    sheet: RouteEditSheet.AlightPicker,
    onPick: (CommonDownstreamStop) -> Unit,
    onReverseDirection: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "选择第 ${sheet.legIndex + 1} 程下车站",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (sheet.isLastLeg) {
                    TextButton(onClick = onClear) {
                        Text("不设下车站")
                    }
                }
            }

            if (sheet.directionSummary.isNotBlank() || sheet.canReverseDirection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sheet.directionSummary.isNotBlank()) {
                        Text(
                            text = "当前方向：${sheet.directionSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (sheet.canReverseDirection) {
                        OutlinedButton(
                            onClick = onReverseDirection,
                            enabled = !sheet.isLoading && !sheet.isReversing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("btn_alight_reverse_direction")
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_swap),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (sheet.isReversing) "换向中…" else "换向",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            when {
                sheet.isLoading || sheet.isReversing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (sheet.isReversing) {
                                "正在切换方向并计算共同下游站点…"
                            } else {
                                "正在计算所选线路的共同下游站点…"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                sheet.error != null -> {
                    Text(
                        text = sheet.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                    ) {
                        items(sheet.options, key = { "${it.stop.stopId}_${it.stop.order}" }) { option ->
                            val selected = option.stop.name == sheet.currentStopName
                            val rideText = if (option.minRideStops == option.maxRideStops) {
                                "坐 ${option.minRideStops} 站"
                            } else {
                                "坐 ${option.minRideStops}–${option.maxRideStops} 站"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(option) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.stop.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = rideText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = vectorResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
}

private fun stopDirectionSummary(stop: NearbyStop): String {
    val ends = stop.lines
        .map { it.line.endStop.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
    return when {
        ends.isEmpty() -> ""
        ends.size == 1 -> "往 ${ends[0]}"
        else -> "往 ${ends[0]} 等"
    }
}

private fun NearbyStop.toDraftStop() = DraftStop(
    stopId = stopId,
    name = name,
    physicalStId = physicalStId,
    namesakeStId = namesakeStId,
    wgsLat = wgsLat,
    wgsLng = wgsLng
)

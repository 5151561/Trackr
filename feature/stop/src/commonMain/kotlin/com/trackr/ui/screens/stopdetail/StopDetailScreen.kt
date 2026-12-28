package com.trackr.ui.screens.stopdetail

import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.trackr.core.designsystem.component.TrackrActionBar
import com.trackr.core.designsystem.component.TrackrActionButton
import com.trackr.core.designsystem.component.TrackrActionIcon
import com.trackr.core.designsystem.component.TrackrActionVariant
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrTopBar
import com.trackr.core.designsystem.component.TrackrTopBarAction
import com.trackr.core.designsystem.component.TrackrTopBarNavigation
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_end_tracking
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_close
import com.trackr.core.designsystem.resources.ic_play
import com.trackr.core.designsystem.resources.ic_star
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_boarded
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.action_retry
import com.trackr.core.designsystem.resources.action_unfavorite
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.eta
import com.trackr.core.designsystem.theme.monoLabel
import com.trackr.core.domain.arrival.ArrivalDisplay
import com.trackr.core.domain.arrival.ArrivalTone
import com.trackr.feature.stop.resources.Res as StopRes
import com.trackr.feature.stop.resources.stop_add_line
import com.trackr.feature.stop.resources.stop_boarded_kicker
import com.trackr.feature.stop.resources.stop_exit_select
import com.trackr.feature.stop.resources.stop_favorite_station
import com.trackr.feature.stop.resources.stop_unfavorite_station
import com.trackr.feature.stop.resources.stop_first_arrives
import com.trackr.feature.stop.resources.stop_loading
import com.trackr.feature.stop.resources.stop_navigate_to_station
import com.trackr.feature.stop.resources.stop_no_lines
import com.trackr.feature.stop.resources.stop_pick_lines
import com.trackr.feature.stop.resources.stop_selected_count
import com.trackr.feature.stop.resources.stop_watch_count
import com.trackr.feature.stop.resources.stop_watch_these
import com.trackr.ui.components.common.FavoriteStarIcon
import com.trackr.ui.components.common.TrackrPullToRefreshBox
import com.trackr.ui.components.sort.LineSortToggle
import com.trackr.ui.components.transitcode.TransitCodeChooserSheet
import com.trackr.ui.icons.TrackrIcons
import com.trackr.ui.layout.trackrAnimateItemPlacement
import com.trackr.ui.motion.LocalSharedOriginRegistry
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrLineOriginSharedBounds
import org.jetbrains.compose.resources.stringResource

/**
 * 站点详情：无状态，只读 [state]、只发 [StopDetailEvent]。三种样子：
 * 普通（线路列表 +「选几条一起等」）、选线（勾线 +「收藏 / 一起等这 N 条」）、本站一起等进行中。
 *
 * 一起等进行中**不替换线路列表**：只是在上方多一张「最先到」的小卡片，
 * 以便同时追踪多条线时仍可点进该站的其他线路。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopDetailScreen(
    state: StopDetailUiState,
    onEvent: (StopDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** 一次性提示（`StopDetailRoute` 传 `UserMessageHost`） */
    messageHost: @Composable () -> Unit = {}
) {
    val watch = state.watch.takeIf { !state.selecting }

    // 选线模式里系统返回 = 退出选线
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.selecting,
        onBackCompleted = { onEvent(StopDetailEvent.CancelSelecting) }
    )

    val stopBoard = TrackrTheme.kit.stopBoard
    Scaffold(
        modifier = modifier,
        topBar = {
            val stop = state.stops.getOrNull(state.selectedStopIndex)
            val (topTitle, classicSubtitle) = when {
                state.selecting -> stringResource(StopRes.string.stop_selected_count, state.selectedLineKeys.size) to
                    listOf(state.stopName, state.selectedPlatformLabel).filter { it.isNotBlank() }.joinToString(" · ")
                watch != null -> state.stopName to stringResource(StopRes.string.stop_watch_count, watch.lineCount)
                else -> state.stopName to state.subtitle
            }
            val bentoSubtitle = if (state.selecting) {
                classicSubtitle
            } else {
                listOfNotNull(
                    stop?.distanceMeters?.takeIf { it >= 0 }?.let { "${it}M" },
                    stop?.lines?.let { "${it.size} LINES" },
                    stop?.subwayLineNames?.firstOrNull()
                ).joinToString(" · ")
            }
            val navigation = if (state.selecting) {
                TrackrTopBarNavigation(
                    icon = Res.drawable.ic_close,
                    contentDescription = stringResource(StopRes.string.stop_exit_select),
                    onClick = { onEvent(StopDetailEvent.CancelSelecting) },
                )
            } else {
                TrackrTopBarNavigation(
                    icon = Res.drawable.ic_back,
                    contentDescription = stringResource(Res.string.action_back),
                    onClick = { onEvent(StopDetailEvent.Back) },
                )
            }
            // 顶栏 ☆ = 收藏整个站（issue #47）；每一行的 ☆ 仍是收藏那条线。选线模式里不放，免得和底部「收藏」混
            val topActions = if (!state.selecting && stop != null) {
                val favLabel = stringResource(
                    if (state.isStationFavorite) StopRes.string.stop_unfavorite_station else StopRes.string.stop_favorite_station
                )
                val navLabel = stringResource(StopRes.string.stop_navigate_to_station)
                listOf(
                    TrackrTopBarAction(
                        contentDescription = favLabel,
                        modifier = Modifier.testTag(StopDetailTags.STATION_FAVORITE),
                        iconContent = { size ->
                            FavoriteStarIcon(
                                isFavorite = state.isStationFavorite,
                                contentDescription = favLabel,
                                activeTint = MaterialTheme.colorScheme.primary,
                                inactiveTint = LocalContentColor.current,
                                size = size,
                            )
                        },
                        onClick = { onEvent(StopDetailEvent.ToggleStationFavorite) },
                    ),
                    TrackrTopBarAction(
                        contentDescription = navLabel,
                        modifier = Modifier.testTag(StopDetailTags.NAVIGATE),
                        iconContent = { size ->
                            Icon(TrackrIcons.Navigation, contentDescription = navLabel, modifier = Modifier.size(size))
                        },
                        onClick = { onEvent(StopDetailEvent.OpenExternalMap) },
                    ),
                )
            } else emptyList()
            TrackrTopBar(
                title = topTitle,
                subtitle = classicSubtitle,
                bentoSubtitle = bentoSubtitle,
                navigation = navigation,
                actions = topActions,
                // 加载期间预留与右侧按钮相同的占位宽，避免数据返回后站点标题向左跳动
                reserveBentoActionSlots = if (state.selecting) 1 else 2,
                showClassicSubtitle = true,
                classicTitleWeight = FontWeight.SemiBold,
            )
        },
        bottomBar = {
            if (state.stops.isNotEmpty() || watch != null) {
                val transitCodeLabel = stringResource(Res.string.transit_code)
                val qrIcon = TrackrActionIcon(
                    contentDescription = transitCodeLabel,
                    iconContent = { size -> TrackrTheme.icons.Qr(contentDescription = null, size = size) },
                    onClick = { onEvent(StopDetailEvent.OpenTransitCode) },
                )
                when {
                    state.selecting -> {
                        val count = state.selectedLineKeys.size
                        TrackrActionBar(
                            buttons = listOf(
                                TrackrActionButton(
                                    label = stringResource(Res.string.action_favorite),
                                    leadingIcon = Res.drawable.ic_star,
                                    variant = TrackrActionVariant.Secondary,
                                    enabled = count > 0,
                                    showBentoDot = false,
                                    onClick = { onEvent(StopDetailEvent.SaveSelectionAsRoute) },
                                ),
                                TrackrActionButton(
                                    label = stringResource(StopRes.string.stop_watch_these, count),
                                    bentoLabel = stringResource(StopRes.string.stop_watch_count, count),
                                    leadingIcon = Res.drawable.ic_play,
                                    enabled = count > 0,
                                    fillWidth = true,
                                    onClick = { onEvent(StopDetailEvent.StartWatching) },
                                ),
                            ),
                            classicUseNavigationBarsOnly = true,
                            classicContentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }

                    watch != null -> {
                        val buttons = if (!watch.isOnBoard) {
                            listOf(
                                TrackrActionButton(
                                    label = stringResource(Res.string.action_boarded),
                                    bentoPrefix = "I BOARDED",
                                    leadingIcon = Res.drawable.ic_check,
                                    fillWidth = true,
                                    showBentoDot = false,
                                    onClick = { onEvent(StopDetailEvent.ConfirmBoarded) },
                                ),
                                TrackrActionButton(
                                    label = stringResource(Res.string.action_end),
                                    variant = TrackrActionVariant.DestructiveText,
                                    minWidthDp = 72,
                                    onClick = { onEvent(StopDetailEvent.StopWatching) },
                                ),
                            )
                        } else {
                            listOf(
                                TrackrActionButton(
                                    label = stringResource(Res.string.action_end),
                                    bentoLabel = stringResource(Res.string.action_end_tracking),
                                    variant = TrackrActionVariant.DestructiveText,
                                    fillWidth = true,
                                    onClick = { onEvent(StopDetailEvent.StopWatching) },
                                ),
                            )
                        }
                        TrackrActionBar(
                            buttons = buttons,
                            trailingIcons = if (state.showTransitCodeButton && watch.isOnBoard) listOf(qrIcon) else emptyList(),
                            classicUseNavigationBarsOnly = true,
                            classicContentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }

                    else -> {
                        TrackrActionBar(
                            buttons = listOf(
                                TrackrActionButton(
                                    label = stringResource(StopRes.string.stop_pick_lines),
                                    leadingIcon = Res.drawable.ic_check,
                                    variant = TrackrActionVariant.Secondary,
                                    fillWidth = true,
                                    onClick = { onEvent(StopDetailEvent.StartSelecting) },
                                ),
                            ),
                            trailingIcons = if (state.showTransitCodeButton) listOf(qrIcon) else emptyList(),
                            classicUseNavigationBarsOnly = true,
                            classicContentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        },
        snackbarHost = messageHost
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val contentPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
            end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp
        )
        when {
            state.isLoading && state.stops.isEmpty() -> CenterMessage(contentPadding) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(StopRes.string.stop_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            state.errorMessage != null && state.stops.isEmpty() -> CenterMessage(contentPadding) {
                Text(state.errorMessage, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { onEvent(StopDetailEvent.Retry) }) { Text(stringResource(Res.string.action_retry)) }
            }

            else -> TrackrPullToRefreshBox(
                isRefreshing = state.isPullRefreshing,
                onRefresh = { onEvent(StopDetailEvent.PullRefresh) },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 一起等只多一张「最先到」的小卡片，下面的线路列表照常显示、照常能点进线路页
                    stopBoard.appendItems(bento = {
                        dashboardStopItems(state, watch, onEvent)
                    }, classic = {
                        if (watch != null) watchHeader(watch, onEvent)
                        lineItems(state, onEvent)
                    })
                }
            }
        }
    }

    // 「上了哪辆？」是导航弹层（ScreenKey.ChooseBoardedBus），由 StopDetailRoute 打开，不在这里画
    if (state.isTransitCodeSheetOpen) {
        TransitCodeChooserSheet(
            onDismiss = { onEvent(StopDetailEvent.DismissTransitCodeSheet) },
            onSelect = { provider, save -> onEvent(StopDetailEvent.PickTransitCode(provider, save)) }
        )
    }

    // 「导航到此站」装了两家以上地图：先选一家再跳
    val mapApps = state.mapChooserApps
    if (mapApps != null) {
        MapChooserSheet(
            apps = mapApps,
            onDismiss = { onEvent(StopDetailEvent.DismissMapChooser) },
            onSelect = { app -> onEvent(StopDetailEvent.PickExternalMap(app)) }
        )
    }
}

/** 站点页的测试 tag */
object StopDetailTags {
    const val STATION_FAVORITE = "stop_station_favorite"
    const val NAVIGATE = "stop_navigate"
}

// ------------------------------------------------------------------ 普通 / 选线：线路列表

internal fun LazyListScope.lineItems(state: StopDetailUiState, onEvent: (StopDetailEvent) -> Unit, platforms: Boolean = true) {
    if (platforms && state.stops.size > 1) {
        item(key = "platforms", contentType = "platforms") {
            PlatformChips(state.platformLabels, state.selectedStopIndex, onEvent)
        }
    }
    // 排序切换（issue #56）：两条以上线才有得排
    if (state.rows.size > 1) {
        item(key = "sort", contentType = "sort") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                LineSortToggle(
                    sortByArrival = state.sortByArrival,
                    onChange = { onEvent(StopDetailEvent.SetSortByArrival(it)) }
                )
            }
        }
    }
    if (state.rows.isEmpty()) {
        item(key = "empty", contentType = "empty") {
            Text(
                stringResource(StopRes.string.stop_no_lines),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)
            )
        }
    } else {
        items(items = state.rows, key = { it.key }, contentType = { "line_row" }) { row ->
            StopLineRow(
                row = row,
                selecting = state.selecting,
                checked = row.key in state.selectedLineKeys,
                onEvent = onEvent,
                modifier = trackrAnimateItemPlacement(),
            )
        }
    }
    if (state.selecting) {
    } else {
        state.transferText?.let { text ->
            item(key = "transfer", contentType = "hint") { Hint(text) }
        }
    }
}

@Composable
private fun PlatformChips(labels: List<String>, selected: Int, onEvent: (StopDetailEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = index == selected,
                onClick = { onEvent(StopDetailEvent.SelectPlatform(index)) },
                label = { Text(label) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StopLineRow(
    row: StopLineRowUi,
    selecting: Boolean,
    checked: Boolean,
    onEvent: (StopDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val originRegistry = LocalSharedOriginRegistry.current
    val sharedKey = row.lineId.takeIf { originRegistry?.denseListsEnabled == true && it.isNotBlank() }?.let { lineId ->
        TrackrSharedKey.LineBadge(
            origin = SharedOrigin.StopDetail,
            cityId = "",
            lineId = lineId,
            stopId = row.stopId,
            instanceKey = row.key,
        )
    }
    // 能点开线路页只看 lineId（部分数据源的站点行不带站序）；勾进「一起等」仍然要有站序
    val onClick: (() -> Unit)? = when {
        selecting -> if (row.selectable) ({ onEvent(StopDetailEvent.ToggleLine(row.key)) }) else null
        row.lineId.isNotBlank() -> ({
            onEvent(StopDetailEvent.OpenLine(row, sharedKey))
        })
        else -> null
    }
    // 长按一条线 = 快捷进「选几条一起等」，并把这条勾上
    val onLongClick: (() -> Unit)? = if (selecting) {
        null
    } else {
        ({ onEvent(StopDetailEvent.StartSelectingWith(row.key)) })
    }
    TrackrSurfaceCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null || onLongClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClickLabel = stringResource(StopRes.string.stop_pick_lines),
                            onLongClick = onLongClick
                        )
                    } else {
                        Modifier
                    }
                )
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, end = if (selecting) 14.dp else 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selecting) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = if (row.selectable) ({ onEvent(StopDetailEvent.ToggleLine(row.key)) }) else null,
                    enabled = row.selectable
                )
                Spacer(Modifier.width(4.dp))
            }
            /* 上下两行：第一行线路号 + 终点，第二行运营时间 + 到站。
               线路名可能很长（如「盘龙大观园河西旅游专线」），到站也可能是整句状态文字，
               挤在一行里会把中间压成 0 宽、时间竖着排。第一行只放名字和线路，
               名字过长时在自己的格子里省略，不再把终点挤走；文字都限一行。 */
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LineBadge(
                        row.lineName,
                        modifier = Modifier
                            .widthIn(max = 200.dp)
                            .trackrLineOriginSharedBounds(
                                key = sharedKey,
                                originRegistry = originRegistry,
                                clipShape = MaterialTheme.shapes.small,
                            ),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (row.endStop.isNotBlank()) "→ ${row.endStop}" else row.lineName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    if (row.hours.isNotBlank() && !selecting) {
                        Text(
                            text = row.hours,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(8.dp))
                    ArrivalColumn(row.arrival, modifier = Modifier.widthIn(max = 176.dp))
                }
            }
            if (!selecting) {
                IconButton(
                    onClick = { onEvent(StopDetailEvent.ToggleFavorite(row.key)) },
                    enabled = row.lineId.isNotBlank()
                ) {
                    FavoriteStarIcon(
                        isFavorite = row.isFavorite,
                        contentDescription = if (row.isFavorite) stringResource(Res.string.action_unfavorite) else stringResource(Res.string.action_favorite),
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 一起等进行中

private fun LazyListScope.watchHeader(watch: WatchTogetherUi, onEvent: (StopDetailEvent) -> Unit) {
    if (watch.isOnBoard) {
        item(key = "watch_boarded", contentType = "watch_hero") {
            HeroCard(
                kicker = stringResource(StopRes.string.stop_boarded_kicker),
                big = watch.boardedTitle,
                unit = null,
                detail = watch.boardedDetail
            )
        }
        return
    }
    val first = watch.orderedLines.firstOrNull()
    if (first != null) {
        item(key = "watch_hero", contentType = "watch_hero") {
            HeroCard(
                kicker = stringResource(StopRes.string.stop_first_arrives, first.lineName),
                big = first.arrival.value,
                unit = first.arrival.unit,
                detail = first.detail.ifBlank { first.arrival.detail }
            )
        }
    }
    item(key = "watch_add", contentType = "watch_add") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEvent(StopDetailEvent.AddLine) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(TrackrIcons.Plus, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(StopRes.string.stop_add_line),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun HeroCard(kicker: String, big: String, unit: String?, detail: String) {
    val surfaceSpec = TrackrTheme.specs.surface
    val inverted = surfaceSpec.useInvertedHeroSurface
    val containerColor = if (inverted) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primary
    val contentColor = if (inverted) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimary
    Surface(
        shape = RoundedCornerShape(surfaceSpec.cardCornerRadius),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = kicker,
                style = if (inverted) MaterialTheme.typography.monoLabel else MaterialTheme.typography.labelLarge
            )
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = big,
                    style = if (unit != null) {
                        MaterialTheme.typography.eta
                    } else {
                        MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                    }
                )
                if (unit != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(unit, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun LineBadge(name: String, modifier: Modifier = Modifier) {
    if (name.isBlank()) return
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** 右侧到站大字：数字 + 小单位，下面一行小字；颜色按 [ArrivalTone]。宽度由调用方限制，超了省略 */
@Composable
private fun ArrivalColumn(arrival: ArrivalDisplay, modifier: Modifier = Modifier) {
    val color = toneColor(arrival.tone)
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.Bottom) {
            val numeric = arrival.unit != null
            Text(
                text = arrival.value,
                color = color,
                style = if (numeric) {
                    MaterialTheme.typography.eta.copy(fontSize = 24.sp, lineHeight = 28.sp)
                } else {
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val unit = arrival.unit
            if (unit != null) {
                Spacer(Modifier.width(2.dp))
                Text(unit, color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        if (arrival.detail.isNotBlank()) {
            Text(
                arrival.detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (arrival.detailIsWarning) TrackrTheme.colors.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun toneColor(tone: ArrivalTone): Color = when (tone) {
    ArrivalTone.Go -> TrackrTheme.colors.go
    ArrivalTone.Warn -> TrackrTheme.colors.warn
    ArrivalTone.Mute -> MaterialTheme.colorScheme.onSurfaceVariant
    ArrivalTone.Normal -> MaterialTheme.colorScheme.onSurface
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)
    )
}

@Composable
private fun CenterMessage(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

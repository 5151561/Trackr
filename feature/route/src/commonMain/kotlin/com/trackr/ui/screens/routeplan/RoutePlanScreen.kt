package com.trackr.ui.screens.routeplan

import androidx.compose.material3.Scaffold
import com.trackr.core.designsystem.theme.TrackrTheme
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.AmapBusStopItem
import com.trackr.core.model.GeoPoint
import com.trackr.ui.bottombar.LocalBottomBarHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_plan_loading
import com.trackr.feature.route.resources.route_plan_retry
import com.trackr.ui.screens.routeplan.dialog.SaveFavoriteDialog
import com.trackr.ui.screens.routeplan.map.NoMapBackground
import com.trackr.ui.screens.routeplan.map.RouteMap
import com.trackr.ui.screens.routeplan.panel.SchemePanel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * 路线规划页（无状态）：全屏地图（没 Android Key / 平台没地图时只留底色）+ 顶部搜索岛 + 底部方案面板。
 * 状态全在 [state]，操作全走 [onEvent]；Snackbar 由 Route 管（[snackbarHostState]）。
 */
@Composable
fun RoutePlanScreen(
    state: RoutePlanUiState,
    onEvent: (RoutePlanEvent) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val scope = rememberCoroutineScope()
    // 底部方案面板的实时高度：地图上的「回到定位」按钮贴着它的上沿一起上下移动
    val sheetHeight = remember { mutableStateOf(0.dp) }

    // 返回键先收起提示：先终点、再起点（和原来一样）
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.tipsField != null,
        onBackCompleted = { onEvent(RoutePlanEvent.DismissTips) }
    )

    // 方案详情的 HorizontalPager 和标签联动；选中的方案以停稳的那页为准
    val tabs by rememberUpdatedState(state.schemeTabs)
    val pagerState = rememberPagerState(initialPage = state.selectedTab) { tabs.size }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onEvent(RoutePlanEvent.SelectScheme(it)) }
    }
    // 新的规划结果回到第一个方案；配置变更（同一份结果）时保持当前选择
    var handledTabs by remember { mutableStateOf(state.schemeTabs) }
    LaunchedEffect(state.schemeTabs) {
        if (state.schemeTabs !== handledTabs) {
            handledTabs = state.schemeTabs
            if (state.schemeTabs.isNotEmpty()) pagerState.scrollToPage(0)
        }
    }

    val select: (Int) -> Unit = { index -> scope.launch { pagerState.animateScrollToPage(index) } }
    val density = LocalDensity.current
    val bottom = LocalBottomBarHeight.current
    val hasPanel = state.isPlanning || state.planError != null || state.schemeTabs.isNotEmpty()
    val selectedStop = state.selectedBusStop.takeIf { !hasPanel }
    val hasBottomOverlay = hasPanel || selectedStop != null
    val idleInset = bottom + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottom)) },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            // 地图始终占满页面，切换方案组件时保留同一个原生地图会话。
            if (state.canShowMap) {
                RouteMap(
                    state = state.map,
                    modifier = Modifier.fillMaxSize(),
                    bottomInset = { if (hasBottomOverlay) sheetHeight.value else idleInset },
                    onCameraIdle = { center, zoom -> onEvent(RoutePlanEvent.MapCameraIdle(center, zoom)) },
                    onBusStopClick = { stop -> onEvent(RoutePlanEvent.SelectMapBusStop(stop)) }
                )
            } else {
                NoMapBackground()
            }

            if (hasPanel) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .onSizeChanged { sheetHeight.value = with(density) { it.height.toDp() } }
                ) {
                    TrackrTheme.kit.routeResults.Render(
                        bento = { RouteResultTiles(state, pagerState, onEvent, select) },
                        classic = { BottomSheetCard(state, pagerState, onEvent, select) }
                    )
                }
            } else if (selectedStop != null) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .onSizeChanged { sheetHeight.value = with(density) { it.height.toDp() } }
                ) {
                    SelectedBusStopCard(
                        stop = selectedStop,
                        myLocation = state.map.myLocation,
                        onDismiss = { onEvent(RoutePlanEvent.DismissMapBusStop) },
                        onSetOrigin = { onEvent(RoutePlanEvent.SetBusStopAsOrigin(selectedStop)) },
                        onSetDest = { onEvent(RoutePlanEvent.SetBusStopAsDest(selectedStop)) }
                    )
                }
            }

            // 输入提示展开时覆盖方案面板，避免小屏上被底部卡片挡住。
            SearchConsole(
                state.originText, state.destText, state.tipsField, state.tips, onEvent,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(padding)
                    .padding(top = 10.dp, start = 16.dp, end = 16.dp)
            )
        }
    }

    val saveScheme = state.currentScheme
    if (state.showSaveDialog && saveScheme != null) {
        SaveFavoriteDialog(
            scheme = saveScheme,
            favoriteGroups = state.favoriteGroups,
            onDismiss = { onEvent(RoutePlanEvent.DismissSaveDialog) },
            onConfirmSave = { groupId, name -> onEvent(RoutePlanEvent.ConfirmSave(groupId, name)) },
            onCreateNewGroup = { onEvent(RoutePlanEvent.CreateGroup(it)) }
        )
    }
}

/** 底部方案面板：规划中 / 出错 / 方案 */
@Composable
private fun BottomSheetCard(
    state: RoutePlanUiState,
    pagerState: PagerState,
    onEvent: (RoutePlanEvent) -> Unit,
    onSelectTab: (Int) -> Unit
) {
    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 16.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .animateContentSize()
            .testTag("bottom_route_sheet"),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBarPadding + LocalBottomBarHeight.current + 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(36.dp, 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Spacer(modifier = Modifier.height(10.dp))

            when {
                state.isPlanning -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(RouteRes.string.route_plan_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                state.planError != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.planError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("route_plan_error")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { onEvent(RoutePlanEvent.Retry) }) {
                            Text(stringResource(RouteRes.string.route_plan_retry))
                        }
                    }
                }

                state.schemeTabs.isNotEmpty() -> {
                    SchemePanel(
                        tabs = state.schemeTabs,
                        pagerState = pagerState,
                        trackingSession = state.trackingSession,
                        onSelectScheme = onSelectTab,
                        onLineClick = { onEvent(RoutePlanEvent.OpenLine(it)) },
                        onSaveFavorite = { onEvent(RoutePlanEvent.OpenSaveDialog) },
                        onStartTracking = { onEvent(RoutePlanEvent.StartTracking(it)) },
                        onConfirmBoarded = { onEvent(RoutePlanEvent.ConfirmBoarded) },
                        onStopTracking = { onEvent(RoutePlanEvent.StopTracking) }
                    )
                }
            }
        }
    }
}

/** 点击地图上的高德公交站标签后弹出的快捷操作卡：展示距离与途经线路，可一键设为起点 / 终点 */
@Composable
private fun SelectedBusStopCard(
    stop: AmapBusStopItem,
    myLocation: GeoPoint?,
    onDismiss: () -> Unit,
    onSetOrigin: () -> Unit,
    onSetDest: () -> Unit
) {
    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val distanceMeters = remember(stop.point, myLocation) {
        myLocation?.let { loc ->
            RouteProjectionMath.calculateDistanceMeters(loc.lat, loc.lng, stop.point.lat, stop.point.lng)
        }
    }
    val distanceText = remember(distanceMeters) { RouteProjectionMath.formatDistanceText(distanceMeters) }
    val linesText = remember(stop.linesSummary) {
        stop.linesSummary.split(';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .testTag("map_selected_bus_stop_card"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = navBarPadding + LocalBottomBarHeight.current + 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stop.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (distanceText.isNotEmpty()) {
                            Text(
                                text = "距当前 $distanceText",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (linesText.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = linesText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Text(
                        text = "✕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSetOrigin,
                    modifier = Modifier.weight(1f).testTag("btn_bus_stop_as_origin")
                ) {
                    Text("设为起点")
                }
                Button(
                    onClick = onSetDest,
                    modifier = Modifier.weight(1f).testTag("btn_bus_stop_as_dest")
                ) {
                    Text("设为终点")
                }
            }
        }
    }
}

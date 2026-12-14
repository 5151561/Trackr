package com.trackr.ui.screens.routeplan

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.screens.routeplan.panel.TrackingStatusBar
import com.trackr.ui.screens.favoritesgroup.components.reliableRideStops

@Composable
internal fun RouteResultTiles(
    state: RoutePlanUiState,
    pager: PagerState,
    send: (RoutePlanEvent) -> Unit,
    select: (Int) -> Unit,
) {
    val bottom = LocalBottomBarHeight.current
    // 只滚动方案，短内容贴底，长路线仍给地图和搜索留出空间。
    BoxWithConstraints(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = bottom + 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.55f).testTag("route_result_tiles"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                state.isPlanning -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.planError != null -> item {
                    DashTile {
                        Text(state.planError, Modifier.testTag("route_plan_error"))
                        DashChip("重新规划", selected = true) { send(RoutePlanEvent.Retry) }
                    }
                }
                else -> {
                    item("tabs") {
                        DashRow(gap = 10) {
                            state.schemeTabs.forEachIndexed { i, tab ->
                                val s = tab.scheme
                                val label = when (tab.label) {
                                    TAG_FASTEST -> "FASTEST"
                                    TAG_FEWEST_TRANSFERS -> if (s.transferCount == 0) "DIRECT" else "FEW CHANGES"
                                    TAG_LEAST_WALK -> "LESS WALK"
                                    else -> tab.label
                                }
                                DashTile(Modifier.weight(1f).testTag("scheme_tab_$i"), inverse = pager.currentPage == i,
                                    padding = 12, gap = 6, onClick = { select(i) }) {
                                    val muted = LocalContentColor.current.copy(alpha = .72f)
                                    InstrumentLabel(label, color = muted)
                                    MatrixMetric("${s.durationMinutes}M", 24)
                                    val changes = if (s.transferCount == 0) "直达" else "${s.transferCount} 换乘"
                                    InstrumentLabel("$changes · ${s.walkingMeters}M", color = muted)
                                }
                            }
                        }
                    }
                    item("panel") {
                        HorizontalPager(pager, Modifier.fillMaxWidth().testTag("bottom_route_sheet"), pageSpacing = 12.dp) { page ->
                            val scheme = state.schemeTabs.getOrNull(page)?.scheme ?: return@HorizontalPager
                            val session = state.trackingSession?.takeIf { !it.isCompleted && it.groupId == scheme.group.id }
                            DashTile(gap = 14) {
                                val legs = scheme.group.legs
                                val colors = MaterialTheme.colorScheme
                                DashRow(if (legs.size > 3) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
                                    legs.forEachIndexed { i, leg ->
                                        if (i > 0) InstrumentLabel("••")
                                        val width = if (legs.size > 3) Modifier.width(90.dp) else Modifier.weight(1f)
                                        Box(width.background(if (i == 0) colors.inverseSurface else colors.surfaceVariant, CircleShape)
                                            .padding(6.dp), contentAlignment = Alignment.Center) {
                                            InstrumentLabel(leg.primaryLine?.lineName ?: "第 ${i + 1} 程",
                                                color = if (i == 0) colors.inverseOnSurface else colors.onSurface, size = 12)
                                        }
                                    }
                                }
                                scheme.group.legs.forEachIndexed { i, leg ->
                                    val line = leg.primaryLine
                                    DashRow(Modifier.fillMaxWidth().clickable(enabled = line != null) {
                                        if (line != null) send(RoutePlanEvent.OpenLine(line))
                                    }) {
                                        SignalDot(if (i == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Column(Modifier.weight(1f)) {
                                            DashTitle((if (i == 0) "乘 " else "换乘 ") + (line?.lineName ?: "第 ${i + 1} 程"), size = 14)
                                            InstrumentLabel("${leg.fromStopName} → ${leg.toStopName}", size = 11)
                                        }
                                        reliableRideStops(line)?.let {
                                            MatrixMetric("$it", 18)
                                            InstrumentLabel("站")
                                        }
                                    }
                                    if (leg.candidateLines.size > 1) DashRow(Modifier.horizontalScroll(rememberScrollState())) {
                                        leg.candidateLines.drop(1).forEach { other ->
                                            DashChip(other.lineName) { send(RoutePlanEvent.OpenLine(other)) }
                                        }
                                    }
                                }
                                if (session != null) TrackingStatusBar(session, { send(RoutePlanEvent.ConfirmBoarded) },
                                    { send(RoutePlanEvent.StopTracking) })
                                DashRow {
                                    Box(Modifier.weight(1f).clip(CircleShape).background(MaterialTheme.colorScheme.background)
                                        .testTag("btn_save_favorite").clickable { send(RoutePlanEvent.OpenSaveDialog) }
                                        .heightIn(min = 44.dp), Alignment.Center) {
                                        DashTitle("收藏路线", size = 13)
                                    }
                                    if (session == null) DashButton("开始追踪", Modifier.weight(1f).testTag("btn_start_tracking"),
                                        height = 44, dot = false) { send(RoutePlanEvent.StartTracking(scheme)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

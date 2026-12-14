package com.trackr.ui.screens.routeplan

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.model.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.screens.routeplan.map.*
import com.trackr.ui.screens.routeplan.panel.TrackingStatusBar
import com.trackr.ui.screens.favoritesgroup.components.reliableRideStops

@Composable
internal fun RouteDashboard(
    state: RoutePlanUiState, pager: PagerState, messages: SnackbarHostState, modifier: Modifier,
    send: (RoutePlanEvent) -> Unit, select: (Int) -> Unit
) {
    val bottom = LocalBottomBarHeight.current
    Scaffold(modifier = modifier, snackbarHost = { SnackbarHost(messages, Modifier.padding(bottom = bottom)) },
        topBar = {
            DashTop("路线", badge = "AMAP") {
                DashIcon(Res.drawable.ic_plus, "新建路线") { send(RoutePlanEvent.CreateCustomRoute) }
            }
        }) { inner ->
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = inner.calculateTopPadding(),
                bottom = inner.calculateBottomPadding() + bottom + 16.dp,
            ),
        ) {
            item("console") {
                SearchConsole(state.originText, state.destText, state.tipsField, state.tips, send, schemeCount = state.schemeTabs.size)
            }
            if (state.canShowMap || state.currentScheme != null) item("map") {
                val map = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(26.dp))
                if (state.canShowMap) RouteMap(state.map, map)
                else state.currentScheme?.let { SchemeDiagram(it, map.testTag(ROUTE_PLAN_NO_MAP_TAG)) }
            }
            when {
                state.isPlanning -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.planError != null -> item {
                    DashTile {
                        Text(state.planError, Modifier.testTag("route_plan_error"))
                        DashChip("重新规划", selected = true) { send(RoutePlanEvent.Retry) }
                    }
                }
                state.schemeTabs.isEmpty() -> item {
                    DashTile { Text("输入起点和终点，或新建多段路线。") }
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

/** 无原生地图时只显示换乘顺序，不以虚构坐标代替实际路线。 */
@Composable
private fun SchemeDiagram(scheme: AmapTransitSchemeResult, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val count = scheme.group.legs.size.coerceAtLeast(1)
    Box(modifier.background(colors.surface.copy(alpha = .54f))) {
        Canvas(Modifier.fillMaxSize()) {
            val grid = colors.onSurface.copy(alpha = .08f)
            for (i in 1..5) {
                val x = size.width * i / 6
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            for (i in 1..3) {
                val y = size.height * i / 4
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            fun point(i: Int) = Offset(size.width * (.13f + .74f * i / count), size.height * (.72f - .48f * i / count))
            for (i in 1..count) {
                val a = point(i - 1)
                val b = point(i)
                val mid = (a.x + b.x) / 2
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                }
                drawPath(path, colors.onSurface, style = Stroke(3.dp.toPx()))
            }
            for (i in 0..count) {
                drawCircle(if (i == count) colors.secondary else colors.onSurface, 6.dp.toPx(), point(i))
                drawCircle(colors.surface, 3.dp.toPx(), point(i))
            }
        }
        DashChip("路线示意 · ${scheme.transferCount} 次换乘", Modifier.align(Alignment.BottomStart).padding(8.dp),
            background = colors.surface)
    }
}

package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrExpandableSection
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.model.*
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.ui.perf.trackrLayoutTrace

private fun LiveBus.distanceLabel() = RouteProjectionMath.formatDistanceText(distanceToTargetMeters)
    .replace("公里", "KM").replace("米", "M")

private val LineStatic.hours get() = "${ArrivalText.clockText(line.firstTime).ifBlank { "—" }}–${ArrivalText.clockText(line.lastTime).ifBlank { "—" }}"
private val LineStatic.fare get() = line.price.removeSuffix("元").let {
    if (it.split('~', '～', '-', '–').all { part -> part.trim().toDoubleOrNull() != null }) "¥$it" else it.ifBlank { "—" }
}

private fun LineDetailUiState.approaching(): List<LiveBus> {
    val remaining = live?.buses.orEmpty().toMutableList()
    return buildList {
        repeat(3) {
            val next = ArrivalText.nearestBus(selectedStop?.order ?: 1, remaining) ?: return@buildList
            remaining.remove(next)
            add(next)
        }
    }
}

@Composable
internal fun LineDashboard(
    state: LineDetailUiState, static: LineStatic, collapsed: Boolean, toggle: () -> Unit,
    onEvent: (LineDetailEvent) -> Unit, modifier: Modifier, pick: () -> Unit
) {
    val order = state.selectedStop?.order ?: 1
    val live = state.live
    val buses = remember(live, order) { state.approaching() }
    val nearest = buses.firstOrNull()
    val status = remember(static, live, order) {
        dashboardArrival(static, live, order, live?.updatedAtMillis?.takeIf { it > 0 }?.let { ArrivalText.localTimeOf(it) })
    }
    val arrival = status.arrival
    val showLive = status.isLive && state.errorMessage == null
    val display = remember(arrival) { ArrivalText.format(arrival) }
    val hoursText = remember(static.line.firstTime, static.line.lastTime) { static.hours }
    val fareText = remember(static.line.price) { static.fare }
    val onOpenTimetable = remember(onEvent) { { onEvent(LineDetailEvent.OpenTimetable) } }
    val onOpenBusList = remember(onEvent) { { onEvent(LineDetailEvent.OpenBusList) } }
    val eta = when (arrival) {
        is ArrivalState.Arriving -> "NOW"
        is ArrivalState.OnTheWay -> arrival.minutes?.let { "$it MIN" } ?: display.headline
        ArrivalState.Loading -> display.detail
        else -> display.headline
    }
    val nextMinutes = remember(buses) {
        buses.drop(1).mapNotNull { ArrivalText.minutesOf(it.etaSeconds) }
    }
    val plateDistance = remember(nearest) {
        listOfNotNull(nearest?.friendlyPlate, nearest?.distanceLabel())
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }
    val liveBusCount = live?.buses?.size ?: 0

    Column(modifier.trackrLayoutTrace("line_dashboard"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LineDashboardHeroTile(
            statusLabel = when {
                state.errorMessage != null -> "更新失败"
                showLive -> "LIVE ARRIVAL"
                else -> status.label
            },
            showLive = showLive,
            collapsed = collapsed,
            eta = eta,
            headline = display.headline,
            detail = display.detail,
            stopsAway = (arrival as? ArrivalState.OnTheWay)?.stopsAway,
            stopName = state.selectedStop?.name ?: "选择候车站",
            plateDistance = plateDistance,
            nextMinutes = nextMinutes,
            liveBusCount = liveBusCount,
            onToggle = toggle,
            onPickStop = pick,
            onOpenBusList = onOpenBusList,
        )
        TrackrExpandableSection(expanded = !collapsed, label = "line_dashboard_metrics") {
            LineDashboardMetaPill(
                hoursText = hoursText,
                fareText = fareText,
                stopCount = static.stops.size,
                onOpenTimetable = onOpenTimetable,
            )
        }
    }
}

/** 动态到站主卡：仅消费到站读数、下一班与全线车数，避免与静态运营信息耦合在同一重组边界。 */
@Composable
private fun LineDashboardHeroTile(
    statusLabel: String,
    showLive: Boolean,
    collapsed: Boolean,
    eta: String,
    headline: String,
    detail: String,
    stopsAway: Int?,
    stopName: String,
    plateDistance: String,
    nextMinutes: List<Int>,
    liveBusCount: Int,
    onToggle: () -> Unit,
    onPickStop: () -> Unit,
    onOpenBusList: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val muted = remember(ink) { ink.copy(alpha = .68f) }
    val dividerColor = remember(ink) { ink.copy(alpha = .14f) }
    val chipBg = remember(ink) { ink.copy(alpha = .1f) }
    DashTile(inverse = true, padding = 16, gap = 10, onClick = onToggle) {
        DashRow {
            if (showLive) SignalDot(modifier = Modifier.testTag("line_live_indicator"))
            InstrumentLabel(
                text = statusLabel,
                color = if (showLive) ink else muted,
                size = 11,
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                InstrumentLabel(
                    text = if (collapsed) eta else plateDistance,
                    color = muted,
                    size = 11,
                )
            }
        }
        TrackrExpandableSection(expanded = !collapsed, label = "line_dashboard_hero_body") {
            Column {
                DashRow {
                    Box(
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        MatrixMetric(eta, 40, Modifier.fillMaxWidth(), headline)
                    }
                    Column(Modifier.weight(1f).clickable(onClick = onPickStop), horizontalAlignment = Alignment.End) {
                        DashTitle(stopName)
                        if (stopsAway == null) {
                            Text(detail, fontSize = 11.sp, lineHeight = 15.sp, color = muted)
                        } else {
                            InstrumentLabel(
                                text = if (stopsAway == 1) "1 STOP AWAY" else "$stopsAway STOPS AWAY",
                                modifier = Modifier.padding(top = 4.dp),
                                color = muted,
                                size = 11,
                            )
                        }
                    }
                }
                TrackrExpandableSection(
                    expanded = liveBusCount > 0,
                    label = "line_dashboard_hero_footer",
                ) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = dividerColor)
                        Spacer(Modifier.height(10.dp))
                        DashRow {
                            Row(
                                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                nextMinutes.forEachIndexed { i, minutes ->
                                    DashChip(
                                        label = if (i == 0) "NEXT ${minutes}M" else "${minutes}M",
                                        background = chipBg,
                                        ink = muted,
                                    )
                                }
                            }
                            InstrumentLabel(
                                text = "ALL $liveBusCount BUSES →",
                                modifier = Modifier.clickable(onClick = onOpenBusList).padding(vertical = 5.dp),
                                color = ink,
                                size = 11,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 静态运营信息单行胶囊（运营时间 · 票价 · 站数 + 时刻表入口）：仅依赖基础类型参数，实时车辆轮询时完整跳过重组。 */
@Composable
private fun LineDashboardMetaPill(
    hoursText: String,
    fareText: String,
    stopCount: Int,
    onOpenTimetable: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .clickable(onClick = onOpenTimetable)
            .testTag("line_meta_pill")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            InstrumentLabel(hoursText, color = colors.onSurface, size = 11)
            InstrumentLabel("·", color = colors.onSurfaceVariant, size = 11)
            InstrumentLabel(fareText, color = colors.onSurfaceVariant, size = 11)
            InstrumentLabel("·", color = colors.onSurfaceVariant, size = 11)
            InstrumentLabel("$stopCount 站", color = colors.onSurfaceVariant, size = 11)
        }
        InstrumentLabel("时刻表 →", color = colors.onSurfaceVariant, size = 10)
    }
}

@Composable
internal fun TimelineLabel(horizontal: Boolean) {
    InstrumentLabel(
        text = if (horizontal) "ROUTE TIMELINE · HORIZONTAL" else "ROUTE TIMELINE · VERTICAL",
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp),
        size = 11,
    )
}

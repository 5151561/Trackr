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
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val muted = ink.copy(alpha = .68f)
    Column(modifier.trackrLayoutTrace("line_dashboard"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DashTile(inverse = true, padding = 16, gap = 10, onClick = toggle) {
            DashRow {
                if (showLive) SignalDot(modifier = Modifier.testTag("line_live_indicator"))
                InstrumentLabel(
                    when {
                        state.errorMessage != null -> "更新失败"
                        showLive -> "LIVE ARRIVAL"
                        else -> status.label
                    },
                    color = if (showLive) ink else muted, size = 11,
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    InstrumentLabel(if (collapsed) eta else listOfNotNull(nearest?.friendlyPlate, nearest?.distanceLabel())
                        .filter { it.isNotBlank() }.joinToString(" · "), color = muted, size = 11)
                }
            }
            TrackrExpandableSection(expanded = !collapsed, label = "line_dashboard_hero_body") {
                Column {
                    DashRow {
                        Box(
                            modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            MatrixMetric(eta, 40, Modifier.fillMaxWidth(), display.headline)
                        }
                        Column(Modifier.weight(1f).clickable(onClick = pick), horizontalAlignment = Alignment.End) {
                            DashTitle(state.selectedStop?.name ?: "选择候车站")
                            val away = (arrival as? ArrivalState.OnTheWay)?.stopsAway
                            if (away == null) Text(display.detail, fontSize = 11.sp, lineHeight = 15.sp, color = muted)
                            else InstrumentLabel(if (away == 1) "1 STOP AWAY" else "$away STOPS AWAY",
                                Modifier.padding(top = 4.dp), muted, 11)
                        }
                    }
                    val liveBuses = live?.buses.orEmpty()
                    TrackrExpandableSection(
                        expanded = liveBuses.isNotEmpty(),
                        label = "line_dashboard_hero_footer",
                    ) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = ink.copy(alpha = .14f))
                            Spacer(Modifier.height(10.dp))
                            DashRow {
                                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    buses.drop(1).mapNotNull { ArrivalText.minutesOf(it.etaSeconds) }.forEachIndexed { i, minutes ->
                                        DashChip(if (i == 0) "NEXT ${minutes}M" else "${minutes}M", background = ink.copy(alpha = .1f), ink = muted)
                                    }
                                }
                                InstrumentLabel("ALL ${liveBuses.size} BUSES →", Modifier.clickable(onClick = onOpenBusList)
                                    .padding(vertical = 5.dp), ink, 11)
                            }
                        }
                    }
                }
            }
        }
        TrackrExpandableSection(expanded = !collapsed, label = "line_dashboard_metrics") {
            Column {
                DashRow(gap = 8) {
                    DashTile(Modifier.weight(1f), padding = 10, gap = 5, onClick = onOpenTimetable) {
                        InstrumentLabel("HOURS")
                        InstrumentLabel(hoursText, color = LocalContentColor.current, size = 11)
                    }
                    DashTile(Modifier.weight(1f), padding = 10, gap = 5, onClick = onOpenTimetable) {
                        InstrumentLabel("FARE")
                        InstrumentLabel(fareText, color = LocalContentColor.current, size = 11)
                    }
                    DashTile(Modifier.weight(1f), padding = 10, gap = 5, onClick = onOpenTimetable) {
                        InstrumentLabel("STOPS")
                        InstrumentLabel("${static.stops.size} 站", color = LocalContentColor.current, size = 11)
                    }
                }
                TrackrExpandableSection(
                    expanded = state.railMode == RailMode.Horizontal && buses.isNotEmpty(),
                    label = "line_dashboard_approaching_fleet",
                ) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        ApproachingFleet(order, buses.take(2), showLive, onEvent)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TimelineLabel(horizontal: Boolean) {
    DashRow(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp)) {
        InstrumentLabel(if (horizontal) "ROUTE TIMELINE · HORIZONTAL" else "ROUTE TIMELINE · VERTICAL",
            Modifier.weight(1f), size = 11)
        InstrumentLabel(if (horizontal) "← 左右滑动 →" else "上下滑动")
    }
}

@Composable
private fun ApproachingFleet(
    order: Int, approaching: List<LiveBus>, showLive: Boolean, onEvent: (LineDetailEvent) -> Unit,
) {
    DashTile(Modifier.testTag("line_approaching_fleet"), padding = 12, gap = 8) {
        InstrumentLabel("APPROACHING FLEET", size = 11)
        approaching.forEachIndexed { index, bus ->
            DashRow(Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.background)
                .clickable { onEvent(LineDetailEvent.FollowBus(bus)) }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                SignalDot(if (index == 0 && showLive) MaterialTheme.colorScheme.secondary else LocalContentColor.current)
                InstrumentLabel(bus.friendlyPlate, color = LocalContentColor.current, size = 11)
                val arrival = ArrivalText.format(ArrivalText.stateForBus(order, bus))
                InstrumentLabel(listOf(arrival.detail, bus.distanceLabel()).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.weight(1f))
                MatrixMetric(if (arrival.unit == "分钟") "${arrival.value} MIN" else arrival.headline, 20)
            }
        }
    }
}

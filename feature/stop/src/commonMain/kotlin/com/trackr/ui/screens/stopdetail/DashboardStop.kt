package com.trackr.ui.screens.stopdetail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.*
import com.trackr.core.designsystem.component.TrackrProximityDots
import com.trackr.ui.components.common.FavoriteStarIcon
import com.trackr.ui.icons.TrackrIcons

@Composable
internal fun StopTop(state: StopDetailUiState, send: (StopDetailEvent) -> Unit) {
    val stop = state.stops.getOrNull(state.selectedStopIndex)
    val info = listOfNotNull(stop?.distanceMeters?.takeIf { it >= 0 }?.let { "${it}M" },
        stop?.lines?.let { "${it.size} LINES" }, stop?.subwayLineNames?.firstOrNull()).joinToString(" · ")
    DashTop(state.stopName, if (state.selecting) "已选 ${state.selectedLineKeys.size} 条" else info,
        { send(if (state.selecting) StopDetailEvent.CancelSelecting else StopDetailEvent.Back) }) {
        if (!state.selecting && stop != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag(StopDetailTags.STATION_FAVORITE)
                    .clickable(role = Role.Button) { send(StopDetailEvent.ToggleStationFavorite) },
                contentAlignment = Alignment.Center,
            ) {
                FavoriteStarIcon(
                    isFavorite = state.isStationFavorite,
                    contentDescription = if (state.isStationFavorite) "取消收藏整站" else "收藏整站",
                    activeTint = MaterialTheme.colorScheme.primary,
                    inactiveTint = MaterialTheme.colorScheme.onSurface,
                    size = 20.dp,
                )
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                .testTag(StopDetailTags.NAVIGATE).clickable { send(StopDetailEvent.OpenExternalMap) }, Alignment.Center) {
                Icon(TrackrIcons.Navigation, "导航到此站", Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun StopFooter(state: StopDetailUiState, watch: WatchTogetherUi?, send: (StopDetailEvent) -> Unit) {
    if (state.stops.isEmpty() && watch == null) return
    DashFooter {
        when {
            state.selecting -> {
                val count = state.selectedLineKeys.size
                DashButton("收藏", primary = false, enabled = count > 0) { send(StopDetailEvent.SaveSelectionAsRoute) }
                DashButton("一起等 $count 条", Modifier.weight(1f), enabled = count > 0) { send(StopDetailEvent.StartWatching) }
            }
            watch != null && !watch.isOnBoard -> {
                DashButton("I BOARDED · 我上车了", Modifier.weight(1f), dot = false) { send(StopDetailEvent.ConfirmBoarded) }
                DashButton("结束", Modifier.widthIn(min = 72.dp), primary = false) { send(StopDetailEvent.StopWatching) }
            }
            watch != null -> DashButton("结束追踪", Modifier.weight(1f)) { send(StopDetailEvent.StopWatching) }
            else -> DashButton("选几条一起等", Modifier.weight(1f)) { send(StopDetailEvent.StartSelecting) }
        }
        if (!state.selecting && state.showTransitCodeButton && (watch == null || watch.isOnBoard)) {
            DashIcon(Res.drawable.ic_qr_code, "乘车码", size = 56) { send(StopDetailEvent.OpenTransitCode) }
        }
    }
}

internal fun LazyListScope.dashboardStopItems(
    state: StopDetailUiState, watch: WatchTogetherUi?, showLines: Boolean, toggleLines: () -> Unit,
    send: (StopDetailEvent) -> Unit
) {
    if (state.platformLabels.size > 1) item("platforms") {
        DashRow(Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp).then(if (state.platformLabels.size > 2) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
            state.platformLabels.forEachIndexed { i, label ->
                val active = state.selectedStopIndex == i
                Box((if (state.platformLabels.size > 2) Modifier.widthIn(min = 136.dp) else Modifier.weight(1f))
                    .clip(CircleShape).background(if (active) MaterialTheme.colorScheme.inverseSurface else Color.Transparent)
                    .clickable { send(StopDetailEvent.SelectPlatform(i)) }.heightIn(min = 40.dp).padding(horizontal = 8.dp),
                    Alignment.Center) {
                    InstrumentLabel(label, color = if (active) MaterialTheme.colorScheme.inverseOnSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant, size = 13)
                }
            }
        }
    }
    if (watch == null || watch.isOnBoard) {
        if (watch != null) item { DashTile(inverse = true) {
            DashTitle(watch.boardedTitle)
            Text(watch.boardedDetail)
        } }
        lineItems(state, send, platforms = false)
        return
    }
    item("watch_count") {
        DashRow(Modifier.padding(vertical = 6.dp)) {
            SignalDot()
            InstrumentLabel("WATCHING ${watch.lineCount} LINES", Modifier.weight(1f), LocalContentColor.current, 12)
            DashChip("+ 加一条", background = MaterialTheme.colorScheme.surface) { send(StopDetailEvent.AddLine) }
        }
    }
    val ordered = watch.lines.sortedBy {
        when {
            it.arrival.value == "到站了" -> 0
            it.arrival.unit == "分钟" -> it.arrival.value.toIntOrNull() ?: Int.MAX_VALUE
            else -> Int.MAX_VALUE
        }
    }
    fun open(line: WatchLineUi): (() -> Unit)? = state.rows.firstOrNull { it.lineId == line.lineId && it.lineId.isNotBlank() }
        ?.let { row -> { send(StopDetailEvent.OpenLine(row)) } }
    ordered.firstOrNull()?.let { first ->
        item("watch_hero") {
            DashTile(inverse = true, padding = 20, gap = 15, onClick = open(first)) {
                val muted = LocalContentColor.current.copy(alpha = .7f)
                DashRow {
                    SignalDot()
                    InstrumentLabel("FIRST TO ARRIVE", Modifier.weight(1f), LocalContentColor.current, 11)
                    InstrumentLabel(first.plate, color = muted, size = 11)
                }
                DashRow {
                    MatrixMetric(first.eta(), 40, Modifier.weight(1f), first.arrival.headline)
                    Column(Modifier.weight(.8f), horizontalAlignment = Alignment.End) {
                        DashChip(first.lineName, size = 13, background = MaterialTheme.colorScheme.surface)
                        InstrumentLabel("→ ${first.endStop}", Modifier.padding(top = 6.dp), muted, 11)
                    }
                }
                HorizontalDivider(color = muted.copy(alpha = .16f))
                DashRow {
                    TrackrProximityDots(first.stopsAway?.let { (6 - it).coerceIn(1, 5) } ?: 0, dotSize = 8.dp)
                    Spacer(Modifier.weight(1f))
                    InstrumentLabel(first.remaining(), color = muted, size = 11)
                }
            }
        }
    }
    ordered.drop(1).chunked(2).forEach { pair ->
        item {
            DashRow(Modifier.padding(vertical = 4.dp), 12) {
                pair.forEach { line ->
                    DashTile(Modifier.weight(1f), gap = 15, onClick = open(line)) {
                        DashRow {
                            DashChip(line.lineName, selected = true)
                            Spacer(Modifier.weight(1f))
                            InstrumentLabel(line.remaining())
                        }
                        InstrumentLabel("→ ${line.endStop}", size = 12)
                        MatrixMetric(line.eta(), 22, description = line.arrival.headline)
                    }
                }
                if (pair.size < 2) Spacer(Modifier.weight(1f))
            }
        }
    }
    item("watch_status") {
        DashRow(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp)) {
            TrackrTheme.icons.Bus(null, size = 18.dp)
            InstrumentLabel("自动判定上车 · 也可手动确认", Modifier.weight(1f), MaterialTheme.colorScheme.onSurface, 12)
            if (state.showTransitCodeButton) DashIcon(Res.drawable.ic_qr_code, "乘车码", size = 36) {
                send(StopDetailEvent.OpenTransitCode)
            }
        }
    }
    item("all_lines") {
        InstrumentLabel(if (showLines) "收起本站线路 ↑" else "查看本站全部线路 ↓",
            Modifier.clickable(onClick = toggleLines).padding(vertical = 12.dp), size = 12)
    }
    if (showLines) lineItems(state, send, platforms = false)
}

private fun WatchLineUi.eta() = when {
    arrival.value == "到站了" -> "NOW"
    arrival.value == "—" -> arrival.detail
    arrival.unit == "分钟" -> "${arrival.value} MIN"
    else -> arrival.headline
}

private fun WatchLineUi.remaining() = when (stopsAway) {
    null -> arrival.detail
    0 -> "NOW"
    1 -> "1 STOP AWAY"
    else -> "$stopsAway STOPS"
}

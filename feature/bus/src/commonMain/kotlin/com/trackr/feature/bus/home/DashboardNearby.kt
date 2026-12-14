package com.trackr.feature.bus.home

import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.ui.components.sort.LineSortToggle
import com.trackr.ui.components.sort.LineSortToggleTags
import com.trackr.ui.motion.LocalSharedOriginRegistry
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrSharedBounds

@Composable
internal fun DashboardNearbyHeader(state: BusHomeUiState, onEvent: (BusHomeEvent) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).testTag(BusHomeTags.NEARBY_HEADER),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text("附近站点", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (state.nearbyCards.isNotEmpty()) {
            val sorted = state.sortNearbyByArrival
            LineSortToggle(sorted, { onEvent(BusHomeEvent.SetNearbySortByArrival(it)) }) { label, openMenu ->
                InstrumentLabel(
                    if (sorted) "SORT · ARRIVAL" else "SORT · DEFAULT",
                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = openMenu).testTag(LineSortToggleTags.TRIGGER)
                        .semantics { contentDescription = label }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
internal fun DashboardNearbyStop(
    stop: NearbyStopUi,
    onEvent: (BusHomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val wideText = LocalDensity.current.fontScale > 1.25f
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(TrackrTheme.specs.surface.cardCornerRadius))
            .background(colors.surface).testTag(BusHomeTags.nearbyStop(stop.key)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val info = BusHomeMapper.joinDot(
            stop.distanceMeters?.let(::distanceLabel).orEmpty(),
            when (stop.lines.size) {
                0 -> ""
                1 -> "1 LINE"
                else -> "${stop.lines.size} LINES"
            },
            stop.subway
        )
        val header = Modifier.fillMaxWidth().clickable { onEvent(BusHomeEvent.OpenStop(stop.open)) }.padding(bottom = 4.dp)
        if (wideText) {
            Column(header) {
                TileName(stop.name)
                InstrumentLabel(info)
            }
        } else {
            Row(header, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TileName(stop.name, Modifier.weight(1f))
                InstrumentLabel(info, Modifier.widthIn(max = 155.dp))
            }
        }
        val originRegistry = LocalSharedOriginRegistry.current
        stop.lines.forEach { line ->
            val metric = line.arrival.readout()
            val stacked = metric.length > 7 || line.lineName.length > 6
            val sharedKey = line.open.lineId.takeIf { originRegistry?.denseListsEnabled == true && it.isNotBlank() }?.let { lineId ->
                TrackrSharedKey.LineBadge(
                    origin = SharedOrigin.HomeNearby,
                    cityId = line.open.cityId,
                    lineId = lineId,
                    stopId = line.open.stopId,
                    instanceKey = "${stop.key}:$lineId",
                )
            }
            val badgeModifier = Modifier.trackrSharedBounds(key = sharedKey, clipShape = CircleShape)
            val modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.background)
                .clickable {
                    if (sharedKey != null) originRegistry?.recordLineOpen(sharedKey)
                    onEvent(BusHomeEvent.OpenLine(line.open))
                }
                .padding(horizontal = 14.dp, vertical = 7.5.dp)
            val content: @Composable RowScope.() -> Unit = {
                TileBadge(line.lineName, colors.surface, modifier = badgeModifier)
                Text(line.direction, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 20.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (wideText || line.lineName.length > 12) {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TileBadge(line.lineName, colors.surface, modifier = badgeModifier)
                    Text(line.direction, fontSize = 14.sp, lineHeight = 20.sp)
                    MatrixMetric(metric, 20, Modifier.align(Alignment.End), description = line.arrival.big)
                }
            } else if (stacked) {
                Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
                    MatrixMetric(metric, 20, description = line.arrival.big)
                }
            } else {
                Row(modifier, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    content()
                    MatrixMetric(metric, 20, description = line.arrival.big)
                }
            }
        }
    }
}

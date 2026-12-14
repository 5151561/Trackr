package com.trackr.feature.bus.home

import com.trackr.ui.components.arrival.TileName
import com.trackr.ui.components.arrival.TileBadge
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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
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
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.SharedOriginRegistry
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrLineOriginSharedBounds

private val NearbyLineRowShape = RoundedCornerShape(18.dp)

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
    colors: ColorScheme = MaterialTheme.colorScheme,
    cardShape: Shape? = null,
    modifier: Modifier = Modifier,
    wideText: Boolean = false,
    originRegistry: SharedOriginRegistry? = null,
) {
    val resolvedShape = cardShape ?: run {
        val cornerRadius = TrackrTheme.specs.surface.cardCornerRadius
        remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    }
    Column(
        modifier.fillMaxWidth().clip(resolvedShape)
            .background(colors.surfaceContainer).testTag(BusHomeTags.nearbyStop(stop.key)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val info = remember(stop.distanceMeters, stop.lines.size, stop.subway) {
            BusHomeMapper.joinDot(
                stop.distanceMeters?.let(::distanceLabel).orEmpty(),
                when (stop.lines.size) {
                    0 -> ""
                    1 -> "1 LINE"
                    else -> "${stop.lines.size} LINES"
                },
                stop.subway
            )
        }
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
            val badgeModifier = Modifier.trackrLineOriginSharedBounds(
                key = sharedKey,
                originRegistry = originRegistry,
                clipShape = CircleShape,
            )
            val rowModifier = Modifier.fillMaxWidth().clip(NearbyLineRowShape).background(colors.background)
                .clickable {
                    onEvent(BusHomeEvent.OpenLine(line.open, sharedKey))
                }
                .padding(horizontal = 14.dp, vertical = 7.5.dp)
            val content: @Composable RowScope.() -> Unit = {
                TileBadge(line.lineName, colors.inverseSurface, colors.inverseOnSurface, modifier = badgeModifier)
                Text(line.direction, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 20.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (wideText || line.lineName.length > 12) {
                Column(rowModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TileBadge(line.lineName, colors.inverseSurface, colors.inverseOnSurface, modifier = badgeModifier)
                    Text(line.direction, fontSize = 14.sp, lineHeight = 20.sp)
                    MatrixMetric(metric, 20, Modifier.align(Alignment.End), description = line.arrival.big)
                }
            } else if (stacked) {
                Column(rowModifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
                    MatrixMetric(metric, 20, description = line.arrival.big)
                }
            } else {
                Row(rowModifier, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    content()
                    MatrixMetric(metric, 20, description = line.arrival.big)
                }
            }
        }
    }
}

package com.trackr.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.model.*

@Composable
internal fun DashboardStation(
    stop: BusStop,
    selected: Boolean,
    waitingLabel: String,
    buses: List<LiveBus>,
    last: Boolean,
    onSelectStop: (BusStop) -> Unit,
    onSelectBus: (LiveBus) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected || buses.isNotEmpty()) colors.onSurface else colors.onSurfaceVariant
    Column(Modifier.padding(horizontal = 18.dp)) {
        DashRow(Modifier.fillMaxWidth().clickable { onSelectStop(stop) }.heightIn(min = 34.dp), 12) {
            Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                if (selected) Box(Modifier.size(18.dp).background(colors.secondary.copy(alpha = .2f), CircleShape))
                Box(Modifier.size(9.dp).background(if (selected) colors.secondary else ink, CircleShape))
            }
            InstrumentLabel(stop.order.toString(), Modifier.widthIn(min = 22.dp), ink, 12)
            Column(Modifier.weight(1f)) {
                Text(stop.name, color = ink, fontSize = if (selected) 16.sp else 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                val info = (listOfNotNull(stop.statusNote) + stop.metroTransfers).joinToString(" · ")
                if (info.isNotBlank()) InstrumentLabel(info)
            }
            if (selected) DashChip(waitingLabel, size = 10)
        }
        if (!last || buses.isNotEmpty()) DashRow(Modifier.heightIn(min = 22.dp), 12) {
            Column(Modifier.width(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { Box(Modifier.size(4.dp).background(if (buses.isEmpty()) colors.surfaceVariant else ink, CircleShape)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                buses.forEach { bus ->
                    val distance = bus.distanceToTargetMeters?.let { " · ${it}M" }.orEmpty()
                    val label = if (distance.isBlank()) formatBusChipShortText(bus.plateOrFleetNo) else "${bus.friendlyPlate}$distance"
                    DashChip(label, selected = true) { onSelectBus(bus) }
                }
            }
        }
    }
}

package com.trackr.feature.bus.home

import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrProximityDots
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.resources.action_relocate
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_my_location
import com.trackr.core.designsystem.resources.ic_search
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_home_search_hint
import com.trackr.feature.bus.resources.bus_home_switch_city
import com.trackr.ui.components.arrival.ArrivalUi
import com.trackr.ui.perf.trackrLayoutTrace
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 只缩写标准实时读数，始发时间、无数据、服务端状态等保留原文。 */
internal fun ArrivalUi.readout(short: Boolean = false): String {
    val minutes = big.removeSuffix(" 分钟").toIntOrNull()
    return when {
        big == "到站了" -> "NOW"
        big == "— 分钟" -> "正在查车…"
        minutes != null && big.endsWith(" 分钟") -> if (short) "${minutes}M" else "$minutes MIN"
        else -> big
    }
}

@Composable
internal fun DashboardTopBar(state: BusHomeUiState, onEvent: (BusHomeEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.heightIn(min = 44.dp).clip(CircleShape).background(colors.surface)
                    .clickable { onEvent(BusHomeEvent.OpenCityPicker) }.testTag(BusHomeTags.CITY_TITLE)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SignalDot()
                Text(state.currentCity.cityName, Modifier.weight(1f, fill = false), fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(vectorResource(Res.drawable.ic_chevron_right), stringResource(BusRes.string.bus_home_switch_city),
                    Modifier.size(18.dp).rotate(90f), tint = colors.onSurfaceVariant)
            }
        }
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.surface)
            .clickable { onEvent(BusHomeEvent.OpenSearch) }.testTag(BusHomeTags.SEARCH), Alignment.Center) {
            Icon(vectorResource(Res.drawable.ic_search), stringResource(BusRes.string.bus_home_search_hint), Modifier.size(20.dp))
        }
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.surface)
            .clickable { onEvent(state.locationIssue?.actionEvent ?: BusHomeEvent.RetryLocation) }
            .testTag(BusHomeTags.LOCATE), Alignment.Center) {
            Icon(vectorResource(Res.drawable.ic_my_location),
                stringResource(state.locationIssue?.actionRes ?: Res.string.action_relocate), Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun DashboardTrackingCard(card: TrackingCardUi, onEvent: (BusHomeEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.inverseOnSurface
    val muted = ink.copy(alpha = 0.62f)
    val stops = card.stopsRemaining
    val context = card.showJourneyContext || card.stopName.isBlank()
    val end = stringResource(Res.string.action_end)
    val large = LocalDensity.current.fontScale > 1.25f
    val readout = card.arrival.readout()
    Surface(
        onClick = { onEvent(BusHomeEvent.OpenLine(card.open)) },
        shape = RoundedCornerShape(28.dp), color = colors.inverseSurface, contentColor = ink,
        modifier = Modifier.fillMaxWidth().testTag(BusHomeTags.TRACKING_CARD)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SignalDot()
                InstrumentLabel("LIVE TRACKING", color = ink.copy(alpha = .85f), size = 11)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    InstrumentLabel(BusHomeMapper.joinDot(card.open.lineName, card.plate),
                        color = muted, size = 11)
                }
            }
            val metric: @Composable () -> Unit = {
                MatrixMetric(readout, if (large && readout.length > 5) 28 else 40, description = card.arrival.big)
            }
            val info: @Composable () -> Unit = {
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (context) card.title else card.stopName, fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val detail = when {
                        context || stops < 0 -> card.detail
                        stops == 0 -> card.arrival.small
                        stops == 1 -> "1 STOP AWAY"
                        else -> "$stops STOPS AWAY"
                    }
                    if (detail.isNotBlank()) Text(detail, color = muted, fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp, lineHeight = 15.sp)
                }
            }
            if (large || context || readout.length > 6) {
                metric()
                info()
            } else {
                Row(Modifier.offset(y = (-6).dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    metric()
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { info() }
                }
            }
            Column {
                HorizontalDivider(color = ink.copy(alpha = .12f))
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TrackrProximityDots(
                        filledCount = if (stops < 0) 0 else (6 - stops).coerceIn(1, 5),
                        dotSize = 8.dp, accentColor = colors.secondary, activeColor = ink
                    )
                    InstrumentLabel(card.direction, Modifier.weight(1f), muted)
                    InstrumentLabel("END", Modifier.clip(CircleShape).background(ink.copy(alpha = .09f))
                        .clickable { onEvent(BusHomeEvent.StopTracking(card.sessionId, card.watchLineId)) }
                        .semantics { contentDescription = end }.testTag(BusHomeTags.STOP_TRACKING)
                        .padding(horizontal = 12.dp, vertical = 4.dp), ink)
                }
            }
        }
    }
}

internal fun distanceLabel(meters: Int): String = if (meters < 1000) "${meters}M" else
    "${meters / 1000}.${meters / 100 % 10}KM"

@Composable
internal fun DashboardShortcuts(state: BusHomeUiState, onEvent: (BusHomeEvent) -> Unit) {
    val nearest = remember(state.nearbyCards) { state.nearbyCards.minByOrNull { it.distanceMeters ?: Int.MAX_VALUE } }
    val colors = MaterialTheme.colorScheme
    val cornerRadius = TrackrTheme.specs.surface.cardCornerRadius
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val shortcuts: @Composable (Modifier) -> Unit = { tile ->
        if (state.showTransitCodeButton) {
            Row(
                tile.clip(shape).background(colors.surface)
                    .clickable { onEvent(BusHomeEvent.TransitCodeClicked) }.testTag(BusHomeTags.QUICK_PAY)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(44.dp).background(colors.inverseSurface, CircleShape), Alignment.Center) {
                    TrackrTheme.icons.Qr(null, tint = colors.inverseOnSurface, size = 20.dp)
                }
                Column {
                    Text(stringResource(Res.string.transit_code), fontWeight = FontWeight.Medium,
                        fontSize = 14.sp, lineHeight = 20.sp)
                    InstrumentLabel("QUICK PAY")
                }
            }
        }
        if (nearest != null) {
            Row(
                tile.heightIn(min = 76.dp).clip(shape).background(colors.surfaceVariant)
                    .clickable { onEvent(BusHomeEvent.OpenStop(nearest.open)) }.testTag(BusHomeTags.NEAREST)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    InstrumentLabel("NEAREST")
                    Text(nearest.name, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 19.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                nearest.distanceMeters?.let { MatrixMetric(distanceLabel(it), 20) }
            }
        }
    }
    if (LocalDensity.current.fontScale > 1.25f) {
        Column(Modifier.trackrLayoutTrace("dashboard_shortcuts"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            shortcuts(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).trackrLayoutTrace("dashboard_shortcuts"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            shortcuts(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

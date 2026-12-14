package com.trackr.feature.bus.home

import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_edit
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.groupAccentColor
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.FavoriteGroup
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_favorites_all
import com.trackr.feature.bus.resources.bus_favorites_title
import com.trackr.feature.bus.resources.bus_station_loading
import com.trackr.feature.bus.resources.bus_station_not_found
import com.trackr.ui.layout.trackrAnimateItemPlacement
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.SharedOriginRegistry
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrLineOriginSharedBounds
import com.trackr.ui.motion.trackrPreActivateLineAnchor
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DashboardFavoritesHeader(state: BusHomeUiState, hasAny: Boolean, onEvent: (BusHomeEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(BusRes.string.bus_favorites_title), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable
            fun Group(group: FavoriteGroup?) {
                val selected = group?.id == state.selectedGroupId
                Row(
                    Modifier.clip(CircleShape).background(if (selected) colors.inverseSurface else colors.surface)
                        .selectable(selected) { onEvent(BusHomeEvent.SelectGroup(group?.id)) }
                        .testTag(BusHomeTags.groupChip(group?.id)).padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    group?.color?.let {
                        SignalDot(groupAccentColor(it), Modifier.testTag(BusHomeTags.groupChipDot(group.id)))
                    }
                    Text(group?.name ?: stringResource(BusRes.string.bus_favorites_all),
                        fontSize = 11.sp, lineHeight = 14.sp, color = if (selected) colors.inverseOnSurface else colors.onSurfaceVariant)
                }
            }
            Group(null)
            state.favoriteGroups.forEach { Group(it) }
        }
        if (hasAny) {
            val edit = stringResource(Res.string.action_edit)
            InstrumentLabel("EDIT", Modifier.clickable { onEvent(BusHomeEvent.EditFavorites) }
                .semantics { contentDescription = edit }.testTag(BusHomeTags.EDIT_FAVORITES)
                .padding(vertical = 4.dp), size = 11)
        }
    }
}

/** 保留每条收藏的 key 和顺序。整站另起一行，占满全部列。 */
internal fun LazyGridScope.dashboardFavorites(
    rows: List<FavoriteRowUi>,
    layout: CardLayoutStyle,
    colors: ColorScheme,
    cardShape: Shape,
    originRegistry: SharedOriginRegistry? = null,
    onEvent: (BusHomeEvent) -> Unit,
) {
    val compact = layout == CardLayoutStyle.BentoTiles
    items(
        items = rows, key = { it.key },
        span = { GridItemSpan(if (it is FavoriteRowUi.Station) maxLineSpan else 1) },
        contentType = {
            when (it) {
                is FavoriteRowUi.Stop -> "dashboard_fav_stop"
                is FavoriteRowUi.Route -> "dashboard_fav_route"
                is FavoriteRowUi.Station -> "dashboard_fav_station"
            }
        }
    ) { row ->
        val stopSharedKey = (row as? FavoriteRowUi.Stop)?.open?.lineId?.takeIf { originRegistry != null && it.isNotBlank() }?.let { lineId ->
            TrackrSharedKey.LineBadge(
                origin = SharedOrigin.HomeFavorite,
                cityId = row.open.cityId,
                lineId = lineId,
                stopId = row.open.stopId,
                instanceKey = row.key,
            )
        }
        val modifier = trackrAnimateItemPlacement()
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .trackrPreActivateLineAnchor(stopSharedKey, originRegistry)
            .clickable {
                onEvent(when (row) {
                    is FavoriteRowUi.Stop -> BusHomeEvent.OpenLine(row.open, stopSharedKey)
                    is FavoriteRowUi.Route -> BusHomeEvent.OpenRoute(row.routeId)
                    is FavoriteRowUi.Station -> BusHomeEvent.OpenStop(row.open)
                })
            }.testTag(BusHomeTags.favoriteRow(row.key))
        if (row is FavoriteRowUi.Station) {
            StationTile(row, modifier)
        } else {
            Column(
                modifier.heightIn(min = if (compact) 145.dp else 112.dp).padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                when (row) {
                    is FavoriteRowUi.Stop -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.weight(1f)) {
                                TileBadge(
                                    text = row.lineName,
                                    background = colors.inverseSurface,
                                    ink = colors.inverseOnSurface,
                                    modifier = Modifier.trackrLineOriginSharedBounds(
                                        key = stopSharedKey,
                                        originRegistry = originRegistry,
                                        clipShape = CircleShape,
                                    ),
                                )
                            }
                            row.groupColor?.let { SignalDot(groupAccentColor(it)) }
                            InstrumentLabel("BUS")
                        }
                        Column(Modifier.padding(vertical = 6.dp)) {
                            TileName(row.stopName)
                            Text(row.direction, fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val metric = row.arrival.readout()
                            if (metric == "NOW") SignalDot()
                            MatrixMetric(metric, 22, description = row.arrival.big)
                        }
                    }
                    is FavoriteRowUi.Route -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            InstrumentLabel("ROUTE", Modifier.weight(1f))
                            row.groupColor?.let { SignalDot(groupAccentColor(it)) }
                            if (row.legCount > 1) InstrumentLabel("${row.legCount - 1} 换乘")
                        }
                        Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TileName(row.title)
                            if (row.lines.isEmpty()) {
                                InstrumentLabel(row.linesText)
                            } else {
                                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.lines.forEachIndexed { index, name ->
                                        if (index > 0) InstrumentLabel("••")
                                        TileBadge(name)
                                    }
                                }
                            }
                        }
                        // 收藏路线不带规划耗时，展示真实程数。
                        if (row.legCount > 0) MatrixMetric(if (row.legCount == 1) "1 LEG" else "${row.legCount} LEGS", 22)
                    }
                    is FavoriteRowUi.Station -> Unit
                }
            }
        }
    }
}

@Composable
internal fun TileName(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun TileBadge(
    text: String,
    background: Color = MaterialTheme.colorScheme.background,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    InstrumentLabel(text, modifier.background(background, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp),
        color = ink, size = 11)
}

@Composable
private fun StationTile(row: FavoriteRowUi.Station, modifier: Modifier) {
    Row(modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.groupColor?.let { SignalDot(groupAccentColor(it)) }
                TileName(row.title)
            }
            when (row.status) {
                StationStatus.Loading -> Text(stringResource(BusRes.string.bus_station_loading))
                StationStatus.NotFound -> Text(stringResource(BusRes.string.bus_station_not_found))
                StationStatus.Ready -> Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.lines.forEachIndexed { index, line ->
                        TileBadge("${line.lineName} · ${line.arrival.readout(short = true)}",
                            ink = if (index == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        row.arrival?.let {
            MatrixMetric(it.readout(), 24, Modifier.widthIn(max = 140.dp), description = it.big)
        }
    }
}

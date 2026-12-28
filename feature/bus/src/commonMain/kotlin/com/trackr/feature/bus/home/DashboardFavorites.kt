package com.trackr.feature.bus.home

import com.trackr.ui.components.arrival.TileName
import com.trackr.ui.components.arrival.TileBadge
import com.trackr.ui.components.arrival.FavoriteBusTileContent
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
internal fun DashboardFavoritesHeader(model: FavoritesHeaderModel) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(model.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (model.groups.size > 1) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                model.groups.forEach { group ->
                    Row(
                        Modifier.clip(CircleShape)
                            .background(if (group.selected) colors.inverseSurface else colors.surfaceContainer)
                            .selectable(group.selected, onClick = group.onClick)
                            .testTag(BusHomeTags.groupChip(group.id))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (group.id != null && group.color != null) {
                            SignalDot(groupAccentColor(group.color), Modifier.testTag(BusHomeTags.groupChipDot(group.id)))
                        }
                        Text(
                            group.label,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = if (group.selected) colors.inverseOnSurface else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            Row(Modifier.weight(1f)) {
                val all = model.groups.first()
                Row(
                    Modifier.clip(CircleShape)
                        .background(if (all.selected) colors.inverseSurface else colors.surfaceContainer)
                        .selectable(all.selected, onClick = all.onClick)
                        .testTag(BusHomeTags.groupChip(all.id))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        all.label,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = if (all.selected) colors.inverseOnSurface else colors.onSurfaceVariant,
                    )
                }
            }
        }
        if (model.showCreate) {
            androidx.compose.material3.TextButton(
                onClick = model.onCreate,
                modifier = Modifier.testTag("btn_home_create_route")
            ) { Text(model.createRouteLabel) }
        }
        if (model.showEdit) {
            InstrumentLabel(
                "EDIT",
                Modifier.clickable(onClick = model.onEdit)
                    .semantics { contentDescription = model.editLabel }
                    .testTag(BusHomeTags.EDIT_FAVORITES)
                    .padding(vertical = 4.dp),
                size = 11,
            )
        }
    }
}

/** 保留每条收藏的 key 和顺序。整站另起一行，占满全部列。 */
internal fun LazyGridScope.dashboardFavorites(
    items: List<FavoriteItemModel>,
    compact: Boolean,
    colors: ColorScheme,
    cardShape: Shape,
    originRegistry: SharedOriginRegistry? = null,
) {
    items(
        items = items, key = { it.key },
        span = { GridItemSpan(if (it is FavoriteItemModel.Station) maxLineSpan else 1) },
        contentType = {
            when (it) {
                is FavoriteItemModel.Stop -> "dashboard_fav_stop"
                is FavoriteItemModel.Route -> "dashboard_fav_route"
                is FavoriteItemModel.Station -> "dashboard_fav_station"
            }
        }
    ) { item ->
        val stopSharedKey = (item as? FavoriteItemModel.Stop)?.sharedKey
        val onClick = when (item) {
            is FavoriteItemModel.Stop -> item.onClick
            is FavoriteItemModel.Route -> item.onClick
            is FavoriteItemModel.Station -> item.onClick
        }
        val modifier = trackrAnimateItemPlacement()
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceContainer)
            .trackrPreActivateLineAnchor(stopSharedKey, originRegistry)
            .clickable(onClick = onClick)
            .testTag(BusHomeTags.favoriteRow(item.key))
        if (item is FavoriteItemModel.Station) {
            StationTile(item, modifier)
        } else {
            Column(
                modifier.heightIn(min = if (compact) 145.dp else 112.dp).padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                when (item) {
                    is FavoriteItemModel.Stop -> {
                        val row = item.row
                        FavoriteBusTileContent(
                            lineName = row.lineName,
                            stopName = row.stopName,
                            direction = row.direction,
                            arrival = row.arrival,
                            metric = if (row.isFailed) "--" else row.arrival.readout(),
                            accent = row.groupColor?.let { groupAccentColor(it) },
                            badgeModifier = Modifier.trackrLineOriginSharedBounds(
                                key = stopSharedKey, originRegistry = originRegistry, clipShape = CircleShape,
                            ),
                        )
                        item.warningText?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    is FavoriteItemModel.Route -> {
                        val row = item.row
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            InstrumentLabel("ROUTE", Modifier.weight(1f))
                            row.groupColor?.let { SignalDot(groupAccentColor(it)) }
                            item.transferLabel?.let { InstrumentLabel(it) }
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
                        item.legCountLabel?.let { MatrixMetric(it, 22) }
                    }
                    is FavoriteItemModel.Station -> Unit
                }
            }
        }
    }
}

@Composable
private fun StationTile(item: FavoriteItemModel.Station, modifier: Modifier) {
    val row = item.row
    Row(modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.groupColor?.let { SignalDot(groupAccentColor(it)) }
                TileName(row.title)
            }
            row.warning?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when (row.status) {
                StationStatus.Failed -> Unit
                StationStatus.Loading -> Text(item.loadingLabel)
                StationStatus.NotFound -> Text(item.notFoundLabel)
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

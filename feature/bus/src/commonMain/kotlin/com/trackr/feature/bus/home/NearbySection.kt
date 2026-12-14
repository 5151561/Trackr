package com.trackr.feature.bus.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_relocate
import com.trackr.core.designsystem.resources.action_retry
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.item
import com.trackr.core.model.CardLayoutStyle
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_nearby_empty
import com.trackr.feature.bus.resources.bus_nearby_stop_detail
import com.trackr.feature.bus.resources.bus_nearby_title
import com.trackr.ui.components.arrival.LineBadge
import com.trackr.ui.components.arrival.arrivalToneColor
import com.trackr.ui.components.sort.LineSortToggle
import com.trackr.ui.layout.adaptiveTileItems
import com.trackr.ui.layout.fullWidthItem
import com.trackr.ui.layout.trackrAnimateItemPlacement
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.SharedOriginRegistry
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrLineOriginSharedBounds
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 「附近」：固定 6 个站（v3），每个站一张卡，站名一行点进站点页，下面每条线一行点进线路页。
 * 卡里的线不多，用 Column 不用 Lazy（§4.3）。
 */
internal fun LazyGridScope.nearbySection(
    state: BusHomeUiState,
    dashboard: Boolean,
    cardLayout: CardLayoutStyle = CardLayoutStyle.StandardList,
    horizontalPadding: Dp = 12.dp,
    itemSpacing: Dp = 8.dp,
    wideText: Boolean = false,
    colors: ColorScheme,
    cardShape: Shape,
    originRegistry: SharedOriginRegistry? = null,
    onEvent: (BusHomeEvent) -> Unit
) {
    fullWidthItem(key = "nearby_header", contentType = "section_header") {
        if (dashboard) DashboardNearbyHeader(state, onEvent) else SectionHeader(
            title = stringResource(BusRes.string.bus_nearby_title),
            modifier = Modifier.testTag(BusHomeTags.NEARBY_HEADER),
            trailing = if (state.nearbyCards.isNotEmpty()) {
                {
                    LineSortToggle(
                        sortByArrival = state.sortNearbyByArrival,
                        onChange = { onEvent(BusHomeEvent.SetNearbySortByArrival(it)) }
                    )
                }
            } else {
                null
            }
        )
    }

    when {
        state.nearbyCards.isEmpty() && state.isBusy -> fullWidthItem(key = "nearby_loading", contentType = "loading") {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 3.dp)
            }
        }
        state.nearbyCards.isEmpty() && state.nearbyError != null -> fullWidthItem(key = "nearby_error", contentType = "empty_hint") {
            EmptyHint(text = state.nearbyError) {
                TextButton(onClick = { onEvent(BusHomeEvent.Refresh) }) { Text(stringResource(Res.string.action_retry)) }
            }
        }
        state.nearbyCards.isEmpty() -> fullWidthItem(key = "nearby_empty", contentType = "empty_hint") {
            EmptyHint(text = stringResource(BusRes.string.bus_nearby_empty)) {
                TextButton(onClick = { onEvent(BusHomeEvent.RetryLocation) }) { Text(stringResource(Res.string.action_relocate)) }
            }
        }
        dashboard -> state.nearbyCards.forEach { stop ->
            fullWidthItem(stop.key, "nearby_stop") {
                DashboardNearbyStop(
                    stop = stop,
                    onEvent = onEvent,
                    colors = colors,
                    cardShape = cardShape,
                    modifier = Modifier.then(trackrAnimateItemPlacement()),
                    wideText = wideText,
                    originRegistry = originRegistry,
                )
            }
        }
        else -> adaptiveTileItems(
            items = state.nearbyCards,
            cardLayout = cardLayout,
            key = { it.key },
            contentType = { "nearby_stop" },
            horizontalPadding = horizontalPadding,
            itemSpacing = itemSpacing,
        ) { stop, isCompactTile ->
            NearbyStopCard(
                stop = stop,
                isCompactTile = isCompactTile,
                originRegistry = originRegistry,
                onOpenStop = { onEvent(BusHomeEvent.OpenStop(stop.open)) },
                onOpenLine = { line, sharedKey -> onEvent(BusHomeEvent.OpenLine(line.open, sharedKey)) }
            )
        }
    }
}

@Composable
private fun NearbyStopCard(
    stop: NearbyStopUi,
    isCompactTile: Boolean = false,
    originRegistry: SharedOriginRegistry? = null,
    onOpenStop: () -> Unit,
    onOpenLine: (NearbyLineUi, TrackrSharedKey.LineBadge?) -> Unit
) {
    val dimens = TrackrTheme.dimens
    val horizontalInset = if (isCompactTile) dimens.spaceM else dimens.cardPadding
    TrackrSurfaceCard(
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isCompactTile) Modifier else Modifier.padding(horizontal = dimens.screenPadding))
            .testTag(BusHomeTags.nearbyStop(stop.key))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenStop)
                    .padding(
                        start = horizontalInset,
                        end = dimens.spaceS,
                        top = dimens.spaceM,
                        bottom = if (stop.lines.isEmpty()) dimens.spaceM else dimens.spaceS
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stop.name, style = MaterialTheme.typography.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (stop.meta.isNotBlank()) {
                        Text(
                            text = stop.meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_chevron_right),
                    contentDescription = stringResource(BusRes.string.bus_nearby_stop_detail),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (stop.lines.isNotEmpty()) {
                stop.lines.forEach { line ->
                    NearbyLineRow(
                        stopKey = stop.key,
                        line = line,
                        isCompactTile = isCompactTile,
                        originRegistry = originRegistry,
                        onClick = { sharedKey -> onOpenLine(line, sharedKey) }
                    )
                }
                Spacer(modifier = Modifier.padding(bottom = dimens.spaceXs))
            }
        }
    }
}

/** 到站时间独占一行。窄磁贴中线路名和方向也分行，避免长线路名挤掉时间单位。 */
@Composable
private fun NearbyLineRow(
    stopKey: String,
    line: NearbyLineUi,
    isCompactTile: Boolean = false,
    originRegistry: SharedOriginRegistry? = null,
    onClick: (TrackrSharedKey.LineBadge?) -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val horizontalInset = if (isCompactTile) dimens.spaceM else dimens.cardPadding
    val sharedKey = line.open.lineId.takeIf { originRegistry?.denseListsEnabled == true && it.isNotBlank() }?.let { lineId ->
        TrackrSharedKey.LineBadge(
            origin = SharedOrigin.HomeNearby,
            cityId = line.open.cityId,
            lineId = lineId,
            stopId = line.open.stopId,
            instanceKey = "${stopKey}:$lineId",
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(sharedKey) }
            .padding(horizontal = horizontalInset, vertical = dimens.spaceS)
    ) {
        if (isCompactTile) {
            LineBadge(
                name = line.lineName,
                modifier = Modifier.trackrLineOriginSharedBounds(
                    key = sharedKey,
                    originRegistry = originRegistry,
                    clipShape = MaterialTheme.shapes.small,
                ),
            )
            if (line.direction.isNotBlank()) {
                Spacer(modifier = Modifier.height(dimens.spaceXs))
                Text(
                    text = line.direction,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(dimens.spaceXs))
            Text(
                text = line.arrival.big,
                style = MaterialTheme.typography.labelLarge,
                color = arrivalToneColor(line.arrival.tone),
                modifier = Modifier.align(Alignment.End)
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LineBadge(
                    name = line.lineName,
                    modifier = Modifier
                        .widthIn(max = 200.dp)
                        .trackrLineOriginSharedBounds(
                            key = sharedKey,
                            originRegistry = originRegistry,
                            clipShape = MaterialTheme.shapes.small,
                        ),
                )
                Spacer(modifier = Modifier.width(dimens.spaceS))
                Text(
                    text = line.direction,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(dimens.spaceXs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = line.arrival.big,
                    style = MaterialTheme.typography.item,
                    color = arrivalToneColor(line.arrival.tone),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (line.arrival.small.isNotBlank()) {
                    Spacer(modifier = Modifier.width(dimens.spaceS))
                    Text(
                        text = line.arrival.small,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

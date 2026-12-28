package com.trackr.feature.bus.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_edit
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.resources.action_relocate
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.domain.arrival.ArrivalTone
import com.trackr.core.model.GroupColor
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_favorites_all
import com.trackr.feature.bus.resources.bus_favorites_city_empty
import com.trackr.feature.bus.resources.bus_favorites_empty
import com.trackr.feature.bus.resources.bus_favorites_group_city_empty
import com.trackr.feature.bus.resources.bus_favorites_group_empty
import com.trackr.feature.bus.resources.bus_favorites_show_all_cities
import com.trackr.feature.bus.resources.bus_favorites_title
import com.trackr.feature.bus.resources.bus_home_create_route
import com.trackr.feature.bus.resources.bus_home_search_hint
import com.trackr.feature.bus.resources.bus_home_switch_city
import com.trackr.feature.bus.resources.bus_nearby_stop_detail
import com.trackr.feature.bus.resources.bus_nearby_title
import com.trackr.feature.bus.resources.bus_route_transfer_count
import com.trackr.feature.bus.resources.bus_station_icon
import com.trackr.feature.bus.resources.bus_station_loading
import com.trackr.feature.bus.resources.bus_station_not_found
import com.trackr.ui.components.arrival.ArrivalUi
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.SharedOriginRegistry
import com.trackr.ui.motion.TrackrSharedKey
import org.jetbrains.compose.resources.stringResource

/** 首页顶栏纯展示模型（Classic / Bento 共用单份状态、文案与回调） */
internal data class HomeHeaderModel(
    val cityName: String,
    val switchCityLabel: String,
    val searchHint: String,
    val createRouteLabel: String,
    val locateLabel: String,
    val onCityClick: () -> Unit,
    val onSearchClick: () -> Unit,
    val onCreateRouteClick: () -> Unit,
    val onLocateClick: () -> Unit,
)

@Composable
internal fun rememberHomeHeaderModel(
    state: BusHomeUiState,
    onEvent: (BusHomeEvent) -> Unit,
): HomeHeaderModel {
    val switchCityLabel = stringResource(BusRes.string.bus_home_switch_city)
    val searchHint = stringResource(BusRes.string.bus_home_search_hint)
    val createRouteLabel = stringResource(BusRes.string.bus_home_create_route)
    val locateLabel = stringResource(state.locationIssue?.actionRes ?: Res.string.action_relocate)
    val locateEvent = state.locationIssue?.actionEvent ?: BusHomeEvent.RetryLocation
    return remember(state.currentCity.cityName, switchCityLabel, searchHint, createRouteLabel, locateLabel, locateEvent, onEvent) {
        HomeHeaderModel(
            cityName = state.currentCity.cityName,
            switchCityLabel = switchCityLabel,
            searchHint = searchHint,
            createRouteLabel = createRouteLabel,
            locateLabel = locateLabel,
            onCityClick = { onEvent(BusHomeEvent.OpenCityPicker) },
            onSearchClick = { onEvent(BusHomeEvent.OpenSearch) },
            onCreateRouteClick = { onEvent(BusHomeEvent.CreateRoute) },
            onLocateClick = { onEvent(locateEvent) },
        )
    }
}

/** 首页追踪区纯展示条目：分组逻辑只计算一次 */
internal sealed interface HomeTrackingItemModel {
    data class Single(
        val card: TrackingCardUi,
        val endLabel: String,
        val proximityDots: Int,
        val bentoFilledDots: Int,
        val onOpen: () -> Unit,
        val onStop: () -> Unit,
    ) : HomeTrackingItemModel

    data class WatchGroup(
        val hero: TrackingCardUi,
        val rest: List<TrackingCardUi>,
        val watchCount: Int,
        val endLabel: String,
        val heroFilledDots: Int,
        val onOpenCard: (TrackingCardUi) -> Unit,
        val onStopAll: () -> Unit,
        val onRemoveLine: (String) -> Unit,
    ) : HomeTrackingItemModel
}

@Composable
internal fun rememberHomeTrackingItems(
    cards: List<TrackingCardUi>,
    onEvent: (BusHomeEvent) -> Unit,
): List<HomeTrackingItemModel> {
    val endLabel = stringResource(Res.string.action_end)
    return remember(cards, endLabel, onEvent) {
        if (cards.isEmpty()) return@remember emptyList()
        val groups = mutableListOf<List<TrackingCardUi>>()
        val watchIndexBySession = mutableMapOf<String, Int>()
        for (card in cards) {
            if (card.watchLineId != null) {
                val existing = watchIndexBySession[card.sessionId]
                if (existing != null) {
                    groups[existing] = groups[existing] + card
                } else {
                    watchIndexBySession[card.sessionId] = groups.size
                    groups += listOf(card)
                }
            } else {
                groups += listOf(card)
            }
        }
        groups.map { group ->
            if (group.size == 1 || group.first().watchLineId == null) {
                val card = group.first()
                HomeTrackingItemModel.Single(
                    card = card,
                    endLabel = endLabel,
                    proximityDots = when (card.arrival.tone) {
                        ArrivalTone.Go -> 5
                        ArrivalTone.Normal -> 3
                        ArrivalTone.Warn -> 2
                        ArrivalTone.Mute -> 1
                    },
                    bentoFilledDots = if (card.stopsRemaining < 0) 0 else (6 - card.stopsRemaining).coerceIn(1, 5),
                    onOpen = { onEvent(BusHomeEvent.OpenLine(card.open)) },
                    onStop = { onEvent(BusHomeEvent.StopTracking(card.sessionId, card.watchLineId)) },
                )
            } else {
                val hero = group.first()
                val rest = group.drop(1)
                HomeTrackingItemModel.WatchGroup(
                    hero = hero,
                    rest = rest,
                    watchCount = group.size,
                    endLabel = endLabel,
                    heroFilledDots = if (hero.stopsRemaining < 0) 0 else (6 - hero.stopsRemaining).coerceIn(1, 5),
                    onOpenCard = { card -> onEvent(BusHomeEvent.OpenLine(card.open)) },
                    onStopAll = { onEvent(BusHomeEvent.StopTracking(hero.sessionId, null)) },
                    onRemoveLine = { lineId -> onEvent(BusHomeEvent.StopTracking(hero.sessionId, lineId)) },
                )
            }
        }
    }
}

internal data class NearestShortcutModel(
    val name: String,
    val distanceLabel: String?,
    val onOpen: () -> Unit,
)

internal data class DashboardShortcutsModel(
    val showQuickPay: Boolean,
    val transitCodeLabel: String,
    val onQuickPayClick: () -> Unit,
    val nearest: NearestShortcutModel?,
)

@Composable
internal fun rememberDashboardShortcutsModel(
    nearbyCards: List<NearbyStopUi>,
    showQuickPay: Boolean,
    showNearest: Boolean,
    onEvent: (BusHomeEvent) -> Unit,
): DashboardShortcutsModel {
    val transitCodeLabel = stringResource(Res.string.transit_code)
    val nearestCard = remember(nearbyCards, showNearest) {
        if (showNearest) nearbyCards.minByOrNull { it.distanceMeters ?: Int.MAX_VALUE } else null
    }
    return remember(showQuickPay, transitCodeLabel, nearestCard, onEvent) {
        DashboardShortcutsModel(
            showQuickPay = showQuickPay,
            transitCodeLabel = transitCodeLabel,
            onQuickPayClick = { onEvent(BusHomeEvent.TransitCodeClicked) },
            nearest = nearestCard?.let { card ->
                NearestShortcutModel(
                    name = card.name,
                    distanceLabel = card.distanceMeters?.let(::distanceLabel),
                    onOpen = { onEvent(BusHomeEvent.OpenStop(card.open)) },
                )
            },
        )
    }
}

internal data class FavoritesGroupChipModel(
    val id: String?,
    val label: String,
    val color: GroupColor?,
    val selected: Boolean,
    val onClick: () -> Unit,
)

internal data class FavoritesHeaderModel(
    val title: String,
    val editLabel: String,
    val createRouteLabel: String,
    val showEdit: Boolean,
    val showCreate: Boolean,
    val showCityFilter: Boolean,
    val currentCityOnly: Boolean,
    val groups: List<FavoritesGroupChipModel>,
    val onEdit: () -> Unit,
    val onCreate: () -> Unit,
    val onCityFilterChange: (Boolean) -> Unit,
)

internal data class FavoritesEmptyModel(
    val text: String,
    val actionLabel: String?,
    val onAction: (() -> Unit)?,
)

internal sealed interface FavoriteItemModel {
    val key: String
    val groupColor: GroupColor?

    data class Stop(
        override val key: String,
        val row: FavoriteRowUi.Stop,
        val sharedKey: TrackrSharedKey.LineBadge?,
        val warningText: String?,
        val onClick: () -> Unit,
    ) : FavoriteItemModel {
        override val groupColor: GroupColor? get() = row.groupColor
    }

    data class Station(
        override val key: String,
        val row: FavoriteRowUi.Station,
        val loadingLabel: String,
        val notFoundLabel: String,
        val stationIconLabel: String,
        val onClick: () -> Unit,
    ) : FavoriteItemModel {
        override val groupColor: GroupColor? get() = row.groupColor
    }

    data class Route(
        override val key: String,
        val row: FavoriteRowUi.Route,
        val transferLabel: String?,
        val legCountLabel: String?,
        val onClick: () -> Unit,
    ) : FavoriteItemModel {
        override val groupColor: GroupColor? get() = row.groupColor
    }
}

internal data class FavoritesSectionModel(
    val header: FavoritesHeaderModel,
    val empty: FavoritesEmptyModel?,
    val visibleItems: List<FavoriteItemModel>,
    val canCollapse: Boolean,
    val isExpanded: Boolean,
    val hiddenCount: Int,
    val onToggleExpanded: () -> Unit,
)

@Composable
internal fun rememberFavoritesSectionModel(
    state: BusHomeUiState,
    createInHeader: Boolean,
    originRegistry: SharedOriginRegistry?,
    onEvent: (BusHomeEvent) -> Unit,
): FavoritesSectionModel {
    val title = stringResource(BusRes.string.bus_favorites_title)
    val allLabel = stringResource(BusRes.string.bus_favorites_all)
    val editLabel = stringResource(Res.string.action_edit)
    val createRouteLabel = stringResource(BusRes.string.bus_home_create_route)
    val loadingLabel = stringResource(BusRes.string.bus_station_loading)
    val notFoundLabel = stringResource(BusRes.string.bus_station_not_found)
    val stationIconLabel = stringResource(BusRes.string.bus_station_icon)
    val showAllCitiesLabel = stringResource(BusRes.string.bus_favorites_show_all_cities)
    val emptyText = when {
        state.favoriteRows.isNotEmpty() -> ""
        state.favoriteItems.isEmpty() -> stringResource(BusRes.string.bus_favorites_empty)
        state.favoritesCurrentCityOnly && state.selectedGroupId == null ->
            stringResource(BusRes.string.bus_favorites_city_empty)
        state.favoritesCurrentCityOnly && state.favoriteItems.any { it.groupId == state.selectedGroupId } ->
            stringResource(BusRes.string.bus_favorites_group_city_empty)
        else -> stringResource(BusRes.string.bus_favorites_group_empty)
    }
    val transferLabels = state.favoriteRows.filterIsInstance<FavoriteRowUi.Route>()
        .associate { row ->
            row.key to if (row.legCount > 1) {
                stringResource(BusRes.string.bus_route_transfer_count, row.legCount - 1)
            } else {
                null
            }
        }
    return remember(
        state.favoriteItems,
        state.favoriteGroups,
        state.selectedGroupId,
        state.favoritesCurrentCityOnly,
        state.hasOtherCityFavorites,
        state.favoriteRows,
        state.isFavoritesExpanded,
        createInHeader,
        originRegistry,
        title,
        allLabel,
        editLabel,
        createRouteLabel,
        loadingLabel,
        notFoundLabel,
        stationIconLabel,
        showAllCitiesLabel,
        emptyText,
        transferLabels,
        onEvent,
    ) {
        val hasAny = state.favoriteItems.isNotEmpty() || state.favoriteGroups.isNotEmpty()
        val showCityFilter = state.favoritesCurrentCityOnly || state.hasOtherCityFavorites
        val groups = buildList {
            add(
                FavoritesGroupChipModel(
                    id = null,
                    label = allLabel,
                    color = null,
                    selected = state.selectedGroupId == null,
                    onClick = { onEvent(BusHomeEvent.SelectGroup(null)) },
                )
            )
            state.favoriteGroups.forEach { group ->
                add(
                    FavoritesGroupChipModel(
                        id = group.id,
                        label = group.name,
                        color = group.color,
                        selected = state.selectedGroupId == group.id,
                        onClick = { onEvent(BusHomeEvent.SelectGroup(group.id)) },
                    )
                )
            }
        }
        val filteredOutByCity = state.favoritesCurrentCityOnly && state.favoriteItems.isNotEmpty() && (
            state.selectedGroupId == null || state.favoriteItems.any { it.groupId == state.selectedGroupId }
            )
        val totalCount = state.favoriteRows.size
        val canCollapse = totalCount > COLLAPSED_FAVORITES_LIMIT
        val visibleRows = if (canCollapse && !state.isFavoritesExpanded) {
            state.favoriteRows.take(COLLAPSED_FAVORITES_LIMIT)
        } else {
            state.favoriteRows
        }
        val items = visibleRows.map { row ->
            when (row) {
                is FavoriteRowUi.Stop -> {
                    val sharedKey = row.open.lineId.takeIf { originRegistry != null && it.isNotBlank() }?.let { lineId ->
                        TrackrSharedKey.LineBadge(
                            origin = SharedOrigin.HomeFavorite,
                            cityId = row.open.cityId,
                            lineId = lineId,
                            stopId = row.open.stopId,
                            instanceKey = row.key,
                        )
                    }
                    FavoriteItemModel.Stop(
                        key = row.key,
                        row = row,
                        sharedKey = sharedKey,
                        warningText = if (row.isFailed) row.arrival.big else row.warning,
                        onClick = { onEvent(BusHomeEvent.OpenLine(row.open, sharedKey)) },
                    )
                }

                is FavoriteRowUi.Station -> FavoriteItemModel.Station(
                    key = row.key,
                    row = row,
                    loadingLabel = loadingLabel,
                    notFoundLabel = notFoundLabel,
                    stationIconLabel = stationIconLabel,
                    onClick = { onEvent(BusHomeEvent.OpenStop(row.open)) },
                )

                is FavoriteRowUi.Route -> FavoriteItemModel.Route(
                    key = row.key,
                    row = row,
                    transferLabel = transferLabels[row.key],
                    legCountLabel = when {
                        row.legCount <= 0 -> null
                        row.legCount == 1 -> "1 LEG"
                        else -> "${row.legCount} LEGS"
                    },
                    onClick = { onEvent(BusHomeEvent.OpenRoute(row.routeId)) },
                )
            }
        }
        FavoritesSectionModel(
            header = FavoritesHeaderModel(
                title = title,
                editLabel = editLabel,
                createRouteLabel = createRouteLabel,
                showEdit = hasAny,
                showCreate = !createInHeader,
                showCityFilter = showCityFilter,
                currentCityOnly = state.favoritesCurrentCityOnly,
                groups = groups,
                onEdit = { onEvent(BusHomeEvent.EditFavorites) },
                onCreate = { onEvent(BusHomeEvent.CreateRoute) },
                onCityFilterChange = { onEvent(BusHomeEvent.SetFavoritesCurrentCityOnly(it)) },
            ),
            empty = if (state.favoriteRows.isEmpty()) {
                FavoritesEmptyModel(
                    text = emptyText,
                    actionLabel = if (filteredOutByCity) showAllCitiesLabel else null,
                    onAction = if (filteredOutByCity) {
                        { onEvent(BusHomeEvent.SetFavoritesCurrentCityOnly(false)) }
                    } else null,
                )
            } else null,
            visibleItems = items,
            canCollapse = canCollapse,
            isExpanded = state.isFavoritesExpanded,
            hiddenCount = (totalCount - COLLAPSED_FAVORITES_LIMIT).coerceAtLeast(0),
            onToggleExpanded = { onEvent(BusHomeEvent.ToggleFavoritesExpanded) },
        )
    }
}

internal data class NearbyHeaderModel(
    val title: String,
    val showSort: Boolean,
    val sortByArrival: Boolean,
    val onSortChange: (Boolean) -> Unit,
)

internal data class NearbyLineModel(
    val key: String,
    val lineName: String,
    val direction: String,
    val arrival: ArrivalUi,
    val sharedKey: TrackrSharedKey.LineBadge?,
    val onClick: () -> Unit,
)

internal data class NearbyStopModel(
    val key: String,
    val name: String,
    val meta: String,
    val infoLabel: String,
    val stopDetailLabel: String,
    val lines: List<NearbyLineModel>,
    val onOpenStop: () -> Unit,
)

internal data class NearbySectionModel(
    val header: NearbyHeaderModel,
    val showLoading: Boolean,
    val errorText: String?,
    val showEmpty: Boolean,
    val stops: List<NearbyStopModel>,
    val onRetry: () -> Unit,
    val onRelocate: () -> Unit,
)

@Composable
internal fun rememberNearbySectionModel(
    state: BusHomeUiState,
    originRegistry: SharedOriginRegistry?,
    onEvent: (BusHomeEvent) -> Unit,
): NearbySectionModel {
    val title = stringResource(BusRes.string.bus_nearby_title)
    val stopDetailLabel = stringResource(BusRes.string.bus_nearby_stop_detail)
    return remember(
        state.nearbyCards,
        state.sortNearbyByArrival,
        state.isBusy,
        state.nearbyError,
        originRegistry,
        title,
        stopDetailLabel,
        onEvent,
    ) {
        val stops = state.nearbyCards.map { stop ->
            val infoLabel = BusHomeMapper.joinDot(
                stop.distanceMeters?.let(::distanceLabel).orEmpty(),
                when (stop.lines.size) {
                    0 -> ""
                    1 -> "1 LINE"
                    else -> "${stop.lines.size} LINES"
                },
                stop.subway,
            )
            NearbyStopModel(
                key = stop.key,
                name = stop.name,
                meta = stop.meta,
                infoLabel = infoLabel,
                stopDetailLabel = stopDetailLabel,
                lines = stop.lines.map { line ->
                    val sharedKey = line.open.lineId.takeIf { originRegistry?.denseListsEnabled == true && it.isNotBlank() }?.let { lineId ->
                        TrackrSharedKey.LineBadge(
                            origin = SharedOrigin.HomeNearby,
                            cityId = line.open.cityId,
                            lineId = lineId,
                            stopId = line.open.stopId,
                            instanceKey = "${stop.key}:$lineId",
                        )
                    }
                    NearbyLineModel(
                        key = line.key,
                        lineName = line.lineName,
                        direction = line.direction,
                        arrival = line.arrival,
                        sharedKey = sharedKey,
                        onClick = { onEvent(BusHomeEvent.OpenLine(line.open, sharedKey)) },
                    )
                },
                onOpenStop = { onEvent(BusHomeEvent.OpenStop(stop.open)) },
            )
        }
        NearbySectionModel(
            header = NearbyHeaderModel(
                title = title,
                showSort = state.nearbyCards.isNotEmpty(),
                sortByArrival = state.sortNearbyByArrival,
                onSortChange = { onEvent(BusHomeEvent.SetNearbySortByArrival(it)) },
            ),
            showLoading = state.nearbyCards.isEmpty() && state.isBusy,
            errorText = if (state.nearbyCards.isEmpty()) state.nearbyError else null,
            showEmpty = state.nearbyCards.isEmpty() && !state.isBusy && state.nearbyError == null,
            stops = stops,
            onRetry = { onEvent(BusHomeEvent.Refresh) },
            onRelocate = { onEvent(BusHomeEvent.RetryLocation) },
        )
    }
}

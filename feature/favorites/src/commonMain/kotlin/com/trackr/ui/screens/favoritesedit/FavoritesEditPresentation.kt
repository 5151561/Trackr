package com.trackr.ui.screens.favoritesedit

import androidx.compose.runtime.Composable
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.group_none
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.GroupColor
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.displayLineName
import com.trackr.feature.favorites.resources.Res as FavoritesRes
import com.trackr.feature.favorites.resources.fav_edit_delete_favorite
import com.trackr.feature.favorites.resources.fav_edit_delete_group_action
import com.trackr.feature.favorites.resources.fav_edit_drag
import com.trackr.feature.favorites.resources.fav_edit_edit_group
import com.trackr.feature.favorites.resources.fav_edit_groups_kicker_label
import com.trackr.feature.favorites.resources.fav_edit_items_kicker_label
import com.trackr.feature.favorites.resources.fav_edit_kind_route
import com.trackr.feature.favorites.resources.fav_edit_kind_station
import com.trackr.feature.favorites.resources.fav_edit_new_group
import com.trackr.feature.favorites.resources.fav_edit_no_routes
import com.trackr.feature.favorites.resources.fav_edit_route_count
import com.trackr.feature.favorites.resources.fav_edit_route_transfers
import com.trackr.feature.favorites.resources.fav_edit_section_favorites
import com.trackr.feature.favorites.resources.fav_edit_section_groups
import com.trackr.feature.favorites.resources.fav_edit_station_detail
import com.trackr.feature.favorites.resources.fav_edit_stop_title
import org.jetbrains.compose.resources.stringResource

/** 编辑收藏页的纯展示模型（业务判断与文案只计算一次，Classic / Bento 共用）。 */
internal data class FavoritesEditSectionHeaderModel(
    val title: String,
    val bentoLabel: String,
    val bentoCountText: String? = null,
    val actionLabel: String? = null,
    val actionTestTag: String? = null,
    val onAction: (() -> Unit)? = null,
)

internal data class FavoriteGroupRowModel(
    val id: String,
    val name: String,
    val color: GroupColor?,
    val itemCount: Int,
    val classicCountText: String,
    val bentoCountText: String,
    val dragDescription: String,
    val editDescription: String,
    val deleteDescription: String,
    val isLast: Boolean,
    val onEdit: () -> Unit,
    val onDelete: () -> Unit,
)

internal enum class FavoriteRowKind { Stop, Station, Route }

internal data class FavoriteItemRowModel(
    val key: String,
    val kind: FavoriteRowKind,
    val badgeText: String,
    val classicTitle: String,
    val bentoTitle: String,
    val classicSubtitle: String,
    val bentoDetail: String,
    val groupName: String,
    val groupColor: GroupColor?,
    val deleteDescription: String,
    val onClick: () -> Unit,
    val onDelete: () -> Unit,
)

private fun TransitGroup.displayTitle(): String =
    name.trim().ifBlank { "$originStopName → $destinationStopName" }

@Composable
internal fun rememberGroupsHeaderModel(
    onCreateGroup: () -> Unit,
): FavoritesEditSectionHeaderModel {
    return FavoritesEditSectionHeaderModel(
        title = stringResource(FavoritesRes.string.fav_edit_section_groups),
        bentoLabel = "GROUPS · " + stringResource(FavoritesRes.string.fav_edit_groups_kicker_label),
        actionLabel = "+ " + stringResource(FavoritesRes.string.fav_edit_new_group),
        actionTestTag = "btn_create_favorite_group",
        onAction = onCreateGroup,
    )
}

@Composable
internal fun rememberFavoritesHeaderModel(
    itemCount: Int,
): FavoritesEditSectionHeaderModel {
    return FavoritesEditSectionHeaderModel(
        title = stringResource(FavoritesRes.string.fav_edit_section_favorites),
        bentoLabel = "ALL ITEMS · " + stringResource(FavoritesRes.string.fav_edit_items_kicker_label),
        bentoCountText = "$itemCount TOTAL",
    )
}

@Composable
internal fun rememberFavoriteGroupRowModels(
    groups: List<FavoriteGroup>,
    itemCountByGroupId: Map<String?, Int>,
    onEditGroup: (FavoriteGroup) -> Unit,
    onDeleteGroup: (FavoriteGroup) -> Unit,
): Map<String, FavoriteGroupRowModel> {
    val dragDesc = stringResource(FavoritesRes.string.fav_edit_drag)
    val editDesc = stringResource(FavoritesRes.string.fav_edit_edit_group)
    val deleteDesc = stringResource(FavoritesRes.string.fav_edit_delete_group_action)
    val noRoutesLabel = stringResource(FavoritesRes.string.fav_edit_no_routes)

    return buildMap(groups.size) {
        groups.forEachIndexed { index, group ->
            val count = itemCountByGroupId[group.id] ?: 0
            put(
                group.id,
                FavoriteGroupRowModel(
                    id = group.id,
                    name = group.name,
                    color = group.color,
                    itemCount = count,
                    classicCountText = if (count == 0) noRoutesLabel else stringResource(FavoritesRes.string.fav_edit_route_count, count),
                    bentoCountText = "$count ITEMS",
                    dragDescription = dragDesc,
                    editDescription = editDesc,
                    deleteDescription = deleteDesc,
                    isLast = index == groups.lastIndex,
                    onEdit = { onEditGroup(group) },
                    onDelete = { onDeleteGroup(group) },
                ),
            )
        }
    }
}

@Composable
internal fun rememberFavoriteItemRowModels(
    items: List<FavoriteItem>,
    groupById: Map<String, FavoriteGroup>,
    onClickItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
): Map<String, FavoriteItemRowModel> {
    val noGroupLabel = stringResource(Res.string.group_none)
    val deleteDesc = stringResource(FavoritesRes.string.fav_edit_delete_favorite)
    val stationKind = stringResource(FavoritesRes.string.fav_edit_kind_station)
    val routeKind = stringResource(FavoritesRes.string.fav_edit_kind_route)
    val stationDetail = stringResource(FavoritesRes.string.fav_edit_station_detail)

    return buildMap(items.size) {
        items.forEach { item ->
            val group = groupById[item.groupId]
            val groupName = group?.name ?: noGroupLabel
            val model = when (item) {
                is FavoriteItem.Stop -> FavoriteItemRowModel(
                    key = item.key,
                    kind = FavoriteRowKind.Stop,
                    badgeText = item.stop.displayLineName,
                    classicTitle = stringResource(FavoritesRes.string.fav_edit_stop_title, item.stop.targetStopName),
                    bentoTitle = item.stop.targetStopName,
                    classicSubtitle = groupName,
                    bentoDetail = "→ ${item.stop.endStop}",
                    groupName = groupName,
                    groupColor = group?.color,
                    deleteDescription = deleteDesc,
                    onClick = { onClickItem(item.key) },
                    onDelete = { onDeleteItem(item.key) },
                )
                is FavoriteItem.Station -> FavoriteItemRowModel(
                    key = item.key,
                    kind = FavoriteRowKind.Station,
                    badgeText = stationKind,
                    classicTitle = item.station.stopName,
                    bentoTitle = listOf(item.station.stopName, item.station.platformLabel)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    classicSubtitle = buildString {
                        if (item.station.platformLabel.isNotBlank()) {
                            append(item.station.platformLabel)
                            append(" · ")
                        }
                        append(groupName)
                    },
                    bentoDetail = stationDetail,
                    groupName = groupName,
                    groupColor = group?.color,
                    deleteDescription = deleteDesc,
                    onClick = { onClickItem(item.key) },
                    onDelete = { onDeleteItem(item.key) },
                )
                is FavoriteItem.Route -> {
                    val title = item.route.displayTitle()
                    val transferSuffix = if (item.route.legs.size > 1) {
                        " · " + stringResource(FavoritesRes.string.fav_edit_route_transfers, item.route.legs.size - 1)
                    } else {
                        ""
                    }
                    FavoriteItemRowModel(
                        key = item.key,
                        kind = FavoriteRowKind.Route,
                        badgeText = routeKind,
                        classicTitle = title,
                        bentoTitle = title,
                        classicSubtitle = "${item.route.originStopName} → ${item.route.destinationStopName} · $groupName",
                        bentoDetail = item.route.legs.mapNotNull { it.primaryLine?.lineName }.joinToString(" › ") + transferSuffix,
                        groupName = groupName,
                        groupColor = group?.color,
                        deleteDescription = deleteDesc,
                        onClick = { onClickItem(item.key) },
                        onDelete = { onDeleteItem(item.key) },
                    )
                }
            }
            put(item.key, model)
        }
    }
}

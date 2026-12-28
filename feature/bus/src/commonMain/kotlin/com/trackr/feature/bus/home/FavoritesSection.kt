package com.trackr.feature.bus.home

import com.trackr.ui.components.arrival.FavoriteBusRowContent
import com.trackr.core.designsystem.theme.CollectionRenderer
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_edit
import com.trackr.core.designsystem.resources.ic_arrow_drop_down
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_place
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.groupAccentColor
import com.trackr.core.designsystem.theme.item
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_favorites_all
import com.trackr.feature.bus.resources.bus_favorites_all_cities
import com.trackr.feature.bus.resources.bus_favorites_city_empty
import com.trackr.feature.bus.resources.bus_favorites_collapse
import com.trackr.feature.bus.resources.bus_favorites_current_city_only
import com.trackr.feature.bus.resources.bus_favorites_empty
import com.trackr.feature.bus.resources.bus_favorites_expand
import com.trackr.feature.bus.resources.bus_favorites_group_city_empty
import com.trackr.feature.bus.resources.bus_favorites_group_empty
import com.trackr.feature.bus.resources.bus_favorites_show_all_cities
import com.trackr.feature.bus.resources.bus_favorites_title
import com.trackr.feature.bus.resources.bus_station_icon
import com.trackr.feature.bus.resources.bus_station_loading
import com.trackr.feature.bus.resources.bus_station_not_found
import com.trackr.ui.components.arrival.ArrivalTrailing
import com.trackr.ui.components.arrival.LineBadge
import com.trackr.ui.icons.TrackrIcons
import androidx.compose.foundation.lazy.grid.items
import com.trackr.ui.layout.fullWidthItem
import com.trackr.ui.layout.trackrAnimateItemPlacement
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.SharedOriginRegistry
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrLineOriginSharedBounds
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 收藏栏折叠时默认显示的行数（issue #61）；超过此数量才折叠并显示底部「展开全部 / 收起」 */
internal const val COLLAPSED_FAVORITES_LIMIT = 4

/**
 * 「收藏」：车、站、路线一个列表（key = `stop_x` / `route_x` / `station_x`，contentType 三种）；
 * 有分组时上面一排 chips（全部 + 各分组），右上角「全部城市 / 仅本市」筛选（有跨城收藏或已开启时出现）+「编辑」；
 * 超过 [COLLAPSED_FAVORITES_LIMIT] 条时默认折叠，底部点「展开全部 / 收起」（issue #61）。
 */
internal fun LazyGridScope.favoritesSection(
    model: FavoritesSectionModel,
    style: CollectionRenderer,
    compactTiles: Boolean = false,
    colors: ColorScheme,
    cardShape: Shape,
    originRegistry: SharedOriginRegistry? = null,
) {
    val header = model.header

    fullWidthItem(key = "fav_header", contentType = "section_header") {
        style.Render(bento = {
            DashboardFavoritesHeader(header)
        }, classic = {
            SectionHeader(
                title = header.title,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (header.showCityFilter) {
                            FavoritesCityFilterToggle(
                                currentCityOnly = header.currentCityOnly,
                                onChange = header.onCityFilterChange,
                            )
                        }
                        if (header.showCreate) TextButton(
                            onClick = header.onCreate,
                            modifier = Modifier.testTag("btn_home_create_route")
                        ) { Text(header.createRouteLabel) }
                        if (header.showEdit) {
                            TextButton(
                                onClick = header.onEdit,
                                modifier = Modifier.testTag(BusHomeTags.EDIT_FAVORITES)
                            ) { Text(header.editLabel) }
                        }
                    }
                }
            )
        })
    }

    if (style.groupFilterInHeader && header.showCityFilter) {
        fullWidthItem(key = "fav_cities", contentType = "fav_cities") {
            FavoritesCityFilterToggle(header.currentCityOnly, header.onCityFilterChange)
        }
    }
    if (!style.groupFilterInHeader && header.groups.size > 1) {
        fullWidthItem(key = "fav_chips", contentType = "fav_chips") {
            GroupChips(groups = header.groups)
        }
    }

    val empty = model.empty
    if (empty != null) {
        fullWidthItem(key = "fav_empty", contentType = "empty_hint") {
            EmptyHint(
                text = empty.text,
                action = if (empty.actionLabel != null && empty.onAction != null) {
                    {
                        TextButton(
                            onClick = empty.onAction,
                            modifier = Modifier.testTag(BusHomeTags.FAVORITES_SHOW_ALL_CITIES)
                        ) {
                            Text(empty.actionLabel)
                        }
                    }
                } else null
            )
        }
    } else {
        style.appendItems(bento = {
            dashboardFavorites(model.visibleItems, compactTiles, colors, cardShape, originRegistry)
        }, classic = {
            items(
                items = model.visibleItems,
                key = { it.key },
                span = { GridItemSpan(maxLineSpan) },
                contentType = {
                    when (it) {
                        is FavoriteItemModel.Stop -> "fav_stop"
                        is FavoriteItemModel.Route -> "fav_route"
                        is FavoriteItemModel.Station -> "fav_station"
                    }
                },
            ) { item ->
                Box(trackrAnimateItemPlacement()) {
                    when (item) {
                        is FavoriteItemModel.Stop -> FavoriteStopRow(
                            item = item,
                            originRegistry = originRegistry,
                        )
                        is FavoriteItemModel.Route -> FavoriteRouteRow(item = item)
                        is FavoriteItemModel.Station -> FavoriteStationRow(item = item)
                    }
                }
            }
        })

        if (model.canCollapse) {
            fullWidthItem(key = "fav_expand_toggle", contentType = "fav_expand_toggle") {
                SectionExpandToggle(
                    expanded = model.isExpanded,
                    hiddenCount = model.hiddenCount,
                    tag = BusHomeTags.FAVORITES_EXPAND_TOGGLE,
                    onClick = model.onToggleExpanded
                )
            }
        }
    }
}

/** 收藏栏按城市筛选下拉（issue #61）：和下方「附近」的 `LineSortToggle` 同款轻量小字 + 下拉菜单 */
@Composable
private fun FavoritesCityFilterToggle(
    currentCityOnly: Boolean,
    onChange: (Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val allCitiesLabel = stringResource(BusRes.string.bus_favorites_all_cities)
    val currentCityLabel = stringResource(BusRes.string.bus_favorites_current_city_only)
    Box {
        TextButton(
            onClick = { expanded = true },
            contentPadding = PaddingValues(start = 8.dp, end = 2.dp),
            modifier = Modifier.testTag(BusHomeTags.FAVORITES_CITY_FILTER_TRIGGER)
        ) {
            Text(
                text = if (currentCityOnly) currentCityLabel else allCitiesLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (currentCityOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = vectorResource(Res.drawable.ic_arrow_drop_down),
                contentDescription = null,
                tint = if (currentCityOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CityFilterOption(
                label = allCitiesLabel,
                selected = !currentCityOnly,
                tag = BusHomeTags.FAVORITES_CITY_FILTER_ALL
            ) {
                expanded = false
                if (currentCityOnly) onChange(false)
            }
            CityFilterOption(
                label = currentCityLabel,
                selected = currentCityOnly,
                tag = BusHomeTags.FAVORITES_CITY_FILTER_CURRENT
            ) {
                expanded = false
                if (!currentCityOnly) onChange(true)
            }
        }
    }
}

@Composable
private fun CityFilterOption(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        trailingIcon = if (selected) {
            { Icon(TrackrIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        modifier = Modifier.testTag(tag)
    )
}

/** 收藏栏、本城线路底部「展开全部（还有 N 条） ⌄」/「收起 ⌃」轻按钮 */
@Composable
internal fun SectionExpandToggle(
    expanded: Boolean,
    hiddenCount: Int,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TrackrTheme.dimens.screenPadding),
        contentAlignment = Alignment.Center
    ) {
        TextButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier.testTag(tag)
        ) {
            Text(
                text = if (expanded) {
                    stringResource(BusRes.string.bus_favorites_collapse)
                } else {
                    stringResource(BusRes.string.bus_favorites_expand, hiddenCount)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = vectorResource(Res.drawable.ic_arrow_drop_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (expanded) 180f else 0f)
            )
        }
    }
}

@Composable
private fun GroupChips(groups: List<FavoritesGroupChipModel>) {
    val dimens = TrackrTheme.dimens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS)
    ) {
        groups.forEach { group ->
            FilterChip(
                selected = group.selected,
                onClick = group.onClick,
                label = { Text(group.label) },
                // 设了颜色的分组前面一个色点，和下面卡片左边的色条对得上
                leadingIcon = if (group.id != null && group.color != null) {
                    {
                        Box(
                            modifier = Modifier
                                .size(GroupDotSize)
                                .clip(CircleShape)
                                .background(groupAccentColor(group.color))
                                .testTag(BusHomeTags.groupChipDot(group.id))
                        )
                    }
                } else null,
                modifier = Modifier.testTag(BusHomeTags.groupChip(group.id))
            )
        }
    }
}

/** 收藏的车：标准单列为「线路号 | 站名与方向 | 到站」 */
@Composable
private fun FavoriteStopRow(
    item: FavoriteItemModel.Stop,
    originRegistry: SharedOriginRegistry? = null,
) {
    val row = item.row
    val accent = row.groupColor?.let { groupAccentColor(it) }
    val tag = BusHomeTags.favoriteRow(row.key)
    val badgeModifier = Modifier.trackrLineOriginSharedBounds(
        key = item.sharedKey,
        originRegistry = originRegistry,
        clipShape = MaterialTheme.shapes.small,
    )
    RowCard(onClick = item.onClick, testTag = tag, accent = accent) {
        FavoriteBusRowContent(row.lineName, row.boardText, row.direction, row.arrival, badgeModifier)
    }
}

/**
 * 收藏的站（issue #47，设计稿方案 A「一行」）：绿色图钉 |「科技园站 · 往北」「19 2 分 · 325 4 分 · M194 9 分」| 最先到那辆。
 * 整行点开站点页（停在默认站台）。
 */
@Composable
private fun FavoriteStationRow(item: FavoriteItemModel.Station) {
    val row = item.row
    val accent = row.groupColor?.let { groupAccentColor(it) }
    val tag = BusHomeTags.favoriteRow(row.key)
    RowCard(onClick = item.onClick, testTag = tag, accent = accent) {
        StationBadge(muted = row.status == StationStatus.NotFound, contentDescription = item.stationIconLabel)
        Spacer(modifier = Modifier.width(TrackrTheme.dimens.spaceM))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.item,
                color = if (row.status == StationStatus.NotFound) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            row.warning?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when (row.status) {
                StationStatus.Failed -> Unit
                StationStatus.Ready -> StationLinesText(row.lines)
                StationStatus.Loading -> SubText(item.loadingLabel)
                StationStatus.NotFound -> SubText(item.notFoundLabel)
            }
        }
        row.arrival?.let { arrival ->
            Spacer(modifier = Modifier.width(TrackrTheme.dimens.spaceS))
            ArrivalTrailing(arrival = arrival)
        }
        if (row.status == StationStatus.NotFound) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 「19 2 分 · 325 4 分 · M194 9 分」：线路号加粗，放不下就截掉 */
@Composable
private fun StationLinesText(lines: List<StationLineUi>) {
    val emphasis = MaterialTheme.colorScheme.onSurface
    val text = buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            if (index > 0) append("  ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = emphasis)) { append(line.lineName) }
            if (line.short.isNotBlank()) {
                append(" ")
                append(line.short)
            }
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun SubText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** 收藏的站的徽标：绿底图钉，和蓝色线路号、路线图标区分开；站查不到时灰色 */
@Composable
internal fun StationBadge(
    muted: Boolean = false,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (muted) MaterialTheme.colorScheme.surfaceVariant else TrackrTheme.colors.goContainer,
        contentColor = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else TrackrTheme.colors.go,
        modifier = modifier
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_place),
                contentDescription = contentDescription ?: stringResource(BusRes.string.bus_station_icon),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 收藏的路线：「家 → 公司」「325 › 19 · 换乘 1 次」 */
@Composable
private fun FavoriteRouteRow(item: FavoriteItemModel.Route) {
    val row = item.row
    val accent = row.groupColor?.let { groupAccentColor(it) }
    val tag = BusHomeTags.favoriteRow(row.key)
    RowCard(onClick = item.onClick, testTag = tag, accent = accent) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = row.title, style = MaterialTheme.typography.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (row.linesText.isNotBlank()) {
                Text(
                    text = row.linesText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 分组颜色的色点（chip 前） */
private val GroupDotSize = 10.dp

/** 卡片左边分组颜色色条的宽度 */
private val AccentStripeWidth = 4.dp

/**
 * 一行一张卡（圆角 16，页面左右 12）。
 * @param accent 收藏所在分组的颜色（issue #38）：卡片左边画一条色条（跟着圆角裁），null 不画
 */
@Composable
internal fun RowCard(
    onClick: () -> Unit,
    testTag: String,
    accent: Color? = null,
    content: @Composable RowScope.() -> Unit
) {
    val dimens = TrackrTheme.dimens
    TrackrSurfaceCard(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (accent != null) {
                        Modifier
                            .drawBehind { drawRect(color = accent, size = Size(AccentStripeWidth.toPx(), size.height)) }
                            .testTag(BusHomeTags.accentStripe(testTag))
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = dimens.cardPadding, vertical = dimens.spaceM),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/** 空状态提示 */
@Composable
internal fun EmptyHint(text: String, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TrackrTheme.dimens.screenPadding + 4.dp, vertical = TrackrTheme.dimens.spaceS)
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action?.invoke()
    }
}

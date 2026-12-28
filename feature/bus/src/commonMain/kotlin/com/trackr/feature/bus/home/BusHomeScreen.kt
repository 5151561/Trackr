package com.trackr.feature.bus.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.components.common.TrackrPullToRefreshBox
import com.trackr.ui.motion.LocalSharedOriginRegistry
import com.trackr.ui.perf.trackrLayoutTrace
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.trackr.ui.components.message.HostMessage
import com.trackr.ui.components.message.UserMessageHost
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_arrow_drop_down
import com.trackr.core.designsystem.resources.ic_search
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.feature.bus.citypicker.CityPickerBottomSheet
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_home_search_hint
import com.trackr.feature.bus.resources.bus_home_switch_city
import com.trackr.ui.components.transitcode.TransitCodeChooserSheet
import com.trackr.ui.components.transitcode.TransitCodeFab
import com.trackr.ui.components.transitcode.rememberTransitCodeFabState
import com.trackr.ui.bottombar.LocalBottomBarCollapseOffset
import kotlin.math.roundToInt
import com.trackr.ui.layout.fullWidthItem
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 测试用的 tag */
internal object BusHomeTags {
    const val LIST = "bus_home_list"
    const val CITY_TITLE = "bus_home_city"
    const val LOCATE = "bus_home_locate"
    const val QUICK_PAY = "bus_home_quick_pay"
    const val NEAREST = "bus_home_nearest"
    const val SEARCH = "bus_home_search"
    const val TRACKING_CARD = "bus_home_tracking"
    const val STOP_TRACKING = "bus_home_stop_tracking"
    const val EDIT_FAVORITES = "bus_home_edit_favorites"
    const val FAVORITES_CITY_FILTER_TRIGGER = "bus_home_fav_city_filter"
    const val FAVORITES_CITY_FILTER_ALL = "bus_home_fav_city_all"
    const val FAVORITES_CITY_FILTER_CURRENT = "bus_home_fav_city_current"
    const val FAVORITES_EXPAND_TOGGLE = "bus_home_fav_expand_toggle"
    const val CITY_LINES_EXPAND_TOGGLE = "bus_home_city_lines_expand_toggle"
    const val FAVORITES_SHOW_ALL_CITIES = "bus_home_fav_show_all_cities"
    const val NEARBY_HEADER = "bus_home_nearby_header"
    fun favoriteRow(key: String) = "bus_home_fav_$key"
    fun groupChip(id: String?) = "bus_home_group_${id ?: "all"}"

    /** 分组 chip 前的色点（分组设了颜色才有） */
    fun groupChipDot(id: String) = "bus_home_group_dot_$id"

    /** 卡片左边的分组色条，[cardTag] 是那张卡的 testTag */
    fun accentStripe(cardTag: String) = "${cardTag}_accent"
    fun nearbyStop(key: String) = "bus_home_nearby_$key"
}

/**
 * 公交首页（无状态）：顶栏城市名、搜索、追踪卡、收藏（车、站、路线合一列表 + 分组 chips）、附近 6 个站、
 * 本城线路（数据源支持时才有，默认折叠成 3 条），
 * 右下角「乘车码」悬浮按钮（往下滑缩小、往上滑展开）。下拉刷新。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusHomeScreen(
    state: BusHomeUiState,
    onEvent: (BusHomeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val kit = TrackrTheme.kit
    val fixedHeader = kit.homeHeader.fixed
    val inlineCode = kit.inlineTransitCode
    val showFab = state.showTransitCodeButton && !inlineCode
    val fabState = if (showFab) rememberTransitCodeFabState() else null
    // 「本城线路」展开没有：纯界面状态，换城市后回到折叠
    var cityLinesExpanded by rememberSaveable(state.currentCity.cityId) { mutableStateOf(false) }
    // 标题栏和「我的」页一样，用 Material3 原生的滚动折叠：往下滑收成一条，往上滑展开（Dashboard 顶栏不折叠，跳过分配）
    val topBarScrollBehavior = if (fixedHeader) null else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val wideText = LocalDensity.current.fontScale > 1.25f
    val originRegistry = LocalSharedOriginRegistry.current
    val homeHeaderModel = rememberHomeHeaderModel(state, onEvent)
    val trackingModels = rememberHomeTrackingItems(state.trackingCards, onEvent)
    val showQuickPay = inlineCode && state.showTransitCodeButton
    val showNearest = kit.showNearestShortcut && state.nearbyCards.isNotEmpty()
    val shortcutsModel = rememberDashboardShortcutsModel(state.nearbyCards, showQuickPay, showNearest, onEvent)
    val favoritesModel = rememberFavoritesSectionModel(
        state = state,
        createInHeader = fixedHeader,
        originRegistry = originRegistry,
        onEvent = onEvent,
    )
    val nearbyModel = rememberNearbySectionModel(
        state = state,
        originRegistry = originRegistry,
        onEvent = onEvent,
    )

    Scaffold(
        modifier = modifier
            .then(if (fabState != null) Modifier.nestedScroll(fabState.nestedScrollConnection) else Modifier)
            .then(if (topBarScrollBehavior != null) Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection) else Modifier),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            kit.homeHeader.Render(bento = {
                DashboardTopBar(homeHeaderModel)
            }, classic = {
                BusHomeTopBar(
                    model = homeHeaderModel,
                    scrollBehavior = topBarScrollBehavior!!
                )
            })
        },
        floatingActionButton = {
            // 「我的」里关掉了就不显示（用 NFC 刷卡的人嫌它挡住列表最后几条）
            if (showFab && fabState != null) {
                val bottomBarCollapseOffset = LocalBottomBarCollapseOffset.current
                TransitCodeFab(
                    expanded = fabState.expanded,
                    onClick = { onEvent(BusHomeEvent.TransitCodeClicked) },
                    // 底栏（页签）盖在页面上面，按钮要让开它；底栏收起时再把它挪到系统导航栏上方
                    modifier = Modifier
                        .padding(bottom = LocalBottomBarHeight.current)
                        .offset { IntOffset(0, bottomBarCollapseOffset().roundToInt()) }
                )
            }
        },
        // 一次性消息：一条一条显示，显示完回报
        snackbarHost = {
            UserMessageHost(
                message = state.userMessages.firstOrNull()?.let { HostMessage(key = it.id, text = it.text) },
                onResult = { key, _ -> onEvent(BusHomeEvent.MessageShown(key as Long)) },
                modifier = Modifier.padding(bottom = LocalBottomBarHeight.current)
            )
        }
    ) { innerPadding ->
        val pullState = rememberPullToRefreshState()
        val layoutDirection = LocalLayoutDirection.current
        val dimens = TrackrTheme.dimens
        val colors = MaterialTheme.colorScheme
        val cardCornerRadius = TrackrTheme.specs.surface.cardCornerRadius
        val cardShape = remember(cardCornerRadius) { RoundedCornerShape(cardCornerRadius) }
        val grid = kit.favorites.supportsHalfWidth || kit.supportsWatchGrid
        val twoColumnTiles = grid && !wideText && androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width >=
            with(LocalDensity.current) { 340.dp.roundToPx() }
        val gutter = if (kit.needsHomeGutter) 16.dp else 0.dp
        val gap = if (grid) 12.dp else dimens.spaceS
        TrackrPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(BusHomeEvent.Refresh) },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = innerPadding.calculateTopPadding(),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (twoColumnTiles) 2 else 1),
                modifier = Modifier
                    .fillMaxSize()
                    .trackrLayoutTrace("bus_home_grid")
                    .testTag(BusHomeTags.LIST),
                contentPadding = PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDirection) + gutter,
                    end = innerPadding.calculateEndPadding(layoutDirection) + gutter,
                    top = innerPadding.calculateTopPadding() + if (fixedHeader) 0.dp else dimens.spaceM,
                    // 留出底栏和悬浮按钮的高度，最后一个站不被挡住（按钮关掉了就不用留）
                    bottom = innerPadding.calculateBottomPadding() + LocalBottomBarHeight.current +
                        if (showFab) FAB_CLEARANCE else gutter
                ),
                horizontalArrangement = Arrangement.spacedBy(if (twoColumnTiles) gap else 0.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                // 同时追多项时一项一张卡；Nothing 仪表盘里同一站「一起等」合为 1 张黑底大磁贴 + 下方 2 列小磁贴
                kit.hero.appendItems(bento = {
                    dashboardTrackingItems(trackingModels)
                }, classic = {
                    trackingModels.forEach { item ->
                        when (item) {
                            is HomeTrackingItemModel.Single -> fullWidthItem(key = item.card.key, contentType = "tracking") {
                                TrackingCard(
                                    card = item.card,
                                    endLabel = item.endLabel,
                                    proximityDots = item.proximityDots,
                                    onOpen = item.onOpen,
                                    onStop = item.onStop,
                                )
                            }
                            is HomeTrackingItemModel.WatchGroup -> {
                                (listOf(item.hero) + item.rest).forEach { card ->
                                    fullWidthItem(key = card.key, contentType = "tracking") {
                                        TrackingCard(
                                            card = card,
                                            endLabel = item.endLabel,
                                            proximityDots = item.heroFilledDots,
                                            onOpen = { item.onOpenCard(card) },
                                            onStop = {
                                                val lineId = card.watchLineId
                                                if (lineId != null) item.onRemoveLine(lineId) else item.onStopAll()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                })

                if (showQuickPay || showNearest) {
                    fullWidthItem(key = "shortcuts", contentType = "shortcuts") {
                        DashboardShortcuts(shortcutsModel)
                    }
                }

                state.locationIssue?.let { issue ->
                    fullWidthItem(key = "location_hint", contentType = "location_hint") {
                        LocationHint(issue = issue, onEvent = onEvent)
                    }
                }

                favoritesSection(
                    model = favoritesModel,
                    style = kit.favorites,
                    compactTiles = twoColumnTiles,
                    colors = colors,
                    cardShape = cardShape,
                    originRegistry = originRegistry,
                )

                nearbySection(
                    model = nearbyModel,
                    style = kit.nearby,
                    wideText = wideText,
                    colors = colors,
                    cardShape = cardShape,
                    originRegistry = originRegistry,
                )

                cityLinesSection(
                    state = state,
                    expanded = cityLinesExpanded,
                    onToggleExpanded = { cityLinesExpanded = !cityLinesExpanded },
                    onEvent = onEvent
                )
            }
        }
    }

    if (state.isCityPickerOpen) {
        CityPickerBottomSheet(
            currentCity = state.currentCity,
            locatedCity = state.locatedCity,
            selectedProvince = state.selectedProvince,
            cities = state.cities,
            recentCities = state.recentCities,
            searchQuery = state.citySearchQuery,
            onSearchQueryChange = { onEvent(BusHomeEvent.CitySearchChanged(it)) },
            onSelectProvince = { onEvent(BusHomeEvent.ProvinceSelected(it)) },
            onSelectCity = { onEvent(BusHomeEvent.CitySelected(it)) },
            onRelocate = { onEvent(BusHomeEvent.RelocateCity) },
            onDismiss = { onEvent(BusHomeEvent.CloseCityPicker) },
            unreachableCityNames = state.unreachableCityNames
        )
    }

    if (state.isTransitCodeSheetOpen) {
        TransitCodeChooserSheet(
            onDismiss = { onEvent(BusHomeEvent.TransitCodeSheetDismissed) },
            onSelect = { provider, save -> onEvent(BusHomeEvent.TransitCodeChosen(provider, save)) }
        )
    }
}

/** 顶栏：沿用 LargeTopAppBar 滚动收起，将城市切换按钮与搜索框并排放在 title 行里 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BusHomeTopBar(
    model: HomeHeaderModel,
    scrollBehavior: TopAppBarScrollBehavior
) {
    val dimens = TrackrTheme.dimens
    LargeTopAppBar(
        title = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = dimens.screenPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceS)
            ) {
                Surface(
                    onClick = model.onCityClick,
                    shape = CircleShape,
                    // 透明底：展开 / 收起时都让标题栏自己的底色透出来，只保留点击涟漪
                    color = Color.Transparent,
                    modifier = Modifier
                        .widthIn(max = 140.dp)
                        .testTag(BusHomeTags.CITY_TITLE)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = model.cityName,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_arrow_drop_down),
                            contentDescription = model.switchCityLabel
                        )
                    }
                }
                Surface(
                    onClick = model.onSearchClick,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag(BusHomeTags.SEARCH)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = dimens.spaceM, vertical = dimens.spaceS),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(dimens.spaceS))
                        Text(
                            text = model.searchHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    )
}

/** 定位拿不到时的常驻提示（是状态，不是一次性消息）：文案和按钮跟着原因变，见 [LocationIssue] */
@Composable
private fun LocationHint(issue: LocationIssue, onEvent: (BusHomeEvent) -> Unit) {
    val dimens = TrackrTheme.dimens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackrTheme.icons.Radar(
            contentDescription = null,
            tint = TrackrTheme.colors.warn,
            size = 16.dp
        )
        Spacer(modifier = Modifier.width(dimens.spaceS))
        Text(
            text = stringResource(issue.messageRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { onEvent(issue.actionEvent) }) { Text(stringResource(issue.actionRes)) }
    }
}

/** 区块标题（「收藏」「附近」），右边可以放一个文字按钮 */
@Composable
internal fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = TrackrTheme.dimens.screenPadding + 4.dp, end = TrackrTheme.dimens.spaceXs, top = TrackrTheme.dimens.spaceM),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (trailing != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) { trailing() }
        }
    }
}

/** 悬浮按钮的高度 + 间距 */
private val FAB_CLEARANCE = 72.dp

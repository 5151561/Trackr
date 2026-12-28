package com.trackr.feature.bus.home

import com.trackr.core.model.EngineMode
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.GroupColor
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.ProvinceCityCatalog
import com.trackr.core.model.TrackingSession
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.TransitCity
import com.trackr.ui.components.arrival.ArrivalUi

/**
 * 定位失败的原因（issue #34：小米 14 上权限给了还是提示「定位不可用」，用户不知道该去哪开）。
 *
 * 三个原因对应三句文案、两个去处：
 * - [PermissionMissing]：应用没有定位权限 → 去应用详情页授权
 * - [ServiceDisabled]：权限有，但系统「位置信息」总开关关着 → 去系统位置信息页开
 * - [Unavailable]：权限和开关都正常，这一轮没取到（室内、冷启动、GPS 没星） → 再试一次
 */
enum class LocationIssue {
    PermissionMissing,
    ServiceDisabled,
    Unavailable
}

/**
 * 公交首页的状态。
 *
 * 上半部分是数据（ViewModel 自己用、测试断言用），下半部分 [trackingCards]、[favoriteRows]、[nearbyCards]
 * 是给页面画的扁平 UI 模型：每次数据变了由 [BusHomeMapper] 重新算，没变的行沿用旧实例。
 */
data class BusHomeUiState(
    val currentCity: TransitCity = DEFAULT_CITY,
    val selectedProvince: String = "直辖市",
    val locatedCity: TransitCity? = null,
    val cities: List<TransitCity> = emptyList(),
    /** 本次使用期间手动切换过的城市，按最近一次切换排序。 */
    val recentCities: List<TransitCity> = emptyList(),
    val citySearchQuery: String = "",
    val isCityPickerOpen: Boolean = false,
    val currentLat: Double = 31.2304,
    val currentLng: Double = 121.4737,
    val isLocating: Boolean = false,
    /** 定位失败的原因；null = 正常或还没定位过。文案和按钮由页面按它决定（[LocationIssue]） */
    val locationIssue: LocationIssue? = null,
    val nearbyStops: List<NearbyStop> = emptyList(),
    val isLoadingNearby: Boolean = false,
    /** 最近一次附近站加载失败的原因（附近站为空时显示，避免静默呈现「附近暂无站点」） */
    val nearbyError: String? = null,
    /** 收藏的车（站 + 线），小组件 / 快捷方式也用这份 */
    val favorites: List<FavoriteStationLine> = emptyList(),
    /** 收藏的车的实时到站，key 是 [FavoriteStationLine.id] */
    val favoritesRealtime: Map<String, NearbyStop> = emptyMap(),
    /** 最近一轮失败项，保留旧数据时提示其成功更新时间。键与 favoritesRealtime 相同。 */
    val favoriteFailures: Map<String, String> = emptyMap(),
    /** 标志是否已由 [BusHomeMapper.derive] 计算过，避免筛选为空时反复穿透复用缓存 */
    internal val derived: Boolean = false,
    /** 收藏合一列表（车、站、路线排在一起） */
    val favoriteItems: List<FavoriteItem> = emptyList(),
    val favoriteGroups: List<FavoriteGroup> = emptyList(),
    /** 分组 chips 选中的分组；null =「全部」 */
    val selectedGroupId: String? = null,
    /** 当前这一程的追踪状态（主会话：单线路、路线、一起等排第一的那条） */
    val activeTracking: TrackingSessionState = TrackingSessionState(),
    /** 全部追踪会话（可以同时追多项）；没在追踪时为空 */
    val trackingSessions: List<TrackingSession> = emptyList(),
    val isRefreshing: Boolean = false,
    val engineMode: EngineMode = EngineMode.CUSTOM,
    /** 当前连不上数据源的城市名（支持 `cityReachability` 能力时填充） */
    val unreachableCityNames: Set<String> = emptySet(),
    /** 当前城市能整体列出来的线路（支持 `listAllLines` 能力时填充）；不支持时为空 */
    val cityLines: List<CityLineUi> = emptyList(),
    val isLoadingCityLines: Boolean = false,
    /** 「每次询问」时点乘车码弹出的平台选择 */
    val isTransitCodeSheetOpen: Boolean = false,
    /** 右下角「乘车码」悬浮按钮显不显示（「我的」里可以关掉，用 NFC 的嫌它挡列表） */
    val showTransitCodeButton: Boolean = true,
    /** 附近站卡片里的线按到站先后排（issue #56）；关时按数据源顺序。和站点页同一个开关，切了会记住 */
    val sortNearbyByArrival: Boolean = false,
    /** 收藏栏仅显示当前城市的收藏（issue #61）；切了会记住 */
    val favoritesCurrentCityOnly: Boolean = false,
    /** 收藏栏是否已展开全部（issue #61）；默认折叠，不持久化 */
    val isFavoritesExpanded: Boolean = false,
    /** 一次性消息（UDF）：页面显示后回调 [BusHomeEvent.MessageShown] */
    val userMessages: List<UserMessage> = emptyList(),

    // ---- 给页面画的 UI 模型 ----
    val trackingCards: List<TrackingCardUi> = emptyList(),
    val favoriteRows: List<FavoriteRowUi> = emptyList(),
    /** 收藏列表里是否存在非当前城市的条目（决定「收藏」标题右侧是否显示城市筛选入口） */
    val hasOtherCityFavorites: Boolean = false,
    val nearbyCards: List<NearbyStopUi> = emptyList()
) {
    val filteredCities: List<TransitCity>
        get() {
            val baseList = cities
            if (citySearchQuery.isBlank()) return baseList
            val q = citySearchQuery.trim().lowercase()
            return baseList.filter {
                it.cityName.lowercase().contains(q) ||
                    it.pinyin.lowercase().contains(q) ||
                    // 搜上级地级市也能搜到下面的县（搜「濮阳」出范县 / 清丰 / 台前，搜「玉林」出北流）
                    it.effectivePrefecture.orEmpty().lowercase().contains(q) ||
                    (it.province.ifBlank {
                        ProvinceCityCatalog.inferProvince(it.cityName, it.mygolbsCityCode)
                    }).lowercase().contains(q)
            }
        }

    /** 定位 / 下拉刷新 / 首次加载附近站中，任何一个在进行就显示刷新圈 */
    val isBusy: Boolean get() = isRefreshing || isLocating || isLoadingNearby

    companion object {
        val DEFAULT_CITY = TransitCity(
            cityId = "",
            cityName = "上海",
            pinyin = "shanghai",
            supportSubway = true,
            isHot = true,
            mygolbsCityCode = "310100",
            province = "直辖市"
        )
    }
}

/** 一次性消息。[id] 用来回报「显示过了」 */
data class UserMessage(
    val id: Long,
    val text: String,
    /** 长辈版换一种说法（长辈首页没有下拉刷新）；null 时两版一样 */
    val elderText: String? = null
)

typealias LineTarget = com.trackr.core.navigation.ScreenKey.LineDetail

/**
 * 首页「本城线路」里的一行（数据源支持 `listAllLines` 时直接列全部线路）。
 * 一条线路只占一行；正反两个方向都有的，起点终点之间用「⇄」表示，进详情可以换向。
 */
data class CityLineUi(
    val key: String,
    val lineName: String,
    val startStop: String,
    val endStop: String,
    /** 有对开方向（upDown 0/1 都有） */
    val isBidirectional: Boolean,
    val open: LineTarget
)

/** 打开站点页要的参数（和 `ScreenKey.StopDetail` 一一对应） */
data class StopTarget(
    val cityId: String,
    val stopId: String,
    val stopName: String,
    val physicalStId: String,
    val namesakeStId: String,
    val lat: Double,
    val lng: Double
)

/**
 * 首页顶上的一张追踪卡。同时追多项时每项一张（一起等的几条线也各一张），各自点进自己的线路页。
 *
 * @param key 列表项 key（一起等按线拆开，所以是「会话 + 线」）
 * @param sessionId 这张卡属于哪一份追踪会话（点「结束」用）
 * @param title 第一行（「追踪 325 · 科技园站」「路线 家 → 公司 · 第 1 程，共 2 程」）
 * @param arrival 大字（这项最先到的那辆）
 * @param detail 大字下面一行（「还有 2 站 · 约 4 分钟」「到站了，快去上车」）
 * @param open 点卡片去哪个线路页
 * @param spoken「读给我听」读的整句（长辈版）；空串 = 不给读（已经在车上）
 * @param watchLineId 一起等里的一条线：点「结束」只去掉这一条；null = 结束整份会话
 */
data class TrackingCardUi(
    val key: String,
    val sessionId: String,
    val title: String,
    val arrival: ArrivalUi,
    val detail: String,
    val open: LineTarget,
    val spoken: String = "",
    val watchLineId: String? = null,
    val stopName: String = "",
    val plate: String = "",
    val direction: String = "",
    val stopsRemaining: Int = -1,
    /** 路线、上车、换乘等提示保留原有的完整上下文。 */
    val showJourneyContext: Boolean = false
)

/** 收藏合一列表里的一行 */
sealed interface FavoriteRowUi {
    /** 合一列表的 key（`stop_x` / `route_x` / `station_x`，类型之间不重复） */
    val key: String

    /** 所在分组的颜色（issue #38），卡片左边画一条色条；不分组或分组没设颜色时为 null */
    val groupColor: GroupColor?

    /**
     * 收藏的车：「325 · 科技园站上车 · → 科技园」+ 到站。
     * @param arrival 还没拿到实时数据时是「正在查车」
     * @param spoken「读给我听」读的整句（长辈版），如「325路，开往科技园，还有 2 站，大约 4 分钟到科技园站」
     */
    data class Stop(
        override val key: String,
        val lineName: String,
        val stopName: String,
        val direction: String,
        val arrival: ArrivalUi,
        val open: LineTarget,
        val spoken: String = "",
        val warning: String? = null,
        val isFailed: Boolean = false,
        override val groupColor: GroupColor? = null
    ) : FavoriteRowUi {
        val boardText: String get() = "${stopName}上车"
    }

    /**
     * 收藏的站（issue #47）：「科技园站 · 往北」+ 最先到的几条线「19 2 分 · 325 4 分」+ 最先到那辆的大字。
     *
     * @param lines 按到站先后最多 [com.trackr.feature.bus.home.BusHomeMapper.STATION_PREVIEW_LINES] 条
     * @param lineCount 这个站台一共几条线；还没查到时为 0
     * @param status 还在查 / 查到了 / 查不到这个站
     * @param arrival 最先到那辆的大字；查不到时为 null
     * @param spoken「读给我听」读的整句（长辈版）
     */
    data class Station(
        override val key: String,
        val title: String,
        val lines: List<StationLineUi>,
        val lineCount: Int,
        val status: StationStatus,
        val arrival: ArrivalUi?,
        val open: StopTarget,
        val spoken: String = "",
        val warning: String? = null,
        override val groupColor: GroupColor? = null
    ) : FavoriteRowUi

    /** 收藏的路线：「家 → 公司」+「325 › 19 · 换乘 1 次」 */
    data class Route(
        override val key: String,
        val routeId: String,
        val title: String,
        val linesText: String,
        override val groupColor: GroupColor? = null,
        val lines: List<String> = emptyList(),
        val legCount: Int = 0
    ) : FavoriteRowUi
}

/** 收藏的站有没有拿到数据 */
enum class StationStatus { Loading, Ready, NotFound, Failed }

/** 收藏的站里的一条线：「19」「2 分」（[short] 是到站的短写） */
data class StationLineUi(
    val lineName: String,
    val direction: String,
    val short: String,
    val arrival: ArrivalUi
)

/** 附近的一个站 */
data class NearbyStopUi(
    val key: String,
    val name: String,
    /** 「120 米 · 8 条线 · 地铁 1 号线」 */
    val meta: String,
    val lines: List<NearbyLineUi>,
    val open: StopTarget,
    val distanceMeters: Int? = null,
    val subway: String = ""
)

/** 附近站里的一条线：「325 → 科技园 · 4 分钟」 */
data class NearbyLineUi(
    val key: String,
    val lineName: String,
    val direction: String,
    val arrival: ArrivalUi,
    val open: LineTarget
)

package com.trackr.feature.bus.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.HomeCoordinates
import com.trackr.core.data.repository.LocationRepository
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.TrackingRepository
import com.trackr.core.data.repository.UserLocationStore
import com.trackr.core.domain.platform.Announcer
import com.trackr.core.domain.platform.NoAnnouncer
import com.trackr.core.domain.platform.NoSystemSettingsLauncher
import com.trackr.core.domain.platform.ProcessMonotonicClock
import com.trackr.core.domain.platform.SystemSettingsLauncher
import com.trackr.core.domain.platform.TrackingController
import com.trackr.core.domain.platform.TransitCodeLauncher
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.EngineMode
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.ProvinceCityCatalog
import com.trackr.core.model.StandardCityCatalog
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitCodeProvider
import com.trackr.ui.components.elder.TTS_UNAVAILABLE_MESSAGE
import com.trackr.ui.util.FixedDelayPollingStrategy
import com.trackr.ui.util.PollingCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.concurrent.Volatile
import kotlin.time.Clock

/**
 * 公交首页 ViewModel。
 *
 * - 附近站固定 6 个；附近站 + 收藏实时每 3 秒轮询一次，由 [BusHomeRoute] 随 STARTED 开关，
 *   恢复时距上次刷新超过一个周期就立即补刷。
 * - 定位走 [LocationRepository.bestFix]（4.5 秒窗口内取最准）。
 * - 追踪卡读所有会话（同时可以追多项，一项一张卡）；「结束」只停那一项。
 * - 乘车码按钮：「我的」里选了平台就直接打开，选了「每次询问」才弹选择。
 */
class BusHomeViewModel(
    private val settings: SettingsRepository,
    private val favorites: FavoritesRepository,
    private val realtime: RealtimeRepository,
    /** 首页定位写入的最近坐标（站点详情、搜索、规划页「我的位置」读它） */
    private val userLocationStore: UserLocationStore,
    /** 设备定位（首页刷新时取一次当前位置） */
    private val locationRepository: LocationRepository,
    /** 追踪服务控制（「结束追踪」、把定位喂给换乘引擎） */
    private val trackingController: TrackingController,
    /** 追踪会话（首页追踪卡） */
    private val trackingRepository: TrackingRepository,
    /** 打开支付宝 / 云闪付乘车码 */
    private val transitCodeLauncher: TransitCodeLauncher,
    /** 定位提示里的「去授权 / 去开启」跳系统设置页；不传（测试、还没做的平台）就什么都不打开 */
    private val systemSettings: SystemSettingsLauncher = NoSystemSettingsLauncher,
    private val enableAutoPolling: Boolean = true,
    /** 单调时钟（毫秒），用于判断恢复轮询时距上次刷新是否已超过一个周期；测试可替换 */
    private val elapsedRealtimeMillis: () -> Long = { ProcessMonotonicClock.elapsedMillis() },
    /** 把首页当前坐标同步给搜索页；为 null 时不发 */
    private val homeCoordinates: HomeCoordinates? = null,
    /** 长辈版卡片上的「读给我听」 */
    private val announcer: Announcer = NoAnnouncer,
    /** 批量发布时读取一次本地时刻，刷新失败时用于标注旧数据。 */
    private val favoriteUpdateTime: () -> String = {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time.toString().take(5)
    }
) : ViewModel() {

    private val _uiState = MutableStateFlow(BusHomeUiState())
    val uiState: StateFlow<BusHomeUiState> = _uiState.asStateFlow()

    /** 附近站请求的序号（主线程读写）：每发一次加一，回来时不是最新的那次就丢掉，免得旧结果盖掉新结果 */
    private var nearbySeq = 0
    private var refreshSeq = 0
    private var favoritesSeq = 0
    private var citiesSeq = 0
    private val lastFavoriteUpdate = mutableMapOf<String, String>()

    /** 切换查询上下文后，旧批次无权再结束新加载，也不能把旧坐标或回退站点写回来。 */
    private fun invalidateRefresh(sourceChanged: Boolean = false) {
        nearbySeq++
        refreshSeq++
        favoritesSeq++
        if (sourceChanged) lastFavoriteUpdate.clear()
        edit {
            it.copy(
                isRefreshing = false, isLocating = false, isLoadingNearby = false,
                nearbyError = null, nearbyStops = emptyList(),
                favoritesRealtime = if (sourceChanged) emptyMap() else it.favoritesRealtime,
                favoriteFailures = if (sourceChanged) emptyMap() else it.favoriteFailures
            )
        }
    }

    /** 改状态都走这里：数据改完立刻重算 UI 模型（没变的行沿用旧实例） */
    private inline fun edit(crossinline transform: (BusHomeUiState) -> BusHomeUiState) {
        _uiState.update { old -> BusHomeMapper.derive(old, transform(old)) }
    }

    /** 上一次实时数据（附近站 + 收藏）刷新完成的时间，基于 [elapsedRealtimeMillis]；0 表示还没刷新过 */
    @Volatile
    private var lastRealtimeRefreshAtMs: Long = 0L

    /** 恢复轮询时补发的一次立即刷新 */
    private var catchUpPollJob: Job? = null

    private var nextMessageId = 1L

    /** 「本城全部线路」加载的代际号：切城市 / 切数据源会并发触发多次加载，只让最新一次的结果落地 */
    private var cityLinesGeneration = 0
    /** 防止轮询与恢复前台补拉并发重入 */
    private var isRealtimePollInFlight = false

    internal val pollingCoordinator = PollingCoordinator(
        scope = viewModelScope,
        strategy = FixedDelayPollingStrategy(POLLING_INTERVAL_MS),
        initialEnabled = enableAutoPolling
    ) {
        pollRealtimeOnce()
    }

    /** 轮询一次附近站点与收藏线路的实时到站（并发拉取，且与定位 / 下拉刷新 / 补拉互斥） */
    private suspend fun pollRealtimeOnce() {
        val state = _uiState.value
        if (isRealtimePollInFlight || state.isRefreshing || state.isLoadingNearby || state.isLocating) return
        isRealtimePollInFlight = true
        try {
            val seq = ++nearbySeq
            coroutineScope {
                launchFavoriteBatch()
                val result = realtime.getNearbyStops(
                    state.currentCity, state.currentLat, state.currentLng, limit = NEARBY_STOPS_LIMIT
                )
                if (!isActive || seq != nearbySeq) return@coroutineScope
                edit {
                    val stops = result.getOrNull() ?: it.nearbyStops
                    it.copy(
                        nearbyStops = stops,
                        nearbyError = when {
                            result.isSuccess -> null
                            stops.isEmpty() -> formatNearbyError(result.exceptionOrNull())
                            else -> it.nearbyError
                        }
                    )
                }
            }
            if (seq == nearbySeq) lastRealtimeRefreshAtMs = elapsedRealtimeMillis()
        } finally {
            isRealtimePollInFlight = false
        }
    }

    val isPollingActive: Boolean
        get() = pollingCoordinator.isPollingActive

    init {
        // 首页当前坐标同步给搜索（见 HomeCoordinates）；先同步写一次默认值，搜索任何时候都读得到
        homeCoordinates?.let { target ->
            _uiState.value.let { target.update(it.currentLat, it.currentLng) }
            viewModelScope.launch {
                _uiState
                    .map { it.currentLat to it.currentLng }
                    .distinctUntilChanged()
                    .collect { (lat, lng) -> target.update(lat, lng) }
            }
        }

        // 观察数据仓库中选中的城市
        viewModelScope.launch {
            settings.selectedCity.collect { city ->
                val state = _uiState.value
                if (state.currentCity.cityId == city.cityId && state.currentCity.cityName == city.cityName) {
                    return@collect
                }
                val isSameAsLocated = city.matchesCity(state.locatedCity)
                if (isSameAsLocated) {
                    edit {
                        it.copy(
                            currentCity = city,
                            selectedProvince = city.province.ifBlank { ProvinceCityCatalog.inferProvince(city.cityName) }
                        )
                    }
                } else {
                    val coords = ProvinceCityCatalog.getCityCenterCoordinates(city.cityName)
                    edit {
                        it.copy(
                            currentCity = city,
                            selectedProvince = city.province.ifBlank { ProvinceCityCatalog.inferProvince(city.cityName) },
                            currentLat = coords.first,
                            currentLng = coords.second
                        )
                    }
                    loadNearbyStops(coords.first, coords.second, cityOverride = city)
                }
                loadCityLines(city)
            }
        }

        // 首次启动拉一次「本城全部线路」：数据源声明支持列全部时才有，
        // 不支持时返回空表，首页自然不显示这块
        viewModelScope.launch {
            settings.engineMode.collect {
                loadCityLines(settings.selectedCity.value)
            }
        }

        // 收藏的车（小组件 / 快捷方式的同步在应用级收集器里做，这里只显示）
        viewModelScope.launch {
            favorites.favorites.collect { favs ->
                edit { it.copy(favorites = favs) }
            }
        }

        // 收藏合一列表（车、站、路线排在一起）
        viewModelScope.launch {
            favorites.favoriteItems.collect { items ->
                edit { it.copy(favoriteItems = items) }
            }
        }

        // 新收藏了站（issue #47）：马上查一次，不用等下一轮刷新才从「正在查车」变成到站
        viewModelScope.launch {
            favorites.favoriteStations
                .map { list -> list.map { it.id }.toSet() }
                .distinctUntilChanged()
                .drop(1)
                .collect { ids ->
                    if (ids.any { FavoriteItem.stationKey(it) !in _uiState.value.favoritesRealtime }) refreshFavoritesRealtime()
                }
        }

        // 收藏分组；选中的分组被删了就回到「全部」
        viewModelScope.launch {
            favorites.favoriteGroups.collect { groups ->
                edit { state ->
                    val selected = state.selectedGroupId?.takeIf { id -> groups.any { it.id == id } }
                    state.copy(favoriteGroups = groups, selectedGroupId = selected)
                }
            }
        }

        // 追踪：所有会话（可以同时追多项，首页一项一张卡）+ 主会话这一程的状态
        viewModelScope.launch {
            trackingRepository.sessions.collect { sessions ->
                edit { it.copy(trackingSessions = sessions) }
            }
        }
        viewModelScope.launch {
            trackingRepository.legState.collect { session ->
                edit { it.copy(activeTracking = session) }
            }
        }

        // 观察当前数据源模式
        viewModelScope.launch {
            settings.engineMode.collect { mode -> edit { it.copy(engineMode = mode) } }
        }

        // 用户在「我的 → 数据源」里改了接入配置：重拉城市、附近站和收藏实时。跳过初值（启动时上面已经拉过）
        var lastSource = settings.customSource.value
        viewModelScope.launch {
            settings.customSource.collect { source ->
                if (source == lastSource) return@collect
                lastSource = source
                invalidateRefresh(sourceChanged = true)
                loadSupportedCities(forceRefresh = true)
                loadCityLines(settings.selectedCity.value)
                val state = _uiState.value
                loadNearbyStops(state.currentLat, state.currentLng)
                refreshFavoritesRealtime()
            }
        }

        // 首页右下角的「乘车码」按钮显不显示（「我的」里的开关）
        viewModelScope.launch {
            settings.showTransitCodeButton.collect { visible ->
                edit { it.copy(showTransitCodeButton = visible) }
            }
        }

        // 附近站线路排序（issue #56）：和站点页同一个开关
        viewModelScope.launch {
            settings.sortLinesByArrival.collect { enabled ->
                edit { it.copy(sortNearbyByArrival = enabled) }
            }
        }

        // 收藏栏仅显示当前城市（issue #61）
        viewModelScope.launch {
            settings.favoritesCurrentCityOnly.collect { enabled ->
                edit { it.copy(favoritesCurrentCityOnly = enabled) }
            }
        }

        // 初始化加载支持的城市
        loadSupportedCities()

        // 刷新 GPS 定位并加载附近站点和收藏实时状态
        refreshLocationAndNearby()
    }

    /** 页面事件（导航类在 [BusHomeRoute] 里处理，到不了这里） */
    fun onEvent(event: BusHomeEvent) {
        when (event) {
            BusHomeEvent.Refresh -> refresh()
            BusHomeEvent.RetryLocation -> refreshLocationAndNearby()
            is BusHomeEvent.SetNearbySortByArrival -> settings.setSortLinesByArrival(event.enabled)
            is BusHomeEvent.SetFavoritesCurrentCityOnly -> settings.setFavoritesCurrentCityOnly(event.enabled)
            BusHomeEvent.ToggleFavoritesExpanded -> edit { it.copy(isFavoritesExpanded = !it.isFavoritesExpanded) }
            is BusHomeEvent.StopTracking -> stopTracking(event.sessionId, event.watchLineId)
            is BusHomeEvent.SelectGroup -> selectGroup(event.groupId)
            BusHomeEvent.TransitCodeClicked -> onTransitCodeClicked()
            is BusHomeEvent.TransitCodeChosen -> onTransitCodeChosen(event.provider, event.saveAsDefault)
            BusHomeEvent.TransitCodeSheetDismissed -> edit { it.copy(isTransitCodeSheetOpen = false) }
            is BusHomeEvent.MessageShown -> onMessageShown(event.id)
            is BusHomeEvent.ReadAloud -> readAloud(event.text)
            BusHomeEvent.OpenCityPicker -> setCityPickerOpen(true)
            BusHomeEvent.CloseCityPicker -> setCityPickerOpen(false)
            is BusHomeEvent.CitySearchChanged -> updateCitySearchQuery(event.query)
            is BusHomeEvent.ProvinceSelected -> selectProvince(event.province)
            is BusHomeEvent.CitySelected -> selectCity(event.city)
            BusHomeEvent.RelocateCity -> refreshLocationAndNearby(switchCity = true)
            BusHomeEvent.OpenLocationSettings -> systemSettings.openLocationSettings()
            BusHomeEvent.OpenAppSettings -> systemSettings.openAppSettings()
            BusHomeEvent.OpenSearch,
            is BusHomeEvent.OpenLine,
            is BusHomeEvent.OpenStop,
            is BusHomeEvent.OpenRoute,
            BusHomeEvent.EditFavorites,
            BusHomeEvent.CreateRoute,
            BusHomeEvent.OpenSettings -> Unit
        }
    }

    private fun fallbackCities(): List<TransitCity> = StandardCityCatalog.fallbackCities()

    private fun loadSupportedCities(forceRefresh: Boolean = false) {
        val seq = ++citiesSeq
        viewModelScope.launch {
            if (seq != citiesSeq) return@launch
            val result = realtime.getSupportedCities(forceRefresh)
            if (seq != citiesSeq) return@launch
            val list = result.getOrNull()
            if (!list.isNullOrEmpty()) {
                edit { it.copy(cities = list) }
            } else {
                edit { it.copy(cities = fallbackCities()) }
            }
        }
    }

    /**
     * 刷新定位并加载附近站点
     */
    fun refreshLocationAndNearby(switchCity: Boolean = false) {
        refresh(switchCity)
    }

    /**
     * 回到前台时调用：上次定位失败、且失败的原因已经变了，就静默再定位一次（issue #34）。
     *
     * 「原因变了」= 用户去系统设置里把那一层补上了（没授权→授权了、总开关关着→开了）。
     * 原因没变就不重试：每次从搜索页返回都空转 4.5 秒定位窗口、再打一次附近站，纯属白烧电。
     */
    fun retryLocationIfFailed() {
        val state = _uiState.value
        val issue = state.locationIssue ?: return
        if (state.isLocating || state.isRefreshing) return
        if (diagnoseLocationIssue() == issue) return
        refresh()
    }

    /**
     * [locationRepository.bestFix] 没给定位时，分清是哪一层的锅（提示文案和按钮都为它服务）。
     *
     * 顺序不能反：没授权时说「手机定位服务未开启」是误导（用户第一件事该是授权）；
     * 两层都正常时才是「这一轮没取到」。
     */
    private fun diagnoseLocationIssue(): LocationIssue = when {
        !locationRepository.hasPermission() -> LocationIssue.PermissionMissing
        !locationRepository.isSystemLocationEnabled() -> LocationIssue.ServiceDisabled
        else -> LocationIssue.Unavailable
    }

    private fun loadNearbyStops(
        lat: Double,
        lng: Double,
        cityOverride: TransitCity? = null,
        showLoading: Boolean = true
    ) {
        val seq = ++nearbySeq
        viewModelScope.launch {
            if (seq != nearbySeq) return@launch
            if (showLoading) {
                edit { it.copy(isLoadingNearby = true, nearbyError = null) }
            }
            val targetCity = cityOverride ?: _uiState.value.currentCity
            val result = realtime.getNearbyStops(targetCity, lat, lng, limit = NEARBY_STOPS_LIMIT)
            val stops = result.getOrNull().orEmpty()
            // 期间又发了更新的附近站请求（换城市、刷新）：这份过时了
            if (seq != nearbySeq) return@launch
            edit {
                it.copy(
                    nearbyStops = stops,
                    nearbyError = if (result.isFailure && stops.isEmpty()) {
                        formatNearbyError(result.exceptionOrNull())
                    } else {
                        null
                    },
                    isLoadingNearby = false
                )
            }
        }
    }

    private fun refreshFavoritesRealtime() {
        viewModelScope.launchFavoriteBatch()
    }

    /** 仓库只回调成功项。首条立即显示，其余短时间内一起到达的结果合并发布，结束时才判缺项失败。 */
    private fun CoroutineScope.launchFavoriteBatch(): Job {
        // 在排队前领取序号，否则旧任务延迟启动时会抢占新任务。
        val seq = ++favoritesSeq
        val source = settings.customSource.value
        return launch {
            if (seq != favoritesSeq || source != settings.customSource.value) return@launch
            loadFavoriteBatch { seq == favoritesSeq && source == settings.customSource.value }
        }
    }

    private suspend fun loadFavoriteBatch(isLatest: () -> Boolean) = coroutineScope {
        val expected = buildSet {
            favorites.favorites.value.forEach { add(it.id) }
            favorites.favoriteStations.value.forEach { add(FavoriteItem.stationKey(it.id)) }
        }
        val updates = Channel<Pair<String, NearbyStop>>(Channel.UNLIMITED)
        val received = mutableSetOf<String>()
        val pending = mutableMapOf<String, NearbyStop>()
        var flushJob: Job? = null
        fun current() = isActive && isLatest()
        fun recordTimes() {
            if (pending.isEmpty()) return
            val time = favoriteUpdateTime()
            pending.keys.forEach { lastFavoriteUpdate[it] = time }
        }
        fun accept(key: String, stop: NearbyStop) {
            if (key !in expected || !current()) return
            received += key
            pending[key] = stop
        }
        fun publish() {
            if (!current() || pending.isEmpty()) return
            recordTimes()
            edit { state ->
                state.copy(
                    favoritesRealtime = state.favoritesRealtime + pending,
                    favoriteFailures = state.favoriteFailures - pending.keys
                )
            }
            pending.clear()
        }

        // 单消费者协程独占维护 received / pending / lastFavoriteUpdate，避免多线程回调并发写可变集合。
        // flushJob 挂在外层 coroutineScope：批次结束关闭 Channel 后 consumer.join() 不必干等 40ms 定时。
        val batchScope = this
        val consumer = launch(start = CoroutineStart.UNDISPATCHED) {
            for ((key, stop) in updates) {
                accept(key, stop)
                if (received.size == 1) publish()
                else if (pending.isNotEmpty() && flushJob?.isActive != true) {
                    flushJob = batchScope.launch {
                        delay(40)
                        publish()
                    }
                }
            }
        }

        val result = try {
            realtime.refreshFavoritesRealtime { key, stop ->
                updates.trySend(key to stop)
            }
        } finally {
            updates.close()
        }
        consumer.join()
        flushJob?.cancel()
        if (!current()) return@coroutineScope
        result.getOrNull()?.forEach { (key, stop) ->
            if (key !in received) accept(key, stop)
        }
        recordTimes()
        val liveExpected = buildSet {
            favorites.favorites.value.forEach { add(it.id) }
            favorites.favoriteStations.value.forEach { add(FavoriteItem.stationKey(it.id)) }
        }
        lastFavoriteUpdate.keys.retainAll(liveExpected)
        val failures = ((expected intersect liveExpected) - received).associateWith { key ->
            lastFavoriteUpdate[key]?.let { "已过期 · $it" } ?: "更新失败"
        }
        edit { state ->
            state.copy(
                favoritesRealtime = (state.favoritesRealtime + pending).filterKeys { it in liveExpected },
                favoriteFailures = failures
            )
        }
    }

    /**
     * 整体刷新（重新定位、刷新附近公交与收藏线路实时到站）
     *
     * @param switchCity 为 true 时把城市切到定位城市（仅城市弹窗里的「重新定位」使用）。
     * 启动、授权、下拉刷新等自动场景传 false：只更新坐标，不覆盖用户已选的城市（Issue #6）。
     * 从未存过城市（首次安装）时，即使传 false 也会切到定位城市。
     */
    fun refresh(switchCity: Boolean = false) {
        val refreshId = ++refreshSeq
        viewModelScope.launch {
            if (refreshId != refreshSeq) return@launch
            edit { it.copy(isRefreshing = true, isLocating = true, locationIssue = null) }
            val favJob = launchFavoriteBatch()

            // 不切城市时附近站只看已选城市，和逆地理无关；要切城市就得先等定位和逆地理定下城市
            val keepCity = !switchCity && settings.hasSavedCity.value

            val gpsLocation = locationRepository.bestFix(forceFresh = true)
            if (refreshId != refreshSeq) return@launch

            val nearbyJob = launch nearby@{
                if (refreshId != refreshSeq) return@nearby
                var resolveJob: Deferred<TransitCity?>? = null
                val (lat, lng, targetCity) = if (gpsLocation != null) {
                    val lat = gpsLocation.lat
                    val lng = gpsLocation.lng
                    userLocationStore.updateUserLocation(lat, lng)
                    // 带精度与定位时刻喂给换乘引擎，过期 / 不准的定位不参与下车站判定
                    trackingController.updateUserFix(gpsLocation)

                    if (keepCity) {
                        // 保留用户已选城市；逆地理只为记下定位城市供城市弹窗展示「定位: X」，和附近站同时发
                        edit {
                            it.copy(
                                currentLat = lat,
                                currentLng = lng,
                                isLocating = false,
                                locationIssue = null
                            )
                        }
                        resolveJob = async {
                            resolveCityOrNull(lat, lng)?.also { resolved ->
                                if (refreshId == refreshSeq) edit { it.copy(locatedCity = resolved) }
                            }
                        }
                        // 等 GPS 的这几秒里用户可能换了城市：以现在的为准
                        Triple(lat, lng, settings.selectedCity.value)
                    } else {
                        val resolvedCity = resolveCityOrNull(lat, lng)
                        if (refreshId != refreshSeq) return@nearby
                        if (resolvedCity != null) {
                            settings.selectCity(resolvedCity)
                            if (refreshId != refreshSeq) return@nearby
                            edit {
                                it.copy(
                                    currentCity = resolvedCity,
                                    locatedCity = resolvedCity,
                                    selectedProvince = resolvedCity.province.ifBlank {
                                        ProvinceCityCatalog.inferProvince(
                                            resolvedCity.cityName,
                                            resolvedCity.mygolbsCityCode
                                        )
                                    },
                                    isCityPickerOpen = if (switchCity) false else it.isCityPickerOpen,
                                    currentLat = lat,
                                    currentLng = lng,
                                    isLocating = false,
                                    locationIssue = null
                                )
                            }
                            loadCityLines(resolvedCity)
                            Triple(lat, lng, resolvedCity)
                        } else {
                            edit {
                                it.copy(
                                    currentLat = lat,
                                    currentLng = lng,
                                    isLocating = false,
                                    locationIssue = null
                                )
                            }
                            Triple(lat, lng, settings.selectedCity.value)
                        }
                    }
                } else {
                    val currentCity = _uiState.value.currentCity
                    val state = _uiState.value
                    val lat = if (state.currentLat > 0.0) state.currentLat else ProvinceCityCatalog.getCityCenterCoordinates(currentCity.cityName).first
                    val lng = if (state.currentLng > 0.0) state.currentLng else ProvinceCityCatalog.getCityCenterCoordinates(currentCity.cityName).second
                    edit {
                        it.copy(
                            currentLat = lat,
                            currentLng = lng,
                            isLocating = false,
                            locationIssue = diagnoseLocationIssue()
                        )
                    }
                    Triple(lat, lng, currentCity)
                }

                val seq = ++nearbySeq
                val firstResult = realtime.getNearbyStops(targetCity, lat, lng, limit = NEARBY_STOPS_LIMIT)
                if (seq != nearbySeq || refreshId != refreshSeq) return@nearby
                var lastResult = firstResult
                var stops = firstResult.getOrNull().orEmpty()

                // 人不在已选城市（如出差在外）时，GPS 坐标查不到该城市的站点：改用已选城市中心点再查一次
                if (stops.isEmpty() && gpsLocation != null) {
                    resolveJob?.await()
                    if (seq != nearbySeq || refreshId != refreshSeq) return@nearby
                    if (!targetCity.matchesCity(_uiState.value.locatedCity)) {
                        val center = ProvinceCityCatalog.findCityCenterCoordinates(targetCity.cityName)
                        if (center != null) {
                            val fallbackResult = realtime.getNearbyStops(targetCity, center.first, center.second, limit = NEARBY_STOPS_LIMIT)
                            if (seq != nearbySeq || refreshId != refreshSeq) return@nearby
                            lastResult = fallbackResult
                            stops = fallbackResult.getOrNull().orEmpty()
                            edit { it.copy(currentLat = center.first, currentLng = center.second) }
                        }
                    }
                }

                // 期间用户换了城市（换城市会另查一次附近站）：这份不要了
                if (seq != nearbySeq || refreshId != refreshSeq) return@nearby
                val errorText = if (lastResult.isFailure && stops.isEmpty()) {
                    formatNearbyError(lastResult.exceptionOrNull())
                } else {
                    null
                }
                edit {
                    it.copy(
                        nearbyStops = stops,
                        nearbyError = errorText,
                        isLoadingNearby = false
                    )
                }
                // 没连上网时附近站会空着：说一句，不然看着像「附近没站」
                if (errorText != null) {
                    addMessage(NEARBY_FAILED, elderText = NEARBY_FAILED_ELDER)
                }
            }

            favJob.join()
            nearbyJob.join()
            if (refreshId != refreshSeq) return@launch
            edit { it.copy(isRefreshing = false, isLocating = false, isLoadingNearby = false) }
            lastRealtimeRefreshAtMs = elapsedRealtimeMillis()
        }
    }

    private fun formatNearbyError(error: Throwable?): String {
        val detail = error?.message?.trim().orEmpty()
        return if (detail.isNotEmpty()) "附近站加载失败：$detail" else NEARBY_FAILED
    }

    private suspend fun resolveCityOrNull(lat: Double, lng: Double): TransitCity? = try {
        realtime.resolveCityByLocation(lat, lng).getOrNull()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        null
    }

    /**
     * 设置轮询是否激活（由 [BusHomeRoute] 的 `LifecycleStartEffect` 调：首页 entry 在组合里且 ≥ STARTED 时为 true）。
     * 从暂停恢复时，若距上次刷新已超过一个轮询周期，立即补刷一次，而不是再等一个完整周期。
     */
    fun setPollingActive(active: Boolean) {
        val resuming = active && !pollingCoordinator.isPollingActive
        pollingCoordinator.setActive(active)
        if (!active) {
            catchUpPollJob?.cancel()
            catchUpPollJob = null
            return
        }
        val lastRefresh = lastRealtimeRefreshAtMs
        if (resuming && lastRefresh > 0L &&
            elapsedRealtimeMillis() - lastRefresh >= POLLING_INTERVAL_MS &&
            catchUpPollJob?.isActive != true
        ) {
            catchUpPollJob = viewModelScope.launch { pollRealtimeOnce() }
        }
    }

    /**
     * 暂停后台轮询，安全取消当前轮询 Job
     */
    fun pausePolling() {
        pollingCoordinator.pause()
    }

    /**
     * 恢复/启动后台轮询（幂等，避免重复启动）
     */
    fun resumePolling() {
        pollingCoordinator.resume()
    }

    fun setCityPickerOpen(isOpen: Boolean) {
        var provinceToProbe: String? = null
        edit {
            val defaultProvince = if (isOpen) {
                it.currentCity.province.ifBlank { ProvinceCityCatalog.inferProvince(it.currentCity.cityName) }
            } else {
                it.selectedProvince
            }
            if (isOpen) provinceToProbe = defaultProvince
            it.copy(isCityPickerOpen = isOpen, citySearchQuery = "", selectedProvince = defaultProvince)
        }
        provinceToProbe?.let(::probeUnreachableCities)
    }

    /**
     * 载入当前城市的全部线路。
     *
     * 当数据源支持 `listAllLines`（例如线路较少的县级市）时，首页直接铺开比让用户先搜更合理；
     * 不支持时会返回空表，首页不显示该区域。
     */
    private fun loadCityLines(city: TransitCity = _uiState.value.currentCity) {
        val generation = ++cityLinesGeneration
        viewModelScope.launch {
            edit { it.copy(isLoadingCityLines = true) }
            // 一条线路一行；正反方向都有的提示「⇄」，进详情可以换向。
            // 有线路号（1路、2路…）的按号码升序排在前面，没编号的按名字排在后面。
            val lines = realtime.listAllLines(city).getOrNull().orEmpty()
                .sortedWith(compareBy({ routeNumberOrderOf(it.name) }, { it.name }))
            val ui = lines.mapNotNull { summary ->
                val direction = summary.primaryDirection ?: return@mapNotNull null
                CityLineUi(
                    key = summary.name,
                    lineName = summary.name,
                    startStop = direction.startStop,
                    endStop = direction.endStop,
                    isBidirectional = summary.directions.size > 1,
                    open = LineTarget(
                        cityId = city.cityId,
                        lineId = direction.lineId,
                        targetOrder = 1,
                        stopId = "",
                        source = direction.source,
                        lineName = summary.name
                    )
                )
            }
            // 已有更新的一次加载（又切了城市 / 数据源）：这份结果过期，丢弃，避免旧城市的线路盖掉新城市
            if (generation != cityLinesGeneration) return@launch
            edit { it.copy(cityLines = ui, isLoadingCityLines = false) }
        }
    }

    /** 线路名开头的「1路」「10路」取出数字用于排序；没编号的排到最后 */
    private fun routeNumberOrderOf(lineName: String): Int {
        val match = ROUTE_NUMBER_PREFIX_REGEX.find(lineName.trim()) ?: return Int.MAX_VALUE
        return match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
    }

    /** 探测当前省里哪些城市数据源不可达（结果只用于在选择器里标「离线」） */
    private fun probeUnreachableCities(province: String) {
        viewModelScope.launch {
            val cities = _uiState.value.cities.filter {
                it.province.ifBlank { ProvinceCityCatalog.inferProvince(it.cityName) } == province
            }
            val offline = realtime.unreachableCities(cities)
            edit { it.copy(unreachableCityNames = offline) }
        }
    }

    fun updateCitySearchQuery(query: String) {
        edit { it.copy(citySearchQuery = query) }
    }

    fun selectProvince(province: String) {
        edit { it.copy(selectedProvince = province) }
        probeUnreachableCities(province)
    }

    fun selectCity(city: TransitCity) {
        viewModelScope.launch {
            invalidateRefresh()
            val state = _uiState.value
            val isLocated = city.matchesCity(state.locatedCity)
            val coords = if (isLocated) {
                // 优先用真实 GPS 坐标：当前坐标可能已回退为其他城市的中心点
                userLocationStore.userLocation.value ?: Pair(state.currentLat, state.currentLng)
            } else {
                ProvinceCityCatalog.getCityCenterCoordinates(city.cityName)
            }

            edit {
                it.copy(
                    currentCity = city,
                    recentCities = (listOf(it.currentCity) + it.recentCities)
                        .filterNot { previous -> previous.matchesCity(city) || previous.cityName.isBlank() }
                        .distinctBy { previous -> previous.uniqueKey }.take(5),
                    selectedProvince = city.province.ifBlank {
                        ProvinceCityCatalog.inferProvince(city.cityName, city.mygolbsCityCode)
                    },
                    isCityPickerOpen = false,
                    citySearchQuery = "",
                    currentLat = coords.first,
                    currentLng = coords.second
                )
            }
            val selection = refreshSeq
            settings.selectCity(city)
            if (selection != refreshSeq) return@launch
            // 显式按新城市重拉「本城全部线路」：selectedCity 收集器会因 currentCity 已先行更新而跳过，
            // 数据源没变时引擎收集器也不触发，不主动拉就会一直显示上一个城市的线路
            loadCityLines(city)
            loadNearbyStops(coords.first, coords.second, cityOverride = city)
            refreshFavoritesRealtime()
        }
    }

    /** 分组 chips：null =「全部」；不存在的分组当「全部」 */
    fun selectGroup(groupId: String?) {
        edit { state ->
            val valid = groupId?.takeIf { id -> state.favoriteGroups.any { it.id == id } }
            state.copy(selectedGroupId = valid)
        }
    }

    /**
     * 一张追踪卡上的「结束」：只停这一项，别的追踪继续。
     * @param watchLineId 一起等里的哪一条线（只去掉这条）；null = 结束整份会话
     */
    fun stopTracking(sessionId: String, watchLineId: String? = null) {
        try {
            if (watchLineId != null) {
                trackingController.removeWatchLine(sessionId, watchLineId)
            } else {
                trackingController.stopTracking(sessionId)
            }
        } catch (_: Exception) {
        }
    }

    /** 点「乘车码」：选了平台就直接打开；「每次询问」才弹选择 */
    fun onTransitCodeClicked() {
        when (val provider = settings.preferredTransitCodeProvider.value) {
            TransitCodeProvider.ASK_ALWAYS -> edit { it.copy(isTransitCodeSheetOpen = true) }
            else -> transitCodeLauncher.open(provider)
        }
    }

    /** 在选择弹层里选了平台；勾了「以后都用这个」就记成默认 */
    fun onTransitCodeChosen(provider: TransitCodeProvider, saveAsDefault: Boolean) {
        edit { it.copy(isTransitCodeSheetOpen = false) }
        if (provider == TransitCodeProvider.ASK_ALWAYS) return
        if (saveAsDefault) {
            viewModelScope.launch { settings.setPreferredTransitCodeProvider(provider) }
        }
        // 打不开（没装）时 Android 实现自己会弹 Toast，这里不再重复提示
        transitCodeLauncher.open(provider)
    }

    fun onMessageShown(id: Long) {
        edit { state -> state.copy(userMessages = state.userMessages.filterNot { it.id == id }) }
    }

    private fun addMessage(text: String, elderText: String? = null) {
        val id = nextMessageId++
        edit { state -> state.copy(userMessages = state.userMessages + UserMessage(id, text, elderText)) }
    }

    /** 读一张卡片的到站；手机读不了时给一条提示 */
    private fun readAloud(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            if (!announcer.speak(text)) addMessage(TTS_UNAVAILABLE_MESSAGE)
        }
    }

    override fun onCleared() {
        super.onCleared()
        pausePolling()
    }

    companion object {
        private val ROUTE_NUMBER_PREFIX_REGEX = Regex("^(\\d+)路")

        /** 附近站固定数量 */
        const val NEARBY_STOPS_LIMIT = 6
        const val POLLING_INTERVAL_MS = 3_000L

        const val NEARBY_FAILED = "附近站没刷出来，下拉再试一次"

        /** 长辈首页没有下拉刷新：附近站空着时下面有「重新定位」按钮 */
        const val NEARBY_FAILED_ELDER = "附近站没刷出来，点下面的「重新定位」再试一次"
    }
}

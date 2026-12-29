package com.trackr.ui.screens.linedetail

import com.trackr.core.data.local.CachedLineStops
import com.trackr.core.data.local.LineStopsCache
import com.trackr.core.data.repository.DefaultTrackingRepository
import com.trackr.core.data.repository.InMemoryTrackingSessionStore
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.LineTimetable
import com.trackr.core.model.LiveBus
import com.trackr.core.model.RailMode
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitCodeProvider
import com.trackr.core.model.WatchLine
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.testing.FakeAnnouncer
import com.trackr.core.testing.FakeTrackingController
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.MainDispatcherHolder
import com.trackr.data.repository.FakeScheduledReminderRepository
import com.trackr.ui.components.elder.TTS_UNAVAILABLE_MESSAGE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 组合线路详情所需的三个 Fake 仓库，方便测试里按 `fakeRepository.xxx` 访问。
 */
private class LineFakes(city: TransitCity, groups: List<FavoriteGroup> = emptyList()) {
    val settings = FakeSettingsRepository(city)
    val favoritesRepo = FakeFavoritesRepository(initialGroups = groups)
    val realtime = FakeRealtimeRepository(currentCity = { settings.selectedCity.value })
    var lineDetailResult: Result<BusLineDetail>? by realtime::lineDetailResult
    var timetableResult: Result<LineTimetable> by realtime::timetableResult
    val favorites get() = favoritesRepo.favorites
    val preferredTransitCodeProvider get() = settings.preferredTransitCodeProvider
}

/**
 * 记录线路请求次数、可挂起请求的仓库包装（其余行为委托给 FakeRealtimeRepository）
 */
private class CountingLineRepository(
    private val delegate: FakeRealtimeRepository
) : RealtimeRepository by delegate {
    val lineDetailCities = mutableListOf<TransitCity>()
    val timetableCities = mutableListOf<TransitCity>()
    val lineDetailTargetOrders = mutableListOf<Int?>()
    val lineIds = mutableListOf<String>()
    val stationIds = mutableListOf<String?>()
    var gate: CompletableDeferred<Unit>? = null

    /** 单独卡住某条线路的请求；回来的数据在发请求时就定了，用来模拟晚回来的旧方向响应 */
    val lineGates = mutableMapOf<String, CompletableDeferred<Unit>>()
    var timetableGate: CompletableDeferred<Unit>? = null

    override suspend fun getLineDetail(
        city: TransitCity,
        lineId: String,
        targetOrder: Int?,
        stationId: String?,
        wgsLat: Double?,
        wgsLng: Double?,
        source: DataSourceType,
        lineNameHint: String,
        directionHint: Int
    ): Result<BusLineDetail> {
        lineDetailCities += city
        lineDetailTargetOrders += targetOrder
        lineIds += lineId
        stationIds += stationId
        gate?.await()
        val lineGate = lineGates[lineId]
        val result = delegate.getLineDetail(city, lineId, targetOrder, stationId, wgsLat, wgsLng, source, lineNameHint, directionHint)
        lineGate?.await()
        return result
    }

    override suspend fun getTimetable(
        city: TransitCity,
        line: BusLineDirection,
        atTimeHHMM: String?
    ): Result<LineTimetable> {
        timetableCities += city
        val result = delegate.getTimetable(city, line, atTimeHHMM)
        timetableGate?.await()
        return result
    }
}

/** 记录读写的站表缓存 */
private class FakeLineStopsCache(
    private val entries: MutableMap<String, CachedLineStops> = mutableMapOf()
) : LineStopsCache {
    val writes = mutableListOf<Pair<String, List<BusStop>>>()

    override suspend fun read(key: String): CachedLineStops? = entries[key]

    override suspend fun write(key: String, line: BusLineDirection, reverseDirection: BusLineDirection?, stops: List<BusStop>) {
        writes += key to stops
        entries[key] = CachedLineStops(line, reverseDirection, stops, fetchedAtMillis = 0L)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LineDetailViewModelTest {

    private val main = MainDispatcherHolder()

    private lateinit var fakeRepository: LineFakes
    private lateinit var trackingRepository: DefaultTrackingRepository
    private lateinit var trackingController: FakeTrackingController
    private val defaultCity = TransitCity(cityId = "034", cityName = "上海")
    private val forwardDirection = BusLineDirection(
        lineId = "line_001",
        name = "49路",
        direction = 0,
        startStop = "汉口路",
        endStop = "上海体育馆",
        source = DataSourceType.CUSTOM
    )
    private val reverseDirection = BusLineDirection(
        lineId = "line_002",
        name = "49路",
        direction = 1,
        startStop = "上海体育馆",
        endStop = "汉口路",
        source = DataSourceType.CUSTOM
    )
    private val stops = listOf(
        BusStop(stopId = "s1", name = "汉口路", order = 1),
        BusStop(stopId = "s2", name = "人民广场", order = 2),
        BusStop(stopId = "s3", name = "上海体育馆", order = 3)
    )
    private val buses = listOf(
        LiveBus(busId = "b1", plateOrFleetNo = "沪A1234", order = 2, etaSeconds = 120, isArrived = false)
    )

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    @BeforeTest
    fun setup() {
        main.install()
        fakeRepository = LineFakes(defaultCity)
        trackingRepository = DefaultTrackingRepository(
            InMemoryTrackingSessionStore(),
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        trackingController = FakeTrackingController(trackingRepository)
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection,
                stops = stops,
                buses = buses,
                targetOrder = 2
            )
        )
    }

    private fun createViewModel(
        targetOrder: Int? = null,
        stationId: String? = null,
        realtime: RealtimeRepository = fakeRepository.realtime,
        cache: LineStopsCache = FakeLineStopsCache(),
        reminders: com.trackr.data.repository.IScheduledReminderRepository = FakeScheduledReminderRepository(),
        announcer: FakeAnnouncer = FakeAnnouncer(),
        cityId: String = "034",
        lineId: String = "line_001",
        boardStopName: String = "",
        alightStopName: String = "",
        cityName: String = "",
        cityCode: String = ""
    ): LineDetailViewModel {
        return LineDetailViewModel(
            cityId = cityId,
            entryCityName = cityName,
            entryCityCode = cityCode,
            initialLineId = lineId,
            initialTargetOrder = targetOrder,
            initialStationId = stationId,
            initialSource = DataSourceType.CUSTOM,
            entryBoardStopName = boardStopName,
            entryAlightStopName = alightStopName,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = realtime,
            reminderRepository = reminders,
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            lineStopsCache = cache,
            announcer = announcer,
            enableAutoPolling = false
        )
    }

    @Test
    fun railMode_followsGlobalSetting() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()
        assertEquals(RailMode.Horizontal, viewModel.uiState.value.railMode)

        fakeRepository.settings.setRailMode(RailMode.Vertical)
        testScheduler.runCurrent()

        assertEquals(RailMode.Vertical, viewModel.uiState.value.railMode)
    }

    /** 底栏「乘车码」圆钮和首页悬浮按钮共用一个开关（用 NFC 的人两边都不用看） */
    @Test
    fun showTransitCodeButton_followsGlobalSetting() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.showTransitCodeButton)

        fakeRepository.settings.setShowTransitCodeButton(false)
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.showTransitCodeButton)
    }

    // ---------- 读给我听 ----------

    @Test
    fun readAloud_speaksSameArrivalAsMainCard() = runTest(main.dispatcher) {
        val announcer = FakeAnnouncer()
        val viewModel = createViewModel(targetOrder = 3, announcer = announcer)
        testScheduler.runCurrent()

        viewModel.onReadAloud()
        testScheduler.runCurrent()

        assertEquals(listOf("49路，开往上海体育馆，还有 1 站，大约 2 分钟到上海体育馆站"), announcer.spoken)
        assertTrue(viewModel.uiState.value.userMessages.isEmpty())
    }

    @Test
    fun readAloud_allPassed_readsNextDepartureTime() = runTest(main.dispatcher) {
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection,
                stops = stops,
                buses = emptyList(),
                targetOrder = 2,
                nextDepartureFromStart = "07:20"
            )
        )
        val announcer = FakeAnnouncer()
        val viewModel = createViewModel(targetOrder = 2, announcer = announcer)
        testScheduler.runCurrent()

        viewModel.onReadAloud()
        testScheduler.runCurrent()

        assertEquals(listOf("49路，开往上海体育馆，车都过了，下一班 7点20分 从 汉口路 发车"), announcer.spoken)
    }

    @Test
    fun readAloud_ttsUnavailable_postsMessage() = runTest(main.dispatcher) {
        val announcer = FakeAnnouncer(isAvailable = false)
        val viewModel = createViewModel(targetOrder = 3, announcer = announcer)
        testScheduler.runCurrent()

        viewModel.onReadAloud()
        testScheduler.runCurrent()

        assertTrue(announcer.spoken.isEmpty())
        assertEquals(
            listOf(TTS_UNAVAILABLE_MESSAGE),
            viewModel.uiState.value.userMessages.map { it.text }
        )
    }

    @Test
    fun readAloud_beforeLineLoaded_doesNothing() = runTest(main.dispatcher) {
        fakeRepository.lineDetailResult = Result.failure(IllegalStateException("网络异常"))
        val announcer = FakeAnnouncer()
        val viewModel = createViewModel(targetOrder = 3, announcer = announcer)
        testScheduler.runCurrent()

        viewModel.onReadAloud()
        testScheduler.runCurrent()

        assertTrue(announcer.spoken.isEmpty())
        assertTrue(viewModel.uiState.value.userMessages.isEmpty())
    }

    @Test
    fun oldFavorite_missingCityId_usesSameCityForDetailTrackingAndReminder() = runTest(main.dispatcher) {
        val counting = CountingLineRepository(fakeRepository.realtime)
        val reminders = FakeScheduledReminderRepository()
        fakeRepository.favoritesRepo.toggleFavorite(
            FavoriteStationLine(
                id = "_line_001_2", cityId = "", cityName = "上海市", mygolbsCityCode = "310000",
                lineId = "line_001", lineName = "49路", startStop = "汉口路", endStop = "上海体育馆",
                targetStopId = "s2", targetStopName = "人民广场", targetOrder = 2
            )
        )
        val vm = createViewModel(
            targetOrder = 2, realtime = counting, reminders = reminders,
            cityId = "", cityName = "上海市", cityCode = "310000"
        )
        testScheduler.runCurrent()
        val city = defaultCity.copy(mygolbsCityCode = "310000")
        assertEquals(city, counting.lineDetailCities.single())
        assertTrue(vm.startTrackingSelectedStop())
        vm.saveReminder(7, 30, setOf(2), autoStartTracking = true)
        testScheduler.runCurrent()

        val leg = trackingRepository.sessions.value.single().leg
        assertEquals(city.cityId, leg.cityId)
        assertEquals(city.cityName, leg.cityName)
        assertEquals(city.mygolbsCityCode, leg.mygolbsCityCode)
        val reminder = reminders.reminders.value.single()
        assertEquals(leg.cityId, reminder.cityId)
        assertEquals(leg.cityName, reminder.cityName)
        assertEquals(leg.mygolbsCityCode, reminder.mygolbsCityCode)
        assertTrue(vm.uiState.value.isFavorite)
        vm.toggleFavoriteStop()
        testScheduler.runCurrent()
        assertTrue(fakeRepository.favorites.value.isEmpty())
    }

    @Test
    fun testStartTracking_passesSingleLineTargetToController() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()
        val line = forwardDirection.copy(
            lineNo = "49",
            source = DataSourceType.CUSTOM,
            mygolbsCityCode = "310000",
            direction = 1
        )

        val started = viewModel.startTracking(
            line = line,
            targetStop = stops[1],
            totalStops = stops.size,
            alertThresholdStops = 3
        )

        assertTrue(started)
        // 追踪状态由 ViewModel 收集会话列表得到，跑一轮调度器
        testScheduler.runCurrent()
        assertEquals(
            listOf<TrackingTarget>(
                TrackingTarget.SingleLine(
                    cityId = "034",
                    cityName = "上海",
                    lineId = "line_001",
                    lineName = "49路",
                    lineNo = "49",
                    endStopName = "上海体育馆",
                    targetStopId = "s2",
                    targetStopName = "人民广场",
                    targetOrder = 2,
                    totalStops = 3,
                    alertThresholdStops = 3,
                    source = DataSourceType.CUSTOM,
                    mygolbsCityCode = "310000",
                    direction = 1
                )
            ),
            trackingController.started
        )
        // 页面据此判断「本站正在追踪」
        val session = viewModel.activeTrackingSession.value
        assertTrue(session.isActive)
        assertEquals("line_001", session.lineId)
        assertEquals(2, session.targetOrder)

        viewModel.stopTracking()
        testScheduler.runCurrent()

        assertEquals(1, trackingController.stopCount)
        assertFalse(viewModel.activeTrackingSession.value.isActive)
    }

    @Test
    fun testInitialLoad_populatesLineDetailAndSelectsTargetStop() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)

        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.static)
        assertNotNull(state.live)
        assertEquals("49路", state.static?.line?.name)
        assertEquals(3, state.static?.stops?.size)
        assertEquals(1, state.live?.buses?.size)
        assertEquals("人民广场", state.selectedStop?.name)
        assertEquals(2, state.selectedStop?.order)
    }

    @Test
    fun testSelectStop_updatesSelectedStopAndPanelMode() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        val newStop = stops[2]
        viewModel.selectStop(newStop)

        val state = viewModel.uiState.value
        assertEquals("上海体育馆", state.selectedStop?.name)
        assertEquals(PanelMode.STATION_CARD, state.panelMode)
    }

    @Test
    fun testFollowBus_updatesFollowedBusIdAndSetsPanelMode() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        viewModel.openBusList()
        viewModel.selectBusToFollow(buses.first())
        assertEquals("b1", viewModel.uiState.value.followedBusId)
        assertEquals(PanelMode.BUS_FOLLOW, viewModel.uiState.value.panelMode)

        // 从车辆列表进来的跟随：返回先回列表，再回站点卡，最后交给页面退出
        assertTrue(viewModel.backFromPanel())
        assertNull(viewModel.uiState.value.followedBusId)
        assertEquals(PanelMode.BUS_LIST, viewModel.uiState.value.panelMode)

        assertTrue(viewModel.backFromPanel())
        assertEquals(PanelMode.STATION_CARD, viewModel.uiState.value.panelMode)
        assertFalse(viewModel.backFromPanel())
    }

    @Test
    fun openBusList_ignoresEmptyOrNullLiveBuses() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val countingRepo = CountingLineRepository(fakeRepository.realtime).apply { this.gate = gate }
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection,
                stops = stops,
                buses = emptyList(),
                targetOrder = 2,
            )
        )
        val viewModel = createViewModel(realtime = countingRepo)
        // 尚未加载完（live == null）
        viewModel.openBusList()
        assertEquals(PanelMode.STATION_CARD, viewModel.uiState.value.panelMode)

        // 加载完成后 live.buses 为空列表
        gate.complete(Unit)
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.live?.buses.isNullOrEmpty())
        viewModel.openBusList()
        assertEquals(PanelMode.STATION_CARD, viewModel.uiState.value.panelMode)

        // 有在途车辆时正常打开车辆列表
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection,
                stops = stops,
                buses = buses,
                targetOrder = 2,
            )
        )
        val populatedViewModel = createViewModel()
        testScheduler.runCurrent()
        populatedViewModel.openBusList()
        assertEquals(PanelMode.BUS_LIST, populatedViewModel.uiState.value.panelMode)
    }

    @Test
    fun testFollowBus_fromRouteRail_backReturnsToStationCard() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        // 走向条上直接点车：没有经过车辆列表，返回就回站点卡
        viewModel.selectBusToFollow(buses.first())
        assertEquals(PanelMode.BUS_FOLLOW, viewModel.uiState.value.panelMode)

        assertTrue(viewModel.backFromPanel())
        assertNull(viewModel.uiState.value.followedBusId)
        assertEquals(PanelMode.STATION_CARD, viewModel.uiState.value.panelMode)
    }

    @Test
    fun settingsChangeBeforeCollectorsStart_isNotDropped() = runTest(main.dispatcher) {
        // 构造 ViewModel 时先读到初始值（Horizontal, true），随后在收集协程启动前修改设置：
        // 绝不能因 drop(1) 丢弃首条变化
        fakeRepository.settings.setRailMode(RailMode.Horizontal)
        fakeRepository.settings.setShowTransitCodeButton(true)
        val viewModel = createViewModel()
        fakeRepository.settings.setRailMode(RailMode.Vertical)
        fakeRepository.settings.setShowTransitCodeButton(false)

        testScheduler.runCurrent()

        assertEquals(RailMode.Vertical, viewModel.uiState.value.railMode)
        assertEquals(false, viewModel.uiState.value.showTransitCodeButton)
    }

    @Test
    fun assignStableBusKeys_disablesSharedAnchorForDuplicateBusIdsAcrossPartitions() {
        val dupA1 = LiveBus(busId = "A", plateOrFleetNo = "沪A1", order = 1, wgsLat = 31.0, wgsLng = 121.0)
        val uniqueB = LiveBus(busId = "B", plateOrFleetNo = "沪B2", order = 2, wgsLat = 31.0, wgsLng = 121.0)
        val dupA2 = LiveBus(busId = "A", plateOrFleetNo = "沪A3", order = 5, wgsLat = 31.0, wgsLng = 121.0)
        val keyed = assignStableBusKeys(listOf(dupA1, uniqueB, dupA2))
        assertEquals(listOf("id:A", "id:B", "id:A#1"), keyed.map { it.stableKey })
        assertEquals(listOf(false, true, false), keyed.map { it.allowSharedAnchor })
    }

    @Test
    fun testToggleFavorite_updatesRepositoryAndState() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isFavorite)

        viewModel.toggleFavoriteStop()
        testScheduler.runCurrent()

        assertTrue(viewModel.uiState.value.isFavorite)
        assertEquals(1, fakeRepository.favorites.value.size)
        assertEquals("人民广场", fakeRepository.favorites.value.first().targetStopName)

        viewModel.toggleFavoriteStop()
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isFavorite)
        assertTrue(fakeRepository.favorites.value.isEmpty())
    }

    @Test
    fun testTransitCodeSheet_openAndDismiss() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.isTransitCodeSheetOpen)

        viewModel.openTransitCodeSheet()
        assertTrue(viewModel.uiState.value.isTransitCodeSheetOpen)

        viewModel.dismissTransitCodeSheet()
        assertFalse(viewModel.uiState.value.isTransitCodeSheetOpen)
    }

    @Test
    fun testTransitCodeProvider_updatesRepositoryAndState() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        assertEquals(TransitCodeProvider.ASK_ALWAYS, viewModel.uiState.value.preferredTransitCodeProvider)

        viewModel.setPreferredTransitCodeProvider(TransitCodeProvider.ALIPAY)
        testScheduler.runCurrent()

        assertEquals(TransitCodeProvider.ALIPAY, viewModel.uiState.value.preferredTransitCodeProvider)
        assertEquals(TransitCodeProvider.ALIPAY, fakeRepository.preferredTransitCodeProvider.value)

        viewModel.setPreferredTransitCodeProvider(TransitCodeProvider.UNIONPAY)
        testScheduler.runCurrent()

        assertEquals(TransitCodeProvider.UNIONPAY, viewModel.uiState.value.preferredTransitCodeProvider)
        assertEquals(TransitCodeProvider.UNIONPAY, fakeRepository.preferredTransitCodeProvider.value)
    }

    @Test
    fun testPollingLifecycle_pauseResumeAndExplicitControl() = runTest(main.dispatcher) {
        val vmWithAutoPolling = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = fakeRepository.realtime,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = true
        )
        assertTrue(vmWithAutoPolling.isPollingActive)

        vmWithAutoPolling.pausePolling()
        assertFalse(vmWithAutoPolling.isPollingActive)

        vmWithAutoPolling.resumePolling()
        assertTrue(vmWithAutoPolling.isPollingActive)

        vmWithAutoPolling.setPollingActive(false)
        assertFalse(vmWithAutoPolling.isPollingActive)

        vmWithAutoPolling.setPollingActive(true)
        assertTrue(vmWithAutoPolling.isPollingActive)

        vmWithAutoPolling.pausePolling()
    }

    @Test
    fun trackFollowedBus_pinsThatBusToSelectedStop() = runTest(main.dispatcher) {
        // 下车提醒（issue #52）：选下车站（第 3 站），在单车跟随里点「追这辆车」
        val viewModel = createViewModel(targetOrder = 3)
        testScheduler.runCurrent()
        viewModel.selectBusToFollow(buses.first())
        assertTrue(viewModel.uiState.value.canTrackFollowedBus)
        assertNull(viewModel.uiState.value.trackedPinnedBusId)

        assertTrue(viewModel.startTrackingFollowedBus())
        testScheduler.runCurrent()

        val target = trackingController.started.single() as TrackingTarget.SingleLine
        assertEquals(3, target.targetOrder)
        assertEquals("上海体育馆", target.targetStopName)
        assertEquals("b1", target.pinnedBusId)
        assertEquals("沪A1234", target.pinnedPlate)
        assertTrue(viewModel.uiState.value.isTrackingThisStop)
        assertEquals("b1", viewModel.uiState.value.trackedPinnedBusId)
    }

    @Test
    fun trackFollowedBus_withFollowUpWatchRoute_attachesWatchTogetherNextTarget() = runTest(main.dispatcher) {
        val watchRoute = com.trackr.core.domain.tracking.WatchTogetherRoute.toRoute(
            TrackingTarget.WatchTogether(
                cityId = "034",
                cityName = "上海",
                stopId = "st_x",
                stopName = "站点x",
                lines = listOf(
                    com.trackr.core.model.WatchLine("L8", "8路", stopOrder = 4),
                    com.trackr.core.model.WatchLine("L15", "15路", stopOrder = 6),
                    com.trackr.core.model.WatchLine("L22", "22路", stopOrder = 3)
                )
            )
        ).copy(name = "收藏y")
        fakeRepository.favoritesRepo.saveRoute(watchRoute)

        val viewModel = createViewModel(targetOrder = 3)
        testScheduler.runCurrent()
        assertEquals(listOf(watchRoute.id), viewModel.uiState.value.followUpRoutes.map { it.id })

        viewModel.selectBusToFollow(buses.first())
        viewModel.selectFollowUpRoute(watchRoute.id)
        assertEquals("收藏y", viewModel.uiState.value.selectedFollowUpRouteName)

        assertTrue(viewModel.startTrackingFollowedBus())
        testScheduler.runCurrent()

        val target = trackingController.started.single() as TrackingTarget.SingleLine
        assertEquals("b1", target.pinnedBusId)
        assertEquals("收藏y", target.nextTargetName)
        val next = target.nextTarget as TrackingTarget.WatchTogether
        assertEquals(watchRoute.id, next.routeGroupId)
        assertEquals(listOf("L8", "L15", "L22"), next.lines.map { it.lineId })
    }

    @Test
    fun trackFollowedBus_refusesBusThatAlreadyPassedSelectedStop() = runTest(main.dispatcher) {
        // b1 在第 2 站，已开过第 1 站
        val viewModel = createViewModel(targetOrder = 1)
        testScheduler.runCurrent()
        viewModel.selectBusToFollow(buses.first())
        assertFalse(viewModel.uiState.value.canTrackFollowedBus)

        assertFalse(viewModel.startTrackingFollowedBus())
        assertTrue(trackingController.started.isEmpty())
    }

    @Test
    fun startTrackingSelectedStop_doesNotPinABus() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()
        assertTrue(viewModel.startTrackingSelectedStop())
        val target = trackingController.started.single() as TrackingTarget.SingleLine
        assertEquals("", target.pinnedBusId)
        testScheduler.runCurrent()
        assertNull(viewModel.uiState.value.trackedPinnedBusId)
    }

    @Test
    fun testStartTrackingSelectedStop_usesSelectedStopAndDefaultThreshold() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isTrackingThisStop)

        assertTrue(viewModel.startTrackingSelectedStop())
        testScheduler.runCurrent()

        val target = trackingController.started.single() as TrackingTarget.SingleLine
        assertEquals(2, target.targetOrder)
        assertEquals(3, target.totalStops)
        // 提前站数默认使用 2 站
        assertEquals(LineDetailViewModel.DEFAULT_ALERT_THRESHOLD_STOPS, target.alertThresholdStops)
        assertEquals(2, target.alertThresholdStops)
        assertTrue(viewModel.uiState.value.isTrackingThisStop)

        // 换到别的站：不再算「追踪本站」
        viewModel.selectStop(stops[2])
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isTrackingThisStop)
    }

    @Test
    fun testAllBusesPassed_fillsNextDepartureFromTimetable() = runTest(main.dispatcher) {
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                stops = stops,
                buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "沪A1234", order = 3)),
                nextDepartureFromStart = null
            )
        )
        fakeRepository.timetableResult = Result.success(
            LineTimetable(
                lineId = "line_001",
                lineName = "49路",
                todayDepartures = listOf("21:00", "21:40", "22:20")
            )
        )
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 1,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = fakeRepository.realtime,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = false,
            nowHHmm = { "21:28" }
        )
        testScheduler.runCurrent()

        assertEquals("21:40", viewModel.uiState.value.live?.fallbackNextDeparture)
    }

    // 第二次进同一条线路时，实时数据可能一次都不挂起（命中缓存）：请求会在构造函数里同步跑完。
    // 以前 timetableCache 声明在 init 之后，这里读到的字段还是 null，点几次线路就崩（真机崩溃栈 NPE at :466）。
    @Test
    fun construct_whenFirstLoadCompletesSynchronously_doesNotCrashOnTimetableCache() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            fakeRepository.lineDetailResult = Result.success(
                BusLineDetail(
                    line = forwardDirection,
                    reverseDirection = reverseDirection,
                    stops = stops,
                    // 车都过了候车站（站序 1），实时接口也没给下一班：会去读时刻表缓存
                    buses = buses,
                    targetOrder = 1,
                    nextDepartureFromStart = null
                )
            )
            fakeRepository.timetableResult = Result.success(
                LineTimetable(lineId = "line_001", lineName = "49路", todayDepartures = listOf("21:00", "21:40"))
            )

            val viewModel = LineDetailViewModel(
                cityId = "034",
                initialLineId = "line_001",
                initialTargetOrder = 1,
                settings = fakeRepository.settings,
                favorites = fakeRepository.favoritesRepo,
                realtime = fakeRepository.realtime,
                reminderRepository = FakeScheduledReminderRepository(),
                trackingRepository = trackingRepository,
                trackingController = trackingController,
                enableAutoPolling = false,
                nowHHmm = { "21:28" }
            )

            // 读时刻表这一步跑完了：构造函数里的请求没有因为字段还没初始化而中断
            assertEquals("21:40", viewModel.uiState.value.live?.fallbackNextDeparture)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun testUpcomingBus_doesNotUseTimetableFallback() = runTest(main.dispatcher) {
        fakeRepository.timetableResult = Result.success(
            LineTimetable(lineId = "line_001", lineName = "49路", todayDepartures = listOf("21:40"))
        )
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 3,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = fakeRepository.realtime,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = false,
            nowHHmm = { "21:28" }
        )
        testScheduler.runCurrent()

        assertNull(viewModel.uiState.value.live?.fallbackNextDeparture)
    }

    @Test
    fun testPollingLifecycle_disabledByDefaultInTest() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        assertFalse(viewModel.isPollingActive)

        viewModel.setPollingActive(true)
        assertTrue(viewModel.isPollingActive)

        viewModel.pausePolling()
        assertFalse(viewModel.isPollingActive)
    }

    @Test
    fun testInitialLoad_withTargetOrder_requestsOnce() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 2,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = repo,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = false
        )
        testScheduler.runCurrent()

        assertEquals(listOf<Int?>(2), repo.lineDetailTargetOrders)
    }

    @Test
    fun testInitialLoad_withoutTargetOrder_followsUpOnceForDefaultStop() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = repo,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = false
        )
        testScheduler.runCurrent()

        // 首车在第 2 站 → 默认候车站为第 3 站；只补一次精确请求
        assertEquals(listOf<Int?>(null, 3), repo.lineDetailTargetOrders)
        assertEquals(3, viewModel.uiState.value.selectedStop?.order)
    }

    @Test
    fun testInitialLoad_leadBusAtTerminal_fallsBackToFirstStop() = runTest(main.dispatcher) {
        // issue #9：首车已到终点站时，后面没有站，默认候车站回到起点，不能选终点站
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection,
                stops = stops,
                buses = listOf(
                    LiveBus(busId = "b3", plateOrFleetNo = "沪A9999", order = 3, etaSeconds = 60, isArrived = true)
                ),
                targetOrder = 3
            )
        )
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(realtime = repo)
        testScheduler.runCurrent()

        assertEquals(1, viewModel.uiState.value.selectedStop?.order)
        // 默认站回到起点后，按起点站补一次精确请求
        assertEquals(listOf<Int?>(null, 1), repo.lineDetailTargetOrders)
    }

    @Test
    fun testInitialLoad_explicitTerminalTarget_keepsTerminalStop() = runTest(main.dispatcher) {
        // 用户明确打开终点站的线路详情时，仍保留终点站
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 3, realtime = repo)
        testScheduler.runCurrent()

        assertEquals(3, viewModel.uiState.value.selectedStop?.order)
        assertEquals(listOf<Int?>(3), repo.lineDetailTargetOrders)
    }

    @Test
    fun testInitialLoad_tappedStopWinsOverLeadBusAtTerminal() = runTest(main.dispatcher) {
        // 首车已在终点站，但用户是从第 2 站点进来的：默认候车站仍是第 2 站，不按车猜
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection,
                stops = stops,
                buses = listOf(
                    LiveBus(busId = "b3", plateOrFleetNo = "沪A9999", order = 3, etaSeconds = 60, isArrived = true)
                ),
                targetOrder = 2
            )
        )
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 2, realtime = repo)
        testScheduler.runCurrent()

        assertEquals(2, viewModel.uiState.value.selectedStop?.order)
        assertEquals(listOf<Int?>(2), repo.lineDetailTargetOrders)
    }

    @Test
    fun entryStopOrder_exposedWhenOpenedFromStation() = runTest(main.dispatcher) {
        // 从某个站点点进来：页面要拿这个站序把走向条直接滚到那一站
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        assertEquals(2, viewModel.uiState.value.entryStopOrder)
    }

    @Test
    fun entryStopOrder_nullWhenOpenedWithoutStation() = runTest(main.dispatcher) {
        // 搜索 / 收藏这类没有带站序的入口：页面保持从顶部开始
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        assertNull(viewModel.uiState.value.entryStopOrder)
    }

    @Test
    fun testPolling_skipsWhenPreviousLoadStillInFlight() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 2,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = repo,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = true
        )
        testScheduler.runCurrent()
        assertTrue(viewModel.isLoadInFlight)

        // 3 秒到期时上一轮仍未返回 → 跳过
        testScheduler.advanceTimeBy(3_000L)
        testScheduler.runCurrent()
        assertEquals(1, repo.lineDetailTargetOrders.size)

        gate.complete(Unit)
        testScheduler.runCurrent()
        assertFalse(viewModel.isLoadInFlight)

        // 下一周期正常请求
        testScheduler.advanceTimeBy(3_000L)
        testScheduler.runCurrent()
        assertEquals(2, repo.lineDetailTargetOrders.size)

        viewModel.pausePolling()
    }

    @Test
    fun testSelectStop_resetsCountdown() = runTest(main.dispatcher) {
        // 断言选站后下一轮轮询从选站时刻起再等一个周期（3 秒）
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 2,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = repo,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = true
        )
        testScheduler.runCurrent()
        assertEquals(1, repo.lineDetailTargetOrders.size)
        testScheduler.advanceTimeBy(1_500L)
        testScheduler.runCurrent()

        viewModel.selectStop(stops[2])
        testScheduler.runCurrent()
        assertEquals(listOf<Int?>(2, 3), repo.lineDetailTargetOrders)

        // 原来的第 3 秒：不再轮询
        testScheduler.advanceTimeBy(1_500L)
        testScheduler.runCurrent()
        assertEquals(2, repo.lineDetailTargetOrders.size)

        // 选站后第 3 秒（第 4.5 秒）：按新站轮询
        testScheduler.advanceTimeBy(1_500L)
        testScheduler.runCurrent()
        assertEquals(listOf<Int?>(2, 3, 3), repo.lineDetailTargetOrders)

        viewModel.pausePolling()
    }

    @Test
    fun testRefreshNow_restartsPollingTimer() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 2,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = repo,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = true
        )
        testScheduler.runCurrent()
        testScheduler.advanceTimeBy(2_400L)
        testScheduler.runCurrent()

        viewModel.refreshNow(fromPull = true)
        testScheduler.runCurrent()
        assertEquals(2, repo.lineDetailTargetOrders.size)

        // 原来的第 3 秒：计时已经从刷新那一刻重来，不轮询
        testScheduler.advanceTimeBy(600L)
        testScheduler.runCurrent()
        assertEquals(2, repo.lineDetailTargetOrders.size)

        testScheduler.advanceTimeBy(2_400L)
        testScheduler.runCurrent()
        assertEquals(3, repo.lineDetailTargetOrders.size)

        viewModel.pausePolling()
    }

    @Test
    fun testRefreshNow_fromPull_showsPullIndicatorUntilDone() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 2, realtime = repo)
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isPullRefreshing)

        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        viewModel.refreshNow(fromPull = true)
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isPullRefreshing)

        gate.complete(Unit)
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isPullRefreshing)

        // 错误条「重试」不画下拉圈
        val gate2 = CompletableDeferred<Unit>()
        repo.gate = gate2
        viewModel.refreshNow(fromPull = false)
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isPullRefreshing)
        assertTrue(viewModel.uiState.value.isRefreshing)
        gate2.complete(Unit)
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun testCachedStops_shownBeforeNetworkThenReplaced() = runTest(main.dispatcher) {
        val key = LineStopsCache.keyOf(DataSourceType.CUSTOM, "034", "", "line_001")
        val cachedStops = stops.take(2)
        val cache = FakeLineStopsCache(
            mutableMapOf(key to CachedLineStops(forwardDirection, reverseDirection, cachedStops, fetchedAtMillis = 1L))
        )
        val repo = CountingLineRepository(fakeRepository.realtime)
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        val viewModel = createViewModel(targetOrder = 2, realtime = repo, cache = cache)
        testScheduler.runCurrent()

        // 网络还没回来：先画缓存的站表，选中进页面时带的站；实时部分为空（主卡显示「正在查车…」）
        var state = viewModel.uiState.value
        assertTrue(state.isLoading)
        assertEquals(cachedStops, state.static?.stops)
        assertNull(state.live)
        assertEquals(2, state.selectedStop?.order)
        // 缓存不挡请求
        assertEquals(listOf<Int?>(2), repo.lineDetailTargetOrders)

        gate.complete(Unit)
        testScheduler.runCurrent()

        state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(stops, state.static?.stops)
        assertNotNull(state.live)
        // 站表变了才写回
        assertEquals(listOf(key to stops), cache.writes)
    }

    @Test
    fun testStopsCache_writtenOnceWhileStopsUnchanged_andStaticInstanceReused() = runTest(main.dispatcher) {
        val cache = FakeLineStopsCache()
        val viewModel = createViewModel(targetOrder = 2, cache = cache)
        testScheduler.runCurrent()
        val firstStatic = viewModel.uiState.value.static

        viewModel.refreshNow()
        testScheduler.runCurrent()
        viewModel.refreshNow()
        testScheduler.runCurrent()

        assertEquals(1, cache.writes.size)
        // 站表没变：沿用同一个实例，头部和站序不跟着轮询重组
        assertTrue(firstStatic === viewModel.uiState.value.static)
    }

    @Test
    fun testCachedStops_userPickedStopKeptWhenInitialLoadArrives() = runTest(main.dispatcher) {
        val key = LineStopsCache.keyOf(DataSourceType.CUSTOM, "034", "", "line_001")
        val cache = FakeLineStopsCache(
            mutableMapOf(key to CachedLineStops(forwardDirection, reverseDirection, stops, fetchedAtMillis = 1L))
        )
        val repo = CountingLineRepository(fakeRepository.realtime)
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        val viewModel = createViewModel(realtime = repo, cache = cache)
        testScheduler.runCurrent()

        // 在缓存的站表上先点了第 1 站
        viewModel.selectStop(stops[0])
        gate.complete(Unit)
        testScheduler.runCurrent()

        assertEquals(1, viewModel.uiState.value.selectedStop?.order)
    }

    @Test
    fun testScreenResume_refreshesOnlyWhenStale() = runTest(main.dispatcher) {
        var now = 0L
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = LineDetailViewModel(
            cityId = "034",
            initialLineId = "line_001",
            initialTargetOrder = 2,
            settings = fakeRepository.settings,
            favorites = fakeRepository.favoritesRepo,
            realtime = repo,
            reminderRepository = FakeScheduledReminderRepository(),
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            enableAutoPolling = true,
            clockMillis = { now }
        )
        testScheduler.runCurrent()
        assertEquals(1, repo.lineDetailTargetOrders.size)

        // 刚加载完就 resume：不额外请求
        viewModel.onScreenResumed()
        testScheduler.runCurrent()
        assertEquals(1, repo.lineDetailTargetOrders.size)

        viewModel.onScreenPaused()
        assertFalse(viewModel.isPollingActive)

        // 后台超过一个周期后回到前台：立即刷新一次并恢复轮询
        now += 11_000L
        viewModel.onScreenResumed()
        testScheduler.runCurrent()
        assertEquals(2, repo.lineDetailTargetOrders.size)
        assertTrue(viewModel.isPollingActive)

        viewModel.onScreenPaused()
    }

    @Test
    fun testScreenResume_noopWhenAutoPollingDisabled() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        viewModel.onScreenResumed()
        assertFalse(viewModel.isPollingActive)
    }

    @Test
    fun testToggleFavorite_postsMessages() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        viewModel.toggleFavoriteStop()
        testScheduler.runCurrent()
        // 没有分组：提示条不带「换分组」
        val added = viewModel.uiState.value.userMessages.single()
        assertEquals("已收藏", added.text)
        assertNull(added.action)

        viewModel.onMessageShown(added.id)
        assertTrue(viewModel.uiState.value.userMessages.isEmpty())

        viewModel.toggleFavoriteStop()
        testScheduler.runCurrent()
        assertEquals("已取消收藏", viewModel.uiState.value.userMessages.single().text)
    }

    @Test
    fun testToggleFavorite_withGroups_offersChangeGroup() = runTest(main.dispatcher) {
        fakeRepository = LineFakes(defaultCity, groups = listOf(FavoriteGroup(id = "g1", name = "上班")))
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(line = forwardDirection, reverseDirection = reverseDirection, stops = stops, buses = buses, targetOrder = 2)
        )
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        viewModel.toggleFavoriteStop()
        testScheduler.runCurrent()
        val message = viewModel.uiState.value.userMessages.single()
        assertEquals("已收藏", message.text)
        assertEquals(LineUserMessage.Action.CHANGE_GROUP, message.action)
        assertNull(viewModel.uiState.value.favoriteGroupId)

        viewModel.onMessageShown(message.id)
        viewModel.openGroupPicker()
        assertTrue(viewModel.uiState.value.isGroupPickerOpen)
        assertEquals(listOf("上班"), viewModel.uiState.value.favoriteGroups.map { it.name })

        viewModel.moveFavoriteToGroup("g1")
        testScheduler.runCurrent()
        val state = viewModel.uiState.value
        assertFalse(state.isGroupPickerOpen)
        assertEquals("g1", state.favoriteGroupId)
        assertEquals("已移到「上班」", state.userMessages.single().text)
    }

    @Test
    fun testOpenGroupPicker_ignoredWhenNotFavorite() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        viewModel.openGroupPicker()
        assertFalse(viewModel.uiState.value.isGroupPickerOpen)
    }

    @Test
    fun unavailableRemindersDoNotOpenOrSave() = runTest(main.dispatcher) {
        val backing = FakeScheduledReminderRepository()
        val unavailable = object : com.trackr.data.repository.IScheduledReminderRepository by backing {
            override val unavailableReason = "此平台尚未接入定时提醒"
        }
        val viewModel = createViewModel(targetOrder = 2, reminders = unavailable)
        testScheduler.runCurrent()
        viewModel.openReminderDialog()
        assertFalse(viewModel.uiState.value.isReminderDialogOpen)
        viewModel.saveReminder(7, 30, setOf(2), true)
        testScheduler.runCurrent()
        assertTrue(backing.reminders.value.isEmpty())
        assertTrue(viewModel.uiState.value.userMessages.all { it.text == unavailable.unavailableReason })
        assertTrue(viewModel.uiState.value.userMessages.isNotEmpty())
    }

    @Test
    fun testSaveReminder_savesSelectedStopAndPostsMessage() = runTest(main.dispatcher) {
        val reminders = FakeScheduledReminderRepository()
        val viewModel = createViewModel(targetOrder = 2, reminders = reminders)
        testScheduler.runCurrent()

        viewModel.openReminderDialog()
        assertTrue(viewModel.uiState.value.isReminderDialogOpen)

        viewModel.saveReminder(hour = 7, minute = 30, daysOfWeek = setOf(2, 3, 4, 5, 6), autoStartTracking = true)
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isReminderDialogOpen)
        val saved: ScheduledReminder = reminders.reminders.value.single()
        assertEquals("line_001", saved.lineId)
        assertEquals("人民广场", saved.targetStopName)
        assertEquals(2, saved.targetOrder)
        assertEquals(3, saved.totalStops)
        assertEquals("上海", saved.cityName)
        assertTrue(saved.autoStartLiveTracking)
        assertTrue(saved.id.isNotBlank())
        val text = viewModel.uiState.value.userMessages.single().text
        assertTrue(text.startsWith("已设好定时提醒：${saved.formatTime()}"), text)
    }

    @Test
    fun testSwitchOppositeDirection_findsSameNameStop() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = reverseDirection,
                reverseDirection = forwardDirection,
                stops = stops.reversed().mapIndexed { i, stop -> stop.copy(stopId = "r${i + 1}", order = i + 1) },
                buses = emptyList()
            )
        )
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertEquals("line_002", state.static?.line?.lineId)
        assertEquals("人民广场", state.selectedStop?.name)
        assertEquals(PanelMode.STATION_CARD, state.panelMode)
    }

    // ---------- 选中的候车站不能被刷新换掉 ----------

    private val duplicateOrderStops = listOf(
        BusStop(stopId = "d1", name = "汉口路", order = 1),
        BusStop(stopId = "d2", name = "人民广场", order = 2),
        BusStop(stopId = "d3", name = "南京路", order = 2),
        BusStop(stopId = "d4", name = "上海体育馆", order = 3)
    )

    private fun useDuplicateOrderStops() {
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(line = forwardDirection, reverseDirection = reverseDirection, stops = duplicateOrderStops, buses = buses)
        )
    }

    @Test
    fun selectStop_duplicateOrder_keepsTappedStopAfterRefresh() = runTest(main.dispatcher) {
        useDuplicateOrderStops()
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        viewModel.selectStop(duplicateOrderStops[2])
        testScheduler.runCurrent()
        assertEquals("南京路", viewModel.uiState.value.selectedStop?.name)

        viewModel.refreshNow()
        testScheduler.runCurrent()
        assertEquals("南京路", viewModel.uiState.value.selectedStop?.name)
    }

    @Test
    fun initialLoad_duplicateOrder_usesEntryStationId() = runTest(main.dispatcher) {
        useDuplicateOrderStops()
        val viewModel = createViewModel(targetOrder = 2, stationId = "d3")
        testScheduler.runCurrent()

        assertEquals("南京路", viewModel.uiState.value.selectedStop?.name)
    }

    @Test
    fun selectStop_orderShifted_findsStopByIdentity() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()
        viewModel.selectStop(stops[2])
        testScheduler.runCurrent()

        // 上游站表多了一站，站序整体后移：还应该是用户选的那一站，不能被第 3 站的新站顶替
        val shifted = listOf(BusStop(stopId = "s0", name = "新增站", order = 1)) +
            stops.map { it.copy(order = it.order + 1) }
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(line = forwardDirection, reverseDirection = reverseDirection, stops = shifted, buses = buses)
        )
        viewModel.refreshNow()
        testScheduler.runCurrent()

        assertEquals("s3", viewModel.uiState.value.selectedStop?.stopId)
        assertEquals(4, viewModel.uiState.value.selectedStop?.order)
    }

    @Test
    fun selectStop_stopsSendingEntryStationId() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 2, stationId = "s2", realtime = repo)
        testScheduler.runCurrent()
        assertEquals("s2", repo.stationIds.last())

        viewModel.selectStop(stops[2])
        testScheduler.runCurrent()

        assertEquals(3, repo.lineDetailTargetOrders.last())
        assertNull(repo.stationIds.last())
    }

    @Test
    fun switchDirection_lateOldDirectionResponse_isIgnored() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 1, realtime = repo)
        testScheduler.runCurrent()

        // 旧方向的刷新发出去了但还没回来，用户此时换向
        val oldResponse = CompletableDeferred<Unit>()
        repo.lineGates["line_001"] = oldResponse
        viewModel.refreshNow()
        testScheduler.runCurrent()

        fakeRepository.lineDetailResult = Result.success(reverseDetail())
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()
        assertEquals("汉口路", viewModel.uiState.value.selectedStop?.name)

        oldResponse.complete(Unit)
        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertEquals("line_002", state.static?.line?.lineId)
        assertEquals("汉口路", state.selectedStop?.name)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun staleRequest_sameLineCannotReplaceLatestStopEtaOrReportOldFailure() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val vm = createViewModel(targetOrder = 2, realtime = repo)
        testScheduler.runCurrent()
        val detail = fakeRepository.lineDetailResult!!.getOrThrow()
        for (oldResult in listOf(Result.success(detail), Result.failure(IllegalStateException("过期失败")))) {
            val gate = CompletableDeferred<Unit>()
            repo.lineGates[forwardDirection.lineId] = gate
            fakeRepository.lineDetailResult = oldResult
            vm.selectStop(stops[1])
            testScheduler.runCurrent()
            repo.lineGates.clear()
            val current = detail.copy(targetOrder = 3, buses = listOf(buses.single().copy(etaSeconds = 360)))
            fakeRepository.lineDetailResult = Result.success(current)
            vm.selectStop(stops[2])
            testScheduler.runCurrent()
            gate.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(stops[2], vm.uiState.value.selectedStop)
            assertEquals(current.buses, vm.uiState.value.live?.buses)
            assertNull(vm.uiState.value.errorMessage)
        }
    }

    @Test
    fun staleRequest_returnToOriginalStopKeepsNewPullIndicators() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val vm = createViewModel(targetOrder = 2, realtime = repo)
        testScheduler.runCurrent()
        val old = CompletableDeferred<Unit>()
        repo.lineGates[forwardDirection.lineId] = old
        vm.refreshNow(fromPull = true)
        testScheduler.runCurrent()
        repo.lineGates.clear()
        vm.selectStop(stops[2])
        testScheduler.runCurrent()
        vm.selectStop(stops[1])
        testScheduler.runCurrent()
        val latest = CompletableDeferred<Unit>()
        repo.lineGates[forwardDirection.lineId] = latest
        vm.refreshNow(fromPull = true)
        testScheduler.runCurrent()
        old.complete(Unit)
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.isRefreshing)
        assertTrue(vm.uiState.value.isPullRefreshing)
        latest.complete(Unit)
        testScheduler.runCurrent()
        assertFalse(vm.uiState.value.isRefreshing)
        assertFalse(vm.uiState.value.isPullRefreshing)
    }

    @Test
    fun staleRequest_entryDirectionLookupCannotReplaceManualSelection() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val gate = CompletableDeferred<Unit>()
        repo.lineGates[reverseDirection.lineId] = gate
        fakeRepository.realtime.lineDetailsMap[reverseDirection.lineId] = reverseDetail()
        val key = LineStopsCache.keyOf(DataSourceType.CUSTOM, "034", "", forwardDirection.lineId)
        val cache = FakeLineStopsCache(
            mutableMapOf(key to CachedLineStops(forwardDirection, reverseDirection, stops, fetchedAtMillis = 1L))
        )
        val vm = createViewModel(
            targetOrder = 1, boardStopName = "人民广场", alightStopName = "汉口路", realtime = repo, cache = cache
        )
        testScheduler.runCurrent()
        assertEquals(reverseDirection.lineId, repo.lineIds.last())
        vm.selectStop(stops[2])
        testScheduler.runCurrent()
        gate.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(forwardDirection, vm.uiState.value.static?.line)
        assertEquals(stops[2], vm.uiState.value.selectedStop)
        assertEquals(3, repo.lineDetailTargetOrders.last())
    }

    @Test
    fun staleRequest_initialFallbackDoesNotRestartOldStopLoad() = runTest(main.dispatcher) {
        val repo = CountingLineRepository(fakeRepository.realtime)
        val detail = fakeRepository.lineDetailResult!!.getOrThrow()
        val gate = CompletableDeferred<Unit>()
        repo.timetableGate = gate
        fakeRepository.lineDetailResult = Result.success(detail.copy(buses = emptyList()))
        val vm = createViewModel(realtime = repo)
        testScheduler.runCurrent()
        assertEquals(1, repo.timetableCities.size)
        fakeRepository.lineDetailResult = Result.success(detail.copy(targetOrder = 3))
        vm.selectStop(stops[2])
        testScheduler.runCurrent()
        gate.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(listOf<Int?>(null, 3), repo.lineDetailTargetOrders)
        assertEquals(stops[2], vm.uiState.value.selectedStop)
    }

    @Test
    fun staleRequest_timetableAfterDirectionSwitchCannotOpenOrReportError() = runTest(main.dispatcher) {
        for (result in listOf(fakeRepository.timetableResult, Result.failure(IllegalStateException("旧方向失败")))) {
            val repo = CountingLineRepository(fakeRepository.realtime)
            fakeRepository.lineDetailResult = Result.success(
                BusLineDetail(line = forwardDirection, reverseDirection = reverseDirection, stops = stops, buses = buses)
            )
            val vm = createViewModel(targetOrder = 2, realtime = repo)
            testScheduler.runCurrent()
            val gate = CompletableDeferred<Unit>()
            repo.timetableGate = gate
            fakeRepository.timetableResult = result
            vm.loadTimetable()
            testScheduler.runCurrent()
            assertEquals(1, repo.timetableCities.size)
            repo.timetableGate = null
            fakeRepository.lineDetailResult = Result.success(reverseDetail().copy(buses = buses))
            vm.switchOppositeDirection()
            testScheduler.runCurrent()
            gate.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(reverseDirection, vm.uiState.value.static?.line)
            assertFalse(vm.uiState.value.isTimetableSheetOpen)
            assertNull(vm.uiState.value.errorMessage)
        }
    }

    // ---------- 底栏换向 ----------

    @Test
    fun switchDirection_staysSwitchingUntilReverseLineArrives() = runTest(main.dispatcher) {
        val counting = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 2, realtime = counting)
        testScheduler.runCurrent()

        fakeRepository.lineDetailResult = Result.success(reverseDetail())
        counting.gate = CompletableDeferred()
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()

        // 请求还没回来：底栏换向钮转圈并禁用，挡住连点
        assertTrue(viewModel.uiState.value.isSwitchingDirection)

        counting.gate?.complete(Unit)
        counting.gate = null
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isSwitchingDirection)
        assertEquals("line_002", viewModel.uiState.value.static?.line?.lineId)
    }

    @Test
    fun switchDirection_whileTracking_endsTrackingFirst() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()
        assertTrue(viewModel.startTrackingSelectedStop())
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isTrackingThisStop)

        fakeRepository.lineDetailResult = Result.success(reverseDetail())
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()

        assertEquals(1, trackingController.stopCount)
        assertTrue(viewModel.uiState.value.userMessages.any { it.text == "已结束追踪" })
        assertFalse(viewModel.uiState.value.isTrackingThisStop)
    }

    @Test
    fun switchDirection_withoutSameNameStop_fallsBackAndExplains() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        // 反向线站名全不一样：只能退回默认候车站，并说明为什么换了站
        val renamed = listOf(
            BusStop(stopId = "r1", name = "甲站", order = 1),
            BusStop(stopId = "r2", name = "乙站", order = 2),
            BusStop(stopId = "r3", name = "丙站", order = 3)
        )
        fakeRepository.lineDetailResult = Result.success(reverseDetail(stops = renamed))
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertEquals("甲站", state.selectedStop?.name)
        assertEquals(
            "反向线路没有「人民广场」，已选 甲站",
            state.userMessages.single().text
        )
    }

    @Test
    fun switchDirection_failure_rollsBackToCurrentLine() = runTest(main.dispatcher) {
        val counting = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 2, realtime = counting)
        testScheduler.runCurrent()
        counting.lineIds.clear()

        fakeRepository.lineDetailResult = Result.failure(IllegalStateException("boom"))
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()

        assertEquals("换向失败，请稍后重试", viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isSwitchingDirection)

        // 失败后线路 id 回滚：下一轮刷新仍然请求原来的方向
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(line = forwardDirection, reverseDirection = reverseDirection, stops = stops, buses = buses, targetOrder = 2)
        )
        viewModel.refreshNow(fromPull = false)
        testScheduler.runCurrent()
        assertEquals("line_001", counting.lineIds.last())
    }

    @Test
    fun switchDirection_blankReverseLineId_isIgnored() = runTest(main.dispatcher) {
        // 旧缓存里可能留着 lineId 为空的反向：当没有，别发一条必然失败的请求
        fakeRepository.lineDetailResult = Result.success(
            BusLineDetail(
                line = forwardDirection,
                reverseDirection = reverseDirection.copy(lineId = ""),
                stops = stops,
                buses = buses,
                targetOrder = 2
            )
        )
        val counting = CountingLineRepository(fakeRepository.realtime)
        val viewModel = createViewModel(targetOrder = 2, realtime = counting)
        testScheduler.runCurrent()
        counting.lineIds.clear()

        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()

        assertTrue(counting.lineIds.isEmpty())
        assertEquals("line_001", viewModel.uiState.value.static?.line?.lineId)
        assertFalse(viewModel.uiState.value.isSwitchingDirection)
    }

    private fun reverseDetail(stops: List<BusStop> = reversedStops()) = BusLineDetail(
        line = reverseDirection,
        reverseDirection = forwardDirection,
        stops = stops,
        buses = emptyList()
    )

    private fun reversedStops(): List<BusStop> = stops.reversed().mapIndexed { i, stop ->
        stop.copy(stopId = "r${i + 1}", order = i + 1)
    }

    @Test
    fun watchTogether_lineThatIsNotThePrimary_showsTrackingForThisStop() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 2)
        testScheduler.runCurrent()

        // 一起等里排第一的是 9 路，这条线（49 路）是第二条
        trackingController.start(
            TrackingTarget.WatchTogether(
                cityId = "034",
                stopId = "s2",
                stopName = "人民广场",
                lines = listOf(WatchLine(lineId = "line_009", lineName = "9路", stopOrder = 2), WatchLine(lineId = "line_001", lineName = "49路", stopOrder = 2))
            )
        )
        testScheduler.runCurrent()

        val session = viewModel.activeTrackingSession.value
        assertTrue(session.isActive)
        // 状态按这条线自己的数据拼：站序、线名都是它的
        assertEquals("line_001", session.lineId)
        assertEquals("49路", session.lineName)
        assertEquals(2, session.targetOrder)
        assertTrue(viewModel.uiState.value.isTrackingThisStop)

        // 结束追踪只去掉这一条，一起等还在
        viewModel.stopTracking()
        testScheduler.runCurrent()
        assertEquals(listOf("line_009"), trackingRepository.session.value?.watchTarget?.lines?.map { it.lineId })
        assertFalse(viewModel.activeTrackingSession.value.isActive)
    }

    // ---------- 从路线规划进来：按上车站名定站和方向 ----------

    /** 高德方案没对齐时站序是占位的 1：按站名停在上车站，不停首站，并按该站再请求一次拿准 ETA */
    @Test
    fun entryStopName_overridesPlaceholderOrder() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 1, boardStopName = "人民广场", alightStopName = "上海体育馆")
        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertEquals("人民广场", state.selectedStop?.name)
        assertEquals(2, state.entryStopOrder)
        assertEquals("line_001", state.static?.line?.lineId)
        assertEquals(listOf<Int?>(1, 2), fakeRepository.realtime.lineDetailTargetOrders)
    }

    /** 当前方向上车站在下车站后面：换到反向，停在反向的上车站 */
    @Test
    fun entryStopName_wrongDirection_switchesToReverse() = runTest(main.dispatcher) {
        val reverseStops = listOf(
            BusStop(stopId = "r1", name = "上海体育馆", order = 1),
            BusStop(stopId = "r2", name = "人民广场", order = 2),
            BusStop(stopId = "r3", name = "汉口路", order = 3)
        )
        fakeRepository.realtime.lineDetailsMap["line_001"] = BusLineDetail(
            line = forwardDirection, reverseDirection = reverseDirection, stops = stops, buses = buses
        )
        fakeRepository.realtime.lineDetailsMap["line_002"] = BusLineDetail(
            line = reverseDirection, reverseDirection = forwardDirection, stops = reverseStops, buses = emptyList()
        )

        val viewModel = createViewModel(targetOrder = 1, boardStopName = "人民广场", alightStopName = "汉口路")
        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertEquals("line_002", state.static?.line?.lineId)
        assertEquals("r2", state.selectedStop?.stopId)
        assertEquals(2, state.entryStopOrder)
        // 之后的请求（含轮询）都走反向
        assertEquals("line_002", fakeRepository.realtime.lineDetailCalls.last())
        assertEquals(2, fakeRepository.realtime.lineDetailTargetOrders.last())
    }

    /** 两个方向都找不到这个站名：退回原来的站序逻辑 */
    @Test
    fun entryStopName_notFound_fallsBackToOrder() = runTest(main.dispatcher) {
        val viewModel = createViewModel(targetOrder = 3, boardStopName = "不存在的站")
        testScheduler.runCurrent()

        assertEquals("上海体育馆", viewModel.uiState.value.selectedStop?.name)
        assertEquals("line_001", viewModel.uiState.value.static?.line?.lineId)
    }

    /**
     * Issue #62：首页城市切到 A（如上海 034），从收藏夹点进 B 城市（如深圳 051）的线路时，
     * 线路详情请求、换向、时刻表、站表缓存与收藏状态均使用该线路所属的 cityId，而不是全局选中的 A 城市。
     */
    @Test
    fun crossCityLine_usesLineCityIdInsteadOfSelectedCity() = runTest(main.dispatcher) {
        // 全局选中城市为上海 034，但打开的是深圳 051 的收藏线路
        val counting = CountingLineRepository(fakeRepository.realtime)
        val cache = FakeLineStopsCache()
        fakeRepository.realtime.lineDetailsMap["line_001"] = BusLineDetail(
            line = forwardDirection,
            reverseDirection = reverseDirection,
            stops = stops,
            buses = buses,
            targetOrder = 2
        )
        fakeRepository.realtime.lineDetailsMap["line_002"] = BusLineDetail(
            line = reverseDirection,
            reverseDirection = forwardDirection,
            stops = stops.reversed().mapIndexed { idx, s -> s.copy(order = idx + 1) },
            buses = emptyList(),
            targetOrder = 2
        )

        val viewModel = createViewModel(
            cityId = "051",
            targetOrder = 2,
            realtime = counting,
            cache = cache
        )
        testScheduler.runCurrent()

        // 1) 初次请求与写缓存用的都是 051，不是 selectedCity 的 034
        assertEquals(listOf("051"), counting.lineDetailCities.map { it.cityId })
        assertTrue(cache.writes.single().first.contains("|051|"))
        assertFalse(viewModel.uiState.value.isFavorite)

        // 2) 收藏与取消收藏按 051 生成 id，与首页收藏夹里的 051_line_001_2 一致
        viewModel.toggleFavoriteStop()
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isFavorite)
        val savedFav = fakeRepository.favorites.value.single()
        assertEquals("051_line_001_2", savedFav.id)
        assertEquals("051", savedFav.cityId)

        // 3) 拉取时刻表也传 051
        viewModel.loadTimetable()
        testScheduler.runCurrent()
        assertEquals("051", counting.timetableCities.last().cityId)

        // 4) 换向请求也传 051
        viewModel.switchOppositeDirection()
        testScheduler.runCurrent()
        assertTrue(counting.lineDetailCities.all { it.cityId == "051" })
    }
}

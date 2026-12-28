package com.trackr.ui.screens.routeedit

import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.TransitSearchResult
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.FakeUserLocationStore
import com.trackr.core.testing.InMemoryRouteGroupRepository
import com.trackr.core.testing.MainDispatcherHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RouteEditViewModelTest {

    private val main = MainDispatcherHolder()

    private lateinit var settings: FakeSettingsRepository
    private lateinit var realtime: FakeRealtimeRepository
    private lateinit var groupRepository: InMemoryRouteGroupRepository
    private lateinit var favoritesRepository: FakeFavoritesRepository
    private lateinit var userLocationStore: FakeUserLocationStore

    @BeforeTest
    fun setup() {
        main.install()
        settings = FakeSettingsRepository(TransitCity(cityId = "0755", cityName = "深圳"))
        realtime = FakeRealtimeRepository(currentCity = { settings.selectedCity.value })
        groupRepository = InMemoryRouteGroupRepository(main.dispatcher)
        favoritesRepository = FakeFavoritesRepository()
        userLocationStore = FakeUserLocationStore()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun createViewModel(editingGroupId: String? = null) = RouteEditViewModel(
        editingGroupId = editingGroupId,
        groupRepository = groupRepository,
        favoritesRepository = favoritesRepository,
        realtime = realtime,
        settings = settings,
        userLocationStore = userLocationStore,
        ioDispatcher = main.dispatcher
    )

    @Test
    fun computeCommonDownstreamStops_intersectsSelectedLinesWithPerLineOrders() {
        val c8 = CandidateLine(cityId = "0755", lineId = "L8", lineName = "8路", fromStopOrder = 2, toStopOrder = 0)
        val c15 = CandidateLine(cityId = "0755", lineId = "L15", lineName = "15路", fromStopOrder = 5, toStopOrder = 0)
        val detail8 = BusLineDetail(
            line = BusLineDirection(lineId = "L8", name = "8路", startStop = "始发", endStop = "西站"),
            stops = listOf(
                BusStop("s1", "前站", 1),
                BusStop("sx", "X站", 2),
                BusStop("sm1", "独有站1", 3),
                BusStop("sc", "C站", 4),
                BusStop("sd", "D站", 5)
            ),
            buses = emptyList()
        )
        val detail15 = BusLineDetail(
            line = BusLineDirection(lineId = "L15", name = "15路", startStop = "始发", endStop = "南站"),
            stops = listOf(
                BusStop("sx", "X站", 5),
                BusStop("sm2", "独有站2", 6),
                BusStop("sm3", "独有站3", 7),
                BusStop("sc", "C站", 8),
                BusStop("se", "E站", 9)
            ),
            buses = emptyList()
        )

        val common = RouteEditViewModel.computeCommonDownstreamStops(
            candidates = listOf(c8, c15),
            details = mapOf("L8" to detail8, "L15" to detail15),
            fromStopName = "X站"
        )
        assertEquals(listOf("C站"), common.map { it.stop.name })
        val c = common.single()
        assertEquals(mapOf("L8" to 4, "L15" to 8), c.perLineOrders)
        assertEquals(2, c.minRideStops)
        assertEquals(3, c.maxRideStops)
    }

    @Test
    fun createTwoLegCustomRoute_inheritsTransferStopAndSavesMultiLineLeg() = runTest(main.dispatcher) {
        val line7 = BusLineDirection(lineId = "L7", name = "7路", startStop = "东", endStop = "西")
        val line8 = BusLineDirection(lineId = "L8", name = "8路", startStop = "南", endStop = "北")
        val line15 = BusLineDirection(lineId = "L15", name = "15路", startStop = "南", endStop = "北")

        val stopA = NearbyStop(
            stopId = "st_a",
            name = "A站",
            wgsLat = 22.54,
            wgsLng = 114.05,
            lines = listOf(NearbyStopLineStatus(line7, targetOrder = 2, targetStopId = "st_a", targetStopName = "A站"))
        )
        val stopX = NearbyStop(
            stopId = "st_x",
            name = "X站",
            wgsLat = 22.55,
            wgsLng = 114.06,
            lines = listOf(
                NearbyStopLineStatus(line8, targetOrder = 3, targetStopId = "st_x", targetStopName = "X站"),
                NearbyStopLineStatus(line15, targetOrder = 6, targetStopId = "st_x", targetStopName = "X站")
            )
        )
        realtime.lineDetailsMap["L7"] = BusLineDetail(
            line = line7,
            stops = listOf(
                BusStop("st_0", "起点", 1),
                BusStop("st_a", "A站", 2, wgsLat = 22.54, wgsLng = 114.05),
                BusStop("st_x", "X站", 5, wgsLat = 22.55, wgsLng = 114.06)
            ),
            buses = emptyList()
        )
        realtime.lineDetailsMap["L8"] = BusLineDetail(
            line = line8,
            stops = listOf(
                BusStop("st_x", "X站", 3, wgsLat = 22.55, wgsLng = 114.06),
                BusStop("st_c", "C站", 8, wgsLat = 22.56, wgsLng = 114.07)
            ),
            buses = emptyList()
        )
        realtime.lineDetailsMap["L15"] = BusLineDetail(
            line = line15,
            stops = listOf(
                BusStop("st_x", "X站", 6, wgsLat = 22.55, wgsLng = 114.06),
                BusStop("st_c", "C站", 12, wgsLat = 22.56, wgsLng = 114.07)
            ),
            buses = emptyList()
        )

        val vm = createViewModel()
        // 第 1 程：选 A 站 -> 勾选 7 路 -> 选 X 站下车
        realtime.stopDetailResult = Result.success(listOf(stopA))
        vm.onEvent(RouteEditEvent.PickBoardStop(0, DraftStop("st_a", "A站", wgsLat = 22.54, wgsLng = 114.05)))
        advanceUntilIdle()
        assertIs<RouteEditSheet.LinePicker>(vm.uiState.value.sheet)
        vm.onEvent(RouteEditEvent.ToggleCandidateLine("L7"))
        vm.onEvent(RouteEditEvent.ConfirmLinePicker)
        advanceUntilIdle()
        val alight0 = assertIs<RouteEditSheet.AlightPicker>(vm.uiState.value.sheet)
        assertEquals(listOf("X站"), alight0.options.map { it.stop.name })
        vm.onEvent(RouteEditEvent.PickAlightStop(0, alight0.options.single()))

        // 添加第 2 程：自动承接 X 站并打开线路选择
        realtime.stopDetailResult = Result.success(listOf(stopX))
        vm.onEvent(RouteEditEvent.AddLeg)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.legs.size)
        assertEquals("X站", vm.uiState.value.legs[1].fromStop?.name)
        assertIs<RouteEditSheet.LinePicker>(vm.uiState.value.sheet)
        vm.onEvent(RouteEditEvent.ToggleCandidateLine("L8"))
        vm.onEvent(RouteEditEvent.ToggleCandidateLine("L15"))
        vm.onEvent(RouteEditEvent.ConfirmLinePicker)
        advanceUntilIdle()
        val alight1 = assertIs<RouteEditSheet.AlightPicker>(vm.uiState.value.sheet)
        assertEquals(listOf("C站"), alight1.options.map { it.stop.name })
        vm.onEvent(RouteEditEvent.PickAlightStop(1, alight1.options.single()))

        // 保存
        vm.onEvent(RouteEditEvent.Save)
        advanceUntilIdle()

        val savedId = assertNotNull(vm.uiState.value.savedGroupId)
        val saved = assertNotNull(groupRepository.getGroupById(savedId))
        assertEquals("A站 → C站", saved.name)
        assertEquals(2, saved.legs.size)
        assertEquals(listOf("L7"), saved.legs[0].candidateLines.map { it.lineId })
        assertEquals(5, saved.legs[0].candidateLines.single().toStopOrder)
        assertEquals(listOf("L8", "L15"), saved.legs[1].candidateLines.map { it.lineId })
        assertEquals(8, saved.legs[1].candidateLines[0].toStopOrder)
        assertEquals(12, saved.legs[1].candidateLines[1].toStopOrder)
    }

    @Test
    fun editExistingRoute_updatesInPlace() = runTest(main.dispatcher) {
        val existing = TransitGroup(
            id = "custom_1",
            name = "老路线",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "A站",
                    fromStopId = "st_a",
                    toStopName = "B站",
                    toStopId = "st_b",
                    candidateLines = listOf(
                        CandidateLine(cityId = "0755", lineId = "L7", lineName = "7路", fromStopOrder = 2, toStopOrder = 6)
                    )
                )
            )
        )
        groupRepository.addGroup(existing)

        val vm = createViewModel(editingGroupId = "custom_1")
        assertTrue(vm.uiState.value.isEditing)
        assertEquals("老路线", vm.uiState.value.routeName)

        vm.onEvent(RouteEditEvent.UpdateName("新通勤路线"))
        vm.onEvent(RouteEditEvent.Save)
        advanceUntilIdle()

        assertEquals("custom_1", vm.uiState.value.savedGroupId)
        assertEquals("新通勤路线", groupRepository.getGroupById("custom_1")?.name)
        assertFalse(groupRepository.getGroupById("custom_1")?.isTemporary ?: true)
    }

    @Test
    fun selectPlatform_fetchesLinesForEmptyShellPlatformAndPreservesPreviousPlatformLines() = runTest(main.dispatcher) {
        val northLine = BusLineDirection(lineId = "L7_N", name = "7路", startStop = "南站", endStop = "北站", direction = 0)
        val southLine = BusLineDirection(lineId = "L7_S", name = "7路", startStop = "北站", endStop = "南站", direction = 1)
        val northPlatform = NearbyStop(
            stopId = "st_a_n",
            name = "A站",
            physicalStId = "phy_n",
            namesakeStId = "ns_a",
            wgsLat = 22.54,
            wgsLng = 114.05,
            lines = listOf(NearbyStopLineStatus(northLine, targetOrder = 2, targetStopId = "st_a_n", targetStopName = "A站"))
        )
        val southShell = NearbyStop(
            stopId = "st_a_s",
            name = "A站",
            physicalStId = "phy_s",
            namesakeStId = "ns_a",
            wgsLat = 22.5405,
            wgsLng = 114.0505,
            lines = emptyList()
        )
        val southPopulated = southShell.copy(
            lines = listOf(NearbyStopLineStatus(southLine, targetOrder = 4, targetStopId = "st_a_s", targetStopName = "A站"))
        )

        val vm = createViewModel()
        // 首次查询返回北向（有线路）+ 南向（空壳）
        realtime.stopDetailResult = Result.success(listOf(northPlatform, southShell))
        vm.onEvent(RouteEditEvent.PickBoardStop(0, DraftStop("st_a_n", "A站", physicalStId = "phy_n", namesakeStId = "ns_a")))
        advanceUntilIdle()

        val initialPicker = assertIs<RouteEditSheet.LinePicker>(vm.uiState.value.sheet)
        assertEquals(2, initialPicker.platforms.size)
        assertEquals(listOf("往 北站", "站台 2"), initialPicker.platformLabels)
        assertEquals(0, initialPicker.selectedPlatformIndex)

        // 切换到南向站台：应重新请求该站台详情，补齐南向线路，同时保留北向线路与方向名
        realtime.stopDetailResult = Result.success(listOf(northPlatform.copy(lines = emptyList()), southPopulated))
        vm.onEvent(RouteEditEvent.SelectPlatform(1))
        advanceUntilIdle()

        val switchedPicker = assertIs<RouteEditSheet.LinePicker>(vm.uiState.value.sheet)
        assertEquals(1, switchedPicker.selectedPlatformIndex)
        assertFalse(switchedPicker.isSwitchingPlatform)
        assertEquals(listOf("往 北站", "往 南站"), switchedPicker.platformLabels)
        assertEquals(listOf("L7_N"), switchedPicker.platforms[0].lines.map { it.line.lineId })
        assertEquals(listOf("L7_S"), switchedPicker.platforms[1].lines.map { it.line.lineId })
        assertEquals("st_a_s", vm.uiState.value.legs[0].fromStop?.stopId)
    }

    @Test
    fun reverseLegDirection_inAlightPicker_switchesToReverseDirectionAndRecomputesDownstreamStops() = runTest(main.dispatcher) {
        val northDir = BusLineDirection(lineId = "L7_N", name = "7路", startStop = "南站", endStop = "北站", direction = 0)
        val southDir = BusLineDirection(lineId = "L7_S", name = "7路", startStop = "北站", endStop = "南站", direction = 1)
        val stopA = NearbyStop(
            stopId = "st_a_n",
            name = "A站",
            lines = listOf(NearbyStopLineStatus(northDir, targetOrder = 2, targetStopId = "st_a_n", targetStopName = "A站"))
        )
        realtime.lineDetailsMap["L7_N"] = BusLineDetail(
            line = northDir,
            reverseDirection = southDir,
            stops = listOf(
                BusStop("st_s", "南站", 1),
                BusStop("st_a_n", "A站", 2, physicalStId = "phy_n"),
                BusStop("st_n1", "北1站", 3),
                BusStop("st_n", "北站", 4)
            ),
            buses = emptyList()
        )
        realtime.lineDetailsMap["L7_S"] = BusLineDetail(
            line = southDir,
            reverseDirection = northDir,
            stops = listOf(
                BusStop("st_n", "北站", 1),
                BusStop("st_n1", "北1站", 2),
                BusStop("st_a_s", "A站", 3, physicalStId = "phy_s", wgsLat = 22.541, wgsLng = 114.051),
                BusStop("st_s1", "南1站", 4),
                BusStop("st_s", "南站", 5)
            ),
            buses = emptyList()
        )

        val vm = createViewModel()
        realtime.stopDetailResult = Result.success(listOf(stopA))
        vm.onEvent(RouteEditEvent.PickBoardStop(0, DraftStop("st_a_n", "A站")))
        advanceUntilIdle()
        vm.onEvent(RouteEditEvent.ToggleCandidateLine("L7_N"))
        vm.onEvent(RouteEditEvent.ConfirmLinePicker)
        advanceUntilIdle()

        val before = assertIs<RouteEditSheet.AlightPicker>(vm.uiState.value.sheet)
        assertTrue(before.canReverseDirection)
        assertEquals("往 北站", before.directionSummary)
        assertEquals(listOf("北1站", "北站"), before.options.map { it.stop.name })

        // 在下车站选单里直接点「换向」
        vm.onEvent(RouteEditEvent.ReverseLegDirection(0))
        advanceUntilIdle()

        val after = assertIs<RouteEditSheet.AlightPicker>(vm.uiState.value.sheet)
        assertTrue(after.canReverseDirection)
        assertEquals("往 南站", after.directionSummary)
        assertEquals(listOf("南1站", "南站"), after.options.map { it.stop.name })

        val leg = vm.uiState.value.legs[0]
        assertEquals(listOf("L7_S"), leg.candidateLines.map { it.lineId })
        assertEquals(3, leg.candidateLines.single().fromStopOrder)
        assertEquals("南站", leg.candidateLines.single().endStopName)
        assertEquals("st_a_s", leg.fromStop?.stopId)
    }

    private suspend fun startPendingReverse(gate: CompletableDeferred<Unit>): RouteEditViewModel {
        val line = BusLineDirection(lineId = "A", name = "7路", startStop = "南站", endStop = "北站")
        val reverse = line.copy(lineId = "A_rev", startStop = "北站", endStop = "南站")
        realtime.lineDetailsMap["A"] = BusLineDetail(
            line = line, reverseDirection = reverse, stops = emptyList(), buses = emptyList()
        )
        realtime.lineDetailsMap["A_rev"] = BusLineDetail(
            line = reverse, stops = listOf(BusStop("new", "甲站", 3)), buses = emptyList()
        )
        realtime.lineDetailHook = { if (it == "A_rev") gate.await() }
        val legs = listOf("A", "B").mapIndexed { index, id ->
            TransitLeg(
                legIndex = index, fromStopName = if (index == 0) "甲站" else "乙站", toStopName = "终点$id",
                candidateLines = listOf(CandidateLine(cityId = "0755", lineId = id, lineName = id, toStopOrder = 4))
            )
        }
        groupRepository.addGroup(TransitGroup(id = "pending", name = "测试", legs = legs))
        return createViewModel("pending").also { it.onEvent(RouteEditEvent.ReverseLegDirection(0)) }
    }

    @Test
    fun reverseLegDirection_reordered_updatesOnlyOriginalLeg() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val vm = startPendingReverse(gate)
        testScheduler.runCurrent()
        assertEquals("A_rev", realtime.lineDetailCalls.last())
        val (a, b) = vm.uiState.value.legs
        vm.onEvent(RouteEditEvent.MoveLegUp(1))
        val pendingIndex = vm.uiState.value.reversingLegIndex
        gate.complete(Unit)
        advanceUntilIdle()
        val (first, second) = vm.uiState.value.legs
        assertEquals(b, first)
        assertEquals(a.key, second.key)
        assertEquals("A_rev", second.candidateLines.single().lineId)
        assertEquals(null, second.toStop)
        assertEquals(1, pendingIndex)
        assertEquals(null, vm.uiState.value.reversingLegIndex)
    }

    @Test
    fun reverseLegDirection_removed_discardsPendingResult() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val vm = startPendingReverse(gate)
        testScheduler.runCurrent()
        assertEquals("A_rev", realtime.lineDetailCalls.last())
        val b = vm.uiState.value.legs.last()
        vm.onEvent(RouteEditEvent.RemoveLeg(0))
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(b), vm.uiState.value.legs)
        assertEquals(null, vm.uiState.value.message)
        assertEquals(null, vm.uiState.value.reversingLegIndex)
    }

    @Test
    fun reverseLegDirection_boardStopChanged_keepsNewDraft() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val vm = startPendingReverse(gate)
        testScheduler.runCurrent()
        assertEquals("A_rev", realtime.lineDetailCalls.last())
        vm.onEvent(RouteEditEvent.PickBoardStop(0, DraftStop("other", "丙站")))
        val edited = vm.uiState.value.legs
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(edited, vm.uiState.value.legs)
        assertEquals(null, vm.uiState.value.message)
        assertEquals(null, vm.uiState.value.reversingLegIndex)
    }

    @Test
    fun reverseLegDirection_onLegCard_reversesCandidateLinesAndClearsAlightStop() = runTest(main.dispatcher) {
        val northDir = BusLineDirection(lineId = "L7_N", name = "7路", startStop = "南站", endStop = "北站", direction = 0)
        val southDir = BusLineDirection(lineId = "L7_S", name = "7路", startStop = "北站", endStop = "南站", direction = 1)
        realtime.lineDetailsMap["L7_N"] = BusLineDetail(
            line = northDir,
            reverseDirection = southDir,
            stops = listOf(BusStop("st_a_n", "A站", 2), BusStop("st_n1", "北1站", 3)),
            buses = emptyList()
        )
        realtime.lineDetailsMap["L7_S"] = BusLineDetail(
            line = southDir,
            reverseDirection = northDir,
            stops = listOf(BusStop("st_a_s", "A站", 3), BusStop("st_s1", "南1站", 4)),
            buses = emptyList()
        )
        val existing = TransitGroup(
            id = "custom_rev",
            name = "测试",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "A站",
                    fromStopId = "st_a_n",
                    toStopName = "北1站",
                    toStopId = "st_n1",
                    candidateLines = listOf(
                        CandidateLine(cityId = "0755", lineId = "L7_N", lineName = "7路", fromStopOrder = 2, toStopOrder = 3, endStopName = "北站")
                    )
                )
            )
        )
        groupRepository.addGroup(existing)

        val vm = createViewModel(editingGroupId = "custom_rev")
        vm.onEvent(RouteEditEvent.ReverseLegDirection(0))
        advanceUntilIdle()

        val leg = vm.uiState.value.legs[0]
        assertEquals(listOf("L7_S"), leg.candidateLines.map { it.lineId })
        assertEquals(3, leg.candidateLines.single().fromStopOrder)
        assertEquals(0, leg.candidateLines.single().toStopOrder)
        assertEquals(null, leg.toStop)
        assertTrue(vm.uiState.value.message.orEmpty().contains("往 南站"))
    }

    @Test
    fun pickBoardStop_preservesSiblingPlatformsFromSearchWhenStopDetailReturnsSinglePlatform() = runTest(main.dispatcher) {
        val northLine = BusLineDirection(lineId = "L7_N", name = "7路", startStop = "南站", endStop = "北站", direction = 0)
        val southLine = BusLineDirection(lineId = "L7_S", name = "7路", startStop = "北站", endStop = "南站", direction = 1)
        val stopNorth = NearbyStop(
            stopId = "st_a_n",
            name = "A站",
            physicalStId = "phy_n",
            lines = listOf(NearbyStopLineStatus(northLine, targetOrder = 2, targetStopId = "st_a_n", targetStopName = "A站"))
        )
        val stopSouth = NearbyStop(
            stopId = "st_a_s",
            name = "A站",
            physicalStId = "phy_s",
            lines = listOf(NearbyStopLineStatus(southLine, targetOrder = 4, targetStopId = "st_a_s", targetStopName = "A站"))
        )

        val vm = createViewModel()
        realtime.searchResult = Result.success(TransitSearchResult(keyword = "A站", stops = listOf(stopNorth, stopSouth)))
        vm.onEvent(RouteEditEvent.OpenStopPicker(0))
        vm.onEvent(RouteEditEvent.UpdateStopQuery("A站"))
        advanceUntilIdle()

        // 即使 getStopDetail 只返回被点中的单侧站台，也应把搜索到的同站另一侧站台保留进站台切换栏
        realtime.stopDetailResult = Result.success(listOf(stopNorth))
        vm.onEvent(RouteEditEvent.PickBoardStop(0, DraftStop("st_a_n", "A站", physicalStId = "phy_n")))
        advanceUntilIdle()

        val picker = assertIs<RouteEditSheet.LinePicker>(vm.uiState.value.sheet)
        assertEquals(2, picker.platforms.size)
        assertEquals(listOf("往 北站", "往 南站"), picker.platformLabels)
    }

    @Test
    fun openLinePicker_withExistingAlightStop_filtersDirectLinesAndKeepsAlightStopOnConfirm() = runTest(main.dispatcher) {
        val line7 = BusLineDirection(lineId = "L7", name = "7路", startStop = "南站", endStop = "北站")
        val line15 = BusLineDirection(lineId = "L15", name = "15路", startStop = "东站", endStop = "北站")
        val line88 = BusLineDirection(lineId = "L88", name = "88路", startStop = "南站", endStop = "西站")
        val line99 = BusLineDirection(lineId = "L99", name = "99路", startStop = "北站", endStop = "南站")

        val stopA = NearbyStop(
            stopId = "st_a",
            name = "A站",
            lines = listOf(
                NearbyStopLineStatus(line7, targetOrder = 2, targetStopId = "st_a", targetStopName = "A站"),
                NearbyStopLineStatus(line15, targetOrder = 3, targetStopId = "st_a", targetStopName = "A站"),
                NearbyStopLineStatus(line88, targetOrder = 2, targetStopId = "st_a", targetStopName = "A站"),
                NearbyStopLineStatus(line99, targetOrder = 5, targetStopId = "st_a", targetStopName = "A站")
            )
        )
        realtime.stopDetailResult = Result.success(listOf(stopA))
        realtime.lineDetailsMap["L7"] = BusLineDetail(
            line = line7,
            stops = listOf(BusStop("st_a", "A站", 2), BusStop("st_b", "B站", 5)),
            buses = emptyList()
        )
        realtime.lineDetailsMap["L15"] = BusLineDetail(
            line = line15,
            stops = listOf(BusStop("st_a", "A站", 3), BusStop("st_m", "中站", 4), BusStop("st_b", "B站", 6)),
            buses = emptyList()
        )
        // 88路不到 B站
        realtime.lineDetailsMap["L88"] = BusLineDetail(
            line = line88,
            stops = listOf(BusStop("st_a", "A站", 2), BusStop("st_w", "西站", 5)),
            buses = emptyList()
        )
        // 99路反向：B站(2) 在 A站(5) 之前
        realtime.lineDetailsMap["L99"] = BusLineDetail(
            line = line99,
            stops = listOf(BusStop("st_b", "B站", 2), BusStop("st_a", "A站", 5)),
            buses = emptyList()
        )

        val vm = createViewModel()
        // 1. 先选 A站 -> 7路 -> B站
        vm.onEvent(RouteEditEvent.PickBoardStop(0, DraftStop("st_a", "A站")))
        advanceUntilIdle()
        vm.onEvent(RouteEditEvent.ToggleCandidateLine("L7"))
        vm.onEvent(RouteEditEvent.ConfirmLinePicker)
        advanceUntilIdle()
        val alightSheet = assertIs<RouteEditSheet.AlightPicker>(vm.uiState.value.sheet)
        vm.onEvent(RouteEditEvent.PickAlightStop(0, alightSheet.options.single { it.stop.name == "B站" }))
        advanceUntilIdle()

        // 2. 已有下车站 B站，再点「+ 选线路」：自动筛选可直达 B站 的线路（L7 和 L15）
        vm.onEvent(RouteEditEvent.OpenLinePicker(0))
        advanceUntilIdle()
        val picker = assertIs<RouteEditSheet.LinePicker>(vm.uiState.value.sheet)
        assertEquals("B站", picker.targetAlightStopName)
        assertTrue(picker.filterByAlightStop)
        assertFalse(picker.isFilteringDirectLines)
        assertEquals(mapOf("L7" to (2 to 5), "L15" to (3 to 6)), picker.directLineOrders)

        // 3. 勾选 L15 后点确定：直接保留下车站 B站，不强制重选下车站，且站序准确
        vm.onEvent(RouteEditEvent.ToggleCandidateLine("L15"))
        vm.onEvent(RouteEditEvent.ConfirmLinePicker)
        advanceUntilIdle()

        assertEquals(null, vm.uiState.value.sheet)
        val leg = vm.uiState.value.legs.single()
        assertEquals("B站", leg.toStop?.name)
        assertEquals(listOf("L7", "L15"), leg.candidateLines.map { it.lineId })
        assertEquals(listOf(5, 6), leg.candidateLines.map { it.toStopOrder })
    }
}

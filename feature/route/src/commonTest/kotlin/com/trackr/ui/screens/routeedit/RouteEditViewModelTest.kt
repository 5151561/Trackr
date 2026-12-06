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
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.FakeUserLocationStore
import com.trackr.core.testing.InMemoryRouteGroupRepository
import com.trackr.core.testing.MainDispatcherHolder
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
}

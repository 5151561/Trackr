package com.trackr.ui.screens.routedetail

import com.trackr.core.data.repository.DefaultTrackingRepository
import com.trackr.core.data.repository.InMemoryTrackingSessionStore
import com.trackr.core.data.route.DefaultRoutePlanRepository
import com.trackr.core.data.route.FavoriteGroupSelection
import com.trackr.core.data.route.RouteAlignmentService
import com.trackr.core.data.route.RouteGroupSaver
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.LiveBus
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.WatchLine
import com.trackr.core.testing.FakeAmapRouteGateway
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.FakeTrackingController
import com.trackr.core.testing.FakeUserLocationStore
import com.trackr.core.testing.InMemoryRouteGroupRepository
import com.trackr.core.testing.MainDispatcherHolder
import com.trackr.data.repository.FakeScheduledReminderRepository
import com.trackr.ui.screens.routeplan.RoutePlanViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [RouteDetailViewModel] 单元测试：覆盖候选线、分组 ETA、追踪与临时追踪转收藏。
 * 临时追踪转收藏用例和规划页 [RoutePlanViewModel] 共用一个仓库，与应用内一致。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RouteDetailViewModelTest {

    private val main = MainDispatcherHolder()

    private lateinit var settings: FakeSettingsRepository
    private lateinit var realtime: FakeRealtimeRepository
    private lateinit var groupRepository: InMemoryRouteGroupRepository
    private lateinit var selection: FavoriteGroupSelection
    private lateinit var alignment: RouteAlignmentService
    private lateinit var groupSaver: RouteGroupSaver
    private lateinit var trackingRepository: DefaultTrackingRepository
    private lateinit var trackingController: FakeTrackingController
    private lateinit var reminderRepository: FakeScheduledReminderRepository

    @BeforeTest
    fun setup() {
        main.install()
        settings = FakeSettingsRepository(TransitCity(cityId = "033", cityName = "杭州"))
        realtime = FakeRealtimeRepository(currentCity = { settings.selectedCity.value })
        groupRepository = InMemoryRouteGroupRepository(main.dispatcher)
        selection = FavoriteGroupSelection()
        alignment = RouteAlignmentService(settings, realtime, coordinator = null, ioDispatcher = main.dispatcher)
        groupSaver = RouteGroupSaver(groupRepository, alignment, selection)
        // 每个测试自己一份追踪会话，不会串状态
        trackingRepository = DefaultTrackingRepository(
            InMemoryTrackingSessionStore(),
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        trackingController = FakeTrackingController(trackingRepository)
        reminderRepository = FakeScheduledReminderRepository()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun createViewModel(): RouteDetailViewModel = RouteDetailViewModel(
        groupRepository = groupRepository,
        settings = settings,
        realtime = realtime,
        alignment = alignment,
        trackingRepository = trackingRepository,
        trackingController = trackingController,
        reminderRepository = reminderRepository,
        ioDispatcher = main.dispatcher,
        enableAutoRefresh = false
    )

    private fun createPlanViewModel(): RoutePlanViewModel = RoutePlanViewModel(
        routePlan = DefaultRoutePlanRepository(FakeAmapRouteGateway(), alignment, ioDispatcher = main.dispatcher),
        settings = settings,
        realtime = realtime,
        userLocationStore = FakeUserLocationStore(),
        groupRepository = groupRepository,
        groupSaver = groupSaver
    )

    /** 两路车的实时状态：[nearLineId] 在第 4 站（距候车站 5 还有 1 站），[farLineId] 在第 1 站（还有 4 站） */
    private fun stubTwoLines(nearLineId: String, farLineId: String) {
        realtime.lineDetailsMap[nearLineId] = BusLineDetail(
            line = BusLineDirection(lineId = nearLineId, name = "320路", startStop = "恒丰", endStop = "高新园"),
            stops = emptyList(),
            buses = listOf(
                LiveBus(busId = "b1", plateOrFleetNo = "粤B·58921", order = 4, segmentProgress = 0.5f, etaSeconds = 120)
            )
        )
        realtime.lineDetailsMap[farLineId] = BusLineDetail(
            line = BusLineDirection(lineId = farLineId, name = "M194路", startStop = "布吉", endStop = "高新园"),
            stops = emptyList(),
            buses = listOf(
                LiveBus(busId = "b2", plateOrFleetNo = "粤B·33210", order = 1, segmentProgress = 0.2f, etaSeconds = 480)
            )
        )
    }

    @Test
    fun testAddCandidateLineToLeg() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        val group = TransitGroup(
            id = "tg_single_line",
            name = "科技园",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "深大北门",
                    toStopName = "高新园",
                    candidateLines = listOf(
                        CandidateLine(
                            cityId = "033",
                            lineId = "320",
                            lineName = "320路",
                            fromStopOrder = 2,
                            toStopOrder = 6
                        )
                    )
                )
            )
        )
        groupSaver.saveGroup(group)
        testScheduler.runCurrent()

        val newCandidate = CandidateLine(
            cityId = "033",
            lineId = "m194",
            lineName = "M194路",
            fromStopOrder = 3,
            toStopOrder = 7
        )
        viewModel.addCandidateLineToLeg(group.id, 0, newCandidate)
        testScheduler.runCurrent()

        val updated = groupRepository.getGroupById(group.id)
        assertNotNull(updated)
        assertEquals(2, updated.legs[0].candidateLines.size)
        assertEquals("m194", updated.legs[0].candidateLines[1].lineId)
    }

    @Test
    fun testMultiLineEtaAggregationAndFastestLineSelection() = runTest(main.dispatcher) {
        val line1 = CandidateLine(
            cityId = "033",
            lineId = "line_320",
            lineName = "320路",
            source = DataSourceType.CUSTOM,
            fromStopOrder = 5,
            toStopOrder = 9
        )
        val line2 = CandidateLine(
            cityId = "033",
            lineId = "line_m194",
            lineName = "M194路",
            source = DataSourceType.CUSTOM,
            fromStopOrder = 5,
            toStopOrder = 10
        )
        val testGroup = TransitGroup(
            id = "tg_multi_line",
            name = "深大到高新园",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "深大北门",
                    toStopName = "高新园",
                    candidateLines = listOf(line1, line2)
                )
            )
        )

        // 两路车实时状态：320路 还有 1 站，M194路 还有 4 站
        stubTwoLines(nearLineId = "line_320", farLineId = "line_m194")

        val viewModel = createViewModel()
        groupSaver.saveGroup(testGroup)
        testScheduler.runCurrent()

        // 刷新实时 ETA
        val job = viewModel.refreshRealtimeEta(listOf(testGroup))
        job.join()
        testScheduler.advanceUntilIdle()

        val realtimeMap = viewModel.candidateRealtimeMap.value
        val info320 = realtimeMap["tg_multi_line_0_line_320"]
        val infoM194 = realtimeMap["tg_multi_line_0_line_m194"]

        assertNotNull(info320)
        assertNotNull(infoM194)

        assertEquals(1, info320.stopsAway)
        assertTrue(info320.isFastest)
        assertEquals("粤B·58921", info320.vehiclePlate)
        assertEquals("1站", info320.shortChipEta)

        assertEquals(4, infoM194.stopsAway)
        assertFalse(infoM194.isFastest)
        assertEquals("4站", infoM194.shortChipEta)

        // 验证默认自动选择最快到达的 320 路
        val selected = viewModel.selectedLineKeys.value["tg_multi_line_0"]
        assertEquals("line_320", selected)

        // 用户手动点击切换胶囊选择 M194 路
        viewModel.selectCandidateLine("tg_multi_line", 0, "line_m194")
        testScheduler.runCurrent()

        assertEquals("line_m194", viewModel.selectedLineKeys.value["tg_multi_line_0"])
    }

    @Test
    fun startGroupTracking_rejected_reportsFailureAndAllowsRetry() = runTest(main.dispatcher) {
        val line = CandidateLine(cityId = "033", lineId = "320", lineName = "320路", fromStopOrder = 2, toStopOrder = 6)
        val group = TransitGroup(
            id = "retry", name = "测试",
            legs = listOf(TransitLeg(0, "甲站", toStopName = "乙站", candidateLines = listOf(line)))
        )
        groupRepository.addGroup(group)
        val vm = createViewModel()
        trackingController.startResult = false
        vm.startGroupTracking(group).join()
        assertEquals("没能开始追踪，请再试一次", vm.trackingMessage.value)
        assertNull(vm.activeSessionForGroup(group))
        vm.clearTrackingMessage()
        trackingController.startResult = true
        vm.startGroupTracking(group).join()
        assertNotNull(vm.activeSessionForGroup(group))
        assertNull(vm.trackingMessage.value)
        assertEquals(2, trackingController.started.size)
    }

    @Test
    fun startGroupTracking_usesCandidateLineSelectedOnCard() = runTest(main.dispatcher) {
        // 不是合成线（lineId 不以 line_ 开头、站序正常），开始追踪时不用对齐
        val near = CandidateLine(cityId = "033", lineId = "b320", lineName = "320路", fromStopOrder = 5, toStopOrder = 9)
        val far = CandidateLine(cityId = "033", lineId = "m194", lineName = "M194路", fromStopOrder = 5, toStopOrder = 10)
        val group = TransitGroup(
            id = "tg_pick",
            name = "深大北门 ➔ 高新园",
            legs = listOf(
                TransitLeg(legIndex = 0, fromStopName = "深大北门", toStopName = "高新园", candidateLines = listOf(near, far))
            )
        )
        stubTwoLines(nearLineId = "b320", farLineId = "m194")

        val viewModel = createViewModel()
        groupRepository.addGroup(group)
        testScheduler.runCurrent()
        viewModel.refreshRealtimeEta().join()
        testScheduler.advanceUntilIdle()

        // 默认全部候选线一起等；用户取消勾选 320 路后只追 M194 路
        assertEquals(setOf("b320", "m194"), viewModel.selectedLineIdsByLeg.value["tg_pick_0"])
        viewModel.toggleCandidateLine("tg_pick", 0, "b320")
        testScheduler.runCurrent()

        viewModel.startGroupTracking(group).join()
        testScheduler.runCurrent()

        val target = assertIs<TrackingTarget.Route>(trackingController.started.single())
        assertEquals("tg_pick", target.group.id)
        assertEquals(0, target.startLeg)
        assertEquals(mapOf(0 to listOf("m194")), target.selectedLinesByLeg)
        assertNull(viewModel.trackingMessage.value)
        assertEquals("tg_pick", viewModel.activeGroupSession.value?.groupId)
    }

    @Test
    fun startGroupTracking_temporaryScheme_isNotSaved_andShowsAsTemporaryUntilFavorited() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        // 规划页与路线详情页共用同一个仓库
        val planViewModel = createPlanViewModel()
        testScheduler.runCurrent()

        val plannedGroup = TransitGroup(
            id = "planned_temp",
            name = "科技园 → 车公庙",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "科技园",
                    toStopName = "深大北门",
                    candidateLines = listOf(
                        CandidateLine(cityId = "033", lineId = "b612", lineName = "B612", fromStopOrder = 5, toStopOrder = 9)
                    )
                )
            )
        )

        viewModel.startGroupTracking(plannedGroup)
        testScheduler.runCurrent()

        // 只做临时追踪：仓库里没有这条路线，temporaryTrackingGroup 暴露该临时路线
        assertTrue(viewModel.groups.value.none { it.id == "planned_temp" })
        assertEquals("planned_temp", viewModel.activeGroupSession.value?.groupId)
        assertEquals("planned_temp", viewModel.temporaryTrackingGroup.value?.id)

        // 点"收藏"后存进仓库，不再算临时
        planViewModel.addPlannedSchemeAsFavorite(group = plannedGroup)
        testScheduler.advanceUntilIdle()
        assertTrue(viewModel.groups.value.any { it.id == "planned_temp" })
        assertNull(viewModel.temporaryTrackingGroup.value)
    }

    @Test
    fun updateLegAlightStop_updatesSelectedLegOnlyAndKeepsSubsequentLegsIntact() = runTest(main.dispatcher) {
        // #63：修改第 1 程的中途下车站，只更新第 1 程下车站和站序，不影响第 2 程换乘安排
        val leg1Stops = listOf(
            BusStop(stopId = "s1", name = "起点站", order = 1),
            BusStop(stopId = "s2", name = "深大北门", order = 2, wgsLat = 22.540, wgsLng = 113.934),
            BusStop(stopId = "s3", name = "科技园", order = 3, wgsLat = 22.541, wgsLng = 113.945),
            BusStop(stopId = "s4", name = "高新园", order = 4, wgsLat = 22.542, wgsLng = 113.955),
            BusStop(stopId = "s5", name = "大冲", order = 5, wgsLat = 22.543, wgsLng = 113.960)
        )
        realtime.lineDetailsMap["b320"] = BusLineDetail(
            line = BusLineDirection(lineId = "b320", name = "320路", startStop = "起点站", endStop = "大冲"),
            stops = leg1Stops,
            buses = emptyList()
        )
        val group = TransitGroup(
            id = "tg_alight_edit",
            name = "家 → 公司",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "深大北门",
                    toStopName = "高新园",
                    candidateLines = listOf(
                        CandidateLine(
                            cityId = "033",
                            lineId = "b320",
                            lineName = "320路",
                            fromStopOrder = 2,
                            toStopOrder = 4,
                            startStopName = "深大北门",
                            endStopName = "高新园"
                        )
                    )
                ),
                TransitLeg(
                    legIndex = 1,
                    fromStopName = "高新园",
                    toStopName = "腾讯大厦",
                    candidateLines = listOf(
                        CandidateLine(
                            cityId = "033",
                            lineId = "b19",
                            lineName = "19路",
                            fromStopOrder = 1,
                            toStopOrder = 5,
                            startStopName = "高新园",
                            endStopName = "腾讯大厦"
                        )
                    )
                )
            )
        )
        groupRepository.addGroup(group)
        val viewModel = createViewModel()
        testScheduler.runCurrent()

        viewModel.openAlightStopPicker(group, legIndex = 0)
        testScheduler.advanceUntilIdle()

        val picker = viewModel.alightStopPicker.value
        assertNotNull(picker)
        assertFalse(picker.isLoading)
        // 只展示上车站（order=2）之后的站点
        assertEquals(listOf(3, 4, 5), picker.stops.map { it.order })
        assertEquals(4, picker.currentStopOrder)

        // 改到提前一站「科技园」(order=3) 下车
        viewModel.updateLegAlightStop(group.id, legIndex = 0, stop = leg1Stops[2])
        testScheduler.advanceUntilIdle()

        assertNull(viewModel.alightStopPicker.value)
        val updated = groupRepository.getGroupById(group.id)
        assertNotNull(updated)
        assertEquals("科技园", updated.legs[0].toStopName)
        assertEquals("s3", updated.legs[0].toStopId)
        assertTrue(updated.legs[0].toStopLat != 0.0 && updated.legs[0].toStopLng != 0.0)
        assertEquals(3, updated.legs[0].candidateLines[0].toStopOrder)
        assertEquals("科技园", updated.legs[0].candidateLines[0].endStopName)
        // 第 2 程不受影响
        assertEquals("高新园", updated.legs[1].fromStopName)
        assertEquals("腾讯大厦", updated.legs[1].toStopName)
        assertEquals(5, updated.legs[1].candidateLines[0].toStopOrder)
    }

    @Test
    fun watchRoute_startTrackingAndSaveReminder_workDirectly() = runTest(main.dispatcher) {
        val watchRoute = WatchTogetherRoute.toRoute(
            TrackingTarget.WatchTogether(
                cityId = "033",
                cityName = "杭州",
                stopId = "st_x",
                stopName = "站点x",
                lines = listOf(
                    WatchLine("L8", "8路", stopOrder = 4, endStopName = "终点A"),
                    WatchLine("L15", "15路", stopOrder = 6, endStopName = "终点B"),
                    WatchLine("L22", "22路", stopOrder = 3, endStopName = "终点C")
                )
            )
        ).copy(name = "收藏y")
        groupRepository.addGroup(watchRoute)

        val viewModel = createViewModel()
        testScheduler.runCurrent()

        // 1. 直接开始一起等追踪，不会被 isSyntheticLine 拦下
        viewModel.startGroupTracking(watchRoute).join()
        testScheduler.runCurrent()
        val started = assertIs<TrackingTarget.WatchTogether>(trackingController.started.single())
        assertEquals(watchRoute.id, started.routeGroupId)
        assertEquals(listOf("L8", "L15", "L22"), started.lines.map { it.lineId })
        assertNotNull(viewModel.activeSessionForGroup(watchRoute))

        // 2. 保存一起等定时提醒
        viewModel.saveReminder(
            group = watchRoute,
            hour = 18,
            minute = 10,
            daysOfWeek = setOf(1, 2, 3, 4, 5),
            autoStartTracking = true
        )
        testScheduler.advanceUntilIdle()

        val saved = reminderRepository.reminders.value.single()
        assertEquals(watchRoute.id, saved.routeGroupId)
        assertTrue(saved.isRouteReminder)
        assertEquals("收藏y", saved.lineName)
        assertEquals("站点x", saved.targetStopName)
        assertEquals("8路、15路、22路", saved.endStopName)
        assertEquals(18, saved.hour)
        assertEquals(10, saved.minute)
        assertTrue(saved.autoStartLiveTracking)
    }

    @Test
    fun openAddLinePicker_detectsDirectLinesBetweenFromAndTo_andExcludesExistingAndWrongDirection() =
        runTest(main.dispatcher) {
            val group = TransitGroup(
                id = "tg_detect",
                name = "深大北门 → 高新园",
                legs = listOf(
                    TransitLeg(
                        legIndex = 0,
                        fromStopName = "深大北门",
                        fromStopId = "st_sd",
                        toStopName = "高新园",
                        toStopId = "st_gxy",
                        candidateLines = listOf(
                            CandidateLine(
                                cityId = "033",
                                cityName = "杭州",
                                lineId = "L325",
                                lineName = "325路",
                                fromStopOrder = 2,
                                toStopOrder = 6
                            )
                        )
                    )
                )
            )
            groupRepository.addGroup(group)

            realtime.stopDetailResult = Result.success(
                listOf(
                    NearbyStop(
                        stopId = "st_sd",
                        name = "深大北门",
                        lines = listOf(
                            NearbyStopLineStatus(
                                line = BusLineDirection(lineId = "L325", name = "325路", startStop = "起点", endStop = "科技园"),
                                targetOrder = 2,
                                targetStopId = "st_sd",
                                targetStopName = "深大北门"
                            ),
                            NearbyStopLineStatus(
                                line = BusLineDirection(lineId = "L19", name = "19路", startStop = "桃园", endStop = "世界之窗"),
                                targetOrder = 1,
                                targetStopId = "st_sd",
                                targetStopName = "深大北门"
                            ),
                            NearbyStopLineStatus(
                                line = BusLineDirection(lineId = "LM194", name = "M194路", startStop = "固戍", endStop = "布吉"),
                                targetOrder = 2,
                                targetStopId = "st_sd",
                                targetStopName = "深大北门"
                            ),
                            NearbyStopLineStatus(
                                line = BusLineDirection(lineId = "L99", name = "99路", startStop = "世界之窗", endStop = "南头"),
                                targetOrder = 5,
                                targetStopId = "st_sd",
                                targetStopName = "深大北门"
                            ),
                            NearbyStopLineStatus(
                                line = BusLineDirection(lineId = "L88", name = "88路", startStop = "南山", endStop = "西丽"),
                                targetOrder = 3,
                                targetStopId = "st_sd",
                                targetStopName = "深大北门"
                            )
                        )
                    )
                )
            )
            // M194: 深大北门(2) -> 高新园(5)，坐 3 站
            realtime.lineDetailsMap["LM194"] = BusLineDetail(
                line = BusLineDirection(lineId = "LM194", name = "M194路", startStop = "固戍", endStop = "布吉"),
                stops = listOf(
                    BusStop("s1", "科技中", 1),
                    BusStop("s2", "深大北门", 2),
                    BusStop("s3", "科技园", 3),
                    BusStop("s4", "大冲", 4),
                    BusStop("s5", "高新园", 5)
                ),
                buses = emptyList()
            )
            // 19路: 深大北门(1) -> 高新园(6)，坐 5 站
            realtime.lineDetailsMap["L19"] = BusLineDetail(
                line = BusLineDirection(lineId = "L19", name = "19路", startStop = "桃园", endStop = "世界之窗"),
                stops = listOf(
                    BusStop("s1", "深大北门", 1),
                    BusStop("s2", "深大地铁站", 2),
                    BusStop("s3", "科技园", 3),
                    BusStop("s4", "科苑北", 4),
                    BusStop("s5", "大冲", 5),
                    BusStop("s6", "高新园", 6)
                ),
                buses = emptyList()
            )
            // 99路: 反向，高新园(2) 在 深大北门(5) 之前 -> 不应命中
            realtime.lineDetailsMap["L99"] = BusLineDetail(
                line = BusLineDirection(lineId = "L99", name = "99路", startStop = "世界之窗", endStop = "南头"),
                stops = listOf(
                    BusStop("s2", "高新园", 2),
                    BusStop("s5", "深大北门", 5)
                ),
                buses = emptyList()
            )
            // 88路: 不经停高新园 -> 不应命中
            realtime.lineDetailsMap["L88"] = BusLineDetail(
                line = BusLineDirection(lineId = "L88", name = "88路", startStop = "南山", endStop = "西丽"),
                stops = listOf(
                    BusStop("s3", "深大北门", 3),
                    BusStop("s4", "茶光", 4)
                ),
                buses = emptyList()
            )

            val viewModel = createViewModel()
            testScheduler.runCurrent()

            viewModel.openAddLinePicker(group, legIndex = 0)
            testScheduler.advanceUntilIdle()

            val picker = viewModel.addLinePicker.value
            assertNotNull(picker)
            assertFalse(picker.isLoading)
            // 按乘坐站数升序：M194(3站) 在 19路(5站) 前面
            assertEquals(listOf("LM194", "L19"), picker.suggestions.map { it.candidate.lineId })
            assertEquals(listOf(3, 5), picker.suggestions.map { it.rideStops })
            assertEquals(2, picker.suggestions[0].candidate.fromStopOrder)
            assertEquals(5, picker.suggestions[0].candidate.toStopOrder)

            // 勾选 M194 并添加到本程
            viewModel.toggleSuggestedLine("LM194")
            assertEquals(setOf("LM194"), viewModel.addLinePicker.value?.selectedLineIds)

            viewModel.addCandidateLinesToLeg(group.id, 0, listOf(picker.suggestions[0].candidate))
            viewModel.dismissAddLinePicker()
            testScheduler.advanceUntilIdle()

            assertNull(viewModel.addLinePicker.value)
            val updated = groupRepository.getGroupById(group.id)
            assertNotNull(updated)
            assertEquals(listOf("L325", "LM194"), updated.legs[0].candidateLines.map { it.lineId })
        }

    @Test
    fun openAddLinePicker_watchTogetherLeg_listsOtherLinesAtSameStop() = runTest(main.dispatcher) {
        val watchGroup = TransitGroup(
            id = "tg_watch",
            name = "深大北门 一起等",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "深大北门",
                    fromStopId = "st_sd",
                    toStopName = "",
                    candidateLines = listOf(
                        CandidateLine(
                            cityId = "033",
                            cityName = "杭州",
                            lineId = "L8",
                            lineName = "8路",
                            fromStopOrder = 4,
                            toStopOrder = 0
                        )
                    )
                )
            )
        )
        groupRepository.addGroup(watchGroup)

        realtime.stopDetailResult = Result.success(
            listOf(
                NearbyStop(
                    stopId = "st_sd",
                    name = "深大北门",
                    lines = listOf(
                        NearbyStopLineStatus(
                            line = BusLineDirection(lineId = "L8", name = "8路", startStop = "起点A", endStop = "终点A"),
                            targetOrder = 4,
                            targetStopId = "st_sd",
                            targetStopName = "深大北门"
                        ),
                        NearbyStopLineStatus(
                            line = BusLineDirection(lineId = "L15", name = "15路", startStop = "起点B", endStop = "终点B"),
                            targetOrder = 6,
                            targetStopId = "st_sd",
                            targetStopName = "深大北门"
                        )
                    )
                )
            )
        )

        val viewModel = createViewModel()
        testScheduler.runCurrent()

        viewModel.openAddLinePicker(watchGroup, legIndex = 0)
        testScheduler.advanceUntilIdle()

        val picker = viewModel.addLinePicker.value
        assertNotNull(picker)
        assertFalse(picker.isLoading)
        assertEquals(listOf("L15"), picker.suggestions.map { it.candidate.lineId })
        assertEquals(0, picker.suggestions[0].candidate.toStopOrder)
    }

    @Test
    fun repositoryWrites_whenThrowing_doNotCrashAndEmitTrackingMessage() = runTest(main.dispatcher) {
        val group = TransitGroup(
            id = "tg_fail",
            name = "上班路线",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "甲站",
                    toStopName = "乙站",
                    candidateLines = listOf(
                        CandidateLine(
                            cityId = "033",
                            cityName = "杭州",
                            lineId = "L1",
                            lineName = "1路",
                            fromStopOrder = 1,
                            toStopOrder = 4
                        )
                    )
                )
            )
        )
        groupRepository.addGroup(group)
        testScheduler.runCurrent()

        val failingRepo = object : com.trackr.data.repository.IRouteGroupRepository by groupRepository {
            override suspend fun updateGroup(group: TransitGroup) = error("write failed")
            override suspend fun addCandidateLineToLeg(groupId: String, legIndex: Int, candidateLine: CandidateLine) = error("write failed")
            override suspend fun saveOrConvertTemporaryGroup(
                groupId: String,
                newName: String?,
                newCategory: com.trackr.core.model.GroupCategory?,
                customGroupId: String?
            ) = error("write failed")
            override suspend fun deleteGroup(groupId: String) = error("write failed")
            override suspend fun addGroup(group: TransitGroup) = error("write failed")
        }

        val viewModel = RouteDetailViewModel(
            groupRepository = failingRepo,
            settings = settings,
            realtime = realtime,
            alignment = alignment,
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            reminderRepository = reminderRepository,
            ioDispatcher = main.dispatcher,
            enableAutoRefresh = false
        )
        val extraCandidate = CandidateLine(cityId = "033", lineId = "L2", lineName = "2路", fromStopOrder = 1, toStopOrder = 3)

        viewModel.renameGroup(group.id, "新名字")
        testScheduler.advanceUntilIdle()
        assertEquals("保存失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.moveGroupToFavoriteGroup(group.id, "commute")
        testScheduler.advanceUntilIdle()
        assertEquals("分组修改失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.updateLegAlightStop(group.id, 0, BusStop(stopId = "s5", name = "丙站", order = 5))
        testScheduler.advanceUntilIdle()
        assertEquals("下车站保存失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.addCandidateLineToLeg(group.id, 0, extraCandidate)
        testScheduler.advanceUntilIdle()
        assertEquals("添加候选线路失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.addCandidateLinesToLeg(group.id, 0, listOf(extraCandidate))
        testScheduler.advanceUntilIdle()
        assertEquals("添加候选线路失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.saveTemporaryGroup(group.id, "临时", null)
        testScheduler.advanceUntilIdle()
        assertEquals("保存收藏失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.deleteGroup(group.id)
        testScheduler.advanceUntilIdle()
        assertEquals("删除失败，请重试", viewModel.trackingMessage.value)
        viewModel.clearTrackingMessage()

        viewModel.createReverseGroup(group)
        testScheduler.advanceUntilIdle()
        assertEquals("生成返程失败，请重试", viewModel.trackingMessage.value)
    }

    @Test
    fun deleteGroup_onSuccess_removesGroupAndEmitsDeletedEvent() = runTest(main.dispatcher) {
        val group = TransitGroup(
            id = "tg_delete_ok",
            name = "家 → 公司",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "甲站",
                    toStopName = "乙站",
                    candidateLines = listOf(
                        CandidateLine(cityId = "033", lineId = "L1", lineName = "1路", fromStopOrder = 1, toStopOrder = 4)
                    )
                )
            )
        )
        groupRepository.addGroup(group)
        testScheduler.runCurrent()

        val viewModel = createViewModel()
        val deletedIds = mutableListOf<String>()
        backgroundScope.launch {
            viewModel.deletedGroupEvents.collect { deletedIds += it }
        }
        testScheduler.runCurrent()

        viewModel.deleteGroup(group.id)
        testScheduler.advanceUntilIdle()

        assertNull(groupRepository.getGroupById(group.id))
        assertEquals(listOf(group.id), deletedIds)
        assertNull(viewModel.trackingMessage.value)
        assertTrue(viewModel.deletingGroupIds.value.isEmpty())
    }

    @Test
    fun deleteGroup_onFailure_doesNotEmitDeletedEventAndSetsErrorMessage() = runTest(main.dispatcher) {
        val group = TransitGroup(
            id = "tg_delete_fail",
            name = "家 → 公司",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "甲站",
                    toStopName = "乙站",
                    candidateLines = listOf(
                        CandidateLine(cityId = "033", lineId = "L1", lineName = "1路", fromStopOrder = 1, toStopOrder = 4)
                    )
                )
            )
        )
        groupRepository.addGroup(group)
        testScheduler.runCurrent()

        val failingRepo = object : com.trackr.data.repository.IRouteGroupRepository by groupRepository {
            override suspend fun deleteGroup(groupId: String) = error("delete failed")
        }
        val viewModel = RouteDetailViewModel(
            groupRepository = failingRepo,
            settings = settings,
            realtime = realtime,
            alignment = alignment,
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            reminderRepository = reminderRepository,
            ioDispatcher = main.dispatcher,
            enableAutoRefresh = false
        )
        val deletedIds = mutableListOf<String>()
        backgroundScope.launch {
            viewModel.deletedGroupEvents.collect { deletedIds += it }
        }
        testScheduler.runCurrent()

        viewModel.deleteGroup(group.id)
        testScheduler.advanceUntilIdle()

        assertTrue(deletedIds.isEmpty())
        assertEquals("删除失败，请重试", viewModel.trackingMessage.value)
        assertNotNull(groupRepository.getGroupById(group.id))
        assertTrue(viewModel.deletingGroupIds.value.isEmpty())
    }

    @Test
    fun deleteGroup_whileInFlight_ignoresDuplicateCallsAndAllowsRetryAfterFailure() = runTest(main.dispatcher) {
        val group = TransitGroup(
            id = "tg_delete_inflight",
            name = "家 → 公司",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "甲站",
                    toStopName = "乙站",
                    candidateLines = listOf(
                        CandidateLine(cityId = "033", lineId = "L1", lineName = "1路", fromStopOrder = 1, toStopOrder = 4)
                    )
                )
            )
        )
        groupRepository.addGroup(group)
        testScheduler.runCurrent()

        var gate = CompletableDeferred<Unit>()
        var shouldFail = true
        var deleteCalls = 0
        val controlledRepo = object : com.trackr.data.repository.IRouteGroupRepository by groupRepository {
            override suspend fun deleteGroup(groupId: String) {
                deleteCalls++
                gate.await()
                if (shouldFail) error("disk error")
                groupRepository.deleteGroup(groupId)
            }
        }
        val viewModel = RouteDetailViewModel(
            groupRepository = controlledRepo,
            settings = settings,
            realtime = realtime,
            alignment = alignment,
            trackingRepository = trackingRepository,
            trackingController = trackingController,
            reminderRepository = reminderRepository,
            ioDispatcher = main.dispatcher,
            enableAutoRefresh = false
        )
        val deletedIds = mutableListOf<String>()
        backgroundScope.launch {
            viewModel.deletedGroupEvents.collect { deletedIds += it }
        }
        testScheduler.runCurrent()

        // 连续触发多次删除：进行中只应发起一次仓库调用
        viewModel.deleteGroup(group.id)
        viewModel.deleteGroup(group.id)
        testScheduler.runCurrent()
        viewModel.deleteGroup(group.id)
        testScheduler.runCurrent()

        assertEquals(1, deleteCalls)
        assertTrue(group.id in viewModel.deletingGroupIds.value)
        assertTrue(deletedIds.isEmpty())

        // 第一次删除失败：不发完成事件、提示错误、释放进行中锁以允许重试
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertTrue(deletedIds.isEmpty())
        assertEquals("删除失败，请重试", viewModel.trackingMessage.value)
        assertTrue(viewModel.deletingGroupIds.value.isEmpty())
        assertNotNull(groupRepository.getGroupById(group.id))

        // 重试成功：删除完成、发出事件并清掉旧错误提示
        shouldFail = false
        gate = CompletableDeferred()
        viewModel.deleteGroup(group.id)
        testScheduler.runCurrent()
        assertEquals(2, deleteCalls)
        assertTrue(group.id in viewModel.deletingGroupIds.value)

        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(group.id), deletedIds)
        assertNull(viewModel.trackingMessage.value)
        assertNull(groupRepository.getGroupById(group.id))
        assertTrue(viewModel.deletingGroupIds.value.isEmpty())
    }
}

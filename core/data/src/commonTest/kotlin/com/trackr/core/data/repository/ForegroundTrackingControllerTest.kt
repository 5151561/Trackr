package com.trackr.core.data.repository

import com.trackr.core.domain.platform.BoardingTraceLog
import com.trackr.core.domain.tracking.TrackingEngine
import com.trackr.core.model.*
import com.trackr.core.testing.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundTrackingControllerTest {
    private val target = TrackingTarget.SingleLine(cityId = "sh", lineId = "L1", lineName = "1路",
        targetStopId = "s5", targetStopName = "站5", targetOrder = 5)

    private class Fixture(val test: TestScope) {
        val clock = FakeClock()
        val store = InMemoryTrackingSessionStore()
        val repo = DefaultTrackingRepository(store, test.backgroundScope, clock, clock)
        val realtime = FakeRealtimeRepository()
        val settings = FakeSettingsRepository()
        val location = FakeLocationSource(precisePermission = true)
        val effects = mutableListOf<String>()
        val controller = ForegroundTrackingController(repo, realtime, settings, location,
            test.backgroundScope, clock, clock, onEffect = { _, id -> effects += id },
            requestDispatcher = StandardTestDispatcher(test.testScheduler))
    }

    @Test fun backgroundCancelsPollingAndResumesWithNewGeneration() = runTest {
        val f = Fixture(this)
        assertFalse(f.controller.start(target))
        f.controller.setActive(true)
        runCurrent()
        assertTrue(f.controller.start(target))
        runCurrent()
        val before = f.repo.sessions.value.single()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        f.controller.setActive(false)
        runCurrent()
        assertTrue(f.repo.sessions.value.single().interrupted)
        advanceTimeBy(120_000)
        runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        f.controller.setActive(true)
        runCurrent()
        assertEquals(2, f.realtime.lineDetailCalls.size)
        assertTrue(f.repo.sessions.value.single().generation > before.generation)
        assertFalse(f.repo.sessions.value.single().interrupted)
    }

    @Test fun nonCooperativeLateResponseCannotUpdatePausedOrReplacedSession() = runTest {
        val f = Fixture(this)
        val pending = CompletableDeferred<Unit>()
        f.realtime.lineDetailHook = { withContext(NonCancellable) { pending.await() } }
        f.controller.setActive(true)
        runCurrent()
        f.controller.start(target)
        runCurrent()
        f.controller.setActive(false)
        val paused = f.repo.sessions.value.single()
        pending.complete(Unit)
        runCurrent()
        assertEquals(paused, f.repo.sessions.value.single())
        assertTrue(f.effects.isEmpty())
        f.controller.setActive(true)
        runCurrent()
        assertFalse(f.repo.sessions.value.single().interrupted)
    }

    @Test fun backgroundExpiredSessionIsRemovedBeforeAnyRefresh() = runTest {
        val f = Fixture(this)
        f.controller.setActive(true); runCurrent()
        f.controller.start(target); runCurrent()
        f.controller.setActive(false)
        f.clock.advanceBy(12.hours)
        f.controller.setActive(true); runCurrent()
        assertTrue(f.repo.sessions.value.isEmpty())
        assertEquals(1, f.realtime.lineDetailCalls.size)
    }

    @Test fun repeatedForegroundAndStartDoNotDuplicateWorkers() = runTest {
        val f = Fixture(this)
        f.controller.setActive(true); runCurrent()
        f.controller.start(target); runCurrent()
        repeat(3) { f.controller.setActive(true) }
        runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        f.controller.start(target); runCurrent()
        assertEquals(1, f.repo.sessions.value.size)
        assertEquals(2, f.realtime.lineDetailCalls.size)
        f.controller.start(target.copy(lineId = "L2")); runCurrent()
        assertEquals(2, f.repo.sessions.value.size)
        f.controller.stopTracking(f.repo.sessions.value.first().sessionId); runCurrent()
        assertEquals("L2", f.repo.sessions.value.single().leg.lineId)
    }

    @Test fun failureBacksOffAndThenRecovers() = runTest {
        val f = Fixture(this)
        f.realtime.lineDetailResult = Result.failure(IllegalStateException("offline"))
        f.controller.setActive(true); runCurrent()
        f.controller.start(target); runCurrent()
        // 失败一次：不取定位时 10 秒 ×2 退避到 20 秒
        advanceTimeBy(19_999); runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        f.realtime.lineDetailResult = null
        advanceTimeBy(1); runCurrent()
        assertEquals(2, f.realtime.lineDetailCalls.size)
        assertFalse(f.repo.sessions.value.single().refreshFailed)
        val fresh = f.repo.sessions.value.single().lastRealtimeAtMillis
        f.realtime.lineDetailResult = Result.failure(IllegalStateException("offline again"))
        f.clock.advanceBy(1.hours)
        // 成功后恢复 10 秒一轮
        advanceTimeBy(10_000); runCurrent()
        assertEquals(3, f.realtime.lineDetailCalls.size)
        assertTrue(f.repo.sessions.value.single().refreshFailed)
        assertEquals(fresh, f.repo.sessions.value.single().lastRealtimeAtMillis)
    }

    @Test fun closeBeforeDiskLoadDoesNotStartWorkers() = runTest {
        val f = Fixture(this)
        f.controller.setActive(true)
        f.controller.close()
        runCurrent()
        assertFalse(f.controller.start(target))
        assertTrue(f.realtime.lineDetailCalls.isEmpty())
    }

    @Test fun pauseDropsCachedLocationAndRejectsOldGeneration() = runTest {
        val f = Fixture(this)
        runCurrent()
        val session = assertNotNull(f.repo.start(target))
        f.repo.updateUserFix(UserFix(31.0, 121.0, 10f, f.clock.elapsed))
        f.repo.pauseAll()
        assertNull(f.repo.latestUserFix)
        assertFalse(f.repo.update(session.sessionId, session.generation) { error("must not apply") })
        f.repo.resumeAll()
        assertFalse(f.repo.update(session.sessionId, session.generation) { error("must not apply") })
    }

    @Test fun pollFollowsLocationFixes_withFallbackTimer() = runTest {
        // issue #49：取定位时定位一来就拉一次车的数据，人和车的位置是同一时刻的
        val f = Fixture(this)
        val stopLat = 31.2300
        val stopLng = 121.4700
        f.realtime.lineDetailsMap["L1"] = BusLineDetail(
            line = BusLineDirection(lineId = "L1", name = "1路", startStop = "始", endStop = "终"),
            stops = listOf(BusStop(stopId = "s5", name = "站5", order = 5, wgsLat = stopLat, wgsLng = stopLng)),
            // 车还有 1 站：等车临近档位，10 秒
            buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = 4, wgsLat = stopLat - 0.005, wgsLng = stopLng))
        )
        f.controller.setActive(true); runCurrent()
        assertTrue(f.controller.start(target)); runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)

        // 2 秒后来定位：离上一轮不到半个间隔，不跟
        f.clock.advanceBy(2.seconds); advanceTimeBy(2_000)
        f.controller.updateUserFix(UserFix(stopLat, stopLng, 10f, f.clock.elapsed)); runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)

        // 第 6 秒又来定位：马上拉一次，不等满 10 秒
        f.clock.advanceBy(4.seconds); advanceTimeBy(4_000)
        f.controller.updateUserFix(UserFix(stopLat, stopLng, 10f, f.clock.elapsed)); runCurrent()
        assertEquals(2, f.realtime.lineDetailCalls.size)

        // 之后定位断了：1.5 个间隔（15 秒）兜底照样轮询
        advanceTimeBy(14_999); runCurrent()
        assertEquals(2, f.realtime.lineDetailCalls.size)
        advanceTimeBy(1); runCurrent()
        assertEquals(3, f.realtime.lineDetailCalls.size)
    }

    @Test fun locationOff_fixesDoNotTriggerPolls() = runTest {
        // 单线路关了「上车后自动结束追踪」：不取定位，定位来了也不多打请求
        val f = Fixture(this)
        f.settings.setAutoStopAfterBoarding(false)
        f.controller.setActive(true); runCurrent()
        assertTrue(f.controller.start(target)); runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        f.clock.advanceBy(6.seconds); advanceTimeBy(6_000)
        f.controller.updateUserFix(UserFix(31.23, 121.47, 10f, f.clock.elapsed)); runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        advanceTimeBy(4_000); runCurrent()
        assertEquals(2, f.realtime.lineDetailCalls.size)
    }

    @Test fun boardingFinishesOnceEvenWhenSessionRemovalCancelsLoggingWorker() = runTest {
        val f = Fixture(this)
        f.repo.awaitLoaded()
        val first = assertNotNull(f.repo.start(target))
        f.repo.start(target.copy(lineId = "L2"))
        f.repo.start(target.copy(lineId = "L3", targetStopId = "s9", targetStopName = "站9"))
        val stop = BusStop(stopId = "s5", name = "站5", order = 5, wgsLat = 31.23, wgsLng = 121.47)
        val effects = mutableListOf<TrackingEngine.Effect>()
        val traces = mutableListOf<String>()
        val poller = TrackingPoller(
            f.repo, f.realtime, f.settings, f.clock, f.clock,
            locationEnabled = { true }, serviceFix = { f.repo.latestUserFix },
            onEffect = { effect, _ -> effects += effect },
            requestDispatcher = StandardTestDispatcher(testScheduler, "diagnostics"),
            boardingTrace = object : BoardingTraceLog {
                override fun record(line: String) { traces += line }
                override suspend fun share() = false
            }
        )
        fun move(meters: Int) {
            val lat = stop.wgsLat + meters / 111_000.0
            f.realtime.lineDetailsMap["L1"] = BusLineDetail(
                line = BusLineDirection(lineId = "L1", name = "1路", startStop = "始", endStop = "终"),
                stops = listOf(stop),
                buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = if (meters == 0) 5 else 6,
                    isArrived = meters == 0, wgsLat = lat, wgsLng = stop.wgsLng))
            )
            f.repo.updateUserFix(UserFix(lat, stop.wgsLng, 10f, f.clock.elapsed))
        }
        move(0)
        val worker = backgroundScope.launch { poller.run(first.sessionId, first.generation) }
        backgroundScope.launch {
            f.repo.sessions.collect { sessions ->
                if (sessions.none { it.sessionId == first.sessionId }) worker.cancel()
            }
        }
        runCurrent()
        for (meters in listOf(150, 300)) {
            f.clock.advanceBy(10.seconds)
            move(meters)
            advanceTimeBy(10_000)
            runCurrent()
        }
        assertEquals(listOf("L3"), f.repo.sessions.value.map { it.leg.lineId })
        assertEquals(1, effects.filterIsInstance<TrackingEngine.Effect.Finished.Boarded>().size)
        assertEquals(1, traces.count { it.contains("BOARDED") })
    }

    @Test fun autoStopAfterBoarding_stopsSameStopWaitingLineAndKeepsDifferentStop() = runTest {
        val f = Fixture(this)
        val stopLat = 31.2300
        val stopLng = 121.4700
        fun north(m: Int) = stopLat + m / 111_000.0
        val waitStop = BusStop(stopId = "s5", name = "站5", order = 5, wgsLat = stopLat, wgsLng = stopLng)
        val otherStop = BusStop(stopId = "s9", name = "站9", order = 9, wgsLat = stopLat + 0.05, wgsLng = stopLng)

        f.realtime.lineDetailsMap["L1"] = BusLineDetail(
            line = BusLineDirection(lineId = "L1", name = "1路", startStop = "始", endStop = "终"),
            stops = listOf(waitStop),
            buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = 5, isArrived = true, wgsLat = stopLat, wgsLng = stopLng))
        )
        f.realtime.lineDetailsMap["L2"] = BusLineDetail(
            line = BusLineDirection(lineId = "L2", name = "2路", startStop = "始", endStop = "终"),
            stops = listOf(waitStop),
            buses = listOf(LiveBus(busId = "b2", plateOrFleetNo = "b2", order = 2, wgsLat = north(-800), wgsLng = stopLng))
        )
        f.realtime.lineDetailsMap["L3"] = BusLineDetail(
            line = BusLineDirection(lineId = "L3", name = "3路", startStop = "始", endStop = "终"),
            stops = listOf(otherStop),
            buses = listOf(LiveBus(busId = "b3", plateOrFleetNo = "b3", order = 7, wgsLat = otherStop.wgsLat, wgsLng = stopLng))
        )

        f.controller.setActive(true)
        runCurrent()
        f.controller.updateUserFix(UserFix(stopLat, stopLng, 10f, f.clock.elapsed))
        assertTrue(f.controller.start(target))
        assertTrue(f.controller.start(target.copy(lineId = "L2", lineName = "2路")))
        assertTrue(f.controller.start(target.copy(lineId = "L3", lineName = "3路", targetStopId = "s9", targetStopName = "站9", targetOrder = 9)))
        runCurrent()
        assertEquals(3, f.repo.sessions.value.size)

        // 用户坐上 L1 的 b1 离开站5（两次新定位）
        f.clock.advanceBy(10.seconds)
        f.controller.updateUserFix(UserFix(north(150), stopLng, 10f, f.clock.elapsed))
        f.realtime.lineDetailsMap["L1"] = f.realtime.lineDetailsMap.getValue("L1").copy(
            buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = 6, wgsLat = north(150), wgsLng = stopLng))
        )
        advanceTimeBy(10_000)
        runCurrent()

        f.clock.advanceBy(10.seconds)
        f.controller.updateUserFix(UserFix(north(300), stopLng, 10f, f.clock.elapsed))
        f.realtime.lineDetailsMap["L1"] = f.realtime.lineDetailsMap.getValue("L1").copy(
            buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = 6, wgsLat = north(300), wgsLng = stopLng))
        )
        advanceTimeBy(10_000)
        runCurrent()

        // L1 和同站候车的 L2 都自动结束，不同站的 L3 保留
        assertEquals(listOf("L3"), f.repo.sessions.value.map { it.leg.lineId })
    }

    @Test fun autoStopAfterBoarding_tellsSameNameStopsApartByCoordinates() = runTest {
        val f = Fixture(this)
        val stopLat = 31.2300
        val stopLng = 121.4700
        fun north(m: Int) = stopLat + m / 111_000.0
        fun waiting(id: String, stop: BusStop) = BusLineDetail(
            line = BusLineDirection(lineId = id, name = id, startStop = "始", endStop = "终"),
            stops = listOf(stop),
            buses = listOf(LiveBus(busId = "b$id", plateOrFleetNo = "b$id", order = 2, wgsLat = north(-800), wgsLng = stopLng))
        )
        val waitStop = BusStop(stopId = "s5", name = "站5", order = 5, wgsLat = stopLat, wgsLng = stopLng)
        // 同一站、另一个接口给的 id
        f.realtime.lineDetailsMap["SAME"] = waiting("SAME", waitStop.copy(stopId = "other-api", wgsLat = north(10)))
        // 马路对面的同名站
        f.realtime.lineDetailsMap["OPPOSITE"] = waiting("OPPOSITE", waitStop.copy(stopId = "opposite", wgsLat = north(-60)))
        // id 相同（部分数据源的站序）但其实是别的站
        f.realtime.lineDetailsMap["COLLIDE"] = waiting("COLLIDE", waitStop.copy(name = "别的站", wgsLat = north(5_000)))
        f.realtime.lineDetailsMap["L1"] = BusLineDetail(
            line = BusLineDirection(lineId = "L1", name = "1路", startStop = "始", endStop = "终"),
            stops = listOf(waitStop),
            buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = 5, isArrived = true, wgsLat = stopLat, wgsLng = stopLng))
        )

        f.controller.setActive(true)
        runCurrent()
        f.controller.updateUserFix(UserFix(stopLat, stopLng, 10f, f.clock.elapsed))
        assertTrue(f.controller.start(target))
        assertTrue(f.controller.start(target.copy(lineId = "SAME", lineName = "SAME", targetStopId = "other-api")))
        assertTrue(f.controller.start(target.copy(lineId = "OPPOSITE", lineName = "OPPOSITE", targetStopId = "opposite")))
        assertTrue(f.controller.start(target.copy(lineId = "COLLIDE", lineName = "COLLIDE", targetStopName = "别的站")))
        runCurrent()
        assertEquals(4, f.repo.sessions.value.size)

        for (meters in listOf(150, 300)) {
            f.clock.advanceBy(10.seconds)
            f.controller.updateUserFix(UserFix(north(meters), stopLng, 10f, f.clock.elapsed))
            f.realtime.lineDetailsMap["L1"] = f.realtime.lineDetailsMap.getValue("L1").copy(
                buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = 6, wgsLat = north(meters), wgsLng = stopLng))
            )
            advanceTimeBy(10_000)
            runCurrent()
        }

        assertEquals(setOf("OPPOSITE", "COLLIDE"), f.repo.sessions.value.map { it.leg.lineId }.toSet())
    }

    private fun lineWithStops(lineId: String, source: DataSourceType, busOrder: Int) = BusLineDetail(
        line = BusLineDirection(lineId = lineId, name = "1路", startStop = "站1", endStop = "站8", source = source),
        stops = (1..8).map { BusStop(stopId = "$it", name = "站$it", order = it) },
        buses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "b1", order = busOrder, etaSeconds = 600))
    )

    // issue #41：通知和页面数据不一致。等下一轮时页面刚查过同一条线、同一个候车站，就直接用那一份刷新
    @Test fun sharedLineDetailRefreshesSessionWithoutExtraRequest() = runTest {
        val f = Fixture(this)
        f.realtime.lineDetailsMap["L1"] = lineWithStops("L1", DataSourceType.CUSTOM, busOrder = 1)
        f.controller.setActive(true); runCurrent()
        assertTrue(f.controller.start(target)); runCurrent()
        assertEquals(1, f.realtime.lineDetailCalls.size)
        assertEquals(4, f.repo.sessions.value.single().state.stopsRemaining)

        // 别的候车站的数据不能用
        f.clock.advanceBy(6.seconds)
        f.realtime.lineDetailUpdateFlow.emit(
            LineDetailUpdate(TransitCity("sh", "上海"), DataSourceType.CUSTOM, "L1", 3, lineWithStops("L1", DataSourceType.CUSTOM, busOrder = 2))
        )
        runCurrent()
        assertEquals(4, f.repo.sessions.value.single().state.stopsRemaining)

        // 另一城市恰好使用相同的线路 ID 和站序，不能复用
        f.realtime.lineDetailUpdateFlow.emit(
            LineDetailUpdate(TransitCity("bj", "北京"), DataSourceType.CUSTOM, "L1", 5,
                lineWithStops("L1", DataSourceType.CUSTOM, busOrder = 4))
        )
        runCurrent()
        assertEquals(4, f.repo.sessions.value.single().state.stopsRemaining)

        // 同一条线、同一个候车站：马上刷新，不再请求
        f.realtime.lineDetailUpdateFlow.emit(
            LineDetailUpdate(TransitCity("sh", "上海"), DataSourceType.CUSTOM, "L1", 5, lineWithStops("L1", DataSourceType.CUSTOM, busOrder = 4))
        )
        runCurrent()
        assertEquals(1, f.repo.sessions.value.single().state.stopsRemaining)
        assertEquals(1, f.realtime.lineDetailCalls.size)
    }

    @Test fun sharedLineDetailTooSoonAfterPollIsIgnored() = runTest {
        val f = Fixture(this)
        f.realtime.lineDetailsMap["L1"] = lineWithStops("L1", DataSourceType.CUSTOM, busOrder = 1)
        f.controller.setActive(true); runCurrent()
        f.controller.start(target); runCurrent()
        f.clock.advanceBy(1.seconds)
        f.realtime.lineDetailUpdateFlow.emit(
            LineDetailUpdate(TransitCity("sh", "上海"), DataSourceType.CUSTOM, "L1", 5, lineWithStops("L1", DataSourceType.CUSTOM, busOrder = 4))
        )
        runCurrent()
        assertEquals(4, f.repo.sessions.value.single().state.stopsRemaining)
    }

    // issue #41「900 站」：部分数据源错推的站序，拿到站表后按站名改回来，马上按真站序重查
    @Test fun mygolbsBogusTargetOrderIsCorrectedByStopName() = runTest {
        val f = Fixture(this)
        val lineId = "mg:0:玉林市:1路:1"
        f.realtime.lineDetailsMap[lineId] = lineWithStops(lineId, DataSourceType.CUSTOM, busOrder = 3)
        f.controller.setActive(true); runCurrent()
        assertTrue(f.controller.start(target.copy(lineId = lineId, targetOrder = 900, totalStops = 900,
            targetStopName = "站5", source = DataSourceType.CUSTOM)))
        runCurrent()
        assertEquals(listOf<Int?>(900, 5), f.realtime.lineDetailTargetOrders)
        val state = f.repo.sessions.value.single().state
        assertEquals(5, state.targetOrder)
        assertEquals(5, state.totalStops)
        assertEquals(2, state.stopsRemaining)
    }
}

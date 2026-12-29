package com.trackr.core.domain.arrival

import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.LiveBus
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArrivalTextTest {

    private fun bus(
        order: Int,
        etaSeconds: Int = -1,
        isArrived: Boolean = false,
        progress: Float = 0.5f,
        hasCoords: Boolean = true,
        id: String = "b$order"
    ) = LiveBus(
        busId = id,
        plateOrFleetNo = "粤B12345",
        order = order,
        segmentProgress = progress,
        isArrived = isArrived,
        wgsLat = if (hasCoords) 22.54 else 0.0,
        wgsLng = if (hasCoords) 113.95 else 0.0,
        etaSeconds = etaSeconds
    )

    private fun runningLine(
        target: Int,
        buses: List<LiveBus>,
        next: String? = null,
        now: LocalTime? = null,
        first: String = "06:30",
        last: String = "22:30"
    ) = ArrivalText.stateFor(
        targetOrder = target,
        buses = buses,
        operatingState = LineOperatingState.RUNNING,
        startStop = "白石洲",
        firstTime = first,
        lastTime = last,
        nextDeparture = next,
        now = now
    )

    // ---------- 1. 在路上 ----------

    @Test
    fun onTheWay_minutesBigStopsSmall() {
        val state = runningLine(target = 5, buses = listOf(bus(order = 1, etaSeconds = 480)))
        assertEquals(ArrivalState.OnTheWay(stopsAway = 4, minutes = 8), state)

        val d = ArrivalText.format(state, lineName = "325路", stopName = "科技园")
        assertEquals("8", d.value)
        assertEquals("分钟", d.unit)
        assertEquals("8 分钟", d.headline)
        assertEquals("还有 4 站", d.detail)
        assertEquals("8 分钟 · 还有 4 站", d.short)
        assertEquals(ArrivalTone.Normal, d.tone)
        assertEquals("325路，还有 4 站，大约 8 分钟到科技园站", d.spoken)
    }

    @Test
    fun zeroStops_etaOutsideImminentRange_isNotArriving() {
        // 剩 0 站但 ETA 90 秒，不在 1..45 秒：还没到，写「下一站就到」，不写「到站了」
        val state = runningLine(target = 5, buses = listOf(bus(order = 5, etaSeconds = 90)))
        assertEquals(ArrivalState.OnTheWay(stopsAway = 0, minutes = 2), state)
        val d = ArrivalText.format(state)
        assertEquals("2 分钟 · 下一站就到", d.short)
        assertEquals(ArrivalTone.Go, d.tone)

        val noEta = ArrivalText.format(runningLine(5, listOf(bus(order = 5, etaSeconds = -1))))
        assertEquals("下一站", noEta.value)
        assertEquals("下一站就到", noEta.short)
    }

    // ---------- 2. 快到 / 已到 ----------

    @Test
    fun arriving_followsArrivalRules() {
        // 上游到站标志
        assertTrue(runningLine(5, listOf(bus(order = 5, isArrived = true))) is ArrivalState.Arriving)
        // ETA 在 1..45 秒
        assertTrue(runningLine(5, listOf(bus(order = 5, etaSeconds = 45))) is ArrivalState.Arriving)
        assertFalse(runningLine(5, listOf(bus(order = 5, etaSeconds = 46))) is ArrivalState.Arriving)
        // ETA <= 0 不算到站
        assertFalse(runningLine(5, listOf(bus(order = 5, etaSeconds = 0))) is ArrivalState.Arriving)
        // 坐标有效时插值 >= 0.98 算停靠
        assertTrue(runningLine(5, listOf(bus(order = 5, progress = 0.99f))) is ArrivalState.Arriving)
        // 坐标缺失时上游默认 1.0，不信插值
        assertFalse(runningLine(5, listOf(bus(order = 5, progress = 1.0f, hasCoords = false))) is ArrivalState.Arriving)
        // 单辆车已开过目标站（两次轮询之间错过停靠）
        assertTrue(ArrivalText.stateForBus(5, bus(order = 6)) is ArrivalState.Arriving)
    }

    // ---------- 3. 车都过了 ----------

    @Test
    fun allPassed_showsNextStartDepartureOnly() {
        val state = runningLine(target = 5, buses = listOf(bus(order = 6)), next = "7:20")
        val d = ArrivalText.format(state)
        assertEquals("下一班 07:20", d.headline)
        assertEquals("从 白石洲 发车", d.detail)
        assertEquals("下一班 07:20 从 白石洲 发车", d.short)
        assertEquals(ArrivalTone.Mute, d.tone)
        // 不估算到站
        assertFalse(d.short.contains("分钟"))
        assertFalse(d.detail.contains("到"))
    }

    // ---------- 4. 还没发车 ----------

    @Test
    fun notStarted_showsFirstOrNextDeparture() {
        val waiting = ArrivalText.stateFor(
            targetOrder = 5,
            buses = emptyList(),
            operatingState = LineOperatingState.WAITING,
            startStop = "白石洲",
            firstTime = "06:30",
            lastTime = "22:30"
        )
        val d = ArrivalText.format(waiting)
        assertEquals("首班 06:30", d.headline)
        assertEquals("从 白石洲 发车", d.detail)
        assertEquals(ArrivalTone.Mute, d.tone)

        val withNext = ArrivalText.format(ArrivalState.NotStarted("06:30", "06:40", "白石洲"))
        assertEquals("下一班 06:40", withNext.headline)

        val unknown = ArrivalText.format(ArrivalState.NotStarted("", null, "白石洲"))
        assertEquals("还没发车", unknown.headline)
        assertEquals("暂无发车时间", unknown.detail)
    }

    // ---------- 5. 末班已过 ----------

    @Test
    fun lastBusJustPassed_boundary() {
        val passed = listOf(bus(order = 6))
        // 末班 22:30，22:30 整还不算过，22:31 算过
        assertTrue(runningLine(5, passed, now = LocalTime(22, 30)) is ArrivalState.AllPassed)
        assertEquals(ArrivalState.Ended("06:30", "22:30"), runningLine(5, passed, now = LocalTime(22, 31)))
        // 有下一班时一定是「车都过了」
        assertTrue(runningLine(5, passed, next = "22:40", now = LocalTime(22, 31)) is ArrivalState.AllPassed)
        // 跨午夜的线（末班早于首班）不判
        assertTrue(runningLine(5, passed, now = LocalTime(23, 0), first = "05:30", last = "00:30") is ArrivalState.AllPassed)
        // 没给现在时刻不判
        assertTrue(runningLine(5, passed, now = null) is ArrivalState.AllPassed)
    }

    // ---------- 6. 停运 / 无数据 ----------

    @Test
    fun noService_suspendedAndNoData() {
        val suspended = ArrivalText.format(
            ArrivalText.stateFor(
                targetOrder = 5,
                buses = emptyList(),
                operatingState = LineOperatingState.SUSPENDED,
                statusDescription = "道路施工"
            )
        )
        assertEquals("暂停运营", suspended.headline)
        assertEquals("道路施工", suspended.detail)
        assertEquals(ArrivalTone.Warn, suspended.tone)

        val suspendedNoReason = ArrivalText.format(
            ArrivalText.stateFor(5, emptyList(), LineOperatingState.SUSPENDED)
        )
        assertEquals("暂无发车计划", suspendedNoReason.detail)

        val noBus = ArrivalText.format(runningLine(target = 5, buses = emptyList()))
        assertEquals("暂无在途车辆", noBus.headline)
        assertEquals("运营 06:30–22:30", noBus.detail)
        assertEquals("暂无在途车辆 · 运营 06:30–22:30", noBus.short)

        val noRealtime = ArrivalText.format(
            ArrivalText.stateFor(5, emptyList(), LineOperatingState.NO_REALTIME)
        )
        assertEquals("未开通实时", noRealtime.short)
    }

    // ---------- 8. 没网 ----------

    @Test
    fun offline_showsStaleMinutesWithWarning() {
        val d = ArrivalText.format(ArrivalState.Offline(lastMinutes = 4, ageMinutes = 1))
        assertEquals("4 分钟", d.headline)
        assertEquals("没网，显示的是 1 分钟前", d.detail)
        assertTrue(d.detailIsWarning)
        assertEquals(ArrivalTone.Mute, d.tone)

        val noData = ArrivalText.format(ArrivalState.Offline())
        assertEquals("— 分钟", noData.headline)
        assertEquals("没网，连上后自动刷新", noData.detail)
    }

    // ---------- 共用 ----------

    @Test
    fun spoken_allEightStates() {
        fun say(state: ArrivalState) = ArrivalText.spoken(state, lineName = "325路", stopName = "科技园", towards = "科技园")
        val who = "325路，开往科技园，"
        assertEquals("${who}正在查车", say(ArrivalState.Loading))
        assertEquals("${who}还有 2 站，大约 4 分钟到科技园站", say(ArrivalState.OnTheWay(2, 4)))
        assertEquals("${who}还有 3 站到科技园站", say(ArrivalState.OnTheWay(3, null)))
        assertEquals("${who}车到科技园站了，快去上车", say(ArrivalState.Arriving()))
        assertEquals("${who}车都过了，下一班 7点20分 从 白石洲 发车", say(ArrivalState.AllPassed("07:20", "白石洲", "22:30")))
        assertEquals("${who}车都过了，暂无下一班发车时间，末班 22点30分", say(ArrivalState.AllPassed(null, "白石洲", "22:30")))
        assertEquals("${who}还没发车，首班 6点30分 从 白石洲 发车", say(ArrivalState.NotStarted("06:30", null, "白石洲")))
        assertEquals("${who}还没发车，下一班 7点 从 白石洲 发车", say(ArrivalState.NotStarted("06:30", "7:00", "白石洲")))
        assertEquals("${who}今天没车了，明天首班 6点30分", say(ArrivalState.Ended("06:30", "22:30")))
        assertEquals("${who}暂停运营", say(ArrivalState.NoService("暂停运营", "暂无发车计划")))
        assertEquals("${who}没网，上次查到大约 4 分钟到科技园站", say(ArrivalState.Offline(4, 1)))
        assertEquals("${who}没网，查不到车", say(ArrivalState.Offline()))
    }

    @Test
    fun spokenClock_readsLikeSpeech() {
        assertEquals("7点20分", ArrivalText.spokenClock("07:20"))
        assertEquals("7点", ArrivalText.spokenClock("7:00"))
        assertEquals("22点30分", ArrivalText.spokenClock("22:30:00"))
        assertEquals("0点5分", ArrivalText.spokenClock("00:05"))
        assertEquals("约半小时", ArrivalText.spokenClock(" 约半小时 "))
    }

    @Test
    fun minutesOf_roundsAndIgnoresNoPrediction() {
        assertNull(ArrivalText.minutesOf(0))
        assertNull(ArrivalText.minutesOf(-1))
        assertEquals(1, ArrivalText.minutesOf(29))
        assertEquals(1, ArrivalText.minutesOf(89))
        assertEquals(2, ArrivalText.minutesOf(90))
        assertEquals(8, ArrivalText.minutesOf(480))
        assertEquals("8 分钟", ArrivalText.minutesText(480))
        assertNull(ArrivalText.minutesText(0))
    }

    // ---- arrivalRank（issue #56：站上几条线按到站先后排）----

    @Test
    fun arrivalRank_arrivingFirst_thenMinutes_thenStopsEstimate_thenNoBus() {
        assertEquals(0, ArrivalText.arrivalRank(5, listOf(bus(order = 5, isArrived = true))))
        assertEquals(8 * 60, ArrivalText.arrivalRank(5, listOf(bus(order = 2, etaSeconds = 480))))
        // 没有分钟：按一站 2 分钟估
        assertEquals(3 * ArrivalText.STOP_SECONDS_ESTIMATE, ArrivalText.arrivalRank(5, listOf(bus(order = 2))))
        assertEquals(ArrivalText.RANK_NO_BUS, ArrivalText.arrivalRank(5, emptyList()))
    }

    @Test
    fun arrivalRank_usesNearestBusNotFirstInList() {
        // 列表第一辆是刚出场的头班车（站序 1，30 分钟），最近那辆在站序 4（4 分钟）
        val buses = listOf(bus(order = 1, etaSeconds = 1800), bus(order = 4, etaSeconds = 240))
        assertEquals(4 * 60, ArrivalText.arrivalRank(5, buses))
    }

    @Test
    fun arrivalRank_noBus_fallsBackToStatusText() {
        // 部分数据源站点接口只给文字
        assertEquals(0, ArrivalText.arrivalRank(5, emptyList(), "已到站"))
        assertEquals(1, ArrivalText.arrivalRank(5, emptyList(), "即将到站"))
        assertEquals(7 * ArrivalText.STOP_SECONDS_ESTIMATE, ArrivalText.arrivalRank(5, emptyList(), "7站"))
        assertEquals(6 * 60, ArrivalText.arrivalRank(5, emptyList(), "约6分钟"))
        assertEquals(ArrivalText.RANK_UNKNOWN, ArrivalText.arrivalRank(5, emptyList(), "预计 07:31 到达"))
        assertEquals(ArrivalText.RANK_NO_BUS, ArrivalText.arrivalRank(5, emptyList(), "等待发车"))
        assertEquals(ArrivalText.RANK_NO_BUS, ArrivalText.arrivalRank(5, emptyList(), "末班已过"))
        // 有车时以车为准
        assertEquals(4 * 60, ArrivalText.arrivalRank(5, listOf(bus(order = 4, etaSeconds = 240)), "7站"))
    }

    // ---- operatingWindow 与空车运营时段统一判定 ----

    @Test
    fun operatingWindow_daytimeAndCrossMidnightBoundaries() {
        // 常规晚班 19:10–22:45
        assertEquals(OperatingWindow.BeforeFirst, ArrivalText.operatingWindow(LocalTime(16, 23), "19:10", "22:45"))
        assertEquals(OperatingWindow.BeforeFirst, ArrivalText.operatingWindow(LocalTime(19, 9, 59), "19:10", "22:45"))
        assertEquals(OperatingWindow.InService, ArrivalText.operatingWindow(LocalTime(19, 10), "19:10", "22:45"))
        assertEquals(OperatingWindow.InService, ArrivalText.operatingWindow(LocalTime(20, 30), "19:10", "22:45"))
        assertEquals(OperatingWindow.InService, ArrivalText.operatingWindow(LocalTime(22, 45, 59), "19:10", "22:45"))
        assertEquals(OperatingWindow.AfterLast, ArrivalText.operatingWindow(LocalTime(22, 46), "19:10", "22:45"))

        // 跨午夜夜班 19:10–01:15（精确到分钟，01:15:59 仍在运营内）
        for (time in listOf(LocalTime(19, 10), LocalTime(23, 59), LocalTime(0, 0), LocalTime(0, 1), LocalTime(1, 15, 59))) {
            assertEquals(OperatingWindow.InService, ArrivalText.operatingWindow(time, "19:10", "01:15"))
        }
        assertEquals(OperatingWindow.BeforeFirst, ArrivalText.operatingWindow(LocalTime(1, 16), "19:10", "01:15"))
        assertEquals(OperatingWindow.BeforeFirst, ArrivalText.operatingWindow(LocalTime(12, 0), "19:10", "01:15"))
        assertEquals(OperatingWindow.BeforeFirst, ArrivalText.operatingWindow(LocalTime(19, 9, 59), "19:10", "01:15"))

        // 缺失 / 无效 / 首末班相同
        assertEquals(OperatingWindow.Unknown, ArrivalText.operatingWindow(null, "19:10", "22:45"))
        assertEquals(OperatingWindow.Unknown, ArrivalText.operatingWindow(LocalTime(20, 0), "", "22:45"))
        assertEquals(OperatingWindow.Unknown, ArrivalText.operatingWindow(LocalTime(20, 0), "19:10", ""))
        assertEquals(OperatingWindow.Unknown, ArrivalText.operatingWindow(LocalTime(20, 0), "00:00", "00:00"))
    }

    @Test
    fun stateFor_runningEmptyBuses_usesOperatingWindowAndPreservesEnRouteLastBus() {
        // 晚班 19:10–22:45，无在途车
        assertEquals(
            ArrivalState.NotStarted("19:10", null, "白石洲"),
            runningLine(target = 5, buses = emptyList(), now = LocalTime(16, 23), first = "19:10", last = "22:45")
        )
        assertEquals(
            ArrivalState.NotStarted("19:10", "19:10", "白石洲"),
            runningLine(target = 5, buses = emptyList(), next = "19:10", now = LocalTime(16, 23), first = "19:10", last = "22:45")
        )
        assertEquals(
            ArrivalState.NoService("暂无在途车辆", "运营 19:10–22:45"),
            runningLine(target = 5, buses = emptyList(), now = LocalTime(20, 30), first = "19:10", last = "22:45")
        )
        assertEquals(
            ArrivalState.AllPassed("20:45", "白石洲", "22:45"),
            runningLine(target = 5, buses = emptyList(), next = "20:45", now = LocalTime(20, 30), first = "19:10", last = "22:45")
        )
        assertEquals(
            ArrivalState.Ended("19:10", "22:45"),
            runningLine(target = 5, buses = emptyList(), now = LocalTime(22, 46), first = "19:10", last = "22:45")
        )
        // 无时刻（now == null）退回运营中语义，不误判非运营
        assertEquals(
            ArrivalState.NoService("暂无在途车辆", "运营 19:10–22:45"),
            runningLine(target = 5, buses = emptyList(), now = null, first = "19:10", last = "22:45")
        )

        // 跨午夜 19:10–01:15：01:15:59 仍在运营内，01:16 空车为未发车，但在途末班车仍保留 ETA
        assertEquals(
            ArrivalState.NoService("暂无在途车辆", "运营 19:10–01:15"),
            runningLine(target = 5, buses = emptyList(), now = LocalTime(1, 15, 59), first = "19:10", last = "01:15")
        )
        assertEquals(
            ArrivalState.NotStarted("19:10", null, "白石洲"),
            runningLine(target = 5, buses = emptyList(), now = LocalTime(1, 16), first = "19:10", last = "01:15")
        )
        assertEquals(
            ArrivalState.NotStarted("19:10", null, "白石洲"),
            runningLine(target = 5, buses = emptyList(), now = LocalTime(12, 0), first = "19:10", last = "01:15")
        )
        assertEquals(
            ArrivalState.OnTheWay(stopsAway = 4, minutes = 8),
            runningLine(
                target = 5,
                buses = listOf(bus(order = 1, etaSeconds = 480)),
                now = LocalTime(1, 16),
                first = "19:10",
                last = "01:15"
            )
        )
    }
}

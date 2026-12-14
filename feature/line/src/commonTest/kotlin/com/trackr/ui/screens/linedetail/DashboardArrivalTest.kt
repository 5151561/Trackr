package com.trackr.ui.screens.linedetail

import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.LiveBus
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DashboardArrivalTest {
    private val evening = LineStatic(
        BusLineDirection("23", "23夜班", startStop = "起点", endStop = "终点", firstTime = "19:10", lastTime = "22:45"),
        reverseDirection = null, stops = emptyList()
    )
    private val empty = LineLive(emptyList())
    private val approaching = LineLive(listOf(LiveBus("a", "车辆", order = 1, etaSeconds = 480)))

    @Test
    fun defaultRunningWithoutBusesDistinguishesFirstAndLastDepartures() {
        val early = dashboardArrival(evening, empty, 5, LocalTime(16, 23))
        assertFalse(early.isLive)
        assertIs<ArrivalState.NotStarted>(early.arrival)
        val late = dashboardArrival(evening, empty, 5, LocalTime(22, 46))
        assertFalse(late.isLive)
        assertIs<ArrivalState.Ended>(late.arrival)
        val between = dashboardArrival(evening, empty, 5, LocalTime(20, 30))
        assertFalse(between.isLive)
        assertIs<ArrivalState.NoService>(between.arrival)
    }

    @Test
    fun midnightServiceIncludesBothEndpointsAndKeepsLastVehicleEta() {
        val night = evening.copy(line = evening.line.copy(lastTime = "01:15"))
        for (time in listOf(LocalTime(19, 10), LocalTime(23, 59), LocalTime(0, 1), LocalTime(1, 15, 59))) {
            assertTrue(dashboardArrival(night, approaching, 5, time).isLive)
        }
        val late = dashboardArrival(night, approaching, 5, LocalTime(1, 16))
        assertFalse(late.isLive)
        assertIs<ArrivalState.OnTheWay>(late.arrival)
        assertIs<ArrivalState.NotStarted>(dashboardArrival(night, empty, 5, LocalTime(12, 0)).arrival)
    }

    @Test
    fun inactiveOrUnavailableDataNeverLightsUp() {
        val time = LocalTime(20, 0)
        assertFalse(dashboardArrival(evening, null, 5, time).isLive)
        for (status in LineOperatingState.entries.filterNot { it == LineOperatingState.RUNNING }) {
            assertFalse(dashboardArrival(evening, approaching.copy(operatingState = status), 5, time).isLive)
        }
        assertTrue(dashboardArrival(evening, approaching, 5, time).isLive)
    }
}

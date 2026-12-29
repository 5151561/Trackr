package com.trackr.ui.screens.linedetail

import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.LiveBus
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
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
        assertEquals(DashboardArrivalStatus.OffHours, early.status)
        assertIs<ArrivalState.NotStarted>(early.arrival)
        assertEquals(stationArrivalState(evening, empty, 5, LocalTime(16, 23)), early.arrival)

        val late = dashboardArrival(evening, empty, 5, LocalTime(22, 46))
        assertFalse(late.isLive)
        assertEquals(DashboardArrivalStatus.OffHours, late.status)
        assertIs<ArrivalState.Ended>(late.arrival)
        assertEquals(stationArrivalState(evening, empty, 5, LocalTime(22, 46)), late.arrival)

        val between = dashboardArrival(evening, empty, 5, LocalTime(20, 30))
        assertFalse(between.isLive)
        assertEquals(DashboardArrivalStatus.ArrivalInfo, between.status)
        assertIs<ArrivalState.NoService>(between.arrival)
        assertEquals(stationArrivalState(evening, empty, 5, LocalTime(20, 30)), between.arrival)
    }

    @Test
    fun midnightServiceIncludesBothEndpointsAndKeepsLastVehicleEta() {
        val night = evening.copy(line = evening.line.copy(lastTime = "01:15"))
        for (time in listOf(LocalTime(19, 10), LocalTime(23, 59), LocalTime(0, 1), LocalTime(1, 15, 59))) {
            val result = dashboardArrival(night, approaching, 5, time)
            assertTrue(result.isLive)
            assertEquals(DashboardArrivalStatus.ArrivalInfo, result.status)
            assertEquals(stationArrivalState(night, approaching, 5, time), result.arrival)
        }
        val late = dashboardArrival(night, approaching, 5, LocalTime(1, 16))
        assertFalse(late.isLive)
        assertEquals(DashboardArrivalStatus.BusInfo, late.status)
        assertIs<ArrivalState.OnTheWay>(late.arrival)
        assertEquals(stationArrivalState(night, approaching, 5, LocalTime(1, 16)), late.arrival)

        val daytimeEmpty = dashboardArrival(night, empty, 5, LocalTime(12, 0))
        assertFalse(daytimeEmpty.isLive)
        assertEquals(DashboardArrivalStatus.OffHours, daytimeEmpty.status)
        assertIs<ArrivalState.NotStarted>(daytimeEmpty.arrival)
        assertEquals(stationArrivalState(night, empty, 5, LocalTime(12, 0)), daytimeEmpty.arrival)
    }

    @Test
    fun inactiveOrUnavailableDataNeverLightsUp() {
        val time = LocalTime(20, 0)
        val loading = dashboardArrival(evening, null, 5, time)
        assertFalse(loading.isLive)
        assertEquals(DashboardArrivalStatus.Updating, loading.status)
        assertEquals(stationArrivalState(evening, null, 5, time), loading.arrival)

        for (status in LineOperatingState.entries.filterNot { it == LineOperatingState.RUNNING }) {
            val res = dashboardArrival(evening, approaching.copy(operatingState = status), 5, time)
            assertFalse(res.isLive)
            assertEquals(DashboardArrivalStatus.OperatingState(status), res.status)
            assertEquals(stationArrivalState(evening, approaching.copy(operatingState = status), 5, time), res.arrival)
        }
        assertTrue(dashboardArrival(evening, approaching, 5, time).isLive)
    }

    @Test
    fun zeroUpdatedAtMillisResolvesToNullNowAndMatchesBetweenClassicAndDashboard() {
        assertNull(stationArrivalNow(null))
        assertNull(stationArrivalNow(empty.copy(updatedAtMillis = 0L)))
        // updatedAtMillis == 0L 时不应按 08:00 误判 19:10–22:45 晚班为 NotStarted
        val classicState = stationArrivalState(evening, empty.copy(updatedAtMillis = 0L), 5)
        val dash = dashboardArrival(evening, empty.copy(updatedAtMillis = 0L), 5)
        assertIs<ArrivalState.NoService>(classicState)
        assertEquals(classicState, dash.arrival)
    }
}

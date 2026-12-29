package com.trackr.ui.components

import com.trackr.core.model.LiveBus
import com.trackr.ui.components.common.computeArrivalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusArrivalBadgeTest {

    @Test
    fun computeArrivalStatus_zeroStopsWithoutArrival_isNextStopNotArrived() {
        // 剩 0 站、没到站标志、坐标缺失（插值不可信）、没 ETA：按 ArrivalRules 还没到
        val bus = LiveBus(
            busId = "bus_1",
            plateOrFleetNo = "粤B12345",
            order = 5,
            isArrived = false
        )
        val status = computeArrivalStatus(targetOrder = 5, approachingBus = bus)
        assertEquals("下一站就到", status.text)
        assertTrue(status.isHighlighted)
    }

    @Test
    fun computeArrivalStatus_withinThreeMinutes_isHighlighted() {
        val bus = LiveBus(
            busId = "bus_1",
            plateOrFleetNo = "粤B12345",
            order = 3,
            etaSeconds = 180
        )
        val status = computeArrivalStatus(targetOrder = 5, approachingBus = bus)
        assertEquals("3 分钟 · 还有 2 站", status.text)
        assertTrue(status.isHighlighted)
    }

    @Test
    fun computeArrivalStatus_prioritizesExplicitStatusText() {
        val bus = LiveBus(
            busId = "bus_1",
            plateOrFleetNo = "粤B12345",
            order = 3
        )
        val status = computeArrivalStatus(
            targetOrder = 5,
            approachingBus = bus,
            statusText = "末班车已过"
        )
        assertEquals("末班车已过", status.text)
        assertFalse(status.isHighlighted)
    }
}

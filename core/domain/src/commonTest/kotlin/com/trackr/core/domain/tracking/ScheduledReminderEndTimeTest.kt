package com.trackr.core.domain.tracking

import com.trackr.core.model.CandidateLine
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.LegPhase
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.WatchLine
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduledReminderEndTimeTest {

    private val tz = TimeZone.of("Asia/Shanghai")

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        LocalDateTime(year, month, day, hour, minute, second).toInstant(tz).toEpochMilliseconds()

    @Test
    fun sameDayWindow_beforeEnd_returnsTodayEndMillis() {
        val now = millis(2026, 12, 11, 7, 30, 5)
        val end = ScheduledReminderEndTime.calculateEndAtMillis(
            startHour = 7, startMinute = 30,
            endHour = 8, endMinute = 30,
            nowMillis = now,
            timeZone = tz
        )
        assertEquals(millis(2026, 12, 11, 8, 30, 0), end)
    }

    @Test
    fun sameDayWindow_afterEnd_returnsNull() {
        val now = millis(2026, 12, 11, 8, 35, 0)
        val end = ScheduledReminderEndTime.calculateEndAtMillis(
            startHour = 7, startMinute = 30,
            endHour = 8, endMinute = 30,
            nowMillis = now,
            timeZone = tz
        )
        assertNull(end)
    }

    @Test
    fun overnightWindow_beforeMidnight_returnsTomorrowEndMillis() {
        val now = millis(2026, 12, 11, 23, 30, 0)
        val end = ScheduledReminderEndTime.calculateEndAtMillis(
            startHour = 23, startMinute = 30,
            endHour = 0, endMinute = 30,
            nowMillis = now,
            timeZone = tz
        )
        assertEquals(millis(2026, 12, 12, 0, 30, 0), end)
    }

    @Test
    fun overnightWindow_afterMidnightBeforeEnd_returnsTodayEndMillis() {
        val now = millis(2026, 12, 12, 0, 10, 0)
        val end = ScheduledReminderEndTime.calculateEndAtMillis(
            startHour = 23, startMinute = 30,
            endHour = 0, endMinute = 30,
            nowMillis = now,
            timeZone = tz
        )
        assertEquals(millis(2026, 12, 12, 0, 30, 0), end)
    }

    @Test
    fun overnightWindow_outsideWindow_returnsNull() {
        val now = millis(2026, 12, 12, 1, 0, 0)
        val end = ScheduledReminderEndTime.calculateEndAtMillis(
            startHour = 23, startMinute = 30,
            endHour = 0, endMinute = 30,
            nowMillis = now,
            timeZone = tz
        )
        assertNull(end)
    }

    @Test
    fun equalStartAndEnd_returnsNullAndHasEndTimeIsFalse() {
        val reminder = ScheduledReminder(
            id = "r1", hour = 8, minute = 0,
            cityId = "051", cityName = "莆田",
            lineId = "7", lineName = "7路", direction = 0,
            endStopName = "火车站", targetStopId = "s1", targetStopName = "起点", targetOrder = 3,
            autoStartLiveTracking = true,
            endHour = 8, endMinute = 0
        )
        assertFalse(reminder.hasEndTime)
        assertEquals("08:00", reminder.formatTimeRange())
        assertNull(ScheduledReminderEndTime.calculateEndAtMillis(reminder, millis(2026, 12, 11, 8, 0), tz))
    }

    @Test
    fun trackingEngine_singleLine_expiresAtScheduledEndTime() {
        val start = millis(2026, 12, 11, 7, 30)
        val end = millis(2026, 12, 11, 8, 30)
        val target = TrackingTarget.SingleLine(
            cityId = "051", lineId = "7", lineName = "7路",
            targetStopId = "s1", targetStopName = "上车站", targetOrder = 5,
            autoStopAtMillis = end
        )
        val session = requireNotNull(TrackingEngine.begin("s1", 1, target, start))
        assertEquals(end, session.state.autoStopAtMillis)
        assertNull(TrackingEngine.expirationReason(session, end - 1))
        assertEquals(
            TrackingEngine.ExpirationReason.SCHEDULED_END_TIME,
            TrackingEngine.expirationReason(session, end)
        )
        assertTrue(TrackingEngine.isTrackingExpired(session, end))
    }

    @Test
    fun trackingEngine_watchTogether_expiresWhileWaiting_continuesOnceOnBoard() {
        val start = millis(2026, 12, 11, 7, 30)
        val end = millis(2026, 12, 11, 8, 30)
        val target = TrackingTarget.WatchTogether(
            cityId = "051", stopId = "st1", stopName = "车站A",
            lines = listOf(WatchLine("L1", "1路", 3), WatchLine("L2", "2路", 4)),
            autoStopAtMillis = end
        )
        val waiting = requireNotNull(TrackingEngine.begin("s2", 1, target, start))
        assertEquals(
            TrackingEngine.ExpirationReason.SCHEDULED_END_TIME,
            TrackingEngine.expirationReason(waiting, end)
        )

        val onBoard = waiting.copy(state = waiting.state.copy(legPhase = LegPhase.ON_BOARD))
        assertNull(TrackingEngine.expirationReason(onBoard, end + 60_000L))
        assertFalse(TrackingEngine.isTrackingExpired(onBoard, end + 60_000L))
    }

    @Test
    fun trackingEngine_multiLegRoute_expiresOnlyBeforeFirstBoard_notOnSecondLeg() {
        val start = millis(2026, 12, 11, 7, 30)
        val end = millis(2026, 12, 11, 8, 30)
        val group = TransitGroup(
            id = "g1", name = "通勤", category = GroupCategory.COMMUTE,
            legs = listOf(
                TransitLeg(
                    legIndex = 0, fromStopName = "家", fromStopId = "s1",
                    toStopName = "换乘站", toStopId = "s2",
                    candidateLines = listOf(
                        CandidateLine("051", "莆田", "L1", "1路", DataSourceType.CUSTOM, 0, 1, 5, "家", "终点1")
                    )
                ),
                TransitLeg(
                    legIndex = 1, fromStopName = "换乘站", fromStopId = "s2",
                    toStopName = "公司", toStopId = "s3",
                    candidateLines = listOf(
                        CandidateLine("051", "莆田", "L2", "2路", DataSourceType.CUSTOM, 0, 2, 8, "换乘站", "终点2")
                    )
                )
            )
        )
        val target = TrackingTarget.Route(group = group, startLeg = 0, autoStopAtMillis = end)
        val leg0Waiting = requireNotNull(TrackingEngine.begin("s3", 1, target, start))
        assertEquals(
            TrackingEngine.ExpirationReason.SCHEDULED_END_TIME,
            TrackingEngine.expirationReason(leg0Waiting, end)
        )

        // 第一程已上车：到结束时间不停止
        val leg0OnBoard = leg0Waiting.copy(state = leg0Waiting.state.copy(legPhase = LegPhase.ON_BOARD))
        assertNull(TrackingEngine.expirationReason(leg0OnBoard, end + 300_000L))

        // 切到第二程等车：已经上过第一程，第二程不再继承定时结束时间
        val leg1Waiting = requireNotNull(TrackingEngine.nextLeg(leg0OnBoard, end + 300_000L))
        assertEquals(1, leg1Waiting.state.currentLegIndex)
        assertNull(leg1Waiting.state.autoStopAtMillis)
        assertNull(TrackingEngine.expirationReason(leg1Waiting, end + 360_000L))
        assertNotNull(
            TrackingEngine.expirationReason(
                leg1Waiting,
                leg1Waiting.state.startedAtMillis + TrackingEngine.MAX_TRACKING_DURATION_MILLIS
            )
        )
    }
}

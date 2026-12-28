package com.trackr.ui.screens.me

import com.trackr.core.model.CandidateLine
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeReminderAlarms
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.MainDispatcherHolder
import com.trackr.data.repository.FakeScheduledReminderRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {

    private val main = MainDispatcherHolder()

    private lateinit var reminderRepo: FakeScheduledReminderRepository
    private lateinit var favoritesRepo: FakeFavoritesRepository
    private lateinit var settings: FakeSettingsRepository
    private lateinit var alarms: FakeReminderAlarms
    private lateinit var notices: MeNotices

    // 默认当前时间：2026-04-06 周一 07:30
    private var now: LocalDateTime = LocalDateTime(2026, 4, 6, 7, 30)

    @BeforeTest
    fun setup() {
        main.install()
        reminderRepo = FakeScheduledReminderRepository()
        favoritesRepo = FakeFavoritesRepository()
        settings = FakeSettingsRepository()
        alarms = FakeReminderAlarms(exactAllowed = true)
        notices = MeNotices()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun createViewModel() = RemindersViewModel(
        reminderRepository = reminderRepo,
        favoritesRepository = favoritesRepo,
        settings = settings,
        alarms = alarms,
        notices = notices,
        nowProvider = { now }
    )

    @Test
    fun visibleClock_ticksAtMinuteBoundary_switchesReminder_andStopsUntilResumed() = runTest(main.dispatcher) {
        now = LocalDateTime(2026, 4, 6, 7, 58, 45, 500_000_000)
        reminderRepo.saveReminder(sampleReminder("first", 8, 0))
        reminderRepo.saveReminder(sampleReminder("second", 8, 10))
        val vm = createViewModel()
        val visible = backgroundScope.launch { vm.runVisibleClock() }
        testScheduler.runCurrent()
        assertEquals(2, vm.uiState.value.nextTrigger?.minutesUntil)

        testScheduler.advanceTimeBy(14_499)
        now = LocalDateTime(2026, 4, 6, 7, 59)
        testScheduler.runCurrent()
        assertEquals(2, vm.uiState.value.nextTrigger?.minutesUntil)
        testScheduler.advanceTimeBy(1)
        testScheduler.runCurrent()
        assertEquals(1, vm.uiState.value.nextTrigger?.minutesUntil)

        now = LocalDateTime(2026, 4, 6, 8, 0)
        testScheduler.advanceTimeBy(60_000)
        testScheduler.runCurrent()
        assertEquals("second", vm.uiState.value.nextTrigger?.reminder?.id)
        assertEquals(10, vm.uiState.value.nextTrigger?.minutesUntil)
        visible.cancel()
        now = LocalDateTime(2026, 4, 6, 8, 1)
        testScheduler.advanceTimeBy(60_001)
        assertEquals(10, vm.uiState.value.nextTrigger?.minutesUntil)
        backgroundScope.launch { vm.runVisibleClock() }
        testScheduler.runCurrent()
        assertEquals(9, vm.uiState.value.nextTrigger?.minutesUntil)
    }

    @Test
    fun reminders_sortedEnabledFirstThenByTime_andComputesNextTrigger() = runTest(main.dispatcher) {
        reminderRepo.saveReminder(sampleReminder("r_disabled", hour = 6, minute = 0, enabled = false, lineName = "10路"))
        reminderRepo.saveReminder(sampleReminder("r_late", hour = 18, minute = 30, enabled = true, lineName = "20路"))
        reminderRepo.saveReminder(sampleReminder("r_early", hour = 7, minute = 50, enabled = true, lineName = "325"))

        val vm = createViewModel()
        testScheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(listOf("r_early", "r_late", "r_disabled"), state.reminders.map { it.id })
        assertEquals(2, state.enabledCount)
        val next = assertNotNull(state.nextTrigger)
        assertEquals("r_early", next.reminder.id)
        assertEquals(0, next.dayOffset)
        assertEquals(20, next.minutesUntil)
        assertEquals(1, next.triggerDayOfWeek)
    }

    @Test
    fun toggleReminder_writesRepositoryAndUpdatesNextTrigger() = runTest(main.dispatcher) {
        reminderRepo.saveReminder(sampleReminder("r_early", hour = 7, minute = 50, enabled = true, lineName = "325"))
        reminderRepo.saveReminder(sampleReminder("r_late", hour = 18, minute = 30, enabled = true, lineName = "20路"))
        val vm = createViewModel()
        testScheduler.advanceUntilIdle()

        vm.onEvent(RemindersEvent.ToggleReminder("r_early", false))
        testScheduler.advanceUntilIdle()

        assertFalse(reminderRepo.getReminderById("r_early")!!.enabled)
        assertEquals(1, vm.uiState.value.enabledCount)
        assertEquals("r_late", vm.uiState.value.nextTrigger?.reminder?.id)

        vm.onEvent(RemindersEvent.ToggleReminder("r_late", false))
        testScheduler.advanceUntilIdle()
        assertEquals(0, vm.uiState.value.enabledCount)
        assertNull(vm.uiState.value.nextTrigger)
    }

    @Test
    fun exactAlarmBanner_showsWhenEnabledAutoStartLacksPermission_andRefreshesOnResume() = runTest(main.dispatcher) {
        alarms = FakeReminderAlarms(exactAllowed = false)
        reminderRepo.saveReminder(
            sampleReminder("r_auto", hour = 8, minute = 0, enabled = true, autoStart = true)
        )
        val vm = createViewModel()
        testScheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.showExactAlarmBanner)

        alarms.exactAllowed = true
        vm.onScreenResumed()
        testScheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.showExactAlarmBanner)
    }

    @Test
    fun createFromFavoriteLineStop_savesReminderAndPostsNotice() = runTest(main.dispatcher) {
        val stop = FavoriteStationLine(
            id = "034_line325_5",
            cityId = "034",
            cityName = "上海",
            lineId = "line325",
            lineName = "325路",
            lineNo = "325",
            direction = 0,
            startStop = "科技园",
            endStop = "人民广场",
            targetStopId = "stop_5",
            targetStopName = "南京东路",
            targetOrder = 5,
            totalStops = 20
        )
        favoritesRepo.toggleFavorite(stop)
        val vm = createViewModel()
        testScheduler.advanceUntilIdle()

        val target = vm.uiState.value.quickTargets.single()
        assertTrue(target is QuickReminderTarget.LineStop)

        vm.onEvent(
            RemindersEvent.CreateFromTarget(
                target = target,
                hour = 8,
                minute = 15,
                daysOfWeek = setOf(1, 2, 3, 4, 5),
                autoStartTracking = true,
                endHour = 9,
                endMinute = 0
            )
        )
        testScheduler.advanceUntilIdle()

        val saved = reminderRepo.reminders.value.single()
        assertEquals("325路", saved.lineName)
        assertEquals("南京东路", saved.targetStopName)
        assertEquals(8, saved.hour)
        assertEquals(15, saved.minute)
        assertTrue(saved.autoStartLiveTracking)
        assertEquals(9, saved.endHour)
        assertEquals(0, saved.endMinute)
        assertEquals(1, vm.uiState.value.userMessages.size)
    }

    @Test
    fun createFromFavoriteRoute_setsRouteGroupId() = runTest(main.dispatcher) {
        val route = TransitGroup(
            id = "route_commute",
            name = "上班通勤",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopId = "stop_1",
                    fromStopName = "小区北门",
                    toStopId = "stop_9",
                    toStopName = "软件园",
                    candidateLines = listOf(
                        CandidateLine(
                            lineId = "line_101",
                            lineName = "101路",
                            cityId = "034",
                            cityName = "上海",
                            endStopName = "软件园",
                            fromStopOrder = 2,
                            toStopOrder = 9
                        )
                    )
                )
            )
        )
        favoritesRepo.saveRoute(route)
        val vm = createViewModel()
        testScheduler.advanceUntilIdle()

        val target = vm.uiState.value.quickTargets.single()
        assertTrue(target is QuickReminderTarget.RouteGroup)

        vm.onEvent(
            RemindersEvent.CreateFromTarget(
                target = target,
                hour = 7,
                minute = 45,
                daysOfWeek = setOf(1, 2, 3, 4, 5),
                autoStartTracking = false,
                endHour = null,
                endMinute = null
            )
        )
        testScheduler.advanceUntilIdle()

        val saved = reminderRepo.reminders.value.single()
        assertEquals("route_commute", saved.routeGroupId)
        assertEquals("上班通勤", saved.lineName)
        assertEquals("小区北门", saved.targetStopName)
        assertEquals("软件园", saved.endStopName)
        assertFalse(saved.autoStartLiveTracking)
    }

    @Test
    fun findNextTrigger_handlesTomorrowAndWeekendWrapAndOneTime() {
        // 周五 20:00，只有工作日 07:50 的提醒 → 下周一 (dayOffset = 3, dow = 1)
        val fridayEvening = LocalDateTime(2026, 4, 10, 20, 0)
        val workdayReminder = sampleReminder("w", hour = 7, minute = 50, daysOfWeek = setOf(1, 2, 3, 4, 5))
        val wrapped = assertNotNull(findNextTrigger(listOf(workdayReminder), fridayEvening))
        assertEquals(3, wrapped.dayOffset)
        assertEquals(1, wrapped.triggerDayOfWeek)

        // 仅一次提醒：今天时间已过 → 明天触发
        val oneTimePast = sampleReminder("o", hour = 19, minute = 0, daysOfWeek = emptySet())
        val tomorrow = assertNotNull(findNextTrigger(listOf(oneTimePast), fridayEvening))
        assertEquals(1, tomorrow.dayOffset)
        assertEquals(6, tomorrow.triggerDayOfWeek)
        assertEquals(23 * 60, tomorrow.minutesUntil)
    }

    private fun sampleReminder(
        id: String,
        hour: Int,
        minute: Int,
        enabled: Boolean = true,
        lineName: String = "325路",
        daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5),
        autoStart: Boolean = false
    ) = ScheduledReminder(
        id = id,
        enabled = enabled,
        hour = hour,
        minute = minute,
        daysOfWeek = daysOfWeek,
        cityId = "034",
        cityName = "上海",
        lineId = "line_$id",
        lineName = lineName,
        direction = 0,
        endStopName = "人民广场",
        targetStopId = "stop_5",
        targetStopName = "南京东路",
        targetOrder = 5,
        autoStartLiveTracking = autoStart
    )
}

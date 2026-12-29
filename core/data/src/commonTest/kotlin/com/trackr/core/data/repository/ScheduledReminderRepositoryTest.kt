package com.trackr.core.data.repository

import com.trackr.core.data.local.ReminderStore
import com.trackr.core.domain.platform.ReminderAlarms
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.testing.FakeReminderAlarms
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

class ScheduledReminderRepositoryTest {
    private val reminder = ScheduledReminder(id = "r", hour = 8, minute = 0, cityId = "sh", cityName = "上海",
        lineId = "71", lineName = "71路", direction = 0, endStopName = "终点", targetStopId = "s3",
        targetStopName = "站3", targetOrder = 3, autoStartLiveTracking = true)
    private class Store : ReminderStore {
        var items = emptyList<ScheduledReminder>()
        var fail = false
        override suspend fun load() = items
        override suspend fun save(list: List<ScheduledReminder>) {
            if (fail) error("disk full")
            items = list
        }
    }
    @Test fun deniedPermissionDoesNotPersistOrSchedule() = runTest {
        val store = Store()
        val fake = FakeReminderAlarms()
        val alarms = object : ReminderAlarms by fake { override suspend fun requestPermission() = false }
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        assertFailsWith<IllegalStateException> { repo.saveReminder(reminder) }
        assertTrue(repo.reminders.value.isEmpty())
        assertTrue(store.items.isEmpty())
        assertTrue(fake.scheduled.isEmpty())
    }
    @Test fun storageFailureDoesNotPublishOrSchedule() = runTest {
        val store = Store().apply { fail = true }
        val alarms = FakeReminderAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        assertFailsWith<IllegalStateException> { repo.saveReminder(reminder) }
        assertTrue(repo.reminders.value.isEmpty())
        assertTrue(alarms.scheduled.isEmpty())
    }
    @Test fun notificationOnlyPlatformNormalizesAndReopens() = runTest {
        val store = Store()
        val alarms = object : ReminderAlarms by FakeReminderAlarms() { override val supportsAutoStart = false }
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        repo.saveReminder(reminder)
        assertFalse(repo.reminders.value.single().autoStartLiveTracking)
        val reopened = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        assertEquals(repo.reminders.value, reopened.reminders.value)
        repo.toggleReminder("r", false)
        assertFalse(repo.reminders.value.single().enabled)
        repo.deleteReminder("r")
        assertTrue(store.items.isEmpty())
    }
    @Test fun concurrentWritesAreNotLostAndNotificationLimitIsEnforced() = runTest {
        val store = Store()
        val alarms = object : ReminderAlarms by FakeReminderAlarms() { override val maxPendingRequests = 10 }
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        coroutineScope {
            launch { repo.saveReminder(reminder) }
            launch { repo.saveReminder(reminder.copy(id = "second")) }
        }
        assertEquals(2, repo.reminders.value.size)
        assertFailsWith<IllegalArgumentException> { repo.saveReminder(reminder.copy(id = "third")) }
        assertEquals(2, store.items.size)
    }

    private class ControllableAlarms(
        val delegate: FakeReminderAlarms = FakeReminderAlarms()
    ) : ReminderAlarms by delegate {
        var failScheduleForId: String? = null
        var failCancelForId: String? = null
        var scheduleCalls = 0
        var cancelCalls = 0

        override suspend fun scheduleAndAwait(reminder: ScheduledReminder) {
            scheduleCalls++
            if (failScheduleForId == reminder.id) {
                failScheduleForId = null
                error("schedule failed")
            }
            delegate.schedule(reminder)
        }

        override suspend fun cancelAndAwait(reminderId: String) {
            cancelCalls++
            if (failCancelForId == reminderId) {
                failCancelForId = null
                error("cancel failed")
            }
            delegate.cancel(reminderId)
        }
    }

    @Test fun saveNewReminder_whenScheduleFails_rollsBackStoreAndAlarms() = runTest {
        val store = Store()
        val alarms = ControllableAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        alarms.failScheduleForId = reminder.id

        assertFailsWith<IllegalStateException> { repo.saveReminder(reminder) }
        assertTrue(repo.reminders.value.isEmpty())
        assertTrue(store.items.isEmpty())
        assertTrue(alarms.delegate.scheduled.isEmpty())
    }

    @Test fun saveUpdateReminder_whenScheduleFails_rollsBackStoreAndRestoresOldAlarm() = runTest {
        val store = Store()
        val alarms = ControllableAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        repo.saveReminder(reminder)
        val originalTrigger = alarms.delegate.scheduled[reminder.id]
        val updated = reminder.copy(hour = 9, minute = 30)
        alarms.failScheduleForId = reminder.id

        assertFailsWith<IllegalStateException> { repo.saveReminder(updated) }
        assertEquals(listOf(reminder), repo.reminders.value)
        assertEquals(listOf(reminder), store.items)
        assertEquals(originalTrigger, alarms.delegate.scheduled[reminder.id])
    }

    @Test fun toggleEnable_whenScheduleFails_rollsBackStoreAndAlarms() = runTest {
        val disabled = reminder.copy(enabled = false)
        val store = Store().apply { items = listOf(disabled) }
        val alarms = ControllableAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        alarms.failScheduleForId = disabled.id

        assertFailsWith<IllegalStateException> { repo.toggleReminder(disabled.id, true) }
        assertEquals(listOf(disabled), repo.reminders.value)
        assertEquals(listOf(disabled), store.items)
        assertTrue(alarms.delegate.scheduled.isEmpty())
    }

    @Test fun toggleDisable_whenCancelFails_rollsBackStoreAndRestoresAlarm() = runTest {
        val store = Store()
        val alarms = ControllableAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        repo.saveReminder(reminder)
        val originalTrigger = alarms.delegate.scheduled[reminder.id]
        alarms.failCancelForId = reminder.id

        assertFailsWith<IllegalStateException> { repo.toggleReminder(reminder.id, false) }
        assertEquals(listOf(reminder), repo.reminders.value)
        assertEquals(listOf(reminder), store.items)
        assertEquals(originalTrigger, alarms.delegate.scheduled[reminder.id])
    }

    @Test fun deleteReminder_whenCancelFails_rollsBackStoreAndRestoresAlarm() = runTest {
        val store = Store()
        val alarms = ControllableAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        repo.saveReminder(reminder)
        val originalTrigger = alarms.delegate.scheduled[reminder.id]
        alarms.failCancelForId = reminder.id

        assertFailsWith<IllegalStateException> { repo.deleteReminder(reminder.id) }
        assertEquals(listOf(reminder), repo.reminders.value)
        assertEquals(listOf(reminder), store.items)
        assertEquals(originalTrigger, alarms.delegate.scheduled[reminder.id])
    }

    @Test fun removeRemindersForRoute_removesOnlyMatchingReminders_andRollsBackOnCancelFailure() = runTest {
        val routeA1 = reminder.copy(id = "ra1", routeGroupId = "route-a", hour = 7)
        val routeA2 = reminder.copy(id = "ra2", routeGroupId = "route-a", hour = 8)
        val routeB = reminder.copy(id = "rb1", routeGroupId = "route-b", hour = 9)
        val single = reminder.copy(id = "single", routeGroupId = null, hour = 10)
        val store = Store()
        val alarms = ControllableAlarms()
        val repo = DefaultScheduledReminderRepository.create(store, alarms, StandardTestDispatcher(testScheduler))
        listOf(routeA1, routeA2, routeB, single).forEach { repo.saveReminder(it) }

        // 第二条取消失败：整体回滚，route-a 的两条都恢复且闹钟重新排回
        alarms.failCancelForId = routeA2.id
        assertFailsWith<IllegalStateException> { repo.removeRemindersForRoute("route-a") }
        assertEquals(setOf("ra1", "ra2", "rb1", "single"), repo.reminders.value.map { it.id }.toSet())
        assertEquals(setOf("ra1", "ra2", "rb1", "single"), store.items.map { it.id }.toSet())
        assertEquals(setOf("ra1", "ra2", "rb1", "single"), alarms.delegate.scheduled.keys)

        // 不存在的路线返回 0
        assertEquals(0, repo.removeRemindersForRoute("missing"))

        // 正常删除 route-a 关联的两条提醒，保留其他提醒
        assertEquals(2, repo.removeRemindersForRoute("route-a"))
        assertEquals(listOf("rb1", "single"), repo.reminders.value.map { it.id })
        assertEquals(listOf("rb1", "single"), store.items.map { it.id })
        assertEquals(setOf("rb1", "single"), alarms.delegate.scheduled.keys)
    }
}

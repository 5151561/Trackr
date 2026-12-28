package com.trackr.core.data.repository

import com.trackr.core.data.local.ReminderStore
import com.trackr.core.domain.platform.ReminderAlarms
import com.trackr.core.model.ScheduledReminder
import com.trackr.data.repository.IScheduledReminderRepository
import com.trackr.data.repository.PreparedReminderRestore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shared persistence and scheduling. Publish only after a successful durable write. */
class DefaultScheduledReminderRepository private constructor(
    private val store: ReminderStore,
    private val alarms: ReminderAlarms,
    initial: List<ScheduledReminder>,
    private val ioDispatcher: CoroutineDispatcher
) : IScheduledReminderRepository {
    override val supportsAutoStart get() = alarms.supportsAutoStart
    /** 串行化所有读改写，避免 UI 与提醒接收器并发调用时丢失更新 */
    private val mutex = Mutex()

    private val _reminders = MutableStateFlow(initial)
    override val reminders: StateFlow<List<ScheduledReminder>> = _reminders.asStateFlow()

    private fun normalize(reminder: ScheduledReminder): ScheduledReminder = when {
        !supportsAutoStart -> reminder.copy(autoStartLiveTracking = false, endHour = null, endMinute = null)
        !reminder.autoStartLiveTracking -> reminder.copy(endHour = null, endMinute = null)
        else -> reminder
    }

    override suspend fun prepareRestore(
        expected: List<ScheduledReminder>,
        target: List<ScheduledReminder>,
    ): PreparedReminderRestore {
        val previous = expected.associateBy { it.id }
        val next = target.map(::normalize)
        validateLimit(next)
        if (next.any { it.enabled && previous[it.id] != it }) {
            check(alarms.requestPermission()) { "请在系统设置中允许通知后再恢复提醒" }
        }
        return PreparedReminderRestore {
            withContext(ioDispatcher) {
                mutex.withLock {
                    check(_reminders.value == expected) { "定时提醒已变化，请重新确认恢复" }
                    if (next == expected) return@withLock
                    // 写盘成功后必须完成调度或补偿，避免页面退出留下半套闹钟。
                    withContext(NonCancellable) {
                        store.save(next)
                        try {
                            syncAlarms(expected, next)
                        } catch (failure: Exception) {
                            try {
                                store.save(expected)
                            } catch (rollback: Exception) {
                                _reminders.value = next
                                throw IllegalStateException("新提醒已保存，但系统调度和回滚失败，请在定时页逐项检查并重新启用", rollback)
                            }
                            try {
                                syncAlarms(next, expected)
                            } catch (rollback: Exception) {
                                throw IllegalStateException("已还原旧提醒，但系统调度未完全恢复，请在定时页检查并重新启用", rollback)
                            }
                            throw IllegalStateException("系统调度失败，已还原旧提醒", failure)
                        }
                        _reminders.value = next
                    }
                }
            }
        }
    }

    /** 先释放系统请求配额，再排新增或改动的提醒。相同 ID 的重试不重复排。 */
    private suspend fun syncAlarms(before: List<ScheduledReminder>, after: List<ScheduledReminder>) {
        val old = before.associateBy { it.id }
        val new = after.associateBy { it.id }
        before.filter { it.enabled && new[it.id]?.enabled != true }.forEach { alarms.cancelAndAwait(it.id) }
        after.filter { it.enabled && old[it.id] != it }
            .sortedBy { it.requestCount() - (old[it.id]?.requestCount() ?: 0) }
            .forEach { alarms.scheduleAndAwait(it) }
    }

    override suspend fun saveReminder(reminder: ScheduledReminder) = withContext(ioDispatcher) {
        val reminder = normalize(reminder)
        mutex.withLock {
            if (reminder.enabled) check(alarms.requestPermission()) { "请在系统设置中允许通知后再保存提醒" }
            val current = _reminders.value.toMutableList()
            val index = current.indexOfFirst { it.id == reminder.id }
            if (index >= 0) {
                current[index] = reminder
            } else {
                current.add(reminder)
            }
            persistReminders(current)
            alarms.scheduleAndAwait(reminder)
        }
    }

    override suspend fun deleteReminder(id: String) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _reminders.value.filterNot { it.id == id }
            persistReminders(current)
            alarms.cancelAndAwait(id)
        }
    }

    override suspend fun toggleReminder(id: String, enabled: Boolean) = withContext(ioDispatcher) {
        mutex.withLock {
            if (enabled) check(alarms.requestPermission()) { "请在系统设置中允许通知后再开启提醒" }
            val current = _reminders.value.map { reminder ->
                if (reminder.id == id) reminder.copy(enabled = enabled) else reminder
            }
            persistReminders(current)
            val updated = current.find { it.id == id }
            if (updated != null) {
                if (enabled) {
                    alarms.scheduleAndAwait(updated)
                } else {
                    alarms.cancelAndAwait(id)
                }
            }
        }
    }

    override fun getReminderById(id: String): ScheduledReminder? {
        return _reminders.value.find { it.id == id }
    }

    private fun ScheduledReminder.requestCount(): Int = if (enabled) daysOfWeek.size.coerceAtLeast(1) else 0

    private fun validateLimit(list: List<ScheduledReminder>) {
        require(list.sumOf { it.requestCount() } <= alarms.maxPendingRequests) {
            "提醒数量超过系统上限，请减少重复日期或关闭部分提醒"
        }
    }

    private suspend fun persistReminders(list: List<ScheduledReminder>) {
        validateLimit(list)
        store.save(list)
        _reminders.value = list
    }

    companion object {
        suspend fun create(store: ReminderStore, alarms: ReminderAlarms,
            dispatcher: CoroutineDispatcher = Dispatchers.Default) =
            DefaultScheduledReminderRepository(store, alarms, store.load(), dispatcher)
    }
}

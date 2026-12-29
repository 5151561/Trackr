package com.trackr.data.repository

import com.trackr.core.model.ScheduledReminder
import kotlinx.coroutines.flow.StateFlow

/** 预检不写入数据。提交前仓库会再次核对原快照，防止覆盖同时发生的编辑。 */
fun interface PreparedReminderRestore {
    suspend fun commit()
}

/**
 * 定时提醒仓库接口
 */
interface IScheduledReminderRepository {
    val supportsAutoStart: Boolean get() = true
    /** Host has not implemented scheduling yet; UI must not report a successful reminder. */
    val unavailableReason: String? get() = null

    /**
     * 当前所有定时提醒列表流
     */
    val reminders: StateFlow<List<ScheduledReminder>>

    suspend fun prepareRestore(
        expected: List<ScheduledReminder>,
        target: List<ScheduledReminder>,
    ): PreparedReminderRestore

    /**
     * 新增或更新一条定时提醒
     */
    suspend fun saveReminder(reminder: ScheduledReminder)

    /**
     * 删除指定 ID 的定时提醒
     */
    suspend fun deleteReminder(id: String)

    /**
     * 切换指定提醒的启用状态
     */
    suspend fun toggleReminder(id: String, enabled: Boolean)

    /**
     * 删除指定路线关联的所有定时提醒，返回删除数量
     */
    suspend fun removeRemindersForRoute(routeId: String): Int = 0

    /**
     * 根据 ID 获取提醒对象
     */
    fun getReminderById(id: String): ScheduledReminder?
}

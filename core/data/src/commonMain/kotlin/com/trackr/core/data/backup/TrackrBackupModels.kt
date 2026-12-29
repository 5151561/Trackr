package com.trackr.core.data.backup

import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.TrackrBackup

/** 导出备份时的勾选范围 */
data class BackupExportOptions(
    val includeDataSource: Boolean = true,
    /** 是否保留数据源的访问令牌（token）；关闭时会清空所有 token 字段 */
    val includeTokens: Boolean = true,
    val includeFavorites: Boolean = true,
    val includeReminders: Boolean = true,
    val includePreferences: Boolean = true,
) {
    val hasAnySelected: Boolean
        get() = includeDataSource || includeFavorites || includeReminders || includePreferences
}

/** 恢复模式：覆盖当前数据，或与现有数据合并去重 */
enum class BackupRestoreMode {
    Replace,
    Merge,
}

/** 恢复备份时的勾选范围与模式 */
data class BackupRestoreOptions(
    val mode: BackupRestoreMode = BackupRestoreMode.Replace,
    val restoreDataSource: Boolean = true,
    val restoreFavorites: Boolean = true,
    val restoreReminders: Boolean = true,
    val restorePreferences: Boolean = true,
) {
    val hasAnySelected: Boolean
        get() = restoreDataSource || restoreFavorites || restoreReminders || restorePreferences
}

/** 解析备份 JSON 后给 UI 展示的预览摘要 */
data class BackupSummary(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val appVersion: String?,
    val hasDataSource: Boolean,
    val activeSourceLabel: String?,
    val savedRulesCount: Int,
    val sourceHosts: List<String>,
    val hasTokens: Boolean,
    val selectedCityName: String?,
    val hasFavorites: Boolean,
    val groupsCount: Int,
    val stopsCount: Int,
    val stationsCount: Int,
    val routesCount: Int,
    val hasReminders: Boolean,
    val remindersCount: Int,
    val hasPreferences: Boolean,
) {
    val totalFavoritesCount: Int get() = stopsCount + stationsCount + routesCount

    companion object {
        fun from(backup: TrackrBackup): BackupSummary {
            val source = backup.dataSource
            val hasSource = source != null && (source.isConfigured || source.ruleLibrary.isNotEmpty())
            val rules = source?.ruleLibrary.orEmpty()
            val activeLabel = when {
                source == null || !source.isConfigured -> null
                source.mode == CustomSourceMode.LOCAL_RULE ->
                    source.ruleName.ifBlank { "本地规则" }
                else -> source.normalizedBaseUrl.ifBlank { "自建服务" }
            }
            val hosts = buildSet {
                if (source != null) {
                    if (source.mode == CustomSourceMode.PROTOCOL_V1 && source.normalizedBaseUrl.isNotBlank()) {
                        add(source.normalizedBaseUrl)
                    }
                    addAll(source.approvedHosts)
                    rules.forEach { addAll(it.approvedHosts) }
                }
            }.sorted()
            val hasTokens = source != null && (source.token.isNotBlank() || rules.any { it.token.isNotBlank() })
            val fav = backup.favorites
            return BackupSummary(
                schemaVersion = backup.schemaVersion,
                exportedAtMillis = backup.exportedAtMillis,
                appVersion = backup.appVersion,
                hasDataSource = hasSource,
                activeSourceLabel = activeLabel,
                savedRulesCount = rules.size,
                sourceHosts = hosts,
                hasTokens = hasTokens,
                selectedCityName = backup.selectedCity?.cityName?.takeIf { it.isNotBlank() },
                hasFavorites = fav != null,
                groupsCount = fav?.groups?.size ?: 0,
                stopsCount = fav?.stops?.size ?: 0,
                stationsCount = fav?.stations?.size ?: 0,
                routesCount = fav?.routes?.size ?: 0,
                hasReminders = backup.reminders != null,
                remindersCount = backup.reminders?.size ?: 0,
                hasPreferences = backup.preferences != null || backup.selectedCity != null,
            )
        }
    }
}

sealed interface BackupParseResult {
    data class Success(
        val backup: TrackrBackup,
        val summary: BackupSummary,
    ) : BackupParseResult

    data class Error(val message: String) : BackupParseResult
}

/** 恢复前预计算的变更明细与拦截原因，与 [TrackrBackupService.restore] 共用校验与计数逻辑 */
data class BackupRestorePreview(
    val mode: BackupRestoreMode = BackupRestoreMode.Replace,
    val willRestoreDataSource: Boolean = false,
    val willRestoreCity: Boolean = false,
    val willRestoreFavorites: Boolean = false,
    val willRestoreReminders: Boolean = false,
    val willRestorePreferences: Boolean = false,
    val addedCount: Int = 0,
    val overwrittenCount: Int = 0,
    val skippedCount: Int = 0,
    val removedCount: Int = 0,
    val skippedOrphanedRemindersCount: Int = 0,
    val favoritesAddedCount: Int = 0,
    val favoritesOverwrittenCount: Int = 0,
    val favoritesSkippedCount: Int = 0,
    val favoritesRemovedCount: Int = 0,
    val remindersAddedCount: Int = 0,
    val remindersOverwrittenCount: Int = 0,
    val remindersSkippedCount: Int = 0,
    val remindersRemovedCount: Int = 0,
    val blockingError: String? = null,
) {
    val isBlocked: Boolean
        get() = blockingError != null

    val hasCollectionPreview: Boolean
        get() = willRestoreFavorites || willRestoreReminders
}

/** 恢复完成后返回给 UI 展示的结果摘要 */
data class BackupRestoreReport(
    val restoredDataSource: Boolean = false,
    val restoredCity: Boolean = false,
    val restoredGroupsCount: Int = 0,
    val restoredFavoritesCount: Int = 0,
    val restoredRemindersCount: Int = 0,
    val restoredPreferences: Boolean = false,
    val overwrittenCount: Int = 0,
    val skippedCount: Int = 0,
    val removedCount: Int = 0,
    val restoredFavorites: Boolean = false,
    val restoredReminders: Boolean = false,
    val skippedOrphanedRemindersCount: Int = 0,
) {
    val addedCount: Int
        get() = (restoredGroupsCount + restoredFavoritesCount + restoredRemindersCount - overwrittenCount).coerceAtLeast(0)

    val restoredCollections: Boolean
        get() = restoredFavorites || restoredReminders

    fun formatMessage(): String {
        val parts = buildList {
            if (restoredDataSource) add("数据源")
            if (restoredCollections) {
                val label = when {
                    restoredFavorites && restoredReminders -> "分组、收藏和提醒"
                    restoredFavorites -> "分组与收藏"
                    else -> "定时提醒"
                }
                val added = addedCount
                val removedSuffix = if (removedCount > 0) "，删除 $removedCount 项" else ""
                add("${label}共新增 $added 项，覆盖 $overwrittenCount 项，跳过 $skippedCount 项$removedSuffix")
            }
            if (restoredPreferences || restoredCity) add("偏好与城市")
        }
        val base = if (parts.isEmpty()) "备份已恢复" else "已恢复：${parts.joinToString("、")}"
        return if (skippedOrphanedRemindersCount > 0) {
            "${base}（已忽略 ${skippedOrphanedRemindersCount} 条失效路线提醒）"
        } else {
            base
        }
    }
}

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

/** 恢复完成后返回给 UI 展示的结果摘要 */
data class BackupRestoreReport(
    val restoredDataSource: Boolean = false,
    val restoredCity: Boolean = false,
    val restoredGroupsCount: Int = 0,
    val restoredFavoritesCount: Int = 0,
    val restoredRemindersCount: Int = 0,
    val restoredPreferences: Boolean = false,
) {
    fun formatMessage(): String {
        val parts = buildList {
            if (restoredDataSource) add("数据源")
            if (restoredGroupsCount > 0 || restoredFavoritesCount > 0) {
                add("${restoredGroupsCount} 个分组、${restoredFavoritesCount} 项收藏")
            }
            if (restoredRemindersCount > 0) add("${restoredRemindersCount} 个定时提醒")
            if (restoredPreferences || restoredCity) add("偏好与城市")
        }
        return if (parts.isEmpty()) "备份已恢复" else "已恢复：${parts.joinToString("、")}"
    }
}

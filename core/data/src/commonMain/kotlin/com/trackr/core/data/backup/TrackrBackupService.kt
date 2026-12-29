package com.trackr.core.data.backup

import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteItemRecord
import com.trackr.core.model.FavoriteItemType
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TrackrBackup
import com.trackr.core.model.TrackrFavoritesBackup
import com.trackr.core.model.TrackrPreferencesBackup
import com.trackr.core.model.TransitCity
import com.trackr.data.repository.IScheduledReminderRepository
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

/**
 * 备份导出与恢复协调器：读写数据源、收藏与分组、定时提醒、城市与偏好设置。
 */
class TrackrBackupService(
    private val settings: SettingsRepository,
    private val favorites: FavoritesRepository,
    private val reminders: IScheduledReminderRepository? = null,
    private val appVersion: String? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {

    /** 采集当前所有可备份项，按 [options] 组装成 [TrackrBackup] */
    fun createBackup(options: BackupExportOptions = BackupExportOptions()): TrackrBackup {
        val dataSource = if (options.includeDataSource) {
            val current = settings.customSource.value
            val normalized = current.copy(savedRules = current.ruleLibrary)
            if (normalized.isConfigured || normalized.savedRules.isNotEmpty()) {
                if (options.includeTokens) normalized else stripTokens(normalized)
            } else {
                null
            }
        } else {
            null
        }

        val favoritesBackup = if (options.includeFavorites) {
            val items = favorites.favoriteItems.value.map { item ->
                when (item) {
                    is FavoriteItem.Stop -> FavoriteItemRecord(
                        type = FavoriteItemType.STOP,
                        refId = item.stop.id,
                        groupId = item.groupId,
                        sortOrder = item.sortOrder,
                    )
                    is FavoriteItem.Route -> FavoriteItemRecord(
                        type = FavoriteItemType.ROUTE,
                        refId = item.route.id,
                        groupId = item.groupId,
                        sortOrder = item.sortOrder,
                    )
                    is FavoriteItem.Station -> FavoriteItemRecord(
                        type = FavoriteItemType.STATION,
                        refId = item.station.id,
                        groupId = item.groupId,
                        sortOrder = item.sortOrder,
                    )
                }
            }
            TrackrFavoritesBackup(
                groups = favorites.favoriteGroups.value,
                stops = favorites.favorites.value,
                stations = favorites.favoriteStations.value,
                routes = favorites.routes.value,
                items = items,
            )
        } else {
            null
        }

        val remindersBackup = if (options.includeReminders && reminders != null) {
            val validRouteIds = favorites.routes.value.mapTo(HashSet()) { it.id }
            reminders.reminders.value.filterNot { it.isRouteReminder && it.routeGroupId !in validRouteIds }
        } else {
            null
        }

        val selectedCity = if (options.includePreferences || dataSource != null) {
            if (settings.hasSavedCity.value) settings.selectedCity.value else null
        } else {
            null
        }

        val preferencesBackup = if (options.includePreferences) {
            TrackrPreferencesBackup(
                preferredTransitCodeProvider = settings.preferredTransitCodeProvider.value,
                showTransitCodeButton = settings.showTransitCodeButton.value,
                autoStopAfterBoarding = settings.autoStopAfterBoarding.value,
                voiceAlerts = settings.voiceAlerts.value,
                sortLinesByArrival = settings.sortLinesByArrival.value,
                favoritesCurrentCityOnly = settings.favoritesCurrentCityOnly.value,
                nearbyStopsCount = settings.nearbyStopsCount.value,
                isLiveNotificationEnabled = settings.isLiveNotificationEnabled.value,
                showOnLockScreen = settings.showOnLockScreen.value,
                alertThresholdStops = settings.alertThresholdStops.value,
                uiMode = settings.uiMode.value.name,
                railMode = settings.railMode.value.name,
                themeMode = settings.themeMode.value.name,
                themeColors = settings.themeColors.value,
                customColorThemes = settings.customColorThemes.value,
                uxProfile = settings.uxProfile.value,
            )
        } else {
            null
        }

        return TrackrBackup(
            format = TrackrBackup.FORMAT_ID,
            schemaVersion = TrackrBackup.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = now(),
            appVersion = appVersion,
            dataSource = dataSource,
            selectedCity = selectedCity,
            favorites = favoritesBackup,
            reminders = remindersBackup,
            preferences = preferencesBackup,
        )
    }

    /** 恢复前按当前本机数据与 [options] 预计算变更数量与拦截原因，不产生任何写入 */
    fun previewRestore(
        backup: TrackrBackup,
        options: BackupRestoreOptions = BackupRestoreOptions(),
    ): BackupRestorePreview = planRestore(backup, options).preview

    /** 按 [options] 将 [backup] 恢复到各仓库 */
    suspend fun restore(
        backup: TrackrBackup,
        options: BackupRestoreOptions = BackupRestoreOptions(),
    ): BackupRestoreReport {
        val plan = planRestore(backup, options)
        plan.preview.blockingError?.let { message ->
            when (plan.blockType) {
                RestoreBlockType.ILLEGAL_STATE -> throw IllegalStateException(message)
                RestoreBlockType.INVALID_ARGUMENT, null -> throw IllegalArgumentException(message)
            }
        }

        val replace = plan.replace
        val incomingFavs = plan.incomingFavs
        val incomingReminders = plan.incomingReminders
        val accepted = plan.acceptedReminders

        var restoredDataSource = false
        var restoredCity = false
        var restoredGroupsCount = 0
        var restoredFavoritesCount = 0
        var restoredRemindersCount = 0
        var restoredPreferences = false

        val reminderPlan = incomingReminders?.let {
            checkNotNull(reminders) { "当前平台不支持恢复定时提醒" }.prepareRestore(plan.currentReminders, plan.targetReminders)
        }
        var overwritten = 0
        var skipped = 0
        var removed = 0
        val completed = mutableListOf<String>()
        suspend fun step(name: String, action: suspend () -> Unit) {
            try {
                action()
                completed += name
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val done = if (completed.isEmpty()) "" else "已完成${completed.joinToString("、")}。"
                throw IllegalStateException("${done}${name}未完成（${error.message ?: "未知错误"}），请仅勾选未完成的项目重试", error)
            }
        }

        val targetSource = plan.targetDataSource
        if (targetSource != null) step("数据源") {
            settings.persistCustomSource(targetSource)
            restoredDataSource = true
        }

        if (incomingFavs != null) step("收藏与分组") {
            val counts = favorites.restoreFavorites(
                stops = incomingFavs.stops,
                routes = incomingFavs.routes,
                stations = incomingFavs.stations,
                groups = incomingFavs.groups,
                items = incomingFavs.items,
                replace = replace,
            )
            restoredGroupsCount = counts.groups
            restoredFavoritesCount = counts.favorites
            overwritten += counts.overwritten
            removed += counts.removed
            skipped += (incomingFavs.groups.size + incomingFavs.totalFavoritesCount - counts.groups - counts.favorites).coerceAtLeast(0)
        }

        if (reminderPlan != null) step("定时提醒") {
            val currentRoutes = favorites.routes.value.mapTo(HashSet()) { it.id }
            require(accepted.none { it.isRouteReminder && it.routeGroupId !in currentRoutes }) {
                "定时提醒引用的路线在恢复过程中已变化，请确认收藏路线后重试"
            }
            reminderPlan.commit()
            restoredRemindersCount = accepted.size
            overwritten += plan.preview.remindersOverwrittenCount
            removed += plan.preview.remindersRemovedCount
            skipped += plan.preview.remindersSkippedCount
        }

        // 4. 城市（恢复数据源或偏好时一并恢复，合并模式下仅当本机尚未选过城市时才覆盖）
        val city = plan.targetCity
        if (city != null) step("城市") {
            settings.persistCity(city)
            restoredCity = true
        }

        // 5. 偏好设置与自定义配色
        val incomingPrefs = plan.targetPreferences
        if (incomingPrefs != null) step("偏好设置") {
            settings.restorePreferences(incomingPrefs)
            restoredPreferences = true
        }

        return BackupRestoreReport(
            restoredDataSource = restoredDataSource,
            restoredCity = restoredCity,
            restoredGroupsCount = restoredGroupsCount,
            restoredFavoritesCount = restoredFavoritesCount,
            restoredRemindersCount = restoredRemindersCount,
            restoredPreferences = restoredPreferences,
            overwrittenCount = overwritten,
            skippedCount = skipped,
            removedCount = removed,
            restoredFavorites = incomingFavs != null,
            restoredReminders = incomingReminders != null,
            skippedOrphanedRemindersCount = plan.preview.skippedOrphanedRemindersCount,
        )
    }

    private enum class RestoreBlockType {
        INVALID_ARGUMENT,
        ILLEGAL_STATE,
    }

    private data class CollectionCounts(
        val added: Int = 0,
        val overwritten: Int = 0,
        val skipped: Int = 0,
        val removed: Int = 0,
    )

    private data class RestorePlan(
        val replace: Boolean,
        val targetDataSource: CustomSourceConfig?,
        val targetCity: TransitCity?,
        val targetPreferences: TrackrPreferencesBackup?,
        val incomingFavs: TrackrFavoritesBackup?,
        val incomingReminders: List<ScheduledReminder>?,
        val currentReminders: List<ScheduledReminder>,
        val acceptedReminders: List<ScheduledReminder>,
        val targetReminders: List<ScheduledReminder>,
        val preview: BackupRestorePreview,
        val blockType: RestoreBlockType?,
    )

    private fun planRestore(
        backup: TrackrBackup,
        options: BackupRestoreOptions,
    ): RestorePlan {
        val replace = options.mode == BackupRestoreMode.Replace
        val incomingFavs = backup.favorites.takeIf { options.restoreFavorites }
        val incomingReminders = backup.reminders.takeIf { options.restoreReminders }

        val current = reminders?.reminders?.value.orEmpty()
        val existingIds = current.mapTo(HashSet()) { it.id }
        val replacingRoutes = replace && incomingFavs != null
        val currentLocalRouteIds = favorites.routes.value.mapTo(HashSet()) { it.id }
        val backupRouteIds = backup.favorites?.routes.orEmpty().mapTo(HashSet()) { it.id }
        val postRestoreRoutes = buildSet {
            if (!replacingRoutes) addAll(currentLocalRouteIds)
            incomingFavs?.routes?.forEach { add(it.id) }
        }

        val uniqueReminders = incomingReminders.orEmpty().distinctBy { it.id }
        val reminderCandidates = if (replace) uniqueReminders else uniqueReminders.filterNot { it.id in existingIds }
        val missingRoutes: List<ScheduledReminder>
        val accepted: List<ScheduledReminder>
        if (incomingReminders != null) {
            val (missing, valid) = reminderCandidates.partition {
                it.isRouteReminder && it.routeGroupId !in postRestoreRoutes
            }
            missingRoutes = missing
            accepted = valid
        } else {
            missingRoutes = emptyList()
            accepted = emptyList()
        }
        val skippedOrphanedRemindersCount = missingRoutes.size
        val targetReminders = if (replace && incomingReminders != null) accepted else current + accepted

        var blockingError: String? = null
        var blockType: RestoreBlockType? = null
        when {
            incomingReminders != null &&
                !options.restoreFavorites &&
                missingRoutes.any { it.routeGroupId in backupRouteIds } -> {
                blockingError = "定时提醒引用了恢复后不存在的路线，请同时恢复对应收藏，或先处理关联提醒"
                blockType = RestoreBlockType.INVALID_ARGUMENT
            }
            replace &&
                incomingReminders != null &&
                incomingReminders.isNotEmpty() &&
                accepted.isEmpty() -> {
                blockingError = "备份中的 ${missingRoutes.size} 条定时提醒均引用了本机不存在的路线，无法直接覆盖现有提醒；请同时恢复对应收藏、改用合并模式或取消勾选定时提醒"
                blockType = RestoreBlockType.INVALID_ARGUMENT
            }
            replacingRoutes &&
                incomingReminders == null &&
                current.any {
                    it.isRouteReminder &&
                        it.routeGroupId in currentLocalRouteIds &&
                        it.routeGroupId !in postRestoreRoutes
                } -> {
                blockingError = "定时提醒引用了恢复后不存在的路线，请同时恢复对应收藏，或先处理关联提醒"
                blockType = RestoreBlockType.INVALID_ARGUMENT
            }
            incomingReminders != null && accepted.any { !isValidReminder(it) } -> {
                blockingError = "备份含无效的提醒编号、时间或重复日期"
                blockType = RestoreBlockType.INVALID_ARGUMENT
            }
            incomingReminders != null && reminders == null -> {
                blockingError = "当前平台不支持恢复定时提醒"
                blockType = RestoreBlockType.ILLEGAL_STATE
            }
        }

        val favCounts = computeFavoritesCounts(incomingFavs, replace)
        val reminderCounts = computeRemindersCounts(
            incomingReminders = incomingReminders,
            existingIds = existingIds,
            accepted = accepted,
            replace = replace,
        )

        val incomingSource = backup.dataSource
        val targetSource = if (options.restoreDataSource && incomingSource != null &&
            (incomingSource.isConfigured || incomingSource.ruleLibrary.isNotEmpty())) {
            val candidateSource = if (replace) {
                incomingSource.copy(savedRules = incomingSource.ruleLibrary)
            } else {
                mergeDataSource(current = settings.customSource.value, incoming = incomingSource)
            }
            candidateSource.takeIf { it != settings.customSource.value }
        } else {
            null
        }
        val targetCity = backup.selectedCity?.takeIf {
            (options.restorePreferences || options.restoreDataSource) &&
                (replace || !settings.hasSavedCity.value)
        }
        val targetPreferences = backup.preferences?.takeIf { options.restorePreferences }

        val preview = BackupRestorePreview(
            mode = options.mode,
            willRestoreDataSource = targetSource != null,
            willRestoreCity = targetCity != null,
            willRestoreFavorites = incomingFavs != null,
            willRestoreReminders = incomingReminders != null,
            willRestorePreferences = targetPreferences != null,
            addedCount = favCounts.added + reminderCounts.added,
            overwrittenCount = favCounts.overwritten + reminderCounts.overwritten,
            skippedCount = favCounts.skipped + reminderCounts.skipped,
            removedCount = favCounts.removed + reminderCounts.removed,
            skippedOrphanedRemindersCount = skippedOrphanedRemindersCount,
            favoritesAddedCount = favCounts.added,
            favoritesOverwrittenCount = favCounts.overwritten,
            favoritesSkippedCount = favCounts.skipped,
            favoritesRemovedCount = favCounts.removed,
            remindersAddedCount = reminderCounts.added,
            remindersOverwrittenCount = reminderCounts.overwritten,
            remindersSkippedCount = reminderCounts.skipped,
            remindersRemovedCount = reminderCounts.removed,
            blockingError = blockingError,
        )

        return RestorePlan(
            replace = replace,
            targetDataSource = targetSource,
            targetCity = targetCity,
            targetPreferences = targetPreferences,
            incomingFavs = incomingFavs,
            incomingReminders = incomingReminders,
            currentReminders = current,
            acceptedReminders = accepted,
            targetReminders = targetReminders,
            preview = preview,
            blockType = blockType,
        )
    }

    private fun computeFavoritesCounts(
        incomingFavs: TrackrFavoritesBackup?,
        replace: Boolean,
    ): CollectionCounts {
        if (incomingFavs == null) return CollectionCounts()
        val previousGroupIds = favorites.favoriteGroups.value.mapTo(HashSet()) { it.id }
        val previousItemKeys = favorites.favoriteItems.value.mapTo(HashSet()) { it.key }
        val uniqueGroupIds = incomingFavs.groups.mapTo(HashSet()) { it.id }
        val uniqueItemKeys = buildSet {
            incomingFavs.stops.forEach { add(FavoriteItem.stopKey(it.id)) }
            incomingFavs.stations.forEach { add(FavoriteItem.stationKey(it.id)) }
            incomingFavs.routes.forEach { add(FavoriteItem.routeKey(it.id)) }
        }
        val addedGroups = uniqueGroupIds.count { it !in previousGroupIds }
        val addedItems = uniqueItemKeys.count { it !in previousItemKeys }
        val added = addedGroups + addedItems
        val totalIncoming = incomingFavs.groups.size + incomingFavs.totalFavoritesCount
        return if (replace) {
            val restoredTotal = uniqueGroupIds.size + uniqueItemKeys.size
            val overwritten = restoredTotal - added
            val removed = previousGroupIds.count { it !in uniqueGroupIds } +
                previousItemKeys.count { it !in uniqueItemKeys }
            val skipped = (totalIncoming - restoredTotal).coerceAtLeast(0)
            CollectionCounts(
                added = added,
                overwritten = overwritten,
                skipped = skipped,
                removed = removed,
            )
        } else {
            val skipped = (totalIncoming - added).coerceAtLeast(0)
            CollectionCounts(
                added = added,
                overwritten = 0,
                skipped = skipped,
                removed = 0,
            )
        }
    }

    private fun computeRemindersCounts(
        incomingReminders: List<ScheduledReminder>?,
        existingIds: Set<String>,
        accepted: List<ScheduledReminder>,
        replace: Boolean,
    ): CollectionCounts {
        if (incomingReminders == null) return CollectionCounts()
        val overwritten = accepted.count { it.id in existingIds }
        val added = (accepted.size - overwritten).coerceAtLeast(0)
        val removed = if (replace) {
            val acceptedIds = accepted.mapTo(HashSet()) { it.id }
            existingIds.count { it !in acceptedIds }
        } else {
            0
        }
        val skipped = (incomingReminders.size - accepted.size).coerceAtLeast(0)
        return CollectionCounts(
            added = added,
            overwritten = overwritten,
            skipped = skipped,
            removed = removed,
        )
    }

    private fun isValidReminder(reminder: ScheduledReminder): Boolean =
        reminder.id.isNotBlank() &&
            reminder.hour in 0..23 &&
            reminder.minute in 0..59 &&
            reminder.daysOfWeek.all { it in 1..7 } &&
            ((reminder.endHour == null && reminder.endMinute == null) ||
                (reminder.endHour in 0..23 && reminder.endMinute in 0..59))

    private fun stripTokens(config: CustomSourceConfig): CustomSourceConfig = config.copy(
        token = "",
        savedRules = config.ruleLibrary.map { it.copy(token = "") },
    )

    private fun mergeDataSource(
        current: CustomSourceConfig,
        incoming: CustomSourceConfig,
    ): CustomSourceConfig {
        val currentRules = current.ruleLibrary
        val existingDigests = currentRules.mapTo(HashSet()) { it.ruleDigest }
        val mergedRules = (currentRules + incoming.ruleLibrary.filterNot { it.ruleDigest in existingDigests })
            .take(CustomSourceConfig.MAX_SAVED_RULES)
        return if (!current.isConfigured && incoming.isConfigured) {
            incoming.copy(savedRules = mergedRules)
        } else {
            current.copy(savedRules = mergedRules)
        }
    }
}

package com.trackr.core.data.backup

import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteItemRecord
import com.trackr.core.model.FavoriteItemType
import com.trackr.core.model.TrackrBackup
import com.trackr.core.model.TrackrFavoritesBackup
import com.trackr.core.model.TrackrPreferencesBackup
import com.trackr.data.repository.IScheduledReminderRepository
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

    /** 按 [options] 将 [backup] 恢复到各仓库 */
    suspend fun restore(
        backup: TrackrBackup,
        options: BackupRestoreOptions = BackupRestoreOptions(),
    ): BackupRestoreReport {
        val replace = options.mode == BackupRestoreMode.Replace
        var restoredDataSource = false
        var restoredCity = false
        var restoredGroupsCount = 0
        var restoredFavoritesCount = 0
        var restoredRemindersCount = 0
        var restoredPreferences = false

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
        val unique = incomingReminders.orEmpty().distinctBy { it.id }
        val candidates = if (replace) unique else unique.filterNot { it.id in existingIds }
        var skippedOrphanedRemindersCount = 0
        val accepted = if (incomingReminders != null) {
            val (missingRoutes, validCandidates) = candidates.partition {
                it.isRouteReminder && it.routeGroupId !in postRestoreRoutes
            }
            if (!options.restoreFavorites && missingRoutes.any { it.routeGroupId in backupRouteIds }) {
                throw IllegalArgumentException("定时提醒引用了恢复后不存在的路线，请同时恢复对应收藏，或先处理关联提醒")
            }
            skippedOrphanedRemindersCount = missingRoutes.size
            validCandidates
        } else {
            emptyList()
        }
        val target = if (replace && incomingReminders != null) accepted else current + accepted
        if (replacingRoutes && incomingReminders == null) {
            require(
                current.none {
                    it.isRouteReminder &&
                        it.routeGroupId in currentLocalRouteIds &&
                        it.routeGroupId !in postRestoreRoutes
                }
            ) {
                "定时提醒引用了恢复后不存在的路线，请同时恢复对应收藏，或先处理关联提醒"
            }
        }
        if (incomingReminders != null) {
            require(accepted.all { reminder ->
                reminder.id.isNotBlank() && reminder.hour in 0..23 && reminder.minute in 0..59 &&
                    reminder.daysOfWeek.all { it in 1..7 } &&
                    ((reminder.endHour == null && reminder.endMinute == null) ||
                        (reminder.endHour in 0..23 && reminder.endMinute in 0..59))
            }) { "备份含无效的提醒编号、时间或重复日期" }
        }
        val reminderPlan = incomingReminders?.let {
            checkNotNull(reminders) { "当前平台不支持恢复定时提醒" }.prepareRestore(current, target)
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

        val incomingSource = backup.dataSource
        if (options.restoreDataSource && incomingSource != null &&
            (incomingSource.isConfigured || incomingSource.ruleLibrary.isNotEmpty())) {
            val targetSource = if (replace) incomingSource.copy(savedRules = incomingSource.ruleLibrary)
                else mergeDataSource(current = settings.customSource.value, incoming = incomingSource)
            if (targetSource != settings.customSource.value) step("数据源") {
                settings.persistCustomSource(targetSource)
                restoredDataSource = true
            }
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
            overwritten += accepted.count { it.id in existingIds }
            if (replace) {
                val acceptedIds = accepted.mapTo(HashSet()) { it.id }
                removed += existingIds.count { it !in acceptedIds }
            }
            skipped += (incomingReminders.size - accepted.size).coerceAtLeast(0)
        }

        // 4. 城市（恢复数据源或偏好时一并恢复，合并模式下仅当本机尚未选过城市时才覆盖）
        val city = backup.selectedCity
        if (city != null && (options.restorePreferences || options.restoreDataSource)) {
            if (replace || !settings.hasSavedCity.value) step("城市") {
                settings.persistCity(city)
                restoredCity = true
            }
        }

        // 5. 偏好设置与自定义配色
        val incomingPrefs = backup.preferences
        if (options.restorePreferences && incomingPrefs != null) step("偏好设置") {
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
            skippedOrphanedRemindersCount = skippedOrphanedRemindersCount,
        )
    }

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

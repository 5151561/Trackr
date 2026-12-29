package com.trackr.ui.screens.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.backup.BackupExportOptions
import com.trackr.core.data.backup.BackupParseResult
import com.trackr.core.data.backup.BackupRestoreMode
import com.trackr.core.data.backup.BackupRestoreOptions
import com.trackr.core.data.backup.BackupRestorePreview
import com.trackr.core.data.backup.TrackrBackupCodec
import com.trackr.core.data.backup.TrackrBackupService
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.data.repository.IScheduledReminderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BackupTab { Export, Restore }

/** 当前本机可备份数据的实时计数摘要 */
data class LocalDataSnapshotSummary(
    val activeSourceLabel: String? = null,
    val savedRulesCount: Int = 0,
    val hasTokens: Boolean = false,
    val cityName: String? = null,
    val groupsCount: Int = 0,
    val stopsCount: Int = 0,
    val stationsCount: Int = 0,
    val routesCount: Int = 0,
    val remindersCount: Int = 0,
    val routeRemindersCount: Int = 0,
) {
    val hasDataSource: Boolean get() = activeSourceLabel != null || savedRulesCount > 0
    val totalFavoritesCount: Int get() = stopsCount + stationsCount + routesCount
}

data class BackupUiState(
    val tab: BackupTab = BackupTab.Export,
    val localSummary: LocalDataSnapshotSummary = LocalDataSnapshotSummary(),
    val exportOptions: BackupExportOptions = BackupExportOptions(),
    val importJson: String = "",
    val importFileName: String? = null,
    val importFileError: String? = null,
    val parsedBackup: BackupParseResult? = null,
    val restoreOptions: BackupRestoreOptions = BackupRestoreOptions(),
    val restorePreview: BackupRestorePreview? = null,
    val restoring: Boolean = false,
    val userMessages: List<UserMessage> = emptyList(),
) {
    val canExport: Boolean get() = exportOptions.hasAnySelected

    val showRouteReminderExportWarning: Boolean
        get() = exportOptions.includeReminders &&
            !exportOptions.includeFavorites &&
            localSummary.routeRemindersCount > 0

    val canRestore: Boolean
        get() {
            val success = parsedBackup as? BackupParseResult.Success ?: return false
            if (restoring) return false
            if (restorePreview?.blockingError != null) return false
            val s = success.summary
            val opts = restoreOptions
            return (opts.restoreDataSource && s.hasDataSource) ||
                (opts.restoreFavorites && s.hasFavorites) ||
                (opts.restoreReminders && s.hasReminders) ||
                (opts.restorePreferences && s.hasPreferences)
        }
}

sealed interface BackupEvent {
    data object Back : BackupEvent
    data class SelectTab(val tab: BackupTab) : BackupEvent

    // 导出选项
    data class SetExportDataSource(val include: Boolean) : BackupEvent
    data class SetExportTokens(val include: Boolean) : BackupEvent
    data class SetExportFavorites(val include: Boolean) : BackupEvent
    data class SetExportReminders(val include: Boolean) : BackupEvent
    data class SetExportPreferences(val include: Boolean) : BackupEvent
    data object ExportToFile : BackupEvent
    data object CopyExportJson : BackupEvent
    data class ExportSaved(val displayName: String?) : BackupEvent
    data class ExportFailed(val message: String) : BackupEvent
    data object ExportCopied : BackupEvent

    // 导入 / 恢复
    data object PickFile : BackupEvent
    data class FileLoaded(val text: String, val displayName: String?) : BackupEvent
    data class FileFailed(val message: String) : BackupEvent
    data class EditImportJson(val text: String) : BackupEvent
    data class SetRestoreMode(val mode: BackupRestoreMode) : BackupEvent
    data class SetRestoreDataSource(val include: Boolean) : BackupEvent
    data class SetRestoreFavorites(val include: Boolean) : BackupEvent
    data class SetRestoreReminders(val include: Boolean) : BackupEvent
    data class SetRestorePreferences(val include: Boolean) : BackupEvent
    data object ConfirmRestore : BackupEvent

    data class MessageShown(val id: Long) : BackupEvent
}

private data class BackupDraft(
    val tab: BackupTab = BackupTab.Export,
    val exportOptions: BackupExportOptions = BackupExportOptions(),
    val importJson: String = "",
    val importFileName: String? = null,
    val importFileError: String? = null,
    val parsedBackup: BackupParseResult? = null,
    val restoreOptions: BackupRestoreOptions = BackupRestoreOptions(),
    val restoring: Boolean = false,
    val messages: List<UserMessage> = emptyList(),
)

class BackupViewModel(
    private val settings: SettingsRepository,
    private val favorites: FavoritesRepository,
    private val backupService: TrackrBackupService,
    private val reminders: IScheduledReminderRepository? = null,
) : ViewModel() {

    private val draft = MutableStateFlow(BackupDraft())

    private val favoritesSnapshotFlow = combine(
        favorites.favoriteGroups,
        favorites.favorites,
        favorites.favoriteStations,
        favorites.routes,
        favorites.favoriteItems,
    ) { groups, stops, stations, routes, items ->
        FavoritesSnapshot(
            groups = groups.size,
            stops = stops.size,
            stations = stations.size,
            routes = routes.size,
            groupIds = groups.map { it.id },
            itemKeys = items.map { it.key },
            routeIds = routes.map { it.id },
        )
    }

    private val localStateFlow = combine(
        settings.customSource,
        settings.selectedCity,
        settings.hasSavedCity,
        favoritesSnapshotFlow,
        reminders?.reminders ?: flowOf(emptyList()),
    ) { source, city, hasCity, favSnapshot, reminderList ->
        LocalState(
            summary = buildLocalSummary(
                source = source,
                cityName = city.cityName.takeIf { hasCity },
                favSnapshot = favSnapshot,
                remindersCount = reminderList.size,
                routeRemindersCount = reminderList.count { it.isRouteReminder },
            ),
            favoritesSnapshot = favSnapshot,
            reminderKeys = reminderList.map { it.id to it.routeGroupId },
        )
    }

    val uiState: StateFlow<BackupUiState> = combine(
        draft,
        localStateFlow,
    ) { d, local ->
        val restorePreview = (d.parsedBackup as? BackupParseResult.Success)?.let { success ->
            backupService.previewRestore(success.backup, d.restoreOptions)
        }
        BackupUiState(
            tab = d.tab,
            localSummary = local.summary,
            exportOptions = d.exportOptions,
            importJson = d.importJson,
            importFileName = d.importFileName,
            importFileError = d.importFileError,
            parsedBackup = d.parsedBackup,
            restoreOptions = d.restoreOptions,
            restorePreview = restorePreview,
            restoring = d.restoring,
            userMessages = d.messages,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BackupUiState(
            localSummary = buildLocalSummary(
                source = settings.customSource.value,
                cityName = settings.selectedCity.value.cityName.takeIf { settings.hasSavedCity.value },
                favSnapshot = FavoritesSnapshot(
                    groups = favorites.favoriteGroups.value.size,
                    stops = favorites.favorites.value.size,
                    stations = favorites.favoriteStations.value.size,
                    routes = favorites.routes.value.size,
                    groupIds = favorites.favoriteGroups.value.map { it.id },
                    itemKeys = favorites.favoriteItems.value.map { it.key },
                    routeIds = favorites.routes.value.map { it.id },
                ),
                remindersCount = reminders?.reminders?.value?.size ?: 0,
                routeRemindersCount = reminders?.reminders?.value?.count { it.isRouteReminder } ?: 0,
            ),
        ),
    )

    /** 按当前勾选范围即时序列化导出 JSON（避免放入 UiState 引发无谓重组） */
    fun buildExportJson(): String {
        val backup = backupService.createBackup(draft.value.exportOptions)
        return TrackrBackupCodec.encode(backup)
    }

    fun suggestedExportFileName(): String = "trackr-backup.json"

    fun onEvent(event: BackupEvent) {
        when (event) {
            BackupEvent.Back,
            BackupEvent.ExportToFile,
            BackupEvent.CopyExportJson,
            BackupEvent.PickFile -> Unit

            is BackupEvent.SelectTab -> draft.update { it.copy(tab = event.tab) }

            is BackupEvent.SetExportDataSource -> draft.update {
                it.copy(exportOptions = it.exportOptions.copy(includeDataSource = event.include))
            }
            is BackupEvent.SetExportTokens -> draft.update {
                it.copy(exportOptions = it.exportOptions.copy(includeTokens = event.include))
            }
            is BackupEvent.SetExportFavorites -> draft.update {
                it.copy(exportOptions = it.exportOptions.copy(includeFavorites = event.include))
            }
            is BackupEvent.SetExportReminders -> draft.update {
                it.copy(exportOptions = it.exportOptions.copy(includeReminders = event.include))
            }
            is BackupEvent.SetExportPreferences -> draft.update {
                it.copy(exportOptions = it.exportOptions.copy(includePreferences = event.include))
            }

            is BackupEvent.ExportSaved -> postMessage("已保存备份：${event.displayName ?: "trackr-backup.json"}")
            is BackupEvent.ExportFailed -> postMessage(event.message)
            BackupEvent.ExportCopied -> postMessage("已复制备份 JSON 到剪贴板")

            is BackupEvent.FileLoaded -> {
                val parsed = TrackrBackupCodec.parse(event.text)
                draft.update {
                    it.copy(
                        importJson = event.text,
                        importFileName = event.displayName,
                        importFileError = null,
                        parsedBackup = parsed,
                        restoreOptions = defaultRestoreOptions(parsed, it.restoreOptions.mode),
                    )
                }
            }
            is BackupEvent.FileFailed -> draft.update {
                it.copy(
                    importJson = "",
                    importFileName = null,
                    importFileError = event.message,
                    parsedBackup = null,
                )
            }
            is BackupEvent.EditImportJson -> {
                val parsed = if (event.text.isBlank()) null else TrackrBackupCodec.parse(event.text)
                draft.update {
                    it.copy(
                        importJson = event.text,
                        importFileName = null,
                        importFileError = null,
                        parsedBackup = parsed,
                        restoreOptions = defaultRestoreOptions(parsed, it.restoreOptions.mode),
                    )
                }
            }

            is BackupEvent.SetRestoreMode -> draft.update {
                it.copy(restoreOptions = it.restoreOptions.copy(mode = event.mode))
            }
            is BackupEvent.SetRestoreDataSource -> draft.update {
                it.copy(restoreOptions = it.restoreOptions.copy(restoreDataSource = event.include))
            }
            is BackupEvent.SetRestoreFavorites -> draft.update {
                it.copy(restoreOptions = it.restoreOptions.copy(restoreFavorites = event.include))
            }
            is BackupEvent.SetRestoreReminders -> draft.update {
                it.copy(restoreOptions = it.restoreOptions.copy(restoreReminders = event.include))
            }
            is BackupEvent.SetRestorePreferences -> draft.update {
                it.copy(restoreOptions = it.restoreOptions.copy(restorePreferences = event.include))
            }

            BackupEvent.ConfirmRestore -> executeRestore()

            is BackupEvent.MessageShown -> draft.update {
                it.copy(messages = it.messages.filterNot { m -> m.id == event.id })
            }
        }
    }

    private fun executeRestore() {
        val parsed = draft.value.parsedBackup as? BackupParseResult.Success ?: return
        if (draft.value.restoring) return
        val options = draft.value.restoreOptions
        draft.update { it.copy(restoring = true) }
        viewModelScope.launch {
            suspendRunCatching {
                backupService.restore(parsed.backup, options)
            }.onSuccess { report ->
                draft.update {
                    it.copy(
                        restoring = false,
                        messages = it.messages.plusMessage(report.formatMessage()),
                    )
                }
            }.onFailure { e ->
                draft.update {
                    it.copy(
                        restoring = false,
                        messages = it.messages.plusMessage("恢复失败：${e.message ?: "未知错误"}"),
                    )
                }
            }
        }
    }

    private fun postMessage(text: String) {
        draft.update { it.copy(messages = it.messages.plusMessage(text)) }
    }

    private fun defaultRestoreOptions(
        parsed: BackupParseResult?,
        currentMode: BackupRestoreMode,
    ): BackupRestoreOptions {
        val summary = (parsed as? BackupParseResult.Success)?.summary
            ?: return BackupRestoreOptions(mode = currentMode)
        return BackupRestoreOptions(
            mode = currentMode,
            restoreDataSource = summary.hasDataSource,
            restoreFavorites = summary.hasFavorites,
            restoreReminders = summary.hasReminders,
            restorePreferences = summary.hasPreferences,
        )
    }

    private data class FavoritesSnapshot(
        val groups: Int,
        val stops: Int,
        val stations: Int,
        val routes: Int,
        val groupIds: List<String>,
        val itemKeys: List<String>,
        val routeIds: List<String>,
    )

    private data class LocalState(
        val summary: LocalDataSnapshotSummary,
        val favoritesSnapshot: FavoritesSnapshot,
        val reminderKeys: List<Pair<String, String?>>,
    )

    private fun buildLocalSummary(
        source: CustomSourceConfig,
        cityName: String?,
        favSnapshot: FavoritesSnapshot,
        remindersCount: Int,
        routeRemindersCount: Int,
    ): LocalDataSnapshotSummary {
        val rules = source.ruleLibrary
        val activeLabel = when {
            !source.isConfigured -> null
            source.mode == CustomSourceMode.LOCAL_RULE -> source.ruleName.ifBlank { "本地规则" }
            else -> source.normalizedBaseUrl.ifBlank { "自建服务" }
        }
        val hasTokens = source.token.isNotBlank() || rules.any { it.token.isNotBlank() }
        return LocalDataSnapshotSummary(
            activeSourceLabel = activeLabel,
            savedRulesCount = rules.size,
            hasTokens = hasTokens,
            cityName = cityName,
            groupsCount = favSnapshot.groups,
            stopsCount = favSnapshot.stops,
            stationsCount = favSnapshot.stations,
            routesCount = favSnapshot.routes,
            remindersCount = remindersCount,
            routeRemindersCount = routeRemindersCount,
        )
    }
}

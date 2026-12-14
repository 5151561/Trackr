@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package com.trackr.ui.screens.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.theme.CustomColorThemeCodec
import com.trackr.core.data.theme.ThemeJsonImportResult
import com.trackr.core.model.CustomColorThemeLibrary
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.ThemeColors
import com.trackr.core.network.provider.rule.RuleUrlFetchResult
import com.trackr.core.network.provider.rule.RuleUrlFetcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

enum class ThemeIoTab { Import, Export }
enum class ThemeExportFormat { TrackrV1, MaterialThemeBuilder }

data class ThemeJsonIoUiState(
    val tab: ThemeIoTab = ThemeIoTab.Import,
    val urlFetchSupported: Boolean = false,
    val urlInput: String = "",
    val fetchingUrl: Boolean = false,
    val urlError: String? = null,
    val importJson: String = "",
    val fileName: String? = null,
    val fileError: String? = null,
    val customNameOverride: String = "",
    val parsedImport: ThemeJsonImportResult? = null,
    val library: CustomColorThemeLibrary = CustomColorThemeLibrary(),
    val themeColors: ThemeColors = ThemeColors(),
    val selectedExportThemeId: String? = null,
    val exportFormat: ThemeExportFormat = ThemeExportFormat.TrackrV1,
    val exportFullTokens: Boolean = false,
    val closed: Boolean = false,
    val userMessages: List<UserMessage> = emptyList(),
) {
    val isLibraryFull: Boolean get() = library.themes.size >= CustomColorThemeLibrary.MAX_SAVED_THEMES
    val canFetchUrl: Boolean get() = urlFetchSupported && !fetchingUrl && urlInput.isNotBlank()
    val canImportSave: Boolean get() = parsedImport is ThemeJsonImportResult.Success && !isLibraryFull && !closed
    val exportTheme: SavedColorTheme?
        get() = selectedExportThemeId?.let { id -> library.themes.firstOrNull { it.id == id } }
            ?: library.activeTheme
            ?: library.themes.firstOrNull()
}

sealed interface ThemeJsonIoEvent {
    data object Back : ThemeJsonIoEvent
    data class SelectTab(val tab: ThemeIoTab) : ThemeJsonIoEvent
    data class EditUrl(val text: String) : ThemeJsonIoEvent
    data object FetchUrl : ThemeJsonIoEvent
    data object PickFile : ThemeJsonIoEvent
    data class FileLoaded(val text: String, val displayName: String?) : ThemeJsonIoEvent
    data class FileFailed(val message: String) : ThemeJsonIoEvent
    data class EditImportJson(val text: String) : ThemeJsonIoEvent
    data class EditImportName(val name: String) : ThemeJsonIoEvent
    data object SaveImportedTheme : ThemeJsonIoEvent
    data class SelectExportTheme(val id: String) : ThemeJsonIoEvent
    data class SelectExportFormat(val format: ThemeExportFormat) : ThemeJsonIoEvent
    data class SetExportFullTokens(val full: Boolean) : ThemeJsonIoEvent
    data class CopyJson(val json: String) : ThemeJsonIoEvent
    data class SaveJsonFile(val suggestedName: String, val json: String) : ThemeJsonIoEvent
    data class ExportSaved(val displayName: String?) : ThemeJsonIoEvent
    data class ExportFailed(val message: String) : ThemeJsonIoEvent
    data class MessageShown(val id: Long) : ThemeJsonIoEvent
}

private data class ThemeIoDraft(
    val tab: ThemeIoTab,
    val urlInput: String = "",
    val fetchingUrl: Boolean = false,
    val urlError: String? = null,
    val importJson: String = "",
    val fileName: String? = null,
    val fileError: String? = null,
    val customNameOverride: String = "",
    val parsedImport: ThemeJsonImportResult? = null,
    val selectedExportThemeId: String? = null,
    val exportFormat: ThemeExportFormat = ThemeExportFormat.TrackrV1,
    val exportFullTokens: Boolean = false,
    val closed: Boolean = false,
    val localMessages: List<UserMessage> = emptyList(),
)

class ThemeJsonIoViewModel(
    initialTab: String,
    initialThemeId: String?,
    private val settings: SettingsRepository,
    private val notices: MeNotices,
    private val ruleUrlFetcher: RuleUrlFetcher? = null,
    private val idGenerator: () -> String = { Uuid.random().toString() },
) : ViewModel() {

    private val draft = MutableStateFlow(
        ThemeIoDraft(
            tab = if (initialTab.equals("export", ignoreCase = true)) ThemeIoTab.Export else ThemeIoTab.Import,
            selectedExportThemeId = initialThemeId,
        )
    )

    val uiState: StateFlow<ThemeJsonIoUiState> = combine(
        draft,
        settings.customColorThemes,
        settings.themeColors,
    ) { d, library, themeColors ->
        ThemeJsonIoUiState(
            tab = d.tab,
            urlFetchSupported = ruleUrlFetcher != null,
            urlInput = d.urlInput,
            fetchingUrl = d.fetchingUrl,
            urlError = d.urlError,
            importJson = d.importJson,
            fileName = d.fileName,
            fileError = d.fileError,
            customNameOverride = d.customNameOverride,
            parsedImport = d.parsedImport,
            library = library,
            themeColors = themeColors,
            selectedExportThemeId = d.selectedExportThemeId,
            exportFormat = d.exportFormat,
            exportFullTokens = d.exportFullTokens,
            closed = d.closed,
            userMessages = d.localMessages,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ThemeJsonIoUiState(
            tab = draft.value.tab,
            urlFetchSupported = ruleUrlFetcher != null,
            library = settings.customColorThemes.value,
            themeColors = settings.themeColors.value,
            selectedExportThemeId = initialThemeId,
        ),
    )

    fun onEvent(event: ThemeJsonIoEvent) {
        when (event) {
            ThemeJsonIoEvent.Back,
            ThemeJsonIoEvent.PickFile,
            is ThemeJsonIoEvent.SaveJsonFile -> Unit

            is ThemeJsonIoEvent.SelectTab -> draft.update { it.copy(tab = event.tab) }

            is ThemeJsonIoEvent.EditUrl -> draft.update { it.copy(urlInput = event.text, urlError = null) }

            ThemeJsonIoEvent.FetchUrl -> fetchFromUrl()

            is ThemeJsonIoEvent.FileLoaded -> {
                val parsed = CustomColorThemeCodec.parseThemeJson(event.text, fallbackName = event.displayName)
                draft.update {
                    it.copy(
                        importJson = event.text,
                        fileName = event.displayName,
                        fileError = null,
                        urlError = null,
                        parsedImport = parsed,
                        customNameOverride = (parsed as? ThemeJsonImportResult.Success)?.name ?: it.customNameOverride,
                    )
                }
            }

            is ThemeJsonIoEvent.FileFailed -> draft.update { it.copy(fileError = event.message) }

            is ThemeJsonIoEvent.EditImportJson -> {
                val parsed = if (event.text.isBlank()) null else CustomColorThemeCodec.parseThemeJson(event.text)
                draft.update {
                    it.copy(
                        importJson = event.text,
                        fileName = null,
                        fileError = null,
                        parsedImport = parsed,
                        customNameOverride = if (it.customNameOverride.isBlank() && parsed is ThemeJsonImportResult.Success) {
                            parsed.name
                        } else {
                            it.customNameOverride
                        },
                    )
                }
            }

            is ThemeJsonIoEvent.EditImportName -> draft.update { it.copy(customNameOverride = event.name) }

            ThemeJsonIoEvent.SaveImportedTheme -> saveImported()

            is ThemeJsonIoEvent.SelectExportTheme -> draft.update { it.copy(selectedExportThemeId = event.id) }
            is ThemeJsonIoEvent.SelectExportFormat -> draft.update { it.copy(exportFormat = event.format) }
            is ThemeJsonIoEvent.SetExportFullTokens -> draft.update { it.copy(exportFullTokens = event.full) }

            is ThemeJsonIoEvent.CopyJson -> {
                draft.update { it.copy(localMessages = it.localMessages.plusMessage("已复制主题 JSON 到剪贴板")) }
            }

            is ThemeJsonIoEvent.ExportSaved -> {
                draft.update { it.copy(localMessages = it.localMessages.plusMessage("已导出 ${event.displayName ?: "主题 JSON"}")) }
            }

            is ThemeJsonIoEvent.ExportFailed -> {
                draft.update { it.copy(localMessages = it.localMessages.plusMessage(event.message)) }
            }

            is ThemeJsonIoEvent.MessageShown -> {
                draft.update { it.copy(localMessages = it.localMessages.filterNot { m -> m.id == event.id }) }
            }
        }
    }

    private fun fetchFromUrl() {
        val fetcher = ruleUrlFetcher ?: return
        val url = draft.value.urlInput.trim()
        if (url.isEmpty() || draft.value.fetchingUrl) return
        draft.update { it.copy(fetchingUrl = true, urlError = null, fileError = null) }
        viewModelScope.launch {
            when (val result = fetcher.fetch(url)) {
                is RuleUrlFetchResult.Success -> {
                    val fileNameHint = url.substringAfterLast('/').substringBefore('?').takeIf { it.isNotBlank() }
                    val parsed = CustomColorThemeCodec.parseThemeJson(result.text, fallbackName = fileNameHint)
                    draft.update {
                        it.copy(
                            fetchingUrl = false,
                            urlError = null,
                            importJson = result.text,
                            fileName = fileNameHint,
                            parsedImport = parsed,
                            customNameOverride = (parsed as? ThemeJsonImportResult.Success)?.name ?: it.customNameOverride,
                        )
                    }
                }
                is RuleUrlFetchResult.Error -> {
                    draft.update { it.copy(fetchingUrl = false, urlError = result.message) }
                }
            }
        }
    }

    private fun saveImported() {
        val parsed = draft.value.parsedImport as? ThemeJsonImportResult.Success ?: return
        val current = settings.customColorThemes.value
        if (current.themes.size >= CustomColorThemeLibrary.MAX_SAVED_THEMES) {
            draft.update {
                it.copy(localMessages = it.localMessages.plusMessage("最多保存 ${CustomColorThemeLibrary.MAX_SAVED_THEMES} 套配色，请先删除不需要的方案"))
            }
            return
        }
        val finalName = draft.value.customNameOverride.trim().ifEmpty { parsed.name }
        val newTheme = SavedColorTheme(
            id = idGenerator(),
            name = finalName,
            source = parsed.formatLabel,
            light = parsed.light,
            dark = parsed.dark,
            trackrLight = parsed.trackrLight,
            trackrDark = parsed.trackrDark,
        )
        settings.setCustomColorThemes(
            current.copy(
                activeId = newTheme.id,
                themes = listOf(newTheme) + current.themes,
            )
        )
        notices.post("已导入并启用「${newTheme.name}」")
        draft.update { it.copy(closed = true) }
    }
}

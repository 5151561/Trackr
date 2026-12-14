@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package com.trackr.ui.screens.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.model.ColorTokenKeys
import com.trackr.core.model.CustomColorThemeLibrary
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.ThemeColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.uuid.Uuid

data class CustomColorThemesUiState(
    val library: CustomColorThemeLibrary = CustomColorThemeLibrary(),
    val themeColors: ThemeColors = ThemeColors(),
    val userMessages: List<UserMessage> = emptyList(),
) {
    val activeTheme: SavedColorTheme? get() = library.activeTheme
    val isLibraryFull: Boolean get() = library.themes.size >= CustomColorThemeLibrary.MAX_SAVED_THEMES
}

sealed interface CustomColorThemesEvent {
    data object Back : CustomColorThemesEvent
    data class Activate(val id: String) : CustomColorThemesEvent
    data object Deactivate : CustomColorThemesEvent
    data class OpenEditor(val id: String) : CustomColorThemesEvent
    data class OpenExport(val id: String) : CustomColorThemesEvent
    data object OpenImport : CustomColorThemesEvent
    data object CreateNew : CustomColorThemesEvent
    data class Duplicate(val id: String) : CustomColorThemesEvent
    data class Delete(val id: String) : CustomColorThemesEvent
    data class Rename(val id: String, val name: String) : CustomColorThemesEvent
    data class SetToken(
        val id: String,
        val dark: Boolean,
        val isTrackr: Boolean,
        val key: String,
        val rgb: Int,
        val baseRgb: Int,
    ) : CustomColorThemesEvent
    data class ResetToken(
        val id: String,
        val dark: Boolean,
        val isTrackr: Boolean,
        val key: String,
    ) : CustomColorThemesEvent
    data class ClearMode(val id: String, val dark: Boolean) : CustomColorThemesEvent
    data class MessageShown(val id: Long) : CustomColorThemesEvent
}

class CustomColorThemesViewModel(
    private val settings: SettingsRepository,
    private val notices: MeNotices,
    private val idGenerator: () -> String = { Uuid.random().toString() },
) : ViewModel() {

    val uiState: StateFlow<CustomColorThemesUiState> = combine(
        settings.customColorThemes,
        settings.themeColors,
        notices.messages,
    ) { library, themeColors, messages ->
        CustomColorThemesUiState(
            library = library,
            themeColors = themeColors,
            userMessages = messages,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = CustomColorThemesUiState(
            library = settings.customColorThemes.value,
            themeColors = settings.themeColors.value,
            userMessages = notices.messages.value,
        ),
    )

    fun createNewAndReturnId(): String? {
        val current = settings.customColorThemes.value
        if (current.themes.size >= CustomColorThemeLibrary.MAX_SAVED_THEMES) {
            notices.post("最多保存 ${CustomColorThemeLibrary.MAX_SAVED_THEMES} 套配色，请先删除不需要的方案")
            return null
        }
        val base = current.activeTheme
        val id = idGenerator()
        val newTheme = SavedColorTheme(
            id = id,
            name = "自定义配色 ${current.themes.size + 1}",
            source = "手动新建",
            light = base?.light.orEmpty(),
            dark = base?.dark.orEmpty(),
            trackrLight = base?.trackrLight.orEmpty(),
            trackrDark = base?.trackrDark.orEmpty(),
        )
        settings.setCustomColorThemes(
            current.copy(
                activeId = id,
                themes = listOf(newTheme) + current.themes,
            )
        )
        return id
    }

    fun onEvent(event: CustomColorThemesEvent) {
        val current = settings.customColorThemes.value
        when (event) {
            CustomColorThemesEvent.Back,
            is CustomColorThemesEvent.OpenEditor,
            is CustomColorThemesEvent.OpenExport,
            CustomColorThemesEvent.OpenImport,
            CustomColorThemesEvent.CreateNew -> Unit

            is CustomColorThemesEvent.Activate -> {
                val target = current.themes.firstOrNull { it.id == event.id } ?: return
                settings.setCustomColorThemes(current.copy(activeId = target.id))
                notices.post("已启用「${target.name}」")
            }

            CustomColorThemesEvent.Deactivate -> {
                if (current.activeId != null) {
                    settings.setCustomColorThemes(current.copy(activeId = null))
                    notices.post("已停用自定义配色，恢复基础动态色")
                }
            }

            is CustomColorThemesEvent.Duplicate -> {
                if (current.themes.size >= CustomColorThemeLibrary.MAX_SAVED_THEMES) {
                    notices.post("最多保存 ${CustomColorThemeLibrary.MAX_SAVED_THEMES} 套配色")
                    return
                }
                val src = current.themes.firstOrNull { it.id == event.id } ?: return
                val copy = src.copy(
                    id = idGenerator(),
                    name = "${src.name} 副本",
                )
                settings.setCustomColorThemes(current.copy(themes = current.themes + copy))
                notices.post("已复制「${copy.name}」")
            }

            is CustomColorThemesEvent.Delete -> {
                val target = current.themes.firstOrNull { it.id == event.id } ?: return
                val remaining = current.themes.filterNot { it.id == event.id }
                val nextActive = if (current.activeId == event.id) null else current.activeId
                settings.setCustomColorThemes(current.copy(activeId = nextActive, themes = remaining))
                notices.post("已删除「${target.name}」")
            }

            is CustomColorThemesEvent.Rename -> {
                updateTheme(current, event.id) { it.copy(name = event.name) }
            }

            is CustomColorThemesEvent.SetToken -> {
                val validKey = if (event.isTrackr) event.key in ColorTokenKeys.trackrKeySet else event.key in ColorTokenKeys.m3KeySet
                if (!validKey || event.rgb !in 0..0xFFFFFF) return
                val removeIfSameAsBase = (event.rgb and 0xFFFFFF) == (event.baseRgb and 0xFFFFFF)
                updateTheme(current, event.id) { theme ->
                    theme.updateTokenMap(event.dark, event.isTrackr) { map ->
                        if (removeIfSameAsBase) map - event.key else map + (event.key to (event.rgb and 0xFFFFFF))
                    }
                }
            }

            is CustomColorThemesEvent.ResetToken -> {
                updateTheme(current, event.id) { theme ->
                    theme.updateTokenMap(event.dark, event.isTrackr) { map -> map - event.key }
                }
            }

            is CustomColorThemesEvent.ClearMode -> {
                updateTheme(current, event.id) { theme ->
                    if (event.dark) {
                        theme.copy(dark = emptyMap(), trackrDark = emptyMap())
                    } else {
                        theme.copy(light = emptyMap(), trackrLight = emptyMap())
                    }
                }
                notices.post(if (event.dark) "已清空深色模式覆写" else "已清空浅色模式覆写")
            }

            is CustomColorThemesEvent.MessageShown -> notices.consume(event.id)
        }
    }

    private fun updateTheme(
        current: CustomColorThemeLibrary,
        id: String,
        transform: (SavedColorTheme) -> SavedColorTheme,
    ) {
        if (current.themes.none { it.id == id }) return
        val updated = current.themes.map { if (it.id == id) transform(it) else it }
        settings.setCustomColorThemes(current.copy(themes = updated))
    }
}

private fun SavedColorTheme.updateTokenMap(
    isDark: Boolean,
    isTrackr: Boolean,
    transform: (Map<String, Int>) -> Map<String, Int>,
): SavedColorTheme = when {
    !isDark && !isTrackr -> copy(light = transform(light))
    isDark && !isTrackr -> copy(dark = transform(dark))
    !isDark && isTrackr -> copy(trackrLight = transform(trackrLight))
    else -> copy(trackrDark = transform(trackrDark))
}

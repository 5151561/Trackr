package com.trackr.app

import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.ThemeColors
import com.trackr.core.model.ThemeMode
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * 根级壳状态（重构计划 §8.2）。
 *
 * @param uiMode 当前界面模式，决定主题（第 31 步起也决定导航结构）
 * @param fontScalePromptDismissed 「试试长辈版」提示已经点过
 */
data class AppShellState(
    val uiMode: UiMode = UiMode.Standard,
    val fontScalePromptDismissed: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val themeColors: ThemeColors = ThemeColors(),
    val activeCustomTheme: SavedColorTheme? = null,
    val uxProfile: UxProfile = UxProfile.MaterialDefault,
)

/**
 * Activity 级（[TrackrRoot] 在 NavDisplay 之上取），读设置里的界面模式。
 *
 * 计划里 `shell` 是可空的（null = 还没读到，配合启动图避免先闪标准版）；这里的设置仓库构造时就同步读完存储，
 * StateFlow 一开始就是真实值，所以不需要 null 状态和启动图。
 */
class AppShellViewModel(private val settings: SettingsRepository) : ViewModel() {

    val shell: StateFlow<AppShellState> = combine(
        combine(
            settings.uiMode,
            settings.fontScalePromptDismissed,
            settings.themeMode,
        ) { mode, dismissed, theme -> Triple(mode, dismissed, theme) },
        settings.themeColors,
        settings.customColorThemes,
        settings.uxProfile,
    ) { (mode, dismissed, theme), colors, customThemes, uxProfile ->
        AppShellState(mode, dismissed, theme, colors, customThemes.activeTheme, uxProfile)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppShellState(
            uiMode = settings.uiMode.value,
            fontScalePromptDismissed = settings.fontScalePromptDismissed.value,
            themeMode = settings.themeMode.value,
            themeColors = settings.themeColors.value,
            activeCustomTheme = settings.customColorThemes.value.activeTheme,
            uxProfile = settings.uxProfile.value,
        )
    )

    /** 提示里点「打开长辈版」：切过去，提示也算点过 */
    fun enableElderFromPrompt() {
        settings.setUiMode(UiMode.Elder)
        settings.dismissFontScalePrompt()
    }

    /** 提示里点「先不用」或点外面关掉：以后不再提示 */
    fun dismissFontScalePrompt() = settings.dismissFontScalePrompt()
}

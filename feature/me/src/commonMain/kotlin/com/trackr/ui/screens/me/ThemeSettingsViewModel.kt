package com.trackr.ui.screens.me

import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.designsystem.theme.ThemePackRegistry
import com.trackr.core.model.CustomColorThemeLibrary
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.SystemThemeSeed
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.ThemeColorSource
import com.trackr.core.model.ThemeColorStyle
import com.trackr.core.model.ThemeColors
import com.trackr.core.model.ThemeMode
import com.trackr.core.model.ThemeSeed
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ThemeSettingsUiState(
    val mode: ThemeMode = ThemeMode.System,
    val colors: ThemeColors = ThemeColors(),
    val elderMode: Boolean = false,
    val uxProfile: UxProfile = UxProfile.MaterialDefault,
    val customThemes: CustomColorThemeLibrary = CustomColorThemeLibrary(),
)

sealed interface ThemeSettingsEvent {
    data object Back : ThemeSettingsEvent
    data class SetMode(val mode: ThemeMode) : ThemeSettingsEvent
    data class SetSource(val source: ThemeColorSource) : ThemeSettingsEvent
    data class SetPreset(val preset: ThemeSeed) : ThemeSettingsEvent
    data class SetStyle(val style: ThemeColorStyle) : ThemeSettingsEvent
    data class SetSystemSeed(val seed: SystemThemeSeed) : ThemeSettingsEvent
    data object FollowSystem : ThemeSettingsEvent
    data class SetCustomColor(val rgb: Int) : ThemeSettingsEvent
    data class SetAppearance(val style: VisualStyle) : ThemeSettingsEvent
    data class SetPalette(val style: VisualStyle) : ThemeSettingsEvent
    data class SetComponent(val slot: ComponentSlot, val style: ComponentStyle?) : ThemeSettingsEvent
    data class SetVisualStyle(val style: VisualStyle) : ThemeSettingsEvent
    data class SetTabBarStyle(val style: TabBarStyle) : ThemeSettingsEvent
    data class SetIconPackStyle(val style: IconPackStyle) : ThemeSettingsEvent
    data class SetRouteRailStyle(val style: RouteRailStyle) : ThemeSettingsEvent
    data class SetSharedElementsEnabled(val enabled: Boolean) : ThemeSettingsEvent
    data class SetMicroMotionEnabled(val enabled: Boolean) : ThemeSettingsEvent
    data object OpenComponents : ThemeSettingsEvent
    data object ResetComponents : ThemeSettingsEvent
    data object ResetProfileOverrides : ThemeSettingsEvent
    data object OpenCustomColorThemes : ThemeSettingsEvent
    data object OpenImportCustomTheme : ThemeSettingsEvent
}

class ThemeSettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val uiState = combine(
        settings.themeMode,
        settings.themeColors,
        settings.uiMode,
        settings.uxProfile,
        settings.customColorThemes,
    ) { mode, colors, uiMode, uxProfile, customThemes ->
        ThemeSettingsUiState(mode, colors, uiMode == UiMode.Elder, uxProfile, customThemes)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ThemeSettingsUiState(
            mode = settings.themeMode.value,
            colors = settings.themeColors.value,
            elderMode = settings.uiMode.value == UiMode.Elder,
            uxProfile = settings.uxProfile.value,
            customThemes = settings.customColorThemes.value,
        ),
    )

    fun onEvent(event: ThemeSettingsEvent) {
        // Read the repository, not the asynchronously combined UI state: rapid taps must retain every choice.
        val colors = settings.themeColors.value
        val profile = settings.uxProfile.value
        when (event) {
            ThemeSettingsEvent.Back -> Unit
            is ThemeSettingsEvent.SetMode -> settings.setThemeMode(event.mode)
            is ThemeSettingsEvent.SetSource -> settings.setThemeColors(colors.copy(source = event.source))
            is ThemeSettingsEvent.SetPreset -> settings.setThemeColors(colors.copy(preset = event.preset))
            is ThemeSettingsEvent.SetStyle -> settings.setThemeColors(colors.copy(style = event.style))
            is ThemeSettingsEvent.SetSystemSeed -> settings.setThemeColors(colors.copy(systemSeed = event.seed, followSystem = false))
            ThemeSettingsEvent.FollowSystem -> settings.setThemeColors(colors.copy(followSystem = true))
            is ThemeSettingsEvent.SetCustomColor -> if (event.rgb in 0..0xFFFFFF) {
                settings.setThemeColors(colors.copy(customRgb = event.rgb))
            }
            is ThemeSettingsEvent.SetAppearance -> settings.setUxProfile(
                profile.copy(appearanceOverride = event.style.takeUnless { it == profile.baseStyle })
            )
            is ThemeSettingsEvent.SetPalette -> settings.setUxProfile(
                profile.copy(paletteOverride = event.style.takeUnless { it == profile.baseStyle })
            )
            is ThemeSettingsEvent.SetComponent -> {
                val updated = if (event.style == null) profile.components - event.slot
                    else profile.components + (event.slot to event.style)
                settings.setUxProfile(profile.copy(components = updated))
            }
            is ThemeSettingsEvent.SetVisualStyle -> {
                // 仅在真正切换主题包时清空覆写；重复点击当前主题保留用户的局部覆写（如自定义底栏）
                if (profile.baseStyle != event.style) {
                    settings.setUxProfile(profile.withBaseStyle(event.style))
                }
            }
            is ThemeSettingsEvent.SetTabBarStyle -> {
                val defaultTabBar = ThemePackRegistry.get(profile.baseStyle).defaultTabBar
                val override = event.style.takeIf { it != defaultTabBar }
                settings.setUxProfile(profile.copy(tabBarOverride = override))
            }
            is ThemeSettingsEvent.SetIconPackStyle -> {
                val defaultIconPack = ThemePackRegistry.get(profile.baseStyle).defaultIconPack
                val override = event.style.takeIf { it != defaultIconPack }
                settings.setUxProfile(profile.copy(iconPackOverride = override))
            }
            is ThemeSettingsEvent.SetRouteRailStyle -> {
                val defaultRouteRail = ThemePackRegistry.get(profile.baseStyle).defaultRouteRail
                val override = event.style.takeIf { it != defaultRouteRail }
                settings.setUxProfile(profile.copy(routeRailOverride = override))
            }
            is ThemeSettingsEvent.SetSharedElementsEnabled -> {
                val defaultShared = ThemePackRegistry.get(profile.baseStyle).motion.sharedElementsEnabled
                val override = event.enabled.takeIf { it != defaultShared }
                settings.setUxProfile(profile.copy(sharedElementsOverride = override))
            }
            is ThemeSettingsEvent.SetMicroMotionEnabled -> {
                val defaultMicro = ThemePackRegistry.get(profile.baseStyle).motion.microMotionEnabled
                val override = event.enabled.takeIf { it != defaultMicro }
                settings.setUxProfile(profile.copy(microMotionOverride = override))
            }
            ThemeSettingsEvent.ResetProfileOverrides -> {
                settings.setUxProfile(profile.resetOverrides())
            }
            ThemeSettingsEvent.ResetComponents -> settings.setUxProfile(
                profile.copy(components = emptyMap(), tabBarOverride = null, iconPackOverride = null, routeRailOverride = null)
            )
            ThemeSettingsEvent.OpenComponents,
            ThemeSettingsEvent.OpenCustomColorThemes,
            ThemeSettingsEvent.OpenImportCustomTheme -> Unit
        }
    }
}

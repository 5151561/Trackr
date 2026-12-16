package com.trackr.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.SystemThemeSeed
import com.trackr.core.model.ThemeColorSource
import com.trackr.core.model.ThemeColorStyle
import com.trackr.core.model.ThemeColors

@Immutable
data class SystemThemeColors(
    val light: ColorScheme,
    val dark: ColorScheme,
    val primarySeed: Color,
    val secondarySeed: Color,
    val tertiarySeed: Color,
) {
    fun seed(choice: SystemThemeSeed): Color = when (choice) {
        SystemThemeSeed.Primary -> primarySeed
        SystemThemeSeed.Secondary -> secondarySeed
        SystemThemeSeed.Tertiary -> tertiarySeed
    }
}

/** Null on platforms without Android system palettes. Reads configuration so overlay changes refresh it. */
@Composable
expect fun rememberSystemThemeColors(): SystemThemeColors?

fun themeSeedColor(colors: ThemeColors, system: SystemThemeColors?): Color = when (colors.source) {
    ThemeColorSource.System -> system?.seed(colors.systemSeed) ?: Color(0xFF000000L or colors.preset.rgb.toLong())
    ThemeColorSource.Preset -> Color(0xFF000000L or colors.preset.rgb.toLong())
    ThemeColorSource.Custom -> Color(0xFF000000L or colors.normalized().customRgb.toLong())
}

/** The same MCU spec as the approved mockup; all nine styles use the actual palette algorithm. */
fun generatedThemeColorScheme(seed: Color, style: ThemeColorStyle, dark: Boolean): ColorScheme =
    dynamicColorScheme(
        seedColor = seed,
        isDark = dark,
        style = PaletteStyle.valueOf(style.name),
        specVersion = ColorSpec.SpecVersion.SPEC_2021,
    )

@Composable
fun rememberThemeColorScheme(
    colors: ThemeColors,
    dark: Boolean,
    system: SystemThemeColors? = rememberSystemThemeColors(),
): ColorScheme {
    return remember(colors, dark, system) { themeColorScheme(colors, dark, system) }
}

fun themeColorScheme(colors: ThemeColors, dark: Boolean, system: SystemThemeColors?): ColorScheme =
    if (colors.source == ThemeColorSource.System && colors.followSystem && system != null) {
        if (dark) system.dark else system.light
    } else {
        generatedThemeColorScheme(themeSeedColor(colors, system), colors.style, dark)
    }

data class NotificationColors(val accent: Color, val progress: Color, val upcoming: Color)

/** 系统通知始终使用浅色方案的前景色，品牌种子用于通知图标，次色用于站间进度。 */
fun ResolvedTheme.notificationColors(
    colors: ThemeColors,
    custom: SavedColorTheme?,
    systemColors: () -> SystemThemeColors?,
): NotificationColors {
    if (!supportsDynamicColor) {
        val scheme = palette.colorScheme(darkTheme = false)
        return NotificationColors(scheme.primary, scheme.secondary, scheme.outline)
    }
    val system = if (colors.source == ThemeColorSource.System) systemColors() else null
    val scheme = themeColorScheme(colors, dark = false, system).applyTokenOverrides(custom?.light.orEmpty())
    val accent = if (custom == null && colors.source != ThemeColorSource.System) {
        themeSeedColor(colors, system)
    } else scheme.primary
    return NotificationColors(accent, scheme.secondary, scheme.outline)
}

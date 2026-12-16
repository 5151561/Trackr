package com.trackr.service

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.trackr.R
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.designsystem.theme.ThemeResolver
import com.trackr.core.designsystem.theme.notificationColors
import com.trackr.core.designsystem.theme.systemThemeColors
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.ThemeColors
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile

internal data class NotificationTheme(
    val icon: Int,
    val accent: Int,
    val progress: Int,
    val upcoming: Int,
)

/** 通知由 System UI 决定明暗。取浅色方案的深色前景，避免染色锁屏卡片浅底浅字 (#31)。 */
internal class NotificationThemes(private val settings: SettingsRepository?) {
    private data class Inputs(
        val mode: UiMode,
        val profile: UxProfile,
        val colors: ThemeColors,
        val custom: SavedColorTheme?,
        val configuration: Configuration,
    )

    private var cached: Pair<Inputs, NotificationTheme>? = null

    @Synchronized
    fun current(context: Context): NotificationTheme {
        val inputs = Inputs(
            settings?.uiMode?.value ?: UiMode.Standard,
            settings?.uxProfile?.value ?: UxProfile.MaterialDefault,
            settings?.themeColors?.value ?: ThemeColors(),
            settings?.customColorThemes?.value?.activeTheme,
            context.resources.configuration,
        )
        cached?.let { (key, value) -> if (key == inputs) return value }
        val theme = resolve(context, inputs)
        cached = inputs.copy(configuration = Configuration(inputs.configuration)) to theme
        return theme
    }

    private fun resolve(context: Context, inputs: Inputs): NotificationTheme {
        val resolved = ThemeResolver.resolve(inputs.mode, inputs.profile)
        val icon = when (resolved.iconPack) {
            IconPackStyle.LineVector -> R.drawable.ic_stat_trackr
            IconPackStyle.PixelDotMatrix -> R.drawable.ic_stat_trackr_matrix
        }
        val colors = resolved.notificationColors(inputs.colors, inputs.custom) { systemThemeColors(context) }
        return NotificationTheme(
            icon = icon,
            accent = readableAccent(colors.accent.toArgb()),
            progress = colors.progress.toArgb(),
            upcoming = colors.upcoming.toArgb(),
        )
    }

    private fun readableAccent(color: Int): Int {
        var result = color
        while (ColorUtils.calculateContrast(android.graphics.Color.WHITE, result) < 4.5) {
            result = ColorUtils.blendARGB(result, android.graphics.Color.BLACK, 0.1f)
        }
        return result
    }
}

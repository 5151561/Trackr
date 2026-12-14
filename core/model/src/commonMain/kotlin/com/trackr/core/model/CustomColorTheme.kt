package com.trackr.core.model

import kotlinx.serialization.Serializable

/**
 * 一套用户自定义或导入的 Material 颜色 Token 方案（叠在动态色之上的覆写层）。
 *
 * 所有颜色值均以 24-bit RGB Int（`0x000000..0xFFFFFF`）保存，与 [ThemeSeed.rgb] 一致。
 * 未包含在 Map 中的 Token 自动继承当前基准动态色（或默认语义色）。
 */
@Serializable
data class SavedColorTheme(
    val id: String,
    val name: String,
    val source: String = "",
    val light: Map<String, Int> = emptyMap(),
    val dark: Map<String, Int> = emptyMap(),
    val trackrLight: Map<String, Int> = emptyMap(),
    val trackrDark: Map<String, Int> = emptyMap(),
) {
    val lightCount: Int get() = light.size + trackrLight.size
    val darkCount: Int get() = dark.size + trackrDark.size
    val totalOverrideCount: Int get() = lightCount + darkCount

    fun normalized(): SavedColorTheme = copy(
        name = name.trim().ifEmpty { "自定义配色" },
        light = light.filter { (k, v) -> k in ColorTokenKeys.m3KeySet && v in 0..0xFFFFFF },
        dark = dark.filter { (k, v) -> k in ColorTokenKeys.m3KeySet && v in 0..0xFFFFFF },
        trackrLight = trackrLight.filter { (k, v) -> k in ColorTokenKeys.trackrKeySet && v in 0..0xFFFFFF },
        trackrDark = trackrDark.filter { (k, v) -> k in ColorTokenKeys.trackrKeySet && v in 0..0xFFFFFF },
    )
}

/**
 * 用户保存的多套自定义配色库。
 *
 * @property activeId 当前启用的主题 ID；为 null 表示使用基础动态色（未启用自定义覆写）。
 */
@Serializable
data class CustomColorThemeLibrary(
    val activeId: String? = null,
    val themes: List<SavedColorTheme> = emptyList(),
) {
    val activeTheme: SavedColorTheme?
        get() = activeId?.let { id -> themes.firstOrNull { it.id == id } }

    fun normalized(): CustomColorThemeLibrary {
        val cleaned = themes
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_SAVED_THEMES)
            .map { it.normalized() }
        val validActive = activeId?.takeIf { id -> cleaned.any { it.id == id } }
        return CustomColorThemeLibrary(activeId = validActive, themes = cleaned)
    }

    companion object {
        const val MAX_SAVED_THEMES = 30
    }
}

/**
 * 支持自定义与导入导出的颜色 Token 白名单。
 * 键名与 Jetpack Compose Material3 `ColorScheme` 以及 Google Material Theme Builder 完全对齐。
 */
object ColorTokenKeys {
    val m3Keys: List<String> = listOf(
        "primary",
        "onPrimary",
        "primaryContainer",
        "onPrimaryContainer",
        "inversePrimary",
        "secondary",
        "onSecondary",
        "secondaryContainer",
        "onSecondaryContainer",
        "tertiary",
        "onTertiary",
        "tertiaryContainer",
        "onTertiaryContainer",
        "background",
        "onBackground",
        "surface",
        "onSurface",
        "surfaceVariant",
        "onSurfaceVariant",
        "surfaceTint",
        "inverseSurface",
        "inverseOnSurface",
        "error",
        "onError",
        "errorContainer",
        "onErrorContainer",
        "outline",
        "outlineVariant",
        "surfaceBright",
        "surfaceDim",
        "surfaceContainerLowest",
        "surfaceContainerLow",
        "surfaceContainer",
        "surfaceContainerHigh",
        "surfaceContainerHighest",
    )

    val trackrKeys: List<String> = listOf(
        "go",
        "goContainer",
        "warn",
        "warnContainer",
        "walk",
        "inverseAccent",
        "inverseWarn",
    )

    val m3KeySet: Set<String> = m3Keys.toSet()
    val trackrKeySet: Set<String> = trackrKeys.toSet()
}

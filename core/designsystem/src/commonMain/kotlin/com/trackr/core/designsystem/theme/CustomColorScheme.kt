package com.trackr.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

/**
 * 将 24-bit RGB Int 转为不透明 Compose [Color]。
 */
fun rgbIntToColor(rgb: Int): Color = Color(0xFF000000L or (rgb and 0xFFFFFF).toLong())

/**
 * 提取 Compose [Color] 的 24-bit RGB Int（忽略 alpha）。
 */
fun Color.toRgbInt(): Int = toArgb() and 0xFFFFFF

/**
 * 将用户覆写的 M3 颜色 Token Map 叠加到基准 [ColorScheme] 之上。
 * 未出现在 [overrides] 中的字段保留原值。
 */
fun ColorScheme.applyTokenOverrides(overrides: Map<String, Int>): ColorScheme {
    if (overrides.isEmpty()) return this
    fun pick(key: String, fallback: Color): Color = overrides[key]?.let(::rgbIntToColor) ?: fallback
    return copy(
        primary = pick("primary", primary),
        onPrimary = pick("onPrimary", onPrimary),
        primaryContainer = pick("primaryContainer", primaryContainer),
        onPrimaryContainer = pick("onPrimaryContainer", onPrimaryContainer),
        inversePrimary = pick("inversePrimary", inversePrimary),
        secondary = pick("secondary", secondary),
        onSecondary = pick("onSecondary", onSecondary),
        secondaryContainer = pick("secondaryContainer", secondaryContainer),
        onSecondaryContainer = pick("onSecondaryContainer", onSecondaryContainer),
        tertiary = pick("tertiary", tertiary),
        onTertiary = pick("onTertiary", onTertiary),
        tertiaryContainer = pick("tertiaryContainer", tertiaryContainer),
        onTertiaryContainer = pick("onTertiaryContainer", onTertiaryContainer),
        background = pick("background", background),
        onBackground = pick("onBackground", onBackground),
        surface = pick("surface", surface),
        onSurface = pick("onSurface", onSurface),
        surfaceVariant = pick("surfaceVariant", surfaceVariant),
        onSurfaceVariant = pick("onSurfaceVariant", onSurfaceVariant),
        surfaceTint = pick("surfaceTint", surfaceTint),
        inverseSurface = pick("inverseSurface", inverseSurface),
        inverseOnSurface = pick("inverseOnSurface", inverseOnSurface),
        error = pick("error", error),
        onError = pick("onError", onError),
        errorContainer = pick("errorContainer", errorContainer),
        onErrorContainer = pick("onErrorContainer", onErrorContainer),
        outline = pick("outline", outline),
        outlineVariant = pick("outlineVariant", outlineVariant),
        surfaceBright = pick("surfaceBright", surfaceBright),
        surfaceDim = pick("surfaceDim", surfaceDim),
        surfaceContainerLowest = pick("surfaceContainerLowest", surfaceContainerLowest),
        surfaceContainerLow = pick("surfaceContainerLow", surfaceContainerLow),
        surfaceContainer = pick("surfaceContainer", surfaceContainer),
        surfaceContainerHigh = pick("surfaceContainerHigh", surfaceContainerHigh),
        surfaceContainerHighest = pick("surfaceContainerHighest", surfaceContainerHighest),
    )
}

/**
 * 将 [ColorScheme] 展开为全量 Token -> RGB Int Map，用于编辑器基准值展示与完整 JSON 导出。
 */
fun ColorScheme.toTokenMap(): Map<String, Int> = linkedMapOf(
    "primary" to primary.toRgbInt(),
    "onPrimary" to onPrimary.toRgbInt(),
    "primaryContainer" to primaryContainer.toRgbInt(),
    "onPrimaryContainer" to onPrimaryContainer.toRgbInt(),
    "inversePrimary" to inversePrimary.toRgbInt(),
    "secondary" to secondary.toRgbInt(),
    "onSecondary" to onSecondary.toRgbInt(),
    "secondaryContainer" to secondaryContainer.toRgbInt(),
    "onSecondaryContainer" to onSecondaryContainer.toRgbInt(),
    "tertiary" to tertiary.toRgbInt(),
    "onTertiary" to onTertiary.toRgbInt(),
    "tertiaryContainer" to tertiaryContainer.toRgbInt(),
    "onTertiaryContainer" to onTertiaryContainer.toRgbInt(),
    "background" to background.toRgbInt(),
    "onBackground" to onBackground.toRgbInt(),
    "surface" to surface.toRgbInt(),
    "onSurface" to onSurface.toRgbInt(),
    "surfaceVariant" to surfaceVariant.toRgbInt(),
    "onSurfaceVariant" to onSurfaceVariant.toRgbInt(),
    "surfaceTint" to surfaceTint.toRgbInt(),
    "inverseSurface" to inverseSurface.toRgbInt(),
    "inverseOnSurface" to inverseOnSurface.toRgbInt(),
    "error" to error.toRgbInt(),
    "onError" to onError.toRgbInt(),
    "errorContainer" to errorContainer.toRgbInt(),
    "onErrorContainer" to onErrorContainer.toRgbInt(),
    "outline" to outline.toRgbInt(),
    "outlineVariant" to outlineVariant.toRgbInt(),
    "surfaceBright" to surfaceBright.toRgbInt(),
    "surfaceDim" to surfaceDim.toRgbInt(),
    "surfaceContainerLowest" to surfaceContainerLowest.toRgbInt(),
    "surfaceContainerLow" to surfaceContainerLow.toRgbInt(),
    "surfaceContainer" to surfaceContainer.toRgbInt(),
    "surfaceContainerHigh" to surfaceContainerHigh.toRgbInt(),
    "surfaceContainerHighest" to surfaceContainerHighest.toRgbInt(),
)

/**
 * 将用户覆写的公交语义色 Map 叠加到基准 [TrackrColors] 之上。
 */
fun TrackrColors.applyTokenOverrides(overrides: Map<String, Int>): TrackrColors {
    if (overrides.isEmpty()) return this
    fun pick(key: String, fallback: Color): Color = overrides[key]?.let(::rgbIntToColor) ?: fallback
    return copy(
        go = pick("go", go),
        goContainer = pick("goContainer", goContainer),
        warn = pick("warn", warn),
        warnContainer = pick("warnContainer", warnContainer),
        walk = pick("walk", walk),
        inverseAccent = pick("inverseAccent", inverseAccent),
        inverseWarn = pick("inverseWarn", inverseWarn),
    )
}

/**
 * 将 [TrackrColors] 展开为 Token -> RGB Int Map。
 */
fun TrackrColors.toTokenMap(): Map<String, Int> = linkedMapOf(
    "go" to go.toRgbInt(),
    "goContainer" to goContainer.toRgbInt(),
    "warn" to warn.toRgbInt(),
    "warnContainer" to warnContainer.toRgbInt(),
    "walk" to walk.toRgbInt(),
    "inverseAccent" to inverseAccent.toRgbInt(),
    "inverseWarn" to inverseWarn.toRgbInt(),
)

/**
 * 获取 Material 默认的浅/深公交语义色，供编辑器与导出使用。
 */
fun defaultTrackrColors(dark: Boolean): TrackrColors =
    if (dark) DarkTrackrColors else LightTrackrColors

/**
 * 按 WCAG 2.1 公式计算两色对比度（范围 1.0..21.0；AA 常规文字门槛为 4.5）。
 */
fun wcagContrastRatio(a: Color, b: Color): Float {
    val l1 = a.luminance()
    val l2 = b.luminance()
    val hi = max(l1, l2)
    val lo = min(l1, l2)
    return (hi + 0.05f) / (lo + 0.05f)
}

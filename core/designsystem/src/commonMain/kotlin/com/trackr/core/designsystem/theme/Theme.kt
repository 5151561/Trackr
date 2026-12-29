package com.trackr.core.designsystem.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.trackr.core.designsystem.icon.TrackrIconPack
import com.trackr.core.designsystem.icon.iconPackFor
import com.trackr.core.designsystem.theme.specs.LayoutSpec
import com.trackr.core.designsystem.theme.specs.TrackrDesignSpecs
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.ThemeColors
import com.trackr.core.model.ThemeMode
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile

private val LocalDarkTheme = staticCompositionLocalOf { false }
private val LocalResolvedTheme = staticCompositionLocalOf {
    ThemeResolver.resolve(UiMode.Standard, UxProfile.MaterialDefault)
}

/**
 * 应用主题。根页面传入界面模式、深浅色、动态配色与多主题 UX Profile。
 *
 * 优先级由 [ThemeResolver.resolve] 统一裁决：
 * `UiMode.Elder > 主题包(是否允许动态色) + 用户可选覆写`。
 * 组件只读 `MaterialTheme.*` 与 `TrackrTheme.*`，不直接判断皮肤或 [UiMode]。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackrTheme(
    uiMode: UiMode = UiMode.Standard,
    themeMode: ThemeMode = ThemeMode.System,
    darkTheme: Boolean = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    },
    themeColors: ThemeColors? = null,
    customColorTheme: SavedColorTheme? = null,
    uxProfile: UxProfile = UxProfile.MaterialDefault,
    reducedMotion: Boolean = rememberSystemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val resolved = remember(uiMode, uxProfile, reducedMotion) {
        ThemeResolver.resolve(uiMode, uxProfile, reducedMotion)
    }
    val tokens = resolved.appearance
    val baseColorScheme = if (themeColors != null && resolved.supportsDynamicColor) {
        rememberThemeColorScheme(themeColors, darkTheme)
    } else {
        resolved.palette.colorScheme(darkTheme)
    }
    val baseTrackrColors = resolved.palette.colors(darkTheme)
    val activeCustom = if (resolved.supportsDynamicColor) customColorTheme else null
    val colorScheme = remember(baseColorScheme, activeCustom, darkTheme) {
        val overrides = activeCustom?.let { if (darkTheme) it.dark else it.light }.orEmpty()
        baseColorScheme.applyTokenOverrides(overrides)
    }
    val trackrColors = remember(baseTrackrColors, activeCustom, darkTheme) {
        val overrides = activeCustom?.let { if (darkTheme) it.trackrDark else it.trackrLight }.orEmpty()
        baseTrackrColors.applyTokenOverrides(overrides)
    }
    val trackrTypography = tokens.rememberTrackrTypography()
    val busColors = remember(trackrColors, colorScheme) { legacyBusColors(trackrColors, colorScheme) }
    val extendedColors = remember(trackrColors, colorScheme) { legacyExtendedColors(trackrColors, colorScheme) }

    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalUiMode provides uiMode,
        LocalResolvedTheme provides resolved,
        LocalTrackrColors provides trackrColors,
        LocalTrackrDimens provides tokens.dimens,
        LocalTrackrTypography provides trackrTypography,
        LocalMinimumInteractiveComponentSize provides tokens.dimens.minTouchTarget,
        LocalBusSemanticColors provides busColors,
        LocalExtendedColors provides extendedColors,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = resolved.tokens.motion,
            shapes = tokens.shapes,
            typography = tokens.typography,
            content = content,
        )
    }
}

/** 主题里 M3 之外的 Token 与语义规格读取入口。 */
object TrackrTheme {
    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalDarkTheme.current

    val colors: TrackrColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTrackrColors.current

    val dimens: TrackrDimens
        @Composable
        @ReadOnlyComposable
        get() = LocalTrackrDimens.current

    val uiMode: UiMode
        @Composable
        @ReadOnlyComposable
        get() = LocalUiMode.current

    val presetName: String
        @Composable get() = org.jetbrains.compose.resources.stringResource(
            ThemePackRegistry.get(LocalResolvedTheme.current.baseStyle).displayName
        )

    val componentStyle: ComponentStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.componentStyle

    val specs: TrackrDesignSpecs
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.specs

    val layout: LayoutSpec
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.specs.layout

    val motion: TrackrMotionSpec
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.specs.motion

    val iconPack: IconPackStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.iconPack

    val icons: TrackrIconPack
        @Composable
        @ReadOnlyComposable
        get() = iconPackFor(LocalResolvedTheme.current.iconPack)

    val tabBar: TabBarStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.tabBar

    val supportsDynamicColor: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalResolvedTheme.current.supportsDynamicColor
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal object StandardTokens : ThemeTokens {
    override fun colorScheme(darkTheme: Boolean) = if (darkTheme) DarkColorScheme else LightColorScheme
    override fun colors(darkTheme: Boolean) = if (darkTheme) DarkTrackrColors else LightTrackrColors
    override val typography = StandardTypography
    override val trackrTypography = StandardTrackrTypography
    override val shapes = StandardShapes
    override val dimens = StandardDimens
    override val motion = MotionScheme.expressive()
}

/**
 * 通用 M3E 弹性物理动画规格辅助函数
 */
fun <T> expressiveSpringSpec(
    dampingRatio: Float = Spring.DampingRatioMediumBouncy,
    stiffness: Float = Spring.StiffnessMediumLow
): SpringSpec<T> = spring(
    dampingRatio = dampingRatio,
    stiffness = stiffness
)

/**
 * 公交车徽标两站之间平滑物理推进动画规格
 */
fun <T> busChipSpringSpec(): SpringSpec<T> = spring(
    dampingRatio = Spring.DampingRatioLowBouncy,
    stiffness = Spring.StiffnessLow
)

/**
 * 换向 180° 旋转弹簧动画规格
 */
fun <T> expressiveRotateSpringSpec(): SpringSpec<T> = spring(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow
)

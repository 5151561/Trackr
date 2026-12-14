package com.trackr.core.designsystem.theme

import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.trackr.core.designsystem.theme.specs.ControlSpec
import com.trackr.core.designsystem.theme.specs.HeroStyle
import com.trackr.core.designsystem.theme.specs.LayoutSpec
import com.trackr.core.designsystem.theme.specs.SurfaceSpec
import com.trackr.core.designsystem.theme.specs.TrackrDesignSpecs
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import org.jetbrains.compose.resources.StringResource

/** 一种视觉主题包的底层 Token 集合。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
interface ThemeTokens {
    fun colorScheme(darkTheme: Boolean): ColorScheme
    fun colors(darkTheme: Boolean): TrackrColors
    val typography: Typography
    val trackrTypography: TrackrTypography
    val shapes: Shapes
    val dimens: TrackrDimens
    val motion: MotionScheme

    /** 需要加载 Compose 字体资源的主题可覆盖此方法；默认直接返回静态 [trackrTypography]。 */
    @Composable
    fun rememberTrackrTypography(): TrackrTypography = trackrTypography
}

/** 仅用于预设选择器，描述整套方案，不随当前用户的局部覆写变化。 */
@Immutable
data class PresetBadge(
    val caption: StringResource,
    val accent: Color,
    val matrixTitle: Boolean = false,
)

/** 一套完整视觉主题包的注册契约：自带展示名、默认配套与规格。 */
interface ThemePack {
    val style: VisualStyle
    val displayName: StringResource
    val badge: PresetBadge
    val tokens: ThemeTokens
    val supportsDynamicColor: Boolean
    val surface: SurfaceSpec
    val motion: TrackrMotionSpec
    val componentDefaults: Map<ComponentSlot, ComponentStyle> get() = emptyMap()
    val defaultTabBar: TabBarStyle
    val defaultRouteRail: RouteRailStyle
    val defaultIconPack: IconPackStyle
}

/**
 * 所有优先级与局部覆写计算完成后的最终主题模型。
 *
 * 由纯函数 [ThemeResolver.resolve] 产出，作为根主题、底栏与设置页的唯一真相源。
 */
@Immutable
data class ResolvedTheme(
    val uiMode: UiMode,
    val baseStyle: VisualStyle,
    val tokens: ThemeTokens,
    val specs: TrackrDesignSpecs,
    val iconPack: IconPackStyle,
    val tabBar: TabBarStyle,
    val supportsDynamicColor: Boolean,
    val appearance: ThemeTokens = tokens,
    val palette: ThemeTokens = tokens,
    val kit: TrackrComponentKit = TrackrComponentKit(),
)

internal fun ThemePack.resolveWith(profile: UxProfile): ResolvedTheme {
    val appearancePack = profile.appearanceOverride?.let(ThemePackRegistry::get) ?: this
    val colors = profile.paletteOverride?.let(ThemePackRegistry::get) ?: this
    val kit = TrackrComponentKit(componentDefaults, profile.components)
    val hero = if (kit[ComponentSlot.Hero] == ComponentStyle.Bento) HeroStyle.Matrix else HeroStyle.Standard
    return ResolvedTheme(
        uiMode = UiMode.Standard,
        baseStyle = style,
        tokens = tokens,
        specs = TrackrDesignSpecs(
            surface = appearancePack.surface.copy(useInvertedHeroSurface = hero == HeroStyle.Matrix),
            controls = if (kit[ComponentSlot.Switch] == ComponentStyle.Bento) ControlSpec.Bento else ControlSpec(),
            layout = LayoutSpec(
                routeRail = profile.routeRailOverride ?: defaultRouteRail,
                heroStyle = hero,
            ),
            motion = motion.copy(
                sharedElementsEnabled = profile.sharedElementsOverride ?: motion.sharedElementsEnabled,
                microMotionEnabled = profile.microMotionOverride ?: motion.microMotionEnabled,
            ),
        ),
        iconPack = profile.iconPackOverride ?: defaultIconPack,
        tabBar = profile.tabBarOverride ?: defaultTabBar,
        supportsDynamicColor = colors.supportsDynamicColor,
        appearance = appearancePack.tokens,
        palette = colors.tokens,
        kit = kit,
    )
}

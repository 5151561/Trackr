package com.trackr.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.trackr.core.designsystem.theme.specs.ControlSpec
import com.trackr.core.designsystem.theme.specs.HeroStyle
import com.trackr.core.designsystem.theme.specs.PageStyle
import com.trackr.core.designsystem.theme.specs.LayoutSpec
import com.trackr.core.designsystem.theme.specs.SurfaceSpec
import com.trackr.core.designsystem.theme.specs.TrackrDesignSpecs
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.model.CardLayoutStyle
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

/** 一套完整视觉主题包的注册契约：自带展示名、默认配套与规格。 */
interface ThemePack {
    val style: VisualStyle
    val displayName: StringResource
    val tokens: ThemeTokens
    val supportsDynamicColor: Boolean
    val surface: SurfaceSpec
    val controls: ControlSpec
    val motion: TrackrMotionSpec
    val pageStyle: PageStyle get() = PageStyle.Standard
    val defaultHeroStyle: HeroStyle
    val defaultCardLayout: CardLayoutStyle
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
)

internal fun ThemePack.resolveWith(profile: UxProfile): ResolvedTheme = ResolvedTheme(
    uiMode = UiMode.Standard,
    baseStyle = style,
    tokens = tokens,
    specs = TrackrDesignSpecs(
        surface = surface,
        controls = controls,
        layout = LayoutSpec(
            cardLayout = profile.cardLayoutOverride ?: defaultCardLayout,
            routeRail = profile.routeRailOverride ?: defaultRouteRail,
            heroStyle = defaultHeroStyle,
            pageStyle = pageStyle,
        ),
        motion = motion.copy(
            sharedElementsEnabled = profile.sharedElementsOverride ?: motion.sharedElementsEnabled,
            microMotionEnabled = profile.microMotionOverride ?: motion.microMotionEnabled,
        ),
    ),
    iconPack = profile.iconPackOverride ?: defaultIconPack,
    tabBar = profile.tabBarOverride ?: defaultTabBar,
    supportsDynamicColor = supportsDynamicColor,
)

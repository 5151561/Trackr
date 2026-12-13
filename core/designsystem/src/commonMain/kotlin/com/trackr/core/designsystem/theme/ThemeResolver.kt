package com.trackr.core.designsystem.theme

import androidx.compose.animation.core.Spring
import com.trackr.core.designsystem.theme.packs.material.MaterialThemePack
import com.trackr.core.designsystem.theme.packs.nothing.NothingThemePack
import com.trackr.core.designsystem.theme.specs.ControlSpec
import com.trackr.core.designsystem.theme.specs.HeroStyle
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

/** 静态主题包注册表：新增主题时只需在 VisualStyle 与此处登记。 */
object ThemePackRegistry {
    fun get(style: VisualStyle): ThemePack = when (style) {
        VisualStyle.Material -> MaterialThemePack
        VisualStyle.Nothing -> NothingThemePack
    }

    val all: List<ThemePack> = listOf(
        MaterialThemePack,
        NothingThemePack,
    )
}

/**
 * 主题解析器（纯函数，唯一裁决点）。
 *
 * 优先级：
 * `UiMode.Elder > 主题包(是否允许动态色) + 用户可选覆写`
 */
object ThemeResolver {
    private val elderResolvedTheme = ResolvedTheme(
        uiMode = UiMode.Elder,
        baseStyle = VisualStyle.Material,
        tokens = ElderTokens,
        specs = TrackrDesignSpecs(
            surface = SurfaceSpec(),
            controls = ControlSpec(useNativeMaterialSwitch = true),
            layout = LayoutSpec(
                cardLayout = CardLayoutStyle.StandardList,
                routeRail = RouteRailStyle.ContinuousLine,
                heroStyle = HeroStyle.Standard,
            ),
            motion = TrackrMotionSpec(
                busMovementDamping = Spring.DampingRatioNoBouncy,
                busMovementStiffness = Spring.StiffnessMediumLow,
                rotationDamping = Spring.DampingRatioNoBouncy,
                rotationStiffness = Spring.StiffnessMediumLow,
                transitionDurationMillis = 200,
            ),
        ),
        iconPack = IconPackStyle.LineVector,
        tabBar = TabBarStyle.ClassicDocked,
        supportsDynamicColor = false,
    )

    fun resolve(uiMode: UiMode, profile: UxProfile): ResolvedTheme {
        if (uiMode == UiMode.Elder) return elderResolvedTheme
        return ThemePackRegistry.get(profile.baseStyle).resolveWith(profile)
    }
}

package com.trackr.core.designsystem.theme

import com.trackr.core.designsystem.theme.specs.HeroStyle
import com.trackr.core.designsystem.theme.specs.PageStyle
import com.trackr.core.designsystem.theme.specs.PageTransitionStyle
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeResolverTest {

    @Test
    fun materialDefault_resolvesStandardPackAndDynamicColor() {
        val resolved = ThemeResolver.resolve(UiMode.Standard, UxProfile.MaterialDefault)

        assertEquals(UiMode.Standard, resolved.uiMode)
        assertEquals(VisualStyle.Material, resolved.baseStyle)
        assertTrue(resolved.supportsDynamicColor)
        assertEquals(CardLayoutStyle.StandardList, resolved.specs.layout.cardLayout)
        assertEquals(RouteRailStyle.ContinuousLine, resolved.specs.layout.routeRail)
        assertEquals(HeroStyle.Standard, resolved.specs.layout.heroStyle)
        assertEquals(PageStyle.Standard, resolved.specs.layout.pageStyle)
        assertEquals(TabBarStyle.ClassicDocked, resolved.tabBar)
        assertEquals(IconPackStyle.LineVector, resolved.iconPack)
        assertTrue(resolved.specs.controls.useNativeMaterialSwitch)
        assertEquals(PageTransitionStyle.SharedAxis, resolved.specs.motion.navigation.pageTransition)
        assertTrue(resolved.specs.motion.sharedElementsEnabled)
        assertTrue(resolved.specs.motion.microMotionEnabled)
        assertFalse(resolved.specs.motion.reducedMotion)
    }

    @Test
    fun nothingDefault_resolvesNothingPackWithoutDynamicColor() {
        val resolved = ThemeResolver.resolve(UiMode.Standard, UxProfile.NothingOs)

        assertEquals(UiMode.Standard, resolved.uiMode)
        assertEquals(VisualStyle.Nothing, resolved.baseStyle)
        assertFalse(resolved.supportsDynamicColor)
        assertEquals(CardLayoutStyle.BentoTiles, resolved.specs.layout.cardLayout)
        assertEquals(RouteRailStyle.DottedMatrix, resolved.specs.layout.routeRail)
        assertEquals(HeroStyle.Matrix, resolved.specs.layout.heroStyle)
        assertEquals(PageStyle.Dashboard, resolved.specs.layout.pageStyle)
        assertEquals(TabBarStyle.FloatingCapsule, resolved.tabBar)
        assertEquals(IconPackStyle.PixelDotMatrix, resolved.iconPack)
        assertFalse(resolved.specs.controls.useNativeMaterialSwitch)
        assertTrue(resolved.specs.controls.switchAccentDot)
        assertEquals(PageTransitionStyle.SnappySlide, resolved.specs.motion.navigation.pageTransition)
        assertEquals(200, resolved.specs.motion.panel.durationMillis)
        assertFalse(resolved.specs.motion.reducedMotion)
    }

    @Test
    fun partialOverrides_applyOnlySpecifiedSlots() {
        val profile = UxProfile(
            baseStyle = VisualStyle.Nothing,
            tabBarOverride = TabBarStyle.ClassicDocked,
            cardLayoutOverride = CardLayoutStyle.StandardList,
        )
        val resolved = ThemeResolver.resolve(UiMode.Standard, profile)

        assertEquals(VisualStyle.Nothing, resolved.baseStyle)
        assertEquals(TabBarStyle.ClassicDocked, resolved.tabBar)
        assertEquals(CardLayoutStyle.StandardList, resolved.specs.layout.cardLayout)
        // 未覆写的槽位保持 Nothing 默认
        assertEquals(RouteRailStyle.DottedMatrix, resolved.specs.layout.routeRail)
        assertEquals(IconPackStyle.PixelDotMatrix, resolved.iconPack)
        assertEquals(HeroStyle.Matrix, resolved.specs.layout.heroStyle)
        assertEquals(PageStyle.Dashboard, resolved.specs.layout.pageStyle)
    }

    @Test
    fun elderMode_overridesNothingAndAllCustomOverrides() {
        val heavilyCustomizedNothing = UxProfile(
            baseStyle = VisualStyle.Nothing,
            cardLayoutOverride = CardLayoutStyle.BentoTiles,
            tabBarOverride = TabBarStyle.FloatingCapsule,
            routeRailOverride = RouteRailStyle.DottedMatrix,
            iconPackOverride = IconPackStyle.PixelDotMatrix,
        )

        val resolved = ThemeResolver.resolve(UiMode.Elder, heavilyCustomizedNothing)

        assertEquals(UiMode.Elder, resolved.uiMode)
        assertEquals(VisualStyle.Material, resolved.baseStyle)
        assertFalse(resolved.supportsDynamicColor)
        assertEquals(CardLayoutStyle.StandardList, resolved.specs.layout.cardLayout)
        assertEquals(RouteRailStyle.ContinuousLine, resolved.specs.layout.routeRail)
        assertEquals(HeroStyle.Standard, resolved.specs.layout.heroStyle)
        assertEquals(PageStyle.Standard, resolved.specs.layout.pageStyle)
        assertEquals(TabBarStyle.ClassicDocked, resolved.tabBar)
        assertEquals(IconPackStyle.LineVector, resolved.iconPack)
        assertEquals(ElderDimens, resolved.tokens.dimens)
        assertEquals(PageTransitionStyle.FadeOnly, resolved.specs.motion.navigation.pageTransition)
        assertFalse(resolved.specs.motion.transit.pulseEnabled)
        assertFalse(resolved.specs.motion.sharedElementsEnabled)
        assertFalse(resolved.specs.motion.microMotionEnabled)
    }

    @Test
    fun reducedMotion_overridesEveryThemeAndUiMode() {
        for (uiMode in UiMode.entries) {
            for (style in VisualStyle.entries) {
                val resolved = ThemeResolver.resolve(
                    uiMode = uiMode,
                    profile = UxProfile(baseStyle = style),
                    reducedMotion = true,
                )
                assertEquals(TrackrMotionSpec.Reduced, resolved.specs.motion)
                assertTrue(resolved.specs.motion.reducedMotion)
                assertEquals(PageTransitionStyle.Instant, resolved.specs.motion.navigation.pageTransition)
                assertFalse(resolved.specs.motion.panel.animateSize)
                assertFalse(resolved.specs.motion.transit.pulseEnabled)
                assertFalse(resolved.specs.motion.transit.animateBusMovement)
                assertFalse(resolved.specs.motion.sharedElementsEnabled)
                assertFalse(resolved.specs.motion.microMotionEnabled)
            }
        }
    }

    @Test
    fun exhaustiveMatrix_all324Combinations_respectPrecedenceAndOverrides() {
        val cardOverrides: List<CardLayoutStyle?> = listOf(null) + CardLayoutStyle.entries
        val tabBarOverrides: List<TabBarStyle?> = listOf(null) + TabBarStyle.entries
        val railOverrides: List<RouteRailStyle?> = listOf(null) + RouteRailStyle.entries
        val iconOverrides: List<IconPackStyle?> = listOf(null) + IconPackStyle.entries

        var count = 0
        for (uiMode in UiMode.entries) {
            for (baseStyle in VisualStyle.entries) {
                val pack = ThemePackRegistry.get(baseStyle)
                for (card in cardOverrides) {
                    for (tabBar in tabBarOverrides) {
                        for (rail in railOverrides) {
                            for (icon in iconOverrides) {
                                count++
                                val profile = UxProfile(
                                    baseStyle = baseStyle,
                                    cardLayoutOverride = card,
                                    tabBarOverride = tabBar,
                                    routeRailOverride = rail,
                                    iconPackOverride = icon,
                                )
                                val resolved = ThemeResolver.resolve(uiMode, profile)
                                if (uiMode == UiMode.Elder) {
                                    assertEquals(UiMode.Elder, resolved.uiMode)
                                    assertEquals(VisualStyle.Material, resolved.baseStyle)
                                    assertFalse(resolved.supportsDynamicColor)
                                    assertEquals(CardLayoutStyle.StandardList, resolved.specs.layout.cardLayout)
                                    assertEquals(RouteRailStyle.ContinuousLine, resolved.specs.layout.routeRail)
                                    assertEquals(HeroStyle.Standard, resolved.specs.layout.heroStyle)
                                    assertEquals(PageStyle.Standard, resolved.specs.layout.pageStyle)
                                    assertEquals(TabBarStyle.ClassicDocked, resolved.tabBar)
                                    assertEquals(IconPackStyle.LineVector, resolved.iconPack)
                                    assertEquals(ElderDimens, resolved.tokens.dimens)
                                } else {
                                    assertEquals(UiMode.Standard, resolved.uiMode)
                                    assertEquals(baseStyle, resolved.baseStyle)
                                    assertEquals(pack.supportsDynamicColor, resolved.supportsDynamicColor)
                                    assertEquals(card ?: pack.defaultCardLayout, resolved.specs.layout.cardLayout)
                                    assertEquals(rail ?: pack.defaultRouteRail, resolved.specs.layout.routeRail)
                                    assertEquals(pack.defaultHeroStyle, resolved.specs.layout.heroStyle)
                                    assertEquals(pack.pageStyle, resolved.specs.layout.pageStyle)
                                    assertEquals(tabBar ?: pack.defaultTabBar, resolved.tabBar)
                                    assertEquals(icon ?: pack.defaultIconPack, resolved.iconPack)
                                    assertEquals(pack.surface, resolved.specs.surface)
                                    assertEquals(pack.controls, resolved.specs.controls)
                                    assertEquals(pack.motion, resolved.specs.motion)
                                }
                            }
                        }
                    }
                }
            }
        }
        assertEquals(324, count)
    }
}

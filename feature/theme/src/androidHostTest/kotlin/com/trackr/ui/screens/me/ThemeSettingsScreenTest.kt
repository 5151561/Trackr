package com.trackr.ui.screens.me

import com.trackr.core.designsystem.resources.Res as DsRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackr.core.designsystem.theme.*
import com.trackr.core.model.*
import com.trackr.core.testing.FakeSettingsRepository
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeSettingsScreenTest {
    @get:Rule val rule = createComposeRule()
    private val settings = FakeSettingsRepository()

    private fun show(system: SystemThemeColors? = null) {
        val vm = ThemeSettingsViewModel(settings)
        rule.setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            TrackrTheme(themeMode = state.mode, themeColors = state.colors, uxProfile = state.uxProfile) {
                ThemeSettingsScreen(state, vm::onEvent, systemColors = system)
            }
        }
    }
    private fun scrollTo(matcher: SemanticsMatcher) = rule.onNodeWithTag("theme_settings").performScrollToNode(matcher)

    @Test
    fun invalidHexKeepsLastValidColorAndDisplaysError() {
        show()
        scrollTo(hasTestTag("theme_source_Custom"))
        rule.onNodeWithTag("theme_source_Custom").performClick()
        scrollTo(hasTestTag("theme_hex"))
        rule.onNodeWithTag("theme_hex").performTextReplacement("#CF304A")
        assertEquals(0xCF304A, settings.themeColors.value.customRgb)
        rule.onNodeWithTag("theme_hex").performTextReplacement("#XYZ")
        assertEquals(0xCF304A, settings.themeColors.value.customRgb)
        scrollTo(hasTestTag("theme_hex_error"))
        rule.onNodeWithTag("theme_hex_error").assertIsDisplayed()
    }

    @Test
    fun switchingPreset_keepsOneEditorAndCoarseOverrides() {
        show()
        for (preset in listOf(VisualStyle.Nothing, VisualStyle.Material)) {
            val tag = "theme_visual_${preset.name}"
            scrollTo(hasTestTag(tag))
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag(tag).assertIsDisplayed()
            rule.onNodeWithTag("theme_open_components").assertDoesNotExist()
            for (prefix in listOf("theme_tab_bar", "theme_icon_pack", "theme_route_rail")) {
                scrollTo(hasTestTag("${prefix}_${when (prefix) {
                    "theme_tab_bar" -> TabBarStyle.ClassicDocked.name
                    "theme_icon_pack" -> IconPackStyle.LineVector.name
                    else -> RouteRailStyle.ContinuousLine.name
                }}"))
                rule.onNodeWithTag("${prefix}_${when (prefix) {
                    "theme_tab_bar" -> TabBarStyle.FloatingCapsule.name
                    "theme_icon_pack" -> IconPackStyle.PixelDotMatrix.name
                    else -> RouteRailStyle.DottedMatrix.name
                }}").assertExists()
            }
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp")
    fun narrowPresetTiles_stackAndRemainSelectable() {
        settings.setUxProfile(UxProfile.NothingOs)
        show()
        scrollTo(hasTestTag("theme_visual_Material"))
        val active = rule.onNodeWithTag("theme_visual_Nothing").getUnclippedBoundsInRoot()
        val material = rule.onNodeWithTag("theme_visual_Material")
        assertTrue(active.bottom < material.getUnclippedBoundsInRoot().top)
        material.performClick()
        rule.waitForIdle()
        assertEquals(UxProfile.MaterialDefault, settings.uxProfile.value)
    }

    @Test
    fun switchingLayout_preservesSemanticSectionAnchor() {
        show()
        // 在 Material 布局滚到视觉主题并切换到 Nothing
        scrollTo(hasTestTag("theme_visual_Nothing"))
        rule.onNodeWithTag("theme_visual_Nothing").performClick()
        rule.waitForIdle()
        // 切到 Dashboard 后仍停留在预设方案区域，而不是回顶或错位
        rule.onNodeWithTag("theme_visual_Nothing").assertIsDisplayed()
        rule.onNodeWithTag("theme_visual_Material").assertIsDisplayed()

        // 在 Dashboard 布局点击 Material 切回，仍停留在视觉主题区域附近
        rule.onNodeWithTag("theme_visual_Material").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("theme_visual_Material").assertIsDisplayed()
    }

    @Test
    fun materialPaletteOnBento_keepsUnselectedTilesVisibleInLightAndDark() {
        settings.setUxProfile(UxProfile.NothingOs)
        show()
        scrollTo(hasTestTag("theme_palette_Material"))
        rule.onNodeWithTag("theme_palette_Material").performClick()
        rule.waitForIdle()
        assertEquals(UxProfile.NothingOs.copy(paletteOverride = VisualStyle.Material), settings.uxProfile.value)

        fun checkTile(tag: String, selected: Boolean): Color {
            scrollTo(hasTestTag(tag))
            val tile = rule.onNodeWithTag(tag).performScrollTo()
            if (selected) tile.assertIsSelected() else tile.assertIsNotSelected()
            val bounds = tile.fetchSemanticsNode().boundsInRoot
            val image = rule.onRoot().captureToImage().toPixelMap()
            // 取圆角之间、文字左侧的内边距，和同一行页面底色对比。
            val y = bounds.center.y.toInt()
            val fill = image[(bounds.left + bounds.width * .05f).toInt(), y]
            assertNotEquals(tag, image[0, y], fill)
            return fill
        }

        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            settings.setThemeMode(mode)
            rule.waitForIdle()
            val normal = checkTile("theme_visual_Material", selected = false)
            assertNotEquals(normal, checkTile("theme_visual_Nothing", selected = true))
            assertEquals(normal, checkTile("theme_palette_Nothing", selected = false))
            assertEquals(normal, checkTile("theme_appearance_Material", selected = false))
        }
    }

    @Test
    fun motionToggles_updateUxProfileAndPersistAcrossThemeSwitch() {
        show()
        scrollTo(hasTestTag("theme_shared_elements_switch"))
        rule.onNodeWithTag("theme_shared_elements_switch").performClick()
        scrollTo(hasTestTag("theme_micro_motion_switch"))
        rule.onNodeWithTag("theme_micro_motion_switch").performClick()
        assertEquals(false, settings.uxProfile.value.sharedElementsOverride)
        assertEquals(false, settings.uxProfile.value.microMotionOverride)

        // 切换到 Nothing 主题时保留用户的动效开关选择
        scrollTo(hasTestTag("theme_visual_Nothing"))
        rule.onNodeWithTag("theme_visual_Nothing").performClick()
        rule.waitForIdle()
        assertEquals(VisualStyle.Nothing, settings.uxProfile.value.baseStyle)
        assertEquals(false, settings.uxProfile.value.sharedElementsOverride)
        assertEquals(false, settings.uxProfile.value.microMotionOverride)

        // Dashboard 布局下同样可以重新开启
        scrollTo(hasTestTag("theme_shared_elements_switch"))
        rule.onNodeWithTag("theme_shared_elements_switch").performClick()
        assertNull(settings.uxProfile.value.sharedElementsOverride)
    }

    @Test
    fun picker_appliesCoarseOverridesAndPalette() {
        show()
        fun choose(tag: String) {
            scrollTo(hasTestTag(tag))
            rule.onNodeWithTag(tag).performClick()
        }
        choose("theme_tab_bar_FloatingCapsule")
        choose("theme_icon_pack_PixelDotMatrix")
        choose("theme_route_rail_DottedMatrix")
        choose("theme_appearance_Nothing")
        assertEquals(VisualStyle.Nothing, settings.uxProfile.value.appearanceOverride)
        assertNull(settings.uxProfile.value.paletteOverride)
        choose("theme_palette_Nothing")
        val profile = settings.uxProfile.value
        assertEquals(VisualStyle.Material, profile.baseStyle)
        assertEquals(VisualStyle.Nothing, profile.paletteOverride)
        assertEquals(TabBarStyle.FloatingCapsule, profile.tabBarOverride)
        assertEquals(IconPackStyle.PixelDotMatrix, profile.iconPackOverride)
        assertEquals(RouteRailStyle.DottedMatrix, profile.routeRailOverride)
        scrollTo(hasTestTag("theme_fixed_palette_notice"))
        choose("theme_visual_Nothing")
        choose("theme_palette_Material")
        scrollTo(hasTestTag("theme_seed_Teal"))
        assertEquals(VisualStyle.Nothing, settings.uxProfile.value.baseStyle)
    }
}

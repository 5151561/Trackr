package com.trackr.ui.screens.me

import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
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
    fun dashboard_tilesMatchAndRailSwitchTogglesBothDirections() {
        val state = androidx.compose.runtime.mutableStateOf(MeUiState())
        val events = mutableListOf<MeEvent>()
        rule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                MeScreen(state.value, { event ->
                    events += event
                    if (event is MeEvent.SetRailMode) state.value = state.value.copy(railMode = event.mode)
                })
            }
        }
        rule.onNodeWithText("THEME & UX").assertIsDisplayed()
        val rail = rule.onNodeWithTag("me_rail_tile")
        val elder = rule.onNodeWithTag("me_elder_tile")
        val railBounds = rail.getUnclippedBoundsInRoot()
        val elderBounds = elder.getUnclippedBoundsInRoot()
        assertEquals(railBounds.top, elderBounds.top)
        assertEquals(railBounds.bottom, elderBounds.bottom)
        assertEquals((railBounds.right - railBounds.left).value, (elderBounds.right - elderBounds.left).value, 1f)
        rail.assertIsOff().performClick()
        rail.assertIsOn().performClick()
        rail.assertIsOff()
        elder.assertIsOff().performClick()
        assertEquals(listOf(MeEvent.SetRailMode(RailMode.Vertical), MeEvent.SetRailMode(RailMode.Horizontal),
            MeEvent.SetElderMode(true)), events)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp")
    fun dashboard_previewShowsTransitInfoAndRespondsToOverrides() {
        settings.setUxProfile(UxProfile.NothingOs)
        show()
        for (label in listOf("我的收藏", "M204", "往 深圳湾口岸", "M103 · 往 高新园总站", "末班已过",
            "开始追踪", "乘车码", "BUS", "ROUTE", "TIMER", "ME")) {
            rule.onNodeWithText(label).assertIsDisplayed()
        }
        rule.onNodeWithTag("theme_preview_rail_DottedMatrix").assertIsDisplayed()
        rule.onNodeWithTag("theme_preview_floating_tab_bar").assertIsDisplayed()
        rule.runOnIdle {
            settings.setUxProfile(UxProfile.NothingOs.copy(tabBarOverride = TabBarStyle.ClassicDocked,
                routeRailOverride = RouteRailStyle.ContinuousLine, cardLayoutOverride = CardLayoutStyle.StandardList))
        }
        rule.onNodeWithTag("theme_preview_rail_ContinuousLine").assertIsDisplayed()
        rule.onNodeWithTag("theme_preview_classic_tab_bar").assertIsDisplayed()
        rule.onNodeWithTag("theme_preview_floating_tab_bar").assertDoesNotExist()
        rule.onNodeWithTag("theme_preview_subtitle").assertTextEquals("NOTHING · LIST · DOCK")
    }

    @Test
    fun dashboard_profileUpdatesAndResetsOnlyOverrides() {
        show()
        scrollTo(hasTestTag("theme_visual_Nothing"))
        rule.onNodeWithTag("theme_visual_Nothing").performClick()
        scrollTo(hasTestTag("theme_card_layout_StandardList"))
        rule.onNodeWithTag("theme_card_layout_StandardList").performClick()
        assertEquals(CardLayoutStyle.StandardList, settings.uxProfile.value.cardLayoutOverride)
        rule.onNodeWithTag("theme_reset_overrides").performClick()
        assertEquals(UxProfile.NothingOs, settings.uxProfile.value)
    }

    @Test
    fun allNineStylesAreAvailableWithoutExpanding() {
        show()
        scrollTo(hasTestTag("theme_seed_Teal"))
        rule.onNodeWithTag("theme_seed_Teal").performClick()
        assertEquals(ThemeSeed.Teal, settings.themeColors.value.preset)
        scrollTo(hasTestTag("theme_style_Expressive"))
        rule.onNodeWithTag("theme_style_Expressive").performClick()
        scrollTo(hasTestTag("theme_style_Monochrome"))
        rule.onNodeWithTag("theme_style_Monochrome").performClick()
        assertEquals(ThemeColorStyle.Monochrome, settings.themeColors.value.style)
        rule.onNodeWithTag("theme_more").assertDoesNotExist()
        ThemeColorStyle.entries.forEach { rule.onNodeWithTag("theme_style_${it.name}").assertExists() }
    }

    @Test
    fun systemFollowingHidesStylePickerAndSystemSeedReenablesIt() {
        val system = SystemThemeColors(generatedThemeColorScheme(Color.Green, ThemeColorStyle.Neutral, false), generatedThemeColorScheme(Color.Green, ThemeColorStyle.Neutral, true), Color.Red, Color.Green, Color.Blue)
        show(system)
        scrollTo(hasTestTag("theme_source_System"))
        rule.onNodeWithTag("theme_source_System").performClick()
        scrollTo(hasTestTag("theme_system_managed"))
        rule.onNodeWithTag("theme_style_TonalSpot").assertDoesNotExist()
        scrollTo(hasTestTag("theme_seed_Tertiary"))
        rule.onNodeWithTag("theme_seed_Tertiary").performClick()
        assertFalse(settings.themeColors.value.followSystem)
        assertEquals(SystemThemeSeed.Tertiary, settings.themeColors.value.systemSeed)
        scrollTo(hasTestTag("theme_style_TonalSpot"))
        rule.onNodeWithTag("theme_style_TonalSpot").assertIsDisplayed()
    }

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
    fun switchingToNothingHidesDynamicColorsAndShowsFixedPaletteNotice() {
        show()
        scrollTo(hasTestTag("theme_visual_Nothing"))
        rule.onNodeWithTag("theme_visual_Nothing").performClick()
        assertEquals(VisualStyle.Nothing, settings.uxProfile.value.baseStyle)
        scrollTo(hasTestTag("theme_fixed_palette_notice"))
        rule.onNodeWithTag("theme_fixed_palette_notice").assertIsDisplayed()
        rule.onNodeWithTag("theme_seed_Teal").assertDoesNotExist()
        scrollTo(hasTestTag("theme_preview_floating_tab_bar"))
        rule.onNodeWithTag("theme_preview_floating_tab_bar").assertIsDisplayed()
    }

    @Test
    fun semanticAnchorMapping_alignsMaterialAndDashboardSections() {
        assertEquals(ThemeSettingsSection.Preview, themeSettingsSectionForKey("preview"))
        assertEquals(ThemeSettingsSection.VisualStyle, themeSettingsSectionForKey("visual_style"))
        assertEquals(ThemeSettingsSection.VisualStyle, themeSettingsSectionForKey("profiles"))
        assertEquals(ThemeSettingsSection.Components, themeSettingsSectionForKey("route_rail"))
        assertEquals(ThemeSettingsSection.Components, themeSettingsSectionForKey("components"))
        assertEquals(ThemeSettingsSection.Appearance, themeSettingsSectionForKey("mode"))
        assertEquals(ThemeSettingsSection.Colors, themeSettingsSectionForKey("colors"))

        assertEquals(1, themeSettingsIndexForSection(ThemeSettingsSection.VisualStyle, dashboard = true))
        assertEquals(3, themeSettingsIndexForSection(ThemeSettingsSection.Components, dashboard = true))
        assertEquals(6, themeSettingsIndexForSection(ThemeSettingsSection.Appearance, dashboard = true))
        assertEquals(2, themeSettingsIndexForSection(ThemeSettingsSection.VisualStyle, dashboard = false))
        assertEquals(3, themeSettingsIndexForSection(ThemeSettingsSection.Components, dashboard = false))
        assertEquals(1, themeSettingsIndexForSection(ThemeSettingsSection.Appearance, dashboard = false))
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
}

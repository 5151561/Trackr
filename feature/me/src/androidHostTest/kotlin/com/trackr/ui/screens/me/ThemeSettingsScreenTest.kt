package com.trackr.ui.screens.me

import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.action_back
import org.jetbrains.compose.resources.stringResource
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

    private var backLabel = ""
    private val components = androidx.compose.runtime.mutableStateOf(false)

    private fun openComponents() {
        scrollTo(hasTestTag("theme_open_components"))
        rule.onNodeWithTag("theme_open_components").performClick()
        rule.onNodeWithTag("theme_components_list").assertIsDisplayed()
    }

    private fun back() {
        rule.onNodeWithContentDescription(backLabel).performClick()
        rule.onNodeWithTag("theme_settings").assertIsDisplayed()
    }

    private fun show(system: SystemThemeColors? = null) {
        val vm = ThemeSettingsViewModel(settings)
        rule.setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            TrackrTheme(themeMode = state.mode, themeColors = state.colors, uxProfile = state.uxProfile) {
                backLabel = stringResource(DsRes.string.action_back)
                val dispatch: (ThemeSettingsEvent) -> Unit = {
                    when (it) {
                        ThemeSettingsEvent.OpenComponents -> components.value = true
                        ThemeSettingsEvent.Back -> components.value = false
                        else -> vm.onEvent(it)
                    }
                }
                if (components.value) ThemeComponentsScreen(state, dispatch)
                else ThemeSettingsScreen(state, dispatch, systemColors = system)
            }
        }
    }
    private fun scrollTo(matcher: SemanticsMatcher) = rule.onNodeWithTag(
        if (components.value) "theme_components_list" else "theme_settings"
    ).performScrollToNode(matcher)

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
                routeRailOverride = RouteRailStyle.ContinuousLine))
        }
        rule.onNodeWithTag("theme_preview_rail_ContinuousLine").assertIsDisplayed()
        rule.onNodeWithTag("theme_preview_classic_tab_bar").assertIsDisplayed()
        rule.onNodeWithTag("theme_preview_floating_tab_bar").assertDoesNotExist()
        rule.onNodeWithTag("theme_preview_subtitle").assertTextEquals("NOTHING · DOCK")
    }

    @Test
    fun dashboard_profileUpdatesAndResetsOnlyOverrides() {
        show()
        scrollTo(hasTestTag("theme_visual_Nothing"))
        rule.onNodeWithTag("theme_visual_Nothing").performClick()
        openComponents()
        rule.onNodeWithTag("theme_group_Common").performClick()
        scrollTo(hasTestTag("theme_route_rail_ContinuousLine"))
        rule.onNodeWithTag("theme_route_rail_ContinuousLine").performClick()
        assertEquals(RouteRailStyle.ContinuousLine, settings.uxProfile.value.routeRailOverride)
        back()
        scrollTo(hasTestTag("theme_reset_overrides"))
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
    fun switchingPreset_keepsOneEditorAndAllComponentChoices() {
        show()
        for (preset in listOf(VisualStyle.Nothing, VisualStyle.Material)) {
            val tag = "theme_visual_${preset.name}"
            scrollTo(hasTestTag(tag))
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag(tag).assertIsDisplayed()
            rule.onNodeWithTag("theme_Favorites_Bento").assertDoesNotExist()
            openComponents()
            val groups = mapOf(
                "Home" to "Favorites Nearby HomeHeader QuickActions TransitCode CityPicker",
                "Common" to "Capsule TopBar ActionBar Switch Hero",
                "Transit" to "StopBoard LinePanel RouteSearch RouteResults RouteEditor RouteLegs",
                "More" to "SettingsRows Display FavoriteEditor Schedule ReminderForm",
            )
            assertEquals(ComponentSlot.entries.map { it.name }.sorted(), groups.values.flatMap { it.split(" ") }.sorted())
            for ((category, slots) in groups) {
                rule.onNodeWithTag("theme_group_$category").performClick()
                for (slot in slots.split(" ")) {
                    scrollTo(hasTestTag("theme_${slot}_Classic"))
                    rule.onNodeWithTag("theme_${slot}_Bento").assertExists()
                }
            }
            back()
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp")
    fun bentoSettingsOnMaterial_showFullPresetTilesAndMoveSelectionFirst() {
        settings.setUxProfile(UxProfile.MaterialDefault.copy(
            components = mapOf(ComponentSlot.SettingsRows to ComponentStyle.Bento),
        ))
        show()
        fun checkTiles(first: String, second: String) {
            scrollTo(hasTestTag("theme_visual_$first"))
            val active = rule.onNodeWithTag("theme_visual_$first").assertIsSelected().assertHasClickAction()
            val other = rule.onNodeWithTag("theme_visual_$second").assertIsNotSelected().assertHasClickAction()
            active.assert(hasText("ACTIVE"))
            other.assert(hasText("DEFAULT"))
            val left = active.getUnclippedBoundsInRoot()
            val right = other.getUnclippedBoundsInRoot()
            assertTrue(left.right < right.left)
            assertEquals(left.top, right.top)
            assertEquals(left.bottom, right.bottom)
            assertTrue((left.bottom - left.top).value >= 90f)
            rule.onNodeWithTag("theme_visual_Nothing").assert(hasText("纯色磁贴 · 像素点阵"))
            rule.onNodeWithTag("theme_visual_Material").assert(hasText("动态配色 · 标准列表"))
        }
        checkTiles("Material", "Nothing")
        rule.onNodeWithTag("theme_visual_Nothing").performClick()
        checkTiles("Nothing", "Material")
        assertEquals(UxProfile.NothingOs, settings.uxProfile.value)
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
    fun classicSettingsOnNothing_keepSegmentedPresetActions() {
        settings.setUxProfile(UxProfile.NothingOs.copy(
            components = mapOf(ComponentSlot.SettingsRows to ComponentStyle.Classic),
        ))
        show()
        scrollTo(hasTestTag("theme_visual_Material"))
        val material = rule.onNodeWithTag("theme_visual_Material").assertIsNotSelected()
        val nothing = rule.onNodeWithTag("theme_visual_Nothing").assertIsSelected()
        rule.onNodeWithText("ACTIVE").assertDoesNotExist()
        assertTrue(material.getUnclippedBoundsInRoot().left < nothing.getUnclippedBoundsInRoot().left)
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
    fun motionBackgroundAndInsets_followSettingsRowsIndependentlyOfSwitches() {
        show()
        fun checkRows(profile: UxProfile, card: Boolean) {
            settings.setUxProfile(profile)
            rule.waitForIdle()
            scrollTo(hasTestTag("theme_open_components"))
            val edge = rule.onNodeWithTag("theme_open_components").getUnclippedBoundsInRoot().right
            for (tag in listOf("theme_shared_elements_switch", "theme_micro_motion_switch")) {
                scrollTo(hasTestTag(tag))
                val toggle = rule.onNodeWithTag(tag).performScrollTo()
                val inset = edge - toggle.getUnclippedBoundsInRoot().right
                assertEquals(if (card) 16f else 0f, inset.value, 1f)
                // 取文字和开关之间的空白，与同一高度的页面边缘比较。
                val pixels = rule.onRoot().captureToImage().toPixelMap()
                val y = toggle.fetchSemanticsNode().boundsInRoot.center.y.toInt()
                val background = pixels[0, y]
                val row = pixels[pixels.width * 2 / 3, y]
                if (!card) assertEquals(background, row)
                else if (profile == UxProfile.NothingOs) assertNotEquals(background, row)
            }
        }
        checkRows(UxProfile.MaterialDefault, card = false)
        checkRows(UxProfile.MaterialDefault.copy(
            components = mapOf(ComponentSlot.SettingsRows to ComponentStyle.Bento),
        ), card = true)
        checkRows(UxProfile.NothingOs, card = true)
        checkRows(UxProfile.NothingOs.copy(
            components = mapOf(ComponentSlot.SettingsRows to ComponentStyle.Classic),
        ), card = false)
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
    fun componentEditor_preservesPaletteAndMotionAndMixesItsOwnControls() {
        val original = UxProfile.MaterialDefault.copy(paletteOverride = VisualStyle.Nothing, microMotionOverride = false)
        settings.setUxProfile(original)
        show()
        rule.onNodeWithText("THEME & COLOR").assertDoesNotExist()
        openComponents()
        rule.onNodeWithTag("theme_group_More").performClick()
        rule.onNodeWithTag("theme_SettingsRows_Bento").performClick()
        back()
        scrollTo(hasTestTag("theme_open_components"))
        rule.onNodeWithText("MIX & MATCH").assertIsDisplayed()
        rule.onNodeWithText("THEME & COLOR").assertDoesNotExist()
        openComponents()
        scrollTo(hasTestTag("theme_reset_components"))
        rule.onNodeWithTag("theme_reset_components").performClick()
        assertEquals(original, settings.uxProfile.value)
    }

    @Test
    fun picker_appliesIndependentComponentsAndPalette() {
        show()
        fun choose(tag: String) {
            scrollTo(hasTestTag(tag))
            rule.onNodeWithTag(tag).performClick()
        }
        openComponents()
        choose("theme_Favorites_Bento")
        back()
        choose("theme_appearance_Nothing")
        assertEquals(VisualStyle.Nothing, settings.uxProfile.value.appearanceOverride)
        assertNull(settings.uxProfile.value.paletteOverride)
        choose("theme_palette_Nothing")
        val profile = settings.uxProfile.value
        assertEquals(VisualStyle.Material, profile.baseStyle)
        assertEquals(VisualStyle.Nothing, profile.paletteOverride)
        assertEquals(mapOf(ComponentSlot.Favorites to ComponentStyle.Bento), profile.components)
        scrollTo(hasTestTag("theme_fixed_palette_notice"))
        choose("theme_visual_Nothing")
        choose("theme_palette_Material")
        scrollTo(hasTestTag("theme_seed_Teal"))
        assertEquals(VisualStyle.Nothing, settings.uxProfile.value.baseStyle)
    }
}

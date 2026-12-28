package com.trackr.ui.screens.me

import com.trackr.core.data.theme.ThemeJsonImportResult
import com.trackr.core.network.provider.rule.RuleUrlFetchResult
import com.trackr.core.network.provider.rule.RuleUrlFetcher
import com.trackr.core.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CustomColorThemesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun createEditDuplicateAndDeleteThemes() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val notices = MeNotices()
        var seq = 1
        val vm = CustomColorThemesViewModel(settings, notices) { "theme_${seq++}" }

        val id = vm.createNewAndReturnId()
        assertEquals("theme_1", id)
        assertEquals("theme_1", settings.customColorThemes.value.activeId)

        // Setting a token different from base adds an override
        vm.onEvent(
            CustomColorThemesEvent.SetToken(
                id = "theme_1",
                dark = true,
                isTrackr = false,
                key = "background",
                rgb = 0x000000,
                baseRgb = 0x0F1115,
            )
        )
        assertEquals(0x000000, settings.customColorThemes.value.activeTheme?.dark?.get("background"))

        // Setting a token equal to base removes the override
        vm.onEvent(
            CustomColorThemesEvent.SetToken(
                id = "theme_1",
                dark = true,
                isTrackr = false,
                key = "background",
                rgb = 0x0F1115,
                baseRgb = 0x0F1115,
            )
        )
        assertNull(settings.customColorThemes.value.activeTheme?.dark?.get("background"))

        // Setting a Trackr semantic token works
        vm.onEvent(
            CustomColorThemesEvent.SetToken(
                id = "theme_1",
                dark = false,
                isTrackr = true,
                key = "go",
                rgb = 0x2B7A4B,
                baseRgb = 0x12924F,
            )
        )
        assertEquals(0x2B7A4B, settings.customColorThemes.value.activeTheme?.trackrLight?.get("go"))

        // Duplicate + Deactivate + Delete
        vm.onEvent(CustomColorThemesEvent.Duplicate("theme_1"))
        assertEquals(2, settings.customColorThemes.value.themes.size)

        vm.onEvent(CustomColorThemesEvent.Deactivate)
        assertNull(settings.customColorThemes.value.activeId)

        vm.onEvent(CustomColorThemesEvent.Delete("theme_1"))
        assertEquals(1, settings.customColorThemes.value.themes.size)
        assertEquals("theme_2", settings.customColorThemes.value.themes.first().id)
    }

    @Test
    fun importMtbJsonViaUrlSavesAndActivatesTheme() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val notices = MeNotices()
        val fakeFetcher = RuleUrlFetcher { _ ->
            RuleUrlFetchResult.Success(
                text = """
                    {
                      "seed": "#386A20",
                      "schemes": {
                        "light": {"primary": "#386A20"},
                        "dark": {"primary": "#9DD67D", "background": "#000000"}
                      }
                    }
                """.trimIndent(),
                displayName = "matcha.json",
            )
        }
        val vm = ThemeJsonIoViewModel(
            initialTab = "import",
            initialThemeId = null,
            settings = settings,
            notices = notices,
            ruleUrlFetcher = fakeFetcher,
            idGenerator = { "imported_1" },
        )

        vm.onEvent(ThemeJsonIoEvent.EditUrl("https://example.com/matcha.json"))
        vm.onEvent(ThemeJsonIoEvent.FetchUrl)
        advanceUntilIdle()

        val parsed = assertIs<ThemeJsonImportResult.Success>(vm.uiState.value.parsedImport)
        assertEquals("Material Theme Builder", parsed.formatLabel)

        vm.onEvent(ThemeJsonIoEvent.EditImportName("抹茶主题"))
        vm.onEvent(ThemeJsonIoEvent.SaveImportedTheme)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.closed)
        val saved = settings.customColorThemes.value.activeTheme
        assertNotNull(saved)
        assertEquals("imported_1", saved.id)
        assertEquals("抹茶主题", saved.name)
        assertEquals(0x386A20, saved.light["primary"])
        assertEquals(0x000000, saved.dark["background"])
    }
}

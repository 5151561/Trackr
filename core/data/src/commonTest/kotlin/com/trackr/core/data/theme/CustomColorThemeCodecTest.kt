package com.trackr.core.data.theme

import com.trackr.core.model.CustomColorThemeLibrary
import com.trackr.core.model.SavedColorTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomColorThemeCodecTest {

    @Test
    fun parseMaterialThemeBuilderJson() {
        val mtb = """
            {
              "description": "TYPE: CUSTOM",
              "seed": "#386A20",
              "schemes": {
                "light": {
                  "primary": "#386A20",
                  "onPrimary": "#FFFFFF",
                  "unknownFutureToken": "#123456"
                },
                "dark": {
                  "primary": "#9DD67D",
                  "background": "#FF11140F"
                }
              }
            }
        """.trimIndent()

        val result = CustomColorThemeCodec.parseThemeJson(mtb)
        val ok = assertIs<ThemeJsonImportResult.Success>(result)
        assertEquals("Material Theme Builder", ok.formatLabel)
        assertEquals("MTB 配色 (#386A20)", ok.name)
        assertEquals(0x386A20, ok.light["primary"])
        assertEquals(0xFFFFFF, ok.light["onPrimary"])
        assertNull(ok.light["unknownFutureToken"])
        assertEquals(0x9DD67D, ok.dark["primary"])
        assertEquals(0x11140F, ok.dark["background"])
        assertEquals(4, ok.totalCount)
    }

    @Test
    fun exportAndRoundTripTrackrJsonV1() {
        val theme = SavedColorTheme(
            id = "t1",
            name = "OLED 纯黑",
            light = mapOf("primary" to 0x112233),
            dark = mapOf("background" to 0x000000, "surface" to 0x000000),
            trackrLight = mapOf("go" to 0x12924F),
            trackrDark = mapOf("warn" to 0xFFB547),
        )
        val json = CustomColorThemeCodec.exportTrackrJson(
            theme = theme,
            baseLight = mapOf("primary" to 0x1F5FD6, "surface" to 0xFFFFFF),
            baseDark = mapOf("background" to 0x0F1115, "surface" to 0x181B21),
            baseTrackrLight = mapOf("go" to 0x12924F, "walk" to 0x8A929D),
            baseTrackrDark = mapOf("warn" to 0xFFB547, "walk" to 0x6B7380),
            fullExport = false,
        )

        val reparsed = assertIs<ThemeJsonImportResult.Success>(CustomColorThemeCodec.parseThemeJson(json))
        assertEquals("Trackr JSON v1", reparsed.formatLabel)
        assertEquals("OLED 纯黑", reparsed.name)
        assertEquals(mapOf("primary" to 0x112233), reparsed.light)
        assertEquals(mapOf("background" to 0x000000, "surface" to 0x000000), reparsed.dark)
        assertEquals(mapOf("go" to 0x12924F), reparsed.trackrLight)
        assertEquals(mapOf("warn" to 0xFFB547), reparsed.trackrDark)
    }

    @Test
    fun exportFullIncludesBaseTokensAndMtbFormatRoundTrips() {
        val theme = SavedColorTheme(
            id = "t2",
            name = "测试主题",
            dark = mapOf("background" to 0x000000),
        )
        val mtbJson = CustomColorThemeCodec.exportMtbJson(
            theme = theme,
            baseLight = mapOf("primary" to 0x1F5FD6, "surface" to 0xFFFFFF),
            baseDark = mapOf("primary" to 0x8AB0FF, "background" to 0x0F1115),
        )
        val parsed = assertIs<ThemeJsonImportResult.Success>(CustomColorThemeCodec.parseThemeJson(mtbJson))
        assertEquals("Material Theme Builder", parsed.formatLabel)
        assertEquals(0x1F5FD6, parsed.light["primary"])
        assertEquals(0x000000, parsed.dark["background"])
        assertEquals(0x8AB0FF, parsed.dark["primary"])
    }

    @Test
    fun parseRejectsInvalidJsonAndEmptyTokens() {
        assertIs<ThemeJsonImportResult.Error>(CustomColorThemeCodec.parseThemeJson("{broken"))
        assertIs<ThemeJsonImportResult.Error>(CustomColorThemeCodec.parseThemeJson("""{"foo": "bar"}"""))
        assertIs<ThemeJsonImportResult.Error>(CustomColorThemeCodec.parseThemeJson("""{"light": {"primary": "not-a-color"}}"""))
    }

    @Test
    fun libraryEncodeDecodeIsTolerant() {
        val library = CustomColorThemeLibrary(
            activeId = "a",
            themes = listOf(
                SavedColorTheme(id = "a", name = "主题 A", dark = mapOf("background" to 0x000000)),
                SavedColorTheme(id = "b", name = "主题 B", trackrLight = mapOf("go" to 0x00FF00)),
            ),
        )
        val encoded = CustomColorThemeCodec.encodeLibrary(library)
        val decoded = CustomColorThemeCodec.decodeLibrary(encoded)
        assertEquals(library, decoded)

        val broken = CustomColorThemeCodec.decodeLibrary("{not valid json")
        assertTrue(broken.themes.isEmpty())
        assertNull(broken.activeId)
    }
}

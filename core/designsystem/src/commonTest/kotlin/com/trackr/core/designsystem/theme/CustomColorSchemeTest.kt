package com.trackr.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CustomColorSchemeTest {

    @Test
    fun colorSchemeOverridesAndTokenMapRoundTrip() {
        val overridden = DarkColorScheme.applyTokenOverrides(
            mapOf(
                "background" to 0x000000,
                "surface" to 0x010203,
                "primary" to 0xCBA6F7,
            )
        )
        assertEquals(Color(0xFF000000), overridden.background)
        assertEquals(Color(0xFF010203), overridden.surface)
        assertEquals(Color(0xFFCBA6F7), overridden.primary)
        // Untouched token preserves base value
        assertEquals(DarkColorScheme.error, overridden.error)

        val map = overridden.toTokenMap()
        assertEquals(0x000000, map["background"])
        assertEquals(0x010203, map["surface"])
        assertEquals(0xCBA6F7, map["primary"])
    }

    @Test
    fun trackrColorsOverridesAndTokenMapRoundTrip() {
        val overridden = LightTrackrColors.applyTokenOverrides(
            mapOf(
                "go" to 0x2B7A4B,
                "warn" to 0xDF8E1D,
            )
        )
        assertEquals(Color(0xFF2B7A4B), overridden.go)
        assertEquals(Color(0xFFDF8E1D), overridden.warn)
        assertEquals(LightTrackrColors.walk, overridden.walk)

        val map = overridden.toTokenMap()
        assertEquals(0x2B7A4B, map["go"])
        assertEquals(0xDF8E1D, map["warn"])
    }

    @Test
    fun wcagContrastRatioComputesExtremesAccurately() {
        val blackWhite = wcagContrastRatio(Color.Black, Color.White)
        assertTrue(blackWhite in 20.9f..21.1f, "Expected ~21:1, got $blackWhite")

        val identical = wcagContrastRatio(Color(0xFF1F5FD6), Color(0xFF1F5FD6))
        assertTrue(identical in 0.99f..1.01f, "Expected 1:1, got $identical")
    }
}

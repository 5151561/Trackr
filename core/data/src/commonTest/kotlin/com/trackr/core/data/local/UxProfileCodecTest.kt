package com.trackr.core.data.local

import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UxProfileCodecTest {

    @Test
    fun roundTrip_presetsAndCustomOverrides() {
        val cases = listOf(
            UxProfile.MaterialDefault,
            UxProfile.NothingOs,
            UxProfile(
                baseStyle = VisualStyle.Nothing,
                tabBarOverride = TabBarStyle.FloatingCapsule,
                routeRailOverride = RouteRailStyle.DottedMatrix,
                iconPackOverride = IconPackStyle.PixelDotMatrix,
                sharedElementsOverride = false,
                microMotionOverride = false,
            ),
            UxProfile(
                baseStyle = VisualStyle.Material,
                appearanceOverride = VisualStyle.Nothing,
                sharedElementsOverride = true,
                microMotionOverride = false,
            ),
            UxProfile(
                baseStyle = VisualStyle.Nothing,
                sharedElementsOverride = null,
                microMotionOverride = true,
            ),
        )
        for (profile in cases) {
            val encoded = UxProfileCodec.encode(profile)
            assertEquals(profile, UxProfileCodec.decode(encoded))
        }
    }

    @Test
    fun decode_legacyJsonWithoutMotionFlags_defaultsMotionOverridesToNull() {
        val raw = """
            {
              "base_style": "nothing",
              "tab_bar": "floating_capsule"
            }
        """.trimIndent()
        val decoded = UxProfileCodec.decode(raw)
        assertEquals(
            UxProfile(
                baseStyle = VisualStyle.Nothing,
                tabBarOverride = TabBarStyle.FloatingCapsule,
                sharedElementsOverride = null,
                microMotionOverride = null,
            ),
            decoded,
        )
    }

    @Test
    fun decode_malformedMotionFlags_fallsBackPerFieldWithoutBreakingOtherFields() {
        val raw = """
            {
              "base_style": "nothing",
              "card_layout": "bento_tiles",
              "shared_elements": "false",
              "micro_motion": 1
            }
        """.trimIndent()
        val decoded = UxProfileCodec.decode(raw)
        assertEquals(
            UxProfile(
                baseStyle = VisualStyle.Nothing,
                sharedElementsOverride = null,
                microMotionOverride = null,
            ),
            decoded,
        )
    }

    @Test
    fun decode_unknownOverrideFallsBackPerFieldWithoutLosingValidFields() {
        val raw = """
            {
              "base_style": "nothing",
              "tab_bar": "floating_capsule",
              "icon_pack": "future_3d_pack",
              "future_extra_key": 42
            }
        """.trimIndent()

        val decoded = UxProfileCodec.decode(raw)
        assertEquals(
            UxProfile(
                baseStyle = VisualStyle.Nothing,
                tabBarOverride = TabBarStyle.FloatingCapsule,
                routeRailOverride = null,
                iconPackOverride = null,
            ),
            decoded,
        )
    }

    @Test
    fun decode_unknownBaseStyleFallsBackToMaterialWhilePreservingOverrides() {
        val raw = """
            {
              "base_style": "future_eink",
              "card_layout": "bento_tiles",
              "route_rail": "dotted_matrix"
            }
        """.trimIndent()

        val decoded = UxProfileCodec.decode(raw)
        assertEquals(
            UxProfile(
                baseStyle = VisualStyle.Material,
                tabBarOverride = null,
                routeRailOverride = RouteRailStyle.DottedMatrix,
                iconPackOverride = null,
            ),
            decoded,
        )
    }

    @Test
    fun decode_nullBlankMalformedOrNonObjectFallsBackToMaterialDefault() {
        assertEquals(UxProfile.MaterialDefault, UxProfileCodec.decode(null))
        assertEquals(UxProfile.MaterialDefault, UxProfileCodec.decode(""))
        assertEquals(UxProfile.MaterialDefault, UxProfileCodec.decode("   "))
        assertEquals(UxProfile.MaterialDefault, UxProfileCodec.decode("{broken json"))
        assertEquals(UxProfile.MaterialDefault, UxProfileCodec.decode("[]"))
        assertEquals(UxProfile.MaterialDefault, UxProfileCodec.decode("\"nothing\""))
    }

    @Test
    fun withBaseStyleAndResetOverrides_clearOverrides() {
        val customized = UxProfile(
            baseStyle = VisualStyle.Material,
            tabBarOverride = TabBarStyle.FloatingCapsule,
            iconPackOverride = IconPackStyle.PixelDotMatrix,
        )
        assertTrue(customized.hasOverrides)

        val switched = customized.withBaseStyle(VisualStyle.Nothing)
        assertEquals(UxProfile.NothingOs, switched)
        assertFalse(switched.hasOverrides)

        val reset = customized.resetOverrides()
        assertEquals(UxProfile.MaterialDefault, reset)
        assertFalse(reset.hasOverrides)
    }

    @Test
    fun legacyComponentsAndColumnsAreIgnoredWhileCoarseOverridesRoundTrip() {
        val chosen = UxProfile.NothingOs.copy(
            paletteOverride = VisualStyle.Material,
            appearanceOverride = VisualStyle.Material,
            tabBarOverride = TabBarStyle.ClassicDocked,
            routeRailOverride = RouteRailStyle.ContinuousLine,
            iconPackOverride = IconPackStyle.LineVector,
        )
        assertEquals(chosen, UxProfileCodec.decode(UxProfileCodec.encode(chosen)))
        for (old in listOf("standard_list", "bento_tiles")) {
            val json = """{"base_style":"nothing","card_layout":"$old","palette":"material","appearance":"material",
                "tab_bar":"classic_docked","route_rail":"continuous_line","icon_pack":"line_vector",
                "components":{"favorites":"classic","nearby":"unknown","future":"bento"}}"""
            assertEquals(chosen, UxProfileCodec.decode(json))
        }
    }
}

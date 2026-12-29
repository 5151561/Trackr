package com.trackr.core.designsystem.theme

import com.trackr.core.model.ComponentStyle
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.trackr.core.model.ThemeColorSource
import com.trackr.core.model.ThemeColors
import com.trackr.core.model.ThemeSeed
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import com.trackr.core.model.IconPackStyle
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.resources.Res
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 设计稿 v3 Token：固定 v3 蓝（不随壁纸）、语义色、旧名别名、字号、圆角、尺寸、Compose 资源。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34]) // Android 12+ 才有动态取色，确认这里不用
class TrackrThemeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun elder_largerTypeAnd64dpTouchTarget() {
        var etaSize = 0.sp
        var itemSize = 0.sp
        var bodySize = 0.sp
        var smallest = 100.sp
        var minTouch = 0.dp
        var dimens: TrackrDimens? = null
        var mode: UiMode? = null
        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Elder, darkTheme = false) {
                val t = MaterialTheme.typography
                etaSize = t.eta.fontSize
                itemSize = t.item.fontSize
                bodySize = t.bodyMedium.fontSize
                smallest = listOf(t.bodySmall, t.labelSmall, t.labelMedium, t.titleSmall)
                    .minOf { it.fontSize.value }.sp
                minTouch = LocalMinimumInteractiveComponentSize.current
                dimens = TrackrTheme.dimens
                mode = TrackrTheme.uiMode
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(56.sp, etaSize)
        assertEquals(22.sp, itemSize)
        assertEquals(20.sp, bodySize)
        assertEquals(18.sp, smallest) // 长辈版不出现 18sp 以下
        assertEquals(64.dp, minTouch)
        assertEquals(64.dp, dimens!!.minTouchTarget)
        assertEquals(16.dp, dimens!!.screenPadding)
        assertEquals(UiMode.Elder, mode)
    }

    @Test
    fun arrivedBusContent_isReadableAcrossThemesAndModes() {
        for (mode in UiMode.entries) {
            for (style in VisualStyle.entries) {
                val tokens = ThemeResolver.resolve(mode, UxProfile(baseStyle = style)).tokens
                for (dark in listOf(false, true)) {
                    val bus = legacyBusColors(tokens.colors(dark), tokens.colorScheme(dark))
                    assertTrue(
                        "$mode $style dark=$dark 到站图标和文字的对比度应至少为 4.5",
                        contrast(bus.busArrivedContent, bus.busArrivingAmber) >= 4.5
                    )
                }
            }
        }
    }

    /** WCAG 对比度 */
    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }

    @Test
    fun elderMode_overridesNothingProfileAndPreservesAccessibilityDefaults() {
        var minTouch = 0.dp
        var primary = Color.Unspecified
        var favorites: ComponentStyle? = null
        var iconPack: IconPackStyle? = null
        composeTestRule.setContent {
            TrackrTheme(
                uiMode = UiMode.Elder,
                darkTheme = false,
                themeColors = ThemeColors(source = ThemeColorSource.Preset, preset = ThemeSeed.Teal),
                uxProfile = UxProfile.NothingOs,
            ) {
                minTouch = LocalMinimumInteractiveComponentSize.current
                primary = MaterialTheme.colorScheme.primary
                favorites = TrackrTheme.componentStyle
                iconPack = TrackrTheme.iconPack
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(64.dp, minTouch)
        assertEquals(ElderLightColorScheme.primary, primary)
        assertEquals(ComponentStyle.Classic, favorites)
        assertEquals(IconPackStyle.LineVector, iconPack)
    }

    @Test
    fun nothingInverseHeroColors_meetWcagAAInBothLightAndDark() {
        for (dark in listOf(false, true)) {
            val resolved = ThemeResolver.resolve(UiMode.Standard, UxProfile.NothingOs)
            val scheme = resolved.tokens.colorScheme(dark)
            val colors = resolved.tokens.colors(dark)
            val bg = scheme.inverseSurface
            assertTrue("dark=$dark inverseOnSurface contrast", contrast(scheme.inverseOnSurface, bg) >= 7.0)
            assertTrue("dark=$dark inverseAccent contrast", contrast(colors.inverseAccent, bg) >= 4.5)
            assertTrue("dark=$dark inverseWarn contrast", contrast(colors.inverseWarn, bg) >= 4.5)
        }
    }

    @Test
    fun ndot47OflLicense_isBundledInComposeResourcesFiles() {
        var licenseText = ""
        composeTestRule.setContent {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                licenseText = Res.readBytes("files/ndot47_ofl_license.txt").decodeToString()
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000) { licenseText.isNotEmpty() }
        assertTrue(licenseText.contains("SIL OPEN FONT LICENSE"))
    }

    @Test
    fun actualPaletteChanges_withoutChangingKitOrTypography() {
        val palette = androidx.compose.runtime.mutableStateOf(VisualStyle.Material)
        val dark = androidx.compose.runtime.mutableStateOf(false)
        var actual = Color.Unspecified
        var tiled = false
        val colors = ThemeColors(source = ThemeColorSource.Preset, preset = ThemeSeed.Teal)
        composeTestRule.setContent {
            TrackrTheme(
                uxProfile = UxProfile.NothingOs.copy(paletteOverride = palette.value),
                darkTheme = dark.value,
                themeColors = colors,
            ) {
                actual = MaterialTheme.colorScheme.primary
                tiled = TrackrTheme.componentStyle == ComponentStyle.Bento
                assertEquals(ThemePackRegistry.get(VisualStyle.Nothing).tokens.typography, MaterialTheme.typography)
            }
        }
        for (night in listOf(false, true)) {
            for (style in VisualStyle.entries) {
                composeTestRule.runOnIdle {
                    palette.value = style
                    dark.value = night
                }
                composeTestRule.runOnIdle {
                    val expected = if (style == VisualStyle.Nothing) {
                        ThemePackRegistry.get(style).tokens.colorScheme(night)
                    } else {
                        generatedThemeColorScheme(Color(0xFF000000L or ThemeSeed.Teal.rgb.toLong()), colors.style, night)
                    }
                    assertEquals(expected.primary, actual)
                    assertTrue(tiled)
                }
            }
        }
    }
}

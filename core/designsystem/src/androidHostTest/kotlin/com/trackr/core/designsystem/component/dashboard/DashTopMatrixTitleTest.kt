package com.trackr.core.designsystem.component.dashboard

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.eta
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DashTopMatrixTitleTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun mixedChineseAndDigits_usesMatrixFontForDigitsAndSansForChinese() {
        var etaFamily: FontFamily? = null

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile(baseStyle = VisualStyle.Nothing)) {
                etaFamily = MaterialTheme.typography.eta.fontFamily
                DashTop(title = "23号夜班", back = {}, matrix = true)
            }
        }
        composeTestRule.waitForIdle()

        val node = composeTestRule.onNodeWithText("23号夜班").fetchSemanticsNode()
        val text = node.config[SemanticsProperties.Text].single()
        assertEquals("23号夜班", text.text)
        assertEquals(2, text.spanStyles.size)

        val matrixSpan = text.spanStyles[0]
        assertEquals(0, matrixSpan.start)
        assertEquals(2, matrixSpan.end)
        assertNotNull(etaFamily)
        assertEquals(etaFamily, matrixSpan.item.fontFamily)
        assertEquals(24.sp, matrixSpan.item.fontSize)

        val cjkSpan = text.spanStyles[1]
        assertEquals(2, cjkSpan.start)
        assertEquals(5, cjkSpan.end)
        assertEquals(FontFamily.Default, cjkSpan.item.fontFamily)
        assertEquals(FontWeight.SemiBold, cjkSpan.item.fontWeight)
    }

    @Test
    fun pureAsciiTitle_usesSingleMatrixSpan() {
        var etaFamily: FontFamily? = null

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile(baseStyle = VisualStyle.Nothing)) {
                etaFamily = MaterialTheme.typography.eta.fontFamily
                DashTop(title = "K03", back = {}, matrix = true)
            }
        }
        composeTestRule.waitForIdle()

        val node = composeTestRule.onNodeWithText("K03").fetchSemanticsNode()
        val text = node.config[SemanticsProperties.Text].single()
        assertEquals("K03", text.text)
        assertEquals(1, text.spanStyles.size)
        assertEquals(etaFamily, text.spanStyles[0].item.fontFamily)
        assertEquals(24.sp, text.spanStyles[0].item.fontSize)
    }

    @Test
    fun pureChineseTitle_staysReadableTitleSize() {
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile(baseStyle = VisualStyle.Nothing)) {
                DashTop(title = "旅游专线", back = {}, matrix = true)
            }
        }
        composeTestRule.waitForIdle()

        val node = composeTestRule.onNodeWithText("旅游专线").fetchSemanticsNode()
        val text = node.config[SemanticsProperties.Text].single()
        assertEquals("旅游专线", text.text)
        assertEquals(1, text.spanStyles.size)
        assertEquals(FontFamily.Default, text.spanStyles[0].item.fontFamily)
        assertEquals(FontWeight.SemiBold, text.spanStyles[0].item.fontWeight)
        assertEquals((24 * 0.78f).sp, text.spanStyles[0].item.fontSize)
    }
}

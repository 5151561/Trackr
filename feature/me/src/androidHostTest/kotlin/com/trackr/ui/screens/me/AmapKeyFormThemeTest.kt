package com.trackr.ui.screens.me

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w412dp-h1000dp")
class AmapKeyFormThemeTest {
    @get:Rule val rule = createComposeRule()

    private val tiles = UxProfile.MaterialDefault.copy(components = mapOf(
        ComponentSlot.Hero to ComponentStyle.Bento,
        ComponentSlot.SettingsRows to ComponentStyle.Bento
    ))
    private val rows = UxProfile.NothingOs.copy(components = mapOf(
        ComponentSlot.Hero to ComponentStyle.Classic,
        ComponentSlot.SettingsRows to ComponentStyle.Classic
    ))

    @Test fun stackedIdentityWithClassicHeader() = checkKey(tiles, true)
    @Test fun inlineIdentityWithDashboardHeader() = checkKey(rows, false)

    private fun checkKey(profile: UxProfile, stacked: Boolean) {
        val events = mutableListOf<AmapKeyEvent>()
        var state by mutableStateOf(AmapKeyUiState(appId = "example.app", sha1 = "01:02"))
        rule.setContent {
            TrackrTheme(uxProfile = profile) {
                AmapKeyScreen(state, { event ->
                    events += event
                    state = when (event) {
                        is AmapKeyEvent.EditAndroidKey -> state.copy(androidInput = event.text, changed = true)
                        is AmapKeyEvent.EditWebKey -> state.copy(webInput = event.text, changed = true)
                        else -> state
                    }
                })
            }
        }
        rule.onNodeWithTag("btn_amap_key_save").assertIsNotEnabled()
        if (stacked) rule.onNodeWithText("AMAP KEY").assertDoesNotExist()
        else rule.onNodeWithText("AMAP KEY").assertIsDisplayed()
        val copy = rule.onNodeWithTag("btn_copy_pkg_sha1").getUnclippedBoundsInRoot()
        val console = rule.onNodeWithTag("btn_open_amap_console").getUnclippedBoundsInRoot()
        assertEquals(stacked, console.top >= copy.bottom)
        rule.onNodeWithTag("input_amap_android_key").performTextReplacement("a")
        rule.onNodeWithTag("input_amap_web_key").performTextReplacement("b")
        rule.onNodeWithTag("btn_amap_key_save").performClick()
        assertEquals(listOf(AmapKeyEvent.EditAndroidKey("a"), AmapKeyEvent.EditWebKey("b"), AmapKeyEvent.Save), events)
    }

    @Test fun iosInvalidKeyKeepsSaveDisabled() {
        val state = AmapKeyUiState(showAndroidSlot = false, showIosSlot = true, changed = true,
            iosKeyValid = false, iosHint = "格式错误", privacyConsented = true)
        rule.setContent { TrackrTheme(uxProfile = tiles) { AmapKeyScreen(state, {}) } }
        rule.onNodeWithTag("input_amap_android_key").assertDoesNotExist()
        rule.onNodeWithTag("input_amap_ios_key").assertIsDisplayed()
        rule.onNodeWithText("格式错误").assertIsDisplayed()
        rule.onNodeWithText("撤回高德隐私授权").assertIsDisplayed()
        rule.onNodeWithTag("btn_amap_key_save").assertIsNotEnabled()
    }
}

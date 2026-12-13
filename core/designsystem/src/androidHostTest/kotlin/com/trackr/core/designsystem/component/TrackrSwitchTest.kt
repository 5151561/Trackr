package com.trackr.core.designsystem.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackrSwitchTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun nothingSwitch_exposesSwitchRoleMinTouchTargetAndToggles() {
        var checked by mutableStateOf(false)
        rule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs) {
                TrackrSwitch(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    modifier = Modifier.testTag("switch"),
                )
            }
        }
        val node = rule.onNodeWithTag("switch")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        node.assertIsOff()

        val touchBounds = node.fetchSemanticsNode().touchBoundsInRoot
        with(rule.density) {
            assertTrue("touchWidth=${touchBounds.width.toDp()}", touchBounds.width.toDp() >= 48.dp)
            assertTrue("touchHeight=${touchBounds.height.toDp()}", touchBounds.height.toDp() >= 48.dp)
        }

        node.performClick()
        rule.waitForIdle()
        assertTrue(checked)
        node.assertIsOn()
    }

    @Test
    fun elderSwitch_keeps64dpTouchTargetEvenWhenProfileIsNothing() {
        rule.setContent {
            TrackrTheme(uiMode = UiMode.Elder, uxProfile = UxProfile.NothingOs) {
                TrackrSwitch(
                    checked = true,
                    onCheckedChange = {},
                    modifier = Modifier.testTag("elder_switch"),
                )
            }
        }
        val node = rule.onNodeWithTag("elder_switch")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        node.assertIsOn()

        val touchBounds = node.fetchSemanticsNode().touchBoundsInRoot
        with(rule.density) {
            assertTrue("elder touchHeight=${touchBounds.height.toDp()}", touchBounds.height.toDp() >= 64.dp)
        }
    }
}

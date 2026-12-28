package com.trackr.ui.screens.me

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.RailMode
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MeDisplayTilesTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun dashboard_tilesMatchAndRailSwitchTogglesBothDirections() {
        val state = mutableStateOf(MeUiState())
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
}

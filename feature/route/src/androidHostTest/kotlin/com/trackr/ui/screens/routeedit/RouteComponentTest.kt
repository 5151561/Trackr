package com.trackr.ui.screens.routeedit

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RouteComponentTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun editorAndFooter_alwaysOfferEachActionOnce() {
        val profile = mutableStateOf(UxProfile.MaterialDefault)
        val events = mutableListOf<RouteEditEvent>()
        rule.setContent {
            TrackrTheme(uxProfile = profile.value) {
                RouteEditScreen(RouteEditUiState(), { events += it })
            }
        }
        for (editor in ComponentStyle.entries) for (bar in ComponentStyle.entries) {
            rule.runOnIdle {
                events.clear()
                profile.value = UxProfile(components = mapOf(
                    ComponentSlot.RouteEditor to editor,
                    ComponentSlot.ActionBar to bar,
                ))
            }
            rule.onNodeWithTag("btn_add_leg").assertIsDisplayed().performClick()
            rule.onNodeWithTag("btn_save_route").assertIsDisplayed().performClick()
            assertEquals(listOf(RouteEditEvent.AddLeg, RouteEditEvent.Save), events)
        }
    }
}

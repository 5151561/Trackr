package com.trackr.ui.components.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.trackr.core.designsystem.theme.TrackrTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoriteStarIconTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun togglingFavorite_updatesSemanticStateUnderNormalAndReducedMotion() {
        var favorite by mutableStateOf(false)
        var reduced by mutableStateOf(false)
        composeTestRule.setContent {
            TrackrTheme(reducedMotion = reduced) {
                FavoriteStarIcon(
                    isFavorite = favorite,
                    contentDescription = if (favorite) "取消收藏" else "收藏",
                )
            }
        }
        composeTestRule.onNodeWithContentDescription("收藏").assertIsDisplayed()

        favorite = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("取消收藏").assertIsDisplayed()

        reduced = true
        favorite = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("收藏").assertIsDisplayed()
    }
}

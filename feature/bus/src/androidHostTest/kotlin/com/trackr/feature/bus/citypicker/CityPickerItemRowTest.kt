package com.trackr.feature.bus.citypicker

import com.trackr.core.model.UxProfile
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.TransitCity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// 默认图形模式下 Robolectric 不真量字宽，大字体换行的用例要 NATIVE
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CityPickerItemRowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w390dp-h926dp")
    fun directory_searchFindsPinyinAndKeepsOfflineState() {
        val current = TransitCity("1", "上海", "shanghai", province = "直辖市")
        val target = TransitCity("2", "苏州", "suzhou", province = "江苏")
        var picked: TransitCity? = null
        val query = androidx.compose.runtime.mutableStateOf("")
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                CityPickerBottomSheet(current, current, "直辖市", listOf(current, target),
                    query.value, { query.value = it }, {}, { picked = it }, {}, {},
                    unreachableCityNames = setOf("苏州"))
            }
        }
        composeTestRule.onNodeWithText("江苏").assertIsDisplayed()
        composeTestRule.runOnIdle { query.value = "SuZ" }
        composeTestRule.onNodeWithText("离线").assertIsDisplayed()
        composeTestRule.onNodeWithText("苏州").performClick()
        assertTrue(picked == target)
    }
}

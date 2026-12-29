package com.trackr.ui.screens.linedetail

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.RailMode
import com.trackr.core.model.UxProfile
import com.trackr.ui.components.HorizontalRailTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 从某个站点点进线路详情：整页列表（含走向条）直接跳到那一站，不是从第 1 站开始。
 * 没有带站序的入口（搜索、收藏等）保持从顶部开始。
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LineDetailEntryScrollTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val stops = (1..30).map { order ->
        BusStop(stopId = "s$order", name = "S" + order.toString().padStart(2, '0'), order = order)
    }

    private val line = BusLineDirection(
        lineId = "line_1",
        name = "1路",
        startStop = "起点站",
        endStop = "终点站",
        firstTime = "06:00",
        lastTime = "22:00"
    )

    private fun stateOf(entryStopOrder: Int?): LineDetailUiState = LineDetailUiState(
        lineNameHint = line.name,
        isLoading = false,
        static = LineStatic(line = line, reverseDirection = null, stops = stops),
        selectedStop = stops.firstOrNull { it.order == entryStopOrder } ?: stops.first(),
        entryStopOrder = entryStopOrder
    )

    private fun show(state: LineDetailUiState) {
        composeTestRule.setContent {
            TrackrTheme {
                LineDetailScreen(state = state, onEvent = {})
            }
        }
    }

    @Test
    fun dashboard_centersEntryStopAfterRailMeasurement() {
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                LineDetailScreen(state = stateOf(entryStopOrder = 20), onEvent = {})
            }
        }
        val rail = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).fetchSemanticsNode().boundsInRoot
        val stop = composeTestRule.onNodeWithContentDescription("S20").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals(rail.center.x, stop.center.x, 1f)
    }

    @Test
    fun openedFromStation_jumpsHorizontalRailToThatStation() {
        show(stateOf(entryStopOrder = 20))

        // 默认横排：横条滚到第 20 站，第 1 站被滚出视野
        composeTestRule.onNodeWithContentDescription("S20").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("S01").assertIsNotDisplayed()
    }

    @Test
    fun openedWithoutStation_startsFromTop() {
        show(stateOf(entryStopOrder = null))

        composeTestRule.onNodeWithContentDescription("S01").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("S20").assertIsNotDisplayed()
    }

    @Test
    fun verticalMode_jumpsListToEntryStation() {
        // 走向条样式来自「我的」设置，线路页没有切换按钮
        show(stateOf(entryStopOrder = 20).copy(railMode = RailMode.Vertical))

        // 竖排走向条滚到第 20 站：主卡胶囊和走向条各出现一次「S20」，第 1 站没被组合出来
        composeTestRule.onAllNodesWithText("S20").assertCountEquals(2)
        composeTestRule.onNodeWithText("S01").assertDoesNotExist()
    }

    @Test
    fun collapseButton_shrinksCardToSingleRowAndExpandsBack() {
        show(stateOf(entryStopOrder = 20))

        // 展开态：详细内容都在
        composeTestRule.onNodeWithText("第 20 站").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("收起卡片").performClick()

        // 收起：详细内容消失，只剩候车站、到站和展开按钮
        composeTestRule.onNodeWithText("第 20 站").assertDoesNotExist()
        composeTestRule.onNodeWithText("S20").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("展开卡片").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("展开卡片").performClick()

        // 再展开：详细内容回来
        composeTestRule.onNodeWithText("第 20 站").assertIsDisplayed()
    }
}

package com.trackr.ui.screens.linedetail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.LiveBus
import com.trackr.core.model.UxProfile
import com.trackr.ui.screens.linedetail.components.BusFollowContent
import com.trackr.ui.screens.linedetail.components.FollowTrackAction
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BusFollowContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val lineDirection = BusLineDirection(
        lineId = "line_001",
        name = "49路",
        direction = 0,
        startStop = "汉口路",
        endStop = "上海体育馆",
        source = DataSourceType.CUSTOM
    )

    private val stops = listOf(
        BusStop(stopId = "s1", name = "汉口路", order = 1),
        BusStop(stopId = "s2", name = "人民广场", order = 2),
        BusStop(stopId = "s3", name = "上海体育馆", order = 3)
    )

    @Test
    fun testBusFollowDashboard_rendersTelemetryStopFlowAndActions() {
        val followedBus = LiveBus(
            busId = "b1",
            plateOrFleetNo = "闽B03379D",
            order = 2,
            etaSeconds = 180,
            isArrived = true
        )
        val lineDetail = BusLineDetail(
            line = lineDirection,
            stops = stops,
            buses = listOf(followedBus)
        )
        var backClicked = false
        var trackClicked = false

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                BusFollowDashboard(
                    lineDetail = lineDetail,
                    followedBus = followedBus,
                    onBack = { backClicked = true },
                    trackAction = FollowTrackAction.Available("上海体育馆"),
                    onToggleTrackBus = { trackClicked = true },
                    hasFollowUpRoutes = true
                )
            }
        }

        composeTestRule.onNodeWithText("BUS FOLLOW · 闽B03379D").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 MIN").assertIsDisplayed()
        composeTestRule.onNodeWithText("已到站停靠").assertIsDisplayed()
        composeTestRule.onNodeWithText("下一站").assertIsDisplayed()
        composeTestRule.onNodeWithText("返回").performClick()
        org.junit.Assert.assertTrue(backClicked)
        composeTestRule.onNodeWithText("追这辆车 · 到「上海体育馆」提醒").performScrollTo().performClick()
        org.junit.Assert.assertTrue(trackClicked)
    }

    @Test
    fun longLine_startsNearCurrentStopWithoutComposingEntireRoute() {
        val route = List(100) { BusStop(stopId = "s$it", name = "站台-$it", order = it * 2 + 1) }
        val bus = LiveBus(busId = "b1", plateOrFleetNo = "T1", order = route[70].order, etaSeconds = 45)
        val detail = BusLineDetail(line = lineDirection, stops = route, buses = listOf(bus))
        composeTestRule.setContent {
            TrackrTheme {
                BusFollowContent(lineDetail = detail, followedBus = bus, onBack = {})
            }
        }
        composeTestRule.onNodeWithText("站台-70").assertIsDisplayed()
        composeTestRule.onNodeWithText("站台-0").assertDoesNotExist()
        composeTestRule.onNodeWithText("站台-99").assertDoesNotExist()
    }
}
